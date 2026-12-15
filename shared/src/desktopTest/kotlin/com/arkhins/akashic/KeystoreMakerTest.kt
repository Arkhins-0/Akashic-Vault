package com.arkhins.akashic

import com.arkhins.akashic.keystore.KeyType
import com.arkhins.akashic.keystore.KeystoreMaker
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.keystore.NewKeystore
import com.arkhins.akashic.keystore.base64SecretName
import com.arkhins.akashic.keystore.decodeBase64Loose
import com.arkhins.akashic.keystore.distinguishedName
import com.arkhins.akashic.keystore.keystoreExtension
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeystoreMakerTest {
    private val now = System.currentTimeMillis()
    private fun spec(format: String, type: KeyType = KeyType.RSA_2048, keyPassword: String = "") = NewKeystore(
        format, "upload", "store-pass-1", keyPassword, type, 25, "Test Dev", "Apps", "Test, Inc.", "Chennai", "TN", "in",
    )

    /** The JDK's own reader, the one Gradle and keytool use. */
    private fun jdkOpens(bytes: ByteArray, type: String, store: String, key: String) {
        val ks = KeyStore.getInstance(type)
        ks.load(ByteArrayInputStream(bytes), store.toCharArray())
        val alias = ks.aliases().toList().single()
        assertEquals("upload", alias)
        assertIs<PrivateKey>(ks.getKey(alias, key.toCharArray()))
        val cert = ks.getCertificate(alias) as X509Certificate
        cert.verify(cert.publicKey) // self-signed
        assertTrue(cert.notAfter.time > now + 24L * 365 * 86_400_000)
        assertTrue(cert.subjectX500Principal.name.startsWith("CN=Test Dev,OU=Apps,O=Test\\, Inc."))
    }

    @Test fun pkcs12OpensEverywhere() {
        val bytes = KeystoreMaker.make(spec("PKCS12"), now)
        jdkOpens(bytes, "PKCS12", "store-pass-1", "store-pass-1")
        val r = assertIs<KeystoreRead.Opened>(KeystoreReader.read(bytes, "store-pass-1"))
        assertEquals("PKCS12", r.format)
        assertEquals("RSA 2048", r.aliases.single().chain.single().publicKey)
        assertEquals(KeystoreRead.WrongPassword, KeystoreReader.read(bytes, "nope"))
        assertEquals("p12", keystoreExtension(bytes))
    }

    @Test fun jksWithItsOwnKeyPasswordOpensEverywhere() {
        val bytes = KeystoreMaker.make(spec("JKS", KeyType.EC_256, keyPassword = "key-pass-2"), now)
        jdkOpens(bytes, "JKS", "store-pass-1", "key-pass-2")
        val first = assertIs<KeystoreRead.Opened>(KeystoreReader.read(bytes, "store-pass-1"))
        assertEquals(listOf("upload"), first.needKeyPassword)
        val r = assertIs<KeystoreRead.Opened>(KeystoreReader.read(bytes, "store-pass-1", mapOf("upload" to "key-pass-2")))
        assertEquals("key-pass-2", r.aliases.single().keyPassword)
        assertEquals("EC 256", r.aliases.single().chain.single().publicKey)
        assertEquals("jks", keystoreExtension(bytes))
    }

    @Test fun jksWithTheStorePassword() {
        val bytes = KeystoreMaker.make(spec("JKS"), now)
        jdkOpens(bytes, "JKS", "store-pass-1", "store-pass-1")
        assertTrue(assertIs<KeystoreRead.Opened>(KeystoreReader.read(bytes, "store-pass-1")).needKeyPassword.isEmpty())
    }

    /**
     * A keystore made here is a PKCS12 file whose length is left open (it starts 30 80, where
     * keytool's starts 30 82). Pasted into a set as base64 it must still be known as a keystore,
     * or the set shows no Keystore section and never offers the password and alias.
     */
    @Test fun aKeystoreMadeHereIsKnownInASet() {
        val bytes = KeystoreMaker.make(spec("PKCS12"), now)
        assertEquals(0x30.toByte(), bytes[0]); assertEquals(0x80.toByte(), bytes[1])
        val b64 = java.util.Base64.getEncoder().encodeToString(bytes)
        assertEquals("Keystore file (PKCS12)", com.arkhins.akashic.dev.Inspect.value(b64)?.kind)
        fun e(k: String, v: String = "") = com.arkhins.akashic.vault.EnvEntry(k, v)
        val entries = listOf(e("ZZ_KEYSTORE_BASE64", b64), e("ZZ_KEYSTORE_PASSWORD"), e("ZZ_KEY_ALIAS"), e("ZZ_KEY_PASSWORD"), e("GOOGLE_SERVICES_JSON"))
        val found = com.arkhins.akashic.dev.KeystoreSecrets.find(entries).single()
        assertEquals("ZZ_KEYSTORE_BASE64", found.fileKey)
        assertEquals(listOf("ZZ_KEYSTORE_PASSWORD", "ZZ_KEY_ALIAS", "ZZ_KEY_PASSWORD"), com.arkhins.akashic.dev.KeystoreSecrets.companions(found))
        assertContentEquals(bytes, found.bytes)
        // The other layout, as keytool writes it, is known as before.
        val der = javaClass.getResourceAsStream("/keystores/test.p12")!!.readBytes()
        assertEquals("Keystore file (PKCS12)", com.arkhins.akashic.dev.Inspect.value(java.util.Base64.getEncoder().encodeToString(der))?.kind)
    }

    @Test fun pastedBase64() {
        val bytes = KeystoreMaker.make(spec("PKCS12", KeyType.EC_256), now)
        val b64 = java.util.Base64.getMimeEncoder().encodeToString(bytes) // with line breaks
        assertContentEquals(bytes, decodeBase64Loose("  $b64\n"))
        assertContentEquals(bytes, decodeBase64Loose(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)))
        assertNull(decodeBase64Loose("not base64 at all!"))
        assertNull(decodeBase64Loose(""))
        assertEquals("PLAY_UPLOAD_KEY_BASE64", base64SecretName("Play upload key"))
    }

    @Test fun namesAreEscaped() {
        assertEquals("CN=a\\, b, C=IN", distinguishedName(spec("JKS").copy(commonName = "a, b", organizationalUnit = "", organization = "", locality = "", stateName = "")))
    }
}
