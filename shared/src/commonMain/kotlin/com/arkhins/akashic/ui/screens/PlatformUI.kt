package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlutterDash
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.AppNode
import com.arkhins.akashic.dev.AppPlatform
import com.arkhins.akashic.dev.EnvFormat
import com.arkhins.akashic.dev.Need
import com.arkhins.akashic.dev.NeedKind
import com.arkhins.akashic.dev.Platforms
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SigningFiles
import com.arkhins.akashic.dev.SigningKind
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.sync.GitHubState
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.ProjectItem
import kotlinx.coroutines.launch

/*
 * "Built for" on an app's page: the platforms it is made for, and under them what an app of each
 * usually keeps (a website its .env and hosting, an Android app its local.properties and keystore,
 * an iOS app its .xcconfig, certificate, profile and App Store Connect key). What is kept opens;
 * what is missing is one tap to add, already of the right kind and in this app.
 */

fun AppPlatform.icon(): ImageVector = when (this) {
    AppPlatform.WEB -> Icons.Rounded.Language
    AppPlatform.ANDROID -> Brands.Android
    AppPlatform.APPLE -> Brands.Apple
    AppPlatform.WINDOWS -> Brands.Windows
    AppPlatform.LINUX -> Icons.Rounded.Dns
    AppPlatform.FLUTTER -> Icons.Rounded.FlutterDash
}

/** One colour per platform, the same wherever it shows. */
val AppPlatform.tint: Tint
    get() = when (this) {
        AppPlatform.WEB -> Tint.LOGIN
        AppPlatform.ANDROID -> Tint.ENV
        AppPlatform.APPLE -> Tint.NEUTRAL
        AppPlatform.WINDOWS -> Tint.CODE
        AppPlatform.LINUX -> Tint.API
        AppPlatform.FLUTTER -> Tint.RECOVERY
    }

fun NeedKind.icon(): ImageVector = when (this) {
    NeedKind.DOTENV -> Icons.Rounded.Description
    NeedKind.HOSTING -> Icons.Rounded.Cloud
    NeedKind.PROPERTIES, NeedKind.XCCONFIG -> Icons.Rounded.Settings
    NeedKind.JSON -> Icons.Rounded.DataObject
    NeedKind.KEYSTORE, NeedKind.APPLE_CERT, NeedKind.WINDOWS_CERT -> Icons.Rounded.VerifiedUser
    NeedKind.PROFILE -> Icons.Rounded.Badge
    NeedKind.APPLE_KEY -> Icons.Rounded.Key
}

private fun NeedKind.format(): EnvFormat? = when (this) {
    NeedKind.DOTENV -> EnvFormat.DOTENV
    NeedKind.PROPERTIES -> EnvFormat.PROPERTIES
    NeedKind.XCCONFIG -> EnvFormat.XCCONFIG
    NeedKind.JSON -> EnvFormat.JSON
    else -> null
}

private fun NeedKind.signing(): SigningKind? = when (this) {
    NeedKind.KEYSTORE -> SigningKind.KEYSTORE
    NeedKind.APPLE_CERT -> SigningKind.APPLE_CERT
    NeedKind.PROFILE -> SigningKind.PROFILE
    NeedKind.APPLE_KEY -> SigningKind.APPLE_KEY
    NeedKind.WINDOWS_CERT -> SigningKind.WINDOWS_CERT
    else -> null
}

/** The platforms of [node] and what each calls for, on its page in [p]. [onHosting] opens the page's own "Add hosting". */
@Composable
internal fun PlatformSection(state: AppState, p: ProjectItem, node: AppNode, onHosting: () -> Unit) {
    val saved = Platforms.of(p, node.id)
    // Nothing said yet: what is already in the app tells (a keystore means Android, hosting means the web).
    val platforms = saved.ifEmpty { Platforms.fromItems(node) }
    val needs = Platforms.needs(platforms, node)
    var editing by remember { mutableStateOf(false) }

    LayerHeader(
        Icons.Rounded.Devices, Tint.PROJECT, "Built for",
        when { platforms.isEmpty() -> "not said yet"; saved.isEmpty() -> "going by what it holds"; else -> "${needs.count { it.met }} of ${needs.size} kept" },
    ) { SectionAction(Icons.Rounded.Edit, "Choose what it is built for", Tint.PROJECT) { editing = true } }

    if (platforms.isEmpty()) {
        Group { row { LinkRow(Icons.Rounded.Devices, Tint.PROJECT, "What is it built for?", "Android, iOS, web… to see what each one keeps") { editing = true } } }
    } else Group {
        needs.forEach { n ->
            row { NeedRow(n, open = openOf(state, n, node), add = { addNeed(state, n.kind, p.id, node.repo, onHosting) }) }
        }
    }
    if (editing) PlatformsSheet(state, p, node, platforms) { editing = false }
}

