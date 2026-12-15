package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.HostingNode
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.ValueLinks
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.serviceLabel
import com.arkhins.akashic.dev.vercelTarget
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile

/*
 * A whole place on one page. A Firebase project is one thing with a web app, an Android app and an
 * iOS app in it; a Vercel project is one thing with Production and Preview. Opening it shows all
 * of it: what every part holds in common once, on top, then each part with only what is its own.
 * A part's header opens that part alone, where its tools are (sync, paste, files).
 */

/** The picture for one part of a place: the kind of app, or the environment. */
private fun partIcon(s: EnvFile): ImageVector = when (s.serviceKind) {
    Service.FIREBASE -> s.osIcon() ?: Icons.Rounded.Layers
    Service.VERCEL -> when (vercelTarget(s.environment)) { "production" -> Icons.Rounded.Public; "preview" -> Icons.Rounded.Visibility; else -> Icons.Rounded.Code }
    Service.GITHUB -> if (s.environment.isBlank() || s.environment == GITHUB_REPO_SCOPE) Brands.GitHub else Icons.Rounded.Layers
    else -> Icons.Rounded.Layers
}

/** The values every part of a place holds just the same: name, value and kind. None for a place of one part. */
fun sharedInAll(parts: List<EnvFile>): List<EnvEntry> =
    if (parts.size < 2) emptyList()
    else parts.first().entries.filter { e -> e.value.isNotEmpty() && parts.all { p -> p.entries.any { it.key == e.key && it.value == e.value && it.secret == e.secret } } }

@Composable
fun PlaceViewScreen(state: AppState, ids: List<String>) {
    val envs by state.vault.envFiles.collectAsState()
    val anchor = envs.firstOrNull { it.id in ids }
    if (anchor == null) { LaunchedEffect(Unit) { state.popIf(Screen.PlaceView(ids)) }; return }
    val service = anchor.serviceKind
    val tint = service.tint
    // The sets it was opened with, and any part added since.
    val parts = remember(ids, envs) {
        (envs.filter { it.id in ids } + SetPlaces.siblings(anchor, envs)).distinctBy { it.id }.sortedWith(ProjectTrees.placeOrder)
            .sortedBy { service == Service.GITHUB && it.environment != GITHUB_REPO_SCOPE && it.environment.isNotBlank() }
    }
    val shared = remember(parts) { sharedInAll(parts) }
    val sharedKeys = remember(shared) { shared.map { it.key }.toSet() }
    val links = rememberLinks(state)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }
    /** The value whose sheet is open, and the part it was opened from. */
    var viewing by remember { mutableStateOf<Pair<String, EnvEntry>?>(null) }
    var editing by remember { mutableStateOf<Pair<String, EnvEntry>?>(null) }
    val unit = if (service == Service.FIREBASE) "app" else "environment"
    val addLabel = if (service == Service.FIREBASE) "Add an app" else "Add an environment"
    val next = when (service) {
        Service.FIREBASE -> listOf("web", "android", "ios", "admin").firstOrNull { e -> parts.none { it.environment == e } } ?: ""
        else -> SetPlaces.missing(service, parts).firstOrNull() ?: ""
    }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Add, addLabel) {
                state.push(Screen.EnvEdit(null, anchor.kind, anchor.projectId, anchor.repo, name = anchor.project, service = anchor.service, environment = next))
            }
        }
        DetailHeader(anchor.serviceLabel, anchor.project.ifBlank { anchor.serviceLabel }, partsLine(HostingNode(service, anchor.project, anchor.serviceLabel, parts)), tint) {
            HeaderTile(state, parts.firstOrNull { it.iconId.isNotEmpty() }?.iconId ?: "", anchor.project, tint, anchor.symbol())
        }

        // Empty names here that a .env or another place of the project already holds a value for.
        VaultFillCard(state, parts, tint)

        if (shared.isNotEmpty()) {
            val holder = parts.first()
            LayerHeader(Icons.Rounded.Link, tint, if (service == Service.FIREBASE) "Project" else "Shared", "the same in every $unit")
            Group {
                shared.sortedBy { it.secret }.forEach { e ->
                    row { EntryRow(e, false, tint, onOpen = { viewing = holder.id to e }, also = parts.size - 1) { copy(e.key, e.value) } }
                }
            }
        }

        parts.forEach { s ->
            key(s.id) {
                val own = s.entries.filter { it.key !in sharedKeys }
                val linked = remember(s, links) { ValueLinks.forSet(s, links) }
                val stands = s.tileState()
                LayerHeader(
                    partIcon(s), stands?.tint ?: tint, s.childLabel(),
                    listOfNotNull(
                        if (shared.isEmpty()) "${s.entries.size} ${s.unitWord()}" else "${own.size} of its own",
                        stands?.word,
                    ).joinToString(" · "),
                ) {
                    SectionAction(Icons.Rounded.Edit, "Edit ${s.childLabel()}", tint) { state.push(Screen.EnvEdit(s.id, s.kind)) }
                    SectionAction(Icons.Rounded.ChevronRight, "Open ${s.childLabel()}", tint) { state.push(Screen.EnvView(s.id)) }
                }
                if (own.isEmpty()) {
                    SoftNote(if (s.entries.isEmpty()) "Nothing saved here yet." else "Nothing of its own. It holds only what every $unit has.", Tint.NEUTRAL, Icons.Rounded.Info)
                } else Group {
                    // Plain settings first, then the secrets, each in the order it was saved.
                    own.sortedBy { it.secret }.forEach { e ->
                        row {
                            EntryRow(e, false, tint, onOpen = { viewing = s.id to e }, also = linked[e.key]?.others(s.id, e.key)?.size ?: 0) { copy(e.key, e.value) }
                        }
                    }
                }
            }
        }
    }

    viewing?.let { (sid, e) ->
        val s = parts.firstOrNull { it.id == sid }
        if (s == null) viewing = null
        else {
            val linked = remember(s, links) { ValueLinks.forSet(s, links) }
            ValueSheet(
                e, tint, onCopyText = { l, v -> copy(l, v) }, onCopy = { copy(e.key, e.value) },
                onEdit = if (SetPlaces.isMixedVercel(s)) null else ({ editing = sid to e }),
                tag = if (e.key in sharedKeys) "The same in every $unit" else null,
                elsewhere = linked[e.key]?.others(s.id, e.key).orEmpty(), fromProject = s.projectId,
                projectName = { pid -> state.vault.projects.value.firstOrNull { it.id == pid }?.name.orEmpty() },
                onOpenPlace = { p -> viewing = null; state.openPlace(p.kind, p.itemId) },
            ) { viewing = null }
        }
    }
    editing?.let { (sid, e) ->
        val s = envs.firstOrNull { it.id == sid }
        if (s == null) editing = null else EntrySheet(state, s, envs, e, e.secret) { editing = null }
    }
}

/** Opens a place: all of it on one page when it has several parts, the set itself when it is only one. */
fun AppState.openPlaceOf(sets: List<EnvFile>) {
    if (sets.size > 1) push(Screen.PlaceView(sets.map { it.id })) else sets.firstOrNull()?.let { push(Screen.EnvView(it.id)) }
}
