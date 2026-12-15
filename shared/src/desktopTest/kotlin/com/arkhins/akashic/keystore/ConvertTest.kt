package com.arkhins.akashic.keystore

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConvertTest {
    private fun spec(format: String, keyPassword: String = "") =
        NewKeystore(format, "upload", "storepass1", keyPassword, KeyType.EC_256, 25, "ZZ Test")

    private fun opened(bytes: ByteArray, pw: String = "storepass1", keys: Map<String, String> = emptyMap()) =
        KeystoreReader.read(bytes, pw, keys) as KeystoreRead.Opened

    private fun fingerprints(o: KeystoreRead.Opened) = o.aliases.flatMap { a -> a.chain.map { it.sha256 } }.toSet()

    @Test fun pkcs12ToJksAndBack() {
        val p12 = KeystoreMaker.make(spec("PKCS12"), 1_800_000_000_000)
        val jks = assertNotNull(KeystoreMaker.convert(p12, "storepass1", emptyMap(), "JKS", 1_800_000_000_000))
        val o = opened(jks)
        assertEquals("JKS", o.format)
        assertTrue(o.needKeyPassword.isEmpty())
        assertEquals(fingerprints(opened(p12)), fingerprints(o))
        val back = assertNotNull(KeystoreMaker.convert(jks, "storepass1", emptyMap(), "PKCS12", 1_800_000_000_000))
        assertEquals("PKCS12", opened(back).format)
        assertEquals(fingerprints(o), fingerprints(opened(back)))
    }

    @Test fun jksWithOwnKeyPassword() {
        val jks = KeystoreMaker.make(spec("JKS", "keypass99"), 1_800_000_000_000)
        assertNull(KeystoreMaker.convert(jks, "storepass1", emptyMap(), "PKCS12", 1_800_000_000_000))
        val p12 = assertNotNull(KeystoreMaker.convert(jks, "storepass1", mapOf("upload" to "keypass99"), "PKCS12", 1_800_000_000_000))
        assertEquals(fingerprints(opened(jks, keys = mapOf("upload" to "keypass99"))), fingerprints(opened(p12)))
    }

    @Test fun wrongPasswordGivesNull() {
        val p12 = KeystoreMaker.make(spec("PKCS12"), 1_800_000_000_000)
        assertNull(KeystoreMaker.convert(p12, "nope", emptyMap(), "JKS", 1_800_000_000_000))
    }
}
