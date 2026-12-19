package com.arkhins.akashic.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import com.arkhins.akashic.dev.PgUrl
import com.arkhins.akashic.dev.SqlResult
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class NeonException(val status: Int, message: String) : Exception(message)

data class NeonOrg(val id: String, val name: String)

data class NeonProject(
    val id: String, val name: String, val region: String, val pgVersion: Int, val orgId: String,
    /** False when the project doesn't keep role passwords: connection strings then come without one. */
    val storesPasswords: Boolean,
    /** What the project holds, all branches with their history (bytes); 0 when Neon doesn't say. */
    val storageBytes: Long = 0,
    /** Compute used this month, weighted by size (seconds at 1 CU); 0 when Neon doesn't say. */
    val computeSeconds: Long = 0,
)

/** A branch: its own copy of the data, with its own hosts and passwords. [state] is init, resetting, ready or archived. */
data class NeonBranch(val id: String, val name: String, val default: Boolean, val state: String, val protected: Boolean,
    /** How much data the branch holds, in bytes; 0 when Neon doesn't say. */
    val bytes: Long = 0)

/** A compute endpoint: the host a branch is reached at. */
data class NeonEndpoint(val id: String, val host: String, val branchId: String, val readWrite: Boolean)

data class NeonRole(val name: String, val protected: Boolean)

/**
 * Neon's API for what the app reads: organizations, projects, their branches, databases and
 * roles, and the connection string of one. Read only: nothing on Neon is changed.
 */
