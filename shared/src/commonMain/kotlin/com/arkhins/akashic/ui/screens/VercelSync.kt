package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.ContentCopy
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import com.arkhins.akashic.ui.components.tintCard
import com.arkhins.akashic.ui.components.TintTile
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Cut
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.Side
import com.arkhins.akashic.dev.SyncRow
import com.arkhins.akashic.dev.SyncState
import com.arkhins.akashic.dev.vercelBranch
import com.arkhins.akashic.dev.vercelPlaceLabel
import com.arkhins.akashic.dev.vercelTarget
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.VercelEnv
import com.arkhins.akashic.sync.VercelException
import com.arkhins.akashic.sync.VercelState
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.EnvFile
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import androidx.compose.ui.graphics.vector.ImageVector
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue

private fun n(count: Int, word: String) = "$count " + if (count == 1) word else word + "s"

/** A short, safe look at a value: its last characters, never the whole of it. */
private fun peek(v: String?, where: String): String = when {
    v == null -> "hidden on $where"
    v.isEmpty() -> "empty"
    // Too short to show the end of: four of six characters is most of it.
    v.length <= 8 -> "••••"
    else -> "••••" + v.takeLast(4)
}

/** [never]: no sync behind the set, so two values that differ weren't "changed" by anyone. */
private fun SyncState.word(where: String, never: Boolean = false): String = when (this) {
    SyncState.SAME -> "Same"
    SyncState.HIDDEN -> "Same name"
    SyncState.NEW_HERE -> "Only here"
    SyncState.NEW_THERE -> "Only on $where"
    SyncState.CHANGED_HERE -> "Changed here"
    SyncState.CHANGED_THERE -> "Changed on $where"
    SyncState.CONFLICT -> if (never) "Different here and there" else "Changed on both"
    SyncState.GONE_THERE -> "Removed on $where"
    SyncState.GONE_HERE -> "Removed here"
    SyncState.MARKED -> "Kept, removed on $where"
    SyncState.EMPTY_HERE -> "No value here yet"
}

private fun SyncState.tint(): Tint = when (this) {
    SyncState.SAME, SyncState.HIDDEN -> Tint.ENV
    SyncState.MARKED, SyncState.EMPTY_HERE -> Tint.NEUTRAL
    SyncState.CONFLICT, SyncState.GONE_THERE, SyncState.GONE_HERE -> Tint.DANGER
    else -> Tint.API
}

/** The two answers for a key that needs the user: what "here wins" and "there wins" mean for it. */
private fun SyncRow.choices(where: String): Pair<String, String> = when {
    state == SyncState.GONE_THERE -> "Send it back" to "Remove here"
    state == SyncState.GONE_HERE -> "Remove on $where" to "Get it back"
    there?.value == null -> "Send mine" to "Leave $where's"
    else -> "Keep mine" to "Use $where's"
}

/**
 * A service a set syncs with: how to read its values, write one, and remove one. Sets of other
 * services plug in the same way.
 */
class SyncRemote(
    val name: String,
    val tint: Tint,
    val icon: ImageVector,
    /** Where on the service, for the sheet: "Production", "zz-org/app · production". */
    val place: String,
    /** The set's entries that take part. */
    val include: (EnvEntry) -> Boolean,
    /** Whether a value got from the service is kept as a secret here. */
    val gotSecret: (RemoteValue) -> Boolean,
    val read: suspend () -> List<RemoteValue>,
    val write: suspend (EnvEntry, RemoteValue?) -> Unit,
    val remove: suspend (RemoteValue) -> Unit,
    /** A line under the card, when there's something to know. */
    val note: String? = null,
    /** Names match without case (GitHub stores them in capitals). */
    val fold: Boolean = false,
)

internal fun messageOf(e: Exception): String = e.message?.takeIf { it.isNotBlank() } ?: "${e::class.simpleName ?: "Error"} with no message."

/**
 * How a set stands against its service, checked when the page opens. The set keeps a copy of
 * what the service held at the last sync, so it can tell who changed what. A change made on the
 * service shows on top with Pull and Push; Sync sends and gets what changed on one side and asks
 * about the rest. Names the service hides come as empty values, to paste in.
 */
@Composable
fun RemoteSyncSection(
    state: AppState, set: EnvFile, remote: SyncRemote,
    /** What it syncs with there, when that can be another thing than the set's name: the Vercel project. */
    placeName: String? = null,
    /** Opens the choice of [placeName]; shown as a small button beside Check again. */
    onChangePlace: (() -> Unit)? = null,
    /** A keystore file was filled in without its password and alias: the page offers to update them. */
    onKeystoreChanged: (String) -> Unit = {},
) {
    // Another place to sync with (the set moved to another Vercel project, or the repo was renamed)
    // is another comparison: what was read from the old one is dropped, a look still on its way
    // there is stopped, and the new one is read at once.
    key(set.id, remote) { RemoteSyncPart(state, set, remote, placeName, onChangePlace, onKeystoreChanged) }
}

