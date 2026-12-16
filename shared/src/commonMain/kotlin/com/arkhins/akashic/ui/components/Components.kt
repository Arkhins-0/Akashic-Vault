package com.arkhins.akashic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The app's mark: a vault door (door, dial ring, keyhole, hinges) in the accent colour, the same
 * shape as the launcher icon. One even-odd path, so the cut-outs show the page behind.
 */
val VaultDoor: ImageVector by lazy {
    ImageVector.Builder("VaultDoor", 48.dp, 48.dp, 48f, 48f).addPath(
        pathData = PathParser().parsePathString(
            "M8,0 h32 a8,8 0 0 1 8,8 v32 a8,8 0 0 1 -8,8 h-32 a8,8 0 0 1 -8,-8 v-32 a8,8 0 0 1 8,-8 z" +
                "M24,10 a14,14 0 1 1 0,28 a14,14 0 1 1 0,-28 z" +
                "M24,15 a9,9 0 1 0 0,18 a9,9 0 1 0 0,-18 z" +
                "M24,18.5 a3,3 0 0 1 1.6,5.5 l1,5 h-5.2 l1,-5 a3,3 0 0 1 1.6,-5.5 z" +
                "M0,10 h3 v6 h-3 z M0,32 h3 v6 h-3 z",
        ).toNodes(),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()
}

/** The app's mark in page headers: the Keyhole A icon. [size] is the old 96dp slot; the icon takes 60 % of it. */
@Composable
fun VaultMark(size: Dp = 96.dp, @Suppress("UNUSED_PARAMETER") color: Color = MaterialTheme.colorScheme.primary) {
    AppIconMark(size * 0.6f)
}

/** The back button: a 48dp square holding a 24dp arrow. */
@Composable
fun BackButton(onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onBackground)
    }
}

/**
 * The page header: back button top left (if any), then a short eyebrow in the accent over the big
 * title (a longer subtitle sits quietly under it instead), and the page's icon on the right.
 */
@Composable
fun PageHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    /** How far the parent already insets this header from the screen edge. */
    inset: Dp = 0.dp,
    icon: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val eyebrow = subtitle != null && subtitle.length <= 34
    Column(Modifier.fillMaxWidth()) {
        if (onBack != null) {
            Box(Modifier.padding(start = 10.dp - inset, top = 12.dp)) { BackButton(onBack) }
        } else {
            Spacer(Modifier.height(24.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp - inset, end = 20.dp - inset, top = 6.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                if (eyebrow) {
                    Text(subtitle!!, style = MaterialTheme.typography.labelLarge, color = c.primary)
                    Spacer(Modifier.height(2.dp))
                }
                Text(title, style = MaterialTheme.typography.headlineLarge, color = c.onBackground)
                if (subtitle != null && !eyebrow) {
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            icon()
        }
    }
}

/** A page's icon: a soft accent tile with the symbol in the accent. */
@Composable
fun BigIcon(icon: ImageVector) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).background(c.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(30.dp), tint = c.primary)
    }
}

/** A page's icon in a kind's colour. */
@Composable
fun BigTintIcon(icon: ImageVector, tint: Tint) = TintTile(icon, tint, 60.dp)

/**
 * A settings row, as its own flat card: the symbol on a soft tile, a title, at most one quiet
 * line, and an optional end (a chevron when it goes somewhere).
 */
@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    description: String? = null,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = if (onClick != null) {
        { Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.outline) }
    } else null,
) {
    val c = MaterialTheme.colorScheme
    val danger = tint == c.error
    Row(
        Modifier
            .fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
            .growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .heightIn(min = 60.dp).padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = if (isDark()) 0.16f else 0.11f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(20.dp), tint = tint) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = if (danger) tint else c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!description.isNullOrBlank()) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SwitchRow(icon: ImageVector, title: String, description: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    SettingsRow(icon, title, description, enabled = enabled, onClick = { onChange(!checked) }, trailing = {
        Switch(checked = checked, onCheckedChange = if (enabled) onChange else null, enabled = enabled)
    })
}

/** Small caps label above a group of rows. Groups are set apart by space, not boxes. */
@Composable
fun SectionLabel(text: String) = Section(text)

/** Flat card: no elevation, set apart by a lighter surface. */
@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp), color = color, tonalElevation = 0.dp, shadowElevation = 0.dp, content = content)
    } else {
        Surface(modifier = modifier, shape = RoundedCornerShape(16.dp), color = color, tonalElevation = 0.dp, shadowElevation = 0.dp, content = content)
    }
}

/** A plain note in a tonal card, for warnings (red) or tips (accent). */
@Composable
fun NoteCard(text: String, icon: ImageVector, warning: Boolean = false, modifier: Modifier = Modifier) {
    val tint = if (warning) Tint.DANGER else Tint.API
    Row(modifier.fillMaxWidth().tintCard(tint).padding(14.dp), verticalAlignment = Alignment.Top) {
        TileIcon(icon, Modifier.size(20.dp), tint.ink)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, destructive: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(16.dp),
        colors = if (destructive) ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onError)
        else ButtonDefaults.buttonColors(),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** The tile with a service's first letter. A letter is clearer than a generic icon for naming "GitHub". */
@Composable
fun InitialTile(name: String, size: Dp = 44.dp) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(c.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            color = c.onPrimaryContainer,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = (size.value * 0.45f).sp, lineHeight = (size.value * 0.55f).sp),
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
