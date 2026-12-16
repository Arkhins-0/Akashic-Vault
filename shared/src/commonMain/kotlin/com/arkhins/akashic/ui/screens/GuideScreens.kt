package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Links
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.Tab
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.ItemCard
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LetterTile
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.PillAction
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.components.softCard

// The Guide: everything Akashic does, one card each. A card opens to a small picture of the thing
// (drawn with the app's own parts and made-up "ZZ" items, never the vault's), what to know about
// it, and a button that goes there. "How Akashic works" is the short version, shown once after a
// new vault is made.

/** One thing Akashic does, as the Guide shows it. */
class Feature(
    val icon: ImageVector,
    val tint: Tint,
    val title: String,
    val line: String,
    val points: List<String>,
    /** The button's words. */
    val go: String,
    /** A web page the button opens, in place of [open]. */
    val link: String? = null,
    val open: (AppState) -> Unit = {},
    val preview: @Composable ColumnScope.() -> Unit,
)

internal val features: List<Feature> = listOf(
    Feature(
        Icons.Rounded.Shield, Tint.CODE, "Codes", "The six digits a site asks for after your password",
        listOf(
            "Scan the QR code a site shows, or type its key",
            "Bring codes over from Google Authenticator, Aegis or 2FAS",
            "Tap a code to copy it",
            "Keep an account's recovery codes beside its code",
        ),
        "Go to Codes", open = { it.goTab(Tab.CODES) },
    ) { CodesPreview() },
    Feature(
        Icons.Rounded.Key, Tint.LOGIN, "Logins", "A site, its user name and its password",
        listOf(
            "Type one in, or let Akashic make a strong password",
            "Import a CSV file from Chrome, Bitwarden or Firefox",
            "Tap a value to copy it. It leaves the clipboard by itself",
        ),
        "Go to Vault", open = { it.goTab(Tab.VAULT) },
    ) { LoginsPreview() },
    Feature(
        Icons.Rounded.VpnKey, Tint.API, "API keys and tokens", "For OpenAI, Stripe, GitHub, npm and the rest",
        listOf(
            "A key can belong to a project, so you know what uses it",
            "Hidden until you show it, copied with a tap",
        ),
        "Go to Vault", open = { it.goTab(Tab.VAULT) },
    ) { ApiPreview() },
    Feature(
        Icons.Rounded.Description, Tint.ENV, "Configs", "A .env file, or a service's settings, name by name",
        listOf(
            "Paste a .env file and Akashic splits it into names and values",
            "One config for each environment of a site or app",
            "Copy one value, or the whole config as a .env file",
        ),
        "Go to Vault", open = { it.goTab(Tab.VAULT) },
    ) { SetsPreview() },
    Feature(
        Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Keystores", "The file that signs your Android app",
        listOf(
            "Add a .jks, .keystore or .p12 file, or make a new key",
            "SHA-1 and SHA-256 fingerprints, ready to copy",
            "The file and its passwords stay together",
        ),
        "Go to Vault", open = { it.goTab(Tab.VAULT) },
    ) { KeystorePreview() },
    Feature(
        Icons.Rounded.Folder, Tint.PROJECT, "Projects", "Everything one site or app needs, in one place",
        listOf(
            "A project holds its repos, and a repo its configs, keys and keystores",
            "Bring your repos in from GitHub",
            "New items made inside a project stay in it",
        ),
        "Go to Home", open = { it.goTab(Tab.HOME) },
    ) { ProjectPreview() },
    Feature(
        Icons.Rounded.Link, Tint.CLOUD, "Services", "GitHub, Vercel and others, beside your vault",
        listOf(
            "Sign in to GitHub, Vercel, Netlify, Neon, Supabase, Cloudflare or Firebase",
            "Compare a config with what the service holds, then pull or push",
            "GitHub never shows a secret's value. Akashic keeps yours and tells you when it changes there",
        ),
        "Go to You", open = { it.goTab(Tab.YOU) },
    ) { ServicesPreview() },
    Feature(
        Icons.AutoMirrored.Rounded.FactCheck, Tint.RECOVERY, "Checkup", "What needs a look, and what is linked",
        listOf(
            "Errors first, then what to check",
            "Shows where one value lives in more than one place",
            "Set aside what is fine as it is",
        ),
        "Open Checkup", open = { it.push(Screen.Checkup) },
    ) { CheckupPreview() },
    Feature(
        Icons.Rounded.Save, Tint.ENV, "Backup and recovery", "Two ways back into your vault",
        listOf(
            "Save an encrypted backup file wherever you like",
            "The recovery code opens the vault if you forget the password",
            "Akashic reminds you when the backup is over a month old",
        ),
        "Open Backup", open = { it.push(Screen.Backup) },
    ) { BackupPreview() },
    Feature(
        Icons.Rounded.Lock, Tint.CODE, "Lock", "Closed whenever you are away",
        listOf(
            "Locks by itself after the time you choose",
            "Opens with a fingerprint on a phone",
            "Copied secrets are cleared from the clipboard",
            "Codes can stay hidden until tapped",
        ),
        "Open Security", open = { it.push(Screen.Security) },
    ) { LockPreview() },
    Feature(
        Icons.Rounded.Notifications, NT, "Alerts", "Told when something changes",
        listOf(
            "A value changed on a service, a project was deleted, sync stopped, the backup is old, a new version is out",
            "Turn on the hourly check to hear of them while Akashic is closed",
            "Each kind can be turned off",
        ),
        "Open Notifications", open = { it.push(Screen.Notifications) },
    ) { AlertsPreview() },
    Feature(
        Icons.Rounded.CloudSync, Tint.API, "Sync", "The same vault on your other devices",
        listOf(
            "Make an account with an email address, or sign in with Google",
            "Items are encrypted on the device before they are uploaded",
            "The account password is not your master password",
        ),
        "Open Account and sync", open = { it.push(Screen.Account) },
    ) { SyncPreview() },
    Feature(
        Icons.Rounded.Computer, Tint.NEUTRAL, "On Windows", "The same vault on a computer",
        listOf(
            "A sidebar, a list and the chosen item side by side",
            "Click a value to copy it. Ctrl K searches everything",
            "Opens the backups your phone saves",
        ),
        "See the downloads", link = Links.DOWNLOADS,
    ) { WindowsPreview() },
)

