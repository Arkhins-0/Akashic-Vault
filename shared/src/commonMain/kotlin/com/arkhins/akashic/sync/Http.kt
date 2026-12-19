package com.arkhins.akashic.sync

/** A reply: the HTTP status, the body as text, and the reply's headers with their names in lower case. */
class HttpResponse(val status: Int, val body: String, val headers: Map<String, String> = emptyMap())

/** A reply as bytes: a file part, or the error text as bytes when [status] isn't 2xx. */
class BytesReply(val status: Int, val bytes: ByteArray) {
    val text: String get() = bytes.decodeToString()
}

/** Just enough HTTP for Firebase's and GitHub's REST endpoints. Throws on a network failure. */
interface Http {
    suspend fun post(url: String, body: String, contentType: String = "application/json", headers: Map<String, String> = emptyMap()): HttpResponse

    /**
     * Any request: GET, PUT, PATCH, POST or DELETE, with an optional [body]. [headers] win over
     * the defaults. Implementations that only know [post] handle POST and refuse the rest.
     */
    suspend fun request(
        method: String,
        url: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
        contentType: String = "application/json",
    ): HttpResponse =
        if (method == "POST") post(url, body ?: "", contentType, headers)
        else throw UnsupportedOperationException("$method isn't supported here")

    /**
     * A small public file over HTTPS, such as a website's icon. Nothing goes with the request: no
     * sign-in, no cookie, no name of this app. Null when it isn't there, is over [max] bytes, or can't be fetched here.
     */
    suspend fun bytes(url: String, max: Int = 400_000): ByteArray? = null

    /** A POST of raw bytes ([body], or nothing), answered with raw bytes: parts of a big file. HTTPS only. */
    suspend fun exchange(url: String, body: ByteArray?, headers: Map<String, String> = emptyMap()): BytesReply =
        throw UnsupportedOperationException("Files can't be sent from here")

    /** Any request with raw bytes both ways ([body] null: none): GET, PUT, POST or DELETE of a file part. HTTPS only. */
    suspend fun fetch(method: String, url: String, body: ByteArray?, headers: Map<String, String> = emptyMap()): BytesReply =
        if (method == "POST") exchange(url, body, headers) else throw UnsupportedOperationException("Files can't be sent from here")
}

/**
 * The Firebase project this build talks to, and the API key of this app in it.
 * [headers] go with every request: on Android, the package and signing certificate the key may
 * be restricted to.
 */
class FirebaseApp(val projectId: String, val apiKey: String, val headers: Map<String, String> = emptyMap()) {
    companion object {
        /** The OAuth client Google sign-in asks for ID tokens with; null when Google sign-in isn't on. */
        val googleClientId: String? get() = FirebaseBuildConfig.googleClientId

        /** The Android app with [packageName], signed by the certificate with [certSha1] (hex, no colons). */
        fun android(packageName: String, certSha1: String?): FirebaseApp? {
            val project = FirebaseBuildConfig.projectId ?: return null
            val (key, _) = FirebaseBuildConfig.androidApps[packageName] ?: return null
            val headers = buildMap {
                put("X-Android-Package", packageName)
                if (certSha1 != null) put("X-Android-Cert", certSha1.uppercase())
            }
            return FirebaseApp(project, key, headers)
        }

        /** The Windows app: the web app's key, or the release Android app's when there's no web app. */
        fun desktop(): FirebaseApp? {
            val project = FirebaseBuildConfig.projectId ?: return null
            val key = FirebaseBuildConfig.webApiKey ?: FirebaseBuildConfig.androidApps["com.arkhins.akashic"]?.first ?: return null
            return FirebaseApp(project, key)
        }
    }
}
