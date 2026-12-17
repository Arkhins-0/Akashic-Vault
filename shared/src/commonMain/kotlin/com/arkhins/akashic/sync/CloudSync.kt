package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SyncState {
    /** No account, or its email isn't verified yet. */
    data object Off : SyncState
    data object Working : SyncState
    /** In step with the cloud as of [at]. */
    data class Synced(val at: Long) : SyncState
    /** The cloud holds a different vault (made on another device): its master password brings it here. */
    data class OtherVault(val device: String) : SyncState
    data class Failed(val message: String) : SyncState
}

/**
 * Keeps this device's vault and the account's cloud copy in step: reads the cloud copy, merges it in
 * when it's the same vault, and sends the result back when the cloud is behind.
 */
class CloudSync(private val vault: Vault, private val account: Account, private val cloud: CloudVault?, private val device: String) {
    private val _state = MutableStateFlow<SyncState>(SyncState.Off)
    val state: StateFlow<SyncState> = _state.asStateFlow()
    private val lock = Mutex()

    val available: Boolean get() = cloud != null

    suspend fun syncNow() = lock.withLock {
        val c = cloud ?: return@withLock
        val uid = account.verifiedUid()
        if (uid == null) { _state.value = SyncState.Off; return@withLock }
        val before = _state.value
        _state.value = SyncState.Working
        _state.value = try {
            val token = account.idToken() ?: throw CloudException("You were signed out. Sign in again.")
            val copy = c.read(uid, token)
            val remote = copy?.let { vault.parseBackup(it.text) }
            when {
                copy != null && remote == null -> SyncState.Failed("The cloud copy was made by a newer Akashic. Update this app.")
                remote != null && !vault.sameVault(remote) -> SyncState.OtherVault(copy.device)
                else -> {
                    if (remote != null) vault.mergeFromCloud(remote)
                    val mine = vault.backup() ?: throw CloudException("The vault is locked.")
                    if (copy == null || copy.text != mine) c.write(uid, token, mine, device, nowMillis(), copy?.chunks ?: 0)
                    SyncState.Synced(nowMillis())
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Stopped half way: not a failure. It says what it said before, and the next sync finishes the job.
            _state.value = if (before is SyncState.Working) SyncState.Off else before
            throw e
        } catch (e: CloudException) {
            SyncState.Failed(e.message ?: "Sync failed.")
        } catch (e: AuthException) {
            SyncState.Failed(e.text)
        }
    }

    /**
     * Joins the cloud vault: this device's items move into it and its master password becomes this
     * device's. Returns false when [password] doesn't open the cloud vault.
     */
    suspend fun joinCloudVault(password: String): Boolean = lock.withLock {
        val c = cloud ?: return@withLock false
        val uid = account.verifiedUid() ?: return@withLock false
        val token = account.idToken() ?: return@withLock false
        val copy = c.read(uid, token) ?: return@withLock false
        val remote = vault.parseBackup(copy.text) ?: return@withLock false
        if (!vault.adoptCloud(remote, password)) return@withLock false
        account.resave()
        val mine = vault.backup() ?: return@withLock false
        c.write(uid, token, mine, device, nowMillis(), copy.chunks)
        _state.value = SyncState.Synced(nowMillis())
        true
    }

    /**
     * Whether the account keeps a vault in the cloud other than this device's: the one setup can
     * bring here. Only reads; nothing is sent.
     */
    suspend fun hasOtherVault(): Boolean = lock.withLock {
        val c = cloud ?: return@withLock false
        val uid = account.verifiedUid() ?: return@withLock false
        val token = account.idToken() ?: return@withLock false
        val copy = c.read(uid, token) ?: return@withLock false
        val remote = vault.parseBackup(copy.text) ?: return@withLock false
        !vault.sameVault(remote)
    }

    /** Removes the account's cloud copy; the vault on this device stays. */
    suspend fun deleteCloudCopy() = lock.withLock {
        val c = cloud ?: return@withLock
        val uid = account.verifiedUid() ?: return@withLock
        val token = account.idToken() ?: return@withLock
        c.delete(uid, token)
        _state.value = SyncState.Off
    }

    /** After signing out: nothing to sync until someone signs in again. */
    fun reset() { _state.value = SyncState.Off }
}
