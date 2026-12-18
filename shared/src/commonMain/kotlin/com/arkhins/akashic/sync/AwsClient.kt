package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** AWS said no, or couldn't be reached (status 0). [code] is AWS's own word for it: AccessDenied, ExpiredToken. */
class AwsException(val status: Int, val code: String, message: String, /** The Region S3 says a bucket is in, when the request went to another. */ val region: String = "") : Exception(message) {
    /** True when the key works and simply may not read this part, or the account doesn't use it. */
    val refused: Boolean
        get() = !badKey && (status == 403 || REFUSED.any { code.contains(it, ignoreCase = true) })

    /** True when AWS no longer takes the key at all. */
    val badKey: Boolean get() = code in BAD_KEY || EXPIRED.any { code.startsWith(it) }

    companion object {
        val BAD_KEY = setOf("InvalidClientTokenId", "UnrecognizedClientException", "InvalidAccessKeyId", "AuthFailure", "SignatureDoesNotMatch", "InvalidSignatureException", "IncompleteSignature")
        val EXPIRED = listOf("ExpiredToken", "RequestExpired", "TokenRefreshRequired")
        private val REFUSED = listOf("AccessDenied", "UnauthorizedOperation", "NotAuthorized", "OptInRequired", "SubscriptionRequired", "AuthorizationError")
    }
}

/** How one question is put to AWS; its services speak three ways. */
sealed interface AwsAsk {
    /** A form posted to the service: IAM, STS, EC2, RDS, SNS. The answer is XML. */
    class Query(val action: String, val version: String, val params: Map<String, String> = emptyMap()) : AwsAsk
    /** A named operation with a JSON body: Secrets Manager, Parameter Store, DynamoDB and most newer services. */
    class Target(val target: String, val body: Map<String, Any> = emptyMap(), val version: String = "1.1") : AwsAsk
    /** A plain GET of a path: S3, Lambda, SES, CloudFront, Route 53. */
    class Rest(val path: String, val query: List<Pair<String, String>> = emptyList()) : AwsAsk
}

/** Where a service answers: its name in the signature, the start of its address, and for a service with one address for every Region, that address. */
class AwsPlace(val sign: String, val host: String = sign, val global: String? = null)

/** A value an app reads at run time, as AWS holds it. */
data class AwsValue(val name: String, val value: String, val secret: Boolean)

/** One thing in a list: what opens it, what it is called, the few facts shown under it, and all AWS said of it. */
class AwsRow(val key: String, val title: String, val facts: List<Pair<String, String>>, val node: AwsNode)

/** How a list goes on after its first page: the name the mark is sent under, and where the next mark is in the answer. */
class AwsPage(val send: String, val read: String)

enum class AwsGroup(val title: String) {
    ACCOUNT("Account and people"), KEYS("Keys and certificates"), APP("What your apps use"), STORAGE("Storage and data"),
    MAIL("Email"), RUN("Servers and code"), DOMAINS("Domains"),
}

/** One list the app reads from AWS, and how its rows are told apart, opened and kept. */
class AwsList(
    val id: String,
    val group: AwsGroup,
    val title: String,
    /** What one row is: "Secret", "Lambda function". */
    val one: String,
    val place: AwsPlace,
    val ask: AwsAsk,
    /** Where each row is in the answer; "" when the whole answer is the one row. */
    val rows: String,
    /** What a row is called. */
    val name: (AwsNode) -> String?,
    /** The values shown under its name. */
    val line: List<String> = emptyList(),
    /** What it is opened by, when that isn't its name. */
    val key: String = "",
    val page: AwsPage? = null,
    /** One row read in full with a second question. */
    val open: (suspend (ask: suspend (AwsAsk) -> AwsNode, key: String) -> AwsNode)? = null,
    /** The values an app reads from it: a secret's fields, a function's variables. */
    val values: ((row: AwsNode, opened: AwsNode?, title: String) -> List<AwsValue>)? = null,
    /** What an app needs to reach it, as variable names and where each is in the row. None of it is secret. */
    val keep: List<Pair<String, String>> = emptyList(),
    /** Names of values that stay hidden until shown. */
    val hidden: Set<String> = emptySet(),
    /** Its page in the console, after the Region's address. */
    val console: String = "",
) {
    val global: Boolean get() = place.global != null
}

/** The other accounts of the organisation, the people, their keys: everything the app asks AWS for, in the order it is shown. */
object AwsCatalog {
    val IAM = AwsPlace("iam", global = "iam.amazonaws.com")
    private val CLOUDFRONT = AwsPlace("cloudfront", global = "cloudfront.amazonaws.com")
    private val ROUTE53 = AwsPlace("route53", global = "route53.amazonaws.com")
    val STS = AwsPlace("sts")
    val S3 = AwsPlace("s3")
    private const val IAM_V = "2010-05-08"
    private const val EC2_V = "2016-11-15"
    private val IAM_PAGE = { result: String -> AwsPage("Marker", "$result.Marker") }
    private val TOKEN = AwsPage("NextToken", "NextToken")

