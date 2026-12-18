package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Description
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.TileGrid
import com.arkhins.akashic.ui.components.MainButton
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.dev.withVercel
import com.arkhins.akashic.vault.hasVercel
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Cloud
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.BentoSquares
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.EnvFormat
import com.arkhins.akashic.dev.HostingNode
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.EnvFormats
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.fileLabel
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.AppNode
import com.arkhins.akashic.dev.ProjectTree
import com.arkhins.akashic.ui.AddTarget
import com.arkhins.akashic.vault.ProjectApp
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.allRepos
import com.arkhins.akashic.vault.autoAppId
import com.arkhins.akashic.vault.sourceFiles
import com.arkhins.akashic.vault.ownsApp
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.countLine
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.ItemCard
import com.arkhins.akashic.ui.components.ItemIcon
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.StatStrip
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.withRepos
import com.arkhins.akashic.vault.allRepos

// ---- place cards ----

/** Deletes the saved [sets] and, for a Vercel project called [vercel], disconnects it from [projectId]. */
private fun removePlace(state: AppState, projectId: String, sets: List<EnvFile>, vercel: String? = null) {
    sets.forEach { state.vault.delete(it.id) }
    val p = state.vault.projects.value.firstOrNull { it.id == projectId } ?: return
    if (vercel != null && (p.hasVercel(vercel) || p.apps.any { a -> a.vercel.any { it.equals(vercel, true) } })) {
        state.vault.saveProject(p.copy(
            vercel = p.vercel.filterNot { it.equals(vercel, true) },
            apps = p.apps.map { a -> a.copy(vercel = a.vercel.filterNot { it.equals(vercel, true) }) },
        ))
    }
}

/** "Its 2 saved environments (10 values) are deleted from Akashic. " or "" when there are none. */
private fun savedLine(sets: List<EnvFile>, one: String, many: String): String =
    if (sets.isEmpty()) "" else sets.sumOf { it.entries.size }.let { v ->
        "${if (sets.size == 1) "Its saved $one" else "Its ${sets.size} saved $many"} ($v ${if (v == 1) "value" else "values"}) ${if (sets.size == 1) "is" else "are"} deleted from Akashic. "
    }

