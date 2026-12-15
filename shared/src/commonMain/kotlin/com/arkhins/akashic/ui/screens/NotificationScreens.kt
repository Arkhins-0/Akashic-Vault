package com.arkhins.akashic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.RestartAlt
import com.arkhins.akashic.platform.BackgroundSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.Alert
import com.arkhins.akashic.ui.AlertKind
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.cardColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The colour of notifications: the bell, the page and its tile. */
internal val NT = Tint.API

/** Each kind of alert's symbol and colour. */
internal fun AlertKind.icon(): ImageVector = when (this) {
    AlertKind.SERVICE_CHANGED -> Icons.Rounded.Sync
    AlertKind.PROJECT_GONE -> Icons.Rounded.DeleteSweep
    AlertKind.SYNC_FAILED -> Icons.Rounded.SyncProblem
    AlertKind.BACKUP_OLD -> Icons.Rounded.Save
    AlertKind.UPDATE -> Icons.Rounded.SystemUpdate
    AlertKind.TOKEN_NEW -> Icons.Rounded.Key
}

internal fun AlertKind.tint(): Tint = when (this) {
    AlertKind.SERVICE_CHANGED -> Tint.CLOUD
    AlertKind.PROJECT_GONE -> Tint.DANGER
    AlertKind.SYNC_FAILED -> Tint.API
    AlertKind.BACKUP_OLD -> Tint.ENV
    AlertKind.UPDATE -> Tint.PROJECT
    AlertKind.TOKEN_NEW -> Tint.API
}

/** The bell on the Home page: opens Notifications, with a dot while something is new. */
@Composable
fun BellAction(state: AppState) {
    Box {
        ToolbarAction(Icons.Rounded.Notifications, "Notifications") { state.push(Screen.Notifications) }
        if (state.unread > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).size(12.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(2.dp)
                .clip(CircleShape).background(Tint.DANGER.color),
        )
    }
}

/**
 * The banner an alert shows as while the app is in front: on top of the page for a few seconds.
 * Tapping it opens the page it's about; swiping it up or the cross puts it away.
 */
@Composable
fun AlertBanner(state: AppState, modifier: Modifier = Modifier) {
    val shown = state.popup
    LaunchedEffect(shown?.id) { if (shown != null) { delay(6_000); if (state.popup?.id == shown.id) state.popup = null } }
    // Keeps the last alert while it slides out.
    var last by remember { mutableStateOf<Alert?>(null) }
    if (shown != null && last?.id != shown.id) last = shown
    AnimatedVisibility(
        shown != null, modifier,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        val a = last ?: return@AnimatedVisibility
        AlertCard(
            a,
            Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp)
                .pointerInput(a.id) { detectVerticalDragGestures { _, drag -> if (drag < -8f) state.popup = null } },
            onClose = { state.popup = null },
        ) { state.openAlert(a.open) }
    }
}

