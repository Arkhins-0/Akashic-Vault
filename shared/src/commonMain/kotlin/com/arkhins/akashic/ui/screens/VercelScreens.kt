package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.SkeletonRows
import com.arkhins.akashic.ui.components.sinkAway
import com.arkhins.akashic.ui.components.RefreshAction
import androidx.compose.material.icons.rounded.DeleteOutline
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import com.arkhins.akashic.sync.VercelEnv
import com.arkhins.akashic.dev.VERCEL_TARGETS
import com.arkhins.akashic.dev.vercelTarget
import com.arkhins.akashic.dev.vercelBranch
import com.arkhins.akashic.dev.vercelPlaceLabel
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import androidx.compose.material.icons.rounded.CloudDownload
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.countLine
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.hasVercel
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Groups
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
import androidx.compose.material.icons.rounded.LinkOff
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.CliToken
import com.arkhins.akashic.sync.DeployStatus
import com.arkhins.akashic.sync.DomainCheck
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.sync.VercelClient
import com.arkhins.akashic.sync.VercelDeployment
import com.arkhins.akashic.sync.VercelDomain
import com.arkhins.akashic.sync.VercelException
import com.arkhins.akashic.sync.VercelProject
import com.arkhins.akashic.sync.VercelState
import com.arkhins.akashic.sync.VercelTeam
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.allRepos
import kotlinx.coroutines.launch

internal val VC = Tint.CLOUD

/** A deployment status as a colour and a word. */
internal fun DeployStatus.tint(): Tint = when (this) {
    DeployStatus.READY -> Tint.ENV
    DeployStatus.BUILDING -> Tint.API
    DeployStatus.ERROR -> Tint.DANGER
    DeployStatus.STOPPED -> Tint.NEUTRAL
}

internal fun DeployStatus.word(): String = when (this) {
    DeployStatus.READY -> "Ready"
    DeployStatus.BUILDING -> "Building"
    DeployStatus.ERROR -> "Failed"
    DeployStatus.STOPPED -> "Stopped"
}

/** "5 min ago", "3 h ago", "2 days ago", or the date. */
internal fun ago(millis: Long, now: Long = nowMillis()): String {
    if (millis <= 0) return ""
    val m = (now - millis) / 60_000
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m min ago"
        m < 24 * 60 -> "${m / 60} h ago"
        m < 14 * 24 * 60 -> "${m / (24 * 60)} ${if (m / (24 * 60) == 1L) "day" else "days"} ago"
        else -> com.arkhins.akashic.keystore.formatDate(millis)
    }
}

/** Vercel as a tile on the You tab. */
@Composable
fun vercelTile(state: AppState): GridTile {
    val v by state.vercel.state.collectAsState()
    return GridTile(Brands.Vercel, if (v == VercelState.NotSetUp) Tint.NEUTRAL else VC, "Vercel", v.line()) { state.push(Screen.Vercel) }
}

/** How Vercel stands, in the same words as GitHub: who is signed in, or that it isn't connected. */
private fun VercelState.line(): String = when (this) {
    VercelState.NotSetUp -> "Not available here"
    VercelState.SignedOut -> "Not connected"
    is VercelState.SignedIn -> "Signed in as $username" + if (teamName.isNotBlank()) " · $teamName" else ""
}

/** The Vercel row in a card, on the Account page. */
@Composable
fun VercelLinkRow(state: AppState) {
    val v by state.vercel.state.collectAsState()
    if (v == VercelState.NotSetUp) LinkRow(Brands.Vercel, Tint.NEUTRAL, "Vercel", v.line())
    else LinkRow(Brands.Vercel, VC, "Vercel", v.line()) { state.push(Screen.Vercel) }
}

@Composable
fun VercelScreen(state: AppState) {
    val v by state.vercel.state.collectAsState()
    LaunchedEffect(Unit) { state.vercel.load() }
    when (val s = v) {
        VercelState.NotSetUp -> Page {
            TopBar({ state.pop() })
            DetailHeader("Vercel", "Not available here", null, Tint.NEUTRAL) { TintTile(Brands.Vercel, Tint.NEUTRAL, 84.dp) }
        }
        VercelState.SignedOut -> VercelSignIn(state)
        is VercelState.SignedIn -> VercelProjects(state, s)
    }
}

