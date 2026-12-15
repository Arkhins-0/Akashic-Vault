package com.arkhins.akashic.sync

import com.arkhins.akashic.vault.Vault
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

class CloudflareException(val status: Int, message: String) : Exception(message)

/** An account the token reaches. */
data class CfAccount(val id: String, val name: String)

/** A domain on Cloudflare: its zone. [status] is active, pending and so on. */
data class CfZone(val id: String, val name: String, val status: String, val accountId: String, val plan: String)

/** A DNS record of a zone. [proxied] is the orange cloud. */
data class CfDns(val type: String, val name: String, val content: String, val proxied: Boolean, val ttl: Int)

/** A variable of a Pages project or a Worker. [value] is null for a secret, which Cloudflare never gives back. */
data class CfVar(val name: String, val value: String?, val secret: Boolean)

/** A Pages project: where it is served, the branch it builds, and its variables for production and preview. */
data class CfPages(
    val accountId: String, val name: String, val subdomain: String, val branch: String, val domains: List<String>,
    val production: List<CfVar>, val preview: List<CfVar>,
)

/** A Worker script. */
data class CfWorker(val accountId: String, val name: String, val modified: String)

/**
 * What a Worker is bound to. Variables and secrets are [CfVar]s; the rest (KV, R2, D1, queues,
 * services) are named with what they point at in [target].
 */
data class CfBinding(val type: String, val name: String, val target: String)

/** A Worker's settings: its variables, its secrets by name, and its other bindings. */
data class CfWorkerSettings(val vars: List<CfVar>, val other: List<CfBinding>)

data class CfBucket(val accountId: String, val name: String, val created: String)
data class CfD1(val accountId: String, val id: String, val name: String, val created: String)

/** A Workers KV namespace. */
data class CfKv(val accountId: String, val id: String, val title: String)

/** A file in an R2 bucket. [key] is its whole path. */
data class CfObject(val key: String, val bytes: Long, val type: String, val modified: String)

/** What sits under one folder of a bucket: its files, the folders in it, and whether Cloudflare holds more. */
data class CfObjects(val files: List<CfObject>, val folders: List<String>, val more: Boolean)

/** A key of a KV namespace, with when it runs out (seconds since 1970) if it does. */
data class CfKvKey(val name: String, val expires: Long?)

/**
 * Cloudflare's API for what the app reads: accounts, zones and their DNS, Pages projects with
 * their variables, Workers with their variables and secret names, R2 buckets and D1 databases.
 * A token without a permission is refused that part only: [part] turns that refusal into null.
 */
