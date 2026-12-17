package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Someone married more than once. Everyone here is made up. */
class FamilyMarriageTest {
    private fun p(id: String, g: String, parents: List<String> = emptyList(), spouses: List<String> = emptyList(), wed: Int = 0, at: Long = 0, me: Boolean = false) =
        FamilyPerson(id = id, name = "ZZ $id", gender = g, parents = parents, spouses = spouses, wedOrder = wed, createdAt = at, me = me)

    // Raja married Amma first, then Bindu, then Chitra; a child with each of the first two.
    private val people = listOf(
        p("raja", "m", at = 1),
        p("chitra", "f", spouses = listOf("raja"), at = 2, wed = 3),
        p("amma", "f", spouses = listOf("raja"), at = 3, wed = 1),
        p("bindu", "f", spouses = listOf("raja"), at = 4, wed = 2),
        p("me", "m", parents = listOf("raja", "amma"), me = true),
        p("half", "f", parents = listOf("raja", "bindu")),
    )
    private val index = Family.Index(people)

    @Test fun marriagesKeepTheirOrder() {
        assertEquals(listOf("amma", "bindu", "chitra"), index.marriages("raja").map { it.id })
        assertEquals("1st wife", Family.marriageTag(index, index.byId.getValue("amma")))
        assertEquals("3rd wife", Family.marriageTag(index, index.byId.getValue("chitra")))
        assertEquals(null, Family.marriageTag(index, index.byId.getValue("raja")))
    }

    @Test fun theFirstStandsLeftTheOthersRight() {
        val map = FamilyLayout.lay(people)
        fun x(id: String) = map.spots.getValue(id).x
        assertTrue(x("amma") < x("raja") && x("raja") < x("bindu") && x("bindu") < x("chitra"))
        assertEquals(FamilyLayout.STEP, x("raja") - x("amma"))
        assertEquals(FamilyLayout.STEP, x("bindu") - x("raja"))
        // Every marriage is drawn, and each child hangs from their own two parents.
        assertEquals(3, map.couples.size)
        assertTrue(map.buses.any { it.parents.toSet() == setOf("raja", "amma") && "me" in it.kids })
        assertTrue(map.buses.any { it.parents.toSet() == setOf("raja", "bindu") && "half" in it.kids })
    }

    @Test fun stepmotherAndHalfSister() {
        assertEquals("Stepmother", Family.relation(index, "bindu")!!.en)
        assertEquals("Sister", Family.relation(index, "half")!!.en)
    }
}
