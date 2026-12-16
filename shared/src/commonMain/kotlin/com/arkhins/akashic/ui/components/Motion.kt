package com.arkhins.akashic.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin

/*
 * Motion while scrolling, as on an iPhone: rows and cards grow in from a little smaller as they come
 * up from the bottom and shrink away under the top, each giving a light tick as it settles. The tab
 * bar floats over the page, slides away while scrolling down and comes back on the way up.
 */

/** The floating tab bar's state: scrolled away, and how many open pages have their own bar at the foot. */
@Stable
class BarState {
    var away by mutableStateOf(false)
    var forms by mutableIntStateOf(0)
    /** The bar's height on screen while it shows, in pixels; 0 while it is away. */
    var shownHeight by mutableFloatStateOf(0f)

    /** Watches the page's scrolling: down sends the bar away, up brings it back. Never takes any scroll. */
    fun watcher(hides: () -> Boolean) = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (!hides()) { away = false; return Offset.Zero }
            if (consumed.y < -6f) away = true else if (consumed.y > 6f) away = false
            return Offset.Zero
        }
    }
}

/** The floating bar of the open app; null where there is none (the unlock screen, sheets, the Windows app). */
val LocalBar = staticCompositionLocalOf<BarState?> { null }

/** What the Motion and haptics settings ask for, with the device's own haptics for the scroll ticks. */
class Motion(val grow: Boolean, val ticks: Boolean, val strength: Int, private val haptics: HapticFeedback, val bar: BarState?) {
    private var lastTick = 0L

    fun tick() {
        val now = com.arkhins.akashic.platform.nowMillis()
        if (now - lastTick < 45) return
        lastTick = now
        haptics.performHapticFeedback(
            when (strength) { 0 -> HapticFeedbackType.SegmentFrequentTick; 2 -> HapticFeedbackType.ContextClick; else -> HapticFeedbackType.SegmentTick }
        )
    }
}

/** Null inside sheets and on pages that don't move this way. */
val LocalMotion = staticCompositionLocalOf<Motion?> { null }

/**
 * Taps and holds can be switched off on their own in the settings: this passes on only what is on.
 * A hold (a long press, a copy or a page opened by holding) is [HapticFeedbackType.LongPress].
 */
class ChosenHaptics(private val real: HapticFeedback, private val taps: Boolean, private val holds: Boolean) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val hold = hapticFeedbackType == HapticFeedbackType.LongPress
        if ((hold && holds) || (!hold && taps)) real.performHapticFeedback(hapticFeedbackType)
    }
}

/**
 * A row or card on a scrolling page, stacking at both edges like the iPhone's notifications: a card
 * reaching the bottom (or the top) stops there, and the ones after it tuck under it, each a thin,
 * slightly smaller strip peeking out, two deep. A card going under darkens as it sinks, takes the
 * front card's shadow along its edge and softens with a little blur (Android 12+ and Windows), so
 * it reads as going behind, not just shrinking. A tick plays as a card settles in full view. Its
 * place on the page never changes, only how it is drawn.
 */
@Composable
fun Modifier.growIn(): Modifier = edgeMotion(flat = false)

/**
 * A heading or other bare text between cards: it doesn't stack. Reaching the stack at either
 * edge it fades and stops at the stack's line, so it never slides over the tucked cards.
 */
@Composable
fun Modifier.sinkAway(): Modifier = edgeMotion(flat = true)

