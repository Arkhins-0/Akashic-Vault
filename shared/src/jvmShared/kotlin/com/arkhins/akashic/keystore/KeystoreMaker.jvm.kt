package com.arkhins.akashic.keystore

import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.DERNull
import org.bouncycastle.asn1.pkcs.EncryptedPrivateKeyInfo
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.security.auth.x500.X500Principal

actual object KeystoreMaker {

    private val bc by lazy { BouncyCastleProvider() }
    private val random = SecureRandom()

    actual fun make(spec: NewKeystore, now: Long): ByteArray {
        val specs = listOf(spec) + spec.moreAliases.map { spec.copy(alias = it, moreAliases = emptyList()) }
        return rebuild(spec.format, spec.storePassword, emptyList(), emptyList(), specs, now)
            ?: throw IllegalArgumentException("Two keys can't share the name ${spec.alias}")
    }

    actual fun rebuild(format: String, storePassword: String, sources: List<KeystoreSource>, keep: List<KeepAlias>, newKeys: List<NewKeystore>, now: Long): ByteArray? {
        val opened = sources.map { s -> KeystoreReader.openAll(s.bytes, s.storePassword, s.keyPasswords) ?: return null }
        val entries = keep.map { k ->
            val src = sources[k.from]
            val e = opened[k.from].firstOrNull { it.alias.equals(k.alias, ignoreCase = true) } ?: return null
            // A key that had its own password keeps it; one that opened with its file's store password takes the new one.
            val own = src.keyPasswords[e.alias]?.takeIf { it.isNotEmpty() && it != src.storePassword && e.key != null }
            JksEntry(k.writeAs, e.key, e.chain, own ?: storePassword)
        } + newKeys.map { spec ->
            val pair = keyPair(spec.type)
            JksEntry(spec.alias, pair.private, listOf(selfSigned(pair, spec, now)), spec.keyPassword.ifEmpty { storePassword })
        }
        if (entries.isEmpty() || entries.map { it.alias.lowercase() }.toSet().size != entries.size) return null
        return when (format) {
            "JKS" -> jksOf(entries, storePassword, now)
            else -> {
                val ks = KeyStore.getInstance("PKCS12", bc)
                ks.load(null, null)
                entries.forEach { e ->
                    if (e.key != null) ks.setKeyEntry(e.alias, e.key, storePassword.toCharArray(), e.chain.toTypedArray())
                    else e.chain.firstOrNull()?.let { ks.setCertificateEntry(e.alias, it) }
                }
                ByteArrayOutputStream().also { ks.store(it, storePassword.toCharArray()) }.toByteArray()
            }
        }
    }

    actual fun convert(bytes: ByteArray, storePassword: String, keyPasswords: Map<String, String>, to: String, now: Long): ByteArray? {
        val entries = runCatching { KeystoreReader.openAll(bytes, storePassword, keyPasswords) }.getOrNull() ?: return null
        if (entries.isEmpty()) return null
        return when (to) {
            // Every key takes the store password, as keytool -importkeystore does by default.
            "JKS" -> jksOf(entries.map { e -> JksEntry(e.alias, e.key, e.chain, storePassword) }, storePassword, now)
            else -> {
                val ks = KeyStore.getInstance("PKCS12", bc)
                ks.load(null, null)
                entries.forEach { e ->
                    if (e.key != null) ks.setKeyEntry(e.alias, e.key, storePassword.toCharArray(), e.chain.toTypedArray())
                    else e.chain.firstOrNull()?.let { ks.setCertificateEntry(e.alias, it) }
                }
                ByteArrayOutputStream().also { ks.store(it, storePassword.toCharArray()) }.toByteArray()
            }
        }
    }

    private fun keyPair(type: KeyType): KeyPair = when (type) {
        KeyType.RSA_2048 -> KeyPairGenerator.getInstance("RSA", bc).apply { initialize(2048, random) }.generateKeyPair()
        KeyType.RSA_4096 -> KeyPairGenerator.getInstance("RSA", bc).apply { initialize(4096, random) }.generateKeyPair()
        KeyType.EC_256 -> KeyPairGenerator.getInstance("EC", bc).apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()
    }

    private fun selfSigned(pair: KeyPair, spec: NewKeystore, now: Long): X509Certificate {
        val name = X500Principal(distinguishedName(spec))
        val serial = BigInteger(64, random).abs().max(BigInteger.ONE)
        val notAfter = java.util.Calendar.getInstance().apply { timeInMillis = now; add(java.util.Calendar.YEAR, spec.years) }.time
        val holder = JcaX509v3CertificateBuilder(name, serial, Date(now), notAfter, name, pair.public)
            .build(JcaContentSignerBuilder(if (spec.type == KeyType.EC_256) "SHA256withECDSA" else "SHA256withRSA").setProvider(bc).build(pair.private))
        return JcaX509CertificateConverter().setProvider(bc).getCertificate(holder)
    }

    // ---- JKS, written by hand: the same layout KeystoreReader reads ----

    /** One entry to write; [password] protects the key (JKS only). */
    private class JksEntry(val alias: String, val key: java.security.PrivateKey?, val chain: List<X509Certificate>, val password: String)

    private fun jksOf(entries: List<JksEntry>, storePassword: String, now: Long): ByteArray {
        val body = ByteArrayOutputStream()
        DataOutputStream(body).apply {
            writeInt(0xFEEDFEED.toInt())
            writeInt(2)
            writeInt(entries.size)
            entries.forEach { e ->
                if (e.key != null) {
                    writeInt(1) // private key entry
                    writeUTF(e.alias.lowercase()) // keytool keeps JKS aliases in lower case
                    writeLong(now)
                    val key = protectKey(e.key.encoded, e.password)
                    writeInt(key.size); write(key)
                    writeInt(e.chain.size)
                    e.chain.forEach { c -> writeUTF("X.509"); val der = c.encoded; writeInt(der.size); write(der) }
                } else {
                    writeInt(2) // trusted certificate
                    writeUTF(e.alias.lowercase())
                    writeLong(now)
                    writeUTF("X.509")
                    val der = e.chain.first().encoded
                    writeInt(der.size); write(der)
                }
            }
            flush()
        }
        val bytes = body.toByteArray()
        val md = MessageDigest.getInstance("SHA-1")
        md.update(passwordBytes(storePassword))
        md.update("Mighty Aphrodite".toByteArray(Charsets.UTF_8))
        md.update(bytes)
        return bytes + md.digest()
    }

    /** Sun's key protection: salt + (key XOR SHA-1 keystream) + SHA-1(password + key). */
    private fun protectKey(plain: ByteArray, password: String): ByteArray {
        val pw = passwordBytes(password)
        val md = MessageDigest.getInstance("SHA-1")
        val salt = ByteArray(20).also { random.nextBytes(it) }
        val encrypted = ByteArray(plain.size)
        var block = salt
        var offset = 0
        while (offset < plain.size) {
            md.update(pw); md.update(block)
            block = md.digest()
            for (i in block.indices) {
                if (offset + i >= plain.size) break
                encrypted[offset + i] = (plain[offset + i].toInt() xor block[i].toInt()).toByte()
            }
            offset += block.size
        }
        md.update(pw); md.update(plain)
        val check = md.digest()
        pw.fill(0)
        val algorithm = AlgorithmIdentifier(ASN1ObjectIdentifier("1.3.6.1.4.1.42.2.17.1.1"), DERNull.INSTANCE)
        return EncryptedPrivateKeyInfo(algorithm, salt + encrypted + check).encoded
    }

    private fun passwordBytes(password: String): ByteArray {
        val out = ByteArray(password.length * 2)
        password.forEachIndexed { i, c -> out[2 * i] = (c.code shr 8).toByte(); out[2 * i + 1] = c.code.toByte() }
        return out
    }
}
