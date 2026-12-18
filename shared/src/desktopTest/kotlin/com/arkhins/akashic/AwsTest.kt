package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.AwsAccount
import com.arkhins.akashic.sync.AwsCatalog
import com.arkhins.akashic.sync.AwsClient
import com.arkhins.akashic.sync.AwsException
import com.arkhins.akashic.sync.AwsKey
import com.arkhins.akashic.sync.AwsNode
import com.arkhins.akashic.sync.AwsPaste
import com.arkhins.akashic.sync.AwsRemote
import com.arkhins.akashic.sync.AwsSign
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * AWS as the app reads it. The signing is checked against the examples AWS publishes (its own example
 * key, which opens nothing), and every request the app makes goes to a fake AWS that works its
 * signature out again by itself, with Java's own SHA-256 and HMAC, and refuses one that doesn't match.
 * ZZ data only; nothing here reaches AWS.
 */
class AwsTest {
    /** A fake AWS: checks each request's signature as a server would, then answers with ZZ data. */
    class FakeAws : Http {
        /** Every question asked, as "service what". */
        val asked: MutableList<String> = java.util.Collections.synchronizedList(ArrayList<String>())

        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "{}")

        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            val h = headers.mapKeys { it.key.lowercase() }
            val json = h["x-amz-target"] != null
            fun no(status: Int, code: String, said: String, extra: Map<String, String> = emptyMap(), more: String = "") =
                if (json) HttpResponse(status, """{"__type":"com.amazonaws.zz#$code","Message":"$said"}""", extra)
                else HttpResponse(status, "<ErrorResponse><Error><Type>Sender</Type><Code>$code</Code><Message>$said</Message>$more</Error><RequestId>zz</RequestId></ErrorResponse>", extra)

            val scope = Regex("AWS4-HMAC-SHA256 Credential=([A-Z0-9]+)/(\\d{8})/([a-z0-9-]+)/([a-z0-9-]+)/aws4_request,SignedHeaders=([a-z0-9;-]+),Signature=([0-9a-f]{64})")
                .matchEntire(h["authorization"].orEmpty()) ?: return no(403, "IncompleteSignature", "The Authorization header is not in the form AWS takes.")
            val (id, day, region, service, names, signature) = scope.destructured
            val secret = SECRETS[id] ?: return no(403, "InvalidClientTokenId", "The security token included in the request is invalid.")
            val rest = url.removePrefix("https://")
            val host = rest.substringBefore('/')
            val path = "/" + rest.substringAfter('/', "").substringBefore('?')
            val query = rest.substringAfter('?', "")
            val bad = wrong(method, host, path, query, body.orEmpty(), h, secret, day, region, service, names, signature)
            if (bad != null) return no(403, "SignatureDoesNotMatch", bad)
            if (id == TEMP.id && h["x-amz-security-token"] != TEMP.session) return no(403, "InvalidClientTokenId", "The security token included in the request is invalid.")
            if (id == GONE.id) return no(403, "ExpiredToken", "The security token included in the request is expired")

            val action = Regex("(?:^|&)Action=([A-Za-z0-9]+)").find(body.orEmpty())?.groupValues?.get(1)
            val what = h["x-amz-target"]?.substringAfterLast('.') ?: action ?: "$method $path"
            asked += "$service $what"
            val narrow = id == NARROW.id
            val account = if (narrow) "444455556666" else "111122223333"
            fun ok(text: String) = HttpResponse(200, text)
            val denied = no(if (json) 400 else 403, if (json) "AccessDeniedException" else "AccessDenied", "User is not authorized to perform this action")
            val said = body.orEmpty()

