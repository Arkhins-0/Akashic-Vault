package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.dev.CellState
import com.arkhins.akashic.dev.KeyCell
import com.arkhins.akashic.dev.KeyColumn
import com.arkhins.akashic.dev.KeyGrid
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.KeyRow
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.EnvFile

private val MAP_COL = 78.dp
private val MAP_HEAD = 58.dp
private val MAP_ROW = 48.dp

private val CellState.words: String get() = when (this) {
    CellState.SAME -> "Has it"
    CellState.HIDDEN -> "Has it, value hidden"
    CellState.DIFFERENT -> "Different value"
    CellState.LOCAL -> "Only here"
    CellState.RENAMED -> "Other name"
    CellState.MISSING -> "Missing"
    CellState.NOT_NEEDED -> "Not needed"
    CellState.MAYBE_LOCAL -> "Only here?"
    CellState.NONE -> "Not there"
}

/** A column said in full, for the pull-up: "Vercel · Production", "GitHub Actions", ".env.prod". */
private fun KeyColumn.full(): String = when (service) {
    Service.VERCEL -> "Vercel · $label"
    Service.GITHUB -> if (label == "Actions") "GitHub Actions" else "GitHub · $label"
    else -> label
}

/** The keys of a project or an app as maps: one for each app when there are several, named by it. */
internal fun keyGrids(rows: List<KeyRow>, sets: List<EnvFile>): List<Pair<String, KeyGrid>> =
    rows.groupBy { it.where }.map { (where, list) -> where to KeyMap.grid(list, sets) }

/** The way into the map from a project's or an app's page: how many keys there are, and how many need a look. */
@Composable
internal fun KeyMapLink(state: AppState, rows: List<KeyRow>, sets: List<EnvFile>, title: String, projectId: String = "") {
    if (rows.isEmpty()) return
    val look = remember(rows, sets) { keyGrids(rows, sets).sumOf { (_, g) -> g.rows.count(g::needsLook) } }
    Section("Values across places")
    Group {
        row {
            LinkRow(
                Icons.Rounded.GridOn, if (look > 0) Tint.DANGER else Tint.PROJECT, "Value map",
                "${rows.size} ${if (rows.size == 1) "value" else "values"} · " + when (look) { 0 -> "all in line"; 1 -> "1 needs a look"; else -> "$look need a look" },
                value = if (look > 0) "$look" else null,
            ) { state.push(Screen.KeyMapView(sets.map { it.id }, title, projectId)) }
        }
    }
}

/**
 * Every key of a project or an app down the side, every place across the top, and a mark where
 * they meet: there, there under another name, different, missing, or only for this computer.
 */
@Composable
fun KeyMapScreen(state: AppState, ids: List<String>, title: String, projectId: String) {
    val all by state.vault.envFiles.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val sets = remember(all, ids) { all.filter { it.id in ids } }
    val project = projects.firstOrNull { it.id == projectId }
    val grids = remember(sets, project) { keyGrids(if (project != null) KeyMap.forProject(project, sets) else KeyMap.build(sets), sets) }
    var where by remember { mutableStateOf<String?>(null) }
    val shown = grids.firstOrNull { it.first == where } ?: grids.firstOrNull()
    var onlyLook by remember { mutableStateOf<Boolean?>(null) }
    var open by remember { mutableStateOf<KeyRow?>(null) }

    Page {
        TopBar({ state.pop() })
        DetailHeader(title, "Value map", "Each name, and every place that holds it", Tint.PROJECT) { TintTile(Icons.Rounded.GridOn, Tint.PROJECT, 84.dp) }
        if (shown == null) SoftNote("No values here yet.", Tint.NEUTRAL, Icons.Rounded.Info)
        else {
            val grid = shown.second
            val look = grid.rows.count(grid::needsLook)
            val only = look > 0 && (onlyLook ?: true)
            if (grids.size > 1) ChipRow(FormPadding.padding(bottom = 8.dp)) {
                grids.forEach { (w, g) -> Chip(w, if (g.rows.any(g::needsLook)) Tint.DANGER else Tint.PROJECT, selected = w == shown.first, onClick = { where = w }) }
            }
            if (look > 0) ChipRow(FormPadding.padding(bottom = 8.dp)) {
                Chip("Need a look $look", Tint.DANGER, selected = only, onClick = { onlyLook = true })
                Chip("All ${grid.rows.size}", Tint.PROJECT, selected = !only, onClick = { onlyLook = false })
            } else SoftNote("${grid.rows.size} ${if (grid.rows.size == 1) "key" else "keys"}, all in line", Tint.ENV, Icons.Rounded.CheckCircle)
            val rows = if (only) grid.rows.filter(grid::needsLook) else grid.rows
            KeyGridCard(grid, rows, sets, onKey = { open = it }) { state.push(Screen.EnvView(it)) }
            KeyLegend(remember(grid, rows) { rows.flatMap { r -> grid.columns.map { grid.cell(r, it).state } }.toSet() })
        }
    }
    val grid = shown?.second
    val row = open
    if (grid != null && row != null) KeySheet(
        row, grid, sets, { open = null },
        // "Not needed here" is kept on the place itself, so it goes wherever the vault goes.
        onNeed = { col, needed ->
            all.firstOrNull { it.id == col.setId }?.let { s ->
                val rest = s.notNeeded.filterNot { it.equals(row.key, true) }
                state.vault.saveEnv(s.copy(notNeeded = if (needed) rest else rest + row.key))
            }
        },
    ) { state.push(Screen.EnvView(it)) }
}