/** Sign in with a token: pasted, or on a computer the one the Vercel CLI saved. */
@Composable
private fun VercelSignIn(state: AppState) {
    val busy = state.isRunning("vercel-signin")
    var error by remember { mutableStateOf<String?>(null) }
    var tokenSheet by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val cli = state.platform.vercelCli

    fun useCli() {
        val ask = cli ?: return
        if (busy) return
        error = null
        state.run("vercel-signin") {
            run {
                when (val t = ask()) {
                    CliToken.NoCli -> error = "The Vercel CLI isn't signed in on this computer. Run vercel login, then try again."
                    CliToken.SignedOut -> error = "The Vercel CLI isn't signed in. Run vercel login, then try again."
                    is CliToken.Found -> when (val r = state.vercel.signInWithToken(t.token, "cli")) {
                        is SignInResult.Done -> state.say(state.appScope, "Signed in to Vercel as ${r.login}")
                        is SignInResult.Failed -> { error = r.message; state.say(state.appScope, r.message) }
                        else -> {}
                    }
                }
            }
        }
    }

    Page {
        TopBar({ state.pop() })
        DetailHeader("Vercel", "Connect Vercel", "Projects, domains and deployments", VC) { TintTile(Brands.Vercel, VC, 84.dp) }
        QuickActions(VC, listOfNotNull(
            if (cli != null) QuickAction(Icons.Rounded.Terminal, "Vercel CLI", "Uses the account vercel login signed in on this computer") { useCli() } else null,
            QuickAction(Icons.Rounded.Key, "Token", "Paste a token made on vercel.com") { tokenSheet = true },
            if (cli == null) QuickAction(Icons.Rounded.Add, "New token", "Opens vercel.com to make one", Icons.AutoMirrored.Rounded.OpenInNew) { runCatching { uri.openUri(VercelClient.NEW_TOKEN_URL) } } else null,
        ))
        if (busy) Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = VC.color) }
        SoftNote("Read only: the app looks, it doesn't change anything on Vercel. The token stays encrypted on this device.", Tint.NEUTRAL, Icons.Rounded.Lock)
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
    }
    if (tokenSheet) VercelTokenSheet(state) { tokenSheet = false }
}

@Composable
private fun VercelTokenSheet(state: AppState, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf("") }
    val busy = state.isRunning("vercel-token")
    var error by remember { mutableStateOf<String?>(null) }
    fun signIn() {
        if (busy || token.isBlank()) return
        error = null
        val typed = token
        state.run("vercel-token") {
            when (val r = state.vercel.signInWithToken(typed)) {
                is SignInResult.Done -> { state.say(state.appScope, "Signed in to Vercel as ${r.login}"); onDismiss() }
                is SignInResult.Failed -> { error = r.message; state.say(state.appScope, r.message) }
                else -> {}
            }
        }
    }
    KitSheet("Vercel token", VC, Icons.Rounded.Key, onDismiss) { _ ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PasswordField(token, { token = it; error = null }, "Token", error = error, onDone = { signIn() })
            MainButton(if (busy) "Checking…" else "Sign in", Modifier.fillMaxWidth(), enabled = !busy && token.isNotBlank()) { signIn() }
        }
    }
}

