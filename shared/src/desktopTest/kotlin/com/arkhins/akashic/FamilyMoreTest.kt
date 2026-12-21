package com.arkhins.akashic

import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyCheck
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyPerson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A relative's own family moving with them, friends beside the tree, and the check-up. Everyone here is made up. */
class FamilyMoreTest {
    private var n = 0
    private val ids = { "new${n++}" }

    private val oneTree = listOf(
        FamilyPerson(id = "raman", name = "ZZ Raman", gender = "m", createdAt = 1),
        FamilyPerson(id = "saroja", name = "ZZ Saroja", gender = "f", spouses = listOf("raman"), createdAt = 1),
        FamilyPerson(id = "dad", name = "ZZ Arun", gender = "m", parents = listOf("raman", "saroja"), birthOrder = 1, createdAt = 1),
        FamilyPerson(id = "karthik", name = "ZZ Karthik", gender = "m", parents = listOf("raman", "saroja"), birthOrder = 2, createdAt = 1),
        FamilyPerson(id = "mum", name = "ZZ Kavya", gender = "f", spouses = listOf("dad"), createdAt = 1),
        FamilyPerson(id = "asha", name = "ZZ Asha", gender = "f", spouses = listOf("karthik"), createdAt = 1),
        FamilyPerson(id = "meera", name = "ZZ Meera", gender = "f", parents = listOf("karthik", "asha"), birthOrder = 1, createdAt = 1),
        FamilyPerson(id = "me", name = "ZZ Sam", gender = "m", parents = listOf("dad", "mum"), birthOrder = 1, me = true, createdAt = 1),
    )

    @Test fun yourUnclesOwnWifeAndDaughterCanGoWithHim() {
        val side = FamilyEdits.sideOf(oneTree, "karthik")
        assertEquals(setOf("asha", "meera"), side.own.toSet())
        // Where he comes from is your own family: your grandparents, your father, you. None of it is offered.
        assertTrue(side.goes.isEmpty() && side.tied.isEmpty())
        // Nobody of yours, nor your own family, is his own.
        assertTrue(FamilyEdits.sideOf(oneTree, "dad").own.isEmpty())
    }

    @Test fun movedWithHimTheyHangOffHimInHisTree() {
        val (moved, copy) = FamilyEdits.moveSide(oneTree, "karthik", setOf("asha", "meera"), ids, 40)
        val by = moved.associateBy { it.id }
        val tree = by.getValue(copy).tree
        assertEquals(tree, by.getValue("asha").tree)
        assertEquals(tree, by.getValue("meera").tree)
        assertTrue(copy in by.getValue("meera").parents)
        assertTrue(copy in by.getValue("asha").spouses)
        val joined = Family.Joined(moved)
        assertEquals("Cousin", joined.relation("meera")?.en)
    }

    @Test fun aFriendNeverStandsInTheRows() {
        val friend = FamilyPerson(id = "pal", name = "ZZ Pal", tie = "friend", tieOf = "me", parents = listOf("dad"), spouses = listOf("mum"), birthOrder = 3, createdAt = 1)
        val lost = FamilyPerson(id = "pal2", name = "ZZ Pal Two", tie = "partner", tieOf = "nobody", createdAt = 1)
        val tidy = FamilyEdits.tidy(oneTree + friend + lost, null, ids, 50).associateBy { it.id }
        val p = tidy.getValue("pal")
        assertTrue(p.parents.isEmpty() && p.spouses.isEmpty())
        assertEquals("me", p.tieOf)
        assertEquals("", tidy.getValue("pal2").tieOf)
        // Your father's children are still you alone.
        assertEquals(listOf("me"), tidy.values.filter { "dad" in it.parents }.map { it.id })
    }

    @Test fun theCheckUpAsksOnceAndKeepsNotKnown() {
        val dead = FamilyPerson(id = "old", name = "ZZ Old", gender = "m", died = true, diedOn = FamilyDate(1940, 1, 1), createdAt = 1)
        val people = oneTree + dead
        fun ask(kind: FamilyCheck.Kind, list: List<FamilyPerson>, rules: Set<String> = emptySet()) =
            FamilyCheck.gaps(list, emptyList(), rules).firstOrNull { it.kind == kind }?.ids.orEmpty()
        assertTrue("old" in ask(FamilyCheck.Kind.PHONE, people))
        assertTrue("old" !in ask(FamilyCheck.Kind.PHONE, people, setOf("phone-dead")))
        assertTrue("old" !in ask(FamilyCheck.Kind.PHOTO, people, setOf("photo-old")))
        val skipped = FamilyCheck.skip(people, "me", "photo", 60)
        assertTrue("me" !in ask(FamilyCheck.Kind.PHOTO, skipped))
        assertEquals(listOf(FamilyCheck.Kind.PHOTO), FamilyCheck.ignored(skipped).map { it.first })
        assertTrue("me" in ask(FamilyCheck.Kind.PHOTO, FamilyCheck.unskip(skipped, "me", "photo", 61)))
    }

    @Test fun twoOfTheSameNameMayBeOnePerson() {
        val twice = oneTree + FamilyPerson(id = "sam2", name = "zz  sam", gender = "m", createdAt = 1)
        val dup = FamilyCheck.gaps(twice, emptyList(), emptySet()).first { it.kind == FamilyCheck.Kind.DUPLICATE }
        assertEquals(listOf("me" to "sam2"), dup.pairs)
        val apart = FamilyCheck.skip(twice, "me", "dup:sam2", 70)
        assertTrue(FamilyCheck.gaps(apart, emptyList(), emptySet()).none { it.kind == FamilyCheck.Kind.DUPLICATE })
    }
}
