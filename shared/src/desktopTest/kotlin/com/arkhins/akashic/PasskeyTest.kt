package com.arkhins.akashic

import com.arkhins.akashic.passkey.WebAuthn
import com.arkhins.akashic.vault.LoginItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyFactory
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PasskeyTest {
    private val create = """
        {"rp":{"id":"zz.example","name":"ZZ Example"},
         "user":{"id":"WlotdXNlci0x","name":"zz-sam@example.com","displayName":"ZZ Sam Rivera"},
         "challenge":"Y2hhbGxlbmdlLW9uZQ","pubKeyCredParams":[{"type":"public-key","alg":-7},{"type":"public-key","alg":-257}],
         "excludeCredentials":[]}
    """.trimIndent()

    private fun field(json: String, vararg path: String): String {
        var o = Json.parseToJsonElement(json).jsonObject
        path.dropLast(1).forEach { o = o[it]!!.jsonObject }
        return o[path.last()]!!.jsonPrimitive.content
    }

    @Test
    fun makesAPasskeyAndSignsInWithIt() {
        val ask = WebAuthn.readCreate(create)
        assertEquals("zz.example", ask.rpId)
        assertTrue(ask.es256)
        val origin = WebAuthn.appOrigin(byteArrayOf(1, 2, 3))
        val made = WebAuthn.create(ask, null, WebAuthn.clientData("webauthn.create", ask.challenge, origin, "zz.app"), 1_000)
        val pk = made.passkey
        assertEquals("zz-sam@example.com", pk.userName)
        assertEquals("WlotdXNlci0x", pk.userId)

        // The registration: authenticator data for this site, with UP, UV, BE, BS and AT set, and the key in it.
        val authData = WebAuthn.unb64url(field(made.responseJson, "response", "authenticatorData"))
        assertContentEquals(WebAuthn.sha256("zz.example".toByteArray()), authData.copyOfRange(0, 32))
        assertEquals(0x5D, authData[32].toInt() and 0xFF)
        val idLen = ((authData[53].toInt() and 0xFF) shl 8) or (authData[54].toInt() and 0xFF)
        assertContentEquals(WebAuthn.unb64url(pk.credentialId), authData.copyOfRange(55, 55 + idLen))
        val attestation = WebAuthn.unb64url(field(made.responseJson, "response", "attestationObject"))
        assertEquals(0xA3, attestation[0].toInt() and 0xFF) // a map of three: fmt, attStmt, authData

        // The public key as the site gets it, and the same x and y inside the COSE key.
        val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(WebAuthn.unb64url(field(made.responseJson, "response", "publicKey")))) as ECPublicKey
        val cose = authData.copyOfRange(55 + idLen, authData.size)
        val x = cose.copyOfRange(cose.size - 35 - 32, cose.size - 35)
        val y = cose.copyOfRange(cose.size - 32, cose.size)
        assertEquals(pub.w.affineX, java.math.BigInteger(1, x))
        assertEquals(pub.w.affineY, java.math.BigInteger(1, y))

        // Signing in: the signature checks out with that public key over authData + hash(clientData).
        val get = WebAuthn.readGet("""{"rpId":"zz.example","challenge":"dHdv","allowCredentials":[{"type":"public-key","id":"${pk.credentialId}"}]}""")
        assertEquals(listOf(pk), WebAuthn.usable(listOf(pk), get.rpId, get.allow))
        assertTrue(WebAuthn.usable(listOf(pk), "other.example", emptyList()).isEmpty())
        val client = WebAuthn.clientData("webauthn.get", get.challenge, origin, "zz.app")
        val signed = WebAuthn.assert(pk, null, client)
        val data = WebAuthn.unb64url(field(signed, "response", "authenticatorData"))
        assertEquals(0x1D, data[32].toInt() and 0xFF)
        val ok = Signature.getInstance("SHA256withECDSA").run {
            initVerify(pub)
            update(data)
            update(WebAuthn.sha256(client))
            verify(WebAuthn.unb64url(field(signed, "response", "signature")))
        }
        assertTrue(ok)
        assertEquals(pk.userId, field(signed, "response", "userHandle"))

        // A browser's own hash is signed as it is.
        val hash = WebAuthn.sha256("browser client data".toByteArray())
        val fromBrowser = WebAuthn.assert(pk, hash, null)
        val ok2 = Signature.getInstance("SHA256withECDSA").run {
            initVerify(pub)
            update(WebAuthn.unb64url(field(fromBrowser, "response", "authenticatorData")))
            update(hash)
            verify(WebAuthn.unb64url(field(fromBrowser, "response", "signature")))
        }
        assertTrue(ok2)

        // The site asked not to make a second passkey for the account.
        assertTrue(WebAuthn.excluded(listOf(pk), "zz.example", listOf(pk.credentialId)))
        assertFalse(WebAuthn.excluded(listOf(pk), "zz.example", listOf("AAAA")))
    }

    @Test
    fun loginsKeepTheirPasskeysAndOldOnesStillRead() {
        val made = WebAuthn.create(WebAuthn.readCreate(create), WebAuthn.sha256("x".toByteArray()), null, 5)
        val json = Json { ignoreUnknownKeys = true }
        val l = LoginItem(name = "", url = "https://zz.example", username = "zz-sam@example.com", passkeys = listOf(made.passkey), passkey = true)
        val back = json.decodeFromString(LoginItem.serializer(), json.encodeToString(LoginItem.serializer(), l))
        assertEquals(listOf(made.passkey), back.passkeys)
        val old = json.decodeFromString(LoginItem.serializer(), """{"name":"ZZ","url":"https://zz.example","username":"zz","password":"zz-pass"}""")
        assertTrue(old.passkeys.isEmpty())
    }
}
