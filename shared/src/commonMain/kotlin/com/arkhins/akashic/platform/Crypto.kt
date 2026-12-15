package com.arkhins.akashic.platform

import com.arkhins.akashic.otp.OtpAlgorithm

expect fun hmac(algorithm: OtpAlgorithm, key: ByteArray, data: ByteArray): ByteArray

expect fun nowMillis(): Long

class DecryptionFailed : Exception("Wrong key or damaged data")

/** The few primitives the vault needs. Implemented with the JDK and Bouncy Castle. */
expect object Crypto {
    fun randomBytes(size: Int): ByteArray

    /** Argon2id. [memoryKiB] of memory, [iterations] passes, 32-byte output. */
    fun argon2id(password: ByteArray, salt: ByteArray, memoryKiB: Int, iterations: Int, parallelism: Int): ByteArray

    /** AES-256-GCM. Output is a 12-byte nonce followed by the ciphertext and tag. */
    fun seal(key: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray

    /** Throws [DecryptionFailed] if the key is wrong or the data was changed. */
    fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray
}

fun ByteArray.wipe() = fill(0)

/**
 * When something happened, in this device's own time and its 12 or 24 hour clock:
 * "today, 8:32 PM", "yesterday, 20:32", "12 Dec, 8:32 PM", "12 Dec 2025, 8:32 PM".
 */
expect fun localStamp(millis: Long, now: Long = nowMillis()): String
