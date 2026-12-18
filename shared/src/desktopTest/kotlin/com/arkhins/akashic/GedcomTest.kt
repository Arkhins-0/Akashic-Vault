package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyEdits.How
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.Gedcom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The tree out to GEDCOM and back, and a file from another program read in. Everyone is made up. */
class GedcomTest {
    private var n = 0
    private val newId: () -> String = { "g${++n}" }
    private var clock = 5000L

    private fun tree(): List<FamilyPerson> {
        var t = emptyList<FamilyPerson>()
        fun add(name: String, g: String, how: How, base: String? = null, order: Int = 0, p: FamilyPerson = FamilyPerson()): String {
            val id = newId()
            t = FamilyEdits.add(t, p.copy(id = id, name = name, gender = g), how, base, order = order, newId = newId, now = ++clock)
            return id
        }
        val me = add("ZZ Arun", "m", How.ALONE, p = FamilyPerson(me = true, born = FamilyDate(2004, 8, 11), notes = "ZZ first line\nZZ second line"))
        val dad = add("ZZ Mohan", "m", How.PARENT, me, p = FamilyPerson(born = FamilyDate(1972), bornAbout = true))
        add("ZZ Latha", "f", How.PARENT, me, p = FamilyPerson(died = true, diedOn = FamilyDate(2011, 2, 3)))
        add("ZZ Kiran", "t", How.SIBLING, me, order = 1)
        add("ZZ Senthil", "m", How.SIBLING, dad, order = 4)
        return t
    }

    @Test fun outAndBackIsTheSameTree() {
        val before = tree()
        val text = Gedcom.write(before)
        assertTrue(text.startsWith("0 HEAD") && text.trimEnd().endsWith("0 TRLR"))
        val back = assertNotNull(Gedcom.read(text, newId, ++clock)).people
        assertEquals(before.size, back.size)
        fun shape(list: List<FamilyPerson>): List<String> {
            val index = Family.Index(list)
            fun who(p: FamilyPerson) = if (p.known) p.name else "?" + p.birthOrder
            return list.map { p ->
                listOf(who(p), p.gender, p.me, p.known, p.born, p.bornAbout, p.died, p.diedOn, p.birthOrder, p.notes,
                    index.parents(p).map(::who).sorted(), index.spousesOf(p.id).map(::who).sorted()).joinToString("|")
            }.sorted()
        }
        assertEquals(shape(before), shape(back))
        // What comes back is already in order: tidy has nothing to do to it.
        assertEquals(back, FamilyEdits.tidy(back, null, newId, ++clock))
    }

    @Test fun aFileFromAnotherProgramReadsIn() {
        val text = """
            0 HEAD
            1 SOUR ZZ_OTHER_APP
            1 CHAR UTF-8
            0 @I1@ INDI
            1 NAME ZZ Raja /Velu/
            1 SEX M
            1 BIRT
            2 DATE 3 MAR 1940
            2 PLAC ZZ Town
            1 OCCU ZZ Farmer
            0 @I2@ INDI
            1 NAME ZZ Amma /Velu/
            1 SEX F
            1 DEAT
            2 DATE ABT 2001
            0 @I3@ INDI
            1 NAME ZZ First /Velu/
            1 SEX F
            0 @I4@ INDI
            1 NAME ZZ Second /Velu/
            1 SEX M
            1 NOTE ZZ a note that
            2 CONT goes on
            0 @F1@ FAM
            1 HUSB @I1@
            1 WIFE @I2@
            1 CHIL @I3@
            1 CHIL @I4@
            1 MARR
            2 DATE 1960
            0 TRLR
        """.trimIndent()
        val read = assertNotNull(Gedcom.read(text, newId, ++clock))
        val people = read.people
        assertEquals(listOf("ZZ Raja Velu", "ZZ Amma Velu", "ZZ First Velu", "ZZ Second Velu"), people.map { it.name })
        val index = Family.Index(people)
        val raja = people[0]
        assertEquals(FamilyDate(1940, 3, 3), raja.born)
        assertTrue(people[1].died && people[1].diedOn == FamilyDate(2001))
        assertEquals(listOf("ZZ Amma Velu"), index.spousesOf(raja.id).map { it.name })
        assertEquals(listOf("ZZ First Velu", "ZZ Second Velu"), index.childrenOf(raja.id).map { it.name })
        assertEquals(listOf(1, 2), index.childrenOf(raja.id).map { it.birthOrder })
        assertEquals("ZZ a note that\ngoes on", people[3].notes)
        assertTrue(read.skipped >= 1, "the work isn't kept, and is counted")
        assertEquals(1960, index.marriage(raja.id, people[1].id).since, "the wedding year is kept")
        assertEquals(people, FamilyEdits.tidy(people, null, newId, ++clock))
    }

    @Test fun whatIsNotGedcomIsRefused() {
        assertNull(Gedcom.read("ZZ just some words\nand more", newId, ++clock))
        assertNull(Gedcom.read("{\"people\": []}", newId, ++clock))
    }
}
