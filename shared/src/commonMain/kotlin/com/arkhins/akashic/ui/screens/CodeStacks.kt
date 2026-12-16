package com.arkhins.akashic.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.brandFill
import com.arkhins.akashic.ui.components.brandOf
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.components.contentOn
import com.arkhins.akashic.ui.components.rememberLogo
import kotlin.math.abs
import kotlin.math.roundToInt

// Several accounts on one platform (three GitHubs, two Googles) are one stack on the Codes page,
// told apart by the account each was saved with. Nothing changes in the vault: every account is
// still its own entry, and a platform with one account looks as it always did.

/** The accounts of one platform, the one to show first on top. */
class CodeStack(val key: String, val name: String, val accounts: List<OtpEntry>)

/** The room the accounts take on a card: the one in use and a neighbour above and below. A card with one account keeps the same room, so every card is one size. */
internal val WHEEL_HEIGHT: Dp = 66.dp

/** A code added within this long is the one the Codes page shows first. */
internal const val JUST_ADDED_MS = 10 * 60_000L

/**
 * What makes two codes the same platform: they resolve to the same logo ("GitHub" and "github.com"),
 * or failing a logo they carry the same platform name, capitals aside.
 */
internal fun stackKey(e: OtpEntry): String {
    val name = e.issuer.ifBlank { e.title }
    val brand = brandOf(e.iconId) ?: Brands.find(name)
    return if (brand != null) "brand:" + brand.slug else "name:" + name.trim().lowercase()
}

/**
 * [entries] as stacks, in the order their platforms were first added. Inside a stack a code added a
 * moment ago comes first, then the accounts copied most recently ([recent], newest first), then the
 * rest as they were added.
 */
internal fun stacksOf(entries: List<OtpEntry>, recent: List<String>, now: Long): List<CodeStack> {
    val groups = LinkedHashMap<String, MutableList<OtpEntry>>()
    entries.forEach { groups.getOrPut(stackKey(it)) { mutableListOf() }.add(it) }
    return groups.map { (key, list) ->
        fun fresh(e: OtpEntry) = now - e.createdAt in 0 until JUST_ADDED_MS
        val ordered = list.withIndex().sortedWith(
            compareBy<IndexedValue<OtpEntry>>(
                { if (fresh(it.value)) 0 else 1 },
                { if (fresh(it.value)) -it.value.createdAt else 0L },
                { recent.indexOf(it.value.id).let { i -> if (i < 0) Int.MAX_VALUE else i } },
                { it.index },
            ),
        ).map { it.value }
        // One name when they all agree on it; else the platform's own, as its logo is known.
        val names = list.map { it.issuer.ifBlank { it.title }.trim() }
        val name = if (names.distinctBy { it.lowercase() }.size == 1) names.first()
        else (brandOf(list.first().iconId) ?: Brands.find(names.first()))?.title ?: names.first()
        CodeStack(key, name, ordered)
    }
}

/**
 * How an account reads inside its stack: the account it was saved with, which is what tells two
 * apart. With none saved, or when two in the stack share one, its own platform name is added.
 */
internal fun accountLabel(e: OtpEntry, stack: List<OtpEntry>): String {
    val account = e.account.trim()
    val issuer = e.issuer.trim()
    if (account.isEmpty()) return issuer.ifEmpty { e.title }
    val twin = stack.any { it.id != e.id && it.account.trim().equals(account, true) }
    return if (twin && issuer.isNotEmpty() && stack.any { it.id != e.id && !it.issuer.trim().equals(issuer, true) }) "$issuer · $account" else account
}

/**
 * [s] cut to at most [max] characters. An email loses its middle, so the start and everything from
 * the @ both stay readable; anything else loses its end.
 */
internal fun fitAccount(s: String, max: Int): String {
    if (s.length <= max) return s
    val at = s.lastIndexOf('@')
    if (at <= 0) return s.take((max - 1).coerceAtLeast(1)) + "…"
    val tail = s.substring(at)
    return s.take((max - tail.length - 1).coerceAtLeast(3)) + "…" + tail
}

/** An account on one line, whole when it fits, else cut as [fitAccount] cuts it to the room there is. */
@Composable
internal fun AccountText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Start) {
    val measurer = rememberTextMeasurer()
    var width by remember { mutableIntStateOf(0) }
    val shown = remember(text, style, width) {
        fun fits(t: String) = measurer.measure(t, style, maxLines = 1, softWrap = false).size.width <= width
        if (width <= 0 || fits(text)) text
        else {
            // The longest cut that fits, found by halving.
            // With no room even for the shortest cut, the text is left to lose its end: one "…", not two.
            var lo = 4; var hi = text.length - 1; var best = fitAccount(text, lo).takeIf(::fits) ?: text
            while (lo <= hi) {
                val mid = (lo + hi) / 2
                val t = fitAccount(text, mid)
                if (fits(t)) { best = t; lo = mid + 1 } else hi = mid - 1
            }
            best
        }
    }
    // The room there is comes from the layout itself, so the text can still be as narrow as it is.
    Text(
        shown, style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = textAlign,
        modifier = modifier.layout { measurable, constraints ->
            if (constraints.hasBoundedWidth) width = constraints.maxWidth
            val placed = measurable.measure(constraints)
            layout(placed.width, placed.height) { placed.place(0, 0) }
        },
    )
}

