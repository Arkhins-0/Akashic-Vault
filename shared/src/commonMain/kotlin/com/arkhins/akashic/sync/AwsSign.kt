package com.arkhins.akashic.sync

import com.arkhins.akashic.otp.OtpAlgorithm
import com.arkhins.akashic.platform.hmac

/**
 * An AWS access key: the ID that names it, its secret, and for a temporary key the session token that
 * goes with it. A long-term key's ID starts with AKIA, a temporary one's with ASIA.
 */
data class AwsKey(val id: String, val secret: String, val session: String = "") {
    val temporary: Boolean get() = id.startsWith("ASIA") || session.isNotEmpty()

    /** Kept as one text with the ID last, so a list that shows how a key ends shows the end of the ID, never of the secret. */
    fun pack(): String = "$secret\n$session\n$id"

    companion object {
        fun unpack(text: String): AwsKey? {
            val p = text.split('\n')
            return if (p.size == 3 && p[0].isNotEmpty() && p[2].isNotEmpty()) AwsKey(p[2], p[0], p[1]) else null
        }
    }
}

/** What was found in something pasted: the key, and the Region when it was there too. */
class AwsPaste(val key: AwsKey, val region: String) {
    companion object {
        private val ID = Regex("(?<![A-Z0-9])(AKIA|ASIA)[A-Z0-9]{16}(?![A-Z0-9])")
        // Any name with "secret" in it: aws_secret_access_key, SecretAccessKey, SECRET, "Secret access key".
        private val NAMED_SECRET = Regex("(?i)[a-z_ ]*secret[a-z_ ]*\"?\\s*[=:]\\s*\"?([A-Za-z0-9/+=]{40})(?![A-Za-z0-9/+=])")
        private val NAMED_SESSION = Regex("(?i)(?:aws_session_token|session_?token|sessiontoken)\"?\\s*[=:]\\s*\"?([A-Za-z0-9/+=]{80,})")
        private val FORTY = Regex("(?<![A-Za-z0-9/+=])[A-Za-z0-9/+=]{40}(?![A-Za-z0-9/+=])")
        private val LONG = Regex("(?<![A-Za-z0-9/+=])[A-Za-z0-9/+=]{100,}(?![A-Za-z0-9/+=])")
        val REGION = Regex("(?<![a-z0-9-])(?:us|eu|ap|sa|ca|me|af|il|mx|cn)-(?:gov-)?[a-z]+-[1-9](?![a-z0-9-])")

        /**
         * Reads a key out of what was pasted, however it came: the two values on their own, the lines of a
         * credentials file, the CSV the console downloads, or the JSON the CLI prints. Null when the ID or
         * the secret isn't there.
         */
        fun read(raw: String): AwsPaste? {
            val id = ID.find(raw)?.value ?: return null
            val secret = NAMED_SECRET.find(raw)?.groupValues?.get(1) ?: FORTY.findAll(raw).map { it.value }.firstOrNull { it != id } ?: return null
            val session = NAMED_SESSION.find(raw)?.groupValues?.get(1) ?: LONG.find(raw)?.value.orEmpty()
            // A Region is looked for outside the long values, where a run of letters could look like one.
            val rest = raw.replace(secret, " ").let { if (session.isEmpty()) it else it.replace(session, " ") }
            return AwsPaste(AwsKey(id, secret, session), REGION.find(rest)?.value.orEmpty())
        }
    }
}

/**
 * AWS Signature Version 4: every request to AWS carries a signature made from the request and the
 * secret access key, so the secret itself never travels. Written from AWS's own description, and
 * checked against the examples AWS publishes.
 */
object AwsSign {
    private const val ALGORITHM = "AWS4-HMAC-SHA256"
    const val EMPTY_HASH = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

