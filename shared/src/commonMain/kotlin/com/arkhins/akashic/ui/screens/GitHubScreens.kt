package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.sinkAway
import com.arkhins.akashic.ui.components.SkeletonRows
import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.sync.RepoReach
import com.arkhins.akashic.sync.CliToken
import com.arkhins.akashic.sync.GitHubCli
import com.arkhins.akashic.sync.PullPlan
import com.arkhins.akashic.vault.RemoteValue
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.automirrored.rounded.Undo
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.ui.components.GridTile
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.sync.ActionsComparison
import com.arkhins.akashic.sync.ActionsScope
import com.arkhins.akashic.sync.DeviceCode
import com.arkhins.akashic.sync.GitHubException
import com.arkhins.akashic.sync.GitHubRepo
import com.arkhins.akashic.sync.GitHubState
import com.arkhins.akashic.sync.PushResult
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.sync.pushToGitHub
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.softCard
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.allRepos
import com.arkhins.akashic.vault.withRepos
import kotlinx.coroutines.launch

internal val GH = Tint.CLOUD

/** The GitHub line for a [GitHubState]. */
private fun GitHubState.line(): Pair<String, String> = when (this) {
    GitHubState.NotSetUp -> "GitHub" to "Not available here"
    GitHubState.SignedOut -> "GitHub" to "Not connected"
    is GitHubState.SignedIn -> "GitHub" to "Signed in as $login"
}

/** The GitHub row in a card, on the You tab and the Account page. */
@Composable
fun GitHubLinkRow(state: AppState) {
    val gh by state.github.state.collectAsState()
    val (title, line) = gh.line()
    if (gh == GitHubState.NotSetUp) LinkRow(Brands.GitHub, Tint.NEUTRAL, title, line)
    else LinkRow(Brands.GitHub, GH, title, line) { state.push(Screen.GitHub) }
}

/** GitHub as a tile on the You tab, saying how it is set now. */
@Composable
fun gitHubTile(state: AppState): GridTile {
    val gh by state.github.state.collectAsState()
    val (title, line) = gh.line()
    return GridTile(Brands.GitHub, if (gh == GitHubState.NotSetUp) Tint.NEUTRAL else GH, title, line) { state.push(Screen.GitHub) }
}

/** The services Akashic is signed in to, on the Account page: GitHub, Vercel, Neon and Supabase, each opening its own page. */
@Composable
fun ConnectedServices(state: AppState) {
    Section("Services")
    Group {
        row { GitHubLinkRow(state) }
        row { VercelLinkRow(state) }
        row { NeonLinkRow(state) }
        row { SupabaseLinkRow(state) }
        row { CloudflareLinkRow(state) }
        row { NetlifyLinkRow(state) }
        row { AwsLinkRow(state) }
        row { FirebaseLinkRow(state) }
    }
}

// ---- the GitHub page ----

@Composable
fun GitHubScreen(state: AppState) {
    val gh by state.github.state.collectAsState()
    LaunchedEffect(Unit) { state.github.load() }
    when (val g = gh) {
        GitHubState.NotSetUp -> GitHubNotSetUp(state)
        GitHubState.SignedOut -> GitHubSignIn(state)
        is GitHubState.SignedIn -> GitHubSignedIn(state, g)
    }
}

@Composable
private fun GitHubHeader(state: AppState, title: String, subtitle: String?) {
    TopBar({ state.pop() })
    DetailHeader("GitHub", title, subtitle, GH) { TintTile(Brands.GitHub, GH, 84.dp) }
}

@Composable
private fun GitHubNotSetUp(state: AppState) {
    Page {
        GitHubHeader(state, "Not available", null)
        SoftNote("There's no network here, so GitHub can't be reached.", Tint.NEUTRAL, Icons.Rounded.Info)
    }
}

/**
 * Signing in, three ways: the GitHub CLI's own sign-in (one tap on a computer that has gh), a
 * pasted token (what `gh auth token` prints, or a personal access token), or a code typed on
 * github.com when this build has a client ID.
 */