@Composable
fun GuideScreen(state: AppState) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    Page {
        PageTop({ state.pop() }, "Help", "Guide", "Everything Akashic does, with a picture of each", Tint.CODE, Icons.Rounded.AutoStories)
        ItemCard(Tint.CODE, "How Akashic works", "Five things to know, in a minute", tile = { TintTile(Icons.Rounded.PlayArrow, Tint.CODE, 44.dp) }) { state.tutorial = true }
        Section("Everything in Akashic")
        features.forEach { f ->
            FeatureCard(f, open == f.title, { open = if (open == f.title) null else f.title }) {
                if (f.link != null) runCatching { uri.openUri(f.link) } else f.open(state)
            }
        }
    }
}

@Composable
private fun FeatureCard(f: Feature, open: Boolean, onToggle: () -> Unit, onGo: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val turn by animateFloatAsState(if (open) 180f else 0f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(f.tint)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close" else "Open") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggle() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintTile(f.icon, f.tint, 44.dp)
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)) {
                Text(f.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(f.line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(24.dp).rotate(turn), tint = c.outline)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                PreviewFrame(f.tint, f.preview)
                Spacer(Modifier.height(12.dp))
                f.points.forEach { Point(it, f.tint) }
                Spacer(Modifier.height(10.dp))
                PillAction(Icons.AutoMirrored.Rounded.ArrowForward, f.go, f.tint, Modifier.fillMaxWidth(), onGo)
            }
        }
    }
}

