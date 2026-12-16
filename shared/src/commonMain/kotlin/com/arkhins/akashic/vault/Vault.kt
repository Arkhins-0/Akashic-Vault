package com.arkhins.akashic.vault

import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.platform.Crypto
import com.arkhins.akashic.platform.DecryptionFailed
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.platform.wipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/*
 * On disk (vault.json):
 *   password slot   Argon2id(master password)  → seals the vault key
 *   recovery slot   Argon2id(recovery code)    → seals the same vault key
 *   check           a known value sealed with the vault key, to test a key from the fingerprint unlock
 *   items           each item sealed on its own with the vault key; its id and type are bound in as AAD
 *
 * The vault key is 32 random bytes made once at setup. It is only in memory while unlocked.
 */

@Serializable
data class KdfParams(val salt: String, val memoryKiB: Int, val iterations: Int, val parallelism: Int)

@Serializable
data class KeySlot(val kdf: KdfParams, val wrappedKey: String)

@Serializable
data class SealedItem(val id: String, val type: String, val blob: String, val updatedAt: Long)

/** An item deleted at [at], kept so a sync doesn't bring it back from another device. */
@Serializable
data class Removed(val id: String, val at: Long)

@Serializable
data class VaultFile(
    val format: Int = 1,
    val createdAt: Long,
    val password: KeySlot,
    val recovery: KeySlot,
    val check: String,
    val items: List<SealedItem> = emptyList(),
    val removed: List<Removed> = emptyList(),
)

data class AddResult(val added: List<OtpEntry>, val skipped: Int)

