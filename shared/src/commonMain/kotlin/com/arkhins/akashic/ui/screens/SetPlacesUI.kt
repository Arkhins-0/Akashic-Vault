package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.cardColor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.Inspect
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile

/**
 * The environments of a Vercel project or a repo's GitHub Actions, as chips: each is its own set,
 * so Production and Preview never mix. The last chip adds another environment.
 */
@Composable
fun PlaceSwitcher(state: AppState, set: EnvFile, all: List<EnvFile>, tint: Tint) {
    val service = set.serviceKind
    val siblings = SetPlaces.siblings(set, all)
    var adding by remember(set.id) { mutableStateOf(false) }
    // Most repos keep everything at the repository level: with no environment saved there is nothing to switch between.
    if (service == Service.GITHUB && siblings.size < 2) return
    Section(if (service == Service.GITHUB) "Repository and environments" else "Environments")
    ChipRow(FormPadding) {
        siblings.forEach { s ->
            Chip(
                "${SetPlaces.label(service, s.environment)} · ${s.entries.size}", tint, selected = s.id == set.id,
                onClick = { if (s.id != set.id) { state.pop(); state.push(Screen.EnvView(s.id)) } },
            )
        }
        Chip("+", onClick = { adding = true })
    }
    if (adding) AddPlaceSheet(state, set, siblings) { adding = false }
}

/** Pick a new environment for the same Vercel project or repo, and what it starts with. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPlaceSheet(state: AppState, set: EnvFile, siblings: List<EnvFile>, onDismiss: () -> Unit) {
    val service = set.serviceKind
    val missing = remember(siblings) { SetPlaces.missing(service, siblings) }
    var environment by remember { mutableStateOf(missing.firstOrNull() ?: "") }
    var custom by remember { mutableStateOf("") }
    /** 0 = empty, 1 = the same names with empty values, 2 = a copy of this one's values. */
    var start by remember { mutableStateOf(1) }
    val scope = rememberCoroutineScope()
    val here = SetPlaces.label(service, set.environment)
    val chosen = (if (custom.isNotBlank()) {
        if (service == Service.VERCEL) "preview:${custom.trim()}" else custom.trim()
    } else environment).trim()
    val taken = siblings.any { it.environment.equals(chosen, true) }

    KitSheet("Add an environment", tint = service.tint, icon = Icons.Rounded.Add, onDismiss = onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (missing.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    missing.forEach { e ->
                        Chip(SetPlaces.label(service, e), selected = custom.isBlank() && environment == e, onClick = { environment = e; custom = "" })
                    }
                }
            }
            VaultTextField(
                custom, { custom = it },
                if (service == Service.VERCEL) "Or preview for one git branch" else "Or another GitHub environment",
                supporting = null,
                error = if (taken) "${set.project} already has ${SetPlaces.label(service, chosen)}" else null,
            )
            Text("Start with", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
            ChoiceRow("The same names", "Every name from $here, values left empty to fill in", start == 1, service.tint, icon = Icons.Rounded.Edit) { start = 1 }
            ChoiceRow("A copy of $here", "Names and values, to change the ones that differ", start == 2, service.tint, icon = Icons.Rounded.CopyAll) { start = 2 }
            ChoiceRow("Nothing", "Add the values yourself", start == 0, service.tint, icon = Icons.Rounded.NoteAdd) { start = 0 }
            Spacer(Modifier.height(4.dp))
            MainButton("Add ${SetPlaces.label(service, chosen.ifBlank { "…" })}", Modifier.fillMaxWidth(), enabled = chosen.isNotBlank() && !taken) {
                close {
                    if (start == 0) {
                        state.push(Screen.EnvEdit(null, set.kind, set.projectId, set.repo, set.project, set.service, chosen))
                    } else {
                        val entries = set.entries.map { e ->
                            e.copy(
                                value = if (start == 2 || !e.secret) e.value else "",
                                targets = SetPlaces.targetsFor(set.copy(environment = chosen), e.secret),
                            )
                        }
                        val made = state.vault.saveEnv(set.copy(id = "", environment = chosen, entries = entries, createdAt = 0, updatedAt = 0, synced = null, seen = null, changedAt = emptyMap()))
                        state.pop()
                        state.push(Screen.EnvView(made.id))
                        state.say(scope, "Added ${SetPlaces.label(service, chosen)}")
                    }
                }
            }
        }
    }
}