/** A hosted thing (a Vercel project, a Firebase project, an app) with its environments as tiles. */
@Composable
fun HostingCard(state: AppState, node: HostingNode, projectId: String, repo: String, live: com.arkhins.akashic.sync.VercelProject? = null) {
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf(false) }
    val status = live?.current?.status
    val isVercel = node.service == Service.VERCEL
    val goneAll by state.vercel.gone.collectAsState()
    // Deleted on Vercel: the card stays, as the copy of what was there.
    val gone = if (isVercel && live == null) goneAll.firstOrNull { g -> g.name.equals(node.name, true) || node.sets.any { it.remoteId == g.id } } else null
    // What another part of it is called. A Supabase project is kept whole, as one set, so there is nothing to add to it.
    val addLabel = when (node.service) {
        Service.FIREBASE -> "Add an app"
        Service.NETLIFY -> "Add a context"
        Service.NEON -> "Add a branch"
        Service.SUPABASE -> null
        else -> "Add an environment"
    }
    val add = { state.push(Screen.EnvEdit(null, node.service.id, projectId, repo, name = node.name, service = if (node.service == Service.OTHER) node.label else "")) }
    val get = rememberServiceGet(state, node, projectId, repo, live).takeIf { gone == null }
    PlaceCard(
        kind = node.label, name = node.name, tint = node.service.tint,
        tile = {
            if (gone != null) TintTile(Brands.Vercel, Tint.DANGER, 44.dp)
            else if (status != null && node.sets.none { it.iconId.isNotEmpty() }) TintTile(Brands.Vercel, status.tint(), 44.dp)
            else ItemIcon(state, node.sets.firstOrNull { it.iconId.isNotEmpty() }?.iconId ?: "", node.name, 44.dp, node.sets.firstOrNull()?.symbol() ?: node.service.icon(), node.service.tint)
        },
        tiles = node.sets.map { s -> if (gone != null) EnvTile(s.childLabel(), s.entries.size, s.unitWord(), TileState("Kept copy", Tint.NEUTRAL)) { state.push(Screen.EnvView(s.id)) } else s.tile(s.childLabel(), { state.comparing = it }) { state.push(Screen.EnvView(it)) } },
        status = if (gone != null) TileState("Deleted on Vercel", Tint.DANGER) else status?.let { TileState(it.word(), it.tint()) },
        addLabel = addLabel?.takeIf { gone == null }, onAdd = add.takeIf { gone == null && addLabel != null }, get = get,
        // A live Vercel project opens its page: deploys, domains, and these variables.
        onOpen = gone?.let { g -> { state.push(Screen.VercelProjectView(g.id, g.name)) } } ?: live?.let { l -> { state.push(Screen.VercelProjectView(l.id, l.name)) } }
            // Anything else opens whole: every app of a Firebase project, every environment, on one page.
            ?: ({ state.openPlaceOf(node.sets) }).takeIf { node.sets.isNotEmpty() },
        menu = listOfNotNull(
            gone?.let { g -> PlaceAction(Icons.Rounded.Info, "What happened", "Deleted on Vercel · " + goneLine(g, node.sets).substringBefore(" · ").replaceFirstChar { it.lowercase() }) { state.push(Screen.VercelProjectView(g.id, g.name)) } },
            live?.let { l -> PlaceAction(Icons.Rounded.Cloud, "Open its Vercel page", "Deploys, domains and variables") { state.push(Screen.VercelProjectView(l.id, l.name)) } },
            get?.let { g -> PlaceAction(Icons.Rounded.CloudDownload, g.label, "What it holds there now, as configs here") { g.run() } },
            addLabel?.let { PlaceAction(Icons.Rounded.Add, it) { add() } }.takeIf { gone == null },
            // A set saved from the service leads back to its page there.
            node.sets.firstOrNull { it.remoteId.isNotBlank() }?.takeIf { node.service == Service.NETLIFY }?.let { s ->
                PlaceAction(Icons.Rounded.Cloud, "Open its Netlify page", "The variables as Netlify has them now") { state.push(Screen.NetlifySite(s.remoteId, s.project)) }
            },
            node.sets.firstNotNullOfOrNull { s -> com.arkhins.akashic.sync.AwsRemote.parse(s.remoteId)?.let { it to s.project } }?.takeIf { node.service == Service.AWS }?.let { (r, name) ->
                PlaceAction(Icons.Rounded.Cloud, "Open its AWS page", "As AWS has it now") { state.push(r.screen(name)) }
            },
            node.sets.firstNotNullOfOrNull { CfRemote.parse(it.remoteId) }?.takeIf { node.service == Service.CLOUDFLARE }?.let { r ->
                PlaceAction(Icons.Rounded.Cloud, "Open its Cloudflare page", "The values as Cloudflare has them now") { state.push(if (r.worker) Screen.CloudflareWorker(r.accountId, r.name) else Screen.CloudflarePages(r.accountId, r.name)) }
            },
            node.sets.firstNotNullOfOrNull { s -> CfStore.parse(s.remoteId)?.let { it to s.project } }?.takeIf { node.service == Service.CLOUDFLARE }?.let { (st, name) ->
                PlaceAction(Icons.Rounded.Cloud, "Look inside", "What the ${st.word} holds on Cloudflare now") { state.push(st.screen(name)) }
            },
            PlaceAction(Icons.Rounded.DeleteOutline, "Remove", if (isVercel) "Disconnect it and delete its saved values" else "Delete its saved values", danger = true) { removing = true },
        ),
    )
    if (removing) {
        val pName = state.vault.projects.value.firstOrNull { it.id == projectId }?.name ?: "the project"
        ConfirmDelete(
            "Remove ${node.label} · ${node.name}?",
            savedLine(node.sets, if (node.service == Service.FIREBASE) "app" else "environment", if (node.service == Service.FIREBASE) "apps" else "environments") +
                (if (isVercel) "It's disconnected from $pName. " else "") + "Nothing changes on ${node.label}.",
            confirm = "Remove",
            onCancel = { removing = false },
        ) {
            removePlace(state, projectId, node.sets, node.name.takeIf { isVercel })
            // Nothing here points at the deleted project any more: its record goes too.
            gone?.let { g -> if (goneInUse(listOf(g), state.vault.projects.value, state.vault.envFiles.value).isEmpty()) state.vercel.forgetGone(g.id) }
            removing = false
            state.say(scope, "Removed ${node.name}")
        }
    }
}

