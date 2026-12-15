package com.arkhins.akashic.otp

import com.arkhins.akashic.platform.hmac

/** RFC 4226 (HOTP) and RFC 6238 (TOTP). */
object Otp {
    private val POW10 = longArrayOf(1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000, 1_000_000_000)

    fun hotp(key: ByteArray, counter: Long, digits: Int = 6, algorithm: OtpAlgorithm = OtpAlgorithm.SHA1): String {
        require(digits in 6..9) { "Codes have 6 to 9 digits" }
        val msg = ByteArray(8) { i -> (counter ushr (8 * (7 - i))).toByte() }
        val h = hmac(algorithm, key, msg)
        val offset = h.last().toInt() and 0x0F
        val bin = ((h[offset].toInt() and 0x7F) shl 24) or
            ((h[offset + 1].toInt() and 0xFF) shl 16) or
            ((h[offset + 2].toInt() and 0xFF) shl 8) or
            (h[offset + 3].toInt() and 0xFF)
        return (bin.toLong() % POW10[digits]).toString().padStart(digits, '0')
    }

    fun totp(key: ByteArray, timeMillis: Long, period: Int = 30, digits: Int = 6, algorithm: OtpAlgorithm = OtpAlgorithm.SHA1): String =
        hotp(key, (timeMillis / 1000).floorDiv(period.toLong()), digits, algorithm)

    /** The code to show now. HOTP shows the code for the stored counter. */
    fun code(entry: OtpEntry, timeMillis: Long): String {
        val key = Base32.decode(entry.secret)
        return when (entry.type) {
            OtpType.TOTP -> totp(key, timeMillis, entry.period, entry.digits, entry.algorithm)
            OtpType.HOTP -> hotp(key, entry.counter, entry.digits, entry.algorithm)
        }
    }

    /** Seconds left before a TOTP code changes, as a fraction 1 → 0. */
    fun remainingFraction(period: Int, timeMillis: Long): Float {
        val periodMs = period * 1000L
        return 1f - (timeMillis % periodMs).toFloat() / periodMs
    }

    fun remainingSeconds(period: Int, timeMillis: Long): Int =
        (period - ((timeMillis / 1000) % period)).toInt()

    /** "482913" → "482 913"; 7 and 8 digits split near the middle as well. */
    fun grouped(code: String): String = when (code.length) {
        6 -> code.substring(0, 3) + " " + code.substring(3)
        7 -> code.substring(0, 3) + " " + code.substring(3)
        8 -> code.substring(0, 4) + " " + code.substring(4)
        else -> code
    }
}
