package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.Marriage
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A chain of marriages on one row, and the way drawn from you to someone. Everyone here is made up. */
class FamilyChainTest {
    private fun p(id: String, g: String, parents: List<String> = emptyList(), spouses: List<String> = emptyList(), wed: Int = 0, me: Boolean = false) =
        FamilyPerson(id = id, name = "ZZ $id", gender = g, parents = parents, spouses = spouses, wedOrder = wed, me = me, createdAt = 1)

    // Your father was married to ZZ ex first (a daughter, half), then to your mother. ZZ ex married ZZ step after him (a son, step2).
    private val people = FamilyEdits.setMarriage(
        listOf(
            p("dad", "m", wed = 1),
            p("ex", "f", spouses = listOf("dad", "step"), wed = 1),
            p("step", "m", spouses = listOf("ex"), wed = 2),
            p("mum", "f", spouses = listOf("dad"), wed = 2),
            p("half", "f", parents = listOf("dad", "ex")),
            p("me", "f", parents = listOf("dad", "mum"), me = true),
            p("step2", "m", parents = listOf("ex", "step")),
        ),
        "dad", "ex", Marriage.DIVORCED, 0, 0, 5,
    )

    @Test fun everyCoupleStandsSideBySide() {
        val map = FamilyLayout.lay(people)
        for ((a, b) in listOf("dad" to "ex", "dad" to "mum", "ex" to "step")) {
            val gap = abs(map.spots.getValue(a).x - map.spots.getValue(b).x)
            assertEquals(FamilyLayout.STEP, gap, "$a and $b should be next to each other")
        }
        // Each family's children sit under their own couple, so no family's line crosses another's.
        val under = { kid: String, a: String, b: String ->
            val mid = (map.spots.getValue(a).x + map.spots.getValue(b).x) / 2
            abs(map.spots.getValue(kid).x - mid) <= FamilyLayout.STEP
        }
        assertTrue(under("me", "dad", "mum"))
        assertTrue(under("half", "dad", "ex"))
        assertTrue(under("step2", "ex", "step"))
    }

    @Test fun theWayToAHalfSisterGoesThroughTheParentYouShare() {
        val index = Family.Index(people)
        assertEquals(setOf("me", "dad", "half"), Family.pathIds(index, "half"))
        assertEquals(setOf("me", "dad", "ex"), Family.pathIds(index, "ex"))
        assertEquals(setOf("me"), Family.pathIds(index, "me"))
    }
    // Your mum had ZZ kid before she met your father: hers alone, said so when the child was added.
    @Test fun aChildSaidToBeOneParentsAloneStaysTheirsAlone() {
        var n = 0
        val ids = { "new${n++}" }
        val kid = FamilyPerson(id = "kid", name = "ZZ kid", gender = "f")
        val added = FamilyEdits.add(people, kid, FamilyEdits.How.CHILD, base = "mum", newId = ids, now = 10, alone = true)
        val k = added.first { it.id == "kid" }
        assertEquals(listOf("mum"), k.parents)
        assertTrue(k.oneParent)
        // And with your father, when that's what was picked.
        val both = FamilyEdits.add(people, kid, FamilyEdits.How.CHILD, base = "mum", otherParent = "dad", newId = ids, now = 10).first { it.id == "kid" }
        assertEquals(setOf("mum", "dad"), both.parents.toSet())
    }

    @Test fun whoseChildCanBeChangedOnTheirPage() {
        var n = 0
        val ids = { "new${n++}" }
        // Entered as your parents' child by mistake: on her page she becomes your mum's alone.
        val tree = people + FamilyPerson(id = "kid", name = "ZZ kid", gender = "f", parents = listOf("dad", "mum"), createdAt = 2)
        val fixed = FamilyEdits.change(tree, tree.first { it.id == "kid" }, null, null, 0, ids, 10, parents = listOf("mum"))
        val k = fixed.first { it.id == "kid" }
        assertEquals(listOf("mum"), k.parents)
        assertTrue(k.oneParent)
        assertEquals(setOf("dad", "mum"), fixed.first { it.id == "me" }.parents.toSet())
        // Saving her page again, with nothing about her parents changed, keeps it so.
        val again = FamilyEdits.change(fixed, k.copy(notes = "ZZ"), null, null, 0, ids, 11)
        assertEquals(listOf("mum"), again.first { it.id == "kid" }.parents)
        // She's your half-sister through your mum only: the way to her doesn't pass your father.
        assertEquals(setOf("me", "mum", "kid"), Family.pathIds(Family.Index(fixed), "kid"))
    }
}
