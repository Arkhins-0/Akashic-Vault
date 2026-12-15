package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.KeystoreAlias
import com.arkhins.akashic.vault.KeystoreItem

/** What a signing file is, which decides its words, its page and what a build server needs of it. */
enum class SigningKind(val label: String, val short: String) {
    KEYSTORE("Keystore", "Android"),
    APPLE_CERT("Apple certificate", "Apple"),
    WINDOWS_CERT("Windows certificate", "Windows"),
    APPLE_KEY("App Store Connect key", "Apple"),
    PROFILE("Provisioning profile", "Apple"),
}

val KeystoreItem.signing: SigningKind
    get() = when {
        format == SigningFiles.P8 -> SigningKind.APPLE_KEY
        format == SigningFiles.PROFILE -> SigningKind.PROFILE
        use == SigningFiles.APPLE -> SigningKind.APPLE_CERT
        use == SigningFiles.WINDOWS -> SigningKind.WINDOWS_CERT
        else -> SigningKind.KEYSTORE
    }

/** True for a file with keys and certificates inside (a keystore or a .p12/.pfx certificate), which a password opens. */
val KeystoreItem.isStore: Boolean get() = format != SigningFiles.P8 && format != SigningFiles.PROFILE

/** What a provisioning profile says about itself. Times are milliseconds, null when the file doesn't say. */
class ProfileInfo(
    val name: String, val uuid: String, val teamName: String, val teamId: String,
    /** The app it is for: the bundle ID, or a pattern ending in *. */
    val appId: String,
    /** "Development", "Ad Hoc", "App Store", "Enterprise" or "Developer ID". */
    val kind: String,
    val platforms: List<String>, val created: Long?, val expires: Long?, val devices: Int,
)

/** Reads the signing files that aren't keystores, and says what each kind needs on a build server. */
object SigningFiles {
    const val P8 = "P8"
    const val PROFILE = "PROFILE"
    const val APPLE = "apple"
    const val WINDOWS = "windows"

    private fun text(bytes: ByteArray): String = bytes.decodeToString()

    /** A provisioning profile (.mobileprovision, .provisionprofile): a signed wrapper around a property list. */
    fun isProfile(name: String, bytes: ByteArray): Boolean {
        val n = name.lowercase()
        if (n.endsWith(".mobileprovision") || n.endsWith(".provisionprofile")) return true
        if (bytes.size > 512 * 1024) return false
        val t = text(bytes)
        return "<key>UUID</key>" in t && "<key>Entitlements</key>" in t
    }

    /** An Apple key file (.p8): an unencrypted private key as text. */
    fun isP8(name: String, bytes: ByteArray): Boolean {
        if (bytes.size > 16 * 1024) return false
        val t = text(bytes).trimStart()
        return t.startsWith("-----BEGIN PRIVATE KEY-----") || (name.lowercase().endsWith(".p8") && "PRIVATE KEY-----" in t)
    }

    /** The key ID Apple puts in the file's name: AuthKey_ABC123DEFG.p8. "" when the name was changed. */
    fun p8KeyId(fileName: String): String =
        Regex("""(?:AuthKey|ApiKey|SubscriptionKey)_([A-Za-z0-9]{6,14})""").find(fileName)?.groupValues?.get(1).orEmpty()

    private val APPLE_SUBJECT = Regex(
        """Apple Development|Apple Distribution|iPhone Developer|iPhone Distribution|Developer ID Application|Developer ID Installer|Mac Developer|3rd Party Mac Developer|Mac App Distribution|Mac Installer Distribution|Apple Push Services""",
    )
    private val APPLE_ISSUER = Regex("""Apple Worldwide Developer Relations|Developer ID Certification Authority""")

    /** What a certificate file signs, from who it was issued to and its name: "apple", "windows", or "" when nothing says. */
    fun useOf(fileName: String, aliases: List<KeystoreAlias>): String {
        val certs = aliases.flatMap { it.chain }
        return when {
            certs.any { APPLE_SUBJECT.containsMatchIn(it.subject) || APPLE_ISSUER.containsMatchIn(it.issuer) } -> APPLE
            fileName.lowercase().endsWith(".pfx") -> WINDOWS
            else -> ""
        }
    }