@Composable
private fun RemoteSyncPart(state: AppState, set: EnvFile, remote: SyncRemote, placeName: String?, onChangePlace: (() -> Unit)?, onKeystoreChanged: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val where = remote.name
    val tint = remote.tint
    var checking by remember(set.id) { mutableStateOf(false) }
    var error by remember(set.id) { mutableStateOf<String?>(null) }
    var live by remember(set.id) { mutableStateOf<List<RemoteValue>?>(null) }
    var checkedAt by remember(set.id) { mutableStateOf(0L) }
    /** The sync sheet is open, with these answers already picked (Pull, Push, or none). */
    var asking by remember(set.id) { mutableStateOf<Map<String, Side>?>(null) }
    var askTitle by remember(set.id) { mutableStateOf("") }
    val syncing = state.isRunning("env-sync:${set.id}")
    var filling by remember(set.id) { mutableStateOf(false) }
    var redeploying by remember(set.id) { mutableStateOf(false) }

    fun check() {
        if (checking) return
        checking = true; error = null
        scope.launch {
            try {
                val values = remote.read()
                live = values
                checkedAt = nowMillis()
                state.watch.saw(set.id)
                // Keep the service's copy in the set, so it can be seen offline; saved only when it changed.
                // A set found the same, with no sync behind it, counts as synced from here on.
                val now = state.vault.envFiles.value.firstOrNull { it.id == set.id } ?: set
                val next = now.sawRemote(values, checkedAt)
                if (next !== now) state.vault.saveEnv(next)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                error = messageOf(e)
                state.watch.failed(set.id, messageOf(e))
            } finally { checking = false }
        }
    }
    LaunchedEffect(set.id, set.entries) { check() }

    // Offline, the copy from the last check stands in.
    val there = live ?: set.seen?.values
    val rows = remember(set.entries, set.synced, there) { there?.let { RemoteSync.rows(set.entries, set.synced, it, remote.include, remote.fold) } }
    val toGet = rows.orEmpty().count { it.default == Side.THERE }
    val toSend = rows.orEmpty().count { it.default == Side.HERE }
    val asks = rows.orEmpty().count { it.asks }
    val empty = RemoteSync.emptyNames(set.entries, remote.include)
    val never = set.synced == null

    // Only against what the service holds now: with the last look alone (offline, or before the check ends) it looks again instead.
    fun open(preset: Map<String, Side>, title: String) { if (syncing || rows == null) return; if (live == null) check() else { askTitle = title; asking = preset } }

    if (empty.isNotEmpty()) {
        Group {
            row {
                LinkRow(Icons.Rounded.ContentPaste, Tint.API, if (empty.size == 1) "1 name needs its value" else "${empty.size} names need their values",
                    "$where hides these. Paste them one by one or as a .env", value = "Paste") { filling = true }
            }
        }
    }

    Section(where) {
        // The busy mark sits beside refresh, so nothing below jumps while a sync runs.
        if (syncing) CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(18.dp), strokeWidth = 2.dp, color = tint.color)
        if (onChangePlace != null) SectionAction(Icons.Rounded.SwapHoriz, "Change the $where project", tint) { onChangePlace() }
        // Changed values only reach the site with a new build.
        if (set.serviceKind == Service.VERCEL) SectionAction(Icons.Rounded.RocketLaunch, "Redeploy", tint) { redeploying = true }
        SectionAction(Icons.Rounded.Refresh, "Check again", tint) { check() }
        // Pulling the page down checks again too.
        com.arkhins.akashic.ui.components.OnPull { check() }
    }
    remote.note?.let { SoftNote(it, Tint.NEUTRAL, Icons.Rounded.Info) }
    val seenLine = when {
        checking -> "Checking…"
        live != null -> "Checked ${ago(checkedAt)}"
        set.seen != null -> "Offline copy from ${ago(set.seen.at)}"
        else -> null
    }
    // One line under the title: where it lives there, then how fresh the look is.
    val same = listOfNotNull(placeName, seenLine).joinToString(" · ")
    val lines = listOfNotNull(placeName, set.synced?.at?.let { "Synced ${ago(it)}" }, seenLine).joinToString(" · ")
    val onThere = there.orEmpty()
    Group {
        row {
            when {
                error != null && rows == null -> LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, "Couldn't reach $where", error)
                rows == null -> LinkRow(Icons.Rounded.CloudSync, tint, "Checking $where…", placeName, trailing = { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = tint.color) })
                rows.none { it.moves } -> LinkRow(
                    // Names without a value here aren't the same yet: say only what was checked.
                    Icons.Rounded.CheckCircle, Tint.ENV, if (rows.any { it.state == SyncState.EMPTY_HERE }) "Same names as $where" else "Same as $where", same,
                    value = if (rows.isEmpty()) null else "Compare",
                ) { state.comparing = set.id }
                // The one summary of how the set stands: a short count on top, the parts and the place below.
                else -> LinkRow(
                    if (asks > 0) Icons.Rounded.SyncProblem else Icons.Rounded.Sync, if (asks > 0) Tint.DANGER else Tint.API,
                    RemoteSync.standing(rows, never)?.first ?: "To sync",
                    listOfNotNull(
                        listOfNotNull(
                            if (toGet > 0) "$toGet to get" else null, if (toSend > 0) "$toSend to send" else null,
                            if (asks > 0) (if (never) "$asks to pick" else n(asks, "conflict")) else null,
                        ).joinToString(" · ").ifEmpty { null },
                        lines.ifEmpty { null },
                    ).joinToString("\n"),
                    value = "Compare",
                ) { state.comparing = set.id }
            }
        }
    }
    if (error != null && rows != null) SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
    if (rows != null && rows.any { it.moves }) {
        // A value changed on both sides goes the way of the newer change: a wrong value fixed
        // later, here or there, is the one kept.
        val settled = RemoteSync.newest(rows, set.changedAt)
        val left = asks - settled.size
        QuickActions(tint, listOf(
            QuickAction(Icons.Rounded.Sync, "Sync", if (left > 0) "Asks about ${n(left, if (never) "value" else "conflict")} first" else "The newer change wins") {
                if (live != null) open(settled, "Sync with $where") else check()
            },
            QuickAction(Icons.Rounded.ArrowDownward, "Pull", "Take $where's changes") { open(RemoteSync.preset(rows, Side.THERE), "Pull from $where") },
            QuickAction(Icons.Rounded.ArrowUpward, "Push", "Send mine to $where") { open(RemoteSync.preset(rows, Side.HERE), "Push to $where") },
        ))
    }

    if (filling) FillValuesSheet(state, set, empty, where, tint, onKeystoreChanged = onKeystoreChanged) { filling = false }
    if (redeploying) VercelRedeploySheet(state, set) { redeploying = false }

    val preset = asking
    if (preset != null && rows != null) {
        val choices = remember(preset) { mutableStateMapOf<String, Side>().apply { putAll(preset) } }
        KitSheet(askTitle, tint, remote.icon, { asking = null }) { close ->
            fun dir(r: SyncRow): Side? = choices[r.key] ?: r.default
            val gets = rows.filter { dir(it) == Side.THERE && it.there != null && (it.there.value != null || it.here == null) }
            val sends = rows.filter { dir(it) == Side.HERE && it.here != null }
            val removeThere = rows.filter { dir(it) == Side.HERE && it.here == null }
            val removeHere = rows.filter { dir(it) == Side.THERE && it.there == null }
            val leave = rows.filter { dir(it) == Side.THERE && it.hiddenChange }
            val skipped = rows.filter { dir(it) == Side.SKIP }
            val questions = rows.filter { it.asks }
            Text("${remote.place} and this config. Each value goes the way shown.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            @Composable
            fun Block(title: String, keys: List<String>, color: Tint = tint) {
                if (keys.isEmpty()) return
                Spacer(Modifier.height(14.dp))
                Text(title, style = MaterialTheme.typography.labelSmall, color = color.ink)
                Text(keys.joinToString(", "), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurface)
            }
            Block("FROM ${where.uppercase()} · ${gets.size}", gets.map { if (it.there?.value == null) it.key + " (name)" else it.key })
            Block("TO ${where.uppercase()} · ${sends.size}", sends.map { it.key })
            Block("REMOVE ON ${where.uppercase()} · ${removeThere.size}", removeThere.map { it.key }, Tint.DANGER)
            Block("REMOVE HERE · ${removeHere.size}", removeHere.map { it.key }, Tint.DANGER)
            Block("KEEP YOUR COPY · ${leave.size} (changed on $where, value hidden)", leave.map { it.key }, Tint.NEUTRAL)
            Block("LEFT FOR LATER · ${skipped.size}", skipped.map { it.key }, Tint.NEUTRAL)
            val shared = sends.mapNotNull { r -> r.there?.takeIf { it.targets.size > 1 }?.let { r.key } }
            if (shared.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SoftNote("${shared.joinToString(", ")} ${if (shared.size == 1) "is" else "are"} shared with other environments on $where; the new value goes there too.", Tint.API, Icons.Rounded.CallSplit)
            }
            if (gets.any { it.there?.value == null }) {
                Spacer(Modifier.height(8.dp))
                SoftNote("$where never shows secret values. Those come as names; paste their values after.", Tint.NEUTRAL, Icons.Rounded.Info)
            }
            if (questions.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text("NEEDS YOU · ${questions.size}", style = MaterialTheme.typography.labelSmall, color = Tint.DANGER.ink)
                questions.forEach { r ->
                    val (mine, theirs) = r.choices(where)
                    Spacer(Modifier.height(10.dp))
                    Column {
                        Text(r.key, style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            r.state.word(where, never) + when (r.state) {
                                SyncState.CONFLICT -> " · here ${peek(r.here?.value, where)}, $where ${peek(r.there?.value, where)}"
                                SyncState.CHANGED_THERE -> " · the new value can't be read"
                                else -> ""
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        ChipRow {
                            Chip(mine, tint, selected = choices[r.key] == Side.HERE, onClick = { choices[r.key] = Side.HERE })
                            Chip(theirs, tint, selected = choices[r.key] == Side.THERE, onClick = { choices[r.key] = Side.THERE })
                            // Removed on the service: it can also stay here as a record, marked, and stop being asked about.
                            if (r.state == SyncState.GONE_THERE) Chip("Keep, mark removed", tint, selected = choices[r.key] == Side.KEEP, onClick = { choices[r.key] = Side.KEEP })
                            Chip("Later", tint, selected = choices[r.key] == Side.SKIP, onClick = { choices[r.key] = Side.SKIP })
                        }
                    }
                }
            }
            val ready = questions.all { it.key in choices }
            val nothing = gets.isEmpty() && sends.isEmpty() && removeThere.isEmpty() && removeHere.isEmpty() && leave.isEmpty() && rows.none { choices[it.key] == Side.KEEP }
            Spacer(Modifier.height(20.dp))
            MainButton(if (!ready) "Choose for each conflict" else if (nothing) "Nothing to do" else askTitle.substringBefore(" with").substringBefore(" from").substringBefore(" to"), Modifier.fillMaxWidth(), enabled = ready && !nothing) {
                val picked = choices.toMap()
                close {
                    // Runs on the app: leaving the page doesn't stop a sync half-way.
                    state.run("env-sync:${set.id}") {
                        val sent = mutableSetOf<String>()
                        val failed = mutableListOf<String>()
                        val plan = RemoteSync.plan(set.entries, rows, picked, remote.include, remote.gotSecret)
                        try {
                            plan.send.forEach { (e, t) ->
                                try { remote.write(e, t); sent += e.key } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (x: Exception) { failed += e.key }
                            }
                            plan.remove.forEach { t ->
                                try { remote.remove(t); sent += t.key } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (x: Exception) { failed += t.key }
                            }
                        } finally {
                            // A lock cancels the sync: nothing more is written to the vault then.
                            currentCoroutineContext().ensureActive()
                            // Read the service again: that is the base for the next sync. Keys left for later keep their old base.
                            val after = try { remote.read() } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (x: Exception) { null }
                            // Planned against the set as it is now: a value pasted while the sync ran is kept.
                            val now = state.vault.envFiles.value.firstOrNull { it.id == set.id } ?: set
                            val entries = if (now.entries == set.entries) plan.entries else RemoteSync.plan(now.entries, rows, picked, remote.include, remote.gotSecret).entries
                            val at = nowMillis()
                            val later = rows.filter { (picked[it.key] ?: it.default) == Side.SKIP || (picked[it.key] == null && it.default == null && it.asks) }.map { it.key }.toSet()
                            val base = when {
                                after == null -> now.synced
                                failed.isEmpty() -> RemoteSync.baseAfterSkipping(after, entries, at, remote.include, now.synced, later, remote.fold)
                                // Part went through: those take the new base, the rest stay as they were.
                                else -> RemoteSync.baseAfterPartial(after, entries, at, remote.include, now.synced,
                                    sent + rows.filter { (picked[it.key] ?: it.default) == Side.THERE }.map { it.key }, remote.fold)
                            }
                            state.vault.saveEnv(now.copy(entries = entries, synced = base, seen = after?.let { RemoteCopy(at, it) } ?: now.seen))
                            if (after != null) { live = after; checkedAt = at }
                            // A value shared with other environments changed there too: those sets look again.
                            if (after != null && sent.isNotEmpty() && set.serviceKind == Service.VERCEL) settleVercelSiblings(state, set)
                            val names = RemoteSync.emptyNames(entries, remote.include).size
                            state.say(state.appScope, when {
                                failed.isNotEmpty() -> "Done, but $where refused ${failed.joinToString(", ")}"
                                names > 0 -> "Synced. ${n(names, "name")} to paste values for"
                                else -> "Synced with $where"
                            })
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/**
 * The compare pull-up of a set that syncs: each value that differs with both sides next to each
 * other and when each last changed, then the names that are the same. The service is asked
 * again as it opens; without a connection the last copy stands in.
 */
@Composable
fun CompareSheet(state: AppState, setId: String, onDismiss: () -> Unit) {
    val sets by state.vault.envFiles.collectAsState()
    val set = sets.firstOrNull { it.id == setId }
    if (set == null || !set.syncs()) { LaunchedEffect(setId) { onDismiss() }; return }
    val where = set.syncName()
    var checking by remember(setId) { mutableStateOf(true) }
    var checkedAt by remember(setId) { mutableStateOf(0L) }

    LaunchedEffect(setId) {
        val values = syncRemoteFor(state, set)?.let { remote ->
            try { remote.read() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
        }
        if (values != null) {
            checkedAt = nowMillis()
            state.watch.saw(setId)
            val cur = state.vault.envFiles.value.firstOrNull { it.id == setId }
            val next = cur?.sawRemote(values, checkedAt)
            if (next != null && next !== cur) state.vault.saveEnv(next)
        }
        checking = false
    }

    val there = set.seen ?: set.synced
    val rows = remember(set.entries, set.synced, there) { there?.let { RemoteSync.rows(set.entries, set.synced, it.values, syncInclude(set), syncFold(set)) } }
    val line = listOfNotNull(
        when {
            checking -> "Checking $where…"
            checkedAt > 0 -> "Checked ${ago(checkedAt)}"
            set.seen != null -> "Offline copy from ${ago(set.seen.at)}"
            else -> "Couldn't reach $where"
        },
        set.synced?.at?.let { "Synced ${ago(it)}" },
    ).joinToString(" · ")
    val onItsPage = state.top == Screen.EnvView(setId)
    KitSheet(set.childLabel(), if (set.serviceKind == Service.GITHUB) GH else VC, Icons.AutoMirrored.Rounded.CompareArrows, onDismiss, subtitle = set.project) { close ->
        CompareBody(set, where, rows, line, checking)
        Spacer(Modifier.height(20.dp))
        // On the set's own page the ways to settle it are right under the sheet.
        if (!onItsPage) {
            MainButton(if (rows.orEmpty().any { it.moves }) "Open to sync" else "Open", Modifier.fillMaxWidth()) { close { state.push(Screen.EnvView(setId)) } }
            Spacer(Modifier.height(8.dp))
        }
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Close", style = MaterialTheme.typography.titleMedium) }
    }
}

/** "2 h ago", or nothing when the time isn't known. */
private fun since(millis: Long?): String? = millis?.takeIf { it > 0 }?.let { ago(it) }

/**
 * What the compare pull-up shows. Each difference is a card: the name, what happened, and the
 * two sides with a safe look at the value and when it last changed. The rest are listed by name.
 */
@Composable
fun CompareBody(set: EnvFile, where: String, rows: List<SyncRow>?, line: String, checking: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val mono = FontFamily.Monospace
    val view = LocalValueView.current
    // Full values for every name at once (the eye beside the summary), or one name by its own eye.
    var full by remember(set.id) { mutableStateOf(view == com.arkhins.akashic.vault.SettingsStore.VALUES_ALL) }
    val canShow = rows?.any { (it.moves || it.state == SyncState.EMPTY_HERE) && (it.here?.value?.isNotEmpty() == true || it.there?.value?.isNotEmpty() == true) } == true
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
        if (canShow) androidx.compose.material3.IconButton({ full = !full }, Modifier.size(40.dp)) {
            Icon(if (full) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (full) "Hide full values" else "Show full values", Modifier.size(22.dp), tint = if (full) Tint.ENV.ink else c.onSurfaceVariant)
        }
    }
    if (rows == null) return
    val differs = rows.filter { it.moves || it.state == SyncState.EMPTY_HERE }
    val same = rows - differs.toSet()
    val opened = remember(set.id) { mutableStateMapOf<String, Boolean>() }

    @Composable
    fun Side(label: String, look: String?, absent: String, hidden: Boolean, time: String?, modifier: Modifier) {
        Column(modifier) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hidden) { Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp), tint = c.outline); Spacer(Modifier.width(5.dp)) }
                Text(if (hidden) "Hidden" else look ?: absent, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = if (hidden || look == null) null else mono, fontWeight = FontWeight.SemiBold),
                    color = if (hidden || look == null) c.outline else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // "" is a side the value isn't on; null is a time from before times were kept.
            if (time != "") Text(time ?: "time not kept", style = MaterialTheme.typography.bodySmall, color = if (time == null) c.outline else c.onSurfaceVariant, maxLines = 1)
        }
    }

    Spacer(Modifier.height(10.dp))
    // Same splits in two: values compared one by one, and values the service never hands back
    // (Vercel's Sensitive, every GitHub secret), which can only be checked by their date.
    val matched = same.filter { it.state == SyncState.SAME }
    val hiddenRows = same.filter { it.state == SyncState.HIDDEN }
    val others = same - matched.toSet() - hiddenRows.toSet()
    // Hidden splits again: what the service never hands back (Vercel's Sensitive, GitHub secrets),
    // and what it does but hasn't yet: still on its way while checking, or not sent this time.
    val locked = hiddenRows.filter { it.there?.sensitive == true }
    val reading = if (checking) hiddenRows - locked.toSet() else emptyList()
    val missed = if (checking) emptyList() else hiddenRows - locked.toSet()
    val unread = locked + missed
    // A name with no value here isn't a difference: there is nothing here to compare yet.
    val noValue = differs.filter { it.state == SyncState.EMPTY_HERE }
    val real = differs - noValue.toSet()
    // The counts at a glance.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        CompareCount(Tint.API, Icons.Rounded.SyncProblem, real.size, "differ", Modifier.weight(1f))
        if (noValue.isNotEmpty()) CompareCount(Tint.API, Icons.Rounded.ContentPaste, noValue.size, "no value", Modifier.weight(1f))
        CompareCount(Tint.ENV, Icons.Rounded.CheckCircle, matched.size, "match", Modifier.weight(1f))
        if (reading.isNotEmpty()) CompareCount(Tint.NEUTRAL, Icons.Rounded.CloudSync, reading.size, "reading", Modifier.weight(1f))
        else if (noValue.isEmpty() || unread.isNotEmpty()) CompareCount(Tint.NEUTRAL, Icons.Rounded.Lock, unread.size, "can't read", Modifier.weight(1f))
    }
    Spacer(Modifier.height(12.dp))
    if (real.isEmpty() && noValue.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().tintCard(Tint.ENV).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = Tint.ENV.ink)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Same names as $where", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                Text("${noValue.size} ${if (noValue.size == 1) "has" else "have"} no value here yet. $where hides ${if (noValue.size == 1) "it" else "them"}, so add ${if (noValue.size == 1) "it" else "them"} here",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (differs.isEmpty()) {
        Row(Modifier.fillMaxWidth().tintCard(Tint.ENV).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = Tint.ENV.ink)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (rows.isEmpty()) "Nothing here or on $where yet" else if (reading.isNotEmpty()) "Same so far" else "Same as $where", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                if (rows.isNotEmpty()) Text(
                    when {
                        reading.isNotEmpty() -> "${matched.size} checked · ${reading.size} still coming from $where"
                        unread.isEmpty() -> "Every value checked, one by one"
                        missed.isNotEmpty() -> "${matched.size} checked one by one · ${missed.size} not sent by $where this time"
                        matched.isEmpty() -> "$where hides these values: none changed there since the last sync"
                        else -> "${matched.size} checked one by one · ${locked.size} hidden by $where, unchanged since the last sync"
                    },
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                )
            }
        }
    }
    differs.forEach { r ->
        val tint = r.state.tint()
        // Only a value this set says is no secret shows whole; one that is only on the service might be one.
        val plain = r.here != null && shownByDefault(r.here.secret, r.here.plain, view)
        val open = full || opened[r.key] == true
        val any = r.here?.value?.isNotEmpty() == true || r.there?.value?.isNotEmpty() == true
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).tintCard(tint).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(r.mark(), null, Modifier.size(18.dp), tint = tint.ink)
                Spacer(Modifier.width(8.dp))
                Text(r.key, style = MaterialTheme.typography.titleSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (any && !full) EyeButton(open, r.key) { opened[r.key] = !open } else Spacer(Modifier.height(48.dp))
            }
            Text(r.state.word(where, set.synced == null), style = MaterialTheme.typography.labelMedium, color = tint.ink, modifier = Modifier.padding(start = 26.dp))
            Spacer(Modifier.height(10.dp))
            if (open) FullValues(where, r.here?.value, r.there?.value, r.there != null && r.there.value == null, tint, Modifier.padding(end = 8.dp))
            else Row(verticalAlignment = Alignment.Top) {
                // A name taken out here still says when; one that was never here has no time.
                val (mine, theirs) = Cut.aroundDifference(r.here?.value.orEmpty(), r.there?.value.orEmpty(), 16)
                Side("HERE", r.here?.let { if (plain) mine.ifEmpty { "empty" } else peek(it.value, where) }, if (r.state == SyncState.GONE_HERE) "Removed" else "Not here", false,
                    if (r.here == null && r.state != SyncState.GONE_HERE) "" else since(set.changedAt[r.key]), Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Side(where.uppercase(), r.there?.value?.let { if (plain) theirs.ifEmpty { "empty" } else peek(it, where) }, if (r.state == SyncState.GONE_THERE) "Removed" else "Not on $where", r.there != null && r.there.value == null,
                    if (r.there == null) "" else since(RemoteSync.stampMillis(r.there.stamp)), Modifier.weight(1f))
            }
        }
    }
    if (matched.isNotEmpty() || others.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        CompareFold(Tint.ENV, Icons.Rounded.CheckCircle, "Values match", "Compared one by one", matched + others, full = { it.here?.value ?: it.there?.value }) { r ->
            // The end of the value both sides share, so a match can be seen.
            Text(r.here?.value?.let { peek(it, where) } ?: "", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono), color = c.onSurfaceVariant, maxLines = 1)
        }
    }
    @Composable
    fun changed(r: SyncRow) = Text(since(RemoteSync.stampMillis(r.there?.stamp.orEmpty()))?.let { "changed $it" } ?: "", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
    if (reading.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        CompareFold(Tint.NEUTRAL, Icons.Rounded.CloudSync, "Reading from $where", "Same name; the value is on its way", reading) { changed(it) }
    }
    if (missed.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        CompareFold(Tint.NEUTRAL, Icons.Rounded.CloudOff, "Not read this time", "$where didn't send these values. Pull down to check again", missed) { changed(it) }
    }
    if (locked.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        CompareFold(Tint.NEUTRAL, Icons.Rounded.Lock, "Hidden on $where", "$where never shows these values: same name, not changed there since the last sync", locked) { changed(it) }
    }
}

