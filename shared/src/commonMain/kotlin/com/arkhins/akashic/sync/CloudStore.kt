package com.arkhins.akashic.sync

import com.arkhins.akashic.vault.KeySlot
import com.arkhins.akashic.vault.Removed
import com.arkhins.akashic.vault.Sha1
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** One item in the cloud's index: its id and kind, when it last changed, and the SHA-1 of its sealed blob. */
@Serializable
data class CloudEntry(val id: String, val type: String, val at: Long, val h: String, val k: String? = null) {
    /** The name its blob is kept under. */
    val name: String get() = "${k ?: id}.$h"
}

/**
 * The cloud's index of a vault: everything in the vault file except the items' blobs, which are kept one
 * file each. [firestoreAt] is the last copy of the old Firestore sync that was taken in.
 */
@Serializable
data class CloudHead(
    val format: Int = 2,
    val createdAt: Long,
    val password: KeySlot,
    val recovery: KeySlot,
    val check: String,
    val removed: List<Removed> = emptyList(),
    val items: List<CloudEntry> = emptyList(),
    val device: String = "",
    val updatedAt: Long = 0,
    val firestoreAt: Long = 0,
)

/** The cloud's index changed while this device was sending: read it again and merge. */
class CloudConflict : Exception("The cloud copy changed while this was sent.")

/**
 * The vault in the cloud, through Akashic's sync server (a Cloudflare Worker in front of R2), with the
 * account's Firebase ID token. Only sealed items and the index go up: the server never sees a code, a
 * password or the vault key. Each item is its own file, so a sync sends and fetches only what changed.
 */
