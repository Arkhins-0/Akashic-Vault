package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import com.arkhins.akashic.ui.components.growIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.rounded.CheckCircle
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.cardColor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.EnvParser
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.SectionAction
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.key
import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.vault.EnvEntry

/** One name and value being edited. */
class KeyValue(key: String = "", value: String = "") {
    var key by mutableStateOf(key)
    var value by mutableStateOf(value)
}

/** Rows that start from saved entries, with one empty row to type into when there are none. */
fun keyValueRows(entries: List<EnvEntry>): List<KeyValue> =
    entries.map { KeyValue(it.key, it.value) }.ifEmpty { listOf(KeyValue()) }

/** The filled rows as entries. A name used twice keeps its last value. */
fun SnapshotStateList<KeyValue>.toEntries(secret: Boolean): List<EnvEntry> =
    filter { it.key.isNotBlank() }
        .associateBy { it.key.trim() }
        .map { (k, row) -> EnvEntry(k, row.value, secret = secret) }

/** Adds pasted entries: a name already there takes the new value, and empty rows make way. */
fun SnapshotStateList<KeyValue>.mergeEntries(found: List<EnvEntry>) {
    removeAll { it.key.isBlank() && it.value.isBlank() }
    found.forEach { e ->
        val row = firstOrNull { it.key.trim() == e.key }
        if (row != null) row.value = e.value else add(KeyValue(e.key, e.value))
    }
    if (isEmpty()) add(KeyValue())
}

/**
 * A card of values being edited, looking like the card they are read on: each is a name over its
 * value, typed straight onto the card. The card ends in buttons to add one, paste many
 * (KEY=value lines, or a file the service hands out) or open a file.
 * Sits outside the form's side padding, like the [Group]s on the view pages.
 */
@Composable
fun KeyValueSection(
    title: String,
    rows: SnapshotStateList<KeyValue>,
    secret: Boolean,
    addLabel: String,
    /** Names usually found here, offered as empty rows. */
    template: List<String> = emptyList(),
    pasteLabel: String = "KEY=value lines",
    /** Reads pasted or opened text into values; KEY=value lines unless a service knows its own formats. */
    parse: (String) -> List<EnvEntry> = { EnvParser.parse(it).entries },
    /** Opens a file and passes its text on, when this section can read one. */
    openFile: (((String) -> Unit) -> Unit)? = null,
    tint: Tint = Tint.API,
    /** Takes what was found when some of it may belong to another part of the set (a secret pasted among plain values). By default it all lands here. */
    onAdd: ((List<EnvEntry>) -> Unit)? = null,
    /** A whole file pasted where a name or value goes (google-services.json, a service account key), or null. */
    whole: (String) -> List<EnvEntry>? = { null },
) {
    var paste by remember { mutableStateOf("") }
    var showPaste by remember { mutableStateOf(false) }
    val found = remember(paste) { if (paste.isBlank()) emptyList() else parse(paste) }
    val filled = rows.count { it.key.isNotBlank() }
    val missing = template.filter { t -> rows.none { it.key.trim() == t } }
    /** What the last paste or file did, said under the title for a moment. */
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) { if (note != null) { kotlinx.coroutines.delay(5_000); note = null } }
    /** The row just added with the plus: it gets the cursor. */
    var fresh by remember { mutableStateOf<KeyValue?>(null) }
    val add: (List<EnvEntry>) -> Unit = { found ->
        val changed = found.count { f -> rows.any { it.key.trim() == f.key } }
        (onAdd ?: { rows.mergeEntries(it) })(found)
        note = when {
            found.isEmpty() -> "Nothing found"
            changed == 0 -> if (found.size == 1) "Added 1 value" else "Added ${found.size} values"
            changed == found.size -> if (changed == 1) "Changed 1 value" else "Changed $changed values"
            else -> "Added ${found.size - changed} · changed $changed"
        }
    }

    // Adding, pasting and opening a file are icons beside the title, not rows of words. Each acts
    // right here, under the title, so a long list never hides what it did.
    Section(title) {
        if (missing.isNotEmpty()) SectionAction(Icons.Rounded.AutoAwesome, "Add the usual names", tint) {
            rows.removeAll { it.key.isBlank() && it.value.isBlank() }; missing.reversed().forEach { rows.add(0, KeyValue(it)) }
            note = if (missing.size == 1) "Added 1 name" else "Added ${missing.size} names"
        }
        if (openFile != null) SectionAction(Icons.Rounded.FolderOpen, "Open a file", tint) { openFile { text -> add(parse(text)) } }
        SectionAction(if (showPaste) Icons.Rounded.Close else Icons.Rounded.ContentPaste, if (showPaste) "Close paste" else "Paste several", tint) { showPaste = !showPaste }
        SectionAction(Icons.Rounded.Add, addLabel, tint) {
            val blank = rows.firstOrNull { it.key.isBlank() && it.value.isBlank() }
            val kv = blank ?: KeyValue().also { rows.add(0, it) }
            if (blank != null && rows.indexOf(blank) != 0) { rows.remove(blank); rows.add(0, blank) }
            fresh = kv
        }
    }
    note?.let { SoftNote(it, tint, Icons.Rounded.CheckCircle, Modifier.padding(bottom = 4.dp)) }
    if (showPaste) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VaultTextField(
                paste, { paste = it }, pasteLabel,
                singleLine = false, minLines = 4, imeAction = ImeAction.Default, inCard = true,
                supporting = when {
                    paste.isBlank() -> null
                    found.isEmpty() -> "Nothing found"
                    else -> "${found.size} found"
                },
            )
            val plan = remember(found, rows.toList().map { it.key to it.value }) {
                pastePlan(rows.filter { it.key.isNotBlank() }.map { EnvEntry(it.key.trim(), it.value) }, found)
            }
            PastePreview(plan)
            MainButton(
                when { found.isEmpty() || plan.writes == 0 -> "Add"; plan.changed.isEmpty() -> "Add ${plan.added.size}"; plan.added.isEmpty() -> "Replace ${plan.changed.size}"; else -> "Add ${plan.added.size} · replace ${plan.changed.size}" },
                Modifier.fillMaxWidth(), enabled = plan.writes > 0,
            ) {
                add(found); paste = ""; showPaste = false
            }
        }
    }
    Group {
        rows.forEach { kv ->
            row {
                key(kv) {
                    KeyValueRow(
                        kv, secret, tint, focus = kv === fresh, canRemove = rows.size > 1 || kv.key.isNotEmpty() || kv.value.isNotEmpty(), whole = whole,
                        // Several values pasted into one row, like on Vercel: the first fills this row, the rest become rows.
                        onSplit = { got ->
                            if (onAdd != null) {
                                // The set decides where each value goes; this row makes way.
                                kv.key = ""; kv.value = ""; onAdd(got)
                            } else {
                                kv.key = got.first().key; kv.value = got.first().value
                                if (got.size > 1) rows.mergeEntries(got.drop(1))
                            }
                        },
                    ) {
                        if (rows.size > 1) rows.remove(kv) else { kv.key = ""; kv.value = "" }
                    }
                }
            }
        }
    }
}