/** One count at the top of the compare pull-up: a number, a word and its mark, on the kind's soft fill. */
@Composable
private fun CompareCount(tint: Tint, icon: ImageVector, count: Int, word: String, modifier: Modifier) {
    val on = count > 0
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (on) tint.soft else androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = if (on) tint.ink else MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(4.dp))
        Text("$count", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
        Text(word, style = MaterialTheme.typography.labelMedium, color = if (on) tint.ink else MaterialTheme.colorScheme.outline)
    }
}

/** A folded card of names that need nothing: its title and count, and a row per name once opened. */
@Composable
private fun CompareFold(
    tint: Tint, icon: ImageVector, title: String, detail: String, rows: List<SyncRow>,
    /** The whole value of a row, shown when the row is tapped; null keeps rows shut. */
    full: ((SyncRow) -> String?)? = null,
    trailing: @Composable (SyncRow) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var open by remember(title) { mutableStateOf(rows.size <= 6) }
    var shown by remember(title) { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(com.arkhins.akashic.ui.components.cardColor())) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TintTile(icon, tint, 36.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                Text("$title · ${rows.size}", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Fold" else "Show them", Modifier.size(22.dp), tint = c.outline)
        }
        // At most thirteen and a half rows tall, the half saying there's more; the rest scrolls inside the card, with no bar.
        if (open) Column(Modifier.fillMaxWidth().heightIn(max = COMPARE_ROW * 13.5f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            rows.forEach { r ->
                val value = full?.invoke(r)
                val isOpen = value != null && shown == r.key
                Box(Modifier.padding(start = 14.dp).fillMaxWidth().height(1.dp).background(c.outlineVariant))
                Column(
                    Modifier.fillMaxWidth()
                        .then(if (value != null) Modifier.clickable { shown = if (isOpen) null else r.key } else Modifier)
                        .padding(start = 62.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.key, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        if (!isOpen) trailing(r)
                    }
                    // Tapped: the whole value, to read and copy.
                    androidx.compose.animation.AnimatedVisibility(isOpen) {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                            androidx.compose.foundation.text.selection.SelectionContainer(Modifier.weight(1f)) {
                                com.arkhins.akashic.ui.components.LinedText(value.orEmpty().ifEmpty { "empty" }, MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), c.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tint.soft)
                                    .clickable(onClickLabel = "Copy value") { clipboard.setText(androidx.compose.ui.text.AnnotatedString(value.orEmpty())) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(16.dp), tint = tint.ink) }
                        }
                    }
                }
            }
        }
    }
}

