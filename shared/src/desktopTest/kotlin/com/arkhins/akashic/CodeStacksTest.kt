package com.arkhins.akashic

import com.arkhins.akashic.otp.BackupCode
import com.arkhins.akashic.otp.NewKeys
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.withKey
import com.arkhins.akashic.otp.withPreviousBack
import com.arkhins.akashic.ui.screens.CodeSort
import com.arkhins.akashic.ui.screens.sortStacks
import com.arkhins.akashic.vault.SettingsStore
import kotlin.test.assertNull
import com.arkhins.akashic.ui.screens.JUST_ADDED_MS
import com.arkhins.akashic.ui.screens.accountLabel
import com.arkhins.akashic.ui.screens.fitAccount
import com.arkhins.akashic.ui.screens.stackKey
import com.arkhins.akashic.ui.screens.stacksOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Several accounts on one platform as one stack: what stacks, in what order, and how a long email is cut. Made-up ZZ accounts. */
class CodeStacksTest {
    private class MemoryStore : com.arkhins.akashic.platform.FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private fun e(id: String, issuer: String, account: String, createdAt: Long = 1L) =
        OtpEntry(id = id, issuer = issuer, account = account, secret = "JBSWY3DPEHPK3PXP", createdAt = createdAt)

    private val all = listOf(
        e("g1", "GitHub", "zz.dev.work@example.com"),
        e("o1", "Google", "zz.home@example.com"),
        e("g2", "github.com", "zz.home@example.com"),
        e("z1", "ZZ Intranet", "zz.one@example.com"),
        e("g3", "GITHUB", "zz.client@example.com"),
        e("z2", "zz intranet", "zz.two@example.com"),
        e("p1", "ZZ Portal", "zz.one@example.com"),
    )

    @Test fun sortsByNameOrByHand() {
        val stacks = stacksOf(all, emptyList(), 0L)
        assertEquals(listOf("GitHub", "Google", "ZZ Intranet", "ZZ Portal"), sortStacks(stacks, CodeSort.AZ, emptyList()).map { it.name })
        assertEquals(listOf("ZZ Portal", "ZZ Intranet", "Google", "GitHub"), sortStacks(stacks, CodeSort.ZA, emptyList()).map { it.name })
        assertEquals(stacks.map { it.key }, sortStacks(stacks, CodeSort.ADDED, listOf("p1")).map { it.key })
        // By hand: a platform sits where the first of its accounts is, and one never arranged comes last.
        assertEquals(listOf("ZZ Portal", "GitHub", "Google", "ZZ Intranet"), sortStacks(stacks, CodeSort.MINE, listOf("p1", "g3", "o1")).map { it.name })
        assertEquals(stacks.map { it.key }, sortStacks(stacks, CodeSort.MINE, emptyList()).map { it.key })
        assertEquals(CodeSort.ADDED, CodeSort.of("zz-nonsense"))
        assertEquals(CodeSort.MINE, CodeSort.of("mine"))
    }

    @Test fun theAccountLookedAtLastIsRemembered() {
        val files = MemoryStore()
        val s = SettingsStore(files)
        s.shownCode("g2", listOf("g1", "g2", "g3"))
        s.shownCode("o1", listOf("o1"))
        s.shownCode("g3", listOf("g1", "g2", "g3"))
        // One for each platform, the last looked at first; kept across a restart.
        assertEquals(listOf("g3", "o1"), s.state.value.shownCodes)
        assertEquals(listOf("g3", "o1"), SettingsStore(files).state.value.shownCodes)
    }

