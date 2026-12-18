package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.HostingNode
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.VERCEL_TARGETS
import com.arkhins.akashic.dev.netlifyContextLabel
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.vercelBranch
import com.arkhins.akashic.dev.vercelPlaceLabel
import com.arkhins.akashic.dev.vercelTarget
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.ActionsScope
import com.arkhins.akashic.sync.CfPages
import com.arkhins.akashic.sync.CfVar
import com.arkhins.akashic.sync.GitHubState
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.NeonBranch
import com.arkhins.akashic.sync.NeonClient
import com.arkhins.akashic.sync.NeonException
import com.arkhins.akashic.sync.NeonProject
import com.arkhins.akashic.sync.NetlifyEnv
import com.arkhins.akashic.sync.NetlifySite
import com.arkhins.akashic.sync.NetlifyVar
import com.arkhins.akashic.sync.SupabaseKey
import com.arkhins.akashic.sync.VercelEnv
import com.arkhins.akashic.sync.VercelProject
import com.arkhins.akashic.sync.cfPart
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.RemoteCopy
import kotlinx.coroutines.launch

/*
 * "Get from GitHub", "Get from Vercel"… on a card of an app's page: what the signed-in account
 * holds for that place is read there and kept as sets, without a trip to the service's own page.
 * A variable comes with its value. A secret comes as its name, to paste into: no service gives
 * a secret back.
 */

/** One name a service holds: a variable, or a secret. [value] is null when the service keeps it back. */
class RemoteName(val name: String, val value: String?, val secret: Boolean)

/** One place a service holds values for (the repository, Production, a deploy context), ready to be kept as a set. */
class RemotePlace(val label: String, /** What it holds, as the pull-up lists it. */ val names: List<RemoteName>, val make: () -> EnvFile) {
    val values: Int get() = names.size

    /** How many come as a name only. */
    val hidden: Int get() = names.count { it.value == null }
}

/** Where the sets made from a service go: the project, and the repo and app in it. */
class Into(val projectId: String, val repo: String, val app: String)

/** Works out, from what a service gave, the places the vault has no set for yet. Reads and saves nothing. */
internal object GetHere {
    /** A repo's Actions places that hold something and aren't saved: the repository, each environment. */
    fun github(fullName: String, live: List<LiveScope>, saved: List<EnvFile>, project: ProjectItem?): List<RemotePlace> {
        val owner = fullName.substringBefore('/')
        val repo = fullName.substringAfter('/')
        val have = saved.filter { it.serviceKind == Service.GITHUB }.mapNotNull { s ->
            ActionsScope.of(s.project, s.environment)?.takeIf { it.owner.equals(owner, true) && it.repo.equals(repo, true) }?.let { Key(it.environment?.lowercase()) }
        }.toSet()
        return live.filter { (it.secrets.isNotEmpty() || it.variables.isNotEmpty()) && Key(it.environment?.lowercase()) !in have }
            .map { sc ->
                RemotePlace(sc.label, sc.variables.map { RemoteName(it.name, it.value, secret = false) } + sc.secrets.map { RemoteName(it.name, null, secret = true) }) { setFromGitHub(fullName, sc, project) }
            }
    }

    /** null (the repository) is a place too, so it is wrapped to sit in a set. */
    private data class Key(val environment: String?)

    /** A Vercel project's environments, and preview branches with values of their own, that aren't saved. */
    fun vercel(id: String, name: String, all: List<VercelEnv>, saved: List<EnvFile>, into: Into, at: Long = nowMillis()): List<RemotePlace> {
        val places = VERCEL_TARGETS.filter { tg -> all.any { it.usedIn(tg, "") } } +
            all.filter { it.gitBranch.isNotBlank() && "preview" in it.targets }.map { "preview:" + it.gitBranch }.distinct()
        fun has(env: String) = saved.any {
            it.serviceKind == Service.VERCEL && !SetPlaces.isMixedVercel(it) &&
                vercelTarget(it.environment) == vercelTarget(env) && vercelBranch(it.environment).equals(vercelBranch(env), ignoreCase = true)
        }
        return places.filterNot(::has).map { env ->
            val values = all.filter { it.usedIn(vercelTarget(env), vercelBranch(env)) }
            RemotePlace(vercelPlaceLabel(env), values.map { RemoteName(it.key, it.value, secret = it.type != "plain") }) {
                val entries = values.map { EnvEntry(it.key, it.value.orEmpty(), secret = true) }
                EnvFile(
                    project = name, environment = env, kind = Service.VERCEL.id, entries = entries, remoteId = id,
                    projectId = into.projectId, repo = into.repo, app = into.app,
                    synced = RemoteSync.baseAfter(values.map { it.remote() }, entries, at),
                    seen = RemoteCopy(at, values.map { it.remote() }),
                )
            }
        }
    }

