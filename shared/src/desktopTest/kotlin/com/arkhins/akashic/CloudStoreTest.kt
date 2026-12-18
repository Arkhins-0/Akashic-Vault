package com.arkhins.akashic

import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.Account
import com.arkhins.akashic.sync.CloudStore
import com.arkhins.akashic.sync.CloudSync
import com.arkhins.akashic.sync.CloudVault
import com.arkhins.akashic.sync.FirebaseApp
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.SyncState
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The sync Worker (cloud/sync/src/index.js), in memory, for one account. */
internal class FakeWorker : Http {
    val objects = sortedMapOf<String, String>()
    var etag: String? = null
    private var n = 0
    val calls = mutableListOf<String>()
    val stored = mutableListOf<String>()
    val fetched = mutableListOf<String>()
    /** Commits to refuse with 409, as if another device had just committed. */
    var conflicts = 0
    /** A name whose blob comes back changed. */
    var damage: String? = null

    val items: Set<String> get() = objects.keys.filter { it.startsWith("i/") }.map { it.removePrefix("i/") }.toSet()

    override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponse {
        val path = url.substringAfter("/v1/")
        calls += path
        if (headers["Authorization"]?.startsWith("Bearer ") != true) return err(401, "Not signed in.")
        val o = Json.parseToJsonElement(body).jsonObject
        return when (path) {
            "head" -> {
                val asked = (o["etag"] as? JsonPrimitive)?.contentOrNull
                if (asked != null && asked == etag) ok(buildJsonObject { put("same", true); put("etag", asked) })
                else ok(buildJsonObject {
                    put("head", objects["head"]?.let { Json.parseToJsonElement(it) } ?: JsonNull)
                    put("etag", etag?.let { JsonPrimitive(it) } ?: JsonNull)
                })
            }
            "fetch" -> ok(buildJsonObject {
                put("items", buildJsonObject {
                    o["names"]!!.jsonArray.forEach { e ->
                        val name = e.jsonPrimitive.content
                        fetched += name
                        objects["i/$name"]?.let { put(name, if (name == damage) it + "x" else it) }
                    }
                })
            })
            "has" -> ok(buildJsonObject {
                put("has", kotlinx.serialization.json.JsonArray(o["names"]!!.jsonArray.filter { "i/${it.jsonPrimitive.content}" in objects }))
            })
            "store" -> {
                val items = o["items"]!!.jsonObject
                assertTrue(items.size <= 500)
                assertTrue(items.keys.none { "i/$it" in objects }, "sent an item the server already keeps")
                for ((name, v) in items) {
                    if (CloudStore.hash(v.jsonPrimitive.content) != name.substringAfterLast('.')) return err(400, "An item arrived damaged: $name")
                }
                items.forEach { (name, v) -> objects["i/$name"] = v.jsonPrimitive.content; stored += name }
                ok(buildJsonObject { put("stored", items.size) })
            }
            "commit" -> {
                val ifMatch = (o["ifMatch"] as? JsonPrimitive)?.contentOrNull
                if (conflicts > 0) { conflicts--; return err(409, "The cloud copy changed while this was sent.") }
                if (if (ifMatch == null) objects["head"] != null else ifMatch != etag) return err(409, "The cloud copy changed while this was sent.")
                val head = o["head"]!!.jsonObject
                val live = head["items"]!!.jsonArray.map {
                    val e = it.jsonObject
                    ((e["k"] as? JsonPrimitive)?.contentOrNull ?: e["id"]!!.jsonPrimitive.content) + "." + e["h"]!!.jsonPrimitive.content
                }.toSet()
                assertTrue(live.all { "i/$it" in objects }, "the index names an item that was never sent")
                objects["head"] = head.toString()
                etag = "e${++n}"
                o["drop"]!!.jsonArray.map { it.jsonPrimitive.content }.filter { it !in live }.forEach { objects.remove("i/$it") }
                ok(buildJsonObject { put("etag", etag) })
            }
            "erase" -> { objects.clear(); etag = null; ok(buildJsonObject { put("erased", 1) }) }
            else -> err(404, "No such call")
        }
    }

