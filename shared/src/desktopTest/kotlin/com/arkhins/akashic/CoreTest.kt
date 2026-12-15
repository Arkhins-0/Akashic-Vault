package com.arkhins.akashic

import com.arkhins.akashic.otp.Base32
import com.arkhins.akashic.otp.GoogleMigration
import com.arkhins.akashic.otp.Importer
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpAlgorithm
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.otp.OtpUri
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.vault.RecoveryCode
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OtpTest {
    private val sha1Key = "12345678901234567890".toByteArray()
    private val sha256Key = "12345678901234567890123456789012".toByteArray()
    private val sha512Key = "1234567890123456789012345678901234567890123456789012345678901234".toByteArray()

    @Test fun hotpRfc4226() {
        val expected = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        expected.forEachIndexed { i, code -> assertEquals(code, Otp.hotp(sha1Key, i.toLong())) }
    }

    @Test fun totpRfc6238() {
        val cases = listOf(
            59L to listOf("94287082", "46119246", "90693936"),
            1111111109L to listOf("07081804", "68084774", "25091201"),
            1234567890L to listOf("89005924", "91819424", "93441116"),
            20000000000L to listOf("65353130", "77737706", "47863826"),
        )
        for ((t, codes) in cases) {
            assertEquals(codes[0], Otp.totp(sha1Key, t * 1000, 30, 8, OtpAlgorithm.SHA1))
            assertEquals(codes[1], Otp.totp(sha256Key, t * 1000, 30, 8, OtpAlgorithm.SHA256))
            assertEquals(codes[2], Otp.totp(sha512Key, t * 1000, 30, 8, OtpAlgorithm.SHA512))
        }
    }

    @Test fun base32RoundTrip() {
        val data = "Hello, Akashic!".toByteArray()
        assertTrue(Base32.decode(Base32.encode(data)).contentEquals(data))
        assertEquals("JBSWY3DP", Base32.encode("Hello".toByteArray()))
        assertTrue(Base32.decode("jbsw y3dp====").contentEquals("Hello".toByteArray()))
        assertFalse(Base32.isValid("ABC1"))
    }

    @Test fun parsesOtpauthUri() {
        val d = assertNotNull(OtpUri.parse("otpauth://totp/GitHub:arkhins%40mail.com?secret=JBSWY3DPEHPK3PXP&issuer=GitHub&digits=8&period=60&algorithm=SHA256"))
        assertEquals("GitHub", d.issuer)
        assertEquals("arkhins@mail.com", d.account)
        assertEquals(8, d.digits)
        assertEquals(60, d.period)
        assertEquals(OtpAlgorithm.SHA256, d.algorithm)

        val h = assertNotNull(OtpUri.parse("otpauth://hotp/Example?secret=JBSWY3DPEHPK3PXP&counter=7"))
        assertEquals(OtpType.HOTP, h.type)
        assertEquals(7, h.counter)
        assertEquals("", h.issuer)
        assertEquals("Example", h.account)

        assertNull(OtpUri.parse("otpauth://totp/x?secret=not*base32"))
        assertNull(OtpUri.parse("https://example.com"))
    }

    @Test fun uriRoundTrip() {
        val e = OtpDraft("Big Co", "me@x.io", "JBSWY3DPEHPK3PXP", digits = 7, period = 45).toEntry("1", 0)
        val back = assertNotNull(OtpUri.parse(OtpUri.build(e)))
        assertEquals(e.issuer, back.issuer); assertEquals(e.account, back.account)
        assertEquals(7, back.digits); assertEquals(45, back.period)
    }

    @Test fun groupsCodes() {
        assertEquals("482 913", Otp.grouped("482913"))
        assertEquals("1234 5678", Otp.grouped("12345678"))
    }
}

class ImportTest {
    /** Builds a Google Authenticator transfer link the way the app does. */
    private fun migrationUri(vararg accounts: Triple<String, String, ByteArray>): String {
        fun varint(v: Int): ByteArray { val out = mutableListOf<Byte>(); var x = v; while (x >= 0x80) { out += ((x and 0x7F) or 0x80).toByte(); x = x ushr 7 }; out += x.toByte(); return out.toByteArray() }
        fun field(n: Int, b: ByteArray) = varint((n shl 3) or 2) + varint(b.size) + b
        fun num(n: Int, v: Int) = varint(n shl 3) + varint(v)
        var payload = ByteArray(0)
        for ((issuer, name, secret) in accounts) {
            val otp = field(1, secret) + field(2, name.toByteArray()) + field(3, issuer.toByteArray()) + num(4, 1) + num(5, 1) + num(6, 2)
            payload += field(1, otp)
        }
        payload += num(2, 1) + num(3, 1) + num(4, 0)
        val b64 = Base64.getEncoder().encodeToString(payload)
        return "otpauth-migration://offline?data=" + java.net.URLEncoder.encode(b64, "UTF-8")
    }

