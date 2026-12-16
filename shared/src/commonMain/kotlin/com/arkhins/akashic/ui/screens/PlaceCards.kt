package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.ui.semantics.contentDescription

import androidx.compose.ui.semantics.semantics

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import com.arkhins.akashic.ui.components.Brands
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SyncRow
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.EnvFile

/*
 * The one pattern every project, app, Vercel and GitHub page is drawn with:
 *
 *   Layer header      "Hosting · where it runs"            what kind of place follows
 *   └─ Place card     Vercel · zz-app            ⋯         one real thing: a repo, a Vercel project, a file
 *      └─ Tiles       [Production 5] [Preview 5] [+]       its environments; a tile opens the values
 *
 * So the eye always reads layer → place → environment, and the values are one tap further.
 */

/** A short state under a tile or beside a place's name: "In sync", "2 changed", "Ready". */
class TileState(val word: String, val tint: Tint)

/** One environment, stage or app of a place: its name, how many values, and how it stands. */
class EnvTile(
    val title: String, val count: Int, val unit: String, val state: TileState? = null, val icon: ImageVector? = null,
    /** Opens the compare pull-up for a set that syncs; shown as a small button beside the state. */
    val onCompare: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

/** The picture for a kind of Firebase app: Android's robot, Apple's apple, </> for the web, a server. Null for anything else. */
fun firebaseAppIcon(app: String): ImageVector? = when (app) {
    "android" -> Brands.Android; "ios" -> Brands.Apple; "web" -> Icons.Rounded.Code; "admin" -> Icons.Rounded.Dns
    else -> null
}

/** A Firebase app's platform picture; null for every other set. */
fun EnvFile.osIcon(): ImageVector? = if (serviceKind == Service.FIREBASE) firebaseAppIcon(environment) else null

/** One thing a place's "⋯" menu does. */
class PlaceAction(val icon: ImageVector, val label: String, val detail: String? = null, val danger: Boolean = false, val run: () -> Unit)

/** The word after a tile's number: the same one for every kind of set, so two tiles side by side count the same thing. */
fun EnvFile.unitWord(): String = if (entries.size == 1) "value" else "values"

/** How a syncing set stands with its service, from what it last saw; null for sets that don't sync. */
fun EnvFile.tileState(): TileState? {
    if (!syncs()) return null
    // The last look at the service; before any look, the copy from the last sync, so a value changed here still shows.
    val there = seen ?: synced ?: return TileState("Not synced yet", Tint.NEUTRAL)
    val rows = RemoteSync.rows(entries, synced, there.values, syncInclude(this), syncFold(this))
    if (synced == null && rows.none { it.moves }) return TileState("Not synced yet", Tint.NEUTRAL)
    return syncTileState(rows, synced == null, RemoteSync.emptyNames(entries, syncInclude(this)).size)
}

/**
 * The words for a set held against its service's values: the same on a tile as on the set's own
 * page. A value changed here, one changed there and one only on one side all count.
 */
fun syncTileState(rows: List<SyncRow>, never: Boolean, empty: Int): TileState {
    val stands = RemoteSync.standing(rows, never)
    return when {
        stands != null -> TileState(stands.first, if (stands.second) Tint.DANGER else Tint.API)
        empty > 0 -> TileState("$empty to paste", Tint.API)
        else -> TileState("In sync", Tint.ENV)
    }
}

/** The set as a tile named [title]; tapping opens it. With [compare], a set that syncs gets the button for its compare pull-up. */
fun EnvFile.tile(title: String, compare: ((String) -> Unit)? = null, open: (String) -> Unit) =
    EnvTile(title, entries.size, unitWord(), tileState(), osIcon(), if (compare != null && syncs()) ({ compare(id) }) else null) { open(id) }

/** A layer of a page: a small symbol, its name and a few quiet words, with room for an add button. */
@Composable
fun LayerHeader(icon: ImageVector, tint: Tint, title: String, caption: String? = null, trailing: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 22.dp, bottom = 8.dp).sinkAway(), verticalAlignment = Alignment.CenterVertically) {
        TintTile(icon, tint, 28.dp)
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.onSurface)
        if (caption != null) {
            Text("  ·  $caption", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        } else Spacer(Modifier.weight(1f))
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

/** A plain card for a grid of tiles that has no place header of its own. */
@Composable
fun TileCard(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor()).padding(12.dp)) { content() }
}

