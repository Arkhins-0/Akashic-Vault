package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.HostingNode
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.countLine
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.sync.SeenProject
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.ItemCard
import com.arkhins.akashic.ui.components.ItemIcon
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.ProjectItem

/*
 * The start pages (Home, the Vault tab, the list of each kind) follow the same rule as the pages
 * inside a project: one card is one real thing, and its parts sit inside it.
 *
 *   Home        what needs a look · your projects, each with its apps · recently used
 *   Vault       every kind as a tile: sign-ins, then what developers keep
 *   A list      one card per repo, Vercel project or Firebase project; environments are chips in it
 */

/** The saved sets grouped into the real places they belong to: a repo, a Vercel project, a Firebase project. */
fun cloudPlaces(sets: List<EnvFile>, vercelNames: Map<String, String>): List<HostingNode> =
    ProjectTrees.hostingOf(sets) { s -> if (s.serviceKind == Service.VERCEL) s.remoteId.takeIf { it.isNotBlank() }?.let { vercelNames[it] } ?: s.project else s.project }
        // A repo's own secrets come before its environments'.
        .map { n -> if (n.service == Service.GITHUB) HostingNode(n.service, n.name, n.label, n.sets.sortedBy { it.environment != GITHUB_REPO_SCOPE && it.environment.isNotBlank() }) else n }
        .sortedWith(compareBy({ it.service.ordinal }, { it.label.lowercase() }, { it.name.lowercase() }))

/** "Repository · 2 environments · 12 values": the parts of a place and how much they hold. */
fun partsLine(node: HostingNode): String {
    val sets = node.sets
    if (sets.size == 1) return listOf(sets[0].scopeName(), sets[0].countLine()).filter { it.isNotBlank() }.joinToString(" · ")
    val values = sets.sumOf { it.entries.size }
    val parts = when (node.service) {
        Service.GITHUB -> {
            val envs = sets.count { it.environment != GITHUB_REPO_SCOPE && it.environment.isNotBlank() }
            listOfNotNull("Repository".takeIf { envs < sets.size }, "$envs ${if (envs == 1) "environment" else "environments"}".takeIf { envs > 0 }).joinToString(" · ")
        }
        Service.FIREBASE -> "${sets.size} apps"
        // One set holds the whole Supabase project, so there are no parts to count.
        Service.SUPABASE -> ""
        Service.NEON -> if (sets.size == 1) "1 branch" else "${sets.size} branches"
        Service.NETLIFY -> if (sets.size == 1) "1 context" else "${sets.size} contexts"
        else -> if (sets.size == 1) "1 environment" else "${sets.size} environments"
    }
    return listOf(parts, "$values ${if (values == 1) "value" else "values"}").filter { it.isNotBlank() }.joinToString(" · ")
}

private fun unit(service: Service, n: Int) = when (service) {
    Service.GITHUB -> if (n == 1) "1 repo" else "$n repos"
    Service.VERCEL, Service.FIREBASE, Service.SUPABASE, Service.NEON -> if (n == 1) "1 project" else "$n projects"
    Service.NETLIFY -> if (n == 1) "1 site" else "$n sites"
    else -> "$n"
}

/**
 * The places of a list page. [detailed] draws each with its environments as tiles (count and sync
 * state); otherwise as a compact card with a chip per environment. [grouped] puts a header over
 * each service.
 */
@Composable
fun CloudPlaces(state: AppState, places: List<HostingNode>, detailed: Boolean, grouped: Boolean) {
    val gone by state.vercel.gone.collectAsState()
    places.groupBy { it.service to it.label }.forEach { (key, list) ->
        if (grouped) {
            val icon = when (key.first) { Service.GITHUB -> Brands.GitHub; Service.VERCEL -> Brands.Vercel; else -> list.first().sets.first().symbol() }
            LayerHeader(icon, key.first.tint, key.second, unit(key.first, list.size))
        }
        list.forEach { node -> PlaceListCard(state, node, detailed, gone) }
    }
}

