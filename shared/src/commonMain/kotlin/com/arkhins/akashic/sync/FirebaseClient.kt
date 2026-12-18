package com.arkhins.akashic.sync

import com.arkhins.akashic.dev.FirebaseConfig
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.Vault
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class FirebaseException(val status: Int, message: String) : Exception(message)

/** A Firebase project and where its parts live. Blank when it has none. */
data class FbProject(
    val id: String, val number: String, val name: String,
    val bucket: String, val hosting: String, val database: String, val location: String,
)

enum class FbPlatform(val label: String, val environment: String) {
    ANDROID("Android app", "android"), IOS("iOS app", "ios"), WEB("Web app", "web"),
}

/** One app of a project: its ID, name and package (Android), bundle (iOS) or nothing (web). */
data class FbApp(val id: String, val name: String, val platform: FbPlatform, val namespace: String)

/** A Firestore database or Storage bucket, with when its rules were last published (RFC 3339, may be blank). */
data class FbRulesTarget(val name: String, val updated: String)

/** What a project's published rules show it has. */
data class FbRules(val firestore: List<FbRulesTarget>, val storage: List<FbRulesTarget>)

/**
 * Reads the Rules API's releases: "…/releases/cloud.firestore" is the (default) database,
 * "cloud.firestore/{id}" a named one, "firebase.storage/{bucket}" a bucket. Test releases are left out.
 */
