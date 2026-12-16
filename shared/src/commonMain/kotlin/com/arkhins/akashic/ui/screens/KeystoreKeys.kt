package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Column
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.keystore.KeepAlias
import com.arkhins.akashic.keystore.KeyCompare
import com.arkhins.akashic.keystore.KeyMatch
import com.arkhins.akashic.keystore.KeystoreMaker
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.keystore.KeystoreSource
import com.arkhins.akashic.keystore.MergeChoice
import com.arkhins.akashic.keystore.NewKeystore
import com.arkhins.akashic.keystore.choicesFor
import com.arkhins.akashic.keystore.compareKeys
import com.arkhins.akashic.keystore.defaultChoice
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.keystore.mergePlan
import com.arkhins.akashic.platform.PickedFile
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.KeystoreAlias
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The vault's copy of a keystore as a source for a rebuild, with the key passwords it knows. */
fun KeystoreItem.source() = KeystoreSource(Vault.unb64(file), storePassword, aliases.filter { it.keyPassword.isNotEmpty() }.associate { it.alias to it.keyPassword })

/**
 * [ks] rebuilt with the [keep] entries of [sources] (whose aliases, as read, are [sourceAliases]) and
 * [newKeys], checked by opening it again: every kept certificate must be there under its new name.
 * Null if anything doesn't open or match, so nothing is saved half done.
 */
suspend fun rebuildKeystore(
    ks: KeystoreItem, sources: List<KeystoreSource>, sourceAliases: List<List<KeystoreAlias>>, keep: List<KeepAlias>, newKeys: List<NewKeystore>,
): KeystoreItem? = withContext(Dispatchers.Default) {
    runCatching {
        val out = KeystoreMaker.rebuild(ks.format, ks.storePassword, sources, keep, newKeys, nowMillis()) ?: return@runCatching null
        // Keys that kept their own password, under their new names, so the read-back opens them.
        val own = keep.mapNotNull { k ->
            sources[k.from].keyPasswords[k.alias]?.takeIf { it.isNotEmpty() && it != sources[k.from].storePassword }?.let { k.writeAs to it }
        } + newKeys.filter { it.keyPassword.isNotEmpty() }.map { it.alias to it.keyPassword }
        val passwords = own.flatMap { (a, p) -> listOf(a to p, a.lowercase() to p) }.toMap()
        val after = KeystoreReader.read(out, ks.storePassword, passwords) as? KeystoreRead.Opened ?: return@runCatching null
        if (after.needKeyPassword.isNotEmpty()) return@runCatching null
        if (after.aliases.size != keep.size + newKeys.size) return@runCatching null
        val kept = keep.all { k ->
            val before = sourceAliases[k.from].firstOrNull { it.alias.equals(k.alias, ignoreCase = true) }?.cert?.sha256
            val now = after.aliases.firstOrNull { it.alias.equals(k.writeAs, ignoreCase = true) }?.cert?.sha256
            before != null && before == now
        }
        if (!kept) return@runCatching null
        ks.copy(file = Vault.b64(out), format = after.format, aliases = after.aliases)
    }.getOrNull()
}

