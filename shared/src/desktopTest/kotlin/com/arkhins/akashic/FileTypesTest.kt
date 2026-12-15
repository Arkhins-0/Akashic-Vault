package com.arkhins.akashic

import com.arkhins.akashic.dev.AppPlatform
import com.arkhins.akashic.dev.EnvFormat
import com.arkhins.akashic.dev.EnvFormats
import com.arkhins.akashic.dev.NeedKind
import com.arkhins.akashic.dev.Platforms
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.SigningFiles
import com.arkhins.akashic.dev.SigningKind
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.isStore
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.vault.CertInfo
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreAlias
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ProjectItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileTypesTest {
    private fun map(r: List<EnvEntry>) = r.associate { it.key to it.value }

    // ---- config file types ----

    @Test fun propertiesReadTheJavaWay() {
        val text = """
            # where the SDK is
            sdk.dir=C\:\\Users\\zz\\Android\\Sdk
            ! another comment
            ZZ_API_KEY = abc123
            ZZ_URL:https\://zz.example
            ZZ_LONG=one \
                two
            ZZ_UNI=caf\u00e9
        """.trimIndent()
        val r = EnvFormats.parse(EnvFormat.PROPERTIES, text)
        val m = map(r.entries)
        assertEquals("""C:\Users\zz\Android\Sdk""", m["sdk.dir"])
        assertEquals("abc123", m["ZZ_API_KEY"])
        assertEquals("https://zz.example", m["ZZ_URL"])
        assertEquals("one two", m["ZZ_LONG"])
        assertEquals("café", m["ZZ_UNI"])
        // The SDK path belongs to this computer and is no secret.
        val sdk = r.entries.first { it.key == "sdk.dir" }
        assertTrue(sdk.local && sdk.plain)
        assertFalse(r.entries.first { it.key == "ZZ_API_KEY" }.local)
    }

    @Test fun propertiesRoundTrip() {
        val entries = listOf(
            EnvEntry(key = "sdk.dir", value = """C:\Users\zz\Sdk"""),
            EnvEntry(key = "ZZ_URL", value = "https://zz.example/a=b"),
            EnvEntry(key = "ZZ_SPACE", value = " lead"),
            EnvEntry(key = "ZZ_UNI", value = "café"),
        )
        val text = EnvFormats.write(EnvFormat.PROPERTIES, entries)
        assertEquals(entries.associate { it.key to it.value }, map(EnvFormats.parse(EnvFormat.PROPERTIES, text).entries))
    }

    @Test fun xcconfigKeepsUrlsWhole() {
        val text = """
            // ZZ settings
            #include "Base.xcconfig"
            ZZ_API_URL = https:/$()/zz.example/v1
            ZZ_KEY = abc // trailing comment
            ZZ_FLAG[sdk=iphoneos*] = 1
        """.trimIndent()
        val m = map(EnvFormats.parse(EnvFormat.XCCONFIG, text).entries)
        assertEquals("https://zz.example/v1", m["ZZ_API_URL"])
        assertEquals("abc", m["ZZ_KEY"])
        assertEquals("1", m["ZZ_FLAG[sdk=iphoneos*]"])
        assertFalse(m.keys.any { it.contains("include") })

        // Written back, // would start a comment, so it is broken with $().
        val out = EnvFormats.write(EnvFormat.XCCONFIG, listOf(EnvEntry(key = "ZZ_API_URL", value = "https://zz.example/v1")))
        assertTrue("https:/$()/zz.example/v1" in out, out)
        assertEquals("https://zz.example/v1", map(EnvFormats.parse(EnvFormat.XCCONFIG, out).entries)["ZZ_API_URL"])
    }

    @Test fun jsonFlattensAndNestsBack() {
        val text = """{"ZZ_KEY": "abc", "db": {"host": "zz.local", "port": 5432}, "debug": true, "tags": ["a", "b"]}"""
        val m = map(EnvFormats.parse(EnvFormat.JSON, text).entries)
        assertEquals("abc", m["ZZ_KEY"])
        assertEquals("zz.local", m["db:host"])
        assertEquals("5432", m["db:port"])
        assertEquals("true", m["debug"])
        assertEquals("a", m["tags:0"])

        val back = EnvFormats.write(EnvFormat.JSON, EnvFormats.parse(EnvFormat.JSON, text).entries)
        val again = map(EnvFormats.parse(EnvFormat.JSON, back).entries)
        assertEquals(m, again)
        // Numbers and true stay what they were, not strings.
        assertTrue(Regex(""""port"\s*:\s*5432""").containsMatchIn(back), back)
        assertTrue(Regex(""""debug"\s*:\s*true""").containsMatchIn(back), back)
    }

    @Test fun typeFromNameOrText() {
        assertEquals(EnvFormat.PROPERTIES, EnvFormats.byFileName("local.properties"))
        assertEquals(EnvFormat.XCCONFIG, EnvFormats.byFileName("Release.xcconfig"))
        assertEquals(EnvFormat.JSON, EnvFormats.byFileName("config.prod.json"))
        assertEquals(EnvFormat.DOTENV, EnvFormats.byFileName(".env.production"))
        assertNull(EnvFormats.byFileName("notes.txt"))

        assertEquals(EnvFormat.JSON, EnvFormats.guess("""{"A": "1"}"""))
        assertEquals(EnvFormat.PROPERTIES, EnvFormats.guess("sdk.dir=/zz/sdk\nKEY=1"))
        assertEquals(EnvFormat.XCCONFIG, EnvFormats.guess("// zz\nAPI_KEY = 1"))
        assertNull(EnvFormats.guess("API_KEY=1\nOTHER=2"))
    }

    @Test fun fileNameFollowsTypeAndStage() {
        fun set(format: String, env: String, fileName: String = "") =
            EnvFile(project = "zz", environment = env, entries = emptyList(), format = format, fileName = fileName)
        assertEquals(".env", EnvFormats.fileName(set("", "")))
        assertEquals(".env.production", EnvFormats.fileName(set("", "production")))
        assertEquals("local.properties", EnvFormats.fileName(set("properties", "release")))
        assertEquals("Release.xcconfig", EnvFormats.fileName(set("xcconfig", "release")))
        assertEquals("config.staging.json", EnvFormats.fileName(set("json", "staging")))
        // The name it came in with is kept while it still fits the type.
        assertEquals("Secrets.xcconfig", EnvFormats.fileName(set("xcconfig", "", "Secrets.xcconfig")))
        assertEquals("Config.xcconfig", EnvFormats.fileName(set("xcconfig", "", ".env")))
    }

    @Test fun onlyEnvSetsHaveAType() {
        assertEquals(EnvFormat.PROPERTIES, EnvFile(project = "zz", environment = "", entries = emptyList(), format = "properties").envFormat)
        // A GitHub set is never a file on disk.
        assertEquals(EnvFormat.DOTENV, EnvFile(project = "zz/app", environment = "", entries = emptyList(), kind = "github", format = "properties").envFormat)
        // Unknown types from a newer version read as .env.
        assertEquals(EnvFormat.DOTENV, EnvFile(project = "zz", environment = "", entries = emptyList(), format = "toml").envFormat)
    }

    @Test fun itemsSavedBeforeTheNewFieldsStillLoad() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val set = json.decodeFromString(EnvFile.serializer(), """{"project":"zz","environment":"","entries":[{"key":"A","value":"1"}]}""")
        assertEquals(EnvFormat.DOTENV, set.envFormat)
        val ks = json.decodeFromString(KeystoreItem.serializer(), """{"name":"ZZ","fileName":"zz.jks","format":"JKS","file":"","storePassword":"","aliases":[]}""")
        assertEquals(SigningKind.KEYSTORE, ks.signing)
        assertTrue(ks.info.isEmpty())
        val p = json.decodeFromString(ProjectItem.serializer(), """{"id":"p","name":"ZZ"}""")
        assertTrue(p.platforms.isEmpty())
    }

    // ---- signing files ----

    private val profileXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        <plist version="1.0">
        <dict>
            <key>AppIDName</key><string>ZZ App</string>
            <key>CreationDate</key><date>2026-01-02T03:04:05Z</date>
            <key>Platform</key><array><string>iOS</string></array>
            <key>Entitlements</key>
            <dict>
                <key>application-identifier</key><string>ZZTEAM1234.com.zz.app</string>
                <key>get-task-allow</key><false/>
            </dict>
            <key>ExpirationDate</key><date>2027-01-02T03:04:05Z</date>
            <key>Name</key><string>ZZ App Store &amp; More</string>
            <key>TeamIdentifier</key><array><string>ZZTEAM1234</string></array>
            <key>TeamName</key><string>ZZ Team</string>
            <key>UUID</key><string>00000000-1111-2222-3333-444444444444</string>
        </dict>
        </plist>
    """.trimIndent()

    // A real profile is wrapped in a CMS signature; the plist sits in the middle of binary bytes.
    private val profileBytes = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x02) + profileXml.encodeToByteArray() + byteArrayOf(0, 1, 2, 3)

    @Test fun readsAProvisioningProfile() {
        assertTrue(SigningFiles.isProfile("zz.mobileprovision", byteArrayOf()))
        assertTrue(SigningFiles.isProfile("", profileBytes))
        val p = assertNotNull(SigningFiles.readProfile(profileBytes))
        assertEquals("ZZ App Store & More", p.name)
        assertEquals("com.zz.app", p.appId)
        assertEquals("ZZTEAM1234", p.teamId)
        assertEquals("ZZ Team", p.teamName)
        assertEquals("App Store", p.kind)
        assertEquals(listOf("iOS"), p.platforms)
        assertEquals(0, p.devices)
        assertEquals(1798859045000L, p.expires)
        assertEquals(1767323045000L, p.created)

        val info = SigningFiles.profileInfo(p)
        assertEquals(p.expires.toString(), info["expires"])
        assertNull(info["devices"])
        assertNull(SigningFiles.readProfile("not a profile".encodeToByteArray()))
    }

    @Test fun profileKinds() {
        fun kind(extra: String) = SigningFiles.readProfile(profileXml.replace("<key>Name</key>", "$extra<key>Name</key>").encodeToByteArray())!!.kind
        assertEquals("Development", kind("<key>get-task-allow</key><true/>"))
        assertEquals("Ad Hoc", kind("<key>ProvisionedDevices</key><array><string>zz1</string><string>zz2</string></array>"))
        assertEquals("Enterprise", kind("<key>ProvisionsAllDevices</key><true/>"))
    }

    @Test fun appStoreConnectKeys() {
        val pem = "-----BEGIN PRIVATE KEY-----\nMIGTAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBHkwdwIBAQQgZZ\n-----END PRIVATE KEY-----\n".encodeToByteArray()
        assertTrue(SigningFiles.isP8("AuthKey_ZZ12345678.p8", pem))
        assertTrue(SigningFiles.isP8("pasted", pem))
        assertFalse(SigningFiles.isP8("zz.p8", "hello".encodeToByteArray()))
        assertEquals("ZZ12345678", SigningFiles.p8KeyId("AuthKey_ZZ12345678.p8"))
        assertEquals("", SigningFiles.p8KeyId("my-key.p8"))
    }

    private fun cert(subject: String, issuer: String) = CertInfo(
        subject = subject, issuer = issuer, serial = "1", notBefore = 0, notAfter = 1, publicKey = "RSA 2048",
        signatureAlgorithm = "SHA256withRSA", sha1 = "AA:BB", sha256 = "CC:DD",
    )

    @Test fun whatACertificateSigns() {
        val apple = listOf(KeystoreAlias("zz", true, "", listOf(cert("CN=Apple Distribution: ZZ (ZZTEAM1234)", "CN=Apple Worldwide Developer Relations Certification Authority"))))
        val plain = listOf(KeystoreAlias("zz", true, "", listOf(cert("CN=ZZ", "CN=ZZ"))))
        assertEquals(SigningFiles.APPLE, SigningFiles.useOf("zz.p12", apple))
        assertEquals(SigningFiles.APPLE, SigningFiles.useOf("zz.pfx", apple))
        assertEquals(SigningFiles.WINDOWS, SigningFiles.useOf("zz.pfx", plain))
        assertEquals("", SigningFiles.useOf("zz.p12", plain))
    }

    private fun ks(format: String = "PKCS12", use: String = "", info: Map<String, String> = emptyMap()) = KeystoreItem(
        name = "ZZ", fileName = "zz", format = format, file = "QUJD", storePassword = "pw", aliases = emptyList(), use = use, info = info,
    )

    @Test fun kindsAndTheirCiSecrets() {
        assertEquals(SigningKind.KEYSTORE, ks("JKS").signing)
        assertEquals(SigningKind.KEYSTORE, ks().signing)
        assertEquals(SigningKind.APPLE_CERT, ks(use = SigningFiles.APPLE).signing)
        assertEquals(SigningKind.WINDOWS_CERT, ks(use = SigningFiles.WINDOWS).signing)
        assertEquals(SigningKind.PROFILE, ks(SigningFiles.PROFILE).signing)
        assertEquals(SigningKind.APPLE_KEY, ks(SigningFiles.P8).signing)
        assertFalse(ks(SigningFiles.P8).isStore)
        assertTrue(ks(use = SigningFiles.APPLE).isStore)

        assertTrue(SigningFiles.ciSecrets(ks("JKS")).isEmpty())
        assertEquals(listOf("BUILD_CERTIFICATE_BASE64" to "QUJD", "P12_PASSWORD" to "pw"), SigningFiles.ciSecrets(ks(use = SigningFiles.APPLE)).map { it.name to it.value })
        val key = SigningFiles.ciSecrets(ks(SigningFiles.P8, info = mapOf("keyId" to "ZZKEY", "issuerId" to "zz-issuer")))
        assertEquals(listOf("ZZKEY", "zz-issuer", "QUJD"), key.map { it.value })
        assertEquals(listOf(false, false, true), key.map { it.file })
        assertNotNull(SigningFiles.ciCommands(ks(SigningFiles.PROFILE)))
        // A profile for macOS alone is named as Xcode wants it there.
        assertTrue(SigningFiles.ciCommands(ks(SigningFiles.PROFILE, info = mapOf("platforms" to "OSX")))!!.contains("build_pp.provisionprofile"))
        assertTrue(SigningFiles.ciCommands(ks(SigningFiles.PROFILE, info = mapOf("platforms" to "iOS")))!!.contains("build_pp.mobileprovision"))
        assertNull(SigningFiles.ciCommands(ks("JKS")))
    }

    // ---- platforms ----

    @Test fun platformsFromRepoNames() {
        assertEquals(listOf(AppPlatform.ANDROID, AppPlatform.WINDOWS), Platforms.detect(listOf("androidApp/", "desktopApp/", "shared/", "build.gradle.kts", "settings.gradle.kts")))
        assertEquals(listOf(AppPlatform.WEB), Platforms.detect(listOf("package.json", "next.config.mjs", "src/")))
        assertEquals(listOf(AppPlatform.WEB, AppPlatform.ANDROID, AppPlatform.APPLE, AppPlatform.FLUTTER), Platforms.detect(listOf("pubspec.yaml", "android/", "ios/", "web/", "lib/")))
        assertEquals(listOf(AppPlatform.ANDROID, AppPlatform.APPLE), Platforms.detect(listOf("package.json", "android/", "ios/", "metro.config.js")))
        assertEquals(listOf(AppPlatform.APPLE), Platforms.detect(listOf("ZZ.xcodeproj/", "ZZ/", "Podfile")))
        assertEquals(listOf(AppPlatform.LINUX), Platforms.detect(listOf("go.mod", "Dockerfile")))
        assertEquals(listOf(AppPlatform.WEB, AppPlatform.WINDOWS), Platforms.detect(listOf("package.json", "src-tauri/", "vite.config.ts")))
        assertTrue(Platforms.detect(listOf("README.md", "LICENSE")).isEmpty())
    }

    @Test fun platformsSavedPerApp() {
        val p = ProjectItem(id = "p", name = "ZZ", repos = listOf("zz/app"))
        val set = Platforms.with(p, "a1", listOf(AppPlatform.APPLE, AppPlatform.ANDROID))
        assertEquals(listOf("android", "ios"), set.platforms["a1"])
        assertEquals(listOf(AppPlatform.ANDROID, AppPlatform.APPLE), Platforms.of(set, "a1"))
        assertTrue(Platforms.of(set, "other").isEmpty())
        assertFalse("a1" in Platforms.with(set, "a1", emptyList()).platforms)
    }

    @Test fun needsCountWhatTheAppHas() {
        val p = ProjectItem(id = "p", name = "ZZ", repos = listOf("zz/app"))
        val props = EnvFile(id = "e1", project = "zz", environment = "", entries = emptyList(), format = "properties", projectId = "p", repo = "zz/app")
        val keystore = KeystoreItem(id = "k1", name = "ZZ", fileName = "zz.jks", format = "JKS", file = "", storePassword = "", aliases = emptyList(), projectId = "p", repo = "zz/app")
        val profile = keystore.copy(id = "k2", format = SigningFiles.PROFILE)
        val node = ProjectTrees.build(p, listOf(props), listOf(keystore, profile), emptyList()).appFor("zz/app")!!

        // With nothing said, what is there tells.
        assertEquals(listOf(AppPlatform.ANDROID, AppPlatform.APPLE), Platforms.fromItems(node))

        val needs = Platforms.needs(listOf(AppPlatform.ANDROID, AppPlatform.APPLE), node).associateBy { it.kind }
        assertTrue(needs.getValue(NeedKind.PROPERTIES).met)
        assertTrue(needs.getValue(NeedKind.KEYSTORE).met)
        assertTrue(needs.getValue(NeedKind.PROFILE).met)
        assertFalse(needs.getValue(NeedKind.XCCONFIG).met)
        assertFalse(needs.getValue(NeedKind.APPLE_KEY).met)
        // A .env counted once even when two platforms want it.
        assertEquals(1, Platforms.needs(listOf(AppPlatform.WEB, AppPlatform.LINUX), node).count { it.kind == NeedKind.DOTENV })
    }
}
