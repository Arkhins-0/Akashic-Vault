package com.arkhins.akashic.logins

import com.arkhins.akashic.platform.Crypto
import kotlin.math.ln
import kotlin.math.roundToInt

data class GeneratorOptions(
    val length: Int = 20,
    val lower: Boolean = true,
    val upper: Boolean = true,
    val digits: Boolean = true,
    val symbols: Boolean = true,
    /** Leaves out characters that are easy to misread: 0 O o 1 l I | */
    val avoidSimilar: Boolean = true,
)

object PasswordGenerator {
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*-_=+?.,:;~"
    private const val SIMILAR = "0Oo1lI|"

    private fun sets(o: GeneratorOptions): List<String> = buildList {
        if (o.lower) add(LOWER); if (o.upper) add(UPPER); if (o.digits) add(DIGITS); if (o.symbols) add(SYMBOLS)
        if (isEmpty()) add(LOWER)
    }.map { set -> if (o.avoidSimilar) set.filterNot { it in SIMILAR } else set }

    /** A password with at least one character from each chosen set, drawn without bias from a secure random source. */
    fun generate(o: GeneratorOptions): String {
        val sets = sets(o)
        val all = sets.joinToString("")
        val length = o.length.coerceIn(maxOf(4, sets.size), 128)
        val chars = CharArray(length) { all[uniform(all.length)] }
        // Make sure every chosen set appears, in random places.
        val positions = (0 until length).toMutableList()
        for (set in sets) {
            val p = positions.removeAt(uniform(positions.size))
            chars[p] = set[uniform(set.length)]
        }
        return chars.concatToString()
    }

    /** Rough strength in bits, for the label under the password. */
    fun bits(o: GeneratorOptions): Int = (o.length * ln(sets(o).sumOf { it.length }.toDouble()) / ln(2.0)).roundToInt()

    /** A random number in 0 until n with no modulo bias. */
    private fun uniform(n: Int): Int {
        require(n in 1..65536)
        val limit = 65536 - 65536 % n
        while (true) {
            val b = Crypto.randomBytes(2)
            val v = ((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF)
            if (v < limit) return v % n
        }
    }
}

/** A plain label for any password the user types or imports. */
fun strengthLabel(password: String): Pair<String, Int> {
    if (password.isEmpty()) return "" to 0
    val pool = listOf(
        password.any(Char::isLowerCase) to 26, password.any(Char::isUpperCase) to 26,
        password.any(Char::isDigit) to 10, password.any { !it.isLetterOrDigit() } to 20,
    ).filter { it.first }.sumOf { it.second }.coerceAtLeast(10)
    val bits = (password.length * ln(pool.toDouble()) / ln(2.0)).roundToInt()
    return when {
        bits < 40 -> "Weak" to 1
        bits < 64 -> "Fair" to 2
        bits < 90 -> "Strong" to 3
        else -> "Very strong" to 4
    }
}
