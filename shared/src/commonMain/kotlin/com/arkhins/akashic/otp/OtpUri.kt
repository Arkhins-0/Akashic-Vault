package com.arkhins.akashic.otp

/** `otpauth://totp/Issuer:account?secret=...&issuer=...` (the Google key-URI format). */
object OtpUri {

    fun parse(uri: String): OtpDraft? {
        val s = uri.trim()
        if (!s.startsWith("otpauth://", ignoreCase = true)) return null
        val rest = s.substring("otpauth://".length)
        val slash = rest.indexOf('/')
        if (slash < 0) return null
        val type = when (rest.substring(0, slash).lowercase()) {
            "totp" -> OtpType.TOTP
            "hotp" -> OtpType.HOTP
            else -> return null
        }
        val q = rest.indexOf('?', slash)
        val label = percentDecode(if (q < 0) rest.substring(slash + 1) else rest.substring(slash + 1, q))
        val params = if (q < 0) emptyMap() else parseQuery(rest.substring(q + 1))

        val secret = params["secret"]?.let(Base32::normalize) ?: return null
        if (!Base32.isValid(secret)) return null

        val colon = label.indexOf(':')
        val labelIssuer = if (colon >= 0) label.substring(0, colon).trim() else ""
        val account = (if (colon >= 0) label.substring(colon + 1) else label).trim()
        val issuer = params["issuer"]?.trim()?.takeIf { it.isNotEmpty() } ?: labelIssuer

        val algorithm = when (params["algorithm"]?.uppercase()?.replace("-", "")) {
            "SHA256" -> OtpAlgorithm.SHA256
            "SHA512" -> OtpAlgorithm.SHA512
            else -> OtpAlgorithm.SHA1
        }
        val digits = params["digits"]?.toIntOrNull()?.takeIf { it in 6..9 } ?: 6
        val period = params["period"]?.toIntOrNull()?.takeIf { it in 1..3600 } ?: 30
        val counter = params["counter"]?.toLongOrNull() ?: 0L
        return OtpDraft(issuer, account, secret, type, algorithm, digits, period, counter)
    }

    fun build(e: OtpEntry): String {
        val label = if (e.issuer.isNotBlank()) "${encode(e.issuer)}:${encode(e.account)}" else encode(e.account)
        val sb = StringBuilder("otpauth://")
            .append(e.type.name.lowercase()).append('/').append(label)
            .append("?secret=").append(e.secret)
        if (e.issuer.isNotBlank()) sb.append("&issuer=").append(encode(e.issuer))
        if (e.algorithm != OtpAlgorithm.SHA1) sb.append("&algorithm=").append(e.algorithm.name)
        if (e.digits != 6) sb.append("&digits=").append(e.digits)
        if (e.type == OtpType.TOTP && e.period != 30) sb.append("&period=").append(e.period)
        if (e.type == OtpType.HOTP) sb.append("&counter=").append(e.counter)
        return sb.toString()
    }

    internal fun parseQuery(query: String): Map<String, String> =
        query.split('&').filter { it.isNotEmpty() }.associate { part ->
            val eq = part.indexOf('=')
            if (eq < 0) part.lowercase() to ""
            else part.substring(0, eq).lowercase() to percentDecode(part.substring(eq + 1))
        }

    internal fun percentDecode(s: String): String {
        val bytes = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '%' && i + 2 < s.length && s.substring(i + 1, i + 3).toIntOrNull(16) != null -> {
                    bytes.add(s.substring(i + 1, i + 3).toInt(16).toByte()); i += 3; continue
                }
                c == '+' -> bytes.add(' '.code.toByte())
                else -> c.toString().encodeToByteArray().forEach(bytes::add)
            }
            i++
        }
        return bytes.toByteArray().decodeToString()
    }

    private fun encode(s: String): String {
        val sb = StringBuilder()
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 0xFF)
            val ch = c.toChar()
            if (ch.isLetterOrDigit() && c < 128 || ch in "-._~@") sb.append(ch)
            else sb.append('%').append(c.toString(16).uppercase().padStart(2, '0'))
        }
        return sb.toString()
    }
}
