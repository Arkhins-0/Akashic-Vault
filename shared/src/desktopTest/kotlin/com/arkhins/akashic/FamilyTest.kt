package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilySide
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Everyone here is made up. */
class FamilyTest {
    private fun m(id: String, name: String = id, parents: List<String> = emptyList(), order: Int = 0, born: Int = 0, spouses: List<String> = emptyList(), me: Boolean = false, known: Boolean = true) =
        FamilyPerson(id = id, name = name, gender = "m", parents = parents, birthOrder = order, born = FamilyDate(born), spouses = spouses, me = me, known = known)
    private fun f(id: String, name: String = id, parents: List<String> = emptyList(), order: Int = 0, born: Int = 0, spouses: List<String> = emptyList(), known: Boolean = true) =
        FamilyPerson(id = id, name = name, gender = "f", parents = parents, birthOrder = order, born = FamilyDate(born), spouses = spouses, known = known)

    private val gp = listOf("gf", "gm")
    private val mp = listOf("mgf", "mgm")
    private val people = listOf(
        m("ggf", "Muthu"),
        m("gf", "Velu", parents = listOf("ggf"), spouses = listOf("gm")), f("gm", "Kamala"),
        m("u1", parents = gp, order = 1, known = false), m("u2", parents = gp, order = 2, known = false),
        m("dad", "Suresh", parents = gp, order = 3, spouses = listOf("mum")), m("ravi", "Ravi", parents = gp, order = 4, spouses = listOf("lak")),
        f("selvi", "Selvi", parents = gp, order = 5, spouses = listOf("mohan")),
        f("lak", "Lakshmi"), m("mohan", "Mohan"),
        m("cousin", "Arun", parents = listOf("ravi", "lak"), born = 2002), m("vijay", "Vijay", parents = listOf("selvi", "mohan"), born = 1999),
        m("mgf", "Murugan", spouses = listOf("mgm")), f("mgm", known = false),
        m("ganesh", "Ganesh", parents = mp, order = 1), f("mum", "Meena", parents = mp, order = 2), f("latha", "Latha", parents = mp, order = 3),
        m("karthik", "Karthik", parents = listOf("dad", "mum"), order = 1, born = 1993, spouses = listOf("priya")),
        m("me", "Hari", parents = listOf("dad", "mum"), order = 2, born = 1997, spouses = listOf("divya"), me = true),
        f("priya", "Priya"), m("rohan", "Rohan", parents = listOf("karthik", "priya")),
        f("divya", "Divya", parents = listOf("ramesh", "geetha"), order = 2), m("ramesh", "Ramesh", spouses = listOf("geetha")), f("geetha", "Geetha"),
        m("sanjay", "Sanjay", parents = listOf("ramesh", "geetha"), order = 1),
        f("anu", "Anu", parents = listOf("me", "divya"), spouses = listOf("kiran")), m("kiran", "Kiran"),
    )
    private val index = Family.Index(people)

    private fun en(id: String) = Family.relation(index, id)!!.en
    private fun ta(id: String) = Family.relation(index, id)!!.ta

    @Test fun parentsAndGrandparents() {
        assertEquals("Father", en("dad")); assertEquals("Appa", ta("dad"))
        assertEquals("Mother", en("mum")); assertEquals("Amma", ta("mum"))
        assertEquals("Grandfather", en("gf")); assertEquals("Thatha", ta("gf"))
        assertEquals("Father's father", Family.relation(index, "gf")!!.pathEn)
        assertEquals("Appa's appa", Family.relation(index, "gf")!!.pathTa)
        assertEquals("Great-grandfather", en("ggf")); assertEquals("Kollu thatha", ta("ggf"))
    }

    @Test fun unclesAndAuntsByElderOrYounger() {
        val u1 = Family.relation(index, "u1")!!
        assertEquals("Uncle", u1.en); assertEquals("Periyappa", u1.ta)
        assertEquals("Father's elder brother", u1.pathEn); assertEquals("Appa's anna", u1.pathTa)
        assertEquals(FamilySide.FATHER, u1.side)
        assertEquals("Chithappa", ta("ravi")); assertEquals("Father's younger brother", Family.relation(index, "ravi")!!.pathEn)
        assertEquals("Aunt", en("selvi")); assertEquals("Athai", ta("selvi"))
        assertEquals("Aunt", en("lak")); assertEquals("Chithi", ta("lak"))
        assertEquals("Father's younger brother's wife", Family.relation(index, "lak")!!.pathEn)
        assertEquals("Uncle", en("mohan")); assertEquals("Mama", ta("mohan"))
        assertEquals("Mama", ta("ganesh")); assertEquals(FamilySide.MOTHER, Family.relation(index, "ganesh")!!.side)
        assertEquals("Chithi", ta("latha"))
    }