    private fun at(vararg paths: String): (AwsNode) -> String? = { n -> paths.firstNotNullOfOrNull { n.str(it) } }
    private val SECRETISH = Regex("(?i)(secret|token|password|passwd|pass$|private|credential|api_?key|_key$|^key$|dsn|database_url|auth)")
    fun secretish(name: String): Boolean = SECRETISH.containsMatchIn(name)

    /** "prod/api/stripe-key" → "STRIPE_KEY": the last part of a name as a variable would be written. */
    fun envName(name: String): String =
        name.trimEnd('/').substringAfterLast('/').substringAfterLast(':').uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').ifEmpty { "VALUE" }

    /** A text that is a JSON object of plain values, as its names and values; null for anything else. */
    private fun fields(text: String): List<Pair<String, String>>? {
        if (!text.trimStart().startsWith("{")) return null
        val root = AwsNode.parse(text) ?: return null
        if (root.kids.isEmpty() || root.kids.any { it.kids.isNotEmpty() }) return null
        return root.kids.map { it.name to it.text }
    }

    private fun map(n: AwsNode?): List<AwsValue> = n?.kids.orEmpty().filter { it.kids.isEmpty() }.map { AwsValue(it.name, it.text, secretish(it.name)) }

    val LISTS: List<AwsList> = listOf(
        // ---- account and people ----
        AwsList("users", AwsGroup.ACCOUNT, "IAM users", "IAM user", IAM, AwsAsk.Query("ListUsers", IAM_V), "ListUsersResult.Users.member", at("UserName"),
            listOf("CreateDate", "PasswordLastUsed"), page = IAM_PAGE("ListUsersResult"), console = "iam/home#/users",
            // A user opens to the access keys AWS lists for them: IDs and dates, never a secret.
            open = { ask, key -> ask(AwsAsk.Query("ListAccessKeys", IAM_V, mapOf("UserName" to key))) }),
        AwsList("roles", AwsGroup.ACCOUNT, "IAM roles", "IAM role", IAM, AwsAsk.Query("ListRoles", IAM_V), "ListRolesResult.Roles.member", at("RoleName"),
            listOf("Description", "CreateDate"), page = IAM_PAGE("ListRolesResult"), keep = listOf("AWS_ROLE_ARN" to "Arn"), console = "iam/home#/roles"),
        AwsList("accesskeys", AwsGroup.ACCOUNT, "Your access keys", "Access key", IAM, AwsAsk.Query("ListAccessKeys", IAM_V), "ListAccessKeysResult.AccessKeyMetadata.member", at("AccessKeyId"),
            listOf("UserName", "Status", "CreateDate"), console = "iam/home#/security_credentials",
            open = { ask, key -> ask(AwsAsk.Query("GetAccessKeyLastUsed", IAM_V, mapOf("AccessKeyId" to key))) }),
        AwsList("servicecreds", AwsGroup.ACCOUNT, "Service passwords and API keys", "Service credential", IAM, AwsAsk.Query("ListServiceSpecificCredentials", IAM_V),
            "ListServiceSpecificCredentialsResult.ServiceSpecificCredentials.member", at("ServiceUserName", "ServiceCredentialAlias", "ServiceSpecificCredentialId"),
            listOf("ServiceName", "Status", "CreateDate", "ExpirationDate"), key = "ServiceSpecificCredentialId", console = "iam/home#/security_credentials"),
        AwsList("mfa", AwsGroup.ACCOUNT, "MFA devices", "MFA device", IAM, AwsAsk.Query("ListMFADevices", IAM_V), "ListMFADevicesResult.MFADevices.member",
            { n -> n.str("SerialNumber")?.substringAfterLast('/') }, listOf("UserName", "EnableDate"), key = "SerialNumber", console = "iam/home#/security_credentials"),
        AwsList("orgaccounts", AwsGroup.ACCOUNT, "Accounts of the organization", "Account", AwsPlace("organizations", global = "organizations.us-east-1.amazonaws.com"),
            AwsAsk.Target("AWSOrganizationsV20161128.ListAccounts"), "Accounts", at("Name", "Id"), listOf("Id", "Status", "JoinedTimestamp"), key = "Id", page = TOKEN,
            keep = listOf("AWS_ACCOUNT_ID" to "Id"), console = "organizations/v2/home/accounts"),

        // ---- keys and certificates ----
        AwsList("keypairs", AwsGroup.KEYS, "EC2 key pairs", "EC2 key pair", AwsPlace("ec2"), AwsAsk.Query("DescribeKeyPairs", EC2_V, mapOf("IncludePublicKey" to "true")), "keySet.item", at("keyName"),
            listOf("keyType", "keyFingerprint", "createTime"), console = "ec2/home#KeyPairs:"),
        AwsList("cfkeys", AwsGroup.KEYS, "CloudFront public keys", "CloudFront public key", CLOUDFRONT, AwsAsk.Rest("/2020-05-31/public-key"), "Items.PublicKeySummary", at("Name", "Id"),
            listOf("Id", "CreatedTime"), key = "Id", keep = listOf("CLOUDFRONT_KEY_PAIR_ID" to "Id"), console = "cloudfront/v4/home#/publickey"),
        AwsList("kms", AwsGroup.KEYS, "KMS keys", "KMS key", AwsPlace("kms"), AwsAsk.Target("TrentService.ListAliases"), "Aliases", at("AliasName"),
            listOf("TargetKeyId", "CreationDate"), keep = listOf("KMS_KEY_ID" to "TargetKeyId", "KMS_KEY_ALIAS" to "AliasName"), console = "kms/home#/kms/keys"),
        AwsList("acm", AwsGroup.KEYS, "Certificates", "Certificate", AwsPlace("acm"), AwsAsk.Target("CertificateManager.ListCertificates"), "CertificateSummaryList", at("DomainName"),
            listOf("Status", "Type", "NotAfter"), key = "CertificateArn", page = TOKEN, keep = listOf("ACM_CERTIFICATE_ARN" to "CertificateArn"), console = "acm/home#/certificates/list"),

        // ---- what apps use ----
        AwsList("secrets", AwsGroup.APP, "Secrets Manager", "Secret", AwsPlace("secretsmanager"), AwsAsk.Target("secretsmanager.ListSecrets"), "SecretList", at("Name"),
            listOf("Description", "LastChangedDate"), page = TOKEN, hidden = setOf("SecretString", "SecretBinary"), console = "secretsmanager/listsecrets",
            open = { ask, key -> ask(AwsAsk.Target("secretsmanager.GetSecretValue", mapOf("SecretId" to key))) },
            values = { _, opened, title ->
                val text = opened?.str("SecretString")
                if (text == null) emptyList() else fields(text)?.map { AwsValue(it.first, it.second, true) } ?: listOf(AwsValue(envName(title), text, true))
            }, keep = listOf("AWS_SECRET_ARN" to "ARN")),
        AwsList("params", AwsGroup.APP, "Parameter Store", "Parameter", AwsPlace("ssm"), AwsAsk.Target("AmazonSSM.DescribeParameters"), "Parameters", at("Name"),
            listOf("Type", "LastModifiedDate"), page = TOKEN, hidden = setOf("Value"), console = "systems-manager/parameters",
            open = { ask, key -> ask(AwsAsk.Target("AmazonSSM.GetParameter", mapOf("Name" to key, "WithDecryption" to true))) },
            values = { _, opened, title -> opened?.str("Parameter.Value")?.let { listOf(AwsValue(envName(title), it, opened.str("Parameter.Type") == "SecureString" || secretish(title))) }.orEmpty() }),
        AwsList("lambda", AwsGroup.APP, "Lambda functions", "Lambda function", AwsPlace("lambda"), AwsAsk.Rest("/2015-03-31/functions/"), "Functions", at("FunctionName"),
            listOf("Runtime", "LastModified"), page = AwsPage("Marker", "NextMarker"), console = "lambda/home#/functions",
            open = { ask, key -> ask(AwsAsk.Rest("/2015-03-31/functions/$key/configuration")) },
            values = { row, opened, _ -> map((opened ?: row).at("Environment.Variables")) }, keep = listOf("LAMBDA_FUNCTION_ARN" to "FunctionArn")),
        AwsList("amplify", AwsGroup.APP, "Amplify apps", "Amplify app", AwsPlace("amplify"), AwsAsk.Rest("/apps"), "apps", at("name"),
            listOf("defaultDomain", "platform"), key = "appId", page = AwsPage("nextToken", "nextToken"), console = "amplify/apps",
            values = { row, _, _ -> map(row.at("environmentVariables")) }, keep = listOf("AMPLIFY_APP_ID" to "appId", "AMPLIFY_DOMAIN" to "defaultDomain")),
        AwsList("apprunner", AwsGroup.APP, "App Runner services", "App Runner service", AwsPlace("apprunner"), AwsAsk.Target("AppRunner.ListServices", version = "1.0"), "ServiceSummaryList", at("ServiceName"),
            listOf("Status", "ServiceUrl"), key = "ServiceArn", page = TOKEN, console = "apprunner/home#/services",
            open = { ask, key -> ask(AwsAsk.Target("AppRunner.DescribeService", mapOf("ServiceArn" to key), "1.0")) },
            values = { _, opened, _ -> map(opened?.find("RuntimeEnvironmentVariables")) }, keep = listOf("APP_RUNNER_URL" to "ServiceUrl")),
        AwsList("apikeys", AwsGroup.APP, "API Gateway keys", "API Gateway key", AwsPlace("apigateway"), AwsAsk.Rest("/apikeys", listOf("includeValues" to "true", "limit" to "500")), "item", at("name", "id"),
            listOf("id", "enabled", "createdDate"), key = "id", hidden = setOf("value"), console = "apigateway/main/api-keys",
            values = { row, _, title -> row.str("value")?.let { listOf(AwsValue(envName(title).removeSuffix("_KEY").removeSuffix("_API") + "_API_KEY", it, true)) }.orEmpty() }),
        AwsList("cognito", AwsGroup.APP, "Cognito user pools", "Cognito user pool", AwsPlace("cognito-idp"), AwsAsk.Target("AWSCognitoIdentityProviderService.ListUserPools", mapOf("MaxResults" to 60)),
            "UserPools", at("Name"), listOf("Id", "CreationDate"), key = "Id", page = TOKEN, hidden = setOf("ClientSecret"), console = "cognito/v2/idp/user-pools",
            // A pool opens to its app clients, each read in full: that is where a client's secret is.
            open = { ask, key ->
                val clients = ask(AwsAsk.Target("AWSCognitoIdentityProviderService.ListUserPoolClients", mapOf("UserPoolId" to key, "MaxResults" to 60))).all("UserPoolClients")
                AwsNode("", kids = clients.take(20).mapNotNull { c ->
                    val id = c.str("ClientId") ?: return@mapNotNull null
                    ask(AwsAsk.Target("AWSCognitoIdentityProviderService.DescribeUserPoolClient", mapOf("UserPoolId" to key, "ClientId" to id))).at("UserPoolClient")
                        ?.let { AwsNode("UserPoolClient", kids = it.kids) }
                })
            },
            values = { _, opened, _ ->
                val clients = opened?.all("UserPoolClient").orEmpty()
                clients.flatMapIndexed { i, c ->
                    val n = if (clients.size > 1) "_${i + 1}" else ""
                    listOfNotNull(c.str("ClientId")?.let { AwsValue("COGNITO_CLIENT_ID$n", it, false) }, c.str("ClientSecret")?.let { AwsValue("COGNITO_CLIENT_SECRET$n", it, true) })
                }
            }, keep = listOf("COGNITO_USER_POOL_ID" to "Id")),

        // ---- storage and data ----
        AwsList("s3", AwsGroup.STORAGE, "S3 buckets", "S3 bucket", S3, AwsAsk.Rest("/"), "Buckets.Bucket", at("Name"), listOf("BucketRegion", "CreationDate"),
            keep = listOf("S3_BUCKET" to "Name"), console = "s3/buckets"),
        AwsList("rds", AwsGroup.STORAGE, "RDS and Aurora databases", "Database", AwsPlace("rds"), AwsAsk.Query("DescribeDBInstances", "2014-10-31"), "DescribeDBInstancesResult.DBInstances.DBInstance",
            at("DBInstanceIdentifier"), listOf("Engine", "DBInstanceStatus", "Endpoint.Address"), page = AwsPage("Marker", "DescribeDBInstancesResult.Marker"), console = "rds/home#databases:",
            keep = listOf("DB_HOST" to "Endpoint.Address", "DB_PORT" to "Endpoint.Port", "DB_USER" to "MasterUsername", "DB_NAME" to "DBName", "DB_ENGINE" to "Engine")),
        AwsList("dynamo", AwsGroup.STORAGE, "DynamoDB tables", "DynamoDB table", AwsPlace("dynamodb"), AwsAsk.Target("DynamoDB_20120810.ListTables", version = "1.0"), "TableNames", at("."),
            page = AwsPage("ExclusiveStartTableName", "LastEvaluatedTableName"), keep = listOf("DYNAMODB_TABLE" to "."), console = "dynamodbv2/home#tables",
            open = { ask, key -> ask(AwsAsk.Target("DynamoDB_20120810.DescribeTable", mapOf("TableName" to key), "1.0")) }),
        AwsList("sqs", AwsGroup.STORAGE, "SQS queues", "SQS queue", AwsPlace("sqs"), AwsAsk.Target("AmazonSQS.ListQueues", version = "1.0"), "QueueUrls", { n -> n.text.substringAfterLast('/').ifEmpty { null } },
            key = ".", page = TOKEN, keep = listOf("SQS_QUEUE_URL" to "."), console = "sqs/v3/home#/queues"),
        AwsList("sns", AwsGroup.STORAGE, "SNS topics", "SNS topic", AwsPlace("sns"), AwsAsk.Query("ListTopics", "2010-03-31"), "ListTopicsResult.Topics.member",
            { n -> n.str("TopicArn")?.substringAfterLast(':') }, key = "TopicArn", page = AwsPage("NextToken", "ListTopicsResult.NextToken"), keep = listOf("SNS_TOPIC_ARN" to "TopicArn"), console = "sns/v3/home#/topics"),
        AwsList("ecr", AwsGroup.STORAGE, "ECR repositories", "ECR repository", AwsPlace("ecr", "api.ecr"), AwsAsk.Target("AmazonEC2ContainerRegistry_V20150921.DescribeRepositories"), "repositories",
            at("repositoryName"), listOf("repositoryUri", "createdAt"), page = AwsPage("nextToken", "nextToken"), keep = listOf("ECR_REPOSITORY_URI" to "repositoryUri"), console = "ecr/private-registry/repositories"),

        // ---- email ----
        AwsList("sesaccount", AwsGroup.MAIL, "SES sending", "SES account", AwsPlace("ses", "email"), AwsAsk.Rest("/v2/email/account"), "", { "Sending account" },
            listOf("ProductionAccessEnabled", "SendingEnabled", "EnforcementStatus"), console = "ses/home#/account"),
        AwsList("sesids", AwsGroup.MAIL, "SES identities", "SES identity", AwsPlace("ses", "email"), AwsAsk.Rest("/v2/email/identities"), "EmailIdentities", at("IdentityName"),
            listOf("IdentityType", "VerificationStatus"), page = TOKEN, console = "ses/home#/identities",
            // An identity opens to its DKIM records and its MAIL FROM domain.
            open = { ask, key -> ask(AwsAsk.Rest("/v2/email/identities/$key")) }, keep = listOf("SES_IDENTITY" to "IdentityName")),

        // ---- servers and code ----
        AwsList("ec2", AwsGroup.RUN, "EC2 instances", "EC2 instance", AwsPlace("ec2"), AwsAsk.Query("DescribeInstances", EC2_V), "reservationSet.item.instancesSet.item",
            { n -> n.all("tagSet.item").firstOrNull { it.str("key") == "Name" }?.str("value") ?: n.str("instanceId") },
            listOf("instanceId", "instanceType", "instanceState.name", "ipAddress"), key = "instanceId", page = AwsPage("NextToken", "nextToken"), console = "ec2/home#Instances:",
            keep = listOf("EC2_INSTANCE_ID" to "instanceId", "EC2_HOST" to "dnsName", "EC2_IP" to "ipAddress", "EC2_KEY_PAIR" to "keyName")),
        AwsList("lightsail", AwsGroup.RUN, "Lightsail instances", "Lightsail instance", AwsPlace("lightsail"), AwsAsk.Target("Lightsail_20161128.GetInstances"), "instances", at("name"),
            listOf("blueprintName", "state.name", "publicIpAddress"), page = AwsPage("pageToken", "nextPageToken"), console = "",
            keep = listOf("LIGHTSAIL_IP" to "publicIpAddress", "LIGHTSAIL_USER" to "username", "LIGHTSAIL_KEY_PAIR" to "sshKeyName")),
        AwsList("ecs", AwsGroup.RUN, "ECS clusters", "ECS cluster", AwsPlace("ecs"), AwsAsk.Target("AmazonEC2ContainerServiceV20141113.ListClusters"), "clusterArns",
            { n -> n.text.substringAfterLast('/').ifEmpty { null } }, key = ".", page = AwsPage("nextToken", "nextToken"), keep = listOf("ECS_CLUSTER_ARN" to "."), console = "ecs/v2/clusters"),

        // ---- domains ----
        AwsList("zones", AwsGroup.DOMAINS, "Route 53 zones", "Hosted zone", ROUTE53, AwsAsk.Rest("/2013-04-01/hostedzone"), "HostedZones.HostedZone", { n -> n.str("Name")?.trimEnd('.') },
            listOf("ResourceRecordSetCount", "Config.Comment"), key = "Id", console = "route53/v2/hostedzones",
            // A zone opens to its DNS records. Its ID comes as "/hostedzone/Z…".
            open = { ask, key -> ask(AwsAsk.Rest("/2013-04-01/hostedzone/${key.substringAfterLast('/')}/rrset")) }, keep = listOf("ROUTE53_ZONE_ID" to "Id")),
        AwsList("domains", AwsGroup.DOMAINS, "Registered domains", "Domain", AwsPlace("route53domains", global = "route53domains.us-east-1.amazonaws.com"),
            AwsAsk.Target("Route53Domains_v20140515.ListDomains"), "Domains", at("DomainName"), listOf("Expiry", "AutoRenew"), page = AwsPage("Marker", "NextPageMarker"), console = "route53/domains/home#/"),
        AwsList("cloudfront", AwsGroup.DOMAINS, "CloudFront distributions", "CloudFront distribution", CLOUDFRONT, AwsAsk.Rest("/2020-05-31/distribution"), "Items.DistributionSummary",
            at("Aliases.Items.CNAME", "DomainName"), listOf("Id", "Status", "DomainName"), key = "Id", console = "cloudfront/v4/home#/distributions",
            keep = listOf("CLOUDFRONT_DISTRIBUTION_ID" to "Id", "CLOUDFRONT_DOMAIN" to "DomainName")),
    )