/** The height of one shut row of a [CompareFold]: its line and its padding around one line of text. */
private val COMPARE_ROW = 41.dp

/** The mark at the start of a compared name: a tick when nothing moves, an arrow for the way a value goes. */
private fun SyncRow.mark(): ImageVector = when {
    asks -> Icons.Rounded.SyncProblem
    state == SyncState.EMPTY_HERE -> Icons.Rounded.ContentPaste
    default == Side.HERE -> Icons.Rounded.ArrowUpward
    default == Side.THERE -> Icons.Rounded.ArrowDownward
    state == SyncState.MARKED -> Icons.Rounded.Info
    else -> Icons.Rounded.CheckCircle
}

/**
 * Every name on either side as a small table: a mark for how it stands, the name, and a safe
 * look at the value on each side (its last characters, or a lock where the service hides it).
 * Words show only on the rows that need something done.
 */
@Composable
fun CompareTable(rows: List<SyncRow>, where: String, /** No sync behind it: values that differ weren't "changed" by anyone. */ never: Boolean = false, /** A safe look of its own for some values (a connection string shows the end of its password); null leaves the usual one. */ look: (String) -> String? = { null }) {
    val c = MaterialTheme.colorScheme
    val cell = 78.dp
    val head = MaterialTheme.typography.labelSmall
    val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    val view = LocalValueView.current
    // A tap on a name shows both of its values in full under it.
    val opened = remember(rows.size, where) { mutableStateMapOf<String, Boolean>() }
    @Composable
    fun Cell(text: String?, hidden: Boolean) {
        Row(Modifier.width(cell).padding(start = 10.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (hidden) Icon(Icons.Rounded.Lock, "Hidden on $where", Modifier.size(15.dp), tint = c.outline)
            else Text(text ?: "—", style = mono, color = if (text == null) c.outline else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Group {
        row {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${rows.size} ${if (rows.size == 1) "NAME" else "NAMES"}", style = head, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("HERE", style = head, color = c.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(cell))
                Text(where.uppercase(), style = head, color = c.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(cell))
            }
        }
        rows.forEach { r ->
            val plain = if (r.here != null) shownByDefault(r.here.secret, r.here.plain, view)
                else view == com.arkhins.akashic.vault.SettingsStore.VALUES_ALL || view != com.arkhins.akashic.vault.SettingsStore.VALUES_HIDDEN && r.there?.sensitive == false
            val open = opened[r.key] == true
            val settled = r.state == SyncState.SAME || r.state == SyncState.HIDDEN
            row { Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { opened[r.key] = !open }.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(r.mark(), null, Modifier.size(18.dp), tint = r.state.tint().color)
                    Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
                        Text(r.key, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!settled) Text(r.state.word(where, never), style = MaterialTheme.typography.bodySmall, color = r.state.tint().ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    // Plain values are cut around where they differ, so two long ones don't read the same.
                    val (mine, theirs) = Cut.aroundDifference(r.here?.value.orEmpty(), r.there?.value.orEmpty(), 10)
                    Cell(r.here?.let { if (plain) mine.ifEmpty { "empty" } else look(it.value) ?: peek(it.value, where) }, hidden = false)
                    Cell(r.there?.value?.let { if (plain) theirs.ifEmpty { "empty" } else look(it) ?: peek(it, where) }, hidden = r.there != null && r.there.value == null)
                }
                if (open) FullValues(where, r.here?.value, r.there?.value, r.there != null && r.there.value == null, r.state.tint(), Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp))
            } }
        }
    }
    if (rows.any { it.there != null && it.there.value == null }) {
        Row(FormPadding.padding(top = 6.dp, bottom = 2.dp).sinkAway(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp), tint = c.outline)
            Text("$where hides these values. They are matched by name", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/**
 * Values for names the service hides: a field for each, or a whole .env pasted at once that
 * fills the names it knows. The values count as the service's own, so they aren't sent back.
 */
@Composable
fun FillValuesSheet(
    state: AppState, set: EnvFile, names: List<String>, where: String, tint: Tint,
    /** Called when a keystore file was filled without its password and alias beside it: the name of the file's key. */
    onKeystoreChanged: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val values = remember(set.id) { mutableStateMapOf<String, String>() }
    var paste by remember(set.id) { mutableStateOf("") }
    var pasteNote by remember(set.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    KitSheet("Paste values", tint, Icons.Rounded.ContentPaste, onDismiss) { close ->
        Text("$where shows only the names of these. Paste a .env to fill them all, or type each.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        VaultTextField(paste, { t ->
            paste = t
            val parsed = com.arkhins.akashic.dev.EnvParser.parse(t).entries.associate { it.key.uppercase() to it.value }
            var hit = 0
            names.forEach { k -> parsed[k.uppercase()]?.takeIf { it.isNotEmpty() }?.let { values[k] = it; hit++ } }
            val other = parsed.keys.count { p -> names.none { it.uppercase() == p } }
            pasteNote = if (t.isBlank()) null else "Filled $hit of ${names.size}" + if (other > 0) " · $other other ${if (other == 1) "name" else "names"} left out" else ""
        }, "Paste a .env (NAME=value lines)", singleLine = false, minLines = 3, inCard = true)
        pasteNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = tint.ink, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) }
        Spacer(Modifier.height(10.dp))
        names.forEach { k ->
            PasswordField(values[k].orEmpty(), { values[k] = it }, k, Modifier.padding(vertical = 3.dp), imeAction = androidx.compose.ui.text.input.ImeAction.Next, inCard = true)
        }
        val count = names.count { !values[it].isNullOrEmpty() }
        Spacer(Modifier.height(16.dp))
        MainButton(if (count == 0) "Paste or type a value" else "Save ${n(count, "value")}", Modifier.fillMaxWidth(), enabled = count > 0) {
            val now = state.vault.envFiles.value.firstOrNull { it.id == set.id } ?: set
            val (entries, base) = RemoteSync.fill(now.entries, now.synced, values.toMap(), syncFold(now))
            state.vault.saveEnv(now.copy(entries = entries, synced = base))
            // A keystore file filled without its password and alias: offer to bring those along.
            val keystore = com.arkhins.akashic.dev.KeystoreSecrets.find(entries).firstOrNull { s ->
                !values[s.fileKey].isNullOrEmpty() && com.arkhins.akashic.dev.KeystoreSecrets.companions(s).none { !values[it].isNullOrEmpty() }
            }
            close {
                state.say(scope, "Saved ${n(count, "value")}")
                keystore?.let { onKeystoreChanged(it.fileKey) }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}

/** On a Vercel set's page: the set against one environment of its Vercel project. */
@Composable
fun VercelSetSync(state: AppState, set: EnvFile, onKeystoreChanged: (String) -> Unit = {}) {
    val vc by state.vercel.state.collectAsState()
    LaunchedEffect(Unit) { state.vercel.load() }
    when (vc) {
        VercelState.NotSetUp -> return
        VercelState.SignedOut -> {
            Section("Vercel")
            Group { row { LinkRow(Brands.Vercel, VC, "Connect Vercel", "To compare this config with Vercel and keep them in sync") { state.push(Screen.Vercel) } } }
            return
        }
        is VercelState.SignedIn -> {}
    }
    val remote = remember(set.id, set.project, set.environment, set.remoteId, vc) { vercelRemote(state, set) } ?: return
    val goneAll by state.vercel.gone.collectAsState()
    // Its project was deleted on Vercel: there's nothing to sync with until another is chosen.
    val gone = goneAll.firstOrNull { g -> goneSets(g, listOf(set)).isNotEmpty() }
    // Which Vercel project this set is for: found by name, by the connected project or by repo, or picked here.
    var linked by remember(set.id, set.remoteId) { mutableStateOf<com.arkhins.akashic.sync.VercelProject?>(null) }
    var looked by remember(set.id, set.remoteId) { mutableStateOf(false) }
    var picking by remember(set.id) { mutableStateOf(false) }
    var all by remember(set.id) { mutableStateOf<List<com.arkhins.akashic.sync.VercelProject>>(emptyList()) }
    LaunchedEffect(set.id, set.remoteId, gone?.id) { linked = vercelProjectFor(state, set); all = state.vercel.knownProjects(); looked = true }
    // One Vercel part: the project it lives in rides on the status line, with a small button to change it.
    // Only a project that is gone or can't be found takes the card over, since nothing can sync until it's chosen.
    val project = linked
    when {
        gone != null -> {
            Section("Vercel")
            Group { row { LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, "${gone.name} is gone", "Use this copy for another Vercel project", value = "Choose") { picking = true } } }
        }
        looked && project == null -> {
            Section("Vercel")
            Group { row { LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, "Which Vercel project?", "None is called ${set.project}. Choose it once", value = "Choose") { picking = true } } }
        }
        else -> RemoteSyncSection(state, set, remote, placeName = project?.name, onChangePlace = if (looked) ({ picking = true }) else null, onKeystoreChanged = onKeystoreChanged)
    }
    if (picking) {
        KitSheet("Vercel project", VC, Brands.Vercel, { picking = false }) { close ->
            Text("The project on Vercel that holds this config's values.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            if (all.isEmpty()) SoftNote("Couldn't read the projects on Vercel.", Tint.DANGER, Icons.Rounded.WarningAmber)
            Group {
                all.sortedBy { it.name.lowercase() }.forEach { p ->
                    row {
                        LinkRow(Brands.Vercel, if (p.id == linked?.id) Tint.ENV else VC, p.name, p.repo.ifBlank { null }, value = if (p.id == linked?.id) "Linked" else null) {
                            val now = state.vault.envFiles.value.firstOrNull { it.id == set.id } ?: set
                            // A new project: what was seen and synced belonged to the old one. The one already linked (by its name, too) keeps them.
                            state.vault.saveEnv(if (now.remoteId == p.id || p.id == linked?.id) now.copy(remoteId = p.id) else now.copy(remoteId = p.id, synced = null, seen = null))
                            close {}
                        }
                    }
                }
            }
        }
    }
}

/**
 * Builds a Vercel set's environment again from its newest deployment there, so values just
 * changed take effect: Production from the newest production deployment, a preview from the
 * newest preview (of its branch, when the set is for one).
 */
@Composable
private fun VercelRedeploySheet(state: AppState, set: EnvFile, onDismiss: () -> Unit) {
    val production = com.arkhins.akashic.dev.vercelTarget(set.environment) == "production"
    val branch = com.arkhins.akashic.dev.vercelBranch(set.environment)
    var project by remember { mutableStateOf<com.arkhins.akashic.sync.VercelProject?>(null) }
    var last by remember { mutableStateOf<com.arkhins.akashic.sync.VercelDeployment?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(set.id) {
        try {
            val c = state.vercel.client ?: throw com.arkhins.akashic.sync.VercelException(0, "Vercel isn't available here.")
            val t = state.vercel.token() ?: throw com.arkhins.akashic.sync.VercelException(401, "Sign in to Vercel first.")
            val p = vercelProjectFor(state, set) ?: throw com.arkhins.akashic.sync.VercelException(404, "No Vercel project called ${set.project}. Choose which one this config is for.")
            project = p
            last = c.deployments(t, p.id, state.vercel.teamId()).firstOrNull { d ->
                if (production) d.production else !d.production && d.target.isBlank() && (branch.isBlank() || d.branch == branch)
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = messageOf(e) }
        loading = false
    }
    val place = if (production) "Production" else if (branch.isNotBlank()) "Preview · $branch" else "Preview"
    KitSheet("Redeploy $place", VC, Icons.Rounded.RocketLaunch, onDismiss, subtitle = project?.name ?: set.project) { close ->
        val d = last
        when {
            loading -> Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = VC.color) }
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            d == null -> SoftNote("No ${place.lowercase()} deployment on Vercel yet to build again.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> Group { row { DeploymentRow(d) {} } }
        }
        Spacer(Modifier.height(20.dp))
        MainButton("Redeploy", Modifier.fillMaxWidth(), enabled = d != null && project != null) {
            val p = project!!; val from = d!!
            close {
                state.run("vercel-redeploy:${set.id}", failed = "Vercel didn't redeploy ${p.name}") {
                    val c = state.vercel.client ?: return@run
                    val t = state.vercel.token() ?: return@run
                    c.redeploy(t, p.name, state.vercel.teamId(), from.id, production)
                    state.say(state.appScope, "Redeploying ${p.name} to $place on Vercel")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}