class CloudStore(private val base: String, private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    class HeadReply(val head: CloudHead?, val etag: String?, val same: Boolean)

    /** The index, or [HeadReply.same] when it's still the one tagged [etag]. */
    suspend fun head(token: String, etag: String?): HeadReply {
        val o = call("head", buildJsonObject { if (etag != null) put("etag", etag) }, token)
        if ((o["same"] as? JsonPrimitive)?.contentOrNull == "true") return HeadReply(null, etag, true)
        val h = o["head"]?.takeUnless { it is JsonNull }
        val head = h?.let { runCatching { json.decodeFromJsonElement(CloudHead.serializer(), it) }.getOrNull() ?: throw CloudException("The cloud copy can't be read. Update this app.") }
        return HeadReply(head, (o["etag"] as? JsonPrimitive)?.contentOrNull, false)
    }

    /** The blobs kept under [names]; each one is checked against the SHA-1 in its name. */
    suspend fun fetch(token: String, names: Collection<String>): Map<String, String> {
        val out = HashMap<String, String>()
        names.chunked(BATCH).forEach { part ->
            val o = call("fetch", buildJsonObject { putJsonArray("names") { part.forEach { add(JsonPrimitive(it)) } } }, token)
            (o["items"] as? JsonObject)?.forEach { (n, v) ->
                val blob = (v as? JsonPrimitive)?.contentOrNull ?: return@forEach
                if (n.substringAfterLast('.') != hash(blob)) throw CloudException("An item in the cloud copy arrived damaged. Sync tries again by itself.")
                out[n] = blob
            }
        }
        val missing = names.count { it !in out }
        if (missing > 0) throw CloudException("$missing ${if (missing == 1) "item is" else "items are"} missing from the cloud copy. Sync tries again by itself.")
        return out
    }

    /**
     * Sends blobs, named by [CloudEntry.name], in calls of at most [STORE_BATCH] items and about [BYTES]
     * characters. Blobs the server already keeps are skipped, so a first sync that stopped half way (a slow
     * line) picks up where it was instead of sending everything again.
     */
    suspend fun store(token: String, blobs: Map<String, String>) {
        val kept = kept(token, blobs.keys)
        var part = LinkedHashMap<String, String>()
        var size = 0
        suspend fun send() {
            if (part.isEmpty()) return
            val body = buildJsonObject { putJsonObject("items") { part.forEach { (n, b) -> put(n, b) } } }
            call("store", body, token)
            part = LinkedHashMap(); size = 0
        }
        for ((n, b) in blobs) {
            if (n in kept) continue
            if (part.size >= STORE_BATCH || (size > 0 && size + b.length > BYTES)) send()
            part[n] = b; size += b.length
        }
        send()
    }

    /** Which of [names] the server already keeps; none when it can't say (an older server). */
    private suspend fun kept(token: String, names: Collection<String>): Set<String> {
        val out = HashSet<String>()
        for (part in names.chunked(BATCH)) {
            val o = try {
                call("has", buildJsonObject { putJsonArray("names") { part.forEach { add(JsonPrimitive(it)) } } }, token)
            } catch (e: CloudConflict) {
                throw e
            } catch (_: CloudException) {
                return emptySet()
            }
            (o["has"] as? kotlinx.serialization.json.JsonArray)?.forEach { e -> (e as? JsonPrimitive)?.contentOrNull?.let(out::add) }
        }
        return out
    }

    /**
     * Makes [head] the cloud's index, only if the index is still the one tagged [ifMatch] (or, when that's
     * null, only if there is none yet). [drop] are blobs the old index named and this one doesn't. Returns
     * the new tag; throws [CloudConflict] when another device got there first.
     */
    suspend fun commit(token: String, head: CloudHead, ifMatch: String?, drop: Collection<String>): String {
        val body = buildJsonObject {
            put("head", json.encodeToJsonElement(CloudHead.serializer(), head))
            if (ifMatch != null) put("ifMatch", ifMatch)
            putJsonArray("drop") { drop.forEach { add(JsonPrimitive(it)) } }
        }
        val o = call("commit", body, token)
        return (o["etag"] as? JsonPrimitive)?.contentOrNull ?: throw CloudException("The sync server didn't say what it kept. Sync tries again by itself.")
    }

    /** Removes everything this account keeps in the cloud. */
    suspend fun erase(token: String) { call("erase", JsonObject(emptyMap()), token) }

    private suspend fun call(path: String, body: JsonElement, token: String): JsonObject {
        val res = try {
            val headers = mapOf("Authorization" to "Bearer $token", "Content-Type" to "application/json")
            // Sent as bytes, which waits up to 2 minutes for the answer: a batch of items on a slow line
            // takes longer than an ordinary call's 20 seconds.
            try {
                http.exchange("$base/v1/$path", body.toString().encodeToByteArray(), headers).let { HttpResponse(it.status, it.text) }
            } catch (_: UnsupportedOperationException) {
                http.post("$base/v1/$path", body.toString(), "application/json", mapOf("Authorization" to "Bearer $token"))
            }
        } catch (e: Exception) {
            throw CloudException(requestFailed("the sync server", e) + " Sync tries again by itself.")
        }
        val o = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull()
        if (res.status in 200..299 && o != null) return o
        if (res.status == 409) throw CloudConflict()
        val said = (o?.get("error") as? JsonPrimitive)?.contentOrNull ?: res.body.take(200).takeIf { o == null && res.status !in 200..299 }
        throw CloudException(httpFail("The sync server", res.status, said, when (res.status) {
            401 -> "Your sign-in expired. Sign in again"
            403 -> null
            413 -> "An item is too big to sync"
            in 200..299 -> "The sync server's answer can't be read. Sync tries again by itself"
            else -> "Sync tries again by itself"
        }))
    }

    companion object {
        /** Items a call: the server takes up to 500. */
        const val BATCH = 400
        /** Items a call that sends them: small enough to arrive in seconds on a slow line. */
        const val STORE_BATCH = 100
        /** Characters a call that sends items, well under the server's 48 MB. */
        const val BYTES = 2_000_000
        private val SAFE = Regex("^[A-Za-z0-9_-]{1,80}$")

        /** The SHA-1 a blob is named by, in small letters. */
        fun hash(blob: String): String = Sha1.hex(blob.encodeToByteArray()).lowercase()

        /** The name part for an item id: the id itself, or for an id with other characters, a hash of it. */
        fun key(id: String): String? = if (SAFE.matches(id)) null else "x" + Sha1.hex(id.encodeToByteArray()).lowercase()
    }
}
