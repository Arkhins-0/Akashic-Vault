package com.arkhins.akashic.sync

/**
 * A token as its service lists it: the name and its dates, never the token itself. Dates come
 * as milliseconds ([createdAt]) or as the service's own text ([created], like 2026-12-10T08:00:00Z).
 */
data class TokenName(
    val service: String,
    val id: String,
    val name: String,
    val createdAt: Long = 0,
    val usedAt: Long = 0,
    val expiresAt: Long = 0,
    val created: String = "",
    val used: String = "",
    val expires: String = "",
    /** The service's own word for its state or kind, like "disabled". */
    val note: String = "",
    /** How the token's value starts and ends, where the service says: "cfat" and its last 4 letters. Enough to know a kept token by. */
    val prefix: String = "",
    val suffix: String = "",
    /** What it may do, in the service's words: "Workers R2 Storage Read". */
    val scopes: List<String> = emptyList(),
    /** Whose it is, when it isn't the person's own: the account's ID. */
    val owner: String = "",
) {
    /** Whether [value] is this token, as far as its start and end can say. False when the service gave neither. */
    fun fits(value: String): Boolean {
        val v = value.trim()
        return prefix.isNotEmpty() && suffix.isNotEmpty() && v.length > prefix.length + suffix.length && v.substringBefore('_') == prefix && v.endsWith(suffix)
    }
}