// ---- the big card of a platform with several accounts ----

/**
 * The accounts of a stack as a wheel: the one in use in the middle, its neighbours small above and
 * below. [index] is the one in use. Only a swipe changes it: a tap on a name, the middle one or a
 * neighbour, falls through to the card, which copies the code. Three or more go round, so one
 * direction reaches them all. On a card it is [centred]; under a page's name it starts at the left,
 * and a tap on the middle one is [onMiddle] there. [onStep] stays for screen readers.
 */
@Composable
internal fun AccountWheel(
    id: String, stack: List<OtpEntry>, index: Int, on: Color, onStep: (Int) -> Unit,
    modifier: Modifier = Modifier, centred: Boolean = true, onMiddle: (() -> Unit)? = null,
) {
    val n = stack.size
    val pos = remember(id) { Animatable(index.toFloat()) }
    LaunchedEffect(index, n) {
        val target = if (n > 2) {
            // The short way round.
            var d = (index - pos.value) % n
            if (d > n / 2f) d -= n
            if (d < -n / 2f) d += n
            pos.value + d
        } else index.toFloat()
        pos.animateTo(target, tween(260, easing = FastOutSlowInEasing))
    }
    fun where(i: Int): Float {
        var d = i - pos.value
        if (n > 2) { d = ((d % n) + n) % n; if (d > n / 2f) d -= n }
        return d
    }
    val style = MaterialTheme.typography.bodyMedium
    Box(modifier.fillMaxWidth().height(WHEEL_HEIGHT).clipToBounds(), contentAlignment = if (centred) Alignment.Center else Alignment.CenterStart) {
        stack.forEachIndexed { i, e ->
            val d = where(i)
            val far = abs(d)
            val near = d.roundToInt()
            // One that comes round from the other side is unseen while it crosses.
            if (far < 1.5f) Box(
                Modifier.padding(horizontal = if (centred) 20.dp else 0.dp).fillMaxWidth()
                    .offset { IntOffset(0, (d.coerceIn(-2f, 2f) * 22.dp.toPx()).roundToInt()) }
                    .graphicsLayer {
                        val s = 1f - 0.2f * far.coerceAtMost(1f)
                        if (!centred) transformOrigin = TransformOrigin(0f, 0.5f)
                        scaleX = s; scaleY = s
                        alpha = if (far <= 1f) 1f - 0.5f * far else (0.5f * (1.5f - far) * 2f).coerceAtLeast(0f)
                    }
                    .then(
                        if (near == 0 && onMiddle != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onMiddle() }
                        else if (near != 0) Modifier.semantics { customActions = listOf(CustomAccessibilityAction("Show ${accountLabel(e, stack)}") { onStep(near); true }) }
                        else Modifier,
                    ),
            ) {
                AccountText(accountLabel(e, stack), style.copy(fontWeight = if (far < 0.5f) FontWeight.Bold else FontWeight.Medium), on, Modifier.fillMaxWidth(), if (centred) TextAlign.Center else TextAlign.Start)
            }
        }
    }
}

/**
 * The mark that a card has more accounts to swipe to: a chevron alone, which lifts once every couple
 * of seconds and then rests. It points the way there is something to bring: up, or down when [down]
 * (the last of two). It only shows the way: a tap falls through to the card and copies. Screen
 * readers get "Next account" as an action.
 */
@Composable
internal fun SwipeChevron(on: Color, down: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val lift by rememberInfiniteTransition().animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = 2200
                0f at 0
                0f at 1144 using CubicBezierEasing(0.22f, 0.9f, 0.36f, 1f)
                -6f at 1628 using CubicBezierEasing(0.6f, 0f, 0.8f, 0.3f)
                0f at 2024
                0f at 2200
            },
            RepeatMode.Restart,
        ),
    )
    Box(
        modifier.size(40.dp).semantics { customActions = listOf(CustomAccessibilityAction("Next account") { onClick(); true }) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (down) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp, null,
            Modifier.size(30.dp).offset { IntOffset(0, ((if (down) -lift else lift).dp.toPx()).roundToInt()) }, tint = on.copy(alpha = 0.85f),
        )
    }
}

// ---- a stack in the list ----

