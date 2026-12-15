package com.arkhins.akashic.sync

import com.arkhins.akashic.dev.DbBrowse
import com.arkhins.akashic.dev.DbBucket
import com.arkhins.akashic.dev.SqlResult
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** How a service signed in with a pasted key stands: Neon, Supabase. */
sealed interface KeyState {
    data object NotSetUp : KeyState
    data object SignedOut : KeyState
    /** [name] is whose key it is, as the service says; [orgId] the organization the pages read, blank for none. */
    data class SignedIn(val name: String, val orgId: String, val orgName: String) : KeyState
}

/** A sign-in with a pasted key, sealed with the vault key next to the vault (see Vault.writeLocalSecret). */
@Serializable
data class KeySession(val token: String, val name: String, val orgId: String = "", val orgName: String = "", val at: Long = 0)

/**
 * A connection made by pasting a key the service gave. The key never leaves this device except
 * to that service; it is not in backups or sync.
 */
abstract class KeyAccount(private val vault: Vault, private val file: String, private val available: Boolean) {
    private val json = Json { ignoreUnknownKeys = true }
    private var session: KeySession? = null
    private var loaded = false

    private val _state = MutableStateFlow<KeyState>(if (available) KeyState.SignedOut else KeyState.NotSetUp)
    val state: StateFlow<KeyState> = _state.asStateFlow()

    fun load() {
        if (!available || loaded) return
        val text = vault.readLocalSecret(file) ?: return
        loaded = true
        session = runCatching { json.decodeFromString(KeySession.serializer(), text) }.getOrNull()
        publish()
    }

    /** The vault locked: the key is still on the device, sealed. */
    fun forget() {
        session = null
        loaded = false
        cleared()
        if (available) _state.value = KeyState.SignedOut
    }

    fun resave() { session?.let(::save) }

    fun signOut() {
        session = null
        cleared()
        vault.writeLocalSecret(file, null)
        publish()
    }

    fun token(): String? = session?.token
    fun orgId(): String? = session?.orgId?.takeIf { it.isNotBlank() }

    /** Which organization the pages read. */
    fun useOrg(id: String, name: String) { session?.let { save(it.copy(orgId = id, orgName = name)) } }

    /** Whose key it is, said again when a better name is known. */
    fun rename(name: String) { session?.let { if (name.isNotBlank() && it.name != name) save(it.copy(name = name)) } }

    protected fun keep(token: String, name: String, orgId: String, orgName: String) = save(KeySession(token, name, orgId, orgName, nowMillis()))

    /** What was read with the key is dropped. */
    protected open fun cleared() {}

    private fun save(s: KeySession) {
        session = s
        loaded = true
        vault.writeLocalSecret(file, json.encodeToString(KeySession.serializer(), s))
        publish()
    }

    private fun publish() {
        val s = session
        _state.value = when {
            !available -> KeyState.NotSetUp
            s == null -> KeyState.SignedOut
            else -> KeyState.SignedIn(s.name, s.orgId, s.orgName)
        }
    }
}

/** The optional Neon connection: read projects, branches and connection strings with an API key. */
class NeonAccount(vault: Vault, http: Http?) : KeyAccount(vault, Vault.NEON_FILE, http != null) {
    val client: NeonClient? = if (http != null) NeonClient(http) else null
    /** The organizations the key reaches, read at sign-in and when the page opens. */
    var orgs: List<NeonOrg> = emptyList()
        private set

    /** Signs in with an API key; Neon is asked what it reaches before it's kept. */
    suspend fun signIn(raw: String): SignInResult {
        val c = client ?: return SignInResult.Failed("Neon isn't available here.")
        val token = GitHubCli.clean(raw) ?: return SignInResult.Failed("That doesn't look like a Neon API key.")
        val found = try { c.orgs(token) } catch (e: NeonException) {
            return SignInResult.Failed(if (e.status == 401 || e.status == 403) "Neon doesn't accept this key. It may have been removed." else e.message ?: "")
        }
        orgs = found
        val name = c.me(token).ifBlank { found.firstOrNull()?.name.orEmpty() }.ifBlank { "Neon" }
        keep(token, name, found.firstOrNull()?.id.orEmpty(), found.firstOrNull()?.name.orEmpty())
        return SignInResult.Done(name)
    }

    /** Reads the organizations again; the kept list when Neon can't be reached. */
    suspend fun readOrgs(): List<NeonOrg> {
        val c = client ?: return orgs
        val t = token() ?: return orgs
        runCatching { c.orgs(t) }.getOrNull()?.let { orgs = it }
        return orgs
    }

