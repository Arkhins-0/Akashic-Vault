package com.arkhins.akashic

import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.Side
import com.arkhins.akashic.dev.SyncState
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The three-way compare: here, the service now, and the copy from the last sync. */
class RemoteSyncTest {
    private fun e(k: String, v: String, gone: Boolean = false) = EnvEntry(k, v, gone = gone)
    private fun r(k: String, v: String?, id: String = "id_$k", targets: List<String> = listOf("production")) = RemoteValue(k, v, id, v == null, targets)

    @Test fun tellsWhoChangedWhat() {
        val base = RemoteCopy(1, listOf(r("ZZ_SAME", "1"), r("ZZ_MINE", "old"), r("ZZ_THEIRS", "old"), r("ZZ_BOTH", "old"), r("ZZ_GONE_THERE", "x"), r("ZZ_GONE_HERE", "y"), r("ZZ_HIDDEN", "s1")))
        val here = listOf(e("ZZ_SAME", "1"), e("ZZ_MINE", "new"), e("ZZ_THEIRS", "old"), e("ZZ_BOTH", "mine"), e("ZZ_GONE_THERE", "x"), e("ZZ_NEW_HERE", "n"), e("ZZ_HIDDEN", "s2"),
            EnvEntry("ZZ_SETTING", "plain", secret = false))
        val there = listOf(r("ZZ_SAME", "1"), r("ZZ_MINE", "old"), r("ZZ_THEIRS", "new"), r("ZZ_BOTH", "theirs"), r("ZZ_GONE_HERE", "y"), r("ZZ_NEW_THERE", "t"), r("ZZ_HIDDEN", null))
        val rows = RemoteSync.rows(here, base, there).associateBy { it.key }
        assertEquals(SyncState.SAME, rows["ZZ_SAME"]!!.state)
        assertEquals(SyncState.CHANGED_HERE, rows["ZZ_MINE"]!!.state)
        assertEquals(SyncState.CHANGED_THERE, rows["ZZ_THEIRS"]!!.state)
        assertEquals(SyncState.CONFLICT, rows["ZZ_BOTH"]!!.state)
        assertEquals(SyncState.GONE_THERE, rows["ZZ_GONE_THERE"]!!.state)
        assertEquals(SyncState.GONE_HERE, rows["ZZ_GONE_HERE"]!!.state)
        assertEquals(SyncState.NEW_HERE, rows["ZZ_NEW_HERE"]!!.state)
        assertEquals(SyncState.NEW_THERE, rows["ZZ_NEW_THERE"]!!.state)
        // Hidden on the service, but changed here since the last sync.
        assertEquals(SyncState.CHANGED_HERE, rows["ZZ_HIDDEN"]!!.state)
        // A set's plain settings don't take part.
        assertTrue("ZZ_SETTING" !in rows)
        assertEquals(3, rows.values.count { it.asks })
    }

    @Test fun aTileCountsWhatChangedHereToo() {
        val base = RemoteCopy(1, listOf(r("ZZ_A", "1"), r("ZZ_B", "1"), r("ZZ_C", "1")))
        fun here(a: String = "1", b: String = "1") = listOf(e("ZZ_A", a), e("ZZ_B", b), e("ZZ_C", "1"))
        fun there(b: String = "1", a: String = "1") = listOf(r("ZZ_A", a), r("ZZ_B", b), r("ZZ_C", "1"))
        assertEquals(null, RemoteSync.standing(RemoteSync.rows(here(), base, there()), false))
        // A value changed here, with nothing new on the service, is not "in sync".
        assertEquals("1 to send" to false, RemoteSync.standing(RemoteSync.rows(here(a = "2"), base, there()), false))
        assertEquals("1 to get" to false, RemoteSync.standing(RemoteSync.rows(here(), base, there(b = "2")), false))
        assertEquals("2 to sync" to false, RemoteSync.standing(RemoteSync.rows(here(a = "2"), base, there(b = "2")), false))
        // Changed on both sides: someone has to choose.
        assertEquals("1 conflict" to true, RemoteSync.standing(RemoteSync.rows(here(a = "2"), base, there(a = "3")), false))
        assertEquals("2 to sync" to true, RemoteSync.standing(RemoteSync.rows(here(a = "2", b = "2"), base, there(a = "3")), false))
        // One taken out here counts too.
        assertEquals("1 conflict" to true, RemoteSync.standing(RemoteSync.rows(here().dropLast(1), base, there()), false))
        assertEquals("1 differs" to false, RemoteSync.standing(RemoteSync.rows(here(a = "2"), null, there()), true))
    }