@Composable
private fun GitHubSignIn(state: AppState) {
    var code by remember { mutableStateOf<DeviceCode?>(null) }
    var starting by remember { mutableStateOf(false) }
    val busy = starting || state.isRunning("github-cli")
    var error by remember { mutableStateOf<String?>(null) }
    var tokenSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val haptics = LocalHapticFeedback.current
    val cli = state.platform.ghCli

    fun start() {
        if (busy) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        starting = true; error = null
        scope.launch {
            try { code = state.github.startSignIn() } catch (e: GitHubException) { error = e.message } finally { starting = false }
        }
    }

    /** On a computer: ask gh for its token and sign in with it. */
    fun useCli() {
        val ask = cli ?: return
        if (busy) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        error = null
        state.run("github-cli") {
            try {
                when (val t = ask()) {
                    CliToken.NoCli -> error = "The GitHub CLI (gh) isn't installed on this computer."
                    CliToken.SignedOut -> error = "The GitHub CLI isn't signed in. Run gh auth login, then try again."
                    is CliToken.Found -> when (val r = state.github.signInWithToken(t.token, "cli")) {
                        is SignInResult.Done -> state.say(state.appScope, "Signed in to GitHub as ${r.login}")
                        is SignInResult.Failed -> { error = r.message; state.say(state.appScope, r.message) }
                        else -> {}
                    }
                }
            } finally { }
        }
    }

    // Wait for the code to be entered; leaving the page stops the polling.
    val current = code
    LaunchedEffect(current) {
        if (current == null) return@LaunchedEffect
        when (val r = state.github.finishSignIn(current)) {
            is SignInResult.Done -> state.say(state.appScope, "Signed in to GitHub as ${r.login}")
            SignInResult.Expired -> { code = null; error = "The code ran out. Start again for a new one." }
            SignInResult.Denied -> { code = null; error = "The sign-in was turned down on GitHub." }
            is SignInResult.Failed -> { code = null; error = r.message }
        }
    }

    Page(bottomBar = when {
        current != null -> ({
            TextButton({ code = null }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
                Text("Cancel", style = MaterialTheme.typography.titleMedium)
            }
        })
        busy -> ({ GitHubBusy("One moment…") })
        else -> null
    }) {
        GitHubHeader(state, "Connect GitHub", "Repos, and Actions secrets and variables")
        if (current != null) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(GH).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("TYPE THIS CODE ON GITHUB", style = MaterialTheme.typography.labelSmall, color = GH.ink)
                Spacer(Modifier.height(10.dp))
                Text(
                    current.userCode,
                    style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 36.sp, letterSpacing = 2.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = GH.color)
                    Spacer(Modifier.width(10.dp))
                    Text("Waiting for GitHub", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            QuickActions(GH, listOf(
                QuickAction(Icons.Rounded.ContentCopy, "Copy code", current.userCode, Icons.Rounded.ContentCopy) {
                    state.platform.clipboard.copySecret(current.userCode, 0)
                    state.say(scope, "Code copied")
                },
                QuickAction(Icons.Rounded.Language, "Open GitHub", current.verificationUri.removePrefix("https://") + ": paste the code there and allow access", Icons.AutoMirrored.Rounded.OpenInNew) {
                    runCatching { uri.openUri(current.verificationUri) }
                },
            ))
        } else {
            QuickActions(GH, listOfNotNull(
                if (cli != null) QuickAction(Icons.Rounded.Terminal, "GitHub CLI", "Uses the account gh is signed in to on this computer") { useCli() } else null,
                QuickAction(Icons.Rounded.Key, "Token", "Paste what gh auth token prints, or a personal access token") { tokenSheet = true },
                if (cli == null) QuickAction(Icons.Rounded.Add, "New token", "Opens github.com to make a token with the repo scope", Icons.AutoMirrored.Rounded.OpenInNew) {
                    runCatching { uri.openUri(GitHubCli.NEW_TOKEN_URL) }
                } else null,
                if (state.github.deviceFlow) QuickAction(Icons.Rounded.Language, "Code", "Type a short code on github.com") { start() } else null,
            ))
            SoftNote("Stays encrypted on this device.", Tint.NEUTRAL, Icons.Rounded.Lock)
        }
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
    }
    if (tokenSheet) GitHubTokenSheet(state) { tokenSheet = false }
}