/** Signed in: the account or team, then every project with how its latest deployment went. */
@Composable
private fun VercelProjects(state: AppState, s: VercelState.SignedIn) {
    var projects by state.fetchedState<List<VercelProject>>("vercel-projects:${s.username}:${s.teamId}")
    var teams by remember { mutableStateOf<List<VercelTeam>>(emptyList()) }
    var error by remember(s.teamId) { mutableStateOf<String?>(null) }
    var round by remember { mutableStateOf(0) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var confirmSignOut by remember { mutableStateOf(false) }
    var accountsOpen by remember { mutableStateOf(false) }
    var only by remember { mutableStateOf<DeployStatus?>(null) }
    var goneOpen by remember { mutableStateOf(false) }
    var teamsOpen by remember { mutableStateOf(false) }
    val gone by state.vercel.gone.collectAsState()
    val sets by state.vault.envFiles.collectAsState()
    val scope = rememberCoroutineScope()

    // On the app, not the page: leaving while it loads doesn't lose the answer.
    LaunchedEffect(s.username, s.teamId, round) {
        state.run("vercel-projects:${s.username}:${s.teamId}") {
            val c = state.vercel.client ?: return@run
            val t = state.vercel.token() ?: return@run
            error = null
            val done = withTimeoutOrNull(45_000) {
                val team = state.vercel.teamId()
                try { projects = c.projects(t, team).also { l -> goneMessage(state.vercel.keepProjects(l, team))?.let { state.say(state.appScope, it) } } } catch (e: VercelException) { error = e.message }
                true
            }
            if (done == null) error = "Vercel is taking too long to answer. Tap Reload to try again."
        }
    }
    LaunchedEffect(s.username) {
        teams = emptyList()
        val c = state.vercel.client ?: return@LaunchedEffect
        val t = state.vercel.token() ?: return@LaunchedEffect
        teams = runCatching { c.teams(t) }.getOrDefault(emptyList())
    }

    Page {
        TopBar({ state.pop() }) {
            RefreshAction { projects = null; round++ }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { accountsOpen = true }
        }
        DetailHeader(
            "Vercel", s.teamName.ifBlank { s.name.ifBlank { s.username } },
            if (s.teamName.isNotBlank()) s.name.ifBlank { s.username } else if (s.name.isNotBlank()) "@${s.username}" else null, VC,
        ) { TintTile(Brands.Vercel, VC, 84.dp) }
        // Personal account or a team.
        if (teams.isNotEmpty()) ChipRow(FormPadding.padding(bottom = 8.dp)) {
            Chip("Personal", selected = s.teamId.isBlank(), onClick = { state.vercel.useTeam(null) })
            teams.forEach { t -> Chip(t.name, selected = t.id == s.teamId, onClick = { state.vercel.useTeam(t) }) }
        }
        val list = projects
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> SkeletonRows()
            list.isEmpty() -> SoftNote("No projects here.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                val live = list.count { it.current?.status == DeployStatus.READY }
                val failing = list.count { it.current?.status == DeployStatus.ERROR }
                BentoGroup(listOfNotNull(
                    Bento(
                        Icons.Rounded.Folder, Tint.PROJECT, if (list.size == 1) "Project" else "Projects", "${list.size}",
                        dots = list.take(3).map { Tint.PROJECT to it.name } + if (list.size > 3) listOf(Tint.NEUTRAL to "${list.size - 3} more") else emptyList(),
                    ) { only = null; filter = "" },
                    Bento(Icons.Rounded.CheckCircle, Tint.ENV, "Live", "$live", line = if (only == DeployStatus.READY) "Showing" else null) { only = if (only == DeployStatus.READY) null else DeployStatus.READY },
                    Bento(Icons.Rounded.WarningAmber, if (failing > 0) Tint.DANGER else Tint.NEUTRAL, "Failing", "$failing", line = if (only == DeployStatus.ERROR) "Showing" else null) { only = if (only == DeployStatus.ERROR) null else DeployStatus.ERROR },
                    if (gone.isNotEmpty()) Bento(Icons.Rounded.LinkOff, Tint.DANGER, "Gone", "${gone.size}") { goneOpen = true } else null,
                ))
                if (list.size > 8) VaultTextField(filter, { filter = it }, "Search projects", FormPadding.padding(top = 8.dp, bottom = 8.dp).sinkAway())
                LayerHeader(Icons.Rounded.RocketLaunch, VC, "Projects")
                val shown = list.filter { (only == null || it.current?.status == only) && (filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true)) }
                Group { shown.forEach { p -> row { ProjectRow(p) { state.push(Screen.VercelProjectView(p.id, p.name)) } } } }
                if (shown.isEmpty()) SoftNote("No project matches.", Tint.NEUTRAL)
            }
        }
        LayerHeader(Icons.Rounded.Key, Tint.API, "Access")
        BentoGroup(listOfNotNull(
            Bento(Icons.Rounded.Key, Tint.API, "Tokens", line = "Listed by name") { state.push(Screen.Tokens) },
            if (teams.isNotEmpty()) Bento(Icons.Rounded.Groups, Tint.NEUTRAL, if (teams.size == 1) "Team" else "Teams", "${teams.size}") { teamsOpen = true } else null,
        ))
        // Projects that were here once: kept on record so a deletion is never silent.
        // Ones still to settle are in red; ones already settled sit quietly below, asking nothing.
        val (settled, open) = gone.partition { it.quiet }
        if (open.isNotEmpty()) {
            LayerHeader(Icons.Rounded.DeleteOutline, Tint.DANGER, "Deleted on Vercel", "seen here before")
            Group { open.sortedByDescending { it.goneAt }.forEach { g -> row { LinkRow(Icons.Rounded.DeleteOutline, Tint.DANGER, g.name, goneLine(g, sets)) { state.push(Screen.VercelProjectView(g.id, g.name)) } } } }
        }
        if (settled.isNotEmpty()) {
            LayerHeader(Icons.Rounded.CheckCircle, Tint.NEUTRAL, "Kept as deleted", "settled, not asked again")
            Group { settled.sortedByDescending { it.goneAt }.forEach { g -> row { LinkRow(Icons.Rounded.CheckCircle, Tint.NEUTRAL, g.name, goneLine(g, sets)) { state.push(Screen.VercelProjectView(g.id, g.name)) } } } }
        }
    }
    if (teamsOpen) {
        KitSheet("Teams", Tint.NEUTRAL, Icons.Rounded.Groups, { teamsOpen = false }) { close ->
            Group {
                row { LinkRow(Icons.Rounded.Folder, if (s.teamId.isBlank()) VC else Tint.NEUTRAL, "Personal", null) { close { state.vercel.useTeam(null) } } }
                teams.forEach { t -> row { LinkRow(Icons.Rounded.Groups, if (t.id == s.teamId) VC else Tint.NEUTRAL, t.name, null) { close { state.vercel.useTeam(t) } } } }
            }
        }
    }
    if (goneOpen) {
        KitSheet("Gone on Vercel", Tint.DANGER, Icons.Rounded.LinkOff, { goneOpen = false }) { close ->
            Group { gone.sortedByDescending { it.goneAt }.forEach { g -> row { LinkRow(Icons.Rounded.DeleteOutline, if (g.quiet) Tint.NEUTRAL else Tint.DANGER, g.name, goneLine(g, sets)) { close { state.push(Screen.VercelProjectView(g.id, g.name)) } } } } }
        }
    }
    if (accountsOpen) KeyAccountsSheet(state, state.vercel, "Vercel", Brands.Vercel, VC, "Token", "vercel", { accountsOpen = false }, { state.vercel.signInWithToken(it) }, { confirmSignOut = true }) { projects = null; round++ }
    if (confirmSignOut) {
        ConfirmSheet(
            "Sign out of ${s.username}?",
            if (state.vercel.signedInWith() == "cli") "The sign-in is removed from this device. The Vercel CLI stays signed in." else "The token is removed from this device. It still works until you delete it on vercel.com.",
            "Sign out", Icons.AutoMirrored.Rounded.Logout, danger = false, onCancel = { confirmSignOut = false },
        ) { confirmSignOut = false; state.vercel.signOut(); state.signedOutOf("vercel") }
    }
}

/** A dot in the status colour. */
@Composable
private fun Dot(t: Tint) { Box(Modifier.size(10.dp).background(t.color, CircleShape)) }

