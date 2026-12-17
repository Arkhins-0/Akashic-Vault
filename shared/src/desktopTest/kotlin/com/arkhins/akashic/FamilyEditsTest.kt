package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyEdits.How
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.test.fail

/** The tree's changes, one by one and thousands at random. Everyone here is made up. */
class FamilyEditsTest {
    private var n = 0
    private val newId: () -> String = { "id${++n}" }
    private var clock = 1000L
    private fun now() = ++clock

    private fun person(name: String, g: String = "m", me: Boolean = false) = FamilyPerson(id = newId(), name = "ZZ $name", gender = g, me = me)
    private fun unknown() = FamilyPerson(id = newId(), known = false)

    private fun List<FamilyPerson>.named(name: String) = first { it.name == "ZZ $name" }
    /** "Dad1 ?2 ?3 Sen4": the brothers and sisters of [name] in order, each with their place. */
    private fun List<FamilyPerson>.line(name: String) =
        FamilyEdits.lineUp(this, named(name).id).joinToString(" ") { (if (it.known) it.name.removePrefix("ZZ ") else "?") + it.birthOrder }

    private fun add(people: List<FamilyPerson>, p: FamilyPerson, how: How, base: String? = null, order: Int = 0, inAll: Int = 0, other: String? = null, wed: Int = 0) =
        FamilyEdits.add(people, p, how, base?.let { people.named(it).id }, other?.let { people.named(it).id }, order, inAll, wed, newId, now()).also(::check)

    private fun place(people: List<FamilyPerson>, name: String, order: Int) =
        FamilyEdits.change(people, people.named(name), order, newId = newId, now = now()).also(::check)

    private fun take(people: List<FamilyPerson>, id: String) = FamilyEdits.remove(people, id, newId, now()).also(::check)

