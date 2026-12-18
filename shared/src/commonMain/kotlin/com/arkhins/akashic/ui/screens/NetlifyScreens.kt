package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.RefreshAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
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
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.netlifyContextLabel
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.sync.CfVar
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.NetlifyClient
import com.arkhins.akashic.sync.NetlifyEnv
import com.arkhins.akashic.sync.NetlifyException
import com.arkhins.akashic.sync.NetlifySite
import com.arkhins.akashic.sync.NetlifyVar
import com.arkhins.akashic.ui.AppState
import androidx.compose.material.icons.rounded.Folder
import com.arkhins.akashic.ui.components.BentoLead
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.GridTile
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
import com.arkhins.akashic.vault.allRepos

/** Netlify's pages wear the cloud colour, like every hosting service. */
private val NF = Tint.CLOUD

/** The site where tokens are made and kept. */
private const val NF_SITE = "Netlify"

/** Netlify as a tile on the You tab. */
@Composable
fun netlifyTile(state: AppState): GridTile {
    val v by state.netlify.state.collectAsState()
    return GridTile(Brands.Netlify, if (v == KeyState.NotSetUp) Tint.NEUTRAL else NF, "Netlify", v.line()) { state.push(Screen.Netlify) }
}

/** The Netlify row in a card, on the Account page. */
@Composable
fun NetlifyLinkRow(state: AppState) {
    val v by state.netlify.state.collectAsState()
    LinkRow(Brands.Netlify, if (v == KeyState.NotSetUp) Tint.NEUTRAL else NF, "Netlify", v.line()) { state.push(Screen.Netlify) }
}

@Composable
fun NetlifyScreen(state: AppState) {
    val v by state.netlify.state.collectAsState()
    LaunchedEffect(Unit) { state.netlify.load() }
    when (val s = v) {
        KeyState.NotSetUp -> NotHere(state, "Netlify", Brands.Netlify)
        KeyState.SignedOut -> KeySignIn(
            state, "Netlify", Brands.Netlify, "Your sites, and each one's environment variables for every deploy context", "Personal access token", NetlifyClient.NEW_TOKEN_URL, NF_SITE,
            "User settings › Applications › Personal access tokens › New access token. A Netlify token can do all your account can; Akashic only reads with it: your sites and their variables.",
        ) { state.netlify.signIn(it) }
        is KeyState.SignedIn -> NetlifyHome(state, s)
    }
}

/** The saved sets that are a copy of [site]: made from it, or typed in under its name. */
private fun setsOf(sets: List<EnvFile>, site: NetlifySite): List<EnvFile> =
    sets.filter { it.serviceKind == Service.NETLIFY && (it.remoteId == site.id || it.remoteId.isBlank() && it.project.equals(site.name, ignoreCase = true)) }