    fun of(id: String): AwsList? = LISTS.firstOrNull { it.id == id }

    /** The Regions offered where one is picked, with the place each is in. Any other can be typed. */
    val REGIONS = listOf(
        "us-east-1" to "N. Virginia", "us-east-2" to "Ohio", "us-west-1" to "N. California", "us-west-2" to "Oregon", "ca-central-1" to "Canada",
        "sa-east-1" to "São Paulo", "eu-west-1" to "Ireland", "eu-west-2" to "London", "eu-west-3" to "Paris", "eu-central-1" to "Frankfurt",
        "eu-north-1" to "Stockholm", "eu-south-1" to "Milan", "me-south-1" to "Bahrain", "me-central-1" to "UAE", "af-south-1" to "Cape Town",
        "ap-south-1" to "Mumbai", "ap-south-2" to "Hyderabad", "ap-southeast-1" to "Singapore", "ap-southeast-2" to "Sydney", "ap-southeast-3" to "Jakarta",
        "ap-northeast-1" to "Tokyo", "ap-northeast-2" to "Seoul", "ap-northeast-3" to "Osaka", "ap-east-1" to "Hong Kong",
    )
}

/** Who a key belongs to, as AWS says: the account's 12 digits, the full ARN, the user's or role's name, and the account's alias if it has one. */
class AwsWho(val account: String, val arn: String, val user: String, val alias: String)

