package com.arkhins.akashic.otp

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Google Authenticator's "Transfer accounts" QR: `otpauth-migration://offline?data=<base64>`.
 * The data is a small protobuf (MigrationPayload); read by hand so no protobuf library is needed.
 */
object GoogleMigration {

    data class Batch(val drafts: List<OtpDraft>, val batchIndex: Int, val batchSize: Int)

    fun isMigrationUri(s: String) = s.trim().startsWith("otpauth-migration://", ignoreCase = true)

    @OptIn(ExperimentalEncodingApi::class)
    fun parse(uri: String): Batch? {
        val s = uri.trim()
        if (!isMigrationUri(s)) return null
        val q = s.indexOf('?')
        if (q < 0) return null
        val raw = OtpUri.parseQuery(s.substring(q + 1))["data"] ?: return null
        // percentDecode turns a bare '+' into a space; in base64 it was a '+'.
        val b64 = raw.replace(' ', '+')
        val bytes = runCatching { Base64.Default.decode(b64) }
            .recoverCatching { Base64.Default.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(b64) }
            .getOrNull() ?: return null
        return runCatching { readPayload(bytes) }.getOrNull()
    }

    private fun readPayload(bytes: ByteArray): Batch {
        val r = ProtoReader(bytes)
        val drafts = mutableListOf<OtpDraft>()
        var batchSize = 1
        var batchIndex = 0
        while (r.hasMore()) {
            val (field, wire) = r.tag()
            when {
                field == 1 && wire == 2 -> readOtp(r.bytes())?.let(drafts::add)
                field == 3 && wire == 0 -> batchSize = r.varint().toInt()
                field == 4 && wire == 0 -> batchIndex = r.varint().toInt()
                else -> r.skip(wire)
            }
        }
        return Batch(drafts, batchIndex, batchSize)
    }

    private fun readOtp(bytes: ByteArray): OtpDraft? {
        val r = ProtoReader(bytes)
        var secret = ByteArray(0)
        var name = ""
        var issuer = ""
        var algorithm = OtpAlgorithm.SHA1
        var digits = 6
        var type = OtpType.TOTP
        var counter = 0L
        while (r.hasMore()) {
            val (field, wire) = r.tag()
            when (field) {
                1 -> secret = r.bytes()
                2 -> name = r.bytes().decodeToString()
                3 -> issuer = r.bytes().decodeToString()
                4 -> algorithm = when (r.varint().toInt()) {
                    2 -> OtpAlgorithm.SHA256
                    3 -> OtpAlgorithm.SHA512
                    4 -> return null // MD5: no longer used, not supported
                    else -> OtpAlgorithm.SHA1
                }
                5 -> digits = if (r.varint().toInt() == 2) 8 else 6
                6 -> type = if (r.varint().toInt() == 1) OtpType.HOTP else OtpType.TOTP
                7 -> counter = r.varint()
                else -> r.skip(wire)
            }
        }
        if (secret.isEmpty()) return null
        // Google stores "Issuer:account" in the name when the issuer was part of the label.
        var account = name
        if (issuer.isNotEmpty() && name.startsWith("$issuer:")) account = name.removePrefix("$issuer:")
        else if (issuer.isEmpty() && name.contains(':')) {
            issuer = name.substringBefore(':'); account = name.substringAfter(':')
        }
        return OtpDraft(issuer.trim(), account.trim(), Base32.encode(secret), type, algorithm, digits, 30, counter)
    }

    private class ProtoReader(private val b: ByteArray) {
        private var pos = 0
        fun hasMore() = pos < b.size
        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                val byte = b[pos++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return result
                shift += 7
                require(shift < 64) { "Bad varint" }
            }
        }
        fun tag(): Pair<Int, Int> { val t = varint().toInt(); return (t ushr 3) to (t and 7) }
        fun bytes(): ByteArray {
            val len = varint().toInt()
            require(len >= 0 && pos + len <= b.size) { "Bad length" }
            return b.copyOfRange(pos, pos + len).also { pos += len }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> pos += 8
                2 -> bytes()
                5 -> pos += 4
                else -> error("Unknown wire type $wire")
            }
        }
    }
}
