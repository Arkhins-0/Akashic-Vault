package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import androidx.compose.material.icons.rounded.Image

import com.arkhins.akashic.vault.hasVercel
import com.arkhins.akashic.dev.ProjectTree
import com.arkhins.akashic.dev.AppNode
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.components.PillAction
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.vault.allRepos
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.arkhins.akashic.ui.components.cardColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Inspection
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.BrandDisc
import com.arkhins.akashic.ui.components.IconPreview
import com.arkhins.akashic.ui.components.IconSheet
import com.arkhins.akashic.ui.components.IconView
import com.arkhins.akashic.ui.components.rememberLogo
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.arkhins.akashic.ui.components.ItemIcon
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.softCard
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.dev.Place
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.ui.components.Brands
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.DriveFileMove

/** The colour each kind of set is known by. */
val Service.tint: Tint get() = when (this) {
    Service.ENV -> Tint.ENV
    // Every other set is a cloud config; the service's own logo tells them apart.
    else -> Tint.CLOUD
}

/**
 * The big tile in an item's header: its uploaded icon, or its symbol on its colour. A tap pulls
 * the picture up large. Where the item is being edited ([onChange]) a small badge says the picture
 * can be changed: the badge opens the chooser, and the large picture offers Change and Remove.
 * With [platform], an uploaded picture also wears the logo of the service [name] is, small, at its
 * bottom right.
 */
@Composable
fun HeaderTile(state: AppState, iconId: String, name: String, tint: Tint, fallback: ImageVector?, size: Dp = 84.dp, platform: Boolean = false, onChange: ((String) -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    // Where the tile is in the window, for the large picture to grow from. Not state: it is only read on a tap.
    val bounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    Box(Modifier.size(size + 6.dp), contentAlignment = Alignment.TopStart) {
        Box(
            Modifier.size(size).onGloballyPositioned { bounds[0] = it.boundsInRoot() }.clip(RoundedCornerShape(size * 0.29f)).clickable(onClickLabel = "Open the picture") {
                // Nothing chosen yet while editing: straight to choosing.
                if (onChange != null && iconId.isEmpty()) open = true
                else IconPreview.show(IconView(
                    iconId, name, tint, fallback, bounds[0],
                    onChange = if (onChange != null) ({ open = true }) else null,
                    onRemove = if (onChange != null) ({ onChange("") }) else null,
                ))
            },
        ) { ItemIcon(state, iconId, name, size, fallback, tint) }
        val mark = if (platform && onChange == null) rememberLogo(state, iconId, name).let { if (it.bitmap != null) it.platform else null } else null
        if (mark != null) {
            val disc = size * 0.36f
            Box(Modifier.align(Alignment.BottomEnd).size(disc).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(3.dp)) {
                BrandDisc(mark, disc - 6.dp)
            }
        }
        // The badge says a picture can be set. Once one is, a tap on the picture itself offers to change it.
        if (onChange != null && iconId.isEmpty()) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(3.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { open = true },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Image, "Change icon", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurface) }
        }
    }
    if (open && onChange != null) IconSheet(state, iconId, name, fallback, onChange) { open = false }
}

/** One step of a [PathBar]. */
class PathStep(val icon: ImageVector, val text: String, val tint: Tint, val onClick: (() -> Unit)? = null)

/** Where something sits, as one line of steps (Project › App › Vercel · Production), each a tap away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PathBar(steps: List<PathStep>, trailing: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, st ->
                if (i > 0) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp).align(Alignment.CenterVertically), tint = c.outline)
                PathPart(st.icon, st.text, st.tint, st.onClick)
            }
        }
        trailing?.invoke()
    }
}

/** The project tree of [projectId] as the screens see it, with the connected Vercel projects placed. */
@Composable
fun rememberTree(state: AppState, projectId: String): ProjectTree? {
    val projects by state.vault.projects.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    val live = rememberVercelProjects(state)
    val p = projects.firstOrNull { it.id == projectId } ?: return null
    return remember(p, envs, keystores, keys, live) {
        val linked = live.filter { p.hasVercel(it.name) }
        ProjectTrees.build(p, envs, keystores, keys, linked.associate { it.name.lowercase() to it.repo }, live.associate { it.id to it.name })
    }
}

