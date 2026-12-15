package com.arkhins.akashic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.update.AppChannel
import com.arkhins.akashic.update.AppInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The app icon, drawn: the mark on this channel's gradient (rose, orange for beta, blue for alpha).
 * A tap plays the boot animation, "Constellation"; [onLongClick] is for checking for updates.
 */
/**
 * The end of the boot screen, played by the app: Android shows the icon with only its three small stars
 * (preview_assets/make_app_icon.py), and this finishes the drawing on a tile in exactly the same place,
 * 160dp and centred, then fades into the app. [branding] sits where Android draws the studio mark.
 */
@Composable
fun BootIntro(branding: @Composable () -> Unit = {}, onDone: () -> Unit) {
    val (start, end) = channelColors()
    var clock by remember { mutableFloatStateOf(Constellation.SPLASH_AT) }
    var fade by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        // The app is still setting itself up under the intro, and a busy moment would skip the
        // drawing straight to its end. So it waits on the three stars, as the boot screen left them,
        // until frames have come smoothly for about 0.4 s (or 3 s have gone), and then moves only as far
        // as each frame allows: a stall pauses the drawing, it never jumps.
        val start = withFrameMillis { it }
        var last = start
        var smooth = 0
        while (smooth < 24 && last - start < 3000) {
            val t = withFrameMillis { it }
            smooth = if (t - last < 26) smooth + 1 else 0
            last = t
        }
        suspend fun run(ms: Int, step: (Float) -> Unit) {
            var p = 0f
            var prev = withFrameMillis { it }
            while (p < 1f) {
                val t = withFrameMillis { it }
                p = (p + minOf(t - prev, 34L) / ms.toFloat()).coerceAtMost(1f)
                prev = t
                step(p)
            }
        }
        val from = Constellation.SPLASH_AT
        run(((1f - from) * Constellation.MS).toInt()) { clock = from + (1f - from) * it }
        delay(150)
        run(260) { fade = 1f - FastOutSlowInEasing.transform(it) }
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = fade }
            .background(Color(0xFF121013))
            // Taps wait until the app shows.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(160.dp).clip(RoundedCornerShape(44.dp))) {
            // The splash gradient runs across the middle of the tile, as in the launcher icon.
            drawRect(Brush.linearGradient(listOf(start, end), Offset(size.width * 0.1465f, size.height * 0.1465f),
                Offset(size.width * 0.8535f, size.height * 0.8535f)))
            drawConstellation(clock)
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp)) { branding() }
    }
}

