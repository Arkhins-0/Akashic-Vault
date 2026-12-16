package com.arkhins.akashic.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * The living sky: hills, pines, sun, moon, stars and birds behind the pages, following the device's
 * time of day. The page's text and glass cards flip between dark-on-light and light-on-dark with it,
 * to whichever reads better on the sky, in a quick fade.
 */

/** The sky's colours at one hour. */
internal class SkyColors(val top: Color, val mid: Color, val low: Color, val far: Color, val near: Color, val tree: Color, val night: Float)

internal object SkyKeys {
    private class Key(val hour: Float, val colors: LongArray, val night: Float)

    private val nightKey = longArrayOf(0xFF0A1430, 0xFF1B2A5C, 0xFF3E5390, 0xFF34487F, 0xFF0C142D, 0xFF070C1E)
    private val keys = listOf(
        Key(0f, nightKey, 1f),
        Key(4.6f, nightKey, 1f),
        Key(5.6f, longArrayOf(0xFF2A2C66, 0xFF6B5394, 0xFFD08AA2, 0xFF6A5A92, 0xFF241C46, 0xFF170F2E), 0.6f),
        Key(6.6f, longArrayOf(0xFF7B6CD9, 0xFFE99AB8, 0xFFFFC9A0, 0xFFE6AFC5, 0xFF5D4A86, 0xFF3E2E66), 0.1f),
        Key(8.5f, longArrayOf(0xFF8B7BE0, 0xFFE7A6C6, 0xFFFFD9BD, 0xFFEDB8CB, 0xFF5D4A86, 0xFF3E2E66), 0f),
        Key(13f, longArrayOf(0xFF9A8EEA, 0xFFEDB6D0, 0xFFFFE4CF, 0xFFF0C2D2, 0xFF64508E, 0xFF43336D), 0f),
        Key(16.4f, longArrayOf(0xFF8B7BE0, 0xFFE7A6C6, 0xFFFFD9BD, 0xFFEDB8CB, 0xFF5D4A86, 0xFF3E2E66), 0f),
        Key(17.9f, longArrayOf(0xFF7563D2, 0xFFE58FB0, 0xFFFFC08F, 0xFFE9A6BF, 0xFF57437F, 0xFF392A60), 0.1f),
        Key(19.0f, longArrayOf(0xFF2B2A6B, 0xFF6A4C93, 0xFFD08AA2, 0xFF5A4C86, 0xFF1F1A3E, 0xFF140F2A), 0.6f),
        Key(20.2f, longArrayOf(0xFF0E1838, 0xFF1E2D5E, 0xFF3E5390, 0xFF34487F, 0xFF0C142D, 0xFF070C1E), 1f),
        Key(24f, nightKey, 1f),
    )

    fun at(hour: Float): SkyColors {
        val h = ((hour % 24f) + 24f) % 24f
        var i = 0
        while (i < keys.size - 2 && h >= keys[i + 1].hour) i++
        val a = keys[i]; val b = keys[i + 1]
        val t = ((h - a.hour) / (b.hour - a.hour)).coerceIn(0f, 1f)
        fun m(k: Int) = lerp(Color(a.colors[k]), Color(b.colors[k]), t)
        return SkyColors(m(0), m(1), m(2), m(3), m(4), m(5), a.night + (b.night - a.night) * t)
    }

    /**
     * How well dark text reads on [c], 0 to 1. Dark and white text read equally at a relative
     * luminance of about 0.2; the change happens over a narrow band around it.
     */
    fun dayness(c: Color): Float {
        val x = ((c.luminance() - 0.17f) / 0.07f).coerceIn(0f, 1f)
        return x * x * (3 - 2 * x)
    }

    /** The colour the page's text is judged against: half-way down the upper sky. */
    fun behindText(hour: Float): Color = at(hour).let { lerp(it.top, it.mid, 0.5f) }
}

