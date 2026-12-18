package com.arkhins.akashic.ui.components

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ---- tiles like the Vault tab's, for any page: one big, one wide, small squares ----

/**
 * One tile: its symbol on the kind's soft tile, a figure in the kind's colour, a title and a quiet
 * line. [dots] are short lines with a coloured dot (what needs a look); [picture] takes the place
 * of the symbol (a logo); [dim] greys it out (a service not signed in).
 */
class Bento(
    val icon: ImageVector,
    val tint: Tint,
    val title: String,
    val figure: String? = null,
    val line: String? = null,
    val dots: List<Pair<Tint, String>> = emptyList(),
    val figureTint: Tint? = null,
    val chip: Pair<Tint, String>? = null,
    val dim: Boolean = false,
    val picture: (@Composable (Dp) -> Unit)? = null,
    val onClick: () -> Unit,
)

private val TILE = RoundedCornerShape(20.dp)
private const val GAP = 8

@Composable
private fun BentoBox(t: Bento, modifier: Modifier, mark: Dp, content: @Composable () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.growIn().clip(TILE).background(cardColor())
            .clickable(onClickLabel = t.title) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); t.onClick() },
    ) {
        // The symbol, large and faint, tucked into the corner.
        if (mark > 0.dp) Icon(t.icon, null, Modifier.align(Alignment.BottomEnd).offset(mark / 5, mark / 5).size(mark), tint = t.tint.color.copy(alpha = 0.12f))
        Box(Modifier.alpha(if (t.dim) 0.6f else 1f)) { content() }
    }
}

@Composable
private fun Symbol(t: Bento, size: Dp) {
    if (t.picture != null) t.picture.invoke(size) else TintTile(t.icon, t.tint, size)
}

@Composable
private fun Figure(t: Bento, style: androidx.compose.ui.text.TextStyle) {
    t.figure?.let { Text(it, style = style.copy(fontWeight = FontWeight.Bold), color = (t.figureTint ?: t.tint).ink, maxLines = 1) }
}

@Composable
private fun BentoChip(c: Pair<Tint, String>) {
    Text(
        c.second, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = c.first.ink, maxLines = 1,
        modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).background(c.first.soft).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** The big tile: tall, the figure large at the foot, or beside the symbol when there are lines to show. */
@Composable
fun BentoBig(t: Bento, modifier: Modifier = Modifier) = BentoBox(t, modifier.heightIn(min = 190.dp), 96.dp) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().fillMaxHeight().padding(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Symbol(t, 44.dp)
            Spacer(Modifier.weight(1f))
            if (t.dots.isNotEmpty()) Figure(t, MaterialTheme.typography.headlineLarge)
        }
        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
        if (t.dots.isEmpty()) Figure(t, MaterialTheme.typography.displaySmall)
        Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        t.line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        t.dots.forEach { (tint, text) ->
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(tint.color))
                Text(text, style = MaterialTheme.typography.labelMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
            }
        }
        t.chip?.let { BentoChip(it) }
    }
}

/** The wide tile: the symbol and the figure on top, the title and its line under them. */
@Composable
fun BentoWide(t: Bento, modifier: Modifier = Modifier) = BentoBox(t, modifier.heightIn(min = 92.dp), 64.dp) {
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Symbol(t, 38.dp)
            Spacer(Modifier.weight(1f))
            Figure(t, MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(8.dp))
        Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        t.line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        t.chip?.let { BentoChip(it) }
    }
}

/** The small square: the symbol, the figure, the title and a word, centred. */
@Composable
fun BentoSmall(t: Bento, modifier: Modifier = Modifier) = BentoBox(t, modifier.heightIn(min = 92.dp), 0.dp) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Symbol(t, 34.dp)
        Figure(t, MaterialTheme.typography.titleMedium)
        if (t.figure == null) Spacer(Modifier.height(6.dp))
        Text(t.title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        t.line?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = if (t.figure == null && t.figureTint != null) t.figureTint.ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
    }
}

/**
 * Tiles laid out as the Vault tab lays its kinds: one alone is wide; two side by side; three are a
 * wide and two squares; four or more are a big one beside a wide and two squares, the rest squares
 * four to a row.
 */
@Composable
fun BentoGroup(tiles: List<Bento>, modifier: Modifier = Modifier) {
    if (tiles.isEmpty()) return
    val gap = GAP.dp
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        when (tiles.size) {
            1 -> BentoWide(tiles[0], Modifier.fillMaxWidth())
            2 -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                tiles.forEach { BentoWide(it, Modifier.weight(1f).fillMaxHeight()) }
            }
            3 -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                BentoWide(tiles[0], Modifier.weight(2f).fillMaxHeight())
                BentoSmall(tiles[1], Modifier.weight(1f).fillMaxHeight())
                BentoSmall(tiles[2], Modifier.weight(1f).fillMaxHeight())
            }
            else -> {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    BentoBig(tiles[0], Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                        BentoWide(tiles[1], Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            BentoSmall(tiles[2], Modifier.weight(1f).fillMaxHeight())
                            BentoSmall(tiles[3], Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
                BentoSquares(tiles.drop(4), padded = false)
            }
        }
    }
}

/** A big tile beside two wide ones stacked: for a list led by one (projects). */
@Composable
fun BentoLead(lead: Bento, side: List<Bento>, modifier: Modifier = Modifier) {
    if (side.isEmpty()) { BentoGroup(listOf(lead), modifier); return }
    val gap = GAP.dp
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
        BentoBig(lead, Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            side.take(2).forEach { BentoWide(it, Modifier.fillMaxWidth()) }
        }
    }
}

/** Small squares, four to a row. */
@Composable
fun BentoSquares(tiles: List<Bento>, modifier: Modifier = Modifier, padded: Boolean = true, perRow: Int = 4) {
    if (tiles.isEmpty()) return
    val gap = GAP.dp
    Column(modifier.fillMaxWidth().then(if (padded) Modifier.padding(horizontal = 16.dp) else Modifier), verticalArrangement = Arrangement.spacedBy(gap)) {
        tiles.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { BentoSmall(it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
