package com.arkhins.akashic.sync

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * What Cloudflare said about a kept token, as its page shows it: its name there, whether it works,
 * when it ends, what it may do and how much it reaches. Never the token's value.
 */
data class CfTokenSaid(
    val id: String,
    val name: String,
    val status: String,
    val expires: String,
    val issued: String,
    val used: String,
    val scopes: List<String>,
    /** "R2 bucket" to 2, "Worker" to 1: each part of Cloudflare the token could read, with how many it found. */
    val reach: List<Pair<String, Int>>,
    val account: String,
    val checkedAt: String,
) {
    /** False once Cloudflare calls it disabled or expired. */
    val active: Boolean get() = status.isBlank() || status == "active"

    /** "1 account · 2 domains · 3 Workers": only the parts that hold something. */
    val reachLine: String get() = reach.filter { it.second > 0 }.joinToString(" · ") { (what, n) -> "$n $what" + if (n == 1) "" else "s" }
}

/** Keeps what Cloudflare said about a token with the token, as JSON under "cloudflare", and reads it back. */
object CloudflareTokens {
    const val KEY = "cloudflare"
    private val ACCOUNT_IN_ENDPOINT = Regex("""https?://([0-9a-f]{32})\.""", RegexOption.IGNORE_CASE)
    private val ACCOUNT = Regex("""[0-9a-f]{32}""", RegexOption.IGNORE_CASE)

    fun note(t: TokenName, reach: Map<String, Int>, checkedAt: String): JsonObject = buildJsonObject {
        putJsonObject(KEY) {
            put("id", t.id)
            if (t.name.isNotBlank()) put("name", t.name)
            put("status", t.note.ifBlank { "active" })
            if (t.expires.isNotBlank()) put("expires_on", t.expires)
            if (t.created.isNotBlank()) put("issued_on", t.created)
            if (t.used.isNotBlank()) put("last_used_on", t.used)
            if (t.owner.isNotBlank()) put("account_id", t.owner)
            if (t.scopes.isNotEmpty()) putJsonArray("permissions") { t.scopes.forEach { add(it) } }
            if (reach.isNotEmpty()) putJsonObject("reaches") { reach.forEach { (what, n) -> put(what, n) } }
            put("checked_at", checkedAt)
        }
    }

    fun read(details: JsonObject): CfTokenSaid? {
        val o = details[KEY] as? JsonObject ?: return null
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return CfTokenSaid(
            s("id"), s("name"), s("status"), s("expires_on"), s("issued_on"), s("last_used_on"),
            (o["permissions"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            (o["reaches"] as? JsonObject).orEmpty().mapNotNull { (what, n) -> (n as? JsonPrimitive)?.intOrNull?.let { what to it } },
            s("account_id"), s("checked_at"),
        )
    }

    /** The account a token is asked through: the one at the start of its R2 endpoint, else the Account ID kept with it. */
    fun accountOf(keyId: String, endpoint: String): String =
        ACCOUNT_IN_ENDPOINT.find(endpoint.trim())?.groupValues?.get(1)?.lowercase() ?: keyId.trim().takeIf { ACCOUNT.matches(it) }.orEmpty()

    /** UTC midnight of the day a token ends ("2027-06-01T00:00:00Z"); 0 when it has no end. */
    fun endOf(expires: String): Long = com.arkhins.akashic.dev.parseIsoDate(expires.take(10)) ?: 0L
}
