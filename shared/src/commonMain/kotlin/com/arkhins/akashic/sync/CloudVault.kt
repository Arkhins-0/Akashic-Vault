package com.arkhins.akashic.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** The cloud copy as read: the encrypted vault file's text, when it was sent and from where. */
class CloudCopy(val text: String, val updatedAt: Long, val device: String, val chunks: Int)

class CloudException(message: String) : Exception(message)

/**
 * The old sync: the encrypted vault file in Firestore, whole. The cloud copy now lives in [CloudStore];
 * this is only read, to bring over what devices on an older Akashic still send here.
 *
 * The encrypted vault file in Firestore, over its REST API with the account's ID token. Only the
 * already-encrypted file goes up: Firebase never sees a code, a password or the vault key.
 *
 *   vaults/{uid}               chunks, updatedAt, device, size
 *   vaults/{uid}/chunks/{n}    data: one piece of the file (documents hold up to 1 MiB)
 *
 * A copy goes up in commits of at most [PER_COMMIT] pieces (Firestore takes 10 MiB a request),
 * the record with its size last, so a reader that comes in between sees the size disagree and
 * waits for the next sync instead of reading half of each.
 */
class CloudVault(private val app: FirebaseApp, private val http: Http) {
    private val json = Json { ignoreUnknownKeys = true }
    private val root get() = "projects/${app.projectId}/databases/(default)/documents"

    private fun metaName(uid: String) = "$root/vaults/$uid"
    private fun chunkName(uid: String, n: Int) = "$root/vaults/$uid/chunks/$n"

    /** The cloud copy, or null when this account hasn't sent one yet. */
    suspend fun read(uid: String, idToken: String): CloudCopy? {
        val meta = batchGet(listOf(metaName(uid)), idToken).firstOrNull() ?: return null
        val chunks = meta.int("chunks").toInt()
        val parts = batchGet((0 until chunks).map { chunkName(uid, it) }, idToken)
        if (parts.size != chunks || parts.any { it == null }) throw CloudException("The cloud copy is incomplete. Sync tries again by itself.")
        val text = parts.joinToString("") { it!!.str("data") }
        val size = meta.int("size")
        if (size > 0 && text.length.toLong() != size) throw CloudException("The cloud copy is being sent from another device right now. Sync tries again by itself.")
        return CloudCopy(text, meta.int("updatedAt"), meta.str("device"), chunks)
    }

    /** When the copy here was last sent, or null when there is none: one small read. */
    suspend fun stamp(uid: String, idToken: String): Long? =
        batchGet(listOf(metaName(uid)), idToken).firstOrNull()?.int("updatedAt")

    /**
     * Replaces the cloud copy with [text], removing pieces the old copy had beyond the new ones. Big
     * vaults go in several commits; the last one carries the record that says how big the copy is.
     */
    suspend fun write(uid: String, idToken: String, text: String, device: String, updatedAt: Long, oldChunks: Int) {
        val pieces = text.chunked(CHUNK)
        val groups = pieces.withIndex().toList().chunked(PER_COMMIT)
        groups.dropLast(1).forEach { group ->
            call("$root:commit", buildJsonObject {
                putJsonArray("writes") {
                    group.forEach { (i, piece) ->
                        addJsonObject {
                            putJsonObject("update") {
                                put("name", chunkName(uid, i))
                                putJsonObject("fields") { putJsonObject("data") { put("stringValue", piece) } }
                            }
                        }
                    }
                }
            }, idToken)
        }
        val body = buildJsonObject {
            putJsonArray("writes") {
                groups.lastOrNull().orEmpty().forEach { (i, piece) ->
                    addJsonObject {
                        putJsonObject("update") {
                            put("name", chunkName(uid, i))
                            putJsonObject("fields") { putJsonObject("data") { put("stringValue", piece) } }
                        }
                    }
                }
                for (i in pieces.size until oldChunks) addJsonObject { put("delete", chunkName(uid, i)) }
                addJsonObject {
                    putJsonObject("update") {
                        put("name", metaName(uid))
                        putJsonObject("fields") {
                            putJsonObject("chunks") { put("integerValue", pieces.size.toString()) }
                            putJsonObject("updatedAt") { put("integerValue", updatedAt.toString()) }
                            putJsonObject("size") { put("integerValue", text.length.toString()) }
                            putJsonObject("device") { put("stringValue", device) }
                        }
                    }
                }
            }
        }
        call("$root:commit", body, idToken)
    }

    /** Removes the cloud copy, when the account is deleted. */
    suspend fun delete(uid: String, idToken: String) {
        val meta = batchGet(listOf(metaName(uid)), idToken).firstOrNull() ?: return
        val chunks = meta.int("chunks").toInt()
        val body = buildJsonObject {
            putJsonArray("writes") {
                for (i in 0 until chunks) addJsonObject { put("delete", chunkName(uid, i)) }
                addJsonObject { put("delete", metaName(uid)) }
            }
        }
        call("$root:commit", body, idToken)
    }

    /** Each named document's fields, or null where it doesn't exist, in the order asked. */
    private suspend fun batchGet(names: List<String>, idToken: String): List<JsonObject?> {
        if (names.isEmpty()) return emptyList()
        val text = call("$root:batchGet", buildJsonObject { putJsonArray("documents") { names.forEach { add(it) } } }, idToken)
        val found = HashMap<String, JsonObject>()
        (json.parseToJsonElement(text) as JsonArray).forEach { r ->
            val doc = (r as? JsonObject)?.get("found") as? JsonObject ?: return@forEach
            val name = (doc["name"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            found[name] = (doc["fields"] as? JsonObject) ?: JsonObject(emptyMap())
        }
        return names.map { found[it] }
    }

    private suspend fun call(path: String, body: JsonObject, idToken: String): String {
        val res = try {
            http.post("https://firestore.googleapis.com/v1/$path", body.toString(), "application/json", app.headers + ("Authorization" to "Bearer $idToken"))
        } catch (e: Exception) {
            throw CloudException(requestFailed("the cloud (Firestore)", e) + " Sync tries again by itself.")
        }
        if (res.status in 200..299) return res.body
        val err = runCatching { json.parseToJsonElement(res.body).jsonObject["error"]?.jsonObject }.getOrNull()
        val status = (err?.get("status") as? JsonPrimitive)?.contentOrNull
        val said = (err?.get("message") as? JsonPrimitive)?.contentOrNull
        throw CloudException(
            httpFail("Firestore", res.status, listOfNotNull(status, said).joinToString(": ").ifBlank { null }, when {
                res.status == 403 || status == "PERMISSION_DENIED" -> "The cloud refused this account. Check the Firestore rules in the Firebase console"
                res.status == 404 || status == "NOT_FOUND" -> "There's no Firestore database in the Firebase project yet"
                res.status == 401 -> "Your sign-in expired. Sign in again"
                else -> "Sync tries again by itself"
            })
        )
    }

    private fun JsonObject.str(k: String) = ((this[k] as? JsonObject)?.get("stringValue") as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.int(k: String) = ((this[k] as? JsonObject)?.get("integerValue") as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L

    companion object {
        /** Characters per piece: well under Firestore's 1 MiB per document. */
        const val CHUNK = 800_000
        /** Pieces per commit: 8 of them stay well under Firestore's 10 MiB a request. */
        const val PER_COMMIT = 8
    }
}
