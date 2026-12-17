package com.arkhins.akashic

import com.arkhins.akashic.vault.Birthdays
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.Contacts
import com.arkhins.akashic.vault.GoogleCsv
import com.arkhins.akashic.vault.Labeled
import com.arkhins.akashic.vault.Phones
import com.arkhins.akashic.vault.VCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContactsTest {
    @Test fun numbersGetTheirCode() {
        assertEquals("+919876543210", Phones.normalize("98765 43210"))
        assertEquals("+919876543210", Phones.normalize("098765-43210"))
        assertEquals("+919876543210", Phones.normalize("919876543210"))
        assertEquals("+447700900123", Phones.normalize("+44 7700 900123"))
        assertEquals("+447700900123", Phones.normalize("0044 7700 900123"))
        assertEquals("100", Phones.normalize("100"))
        assertEquals("18001234567", Phones.normalize("1800 123 4567"))
        assertEquals("+15551234567", Phones.normalize("555 123 4567", "1"))
    }

    @Test fun numbersShowAsWritten() {
        assertEquals("+91 98765 43210", Phones.pretty("+919876543210"))
        assertEquals("+91 44 4000 1234", Phones.pretty("+914440001234"))
        assertEquals("+1 555 123 4567", Phones.pretty("+15551234567"))
        assertEquals("https://wa.me/919876543210", Phones.whatsapp("+91 98765 43210"))
        assertEquals("https://t.me/+919876543210", Phones.telegram("+919876543210"))
    }

    @Test fun nextBirthday() {
        val today = Birthdays.Day(2026, 12, 17)
        assertEquals(0, Birthdays.daysUntil(ContactDate(12, 17, 1995), today))
        assertEquals(3, Birthdays.daysUntil(ContactDate(12, 20, 1995), today))
        assertEquals(31, Birthdays.turning(ContactDate(12, 20, 1995), today))
        assertEquals(364, Birthdays.daysUntil(ContactDate(12, 16), today))
        // 29 Feb falls on 28 Feb in 2027.
        assertEquals(Birthdays.Day(2027, 2, 28), Birthdays.next(ContactDate(2, 29, 2000), today))
        assertNull(Birthdays.turning(ContactDate(1, 5), today))
    }

    @Test fun remindersOnTheDaysPicked() {
        val today = Birthdays.Day(2026, 12, 17)
        val zz = listOf(
            ContactItem(id = "a", first = "ZZ", last = "Today", birthday = ContactDate(12, 17, 1990)),
            ContactItem(id = "b", first = "ZZ", last = "Three", birthday = ContactDate(12, 20)),
            ContactItem(id = "c", first = "ZZ", last = "Five", birthday = ContactDate(12, 22)),
            ContactItem(id = "d", first = "ZZ", last = "Wed", events = listOf(ContactDate(12, 24, 2020, "Anniversary"))),
        )
        val due = Birthdays.due(zz, today, setOf(0, 3, 7), anniversaries = true)
        assertEquals(listOf("a", "b", "d"), due.map { it.contact.id })
        assertEquals("ZZ Today's birthday today", Birthdays.notice(due[0]).first)
        assertEquals("6 years", Birthdays.notice(due[2]).second.substringAfter(" · "))
        assertEquals(listOf("a", "b"), Birthdays.due(zz, today, setOf(0, 3, 7), anniversaries = false).map { it.contact.id })
    }

    private val googleExport = """
        BEGIN:VCARD
        VERSION:3.0
        FN:ZZ Sam Rivera
        N:Rivera;ZZ Sam;;;
        NICKNAME:Sammy
        EMAIL;TYPE=INTERNET;TYPE=HOME:sam@example.com
        TEL;TYPE=CELL:98765 43210
        item1.TEL:+44 7700 900123
        item1.X-ABLabel:London
        ADR;TYPE=HOME:;;12 Example Road;Chennai;TN;600001;India
        ORG:Example Studio;Design
        TITLE:Designer
        BDAY:1995-12-20
        item2.X-ABDATE:2020-02-14
        item2.X-ABLabel:_${'$'}!<Anniversary>!${'$'}_
        item3.X-ABRELATEDNAMES:ZZ Alex Rivera
        item3.X-ABLabel:_${'$'}!<Sister>!${'$'}_
        URL:https\://example.com/sam
        NOTE:Likes filter coffee\, black
        CATEGORIES:myContacts,Family,starred
        PHOTO:https://lh3.googleusercontent.com/contacts/zz-photo
        END:VCARD
        BEGIN:VCARD
        VERSION:2.1
        N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:;=5A=5A =C3=89lise;;;
        TEL;CELL:+91 91234 56789
        BDAY:--0105
        END:VCARD
    """.trimIndent()

    @Test fun readsGoogleExport() {
        val read = VCard.read(googleExport)
        assertEquals(2, read.size)
        val sam = read[0].contact
        assertEquals("ZZ Sam Rivera", sam.name)
        assertEquals(listOf(Labeled("+919876543210", "Mobile"), Labeled("+447700900123", "London")), sam.phones)
        assertEquals("Personal", sam.emails.single().type)
        assertEquals("12 Example Road\nChennai, TN 600001\nIndia", sam.addresses.single().value)
        assertEquals("Example Studio", sam.company); assertEquals("Design", sam.department); assertEquals("Designer", sam.jobTitle)
        assertEquals(ContactDate(12, 20, 1995), sam.birthday)
        assertEquals(ContactDate(2, 14, 2020, "Anniversary"), sam.anniversary)
        assertEquals(Labeled("ZZ Alex Rivera", "Sister"), sam.relations.single())
        assertEquals("https://example.com/sam", sam.websites.single().value)
        assertEquals("Likes filter coffee, black", sam.notes)
        assertEquals(listOf("Family"), sam.labels)
        assertTrue(sam.starred)
        assertEquals("https://lh3.googleusercontent.com/contacts/zz-photo", read[0].photoUrl)
        val elise = read[1].contact
        assertEquals("ZZ Élise", elise.name)
        assertEquals(ContactDate(1, 5), elise.birthday)
    }

    @Test fun writesAndReadsBack() {
        val sam = VCard.read(googleExport)[0].contact
        val back = VCard.read(VCard.write(listOf(sam))).single().contact
        assertEquals(sam.copy(id = ""), back.copy(id = ""))
        val csv = GoogleCsv.write(listOf(sam))
        assertTrue(csv.lines().first().startsWith("First Name,Middle Name,Last Name"))
        assertTrue("Family ::: * myContacts ::: * starred" in csv)
    }

    @Test fun importMatchesByNumberOrEmail() {
        val here = listOf(ContactItem(id = "1", first = "ZZ", phones = listOf(Labeled("+919876543210", "Mobile")), notes = "mine"))
        val incoming = listOf(
            ContactItem(first = "ZZ", last = "Rivera", phones = listOf(Labeled("+91 98765 43210")), birthday = ContactDate(12, 20), notes = "theirs"),
            ContactItem(first = "ZZ New", emails = listOf(Labeled("new@example.com"))),
        )
        var n = 0
        val (all, added, matched) = Contacts.merge(here, incoming, fill = true, newId = { "n${n++}" }, now = 5)
        assertEquals(1, added); assertEquals(1, matched)
        val one = assertNotNull(all.firstOrNull { it.id == "1" })
        assertEquals("Rivera", one.last)
        assertEquals("mine", one.notes)
        assertEquals(ContactDate(12, 20), one.birthday)
        assertEquals(1, one.phones.size)
    }
}