    @Test fun cousinsParallelAndCross() {
        assertEquals("Cousin", en("cousin")); assertEquals("Thambi", ta("cousin"))
        assertEquals("Cousin", en("vijay")); assertEquals("Machan", ta("vijay"))
    }

    @Test fun brothersAndTheirFamilies() {
        assertEquals("Brother", en("karthik")); assertEquals("Anna", ta("karthik"))
        assertEquals("Elder brother", Family.relation(index, "karthik")!!.pathEn)
        assertEquals("Sister-in-law", en("priya")); assertEquals("Anni", ta("priya"))
        assertEquals("Nephew", en("rohan")); assertEquals("Marumagan", ta("rohan"))
    }

    @Test fun spouseInLawsAndChildren() {
        assertEquals("Wife", en("divya")); assertEquals("Manaivi", ta("divya"))
        assertEquals(FamilySide.SPOUSE, Family.relation(index, "divya")!!.side)
        assertEquals("Father-in-law", en("ramesh")); assertEquals("Maamanaar", ta("ramesh"))
        assertEquals("Mother-in-law", en("geetha")); assertEquals("Maamiyaar", ta("geetha"))
        assertEquals("Brother-in-law", en("sanjay")); assertEquals("Machan", ta("sanjay"))
        assertEquals("Daughter", en("anu")); assertEquals("Magal", ta("anu"))
        assertEquals("Son-in-law", en("kiran")); assertEquals("Maappillai", ta("kiran"))
        assertEquals("You", en("me"))
    }

    @Test fun wordsSetByHandWin() {
        val mine = people.first { it.id == "mohan" }.copy(relationTa = "Maama")
        assertEquals("Maama", Family.words(mine, Family.relation(index, "mohan"), tamil = true))
        assertEquals("Uncle", Family.words(mine, Family.relation(index, "mohan"), tamil = false))
    }

    @Test fun noOneIsYouMeansNoRelation() {
        assertNull(Family.relation(Family.Index(people.map { it.copy(me = false) }), "dad"))
    }