            return when ("$service $what") {
                "sts GetCallerIdentity" -> {
                    val arn = when (id) {
                        NARROW.id -> "arn:aws:iam::$account:user/zz-reader"
                        TEMP.id -> "arn:aws:sts::$account:assumed-role/zz-admin-role/zz-session"
                        else -> "arn:aws:iam::$account:user/zz/team/zz-deploy"
                    }
                    ok("""<GetCallerIdentityResponse xmlns="https://sts.amazonaws.com/doc/2011-06-15/"><GetCallerIdentityResult><Arn>$arn</Arn><UserId>AIDAZZ0001</UserId><Account>$account</Account></GetCallerIdentityResult><ResponseMetadata><RequestId>zz</RequestId></ResponseMetadata></GetCallerIdentityResponse>""")
                }
                "iam ListAccountAliases" -> if (narrow) denied else ok("<ListAccountAliasesResponse><ListAccountAliasesResult><AccountAliases><member>zz-studio</member></AccountAliases><IsTruncated>false</IsTruncated></ListAccountAliasesResult></ListAccountAliasesResponse>")
                // Two pages: the second is asked for with the mark the first gave.
                "iam ListUsers" -> if (narrow) denied else if ("Marker=zzpage2" in said) ok("""<ListUsersResponse><ListUsersResult><Users>
                    <member><UserName>zz-ci</UserName><Arn>arn:aws:iam::$account:user/zz-ci</Arn><CreateDate>2026-03-02T08:00:00Z</CreateDate></member>
                    </Users><IsTruncated>false</IsTruncated></ListUsersResult></ListUsersResponse>""")
                else ok("""<ListUsersResponse><ListUsersResult><Users>
                    <member><Path>/zz/team/</Path><UserName>zz-deploy</UserName><Arn>arn:aws:iam::$account:user/zz/team/zz-deploy</Arn><CreateDate>2026-01-05T08:00:00Z</CreateDate><PasswordLastUsed>2026-12-16T09:30:00Z</PasswordLastUsed></member>
                    </Users><IsTruncated>true</IsTruncated><Marker>zzpage2</Marker></ListUsersResult></ListUsersResponse>""")
                "iam ListAccessKeys" -> ok("""<ListAccessKeysResponse><ListAccessKeysResult><AccessKeyMetadata>
                    <member><UserName>${if ("UserName=zz-ci" in said) "zz-ci" else "zz-deploy"}</UserName><AccessKeyId>${KEY.id}</AccessKeyId><Status>Active</Status><CreateDate>2026-06-01T10:00:00Z</CreateDate></member>
                    <member><UserName>zz-deploy</UserName><AccessKeyId>AKIAZZZZOLDKEY000001</AccessKeyId><Status>Inactive</Status><CreateDate>2025-02-01T10:00:00Z</CreateDate></member>
                    </AccessKeyMetadata><IsTruncated>false</IsTruncated></ListAccessKeysResult></ListAccessKeysResponse>""")
                "iam GetAccessKeyLastUsed" -> ok("<GetAccessKeyLastUsedResponse><GetAccessKeyLastUsedResult><UserName>zz-deploy</UserName><AccessKeyLastUsed><LastUsedDate>2026-12-17T11:00:00Z</LastUsedDate><ServiceName>s3</ServiceName><Region>us-east-1</Region></AccessKeyLastUsed></GetAccessKeyLastUsedResult></GetAccessKeyLastUsedResponse>")
                "iam ListRoles" -> ok("<ListRolesResponse><ListRolesResult><Roles><member><RoleName>zz-lambda-role</RoleName><Arn>arn:aws:iam::$account:role/zz-lambda-role</Arn><Description>Runs the ZZ functions</Description><CreateDate>2026-02-01T10:00:00Z</CreateDate></member></Roles><IsTruncated>false</IsTruncated></ListRolesResult></ListRolesResponse>")
                "iam ListServiceSpecificCredentials" -> ok("<ListServiceSpecificCredentialsResponse><ListServiceSpecificCredentialsResult><ServiceSpecificCredentials><member><ServiceName>codecommit.amazonaws.com</ServiceName><ServiceUserName>zz-deploy-at-$account</ServiceUserName><ServiceSpecificCredentialId>ACCAZZ0000000001</ServiceSpecificCredentialId><Status>Active</Status><CreateDate>2026-04-01T10:00:00Z</CreateDate></member></ServiceSpecificCredentials></ListServiceSpecificCredentialsResult></ListServiceSpecificCredentialsResponse>")
                "iam ListMFADevices" -> ok("<ListMFADevicesResponse><ListMFADevicesResult><MFADevices><member><UserName>zz-deploy</UserName><SerialNumber>arn:aws:iam::$account:mfa/zz-phone</SerialNumber><EnableDate>2026-01-06T10:00:00Z</EnableDate></member></MFADevices><IsTruncated>false</IsTruncated></ListMFADevicesResult></ListMFADevicesResponse>")
                "organizations ListAccounts" -> if (narrow) denied else ok("""{"Accounts":[{"Id":"111122223333","Name":"ZZ Studio","Status":"ACTIVE","JoinedTimestamp":1.7E9},{"Id":"444455556666","Name":"ZZ Sandbox","Status":"ACTIVE","JoinedTimestamp":1.75E9}]}""")

                "ec2 DescribeKeyPairs" -> ok("<DescribeKeyPairsResponse><requestId>zz</requestId><keySet><item><keyPairId>key-0zz0001</keyPairId><keyName>zz-key</keyName><keyType>ed25519</keyType><keyFingerprint>zz:00:zz:01</keyFingerprint><createTime>2026-11-01T10:00:00.000Z</createTime></item></keySet></DescribeKeyPairsResponse>")
                "cloudfront GET /2020-05-31/public-key" -> ok("<PublicKeyList><MaxItems>100</MaxItems><Quantity>1</Quantity><Items><PublicKeySummary><Id>K2ZZ0001</Id><Name>zz-signing</Name><CreatedTime>2026-10-01T00:00:00Z</CreatedTime></PublicKeySummary></Items></PublicKeyList>")
                "kms ListAliases" -> ok("""{"Aliases":[{"AliasName":"alias/zz-app","TargetKeyId":"zz000000-0000-0000-0000-000000000001","CreationDate":1.7E9}],"Truncated":false}""")
                "acm ListCertificates" -> ok("""{"CertificateSummaryList":[{"CertificateArn":"arn:aws:acm:$region:$account:certificate/zz-0001","DomainName":"zz-example.com","Status":"ISSUED","Type":"AMAZON_ISSUED","NotAfter":1.8E9}]}""")

                "secretsmanager ListSecrets" -> if (narrow) denied else ok("""{"SecretList":[
                    {"ARN":"arn:aws:secretsmanager:$region:$account:secret:zz/prod/stripe-AbCdEf","Name":"zz/prod/stripe","Description":"ZZ payments","LastChangedDate":1.7E9},
                    {"ARN":"arn:aws:secretsmanager:$region:$account:secret:zz/prod/webhook-GhIjKl","Name":"zz/prod/webhook"}]}""")
                "secretsmanager GetSecretValue" -> if ("zz/prod/stripe" in said) ok("""{"Name":"zz/prod/stripe","SecretString":"{\"ZZ_STRIPE_KEY\":\"zz-stripe-0001\",\"ZZ_STRIPE_HOOK\":\"zz-hook-0001\"}","VersionId":"zz"}""")
                else ok("""{"Name":"zz/prod/webhook","SecretString":"zz-webhook-plain-0001","VersionId":"zz"}""")
                "ssm DescribeParameters" -> ok("""{"Parameters":[{"Name":"/zz/prod/DATABASE_URL","Type":"SecureString","LastModifiedDate":1.7E9},{"Name":"/zz/prod/MODE","Type":"String"}]}""")
                "ssm GetParameter" -> if ("DATABASE_URL" in said) ok("""{"Parameter":{"Name":"/zz/prod/DATABASE_URL","Type":"SecureString","Value":"postgres://zz:zz@db.zz-example.com/zz","Version":3}}""")
                else ok("""{"Parameter":{"Name":"/zz/prod/MODE","Type":"String","Value":"live","Version":1}}""")
                "lambda GET /2015-03-31/functions/" -> ok("""{"Functions":[$LAMBDA],"NextMarker":null}""")
                "lambda GET /2015-03-31/functions/zz-api/configuration" -> ok(LAMBDA)
                "amplify GET /apps" -> ok("""{"apps":[{"appId":"dzzamp0001","name":"zz-web","defaultDomain":"dzzamp0001.amplifyapp.com","platform":"WEB_COMPUTE","environmentVariables":{"ZZ_PUBLIC_URL":"https://zz-example.com","ZZ_TOKEN":"zz-token-0001"}}]}""")
                "apprunner ListServices" -> ok("""{"ServiceSummaryList":[{"ServiceName":"zz-runner","ServiceArn":"arn:aws:apprunner:$region:$account:service/zz-runner/zz0001","ServiceUrl":"zz0001.$region.awsapprunner.com","Status":"RUNNING"}]}""")
                "apprunner DescribeService" -> ok("""{"Service":{"ServiceName":"zz-runner","SourceConfiguration":{"ImageRepository":{"ImageConfiguration":{"Port":"8080","RuntimeEnvironmentVariables":{"ZZ_PORT":"8080","ZZ_SECRET":"zz-secret-0001"}}}}}}""")
                "apigateway GET /apikeys" -> ok("""{"item":[{"id":"zzkey0001","name":"zz-partner","value":"zzApiKeyValue0001","enabled":true,"createdDate":1.7E9}]}""")
                "cognito-idp ListUserPools" -> ok("""{"UserPools":[{"Id":"${region}_ZZ0001","Name":"zz-users","CreationDate":1.7E9}]}""")
                "cognito-idp ListUserPoolClients" -> ok("""{"UserPoolClients":[{"ClientId":"zzclient0001","ClientName":"zz-web","UserPoolId":"${region}_ZZ0001"}]}""")
                "cognito-idp DescribeUserPoolClient" -> ok("""{"UserPoolClient":{"ClientId":"zzclient0001","ClientName":"zz-web","ClientSecret":"zz-client-secret-0001"}}""")

                "s3 GET /" -> ok("""<?xml version="1.0" encoding="UTF-8"?>
                    <ListAllMyBucketsResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/"><Owner><ID>zz</ID></Owner><Buckets>
                    <Bucket><Name>zz-files</Name><CreationDate>2026-01-05T00:00:00.000Z</CreationDate><BucketRegion>us-east-1</BucketRegion></Bucket>
                    <Bucket><Name>zz-backups</Name><CreationDate>2026-02-10T00:00:00.000Z</CreationDate><BucketRegion>eu-west-1</BucketRegion></Bucket>
                    <Bucket><Name>zz-logs</Name><CreationDate>2026-03-15T00:00:00.000Z</CreationDate><BucketRegion>ap-south-1</BucketRegion></Bucket>
                    </Buckets></ListAllMyBucketsResult>""")
                "s3 GET /zz-files" -> if ("prefix=img%2F" in query) ok("""<ListBucketResult><Name>zz-files</Name><Prefix>img/</Prefix><IsTruncated>false</IsTruncated>
                    <Contents><Key>img/</Key><LastModified>2026-12-01T09:00:00.000Z</LastModified><Size>0</Size><StorageClass>STANDARD</StorageClass></Contents>
                    <Contents><Key>img/zz-logo.png</Key><LastModified>2026-12-02T09:00:00.000Z</LastModified><Size>20480</Size><StorageClass>STANDARD</StorageClass></Contents>
                    </ListBucketResult>""")
                else ok("""<ListBucketResult><Name>zz-files</Name><Prefix></Prefix><IsTruncated>false</IsTruncated>
                    <Contents><Key>zz-report.pdf</Key><LastModified>2026-12-10T09:00:00.000Z</LastModified><Size>482133</Size><StorageClass>STANDARD</StorageClass></Contents>
                    <Contents><Key>ZZ notes &amp; more.txt</Key><LastModified>2026-12-11T09:00:00.000Z</LastModified><Size>1200</Size><StorageClass>STANDARD_IA</StorageClass></Contents>
                    <CommonPrefixes><Prefix>img/</Prefix></CommonPrefixes></ListBucketResult>""")
                // A bucket asked for in the wrong Region: S3 says where it is, one of two ways.
                "s3 GET /zz-backups" -> if (region != "eu-west-1") no(301, "PermanentRedirect", "The bucket you are attempting to access must be addressed using the specified endpoint.", mapOf("x-amz-bucket-region" to "eu-west-1"))
                else ok("<ListBucketResult><Name>zz-backups</Name><IsTruncated>true</IsTruncated><Contents><Key>zz-2026-12.zip</Key><LastModified>2026-12-15T02:00:00.000Z</LastModified><Size>73400320</Size><StorageClass>GLACIER_IR</StorageClass></Contents></ListBucketResult>")
                "s3 GET /zz-logs" -> if (region != "ap-south-1") no(400, "AuthorizationHeaderMalformed", "The authorization header is malformed; the region is wrong", more = "<Region>ap-south-1</Region>")
                else ok("<ListBucketResult><Name>zz-logs</Name><IsTruncated>false</IsTruncated></ListBucketResult>")
                "rds DescribeDBInstances" -> ok("<DescribeDBInstancesResponse><DescribeDBInstancesResult><DBInstances><DBInstance><DBInstanceIdentifier>zz-db</DBInstanceIdentifier><Engine>postgres</Engine><DBInstanceStatus>available</DBInstanceStatus><MasterUsername>zzadmin</MasterUsername><DBName>zz</DBName><Endpoint><Address>zz-db.zz0001.$region.rds.amazonaws.com</Address><Port>5432</Port></Endpoint></DBInstance></DBInstances></DescribeDBInstancesResult></DescribeDBInstancesResponse>")
                "dynamodb ListTables" -> ok("""{"TableNames":["zz-sessions","zz-orders"]}""")
                "dynamodb DescribeTable" -> ok("""{"Table":{"TableName":"zz-sessions","TableStatus":"ACTIVE","ItemCount":42,"TableArn":"arn:aws:dynamodb:$region:$account:table/zz-sessions"}}""")
                "sqs ListQueues" -> ok("""{"QueueUrls":["https://sqs.$region.amazonaws.com/$account/zz-jobs"]}""")
                "sns ListTopics" -> ok("<ListTopicsResponse><ListTopicsResult><Topics><member><TopicArn>arn:aws:sns:$region:$account:zz-alerts</TopicArn></member></Topics></ListTopicsResult></ListTopicsResponse>")
                "ecr DescribeRepositories" -> ok("""{"repositories":[{"repositoryName":"zz-api","repositoryUri":"$account.dkr.ecr.$region.amazonaws.com/zz-api","createdAt":1.7E9}]}""")

                "ses GET /v2/email/account" -> ok("""{"ProductionAccessEnabled":true,"SendingEnabled":true,"EnforcementStatus":"HEALTHY","SendQuota":{"Max24HourSend":50000.0,"MaxSendRate":14.0,"SentLast24Hours":120.0}}""")
                "ses GET /v2/email/identities" -> ok("""{"EmailIdentities":[{"IdentityName":"zz-example.com","IdentityType":"DOMAIN","SendingEnabled":true,"VerificationStatus":"SUCCESS"},{"IdentityName":"hello@zz-example.com","IdentityType":"EMAIL_ADDRESS","SendingEnabled":true,"VerificationStatus":"SUCCESS"}]}""")
                "ses GET /v2/email/identities/zz-example.com" -> ok("""{"IdentityType":"DOMAIN","VerifiedForSendingStatus":true,"DkimAttributes":{"SigningEnabled":true,"Status":"SUCCESS","Tokens":["zzdkim1","zzdkim2","zzdkim3"]},"MailFromAttributes":{"MailFromDomain":"mail.zz-example.com","MailFromDomainStatus":"SUCCESS"}}""")
                // An address in the path travels with its @ escaped.
                "ses GET /v2/email/identities/hello%40zz-example.com" -> ok("""{"IdentityType":"EMAIL_ADDRESS","VerifiedForSendingStatus":true}""")

                "ec2 DescribeInstances" -> ok("<DescribeInstancesResponse><reservationSet><item><instancesSet><item><instanceId>i-0zz0001</instanceId><instanceType>t4g.small</instanceType><instanceState><code>16</code><name>running</name></instanceState><dnsName>ec2-192-0-2-10.compute-1.amazonaws.com</dnsName><ipAddress>192.0.2.10</ipAddress><keyName>zz-key</keyName><tagSet><item><key>Env</key><value>prod</value></item><item><key>Name</key><value>zz-web</value></item></tagSet></item></instancesSet></item></reservationSet></DescribeInstancesResponse>")
                "lightsail GetInstances" -> if (narrow) no(400, "OptInRequired", "The account is not signed up for this service") else ok("""{"instances":[{"name":"zz-box","blueprintName":"Ubuntu","state":{"name":"running"},"publicIpAddress":"192.0.2.20","username":"ubuntu","sshKeyName":"zz-key"}]}""")
                "ecs ListClusters" -> ok("""{"clusterArns":["arn:aws:ecs:$region:$account:cluster/zz-cluster"]}""")

                "route53 GET /2013-04-01/hostedzone" -> ok("<ListHostedZonesResponse><HostedZones><HostedZone><Id>/hostedzone/Z0ZZ0001</Id><Name>zz-example.com.</Name><Config><Comment>ZZ main</Comment><PrivateZone>false</PrivateZone></Config><ResourceRecordSetCount>2</ResourceRecordSetCount></HostedZone></HostedZones><IsTruncated>false</IsTruncated></ListHostedZonesResponse>")
                "route53 GET /2013-04-01/hostedzone/Z0ZZ0001/rrset" -> ok("<ListResourceRecordSetsResponse><ResourceRecordSets><ResourceRecordSet><Name>zz-example.com.</Name><Type>A</Type><TTL>300</TTL><ResourceRecords><ResourceRecord><Value>192.0.2.10</Value></ResourceRecord></ResourceRecords></ResourceRecordSet><ResourceRecordSet><Name>zz-example.com.</Name><Type>MX</Type><TTL>3600</TTL><ResourceRecords><ResourceRecord><Value>10 mx.zz-mail.test</Value></ResourceRecord></ResourceRecords></ResourceRecordSet></ResourceRecordSets><IsTruncated>false</IsTruncated></ListResourceRecordSetsResponse>")
                "route53domains ListDomains" -> ok("""{"Domains":[{"DomainName":"zz-example.com","AutoRenew":true,"Expiry":1.8E9}]}""")
                "cloudfront GET /2020-05-31/distribution" -> ok("<DistributionList><Marker></Marker><MaxItems>100</MaxItems><IsTruncated>false</IsTruncated><Quantity>1</Quantity><Items><DistributionSummary><Id>E1ZZ0001</Id><Status>Deployed</Status><DomainName>dzz0001.cloudfront.net</DomainName><Aliases><Quantity>1</Quantity><Items><CNAME>cdn.zz-example.com</CNAME></Items></Aliases></DistributionSummary></Items></DistributionList>")
                else -> no(400, "UnknownOperationException", "The fake AWS has no answer for $service $what")
            }
        }

        companion object {
            private const val LAMBDA = """{"FunctionName":"zz-api","FunctionArn":"arn:aws:lambda:us-east-1:111122223333:function:zz-api","Runtime":"nodejs22.x","LastModified":"2026-12-01T10:00:00.000+0000","Environment":{"Variables":{"ZZ_API_URL":"https://api.zz-example.com","ZZ_STRIPE_KEY":"zz-stripe-0001","ZZ_MODE":"live"}}}"""

            /** Where each service answers, as the name its requests are signed for. */
            private fun signedFor(host: String): String = when (val first = host.substringBefore('.')) { "email" -> "ses"; "api" -> "ecr"; else -> first }

            private fun sha(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
            private fun mac(key: ByteArray, text: String): ByteArray =
                javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256")) }.doFinal(text.toByteArray())
            private fun once(part: String) = java.net.URLEncoder.encode(part, "UTF-8").replace("+", "%20").replace("*", "%2A").replace("%7E", "~")

            /**
             * Signature Version 4 worked out from the request as it arrived, the way AWS's description gives
             * it for a server, with none of the app's own code. Null when the signature is right, else what is wrong.
             */
            fun wrong(
                method: String, host: String, path: String, query: String, body: String, h: Map<String, String>,
                secret: String, day: String, region: String, service: String, names: String, signature: String,
            ): String? {
                if (service != signedFor(host)) return "Signed for $service, sent to $host"
                // A service with one address for every Region is signed for us-east-1; the rest for the Region in the address.
                val regional = host.removeSuffix(".amazonaws.com").substringAfterLast('.', "")
                if (region != regional.ifEmpty { "us-east-1" }) return "Signed for $region, sent to $host"
                val date = h["x-amz-date"] ?: return "No x-amz-date"
                if (!Regex("\\d{8}T\\d{6}Z").matches(date) || !date.startsWith(day)) return "The date and the day signed for differ"
                val hash = sha(body.toByteArray())
                if (h["x-amz-content-sha256"] != hash) return "The hash sent isn't the body's"
                val signed = names.split(';')
                if (signed != signed.sorted() || "host" !in signed) return "The signed headers aren't in order, or leave the host out"
                h.keys.filter { it.startsWith("x-amz-") }.forEach { if (it !in signed) return "$it was sent and not signed" }
                val headers = StringBuilder()
                for (n in signed) headers.append(n).append(':').append((if (n == "host") host else h[n] ?: return "$n was signed and not sent").trim()).append('\n')
                val canonicalPath = if (service == "s3") path else path.split('/').joinToString("/") { once(it) }
                val canonicalQuery = query.split('&').filter { it.isNotEmpty() }.map { it.substringBefore('=') to it.substringAfter('=', "") }
                    .sortedWith(compareBy({ it.first }, { it.second })).joinToString("&") { "${it.first}=${it.second}" }
                val canonical = "$method\n$canonicalPath\n$canonicalQuery\n$headers\n$names\n$hash"
                val key = mac(mac(mac(mac("AWS4$secret".toByteArray(), day), region), service), "aws4_request")
                val want = mac(key, "AWS4-HMAC-SHA256\n$date\n$day/$region/$service/aws4_request\n${sha(canonical.toByteArray())}").joinToString("") { "%02x".format(it) }
                return if (want == signature) null else "The request signature we calculated does not match the signature you provided."
            }

            /** A presigned link checked the same way: null when its signature is right. */
            fun wrongLink(url: String, secret: String): String? {
                val rest = url.removePrefix("https://")
                val host = rest.substringBefore('/')
                val path = "/" + rest.substringAfter('/').substringBefore('?')
                val params = rest.substringAfter('?').split('&').map { it.substringBefore('=') to it.substringAfter('=') }
                val signature = params.firstOrNull { it.first == "X-Amz-Signature" }?.second ?: return "No signature"
                val q = params.filter { it.first != "X-Amz-Signature" }.sortedBy { it.first }
                val date = q.first { it.first == "X-Amz-Date" }.second
                val scope = java.net.URLDecoder.decode(q.first { it.first == "X-Amz-Credential" }.second, "UTF-8").substringAfter('/')
                val (day, region, service) = scope.split('/')
                val canonical = "GET\n$path\n${q.joinToString("&") { "${it.first}=${it.second}" }}\nhost:$host\n\nhost\nUNSIGNED-PAYLOAD"
                val key = mac(mac(mac(mac("AWS4$secret".toByteArray(), day), region), service), "aws4_request")
                val want = mac(key, "AWS4-HMAC-SHA256\n$date\n$scope\n${sha(canonical.toByteArray())}").joinToString("") { "%02x".format(it) }
                return if (want == signature) null else "The link's signature is wrong"
            }

            /** The key AWS prints in its own documentation. It opens nothing. */
            val KEY = AwsKey("AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY")
            /** A key in a second account that may read little. */
            val NARROW = AwsKey("AKIAZZZZNARROW000001", "zzNarrowSecret".padEnd(40, '0'))
            /** A temporary key, which needs its session token. */
            val TEMP = AwsKey("ASIAZZZZTEMP00000001", "zzTempSecret".padEnd(40, '1'), "zzSession".padEnd(120, 'A'))
            /** A temporary key that has run out. */
            val GONE = AwsKey("ASIAZZZZGONE00000001", "zzGoneSecret".padEnd(40, '2'), "zzOldSession".padEnd(120, 'B'))
            val SECRETS = listOf(KEY, NARROW, TEMP, GONE).associate { it.id to it.secret }

            /** A key as a credentials file has it. */
            fun file(k: AwsKey, region: String = ""): String = "[default]\naws_access_key_id = ${k.id}\naws_secret_access_key = ${k.secret}\n" +
                (if (k.session.isEmpty()) "" else "aws_session_token = ${k.session}\n") + (if (region.isEmpty()) "" else "region = $region\n")
        }
    }

    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private val key = FakeAws.KEY
    private val east = "us-east-1"
    private fun list(id: String) = AwsCatalog.of(id) ?: error("No list $id")

    // ---- the signing, against what AWS publishes ----

    @Test fun aKeyWrittenAsNameEqualsValueIsRead() {
        val id = "AKIAIOSFODNN7EXAMPLE"; val secret = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY"
        for (raw in listOf("ID=$id\nSECRET=$secret", "id: $id\nsecret: $secret", "Access key ID=$id\r\nSecret access key=$secret\r\n")) {
            val k = com.arkhins.akashic.sync.AwsPaste.read(raw)?.key
            kotlin.test.assertEquals(id, k?.id, raw)
            kotlin.test.assertEquals(secret, k?.secret, raw)
        }
    }

    @Test fun sha256IsTheRealOne() {
        assertEquals(AwsSign.EMPTY_HASH, AwsSign.hex(AwsSign.sha256(ByteArray(0))))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", AwsSign.hex(AwsSign.sha256("abc".toByteArray())))
        // AWS's own example of a body's hash.
        assertEquals("44ce7dd67c959e0d3524ffac1771dfbba87d2b6b4b4e99e42034a8b803f8b072", AwsSign.hex(AwsSign.sha256("Welcome to Amazon S3.".toByteArray())))
        // Every length across the block edges, against Java's.
        val java = java.security.MessageDigest.getInstance("SHA-256")
        for (n in 0..300) {
            val data = ByteArray(n) { (it * 31 + n).toByte() }
            assertEquals(java.digest(data).joinToString("") { "%02x".format(it) }, AwsSign.hex(AwsSign.sha256(data)), "length $n")
        }
    }

    @Test fun theDateIsWrittenAsAwsWantsIt() {
        assertEquals("20130524T000000Z", AwsSign.amzDate(1369353600000))
        assertEquals("19700101T000000Z", AwsSign.amzDate(0))
        assertEquals("20261218T143059Z", AwsSign.amzDate(java.time.Instant.parse("2026-12-18T14:30:59Z").toEpochMilli()))
        assertEquals("20240229T235959Z", AwsSign.amzDate(java.time.Instant.parse("2024-02-29T23:59:59.999Z").toEpochMilli()))
    }

    /** "GET Object" from AWS's page on signing S3 requests with the Authorization header. */
    @Test fun aRequestSignsToAwsPublishedExample() {
        val sent = AwsSign.headers(key, "GET", "examplebucket.s3.amazonaws.com", "/test.txt", "", "", east, "s3", "20130524T000000Z", mapOf("Range" to "bytes=0-9"))
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request,SignedHeaders=host;range;x-amz-content-sha256;x-amz-date," +
                "Signature=f0e8bdb87c964420e857bd35b5d6ed310bd44f0170aba48dd91039c6036bdb41", sent["Authorization"])
        assertEquals(AwsSign.EMPTY_HASH, sent["x-amz-content-sha256"])
        assertEquals("20130524T000000Z", sent["x-amz-date"])
        assertEquals("bytes=0-9", sent["Range"])
        assertNull(sent["x-amz-security-token"])
    }

    /** The presigned link from AWS's page on signing S3 requests in the address. */
    @Test fun aLinkSignsToAwsPublishedExample() {
        assertEquals(
            "https://examplebucket.s3.amazonaws.com/test.txt?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Credential=AKIAIOSFODNN7EXAMPLE%2F20130524%2Fus-east-1%2Fs3%2Faws4_request" +
                "&X-Amz-Date=20130524T000000Z&X-Amz-Expires=86400&X-Amz-SignedHeaders=host&X-Amz-Signature=aeeed9bbccd4d02ee5c0109b86d86835f995330da4c265957d157751f604d404",
            AwsSign.presign(key, "examplebucket.s3.amazonaws.com", "/test.txt", east, "20130524T000000Z", 86400))
    }

    @Test fun aLinkToAFileChecksOutAndEndsWhenAsked() {
        val client = AwsClient(FakeAws()) { 1369353600000 }
        val url = client.link(key, "eu-west-1", "zz-backups", "2026/ZZ notes & more.txt", 3600)
        assertTrue(url.startsWith("https://s3.eu-west-1.amazonaws.com/zz-backups/2026/ZZ%20notes%20%26%20more.txt?"), url)
        assertTrue("X-Amz-Expires=3600" in url && "X-Amz-Date=20130524T000000Z" in url)
        assertNull(FakeAws.wrongLink(url, key.secret))
        // Never longer than the seven days AWS allows.
        assertTrue("X-Amz-Expires=604800" in client.link(key, east, "zz-files", "a.txt", 99_999_999))
        // A temporary key's link carries its session token, signed with the rest.
        val temp = client.link(FakeAws.TEMP, east, "zz-files", "a.txt", 60)
        assertTrue("X-Amz-Security-Token=" + FakeAws.TEMP.session in temp)
        assertNull(FakeAws.wrongLink(temp, FakeAws.TEMP.secret))
    }

    @Test fun namesAreEscapedAwsOwnWay() {
        assertEquals("a%20b%2Bc%2Fd%3De~f_g-h.i%2A", AwsSign.enc("a b+c/d=e~f_g-h.i*"))
        assertEquals("/zz%20files/%C3%A9t%C3%A9/a%26b.txt", AwsSign.path("/zz files/été/a&b.txt"))
        assertEquals("/", AwsSign.path(""))
        assertEquals("a=1&b=x%20y&b=z&c=", AwsSign.query(listOf("c" to "", "b" to "z", "a" to "1", "b" to "x y")))
    }

    /** The steps AWS gives for turning a secret access key into an SES SMTP password, done apart in Python for these two. */
    @Test fun theSmtpPasswordFollowsAwsSteps() {
        assertEquals("BLBM/9hSUELfq8Gw+rU1YcBjkOxGbhT2XG763xVLGWL9", AwsSign.smtpPassword(key.secret, east))
        assertEquals("BC+0XHfzX9OCIS1tbpn8R5pwm6cCZJGBRZ/nTeWUV9n+", AwsSign.smtpPassword(key.secret, "ap-south-1"))
    }

    // ---- reading what is pasted ----

    @Test fun aKeyIsReadHoweverItIsPasted() {
        val file = AwsPaste.read(FakeAws.file(key, "ap-south-1"))!!
        assertEquals(key, file.key); assertEquals("ap-south-1", file.region)
        // The two values on their own, in either order.
        assertEquals(key, AwsPaste.read("${key.secret}\n${key.id}")!!.key)
        assertEquals("", AwsPaste.read("${key.id} ${key.secret}")!!.region)
        // The CSV the console downloads.
        assertEquals(key, AwsPaste.read("Access key ID,Secret access key\n${key.id},${key.secret}\n")!!.key)
        // What the CLI prints for a temporary key.
        val t = FakeAws.TEMP
        val cli = AwsPaste.read("""{"Credentials":{"AccessKeyId":"${t.id}","SecretAccessKey":"${t.secret}","SessionToken":"${t.session}","Expiration":"2026-12-18T20:00:00Z"}}""")!!
        assertEquals(t, cli.key); assertTrue(cli.key.temporary)
        // Shell lines.
        val sh = AwsPaste.read("export AWS_ACCESS_KEY_ID=${t.id}\nexport AWS_SECRET_ACCESS_KEY=${t.secret}\nexport AWS_SESSION_TOKEN=${t.session}\nexport AWS_DEFAULT_REGION=eu-west-2")!!
        assertEquals(t, sh.key); assertEquals("eu-west-2", sh.region)
        assertNull(AwsPaste.read(key.id))
        assertNull(AwsPaste.read(key.secret))
        assertNull(AwsPaste.read("nothing here"))
    }

    @Test fun aKeyPacksWithItsIdLast() {
        assertEquals(key, AwsKey.unpack(key.pack()))
        assertEquals(FakeAws.TEMP, AwsKey.unpack(FakeAws.TEMP.pack()))
        // A list that shows how a kept key ends shows the end of the ID, never of the secret.
        assertEquals("MPLE", key.pack().takeLast(4))
        assertNull(AwsKey.unpack("just one line"))
        assertFalse(key.temporary)
    }

    // ---- reading AWS's answers ----

    @Test fun xmlAndJsonReadTheSameWay() {
        val x = AwsNode.parse("""<?xml version="1.0"?><!-- zz --><r xmlns="urn:zz"><a>1</a><list><member><n>x &amp; y</n></member><member><n><![CDATA[<z>]]></n></member></list><e/><u>&#233;&#x41;&lt;</u></r>""")!!
        assertEquals("r", x.name)
        assertEquals("1", x.str("a"))
        assertEquals(listOf("x & y", "<z>"), x.all("list.member.n").map { it.text })
        assertNull(x.str("e")); assertNotNull(x.at("e"))
        assertEquals("éA<", x.str("u"))
        val j = AwsNode.parse("""{"a":1,"list":[{"n":"x"},{"n":"y"}],"names":["p","q"],"none":null,"deep":{"Flag":true}}""")!!
        assertEquals("1", j.str("a"))
        assertEquals(listOf("x", "y"), j.all("list.n").map { it.text })
        assertEquals(listOf("p", "q"), j.all("names").map { it.text })
        assertNull(j.at("none"))
        assertEquals("true", j.find("flag")?.text)
        assertEquals(listOf("a" to "1", "list 1.n" to "x", "list 2.n" to "y", "names 1" to "p", "names 2" to "q", "deep.Flag" to "true"), j.leaves())
        // A document type is refused outright, and so is anything cut short.
        assertNull(AwsNode.parse("""<!DOCTYPE r [<!ENTITY x SYSTEM "file:///zz">]><r>&x;</r>"""))
        assertNull(AwsNode.parse("<r><a>1</a>"))
        assertNull(AwsNode.parse("not an answer"))
    }

    @Test fun aKeptSetFindsItsWayBack() {
        val arn = "arn:aws:acm:us-east-1:111122223333:certificate/zz-0001"
        val r = AwsRemote.parse(AwsRemote("acm", east, "111122223333", arn).id)!!
        assertEquals(listOf("acm", east, "111122223333", arn), listOf(r.list, r.region, r.account, r.key))
        // A hosted zone's ID starts with a slash.
        assertEquals("/hostedzone/Z0ZZ0001", AwsRemote.parse(AwsRemote("zones", east, "111122223333", "/hostedzone/Z0ZZ0001").id)!!.key)
        assertNull(AwsRemote.parse("cf:pages:acc/zz"))
        assertNull(AwsRemote.parse("aws:s3:us-east-1"))
        assertNull(AwsRemote.parse("aws:s3:us-east-1:111122223333/"))
    }

    @Test fun aNameReadsAsWords() {
        val w: (String) -> String = { com.arkhins.akashic.ui.screens.awsWords(it) }
        assertEquals("Production access enabled", w("ProductionAccessEnabled"))
        assertEquals("DB instance identifier", w("DBInstanceIdentifier"))
        assertEquals("Function ARN", w("FunctionArn"))
        assertEquals("ARN", w("ARN"))
        assertEquals("Key name", w("Endpoint.keyName"))
        assertEquals("ZZ_API_URL", w("Environment.Variables.ZZ_API_URL"))
    }

    @Test fun aNameBecomesAVariable() {
        assertEquals("STRIPE_KEY", AwsCatalog.envName("prod/api/stripe-key"))
        assertEquals("DATABASE_URL", AwsCatalog.envName("/zz/prod/DATABASE_URL"))
        assertEquals("VALUE", AwsCatalog.envName("///"))
        assertTrue(AwsCatalog.secretish("ZZ_STRIPE_KEY") && AwsCatalog.secretish("DATABASE_URL") && AwsCatalog.secretish("zzPassword"))
        assertFalse(AwsCatalog.secretish("ZZ_MODE") || AwsCatalog.secretish("ZZ_API_URL"))
    }

    // ---- the client, against the fake ----

    @Test fun awsSaysWhoseKeyItIs() = runBlocking {
        val c = AwsClient(FakeAws())
        val who = c.who(key, east)
        // A user under a path is known by the name, not the path.
        assertEquals(listOf("111122223333", "zz-deploy", "zz-studio"), listOf(who.account, who.user, who.alias))
        // A key that may not read the alias is still known.
        val narrow = c.who(FakeAws.NARROW, "eu-west-1")
        assertEquals(listOf("444455556666", "zz-reader", ""), listOf(narrow.account, narrow.user, narrow.alias))
        // A role taken on is known by the role.
        assertEquals("zz-admin-role", c.who(FakeAws.TEMP, east).user)
    }

    @Test fun everyListReadsAndEveryRequestIsSignedRight() = runBlocking {
        val fake = FakeAws()
        val all = AwsClient(fake).survey(key, east)
        assertEquals(AwsCatalog.LISTS.map { it.id }, all.keys.toList())
        // Each list came back with rows: the fake refuses any request whose signature it can't work out itself.
        all.forEach { (id, part) -> assertTrue(part.rows != null && part.rows!!.isNotEmpty(), "$id: ${part.why}") }
        fun titles(id: String) = all.getValue(id).rows!!.map { it.title }
        assertEquals(listOf("zz-deploy", "zz-ci"), titles("users"))               // two pages
        assertEquals(listOf("zz-phone"), titles("mfa"))
        assertEquals(listOf("ZZ Studio", "ZZ Sandbox"), titles("orgaccounts"))
        assertEquals(listOf("zz/prod/stripe", "zz/prod/webhook"), titles("secrets"))
        assertEquals(listOf("zz-files", "zz-backups", "zz-logs"), titles("s3"))
        assertEquals(listOf("zz-sessions", "zz-orders"), titles("dynamo"))
        assertEquals(listOf("zz-jobs"), titles("sqs"))
        assertEquals(listOf("zz-alerts"), titles("sns"))
        assertEquals(listOf("Sending account"), titles("sesaccount"))
        assertEquals(listOf("zz-example.com", "hello@zz-example.com"), titles("sesids"))
        assertEquals(listOf("zz-web"), titles("ec2"))                             // its Name tag
        assertEquals(listOf("zz-cluster"), titles("ecs"))
        assertEquals(listOf("zz-example.com"), titles("zones"))
        assertEquals(listOf("cdn.zz-example.com"), titles("cloudfront"))
        // What a row is opened by, and the facts under its name.
        val zone = all.getValue("zones").rows!!.single()
        assertEquals("/hostedzone/Z0ZZ0001", zone.key)
        assertEquals(listOf("ResourceRecordSetCount" to "2", "Config" to "ZZ main"), zone.facts)
        assertEquals("https://sqs.us-east-1.amazonaws.com/111122223333/zz-jobs", all.getValue("sqs").rows!!.single().key)
        assertEquals("i-0zz0001", all.getValue("ec2").rows!!.single().key)
        assertEquals(2, fake.asked.count { it == "iam ListUsers" })
        // Nothing but reads was asked for.
        val writes = Regex("(?i)^(create|put|delete|update|modify|remove|attach|detach|set|send|run|start|stop|terminate|tag)")
        fake.asked.toList().forEach { a -> assertFalse(writes.containsMatchIn(a.substringAfter(' ')) || a.contains(" POST ") || a.contains(" PUT ") || a.contains(" DELETE "), a) }
    }

    @Test fun oneListRefusedLeavesTheRestStanding() = runBlocking {
        val all = AwsClient(FakeAws()).survey(FakeAws.NARROW, "eu-west-1")
        val users = all.getValue("users")
        assertNull(users.rows); assertTrue(users.refused)
        assertTrue(users.why!!.contains("This key isn't allowed to read this") && users.why!!.contains("403") && users.why!!.contains("AccessDenied"), users.why)
        assertTrue(all.getValue("secrets").refused && all.getValue("orgaccounts").refused)
        // A service the account never switched on reads as that, not as a fault.
        val sail = all.getValue("lightsail")
        assertTrue(sail.refused && sail.why!!.contains("The account doesn't use this service"), sail.why)
        assertEquals(listOf("zz-api"), all.getValue("lambda").rows!!.map { it.title })
    }

    @Test fun aKeyAwsNoLongerTakesStopsEverything() {
        val c = AwsClient(FakeAws())
        // The right ID with the wrong secret.
        val wrong = assertFailsWith<AwsException> { runBlocking { c.survey(key.copy(secret = "x".repeat(40)), east) } }
        assertTrue(wrong.badKey && wrong.message!!.contains("The secret access key doesn't belong to this access key ID"), wrong.message)
        // An ID AWS doesn't know.
        val unknown = assertFailsWith<AwsException> { runBlocking { c.who(AwsKey("AKIAZZZZNOBODY000001", "y".repeat(40)), east) } }
        assertTrue(unknown.badKey && !unknown.refused && unknown.message!!.contains("AWS doesn't know this access key"), unknown.message)
        // A temporary key that has run out, and one sent without its session token.
        val gone = assertFailsWith<AwsException> { runBlocking { c.who(FakeAws.GONE, east) } }
        assertTrue(gone.badKey && gone.message!!.contains("This temporary key has run out"), gone.message)
        assertFailsWith<AwsException> { runBlocking { c.who(FakeAws.TEMP.copy(session = ""), east) } }
        // No network: the reason is the real one.
        val down = AwsClient(object : Http {
            override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "")
            override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse = throw java.net.UnknownHostException("sts.us-east-1.amazonaws.com")
        })
        val e = assertFailsWith<AwsException> { runBlocking { down.who(key, east) } }
        assertEquals(0, e.status); assertFalse(e.badKey || e.refused)
        assertTrue(e.message!!.contains("AWS"), e.message)
    }

    @Test fun aRowOpensToTheValuesAnAppReads() = runBlocking {
        val c = AwsClient(FakeAws())
        suspend fun values(id: String, rowKey: String, title: String = rowKey) = list(id).let { l ->
            val row = c.rows(key, east, l).first { it.key == rowKey }
            l.values!!(row.node, c.open(key, east, l, rowKey), title).map { Triple(it.name, it.value, it.secret) }
        }
        // A secret written as JSON is its fields; a plain one is one value named after the secret.
        assertEquals(listOf(Triple("ZZ_STRIPE_KEY", "zz-stripe-0001", true), Triple("ZZ_STRIPE_HOOK", "zz-hook-0001", true)), values("secrets", "zz/prod/stripe"))
        assertEquals(listOf(Triple("WEBHOOK", "zz-webhook-plain-0001", true)), values("secrets", "zz/prod/webhook"))
        // A parameter kept encrypted is a secret; a plain one isn't.
        assertEquals(listOf(Triple("DATABASE_URL", "postgres://zz:zz@db.zz-example.com/zz", true)), values("params", "/zz/prod/DATABASE_URL"))
        assertEquals(listOf(Triple("MODE", "live", false)), values("params", "/zz/prod/MODE"))
        // A function's variables, the telling names hidden.
        assertEquals(listOf(Triple("ZZ_API_URL", "https://api.zz-example.com", false), Triple("ZZ_STRIPE_KEY", "zz-stripe-0001", true), Triple("ZZ_MODE", "live", false)), values("lambda", "zz-api"))
        assertEquals(listOf(Triple("ZZ_PUBLIC_URL", "https://zz-example.com", false), Triple("ZZ_TOKEN", "zz-token-0001", true)), values("amplify", "dzzamp0001", "zz-web"))
        assertEquals(listOf(Triple("ZZ_PORT", "8080", false), Triple("ZZ_SECRET", "zz-secret-0001", true)), values("apprunner", "arn:aws:apprunner:us-east-1:111122223333:service/zz-runner/zz0001", "zz-runner"))
        assertEquals(listOf(Triple("ZZ_PARTNER_API_KEY", "zzApiKeyValue0001", true)), values("apikeys", "zzkey0001", "zz-partner"))
        // A user pool opens to its app clients and their secrets.
        assertEquals(listOf(Triple("COGNITO_CLIENT_ID", "zzclient0001", false), Triple("COGNITO_CLIENT_SECRET", "zz-client-secret-0001", true)), values("cognito", "us-east-1_ZZ0001", "zz-users"))
        // What an app needs to reach a database: none of it secret, and no password, since AWS never gives one.
        val db = c.rows(key, east, list("rds")).single()
        assertEquals(listOf("DB_HOST" to "zz-db.zz0001.us-east-1.rds.amazonaws.com", "DB_PORT" to "5432", "DB_USER" to "zzadmin", "DB_NAME" to "zz", "DB_ENGINE" to "postgres"),
            list("rds").keep.mapNotNull { (name, path) -> db.node.str(path)?.let { name to it } })
        // Rows that open to more: a zone's records, an identity's DKIM, an address with its @ escaped on the way.
        assertEquals(listOf("A", "MX"), c.open(key, east, list("zones"), "/hostedzone/Z0ZZ0001")!!.all("ResourceRecordSets.ResourceRecordSet.Type").map { it.text })
        assertEquals(listOf("zzdkim1", "zzdkim2", "zzdkim3"), c.open(key, east, list("sesids"), "zz-example.com")!!.all("DkimAttributes.Tokens").map { it.text })
        assertEquals("EMAIL_ADDRESS", c.open(key, east, list("sesids"), "hello@zz-example.com")!!.str("IdentityType"))
        assertEquals("s3", c.open(key, east, list("accesskeys"), key.id)!!.find("ServiceName")?.text)
        assertNull(c.open(key, east, list("s3"), "zz-files"))
    }

    @Test fun aBucketListsItsFilesWhereverItIs() = runBlocking {
        val c = AwsClient(FakeAws())
        val top = c.files(key, east, "zz-files", "")
        assertEquals(listOf("ZZ notes & more.txt", "zz-report.pdf"), top.files.map { it.key })
        assertEquals(listOf(1200L, 482133L), top.files.map { it.bytes })
        assertEquals(listOf("img/"), top.folders)
        assertFalse(top.more); assertEquals(east, top.region)
        // Inside a folder, the folder's own mark isn't a file.
        assertEquals(listOf("img/zz-logo.png"), c.files(key, east, "zz-files", "img/").files.map { it.key })
        // A bucket in another Region is asked again there, whichever way S3 says where it is.
        val back = c.files(key, east, "zz-backups", "")
        assertEquals("eu-west-1", back.region); assertTrue(back.more)
        assertEquals("GLACIER_IR", back.files.single().storage)
        assertEquals("ap-south-1", c.files(key, east, "zz-logs", "").region)
    }

    // ---- the account kept in the vault ----

    @Test fun signingInKeepsTheKeyAndSaysWhose() = runBlocking {
        val store = MemoryStore()
        val vault = Vault(store).also { it.create("pw".toCharArray()) }
        val aws = AwsAccount(vault, FakeAws())
        assertEquals(KeyState.SignedOut, aws.state.value)
        // Not a key at all, then the wrong secret: each says why, and nothing is kept.
        assertTrue((aws.signIn("hello") as SignInResult.Failed).message.contains("AKIA"))
        val bad = aws.signIn(FakeAws.file(key.copy(secret = "x".repeat(40)))) as SignInResult.Failed
        assertTrue(bad.message.contains("The secret access key doesn't belong to this access key ID"), bad.message)
        assertNull(aws.key())

        assertTrue(aws.signIn(FakeAws.file(key, "ap-south-1")) is SignInResult.Done)
        val s = aws.state.value as KeyState.SignedIn
        assertEquals("zz-deploy · zz-studio", s.name)
        assertEquals("ap-south-1", aws.region()); assertEquals("111122223333", s.orgName)
        assertEquals(key, aws.key())
        assertTrue(aws.holdsId(key.id)); assertFalse(aws.holdsId(FakeAws.NARROW.id))
        // The list of accounts shows the end of the access key ID.
        assertEquals(listOf("MPLE"), aws.accounts.value.map { it.tail })
        // Another Region with the same key; a word that isn't a Region changes nothing.
        aws.useRegion("eu-west-1"); assertEquals("eu-west-1", aws.region())
        aws.useRegion("somewhere"); assertEquals("eu-west-1", aws.region())
        assertEquals("111122223333", (aws.state.value as KeyState.SignedIn).orgName)

        // A second account beside it: each key is found by the account it reaches.
        assertTrue(aws.signIn(FakeAws.file(FakeAws.NARROW)) is SignInResult.Done)
        assertEquals(2, aws.accounts.value.size)
        assertEquals(FakeAws.NARROW, aws.key())
        assertEquals(key, aws.key("111122223333")); assertEquals(FakeAws.NARROW, aws.key("444455556666"))
        // The secret is nowhere in what is written to disk.
        store.map.values.forEach { text -> assertFalse(key.secret in text || FakeAws.NARROW.secret in text) }

        // Locked and opened again, it is all still there.
        val again = Vault(store).also { it.unlock("pw".toCharArray()) }
        val back = AwsAccount(again, FakeAws()).also { it.load() }
        assertEquals(2, back.accounts.value.size)
        assertEquals(key, back.key("111122223333"))
    }
}
