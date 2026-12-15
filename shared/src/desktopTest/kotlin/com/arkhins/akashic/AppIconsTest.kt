package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Each app in a Firebase set can carry its own picture, kept sealed and dropped with the icon. */
class AppIconsTest {
    private class Store : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    @Test fun keepsAndDropsAppIcons() = runBlocking {
        val store = Store()
        val vault = Vault(store).also { it.create("correct horse battery".toCharArray()) }
        val icon = vault.saveIcon(byteArrayOf(1, 2, 3), "zz alpha")
        val set = vault.saveEnv(EnvFile(project = "zz-project", environment = "android", kind = "firebase", entries = listOf(
            EnvEntry("appId.zz.app", "1:1:android:aa", secret = false), EnvEntry("appId.zz.app.alpha", "1:1:android:bb", secret = false),
        ), appIcons = mapOf("zz.app.alpha" to icon.id)))
        assertEquals(1, vault.iconUses(icon.id))

        // Read back after a lock.
        vault.lock()
        vault.unlock("correct horse battery".toCharArray())
        assertEquals(mapOf("zz.app.alpha" to icon.id), vault.envFiles.value.first { it.id == set.id }.appIcons)

        vault.deleteIcon(icon.id)
        assertTrue(vault.envFiles.value.first { it.id == set.id }.appIcons.isEmpty())
    }
}