/** What the keys section's + opens: make a key here, bring keys in from another copy, or take one out. */
@Composable
internal fun KeystoreKeysSheet(state: AppState, ks: KeystoreItem, chosen: KeystoreAlias?, onDismiss: () -> Unit, onTakeOut: (KeystoreAlias) -> Unit) {
    KitSheet("Keys in ${ks.fileName}", Tint.KEYSTORE, Icons.Rounded.Key, onDismiss) { close ->
        Group {
            row {
                LinkRow(Icons.Rounded.AddCircleOutline, Tint.KEYSTORE, "Make a new key", "Inside this file, beside the others", trailing = null) {
                    close { state.push(Screen.KeystoreCreate(ks.projectId, ks.repo, addTo = ks.id)) }
                }
            }
            row {
                LinkRow(Icons.AutoMirrored.Rounded.CompareArrows, Tint.KEYSTORE, "Bring in from a copy", "Compare with the file on your computer") {
                    close { state.push(Screen.KeystoreMerge(ks.id)) }
                }
            }
            if (chosen != null && ks.aliases.size > 1) row {
                LinkRow(Icons.Rounded.RemoveCircleOutline, Tint.KEYSTORE, "Take out ${chosen.alias}", "Removes it from this file", danger = true) {
                    close { onTakeOut(chosen) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        SoftNote("After a change, save the file again so the copy on your computer matches.", Tint.KEYSTORE, Icons.Rounded.Save)
        Spacer(Modifier.height(8.dp))
    }
}

/** A short line about one key: its type, the start of its SHA-1 and when it runs out. */
private fun KeystoreAlias.line(): String {
    val c = cert ?: return if (isKey) "Key" else "Certificate"
    return listOf(c.publicKey, c.sha1.take(11) + "…", "until " + formatDate(c.notAfter)).joinToString(" · ")
}

private fun MergeChoice.label(match: KeyMatch) = when (this) {
    MergeChoice.KEEP_MINE -> if (match == KeyMatch.CLASH) "Keep mine" else "Keep"
    MergeChoice.TAKE_THEIRS -> if (match == KeyMatch.CLASH) "Use the file's" else "Add"
    MergeChoice.KEEP_BOTH -> "Keep both"
    MergeChoice.LEAVE_OUT -> if (match == KeyMatch.ONLY_HERE) "Take out" else "Leave out"
}

/**
 * Brings keys into a saved keystore from another copy of its file, say one that got a new key with
 * keytool on a computer. Both copies are lined up key by key; new keys are added, the vault's own
 * are kept, and a name used for two different keys is shown so the user picks.
 */
@Composable
fun KeystoreMergeScreen(state: AppState, id: String) {
    val all by state.vault.keystores.collectAsState()
    val ks = all.firstOrNull { it.id == id }
    if (ks == null) { LaunchedEffect(Unit) { state.popIf(Screen.KeystoreMerge(id)) }; return }
    var picked by remember { mutableStateOf<PickedFile?>(null) }
    var password by remember { mutableStateOf(ks.storePassword) }
    val keyPasswords = remember { mutableStateMapOf<String, String>() }
    var read by remember { mutableStateOf<KeystoreRead?>(null) }
    var opening by remember { mutableStateOf(false) }
    val busy = opening || state.isRunning("keystore-merge:${ks.id}")
    var failed by remember { mutableStateOf(false) }
    val choices = remember { mutableStateMapOf<String, MergeChoice>() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun open(file: PickedFile) {
        opening = true; failed = false
        scope.launch {
            val r = withContext(Dispatchers.Default) { KeystoreReader.read(file.bytes, password, keyPasswords.toMap()) }
            read = r; opening = false
            if (r is KeystoreRead.Opened && r.needKeyPassword.isEmpty()) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    fun take(file: PickedFile) {
        picked = file; read = null; choices.clear(); keyPasswords.clear()
        // Most copies share the store password: try the vault's at once.
        if (password.isNotEmpty()) open(file)
    }
    LaunchedEffect(Unit) { state.takeRestoredFile()?.let(::take) }

    val opened = (read as? KeystoreRead.Opened)?.takeIf { it.needKeyPassword.isEmpty() }
    val rows = remember(opened, ks.aliases) { opened?.let { compareKeys(ks.aliases, it.aliases) } ?: emptyList() }
    fun choiceOf(r: KeyCompare) = choices[r.name] ?: defaultChoice(r.match)
    val changes = rows.count { r -> r.match != KeyMatch.SAME && r.match != KeyMatch.RENAMED && choiceOf(r) != MergeChoice.KEEP_MINE }

    fun apply() {
        val o = opened ?: return
        val file = picked ?: return
        failed = false
        val me = state.top
        val plan = mergePlan(rows, rows.associate { it.name to choiceOf(it) })
        val there = KeystoreSource(file.bytes, password, keyPasswords.toMap())
        state.run("keystore-merge:${ks.id}") {
            val updated = rebuildKeystore(ks, listOf(ks.source(), there), listOf(ks.aliases, o.aliases), plan, emptyList())
            if (updated == null || plan.isEmpty()) { failed = true; state.say(state.appScope, "Couldn't bring the keys into ${ks.name}"); return@run }
            state.vault.saveKeystore(updated)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (state.top == me) state.pop()
            state.say(state.appScope, "Updated ${ks.name} · save the file to your computer too")
        }
    }

    Page(bottomBar = if (opened != null && changes > 0) ({
        MainButton(if (busy) "Updating…" else if (changes == 1) "Make 1 change" else "Make $changes changes", Modifier.fillMaxWidth(), enabled = !busy) { apply() }
    }) else null) {
        TopBar({ state.pop() })
        DetailHeader("Bring in keys", ks.name, "Into ${ks.fileName}", Tint.KEYSTORE) {
            HeaderTile(state, ks.iconId, ks.name, Tint.KEYSTORE, Icons.Rounded.VerifiedUser)
        }

        StepLabel(1, "The other copy", done = picked != null)
        val file = picked
        if (file == null) {
            QuickActions(Tint.KEYSTORE, listOf(
                QuickAction(Icons.Rounded.FolderOpen, "Choose file", "The .jks or .p12 from your computer", Icons.Rounded.ChevronRight) { state.platform.pickFile { f -> if (f != null) take(f) } },
            ))
        } else {
            Group { row { LinkRow(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, file.name, "${(file.bytes.size + 1023) / 1024} KB · tap to choose another", onClick = { state.platform.pickFile { f -> if (f != null) take(f) } }) } }
        }

        val r = read
        if (file != null && opened == null) {
            StepLabel(2, "Unlock it", done = false)
            Group {
                row {
                    FormSecret(
                        Icons.Rounded.Lock, Tint.KEYSTORE, "Its store password", password, { password = it; if (read is KeystoreRead.WrongPassword) read = null },
                        error = if (r is KeystoreRead.WrongPassword) "That password doesn't open this copy" else null,
                        imeAction = ImeAction.Done, onDone = { open(file) },
                    )
                }
                (r as? KeystoreRead.Opened)?.needKeyPassword?.forEach { a ->
                    row { FormSecret(Icons.Rounded.Key, Tint.KEYSTORE, "Key password for $a", keyPasswords[a] ?: "", { keyPasswords[a] = it }, imeAction = ImeAction.Done, onDone = { open(file) }) }
                }
            }
            if (r is KeystoreRead.Unreadable) SoftNote(r.message, Tint.DANGER, Icons.Rounded.ErrorOutline)
            MainButton(if (busy) "Opening…" else "Open", FormPadding.sinkAway().fillMaxWidth().padding(top = 8.dp), enabled = !busy && password.isNotEmpty()) { open(file) }
        }

        if (opened != null) {
            StepLabel(2, "Compare", done = true)
            if (changes == 0 && rows.all { it.match == KeyMatch.SAME || it.match == KeyMatch.RENAMED }) {
                SoftNote("Both copies hold the same keys. Nothing to bring in.", Tint.KEYSTORE, Icons.Rounded.CheckCircle)
            }
            Group {
                rows.forEach { k ->
                    row {
                        val shown = k.here ?: k.there!!
                        val (icon, tint, what) = when (k.match) {
                            KeyMatch.SAME -> Triple(Icons.Rounded.CheckCircle, Tint.NEUTRAL, "In both · " + shown.line())
                            KeyMatch.RENAMED -> Triple(Icons.Rounded.CheckCircle, Tint.NEUTRAL, "In both, named ${k.there?.alias} in the file")
                            KeyMatch.ONLY_HERE -> Triple(Icons.Rounded.Key, Tint.KEYSTORE, "Only here · " + shown.line())
                            KeyMatch.ONLY_THERE -> Triple(Icons.Rounded.AddCircleOutline, Tint.API, "New in the file · " + shown.line())
                            KeyMatch.CLASH -> Triple(Icons.Rounded.WarningAmber, Tint.DANGER, "Two different keys share this name")
                        }
                        Column {
                            LinkRow(icon, tint, k.name, what)
                            if (k.match == KeyMatch.CLASH) {
                                Text(
                                    "Here: ${k.here?.line()}\nIn the file: ${k.there?.line()}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 62.dp, end = 16.dp, bottom = 6.dp),
                                )
                            }
                            val options = choicesFor(k.match)
                            if (options.isNotEmpty()) {
                                ChipRow(Modifier.padding(start = 62.dp, end = 16.dp, bottom = 12.dp)) {
                                    options.forEach { o -> Chip(o.label(k.match), selected = choiceOf(k) == o, onClick = { choices[k.name] = o }) }
                                }
                            }
                        }
                    }
                }
            }
            if (rows.any { it.match == KeyMatch.CLASH && choiceOf(it) == MergeChoice.TAKE_THEIRS }) {
                SoftNote("Using the file's key replaces the one here. Apps signed with the old key can't be updated with the new one.", Tint.DANGER, Icons.Rounded.WarningAmber)
            }
            if (rows.any { it.match == KeyMatch.ONLY_HERE && choiceOf(it) == MergeChoice.LEAVE_OUT }) {
                SoftNote("A key taken out is gone from this file. Save the file first if you might need it.", Tint.DANGER, Icons.Rounded.DeleteOutline)
            }
            if (failed) SoftNote("Couldn't update it: a key didn't open or didn't match afterwards. Nothing was changed.", Tint.DANGER, Icons.Rounded.ErrorOutline)
        }
        Spacer(Modifier.height(24.dp))
    }
}
