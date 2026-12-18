package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.SealedItem
import com.arkhins.akashic.vault.Vault
import com.arkhins.akashic.vault.VaultFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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
 * Keeps this device's vault and the account's cloud copy in step, item by item: it reads the cloud's
 * small index, fetches only the items another device changed, merges them in, and sends only the items
 * the cloud doesn't have yet. When nothing changed on either side, a sync is one tiny request.
 *
 * [legacy] is the old sync (the whole vault in Firestore). It's only read: once, to bring an account's
 * copy over, and after that whenever a device on an older Akashic has sent a newer copy there.
 */
class CloudSync(
    private val vault: Vault,
    private val account: Account,
    private val store: CloudStore?,
    private val device: String,
    private val legacy: CloudVault? = null,
) {
    private val _state = MutableStateFlow<SyncState>(SyncState.Off)
    val state: StateFlow<SyncState> = _state.asStateFlow()
    private val lock = Mutex()

    /** The cloud's index as last seen and what this device's vault looked like then. */
    private class Known(val etag: String, val head: CloudHead, val sig: String)
    private var known: Known? = null

    /** Each item's blob hash, worked out once per change. */
    private class Hashed(val at: Long, val length: Int, val code: Int, val hash: String)
    private val hashes = HashMap<String, Hashed>()

    val available: Boolean get() = store != null || legacy != null

    suspend fun syncNow() = lock.withLock {
        val s = store
        if (s == null && legacy == null) return@withLock
        val uid = account.verifiedUid()
        if (uid == null) { _state.value = SyncState.Off; return@withLock }
        val before = _state.value
        _state.value = SyncState.Working
        _state.value = try {
            val token = account.idToken() ?: throw CloudException("You were signed out. Sign in again.")
            if (s != null) pass(s, uid, token) else whole(legacy!!, uid, token)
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

    /** The old sync, for a build with no sync server yet: the whole vault read from Firestore, merged, and sent back whole. */
    private suspend fun whole(c: CloudVault, uid: String, token: String): SyncState {
        val copy = c.read(uid, token)
        val remote = copy?.let { vault.parseBackup(it.text) }
        return when {
            copy != null && remote == null -> SyncState.Failed("The cloud copy was made by a newer Akashic. Update this app.")
            remote != null && !vault.sameVault(remote) -> SyncState.OtherVault(copy.device)
            else -> {
                if (remote != null) vault.mergeFromCloud(remote)
                val mine = vault.backup() ?: throw CloudException("The vault is locked.")
                if (copy == null || copy.text != mine) c.write(uid, token, mine, device, nowMillis(), copy?.chunks ?: 0)
                SyncState.Synced(nowMillis())
            }
        }
    }

    /** One sync, read again from the top when another device changed the cloud copy meanwhile. */
    private suspend fun pass(s: CloudStore, uid: String, token: String): SyncState {
        repeat(TRIES) {
            try {
                return once(s, uid, token)
            } catch (e: CloudConflict) {
                known = null
            }
        }
        throw CloudException("Another device kept changing the cloud copy. Sync tries again by itself.")
    }

    private suspend fun once(s: CloudStore, uid: String, token: String): SyncState {
        val start = vault.snapshot() ?: throw CloudException("The vault is locked.")
        val k = known
        val r = s.head(token, k?.etag)
        val head = if (r.same && k != null) k.head else r.head
        val etag = if (r.same && k != null) k.etag else r.etag
        if (head != null && head.format > FORMAT) return SyncState.Failed("The cloud copy was made by a newer Akashic. Update this app.")
        if (head != null && !vault.sameVault(fileOf(head, emptyList()))) return SyncState.OtherVault(head.device)

        val oldAt = legacyStamp(uid, token)
        val catchUp = oldAt != null && oldAt > (head?.firestoreAt ?: 0L)
        if (r.same && k != null && !catchUp && k.sig == sig(start)) return SyncState.Synced(nowMillis())

        // What a device on an older Akashic sent to the old sync.
        var firestoreAt = head?.firestoreAt ?: 0L
        if (catchUp) {
            val copy = legacy?.read(uid, token)
            val old = copy?.let { vault.parseBackup(it.text) }
            if (old != null) {
                if (vault.sameVault(old)) vault.mergeFromCloud(old)
                else if (head == null) return SyncState.OtherVault(copy.device)
            }
            firestoreAt = oldAt!!
        }

        // What changed in the cloud: only those items come down.
        if (head != null) {
            val mine = vault.snapshot() ?: throw CloudException("The vault is locked.")
            val local = mine.items.associateBy { it.id }
            val gone = mine.removed.groupBy { it.id }.mapValues { (_, r) -> r.maxOf { it.at } }
            val want = withContext(Dispatchers.Default) {
                head.items.filter { e ->
                    val l = local[e.id]
                    (gone[e.id] ?: Long.MIN_VALUE) < e.at && (l == null || l.updatedAt < e.at || (l.updatedAt == e.at && hashOf(l) != e.h))
                }
            }
            val blobs = if (want.isEmpty()) emptyMap() else s.fetch(token, want.map { it.name })
            vault.mergeFromCloud(fileOf(head, want.map { SealedItem(it.id, it.type, blobs.getValue(it.name), it.at) }))
        }

        // What the cloud doesn't have: only those items go up.
        val mine = vault.snapshot() ?: throw CloudException("The vault is locked.")
        val entries = withContext(Dispatchers.Default) { mine.items.map { CloudEntry(it.id, it.type, it.updatedAt, hashOf(it), CloudStore.key(it.id)) } }
        val theirs = head?.items.orEmpty().map { it.name }.toSet()
        val next = CloudHead(
            createdAt = mine.createdAt, password = mine.password, recovery = mine.recovery, check = mine.check,
            removed = mine.removed, items = entries, device = device, updatedAt = nowMillis(), firestoreAt = firestoreAt,
        )
        val kept = if (head != null && etag != null && sameContent(head, next)) {
            Known(etag, head, sig(mine))
        } else {
            val blobs = mine.items.associateBy { it.id }
            s.store(token, entries.filter { it.name !in theirs }.associate { it.name to blobs.getValue(it.id).blob })
            val names = entries.map { it.name }.toSet()
            Known(s.commit(token, next, if (head == null) null else etag, theirs - names), next, sig(mine))
        }
        known = kept
        return SyncState.Synced(nowMillis())
    }

    /**
     * Joins the cloud vault: this device's items move into it and its master password becomes this
     * device's. Returns false when [password] doesn't open the cloud vault.
     */
    suspend fun joinCloudVault(password: String): Boolean = lock.withLock {
        val s = store
        val uid = account.verifiedUid() ?: return@withLock false
        val token = account.idToken() ?: return@withLock false
        val remote = cloudFile(s, uid, token, whole = true) ?: return@withLock false
        if (!vault.adoptCloud(remote, password)) return@withLock false
        account.resave()
        known = null
        _state.value = try {
            if (s != null) pass(s, uid, token) else legacy?.let { whole(it, uid, token) } ?: SyncState.Off
        } catch (e: CloudException) {
            SyncState.Failed(e.message ?: "Sync failed.")
        }
        true
    }

    /**
     * Whether the account keeps a vault in the cloud other than this device's: the one setup can
     * bring here. Only reads; nothing is sent.
     */
    suspend fun hasOtherVault(): Boolean = lock.withLock {
        val s = store
        val uid = account.verifiedUid() ?: return@withLock false
        val token = account.idToken() ?: return@withLock false
        val remote = cloudFile(s, uid, token, whole = false) ?: return@withLock false
        !vault.sameVault(remote)
    }

    /** Removes the account's cloud copy, the old sync's too; the vault on this device stays. */
    suspend fun deleteCloudCopy() = lock.withLock {
        val s = store
        val uid = account.verifiedUid() ?: return@withLock
        val token = account.idToken() ?: return@withLock
        if (s == null) legacy?.delete(uid, token)
        else {
            s.erase(token)
            try { legacy?.delete(uid, token) } catch (e: CloudException) { /* the old copy is gone already or out of reach */ }
        }
        known = null
        _state.value = SyncState.Off
    }

    /** After signing out: nothing to sync until someone signs in again. */
    fun reset() { _state.value = SyncState.Off; known = null }

    /** The cloud vault: from the cloud's index ([whole]: with every item), or else the old sync's copy. */
    private suspend fun cloudFile(s: CloudStore?, uid: String, token: String, whole: Boolean): VaultFile? {
        val head = s?.head(token, null)?.head
        if (head != null) {
            val blobs = if (whole && head.items.isNotEmpty()) s.fetch(token, head.items.map { it.name }) else emptyMap()
            return fileOf(head, if (whole) head.items.map { SealedItem(it.id, it.type, blobs.getValue(it.name), it.at) } else emptyList())
        }
        val copy = legacy?.read(uid, token) ?: return null
        return vault.parseBackup(copy.text)
    }

    /** When the old sync last got a copy; null when it has none or can't be asked (it's only a catch-up). */
    private suspend fun legacyStamp(uid: String, token: String): Long? {
        val l = legacy ?: return null
        return try { l.stamp(uid, token)?.takeIf { it > 0 } } catch (e: CloudException) { null }
    }

    private fun fileOf(head: CloudHead, items: List<SealedItem>) = VaultFile(
        createdAt = head.createdAt, password = head.password, recovery = head.recovery, check = head.check,
        items = items, removed = head.removed,
    )

    private fun hashOf(item: SealedItem): String {
        val h = hashes[item.id]
        val code = item.blob.hashCode()
        if (h != null && h.at == item.updatedAt && h.length == item.blob.length && h.code == code) return h.hash
        return CloudStore.hash(item.blob).also { hashes[item.id] = Hashed(item.updatedAt, item.blob.length, code, it) }
    }

    /** What this device's vault holds, in short: when it differs from the last sync's, there is something to send. */
    private fun sig(f: VaultFile): String = buildString {
        append(f.check).append('|').append(f.password.wrappedKey).append('|').append(f.recovery.wrappedKey)
        f.items.sortedBy { it.id }.forEach { append('|').append(it.id).append(':').append(it.updatedAt).append(':').append(it.blob.length) }
        append('#')
        f.removed.sortedBy { it.id }.forEach { append('|').append(it.id).append(':').append(it.at) }
    }

    private fun sameContent(a: CloudHead, b: CloudHead) =
        a.check == b.check && a.password == b.password && a.recovery == b.recovery && a.firestoreAt == b.firestoreAt &&
            a.items.toSet() == b.items.toSet() && a.removed.toSet() == b.removed.toSet()

    companion object {
        const val FORMAT = 2
        private const val TRIES = 3

        /**
         * The sync server every build talks to: real vaults, all channels (the Worker in cloud/sync, on the
         * akashic-vault R2 bucket). Firestore is only read, to bring an account's old copy over.
         */
        const val SERVER = "https://akashic-sync.arkhins.workers.dev"
    }
}