/** A repo's GitHub Actions: the repository-wide set and one per environment, as tiles. */
@Composable
fun ActionsCard(state: AppState, repo: String, projectId: String, sets: List<EnvFile>) {
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf(false) }
    val addLabel = if (sets.isEmpty()) "Add secrets and variables" else "Add an environment"
    val add = { state.push(Screen.EnvEdit(null, Service.GITHUB.id, projectId, repo)) }
    val get = rememberGitHubGet(state, repo, projectId, sets)
    PlaceCard(
        kind = "GitHub", name = repo, tint = Service.GITHUB.tint,
        tile = { TintTile(Brands.GitHub, Service.GITHUB.tint, 44.dp) },
        tiles = sets.map { s -> s.tile(s.childLabel(), { state.comparing = it }) { state.push(Screen.EnvView(it)) } },
        addLabel = addLabel, onAdd = add, get = get,
        // Its name opens the repo's page, as a Vercel project's opens its Vercel page.
        onOpen = { state.push(Screen.GitHubRepoView(repo)) },
        menu = listOfNotNull(
            PlaceAction(Brands.GitHub, "Open its GitHub page", "Branches, workflows and what's set there") { state.push(Screen.GitHubRepoView(repo)) },
            get?.let { g -> PlaceAction(Icons.Rounded.CloudDownload, g.label, "Its secrets and variables, as configs here") { g.run() } },
            if (sets.isNotEmpty()) PlaceAction(Icons.Rounded.Key, "See every value", "The repository and each environment on one page") { state.openPlaceOf(sets) } else null,
            PlaceAction(Icons.Rounded.Add, addLabel) { add() },
            if (sets.isNotEmpty()) PlaceAction(Icons.Rounded.DeleteOutline, "Remove", "Delete the saved secrets and variables", danger = true) { removing = true } else null,
        ),
    )
    if (removing) ConfirmDelete(
        "Remove GitHub Actions of ${repo.substringAfter('/')}?",
        savedLine(sets, "place", "places") + "Nothing changes on GitHub.",
        confirm = "Remove",
        onCancel = { removing = false },
    ) {
        removePlace(state, projectId, sets)
        removing = false
        state.say(scope, "Removed the saved secrets and variables")
    }
}

