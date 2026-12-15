package com.arkhins.akashic.vault

/**
 * Plain checks on saved passwords, all on the device: too weak to trust, or used on more than
 * one site. Nothing here ever leaves the vault.
 */
object PasswordHealth {
    private val common = setOf(
        "password", "123456", "12345678", "123456789", "1234567890", "qwerty", "qwertyuiop", "111111", "abc123",
        "iloveyou", "admin", "welcome", "letmein", "monkey", "dragon", "football", "baseball", "sunshine",
        "princess", "passw0rd", "password1", "000000", "1q2w3e4r", "zaq12wsx", "trustno1",
    )

    /** 0 (very weak) to 4 (strong), from length, the kinds of characters, and obvious patterns. */
    fun score(password: String): Int {
        val p = password
        if (p.isEmpty()) return 0
        if (p.lowercase() in common) return 0
        val kinds = listOf(p.any(Char::isLowerCase), p.any(Char::isUpperCase), p.any(Char::isDigit), p.any { !it.isLetterOrDigit() }).count { it }
        val distinct = p.toSet().size
        var s = when {
            p.length >= 16 -> 3
            p.length >= 12 -> 2
            p.length >= 9 -> 1
            else -> 0
        }
        if (kinds >= 3) s++
        if (kinds == 4 && p.length >= 12) s++
        // "aaaaaaaa", "abababab": few distinct characters.
        if (distinct <= p.length / 3) s -= 2
        // Runs like "1234" or "abcd".
        if (hasRun(p.lowercase(), 4)) s--
        return s.coerceIn(0, 4)
    }

    /** Weak: a score under 2. A generated password (16+ mixed characters) is never weak. */
    fun isWeak(password: String) = password.isNotEmpty() && score(password) < 2

    private fun hasRun(p: String, n: Int): Boolean {
        var up = 1; var down = 1
        for (i in 1 until p.length) {
            val d = p[i].code - p[i - 1].code
            up = if (d == 1) up + 1 else 1
            down = if (d == -1) down + 1 else 1
            if (up >= n || down >= n) return true
        }
        return false
    }

    /**
     * Ids of logins whose password is also used on another site. The same account saved under
     * two of one site's addresses doesn't count: see [Sites.reuse].
     */
    fun reused(logins: List<LoginItem>): Set<String> = Sites.reuse(logins).filterValues { it.strong }.keys
}