/** A picture's frame: the kind's soft colour with a fine border, and the page's own colour inside. */
@Composable
internal fun PreviewFrame(tint: Tint, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(tint.soft).border(1.dp, tint.color.copy(alpha = 0.22f), shape).padding(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.background).padding(12.dp), content = content)
    }
}

@Composable
private fun Point(text: String, tint: Tint) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Box(Modifier.padding(top = 7.dp).size(6.dp).background(tint.color, CircleShape))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 10.dp))
    }
}

// ---- the pictures' parts ----

@Composable
private fun MockRow(tile: @Composable () -> Unit, title: String, detail: String, end: @Composable RowScope.() -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        tile()
        Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

@Composable
private fun Mono(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) =
    Text(text, modifier, color = color, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A value as the app shows one: a quiet label over it, and what can be done with it at the end. */
@Composable
private fun MockField(label: String, value: String, tint: Tint, icons: List<ImageVector> = listOf(Icons.Rounded.ContentCopy)) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardColor()).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Mono(value)
        }
        icons.forEach { Icon(it, null, Modifier.padding(start = 10.dp).size(18.dp), tint = tint.ink) }
    }
}

@Composable
private fun MockPill(icon: ImageVector, label: String, tint: Tint, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(tint.soft).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint.ink)
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint.ink, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun Gap(height: Int = 8) = Spacer(Modifier.height(height.dp))

// ---- the pictures ----

@Composable
private fun CodesPreview() {
    val c = MaterialTheme.colorScheme
    val left by rememberInfiniteTransition().animateFloat(1f, 0f, infiniteRepeatable(tween(30_000, easing = LinearEasing)))
    MockRow({ LetterTile("ZZ Mail", Tint.CODE, 40.dp) }, "ZZ Mail", "zz.user") {
        Text("482 913", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Tint.CODE.ink)
    }
    Gap(10)
    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth(left).fillMaxHeight().background(Tint.CODE.color))
    }
}

@Composable
private fun LoginsPreview() {
    MockRow({ LetterTile("ZZ Shop", Tint.LOGIN, 40.dp) }, "ZZ Shop", "zz.user")
    Gap()
    MockField("Password", "••••••••••••", Tint.LOGIN, listOf(Icons.Rounded.Visibility, Icons.Rounded.ContentCopy))
}

@Composable
private fun ApiPreview() {
    MockRow({ TintTile(Icons.Rounded.VpnKey, Tint.API, 40.dp) }, "ZZ Maps key", "ZZ app")
    Gap()
    MockField("Key", "zz_live_••••••••4f2a", Tint.API, listOf(Icons.Rounded.Visibility, Icons.Rounded.ContentCopy))
}