/** Config files by kind and name (.env, local.properties, .xcconfig, JSON), each with its stages (alpha, beta, prod…) as tiles. */
@Composable
fun EnvFilesCards(state: AppState, sets: List<EnvFile>, projectId: String, repo: String) {
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf<Triple<EnvFormat, String, String>?>(null) }
    // A file is its type, its own name when it has one (gradle.properties beside local.properties), and the name typed for it.
    val files = sets.groupBy { Triple(it.envFormat, EnvFormats.customName(it).lowercase(), it.project) }
    files.forEach { (key, list) ->
        val (format, _, name) = key
        val label = list.first().fileLabel
        val add = { state.push(Screen.EnvEdit(null, Service.ENV.id, projectId, repo, name = name, format = format.id, fileName = EnvFormats.customName(list.first()))) }
        PlaceCard(
            kind = if (label == EnvFormat.DOTENV.label) ".env file" else label, name = name.ifBlank { label }, tint = Service.ENV.tint,
            tile = { ItemIcon(state, list.firstOrNull { it.iconId.isNotEmpty() }?.iconId ?: "", name, 44.dp, format.icon(), Service.ENV.tint) },
            tiles = list.map { s -> s.tile(s.environment.ifBlank { "default" }, { state.comparing = it }) { state.push(Screen.EnvView(it)) } },
            addLabel = "Add a stage", onAdd = add,
            onOpen = { state.openPlaceOf(list) },
            menu = listOf(
                PlaceAction(Icons.Rounded.Add, "Add a stage") { add() },
                PlaceAction(Icons.Rounded.DeleteOutline, "Remove", "Delete the file's saved stages", danger = true) { removing = key },
            ),
        )
    }
    removing?.let { key ->
        val list = files[key].orEmpty()
        val name = key.third.ifBlank { list.firstOrNull()?.fileLabel ?: key.first.label }
        ConfirmDelete(
            "Remove ${name.ifBlank { ".env" }}?",
            savedLine(list, "stage", "stages") + "Nothing changes on your computer.",
            confirm = "Remove",
            onCancel = { removing = null },
        ) {
            removePlace(state, projectId, list)
            removing = null
            state.say(scope, "Removed ${name.ifBlank { ".env" }}")
        }
    }
}

/** An app on its project's page: what it holds as small symbols with counts; tap to open it. */
@Composable
fun AppCard(state: AppState, projectId: String, node: AppNode, vercel: List<String> = emptyList()) {
    val cells = buildList {
        if (node.actions.isNotEmpty()) add(Triple(Brands.GitHub, Service.GITHUB.tint, node.actions.sumOf { it.entries.size }))
        ProjectTrees.withVercel(node.hosting, vercel).forEach { h ->
            add(Triple(if (h.service == Service.VERCEL) Brands.Vercel else h.sets.firstOrNull()?.symbol() ?: h.service.icon(), h.service.tint, h.sets.sumOf { it.entries.size }))
        }
        if (node.envFiles.isNotEmpty()) add(Triple(Service.ENV.icon(), Service.ENV.tint, node.envFiles.sumOf { it.entries.size }))
        if (node.keystores.isNotEmpty()) add(Triple(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, node.keystores.size))
        if (node.apiKeys.isNotEmpty()) add(Triple(Icons.Rounded.Key, Tint.API, node.apiKeys.size))
    }
    val where = node.repo.ifBlank { "No repo" }
    ItemCard(
        Tint.PROJECT, node.name,
        if (cells.isEmpty()) "$where · nothing in it yet" else where + if (!node.listed) " · not on the project's list" else "",
        tile = { AppTile(state, node.app, 48.dp) },
        below = if (cells.isEmpty()) null else ({ PlaceStrip(cells) }),
        onClick = { state.push(Screen.RepoView(projectId, node.id)) },
    )
}

/** An app's picture: its own, the GitHub mark for an app with a repo, or a plain app tile. */
@Composable
fun AppTile(state: AppState, app: ProjectApp, size: androidx.compose.ui.unit.Dp) {
    when {
        app.iconId.isNotEmpty() -> ItemIcon(state, app.iconId, app.name, size, Icons.Rounded.Apps, Tint.PROJECT)
        app.repo.isNotBlank() -> TintTile(Brands.GitHub, Tint.NEUTRAL, size)
        else -> TintTile(Icons.Rounded.Apps, Tint.PROJECT, size)
    }
}

// ---- one app ----

/** What "Add hosting" offers on an app's page, and what "Add a service" does. */
private val HOSTING_KINDS = listOf(Service.VERCEL, Service.NETLIFY, Service.CLOUDFLARE)
private val SERVICE_KINDS = listOf(Service.FIREBASE, Service.SUPABASE, Service.NEON, Service.AWS, Service.WINDOWS, Service.OTHER)

