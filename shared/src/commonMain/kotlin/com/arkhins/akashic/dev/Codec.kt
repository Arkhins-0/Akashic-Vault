package com.arkhins.akashic.dev

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** The ways a value can be written, for the Encode and decode page. */
enum class CodecKind(val label: String, val canEncode: Boolean = true) {
    BASE64("Base64"),
    BASE64_URL("Base64 URL"),
    HEX("Hex"),
    URL("URL"),
    JWT("JWT", canEncode = false),
    HTML("HTML"),
    UNICODE("Unicode"),
    BINARY("Binary");

    companion object {
        fun of(name: String): CodecKind? = entries.firstOrNull { it.name == name }
    }
}

/**
 * What a conversion gave: [text] to show and copy, or [error] in plain words. [note] says something
 * about the result ("Not text: 1,204 bytes, shown as hex").
 */
data class CodecResult(val text: String? = null, val error: String? = null, val note: String? = null) {
    val ok get() = text != null
}

@OptIn(ExperimentalEncodingApi::class)
object Codec {
    private val pretty = Json { prettyPrint = true }

    fun encode(kind: CodecKind, input: String): CodecResult {
        if (input.isEmpty()) return CodecResult()
        val bytes = input.encodeToByteArray()
        return when (kind) {
            CodecKind.BASE64 -> CodecResult(Base64.Default.encode(bytes))
            CodecKind.BASE64_URL -> CodecResult(Base64.UrlSafe.encode(bytes).trimEnd('='))
            CodecKind.HEX -> CodecResult(hex(bytes))
            CodecKind.URL -> CodecResult(urlEncode(bytes))
            CodecKind.JWT -> CodecResult(error = "A JWT is signed, so it can only be decoded here")
            CodecKind.HTML -> CodecResult(htmlEncode(input))
            CodecKind.UNICODE -> CodecResult(unicodeEncode(input))
            CodecKind.BINARY -> CodecResult(bytes.joinToString(" ") { (it.toInt() and 0xFF).toString(2).padStart(8, '0') })
        }
    }

    fun decode(kind: CodecKind, input: String): CodecResult {
        val v = input.trim()
        if (v.isEmpty()) return CodecResult()
        return when (kind) {
            CodecKind.BASE64, CodecKind.BASE64_URL -> base64(v)?.let { bytesResult(it) } ?: CodecResult(error = "Not valid ${kind.label}")
            CodecKind.HEX -> unhex(v)?.let { bytesResult(it, fromHex = true) } ?: CodecResult(error = "Not valid hex")
            CodecKind.URL -> urlDecode(input)?.let { CodecResult(it) } ?: CodecResult(error = "A % isn't followed by two hex digits")
            CodecKind.JWT -> jwt(v)
            CodecKind.HTML -> CodecResult(htmlDecode(input))
            CodecKind.UNICODE -> CodecResult(unicodeDecode(input))
            CodecKind.BINARY -> unbinary(v)?.let { bytesResult(it) } ?: CodecResult(error = "Only 0s and 1s, in groups of 8")
        }
    }

    /** The kind [input] most likely is, for decoding; null when it looks like plain text. */
    fun detect(input: String): CodecKind? {
        val v = input.trim()
        if (v.isEmpty()) return null
        val parts = v.split('.')
        if (parts.size == 3 && v.startsWith("eyJ") && parts.take(2).all { p -> p.isNotEmpty() && p.all { it.isLetterOrDigit() || it == '-' || it == '_' } }) return CodecKind.JWT
        if (Regex("%[0-9A-Fa-f]{2}").containsMatchIn(v)) return CodecKind.URL
        if (Regex("\\\\u[0-9A-Fa-f]{4}|\\\\u\\{[0-9A-Fa-f]+\\}").containsMatchIn(v)) return CodecKind.UNICODE
        if (Regex("&(#\\d+|#x[0-9A-Fa-f]+|[a-zA-Z]+);").containsMatchIn(v)) return CodecKind.HTML
        val compact = v.filterNot { it.isWhitespace() }
        if (compact.length >= 8 && compact.length % 8 == 0 && compact.all { it == '0' || it == '1' }) return CodecKind.BINARY
        val hexy = compact.removePrefix("0x").replace(":", "")
        if (hexy.length >= 2 && hexy.length % 2 == 0 && hexy.all { it in HEX_DIGITS || it in "ABCDEF" }) return CodecKind.HEX
        // Plain words are often valid base64 too ("test"), so short ones count only when they decode to text.
        val bytes = if (compact.length >= 4 && compact.all { it.isLetterOrDigit() || it in "+/=-_" }) base64(compact) else null
        if (bytes != null && (compact.length >= 24 || (textOrNull(bytes)?.let { t -> t.isNotBlank() && t.count { it.isLetterOrDigit() || it == ' ' } * 10 >= t.length * 7 } == true))) {
            return if (compact.any { it == '-' || it == '_' }) CodecKind.BASE64_URL else CodecKind.BASE64
        }
        return null
    }

