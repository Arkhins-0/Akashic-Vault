package com.arkhins.akashic.sync

import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Where new zips go, and how to reach each store: [kind] is a [StoreKind] id, null until one is picked.
 * [google] is the Google account whose Drive is used; [s3] the user's own bucket and its key.
 */
@Serializable
data class ZipStorageSettings(val kind: String? = null, val google: String = "", val s3: S3Place = S3Place())

/**
 * The stores zips of source code can go to: the user's own Google Drive (its hidden app folder) or
 * S3-compatible bucket first, the Akashic cloud last. What is picked, and the bucket's key, are kept
 * sealed on this device only.
 */
class ZipStorage(
    private val vault: Vault,
    private val http: Http?,
    private val account: Account,
    private val googleAccess: (suspend (List<String>, Boolean, String?) -> String?)?,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val _state = MutableStateFlow(ZipStorageSettings())
    val state: StateFlow<ZipStorageSettings> = _state.asStateFlow()
    private var loaded = false

    /** Reads what was picked, once the vault is open. */
    fun load(): ZipStorageSettings {
        if (!loaded && vault.unlocked.value) {
            loaded = true
            _state.value = vault.readLocalSecret(FILE)?.let { runCatching { json.decodeFromString(ZipStorageSettings.serializer(), it) }.getOrNull() } ?: ZipStorageSettings()
        }
        return _state.value
    }

    /** The vault locked: forget what was read. */
    fun forget() { loaded = false; _state.value = ZipStorageSettings() }

    private fun save(s: ZipStorageSettings) {
        _state.value = s
        vault.writeLocalSecret(FILE, json.encodeToString(ZipStorageSettings.serializer(), s))
    }

    /** Whether [kind] can be used from this device at all. */
    fun offered(kind: StoreKind): Boolean = when (kind) {
        StoreKind.DRIVE -> http != null && googleAccess != null
        StoreKind.S3 -> http != null
        StoreKind.AKASHIC -> http != null && CloudSync.SERVER.isNotBlank()
    }

    /** Whether [kind] is set up enough to put a zip there now. */
    fun ready(kind: StoreKind): Boolean = offered(kind) && when (kind) {
        StoreKind.DRIVE -> load().google.isNotBlank()
        StoreKind.S3 -> load().s3.ready
        StoreKind.AKASHIC -> account.verifiedUid() != null
    }

    fun pick(kind: StoreKind) = save(load().copy(kind = kind.id))

    /** Asks Google for the hidden app folder of a Drive the person picks, and uses it from now on. */
    suspend fun connectDrive() {
        val access = googleAccess ?: throw CloudException("Google Drive works from the Android app for now.")
        val token = access(SCOPES, true, "") ?: throw CloudException("Google Drive wasn't allowed.")
        val email = runCatching {
            val res = http!!.request("GET", "https://oauth2.googleapis.com/tokeninfo?access_token=$token")
            (json.parseToJsonElement(res.body).jsonObject["email"] as? JsonPrimitive)?.contentOrNull
        }.getOrNull().orEmpty()
        if (email.isBlank()) throw CloudException("Google didn't say which account that was. Try again.")
        save(load().copy(kind = StoreKind.DRIVE.id, google = email))
    }

    /** Checks the bucket with a small write, read and delete, then uses it from now on. */
    suspend fun connectS3(place: S3Place) {
        val h = http ?: throw CloudException("This build can't reach the internet.")
        val p = place.copy(endpoint = S3Place.host(place.endpoint), bucket = place.bucket.trim(), keyId = place.keyId.trim(), secret = place.secret.trim(), region = place.region.trim().ifBlank { "auto" })
        if (!p.ready) throw CloudException("Fill in the endpoint, bucket and both parts of the key.")
        S3Store(h, p).check()
        save(load().copy(kind = StoreKind.S3.id, s3 = p))
    }

    fun forgetDrive() = save(load().let { it.copy(google = "", kind = if (it.kind == StoreKind.DRIVE.id) null else it.kind) })
    fun forgetS3() = save(load().let { it.copy(s3 = S3Place(), kind = if (it.kind == StoreKind.S3.id) null else it.kind) })

    /** The store a zip with [id] lives in, ready to use. */
    suspend fun storeOf(id: String): PartStore {
        val h = http ?: throw CloudException("This build can't reach the internet.")
        val s = load()
        return when (StoreKind.of(id)) {
            StoreKind.DRIVE -> {
                val access = googleAccess ?: throw CloudException("This zip is in Google Drive, which only the Android app reaches for now.")
                DriveStore(h) {
                    access(SCOPES, false, s.google.ifBlank { "" }) ?: access(SCOPES, true, s.google.ifBlank { "" })
                        ?: throw CloudException("Google Drive wasn't allowed.")
                }
            }
            StoreKind.S3 -> if (s.s3.ready) S3Store(h, s.s3) else throw CloudException("Set up your bucket on this device first: it holds this zip.")
            StoreKind.AKASHIC -> if (CloudSync.SERVER.isNotBlank()) AkashicStore(CloudSync.SERVER, h, account) else throw CloudException("This build has no Akashic cloud.")
        }
    }

    companion object {
        const val FILE = "zip-storage.json"
        val SCOPES = listOf(DriveStore.SCOPE, "https://www.googleapis.com/auth/userinfo.email")
    }
}
