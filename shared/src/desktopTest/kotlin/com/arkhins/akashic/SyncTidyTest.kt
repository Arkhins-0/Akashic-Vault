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

/** Blank lines around a value don't make it different, and Sync takes the newer change. */
class SyncTidyTest {
    private fun r(k: String, v: String?, stamp: String = "") = RemoteValue(k, v, "id_$k", v == null, listOf("production"), stamp = stamp)

    @Test fun blankLinesAroundAValueAreTheSameValue() {
        val json = "{\n  \"zz\": 1\n}"
        val rows = RemoteSync.rows(listOf(EnvEntry("ZZ_JSON", "\n$json\n\n")), null, listOf(r("ZZ_JSON", "$json\n")))
        assertEquals(SyncState.SAME, rows.single().state)
        // A real change inside still shows.
        val changed = RemoteSync.rows(listOf(EnvEntry("ZZ_JSON", "{\n  \"zz\": 2\n}")), null, listOf(r("ZZ_JSON", json)))
        assertEquals(SyncState.CONFLICT, changed.single().state)
    }

    @Test fun syncTakesTheNewerChange() {
        val base = RemoteCopy(1, listOf(r("ZZ_FIXED_HERE", "old"), r("ZZ_FIXED_THERE", "old"), r("ZZ_NO_TIME", "old")))
        val here = listOf(EnvEntry("ZZ_FIXED_HERE", "right"), EnvEntry("ZZ_FIXED_THERE", "wrong"), EnvEntry("ZZ_NO_TIME", "mine"))
        // 2026-12-16T10:00:00Z is 1_797_415_200_000 ms.
        val there = listOf(
            r("ZZ_FIXED_HERE", "wrong", "2026-12-16T10:00:00Z"),
            r("ZZ_FIXED_THERE", "right", "2026-12-16T10:00:00Z"),
            r("ZZ_NO_TIME", "theirs"),
        )
        val rows = RemoteSync.rows(here, base, there)
        assertTrue(rows.all { it.state == SyncState.CONFLICT })
        val at = RemoteSync.stampMillis("2026-12-16T10:00:00Z")!!
        val picked = RemoteSync.newest(rows, mapOf("ZZ_FIXED_HERE" to at + 60_000, "ZZ_FIXED_THERE" to at - 60_000, "ZZ_NO_TIME" to at))
        assertEquals(Side.HERE, picked["ZZ_FIXED_HERE"])
        assertEquals(Side.THERE, picked["ZZ_FIXED_THERE"])
        // No time from the service: it still asks.
        assertTrue("ZZ_NO_TIME" !in picked)
    }
}
