package com.arkhins.akashic.ui.desktop

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.sync.AccountState
import com.arkhins.akashic.sync.SyncState
import com.arkhins.akashic.ui.AkashicApp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.LocalSideBar
import com.arkhins.akashic.ui.PageArea
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.AppIconMark
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.update.AppInfo

/**
 * Akashic as a Windows app: a sidebar for where, a list for what, and the thing itself beside it,
 * with the mouse and keyboard first. Pages not rebuilt for the desktop yet open in the same space.
 */
@Composable
fun DesktopApp(state: AppState, ui: DesktopUi = remember(state) { DesktopUi(state) }) {
    // A locked vault keeps nothing on show: no search, no chosen row, no value left in the clear.
    val unlocked by state.vault.unlocked.collectAsState()
    LaunchedEffect(unlocked) { if (!unlocked) ui.forget() }
    // "Go to Codes" on a page means the sidebar's Codes here.
    androidx.compose.runtime.DisposableEffect(ui) {
        state.tabHandler = { tab ->
            ui.open(when (tab) {
                com.arkhins.akashic.ui.Tab.HOME -> Section.HOME
                com.arkhins.akashic.ui.Tab.CODES -> Section.CODES
                com.arkhins.akashic.ui.Tab.VAULT -> Section.LOGINS
                com.arkhins.akashic.ui.Tab.YOU -> Section.SETTINGS
            })
        }
        onDispose { state.tabHandler = null }
    }
    AkashicApp(state, shell = { DesktopShell(ui) }, shellKeys = ui::key, font = segoeUi)
}

@Composable
private fun DesktopShell(ui: DesktopUi) {
    val state = ui.state
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxSize().background(c.background)) {
        SideBar(ui)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            TopBar(ui)
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.outlineVariant.copy(alpha = 0.6f)))
            // A page of the phone's opens here, over the panes, until it has a desktop page of its own.
            CompositionLocalProvider(LocalSideBar provides true) {
                PageArea(state, Modifier.weight(1f).fillMaxWidth()) { SectionContent(ui) }
            }
        }
    }
}

/** What the chosen sidebar item shows: its own panes, or the phone's page for it. */
@Composable
private fun SectionContent(ui: DesktopUi) {
    val state = ui.state
    val section = ui.section
    when {
        ui.query.isNotBlank() || section.native -> Panes(ui)
        section == Section.HOME -> com.arkhins.akashic.ui.screens.HomeTab(state)
        section == Section.CARDS -> com.arkhins.akashic.ui.screens.CategoryScreen(state, "cards", "")
        section == Section.BANKS -> com.arkhins.akashic.ui.screens.CategoryScreen(state, "banks", "")
        section == Section.UPI -> com.arkhins.akashic.ui.screens.CategoryScreen(state, "upi", "")
        section == Section.PASSCODES -> com.arkhins.akashic.ui.screens.CategoryScreen(state, "passcodes", "")
        section == Section.GITHUB -> com.arkhins.akashic.ui.screens.GitHubScreen(state)
        section == Section.VERCEL -> com.arkhins.akashic.ui.screens.VercelScreen(state)
        section == Section.FIREBASE -> com.arkhins.akashic.ui.screens.FirebaseScreen(state)
        section == Section.CHECKUP -> com.arkhins.akashic.ui.screens.CheckupScreen(state)
        section == Section.BACKUP -> com.arkhins.akashic.ui.screens.BackupScreen(state)
        else -> com.arkhins.akashic.ui.screens.YouTab(state)
    }
}

// ---- sidebar ----

