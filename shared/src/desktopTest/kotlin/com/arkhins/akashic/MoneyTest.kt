package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.ui.components.BrandCatalog
import com.arkhins.akashic.ui.screens.expiryWarning
import com.arkhins.akashic.vault.BankAccountItem
import com.arkhins.akashic.vault.Banks
import com.arkhins.akashic.vault.CardItem
import com.arkhins.akashic.vault.CardNetwork
import com.arkhins.akashic.vault.Cards
import com.arkhins.akashic.vault.Ifsc
import com.arkhins.akashic.vault.Vault
import com.arkhins.akashic.vault.exportCount
import com.arkhins.akashic.vault.exportPlain
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cards and bank accounts. Every number here is a published test number or made up; every name starts with ZZ. */
class MoneyTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    // The schemes' own published test numbers.
    private val visa = "4111111111111111"
    private val mastercard = "5555555555554444"
    private val amex = "378282246310005"

    /** The last millisecond of December 2026, in UTC. */
    private val endOf2026 = 1_798_761_600_000L - 1

    @Test fun theSchemeIsReadFromTheNumber() {
        assertEquals(CardNetwork.VISA, Cards.network(visa))
        assertEquals(CardNetwork.MASTERCARD, Cards.network(mastercard))
        assertEquals(CardNetwork.MASTERCARD, Cards.network("2221000000000009"))
        assertEquals(CardNetwork.AMEX, Cards.network(amex))
        assertEquals(CardNetwork.DINERS, Cards.network("30569309025904"))
        assertEquals(CardNetwork.DISCOVER, Cards.network("6011111111111117"))
        assertEquals(CardNetwork.JCB, Cards.network("3530111333300000"))
        assertEquals(CardNetwork.RUPAY, Cards.network("6521 0000 0000 0000"))
        assertEquals(CardNetwork.RUPAY, Cards.network("5085 00"))
        assertEquals(CardNetwork.RUPAY, Cards.network("8172"))
        assertEquals(CardNetwork.MAESTRO, Cards.network("6759"))
        // Not enough typed to tell yet, and nothing typed.
        assertNull(Cards.network("5"))
        assertNull(Cards.network("2"))
        assertNull(Cards.network(""))
        assertNull(Cards.network("9999"))
        // A scheme picked by hand wins over the number.
        assertEquals(CardNetwork.RUPAY, CardItem(number = visa, network = "rupay").scheme)
        assertEquals(CardNetwork.VISA, CardItem(number = visa).scheme)
    }

    @Test fun aMistypedDigitIsCaught() {
        assertTrue(Cards.luhn(visa)); assertTrue(Cards.luhn(mastercard)); assertTrue(Cards.luhn(amex))
        assertFalse(Cards.luhn("4111111111111112"))
        assertFalse(Cards.luhn("4111"))
        // Nothing is said while the number is still being typed, or once it checks out.
        assertNull(Cards.problem("4111 1111"))
        assertNull(Cards.problem(visa))
        assertNull(Cards.problem(amex))
        assertNotNull(Cards.problem("4111111111111112"))
        assertNotNull(Cards.problem("378282246310006"))
    }

    @Test fun numbersAreShownInGroupsAndHidden() {
        assertEquals("4111111111111111", Cards.digits("4111-1111 1111.1111"))
        assertEquals("4111 1111 1111 1111", Cards.grouped(visa))
        assertEquals("3782 822463 10005", Cards.grouped(amex))
        assertEquals("4111 11", Cards.grouped("411111"))
        assertEquals("•••• •••• •••• 1111", Cards.masked(visa))
        assertEquals("•••• •••••• •0005", Cards.masked(amex))
        assertEquals("411", Cards.masked("411"))
        assertEquals("", Cards.masked(""))
        val card = CardItem(bank = "HDFC Bank", kind = "credit", number = visa)
        assertEquals("1111", card.last4)
        assertEquals("Credit · Visa · •• 1111", card.line())
        assertEquals("HDFC Bank", card.title)
        assertEquals("ZZ Travel", card.copy(name = "ZZ Travel").title)
        assertEquals("Card", CardItem().title)
    }

    @Test fun expiryIsReadAndCounted() {
        assertEquals(8 to 2029, Cards.parseExpiry("0829"))
        assertEquals(8 to 2029, Cards.parseExpiry("08/29"))
        assertEquals(8 to 2029, Cards.parseExpiry("08/2029"))
        assertNull(Cards.parseExpiry("1329"))
        assertNull(Cards.parseExpiry("0029"))
        assertNull(Cards.parseExpiry("08"))
        assertEquals(1970 to 1, Cards.yearMonth(0))
        assertEquals(2000 to 2, Cards.yearMonth(951_782_400_000L)) // 29 Feb 2000
        assertEquals(2026 to 12, Cards.yearMonth(endOf2026))
        assertEquals(2027 to 1, Cards.yearMonth(endOf2026 + 1))

        fun card(m: Int, y: Int) = CardItem(expMonth = m, expYear = y)
        assertEquals("08/29", card(8, 2029).expiry)
        assertEquals("", CardItem().expiry)
        // A card is good to the end of its month.
        assertEquals(0, card(12, 2026).monthsLeft(endOf2026))
        assertEquals(-1, card(11, 2026).monthsLeft(endOf2026))
        assertEquals(1, card(1, 2027).monthsLeft(endOf2026))
        assertEquals(32, card(8, 2029).monthsLeft(endOf2026))
        assertNull(CardItem().monthsLeft(endOf2026))
        assertEquals("Expired", card(11, 2026).expiryWarning(endOf2026))
        assertEquals("Expires soon", card(12, 2026).expiryWarning(endOf2026))
        assertEquals("Expires soon", card(1, 2027).expiryWarning(endOf2026))
        assertEquals("Expires soon", card(2, 2027).expiryWarning(endOf2026))
        assertNull(card(3, 2027).expiryWarning(endOf2026))
        assertNull(CardItem().expiryWarning(endOf2026))
    }

    @Test fun branchCodesAreCheckedAndNameTheirBank() {
        assertEquals("HDFC0001234", Ifsc.clean(" hdfc0001234 "))
        assertEquals("SBIN0ABC123", Ifsc.clean("sbin-0abc-123-extra"))
        assertTrue(Ifsc.valid("HDFC0001234"))
        assertTrue(Ifsc.valid("SBIN0ABC123"))
        assertFalse(Ifsc.valid("HDFC1001234")) // the fifth character is always a zero
        assertFalse(Ifsc.valid("HDF00001234"))
        assertFalse(Ifsc.valid("HDFC000123"))
        assertNull(Ifsc.problem("HDFC0"))
        assertNull(Ifsc.problem(""))
        assertNull(Ifsc.problem("HDFC0001234"))
        assertNotNull(Ifsc.problem("HDFC1001234"))
        assertEquals("State Bank of India", Ifsc.bank("SBIN0")?.name)
        assertEquals("HDFC Bank", Ifsc.bank("hdfc")?.name)
        assertEquals("Axis Bank", Ifsc.bank("UTIB0000001")?.name)
        assertEquals("Standard Chartered", Ifsc.bank("SCBL0036001")?.name)
        assertNull(Ifsc.bank("HDF"))
        assertNull(Ifsc.bank("ZZZZ0000001"))
    }

    @Test fun banksAreFoundByAnyOfTheirNames() {
        assertEquals("HDFC Bank", Banks.find("hdfc")?.name)
        assertEquals("HDFC Bank", Banks.find("HDFC Bank Ltd.")?.name)
        assertEquals("State Bank of India", Banks.find("SBI")?.name)
        assertEquals("State Bank of India", Banks.find("state bank")?.name)
        assertEquals("Kotak Mahindra Bank", Banks.find("Kotak")?.name)
        assertEquals("Indian Bank", Banks.find("Indian Bank")?.name)
        assertEquals("Indian Overseas Bank", Banks.find("Indian Overseas Bank")?.name)
        assertEquals("Bank of India", Banks.find("Bank of India")?.name)
        assertEquals("HSBC", Banks.find("HSBC India")?.name)
        assertEquals("American Express", Banks.find("Amex")?.name)
        // A short name is only itself: another company that starts the same way isn't that bank.
        assertNull(Banks.find("Capital One"))
        assertNull(Banks.find("Unity Technologies"))
        assertNull(Banks.find("ZZ Credit Union"))
        assertNull(Banks.find(""))

        // The list is sound: no two banks answer to one name or one branch code, and every code is four capitals.
        val names = Banks.all.flatMap { b -> b.keys.map { it to b.name } }
        assertEquals(emptyMap(), names.groupBy({ it.first }, { it.second }).filterValues { it.distinct().size > 1 })
        val coded = Banks.all.filter { it.ifsc.isNotEmpty() }
        assertEquals(coded.size, coded.map { it.ifsc }.distinct().size)
        assertTrue(coded.all { it.ifsc.length == 4 && it.ifsc.all { c -> c in 'A'..'Z' } })
        coded.forEach { assertEquals(it.name, Banks.byIfsc(it.ifsc)?.name) }
        assertTrue(Banks.all.all { it.mark.isNotEmpty() && it.mark.length <= 4 })

        // Every logo the list and the schemes ask for is one the app carries.
        Banks.all.filter { it.brand.isNotEmpty() }.forEach { assertNotNull(BrandCatalog.bySlug(it.brand), it.brand) }
        CardNetwork.entries.filter { it.brand.isNotEmpty() }.forEach { assertNotNull(BrandCatalog.bySlug(it.brand), it.brand) }

        // What a name box offers: the common banks first, then what the typing narrows to.
        assertEquals("State Bank of India", Banks.search("").first().name)
        assertEquals(listOf("ICICI Bank"), Banks.search("icic").map { it.name })
        assertTrue(Banks.search("punjab").map { it.name }.containsAll(listOf("Punjab National Bank", "Punjab & Sind Bank")))
        assertTrue(Banks.search("zzzz").isEmpty())
    }

    @Test fun anAccountSharesOnlyWhatAPayerNeeds() {
        val a = BankAccountItem(
            bank = "HDFC Bank", holder = "ZZ Test Holder", number = "50100000004321", ifsc = "HDFC0001234", branch = "ZZ Nagar", kind = "savings",
            upi = "zz@upi", customerId = "ZZCUST99", phone = "+91 00000 00000", email = "zz@example.com", contact = "ZZ Manager",
        )
        val text = a.details()
        assertEquals(
            "HDFC Bank\n\nName: ZZ Test Holder\nAccount number: 50100000004321\nIFSC: HDFC0001234\nBranch: ZZ Nagar\nAccount type: Savings\nUPI: zz@upi",
            text,
        )
        assertFalse("ZZCUST99" in text); assertFalse("00000" in text.substringAfter("IFSC")); assertFalse("example.com" in text)
        assertEquals("•• 4321", a.tail)
        assertEquals("Savings · •• 4321", a.line())
        assertEquals("HDFC Bank", a.title)
        assertEquals("ZZ Salary", a.copy(name = "ZZ Salary").title)
    }

    @Test fun cardsAndAccountsAreKeptCountedAndMerged() = runBlocking {
        val store = MemoryStore()
        val v = Vault(store); v.create("pw".toCharArray())
        val png = Images.toIcon("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><circle cx=\"12\" cy=\"12\" r=\"9\" fill=\"#0ea5e9\"/></svg>".encodeToByteArray())!!
        val icon = v.saveIcon(png, "zz.svg")
        val card = v.saveCard(CardItem(bank = "HDFC Bank", number = visa, holder = "ZZ Test Holder", expMonth = 8, expYear = 2029, cvv = "123", pin = "4321", iconId = icon.id))
        val account = v.saveBankAccount(BankAccountItem(bank = "State Bank of India", number = "30000000001234", ifsc = "SBIN0001234", holder = "ZZ Test Holder", iconId = icon.id))
        assertTrue(card.id.isNotEmpty() && account.id.isNotEmpty() && card.createdAt > 0)
        assertEquals(2, v.savedCount()); assertEquals(2, v.itemCount); assertEquals(2, v.exportCount())
        assertEquals(2, v.iconUses(icon.id))
        // Nothing of either is readable in the file.
        val file = store.map.getValue(Vault.FILE)
        assertFalse(visa in file); assertFalse("ZZ Test Holder" in file); assertFalse("SBIN0001234" in file); assertFalse("30000000001234" in file)

        // An edit keeps the item; lock and unlock bring both back.
        v.saveCard(card.copy(name = "ZZ Travel"))
        assertEquals(1, v.cards.value.size)
        v.lock(); assertEquals(0, v.savedCount()); assertTrue(v.cards.value.isEmpty() && v.bankAccounts.value.isEmpty())
        assertTrue(v.unlock("pw".toCharArray()))
        assertEquals("ZZ Travel", v.cards.value.single().name)
        assertEquals("4321", v.cards.value.single().pin)
        assertEquals("SBIN0001234", v.bankAccounts.value.single().ifsc)
        val export = v.exportPlain(0)
        assertTrue("\"cards\"" in export && visa in export && "\"bankAccounts\"" in export && "SBIN0001234" in export)

        // Another vault takes them once: the same card number or account is not added twice.
        val other = Vault(MemoryStore()); other.create("other".toCharArray())
        other.saveCard(CardItem(bank = "ZZ Bank", number = visa))
        val r = other.merge(other.parseBackup(v.backup()!!)!!, "pw")!!
        assertEquals(2, r.added); assertEquals(1, r.skipped) // the icon and the account come over; the card is already there
        assertEquals(1, other.cards.value.size)
        val merged = other.bankAccounts.value.single()
        assertEquals(other.icons.value.single().id, merged.iconId)
        assertEquals(0, other.merge(other.parseBackup(v.backup()!!)!!, "pw")!!.added)

        // Deleting the picture leaves the items with their bank's own; deleting an item takes it out of the file.
        v.deleteIcon(icon.id)
        assertEquals("", v.cards.value.single().iconId); assertEquals("", v.bankAccounts.value.single().iconId)
        v.delete(card.id)
        assertTrue(v.cards.value.isEmpty()); assertEquals(1, v.savedCount()); assertEquals(1, v.itemCount)
    }
}
