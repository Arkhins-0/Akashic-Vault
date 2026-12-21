package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.appName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** The kinds of key sets the Dev tab keeps, with the words each one uses. */
enum class Service(
    val id: String,
    val label: String,
    /** What [EnvFile.project] holds for this service. */
    val nameLabel: String,
    val nameHint: String,
    /** What [EnvFile.environment] holds, or null when the service has no scope. */
    val scopeLabel: String?,
    val scopes: List<String>,
    /** Heading for secret values (hidden until tapped). */
    val secretsLabel: String,
    /** Heading for plain values, or null when the service only has secrets. */
    val plainLabel: String?,
    /** Keys usually kept as plain values, offered as a template. */
    val plainTemplate: List<String> = emptyList(),
    val secretTemplate: List<String> = emptyList(),
    /**
     * A service that used to be typed in under "Other service". Its sets are still stored that way
     * (kind "other" with the service's name), so older versions and other devices read them as before.
     */
    val named: Boolean = false,
) {
    ENV(
        "env", ".env file", "Name", "For example akashic-api",
        "Environment", listOf("dev", "staging", "prod", "test"),
        "Keys", null,
    ),
    GITHUB(
        "github", "GitHub Actions", "Repository", "owner/name",
        "Scope", listOf(GITHUB_REPO_SCOPE, "production", "staging", "preview"),
        "Secrets", "Variables",
    ),
    VERCEL(
        "vercel", "Vercel", "Vercel project", "The project name in Vercel",
        null, emptyList(),
        "Environment variables", "Project settings",
        plainTemplate = listOf("VERCEL_ORG_ID", "VERCEL_PROJECT_ID", "FRAMEWORK", "ROOT_DIRECTORY", "BUILD_COMMAND", "OUTPUT_DIRECTORY", "NODE_VERSION"),
    ),
    FIREBASE(
        "firebase", "Firebase", "Firebase project ID", "For example akashic-vault-prod",
        "App", listOf("web", "android", "ios", "admin"),
        "Server secrets", "Config",
        plainTemplate = listOf("apiKey", "authDomain", "projectId", "storageBucket", "messagingSenderId", "appId", "measurementId"),
    ),
    WINDOWS(
        "windows", "Windows app", "App name", "For example Akashic Vault",
        null, emptyList(),
        "Secrets", "App identity",
        plainTemplate = listOf("PACKAGE_IDENTITY_NAME", "PUBLISHER", "PUBLISHER_DISPLAY_NAME", "STORE_ID", "SELLER_ID", "TENANT_ID", "CLIENT_ID"),
        secretTemplate = listOf("CLIENT_SECRET", "CERTIFICATE_PASSWORD"),
    ),
    SUPABASE(
        "supabase", "Supabase", "Supabase project", "The project name in Supabase",
        null, emptyList(),
        "Keys and passwords", "Project settings",
        plainTemplate = listOf("SUPABASE_URL", "SUPABASE_PUBLISHABLE_KEY"),
        secretTemplate = listOf("SUPABASE_SECRET_KEY", "SUPABASE_DB_PASSWORD", "DATABASE_URL"),
        named = true,
    ),
    NEON(
        "neon", "Neon", "Neon project", "The project name in Neon",
        "Branch", listOf("main", "production", "development"),
        "Connection", "Parts",
        plainTemplate = listOf("PGHOST", "PGUSER", "PGDATABASE"),
        secretTemplate = listOf("DATABASE_URL", "DATABASE_URL_UNPOOLED", "PGPASSWORD"),
        named = true,
    ),
    CLOUDFLARE(
        "cloudflare", "Cloudflare", "Pages project or Worker", "Its name in Cloudflare",
        "Environment", listOf("production", "preview", "worker"),
        "Secrets", "Variables",
        plainTemplate = listOf("CLOUDFLARE_ACCOUNT_ID", "CLOUDFLARE_ZONE_ID"),
        secretTemplate = listOf("CLOUDFLARE_API_TOKEN"),
        named = true,
    ),
    NETLIFY(
        "netlify", "Netlify", "Netlify site", "The site name in Netlify",
        "Context", NETLIFY_CONTEXTS,
        "Environment variables", "Site settings",
        plainTemplate = listOf("NETLIFY_SITE_ID"),
        secretTemplate = listOf("NETLIFY_AUTH_TOKEN"),
        named = true,
    ),
    AWS(
        "aws", "AWS", "Secret, function or resource", "Its name in AWS",
        "Kind", listOf("Secret", "Parameter", "Lambda function", "S3 bucket", "SES SMTP"),
        "Secrets", "Settings",
        plainTemplate = listOf("AWS_REGION", "AWS_ACCOUNT_ID"),
        secretTemplate = listOf("AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY"),
        named = true,
    ),
    OTHER(
        "other", "Other service", "Name", "The app or project in that service",
        "Environment", listOf("dev", "staging", "prod"),
        "Secrets", "Settings",
    );

    /** What [EnvFile.kind] holds for a set of this service. */
    val storedKind: String get() = if (named) "other" else id

    /** What [EnvFile.service] holds: the service's own name, or for "Other service" the one [typed]. */
    fun storedService(typed: String): String = when {
        named -> label
        this == OTHER -> typed.trim()
        else -> ""
    }

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: ENV

        /** The service of a stored set: an "other" set named after a service the app knows is that service. */
        fun of(kind: String, service: String): Service =
            if (kind == "other") entries.firstOrNull { it.named && it.label.equals(service.trim(), ignoreCase = true) } ?: OTHER else of(kind)

        /** Where a project runs, shown under Hosting on its page. */
        val HOSTING = setOf(VERCEL, NETLIFY, CLOUDFLARE)
    }
}

