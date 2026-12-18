package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.SkeletonRows
import com.arkhins.akashic.ui.components.sinkAway
import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.sync.GitHubBranch
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.sync.GitHubClient
import com.arkhins.akashic.sync.GitHubException
import com.arkhins.akashic.sync.GitHubRelease
import com.arkhins.akashic.sync.ReleaseMark
import androidx.compose.material.icons.rounded.NewReleases
import com.arkhins.akashic.sync.GitHubRepo
import com.arkhins.akashic.sync.GitHubState
import com.arkhins.akashic.sync.RepoReach
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.allRepos

/** The account's repos as read from GitHub, shared by the Repos page and the import page. */
@Stable
class RepoLoad {
    var repos by mutableStateOf<List<GitHubRepo>?>(null)
    var error by mutableStateOf<String?>(null)
    /** An organisation held repos back until the token is authorised for it (single sign-on). */
    var hidden by mutableStateOf(false)
    /** The account has more repos than were read. */
    var more by mutableStateOf(false)
    var round by mutableStateOf(0)
    /** Each repo's latest release by lower-case owner/name, read after the list; empty until then. */
    var releases by mutableStateOf<Map<String, ReleaseMark>>(emptyMap())

    fun reload() { repos = null; round++ }

    /** A repo looked up by name goes on top of the list. */
    fun put(found: GitHubRepo) {
        repos = listOf(found) + repos.orEmpty().filter { !it.fullName.equals(found.fullName, ignoreCase = true) }
        error = null
    }
}

@Composable
fun rememberRepos(state: AppState, releases: Boolean = false): RepoLoad {
    // Kept on the app and read on the app: leaving while it loads doesn't lose the list.
    val load = remember { state.repoLoads.getOrPut(releases) { RepoLoad() } }
    LaunchedEffect(load.round) {
        state.run("github-repos:$releases") {
            val token = state.github.token()
            val client = state.github.client
            if (token == null || client == null) { load.error = "Sign in to GitHub first."; return@run }
            load.error = null
            try {
                val all = client.repos(token)
                load.repos = all.repos; load.hidden = all.hidden; load.more = all.more
                state.github.keepRepos(all.repos)
            } catch (e: GitHubException) { load.error = e.message }
            // The release marks are extra: when GitHub won't give them the list still stands.
            if (releases && load.error == null) {
                try { load.releases = client.latestReleases(token) } catch (_: GitHubException) {}
            }
            state.github.refreshAccess()
        }
    }
    return load
}

/** Why some repos may be missing from the list, when that's so. */
@Composable
fun RepoNotes(state: AppState, load: RepoLoad) {
    val gh by state.github.state.collectAsState()
    when ((gh as? GitHubState.SignedIn)?.reach) {
        RepoReach.PUBLIC_ONLY -> SoftNote("This token can't see private repos. Change it on the GitHub page.", Tint.DANGER, Icons.Rounded.Lock)
        RepoReach.SELECTED -> SoftNote("A fine-grained token: only the repos picked for it show here.", Tint.NEUTRAL, Icons.Rounded.Info)
        else -> {}
    }
    if (load.hidden) SoftNote("An organisation is holding its repos back. Authorise this token for it on github.com (single sign-on).", Tint.API, Icons.Rounded.Lock)
    if (load.more) SoftNote("Showing the ${load.repos.orEmpty().size} most recent. Add an older one by name with the plus.", Tint.NEUTRAL, Icons.Rounded.Info)
}

/** The sign-in's repos for suggestions while typing; empty when signed out or offline. */
@Composable
fun rememberKnownRepos(state: AppState): List<GitHubRepo> {
    var known by remember { mutableStateOf<List<GitHubRepo>>(emptyList()) }
    LaunchedEffect(Unit) {
        state.github.load()
        known = state.github.knownRepos().orEmpty()
    }
    return known
}