/** What one tile of those sheets says under the service's name. */
private fun kindLine(s: Service): String = when (s) {
    Service.VERCEL -> "Production and preview env vars"
    Service.NETLIFY -> "A site's env vars, by context"
    Service.CLOUDFLARE -> "Pages and Workers values"
    Service.AWS -> "Secrets, parameters and settings"
    Service.FIREBASE -> "Web, Android and iOS apps"
    Service.SUPABASE -> "Keys and the database password"
    Service.NEON -> "A branch's connection"
    Service.WINDOWS -> "Store IDs and client secret"
    else -> "Render, Railway, Fly…"
}

/** A service each as a tile; the one picked opens as a new set, already in this app of the project. */
@Composable
private fun AddServiceSheet(state: AppState, kinds: List<Service>, projectId: String, repo: String, onDismiss: () -> Unit) {
    val hosting = kinds.all { it in Service.HOSTING }
    KitSheet(if (hosting) "Add hosting" else "Add a service", Tint.CLOUD, Icons.Rounded.Add, onDismiss) { close ->
        TileGrid(kinds.map { s -> GridTile(s.icon(), s.tint, s.label, kindLine(s)) { close { startSet(state, s, projectId, repo) } } })
    }
}

@Composable
fun RepoViewScreen(state: AppState, projectId: String, appArg: String) {
    val projects by state.vault.projects.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    val p = projects.firstOrNull { it.id == projectId }
    if (p == null) { LaunchedEffect(Unit) { state.popIf(Screen.RepoView(projectId, appArg)) }; return }
    val live = rememberVercelProjects(state)
    val linked = remember(live, p) { live.filter { p.hasVercel(it.name) }.map { it.name to it.repo } }
    val tree = remember(p, envs, keystores, apiKeys, linked, live) {
        ProjectTrees.build(p, envs, keystores, apiKeys, linked.associate { it.first.lowercase() to it.second }, live.associate { it.id to it.name })
    }
    val node = tree.appFor(appArg)
        ?: AppNode(ProjectApp(autoAppId(appArg), appArg.substringAfter('/'), if ('/' in appArg) appArg else ""), false, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    val repo = node.repo
    val hosting = remember(node, tree, linked) { ProjectTrees.withVercel(node.hosting, tree.vercelFor(node, linked)) }
    val owned = p.ownsApp(node.id)
    var showAdd by remember { mutableStateOf(false) }
    /** The kinds the open "Add hosting" or "Add a service" sheet offers; null when neither is open. */
    var addKinds by remember { mutableStateOf<List<Service>?>(null) }
    var editing by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val now = remember { nowMillis() }
    // Whatever is added from here goes into this app.
    LaunchedEffect(node.id, repo) { state.addingTo = AddTarget(projectId, node.id, repo) }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Add, "Add to this app") { showAdd = true }
            // Same order as the project page: add, link, edit, delete.
            if (repo.isNotBlank()) ToolbarAction(Icons.Rounded.Link, "Copy repo link") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.copy(scope, "Repo link", "https://github.com/$repo") }
            ToolbarAction(Icons.Rounded.Edit, "Edit app") { editing = true }
            if (node.listed) ToolbarAction(Icons.Rounded.DeleteOutline, "Remove from project", danger = true) { confirmRemove = true }
        }
        DetailHeader("App · ${p.name}", node.name, repo.ifBlank { "No repo" }, Tint.PROJECT) { AppTile(state, node.app, 84.dp) }
        // What the app keeps, as tiles: signing, config files, keys, and what its layers hold.
        val keyDots = remember(node.keystores) { node.keystores.any { k -> k.aliases.any { it.cert?.sha256?.isNotBlank() == true } } }
        val appServices = hosting.filter { it.service !in Service.HOSTING }
        BentoGroup(listOfNotNull(
            node.keystores.takeIf { it.isNotEmpty() }?.let { list ->
                val first = list.first()
                Bento(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, if (list.size == 1) "Keystore" else "Keystores", "${list.size}",
                    line = listOfNotNull(first.name, first.expiryLine(now)?.first).joinToString(" · "),
                    dots = if (keyDots) listOf(Tint.ENV to "SHA-256 kept") else emptyList(),
                ) { state.push(Screen.KeystoreView(first.id)) }
            },
            node.envFiles.takeIf { it.isNotEmpty() }?.let { list ->
                val values = list.sumOf { it.entries.size }
                Bento(Service.ENV.icon(), Service.ENV.tint, "Env files", "${list.size}", line = "$values ${if (values == 1) "value" else "values"}") { state.openPlaceOf(list) }
            },
            node.apiKeys.takeIf { it.isNotEmpty() }?.let { list ->
                Bento(Icons.Rounded.Key, Tint.API, "API keys", "${list.size}") { state.push(Screen.ApiKeyView(list.first().id)) }
            },
            node.actions.takeIf { it.isNotEmpty() }?.let { list ->
                Bento(Brands.GitHub, Service.GITHUB.tint, "Code", "${list.sumOf { it.entries.size }}", line = "Actions values") { state.openPlaceOf(list) }
            },
            hosting.filter { it.service in Service.HOSTING }.flatMap { it.sets }.takeIf { it.isNotEmpty() }?.let { list ->
                Bento(Icons.Rounded.Cloud, Tint.CLOUD, "Hosting", "${list.sumOf { it.entries.size }}", line = "values") { state.openPlaceOf(list) }
            },
        ))
        if (appServices.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Extension, Tint.CLOUD, "Services")
            BentoSquares(appServices.map { h ->
                val values = h.sets.sumOf { it.entries.size }
                Bento(h.sets.firstOrNull()?.symbol() ?: h.service.icon(), h.service.tint, h.label, "$values", line = h.name.takeIf { !it.equals(h.label, true) }) { state.openPlaceOf(h.sets) }
            }, perRow = 2)
        }
        Spacer(Modifier.height(8.dp))
        if (!node.listed && repo.isNotBlank()) QuickActions(Tint.PROJECT, listOf(
            QuickAction(Icons.Rounded.Add, "List this repo", "Items name this repo, but the project doesn't list it") {
                state.vault.saveProject(p.withRepos(p.allRepos + repo))
            },
        ))

        // Where it sits: Project › this app.
        PathBar(appSteps(state, p, node))

        // What it is built for, and what each platform usually keeps: its config file, what signs it.
        PlatformSection(state, p, node, onHosting = { addKinds = HOSTING_KINDS })

        // Each section is one place its values live, always in this order: code, hosting, services, computer.
        // 1. Code: GitHub Actions secrets and variables of its repo.
        if (repo.isNotBlank()) {
            LayerHeader(Icons.Rounded.Code, Service.GITHUB.tint, "Code", "what the builds use")
            ActionsCard(state, repo, projectId, node.actions)
        } else {
            LayerHeader(Icons.Rounded.Code, Service.GITHUB.tint, "Code", "no repo yet")
            Group { row { LinkRow(Brands.GitHub, Tint.NEUTRAL, "Link a repo", "For its GitHub Actions secrets and variables") { editing = true } } }
        }

        // 2. Hosting: where it runs, on Vercel, Netlify or Cloudflare. Vercel projects found but not linked sit here too, marked as such.
        val vercelHosting = hosting.filter { it.service == Service.VERCEL }
        val otherHosting = hosting.filter { it.service != Service.VERCEL && it.service in Service.HOSTING }
        val services = hosting.filter { it.service !in Service.HOSTING }
        LayerHeader(Icons.Rounded.Cloud, Service.VERCEL.tint, "Hosting", "where it runs") { SectionAction(Icons.Rounded.Add, "Add hosting", Service.VERCEL.tint) { addKinds = HOSTING_KINDS } }
        vercelHosting.forEach { h -> HostingCard(state, h, projectId, repo, h.liveIn(live)) }
        val found = live.filter { v -> repo.isNotBlank() && v.repo.equals(repo, true) && !p.hasVercel(v.name) && vercelHosting.none { it.name.equals(v.name, true) } }
        VercelSuggestions(state, p, found, inside = true)
        otherHosting.forEach { h -> HostingCard(state, h, projectId, repo) }
        if (vercelHosting.isEmpty() && otherHosting.isEmpty() && found.isEmpty()) SoftNote("Not hosted anywhere yet.", Tint.CLOUD, Icons.Rounded.Cloud)

        // 3. Services it uses: Firebase, Supabase, Neon, a Windows app, any other service's config.
        LayerHeader(Icons.Rounded.Extension, Tint.CLOUD, "Services", "what it connects to") { SectionAction(Icons.Rounded.Add, "Add a service", Tint.CLOUD) { addKinds = SERVICE_KINDS } }
        services.forEach { h -> HostingCard(state, h, projectId, repo) }
        if (services.isEmpty()) SoftNote("No services yet.", Tint.CLOUD, Icons.Rounded.Extension)

        // 4. On the computer.
        LayerHeader(Icons.Rounded.Computer, Service.ENV.tint, "Computer", "local config files") { SectionAction(Icons.Rounded.Add, "Add a config file", Service.ENV.tint) { state.push(Screen.EnvEdit(null, Service.ENV.id, projectId, repo)) } }
        EnvFilesCards(state, node.envFiles, projectId, repo)
        if (node.envFiles.isEmpty()) SoftNote("No config files yet: a .env, local.properties or .xcconfig.", Service.ENV.tint, Icons.Rounded.Description)

        // 5. Its source code, zipped, in the cloud only.
        SourceSection(state, p, node.id, node.name)

        if (node.sets.isNotEmpty()) KeyMapLink(state, remember(node.sets) { KeyMap.build(node.sets) }, node.sets, node.name)
        if (node.apiKeys.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Key, Tint.API, "Keys", "API keys and tokens")
            node.apiKeys.forEach { a -> ApiKeyCard(state, a, now) }
        }
        if (node.keystores.isNotEmpty()) {
            LayerHeader(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Signing", "keystores, certificates and profiles")
            node.keystores.forEach { ks -> KeystoreCard(state, ks, now) }
        }
        // Last on the page, under the keys that sign it: what the repo last released.
        if (repo.isNotBlank()) LatestReleaseSection(state, repo)
        Spacer(Modifier.height(24.dp))
    }

    if (showAdd) AddDevSheet(state, projectId, repo) { showAdd = false }
    addKinds?.let { kinds -> AddServiceSheet(state, kinds, projectId, repo) { addKinds = null } }
    if (editing) AppEditSheet(state, p, node, tree, live.filter { p.hasVercel(it.name) || it.repo.equals(repo, true) && repo.isNotBlank() }.map { it.name }) { editing = false }
    if (confirmRemove) {
        val what = if (owned) "Only the app goes" else "Only the repo leaves the project's list"
        ConfirmDelete(
            "Remove ${node.name} from ${p.name}?",
            "$what. ${if (node.isEmpty) "Nothing is in it." else "Its ${node.count} items stay in ${p.name}."}",
            confirm = "Remove",
            onCancel = { confirmRemove = false },
        ) {
            if (owned) {
                // Its items fall back to their repo, or to Shared.
                untag(state, node)
                val others = p.apps.filter { it.id != node.id }
                val keepRepo = others.any { it.repo.equals(repo, true) }
                state.dropCloudFiles(p.sourceFiles(node.id))
                state.vault.saveProject(p.copy(apps = others, sources = p.sources - node.id).withRepos(if (keepRepo || repo.isBlank()) p.allRepos else p.allRepos.filterNot { it.equals(repo, true) }))
            } else {
                state.vault.saveProject(p.withRepos(p.allRepos.filterNot { it.equals(repo, true) }))
            }
            confirmRemove = false
            state.pop()
            state.say(scope, "Removed ${node.name}")
        }
    }
}

