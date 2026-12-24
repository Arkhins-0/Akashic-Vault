package com.arkhins.akashic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// The Akashic kit, "Calm": quiet cards a step brighter than the page, and one colour per kind of
// item, shown as a soft tile with the item's symbol in its colour. The same colour and symbol stand
// for a kind on every screen.

/** One colour per kind of item, so a kind is known by its colour on every screen. */
enum class Tint(private val light: Long, private val dark: Long) {
    /** 2FA codes. */
    CODE(0xFF6366F1, 0xFFA5B4FC),
    /** Passwords and websites. */
    LOGIN(0xFF0EA5E9, 0xFF7DD3FC),
    /** Recovery codes. */
    RECOVERY(0xFF14B8A6, 0xFF5EEAD4),
    /** API keys and tokens. */
    API(0xFFF59E0B, 0xFFFCD34D),
    /** .env files. */
    ENV(0xFF22C55E, 0xFF86EFAC),
    /** Keystores and certificates. */
    KEYSTORE(0xFFF97316, 0xFFFDBA74),
    /** Projects (repos). */
    PROJECT(0xFFF43F5E, 0xFFFDA4AF),
    /** Cloud configs: GitHub Actions, Vercel, Windows apps and other services. */
    CLOUD(0xFFA855F7, 0xFFD8B4FE),
    /** Firebase. */
    FIREBASE(0xFFEA580C, 0xFFFB923C),
    /** Payment cards. */
    CARD(0xFFEC4899, 0xFFF9A8D4),
    /** Bank accounts. */
    BANK(0xFF65A30D, 0xFFBEF264),
    /** Payment apps and their UPI IDs. */
    UPI(0xFF2563EB, 0xFF93C5FD),
    /** Passcodes and PINs. */
    PASSCODE(0xFFC026D3, 0xFFF0ABFC),
    /** Personal IDs and certificates: Aadhaar, PAN, a licence. */
    ID(0xFF0891B2, 0xFF67E8F9),
    /** Vehicles: the RC, insurance, PUC. The yellow of a number plate. */
    VEHICLE(0xFFCA8A04, 0xFFFDE047),
    /** Contacts and birthdays. Emerald. */
    CONTACT(0xFF059669, 0xFF6EE7B7),
    /** Yggdrasil, the family tree. Amber, like the tree's bark. */
    FAMILY(0xFFB45309, 0xFFFBBF24),
    /** Anything without a meaning of its own. */
    NEUTRAL(0xFF64748B, 0xFFA3ACBA),
    /** Deleting and warnings. */
    DANGER(0xFFE11D48, 0xFFFB7185);

    /** The full colour, for symbols, picked for the page's brightness. */
    val color: Color @Composable get() = Color(if (isDark()) dark else light)

    /** The colour for text and small symbols on a soft fill: a little deeper in light, so it reads. */
    val ink: Color @Composable get() = if (isDark()) Color(dark) else lerp(Color(light), Color.Black, 0.18f)

    /** The soft fill behind a symbol: the colour at 12 % (light) or 16 % (dark) over a card. */
    val soft: Color @Composable get() = color.copy(alpha = if (isDark()) 0.16f else 0.12f).compositeOver(cardColor())

    /** The light shade: deep enough for white on top in both themes. */
    val solid: Color get() = Color(light)
}

@Composable
internal fun isDark() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** True inside a sheet: its cards stand out from the sheet more than a page's do from the sky. */
val LocalInSheet = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * A card's fill: white on the light grey page, a lifted grey on the dark one. In a sheet the
 * page's see-through fill would all but vanish, so there it is a firmer, solid step off the sheet.
 */
@Composable
fun cardColor(): Color {
    val c = MaterialTheme.colorScheme
    return when {
        LocalInSheet.current -> lerp(c.background, c.onSurface, if (isDark()) 0.09f else 0.055f)
        isDark() -> c.surfaceContainerLow
        else -> c.surfaceContainerLowest
    }
}

/**
 * A card: the card fill, rounded, clipped. [tint] is kept for callers; cards are quiet, the tile
 * carries the colour. In a sheet it also gets a hairline edge.
 */
@Composable
fun Modifier.softCard(tint: Tint, shape: Shape = RoundedCornerShape(20.dp)): Modifier =
    this.clip(shape).background(cardColor())
        .then(if (LocalInSheet.current) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), shape) else Modifier)