    /** Says whose key it is again: a name set since, or a key kept before names were read. */
    suspend fun refreshName() {
        val c = client ?: return
        val t = token() ?: return
        c.me(t).takeIf { it.isNotBlank() }?.let(::rename)
    }

    override fun cleared() { orgs = emptyList() }
}

/** The optional Supabase connection: read projects, their API keys and database address with an access token. */
class SupabaseAccount(vault: Vault, http: Http?) : KeyAccount(vault, Vault.SUPABASE_FILE, http != null) {
    val client: SupabaseClient? = if (http != null) SupabaseClient(http) else null

    /** Signs in with an access token; Supabase is asked for the projects before it's kept. */
    suspend fun signIn(raw: String): SignInResult {
        val c = client ?: return SignInResult.Failed("Supabase isn't available here.")
        val token = GitHubCli.clean(raw) ?: return SignInResult.Failed("That doesn't look like a Supabase access token.")
        // A scoped token may be refused the profile or the organizations and still read projects.
        val projects = try { c.projects(token) } catch (e: SupabaseException) {
            return SignInResult.Failed(when (e.status) {
                401 -> "Supabase doesn't accept this token. It may have run out or been removed."
                403 -> "This token can't list projects. Give it read access to projects and try again."
                else -> e.message ?: ""
            })
        }
        val orgs = try { c.orgs(token) } catch (e: SupabaseException) { emptyMap() }
        // One organization's name stands for the account only when it is the only one.
        val name = supabaseName(c.profile(token), orgs)
        keep(token, name, "", "")
        return SignInResult.Done(name)
    }
}

/** A person as a profile has them: first and last name, else the email. */
fun personName(first: String?, last: String?, email: String?): String =
    listOfNotNull(first, last).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ").ifBlank { email?.trim().orEmpty() }

/** Whose Supabase token it is: the profile's name or email, else the organization when there is just one. */
fun supabaseName(profile: String, orgs: Map<String, String>): String =
    profile.ifBlank { orgs.values.singleOrNull { it.isNotBlank() }.orEmpty() }.ifBlank { "Supabase" }

/** A database a live query can go to. Only IDs: the key stays with the account. */
sealed interface DbSource {
    data class Neon(val project: String, val branch: String, val database: String, val role: String) : DbSource
    data class Supabase(val ref: String) : DbSource
}

/** A live read that didn't work. [refused] when the key simply isn't allowed to. */
class DbException(message: String, val refused: Boolean = false) : Exception(message)

/**
 * Looking inside a database while the page is open: tables, rows, buckets and files. Every
 * query only reads, and nothing it returns is written to the vault.
 */
class DbLive(private val neon: NeonAccount, private val supabase: SupabaseAccount) {
    /** The connection string of the Neon branch being looked at. In memory only, and dropped on lock. */
    private var uri: Pair<DbSource.Neon, String>? = null

    fun forget() { uri = null }

    suspend fun sql(source: DbSource, query: String): SqlResult = when (source) {
        is DbSource.Supabase -> {
            val c = supabase.client ?: throw DbException("Supabase isn't available here.")
            val t = supabase.token() ?: throw DbException("Connect Supabase first.")
            try { c.sql(t, source.ref, query) } catch (e: SupabaseException) {
                throw DbException(if (e.status == 403) "This token isn't allowed to read the database." else e.message ?: "Supabase couldn't be read.", e.status == 403)
            }
        }
        is DbSource.Neon -> {
            val c = neon.client ?: throw DbException("Neon isn't available here.")
            val t = neon.token() ?: throw DbException("Connect Neon first.")
            try {
                val u = uri?.takeIf { it.first == source }?.second
                    ?: c.connectionUri(t, source.project, source.branch, source.database, source.role, false).also { uri = source to it }
                c.sql(u, query)
            } catch (e: NeonException) {
                // A password reset on Neon makes the string held here stale: read it again next time.
                uri = null
                throw DbException(e.message ?: "Neon couldn't be read.", e.status == 403)
            }
        }
    }

    /**
     * A Supabase project's storage buckets with what they hold. A token that may read storage
     * but not the database still gets the buckets, without their sizes.
     */
    suspend fun buckets(ref: String): List<DbBucket> = try {
        DbBrowse.buckets(sql(DbSource.Supabase(ref), DbBrowse.BUCKETS))
    } catch (e: DbException) {
        val c = supabase.client ?: throw e
        val t = supabase.token() ?: throw e
        try { c.bucketNames(t, ref) } catch (x: SupabaseException) { throw DbException(x.message ?: "Supabase couldn't be read.") }
    }
}
