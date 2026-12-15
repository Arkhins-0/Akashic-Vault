package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Add
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import com.arkhins.akashic.ui.components.IconChooserRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Support
import com.arkhins.akashic.ui.components.Tint
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.otp.Base32
import com.arkhins.akashic.otp.OtpAlgorithm
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualEntryScreen(state: AppState) {
    var issuer by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf(OtpType.TOTP) }
    var digits by remember { mutableStateOf(6) }
    var period by remember { mutableStateOf("30") }
    var algorithm by remember { mutableStateOf(OtpAlgorithm.SHA1) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val secretError = when {
        secret.isBlank() -> null
        !Base32.isValid(secret) -> "Keys use only the letters A–Z and the digits 2–7"
        Base32.normalize(secret).length < 16 -> "This key looks too short. Check it was copied in full"
        else -> null
    }
    val periodValue = period.toIntOrNull()
    val canSave = issuer.isNotBlank() && Base32.isValid(secret) && secretError == null &&
        (type == OtpType.HOTP || (periodValue != null && periodValue in 5..300))

    fun add() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val draft = OtpDraft(issuer, account, secret, type, algorithm, digits, periodValue ?: 30)
        val res = state.vault.add(listOf(draft))
        state.pop()
        state.report(res, scope, source = null)
    }

    Page(bottomBar = { MainButton("Add code", Modifier.fillMaxWidth(), enabled = canSave) { add() } }) {
        // The rarely needed settings sit behind the sliders button.
        TopBar({ state.pop() }) { ToolbarAction(Icons.Rounded.Tune, "More options") { more = !more } }
        DetailHeader("New code", issuer.trim().ifBlank { "2FA code" }, account.trim().ifBlank { null }, Tint.CODE) {
            HeaderTile(state, "", issuer.trim().ifBlank { "?" }, Tint.CODE, null)
        }
        Group {
            row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.CODE, "Service", issuer, { issuer = it }, "GitHub", capitalize = true) }
            row { FormField(Icons.Rounded.Person, Tint.CODE, "Account", account, { account = it }, "Email or username", keyboardType = KeyboardType.Email) }
            row { FormField(Icons.Rounded.Key, Tint.CODE, "Setup key", secret, { secret = it }, "Under the QR code", error = secretError, keyboardType = KeyboardType.Ascii, mono = true, imeAction = ImeAction.Done) }
        }
        if (more) {
            Section("Options")
            Group {
                row { FormChoice(Icons.Rounded.Timer, Tint.CODE, "Type", listOf(OtpType.TOTP to "Time-based", OtpType.HOTP to "Counter-based"), type) { type = it } }
                row { FormChoice(Icons.Rounded.Pin, Tint.CODE, "Digits", listOf(6 to "6", 7 to "7", 8 to "8"), digits) { digits = it } }
                row { FormChoice(Icons.Rounded.Tune, Tint.CODE, "Algorithm", OtpAlgorithm.entries.map { it to it.label }, algorithm) { algorithm = it } }
                if (type == OtpType.TOTP) row {
                    FormField(
                        Icons.Rounded.Timer, Tint.CODE, "Seconds per code", period, { period = it.filter(Char::isDigit).take(3) }, keyboardType = KeyboardType.Number,
                        error = if (periodValue == null || periodValue !in 5..300) "Between 5 and 300 seconds" else null, imeAction = ImeAction.Done,
                    )
                }
            }
        }
    }
}

@Composable
fun ImportScreen(state: AppState) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val haptics = LocalHapticFeedback.current

    fun run(input: String) {
        val r = state.importText(input)
        result = r
        if (r.first) text = ""
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // A file picked while Android had stopped the app.
    LaunchedEffect(Unit) { state.takeRestoredText()?.let { run(it) } }

    ImportPage(
        state, "Codes", "Import codes", Tint.CODE, result,
        fileTitle = "Choose a file", fileDetail = "Aegis, 2FAS or otpauth links",
        pasteHint = "otpauth:// links or JSON", text = text, onText = { text = it; result = null }, onRun = ::run,
        extra = if (state.platform.qrScanner == null) null else {
            { row { LinkRow(Icons.Rounded.QrCodeScanner, Tint.CODE, "Scan from Google Authenticator", "Its Transfer accounts QR codes") { state.pop(); state.push(Screen.Scanner) } } }
        },
    )
}

