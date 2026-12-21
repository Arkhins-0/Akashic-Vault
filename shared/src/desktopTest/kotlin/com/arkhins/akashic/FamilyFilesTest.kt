package com.arkhins.akashic

import com.arkhins.akashic.vault.Attachment
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyEdits.How
import com.arkhins.akashic.vault.FamilyFiles
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilyPhoto
import com.arkhins.akashic.vault.Labeled
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Zip, GEDZIP, the locked family file, CSV, contacts and import preview and merge. Everyone is made up. */
@OptIn(ExperimentalEncodingApi::class)
class FamilyFilesTest {
    private var n = 0
    private val newId: () -> String = { "f${++n}" }
    private var clock = 7000L

    /** A small tree built the way the app builds one, with ids starting [prefix]. */
    private fun tree(prefix: String, build: (add: (String, String, How, String?, FamilyPerson) -> String) -> Unit): List<FamilyPerson> {
        var t = emptyList<FamilyPerson>()
        var k = 0
        val ids = { "$prefix${++k}" }
        build({ name, g, how, base, p ->
            val id = ids()
            t = FamilyEdits.add(t, p.copy(id = id, name = name, gender = g), how, base, newId = ids, now = ++clock)
            id
        })
        return t
    }

    private fun photo(bytes: ByteArray) = FamilyPhoto(id = "ph1", image = Attachment(name = "a.jpg", type = "image/jpeg", data = Base64.Default.encode(bytes)), caption = "ZZ Wedding")

    private fun family(): List<FamilyPerson> = tree("p") { add ->
        val me = add("ZZ Sam Rivera", "m", How.ALONE, null, FamilyPerson(me = true, born = FamilyDate(1990, 8, 14), tags = listOf("ZZ tag"), notes = "ZZ line one\nZZ line two"))
        add("ZZ Dad Rivera", "m", How.PARENT, me, FamilyPerson(photos = listOf(photo(byteArrayOf(1, 2, 3, 4, 5)))))
        add("ZZ Mum Rivera", "f", How.PARENT, me, FamilyPerson())
    }

