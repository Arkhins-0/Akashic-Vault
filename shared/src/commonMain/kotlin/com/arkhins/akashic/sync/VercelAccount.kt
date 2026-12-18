package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

sealed interface VercelState {
    data object NotSetUp : VercelState
    data object SignedOut : VercelState
    /** [teamId] blank means the personal account. */
    data class SignedIn(val username: String, val name: String, val teamId: String, val teamName: String, /** How many other accounts are kept beside this one. */ val more: Int = 0) : VercelState
}

/** The Vercel sign-in, sealed with the vault key next to the vault (see Vault.writeLocalSecret). */
@Serializable
data class VercelSession(
    val token: String, val username: String, val name: String = "",
    /** "cli" or "token". */
    val from: String = "token",
    val teamId: String = "", val teamName: String = "", val at: Long = 0,
    /** Every project this sign-in has seen, kept so one that is deleted on Vercel is noticed and can still be named. */
    val seen: List<SeenProject> = emptyList(),
    /** The other accounts kept. Only the one in use carries them, and only in the file. */
    val others: List<VercelSession> = emptyList(),
)

/** A Vercel project as last seen: enough to name it after it's gone. [goneAt] is when it was first found missing, 0 while it's there. */
@Serializable
data class SeenProject(val id: String, val name: String, val repo: String = "", val team: String = "", val seenAt: Long = 0, val goneAt: Long = 0,
    /** The user said to keep its saved values: it stays marked as deleted but isn't brought up again. */
    val quiet: Boolean = false,
)

/**
 * The optional Vercel connection: read projects, their domains and deployments. Signed in with a
 * token, pasted or, on a computer, the one the Vercel CLI saved. The token never leaves this
 * device except to api.vercel.com; it is not in backups or sync.
 */
class VercelAccount(private val vault: Vault, http: Http?) : ManyAccounts {
    val client: VercelClient? = if (http != null) VercelClient(http) else null
    private val json = Json { ignoreUnknownKeys = true }
    private var session: VercelSession? = null
    /** The other accounts, each a tap from being the one in use. */
    private var others: List<VercelSession> = emptyList()
    private var loaded = false
    /** The last project list read, kept for this session; the key is the token and team it was read with. */
    private var projectCache: Pair<String, List<VercelProject>>? = null
    private fun cacheKey(): String? = token()?.let { it + "|" + teamId().orEmpty() }

    private val _state = MutableStateFlow<VercelState>(if (client == null) VercelState.NotSetUp else VercelState.SignedOut)
    val state: StateFlow<VercelState> = _state.asStateFlow()

    private val _accounts = MutableStateFlow<List<KeyWho>>(emptyList())
    override val accounts: StateFlow<List<KeyWho>> = _accounts.asStateFlow()

    /** Ids and "name:" keys of deleted projects the user settled; see Settings.vercelSettled. */
    var settled: () -> Set<String> = { emptySet() }
    /** Called with a project's keys when the user settles it. */
    var onSettle: (List<String>) -> Unit = {}

    private fun keysOf(g: SeenProject): List<String> = listOf(g.id, "name:" + g.name.lowercase()).distinct()
    private fun isSettled(g: SeenProject, set: Set<String> = settled()): Boolean = keysOf(g).any { it in set }

    private val _gone = MutableStateFlow<List<SeenProject>>(emptyList())
    /** Projects of the account in use that were there once and have since been deleted on Vercel. */
    val gone: StateFlow<List<SeenProject>> = _gone.asStateFlow()

    fun load() {
        if (client == null || loaded) return
        val text = vault.readLocalSecret(Vault.VERCEL_FILE) ?: return
        loaded = true
        val read = runCatching { json.decodeFromString(VercelSession.serializer(), text) }.getOrNull()
        session = read?.copy(others = emptyList())
        others = read?.others.orEmpty().map { it.copy(others = emptyList()) }
        publish()
    }

    fun forget() {
        client?.forget()
        session = null
        others = emptyList()
        projectCache = null
        loaded = false
        _gone.value = emptyList()
        _accounts.value = emptyList()
        if (client != null) _state.value = VercelState.SignedOut
    }

    fun resave() { session?.let(::save) }

    /** Signs out of the account in use. The one added first of the rest, if any, takes its place. */
    fun signOut() {
        val next = others.minByOrNull { it.at }
        others = others.filter { it !== next }
        session = null
        projectCache = null
        if (next != null) save(next) else {
            vault.writeLocalSecret(Vault.VERCEL_FILE, null)
            publish()
        }
    }

    override fun holds(token: String): Boolean = token.trim().let { t -> t.isNotEmpty() && (session?.token == t || others.any { it.token == t }) }