/** KEY=value lines pasted where a name goes, read as entries; null for an ordinary name. */
fun splitPasted(text: String): List<EnvEntry>? {
    if ('=' !in text && '\n' !in text) return null
    return EnvParser.parse(text).entries.filter { it.key.isNotBlank() }.ifEmpty { null }
}

@Composable
private fun KeyValueRow(row: KeyValue, secret: Boolean, tint: Tint, focus: Boolean = false, canRemove: Boolean, whole: (String) -> List<EnvEntry>?, onSplit: (List<EnvEntry>) -> Unit, onRemove: () -> Unit) {
    var shown by remember { mutableStateOf(!secret) }
    val c = MaterialTheme.colorScheme
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus) runCatching { nameFocus.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BareField(
                row.key,
                { typed -> (whole(typed) ?: splitPasted(typed)?.map { it.copy(secret = secret) })?.let(onSplit) ?: run { row.key = typed.replace("\n", "").replace(" ", "_") } },
                "NAME", style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace), color = tint.color,
                capitalization = KeyboardCapitalization.Characters, focusRequester = nameFocus,
            )
            Box(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) { BareField(
                row.value,
                { typed ->
                    // A whole file pasted before any name: it names itself, or becomes several values.
                    val file = if (row.key.isBlank() && typed.length > 40) whole(typed) else null
                    if (file != null) onSplit(file) else row.value = typed
                },
                "Value",
                // Shown values can span lines, like a JSON key or a PEM certificate; hidden ones stay one masked line.
                singleLine = !shown, numbered = true,
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            ) }
            row.value.count { it == '\n' }.takeIf { it > 0 }?.let { Text("${it + 1} lines", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
        }
        if (secret) {
            IconButton({ shown = !shown }) {
                Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show", Modifier.size(20.dp), tint = c.onSurfaceVariant)
            }
        }
        IconButton(onRemove, enabled = canRemove) {
            Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(20.dp), tint = if (canRemove) c.onSurfaceVariant else c.outlineVariant)
        }
    }
}
