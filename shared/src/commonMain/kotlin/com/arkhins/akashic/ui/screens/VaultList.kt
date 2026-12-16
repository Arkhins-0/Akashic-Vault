package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import com.arkhins.akashic.ui.components.growIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.cardColor

/** A small tag on a vault item. With [onClick] it opens something of its own, like one environment. */
class EntryTag(val text: String, val tint: Tint, val onClick: (() -> Unit)? = null)

/**
 * One item on a vault list page, drawn as a tile in the grid or as a compact row.
 * [warn] is a short word ("Weak", "Expired") shown in amber; [line] is the one quiet line.
 */
class VaultEntry(
    val title: String,
    val line: String,
    val tags: List<EntryTag> = emptyList(),
    val warn: String? = null,
    /** The line in the compact rows, where only the first tag fits: it carries what the other tags say. */
    val rowLine: String? = null,
    val logo: @Composable (Dp) -> Unit,
    val onClick: () -> Unit,
)

/** The items as tiles, two to a row, or as compact rows in one card. */
@Composable
fun VaultEntries(entries: List<VaultEntry>, rows: Boolean) {
    if (entries.isEmpty()) return
    if (rows) EntryRows(entries) else EntryGrid(entries)
}

@Composable
private fun EntryGrid(entries: List<VaultEntry>) {
    // Fixed pairs, so a tile with many tags never stretches past half the width.
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { e -> EntryTile(e, Modifier.weight(1f).fillMaxHeight()) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryTile(e: VaultEntry, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Column(
        modifier.heightIn(min = 156.dp).growIn().clip(RoundedCornerShape(22.dp)).background(cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); e.onClick() }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            e.logo(48.dp)
            Spacer(Modifier.weight(1f))
            if (e.warn != null) WarnTag(e.warn)
        }
        Spacer(Modifier.height(14.dp))
        Text(e.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (e.line.isNotBlank()) {
            Text(e.line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (e.tags.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                e.tags.forEach { t -> TagPill(t) }
            }
        }
    }
}

/**
 * [VaultEntries] for a long list, straight into a LazyColumn: only the items on screen are built,
 * so a page of hundreds of logins opens at once instead of drawing every logo first.
 */
fun LazyListScope.vaultEntries(entries: List<VaultEntry>, rows: Boolean, key: String) {
    if (entries.isEmpty()) return
    if (rows) items(entries.size, key = { "$key-$it" }) { i ->
        // The same cards as [Group]: each row on its own, a little apart.
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).growIn().clip(RoundedCornerShape(18.dp)).background(cardColor())) { EntryRow(entries[i]) }
    } else {
        val pairs = entries.chunked(2)
        items(pairs.size, key = { "$key-$it" }) { i ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pairs[i].forEach { e -> EntryTile(e, Modifier.weight(1f).fillMaxHeight()) }
                if (pairs[i].size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EntryRows(entries: List<VaultEntry>) {
    Group {
        entries.forEach { e -> row { EntryRow(e) } }
    }
}

@Composable
private fun EntryRow(e: VaultEntry) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
                Row(
                    Modifier.fillMaxWidth().clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); e.onClick() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    e.logo(36.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            e.tags.firstOrNull()?.let { Spacer(Modifier.width(6.dp)); MiniTag(it.text, it.tint) }
                        }
                        val line = e.rowLine ?: e.line
                        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (e.warn != null) WarnTag(e.warn)
                    else Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = c.outline)
                }
}

@Composable
private fun TagPill(t: EntryTag) {
    val haptics = LocalHapticFeedback.current
    Text(
        t.text, style = MaterialTheme.typography.labelMedium, color = t.tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(t.tint.soft)
            .then(if (t.onClick != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); t.onClick.invoke() } else Modifier)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Switches a list page between tiles and rows. Shows the view it will switch to. */
@Composable
fun ListViewToggle(rows: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (rows) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
            if (rows) "Show as tiles" else "Show as a list",
            Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}
