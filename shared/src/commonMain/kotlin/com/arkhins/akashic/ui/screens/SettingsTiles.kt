package com.arkhins.akashic.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.components.enabledAlpha
import com.arkhins.akashic.ui.components.growIn

// ---- tiles for the settings pages: a switch or a choice on a soft tile, two to a row ----

/** The tiles of one [CfgGrid], added with [tile]. */
class CfgScope {
    internal val items = mutableListOf<@Composable (Modifier) -> Unit>()
    fun tile(content: @Composable (Modifier) -> Unit) { items += content }
}

/** Tiles two to a row; one left alone on its row takes the whole of it. */
@Composable
fun CfgGrid(build: CfgScope.() -> Unit) {
    val items = CfgScope().apply(build).items
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

/**
 * One tile: its symbol on the kind's soft tile, then a switch ([checked] and [onToggle]) or a [figure]
 * at the corner, the title and a quiet [line]. A tile with [onToggle] flips on a tap; otherwise [onClick] runs.
 */
@Composable
fun CfgTile(
    icon: ImageVector,
    tint: Tint,
    title: String,
    modifier: Modifier = Modifier,
    line: String? = null,
    figure: String? = null,
    checked: Boolean = false,
    enabled: Boolean = true,
    onToggle: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    val flip: (Boolean) -> Unit = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggle?.invoke(it) }
    val tap: (() -> Unit)? = when {
        !enabled -> null
        onToggle != null -> { { flip(!checked) } }
        onClick != null -> { { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() } }
        else -> null
    }
    Box(
        modifier.enabledAlpha(enabled).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())
            .then(if (tap != null) Modifier.clickable(onClickLabel = title) { tap() } else Modifier),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 92.dp).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintTile(icon, tint, 38.dp)
                Spacer(Modifier.weight(1f))
                if (onToggle != null) Switch(checked, if (enabled) flip else null, enabled = enabled)
                else if (figure != null) Text(figure, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A full-width tile with a header like [CfgTile]'s and room for choices or swatches under it. */
@Composable
fun CfgPanel(
    icon: ImageVector,
    tint: Tint,
    title: String,
    line: String? = null,
    figure: String? = null,
    checked: Boolean? = null,
    onToggle: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintTile(icon, tint, 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (checked != null && onToggle != null) Switch(checked, { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggle(it) })
                else if (figure != null) Text(figure, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = tint.ink, maxLines = 1)
            }
            Box(Modifier.padding(top = 6.dp)) { content() }
        }
    }
}

/** A [CfgPanel] with one choice out of a few as chips under its title. */
@Composable
fun <T> CfgChoice(icon: ImageVector, tint: Tint, title: String, options: List<Pair<T, String>>, value: T, figure: String? = null, onChange: (T) -> Unit) {
    CfgPanel(icon, tint, title, figure = figure) {
        FormChips { options.forEach { (v, text) -> Chip(text, selected = v == value, onClick = { onChange(v) }) } }
    }
}
