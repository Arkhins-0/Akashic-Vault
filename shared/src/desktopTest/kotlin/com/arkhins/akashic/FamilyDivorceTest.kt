package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyFilter
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilySearch
import com.arkhins.akashic.vault.FamilySort
import com.arkhins.akashic.vault.Gedcom
import com.arkhins.akashic.vault.Marriage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Marriages that ended, who the children live with, and the tree's search. Everyone here is made up. */
class FamilyDivorceTest {
    private fun p(
        id: String, g: String, parents: List<String> = emptyList(), spouses: List<String> = emptyList(), wed: Int = 0, born: FamilyDate = FamilyDate(),
        me: Boolean = false, contact: String = "",
    ) = FamilyPerson(id = id, name = "ZZ $id", gender = g, parents = parents, spouses = spouses, wedOrder = wed, born = born, me = me, contactId = contact, createdAt = 1)

    // Sam was married to Jordan (a son, Robin) and is now married to Casey (a daughter, Kai).
    // Sam's father was married to someone before Sam's mother, and to someone else as well.
    private val plain = listOf(
        p("dad", "m", born = FamilyDate(1950)).copy(died = true, diedOn = FamilyDate(2015)),
        p("mum", "f", spouses = listOf("dad"), born = FamilyDate(1955)),
        p("dadex", "f", spouses = listOf("dad")),
        p("dadnew", "f", spouses = listOf("dad")),
        p("sam", "m", parents = listOf("dad", "mum"), born = FamilyDate(1980), me = true),
        p("jordan", "f", parents = listOf("jmum"), spouses = listOf("sam"), wed = 1, born = FamilyDate(1982), contact = "c1"),
        p("casey", "f", spouses = listOf("sam"), wed = 2, born = FamilyDate(1990, 8, 14)),
        p("jmum", "f"),
        p("robin", "m", parents = listOf("sam", "jordan"), born = FamilyDate(2010)),
        p("kai", "f", parents = listOf("sam", "casey"), born = FamilyDate(2022)),
    )
    private val people = FamilyEdits.setMarriage(
        FamilyEdits.setMarriage(plain, "sam", "jordan", Marriage.DIVORCED, 2008, 2019, 5), "dad", "dadex", Marriage.DIVORCED, 0, 0, 5,
    )
    private val index = Family.Index(people)
    private fun en(id: String) = Family.relation(index, id)!!.en

    @Test fun anExIsCalledOneAndSoIsTheirFamily() {
        assertEquals("Ex-wife", en("jordan"))
        assertEquals("Munnaal manaivi", Family.relation(index, "jordan")!!.ta)
        assertEquals("Wife", en("casey"))
        assertEquals("Former mother-in-law", en("jmum"))
        // The children are theirs whatever became of the marriage.
        assertEquals("Son", en("robin"))
        assertEquals("Daughter", en("kai"))
        // A parent's ex isn't a step-parent; the one they're married to is.
        assertEquals("Father's ex-wife", en("dadex"))
        assertEquals("Stepmother", en("dadnew"))
    }

    @Test fun anExLeavesYourOwnLine() {
        val line = Family.myLine(index)
        assertFalse("jordan" in line)
        assertTrue("casey" in line && "robin" in line && "kai" in line)
    }

    @Test fun separatedAndLateAreSaid() {
        val apart = FamilyEdits.setMarriage(plain, "sam", "casey", Marriage.SEPARATED, 2021, 2025, 5)
        assertEquals("Wife · separated", Family.relation(Family.Index(apart), "casey")!!.en)
        val gone = plain.map { if (it.id == "casey") it.copy(died = true) else it }
        assertEquals("Late wife", Family.relation(Family.Index(gone), "casey")!!.en)
    }