/** Project › App steps for [node] of [p] (or Project › Shared when [node] is null). */
fun appSteps(state: AppState, p: ProjectItem, node: AppNode?): List<PathStep> = listOf(
    PathStep(Icons.Rounded.Folder, p.name, Tint.PROJECT) { state.push(Screen.ProjectView(p.id)) },
    if (node != null) PathStep(if (node.repo.isNotBlank()) Brands.GitHub else Icons.Rounded.Apps, node.name, Tint.NEUTRAL) { state.push(Screen.RepoView(p.id, node.id)) }
    else PathStep(Icons.Rounded.Public, "Shared", Tint.NEUTRAL, null),
)

/**
 * Where an item sits: its project, then the app it's in (or Shared), each a tap away, and a
 * button to move it. [itemId] finds the app the tree puts it in.
 */
@Composable
fun PlaceRow(state: AppState, place: Place, defaultRepo: (ProjectItem) -> String, itemId: String = "", onChange: (Place) -> Unit) {
    val projects by state.vault.projects.collectAsState()
    val p = projects.firstOrNull { it.id == place.projectId }
    val tree = rememberTree(state, place.projectId)
    val node = tree?.apps?.firstOrNull { n -> n.sets.any { it.id == itemId } || n.keystores.any { it.id == itemId } || n.apiKeys.any { it.id == itemId } }
    var moving by remember { mutableStateOf(false) }
    val steps = if (p == null) listOf(PathStep(Icons.Rounded.Folder, "No project", Tint.NEUTRAL)) else appSteps(state, p, node)
    PathBar(steps) {
        if (projects.isNotEmpty()) {
            IconButton({ moving = true }) { Icon(Icons.Rounded.DriveFileMove, if (p == null) "Put in a project" else "Move", Modifier.size(22.dp), tint = Tint.PROJECT.ink) }
        }
    }
    if (moving) ChoosePlaceSheet(projects, place, defaultRepo, onDismiss = { moving = false }, onPick = onChange)
}

