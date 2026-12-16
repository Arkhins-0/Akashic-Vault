package com.arkhins.akashic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.BarState
import com.arkhins.akashic.ui.components.cardColor

/**
 * The tab bar, floating over every page at the foot: glass over the sky, a lifted card without it.
 * It slides away while a page scrolls down, while the keyboard is up, and on a page with its own
 * button at the foot (a form's Save). On a pushed page the tab it belongs to stays lit; tapping that
 * tab goes back to its first page, another tab opens where it was left.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FloatingBar(state: AppState, bar: BarState, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val sky = LocalSkyOn.current
    val window = LocalWindowInfo.current
    val keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val shows = !bar.away && bar.forms == 0 && !keyboard && state.top != Screen.Scanner && state.top !is Screen.ScanKey
    androidx.compose.runtime.SideEffect { if (!shows) bar.shownHeight = 0f }
    AnimatedVisibility(
        shows, modifier,
        enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(200)) + scaleOut(tween(320), targetScale = 0.92f),
    ) {
        val shape = RoundedCornerShape(24.dp)
        Box(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                .onGloballyPositioned { if (shows) bar.shownHeight = window.containerSize.height - it.positionInWindow().y },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Row(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().height(64.dp)
                    .then(if (sky) Modifier else Modifier.shadow(14.dp, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.16f)))
                    .clip(shape).background(cardColor())
                    .then(if (sky) Modifier else Modifier.border(1.dp, c.outlineVariant, shape))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tab.entries.forEach { t ->
                    val on = state.tab == t
                    val ink by animateColorAsState(if (on) c.primary else c.onSurfaceVariant)
                    val pill by animateColorAsState(if (on) c.primary.copy(alpha = 0.16f) else Color.Transparent)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                            onClickLabel = if (on) "Back to ${t.label}" else "Open ${t.label}",
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (on) state.toTabRoot() else state.tab = t
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        Box(Modifier.width(54.dp).height(30.dp).clip(RoundedCornerShape(50)).background(pill), contentAlignment = Alignment.Center) {
                            Icon(t.icon(), null, Modifier.size(22.dp), tint = ink)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            t.label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold),
                            color = if (on) c.primary else c.onSurfaceVariant, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