/** A tinted block, for notes and highlights: the tint's soft fill. */
@Composable
fun Modifier.tintCard(tint: Tint, shape: Shape = RoundedCornerShape(16.dp)): Modifier =
    this.clip(shape).background(tint.soft)

/**
 * [icon] the way a tile shows it: a known service's mark (GitHub, Firebase, Cloudflare) as its real
 * logo in its own colours, any other symbol in [ink]. The tile behind it keeps its own colour.
 */
@Composable
fun TileIcon(icon: ImageVector, modifier: Modifier, ink: Color, description: String? = null) {
    // Material symbols are named "Rounded.Key"; a service's mark carries the service's name.
    val brand = remember(icon) { if ('.' in icon.name) null else Brands.norm(icon.name).let { n -> BrandCatalog.all.firstOrNull { n in it.keys } } }
    val logo = rememberColorLogo(brand)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // On a dark tile a black logo (GitHub, Vercel) is drawn in white. An all-white logo on a light tile would vanish, so it stays in the tile's colour.
    when {
        logo == null || (!dark && logo.allLight) -> Icon(icon, description, modifier, tint = ink)
        else -> Image(if (dark) logo.onDark else logo.image, description, modifier)
    }
}

/** A soft tile of [tint] with the symbol in the tint's colour, or a service's own logo. */
@Composable
fun TintTile(icon: ImageVector, tint: Tint, size: Dp = 48.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(tint.soft), contentAlignment = Alignment.Center) {
        TileIcon(icon, Modifier.size(size * 0.52f), tint.ink)
    }
}

/** A soft tile of [tint] with the first letter of [name] in the tint's colour. */
@Composable
fun LetterTile(name: String, tint: Tint, size: Dp = 48.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(tint.soft), contentAlignment = Alignment.Center) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?", color = tint.ink, maxLines = 1,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.5f).sp, fontWeight = FontWeight.Bold),
        )
    }
}

// ---- page frame ----

/** The top of a pushed page: back on the left, small action tiles (edit, share, delete) on the right. */
@Composable
fun TopBar(onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
    }
}

/** A 44dp toolbar tile for a page action. Never a bare floating icon. */
@Composable
fun ToolbarAction(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
            .background(if (danger) Tint.DANGER.soft else cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(21.dp), tint = if (danger) Tint.DANGER.ink else c.onSurface)
    }
}

/**
 * The header of an item's page: an eyebrow (what kind of thing it is) in the item's colour, a big
 * title, a quiet line under it, and the item's tile on the right.
 */
@Composable
fun DetailHeader(eyebrow: String, title: String, subtitle: String?, tint: Tint, below: (@Composable () -> Unit)? = null, modifier: Modifier = Modifier, tile: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        tile()
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(eyebrow, style = MaterialTheme.typography.labelLarge, color = tint.ink)
            Spacer(Modifier.height(2.dp))
            Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = (-0.5).sp), color = MaterialTheme.colorScheme.onBackground, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            below?.invoke()
        }
    }
}

/** The top of a settings or tool page: back, then the page's symbol, what it belongs to and its name. */
@Composable
fun PageTop(onBack: (() -> Unit)?, eyebrow: String, title: String, subtitle: String?, tint: Tint, icon: ImageVector, actions: @Composable RowScope.() -> Unit = {}) {
    if (onBack != null) TopBar(onBack, actions) else Spacer(Modifier.height(28.dp))
    DetailHeader(eyebrow, title, subtitle, tint) { TintTile(icon, tint, 84.dp) }
}

/** A section title: small rose caps with a hairline running to the edge. */
@Composable
fun Section(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 24.dp, end = 18.dp, top = 22.dp, bottom = 8.dp).sinkAway(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

/**
 * A small icon button at the end of a [Section] title: add, paste, open a file. It stands in for
 * a row of words; [label] is what a screen reader says.
 */
@Composable
fun SectionAction(icon: ImageVector, label: String, tint: Tint, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.padding(start = 6.dp).size(34.dp).clip(RoundedCornerShape(11.dp)).background(tint.soft)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(19.dp), tint = tint.ink) }
}

// ---- cards ----

/**
 * A list item: a soft card in the item's colour with its tile, title and one quiet line, and a
 * chevron (or [trailing]) at the end. [below] holds tags or a warning under the text.
 */
