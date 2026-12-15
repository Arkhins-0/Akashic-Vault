package com.arkhins.akashic.keystore

import com.arkhins.akashic.vault.KeystoreAlias

/** What reading a keystore file found. */
sealed interface KeystoreRead {
    /**
     * Opened. [needKeyPassword] lists key aliases whose key didn't open with the store password
     * or with the password given for it: the user should type that key's own password.
     */
    data class Opened(val format: String, val aliases: List<KeystoreAlias>, val needKeyPassword: List<String>) : KeystoreRead
    data object WrongPassword : KeystoreRead
    data class Unreadable(val message: String) : KeystoreRead
}

/** Reads JKS and PKCS12 keystores. JKS is read by our own code because Android has no JKS support. */
expect object KeystoreReader {
    /** [keyPasswords]: alias to that key's own password, for keys that don't use the store password. */
    fun read(bytes: ByteArray, storePassword: String, keyPasswords: Map<String, String> = emptyMap()): KeystoreRead
}

const val DAY_MS = 86_400_000L

/** How a certificate's expiry should look: fine, due within 90 days, or already past. */
enum class Expiry { OK, SOON, EXPIRED }

fun expiryOf(notAfter: Long, now: Long): Expiry = when {
    notAfter < now -> Expiry.EXPIRED
    notAfter - now < 90 * DAY_MS -> Expiry.SOON
    else -> Expiry.OK
}

/** "in 3 days", "in 4 months", "in 26 years", "2 days ago". */
fun relativeDays(at: Long, now: Long): String {
    val days = (at - now) / DAY_MS
    val n = kotlin.math.abs(days)
    val amount = when {
        n < 1 -> return "today"
        n < 60 -> plural(n, "day")
        n < 730 -> plural(n / 30, "month")
        else -> plural(n / 365, "year")
    }
    return if (days >= 0) "in $amount" else "$amount ago"
}

private fun plural(n: Long, unit: String) = if (n == 1L) "1 $unit" else "$n ${unit}s"

/** "12 Mar 2052" in UTC. */
fun formatDate(millis: Long): String {
    // Civil-from-days (Howard Hinnant), so common code needs no date library.
    val z = millis.floorDiv(DAY_MS) + 719468
    val era = z.floorDiv(146097L)
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val y = yoe + era * 400 + if (m <= 2) 1 else 0
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    return "$d ${months[(m - 1).toInt()]} $y"
}

/** "CN=Arkhins, O=Akashic, C=IN" → the CN, or the whole name when there is none. */
fun commonName(dn: String): String =
    dn.split(Regex("""(?<!\\),""")).map { it.trim() }.firstOrNull { it.startsWith("CN=", ignoreCase = true) }?.substring(3) ?: dn

/** One part of a distinguished name, spelled out: OU becomes "Organisational unit". */
class DnPart(val key: String, val label: String, val value: String)

private val DN_LABELS = mapOf(
    "CN" to "Name", "OU" to "Organisational unit", "O" to "Organisation", "L" to "City or locality",
    "ST" to "State or province", "S" to "State or province", "C" to "Country", "E" to "Email",
    "EMAILADDRESS" to "Email", "STREET" to "Street", "POSTALCODE" to "Postal code", "DC" to "Domain component",
    "UID" to "User ID", "SERIALNUMBER" to "Serial number", "T" to "Title", "TITLE" to "Title",
    "GIVENNAME" to "Given name", "SURNAME" to "Surname", "SN" to "Surname",
)

/** The parts of [dn] in order, each with a full label; countries get their name ("India (IN)"). */
fun dnParts(dn: String): List<DnPart> =
    dn.split(Regex("""(?<!\\),""")).map { it.trim() }.filter { '=' in it }.map { part ->
        val key = part.substringBefore('=').trim().uppercase()
        val raw = part.substringAfter('=').trim().replace("\\,", ",")
        val value = if (key == "C") countryName(raw)?.let { "$it ($raw)" } ?: raw else raw
        DnPart(key, "${DN_LABELS[key] ?: key} ($key)", value)
    }

/** "SHA256withRSA" → "SHA-256 with RSA". */
fun signatureName(algorithm: String): String {
    val m = Regex("""(?i)^(SHA|MD)(\d+)with(\w+)$""").find(algorithm) ?: return algorithm
    val (hash, bits, key) = m.destructured
    val h = if (hash.equals("MD", true)) "MD$bits" else "SHA-$bits"
    return "$h with ${key.uppercase()}"
}