/**
 * Add one value, or change or delete one, right from a set's page. For Vercel and GitHub it can
 * go into the other environments too, each keeping its own copy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntrySheet(
    state: AppState, set: EnvFile, all: List<EnvFile>, entry: EnvEntry?, secret: Boolean,
    /** Called when the value saved is a different keystore file: its name and the sets it went into. */
    onKeystoreChanged: (String, List<String>) -> Unit = { _, _ -> },
    /** Several KEY=value lines were pasted into the name: hand them to the paste sheet. */
    onPasteMany: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val service = set.serviceKind
    val others = SetPlaces.siblings(set, all).filter { it.id != set.id }
    var key by remember { mutableStateOf(entry?.key ?: "") }
    // A value saved before pastes were tidied opens tidied; saving keeps it that way.
    var value by remember { mutableStateOf(entry?.value?.let { com.arkhins.akashic.dev.tidyPasted(it) } ?: "") }
    var isSecret by remember { mutableStateOf(entry?.secret ?: secret) }
    /** Other environments to put it in too; when changing a value, those that have it start ticked. */
    val alsoIn = remember { mutableStateListOf<String>().apply { if (entry != null) addAll(others.filter { o -> o.entries.any { it.key == entry.key } }.map { it.id }) } }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val name = key.trim()
    val badName = name.isNotEmpty() && !Regex("^[A-Za-z_][A-Za-z0-9_.\\-]*$").matches(name)
    val clash = entry?.key != name && set.entries.any { it.key == name }
    val kindWord = if (service == Service.GITHUB) (if (isSecret) "secret" else "variable") else "value"
    // The same name with another value elsewhere, or this value under another name: said before it is saved.
    val meets = rememberClashes(state, if (name.isEmpty() || badName) emptyList() else listOf(EnvEntry(name, value, secret = isSecret)), set)

    fun write(target: EnvFile, remove: Boolean) {
        val now = state.vault.envFiles.value.firstOrNull { it.id == target.id } ?: target
        val entries = if (remove) now.entries.filter { it.key != entry?.key }
        else SetPlaces.put(
            now.entries,
            EnvEntry(key = name, value = value, comment = now.entries.firstOrNull { it.key == (entry?.key ?: name) }?.comment ?: "", secret = isSecret, targets = SetPlaces.targetsFor(now, isSecret),
                local = now.entries.firstOrNull { it.key == (entry?.key ?: name) }?.local ?: false,
                only = now.entries.firstOrNull { it.key == (entry?.key ?: name) }?.only ?: ""),
            entry?.key,
        )
        state.vault.saveEnv(now.copy(entries = entries))
    }

    // Secrets open behind dots, like on the page; a new one is typed in the open.
    var shown by remember { mutableStateOf(entry == null || !isSecret) }
    val here = SetPlaces.label(service, set.environment).ifBlank { set.environment }
    val where = listOf(here, set.project).filter { it.isNotBlank() }.joinToString(" · ")
    val nameError = when { badName -> "Letters, digits and _ only, not starting with a digit"; clash -> "$name is already here: change that one instead"; else -> null }
    KitSheet(
        if (entry == null) "Add a $kindWord" else "Change $kindWord", tint = service.tint, icon = if (entry == null) Icons.Rounded.Add else Icons.Rounded.Edit,
        onDismiss = onDismiss, subtitle = where,
        actions = {
            if (entry != null) {
                ToolbarAction(Icons.Rounded.ContentCopy, "Copy the value") { state.copy(scope, name.ifBlank { "Value" }, value) }
                ToolbarAction(Icons.Rounded.DeleteOutline, "Delete $kindWord", danger = true) { confirmDelete = true }
            }
        },
    ) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Adding never asks which kind: each section's own plus already says it. Only a GitHub
            // value being changed can still be moved between secrets and variables.
            if (service == Service.GITHUB && entry != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Secret", selected = isSecret, onClick = { isSecret = true })
                    Chip("Variable", selected = !isSecret, onClick = { isSecret = false })
                }
            }
            // One card, like the row on the set's page: the name in the set's colour over its value.
            val c = MaterialTheme.colorScheme
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cardColor())) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
                    Text("Name", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    BareField(
                        key, { typed ->
                            val file = com.arkhins.akashic.dev.Pasted.whole(service, isSecret, typed)?.entries
                            val found = file ?: splitPasted(typed)
                            when {
                                found == null -> key = typed.trim().replace(' ', '_')
                                found.size == 1 -> { key = found[0].key; value = found[0].value }
                                else -> close { onPasteMany(typed) }
                            }
                        }, "NAME",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace), color = if (nameError != null) Tint.DANGER.ink else service.tint.ink,
                        capitalization = KeyboardCapitalization.Characters,
                    )
                }
                Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(c.outlineVariant))
                Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Value", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                        // Numbered lines, about 13 in sight; a longer value scrolls inside.
                        Box(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) { BareField(
                            value, { typed ->
                                // A whole file pasted before any name: a google-services.json becomes its values, a key file gets its name.
                                val file = if (key.isBlank() && typed.length > 40) com.arkhins.akashic.dev.Pasted.whole(service, isSecret, typed)?.entries else null
                                when {
                                    file == null -> value = if (typed.length - value.length > 20) com.arkhins.akashic.dev.tidyPasted(typed) else typed
                                    file.size == 1 -> { key = file[0].key; value = file[0].value; isSecret = file[0].secret }
                                    else -> close { onPasteMany(typed) }
                                }
                            }, "Value",
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            singleLine = !shown, maxLines = 10, numbered = true,
                            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                        ) }
                    }
                    IconButton({ shown = !shown }) {
                        Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show", Modifier.size(20.dp), tint = c.onSurfaceVariant)
                    }
                }
            }
            val lines = value.count { it == '\n' }.takeIf { it > 0 }?.let { "${it + 1} lines" }
            (nameError ?: lines)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = if (nameError != null) Tint.DANGER.ink else c.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp))
            }
            ClashNotes(meets) { value = it.value }
            if (others.isNotEmpty()) {
                // Where it's saved: this environment always, the others when ticked.
                Text("Environments", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EnvChip(here.ifBlank { "This one" }, service.tint, on = true, fixed = true) {}
                    others.forEach { o ->
                        val on = o.id in alsoIn
                        EnvChip(SetPlaces.label(service, o.environment).ifBlank { o.environment }, service.tint, on) { if (on) alsoIn.remove(o.id) else alsoIn.add(o.id) }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            val n = 1 + alsoIn.size
            MainButton(
                when { entry == null && n == 1 -> "Add $kindWord"; entry == null -> "Add to $n environments"; n == 1 -> "Save"; else -> "Save in $n environments" },
                Modifier.fillMaxWidth(), enabled = name.isNotEmpty() && !badName && !clash,
            ) {
                close {
                    write(set, remove = false)
                    others.filter { it.id in alsoIn }.forEach { write(it, remove = false) }
                    state.say(scope, if (n == 1) "Saved $name" else "Saved $name in $n environments")
                    val newKeystore = value != entry?.value && Inspect.value(value)?.kind?.startsWith("Keystore file") == true
                    if (newKeystore) onKeystoreChanged(name, listOf(set.id) + alsoIn)
                }
            }
        }
    }

    if (confirmDelete && entry != null) {
        val where = listOf(set) + others.filter { it.id in alsoIn }
        ConfirmDelete(
            "Delete ${entry.key}?",
            "It's removed from " + where.joinToString(", ") { SetPlaces.label(service, it.environment).ifBlank { it.project } } + " here. ${set.project} on ${service.label} isn't changed until you push or update it there.",
            onCancel = { confirmDelete = false },
        ) {
            where.forEach { write(it, remove = true) }
            confirmDelete = false
            onDismiss()
            state.say(scope, "Deleted ${entry.key}")
        }
    }
}