@Composable
private fun SetsPreview() {
    val c = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip("Production", Tint.ENV); Chip("Vercel", Tint.CLOUD) }
    Gap()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardColor())) {
        listOf("NAME" to "VALUE", "API_URL" to "https://zz.example", "DB_URL" to "••••••••••", "ZZ_KEY" to "••••••••••").forEachIndexed { i, (name, value) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.outlineVariant))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                if (i == 0) {
                    Text(name, Modifier.weight(0.42f), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                } else {
                    Mono(name, Modifier.weight(0.42f), bold = true)
                    Mono(value, Modifier.weight(0.58f), color = c.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun KeystorePreview() {
    MockRow({ TintTile(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, 40.dp) }, "zz-release.jks", "1 key · RSA 2048")
    Gap()
    MockField("SHA-1", "00:11:22:33:44:55:66:77:88:99:…", Tint.KEYSTORE)
    Gap(6)
    MockField("SHA-256", "AA:BB:CC:DD:EE:FF:00:11:22:33:…", Tint.KEYSTORE)
}

@Composable
private fun ProjectPreview() {
    val c = MaterialTheme.colorScheme
    MockRow({ TintTile(Icons.Rounded.Folder, Tint.PROJECT, 40.dp) }, "ZZ app", "1 repo · 6 items")
    Row(Modifier.padding(start = 20.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Brands.GitHub, null, Modifier.size(16.dp), tint = c.onSurfaceVariant)
        Text("zz/app-web", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, modifier = Modifier.padding(start = 8.dp))
    }
    ChipRow(Modifier.padding(start = 20.dp, top = 8.dp)) { Chip("2 configs", Tint.ENV); Chip("3 keys", Tint.API); Chip("1 keystore", Tint.KEYSTORE) }
}

@Composable
private fun ServicesPreview() {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardColor())) {
        listOf(
            Triple("API_URL", "Same", Tint.ENV to Icons.Rounded.Check),
            Triple("DB_URL", "Changed on Vercel", Tint.API to Icons.Rounded.SyncProblem),
            Triple("ZZ_KEY", "Only here", Tint.LOGIN to Icons.Rounded.ArrowUpward),
        ).forEachIndexed { i, (name, word, look) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.outlineVariant))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Mono(name, Modifier.weight(1f), bold = true)
                Icon(look.second, null, Modifier.size(15.dp), tint = look.first.ink)
                Text(word, style = MaterialTheme.typography.labelMedium, color = look.first.ink, modifier = Modifier.padding(start = 5.dp))
            }
        }
    }
    Gap()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MockPill(Icons.Rounded.ArrowDownward, "Pull", Tint.CLOUD, Modifier.weight(1f))
        MockPill(Icons.Rounded.ArrowUpward, "Push", Tint.CLOUD, Modifier.weight(1f))
    }
}

@Composable
private fun RowScope.MockStat(icon: ImageVector, tint: Tint, value: String, label: String) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(cardColor()).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint.ink)
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = c.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun CheckupPreview() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MockStat(Icons.Rounded.ErrorOutline, Tint.DANGER, "1", "Error")
        MockStat(Icons.Rounded.WarningAmber, Tint.API, "2", "To check")
        MockStat(Icons.Rounded.Link, Tint.ENV, "4", "Linked")
    }
}

@Composable
private fun BackupPreview() {
    MockRow({ TintTile(Icons.Rounded.Save, Tint.ENV, 40.dp) }, "Backup file", "Encrypted, kept where you choose")
    Gap()
    MockField("Recovery code", "•••• •••• •••• ••••", Tint.RECOVERY, listOf(Icons.Rounded.Visibility))
}

@Composable
private fun LockPreview() {
    MockRow({ TintTile(Icons.Rounded.Fingerprint, Tint.CODE, 40.dp) }, "Locked", "Fingerprint or master password") {
        Icon(Icons.Rounded.Lock, null, Modifier.size(20.dp), tint = Tint.CODE.ink)
    }
    Gap(10)
    ChipRow { Chip("Locks after 1 min", Tint.CODE); Chip("Clipboard clears in 30 s", Tint.CODE) }
}