    /** A Netlify site's deploy contexts that have variables and aren't saved. [name] is what the card calls the site. */
    fun netlify(site: NetlifySite, name: String, vars: List<NetlifyVar>, saved: List<EnvFile>, into: Into): List<RemotePlace> {
        // The ones Netlify marks secret: their value comes for local development only.
        val kept = vars.filter { it.secret }.map { it.key }.toSet()
        return NetlifyEnv.contexts(vars)
            .filter { ctx -> NetlifyEnv.entries(vars, ctx).isNotEmpty() && saved.none { it.serviceKind == Service.NETLIFY && it.environment == ctx } }
            .map { ctx ->
                val names = NetlifyEnv.entries(vars, ctx).map { e -> RemoteName(e.key, e.value.takeIf { it.isNotEmpty() || e.key !in kept }, secret = e.key in kept) }
                RemotePlace(netlifyContextLabel(ctx), names) {
                    EnvFile(
                        project = name, environment = ctx, entries = NetlifyEnv.set(site, vars, ctx), kind = Service.NETLIFY.storedKind,
                        service = Service.NETLIFY.label, remoteId = site.id, projectId = into.projectId, repo = into.repo, app = into.app,
                    )
                }
            }
    }

    /** A Cloudflare Pages project's production and preview values, or a Worker's, that aren't saved. */
    fun cloudflare(remote: CfRemote, name: String, byEnvironment: List<Pair<String, List<CfVar>>>, saved: List<EnvFile>, into: Into): List<RemotePlace> =
        byEnvironment.filter { (env, vars) -> vars.isNotEmpty() && cfSaved(saved, remote, env) == null }.map { (env, vars) ->
            RemotePlace(if (env == "worker") "Worker" else env.replaceFirstChar { it.uppercase() }, vars.map { RemoteName(it.name, if (it.secret) null else it.value, it.secret) }) {
                EnvFile(
                    project = name, environment = env, kind = Service.CLOUDFLARE.storedKind, service = Service.CLOUDFLARE.label,
                    entries = cfEntries(vars), remoteId = remote.id, projectId = into.projectId, repo = into.repo, app = into.app,
                )
            }
        }

    /** A Neon project's branches that aren't saved, each with the connection read for it. A branch with nothing to connect to is left out. */
    fun neon(project: NeonProject, name: String, branches: List<Pair<NeonBranch, List<EnvEntry>>>, saved: List<EnvFile>, into: Into): List<RemotePlace> =
        branches.filter { (b, entries) -> entries.isNotEmpty() && !neonSaved(saved, project.id, b) }.map { (b, entries) ->
            RemotePlace(b.name, entries.map { RemoteName(it.key, it.value, it.secret) }) {
                EnvFile(
                    project = name, environment = b.name, entries = entries, kind = Service.OTHER.id, service = DbSets.NEON,
                    remoteId = DbSets.neonId(project.id, b.id), projectId = into.projectId, repo = into.repo, app = into.app,
                )
            }
        }

    /** A branch is saved when a config was made from it, or one typed by hand carries its name. */
    fun neonSaved(saved: List<EnvFile>, projectId: String, b: NeonBranch): Boolean = saved.any {
        DbSets.isNeon(it) && (it.remoteId == DbSets.neonId(projectId, b.id) || it.remoteId.isBlank() && it.environment.equals(b.name, ignoreCase = true))
    }

    /** A Supabase project's address and API keys, when no config was made from the project yet. A key Supabase keeps back comes as its name. */
    fun supabase(ref: String, name: String, keys: List<SupabaseKey>, saved: List<EnvFile>, into: Into): List<RemotePlace> {
        if (saved.any { DbSets.isSupabase(it) && it.remoteId == ref }) return emptyList()
        val entries = DbSets.supabaseEntries(ref, keys)
        return listOf(RemotePlace("Keys", entries.map { RemoteName(it.key, if (it.secret && it.value.isEmpty()) null else it.value, it.secret) }) {
            EnvFile(
                project = name, environment = "", entries = entries, kind = Service.OTHER.id, service = DbSets.SUPABASE,
                remoteId = ref, projectId = into.projectId, repo = into.repo, app = into.app,
            )
        })
    }

