package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.ExpandLess
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.mutableStateMapOf

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.arkhins.akashic.vault.allRepos
import com.arkhins.akashic.vault.appList
import com.arkhins.akashic.ui.components.Brands

import com.arkhins.akashic.ui.components.IconChooserRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ItemCard
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.TileGrid
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.AllDetails
import com.arkhins.akashic.ui.components.FieldRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.SoftNote
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Token
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontFamily
import com.arkhins.akashic.ui.components.ItemIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Public
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.dev.EnvFormat
import com.arkhins.akashic.dev.EnvFormats
import com.arkhins.akashic.dev.EnvParser
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.FirebaseConfig
import com.arkhins.akashic.dev.Pasted
import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.Inspect
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.firebaseAppLabel
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Label
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.fullName
import com.arkhins.akashic.ui.components.SectionAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.arkhins.akashic.dev.Place
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Lock
import com.arkhins.akashic.ui.components.PillAction
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CallSplit
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.VERCEL_TARGETS
import com.arkhins.akashic.dev.vercelTarget
import com.arkhins.akashic.dev.countLine
import com.arkhins.akashic.dev.firebaseConfigJs
import com.arkhins.akashic.dev.firebaseDotenv
import com.arkhins.akashic.dev.githubCommands
import com.arkhins.akashic.dev.placeTitle
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.serviceLabel
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.vercelCommands
import com.arkhins.akashic.dev.vercelDotenv
import com.arkhins.akashic.dev.upperSnake
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.keystore.Expiry
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Attach
import androidx.compose.material.icons.rounded.CloudDownload
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.FlatCard
import com.arkhins.akashic.ui.components.InitialTile
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ProjectItem
import kotlinx.coroutines.launch

/** Environments in the usual order; anything else sorts after them by name. */
private val ENV_ORDER = listOf("dev", "development", "local", "test", "staging", "preview", "prod", "production")
private fun envSort(e: String) = ENV_ORDER.indexOf(e.lowercase()).let { if (it < 0) 100 else it }

fun Service.icon(): ImageVector = when (this) {
    Service.ENV -> Icons.Rounded.Description
    Service.GITHUB -> Brands.GitHub
    Service.VERCEL -> Brands.Vercel
    Service.FIREBASE -> Brands.Firebase
    Service.WINDOWS -> Brands.Windows
    Service.SUPABASE -> Brands.Supabase
    Service.NEON -> Brands.Neon
    Service.CLOUDFLARE -> Brands.Cloudflare
    Service.NETLIFY -> Brands.Netlify
    Service.AWS -> AwsMark
    Service.OTHER -> Icons.Rounded.Extension
}

/** The picture of a kind of config file: Android's robot for local.properties, the apple for an .xcconfig. */
fun EnvFormat.icon(): ImageVector = when (this) {
    EnvFormat.DOTENV -> Icons.Rounded.Description
    EnvFormat.PROPERTIES -> Brands.Android
    EnvFormat.XCCONFIG -> Brands.Apple
    EnvFormat.JSON -> Icons.Rounded.DataObject
}

/** A set's symbol: its service's mark, for "Other" the named service's (Netlify, Supabase…), for a file its kind's. */
fun EnvFile.symbol(): ImageVector = when (serviceKind) {
    Service.OTHER -> Brands.of(service) ?: Service.OTHER.icon()
    Service.ENV -> envFormat.icon()
    else -> serviceKind.icon()
}

/** Sets in the order a project page lists them. */
fun List<EnvFile>.ordered() = sortedWith(compareBy({ it.serviceKind.ordinal }, { it.project.lowercase() }, { envSort(it.environment) }, { it.environment }))

@Composable
fun IconTile(icon: ImageVector, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.55f), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** A small label in a pill, for what a project has linked. */
@Composable
fun Tag(text: String, warning: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(10.dp), color = if (warning) c.errorContainer else c.surfaceVariant) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (warning) c.onErrorContainer else c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

@Composable
internal fun DotenvCard(state: AppState, project: String, files: List<EnvFile>) {
    val keys = files.sumOf { it.entries.size }
    ItemCard(
        Tint.ENV, project,
        "${files.firstOrNull()?.envFormat?.label ?: ".env"} · ${files.size} ${if (files.size == 1) "environment" else "environments"} · $keys ${if (keys == 1) "value" else "values"}",
        tile = { ItemIcon(state, files.firstOrNull { it.iconId.isNotEmpty() }?.iconId ?: "", project, 48.dp, files.firstOrNull()?.symbol() ?: Service.ENV.icon(), Tint.ENV) },
        below = { ChipRow { files.forEach { f -> Chip(f.environment, Tint.ENV, onClick = { state.push(Screen.EnvView(f.id)) }) } } },
        onClick = { state.push(Screen.EnvView(files.first().id)) },
    )
}

@Composable
fun SetCard(state: AppState, set: EnvFile) {
    val tint = set.serviceKind.tint
    ItemCard(
        tint, set.placeTitle(),
        listOf(set.project, set.countLine()).filter { it.isNotBlank() }.joinToString(" · "),
        tile = { ItemIcon(state, set.iconId, set.project, 48.dp, set.symbol(), tint) },
        onClick = { state.push(Screen.EnvView(set.id)) },
    )
}

@Composable
fun KeystoreCard(state: AppState, ks: KeystoreItem, now: Long) {
    val expiry = ks.expiryLine(now)
    val bad = expiry != null && expiry.second != Expiry.OK
    ItemCard(
        Tint.KEYSTORE, ks.name,
        listOfNotNull(ks.summary(), expiry?.first?.takeIf { !bad }).joinToString(" · "),
        tile = { ItemIcon(state, ks.iconId, ks.name, 48.dp, ks.symbol(), Tint.KEYSTORE) },
        below = if (bad) ({ Chip(expiry!!.first, Tint.DANGER) }) else null,
        onClick = { state.push(Screen.KeystoreView(ks.id)) },
    )
}

/**
 * What can be added on the Dev tab, to a project, or to one of its repos, each in its own colour.
 * Every kind is offered under a repo too; whatever is made is placed there.
 */
