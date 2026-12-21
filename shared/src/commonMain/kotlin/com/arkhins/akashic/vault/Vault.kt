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

/**
 * The name of an app of a project, for the labels of the configs that belong to it ("" when its project has
 * one app, or none is known). The open vault sets it; anything can read it without the vault at hand.
 */
object AppNames {
    var of: (projectId: String, appId: String) -> String = { _, _ -> "" }
}

/** The app of its project this config belongs to, by name: "" when it has none or the project has only one. */
fun EnvFile.appName(): String = if (app.isBlank() || projectId.isBlank()) "" else AppNames.of(projectId, app)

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
    /** What was deleted in the last [Vault.BIN_DAYS] days, on this device only: it isn't in backups or in the cloud copy. */
    val bin: List<Binned> = emptyList(),
)

/**
 * A deleted item, kept for a while so it can come back. [kept] is for a person in the tree whose details were
 * cleared while they stayed in it as "?": putting it back fills that same person in again.
 */
@Serializable
data class Binned(val item: SealedItem, val at: Long, val kept: Boolean = false)

/** One row of the bin, opened for showing. */
class BinEntry(val id: String, val type: String, val title: String, val detail: String, val at: Long)

/** What a delete just moved to the bin, so the app can offer to undo it. */
class BinEvent(val ids: List<String>, val at: Long)

/** A copy of the whole vault as it was at [at], kept on this device. [blobs] are its big items, stored once however many points hold them. */
@Serializable
data class PointInfo(val name: String, val at: Long, val why: String, val items: Int, val sig: String, val blobs: List<String> = emptyList())

/** What going back to a restore point would do: [back] items return, [changed] go back to how they were, [away] made since go to the bin. */
class PointDiff(val back: Int, val changed: Int, val away: Int) {
    val nothing: Boolean get() = back + changed + away == 0
}

