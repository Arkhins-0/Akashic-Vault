package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.DbBrowse
import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.DbUses
import com.arkhins.akashic.dev.PgUrl
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.sync.DbSource
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.NeonBranch
import com.arkhins.akashic.sync.NeonClient
import com.arkhins.akashic.sync.NeonEndpoint
import com.arkhins.akashic.sync.NeonException
import com.arkhins.akashic.sync.NeonOrg
import com.arkhins.akashic.sync.NeonProject
import com.arkhins.akashic.sync.NeonRole
import com.arkhins.akashic.ui.AppState
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Business
import com.arkhins.akashic.ui.components.BentoLead
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.EnvFile
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

private const val NEON_SITE = "console.neon.tech"

@Composable
fun NeonScreen(state: AppState) {
    val v by state.neon.state.collectAsState()
    LaunchedEffect(Unit) { state.neon.load() }
    when (val s = v) {
        KeyState.NotSetUp -> NotHere(state, "Neon", Brands.Neon)
        KeyState.SignedOut -> KeySignIn(
            state, "Neon", Brands.Neon, "Projects, branches and connection strings", "API key", NeonClient.NEW_KEY_URL, NEON_SITE,
            "Any key works: your own, an organization's, or one for a single project.",
        ) { state.neon.signIn(it) }
        is KeyState.SignedIn -> NeonProjects(state, s)
    }
}

/** Signed in: the organization, then its projects. */
@Composable
private fun NeonProjects(state: AppState, s: KeyState.SignedIn) {
    var projects by state.fetchedState<List<NeonProject>>("neon-projects:${s.orgId}")
    var orgs by remember { mutableStateOf<List<NeonOrg>>(state.neon.orgs) }
    var error by remember(s.orgId) { mutableStateOf<String?>(null) }
    var round by remember { mutableStateOf(0) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var confirmSignOut by remember { mutableStateOf(false) }
    var accountsOpen by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<String?>(null) }
    val sets by state.vault.envFiles.collectAsState()

    LaunchedEffect(s.orgId, round) {
        state.run("neon-projects:${s.orgId}") {
            val c = state.neon.client ?: return@run
            val t = state.neon.token() ?: return@run
            error = null
            val done = withTimeoutOrNull(45_000) {
                try {
                    projects = c.projects(t, state.neon.orgId()).also { all -> state.neon.alsoReaches(all.map { it.id }); state.usage.record(com.arkhins.akashic.sync.UsageLog.neon(all)) }
                    plan = runCatching { c.plan(t) }.getOrNull()
                } catch (e: NeonException) { error = e.message }
                true
            }
            if (done == null) error = "Neon is taking too long to answer. Tap Reload to try again."
        }
    }
    LaunchedEffect(Unit) { orgs = state.neon.readOrgs() }

    Page {
        TopBar({ state.pop() }) {
            RefreshAction { projects = null; round++ }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { accountsOpen = true }
        }
        DetailHeader("Neon", s.orgName.ifBlank { s.name }, if (s.orgName.isNotBlank() && s.orgName != s.name) s.name else null, DBT) { TintTile(Brands.Neon, DBT, 84.dp) }
        if (orgs.size > 1) ChipRow(FormPadding.padding(bottom = 8.dp)) {
            orgs.forEach { o -> Chip(o.name, selected = o.id == s.orgId, onClick = { state.neon.useOrg(o.id, o.name) }) }
        }
        val list = projects
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> Busy()
            list.isEmpty() -> SoftNote("No projects here.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                val regions = list.map { it.region }.filter { it.isNotBlank() }.distinct()
                BentoLead(
                    Bento(Icons.Rounded.Storage, DBT, "Projects", "${list.size}", dots = list.take(3).map { DBT to it.name }) {},
                    listOfNotNull(
                        if (regions.isNotEmpty()) Bento(Icons.Rounded.Place, Tint.CLOUD, "Regions", "${regions.size}", regions.take(2).joinToString(" · ")) {} else null,
                        if (orgs.size > 1) Bento(Icons.Rounded.Business, Tint.CLOUD, "Orgs", "${orgs.size}") {} else null,
                    ),
                )
                val kept = sets.filter { DbSets.isNeon(it) }
                if (kept.isNotEmpty()) {
                    LayerHeader(Icons.Rounded.Folder, Tint.PROJECT, "Kept in projects")
                    val inProjects = list.count { p -> kept.any { it.remoteId.substringBefore('/') == p.id } }
                    BentoGroup(listOf(Bento(Icons.Rounded.Link, Tint.PROJECT, "Connection sets", "${kept.size}", if (inProjects == 1) "In 1 project" else "In $inProjects projects") {}))
                }
                NeonUsage(state, list, neonFree(plan))
                if (list.size > 8) VaultTextField(filter, { filter = it }, "Search projects", FormPadding.padding(top = 8.dp, bottom = 8.dp).sinkAway())
                LayerHeader(Icons.Rounded.Storage, DBT, "Projects", "${list.size}")
                val shown = list.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
                Group {
                    shown.forEach { p ->
                        val saved = sets.count { DbSets.isNeon(it) && it.remoteId.substringBefore('/') == p.id }
                        row {
                            LinkRow(Brands.Neon, DBT, p.name, listOfNotNull(if (p.pgVersion > 0) "Postgres ${p.pgVersion}" else null, p.region.takeIf { it.isNotBlank() }).joinToString(" · "),
                                value = if (saved > 0) "Saved" else null) { state.push(Screen.NeonProjectView(p.id, p.name)) }
                        }
                    }
                }
                if (shown.isEmpty()) SoftNote("No project matches.", Tint.NEUTRAL)
            }
        }
    }
    if (confirmSignOut) KeySignOutSheet(state, state.neon, "Neon", "API key", NEON_SITE, { confirmSignOut = false }) { confirmSignOut = false; state.signedOutOf("neon"); projects = null; round++ }
    if (accountsOpen) KeyAccountsSheet(state, state.neon, "Neon", Brands.Neon, DBT, "API key", "neon", { accountsOpen = false }, { state.neon.signIn(it) }, { confirmSignOut = true }) { projects = null; round++ }
}