/** Paste a token: the GitHub CLI's, or a personal access token. GitHub is asked whose it is before it's kept. */
@Composable
private fun GitHubTokenSheet(state: AppState, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf("") }
    val busy = state.isRunning("github-token")
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun signIn() {
        if (busy || token.isBlank()) return
        error = null
        val typed = token
        state.run("github-token") {
            when (val r = state.github.signInWithToken(typed)) {
                is SignInResult.Done -> { state.say(state.appScope, "Signed in to GitHub as ${r.login}"); onDismiss() }
                is SignInResult.Failed -> { error = r.message; state.say(state.appScope, r.message) }
                else -> {}
            }
        }
    }
    KitSheet("GitHub token", GH, Icons.Rounded.Key, onDismiss) { _ ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PasswordField(token, { token = it; error = null }, "Token", error = error, onDone = { signIn() })
            // Where it comes from on a computer: the CLI's command, copied with a tap.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(GitHubCli.TOKEN_COMMAND, GH, onClick = {
                    state.platform.clipboard.copySecret(GitHubCli.TOKEN_COMMAND, 0)
                    state.say(scope, "Command copied")
                })
                Text("prints it on a computer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            MainButton(if (busy) "Checking…" else "Sign in", Modifier.fillMaxWidth(), enabled = !busy && token.isNotBlank()) { signIn() }
        }
    }
}

