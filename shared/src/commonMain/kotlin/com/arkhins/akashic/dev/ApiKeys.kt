package com.arkhins.akashic.dev

import com.arkhins.akashic.keystore.DAY_MS
import com.arkhins.akashic.vault.ApiKeyItem

/** A provider people often save keys for: fills in the env name and the dashboard link. */
data class KnownApi(
    val service: String,
    val envName: String,
    val url: String,
    val keyIdLabel: String? = null,
    val keyIdEnv: String = "",
    val secretLabel: String? = null,
    val secretEnv: String = "",
    /** What the main value is called, when it isn't simply a key or token: "Bot token", "api_hash". */
    val keyLabel: String? = null,
    /** Other names people type for it: "Claude" for Anthropic, "ChatGPT" for OpenAI. */
    val aliases: List<String> = emptyList(),
    /** What the scope field means here, when the provider has its own word: "Workspace", "Project". */
    val scopeLabel: String? = null,
    val scopeHint: String? = null,
    /** A plain address that goes with the key, when there is one: an R2 token's S3 endpoint. */
    val endpointLabel: String? = null,
    val endpointEnv: String = "",
    val endpointHint: String = "",
    /** The several credentials this provider hands out, when one name covers many: Cloudflare's tokens, keys and pairs. */
    val sorts: List<ApiSort> = emptyList(),
    /** Which of [sorts] this is read as; null for the provider's usual one. */
    val sort: ApiSort? = null,
) {
    /** False when the provider gives just the one key, so the ID and second-secret fields are hidden. */
    val hasExtras: Boolean get() = keyIdLabel != null || secretLabel != null

    /** The provider as one of its [sorts] has it: that sort's field names, variables and page. Itself when [id] isn't one. */
    fun of(id: String): KnownApi {
        val s = sorts.firstOrNull { it.id == id } ?: return this
        return copy(
            envName = s.envName, url = s.url, keyLabel = s.keyLabel.ifBlank { keyLabel }, keyIdLabel = s.keyIdLabel, keyIdEnv = s.keyIdEnv, secretLabel = s.secretLabel, secretEnv = s.secretEnv,
            scopeLabel = s.scopeLabel, scopeHint = s.scopeHint, endpointLabel = s.endpointLabel, endpointEnv = s.endpointEnv, endpointHint = s.endpointHint, sort = s,
        )
    }

    /** Which sort a value is: the one [picked], else the one its start tells. "" when neither says. */
    fun sortOf(picked: String, key: String): String =
        sorts.firstOrNull { it.id == picked }?.id
            ?: key.trim().let { k -> sorts.firstOrNull { it.starts(k) }?.id ?: sorts.takeIf { all -> all.any { it.role != null } }?.let { all -> jwtRole(k)?.let { r -> all.firstOrNull { it.role == r }?.id } } }.orEmpty()
}

/**
 * One of several credentials a provider hands out under one name, each with its own fields: Cloudflare's
 * account token, its R2 keys, a Tunnel token.
 */
data class ApiSort(
    val id: String,
    val label: String,
    /** What it is for, in a few words, where one is picked. */
    val what: String,
    val envName: String,
    val url: String,
    val keyLabel: String,
    val keyIdLabel: String? = null,
    val keyIdEnv: String = "",
    val secretLabel: String? = null,
    val secretEnv: String = "",
    val endpointLabel: String? = null,
    val endpointEnv: String = "",
    val endpointHint: String = "",
    val scopeLabel: String? = null,
    val scopeHint: String? = null,
    /** How its value starts, when that tells it apart. */
    val prefix: String? = null,
    /** True when it comes as several values at once (an ID and a secret), so a form asks for all of them up front. */
    val pair: Boolean = false,
    /** False for what never runs out, like the global key. */
    val expires: Boolean = true,
    /** True when Cloudflare's API answers for it, so the app can ask about its state and end. */
    val asks: Boolean = false,
    /** Other ways its value starts: a Stripe key is sk_live_ or sk_test_. */
    val also: List<String> = emptyList(),
    /** For a key that is a JWT: the role it carries ("anon", "service_role"), which tells it apart where its start can't. */
    val role: String? = null,
    /** True for the usual one, which a row doesn't need to say. */
    val plain: Boolean = false,
) {
    fun starts(value: String): Boolean = (listOfNotNull(prefix) + also).any { value.startsWith(it) }
}