    override fun use(at: Long) {
        val next = others.firstOrNull { it.at == at } ?: return
        others = others.filter { it !== next } + listOfNotNull(session)
        projectCache = null
        save(next)
    }

    fun token(): String? = session?.token
    fun teamId(): String? = session?.teamId?.takeIf { it.isNotBlank() }
    fun signedInWith(): String = session?.from ?: ""

    /** Signs in with a token; Vercel is asked whose it is before it's kept. */
    suspend fun signInWithToken(raw: String, from: String = "token"): SignInResult {
        val c = client ?: return SignInResult.Failed("Vercel isn't available here.")
        val token = GitHubCli.clean(raw) ?: return SignInResult.Failed("That doesn't look like a Vercel token.")
        val user = try { c.user(token) } catch (e: VercelException) {
            return SignInResult.Failed(if (e.status == 401 || e.status == 403) "Vercel doesn't accept this token. It may have run out or been removed." else e.message ?: "")
        }
        if (user.username.isBlank()) return SignInResult.Failed("Vercel didn't say whose token this is.")
        // The same person with a new token keeps the record of what was seen, and the team picked;
        // someone else is one more account beside the others.
        val all = others + listOfNotNull(session)
        val old = all.firstOrNull { it.username == user.username }
        others = all.filter { it.username != user.username }
        projectCache = null
        save(VercelSession(token, user.username, user.name, from, old?.teamId.orEmpty(), old?.teamName.orEmpty(),
            at = old?.at ?: freeAt(nowMillis(), others.map { it.at }), seen = old?.seen.orEmpty()))
        return SignInResult.Done(user.username)
    }

    /**
     * Keeps a project list just read, so other pages can link to it without asking again, and
     * compares it with what was seen before. Returns the projects found deleted just now.
     * [forTeam] is the account the list was read for (null: personal), as it was when the read
     * began, so a list that arrives after the account was switched is never held against the other one.
     */
    fun keepProjects(list: List<VercelProject>, forTeam: String?): List<SeenProject> {
        val s = session ?: return emptyList()
        val team = forTeam.orEmpty()
        if (team == s.teamId) projectCache = (s.token + "|" + team) to list
        val now = nowMillis()
        val ids = list.map { it.id }.toSet()
        val (mine, others) = s.seen.partition { it.team == team }
        // Nothing is called gone on thin evidence: a full page may have more behind it, and an
        // empty answer where several projects were is more likely a token that sees less.
        val complete = list.size < VercelClient.PAGE && !(list.isEmpty() && mine.count { it.goneAt == 0L } > 1)
        val found = mutableListOf<SeenProject>()
        val missing = mine.filter { it.id !in ids }.map { old ->
            if (old.goneAt == 0L && complete) old.copy(goneAt = now).also { if (!isSettled(it)) found += it } else old
        }
        val here = list.map { p -> SeenProject(p.id, p.name, p.repo, team, mine.firstOrNull { it.id == p.id }?.seenAt ?: now, 0) }
        val next = others + here + missing
        // Vercel lists by latest change, so the order moves; only a real difference is written.
        if (next.toSet() != s.seen.toSet()) save(s.copy(seen = next))
        return found
    }

    /** The projects of the account in use that were there at the last look. */
    fun seenHere(): List<SeenProject> = session?.let { s -> s.seen.filter { it.team == s.teamId && it.goneAt == 0L && !it.id.startsWith("name:") } }.orEmpty()

