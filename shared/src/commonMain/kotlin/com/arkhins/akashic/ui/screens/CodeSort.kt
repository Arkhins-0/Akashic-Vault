package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.components.rememberLogo

/** How the Codes tab orders its platforms. [id] is what the settings keep; [short] is the word on the button. */
enum class CodeSort(val id: String, val short: String, val title: String, val detail: String, val icon: ImageVector) {
    ADDED("", "Added", "As added", "The first you added comes first", Icons.Rounded.Schedule),
    AZ("az", "A–Z", "A to Z", "By name", Icons.Rounded.ArrowDownward),
    ZA("za", "Z–A", "Z to A", "By name, backwards", Icons.Rounded.ArrowUpward),
    MINE("mine", "Mine", "My order", "Drag them where you want them", Icons.Rounded.SwapVert);

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } ?: ADDED }
}

/**
 * [stacks] (as added) in the order asked for. For [CodeSort.MINE], [order] is the ids of the codes
 * as the user arranged them: a platform sits where the first of its accounts is, and one arranged
 * never (added since) comes after the rest, as added.
 */
internal fun sortStacks(stacks: List<CodeStack>, sort: CodeSort, order: List<String>): List<CodeStack> = when (sort) {
    CodeSort.ADDED -> stacks
    CodeSort.AZ -> stacks.sortedBy { it.name.lowercase() }
    CodeSort.ZA -> stacks.sortedByDescending { it.name.lowercase() }
    CodeSort.MINE -> {
        val place = order.withIndex().associate { (i, id) -> id to i }
        stacks.sortedBy { s -> s.accounts.minOf { place[it.id] ?: Int.MAX_VALUE } }
    }
}

/** The sort button beside "All codes": the sort mark and the order in use, in a word. */
@Composable
internal fun SortButton(sort: CodeSort, onClick: () -> Unit) = SortButton(sort.short, onClick)

/** A sort button for any list: the sort mark and the order in use, in a word. */
@Composable
internal fun SortButton(short: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(cardColor()).clickable(onClickLabel = "Sort", onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Rounded.Sort, "Sort", Modifier.size(18.dp), tint = c.onSurface)
        Spacer(Modifier.width(6.dp))
        Text(short, style = MaterialTheme.typography.labelLarge, color = c.onSurface, maxLines = 1)
    }
}

/**
 * The sort sheet: the four orders, the one in use ticked. "My order" turns the sheet into the list
 * of platforms, each with a handle at its right to drag it up or down.
 */
@Composable
internal fun SortSheet(state: AppState, /** Open on the list to drag, not on the four orders. */ startArranging: Boolean = false, onDismiss: () -> Unit) {
    val entries by state.vault.entries.collectAsState()
    val settings by state.settings.state.collectAsState()
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    val sort = CodeSort.of(settings.codesSort)
    var arranging by remember { mutableStateOf(startArranging) }

    KitSheet(if (arranging) "My order" else "Sort", Tint.CODE, if (arranging) Icons.Rounded.SwapVert else Icons.AutoMirrored.Rounded.Sort, onDismiss, subtitle = if (arranging) "Drag a handle up or down" else null) { close ->
        if (!arranging) {
            CodeSort.entries.forEach { s ->
                val on = s == sort
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Tint.CODE.soft else cardColor())
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (s.id != settings.codesSort) state.settings.update { it.copy(codesSort = s.id) }
                            if (s == CodeSort.MINE) arranging = true else close {}
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TintTile(s.icon, Tint.CODE, 40.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(s.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1)
                        Text(s.detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (on) Icon(Icons.Rounded.Check, "In use", Modifier.size(22.dp), tint = Tint.CODE.ink)
                }
            }
        } else {
            // Every platform, not only the ones a search or a tag left on the page.
            val stacks = remember(entries) { sortStacks(stacksOf(entries, emptyList(), 0L), CodeSort.MINE, settings.codesOrder) }
            ArrangeList(state, stacks) { order -> state.settings.update { it.copy(codesOrder = order.flatMap { s -> s.accounts.map { a -> a.id } }) } }
            Spacer(Modifier.height(16.dp))
            MainButton("Done", Modifier.fillMaxWidth()) { close {} }
        }
    }
}

/** Platforms in a column, each with a handle: a drag on it moves the row, and [onOrder] hears the new order when it is let go. */
@Composable
private fun ArrangeList(state: AppState, stacks: List<CodeStack>, onOrder: (List<CodeStack>) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    var order by remember(stacks.map { it.key }.toSet()) { mutableStateOf(stacks) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowHeight = 58.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    val tell by rememberUpdatedState(onOrder)

    Column {
        order.forEach { s ->
            key(s.key) {
                val mine = dragging == s.key
                val first = s.accounts.first()
                Row(
                    Modifier.fillMaxWidth().height(rowHeight).zIndex(if (mine) 1f else 0f)
                        .graphicsLayer { translationY = if (mine) offset else 0f }
                        .clip(RoundedCornerShape(16.dp)).background(if (mine) Tint.CODE.soft else c.background)
                        .padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrandLogo(rememberLogo(state, first.iconId, s.name), s.name, 38.dp, Tint.CODE)
                    Text(
                        s.name, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                    )
                    if (s.accounts.size > 1) Text("${s.accounts.size}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = c.onSurfaceVariant)
                    Box(
                        Modifier.size(52.dp).pointerInput(s.key) {
                            detectDragGestures(
                                onDragStart = { dragging = s.key; offset = 0f; haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                                onDragEnd = { dragging = null; offset = 0f; tell(order) },
                                onDragCancel = { dragging = null; offset = 0f; tell(order) },
                                onDrag = { change, by ->
                                    change.consume()
                                    offset += by.y
                                    val i = order.indexOfFirst { it.key == s.key }
                                    // Past the middle of the row beside it, the two change places.
                                    if (offset > rowPx / 2 && i in 0 until order.lastIndex) {
                                        order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
                                        offset -= rowPx
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (offset < -rowPx / 2 && i > 0) {
                                        order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
                                        offset += rowPx
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.DragIndicator, "Drag ${s.name}", Modifier.size(24.dp), tint = c.onSurfaceVariant) }
                }
            }
        }
    }
}
