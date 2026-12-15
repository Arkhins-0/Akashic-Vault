package com.arkhins.akashic.ui.desktop

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

// The Windows app's own small parts: dense rows, hover, tooltips, right-click menus and pane
// handles. Sizes follow the desktop plan: 13 px text, 11 to 12 px labels, rows 32 to 40 px tall.

/** Segoe UI, the Windows system font, read from the system's own files; null anywhere it isn't found. */
val segoeUi: FontFamily? by lazy {
    runCatching {
        val dir = File(System.getenv("WINDIR") ?: "C:/Windows", "Fonts")
        fun font(name: String, weight: FontWeight) = File(dir, name).takeIf { it.isFile }?.let { androidx.compose.ui.text.platform.Font(it, weight) }
        val regular = font("segoeui.ttf", FontWeight.Normal) ?: return@runCatching null
        FontFamily(listOfNotNull(regular, font("seguisb.ttf", FontWeight.SemiBold), font("segoeuib.ttf", FontWeight.Bold)))
    }.getOrNull()
}

/** The desktop text sizes, in the app's font. */
object Dt {
    val body: TextStyle @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp)
    val strong: TextStyle @Composable get() = body.copy(fontWeight = FontWeight.SemiBold)
    val small: TextStyle @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp)
    val label: TextStyle @Composable get() = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.SemiBold)
    val title: TextStyle @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val mono: TextStyle @Composable get() = body.copy(fontFamily = FontFamily.Monospace)
}

const val MASK = "••••••••••••"

/** A hint that shows when the pointer rests on [content]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tip(text: String, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    TooltipArea(
        tooltip = {
            Text(
                text, style = Dt.small, color = c.inverseOnSurface,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.inverseSurface).padding(horizontal = 8.dp, vertical = 5.dp),
            )
        },
        delayMillis = 450,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 18.dp)),
        content = content,
    )
}

/** A small icon button: a hint on hover, a hand pointer, a soft fill under the pointer. */
@Composable
fun IconBtn(icon: ImageVector, tip: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, size: Dp = 30.dp, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Tip(tip) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(if (hover) c.onSurface.copy(alpha = 0.08f) else Color.Transparent)
                .hoverable(source).pointerHoverIcon(PointerIcon.Hand).clickable(onClickLabel = tip, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, tip, Modifier.size(size * 0.56f), tint = tint) }
    }
}

/** A button with words: filled for the pane's main action, outlined otherwise. */
@Composable
fun TextBtn(text: String, icon: ImageVector? = null, primary: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val fill = when { primary -> if (hover) c.primary.copy(alpha = 0.88f) else c.primary; hover -> c.onSurface.copy(alpha = 0.06f); else -> Color.Transparent }
    val ink = if (primary) c.onPrimary else c.onSurface
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(8.dp)).background(fill)
            .then(if (primary) Modifier else Modifier.border(1.dp, c.outlineVariant, RoundedCornerShape(8.dp)))
            .hoverable(source).pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = ink); Spacer(Modifier.width(7.dp)) }
        Text(text, style = Dt.strong, color = ink, maxLines = 1)
    }
}

/** One thing a right-click offers. */
class MenuItem(val label: String, val run: () -> Unit)

/**
 * A row in a list or table: filled when [selected], a soft fill under the pointer, a hand pointer,
 * and [menu] on a right click.
 */
@Composable
fun HoverRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    menu: () -> List<MenuItem> = { emptyList() },
    content: @Composable RowScope.() -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val fill = when { selected -> c.primaryContainer; hover -> c.onSurface.copy(alpha = 0.05f); else -> Color.Transparent }
    ContextMenuArea(items = { menu().map { ContextMenuItem(it.label, it.run) } }) {
        Row(
            modifier.fillMaxWidth().heightIn(min = height).clip(RoundedCornerShape(8.dp)).background(fill)
                .hoverable(source).pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}

/** The line between two panes: drag it to resize the pane on its left. */
@Composable
fun PaneHandle(onDrag: (Dp) -> Unit, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Box(
        Modifier.width(7.dp).fillMaxHeight().hoverable(source)
            .pointerHoverIcon(PointerIcon(java.awt.Cursor(java.awt.Cursor.E_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = onDone, onDragCancel = onDone) { change, drag -> change.consume(); onDrag(drag.x.toDp()) }
            },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.width(if (hover) 3.dp else 1.dp).fillMaxHeight().background(if (hover) c.primary else c.outlineVariant.copy(alpha = 0.7f))) }
}

/** A quiet heading in capitals: a sidebar group, a table's columns. */
@Composable
fun CapsLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = Dt.label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
