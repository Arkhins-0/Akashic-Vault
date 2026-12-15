package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Clash
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.EnvEntry

/** What a paste does to a set, name by name. */
data class PastePlan(
    /** Names the set doesn't have yet. */
    val added: List<EnvEntry>,
    /** Names it has with another value: what's there now, then what replaces it. */
    val changed: List<Pair<EnvEntry, EnvEntry>>,
    /** Names it already has with the same value: nothing happens to them. */
    val same: List<EnvEntry>,
) {
    val writes get() = added.size + changed.size
}

/** Sorts pasted [found] against the set's [existing] values. A name pasted twice counts once, with its last value. */
fun pastePlan(existing: List<EnvEntry>, found: List<EnvEntry>): PastePlan {
    val here = existing.associateBy { it.key }
    val last = found.associateBy { it.key }.values.toList()
    val added = mutableListOf<EnvEntry>()
    val changed = mutableListOf<Pair<EnvEntry, EnvEntry>>()
    val same = mutableListOf<EnvEntry>()
    for (f in last) {
        val old = here[f.key]
        when {
            old == null -> added += f
            old.value == f.value -> same += f
            else -> changed += old to f
        }
    }
    return PastePlan(added, changed, same)
}

/** A value as the preview shows it: dots and its last four characters until shown. */
internal fun previewValue(v: String, shown: Boolean): String = when {
    v.isEmpty() -> "(empty)"
    shown -> v.replace('\n', ' ')
    v.length >= 12 -> "•••••• " + v.takeLast(4)
    else -> "••••••"
}

/**
 * The list under a paste box: counts as coloured chips, then each new value, each change (old
 * crossed out, then the new one), the values the vault keeps under another name, and, folded,
 * the ones left as they are. Values stay behind dots until the eye is tapped.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PastePreview(plan: PastePlan, otherNames: List<Clash> = emptyList(), modifier: Modifier = Modifier) {
    if (plan.added.isEmpty() && plan.changed.isEmpty() && plan.same.isEmpty()) return
    var shown by remember { mutableStateOf(false) }
    var sameOpen by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val renamed = otherNames.distinctBy { it.key + "|" + it.otherName + "|" + it.where }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (plan.added.isNotEmpty()) Count(Tint.ENV, Icons.Rounded.AddCircle, "${plan.added.size} new")
                if (plan.changed.isNotEmpty()) Count(Tint.API, Icons.Rounded.SwapHoriz, "${plan.changed.size} change")
                if (renamed.isNotEmpty()) Count(Tint.CLOUD, Icons.Rounded.Link, "${renamed.size} other name")
                if (plan.same.isNotEmpty()) Count(Tint.NEUTRAL, Icons.Rounded.CheckCircle, "${plan.same.size} same")
            }
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { shown = !shown }, contentAlignment = Alignment.Center) {
                Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide values" else "Show values", Modifier.size(20.dp), tint = c.onSurfaceVariant)
            }
        }

        if (plan.added.isNotEmpty()) Block(Tint.ENV, Icons.Rounded.AddCircle, "New") {
            plan.added.forEach { e -> Line(e.key, Tint.ENV) { Text(previewValue(e.value, shown), style = mono(), color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        }
        if (plan.changed.isNotEmpty()) Block(Tint.API, Icons.Rounded.SwapHoriz, "Replaced") {
            plan.changed.forEach { (old, new) ->
                Line(new.key, Tint.API) {
                    Text(previewValue(old.value, shown), style = mono().copy(textDecoration = TextDecoration.LineThrough), color = c.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(14.dp), tint = Tint.API.ink)
                        Spacer(Modifier.width(6.dp))
                        Text(previewValue(new.value, shown), style = mono(), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (renamed.isNotEmpty()) Block(Tint.CLOUD, Icons.Rounded.Link, "Saved under another name") {
            renamed.forEach { r ->
                Line(r.key, Tint.CLOUD) {
                    Text("is ${r.otherName}", style = mono(), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.where, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (plan.same.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardColor())) {
                Row(
                    Modifier.fillMaxWidth().clickable { sameOpen = !sameOpen }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TintTile(Icons.Rounded.CheckCircle, Tint.NEUTRAL, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (plan.same.size == 1) "1 already the same" else "${plan.same.size} already the same", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, modifier = Modifier.weight(1f))
                    Icon(if (sameOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (sameOpen) "Fold" else "Show them", Modifier.size(22.dp), tint = c.outline)
                }
                if (sameOpen) FlowRow(
                    Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    plan.same.forEach { e ->
                        Text(
                            e.key, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace), color = c.onSurfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun mono() = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

@Composable
private fun Count(tint: Tint, icon: ImageVector, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(tint.soft).padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint.ink)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint.ink)
    }
}

/** A card of one kind of change: its tile and title, then a line per name. */
@Composable
private fun Block(tint: Tint, icon: ImageVector, title: String, lines: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardColor()).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintTile(icon, tint, 32.dp)
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(6.dp))
        lines()
    }
}

/** One name in a [Block]: the name in the block's colour, what happens to it under. */
@Composable
private fun Line(name: String, tint: Tint, detail: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 42.dp, top = 6.dp)) {
        Text(name, style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace), color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        detail()
    }
}
