package com.arkhins.akashic

import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.PasswordHealth
import com.arkhins.akashic.vault.Sites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SitesTest {
    private fun login(id: String, url: String, user: String = "zz@test.example", password: String = "zz-Test-pass-1", name: String = "", updatedAt: Long = 0) =
        LoginItem(id = id, name = name, url = url, username = user, password = password, updatedAt = updatedAt)

    @Test fun oneSiteAcrossItsAddresses() {
        val sites = Sites.groups(listOf(
            login("1", "https://www.amazon.in/ap/signin"),
            login("2", "https://amazon.com"),
            login("3", "android://abc123==@in.amazon.mShop.android.shopping/"),
            login("4", "https://www.amazon.co.uk/"),
            login("5", "", name = "Amazon"),
            login("6", "https://netflix.com", password = "another-pass-22"),
        ))
        assertEquals(listOf("Amazon", "netflix.com"), sites.map { it.title })
        assertEquals(5, sites.first().logins.size)
        assertEquals(listOf("amazon.in", "amazon.com", "Android app", "amazon.co.uk"), sites.first().places)
    }

    @Test fun readsTheSiteFromTheAddress() {
        assertEquals("bbc", Sites.brand("https://www.bbc.co.uk/news"))
        assertEquals("google", Sites.brand("accounts.google.com"))
        assertEquals("google", Sites.brand("https://youtube.com"))
        assertEquals("google", Sites.brand("android://hash@com.google.android.gm/"))
        assertEquals("192.168.1.1", Sites.brand("http://192.168.1.1:8080/admin"))
        assertEquals("localhost", Sites.brand("http://localhost:3000"))
        // Hosted apps are each their own site.
        assertEquals("zz-one.vercel.app", Sites.brand("https://zz-one.vercel.app/login"))
        assertEquals("", Sites.brand(""))
    }

    @Test fun theSameAccountOnTwoAddressesIsNotReused() {
        val logins = listOf(login("1", "https://amazon.in"), login("2", "https://amazon.com"))
        assertTrue(Sites.reuse(logins).isEmpty())
        assertTrue(PasswordHealth.reused(logins).isEmpty())
        assertEquals(listOf(listOf("1", "2")), Sites.duplicates(Sites.groups(logins).single()).map { g -> g.map { it.id } })
    }

    @Test fun aPasswordOnTwoSitesIsReused() {
        val logins = listOf(login("1", "https://amazon.in"), login("2", "https://netflix.com", name = "Netflix"), login("3", "https://zz.example", password = "only-here-333"))
        val reuse = Sites.reuse(logins)
        assertEquals(setOf("1", "2"), reuse.keys)
        assertTrue(reuse.getValue("1").strong)
        assertEquals(listOf("Netflix"), reuse.getValue("1").others)
        assertEquals(setOf("1", "2"), PasswordHealth.reused(logins))
    }

    @Test fun anotherAccountOnTheSameSiteIsAQuieterWarning() {
        val logins = listOf(login("1", "https://amazon.in", user = "zz-one@test.example"), login("2", "https://amazon.com", user = "zz-two@test.example"))
        val reuse = Sites.reuse(logins)
        assertEquals(false, reuse.getValue("1").strong)
        assertEquals(listOf("zz-two@test.example"), reuse.getValue("1").others)
        assertTrue(PasswordHealth.reused(logins).isEmpty())
        assertTrue(Sites.duplicates(Sites.groups(logins).single()).isEmpty())
    }

    @Test fun mergingKeepsEveryAddress() {
        val one = login("1", "https://amazon.in", updatedAt = 5).copy(notes = "ZZ note")
        val two = login("2", "https://amazon.com", updatedAt = 9).copy(totp = "")
        val three = login("3", "android://abc==@in.amazon.mShop.android.shopping/", updatedAt = 1).copy(totp = "JBSWY3DPEHPK3PXP")
        val m = Sites.merged(listOf(one, two, three))
        assertEquals("2", m.id)
        assertEquals("https://amazon.com", m.url)
        assertEquals(listOf("https://amazon.in", "android://abc==@in.amazon.mShop.android.shopping/"), m.moreUrls)
        assertEquals("JBSWY3DPEHPK3PXP", m.totp)
        assertEquals("ZZ note", m.notes)
        assertEquals(listOf("amazon.com", "amazon.in", "Android app"), Sites.places(m))
    }

    @Test fun listsWhoSharesAPassword() {
        val logins = listOf(
            login("1", "https://amazon.in"), login("2", "https://amazon.com"),
            login("3", "https://amazon.com", user = "zz-two@test.example"),
            login("4", "https://netflix.com"), login("5", "https://zz.example", password = "only-here-333"),
        )
        // The copy of the same account isn't listed; the other account and the other site are.
        assertEquals(listOf("3", "4"), Sites.sharing(logins[0], logins).map { it.id })
        assertTrue(Sites.sharing(logins[4], logins).isEmpty())
    }

    @Test fun findsASitesCodes() {
        val site = Sites.groups(listOf(login("1", "https://amazon.in"), login("2", "https://github.com", name = "GitHub"))).first { it.key == "amazon" }
        assertTrue(Sites.matches(site, "Amazon"))
        assertTrue(Sites.matches(site, " amazon "))
        assertEquals(false, Sites.matches(site, "Amazon Web Services"))
        assertEquals(false, Sites.matches(site, "GitHub"))
        assertEquals(false, Sites.matches(site, ""))
    }

    @Test fun hostedAppsStaySeparate() {
        val logins = listOf(login("1", "https://zz-one.vercel.app"), login("2", "https://zz-two.vercel.app"))
        assertEquals(2, Sites.groups(logins).size)
        assertEquals(setOf("1", "2"), PasswordHealth.reused(logins))
    }
}
