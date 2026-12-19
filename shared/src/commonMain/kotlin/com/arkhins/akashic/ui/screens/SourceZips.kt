package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.BigFileIn
import com.arkhins.akashic.platform.localStamp
import com.arkhins.akashic.sync.AccountState
import com.arkhins.akashic.sync.CloudFiles
import com.arkhins.akashic.sync.CloudUsage
import com.arkhins.akashic.sync.StoreKind
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.softCard
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.SourceZip
import com.arkhins.akashic.vault.withSource
import com.arkhins.akashic.vault.withoutSource

/** Over this, a zip gets a second look before it goes up: node_modules or a build folder is likely in it. */
private const val BIG_ZIP = 150L * 1024 * 1024

/**
 * An app's source code as zips, the last [SourceZip.KEEP], kept in the cloud alone (your Google Drive, your
 * own bucket, or the Akashic cloud): upload one, download one to a place the user picks, delete one, and
 * what Akashic's zips take there.
 */
@Composable
fun SourceSection(state: AppState, p: ProjectItem, appId: String, appName: String) {
    val files = state.cloudFiles
    val acct by state.account.state.collectAsState()
    val picked by state.zipStorage.state.collectAsState()
    LaunchedEffect(Unit) { state.zipStorage.load() }
    val kind = picked.kind?.let { StoreKind.of(it) }
    // Ready to take a zip: a store is picked and set up on this device.
    val signedIn = kind != null && acct.let { state.zipStorage.ready(kind) }
    var choosing by remember { mutableStateOf(false) }
    val zips = p.sources[appId].orEmpty()
    val key = uploadKey(p.id, appId)
    val busy = state.isRunning(key)
    val scope = rememberCoroutineScope()
    var big by remember { mutableStateOf<BigFileIn?>(null) }
    var open by remember { mutableStateOf<SourceZip?>(null) }
    var confirmDrop by remember { mutableStateOf<SourceZip?>(null) }
    var usage by remember { mutableStateOf<CloudUsage?>(null) }
    LaunchedEffect(signedIn, kind, zips.map { it.file }) {
        usage = if (files != null && signedIn && kind != null) runCatching { files.usage(kind.id) }.getOrNull() else null
    }

    LayerHeader(Icons.Rounded.FolderZip, Tint.PROJECT, "Source code", "in the cloud only") {
        if (files != null && signedIn && !busy) SectionAction(Icons.Rounded.CloudUpload, "Upload a zip", Tint.PROJECT) {
            state.platform.pickBigFile { f ->
                when {
                    f == null -> Unit
                    !f.name.endsWith(".zip", ignoreCase = true) -> { f.close(); state.say(scope, "${f.name} isn't a .zip") }
                    f.size > CloudFiles.PART.toLong() * CloudFiles.MAX_PARTS -> { f.close(); state.say(scope, "${f.name} is ${bytesLabel(f.size)}: a zip can be up to 512 MB") }
                    f.size > BIG_ZIP -> big = f
                    else -> upload(state, p.id, appId, f, kind!!.id)
                }
            }
        }
    }
    when {
        files == null -> SoftNote("This build can't reach the internet.", Tint.NEUTRAL, Icons.Rounded.CloudOff)
        !signedIn -> Group { row { LinkRow(Icons.Rounded.Cloud, Tint.PROJECT, "Where zips go", "Your Google Drive or your own bucket", value = "Pick") { choosing = true } } }
    }
    state.transferred[key]?.let { (done, total) -> TransferCard("Uploading", done, total) }
    zips.forEach { z -> state.transferred[downloadKey(z.file)]?.let { (done, total) -> TransferCard("Downloading ${z.name}", done, total) } }
    if (zips.isNotEmpty()) Group {
        zips.forEachIndexed { i, z ->
            row {
                LinkRow(
                    Icons.Rounded.FolderZip, if (i == 0) Tint.PROJECT else Tint.NEUTRAL, z.name,
                    listOfNotNull(bytesLabel(z.size), localStamp(z.at), z.device.ifBlank { null }).joinToString(" · "),
                    value = if (i == 0) "Latest" else null,
                ) { open = z }
            }
        }
    } else if (files != null && signedIn && !busy) SoftNote("No zips of $appName yet.", Tint.PROJECT, Icons.Rounded.FolderZip)
    if (signedIn && kind != null) Group {
        row {
            // Where they go, and what Akashic's zips take there: every app's, not the store's own limit.
            LinkRow(
                Icons.Rounded.Storage, Tint.NEUTRAL, state.storeLine(kind),
                usage?.let { u -> "${bytesLabel(u.bytes)} · " + if (u.files == 1) "1 zip, every app" else "${u.files} zips, every app" },
                value = "Change",
            ) { choosing = true }
        }
    }
    if (choosing) ZipStorageSheet(state) { choosing = false }

    big?.let { f ->
        KitSheet("${f.name} is ${bytesLabel(f.size)}", Tint.API, Icons.Rounded.WarningAmber, onDismiss = { f.close(); big = null }) { close ->
            SoftNote("node_modules, build folders and .git make a zip big.", Tint.API, Icons.Rounded.WarningAmber)
            Spacer(Modifier.height(12.dp))
            MainButton("Upload anyway", Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                big = null
                close { upload(state, p.id, appId, f, kind!!.id) }
            }
        }
    }
    open?.let { z ->
        KitSheet(
            z.name, Tint.PROJECT, Icons.Rounded.FolderZip, onDismiss = { open = null },
            subtitle = "${bytesLabel(z.size)} · ${localStamp(z.at)} · ${StoreKind.of(z.store).title}",
            actions = { ToolbarAction(Icons.Rounded.DeleteOutline, "Delete", danger = true) { open = null; confirmDrop = z } },
        ) { close ->
            MainButton("Download", Modifier.fillMaxWidth().padding(horizontal = 16.dp), enabled = files != null && !state.isRunning(downloadKey(z.file))) {
                close { download(state, z) }
            }
        }
    }
    confirmDrop?.let { z ->
        ConfirmDelete("Delete ${z.name}?", "It goes from ${StoreKind.of(z.store).title}, the only place it's kept.", onCancel = { confirmDrop = null }) {
            confirmDrop = null
            drop(state, p.id, appId, z)
        }
    }
}