/** The role an app would sign in as: the owner of [database] when it's listed, else the first that isn't Neon's own. */
internal fun pickRole(roles: List<NeonRole>, database: String, owner: String?): String? =
    roles.firstOrNull { it.name == owner }?.name ?: roles.firstOrNull { it.name == database + "_owner" }?.name ?: roles.firstOrNull { !it.protected }?.name ?: roles.firstOrNull()?.name

/** One project: its branches, and for the branch, database and role picked, the connection strings and where the vault uses them. */
@Composable
fun NeonProjectScreen(state: AppState, id: String, name: String) {
    val sets by state.vault.envFiles.collectAsState()
    var branches by remember(id) { mutableStateOf<List<NeonBranch>?>(null) }
    var endpoints by remember(id) { mutableStateOf<List<NeonEndpoint>>(emptyList()) }
    var project by remember(id) { mutableStateOf<NeonProject?>(null) }
    var branch by remember(id) { mutableStateOf<String?>(null) }
    var databases by remember(id) { mutableStateOf<List<String>>(emptyList()) }
    var roles by remember(id) { mutableStateOf<List<NeonRole>>(emptyList()) }
    var database by remember(id) { mutableStateOf<String?>(null) }
    var role by remember(id) { mutableStateOf<String?>(null) }
    var pooled by remember(id) { mutableStateOf<String?>(null) }
    var direct by remember(id) { mutableStateOf<String?>(null) }
    var reading by remember(id) { mutableStateOf(false) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var uriNote by remember(id) { mutableStateOf<String?>(null) }
    var round by remember(id) { mutableStateOf(0) }
    var tableCount by remember(id) { mutableStateOf<Int?>(null) }
    var plan by remember(id) { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current

    // The project: its branches and the hosts they are reached at.
    LaunchedEffect(id, round) {
        state.neon.load()
        val c = state.neon.client ?: run { error = "Neon isn't available here."; return@LaunchedEffect }
        val t = state.neon.token(id) ?: run { error = "Connect Neon first."; return@LaunchedEffect }
        error = null
        val done = withTimeoutOrNull(45_000) {
            try {
                coroutineScope {
                    val b = async { c.branches(t, id) }
                    val e = async { c.endpoints(t, id) }
                    val p = async { runCatching { c.projects(t, state.neon.orgId(id)).firstOrNull { it.id == id } }.getOrNull() }
                    val pl = async { runCatching { c.plan(t) }.getOrNull() }
                    val list = b.await()
                    endpoints = e.await()
                    project = p.await()?.also { state.usage.record(com.arkhins.akashic.sync.UsageLog.neon(listOf(it))) }
                    plan = pl.await()
                    // A saved copy says which branch was being looked at.
                    val kept = sets.firstOrNull { DbSets.isNeon(it) && it.remoteId.substringBefore('/') == id }?.remoteId?.substringAfter('/', "")
                    if (branch == null || list.none { it.id == branch }) branch = list.firstOrNull { it.id == kept }?.id ?: list.firstOrNull()?.id
                    branches = list
                }
            } catch (e: NeonException) { error = e.message }
            true
        }
        if (done == null) error = "Neon is taking too long to answer. Tap Reload to try again."
    }
    // The branch: its databases and roles.
    LaunchedEffect(id, branch, round) {
        val b = branch ?: return@LaunchedEffect
        val c = state.neon.client ?: return@LaunchedEffect
        val t = state.neon.token(id) ?: return@LaunchedEffect
        withTimeoutOrNull(45_000) {
            try {
                coroutineScope {
                    val d = async { c.databases(t, id, b) }
                    val r = async { c.roles(t, id, b) }
                    databases = d.await(); roles = r.await()
                    if (database !in databases) database = databases.firstOrNull()
                    if (roles.none { it.name == role }) role = pickRole(roles, database.orEmpty(), null)
                }
            } catch (e: NeonException) { error = e.message }
        }
    }
    // The connection strings of what's picked.
    LaunchedEffect(id, branch, database, role, round) {
        val b = branch; val d = database; val r = role
        pooled = null; direct = null; uriNote = null
        if (b == null || d == null || r == null) return@LaunchedEffect
        val c = state.neon.client ?: return@LaunchedEffect
        val t = state.neon.token(id) ?: return@LaunchedEffect
        reading = true
        withTimeoutOrNull(45_000) {
            try {
                coroutineScope {
                    val p = async { c.connectionUri(t, id, b, d, r, true) }
                    val s = async { c.connectionUri(t, id, b, d, r, false) }
                    pooled = p.await(); direct = s.await()
                }
            } catch (e: NeonException) { uriNote = e.message }
        }
        reading = false
    }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Neon") { runCatching { uri.openUri("https://console.neon.tech/app/projects/$id") } }
            RefreshAction { branches = null; round++ }
        }
        DetailHeader("Neon", name, project?.let { p -> listOfNotNull(if (p.pgVersion > 0) "Postgres ${p.pgVersion}" else null, p.region.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { null } }, DBT) {
            TintTile(Brands.Neon, DBT, 84.dp)
        }
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        val list = branches
        if (list == null) { if (error == null) Busy(); return@Page }
        StatTiles(listOf(
            Stat(Icons.AutoMirrored.Rounded.CallSplit, DBT, "${list.size}", if (list.size == 1) "Branch" else "Branches"),
            Stat(Icons.Rounded.TableChart, Tint.ENV, tableCount?.toString() ?: "–", if (tableCount == 1) "Table" else "Tables"),
            // What the branch holds when Neon says; how many can sign in when it doesn't.
            list.firstOrNull { it.id == branch }?.bytes?.takeIf { it > 0 }?.let { Stat(Icons.Rounded.DataUsage, Tint.API, DbBrowse.size(it), "Data") }
                ?: Stat(Icons.Rounded.Person, Tint.API, "${roles.count { !it.protected }}", if (roles.count { !it.protected } == 1) "Role" else "Roles"),
        ))
        project?.let { NeonProjectUsage(state, it, neonFree(plan)) }
        // Each branch has its own data, hosts and passwords, so everything below is for the one picked.
        LayerHeader(Icons.AutoMirrored.Rounded.CallSplit, DBT, "Branch", list.firstOrNull { it.id == branch }?.state?.takeIf { it.isNotBlank() && it != "ready" })
        ChipRow(FormPadding.padding(bottom = 4.dp)) {
            list.forEach { b -> Chip(b.name + if (b.default && list.size > 1) " · default" else "", selected = b.id == branch, onClick = { branch = b.id }) }
        }

        // Which database and which role, only when there is a choice. Neon's own roles aren't for apps.
        LayerHeader(Icons.Rounded.Link, DBT, "Connection", listOfNotNull(database, role).joinToString(" · ").ifBlank { null })
        val pickable = roles.filter { !it.protected }.ifEmpty { roles }
        if (databases.size > 1) ChipRow(FormPadding.padding(bottom = 8.dp)) {
            databases.forEach { d -> Chip(d, Tint.ENV, selected = d == database, onClick = { database = d }) }
        }
        if (pickable.size > 1) ChipRow(FormPadding.padding(bottom = 8.dp)) {
            pickable.forEach { r -> Chip(r.name, Tint.API, selected = r.name == role, onClick = { role = r.name }) }
        }
        val p = pooled; val d = direct
        when {
            uriNote != null -> SoftNote(uriNote!!, Tint.API, Icons.Rounded.Info)
            p == null && d == null -> if (reading) Busy() else SoftNote("No database or role on this branch yet.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> Group {
                // The two differ only at the start of the host, so that is what each row shows.
                p?.let { row { CopyRow(state, Icons.Rounded.Hub, "Pooled", PgUrl.parse(it)?.host?.substringBefore('.') ?: tail(it), "Pooled connection string", it) } }
                d?.let { row { CopyRow(state, Icons.Rounded.Bolt, "Direct", PgUrl.parse(it)?.host?.substringBefore('.') ?: tail(it), "Direct connection string", it) } }
            }
        }

        val b = branch ?: return@Page
        val live = DbSets.neonEntries(p, d)
        val branchName = list.firstOrNull { it.id == b }?.name.orEmpty()
        val saved = sets.firstOrNull { DbSets.isNeon(it) && it.remoteId == DbSets.neonId(id, b) }
        val uses = remember(sets, endpoints, p, d) { DbUses.neon(sets, endpoints.map { it.id }.toSet(), listOfNotNull(p, d), sets.filter { DbSets.isNeon(it) }.map { it.id }.toSet()) }
        SavedCopy(state, "Neon", saved, live, uses) {
            EnvFile(project = name, environment = branchName, entries = live, kind = Service.OTHER.id, service = DbSets.NEON, remoteId = DbSets.neonId(id, b))
        }
        UsedIn(state, "Neon", uses, "an old password")

        // What is in the database picked, read now and kept nowhere.
        val dbName = database; val roleName = role
        LiveTables(state, if (dbName != null && roleName != null && uriNote == null && (p != null || d != null)) DbSource.Neon(id, b, dbName, roleName) else null,
            "Neon · ${dbName.orEmpty()}", round, onRead = { tableCount = it })
    }
}