@Composable
private fun ProjectRow(p: VercelProject, onClick: () -> Unit) {
    val d = p.current
    val st = d?.status
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(Brands.Vercel, st?.tint() ?: VC, 40.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = listOfNotNull(p.framework.takeIf { it.isNotBlank() }, p.repo.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (st != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(st.tint()); Spacer(Modifier.size(6.dp))
            Text(st.word(), style = MaterialTheme.typography.labelLarge, color = st.tint().ink)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

private enum class Show { ALL, PRODUCTION, PREVIEW, FAILED }

/** One project: its domains (working or not) and its deployments (how each went). */
@Composable
fun VercelProjectScreen(state: AppState, id: String, name: String) {
    val projects by state.vault.projects.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    var project by remember(id) { mutableStateOf<VercelProject?>(null) }
    var domains by remember(id) { mutableStateOf<List<VercelDomain>?>(null) }
    var deployments by remember(id) { mutableStateOf<List<VercelDeployment>?>(null) }
    var remoteEnvs by remember(id) { mutableStateOf<List<VercelEnv>?>(null) }
    var customEnvs by remember(id) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var sharedNames by remember(id) { mutableStateOf<List<String>>(emptyList()) }
    var getting by remember(id) { mutableStateOf<List<String>?>(null) }
    val checks = remember(id) { mutableStateMapOf<String, DomainCheck>() }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var round by remember(id) { mutableStateOf(0) }
    var show by remember(id) { mutableStateOf(Show.ALL) }
    var openDomain by remember(id) { mutableStateOf<VercelDomain?>(null) }
    val uri = LocalUriHandler.current

    LaunchedEffect(id, round) {
        // Opened straight from a project or app: the Vercel sign-in may not be read yet.
        state.vercel.load()
        val c = state.vercel.client ?: run { error = "Vercel isn't available here."; return@LaunchedEffect }
        val t = state.vercel.token() ?: run { error = "Sign in to Vercel first."; return@LaunchedEffect }
        val team = state.vercel.teamId()
        error = null
        // The header shows at once from the kept list; the rest is read side by side, and never
        // waits forever: a slow or silent connection ends in a message with Reload.
        if (round > 0) state.vercel.refreshProjects()
        if (state.vercel.gone.value.any { it.id == id }) return@LaunchedEffect
        if (project == null) project = state.vercel.knownProjects().firstOrNull { it.id == id }
        val done = withTimeoutOrNull(45_000) {
            try {
                coroutineScope {
                    val pr = async { c.projects(t, team).also { state.vercel.keepProjects(it, team) }.firstOrNull { it.id == id } }
                    val dm = async { c.domains(t, id, team) }
                    val dp = async { c.deployments(t, id, team) }
                    val ev = async { runCatching { c.envs(t, id, team) }.getOrNull() }
                    val ce = async { runCatching { c.customEnvironments(t, id, team) }.getOrDefault(emptyList()) }
                    val sh = async { runCatching { c.sharedEnvNames(t, team, id) }.getOrDefault(emptyList()) }
                    domains = dm.await()
                    deployments = dp.await()
                    pr.await()?.let { project = it }
                    remoteEnvs = ev.await()
                    customEnvs = ce.await()
                    sharedNames = sh.await()
                }
            } catch (e: VercelException) {
                // Not there any more: say what happened instead of an error.
                if (e.status == 404 && state.vercel.markGone(id) != null) return@withTimeoutOrNull true
                error = e.message
            }
            true
        }
        if (done == null) { error = "Vercel is taking too long to answer. Tap Reload to try again."; return@LaunchedEffect }
        // Each domain's DNS, one by one; a domain that can't be checked just shows no state.
        domains.orEmpty().filter { it.redirect.isBlank() && !it.name.endsWith(".vercel.app") }.forEach { d ->
            runCatching { c.domainCheck(t, d.name, team) }.getOrNull()?.let { checks[d.name] = it }
        }
    }

    val p = project
    // Connected is the user's choice; a project with the same repo is only suggested.
    val akashic = projects.firstOrNull { it.hasVercel(name) }
    val suggested = if (akashic != null) null else p?.repo?.takeIf { it.isNotBlank() }?.let { r -> projects.firstOrNull { pr -> pr.allRepos.any { it.equals(r, ignoreCase = true) } } }
    var picking by remember(id) { mutableStateOf(false) }
    var asking by remember(id) { mutableStateOf<ProjectItem?>(null) }
    var unlinking by remember(id) { mutableStateOf(false) }
    val goneAll by state.vercel.gone.collectAsState()
    val gone = goneAll.firstOrNull { it.id == id }
    if (gone != null) { GoneProject(state, gone, envs, projects); return }
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Vercel") {
                runCatching { uri.openUri("https://vercel.com/" + (state.vercel.teamId()?.let { "" } ?: "") + "dashboard") }
            }
            RefreshAction { domains = null; deployments = null; checks.clear(); round++ }
        }
        val st = p?.current?.status
        DetailHeader("Vercel", name, p?.let { listOfNotNull(it.framework.takeIf { f -> f.isNotBlank() }, it.repo.takeIf { r -> r.isNotBlank() }).joinToString(" · ").ifBlank { null } }, st?.tint() ?: VC) {
            TintTile(Brands.Vercel, st?.tint() ?: VC, 84.dp)
        }
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        val deps = deployments
        val doms = domains
        if (deps == null || doms == null) {
            if (error == null) SkeletonRows()
            return@Page
        }
        val broken = doms.count { checks[it.name]?.misconfigured == true || !it.verified }
        StatTiles(listOf(
            Stat(Icons.Rounded.RocketLaunch, VC, "${deps.size}", "Deploys"),
            Stat(Icons.Rounded.Language, if (broken > 0) Tint.DANGER else Tint.ENV, "${doms.size}", if (broken > 0) "$broken not working" else "Domains"),
            Stat(Icons.Rounded.WarningAmber, Tint.DANGER, "${deps.count { it.status == DeployStatus.ERROR }}", "Failed"),
        ))
        DeployChart(deps, 40, VC)
        // Where it sits in Akashic: Project › App › this Vercel project.
        if (akashic != null) {
            val tree = rememberTree(state, akashic.id)
            val node = tree?.apps?.firstOrNull { n -> n.hosting.any { it.service == Service.VERCEL && it.name.equals(name, true) } || tree.vercelFor(n, listOf(name to (p?.repo ?: ""))).any { it.equals(name, true) } }
            PathBar(appSteps(state, akashic, node) + PathStep(Brands.Vercel, name, VC))
        }
        Group {
            if (akashic != null) {
                row { LinkRow(Icons.Rounded.LinkOff, Tint.NEUTRAL, "Disconnect from ${akashic.name}", null) { unlinking = true } }
            } else if (suggested != null) {
                row { LinkRow(Icons.Rounded.Link, Tint.PROJECT, "Connect to ${suggested.name}", "Builds from ${p?.repo}", value = "Connect") { asking = suggested } }
                row { LinkRow(Icons.Rounded.Folder, Tint.NEUTRAL, "Another project", null) { picking = true } }
            } else {
                row { LinkRow(Icons.Rounded.Link, Tint.PROJECT, "Connect to a project", "Show it in a project, with its variables") { picking = true } }
            }
        }

        // Every place Vercel holds values for (each environment, and each preview branch with its own), as Vercel has
        // them now and against the vault's set for it. A place with no set here saves in one tap.
        val saved = envs.filter { it.serviceKind == Service.VERCEL && (it.remoteId == id || it.remoteId.isBlank() && it.project.equals(name, ignoreCase = true)) }.sortedWith(ProjectTrees.placeOrder)
        val all = remoteEnvs.orEmpty()
        val places = VERCEL_TARGETS.filter { tg -> all.any { it.usedIn(tg, "") } } +
            all.filter { it.gitBranch.isNotBlank() && "preview" in it.targets }.map { "preview:" + it.gitBranch }.distinct()
        fun setFor(env: String) = saved.firstOrNull {
            !SetPlaces.isMixedVercel(it) && vercelTarget(it.environment) == vercelTarget(env) && vercelBranch(it.environment).equals(vercelBranch(env), ignoreCase = true)
        }
        LayerHeader(Icons.Rounded.Key, VC, "Variables", "by environment") {
            SectionAction(Icons.Rounded.Add, "Add variables", VC) {
                state.push(Screen.EnvEdit(null, Service.VERCEL.id, akashic?.id.orEmpty(), p?.repo.orEmpty(), name = name))
            }
        }
        val missing = places.filter { setFor(it) == null }
        if (places.isEmpty() && saved.isEmpty()) SoftNote(if (remoteEnvs == null) "Couldn't read the variables on Vercel." else "No variables on Vercel or in Akashic yet.", Tint.NEUTRAL, Icons.Rounded.Info)
        // One tile per environment: what Vercel holds there, and how the saved copy stands against it.
        val tiles = places.map { env ->
            val values = all.filter { it.usedIn(vercelTarget(env), vercelBranch(env)) }.map { it.remote() }
            val set = setFor(env)
            val rows = set?.let { RemoteSync.rows(it.entries, it.synced, values) }
            val st = if (set == null || rows == null) TileState("Tap to save", Tint.NEUTRAL)
                else syncTileState(rows, set.synced == null, RemoteSync.emptyNames(set.entries).size)
            EnvTile(vercelPlaceLabel(env), values.size, if (values.size == 1) "value" else "values", st, onCompare = set?.let { s -> { state.comparing = s.id } }) {
                if (set != null) state.push(Screen.EnvView(set.id)) else getting = listOf(env)
            }
        } +
            // Sets kept here for a place Vercel has nothing in, and older sets that mix every environment.
            saved.filter { s -> SetPlaces.isMixedVercel(s) || places.none { setFor(it)?.id == s.id } }.map { s ->
                EnvTile(s.childLabel(), s.entries.size, s.unitWord(), TileState("Only in Akashic", Tint.NEUTRAL)) { state.push(Screen.EnvView(s.id)) }
            }
        if (tiles.isNotEmpty()) TileCard { EnvTileGrid(tiles, VC) }
        if (missing.size > 1) Group {
            row { LinkRow(Icons.Rounded.CloudDownload, VC, "Save all ${missing.size} in Akashic", missing.joinToString(", ") { vercelPlaceLabel(it) }, value = "Save") { getting = missing } }
        }
        if (all.isNotEmpty()) ChipRow(FormPadding.padding(top = 6.dp, bottom = 4.dp)) {
            all.map { it.key }.distinct().take(16).forEach { k -> Chip(k, if (all.any { it.key == k && it.value == null }) Tint.API else VC) }
        }
        // What Vercel holds outside the three environments, by name only: nothing of it is kept or changed from here.
        fun few(names: List<String>) = names.take(6).joinToString(", ") + if (names.size > 6) " and ${names.size - 6} more" else ""
        val elsewhere = customEnvs.map { (cid, slug) -> slug to all.filter { cid in it.custom }.map { it.key }.distinct() }.filter { it.second.isNotEmpty() }
        if (elsewhere.isNotEmpty() || sharedNames.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Info, Tint.NEUTRAL, "Also on Vercel", "not kept here")
            Group {
                elsewhere.forEach { (slug, names) -> row { LinkRow(Icons.Rounded.Key, Tint.NEUTRAL, slug, few(names), value = "${names.size}") } }
                if (sharedNames.isNotEmpty()) row { LinkRow(Icons.Rounded.Key, Tint.NEUTRAL, "Shared by the team", few(sharedNames), value = "${sharedNames.size}") }
            }
            SoftNote("Akashic keeps and syncs Production, Preview and Development. Custom environments and team variables stay on Vercel.", Tint.NEUTRAL, Icons.Rounded.Info)
        }

        LayerHeader(Icons.Rounded.Language, VC, "Domains")
        if (doms.isEmpty()) SoftNote("No domains yet.", Tint.NEUTRAL, Icons.Rounded.Info)
        Group { doms.forEach { d -> row { DomainRow(d, checks[d.name]) { openDomain = d } } } }

        LayerHeader(Icons.Rounded.RocketLaunch, VC, "Deployments")
        ChipRow(FormPadding.padding(bottom = 8.dp)) {
            Chip("All", selected = show == Show.ALL, onClick = { show = Show.ALL })
            Chip("Production", selected = show == Show.PRODUCTION, onClick = { show = Show.PRODUCTION })
            Chip("Preview", selected = show == Show.PREVIEW, onClick = { show = Show.PREVIEW })
            Chip("Failed", selected = show == Show.FAILED, onClick = { show = Show.FAILED })
        }
        val shown = deps.filter {
            when (show) {
                Show.ALL -> true
                Show.PRODUCTION -> it.production
                Show.PREVIEW -> !it.production
                Show.FAILED -> it.status == DeployStatus.ERROR
            }
        }
        Group {
            shown.forEach { d ->
                row {
                    DeploymentRow(d) {
                        val link = d.inspectorUrl.ifBlank { if (d.url.isNotBlank()) "https://" + d.url else "" }
                        if (link.isNotBlank()) runCatching { uri.openUri(link) }
                    }
                }
            }
        }
        if (shown.isEmpty()) SoftNote(if (show == Show.FAILED) "No failed deployments." else "No deployments.", Tint.NEUTRAL)
    }
    if (picking) {
        KitSheet("Connect to", Tint.PROJECT, Icons.Rounded.Link, { picking = false }) { close ->
            if (projects.isEmpty()) SoftNote("No projects yet.", Tint.NEUTRAL, Icons.Rounded.Info)
            Group { projects.sortedBy { it.name.lowercase() }.forEach { pr -> row { LinkRow(Icons.Rounded.Folder, Tint.PROJECT, pr.name, pr.allRepos.firstOrNull()) { close { asking = pr } } } } }
        }
    }
    asking?.let { pr -> ConnectVercelSheet(state, pr, name) { asking = null } }
    getting?.let { places ->
        val all = remoteEnvs.orEmpty()
        val hidden = places.sumOf { env -> all.count { it.usedIn(vercelTarget(env), vercelBranch(env)) && it.value == null } }
        ConfirmSheet(
            "Save from Vercel?",
            "Each of ${places.joinToString(", ") { vercelPlaceLabel(it) }} becomes a config here with its values, ready to compare and sync." +
                (if (hidden > 0) " $hidden secret ${if (hidden == 1) "value comes" else "values come"} as a name to paste into; Vercel never gives those back." else "") +
                (if (akashic != null) " They go in ${akashic.name}." else ""),
            "Save", Icons.Rounded.CloudDownload, danger = false, onCancel = { getting = null },
        ) {
            val at = nowMillis()
            val made = places.map { env ->
                val values = all.filter { it.usedIn(vercelTarget(env), vercelBranch(env)) }
                val entries = values.map { EnvEntry(it.key, it.value.orEmpty(), secret = true) }
                state.vault.saveEnv(EnvFile(
                    project = name, environment = env, kind = Service.VERCEL.id, entries = entries, remoteId = id,
                    projectId = akashic?.id.orEmpty(), repo = if (akashic != null) p?.repo.orEmpty() else "",
                    synced = RemoteSync.baseAfter(values.map { it.remote() }, entries, at),
                    seen = RemoteCopy(at, values.map { it.remote() }),
                ))
            }
            getting = null
            made.singleOrNull()?.let { state.push(Screen.EnvView(it.id)) }
        }
    }
    if (unlinking && akashic != null) {
        ConfirmSheet(
            "Disconnect from ${akashic.name}?", "$name stops showing in ${akashic.name}. Saved variables stay where they are.",
            "Disconnect", Icons.Rounded.LinkOff, danger = false, onCancel = { unlinking = false },
        ) {
            state.vault.saveProject(akashic.copy(vercel = akashic.vercel.filterNot { it.equals(name, true) }))
            unlinking = false
        }
    }
    openDomain?.let { d -> DomainSheet(d, checks[d.name], { openDomain = null }) { runCatching { uri.openUri("https://" + d.name) } } }
}

