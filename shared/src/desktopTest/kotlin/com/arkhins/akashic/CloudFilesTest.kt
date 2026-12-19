package com.arkhins.akashic

import com.arkhins.akashic.platform.BigFileIn
import com.arkhins.akashic.platform.BigFileOut
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.Account
import com.arkhins.akashic.sync.BytesReply
import com.arkhins.akashic.sync.CloudException
import com.arkhins.akashic.sync.CloudFiles
import com.arkhins.akashic.sync.FirebaseApp
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.Sha1
import com.arkhins.akashic.vault.SourceZip
import com.arkhins.akashic.vault.Vault
import com.arkhins.akashic.vault.withSource
import com.arkhins.akashic.vault.withoutSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CloudFilesTest {
    /** The Worker's file calls (cloud/sync/src/index.js), in memory, with the sign-in it needs. */
    private class FakeFileWorker : Http {
        val parts = sortedMapOf<String, ByteArray>()
        /** A part number whose upload fails, to see what's left behind. */
        var failAt = -1

        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponse = when {
            "accounts:signInWithPassword" in url -> HttpResponse(200, """{"localId":"u1","email":"zz@example.com","idToken":"zz-id","refreshToken":"zz-r","expiresIn":"3600"}""")
            "accounts:lookup" in url -> HttpResponse(200, """{"users":[{"localId":"u1","emailVerified":true}]}""")
            url.endsWith("/v1/file/drop") -> {
                val files = Json.parseToJsonElement(body).jsonObject["files"]!!.jsonArray.map { it.jsonPrimitive.content }
                val gone = parts.keys.filter { k -> files.any { k.startsWith("$it/") } }
                gone.forEach { parts.remove(it) }
                HttpResponse(200, """{"dropped":${gone.size}}""")
            }
            url.endsWith("/v1/file/usage") ->
                HttpResponse(200, """{"bytes":${parts.values.sumOf { it.size.toLong() }},"files":${parts.keys.map { it.substringBefore('/') }.toSet().size}}""")
            else -> HttpResponse(404, """{"error":"Not here."}""")
        }

        override suspend fun exchange(url: String, body: ByteArray?, headers: Map<String, String>): BytesReply {
            assertEquals("Bearer zz-id", headers["Authorization"])
            val q = url.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            val name = q["f"] + "/" + q["n"]
            return when {
                url.contains("/v1/file/put") -> {
                    val b = body!!
                    if (q["n"]!!.toInt() == failAt) return BytesReply(500, """{"error":"R2 is down."}""".encodeToByteArray())
                    // R2 checks the SHA-1 the app sends.
                    if (Sha1.hex(b).lowercase() != headers["x-sha1"]) return BytesReply(400, """{"error":"The part arrived damaged."}""".encodeToByteArray())
                    parts[name] = b
                    BytesReply(200, """{"stored":1,"size":${b.size}}""".encodeToByteArray())
                }
                url.contains("/v1/file/get") -> parts[name]?.let { BytesReply(200, it) } ?: BytesReply(404, """{"error":"That file isn't in the cloud."}""".encodeToByteArray())
                else -> BytesReply(404, ByteArray(0))
            }
        }
    }

    private class MemoryStore(val map: MutableMap<String, String> = mutableMapOf()) : FileStore {
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private class In(val bytes: ByteArray, override val name: String = "zz-app.zip") : BigFileIn {
        var at = 0
        var closed = false
        override val size = bytes.size.toLong()
        override fun read(buf: ByteArray): Int {
            val n = minOf(buf.size, bytes.size - at)
            bytes.copyInto(buf, 0, at, at + n)
            at += n
            return n
        }
        override fun close() { closed = true }
    }

    private class Out : BigFileOut {
        val bytes = ByteArrayOutputStream()
        var closed = false
        var discarded = false
        override fun write(bytes: ByteArray) = this.bytes.write(bytes)
        override fun close() { closed = true }
        override fun discard() { discarded = true }
    }

    private val worker = FakeFileWorker()

    private suspend fun files(): CloudFiles {
        val vault = Vault(MemoryStore())
        vault.create("zz-pw".toCharArray())
        val account = Account(vault, FirebaseApp("zz-project", "zz-key"), worker)
        account.signIn("zz@example.com", "zz-account-pw")
        return CloudFiles("https://zz-sync.example", worker, account)
    }

    @Test fun aZipGoesUpSealedInPartsAndComesBackTheSame(): Unit = runBlocking {
        val f = files()
        val plain = Random(7).nextBytes(CloudFiles.PART + 123_456)
        val input = In(plain)
        var seen = 0L
        val zip = f.upload(input) { seen = it }
        assertTrue(input.closed)
        assertEquals(2, zip.parts)
        assertEquals(plain.size.toLong(), zip.size)
        assertEquals(plain.size.toLong(), seen)
        assertEquals(2, worker.parts.size)
        // The server holds only sealed bytes: nonce and tag around each part, nothing of the zip readable.
        val first = worker.parts["${zip.file}/0"]!!
        assertEquals(CloudFiles.PART + 28, first.size)
        assertFalse(first.copyOfRange(12, 1012).contentEquals(plain.copyOfRange(0, 1000)))

        val out = Out()
        f.download(zip, out)
        assertTrue(out.closed)
        assertContentEquals(plain, out.bytes.toByteArray())

        assertEquals(1, f.usage().files)
        f.drop(listOf(zip.file))
        assertTrue(worker.parts.isEmpty())
    }

    @Test fun aFailedUploadLeavesNothingBehind(): Unit = runBlocking {
        val f = files()
        worker.failAt = 1
        val input = In(Random(8).nextBytes(CloudFiles.PART * 2 + 10))
        val e = assertFailsWith<CloudException> { f.upload(input) }
        assertTrue("500" in e.message!! && "R2 is down" in e.message!!, e.message)
        assertTrue(worker.parts.isEmpty())
        assertTrue(input.closed)
    }

    @Test fun partsSwappedOnTheServerDontOpen(): Unit = runBlocking {
        val f = files()
        val zip = f.upload(In(Random(9).nextBytes(CloudFiles.PART + 5)))
        val a = worker.parts["${zip.file}/0"]!!
        worker.parts["${zip.file}/0"] = worker.parts["${zip.file}/1"]!!
        worker.parts["${zip.file}/1"] = a
        val out = Out()
        val e = assertFailsWith<CloudException> { f.download(zip, out) }
        assertTrue("damaged" in e.message!!, e.message)
        assertTrue(out.discarded)
    }

    @Test fun anEmptyFileIsRefused(): Unit = runBlocking {
        assertFailsWith<CloudException> { files().upload(In(ByteArray(0))) }
        assertTrue(worker.parts.isEmpty())
    }

    @Test fun eachAppKeepsItsLastThree() {
        fun z(n: Int) = SourceZip("zzfile000$n", "zz-$n.zip", 10, 1, "k", n.toLong())
        var p = ProjectItem(id = "zz", name = "ZZ project")
        val dropped = mutableListOf<String>()
        (1..5).forEach { n -> val (q, gone) = p.withSource("web", z(n)); p = q; dropped += gone.map { it.file } }
        assertEquals(listOf("zzfile0005", "zzfile0004", "zzfile0003"), p.sources["web"]!!.map { it.file })
        assertEquals(listOf("zzfile0001", "zzfile0002"), dropped)
        // Another app's zips are its own.
        p = p.withSource("api", z(9)).first
        assertEquals(3, p.sources["web"]!!.size)
        p = p.withoutSource("api", "zzfile0009")
        assertFalse("api" in p.sources)
        // A vault written by this version reads back the same.
        val json = Json { encodeDefaults = false }
        val back = json.decodeFromString(ProjectItem.serializer(), json.encodeToString(ProjectItem.serializer(), p))
        assertEquals(p.sources, back.sources)
    }
}
