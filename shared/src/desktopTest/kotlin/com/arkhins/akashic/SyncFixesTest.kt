package com.arkhins.akashic

import com.arkhins.akashic.dev.CellState
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.SyncState
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The sync and map fixes from the review plan, with ZZ data only. */
class SyncFixesTest {
    @Test fun gitHubNamesMatchWithoutCase() {
        val here = listOf(EnvEntry("zz_api_key", "zz-value-1"))
        val there = listOf(RemoteValue("ZZ_API_KEY", null, "ZZ_API_KEY", sensitive = true))
        // Matched without case: one row, under the spelling used here, so the plan finds its entry.
        val folded = RemoteSync.rows(here, null, there, fold = true)
        assertEquals(listOf("zz_api_key"), folded.map { it.key })
        assertEquals(SyncState.HIDDEN, folded.single().state)
        // Matched by exact case (Vercel), they stay two names.
        assertEquals(setOf(SyncState.NEW_HERE, SyncState.NEW_THERE), RemoteSync.rows(here, null, there).map { it.state }.toSet())
        // The "in step" check folds too, so a first look keeps a base instead of asking.
        assertEquals(1, RemoteSync.inStep(here, null, there, 5, fold = true)?.values?.size)
    }

    @Test fun aSyncThatStopsPartWayLeavesTheRestWaitingNotInConflict() {
        val old = RemoteCopy(1, listOf(RemoteValue("ZZ_A", "a1"), RemoteValue("ZZ_B", "b1")))
        val here = listOf(EnvEntry("ZZ_A", "a2"), EnvEntry("ZZ_B", "b2"))
        // ZZ_A went through; ZZ_B was refused, so the service still holds b1.
        val there = listOf(RemoteValue("ZZ_A", "a2"), RemoteValue("ZZ_B", "b1"))
        val base = RemoteSync.baseAfterPartial(there, here, 2, { it.secret }, old, setOf("ZZ_A"))
        assertEquals(mapOf("ZZ_A" to "a2", "ZZ_B" to "b1"), base.values.associate { it.key to it.value })
        val rows = RemoteSync.rows(here, base, there).associateBy { it.key }
        assertEquals(SyncState.SAME, rows.getValue("ZZ_A").state)
        assertEquals(SyncState.CHANGED_HERE, rows.getValue("ZZ_B").state)
    }

    @Test fun theRemovedMarkComesOffWhenTheServiceHasTheNameAgain() {
        val entries = listOf(EnvEntry("ZZ_BACK", "v", gone = true), EnvEntry("ZZ_STILL_GONE", "w", gone = true))
        val after = RemoteSync.unmark(entries, listOf(RemoteValue("zz_back", null)), fold = true)
        assertEquals(listOf(false, true), after.map { it.gone })
    }

    @Test fun aValueClearedHereIsOneToGetBackNotTheSame() {
        val here = listOf(EnvEntry("ZZ_CLEARED", ""))
        val there = listOf(RemoteValue("ZZ_CLEARED", "zz-there-1"))
        val base = RemoteCopy(1, listOf(RemoteValue("ZZ_CLEARED", "zz-there-1")))
        assertEquals(SyncState.CHANGED_THERE, RemoteSync.rows(here, base, there).single().state)
    }

    @Test fun aLocalLookingNameIsNotRedOnTheMap() {
        val env = EnvFile(id = "e1", project = "api", environment = "prod", entries = listOf(EnvEntry("PORT", "3000"), EnvEntry("ZZ_KEY", "zz-key-0001")))
        val vercel = EnvFile(id = "v", project = "web", environment = "", kind = "vercel", entries = listOf(EnvEntry("ZZ_KEY", "zz-key-0001", targets = listOf("production"))))
        val sets = listOf(env, vercel)
        val grid = KeyMap.grid(KeyMap.build(sets), sets)
        val port = grid.rows.first { it.key == "PORT" }
        val vercelColumn = grid.columns.first { it.label == "Production" }
        assertEquals(CellState.MAYBE_LOCAL, grid.cell(port, vercelColumn).state)
        assertFalse(grid.needsLook(port))
    }

    @Test fun namesThatDifferOnlyByCaseAreOneRowOnTheMap() {
        val env = EnvFile(id = "e1", project = "api", environment = "prod", entries = listOf(EnvEntry("ZZ_TOKEN", "zz-tok-0001")))
        val other = EnvFile(id = "e2", project = "api", environment = "dev", entries = listOf(EnvEntry("zz_token", "zz-tok-0001")))
        assertEquals(1, KeyMap.build(listOf(env, other)).count { it.key.equals("ZZ_TOKEN", true) })
    }