    @Test fun zipRoundTripStoredAndDeflated() {
        val bin = ByteArray(300) { it.toByte() }
        val back = assertNotNull(FamilyFiles.unzip(FamilyFiles.zip(listOf("a.txt" to "ZZ héllo".encodeToByteArray(), "dir/b.bin" to bin, "empty" to ByteArray(0)))))
        assertEquals("ZZ héllo", back.getValue("a.txt").decodeToString())
        assertContentEquals(bin, back.getValue("dir/b.bin"))
        assertEquals(0, back.getValue("empty").size)

        val text = "ZZ squeeze me ".repeat(500)
        val bytes = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> z.putNextEntry(ZipEntry("d.txt")); z.write(text.encodeToByteArray()); z.closeEntry() } }.toByteArray()
        assertEquals(text, assertNotNull(FamilyFiles.unzip(bytes)).getValue("d.txt").decodeToString())

        assertNull(FamilyFiles.unzip(byteArrayOf(1, 2, 3)))
        assertNull(FamilyFiles.unzip(ByteArray(100) { 7 }))
    }

    @Test fun gedzipKeepsNamesTiesAndAPhoto() {
        val people = family()
        val copy = FamilyPerson(id = "cp", name = "ZZ Copy Person", tree = "p1", sameAs = "p2")
        val back = assertNotNull(FamilyFiles.readGedzip(FamilyFiles.gedzip(people + copy), newId, ++clock)).people
        assertEquals(setOf("ZZ Sam Rivera", "ZZ Dad Rivera", "ZZ Mum Rivera"), back.map { it.name }.toSet())
        val sam = back.first { it.name == "ZZ Sam Rivera" }
        assertEquals(2, sam.parents.size)
        assertEquals(setOf("ZZ Dad Rivera", "ZZ Mum Rivera"), sam.parents.map { id -> back.first { it.id == id }.name }.toSet())
        val dad = back.first { it.name == "ZZ Dad Rivera" }
        assertEquals(1, dad.photos.size)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5), Base64.Default.decode(dad.photos[0].image.data))
        assertEquals("ZZ Wedding", dad.photos[0].caption)
        assertNull(FamilyFiles.readGedzip(FamilyFiles.zip(listOf("x.txt" to byteArrayOf(1))), newId, 1))
    }

    @Test fun lockedFileOpensOnlyWithThePassword() {
        val people = family()
        val bytes = FamilyFiles.seal(people, "ZZ right pass")
        assertTrue(FamilyFiles.isFamilyFile(bytes))
        assertEquals(people, FamilyFiles.open(bytes, "ZZ right pass"))
        assertNull(FamilyFiles.open(bytes, "ZZ wrong pass"))
        assertNull(FamilyFiles.open(byteArrayOf(1, 2, 3), "ZZ right pass"))
        assertFalse(FamilyFiles.isFamilyFile(byteArrayOf(1)))
    }

    @Test fun csvQuotesAndKeepsColumns() {
        val people = tree("c") { add ->
            val me = add("ZZ Sam, \"Sonny\" Rivera", "m", How.ALONE, null, FamilyPerson(born = FamilyDate(1990, 8, 14), notes = "line1\nline2"))
            add("ZZ Dad", "m", How.PARENT, me, FamilyPerson(died = true))
            add("ZZ Mum", "f", How.PARENT, me, FamilyPerson(born = FamilyDate(1965)))
        }
        val text = FamilyFiles.csv(people) { "Self" }
        assertTrue(text.startsWith("Name,Gender,Born,Died,Relation,Father,Mother,Spouses,Tags,Notes\r\n"))
        assertContains(text, "\"ZZ Sam, \"\"Sonny\"\" Rivera\",Male,14/8/1990,,Self,ZZ Dad,ZZ Mum,,,\"line1\nline2\"\r\n")
        assertContains(text, "ZZ Dad,Male,,Yes,Self,,,ZZ Mum,,\r\n")
        assertContains(text, "ZZ Mum,Female,1965,,Self,,,ZZ Dad,,\r\n")
    }

    @Test fun contactsBuildAMotherTie() {
        val contacts = listOf(
            ContactItem(id = "c1", first = "ZZ Sam", last = "Rivera", birthday = ContactDate(8, 14, 1990), relations = listOf(Labeled("ZZ Mina Rivera", "Mother"), Labeled("ZZ Nobody", "Friend"))),
            ContactItem(id = "c2", first = "ZZ Mina", last = "Rivera"),
        )
        val read = FamilyFiles.fromContacts(contacts, emptyList(), newId, ++clock)
        val sam = read.people.first { it.name == "ZZ Sam Rivera" }
        val mina = read.people.first { it.name == "ZZ Mina Rivera" }
        assertEquals("c1", sam.contactId)
        assertEquals(FamilyDate(1990, 8, 14), sam.born)
        assertEquals("f", mina.gender)
        assertEquals("c2", mina.contactId)
        assertTrue(mina.id in sam.parents)
        assertEquals(2, read.people.size)
    }

    @Test fun contactsReuseWhoIsAlreadyThere() {
        val mina = FamilyPerson(id = "e1", name = "zz mina rivera", gender = "f", createdAt = 1, updatedAt = 1)
        val contacts = listOf(ContactItem(id = "c1", first = "ZZ Sam", last = "Rivera", relations = listOf(Labeled("ZZ Mina Rivera", "Mother"))))
        val read = FamilyFiles.fromContacts(contacts, listOf(mina), newId, ++clock)
        val sam = read.people.first { it.contactId == "c1" }
        assertEquals(listOf("e1"), sam.parents)
        assertEquals(1, read.people.size)
    }

    private fun mine() = tree("m") { add ->
        val ravi = add("ZZ Ravi Kumar", "m", How.ALONE, null, FamilyPerson(me = true, born = FamilyDate(1960), notes = "ZZ mine note"))
        add("ZZ Anu Kumar", "f", How.SPOUSE, ravi, FamilyPerson())
    }

    private fun theirs() = tree("t") { add ->
        val ravi = add("zz ravi kumar", "m", How.ALONE, null, FamilyPerson(born = FamilyDate(1960), notes = "ZZ theirs note"))
        add("ZZ Anu Kumar", "f", How.SPOUSE, ravi, FamilyPerson())
        add("ZZ Mira Kumar", "f", How.CHILD, ravi, FamilyPerson())
        add("ZZ Zed Stranger", "m", How.ALONE, null, FamilyPerson(me = true))
    }

    @Test fun previewFindsNewSameAndDiffering() {
        val p = FamilyFiles.preview(mine(), theirs())
        assertEquals(setOf("ZZ Mira Kumar", "ZZ Zed Stranger"), p.fresh.map { it.name }.toSet())
        assertEquals(listOf("ZZ Anu Kumar"), p.same.map { it.first.name })
        assertEquals(1, p.differs.size)
        val (m, t, diffs) = p.differs[0]
        assertEquals("m1", m.id)
        assertEquals("zz ravi kumar", t.name)
        assertEquals(setOf("name", "notes"), diffs.map { it.field }.toSet())
    }

    @Test fun mergeKeepsMineUnlessAskedAndRemapsIds() {
        val kept = FamilyFiles.merge(mine(), theirs(), emptySet(), newId, ++clock)
        val ravi = kept.first { it.id == "m1" }
        assertEquals("ZZ Ravi Kumar", ravi.name)
        assertEquals("ZZ mine note", ravi.notes)
        assertTrue(ravi.me)
        val mira = kept.first { it.name == "ZZ Mira Kumar" }
        assertEquals(setOf("m1", "m2"), mira.parents.toSet())
        assertEquals(1, kept.count { it.name == "ZZ Ravi Kumar" || it.name.equals("zz ravi kumar", true) })
        assertEquals(1, kept.count { it.me })
        assertFalse(kept.first { it.name == "ZZ Zed Stranger" }.me)

        val taken = FamilyFiles.merge(mine(), theirs(), setOf("m1" to "notes", "m1" to "name"), newId, ++clock)
        val ravi2 = taken.first { it.id == "m1" }
        assertEquals("ZZ theirs note", ravi2.notes)
        assertEquals("zz ravi kumar", ravi2.name)
        assertEquals(4, taken.size)
    }
}
