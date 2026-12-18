package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.MoreHoriz
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.BentoSquares
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.sinkAway
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ItemCard
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Link
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.QuickAction
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Save
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TileGrid
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.IconStrip
import com.arkhins.akashic.ui.components.StripItem
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.ConfirmSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.wipe
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Links
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.ui.components.SwitchRow
import com.arkhins.akashic.ui.theme.themeSwatch
import com.arkhins.akashic.vault.DarkMode
import com.arkhins.akashic.vault.SettingsStore
import com.arkhins.akashic.ui.components.softCard
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import androidx.compose.ui.text.font.FontWeight
import com.arkhins.akashic.vault.ThemeId
import kotlinx.coroutines.launch

@Composable
fun YouTab(state: AppState) {
    val settings by state.settings.state.collectAsState()
    val entries by state.vault.entries.collectAsState()
    val logins by state.vault.logins.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val account by state.account.state.collectAsState()
    val total = rememberTotal(state)
    val scope = rememberCoroutineScope()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    fun check() = checkForUpdates(state, scope) { uriHandler.openUri(it) }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    fun open(url: String) { runCatching { uri.openUri(url) } }
    var credits by remember { mutableStateOf(false) }
    Page {
        PageHeader("You", subtitle = if (total == 1) "1 item, encrypted" else "$total items, encrypted") {
            com.arkhins.akashic.ui.components.AppIconMark(
                80.dp,
                onClick = { state.say(scope, "Long press to check for updates") },
                onLongClick = { check() },
            )
        }
        val (accountTitle, accountLine) = account.line()
        // When the vault last synced, short enough for the end of a row: the time today, else the day.
        val syncState by state.sync.state.collectAsState()
        val syncedAt = (syncState as? com.arkhins.akashic.sync.SyncState.Synced)?.let { s ->
            com.arkhins.akashic.platform.localStamp(s.at).let { if (it.startsWith("today, ")) it.removePrefix("today, ") else it.substringBefore(',').replaceFirstChar { c -> c.uppercase() } }
        }
        val points by state.vault.pointCount.collectAsState()
        val binned by state.vault.binSize.collectAsState()
        val bioOn = remember { state.platform.biometrics?.isOn() == true }
        val backedUp = settings.lastBackupAt > 0

        // Safety: when it locks, when it was saved, and the ways back.
        LayerHeader(Icons.Rounded.Shield, Tint.CODE, "Safety")
        BentoGroup(listOf(
            Bento(Icons.Rounded.LockClock, Tint.CODE, "Security", if (state.testingMode) "Off" else shortDelay(settings.autoLockSeconds, "Now"),
                if (state.platform.biometrics == null) "Lock and values" else if (bioOn) "Fingerprint on" else "Fingerprint off") { state.push(Screen.Security) },
            Bento(Icons.Rounded.Save, if (backedUp) Tint.ENV else Tint.DANGER, "Backup",
                if (backedUp) com.arkhins.akashic.keystore.formatDate(settings.lastBackupAt).substringBeforeLast(' ') else "Never", "A file you keep somewhere safe") { state.push(Screen.Backup) },
            Bento(androidx.compose.material.icons.Icons.Rounded.History, Tint.RECOVERY, "Restore", "$points") { state.push(Screen.Points) },
            Bento(androidx.compose.material.icons.Icons.Rounded.DeleteOutline, Tint.NEUTRAL, "Bin", "$binned") { state.push(Screen.Bin) },
        ))

        // What Akashic is signed in to: the connected ones first, the rest behind "more".
        // Only with For developers kept: the services are where a developer's secrets come from.
        if (settings.keeps(VaultSection.DEV)) {
            val services = listOf(gitHubTile(state), vercelTile(state), neonTile(state), supabaseTile(state), cloudflareTile(state), netlifyTile(state), awsTile(state), firebaseTile(state))
                .sortedBy { !it.detail.startsWith("Signed in") }
            val on = services.count { it.detail.startsWith("Signed in") }
            var allServices by remember { mutableStateOf(false) }
            LayerHeader(Icons.Rounded.Link, Tint.CLOUD, "Services", "$on of ${services.size}")
            val shown = if (services.size <= 4) services else services.take(3)
            BentoSquares(shown.map { s -> serviceBento(s) } + if (services.size > 4) listOf(
                Bento(Icons.Rounded.MoreHoriz, Tint.CLOUD, "${services.size - 3} more") { allServices = true },
            ) else emptyList())
            if (allServices) KitSheet("Services", Tint.CLOUD, Icons.Rounded.Link, { allServices = false }, subtitle = "$on of ${services.size} connected") { _ ->
                ServiceGrid(services)
            }
        }

        // Look and feel: the theme, the sky's time, and motion.
        LayerHeader(Icons.Rounded.Palette, Tint.CLOUD, "Look and feel")
        BentoGroup(listOf(
            Bento(Icons.Rounded.Palette, Tint.CLOUD, "Appearance", settings.theme.label, modeLabel(settings.darkMode)) { state.push(Screen.Appearance) },
            Bento(Icons.Rounded.WbTwilight, Tint.API, "Sky", line = if (!settings.sky) "Off" else if (settings.skyMinute >= 0) skyClock(settings.skyMinute) else "Clock") { state.push(Screen.SkyTime) },
            Bento(Icons.Rounded.Vibration, Tint.RECOVERY, "Motion", line = if (settings.scrollHaptics) "Ticks" else if (settings.growRows) "Stack" else "Off") { state.push(Screen.Motion) },
        ))

        LayerHeader(Icons.Rounded.Tune, Tint.CODE, "Settings")
        Group {
            state.platform.autofill?.let { auto ->
                row { LinkRow(Icons.Rounded.Password, Tint.LOGIN, "Autofill", "Fill and save sign-ins in apps and sites", value = if (remember { auto.isOn() }) "On" else "Off") { state.push(Screen.Autofill) } }
            }
            row { LinkRow(Icons.Rounded.CloudSync, Tint.API, "Account and sync", accountTitle.takeIf { it != "Sync" } ?: accountLine, value = syncedAt) { state.push(Screen.Account) } }
            row { LinkRow(Icons.Rounded.Notifications, NT, "Notifications", "What Akashic tells you", value = if (state.unread > 0) "${state.unread} new" else null) { state.push(Screen.Notifications) } }
            row {
                val off = VaultSection.entries.count { !settings.keeps(it) }
                LinkRow(Icons.Rounded.Inventory2, Tint.CODE, "What Akashic keeps", "Sign-ins, money, IDs, vehicles, developer things", value = if (off > 0) "$off off" else null) { state.push(Screen.Keep) }
            }
            row { LinkRow(Icons.Rounded.Key, Tint.RECOVERY, "Recovery kit", "Get back in without the password") { state.push(Screen.RecoveryKit) } }
        }

        // About: help and the app itself.
        LayerHeader(Icons.Rounded.Info, Tint.PROJECT, "About", "free and open source")
        BentoSquares(listOf(
            Bento(Icons.Rounded.AutoStories, Tint.CODE, "Guide", line = "${features.size} pictures") { state.push(Screen.Guide) },
            Bento(Icons.Rounded.NewReleases, Tint.PROJECT, "What's new", line = com.arkhins.akashic.update.AppInfo.label()) { state.whatsNew = true },
            Bento(Icons.Rounded.RateReview, Tint.ENV, "Feedback", line = "Ideas, bugs") { state.push(Screen.Feedback) },
            Bento(Icons.Rounded.SystemUpdate, Tint.LOGIN, "Update", line = "Check now") { check() },
        ))
        Spacer(Modifier.height(8.dp))
        AboutCard(
            links = listOf(
                AboutLink(Icons.Rounded.QuestionAnswer, Tint.API, "Questions") { state.push(Screen.Faq) },
                AboutLink(Icons.Rounded.Language, Tint.LOGIN, "Website") { open(Links.WEBSITE) },
                AboutLink(com.arkhins.akashic.ui.components.Brands.GitHub, Tint.NEUTRAL, "Source") { open(Links.GITHUB) },
                AboutLink(Icons.Rounded.PrivacyTip, Tint.RECOVERY, "Privacy") { open(Links.PRIVACY) },
                AboutLink(Icons.Rounded.Favorite, Tint.PROJECT, "Credits") { credits = true },
            ),
        )
        if (credits) CreditsSheet { credits = false }
        AppFooter()
    }
}

