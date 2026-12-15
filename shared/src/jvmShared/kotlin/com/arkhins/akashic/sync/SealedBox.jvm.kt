package com.arkhins.akashic.sync

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.engines.XSalsa20Engine
import org.bouncycastle.crypto.macs.Poly1305
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.ParametersWithIV
import org.bouncycastle.math.ec.rfc7748.X25519
import java.security.MessageDigest
import java.security.SecureRandom

actual object SealedBox {
    actual fun seal(message: ByteArray, recipientPublicKey: ByteArray): ByteArray = Sodium.boxSeal(message, recipientPublicKey)
}

/**
 * The few libsodium constructions GitHub needs, on Bouncy Castle's X25519, BLAKE2b, XSalsa20 and
 * Poly1305. Byte for byte the same as crypto_box_seal / crypto_box_seal_open.
 */
internal object Sodium {
    private val random = SecureRandom()
    const val KEY = 32
    const val NONCE = 24
    const val MAC = 16
    const val SEAL_OVERHEAD = KEY + MAC

    fun keyPair(): Pair<ByteArray, ByteArray> {
        val sk = ByteArray(KEY)
        X25519.generatePrivateKey(random, sk)
        val pk = ByteArray(KEY)
        X25519.generatePublicKey(sk, 0, pk, 0)
        return pk to sk
    }

    /** crypto_box_seal: ephemeral pk || crypto_box(m, blake2b-192(epk || pk), pk, esk). */
    fun boxSeal(message: ByteArray, recipientPk: ByteArray): ByteArray {
        require(recipientPk.size == KEY) { "The public key must be 32 bytes" }
        val (epk, esk) = keyPair()
        try {
            val nonce = sealNonce(epk, recipientPk)
            return epk + box(message, nonce, recipientPk, esk)
        } finally {
            esk.fill(0)
        }
    }

    /** crypto_box_seal_open. Null when it wasn't sealed to this key pair or was changed. */
    fun boxSealOpen(sealed: ByteArray, pk: ByteArray, sk: ByteArray): ByteArray? {
        if (sealed.size < SEAL_OVERHEAD) return null
        val epk = sealed.copyOfRange(0, KEY)
        return boxOpen(sealed.copyOfRange(KEY, sealed.size), sealNonce(epk, pk), epk, sk)
    }

    fun sealNonce(epk: ByteArray, pk: ByteArray): ByteArray {
        val d = Blake2bDigest(NONCE * 8)
        d.update(epk, 0, epk.size)
        d.update(pk, 0, pk.size)
        return ByteArray(NONCE).also { d.doFinal(it, 0) }
    }

    /** crypto_box_beforenm: HSalsa20 of the X25519 shared secret with a zero input. */
    fun beforeNm(pk: ByteArray, sk: ByteArray): ByteArray {
        val shared = ByteArray(KEY)
        require(X25519.calculateAgreement(sk, 0, pk, 0, shared, 0)) { "Bad public key" }
        return hsalsa20(shared, ByteArray(16)).also { shared.fill(0) }
    }

    /** crypto_box_easy: tag || ciphertext. */
    fun box(message: ByteArray, nonce: ByteArray, pk: ByteArray, sk: ByteArray): ByteArray {
        val k = beforeNm(pk, sk)
        try { return secretBox(message, nonce, k) } finally { k.fill(0) }
    }

    fun boxOpen(boxed: ByteArray, nonce: ByteArray, pk: ByteArray, sk: ByteArray): ByteArray? {
        val k = beforeNm(pk, sk)
        try { return secretBoxOpen(boxed, nonce, k) } finally { k.fill(0) }
    }

    /** crypto_secretbox_easy (XSalsa20-Poly1305): tag || ciphertext. */
    fun secretBox(message: ByteArray, nonce: ByteArray, key: ByteArray): ByteArray {
        val (polyKey, xs) = stream(key, nonce)
        val c = ByteArray(message.size)
        xs.processBytes(message, 0, message.size, c, 0)
        return poly1305(polyKey, c) + c
    }