    private val K: IntArray = (
        "428a2f98 71374491 b5c0fbcf e9b5dba5 3956c25b 59f111f1 923f82a4 ab1c5ed5 d807aa98 12835b01 243185be 550c7dc3 72be5d74 80deb1fe 9bdc06a7 c19bf174 " +
            "e49b69c1 efbe4786 0fc19dc6 240ca1cc 2de92c6f 4a7484aa 5cb0a9dc 76f988da 983e5152 a831c66d b00327c8 bf597fc7 c6e00bf3 d5a79147 06ca6351 14292967 " +
            "27b70a85 2e1b2138 4d2c6dfc 53380d13 650a7354 766a0abb 81c2c92e 92722c85 a2bfe8a1 a81a664b c24b8b70 c76c51a3 d192e819 d6990624 f40e3585 106aa070 " +
            "19a4c116 1e376c08 2748774c 34b0bcb5 391c0cb3 4ed8aa4a 5b9cca4f 682e6ff3 748f82ee 78a5636f 84c87814 8cc70208 90befffa a4506ceb bef9a3f7 c67178f2"
        ).split(' ').map { it.toLong(16).toInt() }.toIntArray()

    /** SHA-256 of [data]. */
    fun sha256(data: ByteArray): ByteArray {
        val h = intArrayOf(0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6, 0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19)
        val bits = data.size.toLong() * 8
        val padded = ByteArray(((data.size + 8) / 64 + 1) * 64)
        data.copyInto(padded)
        padded[data.size] = 0x80.toByte()
        for (i in 0 until 8) padded[padded.size - 1 - i] = (bits ushr (8 * i)).toByte()
        val w = IntArray(64)
        for (block in 0 until padded.size / 64) {
            for (i in 0 until 16) {
                val o = block * 64 + i * 4
                w[i] = ((padded[o].toInt() and 0xFF) shl 24) or ((padded[o + 1].toInt() and 0xFF) shl 16) or ((padded[o + 2].toInt() and 0xFF) shl 8) or (padded[o + 3].toInt() and 0xFF)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]; var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (i in 0 until 64) {
                val t1 = hh + (e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)) + ((e and f) xor (e.inv() and g)) + K[i] + w[i]
                val t2 = (a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)) + ((a and b) xor (a and c) xor (b and c))
                hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh
        }
        return ByteArray(32) { i -> (h[i / 4] ushr (24 - 8 * (i % 4))).toByte() }
    }

    fun hex(b: ByteArray): String = buildString(b.size * 2) { b.forEach { v -> append("0123456789abcdef"[(v.toInt() shr 4) and 0xF]); append("0123456789abcdef"[v.toInt() and 0xF]) } }

    private fun mac(key: ByteArray, text: String): ByteArray = hmac(OtpAlgorithm.SHA256, key, text.encodeToByteArray())

    /** AWS's own URI encoding: every byte but letters, digits, "-", ".", "_" and "~", with capital hex. */
    fun enc(s: String, slash: Boolean = true): String = buildString {
        s.encodeToByteArray().forEach { v ->
            val c = (v.toInt() and 0xFF).toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '~' || (c == '/' && !slash)) append(c)
            else { append('%'); append("0123456789ABCDEF"[(v.toInt() shr 4) and 0xF]); append("0123456789ABCDEF"[v.toInt() and 0xF]) }
        }
    }

    /** A path as it is sent: each part encoded, the slashes kept. */
    fun path(raw: String): String = enc(raw.ifEmpty { "/" }, slash = false)

    /** The query as it is sent and signed: names and values encoded, sorted by name. */
    fun query(params: List<Pair<String, String>>): String =
        params.map { enc(it.first) to enc(it.second) }.sortedWith(compareBy({ it.first }, { it.second })).joinToString("&") { "${it.first}=${it.second}" }

    /** "20130524T000000Z" for a time in milliseconds since 1970, in UTC. */
    fun amzDate(millis: Long): String {
        val s = millis.floorDiv(1000L)
        val days = s.floorDiv(86400L)
        val rem = s.mod(86400L).toInt()
        val z = days + 719468
        val era = z.floorDiv(146097L)
        val doe = (z - era * 146097).toInt()
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400 + if (m <= 2) 1 else 0
        fun two(n: Int) = n.toString().padStart(2, '0')
        return y.toString().padStart(4, '0') + two(m) + two(d) + "T" + two(rem / 3600) + two(rem / 60 % 60) + two(rem % 60) + "Z"
    }

    private fun signingKey(secret: String, day: String, region: String, service: String): ByteArray =
        mac(mac(mac(mac(("AWS4$secret").encodeToByteArray(), day), region), service), "aws4_request")

    private fun signature(key: AwsKey, canonical: String, amzDate: String, region: String, service: String): String {
        val day = amzDate.take(8)
        val toSign = "$ALGORITHM\n$amzDate\n$day/$region/$service/aws4_request\n${hex(sha256(canonical.encodeToByteArray()))}"
        return hex(mac(signingKey(key.secret, day, region, service), toSign))
    }

    /** S3 signs the path as it is sent; every other service signs it encoded once more. */
    private fun canonicalPath(sent: String, service: String): String = if (service == "s3") sent else sent.split('/').joinToString("/") { enc(it) }

    /**
     * The headers that sign a request: Authorization, the date, the hash of the body and, for a temporary
     * key, its session token, with [extra] (the ones the request needs anyway) beside them. [path] and
     * [query] are as they are sent (see [path] and [query]). The host and the x-amz- headers are signed, and Range.
     */
    fun headers(
        key: AwsKey, method: String, host: String, path: String, query: String, body: String, region: String, service: String, amzDate: String,
        extra: Map<String, String> = emptyMap(),
        /** The hash of a body sent as bytes, worked out by the caller; [body] is then "". */
        bodyHash: String? = null,
    ): Map<String, String> {
        val hash = bodyHash ?: if (body.isEmpty()) EMPTY_HASH else hex(sha256(body.encodeToByteArray()))
        val sent = LinkedHashMap<String, String>()
        extra.forEach { (k, v) -> sent[k] = v }
        sent["x-amz-date"] = amzDate
        sent["x-amz-content-sha256"] = hash
        if (key.session.isNotEmpty()) sent["x-amz-security-token"] = key.session
        val signed = (sent.entries.map { it.key.lowercase() to it.value.trim().replace(Regex(" +"), " ") } + ("host" to host))
            .filter { it.first == "host" || it.first == "range" || it.first.startsWith("x-amz-") }.sortedBy { it.first }
        val names = signed.joinToString(";") { it.first }
        val canonical = method + "\n" + canonicalPath(path, service) + "\n" + query + "\n" + signed.joinToString("") { "${it.first}:${it.second}\n" } + "\n" + names + "\n" + hash
        val sig = signature(key, canonical, amzDate, region, service)
        sent["Authorization"] = "$ALGORITHM Credential=${key.id}/${amzDate.take(8)}/$region/$service/aws4_request,SignedHeaders=$names,Signature=$sig"
        return sent
    }

    /**
     * A link to a file in S3 that works on its own for [seconds] (at most seven days) and then stops:
     * the signature sits in the address. [path] is as it is sent.
     */
    fun presign(key: AwsKey, host: String, path: String, region: String, amzDate: String, seconds: Int): String {
        val params = buildList {
            add("X-Amz-Algorithm" to ALGORITHM)
            add("X-Amz-Credential" to "${key.id}/${amzDate.take(8)}/$region/s3/aws4_request")
            add("X-Amz-Date" to amzDate)
            add("X-Amz-Expires" to seconds.coerceIn(1, 604800).toString())
            add("X-Amz-SignedHeaders" to "host")
            if (key.session.isNotEmpty()) add("X-Amz-Security-Token" to key.session)
        }
        val q = query(params)
        val canonical = "GET\n$path\n$q\nhost:$host\n\nhost\nUNSIGNED-PAYLOAD"
        return "https://$host$path?$q&X-Amz-Signature=${signature(key, canonical, amzDate, region, "s3")}"
    }

    /**
     * The SES SMTP password that belongs to a secret access key in one Region, by the steps AWS gives
     * for converting one. The SMTP user name is the access key ID. A temporary key has none.
     */
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    fun smtpPassword(secret: String, region: String): String {
        val k = mac(mac(mac(mac(mac(("AWS4$secret").encodeToByteArray(), "11111111"), region), "ses"), "aws4_request"), "SendRawEmail")
        return kotlin.io.encoding.Base64.Default.encode(byteArrayOf(0x04) + k)
    }
}
