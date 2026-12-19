package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.SyncRow
import com.arkhins.akashic.dev.vercelBranch
import com.arkhins.akashic.dev.vercelPlaceLabel
import com.arkhins.akashic.dev.vercelTarget
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.ActionsScope
import com.arkhins.akashic.sync.GitHubException
import com.arkhins.akashic.sync.VercelException
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.allRepos
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue

/** Which of a set's entries take part in its sync: all of a GitHub set (secrets and variables), only the secrets of others. */
fun syncInclude(set: EnvFile): (EnvEntry) -> Boolean = if (set.serviceKind == Service.GITHUB) ({ true }) else ({ it.secret })

/** GitHub stores Actions names in capitals: its sets match names without case. */
fun syncFold(set: EnvFile): Boolean = set.serviceKind == Service.GITHUB

/** True for a set that syncs with a service: a GitHub Actions set, or a Vercel set of one environment. */
fun EnvFile.syncs(): Boolean = when (serviceKind) {
    Service.GITHUB -> ActionsScope.of(project, environment) != null
    Service.VERCEL -> !SetPlaces.isMixedVercel(this)
    else -> false
}

/** "GitHub" or "Vercel". */
fun EnvFile.syncName(): String = if (serviceKind == Service.GITHUB) "GitHub" else "Vercel"

/** How the set stands against the copy of the service it last saw, without asking the service. Null when it never looked. */
fun EnvFile.seenRows(): List<SyncRow>? = seen?.let { RemoteSync.rows(entries, synced, it.values, syncInclude(this), syncFold(this)) }

/**
 * The set after a look at its service that found [values]: they are kept for offline, and a set
 * found the same with no sync behind it counts as synced from now on. A name marked removed that
 * the service holds again loses its mark. Itself when nothing changed.
 */
fun EnvFile.sawRemote(values: List<RemoteValue>, at: Long): EnvFile {
    val unmarked = RemoteSync.showPlain(RemoteSync.unmark(entries, values, syncInclude(this), syncFold(this)), values, syncFold(this))
    val base = RemoteSync.inStep(unmarked, synced, values, at, syncInclude(this), syncFold(this))
    return if (seen?.values == values && base == null && unmarked === entries) this
    else copy(entries = unmarked, seen = RemoteCopy(at, values), synced = base ?: synced)
}

/** The service a set syncs with, signed in; null when it has none or the sign-in is missing. */
fun syncRemoteFor(state: AppState, set: EnvFile): SyncRemote? = when {
    !set.syncs() -> null
    set.serviceKind == Service.GITHUB -> githubRemote(state, set)
    else -> vercelRemote(state, set)
}

/** A GitHub Actions set's secrets and variables. GitHub never gives secret values back, so a secret changed there shows by its date. */
fun githubRemote(state: AppState, set: EnvFile): SyncRemote? {
    val target = ActionsScope.of(set.project, set.environment) ?: return null
    if (state.github.client == null || state.github.token() == null) return null
    var key: Pair<String, ByteArray>? = null
    return SyncRemote(
        name = "GitHub", tint = GH, icon = Brands.GitHub, place = target.label,
        include = { true }, gotSecret = { it.sensitive }, fold = true,
        read = {
            val client = state.github.client ?: throw GitHubException(0, "GitHub isn't available here.")
            val token = state.github.token() ?: throw GitHubException(401, "Sign in to GitHub first.")
            com.arkhins.akashic.ui.githubValues(client, token, target)
        },
        write = { e, there ->
            val client = state.github.client!!; val token = state.github.token()!!
            if (e.secret) {
                val k = key ?: client.publicKey(token, target).also { key = it }
                client.putSecret(token, target, e.key, e.value, k)
            } else client.putVariable(token, target, e.key, e.value, exists = there != null && !there.sensitive)
        },
        remove = { there ->
            val client = state.github.client!!; val token = state.github.token()!!
            if (there.sensitive) client.deleteSecret(token, target, there.key) else client.deleteVariable(token, target, there.key)
        },
    )
}

/**
 * The Vercel project a set is for: the one picked for it, else the one named like it, else the
 * one its Akashic project is connected to, else the one building its repo. Null when none fits.
 */
