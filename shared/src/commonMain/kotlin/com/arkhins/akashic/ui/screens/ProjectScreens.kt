package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.fillMaxHeight
import com.arkhins.akashic.ui.components.BentoWide
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.Bento
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Apps
import com.arkhins.akashic.dev.withVercel
import com.arkhins.akashic.vault.hasVercel
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Cloud
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Stat
import androidx.compose.material.icons.automirrored.rounded.Notes
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.Service
import androidx.compose.runtime.mutableStateListOf
import com.arkhins.akashic.vault.allRepos
import com.arkhins.akashic.vault.withRepos
import com.arkhins.akashic.vault.sourceFiles
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.Close
import com.arkhins.akashic.ui.components.Brands

import com.arkhins.akashic.ui.components.IconChooserRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.StatStrip
import androidx.compose.material.icons.rounded.Token
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontFamily
import com.arkhins.akashic.ui.components.ItemIcon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.KeyRow
import com.arkhins.akashic.dev.countLine
import com.arkhins.akashic.dev.placeTitle
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.fullName
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.dev.ProjectTrees

/** "https://github.com/owner/name.git", "git@github.com:owner/name" or "owner/name" → "owner/name". */
fun normalizeRepo(input: String): String {
    var s = input.trim().removeSuffix("/").removeSuffix(".git")
    s = s.substringAfter("github.com/", s).substringAfter("github.com:", s)
    val parts = s.split('/').filter { it.isNotBlank() }
    return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else s
}