@Composable
private fun SideBar(ui: DesktopUi) {
    val state = ui.state
    val c = MaterialTheme.colorScheme
    val counts = ui.counts()
    Row(Modifier.fillMaxHeight()) {
        Column(Modifier.width(224.dp).fillMaxHeight().background(cardColor()).padding(horizontal = 8.dp, vertical = 12.dp)) {
            Row(Modifier.padding(start = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIconMark(30.dp)
                Spacer(Modifier.width(10.dp))
                Text("Akashic", style = Dt.title.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp)), color = c.onSurface)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                var group = ""
                Section.entries.forEachIndexed { i, s ->
                    if (s.group != group) {
                        group = s.group
                        if (group.isNotEmpty()) CapsLabel(group, Modifier.padding(start = 10.dp, top = 16.dp, bottom = 5.dp))
                    }
                    val on = ui.section == s && ui.query.isBlank() && state.stack.size == 1
                    HoverRow(on, { ui.open(s) }, height = 34.dp) {
                        Icon(s.icon, null, Modifier.size(17.dp), tint = if (on) c.primary else s.tint.ink)
                        Spacer(Modifier.width(11.dp))
                        Text(s.label, style = if (on) Dt.strong else Dt.body, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        val n = counts[s]
                        Text(
                            if (n != null && n > 0) "$n" else if (i < 9) "Ctrl ${i + 1}" else "",
                            style = Dt.small, color = c.onSurfaceVariant.copy(alpha = if (n != null && n > 0) 0.95f else 0.6f), maxLines = 1,
                        )
                    }
                }
            }
            val sync by state.sync.state.collectAsState()
            val account by state.account.state.collectAsState()
            val (cloudIcon, cloudLine) = when {
                account !is AccountState.SignedIn -> Icons.Rounded.CloudOff to "Sync is off"
                else -> when (val s = sync) {
                    is SyncState.Synced -> Icons.Rounded.CloudDone to "Synced ${com.arkhins.akashic.ui.screens.ago(s.at)}"
                    SyncState.Working -> Icons.Rounded.CloudSync to "Syncing…"
                    is SyncState.Failed -> Icons.Rounded.CloudOff to "Sync stopped"
                    else -> Icons.Rounded.CloudSync to "Sync"
                }
            }
            HoverRow(false, { state.toTabRoot(); state.push(Screen.Account) }, height = 32.dp) {
                Icon(cloudIcon, null, Modifier.size(15.dp), tint = c.onSurfaceVariant)
                Spacer(Modifier.width(11.dp))
                Text(cloudLine, style = Dt.small, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("Akashic ${AppInfo.full()}", style = Dt.small, color = c.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.padding(start = 10.dp, top = 4.dp))
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.outlineVariant.copy(alpha = 0.6f)))
    }
}

// ---- top bar ----

@Composable
private fun TopBar(ui: DesktopUi) {
    val state = ui.state
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.width(440.dp).height(34.dp).clip(RoundedCornerShape(9.dp)).background(cardColor())
                .border(1.dp, if (ui.searchFocused) c.primary else c.outlineVariant.copy(alpha = 0.8f), RoundedCornerShape(9.dp)).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(17.dp), tint = c.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (ui.query.isEmpty()) Text("Search everything", style = Dt.body, color = c.onSurfaceVariant, maxLines = 1)
                BasicTextField(
                    ui.query, { ui.search(it) }, singleLine = true, textStyle = Dt.body.copy(color = c.onSurface), cursorBrush = SolidColor(c.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(ui.searchFocus).onFocusChanged { ui.searchFocused = it.isFocused },
                )
            }
            if (ui.query.isNotEmpty()) IconBtn(Icons.Rounded.Close, "Clear · Esc", size = 24.dp) { ui.search("") }
            else Text("Ctrl K", style = Dt.small, color = c.onSurfaceVariant.copy(alpha = 0.7f))
        }
        Spacer(Modifier.weight(1f))
        ui.section.newScreen?.let { new ->
            TextBtn("New", Icons.Rounded.Add, primary = true) { state.toTabRoot(); state.push(new) }
            Spacer(Modifier.width(8.dp))
        }
        Box {
            IconBtn(Icons.Rounded.Notifications, if (state.unread > 0) "${state.unread} new notifications" else "Notifications", size = 34.dp) { state.toTabRoot(); state.push(Screen.Notifications) }
            if (state.unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(8.dp).clip(RoundedCornerShape(50)).background(c.error))
        }
        IconBtn(Icons.Rounded.Lock, "Lock · Ctrl L", size = 34.dp) { state.lock() }
    }
}

// ---- the list and the detail ----

@Composable
private fun Panes(ui: DesktopUi) {
    val c = MaterialTheme.colorScheme
    val items = ui.items()
    SideEffect { ui.shown = items }
    val picked = items.firstOrNull { it.key == ui.selected } ?: items.firstOrNull()
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(ui.listWidth).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (ui.query.isBlank()) ui.section.label else "Results", style = Dt.strong.copy(fontWeight = FontWeight.Bold), color = c.onSurface, modifier = Modifier.weight(1f))
                Text(if (items.size == 1) "1 item" else "${items.size} items", style = Dt.small, color = c.onSurfaceVariant)
            }
            if (items.isEmpty()) {
                if (ui.query.isNotBlank()) Text("Nothing matches \"${ui.query.trim()}\".", style = Dt.body, color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            } else {
                val list = rememberLazyListState()
                val at = items.indexOf(picked)
                // Arrow keys keep the chosen row on screen.
                LaunchedEffect(at) { if (at >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == at }) list.scrollToItem(at) }
                Box(Modifier.weight(1f)) {
                    LazyColumn(Modifier.fillMaxSize().padding(start = 8.dp, end = 12.dp), state = list) {
                        itemsIndexed(items, key = { _, it -> it.key }) { i, item ->
                            if (ui.query.isNotBlank() && (i == 0 || items[i - 1].kind != item.kind)) CapsLabel(item.kind.label, Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp))
                            ItemRow(ui, item, item.key == picked?.key)
                        }
                    }
                    VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp))
                }
            }
        }
        PaneHandle({ ui.resize(it) }, { ui.saveLayout() })
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (picked != null) Detail(ui, picked)
            else if (ui.query.isBlank()) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                TintTile(ui.section.icon, ui.section.tint, 56.dp)
                Spacer(Modifier.height(12.dp))
                Text("Nothing here yet", style = Dt.strong, color = c.onSurface)
                Text("New adds the first one.", style = Dt.small, color = c.onSurfaceVariant)
            }
        }
    }
}