internal fun addTiles(state: AppState, projectId: String, close: (() -> Unit) -> Unit, repo: String = ""): List<GridTile> {
    fun go(screen: Screen) = close { state.push(screen) }
    fun set(kind: Service) = close { startSet(state, kind, projectId, repo) }
    return listOfNotNull(
        GridTile(Icons.Rounded.Folder, Tint.PROJECT, "Project", "Repos and their secrets") { go(Screen.ProjectEdit(null)) }.takeIf { projectId.isEmpty() },
        GridTile(Service.GITHUB.icon(), Service.GITHUB.tint, "GitHub Actions", "Secrets and variables") { set(Service.GITHUB) },
        GridTile(Service.VERCEL.icon(), Service.VERCEL.tint, "Vercel", "Production and preview env vars") { set(Service.VERCEL) },
        GridTile(Service.ENV.icon(), Service.ENV.tint, ".env file", "Or local.properties, .xcconfig, JSON") { set(Service.ENV) },
        GridTile(Service.FIREBASE.icon(), Service.FIREBASE.tint, "Firebase", "Web, Android and iOS apps") { set(Service.FIREBASE) },
        GridTile(Service.WINDOWS.icon(), Service.WINDOWS.tint, "Windows app", "Store IDs and client secret") { set(Service.WINDOWS) },
        GridTile(Service.NETLIFY.icon(), Service.NETLIFY.tint, "Netlify", "A site's env vars") { set(Service.NETLIFY) },
        GridTile(Service.CLOUDFLARE.icon(), Service.CLOUDFLARE.tint, "Cloudflare", "Pages and Workers values") { set(Service.CLOUDFLARE) },
        GridTile(Service.SUPABASE.icon(), Service.SUPABASE.tint, "Supabase", "Keys and the database password") { set(Service.SUPABASE) },
        GridTile(Service.NEON.icon(), Service.NEON.tint, "Neon", "A branch's connection") { set(Service.NEON) },
        GridTile(Service.AWS.icon(), Service.AWS.tint, "AWS", "Secrets, parameters and settings") { set(Service.AWS) },
        GridTile(Service.OTHER.icon(), Service.OTHER.tint, "Other service", "Render, Railway, Fly…") { set(Service.OTHER) },
        GridTile(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Signing file", "Keystore, .p12, .pfx, .p8, profile") { go(Screen.KeystoreAdd(projectId, repo)) },
        GridTile(Icons.Rounded.VpnKey, Tint.API, "API key", "OpenAI, Stripe, Maps…") { go(Screen.ApiKeyEdit(null, projectId, repo = repo)) },
        GridTile(Icons.Rounded.Token, Tint.API, "Token", "GitHub, npm, Vercel, Expo…") { go(Screen.ApiKeyEdit(null, projectId, "token", repo)) },
    )
}

/** The page a service's own values are read from, for the ones the app signs in to and keeps copies of. */
internal fun Service.connection(): Screen? = when (this) {
    Service.NETLIFY -> Screen.Netlify
    Service.AWS -> Screen.Aws
    Service.CLOUDFLARE -> Screen.Cloudflare
    Service.SUPABASE -> Screen.Supabase
    Service.NEON -> Screen.Neon
    else -> null
}

private fun AppState.signedInTo(s: Service): Boolean = when (s) {
    Service.NETLIFY -> netlify
    Service.AWS -> aws
    Service.CLOUDFLARE -> cloudflare
    Service.SUPABASE -> supabase
    Service.NEON -> neon
    else -> null
}?.state?.value is com.arkhins.akashic.sync.KeyState.SignedIn

/** Saved sets of [kind] that sit in no project yet, grouped as the places they configure. */
internal fun looseOf(sets: List<EnvFile>, projects: List<ProjectItem>, kind: Service): List<com.arkhins.akashic.dev.HostingNode> {
    val ids = projects.map { it.id }.toSet()
    return ProjectTrees.hostingOf(sets.filter { it.serviceKind == kind && it.projectId !in ids })
}

/**
 * Starts adding [kind] to a project. When there is more than one way in (the service's account
 * to pick from, a saved one that isn't in a project yet) a pull-up asks which; else the editor opens.
 */
internal fun startSet(state: AppState, kind: Service, projectId: String, repo: String) {
    val ask = projectId.isNotEmpty() && kind != Service.ENV && kind != Service.GITHUB &&
        (kind.connection() != null || looseOf(state.vault.envFiles.value, state.vault.projects.value, kind).isNotEmpty())
    if (ask) state.attaching = Attach(kind.id, projectId, repo) else state.push(Screen.EnvEdit(null, kind.id, projectId, repo))
}

/** How a service comes into a project: picked from its account, linked from what's already saved, or typed in. */
@Composable
fun AttachSheet(state: AppState, ask: Attach, onDismiss: () -> Unit) {
    val kind = Service.of(ask.service)
    val projects by state.vault.projects.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val p = projects.firstOrNull { it.id == ask.projectId }
    val loose = remember(envs, projects, kind) { looseOf(envs, projects, kind) }
    val page = kind.connection()
    val signedIn = state.signedInTo(kind)
    val into = p?.name ?: "the project"
    KitSheet("Add ${kind.label}", kind.tint, kind.icon(), onDismiss) { close ->
        Group {
            if (page != null) row {
                if (signedIn) LinkRow(Icons.Rounded.CloudDownload, kind.tint, "Pick from ${kind.label}", "Open one there and save it. $into is offered first") { close { state.push(page) } }
                else LinkRow(Icons.Rounded.CloudDownload, kind.tint, "Connect ${kind.label}", "Sign in once, then pick what to save in $into") { close { state.push(page) } }
            }
            loose.forEach { node ->
                row {
                    LinkRow(
                        Icons.Rounded.Link, Tint.PROJECT, node.name.ifBlank { node.label },
                        listOf(node.label.takeIf { kind == Service.OTHER }.orEmpty(), node.sets.map { it.childLabel() }.take(3).joinToString(", "), "saved, not in a project").filter { it.isNotBlank() }.joinToString(" · "),
                        value = "Link",
                    ) {
                        close {
                            node.sets.forEach { s -> state.vault.saveEnv(s.copy(projectId = ask.projectId, repo = ask.repo, app = state.appFor(ask.projectId, ask.repo))) }
                            state.say(state.appScope, "Linked ${node.name.ifBlank { node.label }} to $into")
                        }
                    }
                }
            }
            row { LinkRow(Icons.Rounded.Edit, Tint.NEUTRAL, "Type it in", "Paste or type the values yourself") { close { state.push(Screen.EnvEdit(null, kind.id, ask.projectId, ask.repo)) } } }
        }
    }
}

/** The "Add" sheet. With a [projectId] (and [repo]) everything made from it is placed there. */
@Composable
fun AddDevSheet(state: AppState, projectId: String, repo: String = "", onDismiss: () -> Unit) {
    KitSheet(when { repo.isNotEmpty() -> "Add to ${repo.substringAfter('/')}"; projectId.isEmpty() -> "Add to Dev"; else -> "Add to this project" }, Tint.PROJECT, Icons.Rounded.Add, onDismiss) { close ->
        TileGrid(addTiles(state, projectId, close, repo))
    }
}

// ---- one set ----

@Composable
fun EnvViewScreen(state: AppState, id: String) {
    val envs by state.vault.envFiles.collectAsState()
    val set = envs.firstOrNull { it.id == id }
    if (set == null) { LaunchedEffect(Unit) { state.popIf(Screen.EnvView(id)) }; return }
    val service = set.serviceKind
    val tint = service.tint
    var confirmDelete by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf("production") }
    var prefix by remember { mutableStateOf("NEXT_PUBLIC_FIREBASE_") }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    val secrets = set.entries.filter { it.secret }
    val plain = set.entries.filter { !it.secret }
    /** Values that another environment of the same file, repo or project holds with the same value, and the tag that says so. */
    val sharedTags = remember(set, envs) { SetPlaces.sharedTags(set, envs) }
    /** The same value elsewhere in the vault, under this name or another: GitHub, Vercel, a keystore, an API key. */
    val links = rememberLinks(state)
    val linked = remember(set, links) { com.arkhins.akashic.dev.ValueLinks.forSet(set, links) }
    /** The other environments of this place that hold a value just the same. */
    val sharedIn = remember(set, envs) { SetPlaces.shared(set, envs) }

    /** The value being added or changed in the sheet, if it's open. */
    var sheet by remember(id) { mutableStateOf<EntrySheetFor?>(null) }
    /** A keystore secret just changed to another file: its name and the sets it's in, to update the values beside it. */
    /** The paste sheet is open, for secrets (true) or plain values (false). */
    /** The value whose sheet is open: show, copy, edit. */
    var viewing by remember(id) { mutableStateOf<EnvEntry?>(null) }
    var pasting by remember(id) { mutableStateOf<Boolean?>(null) }
    var pasteText by remember(id) { mutableStateOf("") }
    var keystoreChanged by remember(id) { mutableStateOf<Pair<String, List<String>>?>(null) }
    /** The copy sheet is open (GitHub sets). */
    var copying by remember(id) { mutableStateOf(false) }

    /** A long set gets a search field, and its names grouped by how they start (AWS_, SES_). */
    val long = set.entries.size > LONG_SET
    var find by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf("") }
    val opened = remember(id) { mutableStateMapOf<String, Boolean>() }

    /** A group of values; with [add] set, its title carries a plus and a paste button for a secret (true) or a plain value (false). */
    @Composable
    fun Entries(title: String, all: List<EnvEntry>, showTargets: Boolean = false, add: Boolean? = null, tags: Map<String, String> = sharedTags) {
        if (all.isEmpty() && add == null) return
        val list = if (find.isBlank()) all else all.filter { it.key.contains(find.trim(), true) }
        if (list.isEmpty() && all.isNotEmpty() && add == null) return
        Section(title) {
            if (add != null) {
                SectionAction(Icons.Rounded.ContentPaste, "Paste several", tint) { pasting = add }
                SectionAction(Icons.Rounded.Add, addLabel(service, add), tint) { sheet = EntrySheetFor(null, add) }
            }
        }
        // An empty list says so in one quiet line rather than leaving a heading over nothing.
        if (list.isEmpty()) { QuietLine(if (find.isNotBlank()) "No name matches" else "None yet"); return }
        Group {
            @Composable
            fun One(e: EnvEntry) {
                // How many other places hold this value: other environments of this place, or anywhere in the vault.
                val also = maxOf(linked[e.key]?.others(set.id, e.key)?.size ?: 0, if (e.key in tags) sharedIn[e.key]?.size ?: 0 else 0)
                EntryRow(e, showTargets, tint, onOpen = { viewing = e }, also = also) { copy(e.key, e.value) }
            }
            // This environment's own values first; the ones shared with another sit at the bottom.
            val ordered = SetPlaces.sharedLast(list, tags.keys)
            val groups = if (long && find.isBlank()) prefixGroups(ordered) else emptyMap()
            // A group sits where its first name falls, so the list keeps its order.
            val groupOf = groups.flatMap { (prefix, members) -> members.map { it.key to prefix } }.toMap()
            val drawn = HashSet<String>()
            ordered.forEach { e ->
                val prefix = groupOf[e.key]
                if (prefix == null) row { One(e) }
                else if (drawn.add(prefix)) {
                    val members = groups.getValue(prefix)
                    val open = opened[prefix] == true
                    row { PrefixHeader(prefix, members, open, tint) { opened[prefix] = !open } }
                    if (open) members.forEach { m -> row { One(m) } }
                }
            }
        }
    }

    Page {
        TopBar({ state.pop() }) {
            if (service == Service.GITHUB) ToolbarAction(Icons.Rounded.ContentCopy, "Copy") { copying = true }
            ToolbarAction(Icons.Rounded.Edit, "Edit") { state.push(Screen.EnvEdit(id, set.kind)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete", danger = true) { confirmDelete = true }
        }
        DetailHeader(
            // The repo or project first, then the service; the big line is which part of it this is.
            if (set.scopeName().isBlank()) set.serviceLabel else set.fullName(),
            if (service == Service.GITHUB) SetPlaces.label(service, set.environment) else set.scopeName().ifBlank { set.project.ifBlank { set.serviceLabel } },
            set.countLine(),
            tint,
        ) { HeaderTile(state, set.iconId, set.project, tint, set.osIcon() ?: set.symbol()) }
        // A long set can be searched by name; the lists below show only what matches.
        if (long) SearchBox(find, "Search ${set.entries.size} names", { find = it })
        if (service == Service.VERCEL) {
            val goneAll by state.vercel.gone.collectAsState()
            goneAll.firstOrNull { g -> goneSets(g, listOf(set)).isNotEmpty() }?.let { g ->
                com.arkhins.akashic.ui.components.SoftNote("${g.name} was deleted on Vercel. These values are your copy; nothing syncs with it now.", Tint.DANGER, androidx.compose.material.icons.Icons.Rounded.DeleteOutline)
            }
        }
        SavedCopyNote(state, set)
        // Empty names here that the vault holds a value for, and empty names elsewhere that this set fills.
        VaultFillCard(state, listOf(set), tint)
        // Values a .env file holds that the hosting of the same app doesn't: add them there, or keep them for this computer.
        OnlyHereCard(state, set, skip = remember(envs) { goneSetIds(state.vercel.gone.value, envs) })
        // A GitHub set's repo is its name, so moving it to a repo renames it to that repo.
        PlaceRow(state, placeOf(state, set), { ProjectTrees.repoFor(it, "", set.serviceKind) }, set.id) { pl ->
            state.vault.saveEnv(
                if (set.serviceKind == Service.GITHUB) set.copy(projectId = pl.projectId, project = pl.repo.ifEmpty { set.project }, app = "")
                else set.copy(projectId = pl.projectId, repo = pl.repo, app = "")
            )
        }
        if (service == Service.GITHUB || service == Service.VERCEL && !SetPlaces.isMixedVercel(set)) PlaceSwitcher(state, set, envs, tint)

        when (service) {
            Service.ENV -> {
                val siblings = SetPlaces.siblings(set, envs)
                    .sortedWith(compareBy({ envSort(it.environment) }, { it.environment }))
                if (siblings.size > 1) {
                    Section("Environment")
                    ChipRow(FormPadding) {
                        siblings.forEach { s ->
                            Chip(s.environment, tint, selected = s.id == id, onClick = { if (s.id != id) { state.pop(); state.push(Screen.EnvView(s.id)) } })
                        }
                    }
                }
                KeystoreSecretSection(state, set)
                GoogleServicesSection(state, set)
                Entries("Keys", set.entries, add = true)
                Section("Copy")
                // Written the way its own kind of file is: .env lines, Gradle properties, an Xcode config or JSON.
                val format = set.envFormat
                val fileName = EnvFormats.fileName(set)
                QuickActions(tint, listOf(
                    QuickAction(
                        Icons.Rounded.ContentCopy, "Copy ${format.label}",
                        when (format) {
                            EnvFormat.DOTENV -> "All ${set.entries.size} values as NAME=value lines"
                            EnvFormat.PROPERTIES -> "All ${set.entries.size} as key=value lines, the way Gradle reads them"
                            EnvFormat.XCCONFIG -> "All ${set.entries.size} as KEY = value lines for Xcode"
                            EnvFormat.JSON -> "All ${set.entries.size} values as one JSON object"
                        },
                        Icons.Rounded.ContentCopy,
                    ) { copy(format.label, EnvFormats.write(format, set.entries)) },
                    QuickAction(Icons.Rounded.Save, "Save file", "$fileName, to this device", Icons.Rounded.Download) {
                        state.platform.saveTextFile(fileName, EnvFormats.write(format, set.entries)) { ok -> if (ok) state.say(scope, "File saved") }
                    },
                ))
            }
            Service.GITHUB -> {
                // Copying lives in the top bar; the page shows how it stands with GitHub.
                GitHubSetActions(state, set, onKeystoreChanged = { k -> keystoreChanged = k to listOf(set.id) })
                KeystoreSecretSection(state, set)
                GoogleServicesSection(state, set)
                // Named as GitHub names them: repository secrets, environment variables.
                val level = if (set.environment == GITHUB_REPO_SCOPE || set.environment.isBlank()) "Repository" else "Environment"
                Entries("$level secrets", secrets, add = true)
                Entries("$level variables", plain, add = false)
            }
            Service.VERCEL -> if (SetPlaces.isMixedVercel(set)) {
                // An older set with every environment in one: offer to split it, and meanwhile show it per environment.
                Section("Mixed config")
                SoftNote("Production, Preview and Development are mixed in this config.", Tint.API, Icons.Rounded.Info)
                Spacer(Modifier.height(8.dp))
                QuickActions(tint, listOf(
                    QuickAction(Icons.Rounded.CallSplit, "Split", SetPlaces.splitVercel(set).joinToString(", ") { "${SetPlaces.label(service, it.environment)} (${it.entries.count { e -> e.secret }})" }, Icons.Rounded.ChevronRight) {
                        val siblings = SetPlaces.siblings(set, envs).filter { it.id != set.id }
                        val made = SetPlaces.splitVercel(set).map { part ->
                            val there = siblings.firstOrNull { it.environment == part.environment }
                            if (there == null) state.vault.saveEnv(part)
                            else state.vault.saveEnv(there.copy(entries = part.entries.fold(there.entries) { acc, e -> if (acc.any { it.key == e.key }) acc else acc + e }))
                        }
                        state.vault.delete(set.id)
                        state.pop()
                        made.firstOrNull()?.let { state.push(Screen.EnvView(it.id)) }
                        state.say(scope, "Split into ${made.size} environments")
                    },
                ))
                Section("Show")
                ChipRow(FormPadding) {
                    VERCEL_TARGETS.forEach { t -> Chip(t.replaceFirstChar { it.uppercase() }, tint, selected = target == t, onClick = { target = t }) }
                }
                Spacer(Modifier.height(8.dp))
                QuickActions(tint, listOf(
                    QuickAction(Icons.Rounded.ContentCopy, "Copy .env", "The $target values as NAME=value lines", Icons.Rounded.ContentCopy) { copy(".env", vercelDotenv(set, target)) },
                    QuickAction(Icons.Rounded.Terminal, "CLI commands", "vercel env add for each variable and environment", Icons.Rounded.ContentCopy) { copy("vercel commands", vercelCommands(set)) },
                ))
                val shown = secrets.filter { it.targets.isEmpty() || target in it.targets }
                if (shown.isEmpty()) SoftNote("Nothing set for $target.", Tint.NEUTRAL)
                Entries("${target.replaceFirstChar { it.uppercase() }} variables", shown, showTargets = true)
                Entries("Project settings", plain, tags = emptyMap())
            } else {
                val place = SetPlaces.label(service, set.environment)
                VercelSetSync(state, set, onKeystoreChanged = { k -> keystoreChanged = k to listOf(set.id) })
                Entries("$place variables", secrets, add = true)
                // Project settings are the same in every environment by nature, so they carry no tag.
                Entries("Project settings", plain, add = if (plain.isEmpty()) null else false, tags = emptyMap())
                Section("Copy")
                QuickActions(tint, listOf(
                    QuickAction(Icons.Rounded.ContentCopy, "Copy .env", "The $place values as NAME=value lines, like vercel env pull", Icons.Rounded.ContentCopy) { copy(".env", vercelDotenv(set, vercelTarget(set.environment))) },
                    QuickAction(Icons.Rounded.Terminal, "CLI commands", "vercel env add for each one, in $place", Icons.Rounded.ContentCopy) { copy("vercel commands", vercelCommands(set)) },
                ))
            }
            Service.FIREBASE -> {
                // The project at a glance. The project number is the same number as messagingSenderId
                // (project_number in google-services.json); Google Cloud and some APIs ask for it.
                fun v(k: String) = plain.firstOrNull { it.key == k }?.value?.takeIf { it.isNotBlank() }
                val apps = FirebaseConfig.androidApps(plain)
                val bundle = v("bundleId")
                val facts = listOfNotNull(
                    v("projectId")?.let { "Project ID" to it },
                    v("messagingSenderId")?.let { "Project number" to it },
                    v("storageBucket")?.let { "Storage bucket" to it },
                    v("authDomain")?.let { "Auth domain" to it },
                    if (apps.isEmpty() && bundle == null) v("appId")?.let { "App ID" to it } else null,
                )
                // The file Firebase hands out for the app, to put back in the app's code: the one that
                // was opened, or for an iOS app typed in by hand, one made from its values.
                val kept = set.source.takeIf { it.isNotBlank() && (FirebaseConfig.isInfoPlist(it) || FirebaseConfig.isGoogleServices(it)) }
                // An Android set whose file wasn't kept gets one made from its values too.
                val made = remember(set.source, plain) { if (kept != null) null else if (set.environment == "ios" || bundle != null) FirebaseConfig.infoPlist(plain) else FirebaseConfig.googleServices(plain) }
                (kept ?: made)?.let { body ->
                    val fileName = FirebaseConfig.sourceName(body)
                    Section("Config file")
                    QuickActions(tint, listOf(
                        QuickAction(Icons.Rounded.Save, "Save file", if (kept != null) "$fileName, as Firebase gave it" else if (fileName.endsWith(".json")) "$fileName, made from these values, without OAuth clients" else "$fileName, made from these values", Icons.Rounded.Download) {
                            state.platform.saveTextFile(fileName, body) { ok -> if (ok) state.say(scope, "$fileName saved") }
                        },
                        QuickAction(Icons.Rounded.Code, "Copy file", "The file's contents, ready to paste", Icons.Rounded.ContentCopy) { copy(fileName, body) },
                        QuickAction(Icons.Rounded.ContentCopy, "Copy base64", "The file as one line, for a CI secret", Icons.Rounded.ContentCopy) { copy("Base64", FirebaseConfig.base64(body)) },
                    ))
                }
                if (facts.isNotEmpty()) {
                    Section("Project")
                    Group { facts.forEach { (label, value) -> row { FieldRow(label, value) { copy(label, value) } } } }
                }
                if (apps.isNotEmpty()) {
                    Section(if (apps.size == 1) "Android app" else "Android apps · ${apps.size}")
                    Group {
                        apps.forEach { (pkg, appId) ->
                            row { AppRow(state, set, pkg, tint) }
                            row { FieldRow("App ID", appId, mono = true) { copy("App ID", appId) } }
                        }
                    }
                }
                if (bundle != null) {
                    Section("iOS app")
                    Group {
                        row { FieldRow("Bundle ID", bundle, mono = true) { copy("Bundle ID", bundle) } }
                        v("appId")?.let { appId -> row { FieldRow("App ID", appId, mono = true) { copy("App ID", appId) } } }
                    }
                }
                // The web SDK's config and .env lines are for web and cross-platform apps, not a native iOS app.
                if (plain.isNotEmpty() && set.environment != "ios") {
                    Section("Copy")
                    QuickActions(tint, listOf(
                        QuickAction(Icons.Rounded.Code, "JS config", "The firebaseConfig object for the web SDK", Icons.Rounded.ContentCopy) { copy("firebaseConfig", firebaseConfigJs(set)) },
                        QuickAction(Icons.Rounded.ContentCopy, "Copy .env", "Each setting as a line starting with $prefix", Icons.Rounded.ContentCopy) { copy(".env", firebaseDotenv(set, prefix)) },
                    ))
                    Spacer(Modifier.height(6.dp))
                    ChipRow(FormPadding) {
                        listOf("NEXT_PUBLIC_FIREBASE_", "VITE_FIREBASE_", "FIREBASE_").forEach { p ->
                            Chip(p.removeSuffix("_"), tint, selected = prefix == p, onClick = { prefix = p })
                        }
                    }
                    Text(
                        "The .env names start with $prefix", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = FormPadding.padding(top = 6.dp).sinkAway(),
                    )
                }
                Entries("Config", plain, add = false)
                // Service account keys, as JSON or base64: save the key file or copy it for CI.
                val accounts = remember(secrets) {
                    secrets.mapNotNull { e -> Inspect.value(e.value)?.takeIf { it.kind == "Service account key" }?.let { e to it } }
                }
                accounts.forEach { (e, ins) ->
                    val json = ins.decodedText ?: e.value
                    val project = ins.details.firstOrNull { it.first == "Project" }?.second ?: set.project
                    // Saved under the name it is kept by when that is a file's name, as a pasted key is.
                    val keyFile = e.key.takeIf { it.endsWith(".json", true) } ?: "$project-service-account.json"
                    Section(if (accounts.size == 1) "Service account" else "Service account · ${e.key}")
                    Group {
                        row {
                            LinkRow(
                                Brands.GoogleCloud, tint,
                                ins.details.firstOrNull { it.first == "Account" }?.second ?: "Service account key",
                                "Project $project" + if (ins.base64) " · saved as base64" else " · saved as JSON",
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    QuickActions(tint, listOf(
                        QuickAction(Icons.Rounded.Save, "Save file", "$keyFile on this device", Icons.Rounded.Download) {
                            state.platform.saveTextFile(keyFile, json) { ok -> if (ok) state.say(scope, "Key file saved") }
                        },
                        QuickAction(Icons.Rounded.Code, "Copy JSON", "The key file's contents, ready to paste", Icons.Rounded.ContentCopy) { copy("Service account JSON", json) },
                        QuickAction(Icons.Rounded.ContentCopy, "Copy base64", "The key file as one line, for a CI secret", Icons.Rounded.ContentCopy) { copy("Base64", ins.asBase64 ?: e.value.filterNot { it.isWhitespace() }) },
                    ))
                }
                // The service account and server secrets belong to the whole Firebase project, not to one of
                // its apps: only the project's Server set asks for them. An app's page says nothing about them.
                val isServer = set.environment == "admin"
                if (isServer && accounts.isEmpty()) {
                    Section("Service account")
                    Box(FormPadding.padding(bottom = 8.dp)) { SoftNote("To check: this Firebase project has no service account key yet", Tint.DANGER, Icons.Rounded.ErrorOutline) }
                    QuickActions(tint, listOf(
                        QuickAction(Icons.Rounded.ContentPaste, "Paste the service account JSON", "The Admin SDK key file from Firebase, as JSON or base64. One key for the whole project", Icons.Rounded.ChevronRight) { pasting = true },
                    ))
                }
                // An app's page lists server secrets only when it already holds some, so nothing saved is hidden.
                if (isServer || secrets.isNotEmpty()) Entries("Server secrets", secrets, add = true)
                // The whole file, key by key: the one Firebase gave, or the one made from these values.
                val shownFile = kept ?: made ?: set.source.takeIf { it.isNotBlank() }
                val sourceJson = remember(shownFile) {
                    shownFile?.let { src ->
                        // A property list is shown the same way: every key of the file with its value.
                        if (FirebaseConfig.isInfoPlist(src)) kotlinx.serialization.json.JsonObject(FirebaseConfig.plistValues(src).mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) })
                        else runCatching { kotlinx.serialization.json.Json.parseToJsonElement(src) }.getOrNull()
                    }
                }
                sourceJson?.let { AllDetails(it, tint, FirebaseConfig.sourceName(shownFile.orEmpty()) + if (kept == null && made != null) " · made here" else "") { l, v -> copy(l, v) } }
            }
            else -> {
                DatabaseSetLink(state, set)
                Section("Copy")
                QuickActions(tint, listOf(QuickAction(Icons.Rounded.ContentCopy, "Copy .env", "All ${set.entries.size} values as NAME=value lines", Icons.Rounded.ContentCopy) { copy(".env", EnvParser.format(set.entries)) }))
                Entries(service.secretsLabel, secrets, add = true)
                Entries(service.plainLabel ?: "Settings", plain, add = false)
            }
        }
    }

    viewing?.let { v ->
        // The value as it is now, so a choice made in the sheet shows at once.
        val e = set.entries.firstOrNull { it.key == v.key && it.secret == v.secret } ?: v
        // This key across its app's places, for the ones that lack it.
        val mapped = remember(e.key, set, envs) {
            val sets = if (set.projectId.isBlank()) listOf(set) else envs.filter { it.projectId == set.projectId }
            val rows = state.vault.projects.value.firstOrNull { it.id == set.projectId }?.let { KeyMap.forProject(it, sets) } ?: KeyMap.build(sets)
            rows.firstOrNull { r -> r.key.equals(e.key, true) && r.places.any { it.setId == set.id } }?.let { r ->
                val grid = KeyMap.grid(rows.filter { it.where == r.where }, sets)
                if (grid.columns.any { grid.cell(r, it).state in LACKING }) Triple(r, grid, sets) else null
            }
        }
        ValueSheet(
            e, tint, onCopyText = { l, v -> copy(l, v) }, onCopy = { copy(e.key, e.value) },
            onEdit = if (SetPlaces.isMixedVercel(set)) null else ({ sheet = EntrySheetFor(e, e.secret) }),
            tag = if (service == Service.VERCEL && !e.secret) null else sharedTags[e.key],
            elsewhere = linked[e.key]?.others(set.id, e.key).orEmpty(), fromProject = set.projectId,
            projectName = { pid -> state.vault.projects.value.firstOrNull { it.id == pid }?.name.orEmpty() },
            onOpenPlace = { p -> viewing = null; state.openPlace(p.kind, p.itemId) },
            onGoes = if (service != Service.ENV) null else ({ where ->
                state.vault.envFiles.value.firstOrNull { it.id == set.id }?.let { state.vault.saveEnv(com.arkhins.akashic.dev.OnlyHere.goesTo(it, setOf(e.key), where)) }
            }),
            vercel = set.projectId.isNotBlank() && envs.any { it.projectId == set.projectId && it.serviceKind == Service.VERCEL },
            lacking = if (mapped == null) null else ({ close ->
                    val (r, grid, sets) = mapped
                    KeyPlaces(r, grid, sets, only = LACKING, onNeed = { col, needed ->
                        // "Not needed here" is kept on the place itself, as the value map keeps it.
                        state.vault.envFiles.value.firstOrNull { it.id == col.setId }?.let { s ->
                            val rest = s.notNeeded.filterNot { it.equals(r.key, true) }
                            state.vault.saveEnv(s.copy(notNeeded = if (needed) rest else rest + r.key))
                        }
                    }) { id -> close { viewing = null; state.push(Screen.EnvView(id)) } }
            }),
            onPlain = if (service != Service.ENV) null else ({ plain ->
                state.vault.envFiles.value.firstOrNull { it.id == set.id }?.let { f -> state.vault.saveEnv(f.copy(entries = f.entries.map { if (it.key == e.key) it.copy(plain = plain) else it })) }
            }),
        ) { viewing = null }
    }
    if (copying) {
        KitSheet("Copy", tint, Icons.Rounded.ContentCopy, { copying = false }) { close ->
            QuickActions(tint, listOf(
                QuickAction(Icons.Rounded.Terminal, "gh commands", "To paste in a terminal: sets each one ${scopeText(set)}") { close { copy("gh commands", githubCommands(set)) } },
                QuickAction(Icons.Rounded.Description, ".env lines", "Every value as NAME=value") { close { copy(".env", EnvParser.format(set.entries)) } },
            ), inset = false)
        }
    }
    sheet?.let { f -> EntrySheet(state, set, envs, f.entry, f.secret, onKeystoreChanged = { k, ids -> keystoreChanged = k to ids }, onPasteMany = { t -> pasteText = t; pasting = f.secret }) { sheet = null } }
    pasting?.let { sec -> PasteSheet(state, set, envs, sec, onKeystoreChanged = { k, ids -> keystoreChanged = k to ids }, initialText = pasteText) { pasting = null; pasteText = "" } }
    keystoreChanged?.let { (k, ids) -> KeystoreFollowUp(state, ids, k) { keystoreChanged = null } }

    if (confirmDelete) {
        ConfirmDelete("Delete ${listOf(set.project, set.placeTitle()).filter { it.isNotBlank() }.distinct().joinToString(" · ")}?", "All ${set.entries.size} values are removed from the vault. ${set.serviceLabel} itself isn't changed.", onCancel = { confirmDelete = false }) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${set.placeTitle()}")
        }
    }
}

/** Which value the entry sheet is for: [entry] to change, or null to add a secret ([secret]) or a plain value. */
private class EntrySheetFor(val entry: EnvEntry?, val secret: Boolean)

private fun addLabel(service: Service, secret: Boolean) = when (service) {
    Service.GITHUB -> if (secret) "Add secret" else "Add variable"
    Service.VERCEL -> if (secret) "Add variable" else "Add setting"
    Service.ENV -> "Add value"
    Service.FIREBASE -> if (secret) "Add secret" else "Add value"
    else -> if (secret) "Add secret" else "Add setting"
}

private fun scopeText(set: EnvFile) =
    if (set.environment.isBlank() || set.environment == GITHUB_REPO_SCOPE) "repo-wide on ${set.project}" else "in the ${set.environment} environment of ${set.project}"

/** A key and its value in a group. A secret stays as dots; a tap opens its sheet, and the one button copies. */
@Composable
internal fun EntryRow(e: EnvEntry, showTargets: Boolean, tint: Tint, onOpen: () -> Unit, also: Int = 0, onCopy: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val byDefault = shownByDefault(e.secret, e.plain, LocalValueView.current)
    // The eye shows a hidden value for a while; it goes back to dots on its own.
    var revealed by remember(e.key, e.value) { mutableStateOf(false) }
    LaunchedEffect(revealed) { if (revealed) { kotlinx.coroutines.delay(REVEAL_MS); revealed = false } }
    val shown = byDefault || revealed
    val inside = remember(e.value) { Inspect.value(e.value) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 4.dp)) {
            // The name, cut in the middle so its end still shows, then what there is to know about
            // the value as small marks; the value gets the whole width under them.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    com.arkhins.akashic.dev.Cut.middle(e.key, 34), style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                    color = tint.color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (e.gone) RowMark("Removed", Tint.DANGER)
                else if (e.secret && e.value.isEmpty()) RowMark("No value", Tint.API)
                if (inside != null) RowMark(inside.kind, Tint.NEUTRAL)
                if (e.local) RowMark("Local", Tint.NEUTRAL, Icons.Rounded.Computer, "Only for this computer")
                if (e.only == EnvEntry.GITHUB) RowMark("GitHub only", Tint.NEUTRAL, Brands.GitHub, "For GitHub Actions, not the hosting")
                if (e.only == EnvEntry.HOSTING) RowMark("Vercel only", Tint.NEUTRAL, Brands.Vercel, "For the hosting, not GitHub Actions")
                // The same value is kept in this many other places; its sheet lists them.
                if (also > 0) RowMark("$also more", tint, Icons.Rounded.Link, "Also in $also other ${if (also == 1) "place" else "places"}")
            }
            Spacer(Modifier.height(4.dp))
            when {
                e.value.isEmpty() -> Text("Empty", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                // Shown, a value of several lines (a key file, a certificate) gets numbered lines.
                shown && e.value.contains('\n') -> com.arkhins.akashic.ui.components.LinedText(
                    e.value, MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 17.sp), c.onSurface,
                    maxLines = if (revealed) 13 else 3,
                )
                else -> Text(
                    if (shown) e.value else "•".repeat(minOf(e.value.length, 12).coerceAtLeast(6)),
                    style = if (revealed) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyLarge,
                    color = c.onSurface, maxLines = if (revealed) 8 else if (shown) 2 else 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (showTargets) {
                Text(
                    e.targets.ifEmpty { VERCEL_TARGETS }.let { if (it.size == 3) "All environments" else it.joinToString(" · ") { t -> t.replaceFirstChar { ch -> ch.uppercase() } } },
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                )
            }
        }
        if (!byDefault && e.value.isNotEmpty()) EyeButton(revealed, e.key) { revealed = !revealed }
        IconButton(onCopy, enabled = e.value.isNotEmpty()) {
            Icon(Icons.Rounded.ContentCopy, "Copy ${e.key}", Modifier.size(22.dp), tint = if (e.value.isEmpty()) c.outlineVariant else tint.ink)
        }
    }
}