@Composable
private fun AlertsPreview() {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardColor()).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Notifications, null, Modifier.size(14.dp), tint = NT.ink)
            Text("Akashic · now", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
        }
        Gap(4)
        Text("ZZ app · Production changed on Vercel", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface)
        Text("2 values: API_URL, DB_URL", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun SyncPreview() {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Smartphone, null, Modifier.size(30.dp), tint = c.onSurface)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(2.dp).background(c.outlineVariant))
        Box(Modifier.size(44.dp).background(Tint.API.soft, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Lock, null, Modifier.size(20.dp), tint = Tint.API.ink) }
        Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(2.dp).background(c.outlineVariant))
        Icon(Icons.Rounded.Computer, null, Modifier.size(30.dp), tint = c.onSurface)
    }
    Gap()
    Text("Encrypted before it leaves the device", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun WindowsPreview() {
    val c = MaterialTheme.colorScheme
    val pane = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.width(56.dp).fillMaxHeight().clip(pane).background(cardColor()).padding(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf(Tint.CODE, Tint.LOGIN, Tint.PROJECT, Tint.ENV, Tint.KEYSTORE).forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(t.color, RoundedCornerShape(3.dp)))
                    Box(Modifier.padding(start = 5.dp).fillMaxWidth().height(5.dp).background(c.surfaceContainerHighest, CircleShape))
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().clip(pane).background(cardColor()).padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(4) { i -> Box(Modifier.fillMaxWidth().height(15.dp).background(if (i == 1) Tint.LOGIN.soft else c.surfaceContainerHigh, RoundedCornerShape(5.dp))) }
        }
        Column(Modifier.weight(1.4f).fillMaxHeight().clip(pane).background(cardColor()).padding(9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.width(64.dp).height(8.dp).background(c.onSurface.copy(alpha = 0.7f), CircleShape))
            repeat(2) { Box(Modifier.fillMaxWidth().height(22.dp).background(c.surfaceContainerHigh, RoundedCornerShape(6.dp))) }
        }
    }
}

// ---- how Akashic works ----

/** The short version: five things to know, each with a picture. Shown once after a new vault is made, and from the Guide. */
@Composable
fun TutorialSheet(onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    KitSheet("How Akashic works", Tint.CODE, Icons.Rounded.AutoStories, onDismiss, subtitle = "Five things to know") { close ->
        Step(1, "One password opens it", "Your master password unlocks the vault. Nothing leaves this device unless you turn sync on.", Tint.CODE) { LockPreview() }
        Step(2, "Four tabs", "Home finds and adds things. Codes holds your sign-in codes. Vault has everything by kind. You has settings, services and help.", Tint.LOGIN) {
            Row(Modifier.fillMaxWidth()) {
                listOf(Icons.Rounded.Home to "Home", Icons.Rounded.Shield to "Codes", Icons.Rounded.GridView to "Vault", Icons.Rounded.AccountCircle to "You").forEachIndexed { i, (icon, name) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, Modifier.size(24.dp), tint = if (i == 0) c.primary else c.onSurfaceVariant)
                        Text(name, style = MaterialTheme.typography.labelMedium, color = if (i == 0) c.primary else c.onSurfaceVariant)
                    }
                }
            }
        }
        Step(3, "A colour for each kind", "A code is always indigo, a login blue, a key amber. You know what something is before you read it.", Tint.PROJECT) {
            Row(Modifier.fillMaxWidth()) {
                listOf(
                    Triple(Icons.Rounded.Shield, Tint.CODE, "Codes"), Triple(Icons.Rounded.Key, Tint.LOGIN, "Logins"), Triple(Icons.Rounded.VpnKey, Tint.API, "Keys"),
                    Triple(Icons.Rounded.Description, Tint.ENV, "Configs"), Triple(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Signing"),
                ).forEach { (icon, tint, name) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        TintTile(icon, tint, 36.dp)
                        Text(name, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        Step(4, "Tap to copy", "Tap a value and it is copied. A copied secret leaves the clipboard by itself a little later.", Tint.API) { ApiPreview() }
        Step(5, "Keep a way back", "Save a backup file, and keep the recovery code somewhere other than this device.", Tint.ENV) { BackupPreview() }
        Spacer(Modifier.height(8.dp))
        MainButton("Got it", Modifier.fillMaxWidth()) { close {} }
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 44.dp), shape = CircleShape) {
            Text("It stays under You, in Guide", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun Step(number: Int, title: String, text: String, tint: Tint, picture: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).background(tint.soft, CircleShape), contentAlignment = Alignment.Center) {
            Text("$number", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint.ink)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.onSurface, modifier = Modifier.padding(start = 10.dp))
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    PreviewFrame(tint, picture)
    Spacer(Modifier.height(20.dp))
}