/** Netlify's deploy contexts, in Netlify's order. */
val NETLIFY_CONTEXTS get() = listOf("production", "deploy-preview", "branch-deploy", "dev")

/** "Production", "Deploy previews", "Branch deploys", "Local development", or a branch by name. */
fun netlifyContextLabel(context: String): String = when (context) {
    "production" -> "Production"
    "deploy-preview" -> "Deploy previews"
    "branch-deploy" -> "Branch deploys"
    "dev" -> "Local development"
    "dev-server" -> "Preview server"
    else -> if (context.startsWith("branch:")) "Branch · " + context.removePrefix("branch:") else context
}

const val GITHUB_REPO_SCOPE = "repository"

/** Vercel's three environments, in Vercel's order. */
val VERCEL_TARGETS = listOf("production", "preview", "development")

/**
 * Where a Vercel set's values go, kept in its environment: "production", "preview" (every preview
 * branch), "preview:<branch>" (one git branch) or "development" (vercel env pull). Older sets have "" and per-value targets instead.
 */
fun vercelTarget(environment: String) = when {
    environment.startsWith("preview") -> "preview"
    environment == "development" -> "development"
    else -> "production"
}
fun vercelBranch(environment: String) = environment.substringAfter("preview:", "").trim()
fun vercelPlaceLabel(environment: String): String = when {
    environment.isBlank() -> ""
    vercelTarget(environment) == "production" -> "Production"
    vercelTarget(environment) == "development" -> "Development"
    vercelBranch(environment).isNotEmpty() -> "Preview · ${vercelBranch(environment)}"
    else -> "Preview"
}

val EnvFile.serviceKind: Service get() = Service.of(kind, service)

/** "Vercel", or for other services the name typed for it. */
val EnvFile.serviceLabel: String get() = when {
    serviceKind == Service.OTHER && service.isNotBlank() -> service
    // A local.properties or .xcconfig says so, rather than ".env file".
    serviceKind == Service.ENV && fileLabel != EnvFormat.DOTENV.label -> fileLabel
    else -> serviceKind.label
}

/** The short word for the service after a name: "Actions", "Vercel", ".env". */
val EnvFile.serviceShort: String get() = when (serviceKind) {
    Service.GITHUB -> "Actions"
    Service.ENV -> fileLabel
    Service.VERCEL -> "Vercel"
    Service.FIREBASE -> "Firebase"
    Service.WINDOWS -> "Windows"
    else -> serviceLabel
}

/** What a set is called everywhere, the thing first and then the service: "owner/repo · Actions", "akashic-web · Vercel". */
// The app comes after the project when the project has several, so two apps' .env files read apart.
fun EnvFile.fullName(): String = listOf(project, appName().takeIf { !it.equals(project, true) }.orEmpty(), serviceShort).filter { it.isNotBlank() }.joinToString(" · ")

