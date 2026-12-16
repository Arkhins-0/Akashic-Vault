package com.arkhins.akashic

import com.arkhins.akashic.dev.Codec
import com.arkhins.akashic.dev.CodecEntry
import com.arkhins.akashic.dev.CodecKind
import com.arkhins.akashic.dev.CodecLog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CodecTest {
    private fun round(kind: CodecKind, text: String) {
        val enc = Codec.encode(kind, text).text
        assertNotNull(enc, "$kind encodes")
        assertEquals(text, Codec.decode(kind, enc).text, "$kind round trip")
    }

    @Test fun everyKindRoundTrips() {
        val samples = listOf("hello", "ZZ test · ₹100 — ok?", "a b&c=d/é\n<tag attr=\"x\">", "emoji 🔐 key")
        for (k in CodecKind.entries.filter { it.canEncode }) samples.forEach { round(k, it) }
    }

    @Test fun knownValues() {
        assertEquals("aGVsbG8=", Codec.encode(CodecKind.BASE64, "hello").text)
        assertEquals("aGVsbG8", Codec.encode(CodecKind.BASE64_URL, "hello").text)
        assertEquals("68656c6c6f", Codec.encode(CodecKind.HEX, "hello").text)
        assertEquals("a%20b%26c", Codec.encode(CodecKind.URL, "a b&c").text)
        assertEquals("&lt;b&gt; &amp; &quot;x&quot;", Codec.encode(CodecKind.HTML, "<b> & \"x\"").text)
        assertEquals("caf\\u00e9", Codec.encode(CodecKind.UNICODE, "café").text)
        assertEquals("01101000 01101001", Codec.encode(CodecKind.BINARY, "hi").text)
        assertEquals("a b", Codec.decode(CodecKind.URL, "a+b").text)
        assertEquals("© 2026 ✓", Codec.decode(CodecKind.HTML, "&copy; 2026 &#x2713;").text)
        assertEquals("hello", Codec.decode(CodecKind.HEX, "68:65:6C:6C:6F").text)
        assertEquals("hello", Codec.decode(CodecKind.BASE64, "aGVs\nbG8").text)
    }

    @Test fun badInputSaysWhy() {
        assertNotNull(Codec.decode(CodecKind.BASE64, "not base64!").error)
        assertNotNull(Codec.decode(CodecKind.HEX, "abc").error)
        assertNotNull(Codec.decode(CodecKind.URL, "100%").error)
        assertNotNull(Codec.decode(CodecKind.JWT, "just.text").error)
        assertNotNull(Codec.encode(CodecKind.JWT, "x").error)
        assertNull(Codec.decode(CodecKind.BASE64, "  ").text)
    }

    @Test fun binaryBytesShowAsHex() {
        val r = Codec.decode(CodecKind.BASE64, "AAEC/w==")
        assertEquals("000102ff", r.text)
        assertNotNull(r.note)
    }

    @Test fun jwtShowsHeaderAndPayload() {
        // {"alg":"HS256","typ":"JWT"} . {"sub":"zz"} . signature
        val r = Codec.decode(CodecKind.JWT, "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ6eiJ9.c2ln")
        val text = assertNotNull(r.text)
        assertTrue("\"alg\": \"HS256\"" in text && "\"sub\": \"zz\"" in text)
    }

    @Test fun detectsTheFormat() {
        assertEquals(CodecKind.JWT, Codec.detect("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ6eiJ9.c2ln"))
        assertEquals(CodecKind.URL, Codec.detect("a%20b"))
        assertEquals(CodecKind.HEX, Codec.detect("68656c6c6f"))
        assertEquals(CodecKind.BASE64, Codec.detect("aGVsbG8gd29ybGQ="))
        assertEquals(CodecKind.BASE64_URL, Codec.detect("aGVsbG8_d29ybGQ-aGVsbG8_"))
        assertEquals(CodecKind.HTML, Codec.detect("&lt;b&gt;"))
        assertEquals(CodecKind.UNICODE, Codec.detect("caf\\u00e9"))
        assertEquals(CodecKind.BINARY, Codec.detect("01101000 01101001"))
        assertNull(Codec.detect("just words here"))
        assertNull(Codec.detect("test"))
    }

    @Test fun historyGrowsWhileTypingAndStaysSmall() {
        fun e(id: String, input: String, at: Long, kind: CodecKind = CodecKind.BASE64) = CodecEntry(id, kind.name, true, input, "out", at)
        var list = CodecLog.record(emptyList(), e("1", "he", 0))
        list = CodecLog.record(list, e("2", "hello", 1_000))
        assertEquals(listOf("1"), list.map { it.id })
        assertEquals("hello", list.first().input)
        // Something else, later: a new entry on top.
        list = CodecLog.record(list, e("3", "zz", 200_000, CodecKind.HEX))
        assertEquals(listOf("3", "1"), list.map { it.id })
        // The same conversion again moves to the top rather than repeating.
        list = CodecLog.record(list, e("4", "hello", 400_000))
        assertEquals(listOf("4", "3"), list.map { it.id })
        repeat(100) { list = CodecLog.record(list, e("n$it", "value $it", 500_000L + it * 100_000L, CodecKind.URL)) }
        assertEquals(CodecLog.MAX, list.size)
    }
}
