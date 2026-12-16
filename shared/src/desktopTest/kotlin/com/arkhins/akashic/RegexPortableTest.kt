package com.arkhins.akashic

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Android's pattern engine (ICU) refuses a brace that isn't part of a count such as {2} or {1,6},
 * where the desktop's Java engine lets it pass. One such brace in the encode and decode page closed
 * the app on Android while every test here was green, so every pattern in the shared code is read
 * here and each brace must be escaped or part of a count.
 */
class RegexPortableTest {
    private val raw = Regex("Regex\\(\"\"\"(.*?)\"\"\"")
    private val plain = Regex("Regex\\(\"((?:\\\\.|[^\"\\\\])*)\"")
    private val count = Regex("\\{\\d+(,\\d*)?}")

    /** The first brace that isn't escaped and isn't part of a count, or null. */
    private fun strayBrace(p: String): Int? {
        var i = 0
        var inClass = false
        while (i < p.length) {
            val c = p[i]
            when {
                c == '\\' -> { i += 2; continue }
                inClass -> if (c == ']') inClass = false
                c == '[' -> inClass = true
                c == '{' -> {
                    val m = count.find(p, i)?.takeIf { it.range.first == i } ?: return i
                    i = m.range.last + 1; continue
                }
                c == '}' -> return i
            }
            i++
        }
        return null
    }

    @Test
    fun everyBraceIsEscapedOrACount() {
        val root = File("src/commonMain/kotlin")
        assertTrue(root.isDirectory, "run from the shared module")
        val bad = mutableListOf<String>()
        root.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { n, line ->
                raw.findAll(line).forEach { m -> strayBrace(m.groupValues[1])?.let { bad += "${f.name}:${n + 1}" } }
                plain.findAll(line).forEach { m ->
                    // A Kotlin string: "\\" is one backslash in the pattern.
                    val p = m.groupValues[1].replace("\\\\", "\u0000").replace("\\\"", "\"").replace("\u0000", "\\")
                    strayBrace(p)?.let { bad += "${f.name}:${n + 1}" }
                }
            }
        }
        assertTrue(bad.isEmpty(), "Patterns Android would refuse: $bad")
    }

    @Test
    fun findsAStrayBrace() {
        assertTrue(strayBrace("\\\\u\\{[0-9A-F]+}") != null)
        assertTrue(strayBrace("\\\\u\\{[0-9A-F]+\\}") == null)
        assertTrue(strayBrace("[a-z]{2,}x{3}") == null)
    }
}