/** Signed in: every site the token reaches, with how much of each is kept here. */
@Composable
private fun NetlifyHome(state: AppState, s: KeyState.SignedIn) {
    var sites by remember { mutableStateOf(state.netlify.sites) }
    var error by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableStateOf(0) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var accountsOpen by remember { mutableStateOf(false) }
    val sets by state.vault.envFiles.collectAsState()

    LaunchedEffect(round) {
        state.run("netlify-sites") {
            val c = state.netlify.client ?: return@run
            val t = state.netlify.token() ?: return@run
            error = null
            try { sites = c.sites(t).also { state.netlify.sites = it; state.netlify.reaches(it.map { site -> site.id }) } } catch (e: NetlifyException) { error = e.message }
        }
    }

    Page {
        TopBar({ state.pop() }) {
            RefreshAction { sites = null; round++ }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { accountsOpen = true }
        }
        val list = sites
        val teams = list.orEmpty().map { it.accountName }.filter { it.isNotBlank() }.distinct()
        DetailHeader("Netlify", s.name, teams.singleOrNull()?.takeIf { it != s.name } ?: teams.size.takeIf { it > 1 }?.let { "$it teams" }, NF) { TintTile(Brands.Netlify, NF, 84.dp) }
        when {
            error != null && list == null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> Busy()
            else -> {
                val saved = list.count { setsOf(sets, it).isNotEmpty() }
                BentoLead(
                    Bento(Icons.Rounded.Language, NF, "Sites", "${list.size}", dots = list.take(3).map { NF to it.name }) {},
                    listOf(
                        Bento(Icons.Rounded.Public, NF, "Domains", "${list.count { it.customDomain.isNotBlank() }}") {},
                        Bento(Icons.Rounded.Link, Tint.PROJECT, "From a repo", "${list.count { it.repo.isNotBlank() }}") {},
                    ),
                )
                if (saved > 0) {
                    LayerHeader(Icons.Rounded.Folder, Tint.PROJECT, "Kept in projects")
                    val total = list.sumOf { setsOf(sets, it).size }
                    BentoGroup(listOf(Bento(Icons.Rounded.Lock, Tint.PROJECT, if (total == 1) "Value set" else "Value sets", "$total", if (saved == 1) "In 1 site" else "In $saved sites") {}))
                }
                error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
                if (list.isEmpty()) SoftNote("No sites on this account yet.", Tint.NEUTRAL, Icons.Rounded.Info)
                else {
                    LayerHeader(Icons.Rounded.Language, NF, "Sites", "${list.size}")
                    Group {
                        list.forEach { site ->
                            val kept = setsOf(sets, site).size
                            row {
                                LinkRow(
                                    Brands.Netlify, if (kept > 0) NF else Tint.NEUTRAL, site.name,
                                    listOfNotNull(site.repo.takeIf { it.isNotBlank() } ?: site.customDomain.takeIf { it.isNotBlank() }, site.accountName.takeIf { teams.size > 1 && it.isNotBlank() }).joinToString(" · ").ifBlank { null },
                                    value = if (kept > 0) "$kept saved" else null,
                                ) { state.push(Screen.NetlifySite(site.id, site.name)) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmSignOut) KeySignOutSheet(state, state.netlify, "Netlify", "Personal access token", NF_SITE, { confirmSignOut = false }) { confirmSignOut = false; state.signedOutOf("netlify"); sites = null; round++ }
    if (accountsOpen) KeyAccountsSheet(state, state.netlify, "Netlify", Brands.Netlify, NF, "Personal access token", "netlify", { accountsOpen = false }, { state.netlify.signIn(it) }, { confirmSignOut = true }) { sites = null; round++ }
}

/**
 * One site: where it's served, and its variables for the deploy context picked, held against the
 * vault. Each context is saved as its own set, the way Vercel's environments are.
 */
@Composable
fun NetlifySiteScreen(state: AppState, id: String, name: String) {
    var site by remember(id) { mutableStateOf(state.netlify.sites?.firstOrNull { it.id == id }) }
    var vars by remember(id) { mutableStateOf<List<NetlifyVar>?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var round by remember(id) { mutableStateOf(0) }
    var context by remember(id) { mutableStateOf("production") }
    val uri = LocalUriHandler.current
    val sets by state.vault.envFiles.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val held = rememberHeld(state)

    LaunchedEffect(id, round) {
        val c = state.netlify.client ?: return@LaunchedEffect
        val t = state.netlify.token(id) ?: run { error = "Connect Netlify first."; return@LaunchedEffect }
        error = null
        try {
            val s = site ?: c.site(t, id) ?: run { error = "This site is no longer on Netlify."; return@LaunchedEffect }
            site = s
            vars = c.env(t, s.accountId, s.id)
        } catch (e: NetlifyException) { error = e.message }
    }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Netlify") { runCatching { uri.openUri("https://app.netlify.com/sites/${site?.name ?: name}/configuration/env") } }
            RefreshAction { vars = null; round++ }
        }
        val s = site
        DetailHeader("Netlify site", s?.name ?: name, s?.repo?.takeIf { it.isNotBlank() }?.let { r -> s.branch.takeIf { it.isNotBlank() }?.let { "$r · $it" } ?: r }, NF) { TintTile(Brands.Netlify, NF, 84.dp) }
        val v = vars
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            s == null || v == null -> Busy()
            else -> {
                val links = listOf(s.customDomain.takeIf { it.isNotBlank() }?.let { "https://$it" }, s.url.takeIf { it.isNotBlank() }).filterNotNull().distinct()
                if (links.isNotEmpty()) {
                    LayerHeader(Icons.Rounded.Link, NF, "Addresses", "tap to copy")
                    Group { links.forEach { l -> row { CopyRow(state, Icons.Rounded.Language, l.removePrefix("https://"), if (l.endsWith(".netlify.app")) "netlify.app" else "Custom domain", "Address", l, NF) } } }
                }

                // One deploy context at a time, as Netlify's own page shows them.
                val contexts = remember(v) { NetlifyEnv.contexts(v) }
                val here = remember(v, context) { NetlifyEnv.entries(v, context) }
                LayerHeader(Icons.Rounded.Tune, NF, "Variables", if (v.isEmpty()) "none" else "${here.size} in ${netlifyContextLabel(context).lowercase()}")
                if (v.isEmpty()) QuietLine("No environment variables on this site")
                else {
                    FilterChips(contexts.map { it to netlifyContextLabel(it) }, context) { context = it }
                    if (here.isEmpty()) QuietLine("Nothing is set for this context")
                    else Group { here.forEach { e -> row { CfVarRow(state, CfVar(e.key, e.value.takeIf { it.isNotEmpty() }, secret = true), held, "Netlify", NF, "Netlify") } } }
                    val hidden = here.count { it.value.isEmpty() }
                    if (hidden > 0) SoftNote("Netlify keeps ${if (hidden == 1) "1 secret value" else "$hidden secret values"} back. ${if (hidden == 1) "It is" else "They are"} saved by name, for you to fill in here.", Tint.NEUTRAL, Icons.Rounded.Lock)
                }

                // The copy kept here: one set for this context, in the project that builds from the same repo when there is one.
                val live = remember(v, context, s) { NetlifyEnv.set(s, v, context) }
                val saved = setsOf(sets, s).firstOrNull { it.environment == context }
                val home = projects.firstOrNull { p -> s.repo.isNotBlank() && p.allRepos.any { it.equals(s.repo, ignoreCase = true) } }
                SavedCopy(state, "Netlify", saved, if (here.isEmpty()) emptyList() else live, emptyList(), suggest = home?.let { it to s.repo }) {
                    EnvFile(project = s.name, environment = context, entries = live, kind = Service.NETLIFY.storedKind, service = Service.NETLIFY.label, remoteId = s.id)
                }
            }
        }
    }
}
