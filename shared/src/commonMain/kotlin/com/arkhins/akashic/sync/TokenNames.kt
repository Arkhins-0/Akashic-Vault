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
)
