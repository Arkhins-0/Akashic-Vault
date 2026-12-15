package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Clash
import com.arkhins.akashic.dev.Clashes
import com.arkhins.akashic.dev.Fill
import com.arkhins.akashic.dev.FillTarget
import com.arkhins.akashic.dev.MissingTarget
import com.arkhins.akashic.dev.OnlyHere
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.serviceLabel
import com.arkhins.akashic.dev.ValueLinks
import com.arkhins.akashic.dev.fullPlace
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.tintCard
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile

/*
 * The vault speaking up while a value goes in, not only later in the checkup: a name that holds
 * another value elsewhere, a value saved under another name, and empty names (GitHub and Vercel
 * hide their secrets, so they arrive as names) that a .env file already holds the values for.
 */

/** What [entries], about to go into [self], meet elsewhere in the vault. */
@Composable
fun rememberClashes(state: AppState, entries: List<EnvEntry>, self: EnvFile): List<Clash> {
    val sets by state.vault.envFiles.collectAsState()
    val index = remember(sets) { ValueLinks.index(sets) }
    // Working out what a long value is (a keystore as base64) is slow: once per value is enough.
    val known = remember { HashMap<String, String>() }
    return remember(entries, self.id, self.projectId, self.kind, self.project, self.environment, self.repo, sets) {
        Clashes.otherValues(entries, self, sets) + Clashes.otherNames(entries, self.id, index) { v ->
            known[v] ?: ValueLinks.canonical(v)?.first?.also { known[v] = it }
        }
    }
}

/**
 * [clashes] said in a few words: names that hold another value elsewhere (amber, since one of
 * them may be out of date), then values saved under another name (quiet, since that is often
 * meant). With [onUse] and a single other value, a chip takes that value over.
 */
@Composable
fun ClashNotes(clashes: List<Clash>, modifier: Modifier = Modifier, onUse: ((Clash) -> Unit)? = null) {
    if (clashes.isEmpty()) return
    val c = MaterialTheme.colorScheme

    @Composable
    fun Note(tint: Tint, icon: ImageVector, title: String, lines: List<String>, more: Int, action: (@Composable () -> Unit)? = null) {
        Row(Modifier.fillMaxWidth().tintCard(tint).padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null, Modifier.size(20.dp), tint = tint.ink)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface)
                lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                if (more > 0) Text("+$more more", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                if (action != null) { Spacer(Modifier.height(8.dp)); action() }
            }
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val values = clashes.filter { it.otherValue }
        val names = clashes.filter { !it.otherValue }
        if (values.isNotEmpty()) {
            val keys = values.map { it.key }.distinct()
            Note(
                Tint.API, Icons.Rounded.WarningAmber,
                if (keys.size == 1) "${keys[0]} has another value" else "${keys.size} names have another value elsewhere",
                values.take(3).map { if (keys.size == 1) "In ${it.where}" else "${it.key} · ${it.where}" }, values.size - 3,
                action = if (onUse != null && values.size == 1) ({ Chip("Use that value", Tint.API, onClick = { onUse(values[0]) }) }) else null,
            )
        }
        if (names.isNotEmpty()) {
            Note(
                Tint.NEUTRAL, Icons.Rounded.Link,
                if (names.size == 1) "Already saved as ${names[0].otherName}" else "${names.size} values are saved under another name",
                names.take(3).map { if (names.size == 1) "In ${it.where}" else "${it.key} is ${it.otherName} in ${it.where}" }, names.size - 3,
            )
        }
    }
}

private fun n(count: Int, word: String) = "$count " + if (count == 1) word else word + "s"

/**
 * On a set's page, or a whole place's: the offer to fill its empty names from values the vault
 * already holds under the same names, and (for one set) the empty names elsewhere that its own
 * values would fill. Shows nothing when there is nothing to fill.
 */
