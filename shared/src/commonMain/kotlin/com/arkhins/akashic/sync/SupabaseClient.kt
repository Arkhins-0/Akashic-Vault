package com.arkhins.akashic.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.arkhins.akashic.dev.DbBucket
import com.arkhins.akashic.dev.SqlResult
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

class SupabaseException(val status: Int, message: String) : Exception(message)

data class SupabaseProject(
    /** The project's reference: the first part of its address, ref.supabase.co. */
    val ref: String, val name: String, val region: String,
    /** As Supabase names it: ACTIVE_HEALTHY, INACTIVE (paused), COMING_UP… */
    val status: String,
    val org: String, val dbHost: String, val postgres: String,
) {
    val url: String get() = "https://$ref.supabase.co"
    val health: SupabaseHealth get() = SupabaseHealth.of(status)
}

/** The few states a person cares about. */
enum class SupabaseHealth {
    HEALTHY, PAUSED, CHANGING, UNHEALTHY;

    companion object {
        fun of(status: String): SupabaseHealth = when (status.uppercase()) {
            "ACTIVE_HEALTHY" -> HEALTHY
            "INACTIVE", "PAUSING", "REMOVED", "GOING_DOWN" -> PAUSED
            "ACTIVE_UNHEALTHY", "INIT_FAILED", "PAUSE_FAILED", "RESTORE_FAILED" -> UNHEALTHY
            else -> CHANGING
        }
    }
}

/**
 * One API key of a project. [value] is null when Supabase kept it back (the token can't reveal
 * secrets). [type] is legacy, publishable or secret; older projects have the legacy pair anon and
 * service_role, newer ones publishable and secret keys.
 */
data class SupabaseKey(val name: String, val type: String, val value: String?) {
    /** A key that must stay on a server: it passes every row rule. */
    val secret: Boolean get() = type == "secret" || name == "service_role" || value?.startsWith("sb_secret_") == true
}

/** The shared pooler a project's database is reached through. [mode] is transaction or session. */
data class SupabasePooler(val host: String, val port: Int, val user: String, val database: String, val mode: String)

/**
 * Supabase's Management API for what the app reads: projects, their API keys, the pooler address
 * and the names of the Edge Function secrets. Read only: nothing on Supabase is changed.
 */
