package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the GitHub connection stands, for the screens. */
sealed interface GitHubState {
    /** There is no network code here (tests). */
    data object NotSetUp : GitHubState
    data object SignedOut : GitHubState
    data class SignedIn(val login: String, val name: String, val reach: RepoReach = RepoReach.UNKNOWN, /** How many other accounts are kept beside this one. */ val more: Int = 0) : GitHubState
}

/** The GitHub sign-in, sealed with the vault key next to the vault (see Vault.writeLocalSecret). */
@Serializable
data class GitHubSession(
    val token: String, val login: String, val name: String = "", val scopes: String = "", val at: Long = 0,
    /** The scopes GitHub says the token has; null when it wasn't asked yet or didn't say. */
    val granted: String? = null,
    /** The other accounts kept. Only the one in use carries them, and only in the file. */
    val others: List<GitHubSession> = emptyList(),
)

/** How a device-flow sign-in ended. */
sealed interface SignInResult {
    data class Done(val login: String) : SignInResult
    data object Expired : SignInResult
    data object Denied : SignInResult
    data class Failed(val message: String) : SignInResult
}

/**
 * The optional GitHub connection, used to import repos and to compare, pull and push GitHub
 * Actions secrets and variables. There are three ways in: the GitHub CLI's token (asked from gh
 * on a computer, or pasted), a personal access token, or the device flow when this build has a
 * client ID. The token never leaves this device except to api.github.com; it is not in backups
 * or sync.
 */
class GitHubAccount(private val vault: Vault, http: Http?, private val clientId: String? = GitHubBuildConfig.clientId) : ManyAccounts {
    val client: GitHubClient? = if (http != null) GitHubClient(http) else null

    /** True when this build can sign in with a code typed on github.com (it has a client ID). */
    val deviceFlow: Boolean get() = client != null && clientId != null
    private val json = Json { ignoreUnknownKeys = true }
    private var session: GitHubSession? = null
    /** The other accounts, each a tap from being the one in use. */
    private var others: List<GitHubSession> = emptyList()
    private var loaded = false
    /** GitHub was already asked what this token may see. */
    private var asked = false
    /** The repos last read for this sign-in, kept in memory only. */
    private var repoCache: List<GitHubRepo>? = null

    /** Keeps a list just read, for suggestions elsewhere. */
    fun keepRepos(list: List<GitHubRepo>) { if (session != null) repoCache = list }

    /** The sign-in's repos: the ones read last, or read now. Null when signed out or GitHub can't be reached. */
    suspend fun knownRepos(): List<GitHubRepo>? {
        repoCache?.let { return it }
        val c = client ?: return null
        val t = token() ?: return null
        return try { c.repos(t).repos.also { repoCache = it } } catch (e: GitHubException) { null }
    }

    private val _state = MutableStateFlow<GitHubState>(if (client == null) GitHubState.NotSetUp else GitHubState.SignedOut)
    val state: StateFlow<GitHubState> = _state.asStateFlow()

    private val _accounts = MutableStateFlow<List<KeyWho>>(emptyList())
    override val accounts: StateFlow<List<KeyWho>> = _accounts.asStateFlow()

    /** Reads the saved sign-in once the vault is open. */
    fun load() {
        if (client == null || loaded) return
        val text = vault.readLocalSecret(Vault.GITHUB_FILE) ?: return
        loaded = true
        val read = runCatching { json.decodeFromString(GitHubSession.serializer(), text) }.getOrNull()
        session = read?.copy(others = emptyList())
        others = read?.others.orEmpty().map { it.copy(others = emptyList()) }
        publish()
    }

    /** The vault locked: drop the token from memory. It stays sealed on disk. */
    fun forget() {
        session = null
        others = emptyList()
        loaded = false
        asked = false
        repoCache = null
        _accounts.value = emptyList()
        if (client != null) _state.value = GitHubState.SignedOut
    }

