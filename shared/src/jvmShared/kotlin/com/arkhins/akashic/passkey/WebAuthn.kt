package com.arkhins.akashic.passkey

import com.arkhins.akashic.vault.Passkey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64

/**
 * Akashic as a passkey authenticator (WebAuthn): makes a P-256 key for a site, and signs its
 * sign-in challenges with it. Plain Java crypto, so it runs the same on Android and in tests.
 *
 * The private key stays in the vault, sealed like every other secret, and so goes wherever the
 * vault syncs: the passkey is "backed up" (BE and BS set), as Google's and Apple's are.
 */
object WebAuthn {
    /** ES256: ECDSA with P-256 and SHA-256, the one algorithm every site accepts. */
    const val ES256 = -7

    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()

    // ---- what a site asks ----

    /** A site's request to make a passkey, read from its JSON. */
    class CreateAsk(
        val rpId: String,
        val rpName: String,
        val userId: String,
        val userName: String,
        val displayName: String,
        val challenge: String,
        val es256: Boolean,
        val exclude: List<String>,
    )

    /** A site's request to sign in with a passkey, read from its JSON. */
    class GetAsk(val rpId: String, val challenge: String, val allow: List<String>)

    fun readCreate(requestJson: String): CreateAsk {
        val o = json.parseToJsonElement(requestJson).jsonObject
        val rp = o["rp"]?.jsonObject
        val user = o["user"]?.jsonObject ?: error("No user in the request")
        val params = o["pubKeyCredParams"]?.jsonArray.orEmpty()
        return CreateAsk(
            rpId = rp?.str("id").orEmpty(),
            rpName = rp?.str("name").orEmpty(),
            userId = user.str("id") ?: error("No user id in the request"),
            userName = user.str("name").orEmpty(),
            displayName = user.str("displayName").orEmpty(),
            challenge = o.str("challenge") ?: error("No challenge in the request"),
            // An empty list means "anything you like" (the spec's default is ES256 and RS256).
            es256 = params.isEmpty() || params.any { it.jsonObject["alg"]?.jsonPrimitive?.intOrNull == ES256 },
            exclude = o["excludeCredentials"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject.str("id") },
        )
    }

    fun readGet(requestJson: String): GetAsk {
        val o = json.parseToJsonElement(requestJson).jsonObject
        return GetAsk(
            rpId = o.str("rpId").orEmpty(),
            challenge = o.str("challenge") ?: error("No challenge in the request"),
            allow = o["allowCredentials"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject.str("id") },
        )
    }

    /** The passkeys of [all] a sign-in on [rpId] may use: those it lists, or every one for the site when it lists none. */
    fun usable(all: List<Passkey>, rpId: String, allow: List<String>): List<Passkey> {
        val wanted = allow.map { normal(it) }.toSet()
        return all.filter { it.rpId.equals(rpId, true) && (wanted.isEmpty() || normal(it.credentialId) in wanted) }
    }

    /** True when the site already has one of its passkeys in Akashic: it asked not to make a second. */
    fun excluded(all: List<Passkey>, rpId: String, exclude: List<String>): Boolean {
        val ids = exclude.map { normal(it) }.toSet()
        return all.any { it.rpId.equals(rpId, true) && normal(it.credentialId) in ids }
    }

    // ---- the client data ----

    /**
     * The client data an app's request is signed over, when the caller (an app, not a browser) left
     * it to Akashic. [origin] is "android:apk-key-hash:…" of the app.
     */
    fun clientData(type: String, challenge: String, origin: String, pkg: String?): ByteArray =
        buildJsonObject {
            put("type", type)
            put("challenge", challenge)
            put("origin", origin)
            if (!pkg.isNullOrBlank()) put("androidPackageName", pkg)
        }.toString().toByteArray()

    /** The origin of an app, as sites list it in their assetlinks: the SHA-256 of its signing certificate. */
    fun appOrigin(cert: ByteArray): String = "android:apk-key-hash:" + b64url(sha256(cert))

    // ---- making a passkey ----

    class Made(val passkey: Passkey, val responseJson: String)

    /**
     * Makes a passkey for [ask]. [clientDataHash] is the browser's own (it built the client data);
     * without it, [clientDataJson] is the client data Akashic built for an app.
     */
    fun create(ask: CreateAsk, clientDataHash: ByteArray?, clientDataJson: ByteArray?, now: Long): Made {
        require(ask.rpId.isNotBlank()) { "The site didn't say who it is (no rp.id)" }
        require(ask.es256) { "The site wants a kind of key Akashic can't make (no ES256)" }
        val hash = clientDataHash ?: sha256(clientDataJson ?: error("No client data"))

        val gen = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }
        val pair = gen.generateKeyPair()
        val pub = pair.public as ECPublicKey
        val credentialId = ByteArray(16).also { random.nextBytes(it) }