/** Puts every item of [node] in [appId] (or "" to place them by repo again). */
private fun tagAll(state: AppState, node: AppNode, appId: String) {
    node.sets.filter { it.app != appId }.forEach { state.vault.saveEnv(it.copy(app = appId)) }
    node.keystores.filter { it.app != appId }.forEach { state.vault.saveKeystore(it.copy(app = appId)) }
    node.apiKeys.filter { it.app != appId }.forEach { state.vault.saveApiKey(it.copy(app = appId)) }
}

private fun untag(state: AppState, node: AppNode) = tagAll(state, node, "")

/**
 * Adds an app to [p] (node null) or edits one: its name, its repo, and the Vercel projects that
 * host it ([vercelNames] are the ones to choose from). An app a repo made by itself becomes the
 * user's own when edited, and keeps everything in it.
 */
@Composable
fun AppEditSheet(state: AppState, p: ProjectItem, node: AppNode?, tree: ProjectTree?, vercelNames: List<String>, onDismiss: () -> Unit) {
    val app = node?.app
    var name by remember { mutableStateOf(app?.name ?: "") }
    var repo by remember { mutableStateOf(app?.repo ?: "") }
    var vercel by remember { mutableStateOf(app?.vercel ?: emptyList()) }
    val scope = rememberCoroutineScope()
    val choices = (vercelNames + vercel + p.vercel).distinctBy { it.lowercase() }
    KitSheet(if (app == null) "New app" else "Edit ${app.name}", Tint.PROJECT, Icons.Rounded.Apps, onDismiss) { close ->
        VaultTextField(name, { name = it }, "Name", Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(12.dp))
        VaultTextField(repo, { repo = it.trim() }, "GitHub repo (owner/name), optional", Modifier.fillMaxWidth(), singleLine = true)
        val repos = p.allRepos.filterNot { it.equals(repo, true) }
        if (repos.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            ChipRow { repos.forEach { r -> Chip(r, onClick = { repo = r; if (name.isBlank()) name = r.substringAfter('/') }) } }
        }
        if (choices.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("HOSTED ON VERCEL", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            ChipRow {
                choices.forEach { v ->
                    val on = vercel.any { it.equals(v, true) }
                    Chip(v, selected = on, onClick = { vercel = if (on) vercel.filterNot { it.equals(v, true) } else vercel + v })
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        MainButton(if (app == null) "Add app" else "Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank() && (repo.isBlank() || '/' in repo)) {
            val id = app?.id?.takeIf { p.ownsApp(it) } ?: app?.id ?: ("app-" + kotlin.random.Random.nextLong().toULong().toString(16))
            val saved = ProjectApp(id, name.trim(), repo, vercel.distinctBy { it.lowercase() }, app?.iconId ?: "")
            val apps = if (p.apps.any { it.id == id }) p.apps.map { if (it.id == id) saved else it } else p.apps + saved
            // A repo the app moved off leaves the list when no other app uses it; a new one joins it.
            val old = app?.repo ?: ""
            var repos = p.allRepos
            if (old.isNotBlank() && !old.equals(repo, true) && apps.none { it.id != id && it.repo.equals(old, true) }) repos = repos.filterNot { it.equals(old, true) }
            if (repo.isNotBlank() && repos.none { it.equals(repo, true) }) repos = repos + repo
            // Linking a Vercel project here also connects it to the project.
            val connected = (p.vercel + saved.vercel).distinctBy { it.lowercase() }
            state.vault.saveProject(p.copy(apps = apps, vercel = connected).withRepos(repos))
            // Everything that was in the app stays in it, whatever its repo now is.
            if (node != null) tagAll(state, node, id)
            close { state.say(scope, if (app == null) "Added ${saved.name}" else "Saved ${saved.name}") }
        }
    }
}

/** The live Vercel project a hosting node stands for, if it is one. */
fun HostingNode.liveIn(live: List<com.arkhins.akashic.sync.VercelProject>) =
    if (service == Service.VERCEL) live.firstOrNull { it.name.equals(name, ignoreCase = true) } else null
