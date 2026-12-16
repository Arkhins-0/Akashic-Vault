package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.QuickAction
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Support
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.otp.BackupCode
import com.arkhins.akashic.otp.BackupCodes
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.softCard

/** "8 of 10 left", or null when the account has no recovery codes saved. */
fun OtpEntry.backupSummary(): String? =
    if (backupCodes.isEmpty()) null else "${backupLeft} of ${backupCodes.size} left"

/**
 * An account's recovery codes as a card: each one copies on a tap and is ticked off once used.
 * They stay as dots until [shown].
 */
@Composable
fun RecoveryCodeList(state: AppState, entry: OtpEntry, shown: Boolean, modifier: Modifier = Modifier, card: Boolean = true) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    val mono = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
    // Inside a card already (the code's page) the list sits on it, with no second layer.
    Column(modifier.fillMaxWidth().then(if (card) Modifier.softCard(Tint.CODE) else Modifier).padding(vertical = 6.dp)) {
        entry.backupCodes.forEachIndexed { i, b ->
            val used = b.usedAt != 0L
            Row(
                Modifier.fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        state.copy(scope, "Recovery code", b.code)
                    }
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                Text(
                    if (shown) b.code else b.code.map { if (it.isLetterOrDigit()) '•' else it }.joinToString(""),
                    Modifier.weight(1f).alpha(if (used) 0.45f else 1f),
                    style = mono.copy(textDecoration = if (used) TextDecoration.LineThrough else null),
                    color = c.onSurface,
                    maxLines = 1,
                )
                Checkbox(
                    checked = used,
                    onCheckedChange = { now ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val codes = entry.backupCodes.toMutableList()
                        codes[i] = b.copy(usedAt = if (now) nowMillis() else 0L)
                        state.vault.update(entry.copy(backupCodes = codes))
                    },
                    colors = CheckboxDefaults.colors(checkedColor = Tint.CODE.color),
                )
            }
        }
    }
}

/**
 * The one-time codes a site gives when two-factor sign-in is turned on, kept with the account's
 * 2FA code. Paste them in; later copy one, and tick it off once it has been used.
 */
@Composable
fun RecoveryCodesSheet(
    state: AppState, entryId: String,
    /** Open on the box for new codes, to replace the saved ones. */ replace: Boolean = false,
    /** Opened right after the account got a new key: it asks for the codes that came with it, and leaving keeps the old ones. */ afterNewKey: Boolean = false,
    onDismiss: () -> Unit,
) {
    val entries by state.vault.entries.collectAsState()
    val entry = entries.firstOrNull { it.id == entryId } ?: return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var editing by remember(entryId) { mutableStateOf(replace || entry.backupCodes.isEmpty()) }
    var shown by remember(entryId) { mutableStateOf(false) }
    var text by remember(entryId) { mutableStateOf("") }
    val c = MaterialTheme.colorScheme
    val mono = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)

    KitSheet(if (afterNewKey) "New recovery codes?" else "Recovery codes", Tint.RECOVERY, Icons.Rounded.Support, onDismiss, subtitle = if (afterNewKey) entry.title else null) { close ->
        if (editing) {
            val found = remember(text) { BackupCodes.parse(text) }
            if (afterNewKey) {
                Text(
                    "A reset usually ends the old recovery codes too. If ${entry.title} gave new ones with the new key, paste them here.",
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
            }
            VaultTextField(
                text, { text = it }, "Codes from ${entry.title}", singleLine = false, minLines = 5, imeAction = ImeAction.Default,
                supporting = when (found.size) { 0 -> if (text.isBlank()) "One a line" else "No codes found yet"; 1 -> "1 code found"; else -> "${found.size} codes found" },
            )
            if (entry.backupCodes.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                SoftNote("These replace the ${entry.backupCodes.size} codes saved now.", Tint.KEYSTORE)
            }
            Spacer(Modifier.height(18.dp))
            MainButton(if (found.isEmpty()) "Save codes" else "Save ${found.size} codes", Modifier.fillMaxWidth(), enabled = found.isNotEmpty()) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                state.vault.update(entry.copy(backupCodes = found.map { BackupCode(it) }))
                text = ""
                editing = false
                state.say(scope, "Saved ${found.size} recovery codes")
            }
            if (afterNewKey && entry.backupCodes.isNotEmpty()) {
                TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Keep the old ones", fontWeight = FontWeight.Bold) }
            } else if (entry.backupCodes.isNotEmpty()) {
                TextButton({ text = ""; editing = false }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel", fontWeight = FontWeight.Bold) }
            } else {
                TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Not now", fontWeight = FontWeight.Bold) }
            }
        } else {
            val left = entry.backupLeft
            Text(
                "${entry.title} · $left of ${entry.backupCodes.size} left. Tap to copy, tick when used.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
            )
            if (left <= 2) {
                Spacer(Modifier.height(12.dp))
                SoftNote(
                    if (left == 0) "Every code is used. Make new ones in ${entry.title}." else "Only $left left. Make new ones in ${entry.title} soon.",
                    Tint.PROJECT,
                )
            }
            Spacer(Modifier.height(14.dp))
            RecoveryCodeList(state, entry, shown)
            Spacer(Modifier.height(12.dp))
            QuickActions(Tint.CODE, listOfNotNull(
                QuickAction(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show") { shown = !shown },
                if (left > 0) QuickAction(Icons.Rounded.ContentCopy, "Copy unused") {
                    state.copy(scope, "Unused recovery codes", entry.backupCodes.filter { it.usedAt == 0L }.joinToString("\n") { it.code })
                } else null,
                QuickAction(Icons.Rounded.Autorenew, "Replace") { editing = true },
            ), inset = false)
        }
    }
}