/** Which part of it this set holds: "Repository", "production environment", "Preview", "Android app", "prod". "" when there is only one. */
fun EnvFile.scopeName(): String = when (serviceKind) {
    Service.GITHUB -> if (environment == GITHUB_REPO_SCOPE || environment.isBlank()) "Repository" else "$environment environment"
    Service.VERCEL -> vercelPlaceLabel(environment).ifEmpty { "Every environment" }
    Service.FIREBASE -> label.ifBlank { firebaseAppLabel(environment) }
    Service.WINDOWS -> ""
    Service.NETLIFY -> netlifyContextLabel(environment)
    else -> environment
}

/** "Web app", "Android app", "iOS app", "Server". */
fun firebaseAppLabel(app: String): String = when (app) {
    "web" -> "Web app"; "android" -> "Android app"; "ios" -> "iOS app"; "admin" -> "Server"; "" -> ""
    else -> "$app app"
}

/** "GitHub Actions · production", ".env · prod", "Vercel · akashic-web". */
fun EnvFile.placeTitle(): String = when (serviceKind) {
    Service.ENV -> "$fileLabel · $environment"
    Service.GITHUB -> "GitHub Actions · " + if (environment == GITHUB_REPO_SCOPE || environment.isBlank()) "repository" else "$environment environment"
    Service.VERCEL -> "Vercel · $project" + vercelPlaceLabel(environment).let { if (it.isEmpty()) "" else " · $it" }
    Service.FIREBASE -> "Firebase · " + label.ifBlank { "$environment app" }
    Service.WINDOWS -> "Windows · $project"
    else -> "$serviceLabel · " + listOf(project, environment).filter { it.isNotBlank() }.joinToString(" ")
}

fun EnvFile.countLine(): String {
    val secrets = entries.count { it.secret }
    val plain = entries.size - secrets
    val k = serviceKind
    return listOfNotNull(
        secrets.takeIf { it > 0 }?.let { "$it ${if (k == Service.ENV) (if (it == 1) "key" else "keys") else (if (it == 1) "secret" else "secrets")}" },
        plain.takeIf { it > 0 }?.let { "$it ${(k.plainLabel ?: "values").lowercase().let { l -> if (it == 1) l.removeSuffix("s") else l }}" },
    ).joinToString(" · ").ifEmpty { "Empty" }
}

// ---- exports ----

/** A value in single quotes for sh/bash/zsh: 'it'\''s'. */
fun shellQuote(v: String) = "'" + v.replace("'", "'\\''") + "'"

/**
 * gh CLI commands that set every secret and variable again, for moving a repo's Actions
 * settings or rebuilding them. [repo] is owner/name.
 */
fun githubCommands(set: EnvFile): String = buildString {
    val repo = set.project.trim()
    val scope = if (set.environment.isBlank() || set.environment == GITHUB_REPO_SCOPE) "" else " --env ${shellQuote(set.environment)}"
    for (e in set.entries) {
        val cmd = if (e.secret) "secret" else "variable"
        append("gh $cmd set ${e.key} --repo ${shellQuote(repo)}$scope --body ${shellQuote(e.value)}\n")
    }
}

/** Vercel CLI commands that add every env var to its environments. Run in the linked project folder. */
fun vercelCommands(set: EnvFile): String = buildString {
    for (e in set.entries.filter { it.secret }) {
        for (t in e.targets.ifEmpty { VERCEL_TARGETS }) {
            // A preview set for one branch adds the value for that git branch only.
            val branch = if (t == "preview") vercelBranch(set.environment).takeIf { it.isNotEmpty() }?.let { " " + shellQuote(it) } ?: "" else ""
            append("printf '%s' ${shellQuote(e.value)} | vercel env add ${e.key} $t$branch\n")
        }
    }
}

/** The env vars Vercel gives one environment, as a .env file (like `vercel env pull`). */
fun vercelDotenv(set: EnvFile, target: String): String =
    EnvParser.format(set.entries.filter { it.secret && (it.targets.isEmpty() || target in it.targets) }.map { it.copy(targets = emptyList()) })

