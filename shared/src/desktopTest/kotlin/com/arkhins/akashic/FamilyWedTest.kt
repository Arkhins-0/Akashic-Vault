package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyHtml
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyMap
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.Marriage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Marrying two people who are already in the tree, undoing a tie, and the map that comes of it: birth order kept,
 * children under their parents, and no line behind anyone. Everyone here is made up.
 */
class FamilyWedTest {
    private var n = 0
    private val ids = { "new${n++}" }
    private var clock = 100L

    private fun p(id: String, g: String, parents: List<String> = emptyList(), spouses: List<String> = emptyList(), order: Int = 0, me: Boolean = false) =
        FamilyPerson(id = id, name = "ZZ " + id.replaceFirstChar { it.uppercaseChar() }, gender = g, parents = parents, spouses = spouses, birthOrder = order, me = me, createdAt = 1)

    private val sisters = listOf("anu", "bala", "kala", "divya", "esha")

    /** Grandparents, their two sons, the elder's wife and five daughters, the eldest married. */
    private val family = listOf(
        p("mani", "m"), p("devi", "f", spouses = listOf("mani")),
        p("ravi", "m", parents = listOf("mani", "devi"), order = 1), p("velu", "m", parents = listOf("mani", "devi"), order = 2),
        p("meena", "f", spouses = listOf("ravi")),
        p("anu", "f", parents = listOf("ravi", "meena"), order = 1), p("bala", "f", parents = listOf("ravi", "meena"), order = 2),
        p("kala", "f", parents = listOf("ravi", "meena"), order = 3, me = true),
        p("divya", "f", parents = listOf("ravi", "meena"), order = 4), p("esha", "f", parents = listOf("ravi", "meena"), order = 5),
        p("ganesh", "m", spouses = listOf("anu")),
    )

    private fun marry(people: List<FamilyPerson>, a: String, b: String) = FamilyEdits.marry(people, a, b, newId = ids, now = ++clock)
    private fun wed(people: List<FamilyPerson>, a: String, b: String) = Family.Index(people).spousesOf(a).any { it.id == b }

    /** Every line on the map, corner by corner: the marriage lines that go round, and each child's line from their parents. */
    private fun lines(map: FamilyMap): List<List<Pair<Float, Float>>> =
        map.wires.map { it.points } + map.buses.flatMap { bus ->
            FamilyLayout.trunks(bus, map.spots).flatMap { from -> bus.kids.mapNotNull { k -> map.spots[k]?.let { FamilyLayout.drop(bus, from, k, it) } } }
        }

    /** What the map promises whoever is married to whom. */
    private fun check(people: List<FamilyPerson>): FamilyMap {
        val map = FamilyLayout.lay(people)
        assertEquals(people.map { it.id }.toSet(), map.spots.keys, "everyone is on the map")
        // Nobody shares a place.
        assertEquals(map.spots.size, map.spots.values.map { it.row to it.x }.toSet().size)
        for (c in people) for (parent in c.parents) assertTrue(map.spots.getValue(parent).row < map.spots.getValue(c.id).row, "${c.id} stands below ${parent}")
        // Brothers and sisters in birth order, left to right.
        val xs = sisters.map { map.spots.getValue(it).x }
        assertEquals(xs.sorted(), xs, "the five sisters keep their order")
        for (line in lines(map)) for ((a, b) in line.zipWithNext()) {
            assertTrue(a.first == b.first || a.second == b.second, "a line runs straight across or straight down")
            val x1 = minOf(a.first, b.first); val x2 = maxOf(a.first, b.first)
            val y1 = minOf(a.second, b.second); val y2 = maxOf(a.second, b.second)
            for ((id, s) in map.spots) {
                val behind = x2 > s.x + 14 && x1 < s.x + FamilyLayout.CELL - 14 && y2 > s.y + 1 && y1 < s.y + FamilyLayout.PHOTO + 50
                assertFalse(behind, "a line passes behind $id")
                if (a.first == b.first && y1 < s.y && y2 > s.y + FamilyLayout.PHOTO)
                    assertTrue(a.first <= s.x || a.first >= s.x + FamilyLayout.CELL, "a line runs down through $id's place")
            }
        }
        // Two marriage lines never run down the same way, one on the other.
        val downs = map.wires.flatMapIndexed { i, w -> w.points.zipWithNext().filter { (a, b) -> a.first == b.first }.map { (a, b) -> Triple(i, a.first, minOf(a.second, b.second) to maxOf(a.second, b.second)) } }
        for (one in downs) for (two in downs) if (one.first < two.first && kotlin.math.abs(one.second - two.second) < 2f)
            assertTrue(minOf(one.third.second, two.third.second) - maxOf(one.third.first, two.third.first) < 12f, "two marriage lines lie on each other")
        // Every marriage is drawn: side by side, or with a line that goes round.
        for (q in people) for (s in Family.Index(people).spousesOf(q.id)) {
            val a = map.spots.getValue(q.id); val b = map.spots.getValue(s.id)
            assertTrue(FamilyLayout.beside(a, b) || map.wires.any { setOf(it.a, it.b) == setOf(q.id, s.id) }, "${q.id} and ${s.id} have a line")
        }
        return map
    }

