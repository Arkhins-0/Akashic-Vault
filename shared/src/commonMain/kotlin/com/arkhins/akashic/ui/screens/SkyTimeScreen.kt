package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.cardColor
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The time a fixed sky shows when none was picked yet: late evening, with the moon up. */
private const val DEFAULT_MINUTE = 22 * 60 + 30

/** "22:30". */
internal fun skyClock(minute: Int): String = "${(minute / 60).toString().padStart(2, '0')}:${(minute % 60).toString().padStart(2, '0')}"

/** The part of the day a time falls in, as the sky draws it. */
internal fun skyPhase(minute: Int): String {
    val h = minute / 60f
    return when {
        h < 5.6f || h >= 20.2f -> "Night"
        h < 6.6f -> "Dawn"
        h < 8.5f -> "Sunrise"
        h < 16.4f -> "Day"
        h < 18.4f -> "Sunset"
        else -> "Dusk"
    }
}

/**
 * Settings → Look → Sky time: the sky kept at one time of day. Turning the clock moves the minute
 * hand; each full turn moves the hour. The sky behind follows while it turns, and the time is kept
 * when the finger lifts.
 */
@Composable
fun SkyTimeScreen(state: AppState) {
    val s by state.settings.state.collectAsState()
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val fixed = s.skyMinute >= 0
    var minute by remember { mutableIntStateOf(if (fixed) s.skyMinute else DEFAULT_MINUTE) }
    // Leaving the page drops the preview; the saved time (or the clock) takes over again.
    DisposableEffect(Unit) { onDispose { state.skyPreview = null } }
    fun save(m: Int) = state.settings.update { it.copy(skyMinute = m) }

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        val h = maxHeight
        Column(Modifier.fillMaxWidth()) {
            TopBar({ state.pop() })
            DetailHeader("Appearance", "Sky time", if (fixed) "${skyClock(minute)} · ${skyPhase(minute)}" else "Follows the clock", Tint.API) { TintTile(Icons.Rounded.WbTwilight, Tint.API, 84.dp) }
            Group {
                row {
                    FormToggle(Icons.Rounded.Schedule, Tint.CLOUD, "Always this time", fixed, detail = if (fixed) "The sky stays at the time below" else "The sky follows the clock") { on ->
                        save(if (on) minute else -1)
                    }
                }
            }
            // The usual hours, one tap each.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Dawn" to 6 * 60 + 30, "Noon" to 12 * 60, "Dusk" to 18 * 60 + 30, "Night" to DEFAULT_MINUTE).forEach { (name, at) ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Chip(name, Tint.API, selected = fixed && minute == at, onClick = { minute = at; save(at) })
                    }
                }
            }
        }

        // The dial: its middle three quarters of the way down, centred.
        val radius = 88.dp
        val centreY = h * 0.75f
        Column(
            Modifier.align(Alignment.TopCenter).offset(y = centreY - radius - 92.dp).alpha(if (fixed) 1f else 0.5f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(skyClock(minute), style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = 46.sp), color = c.onSurface)
            Text(
                if (fixed) skyPhase(minute).uppercase() else "FOLLOWS THE CLOCK", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp),
                color = c.onSurfaceVariant,
            )
        }
        val dial = cardColor()
        val dots = c.onSurfaceVariant.copy(alpha = 0.6f)
        val hand = c.primary
        var last by remember { mutableStateOf<Float?>(null) }
        Canvas(
            Modifier.align(Alignment.TopCenter).offset(y = centreY - radius).size(radius * 2)
                .semantics { contentDescription = "Sky time"; stateDescription = skyClock(minute) }
                .pointerInput(Unit) {
                    fun angle(p: Offset) = (atan2(p.x - size.width / 2f, -(p.y - size.height / 2f)) * 180f / PI.toFloat())
                    detectDragGestures(
                        onDragStart = { p -> last = angle(p) },
                        onDragEnd = { last = null; save(minute); state.skyPreview = null },
                        onDragCancel = { last = null; state.skyPreview = null },
                    ) { change, _ ->
                        val from = last ?: return@detectDragGestures
                        var d = angle(change.position) - from
                        if (d > 180f) d -= 360f
                        if (d < -180f) d += 360f
                        val steps = (d / 6f).toInt() // a minute is 6 degrees
                        if (steps == 0) return@detectDragGestures
                        last = from + steps * 6f
                        val before = minute
                        minute = ((minute + steps) % 1440 + 1440) % 1440
                        state.skyPreview = minute
                        when {
                            before / 60 != minute / 60 -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            before / 5 != minute / 5 -> haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                },
        ) {
            val r = size.minDimension / 2f
            val o = center
            // A scalloped face: twelve soft waves round the edge.
            val face = Path()
            val waves = 12
            val amp = r * 0.055f
            for (i in 0..360) {
                val t = i / 360f * 2f * PI.toFloat()
                val rr = r - amp + amp * cos(waves * t)
                val p = Offset(o.x + rr * sin(t), o.y - rr * cos(t))
                if (i == 0) face.moveTo(p.x, p.y) else face.lineTo(p.x, p.y)
            }
            face.close()
            drawPath(face, dial.copy(alpha = 0.94f))
            for (i in 0 until 12) {
                val t = i / 12f * 2f * PI.toFloat()
                drawCircle(dots, radius = if (i % 3 == 0) 2.8.dp.toPx() else 1.7.dp.toPx(), center = Offset(o.x + r * 0.75f * sin(t), o.y - r * 0.75f * cos(t)))
            }
            val w = 11.dp.toPx()
            rotate(minute % 60 * 6f, o) { drawLine(hand.copy(alpha = 0.45f), o, Offset(o.x, o.y - r * 0.7f), w, StrokeCap.Round) }
            rotate((minute / 60 % 12) * 30f + minute % 60 * 0.5f, o) { drawLine(hand, o, Offset(o.x, o.y - r * 0.48f), w, StrokeCap.Round) }
            drawCircle(dial, radius = 4.dp.toPx(), center = o)
        }

        // AM and PM: a jump of twelve hours.
        Row(Modifier.align(Alignment.TopCenter).offset(y = centreY + radius + 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "AM", true to "PM").forEach { (pm, label) ->
                val on = (minute >= 720) == pm
                Text(
                    label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (on) c.onPrimary else c.onSurface,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) c.primary else cardColor())
                        .clickable {
                            if (!on) { minute = (minute + 720) % 1440; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            save(minute)
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