@Composable
private fun PlaceListCard(state: AppState, node: HostingNode, detailed: Boolean, goneAll: List<SeenProject>) {
    val tint = node.service.tint
    val first = node.sets.first()
    val gone = if (node.service == Service.VERCEL) goneAll.firstOrNull { g -> node.sets.any { goneSets(g, listOf(it)).isNotEmpty() } } else null
    val tile: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { size ->
        when {
            gone != null -> TintTile(Brands.Vercel, Tint.DANGER, size)
            else -> ItemIcon(state, node.sets.firstOrNull { it.iconId.isNotEmpty() }?.iconId ?: "", node.name, size, first.symbol(), tint)
        }
    }
    // The whole place on one page: every app or environment it has.
    val open = { state.openPlaceOf(node.sets) }
    if (detailed) {
        PlaceCard(
            kind = node.label, name = node.name, tint = tint,
            tile = { tile(44.dp) },
            tiles = node.sets.map { s ->
                if (gone != null) EnvTile(s.childLabel(), s.entries.size, s.unitWord(), TileState("Kept copy", Tint.NEUTRAL)) { state.push(Screen.EnvView(s.id)) }
                else s.tile(s.childLabel(), { state.comparing = it }) { state.push(Screen.EnvView(it)) }
            },
            status = gone?.let { TileState("Deleted on Vercel", Tint.DANGER) },
            onOpen = open,
        )
    } else {
        ItemCard(
            tint, node.name, partsLine(node),
            tile = { tile(44.dp) },
            below = if (node.sets.size < 2 && gone == null) null else ({
                ChipRow {
                    if (gone != null) Chip("Deleted on Vercel", Tint.DANGER)
                    if (node.sets.size > 1) node.sets.forEach { s -> PartChip(s.childLabel(), "${s.entries.size}", tint, s.osIcon()) { state.push(Screen.EnvView(s.id)) } }
                }
            }),
            onClick = open,
        )
    }
}

/** A part of a card that opens on its own: an environment with how many values, or an app. */
@Composable
fun PartChip(label: String, count: String?, tint: Tint, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(tint.soft)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { androidx.compose.material3.Icon(icon, null, Modifier.size(15.dp), tint = tint.ink); Spacer(Modifier.width(6.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) {
            Spacer(Modifier.width(7.dp))
            Text(count, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = tint.ink)
        }
    }
}

/** A project on a start page: its name, how many apps, and each app as a chip that opens it. */
@Composable
fun ProjectStartCard(state: AppState, p: ProjectItem) {
    val tree = rememberTree(state, p.id)
    val envs by state.vault.envFiles.collectAsState()
    val problems = remember(p, envs) { envs.filter { it.projectId == p.id }.let { sets -> keyGrids(KeyMap.forProject(p, sets), sets).sumOf { (_, g) -> g.rows.count(g::needsLook) } } }
    val apps = tree?.apps.orEmpty()
    val shared = tree?.shared?.count ?: 0
    ItemCard(
        Tint.PROJECT, p.name,
        when (apps.size) { 0 -> "No apps yet"; 1 -> "1 app"; else -> "${apps.size} apps" },
        tile = { ItemIcon(state, p.iconId, p.name, 48.dp, Icons.Rounded.Folder, Tint.PROJECT) },
        below = if (apps.isEmpty() && shared == 0 && problems == 0) null else ({
            ChipRow {
                if (problems > 0) Chip(if (problems == 1) "1 key needs a look" else "$problems keys need a look", Tint.DANGER)
                apps.forEach { a -> PartChip(a.name, null, Tint.PROJECT) { state.push(Screen.RepoView(p.id, a.id)) } }
                if (shared > 0) PartChip("Shared", "$shared", Tint.NEUTRAL) { state.push(Screen.ProjectView(p.id)) }
            }
        }),
        onClick = { state.push(Screen.ProjectView(p.id)) },
    )
}

/** Kinds as tiles, [perRow] to a row: the symbol, how many, and the name. */
@Composable
fun KindTiles(state: AppState, kinds: List<Category>, counts: Map<Category, Int>, perRow: Int) {
    val haptics = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        kinds.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { cat ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().growIn().clip(RoundedCornerShape(22.dp)).background(cardColor())
                            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.open(cat) }
                            .padding(if (perRow > 2) 12.dp else 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TintTile(cat.icon, cat.tint, if (perRow > 2) 40.dp else 46.dp)
                            Spacer(Modifier.weight(1f))
                            Text("${counts[cat] ?: 0}", style = if (perRow > 2) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, color = cat.tint.ink, modifier = Modifier.padding(end = 4.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(cat.title, style = if (perRow > 2) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The root of everything a developer keeps: one wide tile that opens the projects. */
@Composable
fun ProjectsTile(state: AppState, count: Int) {
    val haptics = LocalHapticFeedback.current
    val cat = Category.PROJECTS
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).growIn().clip(RoundedCornerShape(22.dp)).background(cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.open(cat) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(cat.icon, cat.tint, 46.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(cat.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text("Each with its apps, hosting and keys", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("$count", style = MaterialTheme.typography.headlineSmall, color = cat.tint.ink)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}
