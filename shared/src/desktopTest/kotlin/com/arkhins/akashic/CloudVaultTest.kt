package com.arkhins.akashic

import com.arkhins.akashic.sync.CloudException
import com.arkhins.akashic.sync.CloudVault
import com.arkhins.akashic.sync.FirebaseApp
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Firestore's commit and batchGet, in memory, refusing requests over its 10 MiB limit as it does. */
internal class FakeFirestore : Http {
    val docs = mutableMapOf<String, JsonObject>()
    var commits = 0
    var biggest = 0

    override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponse {
        biggest = maxOf(biggest, body.length)
        if (body.length > 10 * 1024 * 1024) return HttpResponse(400, """{"error":{"status":"INVALID_ARGUMENT","message":"datastore transaction or write too big."}}""")
        val o = Json.parseToJsonElement(body).jsonObject
        return when {
            url.endsWith(":commit") -> {
                commits++
                o["writes"]!!.jsonArray.forEach { w ->
                    val x = w.jsonObject
                    x["update"]?.jsonObject?.let { u -> docs[u["name"]!!.jsonPrimitive.content] = u["fields"]!!.jsonObject }
                    x["delete"]?.jsonPrimitive?.content?.let { docs.remove(it) }
                }
                HttpResponse(200, "{}")
            }
            url.endsWith(":batchGet") -> HttpResponse(200, buildJsonArray {
                o["documents"]!!.jsonArray.forEach { n ->
                    val name = n.jsonPrimitive.content
                    add(docs[name]?.let { f -> buildJsonObject { put("found", buildJsonObject { put("name", name); put("fields", f) }) } } ?: buildJsonObject { put("missing", name) })
                }
            }.toString())
            else -> HttpResponse(404, "{}")
        }
    }
}

class CloudVaultTest {
    private val app = FirebaseApp("zz-project", "zz-key")

    @Test
    fun aBigVaultGoesUpInSeveralCommitsAndComesBackWhole(): Unit = runBlocking {
        val fs = FakeFirestore()
        val cloud = CloudVault(app, fs)
        val text = buildString { repeat(23_000_000) { append('a' + it % 26) } }
        cloud.write("zz", "t", text, "ZZ phone", 1, 0)
        assertTrue(fs.commits >= 4, "commits: ${fs.commits}")
        assertTrue(fs.biggest < 10 * 1024 * 1024)
        assertEquals(text, cloud.read("zz", "t")!!.text)

        // Smaller again: the pieces past the end go.
        val small = "zz small vault"
        cloud.write("zz", "t", small, "ZZ phone", 2, 29)
        assertEquals(small, cloud.read("zz", "t")!!.text)
        assertEquals(2, fs.docs.size) // the record and one piece
    }

    @Test
    fun aCopyCaughtMidSendIsNotRead(): Unit = runBlocking {
        val fs = FakeFirestore()
        val cloud = CloudVault(app, fs)
        cloud.write("zz", "t", "x".repeat(1_700_000), "ZZ phone", 1, 0)
        // Another device has sent its first piece but not yet the record.
        val piece = fs.docs.keys.first { it.endsWith("/chunks/0") }
        fs.docs[piece] = buildJsonObject { put("data", buildJsonObject { put("stringValue", "y".repeat(10)) }) }
        assertFailsWith<CloudException> { cloud.read("zz", "t") }
    }
}