    // ---- provisioning profiles ----

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
    private fun str(plist: String, key: String): String =
        Regex("<key>" + Regex.escape(key) + "</key>\\s*<string>([^<]*)</string>").find(plist)?.groupValues?.get(1)?.let(::unescape)?.trim().orEmpty()
    private fun flag(plist: String, key: String): Boolean = Regex("<key>" + Regex.escape(key) + "</key>\\s*<true\\s*/?>").containsMatchIn(plist)
    private fun list(plist: String, key: String): List<String> =
        Regex("<key>" + Regex.escape(key) + "</key>\\s*<array>(.*?)</array>", RegexOption.DOT_MATCHES_ALL).find(plist)?.groupValues?.get(1)
            ?.let { Regex("<string>([^<]*)</string>").findAll(it).map { m -> unescape(m.groupValues[1]).trim() }.toList() }.orEmpty()

    /** 2027-12-14T10:00:00Z as milliseconds. */
    private fun date(plist: String, key: String): Long? {
        val t = Regex("<key>" + Regex.escape(key) + "</key>\\s*<date>([^<]*)</date>").find(plist)?.groupValues?.get(1)?.trim() ?: return null
        val day = parseIsoDate(t.take(10)) ?: return null
        val clock = Regex("""T(\d{2}):(\d{2}):(\d{2})""").find(t)?.destructured?.toList()?.map { it.toLong() } ?: return day
        return day + clock[0] * 3_600_000 + clock[1] * 60_000 + clock[2] * 1_000
    }

    /** What the profile in [bytes] says, or null when it isn't one. */
    fun readProfile(bytes: ByteArray): ProfileInfo? {
        val t = text(bytes)
        val start = t.indexOf("<?xml").takeIf { it >= 0 } ?: t.indexOf("<plist").takeIf { it >= 0 } ?: return null
        val end = t.indexOf("</plist>", start).takeIf { it >= 0 } ?: return null
        val plist = t.substring(start, end)
        val uuid = str(plist, "UUID")
        if (uuid.isEmpty()) return null
        val teamId = list(plist, "TeamIdentifier").firstOrNull().orEmpty()
        val full = str(plist, "application-identifier").ifEmpty { str(plist, "com.apple.application-identifier") }
        val platforms = list(plist, "Platform")
        val devices = list(plist, "ProvisionedDevices").size
        val everyDevice = flag(plist, "ProvisionsAllDevices")
        val kind = when {
            flag(plist, "get-task-allow") -> "Development"
            everyDevice && platforms.any { it.equals("OSX", true) } -> "Developer ID"
            everyDevice -> "Enterprise"
            devices > 0 -> "Ad Hoc"
            else -> "App Store"
        }
        return ProfileInfo(
            name = str(plist, "Name"), uuid = uuid, teamName = str(plist, "TeamName"), teamId = teamId,
            // The app ID starts with the team's ID, which says nothing more.
            appId = if (teamId.isNotEmpty()) full.removePrefix("$teamId.") else full.substringAfter('.', full),
            kind = kind, platforms = platforms, created = date(plist, "CreationDate"), expires = date(plist, "ExpirationDate"), devices = devices,
        )
    }

    /** A profile's facts as a signing file keeps them. */
    fun profileInfo(p: ProfileInfo): Map<String, String> = buildMap {
        fun keep(k: String, v: String) { if (v.isNotBlank()) put(k, v) }
        keep("name", p.name); keep("uuid", p.uuid); keep("teamName", p.teamName); keep("teamId", p.teamId); keep("appId", p.appId); keep("kind", p.kind)
        keep("platforms", p.platforms.joinToString(", "))
        p.created?.let { put("created", it.toString()) }
        p.expires?.let { put("expires", it.toString()) }
        if (p.devices > 0) put("devices", p.devices.toString())
    }

    // ---- on a build server ----

    /** One secret a build server keeps for a signing file: its usual name, what it holds, and whether it is the file itself. */
    class CiSecret(val name: String, val value: String, val label: String, val file: Boolean = false)