/** Up to [max] repos matching what's typed, most recently updated first, without those in [skip]. */
fun repoMatches(known: List<GitHubRepo>, typed: String, skip: Collection<String> = emptyList(), max: Int = 6): List<GitHubRepo> {
    val t = typed.trim().removePrefix("https://").removePrefix("github.com/").removeSuffix(".git").trimStart('/').lowercase()
    val taken = skip.map { it.lowercase() }.toSet()
    return known.asSequence()
        .filter { it.fullName.lowercase() !in taken && it.fullName.lowercase() != t }
        .filter { t.isEmpty() || it.fullName.lowercase().contains(t) }
        .take(max).toList()
}

/** Matching repos as chips under a repo field; a tap fills it in. */
@Composable
fun RepoSuggestions(matches: List<GitHubRepo>, modifier: Modifier = Modifier, onPick: (GitHubRepo) -> Unit) {
    if (matches.isEmpty()) return
    ChipRow(modifier) {
        matches.forEach { r -> Chip(r.fullName, onClick = { onPick(r) }) }
    }
}

/** The projects that hold each repo, by lower-case owner/name. */
fun repoHolders(projects: List<ProjectItem>): Map<String, List<ProjectItem>> =
    projects.flatMap { p -> p.allRepos.map { it.lowercase() to p } }.groupBy({ it.first }, { it.second })

/** "2026-12-01T10:00:00Z" as "1 Dec 2026"; null when it can't be read. */
internal fun repoDate(iso: String): String? {
    val parts = iso.take(10).split('-').mapNotNull { it.toIntOrNull() }
    if (parts.size != 3 || parts[1] !in 1..12) return null
    val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[parts[1] - 1]
    return "${parts[2]} $month ${parts[0]}"
}

/**
 * Every repo the GitHub sign-in can see, whether a project uses it or not: how many are private
 * and how many sit in a project, and each repo's own sheet to open it or add it to a project.
 */
@Composable
fun GitHubReposScreen(state: AppState) {
    val projects by state.vault.projects.collectAsState()
    val load = rememberRepos(state, releases = true)
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    /** True shows only repos with a release. */
    var released by remember { mutableStateOf(false) }
    /** Null shows every repo, true the private ones, false the public ones. */
    var onlyPrivate by remember { mutableStateOf<Boolean?>(null) }
    /** Null shows every repo, true those in a project, false those in none. */
    var inProject by remember { mutableStateOf<Boolean?>(null) }
    var adding by remember { mutableStateOf<List<String>?>(null) }
    var byName by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val holders = remember(projects) { repoHolders(projects) }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.CreateNewFolder, "Import repos") { state.push(Screen.GitHubImport) }
            ToolbarAction(Icons.Rounded.Add, "Add by name") { byName = true }
            RefreshAction { load.reload() }
        }
        DetailHeader("GitHub", "Repos", null, GH) { TintTile(Brands.GitHub, GH, 84.dp) }
        val list = load.repos
        when {
            load.error != null -> SoftNote(load.error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> SkeletonRows()
            list.isEmpty() -> SoftNote("No repos on this account.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                val privates = list.count { it.private }
                val used = list.count { holders[it.fullName.lowercase()] != null }
                StatTiles(listOf(
                    Stat(Brands.GitHub, GH, "${list.size}", "Repos"),
                    Stat(Icons.Rounded.Lock, Tint.API, "$privates", "Private"),
                    Stat(Icons.Rounded.Folder, Tint.PROJECT, "$used", "In projects"),
                ))
                RepoNotes(state, load)
                VaultTextField(filter, { filter = it }, "Search repos", FormPadding.padding(top = 8.dp, bottom = 8.dp).sinkAway())
                ChipRow(FormPadding.padding(bottom = 8.dp)) {
                    Chip("All", selected = onlyPrivate == null && inProject == null, onClick = { onlyPrivate = null; inProject = null })
                    Chip("Private", selected = onlyPrivate == true, onClick = { onlyPrivate = if (onlyPrivate == true) null else true })
                    Chip("Public", selected = onlyPrivate == false, onClick = { onlyPrivate = if (onlyPrivate == false) null else false })
                    Chip("In a project", selected = inProject == true, onClick = { inProject = if (inProject == true) null else true })
                    Chip("Not in one", selected = inProject == false, onClick = { inProject = if (inProject == false) null else false })
                    if (load.releases.isNotEmpty()) Chip("Released", selected = released, onClick = { released = !released })
                }
                val shown = list.filter { r ->
                    (onlyPrivate == null || r.private == onlyPrivate) &&
                        (inProject == null || (holders[r.fullName.lowercase()] != null) == inProject) &&
                        (filter.isBlank() || r.fullName.contains(filter.trim(), ignoreCase = true)) &&
                        (!released || load.releases[r.fullName.lowercase()] != null)
                }
                Group {
                    shown.forEach { r -> row { RepoRow(r, holders[r.fullName.lowercase()].orEmpty(), load.releases[r.fullName.lowercase()]) { state.push(Screen.GitHubRepoView(r.fullName)) } } }
                }
                if (shown.isEmpty()) SoftNote("No repo matches.", Tint.NEUTRAL)
            }
        }
    }

    adding?.let { picked ->
        ImportTargetSheet(state, picked, list = load.repos.orEmpty(), projects = projects, onDismiss = { adding = null }) { message ->
            adding = null
            state.say(scope, message)
        }
    }
    if (byName) RepoByNameSheet(state, onDismiss = { byName = false }) { found -> load.put(found); state.push(Screen.GitHubRepoView(found.fullName)) }
}