private fun channelColors() = when (AppInfo.channel) {
    AppChannel.Stable -> AppIconArt.release
    AppChannel.Beta -> AppIconArt.beta
    AppChannel.Alpha -> AppIconArt.alpha
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconMark(size: Dp = 80.dp, onClick: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null) {
    val (start, end) = channelColors()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val play = remember { Animatable(1f) }
    val shape = RoundedCornerShape(size * 0.23f)
    val t = play.value
    Box(
        Modifier.size(size)
            .graphicsLayer { val s = constellationTileScale(t); scaleX = s; scaleY = s }
            .clip(shape)
            .background(Brush.linearGradient(listOf(start, end)))
            .combinedClickable(
                onClickLabel = "Akashic",
                onClick = {
                    onClick?.invoke()
                    scope.launch {
                        play.snapTo(0f)
                        play.animateTo(1f, tween(Constellation.MS, easing = LinearEasing))
                    }
                },
                onLongClick = onLongClick?.let { { haptics.performHapticFeedback(HapticFeedbackType.LongPress); it() } },
            ),
    ) {
        if (t >= 1f) {
            Image(AppIconArt.body, null, Modifier.fillMaxSize())
            Image(AppIconArt.star, "Akashic", Modifier.fillMaxSize())
        } else {
            Canvas(Modifier.fillMaxSize()) { drawConstellation(t) }
        }
    }
}

private fun constellationTileScale(t: Float) =
    if (t >= 1f) 1f else 0.94f + 0.06f * Constellation.part(t * Constellation.MS, 0f, 100f)

/**
 * The boot animation, the same as the Android splash icon that preview_assets/make_app_icon.py writes:
 * three small stars mark the A's points, the legs join them, the keyhole fills from the bottom, the
 * top star lifts to its corner and grows, and a light sweeps across. Times are in milliseconds.
 */
internal object Constellation {
    const val MS = 1000

    /** Where Android's boot screen leaves off: three small stars, nothing drawn between them yet. */
    const val SPLASH_AT = 0.32f
    private val even: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    private val ink = Color(0xFFFFF2EF)
    private val star by lazy { PathParser().parsePathString(STAR).toPath() }
    private val key by lazy { PathParser().parsePathString(KEY).toPath() }
    private const val STAR = "M740,184 Q750.56,239.44 806,250 Q750.56,260.56 740,316 Q729.44,260.56 674,250 Q729.44,239.44 740,184 Z"
    private const val KEY = "M490.00,647.12 A52.00,52.00 0 1,1 534.00,647.12 L549.90,738.00 Q552.00,750.00 540.00,750.00 " +
        "L484.00,750.00 Q472.00,750.00 474.10,738.00 Z"
    private val starAt = Offset(740f, 250f)
    private val apex = Offset(512f, 270f)
    private val left = Offset(300f, 790f)
    private val right = Offset(724f, 790f)

    /** How far through the step from [start] lasting [length] the clock [ms] is, eased. */
    fun part(ms: Float, start: Float, length: Float, easing: Easing = FastOutSlowInEasing) =
        easing.transform(((ms - start) / length).coerceIn(0f, 1f))

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

    private fun DrawScope.starAt(at: Offset, size: Float, turn: Float = 0f, alpha: Float = 1f) {
        if (size <= 0f || alpha <= 0f) return
        withTransform({
            translate(at.x - starAt.x, at.y - starAt.y)
            rotate(turn, starAt)
            scale(size, size, starAt)
        }) { drawPath(star, ink, alpha = alpha) }
    }

    private fun DrawScope.leg(from: Offset, to: Offset, f: Float) {
        if (f <= 0f) return
        drawLine(ink, from, from + (to - from) * f, strokeWidth = 118f, cap = StrokeCap.Round)
    }

    fun DrawScope.draw(t: Float) {
        val ms = t * MS
        // The small stars at the feet: pop in, settle, then fade under the legs.
        fun dot(at: Offset, from: Float, fade: Float) {
            val size = if (ms < from + 60) lerp(0f, 0.6f, part(ms, from, 60f)) else lerp(0.6f, 0.4f, part(ms, from + 60, 40f))
            starAt(at, size, alpha = 1f - part(ms, fade, 120f))
        }
        dot(left, 60f, 520f)
        dot(right, 220f, 600f)
        leg(left, apex, part(ms, 330f, 190f, even)) // starts after the boot screen hands over
        leg(apex, right, part(ms, 440f, 220f, even))
        val fill = part(ms, 580f, 220f, even)
        if (fill > 0f) clipRect(left = 440f, top = lerp(750f, 530f, fill), right = 584f, bottom = 760f) { drawPath(key, ink) }
        // The top star: pops in at the apex, then lifts to its corner and grows past its size.
        val size = when {
            ms < 200 -> lerp(0f, 0.6f, part(ms, 140f, 60f))
            ms < 240 -> lerp(0.6f, 0.4f, part(ms, 200f, 40f))
            ms < 840 -> lerp(0.4f, 1.3f, part(ms, 660f, 180f))
            ms < 920 -> lerp(1.3f, 0.92f, part(ms, 840f, 80f))
            else -> lerp(0.92f, 1f, part(ms, 920f, 80f))
        }
        val turn = if (ms < 840) lerp(0f, 20f, part(ms, 660f, 180f)) else lerp(20f, 0f, part(ms, 840f, 80f))
        val lift = part(ms, 660f, 180f)
        starAt(Offset(lerp(apex.x, starAt.x, lift), lerp(apex.y, starAt.y, lift)), size, turn)
        // The light sweeping across at the end.
        if (ms >= 800) {
            val x = lerp(-1170f, 1170f, part(ms, 800f, 200f, even))
            withTransform({ translate(x, 0f); rotate(25f, Offset(512f, 512f)) }) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent), 377f, 647f),
                    topLeft = Offset(377f, -540f), size = androidx.compose.ui.geometry.Size(270f, 2104f),
                )
            }
        }
    }
}

/** One frame of [Constellation] at [t] (0 to 1), scaled from the 1024 design space to this canvas. */
internal fun DrawScope.drawConstellation(t: Float) {
    val s = size.width / 1024f
    scale(s, s, Offset.Zero) { with(Constellation) { draw(t) } }
}