@Composable
fun VaultFillCard(state: AppState, sets: List<EnvFile>, tint: Tint) {
    val all by state.vault.envFiles.collectAsState()
    val mine = remember(sets, all) { Fill.targets(sets, all) }
    val gives = remember(sets, all) { if (sets.size == 1) Fill.fromSet(sets[0], all) else emptyList() }
    /** Which sheet is open: this place's own empty names (true) or the ones it fills elsewhere (false). */
    var open by remember { mutableStateOf<Boolean?>(null) }
    if (mine.isEmpty() && gives.isEmpty()) return
    Group {
        if (mine.isNotEmpty()) row {
            val count = mine.sumOf { it.rows.size }
            val from = mine.flatMap { t -> t.rows.map { it.options.first().from } }.distinct()
            LinkRow(
                Icons.Rounded.DoneAll, Tint.ENV, "Fill ${n(count, "empty value")}",
                "Your vault has ${if (count == 1) "it" else "them"} in " + from.first() + if (from.size > 1) " +${from.size - 1}" else "", value = "Fill",
            ) { open = true }
        }
        if (gives.isNotEmpty()) row {
            val count = gives.sumOf { it.rows.size }
            LinkRow(
                Icons.Rounded.Output, Tint.ENV, "Fills ${n(count, "empty name")} elsewhere",
                gives.take(2).joinToString(", ") { "${it.set.fullPlace()} (${it.rows.size})" } + if (gives.size > 2) " +${gives.size - 2}" else "", value = "Fill",
            ) { open = false }
        }
    }
    when (open) {
        true -> VaultFillSheet(state, mine, tint) { open = null }
        false -> VaultFillSheet(state, gives, tint) { open = null }
        null -> {}
    }
}

/**
 * Empty names and the value the vault holds for each, to tick and fill at once. A name ticked
 * from the start has one value that fits; where sources disagree, or the value is for another
 * environment, it waits for a choice.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultFillSheet(state: AppState, targets: List<FillTarget>, tint: Tint, onDismiss: () -> Unit) {
    // What is ticked, and the source each takes: "set id|name" to the option's place in its row.
    val picked = remember {
        mutableStateMapOf<String, Int>().apply { targets.forEach { t -> t.rows.forEach { r -> if (r.sure) put(t.set.id + "|" + r.key, 0) } } }
    }
    val scope = rememberCoroutineScope()
    val total = targets.sumOf { it.rows.size }
    val c = MaterialTheme.colorScheme
    KitSheet("Fill empty values", tint, Icons.Rounded.DoneAll, onDismiss) { close ->
        Text(
            "These names have no value here. Your vault holds one under the same name. Tick what to fill.",
            style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("All", selected = picked.size == total, onClick = { targets.forEach { t -> t.rows.forEach { r -> picked.getOrPut(t.set.id + "|" + r.key) { 0 } } } })
            Chip("None", selected = picked.isEmpty(), onClick = { picked.clear() })
        }
        targets.forEach { t ->
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(t.set.osIcon() ?: t.set.symbol(), null, Modifier.size(16.dp), tint = t.set.serviceKind.tint.ink)
                Spacer(Modifier.width(8.dp))
                Text(t.set.fullPlace(), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                t.rows.forEach { r ->
                    val id = t.set.id + "|" + r.key
                    val at = picked[id]
                    val option = r.options.getOrNull(at ?: 0) ?: r.options[0]
                    ChoiceRow(
                        r.key, "From ${option.from}" + if (option.fits) "" else " · ${option.caution}", at != null, tint,
                    ) { if (at != null) picked.remove(id) else picked[id] = 0 }
                    // Sources that hold different values: which one to take.
                    if (r.options.size > 1) FlowRow(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        r.options.forEachIndexed { i, o -> Chip(o.from, selected = at == i, onClick = { picked[id] = i }) }
                    }
                }
            }
        }
        val count = picked.size
        Spacer(Modifier.height(18.dp))
        MainButton(if (count == 0) "Tick what to fill" else "Fill ${n(count, "value")}", Modifier.fillMaxWidth(), enabled = count > 0) {
            targets.forEach { t ->
                val picks = t.rows.mapNotNull { r -> picked[t.set.id + "|" + r.key]?.let { r.options.getOrNull(it) }?.let { r.key to it.value } }.toMap()
                val now = state.vault.envFiles.value.firstOrNull { it.id == t.set.id }
                if (picks.isNotEmpty() && now != null) state.vault.saveEnv(Fill.apply(now, picks))
            }
            close { state.say(scope, "Filled ${n(count, "value")}") }
        }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Not now", style = MaterialTheme.typography.titleMedium) }
    }
}

/** "Vercel · Production", "GitHub Actions · Repository": a place said short, for a title. */
private fun EnvFile.shortPlace(): String = listOf(serviceLabel, scopeName()).filter { it.isNotBlank() }.joinToString(" · ")

