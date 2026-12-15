package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry

/**
 * Reads whatever was pasted into a set: KEY=value lines, or a whole file the service hands out
 * (google-services.json, the firebaseConfig snippet, a service account key, a base64 blob).
 * Each entry comes back marked secret or plain, so a file pasted in the wrong box still lands right.
 */
object Pasted {
    class Result(
        val entries: List<EnvEntry>,
        /** Lines that weren't KEY=value. */
        val skipped: List<Int> = emptyList(),
        /** A google-services.json that was read: kept whole beside its values. */
        val source: String? = null,
    )

    /** Everything in [text], for the [secret] or plain part of a [service]'s set. */
    fun read(service: Service, secret: Boolean, text: String): Result {
        val t = text.trim()
        if (t.isEmpty()) return Result(emptyList())
        whole(service, secret, t)?.let { return it }
        if (service == Service.FIREBASE) {
            // A file the clipboard cut short still gives up the values it has.
            if (FirebaseConfig.isGoogleServices(t)) FirebaseConfig.parseGoogleServices(t).takeIf { it.isNotEmpty() }?.let { return Result(it) }
            if (FirebaseConfig.isInfoPlist(t)) FirebaseConfig.parseInfoPlist(t).takeIf { it.isNotEmpty() }?.let { return Result(it) }
            if (!secret && FirebaseConfig.looksLikeConfig(t)) return Result(FirebaseConfig.parse(t))
        }
        if ((secret || service == Service.FIREBASE) && t.trimEnd('=').none { it == '=' }) {
            // One base64 blob with no KEY= in front: kept whole, named by what it holds.
            val ins = Inspect.value(t)
            // A service account key in a Firebase set is kept as the file it is: decoded, under the file's name.
            val json = ins?.decodedText
            if (service == Service.FIREBASE && ins != null && ins.base64 && ins.kind == "Service account key" && json != null) {
                return Result(listOf(EnvEntry(adminFileName(json), json.trim(), secret = true)))
            }
            if (secret && ins != null && ins.base64) {
                val name = when {
                    ins.kind == "Service account key" -> "SERVICE_ACCOUNT_BASE64"
                    ins.kind.startsWith("Keystore") -> "KEYSTORE_BASE64"
                    ins.kind == "google-services.json" -> "GOOGLE_SERVICES_JSON_BASE64"
                    ins.kind == "GoogleService-Info.plist" -> "GOOGLE_SERVICE_INFO_PLIST_BASE64"
                    else -> "VALUE_BASE64"
                }
                return Result(listOf(EnvEntry(name, t.filterNot { it.isWhitespace() }, secret = true)))
            }
        }
        val r = EnvParser.parse(text)
        return Result(r.entries.map { it.copy(secret = secret) }, r.skipped)
    }

    /**
     * The name a service account key is kept under in a Firebase set: its project with underscores
     * only, then FIREBASE_SERVICE_ACCOUNT.json. my-app becomes my_app_FIREBASE_SERVICE_ACCOUNT.json.
     */
    fun adminFileName(json: String): String =
        (FirebaseConfig.serviceAccountProject(json)?.replace(Regex("[^A-Za-z0-9]+"), "_")?.trim('_')?.takeIf { it.isNotEmpty() }?.let { it + "_" } ?: "") + "FIREBASE_SERVICE_ACCOUNT.json"

    /**
     * A whole file or snippet the service gives out, or null when [text] isn't one. Safe to try
     * on every keystroke of a name or value box: it only answers for a finished document.
     */
    fun whole(service: Service, secret: Boolean, text: String): Result? {
        val t = text.trim()
        if (t.endsWith("</plist>") && FirebaseConfig.isInfoPlist(t)) {
            // An iOS app's GoogleService-Info.plist: its values in a Firebase set, one value anywhere else.
            return if (service == Service.FIREBASE) FirebaseConfig.parseInfoPlist(t).takeIf { it.isNotEmpty() }?.let { Result(it, source = t) }
            else Result(listOf(EnvEntry("GOOGLE_SERVICE_INFO_PLIST", t, secret = secret)))
        }
        if (!t.endsWith("}") && !t.endsWith("};")) return null
        if (FirebaseConfig.isGoogleServices(t)) {
            // In a Firebase set the file becomes its config values; anywhere else it is one value.
            if (service == Service.FIREBASE) FirebaseConfig.parseGoogleServices(t).takeIf { it.isNotEmpty() }?.let { return Result(it, source = t.takeIf { s -> '\u201C' !in s }) }
            else return Result(listOf(EnvEntry("GOOGLE_SERVICES_JSON", t, secret = secret)))
        }
        if (FirebaseConfig.isServiceAccount(t)) {
            // A service account key is always a secret. In a Firebase set it is named as its file,
            // <project_id>_FIREBASE_SERVICE_ACCOUNT.json. Outside one it gets the name Firebase's GitHub
            // Action looks for, FIREBASE_SERVICE_ACCOUNT_<PROJECT>: GitHub takes no dot in a name.
            val name = if (service == Service.FIREBASE) adminFileName(t)
            else "FIREBASE_SERVICE_ACCOUNT" + (FirebaseConfig.serviceAccountProject(t)?.let { "_" + upperSnake(it.replace('-', '_')) } ?: "")
            return Result(listOf(EnvEntry(name, t, secret = true)))
        }
        if (service == Service.FIREBASE && FirebaseConfig.looksLikeConfig(t) && (!secret || t.startsWith("{") || "firebaseConfig" in t)) {
            return Result(FirebaseConfig.parse(t))
        }
        return null
    }
}