    /** Seals the sign-in again, after the vault key changed. */
    fun resave() { session?.let(::save) }

    /** Signs out of the account in use. The one added first of the rest, if any, takes its place. */
    fun signOut() {
        val next = others.minByOrNull { it.at }
        others = others.filter { it !== next }
        session = null
        asked = false
        repoCache = null
        if (next != null) save(next) else {
            vault.writeLocalSecret(Vault.GITHUB_FILE, null)
            publish()
        }
    }

    override fun holds(token: String): Boolean = token.trim().let { t -> t.isNotEmpty() && (session?.token == t || others.any { it.token == t }) }

    override fun use(at: Long) {
        val next = others.firstOrNull { it.at == at } ?: return
        others = others.filter { it !== next } + listOfNotNull(session)
        asked = false
        save(next)
    }

    /**
     * Keeps a sign-in GitHub just accepted, and reads with it. The same person again replaces their
     * old token; someone else is one more account beside the others.
     */
    private fun adopt(s: GitHubSession) {
        val all = others + listOfNotNull(session)
        val old = all.firstOrNull { it.login.equals(s.login, true) }
        others = all.filter { !it.login.equals(s.login, true) }
        save(s.copy(at = old?.at ?: freeAt(s.at, others.map { it.at })))
    }

    /** The token for API calls, or null when signed out. */
    fun token(): String? = session?.token

    /** Step one: a code for the person to type at github.com/login/device. */
    suspend fun startSignIn(): DeviceCode {
        val c = client ?: throw GitHubException(0, "GitHub isn't set up in this build.")
        val id = clientId ?: throw GitHubException(0, "This build has no GitHub client ID. Sign in with a token.")
        return c.startDeviceFlow(id)
    }

    /**
     * Signs in with a token: the GitHub CLI's (`gh auth token`) or a personal access token.
     * GitHub is asked who it belongs to before it is kept.
     */
    suspend fun signInWithToken(raw: String, from: String = "token"): SignInResult {
        val c = client ?: return SignInResult.Failed("GitHub isn't set up in this build.")
        val token = GitHubCli.clean(raw) ?: return SignInResult.Failed("That doesn't look like a GitHub token.")
        val user = try { c.user(token) } catch (e: GitHubException) {
            return SignInResult.Failed(if (e.status == 401) "GitHub doesn't accept this token. It may have run out or been removed." else e.message ?: "")
        }
        if (user.login.isBlank()) return SignInResult.Failed("GitHub didn't say whose token this is.")
        asked = true
        adopt(GitHubSession(token, user.login, user.name, from, nowMillis(), user.scopes))
        return SignInResult.Done(user.login)
    }

    /**
     * Asks GitHub what the saved token may see, once, when a sign-in from before this was kept
     * doesn't say. Quiet when offline: the next visit asks again.
     */
    suspend fun refreshAccess() {
        val c = client ?: return
        val s = session ?: return
        if (asked || s.granted != null) return
        val user = try { c.user(s.token) } catch (e: GitHubException) { return }
        asked = true
        if (user.scopes != null && session?.token == s.token) save(s.copy(granted = user.scopes))
    }

    /** How the saved sign-in was made: "cli", "token", or the scopes of a device-flow sign-in. */
    fun signedInWith(): String = session?.scopes ?: ""