/** Guide, Questions and Feedback: three tiles, each in its own colour. */
@Composable
private fun HelpTiles(state: AppState) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val tiles = listOf(
        GridTile(Icons.Rounded.AutoStories, Tint.CODE, "Guide", "${features.size} pictures") { state.push(Screen.Guide) },
        GridTile(Icons.Rounded.QuestionAnswer, Tint.API, "Questions", "${questions.sumOf { it.items.size }} answers") { state.push(Screen.Faq) },
        GridTile(Icons.Rounded.RateReview, Tint.ENV, "Feedback", "Ideas, bugs") { state.push(Screen.Feedback) },
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { t ->
            Column(
                Modifier.weight(1f).growIn().clip(RoundedCornerShape(18.dp)).background(t.tint.soft)
                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); t.onClick() }
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(com.arkhins.akashic.ui.components.cardColor()), contentAlignment = Alignment.Center) {
                    Icon(t.icon, null, Modifier.size(24.dp), tint = t.tint.ink)
                }
                Spacer(Modifier.height(8.dp))
                Text(t.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1)
                Text(t.detail, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/** One link of the About card: a symbol in its own colour and a word under it. */
private class AboutLink(val icon: androidx.compose.ui.graphics.vector.ImageVector, val tint: Tint, val label: String, val onClick: () -> Unit)

/** About as one card: what's new and the version on top, the links side by side under it. */
@Composable
private fun AboutCard(links: List<AboutLink>) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(com.arkhins.akashic.ui.components.cardColor())) {
        Row(Modifier.fillMaxWidth().padding(6.dp)) {
            links.forEach { l ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .clickable(onClickLabel = l.label) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); l.onClick() }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TintTile(l.icon, l.tint, 40.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(l.label, style = MaterialTheme.typography.labelMedium, color = c.onSurface, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/**
 * The services as small logo tiles, three to a row: the brand's own mark, its name, and a dot
 * that is lit when Akashic is signed in. Each opens its page.
 */
@Composable
private fun ServiceGrid(tiles: List<com.arkhins.akashic.ui.components.GridTile>) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(3).forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { t ->
                    val lit = t.detail.startsWith("Signed in")
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                            .then(if (lit) Modifier.growIn().softCard(t.tint, RoundedCornerShape(18.dp)) else Modifier.background(c.surfaceContainerLow))
                            .clickable(onClick = t.onClick).padding(vertical = 14.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.surfaceContainerLowest), contentAlignment = Alignment.Center) {
                            // Each service by its own logo, in its own colours; dimmed while not signed in.
                            val full = com.arkhins.akashic.ui.components.ColourLogos.of(t.title)
                            Icon(full ?: t.icon, null, Modifier.size(26.dp).alpha(if (lit) 1f else 0.5f), tint = if (full != null) Color.Unspecified else brandInk(t.title, c.onSurface))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(t.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = if (lit) c.onSurface else c.onSurfaceVariant, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(if (lit) Tint.ENV.color else c.outlineVariant, CircleShape))
                            Text(if (lit) "On" else "Off", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 5.dp))
                        }
                    }
                }
                repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A service as a small tile: its own logo, its name, and On in green or Off. */
