package com.arkhins.akashic.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.sync.SyncState
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.LocalSideBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---- pull down to refresh ----

/** The app, for the few shared pieces (a page's frame) that are not handed it. */
val LocalAppState = staticCompositionLocalOf<AppState?> { null }

/** What pulling a page down does: the page's own reload when it has one, else a vault sync. */
class PageRefresh {
    var action: (() -> Unit)? by mutableStateOf(null)
}

val LocalPageRefresh = compositionLocalOf<PageRefresh?> { null }

/** Makes [action] what pulling this page down does, for as long as the caller is on screen. */
@Composable
fun OnPull(action: () -> Unit) {
    val holder = LocalPageRefresh.current ?: return
    val latest by rememberUpdatedState(action)
    DisposableEffect(holder) {
        val mine: () -> Unit = { latest() }
        holder.action = mine
        onDispose { if (holder.action === mine) holder.action = null }
    }
}

/** A page's reload button in its top bar. Pulling the page down does the same. */
@Composable
fun RefreshAction(label: String = "Reload", onClick: () -> Unit) {
    OnPull(onClick)
    ToolbarAction(Icons.Rounded.Refresh, label, onClick = onClick)
}

/** Syncs the vault and says in a few words how it went. */
suspend fun syncAndTell(state: AppState): String {
    if (!state.sync.available) return "Sync is not set up in this build"
    state.sync.syncNow()
    return when (val s = state.sync.state.value) {
        is SyncState.Synced -> "Synced"
        SyncState.Off -> "Sync is off. Sign in under You to turn it on"
        SyncState.Working -> "Syncing"
        is SyncState.OtherVault -> "The cloud holds another vault. See You"
        is SyncState.Failed -> s.message
    }
}

/**
 * A box whose scrolling content can be pulled down from its top. That runs the page's own reload
 * (see [OnPull], [RefreshAction]) and, on a page with none, syncs the vault when [syncs].
 * Touch only: beside the sidebar on a computer there is a Reload button and a wheel must not set it off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullRefresh(modifier: Modifier = Modifier, syncs: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val state = LocalAppState.current
    val holder = remember { PageRefresh() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var refreshing by remember { mutableStateOf(false) }
    val pull = rememberPullToRefreshState()
    val enabled = state != null && !LocalSideBar.current && (holder.action != null || syncs)
    CompositionLocalProvider(LocalPageRefresh provides holder) {
        Box(
            modifier.pullToRefresh(refreshing, pull, enabled = enabled) {
                if (refreshing || state == null) return@pullToRefresh
                refreshing = true
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val own = holder.action
                // A sync belongs to the app, not to this page: leaving the page doesn't stop it half way.
                (if (own != null) scope else state.appScope).launch {
                    try {
                        // A page's reload shows its own loading in the page; the ring only has to say "heard".
                        if (own != null) { own(); delay(600) } else state.say(state.appScope, syncAndTell(state))
                    } finally { refreshing = false }
                }
            },
        ) {
            content()
            if (enabled) PullToRefreshDefaults.Indicator(
                pull, refreshing, Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

// ---- skeleton loading ----

/**
 * The shape of rows still on their way: shown in place of a list while it loads, and only once the
 * wait is long enough to notice, so a quick load doesn't flash grey.
 */
@Composable
fun SkeletonRows(rows: Int = 4, modifier: Modifier = Modifier, after: Long = 250L) {
    var show by remember { mutableStateOf(after <= 0L) }
    LaunchedEffect(Unit) { if (!show) { delay(after); show = true } }
    if (!show) { Box(modifier.fillMaxWidth().height(24.dp)); return }
    val pulse by rememberInfiniteTransition().animateFloat(0.45f, 1f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    val bar = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).growIn().clip(RoundedCornerShape(22.dp)).background(cardColor()).padding(vertical = 4.dp).alpha(pulse),
    ) {
        repeat(rows) { i ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(bar))
                Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Rows of different lengths read as a list, not as a printed table.
                    Box(Modifier.fillMaxWidth(if (i % 2 == 0) 0.58f else 0.42f).height(13.dp).clip(RoundedCornerShape(50)).background(bar))
                    Box(Modifier.fillMaxWidth(if (i % 2 == 0) 0.34f else 0.5f).height(10.dp).clip(RoundedCornerShape(50)).background(bar))
                }
            }
        }
    }
}