    /** Reads the project list from Vercel now, whatever is kept; returns the projects found deleted. Quiet when Vercel can't be reached. */
    suspend fun refreshProjects(): List<SeenProject> {
        val c = client ?: return emptyList()
        val t = token() ?: return emptyList()
        val team = teamId()
        val list = try { c.projects(t, team) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { return emptyList() }
        return keepProjects(list, team)
    }

    /**
     * Projects the vault points at that this sign-in has never seen: [linked] by id (id to the
     * name it's saved under) or connected by [names]. They were deleted before they could be
     * recorded, or live in another account, so every account the token reaches is read; one that
     * is in none of them is gone. Returns what was found deleted. Nothing is decided when any
     * account can't be read in full.
     */
    suspend fun findLost(linked: Map<String, String>, names: Set<String>): List<SeenProject> {
        val c = client ?: return emptyList()
        val t = token() ?: return emptyList()
        val before = session ?: return emptyList()
        val knownIds = before.seen.map { it.id }.toSet()
        val knownNames = before.seen.map { it.name.lowercase() }.toSet()
        val done = settled()
        val ids = linked.filterKeys { it !in knownIds && it !in done }
        val lostNames = names.filter { it.isNotBlank() && it.lowercase() !in knownNames && ("name:" + it.lowercase()) !in knownIds && ("name:" + it.lowercase()) !in done }
        if (ids.isEmpty() && lostNames.isEmpty()) return emptyList()
        val found = mutableListOf<SeenProject>()
        val all = mutableListOf<VercelProject>()
        try {
            for (team in listOf<String?>(null) + c.teams(t).map { it.id }) {
                val list = c.projects(t, team)
                if (list.size >= VercelClient.PAGE) return emptyList()
                found += keepProjects(list, team)
                all += list
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { return found }
        val s = session ?: return found
        val now = nowMillis()
        val lost = ids.filterKeys { id -> all.none { it.id == id } }.map { (id, name) -> SeenProject(id, name, team = ANY_TEAM, goneAt = now) }
        val lostByName = lostNames.filter { n -> all.none { it.name.equals(n, true) } && lost.none { it.name.equals(n, true) } }
            .map { SeenProject("name:" + it.lowercase(), it, team = ANY_TEAM, goneAt = now) }
        if (lost.isNotEmpty() || lostByName.isNotEmpty()) save(s.copy(seen = s.seen + lost + lostByName))
        return found + lost + lostByName
    }

    /** Vercel just said this project doesn't exist: marks it deleted if it was seen before. */
    fun markGone(id: String): SeenProject? {
        val s = session ?: return null
        val old = s.seen.firstOrNull { it.id == id && it.goneAt == 0L } ?: return null
        val gone = old.copy(goneAt = nowMillis())
        projectCache = projectCache?.let { (k, l) -> k to l.filterNot { it.id == id } }
        save(s.copy(seen = s.seen.map { if (it.id == id) gone else it }))
        return gone
    }

    /** Drops the record of a deleted project. */
    fun forgetGone(id: String) {
        val s = session ?: return
        s.seen.filter { it.id == id && it.goneAt > 0 }.forEach { onSettle(keysOf(it)) }
        save(s.copy(seen = s.seen.filterNot { it.id == id && it.goneAt > 0 }))
    }

    /** Keeps a deleted project on record, marked as deleted, without bringing it up again. */
    fun quietGone(id: String) {
        val s = session ?: return
        s.seen.filter { it.id == id && it.goneAt > 0 }.forEach { onSettle(keysOf(it)) }
        save(s.copy(seen = s.seen.map { if (it.id == id && it.goneAt > 0) it.copy(quiet = true) else it }))
    }

    /** The account's projects: the kept list, or read once now. Empty when signed out or Vercel can't be reached. */
    suspend fun knownProjects(): List<VercelProject> {
        val c = client ?: return emptyList()
        val t = token() ?: return emptyList()
        val key = cacheKey() ?: return emptyList()
        projectCache?.takeIf { it.first == key }?.let { return it.second }
        val team = teamId()
        val list = try { c.projects(t, team) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { return emptyList() }
        keepProjects(list, team)
        return list
    }

    /** Which account the pages read: a team, or the personal account when [team] is null. */
    fun useTeam(team: VercelTeam?) {
        val s = session ?: return
        save(s.copy(teamId = team?.id.orEmpty(), teamName = team?.name.orEmpty()))
    }

    private fun save(s: VercelSession) {
        session = s.copy(others = emptyList())
        loaded = true
        vault.writeLocalSecret(Vault.VERCEL_FILE, json.encodeToString(VercelSession.serializer(), s.copy(others = others.sortedBy { it.at })))
        publish()
    }

    private fun publish() {
        val s = session
        // A project made again under the same name isn't gone any more.
        val seen = s?.seen.orEmpty()
        val done = settled()
        _gone.value = seen.filter { g ->
            (g.team == s?.teamId || g.team == ANY_TEAM) && g.goneAt > 0 &&
                seen.none { it.goneAt == 0L && it.name.equals(g.name, true) && (g.team == ANY_TEAM || it.team == g.team) }
        }.map { if (!it.quiet && isSettled(it, done)) it.copy(quiet = true) else it }
        _state.value = when {
            client == null -> VercelState.NotSetUp
            s == null -> VercelState.SignedOut
            else -> VercelState.SignedIn(s.username, s.name, s.teamId, s.teamName, others.size)
        }
        _accounts.value = (listOfNotNull(s) + others).sortedBy { it.at }.map { KeyWho(it.at, it.username, it.teamName.ifBlank { it.name }, it === s, it.token.takeLast(4)) }
    }

    companion object {
        /** The team of a project that was gone before it was ever seen: no account is known for it. */
        const val ANY_TEAM = "*"
        /** The token in the Vercel CLI's auth.json; null when there's none. */
        fun cliToken(authJson: String): String? = runCatching {
            (Json.parseToJsonElement(authJson).jsonObject["token"] as? JsonPrimitive)?.contentOrNull
        }.getOrNull()?.let(GitHubCli::clean)
    }
}