/** Working, redirecting, waiting for verification, or pointing somewhere else. */
private fun domainState(d: VercelDomain, c: DomainCheck?): Pair<String, Tint> = when {
    d.redirect.isNotBlank() -> "Redirects" to Tint.NEUTRAL
    !d.verified -> "Not verified" to Tint.DANGER
    c?.misconfigured == true -> "DNS not set" to Tint.DANGER
    c != null || d.name.endsWith(".vercel.app") -> "Working" to Tint.ENV
    else -> "Checking" to Tint.NEUTRAL
}

@Composable
private fun DomainRow(d: VercelDomain, c: DomainCheck?, onClick: () -> Unit) {
    val (word, t) = domainState(d, c)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(Icons.Rounded.Language, t, 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(d.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = when { d.redirect.isNotBlank() -> "To ${d.redirect}"; d.gitBranch.isNotBlank() -> "Branch ${d.gitBranch}"; else -> null }
            line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        }
        Dot(t); Spacer(Modifier.size(6.dp))
        Text(word, style = MaterialTheme.typography.labelLarge, color = t.ink)
    }
}

/** A domain's sheet: whether it works, and the DNS record to add when it doesn't. */
@Composable
private fun DomainSheet(d: VercelDomain, c: DomainCheck?, onDismiss: () -> Unit, onOpen: () -> Unit) {
    val (word, t) = domainState(d, c)
    KitSheet(d.name, t, Icons.Rounded.Language, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChipRow { Chip(word, t); if (d.gitBranch.isNotBlank()) Chip("Branch ${d.gitBranch}") }
            if (c?.misconfigured == true) {
                Text("Add this record where the domain's DNS is managed:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // A subdomain takes a CNAME; the bare domain an A record.
                val apex = d.name.count { it == '.' } == 1
                val (type, value) = if (apex || c.cname.isBlank()) "A" to c.ipv4.ifBlank { "76.76.21.21" } else "CNAME" to c.cname
                Group(Modifier.padding(horizontal = 0.dp)) {
                    row { LinkRow(Icons.Rounded.Language, t, type, if (apex) "@" else d.name.substringBefore('.'), value = value) }
                }
            } else if (!d.verified) {
                Text("Vercel is waiting to verify this domain. Open the project on vercel.com to see the TXT record it asks for.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            QuickActions(t, listOf(QuickAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open site", d.name) { close { onOpen() } }), inset = false)
        }
    }
}