/** The role a JWT carries, for keys that are one (Supabase's older anon and service_role keys). Null for anything else. */
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
fun jwtRole(value: String): String? {
    val parts = value.trim().split('.')
    if (parts.size != 3 || !parts[0].startsWith("eyJ")) return null
    val body = parts[1].let { it + "=".repeat((4 - it.length % 4) % 4) }
    val text = runCatching { kotlin.io.encoding.Base64.UrlSafe.decode(body).decodeToString() }.getOrNull() ?: return null
    return Regex(""""role"\s*:\s*"([A-Za-z_]+)"""").find(text)?.groupValues?.get(1)
}

private const val CF_TOKENS = "https://dash.cloudflare.com/profile/api-tokens"
private const val CF_PERMISSIONS = "Workers Scripts: Edit, DNS: Read…"

/** What Cloudflare hands out: its API tokens and keys, and the keys of its products. */
val CLOUDFLARE_SORTS = listOf(
    ApiSort(
        "user", "User token", "Acts as you, with the permissions you gave it", "CLOUDFLARE_API_TOKEN", CF_TOKENS, "Token",
        "Account ID", "CLOUDFLARE_ACCOUNT_ID", scopeLabel = "Permissions", scopeHint = CF_PERMISSIONS, prefix = "cfut_", asks = true,
    ),
    ApiSort(
        "account", "Account token", "Belongs to the account, not to a person", "CLOUDFLARE_API_TOKEN", "https://dash.cloudflare.com/?to=/:account/api-tokens", "Token",
        "Account ID", "CLOUDFLARE_ACCOUNT_ID", scopeLabel = "Permissions", scopeHint = CF_PERMISSIONS, prefix = "cfat_", asks = true,
    ),
    // An R2 token comes as four values: the token, its S3 pair and the endpoint the pair is used at.
    ApiSort(
        "r2", "R2 keys", "A token with its S3 key pair, for buckets", "CLOUDFLARE_API_TOKEN", "https://dash.cloudflare.com/?to=/:account/r2/api-tokens", "Token value",
        "Access key ID", "R2_ACCESS_KEY_ID", "Secret access key", "R2_SECRET_ACCESS_KEY", "Endpoint", "R2_ENDPOINT", "https://<account>.r2.cloudflarestorage.com",
        scopeLabel = "Buckets", scopeHint = "All buckets, or one", pair = true, asks = true,
    ),
    ApiSort(
        "global", "Global API key", "The old key that can do all you can", "CLOUDFLARE_API_KEY", CF_TOKENS, "Global API key",
        "Account email", "CLOUDFLARE_EMAIL", prefix = "cfk_", expires = false,
    ),
    ApiSort("origin", "Origin CA key", "Only makes Origin CA certificates", "CLOUDFLARE_API_USER_SERVICE_KEY", CF_TOKENS, "Origin CA key", prefix = "v1.0-", expires = false),
    ApiSort("tunnel", "Tunnel token", "Lets cloudflared run one tunnel", "TUNNEL_TOKEN", "https://one.dash.cloudflare.com/", "Tunnel token", "Tunnel ID", "TUNNEL_ID", expires = false),
    ApiSort(
        "access", "Access service token", "A client ID and secret for machines behind Access", "CF_ACCESS_CLIENT_SECRET", "https://one.dash.cloudflare.com/", "Client secret",
        "Client ID", "CF_ACCESS_CLIENT_ID", pair = true,
    ),
    ApiSort(
        "turnstile", "Turnstile keys", "A widget's site key and its secret", "TURNSTILE_SECRET_KEY", "https://dash.cloudflare.com/?to=/:account/turnstile", "Secret key",
        "Site key", "TURNSTILE_SITE_KEY", scopeLabel = "Widget", scopeHint = "Which site it guards", pair = true, expires = false,
    ),
    ApiSort(
        "stream", "Stream signing key", "Signs links to private videos", "CLOUDFLARE_STREAM_SIGNING_KEY", "https://dash.cloudflare.com/?to=/:account/stream", "Signing key",
        "Key ID", "CLOUDFLARE_STREAM_KEY_ID", pair = true, expires = false,
    ),
    ApiSort("images", "Images key", "Signs links to private images", "CLOUDFLARE_IMAGES_KEY", "https://dash.cloudflare.com/?to=/:account/images", "Signing key", expires = false),
)

private const val AWS_KEYS = "https://console.aws.amazon.com/iam/home#/security_credentials"

/** What AWS hands out: access keys, and the sign-ins and keys of its services. */
val AWS_SORTS = listOf(
    ApiSort(
        "access", "Access key", "An IAM user's key: an ID and its secret", "AWS_SECRET_ACCESS_KEY", AWS_KEYS, "Secret access key",
        "Access key ID", "AWS_ACCESS_KEY_ID", endpointLabel = "Region", endpointEnv = "AWS_DEFAULT_REGION", endpointHint = "us-east-1", pair = true, expires = false, plain = true,
    ),
    ApiSort(
        "temporary", "Temporary key", "From STS or SSO, with a session token", "AWS_SECRET_ACCESS_KEY", AWS_KEYS, "Secret access key",
        "Access key ID", "AWS_ACCESS_KEY_ID", "Session token", "AWS_SESSION_TOKEN", "Region", "AWS_DEFAULT_REGION", "us-east-1", pair = true,
    ),
    ApiSort(
        "smtp", "SES SMTP sign-in", "The user name and password email is sent with", "SMTP_PASSWORD", "https://console.aws.amazon.com/ses/home#/smtp", "SMTP password",
        "SMTP user name", "SMTP_USERNAME", endpointLabel = "Server", endpointEnv = "SMTP_HOST", endpointHint = "email-smtp.us-east-1.amazonaws.com", pair = true, expires = false,
    ),
    ApiSort("bedrock", "Bedrock API key", "A key for Amazon Bedrock on its own", "AWS_BEARER_TOKEN_BEDROCK", AWS_KEYS, "API key", endpointLabel = "Region", endpointEnv = "AWS_REGION", endpointHint = "us-east-1"),
    ApiSort(
        "git", "CodeCommit Git sign-in", "A user name and password for Git over HTTPS", "CODECOMMIT_PASSWORD", AWS_KEYS, "Password",
        "User name", "CODECOMMIT_USERNAME", pair = true, expires = false,
    ),
    ApiSort(
        "cloudfront", "CloudFront key pair", "Signs links and cookies for private files", "CLOUDFRONT_PRIVATE_KEY", "https://console.aws.amazon.com/cloudfront/v4/home#/publickey", "Private key",
        "Public key ID", "CLOUDFRONT_KEY_PAIR_ID", pair = true, expires = false,
    ),
    ApiSort("ec2", "EC2 key pair", "The private key that opens SSH to an instance", "SSH_PRIVATE_KEY", "https://console.aws.amazon.com/ec2/home#KeyPairs:", "Private key", "Key pair name", "EC2_KEY_PAIR", pair = true, expires = false),
    ApiSort(
        "cognito", "Cognito app client", "A client ID and its secret", "COGNITO_CLIENT_SECRET", "https://console.aws.amazon.com/cognito/v2/idp/user-pools", "Client secret",
        "Client ID", "COGNITO_CLIENT_ID", scopeLabel = "User pool", scopeHint = "us-east-1_AbCdEfGhI", pair = true, expires = false,
    ),
    ApiSort("apigateway", "API Gateway key", "Sent as x-api-key to an API", "API_GATEWAY_KEY", "https://console.aws.amazon.com/apigateway/main/api-keys", "API key", "Key ID", "API_GATEWAY_KEY_ID", expires = false),
)

private const val SB_KEYS = "https://supabase.com/dashboard/project/_/settings/api-keys"
private const val SB_PROJECT = "Which Supabase project"

/** What Supabase hands out: the publishable and secret keys, the older JWT keys they replace, and the token for its own API. */
val SUPABASE_SORTS = listOf(
    ApiSort(
        "secret", "Secret key", "For servers: gets past row level security", "SUPABASE_SECRET_KEY", SB_KEYS, "Secret key",
        "Publishable key", "SUPABASE_PUBLISHABLE_KEY", scopeLabel = "Project", scopeHint = SB_PROJECT, prefix = "sb_secret_",
    ),
    ApiSort("publishable", "Publishable key", "Safe to ship in an app or a page", "SUPABASE_PUBLISHABLE_KEY", SB_KEYS, "Publishable key", scopeLabel = "Project", scopeHint = SB_PROJECT, prefix = "sb_publishable_"),
    ApiSort(
        "service_role", "Legacy service_role", "The older server key, a long JWT", "SUPABASE_SERVICE_ROLE_KEY", SB_KEYS, "service_role key",
        "anon key", "SUPABASE_ANON_KEY", scopeLabel = "Project", scopeHint = SB_PROJECT, role = "service_role",
    ),
    ApiSort("anon", "Legacy anon", "The older public key, a long JWT", "SUPABASE_ANON_KEY", SB_KEYS, "anon key", scopeLabel = "Project", scopeHint = SB_PROJECT, role = "anon"),
    ApiSort("jwt", "Legacy JWT secret", "Signs the project's tokens the older way", "SUPABASE_JWT_SECRET", "https://supabase.com/dashboard/project/_/settings/jwt", "JWT secret", scopeLabel = "Project", scopeHint = SB_PROJECT),
    ApiSort("access", "Access token", "Acts as you on Supabase's own API and CLI", "SUPABASE_ACCESS_TOKEN", "https://supabase.com/dashboard/account/tokens", "Access token", prefix = "sbp_"),
)

private const val STRIPE_KEYS = "https://dashboard.stripe.com/apikeys"

/** Stripe's keys, each live or test. */
val STRIPE_SORTS = listOf(
    ApiSort(
        "secret", "Secret key", "For servers: does all the account can", "STRIPE_SECRET_KEY", STRIPE_KEYS, "Secret key",
        "Publishable key", "STRIPE_PUBLISHABLE_KEY", "Webhook secret", "STRIPE_WEBHOOK_SECRET", prefix = "sk_live_", also = listOf("sk_test_"), plain = true,
    ),
    ApiSort("restricted", "Restricted key", "Only what it was allowed", "STRIPE_RESTRICTED_KEY", STRIPE_KEYS, "Restricted key", scopeLabel = "Permissions", scopeHint = "Charges: Read…", prefix = "rk_live_", also = listOf("rk_test_")),
    ApiSort("publishable", "Publishable key", "Safe to ship in an app or a page", "STRIPE_PUBLISHABLE_KEY", STRIPE_KEYS, "Publishable key", prefix = "pk_live_", also = listOf("pk_test_")),
    ApiSort("webhook", "Webhook signing secret", "Proves an event came from Stripe", "STRIPE_WEBHOOK_SECRET", "https://dashboard.stripe.com/webhooks", "Signing secret", prefix = "whsec_"),
)

private const val OPENAI_KEYS = "https://platform.openai.com/api-keys"

/** OpenAI's keys: one project's, a service account's, the organization's admin key, and the older key of a person. */
val OPENAI_SORTS = listOf(
    ApiSort("project", "Project key", "Works in one project", "OPENAI_API_KEY", OPENAI_KEYS, "", scopeLabel = "Project", scopeHint = "Default project…", prefix = "sk-proj-", plain = true),
    ApiSort("service", "Service account key", "A bot of the project, not a person", "OPENAI_API_KEY", OPENAI_KEYS, "", scopeLabel = "Project", scopeHint = "Default project…", prefix = "sk-svcacct-"),
    ApiSort("admin", "Admin key", "Manages the organization, can't call the models", "OPENAI_ADMIN_KEY", "https://platform.openai.com/settings/organization/admin-keys", "Admin key", prefix = "sk-admin-"),
    ApiSort("user", "Legacy user key", "Tied to you, across every project", "OPENAI_API_KEY", OPENAI_KEYS, "", scopeLabel = "Project", scopeHint = "Default project…"),
)

/** Anthropic's keys: a workspace's API key, the organization's admin key, and the token a Claude plan gives Claude Code. */
val ANTHROPIC_SORTS = listOf(
    ApiSort("api", "API key", "Calls the models, in one workspace", "ANTHROPIC_API_KEY", "https://platform.claude.com/settings/keys", "", scopeLabel = "Workspace", scopeHint = "Default, Production…", prefix = "sk-ant-api", plain = true),
    ApiSort("admin", "Admin key", "Manages the organization, can't call the models", "ANTHROPIC_ADMIN_KEY", "https://platform.claude.com/settings/admin-keys", "Admin key", prefix = "sk-ant-admin"),
    ApiSort("oauth", "OAuth token", "From a Claude plan, for Claude Code", "CLAUDE_CODE_OAUTH_TOKEN", "https://claude.ai/settings", "OAuth token", prefix = "sk-ant-oat"),
)

private const val NEON_KEYS = "https://console.neon.tech/app/settings/api-keys"

/** Neon's keys all look alike; what differs is how far one reaches. */
val NEON_SORTS = listOf(
    ApiSort("personal", "Personal key", "Acts as you, in every organization you're in", "NEON_API_KEY", NEON_KEYS, ""),
    ApiSort("org", "Organization key", "All of one organization's projects", "NEON_API_KEY", NEON_KEYS, "", scopeLabel = "Organization"),
    ApiSort("project", "Project key", "One project only", "NEON_API_KEY", NEON_KEYS, "", scopeLabel = "Project"),
)

val SENTRY_SORTS = listOf(
    ApiSort("org", "Organization token", "For builds: uploads source maps and releases", "SENTRY_AUTH_TOKEN", "https://sentry.io/settings/auth-tokens/", "", prefix = "sntrys_"),
    ApiSort("personal", "Personal token", "Acts as you, with the scopes you gave it", "SENTRY_AUTH_TOKEN", "https://sentry.io/settings/account/api/auth-tokens/", "", scopeLabel = "Scopes", scopeHint = "project:read, org:read…", prefix = "sntryu_"),
)

val DOCKER_SORTS = listOf(
    ApiSort("personal", "Personal access token", "Acts as you", "DOCKERHUB_TOKEN", "https://app.docker.com/settings/personal-access-tokens", "", "Username", "DOCKERHUB_USERNAME", prefix = "dckr_pat_", plain = true),
    ApiSort("org", "Organization access token", "Belongs to the organization, for builds", "DOCKERHUB_TOKEN", "https://app.docker.com/", "", "Organization", "DOCKERHUB_USERNAME", prefix = "dckr_oat_"),
)

val GITLAB_SORTS = listOf(
    ApiSort("access", "Access token", "A person's, a project's or a group's", "GITLAB_TOKEN", "https://gitlab.com/-/user_settings/personal_access_tokens", "", scopeLabel = "Scopes", scopeHint = "api, read_repository…", prefix = "glpat-", plain = true),
    ApiSort("deploy", "Deploy token", "Reads a repository and its registry", "GITLAB_DEPLOY_TOKEN", "https://gitlab.com/", "Deploy token", "Username", "GITLAB_DEPLOY_USER", prefix = "gldt-"),
    ApiSort("runner", "Runner token", "Lets one runner take jobs", "RUNNER_TOKEN", "https://gitlab.com/", "Runner token", prefix = "glrt-"),
    ApiSort("trigger", "Pipeline trigger token", "Starts a pipeline from outside", "GITLAB_TRIGGER_TOKEN", "https://gitlab.com/", "Trigger token", prefix = "glptt-"),
)

private const val HF_TOKENS = "https://huggingface.co/settings/tokens"

val HF_SORTS = listOf(
    ApiSort("fine", "Fine-grained", "Only the repos and rights you chose", "HF_TOKEN", HF_TOKENS, ""),
    ApiSort("read", "Read", "Downloads what you can see", "HF_TOKEN", HF_TOKENS, ""),
    ApiSort("write", "Write", "Reads and pushes to your repos", "HF_TOKEN", HF_TOKENS, ""),
)

val KNOWN_APIS = listOf(
    KnownApi("OpenAI", "OPENAI_API_KEY", "https://platform.openai.com/api-keys", aliases = listOf("ChatGPT", "OpenAI API"), scopeLabel = "Project", scopeHint = "Default project…", sorts = OPENAI_SORTS),
    KnownApi(
        "Anthropic", "ANTHROPIC_API_KEY", "https://platform.claude.com/settings/keys",
        aliases = listOf("Claude", "Claude API", "Anthropic API", "Claude Console"), scopeLabel = "Workspace", scopeHint = "Default, Production…", sorts = ANTHROPIC_SORTS,
    ),
    // Admin keys manage the organisation (members, workspaces, keys) and can't call the model.
    KnownApi("Anthropic Admin", "ANTHROPIC_ADMIN_KEY", "https://platform.claude.com/settings/admin-keys", aliases = listOf("Claude Admin")),
    // Admin keys (sk-admin-) manage the organisation's projects, members and keys and can't call the models.
    KnownApi("OpenAI Admin", "OPENAI_ADMIN_KEY", "https://platform.openai.com/settings/organization/admin-keys", aliases = listOf("ChatGPT Admin")),
    KnownApi("Gemini", "GEMINI_API_KEY", "https://aistudio.google.com/apikey", aliases = listOf("Google Gemini", "Google AI Studio", "Gemini API"), scopeLabel = "Project", scopeHint = "Google Cloud project…"),
    KnownApi("Stripe", "STRIPE_SECRET_KEY", "https://dashboard.stripe.com/apikeys", "Publishable key", "STRIPE_PUBLISHABLE_KEY", "Webhook secret", "STRIPE_WEBHOOK_SECRET", sorts = STRIPE_SORTS),
    KnownApi("Google Maps", "GOOGLE_MAPS_API_KEY", "https://console.cloud.google.com/google/maps-apis/credentials"),
    KnownApi("Resend", "RESEND_API_KEY", "https://resend.com/api-keys"),
    // Supabase's newer keys: a secret one for servers (was service_role) and a publishable one for apps (was anon).
    KnownApi("Supabase", "SUPABASE_SECRET_KEY", SB_KEYS, "Publishable key", "SUPABASE_PUBLISHABLE_KEY",
        keyLabel = "Secret key", aliases = listOf("Supabase API", "Supabase service role", "Supabase anon"), scopeLabel = "Project", scopeHint = SB_PROJECT, sorts = SUPABASE_SORTS),
    KnownApi("Cloudflare", "CLOUDFLARE_API_TOKEN", CF_TOKENS, "Account ID", "CLOUDFLARE_ACCOUNT_ID", scopeLabel = "Permissions", scopeHint = CF_PERMISSIONS, sorts = CLOUDFLARE_SORTS),
    KnownApi(
        "AWS", "AWS_SECRET_ACCESS_KEY", AWS_KEYS, "Access key ID", "AWS_ACCESS_KEY_ID", keyLabel = "Secret access key",
        aliases = listOf("Amazon Web Services", "Amazon AWS", "AWS IAM"), endpointLabel = "Region", endpointEnv = "AWS_DEFAULT_REGION", endpointHint = "us-east-1", sorts = AWS_SORTS,
    ),
    // For user-account clients (Telethon, Pyrogram, TDLib): the app's api_id and api_hash.
    KnownApi("Telegram API", "TELEGRAM_API_HASH", "https://my.telegram.org/apps", "api_id", "TELEGRAM_API_ID", keyLabel = "api_hash"),
)

/** Services people keep access tokens for. */
val KNOWN_TOKENS = listOf(
    KnownApi("GitHub", "GITHUB_TOKEN", "https://github.com/settings/personal-access-tokens"),
    KnownApi("npm", "NPM_TOKEN", "https://www.npmjs.com/"),
    KnownApi("Vercel", "VERCEL_TOKEN", "https://vercel.com/account/settings/tokens"),
    KnownApi("Supabase", "SUPABASE_ACCESS_TOKEN", "https://supabase.com/dashboard/account/tokens", keyLabel = "Access token", sorts = SUPABASE_SORTS),
    KnownApi("Neon", "NEON_API_KEY", NEON_KEYS, sorts = NEON_SORTS),
    KnownApi("Expo", "EXPO_TOKEN", "https://expo.dev/settings/access-tokens"),
    KnownApi("Hugging Face", "HF_TOKEN", HF_TOKENS, sorts = HF_SORTS),
    KnownApi("GitLab", "GITLAB_TOKEN", "https://gitlab.com/-/user_settings/personal_access_tokens", sorts = GITLAB_SORTS),
    KnownApi("Docker Hub", "DOCKERHUB_TOKEN", "https://app.docker.com/settings/personal-access-tokens", sorts = DOCKER_SORTS),
    KnownApi("Sentry", "SENTRY_AUTH_TOKEN", "https://sentry.io/settings/account/api/auth-tokens/", sorts = SENTRY_SORTS),
    KnownApi("Cloudflare", "CLOUDFLARE_API_TOKEN", CF_TOKENS, "Account ID", "CLOUDFLARE_ACCOUNT_ID", scopeLabel = "Permissions", scopeHint = CF_PERMISSIONS, sorts = CLOUDFLARE_SORTS),
    KnownApi(
        "Telegram Bot", "TELEGRAM_BOT_TOKEN", "https://t.me/BotFather", "Bot username", "TELEGRAM_BOT_USERNAME",
        "Webhook secret", "TELEGRAM_WEBHOOK_SECRET", keyLabel = "Bot token",
    ),
)

/** The known service by name, from the tokens list for a token and the API list otherwise. */
fun knownApi(service: String, token: Boolean = false) =
    (if (token) KNOWN_TOKENS + KNOWN_APIS else KNOWN_APIS + KNOWN_TOKENS).let { all ->
        val s = service.trim()
        all.firstOrNull { it.service.equals(s, true) } ?: all.firstOrNull { k -> k.aliases.any { it.equals(s, true) } }
    }

/** What the app knows of this key's provider, read as the sort of credential the key is (an R2 pair, an account token). */
fun ApiKeyItem.known(): KnownApi? = knownApi(service, isToken)?.let { it.of(it.sortOf(sort, key)) }

/** The provider a key belongs to, so "Claude" and "Anthropic" count as one: the known name, or what was typed. */
fun ApiKeyItem.family(): String = knownApi(service, isToken)?.service ?: service.trim()

/** The other keys from the same provider, like a second Anthropic key. Keys with no service have none. */
fun ApiKeyItem.siblings(all: List<ApiKeyItem>): List<ApiKeyItem> {
    val f = family().takeIf { it.isNotBlank() } ?: return emptyList()
    return all.filter { it.id != id && it.family().equals(f, true) }.sortedBy { it.title.lowercase() }
}

/** Who issued a key or token, told by how it starts: ghp_ is GitHub, npm_ is npm. Null when it can't be told. */
fun guessIssuer(value: String): Pair<String, Boolean>? {
    val v = value.trim()
    if (Telegram.isBotToken(v)) return "Telegram Bot" to true
    val rules = listOf(
        "github_pat_" to ("GitHub" to true), "ghp_" to ("GitHub" to true), "gho_" to ("GitHub" to true), "ghs_" to ("GitHub" to true), "ghu_" to ("GitHub" to true),
        "glpat-" to ("GitLab" to true), "npm_" to ("npm" to true), "hf_" to ("Hugging Face" to true), "dckr_pat_" to ("Docker Hub" to true),
        "sntrys_" to ("Sentry" to true), "sntryu_" to ("Sentry" to true),
        "sk-admin-" to ("OpenAI Admin" to false), "AQ." to ("Gemini" to false),
        "vcp_" to ("Vercel" to true), "napi_" to ("Neon" to true), "sbp_" to ("Supabase" to true), "cfut_" to ("Cloudflare" to true), "cfat_" to ("Cloudflare" to true), "cfk_" to ("Cloudflare" to false), "nfp_" to ("Netlify" to true),
        "sb_secret_" to ("Supabase" to false), "sb_publishable_" to ("Supabase" to false), "sk-ant-admin" to ("Anthropic Admin" to false), "sk-ant-" to ("Anthropic" to false), "sk-proj-" to ("OpenAI" to false), "sk-" to ("OpenAI" to false),
        "sk_live_" to ("Stripe" to false), "sk_test_" to ("Stripe" to false), "rk_live_" to ("Stripe" to false), "rk_test_" to ("Stripe" to false),
        "AIza" to ("Google Maps" to false), "re_" to ("Resend" to false),
    )
    return rules.firstOrNull { v.startsWith(it.first) && v.length > it.first.length + 8 }?.second
}

/**
 * What kind of key or token a value is, where its issuer makes more than one and the start says
 * which: GitHub's fine-grained (github_pat_) and classic (ghp_) personal tokens, Stripe's live
 * and test keys. Null when nothing says.
 */
fun tokenKind(value: String): String? {
    val v = value.trim()
    return TOKEN_KINDS.firstOrNull { v.startsWith(it.first) && v.length > it.first.length + 8 }?.second
}

private val TOKEN_KINDS = listOf(
    "github_pat_" to "Fine-grained", "ghp_" to "Classic", "gho_" to "OAuth", "ghu_" to "App user", "ghs_" to "App installation", "ghr_" to "Refresh",
    "sk_live_" to "Live", "rk_live_" to "Live", "pk_live_" to "Live", "sk_test_" to "Test", "rk_test_" to "Test", "pk_test_" to "Test",
    // Cloudflare's 2026 formats: a token of one user, a token of the account, and the old all-access key.
    "cfut_" to "User token", "cfat_" to "Account token", "cfk_" to "Global API key",
    // Supabase: the server key (was service_role) and the one that may ship in an app (was anon).
    "sb_secret_" to "Secret", "sb_publishable_" to "Publishable",
)

/** Where GitHub lists its classic tokens; the fine-grained ones have the page in [KNOWN_TOKENS]. */
const val GITHUB_CLASSIC_TOKENS = "https://github.com/settings/tokens"

/** The page a token of this kind is managed on, when it isn't its service's usual one. */
fun tokenPage(value: String): String? = if (tokenKind(value) == "Classic") GITHUB_CLASSIC_TOKENS else null

/** The tag a saved key carries for its kind (what was picked, else what its start says), unless its scope already says the same. */
val ApiKeyItem.typeTag: String? get() {
    val picked = known()?.sort?.takeIf { !it.plain }?.label
    // "Secret key" already says "Secret"; a Stripe key is a kind and also live or test, an R2 pair comes from a user's token or an account's.
    val told = tokenKind(key)?.takeIf { picked == null || !picked.contains(it, ignoreCase = true) }
    return listOfNotNull(picked, told).filter { !scope.contains(it, ignoreCase = true) }.joinToString(" · ").ifEmpty { null }
}

/** "sk-proj-…a1B2": enough to recognise a key without showing it. */
fun maskKey(key: String): String {
    val k = key.trim()
    if (k.length <= 8) return "•".repeat(k.length.coerceAtLeast(4))
    val prefix = k.takeWhile { it != '-' && it != '_' }.let { p -> if (p.length in 1..8 && p.length < k.length - 4) k.take(p.length + 1) else "" }
    return prefix + "…" + k.takeLast(4)
}

/** The key's lines for a .env file. */
fun ApiKeyItem.dotenv(): String = buildList {
    val known = known()
    val base = envName.ifBlank { title.uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').ifEmpty { "SERVICE" } + if (isToken) "_TOKEN" else "_API_KEY" }
    add("$base=${quoteEnv(key)}")
    if (keyId.isNotBlank()) add("${known?.keyIdEnv?.ifBlank { null } ?: base.removeSuffix("_KEY").removeSuffix("_API") + "_KEY_ID"}=${quoteEnv(keyId)}")
    if (secret.isNotBlank()) add("${known?.secretEnv?.ifBlank { null } ?: base.removeSuffix("_KEY").removeSuffix("_API") + "_SECRET"}=${quoteEnv(secret)}")
    if (endpoint.isNotBlank()) add("${known?.endpointEnv?.ifBlank { null } ?: base.removeSuffix("_KEY").removeSuffix("_API") + "_ENDPOINT"}=${quoteEnv(endpoint)}")
}.joinToString("\n")

private fun quoteEnv(v: String) = if (v.any { it.isWhitespace() || it in "#\"'" }) "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" else v

/** "2027-03-31" -> UTC millis at midnight; null if it isn't a real date. */
fun parseIsoDate(text: String): Long? {
    val m = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""").matchEntire(text.trim()) ?: return null
    val (y0, mo, d) = m.destructured.toList().map { it.toInt() }
    if (mo !in 1..12 || d !in 1..31) return null
    // Days-from-civil (Howard Hinnant).
    val y = if (mo <= 2) y0 - 1 else y0
    val era = y.floorDiv(400)
    val yoe = y - era * 400
    val doy = (153 * (if (mo > 2) mo - 3 else mo + 9) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    val days = era.toLong() * 146097 + doe - 719468
    val millis = days * DAY_MS
    // Reject 31 February and friends: the date must survive the round trip.
    return millis.takeIf { isoDate(it) == ymd(y0.toLong(), mo.toLong(), d.toLong()) }
}

fun isoDate(millis: Long): String {
    val z = millis.floorDiv(DAY_MS) + 719468
    val era = z.floorDiv(146097L)
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val y = yoe + era * 400 + if (m <= 2) 1 else 0
    return ymd(y, m, d)
}

private fun ymd(y: Long, m: Long, d: Long) = "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