    @Test fun valuesTheServiceShowsOpenlyAreShownWithoutDots() {
        val entries = listOf(EnvEntry("ZZ_REGION", "zz-1"), EnvEntry("ZZ_SECRET", "zz-2"), EnvEntry("ZZ_LOCAL_ONLY", "zz-3"))
        val there = listOf(RemoteValue("zz_region", "zz-1", plain = true), RemoteValue("ZZ_SECRET", null, sensitive = true))
        val after = RemoteSync.showPlain(entries, there, fold = true)
        assertEquals(listOf(true, false, false), after.map { it.plain })
        // Nothing to change gives back the same list, so a look that changes nothing saves nothing.
        kotlin.test.assertSame(after, RemoteSync.showPlain(after, there, fold = true))
        // A value the service hides again goes back to dots.
        assertEquals(false, RemoteSync.showPlain(after, listOf(RemoteValue("ZZ_REGION", null, sensitive = true)), fold = true).first().plain)
    }

    @Test fun longSetsGroupNamesByHowTheyStart() {
        val names = listOf("ZZAWS_KEY", "ZZAWS_SECRET", "ZZAWS_REGION", "NEXT_PUBLIC_ZZ_A", "NEXT_PUBLIC_ZZ_B", "NEXT_PUBLIC_ZZ_C", "ZZSES_ONE", "PORT")
        val groups = com.arkhins.akashic.ui.screens.prefixGroups(names.map { EnvEntry(it, "v") })
        assertEquals(listOf("NEXT_PUBLIC_", "ZZAWS_"), groups.keys.toList())
        assertEquals(3, groups.getValue("ZZAWS_").size)
    }

    @Test fun valuesShowByTheChoiceUnderSecurity() {
        val view = com.arkhins.akashic.vault.SettingsStore
        val shown = { a: Boolean, b: Boolean, v: Int -> com.arkhins.akashic.ui.screens.shownByDefault(a, b, v) }
        // A secret stays dots unless all are shown; a plain value shows unless all are hidden.
        assertEquals(listOf(false, false, true), listOf(view.VALUES_HIDDEN, view.VALUES_PLAIN, view.VALUES_ALL).map { shown(true, false, it) })
        assertEquals(listOf(false, true, true), listOf(view.VALUES_HIDDEN, view.VALUES_PLAIN, view.VALUES_ALL).map { shown(false, false, it) })
        assertEquals(true, shown(true, true, view.VALUES_PLAIN))
        assertEquals(1, com.arkhins.akashic.vault.AppSettings().valueView)
    }

    @Test fun theDifferenceBetweenTwoValuesIsFound() {
        val diff = { a: String, b: String -> com.arkhins.akashic.ui.screens.differenceBounds(a, b) }
        // Shared start and end; the middle is what differs.
        assertEquals(7 to 5, diff("zz-key-AAAA-tail", "zz-key-B-tail"))
        assertEquals(6 to 0, diff("zz-abc", "zz-abcdef"))
        // Equal values share everything, and the end never overlaps the start.
        assertEquals(4 to 0, diff("zzzz", "zzzz"))
        assertEquals(0 to 0, diff("", "zz"))
    }

    @Test fun supabaseIsNotNamedAfterOneOfManyOrganizations() {
        val name = { p: String, o: Map<String, String> -> com.arkhins.akashic.sync.supabaseName(p, o) }
        assertEquals("zz@zz.test", name("zz@zz.test", mapOf("a" to "ZZ Org")))
        assertEquals("ZZ Org", name("", mapOf("a" to "ZZ Org")))
        assertEquals("Supabase", name("", mapOf("a" to "ZZ Org", "b" to "ZZ Other")))
        assertEquals("Supabase", name("", emptyMap()))
    }

    @Test fun theLatestReleaseSkipsDraftsAndPreReleases() {
        fun r(tag: String, draft: Boolean = false, pre: Boolean = false) =
            com.arkhins.akashic.sync.GitHubRelease(tag, "", "2026-12-01T00:00:00Z", draft, pre, "https://github.com/zz/zz/releases/tag/$tag", emptyList())
        val list = listOf(r("v3", draft = true), r("v2-beta", pre = true), r("v1"))
        assertEquals("v1", com.arkhins.akashic.ui.screens.latestOf(list)?.tag)
        assertEquals("https://github.com/zz/zz-app/archive/refs/tags/v1.0%2Bzz.zip",
            com.arkhins.akashic.ui.screens.sourceZip("zz/zz-app", "v1.0+zz"))
    }
}