    /**
     * Step two: polls until the code is entered, refused or runs out, waiting GitHub's interval
     * between polls (longer after a slow_down). Cancel the coroutine to stop.
     */
    suspend fun finishSignIn(code: DeviceCode): SignInResult {
        val c = client ?: return SignInResult.Failed("GitHub isn't set up in this build.")
        val clientId = clientId ?: return SignInResult.Failed("This build has no GitHub client ID.")
        val until = nowMillis() + code.expiresIn * 1000L
        var interval = code.interval.coerceAtLeast(1)
        while (nowMillis() < until) {
            delay(interval * 1000L)
            val poll = try { c.pollDeviceFlow(clientId, code.deviceCode) } catch (e: GitHubException) {
                if (e.status == 0) continue else return SignInResult.Failed(e.message ?: "")
            }
            when (poll) {
                DevicePoll.Pending -> {}
                is DevicePoll.SlowDown -> interval = maxOf(poll.interval, interval + 5)
                DevicePoll.Expired -> return SignInResult.Expired
                DevicePoll.Denied -> return SignInResult.Denied
                is DevicePoll.Failed -> return SignInResult.Failed(poll.message)
                is DevicePoll.Done -> {
                    val user = try { c.user(poll.token) } catch (e: GitHubException) { return SignInResult.Failed(e.message ?: "") }
                    asked = true
                    adopt(GitHubSession(poll.token, user.login, user.name, poll.scopes, nowMillis(), user.scopes ?: poll.scopes))
                    return SignInResult.Done(user.login)
                }
            }
        }
        return SignInResult.Expired
    }

    private fun save(s: GitHubSession) {
        if (session?.token != s.token) repoCache = null
        session = s.copy(others = emptyList())
        loaded = true
        vault.writeLocalSecret(Vault.GITHUB_FILE, json.encodeToString(GitHubSession.serializer(), s.copy(others = others.sortedBy { it.at })))
        publish()
    }

    private fun publish() {
        val s = session
        _state.value = when {
            client == null -> GitHubState.NotSetUp
            s == null -> GitHubState.SignedOut
            else -> GitHubState.SignedIn(s.login, s.name, RepoReach.of(s.token, s.granted), others.size)
        }
        _accounts.value = (listOfNotNull(s) + others).sortedBy { it.at }.map { KeyWho(it.at, it.login, it.name, it === s, it.token.takeLast(4)) }
    }

    companion object {
        /** True when this build has a GitHub client ID. */
        val configured: Boolean get() = GitHubBuildConfig.clientId != null
    }
}

// ---- pulling from GitHub into a vault set ----

/**
 * What a pull would change in a vault set. Only variables can be pulled: GitHub never gives a
 * secret's value back, to gh or to anyone.
 */
data class PullPlan(
    /** Variables on GitHub that the set doesn't have. */
    val add: List<RemoteVariable>,
    /** Variables in both whose values differ: (name in the vault, vault value, GitHub value). */
    val change: List<Triple<String, String, String>>,
) {
    val isEmpty: Boolean get() = add.isEmpty() && change.isEmpty()
    val size: Int get() = add.size + change.size

    /** [entries] with the plan carried out: changed values replaced in place, new variables at the end. */
    fun applyTo(entries: List<EnvEntry>): List<EnvEntry> {
        val newValue = change.associate { it.first.uppercase() to it.third }
        return entries.map { e -> if (!e.secret) newValue[e.key.uppercase()]?.let { e.copy(value = it) } ?: e else e } +
            add.map { EnvEntry(it.name, it.value, secret = false) }
    }

    companion object {
        fun of(entries: List<EnvEntry>, variables: List<RemoteVariable>): PullPlan {
            val mine = entries.filter { !it.secret && it.key.isNotBlank() }.associateBy { it.key.uppercase() }
            return PullPlan(
                add = variables.filter { it.name.uppercase() !in mine }.distinctBy { it.name.uppercase() },
                change = variables.mapNotNull { v -> mine[v.name.uppercase()]?.takeIf { it.value != v.value }?.let { Triple(it.key, it.value, v.value) } },
            )
        }
    }
}

// ---- comparing a vault set with GitHub ----