/** The mark for what a place holds. */
@Composable
private fun CellMark(state: CellState, size: Dp = 20.dp) {
    val c = MaterialTheme.colorScheme
    when (state) {
        CellState.SAME -> Icon(Icons.Rounded.CheckCircle, state.words, Modifier.size(size), tint = Tint.ENV.color)
        CellState.HIDDEN -> Icon(Icons.Rounded.CheckCircleOutline, state.words, Modifier.size(size), tint = Tint.ENV.color)
        CellState.DIFFERENT -> Box(Modifier.size(size).clip(CircleShape).background(Tint.DANGER.color), contentAlignment = Alignment.Center) {
            Text("≠", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
        CellState.LOCAL -> Icon(Icons.Rounded.Computer, state.words, Modifier.size(size), tint = c.onSurfaceVariant)
        CellState.RENAMED -> Icon(Icons.Rounded.SwapHoriz, state.words, Modifier.size(size + 2.dp), tint = Tint.API.ink)
        CellState.MISSING -> Icon(Icons.Rounded.ErrorOutline, state.words, Modifier.size(size), tint = Tint.DANGER.color)
        CellState.NOT_NEEDED -> Icon(Icons.Rounded.RemoveCircleOutline, state.words, Modifier.size(size), tint = c.outline)
        CellState.MAYBE_LOCAL -> Icon(Icons.Rounded.Computer, state.words, Modifier.size(size), tint = c.outline)
        CellState.NONE -> Box(Modifier.size(5.dp).clip(CircleShape).background(c.outlineVariant))
    }
}

/**
 * The map itself. The names stay put on the left while the places scroll sideways; a narrow map
 * is spread over the card. A name opens what each place holds; a mark or a place opens that set.
 */
@Composable
internal fun KeyGridCard(grid: KeyGrid, rows: List<KeyRow>, sets: List<EnvFile>, onKey: (KeyRow) -> Unit, onOpen: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val line = c.outlineVariant.copy(alpha = 0.6f)
    val scroll = rememberScrollState()
    val byId = remember(sets) { sets.associateBy { it.id } }
    val columns = grid.columns

    BoxWithConstraints(FormPadding.padding(vertical = 4.dp).fillMaxWidth().growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())) {
        val nameWidth = if (maxWidth < 340.dp) 128.dp else 150.dp
        val room = maxWidth - nameWidth
        val width = if (columns.isNotEmpty() && MAP_COL * columns.size < room) room / columns.size else MAP_COL
        Row {
            Column(Modifier.width(nameWidth)) {
                Box(Modifier.fillMaxWidth().height(MAP_HEAD).background(Tint.PROJECT.soft).padding(start = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Text("${rows.size} ${if (rows.size == 1) "key" else "keys"}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Tint.PROJECT.ink)
                }
                rows.forEach { r ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                    Box(Modifier.fillMaxWidth().height(MAP_ROW).clickable { onKey(r) }.padding(start = 14.dp, end = 6.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            r.key, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = if (grid.needsLook(r)) Tint.DANGER.ink else c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f).horizontalScroll(scroll)) {
                Row(Modifier.height(MAP_HEAD).background(Tint.PROJECT.soft)) {
                    columns.forEach { col ->
                        Column(
                            Modifier.width(width).fillMaxHeight().clickable { onOpen(col.setId) }.padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(byId[col.setId]?.symbol() ?: col.service.icon(), null, Modifier.size(18.dp), tint = c.onSurface)
                            Spacer(Modifier.height(4.dp))
                            // A long file name breaks after a dot: "local." over "properties".
                            Text(
                                col.label.replace(".", ".\u200B").removePrefix("\u200B"), style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp), color = c.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                rows.forEach { r ->
                    Box(Modifier.width(width * columns.size).height(1.dp).background(line))
                    Row(Modifier.height(MAP_ROW)) {
                        columns.forEach { col ->
                            val cell = grid.cell(r, col)
                            Box(
                                Modifier.width(width).fillMaxHeight().then(if (cell.state == CellState.NONE) Modifier else Modifier.clickable { onOpen(col.setId) }),
                                contentAlignment = Alignment.Center,
                            ) { CellMark(cell.state) }
                        }
                    }
                }
            }
        }
        // More places to the right: the rows fade out at the edge until the last one is reached.
        if (scroll.canScrollForward && rows.isNotEmpty()) Box(Modifier.matchParentSize().padding(top = MAP_HEAD)) {
            Box(Modifier.align(Alignment.CenterEnd).width(28.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(cardColor().copy(alpha = 0f), cardColor()))))
        }
    }
}

/** What the marks on the map mean: only the ones that are on it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeyLegend(states: Set<CellState>) {
    FlowRow(
        FormPadding.padding(start = 8.dp, end = 8.dp, top = 12.dp).sinkAway().fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CellState.entries.filter { it in states && it != CellState.NONE }.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                CellMark(s, 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(s.words, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A safe look at a value: its end when it is a secret long enough to tell apart, its start when it is plain. */
private fun KeyCell.tail(): String {
    val p = place ?: return ""
    val v = p.value.trim()
    return when {
        v.isEmpty() -> ""
        !p.secret -> if (v.length > 14) v.take(13) + "…" else v
        v.length > 8 -> "••" + v.takeLast(4)
        else -> "••••"
    }
}

/**
 * [value] with what differs from [other] marked: what both start and end with stays plain, the
 * part between is red. Plain when there is nothing to hold it against.
 */
private fun differingPart(value: String, other: String?, red: Color): androidx.compose.ui.text.AnnotatedString {
    if (other == null) return androidx.compose.ui.text.AnnotatedString(value)
    var start = 0
    while (start < value.length && start < other.length && value[start] == other[start]) start++
    var end = 0
    while (end < value.length - start && end < other.length - start && value[value.length - 1 - end] == other[other.length - 1 - end]) end++
    val mark = androidx.compose.ui.text.SpanStyle(color = red, fontWeight = FontWeight.Bold, background = red.copy(alpha = 0.14f))
    return androidx.compose.ui.text.buildAnnotatedString {
        append(value.substring(0, start))
        val middle = value.substring(start, value.length - end)
        // Nothing of its own between: the other one has more there, so mark where it goes.
        if (middle.isEmpty()) withStyle(mark) { append("‸") } else withStyle(mark) { append(middle) }
        append(value.substring(value.length - end))
    }
}

/** One key, place by place: what each holds, in words, with the end of the value so two can be told apart. */
@Composable
internal fun KeyPlaces(
    row: KeyRow, grid: KeyGrid, sets: List<EnvFile>,
    /** Says a place does or doesn't need this key; null where that can't be changed. */
    onNeed: ((KeyColumn, needed: Boolean) -> Unit)? = null,
    /** Only the places in one of these states, for a short list on a value's own page; null for all of them. */
    only: Set<CellState>? = null,
    onOpen: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val byId = remember(sets) { sets.associateBy { it.id } }
    val cells = grid.columns.map { it to grid.cell(row, it) }.filter { only == null || it.second.state in only }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    // The places whose values are shown whole, side by side to compare: a tap on a value's end shows
    // or hides it, and they all hide again by themselves.
    var shown by remember(row.key) { mutableStateOf(setOf<String>()) }
    androidx.compose.runtime.LaunchedEffect(shown) { if (shown.isNotEmpty()) { kotlinx.coroutines.delay(30_000); shown = emptySet() } }
    val open = cells.filter { it.first.id in shown }.map { it.second.place?.value?.trim().orEmpty() }.filter { it.isNotEmpty() }
    cells.filter { it.second.state != CellState.NONE }.forEach { (col, cell) ->
        val whole = cell.place?.value?.trim().orEmpty()
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            // The place's name opens its page; the value beside it only shows itself.
            Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onOpen(col.setId) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TintTile(byId[col.setId]?.symbol() ?: col.service.icon(), col.service.tint, 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(col.full(), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when (cell.state) {
                        CellState.RENAMED -> "Same value, as ${cell.otherName}"
                        CellState.HIDDEN -> if (col.service == Service.ENV) "Has the name, no value yet" else "Has it. The value can't be read back"
                        CellState.LOCAL -> "Only for this computer"
                        CellState.MAYBE_LOCAL -> "Not here. The name reads like one for this computer only"
                        CellState.MISSING -> "Missing here"
                        CellState.NOT_NEEDED -> "You said it isn't needed here"
                        else -> cell.state.words + when { cell.place?.githubOnly == true -> " · for GitHub only"; cell.place?.hostingOnly == true -> " · for Vercel only"; else -> "" }
                    },
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (cell.state == CellState.DIFFERENT || cell.state == CellState.MISSING) Tint.DANGER.ink else c.onSurfaceVariant,
                )
            }
            }
            if (whole.isNotEmpty()) Text(
                cell.tail(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = if (col.id in shown) c.primary else c.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = if (col.id in shown) "Hide the value" else "Show the value") {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    shown = if (col.id in shown) shown - col.id else shown + col.id
                }.padding(horizontal = 8.dp, vertical = 12.dp),
            )
            // A key that is missing only because it belongs elsewhere (a signing password, for GitHub Actions alone): say so once.
            if (onNeed != null && (cell.state == CellState.MISSING || cell.state == CellState.NOT_NEEDED)) {
                val missing = cell.state == CellState.MISSING
                Text(
                    if (missing) "Not needed" else "Undo", style = MaterialTheme.typography.labelLarge, color = if (missing) Tint.PROJECT.ink else c.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp).clip(RoundedCornerShape(50)).background(if (missing) Tint.PROJECT.soft else c.surfaceContainerHigh)
                        .clickable { onNeed(col, !missing) }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            CellMark(cell.state)
        }
        if (col.id in shown && whole.isNotEmpty()) Text(
            // Against another open value that differs: the part that isn't the same, in red.
            differingPart(whole, open.firstOrNull { com.arkhins.akashic.dev.sameValueKey(it) != com.arkhins.akashic.dev.sameValueKey(whole) }, Tint.DANGER.color), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.onSurface,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerHigh).padding(12.dp),
        )
    }
    val absent = cells.filter { it.second.state == CellState.NONE }.map { it.first.full() }
    if (absent.isNotEmpty()) Text("Not in " + absent.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = c.outline, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun KeySheet(row: KeyRow, grid: KeyGrid, sets: List<EnvFile>, onDismiss: () -> Unit, onNeed: (KeyColumn, Boolean) -> Unit, onOpen: (String) -> Unit) {
    KitSheet(row.key, if (grid.needsLook(row)) Tint.DANGER else Tint.PROJECT, Icons.Rounded.Key, onDismiss) { close ->
        KeyPlaces(row, grid, sets, onNeed) { id -> close { onOpen(id) } }
    }
}