@Composable
private fun serviceBento(s: com.arkhins.akashic.ui.components.GridTile): Bento {
    val lit = s.detail.startsWith("Signed in")
    val text = MaterialTheme.colorScheme.onSurface
    val box = MaterialTheme.colorScheme.surfaceContainerLowest
    return Bento(s.icon, s.tint, s.title, line = if (lit) "On" else "Off", figureTint = if (lit) Tint.ENV else null, dim = !lit,
        picture = { size ->
            Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(box), contentAlignment = Alignment.Center) {
                val full = com.arkhins.akashic.ui.components.ColourLogos.of(s.title)
                Icon(full ?: s.icon, null, Modifier.size(size * 0.6f), tint = if (full != null) Color.Unspecified else brandInk(s.title, text))
            }
        }, onClick = s.onClick)
}

/** A service's own colour for its logo; GitHub's and Vercel's black follows the page's text colour. */
private fun brandInk(name: String, text: Color): Color = when (name) {
    "Neon" -> Color(0xFF00C48A)
    "Supabase" -> Color(0xFF3ECF8E)
    "Cloudflare" -> Color(0xFFF38020)
    "Netlify" -> Color(0xFF05BDBA)
    "AWS" -> Color(0xFFFF9900)
    "Firebase" -> Color(0xFFFFA000)
    else -> text
}

