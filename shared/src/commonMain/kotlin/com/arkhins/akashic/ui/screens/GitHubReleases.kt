package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Code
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Cut
import com.arkhins.akashic.dev.DbBrowse
import com.arkhins.akashic.sync.GitHubClient
import com.arkhins.akashic.sync.GitHubException
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.sync.GitHubRelease
import com.arkhins.akashic.sync.ReleaseAsset
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.softCard

/** Releases are green: something shipped. */
internal val RELEASE = Tint.ENV

/** How many older releases show before "Show all". */
private const val OLDER_SHOWN = 4
/** How many files the latest release's card lists before the rest move to its sheet. */
private const val FILES_SHOWN = 5
/** How many releases an app's page reads to find the latest. */
private const val LATEST_READ = 10

/** The web link that downloads the repo's source at [tag], which a browser opens without the API. */
internal fun sourceZip(fullName: String, tag: String): String =
    "https://github.com/$fullName/archive/refs/tags/" + tag.split('/').joinToString("/") { GitHubClient.enc(it) } + ".zip"

/** The release GitHub calls latest: the newest that is neither a draft nor a pre-release. */
internal fun latestOf(list: List<GitHubRelease>): GitHubRelease? = list.firstOrNull { !it.draft && !it.prerelease }

/** A symbol for a file by its ending: an app, a desktop installer, an archive, or a plain file. */
private fun fileIcon(name: String) = name.lowercase().let { n ->
    when {
        n.endsWith(".apk") || n.endsWith(".aab") -> Icons.Rounded.Android
        n.endsWith(".exe") || n.endsWith(".msi") || n.endsWith(".msix") -> Icons.Rounded.DesktopWindows
        n.endsWith(".dmg") || n.endsWith(".pkg") || n.endsWith(".deb") || n.endsWith(".rpm") || n.endsWith(".appimage") -> Icons.Rounded.Laptop
        n.endsWith(".zip") || n.endsWith(".gz") || n.endsWith(".tgz") || n.endsWith(".7z") || n.endsWith(".xz") -> Icons.Rounded.FolderZip
        else -> Icons.Rounded.Description
    }
}

/** "Latest · 3 Dec 2026", "Pre-release · …", "Draft". */
private fun releaseMarks(r: GitHubRelease, latest: Boolean): List<Pair<String, Tint>> = buildList {
    when {
        r.draft -> add("Draft" to Tint.NEUTRAL)
        r.prerelease -> add("Pre-release" to Tint.API)
        latest -> add("Latest" to RELEASE)
    }
}

/**
 * A repo's releases: the latest as a card with its files to download and a link to its page on
 * GitHub, older ones as rows that open the same in a sheet. Null [releases] are still loading and
 * show nothing; an empty list says there are none.
 */
@Composable
internal fun ReleasesSection(fullName: String, releases: List<GitHubRelease>?, more: Boolean) {
    val uri = LocalUriHandler.current
    var open by remember(fullName) { mutableStateOf<GitHubRelease?>(null) }
    var all by remember(fullName) { mutableStateOf(false) }
    val list = releases ?: return
    val latest = latestOf(list)
    LayerHeader(Icons.Rounded.NewReleases, RELEASE, "Releases", if (list.isEmpty()) null else "${list.size}${if (more) "+" else ""}") {
        ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "All releases on GitHub") { runCatching { uri.openUri("https://github.com/$fullName/releases") } }
    }
    if (list.isEmpty()) { QuietLine("None yet"); return }
    val first = latest ?: list.first()
    LatestCard(fullName, first, first == latest) { open = first }
    val rest = list.filter { it != first }
    if (rest.isNotEmpty()) Group(Modifier.padding(top = 4.dp)) {
        (if (all) rest else rest.take(OLDER_SHOWN)).forEach { r -> row { ReleaseRow(r) { open = r } } }
        if (rest.size > OLDER_SHOWN) row {
            LinkRow(if (all) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, Tint.NEUTRAL, if (all) "Show fewer" else "Show all ${rest.size}") { all = !all }
        }
    }
    open?.let { r -> ReleaseSheet(fullName, r, r == latest) { open = null } }
}

/**
 * The newest release of an app's repo, at the foot of the app's page under the keys that sign it:
 * the same card as on the repo's own page, read from GitHub when the page opens. Nothing shows
 * without a GitHub sign-in or while it is read; a repo with no release says so.
 */
@Composable
internal fun LatestReleaseSection(state: AppState, fullName: String) {
    val account by state.github.state.collectAsState()
    var releases by remember(fullName) { mutableStateOf<List<GitHubRelease>?>(null) }
    var open by remember(fullName) { mutableStateOf(false) }
    LaunchedEffect(fullName, account) {
        val token = state.github.token() ?: return@LaunchedEffect
        val client = state.github.client ?: return@LaunchedEffect
        releases = try { client.releases(token, fullName, LATEST_READ) } catch (_: GitHubException) { null }
    }
    val list = releases ?: return
    val latest = latestOf(list)
    val first = latest ?: list.firstOrNull()
    LayerHeader(Icons.Rounded.NewReleases, RELEASE, "Release", if (first == null) "none yet" else "the latest on GitHub") {
        ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Every release of the repo") { state.push(Screen.GitHubRepoView(fullName)) }
    }
    if (first == null) { QuietLine("Nothing released from this repo yet"); return }
    LatestCard(fullName, first, first == latest) { open = true }
    if (open) ReleaseSheet(fullName, first, first == latest) { open = false }
}

