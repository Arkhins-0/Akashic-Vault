package com.arkhins.akashic

import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.sync.NeonBranch
import com.arkhins.akashic.sync.NeonProject
import com.arkhins.akashic.sync.SupabaseKey
import com.arkhins.akashic.ui.screens.GetHere
import com.arkhins.akashic.ui.screens.Into
import com.arkhins.akashic.vault.EnvFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "Get from Neon" and "Get from Supabase": what becomes a config, and what counts as saved already. */
class GetDbTest {
    private val into = Into("p1", "zz/zz-app", "")

    @Test
    fun neonBranchesNotSavedBecomeConfigs() {
        val project = NeonProject("zz-proj-1", "zz-db", "zz-region", 17, "", true)
        val main = NeonBranch("br-zz-main", "main", true, "ready", false)
        val dev = NeonBranch("br-zz-dev", "dev", false, "ready", false)
        val empty = NeonBranch("br-zz-empty", "empty", false, "ready", false)
        val entries = DbSets.neonEntries("postgresql://zz-user:zz-pass@zz-host-pooler.zz-example.com/zzdb", "postgresql://zz-user:zz-pass@zz-host.zz-example.com/zzdb")
        val saved = listOf(EnvFile(project = "zz-db", environment = "main", entries = emptyList(), kind = Service.OTHER.id, service = DbSets.NEON, remoteId = DbSets.neonId("zz-proj-1", "br-zz-main")))
        val places = GetHere.neon(project, "zz-db", listOf(main to entries, dev to entries, empty to emptyList()), saved, into)
        // main is linked with no values yet: it is offered to fill in, and dev becomes a config.
        assertEquals(listOf("main", "dev"), places.map { it.label })
        assertEquals(saved[0], places[0].linked)
        val filled = places[0].make(setOf("DATABASE_URL"))
        assertEquals(listOf("DATABASE_URL"), filled.entries.map { it.key })
        val made = places[1].make()
        assertEquals("zz-proj-1/br-zz-dev", made.remoteId)
        assertEquals("p1", made.projectId)
        assertTrue(DbSets.isNeon(made))
        assertTrue(made.entries.any { it.key == "DATABASE_URL" })
        // A config typed by hand under the branch's name counts as saved.
        val typed = listOf(EnvFile(project = "zz-db", environment = "Dev", entries = emptyList(), kind = Service.OTHER.id, service = DbSets.NEON))
        assertTrue(GetHere.neonSaved(typed, "zz-proj-1", dev))
    }

    @Test
    fun supabaseKeysComeOnce() {
        val keys = listOf(SupabaseKey("anon", "legacy", "zz-anon-0000"), SupabaseKey("service_role", "legacy", null))
        val places = GetHere.supabase("zzref", "zz-shop", keys, emptyList(), into)
        assertEquals(listOf("Keys"), places.map { it.label })
        // The key Supabase kept back comes as its name.
        assertEquals(1, places[0].hidden)
        val made = places[0].make()
        assertEquals("zzref", made.remoteId)
        assertTrue(DbSets.isSupabase(made))
        assertTrue(GetHere.supabase("zzref", "zz-shop", keys, listOf(made), into).isEmpty())
    }
}