/**
 * On a .env file's page: its values that no place of its app holds. On a Vercel set's page (and a
 * repo's Actions, when there is no hosting to ask on): the same, seen from there. It opens the
 * sheet that settles them, one by one: where each goes, or that it stays on this computer.
 */
@Composable
fun OnlyHereCard(state: AppState, set: EnvFile, /** Sets that have nothing to sync with (a deleted Vercel project's kept copy). */ skip: Set<String> = emptySet()) {
    val all by state.vault.envFiles.collectAsState()
    val file = set.serviceKind == Service.ENV
    val targets = remember(set, all, skip) { if (file) listOfNotNull(OnlyHere.forFile(set, all, skip)) else OnlyHere.forPlace(set, all, skip) }
    var open by remember(set.id) { mutableStateOf<String?>(null) }
    if (targets.isEmpty()) return
    Group {
        targets.forEach { t ->
            val count = t.rows.size
            val names = t.rows.take(3).joinToString(", ") { it.key } + if (count > 3) " +${count - 3}" else ""
            row {
                if (file) LinkRow(Icons.Rounded.CloudOff, Tint.API, "${n(count, "value")} without a place", names, value = "Review") { open = t.file.id }
                else LinkRow(Icons.Rounded.Computer, Tint.API, "${n(count, "value")} only in ${t.file.fullPlace()}", names, value = "Review") { open = t.file.id }
            }
        }
    }
    // Opened from a place's own page, that place is the first answer; from the file, the hosting is.
    targets.firstOrNull { it.file.id == open }?.let { t -> OnlyHereSheet(state, t, if (file) null else set.id) { open = null } }
}

/** A place said as short as the choice allows: "Vercel" when it is the only Vercel place offered, "Vercel · Preview" when there are two. */
private fun MissingTarget.chip(place: EnvFile): String =
    if (places.count { it.serviceKind == place.serviceKind } == 1) place.serviceLabel else place.shortPlace()

/** The place a value goes to when nothing says otherwise: the one asked for, else the hosting. A repo's Actions are never guessed. */
internal fun MissingTarget.firstChoice(prefer: String?): String? =
    places.firstOrNull { it.id == prefer }?.id ?: places.firstOrNull { it.serviceKind == Service.VERCEL }?.id