    private fun ok(o: JsonObject) = HttpResponse(200, o.toString())
    private fun err(status: Int, message: String) = HttpResponse(status, buildJsonObject { put("error", message) }.toString())
}

/** Sync between fake devices through the fake Worker, and the move over from the old Firestore copy. Fake data only. */
class CloudStoreTest {
    private class MemoryStore(val map: MutableMap<String, String> = mutableMapOf()) : FileStore {
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private class Net(val worker: FakeWorker, val firestore: FakeFirestore) : Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponse = when {
            url.startsWith(SERVER) -> worker.post(url, body, contentType, headers)
            "firestore.googleapis.com" in url -> firestore.post(url, body, contentType, headers)
            "accounts:signInWithPassword" in url -> HttpResponse(200, """{"localId":"u1","email":"zz@example.com","idToken":"zz-id","refreshToken":"zz-r","expiresIn":"3600"}""")
            "accounts:lookup" in url -> HttpResponse(200, """{"users":[{"localId":"u1","emailVerified":true}]}""")
            else -> HttpResponse(404, "{}")
        }
    }

    private class Device(val vault: Vault, val sync: CloudSync)

    private val app = FirebaseApp("zz-project", "zz-key")
    private val worker = FakeWorker()
    private val firestore = FakeFirestore()
    private val net = Net(worker, firestore)

    private suspend fun device(store: MemoryStore, name: String, password: String = "zz-pw"): Device {
        val vault = Vault(store)
        if (vault.snapshot() == null) vault.create(password.toCharArray()) else assertTrue(vault.unlock(password.toCharArray()))
        val account = Account(vault, app, net)
        account.signIn("zz@example.com", "zz-account-pw")
        return Device(vault, CloudSync(vault, account, CloudStore(SERVER, net), name, legacy = CloudVault(app, net)))
    }

    /** Two devices with the same vault (the second started from a copy of the first's file). */
    private suspend fun pair(): Pair<Device, Device> {
        val one = MemoryStore()
        val a = device(one, "ZZ phone")
        val b = device(MemoryStore(one.map.toMutableMap()), "ZZ desktop")
        return a to b
    }

    private fun Vault.add(name: String) = add(listOf(OtpDraft("ZZ $name", "zz-$name", "JBSWY3DPEHPK3PXP"))).added.single().id
    private fun Vault.ids() = snapshot()!!.items.map { it.id }.toSet()

    private suspend fun Device.syncs() {
        sync.syncNow()
        assertIs<SyncState.Synced>(sync.state.value, "${sync.state.value}")
    }

    @Test fun aSendThatStoppedHalfWayPicksUpWhereItWas(): Unit = runBlocking {
        val store = CloudStore(SERVER, net)
        fun blob(i: Int) = "zz-sealed-$i".repeat(3_000)
        val all = (1..250).associate { i -> blob(i).let { "zz$i.${CloudStore.hash(it)}" to it } }
        // The first try got 120 items up before the line dropped.
        store.store("zz-id", all.entries.take(120).associate { it.key to it.value })
        assertEquals(120, worker.stored.size)
        store.store("zz-id", all)
        assertEquals(250, worker.stored.size)
        assertEquals(all.keys, worker.items)
        // No call carries more than about 2 MB.
        assertTrue(worker.calls.count { it == "store" } >= all.values.sumOf { it.length } / CloudStore.BYTES)
    }

    @Test fun onlyWhatChangedGoesUpAndComesDown(): Unit = runBlocking {
        val (a, b) = pair()
        repeat(5) { a.vault.add("site$it") }
        a.syncs()
        val first = worker.stored.size
        assertEquals(a.vault.snapshot()!!.items.size, first)

        // The second device fetches the five, and sends only the one it has that the cloud doesn't.
        val mine = b.vault.add("desk")
        b.syncs()
        assertEquals(a.vault.ids(), b.vault.ids() - mine)
        assertEquals(first + 1, worker.stored.size)
        assertTrue(worker.stored.last().startsWith("$mine."))

        // Back on the first: one item comes down.
        worker.fetched.clear()
        a.syncs()
        assertEquals(1, worker.fetched.size)
        assertTrue(mine in a.vault.ids())

        // Nothing changed anywhere: one small call, nothing sent.
        worker.calls.clear()
        a.syncs()
        assertEquals(listOf("head"), worker.calls)
    }