/** firebaseConfig as the JavaScript object the Firebase console shows. */
fun firebaseConfigJs(set: EnvFile): String = buildString {
    append("const firebaseConfig = {\n")
    set.entries.filter { !it.secret && isWebConfigKey(it.key) }.forEach { append("  ${it.key}: \"${it.value.replace("\\", "\\\\").replace("\"", "\\\"")}\",\n") }
    append("};\n")
}

/** apiKey → API_KEY, messagingSenderId → MESSAGING_SENDER_ID. */
fun upperSnake(key: String): String = buildString {
    key.forEachIndexed { i, c ->
        if (c.isUpperCase() && i > 0 && !key[i - 1].isUpperCase()) append('_')
        append(c.uppercaseChar())
    }
}

/** Firebase config as .env lines with a framework prefix: NEXT_PUBLIC_FIREBASE_API_KEY=… */
fun firebaseDotenv(set: EnvFile, prefix: String): String =
    EnvParser.format(set.entries.filter { !it.secret && isWebConfigKey(it.key) }.map { EnvEntry(prefix + upperSnake(it.key), it.value) })

/** Keys that belong in a web firebaseConfig: not the Android package, the iOS bundle and OAuth IDs, or the per-app IDs from google-services.json. */
private fun isWebConfigKey(key: String) = key !in setOf("packageName", "bundleId", "clientId", "reversedClientId") && !key.startsWith(FirebaseConfig.APP_ID_PREFIX)

object FirebaseConfig {
    private val PAIR = Regex("""["']?([A-Za-z][A-Za-z0-9_]*)["']?\s*:\s*["']([^"']*)["']""")

    /** True for the firebaseConfig snippet from the console, or the same as JSON. */
    fun looksLikeConfig(text: String) = text.contains('{') && PAIR.containsMatchIn(text)

    /** Reads `apiKey: "…"` pairs from a pasted firebaseConfig object. */
    fun parse(text: String): List<EnvEntry> =
        PAIR.findAll(text).map { EnvEntry(it.groupValues[1], it.groupValues[2], secret = false) }.distinctBy { it.key }.toList()

    /** A Google service account key file: kept whole as one secret. */
    fun isServiceAccount(text: String) = text.trimStart().startsWith("{") && text.contains("\"service_account\"")