    @Test fun aNewKeyKeepsTheAccountAndTheOldKey() {
        val old = OtpEntry(
            id = "zz1", issuer = "ZZ Site", account = "zz@example.com", secret = "JBSWY3DPEHPK3PXP", createdAt = 5,
            iconId = "zz-icon", tags = listOf("Work"), backupCodes = listOf(BackupCode("zz-1111")),
        )
        val draft = NewKeys.read("otpauth://totp/ZZ%20Other:zz2@example.com?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&digits=8&period=60", old)!!
        val now = old.withKey(draft, 99)
        // Only the key and how codes are made change; the name, picture, tags and recovery codes stay.
        assertEquals(old.copy(secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", digits = 8, period = 60, previous = now.previous), now)
        assertEquals("JBSWY3DPEHPK3PXP", now.previous?.secret)
        assertEquals(6, now.previous?.digits)
        assertEquals(99L, now.previous?.replacedAt)
        // Put back: the old key is in use again and the new one is kept in its turn.
        val back = now.withPreviousBack(100)
        assertEquals("JBSWY3DPEHPK3PXP", back.secret)
        assertEquals(6, back.digits)
        assertEquals(30, back.period)
        assertEquals("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", back.previous?.secret)
        // The same key again changes nothing, however it was typed.
        assertEquals(old, old.withKey(NewKeys.read("jbsw y3dp ehpk 3pxp", old)!!, 1))
        // A bare key makes codes the way the account already does.
        assertEquals(8, NewKeys.read("GEZDGNBVGY3TQOJQ", old.copy(digits = 8))!!.digits)
        // Not one account's key: a web link, a transfer QR, something too short.
        assertNull(NewKeys.read("https://example.com/zz", old))
        assertNull(NewKeys.read("otpauth-migration://offline?data=zz", old))
        assertNull(NewKeys.read("ZZ", old))
    }

    @Test fun sameLogoOrSameNameIsOneStack() {
        val stacks = stacksOf(all, emptyList(), 0L)
        // In the order the platforms were first added, each with its accounts as added.
        assertEquals(listOf(listOf("g1", "g2", "g3"), listOf("o1"), listOf("z1", "z2"), listOf("p1")), stacks.map { s -> s.accounts.map { it.id } })
        // "GitHub", "github.com" and "GITHUB" share a logo; the two intranets share a name, capitals aside.
        assertEquals(stackKey(all[0]), stackKey(all[2]))
        assertEquals(stackKey(all[3]), stackKey(all[5]))
        assertNotEquals(stackKey(all[3]), stackKey(all[6]))
        // Names that differ give way to the platform's own; names that agree are kept as typed.
        assertEquals("GitHub", stacks[0].name)
        assertEquals("Google", stacks[1].name)
        // Every account is in exactly one stack.
        assertEquals(all.map { it.id }.sorted(), stacks.flatMap { s -> s.accounts.map { it.id } }.sorted())
    }

    @Test fun lastCopiedIsOnTopAndJustAddedComesFirst() {
        val now = 100 * JUST_ADDED_MS
        // Copied most recently first: g3, then g2.
        assertEquals(listOf("g3", "g2", "g1"), stacksOf(all, listOf("g3", "o1", "g2"), now)[0].accounts.map { it.id })
        // One added a moment ago goes before even the last one copied.
        val fresh = all + e("g4", "GitHub", "zz.new@example.com", createdAt = now - 1000)
        assertEquals(listOf("g4", "g3", "g1", "g2"), stacksOf(fresh, listOf("g3"), now)[0].accounts.map { it.id })
        // Once it is no longer fresh it falls back to its place.
        assertEquals(listOf("g3", "g1", "g2", "g4"), stacksOf(fresh, listOf("g3"), now + JUST_ADDED_MS)[0].accounts.map { it.id })
    }

    @Test fun aFilterLeavesOnlyItsAccountsInAStack() {
        // What a search for part of an email passes on: the stack is then just that account, a single card again.
        val found = all.filter { it.account.contains("client") }
        assertEquals(listOf(listOf("g3")), stacksOf(found, emptyList(), 0L).map { s -> s.accounts.map { it.id } })
    }

    @Test fun anAccountIsToldApartByItsEmail() {
        val git = stacksOf(all, emptyList(), 0L)[0].accounts
        assertEquals("zz.dev.work@example.com", accountLabel(git[0], git))
        // With no account saved the platform's name stands in.
        val bare = listOf(e("a", "ZZ Work", ""), e("b", "ZZ Home", ""))
        assertEquals("ZZ Work", accountLabel(bare[0], bare))
        // Two that share an email under different names say which is which.
        val twins = listOf(e("a", "GitHub", "zz@example.com"), e("b", "github.com", "zz@example.com"))
        assertEquals("GitHub · zz@example.com", accountLabel(twins[0], twins))
        assertEquals("github.com · zz@example.com", accountLabel(twins[1], twins))
    }

    @Test fun aLongEmailLosesItsMiddle() {
        assertEquals("zz.home@example.com", fitAccount("zz.home@example.com", 26))
        val cut = fitAccount("zz.client.studio.billing@example.com", 26)
        assertEquals("zz.client.stu…@example.com", cut)
        assertTrue(cut.length <= 26)
        // The start and everything from the @ are kept even when there is hardly room.
        assertEquals("zz.…@example.com", fitAccount("zz.client.studio.billing@example.com", 8))
        // A name that is not an email loses its end.
        assertEquals("zz-a-very-lon…", fitAccount("zz-a-very-long-user-name", 14))
    }
}