class NeonClient(private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true }

    /** The organizations the key reaches. An organization or project key gives the one it belongs to. */
    suspend fun orgs(token: String): List<NeonOrg> =
        list(api(token, "/users/me/organizations"), "organizations").mapNotNull { o -> NeonOrg(o.str("id").ifBlank { return@mapNotNull null }, o.str("name").ifBlank { o.str("handle") }) }

    /** Whose key this is; blank for a key that isn't a person's. */
    suspend fun me(token: String): String = try {
        obj(api(token, "/users/me"))?.let { o -> personName(o.str("name"), o.str("last_name"), o.str("email")) }.orEmpty()
    } catch (e: NeonException) { "" }

    /** Every project of [orgId], or of the key itself when it is null. */
    suspend fun projects(token: String, orgId: String?): List<NeonProject> {
        val all = mutableListOf<NeonProject>()
        var cursor = ""
        // The last page isn't marked: it ends on an empty page or a cursor that doesn't move.
        repeat(MAX_PAGES) {
            val o = obj(api(token, "/projects?limit=$PAGE" + (if (orgId.isNullOrBlank()) "" else "&org_id=" + enc(orgId)) + (if (cursor.isBlank()) "" else "&cursor=" + enc(cursor))))
            val page = (o?.get("projects") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::project) }
            all += page
            val next = (o?.get("pagination") as? JsonObject)?.str("cursor").orEmpty()
            if (page.size < PAGE || next.isBlank() || next == cursor) return all.distinctBy { it.id }
            cursor = next
        }
        return all.distinctBy { it.id }
    }

    /** The branches, the default one first. */
    suspend fun branches(token: String, projectId: String): List<NeonBranch> =
        list(api(token, "/projects/${enc(projectId)}/branches"), "branches").mapNotNull { b ->
            NeonBranch(b.str("id").ifBlank { return@mapNotNull null }, b.str("name"), b.bool("default") || b.bool("primary"), b.str("current_state"), b.bool("protected"), (b["logical_size"] as? JsonPrimitive)?.longOrNull ?: 0)
        }.sortedWith(compareBy({ !it.default }, { it.name.lowercase() }))

    suspend fun endpoints(token: String, projectId: String): List<NeonEndpoint> =
        list(api(token, "/projects/${enc(projectId)}/endpoints"), "endpoints").mapNotNull { e ->
            NeonEndpoint(e.str("id").ifBlank { return@mapNotNull null }, e.str("host"), e.str("branch_id"), e.str("type") != "read_only")
        }

    /** The names of a branch's databases. */
    suspend fun databases(token: String, projectId: String, branchId: String): List<String> =
        list(api(token, "/projects/${enc(projectId)}/branches/${enc(branchId)}/databases"), "databases").map { it.str("name") }.filter { it.isNotBlank() }

    suspend fun roles(token: String, projectId: String, branchId: String): List<NeonRole> =
        list(api(token, "/projects/${enc(projectId)}/branches/${enc(branchId)}/roles"), "roles").mapNotNull { r -> NeonRole(r.str("name").ifBlank { return@mapNotNull null }, r.bool("protected")) }

    /** The connection string of one database and role on a branch, through the pooler or straight to the database. */
    suspend fun connectionUri(token: String, projectId: String, branchId: String, database: String, role: String, pooled: Boolean): String =
        obj(api(token, "/projects/${enc(projectId)}/connection_uri?branch_id=${enc(branchId)}&database_name=${enc(database)}&role_name=${enc(role)}&pooled=$pooled"))
            ?.str("uri").orEmpty().ifBlank { throw NeonException(0, "Neon sent an answer the app can't read.") }
            // Whatever Neon chose to answer with, the string asked for is the one given.
            .let { PgUrl.neon(it, pooled) }

    /**
     * Runs one query over HTTPS inside a read-only transaction: it can look and change nothing.
     * [uri] is the branch's connection string. It is sent to Neon's own address and nowhere else.
     */
    suspend fun sql(uri: String, query: String): SqlResult {
        val whole = PgUrl.neon(uri.trim(), false)
        val host = PgUrl.parse(whole)?.host.orEmpty()
        if (!host.startsWith("ep-") || !host.endsWith(".neon.tech") || whole.any { it.code !in 33..126 }) throw NeonException(0, "This isn't a Neon address, so the app won't send its password there.")
        val headers = mapOf("Neon-Connection-String" to whole, "Neon-Raw-Text-Output" to "true", "Neon-Array-Mode" to "true", "Neon-Batch-Read-Only" to "true",
            "Accept" to "application/json", "User-Agent" to GitHubClient.USER_AGENT)
        val body = buildJsonObject { putJsonArray("queries") { addJsonObject { put("query", query) } } }.toString()
        val r = try { http.request("POST", "https://api." + host.substringAfter('.') + "/sql", body, headers, "application/json") } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw NeonException(0, requestFailed("Neon", e))
        }
        if (r.status !in 200..299) {
            val message = obj(r.body)?.str("message").orEmpty().trim()
            throw NeonException(r.status, when {
                "password authentication failed" in message -> httpFail("Neon", r.status, message, "Neon didn't accept this role's password")
                "endpoint is disabled" in message -> httpFail("Neon", r.status, message, "This branch's database is switched off on Neon")
                r.status == 507 -> httpFail("Neon", r.status, message, "That's too much to read at once")
                message.isNotBlank() -> httpFail("The database", r.status, message)
                else -> httpFail("Neon", r.status, null)
            })
        }
        val o = obj(r.body)
        val one = (o?.get("results") as? JsonArray)?.firstOrNull() as? JsonObject ?: o ?: throw NeonException(0, "Neon sent an answer the app can't read.")
        val columns = (one["fields"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("name") }
        return SqlResult(columns, (one["rows"] as? JsonArray).orEmpty().map { row ->
            when (row) {
                is JsonArray -> row.map { SupabaseClient.text(it) }
                is JsonObject -> columns.map { SupabaseClient.text(row[it]) }
                else -> emptyList()
            }
        })
    }

    private fun project(p: JsonObject): NeonProject? = NeonProject(
        p.str("id").ifBlank { return null }, p.str("name"), p.str("region_id"),
        (p["pg_version"] as? JsonPrimitive)?.intOrNull ?: 0, p.str("org_id"),
        (p["store_passwords"] as? JsonPrimitive)?.booleanOrNull != false,
        storageBytes = p.long("synthetic_storage_size"),
        computeSeconds = p.long("compute_time_seconds").takeIf { it > 0 } ?: p.long("cpu_used_sec"),
    )

    private fun JsonObject.long(k: String): Long = (this[k] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toDoubleOrNull()?.toLong() } ?: 0

    /** The plan of the key's owner as Neon names it ("free", "launch", "scale"…); blank when Neon doesn't say. */
    suspend fun plan(token: String): String = try {
        obj(api(token, "/users/me"))?.str("plan").orEmpty()
    } catch (e: NeonException) { "" }

    /** The account's API keys by name (GET /api_keys). Neon never gives the keys themselves. */
    suspend fun apiKeys(token: String): List<TokenName> {
        val text = api(token, "/api_keys")
        val list = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: return emptyList()
        return list.mapNotNull { it as? JsonObject }.filter { it.str("id").isNotEmpty() }
            .map { o -> TokenName("Neon", o.str("id"), o.str("name"), created = o.str("created_at"), used = o.str("last_used_at")) }
    }

    private suspend fun api(token: String, path: String): String {
        val headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/json", "User-Agent" to GitHubClient.USER_AGENT)
        val r = try { http.request("GET", API + path, null, headers, "application/json") } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw NeonException(0, requestFailed("Neon", e))
        }
        if (r.status in 200..299) return r.body
        val message = obj(r.body)?.str("message").orEmpty().ifBlank { null }
        throw NeonException(r.status, httpFail("Neon", r.status, message, when (r.status) {
            401 -> "The API key expired or was revoked. Sign out and sign in again"
            403 -> "The key isn't allowed to do this, or doesn't reach this project"
            404 -> "This project, branch or role doesn't exist on Neon, or the key can't see it"
            412 -> "This project doesn't keep passwords, so Neon can't show the connection string"
            423 -> "Neon is busy with another change to this project. Try again in a moment"
            429 -> "Too many requests in a short time. Wait a minute"
            else -> null
        }))
    }

    private fun obj(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
    private fun list(text: String, key: String): List<JsonObject> = (obj(text)?.get(key) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    companion object {
        const val API = "https://console.neon.tech/api/v2"
        const val PAGE = 100
        private const val MAX_PAGES = 5
        /** Neon's page for a new API key. */
        const val NEW_KEY_URL = "https://console.neon.tech/app/settings/api-keys"

        internal fun enc(s: String) = buildString {
            s.encodeToByteArray().forEach { b ->
                val c = b.toInt() and 0xFF
                if (c.toChar().isLetterOrDigit() && c < 128 || c.toChar() in "-_.~") append(c.toChar()) else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull == true
    }
}