    /** The project ID inside a service account key, for naming it. */
    fun serviceAccountProject(text: String): String? =
        Regex(""""project_id"\s*:\s*"([^"]+)"""").find(text)?.groupValues?.get(1)

    /** An Android app's google-services.json. */
    fun isGoogleServices(text: String) = text.trimStart().startsWith("{") && (text.contains("\"project_info\"") || text.contains("\u201Cproject_info\u201D"))

    /**
     * The useful values of a google-services.json, named like firebaseConfig so the copy
     * buttons work the same: projectId, messagingSenderId, storageBucket, appId, apiKey and the
     * app's package name, from the first app. With several apps in the file (alpha, beta and
     * release, say), each app's ID is kept too, as appId.<package>.
     */
    fun parseGoogleServices(text: String): List<EnvEntry> {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return looseGoogleServices(text)
        fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val info = root["project_info"] as? JsonObject
        val clients = (root["client"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        val client = clients.firstOrNull()
        val clientInfo = client?.get("client_info") as? JsonObject
        val apiKey = ((client?.get("api_key") as? JsonArray)?.firstOrNull() as? JsonObject)?.str("current_key")
        return listOfNotNull(
            apiKey?.let { "apiKey" to it },
            info?.str("project_id")?.let { "projectId" to it },
            info?.str("project_number")?.let { "messagingSenderId" to it },
            info?.str("storage_bucket")?.let { "storageBucket" to it },
            clientInfo?.str("mobilesdk_app_id")?.let { "appId" to it },
            (clientInfo?.get("android_client_info") as? JsonObject)?.str("package_name")?.let { "packageName" to it },
        ).map { (k, v) -> EnvEntry(k, v, secret = false) } + if (clients.size < 2) emptyList() else clients.mapNotNull { c ->
            val ci = c["client_info"] as? JsonObject ?: return@mapNotNull null
            val pkg = (ci["android_client_info"] as? JsonObject)?.str("package_name") ?: return@mapNotNull null
            val id = ci.str("mobilesdk_app_id") ?: return@mapNotNull null
            EnvEntry(APP_ID_PREFIX + pkg, id, comment = "Android app $pkg", secret = false)
        }.distinctBy { it.key }
    }

    /**
     * The same values from a file that isn't valid JSON any more: cut short by the clipboard, or
     * with curly quotes from a chat app. Found by name, the first of each.
     */
    private fun looseGoogleServices(text: String): List<EnvEntry> {
        val t = text.replace('\u201C', '"').replace('\u201D', '"')
        fun find(name: String) = Regex("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").find(t)?.groupValues?.get(1)
        return listOfNotNull(
            find("current_key")?.let { "apiKey" to it },
            find("project_id")?.let { "projectId" to it },
            find("project_number")?.let { "messagingSenderId" to it },
            find("storage_bucket")?.let { "storageBucket" to it },
            find("mobilesdk_app_id")?.let { "appId" to it },
            find("package_name")?.let { "packageName" to it },
        ).map { (k, v) -> EnvEntry(k, v, secret = false) }
    }

    // ---- an iOS app's GoogleService-Info.plist ----

    private val PLIST_MARK = Regex("<key>\\s*(GOOGLE_APP_ID|GCM_SENDER_ID|BUNDLE_ID)\\s*</key>")
    private val PLIST_PAIR = Regex("<key>\\s*([^<]+?)\\s*</key>\\s*(?:<string>([^<]*)</string>|<(true|false)\\s*(?:/>|>\\s*</(?:true|false)>)|<integer>\\s*([^<]*?)\\s*</integer>|<real>\\s*([^<]*?)\\s*</real>)")

    /** The file Firebase gives for an iOS app: a property list with the app's IDs. */
    fun isInfoPlist(text: String) = text.contains("<key>") && PLIST_MARK.containsMatchIn(text)

    private fun unescapeXml(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
    private fun escapeXml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** Every key of a property list with its value as text ("true" and "false" for switches), in the file's order. */
    fun plistValues(text: String): Map<String, String> =
        PLIST_PAIR.findAll(text).associate { m ->
            val g = m.groupValues
            g[1] to unescapeXml(listOf(g[2], g[3], g[4], g[5]).firstOrNull { it.isNotEmpty() } ?: "")
        }

    /** What a GoogleService-Info.plist key is called here, the same names as firebaseConfig where there is one. */
    private val PLIST_NAMES = listOf(
        "API_KEY" to "apiKey", "PROJECT_ID" to "projectId", "GCM_SENDER_ID" to "messagingSenderId", "STORAGE_BUCKET" to "storageBucket",
        "GOOGLE_APP_ID" to "appId", "BUNDLE_ID" to "bundleId", "DATABASE_URL" to "databaseURL",
        "CLIENT_ID" to "clientId", "REVERSED_CLIENT_ID" to "reversedClientId",
    )

    /** The names an iOS or Android app's config usually has, offered as empty rows. */
    val IOS_KEYS = listOf("apiKey", "projectId", "messagingSenderId", "storageBucket", "appId", "bundleId")
    val ANDROID_KEYS = listOf("apiKey", "projectId", "messagingSenderId", "storageBucket", "appId", "packageName")

    /** The useful values of a GoogleService-Info.plist, named like firebaseConfig, plus the app's bundle ID. */
    fun parseInfoPlist(text: String): List<EnvEntry> {
        val v = plistValues(text)
        return PLIST_NAMES.mapNotNull { (from, to) -> v[from]?.takeIf { it.isNotBlank() }?.let { EnvEntry(to, it, secret = false) } }
    }

    /** The values of a kept config file, whichever of the two it is. */
    fun parseSource(text: String): List<EnvEntry> = if (isInfoPlist(text)) parseInfoPlist(text) else parseGoogleServices(text)

    /** A config file as one base64 line, the way a CI secret holds it. */
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    fun base64(text: String): String = kotlin.io.encoding.Base64.Default.encode(text.encodeToByteArray())

    /** The name Firebase gives the kept file. */
    fun sourceName(text: String) = if (isInfoPlist(text)) "GoogleService-Info.plist" else "google-services.json"

    /**
     * A GoogleService-Info.plist built from an iOS app's values, for a set typed in by hand; null
     * without an app ID or bundle ID. The switches are the ones Firebase writes by default.
     */
    fun infoPlist(entries: List<EnvEntry>): String? {
        fun v(k: String) = entries.firstOrNull { !it.secret && it.key == k }?.value?.takeIf { it.isNotBlank() }
        if (v("appId") == null || v("bundleId") == null) return null
        val rows = PLIST_NAMES.mapNotNull { (to, from) -> v(from)?.let { to to it } }.toMap()
        fun str(k: String) = rows[k]?.let { "\t<key>$k</key>\n\t<string>${escapeXml(it)}</string>\n" } ?: ""
        fun flag(k: String, on: Boolean) = "\t<key>$k</key>\n\t<${if (on) "true" else "false"}></${if (on) "true" else "false"}>\n"
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n")
            append("<plist version=\"1.0\">\n<dict>\n")
            append(str("CLIENT_ID")); append(str("REVERSED_CLIENT_ID")); append(str("API_KEY")); append(str("GCM_SENDER_ID"))
            append("\t<key>PLIST_VERSION</key>\n\t<string>1</string>\n")
            append(str("BUNDLE_ID")); append(str("PROJECT_ID")); append(str("STORAGE_BUCKET"))
            append(flag("IS_ADS_ENABLED", false)); append(flag("IS_ANALYTICS_ENABLED", false)); append(flag("IS_APPINVITE_ENABLED", true))
            append(flag("IS_GCM_ENABLED", true)); append(flag("IS_SIGNIN_ENABLED", true))
            append(str("GOOGLE_APP_ID")); append(str("DATABASE_URL"))
            append("</dict>\n</plist>\n")
        }
    }

    private val PRETTY = Json { prettyPrint = true; prettyPrintIndent = "  " }

    /**
     * A google-services.json built from an Android set's values, for a set whose file wasn't kept;
     * null without the project, its number, the API key or an app. It has every app of the set but
     * no OAuth clients: those are only in the file Firebase hands out.
     */
    fun googleServices(entries: List<EnvEntry>): String? {
        val plain = entries.filter { !it.secret }
        fun v(k: String) = plain.firstOrNull { it.key == k }?.value?.takeIf { it.isNotBlank() }
        val apps = androidApps(plain).filter { it.first.isNotBlank() && it.second.isNotBlank() }
        val project = v("projectId") ?: return null
        val number = v("messagingSenderId") ?: return null
        val key = v("apiKey") ?: return null
        if (apps.isEmpty()) return null
        val root = buildJsonObject {
            putJsonObject("project_info") {
                put("project_number", number); put("project_id", project)
                v("storageBucket")?.let { put("storage_bucket", it) }
            }
            putJsonArray("client") {
                apps.forEach { (pkg, id) ->
                    addJsonObject {
                        putJsonObject("client_info") { put("mobilesdk_app_id", id); putJsonObject("android_client_info") { put("package_name", pkg) } }
                        putJsonArray("oauth_client") {}
                        putJsonArray("api_key") { addJsonObject { put("current_key", key) } }
                        putJsonObject("services") { putJsonObject("appinvite_service") { putJsonArray("other_platform_oauth_client") {} } }
                    }
                }
            }
            put("configuration_version", "1")
        }
        return PRETTY.encodeToString(JsonObject.serializer(), root) + "\n"
    }

    /** A set's google-services.json: the one Firebase gave when it was kept, else one made from its values. */
    fun androidFile(set: EnvFile): String? =
        set.source.takeIf { isGoogleServices(it) }?.trim()
            ?: if (set.environment == "ios" || set.entries.any { it.key == "bundleId" && it.value.isNotBlank() }) null else googleServices(set.entries)

    /** google-services.json app IDs are kept as appId.com.example.app. */
    const val APP_ID_PREFIX = "appId."

    /** The Android apps in a Firebase set: package to app ID. */
    fun androidApps(entries: List<EnvEntry>): List<Pair<String, String>> {
        val many = entries.filter { it.key.startsWith(APP_ID_PREFIX) }.map { it.key.removePrefix(APP_ID_PREFIX) to it.value }
        if (many.isNotEmpty()) return many
        val pkg = entries.firstOrNull { it.key == "packageName" }?.value ?: return emptyList()
        val id = entries.firstOrNull { it.key == "appId" }?.value ?: return emptyList()
        return listOf(pkg to id)
    }
}