/** Tiles two to a row; with [onAdd], a slim bar under them that adds another. A tile alone on its row takes the whole of it. */
@Composable
fun EnvTileGrid(tiles: List<EnvTile>, tint: Tint, modifier: Modifier = Modifier, addLabel: String? = null, onAdd: (() -> Unit)? = null, get: GetAction? = null) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    // null stands for the add bar, always on a row of its own: never an empty tile as big as a real one.
    val rows: List<List<EnvTile?>> = tiles.chunked(2) + if (onAdd != null) listOf(listOf(null)) else emptyList()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Above the tiles while there are none, so the quick way in is the first thing on the card; under them after.
        if (get != null && tiles.isEmpty()) GetBar(get, tint)
        rows.forEachIndexed { i, pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { t ->
                    val shape = RoundedCornerShape(14.dp)
                    if (t == null) {
                        val alone = pair.size == 1
                        Row(
                            Modifier.weight(1f).fillMaxHeight().heightIn(min = if (alone) 44.dp else 0.dp).clip(shape).border(1.dp, c.outlineVariant, shape)
                                .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onAdd?.invoke() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.Add, addLabel ?: "Add", Modifier.size(20.dp), tint = c.onSurfaceVariant)
                            if (alone && addLabel != null) {
                                Spacer(Modifier.width(8.dp))
                                Text(addLabel, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                            }
                        }
                    } else {
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(shape).background(tint.soft)
                                .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); t.onClick() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                t.icon?.let { Icon(it, null, Modifier.size(17.dp), tint = tint.ink); Spacer(Modifier.width(7.dp)) }
                                Text(t.title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.weight(1f))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("${t.count}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = tint.ink)
                                Spacer(Modifier.width(5.dp))
                                Text(t.unit, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
                            }
                            t.state?.let { st ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(7.dp).background(st.tint.color, CircleShape))
                                    Spacer(Modifier.width(6.dp))
                                    Text(st.word, style = MaterialTheme.typography.labelMedium, color = st.tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    // Here against the service, side by side, without opening the set.
                                    t.onCompare?.let { compare ->
                                        Box(
                                            Modifier.size(30.dp).clip(CircleShape).background(cardColor())
                                                .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); compare() },
                                            contentAlignment = Alignment.Center,
                                        ) { Icon(Icons.AutoMirrored.Rounded.CompareArrows, "Compare ${t.title}", Modifier.size(17.dp), tint = st.tint.ink) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // After the last tile, before the add bar.
            if (get != null && tiles.isNotEmpty() && i == (tiles.size + 1) / 2 - 1) GetBar(get, tint)
        }
    }
}

/** "Get from GitHub": reads what the signed-in account holds for this place and offers to keep it. */
@Composable
private fun GetBar(get: GetAction, tint: Tint) {
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).background(tint.soft)
            .clickable(enabled = !get.busy) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); get.run() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (get.busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = tint.color)
        else Icon(Icons.Rounded.CloudDownload, null, Modifier.size(20.dp), tint = tint.ink)
        Spacer(Modifier.width(8.dp))
        Text(if (get.busy) "Reading…" else get.label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One real place and what's in it: its kind over its name (Vercel · Ready / zz-app), a "⋯" menu
 * for what can be done to it (open, add, remove), and its environments as tiles.
 */
@Composable
fun PlaceCard(
    kind: String,
    name: String,
    tint: Tint,
    tile: @Composable () -> Unit,
    tiles: List<EnvTile>,
    status: TileState? = null,
    addLabel: String? = null,
    onAdd: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
    menu: List<PlaceAction> = emptyList(),
    /** Reads this place from its service, where the app is signed in to it. */
    get: GetAction? = null,
) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    var showMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onOpen != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onOpen() } else Modifier)
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tile()
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(kind, style = MaterialTheme.typography.labelMedium, color = tint.ink, maxLines = 1)
                    if (status != null) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(7.dp).background(status.tint.color, CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text(status.word, style = MaterialTheme.typography.labelMedium, color = status.tint.ink, maxLines = 1)
                    }
                }
                Text(name, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (menu.isNotEmpty()) IconButton({ showMenu = true }) { Icon(Icons.Rounded.MoreHoriz, "More for $name", tint = c.onSurfaceVariant) }
            else Spacer(Modifier.width(10.dp))
        }
        EnvTileGrid(tiles, tint, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), addLabel, onAdd, get)
    }
    if (showMenu) {
        KitSheet(name, tint, Icons.Rounded.MoreHoriz, onDismiss = { showMenu = false }) { close ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cardColor())) {
                menu.forEachIndexed { i, a ->
                    if (i > 0) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(c.outlineVariant))
                    LinkRow(a.icon, tint, a.label, a.detail, danger = a.danger) { close { a.run() } }
                }
            }
        }
    }
}

/** What an app holds, as small symbols with numbers: GitHub 10 · Vercel 10 · .env 8. */
@Composable
fun PlaceStrip(cells: List<Triple<ImageVector, Tint, Int>>) {
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // A place with nothing in it gets no chip: a 0 says nothing worth the room.
        cells.filter { it.third > 0 }.take(6).forEach { (icon, tint, n) ->
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(tint.soft).padding(horizontal = 8.dp, vertical = 5.dp)
                    .semantics(mergeDescendants = true) { contentDescription = if (n == 1) "1 item" else "$n items" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, Modifier.size(15.dp), tint = tint.ink)
                Spacer(Modifier.width(5.dp))
                Text("$n", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint.ink)
            }
        }
    }
}
