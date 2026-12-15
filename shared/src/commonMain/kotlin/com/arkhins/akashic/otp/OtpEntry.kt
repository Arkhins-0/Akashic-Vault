package com.arkhins.akashic.otp

import kotlinx.serialization.Serializable

@Serializable
enum class OtpType { TOTP, HOTP }

@Serializable
enum class OtpAlgorithm(val label: String) { SHA1("SHA-1"), SHA256("SHA-256"), SHA512("SHA-512") }

/** One 2FA account. [secret] is the raw shared key, base32 encoded without padding. */
@Serializable
data class OtpEntry(
    val id: String,
    val issuer: String,
    val account: String,
    val secret: String,
    val type: OtpType = OtpType.TOTP,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val period: Int = 30,
    val counter: Long = 0,
    val createdAt: Long = 0,
    /** An uploaded picture shown instead of the letter tile: an [IconItem] id, "" for none. */
    val iconId: String = "",
    /** The one-time recovery codes the site gave when two-factor sign-in was turned on. */
    val backupCodes: List<BackupCode> = emptyList(),
    /** The user's own groups, like Work or Personal, for the filters on the Codes tab. */
    val tags: List<String> = emptyList(),
    /** The key this account had before a new one took its place, kept until it is forgotten so the change can be put back. */
    val previous: PreviousKey? = null,
) {
    /** Recovery codes not yet used. */
    val backupLeft: Int get() = backupCodes.count { it.usedAt == 0L }

    /** What the list shows as the main name. */
    val title: String get() = issuer.ifBlank { account.ifBlank { "Unnamed" } }

    /** Same account added twice, from two imports for example. */
    fun sameAccountAs(other: OtpEntry): Boolean =
        Base32.normalize(secret) == Base32.normalize(other.secret) &&
            issuer.equals(other.issuer, ignoreCase = true) &&
            account.equals(other.account, ignoreCase = true)
}

/** An account's key and how its codes are made, without the account: what [OtpEntry.previous] keeps. */
@Serializable
data class PreviousKey(
    val secret: String,
    val type: OtpType = OtpType.TOTP,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val period: Int = 30,
    val counter: Long = 0,
    val replacedAt: Long = 0,
)

/**
 * The account with [d]'s key in place of its own, for when the site reset two-factor sign-in and
 * gave a new QR code. Its name, picture, tags and recovery codes stay; the key it had is kept as
 * [OtpEntry.previous]. The same key again changes nothing.
 */
fun OtpEntry.withKey(d: OtpDraft, now: Long): OtpEntry {
    val key = Base32.normalize(d.secret)
    if (key == Base32.normalize(secret)) return this
    return copy(
        secret = key, type = d.type, algorithm = d.algorithm, digits = d.digits, period = d.period, counter = d.counter,
        previous = PreviousKey(secret, type, algorithm, digits, period, counter, now),
    )
}

/** The key the account had before is in use again, and the one it replaced is kept in its turn. */
fun OtpEntry.withPreviousBack(now: Long): OtpEntry {
    val p = previous ?: return this
    return copy(
        secret = p.secret, type = p.type, algorithm = p.algorithm, digits = p.digits, period = p.period, counter = p.counter,
        previous = PreviousKey(secret, type, algorithm, digits, period, counter, now),
    )
}

/** A key read for an account that already has one, waiting for the say-so to take the old one's place. */
class NewKey(val entryId: String, val draft: OtpDraft)

object NewKeys {
    /**
     * Reads [text] as one account's new key: an `otpauth://` link (what a site's QR code holds) or
     * the bare setup key, which then makes codes the way [like] does. Null when it is neither, and
     * for a transfer QR, which holds many accounts.
     */
    fun read(text: String, like: OtpEntry): OtpDraft? {
        val t = text.trim()
        OtpUri.parse(t)?.let { return it }
        if (t.contains("://") || !Base32.isValid(t) || Base32.normalize(t).length < 16) return null
        return OtpDraft(like.issuer, like.account, Base32.normalize(t), like.type, like.algorithm, like.digits, like.period)
    }
}

/** An entry before it gets an id, as read from a QR code, a file or the form. */
data class OtpDraft(
    val issuer: String,
    val account: String,
    val secret: String,
    val type: OtpType = OtpType.TOTP,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val period: Int = 30,
    val counter: Long = 0,
) {
    fun toEntry(id: String, now: Long) = OtpEntry(
        id = id,
        issuer = issuer.trim(),
        account = account.trim(),
        secret = Base32.normalize(secret),
        type = type,
        algorithm = algorithm,
        digits = digits,
        period = period,
        counter = counter,
        createdAt = now,
    )
}

/** One recovery code. [usedAt] is when it was marked used, 0 while it still works. */
@Serializable
data class BackupCode(val code: String, val usedAt: Long = 0)

object BackupCodes {
    private val numbering = Regex("""^(\(?\d{1,2}[.):]\s*|[-*\u2022]\s*)""")

    /**
     * The codes in text pasted from a site or its downloaded .txt file: one or more per line,
     * columns split by tabs or two or more spaces. Numbering ("1.", "2)") and bullets are dropped,
     * and so are sentences, like a header saying what the codes are for.
     */
    fun parse(text: String): List<String> =
        text.lineSequence()
            .flatMap { it.split(Regex("\t|\\s{2,}|[,;]")).asSequence() }
            .map { it.trim().replace(numbering, "").trim() }
            .filter { it.length in 4..40 && it.count { ch -> ch == ' ' } <= 2 && it.any(Char::isLetterOrDigit) }
            .filter { code -> code.split(' ').all { part -> part.length >= 3 } }
            // Codes have digits (or are long hyphenated runs); words like "Backup codes" don't.
            .filter { code -> code.any(Char::isDigit) || (' ' !in code && '-' in code && code.length >= 8) }
            // "1234 5678" yes, "Generated 2026-12-10" no.
            .filter { code -> ' ' !in code || code.split(' ').all { part -> part.any(Char::isDigit) } }
            .distinct()
            .toList()
}
