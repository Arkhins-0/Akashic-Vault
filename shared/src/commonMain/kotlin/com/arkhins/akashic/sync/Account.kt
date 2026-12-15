package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/** Where the account stands, for the screens. */
sealed interface AccountState {
    /** This build has no Firebase settings (google-services.json was missing). */
    data object NotSetUp : AccountState
    data object SignedOut : AccountState
    /** Signed up or in, but the email link hasn't been opened yet. Sync waits for it. */
    data class Unverified(val email: String) : AccountState
    data class SignedIn(val email: String, val name: String = "") : AccountState
}

/**
 * The optional account: email and password with a verification email, and a reset email for a
 * forgotten password. The account password is separate from the master password: Firebase only
 * ever sees the account password, never the master password or the vault key.
 */
class Account(private val vault: Vault, app: FirebaseApp?, http: Http?, private val now: () -> Long = ::nowMillis) {
    private val client = if (app != null && http != null) AuthClient(app, http, now) else null
    private val json = Json { ignoreUnknownKeys = true }
    private var session: Session? = null
    private var loaded = false

    private val _state = MutableStateFlow<AccountState>(if (client == null) AccountState.NotSetUp else AccountState.SignedOut)
    val state: StateFlow<AccountState> = _state.asStateFlow()

    /** When the verification email may be sent again (Firebase limits how often). */
    var resendAllowedAt = 0L
        private set

    /** Reads the saved session once the vault is open. */
    fun load() {
        if (client == null || loaded) return
        val text = vault.readLocalSecret(Vault.ACCOUNT_FILE) ?: return
        loaded = true
        session = runCatching { json.decodeFromString<Session>(text) }.getOrNull()
        publish()
    }

    /** The vault locked: drop the tokens from memory. They stay sealed on disk. */
    fun forget() {
        session = null
        loaded = false
        if (client != null) _state.value = AccountState.SignedOut
    }

    /** Makes the account and sends the verification email. */
    suspend fun create(email: String, password: String) {
        val c = need()
        val s = c.signUp(email, password)
        save(s)
        runCatching { c.sendVerification(s.idToken) }
        resendAllowedAt = now() + RESEND_WAIT
    }

    suspend fun signIn(email: String, password: String) {
        val c = need()
        save(c.signIn(email, password))
    }

    /** Signs in with Google; the account is made on first use and its email is already verified. */
    suspend fun signInWithGoogle(googleIdToken: String) {
        save(need().signInWithGoogle(googleIdToken))
    }

    /** Sends the verification email again. */
    suspend fun resendVerification() {
        val c = need()
        val s = fresh(c)
        c.sendVerification(s.idToken)
        resendAllowedAt = now() + RESEND_WAIT
    }

    /** Asks Firebase whether the link was opened; true once verified. */
    suspend fun checkVerified(): Boolean {
        val c = need()
        // A refreshed token carries email_verified, which the sync rules will check.
        val s = c.refresh(session ?: throw AuthException(AuthError.SIGNED_OUT))
        val verified = c.lookup(s.idToken)
        save(s.copy(emailVerified = verified))
        return verified
    }

    suspend fun sendPasswordReset(email: String) = need().sendPasswordReset(email)

    /** Changes the account password (not the master password). */
    suspend fun changePassword(newPassword: String) {
        val c = need()
        save(c.changePassword(fresh(c), newPassword))
    }

    fun signOut() {
        session = null
        vault.writeLocalSecret(Vault.ACCOUNT_FILE, null)
        publish()
    }

    /** Deletes the account at Firebase. The vault on this device stays. */
    suspend fun deleteAccount() {
        val c = need()
        c.deleteAccount(fresh(c).idToken)
        signOut()
    }

    /** A working ID token for sync, refreshed when it's about to expire. */
    suspend fun idToken(): String? = client?.let { c -> session?.let { fresh(c).idToken } }

    /** The signed-in account's id, when its email is verified; sync only runs for those. */
    fun verifiedUid(): String? = session?.takeIf { it.emailVerified }?.uid

    /** Seals the session again, after the vault key changed (the device adopted the cloud vault). */
    fun resave() { session?.let(::save) }

    private suspend fun fresh(c: AuthClient): Session {
        val s = session ?: throw AuthException(AuthError.SIGNED_OUT)
        if (s.expiresAt > now()) return s
        return try {
            c.refresh(s).also { save(it) }
        } catch (e: AuthException) {
            if (e.error == AuthError.SIGNED_OUT) signOut()
            throw e
        }
    }

    private fun need(): AuthClient = client ?: throw AuthException(AuthError.BAD_SETUP, "NOT_SET_UP")

    private fun save(s: Session) {
        session = s
        loaded = true
        vault.writeLocalSecret(Vault.ACCOUNT_FILE, json.encodeToString(Session.serializer(), s))
        publish()
    }

    private fun publish() {
        val s = session
        _state.value = when {
            client == null -> AccountState.NotSetUp
            s == null -> AccountState.SignedOut
            !s.emailVerified -> AccountState.Unverified(s.email)
            else -> AccountState.SignedIn(s.email, s.name)
        }
    }

    companion object {
        const val RESEND_WAIT = 60_000L
    }
}
