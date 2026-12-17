package com.arkhins.akashic.vault

import com.arkhins.akashic.otp.Base32
import com.arkhins.akashic.otp.OtpAlgorithm
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.otp.OtpUri
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random

/**
 * Logins and 2FA codes in the forms other apps import: browsers' password CSV files, Aegis's
 * plain JSON, a list of otpauth links, and Google Authenticator's transfer codes. None of these is
 * encrypted: whoever has the file or sees the code can read every secret in it.
 */
object Exports {

    // ---- passwords for a browser ----

    /** A browser that takes a password CSV file, and where its import is. */
    enum class Browser(val label: String, val file: String, val steps: String) {
        CHROME("Google Chrome", "chrome", "Chrome → Password Manager → Settings → Import passwords"),
        EDGE("Microsoft Edge", "edge", "Edge → Settings → Passwords → Import passwords → Passwords CSV file"),
        BRAVE("Brave", "brave", "Brave → Password Manager → Settings → Import passwords"),
        OPERA("Opera", "opera", "Opera → Settings → Passwords → Import"),
        FIREFOX("Mozilla Firefox", "firefox", "Firefox → Passwords → ⋯ → Import from a file"),
    }

    /** The site a login is for, as a browser wants it: a web address with https, or null for an app-only login. */
    fun webAddress(l: LoginItem): String? {
        val web = (listOf(l.url) + l.moreUrls).map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("android://", true) } ?: return null
        return if ("://" in web) web else "https://$web"
    }

    /** Logins a browser can take: one with a web address and a password. */
    fun browserLogins(logins: List<LoginItem>): List<LoginItem> = logins.filter { it.password.isNotEmpty() && webAddress(it) != null }

    fun passwordsCsv(browser: Browser, logins: List<LoginItem>): String {
        val rows = browserLogins(logins).sortedBy { it.title.lowercase() }
        return if (browser == Browser.FIREFOX) {
            // Firefox's own columns, the ones it writes in its export.
            val head = listOf("url", "username", "password", "httpRealm", "formActionOrigin", "guid", "timeCreated", "timePasswordChanged")
            (listOf(head.joinToString(",") { q(it) }) + rows.map { l ->
                val url = webAddress(l)!!
                val origin = origin(url)
                listOf(origin, l.username, l.password, "", origin, "{${uuid()}}", stamp(l.createdAt), stamp(l.updatedAt.takeIf { it > 0 } ?: l.createdAt))
                    .joinToString(",") { q(it) }
            }).joinToString("\r\n") + "\r\n"
        } else {
            // Chrome's columns: Edge, Brave and Opera read the same file.
            (listOf("name,url,username,password,note") + rows.map { l ->
                listOf(l.title, webAddress(l)!!, l.username, l.password, l.notes).joinToString(",") { q(it) }
            }).joinToString("\r\n") + "\r\n"
        }
    }

    private fun origin(url: String): String {
        val scheme = url.substringBefore("://")
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        return "$scheme://$host"
    }

    private fun stamp(ms: Long): String = if (ms > 0) ms.toString() else ""

    /** One CSV cell, quoted, with its quotes doubled. */
    private fun q(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""

    // ---- codes for an authenticator ----

    /** Where 2FA codes can go, and how they get there. */
    enum class CodeTarget(val label: String, val how: How, val steps: String) {
        GOOGLE("Google Authenticator", How.GOOGLE_QR, "Google Authenticator → ⋯ → Transfer accounts → Import accounts → scan each code"),
        MICROSOFT("Microsoft Authenticator", How.EACH_QR, "Microsoft Authenticator → + → Other account → scan each code"),
        AEGIS("Aegis", How.AEGIS_FILE, "Aegis → Settings → Import & Export → Import from file → Aegis"),
        TWOFAS("2FAS", How.AEGIS_FILE, "2FAS → Settings → Import → Aegis"),
        ENTE("Ente Auth", How.TEXT_FILE, "Ente Auth → Settings → Data → Import codes → Plain text"),
        BITWARDEN("Bitwarden Authenticator", How.AEGIS_FILE, "Bitwarden Authenticator → Settings → Import → Aegis"),
        OTHER("Any other app", How.TEXT_FILE, "In the app, import otpauth links or a plain text file"),
    }

    enum class How { GOOGLE_QR, EACH_QR, AEGIS_FILE, TEXT_FILE }

    /** Codes Google Authenticator can hold: a 30-second or counter code of 6 or 8 digits. */
    fun googleCan(e: OtpEntry): Boolean = (e.digits == 6 || e.digits == 8) && (e.type == OtpType.HOTP || e.period == 30)

    /** Codes Microsoft Authenticator can hold: a 30-second code of 6 or 8 digits. */
    fun microsoftCan(e: OtpEntry): Boolean = e.type == OtpType.TOTP && e.period == 30 && (e.digits == 6 || e.digits == 8)

    fun fits(target: CodeTarget, e: OtpEntry): Boolean = when (target) {
        CodeTarget.GOOGLE -> googleCan(e)
        CodeTarget.MICROSOFT -> microsoftCan(e)
        else -> true
    }

    /** One otpauth link per line: what most authenticators import as plain text. */
    fun otpauthList(entries: List<OtpEntry>): String = entries.joinToString("\n") { OtpUri.build(it) } + "\n"

    /** Aegis's own unencrypted export, which Aegis, 2FAS and Bitwarden Authenticator read. */
    fun aegisJson(entries: List<OtpEntry>): String {
        val list = entries.joinToString(",\n") { e ->
            val info = buildString {
                append("{\"secret\": ").append(j(e.secret)).append(", \"algo\": ").append(j(e.algorithm.name)).append(", \"digits\": ").append(e.digits)
                if (e.type == OtpType.HOTP) append(", \"counter\": ").append(e.counter) else append(", \"period\": ").append(e.period)
                append('}')
            }
            "      {\"type\": ${j(e.type.name.lowercase())}, \"uuid\": ${j(uuid())}, \"name\": ${j(e.account)}, \"issuer\": ${j(e.issuer)}, " +
                "\"group\": null, \"note\": \"\", \"favorite\": false, \"icon\": null, \"info\": $info}"
        }
        return "{\n  \"version\": 1,\n  \"header\": {\"slots\": null, \"params\": null},\n  \"db\": {\n    \"version\": 2,\n    \"entries\": [\n$list\n    ]\n  }\n}\n"
    }

    /** A JSON string. */
    private fun j(s: String): String = buildString {
        append('"')
        s.forEach { c ->
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c == '\n' -> append("\\n")
                c == '\r' -> append("\\r")
                c == '\t' -> append("\\t")
                c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> append(c)
            }
        }
        append('"')
    }

    /**
     * Google Authenticator's transfer codes: `otpauth-migration://offline?data=…`, [perCode]
     * accounts in each, numbered so it knows when it has them all.
     */
    @OptIn(ExperimentalEncodingApi::class)
    fun googleTransfer(entries: List<OtpEntry>, perCode: Int = 8): List<String> {
        val fit = entries.filter(::googleCan)
        if (fit.isEmpty()) return emptyList()
        val batches = fit.chunked(perCode)
        val batchId = Random.nextInt(1, Int.MAX_VALUE)
        return batches.mapIndexed { i, batch ->
            val payload = Proto()
            batch.forEach { e -> payload.bytes(1, otpParameters(e)) }
            payload.varint(2, 1)
            payload.varint(3, batches.size.toLong())
            payload.varint(4, i.toLong())
            payload.varint(5, batchId.toLong())
            "otpauth-migration://offline?data=" + percent(Base64.Default.encode(payload.out()))
        }
    }

    private fun otpParameters(e: OtpEntry): ByteArray {
        val p = Proto()
        p.bytes(1, Base32.decode(e.secret))
        p.bytes(2, (if (e.issuer.isNotBlank()) "${e.issuer}:${e.account}" else e.account).encodeToByteArray())
        p.bytes(3, e.issuer.encodeToByteArray())
        p.varint(4, when (e.algorithm) { OtpAlgorithm.SHA1 -> 1; OtpAlgorithm.SHA256 -> 2; OtpAlgorithm.SHA512 -> 3 })
        p.varint(5, if (e.digits == 8) 2 else 1)
        p.varint(6, if (e.type == OtpType.HOTP) 1 else 2)
        if (e.type == OtpType.HOTP) p.varint(7, e.counter)
        return p.out()
    }

    private fun percent(s: String): String = buildString {
        s.forEach { c -> if (c.isLetterOrDigit() || c == '-' || c == '.' || c == '_' || c == '~') append(c) else append('%').append(c.code.toString(16).uppercase().padStart(2, '0')) }
    }

    /** Just enough protobuf to write: varints and length-delimited fields. */
    private class Proto {
        private val buf = ArrayList<Byte>()
        private fun raw(v: Long) {
            var x = v
            while (true) {
                if (x and 0x7FL.inv() == 0L) { buf.add(x.toByte()); return }
                buf.add(((x and 0x7F) or 0x80).toByte()); x = x ushr 7
            }
        }
        fun varint(field: Int, v: Long) { raw((field shl 3).toLong()); raw(v) }
        fun bytes(field: Int, b: ByteArray) { raw(((field shl 3) or 2).toLong()); raw(b.size.toLong()); b.forEach { buf.add(it) } }
        fun out(): ByteArray = buf.toByteArray()
    }

    private fun uuid(): String {
        val b = Random.nextBytes(16)
        b[6] = ((b[6].toInt() and 0x0F) or 0x40).toByte()
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte()
        val h = b.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        return "${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}"
    }
}
