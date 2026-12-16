package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** A signed-in account. Kept sealed with the vault key, never in plain files. */
@Serializable
data class Session(
    val uid: String,
    val email: String,
    val idToken: String,
    val refreshToken: String,
    /** When [idToken] stops working, in millis. */
    val expiresAt: Long,
    val emailVerified: Boolean = false,
    /** The name the sign-in carries (Google gives it); blank for an email and password account. */
    val name: String = "",
)

/** Why a sign-in step failed, in words for the screen. */
enum class AuthError(val text: String) {
    EMAIL_TAKEN("There's already an account with this email. Sign in instead."),
    WRONG_LOGIN("Wrong email or password."),
    DISABLED("This account has been turned off."),
    TOO_MANY("Too many tries. Wait a few minutes, then try again."),
    WEAK_PASSWORD("Use a longer password."),
    BAD_EMAIL("That email address doesn't look right."),
    NOT_ENABLED("Email sign-in isn't turned on in the Firebase project yet. In the Firebase console, open Authentication and turn on Email/Password."),
    GOOGLE_NOT_ENABLED("Google sign-in isn't turned on in the Firebase project. In the Firebase console, open Authentication and turn on Google."),
    GOOGLE_FAILED("Google sign-in didn't work. Try again, or use your email and password."),
    SIGNED_OUT("You were signed out. Sign in again."),
    SIGN_IN_AGAIN("For safety, sign in again first."),
    BAD_SETUP("This build's Firebase settings don't match the project."),
    NETWORK("Couldn't reach Firebase."),
    OTHER("Firebase refused the request."),
}

/**
 * A failed sign-in step. [detail] is the real reason when there is one: why the request got no
 * answer, or what Firebase answered. [text] is what the app shows.
 */
class AuthException(val error: AuthError, val code: String = error.name, val detail: String? = null) : Exception("$code: ${error.text}") {
    val text: String get() = when (error) {
        AuthError.NETWORK -> detail ?: error.text
        AuthError.OTHER -> detail ?: "${error.text} Firebase said $code."
        else -> error.text
    }
}

/**
 * Firebase Authentication over its REST API, the same on Android and Windows: email and
 * password accounts, the verification email, the password reset email, and keeping the
 * short-lived ID token fresh. The emails are Firebase's own, sent from the project.
 */