internal fun rulesOf(releases: List<JsonObject>): FbRules {
    val fs = mutableListOf<FbRulesTarget>()
    val st = mutableListOf<FbRulesTarget>()
    for (r in releases) {
        val name = ((r["name"] as? JsonPrimitive)?.contentOrNull ?: continue).substringAfter("/releases/", "")
        val at = (r["updateTime"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        when {
            name == "cloud.firestore" -> fs += FbRulesTarget("(default)", at)
            name.startsWith("cloud.firestore/") -> fs += FbRulesTarget(name.removePrefix("cloud.firestore/"), at)
            name.startsWith("firebase.storage/") -> st += FbRulesTarget(name.removePrefix("firebase.storage/"), at)
        }
    }
    return FbRules(fs.distinctBy { it.name }.sortedBy { if (it.name == "(default)") "" else it.name }, st.distinctBy { it.name }.sortedBy { it.name })
}

/** A signing certificate an Android app is registered with. */
data class FbSha(val hash: String, val type: String)

/** An app's config as firebaseConfig values, and for Android and iOS the file itself. */
data class FbConfig(val entries: List<EnvEntry>, val fileName: String, val file: String)

/**
 * Firebase, read through the Firebase Management API with a Google access token that may only
 * read (firebase.readonly). Lists the projects, their apps and each app's config.
 */
class FirebaseClient(private val http: Http) {
    companion object {
        const val API = "https://firebase.googleapis.com/v1beta1"
        const val SCOPE = "https://www.googleapis.com/auth/firebase.readonly"
        const val CONSOLE = "https://console.firebase.google.com"
        const val RULES_API = "https://firebaserules.googleapis.com/v1"
        /** Lets Google say which account a token is for. */
        const val EMAIL_SCOPE = "https://www.googleapis.com/auth/userinfo.email"
    }

    /** The Google account a token is for, when Google says. */
    suspend fun email(token: String): String =
        runCatching { get(token, "", "https://oauth2.googleapis.com/tokeninfo?access_token=$token").str("email") }.getOrNull().orEmpty()

    private val json = Json { ignoreUnknownKeys = true }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.obj(k: String) = this[k] as? JsonObject
    private fun JsonObject.list(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    private suspend fun get(token: String, path: String, base: String = API): JsonObject {
        val r = http.request("GET", base + path, null, mapOf("Authorization" to "Bearer $token", "Accept" to "application/json"), "application/json")
        val body = runCatching { json.parseToJsonElement(r.body).jsonObject }.getOrNull()
        if (r.status !in 200..299) {
            val said = body?.obj("error")?.str("message")
            throw FirebaseException(r.status, when (r.status) {
                401 -> "Google needs you to sign in again."
                403 -> said ?: "Google didn't allow reading Firebase with this account."
                else -> said ?: "Firebase answered ${r.status}."
            })
        }
        return body ?: JsonObject(emptyMap())
    }

    /** Every page of a list, following nextPageToken. */
    private suspend fun pages(token: String, path: String, field: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        var next: String? = null
        do {
            val sep = if ('?' in path) '&' else '?'
            val o = get(token, path + "${sep}pageSize=100" + (next?.let { "&pageToken=$it" } ?: ""))
            out += o.list(field)
            next = o.str("nextPageToken")
        } while (next != null && out.size < 2000)
        return out
    }

    suspend fun projects(token: String): List<FbProject> =
        pages(token, "/projects", "results").mapNotNull { p ->
            val id = p.str("projectId") ?: return@mapNotNull null
            val r = p.obj("resources")
            FbProject(
                id, p.str("projectNumber").orEmpty(), p.str("displayName") ?: id,
                r?.str("storageBucket").orEmpty(), r?.str("hostingSite").orEmpty(),
                r?.str("realtimeDatabaseInstance").orEmpty(), r?.str("locationId").orEmpty(),
            )
        }.sortedBy { it.name.lowercase() }

    /** The project's Android, iOS and web apps, in that order. Removed apps are left out. */
    suspend fun apps(token: String, project: String): List<FbApp> =
        pages(token, "/projects/$project:searchApps", "apps").mapNotNull { a ->
            if (a.str("state") == "DELETED") return@mapNotNull null
            val platform = when (a.str("platform")) {
                "ANDROID" -> FbPlatform.ANDROID
                "IOS" -> FbPlatform.IOS
                "WEB" -> FbPlatform.WEB
                else -> return@mapNotNull null
            }
            val id = a.str("appId") ?: return@mapNotNull null
            FbApp(id, a.str("displayName").orEmpty(), platform, a.str("namespace").orEmpty())
        }.sortedWith(compareBy({ it.platform.ordinal }, { it.name.lowercase() }))

    @OptIn(ExperimentalEncodingApi::class)
    suspend fun config(token: String, app: FbApp): FbConfig = when (app.platform) {
        FbPlatform.WEB -> {
            val o = get(token, "/projects/-/webApps/${app.id}/config")
            val keys = listOf("apiKey", "authDomain", "databaseURL", "projectId", "storageBucket", "messagingSenderId", "appId", "measurementId")
            FbConfig(keys.mapNotNull { k -> o.str(k)?.let { EnvEntry(k, it) } }, "", "")
        }
        else -> {
            val kind = if (app.platform == FbPlatform.ANDROID) "androidApps" else "iosApps"
            val o = get(token, "/projects/-/$kind/${app.id}/config")
            val file = o.str("configFileContents")?.let { runCatching { Base64.decode(it).decodeToString() }.getOrNull() }.orEmpty()
            val entries = when {
                file.isBlank() -> emptyList()
                app.platform == FbPlatform.ANDROID -> FirebaseConfig.parseGoogleServices(file)
                else -> FirebaseConfig.parseInfoPlist(file)
            }
            FbConfig(entries, o.str("configFilename") ?: if (app.platform == FbPlatform.ANDROID) "google-services.json" else "GoogleService-Info.plist", file)
        }
    }

    /**
     * The Firestore databases and Storage buckets a project has, found by their published security
     * rules: the Firestore API itself has no read-only scope, the Rules API reads with firebase.readonly.
     */
    suspend fun rules(token: String, project: String): FbRules {
        val releases = mutableListOf<JsonObject>()
        var next: String? = null
        do {
            val o = get(token, "/projects/$project/releases?pageSize=100" + (next?.let { "&pageToken=$it" } ?: ""), RULES_API)
            releases += o.list("releases")
            next = o.str("nextPageToken")
        } while (next != null && releases.size < 500)
        return rulesOf(releases)
    }

    suspend fun shas(token: String, appId: String): List<FbSha> =
        get(token, "/projects/-/androidApps/$appId/sha").list("certificates").mapNotNull { c ->
            val hash = c.str("shaHash") ?: return@mapNotNull null
            FbSha(hash.chunked(2).joinToString(":").uppercase(), if (c.str("certType") == "SHA_256") "SHA-256" else "SHA-1")
        }
}

/**
 * Google closed its screen at once because no Google Cloud project lists this copy of the app: its
 * package with the SHA-1 of the key it's signed with. Each build (alpha, beta, release) is its own app.
 */
class GoogleAppUnknown(val pkg: String, val sha1: String) : Exception("Google doesn't know this copy of Akashic yet.")

/**
 * Firebase through Google: the app asks Google for a read-only Firebase token when it needs one,
 * so nothing secret is kept. The vault only remembers which Google accounts were connected, by
 * email; several can be, and the pages read with one at a time.
 */
class FirebaseAccount(vault: Vault, http: Http?, private val access: (suspend (scopes: List<String>, ask: Boolean, account: String?) -> String?)?) :
    KeyAccount(vault, Vault.FIREBASE_FILE, http != null && access != null) {
    val client: FirebaseClient? = if (http != null && access != null) FirebaseClient(http) else null

    /** The Google account in use, by email; null for one connected before accounts were told apart. */
    private fun who(): String? = token()?.substringAfter(MARK, "")?.takeIf { it.isNotBlank() }

    private fun scopesFor(who: String?) = if (who == null) listOf(FirebaseClient.SCOPE) else listOf(FirebaseClient.SCOPE, FirebaseClient.EMAIL_SCOPE)

    /** A fresh token for the account in use, quietly if Google already said yes; with Google's screen when [ask]. */
    suspend fun accessToken(ask: Boolean = false): String? {
        val a = access ?: return null
        val who = who()
        return a(scopesFor(who), false, who) ?: if (ask) a(scopesFor(who), true, who) else null
    }

    /** Connects a Google account; with [another], the person picks which of the device's accounts first. */
    suspend fun connect(another: Boolean = false): SignInResult {
        val c = client ?: return SignInResult.Failed("Firebase isn't available here.")
        val a = access ?: return SignInResult.Failed("Firebase isn't available here.")
        val scopes = listOf(FirebaseClient.SCOPE, FirebaseClient.EMAIL_SCOPE)
        val token = try { a(scopes, false, if (another) "" else null) ?: a(scopes, true, if (another) "" else null) } catch (e: GoogleAppUnknown) { throw e } catch (e: Exception) {
            return SignInResult.Failed(e.message ?: "Google sign-in didn't finish.")
        } ?: return SignInResult.Failed("Google sign-in was closed.")
        val projects = try { c.projects(token) } catch (e: FirebaseException) { return SignInResult.Failed(e.message ?: "") }
        val email = c.email(token)
        val count = "${projects.size} project${if (projects.size == 1) "" else "s"}"
        val name = email.ifBlank { if (projects.size == 1) projects[0].name else count }
        // Only which account it was is kept: Google gives a new token each time.
        keep(if (email.isNotBlank()) MARK + email else "google", name.ifBlank { "Google" }, "", count)
        return SignInResult.Done(name)
    }

    companion object { private const val MARK = "google:" }
}