class SupabaseClient(private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Whose token this is; blank when the token isn't allowed to ask. */
    suspend fun profile(token: String): String = try {
        obj(api(token, "/v1/profile"))?.let { o -> personName(o.str("first_name"), o.str("last_name"), o.str("primary_email")).ifBlank { o.str("username") } }.orEmpty()
    } catch (e: SupabaseException) { "" }

    /** Organization slugs to their names; empty when the token isn't allowed to list them. */
    suspend fun orgs(token: String): Map<String, String> = try {
        arr(api(token, "/v1/organizations")).associate { o -> o.str("slug").ifBlank { o.str("id") } to o.str("name") }
    } catch (e: SupabaseException) { if (e.status == 401 || e.status == 0) throw e else emptyMap() }

    suspend fun projects(token: String): List<SupabaseProject> =
        arr(api(token, "/v1/projects")).mapNotNull { p ->
            val db = p["database"] as? JsonObject
            SupabaseProject(
                p.str("ref").ifBlank { p.str("id") }.ifBlank { return@mapNotNull null }, p.str("name"), p.str("region"), p.str("status"),
                p.str("organization_slug").ifBlank { p.str("organization_id") }, db?.str("host").orEmpty(), db?.str("postgres_engine").orEmpty(),
            )
        }.sortedBy { it.name.lowercase() }

    /**
     * The project's API keys with their values. A token that may list keys but not reveal them
     * gets the names, and the values Supabase still shows (the public ones).
     */
    suspend fun keys(token: String, ref: String): List<SupabaseKey> {
        val text = try { api(token, "/v1/projects/${enc(ref)}/api-keys?reveal=true") } catch (e: SupabaseException) {
            if (e.status != 403) throw e
            api(token, "/v1/projects/${enc(ref)}/api-keys")
        }
        return arr(text).mapNotNull { k ->
            val name = k.str("name").ifBlank { return@mapNotNull null }
            val type = k.str("type").ifBlank { if (name == "anon" || name == "service_role") "legacy" else "" }
            SupabaseKey(name, type, k.str("api_key").takeIf(::whole))
        }
    }

    /** The pooler addresses, the main database's first. Empty when the token isn't allowed to read them. */
    suspend fun pooler(token: String, ref: String): List<SupabasePooler> = try {
        arr(api(token, "/v1/projects/${enc(ref)}/config/database/pooler")).filter { it.str("database_type").let { t -> t.isBlank() || t == "PRIMARY" } }.mapNotNull { p ->
            SupabasePooler(p.str("db_host").ifBlank { return@mapNotNull null }, (p["db_port"] as? JsonPrimitive)?.intOrNull ?: 6543, p.str("db_user"), p.str("db_name").ifBlank { "postgres" }, p.str("pool_mode"))
        }
    } catch (e: SupabaseException) { if (e.status == 401 || e.status == 0) throw e else emptyList() }

    /** The names of the Edge Function secrets. Empty when the token isn't allowed to read them. */
    suspend fun secretNames(token: String, ref: String): List<String> = try {
        arr(api(token, "/v1/projects/${enc(ref)}/secrets")).map { it.str("name") }.filter { it.isNotBlank() }.sortedBy { it.lowercase() }
    } catch (e: SupabaseException) { if (e.status == 401 || e.status == 0) throw e else emptyList() }

    /**
     * Runs one query as Supabase's read-only user: it can look at every table and change nothing.
     * The token needs to be allowed to read the database.
     */
    suspend fun sql(token: String, ref: String, query: String): SqlResult {
        val body = buildJsonObject { put("query", query) }.toString()
        val answer = api(token, "/v1/projects/${enc(ref)}/database/query/read-only", "POST", body)
        val e = runCatching { json.parseToJsonElement(answer) }.getOrNull()
        // Rows come as objects, bare or wrapped; the first row gives the column order.
        val rows = (e as? JsonArray ?: (e as? JsonObject)?.values?.firstOrNull { it is JsonArray } as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val columns = rows.firstOrNull()?.keys?.toList().orEmpty()
        return SqlResult(columns, rows.map { o -> columns.map { c -> text(o[c]) } })
    }

    /** The buckets by name, for a token that may read storage but not the database. Empty when it may do neither. */
    suspend fun bucketNames(token: String, ref: String): List<DbBucket> = try {
        arr(api(token, "/v1/projects/${enc(ref)}/storage/buckets")).mapNotNull { b ->
            DbBucket(b.str("id").ifBlank { b.str("name") }.ifBlank { return@mapNotNull null }, b.str("name").ifBlank { b.str("id") }, (b["public"] as? JsonPrimitive)?.booleanOrNull == true, -1, 0)
        }.sortedBy { it.name.lowercase() }
    } catch (e: SupabaseException) { if (e.status == 401 || e.status == 0) throw e else emptyList() }

    /**
     * API requests to the project over the last 7 days, as (time, count) in Supabase's buckets:
     * REST, auth, storage and realtime added up. Supabase's usage endpoint; it may refuse a token.
     */
    suspend fun apiCounts(token: String, ref: String): List<Pair<Long, Long>> =
        arr(api(token, "/v1/projects/${enc(ref)}/analytics/endpoints/usage.api-counts?interval=7day")).mapNotNull { o ->
            val at = stampMillis(o["timestamp"] as? JsonPrimitive) ?: return@mapNotNull null
            at to o.entries.filter { it.key.startsWith("total_") }.sumOf { (it.value as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toLong() ?: 0L }
        }.sortedBy { it.first }

    private suspend fun api(token: String, path: String, method: String = "GET", body: String? = null): String {
        val headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/json", "User-Agent" to GitHubClient.USER_AGENT)
        val r = try { http.request(method, API + path, body, headers, "application/json") } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw SupabaseException(0, requestFailed("Supabase", e))
        }
        if (r.status in 200..299) return r.body
        val message = (runCatching { json.parseToJsonElement(r.body) }.getOrNull() as? JsonObject)?.str("message").orEmpty().ifBlank { null }
        throw SupabaseException(r.status, httpFail("Supabase", r.status, message, when (r.status) {
            401 -> "The token expired or was revoked. Sign out and sign in again"
            403 -> "The token isn't allowed to read that"
            400 -> "Supabase couldn't run that"
            404 -> "This project doesn't exist on Supabase, or the token can't see it"
            429 -> "Too many requests in a short time. Wait a minute"
            else -> null
        }))
    }

    private fun obj(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
    /** A list, bare or wrapped in an object. */
    private fun arr(text: String): List<JsonObject> {
        val e = runCatching { json.parseToJsonElement(text) }.getOrNull()
        val a = e as? JsonArray ?: (e as? JsonObject)?.values?.firstOrNull { it is JsonArray } as? JsonArray
        return a.orEmpty().mapNotNull { it as? JsonObject }
    }

    companion object {
        const val API = "https://api.supabase.com"
        /** Supabase's page for a new access token. */
        const val NEW_TOKEN_URL = "https://supabase.com/dashboard/account/tokens"

        /** False for a value Supabase cut short or masked. */
        internal fun whole(v: String): Boolean = v.length >= 20 && v.none { it == '*' || it == '•' || it == '…' || it.isWhitespace() } && !v.contains("...")
        private fun enc(s: String) = NeonClient.enc(s)
        /** A value of a row as text: null stays null, and a JSON value reads as JSON. */
        internal fun text(e: kotlinx.serialization.json.JsonElement?): String? = when (e) {
            null, JsonNull -> null
            is JsonPrimitive -> e.content
            else -> e.toString()
        }
        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
}

/** A time Supabase gives as an ISO string or as seconds, millis or micros since 1970; null when it's neither. */
internal fun stampMillis(p: JsonPrimitive?): Long? {
    val text = p?.contentOrNull?.trim().orEmpty()
    text.toDoubleOrNull()?.let { n ->
        return when {
            n > 1e14 -> (n / 1000).toLong()
            n > 1e11 -> n.toLong()
            n > 0 -> (n * 1000).toLong()
            else -> null
        }
    }
    val day = com.arkhins.akashic.dev.parseIsoDate(text.take(10)) ?: return null
    val time = Regex("""T(\d{2}):(\d{2})(?::(\d{2}))?""").find(text)?.destructured?.toList()?.map { it.toLongOrNull() ?: 0L } ?: listOf(0L, 0L, 0L)
    return day + time[0] * 3_600_000 + time[1] * 60_000 + time[2] * 1000
}