@Composable
private fun GitHubSignedIn(state: AppState, g: GitHubState.SignedIn) {
    var confirmSignOut by remember { mutableStateOf(false) }
    var accountsOpen by remember { mutableStateOf(false) }
    var tokenSheet by remember { mutableStateOf(false) }
    val how = state.github.signedInWith()
    val uri = LocalUriHandler.current
    // A sign-in kept before the app asked: find out now what it may see.
    LaunchedEffect(g.login) { state.github.refreshAccess() }
    val projects by state.vault.projects.collectAsState()
    val load = rememberRepos(state)
    Page {
        // The same shape as the Vercel page: who is signed in, then what the account holds.
        TopBar({ state.pop() }) {
            RefreshAction { load.reload() }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { accountsOpen = true }
        }
        DetailHeader("GitHub", g.name.ifBlank { g.login }, if (g.name.isNotBlank()) "@${g.login}" else null, GH) { TintTile(Brands.GitHub, GH, 84.dp) }
        ChipRow(FormPadding.padding(bottom = 8.dp)) {
            Chip("Connected", Tint.ENV)
            Chip(when (how) { "cli" -> "GitHub CLI"; "token" -> "Token"; else -> "Code" })
            when (g.reach) {
                RepoReach.ALL -> Chip("Private repos", Tint.ENV)
                RepoReach.PUBLIC_ONLY -> Chip("Public only", Tint.DANGER)
                RepoReach.SELECTED -> Chip("Selected repos", Tint.API)
                RepoReach.UNKNOWN -> {}
            }
        }
        when (g.reach) {
            RepoReach.PUBLIC_ONLY -> SoftNote("This token can't see private repos. It needs the repo scope.", Tint.DANGER, Icons.Rounded.Lock)
            RepoReach.SELECTED -> SoftNote("A fine-grained token reaches only the repos picked for it on github.com.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {}
        }
        if (g.reach != RepoReach.ALL) Group {
            row { LinkRow(Icons.Rounded.Key, GH, "Change token", "Paste a token that has the repo scope") { tokenSheet = true } }
            if (g.reach == RepoReach.PUBLIC_ONLY) row {
                LinkRow(Icons.Rounded.Add, GH, "New token", "Opens github.com to make one with the repo scope") { runCatching { uri.openUri(GitHubCli.NEW_TOKEN_URL) } }
            }
        }
        val repos = load.repos
        val holders = remember(projects) { repoHolders(projects) }
        val mine = repos?.filter { holders[it.fullName.lowercase()].orEmpty().isNotEmpty() }.orEmpty()
        when {
            load.error != null -> SoftNote(load.error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            repos == null -> SkeletonRows()
            else -> BentoGroup(listOf(
                Bento(
                    Icons.Rounded.Folder, Tint.PROJECT, if (repos.size == 1) "Repo" else "Repos", "${repos.size}",
                    dots = (mine.ifEmpty { repos }).take(3).map { Tint.PROJECT to it.fullName },
                ) { state.push(Screen.GitHubRepos) },
                Bento(Icons.Rounded.CreateNewFolder, Tint.ENV, "In projects", "${mine.size}", line = "Import repos") { state.push(Screen.GitHubImport) },
                Bento(Icons.Rounded.Lock, Tint.API, "Private", "${repos.count { it.private }}") { state.push(Screen.GitHubRepos) },
            ))
        }
        LayerHeader(Icons.Rounded.Key, Tint.API, "Access")
        BentoGroup(listOf(Bento(Icons.Rounded.Key, Tint.KEYSTORE, "SSH and signing keys", line = "Checked against the vault") { state.push(Screen.GitHubKeys) }))
        if (repos != null && load.error == null) {
            LayerHeader(Brands.GitHub, GH, "Repos", "in your projects") {
                SectionAction(Icons.Rounded.CreateNewFolder, "Import repos into a project", GH) { state.push(Screen.GitHubImport) }
            }
            if (mine.isEmpty()) SoftNote("None of these repos is in a project yet. The folder button imports them.", Tint.NEUTRAL, Icons.Rounded.Info)
            Group {
                mine.forEach { r -> row { RepoRow(r, holders[r.fullName.lowercase()].orEmpty()) { state.push(Screen.GitHubRepoView(r.fullName)) } } }
                row { LinkRow(Brands.GitHub, GH, "All repos", "Every repo this sign-in can see", value = "${repos.size}") { state.push(Screen.GitHubRepos) } }
            }
        }
    }
    if (tokenSheet) GitHubTokenSheet(state) { tokenSheet = false }
    if (accountsOpen) KeyAccountsSheet(state, state.github, "GitHub", Brands.GitHub, GH, "Token", "github", { accountsOpen = false }, { state.github.signInWithToken(it) }, { confirmSignOut = true }) { load.reload() }
    if (confirmSignOut) {
        ConfirmSheet(
            "Sign out of ${g.login}?",
            when (how) {
                "cli" -> "The sign-in is removed from this device. The GitHub CLI stays signed in."
                "token" -> "The token is removed from this device. It still works until you delete it on github.com."
                else -> "The sign-in is removed from this device. To revoke it fully, remove Akashic under Settings, Applications on github.com."
            },
            "Sign out", Icons.AutoMirrored.Rounded.Logout, danger = false, onCancel = { confirmSignOut = false },
        ) { confirmSignOut = false; state.github.signOut(); state.signedOutOf("github") }
    }
}

@Composable
private fun GitHubBusy(text: String) {
    Row(Modifier.fillMaxWidth().height(54.dp).softCard(GH, CircleShape), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = GH.color)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ---- import repos ----

private enum class Target { EACH, NEW, EXISTING }

@Composable
fun GitHubImportScreen(state: AppState) {
    val projects by state.vault.projects.collectAsState()
    val load = rememberRepos(state)
    val repos = load.repos
    val error = load.error
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    /** Null shows every repo, true the private ones, false the public ones. */
    var onlyPrivate by remember { mutableStateOf<Boolean?>(null) }
    var byName by remember { mutableStateOf(false) }
    val picked = remember { mutableStateListOf<String>() }
    var choosing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    /** The projects that already hold each repo, by lower-case owner/name. */
    val holders = remember(projects) { repoHolders(projects) }

    Page(bottomBar = {
        MainButton(
            if (picked.isEmpty()) "Pick repos to add" else "Add ${picked.size} ${if (picked.size == 1) "repo" else "repos"}",
            Modifier.fillMaxWidth(), enabled = picked.isNotEmpty(),
        ) { choosing = true }
    }) {
        TopBar({ state.pop() }) {
            com.arkhins.akashic.ui.components.ToolbarAction(Icons.Rounded.Add, "Add by name") { byName = true }
            RefreshAction { load.reload() }
        }
        DetailHeader("GitHub", "Import repos", "Any repo, in a project or not", GH) { TintTile(Icons.Rounded.CreateNewFolder, GH, 84.dp) }
        val list = repos
        when {
            error != null -> SoftNote(error, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> SkeletonRows()
            list.isEmpty() -> SoftNote("No repos on this account.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                val privates = list.count { it.private }
                RepoNotes(state, load)
                VaultTextField(filter, { filter = it }, "Search repos", FormPadding.padding(bottom = 8.dp).sinkAway())
                ChipRow(FormPadding.padding(bottom = 8.dp)) {
                    Chip("All · ${list.size}", selected = onlyPrivate == null, onClick = { onlyPrivate = null })
                    Chip("Private · $privates", selected = onlyPrivate == true, onClick = { onlyPrivate = true })
                    Chip("Public · ${list.size - privates}", selected = onlyPrivate == false, onClick = { onlyPrivate = false })
                }
                val shown = list.filter { (onlyPrivate == null || it.private == onlyPrivate) && (filter.isBlank() || it.fullName.contains(filter.trim(), ignoreCase = true)) }
                // Pick every repo shown at once, or let them all go.
                val allPicked = shown.isNotEmpty() && shown.all { it.fullName in picked }
                if (shown.isNotEmpty()) ChipRow(FormPadding.padding(bottom = 8.dp)) {
                    Chip(if (allPicked) "Clear ${shown.size}" else "Pick all ${shown.size}", GH, onClick = {
                        if (allPicked) picked.removeAll(shown.map { it.fullName }.toSet())
                        else shown.forEach { if (it.fullName !in picked) picked.add(it.fullName) }
                    })
                }
                Group {
                    shown.forEach { r ->
                        val inProjects = holders[r.fullName.lowercase()].orEmpty()
                        row {
                            val on = r.fullName in picked
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 60.dp)
                                    .clickable { if (on) picked.remove(r.fullName) else picked.add(r.fullName) }
                                    .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TintTile(if (r.private) Icons.Rounded.Lock else Brands.GitHub, if (r.private) Tint.API else GH, 36.dp)
                                Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                                    Text(r.fullName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                    if (inProjects.isNotEmpty()) ChipRow(Modifier.padding(top = 4.dp)) { inProjects.forEach { Chip(it.name, Tint.PROJECT) } }
                                    else if (r.description.isNotBlank()) Text(r.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                Checkbox(on, { if (on) picked.remove(r.fullName) else picked.add(r.fullName) })
                            }
                        }
                    }
                }
                if (shown.isEmpty()) SoftNote("No repo matches.", Tint.NEUTRAL)
            }
        }
    }

    if (byName) {
        RepoByNameSheet(state, onDismiss = { byName = false }) { found ->
            // On top of the list and ticked.
            load.put(found)
            if (found.fullName !in picked) picked.add(found.fullName)
        }
    }
    if (choosing) {
        ImportTargetSheet(state, picked.toList(), list = load.repos.orEmpty(), projects = projects, onDismiss = { choosing = false }) { message ->
            picked.clear()
            state.pop()
            state.say(scope, message)
        }
    }
}

/** A repo the list doesn't show (an older one, or an organisation's): typed as owner/name and looked up on GitHub. */
@Composable
internal fun RepoByNameSheet(state: AppState, onDismiss: () -> Unit, onFound: (GitHubRepo) -> Unit) {
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val known = rememberKnownRepos(state)
    KitSheet("Add by name", GH, Icons.Rounded.Add, onDismiss) { close ->
        fun find() {
            val client = state.github.client ?: return
            val token = state.github.token() ?: return
            if (busy || name.isBlank()) return
            busy = true; error = null
            scope.launch {
                try {
                    val found = client.repo(token, name)
                    close { onFound(found) }
                } catch (e: GitHubException) {
                    error = if (e.status == 404) "Not found, or this sign-in can't see it." else e.message
                } finally { busy = false }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VaultTextField(name, { name = it.trim(); error = null }, "owner/name", error = error, onDone = { find() })
            // What the sign-in already knows, a tap away.
            if (name.isNotBlank()) RepoSuggestions(repoMatches(known, name)) { r -> close { onFound(r) } }
            Spacer(Modifier.height(4.dp))
            MainButton(if (busy) "Looking…" else "Find", Modifier.fillMaxWidth(), enabled = !busy && name.isNotBlank()) { find() }
        }
    }
}

@Composable
internal fun ImportTargetSheet(
    state: AppState,
    picked: List<String>,
    list: List<GitHubRepo>,
    projects: List<ProjectItem>,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit,
) {
    var target by remember { mutableStateOf(if (picked.size == 1 || projects.isEmpty()) Target.NEW else Target.EACH) }
    var name by remember { mutableStateOf(if (picked.size == 1) list.firstOrNull { it.fullName == picked[0] }?.name ?: picked[0].substringAfter('/') else "") }
    var search by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var projectId by remember { mutableStateOf<String?>(null) }
    val count = "${picked.size} ${if (picked.size == 1) "repo" else "repos"}"

    KitSheet("Add $count", GH, Icons.Rounded.CreateNewFolder, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (picked.size > 1) ChoiceRow("A new project for each repo", "Named after the repo", target == Target.EACH, GH, Icons.Rounded.Add) { target = Target.EACH }
            ChoiceRow(if (picked.size > 1) "One new project" else "New project", "Holds the $count", target == Target.NEW, GH, Icons.Rounded.CreateNewFolder) { target = Target.NEW }
            if (target == Target.NEW) VaultTextField(name, { name = it }, "Project name")
            if (projects.isNotEmpty()) {
                ChoiceRow("Add to a project", "One you already have", target == Target.EXISTING, GH, Icons.Rounded.Folder) { target = Target.EXISTING }
            }
            if (target == Target.EXISTING) {
                VaultTextField(search, { search = it }, "Search projects")
                projects.filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }.sortedBy { it.name.lowercase() }.take(8).forEach { p ->
                    ChoiceRow(p.name, p.allRepos.joinToString(", ").ifBlank { "No repos yet" }, projectId == p.id, Tint.PROJECT) { projectId = p.id }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        val ok = when (target) {
            Target.EACH -> true
            Target.NEW -> name.isNotBlank()
            Target.EXISTING -> projectId != null
        }
        MainButton("Add", Modifier.fillMaxWidth(), enabled = ok) {
            val message = when (target) {
                Target.EACH -> {
                    picked.forEach { full ->
                        val n = list.firstOrNull { it.fullName == full }?.name ?: full.substringAfter('/')
                        state.vault.saveProject(ProjectItem(name = n).withRepos(listOf(full)))
                    }
                    "Added ${picked.size} projects"
                }
                Target.NEW -> {
                    state.vault.saveProject(ProjectItem(name = name.trim()).withRepos(picked))
                    "Added ${name.trim()}"
                }
                Target.EXISTING -> {
                    val p = projects.first { it.id == projectId }
                    val fresh = picked.filter { r -> p.allRepos.none { it.equals(r, ignoreCase = true) } }
                    state.vault.saveProject(p.withRepos(p.allRepos + fresh))
                    "Added $count to ${p.name}"
                }
            }
            close { onDone(message) }
        }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}

// ---- a GitHub Actions set: compare and push ----

/** On a GitHub Actions set's page: compare it with GitHub, or push it there. */
@Composable
fun GitHubSetActions(state: AppState, set: EnvFile, onKeystoreChanged: (String) -> Unit = {}) {
    val gh by state.github.state.collectAsState()
    LaunchedEffect(Unit) { state.github.load(); state.github.refreshAccess() }
    val scope = rememberCoroutineScope()
    var comparing by remember(set.id) { mutableStateOf(false) }
    var comparison by remember(set.id) { mutableStateOf<ActionsComparison?>(null) }
    var compareError by remember(set.id) { mutableStateOf<String?>(null) }
    var confirmPush by remember(set.id) { mutableStateOf(false) }
    var pushing by remember(set.id) { mutableStateOf(false) }
    val results = remember(set.id) { mutableStateListOf<PushResult>() }
    // Pull: the plan waiting for a yes, what the set held before the last pull (for Undo), and how much came in.
    var pullPlan by remember(set.id) { mutableStateOf<PullPlan?>(null) }
    var undo by remember(set.id) { mutableStateOf<List<com.arkhins.akashic.vault.EnvEntry>?>(null) }
    var pulled by remember(set.id) { mutableStateOf(0) }
    // The repo's environments on GitHub that have no set here yet, waiting for a yes.
    var newEnvironments by remember(set.id) { mutableStateOf<List<String>?>(null) }
    var working by remember(set.id) { mutableStateOf(false) }
    /** GitHub environments of this repo that hold secrets or variables and have no set here, found when the page opens. */
    var missingEnvs by remember(set.id) { mutableStateOf<List<String>>(emptyList()) }
    var showDetails by remember(set.id) { mutableStateOf(false) }
    val envs by state.vault.envFiles.collectAsState()

    when (gh) {
        GitHubState.NotSetUp -> return
        GitHubState.SignedOut -> {
            Section("GitHub")
            Group { row { LinkRow(Brands.GitHub, GH, "Connect GitHub", "To compare this config with GitHub and push it there") { state.push(Screen.GitHub) } } }
            return
        }
        is GitHubState.SignedIn -> {}
    }
    val target = ActionsScope.of(set.project, set.environment)
    if (target == null) {
        Section("GitHub")
        SoftNote("Name it owner/repo to check it against GitHub.", Tint.NEUTRAL, Icons.Rounded.Info)
        return
    }
    if ((gh as? GitHubState.SignedIn)?.reach == RepoReach.PUBLIC_ONLY) {
        Group { row { LinkRow(Icons.Rounded.Lock, Tint.DANGER, "Public repos only", "This token can't reach a private repo. Change it") { state.push(Screen.GitHub) } } }
    }
    val secretCount = set.entries.count { it.secret && it.key.isNotBlank() }
    val varCount = set.entries.count { !it.secret && it.key.isNotBlank() }
    val where = if (target.environment == null) "repo-wide on ${target.owner}/${target.repo}" else "in the ${target.environment} environment of ${target.owner}/${target.repo}"

    /** The repo's environments on GitHub that the vault has no set for. */
    fun findEnvironments() {
        val client = state.github.client ?: return
        val token = state.github.token() ?: return
        if (working) return
        working = true; compareError = null
        scope.launch {
            try {
                val have = envs.filter { it.serviceKind == Service.GITHUB }
                    .mapNotNull { ActionsScope.of(it.project, it.environment) }
                    .filter { it.owner.equals(target.owner, true) && it.repo.equals(target.repo, true) }
                    .mapNotNull { it.environment?.lowercase() }.toSet()
                // Vercel and other deploy tools make GitHub environments (Production, Preview) only to report
                // their deployments. One with no secret and no variable holds nothing to keep, so it isn't offered.
                missingEnvs = client.environments(token, target.owner, target.repo).filter { it.lowercase() !in have }.filter { name ->
                    val s = ActionsScope(target.owner, target.repo, name)
                    try { client.secrets(token, s).isNotEmpty() || client.variables(token, s).isNotEmpty() } catch (_: GitHubException) { false }
                }
            } catch (_: GitHubException) {
                // Quiet: the row just doesn't show.
            } finally { working = false }
        }
    }

    LaunchedEffect(set.id) { findEnvironments() }

    // The same sync as Vercel: a kept copy, who changed what, and questions for conflicts.
    val remote = remember(set.id, set.project, set.environment, gh) { githubRemote(state, set) } ?: return
    RemoteSyncSection(state, set, remote, onKeystoreChanged = onKeystoreChanged)
    if (missingEnvs.isNotEmpty()) {
        Group {
            row {
                LinkRow(Icons.Rounded.Layers, GH,
                    if (missingEnvs.size == 1) "${missingEnvs[0]} has its own values" else "${missingEnvs.size} GitHub environments have their own values",
                    if (missingEnvs.size == 1) "A GitHub environment of this repo, not saved here yet" else missingEnvs.joinToString(", ") + ". Not saved here yet", value = "Add") {
                    newEnvironments = missingEnvs
                }
            }
        }
    }
    compareError?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
    if (working || state.isRunning("github-envs:${set.id}")) Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = GH.color)
    }

    newEnvironments?.let { names ->
        KitSheet("Add environments?", GH, Icons.Rounded.Layers, { newEnvironments = null }) { close ->
            Text(
                "Each becomes a config under ${target.owner}/${target.repo}, with its variables. Secrets come as names on Compare; GitHub doesn't give their values.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            ChipRow { names.forEach { Chip(it, GH) } }
            Spacer(Modifier.height(20.dp))
            MainButton("Add ${names.size} ${plural(names.size, "environment")}", Modifier.fillMaxWidth()) {
                close {
                    val client = state.github.client ?: return@close
                    val token = state.github.token() ?: return@close
                    state.run("github-envs:${set.id}") {
                        var added = 0
                        try {
                            names.forEach { name ->
                                val vars = client.variables(token, ActionsScope(target.owner, target.repo, name))
                                state.vault.saveEnv(EnvFile(
                                    project = set.project, environment = name, kind = set.kind, service = set.service,
                                    projectId = set.projectId, repo = set.repo, iconId = set.iconId,
                                    entries = vars.map { com.arkhins.akashic.vault.EnvEntry(it.name, it.value, secret = false) },
                                ))
                                added++
                            }
                        } catch (e: GitHubException) {
                            compareError = e.message
                        } finally {
                            if (added > 0) state.say(state.appScope, "Added $added ${plural(added, "environment")}")
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
        }
    }

}

/** One card: whether the vault and GitHub hold the same keys. Tap to see which differ. */
@Composable
private fun SyncStatus(checking: Boolean, error: String?, c: ActionsComparison?, open: Boolean, onToggle: () -> Unit) {
    val diff = c?.let { it.secretsOnlyVault.size + it.variablesOnlyVault.size + it.secretsOnlyGitHub.size + it.variablesOnlyGitHub.size + it.variablesDiffer.size } ?: 0
    val tint = when { error != null -> Tint.DANGER; c == null -> Tint.NEUTRAL; diff == 0 -> Tint.ENV; else -> Tint.API }
    val title = when {
        error != null -> "Can't reach GitHub"
        c == null -> "Checking GitHub…"
        diff == 0 -> "Same as GitHub"
        else -> "$diff not the same"
    }
    val line = when {
        error != null -> error
        c == null -> null
        diff == 0 -> "Secrets are checked by name: GitHub never shows their values"
        else -> listOfNotNull(
            (c.secretsOnlyVault.size + c.variablesOnlyVault.size).takeIf { it > 0 }?.let { "$it only here" },
            (c.secretsOnlyGitHub.size + c.variablesOnlyGitHub.size).takeIf { it > 0 }?.let { "$it only on GitHub" },
            c.variablesDiffer.size.takeIf { it > 0 }?.let { "$it changed" },
        ).joinToString(" · ")
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(tint)
            .then(if (diff > 0) Modifier.clickable(onClick = onToggle) else Modifier).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checking && c == null) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = tint.color)
        else TintTile(when { error != null -> Icons.Rounded.WarningAmber; diff == 0 -> Icons.Rounded.CheckCircle; else -> Icons.Rounded.Difference }, tint, 44.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (diff > 0) Text(if (open) "Hide" else "See", style = MaterialTheme.typography.labelLarge, color = tint.ink)
    }
}

@Composable
private fun CompareResult(c: ActionsComparison) {
    if (c.inSync) return
    val onlyHere = c.secretsOnlyVault.map { it to "Secret" } + c.variablesOnlyVault.map { it to "Variable" }
    if (onlyHere.isNotEmpty()) {
        Section("Only in the vault · ${onlyHere.size}")
        Group { onlyHere.forEach { (k, kind) -> row { LinkRow(Icons.Rounded.Add, GH, k, "Not on GitHub yet", value = kind) } } }
    }
    val onlyThere = c.secretsOnlyGitHub.map { Triple(it.name, "Secret", "Set " + it.updatedAt.take(10)) } +
        c.variablesOnlyGitHub.map { Triple(it.name, "Variable", it.value) }
    if (onlyThere.isNotEmpty()) {
        Section("Only on GitHub · ${onlyThere.size}")
        Group { onlyThere.forEach { (k, kind, detail) -> row { LinkRow(Brands.GitHub, Tint.NEUTRAL, k, detail, value = kind) } } }
    }
    if (c.variablesDiffer.isNotEmpty()) {
        Section("Different values · ${c.variablesDiffer.size}")
        Group {
            c.variablesDiffer.forEach { (k, mine, theirs) ->
                row { LinkRow(Icons.Rounded.Difference, Tint.API, k, "Vault: $mine\nGitHub: $theirs", value = "Variable") }
            }
        }
    }
}

private fun plural(n: Int, word: String) = if (n == 1) word else word + "s"
