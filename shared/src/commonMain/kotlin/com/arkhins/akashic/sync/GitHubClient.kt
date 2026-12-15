package com.arkhins.akashic.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** A GitHub call that didn't work, with words for the screen. [status] is the HTTP status, 0 for none. */
class GitHubException(val status: Int, message: String) : Exception(message)

/** The first step of the device flow: the code to type at [verificationUri]. */
data class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    /** Seconds the code lasts. */
    val expiresIn: Int,
    /** Seconds to wait between polls. */
    val interval: Int,
)

/** One poll of the device flow. */
sealed interface DevicePoll {
    data class Done(val token: String, val scopes: String) : DevicePoll
    data object Pending : DevicePoll
    /** Asked to slow down: wait [interval] seconds from now on. */
    data class SlowDown(val interval: Int) : DevicePoll
    data object Expired : DevicePoll
    data object Denied : DevicePoll
    data class Failed(val message: String) : DevicePoll
}

/** [scopes] is what GitHub says the token was granted ("repo, read:org"); null when it didn't say. */
data class GitHubUser(val login: String, val name: String, val avatarUrl: String, val scopes: String? = null)

data class GitHubRepo(
    val fullName: String, val name: String, val description: String, val private: Boolean, val updatedAt: String,
    val defaultBranch: String = "",
)

/**
 * A repo's secret scanning settings: scanning itself, and push protection, which stops a push that
 * holds a key. [offered] is false for a private repo without paid Secret Protection.
 */
data class ScanSettings(val scanning: Boolean, val pushProtection: Boolean, val offered: Boolean = true)

/** Reads [ScanSettings] from a repo as GitHub sends it; null when it doesn't say (not an admin of the repo). */
internal fun scanSettingsOf(o: JsonObject?): ScanSettings? {
    val sa = o?.get("security_and_analysis") as? JsonObject ?: return null
    fun on(name: String): Boolean? = ((sa[name] as? JsonObject)?.get("status") as? JsonPrimitive)?.content?.let { it == "enabled" }
    val scan = on("secret_scanning")
    val private = (o["private"] as? JsonPrimitive)?.content == "true"
    // Secret Protection is sold to organisations only: a person's private repo is never scanned.
    val personal = ((o["owner"] as? JsonObject)?.get("type") as? JsonPrimitive)?.content == "User"
    return when {
        scan == true -> ScanSettings(true, on("secret_scanning_push_protection") == true)
        private && personal -> ScanSettings(scanning = false, pushProtection = false, offered = false)
        scan != null -> ScanSettings(scan, on("secret_scanning_push_protection") == true)
        private -> ScanSettings(scanning = false, pushProtection = false, offered = false)
        else -> null
    }
}

/** A file attached to a release: its name, size in bytes, how often it was downloaded, and the link that downloads it. */
data class ReleaseAsset(val name: String, val size: Long, val downloads: Int, val url: String)

/** A release: its tag, title, when it came out, draft or pre-release, its page on GitHub and its files. */
data class GitHubRelease(
    val tag: String, val name: String, val publishedAt: String, val draft: Boolean, val prerelease: Boolean,
    val url: String, val assets: List<ReleaseAsset>,
)

/** A repo's latest release as the repo list shows it: its tag, when it came out, and its page. */
data class ReleaseMark(val tag: String, val publishedAt: String, val url: String)

/** A branch: its name, the commit it points at, and whether GitHub protects it. */
data class GitHubBranch(val name: String, val sha: String, val protected: Boolean)

/**
 * The account's repos. [hidden] is true when an organisation kept its repos back until the token
 * is authorised for it (single sign-on); [more] when the account has more than were read.
 */
class RepoList(val repos: List<GitHubRepo>, val hidden: Boolean = false, val more: Boolean = false)

/** Which repos a sign-in can see. */
enum class RepoReach {
    /** Private and public: a token with the repo scope. */
    ALL,
    /** A classic token without the repo scope: public repos only. */
    PUBLIC_ONLY,
    /** A fine-grained token: only the repos picked for it on github.com. */
    SELECTED,
    /** GitHub didn't say. */
    UNKNOWN;

