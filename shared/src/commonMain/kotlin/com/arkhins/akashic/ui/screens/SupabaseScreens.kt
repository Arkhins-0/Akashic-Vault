package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import com.arkhins.akashic.dev.known
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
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
import com.arkhins.akashic.sync.DbSource
import com.arkhins.akashic.dev.DbUses
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.SupabaseClient
import com.arkhins.akashic.sync.SupabaseException
import com.arkhins.akashic.sync.SupabaseHealth
import com.arkhins.akashic.sync.SupabaseKey
import com.arkhins.akashic.sync.SupabasePooler
import com.arkhins.akashic.sync.SupabaseProject
import com.arkhins.akashic.ui.AppState
import androidx.compose.material.icons.rounded.Folder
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

private const val SUPABASE_SITE = "supabase.com"

internal fun SupabaseHealth.tint(): Tint = when (this) {
    SupabaseHealth.HEALTHY -> Tint.ENV
    SupabaseHealth.PAUSED -> Tint.NEUTRAL
    SupabaseHealth.CHANGING -> Tint.API
    SupabaseHealth.UNHEALTHY -> Tint.DANGER
}

internal fun SupabaseHealth.word(): String = when (this) {
    SupabaseHealth.HEALTHY -> "Healthy"
    SupabaseHealth.PAUSED -> "Paused"
    SupabaseHealth.CHANGING -> "Starting"
    SupabaseHealth.UNHEALTHY -> "Unhealthy"
}

@Composable
fun SupabaseScreen(state: AppState) {
    val v by state.supabase.state.collectAsState()
    LaunchedEffect(Unit) { state.supabase.load() }
    when (val s = v) {
        KeyState.NotSetUp -> NotHere(state, "Supabase", Brands.Supabase)
        KeyState.SignedOut -> KeySignIn(
            state, "Supabase", Brands.Supabase, "Projects, API keys and the database address", "Access token", SupabaseClient.NEW_TOKEN_URL, SUPABASE_SITE,
            "A token limited to reading is enough. To see key values it needs to read API keys and their secrets.",
            kept = { it.isToken && (it.known()?.sort?.id ?: "access") == "access" },
        ) { state.supabase.signIn(it) }
        is KeyState.SignedIn -> SupabaseProjects(state, s)
    }
}

