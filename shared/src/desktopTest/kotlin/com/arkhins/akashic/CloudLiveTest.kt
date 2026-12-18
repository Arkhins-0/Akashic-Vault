package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.AuthClient
import com.arkhins.akashic.sync.CloudEntry
import com.arkhins.akashic.sync.CloudHead
import com.arkhins.akashic.sync.CloudStore
import com.arkhins.akashic.sync.FirebaseApp
import com.arkhins.akashic.sync.JvmHttp
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The app's sync client against the real test Worker (akashic-sync-test, bucket akashic-vault-beta),
 * with a throwaway ZZ account and fake data. Runs only with AKASHIC_LIVE_SYNC=1. The account and
 * everything it stored are removed at the end, whatever happens.
 */
class CloudLiveTest {
    private class Store : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    @Test fun aVaultGoesUpAndComesBackWhole() {
        if (System.getenv("AKASHIC_LIVE_SYNC") != "1") return
        val app = FirebaseApp.desktop() ?: error("This build has no Firebase settings.")
        val auth = AuthClient(app, JvmHttp)
        val store = CloudStore(TEST_WORKER, JvmHttp)
        runBlocking {
            val stamp = nowMillis()
            val s = auth.signUp("zz-sync-$stamp@example.com", "ZZ-not-a-real-pass-$stamp")
            println("signed up a throwaway account")
            try {
                val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
                vault.saveLogin(LoginItem(name = "ZZ Example", url = "https://example.com", username = "you@example.com", password = "zz-not-real"))
                vault.saveLogin(LoginItem(name = "ZZ Shop", url = "https://shop.example.com", username = "sam@example.com", password = "zz-also-fake"))
                val file = vault.snapshot() ?: error("The vault didn't open.")

                // A new account has nothing in the cloud.
                assertNull(store.head(s.idToken, null).head)

                val entries = file.items.map { CloudEntry(it.id, it.type, it.updatedAt, CloudStore.hash(it.blob), CloudStore.key(it.id)) }
                val blobs = file.items.associate { i -> entries.first { it.id == i.id }.name to i.blob }
                store.store(s.idToken, blobs)
                val head = CloudHead(createdAt = file.createdAt, password = file.password, recovery = file.recovery, check = file.check,
                    items = entries, device = "zz-live-test", updatedAt = stamp)
                val etag = store.commit(s.idToken, head, null, emptyList())
                println("sent ${blobs.size} items")

                val back = store.head(s.idToken, null)
                assertEquals(entries.toSet(), back.head!!.items.toSet())
                assertEquals(etag, back.etag)
                // Asked again with the same etag: nothing changed, one tiny answer.
                assertTrue(store.head(s.idToken, etag).same)
                assertEquals(blobs, store.fetch(s.idToken, entries.map { it.name }))
                println("read back the same ${blobs.size} items")

                // A part of a file: raw bytes up with their SHA-1, the same bytes back, then dropped.
                val part = kotlin.random.Random(3).nextBytes(300_000)
                val auth2 = mapOf("Authorization" to "Bearer ${s.idToken}")
                val put = JvmHttp.exchange("$TEST_WORKER/v1/file/put?f=zzlivefile01&n=0", part, auth2 + ("x-sha1" to com.arkhins.akashic.vault.Sha1.hex(part).lowercase()))
                assertEquals(200, put.status, put.text)
                val bad = JvmHttp.exchange("$TEST_WORKER/v1/file/put?f=zzlivefile01&n=1", part, auth2 + ("x-sha1" to "0".repeat(40)))
                assertEquals(400, bad.status, bad.text)
                val got = JvmHttp.exchange("$TEST_WORKER/v1/file/get?f=zzlivefile01&n=0", null, auth2)
                assertEquals(200, got.status)
                assertTrue(part.contentEquals(got.bytes))
                assertTrue("\"files\":1" in JvmHttp.post("$TEST_WORKER/v1/file/usage", "{}", "application/json", auth2).body)
                JvmHttp.post("$TEST_WORKER/v1/file/drop", """{"files":["zzlivefile01"]}""", "application/json", auth2)
                assertEquals(404, JvmHttp.exchange("$TEST_WORKER/v1/file/get?f=zzlivefile01&n=0", null, auth2).status)
                println("sent a file part, read it back, dropped it")
            } finally {
                runCatching { store.erase(s.idToken) }.onFailure { println("erase failed: ${it.message}") }
                runCatching { auth.deleteAccount(s.idToken) }.onFailure { println("account delete failed: ${it.message}") }
                println("removed the throwaway account and its files")
            }
        }
    }

    private companion object { const val TEST_WORKER = "https://akashic-sync-test.arkhins.workers.dev" }
}