@Composable
private fun AlertCard(a: Alert, modifier: Modifier, onClose: () -> Unit, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.widthIn(max = 560.dp).fillMaxWidth().clip(shape).background(cardColor())
            .border(1.dp, a.kind.tint().color.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(a.kind.icon(), a.kind.tint(), 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(a.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(a.text, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "Dismiss", Modifier.size(20.dp), tint = c.onSurfaceVariant)
        }
    }
}

/** What Akashic told you lately, which alerts it may show, and whether they reach the device's notifications. */
@Composable
fun NotificationsScreen(state: AppState) {
    val s by state.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    // Seeing the page counts as seeing what's new.
    LaunchedEffect(state.alerts.size) { state.unread = 0 }
    val onCount = AlertKind.entries.count { it.name !in s.notifyOff }
    var askHourly by remember { mutableStateOf(false) }
    Page {
        PageTop(
            { state.pop() }, "Settings", "Notifications", "$onCount of ${AlertKind.entries.size} on", NT, Icons.Rounded.Notifications,
        ) { if (state.alerts.isNotEmpty()) ToolbarAction(Icons.Rounded.ClearAll, "Clear") { state.alerts.clear(); state.unread = 0 } }

        Section("Recent")
        if (state.alerts.isEmpty()) QuietLine("Nothing new")
        else Group {
            state.alerts.forEach { a -> row { LinkRow(a.kind.icon(), a.kind.tint(), a.title, "${a.text} · ${ago(a.at)}") { state.openAlert(a.open) } } }
        }

        Section("Tell me when")
        Group {
            AlertKind.entries.forEach { k ->
                row {
                    FormToggle(k.icon(), k.tint(), k.label, k.name !in s.notifyOff, detail = k.detail) { on ->
                        state.settings.update { it.copy(notifyOff = if (on) it.notifyOff - k.name else (it.notifyOff + k.name).distinct()) }
                    }
                }
            }
        }

        if (state.platform.notify != null) {
            val hourly = state.platform.hourly != null && state.platform.deviceBox != null
            Section("Outside the app")
            Group {
                row {
                    FormToggle(
                        Icons.Rounded.NotificationsActive, NT, "Device notifications", s.deviceNotifications,
                        detail = if (s.deviceNotifications) "Also in the notification shade, hidden on the lock screen" else "Banners inside the app only",
                    ) { on ->
                        // The hourly check has nothing to show without them: it goes off too.
                        if (!on) scope.launch { if (s.backgroundChecks) state.setHourly(false); state.settings.update { it.copy(deviceNotifications = false) } }
                        else scope.launch {
                            if (state.platform.askToNotify()) state.settings.update { it.copy(deviceNotifications = true) }
                            else state.say(scope, "Allow notifications for Akashic in the device settings")
                        }
                    }
                }
                if (hourly) row {
                    FormToggle(
                        Icons.Rounded.Schedule, NT, "Check every hour", s.backgroundChecks,
                        detail = when {
                            !s.backgroundChecks -> "Only while Akashic is open"
                            s.hourlyAt == 0L -> "On · the first check comes within the hour"
                            else -> "On · last checked ${ago(s.hourlyAt)}"
                        },
                    ) { on -> if (on) askHourly = true else scope.launch { state.setHourly(false) } }
                }
            }
            // The device's own switches for working while closed. Read again every second, so back
            // from the device's box or page the line already says what was chosen there.
            val read = state.platform.backgroundSwitches
            val watch = hourly && s.backgroundChecks && read != null
            var switches by remember { mutableStateOf(emptyList<BackgroundSwitch>()) }
            LaunchedEffect(watch) {
                if (!watch || read == null) { switches = emptyList(); return@LaunchedEffect }
                while (true) {
                    if (state.platform.inFront || switches.isEmpty()) switches = withContext(Dispatchers.Default) { runCatching(read).getOrDefault(emptyList()) }
                    delay(1000)
                }
            }
            if (switches.isNotEmpty()) {
                val off = switches.count { it.allowed == false }
                Section(when { off > 0 -> "This device holds it back"; switches.any { it.allowed == null } -> "On this device"; else -> "This device lets it run" })
                Group { switches.forEach { sw -> row { SwitchLine(sw) } } }
            }
        }
        SoftNote(
            if (s.backgroundChecks) "Every hour, also while locked: a new version, an old backup, and changes on GitHub and Vercel. The vault stays locked. Sync runs only while it's open."
            else "Akashic only looks while the vault is open. Nothing is read while it's locked.",
            Tint.NEUTRAL, Icons.Rounded.Info,
        )
        Spacer(Modifier.padding(bottom = 24.dp))
    }
    if (askHourly) ConfirmSheet(
        "Check every hour?",
        "Akashic will look every hour, also while the vault is locked, and tell you with a notification.\n\n" +
            "For that it keeps a second copy of your GitHub and Vercel sign-ins outside the vault lock. This device's secure chip locks the copy, so it can't be taken off the device. Your passwords, codes and values stay in the vault.\n\n" +
            "Turning this off deletes the copy.",
        "Turn on", Icons.Rounded.Schedule, danger = false, onCancel = { askHourly = false },
    ) {
        askHourly = false
        scope.launch {
            if (state.platform.askToNotify()) {
                state.setHourly(true)
                // Straight on to Android's own "let it run in the background?" box, where that is still to be allowed.
                runCatching { state.platform.backgroundSwitches?.invoke()?.firstOrNull { it.id == BackgroundSwitch.BATTERY && it.allowed == false }?.open?.invoke() }
            } else state.say(scope, "Allow notifications for Akashic in the device settings")
        }
    }
}

/** One of the device's switches: green and "On" when allowed, red and "Off" when not, and "Open" where the device can't say. Tapping opens its box or page. */
@Composable
internal fun SwitchLine(sw: BackgroundSwitch) {
    val icon = when (sw.id) {
        BackgroundSwitch.SAVER -> Icons.Rounded.BatteryChargingFull
        BackgroundSwitch.AUTOSTART -> Icons.Rounded.RestartAlt
        else -> Icons.Rounded.BatterySaver
    }
    LinkRow(
        icon, when (sw.allowed) { true -> Tint.ENV; false -> Tint.DANGER; null -> NT }, sw.title,
        if (sw.allowed == true) sw.detail else sw.warning,
        value = when (sw.allowed) { true -> "On"; false -> "Off"; null -> "Open" }, onClick = sw.open,
    )
}
