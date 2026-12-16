package com.arkhins.akashic.dev

import com.arkhins.akashic.keystore.decodeBase64Loose
import com.arkhins.akashic.keystore.formatDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * What a pasted value turned out to hold, found by looking inside it: a service account key, a
 * google-services.json, a JWT, a PEM block or a keystore file, as it is or as base64.
 * [details] never include private keys or other secret parts.
 */
class Inspection(
    /** "Service account key", "JWT", "Keystore file"… */
    val kind: String,
    /** True when the value was base64 and this is what it decodes to. */
    val base64: Boolean,
    val details: List<Pair<String, String>>,
    /** The decoded text, when the value was base64 of text (so it can be copied out). */
    val decodedText: String? = null,
    /** The value as base64, when it's text that's usually stored that way (a service account for CI). */
    val asBase64: String? = null,
)

object Inspect {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Looks inside [value]; null when it's an ordinary value. */
    fun value(value: String): Inspection? {
        val v = value.trim()
        if (v.length < 16) return null
        text(v, base64 = false)?.let { return it }
        Telegram.botId(v)?.let { id -> return Inspection("Telegram bot token", false, listOf("Bot ID" to id, "Made with" to "@BotFather"), null) }
        jwt(v)?.let { return it }
        // Base64: only when what's inside is recognised, so ordinary keys are left alone.
        if (v.contains('.') || v.contains(' ') && !v.contains('\n')) return null
        val bytes = decodeBase64Loose(v) ?: return null
        if (bytes.size < 12) return null
        binary(bytes)?.let { return it }
        val decoded = utf8OrNull(bytes) ?: return null
        val inner = text(decoded.trim(), base64 = true) ?: jwt(decoded.trim())?.let { Inspection(it.kind, true, it.details, decoded) }
        if (inner != null) return inner
        return if (decoded.length >= 12 && decoded.all { it == '\n' || it == '\r' || it == '\t' || (it >= ' ' && it != '\u007F') }) {
            Inspection("Text", true, listOf("Starts with" to decoded.lineSequence().first().take(48)), decoded)
        } else null
    }

