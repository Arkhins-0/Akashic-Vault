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

    @Test fun aTreePutSomewhereStandsThere() {
        val (people, copy) = withHerFamily()
        val yours = FamilyLayout.ground(FamilyLayout.layTrees(people).areas.getValue(""))
        // Her family's tree dragged under yours: each ground's top-left is where it was put.
        val map = FamilyLayout.layTrees(people, mapOf("" to (0f to 0f), copy to (0f to yours.height + 100f)))
        val a = FamilyLayout.ground(map.areas.getValue(""))
        val b = FamilyLayout.ground(map.areas.getValue(copy))
        assertEquals(a.x0, b.x0, 0.01f)
        assertEquals(yours.height + 100f, b.y0 - a.y0, 0.01f)
        // Everyone is on the map still, each on their own tree's ground.
        assertEquals(people.map { it.id }.toSet(), map.spots.keys)
        for (p in people) {
            val s = map.spots.getValue(p.id)
            val g = FamilyLayout.ground(map.areas.getValue(p.tree))
            assertTrue(s.x >= g.x0 && s.x + FamilyLayout.CELL <= g.x1 && s.y >= g.y0 && s.y + FamilyLayout.PHOTO <= g.y1, "${p.name} should stand on their tree's ground")
        }
        assertTrue(map.spots.values.all { it.x >= 0f && it.y >= FamilyLayout.TOP })
    }

    @Test fun twoTreesNeverLieOnEachOther() {
        val (people, copy) = withHerFamily()
        // Both put in the same place, as happens when one grows: hers goes to the nearest clear place, yours stays.
        val map = FamilyLayout.layTrees(people, mapOf("" to (0f to 0f), copy to (40f to 30f)))
        val a = FamilyLayout.ground(map.areas.getValue(""))
        val b = FamilyLayout.ground(map.areas.getValue(copy))
        assertTrue(!a.near(b, FamilyLayout.GAP - 1f), "the two grounds should be a gap apart")
        // A tree nobody placed stands right of the ones that were, level with whoever it shares.
        val half = FamilyLayout.layTrees(people, mapOf("" to (500f to 900f)))
        assertTrue(half.spots.getValue(copy).x > half.areas.getValue("").x1)
        assertEquals(half.spots.getValue("mum").y, half.spots.getValue(copy).y)
    }

    @Test fun tidyPacksTheTreesToTheScreensShape() {
        val sizes = listOf("" to (900f to 400f), "a" to (500f to 300f), "b" to (400f to 300f), "c" to (300f to 300f))
        // A wide screen: one line. A tall one: more lines, and never wider than the widest tree needs.
        assertTrue(FamilyLayout.tidy(sizes, across = 4f).values.all { it.second == 0f })
        val tall = FamilyLayout.tidy(sizes, across = 0.5f)
        assertEquals(3, tall.values.map { it.second }.distinct().size)
        assertTrue(sizes.all { (t, size) -> tall.getValue(t).first + size.first <= 900f })
        // In between they wrap, in order, and none lies on another.
        val at = FamilyLayout.tidy(sizes, across = 1.4f)
        val grounds = sizes.map { (t, size) -> at.getValue(t).let { (x, y) -> FamilyLayout.Ground(x, y, x + size.first, y + size.second) } }
        for (i in grounds.indices) for (j in 0 until i) assertTrue(!grounds[i].near(grounds[j], FamilyLayout.GAP - 1f))
        assertEquals(0f to 0f, at.getValue(""))
        assertEquals(2, at.values.map { it.second }.distinct().size)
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

    // Your sister married your mother's brother, and they have a son.
    private val uncleWed = listOf(
        FamilyPerson(id = "ravi", name = "ZZ Ravi", gender = "m", createdAt = 1),
        FamilyPerson(id = "meena", name = "ZZ Meena", gender = "f", spouses = listOf("ravi"), createdAt = 1),
        FamilyPerson(id = "dad", name = "ZZ Arun", gender = "m", createdAt = 1),
        FamilyPerson(id = "mum", name = "ZZ Kavya", gender = "f", parents = listOf("ravi", "meena"), birthOrder = 1, spouses = listOf("dad"), createdAt = 1),
        FamilyPerson(id = "ganesh", name = "ZZ Ganesh", gender = "m", parents = listOf("ravi", "meena"), birthOrder = 2, createdAt = 1),
        FamilyPerson(id = "me", name = "ZZ Sam", gender = "m", parents = listOf("dad", "mum"), birthOrder = 1, me = true, createdAt = 1),
        FamilyPerson(id = "dee", name = "ZZ Deepa", gender = "f", parents = listOf("dad", "mum"), birthOrder = 2, spouses = listOf("ganesh"), createdAt = 1),
        FamilyPerson(id = "sonu", name = "ZZ Sonu", gender = "m", parents = listOf("dee", "ganesh"), birthOrder = 1, createdAt = 1),
    )

    private fun wed(people: List<FamilyPerson>, a: String, b: String) = Family.Index(people).spousesOf(a).any { it.id == b }

    @Test fun herBrotherMarriedToHerDaughterStaysWithHisWifeUnlessPicked() {
        val side = FamilyEdits.sideOf(uncleWed, "mum")
        assertEquals(setOf("ravi", "meena"), side.goes.toSet())
        assertEquals(setOf("ganesh"), side.tied.toSet())
        val (moved, copy) = FamilyEdits.moveSide(uncleWed, "mum", side.goes.toSet(), ids, 40)
        val by = moved.associateBy { it.id }
        val tree = by.getValue(copy).tree
        // Still your sister's husband and their son's father, here.
        assertEquals("", by.getValue("ganesh").tree)
        assertTrue(wed(moved, "dee", "ganesh"))
        assertEquals(setOf("dee", "ganesh"), by.getValue("sonu").parents.toSet())
        // And his parents' son in their tree, as the same person.
        val there = moved.single { it.sameAs == "ganesh" }
        assertEquals(tree, there.tree)
        assertEquals(setOf("ravi", "meena"), there.parents.toSet())
        assertTrue(FamilyLayout.layTrees(moved).couples.any { setOf(it.first, it.second) == setOf("dee", "ganesh") })
    }

    @Test fun herBrotherPickedToGoKeepsHisMarriageHere() {
        val side = FamilyEdits.sideOf(uncleWed, "mum")
        val (moved, copy) = FamilyEdits.moveSide(uncleWed, "mum", (side.goes + side.tied).toSet(), ids, 40)
        val by = moved.associateBy { it.id }
        val tree = by.getValue(copy).tree
        assertEquals(tree, by.getValue("ganesh").tree)
        assertEquals(setOf("ravi", "meena"), by.getValue("ganesh").parents.toSet())
        // He stands here too, married to your sister, with their son under them both: she isn't left on her own.
        val here = moved.single { it.sameAs == "ganesh" }
        assertEquals("", here.tree)
        assertTrue(wed(moved, "dee", here.id))
        assertEquals(setOf("dee", here.id), by.getValue("sonu").parents.toSet())
        assertTrue(moved.none { it.sameAs == "sonu" })
        assertEquals("Grandfather", Family.Joined(moved).relation("ravi")?.en)
    }

    // ---- two trees made one again ----

    @Test fun herFamilyMovedOutAndMergedBackIsYourTreeAsItWas() {
        val side = FamilyEdits.sideOf(oneTree, "mum")
        val (moved, copy) = FamilyEdits.moveSide(oneTree, "mum", side.goes.toSet(), ids, 40)
        val tree = moved.first { it.id == copy }.tree
        assertEquals(mapOf(copy to "mum", moved.single { it.sameAs == "asha" }.id to "asha"), FamilyEdits.inBoth(moved, tree, ""))
        val back = FamilyEdits.mergeTree(moved, tree, "", ids, 80)
        assertEquals(listOf(""), Family.trees(back))
        assertEquals(oneTree.map { it.id }.toSet(), back.map { it.id }.toSet())
        val was = oneTree.associateBy { it.id }
        for (p in back) {
            val o = was.getValue(p.id)
            assertEquals(o.parents.toSet(), p.parents.toSet(), "${p.id}'s parents")
            assertEquals(o.spouses.toSet(), p.spouses.toSet(), "${p.id}'s husband or wife")
            assertEquals(o.birthOrder, p.birthOrder, "${p.id}'s place in the line")
            assertEquals("", p.sameAs)
        }
        assertEquals("Grandfather", Family.Joined(back).relation("ravi")?.en)
        assertEquals(back.map { it.id }.toSet(), FamilyLayout.layTrees(back).spots.keys)
    }

    @Test fun mergedSheIsOnePersonWithWhatBothTreesSaid() {
        val hers = listOf(
            FamilyPerson(id = "gp", name = "ZZ Ravi", gender = "m", tree = "k2", createdAt = 5),
            FamilyPerson(id = "k2", name = "ZZ Kavya R", gender = "f", tree = "k2", parents = listOf("gp"), notes = "ZZ her note", createdAt = 5,
                photos = listOf(FamilyPhoto("ph2", Attachment("two.jpg", "image/jpeg", "BBBB")))),
        )
        val linked = FamilyEdits.link(yours + hers, "k2", "mum", ids, 60)
        val one = FamilyEdits.mergeTree(linked, "k2", "", ids, 81)
        assertEquals(setOf("dad", "mum", "me", "gp"), one.filter { it.known }.map { it.id }.toSet())
        assertTrue(one.all { it.tree.isEmpty() && it.sameAs.isEmpty() })
        val mum = one.first { it.id == "mum" }
        assertTrue("gp" in mum.parents)
        assertEquals(listOf("dad"), mum.spouses)
        assertEquals("ZZ Kavya", mum.name)
        assertEquals("ZZ her note", mum.notes)
        assertEquals(2, mum.photos.size)
        assertEquals("Grandfather", Family.Joined(one).relation("gp")?.en)
        assertTrue(one.single { it.me }.id == "me")
    }

    @Test fun whenTheOneWhoGoesHeldTheDetailsTheOneWhoStaysGetsThem() {
        // Two trees beside yours; she was first in the one that goes, and only stood for herself in the one that stays.
        val two = yours + listOf(
            FamilyPerson(id = "a1", name = "ZZ Asha", gender = "f", tree = "a1", notes = "ZZ first note", createdAt = 5,
                photos = listOf(FamilyPhoto("pa", Attachment("a.jpg", "image/jpeg", "CCCC")))),
            FamilyPerson(id = "a2", name = "ZZ Anu", gender = "f", tree = "a1", parents = listOf("a1"), createdAt = 5),
            FamilyPerson(id = "b1", name = "ZZ Bala", gender = "m", tree = "b1", createdAt = 6),
            FamilyPerson(id = "b2", name = "ZZ Asha", gender = "f", tree = "b1", spouses = listOf("b1"), createdAt = 6),
        )
        val linked = FamilyEdits.link(two, "a1", "b2", ids, 60)
        assertEquals("a1", linked.first { it.id == "b2" }.sameAs)
        val one = FamilyEdits.mergeTree(linked, "a1", "b1", ids, 82)
        assertEquals(listOf("", "b1"), Family.trees(one))
        assertTrue(one.none { it.id == "a1" })
        val asha = one.first { it.id == "b2" }
        assertEquals("", asha.sameAs)
        assertEquals("ZZ first note", asha.notes)
        assertEquals(1, asha.photos.size)
        assertEquals(listOf("b1"), asha.spouses)
        // Her daughter came over as her daughter.
        assertEquals("b1", one.first { it.id == "a2" }.tree)
        assertTrue("b2" in one.first { it.id == "a2" }.parents)
        // Your own tree wasn't touched.
        assertEquals(yours, one.filter { it.tree.isEmpty() })
    }

    @Test fun treesWithNobodyInBothStandTogetherInOne() {
        val other = listOf(
            FamilyPerson(id = "x1", name = "ZZ Mohan", gender = "m", tree = "x1", createdAt = 5),
            FamilyPerson(id = "x2", name = "ZZ Uma", gender = "f", tree = "x1", parents = listOf("x1"), createdAt = 5),
        )
        val one = FamilyEdits.mergeTree(yours + other, "x1", "", ids, 83)
        assertEquals(listOf(""), Family.trees(one))
        assertTrue("x1" in one.first { it.id == "x2" }.parents)
        assertTrue(FamilyLayout.layTrees(one).spots.keys.containsAll(listOf("dad", "mum", "me", "x1", "x2")))
    }

    @Test fun aMergeThatCantBeRightIsRefusedWithNothingChanged() {
        val (people, copy) = withHerFamily()
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.mergeTree(people, "", copy, ids, 84) }
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.mergeTree(people, copy, copy, ids, 84) }
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.mergeTree(people, "nobody", "", ids, 84) }
        // She has a father and a mother in your tree, and another father in hers: which is right isn't the merge's to say.
        val withParents = people.map { if (it.id == "mum") it.copy(parents = listOf("p1", "p2")) else it } +
            FamilyPerson(id = "p1", name = "ZZ Raman", gender = "m", createdAt = 1) +
            FamilyPerson(id = "p2", name = "ZZ Saroja", gender = "f", spouses = listOf("p1"), createdAt = 1)
        val why = assertFailsWith<FamilyEdits.Refused> { FamilyEdits.mergeTree(withParents, copy, "", ids, 85) }
        assertTrue("ZZ Kavya" in why.why, why.why)
        // A father here and another father there: one man put in twice, most likely. A mother here would have been fine.
        val withFather = people.map { if (it.id == "mum") it.copy(parents = listOf("p1")) else it } + FamilyPerson(id = "p1", name = "ZZ Ravi", gender = "m", createdAt = 1)
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.mergeTree(withFather, copy, "", ids, 86) }
        val withMother = people.map { if (it.id == "mum") it.copy(parents = listOf("p2")) else it } + FamilyPerson(id = "p2", name = "ZZ Saroja", gender = "f", createdAt = 1)
        assertEquals(setOf("p2", "grandpa"), FamilyEdits.mergeTree(withMother, copy, "", ids, 87).first { it.id == "mum" }.parents.toSet())
        // Two "?" for parents here and her father there: one "?" gives him its place, the other stays her other parent.
        val withBlanks = people.map { if (it.id == "mum") it.copy(parents = listOf("q1", "q2")) else it } +
            FamilyPerson(id = "q1", known = false, createdAt = 1) + FamilyPerson(id = "q2", known = false, spouses = listOf("q1"), createdAt = 1)
        val filled = FamilyEdits.mergeTree(withBlanks, copy, "", ids, 90)
        assertEquals(setOf("grandpa", "q2"), filled.first { it.id == "mum" }.parents.toSet())
        assertTrue(filled.none { it.id == "q1" })
        // Said to be the same man first, the merge goes through with him once.
        val same = FamilyEdits.link(withFather, "p1", "grandpa", ids, 88)
        val one = FamilyEdits.mergeTree(same, copy, "", ids, 89)
        assertEquals(listOf("p1"), one.first { it.id == "mum" }.parents)
        assertTrue(one.none { it.id == "grandpa" })
    }
}
