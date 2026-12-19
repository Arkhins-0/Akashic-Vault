package com.arkhins.akashic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.keystore.DAY_MS
import com.arkhins.akashic.keystore.formatDate
import kotlin.math.max
import kotlin.math.roundToInt

/** One point of a chart: when, in millis, and how much. */
class ChartPoint(val at: Long, val value: Double, /** A word for the readout beside the value, such as "1 failed". */ val note: String? = null)

/** "16 Dec": a chart's dates. */
fun chartDay(millis: Long): String = formatDate(millis).substringBeforeLast(' ')

/**
 * A small chart over time on a card, in one tint: a 2 dp line with a soft fill, or rounded bars
 * with [bars]. [limit] draws a dashed line when the values come near it. Press and drag across to
 * read a point; the figure at the top shows it, with its day.
 */
@Composable
fun UsageChart(
    title: String,
    tint: Tint,
    points: List<ChartPoint>,
    format: (Double) -> String,
    modifier: Modifier = Modifier,
    limit: Double? = null,
    bars: Boolean = false,
    /** What the figure says with nothing pressed; the last value by default. */
    total: String? = null,
) {
    if (points.isEmpty()) return
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var picked by remember(points) { mutableStateOf<Int?>(null) }
    val line = tint.color
    val grid = c.onSurfaceVariant.copy(alpha = 0.16f)
    val cross = c.onSurfaceVariant.copy(alpha = 0.5f)
    val ring = cardColor()
    val dashed = Tint.DANGER.color.copy(alpha = 0.7f)
    val top = remember(points, limit) {
        val most = points.maxOf { it.value }
        // A far-off limit would flatten the line, so it only sets the scale once the values are halfway there.
        val withLimit = if (limit != null && most >= limit * 0.5) max(most, limit) else most
        if (withLimit <= 0.0) 1.25 else withLimit * 1.25
    }
    val showLimit = limit != null && limit <= top
    val from = points.minOf { it.at }
    val to = points.maxOf { it.at }

    fun xOf(i: Int, width: Float): Float = when {
        bars -> width * (i + 0.5f) / points.size
        to == from -> width / 2
        else -> width * ((points[i].at - from).toFloat() / (to - from).toFloat())
    }
    fun nearest(x: Float, width: Float): Int = points.indices.minByOrNull { kotlin.math.abs(xOf(it, width) - x) } ?: 0
    fun pick(i: Int) {
        if (picked != i) { picked = i; haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(tint).padding(16.dp)) {
        val shown = picked?.let { points.getOrNull(it) }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                shown?.let { chartDay(it.at) } ?: "",
                style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant,
            )
        }
        Text(
            shown?.let { format(it.value) + (it.note?.let { n -> " · $n" } ?: "") } ?: total ?: format(points.last().value),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 1,
        )
        Spacer(Modifier.height(10.dp))
        Box {
            Canvas(
                Modifier.fillMaxWidth().height(120.dp)
                    .pointerInput(points) {
                        detectTapGestures(onPress = { o ->
                            pick(nearest(o.x, size.width.toFloat()))
                            tryAwaitRelease()
                            picked = null
                        })
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragStart = { o -> pick(nearest(o.x, size.width.toFloat())) },
                            onDragEnd = { picked = null },
                            onDragCancel = { picked = null },
                        ) { change, _ -> pick(nearest(change.position.x, size.width.toFloat())) }
                    },
            ) {
                val w = size.width
                val h = size.height
                fun yOf(v: Double) = h - (v / top * h).toFloat()
                // A quiet grid: the floor, half way, and the top of the scale.
                for (k in 0..2) {
                    val y = yOf(top / 1.25 * k / 2)
                    drawLine(grid, Offset(0f, y), Offset(w, y), 1.dp.toPx())
                }
                if (showLimit) {
                    val y = yOf(limit!!)
                    drawLine(dashed, Offset(0f, y), Offset(w, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                }
                if (bars) {
                    val slot = w / points.size
                    val bw = (slot - 2.dp.toPx()).coerceIn(2.dp.toPx(), 18.dp.toPx())
                    points.forEachIndexed { i, p ->
                        val x = xOf(i, w)
                        val y = yOf(p.value)
                        if (p.value <= 0.0) return@forEachIndexed
                        val r = minOf(4.dp.toPx(), bw / 2)
                        val path = Path().apply {
                            addRoundRect(RoundRect(x - bw / 2, y, x + bw / 2, h, CornerRadius(r), CornerRadius(r), CornerRadius.Zero, CornerRadius.Zero))
                        }
                        drawPath(path, if (picked == null || picked == i) line else line.copy(alpha = 0.45f))
                    }
                } else {
                    val pts = points.indices.map { Offset(xOf(it, w), yOf(points[it].value)) }
                    if (pts.size > 1) {
                        val stroke = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                        val fill = Path().apply { addPath(stroke); lineTo(pts.last().x, h); lineTo(pts.first().x, h); close() }
                        drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.22f), line.copy(alpha = 0f))))
                        drawPath(stroke, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    val dot = pts[picked ?: pts.lastIndex]
                    drawCircle(ring, 6.dp.toPx(), dot)
                    drawCircle(line, 4.dp.toPx(), dot)
                }
                picked?.let { i ->
                    val x = xOf(i, w)
                    drawLine(cross, Offset(x, 0f), Offset(x, h), 1.dp.toPx())
                }
            }
            // The top of the scale, so a height reads as an amount.
            Text(format(top / 1.25), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, modifier = Modifier.align(Alignment.TopStart).padding(top = 4.dp))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(chartDay(from), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            if (to != from) Text(chartDay(to), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
}

/** One bar of [UsageBars]: a name, its amount, and the words shown for it. */
class UsageBar(val name: String, val value: Double, val text: String, /** Its own limit, when the bars differ. */ val limit: Double? = null)

/**
 * Amounts side by side as bars, one per row, all on one scale: against [limit] when there is one
 * (a full bar is the limit), else against the biggest. Near the limit a bar turns amber, at it red.
 */
@Composable
fun UsageBars(title: String, tint: Tint, items: List<UsageBar>, modifier: Modifier = Modifier, limit: Double? = null, caption: String? = null) {
    if (items.isEmpty()) return
    val c = MaterialTheme.colorScheme
    val most = items.maxOf { it.value }.takeIf { it > 0 } ?: 1.0
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(tint).padding(16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            caption?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant) }
        }
        Spacer(Modifier.height(8.dp))
        items.forEach { b ->
            val cap = b.limit ?: limit
            val share = (b.value / (cap ?: most)).coerceIn(0.0, 1.0).toFloat()
            val fill = when {
                cap != null && b.value >= cap -> Tint.DANGER.color
                cap != null && b.value >= cap * 0.8 -> Tint.API.color
                else -> tint.color
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, style = MaterialTheme.typography.bodyMedium, color = c.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp))
                Text(b.text, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, maxLines = 1)
            }
            Spacer(Modifier.height(5.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.onSurfaceVariant.copy(alpha = 0.12f))) {
                if (share > 0f) Box(Modifier.fillMaxWidth(max(share, 0.02f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(fill))
            }
        }
    }
}