/** One repo: private or public at a glance, its name and owner, and the projects it's in. */
@Composable
internal fun RepoRow(r: GitHubRepo, holders: List<ProjectItem>, release: ReleaseMark? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(if (r.private) Icons.Rounded.Lock else Brands.GitHub, if (r.private) Tint.API else GH, 40.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.fullName.substringBefore('/'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (release != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NewReleases, null, Modifier.size(14.dp), tint = RELEASE.ink)
                Text(
                    listOfNotNull(release.tag, repoDate(release.publishedAt)).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = RELEASE.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp),
                )
            }
            if (holders.isNotEmpty()) ChipRow(Modifier.padding(top = 4.dp)) { holders.forEach { Chip(it.name, Tint.PROJECT) } }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

/**
 * One repo: private or public, when it changed, its branches (the default first, protected ones
 * marked, each opening on GitHub), and the projects it's in.
 */
@Composable
fun GitHubRepoScreen(state: AppState, fullName: String) {
    val projects by state.vault.projects.collectAsState()
    var repo by remember(fullName) { mutableStateOf<GitHubRepo?>(null) }
    var branches by remember(fullName) { mutableStateOf<List<GitHubBranch>?>(null) }
    var releases by remember(fullName) { mutableStateOf<List<GitHubRelease>?>(null) }
    var error by remember(fullName) { mutableStateOf<String?>(null) }
    var round by remember(fullName) { mutableStateOf(0) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable(fullName) { mutableStateOf("") }
    var adding by remember(fullName) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val holders = remember(projects, fullName) { repoHolders(projects)[fullName.lowercase()].orEmpty() }

    LaunchedEffect(fullName, round) {
        val token = state.github.token()
        val client = state.github.client
        if (token == null || client == null) { error = "Sign in to GitHub first."; return@LaunchedEffect }
        error = null
        try {
            val r = client.repo(token, fullName)
            repo = r
            branches = client.branches(token, r.fullName).sortedWith(compareBy({ it.name != r.defaultBranch }, { it.name.lowercase() }))
            releases = try { client.releases(token, r.fullName) } catch (_: GitHubException) { emptyList() }
        } catch (e: GitHubException) { error = e.message }
    }

    val r = repo
    val tint = if (r?.private == true) Tint.API else GH
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on GitHub") { runCatching { uri.openUri("https://github.com/$fullName") } }
            ToolbarAction(Icons.Rounded.CreateNewFolder, "Add to a project") { adding = true }
            RefreshAction { repo = null; branches = null; releases = null; round++ }
        }
        DetailHeader(fullName.substringBefore('/'), fullName.substringAfter('/'), r?.description?.takeIf { it.isNotBlank() }, tint) {
            TintTile(if (r?.private == true) Icons.Rounded.Lock else Brands.GitHub, tint, 84.dp)
        }
        if (r != null) ChipRow(FormPadding.padding(bottom = 8.dp)) {
            if (r.private) Chip("Private", Tint.API) else Chip("Public", Tint.ENV)
            repoDate(r.updatedAt)?.let { Chip("Updated $it") }
        }
        val list = branches
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> SkeletonRows()
            else -> {
                StatTiles(listOf(
                    Stat(Icons.Rounded.AccountTree, GH, "${list.size}", if (list.size == 1) "Branch" else "Branches"),
                    Stat(Icons.Rounded.NewReleases, RELEASE, releases?.let { "${it.size}${if (it.size >= GitHubClient.RELEASES_READ) "+" else ""}" } ?: "…", if (releases?.size == 1) "Release" else "Releases"),
                    Stat(Icons.Rounded.Folder, Tint.PROJECT, "${holders.size}", if (holders.size == 1) "Project" else "Projects"),
                ))
                if (holders.isNotEmpty()) {
                    // Where it sits in Akashic: Project › App. The app is this repo, so the path ends on it;
                    // only a repo no app holds is named after the project.
                    LayerHeader(Icons.Rounded.Folder, Tint.PROJECT, if (holders.size == 1) "In Akashic" else "In ${holders.size} projects")
                    holders.forEach { p ->
                        val node = rememberTree(state, p.id)?.appFor(fullName)
                        PathBar(if (node != null) appSteps(state, p, node) else listOf(appSteps(state, p, null).first(), PathStep(Brands.GitHub, fullName.substringAfter('/'), GH)))
                    }
                }
                ReleasesSection(r?.fullName ?: fullName, releases, more = (releases?.size ?: 0) >= GitHubClient.RELEASES_READ)
                RepoChecksSection(state, r?.fullName ?: fullName, holders)
                LayerHeader(Icons.Rounded.AccountTree, GH, "Branches")
                if (list.size > 8) VaultTextField(filter, { filter = it }, "Search branches", FormPadding.padding(bottom = 8.dp).sinkAway())
                val shown = list.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
                Group {
                    shown.forEach { b -> row { BranchRow(b, b.name == r?.defaultBranch) { runCatching { uri.openUri("https://github.com/$fullName/tree/" + b.name) } } } }
                }
                if (list.isEmpty()) SoftNote("No branches yet: the repo is empty.", Tint.NEUTRAL, Icons.Rounded.Info)
                else if (shown.isEmpty()) SoftNote("No branch matches.", Tint.NEUTRAL)
            }
        }
    }
    if (adding) {
        ImportTargetSheet(state, listOf(fullName), list = listOfNotNull(repo), projects = projects, onDismiss = { adding = false }) { message ->
            adding = false
            state.say(scope, message)
        }
    }
}

/** A branch: its tile, its name in code type, the commit it's on, and Default or Protected. */
@Composable
private fun BranchRow(b: GitHubBranch, default: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(Icons.Rounded.AccountTree, if (default) GH else Tint.NEUTRAL, 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(b.name, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b.sha.isNotBlank()) Text(b.sha.take(7), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (default) Chip("Default", GH)
        if (b.protected) Icon(Icons.Rounded.Shield, "Protected", Modifier.padding(start = 6.dp).size(20.dp), tint = Tint.ENV.ink)
    }
}