    @Test fun aDeleteReachesTheOtherDeviceAndItsFileGoes(): Unit = runBlocking {
        val (a, b) = pair()
        val gone = a.vault.add("old")
        a.vault.add("keep")
        a.syncs(); b.syncs()
        assertTrue(gone in b.vault.ids())

        a.vault.delete(gone)
        a.syncs()
        assertFalse(worker.items.any { it.startsWith("$gone.") })
        b.syncs()
        assertFalse(gone in b.vault.ids())
    }

    @Test fun anEditSendsTheOneItemAgain(): Unit = runBlocking {
        val (a, b) = pair()
        repeat(4) { a.vault.add("site$it") }
        a.syncs(); b.syncs()
        val before = worker.stored.size
        val item = b.vault.snapshot()!!.items.first { it.type != "prefs" }
        Thread.sleep(2)
        b.vault.delete(item.id) // a change to one item
        b.vault.add("new")
        b.syncs()
        assertEquals(before + 1, worker.stored.size)
        assertEquals(b.vault.snapshot()!!.items.size, worker.items.size)
    }

    @Test fun anotherDeviceCommittingFirstIsReadAgainNotLost(): Unit = runBlocking {
        val (a, _) = pair()
        a.vault.add("one")
        worker.conflicts = 2
        a.syncs()
        assertEquals(a.vault.snapshot()!!.items.size, worker.items.size)
    }

    @Test fun theOldFirestoreCopyComesOverOnceAndOldDevicesAreCaughtUp(): Unit = runBlocking {
        val (a, b) = pair()
        val early = a.vault.add("firestore")
        // A device on the old sync sent its whole vault to Firestore.
        CloudVault(app, net).write("u1", "zz-id", a.vault.backup()!!, "ZZ old phone", 1000, 0)
        b.syncs()
        assertTrue(early in b.vault.ids())
        assertTrue(worker.items.any { it.startsWith("$early.") })

        // It changes something and sends the whole vault there again: the next sync takes it in.
        val later = a.vault.add("later")
        CloudVault(app, net).write("u1", "zz-id", a.vault.backup()!!, "ZZ old phone", 2000, 1)
        b.syncs()
        assertTrue(later in b.vault.ids())

        // Nothing new there: one small call to the Worker.
        worker.calls.clear()
        b.syncs()
        assertEquals(listOf("head"), worker.calls)
    }

    @Test fun aDifferentVaultInTheCloudIsJoinedWithItsPassword(): Unit = runBlocking {
        val other = device(MemoryStore(), "ZZ other", password = "zz-their-pw")
        val theirs = other.vault.add("theirs")
        other.syncs()

        val me = device(MemoryStore(), "ZZ mine")
        val mine = me.vault.add("mine")
        assertTrue(me.sync.hasOtherVault())
        me.sync.syncNow()
        assertIs<SyncState.OtherVault>(me.sync.state.value)
        assertFalse(me.sync.joinCloudVault("wrong"))
        assertTrue(me.sync.joinCloudVault("zz-their-pw"))
        assertTrue(theirs in me.vault.ids() && mine in me.vault.ids())
        assertTrue(worker.items.any { it.startsWith("$mine.") })
    }

    @Test fun aDamagedItemIsRefusedAndNothingIsMerged(): Unit = runBlocking {
        val (a, b) = pair()
        val id = a.vault.add("one")
        a.syncs()
        worker.damage = worker.items.single { it.startsWith("$id.") }
        b.sync.syncNow()
        assertIs<SyncState.Failed>(b.sync.state.value)
        assertFalse(id in b.vault.ids())
    }

    @Test fun deletingTheCloudCopyEmptiesBothPlaces(): Unit = runBlocking {
        val (a, _) = pair()
        a.vault.add("one")
        a.syncs()
        CloudVault(app, net).write("u1", "zz-id", a.vault.backup()!!, "ZZ old phone", 1000, 0)
        a.sync.deleteCloudCopy()
        assertTrue(worker.objects.isEmpty())
        assertTrue(firestore.docs.isEmpty())
    }

    companion object {
        const val SERVER = "https://zz-sync.example"
    }
}
