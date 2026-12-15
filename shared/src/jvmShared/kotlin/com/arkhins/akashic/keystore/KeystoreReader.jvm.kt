package com.arkhins.akashic.keystore

import com.arkhins.akashic.vault.CertInfo
import com.arkhins.akashic.vault.KeystoreAlias
import org.bouncycastle.asn1.pkcs.EncryptedPrivateKeyInfo
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.DSAPublicKey
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey

actual object KeystoreReader {

    private const val JKS_MAGIC = 0xFEEDFEED.toInt()
    private const val JCEKS_MAGIC = 0xCECECECE.toInt()
    /** The OID of Sun's own key protection, the only one JKS uses. */
    private const val SUN_KEY_PROTECTION = "1.3.6.1.4.1.42.2.17.1.1"

    private val bc by lazy { BouncyCastleProvider() }

    actual fun read(bytes: ByteArray, storePassword: String, keyPasswords: Map<String, String>): KeystoreRead {
        if (bytes.size < 4) return KeystoreRead.Unreadable("This file is empty or too short to be a keystore.")
        val magic = DataInputStream(ByteArrayInputStream(bytes)).readInt()
        return when {
            magic == JKS_MAGIC -> readJks(bytes, storePassword, keyPasswords)
            magic == JCEKS_MAGIC -> KeystoreRead.Unreadable("This is a JCEKS keystore. Convert it to PKCS12 with keytool -importkeystore, then add that.")
            bytes[0] == 0x30.toByte() -> readPkcs12(bytes, storePassword)
            else -> KeystoreRead.Unreadable("This isn't a JKS or PKCS12 keystore.")
        }
    }

    // ---- JKS ----

    private class RawEntry(val alias: String, val isKey: Boolean, val protectedKey: ByteArray?, val chain: List<ByteArray>)

    private fun readJks(bytes: ByteArray, storePassword: String, keyPasswords: Map<String, String>): KeystoreRead {
        if (bytes.size < 32) return KeystoreRead.Unreadable("This keystore is cut short.")
        val body = bytes.copyOfRange(0, bytes.size - 20)
        val digest = bytes.copyOfRange(bytes.size - 20, bytes.size)

        // The whole file is checked with SHA-1 over the password, a fixed phrase and the contents.
        val md = MessageDigest.getInstance("SHA-1")
        md.update(passwordBytes(storePassword))
        md.update("Mighty Aphrodite".toByteArray(Charsets.UTF_8))
        md.update(body)
        if (!MessageDigest.isEqual(md.digest(), digest)) return KeystoreRead.WrongPassword

        val entries = try {
            parseJks(body)
        } catch (e: IOException) {
            return KeystoreRead.Unreadable("This keystore is damaged.")
        }

        val factory = CertificateFactory.getInstance("X.509")
        val needKeyPassword = mutableListOf<String>()
        val aliases = entries.map { e ->
            var keyPassword = ""
            if (e.isKey && e.protectedKey != null) {
                val own = keyPasswords[e.alias]
                keyPassword = when {
                    unprotectJksKey(e.protectedKey, storePassword) -> ""
                    own != null && unprotectJksKey(e.protectedKey, own) -> own
                    else -> { needKeyPassword += e.alias; "" }
                }
            }
            val chain = e.chain.mapNotNull { der -> runCatching { factory.generateCertificate(ByteArrayInputStream(der)) as X509Certificate }.getOrNull() }
            KeystoreAlias(e.alias, e.isKey, keyPassword, chain.map(::info))
        }
        return KeystoreRead.Opened("JKS", aliases, needKeyPassword)
    }

    private fun parseJks(body: ByteArray): List<RawEntry> {
        val input = DataInputStream(ByteArrayInputStream(body))
        input.readInt() // magic
        val version = input.readInt()
        if (version != 1 && version != 2) throw IOException("Unknown JKS version $version")
        val count = input.readInt()
        if (count < 0 || count > 10_000) throw IOException("Bad entry count")

        fun readCert(): ByteArray {
            if (version == 2) input.readUTF() // certificate type, always X.509
            val len = input.readInt()
            if (len < 0 || len > body.size) throw IOException("Bad certificate length")
            return ByteArray(len).also { input.readFully(it) }
        }

        return List(count) {
            val tag = input.readInt()
            val alias = input.readUTF()
            input.readLong() // date added
            when (tag) {
                1 -> {
                    val len = input.readInt()
                    if (len < 0 || len > body.size) throw IOException("Bad key length")
                    val key = ByteArray(len).also { input.readFully(it) }
                    val chainLength = input.readInt()
                    if (chainLength < 0 || chainLength > 100) throw IOException("Bad chain length")
                    RawEntry(alias, true, key, List(chainLength) { readCert() })
                }
                2 -> RawEntry(alias, false, null, listOf(readCert()))
                else -> throw IOException("Unknown entry type $tag")
            }
        }.also {
            // Anything left over means we misread the layout.
            if (input.available() != 0) throw EOFException("Trailing data")
        }
    }

    /**
     * True if [password] opens a JKS private key. JKS protects keys with a SHA-1 keystream:
     * data is salt (20) + encrypted key + check (20), the stream is SHA-1(password + previous
     * block) starting from the salt, and the check is SHA-1(password + plain key).
     */
    internal fun unprotectJksKey(protectedKey: ByteArray, password: String): Boolean =
        jksKeyBytes(protectedKey, password)?.also { it.fill(0) } != null

    /** The plain PKCS#8 key inside a JKS key entry, or null if [password] doesn't open it. */
    internal fun jksKeyBytes(protectedKey: ByteArray, password: String): ByteArray? {
        val info = runCatching { EncryptedPrivateKeyInfo.getInstance(protectedKey) }.getOrNull() ?: return null
        if (info.encryptionAlgorithm.algorithm.id != SUN_KEY_PROTECTION) return null
        val data = info.encryptedData
        if (data.size < 41) return null
        val salt = data.copyOfRange(0, 20)
        val encrypted = data.copyOfRange(20, data.size - 20)
        val check = data.copyOfRange(data.size - 20, data.size)
        val pw = passwordBytes(password)
        val md = MessageDigest.getInstance("SHA-1")

        val plain = ByteArray(encrypted.size)
        var block = salt
        var offset = 0
        while (offset < encrypted.size) {
            md.update(pw); md.update(block)
            block = md.digest()
            for (i in block.indices) {
                if (offset + i >= encrypted.size) break
                plain[offset + i] = (encrypted[offset + i].toInt() xor block[i].toInt()).toByte()
            }
            offset += block.size
        }
        md.update(pw); md.update(plain)
        val ok = MessageDigest.isEqual(md.digest(), check)
        pw.fill(0)
        if (!ok) { plain.fill(0); return null }
        return plain
    }

    /** One entry of a keystore with its key opened: what converting needs. */
    internal class Plain(val alias: String, val key: java.security.PrivateKey?, val chain: List<X509Certificate>)

    /**
     * Every entry with its private key opened, for converting between formats. Null if the store
     * password is wrong or a key's password is missing.
     */
    internal fun openAll(bytes: ByteArray, storePassword: String, keyPasswords: Map<String, String>): List<Plain>? {
        if (bytes.size < 4) return null
        val magic = DataInputStream(ByteArrayInputStream(bytes)).readInt()
        if (magic == JKS_MAGIC) {
            if (readJks(bytes, storePassword, keyPasswords) !is KeystoreRead.Opened) return null
            val factory = CertificateFactory.getInstance("X.509")
            return parseJks(bytes.copyOfRange(0, bytes.size - 20)).map { e ->
                val chain = e.chain.map { der -> factory.generateCertificate(ByteArrayInputStream(der)) as X509Certificate }
                val key = e.protectedKey?.let { pk ->
                    val plain = jksKeyBytes(pk, storePassword) ?: keyPasswords[e.alias]?.let { jksKeyBytes(pk, it) } ?: return null
                    try {
                        java.security.KeyFactory.getInstance(chain.first().publicKey.algorithm, bc)
                            .generatePrivate(java.security.spec.PKCS8EncodedKeySpec(plain))
                    } finally { plain.fill(0) }
                }
                Plain(e.alias, key, chain)
            }
        }
        val ks = KeyStore.getInstance("PKCS12", bc)
        runCatching { ks.load(ByteArrayInputStream(bytes), storePassword.toCharArray()) }.getOrElse { return null }
        return ks.aliases().toList().map { alias ->
            if (ks.isKeyEntry(alias)) {
                val key = ks.getKey(alias, storePassword.toCharArray()) as? java.security.PrivateKey ?: return null
                Plain(alias, key, ks.getCertificateChain(alias).filterIsInstance<X509Certificate>())
            } else Plain(alias, null, listOfNotNull(ks.getCertificate(alias) as? X509Certificate))
        }
    }

    /** JKS turns passwords into bytes as two bytes per char, big end first. */
    private fun passwordBytes(password: String): ByteArray {
        val out = ByteArray(password.length * 2)
        password.forEachIndexed { i, c -> out[2 * i] = (c.code shr 8).toByte(); out[2 * i + 1] = c.code.toByte() }
        return out
    }

    // ---- PKCS12 ----

    private fun readPkcs12(bytes: ByteArray, storePassword: String): KeystoreRead {
        val ks = KeyStore.getInstance("PKCS12", bc)
        try {
            ks.load(ByteArrayInputStream(bytes), storePassword.toCharArray())
        } catch (e: IOException) {
            // Bouncy Castle reports a failed integrity check (wrong password) as an IOException;
            // anything that isn't PKCS12 at all fails the same way, so tell the two apart by message.
            val msg = (e.message ?: "") + (e.cause?.message ?: "")
            return if (msg.contains("password", true) || msg.contains("mac", true) || e.cause is javax.crypto.BadPaddingException)
                KeystoreRead.WrongPassword
            else KeystoreRead.Unreadable("This isn't a JKS or PKCS12 keystore.")
        } catch (e: Exception) {
            return KeystoreRead.Unreadable("This isn't a JKS or PKCS12 keystore.")
        }
        val aliases = ks.aliases().toList().map { alias ->
            val isKey = ks.isKeyEntry(alias)
            val chain = (if (isKey) ks.getCertificateChain(alias)?.toList() else null)
                ?: listOfNotNull(ks.getCertificate(alias))
            KeystoreAlias(alias, isKey, "", chain.filterIsInstance<X509Certificate>().map(::info))
        }
        return KeystoreRead.Opened("PKCS12", aliases, emptyList())
    }

    // ---- certificates ----

    private fun info(c: X509Certificate) = CertInfo(
        subject = c.subjectX500Principal.name,
        issuer = c.issuerX500Principal.name,
        serial = c.serialNumber.toString(16).uppercase(),
        notBefore = c.notBefore.time,
        notAfter = c.notAfter.time,
        signatureAlgorithm = c.sigAlgName,
        publicKey = when (val k = c.publicKey) {
            is RSAPublicKey -> "RSA ${k.modulus.bitLength()}"
            is ECPublicKey -> "EC ${k.params.order.bitLength()}"
            is DSAPublicKey -> "DSA ${k.params.p.bitLength()}"
            else -> k.algorithm
        },
        sha1 = fingerprint("SHA-1", c.encoded),
        sha256 = fingerprint("SHA-256", c.encoded),
    )

    private fun fingerprint(alg: String, der: ByteArray) =
        MessageDigest.getInstance(alg).digest(der).joinToString(":") { "%02X".format(it) }
}
