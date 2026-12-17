package com.arkhins.akashic

import com.arkhins.akashic.autofill.Autofill
import com.arkhins.akashic.autofill.FieldRole
import com.arkhins.akashic.autofill.SeenField
import com.arkhins.akashic.vault.LoginItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The thinking of autofill that needs no phone. Every site, name and password here is made up and starts with zz. */
class AutofillTest {
    // android.text.InputType: text 1, with password 0x80, shown password 0x90, web password 0xE0, email 0x20; number 2 with password 0x10.
    private val textPassword = 1 or 0x80
    private val textVisible = 1 or 0x90
    private val textEmail = 1 or 0x20
    private val numberPassword = 2 or 0x10

    @Test fun knowsWhichBoxIsWhich() {
        // What the app says about itself counts first.
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(hints = listOf("username"))))
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(hints = listOf("emailAddress"))))
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(hints = listOf("password"))))
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(hints = listOf("newPassword"))))
        assertNull(Autofill.role(SeenField(hints = listOf("creditCardNumber"), inputType = textPassword)))
        assertNull(Autofill.role(SeenField(hints = listOf("smsOTPCode"), idName = "password_otp")))
        // A web page's inputs.
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(htmlType = "password")))
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(htmlType = "text", htmlAutocomplete = "current-password")))
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(htmlType = "text", htmlAutocomplete = "username")))
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(htmlType = "email")))
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(htmlType = "text", htmlName = "login_field")))
        assertNull(Autofill.role(SeenField(htmlType = "text", htmlAutocomplete = "one-time-code", htmlName = "user_code")))
        assertNull(Autofill.role(SeenField(htmlType = "search", htmlName = "user_search")))
        assertNull(Autofill.role(SeenField(htmlType = "text", htmlName = "q")))
        // autocomplete="off" arrives as the hint "off": it says nothing, so the browser's own reading counts.
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(hints = listOf("off"), htmlType = "text", htmlName = "zzPsno", browserGuess = "USERNAME")))
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(hints = listOf("off"), htmlType = "password", htmlName = "zzPassword", browserGuess = "PASSWORD")))
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(hints = listOf("off"), htmlType = "password")))
        assertTrue(Autofill.mayBeUsername(SeenField(hints = listOf("off"), htmlType = "text", htmlName = "zzPsno")))
        assertNull(Autofill.role(SeenField(hints = listOf("off"), htmlType = "text", htmlName = "zzBox", browserGuess = "UNKNOWN_TYPE")))
        // An app's boxes that say nothing: how they are typed into, then their names.
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(inputType = textPassword)))
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(inputType = textEmail)))
        assertEquals(FieldRole.PASSWORD, Autofill.role(SeenField(inputType = textVisible, idName = "et_password")))
        assertNull(Autofill.role(SeenField(inputType = textVisible, idName = "et_name")))
        assertNull(Autofill.role(SeenField(inputType = numberPassword, idName = "pin_entry")))
        assertEquals(FieldRole.USERNAME, Autofill.role(SeenField(inputType = 1, hint = "Mobile number or email")))
        assertNull(Autofill.role(SeenField(inputType = 1, hint = "Search users")))
        assertNull(Autofill.role(SeenField(inputType = 1, idName = "otp_user_code")))
        // A plain box right above a password may be the name; one named as something else may not.
        assertTrue(Autofill.mayBeUsername(SeenField(inputType = 1, idName = "field_1")))
        assertFalse(Autofill.mayBeUsername(SeenField(inputType = 1, idName = "captcha_text")))
        assertFalse(Autofill.mayBeUsername(SeenField(hints = listOf("postalCode"))))
        assertFalse(Autofill.mayBeUsername(SeenField(inputType = 2)))
    }

    @Test fun aLoginIsOfferedOnlyOnItsOwnSite() {
        assertEquals("zz.example.com", Autofill.hostOf("https://www.zz.example.com/login?next=1"))
        assertEquals("com.zz.app", Autofill.hostOf("android://AbC123==@com.zz.app/"))
        assertEquals("google.com", Autofill.site("accounts.google.com"))
        assertEquals("zz.co.in", Autofill.site("shop.zz.co.in"))
        assertEquals("zz.com.au", Autofill.site("www.zz.com.au"))
        assertEquals("zz.in", Autofill.site("my.zz.in"))
        // Each name on a shared host is someone else's.
        assertEquals("zz-one.github.io", Autofill.site("zz-one.github.io"))
        assertFalse(Autofill.sameSite("zz-one.github.io", "zz-two.github.io"))
        assertFalse(Autofill.sameSite("zz-one.vercel.app", "zz-two.vercel.app"))
        assertEquals("192.168.1.10", Autofill.site("192.168.1.10"))
        assertTrue(Autofill.sameSite("accounts.zz.com", "mail.zz.com"))
        // A look-alike is another site.
        assertFalse(Autofill.sameSite("zz.com", "zz.com.evil.example"))
        assertFalse(Autofill.sameSite("zz.com", "zzz.com"))
        assertFalse(Autofill.sameSite("", ""))

        val site = LoginItem(id = "1", name = "ZZ Site", url = "https://zz.com/login", username = "zz@example.com", password = "zz-pass-1", updatedAt = 10)
        val sub = LoginItem(id = "2", name = "ZZ Accounts", url = "accounts.zz.com", username = "zz2@example.com", password = "zz-pass-2", updatedAt = 20)
        val other = LoginItem(id = "3", name = "ZZ Other", url = "https://zz-other.com", username = "zz@example.com", password = "zz-pass-3", moreUrls = listOf("android://com.zzother.app"))
        val all = listOf(site, sub, other)
        // Logins for the exact address only, when there are any: a sub-domain is often another service.
        assertEquals(listOf("2"), Autofill.matches(all, "accounts.zz.com", "com.android.chrome").map { it.id })
        assertEquals(listOf("1"), Autofill.matches(all, "zz.com", "com.android.chrome").map { it.id })
        // None for this address: the site's, the main address's first, then other sub-domains'.
        assertEquals(listOf("1", "2"), Autofill.matches(all, "mail.zz.com", "com.android.chrome").map { it.id })
        assertTrue(Autofill.matches(all, "zz.com.evil.example", "com.android.chrome").isEmpty())
        // An app is matched only when a login names its package; a browser's own boxes never are.
        assertEquals(listOf("3"), Autofill.matches(all, "", "com.zzother.app").map { it.id })
        assertTrue(Autofill.matches(all, "", "com.zz.android").isEmpty())
        assertTrue(Autofill.matches(all, "", "com.android.chrome").isEmpty())
        // By its package name an app may be a site's: offered to choose from, and linked once chosen.
        assertEquals("zz.com", Autofill.siteOfPackage("com.zz.android"))
        assertEquals("amazon.in", Autofill.siteOfPackage("in.amazon.mShop.android.shopping"))
        assertNull(Autofill.siteOfPackage("zzapp"))
        assertEquals(listOf("2", "1"), Autofill.guesses(all, "com.zz.android").map { it.id })
        assertTrue(Autofill.guesses(all, "com.zzother.app").isEmpty())
        val linked = assertNotNull(Autofill.linked(site, "", "com.zz.android"))
        assertEquals(listOf("android://com.zz.android"), linked.moreUrls)
        assertEquals(listOf("1"), Autofill.matches(listOf(linked, sub), "", "com.zz.android").map { it.id })
        assertNull(Autofill.linked(linked, "", "com.zz.android"))
        // A login filled by hand on a page is never tied to that page.
        assertNull(Autofill.linked(site, "zz-other.com", "com.android.chrome"))
    }

    @Test fun passwordsSortByNameOrByTime() {
        val day = 24 * 60 * 60 * 1000L
        val now = 400 * day
        assertEquals(com.arkhins.akashic.ui.screens.LoginSort.AZ, com.arkhins.akashic.ui.screens.LoginSort.of(""))
        assertEquals(com.arkhins.akashic.ui.screens.LoginSort.AZ, com.arkhins.akashic.ui.screens.LoginSort.of("zz-unknown"))
        assertEquals(com.arkhins.akashic.ui.screens.LoginSort.NEWEST, com.arkhins.akashic.ui.screens.LoginSort.of("new"))
        val bucket = com.arkhins.akashic.ui.screens.LoginSort.Companion::bucket
        assertEquals("Last 24 hours", bucket(now - 60_000, now))
        assertEquals("Last 7 days", bucket(now - 2 * day, now))
        assertEquals("Last 30 days", bucket(now - 10 * day, now))
        assertEquals("Earlier", bucket(now - 90 * day, now))
        // A login from before times were kept.
        assertEquals("Earlier", bucket(0, now))
        val l = LoginItem(id = "1", name = "ZZ", createdAt = 5, updatedAt = 9)
        assertEquals(5, com.arkhins.akashic.ui.screens.LoginSort.NEWEST.at(l))
        assertEquals(9, com.arkhins.akashic.ui.screens.LoginSort.CHANGED.at(l))
        assertTrue(com.arkhins.akashic.ui.screens.LoginSort.NEWEST.byTime)
        assertFalse(com.arkhins.akashic.ui.screens.LoginSort.ZA.byTime)
    }

    @Test fun savingAddsOrUpdatesAndNeverGuessesWhose() {
        val site = LoginItem(id = "1", name = "ZZ Site", url = "https://zz.com", username = "zz@example.com", password = "zz-pass-1")
        val second = LoginItem(id = "2", name = "ZZ Site", url = "https://zz.com", username = "zz2@example.com", password = "zz-pass-2")
        val all = listOf(site, second)
        // The same sign-in again: nothing to do.
        assertNull(Autofill.toSave(all, "zz.com", "com.android.chrome", "", "ZZ@example.com", "zz-pass-1"))
        // A new password for a known name at the same address: that login, changed.
        val changed = assertNotNull(Autofill.toSave(all, "zz.com", "com.android.chrome", "", "zz@example.com", "zz-pass-new"))
        assertFalse(changed.isNew); assertEquals("1", changed.login.id); assertEquals("zz-pass-new", changed.login.password); assertEquals("ZZ Site", changed.login.name)
        // The main address's login filled on a sub-domain and sent unchanged: nothing to ask.
        assertNull(Autofill.toSave(all, "staff.zz.com", "com.android.chrome", "", "zz@example.com", "zz-pass-1"))
        // The same email with another password on a sub-domain: its own new login, the main one untouched.
        val own = assertNotNull(Autofill.toSave(all, "staff.zz.com", "com.android.chrome", "", "zz@example.com", "zz-pass-staff"))
        assertTrue(own.isNew); assertEquals("https://staff.zz.com", own.login.url)
        // A new name on the same site: a new login for the page it was typed on.
        val added = assertNotNull(Autofill.toSave(all, "accounts.zz.com", "com.android.chrome", "", " zz3@example.com ", "zz-pass-3"))
        assertTrue(added.isNew); assertEquals("https://accounts.zz.com", added.login.url); assertEquals("zz3@example.com", added.login.username); assertEquals("", added.login.id)
        // A password with no name never overwrites a login that has one.
        val nameless = assertNotNull(Autofill.toSave(all, "zz.com", "com.android.chrome", "", "", "zz-pass-x"))
        assertTrue(nameless.isNew); assertEquals("", nameless.login.username)
        assertNull(Autofill.toSave(all, "zz.com", "com.android.chrome", "", "", "zz-pass-2"))
        // Saved without its name before: the name is filled in, or its password changed.
        val bare = LoginItem(id = "9", name = "", url = "https://zz-bare.com", password = "zz-pass-9")
        val named = assertNotNull(Autofill.toSave(listOf(bare), "zz-bare.com", "", "", "zz@example.com", "zz-pass-9"))
        assertFalse(named.isNew); assertEquals("9", named.login.id); assertEquals("zz@example.com", named.login.username)
        val bareChanged = assertNotNull(Autofill.toSave(listOf(bare), "zz-bare.com", "", "", "", "zz-pass-10"))
        assertFalse(bareChanged.isNew); assertEquals("zz-pass-10", bareChanged.login.password)
        // An app: saved under its package, with its name.
        val app = assertNotNull(Autofill.toSave(all, "", "com.zz.android", "ZZ App", "zz@example.com", "zz-pass-1"))
        assertTrue(app.isNew); assertEquals("android://com.zz.android", app.login.url); assertEquals("ZZ App", app.login.name)
        assertEquals("com.zz.android", app.login.host())
        // Nothing typed as the password: nothing saved.
        assertNull(Autofill.toSave(all, "zz.com", "", "", "zz@example.com", ""))
    }
}