private fun modeLabel(mode: DarkMode) = if (mode == DarkMode.SYSTEM) "System" else mode.label

/** A lock or clipboard delay in a few characters: "Right away", "30 s", "5 min", "Never". */
private fun shortDelay(seconds: Int, zero: String) = when {
    seconds == 0 -> zero
    seconds < 60 -> "$seconds s"
    else -> "${seconds / 60} min"
}

private fun lockLine(seconds: Int) = if (seconds == 0) "Locks right away" else "Locks after ${shortDelay(seconds, "")}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(state: AppState) {
    val s by state.settings.state.collectAsState()
    val haptics = LocalHapticFeedback.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dynamic = state.platform.dynamicColors != null

    Page {
        PageTop({ state.pop() }, "Settings", "Appearance", null, Tint.CLOUD, Icons.Rounded.Palette)
        CfgPanel(Icons.Rounded.Palette, Tint.CLOUD, "Theme", figure = s.theme.label) {
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalArrangement = Arrangement.spacedBy(4.dp), maxItemsInEachRow = 4) {
                ThemeId.entries.forEach { id ->
                    val selected = s.theme == id && !(dynamic && s.materialYou)
                    Column(
                        Modifier.width(72.dp).clip(RoundedCornerShape(14.dp)).clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            state.settings.update { it.copy(theme = id, materialYou = false) }
                        }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val swatch = themeSwatch(id, dark)
                        Box(
                            Modifier.size(44.dp).background(swatch, CircleShape)
                                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Rounded.Check, null, tint = if (swatch.luminance() > 0.5f) Color.Black else Color.White)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(id.label, style = MaterialTheme.typography.bodySmall, maxLines = 1, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        CfgChoice(Icons.Rounded.DarkMode, Tint.CLOUD, "Dark mode", DarkMode.entries.map { it to modeLabel(it) }, s.darkMode, figure = modeLabel(s.darkMode)) { m -> state.settings.update { it.copy(darkMode = m) } }
        CfgGrid {
            tile { m -> CfgTile(Icons.Rounded.Smartphone, Tint.CLOUD, "OLED black", m, checked = s.oled, onToggle = { on -> state.settings.update { it.copy(oled = on) } }) }
            if (dynamic) tile { m -> CfgTile(Icons.Rounded.AutoAwesome, Tint.CLOUD, "Material You", m, line = "Colours from your wallpaper", checked = s.materialYou, onToggle = { on -> state.settings.update { it.copy(materialYou = on) } }) }
        }
        LayerHeader(Icons.Rounded.WbTwilight, Tint.API, "Living sky")
        CfgGrid {
            tile { m -> CfgTile(Icons.Rounded.WbTwilight, Tint.API, "Sky behind the pages", m, line = "Follows the time of day", checked = s.sky, onToggle = { on -> state.settings.update { it.copy(sky = on) } }) }
            if (s.sky) tile { m ->
                CfgTile(
                    if (s.skyMinute >= 0 && skyPhase(s.skyMinute) == "Night") Icons.Rounded.DarkMode else Icons.Rounded.Schedule,
                    Tint.API, "Sky time", m, line = if (s.skyMinute >= 0) "Always ${skyClock(s.skyMinute)}" else "Follows the clock",
                    onClick = { state.push(com.arkhins.akashic.ui.Screen.SkyTime) },
                )
            }
        }
        if (s.sky) CfgChoice(Icons.Rounded.Layers, Tint.API, "Where", listOf(0 to "Unlock", 1 to "Main tabs", 2 to "Every page"), s.skyScope) { v -> state.settings.update { it.copy(skyScope = v) } }
    }
}

@Composable
fun SecurityScreen(state: AppState) {
    val s by state.settings.state.collectAsState()
    val bio = state.platform.biometrics
    var bioOn by remember { mutableStateOf(bio?.isOn() == true) }
    var confirmErase by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    Page {
        PageTop({ state.pop() }, "Settings", "Security", null, Tint.CODE, Icons.Rounded.Shield)
        if (state.testingMode) SoftNote("Test build: auto-lock is off and the vault opens by itself.", Tint.NEUTRAL, Icons.Rounded.Info)
        Group {
            if (bio != null) row {
                FormToggle(
                    Icons.Rounded.Fingerprint, Tint.CODE, "Fingerprint unlock", bioOn, enabled = bio.canUse() || bioOn,
                    detail = if (bio.canUse()) null else "Add a fingerprint in the device settings first",
                ) { on ->
                    if (on) {
                        scope.launch {
                            val key = state.vault.keyCopy() ?: return@launch
                            val ok = bio.turnOn(key)
                            key.wipe()
                            bioOn = ok
                            if (ok) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); state.say(scope, "Fingerprint unlock is on") }
                        }
                    } else {
                        bio.turnOff(); bioOn = false
                    }
                }
            }
            row { LinkRow(Icons.Rounded.Password, Tint.CODE, "Master password") { state.push(Screen.ChangePassword) } }
        }
        Section("Lock and clipboard")
        Group {
            row {
                FormChoice(Icons.Rounded.LockClock, Tint.CODE, "Auto-lock", SettingsStore.AUTO_LOCK_CHOICES.map { it.first to shortDelay(it.first, "Right away") }, s.autoLockSeconds) { v ->
                    state.settings.update { it.copy(autoLockSeconds = v) }
                }
            }
            row {
                FormChoice(Icons.Rounded.ContentPasteOff, Tint.CODE, "Clear copied secrets", SettingsStore.CLIPBOARD_CHOICES.map { it.first to shortDelay(it.first, "Never") }, s.clipboardClearSeconds) { v ->
                    state.settings.update { it.copy(clipboardClearSeconds = v) }
                }
            }
        }
        Section("Privacy")
        Group {
            row {
                LinkRow(Icons.Rounded.Language, Tint.LOGIN, "Website icons", "Ask a login's own site for its icon", value = if (s.siteIcons) "On" else "Off") { state.push(Screen.WebsiteIcons) }
            }
            row { LinkRow(Icons.Rounded.Key, Tint.API, "Tokens on your services", "Names from Vercel, Cloudflare and Neon, and a notice for a new one") { state.push(Screen.Tokens) } }
        }
        Section("Values")
        Group {
            row {
                FormChoice(Icons.Rounded.Visibility, Tint.ENV, "Values on config pages", SettingsStore.VALUE_CHOICES, s.valueView) { v ->
                    state.settings.update { it.copy(valueView = v) }
                }
            }
        }
        Text(
            when (s.valueView) {
                SettingsStore.VALUES_HIDDEN -> "Every value is dots. Tap the eye on one to see it for 30 seconds"
                SettingsStore.VALUES_ALL -> "Every value shows in full, secrets too. Anyone who sees the screen sees them"
                else -> "Values that aren't secret show. The eye shows a secret for 30 seconds"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (s.valueView == SettingsStore.VALUES_ALL) Tint.DANGER.ink else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp).sinkAway(),
        )
        Spacer(Modifier.height(14.dp))
        Group { row { LinkRow(Icons.Rounded.DeleteForever, Tint.DANGER, "Erase this vault", danger = true) { confirmErase = true } } }
    }

    if (confirmErase) {
        ConfirmSheet(
            "Erase the vault?", "Everything in the vault on this device is deleted and can't be brought back.", "Erase", Icons.Rounded.DeleteForever,
            typed = "Confirm Delete",
            onCancel = { confirmErase = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            bio?.turnOff()
            state.vault.destroy()
            state.forgetDebugKey()
            // The hourly check's copy of the sign-ins goes with the vault.
            state.settings.update { it.copy(backgroundChecks = false) }
            state.platform.hourly?.invoke(false)
            state.platform.deviceBox?.write(null)
            state.resetNavigation()
            state.setupInProgress = true
            confirmErase = false
        }
    }
}

@Composable
fun ChangePasswordScreen(state: AppState) {
    var current by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val (hint, okay) = passwordHint(p1)
    val canSave = current.isNotEmpty() && okay && p1 == p2 && !busy

    fun save() {
        if (!canSave) return
        busy = true; error = null
        scope.launch {
            val ok = state.vault.changePassword(current.toCharArray(), p1.toCharArray())
            busy = false
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (ok) { state.pop(); state.say(scope, "Master password changed") } else error = "That password isn't right"
        }
    }

    Page(bottomBar = { BusyButton("Change password", busy, enabled = canSave) { save() } }) {
        PageTop({ state.pop() }, "Security", "Master password", "Your recovery code stays the same", Tint.CODE, Icons.Rounded.Password)
        Group {
            row { FormSecret(Icons.Rounded.Lock, Tint.CODE, "Current password", current, { current = it; error = null }, error = error) }
            row { FormSecret(Icons.Rounded.Password, Tint.CODE, hint?.let { "New password · $it" } ?: "New password", p1, { p1 = it }) }
            row {
                FormSecret(
                    Icons.Rounded.Password, Tint.CODE, "Type it again", p2, { p2 = it },
                    error = if (p2.isNotEmpty() && p1 != p2) "The passwords don't match" else null, imeAction = ImeAction.Done, onDone = ::save,
                )
            }
        }
    }
}

@Composable
fun RecoveryKitScreen(state: AppState) {
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val shown = code
    if (shown != null) {
        RecoveryCodeShown(state, shown, "Recovery kit", "Your new code. The old one no longer works.", doneLabel = "Done") { code = null; state.pop() }
        return
    }

    fun make() {
        if (password.isEmpty() || busy) return
        busy = true; error = null
        scope.launch {
            val c = state.vault.newRecoveryCode(password.toCharArray())
            busy = false
            if (c == null) error = "That password isn't right" else { password = ""; code = c }
        }
    }

    Page(bottomBar = { BusyButton("Make a new code", busy, enabled = password.isNotEmpty() && !busy) { make() } }) {
        PageTop({ state.pop() }, "Security", "Recovery kit", "Opens the vault if you forget the password", Tint.RECOVERY, Icons.Rounded.Key)
        Group { row { FormSecret(Icons.Rounded.Lock, Tint.RECOVERY, "Master password", password, { password = it; error = null }, error = error, imeAction = ImeAction.Done, onDone = ::make) } }
    }
}