/** A file in an S3 bucket. [key] is its whole path. */
data class AwsFile(val key: String, val bytes: Long, val modified: String, val storage: String)

/** What sits under one folder of a bucket, and the Region the bucket turned out to be in. */
class AwsFiles(val files: List<AwsFile>, val folders: List<String>, val more: Boolean, val region: String)

/** One list as the home page has it: its rows, or why it couldn't be read. */
class AwsPart(val rows: List<AwsRow>?, val why: String? = null, val refused: Boolean = false)

/**
 * AWS, read with an access key. Every request is signed here (see [AwsSign]) and only reads: lists,
 * and the values the user opens. Nothing is created, changed or deleted.
 */
class AwsClient(private val http: Http, private val clock: () -> Long = { nowMillis() }) {

    /** Whose key it is. Any key may ask this, whatever it is allowed. */
    suspend fun who(key: AwsKey, region: String): AwsWho {
        val n = call(key, region, AwsCatalog.STS, AwsAsk.Query("GetCallerIdentity", "2011-06-15"))
        val arn = n.str("GetCallerIdentityResult.Arn").orEmpty()
        val account = n.str("GetCallerIdentityResult.Account").orEmpty()
        if (account.isEmpty()) throw AwsException(0, "", "AWS answered without saying whose key it is")
        val alias = try {
            call(key, region, AwsCatalog.IAM, AwsAsk.Query("ListAccountAliases", "2010-05-08")).str("ListAccountAliasesResult.AccountAliases.member").orEmpty()
        } catch (e: AwsException) { "" }
        // "user/path/name", "assumed-role/RoleName/session" or "root".
        val tail = arn.substringAfterLast(':')
        val user = when {
            tail.isEmpty() || tail == "root" -> "root"
            tail.startsWith("assumed-role/") -> tail.split('/').getOrNull(1) ?: "role"
            else -> tail.substringAfterLast('/')
        }
        return AwsWho(account, arn, user, alias)
    }

