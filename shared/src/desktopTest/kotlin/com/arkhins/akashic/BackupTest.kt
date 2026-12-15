package com.arkhins.akashic

import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    @Test fun restoreOnANewDeviceWithPasswordOrRecoveryCode() = runBlocking {
        val old = Vault(MemoryStore())
        val code = old.create("old phone pw".toCharArray())
        old.add(listOf(OtpDraft("GitHub", "arkhins", "JBSWY3DPEHPK3PXP")))
        old.saveLogin(LoginItem(name = "Site", password = "secret-pass-1"))
        val text = old.backup()!!
        assertFalse(text.contains("secret-pass-1"))

        val fresh = Vault(MemoryStore())
        val backup = fresh.parseBackup(text)!!
        assertFalse(fresh.restore(backup, "wrong"))
        assertFalse(fresh.exists)
        assertTrue(fresh.restore(backup, "old phone pw"))
        assertEquals(1, fresh.entries.value.size)
        assertEquals("secret-pass-1", fresh.logins.value.single().password)

        // The recovery code works too, typed loosely.
        val other = Vault(MemoryStore())
        assertTrue(other.restore(other.parseBackup(text)!!, code.lowercase().replace("-", " ")))

        // Not over an existing vault.
        assertFalse(fresh.restore(backup, "old phone pw"))
        assertNull(fresh.parseBackup("{\"not\":\"a backup\"}"))
    }

    @Test fun mergeAddsNewAndSkipsWhatIsAlreadyHere() = runBlocking {
        val a = Vault(MemoryStore())
        a.create("pw a".toCharArray())
        a.add(listOf(OtpDraft("GitHub", "arkhins", "JBSWY3DPEHPK3PXP"), OtpDraft("Proton", "me", "JBSWY3DPEHPK3PXQ")))
        a.saveLogin(LoginItem(name = "Shared", url = "https://x.com", username = "u", password = "p"))
        a.saveEnv(EnvFile(project = "api", environment = "prod", entries = listOf(EnvEntry("K", "V"))))

        val b = Vault(MemoryStore())
        b.create("pw b".toCharArray())
        b.add(listOf(OtpDraft("GitHub", "arkhins", "JBSWY3DPEHPK3PXP")))   // same account, different id
        b.saveLogin(LoginItem(name = "Shared copy", url = "https://x.com", username = "u", password = "p"))

        val backup = b.parseBackup(a.backup()!!)!!
        assertNull(b.merge(backup, "pw b"))
        val r = assertNotNull(b.merge(backup, "pw a"))
        assertEquals(2, r.added)       // Proton + env
        assertEquals(2, r.skipped)     // GitHub + login
        assertEquals(setOf("GitHub", "Proton"), b.entries.value.map { it.issuer }.toSet())
        assertEquals("V", b.envFiles.value.single().entries.single().value)

        // Merged items are sealed with b's key: b still opens alone after a lock.
        b.lock()
        assertTrue(b.unlock("pw b".toCharArray()))
        assertEquals(2, b.entries.value.size)

        // Merging twice adds nothing.
        assertEquals(0, b.merge(backup, "pw a")!!.added)
    }
}