@Composable
internal fun DeploymentRow(d: VercelDeployment, onClick: () -> Unit) {
    val st = d.status
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(if (st == DeployStatus.ERROR) Icons.Rounded.WarningAmber else Icons.Rounded.RocketLaunch, st.tint(), 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                d.commitMessage.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: d.url.ifBlank { d.id },
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val line = listOfNotNull(d.branch.takeIf { it.isNotBlank() }, d.sha.take(7).takeIf { it.isNotBlank() }, ago(d.createdAt).takeIf { it.isNotBlank() }).joinToString(" · ")
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (st == DeployStatus.ERROR && d.errorMessage.isNotBlank()) Text(d.errorMessage, style = MaterialTheme.typography.bodySmall, color = Tint.DANGER.ink, maxLines = 2)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(st.tint()); Spacer(Modifier.size(6.dp))
                Text(st.word(), style = MaterialTheme.typography.labelLarge, color = st.tint().ink)
            }
            Text(if (d.production) "Production" else "Preview", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The Vercel account's projects, read once per session; empty when not signed in. */
@Composable
fun rememberVercelProjects(state: AppState): List<VercelProject> {
    val signedIn by state.vercel.state.collectAsState()
    var list by remember { mutableStateOf(emptyList<VercelProject>()) }
    LaunchedEffect(signedIn) { list = if (signedIn is VercelState.SignedIn) state.vercel.knownProjects() else emptyList() }
    return list
}

/** The live Vercel projects built from [repo]. */
fun List<VercelProject>.forRepo(repo: String): List<VercelProject> = filter { it.repo.isNotBlank() && it.repo.equals(repo, ignoreCase = true) }

/**
 * Asks before connecting Vercel project [name] to [project]; on yes, it is linked and the saved
 * Vercel sets of that name that sit in no project move into it.
 */
@Composable
fun ConnectVercelSheet(state: AppState, project: ProjectItem, name: String, onDone: () -> Unit) {
    val envs by state.vault.envFiles.collectAsState()
    val loose = envs.filter { it.serviceKind == Service.VERCEL && it.project.equals(name, true) && it.projectId.isBlank() }
    val scope = rememberCoroutineScope()
    ConfirmSheet(
        "Connect $name?",
        "$name's deploys, domains and variables show in ${project.name}." +
            (if (loose.isEmpty()) "" else " Its ${loose.size} saved ${if (loose.size == 1) "config moves" else "configs move"} there too.") +
            " Nothing changes on Vercel.",
        "Connect", Icons.Rounded.Link, danger = false, onCancel = onDone,
    ) {
        state.vault.saveProject(project.copy(vercel = (project.vercel + name).distinctBy { it.lowercase() }))
        loose.forEach { state.vault.saveEnv(it.copy(projectId = project.id)) }
        state.say(scope, "Connected $name to ${project.name}")
        onDone()
    }
}

/** Vercel projects that build from this project's repos but aren't connected: each asks first. */
@Composable
fun VercelSuggestions(state: AppState, project: ProjectItem, list: List<VercelProject>, inside: Boolean = false) {
    if (list.isEmpty()) return
    var asking by remember { mutableStateOf<String?>(null) }
    // Inside a Hosting section it reads as "also on Vercel, not linked", not as hosting of its own.
    if (!inside) Section("Found on Vercel")
    Group {
        list.forEach { v ->
            row {
                LinkRow(Brands.Vercel, Tint.NEUTRAL, v.name, (if (inside) "Not linked · also builds from ${v.repo}" else "Builds from ${v.repo}") + " · ${v.current?.status?.word() ?: "No deploys"}", value = "Connect") { asking = v.name }
            }
        }
    }
    asking?.let { n -> ConnectVercelSheet(state, project, n) { asking = null } }
}

/**
 * A project that was deleted on Vercel: when it was noticed, where it sat in Akashic, the values
 * still kept here as the copy, and the two ways to settle it (remove it, or keep the copy).
 */
@Composable
private fun GoneProject(state: AppState, g: com.arkhins.akashic.sync.SeenProject, envs: List<EnvFile>, projects: List<ProjectItem>) {
    val scope = rememberCoroutineScope()
    val kept = goneSets(g, envs).sortedWith(ProjectTrees.placeOrder)
    val holders = projects.filter { p -> p.hasVercel(g.name) || p.apps.any { a -> a.vercel.any { it.equals(g.name, true) } } || kept.any { it.projectId == p.id } }
    val inUse = kept.isNotEmpty() || holders.isNotEmpty()
    var removing by remember(g.id) { mutableStateOf(false) }
    Page {
        TopBar({ state.pop() }) {}
        DetailHeader("Vercel", g.name, "Deleted on Vercel" + if (g.repo.isNotBlank()) " · built from ${g.repo}" else "", Tint.DANGER) { TintTile(Brands.Vercel, Tint.DANGER, 84.dp) }
        StatTiles(listOf(
            Stat(Icons.Rounded.DeleteOutline, Tint.DANGER, com.arkhins.akashic.keystore.formatDate(g.goneAt), "Noticed gone"),
            Stat(Icons.Rounded.Key, if (kept.isEmpty()) Tint.NEUTRAL else VC, "${kept.sumOf { it.entries.size }}", "Values kept"),
        ))
        SoftNote(
            if (kept.isEmpty()) "This project isn't on Vercel any more. None of its variables were saved in Akashic, so there is no copy of them."
            else "This project isn't on Vercel any more. The values saved in Akashic are untouched: they are your copy, and nothing syncs with Vercel now.",
            Tint.DANGER, Icons.Rounded.WarningAmber,
        )
        holders.forEach { h ->
            val tree = rememberTree(state, h.id)
            val node = tree?.apps?.firstOrNull { n -> n.hosting.any { it.service == Service.VERCEL && (it.name.equals(g.name, true) || it.sets.any { s -> s.remoteId == g.id }) } }
            PathBar(appSteps(state, h, node) + PathStep(Brands.Vercel, g.name, Tint.DANGER))
        }
        if (kept.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Lock, VC, "Kept copy", "saved in Akashic")
            TileCard { EnvTileGrid(kept.map { s -> EnvTile(s.childLabel(), s.entries.size, s.unitWord(), TileState("Kept copy", Tint.NEUTRAL)) { state.push(Screen.EnvView(s.id)) } }, VC) }
        }
        LayerHeader(Icons.Rounded.CheckCircle, Tint.NEUTRAL, "What now")
        Group {
            if (inUse && !g.quiet) row {
                LinkRow(Icons.Rounded.CheckCircle, Tint.ENV, "Keep the copy", "It stays marked as deleted, and isn't brought up again", value = "Keep") {
                    state.vercel.quietGone(g.id); state.say(scope, "Kept. ${g.name} stays marked as deleted")
                }
            }
            if (inUse) row { LinkRow(Icons.Rounded.DeleteOutline, Tint.DANGER, "Remove from Akashic", "Delete the saved values and disconnect it", danger = true) { removing = true } }
            else row { LinkRow(Icons.Rounded.DeleteOutline, Tint.NEUTRAL, "Forget it", "Take it off the list") { state.vercel.forgetGone(g.id); state.pop() } }
        }
    }
    if (removing) {
        val values = kept.sumOf { it.entries.size }
        ConfirmDelete(
            "Remove ${g.name}?",
            (if (kept.isEmpty()) "" else "Its $values saved ${if (values == 1) "value is" else "values are"} deleted from Akashic. The project is gone from Vercel, so this is the last copy. ") +
                (if (holders.isEmpty()) "" else "It's disconnected from ${holders.joinToString(", ") { it.name }}."),
            confirm = "Remove",
            onCancel = { removing = false },
        ) {
            removing = false
            removeGone(state, g)
            state.say(scope, "Removed ${g.name}")
            state.pop()
        }
    }
}