class AuthClient(private val app: FirebaseApp, private val http: Http, private val now: () -> Long = ::nowMillis) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun signUp(email: String, password: String): Session {
        val r = call("accounts:signUp", buildJsonObject { put("email", email.trim()); put("password", password); put("returnSecureToken", true) })
        return session(r, verified = false)
    }

    suspend fun signIn(email: String, password: String): Session {
        val r = call("accounts:signInWithPassword", buildJsonObject { put("email", email.trim()); put("password", password); put("returnSecureToken", true) })
        val s = session(r, verified = false)
        return s.copy(emailVerified = lookup(s.idToken))
    }

    /** Signs in (or makes the account on first use) with a Google ID token. Google has already checked the email. */
    suspend fun signInWithGoogle(googleIdToken: String): Session {
        val r = call("accounts:signInWithIdp", buildJsonObject {
            put("postBody", "id_token=" + urlEncode(googleIdToken) + "&providerId=google.com")
            put("requestUri", "https://akashic.arkhins.com/")
            put("returnSecureToken", true)
            put("returnIdpCredential", true)
        })
        return session(r, verified = true)
    }

    /** Sends the "verify your email" message to the signed-in account's address. */
    suspend fun sendVerification(idToken: String) {
        call("accounts:sendOobCode", buildJsonObject { put("requestType", "VERIFY_EMAIL"); put("idToken", idToken) })
    }

    /** Sends a password reset link. */
    suspend fun sendPasswordReset(email: String) {
        call("accounts:sendOobCode", buildJsonObject { put("requestType", "PASSWORD_RESET"); put("email", email.trim()) })
    }

    /** Whether the account's email has been verified. */
    suspend fun lookup(idToken: String): Boolean {
        val r = call("accounts:lookup", buildJsonObject { put("idToken", idToken) })
        val user = runCatching { r["users"]!!.jsonArray.first().jsonObject }.getOrNull() ?: throw AuthException(AuthError.SIGNED_OUT, "USER_NOT_FOUND")
        return (user["emailVerified"] as? JsonPrimitive)?.booleanOrNull ?: false
    }

    /** A new ID token from the refresh token. The new token carries the current verified state. */
    suspend fun refresh(s: Session): Session {
        val body = "grant_type=refresh_token&refresh_token=" + urlEncode(s.refreshToken)
        val r = send("https://securetoken.googleapis.com/v1/token?key=${app.apiKey}", body, "application/x-www-form-urlencoded")
        return s.copy(
            idToken = r.str("id_token") ?: throw AuthException(AuthError.OTHER, "NO_TOKEN"),
            refreshToken = r.str("refresh_token") ?: s.refreshToken,
            expiresAt = now() + ((r.str("expires_in")?.toLongOrNull() ?: 3600) - 60) * 1000,
        )
    }

    /** Changes the account password; Firebase asks for a recent sign-in. */
    suspend fun changePassword(s: Session, newPassword: String): Session {
        val r = call("accounts:update", buildJsonObject { put("idToken", s.idToken); put("password", newPassword); put("returnSecureToken", true) })
        return session(r, verified = s.emailVerified).copy(email = s.email, uid = s.uid)
    }

    suspend fun deleteAccount(idToken: String) {
        call("accounts:delete", buildJsonObject { put("idToken", idToken) })
    }

    // ---- plumbing ----

    private fun session(r: JsonObject, verified: Boolean) = Session(
        uid = r.str("localId") ?: "",
        email = r.str("email") ?: "",
        idToken = r.str("idToken") ?: throw AuthException(AuthError.OTHER, "NO_TOKEN"),
        refreshToken = r.str("refreshToken") ?: "",
        expiresAt = now() + ((r.str("expiresIn")?.toLongOrNull() ?: 3600) - 60) * 1000,
        emailVerified = verified,
        name = r.str("displayName") ?: "",
    )

    private suspend fun call(method: String, body: JsonObject): JsonObject =
        send("https://identitytoolkit.googleapis.com/v1/$method?key=${app.apiKey}", body.toString(), "application/json")

    private suspend fun send(url: String, body: String, type: String): JsonObject {
        val res = try {
            http.post(url, body, type, app.headers + ("X-Firebase-Locale" to "en"))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AuthException(AuthError.NETWORK, "NETWORK", requestFailed("Firebase", e))
        }
        val obj = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        if (res.status in 200..299) return obj
        val message = (obj["error"] as? JsonObject)?.let { it["message"] as? JsonPrimitive }?.contentOrNull ?: "HTTP_${res.status}"
        val code = message.substringBefore(" ").substringBefore(":").trim()
        throw AuthException(errorFor(code, message), code, httpFail("Firebase", res.status, message))
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    companion object {
        fun errorFor(code: String, message: String = code): AuthError = when {
            code == "EMAIL_EXISTS" -> AuthError.EMAIL_TAKEN
            code in setOf("EMAIL_NOT_FOUND", "INVALID_PASSWORD", "INVALID_LOGIN_CREDENTIALS") -> AuthError.WRONG_LOGIN
            code == "USER_DISABLED" -> AuthError.DISABLED
            code == "TOO_MANY_ATTEMPTS_TRY_LATER" -> AuthError.TOO_MANY
            code == "WEAK_PASSWORD" -> AuthError.WEAK_PASSWORD
            code in setOf("INVALID_EMAIL", "MISSING_EMAIL") -> AuthError.BAD_EMAIL
            // CONFIGURATION_NOT_FOUND: Authentication was never started in the console.
            code == "OPERATION_NOT_ALLOWED" && message.contains("google", ignoreCase = true) -> AuthError.GOOGLE_NOT_ENABLED
            code in setOf("OPERATION_NOT_ALLOWED", "PASSWORD_LOGIN_DISABLED", "ADMIN_ONLY_OPERATION", "CONFIGURATION_NOT_FOUND") -> AuthError.NOT_ENABLED
            code in setOf("INVALID_IDP_RESPONSE", "FEDERATED_USER_ID_ALREADY_LINKED") -> AuthError.GOOGLE_FAILED
            code in setOf("TOKEN_EXPIRED", "INVALID_ID_TOKEN", "USER_NOT_FOUND", "INVALID_REFRESH_TOKEN") -> AuthError.SIGNED_OUT
            code == "CREDENTIAL_TOO_OLD_LOGIN_AGAIN" -> AuthError.SIGN_IN_AGAIN
            code.startsWith("API_KEY") || message.contains("API key not valid") || code == "PERMISSION_DENIED" -> AuthError.BAD_SETUP
            else -> AuthError.OTHER
        }

        private fun urlEncode(s: String) = buildString {
            s.encodeToByteArray().forEach { b ->
                val c = b.toInt().toChar()
                if (c.isLetterOrDigit() && c.code < 128 || c in "-_.~") append(c) else append('%').append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
            }
        }
    }
}