/** Days from [from] to [to] as midnight millis, oldest first. */
fun chartDays(from: Long, to: Long): List<Long> {
    val a = from.floorDiv(DAY_MS)
    val b = to.floorDiv(DAY_MS)
    return (a..b).map { it * DAY_MS }
}

/** A size in bytes the way a chart shows it: "120 MB", "1.2 GB". */
fun chartBytes(bytes: Double): String = when {
    bytes >= 1e9 -> (bytes / 1e9).let { if (it >= 10) "${it.roundToInt()} GB" else "${(it * 10).roundToInt() / 10.0} GB" }
    bytes >= 1e6 -> "${(bytes / 1e6).roundToInt()} MB"
    bytes >= 1e3 -> "${(bytes / 1e3).roundToInt()} KB"
    else -> "${bytes.roundToInt()} B"
}

/** A count the way a chart shows it: "940", "1.2k", "35k", "1.4M". */
fun chartCount(n: Double): String = when {
    n >= 1e6 -> (n / 1e6).let { if (it >= 10) "${it.roundToInt()}M" else "${(it * 10).roundToInt() / 10.0}M" }
    n >= 1e3 -> (n / 1e3).let { if (it >= 10) "${it.roundToInt()}k" else "${(it * 10).roundToInt() / 10.0}k" }
    else -> "${n.roundToInt()}"
}