    /** The pull-up's words: what becomes a set, and what comes as a name only. */
    fun says(where: String, places: List<RemotePlace>): String {
        val names = places.joinToString(", ") { it.label }
        val hidden = places.sumOf { it.hidden }
        val open = places.sumOf { it.values } - hidden
        return (if (places.size == 1) "$names becomes a config here" else "Each of $names becomes a config here") +
            (if (open > 0) ", with ${if (open == 1) "1 value" else "$open values"} filled in." else ".") +
            (if (hidden > 0) " ${if (hidden == 1) "1 secret comes as a name" else "$hidden secrets come as names"} to paste into: $where never gives ${if (hidden == 1) "it" else "those"} back." else "")
    }
}

/** How many names of a place show before "N more". */
private const val FOLD = 6

/**
 * What "Get from [where]" found, place by place: each variable with its value, each secret by
 * its name. A value shows as the Values setting says; a tap on its row shows or hides it.
 */
@Composable
internal fun GetList(where: String, places: List<RemotePlace>) {
    val c = MaterialTheme.colorScheme
    val view = LocalValueView.current
    Text(GetHere.says(where, places), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
    places.forEachIndexed { at, place ->
        var all by remember(places, at) { mutableStateOf(false) }
        val opened = remember(places, at) { mutableStateMapOf<Int, Boolean>() }
        val secrets = place.names.count { it.secret }
        val open = place.names.size - secrets
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(place.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Text(
                listOfNotNull(
                    if (open > 0) (if (open == 1) "1 variable" else "$open variables") else null,
                    if (secrets > 0) (if (secrets == 1) "1 secret" else "$secrets secrets") else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1,
            )
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardColor())) {
            // One more than the fold shows as itself: "1 more" would take the same room.
            val rows = if (all || place.names.size <= FOLD + 1) place.names else place.names.take(FOLD)
            rows.forEachIndexed { i, n ->
                if (i > 0) Box(Modifier.padding(start = 14.dp).fillMaxWidth().height(1.dp).background(c.outlineVariant))
                val shown = opened[i] ?: shownByDefault(n.secret, false, view)
                val value = n.value
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        .then(if (!value.isNullOrEmpty()) Modifier.clickable { opened[i] = !shown } else Modifier)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        // The whole name, on two lines when it is long: this is where names are checked.
                        Text(n.name, style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace), color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (value == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.Lock, null, Modifier.size(13.dp), tint = c.outline)
                            Text("Name only", style = MaterialTheme.typography.bodyMedium, color = c.outline, maxLines = 1)
                        } else Text(
                            when { value.isEmpty() -> "Empty"; shown -> value; else -> "•".repeat(minOf(value.length, 12).coerceAtLeast(6)) },
                            style = MaterialTheme.typography.bodyMedium, color = if (value.isEmpty()) c.outline else c.onSurfaceVariant,
                            maxLines = if (shown) 3 else 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Chip(if (n.secret) "Secret" else "Variable", if (n.secret) Tint.API else Tint.ENV)
                }
            }
            if (rows.size < place.names.size) {
                Box(Modifier.padding(start = 14.dp).fillMaxWidth().height(1.dp).background(c.outlineVariant))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { all = true }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${place.names.size - rows.size} more", style = MaterialTheme.typography.labelLarge, color = Tint.PROJECT.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, "Show all of ${place.label}", Modifier.size(22.dp), tint = Tint.PROJECT.ink)
                }
            }
        }
    }
}

