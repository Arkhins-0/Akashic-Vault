package com.arkhins.akashic

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.arkhins.akashic.platform.Biometrics
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.Platform
import com.arkhins.akashic.platform.QrResult
import com.arkhins.akashic.platform.SecureClipboard
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.Alert
import com.arkhins.akashic.ui.AlertKind
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.Tab
import com.arkhins.akashic.ui.backupDue
import com.arkhins.akashic.ui.changedLine
import com.arkhins.akashic.ui.changedNames
import com.arkhins.akashic.ui.repeats
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.RemoteValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Alerts: what counts as a change, when one stays quiet, where a banner or notification leads. Fake "ZZ" data only. */
class AlertsTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    /** A device that can notify; [front] says whether Akashic is on screen. */
    private class FakeDevice(override val files: FileStore) : Platform {
        var front = true
        val posted = mutableListOf<Pair<String, String>>()
        override val inFront get() = front
        override val notify: (Int, String, String, String) -> Unit = { _, title, _, open -> posted += title to open }
        override val name = "phone"
        override val debugBuild = false
        override val clipboard = object : SecureClipboard { override fun copySecret(text: String, clearAfterMillis: Long) {} }
        override val biometrics: Biometrics? = null
        override val qrScanner: (@Composable (onResult: (String) -> Unit, onClose: () -> Unit) -> Unit)? = null
        override val scanScreen: (suspend () -> String?)? = null
        override fun pickQrImage(onResult: (QrResult) -> Unit) {}
        override fun pickTextFile(onResult: (String?) -> Unit) {}
        override fun saveTextFile(suggestedName: String, text: String, onResult: (Boolean) -> Unit) {}
        override fun pickFile(onResult: (com.arkhins.akashic.platform.PickedFile?) -> Unit) {}
        override fun saveFile(suggestedName: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {}
        override val dynamicColors: (@Composable (dark: Boolean) -> ColorScheme)? = null
    }

    private fun open(): Pair<AppState, FakeDevice> {
        val device = FakeDevice(MemoryStore())
        val state = AppState(device)
        runBlocking { state.vault.create("zz test password".toCharArray()) }
        state.setupInProgress = false
        return state to device
    }

    @Test fun aValueReadOnceAndHiddenNextIsNoChange() {
        // Vercel reads each encrypted value on its own; when one read fails the value comes back hidden.
        val read = listOf(RemoteValue("ZZ_KEY", "zz-secret", stamp = "5"), RemoteValue("ZZ_URL", "https://zz.example", stamp = "6"))
        val hidden = listOf(RemoteValue("ZZ_KEY", null, stamp = "5"), RemoteValue("ZZ_URL", "https://zz.example", stamp = "6"))
        assertEquals(emptyList(), changedNames(read, hidden))
        assertEquals(emptyList(), changedNames(hidden, read))
        // A new date is a change, read or not.
        assertEquals(listOf("ZZ_KEY"), changedNames(hidden, listOf(RemoteValue("ZZ_KEY", null, stamp = "7"), hidden[1])))
        // Without dates, two readable values that differ are a change; hidden on one side says nothing.
        assertEquals(listOf("ZZ_A"), changedNames(listOf(RemoteValue("ZZ_A", "1")), listOf(RemoteValue("ZZ_A", "2"))))
        assertEquals(emptyList(), changedNames(listOf(RemoteValue("ZZ_A", "1")), listOf(RemoteValue("ZZ_A", null))))
    }

    @Test fun changesAreNamedByKey() {
        val before = listOf(RemoteValue("ZZ_ONE", "a"), RemoteValue("ZZ_TWO", null, stamp = "1"), RemoteValue("ZZ_GONE", "x"))
        val after = listOf(RemoteValue("ZZ_ONE", "a"), RemoteValue("ZZ_TWO", null, stamp = "2"), RemoteValue("ZZ_NEW", "y"))
        assertEquals(listOf("ZZ_GONE", "ZZ_NEW", "ZZ_TWO"), changedNames(before, after))
        assertEquals(emptyList(), changedNames(before, before))
        assertEquals("3 values: ZZ_GONE, ZZ_NEW and 1 more", changedLine(changedNames(before, after)))
        assertEquals("1 value: ZZ_ONE", changedLine(listOf("ZZ_ONE")))
    }

    @Test fun theSameAlertStaysQuietForAWhile() {
        val now = nowMillis()
        val a = Alert(1, AlertKind.SERVICE_CHANGED, "ZZ set changed on Vercel", "1 value: ZZ_ONE", "set:zz", now)
        assertTrue(repeats(listOf(a), a.copy(id = 2, at = now + 60_000)))
        assertFalse(repeats(listOf(a), a.copy(id = 2, at = now + 7 * 60 * 60_000L)))
        assertFalse(repeats(listOf(a), a.copy(id = 2, open = "set:zz2")))
    }

    @Test fun backupReminderIsDailyOnceOld() {
        val day = 24L * 60 * 60_000
        val now = 100 * day
        assertTrue(backupDue(0, 0, now))
        assertFalse(backupDue(now - 5 * day, 0, now))
        assertTrue(backupDue(now - 31 * day, now - 2 * day, now))
        assertFalse(backupDue(now - 31 * day, now - day / 2, now))
    }

    @Test fun inFrontItIsABannerElseANotification() {
        val (state, device) = open()
        state.alert(AlertKind.SYNC_FAILED, "Sync stopped", "ZZ offline", "account")
        assertEquals("Sync stopped", state.popup?.title)
        assertTrue(device.posted.isEmpty())
        // The same again is quiet.
        state.popup = null
        state.alert(AlertKind.SYNC_FAILED, "Sync stopped", "ZZ offline", "account")
        assertNull(state.popup)
        assertEquals(1, state.alerts.size)

        // Not in front: a notification only when they're turned on.
        device.front = false
        state.alert(AlertKind.UPDATE, "Akashic 9.9 is ready", "Tap to update", "update")
        assertTrue(device.posted.isEmpty())
        state.settings.update { it.copy(deviceNotifications = true) }
        state.alert(AlertKind.BACKUP_OLD, "No backup yet", "Save a backup file", "backup")
        assertEquals(listOf("No backup yet" to "backup"), device.posted)
        assertEquals(3, state.unread)
    }

    @Test fun aKindTurnedOffSaysNothing() {
        val (state, _) = open()
        state.settings.update { it.copy(notifyOff = listOf(AlertKind.PROJECT_GONE.name)) }
        state.alert(AlertKind.PROJECT_GONE, "zz-site was deleted on Vercel", "1 saved set kept here", "checkup")
        assertTrue(state.alerts.isEmpty())
        assertNull(state.popup)
    }

    @Test fun anAlertOpensItsPage() {
        val (state, _) = open()
        state.vault.saveEnv(EnvFile(project = "zz-site", environment = "production", kind = "vercel", entries = emptyList()))
        val id = state.vault.envFiles.value.single().id
        state.tab = Tab.YOU; state.push(Screen.Security)
        state.openAlert("set:$id")
        assertEquals(Tab.VAULT, state.tab)
        assertEquals(Screen.EnvView(id), state.top)
        state.openAlert("checkup")
        assertEquals(Tab.HOME, state.tab)
        assertEquals(Screen.Checkup, state.top)
        // A set that's gone just opens the tab.
        state.openAlert("set:zz-missing")
        assertEquals(Screen.Tabs, state.top)

        // Locked: it waits for the unlock.
        state.lock()
        state.openAlert("backup")
        assertEquals(Screen.Tabs, state.top)
        runBlocking { state.vault.unlock("zz test password".toCharArray()) }
        state.applyPendingOpen()
        assertEquals(Tab.YOU, state.tab)
        assertEquals(Screen.Backup, state.top)
    }

    @Test fun lockingForgetsAlerts() {
        val (state, _) = open()
        state.alert(AlertKind.SYNC_FAILED, "Sync stopped", "ZZ offline", "account")
        state.lock()
        assertTrue(state.alerts.isEmpty())
        assertNull(state.popup)
        assertEquals(0, state.unread)
    }
}