    @Test fun ordinals() {
        assertEquals(listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "101st", "111th"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 101, 111).map(Family::ordinal))
    }

    @Test fun childLineAndBirthOrder() {
        assertEquals("Velu's 1st son", Family.childLine(index, people.first { it.id == "u1" }))
        assertEquals("Velu's 4th son", Family.childLine(index, people.first { it.id == "ravi" }))
        assertEquals(listOf("u1", "u2", "dad", "ravi", "selvi"), index.childrenOf(gp).map { it.id })
        assertEquals(listOf("u1", "u2", "ravi", "selvi"), index.siblings(people.first { it.id == "dad" }).map { it.id })
    }

    @Test fun gapsBecomeUnknowns() {
        // Adding a 7th child to Velu and Kamala leaves the 6th place open.
        assertEquals(listOf(6), Family.gaps(index, gp, 6))
        // A new family where the 3rd son is the first one known: the 1st and 2nd are "?".
        val solo = Family.Index(listOf(m("p"), m("kid", parents = listOf("p"), order = 3)))
        assertEquals(listOf(1, 2), Family.gaps(solo, listOf("p"), 2))
        var n = 0
        val made = Family.placeholders(listOf("p"), listOf(1, 2), { "new${++n}" }, 5L)
        assertEquals(listOf(1, 2), made.map { it.birthOrder })
        assertTrue(made.none { it.known })
        assertEquals(listOf("new1", "new2"), made.map { it.id })
    }

    @Test fun agesGrowByThemselves() {
        val ravi = FamilyPerson(gender = "m", born = FamilyDate(1968, 8, 14))
        assertEquals(58, Family.age(ravi, intArrayOf(2026, 12, 17)))
        assertEquals(57, Family.age(ravi, intArrayOf(2026, 8, 13)))
        assertEquals("58M", Family.tag(ravi, intArrayOf(2026, 12, 17)))
        val about = FamilyPerson(gender = "m", born = Family.bornFromAge(68, 2026), bornAbout = true)
        assertEquals(1958, about.born.year)
        assertEquals("~68M", Family.tag(about, intArrayOf(2026, 12, 17)))
        assertEquals("~69M", Family.tag(about, intArrayOf(2027, 12, 17)))
        val gone = about.copy(died = true, diedOn = FamilyDate(2011))
        assertEquals(53, Family.age(gone, intArrayOf(2026, 12, 17)))
        assertEquals("†53M", Family.tag(gone, intArrayOf(2026, 12, 17)))
        assertEquals("†M", Family.tag(about.copy(died = true), intArrayOf(2026, 12, 17)))
        assertEquals("F", Family.tag(FamilyPerson(gender = "f"), intArrayOf(2026, 1, 1)))
        assertEquals("", Family.tag(FamilyPerson(), intArrayOf(2026, 1, 1)))
        assertEquals("21T", Family.tag(FamilyPerson(gender = "t", born = FamilyDate(2005)), intArrayOf(2026, 12, 17)))
    }

    @Test fun datesShowWhatIsKnown() {
        assertEquals("14 Aug 1968", FamilyDate(1968, 8, 14).show())
        assertEquals("Aug 1968", FamilyDate(1968, 8).show())
        assertEquals("1968", FamilyDate(1968).show())
        assertEquals("", FamilyDate().show())
        assertFalse(FamilyDate().known)
    }

    @Test fun yourLineIsAncestorsDescendantsAndSpouse() {
        val line = Family.myLine(index)
        assertTrue(listOf("me", "dad", "mum", "gf", "gm", "ggf", "mgf", "mgm", "divya", "anu").all { it in line })
        assertFalse("ravi" in line); assertFalse("karthik" in line)
    }

    @Test fun unknownGenderSiblingStaysNeutral() {
        val idx = Family.Index(listOf(m("p"), m("me", parents = listOf("p"), me = true), FamilyPerson(id = "x", parents = listOf("p"))))
        assertEquals("Sibling", Family.relation(idx, "x")!!.en)
        assertEquals("Udanpirappu", Family.relation(idx, "x")!!.ta)
    }

    @Test fun personSurvivesJson() {
        val json = Json { ignoreUnknownKeys = true }
        val p = people.first { it.id == "u1" }.copy(died = true, diedOn = FamilyDate(2011), bornAbout = true, notes = "ZZ test")
        assertEquals(p, json.decodeFromString(FamilyPerson.serializer(), json.encodeToString(FamilyPerson.serializer(), p)))
    }

    @Test fun mapHasNoOverlapsAndGenerationsGoDown() {
        val map = FamilyLayout.lay(people)
        assertEquals(people.size, map.spots.size)
        for ((row, inRow) in map.spots.values.groupBy { it.row }) {
            val xs = inRow.map { it.x }.sorted()
            xs.zipWithNext().forEach { (a, b) -> assertTrue(b - a >= FamilyLayout.STEP - 0.5f, "row $row: $a and $b overlap") }
        }
        for (p in people) for (parent in p.parents) assertTrue(map.spots.getValue(parent).row < map.spots.getValue(p.id).row, "${p.id} under $parent")
        assertEquals(map.spots.getValue("gf").row + 3, map.spots.getValue("anu").row)
    }

    @Test fun mapKeepsCouplesTogetherAndSidesApart() {
        val map = FamilyLayout.lay(people)
        fun x(id: String) = map.spots.getValue(id).x
        assertEquals(FamilyLayout.STEP, abs(x("dad") - x("mum")), 0.5f)
        assertEquals(FamilyLayout.STEP, abs(x("me") - x("divya")), 0.5f)
        assertTrue(x("gf") < x("mgf"), "father's side on the left")
        assertTrue(x("u1") < x("u2") && x("u2") < x("dad"), "brothers in birth order")
        assertTrue(("dad" to "mum") in map.couples || ("mum" to "dad") in map.couples)
    }

    @Test fun familiesGetTheirOwnLanes() {
        val map = FamilyLayout.lay(people)
        fun range(b: com.arkhins.akashic.vault.FamilyBus): Pair<Float, Float> {
            val xs = (b.parents + b.kids).map { map.spots.getValue(it).x }
            return xs.min() to xs.max()
        }
        val buses = map.buses
        for (i in buses.indices) for (j in i + 1 until buses.size) {
            val a = buses[i]; val b = buses[j]
            val rowA = a.parents.maxOf { map.spots.getValue(it).row }; val rowB = b.parents.maxOf { map.spots.getValue(it).row }
            if (rowA != rowB) continue
            val (a0, a1) = range(a); val (b0, b1) = range(b)
            if (a0 <= b1 && b0 <= a1) assertTrue(a.laneY != b.laneY, "${a.parents} and ${b.parents} share a lane")
        }
    }

    @Test fun emptyTreeIsEmptyMap() {
        assertEquals(0, FamilyLayout.lay(emptyList()).spots.size)
    }

    /**
     * Five brothers and sisters, a wide family of childless cousins on their left: the eldest is pushed along to make
     * room, and the ones after him still stand over their own children, with no hole between them. Everyone is made up.
     */
    @Test fun aFamilyPushedAlongKeepsEachCoupleOverTheirChildren() {
        val all = mutableListOf<FamilyPerson>()
        fun p(id: String, g: String, parents: List<String> = emptyList(), spouse: String? = null, order: Int = 0, at: Long = 1) {
            all += FamilyPerson(id = id, name = "ZZ $id", gender = g, parents = parents, spouses = listOfNotNull(spouse), birthOrder = order, createdAt = at)
        }
        p("oa", "m", at = 0); p("ob", "f", spouse = "oa", at = 0)
        for (i in 1..6) p("o$i", "m", listOf("oa", "ob"), order = i, at = 0)
        p("gg", "m"); p("ggw", "f", spouse = "gg")
        val top = listOf("gg", "ggw")
        p("s1", "m", top, order = 1); p("w1", "f", spouse = "s1")
        p("s2", "m", top, order = 2); p("w2", "f", spouse = "s2")
        p("s3", "m", top, order = 3); p("w3", "f", spouse = "s3")
        p("d4", "f", top, order = 4); p("h4", "m", spouse = "d4")
        p("d5", "f", top, order = 5); p("h5", "m", spouse = "d5")
        p("s1a", "f", listOf("s1", "w1"), order = 1); p("s1b", "m", listOf("s1", "w1"), order = 2); p("s1bw", "f", spouse = "s1b")
        p("s1ba", "m", listOf("s1b", "s1bw"), order = 1); p("s1bb", "f", listOf("s1b", "s1bw"), order = 2)
        p("s3a", "m", listOf("s3", "w3"), order = 1); p("s3aw", "f", spouse = "s3a")
        p("s3aa", "m", listOf("s3a", "s3aw"), order = 1); p("s3ab", "m", listOf("s3a", "s3aw"), order = 2)
        p("d4a", "f", listOf("d4", "h4"), order = 1); p("d4aw", "m", spouse = "d4a")
        p("d4aa", "m", listOf("d4a", "d4aw"), order = 1); p("d4ab", "f", listOf("d4a", "d4aw"), order = 2)
        p("d4b", "f", listOf("d4", "h4"), order = 2); p("d4c", "m", listOf("d4", "h4"), order = 3)
        p("d5a", "f", listOf("d5", "h5"), order = 1); p("d5b", "m", listOf("d5", "h5"), order = 2)
        val map = FamilyLayout.lay(all)
        fun x(id: String) = map.spots.getValue(id).x
        fun middle(vararg ids: String) = ids.map { x(it) }.let { (it.min() + it.max()) / 2 }
        val step = FamilyLayout.STEP
        // The eldest was pushed along, past the cousins.
        assertTrue(x("s1") > x("o6"))
        // Each couple over the middle of their children.
        for ((couple, kids) in listOf(
            listOf("s1", "w1") to listOf("s1a", "s1b"), listOf("s3", "w3") to listOf("s3a"),
            listOf("d4", "h4") to listOf("d4a", "d4b", "d4c"), listOf("d5", "h5") to listOf("d5a", "d5b"),
            listOf("s3a", "s3aw") to listOf("s3aa", "s3ab"),
        )) assertTrue(abs(middle(*couple.toTypedArray()) - middle(*kids.toTypedArray())) <= step / 2 + 1f, "$couple should stand over $kids")
        // The third son's son stands under him and his wife, not off to their right with a hole under them.
        assertTrue(x("s3a") in x("s3") - 1f..x("w3") + 1f, "the third son's son stands under his parents")
        assertTrue(x("d4a") >= x("d4") - step && x("d4c") <= x("h4") + step, "the fourth daughter's children stand under her")
    }
}
