package com.arkhins.akashic

import com.arkhins.akashic.sync.ActionsComparison
import com.arkhins.akashic.sync.ActionsScope
import com.arkhins.akashic.sync.RemoteSecret
import com.arkhins.akashic.sync.RemoteVariable
import com.arkhins.akashic.sync.SealedBox
import com.arkhins.akashic.sync.Sodium
import com.arkhins.akashic.vault.EnvEntry
import org.bouncycastle.crypto.engines.Salsa20Engine
import org.bouncycastle.crypto.engines.XSalsa20Engine
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.ParametersWithIV
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SealedBoxTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // RFC 7748 6.1 and NaCl's tests: Alice's secret key, Bob's public key, their shared secret,
    // and crypto_box_beforenm of it ("firstkey").
    private val aliceSk = hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
    private val bobPk = hex("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
    private val shared = hex("4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742")
    private val firstKey = hex("1b27556473e985d462cd51197a9a46c76009549eac6474f206c4ee0844f68389")

    @Test fun beforeNmMatchesNaCl() {
        assertContentEquals(firstKey, Sodium.hsalsa20(shared, ByteArray(16)))
        assertContentEquals(firstKey, Sodium.beforeNm(bobPk, aliceSk))
    }

    @Test fun boxMatchesNaClPrefix() {
        // NaCl's box test: the first 32 bytes of the message and of the ciphertext after the tag.
        val nonce = hex("69696ee955b62b73cd62bda875fc73d68219e0036b7a0b37")
        val m = hex("be075fc53c81f2d5cf141316ebeb0c7b5228c52a4c62cbd44b66849b64244ffc")
        val c = Sodium.box(m, nonce, bobPk, aliceSk)
        assertContentEquals(hex("8e993b9f48681273c29650ba32fc76ce48332ea7164d96a4476fb8c531a1186a"), c.copyOfRange(16, 48))
    }

    @Test fun hsalsaAgreesWithBouncyCastleXSalsa() {
        // XSalsa20(k, n) is Salsa20(HSalsa20(k, n[0..16]), n[16..24]).
        val k = ByteArray(32) { (it * 7 + 3).toByte() }
        val n = ByteArray(24) { (it * 13 + 1).toByte() }
        val zeros = ByteArray(100)
        val a = ByteArray(100).also { XSalsa20Engine().apply { init(true, ParametersWithIV(KeyParameter(k), n)) }.processBytes(zeros, 0, 100, it, 0) }
        val sub = Sodium.hsalsa20(k, n.copyOfRange(0, 16))
        val b = ByteArray(100).also { Salsa20Engine().apply { init(true, ParametersWithIV(KeyParameter(sub), n.copyOfRange(16, 24))) }.processBytes(zeros, 0, 100, it, 0) }
        assertContentEquals(a, b)
    }

    @Test fun sealOpensWithTheRecipientKeyOnly() {
        val (pk, sk) = Sodium.keyPair()
        val msg = "ghp_not-a-real-secret-ZZ".encodeToByteArray()
        val sealed = SealedBox.seal(msg, pk)
        assertEquals(msg.size + Sodium.SEAL_OVERHEAD, sealed.size)
        assertContentEquals(msg, Sodium.boxSealOpen(sealed, pk, sk))
        val (otherPk, otherSk) = Sodium.keyPair()
        assertNull(Sodium.boxSealOpen(sealed, otherPk, otherSk))
        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertNull(Sodium.boxSealOpen(tampered, pk, sk))
        // Empty values seal too.
        assertContentEquals(ByteArray(0), Sodium.boxSealOpen(SealedBox.seal(ByteArray(0), pk), pk, sk))
    }

    @Test fun scopeAndComparison() {
        assertEquals(ActionsScope("o", "r", null), ActionsScope.of("o/r", "repository"))
        assertEquals(ActionsScope("o", "r", "production"), ActionsScope.of("https://github.com/o/r.git", "production"))
        assertNull(ActionsScope.of("just-a-name", ""))
        val entries = listOf(
            EnvEntry("API_KEY", "x"), EnvEntry("ZZ_ONLY_HERE", "y"),
            EnvEntry("region", "eu", secret = false), EnvEntry("MODE", "a", secret = false), EnvEntry("NEW_VAR", "n", secret = false),
        )
        val c = ActionsComparison.of(
            entries,
            listOf(RemoteSecret("API_KEY", "2026-01-01T00:00:00Z"), RemoteSecret("OLD", "2025-01-01T00:00:00Z")),
            listOf(RemoteVariable("REGION", "eu", ""), RemoteVariable("MODE", "b", ""), RemoteVariable("THEIRS", "t", "")),
        )
        assertEquals(listOf("ZZ_ONLY_HERE"), c.secretsOnlyVault)
        assertEquals(listOf("OLD"), c.secretsOnlyGitHub.map { it.name })
        assertEquals(listOf("API_KEY"), c.secretsBoth.map { it.name })
        assertEquals(listOf("NEW_VAR"), c.variablesOnlyVault)
        assertEquals(listOf("THEIRS"), c.variablesOnlyGitHub.map { it.name })
        assertEquals(listOf(Triple("MODE", "a", "b")), c.variablesDiffer)
        assertEquals(listOf("region"), c.variablesSame)
        assertTrue(!c.inSync)
        assertNotNull(c)
    }
}
