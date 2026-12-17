package com.arkhins.akashic

import com.arkhins.akashic.vault.CardItem
import com.arkhins.akashic.vault.CardSort
import kotlin.test.Test
import kotlin.test.assertEquals

class CardSortTest {
    private val a = CardItem(id = "1", bank = "ZZ Bank", holder = "SAM RIVERA", kind = "debit", kinds = listOf("debit", "prepaid"), createdAt = 1, updatedAt = 30)
    private val b = CardItem(id = "2", bank = "Example Bank", holder = "ALEX RIVERA", kind = "credit", createdAt = 2, updatedAt = 10)

    @Test fun kindsJoin() {
        assertEquals("Debit + Prepaid", a.kindLabel)
        assertEquals(listOf("credit"), b.allKinds)
    }

    @Test fun orders() {
        assertEquals(listOf("2", "1"), CardSort.sorted(listOf(a, b), CardSort.ADDED).map { it.id })
        assertEquals(listOf("1", "2"), CardSort.sorted(listOf(a, b), CardSort.CHANGED).map { it.id })
        assertEquals(CardSort.ADDED, CardSort.of("nonsense"))
        assertEquals(listOf("Example Bank", "ZZ Bank"), CardSort.groups(listOf(a, b), CardSort.BANK).map { it.first })
    }
}