/** An environment to save a value in: ticked and tinted when on. [fixed] is the one it's opened from, always on. */
@Composable
private fun EnvChip(label: String, tint: Tint, on: Boolean, fixed: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) tint.soft else cardColor())
            .then(if (on) Modifier else Modifier.border(1.dp, c.outlineVariant, RoundedCornerShape(50)))
            .then(if (fixed) Modifier else Modifier.clickable(onClick = onClick))
            .padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(18.dp), tint = if (on) tint.ink else c.outline)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) tint.ink else c.onSurface)
    }
}

/**
 * Paste KEY=value lines (a .env, a GitHub export) into a set at once. A name already there gets
 * the new value; the rest are added. They can go into other environments too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PasteSheet(
    state: AppState, set: EnvFile, all: List<EnvFile>, secret: Boolean,
    onKeystoreChanged: (String, List<String>) -> Unit = { _, _ -> },
    initialText: String = "",
    onDismiss: () -> Unit,
) {
    val service = set.serviceKind
    val others = SetPlaces.siblings(set, all).filter { it.id != set.id }
    var text by remember { mutableStateOf(initialText) }
    val alsoIn = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val parsed = remember(text) { com.arkhins.akashic.dev.Pasted.read(service, secret, text) }
    val found = parsed.entries.filter { it.key.isNotBlank() }
    val firebase = service == Service.FIREBASE
    val plan = remember(found, set.entries) { pastePlan(set.entries, found) }
    val meets = rememberClashes(state, found, set)
    // A Firebase set is an app of the project or its Server keys, not an environment.
    val here = if (firebase) com.arkhins.akashic.dev.firebaseAppLabel(set.environment) else SetPlaces.label(service, set.environment).ifBlank { set.environment }
    // A google-services.json is an Android app's file and a GoogleService-Info.plist an iOS app's:
    // it goes in that one set only, never in web, admin or the other platform.
    val wholeFile = parsed.source?.takeIf { firebase }
    val fileFor = wholeFile?.let { if (com.arkhins.akashic.dev.FirebaseConfig.isInfoPlist(it)) "ios" else "android" }
    val wrongPlace = fileFor != null && set.environment.lowercase() in (setOf("android", "ios", "web", "admin") - fileFor)
    /** The file itself is new to the set, even when every value in it is already here. */
    val keepsFile = wholeFile != null && !wrongPlace && wholeFile.trim() != set.source.trim()
    val kindWord = when (service) {
        Service.GITHUB -> if (secret) "secrets" else "variables"
        Service.VERCEL -> if (secret) "variables" else "project settings"
        else -> "values"
    }

    KitSheet("Paste $kindWord", tint = service.tint, icon = Icons.Rounded.NoteAdd, onDismiss = onDismiss, subtitle = listOf(here, set.project).filter { it.isNotBlank() }.joinToString(" · ")) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VaultTextField(
                text, { text = it }, if (!firebase) "KEY=value lines" else when (set.environment) { "ios" -> "GoogleService-Info.plist or KEY=value"; "android" -> "google-services.json or KEY=value"; "admin" -> "Service account JSON or KEY=value"; else -> "firebaseConfig or KEY=value" }, singleLine = false, minLines = 6, imeAction = ImeAction.Default,
                supporting = when {
                    text.isBlank() -> null
                    found.isEmpty() -> "Nothing found"
                    else -> "${found.size} found" + (if (parsed.skipped.isNotEmpty()) " · skipped line ${parsed.skipped.joinToString(", ")}" else "")
                },
            )
            // Name by name: what's new, what changes to what, what the vault keeps under another name, what stays.
            PastePreview(plan, meets.filter { !it.otherValue })
            ClashNotes(meets.filter { it.otherValue })
            if (wrongPlace) com.arkhins.akashic.ui.components.SoftNote(
                if (fileFor == "ios") "A GoogleService-Info.plist is for an iOS app only. Paste it in the iOS config" else "A google-services.json is for an Android app only. Paste it in the Android config",
                com.arkhins.akashic.ui.components.Tint.DANGER, Icons.Rounded.ErrorOutline,
            )
            // A platform's file stays in its own set, so no other environment is offered for it. Firebase has
            // no environments at all: its sets are different apps and the project's own keys, so nothing is offered there.
            if (others.isNotEmpty() && wholeFile == null && !firebase) {
                Text("Environments", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EnvChip(here.ifBlank { "This one" }, service.tint, on = true, fixed = true) {}
                    others.forEach { o ->
                        val on = o.id in alsoIn
                        EnvChip(SetPlaces.label(service, o.environment).ifBlank { o.environment }, service.tint, on) { if (on) alsoIn.remove(o.id) else alsoIn.add(o.id) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            val also = if (wholeFile == null && !firebase) alsoIn.toList() else emptyList()
            val n = 1 + also.size
            val label = when {
                found.isEmpty() -> "Add $kindWord"
                wrongPlace -> "Not for this config"
                n > 1 -> "Save ${found.size} in $n environments"
                plan.writes == 0 && keepsFile -> "Keep the file"
                plan.writes == 0 -> "Nothing to change"
                plan.changed.isEmpty() -> "Add ${plan.added.size} $kindWord"
                plan.added.isEmpty() -> "Replace ${plan.changed.size}"
                else -> "Add ${plan.added.size} · replace ${plan.changed.size}"
            }
            MainButton(label, Modifier.fillMaxWidth(), enabled = found.isNotEmpty() && !wrongPlace && (plan.writes > 0 || n > 1 || keepsFile)) {
                close {
                    val ids = listOf(set.id) + also
                    var changedKeystores = emptyList<String>()
                    ids.forEach { sid ->
                        val now = state.vault.envFiles.value.firstOrNull { it.id == sid } ?: return@forEach
                        if (sid == set.id) changedKeystores = found.filter { f ->
                            now.entries.firstOrNull { it.key == f.key }?.value != f.value &&
                                Inspect.value(f.value)?.kind?.startsWith("Keystore file") == true
                        }.map { it.key }
                        val merged = found.fold(now.entries) { acc, f ->
                            SetPlaces.put(acc, f.copy(targets = SetPlaces.targetsFor(now, f.secret), comment = f.comment.ifEmpty { acc.firstOrNull { it.key == f.key }?.comment ?: "" }))
                        }
                        // A google-services.json is kept whole beside its values: it holds every app and OAuth client.
                        state.vault.saveEnv(now.copy(entries = merged, source = parsed.source?.takeIf { firebase } ?: now.source))
                    }
                    state.say(scope, (if (ids.size > 1) "Saved ${found.size} $kindWord in ${ids.size} environments" else listOfNotNull(
                        plan.added.size.takeIf { it > 0 }?.let { "Added $it" }, plan.changed.size.takeIf { it > 0 }?.let { "replaced $it" },
                    ).joinToString(", ").replaceFirstChar { it.uppercase() }).ifBlank { "Kept the file" })
                    // A keystore changed without its password and alias in the same paste: offer to update them.
                    changedKeystores.firstOrNull()?.let { k ->
                        val sec = com.arkhins.akashic.dev.KeystoreSecrets.find(set.entries.filter { it.key != k } + found).firstOrNull { it.fileKey == k }
                        val pastedCompanions = sec?.let { com.arkhins.akashic.dev.KeystoreSecrets.companions(it) }.orEmpty().any { c -> found.any { it.key == c } }
                        if (!pastedCompanions) onKeystoreChanged(k, ids)
                    }
                }
            }
        }
    }
}
