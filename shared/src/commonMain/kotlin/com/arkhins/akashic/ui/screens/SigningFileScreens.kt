package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.SigningFiles
import com.arkhins.akashic.dev.SigningKind
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.keystore.Expiry
import com.arkhins.akashic.keystore.detailsJson
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.AllDetails
import com.arkhins.akashic.ui.components.FieldRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault

/**
 * The page of a signing file with nothing to unlock: an App Store Connect key (.p8) or a
 * provisioning profile. What it says about itself, the secrets a build needs, and the file.
 */
@Composable
internal fun SigningFileScreen(state: AppState, ks: KeystoreItem) {
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val now = remember { nowMillis() }
    val kind = ks.signing

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    Page {
        TopBar(onBack = { state.pop() }) {
            state.platform.shareFile?.let { share -> ToolbarAction(Icons.Rounded.Share, "Share ${ks.fileName}") { share(ks.fileName, Vault.unb64(ks.file)) } }
            ToolbarAction(Icons.Rounded.Edit, "Edit details") { editing = true }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete", danger = true) { confirmDelete = true }
        }
        KeystoreHero(state, ks, null, now) {}

        val expiry = ks.expiryLine(now)
        if (expiry != null && expiry.second != Expiry.OK) {
            SoftNote(
                expiry.first + ". " + if (expiry.second == Expiry.EXPIRED) "Make a new one on the Apple developer site." else "Renew it before then.",
                Tint.DANGER, Icons.Rounded.WarningAmber,
            )
        }

        PlaceRow(state, placeOf(state, ks), { ProjectTrees.repoFor(it, "", null) }, ks.id) { pl -> state.vault.saveKeystore(ks.copy(projectId = pl.projectId, repo = pl.repo, app = "")) }

        when (kind) {
            SigningKind.PROFILE -> {
                Section("What it says")
                ProfileFacts(ks.info, now) { l, v -> copy(l, v) }
            }
            SigningKind.APPLE_KEY -> {
                Section("Its IDs")
                Group {
                    row { KeyIdRow("Key ID", ks.info["keyId"], Icons.Rounded.Key, { editing = true }) { copy("Key ID", it) } }
                    row { KeyIdRow("Issuer ID", ks.info["issuerId"], Icons.Rounded.Badge, { editing = true }) { copy("Issuer ID", it) } }
                }
            }
            else -> {}
        }

        Spacer(Modifier.height(4.dp))
        QuickActions(Tint.KEYSTORE, listOf(
            QuickAction(Icons.Rounded.Save, "Save file", "${ks.fileName}, to this device", Icons.Rounded.Download) {
                state.platform.saveFile(ks.fileName, Vault.unb64(ks.file)) { ok -> if (ok) state.say(scope, "Saved ${ks.fileName}") }
            },
        ))

        SigningCi(ks) { l, v -> copy(l, v) }

        if (ks.notes.isNotEmpty()) { Section("Notes"); NotesCard(ks.notes) }
        val details = remember(ks) { ks.detailsJson() }
        AllDetails(details, Tint.KEYSTORE) { l, v -> copy(l, v) }
        Spacer(Modifier.height(24.dp))
    }

    if (editing) {
        KeystoreDetailsSheet(state, ks, onDismiss = { editing = false }) { changed ->
            state.vault.saveKeystore(changed)
            state.say(scope, "Saved")
        }
    }

    if (confirmDelete) {
        ConfirmDelete(
            "Delete ${ks.name}?",
            if (kind == SigningKind.APPLE_KEY) "The key is removed from the vault. Apple lets you download a key only once: save the file first if this is your only copy."
            else "The profile is removed from the vault. You can download it again from the Apple developer site.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(ks.id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${ks.name}")
        }
    }
}

/** A key file's ID: tap copies it, or opens the details to add it when it isn't there yet. */
@Composable
private fun KeyIdRow(label: String, value: String?, icon: androidx.compose.ui.graphics.vector.ImageVector, onAdd: () -> Unit, onCopy: (String) -> Unit) {
    if (value.isNullOrBlank()) LinkRow(icon, Tint.NEUTRAL, label, "Not added yet", onClick = onAdd)
    else FieldRow(label, value, mono = true, icon = icon, tint = Tint.KEYSTORE) { onCopy(value) }
}