    companion object {
        /** From the [token]'s kind and the scopes GitHub [granted] it (null when it sent none). */
        fun of(token: String, granted: String?): RepoReach = when {
            token.startsWith("github_pat_") -> SELECTED
            granted == null -> UNKNOWN
            granted.split(',', ' ').any { it.trim() == "repo" } -> ALL
            else -> PUBLIC_ONLY
        }
    }
}

/** A secret as GitHub lists it: the name and when it was last set, never the value. */
data class RemoteSecret(val name: String, val updatedAt: String)

data class RemoteVariable(val name: String, val value: String, val updatedAt: String)

/**
 * An open alert from GitHub's secret scanning: a key found in the repo's code or history.
 * [secret] is the leaked text, kept in memory only to find the vault item it matches.
 */
data class LeakAlert(val number: Int, val type: String, val createdAt: String, val url: String, val secret: String, val bypassed: Boolean = false)

/** A workflow file in .github/workflows and its text. */
data class WorkflowFile(val path: String, val text: String)

/** The kinds of key a GitHub account holds. */
enum class AccountKeyKind { SSH, SIGNING, GPG }

/**
 * A key on the GitHub account: an SSH key for git, an SSH key for signing commits, or a GPG key.
 * [key] is the public key text (for GPG, the armoured key or its ID).
 */
data class AccountKey(
    val id: Long, val kind: AccountKeyKind, val title: String, val key: String, val createdAt: String,
    val lastUsed: String = "", val expiresAt: String = "", val readOnly: Boolean = false, val keyId: String = "",
)

/** Where a set of secrets and variables lives: repo-wide, or in one of the repo's environments. */
data class ActionsScope(val owner: String, val repo: String, val environment: String?) {
    val label: String get() = if (environment == null) "$owner/$repo" else "$owner/$repo · $environment"

    companion object {
        /** From a GitHub set's project ("owner/name") and environment ("repository" or blank for repo-wide). */
        fun of(project: String, environment: String): ActionsScope? {
            val parts = project.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/').split('/')
            if (parts.size != 2 || parts.any { it.isBlank() }) return null
            val env = environment.trim().takeIf { it.isNotEmpty() && it != com.arkhins.akashic.dev.GITHUB_REPO_SCOPE }
            return ActionsScope(parts[0], parts[1], env)
        }
    }
}

/**
 * GitHub's REST API for what the app does with it: the device-flow sign-in, the user, their repos,
 * and Actions secrets and variables. Secrets are sealed to the repo's public key before they leave.
 */
