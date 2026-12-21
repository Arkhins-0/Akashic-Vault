package com.arkhins.akashic

import com.arkhins.akashic.vault.Attachment
import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilyPhoto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Your mother's own family as a second tree beside yours, joined through her. Everyone here is made up. */
class FamilyTreesTest {
    private var n = 0
    private val ids = { "new${n++}" }

    private val yours = listOf(
        FamilyPerson(id = "dad", name = "ZZ Arun", gender = "m", createdAt = 1),
        FamilyPerson(id = "mum", name = "ZZ Kavya", gender = "f", spouses = listOf("dad"), createdAt = 1,
            photos = listOf(FamilyPhoto("ph", Attachment("face.jpg", "image/jpeg", "AAAA")))),
        FamilyPerson(id = "me", name = "ZZ Sam", gender = "m", parents = listOf("dad", "mum"), me = true, createdAt = 1),
    )

    /** Her family's tree started, and her father added to her there. */
    private fun withHerFamily(): Pair<List<FamilyPerson>, String> {
        val (started, copy) = FamilyEdits.startTree(yours, "mum", ids, 10)
        val grandpa = FamilyPerson(id = "grandpa", name = "ZZ Ravi", gender = "m")
        return FamilyEdits.add(started, grandpa, FamilyEdits.How.PARENT, base = copy, newId = ids, now = 11) to copy
    }