/** One step of a path: a small icon and a name on a soft pill, tappable when it leads somewhere. */
@Composable
private fun PathPart(icon: ImageVector, text: String, tint: Tint, onClick: (() -> Unit)?) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(tint.soft)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint.ink)
        Spacer(Modifier.size(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Where a set, keystore or key sits now, as the project tree places it. */
@Composable
fun placeOf(state: AppState, set: EnvFile): Place = placeIn(state, set.projectId) { ProjectTrees.repoOf(it, set) }
@Composable
fun placeOf(state: AppState, ks: KeystoreItem): Place = placeIn(state, ks.projectId) { ProjectTrees.repoOf(it, ks) }
@Composable
fun placeOf(state: AppState, key: ApiKeyItem): Place = placeIn(state, key.projectId) { ProjectTrees.repoOf(it, key) }

@Composable
private fun placeIn(state: AppState, projectId: String, repo: (ProjectItem) -> String): Place {
    val projects by state.vault.projects.collectAsState()
    return projects.firstOrNull { it.id == projectId }?.let { Place(it.id, repo(it)) } ?: Place("")
}

/** Pick a project, then (when it has repos) one of them or the whole project. */
@Composable
fun ChoosePlaceSheet(projects: List<ProjectItem>, current: Place, defaultRepo: (ProjectItem) -> String, onDismiss: () -> Unit, onPick: (Place) -> Unit) {
    var inProject by remember { mutableStateOf<ProjectItem?>(null) }
    val chosen = inProject
    KitSheet(chosen?.let { "Where in ${it.name}" } ?: "Project", Tint.PROJECT, Icons.Rounded.Folder, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (chosen == null) {
                projects.forEach { p ->
                    ChoiceRow(p.name, p.allRepos.joinToString(" · ").ifBlank { "No repos" }, p.id == current.projectId, Tint.PROJECT) {
                        if (p.allRepos.isEmpty()) close { onPick(Place(p.id)) } else inProject = p
                    }
                }
                ChoiceRow("No project", "Keep it on its own", !current.inProject, Tint.NEUTRAL, icon = Icons.Rounded.LinkOff) { close { onPick(Place("")) } }
            } else {
                val here = chosen.id == current.projectId
                val suggested = if (here) current.repo else defaultRepo(chosen)
                chosen.allRepos.forEach { r ->
                    ChoiceRow(r, "A repo of ${chosen.name}", r.equals(suggested, true), Tint.NEUTRAL, icon = Brands.GitHub) { close { onPick(Place(chosen.id, r)) } }
                }
                ChoiceRow("Shared", "Not tied to one app", suggested.isEmpty(), Tint.PROJECT, icon = Icons.Rounded.Public) { close { onPick(Place(chosen.id, "")) } }
                TextButton({ inProject = null }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Other projects", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

/** One option in a choice sheet: filled with the soft colour and ticked when picked. */
@Composable
fun ChoiceRow(title: String, detail: String?, selected: Boolean, tint: Tint, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (selected) Modifier.softCard(tint, shape) else Modifier.clip(shape).border(1.dp, c.outlineVariant, shape))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = if (selected) tint.color else c.onSurfaceVariant); Spacer(Modifier.size(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Rounded.Check, "Picked", Modifier.size(22.dp), tint = tint.color)
    }
}

/** Plain notes in a card. */
@Composable
fun NotesCard(notes: String) {
    if (notes.isBlank()) return
    Text(
        notes, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
    )
}

/**
 * What's inside a value (a service account, JWT, keystore…), under the value in its row.
 * The details show only when [shown]; the kind always does.
 */
@Composable
fun InspectionBlock(ins: Inspection, tint: Tint, shown: Boolean, onCopy: (label: String, value: String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(ins.kind, tint)
            if (ins.base64) Chip("Base64")
        }
        if (shown && ins.details.isNotEmpty()) {
            Column(
                Modifier.padding(top = 8.dp).fillMaxWidth().softCard(tint, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ins.details.forEach { (k, v) ->
                    Row {
                        Text(k, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.weight(0.36f))
                        Text(v, style = MaterialTheme.typography.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = c.onSurface, modifier = Modifier.weight(0.64f))
                    }
                }
            }
        }
        val decoded = ins.decodedText
        val b64 = ins.asBase64
        if (decoded != null || b64 != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (decoded != null) Chip("Copy decoded", tint, onClick = { onCopy("Decoded value", decoded) })
                if (b64 != null) Chip("Copy as base64", tint, onClick = { onCopy("Base64", b64) })
            }
        }
    }
}

/**
 * The main secret of an item, big on its own card: what it's called, the value (dots or the short
 * form until shown), and Copy and Show as pills. A tap on the card copies.
 */
@Composable
fun SecretHero(
    label: String,
    value: String,
    masked: String,
    shown: Boolean,
    tint: Tint,
    icon: ImageVector = Icons.Rounded.Key,
    /** True when the label is a variable name such as OPENAI_API_KEY. */
    monoLabel: Boolean = false,
    onToggle: () -> Unit,
    onCopy: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(26.dp)).background(cardColor())
            .clickable(onClick = onCopy).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintTile(icon, tint, 44.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(label, style = if (monoLabel) MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.labelLarge, color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    if (shown) value else masked,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontSize = if (shown && value.length > 28) 15.sp else 20.sp, lineHeight = if (shown && value.length > 28) 21.sp else 26.sp),
                    color = c.onSurface, maxLines = if (shown) 8 else 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillAction(Icons.Rounded.ContentCopy, "Copy", tint, Modifier.weight(1f), onCopy)
            PillAction(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show", Tint.NEUTRAL, Modifier.weight(1f), onToggle)
        }
    }
}