/** What a provisioning profile says about itself, from the facts kept when it was added. */
@Composable
internal fun ProfileFacts(info: Map<String, String>, now: Long, onCopy: ((label: String, value: String) -> Unit)?) {
    fun tap(label: String, value: String): (() -> Unit)? = onCopy?.let { c -> { c(label, value) } }
    Group {
        info["appId"]?.let { v -> row { FieldRow("App ID", v, mono = true, icon = Icons.Rounded.Apps, tint = Tint.KEYSTORE, onCopy = tap("App ID", v)) } }
        val team = listOfNotNull(info["teamName"], info["teamId"]).joinToString(" · ")
        if (team.isNotEmpty()) row { FieldRow("Team", team, icon = Icons.Rounded.Groups, tint = Tint.KEYSTORE, onCopy = tap("Team ID", info["teamId"] ?: team)) }
        info["kind"]?.let { v -> row { FieldRow("Kind", listOfNotNull(v, info["platforms"]).joinToString(" · "), icon = Icons.Rounded.Badge, tint = Tint.KEYSTORE) } }
        info["devices"]?.let { v -> row { FieldRow("Devices", if (v == "1") "1 device" else "$v devices", icon = Icons.Rounded.Devices, tint = Tint.KEYSTORE) } }
        info["expires"]?.toLongOrNull()?.let { at ->
            row { FieldRow(if (at < now) "Expired" else "Expires", formatDate(at), icon = Icons.Rounded.CalendarMonth, tint = if (at < now) Tint.DANGER else Tint.KEYSTORE) }
        }
        info["uuid"]?.let { v -> row { FieldRow("UUID", v, mono = true, icon = Icons.Rounded.Fingerprint, tint = Tint.KEYSTORE, onCopy = tap("UUID", v)) } }
    }
}

/**
 * The secrets a build server keeps for a certificate, key or profile, under the names the usual
 * guides use, each one tap to copy, then the steps a job runs to put the file to use.
 */
@Composable
internal fun SigningCi(ks: KeystoreItem, onCopy: (label: String, value: String) -> Unit) {
    val secrets = SigningFiles.ciSecrets(ks)
    if (secrets.isEmpty()) return
    val shown = remember(ks.id) { mutableStateSetOf<String>() }
    Section("Use it in CI")
    Group {
        secrets.forEach { s ->
            row {
                when {
                    s.value.isEmpty() -> FieldRow(s.name, "${s.label} · not added yet", mono = false, icon = Icons.Rounded.Key, tint = Tint.NEUTRAL)
                    s.file -> FieldRow(s.name, s.label, icon = Icons.Rounded.DataObject, tint = Tint.KEYSTORE) { onCopy("${s.label} · store it as ${s.name}", s.value) }
                    // Key and issuer IDs aren't secret; only a password hides behind dots.
                    "PASSWORD" in s.name -> FieldRow(
                        s.name, s.value, secret = true, shown = s.name in shown,
                        onToggle = { if (s.name in shown) shown.remove(s.name) else shown.add(s.name) },
                        icon = Icons.Rounded.Lock, tint = Tint.KEYSTORE,
                    ) { onCopy(s.name, s.value) }
                    else -> FieldRow(s.name, s.value, mono = true, icon = Icons.Rounded.Badge, tint = Tint.KEYSTORE) { onCopy(s.name, s.value) }
                }
            }
        }
    }
    val names = secrets.joinToString("\n") { it.name }
    val commands = SigningFiles.ciCommands(ks)
    Spacer(Modifier.height(4.dp))
    QuickActions(Tint.KEYSTORE, listOfNotNull(
        QuickAction(Icons.Rounded.Badge, "Secret names", "${secrets.size} names, one a line", Icons.Rounded.ContentCopy) { onCopy("Secret names", names) },
        commands?.let { QuickAction(Icons.Rounded.Terminal, "CI commands", "Put it to use in a job", Icons.Rounded.ContentCopy) { onCopy("CI commands", it) } },
    ))
}