    @Test fun herFamilysTreeStandsApartWithHerInIt() {
        val (people, copy) = withHerFamily()
        val c = people.first { it.id == copy }
        assertEquals(copy, c.tree)
        assertEquals("mum", c.sameAs)
        assertEquals("ZZ Kavya", c.name)
        // Her photo is kept once, in your tree, and shown from there.
        assertTrue(c.photos.isEmpty())
        assertEquals(1, Family.withTwins(people).first { it.id == copy }.photos.size)
        // Her father joined the tree she stands in, not yours.
        assertEquals(copy, people.first { it.id == "grandpa" }.tree)
        assertEquals(listOf("", copy), Family.trees(people))
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.startTree(people, "mum", ids, 12) }
    }

    @Test fun herFatherThereIsYourGrandfather() {
        val (people, copy) = withHerFamily()
        val joined = Family.Joined(people)
        assertEquals("Grandfather", joined.relation("grandpa")?.en)
        assertEquals("Mother", joined.relation(copy)?.en)
        // The way to him runs through her in both trees.
        assertEquals(setOf("me", "mum", copy, "grandpa"), joined.way("grandpa"))
    }

    @Test fun whatsChangedAboutHerThereIsChangedForHerEverywhere() {
        val (people, copy) = withHerFamily()
        val shown = Family.withTwins(people).first { it.id == copy }
        val changed = FamilyEdits.change(people, shown.copy(name = "ZZ Kavya R", notes = "ZZ note"), newId = ids, now = 20)
        assertEquals("ZZ Kavya R", changed.first { it.id == "mum" }.name)
        assertEquals("ZZ note", changed.first { it.id == "mum" }.notes)
        assertEquals("ZZ Kavya R", changed.first { it.id == copy }.name)
        assertTrue(changed.first { it.id == copy }.photos.isEmpty())
        assertTrue(changed.first { it.id == "mum" }.photos.isNotEmpty())
    }

    @Test fun tiesDontReachAcrossTrees() {
        val (people, copy) = withHerFamily()
        // An older version, or a slip, has your father married to her in her family's tree: that tie goes.
        val crossed = people.map { if (it.id == copy) it.copy(spouses = listOf("dad")) else it }
        val tidy = FamilyEdits.tidy(crossed, null, ids, 30)
        assertTrue(tidy.first { it.id == copy }.spouses.isEmpty())
        assertTrue(tidy.none { it.me && it.tree.isNotEmpty() })
    }

    // Her family built in your own tree: her parents, her sister (married to your father's brother) and her brother's family.
    private val oneTree = listOf(
        FamilyPerson(id = "raman", name = "ZZ Raman", gender = "m", createdAt = 1),
        FamilyPerson(id = "saroja", name = "ZZ Saroja", gender = "f", spouses = listOf("raman"), createdAt = 1),
        FamilyPerson(id = "ravi", name = "ZZ Ravi", gender = "m", createdAt = 1),
        FamilyPerson(id = "meena", name = "ZZ Meena", gender = "f", spouses = listOf("ravi"), createdAt = 1),
        FamilyPerson(id = "dad", name = "ZZ Arun", gender = "m", parents = listOf("raman", "saroja"), birthOrder = 1, createdAt = 1),
        FamilyPerson(id = "karthik", name = "ZZ Karthik", gender = "m", parents = listOf("raman", "saroja"), birthOrder = 2, createdAt = 1),
        FamilyPerson(id = "mum", name = "ZZ Kavya", gender = "f", parents = listOf("ravi", "meena"), birthOrder = 1, spouses = listOf("dad"), createdAt = 1),
        FamilyPerson(id = "asha", name = "ZZ Asha", gender = "f", parents = listOf("ravi", "meena"), birthOrder = 2, spouses = listOf("karthik"), createdAt = 1),
        FamilyPerson(id = "ganesh", name = "ZZ Ganesh", gender = "m", parents = listOf("ravi", "meena"), birthOrder = 3, createdAt = 1),
        FamilyPerson(id = "uma", name = "ZZ Uma", gender = "f", spouses = listOf("ganesh"), createdAt = 1),
        FamilyPerson(id = "anu", name = "ZZ Anu", gender = "f", parents = listOf("ganesh", "uma"), birthOrder = 1, createdAt = 1),
        FamilyPerson(id = "meera", name = "ZZ Meera", gender = "f", parents = listOf("karthik", "asha"), birthOrder = 1, createdAt = 1),
        FamilyPerson(id = "me", name = "ZZ Sam", gender = "m", parents = listOf("dad", "mum"), birthOrder = 1, me = true, createdAt = 1),
    )

    @Test fun herSideIsPickedOutWithTheOnesMarriedIntoYoursLeftToChoose() {
        val side = FamilyEdits.sideOf(oneTree, "mum")
        assertEquals(setOf("ravi", "meena", "ganesh", "uma", "anu"), side.goes.toSet())
        assertEquals(setOf("asha", "meera"), side.tied.toSet())
    }

    @Test fun herFamilyMovesToItsOwnTreeAndStaysYourFamily() {
        val side = FamilyEdits.sideOf(oneTree, "mum")
        val (moved, copy) = FamilyEdits.moveSide(oneTree, "mum", side.goes.toSet(), ids, 40)
        val by = moved.associateBy { it.id }
        val tree = by.getValue(copy).tree
        for (id in listOf("ravi", "meena", "ganesh", "uma", "anu")) assertEquals(tree, by.getValue(id).tree, "$id should have moved")
        // She is her parents' 1st daughter there, and your father's wife here.
        assertEquals(setOf("ravi", "meena"), by.getValue(copy).parents.toSet())
        assertEquals(1, by.getValue(copy).birthOrder)
        assertTrue(by.getValue("mum").parents.isEmpty())
        assertEquals(listOf("dad"), by.getValue("mum").spouses)
        // Your aunt stayed with your father's brother, and stands in her family's tree too, as their 2nd daughter.
        assertEquals("", by.getValue("asha").tree)
        assertEquals(listOf("karthik"), by.getValue("asha").spouses)
        val ashaThere = moved.single { it.sameAs == "asha" }
        assertEquals(tree, ashaThere.tree)
        assertEquals(setOf("ravi", "meena"), ashaThere.parents.toSet())
        assertEquals(2, ashaThere.birthOrder)
        // Nobody's relation to you changed.
        val joined = Family.Joined(moved)
        assertEquals("Grandfather", joined.relation("ravi")?.en)
        assertEquals("Uncle", joined.relation("ganesh")?.en)
        assertEquals("Cousin", joined.relation("anu")?.en)
    }

    @Test fun theTreesStandSideBySideWithHerAtOneHeight() {
        val (people, copy) = withHerFamily()
        val map = FamilyLayout.layTrees(people)
        val a = map.spots.getValue("mum")
        val b = map.spots.getValue(copy)
        assertEquals(a.y, b.y)
        val yourArea = map.areas.getValue("")
        assertTrue(b.x > yourArea.x1, "her family's tree should stand right of yours")
        assertTrue(map.spots.values.all { it.y >= FamilyLayout.TOP })
    }

    @Test fun theQuestionMarksMadeInHerTreeStayInHerTree() {
        val (people, copy) = withHerFamily()
        // Her brother, said to be the 3rd of 4: the open places get a "?" each, there with them.
        val uncle = FamilyPerson(id = "uncle", name = "ZZ Ganesh", gender = "m")
        val more = FamilyEdits.add(people, uncle, FamilyEdits.How.CHILD, base = "grandpa", order = 3, inAll = 4, newId = ids, now = 12)
        val unknown = more.filter { !it.known }
        assertTrue(unknown.isNotEmpty())
        assertTrue(unknown.all { it.tree == copy }, "every \"?\" should be in her tree")
        // And they hold: tidying again changes nobody.
        assertEquals(more.map { it.id }.toSet(), FamilyEdits.tidy(more, null, ids, 13).map { it.id }.toSet())
        // A brother added to her father, who has no parents yet: the "?" they share as parent is there too.
        val brother = FamilyPerson(id = "gbro", name = "ZZ Mani", gender = "m")
        val sib = FamilyEdits.add(more, brother, FamilyEdits.How.SIBLING, base = "grandpa", newId = ids, now = 14)
        val holder = sib.first { it.id == sib.first { p -> p.id == "grandpa" }.parents.single() }
        assertEquals(copy, holder.tree)
        assertEquals(sib.first { it.id == "gbro" }.parents, sib.first { it.id == "grandpa" }.parents)
        assertEquals(sib.map { it.id }.toSet(), FamilyEdits.tidy(sib, null, ids, 15).map { it.id }.toSet())
    }

    @Test fun lostPlacesInTwoTreesAreNotOneFamily() {
        val list = yours + listOf(
            FamilyPerson(id = "x", name = "ZZ X", birthOrder = 1, createdAt = 1),
            FamilyPerson(id = "y", name = "ZZ Y", birthOrder = 2, tree = "y", createdAt = 1),
        )
        val tidy = FamilyEdits.tidy(list, null, ids, 5)
        assertTrue(tidy.first { it.id == "x" }.parents.isEmpty())
        assertTrue(tidy.first { it.id == "y" }.parents.isEmpty())
        assertEquals(list.size, tidy.size)
    }

    @Test fun takenOutOfYourTreeSheStaysInHerFamilysWhole() {
        val (people, copy) = withHerFamily()
        val after = FamilyEdits.remove(Family.withTwins(people), "mum", ids, 40)
        val there = after.first { it.id == copy }
        assertEquals("ZZ Kavya", there.name)
        assertEquals("", there.sameAs)
        assertEquals(1, there.photos.size)
        // Here she has a child, so her place stays as a "?".
        assertTrue(!after.first { it.id == "mum" }.known)
    }

    @Test fun unlinkedEachKeepsTheirOwnPlaceAndTheTreeStays() {
        val (people, copy) = withHerFamily()
        val after = FamilyEdits.unlink(people, "mum", ids, 50)
        val there = after.first { it.id == copy }
        assertEquals("", there.sameAs)
        assertEquals("ZZ Kavya", there.name)
        assertEquals(1, there.photos.size)
        assertEquals(copy, there.tree)
        assertEquals(listOf("grandpa"), there.parents)
        assertEquals(2, Family.trees(after).size)
        assertEquals(null, Family.Joined(after).relation("grandpa")?.en?.takeIf { it == "Grandfather" })
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.unlink(after, "mum", ids, 51) }
    }

    @Test fun twoTreesMadeApartAreLinkedThroughHer() {
        val hers = listOf(
            FamilyPerson(id = "gp", name = "ZZ Ravi", gender = "m", tree = "k2", createdAt = 5),
            FamilyPerson(id = "k2", name = "ZZ Kavya R", gender = "f", tree = "k2", parents = listOf("gp"), notes = "ZZ her note", createdAt = 5,
                photos = listOf(FamilyPhoto("ph2", Attachment("two.jpg", "image/jpeg", "BBBB")))),
        )
        val linked = FamilyEdits.link(yours + hers, "k2", "mum", ids, 60)
        val k2 = linked.first { it.id == "k2" }
        val mum = linked.first { it.id == "mum" }
        assertEquals("mum", k2.sameAs)
        assertTrue(k2.photos.isEmpty())
        // Hers keeps her own name; the note and the photo from there come over.
        assertEquals("ZZ Kavya", mum.name)
        assertEquals("ZZ her note", mum.notes)
        assertEquals(2, mum.photos.size)
        assertEquals("Grandfather", Family.Joined(linked).relation("gp")?.en)
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.link(linked, "k2", "dad", ids, 61) }
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.link(yours, "mum", "dad", ids, 61) }
    }

    @Test fun herFamilysTreeTakenOutWholeLeavesYoursAsItWas() {
        val (people, copy) = withHerFamily()
        val after = FamilyEdits.removeTree(people, copy, ids, 70)
        assertTrue(after.none { it.tree == copy })
        assertEquals(setOf("dad", "mum", "me"), after.map { it.id }.toSet())
        assertEquals(1, after.first { it.id == "mum" }.photos.size)
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.removeTree(people, "", ids, 71) }
    }

    @Test fun herBrothersWifeGoesWithHerOwnPeople() {
        val withUmasDad = oneTree.map { if (it.id == "uma") it.copy(parents = listOf("umadad")) else it } +
            FamilyPerson(id = "umadad", name = "ZZ Mohan", gender = "m", createdAt = 1)
        val side = FamilyEdits.sideOf(withUmasDad, "mum")
        assertEquals(setOf("ravi", "meena", "ganesh", "uma", "umadad", "anu"), side.goes.toSet())
        assertEquals(setOf("asha", "meera"), side.tied.toSet())
    }
}