class CloudflareClient(private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Whose token it is; blank when the token may not read the user. */
    /** Whose token it is: first and last name, else the email; blank when the token can't read the profile. */
    suspend fun me(token: String): String = try {
        (obj(api(token, "/user"))?.get("result") as? JsonObject)?.let { o -> personName(o.str("first_name"), o.str("last_name"), o.str("email")) }.orEmpty()
    } catch (e: CloudflareException) { "" }

    suspend fun accounts(token: String): List<CfAccount> =
        pages(token, "/accounts", 50).mapNotNull { o -> CfAccount(o.str("id") ?: return@mapNotNull null, o.str("name").orEmpty()) }

    suspend fun zones(token: String): List<CfZone> = pages(token, "/zones", 50).mapNotNull { o ->
        CfZone(
            o.str("id") ?: return@mapNotNull null, o.str("name").orEmpty(), o.str("status").orEmpty(),
            (o["account"] as? JsonObject)?.str("id").orEmpty(), (o["plan"] as? JsonObject)?.str("name").orEmpty(),
        )
    }.sortedBy { it.name }

    suspend fun dns(token: String, zoneId: String): List<CfDns> = pages(token, "/zones/${enc(zoneId)}/dns_records", 100).map { o ->
        CfDns(o.str("type").orEmpty(), o.str("name").orEmpty(), o.str("content").orEmpty(), o.bool("proxied") == true, o.int("ttl") ?: 1)
    }.sortedWith(compareBy({ it.name.count { c -> c == '.' } }, { it.name }, { it.type }))

    suspend fun pagesProjects(token: String, accountId: String): List<CfPages> =
        pages(token, "/accounts/${enc(accountId)}/pages/projects", 10).mapNotNull { o ->
            val name = o.str("name") ?: return@mapNotNull null
            val configs = o["deployment_configs"] as? JsonObject
            CfPages(
                accountId, name, o.str("subdomain").orEmpty(), o.str("production_branch").orEmpty(),
                (o["domains"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                vars(configs?.get("production") as? JsonObject), vars(configs?.get("preview") as? JsonObject),
            )
        }.sortedBy { it.name }

    /** One Pages project, read again for its variables. */
    suspend fun pagesProject(token: String, accountId: String, name: String): CfPages? =
        pagesProjects(token, accountId).firstOrNull { it.name == name }

    suspend fun workers(token: String, accountId: String): List<CfWorker> =
        list(api(token, "/accounts/${enc(accountId)}/workers/scripts")).mapNotNull { o ->
            CfWorker(accountId, o.str("id") ?: return@mapNotNull null, o.str("modified_on").orEmpty())
        }.sortedBy { it.name }

    suspend fun workerSettings(token: String, accountId: String, script: String): CfWorkerSettings {
        val o = obj(api(token, "/accounts/${enc(accountId)}/workers/scripts/${enc(script)}/settings"))
        val bindings = ((o?.get("result") as? JsonObject)?.get("bindings") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val vars = mutableListOf<CfVar>()
        val other = mutableListOf<CfBinding>()
        bindings.forEach { b ->
            val name = b.str("name") ?: return@forEach
            when (val type = b.str("type").orEmpty()) {
                "plain_text" -> vars += CfVar(name, b.str("text").orEmpty(), secret = false)
                "json" -> vars += CfVar(name, b["json"]?.toString().orEmpty(), secret = false)
                "secret_text" -> vars += CfVar(name, null, secret = true)
                else -> other += CfBinding(type, name, listOf("namespace_id", "bucket_name", "id", "database_id", "service", "queue_name", "index_name", "class_name")
                    .firstNotNullOfOrNull { b.str(it) }.orEmpty())
            }
        }
        return CfWorkerSettings(vars.sortedBy { it.name }, other.sortedBy { it.name })
    }

    suspend fun buckets(token: String, accountId: String): List<CfBucket> {
        val o = obj(api(token, "/accounts/${enc(accountId)}/r2/buckets"))
        val result = o?.get("result") as? JsonObject
        return (result?.get("buckets") as? JsonArray).orEmpty().mapNotNull { e ->
            val b = e as? JsonObject ?: return@mapNotNull null
            CfBucket(accountId, b.str("name") ?: return@mapNotNull null, b.str("creation_date").orEmpty())
        }.sortedBy { it.name }
    }

    suspend fun d1(token: String, accountId: String): List<CfD1> =
        pages(token, "/accounts/${enc(accountId)}/d1/database", 100).mapNotNull { o ->
            CfD1(accountId, o.str("uuid") ?: return@mapNotNull null, o.str("name").orEmpty(), o.str("created_at").orEmpty())
        }.sortedBy { it.name }

    /** The files and folders right under [prefix] in an R2 bucket, the first thousand. */
    suspend fun objects(token: String, accountId: String, bucket: String, prefix: String): CfObjects {
        val query = "?per_page=1000&delimiter=${enc("/")}" + (if (prefix.isNotEmpty()) "&prefix=${enc(prefix)}" else "")
        val o = obj(api(token, "/accounts/${enc(accountId)}/r2/buckets/${enc(bucket)}/objects$query"))
        val files = (o?.get("result") as? JsonArray).orEmpty().mapNotNull { e ->
            val f = e as? JsonObject ?: return@mapNotNull null
            val key = f.str("key") ?: return@mapNotNull null
            if (key == prefix) return@mapNotNull null
            CfObject(key, (f["size"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0,
                (f["http_metadata"] as? JsonObject)?.str("contentType").orEmpty(), f.str("last_modified").orEmpty())
        }
        val info = o?.get("result_info") as? JsonObject
        val folders = (info?.get("delimited") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return CfObjects(files.sortedBy { it.key.lowercase() }, folders.sortedBy { it.lowercase() }, info?.bool("is_truncated") == true)
    }

    /** Runs [sql] on a D1 database: the columns in their order, and each row's values as text. */
    suspend fun d1Query(token: String, accountId: String, database: String, sql: String): com.arkhins.akashic.dev.SqlResult {
        val body = kotlinx.serialization.json.buildJsonObject { put("sql", JsonPrimitive(sql)) }.toString()
        val o = obj(api(token, "/accounts/${enc(accountId)}/d1/database/${enc(database)}/raw", body))
        val first = (o?.get("result") as? JsonArray)?.firstOrNull() as? JsonObject
        val results = first?.get("results") as? JsonObject
        val columns = (results?.get("columns") as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
        val rows = (results?.get("rows") as? JsonArray).orEmpty().map { r ->
            (r as? JsonArray).orEmpty().map { v -> if (v is kotlinx.serialization.json.JsonNull) null else (v as? JsonPrimitive)?.content ?: v.toString() }
        }
        return com.arkhins.akashic.dev.SqlResult(columns, rows)
    }

    suspend fun kvNamespaces(token: String, accountId: String): List<CfKv> =
        pages(token, "/accounts/${enc(accountId)}/storage/kv/namespaces", 100).mapNotNull { o ->
            CfKv(accountId, o.str("id") ?: return@mapNotNull null, o.str("title").orEmpty())
        }.sortedBy { it.title.lowercase() }

    /** The first thousand keys of a namespace, and whether there are more. */
    suspend fun kvKeys(token: String, accountId: String, namespace: String): Pair<List<CfKvKey>, Boolean> {
        val o = obj(api(token, "/accounts/${enc(accountId)}/storage/kv/namespaces/${enc(namespace)}/keys?limit=1000"))
        val keys = (o?.get("result") as? JsonArray).orEmpty().mapNotNull { e ->
            val k = e as? JsonObject ?: return@mapNotNull null
            CfKvKey(k.str("name") ?: return@mapNotNull null, (k["expiration"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull())
        }
        val cursor = (o?.get("result_info") as? JsonObject)?.str("cursor")
        return keys to !cursor.isNullOrEmpty()
    }

    /** One KV value as it is kept: text, or whatever the bytes read as. */
    suspend fun kvValue(token: String, accountId: String, namespace: String, key: String): String =
        api(token, "/accounts/${enc(accountId)}/storage/kv/namespaces/${enc(namespace)}/values/${enc(key)}")

    // ---- internals ----

    private fun vars(config: JsonObject?): List<CfVar> {
        val env = config?.get("env_vars") as? JsonObject ?: return emptyList()
        return env.entries.mapNotNull { (k, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val secret = o.str("type") == "secret_text"
            CfVar(k, if (secret) null else o.str("value").orEmpty(), secret)
        }.sortedBy { it.name }
    }

    /** Every page of a list, up to ten. */
    /** The user's API tokens by name (GET /user/tokens). The token asking needs API Tokens Read, or it gets a 403. */
    suspend fun tokens(token: String): List<TokenName> = pages(token, "/user/tokens", 50).mapNotNull { o ->
        TokenName(
            "Cloudflare", o.str("id") ?: return@mapNotNull null, o.str("name").orEmpty(),
            created = o.str("issued_on").orEmpty(), used = o.str("last_used_on").orEmpty(), expires = o.str("expires_on").orEmpty(), note = o.str("status").orEmpty(),
        )
    }

    private suspend fun pages(token: String, path: String, perPage: Int): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        val join = if ('?' in path) "&" else "?"
        for (page in 1..10) {
            val o = obj(api(token, "$path${join}per_page=$perPage&page=$page")) ?: break
            val items = (o["result"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            out += items
            val info = o["result_info"] as? JsonObject
            val total = info?.int("total_pages")
            if (items.size < perPage || total == null || page >= total) break
        }
        return out
    }

    private fun list(text: String): List<JsonObject> = (obj(text)?.get("result") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    /** A GET, or a POST when there is a [body]. */
    private suspend fun api(token: String, path: String, body: String? = null): String {
        val r = try {
            http.request(if (body == null) "GET" else "POST", API + path, body, mapOf("Authorization" to "Bearer $token", "User-Agent" to GitHubClient.USER_AGENT), "application/json")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            throw CloudflareException(0, "No connection to Cloudflare. Check the internet and try again.")
        }
        if (r.status in 200..299) return r.body
        val message = ((obj(r.body)?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject)?.str("message")
        throw CloudflareException(r.status, when (r.status) {
            // A query Cloudflare couldn't run says why, in its own words.
            400 -> if (body != null && message != null) message else "Cloudflare doesn't accept this token. It may have run out or been deleted."
            401 -> "Cloudflare doesn't accept this token. It may have run out or been deleted."
            403 -> "This token isn't allowed to read this."
            404 -> "Cloudflare doesn't know this one."
            429 -> "Cloudflare asks to slow down. Try again in a minute."
            else -> message ?: "Cloudflare answered with an error (${r.status})."
        })
    }

    private fun obj(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject

    companion object {
        const val API = "https://api.cloudflare.com/client/v4"
        /** Where a token is made. A custom token with read access is enough. */
        const val NEW_TOKEN_URL = "https://dash.cloudflare.com/profile/api-tokens"

        private fun enc(s: String) = NeonClient.enc(s)
        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
        private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
        private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
    }
}

/**
 * A part of Cloudflare read with [block]; null when the token may not read it, so the page
 * says so for that part and shows the rest.
 */
suspend fun <T> cfPart(block: suspend () -> T): T? = try { block() } catch (e: CloudflareException) {
    if (e.status == 403 || e.status == 404) null else throw e
}

/** The optional Cloudflare connection: read accounts, domains, Pages, Workers and storage with an API token. */
class CloudflareAccount(vault: Vault, http: Http?) : KeyAccount(vault, Vault.CLOUDFLARE_FILE, http != null) {
    val client: CloudflareClient? = if (http != null) CloudflareClient(http) else null

    /** Signs in with an API token; Cloudflare is asked for the accounts it reaches before it's kept. */
    suspend fun signIn(raw: String): SignInResult {
        val c = client ?: return SignInResult.Failed("Cloudflare isn't available here.")
        val token = GitHubCli.clean(raw) ?: return SignInResult.Failed("That doesn't look like a Cloudflare API token.")
        val accounts = try { c.accounts(token) } catch (e: CloudflareException) {
            return SignInResult.Failed(if (e.status == 403) "This token can't see any account. Give it read access to the account when making it." else e.message ?: "")
        }
        if (accounts.isEmpty()) return SignInResult.Failed("This token reaches no account. Give it read access to an account when making it.")
        val name = cfOwner(c.me(token), accounts)
        keep(token, name, "", "")
        return SignInResult.Done(name)
    }

    /** Says whose key it is again: a name set since, or a key kept before names were read. */
    suspend fun refreshName(accounts: List<CfAccount>) {
        val c = client ?: return
        val t = token() ?: return
        rename(cfOwner(c.me(t), accounts))
    }
}

/** Cloudflare names an account "<email>'s Account" until it is renamed; that default is only the email. */
fun cfAccountName(name: String): String = name.removeSuffix("'s Account").removeSuffix("’s Account")

/** Whose Cloudflare key: the person's name or email, else the one account's, else "Cloudflare". */
fun cfOwner(me: String, accounts: List<CfAccount>): String =
    me.ifBlank { accounts.singleOrNull()?.name?.let(::cfAccountName).orEmpty() }.ifBlank { "Cloudflare" }