@Composable
private fun TransferCard(title: String, done: Long, total: Long) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).softCard(Tint.PROJECT).padding(14.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = c.onSurface)
        Text(if (total > 0) "${bytesLabel(done)} of ${bytesLabel(total)}" else bytesLabel(done), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        if (total > 0) LinearProgressIndicator(
            progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp), color = Tint.PROJECT.color, trackColor = Tint.PROJECT.soft,
            gapSize = 0.dp, drawStopIndicator = {},
        ) else LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp), color = Tint.PROJECT.color, trackColor = Tint.PROJECT.soft)
    }
}

private fun uploadKey(projectId: String, appId: String) = "source-up:$projectId:$appId"
private fun downloadKey(file: String) = "source-down:$file"

private fun upload(state: AppState, projectId: String, appId: String, f: BigFileIn, storeId: String) {
    val files = state.cloudFiles ?: return f.close()
    val key = uploadKey(projectId, appId)
    state.transferred[key] = 0L to f.size
    state.run(key, failed = "${f.name} didn't upload") {
        try {
            val zip = files.upload(f, storeId) { state.transferred[key] = it to f.size }.copy(device = state.platform.name)
            // The project may have gone, or the vault locked, while it was sending: then the zip has no home.
            val p = state.vault.projects.value.firstOrNull { it.id == projectId }
            if (p == null || !state.vault.unlocked.value) { state.dropCloudFiles(listOf(zip)); return@run }
            val (kept, gone) = p.withSource(appId, zip)
            state.vault.saveProject(kept)
            state.dropCloudFiles(gone)
            state.say(state.appScope, "Uploaded ${zip.name}")
        } finally {
            state.transferred.remove(key)
        }
    }
}

private fun download(state: AppState, z: SourceZip) {
    val files = state.cloudFiles ?: return
    state.platform.saveBigFile(z.name) { out ->
        if (out == null) return@saveBigFile
        val key = downloadKey(z.file)
        state.transferred[key] = 0L to z.size
        state.run(key, done = "Saved ${z.name}", failed = "${z.name} didn't download") {
            try {
                files.download(z, out) { state.transferred[key] = it to z.size }
            } finally {
                state.transferred.remove(key)
            }
        }
    }
}

private fun drop(state: AppState, projectId: String, appId: String, z: SourceZip) {
    val files = state.cloudFiles ?: return
    state.run("source-drop:${z.file}", done = "Deleted ${z.name}", failed = "${z.name} wasn't deleted") {
        files.drop(listOf(z.file), z.store)
        state.vault.projects.value.firstOrNull { it.id == projectId }?.let { state.vault.saveProject(it.withoutSource(appId, z.file)) }
    }
}

/** A size the way people say it: "820 KB", "34 MB", "1.2 GB". */
internal fun bytesLabel(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024L * 1024 -> "${(bytes + 1023) / 1024} KB"
    bytes < 1024L * 1024 * 1024 -> "${(bytes + 524_288) / 1_048_576} MB"
    else -> "${(bytes * 10 / (1024L * 1024 * 1024)) / 10.0} GB"
}
