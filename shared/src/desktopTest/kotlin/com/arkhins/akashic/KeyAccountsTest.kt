package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.CloudflareAccount
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A service signed in with several keys at once, one read at a time. A fake Cloudflare with ZZ data only. */
class KeyAccountsTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private val one = CloudflareTest.TOKEN
    private val two = CloudflareTest.NARROW

    private fun signedIn(store: MemoryStore = MemoryStore()): Pair<Vault, CloudflareAccount> {
        val v = Vault(store)
        val cf = CloudflareAccount(v, CloudflareTest.FakeCloudflare())
        runBlocking {
            v.create("pw".toCharArray())
            assertTrue(cf.signIn(one) is SignInResult.Done)
            assertTrue(cf.signIn(two) is SignInResult.Done)
        }
        return v to cf
    }

    @Test fun aSecondKeyIsOneMoreAccount() = runBlocking {
        val store = MemoryStore()
        val (_, cf) = signedIn(store)
        // The one just added is read with; the first waits beside it.
        assertEquals(two, cf.token())
        assertEquals(1, (cf.state.value as KeyState.SignedIn).more)
        assertEquals(listOf(false, true), cf.accounts.value.map { it.current })
        // A list of accounts never carries a key, only how it ends.
        assertTrue(cf.accounts.value.none { one in it.toString() || two in it.toString() })
        assertEquals(listOf("0000", "0000"), cf.accounts.value.map { it.tail })

        // The same key again is the same account.
        assertTrue(cf.signIn(two) is SignInResult.Done)
        assertEquals(2, cf.accounts.value.size)

        cf.use(cf.accounts.value.first().at)
        assertEquals(one, cf.token())
        assertEquals(listOf(true, false), cf.accounts.value.map { it.current })
        assertEquals(listOf(one, two), cf.tokens())

        // Locked and opened again: both are still there, and the same one is in use.
        cf.forget()
        assertEquals(KeyState.SignedOut, cf.state.value)
        assertNull(cf.token())
        assertTrue(cf.accounts.value.isEmpty())
        cf.load()
        assertEquals(one, cf.token())
        assertEquals(2, cf.accounts.value.size)

        // Signing out lets go of one; the other takes its place. The file goes with the last.
        cf.signOut()
        assertEquals(two, cf.token())
        assertEquals(0, (cf.state.value as KeyState.SignedIn).more)
        cf.signOut()
        assertEquals(KeyState.SignedOut, cf.state.value)
        assertNull(store.map[Vault.CLOUDFLARE_FILE])
    }

    @Test fun aThingIsReadWithTheKeyThatReachesIt() = runBlocking {
        val (_, cf) = signedIn()
        // Both reach the fake's one account; the second also reaches one of its own.
        cf.reaches(listOf("acc_zz", "acc_zz_second"))
        cf.use(cf.accounts.value.first().at)
        assertEquals(one, cf.token())
        assertEquals(one, cf.token("acc_zz"))
        assertEquals(two, cf.token("acc_zz_second"))
        // Somewhere no key is known to reach, and nowhere in particular: the account in use.
        assertEquals(one, cf.token("acc_zz_unknown"))
        assertEquals(one, cf.token(""))

        // A key rolled at the service is let go of by its value.
        assertTrue(cf.holds(two) && cf.holds(" $one ") && !cf.holds("cfut_zzother") && !cf.holds(""))
        cf.drop(two)
        assertEquals(1, cf.accounts.value.size)
        assertEquals(one, cf.token("acc_zz_second"))
        cf.drop(one)
        assertEquals(KeyState.SignedOut, cf.state.value)
    }

    @Test fun theFileAnOlderVersionWroteIsOneAccountAndStillReadsAsOne() = runBlocking {
        val store = MemoryStore()
        val v = Vault(store); v.create("pw".toCharArray())
        v.writeLocalSecret(Vault.CLOUDFLARE_FILE, """{"token":"cfut_zzolder0000","name":"ZZ Older","at":5}""")
        val cf = CloudflareAccount(v, CloudflareTest.FakeCloudflare())
        cf.load()
        assertEquals("cfut_zzolder0000", cf.token())
        assertEquals(listOf("ZZ Older"), cf.accounts.value.map { it.name })

        // With a second account, the top of the file is still the one in use, as an older version reads it.
        assertTrue(cf.signIn(one) is SignInResult.Done)
        val file = Json.parseToJsonElement(v.readLocalSecret(Vault.CLOUDFLARE_FILE)!!) as JsonObject
        assertEquals(one, (file["token"] as JsonPrimitive).content)
        assertEquals(listOf("ZZ Older"), (file["others"] as JsonArray).map { ((it as JsonObject)["name"] as JsonPrimitive).content })
    }
}
