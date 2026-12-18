package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import com.arkhins.akashic.res.Res
import com.arkhins.akashic.res.arkhins_logo
import com.arkhins.akashic.res.buy_me_a_coffee
import com.arkhins.akashic.res.github_mark
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Links
import com.arkhins.akashic.ui.components.AppIconMark
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.update.AppInfo
import com.arkhins.akashic.update.AppUpdates
import com.arkhins.akashic.update.UpdateCheckResult
import com.arkhins.akashic.update.UpdateStage
import kotlinx.coroutines.CoroutineScope

/** Checks for a newer build and says what happened; where there's no updater it opens the downloads page. */
fun checkForUpdates(state: AppState, scope: CoroutineScope, openUri: (String) -> Unit) {
    val updater = AppUpdates.updater
    if (updater == null) {
        state.say(scope, "Opening the downloads page for the latest version")
        runCatching { openUri(Links.DOWNLOADS) }
        return
    }
    state.say(scope, "Checking for updates…")
    updater.checkNow { result ->
        when (result) {
            UpdateCheckResult.UpdateAvailable -> {} // the sheet opens by itself
            UpdateCheckResult.UpToDate -> state.say(scope, "You have the latest version of Akashic")
            UpdateCheckResult.Failed -> state.say(scope, "Update check failed. " + (updater.checkError ?: "No reason was given."))
            UpdateCheckResult.Disabled -> state.say(scope, "This is a test build, so it doesn't check for updates")
        }
    }
}

/** A newer build is out and this one must give way: what changed, then download and install, with the progress. */
@Composable
fun UpdateSheet() {
    val updater = AppUpdates.updater ?: return
    val stage by updater.stage.collectAsState()
    val s = stage ?: return
    val uri = LocalUriHandler.current
    val c = MaterialTheme.colorScheme
    // An out-of-date Akashic updates before it goes on: no swipe, tap outside or back closes this.
    KitSheet("Update needed", Tint.PROJECT, Icons.Rounded.SystemUpdate, onDismiss = { updater.dismiss() }, dismissible = false) { close ->
        when (s) {
            is UpdateStage.Available -> {
                Text(
                    "This Akashic (${AppInfo.label()}) is out of date. Update to ${s.info.version} to keep using it. Your vault stays as it is; only the app changes.",
                    style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
                )
                if (s.info.notes.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text("WHAT CHANGED", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp), color = c.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        // GitHub's notes are Markdown: drawn as headings, dots and bold, not as # - and **.
                        ReleaseNotesView(s.info.notes, s.info.version, Tint.PROJECT)
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (s.info.hasApk) MainButton("Update", Modifier.fillMaxWidth()) { updater.update() }
                else MainButton("Open the release page", Modifier.fillMaxWidth()) { runCatching { uri.openUri(s.info.releaseUrl) } }
            }
            is UpdateStage.Downloading -> {
                Text("Downloading Akashic ${s.info.version}…", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                if (s.fraction < 0f) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp), color = c.primary, trackColor = c.surfaceContainerHighest)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(
                            progress = { s.fraction }, modifier = Modifier.weight(1f).height(6.dp),
                            color = c.primary, trackColor = c.surfaceContainerHighest, gapSize = 0.dp, drawStopIndicator = {},
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("${(s.fraction * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            is UpdateStage.NeedsPermission -> {
                Text(
                    "Android needs your permission to install apps from Akashic. Turn it on, then come back and the install carries on by itself.",
                    style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                MainButton("Open settings", Modifier.fillMaxWidth()) { updater.openInstallSettings() }
            }
            is UpdateStage.Installing -> {
                Text("Android is asking you to confirm the install.", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                Spacer(Modifier.height(20.dp))
                MainButton("Install again", Modifier.fillMaxWidth()) { updater.update() }
            }
            is UpdateStage.Failed -> {
                Text(s.message, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                Spacer(Modifier.height(20.dp))
                MainButton("Try again", Modifier.fillMaxWidth()) { updater.update() }
            }
        }
        // The one way past: an update that can't be had just now (no network, no file to install) mustn't lock the vault away.
        if (s is UpdateStage.Failed || (s is UpdateStage.Available && !s.info.hasApk)) {
            Spacer(Modifier.height(8.dp))
            TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
                Text("Open the vault for now", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The foot of the You tab: sponsor and coffee, and the version line. */
@Composable
fun AppFooter() {
    val uri = LocalUriHandler.current
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            val red = Tint.PROJECT.color
            Row(
                Modifier.height(48.dp).clip12().background(Tint.PROJECT.soft).border(1.5.dp, red.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Sponsor Akashic on GitHub") { runCatching { uri.openUri(Links.SPONSOR) } }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(Res.drawable.github_mark), null, Modifier.size(18.dp), tint = red)
                Spacer(Modifier.width(8.dp))
                Text("Sponsor", color = red, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.offset(y = (-1).dp))
            }
            Image(
                painterResource(Res.drawable.buy_me_a_coffee), "Buy me a coffee",
                Modifier.height(48.dp).width(171.dp).clip12()
                    .clickable(onClickLabel = "Buy me a coffee") { runCatching { uri.openUri(Links.COFFEE) } },
            )
        }
        Text(
            "Akashic ${AppInfo.full()} · akashic.arkhins.com",
            style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
        )
    }
}

private fun Modifier.clip12() = this.clip(RoundedCornerShape(12.dp))

/**
 * Credits, as a pull-up, like Nihonjo's: the app and its maker, Arkhins Studio, in a few lines. The
 * full list of open projects Akashic uses is on the website, which the button opens.
 */
@Composable
fun CreditsSheet(onDismiss: () -> Unit) {
    val uri = LocalUriHandler.current
    val c = MaterialTheme.colorScheme
    KitSheet("Credits", Tint.PROJECT, Icons.Rounded.Favorite, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconMark(64.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Akashic", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Version ${AppInfo.full()}", style = MaterialTheme.typography.labelLarge, color = c.primary)
                }
            }
            Paragraph(
                "Akashic is a free, open-source vault for the things people who build apps keep: two-factor codes, " +
                    "logins, API keys, .env files, keystores and Firebase settings. Everything is encrypted on your " +
                    "device with your master password, and it works offline."
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(Res.drawable.arkhins_logo), "Arkhins Studio logo", Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Text("Arkhins Studio", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Paragraph(
                "Akashic is designed and built at Arkhins Studio, the studio of Arkhins, who owns and maintains the " +
                    "app. Akashic is free and open source under the GNU GPL 3.0: anyone can read its code, " +
                    "change it or report a problem on GitHub."
            )
            Paragraph(
                "The encryption, the QR code reading, the service logos and the other open work Akashic uses are " +
                    "made by many people and projects. They are thanked by name on the website."
            )
        }
        Spacer(Modifier.height(20.dp))
        MainButton("See all credits", Modifier.fillMaxWidth()) { runCatching { uri.openUri(Links.CREDITS) } }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
            Text("Close", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Text(
            "akashic.arkhins.com/credits", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
}
