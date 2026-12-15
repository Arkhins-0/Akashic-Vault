package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.SettingsStore

/** The choice under Security for how values show on set pages and in compares. */
val LocalValueView = staticCompositionLocalOf { SettingsStore.VALUES_PLAIN }

/** How long a value shown with the eye stays before it goes back to dots. */
const val REVEAL_MS = 30_000L

/** Whether a value shows without a tap: never when all are hidden, always when all are shown, else when it is no secret. */
fun shownByDefault(secret: Boolean, plain: Boolean, view: Int): Boolean = when (view) {
    SettingsStore.VALUES_HIDDEN -> false
    SettingsStore.VALUES_ALL -> true
    else -> !secret || plain
}

/**
 * Where two values part: the lengths of what they share at the start and at the end. The rest
 * of each is what differs. Two equal values share all of it.
 */
fun differenceBounds(a: String, b: String): Pair<Int, Int> {
    var start = 0
    val most = minOf(a.length, b.length)
    while (start < most && a[start] == b[start]) start++
    var end = 0
    while (end < most - start && a[a.length - 1 - end] == b[b.length - 1 - end]) end++
    return start to end
}

/** [value] with the part that differs from [other] marked. */
private fun marked(value: String, other: String, mark: SpanStyle): AnnotatedString {
    val (start, end) = differenceBounds(value, other)
    return buildAnnotatedString {
        append(value.substring(0, start))
        withStyle(mark) { append(value.substring(start, value.length - end)) }
        append(value.substring(value.length - end))
    }
}

/** The eye at the end of a hidden value: shows it, or hides it again. */
@Composable
fun EyeButton(open: Boolean, name: String, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            if (open) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (open) "Hide $name" else "Show $name",
            Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Show full values" over a compare: every value in full, where they differ marked. */
@Composable
fun FullValuesToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh).clickable { onChange(!on) }
            .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (on) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null, Modifier.size(20.dp), tint = c.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Text("Show full values", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, modifier = Modifier.weight(1f))
        Switch(on, onChange)
    }
}

/**
 * Both sides of a compared name in full, one over the other so long values wrap, with the part
 * where they differ marked. [there] null with [thereHidden] is a value the service keeps back.
 */
@Composable
fun FullValues(where: String, here: String?, there: String?, thereHidden: Boolean, tint: Tint, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val mark = SpanStyle(background = tint.color.copy(alpha = 0.28f), fontWeight = FontWeight.Bold, color = c.onSurface)
    @Composable
    fun Side(label: String, value: String?, other: String?, hidden: Boolean, absent: String) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        when {
            hidden -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp), tint = c.outline)
                Text("Hidden on $where", style = MaterialTheme.typography.bodyMedium, color = c.outline, modifier = Modifier.padding(start = 5.dp))
            }
            value == null -> Text(absent, style = MaterialTheme.typography.bodyMedium, color = c.outline)
            value.isEmpty() -> Text("Empty", style = MaterialTheme.typography.bodyMedium, color = c.outline)
            else -> Text(
                if (other != null) marked(value, other, mark) else AnnotatedString(value),
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = c.onSurface,
                maxLines = 14, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surfaceContainerLowest).padding(12.dp)) {
        Side("HERE", here, there, false, "Not here")
        Spacer(Modifier.height(10.dp))
        Side(where.uppercase(), there, here, thereHidden, "Not on $where")
    }
}