/**
 * The values of a .env file that have no home, each with its answer: the place it goes to (more
 * than one when it is shared), or this computer. Names that read as local settings start as
 * local; the rest start on the hosting. An answer taken off leaves that value for later.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WhereRows(target: MissingTarget, goes: SnapshotStateMap<String, Set<String>>, local: SnapshotStateMap<String, Boolean>, first: String?) {
    val c = MaterialTheme.colorScheme
    fun toPlace(key: String, id: String) {
        val now = goes[key].orEmpty()
        val next = if (id in now) now - id else now + id
        if (next.isEmpty()) goes.remove(key) else goes[key] = next
        local.remove(key)
    }
    fun toLocal(key: String) { if (local[key] == true) local.remove(key) else { local[key] = true; goes.remove(key) } }

    Text("${target.file.fullPlace()} has these, and no place of the app holds them. Say where each goes, or keep it here.", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        target.places.firstOrNull { it.id == first }?.let { p ->
            Chip("All to ${target.chip(p)}", selected = target.rows.all { goes[it.key] == setOf(p.id) }, onClick = { target.rows.forEach { goes[it.key] = setOf(p.id); local.remove(it.key) } })
        }
    }
    Spacer(Modifier.height(6.dp))
    target.rows.forEach { r ->
        val to = goes[r.key].orEmpty()
        val lead = target.places.firstOrNull { it.id in to }
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).tintCard(lead?.serviceKind?.tint ?: Tint.NEUTRAL).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.key, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                // A safe look at the value: its last characters only.
                Text(if (r.value.length <= 8) "••••" else "••••" + r.value.takeLast(4), style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = c.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                target.places.forEach { p -> Chip(target.chip(p), p.serviceKind.tint, selected = p.id in to, onClick = { toPlace(r.key, p.id) }) }
                Chip("Only here", selected = local[r.key] == true, onClick = { toLocal(r.key) })
            }
        }
    }
}

/** Nothing leaves the vault here: a value given a place waits in that place's set until the set is synced. */
@Composable
fun OnlyHereSheet(state: AppState, target: MissingTarget, prefer: String? = null, onDismiss: () -> Unit) {
    val first = remember(target.file.id, prefer) { target.firstChoice(prefer) }
    val goes = remember { mutableStateMapOf<String, Set<String>>().apply { if (first != null) target.rows.forEach { if (!it.local) put(it.key, setOf(first)) } } }
    val local = remember { mutableStateMapOf<String, Boolean>().apply { target.rows.forEach { if (it.local) put(it.key, true) } } }
    val scope = rememberCoroutineScope()
    KitSheet("Where do these go?", Tint.API, Icons.Rounded.CloudOff, onDismiss) { close ->
        WhereRows(target, goes, local, first)
        val adds = target.rows.filter { !goes[it.key].isNullOrEmpty() }
        val locals = target.rows.filter { local[it.key] == true }
        val used = target.places.filter { p -> adds.any { p.id in goes[it.key].orEmpty() } }
        if (adds.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            SoftNote("Nothing is sent yet. ${if (adds.size == 1) "It waits" else "They wait"} in ${used.joinToString(" and ") { it.shortPlace() }} until you sync ${if (used.size == 1) "it" else "them"}.", Tint.NEUTRAL, Icons.Rounded.Info)
        }
        Spacer(Modifier.height(18.dp))
        val label = listOfNotNull(
            if (adds.isNotEmpty()) "Add ${adds.size}" else null,
            if (locals.isNotEmpty()) "keep ${locals.size} here".let { if (adds.isEmpty()) it.replaceFirstChar { ch -> ch.uppercase() } else it } else null,
        ).joinToString(" · ")
        MainButton(label.ifEmpty { "Choose for each" }, Modifier.fillMaxWidth(), enabled = adds.isNotEmpty() || locals.isNotEmpty()) {
            used.forEach { p ->
                val rows = adds.filter { p.id in goes[it.key].orEmpty() }
                state.vault.envFiles.value.firstOrNull { it.id == p.id }?.let { now -> state.vault.saveEnv(OnlyHere.add(now, rows)) }
            }
            state.vault.envFiles.value.firstOrNull { it.id == target.file.id }?.let { now -> if (locals.isNotEmpty()) state.vault.saveEnv(OnlyHere.keepLocal(now, locals.map { it.key }.toSet())) }
            close {
                state.say(scope, listOfNotNull(
                    if (adds.isNotEmpty()) "Added ${adds.size} to ${used.joinToString(" and ") { it.shortPlace() }}. Sync to send" else null,
                    if (locals.isNotEmpty()) "${locals.size} kept here only" else null,
                ).joinToString(" · "))
            }
        }
        Spacer(Modifier.height(8.dp))
        // The whole question answered at once: none of them belongs on a place of the vault.
        if (locals.size < target.rows.size) TextButton({
            state.vault.envFiles.value.firstOrNull { it.id == target.file.id }?.let { now -> state.vault.saveEnv(OnlyHere.keepLocal(now, target.rows.map { it.key }.toSet())) }
            close { state.say(scope, "${target.rows.size} kept here only. Not asked again") }
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("None of them, keep all here", style = MaterialTheme.typography.titleMedium, color = Tint.API.ink) }
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Not now", style = MaterialTheme.typography.titleMedium) }
    }
}