/** The pull-up over a card: what was found, then Save. */
@Composable
private fun GetSheet(where: String, places: List<RemotePlace>, onCancel: () -> Unit, onSave: () -> Unit) {
    KitSheet("Save from $where?", Tint.PROJECT, Icons.Rounded.CloudDownload, onCancel) { close ->
        GetList(where, places)
        Spacer(Modifier.height(20.dp))
        MainButton("Save", Modifier.fillMaxWidth()) { close(onSave) }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
            Text("Cancel", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** The button a card shows for it: its words, whether it is reading now, and the tap. */
class GetAction(val label: String, val busy: Boolean, val run: () -> Unit)

/**
 * "Get from [where]" for one card. [read] asks the service and gives the places not saved yet;
 * null (not signed in, or nothing to ask about) gives no button. What it finds is shown first,
 * and saved on "Save".
 */
@Composable
internal fun rememberGet(state: AppState, where: String, key: Any?, read: (suspend () -> List<RemotePlace>)?): GetAction? {
    val scope = rememberCoroutineScope()
    var busy by remember(key) { mutableStateOf(false) }
    var found by remember(key) { mutableStateOf<List<RemotePlace>?>(null) }
    found?.let { places ->
        GetSheet(where, places, onCancel = { found = null }) {
            places.forEach { state.vault.saveEnv(it.make()) }
            found = null
            state.say(scope, if (places.size == 1) "Saved ${places[0].label} from $where" else "Saved ${places.size} from $where")
        }
    }
    if (read == null) return null
    return GetAction("Get from $where", busy) {
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    val places = read()
                    if (places.isEmpty()) state.say(scope, "Nothing new on $where") else found = places
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    state.say(scope, e.message?.takeIf { it.isNotBlank() } ?: "Couldn't read $where")
                } finally { busy = false }
            }
        }
    }
}

/** Reads a repo's Actions secrets and variables with the GitHub sign-in; null when not signed in. */
@Composable
internal fun rememberGitHubGet(state: AppState, fullName: String, projectId: String, sets: List<EnvFile>): GetAction? {
    val signedIn by state.github.state.collectAsState()
    val ready = signedIn is GitHubState.SignedIn && state.github.client != null && '/' in fullName
    return rememberGet(state, "GitHub", fullName, if (!ready) null else suspend {
        val client = state.github.client!!
        val token = state.github.token() ?: throw IllegalStateException("Sign in to GitHub first.")
        val owner = fullName.substringBefore('/')
        val repo = fullName.substringAfter('/')
        val names = runCatching { client.environments(token, owner, repo) }.getOrDefault(emptyList())
        val live = (listOf<String?>(null) + names).map { env ->
            val s = ActionsScope(owner, repo, env)
            LiveScope(env, client.secrets(token, s), client.variables(token, s))
        }
        GetHere.github(fullName, live, state.vault.envFiles.value, state.vault.projects.value.firstOrNull { it.id == projectId })
    })
}

/**
 * Reads what a hosting or service card's place holds on its service, when the app is signed in
 * to it and knows which one it is: a live Vercel project, a Netlify site, a Cloudflare Pages
 * project or Worker. Null for anything else.
 */