    /** The rows of one list, up to six pages of it. */
    suspend fun rows(key: AwsKey, region: String, list: AwsList): List<AwsRow> {
        val out = ArrayList<AwsRow>()
        var mark: String? = null
        for (page in 1..6) {
            val node = call(key, region, list.place, list.ask, list.page?.send?.takeIf { mark != null }, mark)
            val found = if (list.rows.isEmpty()) listOf(node) else node.all(list.rows)
            found.forEach { r ->
                val title = list.name(r) ?: return@forEach
                val k = (if (list.key.isEmpty()) null else r.str(list.key)) ?: title
                out += AwsRow(k, title, list.line.mapNotNull { p -> r.str(p)?.let { p.substringBefore('.') to it } }, r)
            }
            mark = list.page?.let { node.str(it.read) } ?: break
        }
        return out
    }

    /** One row read in full, for a list that has more to say of a row than the list gave. */
    suspend fun open(key: AwsKey, region: String, list: AwsList, rowKey: String): AwsNode? =
        list.open?.invoke({ a -> call(key, region, list.place, a) }, rowKey)

    private val NOT_IN_USE = setOf("AWSOrganizationsNotInUseException")

    /** Every list of [lists] read together. One that fails says why and leaves the rest standing. */
    suspend fun survey(key: AwsKey, region: String, lists: List<AwsList> = AwsCatalog.LISTS): Map<String, AwsPart> = coroutineScope {
        lists.map { l ->
            async {
                l.id to try { AwsPart(rows(key, region, l)) } catch (e: AwsException) {
                    if (e.badKey) throw e
                    // An account outside any organization simply has no other accounts to list.
                    if (e.code in NOT_IN_USE) return@async l.id to AwsPart(emptyList())
                    AwsPart(null, e.message, e.refused)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                    // An answer in a shape the app didn't expect costs that one list, not the page.
                    AwsPart(null, "The app couldn't read AWS's answer for ${l.title}" + (e.message?.let { ": $it" } ?: "."))
                }
            }
        }.awaitAll().toMap()
    }

