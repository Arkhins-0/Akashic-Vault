package com.arkhins.akashic

import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.vault.LeakCheck
import com.arkhins.akashic.vault.LeakCheckFailed
import com.arkhins.akashic.vault.Leaked
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.Sha1
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The leak check against a pretend Have I Been Pwned: what goes out, and what's made of what comes back. */
class LeaksTest {
    private class FakeRange(private val status: Int = 200) : Http {
        val asked = mutableListOf<String>()
        val headers = mutableListOf<Map<String, String>>()
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "")
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            asked += url; this.headers += headers
            // Knows "password" (5BAA6…) and nothing else; the rest is padding, as the real one sends.
            val lines = listOf("0018A45C4D1DEF81644B54AB7F969B88D65:1", "1E4C9B93F3F0682250B6CF8331B7EE68FD8:3861493", "00D4F6E8FA6EECAD2A3AA415EEC418D38EC:0")
            return HttpResponse(status, if (url.endsWith("/5BAA6")) lines.joinToString("\r\n") else lines.take(1).joinToString("\r\n"))
        }
    }

    @Test fun sha1IsTheStandardOne() {
        assertEquals("DA39A3EE5E6B4B0D3255BFEF95601890AFD80709", Sha1.hex(ByteArray(0)))
        assertEquals("A9993E364706816ABA3E25717850C26C9CD0D89D", Sha1.hex("abc".encodeToByteArray()))
        assertEquals("5BAA61E4C9B93F3F0682250B6CF8331B7EE68FD8", Sha1.hex("password".encodeToByteArray()))
        // Longer than one block.
        assertEquals("84983E441C3BD26EBAAE4AA1F95129E5E54670F1", Sha1.hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray()))
        assertEquals(Sha1.hex(java.security.MessageDigest.getInstance("SHA-1").digest(ByteArray(200) { it.toByte() }).let { ByteArray(200) { i -> i.toByte() } }),
            java.security.MessageDigest.getInstance("SHA-1").digest(ByteArray(200) { it.toByte() }).joinToString("") { "%02X".format(it) })
    }

    @Test fun onlyFiveCharactersOfTheHashGoOut(): Unit = runBlocking {
        val net = FakeRange()
        val counts = LeakCheck(net).counts(listOf("password", "zz-A-long-made-up-one-91!", "password", ""))
        assertEquals(3861493, counts["password"])
        assertEquals(0, counts["zz-A-long-made-up-one-91!"])
        assertEquals(2, net.asked.size)
        for (url in net.asked) {
            assertTrue(url.startsWith(LeakCheck.URL))
            assertEquals(5, url.removePrefix(LeakCheck.URL).length, "more than the first five characters went out: $url")
            val sent = url.removePrefix(LeakCheck.URL)
            assertTrue("password" !in sent && "zz-A" !in sent)
        }
        assertTrue(net.headers.all { it["Add-Padding"] == "true" })
    }

    @Test fun aRefusalSaysWhoAndWhat(): Unit = runBlocking {
        val e = assertFailsWith<LeakCheckFailed> { LeakCheck(FakeRange(429)).counts(listOf("password")) }
        assertTrue("Have I Been Pwned answered 429" in e.message!!)
    }

    @Test fun aChangedPasswordDropsOut() {
        val a = LoginItem(id = "a", name = "ZZ Site", password = "password")
        val b = LoginItem(id = "b", name = "ZZ Other", password = "zz-new-one")
        val found = listOf(Leaked("a", LeakCheck.mark("password"), 12), Leaked("b", LeakCheck.mark("zz-old-one"), 40), Leaked("c", "x", 3))
        assertEquals(mapOf("a" to 12), LeakCheck.standing(listOf(a, b), found))
    }
}
