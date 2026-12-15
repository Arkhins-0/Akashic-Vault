package com.arkhins.akashic.otp

/** RFC 4648 base32, the encoding 2FA keys are shared in. */
object Base32 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** Upper case, no spaces, dashes or padding. */
    fun normalize(input: String): String =
        input.uppercase().filterNot { it == ' ' || it == '-' || it == '=' || it == '\n' || it == '\t' }

    fun isValid(input: String): Boolean {
        val s = normalize(input)
        return s.isNotEmpty() && s.all { it in ALPHABET }
    }

    fun decode(input: String): ByteArray {
        val s = normalize(input)
        require(s.isNotEmpty()) { "Empty key" }
        val out = ArrayList<Byte>(s.length * 5 / 8)
        var buffer = 0
        var bits = 0
        for (c in s) {
            val v = ALPHABET.indexOf(c)
            require(v >= 0) { "'$c' isn't allowed in a key" }
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    fun encode(data: ByteArray): String {
        val sb = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bits = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                sb.append(ALPHABET[(buffer shr bits) and 31])
            }
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }
}