/** Signed in: every project the token reaches, with how each is doing. */
@Composable
private fun SupabaseProjects(state: AppState, s: KeyState.SignedIn) {
    var projects by state.fetchedState<List<SupabaseProject>>("supabase-projects")
    var orgs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableStateOf(0) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var confirmSignOut by remember { mutableStateOf(false) }
    var accountsOpen by remember { mutableStateOf(false) }
    val sets by state.vault.envFiles.collectAsState()

    LaunchedEffect(round) {
        state.run("supabase-projects") {
            val c = state.supabase.client ?: return@run
            val t = state.supabase.token() ?: return@run
            error = null
            val done = withTimeoutOrNull(45_000) {
                try {
                    projects = c.projects(t).also { all -> state.supabase.reaches(all.map { it.ref }) }
                    orgs = try { c.orgs(t) } catch (_: SupabaseException) { emptyMap() }
                    // Older sign-ins took the first organization's name for the account's.
                    if (orgs.isNotEmpty()) state.supabase.rename(com.arkhins.akashic.sync.supabaseName(c.profile(t), orgs))
                } catch (e: SupabaseException) { error = e.message }
                true
            }
            if (done == null) error = "Supabase is taking too long to answer. Tap Reload to try again."
        }
    }

    Page {
        TopBar({ state.pop() }) {
            RefreshAction { projects = null; round++ }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { accountsOpen = true }
        }
        val orgLine = when {
            orgs.size > 1 -> "${orgs.size} organizations"
            orgs.size == 1 && orgs.values.first() != s.name -> orgs.values.first()
            else -> null
        }
        DetailHeader("Supabase", if (s.name == "Supabase") "Projects" else s.name, orgLine, DBT) { TintTile(Brands.Supabase, DBT, 84.dp) }
        val list = projects
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> Busy()
            list.isEmpty() -> SoftNote("No projects here.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                BentoLead(
                    Bento(Icons.Rounded.Storage, DBT, "Projects", "${list.size}", dots = list.take(3).map { it.health.tint() to "${it.name} · ${it.health.word()}" }) {},
                    listOf(
                        Bento(Icons.Rounded.Bolt, Tint.ENV, "Healthy", "${list.count { it.health == SupabaseHealth.HEALTHY }}") {},
                        Bento(Icons.Rounded.Lock, Tint.NEUTRAL, "Paused", "${list.count { it.health == SupabaseHealth.PAUSED }}") {},
                    ),
                )
                val kept = sets.filter { DbSets.isSupabase(it) }
                if (kept.isNotEmpty() || orgs.size > 1) {
                    LayerHeader(Icons.Rounded.Folder, Tint.PROJECT, "Kept in projects")
                    BentoGroup(listOfNotNull(
                        if (kept.isNotEmpty()) Bento(Icons.Rounded.Key, Tint.PROJECT, if (kept.size == 1) "Key set" else "Key sets", "${kept.size}", "In ${list.count { p -> kept.any { it.remoteId == p.ref } }} of ${list.size}") {} else null,
                        if (orgs.size > 1) Bento(Icons.Rounded.Business, Tint.CLOUD, "Orgs", "${orgs.size}") {} else null,
                    ))
                }
                if (list.size > 8) VaultTextField(filter, { filter = it }, "Search projects", FormPadding.padding(top = 8.dp, bottom = 8.dp).sinkAway())
                val shown = list.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
                @Composable
                fun Projects(items: List<SupabaseProject>) = Group {
                    items.forEach { p ->
                        val saved = sets.any { DbSets.isSupabase(it) && it.remoteId == p.ref }
                        row {
                            LinkRow(Brands.Supabase, p.health.tint(), p.name,
                                listOfNotNull(p.region.takeIf { it.isNotBlank() }, if (saved) "Saved" else null).joinToString(" · "),
                                value = p.health.word()) { state.push(Screen.SupabaseProjectView(p.ref, p.name)) }
                        }
                    }
                }
                val byOrg = shown.groupBy { it.org }
                if (orgs.size > 1 || byOrg.size > 1) {
                    // Each organization the token reaches, with its projects; one with none says so.
                    val keys = (orgs.keys + byOrg.keys).distinct().sortedBy { (orgs[it] ?: it).lowercase() }
                    keys.forEach { k ->
                        val items = byOrg[k].orEmpty()
                        if (items.isEmpty() && filter.isNotBlank()) return@forEach
                        LayerHeader(Icons.Rounded.Business, Tint.CLOUD, orgs[k]?.ifBlank { null } ?: k.ifBlank { "No organization" },
                            if (items.size == 1) "1 project" else "${items.size} projects")
                        if (items.isEmpty()) QuietLine("No projects") else Projects(items)
                    }
                } else {
                    LayerHeader(Icons.Rounded.Storage, DBT, "Projects")
                    Projects(shown)
                }
                if (shown.isEmpty()) SoftNote("No project matches.", Tint.NEUTRAL)
            }
        }
    }
    if (confirmSignOut) KeySignOutSheet(state, state.supabase, "Supabase", "Access token", SUPABASE_SITE, { confirmSignOut = false }) { confirmSignOut = false; state.signedOutOf("supabase"); projects = null; round++ }
    if (accountsOpen) KeyAccountsSheet(state, state.supabase, "Supabase", Brands.Supabase, DBT, "Access token", "supabase", { accountsOpen = false }, { state.supabase.signIn(it) }, { confirmSignOut = true }, kept = { it.isToken && (it.known()?.sort?.id ?: "access") == "access" }) { projects = null; round++ }
}

/** What a key is called on the page: the legacy pair by name, the newer ones by kind. */
internal fun SupabaseKey.title(): String = when {
    type == "legacy" -> name
    secret -> "Secret" + if (name.equals("default", true) || name.isBlank()) "" else " · $name"
    else -> "Publishable" + if (name.equals("default", true) || name.isBlank()) "" else " · $name"
}

