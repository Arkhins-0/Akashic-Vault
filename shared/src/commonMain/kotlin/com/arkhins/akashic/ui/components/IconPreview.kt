package com.arkhins.akashic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.PlatformBackHandler
import kotlinx.coroutines.launch

/**
 * One picture pulled up large: whose it is, where on the page it was tapped ([from], in the
 * window), and what may be done with it. [onChange] and [onRemove] are only given where the
 * picture is being edited.
 */
class IconView(
    val iconId: String,
    val name: String,
    val tint: Tint?,
    val fallback: ImageVector?,
    val from: Rect?,
    val onChange: (() -> Unit)? = null,
    val onRemove: (() -> Unit)? = null,
)

/** The picture being looked at, if any. One for the whole app; [IconPreviewHost] draws it. */
object IconPreview {
    var shown by mutableStateOf<IconView?>(null)
        private set

    fun show(view: IconView) { shown = view }
    fun hide() { shown = null }
}

/**
 * Draws the picture being looked at over the whole app: it grows from where it was tapped to the
 * middle while the page behind darkens, with its name above and what can be done under it. A tap
 * outside, Close or Back sends it back.
 */
@Composable
fun IconPreviewHost(state: AppState) {
    DisposableEffect(Unit) { onDispose { IconPreview.hide() } }
    val view = IconPreview.shown ?: return
    val scope = rememberCoroutineScope()
    val grow = remember(view) { Animatable(0f) }
    var closing by remember(view) { mutableStateOf(false) }
    var target by remember(view) { mutableStateOf<Rect?>(null) }
    LaunchedEffect(view) { grow.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f)) }
    fun close(then: (() -> Unit)? = null) {
        if (closing) return
        closing = true
        scope.launch {
            grow.animateTo(0f, tween(200))
            IconPreview.hide()
            then?.invoke()
        }
    }
    PlatformBackHandler(true) { close() }
    val quiet = remember { MutableInteractionSource() }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.88f * grow.value.coerceIn(0f, 1f)) }
            .clickable(quiet, indication = null, onClickLabel = "Close") { close() },
        contentAlignment = Alignment.Center,
    ) {
        val big = minOf(maxWidth - 72.dp, maxHeight * 0.45f, 260.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                view.name, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp).graphicsLayer { alpha = grow.value.coerceIn(0f, 1f) },
            )
            Spacer(Modifier.height(22.dp))
            Box(
                Modifier.size(big).onGloballyPositioned { target = it.boundsInRoot() }
                    .graphicsLayer {
                        val p = grow.value
                        val from = view.from
                        val to = target
                        if (from != null && to != null && to.width > 0f) {
                            // From the tile's own place and size to here.
                            val s = from.width / to.width + (1f - from.width / to.width) * p
                            scaleX = s; scaleY = s
                            translationX = (from.center.x - to.center.x) * (1f - p)
                            translationY = (from.center.y - to.center.y) * (1f - p)
                        } else {
                            val s = 0.7f + 0.3f * p
                            scaleX = s; scaleY = s
                            alpha = p.coerceIn(0f, 1f)
                        }
                    }
                    // A tap on the picture itself keeps it open.
                    .clickable(remember { MutableInteractionSource() }, indication = null) {},
            ) { ItemIcon(state, view.iconId, view.name, big, view.fallback, view.tint) }
            Spacer(Modifier.height(26.dp))
            Row(
                Modifier.graphicsLayer { alpha = grow.value.coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                view.onChange?.let { change -> PreviewAction(Icons.Rounded.Image, "Change") { close(change) } }
                view.onRemove?.let { remove -> PreviewAction(Icons.Rounded.DeleteOutline, "Remove") { close(remove) } }
                PreviewAction(Icons.Rounded.Close, "Close") { close() }
            }
        }
    }
}

@Composable
private fun PreviewAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(17.dp)).background(Color.White.copy(alpha = 0.14f)).clickable(onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(24.dp), tint = Color.White) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.86f))
    }
}