/** "RSA 2048" → "RSA, 2048-bit"; "EC 256" → "Elliptic curve (EC), 256-bit". */
fun keyName(publicKey: String): String {
    val algo = publicKey.substringBefore(' ')
    val bits = publicKey.substringAfter(' ', "").takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
    val name = when (algo.uppercase()) {
        "EC" -> "Elliptic curve (EC)"
        "DSA" -> "DSA"
        "ED25519", "EDDSA" -> "Edwards curve ($algo)"
        else -> algo
    }
    return if (bits != null) "$name, $bits-bit" else publicKey
}

/** The English name of an ISO country code, or null when it isn't one. */
expect fun countryName(code: String): String?

/** "CN=A,O=B" → "CN=A, O=B", leaving escaped commas inside values alone. */
fun readableDn(dn: String): String = dn.replace(Regex("""(?<!\\),\s*"""), ", ")

// ---- making keys ----

/** The kinds of key the app can make. */
enum class KeyType(val label: String, val detail: String) {
    RSA_2048("RSA 2048", "Works everywhere"),
    RSA_4096("RSA 4096", "Stronger, slower to make"),
    EC_256("EC P-256", "Small and fast"),
}

/** Everything needed to make a new keystore with one self-signed key, like keytool -genkeypair. */
data class NewKeystore(
    val format: String, // "PKCS12" or "JKS"
    val alias: String,
    val storePassword: String,
    /** JKS only; PKCS12 keys use the store password. Blank means the same as the store password. */
    val keyPassword: String,
    val type: KeyType,
    val years: Int,
    val commonName: String,
    val organizationalUnit: String = "",
    val organization: String = "",
    val locality: String = "",
    val stateName: String = "",
    val country: String = "",
    /** More keys made in the same file, with the same certificate details, type and passwords. */
    val moreAliases: List<String> = emptyList(),
)

/** A keystore file with the passwords that open it. Key passwords are by alias, for keys that have their own. */
class KeystoreSource(val bytes: ByteArray, val storePassword: String, val keyPasswords: Map<String, String> = emptyMap())

/** One entry for a rebuilt file: [alias] from source number [from], written under the name [writeAs]. */
data class KeepAlias(val from: Int, val alias: String, val writeAs: String = alias)

expect object KeystoreMaker {
    /** The keystore file's bytes. Slow for RSA 4096: call off the main thread. */
    fun make(spec: NewKeystore, now: Long): ByteArray

    /**
     * A new file in [format] under [storePassword], holding the [keep] entries taken from [sources]
     * (keys and certificates unchanged) plus a fresh key for each of [newKeys]. A kept key keeps its own
     * key password in JKS; any other key uses the store password. Null if a source doesn't open or two
     * entries would share a name. Slow: call off the main thread.
     */
    fun rebuild(format: String, storePassword: String, sources: List<KeystoreSource>, keep: List<KeepAlias>, newKeys: List<NewKeystore>, now: Long): ByteArray?

    /**
     * The same keys and certificates in the other format ("JKS" or "PKCS12"), every key under the
     * store password. Null if a password is wrong. Slow for PKCS12: call off the main thread.
     */
    fun convert(bytes: ByteArray, storePassword: String, keyPasswords: Map<String, String>, to: String, now: Long): ByteArray?
}

// ---- comparing two copies of a keystore ----

/** How an alias in the vault's copy relates to the same name in another copy of the file. */
enum class KeyMatch {
    /** Same name, same certificate. */
    SAME,
    /** The same key, saved under another name in the other copy. */
    RENAMED,
    /** Only in the vault's copy. */
    ONLY_HERE,
    /** Only in the other copy. */
    ONLY_THERE,
    /** The same name holds a different key in each copy. */
    CLASH,
}

/** One row of a comparison: [here] is the vault's alias, [there] the other copy's. */
data class KeyCompare(val name: String, val here: KeystoreAlias?, val there: KeystoreAlias?, val match: KeyMatch)

private fun KeystoreAlias.print() = chain.firstOrNull()?.sha256

/**
 * Lines up two copies of a keystore by alias (names compared without case, as JKS stores them in lower
 * case) and then by certificate, so a key saved under a new name isn't counted as a new key.
 */
fun compareKeys(here: List<KeystoreAlias>, there: List<KeystoreAlias>): List<KeyCompare> {
    val rows = mutableListOf<KeyCompare>()
    val thereLeft = there.toMutableList()
    here.forEach { h ->
        val same = thereLeft.firstOrNull { it.alias.equals(h.alias, ignoreCase = true) }
        if (same != null) {
            thereLeft.remove(same)
            rows += KeyCompare(h.alias, h, same, if (same.print() != null && same.print() == h.print()) KeyMatch.SAME else KeyMatch.CLASH)
        }
    }
    here.filter { h -> rows.none { it.here === h } }.forEach { h ->
        val moved = thereLeft.firstOrNull { it.print() != null && it.print() == h.print() }
        if (moved != null) { thereLeft.remove(moved); rows += KeyCompare(h.alias, h, moved, KeyMatch.RENAMED) }
        else rows += KeyCompare(h.alias, h, null, KeyMatch.ONLY_HERE)
    }
    thereLeft.forEach { t -> rows += KeyCompare(t.alias, null, t, KeyMatch.ONLY_THERE) }
    return rows.sortedWith(compareBy({ it.match == KeyMatch.SAME || it.match == KeyMatch.RENAMED }, { it.name.lowercase() }))
}

