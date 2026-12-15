package com.arkhins.akashic.platform

import com.arkhins.akashic.otp.OtpAlgorithm
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

actual fun hmac(algorithm: OtpAlgorithm, key: ByteArray, data: ByteArray): ByteArray {
    val name = when (algorithm) {
        OtpAlgorithm.SHA1 -> "HmacSHA1"
        OtpAlgorithm.SHA256 -> "HmacSHA256"
        OtpAlgorithm.SHA512 -> "HmacSHA512"
    }
    val mac = Mac.getInstance(name)
    // An empty key is not allowed by SecretKeySpec; HMAC treats it as one zero byte anyway.
    mac.init(SecretKeySpec(if (key.isEmpty()) ByteArray(1) else key, name))
    return mac.doFinal(data)
}

actual fun nowMillis(): Long = System.currentTimeMillis()

actual object Crypto {
    private val random = SecureRandom()
    private const val NONCE = 12
    private const val TAG_BITS = 128

    actual fun randomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

    actual fun argon2id(password: ByteArray, salt: ByteArray, memoryKiB: Int, iterations: Int, parallelism: Int): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(memoryKiB)
            .withIterations(iterations)
            .withParallelism(parallelism)
            .build()
        val out = ByteArray(32)
        Argon2BytesGenerator().apply { init(params) }.generateBytes(password, out)
        return out
    }

    actual fun seal(key: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == 32) { "AES-256 key needed" }
        val nonce = randomBytes(NONCE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return nonce + cipher.doFinal(plaintext)
    }

    actual fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray {
        if (sealed.size < NONCE + TAG_BITS / 8) throw DecryptionFailed()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, sealed, 0, NONCE))
        cipher.updateAAD(aad)
        return try {
            cipher.doFinal(sealed, NONCE, sealed.size - NONCE)
        } catch (e: AEADBadTagException) {
            throw DecryptionFailed()
        }
    }
}