    // ---- pieces ----

    private const val HEX_DIGITS = "0123456789abcdef"

    fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        bytes.forEach { val b = it.toInt() and 0xFF; append(HEX_DIGITS[b shr 4]); append(HEX_DIGITS[b and 15]) }
    }

    private fun unhex(text: String): ByteArray? {
        val s = text.filterNot { it.isWhitespace() || it == ':' || it == '-' }.removePrefix("0x").removePrefix("0X").lowercase()
        if (s.isEmpty() || s.length % 2 != 0 || s.any { it !in HEX_DIGITS }) return null
        return ByteArray(s.length / 2) { i -> ((HEX_DIGITS.indexOf(s[i * 2]) shl 4) or HEX_DIGITS.indexOf(s[i * 2 + 1])).toByte() }
    }

    /** Standard or URL-safe base64, with or without padding and line breaks. */
    private fun base64(text: String): ByteArray? {
        var s = text.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
        if (s.isEmpty() || s.any { !(it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=') }) return null
        s = s.trimEnd('=')
        if ('=' in s || s.length % 4 == 1) return null
        s += "=".repeat((4 - s.length % 4) % 4)
        return runCatching { Base64.Default.decode(s) }.getOrNull()
    }

    private fun unbinary(text: String): ByteArray? {
        val s = text.filterNot { it.isWhitespace() }
        if (s.isEmpty() || s.length % 8 != 0 || s.any { it != '0' && it != '1' }) return null
        return ByteArray(s.length / 8) { i -> s.substring(i * 8, i * 8 + 8).toInt(2).toByte() }
    }

    /**
     * Bytes as text when they are text. Otherwise they are raw bytes (a key, a secret or a hash), not
     * something encoded: shown as hex, or as base64 when the hex was what came in, with what their
     * length suggests.
     */
    private fun bytesResult(bytes: ByteArray, fromHex: Boolean = false): CodecResult {
        textOrNull(bytes)?.let { return CodecResult(it) }
        val what = rawGuess(bytes.size)?.let { ": $it" } ?: ""
        return if (fromHex) CodecResult(Base64.Default.encode(bytes), note = "Not encoded text. ${bytes.size} raw bytes$what. Shown as base64.")
        else CodecResult(hex(bytes), note = "Not encoded text. ${bytes.size} raw bytes$what. Shown as hex.")
    }

    /** What raw bytes of [n] usually are: a hash or a key of that size. */
    fun rawGuess(n: Int): String? = when (n) {
        16 -> "likely an MD5 hash, a UUID or a 128-bit key"
        20 -> "likely a SHA-1 hash (a Git commit's is this)"
        28 -> "likely a SHA-224 hash"
        32 -> "likely a SHA-256 hash or a 256-bit key"
        48 -> "likely a SHA-384 hash"
        64 -> "likely a SHA-512 hash or a 512-bit secret key"
        else -> null
    }

    /** UTF-8 text, or null when the bytes are binary (bad UTF-8, or control characters that aren't line breaks or tabs). */
    fun textOrNull(bytes: ByteArray): String? {
        val text = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return null
        return text.takeIf { t -> t.none { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' } }
    }

    private fun urlEncode(bytes: ByteArray): String = buildString {
        bytes.forEach { b ->
            val c = (b.toInt() and 0xFF).toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c in "-_.~") append(c)
            else { val v = b.toInt() and 0xFF; append('%'); append(HEX_DIGITS[v shr 4].uppercaseChar()); append(HEX_DIGITS[v and 15].uppercaseChar()) }
        }
    }

    /** Percent-decoding; a + is a space, as in a form or a query. Null when a % is broken. */
    private fun urlDecode(text: String): String? {
        val out = mutableListOf<Byte>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '%' -> {
                    if (i + 2 >= text.length) return null
                    val h = text.substring(i + 1, i + 3).lowercase()
                    if (h.any { it !in HEX_DIGITS }) return null
                    out += ((HEX_DIGITS.indexOf(h[0]) shl 4) or HEX_DIGITS.indexOf(h[1])).toByte(); i += 3
                }
                c == '+' -> { out += ' '.code.toByte(); i++ }
                else -> { c.toString().encodeToByteArray().forEach { out += it }; i++ }
            }
        }
        return out.toByteArray().decodeToString()
    }

    private fun htmlEncode(text: String): String = buildString {
        text.forEach { c ->
            when (c) {
                '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;")
                '"' -> append("&quot;"); '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "copy" to "©", "reg" to "®", "trade" to "™", "hellip" to "…", "mdash" to "—", "ndash" to "–",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”", "euro" to "€", "pound" to "£", "rupee" to "₹",
    )

    private fun htmlDecode(text: String): String =
        Regex("&(#[0-9]+|#[xX][0-9A-Fa-f]+|[a-zA-Z]+);").replace(text) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)?.let { codePoint(it) }
                e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { codePoint(it) }
                else -> NAMED[e]
            } ?: m.value
        }

    private fun unicodeEncode(text: String): String = buildString {
        text.forEach { c -> if (c.code in 0x20..0x7E) append(c) else append("\\u").append(c.code.toString(16).padStart(4, '0')) }
    }

    private fun unicodeDecode(text: String): String =
        Regex("\\\\u\\{([0-9A-Fa-f]{1,6})\\}|\\\\u([0-9A-Fa-f]{4})|\\\\x([0-9A-Fa-f]{2})").replace(text) { m ->
            val hex = m.groupValues.drop(1).first { it.isNotEmpty() }
            hex.toIntOrNull(16)?.let { codePoint(it) } ?: m.value
        }

    private fun codePoint(cp: Int): String? = when {
        cp < 0 || cp > 0x10FFFF -> null
        cp < 0x10000 -> cp.toChar().toString()
        else -> { val v = cp - 0x10000; charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString() }
    }

    /** A JWT's header and payload, set out as JSON. The signature can't be checked without the key. */
    private fun jwt(text: String): CodecResult {
        val parts = text.split('.')
        if (parts.size !in 2..3) return CodecResult(error = "A JWT has three parts with dots between them")
        fun part(p: String): String? = base64(p)?.let { textOrNull(it) }?.let { s ->
            runCatching { pretty.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(s)) }.getOrNull()
        }
        val header = part(parts[0]) ?: return CodecResult(error = "The header isn't base64 JSON")
        val payload = part(parts[1]) ?: return CodecResult(error = "The payload isn't base64 JSON")
        val signed = parts.size == 3 && parts[2].isNotEmpty()
        return CodecResult("$header\n\n$payload", note = if (signed) "Header, then payload. The signature isn't checked." else "Header, then payload. Not signed.")
    }
}

/** One conversion kept in the page's history. */
@Serializable
data class CodecEntry(
    val id: String,
    /** A [CodecKind] name. */
    val kind: String,
    val encode: Boolean,
    val input: String,
    val output: String,
    val at: Long,
)

/** The history list: newest first, at most [MAX], and one entry per conversion while it's being typed. */
object CodecLog {
    const val MAX = 60
    /** Longer values are kept cut at this length, so the history stays small. */
    const val KEEP_CHARS = 20_000

    fun record(list: List<CodecEntry>, entry: CodecEntry): List<CodecEntry> {
        val e = entry.copy(input = entry.input.take(KEEP_CHARS), output = entry.output.take(KEEP_CHARS))
        val last = list.firstOrNull()
        // Still typing the same thing: the newest entry grows instead of a new one each pause.
        val typing = last != null && last.kind == e.kind && last.encode == e.encode && e.at - last.at < 90_000 &&
            (e.input.startsWith(last.input) || last.input.startsWith(e.input))
        val rest = (if (typing) list.drop(1) else list).filterNot { it.kind == e.kind && it.encode == e.encode && it.input == e.input }
        return (listOf(if (typing) e.copy(id = last!!.id) else e) + rest).take(MAX)
    }
}