    /** The files and folders right under [prefix] in a bucket, the first thousand. A bucket in another Region is asked there. */
    suspend fun files(key: AwsKey, region: String, bucket: String, prefix: String): AwsFiles {
        val query = buildList {
            add("list-type" to "2"); add("delimiter" to "/"); add("max-keys" to "1000")
            if (prefix.isNotEmpty()) add("prefix" to prefix)
        }
        var at = region
        val node = try { call(key, at, AwsCatalog.S3, AwsAsk.Rest("/$bucket", query)) } catch (e: AwsException) {
            if (e.region.isEmpty() || e.region == at) throw e
            at = e.region
            call(key, at, AwsCatalog.S3, AwsAsk.Rest("/$bucket", query))
        }
        val files = node.all("Contents").mapNotNull { f ->
            val k = f.str("Key") ?: return@mapNotNull null
            if (k == prefix) null else AwsFile(k, f.str("Size")?.toLongOrNull() ?: 0, f.str("LastModified").orEmpty(), f.str("StorageClass").orEmpty())
        }
        return AwsFiles(files.sortedBy { it.key.lowercase() }, node.all("CommonPrefixes").mapNotNull { it.str("Prefix") }.sortedBy { it.lowercase() }, node.str("IsTruncated") == "true", at)
    }