    /** What must hold after anything at all. */
    private fun check(people: List<FamilyPerson>) {
        val ids = people.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "ids twice")
        val set = ids.toSet()
        assertTrue(people.count { it.me } <= 1, "more than one you")
        val hasKids = people.flatMap { it.parents }.toSet()
        val married = (people.filter { it.spouses.isNotEmpty() }.map { it.id } + people.flatMap { it.spouses }).toSet()
        fun free(p: FamilyPerson) = FamilyEdits.bare(p) && p.id !in hasKids && p.id !in married
        for (p in people) {
            assertTrue(p.parents.size <= 2 && p.parents.all { it in set && it != p.id }, "parents of ${p.id}")
            assertTrue(p.spouses.all { it in set && it != p.id }, "spouses of ${p.id}")
            assertTrue(p.birthOrder in 0..200, "place of ${p.id}")
            if (p.parents.isEmpty()) assertEquals(0, p.birthOrder, "a place without parents")
            // Nobody is their own ancestor.
            val seen = mutableSetOf<String>(); val up = ArrayDeque(p.parents)
            while (up.isNotEmpty()) { val a = up.removeLast(); if (a == p.id) fail("${p.id} is their own ancestor"); if (seen.add(a)) people.first { it.id == a }.parents.forEach { up += it } }
        }
        for ((_, group) in people.filter { it.parents.isNotEmpty() }.groupBy { it.parents.sorted() }) {
            val placed = group.filter { it.birthOrder > 0 }.map { it.birthOrder }
            assertEquals(placed.size, placed.toSet().size, "two in one place: " + group.joinToString { it.shown + it.birthOrder })
            val open = (1..(placed.maxOrNull() ?: 0)).count { it !in placed }
            val unplaced = group.count { it.birthOrder == 0 }
            assertTrue(open <= unplaced, "a place nobody holds: " + group.joinToString { it.shown + it.birthOrder })
            assertTrue(group.none { free(it) && it.birthOrder == 0 }, "a ? with no place: " + group.joinToString { it.shown + it.birthOrder })
        }
        if (people.size > 1) assertTrue(people.none { it.parents.isEmpty() && free(it) }, "a ? tied to nobody")
        // Tidy again changes nothing.
        assertEquals(people, FamilyEdits.tidy(people, null, { fail("tidy made someone on its second go") }, clock), "tidy isn't settled")
        // The map can always be drawn, everyone on it, nobody on top of another.
        val map = FamilyLayout.lay(people)
        assertEquals(people.size, map.spots.size, "someone isn't on the map")
        assertTrue(map.spots.values.all { it.x.isFinite() && it.y.isFinite() }, "a place that isn't a number")
        for ((_, row) in map.spots.values.groupBy { it.row }) {
            val xs = row.map { it.x }.sorted()
            for (i in 1 until xs.size) assertTrue(xs[i] - xs[i - 1] >= FamilyLayout.STEP - 0.5f, "two people on top of each other")
        }
        val index = Family.Index(people)
        people.forEach { Family.relation(index, it.id) }
    }

    /** Me, my father, then his 4th brother: what was done on the phone. */
    private fun fatherAndFourthBrother(): List<FamilyPerson> {
        var t = add(emptyList(), person("Me", me = true), How.ALONE)
        t = add(t, person("Dad"), How.PARENT, "Me")
        return add(t, person("Sen"), How.SIBLING, "Dad", order = 4)
    }

    @Test fun addingTheFourthBrotherMakesFourChildren() {
        val t = fatherAndFourthBrother()
        // Dad is one of the first three, which one isn't known yet: two "?" and him.
        assertEquals("?1 ?2 Dad0 Sen4", t.line("Dad"))
    }

    @Test fun makingDadTheFirstLeavesNoStray() {
        val t = place(fatherAndFourthBrother(), "Dad", 1)
        assertEquals("Dad1 ?2 ?3 Sen4", t.line("Dad"))
    }

    @Test fun anyPlaceForDadKeepsFourChildren() {
        assertEquals("?1 Dad2 ?3 Sen4", place(fatherAndFourthBrother(), "Dad", 2).line("Dad"))
        assertEquals("?1 ?2 Dad3 Sen4", place(fatherAndFourthBrother(), "Dad", 3).line("Dad"))
        // The 4th is Sen's: Dad there moves Sen up into the open place.
        assertEquals("?1 ?2 Sen3 Dad4", place(fatherAndFourthBrother(), "Dad", 4).line("Dad"))
        assertEquals("?1 ?2 ?3 Sen4 Dad5", place(fatherAndFourthBrother(), "Dad", 5).line("Dad"))
    }

    @Test fun theStrayAlreadyOnThePhoneIsCleared() {
        // As the old rules left it: a "?" swapped out of the 1st place into no place at all.
        var t = place(fatherAndFourthBrother(), "Dad", 1)
        val parents = t.named("Dad").parents
        t = t + FamilyPerson(id = "stray", known = false, parents = parents)
        val tidy = FamilyEdits.tidy(t, null, newId, now())
        check(tidy)
        assertEquals("Dad1 ?2 ?3 Sen4", tidy.line("Dad"))
    }

    @Test fun aParentTakenOutByTheOldRulesComesBack() {
        // The old rules let the "?" grandparent go and left the four with their places and nobody joining them.
        val whole = place(fatherAndFourthBrother(), "Dad", 1)
        val gran = whole.named("Dad").parents.single()
        val broken = whole.filter { it.id != gran }.map { it.copy(parents = it.parents - gran) }
        val mended = FamilyEdits.tidy(broken, null, newId, now())
        check(mended)
        assertEquals("Dad1 ?2 ?3 Sen4", mended.line("Dad"))
        assertEquals(1, mended.named("Dad").parents.size)
        // Two families' leftovers can't be told apart: their places are dropped, and the loose "?" with them.
        val two = broken + FamilyPerson(id = "zz-other", name = "ZZ Other", birthOrder = 1)
        val dropped = FamilyEdits.tidy(two, null, newId, now())
        check(dropped)
        assertTrue(dropped.all { it.birthOrder == 0 || it.parents.isNotEmpty() })
        assertTrue(dropped.none { !it.known && it.parents.isEmpty() && Family.Index(dropped).childrenOf(it.id).isEmpty() })
    }

    @Test fun movingAlongTheLineShiftsTheOnesBetween() {
        var t = add(emptyList(), person("Pa"), How.ALONE)
        for ((i, name) in listOf("A", "B", "C", "D").withIndex()) t = add(t, person(name), How.CHILD, "Pa", order = i + 1)
        assertEquals("D1 A2 B3 C4", place(t, "D", 1).line("A"))
        assertEquals("B1 C2 A3 D4", place(t, "A", 3).line("A"))
        assertEquals("A1 B2 C3 D4", place(place(t, "D", 1), "D", 4).line("A"))
        // No place: they keep being one of the four.
        assertEquals("A1 B0 C3 D4", place(t, "B", 0).line("A"))
        assertEquals("A1 B2 C3 D4", place(place(t, "B", 0), "B", 2).line("A"))
    }

    @Test fun aNewChildFillsAQuestionMarkOrPushesTheRest() {
        var t = add(emptyList(), person("Pa"), How.ALONE)
        t = add(t, person("A"), How.CHILD, "Pa", order = 1)
        t = add(t, person("C"), How.CHILD, "Pa", order = 3)
        assertEquals("A1 ?2 C3", t.line("A"))
        assertEquals("A1 B2 C3", add(t, person("B"), How.CHILD, "Pa", order = 2).line("A"))
        assertEquals("N1 A2 ?3 C4", add(t, person("N"), How.CHILD, "Pa", order = 1).line("A"))
        assertEquals("A1 ?2 C3 ?4 ?5 N6", add(t, person("N"), How.CHILD, "Pa", order = 6).line("A"))
        assertEquals("A1 ?2 C3 N4 ?5 ?6", add(t, person("N"), How.CHILD, "Pa", order = 4, inAll = 6).line("A"))
    }

    @Test fun anUnknownChildAlwaysGetsAPlace() {
        var t = add(emptyList(), person("Pa"), How.ALONE)
        t = add(t, person("A"), How.CHILD, "Pa", order = 1)
        t = add(t, unknown(), How.CHILD, "Pa")
        assertEquals("A1 ?2", t.line("A"))
    }

    @Test fun takingOutClosesTheLine() {
        var t = add(emptyList(), person("Pa"), How.ALONE)
        for ((i, name) in listOf("A", "B", "C").withIndex()) t = add(t, person(name), How.CHILD, "Pa", order = i + 1)
        assertEquals("A1 C2", take(t, t.named("B").id).line("A"))
        // A "?" taken out goes for good.
        var q = add(t, person("F"), How.CHILD, "Pa", order = 5)
        assertEquals("A1 B2 C3 ?4 F5", q.line("A"))
        q = take(q, FamilyEdits.lineUp(q, q.named("A").id)[3].id)
        assertEquals("A1 B2 C3 F4", q.line("A"))
    }

    @Test fun aParentWithChildrenBecomesAQuestionMarkFirst() {
        var t = add(emptyList(), person("Pa"), How.ALONE)
        t = add(t, person("A"), How.CHILD, "Pa", order = 1)
        t = add(t, person("B"), How.CHILD, "Pa", order = 2)
        val pa = t.named("Pa").id
        assertTrue(FamilyEdits.removal(t, pa) is FamilyEdits.Removal.BecomesUnknown)
        t = take(t, pa)
        assertEquals("A1 B2", t.line("A"))
        assertTrue(!t.first { it.id == pa }.known)
        // Two children hang together through it: it can't go while they do.
        assertTrue(FamilyEdits.removal(t, pa) is FamilyEdits.Removal.Holds)
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.remove(t, pa, newId, now()) }
        t = take(t, t.named("B").id)
        t = take(t, pa)
        assertEquals(listOf("ZZ A"), t.map { it.name })
    }

    @Test fun aNewParentIsEveryBrothersParent() {
        var t = fatherAndFourthBrother()
        t = add(t, person("Gran", "f"), How.PARENT, "Dad")
        val gran = t.named("Gran").id
        assertTrue(FamilyEdits.lineUp(t, t.named("Dad").id).all { gran in it.parents })
        assertEquals("?1 ?2 Dad0 Sen4", t.line("Dad"))
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.add(t, person("Third"), How.PARENT, t.named("Dad").id, newId = newId, now = now()) }
    }

    @Test fun marriagesAreNumberedWithNoGaps() {
        var t = add(emptyList(), person("Raja"), How.ALONE)
        t = add(t, person("Amma", "f"), How.SPOUSE, "Raja")
        t = add(t, person("Bindu", "f"), How.SPOUSE, "Raja")
        t = add(t, person("First", "f"), How.SPOUSE, "Raja", wed = 1)
        val index = Family.Index(t)
        assertEquals(listOf("ZZ First", "ZZ Amma", "ZZ Bindu"), index.marriages(t.named("Raja").id).map { it.name })
        assertEquals(listOf(1, 2, 3), index.marriages(t.named("Raja").id).map { it.wedOrder })
        t = take(t, t.named("Amma").id)
        assertEquals(listOf(1, 2), Family.Index(t).marriages(t.named("Raja").id).map { it.wedOrder })
    }

    /** Uncle, then his wife, then a child added from him: the three are one family, whichever order they came in. */
    @Test fun aLoneSpouseIsTheOtherParent() {
        var t = add(emptyList(), person("Uncle"), How.ALONE)
        t = add(t, person("Aunt", "f"), How.SPOUSE, "Uncle")
        t = add(t, person("Cousin", "f"), How.CHILD, "Uncle")
        assertEquals(setOf(t.named("Uncle").id, t.named("Aunt").id), t.named("Cousin").parents.toSet())
        // The children first, the wife after.
        var g = add(emptyList(), person("Gramps"), How.ALONE)
        g = add(g, person("Dad", me = true), How.CHILD, "Gramps", order = 1)
        g = add(g, person("Sis", "f"), How.CHILD, "Gramps", order = 2)
        g = add(g, person("Gran", "f"), How.SPOUSE, "Gramps")
        assertTrue(listOf("Dad", "Sis").all { g.named(it).parents.toSet() == setOf(g.named("Gramps").id, g.named("Gran").id) })
        assertEquals("Dad1 Sis2", g.line("Dad"))
        assertEquals("Mother", Family.relation(Family.Index(g), g.named("Gran").id)!!.en)
        // A "?" that stood in for the mother gives her its place and goes.
        var h = add(emptyList(), person("Me", me = true), How.ALONE)
        h = add(h, person("Bro"), How.SIBLING, "Me")
        h = add(h, person("Pa"), How.PARENT, "Me")
        assertEquals(1, h.count { !it.known })
        h = add(h, person("Ma", "f"), How.SPOUSE, "Pa")
        assertEquals(0, h.count { !it.known })
        assertTrue(listOf("Me", "Bro").all { h.named(it).parents.toSet() == setOf(h.named("Pa").id, h.named("Ma").id) })
        assertEquals(1, Family.Index(h).marriages(h.named("Pa").id).size)
        // With two wives nobody is guessed.
        var w = add(emptyList(), person("Raja"), How.ALONE)
        w = add(w, person("Son", me = true), How.CHILD, "Raja")
        w = add(w, person("Amma", "f"), How.SPOUSE, "Raja")
        w = add(w, person("Bindu", "f"), How.SPOUSE, "Raja")
        assertEquals(setOf(w.named("Raja").id, w.named("Amma").id), w.named("Son").parents.toSet())
        w = add(w, person("Late"), How.CHILD, "Raja")
        assertEquals(listOf(w.named("Raja").id), w.named("Late").parents)
        // A couple stands side by side on the map, their children under the middle of their line.
        val map = FamilyLayout.lay(g)
        val (a, b) = map.spots.getValue(g.named("Gramps").id) to map.spots.getValue(g.named("Gran").id)
        assertEquals(FamilyLayout.STEP, kotlin.math.abs(a.x - b.x), 0.5f)
    }

    /** A wife with no children of her own stays beside her husband when he moves over his children. */
    @Test fun aSecondSpouseStaysBeside() {
        var t = add(emptyList(), person("Raja"), How.ALONE)
        t = add(t, person("Amma", "f"), How.SPOUSE, "Raja")
        t = add(t, person("Bindu", "f"), How.SPOUSE, "Raja")
        for (i in 1..5) t = add(t, person("Kid$i", me = i == 1), How.CHILD, "Raja", other = "Amma", order = i)
        // Their own husbands and wives make the row under wider on one side, so the parents move over.
        for (i in 1..5) t = add(t, person("In$i", "f"), How.SPOUSE, "Kid$i")
        val map = FamilyLayout.lay(t)
        val xs = listOf("Amma", "Raja", "Bindu").map { map.spots.getValue(t.named(it).id).x }.sorted()
        assertEquals(FamilyLayout.STEP, xs[1] - xs[0], 0.5f)
        assertEquals(FamilyLayout.STEP, xs[2] - xs[1], 0.5f)
        assertEquals("Father's wife", Family.relation(Family.Index(t), t.named("Bindu").id)!!.pathEn)
        assertEquals("Stepmother", Family.relation(Family.Index(t), t.named("Bindu").id)!!.en)
        // Up the tree there's no one word, so it starts from the nearest one there is.
        var u = add(emptyList(), person("Me", me = true), How.ALONE)
        u = add(u, person("Dad"), How.PARENT, "Me")
        u = add(u, person("Gramps"), How.PARENT, "Dad")
        u = add(u, person("Gran", "f"), How.SPOUSE, "Gramps")
        u = add(u, person("Other", "f"), How.SPOUSE, "Gramps")
        assertEquals("Grandmother", Family.relation(Family.Index(u), u.named("Gran").id)!!.en)
        assertEquals("Grandfather's wife", Family.relation(Family.Index(u), u.named("Other").id)!!.en)
    }

    @Test fun brokenLinksAreMended() {
        val a = FamilyPerson(id = "a", name = "ZZ A", parents = listOf("b", "gone", "a"), spouses = listOf("a", "nobody"), me = true, updatedAt = 1)
        val b = FamilyPerson(id = "b", name = "ZZ B", parents = listOf("a"), me = true, updatedAt = 2)
        val t = FamilyEdits.tidy(listOf(a, b), null, newId, now())
        check(t)
        assertEquals(1, t.count { it.me })
    }

    /** Thousands of changes at random, the rules checked after each. */
    @Test fun nothingAtRandomBreaksTheTree() {
        repeat(60) { round ->
            val r = Random(round)
            var t = add(emptyList(), person("Me$round", me = true), How.ALONE)
            var names = 0
            repeat(45) { step ->
                val who = t[r.nextInt(t.size)]
                val fresh = if (r.nextInt(5) == 0) unknown().copy(gender = listOf("", "m", "f")[r.nextInt(3)]) else person("P${round}_${names++}", listOf("m", "f", "t", "")[r.nextInt(4)], me = r.nextInt(25) == 0)
                val before = t
                try {
                    t = when (r.nextInt(12)) {
                        0, 1 -> FamilyEdits.add(t, fresh, How.PARENT, who.id, newId = newId, now = now())
                        2 -> FamilyEdits.add(t, fresh, How.SPOUSE, who.id, wed = r.nextInt(4), newId = newId, now = now())
                        3, 4 -> FamilyEdits.add(t, fresh, How.CHILD, who.id, Family.Index(t).spousesOf(who.id).randomOrNull(r)?.id, r.nextInt(7), if (r.nextInt(4) == 0) r.nextInt(8) else 0, newId = newId, now = now())
                        5, 6 -> FamilyEdits.add(t, fresh, How.SIBLING, who.id, order = r.nextInt(7), inAll = if (r.nextInt(4) == 0) r.nextInt(8) else 0, newId = newId, now = now())
                        7, 8, 9 -> FamilyEdits.change(t, who.copy(known = r.nextInt(6) != 0, me = who.me || r.nextInt(30) == 0), r.nextInt(8), Family.Index(t).spousesOf(who.id).randomOrNull(r)?.id, r.nextInt(4), newId, now())
                        else -> FamilyEdits.remove(t, who.id, newId, now())
                    }
                } catch (e: FamilyEdits.Refused) { t = before }
                if (t.isEmpty()) t = add(emptyList(), person("Me${round}_$step", me = true), How.ALONE)
                try { check(t) } catch (e: Throwable) { throw AssertionError("round $round step $step: ${e.message}", e) }
            }
        }
    }
}