/** The sky now: the hour, and [tone] from 0 (light text, dark glass) to 1 (dark text, light glass). */
@Stable
class SkyTone {
    var hour by mutableFloatStateOf(com.arkhins.akashic.platform.localHour())
    internal var target by mutableIntStateOf(if (SkyKeys.dayness(SkyKeys.behindText(hour)) >= 0.5f) 1 else 0)
    var tone by mutableFloatStateOf(target.toFloat())
}

/** True on a page drawn over the sky. */
val LocalSkyOn = staticCompositionLocalOf { false }

/**
 * Follows the clock, or stays at [fixedMinute] (minutes after midnight) when one is set. Text and glass never sit half-way: they flip together to whichever reads better
 * on the sky, with a little hysteresis so they don't flicker at the edge, in a 0.6 s fade.
 */
@Composable
fun rememberSkyTone(fixedMinute: Int? = null): SkyTone {
    val sky = remember { SkyTone() }
    LaunchedEffect(fixedMinute) {
        while (true) {
            sky.hour = fixedMinute?.let { it / 60f } ?: com.arkhins.akashic.platform.localHour()
            val d = SkyKeys.dayness(SkyKeys.behindText(sky.hour))
            sky.target = if (sky.target == 1) (if (d < 0.35f) 0 else 1) else (if (d > 0.65f) 1 else 0)
            if (fixedMinute != null) break // a fixed sky doesn't move
            delay(20_000)
        }
    }
    val tone by animateFloatAsState(sky.target.toFloat(), tween(600))
    androidx.compose.runtime.SideEffect { sky.tone = tone }
    return sky
}

/**
 * The page's colours over the sky: the light and dark schemes blended by [tone], the cards as glass
 * (white, or a deep blue, see-through) and the quiet text a step stronger so it reads on the sky.
 */
fun skyScheme(light: ColorScheme, dark: ColorScheme, tone: Float): ColorScheme {
    val e = tone.coerceIn(0f, 1f)
    fun m(d: Color, l: Color) = lerp(d, l, e)
    val glass = lerp(Color(0xFF141A30).copy(alpha = 0.55f), Color.White.copy(alpha = 0.68f), e)
    val glass2 = lerp(Color(0xFF2A3160).copy(alpha = 0.55f), Color.White.copy(alpha = 0.46f), e)
    val glass3 = lerp(Color(0xFF39407A).copy(alpha = 0.6f), Color.White.copy(alpha = 0.58f), e)
    val base = if (e >= 0.5f) light else dark
    return base.copy(
        primary = m(dark.primary, light.primary), onPrimary = m(dark.onPrimary, light.onPrimary),
        primaryContainer = m(dark.primaryContainer, light.primaryContainer), onPrimaryContainer = m(dark.onPrimaryContainer, light.onPrimaryContainer),
        secondary = m(dark.secondary, light.secondary), tertiary = m(dark.tertiary, light.tertiary),
        background = m(Color(0xFF151A33), Color(0xFFF4F0F8)), onBackground = m(Color(0xFFF2F3F8), Color(0xFF161A22)),
        surface = m(Color(0xFF151A33), Color(0xFFF4F0F8)), onSurface = m(Color(0xFFF2F3F8), Color(0xFF161A22)),
        surfaceVariant = glass2, onSurfaceVariant = m(Color(0xFFC9CEDD), Color(0xFF454C5C)),
        surfaceContainerLowest = glass, surfaceContainerLow = glass,
        surfaceContainer = glass2, surfaceContainerHigh = glass2, surfaceContainerHighest = glass3,
        outline = m(Color(0xFF9AA2B8), Color(0xFF6B7383)),
        outlineVariant = m(Color.White.copy(alpha = 0.12f), Color(0xFF161A22).copy(alpha = 0.08f)),
        error = m(dark.error, light.error), onError = m(dark.onError, light.onError),
        errorContainer = m(dark.errorContainer, light.errorContainer), onErrorContainer = m(dark.onErrorContainer, light.onErrorContainer),
        inverseSurface = m(dark.inverseSurface, light.inverseSurface), inverseOnSurface = m(dark.inverseOnSurface, light.inverseOnSurface),
    )
}