    /** A link to one file that works for [seconds] and then stops. Made here: nothing is sent to AWS for it. */
    fun link(key: AwsKey, region: String, bucket: String, file: String, seconds: Int): String =
        AwsSign.presign(key, "s3.$region.amazonaws.com", AwsSign.path("/$bucket/$file"), region, AwsSign.amzDate(clock()), seconds)

    /** One question, signed and sent. [send] and [mark] ask for the next page of a list. */
    suspend fun call(key: AwsKey, region: String, place: AwsPlace, ask: AwsAsk, send: String? = null, mark: String? = null): AwsNode {
        val host = place.global ?: "${place.host}.$region.amazonaws.com"
        val signedIn = if (place.global != null) "us-east-1" else region
        val more = if (send != null && mark != null) send to mark else null
        val extra = LinkedHashMap<String, String>()
        extra["Accept"] = "*/*"
        var method = "GET"
        var path = "/"
        var query = ""
        var body: String? = null
        when (ask) {
            is AwsAsk.Query -> {
                method = "POST"
                body = AwsSign.query(listOf("Action" to ask.action, "Version" to ask.version) + ask.params.toList() + listOfNotNull(more))
                extra["Content-Type"] = "application/x-www-form-urlencoded; charset=utf-8"
            }
            is AwsAsk.Target -> {
                method = "POST"
                body = JsonObject((ask.body + listOfNotNull(more)).mapValues { (_, v) ->
                    when (v) { is Boolean -> JsonPrimitive(v); is Number -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) }
                }).toString()
                extra["Content-Type"] = "application/x-amz-json-${ask.version}"
                extra["X-Amz-Target"] = ask.target
            }
            is AwsAsk.Rest -> {
                path = ask.path
                query = AwsSign.query(ask.query + listOfNotNull(more))
            }
        }
        val sent = AwsSign.path(path)
        val headers = AwsSign.headers(key, method, host, sent, query, body.orEmpty(), signedIn, place.sign, AwsSign.amzDate(clock()), extra)
        val r = try {
            http.request(method, "https://$host$sent" + (if (query.isEmpty()) "" else "?$query"), body, headers, extra["Content-Type"] ?: "application/json")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            throw AwsException(0, "", requestFailed("AWS", e))
        }
        val node = AwsNode.parse(r.body)
        if (r.status in 200..299) return node ?: throw AwsException(r.status, "", "AWS answered in a form the app couldn't read.")
        val code = node?.find("Code")?.text?.takeIf { it.isNotBlank() } ?: node?.str("__type")?.substringAfterLast('#')
            ?: r.headers["x-amzn-errortype"]?.substringBefore(':').orEmpty()
        val said = node?.find("Message")?.text
        throw AwsException(r.status, code, httpFail("AWS", r.status, listOfNotNull(code.takeIf { it.isNotBlank() }, said?.takeIf { it.isNotBlank() }).joinToString(": "), plain(code, r.status)),
            r.headers["x-amz-bucket-region"] ?: node?.find("Region")?.text.orEmpty())
    }

    private fun plain(code: String, status: Int): String? = when {
        code == "SignatureDoesNotMatch" || code == "InvalidSignatureException" -> "The secret access key doesn't belong to this access key ID"
        code in AwsException.BAD_KEY -> "AWS doesn't know this access key. It may have been deleted or made inactive"
        code.startsWith("ExpiredToken") || code == "TokenRefreshRequired" -> "This temporary key has run out"
        code == "RequestExpired" || code == "RequestTimeTooSkewed" -> "AWS refused the time on the request. Check this device's clock"
        code.contains("AccessDenied", true) || code.contains("Unauthorized", true) || code.contains("NotAuthorized", true) -> "This key isn't allowed to read this"
        code == "OptInRequired" || code == "SubscriptionRequired" -> "The account doesn't use this service"
        code.contains("Throttl", true) || status == 429 -> "Too many requests in a short time. Wait a minute"
        else -> null
    }
}