    @Test fun readsWhenTheServiceChangedAValue() {
        assertEquals(java.time.Instant.parse("2026-12-14T04:19:42Z").toEpochMilli(), RemoteSync.stampMillis("2026-12-14T04:19:42Z"))
        assertEquals(java.time.Instant.parse("2024-02-29T23:59:59Z").toEpochMilli(), RemoteSync.stampMillis("2024-02-29T23:59:59.123Z"))
        assertEquals(java.time.OffsetDateTime.parse("2026-01-01T05:30:00+05:30").toInstant().toEpochMilli(), RemoteSync.stampMillis("2026-01-01T05:30:00+05:30"))
        assertEquals(1_765_000_000_000L, RemoteSync.stampMillis("1765000000000"))
        assertEquals(1_765_000_000_000L, RemoteSync.stampMillis("1765000000"))
        assertEquals(null, RemoteSync.stampMillis(""))
        assertEquals(null, RemoteSync.stampMillis("yesterday"))
    }

    @Test fun keepsWhenEachValueLastChangedHere() {
        val store = object : com.arkhins.akashic.platform.FileStore {
            val map = mutableMapOf<String, String>()
            override fun read(name: String) = map[name]
            override fun write(name: String, text: String) { map[name] = text }
            override fun delete(name: String) { map.remove(name) }
        }
        val v2 = com.arkhins.akashic.vault.Vault(store).also { kotlinx.coroutines.runBlocking { it.create("correct horse battery".toCharArray()) } }
        val first = v2.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-app", environment = "production", kind = "vercel", entries = listOf(e("ZZ_A", "1"), e("ZZ_B", "1"), e("ZZ_C", "1")),
            synced = RemoteCopy(1, listOf(r("ZZ_A", "1"), r("ZZ_B", "1"), r("ZZ_C", "1")))))
        assertEquals(setOf("ZZ_A", "ZZ_B", "ZZ_C"), first.changedAt.keys)
        // A caller can't set the times: the vault works them out from what it holds.
        val old = v2.saveEnv(first.copy(changedAt = first.changedAt.mapValues { 5L }))
        assertEquals(first.changedAt, old.changedAt)
        // What stays the same keeps its time; only the changed value moves on.
        val next = v2.saveEnv(old.copy(entries = listOf(e("ZZ_A", "1"), e("ZZ_B", "2"))))
        assertEquals(old.changedAt["ZZ_A"], next.changedAt["ZZ_A"])
        assertTrue(next.changedAt.getValue("ZZ_B") >= old.changedAt.getValue("ZZ_B"))
        // Taken out here while the service's copy still has it: the time says when.
        assertTrue("ZZ_C" in next.changedAt)
        // And once the service's copy forgets it, so does the set.
        val gone = v2.saveEnv(next.copy(synced = RemoteCopy(2, listOf(r("ZZ_A", "1"), r("ZZ_B", "2")))))
        assertEquals(setOf("ZZ_A", "ZZ_B"), gone.changedAt.keys)
        assertEquals(gone.changedAt, v2.envFiles.value.single().changedAt)
    }

    @Test fun aValueTypedIntoANameThatCameAloneIsTheServicesOwn() {
        val store = object : com.arkhins.akashic.platform.FileStore {
            val map = mutableMapOf<String, String>()
            override fun read(name: String) = map[name]
            override fun write(name: String, text: String) { map[name] = text }
            override fun delete(name: String) { map.remove(name) }
        }
        val vault = com.arkhins.akashic.vault.Vault(store).also { kotlinx.coroutines.runBlocking { it.create("correct horse battery".toCharArray()) } }
        // Two names came alone (the service hides them), one came with its value, which is empty there.
        val there = listOf(r("ZZ_HIDDEN", null), r("ZZ_LATER", null), r("ZZ_PLAIN", ""))
        val first = vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-app", environment = "production", kind = "vercel",
            entries = listOf(e("ZZ_HIDDEN", ""), e("ZZ_LATER", ""), e("ZZ_PLAIN", "")),
            synced = RemoteSync.baseAfter(there, listOf(e("ZZ_HIDDEN", ""), e("ZZ_LATER", ""), e("ZZ_PLAIN", "")), 1), seen = RemoteCopy(1, there)))
        fun states(set: com.arkhins.akashic.vault.EnvFile) = RemoteSync.rows(set.entries, set.synced, there).associate { it.key to it.state }
        // Typed in on the edit page, not pasted: the first value fills the name and nothing is to send.
        val typed = vault.saveEnv(first.copy(entries = listOf(e("ZZ_HIDDEN", "zz-one"), e("ZZ_LATER", ""), e("ZZ_PLAIN", "zz-new"))))
        assertEquals(SyncState.HIDDEN, states(typed)["ZZ_HIDDEN"])
        assertEquals(SyncState.EMPTY_HERE, states(typed)["ZZ_LATER"])
        // A value the service does show is compared as it is: this one is new here, to send.
        assertEquals(SyncState.CHANGED_HERE, states(typed)["ZZ_PLAIN"])
        // Changed again: now it is a change made here.
        val again = vault.saveEnv(typed.copy(entries = typed.entries.map { if (it.key == "ZZ_HIDDEN") it.copy(value = "zz-two") else it }))
        assertEquals(SyncState.CHANGED_HERE, states(again)["ZZ_HIDDEN"])
        assertEquals("1 to send", RemoteSync.standing(RemoteSync.rows(again.entries, again.synced, there).filter { it.key != "ZZ_PLAIN" }, never = false)?.first)
    }

    @Test fun aSetFoundTheSameCountsAsSynced() {
        val here = listOf(e("ZZ_SAME", "1"), e("ZZ_HIDDEN", "s1"), e("ZZ_NAME_ONLY", ""))
        val there = listOf(r("ZZ_SAME", "1"), r("ZZ_HIDDEN", null), r("ZZ_NAME_ONLY", null))
        // Nothing to send, get or ask about: the look itself leaves the copy a sync would.
        val base = RemoteSync.inStep(here, null, there, 7)!!
        assertEquals(7, base.at)
        assertEquals("s1", base.values.first { it.key == "ZZ_HIDDEN" }.value)
        assertTrue(RemoteSync.rows(here, base, there).none { it.moves })
        // From then on a change here is seen as one, though the service hides its value.
        val changed = here.map { if (it.key == "ZZ_HIDDEN") it.copy(value = "s2") else it }
        assertEquals(SyncState.CHANGED_HERE, RemoteSync.rows(changed, base, there).first { it.key == "ZZ_HIDDEN" }.state)
        // A value typed for a name that came alone fills it; it isn't sent back.
        val filled = here.map { if (it.key == "ZZ_NAME_ONLY") it.copy(value = "typed") else it }
        assertTrue(RemoteSync.rows(filled, base, there).none { it.moves })
        // Something differs, or a copy is already kept: nothing is made up.
        assertEquals(null, RemoteSync.inStep(here, null, there + r("ZZ_NEW_THERE", "t"), 7))
        assertEquals(null, RemoteSync.inStep(here + e("ZZ_NEW_HERE", "n"), null, there, 7))
        assertEquals(null, RemoteSync.inStep(here, base, there, 9))
    }

    @Test fun noSyncYetMeansDifferencesAsk() {
        val rows = RemoteSync.rows(listOf(e("ZZ_A", "1")), null, listOf(r("ZZ_A", "2")))
        assertEquals(SyncState.CONFLICT, rows.single().state)
    }

    @Test fun followsTheChoices() {
        val base = RemoteCopy(1, listOf(r("ZZ_BOTH", "old"), r("ZZ_GONE_THERE", "x"), r("ZZ_KEEP", "k"), r("ZZ_GONE_HERE", "y")))
        val here = listOf(e("ZZ_BOTH", "mine"), e("ZZ_GONE_THERE", "x"), e("ZZ_KEEP", "k"), e("ZZ_NEW_HERE", "n"))
        val there = listOf(r("ZZ_BOTH", "theirs"), r("ZZ_GONE_HERE", "y"), r("ZZ_NEW_THERE", "t"))
        val rows = RemoteSync.rows(here, base, there)
        val plan = RemoteSync.plan(here, rows, mapOf("ZZ_BOTH" to Side.THERE, "ZZ_GONE_THERE" to Side.THERE, "ZZ_KEEP" to Side.KEEP, "ZZ_GONE_HERE" to Side.HERE))
        val got = plan.entries.associateBy { it.key }
        assertEquals("theirs", got["ZZ_BOTH"]!!.value)
        assertTrue("ZZ_GONE_THERE" !in got)
        assertTrue(got["ZZ_KEEP"]!!.gone)
        assertEquals("t", got["ZZ_NEW_THERE"]!!.value)
        assertEquals(listOf("ZZ_NEW_HERE"), plan.send.map { it.first.key })
        assertEquals(listOf("ZZ_GONE_HERE"), plan.remove.map { it.key })

        // Once marked, it no longer asks.
        val after = RemoteSync.baseAfter(there, plan.entries, 2)
        val again = RemoteSync.rows(plan.entries, after, there.filter { it.key != "ZZ_GONE_HERE" } + r("ZZ_NEW_HERE", "n"))
        assertEquals(SyncState.MARKED, again.first { it.key == "ZZ_KEEP" }.state)
        assertTrue(again.none { it.asks })
    }

    @Test fun keepsHiddenValuesFromHereInTheBase() {
        val base = RemoteSync.baseAfter(listOf(r("ZZ_SENSITIVE", null)), listOf(e("ZZ_SENSITIVE", "abc")), 5)
        assertEquals("abc", base.values.single().value)
        assertEquals(SyncState.HIDDEN, RemoteSync.rows(listOf(e("ZZ_SENSITIVE", "abc")), base, listOf(r("ZZ_SENSITIVE", null))).single().state)
    }

    /** GitHub secrets: never readable, so a change there shows by its date; variables compare by value. */
    @Test fun githubSecretsChangeByDate() {
        val all = { _: EnvEntry -> true }
        val sec = { k: String, stamp: String -> RemoteValue(k, null, k, true, stamp = stamp) }
        val base = RemoteCopy(1, listOf(sec("ZZ_TOKEN", "2026-12-01").copy(value = "t1"), sec("ZZ_KEY", "2026-12-01").copy(value = "k1"), RemoteValue("ZZ_MODE", "test", "ZZ_MODE", stamp = "x")))
        val here = listOf(EnvEntry("ZZ_TOKEN", "t1"), EnvEntry("ZZ_KEY", "k2"), EnvEntry("ZZ_MODE", "test", secret = false))
        val there = listOf(sec("ZZ_TOKEN", "2026-12-10"), sec("ZZ_KEY", "2026-12-10"), RemoteValue("ZZ_MODE", "live", "ZZ_MODE", stamp = "y"))
        val rows = RemoteSync.rows(here, base, there, all).associateBy { it.key }
        // Changed on GitHub, value unreadable: asks whether to send mine or leave it.
        assertEquals(SyncState.CHANGED_THERE, rows["ZZ_TOKEN"]!!.state)
        assertTrue(rows["ZZ_TOKEN"]!!.asks)
        assertEquals(SyncState.CONFLICT, rows["ZZ_KEY"]!!.state)
        assertEquals(SyncState.CHANGED_THERE, rows["ZZ_MODE"]!!.state)
        val plan = RemoteSync.plan(here, rows.values.toList(), mapOf("ZZ_TOKEN" to Side.THERE, "ZZ_KEY" to Side.HERE), all) { it.sensitive }
        assertEquals("live", plan.entries.first { it.key == "ZZ_MODE" }.value)
        assertEquals(false, plan.entries.first { it.key == "ZZ_MODE" }.secret)
        assertEquals("t1", plan.entries.first { it.key == "ZZ_TOKEN" }.value)
        assertEquals(listOf("ZZ_KEY"), plan.send.map { it.first.key })
        // After the sync the new dates are the base: nothing asks.
        val after = RemoteSync.baseAfter(there, plan.entries, 2, all)
        assertTrue(RemoteSync.rows(plan.entries, after, there, all).none { it.asks })
    }
}