    /**
     * The secrets a build keeps for [ks], under the names the usual guides use: GitHub's for Apple
     * certificates and profiles, fastlane's for an App Store Connect key, Tauri's for a Windows
     * certificate. A keystore has its own, made from its name.
     */
    fun ciSecrets(ks: KeystoreItem): List<CiSecret> = when (ks.signing) {
        SigningKind.KEYSTORE -> emptyList()
        SigningKind.APPLE_CERT -> listOf(
            CiSecret("BUILD_CERTIFICATE_BASE64", ks.file, "The certificate, as base64", file = true),
            CiSecret("P12_PASSWORD", ks.storePassword, "Its password"),
        )
        SigningKind.PROFILE -> listOf(CiSecret("BUILD_PROVISION_PROFILE_BASE64", ks.file, "The profile, as base64", file = true))
        SigningKind.APPLE_KEY -> listOf(
            CiSecret("APP_STORE_CONNECT_API_KEY_KEY_ID", ks.info["keyId"].orEmpty(), "Key ID"),
            CiSecret("APP_STORE_CONNECT_API_KEY_ISSUER_ID", ks.info["issuerId"].orEmpty(), "Issuer ID"),
            CiSecret("APP_STORE_CONNECT_API_KEY_KEY", ks.file, "The key file, as base64", file = true),
        )
        SigningKind.WINDOWS_CERT -> listOf(
            CiSecret("WINDOWS_CERTIFICATE", ks.file, "The certificate, as base64", file = true),
            CiSecret("WINDOWS_CERTIFICATE_PASSWORD", ks.storePassword, "Its password"),
        )
    }

    /** The steps a job runs to put the file to use, as the guides give them; null for a kind with none. */
    fun ciCommands(ks: KeystoreItem): String? = when (ks.signing) {
        SigningKind.APPLE_CERT -> """
            # KEYCHAIN_PASSWORD is one more secret: any new random string, for the keychain made here.
            CERTIFICATE_PATH=${'$'}RUNNER_TEMP/build_certificate.p12
            KEYCHAIN_PATH=${'$'}RUNNER_TEMP/app-signing.keychain-db
            echo -n "${'$'}BUILD_CERTIFICATE_BASE64" | base64 --decode -o ${'$'}CERTIFICATE_PATH
            security create-keychain -p "${'$'}KEYCHAIN_PASSWORD" ${'$'}KEYCHAIN_PATH
            security set-keychain-settings -lut 21600 ${'$'}KEYCHAIN_PATH
            security unlock-keychain -p "${'$'}KEYCHAIN_PASSWORD" ${'$'}KEYCHAIN_PATH
            security import ${'$'}CERTIFICATE_PATH -P "${'$'}P12_PASSWORD" -A -t cert -f pkcs12 -k ${'$'}KEYCHAIN_PATH
            security set-key-partition-list -S apple-tool:,apple: -k "${'$'}KEYCHAIN_PASSWORD" ${'$'}KEYCHAIN_PATH
            security list-keychain -d user -s ${'$'}KEYCHAIN_PATH
        """.trimIndent() + "\n"
        SigningKind.PROFILE -> """
            PP_PATH=${'$'}RUNNER_TEMP/build_pp.${if (macProfile(ks)) "provisionprofile" else "mobileprovision"}
            echo -n "${'$'}BUILD_PROVISION_PROFILE_BASE64" | base64 --decode -o ${'$'}PP_PATH
            mkdir -p ~/Library/MobileDevice/Provisioning\ Profiles
            cp ${'$'}PP_PATH ~/Library/MobileDevice/Provisioning\ Profiles
        """.trimIndent() + "\n"
        SigningKind.APPLE_KEY -> """
            mkdir -p ~/.appstoreconnect/private_keys
            echo -n "${'$'}APP_STORE_CONNECT_API_KEY_KEY" | base64 --decode -o ~/.appstoreconnect/private_keys/AuthKey_${'$'}APP_STORE_CONNECT_API_KEY_KEY_ID.p8
        """.trimIndent() + "\n"
        SigningKind.WINDOWS_CERT -> """
            # For a certificate that exports as a .pfx. One issued since June 2023 stays on a token or in the cloud: sign as its issuer says.
            ${'$'}bytes = [Convert]::FromBase64String(${'$'}env:WINDOWS_CERTIFICATE)
            [IO.File]::WriteAllBytes("${'$'}env:RUNNER_TEMP\certificate.pfx", ${'$'}bytes)
            Import-PfxCertificate -FilePath "${'$'}env:RUNNER_TEMP\certificate.pfx" -CertStoreLocation Cert:\CurrentUser\My -Password (ConvertTo-SecureString -String ${'$'}env:WINDOWS_CERTIFICATE_PASSWORD -Force -AsPlainText)
        """.trimIndent() + "\n"
        SigningKind.KEYSTORE -> null
    }

    /** True for a profile made for macOS only: Xcode wants that one named .provisionprofile. */
    fun macProfile(ks: KeystoreItem): Boolean {
        val platforms = ks.info["platforms"].orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return platforms.isNotEmpty() && platforms.all { it == "osx" || it == "macos" }
    }
}