/** One project: its address and API keys, how its database is reached, and where the vault uses them. */
@Composable
fun SupabaseProjectScreen(state: AppState, ref: String, name: String) {
    val sets by state.vault.envFiles.collectAsState()
    var project by remember(ref) { mutableStateOf<SupabaseProject?>(null) }
    var keys by remember(ref) { mutableStateOf<List<SupabaseKey>?>(null) }
    var keysNote by remember(ref) { mutableStateOf<String?>(null) }
    var pooler by remember(ref) { mutableStateOf<List<SupabasePooler>>(emptyList()) }
    var secrets by remember(ref) { mutableStateOf<List<String>>(emptyList()) }
    var requests by remember(ref) { mutableStateOf<List<Pair<Long, Long>>?>(null) }
    var error by remember(ref) { mutableStateOf<String?>(null) }
    var round by remember(ref) { mutableStateOf(0) }
    val uri = LocalUriHandler.current

    LaunchedEffect(ref, round) {
        state.supabase.load()
        val c = state.supabase.client ?: run { error = "Supabase isn't available here."; return@LaunchedEffect }
        val t = state.supabase.token(ref) ?: run { error = "Connect Supabase first."; return@LaunchedEffect }
        error = null; keysNote = null
        val done = withTimeoutOrNull(45_000) {
            try {
                coroutineScope {
                    val p = async { runCatching { c.projects(t).firstOrNull { it.ref == ref } }.getOrNull() }
                    // A token limited to some permissions is refused part by part: each part that can be read still shows.
                    val k = async { try { c.keys(t, ref) } catch (e: SupabaseException) { if (e.status == 403) { keysNote = "This token isn't allowed to read API keys."; emptyList() } else throw e } }
                    val po = async { c.pooler(t, ref) }
                    val se = async { c.secretNames(t, ref) }
                    project = p.await(); pooler = po.await(); secrets = se.await(); keys = k.await()
                }
            } catch (e: SupabaseException) { error = e.message }
            true
        }
        if (done == null) error = "Supabase is taking too long to answer. Tap Reload to try again."
    }
    // Requests a day, on their own: Supabase may refuse them to a token that reads the rest.
    LaunchedEffect(ref, round) {
        val c = state.supabase.client ?: return@LaunchedEffect
        val t = state.supabase.token(ref) ?: return@LaunchedEffect
        requests = withTimeoutOrNull(30_000) { try { c.apiCounts(t, ref) } catch (e: SupabaseException) { null } }
    }

    val p = project
    val tint = p?.health?.tint() ?: DBT
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Supabase") { runCatching { uri.openUri("https://supabase.com/dashboard/project/$ref") } }
            RefreshAction { keys = null; round++ }
        }
        DetailHeader("Supabase", name, listOfNotNull(p?.health?.word(), p?.region?.takeIf { it.isNotBlank() }, p?.postgres?.takeIf { it.isNotBlank() }?.let { "Postgres $it" }).joinToString(" · ").ifBlank { null }, tint) {
            TintTile(Brands.Supabase, tint, 84.dp)
        }
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        val list = keys
        if (list == null) { if (error == null) Busy(); return@Page }
        SupabaseRequests(requests)
        if (p?.health == SupabaseHealth.PAUSED) SoftNote("This project is paused. Its keys still read, but nothing answers at its address until it's restored on Supabase.", Tint.NEUTRAL, Icons.Rounded.Info)

        val url = "https://$ref.supabase.co"
        LayerHeader(Icons.Rounded.Key, DBT, "API", "tap to copy")
        Group {
            row { CopyRow(state, Icons.Rounded.Language, "Project URL", url, "Project URL", url) }
            list.forEach { k ->
                row { CopyRow(state, if (k.secret) Icons.Rounded.Lock else Icons.Rounded.Public, k.title(), k.value?.let(::tail) ?: "Hidden from this token", k.title(), k.value, if (k.secret) Tint.API else DBT) }
            }
        }
        keysNote?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        if (keysNote == null && list.any { it.value == null }) SoftNote("Some values are hidden. A token that may read API key secrets shows them.", Tint.API, Icons.Rounded.Info)

        // The password Supabase shows only once, the ways into the database with it filled in, and blocks ready to paste.
        SupabaseConnect(state, name, ref, p?.dbHost?.takeIf { it.isNotBlank() } ?: "db.$ref.supabase.co", list, pooler, sets)

        if (secrets.isNotEmpty()) {
            // Only the names can be read. A green one has a value under that name somewhere in the vault.
            val held = remember(sets) { sets.flatMap { s -> s.entries.filter { it.value.isNotBlank() && !it.gone }.map { it.key.uppercase() } }.toSet() }
            LayerHeader(Icons.Rounded.Bolt, DBT, "Edge Function secrets", "green is in the vault")
            ChipRow(FormPadding.padding(bottom = 4.dp)) { secrets.forEach { n -> Chip(com.arkhins.akashic.dev.Cut.middle(n, 30), if (n.uppercase() in held) Tint.ENV else Tint.NEUTRAL) } }
        }

        val live = remember(list, ref) { DbSets.supabaseEntries(ref, list) }
        val saved = sets.firstOrNull { DbSets.isSupabase(it) && it.remoteId == ref }
        val uses = remember(sets, list, ref) { DbUses.supabase(sets, ref, list, sets.filter { DbSets.isSupabase(it) && it.remoteId == ref }.map { it.id }.toSet()) }
        SavedCopy(state, "Supabase", saved, live, uses) {
            EnvFile(project = name, environment = "", entries = live, kind = Service.OTHER.id, service = DbSets.SUPABASE, remoteId = ref)
        }
        UsedIn(state, "Supabase", uses, "an old key")

        // What is in the project, read now and kept nowhere. A paused project answers nothing.
        if (p?.health != SupabaseHealth.PAUSED) {
            LiveTables(state, remember(ref) { DbSource.Supabase(ref) }, "Supabase · $name", round, DbBrowse.SUPABASE_OWN)
            LiveBuckets(state, ref, round)
        }
    }
}
