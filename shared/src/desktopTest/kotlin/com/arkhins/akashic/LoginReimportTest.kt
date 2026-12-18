package com.arkhins.akashic

import com.arkhins.akashic.logins.LoginImport
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Importing the same Chrome export again: nothing doubles, a changed password updates, an old one never comes back. */
class LoginReimportTest {
    private class MemoryStore(val map: MutableMap<String, String> = mutableMapOf()) : FileStore {
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private fun csv(vararg rows: String) = "name,url,username,password,note\n" + rows.joinToString("\n")

    private fun Vault.read(text: String) = importLogins(assertIs<LoginImport.Result.Found>(LoginImport.read(text)).logins)

    @Test fun aSecondImportOnlyChangesWhatChanged(): Unit = runBlocking {
        val v = Vault(MemoryStore())
        v.create("zz-pw".toCharArray())
        val first = v.read(csv(
            "ZZ Shop,https://shop.example.com/login,you@example.com,zz-old-1,",
            "ZZ Mail,https://mail.example.com,sam@example.com,zz-mail,",
        ))
        assertEquals(2, first.added.size)

        val again = v.read(csv(
            "ZZ Shop,https://shop.example.com/,you@example.com,zz-new-2,",
            "ZZ Mail,https://mail.example.com,sam@example.com,zz-mail,",
            "ZZ Bank,https://bank.example.com,sam@example.com,zz-bank,",
        ))
        assertEquals(listOf("ZZ Bank"), again.added.map { it.name })
        assertEquals(1, again.updated.size)
        assertEquals(1, again.same)
        assertEquals(3, v.logins.value.size)
        val shop = v.logins.value.single { it.name == "ZZ Shop" }
        assertEquals("zz-new-2", shop.password)
        assertEquals(listOf("zz-old-1"), shop.history.map { it.value })

        // An older export still has the first password: it isn't put back.
        val stale = v.read(csv("ZZ Shop,https://shop.example.com,you@example.com,zz-old-1,"))
        assertTrue(stale.added.isEmpty() && stale.updated.isEmpty())
        assertEquals("zz-new-2", v.logins.value.single { it.name == "ZZ Shop" }.password)

        // Another username on the same site is a login of its own.
        assertEquals(1, v.read(csv("ZZ Shop 2,https://shop.example.com,other@example.com,zz-x,")).added.size)
    }
}