/** One thing a platform keeps: the platform's picture, what it is, and a tick when the app has it or "Add" when it doesn't. */
@Composable
private fun NeedRow(n: Need, open: (() -> Unit)?, add: () -> Unit) {
    LinkRow(
        n.platform.icon(), if (n.met) n.platform.tint else Tint.NEUTRAL, n.kind.label,
        if (n.have > 1) "${n.have} kept · ${n.kind.detail.replaceFirstChar { it.lowercase() }}" else n.kind.detail,
        trailing = {
            if (n.met) Icon(Icons.Rounded.CheckCircle, "Kept", Modifier.size(22.dp), tint = Tint.ENV.ink)
            else Row(
                Modifier.clip(RoundedCornerShape(50)).background(Tint.PROJECT.soft).padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(16.dp), tint = Tint.PROJECT.ink)
                Spacer(Modifier.width(2.dp))
                Text("Add", style = MaterialTheme.typography.labelLarge, color = Tint.PROJECT.ink)
            }
        },
        onClick = if (n.met) open else add,
    )
}

/** Where a kept thing opens: the first set or signing file of that kind. Hosting sits right under, on the same page. */
private fun openOf(state: AppState, n: Need, node: AppNode): (() -> Unit)? {
    val set = n.kind.format()?.let { f -> node.envFiles.firstOrNull { it.envFormat == f } }
    if (set != null) return { state.push(Screen.EnvView(set.id)) }
    val file = n.kind.signing()?.let { k -> node.keystores.firstOrNull { it.signing == k } }
    if (file != null) return { state.push(Screen.KeystoreView(file.id)) }
    return null
}

/** Starts the missing thing, already the right kind of file and in this app. */
private fun addNeed(state: AppState, kind: NeedKind, projectId: String, repo: String, onHosting: () -> Unit) {
    when (kind) {
        NeedKind.HOSTING -> onHosting()
        NeedKind.DOTENV -> state.push(Screen.EnvEdit(null, Service.ENV.id, projectId, repo))
        NeedKind.PROPERTIES -> state.push(Screen.EnvEdit(null, Service.ENV.id, projectId, repo, format = EnvFormat.PROPERTIES.id))
        NeedKind.XCCONFIG -> state.push(Screen.EnvEdit(null, Service.ENV.id, projectId, repo, format = EnvFormat.XCCONFIG.id))
        NeedKind.JSON -> state.push(Screen.EnvEdit(null, Service.ENV.id, projectId, repo, format = EnvFormat.JSON.id))
        NeedKind.KEYSTORE -> state.push(Screen.KeystoreAdd(projectId, repo))
        NeedKind.APPLE_CERT, NeedKind.PROFILE, NeedKind.APPLE_KEY -> state.push(Screen.KeystoreAdd(projectId, repo, SigningFiles.APPLE))
        NeedKind.WINDOWS_CERT -> state.push(Screen.KeystoreAdd(projectId, repo, SigningFiles.WINDOWS))
    }
}

/** Choosing what an app is built for: a tile each, and with GitHub signed in a look at the repo to tick them. */
@Composable
private fun PlatformsSheet(state: AppState, p: ProjectItem, node: AppNode, current: List<AppPlatform>, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(current.toSet()) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val signedIn by state.github.state.collectAsState()
    val canLook = '/' in node.repo && signedIn is GitHubState.SignedIn && state.github.client != null
    val c = MaterialTheme.colorScheme
    KitSheet("Built for", Tint.PROJECT, Icons.Rounded.Devices, onDismiss, subtitle = node.name) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppPlatform.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { pf ->
                        val on = pf in picked
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            Modifier.weight(1f).clip(shape).background(if (on) pf.tint.soft else cardColor())
                                .then(if (on) Modifier.border(1.5.dp, pf.tint.ink, shape) else Modifier)
                                .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); picked = if (on) picked - pf else picked + pf }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TintTile(pf.icon(), pf.tint, 34.dp)
                            Text(
                                pf.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp, end = 4.dp),
                            )
                            if (on) Icon(Icons.Rounded.CheckCircle, "Chosen", Modifier.size(18.dp), tint = pf.tint.ink)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (canLook) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Tint.PROJECT.soft)
                    .clickable(enabled = !busy) {
                        busy = true
                        scope.launch {
                            try {
                                val token = state.github.token() ?: throw IllegalStateException("Sign in to GitHub first.")
                                val found = Platforms.detect(state.github.client!!.rootNames(token, node.repo.substringBefore('/'), node.repo.substringAfter('/')))
                                picked = picked + found
                                note = if (found.isEmpty()) "Nothing at the top of the repo says. Tick them yourself." else "Found " + found.joinToString(", ") { it.label }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                note = e.message?.takeIf { it.isNotBlank() } ?: "Couldn't read the repo"
                            } finally { busy = false }
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.TravelExplore, null, Modifier.size(20.dp), tint = Tint.PROJECT.ink)
                Text(
                    if (busy) "Looking at ${node.repo.substringAfter('/')}…" else "Look at the repo on GitHub",
                    style = MaterialTheme.typography.labelLarge, color = Tint.PROJECT.ink, modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, start = 2.dp)) }
        Spacer(Modifier.height(20.dp))
        MainButton("Save", Modifier.fillMaxWidth()) {
            // The project as it is now: something else may have saved it while this was open.
            val now = state.vault.projects.value.firstOrNull { it.id == p.id } ?: p
            state.vault.saveProject(Platforms.with(now, node.id, picked.toList()))
            close {}
        }
    }
}