/**
 * True holds the sky still: no stars twinkling or birds flying. The screenshot tests set it, since
 * the sky's timer, waking on its own thread, can deadlock with a scene rendered by hand.
 */
val LocalStillSky = staticCompositionLocalOf { false }

/** The sky itself, filling its space; it stays put while the page scrolls over it. */
@Composable
fun SkyBackground(sky: SkyTone, modifier: Modifier = Modifier) {
    val scene = remember { SkyScene() }
    var frame by remember { mutableLongStateOf(0L) }
    // About 20 frames a second: enough for the stars and birds, and light on the battery. The hills,
    // trees, sun and moon are drawn once a minute into a picture (see SkyScene.still).
    if (!LocalStillSky.current) LaunchedEffect(Unit) { while (true) { withFrameMillis { frame = it }; delay(50) } }
    Canvas(modifier.fillMaxSize()) { scene.draw(this, sky.hour, frame) }
}

/** The scene's fixed parts, laid out once for a size; only the colours change with the hour. */
private class SkyScene {
    private class Star(val x: Float, val y: Float, val r: Float, val tw: Float, val a: Float)
    private class Bird(var x: Float, val y: Float, val s: Float, val v: Float, var f: Float)
    private class Tree(val x: Float, val y: Float, val h: Float, val w: Float, val layer: Int)
    private class Meteor(var x: Float, var y: Float, val v: Float, val len: Float, var life: Int = 0)

    private val rnd = Random(11)
    private val stars = List(70) { Star(rnd.nextFloat(), rnd.nextFloat() * 0.7f, 0.5f + rnd.nextFloat() * 0.9f, rnd.nextFloat() * 6.28f, 0.3f + rnd.nextFloat() * 0.6f) }
    private val birds = List(5) { Bird(rnd.nextFloat(), 70f + rnd.nextFloat() * 130f, 3f + rnd.nextFloat() * 2f, 0.12f + rnd.nextFloat() * 0.14f, rnd.nextFloat() * 6.28f) }
    private val meteors = mutableListOf<Meteor>()
    private var laidFor = Size.Zero
    private var hills: List<Pair<Path, Float>> = emptyList()
    private var trees: List<Tree> = emptyList()
    private var lastFrame = 0L

    /** The hills in the design's units (a 300-wide phone), squashed into the bottom of the page. */
    private fun layout(size: Size) {
        laidFor = size
        val w = size.width; val h = size.height; val s = w / 300f
        val squash = { y: Float -> h - (h - y) * 0.5f }
        fun layer(base: Float, amp: Float, f: Float, ph: Float, tilt: Float): List<Offset> {
            val pts = mutableListOf<Offset>()
            var xd = -10f
            while (xd <= 310f) {
                val x = xd * s
                val y = base + tilt * s * (xd / 300f) - amp * s * (0.62f * sin(xd * f + ph) + 0.38f * sin(xd * f * 2.3f + ph * 1.9f))
                pts += Offset(x, squash(y)); xd += 4f
            }
            return pts
        }
        val ridges = listOf(
            layer(h * .62f, 26f, .012f, 1.1f, -18f), layer(h * .68f, 22f, .016f, 2.6f, 10f), layer(h * .74f, 18f, .019f, .4f, -24f),
            layer(h * .81f, 14f, .022f, 3.3f, 20f), layer(h * .86f, 9f, .014f, 1.9f, 46f),
        )
        hills = ridges.map { pts ->
            val p = Path().apply { moveTo(pts.first().x, h); pts.forEach { lineTo(it.x, it.y) }; lineTo(pts.last().x, h); close() }
            p to pts.minOf { it.y }
        }
        val r = Random(7)
        val out = mutableListOf<Tree>()
        fun plant(ridge: List<Offset>, layerIndex: Int, from: Float, to: Float, hMin: Float, hMax: Float, gapA: Float, gapB: Float) {
            var xd = from
            while (xd < to) {
                val i = ((xd + 10f) / 4f).toInt().coerceIn(0, ridge.size - 1)
                val th = (hMin + r.nextFloat() * (hMax - hMin)) * s
                out += Tree(xd * s, ridge[i].y + 3f * s, th, th * (0.2f + r.nextFloat() * 0.05f), layerIndex)
                xd += gapA + r.nextFloat() * (gapB - gapA)
            }
        }
        plant(ridges[3], 3, 10f, 120f, 9f, 16f, 5f, 9f); plant(ridges[3], 3, 215f, 290f, 8f, 14f, 5f, 10f)
        plant(ridges[4], 4, -4f, 80f, 24f, 46f, 7f, 12f); plant(ridges[4], 4, 180f, 310f, 20f, 42f, 7f, 13f)
        trees = out
    }

