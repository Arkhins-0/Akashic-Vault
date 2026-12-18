package com.arkhins.akashic.vault

import com.arkhins.akashic.sync.Http

/**
 * SHA-1, for looking things up, never to protect anything: the list of leaked passwords is searched by it, and
 * the cloud names each sealed item by it (the seal itself is what keeps an item from being changed).
 */
object Sha1 {
    /** The 40 hex characters, in capitals. */
    fun hex(data: ByteArray): String {
        var h0 = 0x67452301
        var h1 = 0xEFCDAB89.toInt()
        var h2 = 0x98BADCFE.toInt()
        var h3 = 0x10325476
        var h4 = 0xC3D2E1F0.toInt()
        val size = ((data.size + 9 + 63) / 64) * 64
        val msg = data.copyOf(size)
        msg[data.size] = 0x80.toByte()
        val bits = data.size.toLong() * 8
        for (i in 0 until 8) msg[size - 1 - i] = (bits ushr (8 * i)).toByte()
        val w = IntArray(80)
        for (at in 0 until size step 64) {
            for (i in 0 until 16) {
                val j = at + i * 4
                w[i] = ((msg[j].toInt() and 0xff) shl 24) or ((msg[j + 1].toInt() and 0xff) shl 16) or ((msg[j + 2].toInt() and 0xff) shl 8) or (msg[j + 3].toInt() and 0xff)
            }
            for (i in 16 until 80) w[i] = (w[i - 3] xor w[i - 8] xor w[i - 14] xor w[i - 16]).rotateLeft(1)
            var a = h0; var b = h1; var c = h2; var d = h3; var e = h4
            for (i in 0 until 80) {
                val f: Int
                val k: Int
                when {
                    i < 20 -> { f = (b and c) or (b.inv() and d); k = 0x5A827999 }
                    i < 40 -> { f = b xor c xor d; k = 0x6ED9EBA1 }
                    i < 60 -> { f = (b and c) or (b and d) or (c and d); k = 0x8F1BBCDC.toInt() }
                    else -> { f = b xor c xor d; k = 0xCA62C1D6.toInt() }
                }
                val t = a.rotateLeft(5) + f + e + k + w[i]
                e = d; d = c; c = b.rotateLeft(30); b = a; a = t
            }
            h0 += a; h1 += b; h2 += c; h3 += d; h4 += e
        }
        msg.fill(0)
        return listOf(h0, h1, h2, h3, h4).joinToString("") { it.toUInt().toString(16).padStart(8, '0') }.uppercase()
    }
}

/** A password found in leaks: the login it's on, a mark of the password it was (so a changed one drops out), and how often it was seen. */
@kotlinx.serialization.Serializable
data class Leaked(val id: String, val mark: String, val count: Int)

class LeakCheckFailed(message: String) : Exception(message)

/**
 * Asks Have I Been Pwned whether passwords have been seen in leaks, without sending any of them: each is hashed
 * here, only the first 5 of the hash's 40 characters go out, and the hundreds of endings that come back are
 * matched on the device. The answer is padded, so its size says nothing either.
 */
class LeakCheck(private val http: Http) {
    /** How often each of [passwords] was seen in leaks; 0 for never. [onStep] counts the requests done. */
    suspend fun counts(passwords: Collection<String>, onStep: (done: Int, of: Int) -> Unit = { _, _ -> }): Map<String, Int> {
        val hashes = passwords.filter { it.isNotEmpty() }.distinct().associateWith { Sha1.hex(it.encodeToByteArray()) }
        val byStart = hashes.entries.groupBy { it.value.take(5) }
        val out = mutableMapOf<String, Int>()
        var done = 0
        for ((start, same) in byStart) {
            val r = http.request("GET", URL + start, headers = mapOf("Add-Padding" to "true", "Accept" to "text/plain"))
            if (r.status != 200) throw LeakCheckFailed("Have I Been Pwned answered ${r.status}" + when (r.status) { 429 -> " (too many requests): try again in a minute"; 503 -> " (not available right now)"; else -> "" })
            val seen = HashMap<String, Int>()
            for (line in r.body.lineSequence()) {
                val colon = line.indexOf(':')
                if (colon == 35) seen[line.substring(0, 35).uppercase()] = line.substring(36).trim().toIntOrNull() ?: 0
            }
            for ((password, hash) in same) out[password] = seen[hash.substring(5)] ?: 0
            onStep(++done, byStart.size)
        }
        return out
    }

    companion object {
        const val URL = "https://api.pwnedpasswords.com/range/"
        /** What's kept of a password to know later it's still the one that was checked. */
        fun mark(password: String): String = Sha1.hex(password.encodeToByteArray()).take(12)

        /** The logins among [logins] whose password, as it is now, was found by the last check. */
        fun standing(logins: List<LoginItem>, found: List<Leaked>): Map<String, Int> {
            val by = found.associateBy { it.id }
            return logins.mapNotNull { l -> by[l.id]?.takeIf { it.count > 0 && l.password.isNotEmpty() && it.mark == mark(l.password) }?.let { l.id to it.count } }.toMap()
        }
    }
}