/** What to do with one row when bringing keys in from another copy. */
enum class MergeChoice { KEEP_MINE, TAKE_THEIRS, KEEP_BOTH, LEAVE_OUT }

/** The choice each row starts with: keep everything the vault has, add what's new, and never overwrite. */
fun defaultChoice(match: KeyMatch): MergeChoice = when (match) {
    KeyMatch.ONLY_THERE -> MergeChoice.TAKE_THEIRS
    KeyMatch.CLASH -> MergeChoice.KEEP_BOTH
    else -> MergeChoice.KEEP_MINE
}

/** The choices that make sense for a row, in the order they're shown. */
fun choicesFor(match: KeyMatch): List<MergeChoice> = when (match) {
    KeyMatch.SAME, KeyMatch.RENAMED -> emptyList()
    KeyMatch.ONLY_HERE -> listOf(MergeChoice.KEEP_MINE, MergeChoice.LEAVE_OUT)
    KeyMatch.ONLY_THERE -> listOf(MergeChoice.TAKE_THEIRS, MergeChoice.LEAVE_OUT)
    KeyMatch.CLASH -> listOf(MergeChoice.KEEP_BOTH, MergeChoice.KEEP_MINE, MergeChoice.TAKE_THEIRS)
}

/** [base], or base-2, base-3… whichever no name in [taken] uses (without case). */
fun freeAlias(base: String, taken: Collection<String>): String {
    val lower = taken.map { it.lowercase() }.toSet()
    if (base.lowercase() !in lower) return base
    var n = 2
    while ("$base-$n".lowercase() in lower) n++
    return "$base-$n"
}

/**
 * The entries of the merged file: source 0 is the vault's copy, source 1 the other one. A clash kept
 * both ways gives the other copy's key a free name ending in -2.
 */
fun mergePlan(rows: List<KeyCompare>, choices: Map<String, MergeChoice>): List<KeepAlias> {
    val out = mutableListOf<KeepAlias>()
    rows.forEach { r ->
        val h = r.here
        val t = r.there
        when (choices[r.name] ?: defaultChoice(r.match)) {
            MergeChoice.KEEP_MINE -> if (h != null) out += KeepAlias(0, h.alias)
            MergeChoice.TAKE_THEIRS -> if (t != null) out += KeepAlias(1, t.alias, h?.alias ?: t.alias)
            MergeChoice.KEEP_BOTH -> { if (h != null) out += KeepAlias(0, h.alias); if (t != null) out += KeepAlias(1, t.alias, "") }
            MergeChoice.LEAVE_OUT -> {}
        }
    }
    // Names for the other copy's keys kept beside a clashing one, once every other name is known.
    val taken = out.filter { it.writeAs.isNotEmpty() }.map { it.writeAs }.toMutableList()
    return out.map { k ->
        if (k.writeAs.isNotEmpty()) k else k.copy(writeAs = freeAlias(k.alias, taken).also { taken += it })
    }
}

/** A distinguished name as keytool writes it: "CN=…, OU=…, O=…, L=…, ST=…, C=…". */
fun distinguishedName(spec: NewKeystore): String {
    fun esc(v: String): String {
        val s = v.trim().replace("\\", "\\\\").replace(Regex("([,+\"<>;=])"), "\\\\$1")
        return if (s.startsWith("#") || s.startsWith(" ")) "\\$s" else s
    }
    return listOf("CN" to spec.commonName, "OU" to spec.organizationalUnit, "O" to spec.organization,
        "L" to spec.locality, "ST" to spec.stateName, "C" to spec.country.uppercase())
        .filter { it.second.isNotBlank() }
        .joinToString(", ") { "${it.first}=${esc(it.second)}" }
        .ifEmpty { "CN=${esc(spec.alias)}" }
}

/** Base64 as people paste it: line breaks, spaces, URL-safe letters or missing padding are fine. */
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
fun decodeBase64Loose(text: String): ByteArray? {
    var s = text.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
    if (s.isEmpty() || s.any { !(it.isLetterOrDigit() || it == '+' || it == '/' || it == '=') }) return null
    s = s.trimEnd('=')
    if (s.length % 4 == 1) return null
    s += "=".repeat((4 - s.length % 4) % 4)
    return runCatching { kotlin.io.encoding.Base64.Default.decode(s) }.getOrNull()
}