@Composable
internal fun rememberServiceGet(state: AppState, node: HostingNode, projectId: String, repo: String, live: VercelProject?): GetAction? {
    val into = Into(projectId, repo, state.appFor(projectId, repo))
    fun mine() = state.vault.envFiles.value.filter { s -> node.sets.any { it.id == s.id } }
    val netlifyIn by state.netlify.state.collectAsState()
    val cloudflareIn by state.cloudflare.state.collectAsState()
    val neonIn by state.neon.state.collectAsState()
    val supabaseIn by state.supabase.state.collectAsState()
    val cf = remember(node.sets) { node.sets.firstNotNullOfOrNull { CfRemote.parse(it.remoteId) } }
    return when {
        node.service == Service.VERCEL && live != null -> rememberGet(state, "Vercel", live.id, suspend {
            state.vercel.load()
            val c = state.vercel.client ?: throw IllegalStateException("Vercel isn't available here.")
            val t = state.vercel.token() ?: throw IllegalStateException("Sign in to Vercel first.")
            // Every set of this Vercel project counts as saved, wherever it sits in the vault.
            val saved = state.vault.envFiles.value.filter { it.serviceKind == Service.VERCEL && (it.remoteId == live.id || it.remoteId.isBlank() && it.project.equals(live.name, ignoreCase = true)) }
            GetHere.vercel(live.id, live.name, c.envs(t, live.id, state.vercel.teamId()), saved, into)
        })
        node.service == Service.NETLIFY && netlifyIn is KeyState.SignedIn && state.netlify.client != null -> rememberGet(state, "Netlify", node.key, suspend {
            val c = state.netlify.client!!
            // The site a set was saved from, else the one of the same name in the account.
            val id = node.sets.firstOrNull { it.remoteId.isNotBlank() }?.remoteId
            val t = state.netlify.token(id.orEmpty()) ?: throw IllegalStateException("Connect Netlify first.")
            val site = (if (id != null) c.site(t, id) else null)
                ?: (state.netlify.sites ?: c.sites(t).also { state.netlify.sites = it }).firstOrNull { it.name.equals(node.name, ignoreCase = true) }
                ?: throw IllegalStateException("No site called ${node.name} on Netlify.")
            GetHere.netlify(site, node.name, c.env(t, site.accountId, site.id), mine(), into)
        })
        // A kept bucket, database or namespace has no values to get: only a Pages project or a Worker does.
        node.service == Service.CLOUDFLARE && (cf != null || node.sets.none { CfStore.parse(it.remoteId) != null }) && cloudflareIn is KeyState.SignedIn && state.cloudflare.client != null -> rememberGet(state, "Cloudflare", cf?.id ?: node.key, suspend {
            val c = state.cloudflare.client!!
            val t = state.cloudflare.token(cf?.accountId.orEmpty()) ?: throw IllegalStateException("Connect Cloudflare first.")
            // A card typed by hand names no place on Cloudflare: the Pages project or Worker of its name is looked for.
            val at = cf ?: c.accounts(t).firstNotNullOfOrNull { a ->
                cfPart { c.pagesProjects(t, a.id) }?.firstOrNull { it.name.equals(node.name, ignoreCase = true) }?.let { CfRemote(false, a.id, it.name) }
                    ?: cfPart { c.workers(t, a.id) }?.firstOrNull { it.name.equals(node.name, ignoreCase = true) }?.let { CfRemote(true, a.id, it.name) }
            } ?: throw IllegalStateException("No Pages project or Worker called ${node.name} on Cloudflare.")
            val byEnvironment = if (at.worker) listOf("worker" to c.workerSettings(t, at.accountId, at.name).vars)
                else c.pagesProject(t, at.accountId, at.name)?.let { p: CfPages -> listOf("production" to p.production, "preview" to p.preview) }
                    ?: throw IllegalStateException("${at.name} is no longer on Cloudflare.")
            GetHere.cloudflare(at, node.name, byEnvironment, mine(), into)
        })
        node.service == Service.NEON && neonIn is KeyState.SignedIn && state.neon.client != null -> rememberGet(state, "Neon", node.key, suspend {
            val c = state.neon.client!!
            // The project a config was saved from, else the one of the same name in the account.
            val id = node.sets.firstOrNull { it.remoteId.isNotBlank() }?.remoteId?.substringBefore('/')
            val t = state.neon.token(id.orEmpty()) ?: throw IllegalStateException("Connect Neon first.")
            val project = c.projects(t, state.neon.orgId(id.orEmpty())).firstOrNull { if (id != null) it.id == id else it.name.equals(node.name, ignoreCase = true) }
                ?: throw IllegalStateException("No project called ${node.name} on Neon.")
            val saved = state.vault.envFiles.value.filter { s -> DbSets.isNeon(s) && (s.remoteId.substringBefore('/') == project.id || node.sets.any { it.id == s.id }) }
            val fresh = c.branches(t, project.id).filter { it.state != "archived" && !GetHere.neonSaved(saved, project.id, it) }
            GetHere.neon(project, node.name, fresh.map { b -> b to neonLive(c, t, project.id, b.id) }, saved, into)
        })
        // A Supabase project is kept whole, as one config: only a card typed by hand has it still to get.
        node.service == Service.SUPABASE && node.sets.none { it.remoteId.isNotBlank() } && supabaseIn is KeyState.SignedIn && state.supabase.client != null -> rememberGet(state, "Supabase", node.key, suspend {
            val c = state.supabase.client!!
            val t = state.supabase.token() ?: throw IllegalStateException("Connect Supabase first.")
            val ref = c.projects(t).firstOrNull { it.name.equals(node.name, ignoreCase = true) }?.ref
                ?: throw IllegalStateException("No project called ${node.name} on Supabase.")
            GetHere.supabase(ref, node.name, c.keys(t, ref), state.vault.envFiles.value, into)
        })
        else -> null
    }
}

/** A branch's connection as the names apps read: its first database, and the first role that is for apps. Empty when it has neither, or Neon won't say. */
private suspend fun neonLive(c: NeonClient, token: String, projectId: String, branchId: String): List<EnvEntry> = try {
    val database = c.databases(token, projectId, branchId).firstOrNull()
    val roles = c.roles(token, projectId, branchId)
    val role = (roles.firstOrNull { !it.protected } ?: roles.firstOrNull())?.name
    if (database == null || role == null) emptyList()
    else DbSets.neonEntries(c.connectionUri(token, projectId, branchId, database, role, true), c.connectionUri(token, projectId, branchId, database, role, false))
} catch (e: NeonException) {
    emptyList()
}