    /**
     * A service account key that isn't strict JSON, such as one with real line breaks inside the
     * private key or a comma before a closing brace. The app names it as a key when it's pasted, so
     * it's known as one here too, with its fields read straight from the text.
     */
    private fun looseServiceAccount(t: String, base64: Boolean): Inspection {
        fun field(k: String) = Regex(""""$k"\s*:\s*"([^"]+)"""").find(t)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
        return Inspection(
            "Service account key", base64,
            listOfNotNull(
                field("project_id")?.let { "Project" to it },
                field("client_email")?.let { "Account" to it },
                field("client_id")?.let { "Client ID" to it },
                field("private_key_id")?.let { "Key ID" to it.take(12) + "…" },
            ),
            if (base64) t else null,
            asBase64 = if (base64) null else encode(t),
        )
    }

    private fun text(t: String, base64: Boolean): Inspection? {
        val decodedText = if (base64) t else null
        if (t.startsWith("-----BEGIN ")) {
            val label = t.substringAfter("-----BEGIN ").substringBefore("-----")
            val count = Regex("-----BEGIN ").findAll(t).count()
            return Inspection(
                "PEM " + label.lowercase(), base64,
                listOfNotNull("Blocks" to count.toString(), ("Contains" to "a private key").takeIf { "PRIVATE KEY" in t }),
                decodedText,
            )
        }
        if (FirebaseConfig.isInfoPlist(t)) {
            val v = FirebaseConfig.plistValues(t)
            return Inspection(
                "GoogleService-Info.plist", base64,
                listOfNotNull(
                    v["PROJECT_ID"]?.let { "Project" to it },
                    v["GCM_SENDER_ID"]?.let { "Project number" to it },
                    v["BUNDLE_ID"]?.let { "Apps" to it },
                ),
                decodedText,
                asBase64 = if (base64) null else encode(t),
            )
        }
        if (!t.startsWith("{")) return null
        val obj = runCatching { json.parseToJsonElement(t).jsonObject }.getOrNull()
            ?: return if (FirebaseConfig.isServiceAccount(t)) looseServiceAccount(t, base64) else null
        fun s(o: JsonObject?, k: String) = (o?.get(k) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        return when {
            s(obj, "type") == "service_account" -> Inspection(
                "Service account key", base64,
                listOfNotNull(
                    s(obj, "project_id")?.let { "Project" to it },
                    s(obj, "client_email")?.let { "Account" to it },
                    s(obj, "client_id")?.let { "Client ID" to it },
                    s(obj, "private_key_id")?.let { "Key ID" to it.take(12) + "…" },
                ),
                decodedText,
                asBase64 = if (base64) null else encode(t),
            )
            obj["project_info"] is JsonObject -> {
                val info = obj["project_info"]?.jsonObject
                val packages = (obj["client"] as? JsonArray)?.mapNotNull { c ->
                    ((c as? JsonObject)?.get("client_info") as? JsonObject)?.get("android_client_info")?.let { (it as? JsonObject)?.let { a -> s(a, "package_name") } }
                }.orEmpty()
                Inspection(
                    "google-services.json", base64,
                    listOfNotNull(
                        s(info, "project_id")?.let { "Project" to it },
                        s(info, "project_number")?.let { "Project number" to it },
                        packages.takeIf { it.isNotEmpty() }?.let { "Apps" to it.joinToString(", ") },
                    ),
                    decodedText,
                    asBase64 = if (base64) null else encode(t),
                )
            }
            else -> Inspection(
                "JSON", base64,
                listOfNotNull(
                    s(obj, "project_id")?.let { "Project" to it },
                    "Fields" to obj.keys.take(5).joinToString(", ") + if (obj.size > 5) "…" else "",
                ),
                decodedText,
                asBase64 = if (base64) null else encode(t),
            )
        }
    }

    /** A JSON Web Token, like a Supabase anon or service_role key. */
    private fun jwt(t: String): Inspection? {
        val parts = t.split('.')
        if (parts.size != 3 || parts.any { it.isEmpty() || it.any { c -> !(c.isLetterOrDigit() || c == '-' || c == '_' || c == '=') } }) return null
        val header = decodeBase64Loose(parts[0])?.let(::utf8OrNull)?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return null
        if ("alg" !in header) return null
        val body = decodeBase64Loose(parts[1])?.let(::utf8OrNull)?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: JsonObject(emptyMap())
        fun s(k: String) = (body[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        fun time(k: String) = (body[k] as? JsonPrimitive)?.longOrNull?.let { formatDate(it * 1000) }
        return Inspection(
            "JWT", false,
            listOfNotNull(
                s("role")?.let { "Role" to it },
                s("iss")?.let { "Issuer" to it },
                s("ref")?.let { "Project ref" to it },
                s("sub")?.let { "Subject" to it },
                time("iat")?.let { "Issued" to it },
                time("exp")?.let { "Expires" to it },
                (header["alg"] as? JsonPrimitive)?.contentOrNull?.let { "Signed with" to it },
            ),
        )
    }

    private fun binary(b: ByteArray): Inspection? {
        val kb = "${(b.size + 1023) / 1024} KB"
        if (b.size >= 4 && b[0] == 0xFE.toByte() && b[1] == 0xED.toByte() && b[2] == 0xFE.toByte() && b[3] == 0xED.toByte()) {
            return Inspection("Keystore file (JKS)", true, listOf("Size" to kb))
        }
        // PKCS12: a SEQUENCE whose first field is INTEGER 3. Its length is written out (82, 83: keytool,
        // OpenSSL) or left open (80: Bouncy Castle, so every keystore made in Akashic).
        if (b.size > 300 && b[0] == 0x30.toByte() && (b[1] == 0x82.toByte() || b[1] == 0x83.toByte() || b[1] == 0x80.toByte())) {
            val at = when (b[1]) { 0x82.toByte() -> 4; 0x83.toByte() -> 5; else -> 2 }
            if (b.size > at + 2 && b[at] == 0x02.toByte() && b[at + 1] == 0x01.toByte() && b[at + 2] == 0x03.toByte()) {
                return Inspection("Keystore file (PKCS12)", true, listOf("Size" to kb))
            }
        }
        if (b.size >= 4 && b[0] == 0x50.toByte() && b[1] == 0x4B.toByte() && b[2] == 0x03.toByte() && b[3] == 0x04.toByte()) {
            return Inspection("Zip file", true, listOf("Size" to kb))
        }
        return null
    }

    private fun utf8OrNull(b: ByteArray): String? {
        val s = runCatching { b.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return null
        return s.takeIf { it.none { c -> c == '\u0000' } }
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun encode(t: String) = kotlin.io.encoding.Base64.Default.encode(t.encodeToByteArray())
}