/**
 * The optional AWS connection: read an account with an access key. The Region the pages read is kept
 * as the session's organization, and the account's 12 digits as what the key reaches.
 */
class AwsAccount(vault: Vault, http: Http?) : KeyAccount(vault, Vault.AWS_FILE, http != null) {
    val client: AwsClient? = if (http != null) AwsClient(http) else null

    /** Signs in with what was pasted or typed: an access key ID and its secret, and a Region when one is there. AWS is asked whose key it is before it's kept. */
    suspend fun signIn(raw: String): SignInResult {
        val c = client ?: return SignInResult.Failed("AWS isn't available here.")
        val paste = AwsPaste.read(raw) ?: return SignInResult.Failed("That needs an access key ID (it starts with AKIA or ASIA) and its 40-character secret access key.")
        val region = paste.region.ifBlank { region() }
        val who = try { c.who(paste.key, region) } catch (e: AwsException) { return SignInResult.Failed(e.message ?: "AWS didn't answer.") }
        val name = if (who.alias.isBlank()) who.user else "${who.user} · ${who.alias}"
        keep(paste.key.pack(), name, region, who.account, listOf(who.account))
        return SignInResult.Done(name)
    }

    fun key(): AwsKey? = token()?.let(AwsKey::unpack)

    /** The key that reaches the account with these 12 digits, else the one in use. */
    fun key(account: String): AwsKey? = token(account)?.let(AwsKey::unpack)

    /** True when [id] is the access key ID of one of the accounts signed in. */
    fun holdsId(id: String): Boolean = id.isNotBlank() && tokens().any { AwsKey.unpack(it)?.id == id.trim() }

    fun region(): String = orgId() ?: DEFAULT_REGION

    /** Reads another Region with the same key. */
    fun useRegion(region: String) {
        val s = state.value as? KeyState.SignedIn ?: return
        if (AwsPaste.REGION.matches(region)) useOrg(region, s.orgName)
    }

    companion object {
        const val DEFAULT_REGION = "us-east-1"
        /** Where an IAM user makes an access key. */
        const val NEW_KEY_URL = "https://console.aws.amazon.com/iam/home#/security_credentials"
    }
}

/** A saved set's way back to AWS, kept in its remote ID: "aws:<list>:<region>:<account>/<key>". */
class AwsRemote(val list: String, val region: String, val account: String, val key: String) {
    val id: String get() = "aws:$list:$region:$account/$key"

    companion object {
        fun parse(id: String): AwsRemote? {
            if (!id.startsWith("aws:")) return null
            val parts = id.removePrefix("aws:").split(':', limit = 3)
            if (parts.size != 3) return null
            val account = parts[2].substringBefore('/', "")
            val key = parts[2].substringAfter('/', "")
            return if (parts[0].isEmpty() || account.isEmpty() || key.isEmpty()) null else AwsRemote(parts[0], parts[1], account, key)
        }
    }
}