@Composable
private fun Modifier.edgeMotion(flat: Boolean): Modifier {
    val m = LocalMotion.current ?: return this
    val dark = isDark()
    if (!m.grow && !m.ticks) return this
    val density = LocalDensity.current
    val window = LocalWindowInfo.current
    val top = WindowInsets.statusBars.getTop(density) + with(density) { 6.dp.toPx() }
    val bottomInset = WindowInsets.navigationBars.getBottom(density).toFloat()
    val g = with(density) { StackSizes(peek = 8.dp.toPx(), gap = 6.dp.toPx(), shadow = 14.dp.toPx(), blur = 5.dp.toPx()) }
    val lift = with(density) { 2.dp.toPx() }
    val state = remember { GrowState() }
    return this
        .onGloballyPositioned { c ->
            val y = c.positionInWindow().y
            val h = c.size.height.toFloat()
            // Each stack leaves room beside its front card for two strips: above the bar at the
            // bottom, under the status bar at the top.
            val floor = window.containerSize.height - bottomInset - (m.bar?.shownHeight ?: 0f) - 2 * g.peek - lift
            val ceiling = top + 2 * g.peek + lift
            val below = (y + h - floor).coerceAtLeast(0f)
            val above = (ceiling - y).coerceAtLeast(0f)
            val settled = below <= 0f && above <= 0f
            if (m.ticks && state.y != null && state.y != y && settled && !state.settled) m.tick()
            state.y = y
            state.settled = settled
            state.h = h
            // A card this tall is being read, not passed by: it stops at the line instead of stacking.
            state.tallAt = window.containerSize.height * 0.4f
            state.below = below
            state.above = above
        }
        .graphicsLayer {
            if (!m.grow) return@graphicsLayer
            val h = state.h
            if (flat || h > state.tallAt) {
                // Shown only between the two lines; the part past one is where the stack is.
                val above = state.above; val below = state.below
                if (h <= 0f || (above <= 0f && below <= 0f)) return@graphicsLayer
                val from = above.coerceIn(0f, h)
                clip = true
                shape = Band(from, (h - below).coerceIn(from, h))
                if (flat) alpha = (1f - maxOf(above, below) / h * 1.4f).coerceIn(0f, 1f)
                return@graphicsLayer
            }
            val st = stackOf(state.below, state.above, h, g) ?: return@graphicsLayer
            // Pinned at its edge, each card a strip further out than the one in front.
            val pinned = st.over - g.peek * st.shown
            translationY = if (st.down) -pinned else pinned
            transformOrigin = TransformOrigin(0.5f, if (st.down) 1f else 0f)
            scaleX = st.shrink; scaleY = st.shrink
            // Only the part beyond the card in front shows, so a strip never covers it, whatever draws first.
            if (st.hidden || st.strip < state.h) { clip = true; shape = Band(st.from(state.h), st.to(state.h)) }
            // The third card fades out instead of piling up.
            alpha = if (st.d > 2f) (1f - (st.d - 2f) / 0.6f).coerceIn(0f, 1f) else 1f
            val blur = g.blur * ((st.d - 0.3f) / 1.7f).coerceIn(0f, 1f)
            if (blur > 0.5f) renderEffect = BlurEffect(blur, blur, TileMode.Decal)
            // Drawn on its own, so the darkening below touches only the card, not around its corners.
            compositingStrategy = CompositingStrategy.Offscreen
        }
        .drawWithContent {
            drawContent()
            if (!m.grow || flat || size.height > state.tallAt) return@drawWithContent
            val st = stackOf(state.below, state.above, size.height, g) ?: return@drawWithContent
            if (st.hidden) return@drawWithContent
            // Darker the deeper it sits: a quarter at the first strip, nearly half at the second.
            // Lighter on a light page, where black turns the cards muddy grey.
            val dim = (if (dark) 0.25f else 0.09f) * st.d.coerceAtMost(1f) + (if (dark) 0.2f else 0.08f) * (st.d - 1f).coerceIn(0f, 1f)
            drawRect(Color.Black.copy(alpha = dim), blendMode = BlendMode.SrcAtop)
            // The front card's shadow along the edge it covers.
            val shade = Color.Black.copy(alpha = (if (dark) 0.3f else 0.1f) * (st.d * 2f).coerceAtMost(1f))
            val edge = if (st.down) st.from(size.height) else st.to(size.height)
            // Never longer than half the strip that shows, or a thin strip turns into a dark bar.
            val reach = minOf(g.shadow, (st.to(size.height) - st.from(size.height)) * 0.5f)
            val brush = if (st.down) Brush.verticalGradient(listOf(shade, Color.Transparent), startY = edge, endY = edge + reach)
            else Brush.verticalGradient(listOf(Color.Transparent, shade), startY = edge - reach, endY = edge)
            drawRect(brush, blendMode = BlendMode.SrcAtop)
        }
}

private class StackSizes(val peek: Float, val gap: Float, val shadow: Float, val blur: Float)

/**
 * Where a card sits in a stack: [d] cards deep (0 the front card, 1 the strip under it), at the
 * bottom ([down]) or the top, with [strip] pixels of it still showing.
 */
private class StackPlace(val d: Float, val down: Boolean, val over: Float, val strip: Float, val shrink: Float) {
    val shown get() = d.coerceAtMost(2f)
    val hidden get() = d > 2.6f
    /** The shown band of the card, in its own pixels. */
    fun from(h: Float) = if (hidden) h else if (down) (h - strip).coerceAtLeast(0f) else 0f
    fun to(h: Float) = if (hidden) h else if (down) h else strip.coerceAtMost(h)
}

private fun stackOf(below: Float, above: Float, h: Float, g: StackSizes): StackPlace? {
    if (h <= 0f) return null
    // A card taller than the screen is past both edges at once: it scrolls as it is.
    if (below > 0f && above > 0f) return null
    val down = below > 0f
    val over = if (down) below else above
    if (over <= 0f) return null
    val step = h + g.gap
    val d = over / step
    val shrink = 1f - 0.04f * d.coerceAtMost(2f)
    // While it sinks under the card in front, the part not yet covered; after that, one strip.
    val strip = (if (d < 1f) step * (1f - d) + g.peek * d else g.peek) / shrink
    return StackPlace(d, down, over, strip, shrink)
}

/** A card's band from [from] to [to], in its own pixels: the strip of a stacked card. */
private class Band(private val from: Float, private val to: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rectangle(Rect(0f, from.coerceIn(0f, size.height), size.width, to.coerceIn(0f, size.height)))
}

@Stable
private class GrowState {
    var below by mutableFloatStateOf(0f)
    var above by mutableFloatStateOf(0f)
    var h = 0f
    var tallAt = Float.MAX_VALUE
    var y: Float? = null
    var settled = true
}