/** "jks" or "p12" from the first bytes, for naming a pasted keystore. */
fun keystoreExtension(bytes: ByteArray): String =
    if (bytes.size >= 4 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xED.toByte()) "jks" else "p12"

/** "JKS" or "PKCS12" from the first bytes alone, for a keystore saved before its password is known. */
fun keystoreFormatOf(bytes: ByteArray): String = if (keystoreExtension(bytes) == "jks") "JKS" else "PKCS12"

/** Shell lines that turn a base64 secret back into the keystore file, for CI. */
fun rebuildCommands(fileName: String, secretName: String) = buildString {
    appendLine("# bash (GitHub Actions, Linux, macOS)")
    appendLine("echo \"\$$secretName\" | base64 --decode > $fileName")
    appendLine()
    appendLine("# PowerShell")
    append("[IO.File]::WriteAllBytes(\"$fileName\", [Convert]::FromBase64String(\$env:$secretName))")
}

/** "Play upload key" -> "PLAY_UPLOAD_KEY_BASE64". */
fun base64SecretName(name: String): String =
    name.uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').ifEmpty { "KEYSTORE" } + "_BASE64"

/**
 * Everything read from a keystore as JSON, for All details: each alias with its whole certificate
 * chain, every part of each name, dates, key and fingerprints. Never the passwords or the file.
 */
fun com.arkhins.akashic.vault.KeystoreItem.detailsJson(): kotlinx.serialization.json.JsonObject {
    fun dn(text: String) = kotlinx.serialization.json.buildJsonObject {
        dnParts(text).forEach { p -> put(p.label, kotlinx.serialization.json.JsonPrimitive(p.value)) }
    }
    fun cert(c: com.arkhins.akashic.vault.CertInfo) = kotlinx.serialization.json.buildJsonObject {
        put("issued_to", dn(c.subject))
        put("issued_to_dn", kotlinx.serialization.json.JsonPrimitive(readableDn(c.subject)))
        put("issued_by", if (c.issuer == c.subject) kotlinx.serialization.json.JsonPrimitive("self-signed") else dn(c.issuer))
        if (c.issuer != c.subject) put("issued_by_dn", kotlinx.serialization.json.JsonPrimitive(readableDn(c.issuer)))
        put("valid_from", kotlinx.serialization.json.JsonPrimitive(formatDate(c.notBefore)))
        put("valid_until", kotlinx.serialization.json.JsonPrimitive(formatDate(c.notAfter)))
        put("public_key", kotlinx.serialization.json.JsonPrimitive(keyName(c.publicKey)))
        put("signature_algorithm", kotlinx.serialization.json.JsonPrimitive(c.signatureAlgorithm))
        put("serial_number", kotlinx.serialization.json.JsonPrimitive(c.serial))
        put("sha1", kotlinx.serialization.json.JsonPrimitive(c.sha1))
        put("sha256", kotlinx.serialization.json.JsonPrimitive(c.sha256))
    }
    val bytes = runCatching { decodeBase64Loose(file)?.size }.getOrNull()
    return kotlinx.serialization.json.buildJsonObject {
        put("name", kotlinx.serialization.json.JsonPrimitive(name))
        put("file_name", kotlinx.serialization.json.JsonPrimitive(fileName))
        put("format", kotlinx.serialization.json.JsonPrimitive(format))
        bytes?.let { put("file_size_bytes", kotlinx.serialization.json.JsonPrimitive(it)) }
        if (use.isNotEmpty()) put("signs", kotlinx.serialization.json.JsonPrimitive(use))
        // A profile's dates are kept as milliseconds; shown here as days.
        info.forEach { (k, v) ->
            val shown = if (k == "created" || k == "expires") v.toLongOrNull()?.let(::formatDate) ?: v else v
            put(k, kotlinx.serialization.json.JsonPrimitive(shown))
        }
        if (aliases.isNotEmpty() || format == "JKS" || format == "PKCS12") put("aliases", kotlinx.serialization.json.JsonArray(aliases.map { a ->
            kotlinx.serialization.json.buildJsonObject {
                put("alias", kotlinx.serialization.json.JsonPrimitive(a.alias))
                put("entry", kotlinx.serialization.json.JsonPrimitive(if (a.isKey) "private key" else "trusted certificate"))
                put("own_key_password", kotlinx.serialization.json.JsonPrimitive(a.keyPassword.isNotEmpty()))
                put("chain", kotlinx.serialization.json.JsonArray(a.chain.map { cert(it) }))
            }
        }))
    }
}