class GitHubClient(private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true }

    // ---- sign-in (device flow, no client secret) ----

    suspend fun startDeviceFlow(clientId: String, scope: String = SCOPES): DeviceCode {
        val r = net { http.request("POST", "https://github.com/login/device/code", form("client_id" to clientId, "scope" to scope), WEB_HEADERS, FORM) }
        val o = obj(r.body)
        o?.str("error")?.let { throw GitHubException(r.status, deviceError(it, o.str("error_description"))) }
        if (r.status !in 200..299 || o == null) throw GitHubException(r.status, "GitHub didn't start the sign-in (${r.status}).")
        return DeviceCode(
            deviceCode = o.str("device_code") ?: throw GitHubException(r.status, "GitHub sent no device code."),
            userCode = o.str("user_code") ?: throw GitHubException(r.status, "GitHub sent no code."),
            verificationUri = o.str("verification_uri") ?: "https://github.com/login/device",
            expiresIn = o.int("expires_in") ?: 900,
            interval = o.int("interval") ?: 5,
        )
    }

    suspend fun pollDeviceFlow(clientId: String, deviceCode: String): DevicePoll {
        val r = net {
            http.request(
                "POST", "https://github.com/login/oauth/access_token",
                form("client_id" to clientId, "device_code" to deviceCode, "grant_type" to "urn:ietf:params:oauth:grant-type:device_code"),
                WEB_HEADERS, FORM,
            )
        }
        val o = obj(r.body) ?: return DevicePoll.Failed("GitHub sent an answer the app can't read (${r.status}).")
        o.str("access_token")?.let { return DevicePoll.Done(it, o.str("scope") ?: "") }
        return when (val e = o.str("error")) {
            "authorization_pending" -> DevicePoll.Pending
            "slow_down" -> DevicePoll.SlowDown(o.int("interval") ?: 10)
            "expired_token" -> DevicePoll.Expired
            "access_denied" -> DevicePoll.Denied
            null -> DevicePoll.Failed("GitHub didn't say what happened (${r.status}).")
            else -> DevicePoll.Failed(deviceError(e, o.str("error_description")))
        }
    }

    // ---- the account and its repos ----

    suspend fun user(token: String): GitHubUser {
        val r = call(token, "GET", "/user")
        val o = obj(r.body) ?: throw GitHubException(0, "GitHub sent an answer the app can't read.")
        return GitHubUser(o.str("login") ?: "", o.str("name") ?: "", o.str("avatar_url") ?: "", r.headers["x-oauth-scopes"])
    }

    /**
     * Every repo the account can reach, private ones included: its own, the ones it was invited
     * to, and its organisations'. Most recently updated first, up to [pages] × 100.
     */
    suspend fun repos(token: String, pages: Int = 10): RepoList {
        val out = mutableListOf<GitHubRepo>()
        var hidden = false
        var more = false
        for (page in 1..pages) {
            val r = call(token, "GET", "/user/repos?per_page=100&sort=updated&visibility=all&affiliation=owner,collaborator,organization_member&page=$page")
            if (r.headers["x-github-sso"]?.contains("partial-results") == true) hidden = true
            val arr = runCatching { json.parseToJsonElement(r.body) }.getOrNull() as? JsonArray ?: break
            arr.forEach { e -> (e as? JsonObject)?.let(::repoOf)?.let { out += it } }
            if (arr.size < 100) break
            if (page == pages) more = true
        }
        return RepoList(out.distinctBy { it.fullName.lowercase() }, hidden, more)
    }

    /** One repo by its owner/name, for a repo the list doesn't show. */
    suspend fun repo(token: String, fullName: String): GitHubRepo {
        val parts = fullName.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/').split('/')
        if (parts.size != 2 || parts.any { it.isBlank() }) throw GitHubException(0, "Write it as owner/name.")
        val o = obj(api(token, "GET", "/repos/" + enc(parts[0]) + "/" + enc(parts[1]))) ?: throw GitHubException(0, "GitHub sent an answer the app can't read.")
        return repoOf(o) ?: throw GitHubException(0, "GitHub sent an answer the app can't read.")
    }

    private fun repoOf(o: JsonObject): GitHubRepo? {
        val full = o.str("full_name") ?: return null
        return GitHubRepo(full, o.str("name") ?: full.substringAfter('/'), o.str("description") ?: "", o.bool("private") == true, o.str("updated_at") ?: "", o.str("default_branch") ?: "")
    }

    /** The repo's branches, up to 1,000. */
    suspend fun branches(token: String, fullName: String): List<GitHubBranch> {
        val (owner, name) = fullName.split('/').let { if (it.size == 2) it[0] to it[1] else throw GitHubException(0, "Write it as owner/name.") }
        val out = mutableListOf<GitHubBranch>()
        for (page in 1..10) {
            val text = api(token, "GET", "/repos/" + enc(owner) + "/" + enc(name) + "/branches?per_page=100&page=$page")
            val arr = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: break
            arr.forEach { e ->
                val o = e as? JsonObject ?: return@forEach
                val sha = ((o["commit"] as? JsonObject)?.str("sha")) ?: ""
                out += GitHubBranch(o.str("name") ?: return@forEach, sha, o.bool("protected") == true)
            }
            if (arr.size < 100) break
        }
        return out
    }

    /** The repo's releases, newest first, up to [max]; drafts are among them when the token may see them. */
    suspend fun releases(token: String, fullName: String, max: Int = RELEASES_READ): List<GitHubRelease> {
        val (owner, name) = fullName.split('/').let { if (it.size == 2) it[0] to it[1] else throw GitHubException(0, "Write it as owner/name.") }
        val text = api(token, "GET", "/repos/" + enc(owner) + "/" + enc(name) + "/releases?per_page=$max")
        val arr = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.let(::releaseOf) }
    }

    /**
     * The latest release of every repo the account reaches, by lower-case owner/name, in one
     * GraphQL read per 100 repos. Repos without a release are left out.
     */
    suspend fun latestReleases(token: String, pages: Int = 10): Map<String, ReleaseMark> {
        val out = mutableMapOf<String, ReleaseMark>()
        var after: String? = null
        val query = "query(\$after:String){viewer{repositories(first:100,after:\$after,affiliations:[OWNER,COLLABORATOR,ORGANIZATION_MEMBER],ownerAffiliations:[OWNER,COLLABORATOR,ORGANIZATION_MEMBER]){pageInfo{hasNextPage endCursor} nodes{nameWithOwner latestRelease{tagName publishedAt url}}}}}"
        for (page in 1..pages) {
            val cursor = after
            val body = buildJsonObject {
                put("query", query)
                put("variables", buildJsonObject { if (cursor != null) put("after", cursor) })
            }.toString()
            val o = obj(api(token, "POST", "/graphql", body)) ?: break
            val repos = ((o["data"] as? JsonObject)?.get("viewer") as? JsonObject)?.get("repositories") as? JsonObject ?: break
            (repos["nodes"] as? JsonArray).orEmpty().forEach { e ->
                val n = e as? JsonObject ?: return@forEach
                val full = n.str("nameWithOwner") ?: return@forEach
                val r = n["latestRelease"] as? JsonObject ?: return@forEach
                out[full.lowercase()] = ReleaseMark(r.str("tagName") ?: return@forEach, r.str("publishedAt") ?: "", r.str("url") ?: "")
            }
            val info = repos["pageInfo"] as? JsonObject
            if (info?.bool("hasNextPage") != true) break
            after = info.str("endCursor") ?: break
        }
        return out
    }

    private fun releaseOf(o: JsonObject): GitHubRelease? {
        val tag = o.str("tag_name") ?: return null
        val assets = (o["assets"] as? JsonArray).orEmpty().mapNotNull { e ->
            val a = e as? JsonObject ?: return@mapNotNull null
            ReleaseAsset(a.str("name") ?: return@mapNotNull null, a.long("size") ?: 0, a.int("download_count") ?: 0, a.str("browser_download_url") ?: return@mapNotNull null)
        }
        return GitHubRelease(tag, o.str("name") ?: "", o.str("published_at") ?: o.str("created_at") ?: "", o.bool("draft") == true, o.bool("prerelease") == true, o.str("html_url") ?: "", assets)
    }

    /** The names of the repo's environments (production, staging and so on). */
    suspend fun environments(token: String, owner: String, repo: String): List<String> {
        val out = mutableListOf<String>()
        for (page in 1..5) {
            val o = obj(api(token, "GET", "/repos/" + enc(owner) + "/" + enc(repo) + "/environments?per_page=100&page=$page")) ?: break
            val list = o["environments"] as? JsonArray ?: break
            list.forEach { e -> (e as? JsonObject)?.str("name")?.let { out += it } }
            if (list.size < 100) break
        }
        return out
    }

    // ---- Actions secrets and variables ----

    suspend fun secrets(token: String, s: ActionsScope): List<RemoteSecret> {
        val out = mutableListOf<RemoteSecret>()
        for (page in 1..10) {
            val o = obj(api(token, "GET", base(s) + "/secrets?per_page=100&page=$page")) ?: break
            val list = o["secrets"] as? JsonArray ?: break
            list.forEach { e -> (e as? JsonObject)?.let { out += RemoteSecret(it.str("name") ?: return@forEach, it.str("updated_at") ?: "") } }
            if (list.size < 100) break
        }
        return out
    }

    suspend fun variables(token: String, s: ActionsScope): List<RemoteVariable> {
        val out = mutableListOf<RemoteVariable>()
        for (page in 1..20) {
            // GitHub lists at most 30 variables a page.
            val o = obj(api(token, "GET", base(s) + "/variables?per_page=30&page=$page")) ?: break
            val list = o["variables"] as? JsonArray ?: break
            list.forEach { e ->
                (e as? JsonObject)?.let { out += RemoteVariable(it.str("name") ?: return@forEach, it.str("value") ?: "", it.str("updated_at") ?: "") }
            }
            if (list.size < 30) break
        }
        return out
    }

    /** The key secrets are sealed to: (key_id, 32-byte X25519 public key). */
    suspend fun publicKey(token: String, s: ActionsScope): Pair<String, ByteArray> {
        val o = obj(api(token, "GET", base(s) + "/secrets/public-key")) ?: throw GitHubException(0, "GitHub sent no public key.")
        val id = o.str("key_id") ?: throw GitHubException(0, "GitHub sent no key ID.")
        val key = o.str("key")?.let(::unb64) ?: throw GitHubException(0, "GitHub sent no public key.")
        if (key.size != 32) throw GitHubException(0, "GitHub's public key isn't the expected size.")
        return id to key
    }

    /** Seals [value] to the repo's key and sets the secret. */
    suspend fun putSecret(token: String, s: ActionsScope, name: String, value: String, key: Pair<String, ByteArray>) {
        val sealed = b64(SealedBox.seal(value.encodeToByteArray(), key.second))
        val body = buildJsonObject { put("encrypted_value", sealed); put("key_id", key.first) }.toString()
        api(token, "PUT", base(s) + "/secrets/" + enc(name), body)
    }

    /** Creates the variable, or changes it when [exists]. */
    suspend fun putVariable(token: String, s: ActionsScope, name: String, value: String, exists: Boolean) {
        val body = buildJsonObject { put("name", name); put("value", value) }.toString()
        if (exists) api(token, "PATCH", base(s) + "/variables/" + enc(name), body)
        else api(token, "POST", base(s) + "/variables", body)
    }

    /** The organisation's secrets this repo may use (names only). Empty for a personal repo. */
    suspend fun orgSecrets(token: String, owner: String, repo: String): List<String> {
        val o = obj(api(token, "GET", "/repos/" + enc(owner) + "/" + enc(repo) + "/actions/organization-secrets?per_page=100")) ?: return emptyList()
        return (o["secrets"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("name") }
    }

    suspend fun orgVariables(token: String, owner: String, repo: String): List<String> {
        val o = obj(api(token, "GET", "/repos/" + enc(owner) + "/" + enc(repo) + "/actions/organization-variables?per_page=30")) ?: return emptyList()
        return (o["variables"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("name") }
    }

    // ---- security ----

    /**
     * The repo's open secret-scanning alerts. A 404 means secret scanning is off for the repo (or
     * the token can't see alerts); the caller says so.
     */
    suspend fun leakAlerts(token: String, owner: String, repo: String): List<LeakAlert> {
        val out = mutableListOf<LeakAlert>()
        for (page in 1..5) {
            val text = api(token, "GET", "/repos/" + enc(owner) + "/" + enc(repo) + "/secret-scanning/alerts?state=open&per_page=100&page=$page")
            val arr = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: break
            arr.forEach { e ->
                val o = e as? JsonObject ?: return@forEach
                out += LeakAlert(
                    o.int("number") ?: 0, o.str("secret_type_display_name") ?: o.str("secret_type") ?: "Secret",
                    o.str("created_at") ?: "", o.str("html_url") ?: "", o.str("secret") ?: "", o.bool("push_protection_bypassed") == true,
                )
            }
            if (arr.size < 100) break
        }
        return out
    }

    /**
     * Whether secret scanning and push protection are on for the repo, as its settings say. Only
     * someone who runs the repo is told; null when GitHub doesn't say. A private repo whose
     * settings leave scanning out isn't offered it (it comes with paid Secret Protection).
     */
    suspend fun scanning(token: String, owner: String, repo: String): ScanSettings? =
        scanSettingsOf(obj(api(token, "GET", "/repos/" + enc(owner) + "/" + enc(repo))))

    /** Turns on secret scanning and push protection. Throws when the token may not change the repo's settings. */
    suspend fun turnOnScanning(token: String, owner: String, repo: String) {
        api(token, "PATCH", "/repos/" + enc(owner) + "/" + enc(repo),
            """{"security_and_analysis":{"secret_scanning":{"status":"enabled"},"secret_scanning_push_protection":{"status":"enabled"}}}""")
    }

    /**
     * The names at the top of the repo's default branch, a folder's ending in "/". Enough to tell
     * what it is built for (a Gradle project, an Xcode project, a package.json). Empty for an empty repo.
     */
    suspend fun rootNames(token: String, owner: String, repo: String): List<String> {
        val list = try { api(token, "GET", "/repos/" + enc(owner) + "/" + enc(repo) + "/contents/") } catch (e: GitHubException) {
            if (e.status == 404) return emptyList() else throw e
        }
        val arr = runCatching { json.parseToJsonElement(list) }.getOrNull() as? JsonArray ?: return emptyList()
        return arr.mapNotNull { it as? JsonObject }.mapNotNull { o -> o.str("name")?.let { if (o.str("type") == "dir") "$it/" else it } }
    }

    /** The workflow files of the repo's default branch, up to [max]. Empty when it has none. */
    suspend fun workflows(token: String, owner: String, repo: String, max: Int = 30): List<WorkflowFile> {
        val base = "/repos/" + enc(owner) + "/" + enc(repo) + "/contents/"
        val list = try { api(token, "GET", base + ".github/workflows") } catch (e: GitHubException) {
            if (e.status == 404) return emptyList() else throw e
        }
        val arr = runCatching { json.parseToJsonElement(list) }.getOrNull() as? JsonArray ?: return emptyList()
        return arr.mapNotNull { it as? JsonObject }
            .filter { it.str("type") == "file" && (it.str("name").orEmpty().endsWith(".yml") || it.str("name").orEmpty().endsWith(".yaml")) }
            .take(max)
            .mapNotNull { f ->
                val path = f.str("path") ?: return@mapNotNull null
                val o = obj(api(token, "GET", base + path.split('/').joinToString("/") { enc(it) })) ?: return@mapNotNull null
                val text = o.str("content")?.let { c -> unb64(c.filterNot { it.isWhitespace() }) }?.decodeToString() ?: return@mapNotNull null
                WorkflowFile(path, text)
            }
    }

    // ---- the account's keys ----

    /** The account's SSH keys, signing keys and GPG keys. A kind the token may not read is left out and named in the result's second part. */
    suspend fun accountKeys(token: String): Pair<List<AccountKey>, List<AccountKeyKind>> {
        val out = mutableListOf<AccountKey>()
        val refused = mutableListOf<AccountKeyKind>()
        suspend fun read(kind: AccountKeyKind, path: String, each: (JsonObject) -> AccountKey?) {
            val text = try { api(token, "GET", path) } catch (e: GitHubException) {
                if (e.status == 403 || e.status == 404) { refused += kind; return } else throw e
            }
            (runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray).orEmpty().forEach { (it as? JsonObject)?.let(each)?.let { k -> out += k } }
        }
        read(AccountKeyKind.SSH, "/user/keys?per_page=100") { o ->
            AccountKey(o.long("id") ?: return@read null, AccountKeyKind.SSH, o.str("title") ?: "", o.str("key") ?: "", o.str("created_at") ?: "",
                lastUsed = o.str("last_used") ?: "", readOnly = o.bool("read_only") == true)
        }
        read(AccountKeyKind.SIGNING, "/user/ssh_signing_keys?per_page=100") { o ->
            AccountKey(o.long("id") ?: return@read null, AccountKeyKind.SIGNING, o.str("title") ?: "", o.str("key") ?: "", o.str("created_at") ?: "")
        }
        read(AccountKeyKind.GPG, "/user/gpg_keys?per_page=100") { o ->
            val emails = (o["emails"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("email") }
            AccountKey(o.long("id") ?: return@read null, AccountKeyKind.GPG, o.str("name") ?: emails.firstOrNull() ?: "GPG key",
                o.str("public_key") ?: "", o.str("created_at") ?: "", expiresAt = o.str("expires_at") ?: "", keyId = o.str("key_id") ?: "")
        }
        return out to refused
    }

    /** Adds a public key to the account: an SSH key for git, or one for signing. */
    suspend fun addKey(token: String, kind: AccountKeyKind, title: String, key: String) {
        val body = buildJsonObject { put("title", title); put("key", key.trim()) }.toString()
        when (kind) {
            AccountKeyKind.SSH -> api(token, "POST", "/user/keys", body)
            AccountKeyKind.SIGNING -> api(token, "POST", "/user/ssh_signing_keys", body)
            AccountKeyKind.GPG -> api(token, "POST", "/user/gpg_keys", buildJsonObject { put("name", title); put("armored_public_key", key.trim()) }.toString())
        }
    }

    suspend fun removeKey(token: String, key: AccountKey) {
        api(token, "DELETE", when (key.kind) {
            AccountKeyKind.SSH -> "/user/keys/${key.id}"
            AccountKeyKind.SIGNING -> "/user/ssh_signing_keys/${key.id}"
            AccountKeyKind.GPG -> "/user/gpg_keys/${key.id}"
        })
    }

    suspend fun deleteSecret(token: String, s: ActionsScope, name: String) { api(token, "DELETE", base(s) + "/secrets/" + enc(name)) }
    suspend fun deleteVariable(token: String, s: ActionsScope, name: String) { api(token, "DELETE", base(s) + "/variables/" + enc(name)) }

    // ---- internals ----

    private fun base(s: ActionsScope): String {
        val repo = "/repos/" + enc(s.owner) + "/" + enc(s.repo)
        return if (s.environment == null) "$repo/actions" else "$repo/environments/" + enc(s.environment)
    }

    /** A REST call; the body on success, a [GitHubException] with plain words otherwise. */
    private suspend fun api(token: String, method: String, path: String, body: String? = null): String = call(token, method, path, body).body

    /** The same, with the reply's headers. */
    private suspend fun call(token: String, method: String, path: String, body: String? = null): HttpResponse {
        val headers = mapOf(
            "Authorization" to "Bearer $token",
            "Accept" to "application/vnd.github+json",
            "X-GitHub-Api-Version" to "2022-11-28",
            "User-Agent" to USER_AGENT,
        )
        val r = net { http.request(method, API + path, body, headers) }
        if (r.status in 200..299) return r
        val message = obj(r.body)?.str("message")
        throw GitHubException(r.status, apiError(r.status, message))
    }

    private suspend fun net(block: suspend () -> HttpResponse): HttpResponse =
        try { block() } catch (e: GitHubException) { throw e } catch (e: Exception) {
            throw GitHubException(0, "No connection to GitHub. Check the internet and try again.")
        }

    private fun obj(text: String): JsonObject? = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

    companion object {
        const val API = "https://api.github.com"
        const val USER_AGENT = "Akashic-Vault"
        /** How many releases a repo's page reads. */
        const val RELEASES_READ = 30
        /** What a sign-in asks for: repos and their Actions secrets, and the account's SSH, signing and GPG keys. */
        const val SCOPES = "repo admin:public_key admin:ssh_signing_key admin:gpg_key"
        private const val FORM = "application/x-www-form-urlencoded"
        private val WEB_HEADERS = mapOf("Accept" to "application/json", "User-Agent" to USER_AGENT)

        fun apiError(status: Int, message: String?): String = when (status) {
            401 -> "GitHub no longer accepts this sign-in. Sign out and sign in again."
            403 -> "GitHub refused. The sign-in needs the repo scope, and you need to be an admin of the repo" +
                (message?.let { " ($it)" } ?: "") + "."
            404 -> "Not found. The repo or environment doesn't exist, or this account can't see it."
            422 -> "GitHub didn't accept it" + (message?.let { ": $it" } ?: "") + "."
            else -> "GitHub answered $status" + (message?.let { ": $it" } ?: "") + "."
        }

        private fun deviceError(code: String, description: String?): String = when (code) {
            "device_flow_disabled" -> "Device sign-in isn't turned on for this build's GitHub app."
            "incorrect_client_credentials" -> "This build's GitHub client ID isn't right."
            "unsupported_grant_type", "incorrect_device_code" -> "GitHub didn't accept the sign-in. Start again."
            else -> description ?: code
        }

        private fun form(vararg pairs: Pair<String, String>) = pairs.joinToString("&") { (k, v) -> enc(k) + "=" + enc(v) }

        /** Percent-encodes everything but unreserved characters (RFC 3986). */
        fun enc(s: String): String = buildString {
            s.encodeToByteArray().forEach { b ->
                val c = b.toInt() and 0xFF
                val ch = c.toChar()
                if (ch.isLetterOrDigit() && c < 128 || ch == '-' || ch == '_' || ch == '.' || ch == '~') append(ch)
                else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
            }
        }

        @OptIn(ExperimentalEncodingApi::class)
        private fun b64(b: ByteArray) = Base64.encode(b)

        @OptIn(ExperimentalEncodingApi::class)
        private fun unb64(s: String) = runCatching { Base64.decode(s.trim()) }.getOrNull()

        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
        private fun JsonObject.long(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
        private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
    }
}