@Composable
fun EditCodeScreen(state: AppState, id: String) {
    val entries by state.vault.entries.collectAsState()
    val entry = entries.firstOrNull { it.id == id }
    if (entry == null) { androidx.compose.runtime.LaunchedEffect(Unit) { state.popIf(Screen.EditCode(id)) }; return }
    var issuer by remember(id) { mutableStateOf(entry.issuer) }
    var account by remember(id) { mutableStateOf(entry.account) }
    var iconId by remember(id) { mutableStateOf(entry.iconId) }
    var tags by remember(id) { mutableStateOf(entry.tags) }
    var newTag by remember(id) { mutableStateOf("") }
    val allTags = remember(entries) { (listOf("Work", "Personal") + entries.flatMap { it.tags }).distinctBy { it.lowercase() } }
    var confirmDelete by remember { mutableStateOf(false) }
    var keyOpen by remember(id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val changed = issuer.isNotBlank() && (issuer != entry.issuer || account != entry.account || iconId != entry.iconId || tags != entry.tags)
    fun addTag() {
        val t = newTag.trim()
        if (t.isNotEmpty() && tags.none { it.equals(t, true) }) tags = tags + t
        newTag = ""
    }
    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        state.vault.update(entry.copy(issuer = issuer.trim(), account = account.trim(), iconId = iconId, tags = tags))
        state.pop()
        state.say(scope, "Saved")
    }

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = changed) { save() } }) {
        TopBar({ state.pop() }) { ToolbarAction(Icons.Rounded.DeleteOutline, "Delete code", danger = true) { confirmDelete = true } }
        DetailHeader(
            "Code", issuer.trim().ifBlank { entry.title },
            "${if (entry.type == OtpType.TOTP) "Every ${entry.period} s" else "Counter"} · ${entry.digits} digits · ${entry.algorithm.label}", Tint.CODE,
        ) { HeaderTile(state, iconId, issuer.ifBlank { entry.title }, Tint.CODE, null) { iconId = it } }
        Group {
            row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.CODE, "Service", issuer, { issuer = it }, capitalize = true) }
            row { FormField(Icons.Rounded.Person, Tint.CODE, "Account", account, { account = it }, imeAction = ImeAction.Done) }
            // The key as dots: the eye shows it, the pencil takes a new one after a reset on the site.
            row { KeyFormRow(state, entry) { keyOpen = true } }
        }
        Section("Tags")
        Group {
            row {
                Box(Modifier.fillMaxWidth().padding(14.dp)) {
                    ChipRow {
                        (allTags + tags).distinctBy { it.lowercase() }.forEach { t ->
                            val on = tags.any { it.equals(t, true) }
                            Chip(t, selected = on, onClick = { tags = if (on) tags.filterNot { it.equals(t, true) } else tags + t })
                        }
                    }
                }
            }
            row {
                FormField(
                    Icons.Rounded.Tag, Tint.CODE, "New tag", newTag, { newTag = it.take(24) }, capitalize = true, imeAction = ImeAction.Done, onDone = ::addTag,
                    trailing = { SectionAction(Icons.Rounded.Add, "Add tag", Tint.CODE) { addTag() } },
                )
            }
        }
    }

    NewKeyFlow(state, id, keyOpen) { keyOpen = false }

    if (confirmDelete) {
        ConfirmDelete(
            "Delete ${entry.title}?",
            "Turn off two-factor sign-in on the site first, or you could be locked out." + (if (entry.backupCodes.isEmpty()) "" else " Its ${entry.backupCodes.size} recovery codes go too."),
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(entry.id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${entry.title}")
        }
    }
}
