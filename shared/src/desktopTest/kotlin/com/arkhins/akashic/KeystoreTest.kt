package com.arkhins.akashic

import com.arkhins.akashic.keystore.Expiry
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.keystore.commonName
import com.arkhins.akashic.keystore.expiryOf
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.security.KeyStore
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Test keystores made with keytool; their passwords are fake and only for these tests. */
class KeystoreTest {
    private fun file(name: String) = javaClass.getResourceAsStream("/keystores/$name")!!.readBytes()

    private fun jdkSha256(ks: KeyStore, alias: String) =
        MessageDigest.getInstance("SHA-256").digest(ks.getCertificate(alias).encoded).joinToString(":") { "%02X".format(it) }

    @Test fun jksWithKeyPasswordAndTrustedCert() {
        val bytes = file("test.jks")
        val jdk = KeyStore.getInstance("JKS").apply { load(ByteArrayInputStream(bytes), "storepass1".toCharArray()) }

        // Store password right, key has its own password: asks for it.
        val first = KeystoreReader.read(bytes, "storepass1")
        assertIs<KeystoreRead.Opened>(first)
        assertEquals("JKS", first.format)
        assertEquals(listOf("upload"), first.needKeyPassword)

        // Wrong key password still asks; the right one is kept.
        assertEquals(listOf("upload"), (KeystoreReader.read(bytes, "storepass1", mapOf("upload" to "nope")) as KeystoreRead.Opened).needKeyPassword)
        val opened = KeystoreReader.read(bytes, "storepass1", mapOf("upload" to "keypass22")) as KeystoreRead.Opened
        assertTrue(opened.needKeyPassword.isEmpty())

        val upload = opened.aliases.single { it.alias == "upload" }
        assertTrue(upload.isKey)
        assertEquals("keypass22", upload.keyPassword)
        assertEquals("RSA 2048", upload.cert!!.publicKey)
        assertEquals("Akashic Test", commonName(upload.cert!!.subject))
        assertEquals(jdkSha256(jdk, "upload"), upload.cert!!.sha256)
        assertEquals(jdk.getCertificate("upload").let { (it as java.security.cert.X509Certificate).notAfter.time }, upload.cert!!.notAfter)

        val ca = opened.aliases.single { it.alias == "fakeca" }
        assertTrue(!ca.isKey)
        assertEquals(jdkSha256(jdk, "fakeca"), ca.cert!!.sha256)
        assertEquals(Expiry.SOON, expiryOf(ca.cert!!.notAfter, System.currentTimeMillis()))
    }

    @Test fun jksWrongPasswordAndDamage() {
        val bytes = file("test.jks")
        assertIs<KeystoreRead.WrongPassword>(KeystoreReader.read(bytes, "wrong"))
        val damaged = bytes.copyOf().also { it[100] = (it[100] + 1).toByte() }
        assertIs<KeystoreRead.WrongPassword>(KeystoreReader.read(damaged, "storepass1"))
        assertIs<KeystoreRead.Unreadable>(KeystoreReader.read("hello".encodeToByteArray(), "x"))
    }

    @Test fun modernPkcs12() {
        val bytes = file("test.p12")
        assertIs<KeystoreRead.WrongPassword>(KeystoreReader.read(bytes, "wrong"))
        val opened = KeystoreReader.read(bytes, "p12pass") as KeystoreRead.Opened
        assertEquals("PKCS12", opened.format)
        val release = opened.aliases.single()
        assertEquals("release", release.alias)
        assertTrue(release.isKey)
        assertEquals("EC 256", release.cert!!.publicKey)
        val jdk = KeyStore.getInstance("PKCS12").apply { load(ByteArrayInputStream(bytes), "p12pass".toCharArray()) }
        assertEquals(jdkSha256(jdk, "release"), release.cert!!.sha256)
    }

    @Test fun dates() {
        assertEquals("1 Jan 1970", formatDate(0))
        assertEquals("29 Feb 2024", formatDate(1709164800000))
        assertEquals("31 Dec 1969", formatDate(-1))
    }

    @Test fun keystoreSurvivesVaultReopen() {
        val dir = Files.createTempDirectory("akashic-ks").toFile()
        val vault = Vault(com.arkhins.akashic.platform.JvmFileStore(dir))
        kotlinx.coroutines.runBlocking { vault.create("pw for test".toCharArray()) }
        val opened = KeystoreReader.read(file("test.p12"), "p12pass") as KeystoreRead.Opened
        val saved = vault.saveKeystore(KeystoreItem(name = "Release", fileName = "test.p12", format = opened.format,
            file = Vault.b64(file("test.p12")), storePassword = "p12pass", aliases = opened.aliases))
        vault.lock()
        assertTrue(kotlinx.coroutines.runBlocking { vault.unlock("pw for test".toCharArray()) })
        val back = vault.keystores.value.single()
        assertEquals(saved, back)
        assertTrue(Vault.unb64(back.file).contentEquals(file("test.p12")))
        dir.deleteRecursively()
    }
}
