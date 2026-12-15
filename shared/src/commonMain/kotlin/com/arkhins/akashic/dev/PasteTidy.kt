package com.arkhins.akashic.dev

/**
 * Pasted text as it was meant: Windows line endings made plain, and the blank line some copies
 * put after every line taken out again. Blank lines are only taken out when they can't matter:
 * in JSON, or when every other line is blank.
 */
fun tidyPasted(text: String): String {
    val plain = text.replace("\r\n", "\n").replace('\r', '\n')
    if (!plain.contains("\n\n")) return plain
    val lines = plain.split('\n')
    val dense = lines.filter { it.isNotBlank() }.joinToString("\n")
    val t = dense.trim()
    val json = (t.startsWith("{") && t.endsWith("}")) || (t.startsWith("[") && t.endsWith("]"))
    if (json) return dense + if (plain.endsWith("\n")) "\n" else ""
    // Every other line blank: "a", "", "b", "", "c" (a trailing blank is fine).
    val body = lines.dropLastWhile { it.isEmpty() }
    val doubled = body.size >= 5 && body.indices.all { i -> if (i % 2 == 0) body[i].isNotBlank() else body[i].isBlank() }
    return if (doubled) dense + if (plain.endsWith("\n")) "\n" else "" else plain
}