class Vault(private val files: FileStore) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var file: VaultFile? = files.read(FILE)?.let { runCatching { json.decodeFromString<VaultFile>(it) }.getOrNull() }
    private var key: ByteArray? = null

    private val _entries = MutableStateFlow<List<OtpEntry>>(emptyList())
    val entries: StateFlow<List<OtpEntry>> = _entries.asStateFlow()

    private val _logins = MutableStateFlow<List<LoginItem>>(emptyList())
    val logins: StateFlow<List<LoginItem>> = _logins.asStateFlow()

    private val _envFiles = MutableStateFlow<List<EnvFile>>(emptyList())
    val envFiles: StateFlow<List<EnvFile>> = _envFiles.asStateFlow()

    private val _keystores = MutableStateFlow<List<KeystoreItem>>(emptyList())
    val keystores: StateFlow<List<KeystoreItem>> = _keystores.asStateFlow()

    private val _projects = MutableStateFlow<List<ProjectItem>>(emptyList())
    val projects: StateFlow<List<ProjectItem>> = _projects.asStateFlow()

    private val _apiKeys = MutableStateFlow<List<ApiKeyItem>>(emptyList())
    val apiKeys: StateFlow<List<ApiKeyItem>> = _apiKeys.asStateFlow()

    private val _cards = MutableStateFlow<List<CardItem>>(emptyList())
    val cards: StateFlow<List<CardItem>> = _cards.asStateFlow()

    private val _bankAccounts = MutableStateFlow<List<BankAccountItem>>(emptyList())
    val bankAccounts: StateFlow<List<BankAccountItem>> = _bankAccounts.asStateFlow()

    private val _upiApps = MutableStateFlow<List<UpiAppItem>>(emptyList())
    val upiApps: StateFlow<List<UpiAppItem>> = _upiApps.asStateFlow()

    private val _passcodes = MutableStateFlow<List<PasscodeItem>>(emptyList())
    val passcodes: StateFlow<List<PasscodeItem>> = _passcodes.asStateFlow()

    private val _icons = MutableStateFlow<List<IconItem>>(emptyList())
    val icons: StateFlow<List<IconItem>> = _icons.asStateFlow()

    private val _prefs = MutableStateFlow(VaultPrefs())
    /** Choices that travel with the vault: the checkup findings set aside as fine. */
    val prefs: StateFlow<VaultPrefs> = _prefs.asStateFlow()

    private val _changes = MutableStateFlow(0L)
    /** Goes up each time the vault file is written, so sync knows there's something to send. */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    /** Called with a copy of the key each time the vault opens. Only debug builds set it. */
    var onOpened: ((ByteArray) -> Unit)? = null

    val exists: Boolean get() = file != null
    /** Everything open right now, each thing once: the number Home and You say. Zero while locked. */
    fun savedCount(): Int = _entries.value.size + _logins.value.size + _envFiles.value.size + _keystores.value.size + _apiKeys.value.size +
        _projects.value.size + _cards.value.size + _bankAccounts.value.size + _upiApps.value.size + _passcodes.value.size

    /** Saved things, not counting the custom icons stored beside them. */
    val itemCount: Int get() = file?.items?.count { it.type != TYPE_ICON && it.type != TYPE_PREFS } ?: 0

    /** Makes a new vault. Returns the recovery code to show once. */
    suspend fun create(password: CharArray): String {
        val vaultKey = Crypto.randomBytes(32)
        val code = RecoveryCode.generate()
        val f = withContext(Dispatchers.Default) {
            VaultFile(
                createdAt = nowMillis(),
                password = slot(password.utf8(), vaultKey),
                recovery = slot(RecoveryCode.normalize(code).encodeToByteArray(), vaultKey),
                check = b64(Crypto.seal(vaultKey, CHECK, AAD_CHECK)),
            )
        }
        save(f)
        open(f, vaultKey)
        return code
    }

    suspend fun unlock(password: CharArray): Boolean {
        val f = file ?: return false
        val vaultKey = withContext(Dispatchers.Default) { unwrap(f.password, password.utf8()) } ?: return false
        return open(f, vaultKey)
    }

    /** For the fingerprint unlock, which hands back the vault key itself. */
    fun unlockWithKey(vaultKey: ByteArray): Boolean {
        val f = file ?: return false
        val ok = runCatching { Crypto.open(vaultKey, unb64(f.check), AAD_CHECK).contentEquals(CHECK) }.getOrDefault(false)
        return ok && open(f, vaultKey.copyOf())
    }

    /** Opens the vault with the recovery code and sets a new master password. */
    suspend fun recover(code: String, newPassword: CharArray): Boolean {
        val f = file ?: return false
        val vaultKey = withContext(Dispatchers.Default) {
            unwrap(f.recovery, RecoveryCode.normalize(code).encodeToByteArray())
        } ?: return false
        val updated = withContext(Dispatchers.Default) { f.copy(password = slot(newPassword.utf8(), vaultKey)) }
        save(updated)
        return open(updated, vaultKey)
    }

    suspend fun changePassword(current: CharArray, newPassword: CharArray): Boolean {
        val f = file ?: return false
        val vaultKey = withContext(Dispatchers.Default) { unwrap(f.password, current.utf8()) } ?: return false
        val updated = withContext(Dispatchers.Default) { f.copy(password = slot(newPassword.utf8(), vaultKey)) }
        vaultKey.wipe()
        save(updated)
        return true
    }

    /** Replaces the recovery code. The old one stops working. Needs the master password. */
    suspend fun newRecoveryCode(password: CharArray): String? {
        val f = file ?: return null
        val vaultKey = withContext(Dispatchers.Default) { unwrap(f.password, password.utf8()) } ?: return null
        val code = RecoveryCode.generate()
        val updated = withContext(Dispatchers.Default) {
            f.copy(recovery = slot(RecoveryCode.normalize(code).encodeToByteArray(), vaultKey))
        }
        vaultKey.wipe()
        save(updated)
        return code
    }

    /** A copy of the vault key, for turning on fingerprint unlock. The caller wipes it. */
    fun keyCopy(): ByteArray? = key?.copyOf()

    fun lock() {
        key?.wipe()
        key = null
        _entries.value = emptyList()
        _logins.value = emptyList()
        _envFiles.value = emptyList()
        _keystores.value = emptyList()
        _projects.value = emptyList()
        _apiKeys.value = emptyList()
        _cards.value = emptyList()
        _bankAccounts.value = emptyList()
        _upiApps.value = emptyList()
        _passcodes.value = emptyList()
        _icons.value = emptyList()
        _prefs.value = VaultPrefs()
        _unlocked.value = false
    }

    fun add(drafts: List<OtpDraft>): AddResult {
        val existing = _entries.value.toMutableList()
        val added = mutableListOf<OtpEntry>()
        var skipped = 0
        val now = nowMillis()
        for (d in drafts) {
            val e = d.toEntry(newId(), now)
            if (existing.any { it.sameAccountAs(e) }) { skipped++; continue }
            existing += e
            added += e
        }
        if (added.isNotEmpty()) put(added)
        return AddResult(added, skipped)
    }

    fun update(entry: OtpEntry) = put(listOf(entry))

    /** Deletes any item, whatever its type. */
    fun delete(id: String) {
        val f = file ?: return
        _entries.value = _entries.value.filterNot { it.id == id }
        _logins.value = _logins.value.filterNot { it.id == id }
        _envFiles.value = _envFiles.value.filterNot { it.id == id }
        _keystores.value = _keystores.value.filterNot { it.id == id }
        _projects.value = _projects.value.filterNot { it.id == id }
        _apiKeys.value = _apiKeys.value.filterNot { it.id == id }
        _cards.value = _cards.value.filterNot { it.id == id }
        _bankAccounts.value = _bankAccounts.value.filterNot { it.id == id }
        _upiApps.value = _upiApps.value.filterNot { it.id == id }
        _passcodes.value = _passcodes.value.filterNot { it.id == id }
        _icons.value = _icons.value.filterNot { it.id == id }
        save(f.copy(items = f.items.filterNot { it.id == id }, removed = f.removed.filterNot { it.id == id } + Removed(id, nowMillis())))
    }

    // ---- logins ----

    /** Adds or replaces a login. A blank id means new. */
    fun saveLogin(login: LoginItem): LoginItem {
        val now = nowMillis()
        val l = if (login.id.isBlank()) login.copy(id = newId(), createdAt = now, updatedAt = now) else login.copy(updatedAt = now)
        sealAll(TYPE_LOGIN, listOf(l.id to json.encodeToString(l)))
        _logins.value = upsert(_logins.value, listOf(l)) { it.id }
        return l
    }

    /** Adds many logins at once (import). Skips ones already here with the same site, username and password. */
    fun addLogins(items: List<LoginItem>): Pair<Int, Int> = addLoginsListed(items).let { it.first.size to it.second }

    /** Adds the logins that aren't here yet. Gives back the ones added, and how many were already here. */
    fun addLoginsListed(items: List<LoginItem>): Pair<List<LoginItem>, Int> {
        val now = nowMillis()
        val fresh = items.filter { n -> _logins.value.none { it.sameLoginAs(n) } }
            .distinctBy { Triple(it.host(), it.username, it.password) }
            .map { it.copy(id = newId(), createdAt = now, updatedAt = now) }
        if (fresh.isNotEmpty()) {
            sealAll(TYPE_LOGIN, fresh.map { it.id to json.encodeToString(it) })
            _logins.value = _logins.value + fresh
        }
        return fresh to (items.size - fresh.size)
    }

    // ---- env files ----

    fun saveEnv(given: EnvFile): EnvFile {
        // Blank lines above and below a value are dropped: they came with a paste, and would make
        // the same JSON look different from the service's copy.
        val env = given.copy(entries = given.entries.map { if (it.value == withoutBlankLines(it.value)) it else it.copy(value = withoutBlankLines(it.value)) })
        val now = nowMillis()
        val old = if (env.id.isBlank()) null else _envFiles.value.firstOrNull { it.id == env.id }
        val stamped = env.copy(changedAt = changeTimes(old, env, now), synced = typedIn(old, env))
        val e = if (env.id.isBlank()) stamped.copy(id = newId(), createdAt = now, updatedAt = now) else stamped.copy(updatedAt = now)
        sealAll(TYPE_ENV, listOf(e.id to json.encodeToString(e)))
        _envFiles.value = upsert(_envFiles.value, listOf(e)) { it.id }
        return e
    }

    private val blankTop = Regex("""^(?:[ \t]*\r?\n)+""")
    private val blankEnd = Regex("""(?:\r?\n[ \t]*)+$""")

    /** [value] without the empty lines above and below it; the first line keeps its indent. */
    private fun withoutBlankLines(value: String): String = value.replace(blankTop, "").replace(blankEnd, "")

    /**
     * The copy from the last sync, once a value is typed into a name that came alone. The service
     * hides that value, so the first one typed counts as the service's own (as one pasted in does)
     * and the copy takes it: a change made after that can then be told, and is one to send.
     */
    private fun typedIn(old: EnvFile?, next: EnvFile): RemoteCopy? {
        val synced = next.synced ?: return null
        val before = old?.entries?.associate { it.key to it.value } ?: return synced
        val typed = next.entries.filter { it.value.isNotEmpty() && before[it.key] == "" }.associate { it.key to it.value }
        if (typed.isEmpty()) return synced
        val seen = next.seen?.values?.associateBy { it.key }
        return synced.copy(values = synced.values.map { r ->
            val hides = seen?.get(r.key)?.let { it.value == null } ?: (r.sensitive || r.value == null)
            val v = typed[r.key]
            if (v != null && r.value.isNullOrEmpty() && hides) r.copy(value = v) else r
        })
    }

    /**
     * When each of [next]'s values last changed: [now] for one that is new or different from
     * [old]'s, the time already kept for one that is the same. A name taken out keeps its time
     * for as long as the service's copy still has it, so "removed here" can say when.
     */
    private fun changeTimes(old: EnvFile?, next: EnvFile, now: Long): Map<String, Long> {
        val before = old?.entries?.associate { it.key to it.value }.orEmpty()
        val kept = old?.changedAt.orEmpty()
        val out = LinkedHashMap<String, Long>()
        next.entries.forEach { e ->
            if (e.key.isBlank()) return@forEach
            val at = if (old != null && before[e.key] == e.value) kept[e.key] else now
            if (at != null) out[e.key] = at
        }
        val there = (next.synced?.values.orEmpty() + next.seen?.values.orEmpty()).map { it.key }.toSet()
        there.filter { it !in out && next.entries.none { e -> e.key == it } }.forEach { key ->
            (if (before.containsKey(key)) now else kept[key])?.let { out[key] = it }
        }
        return out
    }

    // ---- keystores ----

    fun saveKeystore(ks: KeystoreItem): KeystoreItem {
        val now = nowMillis()
        val k = if (ks.id.isBlank()) ks.copy(id = newId(), createdAt = now, updatedAt = now) else ks.copy(updatedAt = now)
        sealAll(TYPE_KEYSTORE, listOf(k.id to json.encodeToString(k)))
        _keystores.value = upsert(_keystores.value, listOf(k)) { it.id }
        return k
    }

    // ---- projects ----

    fun saveProject(p: ProjectItem): ProjectItem {
        val now = nowMillis()
        val item = if (p.id.isBlank()) p.copy(id = newId(), createdAt = now, updatedAt = now) else p.copy(updatedAt = now)
        sealAll(TYPE_PROJECT, listOf(item.id to json.encodeToString(item)))
        _projects.value = upsert(_projects.value, listOf(item)) { it.id }
        return item
    }

    // ---- API keys ----

    fun saveApiKey(a: ApiKeyItem): ApiKeyItem {
        val now = nowMillis()
        val item = if (a.id.isBlank()) a.copy(id = newId(), createdAt = now, updatedAt = now) else a.copy(updatedAt = now)
        sealAll(TYPE_APIKEY, listOf(item.id to json.encodeToString(item)))
        _apiKeys.value = upsert(_apiKeys.value, listOf(item)) { it.id }
        return item
    }

    // ---- cards and bank accounts ----

    /** Adds or replaces a card. A blank id means new. */
    fun saveCard(c: CardItem): CardItem {
        val now = nowMillis()
        val item = if (c.id.isBlank()) c.copy(id = newId(), createdAt = now, updatedAt = now) else c.copy(updatedAt = now)
        sealAll(TYPE_CARD, listOf(item.id to json.encodeToString(item)))
        _cards.value = upsert(_cards.value, listOf(item)) { it.id }
        return item
    }

    /** Adds or replaces a bank account. A blank id means new. */
    fun saveBankAccount(a: BankAccountItem): BankAccountItem {
        val now = nowMillis()
        val item = if (a.id.isBlank()) a.copy(id = newId(), createdAt = now, updatedAt = now) else a.copy(updatedAt = now)
        sealAll(TYPE_BANK, listOf(item.id to json.encodeToString(item)))
        _bankAccounts.value = upsert(_bankAccounts.value, listOf(item)) { it.id }
        return item
    }

    /** Adds or replaces a payment app. A blank id means new. */
    fun saveUpiApp(a: UpiAppItem): UpiAppItem {
        val now = nowMillis()
        val item = if (a.id.isBlank()) a.copy(id = newId(), createdAt = now, updatedAt = now) else a.copy(updatedAt = now)
        sealAll(TYPE_UPI, listOf(item.id to json.encodeToString(item)))
        _upiApps.value = upsert(_upiApps.value, listOf(item)) { it.id }
        return item
    }

    /** Adds or replaces an app's passcodes. A blank id means new. */
    fun savePasscode(p: PasscodeItem): PasscodeItem {
        val now = nowMillis()
        val item = if (p.id.isBlank()) p.copy(id = newId(), createdAt = now, updatedAt = now) else p.copy(updatedAt = now)
        sealAll(TYPE_PASSCODE, listOf(item.id to json.encodeToString(item)))
        _passcodes.value = upsert(_passcodes.value, listOf(item)) { it.id }
        return item
    }

    // ---- icons ----

    /** Stores a prepared icon (a small PNG). The same picture twice gives back the one already here. */
    fun saveIcon(png: ByteArray, label: String, fetched: Boolean = false): IconItem {
        val b = b64(png)
        _icons.value.firstOrNull { it.png == b }?.let { old ->
            // Uploading a picture the app had fetched makes it one of yours.
            if (!fetched && old.fromSite) {
                val mine = old.copy(label = label, fetched = false)
                sealAll(TYPE_ICON, listOf(mine.id to json.encodeToString(mine)))
                _icons.value = _icons.value.map { if (it.id == mine.id) mine else it }
                return mine
            }
            return old
        }
        val icon = IconItem(newId(), b, label, nowMillis(), fetched)
        sealAll(TYPE_ICON, listOf(icon.id to json.encodeToString(icon)))
        _icons.value = _icons.value + icon
        return icon
    }

    /** How many items show this icon. */
    fun iconUses(id: String): Int =
        _entries.value.count { it.iconId == id } + _logins.value.count { it.iconId == id } + _envFiles.value.count { it.iconId == id || id in it.appIcons.values } +
            _keystores.value.count { it.iconId == id } + _projects.value.count { it.iconId == id } + _apiKeys.value.count { it.iconId == id } +
            _cards.value.count { it.iconId == id } + _bankAccounts.value.count { it.iconId == id } +
            _upiApps.value.count { it.iconId == id } + _passcodes.value.count { it.iconId == id }

    /** Deletes an icon; items that used it go back to their letter tile. */
    fun deleteIcon(id: String) {
        _entries.value.filter { it.iconId == id }.map { it.copy(iconId = "") }.takeIf { it.isNotEmpty() }?.let(::put)
        _logins.value.filter { it.iconId == id }.forEach { saveLogin(it.copy(iconId = "")) }
        _envFiles.value.filter { it.iconId == id || id in it.appIcons.values }
            .forEach { saveEnv(it.copy(iconId = if (it.iconId == id) "" else it.iconId, appIcons = it.appIcons.filterValues { v -> v != id })) }
        _keystores.value.filter { it.iconId == id }.forEach { saveKeystore(it.copy(iconId = "")) }
        _projects.value.filter { it.iconId == id }.forEach { saveProject(it.copy(iconId = "")) }
        _apiKeys.value.filter { it.iconId == id }.forEach { saveApiKey(it.copy(iconId = "")) }
        _cards.value.filter { it.iconId == id }.forEach { saveCard(it.copy(iconId = "")) }
        _bankAccounts.value.filter { it.iconId == id }.forEach { saveBankAccount(it.copy(iconId = "")) }
        _upiApps.value.filter { it.iconId == id }.forEach { saveUpiApp(it.copy(iconId = "")) }
        _passcodes.value.filter { it.iconId == id }.forEach { savePasscode(it.copy(iconId = "")) }
        delete(id)
    }

    /** Deletes a project. What was linked to it stays in the vault, unlinked. */
    fun deleteProject(id: String) {
        val envs = _envFiles.value.filter { it.projectId == id }.map { it.copy(projectId = "") }
        val stores = _keystores.value.filter { it.projectId == id }.map { it.copy(projectId = "") }
        _apiKeys.value.filter { it.projectId == id }.forEach { saveApiKey(it.copy(projectId = "")) }
        if (envs.isNotEmpty()) {
            sealAll(TYPE_ENV, envs.map { it.id to json.encodeToString(it) })
            _envFiles.value = upsert(_envFiles.value, envs) { it.id }
        }
        if (stores.isNotEmpty()) {
            sealAll(TYPE_KEYSTORE, stores.map { it.id to json.encodeToString(it) })
            _keystores.value = upsert(_keystores.value, stores) { it.id }
        }
        delete(id)
    }

    /** Wipes the vault from this device. */
    fun destroy() {
        lock()
        files.delete(FILE)
        files.delete(ACCOUNT_FILE)
        files.delete(GITHUB_FILE)
        files.delete(VERCEL_FILE)
        files.delete(NEON_FILE)
        files.delete(SUPABASE_FILE)
        files.delete(CLOUDFLARE_FILE)
        files.delete(NETLIFY_FILE)
        files.delete(FIREBASE_FILE)
        files.delete(CODEC_FILE)
        file = null
    }

    /**
     * Device-only secrets kept next to the vault, sealed with the vault key so they can only be
     * read while it's unlocked (the account's sign-in tokens). Not part of backups or sync.
     */
    fun writeLocalSecret(name: String, text: String?) {
        if (text == null) { files.delete(name); return }
        val k = key ?: return
        files.write(name, b64(Crypto.seal(k, text.encodeToByteArray(), "akashic/local/$name".encodeToByteArray())))
    }

    /** A secret from [writeLocalSecret]; null when locked, missing, or sealed by another vault. */
    fun readLocalSecret(name: String): String? {
        val k = key ?: return null
        val sealed = files.read(name) ?: return null
        return runCatching { Crypto.open(k, unb64(sealed), "akashic/local/$name".encodeToByteArray()).decodeToString() }.getOrNull()
    }

    // ---- internals ----

    private fun put(changed: List<OtpEntry>) {
        sealAll(TYPE_OTP, changed.map { it.id to json.encodeToString(it) })
        _entries.value = upsert(_entries.value, changed) { it.id }
    }

    /** Keeps [p] in the vault as its one prefs item. False when there is no open vault to keep it in. */
    fun savePrefs(p: VaultPrefs): Boolean {
        if (file == null || key == null) return false
        if (p == _prefs.value) return true
        sealAll(TYPE_PREFS, listOf(PREFS_ID to json.encodeToString(p)))
        _prefs.value = p
        return true
    }

    /** Seals each (id, json) on its own and replaces those items in the file in one write. */
    private fun sealAll(type: String, plain: List<Pair<String, String>>) {
        val f = file ?: return
        val k = key ?: error("Vault is locked")
        val now = nowMillis()
        val sealed = plain.map { (id, text) -> SealedItem(id, type, b64(Crypto.seal(k, text.encodeToByteArray(), aad(id, type))), now) }
        val ids = plain.map { it.first }.toSet()
        save(f.copy(items = f.items.filterNot { it.id in ids } + sealed))
    }

    private fun <T> upsert(list: List<T>, changed: List<T>, id: (T) -> String): List<T> {
        val byId = changed.associateBy(id)
        return list.map { byId[id(it)] ?: it } + changed.filter { c -> list.none { id(it) == id(c) } }
    }

    private fun open(f: VaultFile, vaultKey: ByteArray): Boolean {
        val otp = mutableListOf<OtpEntry>()
        val logins = mutableListOf<LoginItem>()
        val envs = mutableListOf<EnvFile>()
        val keystores = mutableListOf<KeystoreItem>()
        val projects = mutableListOf<ProjectItem>()
        val apiKeys = mutableListOf<ApiKeyItem>()
        val cards = mutableListOf<CardItem>()
        val bankAccounts = mutableListOf<BankAccountItem>()
        val upiApps = mutableListOf<UpiAppItem>()
        val passcodes = mutableListOf<PasscodeItem>()
        val icons = mutableListOf<IconItem>()
        var prefs = VaultPrefs()
        try {
            for (item in f.items) {
                val text = Crypto.open(vaultKey, unb64(item.blob), aad(item.id, item.type)).decodeToString()
                when (item.type) {
                    TYPE_OTP -> otp += json.decodeFromString<OtpEntry>(text)
                    TYPE_LOGIN -> logins += json.decodeFromString<LoginItem>(text)
                    TYPE_ENV -> envs += json.decodeFromString<EnvFile>(text)
                    TYPE_KEYSTORE -> keystores += json.decodeFromString<KeystoreItem>(text)
                    TYPE_PROJECT -> projects += json.decodeFromString<ProjectItem>(text)
                    TYPE_APIKEY -> apiKeys += json.decodeFromString<ApiKeyItem>(text)
                    TYPE_CARD -> cards += json.decodeFromString<CardItem>(text)
                    TYPE_BANK -> bankAccounts += json.decodeFromString<BankAccountItem>(text)
                    TYPE_UPI -> upiApps += json.decodeFromString<UpiAppItem>(text)
                    TYPE_PASSCODE -> passcodes += json.decodeFromString<PasscodeItem>(text)
                    TYPE_ICON -> icons += json.decodeFromString<IconItem>(text)
                    TYPE_PREFS -> prefs = runCatching { json.decodeFromString<VaultPrefs>(text) }.getOrDefault(VaultPrefs())
                    // Types from a newer version stay in the file untouched.
                }
            }
        } catch (e: DecryptionFailed) {
            vaultKey.wipe()
            return false
        }
        key?.wipe()
        key = vaultKey
        onOpened?.invoke(vaultKey.copyOf())
        _entries.value = otp.sortedBy { it.createdAt }
        _logins.value = logins.sortedBy { it.createdAt }
        _envFiles.value = envs.sortedBy { it.createdAt }
        _keystores.value = keystores.sortedBy { it.createdAt }
        _projects.value = projects.sortedBy { it.createdAt }
        _apiKeys.value = apiKeys.sortedBy { it.createdAt }
        _cards.value = cards.sortedBy { it.createdAt }
        _bankAccounts.value = bankAccounts.sortedBy { it.createdAt }
        _upiApps.value = upiApps.sortedBy { it.createdAt }
        _passcodes.value = passcodes.sortedBy { it.createdAt }
        _icons.value = icons.sortedBy { it.createdAt }
        _prefs.value = prefs
        _unlocked.value = true
        return true
    }

    // ---- backup files ----
    // A backup is the encrypted vault file itself. It opens with the master password or the
    // recovery code the vault had when the backup was saved; nothing in it is readable without them.

    fun backup(): String? = file?.let { json.encodeToString(it) }

    /** Null when the text isn't an Akashic backup. */
    fun parseBackup(text: String): VaultFile? =
        runCatching { json.decodeFromString<VaultFile>(text) }.getOrNull()?.takeIf { it.format == 1 }

    /** Makes [backup] this device's vault. Only when there is no vault here yet. */
    suspend fun restore(backup: VaultFile, passwordOrCode: String): Boolean {
        if (file != null) return false
        val k = openBackup(backup, passwordOrCode) ?: return false
        // Every item must open before the backup replaces anything.
        if (!backup.items.all { runCatching { Crypto.open(k, unb64(it.blob), aad(it.id, it.type)) }.isSuccess }) { k.wipe(); return false }
        save(backup)
        return open(backup, k)
    }

    class MergeResult(val added: Int, val skipped: Int)

    /**
     * Adds another vault's items to this one, sealed with this vault's key. Skips what is already
     * here: the same item, the same 2FA account, the same login, the same project and environment,
     * the same keystore file, the same card number or the same bank account. Null if the password or code doesn't open the backup.
     */
    suspend fun merge(backup: VaultFile, passwordOrCode: String): MergeResult? {
        val current = file ?: return null
        val myKey = key ?: return null
        val theirKey = openBackup(backup, passwordOrCode) ?: return null
        val have = current.items.map { it.id }.toSet()
        val added = mutableListOf<SealedItem>()
        var skipped = 0
        try {
            withContext(Dispatchers.Default) {
                // Icons, then projects, first, so links from the other items can point at ones already here.
                val projectMap = mutableMapOf<String, String>()
                val iconMap = mutableMapOf<String, String>()
                fun icon(id: String) = iconMap[id] ?: id
                fun project(id: String) = projectMap[id] ?: id
                for (item in backup.items.sortedBy { when (it.type) { TYPE_ICON -> 0; TYPE_PROJECT -> 1; else -> 2 } }) {
                    if (item.id in have) { skipped++; continue }
                    val plain = Crypto.open(theirKey, unb64(item.blob), aad(item.id, item.type))
                    var text = plain.decodeToString()
                    plain.wipe()
                    val duplicate = when (item.type) {
                        TYPE_ICON -> {
                            val i = json.decodeFromString<IconItem>(text)
                            val mine = _icons.value.firstOrNull { it.png == i.png }
                            if (mine != null) iconMap[i.id] = mine.id
                            mine != null
                        }
                        TYPE_OTP -> {
                            val e = json.decodeFromString<OtpEntry>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(e)
                            _entries.value.any { it.sameAccountAs(e) }
                        }
                        TYPE_LOGIN -> {
                            val l = json.decodeFromString<LoginItem>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(l)
                            _logins.value.any { it.sameLoginAs(l) }
                        }
                        TYPE_APIKEY -> {
                            val a = json.decodeFromString<ApiKeyItem>(text).let { it.copy(iconId = icon(it.iconId), projectId = project(it.projectId)) }
                            text = json.encodeToString(a)
                            _apiKeys.value.any { it.key == a.key && it.secret == a.secret }
                        }
                        TYPE_ENV -> {
                            val e = json.decodeFromString<EnvFile>(text).let { it.copy(iconId = icon(it.iconId), appIcons = it.appIcons.mapValues { (_, v) -> icon(v) }, projectId = project(it.projectId)) }
                            text = json.encodeToString(e)
                            // The same name under another repo or project is a different set, so it's kept.
                            _envFiles.value.any {
                                it.kind == e.kind && it.service.equals(e.service, true) && it.project.equals(e.project, true) && it.environment.equals(e.environment, true) &&
                                    it.projectId == e.projectId && it.repo.equals(e.repo, true)
                            }
                        }
                        TYPE_PROJECT -> {
                            val p = json.decodeFromString<ProjectItem>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(p)
                            val mine = _projects.value.firstOrNull { it.name.equals(p.name, true) && it.repo.equals(p.repo, true) }
                            if (mine != null) projectMap[p.id] = mine.id
                            mine != null
                        }
                        TYPE_KEYSTORE -> {
                            val k = json.decodeFromString<KeystoreItem>(text).let { it.copy(iconId = icon(it.iconId), projectId = project(it.projectId)) }
                            text = json.encodeToString(k)
                            _keystores.value.any { it.file == k.file }
                        }
                        TYPE_CARD -> {
                            val c = json.decodeFromString<CardItem>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(c)
                            _cards.value.any { it.sameCardAs(c) }
                        }
                        TYPE_BANK -> {
                            val a = json.decodeFromString<BankAccountItem>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(a)
                            _bankAccounts.value.any { it.sameAccountAs(a) }
                        }
                        TYPE_UPI -> {
                            val a = json.decodeFromString<UpiAppItem>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(a)
                            _upiApps.value.any { it.sameAppAs(a) }
                        }
                        TYPE_PASSCODE -> {
                            val p = json.decodeFromString<PasscodeItem>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(p)
                            _passcodes.value.any { it.samePasscodeAs(p) }
                        }
                        else -> false
                    }
                    if (duplicate) skipped++
                    else added += SealedItem(item.id, item.type, b64(Crypto.seal(myKey, text.encodeToByteArray(), aad(item.id, item.type))), item.updatedAt)
                }
            }
        } catch (e: Exception) {
            // A damaged item: change nothing.
            return null
        } finally {
            theirKey.wipe()
        }
        if (added.isNotEmpty()) {
            val updated = current.copy(items = current.items + added)
            save(updated)
            open(updated, myKey.copyOf())
        }
        return MergeResult(added.size, skipped)
    }

    /** Tries the backup's password slot, then its recovery slot when the input looks like a recovery code. */
    private suspend fun openBackup(f: VaultFile, secret: String): ByteArray? = withContext(Dispatchers.Default) {
        unwrap(f.password, secret.encodeToByteArray())
            ?: if (RecoveryCode.looksValid(secret)) unwrap(f.recovery, RecoveryCode.normalize(secret).encodeToByteArray()) else null
    }

    // ---- sync ----
    // The cloud copy is this same encrypted file. Devices that share the vault key merge item by
    // item, the newer change winning; a device with a different vault adopts the cloud one once,
    // with that vault's master password.

    /** Whether [cloud] is this vault (same vault key), so the two can merge without a password. */
    fun sameVault(cloud: VaultFile): Boolean {
        val k = key ?: return false
        return runCatching { Crypto.open(k, unb64(cloud.check), AAD_CHECK).contentEquals(CHECK) }.getOrDefault(false)
    }

    /**
     * Merges the cloud copy of this vault into this device's: for each item the newer change wins,
     * and deletions win over older changes. Returns true when this device's vault changed.
     */
    fun mergeFromCloud(cloud: VaultFile): Boolean {
        val f = file ?: return false
        val k = key ?: return false
        if (!sameVault(cloud)) return false
        val merged = f.copy(items = mergeItems(f.items, cloud.items, f.removed + cloud.removed), removed = mergeRemoved(f.removed, cloud.removed))
        if (merged.items.toSet() == f.items.toSet() && merged.removed.toSet() == f.removed.toSet()) return false
        save(merged)
        return open(merged, k.copyOf())
    }

    /**
     * Makes the cloud vault this device's vault, keeping this device's items: they're sealed again
     * with the cloud vault's key. From then on the master password is the cloud vault's.
     */
    suspend fun adoptCloud(cloud: VaultFile, password: String): Boolean {
        val f = file ?: return false
        val myKey = key ?: return false
        val theirKey = openBackup(cloud, password) ?: return false
        val mine = try {
            withContext(Dispatchers.Default) {
                f.items.map { item ->
                    val plain = Crypto.open(myKey, unb64(item.blob), aad(item.id, item.type))
                    item.copy(blob = b64(Crypto.seal(theirKey, plain, aad(item.id, item.type)))).also { plain.wipe() }
                }
            }
        } catch (e: Exception) {
            theirKey.wipe(); return false
        }
        val adopted = cloud.copy(items = mergeItems(mine, cloud.items, f.removed + cloud.removed), removed = mergeRemoved(f.removed, cloud.removed))
        save(adopted)
        return open(adopted, theirKey)
    }

    private fun mergeItems(a: List<SealedItem>, b: List<SealedItem>, removed: List<Removed>): List<SealedItem> {
        val gone = removed.groupBy { it.id }.mapValues { (_, r) -> r.maxOf { it.at } }
        return (a + b).groupBy { it.id }.values
            .map { same -> same.maxBy { it.updatedAt } }
            .filter { item -> (gone[item.id] ?: Long.MIN_VALUE) < item.updatedAt }
    }

    private fun mergeRemoved(a: List<Removed>, b: List<Removed>): List<Removed> =
        (a + b).groupBy { it.id }.values.map { same -> same.maxBy { it.at } }

    private fun save(f: VaultFile) {
        files.write(FILE, json.encodeToString(f))
        file = f
        _changes.value++
    }

    private fun slot(secret: ByteArray, vaultKey: ByteArray): KeySlot {
        val kdf = KdfParams(b64(Crypto.randomBytes(16)), MEMORY_KIB, ITERATIONS, PARALLELISM)
        val wrapKey = derive(secret, kdf)
        val wrapped = Crypto.seal(wrapKey, vaultKey, AAD_SLOT)
        wrapKey.wipe(); secret.wipe()
        return KeySlot(kdf, b64(wrapped))
    }

    private fun unwrap(slot: KeySlot, secret: ByteArray): ByteArray? {
        val wrapKey = derive(secret, slot.kdf)
        secret.wipe()
        return try {
            Crypto.open(wrapKey, unb64(slot.wrappedKey), AAD_SLOT)
        } catch (e: DecryptionFailed) {
            null
        } finally {
            wrapKey.wipe()
        }
    }

    private fun derive(secret: ByteArray, kdf: KdfParams) =
        Crypto.argon2id(secret, unb64(kdf.salt), kdf.memoryKiB, kdf.iterations, kdf.parallelism)

    private fun CharArray.utf8(): ByteArray = concatToString().encodeToByteArray()

    private fun aad(id: String, type: String) = "akashic/item/$type/$id".encodeToByteArray()

    private fun newId(): String = Crypto.randomBytes(12).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    companion object {
        const val FILE = "vault.json"
        /** The signed-in account, sealed with the vault key (see writeLocalSecret). */
        const val ACCOUNT_FILE = "account.json"
        /** The GitHub sign-in (an OAuth token with the repo scope), sealed with the vault key. */
        const val GITHUB_FILE = "github.json"
        const val VERCEL_FILE = "vercel.json"
        const val NEON_FILE = "neon.json"
        const val SUPABASE_FILE = "supabase.json"
        const val CLOUDFLARE_FILE = "cloudflare.json"
        const val NETLIFY_FILE = "netlify.json"
        const val FIREBASE_FILE = "firebase-access.json"
        /** The Encode and decode page's history, sealed with the vault key: this device only, never in a backup or sync. */
        const val CODEC_FILE = "codec-history.json"
        const val TYPE_OTP = "otp"
        const val TYPE_LOGIN = "login"
        const val TYPE_ENV = "env"
        const val TYPE_KEYSTORE = "keystore"
        const val TYPE_PROJECT = "project"
        const val TYPE_APIKEY = "apikey"
        const val TYPE_CARD = "card"
        const val TYPE_BANK = "bank"
        const val TYPE_UPI = "upi"
        const val TYPE_PASSCODE = "passcode"
        const val TYPE_ICON = "icon"
        const val TYPE_PREFS = "prefs"
        /** The vault holds one prefs item, always under this id. */
        const val PREFS_ID = "prefs"
        // Argon2id cost. Stored with each slot, so it can be raised later without breaking old vaults.
        const val MEMORY_KIB = 64 * 1024
        const val ITERATIONS = 2
        const val PARALLELISM = 1
        private val AAD_SLOT = "akashic/slot/v1".encodeToByteArray()
        private val AAD_CHECK = "akashic/check/v1".encodeToByteArray()
        private val CHECK = "akashic-vault".encodeToByteArray()

        @OptIn(ExperimentalEncodingApi::class)
        internal fun b64(b: ByteArray) = Base64.Default.encode(b)

        @OptIn(ExperimentalEncodingApi::class)
        internal fun unb64(s: String) = Base64.Default.decode(s)
    }
}

/** 25 base32 characters (125 bits) shown as five groups: ABCDE-FGHIJ-KLMNO-PQRST-UVWXY. */
object RecoveryCode {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun generate(): String {
        val bytes = Crypto.randomBytes(25)
        val chars = bytes.map { ALPHABET[(it.toInt() and 0xFF) % 32] } // 256 % 32 == 0, so no bias
        return chars.chunked(5).joinToString("-") { it.joinToString("") }
    }

    /** Ignores case, spaces and dashes, and reads 0 as O and 1 as I, which people mix up. */
    fun normalize(input: String): String =
        input.uppercase().filter { it.isLetterOrDigit() }.map {
            when (it) { '0' -> 'O'; '1' -> 'I'; '8' -> 'B'; else -> it }
        }.joinToString("")

    fun looksValid(input: String) = normalize(input).let { n -> n.length == 25 && n.all { it in ALPHABET } }
}