    private fun pine(t: Tree): Path = Path().apply {
        for (i in 0 until 5) {
            val top = t.y - t.h + i * t.h * .16f
            val bottom = top + t.h * .3f
            val half = t.w * (.35f + i * .16f)
            moveTo(t.x, top)
            quadraticTo(t.x + half * .4f, bottom - t.h * .08f, t.x + half, bottom)
            lineTo(t.x - half, bottom)
            quadraticTo(t.x - half * .4f, bottom - t.h * .08f, t.x, top)
        }
        addRect(androidx.compose.ui.geometry.Rect(t.x - .8f, t.y - t.h * .1f, t.x + .8f, t.y + 3f))
    }

    private var pines: Map<Int, Path> = emptyMap()

    /** The parts that move only with the hour: sun, moon, hills and trees, kept as a picture. */
    private var still: androidx.compose.ui.graphics.ImageBitmap? = null
    private var stillMinute = -1

    private fun drawStill(d: DrawScope, hour: Float) {
        val minute = (hour * 60).toInt()
        val w = d.size.width.toInt().coerceAtLeast(1); val h = d.size.height.toInt().coerceAtLeast(1)
        val old = still
        if (old != null && stillMinute == minute && old.width == w && old.height == h) return
        val img = if (old != null && old.width == w && old.height == h) old else androidx.compose.ui.graphics.ImageBitmap(w, h)
        val canvas = androidx.compose.ui.graphics.Canvas(img)
        // Clear what was drawn the minute before.
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), androidx.compose.ui.graphics.Paint().apply { blendMode = androidx.compose.ui.graphics.BlendMode.Clear })
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(d, d.layoutDirection, canvas, d.size) {
            val s = size.width / 300f
            val k = SkyKeys.at(hour)
            bodies(this, hour, s)
            val five = listOf(lerp(k.far, k.low, .4f), k.far, lerp(k.far, k.near, .35f), lerp(k.far, k.near, .68f), k.near)
            val treeColors = listOf(lerp(k.far, k.tree, .7f), k.tree)
            hills.forEachIndexed { i, (path, top) ->
                drawPath(path, Brush.verticalGradient(listOf(five[i], lerp(five[i], k.low, .55f - i * .09f)), startY = top, endY = top + 70f * s))
                pines[i]?.let { drawPath(it, if (i == 4) treeColors[1] else treeColors[0]) }
            }
        }
        still = img
        stillMinute = minute
    }

    fun draw(d: DrawScope, hour: Float, frameMs: Long) = with(d) {
        if (size != laidFor) {
            layout(size)
            pines = trees.groupBy { it.layer }.mapValues { (_, list) -> Path().apply { list.forEach { addPath(pine(it)) } } }
        }
        val w = size.width; val h = size.height; val s = w / 300f
        val dt = if (lastFrame == 0L) 0f else ((frameMs - lastFrame).coerceIn(0, 100) / 16.7f)
        lastFrame = frameMs
        val k = SkyKeys.at(hour)
        drawRect(Brush.verticalGradient(0f to k.top, 0.55f to k.mid, 1f to k.low, endY = h * .85f))
        // Stars and the odd shooting star, by night.
        if (k.night > .05f) {
            val tf = frameMs / 16.7f
            stars.forEach { q ->
                val a = q.a * (.55f + .45f * sin(tf / 22f + q.tw)) * k.night
                drawCircle(Color.White.copy(alpha = a.coerceIn(0f, 1f)), q.r * s, Offset(q.x * w, q.y * h))
            }
            if (Random.nextFloat() < .012f * ((k.night - .3f) / .7f).coerceAtLeast(0f) * dt) {
                meteors += Meteor(w * (.2f + Random.nextFloat() * .9f), h * (Random.nextFloat() * .25f) - 20f * s, (4f + Random.nextFloat() * 2.5f) * s, (50f + Random.nextFloat() * 45f) * s)
            }
        }
        meteors.removeAll { it.life >= 60 }
        meteors.forEach { m ->
            m.life += maxOf(1, dt.toInt()); m.x -= m.v * .8f * dt; m.y += m.v * .6f * dt
            if (m.y > h * .7f) return@forEach
            val a = sin(PI.toFloat() * m.life / 60f).coerceIn(0f, 1f) * k.night
            val tail = Offset(m.x + m.len * .8f, m.y - m.len * .6f)
            drawLine(Brush.linearGradient(listOf(Color(0xFFECEEFF).copy(alpha = a), Color(0x00ECEEFF)), Offset(m.x, m.y), tail), Offset(m.x, m.y), tail, 1.6f * s, StrokeCap.Round)
        }
        drawStill(this, hour)
        still?.let { drawImage(it) }
        // Birds by day.
        val birdA = (((1 - k.night) - .15f) / .5f).coerceIn(0f, 1f)
        if (birdA > 0f) birds.forEach { b ->
            b.x -= b.v * dt / 300f; b.f += .08f * dt
            if (b.x < -0.04f) b.x = 1.04f
            val x = b.x * w; val y = b.y * s; val sz = b.s * s; val wing = sin(b.f) * sz * .5f
            val p = Path().apply {
                moveTo(x - sz, y - wing); quadraticTo(x - sz * .4f, y - wing * .2f, x, y); quadraticTo(x + sz * .4f, y - wing * .2f, x + sz, y - wing)
            }
            drawPath(p, k.near.copy(alpha = birdA), style = Stroke(1.2f * s))
        }
    }

    /** Sun and moon rise from the hills and stay low, glowing through the cards. */
    private fun bodies(d: DrawScope, hour: Float, s: Float) = with(d) {
        val w = size.width; val h = size.height
        fun at(from: Float, to: Float): Triple<Float, Float, Float>? {
            val len = (to - from + 24f) % 24f
            val t = ((hour - from + 24f) % 24f) / len
            if (t < 0f || t > 1f) return null
            return Triple(w * (0.1f + 0.8f * t), h * 0.84f - sqrt(sin(PI.toFloat() * t).coerceAtLeast(0f)) * h * 0.5f, t)
        }
        val moon = at(18.4f, 6.1f)
        if (moon != null && (hour >= 18.4f || hour <= 6.1f)) {
            val c = Offset(moon.first, moon.second)
            drawCircle(Brush.radialGradient(listOf(Color(0x52DCE4FF), Color(0x00DCE4FF)), c, 70f * s), 70f * s, c)
            drawCircle(Color(0xFFEEF1FF), 16f * s, c)
            listOf(Triple(-5f, -4f, 3.2f), Triple(4f, 2.5f, 4.4f), Triple(-1.5f, 6.5f, 2.1f), Triple(5.5f, -6.5f, 1.8f)).forEach { (dx, dy, r) ->
                drawCircle(Color(0x73AAB4D7), r * s, Offset(c.x + dx * s, c.y + dy * s))
            }
        }
        val sun = at(5.9f, 18.6f)
        if (sun != null && hour in 5.9f..18.6f) {
            val c = Offset(sun.first, sun.second)
            val low = 1 - sin(PI.toFloat() * sun.third)
            val col = if (low > .5f) Color(0xFFFFD6AA) else Color(0xFFFFF6DE)
            val glow = (100f + low * 50f) * s
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .5f + low * .2f), col.copy(alpha = 0f)), c, glow), glow, c)
            drawCircle(col, (26f + low * 6f) * s, c)
        }
    }
}

