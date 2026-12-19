package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.BigFileIn
import com.arkhins.akashic.platform.BigFileOut
import com.arkhins.akashic.platform.Crypto
import com.arkhins.akashic.platform.DecryptionFailed
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Sha1
import com.arkhins.akashic.vault.SourceZip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.putJsonArray
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** What the account keeps in the cloud beside the vault: bytes in all, and how many files. */
class CloudUsage(val bytes: Long, val files: Int)

/**
 * Big files kept only in the cloud (zips of an app's source code), in the store the user picked: their own
 * Google Drive, their own S3-compatible bucket, or the Akashic cloud. Each file has its own random key, kept
 * in the vault; it goes up sealed a part at a time (AES-256-GCM), so the store never sees what's in it and a
 * big file is never all in memory. Nothing of it is kept on the device.
 */
class CloudFiles(private val storeOf: suspend (String) -> PartStore) {
    /** Only the Akashic cloud: the sync server of [base], with the account's sign-in. */
    constructor(base: String, http: Http, account: Account) : this({ _: String -> AkashicStore(base, http, account) })

    /** Seals [input] a part at a time and sends it to the store [storeId]. On a failure, whatever went up is removed again. */
    @OptIn(ExperimentalEncodingApi::class)
    suspend fun upload(input: BigFileIn, storeId: String = "", onProgress: (Long) -> Unit = {}): SourceZip {
        val store = try { storeOf(storeId) } catch (e: Throwable) { runCatching { input.close() }; throw e }
        val key = Crypto.randomBytes(32)
        val file = Sha1.hex(Crypto.randomBytes(20)).lowercase().take(32)
        var parts = 0
        var total = 0L
        val buf = ByteArray(PART)
        try {
            while (true) {
                val got = withContext(Dispatchers.Default) { input.read(buf) }
                if (got <= 0) break
                if (parts >= MAX_PARTS) throw CloudException("The zip is over ${MAX_PARTS * PART / 1_048_576} MB. Leave out node_modules, build folders and .git.")
                val sealed = withContext(Dispatchers.Default) { Crypto.seal(key, if (got == buf.size) buf else buf.copyOf(got), aad(file, parts)) }
                store.put(file, parts, sealed)
                total += got
                parts++
                onProgress(total)
            }
            if (parts == 0) throw CloudException("The file is empty.")
        } catch (e: Throwable) {
            // Also when it was stopped (the vault locked): what went up is removed all the same.
            runCatching { withContext(NonCancellable) { store.drop(listOf(file)) } }
            throw e
        } finally {
            runCatching { input.close() }
        }
        return SourceZip(file = file, name = input.name, size = total, parts = parts, key = Base64.encode(key), at = nowMillis(), store = storeId)
    }

    /** Fetches [zip] a part at a time from where it was put, opens each and writes it to [out]. A failure removes what was written. */
    @OptIn(ExperimentalEncodingApi::class)
    suspend fun download(zip: SourceZip, out: BigFileOut, onProgress: (Long) -> Unit = {}) {
        val key = Base64.decode(zip.key)
        var done = 0L
        try {
            val store = storeOf(zip.store)
            for (n in 0 until zip.parts) {
                val sealed = store.get(zip.file, n)
                val plain = try {
                    withContext(Dispatchers.Default) { Crypto.open(key, sealed, aad(zip.file, n)) }
                } catch (_: DecryptionFailed) {
                    throw CloudException("Part ${n + 1} of ${zip.parts} came back damaged. Try again.")
                }
                withContext(Dispatchers.Default) { out.write(plain) }
                done += plain.size
                onProgress(done)
            }
            withContext(Dispatchers.Default) { out.close() }
        } catch (e: Throwable) {
            runCatching { out.discard() }
            throw e
        }
    }

    /** Removes [files] (every part of each) from the store [storeId]. */
    suspend fun drop(files: Collection<String>, storeId: String = "") {
        if (files.isEmpty()) return
        storeOf(storeId).drop(files)
    }

    suspend fun usage(storeId: String = ""): CloudUsage = storeOf(storeId).usage()

    companion object {
        /** Bytes of the file in each part, before sealing. */
        const val PART = 8 * 1024 * 1024
        /** Up to 64 parts of a file: 512 MB. */
        const val MAX_PARTS = 64

        /** Ties each sealed part to its file and place, so parts can't be swapped or moved. */
        fun aad(file: String, n: Int) = "akashic-file:$file:$n".encodeToByteArray()
    }
}

/** The parts on the Akashic sync server, with the account's sign-in (a verified email). */
class AkashicStore(private val base: String, private val http: Http, private val account: Account) : PartStore {
    override val title = "Akashic cloud"
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun put(file: String, n: Int, bytes: ByteArray) {
        val sha = withContext(Dispatchers.Default) { Sha1.hex(bytes).lowercase() }
        val res = send("$base/v1/file/put?f=$file&n=$n", bytes, mapOf("Authorization" to "Bearer ${token()}", "x-sha1" to sha))
        if (res.status !in 200..299) throw fail(res.status, res.text)
    }

    override suspend fun get(file: String, n: Int): ByteArray {
        val res = send("$base/v1/file/get?f=$file&n=$n", null, mapOf("Authorization" to "Bearer ${token()}"))
        if (res.status == 404) throw CloudException("This zip isn't in the cloud any more.")
        if (res.status !in 200..299) throw fail(res.status, res.text)
        return res.bytes
    }

    override suspend fun drop(files: Collection<String>) {
        val token = token()
        files.chunked(100).forEach { batch ->
            call("file/drop", buildJsonObject { putJsonArray("files") { batch.forEach { add(JsonPrimitive(it)) } } }.toString(), token)
        }
    }

    override suspend fun usage(): CloudUsage {
        val o = call("file/usage", "{}", token())
        return CloudUsage(
            (o["bytes"] as? JsonPrimitive)?.longOrNull ?: 0,
            ((o["files"] as? JsonPrimitive)?.longOrNull ?: 0).toInt(),
        )
    }

    private suspend fun token(): String {
        account.verifiedUid() ?: throw CloudException("Sign in to sync (with a verified email) to keep files in the cloud.")
        return try {
            account.idToken()
        } catch (e: AuthException) {
            throw CloudException(e.text)
        } ?: throw CloudException("You were signed out. Sign in again.")
    }

    private suspend fun send(url: String, body: ByteArray?, headers: Map<String, String>): BytesReply = try {
        http.exchange(url, body, headers)
    } catch (e: UnsupportedOperationException) {
        throw CloudException("Files can't be sent from this build.")
    } catch (e: Exception) {
        throw CloudException(requestFailed("the sync server", e))
    }

    private suspend fun call(path: String, body: String, token: String): JsonObject {
        val res = try {
            http.post("$base/v1/$path", body, "application/json", mapOf("Authorization" to "Bearer $token"))
        } catch (e: Exception) {
            throw CloudException(requestFailed("the sync server", e))
        }
        val o = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull()
        if (res.status in 200..299 && o != null) return o
        throw fail(res.status, res.body)
    }

    private fun fail(status: Int, body: String): CloudException {
        val said = runCatching { (json.parseToJsonElement(body).jsonObject["error"] as? JsonPrimitive)?.contentOrNull }.getOrNull()
            ?: body.take(200).takeIf { it.isNotBlank() && !it.trimStart().startsWith("<") }
        return CloudException(httpFail("The sync server", status, said, when (status) {
            401 -> "Your sign-in expired. Sign in again"
            413 -> "A part is too big for the server"
            else -> null
        }))
    }
}
