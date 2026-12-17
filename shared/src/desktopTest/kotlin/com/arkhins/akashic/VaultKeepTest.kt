package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.PointFailed
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The bin, restore points and password history: nothing deleted or overwritten is lost at once. */
class VaultKeepTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private fun vault(store: MemoryStore = MemoryStore()): Vault = runBlocking { Vault(store).also { it.create("zz test pw".toCharArray()) } }

    @Test fun aDeletedItemWaitsInTheBinAndComesBack() {
        val v = vault()
        val l = v.saveLogin(LoginItem(name = "ZZ Site", username = "zz@example.com", password = "zz-pass-1"))
        v.delete(l.id)
        assertTrue(v.logins.value.isEmpty())
        assertEquals(1, v.binSize.value)
        assertEquals(listOf(l.id), v.binned.value?.ids)
        val row = v.binEntries().single()
        assertEquals("ZZ Site", row.title)
        assertEquals("zz@example.com", row.detail)
        assertEquals(Vault.TYPE_LOGIN, row.type)
        // The bin is this device's: a backup or the cloud copy doesn't carry it.
        assertTrue(v.parseBackup(v.backup()!!)!!.bin.isEmpty())

        assertEquals(1, v.restoreFromBin(listOf(l.id)))
        assertEquals("zz-pass-1", v.logins.value.single().password)
        assertEquals(l.id, v.logins.value.single().id)
        assertEquals(0, v.binSize.value)
        assertEquals(0, v.restoreFromBin(listOf(l.id)))
    }

    @Test fun deletedForGoodIsGone() {
        val v = vault()
        val a = v.saveLogin(LoginItem(name = "ZZ A", password = "a"))
        val b = v.saveLogin(LoginItem(name = "ZZ B", password = "b"))
        v.deleteAll(listOf(a.id, b.id))
        assertEquals(2, v.binSize.value)
        assertEquals(setOf(a.id, b.id), v.binned.value?.ids?.toSet())
        v.deleteFromBin(listOf(a.id))
        assertEquals(listOf("ZZ B"), v.binEntries().map { it.title })
        v.emptyBin()
        assertEquals(0, v.binSize.value)
        assertEquals(0, v.restoreFromBin(listOf(a.id, b.id)))
    }

    @Test fun aQuietDeleteOffersNoUndoButStillWaitsInTheBin() {
        val v = vault()
        val a = v.saveLogin(LoginItem(name = "ZZ A", password = "a"))
        v.delete(a.id, quiet = true)
        assertNull(v.binned.value)
        assertEquals(1, v.binSize.value)
    }

    @Test fun aDeleteOnOneDeviceCanBeUndoneOnAnother() = runBlocking {
        val phone = vault()
        val l = phone.saveLogin(LoginItem(name = "ZZ Shared", password = "zz-pass-2"))
        val pc = Vault(MemoryStore())
        assertTrue(pc.restore(pc.parseBackup(phone.backup()!!)!!, "zz test pw"))

        phone.delete(l.id)
        assertTrue(pc.mergeFromCloud(pc.parseBackup(phone.backup()!!)!!))
        assertTrue(pc.logins.value.isEmpty())
        // What the phone deleted waits in the PC's bin too.
        assertEquals("ZZ Shared", pc.binEntries().single().title)

        assertEquals(1, pc.restoreFromBin(listOf(l.id)))
        assertTrue(phone.mergeFromCloud(phone.parseBackup(pc.backup()!!)!!))
        assertEquals("zz-pass-2", phone.logins.value.single().password)
        // Back in the vault, so no longer in the phone's bin.
        assertEquals(0, phone.binSize.value)
    }

    @Test fun aReplacedPasswordIsKept() {
        val v = vault()
        var l = v.saveLogin(LoginItem(name = "ZZ Site", password = "first"))
        assertTrue(l.history.isEmpty())
        l = v.saveLogin(l.copy(password = "second"))
        l = v.saveLogin(l.copy(notes = "zz"))               // another change keeps the history as it is
        l = v.saveLogin(l.copy(password = "third"))
        assertEquals(listOf("second", "first"), l.history.map { it.value })
        // Going back to an earlier one doesn't list it twice.
        l = v.saveLogin(l.copy(password = "first"))
        assertEquals(listOf("third", "second"), l.history.map { it.value })
        assertEquals(l.history, v.logins.value.single().history)
        // Only so many are kept.
        repeat(15) { n -> l = v.saveLogin(l.copy(password = "p$n")) }
        assertEquals(LoginItem.HISTORY, l.history.size)
        assertEquals("p13", l.history.first().value)
    }

    @Test fun goingBackToARestorePoint() {
        val v = vault()
        val a = v.saveLogin(LoginItem(name = "ZZ A", password = "a1"))
        val b = v.saveLogin(LoginItem(name = "ZZ B", password = "b1"))
        assertTrue(v.keepPoint("Test", force = true))
        assertFalse(v.keepPoint("Test again", force = true))   // nothing changed since
        val point = v.points().single()
        assertEquals(2, point.items)

        v.delete(a.id)                                         // deleted since
        v.saveLogin(b.copy(password = "b2"))                   // changed since
        val c = v.saveLogin(LoginItem(name = "ZZ C", password = "c1"))   // added since
        val diff = v.comparePoint(point.name)!!
        assertEquals(Triple(1, 1, 1), Triple(diff.back, diff.changed, diff.away))

        v.goBackTo(point.name)
        assertEquals(mapOf("ZZ A" to "a1", "ZZ B" to "b1"), v.logins.value.associate { it.name to it.password })
        // What was added since isn't lost: it waits in the bin. And the vault as it was is a point too.
        assertEquals(listOf("ZZ C"), v.binEntries().map { it.title })
        assertEquals(listOf("Before going back", "Test"), v.points().map { it.why })
        assertTrue(v.comparePoint(point.name)!!.nothing)
        assertEquals(1, v.restoreFromBin(listOf(c.id)))
        assertEquals(3, v.logins.value.size)

        assertFailsWith<PointFailed> { v.goBackTo("point-0.json") }
    }

    @Test fun goingBackSyncsLikeAnyChange() = runBlocking {
        val phone = vault()
        val a = phone.saveLogin(LoginItem(name = "ZZ A", password = "a1"))
        phone.keepPoint("Test", force = true)
        val pc = Vault(MemoryStore())
        assertTrue(pc.restore(pc.parseBackup(phone.backup()!!)!!, "zz test pw"))
        phone.delete(a.id)
        pc.mergeFromCloud(pc.parseBackup(phone.backup()!!)!!)
        assertTrue(pc.logins.value.isEmpty())

        phone.goBackTo(phone.points().last().name)
        assertTrue(pc.mergeFromCloud(pc.parseBackup(phone.backup()!!)!!))
        assertEquals("a1", pc.logins.value.single().password)
    }

    @Test fun pointsKeepBigItemsOnceAndOnlySoMany() {
        val store = MemoryStore()
        val v = vault(store)
        v.saveLogin(LoginItem(name = "ZZ Big", password = "x", notes = "n".repeat(40_000)))
        var small = v.saveLogin(LoginItem(name = "ZZ Small", password = "s0"))
        repeat(Vault.MAX_POINTS + 4) { n ->
            small = v.saveLogin(small.copy(password = "s${n + 1}"))
            assertTrue(v.keepPoint("Test $n", force = true))
        }
        assertEquals(Vault.MAX_POINTS, v.points().size)
        assertEquals(Vault.MAX_POINTS, v.pointCount.value)
        assertEquals(1, store.map.keys.count { it.startsWith("point-blob-") })
        assertEquals(Vault.MAX_POINTS, store.map.keys.count { it.startsWith("point-") && it.endsWith(".json") })
        // The oldest one left still opens, big item and all.
        v.goBackTo(v.points().last().name)
        assertEquals(40_000, v.logins.value.first { it.name == "ZZ Big" }.notes.length)
        assertEquals("s5", v.logins.value.first { it.name == "ZZ Small" }.password)

        // A point younger than the gap isn't followed by another, unless forced.
        v.saveLogin(small.copy(password = "later"))
        assertFalse(v.keepPoint("Daily", gap = Vault.DAY))

        v.destroy()
        assertTrue(store.map.keys.none { it.startsWith("point") }, store.map.keys.toString())
    }

    @Test fun aPersonClearedInTheTreeComesBackInTheirPlace() {
        val v = vault()
        var n = 0
        val id = { "zz${++n}" }
        var people = FamilyEdits.add(emptyList(), FamilyPerson(id = "me", name = "ZZ Arun", me = true), FamilyEdits.How.ALONE, newId = id, now = 1)
        people = FamilyEdits.add(people, FamilyPerson(id = "dad", name = "ZZ Mohan", gender = "m"), FamilyEdits.How.PARENT, base = "me", newId = id, now = 2)
        v.setFamily(people)
        assertEquals(0, v.binSize.value)

        // Taken out while they have a child: they stay as "?", and what they were waits in the bin.
        v.setFamily(FamilyEdits.remove(v.family.value, "dad", id, 3))
        assertEquals("", v.family.value.first { it.id == "dad" }.name)
        assertNull(v.binned.value)
        assertEquals("ZZ Mohan", v.binEntries().single().title)

        assertEquals(1, v.restoreFromBin(listOf("dad")))
        val dad = v.family.value.first { it.id == "dad" }
        assertEquals("ZZ Mohan", dad.name)
        assertEquals("m", dad.gender)
        assertTrue("dad" in v.family.value.first { it.id == "me" }.parents)
        assertEquals(0, v.binSize.value)
        assertNotNull(v.family.value.singleOrNull { it.me })
    }

    @Test fun fillingInACleardPersonAgainDropsTheOldDetails() {
        val v = vault()
        var n = 0
        val id = { "zz${++n}" }
        var people = FamilyEdits.add(emptyList(), FamilyPerson(id = "me", name = "ZZ Arun", me = true), FamilyEdits.How.ALONE, newId = id, now = 1)
        people = FamilyEdits.add(people, FamilyPerson(id = "dad", name = "ZZ Mohan"), FamilyEdits.How.PARENT, base = "me", newId = id, now = 2)
        v.setFamily(people)
        v.setFamily(FamilyEdits.remove(v.family.value, "dad", id, 3))
        assertEquals(1, v.binSize.value)
        v.setFamily(v.family.value.map { if (it.id == "dad") it.copy(known = true, name = "ZZ Someone Else") else it })
        assertEquals(0, v.binSize.value)
        assertEquals("ZZ Someone Else", v.family.value.first { it.id == "dad" }.name)
    }
}
