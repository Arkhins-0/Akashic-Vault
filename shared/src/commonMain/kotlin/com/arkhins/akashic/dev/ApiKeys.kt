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
) {
    /** False when the provider gives just the one key, so the ID and second-secret fields are hidden. */
    val hasExtras: Boolean get() = keyIdLabel != null || secretLabel != null
}

val KNOWN_APIS = listOf(
    KnownApi("OpenAI", "OPENAI_API_KEY", "https://platform.openai.com/api-keys", aliases = listOf("ChatGPT", "OpenAI API"), scopeLabel = "Project", scopeHint = "Default project…"),
    KnownApi(
        "Anthropic", "ANTHROPIC_API_KEY", "https://platform.claude.com/settings/keys",
        aliases = listOf("Claude", "Claude API", "Anthropic API", "Claude Console"), scopeLabel = "Workspace", scopeHint = "Default, Production…",
    ),
    // Admin keys manage the organisation (members, workspaces, keys) and can't call the model.
    KnownApi("Anthropic Admin", "ANTHROPIC_ADMIN_KEY", "https://platform.claude.com/settings/admin-keys", aliases = listOf("Claude Admin")),
    // Admin keys (sk-admin-) manage the organisation's projects, members and keys and can't call the models.
    KnownApi("OpenAI Admin", "OPENAI_ADMIN_KEY", "https://platform.openai.com/settings/organization/admin-keys", aliases = listOf("ChatGPT Admin")),
    KnownApi("Gemini", "GEMINI_API_KEY", "https://aistudio.google.com/apikey", aliases = listOf("Google Gemini", "Google AI Studio", "Gemini API"), scopeLabel = "Project", scopeHint = "Google Cloud project…"),
    KnownApi("Stripe", "STRIPE_SECRET_KEY", "https://dashboard.stripe.com/apikeys", "Publishable key", "STRIPE_PUBLISHABLE_KEY", "Webhook secret", "STRIPE_WEBHOOK_SECRET"),
    KnownApi("Google Maps", "GOOGLE_MAPS_API_KEY", "https://console.cloud.google.com/google/maps-apis/credentials"),
    KnownApi("Resend", "RESEND_API_KEY", "https://resend.com/api-keys"),
    // Supabase's newer keys: a secret one for servers (was service_role) and a publishable one for apps (was anon).
    KnownApi("Supabase", "SUPABASE_SECRET_KEY", "https://supabase.com/dashboard/project/_/settings/api-keys", "Publishable key", "SUPABASE_PUBLISHABLE_KEY",
        keyLabel = "Secret key", aliases = listOf("Supabase API", "Supabase service role", "Supabase anon"), scopeLabel = "Project", scopeHint = "Which Supabase project"),
    KnownApi("Cloudflare", "CLOUDFLARE_API_TOKEN", "https://dash.cloudflare.com/profile/api-tokens", "Account ID", "CLOUDFLARE_ACCOUNT_ID"),
    // For user-account clients (Telethon, Pyrogram, TDLib): the app's api_id and api_hash.
    KnownApi("Telegram API", "TELEGRAM_API_HASH", "https://my.telegram.org/apps", "api_id", "TELEGRAM_API_ID", keyLabel = "api_hash"),
)

/** Services people keep access tokens for. */
val KNOWN_TOKENS = listOf(
    KnownApi("GitHub", "GITHUB_TOKEN", "https://github.com/settings/personal-access-tokens"),
    KnownApi("npm", "NPM_TOKEN", "https://www.npmjs.com/"),
    KnownApi("Vercel", "VERCEL_TOKEN", "https://vercel.com/account/settings/tokens"),
    KnownApi("Supabase", "SUPABASE_ACCESS_TOKEN", "https://supabase.com/dashboard/account/tokens", keyLabel = "Access token"),
    KnownApi("Neon", "NEON_API_KEY", "https://console.neon.tech/app/settings/api-keys"),
    KnownApi("Expo", "EXPO_TOKEN", "https://expo.dev/settings/access-tokens"),
    KnownApi("Hugging Face", "HF_TOKEN", "https://huggingface.co/settings/tokens"),
    KnownApi("GitLab", "GITLAB_TOKEN", "https://gitlab.com/-/user_settings/personal_access_tokens"),
    KnownApi("Docker Hub", "DOCKERHUB_TOKEN", "https://app.docker.com/settings/personal-access-tokens"),
    KnownApi("Sentry", "SENTRY_AUTH_TOKEN", "https://sentry.io/settings/account/api/auth-tokens/"),
    KnownApi("Cloudflare", "CLOUDFLARE_API_TOKEN", "https://dash.cloudflare.com/profile/api-tokens", "Account ID", "CLOUDFLARE_ACCOUNT_ID"),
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
    "sk_live_" to "Live", "rk_live_" to "Live", "sk_test_" to "Test", "rk_test_" to "Test",
    // Cloudflare's 2026 formats: a token of one user, a token of the account, and the old all-access key.
    "cfut_" to "User token", "cfat_" to "Account token", "cfk_" to "Global key",
    // Supabase: the server key (was service_role) and the one that may ship in an app (was anon).
    "sb_secret_" to "Secret", "sb_publishable_" to "Publishable",
)

/** Where GitHub lists its classic tokens; the fine-grained ones have the page in [KNOWN_TOKENS]. */
const val GITHUB_CLASSIC_TOKENS = "https://github.com/settings/tokens"

/** The page a token of this kind is managed on, when it isn't its service's usual one. */
fun tokenPage(value: String): String? = if (tokenKind(value) == "Classic") GITHUB_CLASSIC_TOKENS else null

/** The tag a saved key carries for its kind, unless its scope already says the same. */
val ApiKeyItem.typeTag: String? get() = tokenKind(key)?.takeIf { !scope.contains(it, ignoreCase = true) }

/** "sk-proj-…a1B2": enough to recognise a key without showing it. */
fun maskKey(key: String): String {
    val k = key.trim()
    if (k.length <= 8) return "•".repeat(k.length.coerceAtLeast(4))
    val prefix = k.takeWhile { it != '-' && it != '_' }.let { p -> if (p.length in 1..8 && p.length < k.length - 4) k.take(p.length + 1) else "" }
    return prefix + "…" + k.takeLast(4)
}

/** The key's lines for a .env file. */
fun ApiKeyItem.dotenv(): String = buildList {
    val known = knownApi(service, isToken)
    val base = envName.ifBlank { title.uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').ifEmpty { "SERVICE" } + if (isToken) "_TOKEN" else "_API_KEY" }
    add("$base=${quoteEnv(key)}")
    if (keyId.isNotBlank()) add("${known?.keyIdEnv?.ifBlank { null } ?: base.removeSuffix("_KEY").removeSuffix("_API") + "_KEY_ID"}=${quoteEnv(keyId)}")
    if (secret.isNotBlank()) add("${known?.secretEnv?.ifBlank { null } ?: base.removeSuffix("_KEY").removeSuffix("_API") + "_SECRET"}=${quoteEnv(secret)}")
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
