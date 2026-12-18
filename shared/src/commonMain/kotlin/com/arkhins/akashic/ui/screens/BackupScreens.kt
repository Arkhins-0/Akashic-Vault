package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.material.icons.rounded.Lock
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.ConfirmSheet
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.arkhins.akashic.vault.exportPlain
import com.arkhins.akashic.vault.exportCount
import com.arkhins.akashic.ui.Screen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.platform.PickedFile
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.vault.VaultFile
import kotlinx.coroutines.launch

/** "akashic-backup-2026-12-10.akashic" */
private fun backupName(now: Long): String {
    val parts = formatDate(now).split(' ') // 10 Dec 2026
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val m = (months.indexOf(parts[1]) + 1).toString().padStart(2, '0')
    return "akashic-backup-${parts[2]}-$m-${parts[0].padStart(2, '0')}.akashic"
}

/**
 * Choose a backup file, then type the password or recovery code it opens with.
 * [onOpen] returns null on success, or a message to show.
 */
@Composable
private fun BackupOpener(
    state: AppState,
    action: String,
    busyLabel: String,
    restored: PickedFile? = null,
    /** Goes up by one each time a tile outside asks for the file picker. */
    pickRequest: Int = 0,
    /** With a title, nothing shows until a file is chosen; then the file and its password sit under this title. */
    title: String? = null,
    onOpen: suspend (VaultFile, String) -> String?,
) {
    var picked by remember { mutableStateOf<Pair<String, VaultFile>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var secret by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun take(f: PickedFile) {
        val parsed = state.vault.parseBackup(f.bytes.decodeToString())
        picked = parsed?.let { f.name to it }
        problem = if (parsed == null) "${f.name} isn't an Akashic backup." else null
    }
    LaunchedEffect(restored) { restored?.let(::take) }
    LaunchedEffect(pickRequest) { if (pickRequest > 0) state.platform.pickFile { f -> if (f != null) take(f) } }

    val p = picked
    if (title != null && p != null) Section(title)
    if (title == null || p != null) Group {
        row {
            LinkRow(
                Icons.Rounded.FolderOpen, Tint.ENV, p?.first ?: "Choose a backup file",
                p?.let { "${it.second.items.size} items · made ${formatDate(it.second.createdAt)}" } ?: "An .akashic file",
            ) { state.platform.pickFile { f -> if (f != null) take(f) } }
        }
        if (p != null) row {
            FormSecret(Icons.Rounded.Lock, Tint.ENV, "Its master password or recovery code", secret, { secret = it; problem = null }, imeAction = androidx.compose.ui.text.input.ImeAction.Done)
        }
    }
    if (p != null) {
        MainButton(if (busy) busyLabel else action, FormPadding.sinkAway().fillMaxWidth().padding(top = 8.dp), enabled = !busy && secret.isNotBlank()) {
            val file = p.second
            val typed = secret.trim()
            problem = null
            state.run("backup-import") {
                problem = onOpen(file, typed)
                problem?.let { state.say(state.appScope, it) }
                if (problem == null) { secret = ""; picked = null }
            }
        }
    }
    problem?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.ErrorOutline) }
}

/** You → Backup: save the vault as a file, or bring in another vault's items. */
@Composable
fun BackupScreen(state: AppState) {
    val settings by state.settings.state.collectAsState()
    var result by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val restored = remember { state.takeRestoredFile() }
    var confirmExport by remember { mutableStateOf(false) }
    var pickRequest by remember { mutableStateOf(0) }

    Page {
        PageTop({ state.pop() }, "Settings", "Backup", if (settings.lastBackupAt > 0) "Last saved ${formatDate(settings.lastBackupAt)}" else "No backup saved yet", Tint.ENV, Icons.Rounded.Save)
        fun saveBackup() {
            val text = state.vault.backup() ?: return
            val name = backupName(nowMillis())
            state.platform.saveFile(name, text.encodeToByteArray()) { ok ->
                if (ok) {
                    state.settings.update { it.copy(lastBackupAt = nowMillis()) }
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.say(scope, "Saved $name")
                }
            }
        }
        // Four ways in and out, as tiles.
        BentoGroup(listOf(
            Bento(
                Icons.Rounded.Save, Tint.ENV, "Save backup",
                figure = if (settings.lastBackupAt > 0) "Saved" else "Never",
                line = if (settings.lastBackupAt > 0) formatDate(settings.lastBackupAt) else "One encrypted file", figureTint = if (settings.lastBackupAt > 0) Tint.ENV else Tint.API,
            ) { saveBackup() },
            Bento(Icons.Rounded.FolderOpen, Tint.LOGIN, "Add from backup", line = "An .akashic file") { result = null; pickRequest++ },
            Bento(Icons.Rounded.FileDownload, Tint.API, "Export JSON", line = "Not encrypted") { confirmExport = true },
            Bento(Icons.Rounded.CloudSync, Tint.CLOUD, "Sync") { state.push(Screen.Account) },
        ))
        LayerHeader(Icons.Rounded.Password, Tint.LOGIN, "Move to another app")
        BentoGroup(listOf(
            Bento(Icons.Rounded.Password, Tint.LOGIN, "Export passwords", line = "Chrome, Edge, Firefox…") { state.push(Screen.ExportPasswords) },
            Bento(Icons.Rounded.Shield, Tint.CODE, "Export codes", line = "Google, Microsoft, Aegis…") { state.push(Screen.ExportCodes) },
        ))

        BackupOpener(state, "Add items", "Opening…", restored, pickRequest, "Add from a backup") { backup, secret ->
            val r = state.vault.merge(backup, secret) ?: return@BackupOpener "That password or recovery code doesn't open this backup."
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            result = when {
                r.added == 0 -> "Nothing new: all ${r.skipped} items are already here."
                r.skipped == 0 -> "Added ${r.added} ${if (r.added == 1) "item" else "items"}."
                else -> "Added ${r.added} ${if (r.added == 1) "item" else "items"}. ${r.skipped} ${if (r.skipped == 1) "was" else "were"} already here."
            }
            null
        }
        result?.let { SoftNote(it, Tint.ENV, Icons.Rounded.CheckCircle) }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmExport) {
        ConfirmSheet(
            "Export ${state.vault.exportCount()} items unencrypted?",
            "Anyone who opens the file can read every password, code and key. Delete it once it's moved. To keep a copy, save a backup file.",
            "Export", Icons.Rounded.FileDownload, onCancel = { confirmExport = false },
        ) {
            confirmExport = false
            val day = backupName(nowMillis()).substringAfter("akashic-backup-", "").substringBefore('.').ifBlank { "export" }
            val name = "akashic-export-$day.json"
            state.platform.saveFile(name, state.vault.exportPlain(nowMillis()).encodeToByteArray()) { ok ->
                if (ok) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); state.say(scope, "Exported to $name") }
            }
        }
    }
}

/** Setup → "Restore from a backup": makes a saved vault this device's vault. */
@Composable
fun RestoreScreen(state: AppState, onBack: () -> Unit) {
    Page {
        PageTop(onBack, "Set up", "Restore", "It keeps its master password and recovery code", Tint.ENV, Icons.Rounded.Restore)
        BackupOpener(state, "Restore vault", "Restoring…") { backup, secret ->
            if (!state.vault.restore(backup, secret)) return@BackupOpener "That password or recovery code doesn't open this backup."
            state.setupInProgress = false
            null
        }
    }
}