        val cose = Cbor.map(
            Cbor.int(1) to Cbor.int(2), // kty: EC2
            Cbor.int(3) to Cbor.int(ES256.toLong()), // alg
            Cbor.int(-1) to Cbor.int(1), // crv: P-256
            Cbor.int(-2) to Cbor.bytes(fixed32(pub.w.affineX)),
            Cbor.int(-3) to Cbor.bytes(fixed32(pub.w.affineY)),
        )
        val attested = ByteArrayOutputStream().apply {
            write(ByteArray(16)) // AAGUID: none
            write(byteArrayOf((credentialId.size shr 8).toByte(), credentialId.size.toByte()))
            write(credentialId)
            write(cose)
        }.toByteArray()
        val authData = authData(ask.rpId, FLAG_UP or FLAG_UV or FLAG_BE or FLAG_BS or FLAG_AT, attested)
        val attestation = Cbor.map(
            Cbor.text("fmt") to Cbor.text("none"),
            Cbor.text("attStmt") to Cbor.map(),
            Cbor.text("authData") to Cbor.bytes(authData),
        )

        val id = b64url(credentialId)
        val passkey = Passkey(
            credentialId = id,
            rpId = ask.rpId,
            userId = ask.userId,
            userName = ask.userName,
            displayName = ask.displayName,
            privateKey = Base64.getEncoder().encodeToString(pair.private.encoded),
            createdAt = now,
        )
        val response = buildJsonObject {
            put("id", id)
            put("rawId", id)
            put("type", "public-key")
            put("authenticatorAttachment", "platform")
            putJsonObject("response") {
                put("clientDataJSON", b64url(clientDataJson ?: PLACEHOLDER))
                put("attestationObject", b64url(attestation))
                put("authenticatorData", b64url(authData))
                putJsonArray("transports") { add(JsonPrimitive("internal")); add(JsonPrimitive("hybrid")) }
                put("publicKey", b64url(pub.encoded))
                put("publicKeyAlgorithm", ES256)
            }
            putJsonObject("clientExtensionResults") { putJsonObject("credProps") { put("rk", true) } }
        }
        // The hash only proves the browser's client data was used; it isn't sent on.
        check(hash.size == 32)
        return Made(passkey, response.toString())
    }

    // ---- signing in ----

    /** Signs a sign-in with [passkey]: the same two inputs as [create] for the client data. */
    fun assert(passkey: Passkey, clientDataHash: ByteArray?, clientDataJson: ByteArray?): String {
        val hash = clientDataHash ?: sha256(clientDataJson ?: error("No client data"))
        val authData = authData(passkey.rpId, FLAG_UP or FLAG_UV or FLAG_BE or FLAG_BS, null)
        val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(passkey.privateKey)))
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(key)
            update(authData)
            update(hash)
            sign()
        }
        return buildJsonObject {
            put("id", passkey.credentialId)
            put("rawId", passkey.credentialId)
            put("type", "public-key")
            put("authenticatorAttachment", "platform")
            putJsonObject("response") {
                put("clientDataJSON", b64url(clientDataJson ?: PLACEHOLDER))
                put("authenticatorData", b64url(authData))
                put("signature", b64url(signature))
                put("userHandle", passkey.userId)
            }
            putJsonObject("clientExtensionResults") {}
        }.toString()
    }

    // ---- pieces ----

    const val FLAG_UP = 0x01
    const val FLAG_UV = 0x04
    const val FLAG_BE = 0x08
    const val FLAG_BS = 0x10
    const val FLAG_AT = 0x40

    /** The browser builds its own client data and replaces this; it is only there to fill the field. */
    private val PLACEHOLDER = "{}".toByteArray()

    /** rpIdHash (32) + flags (1) + signCount (4, always 0: the key is synced, so no counter can be kept) + what's attested. */
    fun authData(rpId: String, flags: Int, attested: ByteArray?): ByteArray = ByteArrayOutputStream().apply {
        write(sha256(rpId.toByteArray()))
        write(flags)
        write(ByteArray(4))
        if (attested != null) write(attested)
    }.toByteArray()

    fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)

    fun b64url(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)

    fun unb64url(s: String): ByteArray = Base64.getUrlDecoder().decode(s.trim().trimEnd('=').replace('+', '-').replace('/', '_'))

    /** The same id written with or without padding, or in plain base64, compares equal. */
    private fun normal(id: String): String = runCatching { b64url(unb64url(id)) }.getOrDefault(id)

    /** A coordinate as exactly 32 bytes: BigInteger adds a sign byte or drops leading zeros. */
    private fun fixed32(v: BigInteger): ByteArray {
        val raw = v.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

}

/** The few CBOR shapes WebAuthn needs, written in canonical form (shortest lengths, map keys as given). */
object Cbor {
    fun int(v: Long): ByteArray = if (v >= 0) head(0, v) else head(1, -1 - v)
    fun int(v: Int): ByteArray = int(v.toLong())
    fun bytes(b: ByteArray): ByteArray = head(2, b.size.toLong()) + b
    fun text(s: String): ByteArray = s.toByteArray().let { head(3, it.size.toLong()) + it }
    fun map(vararg entries: Pair<ByteArray, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(head(5, entries.size.toLong()))
        entries.forEach { (k, v) -> out.write(k); out.write(v) }
        return out.toByteArray()
    }

    private fun head(major: Int, n: Long): ByteArray {
        val m = major shl 5
        return when {
            n < 24 -> byteArrayOf((m or n.toInt()).toByte())
            n < 0x100 -> byteArrayOf((m or 24).toByte(), n.toByte())
            n < 0x10000 -> byteArrayOf((m or 25).toByte(), (n shr 8).toByte(), n.toByte())
            else -> byteArrayOf((m or 26).toByte(), (n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())
        }
    }
}