    @Test fun googleAuthenticatorTransfer() {
        val uri = migrationUri(
            Triple("GitHub", "GitHub:arkhins", "Hello".toByteArray()),
            Triple("", "Discord:me", "12345678901234567890".toByteArray()),
        )
        val batch = assertNotNull(GoogleMigration.parse(uri))
        assertEquals(2, batch.drafts.size)
        assertEquals("GitHub", batch.drafts[0].issuer)
        assertEquals("arkhins", batch.drafts[0].account)
        assertEquals("JBSWY3DP", batch.drafts[0].secret)
        assertEquals("Discord", batch.drafts[1].issuer)
        assertEquals("me", batch.drafts[1].account)
    }

    @Test fun otpauthList() {
        val r = Importer.read("otpauth://totp/A:a?secret=JBSWY3DP\n\n otpauth://totp/B:b?secret=JBSWY3DPEHPK3PXP \nrubbish")
        val found = assertIs<Importer.Result.Found>(r)
        assertEquals(listOf("A", "B"), found.drafts.map { it.issuer })
    }

    @Test fun aegis() {
        val json = """{"version":1,"header":{"slots":null,"params":null},"db":{"version":2,"entries":[
            {"type":"totp","uuid":"x","name":"me@x.io","issuer":"Proton","info":{"secret":"JBSWY3DPEHPK3PXP","algo":"SHA256","digits":6,"period":30}},
            {"type":"steam","name":"s","issuer":"Steam","info":{"secret":"JBSWY3DP","algo":"SHA1","digits":5,"period":30}}]}}"""
        val found = assertIs<Importer.Result.Found>(Importer.read(json))
        assertEquals(1, found.drafts.size)
        assertEquals("Proton", found.drafts[0].issuer)
        assertEquals(OtpAlgorithm.SHA256, found.drafts[0].algorithm)
        assertEquals("Aegis", found.source)
    }

    @Test fun aegisEncrypted() {
        assertIs<Importer.Result.Problem>(Importer.read("""{"version":1,"header":{"slots":[]},"db":"c2VjcmV0"}"""))
    }

    @Test fun twoFas() {
        val json = """{"services":[{"name":"Google","secret":"JBSWY3DPEHPK3PXP","otp":{"account":"me@gmail.com","digits":6,"period":30,"algorithm":"SHA1","tokenType":"TOTP"}}],"schemaVersion":4}"""
        val found = assertIs<Importer.Result.Found>(Importer.read(json))
        assertEquals("Google", found.drafts.single().issuer)
        assertEquals("me@gmail.com", found.drafts.single().account)
    }

    @Test fun anyJsonWithLinks() {
        val json = """{"items":[{"login":{"totp":"otpauth://totp/Vercel:me?secret=JBSWY3DPEHPK3PXP"}}]}"""
        assertEquals("Vercel", assertIs<Importer.Result.Found>(Importer.read(json)).drafts.single().issuer)
    }
}

class VaultTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private val draft = OtpDraft("GitHub", "arkhins", "JBSWY3DPEHPK3PXP")

    @Test fun createLockUnlock() = runBlocking {
        val store = MemoryStore()
        val vault = Vault(store)
        val code = vault.create("correct horse".toCharArray())
        assertTrue(RecoveryCode.looksValid(code))
        assertEquals(1, vault.add(listOf(draft)).added.size)
        assertEquals(1, vault.add(listOf(draft)).skipped) // same account twice

        // Nothing readable on disk.
        assertFalse(store.map[Vault.FILE]!!.contains("JBSWY3DP"))
        assertFalse(store.map[Vault.FILE]!!.contains("GitHub"))

        vault.lock()
        assertTrue(vault.entries.value.isEmpty())

        val reopened = Vault(store)
        assertFalse(reopened.unlock("wrong".toCharArray()))
        assertTrue(reopened.unlock("correct horse".toCharArray()))
        assertEquals("GitHub", reopened.entries.value.single().issuer)
    }

    @Test fun recoveryCodeSetsNewPassword() = runBlocking {
        val store = MemoryStore()
        val code = Vault(store).create("old password".toCharArray())
        val v = Vault(store)
        assertFalse(v.recover("AAAAA-AAAAA-AAAAA-AAAAA-AAAAA", "new".toCharArray()))
        assertTrue(v.recover(code.lowercase().replace("-", " "), "new password".toCharArray()))
        v.lock()
        assertFalse(v.unlock("old password".toCharArray()))
        assertTrue(v.unlock("new password".toCharArray()))
    }

    @Test fun unlockWithKeyChecksTheKey() = runBlocking {
        val store = MemoryStore()
        val v = Vault(store)
        v.create("pw".toCharArray())
        v.add(listOf(draft))
        val key = assertNotNull(v.keyCopy())
        v.lock()
        assertFalse(v.unlockWithKey(ByteArray(32)))
        assertTrue(v.unlockWithKey(key))
        assertEquals(1, v.entries.value.size)
    }

    @Test fun tamperedItemIsRejected() = runBlocking {
        val store = MemoryStore()
        val v = Vault(store)
        v.create("pw".toCharArray())
        v.add(listOf(draft))
        v.lock()
        // Swap the item id: the blob is bound to its id, so it must no longer open.
        store.map[Vault.FILE] = store.map[Vault.FILE]!!.replace(Regex("\"id\":\"[0-9a-f]+\""), "\"id\":\"000000000000000000000000\"")
        assertFalse(Vault(store).unlock("pw".toCharArray()))
    }
}