@Composable
fun ProjectViewScreen(state: AppState, id: String) {
    val projects by state.vault.projects.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val allKeys by state.vault.apiKeys.collectAsState()
    val p = projects.firstOrNull { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { state.popIf(Screen.ProjectView(id)) }; return }
    // The whole project as a tree: repos with what's under each, then what spans the project.
    val projectIds = projects.map { it.id }.toSet()
    val loose = envs.count { it.projectId !in projectIds } + keystores.count { it.projectId !in projectIds } + allKeys.count { it.projectId !in projectIds }
    var showAdd by remember { mutableStateOf(false) }
    var showLink by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val now = remember { nowMillis() }
    val live = rememberVercelProjects(state)
    // The whole project as subfolders: its apps, each with its repo, hosting and files, then what they share.
    val linked = remember(live, p) { live.filter { p.hasVercel(it.name) }.map { it.name to it.repo } }
    val tree = remember(p, envs, keystores, allKeys, linked, live) {
        ProjectTrees.build(p, envs, keystores, allKeys, linked.associate { it.first.lowercase() to it.second }, live.associate { it.id to it.name })
    }
    val sharedCloud = remember(tree, linked) { ProjectTrees.withVercel(tree.shared.cloud, tree.sharedVercel(linked)) }
    var newApp by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    // Adding from the project page files into the project as a whole, not an app.
    LaunchedEffect(id) { state.addingTo = null }
    val total = tree.sets.size + tree.keystores.size + tree.apiKeys.size

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Add, "Add to this project") { showAdd = true }
            if (loose > 0) ToolbarAction(Icons.Rounded.Link, "Link saved items") { showLink = true }
            ToolbarAction(Icons.Rounded.AccountTree, "Project map") { state.push(Screen.ProjectMap(id)) }
            ToolbarAction(Icons.Rounded.Edit, "Edit project") { state.push(Screen.ProjectEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete project", danger = true) { confirmDelete = true }
        }
        DetailHeader("Project", p.name, when (tree.apps.size) { 0 -> "No apps yet"; 1 -> tree.apps[0].name; else -> "${tree.apps.size} apps" }, Tint.PROJECT) {
            HeaderTile(state, p.iconId, p.name, Tint.PROJECT, Icons.Rounded.Folder)
        }
        // The project at a glance: its apps big, what they hold beside them.
        val look = remember(p, tree.sets) { keyGrids(KeyMap.forProject(p, tree.sets), tree.sets).sumOf { (_, g) -> g.rows.count(g::needsLook) } }
        val values = tree.sets.sumOf { it.entries.size }
        BentoGroup(listOf(
            Bento(
                Icons.Rounded.Apps, Tint.PROJECT, if (tree.apps.size == 1) "App" else "Apps", "${tree.apps.size}",
                line = if (tree.apps.isEmpty()) "Add one for each site, API or mobile app" else null,
                dots = tree.apps.take(3).map { a -> Tint.PROJECT to listOfNotNull(a.name, a.repo.substringAfter('/').takeIf { it.isNotBlank() && !it.equals(a.name, true) }).joinToString(" · ") } +
                    if (tree.apps.size > 3) listOf(Tint.NEUTRAL to "${tree.apps.size - 3} more") else emptyList(),
            ) { when (tree.apps.size) { 0 -> newApp = true; 1 -> state.push(Screen.RepoView(id, tree.apps[0].id)); else -> sheet = "apps" } },
            Bento(
                Service.ENV.icon(), if (look > 0) Tint.DANGER else Tint.ENV, if (tree.sets.size == 1) "Value set" else "Value sets", "${tree.sets.size}",
                line = when { tree.sets.isEmpty() -> "None yet"; look == 0 -> "$values values · all in line"; look == 1 -> "1 needs a look"; else -> "$look need a look" },
            ) { if (tree.sets.isEmpty()) showAdd = true else state.push(Screen.KeyMapView(tree.sets.map { it.id }, p.name, p.id)) },
            Bento(Icons.Rounded.Key, Tint.API, if (tree.apiKeys.size == 1) "API key" else "API keys", "${tree.apiKeys.size}") {
                when (tree.apiKeys.size) { 0 -> showAdd = true; 1 -> state.push(Screen.ApiKeyView(tree.apiKeys[0].id)); else -> sheet = "keys" }
            },
            Bento(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, if (tree.keystores.size == 1) "Keystore" else "Keystores", "${tree.keystores.size}") {
                when (tree.keystores.size) { 0 -> showAdd = true; 1 -> state.push(Screen.KeystoreView(tree.keystores[0].id)); else -> sheet = "keystores" }
            },
        ))

        // Where each app lives: one tile per service, two to a row; a tap opens the app with all of it.
        val places = remember(tree, linked) {
            tree.apps.flatMap { a ->
                (if (a.actions.isNotEmpty()) listOf(Place(a.id, Service.GITHUB, "GitHub", a.repo, a.actions.sumOf { it.entries.size })) else emptyList()) +
                    ProjectTrees.withVercel(a.hosting, tree.vercelFor(a, linked)).map { h -> Place(a.id, h.service, h.label.ifBlank { h.service.label }, h.name, h.sets.sumOf { it.entries.size }) }
            }
        }
        LayerHeader(Icons.Rounded.Cloud, Tint.CLOUD, "Where it lives") { SectionAction(Icons.Rounded.Add, "Add an app", Tint.PROJECT) { newApp = true } }
        if (places.isEmpty()) SoftNote(if (tree.apps.isEmpty()) "No apps yet." else "Nothing connected yet. Open an app to add its hosting.", Tint.NEUTRAL, Icons.Rounded.Apps)
        places.chunked(2).forEach { pair ->
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { pl ->
                    BentoWide(Bento(
                        pl.service.icon(), pl.service.tint, pl.title, line = pl.name.ifBlank { "No name" },
                        chip = Tint.NEUTRAL to "${pl.values} ${if (pl.values == 1) "value" else "values"}",
                        picture = if (pl.service == Service.VERCEL) ({ d -> TintTile(Brands.Vercel, Tint.CLOUD, d) }) else if (pl.service == Service.GITHUB) ({ d -> TintTile(Brands.GitHub, Tint.CLOUD, d) }) else null,
                    ) { state.push(Screen.RepoView(id, pl.app)) }, Modifier.weight(1f).fillMaxHeight())
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        VercelSuggestions(state, p, live.filter { v ->
            !p.hasVercel(v.name) && p.allRepos.any { it.equals(v.repo, true) } &&
                tree.sets.none { it.serviceKind == Service.VERCEL && it.project.equals(v.name, true) }
        })

        val shared = tree.shared
        // What the apps share: shown only when there is something.
        if (sharedCloud.isNotEmpty() || shared.envFiles.isNotEmpty() || shared.apiKeys.isNotEmpty() || shared.keystores.isNotEmpty()) LayerHeader(Icons.Rounded.Public, Tint.NEUTRAL, "Shared", "used by every app")
        sharedCloud.forEach { h -> HostingCard(state, h, id, "", h.liveIn(live)) }
        EnvFilesCards(state, shared.envFiles, id, "")
        shared.apiKeys.forEach { a -> ApiKeyCard(state, a, now) }
        shared.keystores.forEach { ks -> KeystoreCard(state, ks, now) }


        if (p.notes.isNotEmpty()) { Section("Notes"); NotesCard(p.notes) }
        Spacer(Modifier.height(24.dp))
    }

    if (showAdd) AddDevSheet(state, projectId = id) { showAdd = false }
    when (sheet) {
        "apps" -> KitSheet("Apps", Tint.PROJECT, Icons.Rounded.Apps, { sheet = "" }) { close ->
            tree.apps.forEach { node -> AppCard(state, id, node, tree.vercelFor(node, linked)) }
        }
        "keys" -> KitSheet("API keys", Tint.API, Icons.Rounded.Key, { sheet = "" }) { _ ->
            tree.apiKeys.forEach { a -> ApiKeyCard(state, a, now) }
        }
        "keystores" -> KitSheet("Keystores", Tint.KEYSTORE, Icons.Rounded.VerifiedUser, { sheet = "" }) { _ ->
            tree.keystores.forEach { ks -> KeystoreCard(state, ks, now) }
        }
    }
    if (newApp) AppEditSheet(state, p, null, tree, live.filter { v -> p.allRepos.any { it.equals(v.repo, true) } || p.hasVercel(v.name) }.map { it.name }) { newApp = false }
    if (showLink) LinkExistingSheet(state, p) { showLink = false }
    if (confirmDelete) {
        ConfirmDelete(
            "Delete ${p.name}?",
            "Only the project goes. Its $total linked items stay in the vault, under Not in a project.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.dropCloudFiles(p.sourceFiles())
            state.vault.deleteProject(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${p.name}")
        }
    }
}

/** Link items that aren't in a project yet: tick them, then Link. */
@Composable
private fun LinkExistingSheet(state: AppState, p: ProjectItem, onDismiss: () -> Unit) {
    val projectIds = state.vault.projects.value.map { it.id }.toSet()
    val sets = state.vault.envFiles.value.filter { it.projectId !in projectIds }.ordered()
    val stores = state.vault.keystores.value.filter { it.projectId !in projectIds }
    val keys = state.vault.apiKeys.value.filter { it.projectId !in projectIds }
    val chosen = remember { mutableStateSetOf<String>() }
    val scope = rememberCoroutineScope()

    KitSheet("Link to ${p.name}", Tint.PROJECT, Icons.Rounded.Link, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fun flip(k: String) { if (k in chosen) chosen.remove(k) else chosen.add(k) }
            sets.forEach { s -> ChoiceRow(s.fullName(), listOf(s.scopeName(), s.countLine()).filter { it.isNotBlank() }.joinToString(" · "), "set:${s.id}" in chosen, s.serviceKind.tint, s.symbol()) { flip("set:${s.id}") } }
            keys.forEach { a -> ChoiceRow(a.title, listOf(a.kindLabel, a.service).filter { it.isNotBlank() }.distinct().joinToString(" · "), "api:${a.id}" in chosen, Tint.API, if (a.isToken) Icons.Rounded.Token else Icons.Rounded.VpnKey) { flip("api:${a.id}") } }
            stores.forEach { k -> ChoiceRow(k.name, k.summary(), "ks:${k.id}" in chosen, Tint.KEYSTORE, Icons.Rounded.VerifiedUser) { flip("ks:${k.id}") } }
        }
        Spacer(Modifier.height(18.dp))
        MainButton(if (chosen.isEmpty()) "Link" else "Link ${chosen.size}", Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty()) {
            sets.filter { "set:${it.id}" in chosen }.forEach { state.vault.saveEnv(it.copy(projectId = p.id)) }
            keys.filter { "api:${it.id}" in chosen }.forEach { state.vault.saveApiKey(it.copy(projectId = p.id)) }
            stores.filter { "ks:${it.id}" in chosen }.forEach { state.vault.saveKeystore(it.copy(projectId = p.id)) }
            val n = chosen.size
            close { state.say(scope, "Linked $n to ${p.name}") }
        }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
fun ProjectEditScreen(state: AppState, id: String?) {
    val existing = id?.let { i -> state.vault.projects.value.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    val repos = remember { mutableStateListOf(*(existing?.allRepos ?: emptyList()).ifEmpty { listOf("") }.toTypedArray()) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    fun repoOk(r: String) = r.isBlank() || Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+").matches(normalizeRepo(r))
    val allOk = repos.all(::repoOk)
    // Names already used by saved sets, offered as quick picks for a first project.
    val suggestions = if (existing == null) state.vault.envFiles.value.map { it.project }.filter { it.isNotBlank() && !it.contains('/') }.distinct().take(5) else emptyList()
    // The GitHub sign-in's repos, offered while a repo is typed.
    val known = rememberKnownRepos(state)

    Page(bottomBar = {
        MainButton("Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank() && allOk) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val saved = state.vault.saveProject(
                (existing ?: ProjectItem(name = "")).copy(name = name.trim(), notes = notes.trim(), iconId = iconId)
                    .withRepos(repos.filter { it.isNotBlank() }.map(::normalizeRepo))
            )
            state.pop()
            if (existing == null) state.push(Screen.ProjectView(saved.id))
            state.say(scope, "Saved ${saved.name}")
        }
    }) {
        TopBar({ state.pop() })
        DetailHeader(if (existing == null) "New project" else "Edit project", name.ifBlank { "Project" }, repos.firstOrNull { it.isNotBlank() }?.let(::normalizeRepo), Tint.PROJECT) {
            HeaderTile(state, iconId, name, Tint.PROJECT, Icons.Rounded.Folder) { iconId = it }
        }
        Group {
            row {
                FormRow(Icons.Rounded.Folder, Tint.PROJECT, "Name") {
                    BareField(name, { name = it }, "Akashic")
                    // Names already used by saved sets, a tap away.
                    if (suggestions.isNotEmpty() && name.isBlank()) FormChips { suggestions.forEach { s -> Chip(s, onClick = { name = s }) } }
                }
            }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
        Section("GitHub repos") { SectionAction(Icons.Rounded.Add, "Add another repo", Tint.PROJECT) { repos.add("") } }
        Group {
            repos.forEachIndexed { i, r ->
                row {
                    FormField(
                        com.arkhins.akashic.ui.components.Brands.GitHub, Tint.CLOUD, "Repository", r,
                        { v ->
                            repos[i] = v
                            // The first repo names a new project until a name is typed.
                            if (i == 0 && (name.isBlank() || name == normalizeRepo(r).substringAfter('/'))) name = normalizeRepo(v).substringAfter('/')
                        },
                        "owner/name, or its link", error = if (repoOk(r)) null else "Use owner/name",
                        trailing = if (repos.size > 1 || r.isNotEmpty()) {
                            { IconButton({ if (repos.size > 1) repos.removeAt(i) else repos[0] = "" }, Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "Remove", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
                        } else null,
                    )
                }
                // Repos this GitHub sign-in can see that match what's typed; the others in this project are left out.
                val matches = if (known.isEmpty() || (r.isNotBlank() && repoOk(r) && known.any { it.fullName.equals(normalizeRepo(r), ignoreCase = true) })) emptyList()
                    else repoMatches(known, r, skip = repos.filterIndexed { j, o -> j != i && o.isNotBlank() }.map(::normalizeRepo), max = if (r.isBlank()) 4 else 6)
                if (matches.isNotEmpty()) row {
                    RepoSuggestions(matches, Modifier.padding(start = 72.dp, end = 16.dp, top = 2.dp, bottom = 12.dp)) { picked ->
                        val old = repos[i]
                        repos[i] = picked.fullName
                        if (i == 0 && (name.isBlank() || name == normalizeRepo(old).substringAfter('/'))) name = picked.name
                    }
                }
            }
        }
    }
}

/** One service an app lives on, as a tile on the project page. */
private class Place(val app: String, val service: Service, val title: String, val name: String, val values: Int)