    @Test fun bothKeepWhatIsSaidAndItGoesWithTheMarriage() {
        assertEquals(Marriage("jordan", Marriage.DIVORCED, 2008, 2019), people.first { it.id == "sam" }.marriages.single())
        assertEquals(Marriage("sam", Marriage.DIVORCED, 2008, 2019), people.first { it.id == "jordan" }.marriages.single())
        assertEquals("2008 – 2019", index.marriage("jordan", "sam").years)
        // Married again, with nothing more to say: nothing is kept.
        val again = FamilyEdits.setMarriage(people, "sam", "jordan", Marriage.MARRIED, 0, 2019, 6)
        assertTrue(again.first { it.id == "sam" }.marriages.isEmpty() && again.first { it.id == "jordan" }.marriages.isEmpty())
        // The tie itself taken away: what was said about it goes too.
        var n = 0
        val untied = FamilyEdits.tidy(people.map { if (it.id == "jordan") it.copy(spouses = emptyList()) else it }, null, { "new${n++}" }, 7)
        assertTrue(untied.first { it.id == "sam" }.marriages.isEmpty())
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.setMarriage(people, "sam", "jordan", Marriage.DIVORCED, 2019, 2008, 6) }
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.setMarriage(people, "sam", "mum", Marriage.DIVORCED, 0, 0, 6) }
    }

    @Test fun aChildHangsUnderTheParentTheyLiveWith() {
        val both = FamilyLayout.lay(people)
        assertTrue(both.buses.any { it.parents.toSet() == setOf("sam", "jordan") && it.kids == listOf("robin") && it.away.isEmpty() })

        val withSam = FamilyEdits.setHome(people, "robin", "sam", 2019, 8)
        val map = FamilyLayout.lay(withSam)
        assertEquals(people.size, map.spots.size)
        val bus = map.buses.single { "robin" in it.kids }
        assertEquals(listOf("sam"), bus.parents)
        assertEquals(mapOf("robin" to "jordan"), bus.away)
        // The marriage is still drawn, the two still side by side.
        assertTrue(map.couples.any { setOf(it.first, it.second) == setOf("sam", "jordan") })
        assertEquals(FamilyLayout.STEP, map.spots.getValue("sam").x - map.spots.getValue("jordan").x, 0.01f)

        // While the parents are together, who a child lives with changes nothing.
        val together = FamilyEdits.setHome(plain, "kai", "casey", 0, 8)
        assertTrue(FamilyLayout.lay(together).buses.any { it.parents.toSet() == setOf("sam", "casey") && "kai" in it.kids })
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.setHome(people, "robin", "casey", 0, 8) }
    }

    @Test fun aGedcomFileCarriesTheDivorceAndTheHome() {
        val text = Gedcom.write(FamilyEdits.setHome(people, "robin", "jordan", 2019, 8))
        assertTrue("1 DIV\n2 DATE 2019" in text && "1 MARR\n2 DATE 2008" in text)
        var n = 0
        val back = Gedcom.read(text, { "r${n++}" }, 9)!!.people
        fun id(name: String) = back.first { it.name == "ZZ $name" }.id
        val again = Family.Index(back)
        assertEquals(Marriage(id("jordan"), Marriage.DIVORCED, 2008, 2019), again.marriage(id("sam"), id("jordan")))
        assertTrue(again.marriage(id("dad"), id("dadex")).ended)
        assertFalse(again.marriage(id("sam"), id("casey")).apart)
        assertEquals(id("jordan"), back.first { it.id == id("robin") }.livesWith)
        assertEquals(2019, back.first { it.id == id("robin") }.livesSince)
    }

    // ---- the search ----

    private val facts = FamilySearch.Facts(
        index, people.associate { it.id to Family.relation(index, it.id) }, mapOf("c1" to ("ZZ Contact" to listOf("915550100123"))), intArrayOf(2026, 12, 18),
    )
    private fun find(text: String = "", f: FamilyFilter = FamilyFilter(), sort: FamilySort = FamilySort.NEAR) =
        FamilySearch.find(f.copy(text = text), facts, sort).map { it.id }

    @Test fun whatIsTypedFindsByNameRelationNumberAgeAndYear() {
        assertEquals(listOf("jordan"), find("jordan"))
        // "ex" is in the words for an ex and for those reached through one.
        assertEquals(setOf("jordan", "dadex", "jmum"), find("ex").toSet())
        assertEquals(listOf("jordan"), find("0100123"))
        assertEquals(listOf("sam"), find("46"))
        assertEquals(listOf("casey"), find("1990"))
        assertEquals(listOf("jordan"), find("2019 zz jordan"))
        assertEquals(setOf("dad", "mum"), find("60+").toSet())
        assertEquals(setOf("robin", "kai"), find("<18").toSet())
        assertEquals(setOf("sam", "jordan"), find("1980-1985").toSet())
        assertEquals(listOf("casey"), find("aug"))
        assertEquals(listOf("casey"), find("14/08/1990"))
        assertEquals(listOf("dad"), find("late"))
        assertEquals(setOf("sam", "jordan", "dad", "dadex"), find("divorced").toSet())
        assertTrue(find("nobody-by-this-name").isEmpty())
    }

    @Test fun theChoicesNarrowIt() {
        assertEquals(people.size, find().size)
        assertEquals(setOf("dad", "sam", "robin"), find(f = FamilyFilter(gender = "m")).toSet())
        assertEquals(listOf("dad"), find(f = FamilyFilter(living = false)))
        assertEquals(setOf("dad", "dadex", "dadnew"), find(f = FamilyFilter(side = "father")).toSet())
        assertEquals(setOf("robin", "kai"), find(f = FamilyFilter(side = "children")).toSet())
        assertEquals(setOf("sam", "jordan", "dad", "dadex"), find(f = FamilyFilter(wed = FamilySearch.DIVORCED)).toSet())
        assertEquals(setOf("mum", "dadnew"), find(f = FamilyFilter(wed = FamilySearch.WIDOWED)).toSet())
        assertEquals(setOf("sam", "jordan", "casey"), find(f = FamilyFilter(ageFrom = 18, ageTo = 59)).toSet())
        assertEquals(setOf("robin", "kai"), find(f = FamilyFilter(bornFrom = 2000)).toSet())
        assertEquals(listOf("jordan"), find(f = FamilyFilter(contact = true)))
        assertEquals(listOf("casey"), find(f = FamilyFilter(birthMonth = 8)))
        assertEquals(listOf("jordan"), find("zz", FamilyFilter(gender = "f", wed = FamilySearch.DIVORCED, bornFrom = 1980)))
        assertEquals(3, FamilyFilter(gender = "f", wed = FamilySearch.DIVORCED, bornFrom = 1980).set)
    }

    @Test fun theOrderCanBeChosen() {
        assertEquals("dad", find(sort = FamilySort.OLDEST).first())
        assertEquals("kai", find(sort = FamilySort.YOUNGEST).first())
        assertEquals("sam", find(sort = FamilySort.NEAR).first())
        assertEquals(find().sorted(), find(sort = FamilySort.NAME))
    }
}