class PointFailed(message: String) : Exception(message)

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

    init {
        // Labels of configs name their app; the names come from this vault's projects as they are now.
        AppNames.of = { projectId, appId ->
            _projects.value.firstOrNull { it.id == projectId }?.takeIf { it.apps.size > 1 }?.apps?.firstOrNull { it.id == appId }?.name.orEmpty()
        }
    }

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

    private val _idDocs = MutableStateFlow<List<IdDocItem>>(emptyList())
    val idDocs: StateFlow<List<IdDocItem>> = _idDocs.asStateFlow()

    private val _vehicles = MutableStateFlow<List<VehicleItem>>(emptyList())
    val vehicles: StateFlow<List<VehicleItem>> = _vehicles.asStateFlow()
    private val _contacts = MutableStateFlow<List<ContactItem>>(emptyList())
    val contacts: StateFlow<List<ContactItem>> = _contacts.asStateFlow()
    private val _contactLabels = MutableStateFlow<List<ContactLabel>>(emptyList())
    val contactLabels: StateFlow<List<ContactLabel>> = _contactLabels.asStateFlow()
    private val _family = MutableStateFlow<List<FamilyPerson>>(emptyList())
    /** The people in Yggdrasil, the family tree. */
    val family: StateFlow<List<FamilyPerson>> = _family.asStateFlow()

    private val _icons = MutableStateFlow<List<IconItem>>(emptyList())
    val icons: StateFlow<List<IconItem>> = _icons.asStateFlow()

    private val _prefs = MutableStateFlow(VaultPrefs())
    /** Choices that travel with the vault: the checkup findings set aside as fine. */
    val prefs: StateFlow<VaultPrefs> = _prefs.asStateFlow()

    private val _changes = MutableStateFlow(0L)
    /** Goes up each time the vault file is written, so sync knows there's something to send. */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private val _binSize = MutableStateFlow(file?.bin?.size ?: 0)
    /** How many deleted items are waiting in the bin. */
    val binSize: StateFlow<Int> = _binSize.asStateFlow()

    private val _binned = MutableStateFlow<BinEvent?>(null)
    /** The last delete that put something in the bin. */
    val binned: StateFlow<BinEvent?> = _binned.asStateFlow()

    private val _pointCount = MutableStateFlow(0)
    /** How many restore points there are; counted when the vault opens. */
    val pointCount: StateFlow<Int> = _pointCount.asStateFlow()

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    /** Called with a copy of the key each time the vault opens. Only debug builds set it. */
    var onOpened: ((ByteArray) -> Unit)? = null

    val exists: Boolean get() = file != null
    /** Everything open right now, each thing once: the number Home and You say. Zero while locked. */
    fun savedCount(): Int = _entries.value.size + _logins.value.size + _envFiles.value.size + _keystores.value.size + _apiKeys.value.size +
        _projects.value.size + _cards.value.size + _bankAccounts.value.size + _upiApps.value.size + _passcodes.value.size +
        _idDocs.value.size + _vehicles.value.size + _contacts.value.size + _family.value.size

    /** Saved things, not counting the custom icons stored beside them. */
    val itemCount: Int get() = file?.items?.count { it.type != TYPE_ICON && it.type != TYPE_PREFS } ?: 0

    /**
     * What the lock screen says while the vault is shut: the same kinds of things [savedCount] counts once it
     * opens, so the two numbers agree. Contact labels and types from a newer version aren't counted.
     */
    val shownCount: Int get() = file?.items?.count { it.type in COUNTED_TYPES } ?: 0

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

    /** True if [password] is this vault's master password. Opens nothing: for confirming it's you. */
    suspend fun checkPassword(password: CharArray): Boolean {
        val f = file ?: return false
        val key = withContext(Dispatchers.Default) { unwrap(f.password, password.utf8()) } ?: return false
        key.wipe()
        return true
    }

    /** True if [vaultKey] (from a fingerprint) opens this vault. Opens nothing. */
    fun checkKey(vaultKey: ByteArray): Boolean {
        val f = file ?: return false
        val ok = runCatching { Crypto.open(vaultKey, unb64(f.check), AAD_CHECK).contentEquals(CHECK) }.getOrDefault(false)
        vaultKey.wipe()
        return ok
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
        _idDocs.value = emptyList()
        _vehicles.value = emptyList()
        _contacts.value = emptyList()
        _contactLabels.value = emptyList()
        _family.value = emptyList()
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

    /** Deletes any item, whatever its type. It waits in the bin for [BIN_DAYS] days. [quiet]: not something to offer an undo for. */
    fun delete(id: String, quiet: Boolean = false) = deleteAll(listOf(id), quiet)

    /** Deletes every item in [ids] in one write: a whole section emptied at once. */
    fun deleteAll(ids: Collection<String>, quiet: Boolean = false) {
        var f = file ?: return
        val gone = ids.toSet()
        if (gone.isEmpty()) return
        if (f.items.count { it.id in gone && counted(it.type) } >= MANY) { keepPoint("Before deleting many", force = true); f = file ?: return }
        // A blank "?" in the tree is nothing to keep.
        val blank = _family.value.filter { it.id in gone && FamilyEdits.bare(it) }.map { it.id }.toSet()
        _entries.value = _entries.value.filterNot { it.id in gone }
        _logins.value = _logins.value.filterNot { it.id in gone }
        _envFiles.value = _envFiles.value.filterNot { it.id in gone }
        _keystores.value = _keystores.value.filterNot { it.id in gone }
        _projects.value = _projects.value.filterNot { it.id in gone }
        _apiKeys.value = _apiKeys.value.filterNot { it.id in gone }
        _cards.value = _cards.value.filterNot { it.id in gone }
        _bankAccounts.value = _bankAccounts.value.filterNot { it.id in gone }
        _upiApps.value = _upiApps.value.filterNot { it.id in gone }
        _passcodes.value = _passcodes.value.filterNot { it.id in gone }
        _idDocs.value = _idDocs.value.filterNot { it.id in gone }
        _vehicles.value = _vehicles.value.filterNot { it.id in gone }
        _contacts.value = _contacts.value.filterNot { it.id in gone }
        _contactLabels.value = _contactLabels.value.filterNot { it.id in gone }
        _family.value = _family.value.filterNot { it.id in gone }
        _icons.value = _icons.value.filterNot { it.id in gone }
        val now = nowMillis()
        val toBin = f.items.filter { it.id in gone && goesToBin(it.type) && it.id !in blank }
        val binIds = toBin.map { it.id }.toSet()
        // A person whose details were already waiting in the bin, now gone as a "?" too: the details stay, as a plain deleted item.
        val bin = f.bin.filterNot { it.item.id in binIds }.map { if (it.kept && it.item.id in gone) it.copy(kept = false) else it } + toBin.map { Binned(it, now) }
        save(f.copy(items = f.items.filterNot { it.id in gone }, removed = f.removed.filterNot { it.id in gone } + gone.map { Removed(it, now) }, bin = bin))
        if (!quiet && toBin.isNotEmpty()) {
            // Deletes one after another (a list emptied row by row) are one thing to undo.
            val last = _binned.value
            _binned.value = BinEvent(if (last != null && now - last.at < 1500) (last.ids + binIds).distinct() else binIds.toList(), now)
        }
    }

    // ---- the bin ----

    /** What's in the bin, newest first. Opens each item for its name, so not something to call on every frame. */
    fun binEntries(): List<BinEntry> {
        val f = file ?: return emptyList()
        val k = key ?: return emptyList()
        return f.bin.sortedByDescending { it.at }.mapNotNull { b ->
            runCatching {
                val o = json.parseToJsonElement(Crypto.open(k, unb64(b.item.blob), aad(b.item.id, b.item.type)).decodeToString()) as kotlinx.serialization.json.JsonObject
                fun t(vararg names: String): String = names.firstNotNullOfOrNull { n -> (o[n] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() } } ?: ""
                val (title, detail) = when (b.item.type) {
                    TYPE_OTP -> t("issuer", "account") to t("account")
                    TYPE_LOGIN -> t("name", "url", "username") to t("username")
                    TYPE_ENV -> t("project", "environment") to t("environment")
                    TYPE_KEYSTORE -> t("name", "fileName") to t("fileName")
                    TYPE_PROJECT -> t("name", "repo") to t("repo")
                    TYPE_APIKEY -> t("name", "service") to t("service")
                    TYPE_CARD -> t("name", "bank") to t("holder")
                    TYPE_BANK -> t("name", "bank") to t("holder")
                    TYPE_UPI -> t("app", "name") to t("holder")
                    TYPE_PASSCODE -> t("app", "account") to t("account")
                    TYPE_IDDOC -> t("label", "kind") to t("name")
                    TYPE_VEHICLE -> listOf(t("maker"), t("model")).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { t("number") } to t("number")
                    TYPE_CONTACT -> listOf(t("first"), t("middle"), t("last")).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { t("nickname", "company") } to t("company")
                    TYPE_FAMILY -> t("name") to ""
                    else -> "" to ""
                }
                BinEntry(b.item.id, b.item.type, title, if (detail == title) "" else detail, b.at)
            }.getOrNull()
        }
    }

    /** Puts [ids] back from the bin as they were. Returns how many came back. */
    fun restoreFromBin(ids: Collection<String>): Int {
        val f = file ?: return 0
        val k = key ?: return 0
        val want = ids.toSet()
        val back = f.bin.filter { b -> b.item.id in want && runCatching { Crypto.open(k, unb64(b.item.blob), aad(b.item.id, b.item.type)) }.isSuccess }
        if (back.isEmpty()) return 0
        // Later than the delete, so a sync keeps it.
        val now = maxOf(nowMillis(), (f.removed.filter { it.id in want }.maxOfOrNull { it.at } ?: 0L) + 1)
        val backIds = back.map { it.item.id }.toSet()
        // A person still in the tree as "?" takes their details back and keeps the place and the links they have now.
        val live = _family.value.associateBy { it.id }
        val filled = back.filter { it.item.type == TYPE_FAMILY && it.item.id in live }.mapNotNull { b ->
            runCatching {
                val was = json.decodeFromString<FamilyPerson>(Crypto.open(k, unb64(b.item.blob), aad(b.item.id, b.item.type)).decodeToString())
                val isNow = live.getValue(b.item.id)
                was.copy(parents = isNow.parents, spouses = isNow.spouses, birthOrder = isNow.birthOrder, wedOrder = isNow.wedOrder, me = isNow.me, updatedAt = now)
            }.getOrNull()
        }
        val filledIds = filled.map { it.id }.toSet()
        val plain = back.filter { it.item.id !in filledIds }.map { it.item.copy(updatedAt = now) }
        val plainIds = plain.map { it.id }.toSet()
        val updated = f.copy(items = f.items.filterNot { it.id in plainIds } + plain, bin = f.bin.filterNot { it.item.id in backIds })
        save(updated)
        if (!open(updated, k.copyOf())) return 0
        if (filled.isNotEmpty()) {
            sealAll(TYPE_FAMILY, filled.map { it.id to json.encodeToString(it) })
            _family.value = upsert(_family.value, filled) { it.id }
        }
        // Someone back in the tree may point at people who left it meanwhile.
        if (back.any { it.item.type == TYPE_FAMILY }) runCatching { setFamily(FamilyEdits.tidy(_family.value, null, ::newId, nowMillis())) }
        return back.size
    }

    /** Deletes [ids] from the bin for good. */
    fun deleteFromBin(ids: Collection<String>) {
        val f = file ?: return
        val gone = ids.toSet()
        if (f.bin.none { it.item.id in gone }) return
        save(f.copy(bin = f.bin.filterNot { it.item.id in gone }), quiet = true)
    }

    fun emptyBin() {
        val f = file ?: return
        if (f.bin.isNotEmpty()) save(f.copy(bin = emptyList()), quiet = true)
    }

    /** Drops what has waited in the bin longer than [BIN_DAYS]. */
    fun sweepBin() {
        val f = file ?: return
        val from = nowMillis() - BIN_DAYS * DAY
        if (f.bin.any { it.at < from }) save(f.copy(bin = f.bin.filter { it.at >= from }), quiet = true)
    }

    /** Whether a deleted item of this type waits in the bin: pictures, labels and settings don't. */
    private fun goesToBin(type: String) = type != TYPE_ICON && type != TYPE_PREFS && type != TYPE_CONTACT_LABEL

    /** Whether an item of this type counts as one of the user's items. */
    private fun counted(type: String) = type != TYPE_ICON && type != TYPE_PREFS

    // ---- restore points ----
    // A restore point is the encrypted vault file as it was, kept next to the vault. Going back to one is done
    // with ordinary changes (items put back, newer ones deleted), so it syncs like any other change.

    /** The restore points on this device, newest first. */
    fun points(): List<PointInfo> =
        files.read(POINTS_FILE)?.let { runCatching { json.decodeFromString<List<PointInfo>>(it) }.getOrNull() }.orEmpty().sortedByDescending { it.at }

    private fun sig(f: VaultFile): String =
        Sha1.hex(f.items.sortedBy { it.id }.joinToString("|") { it.id + ":" + it.updatedAt + ":" + it.blob.length + it.blob.takeLast(8) }.encodeToByteArray())

    /**
     * Keeps the vault as it is now as a restore point named [why]. Skipped when nothing changed since the
     * last one, or, unless [force], when the last one is younger than [gap]. True when one was made.
     */
    fun keepPoint(why: String, force: Boolean = false, gap: Long = 0): Boolean {
        val f = file ?: return false
        if (f.items.none { counted(it.type) }) return false
        return runCatching {
            val list = points()
            val s = sig(f)
            val last = list.firstOrNull()
            if (last?.sig == s) return false
            val now = nowMillis()
            if (!force && last != null && now - last.at in 0 until gap) return false
            val known = list.flatMap { it.blobs }.toSet()
            val blobs = mutableListOf<String>()
            val slim = f.items.map { item ->
                if (item.blob.length < BIG || !item.id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) item else {
                    val name = "point-blob-${item.id}-${item.updatedAt}-${item.blob.hashCode().toUInt().toString(16)}.txt"
                    if (name !in known && name !in blobs) files.write(name, item.blob)
                    blobs += name
                    item.copy(blob = "@$name")
                }
            }
            var name = "point-$now.json"
            var n = 1
            while (list.any { it.name == name }) name = "point-$now-${n++}.json"
            files.write(name, json.encodeToString(f.copy(items = slim, bin = emptyList())))
            val all = listOf(PointInfo(name, now, why, f.items.count { counted(it.type) }, s, blobs.distinct())) + list
            val keep = all.take(MAX_POINTS)
            files.write(POINTS_FILE, json.encodeToString(keep))
            val still = keep.flatMap { it.blobs }.toSet()
            all.drop(MAX_POINTS).forEach { old -> files.delete(old.name); old.blobs.filter { it !in still }.forEach { files.delete(it) } }
            _pointCount.value = keep.size
            true
        }.getOrDefault(false)
    }

    private fun readPoint(name: String): VaultFile? {
        val f = files.read(name)?.let { runCatching { json.decodeFromString<VaultFile>(it) }.getOrNull() } ?: return null
        return f.copy(items = f.items.map { item -> if (item.blob.startsWith("@")) item.copy(blob = files.read(item.blob.drop(1)) ?: return null) else item })
    }

    /** What going back to the point [name] would change; null when it can't be read. */
    fun comparePoint(name: String): PointDiff? {
        val f = file ?: return null
        val p = readPoint(name) ?: return null
        val have = f.items.associateBy { it.id }
        val then = p.items.filter { counted(it.type) }
        val thenIds = p.items.map { it.id }.toSet()
        return PointDiff(
            back = then.count { it.id !in have },
            changed = then.count { have[it.id]?.let { h -> h.blob != it.blob } == true },
            away = f.items.count { counted(it.type) && it.id !in thenIds },
        )
    }

    /**
     * Makes the vault what it was at the point [name]: what was deleted since comes back, what was changed goes
     * back, and what was added since goes to the bin. The vault as it is now is kept as a point first.
     */
    fun goBackTo(name: String): PointDiff {
        val k = key ?: throw PointFailed("The vault is locked.")
        if (file == null) throw PointFailed("There is no vault here.")
        val p = readPoint(name) ?: throw PointFailed("That restore point can't be read any more. Nothing was changed.")
        if (!sameVault(p)) throw PointFailed("That restore point is from before this vault took the cloud vault's key, so it can't be opened. Nothing was changed.")
        if (!p.items.all { runCatching { Crypto.open(k, unb64(it.blob), aad(it.id, it.type)) }.isSuccess }) throw PointFailed("Part of that restore point doesn't open. Nothing was changed.")
        val diff = comparePoint(name) ?: throw PointFailed("That restore point can't be read any more. Nothing was changed.")
        keepPoint("Before going back", force = true)
        val f = file ?: throw PointFailed("There is no vault here.")
        val thenIds = p.items.map { it.id }.toSet()
        // Later than any delete of what comes back, so a sync keeps it.
        val now = maxOf(nowMillis(), (f.removed.filter { it.id in thenIds }.maxOfOrNull { it.at } ?: 0L) + 1)
        val have = f.items.associateBy { it.id }
        val put = p.items.filter { have[it.id]?.blob != it.blob }.map { it.copy(updatedAt = now) }
        val putIds = put.map { it.id }.toSet()
        val away = f.items.filter { it.id !in thenIds }
        val awayIds = away.map { it.id }.toSet()
        val updated = f.copy(
            items = f.items.filter { it.id in thenIds && it.id !in putIds } + put,
            removed = f.removed.filterNot { it.id in awayIds } + away.map { Removed(it.id, now) },
            bin = f.bin.filterNot { it.item.id in awayIds || (!it.kept && it.item.id in thenIds) } + away.filter { goesToBin(it.type) }.map { Binned(it, now) },
        )
        save(updated)
        if (!open(updated, k.copyOf())) throw PointFailed("The vault didn't open after going back.")
        return diff
    }

    private fun clearPoints() {
        points().forEach { p -> files.delete(p.name); p.blobs.forEach { files.delete(it) } }
        files.delete(POINTS_FILE)
        _pointCount.value = 0
    }

    // ---- logins ----

    /** Adds or replaces a login. A blank id means new. */
    fun saveLogin(login: LoginItem): LoginItem {
        val now = nowMillis()
        val old = if (login.id.isBlank()) null else _logins.value.firstOrNull { it.id == login.id }
        // A password that is replaced is kept with the login, newest first, so the one before is never lost.
        val history = if (old != null && old.password.isNotEmpty() && old.password != login.password)
            (listOf(OldPassword(old.password, now)) + login.history).distinctBy { it.value }.filter { it.value != login.password }.take(LoginItem.HISTORY)
        else login.history
        val l = (if (login.id.isBlank()) login.copy(id = newId(), createdAt = now, updatedAt = now) else login.copy(updatedAt = now)).copy(history = history)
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
            if (fresh.size >= MANY) keepPoint("Before an import", force = true)
            sealAll(TYPE_LOGIN, fresh.map { it.id to json.encodeToString(it) })
            _logins.value = _logins.value + fresh
        }
        return fresh to (items.size - fresh.size)
    }

    /** What an import did: logins added, logins whose password it changed, and how many were already the same. */
    class LoginImportResult(val added: List<LoginItem>, val updated: List<LoginItem>, val same: Int)

    /**
     * Brings in exported logins (a Chrome or Bitwarden CSV), again and again: one already here is skipped; one
     * whose site and username are here with another password changes that login's password (the old one kept
     * in its history); the rest are added. A password the login had before is never put back: the export is
     * older than the change made here.
     */
    fun importLogins(items: List<LoginItem>): LoginImportResult {
        val now = nowMillis()
        // The export's own repeats: the last line for a site and username wins.
        val incoming = items.filter { it.password.isNotEmpty() || it.username.isNotEmpty() }
            .associateBy { it.host().ifEmpty { "name:" + it.name.lowercase() } to it.username }.values
        val added = ArrayList<LoginItem>()
        val updated = LinkedHashMap<String, LoginItem>()
        var same = 0
        for (n in incoming) {
            val current = _logins.value.map { updated[it.id] ?: it }
            if (current.any { it.sameLoginAs(n) }) { same++; continue }
            val match = if (n.host().isEmpty() || n.password.isEmpty()) null
                else current.filter { it.host() == n.host() && it.username == n.username }.maxByOrNull { it.updatedAt }
            when {
                match == null -> added += n.copy(id = newId(), createdAt = now, updatedAt = now)
                match.history.any { it.value == n.password } -> same++
                else -> {
                    val history = (listOf(OldPassword(match.password, now)) + match.history)
                        .filter { it.value.isNotEmpty() && it.value != n.password }.distinctBy { it.value }.take(LoginItem.HISTORY)
                    updated[match.id] = match.copy(password = n.password, history = history, updatedAt = now)
                }
            }
        }
        val changed = added + updated.values
        if (changed.isNotEmpty()) {
            if (changed.size >= MANY) keepPoint("Before an import", force = true)
            sealAll(TYPE_LOGIN, changed.map { it.id to json.encodeToString(it) })
            _logins.value = upsert(_logins.value, changed) { it.id }
        }
        return LoginImportResult(added, updated.values.toList(), same)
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

    // ---- personal IDs and vehicles ----

    /** Adds or replaces a personal document. A blank id means new. */
    fun saveIdDoc(d: IdDocItem): IdDocItem {
        val now = nowMillis()
        val item = if (d.id.isBlank()) d.copy(id = newId(), createdAt = now, updatedAt = now) else d.copy(updatedAt = now)
        sealAll(TYPE_IDDOC, listOf(item.id to json.encodeToString(item)))
        _idDocs.value = upsert(_idDocs.value, listOf(item)) { it.id }
        return item
    }

    /** Adds or replaces a vehicle. A blank id means new. */
    fun saveVehicle(v: VehicleItem): VehicleItem {
        val now = nowMillis()
        val item = if (v.id.isBlank()) v.copy(id = newId(), createdAt = now, updatedAt = now) else v.copy(updatedAt = now)
        sealAll(TYPE_VEHICLE, listOf(item.id to json.encodeToString(item)))
        _vehicles.value = upsert(_vehicles.value, listOf(item)) { it.id }
        return item
    }

    // ---- contacts ----

    /** Adds or replaces a contact. A blank id means new. */
    fun saveContact(c: ContactItem): ContactItem {
        val now = nowMillis()
        val item = if (c.id.isBlank()) c.copy(id = newId(), createdAt = now, updatedAt = now) else c.copy(updatedAt = now)
        sealAll(TYPE_CONTACT, listOf(item.id to json.encodeToString(item)))
        _contacts.value = upsert(_contacts.value, listOf(item)) { it.id }
        return item
    }

    /** Google Contacts sync's writes, in one go: kept as given, times and all. New ones get an id. */
    fun putContacts(list: List<ContactItem>): List<ContactItem> {
        if (file == null || key == null || list.isEmpty()) return list
        val items = list.map { if (it.id.isBlank()) it.copy(id = newId()) else it }
        sealAll(TYPE_CONTACT, items.map { it.id to json.encodeToString(it) })
        _contacts.value = upsert(_contacts.value, items) { it.id }
        return items
    }

    /**
     * Brings in [people] from the phone or a vCard in one write: the new ones are added, the ones already here are
     * filled in where they're missing something (when [fill]). Returns how many were added and how many filled in.
     */
    fun importContacts(people: List<ContactItem>, fill: Boolean): Pair<Int, Int> {
        if (file == null || key == null) return 0 to 0
        val before = _contacts.value.associateBy { it.id }
        val now = nowMillis()
        val (all, added, _) = Contacts.merge(_contacts.value, people, fill, ::newId, now)
        val changed = all.filter { before[it.id] != it }
        val filled = changed.count { it.id in before }
        if (changed.isNotEmpty()) {
            sealAll(TYPE_CONTACT, changed.map { it.id to json.encodeToString(it) })
            _contacts.value = all
        }
        return added to filled
    }

    /** Adds or replaces a label kept on its own (its colour and icon). A blank id means new. */
    fun saveContactLabel(l: ContactLabel): ContactLabel {
        val now = nowMillis()
        val item = if (l.id.isBlank()) l.copy(id = newId(), createdAt = now, updatedAt = now) else l.copy(updatedAt = now)
        sealAll(TYPE_CONTACT_LABEL, listOf(item.id to json.encodeToString(item)))
        _contactLabels.value = upsert(_contactLabels.value, listOf(item)) { it.id }
        return item
    }

    /** Saves [new] in place of [old]; a new name is carried to every contact under the old one. */
    fun renameContactLabel(old: ContactLabel, new: ContactLabel) {
        val saved = saveContactLabel(new)
        if (old.name.isBlank() || old.name.equals(saved.name, false)) return
        val now = nowMillis()
        val moved = _contacts.value.filter { c -> c.labels.any { it.equals(old.name, true) } }
            .map { c -> c.copy(labels = c.labels.map { if (it.equals(old.name, true)) saved.name else it }.distinctBy { it.lowercase() }, updatedAt = now) }
        if (moved.isNotEmpty()) {
            sealAll(TYPE_CONTACT, moved.map { it.id to json.encodeToString(it) })
            _contacts.value = upsert(_contacts.value, moved) { it.id }
        }
    }

    /** Takes a label away: its people stay, without it. */
    fun deleteContactLabel(l: ContactLabel) {
        val now = nowMillis()
        val freed = _contacts.value.filter { c -> c.labels.any { it.equals(l.name, true) } }
            .map { c -> c.copy(labels = c.labels.filterNot { it.equals(l.name, true) }, updatedAt = now) }
        if (freed.isNotEmpty()) {
            sealAll(TYPE_CONTACT, freed.map { it.id to json.encodeToString(it) })
            _contacts.value = upsert(_contacts.value, freed) { it.id }
        }
        if (l.id.isNotBlank()) delete(l.id)
    }

    // ---- family tree ----

    /** Adds or replaces people in the tree in one write; a blank id means new. Returns them as saved. */
    fun saveFamily(people: List<FamilyPerson>): List<FamilyPerson> {
        if (people.isEmpty()) return emptyList()
        val now = nowMillis()
        val items = people.map { p -> if (p.id.isBlank()) p.copy(id = newId(), createdAt = now, updatedAt = now) else p.copy(updatedAt = now) }
        // Only one person is you.
        val others = if (items.any { it.me }) _family.value.filter { it.me && items.none { i -> i.id == it.id } }.map { it.copy(me = false, updatedAt = now) } else emptyList()
        val all = items + others
        sealAll(TYPE_FAMILY, all.map { it.id to json.encodeToString(it) })
        _family.value = upsert(_family.value, all) { it.id }
        return items
    }

    fun saveFamilyPerson(p: FamilyPerson): FamilyPerson = saveFamily(listOf(p)).first()

    /**
     * The whole tree as it should be now, as [FamilyEdits] worked it out: whoever changed is written, whoever
     * is no longer in it is taken out. Nobody else is touched, so their times stay as they were.
     */
    fun setFamily(people: List<FamilyPerson>) {
        if (file == null) return
        val now = nowMillis()
        val before = _family.value.associateBy { it.id }
        val next = people.filter { it.id.isNotBlank() }.distinctBy { it.id }
        val changed = next.filter { p -> before[p.id]?.copy(updatedAt = p.updatedAt) != p }
            .map { it.copy(createdAt = if (it.createdAt > 0) it.createdAt else now, updatedAt = now) }
        val gone = before.keys - next.map { it.id }.toSet()
        if (changed.isNotEmpty()) {
            fun filled(p: FamilyPerson?) = p != null && (p.name.isNotBlank() || p.photos.isNotEmpty())
            // Someone who stays in the tree as "?" with their details cleared: what they were waits in the bin.
            val cleared = changed.filter { !filled(it) && filled(before[it.id]) }.map { it.id }.toSet()
            val was = file?.items?.filter { it.id in cleared }.orEmpty()
            val refilled = changed.filter { filled(it) }.map { it.id }.toSet()
            sealAll(TYPE_FAMILY, changed.map { it.id to json.encodeToString(it) })
            _family.value = upsert(_family.value, changed) { it.id }
            val f = file
            if (f != null && (was.isNotEmpty() || f.bin.any { it.kept && it.item.id in refilled })) {
                val wasIds = was.map { it.id }.toSet()
                save(f.copy(bin = f.bin.filterNot { it.item.id in wasIds || (it.kept && it.item.id in refilled) } + was.map { Binned(it, now, kept = true) }), quiet = true)
            }
        }
        if (gone.isNotEmpty()) deleteAll(gone, quiet = true)
    }

    /** A new id for a person about to be saved, so others can point to them in the same write. */
    fun newFamilyId(): String = newId()

    /** Takes [id] out of the tree, and out of everyone's parents and spouses, in one write. */
    fun deleteFamilyPerson(id: String) {
        val now = nowMillis()
        val freed = _family.value.filter { id in it.parents || id in it.spouses }
            .map { it.copy(parents = it.parents - id, spouses = it.spouses - id, updatedAt = now) }
        if (freed.isNotEmpty()) {
            sealAll(TYPE_FAMILY, freed.map { it.id to json.encodeToString(it) })
            _family.value = upsert(_family.value, freed) { it.id }
        }
        delete(id)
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
            _upiApps.value.count { it.iconId == id } + _passcodes.value.count { it.iconId == id } + _vehicles.value.count { it.iconId == id }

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
        _vehicles.value.filter { it.iconId == id }.forEach { saveVehicle(it.copy(iconId = "")) }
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
        files.delete(AWS_FILE)
        files.delete(FIREBASE_FILE)
        files.delete(GOOGLE_CONTACTS_FILE)
        files.delete(CODEC_FILE)
        clearPoints()
        file = null
        _binSize.value = 0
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
        save(f.copy(items = f.items.filterNot { it.id in ids } + sealed, bin = if (f.bin.any { !it.kept && it.item.id in ids }) f.bin.filterNot { !it.kept && it.item.id in ids } else f.bin))
    }

    private fun <T> upsert(list: List<T>, changed: List<T>, id: (T) -> String): List<T> {
        val byId = changed.associateBy(id)
        return list.map { byId[id(it)] ?: it } + changed.filter { c -> list.none { id(it) == id(c) } }
    }

    /** A restore point once a day, when something changed. For the app to call when it opens the vault. */
    fun dailyPoint() {
        if (key == null) return
        _pointCount.value = points().size
        keepPoint("Daily", gap = 20 * HOUR)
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
        val idDocs = mutableListOf<IdDocItem>()
        val vehicles = mutableListOf<VehicleItem>()
        val contacts = mutableListOf<ContactItem>()
        val contactLabels = mutableListOf<ContactLabel>()
        val family = mutableListOf<FamilyPerson>()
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
                    TYPE_IDDOC -> idDocs += json.decodeFromString<IdDocItem>(text)
                    TYPE_VEHICLE -> vehicles += json.decodeFromString<VehicleItem>(text)
                    TYPE_CONTACT -> contacts += json.decodeFromString<ContactItem>(text)
                    TYPE_CONTACT_LABEL -> contactLabels += json.decodeFromString<ContactLabel>(text)
                    TYPE_FAMILY -> family += json.decodeFromString<FamilyPerson>(text)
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
        _idDocs.value = idDocs.sortedBy { it.createdAt }
        _vehicles.value = vehicles.sortedBy { it.createdAt }
        _contacts.value = contacts.sortedBy { it.createdAt }
        _contactLabels.value = contactLabels.sortedBy { it.createdAt }
        _family.value = family.sortedBy { it.createdAt }
        _icons.value = icons.sortedBy { it.createdAt }
        _prefs.value = prefs
        _unlocked.value = true
        return true
    }

    // ---- backup files ----
    // A backup is the encrypted vault file itself. It opens with the master password or the
    // recovery code the vault had when the backup was saved; nothing in it is readable without them.

    fun backup(): String? = file?.let { json.encodeToString(it.copy(bin = emptyList())) }

    /** The vault file as the cloud keeps it: without the bin, which stays on this device. Null when there's no vault. */
    fun snapshot(): VaultFile? = file?.copy(bin = emptyList())

    /** Null when the text isn't an Akashic backup. */
    fun parseBackup(text: String): VaultFile? =
        runCatching { json.decodeFromString<VaultFile>(text) }.getOrNull()?.takeIf { it.format == 1 }

    /** Makes [backup] this device's vault. Only when there is no vault here yet. */
    suspend fun restore(backup: VaultFile, passwordOrCode: String): Boolean {
        if (file != null) return false
        val k = openBackup(backup, passwordOrCode) ?: return false
        // Every item must open before the backup replaces anything.
        if (!backup.items.all { runCatching { Crypto.open(k, unb64(it.blob), aad(it.id, it.type)) }.isSuccess }) { k.wipe(); return false }
        save(backup.copy(bin = emptyList()))
        return open(backup.copy(bin = emptyList()), k)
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
                        TYPE_IDDOC -> {
                            val d = json.decodeFromString<IdDocItem>(text)
                            _idDocs.value.any { it.sameDocAs(d) }
                        }
                        TYPE_VEHICLE -> {
                            val v = json.decodeFromString<VehicleItem>(text).let { it.copy(iconId = icon(it.iconId)) }
                            text = json.encodeToString(v)
                            _vehicles.value.any { it.sameVehicleAs(v) }
                        }
                        TYPE_CONTACT -> {
                            val c = json.decodeFromString<ContactItem>(text)
                            _contacts.value.any { it.sameAs(c) }
                        }
                        TYPE_CONTACT_LABEL -> {
                            val l = json.decodeFromString<ContactLabel>(text)
                            _contactLabels.value.any { it.name.equals(l.name, true) }
                        }
                        // The same person from a backup of this vault keeps their id.
                        TYPE_FAMILY -> _family.value.any { it.id == item.id }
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
            keepPoint("Before an import", force = true)
            val updated = (file ?: current).copy(items = current.items + added)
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
        val stay = merged.items.map { it.id }.toSet()
        val blank = _family.value.filter { FamilyEdits.bare(it) }.map { it.id }.toSet()
        val lost = f.items.filter { it.id !in stay && goesToBin(it.type) && it.id !in blank }
        // Something another device deleted or changed: the vault as it was here is kept first.
        if (lost.isNotEmpty() || f.items.any { mine -> merged.items.any { it.id == mine.id && it.blob != mine.blob } }) keepPoint("Before a sync", gap = 6 * HOUR)
        val now = nowMillis()
        val lostIds = lost.map { it.id }.toSet()
        val withBin = merged.copy(bin = (file ?: f).bin.filterNot { it.item.id in lostIds || (!it.kept && it.item.id in stay) } + lost.map { Binned(it, now) })
        save(withBin)
        return open(withBin, k.copyOf())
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
        val bin = f.bin.mapNotNull { b ->
            runCatching {
                val plain = Crypto.open(myKey, unb64(b.item.blob), aad(b.item.id, b.item.type))
                b.copy(item = b.item.copy(blob = b64(Crypto.seal(theirKey, plain, aad(b.item.id, b.item.type))))).also { plain.wipe() }
            }.getOrNull()
        }
        val adopted = cloud.copy(items = mergeItems(mine, cloud.items, f.removed + cloud.removed), removed = mergeRemoved(f.removed, cloud.removed), bin = bin)
        save(adopted)
        // Restore points were sealed with the key this vault had; they can't be opened with the new one.
        clearPoints()
        return open(adopted, theirKey)
    }

    private fun mergeItems(a: List<SealedItem>, b: List<SealedItem>, removed: List<Removed>): List<SealedItem> {
        val gone = removed.groupBy { it.id }.mapValues { (_, r) -> r.maxOf { it.at } }
        return (a + b).groupBy { it.id }.values
            // Two changes made at the same moment: the same one wins on every device, so they settle.
            .map { same -> same.maxWith(compareBy<SealedItem> { it.updatedAt }.thenBy { it.blob }) }
            .filter { item -> (gone[item.id] ?: Long.MIN_VALUE) < item.updatedAt }
    }

    private fun mergeRemoved(a: List<Removed>, b: List<Removed>): List<Removed> =
        (a + b).groupBy { it.id }.values.map { same -> same.maxBy { it.at } }

    /** [quiet]: only the bin changed, which is this device's alone, so there is nothing to sync. */
    private fun save(f: VaultFile, quiet: Boolean = false) {
        files.write(FILE, json.encodeToString(f))
        file = f
        _binSize.value = f.bin.size
        if (!quiet) _changes.value++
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
        const val AWS_FILE = "aws.json"
        const val FIREBASE_FILE = "firebase-access.json"
        /** The Google Contacts link: whose account, where the last sync got to. This device only. */
        const val GOOGLE_CONTACTS_FILE = "google-contacts.json"
        /** The Encode and decode page's history, sealed with the vault key: this device only, never in a backup or sync. */
        const val CODEC_FILE = "codec-history.json"
        /** The list of restore points; the points themselves are point-<time>.json and point-blob-<id>-<time>.txt. */
        const val POINTS_FILE = "points.json"
        /** Days a deleted item waits in the bin. */
        const val BIN_DAYS = 30
        /** Restore points kept; the oldest go first. */
        const val MAX_POINTS = 12
        /** From this many items, an import or a delete keeps a restore point first. */
        const val MANY = 5
        /** Items sealed larger than this (photos, files) are stored once for all the points that hold them. */
        const val BIG = 16 * 1024
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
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
        const val TYPE_IDDOC = "iddoc"
        const val TYPE_VEHICLE = "vehicle"
        const val TYPE_CONTACT = "contact"
        const val TYPE_CONTACT_LABEL = "contactlabel"
        const val TYPE_FAMILY = "family"
        const val TYPE_ICON = "icon"
        const val TYPE_PREFS = "prefs"

        /** The kinds of things the vault's count is made of, one list for the lock screen and Home. */
        val COUNTED_TYPES = setOf(TYPE_OTP, TYPE_LOGIN, TYPE_ENV, TYPE_KEYSTORE, TYPE_APIKEY, TYPE_PROJECT, TYPE_CARD, TYPE_BANK,
            TYPE_UPI, TYPE_PASSCODE, TYPE_IDDOC, TYPE_VEHICLE, TYPE_CONTACT, TYPE_FAMILY)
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