suspend fun vercelProjectFor(state: AppState, set: EnvFile): com.arkhins.akashic.sync.VercelProject? {
    val list = state.vercel.knownProjects()
    // A set of a project that was deleted on Vercel is a kept copy: it's never matched to another
    // project by guessing, or its values could be sent to the wrong place.
    if (state.vercel.gone.value.any { g -> goneSets(g, listOf(set)).isNotEmpty() }) return null
    if (set.remoteId.isNotBlank()) list.firstOrNull { it.id == set.remoteId || it.name.equals(set.remoteId, true) }?.let { return it }
    list.firstOrNull { it.name.equals(set.project, true) }?.let { return it }
    val owner = state.vault.projects.value.firstOrNull { it.id == set.projectId }
    owner?.vercel?.mapNotNull { n -> list.firstOrNull { it.name.equals(n, true) } }?.singleOrNull()?.let { return it }
    val repos = (listOf(set.repo) + owner?.allRepos.orEmpty()).filter { it.isNotBlank() }
    return list.filter { p -> p.repo.isNotBlank() && repos.any { it.equals(p.repo, true) } }.singleOrNull()
}

/** A Vercel set: one environment (and preview branch) of its Vercel project. */
fun vercelRemote(state: AppState, set: EnvFile): SyncRemote? {
    if (state.vercel.client == null || state.vercel.token() == null) return null
    val target = vercelTarget(set.environment)
    val branch = vercelBranch(set.environment)
    // The project's ID, found once: names in Akashic and on Vercel don't have to match.
    var found: String? = null
    suspend fun project(): String = found ?: (vercelProjectFor(state, set)?.id
        ?: throw VercelException(404, "No Vercel project called ${set.project}. Choose which one this config is for.")).also { found = it }
    return SyncRemote(
        name = "Vercel", tint = VC, icon = Icons.Rounded.Sync,
        place = vercelPlaceLabel(set.environment).ifBlank { "Production" } + " on Vercel",
        include = { it.secret }, gotSecret = { true },
        read = {
            val c = state.vercel.client ?: throw VercelException(0, "Vercel isn't available here.")
            val t = state.vercel.token() ?: throw VercelException(401, "Sign in to Vercel first.")
            val got = com.arkhins.akashic.ui.vercelValues(c, t, project(), state.vercel.teamId(), target, branch)
            // A value Vercel didn't send this time, unchanged since one of the sets last read it, is that value.
            val known = state.vault.envFiles.value.filter { it.serviceKind == Service.VERCEL }
                .flatMap { it.seen?.values.orEmpty() }.filter { it.value != null && it.id.isNotBlank() && it.stamp.isNotBlank() }
                .associateBy { it.id + "/" + it.stamp }
            got.map { v -> if (v.value == null && !v.sensitive) known[v.id + "/" + v.stamp]?.let { v.copy(value = it.value) } ?: v else v }
        },
        write = { e, there ->
            val c = state.vercel.client!!; val t = state.vercel.token()!!
            if (there == null || there.id.isBlank()) c.addEnv(t, project(), state.vercel.teamId(), e.key, e.value, false, target, branch)
            else c.editEnv(t, project(), state.vercel.teamId(), there.id, value = e.value)
        },
        remove = { there ->
            val c = state.vercel.client!!; val t = state.vercel.token()!!
            // A value shared with other environments only leaves this one.
            if (there.targets.size > 1) c.editEnv(t, project(), state.vercel.teamId(), there.id, targets = there.targets - target)
            else c.removeEnv(t, project(), state.vercel.teamId(), there.id)
        },
        note = if (branch.isNotBlank()) "Compared with Preview values for the $branch branch." else null,
    )
}

/**
 * Looks at GitHub and Vercel for every set that syncs, so a change made there shows on the
 * home page and on top of the set, without opening each one. Each set is asked at most every
 * [every] milliseconds; what the service holds is kept in the set's offline copy.
 */
class RemoteWatch(private val state: AppState, private val every: Long = 15 * 60_000L) {
    private val checked = mutableMapOf<String, Long>()
    private var running = false

    /** Sets the last look couldn't reach (a repo that doesn't exist, a token that can't see it), with why. */
    val unreachable = androidx.compose.runtime.mutableStateMapOf<String, String>()

    /** A set's own page couldn't reach its service. */
    fun failed(id: String, why: String) { unreachable[id] = why }

    private var projectsAt = 0L