@Composable
fun ItemCard(
    tint: Tint,
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    tile: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = { Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.outline) },
    below: (@Composable ColumnScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(tint)
            .then(if (onClick != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            tile()
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!detail.isNullOrBlank()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing?.invoke()
        }
        if (below != null) {
            Spacer(Modifier.height(12.dp))
            below()
        }
    }
}

/** Builds the rows of a [Group]; each row floats on its own card. */
class GroupScope {
    internal val rows = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) { rows += content }
}

/** Rows as separate floating cards, like a settings group. */
@Composable
fun Group(modifier: Modifier = Modifier, build: GroupScope.() -> Unit) {
    val rows = GroupScope().apply(build).rows
    if (rows.isEmpty()) return
    // Each row floats on its own card, a little apart, with no lines between.
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Box(Modifier.fillMaxWidth().growIn().clip(RoundedCornerShape(18.dp)).background(cardColor())) { row() }
        }
    }
}

/**
 * A secret or value in a [Group]: a quiet label over the value, with show and copy buttons.
 * Tapping the row copies. Secrets show as dots until shown.
 */
@Composable
fun FieldRow(
    label: String,
    value: String,
    secret: Boolean = false,
    shown: Boolean = false,
    mono: Boolean = false,
    masked: String? = null,
    onToggle: (() -> Unit)? = null,
    /** A picture for what the value is, on a small tile before it. */
    icon: ImageVector? = null,
    tint: Tint = Tint.NEUTRAL,
    onCopy: (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .then(if (onCopy != null) Modifier.clickable(onClick = onCopy) else Modifier)
            .padding(start = if (icon != null) 14.dp else 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { TintTile(icon, tint, 36.dp); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            val hidden = secret && !shown
            val monoText = mono || (secret && shown)
            // Fingerprints and other long mono values break after a colon, never inside a byte.
            val text = when {
                hidden -> masked ?: "•".repeat(minOf(value.length, 14).coerceAtLeast(6))
                monoText -> value.replace(":", ":\u200B")
                else -> value
            }
            val base = if (monoText && value.length > 24) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
            LinedText(
                text,
                base.copy(fontFamily = if (monoText) FontFamily.Monospace else base.fontFamily),
                c.onSurface, maxLines = when { hidden -> 1; secret -> 6; else -> 12 },
            )
        }
        if (secret && onToggle != null) {
            IconButton(onToggle) { Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show", tint = c.onSurfaceVariant) }
        }
        if (onCopy != null) {
            IconButton(onCopy) { Icon(Icons.Rounded.ContentCopy, "Copy $label", Modifier.size(20.dp), tint = c.onSurfaceVariant) }
        }
    }
}

/** A row in a [Group] that goes somewhere or does something: a small solid tile, title, quiet line, chevron. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LinkRow(
    icon: ImageVector,
    tint: Tint,
    title: String,
    detail: String? = null,
    value: String? = null,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    // A long press copies the row's line (or its title), so an id or a name never has to be retyped.
    val app = LocalAppState.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val copy: (() -> Unit)? = if (app == null) null else {
        { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); app.copy(scope, title, detail?.takeIf { it.isNotBlank() } ?: title) }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .then(when {
                onClick != null && copy != null -> Modifier.combinedClickable(onClick = onClick, onLongClick = copy)
                onClick != null -> Modifier.clickable(onClick = onClick)
                copy != null -> Modifier.pointerInput(title, detail) { detectTapGestures(onLongPress = { copy() }) }
                else -> Modifier
            })
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(icon, if (danger) Tint.DANGER else tint, 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = if (danger) Tint.DANGER.ink else c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) Text(value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint.ink, modifier = Modifier.padding(end = 4.dp))
        when {
            trailing != null -> trailing()
            onClick != null && !danger -> Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = c.outline)
        }
    }
}

/**
 * One quick action: a symbol, a title, a line saying exactly what it does, and a mark for the
 * kind of action at the end (copy, save, or a chevron). Lay several out with [QuickActions].
 */
class QuickAction(
    val icon: ImageVector,
    val label: String,
    val detail: String? = null,
    val action: ImageVector? = null,
    val onClick: () -> Unit,
)

/**
 * Quick actions as icon tiles: a symbol and a word or two each, three to a row (two when there
 * are two or four, one wide tile when alone). The corner mark says what a tap does (copies, saves).
 * Holding a tile shows its longer line under the grid.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickActions(tint: Tint, actions: List<QuickAction>, modifier: Modifier = Modifier, /** False inside a sheet, which has its own side margins. */ inset: Boolean = true) {
    if (actions.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    var hint by remember { mutableStateOf<String?>(null) }
    val columns = when (actions.size) { 1 -> 1; 2, 4 -> 2; else -> 3 }
    Column(modifier.fillMaxWidth().padding(horizontal = if (inset) 16.dp else 0.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.chunked(columns).forEach { line ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).growIn(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { a ->
                    val press = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(if (inset) cardColor() else c.surfaceContainerHigh)
                        .combinedClickable(
                            onLongClick = { if (!a.detail.isNullOrBlank()) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); hint = if (hint == a.detail) null else a.detail } },
                            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); a.onClick() },
                        )
                    if (columns == 1) {
                        Row(press.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            TintTile(a.icon, tint, 40.dp)
                            Text(a.label, style = MaterialTheme.typography.titleMedium, color = c.onSurface, modifier = Modifier.weight(1f).padding(start = 14.dp, end = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(a.action ?: Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = c.outline)
                        }
                    } else {
                        Box(press) {
                            if (a.action != null) Icon(a.action, null, Modifier.align(Alignment.TopEnd).padding(10.dp).size(14.dp), tint = c.outline)
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(horizontal = 8.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                TintTile(a.icon, tint, 40.dp)
                                Spacer(Modifier.height(8.dp))
                                Text(a.label, style = MaterialTheme.typography.labelLarge, color = c.onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp)) }
    }
}

/**
 * A small action inside a card: an icon and a word on a soft pill in the card's colour.
 * Several sit side by side (give each a weight) at the foot of a list, like Add and Paste.
 */
@Composable
fun PillAction(icon: ImageVector, label: String, tint: Tint, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(tint.soft)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        TileIcon(icon, Modifier.size(18.dp), tint.ink)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One link in an [IconStrip]: a symbol and a word under it. */
class StripItem(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Links as symbols on one card, a few to a row, each with a single word under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconStrip(tint: Tint, items: List<StripItem>, perRow: Int = 3, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor()).padding(6.dp),
        maxItemsInEachRow = perRow,
    ) {
        items.forEach { item ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); item.onClick() }
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TintTile(item.icon, tint, 40.dp)
                Spacer(Modifier.height(6.dp))
                Text(item.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        repeat((perRow - items.size % perRow) % perRow) { Spacer(Modifier.weight(1f)) }
    }
}

/** Figures side by side on a quiet card: "2 ALIASES · RSA 2048 · 25 YEARS". */
@Composable
fun StatStrip(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (stats.isEmpty()) return
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp))
            .background(cardColor()).padding(vertical = 14.dp, horizontal = 8.dp),
    ) {
        stats.forEach { (value, label) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, letterSpacing = (-0.4).sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** One figure of [StatTiles]: its picture, colour, number and name. */
class Stat(val icon: ImageVector, val tint: Tint, val value: String, val label: String, /** Where a tap on the figure goes, when it goes anywhere. */ val onClick: (() -> Unit)? = null)

/** Figures as small tinted tiles, each with its picture: what an item holds, at a glance. */
@Composable
fun StatTiles(stats: List<Stat>, modifier: Modifier = Modifier, /** For words such as "RSA 2048" in place of a count. */ words: Boolean = false) {
    if (stats.isEmpty()) return
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.forEach { s ->
            Column(Modifier.weight(1f).tintCard(s.tint).then(if (s.onClick != null) Modifier.clickable(onClick = s.onClick) else Modifier).padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TileIcon(s.icon, Modifier.size(22.dp), s.tint.ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    s.value,
                    style = if (words) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, letterSpacing = (-0.4).sp),
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(s.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A short note on a soft card with a hairline in its own colour: a warning in red, a tip in the given colour. */
@Composable
fun SoftNote(text: String, tint: Tint, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().tintCard(tint)
            .border(1.dp, tint.color.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (icon != null) { TileIcon(icon, Modifier.size(20.dp), tint.ink); Spacer(Modifier.width(12.dp)) }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * A small rounded tag. With [onClick] it's a choice: [selected] fills it with the tint and a
 * border, the rest sit quiet.
 */
@Composable
fun Chip(text: String, tint: Tint? = null, selected: Boolean = false, maxLines: Int = 1, onClick: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    // A chip that may wrap gets soft corners; a pill would look odd on two lines.
    val shape = if (maxLines > 1) RoundedCornerShape(12.dp) else RoundedCornerShape(50)
    Text(
        text, style = MaterialTheme.typography.labelLarge, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        color = when { onClick == null -> tint?.ink ?: c.onSurfaceVariant; selected -> c.background; else -> c.onSurface },
        modifier = Modifier.clip(shape)
            .background(
                when {
                    onClick == null -> tint?.soft ?: c.surfaceContainerHigh
                    selected -> c.onSurface
                    else -> c.surfaceContainerHigh
                }
            )
            .then(if (onClick != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() } else Modifier)
            .padding(horizontal = if (onClick != null) 14.dp else 10.dp, vertical = if (onClick != null) 8.dp else 4.dp),
    )
}

/** A row of choice chips that wraps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(modifier.fillMaxWidth().sinkAway(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** One choice in a [TileGrid]: a solid tile, a title and a short line. */
class GridTile(val icon: ImageVector, val tint: Tint, val title: String, val detail: String, val onClick: () -> Unit)

/** Choices as soft tiles, two to a row (three where there is room), each in its kind's colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TileGrid(tiles: List<GridTile>, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
    val perRow = if (maxWidth >= 600.dp && tiles.size >= 3) 3 else 2
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        maxItemsInEachRow = perRow,
    ) {
        tiles.forEach { t ->
            Column(
                Modifier.weight(1f).heightIn(min = 124.dp).growIn().softCard(t.tint, RoundedCornerShape(20.dp))
                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); t.onClick() }
                    .padding(14.dp),
            ) {
                TintTile(t.icon, t.tint, 40.dp)
                Spacer(Modifier.height(12.dp))
                Text(t.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        // The last row keeps the same tile width.
        val gap = (perRow - tiles.size % perRow) % perRow
        repeat(gap) { Spacer(Modifier.weight(1f)) }
    }
    }
}

// ---- sheets ----

/** A bottom sheet with a tile and a title, the content, and the buttons at the foot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KitSheet(
    title: String,
    tint: Tint,
    icon: ImageVector,
    onDismiss: () -> Unit,
    /** False while something must finish (an update downloading): no swipe, tap outside or back closes it. */
    dismissible: Boolean = true,
    /** A quiet line under the title: where this happens ("prod · ctr-api"). */
    subtitle: String? = null,
    /** Small tiles at the end of the title (delete, copy), instead of big buttons at the foot. */
    actions: @Composable RowScope.() -> Unit = {},
    /** Kept by the caller, so a list opened again comes back where it was left. */
    scroll: androidx.compose.foundation.ScrollState? = null,
    content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    val canClose by rememberUpdatedState(dismissible)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || canClose })
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { then ->
        if (!dismissible) { onDismiss(); then() }
        else scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); then() }
    }
    ModalBottomSheet(
        { if (canClose) onDismiss() }, sheetState = state, containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissible),
    ) {
        // Rows in a sheet sit still: no growing in, no scroll ticks.
        androidx.compose.runtime.CompositionLocalProvider(LocalMotion provides null, LocalInSheet provides true) {
        Column(Modifier.verticalScroll(scroll ?: rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintTile(icon, tint, 42.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.4).sp), color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
            }
            Spacer(Modifier.height(18.dp))
            content(close)
        }
        }
    }
}

/** A plain-words confirm sheet. [danger] makes the main button red, never rose. */
@Composable
fun ConfirmSheet(
    title: String,
    body: String,
    confirm: String,
    icon: ImageVector,
    danger: Boolean = true,
    /** Words to type before the button wakes ("Confirm Delete"), for a step that can't be undone; null for none. */
    typed: String? = null,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    var words by remember { mutableStateOf("") }
    val ready = typed == null || words.trim() == typed
    KitSheet(title, if (danger) Tint.DANGER else Tint.PROJECT, icon, onCancel) { close ->
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (typed != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    append("Type ")
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Tint.DANGER.ink))
                    append(typed)
                    pop()
                    append(" to go on")
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(
                words, { words = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(typed) },
                shape = RoundedCornerShape(14.dp), isError = words.isNotBlank() && !ready,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None, autoCorrectEnabled = false,
                ),
            )
        }
        Spacer(Modifier.height(20.dp))
        MainButton(confirm, Modifier.fillMaxWidth(), destructive = danger, enabled = ready) { if (ready) close(onConfirm) }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
            Text("Cancel", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Dims a whole block when it's switched off. */
fun Modifier.enabledAlpha(enabled: Boolean) = alpha(if (enabled) 1f else 0.45f)
