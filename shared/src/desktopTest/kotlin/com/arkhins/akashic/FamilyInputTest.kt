package com.arkhins.akashic

import com.arkhins.akashic.ui.screens.dayDigits
import com.arkhins.akashic.ui.screens.slashed
import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyCheck
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyFilter
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilySearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Typing a day, finding someone who stands in two trees, and a birthday without its year. Everyone here is made up. */
class FamilyInputTest {
    /** Each key as the field gets it: what it holds, plus the digit, kept the way the page keeps it. */
    private fun typed(keys: String): String {
        var kept = ""
        for (k in keys) kept = slashed((dayDigits(kept) + k).filter { it.isDigit() }.take(8))
        return kept
    }

    @Test fun aDayTypedKeyByKeyReadsAsTyped() {
        assertEquals("21/12/2026", typed("21122026"))
        assertEquals("21/1", typed("211"))
        assertEquals("2112", dayDigits(typed("2112")))
        assertEquals("05/08", typed("0508"))
    }

    @Test fun aKeptDayStillReadsWithItsZeros() {
        assertEquals("01082004", dayDigits("1/8/2004"))
        assertEquals("1108", dayDigits("11-08"))
        assertEquals("11082004", dayDigits("11/08/2004"))
    }

    @Test fun someoneInTwoTreesIsFoundOnce() {
        val yours = listOf(
            FamilyPerson(id = "dad", name = "ZZ Arun", gender = "m", createdAt = 1),
            FamilyPerson(id = "mum", name = "ZZ Kavya", gender = "f", spouses = listOf("dad"), createdAt = 1),
            FamilyPerson(id = "me", name = "ZZ Sam", gender = "m", parents = listOf("dad", "mum"), me = true, createdAt = 1),
        )
        var n = 0
        val (people, _) = FamilyEdits.startTree(yours, "mum", { "new${n++}" }, 10)
        assertEquals(4, people.size)
        val facts = FamilySearch.Facts(Family.Index(people), emptyMap(), emptyMap(), intArrayOf(2026, 12, 24))
        val found = FamilySearch.find(FamilyFilter(), facts)
        assertEquals(setOf("dad", "mum", "me"), found.map { it.id }.toSet())
        assertEquals(listOf("mum"), FamilySearch.find(FamilyFilter(text = "kavya"), facts).map { it.id })
    }

    @Test fun aBirthdayWithAnyPartMissingIsOneCheckThatSaysWhich() {
        val people = listOf(
            FamilyPerson(id = "a", name = "ZZ A", gender = "m", born = FamilyDate(0, 12, 21), createdAt = 1),
            FamilyPerson(id = "b", name = "ZZ B", gender = "f", born = FamilyDate(1990, 3, 4), createdAt = 1),
            FamilyPerson(id = "c", name = "ZZ C", gender = "f", createdAt = 1),
            FamilyPerson(id = "d", name = "ZZ D", gender = "f", born = FamilyDate(1961), createdAt = 1),
        )
        val gaps = FamilyCheck.gaps(people, emptyList(), emptySet()).associateBy { it.kind }
        assertEquals(listOf("a", "c", "d"), gaps.getValue(FamilyCheck.Kind.BIRTHDAY).ids)
        assertEquals(FamilyCheck.YEAR_MISSING, FamilyCheck.birthdayGap(people[0].born))
        assertEquals(null, FamilyCheck.birthdayGap(people[1].born))
        assertEquals(FamilyCheck.MISSING, FamilyCheck.birthdayGap(people[2].born))
        assertEquals(FamilyCheck.DAY_MISSING, FamilyCheck.birthdayGap(people[3].born))
        // A year said "Not known" before the checks were one still isn't asked; "Not known" now covers it all.
        val later = FamilyCheck.gaps(FamilyCheck.skip(FamilyCheck.skip(people, "a", "year", 5), "d", "birthday", 5), emptyList(), emptySet())
        assertEquals(listOf("c"), later.first { it.kind == FamilyCheck.Kind.BIRTHDAY }.ids)
        assertEquals(FamilyCheck.Kind.BIRTHDAY, FamilyCheck.Kind.of("year"))
    }
}