    /**
     * Checks the sets that are due, and whether a Vercel project was deleted. Quiet: a set that
     * can't be reached just keeps its last copy. Returns the Vercel projects found deleted just now.
     */
    suspend fun checkAll(force: Boolean = false): List<com.arkhins.akashic.sync.SeenProject> {
        if (running) return emptyList()
        running = true
        val news = mutableListOf<com.arkhins.akashic.sync.SeenProject>()
        try {
            state.github.load(); state.vercel.load()
            if (force || nowMillis() - projectsAt >= every) {
                projectsAt = nowMillis()
                news += state.vercel.refreshProjects()
                // What the vault points at that was never seen there: deleted before this was kept track of.
                val linked = state.vault.envFiles.value.filter { it.serviceKind == Service.VERCEL && it.remoteId.startsWith("prj_") }.associate { it.remoteId to it.project }
                val connected = state.vault.projects.value.flatMap { p -> p.vercel + p.apps.flatMap { it.vercel } }.toSet()
                news += state.vercel.findLost(linked, connected)
            }
            for (set in state.vault.envFiles.value.filter { it.syncs() }) {
                val now = nowMillis()
                if (!force && now - (checked[set.id] ?: 0L) < every) continue
                val remote = syncRemoteFor(state, set) ?: continue
                val values = try { remote.read() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { unreachable[set.id] = messageOf(e); continue }
                checked[set.id] = now
                unreachable.remove(set.id)
                val cur = state.vault.envFiles.value.firstOrNull { it.id == set.id } ?: continue
                val next = cur.sawRemote(values, now)
                if (next !== cur) state.vault.saveEnv(next)
                // Only a change since the last look counts; the first look has nothing to compare.
                val before = cur.seen?.values
                if (before != null) {
                    val changed = com.arkhins.akashic.ui.changedNames(before, values)
                    if (changed.isNotEmpty()) state.alert(
                        com.arkhins.akashic.ui.AlertKind.SERVICE_CHANGED,
                        "${listOf(cur.project, cur.scopeName()).filter { it.isNotBlank() }.joinToString(" · ")} changed on ${cur.syncName()}",
                        com.arkhins.akashic.ui.changedLine(changed),
                        "set:${cur.id}",
                    )
                }
            }
        } finally { running = false }
        // The token lists are looked at on the same round: a new name is told as an alert.
        try { state.tokens.check(force) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { }
        // And the free plans: a project near its limits, or paused.
        try { state.limits.check(force) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { }
        for (g in goneInUse(news, state.vault.projects.value, state.vault.envFiles.value)) state.alert(
            com.arkhins.akashic.ui.AlertKind.PROJECT_GONE, "${g.name} was deleted on Vercel",
            goneSets(g, state.vault.envFiles.value).size.let { if (it == 0) "The vault still points at it" else if (it == 1) "1 saved config kept here" else "$it saved configs kept here" },
            "checkup",
        )
        return news
    }

    /** A set was just checked on its own page. */
    fun saw(id: String) { checked[id] = nowMillis(); unreachable.remove(id) }

    /** The vault locked or another sign-in: look again next time. */
    fun reset() { checked.clear(); projectsAt = 0L; unreachable.clear() }
}

/**
 * What the hourly check may use while the vault is locked: the two sign-ins, and for every set
 * that syncs, where to look and a mark of what was last seen there. [salt] and [told] carry over
 * from the list before. Needs the vault open.
 */
suspend fun watchList(state: AppState, salt: String, told: List<String>): com.arkhins.akashic.ui.WatchList {
    state.github.load(); state.vercel.load()
    val v = state.vault
    val github = state.github.token().orEmpty()
    val vercel = state.vercel.token().orEmpty()
    val places = v.envFiles.value.filter { it.syncs() }.mapNotNull { set ->
        val title = listOf(set.project, set.scopeName()).filter { it.isNotBlank() }.joinToString(" · ")
        val marks = set.seen?.let { com.arkhins.akashic.ui.Background.marks(salt, it.values) }
        if (set.serviceKind == Service.GITHUB) {
            if (github.isEmpty()) null else com.arkhins.akashic.ui.WatchedPlace(set.id, title, "GitHub", set.project, set.environment, marks = marks)
        } else {
            if (vercel.isEmpty()) return@mapNotNull null
            val id = try { vercelProjectFor(state, set)?.id } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null } ?: return@mapNotNull null
            com.arkhins.akashic.ui.WatchedPlace(set.id, title, "Vercel", id, vercelTarget(set.environment), vercelBranch(set.environment), marks)
        }
    }
    val projects = if (vercel.isEmpty()) emptyMap() else goneInUse(state.vercel.seenHere(), v.projects.value, v.envFiles.value).associate { it.id to it.name }
    return com.arkhins.akashic.ui.WatchList(
        salt, github, vercel, state.vercel.teamId().orEmpty(), places, projects, told.filter { it in projects },
        v.savedCount(),
    )
}

/** Deleted Vercel projects the vault still points at: connected to a project or app, or with saved values. */
fun goneInUse(gone: List<com.arkhins.akashic.sync.SeenProject>, projects: List<com.arkhins.akashic.vault.ProjectItem>, sets: List<EnvFile>): List<com.arkhins.akashic.sync.SeenProject> =
    gone.filter { g -> goneSets(g, sets).isNotEmpty() || projects.any { p -> p.vercel.any { it.equals(g.name, true) } || p.apps.any { a -> a.vercel.any { it.equals(g.name, true) } } } }

/** The saved sets of a deleted Vercel project. */
fun goneSets(g: com.arkhins.akashic.sync.SeenProject, sets: List<EnvFile>): List<EnvFile> =
    sets.filter { it.serviceKind == Service.VERCEL && (it.remoteId == g.id || it.remoteId.isBlank() && it.project.equals(g.name, true)) }

/** One line for projects just found deleted, or null when there are none. */
fun goneMessage(found: List<com.arkhins.akashic.sync.SeenProject>): String? = when (found.size) {
    0 -> null
    1 -> "${found[0].name} was deleted on Vercel"
    else -> "${found.size} projects were deleted on Vercel"
}

/** "Noticed 13 Dec 2026 · 2 saved sets kept": when a deleted project was noticed and what's left of it here. */
fun goneLine(g: com.arkhins.akashic.sync.SeenProject, sets: List<EnvFile>): String {
    val kept = goneSets(g, sets)
    val values = kept.sumOf { it.entries.size }
    return "Noticed " + com.arkhins.akashic.keystore.formatDate(g.goneAt) + " · " +
        if (kept.isEmpty()) "nothing saved here" else "$values ${if (values == 1) "value" else "values"} kept"
}

/** Takes a deleted Vercel project out of Akashic: its saved sets, its place in projects and apps, and its record. */
fun removeGone(state: AppState, g: com.arkhins.akashic.sync.SeenProject) {
    goneSets(g, state.vault.envFiles.value).forEach { state.vault.delete(it.id) }
    state.vault.projects.value.forEach { p ->
        if (p.vercel.any { it.equals(g.name, true) } || p.apps.any { a -> a.vercel.any { it.equals(g.name, true) } }) {
            state.vault.saveProject(p.copy(
                vercel = p.vercel.filterNot { it.equals(g.name, true) },
                apps = p.apps.map { a -> a.copy(vercel = a.vercel.filterNot { it.equals(g.name, true) }) },
            ))
        }
    }
    state.vercel.forgetGone(g.id)
}

/** The ids of the saved sets whose Vercel project was deleted: kept copies, which no longer sync. */
fun goneSetIds(gone: List<com.arkhins.akashic.sync.SeenProject>, sets: List<EnvFile>): Set<String> =
    gone.flatMap { goneSets(it, sets) }.map { it.id }.toSet()

/**
 * After a sync sent values to one Vercel environment, the project's other environment sets look
 * again: a value shared between environments changed there too. One that now matches all through
 * counts as synced at this moment.
 */
suspend fun settleVercelSiblings(state: AppState, set: EnvFile) {
    val others = state.vault.envFiles.value.filter { o ->
        o.id != set.id && o.serviceKind == Service.VERCEL && o.syncs() &&
            ((set.remoteId.isNotBlank() && o.remoteId == set.remoteId) || o.project.equals(set.project, true))
    }
    for (o in others) {
        val remote = vercelRemote(state, o) ?: continue
        val values = try { remote.read() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { continue }
        val at = nowMillis()
        val cur = state.vault.envFiles.value.firstOrNull { it.id == o.id } ?: continue
        var next = cur.sawRemote(values, at)
        if (RemoteSync.rows(next.entries, next.synced, values, remote.include, remote.fold).none { it.moves })
            next = next.copy(synced = RemoteSync.baseAfter(values, next.entries, at, remote.include, remote.fold))
        if (next != cur) state.vault.saveEnv(next)
        state.watch.saw(o.id)
    }
}
