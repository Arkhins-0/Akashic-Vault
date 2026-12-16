package com.arkhins.akashic

import com.arkhins.akashic.dev.Inspect
import com.arkhins.akashic.dev.FirebaseConfig
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.dev.dotenv
import com.arkhins.akashic.dev.guessIssuer
import com.arkhins.akashic.vault.ApiKeyItem
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class InspectTest {
    // Fake test data only.
    private val account = """
        {"type": "service_account", "project_id": "demo-proj", "private_key_id": "abcdef0123456789abcdef",
         "private_key": "-----BEGIN PRIVATE KEY-----\nMIIfake\n-----END PRIVATE KEY-----\n",
         "client_email": "firebase-adminsdk-x@demo-proj.iam.gserviceaccount.com", "client_id": "1234567890"}
    """.trimIndent()

    @Test fun serviceAccountAsItIs() {
        val i = assertNotNull(Inspect.value(account))
        assertEquals("Service account key", i.kind)
        assertEquals(false, i.base64)
        assertTrue(("Project" to "demo-proj") in i.details)
        assertNotNull(i.asBase64)
        assertTrue(i.details.none { "PRIVATE" in it.second })
    }

    @Test fun serviceAccountThatIsNotStrictJson() {
        // Real line breaks inside the private key and a comma before the closing brace: still a key.
        val loose = "{\"type\": \"service_account\", \"project_id\": \"zz-proj\",\n" +
            "\"private_key\": \"-----BEGIN PRIVATE KEY-----\nMIIzzfake\n-----END PRIVATE KEY-----\n\",\n" +
            "\"client_email\": \"zz@zz-proj.iam.gserviceaccount.com\",}"
        val i = assertNotNull(Inspect.value(loose))
        assertEquals("Service account key", i.kind)
        assertTrue(("Project" to "zz-proj") in i.details)
        assertTrue(i.details.none { "PRIVATE" in it.second })
    }

    @Test fun serviceAccountAsBase64() {
        val b64 = Base64.Default.encode(account.encodeToByteArray())
        val i = assertNotNull(Inspect.value(b64))
        assertEquals("Service account key", i.kind)
        assertTrue(i.base64)
        assertTrue(("Account" to "firebase-adminsdk-x@demo-proj.iam.gserviceaccount.com") in i.details)
        assertEquals(account, i.decodedText)
        // Wrapped at 76 like `base64` does.
        assertEquals("Service account key", Inspect.value(b64.chunked(76).joinToString("\n"))?.kind)
    }

    @Test fun jwt() {
        fun part(s: String) = Base64.UrlSafe.encode(s.encodeToByteArray()).trimEnd('=')
        val token = part("""{"alg":"HS256","typ":"JWT"}""") + "." + part("""{"iss":"supabase","ref":"demoref","role":"anon","iat":1700000000,"exp":2000000000}""") + ".c2lnbmF0dXJl"
        val i = assertNotNull(Inspect.value(token))
        assertEquals("JWT", i.kind)
        assertTrue(("Role" to "anon") in i.details)
    }

    @Test fun keystoreBase64() {
        val bytes = byteArrayOf(0xFE.toByte(), 0xED.toByte(), 0xFE.toByte(), 0xED.toByte()) + ByteArray(40)
        assertEquals("Keystore file (JKS)", Inspect.value(Base64.Default.encode(bytes))?.kind)
    }

    @Test fun ordinaryValuesAreLeftAlone() {
        assertNull(Inspect.value("production"))
        assertNull(Inspect.value("zz_ordinary_api_key_1111_abcd"))
        assertNull(Inspect.value("AIzaSyFakeFakeFakeFakeFakeFakeFake12345"))
        assertNull(Inspect.value("0123456789abcdef0123456789abcdef"))
        assertNull(Inspect.value("https://example.com/some/path"))
    }

    @Test fun tokensByPrefix() {
        assertEquals("GitHub" to true, guessIssuer("github_pat_11AAAAAAA0fakefakefake"))
        assertEquals("GitHub" to true, guessIssuer("ghp_fakefakefakefakefake1234"))
        assertEquals("npm" to true, guessIssuer("npm_fakefakefakefakefake"))
        assertEquals("Anthropic" to false, guessIssuer("sk-ant-api03-fakefakefake"))
        assertEquals("OpenAI" to false, guessIssuer("sk-proj-fakefakefakefake"))
        assertNull(guessIssuer("hello"))
    }

    @Test fun tokenDotenvAndOldItems() {
        val t = ApiKeyItem(name = "CI", service = "GitHub", key = "ghp_x", kind = "token")
        assertEquals("CI_TOKEN=ghp_x", t.dotenv())
        assertEquals("Token", t.kindLabel)
        // A key saved before tokens existed has no "kind" and stays an API key.
        val old = Json { ignoreUnknownKeys = true }.decodeFromString(ApiKeyItem.serializer(), """{"id":"a","name":"Old","key":"k"}""")
        assertEquals(false, old.isToken)
    }

    @Test fun brandsByName() {
        assertEquals("github", Brands.find("GitHub")?.slug)
        assertEquals("github", Brands.find("github actions")?.slug)
        assertEquals(Brands.GoogleMaps, Brands.of("Google Maps"))
        assertEquals("docker", Brands.find("Docker Hub")?.slug)
        assertEquals(Brands.Windows, Brands.of("Partner Center"))
        assertEquals("epicgames", Brands.find("Epic Games")?.slug)
        assertEquals("protonmail", Brands.find("Proton Mail")?.slug)
        assertEquals("steam", Brands.find("Steam Community")?.slug)
        assertEquals("x", Brands.find("Twitter")?.slug)
        assertEquals("googlecloud", Brands.find("Google Cloud Platform")?.slug)
        assertNull(Brands.of("my-own-app"))
        // Searching: names that start with the words come first; nothing typed shows the usual ones.
        assertEquals("discord", com.arkhins.akashic.ui.components.BrandCatalog.search("disc").first().slug)
        assertTrue(com.arkhins.akashic.ui.components.BrandCatalog.search("").isNotEmpty())
        // Arc flags run together are split one digit each, as Compose needs them.
        assertEquals("M 0 0 a 1 1 0 0 1 -1 1 z", com.arkhins.akashic.ui.components.spacedPath("M0 0a1 1 0 01-1 1z"))
        assertEquals("M 1.5 .5 L -2 3e-1", com.arkhins.akashic.ui.components.spacedPath("M1.5.5L-2,3e-1"))
        assertEquals("a 9 9 0 1 0 2.5 3", com.arkhins.akashic.ui.components.spacedPath("a9 9 0 1 0 2.5 3"))
        // The full-colour logos file: each brand's paths in their own colours.
        val wm = com.arkhins.akashic.ui.components.Wordmarks.parse("@zz|300|100|FFFFFF\nFF181717|0|M0 0L10 0L10 10Z\n80FF0000|1|M1 1L2 2Z\n@empty|10|10|000000\n")
        assertEquals(setOf("zz"), wm.keys)
        assertEquals(3f, wm.getValue("zz").ratio)
        assertEquals(androidx.compose.ui.graphics.Color.White, wm.getValue("zz").background)
        val real = com.arkhins.akashic.ui.components.Wordmarks.parse(java.io.File("src/commonMain/composeResources/" + com.arkhins.akashic.ui.components.Wordmarks.FILE).readText())
        assertTrue(real.size > 100 && "google" in real && "github" in real)
        // Google Pay has its own four-colour mark, not Google's G.
        assertEquals(4, real.getValue("googlepay").paths.size)
        assertTrue(com.arkhins.akashic.ui.components.BrandCatalog.bySlug("googlepay")!!.icon !== com.arkhins.akashic.ui.components.BrandCatalog.bySlug("google")!!.icon)
        assertTrue(com.arkhins.akashic.ui.components.BrandCatalog.bySlug("neon") != null && com.arkhins.akashic.ui.components.BrandCatalog.bySlug("oracle") != null)
        real.values.forEach { it.image }
        // What's new: the alpha sees the coming changes first, a release build only releases; every version says something.
        val log = com.arkhins.akashic.update.Changelog
        // With nothing waiting for a release, the alpha starts at the newest release too.
        assertTrue(log.shown(com.arkhins.akashic.update.AppChannel.Alpha).first().version in setOf("Next", log.latest.version))
        assertEquals(log.latest.version, log.shown(com.arkhins.akashic.update.AppChannel.Beta).first().version)
        log.shown(com.arkhins.akashic.update.AppChannel.Alpha).forEach { r -> assertTrue(r.groups.isNotEmpty() && r.groups.all { it.lines.isNotEmpty() }, r.version) }
        val parsed = log.parse("Codes\n- one\n- two\n\nAnd\n- three")
        assertEquals(listOf("Codes" to 2, "And" to 1), parsed.map { it.title to it.lines.size })
        // Every catalog mark parses into a real path.
        com.arkhins.akashic.ui.components.BrandCatalog.all.forEach { assertTrue(it.icon.root.toString().isNotEmpty(), it.slug) }
        // Every mark parses into a real path.
        listOf(Brands.GitHub, Brands.Vercel, Brands.Firebase, Brands.Windows, Brands.Stripe, Brands.Supabase).forEach { assertTrue(it.root.toString().isNotEmpty()) }
    }

    @Test fun googleServicesJson() {
        // Fake values only.
        val json = """{"project_info":{"project_number":"123456","project_id":"zz-fake","storage_bucket":"zz-fake.appspot.com"},
            "client":[{"client_info":{"mobilesdk_app_id":"1:123456:android:abc","android_client_info":{"package_name":"com.example.zz"}},
            "api_key":[{"current_key":"AIzaFakeFakeFake"}]}],"configuration_version":"1"}"""
        assertTrue(FirebaseConfig.isGoogleServices(json))
        val e = FirebaseConfig.parseGoogleServices(json).associate { it.key to it.value }
        assertEquals("zz-fake", e["projectId"])
        assertEquals("123456", e["messagingSenderId"])
        assertEquals("1:123456:android:abc", e["appId"])
        assertEquals("AIzaFakeFakeFake", e["apiKey"])
        assertEquals("com.example.zz", e["packageName"])
        assertEquals("google-services.json", Inspect.value(json)?.kind)
    }

    @Test fun serviceAccountProject() {
        assertEquals("demo-proj", FirebaseConfig.serviceAccountProject(account))
        assertTrue(FirebaseConfig.isServiceAccount(account))
    }
}