    fun secretBoxOpen(boxed: ByteArray, nonce: ByteArray, key: ByteArray): ByteArray? {
        if (boxed.size < MAC) return null
        val tag = boxed.copyOfRange(0, MAC)
        val c = boxed.copyOfRange(MAC, boxed.size)
        val (polyKey, xs) = stream(key, nonce)
        if (!MessageDigest.isEqual(tag, poly1305(polyKey, c))) return null
        val m = ByteArray(c.size)
        xs.processBytes(c, 0, c.size, m, 0)
        return m
    }

    /** The XSalsa20 stream for [key] and [nonce], with its first 32 bytes taken off as the Poly1305 key. */
    private fun stream(key: ByteArray, nonce: ByteArray): Pair<ByteArray, XSalsa20Engine> {
        require(key.size == KEY && nonce.size == NONCE)
        val xs = XSalsa20Engine()
        xs.init(true, ParametersWithIV(KeyParameter(key), nonce))
        val polyKey = ByteArray(32)
        xs.processBytes(ByteArray(32), 0, 32, polyKey, 0)
        return polyKey to xs
    }

    private fun poly1305(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Poly1305()
        mac.init(KeyParameter(key))
        mac.update(data, 0, data.size)
        return ByteArray(MAC).also { mac.doFinal(it, 0) }
    }

    /** HSalsa20: 20 Salsa20 rounds over key and 16-byte input, without the final addition; words 0, 5, 10, 15, 6, 7, 8, 9. */
    fun hsalsa20(key: ByteArray, input: ByteArray): ByteArray {
        require(key.size == 32 && input.size == 16)
        fun le(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)
        val x = IntArray(16)
        x[0] = 0x61707865; x[5] = 0x3320646e; x[10] = 0x79622d32; x[15] = 0x6b206574
        for (i in 0 until 4) { x[1 + i] = le(key, i * 4); x[11 + i] = le(key, 16 + i * 4) }
        for (i in 0 until 4) x[6 + i] = le(input, i * 4)
        fun r(a: Int, n: Int) = Integer.rotateLeft(a, n)
        repeat(10) {
            x[4] = x[4] xor r(x[0] + x[12], 7); x[8] = x[8] xor r(x[4] + x[0], 9)
            x[12] = x[12] xor r(x[8] + x[4], 13); x[0] = x[0] xor r(x[12] + x[8], 18)
            x[9] = x[9] xor r(x[5] + x[1], 7); x[13] = x[13] xor r(x[9] + x[5], 9)
            x[1] = x[1] xor r(x[13] + x[9], 13); x[5] = x[5] xor r(x[1] + x[13], 18)
            x[14] = x[14] xor r(x[10] + x[6], 7); x[2] = x[2] xor r(x[14] + x[10], 9)
            x[6] = x[6] xor r(x[2] + x[14], 13); x[10] = x[10] xor r(x[6] + x[2], 18)
            x[3] = x[3] xor r(x[15] + x[11], 7); x[7] = x[7] xor r(x[3] + x[15], 9)
            x[11] = x[11] xor r(x[7] + x[3], 13); x[15] = x[15] xor r(x[11] + x[7], 18)
            x[1] = x[1] xor r(x[0] + x[3], 7); x[2] = x[2] xor r(x[1] + x[0], 9)
            x[3] = x[3] xor r(x[2] + x[1], 13); x[0] = x[0] xor r(x[3] + x[2], 18)
            x[6] = x[6] xor r(x[5] + x[4], 7); x[7] = x[7] xor r(x[6] + x[5], 9)
            x[4] = x[4] xor r(x[7] + x[6], 13); x[5] = x[5] xor r(x[4] + x[7], 18)
            x[11] = x[11] xor r(x[10] + x[9], 7); x[8] = x[8] xor r(x[11] + x[10], 9)
            x[9] = x[9] xor r(x[8] + x[11], 13); x[10] = x[10] xor r(x[9] + x[8], 18)
            x[12] = x[12] xor r(x[15] + x[14], 7); x[13] = x[13] xor r(x[12] + x[15], 9)
            x[14] = x[14] xor r(x[13] + x[12], 13); x[15] = x[15] xor r(x[14] + x[13], 18)
        }
        val out = ByteArray(32)
        intArrayOf(0, 5, 10, 15, 6, 7, 8, 9).forEachIndexed { j, w ->
            val v = x[w]
            for (b in 0 until 4) out[j * 4 + b] = (v ushr (8 * b)).toByte()
        }
        x.fill(0)
        return out
    }
}