/** The latest release: its tag large, its title and date, and its files, each a tap from downloading. */
@Composable
private fun LatestCard(fullName: String, r: GitHubRelease, latest: Boolean, onMore: () -> Unit) {
    val uri = LocalUriHandler.current
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(RELEASE)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onMore).padding(start = 14.dp, end = 8.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TintTile(Icons.Rounded.NewReleases, RELEASE, 48.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.tag, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = listOfNotNull(r.name.takeIf { it.isNotBlank() && it != r.tag }, repoDate(r.publishedAt)).joinToString(" · ")
                if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "View on GitHub") { runCatching { uri.openUri(r.url) } }
        }
        val marks = releaseMarks(r, latest)
        ChipRow(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 6.dp)) {
            marks.forEach { (t, tint) -> Chip(t, tint) }
            Chip(if (r.assets.size == 1) "1 file" else "${r.assets.size} files")
            val downloads = r.assets.sumOf { it.downloads }
            if (downloads > 0) Chip(if (downloads == 1) "1 download" else "$downloads downloads")
        }
        r.assets.take(FILES_SHOWN).forEach { a -> AssetRow(a) { runCatching { uri.openUri(a.url) } } }
        if (r.assets.size > FILES_SHOWN) {
            AssetLine(Icons.Rounded.ExpandMore, "${r.assets.size - FILES_SHOWN} more files", null, onClick = onMore)
        }
        AssetLine(Icons.Rounded.Code, "Source code", "zip") { runCatching { uri.openUri(sourceZip(fullName, r.tag)) } }
        Spacer(Modifier.height(6.dp))
    }
}

/** An older release: its tag, title, date and marks; a tap opens its files. */
@Composable
private fun ReleaseRow(r: GitHubRelease, onClick: () -> Unit) {
    val tint = when { r.draft -> Tint.NEUTRAL; r.prerelease -> Tint.API; else -> RELEASE }
    val detail = listOfNotNull(
        r.name.takeIf { it.isNotBlank() && it != r.tag },
        repoDate(r.publishedAt),
        releaseMarks(r, false).firstOrNull()?.first,
        if (r.assets.isEmpty()) null else if (r.assets.size == 1) "1 file" else "${r.assets.size} files",
    ).joinToString(" · ")
    LinkRow(Icons.Rounded.NewReleases, tint, r.tag, detail, onClick = onClick)
}

/** One release in full: view it on GitHub, download the source, and every file it carries. */
@Composable
private fun ReleaseSheet(fullName: String, r: GitHubRelease, latest: Boolean, onDismiss: () -> Unit) {
    val uri = LocalUriHandler.current
    val c = MaterialTheme.colorScheme
    KitSheet(r.tag, if (r.prerelease) Tint.API else if (r.draft) Tint.NEUTRAL else RELEASE, Icons.Rounded.NewReleases, onDismiss) { _ ->
        val line = listOfNotNull(r.name.takeIf { it.isNotBlank() && it != r.tag }, repoDate(r.publishedAt)).joinToString(" · ")
        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
        val marks = releaseMarks(r, latest)
        if (marks.isNotEmpty()) ChipRow(Modifier.padding(top = 8.dp)) { marks.forEach { (t, tint) -> Chip(t, tint) } }
        QuickActions(RELEASE, listOf(
            QuickAction(Icons.AutoMirrored.Rounded.OpenInNew, "View", "Open this release on GitHub") { runCatching { uri.openUri(r.url) } },
            QuickAction(Icons.Rounded.Code, "Source", "Download the code at ${r.tag} as a zip") { runCatching { uri.openUri(sourceZip(fullName, r.tag)) } },
        ), Modifier.padding(top = 14.dp), inset = false)
        if (r.assets.isEmpty()) {
            Text("No files attached.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp))
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).softCard(Tint.NEUTRAL).padding(vertical = 4.dp)) {
                r.assets.forEach { a -> AssetRow(a) { runCatching { uri.openUri(a.url) } } }
            }
        }
    }
}

/** A file of a release: what kind, its name, size and downloads; a tap downloads it. */
@Composable
private fun AssetRow(a: ReleaseAsset, onClick: () -> Unit) {
    val detail = listOfNotNull(
        DbBrowse.size(a.size).takeIf { a.size > 0 },
        if (a.downloads == 1) "1 download" else if (a.downloads > 1) "${a.downloads} downloads" else null,
    ).joinToString(" · ")
    AssetLine(fileIcon(a.name), Cut.middle(a.name, 34), detail.ifBlank { null }, Icons.Rounded.Download, onClick)
}

@Composable
private fun AssetLine(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String?, action: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(icon, Tint.NEUTRAL, 34.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
        }
        if (action != null) Icon(action, "Download", Modifier.size(22.dp), tint = RELEASE.ink)
    }
}
