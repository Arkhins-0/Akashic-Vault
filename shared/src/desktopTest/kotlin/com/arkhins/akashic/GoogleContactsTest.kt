package com.arkhins.akashic

import com.arkhins.akashic.sync.GPerson
import com.arkhins.akashic.sync.GooglePeople
import com.arkhins.akashic.sync.planContacts
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.Labeled
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GoogleContactsTest {
    private val groups = mapOf("contactGroups/abc" to "ZZ Family")

    private fun person(json: String) = Json.parseToJsonElement(json).jsonObject

    private val samJson = """
        {"resourceName":"people/c1","etag":"e1",
         "names":[{"givenName":"ZZ Sam","familyName":"Rivera","metadata":{"primary":true}}],
         "phoneNumbers":[{"value":"98765 43210","canonicalForm":"+919876543210","type":"mobile","formattedType":"Mobile"}],
         "emailAddresses":[{"value":"you@example.com","type":"work","formattedType":"Work"}],
         "birthdays":[{"date":{"month":8,"day":14,"year":1990}}],
         "memberships":[{"contactGroupMembership":{"contactGroupResourceName":"contactGroups/starred"}},
                        {"contactGroupMembership":{"contactGroupResourceName":"contactGroups/abc"}},
                        {"contactGroupMembership":{"contactGroupResourceName":"contactGroups/myContacts"}}],
         "photos":[{"url":"https://example.com/p=s100","default":false}]}
    """

    @Test
    fun readsAPerson() {
        val p = GooglePeople.read(person(samJson), groups, "91")
        val c = p.contact
        assertEquals("ZZ Sam", c.first)
        assertEquals("Rivera", c.last)
        assertEquals(listOf(Labeled("+919876543210", "Mobile")), c.phones)
        assertEquals("Work", c.emails.single().type)
        assertEquals(ContactDate(8, 14, 1990), c.birthday)
        assertEquals(listOf("ZZ Family"), c.labels)
        assertTrue(c.starred)
        assertEquals("people/c1", c.googleId)
        assertEquals("e1", c.googleEtag)
        assertEquals("https://example.com/p=s100", p.photoUrl)
        assertFalse(p.deleted)
    }

    @Test
    fun writesGooglesKindsAndKeepsOwnOnes() {
        val c = ContactItem(first = "ZZ Ana", phones = listOf(Labeled("+911234567890", "Mobile"), Labeled("+911111111111", "Hostel")), labels = listOf("ZZ Family"), starred = true, googleEtag = "e9")
        val o = GooglePeople.write(c, mapOf("zz family" to "contactGroups/abc"))
        val types = (o["phoneNumbers"] as JsonArray).map { it.jsonObject["type"]!!.jsonPrimitive.content }
        assertEquals(listOf("mobile", "Hostel"), types)
        val groupsOut = (o["memberships"] as JsonArray).map { it.jsonObject["contactGroupMembership"]!!.jsonObject["contactGroupResourceName"]!!.jsonPrimitive.content }
        assertEquals(listOf("contactGroups/myContacts", "contactGroups/starred", "contactGroups/abc"), groupsOut)
        assertEquals("e9", o["etag"]!!.jsonPrimitive.content)
        // Cleared fields go as empty lists, so Google clears them too.
        assertEquals(0, (o["addresses"] as JsonArray).size)
        assertFalse("etag" in GooglePeople.write(c, emptyMap(), etag = false))
    }

    @Test
    fun firstLinkJoinsTheSamePersonInsteadOfDoubling() {
        val here = ContactItem(id = "v1", first = "ZZ Sam", phones = listOf(Labeled("+919876543210", "Mobile")), notes = "ZZ note", updatedAt = 10)
        val onlyHere = ContactItem(id = "v2", first = "ZZ Lone", phones = listOf(Labeled("+910000000001")), updatedAt = 10)
        val there = GooglePeople.read(person(samJson), groups, "91")
        val onlyThere = GPerson(ContactItem(first = "ZZ Far", googleId = "people/c2", googleEtag = "e2"))
        val plan = planContacts(listOf(here, onlyHere), listOf(there, onlyThere), full = true, now = 100)
        assertEquals(1, plan.matched)
        val joined = plan.keep.single { it.id == "v1" }
        assertEquals("people/c1", joined.googleId)
        assertEquals("ZZ note", joined.notes) // kept from here
        assertEquals(ContactDate(8, 14, 1990), joined.birthday) // filled from Google
        assertTrue(plan.update.any { it.id == "v1" }) // the note goes to Google
        assertEquals(listOf("v2"), plan.create.map { it.id })
        assertEquals(listOf("ZZ Far"), plan.keep.filter { it.id.isBlank() }.map { it.first })
        assertTrue(plan.remove.isEmpty())
    }

    @Test
    fun googlesChangeWinsWhenNothingChangedHere() {
        val here = ContactItem(id = "v1", first = "ZZ Sam", googleId = "people/c1", googleEtag = "old", updatedAt = 50, googleSynced = 50)
        val there = GPerson(ContactItem(first = "ZZ Samuel", googleId = "people/c1", googleEtag = "new"))
        val plan = planContacts(listOf(here), listOf(there), full = false, now = 100)
        val kept = plan.keep.single()
        assertEquals("ZZ Samuel", kept.first)
        assertEquals("v1", kept.id)
        assertEquals(100, kept.googleSynced)
        assertTrue(plan.update.isEmpty())
    }

    @Test
    fun bothChangedKeepsThisSidesWords() {
        val here = ContactItem(id = "v1", first = "ZZ Sam", googleId = "people/c1", googleEtag = "old", updatedAt = 80, googleSynced = 50)
        val there = GPerson(ContactItem(first = "ZZ Samuel", company = "Example Co", googleId = "people/c1", googleEtag = "new"))
        val plan = planContacts(listOf(here), listOf(there), full = false, now = 100)
        val kept = plan.keep.single()
        assertEquals("ZZ Sam", kept.first)
        assertEquals("Example Co", kept.company)
        assertEquals("new", kept.googleEtag)
        assertEquals(listOf("v1"), plan.update.map { it.id })
    }

    @Test
    fun deletedInGoogleGoesHereUnlessChangedHere() {
        val calm = ContactItem(id = "v1", first = "ZZ A", googleId = "people/c1", googleEtag = "e", updatedAt = 50, googleSynced = 50)
        val busy = ContactItem(id = "v2", first = "ZZ B", googleId = "people/c2", googleEtag = "e", updatedAt = 90, googleSynced = 50)
        val gone = listOf(GPerson(ContactItem(googleId = "people/c1"), deleted = true), GPerson(ContactItem(googleId = "people/c2"), deleted = true))
        val plan = planContacts(listOf(calm, busy), gone, full = false, now = 100)
        assertEquals(listOf("v1"), plan.remove)
        assertEquals(listOf("v2"), plan.create.map { it.id }) // back to Google as new
    }

    @Test
    fun aFullListMissingSomeoneCountsAsDeletedThere() {
        val calm = ContactItem(id = "v1", first = "ZZ A", googleId = "people/c1", googleEtag = "e", updatedAt = 50, googleSynced = 50)
        val plan = planContacts(listOf(calm), emptyList(), full = true, now = 100)
        assertEquals(listOf("v1"), plan.remove)
    }

    @Test
    fun unchangedOnBothSidesDoesNothing() {
        val here = ContactItem(id = "v1", first = "ZZ A", googleId = "people/c1", googleEtag = "e", updatedAt = 50, googleSynced = 50)
        val plan = planContacts(listOf(here), listOf(GPerson(here.copy(id = ""))), full = true, now = 100)
        assertTrue(plan.keep.isEmpty() && plan.update.isEmpty() && plan.create.isEmpty() && plan.remove.isEmpty())
    }
}
