package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.TreeLook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Someone, a line or a tree kept off the map and shown again. Everyone here is made up. */
class FamilyHideTest {
    private val tree = listOf(
        FamilyPerson(id = "gp", name = "ZZ Ravi", gender = "m", createdAt = 1),
        FamilyPerson(id = "gm", name = "ZZ Meena", gender = "f", spouses = listOf("gp"), createdAt = 1),
        FamilyPerson(id = "dad", name = "ZZ Arun", gender = "m", parents = listOf("gp", "gm"), birthOrder = 1, createdAt = 1),
        FamilyPerson(id = "mum", name = "ZZ Kavya", gender = "f", spouses = listOf("dad"), createdAt = 1),
        FamilyPerson(id = "me", name = "ZZ Sam", gender = "m", parents = listOf("dad", "mum"), me = true, createdAt = 1),
        FamilyPerson(id = "uncle", name = "ZZ Ganesh", gender = "m", parents = listOf("gp", "gm"), birthOrder = 2, createdAt = 1),
        FamilyPerson(id = "aunt", name = "ZZ Uma", gender = "f", spouses = listOf("uncle"), createdAt = 1),
        FamilyPerson(id = "cousin", name = "ZZ Anu", gender = "f", parents = listOf("uncle", "aunt"), createdAt = 1),
        FamilyPerson(id = "cwife", name = "ZZ Hari", gender = "m", spouses = listOf("cousin"), createdAt = 1),
        FamilyPerson(id = "ckid", name = "ZZ Tara", gender = "f", parents = listOf("cousin", "cwife"), createdAt = 1),
    )

    private fun shown(people: List<FamilyPerson>, trees: Set<String> = emptySet()) =
        Family.visible(people, Family.hidden(people, trees)).associateBy { it.id }

    @Test fun oneHiddenStandsAsAQuestionMarkAndComesBack() {
        val hid = FamilyEdits.hide(tree, "uncle", Family.HIDE_ONE, 5)
        val map = shown(hid)
        val u = map.getValue("uncle")
        assertEquals(false, u.known)
        assertEquals("", u.name)
        // Still in their place: their children and wife stay theirs.
        assertEquals(setOf("uncle", "aunt"), map.getValue("cousin").parents.toSet())
        assertEquals(tree.size, map.size)
        // What's saved is untouched but for the mark.
        assertEquals("ZZ Ganesh", hid.first { it.id == "uncle" }.name)
        val back = FamilyEdits.unhide(hid, listOf("uncle"), 6)
        assertEquals("ZZ Ganesh", shown(back).getValue("uncle").name)
    }

    @Test fun aHiddenLineGoesWithThoseWhoMarriedIntoIt() {
        val hid = FamilyEdits.hide(tree, "uncle", Family.HIDE_LINE, 5)
        val map = shown(hid)
        for (id in listOf("uncle", "aunt", "cousin", "cwife", "ckid")) assertTrue(id !in map, "$id should be off the map")
        for (id in listOf("gp", "gm", "dad", "mum", "me")) assertTrue(id in map, "$id should stay")
        assertEquals(map.keys, FamilyLayout.layTrees(map.values.toList()).spots.keys)
        assertEquals(tree.size, FamilyEdits.unhide(hid, listOf("uncle"), 6).let { shown(it).size })
    }

    @Test fun youStayOnTheMap() {
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.hide(tree, "me", Family.HIDE_ONE, 5) }
        assertFailsWith<FamilyEdits.Refused> { FamilyEdits.hide(tree, "dad", Family.HIDE_LINE, 5) }
        // Your father alone can be a "?".
        assertTrue("dad" in Family.hidden(FamilyEdits.hide(tree, "dad", Family.HIDE_ONE, 5)).blank)
    }

    @Test fun hiddenInOneTreeIsHiddenInBoth() {
        var n = 0
        val (two, copy) = FamilyEdits.startTree(tree, "mum", { "new${n++}" }, 10)
        // Hidden from her copy in her own family's tree: kept on her, and shown as a "?" in both.
        val hid = FamilyEdits.hide(two, copy, Family.HIDE_ONE, 11)
        assertEquals(Family.HIDE_ONE, hid.first { it.id == "mum" }.hide)
        assertEquals("", hid.first { it.id == copy }.hide)
        assertEquals(setOf("mum", copy), Family.hidden(hid).blank)
        // Her family's tree hidden whole: she stays in yours.
        val map = shown(two, setOf(copy))
        assertTrue(copy !in map)
        assertTrue("mum" in map)
        assertTrue(TreeLook(copy, hidden = true).let { !it.plain })
    }
}