/** A vault set next to what GitHub has. Names compare without case, as GitHub stores them in capitals. */
data class ActionsComparison(
    /** Secrets in the vault but not on GitHub. */
    val secretsOnlyVault: List<String>,
    /** Secrets on GitHub but not in the vault. */
    val secretsOnlyGitHub: List<RemoteSecret>,
    /** Secrets in both (GitHub never shows a secret's value, so only the date can be shown). */
    val secretsBoth: List<RemoteSecret>,
    val variablesOnlyVault: List<String>,
    val variablesOnlyGitHub: List<RemoteVariable>,
    /** Variables in both whose values differ: (name, vault value, GitHub value). */
    val variablesDiffer: List<Triple<String, String, String>>,
    val variablesSame: List<String>,
) {
    val inSync: Boolean get() = secretsOnlyVault.isEmpty() && secretsOnlyGitHub.isEmpty() &&
        variablesOnlyVault.isEmpty() && variablesOnlyGitHub.isEmpty() && variablesDiffer.isEmpty()

    companion object {
        fun of(entries: List<EnvEntry>, secrets: List<RemoteSecret>, variables: List<RemoteVariable>): ActionsComparison {
            val vs = entries.filter { it.secret && it.key.isNotBlank() }.distinctBy { it.key.uppercase() }
            val vv = entries.filter { !it.secret && it.key.isNotBlank() }.distinctBy { it.key.uppercase() }
            val rs = secrets.associateBy { it.name.uppercase() }
            val rv = variables.associateBy { it.name.uppercase() }
            val vsNames = vs.map { it.key.uppercase() }.toSet()
            val vvNames = vv.map { it.key.uppercase() }.toSet()
            return ActionsComparison(
                secretsOnlyVault = vs.filter { it.key.uppercase() !in rs }.map { it.key },
                secretsOnlyGitHub = secrets.filter { it.name.uppercase() !in vsNames },
                secretsBoth = secrets.filter { it.name.uppercase() in vsNames },
                variablesOnlyVault = vv.filter { it.key.uppercase() !in rv }.map { it.key },
                variablesOnlyGitHub = variables.filter { it.name.uppercase() !in vvNames },
                variablesDiffer = vv.mapNotNull { e -> rv[e.key.uppercase()]?.takeIf { it.value != e.value }?.let { Triple(e.key, e.value, it.value) } },
                variablesSame = vv.filter { e -> rv[e.key.uppercase()]?.value == e.value }.map { it.key },
            )
        }
    }
}

/** What happened to one key in a push. [error] null = written. */
data class PushResult(val key: String, val secret: Boolean, val error: String?, val created: Boolean = false)

/**
 * Writes every secret and variable of [entries] to [scope], one at a time, calling [onResult] after
 * each. Secrets are sealed to the repo's public key first. Nothing on GitHub that isn't in the set
 * is touched, and nothing is written to the vault.
 */
suspend fun pushToGitHub(
    client: GitHubClient,
    token: String,
    scope: ActionsScope,
    entries: List<EnvEntry>,
    onResult: (PushResult) -> Unit,
) {
    val list = entries.filter { it.key.isNotBlank() }.distinctBy { it.key.uppercase() to it.secret }
    val secrets = list.filter { it.secret }
    val vars = list.filter { !it.secret }
    if (secrets.isNotEmpty()) {
        val key = try { client.publicKey(token, scope) } catch (e: GitHubException) {
            secrets.forEach { onResult(PushResult(it.key, true, e.message)) }
            null
        }
        if (key != null) secrets.forEach { e ->
            val err = try { client.putSecret(token, scope, e.key, e.value, key); null } catch (x: GitHubException) { x.message }
            onResult(PushResult(e.key, true, err))
        }
    }
    if (vars.isNotEmpty()) {
        val existing = try { client.variables(token, scope).map { it.name.uppercase() }.toSet() } catch (e: GitHubException) {
            vars.forEach { onResult(PushResult(it.key, false, e.message)) }
            null
        }
        if (existing != null) vars.forEach { e ->
            val there = e.key.uppercase() in existing
            val err = try { client.putVariable(token, scope, e.key, e.value, there); null } catch (x: GitHubException) { x.message }
            onResult(PushResult(e.key, false, err, created = !there))
        }
    }
}