/**
 * A platform with several accounts as one card in the list: its logo and name first, then each
 * account with its code and the code that comes next, no lines between them, the logo large and
 * faint behind them all, and one timer for the card. A tap on an account copies its code; a long
 * press opens its page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StackCard(
    state: AppState,
    stack: CodeStack,
    now: Long,
    hidden: (OtpEntry) -> Boolean,
    new: (OtpEntry) -> Boolean,
    onCopy: (OtpEntry) -> Unit,
    onCopyNext: (OtpEntry) -> Unit,
    onOpen: (OtpEntry) -> Unit,
    onNextCounter: (OtpEntry) -> Unit,
) {
    // A picture set on one account (a profile photo) belongs to that account, not the platform:
    // the card shows the platform's own logo unless every account carries the same icon.
    val shared = stack.accounts.map { it.iconId }.distinct().singleOrNull().orEmpty()
    val logo = rememberLogo(state, shared, stack.name)
    val fill = brandFill(logo.color ?: logo.brand?.color ?: MaterialTheme.colorScheme.primary)
    val on = fill.contentOn()
    val quiet = on.copy(alpha = 0.78f)
    val chip = on.copy(alpha = 0.16f)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(fill, lerp(fill, Color.Black, 0.16f))))) {
        CardWatermark(logo, stack.name, on, Modifier.matchParentSize(), size = (70 + stack.accounts.size * 30).coerceAtMost(190).dp)
        Column {
            Row(Modifier.padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(logo, stack.name, 40.dp, Tint.CODE, ring = fill)
                Spacer(Modifier.width(11.dp))
                Text(stack.name, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = on, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${stack.accounts.size} accounts", style = MaterialTheme.typography.labelMedium, color = on.copy(alpha = 0.72f), maxLines = 1)
            }
            stack.accounts.forEach { e ->
                val totp = e.type == OtpType.TOTP
                val step = if (totp) now / 1000 / e.period else 0L
                val code = remember(e, step) { currentCode(e, now) }
                val next = remember(e, step) { nextCode(e, now) }
                val dots = hidden(e)
                Row(
                    Modifier.fillMaxWidth().combinedClickable(onClick = { onCopy(e) }, onLongClick = { onOpen(e) }).padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f, fill = false)) { AccountText(accountLabel(e, stack.accounts), MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), on.copy(alpha = 0.92f)) }
                        if (new(e)) { Spacer(Modifier.width(6.dp)); NewTag(onColour = true, ink = on) }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            if (dots) HIDDEN else Otp.grouped(code),
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 24.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold),
                            color = if (totp && Otp.remainingSeconds(e.period, now) <= 5) on.copy(alpha = 0.72f) else on, maxLines = 1,
                        )
                        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!totp) Box(
                                Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(chip).clickable { onNextCounter(e) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Refresh, "Next code", Modifier.size(16.dp), tint = on) }
                            if (next != null) Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).background(chip).clickable { onCopyNext(e) }.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next code", Modifier.size(12.dp), tint = on)
                                Spacer(Modifier.width(3.dp))
                                Text(if (dots) HIDDEN else Otp.grouped(next), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp), color = on)
                            }
                        }
                    }
                }
            }
            // One timer for the card: the account that runs out first, when their periods differ.
            val lead = stack.accounts.filter { it.type == OtpType.TOTP }.minByOrNull { Otp.remainingSeconds(it.period, now) }
            if (lead != null) {
                Text(
                    "${Otp.remainingSeconds(lead.period, now)}s", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = quiet, maxLines = 1,
                    modifier = Modifier.padding(start = 12.dp, bottom = 4.dp).width(40.dp), textAlign = TextAlign.Center,
                )
                LinearProgressIndicator(
                    progress = { Otp.remainingFraction(lead.period, now) },
                    modifier = Modifier.fillMaxWidth().height(3.dp), color = on.copy(alpha = 0.9f), trackColor = on.copy(alpha = 0.2f),
                    gapSize = 0.dp, drawStopIndicator = {},
                )
            } else Spacer(Modifier.height(6.dp))
        }
    }
}

// ---- on a code's own page ----

/** A platform's accounts, each with its code; a tap moves the page to that one. */
@Composable
internal fun AccountsSheet(stack: CodeStack, currentId: String, now: Long, hidden: Boolean, onPick: (OtpEntry) -> Unit, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    KitSheet(stack.name, Tint.CODE, Icons.Rounded.SwitchAccount, onDismiss, subtitle = "${stack.accounts.size} accounts") { close ->
        Spacer(Modifier.height(10.dp))
        stack.accounts.forEach { e ->
            val mine = e.id == currentId
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier.padding(top = 4.dp).fillMaxWidth().clip(shape)
                    .background(if (mine) c.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .border(1.dp, if (mine) c.primary.copy(alpha = 0.45f) else Color.Transparent, shape)
                    .clickable { close { if (!mine) onPick(e) } }.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { AccountText(accountLabel(e, stack.accounts), MaterialTheme.typography.bodyMedium, c.onSurface) }
                Text(
                    if (hidden) HIDDEN else Otp.grouped(currentCode(e, now)),
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold),
                    color = c.onSurfaceVariant, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 10.dp),
                )
                Box(Modifier.padding(start = 8.dp).size(20.dp)) { if (mine) Icon(Icons.Rounded.Check, "This one", Modifier.size(20.dp), tint = c.primary) }
            }
        }
    }
}