/** A small mark beside a value's name: what it is ("JWT"), a state ("No value"), or a link symbol with how many other places hold it. */
@Composable
private fun RowMark(text: String, tint: Tint, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, says: String? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(7.dp)).background(tint.soft).padding(horizontal = 6.dp, vertical = 2.dp)
            .then(if (says != null) Modifier.semantics { contentDescription = says } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(13.dp), tint = tint.ink); Spacer(Modifier.width(3.dp)) }
        Text(text, style = MaterialTheme.typography.labelSmall, color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
    }
}

/** One value up close: the whole value (hidden until shown), what it holds, and its actions as tiles. */
@Composable
internal fun ValueSheet(
    e: EnvEntry, tint: Tint, onCopyText: (String, String) -> Unit, onCopy: () -> Unit, onEdit: (() -> Unit)?, tag: String? = null,
    elsewhere: List<com.arkhins.akashic.dev.ValuePlace> = emptyList(), fromProject: String = "", onOpenPlace: (com.arkhins.akashic.dev.ValuePlace) -> Unit = {},
    /** A vault project's name by its id, to say when a place sits in another project. */
    projectName: (String) -> String = { "" },
    /** For a .env file's value: says where it goes, as [com.arkhins.akashic.dev.OnlyHere.goesTo] takes it. */
    onGoes: ((String) -> Unit)? = null,
    /** Whether the hosting is one of the places it can be said to go to alone. */
    vercel: Boolean = false,
    /** The places that lack this key, each with its "Not needed"; null when none does. Given the sheet's own way to close. */
    lacking: (@Composable (close: (() -> Unit) -> Unit) -> Unit)? = null,
    /** For a .env file's value: shows it without dots everywhere, or hides it again. */
    onPlain: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val byDefault = shownByDefault(e.secret, e.plain, LocalValueView.current)
    var shown by remember { mutableStateOf(byDefault) }
    val inside = remember(e.value) { Inspect.value(e.value) }
    val c = MaterialTheme.colorScheme
    KitSheet(e.key, tint, if (e.secret) Icons.Rounded.Lock else Icons.Rounded.Tune, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (e.comment.isNotEmpty()) Text(e.comment, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            if (tag != null) Chip(tag, tint, maxLines = 2)
            com.arkhins.akashic.ui.components.LinedText(
                when { e.value.isEmpty() -> "Empty"; shown -> e.value; else -> "•".repeat(minOf(e.value.length, 24).coerceAtLeast(6)) },
                MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                if (e.value.isEmpty()) c.onSurfaceVariant else c.onSurface,
                // A long value, like a whole JSON file, is shown in full and scrolls inside its own box.
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh)
                    .heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(14.dp),
            )
            if (inside != null) InspectionBlock(inside, tint, shown, onCopyText)
            if (elsewhere.isNotEmpty()) {
                // The same value in other places, with the name it has there.
                val renamed = elsewhere.count { !it.name.equals(e.key, true) }
                Text(
                    "ALSO IN ${elsewhere.size} ${if (elsewhere.size == 1) "PLACE" else "PLACES"}" + if (renamed > 0) " · $renamed UNDER ANOTHER NAME" else "",
                    style = MaterialTheme.typography.labelSmall, color = tint.ink,
                )
                val twice = com.arkhins.akashic.dev.ValueLinks.repeated(elsewhere)
                com.arkhins.akashic.ui.components.Group {
                    elsewhere.sortedWith(compareBy({ it.service?.ordinal ?: 99 }, { it.where })).forEach { p ->
                        row {
                            val (icon, t) = when (p.kind) {
                                // A Firebase app wears its platform: Android, Apple, </>.
                                com.arkhins.akashic.dev.PlaceKind.SET -> (p.service ?: Service.ENV).let { ((if (it == Service.FIREBASE) firebaseAppIcon(p.part) else null) ?: it.icon()) to it.tint }
                                com.arkhins.akashic.dev.PlaceKind.API_KEY -> Icons.Rounded.Key to Tint.API
                                com.arkhins.akashic.dev.PlaceKind.KEYSTORE -> Icons.Rounded.VerifiedUser to Tint.KEYSTORE
                            }
                            // The thing itself on top (the Firebase project, the repo, the key), then which part of it.
                            val inProject = if (p.projectId.isBlank() || p.projectId == fromProject) null
                                else projectName(p.projectId).takeIf { it.isNotBlank() && !it.equals(p.owner, true) }
                            com.arkhins.akashic.ui.components.LinkRow(
                                icon, t, p.owner.ifBlank { p.spot },
                                listOfNotNull(
                                    p.spot.takeIf { p.owner.isNotBlank() && it.isNotBlank() },
                                    inProject?.let { "in $it" },
                                    if (p.name.equals(e.key, true)) null else "named ${p.name}",
                                    if (p.where in twice) "saved twice · changed ${com.arkhins.akashic.keystore.formatDate(p.updatedAt)}" else null,
                                ).joinToString(" · ").ifEmpty { null },
                            ) { close { onOpenPlace(p) } }
                        }
                    }
                }
                if (twice.isNotEmpty()) Text(
                    "${twice.joinToString(", ")} is saved as two configs. Keep one: the Checkup page lists them.",
                    style = MaterialTheme.typography.bodySmall, color = Tint.DANGER.ink,
                )
            }
            if (lacking != null) {
                Text("NOT IN", style = MaterialTheme.typography.labelSmall, color = Tint.DANGER.ink)
                Column { lacking(close) }
            }
            if (onGoes != null) GoesToChoice(e, tint, vercel, onGoes)
            QuickActions(tint, listOfNotNull(
                if (!byDefault && e.value.isNotEmpty()) QuickAction(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show") { shown = !shown } else null,
                if (onPlain != null && e.value.isNotEmpty()) QuickAction(if (e.plain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (e.plain) "Hide always" else "Show always",
                    if (e.plain) "Back to dots on every page" else "A plain setting, like a region: no dots on any page") { close { onPlain(!e.plain) } } else null,
                if (e.value.isNotEmpty()) QuickAction(Icons.Rounded.ContentCopy, "Copy") { close { onCopy() } } else null,
                if (onEdit != null) QuickAction(Icons.Rounded.Edit, "Edit") { close { onEdit() } } else null,
            ), inset = false)
        }
    }
}

/** The states of a place that lacks a key: it should have it, or was said not to need it. */
private val LACKING = setOf(com.arkhins.akashic.dev.CellState.MISSING, com.arkhins.akashic.dev.CellState.NOT_NEEDED)

/**
 * Where a .env value goes: everywhere its stage is deployed, to GitHub Actions alone, to the
 * hosting alone, or nowhere but this computer. One answer, picked by a tap, with a line that
 * says what it changes.
 */
@Composable
internal fun GoesToChoice(e: EnvEntry, tint: Tint, vercel: Boolean, onPick: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val now = com.arkhins.akashic.dev.OnlyHere.goes(e)
    val options = listOfNotNull(
        Triple("", Icons.Rounded.Public, "All"),
        Triple(EnvEntry.GITHUB, Brands.GitHub, "GitHub"),
        if (vercel || now == EnvEntry.HOSTING) Triple(EnvEntry.HOSTING, Brands.Vercel, "Vercel") else null,
        Triple(com.arkhins.akashic.dev.OnlyHere.LOCAL, Icons.Rounded.Computer, "Local"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("GOES TO", style = MaterialTheme.typography.labelSmall, color = tint.ink)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, icon, label) ->
                val on = id == now
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.weight(1f).clip(shape).background(if (on) tint.soft else c.surfaceContainerHigh)
                        .then(if (on) Modifier.border(1.5.dp, tint.color.copy(alpha = 0.55f), shape) else Modifier)
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (!on) onPick(id) }
                        .semantics { contentDescription = if (on) "$label, chosen" else label }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, Modifier.size(22.dp), tint = if (on) tint.ink else c.onSurfaceVariant)
                    Spacer(Modifier.height(5.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) tint.ink else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Text(
            when (now) {
                EnvEntry.GITHUB -> "For GitHub Actions alone. It is never called missing on the hosting"
                EnvEntry.HOSTING -> "For Vercel alone. It is called missing there even when GitHub has it"
                com.arkhins.akashic.dev.OnlyHere.LOCAL -> "Only for this computer. Nothing asks where it goes"
                else -> "Everywhere this stage is deployed. It is called missing where it isn't"
            },
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
    }
}

// ---- editing a set ----

/** One text box of the editor and what its lines become. */
private class EditBox(val label: String, val secret: Boolean, val targets: List<String> = emptyList(), val hint: String, val template: List<String> = emptyList())

private fun boxesFor(s: Service): List<EditBox> = when (s) {
    Service.ENV -> listOf(EditBox(".env contents", true, hint = "Paste the file. Comments and quotes are fine"))
    Service.GITHUB -> listOf(
        EditBox("Secrets", true, hint = "KEY=value, one a line. Settings → Secrets and variables → Actions"),
        EditBox("Variables", false, hint = "The Variables tab: values that aren't secret"),
    )
    Service.VERCEL -> listOf(
        EditBox("All environments", true, VERCEL_TARGETS, "Variables with the same value in Production, Preview and Development"),
        EditBox("Production only", true, listOf("production"), "Values that differ per environment go in these three"),
        EditBox("Preview only", true, listOf("preview"), "KEY=value"),
        EditBox("Development only", true, listOf("development"), "KEY=value"),
        EditBox("Project settings", false, hint = "Project and team IDs, build settings", template = s.plainTemplate),
    )
    Service.FIREBASE -> listOf(
        EditBox("Config", false, hint = "Paste the firebaseConfig object from the Firebase console, or KEY=value", template = s.plainTemplate),
        EditBox("Server secrets", true, hint = "Paste a service account key file as it is, or KEY=value lines"),
    )
    Service.WINDOWS -> listOf(
        EditBox("Secrets", true, hint = "Client secret, certificate password", template = s.secretTemplate),
        EditBox("App identity", false, hint = "Package name, publisher, Store ID, tenant and client IDs", template = s.plainTemplate),
    )
    else -> listOf(
        EditBox(s.secretsLabel, true, hint = "KEY=value, one a line", template = s.secretTemplate),
        EditBox(s.plainLabel ?: "Settings", false, hint = "Values that aren't secret", template = s.plainTemplate),
    )
}

private fun sameTargets(a: List<String>, b: List<String>) = a.ifEmpty { VERCEL_TARGETS }.toSet() == b.ifEmpty { VERCEL_TARGETS }.toSet()

/** The text a box starts with when editing. */
private fun initialText(s: Service, box: EditBox, entries: List<EnvEntry>): String {
    val mine = entries.filter { e ->
        e.secret == box.secret && when {
            s != Service.VERCEL || !box.secret -> true
            box.targets.size == 3 -> sameTargets(e.targets, VERCEL_TARGETS)
            else -> !sameTargets(e.targets, VERCEL_TARGETS) && box.targets.single() in e.targets
        }
    }
    return if (mine.isEmpty()) "" else EnvParser.format(mine.map { it.copy(targets = emptyList()) })
}

private class Parsed(val entries: List<EnvEntry>, val skipped: List<Int>)

private fun parseBox(s: Service, box: EditBox, text: String): Parsed {
    val r = Pasted.read(s, box.secret, text)
    // The older Vercel boxes hold one group of environments each.
    return Parsed(r.entries.map { if (s == Service.VERCEL && it.secret) it.copy(targets = box.targets) else it }, r.skipped)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnvEditScreen(state: AppState, id: String?, kindId: String = "env", projectIdArg: String = "", repoArg: String = "", nameArg: String = "", serviceArg: String = "", environmentArg: String = "", formatArg: String = "", fileNameArg: String = "") {
    val all = state.vault.envFiles.value
    val projects by state.vault.projects.collectAsState()
    val existing = id?.let { i -> all.firstOrNull { it.id == i } }
    val service = existing?.serviceKind ?: Service.of(kindId)
    var projectId by remember { mutableStateOf(existing?.projectId ?: projectIdArg) }
    val linked = projects.firstOrNull { it.id == projectId }
    /** The repo of the linked project it sits under; GitHub sets name theirs in [name]. */
    var repo by remember {
        mutableStateOf(existing?.let { e -> linked?.let { ProjectTrees.repoOf(it, e) } ?: e.repo } ?: repoArg.ifEmpty { linked?.let { ProjectTrees.repoFor(it, "", service) } ?: "" })
    }
    /** What a .env file is called when nothing says otherwise: the app it goes in, or the project when it is for all of it. */
    fun envName(p: ProjectItem?, inRepo: String): String {
        val apps = p?.appList.orEmpty()
        val app = state.addingTo?.takeIf { it.projectId == p?.id && it.repo.equals(inRepo, true) }?.let { t -> apps.firstOrNull { it.id == t.appId } }
            ?: apps.firstOrNull { inRepo.isNotBlank() && it.repo.equals(inRepo, true) }
        return app?.name ?: inRepo.substringAfter('/').ifBlank { p?.name ?: "" }
    }
    var name by remember {
        mutableStateOf(existing?.project ?: nameArg.ifEmpty { null } ?: when (service) {
            Service.GITHUB -> repoArg.ifEmpty { linked?.allRepos?.firstOrNull() ?: "" }
            Service.ENV -> envName(linked, repo)
            Service.VERCEL, Service.WINDOWS, Service.NETLIFY, Service.CLOUDFLARE, Service.SUPABASE, Service.NEON -> linked?.name ?: ""
            else -> ""
        })
    }
    /** True while a .env file's name is still the one given by where it sits, so moving it renames it; typing a name keeps it. */
    var nameFollows by remember {
        mutableStateOf(service == Service.ENV && (if (existing == null) nameArg.isEmpty() else linked != null && (existing.project == linked.name || existing.project == envName(linked, repo))))
    }
    var serviceName by remember { mutableStateOf(existing?.service ?: serviceArg) }
    /** A Firebase app's own name, typed: shown in place of "Android app". */
    var label by remember { mutableStateOf(existing?.label ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    var environment by remember {
        mutableStateOf(existing?.environment ?: environmentArg.ifEmpty { null } ?: when (service) {
            Service.ENV -> "alpha"; Service.GITHUB -> GITHUB_REPO_SCOPE; Service.VERCEL -> "production"; Service.FIREBASE -> "web"; Service.OTHER -> "prod"; Service.NEON -> "main"; Service.CLOUDFLARE, Service.NETLIFY -> "production"; else -> ""
        })
    }
    /** For a .env set, the type of file it is, and the name of the file it was read from. */
    var format by remember { mutableStateOf(EnvFormat.of(existing?.format ?: formatArg)) }
    var fileName by remember { mutableStateOf(existing?.fileName ?: fileNameArg) }
    /** The type the last pasted text plainly was; the set takes it up when it had no values yet. */
    val guessed = remember { arrayOfNulls<EnvFormat>(1) }
    val boxes = remember(service) { boxesFor(service) }
    val texts = remember(service) { mutableStateListOf(*boxes.map { initialText(service, it, existing?.entries ?: emptyList()) }.toTypedArray()) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    // Every service is edited as name and value rows, except older Vercel sets that keep every
    // environment in one set: those stay on the text boxes so nothing is lost.
    val isEnv = service == Service.ENV
    val vercelRows = service == Service.VERCEL && environment.isNotBlank()
    val rowsMode = service != Service.VERCEL || vercelRows
    // A google-services.json read in whole, kept beside its values (it holds every app and OAuth client).
    var firebaseSource by remember { mutableStateOf<String?>(null) }
    fun parseFor(secret: Boolean): (String) -> List<EnvEntry> = { text ->
        val r = Pasted.read(service, secret, text)
        r.source?.let { firebaseSource = it }
        r.entries
    }
    /** A whole file pasted where a name or value goes. */
    fun wholeFor(secret: Boolean): (String) -> List<EnvEntry>? = { text ->
        Pasted.whole(service, secret, text)?.also { r -> r.source?.let { firebaseSource = it } }?.entries
    }
    val secretRows = remember(service) { mutableStateListOf(*keyValueRows(existing?.entries?.filter { isEnv || it.secret } ?: emptyList()).toTypedArray()) }
    val plainRows = remember(service) { mutableStateListOf(*keyValueRows(existing?.entries?.filter { !it.secret } ?: emptyList()).toTypedArray()) }
    /** What a paste or a file gave, each value to its own part: secrets to the secrets, plain values to the config. */
    fun addPasted(found: List<EnvEntry>) {
        val plain = if (service.plainLabel == null) emptyList() else found.filter { !it.secret }
        (found - plain.toSet()).takeIf { it.isNotEmpty() }?.let { secretRows.mergeEntries(it) }
        plain.takeIf { it.isNotEmpty() }?.let { plainRows.mergeEntries(it) }
        // A new Firebase set fills itself in from the file: the project, and that it's the Android app.
        if (service == Service.FIREBASE && existing == null) {
            if (name.isBlank()) found.firstOrNull { it.key == "projectId" }?.let { name = it.value }
            if (found.any { it.key == "packageName" } && environment == "web") environment = "android"
            if (found.any { it.key == "bundleId" } && environment == "web") environment = "ios"
        }
    }
    val parsed = boxes.mapIndexed { i, b -> parseBox(service, b, texts[i]) }
    val entries = if (isEnv) secretRows.toEntries(secret = true)
        else if (vercelRows) secretRows.toEntries(secret = true).map { it.copy(targets = listOf(vercelTarget(environment))) } + plainRows.toEntries(secret = false)
        else if (rowsMode) secretRows.toEntries(secret = true) + plainRows.toEntries(secret = false) else parsed.flatMap { it.entries }
    // Only a set with the same name and environment in the same project and repo is replaced.
    val clash = all.firstOrNull {
        it.id != existing?.id && SetPlaces.sameSet(
            it, linked?.let { p -> ProjectTrees.repoOf(p, it) } ?: it.repo, service, serviceName, name, environment, projectId, repo, label, format, fileName,
        )
    }
    // A set may start empty (a repo whose secrets come later), as a saved one can be emptied row by row.
    val repoNameOk = service != Service.GITHUB || Regex("""[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+""").matches(name.trim())
    val canSave = name.isNotBlank() && repoNameOk && (service.scopeLabel == null || environment.isNotBlank()) &&
        (service != Service.OTHER || serviceName.isNotBlank())

    // Repos to offer while the name is typed: the linked project's first, then every project's, then the GitHub account's.
    var accountRepos by remember { mutableStateOf<List<String>>(emptyList()) }
    if (service == Service.GITHUB) LaunchedEffect(Unit) { accountRepos = state.github.knownRepos()?.map { it.fullName }.orEmpty() }
    val repoSuggestions = if (service != Service.GITHUB) emptyList() else {
        val known = (linked?.allRepos.orEmpty() + projects.flatMap { it.allRepos } + all.filter { it.serviceKind == Service.GITHUB }.map { it.project } + accountRepos)
            .filter { it.contains('/') }.distinctBy { it.lowercase() }
        val q = name.trim()
        if (known.any { it.equals(q, true) }) emptyList()
        else known.filter { q.isEmpty() || it.contains(q, ignoreCase = true) }.take(6)
    }

    // A file picked while Android had stopped the app (.env files only).
    LaunchedEffect(Unit) {
        if (isEnv) state.takeRestoredFile()?.let { f ->
            EnvFormats.byFileName(f.name)?.let { format = it; fileName = f.name }
            val text = f.bytes.decodeToString()
            secretRows.mergeEntries(EnvFormats.parse(EnvFormats.guess(text) ?: format, text).entries)
        }
    }

    val secretCount = entries.count { it.secret && !isEnv }
    val plainCount = entries.count { !it.secret }
    val countLine = when {
        entries.isEmpty() -> "Nothing added yet"
        isEnv -> "${entries.size} ${if (entries.size == 1) "value" else "values"}"
        else -> listOfNotNull(
            secretCount.takeIf { it > 0 }?.let { "$it ${if (service == Service.GITHUB) (if (it == 1) "secret" else "secrets") else if (it == 1) "value" else "values"}" },
            plainCount.takeIf { it > 0 }?.let { "$it ${if (service == Service.GITHUB) (if (it == 1) "variable" else "variables") else if (it == 1) "setting" else "settings"}" },
        ).joinToString(" · ")
    }
    val placeText = when (service) {
        Service.VERCEL, Service.GITHUB, Service.NETLIFY -> com.arkhins.akashic.dev.SetPlaces.label(service, environment)
        Service.WINDOWS -> ""
        else -> environment
    }

    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val base = existing ?: clash ?: EnvFile(project = "", environment = "", entries = emptyList())
        // A pasted google-services.json is kept whole too: it holds more than the entries
        // (every app, OAuth clients). Kept while the plain values still match it.
        val pastedSource = firebaseSource?.takeIf { rowsMode }
            ?: boxes.indices.firstOrNull { !rowsMode && !boxes[it].secret && FirebaseConfig.isGoogleServices(texts[it]) }?.let { texts[it].trim() }
        val keptSource = base.source.takeIf { src ->
            src.isNotEmpty() && FirebaseConfig.parseSource(src).map { it.key to it.value } == entries.filter { !it.secret }.map { it.key to it.value }
        } ?: ""
        val saved = state.vault.saveEnv(
            base.copy(
                // The rows carry a name and a value; what was said about a value (only for this computer) stays with its name.
                project = name.trim(), environment = environment.trim(), entries = entries.map { e ->
                    // What was said about a name stays with it: its comment, that it is only for this computer, and (while the value is untouched) that the service removed it.
                    val was = base.entries.firstOrNull { it.key == e.key }
                        // Where this computer keeps its SDK means nothing anywhere else: never offered to a build server or hosting.
                        ?: return@map if (isEnv && format == EnvFormat.PROPERTIES && EnvFormats.isMachineKey(e.key)) e.copy(local = true, plain = true) else e
                    e.copy(local = was.local, plain = was.plain, only = was.only, comment = e.comment.ifEmpty { was.comment }, gone = was.gone && was.value == e.value)
                },
                // Supabase, Neon, Cloudflare and Netlify are stored as they always were: "other" with the service's name.
                kind = service.storedKind, service = service.storedService(serviceName), projectId = projectId, iconId = iconId,
                repo = if (service == Service.GITHUB || projectId.isEmpty()) "" else repo,
                app = if (existing != null && projectId == existing.projectId && repo == existing.repo) existing.app else state.appFor(projectId, if (service == Service.GITHUB) name.trim() else repo),
                source = if (service == Service.FIREBASE) pastedSource ?: keptSource else "",
                label = if (service == Service.FIREBASE) label.trim() else "",
                format = if (isEnv) format.id else "",
                // The file's name, read or typed, is kept only while it can be that kind of file's.
                fileName = if (isEnv && fileName.isNotBlank() && EnvFormats.byFileName(fileName.trim()).let { it == null || it == format }) fileName.trim() else "",
            )
        )
        if (clash != null && existing != null) state.vault.delete(clash.id)
        state.pop()
        if (existing == null) state.push(Screen.EnvView(saved.id))
        state.say(scope, if (saved.entries.isEmpty()) "Saved ${saved.project}, no values yet" else "Saved ${saved.entries.size} ${if (saved.entries.size == 1) "value" else "values"}")
    }

    // gradle.properties, keystore.properties: a name of its own shows in place of the type's.
    val fileLabel = EnvFormats.customName(format, environment, fileName).ifEmpty { format.label }
    Page(bottomBar = { MainButton(if (existing == null) "Save" else "Save changes", Modifier.fillMaxWidth(), enabled = canSave && (!isEnv || EnvFormats.fileNameProblem(fileName) == null)) { save() } }) {
        TopBar({ state.pop() })
        val isGitHub = service == Service.GITHUB
        DetailHeader(
            // GitHub reads like GitHub: owner/repo · Actions on top, then where in it.
            if (isGitHub) "${name.trim().ifBlank { "owner/repo" }} · Actions"
            else if (placeText.isBlank()) (if (service == Service.ENV && fileLabel != EnvFormat.DOTENV.label) fileLabel else service.label)
            else listOf(name.trim().ifBlank { service.nameLabel }, when (service) { Service.ENV -> fileLabel; Service.OTHER -> serviceName.trim().ifBlank { "Service" }; Service.VERCEL -> "Vercel"; Service.FIREBASE -> "Firebase"; else -> service.label }).joinToString(" · "),
            if (isGitHub) placeText.ifBlank { "Repository" } else if (service == Service.FIREBASE) label.trim().ifBlank { firebaseAppLabel(placeText) } else placeText.ifBlank { name.ifBlank { service.nameLabel } },
            countLine,
            service.tint,
        ) {
            // A GitHub, Vercel, Firebase or Windows set wears that logo, so only .env files and other
            // services get to pick one; a set that was given a picture anyway can still change or drop it.
            // "Other" wears the typed service's logo (Render, Railway, Fly…) until a picture is picked.
            if (service == Service.ENV || service == Service.OTHER || iconId.isNotEmpty()) HeaderTile(
                state, iconId, if (service == Service.OTHER) serviceName.ifBlank { name.ifBlank { service.label } } else name.ifBlank { service.label },
                service.tint, (if (service == Service.OTHER) Brands.of(serviceName) ?: Brands.of(name) else null) ?: service.icon(),
            ) { iconId = it }
            else HeaderTile(state, "", name, service.tint, service.icon())
        }

        // Where it goes, as one card: what it's called, its scope, and the project it sits in.
        var choosingProject by remember { mutableStateOf(false) }
        Group {
            if (service == Service.OTHER) row {
                FormRow(Brands.of(serviceName) ?: Icons.Rounded.Cloud, service.tint, "Service") { BareField(serviceName, { serviceName = it }, "Netlify, Supabase…", capitalization = KeyboardCapitalization.Words) }
            }
            row {
                FormRow(service.icon(), service.tint, service.nameLabel) {
                    BareField(name, { name = it; nameFollows = false }, service.nameHint)
                    // The repos it could be, narrowed as the name is typed; picking one in a project links the set to it.
                    if (repoSuggestions.isNotEmpty()) {
                        FormChips {
                            repoSuggestions.forEach { r ->
                                Chip(r, onClick = {
                                    name = r
                                    if (projectId.isEmpty()) projects.firstOrNull { p -> p.allRepos.any { it.equals(r, true) } }?.let { projectId = it.id; repo = r }
                                })
                            }
                        }
                    }
                }
            }
            // What kind of file it is on a computer: the same names and values, written each platform's way.
            if (isEnv) row {
                FormRow(Icons.Rounded.Description, service.tint, "File type") {
                    FormChips { EnvFormat.entries.forEach { f -> Chip(f.label, selected = format == f, onClick = { format = f }) } }
                    Text(format.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
            // Its own name, when it isn't the usual one: gradle.properties and local.properties are two files of one type.
            if (isEnv) row {
                val usual = EnvFormats.usualName(format, environment)
                FormRow(Icons.AutoMirrored.Rounded.InsertDriveFile, service.tint, "File name", error = EnvFormats.fileNameProblem(fileName)) {
                    BareField(
                        fileName, { v -> fileName = v; EnvFormats.byFileName(v.trim())?.let { format = it } }, usual,
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    )
                    val names = EnvFormats.commonNames(format)
                    if (names.isNotEmpty()) FormChips {
                        names.forEach { n -> Chip(n, selected = n.equals(fileName.trim().ifEmpty { usual }, true), onClick = { fileName = if (n == usual) "" else n }) }
                    }
                }
            }
            when {
                isEnv || service == Service.OTHER -> row { FormRow(Icons.Rounded.Layers, service.tint, "Environment") { FormStages(ENV_STAGES, environment) { environment = it } } }
                vercelRows -> row { FormRow(Icons.Rounded.Layers, service.tint, "Environment") { FormVercelScope(environment) { environment = it } } }
                service == Service.GITHUB -> row { FormRow(Icons.Rounded.Layers, service.tint, "Level") { FormGitHubScope(environment) { environment = it } } }
                service == Service.FIREBASE -> {
                    row {
                        FormRow(firebaseAppIcon(environment) ?: Icons.Rounded.Apps, service.tint, "App") {
                            FormChips {
                                listOf("web" to "Web", "android" to "Android", "ios" to "iOS", "admin" to "Server").forEach { (id, word) ->
                                    Chip(word, selected = environment == id, onClick = { environment = id })
                                }
                            }
                        }
                    }
                    // Its own name, so two apps of a project don't both read "Android app".
                    row {
                        FormRow(Icons.AutoMirrored.Rounded.Label, service.tint, "Name") {
                            BareField(label, { label = it }, "Optional, in place of ${firebaseAppLabel(environment).ifBlank { "the app" }}", capitalization = KeyboardCapitalization.Words)
                        }
                    }
                }
                service.scopeLabel != null -> row { FormRow(Icons.Rounded.Layers, service.tint, service.scopeLabel) { FormStages(service.scopes, environment) { environment = it } } }
            }
            if (projects.isNotEmpty()) row {
                FormRow(Icons.Rounded.Folder, Tint.PROJECT, "Project", onClick = { choosingProject = true }) {
                    val inRepo = repo.substringAfter('/').takeIf { linked != null && it.isNotBlank() && service != Service.GITHUB }
                    Text(
                        listOfNotNull(linked?.name, inRepo).joinToString(" › ").ifBlank { "None" },
                        style = MaterialTheme.typography.bodyLarge, color = if (linked == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (choosingProject) {
            ChoosePlaceSheet(projects, Place(projectId, repo), defaultRepo = { ProjectTrees.repoFor(it, "", service) }, onDismiss = { choosingProject = false }) { place ->
                val p = projects.firstOrNull { it.id == place.projectId }
                projectId = place.projectId
                repo = place.repo
                if (p != null) {
                    // A .env file is named after the app it sits in (the project, when it's for all of it),
                    // unless a name was typed for it; the others only take a name when they have none.
                    if (isEnv) { if (nameFollows || name.isBlank()) { name = envName(p, place.repo); nameFollows = true } }
                    else if (name.isBlank()) name = if (service == Service.GITHUB) place.repo.ifBlank { p.allRepos.firstOrNull() ?: "" } else p.name
                }
            }
        }
        run {
            if (isEnv) {
                KeyValueSection(
                    "Values", secretRows, secret = true, addLabel = "Add value",
                    pasteLabel = when (format) {
                        EnvFormat.DOTENV -> "KEY=value lines"
                        EnvFormat.PROPERTIES -> "key=value lines from local.properties"
                        EnvFormat.XCCONFIG -> "KEY = value lines from an .xcconfig"
                        EnvFormat.JSON -> "The JSON file's text"
                    },
                    // Text that plainly is another kind of file (a JSON object, Xcode's // comments) is read as that.
                    parse = { text -> val g = EnvFormats.guess(text); guessed[0] = g; EnvFormats.parse(g ?: format, text).entries },
                    openFile = { done ->
                        state.platform.pickConfigFile { f ->
                            if (f != null) {
                                // A file's name says what it is; a set with nothing in it yet becomes that.
                                EnvFormats.byFileName(f.name)?.let { t -> if (secretRows.none { it.key.isNotBlank() } || t == format) { format = t; fileName = f.name } }
                                done(f.bytes.decodeToString())
                            }
                        }
                    },
                    tint = service.tint,
                    onAdd = { found ->
                        if (secretRows.none { it.key.isNotBlank() }) guessed[0]?.let { format = it }
                        secretRows.mergeEntries(found)
                    },
                )
            } else if (rowsMode) {
                // Config-first services (Firebase, Windows) show their plain values on top.
                val plainFirst = service == Service.FIREBASE || service == Service.WINDOWS
                val githubLevel = if (environment == GITHUB_REPO_SCOPE) "Repository" else "Environment"
                val firebaseApp = service == Service.FIREBASE && environment != "admin"
                /** The file Firebase gives for this kind of app, when it gives one. */
                val firebaseFile = if (service != Service.FIREBASE) null else when (environment) { "android" -> "google-services.json"; "ios" -> "GoogleService-Info.plist"; else -> null }
                // Firebase gives an Android or iOS app one file and nothing else: opening it is the way in.
                if (firebaseFile != null && plainRows.none { it.key.isNotBlank() }) {
                    Group {
                        row {
                            LinkRow(Icons.Rounded.FolderOpen, service.tint, "Open $firebaseFile", "The file Firebase gave for the ${if (environment == "ios") "iOS" else "Android"} app. Its values fill in below") {
                                state.platform.pickTextFile { t ->
                                    if (t != null) {
                                        val got = parseFor(false)(t).filter { it.key.isNotBlank() }
                                        if (got.isEmpty()) state.say(scope, "That file isn't a $firebaseFile") else addPasted(got)
                                    }
                                }
                            }
                        }
                    }
                }
                val secretSection: @Composable () -> Unit = {
                    KeyValueSection(
                        if (service == Service.GITHUB) "$githubLevel secrets" else service.secretsLabel, secretRows, secret = true, addLabel = if (service == Service.VERCEL) "Add variable" else "Add secret",
                        template = service.secretTemplate, parse = parseFor(true),
                        pasteLabel = if (service == Service.FIREBASE) "KEY=value lines or a service account key" else "KEY=value lines",
                        openFile = if (service == Service.FIREBASE) ({ done -> state.platform.pickTextFile { t -> if (t != null) done(t) } }) else null,
                        tint = service.tint, onAdd = ::addPasted, whole = wholeFor(true),
                    )
                }
                val plainSection: @Composable () -> Unit = {
                    service.plainLabel?.let { label ->
                        KeyValueSection(
                            if (service == Service.GITHUB) "$githubLevel variables" else label, plainRows, secret = false, addLabel = if (service == Service.GITHUB) "Add variable" else "Add value",
                            template = when {
                                service != Service.FIREBASE -> service.plainTemplate
                                environment == "ios" -> FirebaseConfig.IOS_KEYS
                                environment == "android" -> FirebaseConfig.ANDROID_KEYS
                                !firebaseApp -> emptyList()
                                else -> service.plainTemplate
                            },
                            parse = parseFor(false),
                            pasteLabel = if (service != Service.FIREBASE) "KEY=value lines" else firebaseFile ?: "The firebaseConfig snippet",
                            openFile = if (firebaseFile != null) ({ done -> state.platform.pickTextFile { t -> if (t != null) done(t) } }) else null,
                            tint = service.tint, onAdd = ::addPasted, whole = wholeFor(false),
                        )
                    }
                }
                if (plainFirst) plainSection() else secretSection()
                if (plainFirst) secretSection() else plainSection()
            } else Column(FormPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) { boxes.forEachIndexed { i, box ->
                val p = parsed[i]
                VaultTextField(
                    texts[i], { texts[i] = it }, box.label,
                    singleLine = false, minLines = if (i == 0) 5 else 3, imeAction = ImeAction.Default,
                    supporting = when {
                        texts[i].isBlank() -> box.hint
                        p.skipped.isEmpty() -> "${p.entries.size} ${if (p.entries.size == 1) "value" else "values"} found"
                        else -> "${p.entries.size} found · skipped line ${p.skipped.joinToString(", ")}"
                    },
                )
                if (box.template.isNotEmpty()) {
                    val present = p.entries.map { it.key }.toSet()
                    val missing = box.template.filter { it !in present }
                    if (missing.isNotEmpty()) {
                        TextButton({ texts[i] = (texts[i].trimEnd().let { if (it.isEmpty()) it else it + "\n" }) + missing.joinToString("\n") { "$it=" } }) {
                            Text("Add the usual names: ${missing.take(3).joinToString()}${if (missing.size > 3) "…" else ""}")
                        }
                    }
                }
            }
            } }
            // What these values meet elsewhere in the vault, before they are saved.
            ClashNotes(
                rememberClashes(state, entries, EnvFile(id = existing?.id ?: clash?.id ?: "", project = name.trim(), environment = environment.trim(), entries = emptyList(), kind = service.storedKind, service = service.storedService(serviceName), projectId = projectId, repo = if (service == Service.GITHUB) "" else repo, app = existing?.app ?: "")),
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            if (clash != null) SoftNote("This replaces the ${clash.placeTitle()} already saved for ${clash.project}.", Tint.DANGER, Icons.Rounded.WarningAmber, Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * One app in a set (an Android package): its own picture, set by tapping the tile, so the
 * alpha, beta and release builds can each show their icon.
 */
@Composable
private fun AppRow(state: AppState, set: EnvFile, pkg: String, tint: Tint) {
    val iconId = set.appIcons[pkg].orEmpty()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderTile(state, iconId, pkg, tint, Brands.Android, size = 40.dp) { id ->
            val now = state.vault.envFiles.value.firstOrNull { it.id == set.id } ?: set
            state.vault.saveEnv(now.copy(appIcons = if (id.isEmpty()) now.appIcons - pkg else now.appIcons + (pkg to id)))
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(pkg, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (iconId.isEmpty()) "Package name · tap the icon to set one" else "Package name", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A set longer than this gets a search field and its names grouped by how they start. */
private const val LONG_SET = 12

/** Names that share a start (AWS_, RAZORPAY_), three or more to a group; NEXT_PUBLIC_ and the like count as one start. */
internal fun prefixGroups(entries: List<EnvEntry>): Map<String, List<EnvEntry>> {
    fun prefixOf(key: String): String? {
        val parts = key.split('_')
        if (parts.size < 2 || parts[0].isEmpty()) return null
        val two = parts[0].uppercase() in setOf("NEXT", "EXPO", "VITE", "REACT", "NUXT", "PUBLIC") && parts.size > 2
        return if (two) parts[0] + "_" + parts[1] + "_" else parts[0] + "_"
    }
    return entries.groupBy { prefixOf(it.key) }.filterKeys { it != null }.mapKeys { it.key!! }
        .filterValues { it.size >= 3 }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
}

/** A folded group of names in a long set: the shared start and how many, the names inside, and an arrow in line with the copy buttons. */
@Composable
private fun PrefixHeader(prefix: String, members: List<EnvEntry>, open: Boolean, tint: Tint, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onClick).padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(prefix, style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace), color = tint.color, maxLines = 1)
                RowMark("${members.size}", tint)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                members.joinToString(" · ") { it.key.removePrefix(prefix) }, style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Fold $prefix" else "Open $prefix", Modifier.size(24.dp), tint = tint.ink)
        }
    }
}

/** One quiet line under a heading with nothing below it: "None yet", "No rows". */
@Composable
internal fun QuietLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp).sinkAway())
}


/**
 * On top of a GitHub or Vercel set while the service is signed out or can't be reached: what is shown
 * is the vault's own copy, and when the service was last looked at.
 */
@Composable
private fun SavedCopyNote(state: AppState, set: com.arkhins.akashic.vault.EnvFile) {
    if (!set.syncs()) return
    val gh by state.github.state.collectAsState()
    val vc by state.vercel.state.collectAsState()
    val where = set.syncName()
    val signedOut = if (set.serviceKind == Service.GITHUB) gh == com.arkhins.akashic.sync.GitHubState.SignedOut else vc == com.arkhins.akashic.sync.VercelState.SignedOut
    val unreachable = state.watch.unreachable[set.id] != null
    if (!signedOut && !unreachable) return
    val seen = set.seen?.at ?: set.synced?.at
    val last = seen?.let { "last checked on $where ${com.arkhins.akashic.keystore.formatDate(it)}, ${ago(it)}" } ?: "never checked on $where"
    val then = if (signedOut) "Connect $where below to check again." else "$where couldn't be reached just now."
    SoftNote("Saved copy · $last. $then", Tint.NEUTRAL, Icons.Rounded.CloudOff)
}