    @Test fun theTreeAsItWasStillStandsTheSame() {
        val map = check(family)
        assertTrue(map.wires.isEmpty())
        assertTrue(FamilyLayout.beside(map.spots.getValue("anu"), map.spots.getValue("ganesh")))
    }

    @Test fun twoSistersMarryTheSameMan() {
        val people = marry(family, "bala", "ganesh")
        assertTrue(wed(people, "anu", "ganesh") && wed(people, "bala", "ganesh"))
        val by = people.associateBy { it.id }
        assertEquals(1, by.getValue("anu").wedOrder)
        assertEquals(2, by.getValue("bala").wedOrder)
        val map = check(people)
        // He stands between them: both marriages side by side, nobody out of turn.
        assertTrue(map.wires.isEmpty())
        // A third sister's line goes over the one between.
        val three = check(marry(people, "kala", "ganesh"))
        assertEquals(1, three.wires.size)
    }

    @Test fun aNieceMarriesHerMothersBrotherAndHeComesDownARow() {
        val index = Family.Index(family)
        assertNull(Family.closeKin(index, "kala", "velu"))
        val people = marry(family, "kala", "velu")
        val map = check(people)
        assertTrue(FamilyLayout.beside(map.spots.getValue("kala"), map.spots.getValue("velu")))
        assertEquals(map.spots.getValue("ravi").row + 1, map.spots.getValue("velu").row)
    }

    @Test fun closeFamilyIsNamedAndStillAllowed() {
        val index = Family.Index(family)
        assertEquals("father", Family.closeKin(index, "kala", "ravi"))
        assertEquals("daughter", Family.closeKin(index, "ravi", "kala"))
        assertEquals("grandfather", Family.closeKin(index, "kala", "mani"))
        assertEquals("sister", Family.closeKin(index, "kala", "anu"))
        assertNull(Family.closeKin(index, "kala", "ganesh"))

        val people = marry(family, "kala", "ravi")
        assertTrue(wed(people, "kala", "ravi") && wed(people, "ravi", "meena"))
        assertEquals(listOf("meena", "ravi"), people.first { it.id == "kala" }.parents.sorted())
        val map = check(people)
        assertTrue(map.spots.getValue("ravi").row < map.spots.getValue("kala").row)
        assertEquals(1, map.wires.size)

        check(marry(family, "kala", "mani"))
    }

    @Test fun herSonWithHerFatherMarriesTheDivorcedWife() {
        var people = marry(family, "kala", "ravi")
        people = FamilyEdits.tidy(people + p("surya", "m", parents = listOf("kala", "ravi"), order = 1), "surya", ids, ++clock)
        val first = check(people)
        assertEquals(first.spots.getValue("kala").row + 1, first.spots.getValue("surya").row)
        assertNotNull(first.buses.first { "surya" in it.kids }.trunk)

        people = FamilyEdits.setMarriage(people, "ravi", "meena", Marriage.DIVORCED, 0, 0, ++clock)
        assertEquals("grandmother", Family.closeKin(Family.Index(people), "surya", "meena"))
        people = marry(people, "surya", "meena")
        val map = check(people)
        assertEquals(2, map.wires.size)
        // Each stretch of a line has its list of crossings, and the page draws them all.
        for (w in map.wires) assertEquals(w.points.size - 1, w.hops.size)
        val page = FamilyHtml.page(people, emptyMap(), intArrayOf(2026, 12, 22), "22 Dec 2026")
        assertTrue("class=\"wed" in page)
    }

    @Test fun whatCannotBeMarriedSaysWhy() {
        assertFailsWith<FamilyEdits.Refused> { marry(family, "anu", "ganesh") }
        assertFailsWith<FamilyEdits.Refused> { marry(family, "anu", "anu") }
        assertFailsWith<FamilyEdits.Refused> { marry(family, "anu", "nobody") }
    }

    @Test fun aTieIsUndoneAndBothStay() {
        val apart = FamilyEdits.disconnect(marry(family, "bala", "ganesh"), "bala", "ganesh", ids, ++clock)
        assertFalse(wed(apart, "bala", "ganesh"))
        assertTrue(wed(apart, "anu", "ganesh"))
        assertEquals(family.map { it.id }.toSet(), apart.map { it.id }.toSet())

        val links = FamilyEdits.links(family, "kala").map { it.first.id to it.second }
        assertEquals(setOf("ravi" to FamilyEdits.Link.PARENT, "meena" to FamilyEdits.Link.PARENT), links.toSet())

        val loose = FamilyEdits.disconnect(family, "kala", "meena", ids, ++clock).associateBy { it.id }
        assertEquals(listOf("ravi"), loose.getValue("kala").parents)
        assertTrue(loose.getValue("kala").oneParent)
        // The sisters born after her move up a place in the line she left.
        assertEquals(listOf(1, 2, 3, 4), listOf("anu", "bala", "divya", "esha").map { loose.getValue(it).birthOrder })
        assertEquals(family.size, loose.size)

        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.disconnect(family, "kala", "velu", ids, ++clock) }
    }
}
