package com.arkhins.akashic

import com.arkhins.akashic.vault.withRepos
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.arkhins.akashic.otp.OtpAlgorithm
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.otp.withKey
import com.arkhins.akashic.platform.Biometrics
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.Platform
import com.arkhins.akashic.platform.QrResult
import com.arkhins.akashic.platform.SecureClipboard
import com.arkhins.akashic.ui.AkashicApp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.Tab
import com.arkhins.akashic.dev.EnvParser
import com.arkhins.akashic.vault.DarkMode
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.ThemeId
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/**
 * Renders the main screens to build/screens/ so the design can be checked without a device.
 * Run: gradlew :shared:desktopTest --tests "*ScreenshotTest*"
 */
class ScreenshotTest {
    /** The pretend Vercel has lost its zz-site project. */
    private companion object { @Volatile var zzSiteDeleted = false }

    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    /** A pretend api.github.com that knows one fake account. */
    /** Supabase as the database fake has it, with a second organization that holds no projects. */
    private class TwoOrgs(private val inner: com.arkhins.akashic.sync.Http) : com.arkhins.akashic.sync.Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = inner.post(url, body, contentType, headers)
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String) =
            if (url.endsWith("/v1/organizations")) com.arkhins.akashic.sync.HttpResponse(200, """[{"slug":"zzorg","name":"ZZ Org","id":"zzorg"},{"slug":"zzother","name":"ZZ Other Org","id":"zzother"}]""")
            else inner.request(method, url, body, headers, contentType)
    }

    private class FakeGitHub(private val scopes: String = "repo, read:org") : com.arkhins.akashic.sync.Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = com.arkhins.akashic.sync.HttpResponse(404, "{}")
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String) = when {
            url.contains("api.vercel.com/v2/user") -> com.arkhins.akashic.sync.HttpResponse(200, """{"user":{"username":"zz-tester","name":"ZZ Tester"}}""")
            url.contains("api.vercel.com/v2/teams") -> com.arkhins.akashic.sync.HttpResponse(200, """{"teams":[{"id":"team_zz","slug":"zz-team","name":"ZZ Team"}]}""")
            url.contains("api.vercel.com/v10/projects/zz-app/env") || url.contains("api.vercel.com/v10/projects/prj_zz1/env") -> com.arkhins.akashic.sync.HttpResponse(200, """{"envs":[{"id":"e1","key":"ZZ_API_URL","value":"https://api.zz.dev","type":"plain","target":["production"]},{"id":"e2","key":"ZZ_DB_URL","value":"postgres://zz-new","type":"encrypted","decrypted":true,"target":["production"]},{"id":"e3","key":"ZZ_STRIPE_KEY","value":"","type":"sensitive","target":["production"]},{"id":"e4","key":"ZZ_FROM_VERCEL","value":"v","type":"plain","target":["production","preview"]},{"id":"e5","key":"ZZ_PREVIEW_ONLY","value":"p","type":"plain","target":["preview"]}]}""")
            // After zz-site is deleted on Vercel: only zz-app is left.
            zzSiteDeleted && url.contains("api.vercel.com/v10/projects") -> com.arkhins.akashic.sync.HttpResponse(200, """[{"id":"prj_zz1","name":"zz-app","framework":"nextjs","updatedAt":1765500000000,"link":{"type":"github","org":"zz-tester","repo":"zz-app","productionBranch":"main"},"latestDeployments":[{"uid":"dpl_1","url":"zz-app-1.vercel.app","createdAt":1765500000000,"readyState":"READY","target":"production"}]}]""")
            url.contains("api.vercel.com/v10/projects") -> com.arkhins.akashic.sync.HttpResponse(200, """[{"id":"prj_zz1","name":"zz-app","framework":"nextjs","updatedAt":1765500000000,   "link":{"type":"github","org":"zz-tester","repo":"zz-app","productionBranch":"main"},   "latestDeployments":[{"uid":"dpl_1","url":"zz-app-1.vercel.app","createdAt":1765500000000,"readyState":"READY","target":"production"}]},  {"id":"prj_zz2","name":"zz-site","framework":"vite","updatedAt":1765400000000,   "latestDeployments":[{"uid":"dpl_2","url":"zz-site-2.vercel.app","createdAt":1765400000000,"readyState":"ERROR","target":"production"}]}]""")
            url.contains("api.vercel.com/v9/projects/prj_zz1/domains") -> com.arkhins.akashic.sync.HttpResponse(200, """{"domains":[{"name":"zz-app.vercel.app","verified":true},{"name":"zz-example.com","verified":true},{"name":"www.zz-example.com","verified":true,"redirect":"zz-example.com"},{"name":"beta.zz-example.com","verified":true,"gitBranch":"zz-feature"}],"pagination":{"count":4,"next":null,"prev":null}}""")
            url.contains("api.vercel.com/v6/domains/zz-example.com/config") -> com.arkhins.akashic.sync.HttpResponse(200, """{"misconfigured":true,"recommendedCNAME":[],"recommendedIPv4":[{"rank":1,"value":["76.76.21.21"]}]}""")
            url.contains("api.vercel.com/v6/domains/") -> com.arkhins.akashic.sync.HttpResponse(200, """{"misconfigured":false,"configuredBy":"CNAME","recommendedCNAME":[],"recommendedIPv4":[]}""")
            url.contains("api.vercel.com/v7/deployments") -> com.arkhins.akashic.sync.HttpResponse(200, """{"deployments":[  {"uid":"dpl_1","url":"zz-app-1.vercel.app","createdAt":1765500000000,"readyState":"READY","target":"production","meta":{"githubCommitRef":"main","githubCommitSha":"9f1c2ab77aa","githubCommitMessage":"ZZ fix the login page"}},  {"uid":"dpl_3","url":"zz-app-3.vercel.app","createdAt":1765490000000,"readyState":"BUILDING","target":null,"meta":{"githubCommitRef":"zz-feature","githubCommitSha":"c0ffee1234","githubCommitMessage":"ZZ try a new header"}},  {"uid":"dpl_4","url":"zz-app-4.vercel.app","createdAt":1765480000000,"readyState":"ERROR","target":null,"errorMessage":"Command \"npm run build\" exited with 1","meta":{"githubCommitRef":"zz-feature","githubCommitSha":"0011223344","githubCommitMessage":"ZZ broken build"}} ],"pagination":{"count":3,"next":null,"prev":null}}""")
            url.endsWith("/user") -> com.arkhins.akashic.sync.HttpResponse(200, """{"login":"zz-tester","name":"ZZ Tester"}""", mapOf("x-oauth-scopes" to scopes))
            url.contains("/repos/zz-tester/zz-app/actions/secrets") -> com.arkhins.akashic.sync.HttpResponse(200, """{"total_count":2,"secrets":[{"name":"ZZ_SECRET","updated_at":"2026-12-01T00:00:00Z"},{"name":"ZZ_ONLY_THERE","updated_at":"2026-12-06T00:00:00Z"}]}""")
            url.contains("/repos/zz-tester/zz-app/actions/variables") -> com.arkhins.akashic.sync.HttpResponse(200, """{"total_count":1,"variables":[{"name":"ZZ_MODE","value":"live","updated_at":""}]}""")
            url.contains("/repos/zz-tester/zz-app/environments/production/secrets") -> com.arkhins.akashic.sync.HttpResponse(200, """{"total_count":1,"secrets":[{"name":"ZZ_DEPLOY_KEY","updated_at":"2026-12-01T00:00:00Z"}]}""")
            url.contains("/repos/zz-tester/zz-app/environments/production/variables") -> com.arkhins.akashic.sync.HttpResponse(200, """{"total_count":1,"variables":[{"name":"ZZ_URL","value":"https://zz.dev","updated_at":""}]}""")
            url.contains("/repos/zz-tester/zz-app/environments") -> com.arkhins.akashic.sync.HttpResponse(200, """{"total_count":1,"environments":[{"name":"production"}]}""")
            url.endsWith("/repos/zz-tester/zz-app/contents/.github/workflows") -> com.arkhins.akashic.sync.HttpResponse(200, """[{"name":"deploy.yml","path":".github/workflows/deploy.yml","type":"file"}]""")
            url.endsWith("/contents/.github/workflows/deploy.yml") -> com.arkhins.akashic.sync.HttpResponse(200, "{\"content\":\"" + java.util.Base64.getEncoder().encodeToString("env:\n  A: \${{ secrets.ZZ_SECRET }}\n  B: \${{ secrets.ZZ_MISSING_KEY }}\n  C: \${{ vars.ZZ_MODE }}\n  D: \${{ secrets.ZZ_DEPLOY_KEY }}".toByteArray()) + "\"}")
            url.contains("/repos/zz-tester/zz-app/secret-scanning/alerts") -> com.arkhins.akashic.sync.HttpResponse(200, """[{"number":1,"secret_type_display_name":"ZZ Stripe key","created_at":"2026-12-05T00:00:00Z","html_url":"https://github.com/zz","secret":"sk_live_zz_leaked_123"}]""")
            url.contains("/user/keys") -> com.arkhins.akashic.sync.HttpResponse(200, """[{"id":1,"key":"ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIZZzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz","title":"ZZ laptop","created_at":"2026-03-01T00:00:00Z","last_used":"2026-12-10T00:00:00Z"},{"id":2,"key":"ssh-rsa AAAAB3NzaC1yc2EAAAADAQABAAABgQZZyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyy","title":"ZZ old server","created_at":"2023-01-01T00:00:00Z"}]""")
            url.contains("/user/ssh_signing_keys") -> com.arkhins.akashic.sync.HttpResponse(200, """[{"id":3,"key":"ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIZZsignsignsignsignsignsignsignsignsignsig","title":"ZZ signing","created_at":"2026-05-01T00:00:00Z"}]""")
            url.contains("/user/gpg_keys") -> com.arkhins.akashic.sync.HttpResponse(403, """{"message":"Must have admin rights"}""")
            url.contains("/repos/zz-tester/zz-app/releases") -> com.arkhins.akashic.sync.HttpResponse(200, """[
                {"tag_name":"v2.0.0-beta.1","name":"ZZ beta","draft":false,"prerelease":true,"published_at":"2026-12-12T09:00:00Z","html_url":"https://github.com/zz-tester/zz-app/releases/tag/v2.0.0-beta.1","assets":[{"name":"zz-app-beta.apk","size":18400000,"download_count":4,"browser_download_url":"https://github.com/zz-tester/zz-app/releases/download/v2.0.0-beta.1/zz-app-beta.apk"}]},
                {"tag_name":"v1.4.0","name":"ZZ App 1.4","draft":false,"prerelease":false,"published_at":"2026-12-08T09:00:00Z","html_url":"https://github.com/zz-tester/zz-app/releases/tag/v1.4.0","assets":[
                    {"name":"zz-app-1.4.0.apk","size":17950000,"download_count":128,"browser_download_url":"https://github.com/zz-tester/zz-app/releases/download/v1.4.0/zz-app-1.4.0.apk"},
                    {"name":"zz-app-setup-1.4.0.exe","size":61200000,"download_count":37,"browser_download_url":"https://github.com/zz-tester/zz-app/releases/download/v1.4.0/zz-app-setup-1.4.0.exe"},
                    {"name":"checksums.txt","size":320,"download_count":2,"browser_download_url":"https://github.com/zz-tester/zz-app/releases/download/v1.4.0/checksums.txt"}]},
                {"tag_name":"v1.3.2","name":"","draft":false,"prerelease":false,"published_at":"2026-11-20T09:00:00Z","html_url":"https://github.com/zz-tester/zz-app/releases/tag/v1.3.2","assets":[]},
                {"tag_name":"v1.5.0","name":"ZZ next","draft":true,"prerelease":false,"published_at":null,"created_at":"2026-12-13T09:00:00Z","html_url":"https://github.com/zz-tester/zz-app/releases/tag/untagged-zz","assets":[]}]""")
            url.endsWith("/graphql") -> com.arkhins.akashic.sync.HttpResponse(200, """{"data":{"viewer":{"repositories":{"pageInfo":{"hasNextPage":false,"endCursor":null},"nodes":[
                {"nameWithOwner":"zz-tester/zz-app","latestRelease":{"tagName":"v1.4.0","publishedAt":"2026-12-08T09:00:00Z","url":"https://github.com/zz-tester/zz-app/releases/tag/v1.4.0"}},
                {"nameWithOwner":"zz-org/zz-api","latestRelease":{"tagName":"api-2026.12","publishedAt":"2026-12-02T09:00:00Z","url":"https://github.com/zz-org/zz-api/releases/tag/api-2026.12"}},
                {"nameWithOwner":"zz-tester/zz-site","latestRelease":null}]}}}}""")
            url.contains("/repos/zz-tester/zz-app/branches") -> com.arkhins.akashic.sync.HttpResponse(200, """[
                {"name":"main","commit":{"sha":"9f1c2ab77"},"protected":true},
                {"name":"zz-release","commit":{"sha":"41d0e5c12"},"protected":true},
                {"name":"zz-feature-login","commit":{"sha":"c0ffee123"},"protected":false}]""")
            url.endsWith("/repos/zz-tester/zz-app") -> com.arkhins.akashic.sync.HttpResponse(200,
                """{"full_name":"zz-tester/zz-app","name":"zz-app","description":"The app","private":true,"default_branch":"main","updated_at":"2026-12-01T10:00:00Z"}""")
            "/user/repos" in url -> com.arkhins.akashic.sync.HttpResponse(200, """[
                {"full_name":"zz-tester/zz-app","name":"zz-app","description":"The app","private":true},
                {"full_name":"zz-org/zz-api","name":"zz-api","description":"Its server","private":true},
                {"full_name":"zz-tester/zz-site","name":"zz-site","description":"The website","private":false}]""")
            else -> com.arkhins.akashic.sync.HttpResponse(404, "{}")
        }
    }

    private class FakePlatform(override val files: FileStore, phone: Boolean, private val net: com.arkhins.akashic.sync.Http? = null) : Platform {
        override val http get() = net
        override val ghCli: (suspend () -> com.arkhins.akashic.sync.CliToken)? = if (phone || net == null) null else ({ com.arkhins.akashic.sync.CliToken.NoCli })
        override val name = if (phone) "phone" else "PC"
        /** Set for a phone with the hourly check: its notifications, its box and the device's switches. */
        var switches: List<com.arkhins.akashic.platform.BackgroundSwitch>? = null
        override val notify: ((Int, String, String, String) -> Unit)? get() = switches?.let { { _, _, _, _ -> } }
        override val hourly: ((Boolean) -> Unit)? get() = switches?.let { { } }
        override val deviceBox: com.arkhins.akashic.platform.DeviceBox? get() = switches?.let { box }
        private val box = object : com.arkhins.akashic.platform.DeviceBox { var text: String? = null; override fun read() = text; override fun write(text: String?) { this.text = text } }
        override val backgroundSwitches: (() -> List<com.arkhins.akashic.platform.BackgroundSwitch>)? get() = switches?.let { { it } }
        /** Set for a phone that can have Akashic as its autofill app: whether it is chosen. */
        var autofillOn: Boolean? = null
        override val autofill: com.arkhins.akashic.platform.AutofillSwitch? get() = autofillOn?.let { on ->
            object : com.arkhins.akashic.platform.AutofillSwitch { override fun isOn() = on; override fun turnOn() = true; override fun turnOff() {} }
        }
        override val debugBuild = false
        override val clipboard = object : SecureClipboard { override fun copySecret(text: String, clearAfterMillis: Long) {} }
        override val biometrics: Biometrics? = if (!phone) null else object : Biometrics {
            override fun canUse() = true
            override fun isOn() = true
            override suspend fun turnOn(vaultKey: ByteArray) = true
            override suspend fun unlock(): ByteArray? = null
            override fun turnOff() {}
        }
        override val qrScanner: (@Composable (onResult: (String) -> Unit, onClose: () -> Unit) -> Unit)? = if (phone) { _, _ -> } else null
        override val scanScreen: (suspend () -> String?)? = if (phone) null else ({ null })
        override fun qrGrid(text: String): List<BooleanArray>? = com.arkhins.akashic.platform.qrGridOf(text)
        override fun pickQrImage(onResult: (QrResult) -> Unit) {}
        override fun pickTextFile(onResult: (String?) -> Unit) {}
        override fun saveTextFile(suggestedName: String, text: String, onResult: (Boolean) -> Unit) {}
        override fun pickFile(onResult: (com.arkhins.akashic.platform.PickedFile?) -> Unit) {}
        override fun saveFile(suggestedName: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {}
        override val dynamicColors: (@Composable (dark: Boolean) -> ColorScheme)? = null
    }

    private val out = File("build/screens").apply { mkdirs() }

    private fun shoot(name: String, state: AppState, widthDp: Int = 412, heightDp: Int = 900, density: Float = 2f, content: @Composable () -> Unit = { AkashicApp(state) }) {
        val scene = ImageComposeScene((widthDp * density).toInt(), (heightDp * density).toInt(), Density(density)) {
            androidx.compose.runtime.CompositionLocalProvider(com.arkhins.akashic.ui.LocalStillSky provides true, content = content)
        }
        var t = 0L
        repeat(30) { scene.render(t); t += 50_000_000L }
        val image = scene.render(t)
        File(out, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }

    private fun sampleVault(phone: Boolean = true, theme: ThemeId = ThemeId.IRIS, dark: DarkMode = DarkMode.DARK, oled: Boolean = false, site: Boolean = false): AppState {
        // site: the website's screens, with made-up example names and real service logos, no test pictures.
        val me = if (site) "you@example.com" else "arkhins"
        val ops = if (site) "team@example.com" else "ops@arkhins.com"
        val mail = if (site) "me@example.com" else "zz@example.com"
        val state = AppState(FakePlatform(MemoryStore(), phone))
        state.settings.update { it.copy(theme = theme, darkMode = dark, oled = oled) }
        runBlocking { state.vault.create("correct horse battery".toCharArray()) }
        state.setupInProgress = false
        state.vault.add(listOf(
            OtpDraft("GitHub", me, "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"),
            OtpDraft("Google", mail, "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"),
            OtpDraft("Cloudflare", ops, "MFRGGZDFMZTWQ2LKNNWG23TPOBYXE43U"),
            OtpDraft("Discord", me, "ONSWG4TFORSXG5DJN5XGC3LFMVXGC3LF", digits = 6),
            OtpDraft("Firebase", "Akashic project", "KRUGS4ZANFZSAYJAORSXG5BAONSWG4TF", algorithm = OtpAlgorithm.SHA256),
            OtpDraft("Bank", "Card 4421", "JBSWY3DPEHPK3PXPKRUGS4ZANFZSAYJA", type = OtpType.HOTP, digits = 8),
        ))
        state.vault.saveLogin(LoginItem(name = "GitHub", url = "https://github.com/login", username = me, password = "x8#Lq2!vRt9@pZ", totp = "JBSWY3DPEHPK3PXP"))
        state.vault.saveLogin(LoginItem(name = "Vercel", url = "https://vercel.com", username = ops, password = "hunter2hunter2"))
        state.vault.saveLogin(LoginItem(name = "Neon", url = "https://console.neon.tech", username = me, password = "Pa55word!Pa55word"))
        state.vault.saveEnv(EnvFile(project = "akashic-api", environment = "dev", entries = EnvParser.parse("# Database\nDATABASE_URL=postgres://localhost/akashic\nFIREBASE_PROJECT=akashic-dev\nAPI_KEY=sk-test-123").entries))
        state.vault.saveEnv(EnvFile(project = "akashic-api", environment = "prod", entries = EnvParser.parse("DATABASE_URL=postgres://prod/akashic\nAPI_KEY=sk-live-999").entries))
        state.vault.saveEnv(EnvFile(project = if (site) "my-blog" else "nihonjo-site", environment = "prod", entries = EnvParser.parse("NEXT_PUBLIC_URL=" + (if (site) "https://example.com" else "https://nihonjo.app") + "").entries))
        fun ks(file: String, name: String, pw: String, keys: Map<String, String> = emptyMap()) {
            val bytes = javaClass.getResourceAsStream("/keystores/$file")!!.readBytes()
            val r = com.arkhins.akashic.keystore.KeystoreReader.read(bytes, pw, keys) as com.arkhins.akashic.keystore.KeystoreRead.Opened
            state.vault.saveKeystore(com.arkhins.akashic.vault.KeystoreItem(name = name, fileName = file, format = r.format,
                file = com.arkhins.akashic.vault.Vault.b64(bytes), storePassword = pw, aliases = r.aliases))
        }
        ks("test.jks", "Play upload key", "storepass1", mapOf("upload" to "keypass22"))
        ks("test.p12", "Release key", "p12pass")
        // A project with its GitHub, Vercel, Firebase and Windows sets.
        val p = state.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "akashic-vault", repo = if (site) "you/akashic-vault" else "arkhins/akashic-vault"))
        state.vault.envFiles.value.filter { it.project == "akashic-api" }.forEach { state.vault.saveEnv(it.copy(projectId = p.id)) }
        fun e(k: String, v: String, secret: Boolean = true, targets: List<String> = emptyList()) = com.arkhins.akashic.vault.EnvEntry(k, v, secret = secret, targets = targets)
        state.vault.saveEnv(EnvFile(project = if (site) "you/akashic-vault" else "arkhins/akashic-vault", environment = "repository", kind = "github", projectId = p.id, entries = listOf(
            e("KEYSTORE_PASSWORD", "storepass1"), e("API_KEY", "sk-live-999"), e("JAVA_VERSION", "17", secret = false))))
        state.vault.saveEnv(EnvFile(project = "akashic-web", environment = "", kind = "vercel", projectId = p.id, entries = listOf(
            e("DATABASE_URL", "postgres://prod/akashic", targets = listOf("production")),
            e("DATABASE_URL", "postgres://preview/akashic", targets = listOf("preview")),
            e("API_KEY", "sk-live-998", targets = listOf("production")),
            e("VERCEL_PROJECT_ID", "prj_test123", secret = false), e("FRAMEWORK", "nextjs", secret = false))))
        state.vault.saveEnv(EnvFile(project = "akashic-dev", environment = "web", kind = "firebase", projectId = p.id, entries = listOf(
            e("apiKey", "AIzaTest", secret = false), e("authDomain", "akashic-dev.firebaseapp.com", secret = false),
            e("projectId", "akashic-dev", secret = false), e("appId", "1:123:web:abc", secret = false))))
        state.vault.saveEnv(EnvFile(project = "Akashic Vault", environment = "", kind = "windows", projectId = p.id, entries = listOf(
            e("PACKAGE_IDENTITY_NAME", "Arkhins.AkashicVault", secret = false), e("CLIENT_SECRET", "test-secret"))))
        state.vault.saveKeystore(state.vault.keystores.value.first().copy(projectId = p.id))
        // Icons and API keys.
        fun icon(color: Int) = state.vault.saveIcon(com.arkhins.akashic.platform.Images.toIcon(ApiKeysIconsTest.picture(200, 200, color))!!, "test.png").id
        val blue = if (site) null else icon(org.jetbrains.skia.Color.makeRGB(36, 41, 47)); val green = if (site) null else icon(org.jetbrains.skia.Color.makeRGB(16, 163, 127))
        if (blue != null) {
            state.vault.update(state.vault.entries.value.first().copy(iconId = blue))
            state.vault.saveLogin(state.vault.logins.value.first().copy(iconId = blue))
            state.vault.saveProject(state.vault.projects.value.first().copy(iconId = blue))
        }
        state.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "OpenAI", service = "OpenAI", key = "sk-proj-test1234567890", envName = "OPENAI_API_KEY", url = "https://platform.openai.com/api-keys", projectId = p.id, iconId = green ?: ""))
        state.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "Stripe test", service = "Stripe", key = "sk_test_123456789", keyId = "pk_test_987", scope = "test", expiresAt = System.currentTimeMillis() + 20L * 86_400_000))
        // Recovery codes, tags and recently used, for Home and Codes.
        val codes = state.vault.entries.value
        state.vault.update(codes.first { it.issuer == "GitHub" }.copy(tags = listOf("Work"),
            backupCodes = (1..10).map { com.arkhins.akashic.otp.BackupCode("a1b2c-d3e4$it", usedAt = if (it <= 8) 1L else 0L) }))
        state.vault.update(codes.first { it.issuer == "Google" }.copy(tags = listOf("Personal"),
            backupCodes = (1..10).map { com.arkhins.akashic.otp.BackupCode("1234 567$it") }))
        state.vault.update(codes.first { it.issuer == "Cloudflare" }.copy(tags = listOf("Work")))
        state.settings.used(state.vault.apiKeys.value.first().id)
        state.settings.used(state.vault.logins.value.first().id)
        return state
    }

    /**
     * The website's screens: a clean vault with example names and real logos, no test pictures.
     * Every picture is a different page (or the same page in dark), so no screenshot repeats on the site.
     * Copied to site/assets/img/app by hand.
     */
    @Test fun renderSite() {
        fun v(dark: DarkMode = DarkMode.LIGHT, phone: Boolean = true) = sampleVault(phone = phone, dark = dark, site = true).also { s ->
            // No "Akashic updated" notice on the site, and the sky at a set hour so the pictures don't depend on when this ran.
            s.settings.update { it.copy(seenVersion = "0.0.0", skyMinute = if (dark == DarkMode.DARK) 21 * 60 + 30 else 10 * 60 + 30) }
            plantFamily(s, "Sam Rivera", "Alex Rivera", "Maria Rivera", "Leo Rivera", "Dan Rivera", "Rosa Rivera", "Nina Rivera", "Eva Rivera", "Mia Rivera")
            plantPeople(s)
            val m = s.vault
            fun card(bank: String, kind: String, number: String, month: Int, year: Int) =
                m.saveCard(com.arkhins.akashic.vault.CardItem(bank = bank, kind = kind, number = number, holder = "Sam Rivera", expMonth = month, expYear = year))
            card("HDFC Bank", "credit", "4111111111111111", 8, 2029)
            card("State Bank of India", "debit", "6521000000000007", 3, 2031)
            card("ICICI Bank", "credit", "378282246310005", 11, 2028)
            card("Axis Bank", "debit", "5555555555554444", 1, 2030)
            fun account(bank: String, kind: String, number: String, ifsc: String) =
                m.saveBankAccount(com.arkhins.akashic.vault.BankAccountItem(bank = bank, kind = kind, holder = "Sam Rivera", number = number, ifsc = ifsc))
            account("HDFC Bank", "salary", "50100000004321", "HDFC0001234")
            account("State Bank of India", "savings", "30000000001234", "SBIN0001234")
            account("Kotak Mahindra Bank", "savings", "0000000000008765", "KKBK0000100")
            fun upi(app: String, address: String, bank: String) =
                m.saveUpiApp(com.arkhins.akashic.vault.UpiAppItem(app = app, holder = "Sam Rivera", upiIds = listOf(com.arkhins.akashic.vault.UpiId(address, bank, "000000"))))
            upi("Google Pay", "sam@okhdfcbank", "HDFC Bank")
            upi("PhonePe", "sam@ybl", "ICICI Bank")
            upi("Paytm", "sam@paytm", "State Bank of India")
        }
        fun phone(name: String, h: Int = 900, dark: DarkMode = DarkMode.LIGHT, set: (AppState) -> Unit = {}) = shoot("site-$name", v(dark).also(set), heightDp = h)
        // Hero stack.
        phone("home", 1250)
        phone("codes", 1300) { it.tab = Tab.CODES }
        phone("vault", 1250) { it.tab = Tab.VAULT }
        phone("passwords") { it.tab = Tab.VAULT; it.push(Screen.Category("passwords")) }
        phone("api") { it.tab = Tab.VAULT; it.push(Screen.Category("api")) }
        // What it keeps: one page per kind.
        phone("code-view", 1200) { s -> s.push(Screen.CodeView(s.vault.entries.value.first { it.issuer == "GitHub" }.id)) }
        phone("login", 1200) { s -> s.push(Screen.LoginDetail(s.vault.logins.value.first().id)) }
        phone("env-view", 1300) { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.project == "akashic-api" && it.environment == "dev" }.id)) }
        phone("keystore", 1500) { s -> s.push(Screen.KeystoreView(s.vault.keystores.value.first { it.name == "Play upload key" }.id)) }
        phone("project", 1800) { s -> s.push(Screen.ProjectView(s.vault.projects.value.first().id)) }
        phone("cards", 1300) { it.push(Screen.Category("cards")) }
        // Your services.
        phone("vercel-set", 1300) { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.kind == "vercel" }.id)) }
        phone("repo", 1600) { s -> val p = s.vault.projects.value.first(); s.push(Screen.RepoView(p.id, p.repos.firstOrNull() ?: p.repo)) }
        phone("cloud") { it.push(Screen.Category("cloud")) }
        // Security.
        phone("unlock") { it.lock() }
        phone("recovery") { it.push(Screen.Category("recovery")) }
        phone("security", 1300) { it.tab = Tab.YOU; it.push(Screen.Security) }
        // The family tree, and what keeps things from being lost.
        phone("tree", 1000) { it.push(Screen.Yggdrasil()) }
        phone("tree-person", 1300) { s -> s.push(Screen.Yggdrasil(s.vault.family.value.first { it.name == "Dan Rivera" }.id)) }
        phone("you", 1500) { it.tab = Tab.YOU }
        phone("bin") { s ->
            s.vault.delete(s.vault.logins.value.last().id); s.vault.delete(s.vault.apiKeys.value.last().id); s.vault.delete(s.vault.cards.value.last().id)
            s.tab = Tab.YOU; s.push(Screen.Bin)
        }
        phone("points") { s ->
            s.vault.keepPoint("Daily", force = true)
            s.vault.delete(s.vault.logins.value.last().id); s.vault.keepPoint("Before a sync", force = true)
            s.vault.delete(s.vault.cards.value.last().id); s.vault.keepPoint("Before an import", force = true)
            s.tab = Tab.YOU; s.push(Screen.Points)
        }
        phone("d-tree", 1000, DarkMode.DARK) { it.push(Screen.Yggdrasil()) }
        // People and papers.
        phone("contacts", 1100) { it.push(Screen.Category("contacts")) }
        phone("contact", 1300) { s -> s.push(Screen.ContactView(s.vault.contacts.value.first { it.first == "Nina" }.id)) }
        phone("ids", 1000) { it.push(Screen.Category("ids")) }
        phone("id", 1300) { s -> s.push(Screen.IdView(s.vault.idDocs.value.first { it.kind == com.arkhins.akashic.vault.IdKinds.PASSPORT }.id)) }
        phone("vehicle", 1500) { s -> s.push(Screen.VehicleView(s.vault.vehicles.value.first().id)) }
        // A leaked password, found by the check.
        phone("leaks", 1000) { s ->
            val l = s.vault.logins.value.last()
            s.vault.savePrefs(s.vault.prefs.value.copy(leaked = listOf(com.arkhins.akashic.vault.Leaked(l.id, com.arkhins.akashic.vault.LeakCheck.mark(l.password), 52_256)), leaksCheckedAt = com.arkhins.akashic.platform.nowMillis()))
            s.push(Screen.Category("passwords", "leaked"))
        }
        phone("d-contacts", 1100, DarkMode.DARK) { it.push(Screen.Category("contacts")) }
        phone("d-vehicle", 1300, DarkMode.DARK) { s -> s.push(Screen.VehicleView(s.vault.vehicles.value.first().id)) }
        // The wall: the same app in dark, each a page not shown above.
        phone("d-home", 1250, DarkMode.DARK)
        phone("d-codes", 1300, DarkMode.DARK) { s -> s.push(Screen.CodeView(s.vault.entries.value.first { it.issuer == "Google" }.id)) }
        phone("d-api", 1200, DarkMode.DARK) { s -> s.push(Screen.ApiKeyView(s.vault.apiKeys.value.first().id)) }
        phone("d-banks", 1200, DarkMode.DARK) { it.push(Screen.Category("banks")) }
        phone("d-upi", 1200, DarkMode.DARK) { it.push(Screen.Category("upi")) }
        phone("d-you", 1400, DarkMode.DARK) { it.tab = Tab.YOU }
        phone("d-env", 1200, DarkMode.DARK) { it.tab = Tab.VAULT; it.push(Screen.Category("env")) }
        phone("d-keystores", 1200, DarkMode.DARK) { it.tab = Tab.VAULT; it.push(Screen.Category("keystores")) }
        phone("d-projects", 1200, DarkMode.DARK) { it.tab = Tab.VAULT; it.push(Screen.Category("projects")) }
        phone("d-unlock", 900, DarkMode.DARK) { it.lock() }
        // The compare sheet.
        val here = listOf(EnvEntry("DATABASE_URL", "postgres://prod/app"), EnvEntry("API_KEY", "sk-live-4821"), EnvEntry("STRIPE_SECRET", "sk_live_9a7c"), EnvEntry("SENTRY_DSN", "https://key@sentry.example/1"))
        val there = listOf(
            com.arkhins.akashic.vault.RemoteValue("DATABASE_URL", "postgres://prod/app"), com.arkhins.akashic.vault.RemoteValue("API_KEY", "sk-live-4821"),
            com.arkhins.akashic.vault.RemoteValue("STRIPE_SECRET", null, sensitive = true, stamp = "1765000000000"), com.arkhins.akashic.vault.RemoteValue("SENTRY_DSN", "https://old@sentry.example/1"),
        )
        val base = com.arkhins.akashic.vault.RemoteCopy(1, there.map { if (it.key == "SENTRY_DSN") it.copy(value = "https://key@sentry.example/1") else it })
        val rows = com.arkhins.akashic.dev.RemoteSync.rows(here, base, there)
        val set = EnvFile(project = "my-app", environment = "production", kind = "vercel", entries = here)
        shootPart("site-compare", DarkMode.LIGHT, 900) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) {
                com.arkhins.akashic.ui.screens.CompareBody(set, "Vercel", rows, "Checked just now · Synced 1 h ago")
            }
        }
    }

    @Test fun eachTabKeepsItsOwnPages() {
        val s = sampleVault()
        s.tab = Tab.VAULT; s.push(Screen.Category("passwords"))
        s.tab = Tab.YOU
        kotlin.test.assertEquals(Screen.Tabs, s.top)
        s.push(Screen.Security)
        val security = s.topKey
        s.tab = Tab.VAULT
        kotlin.test.assertEquals(Screen.Category("passwords"), s.top)
        kotlin.test.assertTrue(security in s.openKeys())
        s.toTabRoot()
        kotlin.test.assertEquals(Screen.Tabs, s.top)
        s.tab = Tab.YOU
        kotlin.test.assertEquals(Screen.Security, s.top)
        kotlin.test.assertEquals(security, s.topKey)
        s.pop()
        kotlin.test.assertFalse(security in s.openKeys())
        // A tab's pushed page, with the tab strip along the top.
        shoot("181-tab-strip-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.YOU; it.push(Screen.Security) })
    }

    @Test fun pasteSaysWhatEachNameDoes() {
        val existing = listOf(EnvEntry("ZZ_SAME", "one"), EnvEntry("ZZ_CHANGED", "zz-old-value-1234"), EnvEntry("ZZ_KEEP", "x"))
        val found = listOf(EnvEntry("ZZ_SAME", "one"), EnvEntry("ZZ_CHANGED", "zz-new-value-5678"), EnvEntry("ZZ_NEW", "zz-fresh-value-0000"), EnvEntry("ZZ_NEW", "zz-fresh-value-9999"))
        val plan = com.arkhins.akashic.ui.screens.pastePlan(existing, found)
        kotlin.test.assertEquals(listOf("ZZ_NEW"), plan.added.map { it.key })
        kotlin.test.assertEquals("zz-fresh-value-9999", plan.added.single().value)
        kotlin.test.assertEquals(listOf("zz-old-value-1234" to "zz-new-value-5678"), plan.changed.map { it.first.value to it.second.value })
        kotlin.test.assertEquals(listOf("ZZ_SAME"), plan.same.map { it.key })
        kotlin.test.assertEquals(2, plan.writes)
        kotlin.test.assertEquals("•••••• 1234", com.arkhins.akashic.ui.screens.previewValue("zz-old-value-1234", false))
        kotlin.test.assertEquals("••••••", com.arkhins.akashic.ui.screens.previewValue("short", false))
        shootPart("184-paste-preview-light", DarkMode.LIGHT, 760) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) {
                com.arkhins.akashic.ui.screens.PastePreview(plan, listOf(com.arkhins.akashic.dev.Clash("ZZ_NEW", false, "ZZ_OTHER_NAME", "zz-site · Vercel · Production")))
            }
        }
    }

    @Test fun compareSplitsMatchedFromHidden() {
        val here = listOf(EnvEntry("ZZ_MATCH_ONE", "zz-value-aaaa1111"), EnvEntry("ZZ_MATCH_TWO", "zz-value-bbbb2222"), EnvEntry("ZZ_HIDDEN", "zz-secret-cccc3333"), EnvEntry("ZZ_DIFFERS", "zz-here-dddd4444"))
        val there = listOf(
            com.arkhins.akashic.vault.RemoteValue("ZZ_MATCH_ONE", "zz-value-aaaa1111"), com.arkhins.akashic.vault.RemoteValue("ZZ_MATCH_TWO", "zz-value-bbbb2222"),
            com.arkhins.akashic.vault.RemoteValue("ZZ_HIDDEN", null, sensitive = true, stamp = "1765000000000"), com.arkhins.akashic.vault.RemoteValue("ZZ_DIFFERS", "zz-there-eeee5555"),
        )
        val base = com.arkhins.akashic.vault.RemoteCopy(1, there.map { if (it.key == "ZZ_DIFFERS") it.copy(value = "zz-here-dddd4444") else it })
        val rows = com.arkhins.akashic.dev.RemoteSync.rows(here, base, there)
        kotlin.test.assertEquals(com.arkhins.akashic.dev.SyncState.SAME, rows.first { it.key == "ZZ_MATCH_ONE" }.state)
        kotlin.test.assertEquals(com.arkhins.akashic.dev.SyncState.HIDDEN, rows.first { it.key == "ZZ_HIDDEN" }.state)
        val set = EnvFile(project = "zz-site", environment = "production", kind = "vercel", entries = here)
        shootPart("187-compare-light", DarkMode.LIGHT, 900) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) {
                com.arkhins.akashic.ui.screens.CompareBody(set, "Vercel", rows, "Checked just now · Synced 1 h ago")
            }
        }
    }

    @Test fun valueSheets() {
        val s = sampleVault(dark = DarkMode.LIGHT)
        s.vault.saveEnv(EnvFile(project = "zz-sheet", environment = "prod", entries = listOf(EnvEntry("ZZ_DATABASE_URL", "zz-db://zz-user:zz-pass@zz-host/zz"), EnvEntry("ZZ_REGION", "zz-1"))))
        s.vault.saveEnv(EnvFile(project = "zz-sheet", environment = "beta", entries = listOf(EnvEntry("ZZ_DATABASE_URL", "zz-db://beta"))))
        val all = s.vault.envFiles.value
        val set = all.first { it.project == "zz-sheet" && it.environment == "prod" }
        fun sheet(name: String, content: @Composable () -> Unit) {
            val density = 2f
            val scene = ImageComposeScene((412 * density).toInt(), (900 * density).toInt(), Density(density)) {
                com.arkhins.akashic.ui.theme.AkashicTheme(s.settings.state.value, null) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() }
                }
            }
            var t = 0L
            repeat(20) { scene.render(t); t += 50_000_000L }
            File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
        sheet("185-change-value-light") { com.arkhins.akashic.ui.screens.EntrySheet(s, set, all, set.entries.first(), secret = true) {} }
        sheet("186-paste-values-light") {
            com.arkhins.akashic.ui.screens.PasteSheet(s, set, all, secret = true, initialText = "ZZ_DATABASE_URL=zz-db://zz-user:zz-pass@zz-host/zz\nZZ_REGION=zz-2\nZZ_NEW_KEY=zz-new-value-0000") {}
        }
    }

    @Test fun notificationsPageAndBanner() {
        shoot("182-notifications-light", sampleVault(dark = DarkMode.LIGHT).also { s ->
            s.alert(com.arkhins.akashic.ui.AlertKind.SERVICE_CHANGED, "zz-site · Vercel changed on Vercel", "2 values: ZZ_ONE, ZZ_TWO", "set:zz")
            s.alert(com.arkhins.akashic.ui.AlertKind.SYNC_FAILED, "Sync stopped", "ZZ couldn't reach the account", "account")
            s.popup = null
            s.settings.update { it.copy(notifyOff = listOf("BACKUP_OLD")) }
            s.tab = Tab.YOU; s.push(Screen.Notifications)
        }, heightDp = 1500)
        // In front, an alert slides in over the page; the bell carries a dot.
        shoot("183-alert-banner-dark", sampleVault().also { s ->
            s.alert(com.arkhins.akashic.ui.AlertKind.SERVICE_CHANGED, "zz-site · Vercel changed on Vercel", "1 value: ZZ_ONE", "set:zz")
        })
    }

    @Test fun desktopLayout() {
        // A computer-sized window: the sidebar beside the tabs and beside an opened page, wider pages.
        shoot("188-desktop-home-light", sampleVault(dark = DarkMode.LIGHT), widthDp = 1280, heightDp = 820)
        shoot("189-desktop-page-dark", sampleVault().also { s -> s.tab = Tab.YOU; s.push(Screen.Backup) }, widthDp = 1280, heightDp = 820)
        // No vault yet: what Akashic is on one side, the ways in on the other.
        shoot("190-desktop-welcome-dark", AppState(FakePlatform(MemoryStore(), false)), widthDp = 1280, heightDp = 820)
        shoot("191-phone-welcome-light", AppState(FakePlatform(MemoryStore(), true)).also { s -> s.settings.update { it.copy(darkMode = DarkMode.LIGHT) } })
    }

    /** Uploaded pictures: on codes they fill the circle and wear the service's logo; a tap opens them large. */
    @Test fun renderPictures() {
        fun svgIcon(s: AppState, body: String) = s.vault.saveIcon(
            com.arkhins.akashic.platform.Images.toIcon("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\">$body</svg>".encodeToByteArray())!!, "zz.svg").id
        fun pictured(dark: DarkMode) = sampleVault(dark = dark).also { s ->
            val codes = s.vault.entries.value
            // A cut-out mark, and a round drawing with room around it, both from SVG.
            s.vault.update(codes.first { it.issuer == "Google" }.copy(iconId = svgIcon(s, "<path d=\"M12 3 L21 20 H3 Z\" fill=\"#7c3aed\"/>")))
            s.vault.update(codes.first { it.issuer == "Cloudflare" }.copy(iconId = svgIcon(s, "<circle cx=\"12\" cy=\"12\" r=\"7\" fill=\"#0ea5e9\"/><circle cx=\"12\" cy=\"12\" r=\"3\" fill=\"#fff\"/>")))
        }
        shoot("251-codes-picture-grid-light", pictured(DarkMode.LIGHT).also { it.tab = Tab.CODES })
        shoot("252-codes-picture-list-dark", pictured(DarkMode.DARK).also { s -> s.settings.update { it.copy(codesGrid = false) }; s.tab = Tab.CODES }, heightDp = 1100)
        shoot("253-code-view-picture-light", pictured(DarkMode.LIGHT).also { s -> s.push(Screen.CodeView(s.vault.entries.value.first { it.issuer == "Google" }.id)) })
        // The picture pulled up large from where it was tapped; while editing it can be changed or removed.
        val preview = com.arkhins.akashic.ui.components.IconPreview
        val v = pictured(DarkMode.LIGHT)
        val first = v.vault.entries.value.first()
        v.push(Screen.CodeView(first.id))
        preview.show(com.arkhins.akashic.ui.components.IconView(first.iconId, first.issuer, com.arkhins.akashic.ui.components.Tint.CODE, null, androidx.compose.ui.geometry.Rect(40f, 150f, 208f, 318f)))
        shoot("254-picture-open-light", v)
        val d = pictured(DarkMode.DARK)
        val google = d.vault.entries.value.first { it.issuer == "Google" }
        d.push(Screen.EditCode(google.id))
        preview.show(com.arkhins.akashic.ui.components.IconView(google.iconId, google.issuer, com.arkhins.akashic.ui.components.Tint.CODE, null, null, onChange = {}, onRemove = {}))
        shoot("255-picture-open-edit-dark", d)
        preview.hide()
        // Pages that used to change the picture on a tap now only show it; the keystore's is in its edit sheet.
        shoot("256-apikey-view-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.ApiKeyView(s.vault.apiKeys.value.first().id)) })
        // Home and You say the same number of items.
        shoot("257-home-count-light", sampleVault(dark = DarkMode.LIGHT), heightDp = 420)
        shoot("258-you-count-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.YOU }, heightDp = 420)
    }

    /** Cards and bank accounts: the wallet, a card's page and form, the accounts and one account's page. Made-up ZZ data. */
    @Test fun renderMoney() {
        fun money(dark: DarkMode) = sampleVault(dark = dark).also { s ->
            val v = s.vault
            fun card(bank: String, kind: String, number: String, month: Int, year: Int, name: String = "", network: String = "") =
                v.saveCard(com.arkhins.akashic.vault.CardItem(name = name, bank = bank, kind = kind, number = number, holder = "ZZ Test Holder", expMonth = month, expYear = year, cvv = "123", pin = "4321", network = network, contact = "1800 000 0000", notes = "ZZ made-up card"))
            card("HDFC Bank", "credit", "4111111111111111", 8, 2029, name = "ZZ Travel")
            card("State Bank of India", "debit", "6521000000000007", 3, 2031)
            card("ICICI Bank", "credit", "378282246310005", 11, 2028)
            card("Kotak Mahindra Bank", "debit", "5555555555554444", 1, 2025)
            card("ZZ Credit Union", "prepaid", "", 0, 0)
            fun account(bank: String, kind: String, number: String, ifsc: String, name: String = "", upi: String = "") =
                v.saveBankAccount(com.arkhins.akashic.vault.BankAccountItem(name = name, bank = bank, kind = kind, holder = "ZZ Test Holder", number = number, ifsc = ifsc, branch = "ZZ Nagar", upi = upi, customerId = "ZZ990011", micr = "000000000", phone = "+91 00000 00000", email = "zz@example.com", contact = "ZZ Manager · 1800 000 0000", notes = "ZZ made-up account"))
            account("HDFC Bank", "salary", "50100000004321", "HDFC0001234", name = "ZZ Salary", upi = "zz@upi")
            account("State Bank of India", "savings", "30000000001234", "SBIN0001234")
            account("Punjab National Bank", "current", "0000000000008765", "PUNB0000100")
            account("Standard Chartered", "nre", "00000000002222", "SCBL0036001")
            account("Axis Bank", "savings", "000000000003333", "UTIB0000001", upi = "zz2@upi")
        }
        shoot("261-vault-money-light", money(DarkMode.LIGHT).also { it.tab = Tab.VAULT }, heightDp = 1250)
        shoot("262-cards-light", money(DarkMode.LIGHT).also { it.push(Screen.Category("cards")) }, heightDp = 1500)
        shoot("263-cards-rows-dark", money(DarkMode.DARK).also { s -> s.settings.update { it.copy(listRows = it.listRows + "cards") }; s.push(Screen.Category("cards")) })
        shoot("264-card-view-light", money(DarkMode.LIGHT).also { s -> s.push(Screen.CardView(s.vault.cards.value.first().id)) }, heightDp = 1150)
        shoot("265-card-edit-dark", money(DarkMode.DARK).also { s -> s.push(Screen.CardEdit(s.vault.cards.value[1].id)) }, heightDp = 1500)
        shoot("266-banks-light", money(DarkMode.LIGHT).also { it.push(Screen.Category("banks")) }, heightDp = 1000)
        shoot("267-bank-view-dark", money(DarkMode.DARK).also { s -> s.push(Screen.BankView(s.vault.bankAccounts.value.first().id)) }, heightDp = 1500)
        shoot("268-bank-new-light", money(DarkMode.LIGHT).also { it.push(Screen.BankEdit(null)) }, heightDp = 1700)
        shoot("269-card-new-light", money(DarkMode.LIGHT).also { it.push(Screen.CardEdit(null)) }, heightDp = 1500)
    }

    /** Payment apps and passcodes: the lists, a page of each, and the forms. Every ID, number and PIN is made up. */
    @Test fun renderPay() {
        fun pay(dark: DarkMode) = sampleVault(dark = dark).also { s ->
            val v = s.vault
            fun id(address: String, bank: String, pin: String = "000000") = com.arkhins.akashic.vault.UpiId(address, bank, pin)
            fun app(app: String, ids: List<com.arkhins.akashic.vault.UpiId>, name: String = "", numbers: List<String> = emptyList()) =
                v.saveUpiApp(com.arkhins.akashic.vault.UpiAppItem(app = app, name = name, holder = "ZZ Test Holder", phone = "+91 00000 00000", email = "zz@example.com", upiIds = ids, upiNumbers = numbers, appPin = "2468", contact = "1800 000 0000", notes = "ZZ made-up app"))
            app("Google Pay", listOf(id("zz.test@okhdfcbank", "HDFC Bank"), id("zz.test@oksbi", "State Bank of India", "1111")), numbers = listOf("0000000000", "12345678"))
            app("PhonePe", listOf(id("0000000000@ybl", "ICICI Bank")))
            app("Paytm", listOf(id("0000000000@paytm", "")), name = "ZZ Shop Paytm")
            app("BHIM", listOf(id("zz.test@upi", "Punjab National Bank")))
            app("CRED", emptyList(), numbers = listOf("0000000000"))
            fun code(app: String, account: String, vararg codes: Pair<String, String>) =
                v.savePasscode(com.arkhins.akashic.vault.PasscodeItem(app = app, account = account, codes = codes.map { com.arkhins.akashic.vault.Passcode(it.first, it.second) }, url = if (app.startsWith("ZZ Site")) "https://zz.example.com" else "", notes = "ZZ made-up passcode"))
            code("DigiLocker", "0000000000", "Security PIN" to "135790")
            code("HDFC Bank", "ZZ990011", "MPIN" to "2468", "Transaction PIN" to "864200")
            code("ZZ Site", "zz@example.com", "Secret word" to "zz made up word")
            code("State Bank of India", "zzuser", "Login PIN" to "1357")
        }
        shoot("300-vault-pay-light", pay(DarkMode.LIGHT).also { it.tab = Tab.VAULT }, heightDp = 1350)
        shoot("301-upi-list-light", pay(DarkMode.LIGHT).also { it.push(Screen.Category("upi")) }, heightDp = 1000)
        shoot("302-upi-rows-dark", pay(DarkMode.DARK).also { s -> s.settings.update { it.copy(listRows = it.listRows + "upi") }; s.push(Screen.Category("upi")) })
        shoot("303-upi-view-light", pay(DarkMode.LIGHT).also { s -> s.push(Screen.UpiView(s.vault.upiApps.value.first().id)) }, heightDp = 1500)
        shoot("304-upi-view-dark", pay(DarkMode.DARK).also { s -> s.push(Screen.UpiView(s.vault.upiApps.value[1].id)) }, heightDp = 1100)
        shoot("305-upi-edit-dark", pay(DarkMode.DARK).also { s -> s.push(Screen.UpiEdit(s.vault.upiApps.value.first().id)) }, heightDp = 1900)
        shoot("306-upi-new-light", pay(DarkMode.LIGHT).also { it.push(Screen.UpiEdit(null)) }, heightDp = 1500)
        shoot("307-passcodes-light", pay(DarkMode.LIGHT).also { it.push(Screen.Category("passcodes")) })
        shoot("308-passcode-view-dark", pay(DarkMode.DARK).also { s -> s.push(Screen.PasscodeView(s.vault.passcodes.value[1].id)) })
        shoot("309-passcode-edit-light", pay(DarkMode.LIGHT).also { s -> s.push(Screen.PasscodeEdit(s.vault.passcodes.value[1].id)) }, heightDp = 1300)
        shoot("310-passcode-new-dark", pay(DarkMode.DARK).also { it.push(Screen.PasscodeEdit(null)) })
        shoot("311-upi-narrow-dark", pay(DarkMode.DARK).also { s -> s.push(Screen.UpiView(s.vault.upiApps.value.first().id)) }, widthDp = 320, heightDp = 1500)
        // The QR sheet's own drawing, on both themes: the same black on white.
        val a = pay(DarkMode.DARK).vault.upiApps.value.first()
        listOf(DarkMode.LIGHT, DarkMode.DARK).forEach { mode ->
            val st = sampleVault(dark = mode)
            shootPart("312-upi-qr-${if (mode == DarkMode.DARK) "dark" else "light"}", mode, 560) {
                com.arkhins.akashic.ui.screens.PayQrBody(st, a, a.upiIds.first(), 0) {}
            }
        }
    }

    /** The Passwords page in each order, what an import added, and autofill: its settings page and Akashic's list over another app. Made-up ZZ logins. */
    @Test fun renderFill() {
        val day = 24 * 60 * 60 * 1000L
        fun filled(dark: DarkMode) = sampleVault(dark = dark).also { s ->
            val now = com.arkhins.akashic.platform.nowMillis()
            fun old(id: String, name: String, url: String, user: String, daysAgo: Long, more: List<String> = emptyList()) =
                s.vault.saveLogin(LoginItem(id = id, name = name, url = url, username = user, password = "zz-made-up-$id", createdAt = now - daysAgo * day, moreUrls = more))
            old("zz1", "ZZ Shop", "https://zzshop.example.com", "zz@example.com", 3)
            old("zz2", "ZZ Shop", "https://accounts.zzshop.example.com", "zz.second@example.com", 20, listOf("android://com.zzshop.android"))
            old("zz3", "ZZ Bank", "https://zzbank.example.com", "zz990011", 200)
            old("zz4", "", "android://AbC==@com.zzchat.app/", "zz.chat@example.com", 0)
        }
        shoot("320-passwords-az-light", filled(DarkMode.LIGHT).also { s -> s.settings.update { it.copy(listRows = it.listRows + "passwords") }; s.push(Screen.Category("passwords")) }, heightDp = 1000)
        shoot("321-passwords-newest-light", filled(DarkMode.LIGHT).also { s -> s.settings.update { it.copy(listRows = it.listRows + "passwords", loginsSort = "new") }; s.push(Screen.Category("passwords")) }, heightDp = 1200)
        shoot("322-passwords-newest-tiles-dark", filled(DarkMode.DARK).also { s -> s.settings.update { it.copy(loginsSort = "new") }; s.push(Screen.Category("passwords")) }, heightDp = 1400)
        shoot("323-passwords-za-dark", filled(DarkMode.DARK).also { s -> s.settings.update { it.copy(listRows = it.listRows + "passwords", loginsSort = "za") }; s.push(Screen.Category("passwords")) }, heightDp = 1000)
        listOf(DarkMode.LIGHT, DarkMode.DARK).forEach { mode ->
            val st = filled(mode)
            val word = if (mode == DarkMode.DARK) "dark" else "light"
            shootPart("324-login-sort-sheet-$word", mode, 420) { com.arkhins.akashic.ui.screens.LoginSortSheet(st) {} }
            shootPart("325-import-added-$word", mode, 520) { com.arkhins.akashic.ui.screens.AddedLogins(st, st.vault.logins.value.filter { it.id.startsWith("zz") }.take(3)) }
        }
        // Autofill's own page: off, and on with the device's switches.
        shoot("326-autofill-off-light", filled(DarkMode.LIGHT).also { s -> (s.platform as FakePlatform).autofillOn = false; s.push(Screen.Autofill) }, heightDp = 1100)
        shoot("327-autofill-on-dark", filled(DarkMode.DARK).also { s ->
            (s.platform as FakePlatform).autofillOn = true
            (s.platform as FakePlatform).switches = listOf(
                com.arkhins.akashic.platform.BackgroundSwitch("battery", "Run in the background", "Battery optimisation is off for Akashic", "The device may stop Akashic while it sleeps", true) {},
                com.arkhins.akashic.platform.BackgroundSwitch("autostart", "Autostart", "Akashic starts again after recent apps are cleared", "Akashic stops once recent apps are cleared, until it is opened", false) {},
            )
            s.push(Screen.Autofill)
        }, heightDp = 1400)
        shoot("328-you-autofill-row-light", filled(DarkMode.LIGHT).also { s -> (s.platform as FakePlatform).autofillOn = true; s.tab = Tab.YOU }, heightDp = 1700)
        // Akashic over another app: a site with two logins, an app that may be a site's, an app nothing is known for, and the lock.
        fun fill(name: String, dark: DarkMode, where: String, web: String, pkg: String, lock: Boolean = false, heightDp: Int = 1000) {
            val st = filled(dark)
            if (lock) st.vault.lock()
            shoot(name, st, heightDp = heightDp) { com.arkhins.akashic.ui.screens.FillScreen(st, null, where, web, pkg, false, {}, {}, {}) }
        }
        fill("329-fill-site-light", DarkMode.LIGHT, "zzshop.example.com", "zzshop.example.com", "com.android.chrome", heightDp = 1300)
        fill("330-fill-app-guess-dark", DarkMode.DARK, "ZZ Bank", "", "com.zzbank.app", heightDp = 1300)
        fill("331-fill-app-known-light", DarkMode.LIGHT, "ZZ Chat", "", "com.zzchat.app", heightDp = 1300)
        fill("332-fill-locked-dark", DarkMode.DARK, "zzshop.example.com", "zzshop.example.com", "com.android.chrome", lock = true)
        fill("333-fill-narrow-dark", DarkMode.DARK, "zzshop.example.com", "zzshop.example.com", "com.android.chrome", heightDp = 1300)
    }

    /** Several accounts on one platform: the swipe card over the tiles, the stacked card in the list, and the switcher on a code's page. Made-up ZZ accounts. */
    @Test fun renderStacks() {
        fun stacked(dark: DarkMode) = sampleVault(dark = dark).also { s ->
            s.vault.add(listOf(
                OtpDraft("GitHub", "zz.dev.work@example.com", "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXQ"),
                OtpDraft("github.com", "zz.client.studio.billing.team@example.com", "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXR"),
                OtpDraft("Google", "zz.home@example.com", "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJR"),
            ))
        }
        shoot("281-stacks-grid-dark", stacked(DarkMode.DARK).also { it.tab = Tab.CODES }, heightDp = 1000)
        shoot("282-stacks-grid-light", stacked(DarkMode.LIGHT).also { it.tab = Tab.CODES }, heightDp = 1000)
        shoot("283-stacks-list-dark", stacked(DarkMode.DARK).also { s -> s.settings.update { it.copy(codesGrid = false) }; s.tab = Tab.CODES }, heightDp = 1200)
        shoot("284-stacks-list-light", stacked(DarkMode.LIGHT).also { s -> s.settings.update { it.copy(codesGrid = false) }; s.tab = Tab.CODES }, heightDp = 1200)
        shoot("285-stacks-code-page-light", stacked(DarkMode.LIGHT).also { s -> s.push(Screen.CodeView(s.vault.entries.value.first { it.issuer == "github.com" }.id)) })
        // A platform with one account: its card is the same size as a stack's.
        shoot("287-stacks-single-light", stacked(DarkMode.LIGHT).also { s -> s.vault.entries.value.filter { it.issuer != "Discord" }.forEach { s.vault.delete(it.id) }; s.tab = Tab.CODES }, heightDp = 1000)
        shoot("286-stacks-narrow-dark", stacked(DarkMode.DARK).also { s -> s.settings.update { it.copy(codesGrid = false) }; s.tab = Tab.CODES }, widthDp = 320, heightDp = 1200)
    }

    /** A code's page and its edit page, the new-key sheets, the sort sheet and the Icon sheet. Made-up ZZ keys. */
    @Test fun renderCodePage() {
        fun with(dark: DarkMode = DarkMode.LIGHT) = sampleVault(dark = dark)
        fun AppState.code(issuer: String) = vault.entries.value.first { it.issuer == issuer }
        shoot("288-code-page-light", with().also { s -> s.push(Screen.CodeView(s.code("Google").id)) }, heightDp = 1500)
        shoot("289-code-page-dark", with(DarkMode.DARK).also { s -> s.push(Screen.CodeView(s.code("Discord").id)) })
        // After a new key: the old one is kept on the page.
        shoot("290-code-page-old-key-light", with().also { s ->
            val e = s.code("GitHub")
            s.vault.update(e.withKey(OtpDraft("GitHub", "arkhins", "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"), 1L))
            s.push(Screen.CodeView(e.id))
        }, heightDp = 1700)
        shoot("291-code-page-narrow-dark", with(DarkMode.DARK).also { s -> s.push(Screen.CodeView(s.code("Cloudflare").id)) }, widthDp = 320)
        shoot("292-code-edit-light", with().also { s -> s.push(Screen.EditCode(s.code("Google").id)) }, heightDp = 1000)

        fun sheet(name: String, s: AppState, heightDp: Int = 900, content: @Composable () -> Unit) {
            val density = 2f
            val scene = ImageComposeScene((412 * density).toInt(), (heightDp * density).toInt(), Density(density)) {
                com.arkhins.akashic.ui.theme.AkashicTheme(s.settings.state.value, null) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() }
                }
            }
            var t = 0L
            repeat(24) { scene.render(t); t += 50_000_000L }
            File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
        val s = with()
        val google = s.code("Google")
        sheet("293-new-key-light", s) { com.arkhins.akashic.ui.screens.NewKeyFlow(s, google.id, open = true) {} }
        val asked = with().also { it.newKey = com.arkhins.akashic.otp.NewKey(it.code("Google").id, OtpDraft("ZZ Other", "zz@example.com", "MFRGGZDFMZTWQ2LKMFRGGZDFMZTWQ2LK")) }
        sheet("294-new-key-confirm-light", asked) { com.arkhins.akashic.ui.screens.NewKeyFlow(asked, asked.code("Google").id, open = false) {} }
        sheet("295-recovery-after-key-light", s) { com.arkhins.akashic.ui.screens.RecoveryCodesSheet(s, google.id, replace = true, afterNewKey = true) {} }
        sheet("296-sort-light", s) { com.arkhins.akashic.ui.screens.SortSheet(s) {} }
        val mine = with(DarkMode.DARK).also { st -> st.settings.update { it.copy(codesSort = "mine") } }
        sheet("297-sort-arrange-dark", mine) { com.arkhins.akashic.ui.screens.SortSheet(mine, startArranging = true) {} }
        sheet("298-icon-sheet-light", s, heightDp = 1150) { com.arkhins.akashic.ui.components.IconSheet(s, google.iconId, "Google", null, {}) {} }
        val dark = with(DarkMode.DARK)
        sheet("299-icon-sheet-dark", dark, heightDp = 1150) { com.arkhins.akashic.ui.components.IconSheet(dark, "", "ZZ Unknown", null, {}) {} }
    }

    /** Each tree on its own ground: one alone, two as they come, and two with one dragged under the other, renamed and recoloured. */
    @Test fun renderTreeGrounds() {
        fun v(dark: DarkMode, trees: Int, moved: Boolean = false) = sampleVault(dark = dark).also { s ->
            plantFamily(s, "Sam Rivera", "Alex Rivera", "Maria Rivera", "Leo Rivera", "Dan Rivera", "Rosa Rivera", "Nina Rivera", "Eva Rivera", "Mia Rivera")
            if (trees < 2) return@also
            val e = com.arkhins.akashic.vault.FamilyEdits
            var n = 0
            val newId = { "zzt${++n}" }
            val (started, copy) = e.startTree(s.vault.family.value, s.vault.family.value.first { it.name == "Maria Rivera" }.id, newId, 9_100)
            var t = e.add(started, com.arkhins.akashic.vault.FamilyPerson(id = "zzg1", name = "Omar Example", gender = "m"), com.arkhins.akashic.vault.FamilyEdits.How.PARENT, base = copy, newId = newId, now = 9_101)
            t = e.add(t, com.arkhins.akashic.vault.FamilyPerson(id = "zzg2", name = "Lena Example", gender = "f"), com.arkhins.akashic.vault.FamilyEdits.How.PARENT, base = copy, newId = newId, now = 9_102)
            t = e.add(t, com.arkhins.akashic.vault.FamilyPerson(id = "zzg3", name = "Tom Example", gender = "m"), com.arkhins.akashic.vault.FamilyEdits.How.SIBLING, base = copy, newId = newId, now = 9_103)
            s.vault.setFamily(t)
            if (moved) s.vault.savePrefs(s.vault.prefs.value.copy(trees = listOf(
                com.arkhins.akashic.vault.TreeLook("", placed = true),
                com.arkhins.akashic.vault.TreeLook(copy, name = "The Examples", tint = "LOGIN", placed = true, x = 40f, y = 620f),
            )))
        }
        shoot("tree-grounds-one-light", v(DarkMode.LIGHT, 1).also { it.push(Screen.Yggdrasil()) }, heightDp = 1000)
        shoot("tree-grounds-two-light", v(DarkMode.LIGHT, 2).also { it.push(Screen.Yggdrasil()) }, widthDp = 900, heightDp = 760)
        shoot("tree-grounds-two-dark", v(DarkMode.DARK, 2).also { it.push(Screen.Yggdrasil()) }, widthDp = 900, heightDp = 760)
        shoot("tree-grounds-moved-dark", v(DarkMode.DARK, 2, moved = true).also { it.push(Screen.Yggdrasil()) }, heightDp = 1200)
        shoot("tree-grounds-moved-light", v(DarkMode.LIGHT, 2, moved = true).also { it.push(Screen.Yggdrasil()) }, heightDp = 1200)
    }

    /** The tree with a marriage that ended and one that is on hold, and the page that finds people in it. */
    @Test fun renderTreeApart() {
        fun v(dark: DarkMode) = sampleVault(dark = dark).also { s ->
            plantFamily(s, "Sam Rivera", "Alex Rivera", "Maria Rivera", "Leo Rivera", "Dan Rivera", "Rosa Rivera", "Nina Rivera", "Eva Rivera", "Mia Rivera")
            var t = s.vault.family.value
            fun id(name: String) = t.first { it.name == name }.id
            val e = com.arkhins.akashic.vault.FamilyEdits
            t = e.setMarriage(t, id("Dan Rivera"), id("Nina Rivera"), com.arkhins.akashic.vault.Marriage.DIVORCED, 2005, 2012, 9_001)
            t = e.setMarriage(t, id("Dan Rivera"), id("Eva Rivera"), com.arkhins.akashic.vault.Marriage.SEPARATED, 2014, 2025, 9_002)
            t = e.setHome(t, id("Mia Rivera"), id("Nina Rivera"), 2012, 9_003)
            t = t.map { if (it.name == "Rosa Rivera") it.copy(died = true, diedOn = com.arkhins.akashic.vault.FamilyDate(2019)) else it }
            s.vault.setFamily(t)
        }
        fun who(s: AppState, name: String) = s.vault.family.value.first { it.name == name }.id
        shoot("tree-apart-light", v(DarkMode.LIGHT).also { it.push(Screen.Yggdrasil()) }, heightDp = 1000)
        shoot("tree-apart-dark", v(DarkMode.DARK).also { it.push(Screen.Yggdrasil()) }, heightDp = 1000)
        shoot("tree-apart-person-light", v(DarkMode.LIGHT).also { s -> s.push(Screen.Yggdrasil(who(s, "Dan Rivera"))) }, heightDp = 1400)
        shoot("tree-apart-child-dark", v(DarkMode.DARK).also { s -> s.push(Screen.Yggdrasil(who(s, "Mia Rivera"))) }, heightDp = 1400)
        shoot("tree-find-light", v(DarkMode.LIGHT).also { it.push(Screen.Yggdrasil(find = true)) }, heightDp = 1000)
        shoot("tree-find-dark", v(DarkMode.DARK).also { it.push(Screen.Yggdrasil(find = true)) }, heightDp = 1000)
        shoot("tree-find-narrow-light", v(DarkMode.LIGHT).also { it.push(Screen.Yggdrasil(find = true)) }, widthDp = 340, heightDp = 800)
    }

    /** The circles with nobody picked, then with someone at the top and someone at the side picked: the box stays on the page. */
    @Test fun renderCircles() {
        val s = sampleVault(dark = DarkMode.DARK).also { plantFamily(it, "Sam Rivera", "Alex Rivera", "Maria Rivera", "Leo Rivera", "Dan Rivera", "Rosa Rivera", "Nina Rivera", "Eva Rivera", "Mia Rivera") }
        val people = s.vault.family.value
        val me = people.first { it.me }
        val index = com.arkhins.akashic.vault.Family.Index(people)
        val close = (index.parents(me) + index.spousesOf(me.id) + index.childrenOf(me.id) + index.siblings(me)).distinctBy { it.id }
        val far = people.filter { it.id != me.id && it !in close }
        for ((name, pick) in listOf("none" to null, "top" to close.first().id, "side" to far.getOrNull(1)?.id, "long" to far.lastOrNull()?.id)) shoot("circles-$name", s, widthDp = 360, heightDp = 760) {
            com.arkhins.akashic.ui.theme.AkashicTheme(s.settings.state.value, null) {
                com.arkhins.akashic.ui.screens.CirclesPage(
                    me, close, far, emptyList(), lineOf = { if (it in close) "Father" else "Grandmother's younger brother's wife" },
                    picked = pick, onPick = {}, onClose = {}, onOpen = {},
                )
            }
        }
    }

    /** A made-up family of nine around [me]: parents, a brother, the father's parents and brother, his two wives and a cousin. */
    private fun plantFamily(state: AppState, me: String, dad: String, mum: String, brother: String, uncle: String, gran: String, aunt: String, aunt2: String, cousin: String) {
        val how = com.arkhins.akashic.vault.FamilyEdits.How.entries.associateBy { it.name }
        var n = 0
        val newId = { "zzs${++n}" }
        var clock = 1_000L
        var t = emptyList<com.arkhins.akashic.vault.FamilyPerson>()
        fun add(name: String, g: String, h: String, base: String? = null, order: Int = 0, year: Int = 0, isMe: Boolean = false, other: String? = null): String {
            val id = newId()
            t = com.arkhins.akashic.vault.FamilyEdits.add(t, com.arkhins.akashic.vault.FamilyPerson(id = id, name = name, gender = g, me = isMe, born = com.arkhins.akashic.vault.FamilyDate(year)), how.getValue(h), base, other, order, 0, 0, newId, ++clock)
            return id
        }
        fun place(id: String, order: Int) { t = com.arkhins.akashic.vault.FamilyEdits.change(t, t.first { it.id == id }, order, newId = newId, now = ++clock) }
        val i = add(me, "m", "ALONE", year = 2004, isMe = true)
        val d = add(dad, "m", "PARENT", i, year = 1972)
        add(mum, "f", "PARENT", i, year = 1981)
        add(brother, "m", "SIBLING", i, order = 1, year = 1999)
        place(i, 2)
        val u = add(uncle, "m", "SIBLING", d, order = 2, year = 1978)
        place(d, 1)
        add(gran, "f", "PARENT", d, year = 1948)
        val w = add(aunt, "f", "SPOUSE", u, year = 1980)
        add(aunt2, "f", "SPOUSE", u, year = 1986)
        add(cousin, "f", "CHILD", u, order = 1, year = 2008, other = w)
        state.vault.setFamily(t)
    }

    /** Made-up people, papers and a car, for the site's pictures. */
    private fun plantPeople(state: AppState) {
        val m = state.vault
        fun day(y: Int, mo: Int, d: Int) = java.time.LocalDate.of(y, mo, d).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        m.saveContactLabel(com.arkhins.akashic.vault.ContactLabel(name = "Family", colour = "rose", icon = "family"))
        m.saveContactLabel(com.arkhins.akashic.vault.ContactLabel(name = "Work", colour = "sky", icon = "work"))
        m.saveContactLabel(com.arkhins.akashic.vault.ContactLabel(name = "Friends", colour = "amber", icon = "friends"))
        fun person(first: String, last: String, phone: String, mail: String, label: String, company: String = "", job: String = "", born: com.arkhins.akashic.vault.ContactDate? = null, star: Boolean = false) =
            m.saveContact(com.arkhins.akashic.vault.ContactItem(
                first = first, last = last, phones = listOf(com.arkhins.akashic.vault.Labeled(phone, "Mobile")), emails = listOf(com.arkhins.akashic.vault.Labeled(mail, "Home")),
                company = company, jobTitle = job, birthday = born, labels = listOf(label), starred = star,
            ))
        person("Nina", "Rivera", "+12025550143", "nina@example.com", "Family", born = com.arkhins.akashic.vault.ContactDate(12, 20, 1972), star = true)
        person("Leo", "Rivera", "+12025550178", "leo@example.com", "Family", born = com.arkhins.akashic.vault.ContactDate(6, 3, 2001))
        person("Maria", "Rivera", "+12025550111", "maria@example.com", "Family", born = com.arkhins.akashic.vault.ContactDate(2, 9, 1970), star = true)
        person("Asha", "Mehta", "+12025550126", "asha@example.com", "Work", "Example Labs", "Designer")
        person("Ben", "Carter", "+12025550152", "ben@example.com", "Work", "Example Labs", "Engineer")
        person("Chloe", "Park", "+12025550167", "chloe@example.com", "Friends", born = com.arkhins.akashic.vault.ContactDate(9, 14))
        person("Omar", "Haddad", "+12025550189", "omar@example.com", "Friends")
        person("Priya", "Nair", "+12025550134", "priya@example.com", "Work", "Example Bank", "Manager")
        val k = com.arkhins.akashic.vault.IdKinds
        m.saveIdDoc(com.arkhins.akashic.vault.IdDocItem(kind = k.PASSPORT, number = "Z0000001", name = "Sam Rivera", dob = day(1996, 4, 12), gender = "Male", issuer = "Passport Office", issuedOn = day(2022, 5, 2), validTill = day(2032, 5, 1)))
        m.saveIdDoc(com.arkhins.akashic.vault.IdDocItem(kind = k.PAN, number = "ABCDE1234F", name = "Sam Rivera", dob = day(1996, 4, 12)))
        m.saveIdDoc(com.arkhins.akashic.vault.IdDocItem(kind = k.DL, number = "KA0120220000001", name = "Sam Rivera", dob = day(1996, 4, 12), issuer = "RTO", issuedOn = day(2022, 1, 10), validTill = day(2042, 1, 9)))
        m.saveIdDoc(com.arkhins.akashic.vault.IdDocItem(kind = k.VOTER, number = "ABC1234567", name = "Sam Rivera", dob = day(1996, 4, 12)))
        m.saveVehicle(com.arkhins.akashic.vault.VehicleItem(
            number = "KA01AB1234", kind = "car", maker = "Maruti Suzuki", model = "Swift", variant = "ZXi", colour = "Red", fuel = "petrol", year = 2022,
            owner = "Sam Rivera", regDate = day(2022, 3, 14), regValidTill = day(2037, 3, 13), rto = "Example RTO", vehicleClass = "Motor Car (LMV)", seats = 5, norms = "BS VI",
            insurer = "Example General Insurance", policyNumber = "POL0000001234", policyType = "Comprehensive", insuredFrom = day(2026, 3, 14), insuredTill = day(2027, 3, 13), ncb = "25%",
            pucNumber = "PUC0000123", pucTill = day(2027, 1, 20),
            services = listOf(com.arkhins.akashic.vault.ServiceVisit(day(2026, 9, 5), 21_400, "Example Motors", "4,250", "Oil and filters")),
        ))
    }

    /** The bin, restore points, a login's earlier passwords and the leak check, and the files the tree and the recovery kit write. */
    @Test fun renderKeep() {
        fun v(dark: DarkMode = DarkMode.DARK) = sampleVault(dark = dark).also { s -> s.settings.update { it.copy(seenVersion = "0.0.0") } }
        shoot("710-bin-dark", v().also { s ->
            s.vault.delete(s.vault.logins.value.last().id); s.vault.delete(s.vault.entries.value.last().id); s.vault.delete(s.vault.apiKeys.value.last().id)
            s.push(Screen.Bin)
        })
        shoot("711-bin-empty-light", v(DarkMode.LIGHT).also { it.push(Screen.Bin) })
        shoot("712-points-dark", v().also { s ->
            s.vault.keepPoint("Daily", force = true)
            s.vault.delete(s.vault.logins.value.last().id); s.vault.keepPoint("Before a sync", force = true)
            s.vault.delete(s.vault.apiKeys.value.last().id); s.vault.keepPoint("Before deleting many", force = true)
            s.push(Screen.Points)
        })
        fun leaky(dark: DarkMode = DarkMode.DARK) = v(dark).also { s ->
            var l = s.vault.saveLogin(com.arkhins.akashic.vault.LoginItem(name = "ZZ Old Forum", url = "https://forum.example.com", username = "zz@example.com", password = "zz-first-pass"))
            l = s.vault.saveLogin(l.copy(password = "zz-second-pass"))
            l = s.vault.saveLogin(l.copy(password = "password1"))
            s.vault.savePrefs(s.vault.prefs.value.copy(leaked = listOf(com.arkhins.akashic.vault.Leaked(l.id, com.arkhins.akashic.vault.LeakCheck.mark(l.password), 2_413_945)), leaksCheckedAt = com.arkhins.akashic.platform.nowMillis()))
        }
        shoot("713-login-history-leak-dark", leaky().also { s -> s.push(Screen.LoginDetail(s.vault.logins.value.first { it.name == "ZZ Old Forum" }.id)) }, heightDp = 1100)
        shoot("714-passwords-leaked-dark", leaky().also { s -> s.push(Screen.Category("passwords", "leaked")) })
        shoot("715-home-leaked-light", leaky(DarkMode.LIGHT), heightDp = 1200)
        shoot("716-you-dark", v().also { s -> s.vault.delete(s.vault.logins.value.last().id); s.vault.keepPoint("Daily", force = true); s.tab = Tab.YOU }, heightDp = 1600)
        // The files, for a look in a browser.
        val s = v().also { plantFamily(it, "ZZ Arun", "ZZ Mohan Kumar", "ZZ Latha", "ZZ Kiran", "ZZ Senthil", "ZZ Paati", "ZZ Meena", "ZZ Devi", "ZZ Anu") }
        val people = s.vault.family.value
        File(out, "zz-family.html").writeText(com.arkhins.akashic.vault.FamilyHtml.page(people, emptyMap(), intArrayOf(2026, 12, 18), "18 Dec 2026"))
        File(out, "zz-family.ged").writeText(com.arkhins.akashic.vault.Gedcom.write(people))
        File(out, "zz-emergency-sheet.html").writeText(com.arkhins.akashic.vault.EmergencyKit.page("ABCDE-FGHJK-LMNPQ-RSTUV-WXYZ2", "18 Dec 2026", "you@example.com"))
        val rs = v()
        shoot("717-recovery-code-dark", rs, heightDp = 900) {
            com.arkhins.akashic.ui.theme.AkashicTheme(rs.settings.state.value, null) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) {
                    com.arkhins.akashic.ui.screens.RecoveryCodeShown(rs, "ABCDE-FGHJK-LMNPQ-RSTUV-WXYZ2", "Recovery kit", "Your new code. The old one no longer works.", doneLabel = "Done") {}
                }
            }
        }
    }

    /** The family tree, with made-up people: the map by day and night, a person's sheet, and the page that changes one. */
    @Test fun renderFamily() {
        fun tree(dark: DarkMode): AppState {
            val state = sampleVault(dark = dark)
            var n = 0
            val newId = { "zzf${++n}" }
            var clock = 1_000L
            var t = emptyList<com.arkhins.akashic.vault.FamilyPerson>()
            fun add(name: String, g: String, how: com.arkhins.akashic.vault.FamilyEdits.How, base: String? = null, order: Int = 0, year: Int = 0, me: Boolean = false, other: String? = null): String {
                val id = newId()
                t = com.arkhins.akashic.vault.FamilyEdits.add(t, com.arkhins.akashic.vault.FamilyPerson(id = id, name = name, gender = g, me = me, born = com.arkhins.akashic.vault.FamilyDate(year)), how, base, other, order, 0, 0, newId, ++clock)
                return id
            }
            fun place(id: String, order: Int) { t = com.arkhins.akashic.vault.FamilyEdits.change(t, t.first { it.id == id }, order, newId = newId, now = ++clock) }
            val me = add("ZZ Arun", "m", com.arkhins.akashic.vault.FamilyEdits.How.ALONE, year = 2004, me = true)
            val dad = add("ZZ Mohan Kumar", "m", com.arkhins.akashic.vault.FamilyEdits.How.PARENT, me, year = 1972)
            add("ZZ Latha", "f", com.arkhins.akashic.vault.FamilyEdits.How.PARENT, me, year = 1981)
            add("ZZ Kiran", "m", com.arkhins.akashic.vault.FamilyEdits.How.SIBLING, me, order = 1, year = 1999)
            place(me, 2)
            val uncle = add("ZZ Senthil", "m", com.arkhins.akashic.vault.FamilyEdits.How.SIBLING, dad, order = 4, year = 1978)
            place(dad, 1)
            add("ZZ Paati", "f", com.arkhins.akashic.vault.FamilyEdits.How.PARENT, dad, year = 1948)
            val wife = add("ZZ Meena", "f", com.arkhins.akashic.vault.FamilyEdits.How.SPOUSE, uncle, year = 1980)
            add("ZZ Devi", "f", com.arkhins.akashic.vault.FamilyEdits.How.SPOUSE, uncle, year = 1986)
            add("ZZ Anu", "f", com.arkhins.akashic.vault.FamilyEdits.How.CHILD, uncle, order = 1, year = 2008, other = wife)
            state.vault.setFamily(t)
            return state
        }
        fun AppState.named(name: String) = vault.family.value.first { it.name == name }.id
        shoot("700-tree-light", tree(DarkMode.LIGHT).also { it.push(Screen.Yggdrasil()) })
        shoot("701-tree-dark", tree(DarkMode.DARK).also { it.push(Screen.Yggdrasil()) })
        shoot("702-tree-person-light", tree(DarkMode.LIGHT).also { s -> s.push(Screen.Yggdrasil(s.named("ZZ Senthil"))) }, heightDp = 1300)
        // Two photos: the sheet's photo swipes and counts, and carries save and share.
        fun shot(w: Int, h: Int, rgb: Int): com.arkhins.akashic.vault.FamilyPhoto {
            val img = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics(); g.color = java.awt.Color(rgb); g.fillRect(0, 0, w, h); g.color = java.awt.Color(0xFFFFFF); g.fillOval(w / 3, h / 4, w / 3, w / 3); g.dispose()
            val out = java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(img, "png", out)
            return com.arkhins.akashic.ui.screens.familyPhoto(out.toByteArray())!!.copy(id = "zzph$rgb")
        }
        shoot("702a-tree-person-photos-light", tree(DarkMode.LIGHT).also { s ->
            val id = s.named("ZZ Senthil")
            s.vault.setFamily(s.vault.family.value.map { if (it.id == id) it.copy(photos = listOf(shot(900, 600, 0x7C3AED), shot(600, 900, 0x0EA5E9))) else it })
            s.push(Screen.Yggdrasil(id))
        }, heightDp = 1300)
        shoot("703-tree-edit-light", tree(DarkMode.LIGHT).also { s -> s.push(Screen.FamilyEdit(s.named("ZZ Mohan Kumar"))) }, heightDp = 1700)
        shoot("704-tree-new-brother-dark", tree(DarkMode.DARK).also { s -> s.push(Screen.FamilyEdit(null, s.named("ZZ Mohan Kumar"), "sibling")) }, heightDp = 1500)
    }

    /** The crop page's picture turned with its corners, a family card's two sides, and the update that can't be put off. */
    @Test fun renderTurnsCardsAndUpdate() {
        // A fake card on a table, its top marked with a dark band, so a turn shows.
        val img = java.awt.image.BufferedImage(900, 600, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = java.awt.Color(0x8A7F72); g.fillRect(0, 0, 900, 600)
        g.color = java.awt.Color(0xF4F1EA); g.fillRoundRect(150, 100, 600, 400, 30, 30)
        g.color = java.awt.Color(0x166534); g.fillRect(150, 130, 600, 60)
        g.color = java.awt.Color(0x9CA3AF); g.fillRect(190, 230, 130, 170); g.fillRect(360, 250, 320, 22); g.fillRect(360, 300, 240, 22)
        g.dispose()
        val bytes = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
        val picture = com.arkhins.akashic.platform.Images.decode(bytes)!!
        val card = listOf(com.arkhins.akashic.vault.Pt(150f, 100f), com.arkhins.akashic.vault.Pt(750f, 100f), com.arkhins.akashic.vault.Pt(750f, 500f), com.arkhins.akashic.vault.Pt(150f, 500f))
        shootPart("720-crop-light", DarkMode.LIGHT, 320) {
            com.arkhins.akashic.ui.screens.CropPreview(picture, 900, 600, card, 0, com.arkhins.akashic.ui.components.Tint.ID.color, "Front") {}
        }
        shootPart("721-crop-turned-light", DarkMode.LIGHT, 620) {
            com.arkhins.akashic.ui.screens.CropPreview(picture, 900, 600, com.arkhins.akashic.vault.DocPhoto.turnBack(card), 1, com.arkhins.akashic.ui.components.Tint.ID.color, "Front") {}
        }
        shootPart("722-crop-turned-twice-dark", DarkMode.DARK, 320) {
            com.arkhins.akashic.ui.screens.CropPreview(picture, 900, 600, com.arkhins.akashic.vault.DocPhoto.turnBack(com.arkhins.akashic.vault.DocPhoto.turnBack(card)), 2, com.arkhins.akashic.ui.components.Tint.ID.color, "Front") {}
        }

        fun day(y: Int, mo: Int, d: Int) = java.time.LocalDate.of(y, mo, d).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val family = com.arkhins.akashic.vault.IdDocItem(
            kind = com.arkhins.akashic.vault.IdKinds.RATION, number = "330000000001", name = "ZZ MOHAN KUMAR", relation = "ZZ SENTHIL", dob = day(1970, 1, 5),
            address = "12 EXAMPLE STREET, EXAMPLE NAGAR, CHENNAI, TAMIL NADU 600001",
            more = listOf(com.arkhins.akashic.vault.IdField("Card type", "PHH"), com.arkhins.akashic.vault.IdField("Fair price shop", "ZZ001"), com.arkhins.akashic.vault.IdField("Taluk", "EXAMPLE")),
            members = listOf("ZZ MOHAN KUMAR", "ZZ LAKSHMI", "ZZ ARUN", "ZZ PRIYA", "ZZ SENTHIL"),
        )
        shootPart("724-family-card-front", DarkMode.LIGHT, 290) { com.arkhins.akashic.ui.screens.IdRealCard(family, null, false) {} }
        shootPart("725-family-card-back", DarkMode.LIGHT, 290) { com.arkhins.akashic.ui.screens.IdRealCard(family, null, false, turned = true) {} }
        shootPart("726-family-card-plain-front", DarkMode.DARK, 290) {
            com.arkhins.akashic.ui.screens.IdRealCard(family.copy(address = "", more = emptyList(), members = emptyList(), issuer = "Civil Supplies"), null, false) {}
        }

        class Fake(s: com.arkhins.akashic.update.UpdateStage) : com.arkhins.akashic.update.AppUpdater {
            override val stage = kotlinx.coroutines.flow.MutableStateFlow<com.arkhins.akashic.update.UpdateStage?>(s)
            override fun checkNow(onResult: (com.arkhins.akashic.update.UpdateCheckResult) -> Unit) {}
            override fun update() {}
            override fun openInstallSettings() {}
            override fun dismiss() { stage.value = null }
        }
        val info = com.arkhins.akashic.update.UpdateInfo("9.9.0", "## Fixes\n- The crop page turns the picture itself\n- Updates can't be put off", "https://example.com", true)
        try {
            com.arkhins.akashic.update.AppUpdates.updater = Fake(com.arkhins.akashic.update.UpdateStage.Available(info))
            shoot("730-update-needed-light", sampleVault(dark = DarkMode.LIGHT))
            com.arkhins.akashic.update.AppUpdates.updater = Fake(com.arkhins.akashic.update.UpdateStage.Failed(info, "Couldn't reach GitHub: the name didn't resolve (DNS)"))
            shoot("731-update-failed-dark", sampleVault(dark = DarkMode.DARK))
        } finally {
            com.arkhins.akashic.update.AppUpdates.updater = null
        }
    }

    @Test fun renderSkeleton() {
        shootPart("271-skeleton-light", DarkMode.LIGHT, 380) { com.arkhins.akashic.ui.components.SkeletonRows(4, after = 0) }
        shootPart("272-skeleton-dark", DarkMode.DARK, 380) { com.arkhins.akashic.ui.components.SkeletonRows(4, after = 0) }
    }

    @Test fun renderScreens() {
        shoot("01-home-light", sampleVault(dark = DarkMode.LIGHT), heightDp = 1250)
        shoot("02-home-dark", sampleVault(), heightDp = 1250)
        shoot("03-codes-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.CODES })
        shoot("04-vault-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.VAULT }, heightDp = 1100)
        shoot("05-passwords-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.VAULT; it.push(Screen.Category("passwords")) })
        shoot("06-api-view-dark", sampleVault().also { s -> s.push(Screen.ApiKeyView(s.vault.apiKeys.value.first().id)) }, heightDp = 1300)
    }

    @Test fun renderScreens2() {
        shoot("07-recovery-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.Category("recovery")) })
        shoot("08-you-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.YOU }, heightDp = 1400)
        shoot("09-cloud-dark", sampleVault().also { it.push(Screen.Category("cloud")) })
        shoot("10-project-view-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.ProjectView(s.vault.projects.value.first().id)) }, heightDp = 1800)
        shoot("11-edit-code-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EditCode(s.vault.entries.value.first().id)) }, heightDp = 1200)
        shoot("13-github-edit-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EnvEdit(s.vault.envFiles.value.first { it.kind == "github" }.id)) }, heightDp = 1500)
        shoot("14-apikey-new-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.ApiKeyEdit(null)) }, heightDp = 1100)
        shoot("15-env-new-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.EnvEdit(null, "env")) }, heightDp = 1300)
        shoot("16-vercel-new-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.EnvEdit(null, "vercel")) }, heightDp = 1300)
        shoot("17-keystore-new-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.KeystoreAdd()) }, heightDp = 1000)
        shoot("18-firebase-new-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.EnvEdit(null, "firebase")) }, heightDp = 1300)
        shoot("12-unlock-light", sampleVault(dark = DarkMode.LIGHT).also { it.lock() })
    }

    @Test fun renderScreens3() {
        shoot("27-project-tree-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.ProjectView(s.vault.projects.value.first().id)) }, heightDp = 2200)
        shoot("28-repo-view-light", sampleVault(dark = DarkMode.LIGHT).also { s -> val p = s.vault.projects.value.first(); s.push(Screen.RepoView(p.id, p.repos.firstOrNull() ?: p.repo)) }, heightDp = 2200)
        shoot("29-repo-view-dark", sampleVault().also { s -> val p = s.vault.projects.value.first(); s.push(Screen.RepoView(p.id, p.repos.firstOrNull() ?: p.repo)) })
    }

    private val zzJks by lazy {
        com.arkhins.akashic.keystore.KeystoreMaker.make(
            com.arkhins.akashic.keystore.NewKeystore("JKS", "upload", "storepass1", "", com.arkhins.akashic.keystore.KeyType.EC_256, 25, "ZZ Test"),
            1_800_000_000_000,
        )
    }

    private fun keystoreSet(s: AppState): String {
        val b64 = com.arkhins.akashic.vault.Vault.b64(zzJks)
        return s.vault.saveEnv(EnvFile(project = "zz-test/app", environment = "repository", kind = "github", entries = listOf(
            com.arkhins.akashic.vault.EnvEntry(key = "ANDROID_KEYSTORE_BASE64", value = b64),
            com.arkhins.akashic.vault.EnvEntry(key = "ANDROID_KEYSTORE_PASSWORD", value = "storepass1"),
            com.arkhins.akashic.vault.EnvEntry(key = "ANDROID_KEY_ALIAS", value = "upload"),
            com.arkhins.akashic.vault.EnvEntry(key = "ANDROID_KEY_PASSWORD", value = "storepass1"),
            com.arkhins.akashic.vault.EnvEntry(key = "GOOGLE_SERVICES_JSON", value = "{\n  \"project_info\": { \"project_id\": \"zz-test\" },\n  \"client\": []\n}"),
        ))).id
    }

    @Test fun renderScreens6() {
        shoot("36-github-edit-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EnvEdit(keystoreSet(s), "github")) }, heightDp = 2600)
        shoot("37-github-new-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EnvEdit(null, "github")) }, heightDp = 1500)
        shoot("38-github-view-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EnvView(keystoreSet(s))) }, heightDp = 1500)
    }

    @Test fun renderScreens5() {
        fun web(s: AppState, env: String, vararg kv: Pair<String, String>) = s.vault.saveEnv(EnvFile(project = "zz-web", environment = env, kind = "vercel",
            entries = kv.map { com.arkhins.akashic.vault.EnvEntry(key = it.first, value = it.second, targets = listOf(com.arkhins.akashic.dev.vercelTarget(env))) })).id
        shoot("33-vercel-production-light", sampleVault(dark = DarkMode.LIGHT).also { s ->
            val id = web(s, "production", "DATABASE_URL" to "postgres://zz/prod", "NEXT_PUBLIC_URL" to "https://zz.test", "ZZ_FLAG" to "1")
            web(s, "preview", "DATABASE_URL" to "postgres://zz/preview", "NEXT_PUBLIC_URL" to "https://zz.test", "ZZ_FLAG" to "1")
            web(s, "development", "ZZ_FLAG" to "1")
            s.push(Screen.EnvView(id))
        }, heightDp = 1700)
        shoot("34-vercel-mixed-light", sampleVault(dark = DarkMode.LIGHT).also { s ->
            val id = s.vault.saveEnv(EnvFile(project = "zz-old", environment = "", kind = "vercel", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry(key = "DATABASE_URL", value = "postgres://zz"),
                com.arkhins.akashic.vault.EnvEntry(key = "API_URL", value = "https://zz.test", targets = listOf("production")),
            ))).id
            s.push(Screen.EnvView(id))
        }, heightDp = 1900)
        shoot("35-github-env-dark", sampleVault().also { s -> s.push(Screen.EnvView(keystoreSet(s))) }, heightDp = 2300)
    }

    /** A site saved several ways, for the Passwords folders: two copies of one account, a second account, and its 2FA code. */
    private fun zzSite(s: AppState): String {
        fun l(url: String, user: String, pw: String = "zz-Shared-pass-1", name: String = "", totp: String = "", passkey: Boolean = false) =
            s.vault.saveLogin(LoginItem(name = name, url = url, username = user, password = pw, totp = totp, passkey = passkey))
        l("https://www.zzshop.in/signin", "zz-one@test.example", totp = "JBSWY3DPEHPK3PXP")
        l("https://zzshop.com", "zz-one@test.example")
        l("android://zz==@com.zzshop.android/", "zz-two@test.example", passkey = true)
        l("https://zzmail.example", "zz-one@test.example", name = "ZZ Mail")
        s.vault.add(listOf(OtpDraft("Zzshop", "zz-one@test.example", "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP")))
        return "zzshop"
    }

    @Test fun renderScreens7() {
        shoot("39-passwords-sites-light", sampleVault(dark = DarkMode.LIGHT).also { s -> zzSite(s); s.tab = Tab.VAULT; s.push(Screen.Category("passwords")) }, heightDp = 1200)
        shoot("40-passwords-rows-dark", sampleVault().also { s -> zzSite(s); s.settings.update { it.copy(listRows = it.listRows + "passwords") }; s.push(Screen.Category("passwords")) }, heightDp = 1100)
        shoot("41-site-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.Site(zzSite(s))) }, heightDp = 1300)
        shoot("42-site-dark", sampleVault().also { s -> s.push(Screen.Site(zzSite(s))) }, heightDp = 1300)
        shoot("43-login-reused-light", sampleVault(dark = DarkMode.LIGHT).also { s -> zzSite(s); s.push(Screen.LoginDetail(s.vault.logins.value.first { it.name == "ZZ Mail" }.id)) }, heightDp = 1000)
        shoot("44-login-edit-light", sampleVault(dark = DarkMode.LIGHT).also { s -> zzSite(s); s.push(Screen.LoginEdit(s.vault.logins.value.first { it.name == "ZZ Mail" }.id)) }, heightDp = 1500)
    }

    @Test fun renderScreens8() {
        shoot("45-github-edit-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EnvEdit(keystoreSet(s), "github")) }, heightDp = 1500)
        shoot("46-github-edit-dark", sampleVault().also { s -> s.push(Screen.EnvEdit(s.vault.envFiles.value.first { it.kind == "github" && it.projectId.isNotEmpty() }.id)) }, heightDp = 1300)
        shoot("47-firebase-edit-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EnvEdit(s.vault.envFiles.value.first { it.kind == "firebase" }.id)) }, heightDp = 1500)
        shoot("48-vercel-new-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.EnvEdit(null, "vercel")) }, heightDp = 1200)
        shoot("49-env-new-light", sampleVault(dark = DarkMode.LIGHT).also { it.push(Screen.EnvEdit(null, "env")) }, heightDp = 1000)
    }

    /** The settings, account and form pages rebuilt in the card look. */
    @Test fun renderScreens9() {
        fun light() = sampleVault(dark = DarkMode.LIGHT)
        shoot("50-appearance-light", light().also { it.push(Screen.Appearance) }, heightDp = 1000)
        shoot("51-security-dark", sampleVault().also { it.push(Screen.Security) }, heightDp = 1000)
        shoot("52-master-password-light", light().also { it.push(Screen.ChangePassword) })
        shoot("53-recovery-kit-light", light().also { it.push(Screen.RecoveryKit) })
        shoot("54-backup-light", light().also { it.push(Screen.Backup) })
        shoot("55-add-code-light", light().also { it.push(Screen.AddManual) })
        shoot("56-import-codes-light", light().also { it.push(Screen.Import) })
        shoot("57-import-logins-dark", sampleVault().also { it.push(Screen.ImportLogins) })
        shoot("58-login-new-light", light().also { it.push(Screen.LoginEdit(null)) }, heightDp = 1000)
        shoot("59-apikey-edit-light", light().also { s -> s.push(Screen.ApiKeyEdit(s.vault.apiKeys.value.first { it.keyId.isNotBlank() }.id)) }, heightDp = 1200)
        shoot("60-project-edit-light", light().also { s -> s.push(Screen.ProjectEdit(s.vault.projects.value.first().id)) })
        shoot("61-keystore-create-light", light().also { it.push(Screen.KeystoreCreate()) }, heightDp = 1500)
        shoot("62-keystore-add-light", light().also { it.push(Screen.KeystoreAdd()) })
        shoot("63-account-light", light().also { it.push(Screen.Account) })
        shoot("64-setup-light", AppState(FakePlatform(MemoryStore(), true)).also { s -> s.settings.update { it.copy(darkMode = DarkMode.LIGHT) } })
        shoot("65-github-light", light().also { it.push(Screen.GitHub) })
        // A code's own page: one with recovery codes saved, one without.
        shoot("66-code-view-light", light().also { s -> s.push(Screen.CodeView(s.vault.entries.value.first { it.backupCodes.isNotEmpty() }.id)) }, heightDp = 1500)
        shoot("67-code-view-dark", sampleVault().also { s -> s.push(Screen.CodeView(s.vault.entries.value.first { it.backupCodes.isEmpty() }.id)) })
        // A google-services.json kept whole, shown as a compact tree.
        shoot("69-firebase-json-light", light().also { s ->
            val json = """{"project_info":{"project_number":"123456789012","project_id":"zz-test","storage_bucket":"zz-test.firebasestorage.app"},"client":[{"client_info":{"mobilesdk_app_id":"1:123456789012:android:aaaabbbbccccdddd","android_client_info":{"package_name":"com.zz.test"}},"oauth_client":[],"api_key":[{"current_key":"AIzaZZtestkey0000000000000000000000000"}],"services":{"appinvite_service":{"other_platform_oauth_client":[]}}}],"configuration_version":"1"}"""
            val id = s.vault.saveEnv(EnvFile(project = "zz-test", environment = "android", kind = "firebase", source = json,
                entries = com.arkhins.akashic.dev.FirebaseConfig.parseGoogleServices(json))).id
            s.push(Screen.EnvView(id))
        }, heightDp = 2600)
        // A project with two repos: keys are compared inside each repo, and a problem names the place to open.
        shoot("70-project-keys-light", light().also { s ->
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ", repos = listOf("zz/laps", "zz/sports")))
            fun en(k: String, v: String, vararg t: String) = com.arkhins.akashic.vault.EnvEntry(key = k, value = v, targets = t.toList())
            s.vault.saveEnv(EnvFile(project = "zz", environment = "production", kind = "vercel", projectId = p.id, repo = "zz/laps", entries = listOf(en("API_URL", "https://zz.test", "production"), en("ZZ_SECRET", "one", "production"))))
            s.vault.saveEnv(EnvFile(project = "zz", environment = "prod", kind = "env", projectId = p.id, repo = "zz/laps", entries = listOf(en("API_URL", "https://zz.test"), en("ZZ_SECRET", "two"), en("LAPS_ONLY", "1"))))
            s.vault.saveEnv(EnvFile(project = "zz", environment = "prod", kind = "env", projectId = p.id, repo = "zz/sports", entries = listOf(en("SPORTS_BRANCH", "main"))))
            s.push(Screen.ProjectView(p.id))
        }, heightDp = 1900)
        shoot("71-keystore-view-light", light().also { s -> s.push(Screen.KeystoreView(s.vault.keystores.value.first { it.name == "Play upload key" }.id)) }, heightDp = 2300)
        shoot("72-keystore-view-dark", sampleVault().also { s -> s.push(Screen.KeystoreView(s.vault.keystores.value.first { it.name == "Release key" }.id)) }, heightDp = 2300)
        shoot("73-api-view-light", light().also { s -> s.push(Screen.ApiKeyView(s.vault.apiKeys.value.first { it.name == "Stripe test" }.id)) }, heightDp = 1300)
        shoot("74-vault-dark", sampleVault().also { s -> s.tab = Tab.VAULT }, heightDp = 1300)
        shoot("75-cat-api-light", light().also { it.push(Screen.Category("api")) })
        shoot("76-cat-env-light", light().also { it.push(Screen.Category("env")) })
        shoot("77-cat-keystores-dark", sampleVault().also { it.push(Screen.Category("keystores")) })
        shoot("78-cat-projects-light", light().also { it.push(Screen.Category("projects")) })
        shoot("79-env-file-light", light().also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.kind == "env" && it.environment == "dev" }.id)) }, heightDp = 1500)
        shoot("80-windows-view-light", light().also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.kind == "windows" }.id)) }, heightDp = 1500)
        shoot("81-github-import-light", light().also { it.push(Screen.GitHubImport) })
        // GitHub: the ways to sign in on a phone and on a computer, then signed in with a fake token.
        fun github(phone: Boolean, scopes: String = "repo, read:org") = AppState(FakePlatform(MemoryStore(), phone, FakeGitHub(scopes))).also { s ->
            s.settings.update { it.copy(darkMode = DarkMode.LIGHT) }
            runBlocking { s.vault.create("correct horse battery".toCharArray()) }
            s.setupInProgress = false
        }
        shoot("82-github-connect-phone-light", github(true).also { it.push(Screen.GitHub) })
        shoot("83-github-connect-pc-light", github(false).also { it.push(Screen.GitHub) })
        shoot("84-github-signed-in-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            s.push(Screen.GitHub)
        })
        shoot("86-github-public-only-light", github(true, "public_repo").also { s ->
            runBlocking { s.github.signInWithToken("ghp_zzzzzzzzzzzzzzzzzzzzzzzz") }
            s.push(Screen.GitHub)
        })
        shoot("87-github-import-private-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            s.push(Screen.GitHubImport)
        })
        shoot("88-github-repos-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app", "zz-org/zz-api")))
            s.push(Screen.GitHubRepos)
        })
        shoot("90-github-repo-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app")))
            s.push(Screen.GitHubRepoView("zz-tester/zz-app"))
        })
        shoot("91-project-repo-suggest-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app", "zz-tester/")))
            s.push(Screen.ProjectEdit(p.id))
        })
        shoot("96-firebase-app-icons-light", github(true).also { s ->
            val png = org.jetbrains.skia.Surface.makeRasterN32Premul(64, 64).let { surf ->
                surf.canvas.clear(0xFFE8304F.toInt())
                surf.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
            val icon = s.vault.saveIcon(png, "zz alpha")
            val set = s.vault.saveEnv(EnvFile(project = "zz-firebase", environment = "android", kind = "firebase", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("projectId", "zz-firebase", secret = false),
                com.arkhins.akashic.vault.EnvEntry("appId.com.zz.app", "1:100:android:aa11", secret = false),
                com.arkhins.akashic.vault.EnvEntry("appId.com.zz.app.alpha", "1:100:android:bb22", secret = false),
                com.arkhins.akashic.vault.EnvEntry("appId.com.zz.app.beta", "1:100:android:cc33", secret = false),
            ), appIcons = mapOf("com.zz.app.alpha" to icon.id)))
            s.push(Screen.EnvView(set.id))
        }, heightDp = 1300)
        shoot("97-vercel-set-sync-light", github(true).also { s ->
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            val e = { k: String, v: String -> com.arkhins.akashic.vault.EnvEntry(k, v) }
            val r = { k: String, v: String? -> com.arkhins.akashic.vault.RemoteValue(k, v, "id", v == null, listOf("production")) }
            val set = s.vault.saveEnv(EnvFile(project = "zz-app", environment = "production", kind = "vercel", entries = listOf(
                e("ZZ_API_URL", "https://api.zz.dev"), e("ZZ_DB_URL", "postgres://zz-mine"), e("ZZ_STRIPE_KEY", "sk_zz"), e("ZZ_OLD_FLAG", "1"), e("ZZ_NEW_HERE", "n"),
            ), synced = com.arkhins.akashic.vault.RemoteCopy(com.arkhins.akashic.platform.nowMillis() - 3_600_000, listOf(
                r("ZZ_API_URL", "https://api.zz.dev"), r("ZZ_DB_URL", "postgres://zz-old"), r("ZZ_STRIPE_KEY", "sk_zz"), r("ZZ_OLD_FLAG", "1"),
            ))))
            s.push(Screen.EnvView(set.id))
        }, heightDp = 1500)
        shoot("98-vercel-project-vars-light", github(true).also { s ->
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app")))
            s.vault.saveEnv(EnvFile(project = "zz-app", environment = "production", kind = "vercel", projectId = p.id, entries = listOf(com.arkhins.akashic.vault.EnvEntry("ZZ_API_URL", "x"))))
            s.push(Screen.VercelProjectView("prj_zz1", "zz-app"))
        }, heightDp = 1500)
        shoot("99-project-vercel-suggest-light", github(true).also { s ->
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app")))
            s.push(Screen.ProjectView(p.id))
        }, heightDp = 1300)
        fun apps(s: com.arkhins.akashic.ui.AppState): com.arkhins.akashic.vault.ProjectItem {
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(
                name = "ZZ Group", vercel = listOf("zz-app"),
                apps = listOf(
                    com.arkhins.akashic.vault.ProjectApp("zz-site", "zz-site", "zz-tester/zz-app", vercel = listOf("zz-app")),
                    com.arkhins.akashic.vault.ProjectApp("zz-api", "zz-api", "zz-tester/zz-api"),
                    com.arkhins.akashic.vault.ProjectApp("zz-tool", "zz-tool"),
                ),
            ).withRepos(listOf("zz-tester/zz-app", "zz-tester/zz-api")))
            val e = listOf(com.arkhins.akashic.vault.EnvEntry(key = "ZZ_API_URL", value = "https://zz.example", secret = false))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-app", environment = "production", entries = e, kind = "vercel", projectId = p.id, repo = "zz-tester/zz-app"))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-tester/zz-app", environment = "repository", entries = e, kind = "github", projectId = p.id))
            // Named its own way but linked to the same Vercel project: shows once, under zz-app.
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "ZZ Main", environment = "preview", entries = e, kind = "vercel", projectId = p.id, repo = "zz-tester/zz-app", remoteId = "prj_zz1"))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-app-fb", environment = "android", entries = e, kind = "firebase", projectId = p.id, repo = "zz-tester/zz-app"))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-site", environment = "prod", entries = e, kind = "env", projectId = p.id, repo = "zz-tester/zz-app"))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-api", environment = "dev", entries = e, kind = "env", projectId = p.id, repo = "zz-tester/zz-api"))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-shared", environment = "prod", entries = e, kind = "env", projectId = p.id))
            return p
        }
        shoot("108-project-apps-light", github(true).also { s -> val p = apps(s); s.push(Screen.ProjectView(p.id)) }, heightDp = 1500)
        shoot("109-app-view-light", github(true).also { s -> val p = apps(s); s.push(Screen.RepoView(p.id, "zz-site")) }, heightDp = 1500)
        // A Vercel project that was there and then deleted: kept on record, with its saved values as the copy.
        fun gone(s: com.arkhins.akashic.ui.AppState): com.arkhins.akashic.vault.ProjectItem {
            zzSiteDeleted = false
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz"); s.vercel.refreshProjects() }
            zzSiteDeleted = true
            runBlocking { s.vercel.refreshProjects() }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(
                name = "ZZ Group",
                apps = listOf(
                    com.arkhins.akashic.vault.ProjectApp("zz-site", "zz-site", "zz-tester/zz-site", vercel = listOf("zz-site")),
                    com.arkhins.akashic.vault.ProjectApp("zz-app", "zz-app", "zz-tester/zz-app", vercel = listOf("zz-app")),
                ),
            ).withRepos(listOf("zz-tester/zz-site", "zz-tester/zz-app")))
            fun e(n: Int) = (1..n).map { com.arkhins.akashic.vault.EnvEntry(key = "ZZ_KEY_$it", value = "zz-value-$it", secret = it > 1) }
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-site", environment = "production", entries = e(5), kind = "vercel", projectId = p.id, repo = "zz-tester/zz-site", remoteId = "prj_zz2"))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-site", environment = "preview", entries = e(3), kind = "vercel", projectId = p.id, repo = "zz-tester/zz-site", remoteId = "prj_zz2"))
            s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = "zz-app", environment = "production", entries = e(2), kind = "vercel", projectId = p.id, repo = "zz-tester/zz-app", remoteId = "prj_zz1"))
            return p
        }
        try {
            shoot("110-vercel-gone-light", github(true).also { s -> gone(s); s.push(Screen.VercelProjectView("prj_zz2", "zz-site")) }, heightDp = 1300)
            shoot("111-app-gone-light", github(true).also { s -> val p = gone(s); s.push(Screen.RepoView(p.id, "zz-site")) }, heightDp = 1300)
            shoot("112-checkup-gone-light", github(true).also { s -> gone(s); s.push(Screen.Checkup) }, heightDp = 1100)
            shoot("113-home-gone-light", github(true).also { s -> gone(s) }, heightDp = 1100)
            shoot("114-vercel-list-gone-light", github(true).also { s -> gone(s); s.push(Screen.Vercel) }, heightDp = 1100)
            shoot("115-set-gone-light", github(true).also { s -> gone(s); s.push(Screen.EnvView(s.vault.envFiles.value.first { it.remoteId == "prj_zz2" }.id)) }, heightDp = 1100)
        } finally { zzSiteDeleted = false }
        // The start pages: one card per real place, with its environments inside it.
        fun cloud(s: com.arkhins.akashic.ui.AppState) {
            fun e(n: Int, secret: Boolean = true) = (1..n).map { com.arkhins.akashic.vault.EnvEntry(key = "ZZ_KEY_$it", value = "zz-value-$it", secret = secret) }
            fun set(project: String, env: String, kind: String, n: Int) = s.vault.saveEnv(com.arkhins.akashic.vault.EnvFile(project = project, environment = env, entries = e(n), kind = kind))
            set("zz-tester/zz-api", "repository", "github", 2); set("zz-tester/zz-laps", "repository", "github", 5); set("zz-tester/zz-laps", "production", "github", 3)
            set("zz-tester/zz-sports", "repository", "github", 5)
            set("zz-laps", "production", "vercel", 7); set("zz-laps", "preview", "vercel", 7)
            set("zz-sports", "production", "vercel", 5); set("zz-sports", "preview", "vercel", 5); set("zz-study", "production", "vercel", 2)
            set("zz-laps-fb", "android", "firebase", 9); set("zz-sports-fb", "android", "firebase", 9); set("zz-sports-fb", "web", "firebase", 6)
        }
        shoot("116-cloud-places-rows-light", github(true).also { s -> cloud(s); s.settings.update { it.copy(listRows = it.listRows + "cloud") }; s.push(Screen.Category("cloud")) }, heightDp = 1500)
        shoot("117-cloud-places-tiles-light", github(true).also { s -> cloud(s); s.settings.update { it.copy(listRows = it.listRows - "cloud") }; s.push(Screen.Category("cloud")) }, heightDp = 2100)
        shoot("118-cloud-places-vercel-light", github(true).also { s -> cloud(s); s.settings.update { it.copy(listRows = it.listRows + "cloud") }; s.push(Screen.Category("cloud", "vercel")) }, heightDp = 900)
        shoot("119-home-projects-light", github(true).also { s -> apps(s) }, heightDp = 1250)
        shoot("120-vault-kinds-light", github(true).also { s -> apps(s); s.tab = com.arkhins.akashic.ui.Tab.VAULT }, heightDp = 1100)
        shoot("121-projects-list-light", github(true).also { s -> apps(s); s.push(Screen.Category("projects")) }, heightDp = 900)
        // You: the account, what it's connected to, and the settings; GitHub and Vercel said the same way.
        fun connected(s: com.arkhins.akashic.ui.AppState) {
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli"); s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
        }
        shoot("122-you-connected-light", github(true).also { s -> connected(s); s.tab = com.arkhins.akashic.ui.Tab.YOU }, heightDp = 1400)
        shoot("123-github-account-light", github(true).also { s -> connected(s); apps(s); s.push(Screen.GitHub) }, heightDp = 1100)
        shoot("124-account-connected-light", github(true).also { s -> connected(s); s.push(Screen.Account) }, heightDp = 900)
        shoot("107-project-hosting-light", github(true).also { s ->
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App", vercel = listOf("zz-app")).withRepos(listOf("zz-tester/zz-app")))
            s.push(Screen.ProjectView(p.id))
        }, heightDp = 1300)
        shoot("100-repo-vercel-connected-light", github(true).also { s ->
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App", vercel = listOf("zz-app")).withRepos(listOf("zz-tester/zz-app")))
            s.push(Screen.RepoView(p.id, "zz-tester/zz-app"))
        }, heightDp = 1300)
        shoot("92-vercel-projects-light", github(true).also { s ->
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            s.push(Screen.Vercel)
        })
        shoot("93-vercel-project-light", github(true).also { s ->
            runBlocking { s.vercel.signInWithToken("zzVercelTokenzzzzzzzzzzzz") }
            s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app")))
            s.push(Screen.VercelProjectView("prj_zz1", "zz-app"))
        }, heightDp = 1500)
        shoot("94-vercel-connect-phone-light", github(true).also { s -> s.push(Screen.Vercel) })
        shoot("95-github-set-simple-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz") }
            val set = s.vault.saveEnv(EnvFile(project = "zz-tester/zz-app", environment = "repository", kind = "github", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("ZZ_SECRET", "x"), com.arkhins.akashic.vault.EnvEntry("ZZ_NEW", "y"), com.arkhins.akashic.vault.EnvEntry("ZZ_MODE", "test", secret = false))))
            s.push(Screen.EnvView(set.id))
        }, heightDp = 1500)
        shoot("89-github-import-any-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app")))
            s.push(Screen.GitHubImport)
        })
        shoot("85-github-set-actions-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz") }
            val set = s.vault.saveEnv(EnvFile(project = "zz/app", environment = "repository", kind = "github", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("ZZ_SECRET", "x"), com.arkhins.akashic.vault.EnvEntry("ZZ_MODE", "test", secret = false))))
            s.push(Screen.EnvView(set.id))
        }, heightDp = 1400)
        shoot("101-github-repo-checks-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app")))
            s.vault.saveEnv(EnvFile(project = "zz-tester/zz-app", environment = "repository", kind = "github", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("ZZ_SECRET", "sk_live_zz_leaked_123"), com.arkhins.akashic.vault.EnvEntry("ZZ_MODE", "test", secret = false)),
                synced = com.arkhins.akashic.vault.RemoteCopy(1, listOf(com.arkhins.akashic.vault.RemoteValue("ZZ_SECRET", "sk_live_zz_leaked_123", "ZZ_SECRET", true, stamp = "2026-12-01T00:00:00Z"), com.arkhins.akashic.vault.RemoteValue("ZZ_MODE", "test", "ZZ_MODE")))))
            s.push(Screen.GitHubRepoView("zz-tester/zz-app"))
        }, heightDp = 2300)
        shoot("102-github-set-changed-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz") }
            val set = s.vault.saveEnv(EnvFile(project = "zz-tester/zz-app", environment = "repository", kind = "github", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("ZZ_SECRET", "x"), com.arkhins.akashic.vault.EnvEntry("ZZ_ONLY_THERE", ""), com.arkhins.akashic.vault.EnvEntry("ZZ_MODE", "test", secret = false)),
                synced = com.arkhins.akashic.vault.RemoteCopy(com.arkhins.akashic.platform.nowMillis() - 86_400_000, listOf(
                    com.arkhins.akashic.vault.RemoteValue("ZZ_SECRET", "x", "ZZ_SECRET", true, stamp = "2026-11-01T00:00:00Z"),
                    com.arkhins.akashic.vault.RemoteValue("ZZ_ONLY_THERE", "", "ZZ_ONLY_THERE", true, stamp = "2026-12-06T00:00:00Z"),
                    com.arkhins.akashic.vault.RemoteValue("ZZ_MODE", "test", "ZZ_MODE")))))
            s.push(Screen.EnvView(set.id))
        }, heightDp = 1700)
        shoot("103-github-keys-light", github(true).also { s ->
            runBlocking { s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli") }
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ laptop key", key = "private", keyId = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIZZzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz zz@laptop"))
            s.push(Screen.GitHubKeys)
        }, heightDp = 1300)
        shoot("104-home-changed-light", github(true).also { s ->
            val r = { k: String, v: String? -> com.arkhins.akashic.vault.RemoteValue(k, v, k, v == null) }
            s.vault.saveEnv(EnvFile(project = "zz-tester/zz-app", environment = "repository", kind = "github", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("ZZ_MODE", "test", secret = false), com.arkhins.akashic.vault.EnvEntry("ZZ_TOKEN", "")),
                synced = com.arkhins.akashic.vault.RemoteCopy(1, listOf(r("ZZ_MODE", "test"), r("ZZ_TOKEN", ""))),
                seen = com.arkhins.akashic.vault.RemoteCopy(2, listOf(r("ZZ_MODE", "live"), r("ZZ_TOKEN", null), r("ZZ_NEW", "n")))))
        }, heightDp = 1300)
        fun linked(s: AppState) {
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ App").withRepos(listOf("zz-tester/zz-app")))
            val e = { k: String, v: String -> com.arkhins.akashic.vault.EnvEntry(k, v) }
            s.vault.saveEnv(EnvFile(project = "zz-tester/zz-app", environment = "repository", kind = "github", projectId = p.id, entries = listOf(
                e("STRIPE_SECRET", "sk_live_zz_1111"), e("API_TOKEN", "tok_zz_new"), e("bad name", "zzzzzzzzzz"))))
            s.vault.saveEnv(EnvFile(project = "zz-app", environment = "production", kind = "vercel", projectId = p.id, entries = listOf(
                e("STRIPE_KEY", "sk_live_zz_1111"), e("API_TOKEN", "tok_zz_old"))))
            s.vault.saveEnv(EnvFile(project = "zz-app", environment = "prod", projectId = p.id, entries = listOf(
                e("STRIPE_KEY", "sk_live_zz_1111"), e("LOCAL_ONLY", "only-here-123"), e("PADDED", "zz-value-1 "))))
        }
        shoot("105-checkup-light", github(true).also { s -> linked(s); s.push(Screen.Checkup) }, heightDp = 1300)
        shoot("105a-links-light", github(true).also { s -> linked(s); s.push(Screen.Links) }, heightDp = 1500)
        shoot("106-set-linked-light", github(true).also { s -> linked(s); s.push(Screen.EnvView(s.vault.envFiles.value.first { it.kind == "vercel" }.id)) }, heightDp = 1300)
        shoot("68-codes-list-light", light().also { s -> s.settings.update { it.copy(codesGrid = false) }; s.tab = Tab.CODES }, heightDp = 1500)
    }

    /** Empty names the vault can fill, a clash in the editor, and Firebase apps with their own names and icons. */
    @Test fun renderMatches() {
        fun e(k: String, v: String, secret: Boolean = true) = com.arkhins.akashic.vault.EnvEntry(k, v, secret = secret)
        fun vault(): AppState = sampleVault(dark = DarkMode.LIGHT).also { s ->
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ Fill"))
            s.vault.saveEnv(EnvFile(project = "ZZ Fill", environment = "prod", projectId = p.id, entries = listOf(
                e("DATABASE_URL", "postgres://zz-prod.example/db"), e("STRIPE_KEY", "sk_live_zz_1111_abcdefgh"), e("API_TOKEN", "tok_zz_prod_0001"))))
            s.vault.saveEnv(EnvFile(project = "ZZ Fill", environment = "dev", projectId = p.id, entries = listOf(e("DATABASE_URL", "postgres://localhost/zz"), e("DEV_ONLY", "zz-dev-value"))))
            s.vault.saveEnv(EnvFile(project = "zz-fill", environment = "production", kind = "vercel", projectId = p.id, entries = listOf(
                e("DATABASE_URL", ""), e("STRIPE_KEY", ""), e("DEV_ONLY", ""), e("API_TOKEN", "tok_zz_other_0002"))))
            s.vault.saveEnv(EnvFile(project = "zz-tester/zz-fill", environment = "repository", kind = "github", projectId = p.id, entries = listOf(e("STRIPE_KEY", ""), e("API_TOKEN", ""))))
            val cfg = listOf(e("projectId", "zz-fire", false), e("storageBucket", "zz-fire.firebasestorage.app", false))
            s.vault.saveEnv(EnvFile(project = "zz-fire", environment = "android", kind = "firebase", projectId = p.id, label = "ZZ Reader", entries = cfg + e("appId", "1:1:android:zz", false)))
            s.vault.saveEnv(EnvFile(project = "zz-fire", environment = "ios", kind = "firebase", projectId = p.id, entries = cfg + e("appId", "1:1:ios:zz", false) + e("bundleId", "com.zz.reader", false)))
            s.vault.saveEnv(EnvFile(project = "zz-fire", environment = "web", kind = "firebase", projectId = p.id, entries = cfg + e("appId", "1:1:web:zz", false)))
        }
        fun id(s: AppState, project: String, env: String) = s.vault.envFiles.value.first { it.project == project && it.environment == env }.id
        shoot("130-fill-vercel-light", vault().also { s -> s.push(Screen.EnvView(id(s, "zz-fill", "production"))) }, heightDp = 1300)
        shoot("131-fill-env-light", vault().also { s -> s.push(Screen.EnvView(id(s, "ZZ Fill", "prod"))) }, heightDp = 1300)
        shoot("132-project-firebase-light", vault().also { s -> s.push(Screen.ProjectView(s.vault.projects.value.first { it.name == "ZZ Fill" }.id)) }, heightDp = 1900)
        shoot("133-firebase-place-light", vault().also { s -> s.push(Screen.PlaceView(s.vault.envFiles.value.filter { it.project == "zz-fire" }.map { it.id })) }, heightDp = 1600)
        shoot("134-edit-clash-light", vault().also { s -> s.push(Screen.EnvEdit(id(s, "zz-fill", "production"), "vercel")) }, heightDp = 1500)
        shoot("135-edit-firebase-light", vault().also { s -> s.push(Screen.EnvEdit(id(s, "zz-fire", "android"), "firebase")) }, heightDp = 1500)
    }

    /** A part of a page on its own, in the app's theme: for what only shows after a tap or with a service signed in. */
    private fun shootPart(name: String, dark: DarkMode, heightDp: Int, widthDp: Int = 412, content: @Composable () -> Unit) {
        val state = sampleVault(dark = dark)
        val density = 2f
        val scene = ImageComposeScene((widthDp * density).toInt(), (heightDp * density).toInt(), Density(density)) {
            com.arkhins.akashic.ui.theme.AkashicTheme(state.settings.state.value, null) {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background).padding(top = 12.dp),
                ) { content() }
            }
        }
        var t = 0L
        repeat(10) { scene.render(t); t += 50_000_000L }
        File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }

    /** The compare table of a set against its service, and a new .env file named after the app it goes in. */
    @Test fun renderCompare() {
        fun e(k: String, v: String, secret: Boolean = true) = com.arkhins.akashic.vault.EnvEntry(k, v, secret = secret)
        fun r(k: String, v: String?) = com.arkhins.akashic.vault.RemoteValue(k, v, "id_$k", v == null, listOf("production"))
        val here = listOf(e("DATABASE_URL", "postgres://zz-prod.example/require"), e("ZZ_SERVICE_ACCOUNT_KEY_FOR_FIREBASE", "zz-account-CnOK"), e("ZZ_NAME_ONLY", ""),
            e("ZZ_ONLY_HERE", "zz-new-value"), e("ZZ_BOTH_CHANGED", "zz-mine-0001"), e("ZZ_REGION", "auto", secret = false))
        val there = listOf(r("DATABASE_URL", null), r("ZZ_SERVICE_ACCOUNT_KEY_FOR_FIREBASE", null), r("ZZ_NAME_ONLY", null), r("ZZ_BOTH_CHANGED", "zz-theirs-0002"),
            r("ZZ_ONLY_THERE", "zz-from-there"), com.arkhins.akashic.vault.RemoteValue("ZZ_REGION", "auto", "id_r", false, listOf("production")))
        val rows = com.arkhins.akashic.dev.RemoteSync.rows(here, null, there, { true })
        val settled = rows.filter { it.key == "DATABASE_URL" || it.key == "ZZ_SERVICE_ACCOUNT_KEY_FOR_FIREBASE" }
        shootPart("140-compare-same-light", DarkMode.LIGHT, 260) { com.arkhins.akashic.ui.screens.CompareTable(settled, "Vercel") }
        // Keys across places: one the hosting lacks, and one kept for this computer, which is no warning.
        val beta = EnvFile(id = "zb", project = "zz-api", environment = "beta", entries = listOf(e("ZZ_NEW_KEY", "zz-1"), e("ZZ_DEMO_DATA", "true").copy(local = true), e("ZZ_URL", "https://zz.test")))
        val hosted = EnvFile(id = "zv", project = "zz-api", environment = "preview", kind = "vercel", entries = listOf(e("ZZ_URL", "https://zz.test").copy(targets = listOf("preview"))))
        // Values of a file with no home: each goes to a place (or two), or stays on this computer.
        val prodFile = EnvFile(id = "zf", project = "zz-api", environment = "prod", projectId = "p1", entries = listOf(
            e("ZZ_STRIPE_KEY", "zz-stripe-0001"), e("ZZ_DEPLOY_TOKEN", "zz-deploy-0002"), e("ZZ_SHARED_SECRET", "zz-shared-0003"), e("PORT", "3000"), e("ZZ_LATER", "zz-later-0004"), e("ZZ_URL", "https://zz.test")))
        val prodHost = EnvFile(id = "zp", project = "zz-api", environment = "production", kind = "vercel", projectId = "p1", entries = listOf(e("ZZ_URL", "https://zz.test").copy(targets = listOf("production"))))
        val prodActions = EnvFile(id = "zg", project = "zz-tester/zz-api", environment = "repository", kind = "github", projectId = "p1", entries = emptyList())
        val where = com.arkhins.akashic.dev.OnlyHere.forFile(prodFile, listOf(prodFile, prodHost, prodActions))!!
        for ((name, dark) in listOf("144-where-values-go-light" to DarkMode.LIGHT, "144a-where-values-go-dark" to DarkMode.DARK)) shootPart(name, dark, 760) {
            val goes = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf("ZZ_STRIPE_KEY" to setOf("zp"), "ZZ_DEPLOY_TOKEN" to setOf("zg"), "ZZ_SHARED_SECRET" to setOf("zp", "zg")) }
            val local = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf("PORT" to true) }
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 20.dp)) { com.arkhins.akashic.ui.screens.WhereRows(where, goes, local, "zp") }
        }
        shootPart("143-keys-local-light", DarkMode.LIGHT, 620) {
            val sets = listOf(beta, hosted)
            val grid = com.arkhins.akashic.dev.KeyMap.grid(com.arkhins.akashic.dev.KeyMap.build(sets), sets)
            androidx.compose.foundation.layout.Column { com.arkhins.akashic.ui.screens.KeyGridCard(grid, grid.rows, sets, {}) {} }
        }
        // The value map with every mark on it: same, hidden, different, another name, missing, only here.
        val mapSets = listOf(
            EnvFile(id = "m1", project = "zz-api", environment = "prod", entries = listOf(e("DATABASE_URL", "postgres://zz-prod.example/one"), e("ZZ_STRIPE_KEY", "zz-stripe-0001"), e("ZZ_API_URL", "https://api.zz.test"),
                e("ZZ_NEW_KEY", "zz-new-0001"), e("PORT", "3000").copy(local = true), e("ZZ_DEPLOY_TOKEN", "zz-deploy-0002"), e("ZZ_REGION", "auto"))),
            EnvFile(id = "m2", project = "zz-api", environment = "beta", entries = listOf(e("DATABASE_URL", "postgres://zz-beta.example/two"), e("ZZ_STRIPE_KEY", "zz-stripe-test"), e("ZZ_REGION", "auto"))),
            EnvFile(id = "m3", project = "zz-api", environment = "", kind = "vercel", entries = listOf(
                e("DATABASE_URL", "postgres://zz-prod.example/OLD").copy(targets = listOf("production")), e("DATABASE_URL", "postgres://zz-beta.example/two").copy(targets = listOf("preview")),
                e("ZZ_STRIPE_KEY", "zz-stripe-0001").copy(targets = listOf("production")), e("ZZ_STRIPE_KEY", "zz-stripe-test").copy(targets = listOf("preview")),
                e("NEXT_PUBLIC_ZZ_API_URL", "https://api.zz.test").copy(targets = listOf("production")), e("ZZ_REGION", "auto").copy(targets = listOf("production", "preview")))),
            EnvFile(id = "m4", project = "zz-tester/zz-api", environment = "repository", kind = "github", entries = listOf(e("ZZ_DEPLOY_TOKEN", ""), e("ZZ_STRIPE_KEY", ""))),
        )
        val map = com.arkhins.akashic.dev.KeyMap.grid(com.arkhins.akashic.dev.KeyMap.build(mapSets), mapSets)
        for ((name, dark) in listOf("149-value-map-light" to DarkMode.LIGHT, "149a-value-map-dark" to DarkMode.DARK)) shootPart(name, dark, 560) {
            androidx.compose.foundation.layout.Column {
                com.arkhins.akashic.ui.screens.KeyGridCard(map, map.rows, mapSets, {}) {}
                com.arkhins.akashic.ui.screens.KeyLegend(map.rows.flatMap { r -> map.columns.map { map.cell(r, it).state } }.toSet())
            }
        }
        shootPart("149b-value-map-key-light", DarkMode.LIGHT, 420) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 20.dp)) {
                com.arkhins.akashic.ui.screens.KeyPlaces(map.rows.first { it.key == "DATABASE_URL" }, map, mapSets) {}
                com.arkhins.akashic.ui.screens.KeyPlaces(map.rows.first { it.key == "ZZ_API_URL" }, map, mapSets) {}
            }
        }
        shootPart("141-compare-mixed-light", DarkMode.LIGHT, 520) { com.arkhins.akashic.ui.screens.CompareTable(rows, "Vercel") }
        shootPart("142-compare-mixed-dark", DarkMode.DARK, 520) { com.arkhins.akashic.ui.screens.CompareTable(rows, "GitHub") }
        fun vault(): AppState = sampleVault(dark = DarkMode.LIGHT).also { s ->
            s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ Suite", repos = listOf("zz-tester/zz-api", "zz-tester/zz-web")))
        }
        shoot("143-new-env-in-app-light", vault().also { s -> s.push(Screen.EnvEdit(null, "env", s.vault.projects.value.first { it.name == "ZZ Suite" }.id, "zz-tester/zz-api")) }, heightDp = 1000)
        shoot("144-new-env-in-project-light", vault().also { s -> s.push(Screen.EnvEdit(null, "env", s.vault.projects.value.first { it.name == "ZZ Suite" }.id)) }, heightDp = 1000)
        shoot("145-checkup-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.Checkup) }, heightDp = 1500)
        // A .env file with values its hosting doesn't hold, from both sides, and one value marked local.
        fun pair(): AppState = sampleVault(dark = DarkMode.LIGHT).also { s ->
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ Only"))
            s.vault.saveEnv(EnvFile(project = "ZZ Only", environment = "prod", projectId = p.id, entries = listOf(
                e("DATABASE_URL", "postgres://zz-prod.example/db"), e("ZZ_NEW_KEY", "zz-new-0001"), e("PORT", "3000"), e("ZZ_SAID_LOCAL", "zz-mine").copy(local = true))))
            s.vault.saveEnv(EnvFile(project = "zz-only", environment = "production", kind = "vercel", projectId = p.id, entries = listOf(e("DATABASE_URL", "postgres://zz-prod.example/db").copy(targets = listOf("production")))))
        }
        shoot("146-only-here-file-light", pair().also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.project == "ZZ Only" }.id)) }, heightDp = 1200)
        shoot("147-only-here-place-light", pair().also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.project == "zz-only" }.id)) }, heightDp = 1200)
        shoot("148-only-here-checkup-light", pair().also { s -> s.push(Screen.Checkup) }, heightDp = 1200)
        shoot("148a-project-map-link-light", pair().also { s -> s.push(Screen.ProjectView(s.vault.projects.value.first { it.name == "ZZ Only" }.id)) }, heightDp = 1300)
        shoot("148b-value-map-page-light", pair().also { s -> val p = s.vault.projects.value.first { it.name == "ZZ Only" }; s.push(Screen.KeyMapView(s.vault.envFiles.value.filter { it.projectId == p.id }.map { it.id }, p.name, p.id)) }, heightDp = 1100)
        // A value changed here shows on the tile, and the compare pull-up says what differs and when.
        val hour = 3_600_000L
        val nowMs = System.currentTimeMillis()
        fun rv(k: String, v: String?, agoMs: Long, iso: Boolean = false) = com.arkhins.akashic.vault.RemoteValue(k, v, "id_$k", v == null, listOf("production"),
            if (iso) java.time.Instant.ofEpochMilli(nowMs - agoMs).toString() else (nowMs - agoMs).toString())
        fun synced(): AppState = sampleVault(dark = DarkMode.LIGHT).also { s ->
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ Sync", vercel = listOf("zz-sync")))
            val base = listOf(rv("DATABASE_URL", "postgres://zz-prod.example/db", 90 * 24 * hour), rv("ZZ_API_KEY", "zz-key-0001", 30 * 24 * hour), rv("ZZ_TOKEN", "zz-token-0001", 9 * 24 * hour),
                rv("ZZ_WEBHOOK", "zz-hook-0001", 9 * 24 * hour), rv("ZZ_OLD", "zz-old-0001", 60 * 24 * hour))
            val there = listOf(base[0], base[1], rv("ZZ_TOKEN", "zz-token-0002", 3 * hour), rv("ZZ_WEBHOOK", "zz-hook-0002", 26 * hour), base[4], rv("ZZ_NEW_THERE", null, 20 * 60_000L))
            val made = s.vault.saveEnv(EnvFile(project = "zz-sync", environment = "production", kind = "vercel", projectId = p.id, synced = com.arkhins.akashic.vault.RemoteCopy(nowMs - 2 * 24 * hour, base),
                seen = com.arkhins.akashic.vault.RemoteCopy(nowMs - 5 * 60_000L, there), entries = base.map { e(it.key, it.value!!).copy(targets = listOf("production")) }))
            // Changed here: one alone, one that also changed there; one taken out.
            s.vault.saveEnv(made.copy(entries = made.entries.filter { it.key != "ZZ_OLD" }.map { if (it.key == "ZZ_API_KEY") it.copy(value = "zz-key-0002") else if (it.key == "ZZ_WEBHOOK") it.copy(value = "zz-hook-mine") else it }))
            s.vault.saveEnv(EnvFile(project = "zz-sync", environment = "preview", kind = "vercel", projectId = p.id, synced = com.arkhins.akashic.vault.RemoteCopy(nowMs - 2 * 24 * hour, base.take(2)),
                seen = com.arkhins.akashic.vault.RemoteCopy(nowMs - 5 * 60_000L, base.take(2)), entries = base.take(2).map { e(it.key, it.value!!).copy(targets = listOf("preview")) }))
        }
        shoot("149-tiles-changed-here-light", synced().also { s -> s.push(Screen.ProjectView(s.vault.projects.value.first { it.name == "ZZ Sync" }.id)) }, heightDp = 1300)
        synced().also { s ->
            val set = s.vault.envFiles.value.first { it.project == "zz-sync" && it.environment == "production" }
            val rows = com.arkhins.akashic.dev.RemoteSync.rows(set.entries, set.synced, set.seen!!.values)
            fun body(dark: DarkMode, name: String) = shootPart(name, dark, 1100) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) {
                    com.arkhins.akashic.ui.screens.CompareBody(set, "Vercel", rows, "Checked 5 min ago · Synced 2 days ago")
                }
            }
            body(DarkMode.LIGHT, "149a-compare-pullup-light"); body(DarkMode.DARK, "149b-compare-pullup-dark")
            shootPart("149d-compare-full-values-light", DarkMode.LIGHT, 1500) {
                androidx.compose.runtime.CompositionLocalProvider(com.arkhins.akashic.ui.screens.LocalValueView provides com.arkhins.akashic.vault.SettingsStore.VALUES_ALL) {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) {
                        com.arkhins.akashic.ui.screens.CompareBody(set, "Vercel", rows, "Checked 5 min ago · Synced 2 days ago")
                    }
                }
            }
            val same = s.vault.envFiles.value.first { it.environment == "preview" && it.project == "zz-sync" }
            shootPart("149c-compare-pullup-same-light", DarkMode.LIGHT, 320) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) {
                    com.arkhins.akashic.ui.screens.CompareBody(same, "Vercel", com.arkhins.akashic.dev.RemoteSync.rows(same.entries, same.synced, same.seen!!.values), "Checked 5 min ago · Synced 2 days ago")
                }
            }
        }
    }

    /** Neon and Supabase: the sign-in, the projects, and one project with what the vault holds of it. */
    @Test fun renderDatabases() {
        fun e(k: String, v: String, secret: Boolean = true) = com.arkhins.akashic.vault.EnvEntry(k, v, secret = secret)
        fun base(): AppState = AppState(FakePlatform(MemoryStore(), true, DatabasesTest.FakeDb())).also { s ->
            s.settings.update { it.copy(theme = ThemeId.IRIS, darkMode = DarkMode.LIGHT) }
            runBlocking { s.vault.create("correct horse battery".toCharArray()) }
            s.setupInProgress = false
        }
        fun connected(): AppState = base().also { s ->
            runBlocking { s.neon.signIn(DatabasesTest.NEON_KEY); s.supabase.signIn(DatabasesTest.SUPA_TOKEN) }
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ Suite", repos = listOf("zz-tester/zz-api")))
            // One set holds the password from before a reset, one the current string, one an old Supabase key.
            s.vault.saveEnv(EnvFile(project = "zz-api", environment = "prod", projectId = p.id, entries = listOf(
                e("DATABASE_URL", DatabasesTest.POOLED.replace("zzNEW%40pass", "zzOLD0001")),
                e("SUPABASE_SERVICE_ROLE_KEY", DatabasesTest.jwt("service_role", "zzsigServiceOld0000")), e("ZZ_STRIPE_KEY", "zz-stripe-0001"))))
            s.vault.saveEnv(EnvFile(project = "zz-web", environment = "production", kind = "vercel", projectId = p.id, entries = listOf(
                e("DATABASE_URL", DatabasesTest.DIRECT).copy(targets = listOf("production")),
                e("NEXT_PUBLIC_SUPABASE_URL", "https://${DatabasesTest.REF}.supabase.co").copy(targets = listOf("production")),
                e("NEXT_PUBLIC_SUPABASE_ANON_KEY", DatabasesTest.ANON).copy(targets = listOf("production")))))
        }
        fun saved(): AppState = connected().also { s ->
            val old = DatabasesTest.POOLED.replace("zzNEW%40pass", "zzOLD0001") to DatabasesTest.DIRECT.replace("zzNEW%40pass", "zzOLD0001")
            s.vault.saveEnv(EnvFile(project = "zz-db", environment = "main", kind = "other", service = "Neon", projectId = s.vault.projects.value.first().id,
                remoteId = com.arkhins.akashic.dev.DbSets.neonId("zz-wind-123456", "br-zz-main"), entries = com.arkhins.akashic.dev.DbSets.neonEntries(old.first, old.second)))
        }
        shoot("150-you-databases-light", connected().also { s -> s.tab = com.arkhins.akashic.ui.Tab.YOU }, heightDp = 1400)
        shoot("151-neon-sign-in-light", base().also { s -> s.push(Screen.Neon) }, heightDp = 900)
        shoot("152-neon-projects-light", connected().also { s -> s.push(Screen.Neon) }, heightDp = 900)
        shoot("153-neon-project-light", connected().also { s -> s.push(Screen.NeonProjectView("zz-wind-123456", "zz-db")) }, heightDp = 2100)
        shoot("154-neon-project-saved-light", saved().also { s -> s.push(Screen.NeonProjectView("zz-wind-123456", "zz-db")) }, heightDp = 2500)
        shoot("155-neon-project-dark", saved().also { s -> s.settings.update { it.copy(darkMode = DarkMode.DARK) }; s.push(Screen.NeonProjectView("zz-wind-123456", "zz-db")) }, heightDp = 2500)
        shoot("156-supabase-sign-in-light", base().also { s -> s.push(Screen.Supabase) }, heightDp = 900)
        shoot("157-supabase-projects-light", connected().also { s -> s.push(Screen.Supabase) }, heightDp = 900)
        shoot("157a-supabase-two-orgs-light", AppState(FakePlatform(MemoryStore(), true, TwoOrgs(DatabasesTest.FakeDb()))).also { s ->
            s.settings.update { it.copy(theme = ThemeId.IRIS, darkMode = DarkMode.LIGHT) }
            runBlocking { s.vault.create("correct horse battery".toCharArray()) }
            s.setupInProgress = false
            // Signed in under the old way, named after the first organization; the page puts that right.
            runBlocking { s.supabase.signIn(DatabasesTest.SUPA_SCOPED) }
            s.push(Screen.Supabase)
        }, heightDp = 1100)
        shoot("158-supabase-project-light", connected().also { s -> s.push(Screen.SupabaseProjectView(DatabasesTest.REF, "zz-base")) }, heightDp = 3000)
        shoot("159-supabase-project-scoped-light", base().also { s -> runBlocking { s.supabase.signIn(DatabasesTest.SUPA_SCOPED) }; s.push(Screen.SupabaseProjectView(DatabasesTest.REF, "zz-base")) }, heightDp = 1900)
        shoot("160-neon-set-light", saved().also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.service == "Neon" }.id)) }, heightDp = 1500)
        shoot("161-account-connected-light", connected().also { s -> s.push(Screen.Account) }, heightDp = 1000)
        // Looking inside: tables, one table, a long table, storage and a bucket.
        val neonDb = com.arkhins.akashic.sync.DbSource.Neon("zz-wind-123456", "br-zz-main", "neondb", "neondb_owner")
        shoot("162-db-table-light", connected().also { s -> s.push(Screen.DbTableView(neonDb, "Neon · neondb", "public", "zz_users")) }, heightDp = 900)
        shoot("163-db-table-long-dark", connected().also { s -> s.settings.update { it.copy(darkMode = DarkMode.DARK) }; s.push(Screen.DbTableView(com.arkhins.akashic.sync.DbSource.Supabase(DatabasesTest.REF), "Supabase · zz-base", "public", "zz_orders")) }, heightDp = 1800)
        shoot("163a-db-table-long-light", connected().also { s -> s.push(Screen.DbTableView(neonDb, "Neon · neondb", "public", "zz_orders")) }, heightDp = 1000)
        // The grid on its own: a narrow table spread over the card, one with nothing in it, and a whole record.
        val few = listOf(com.arkhins.akashic.dev.DbColumn("id", "integer", false, true), com.arkhins.akashic.dev.DbColumn("zz_on", "boolean", false, false))
        shootPart("163b-db-grid-narrow-light", DarkMode.LIGHT, 280) { com.arkhins.akashic.ui.screens.DataGrid(few, few.map { it.name }, listOf(listOf("1", "t"), listOf("2", "f"), listOf("30", null))) {} }
        shootPart("163c-db-grid-empty-dark", DarkMode.DARK, 120) { com.arkhins.akashic.ui.screens.DataGrid(few, few.map { it.name }, emptyList()) {} }
        val wide = listOf("id" to "uuid", "email" to "text", "name" to "text", "created_at" to "timestamp with time zone", "paid" to "boolean", "total" to "numeric(10,2)", "receipt" to "bytea", "meta" to "jsonb")
            .mapIndexed { i, (n, t) -> com.arkhins.akashic.dev.DbColumn(n, t, i > 1, i == 0) }
        shootPart("163d-db-record-light", DarkMode.LIGHT, 620) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 20.dp)) {
                com.arkhins.akashic.ui.screens.RecordFields(wide, wide.map { it.name },
                    listOf("00000000-0000-4000-8000-000000000001", "zz1@example.com", null, "2026-12-01 09:30:00+00", "t", "12.50", "48000", "{\"zz\": true}")) { _, _ -> }
            }
        }
        shoot("164-db-table-missing-light", connected().also { s -> s.push(Screen.DbTableView(neonDb, "Neon · neondb", "public", "zz_missing")) }, heightDp = 700)
        shoot("165-db-bucket-light", connected().also { s -> s.push(Screen.DbBucketView(DatabasesTest.REF, "zz-avatars", "zz-avatars", true)) }, heightDp = 1100)
        shoot("166-db-bucket-empty-light", connected().also { s -> s.push(Screen.DbBucketView(DatabasesTest.REF, "zz-private", "zz-private", false)) }, heightDp = 800)
    }

    @Test fun renderScreens4() {
        shoot("30-set-keystore-new-light", sampleVault(dark = DarkMode.LIGHT).also { s -> s.push(Screen.EnvView(keystoreSet(s))) }, heightDp = 2000)
        shoot("31-set-keystore-saved-light", sampleVault(dark = DarkMode.LIGHT).also { s ->
            s.vault.saveKeystore(com.arkhins.akashic.vault.KeystoreItem(name = "ZZ Test key", fileName = "zz.jks", format = "JKS",
                file = com.arkhins.akashic.vault.Vault.b64(zzJks), storePassword = "storepass1", aliases = emptyList()))
            s.push(Screen.EnvView(keystoreSet(s)))
        }, heightDp = 2000)
        shoot("32-keystore-locked-light", sampleVault(dark = DarkMode.LIGHT).also { s ->
            val ks = s.vault.saveKeystore(com.arkhins.akashic.vault.KeystoreItem(name = "ZZ Test key", fileName = "zz.jks", format = "JKS",
                file = com.arkhins.akashic.vault.Vault.b64(zzJks), storePassword = "", aliases = emptyList()))
            s.push(Screen.KeystoreView(ks.id))
        }, heightDp = 1800)
    }

    /** Several keys from one provider: the list groups them, the edit page asks for a label and offers fixes. */
    @Test fun renderManyKeysFromOneProvider() {
        fun vault() = sampleVault(dark = DarkMode.LIGHT).also { s ->
            val p = s.vault.projects.value.first().id
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ personal", service = "Claude", key = "sk-ant-api03-zzzzzzzzzzzz1111", envName = "CLAUDE_API_KEY", url = "https://platform.claude.com/keys/api-keys", notes = "ZZ test"))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ work", service = "Anthropic", key = "sk-ant-api03-zzzzzzzzzzzz2222", envName = "ANTHROPIC_API_KEY", scope = "ZZ workspace", projectId = p))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ CI", service = "Anthropic", key = "sk-ant-api03-zzzzzzzzzzzz3333", envName = "ANTHROPIC_API_KEY_CI", projectId = p))
        }
        shoot("150-api-grouped-light", vault().also { it.push(Screen.Category("api")) }, heightDp = 1400)
        shoot("150a-api-edit-claude-light", vault().also { s -> s.push(Screen.ApiKeyEdit(s.vault.apiKeys.value.first { it.name == "ZZ personal" }.id)) }, heightDp = 1700)
        shoot("150b-api-view-siblings-light", vault().also { s -> s.push(Screen.ApiKeyView(s.vault.apiKeys.value.first { it.name == "ZZ work" }.id)) }, heightDp = 1700)
        shoot("150c-api-new-dark", sampleVault().also { it.push(Screen.ApiKeyEdit(null)) }, heightDp = 1100)
    }

    /** A long .env set: search, names grouped by how they start, marks on the value line, a plain value shown. */
    @Test fun renderLongSet() {
        val text = listOf(
            "ZZ_MAIN_DOMAIN=zz.example.test", "ZZ_S3_PREFIX=zz-bucket", "FIREBASE_ZZ_STAFF_SERVICE_ACCOUNT_KEY=eyJ6eiI6MX0=", "FIREBASE_ZZ_FAN_SERVICE_ACCOUNT_KEY=eyJ6eiI6Mn0=",
            "AWS_ZZ_ACCESS_KEY_ID=zz1", "AWS_ZZ_SECRET=zz2", "AWS_ZZ_REGION=zz-south-1", "AWS_ZZ_BUCKET=zz-b",
            "RAZORPAY_ZZ_KEY=zz3", "RAZORPAY_ZZ_SECRET=zz4", "RAZORPAY_ZZ_WEBHOOK=zz5",
            "NEXT_PUBLIC_ZZ_A=a", "NEXT_PUBLIC_ZZ_B=b", "NEXT_PUBLIC_ZZ_C=c", "ZZ_GITHUB_TOKEN=zz6",
        ).joinToString("\n")
        val s = sampleVault(dark = DarkMode.LIGHT)
        val parsed = EnvParser.parse(text).entries.map { if (it.key == "ZZ_MAIN_DOMAIN") it.copy(plain = true) else it }
        val set = s.vault.saveEnv(EnvFile(project = "zz-long", environment = "prod", entries = parsed))
        s.push(Screen.EnvView(set.id))
        shoot("151-long-set-light", s, heightDp = 1900)
    }

    /** Codes: a code just added is the one shown, with its banner and a New tag; the list centres the digits. */
    @Test fun renderCodesWithNewOne() {
        fun vault(dark: DarkMode, grid: Boolean) = sampleVault(dark = dark).also { s ->
            val old = System.currentTimeMillis() - 3L * 86_400_000
            s.vault.entries.value.forEach { s.vault.update(it.copy(createdAt = old)) }
            s.vault.add(listOf(OtpDraft("Stripe", "zz@zz.test", "MZXW6YTBOI======MZXW6YTBOI======")))
            s.settings.update { it.copy(codesGrid = grid) }
            s.tab = Tab.CODES
        }
        shoot("153-codes-new-grid-light", vault(DarkMode.LIGHT, true), heightDp = 1300)
        shoot("153a-codes-new-list-light", vault(DarkMode.LIGHT, false), heightDp = 1500)
        shoot("153b-codes-new-grid-dark", vault(DarkMode.DARK, true), heightDp = 1300)
    }

    /** Codes as brand banners: Discord, Google (light, dark text), WhatsApp and Epic Games (arcs), and a letter. */
    @Test fun renderCodesBanners() {
        fun vault(dark: DarkMode, grid: Boolean, first: String) = sampleVault(dark = dark).also { s ->
            val old = System.currentTimeMillis() - 3L * 86_400_000
            s.vault.entries.value.forEach { s.vault.update(it.copy(createdAt = old)) }
            s.vault.add(listOf(
                OtpDraft("WhatsApp", "zz@zz.test", "MZXW6YTBOI======MZXW6YTBOI======"),
                OtpDraft("Epic Games", "zz-player", "MZXW6YTBOI======MZXW6YTBOI======"),
                OtpDraft("ZZ Letter", "zz@zz.test", "MZXW6YTBOI======MZXW6YTBOI======"),
                OtpDraft("Google", "zz@zz.test", "MZXW6YTBOI======MZXW6YTBOI======"),
                OtpDraft(first, "zz@zz.test", "MZXW6YTBOI======MZXW6YTBOI======"),
            ))
            s.settings.update { it.copy(codesGrid = grid) }
            s.tab = Tab.CODES
        }
        shoot("154-codes-banner-discord-light", vault(DarkMode.LIGHT, true, "Discord"), heightDp = 1300)
        shoot("154a-codes-banner-google-light", vault(DarkMode.LIGHT, true, "Google").also { s ->
            s.vault.entries.value.filter { it.issuer == "Discord" }.forEach { s.vault.delete(it.id) } }, heightDp = 1300)
        shoot("154b-codes-banner-list-light", vault(DarkMode.LIGHT, false, "Discord"), heightDp = 2200)
        shoot("154c-codes-banner-grid-dark", vault(DarkMode.DARK, true, "Discord"), heightDp = 1300)
        shoot("154d-codes-banner-list-dark", vault(DarkMode.DARK, false, "Discord"), heightDp = 2200)
    }

    /** Cloudflare signed in: its home, a domain's DNS, a Pages project against the vault, a Worker; and the You tab with it. */
    @Test fun renderCloudflare() {
        fun base(dark: DarkMode = DarkMode.LIGHT): AppState = AppState(FakePlatform(MemoryStore(), true, CloudflareTest.FakeCloudflare())).also { s ->
            s.settings.update { it.copy(theme = ThemeId.IRIS, darkMode = dark) }
            runBlocking { s.vault.create("correct horse battery".toCharArray()) }
            s.setupInProgress = false
        }
        fun cf(dark: DarkMode = DarkMode.LIGHT): AppState = base(dark).also { s ->
            runBlocking { s.cloudflare.signIn(CloudflareTest.TOKEN) }
            // One value the same, one different, one secret kept by name.
            s.vault.saveEnv(EnvFile(project = "zz-site", environment = "production", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("ZZ_API_URL", "https://api.zz-example.com", secret = false),
                com.arkhins.akashic.vault.EnvEntry("ZZ_MODE", "test", secret = false),
                com.arkhins.akashic.vault.EnvEntry("ZZ_STRIPE_KEY", "zz-stripe-0001"))))
        }
        shoot("170-cloudflare-sign-in-light", base().also { s -> s.push(Screen.Cloudflare) }, heightDp = 900)
        shoot("171-cloudflare-home-light", cf().also { s -> s.push(Screen.Cloudflare) }, heightDp = 1500)
        shoot("172-cloudflare-zone-light", cf().also { s -> s.push(Screen.CloudflareZone("acc_zz", "zone_zz", "zz-example.com")) }, heightDp = 1000)
        shoot("173-cloudflare-pages-light", cf().also { s -> s.push(Screen.CloudflarePages("acc_zz", "zz-site")) }, heightDp = 1500)
        shoot("174-cloudflare-worker-dark", cf(DarkMode.DARK).also { s -> s.push(Screen.CloudflareWorker("acc_zz", "zz-worker")) }, heightDp = 1300)
        shoot("176-cloudflare-bucket-light", cf().also { s -> s.push(Screen.CloudflareBucket("acc_zz", "zz-files")) }, heightDp = 1000)
        shoot("176a-cloudflare-folder-light", cf().also { s -> s.push(Screen.CloudflareBucket("acc_zz", "zz-files", "img/")) }, heightDp = 900)
        shoot("177-cloudflare-d1-light", cf().also { s -> s.push(Screen.CloudflareD1("acc_zz", "d1zz-0001-0000-0000-000000000000", "zz-db")) }, heightDp = 1000)
        shoot("177a-cloudflare-d1-table-dark", cf(DarkMode.DARK).also { s -> s.push(Screen.CloudflareD1Table("acc_zz", "d1zz-0001-0000-0000-000000000000", "zz-db", "zz_users")) }, heightDp = 1100)
        shoot("178-cloudflare-kv-light", cf().also { s -> s.push(Screen.CloudflareKv("acc_zz", "kvzz0001", "ZZ_CACHE")) }, heightDp = 1000)
        shoot("175-you-light", cf().also { s -> s.tab = Tab.YOU }, heightDp = 1900)
        shoot("175a-you-dark", cf(DarkMode.DARK).also { s -> s.tab = Tab.YOU }, heightDp = 1900)
    }

    /** AWS signed in with the fake: connecting, the account's parts, a list, values against the vault, a bucket, and a key that may read little. ZZ data only. */
    @Test fun renderAws() {
        val fake = AwsTest.FakeAws
        fun base(dark: DarkMode = DarkMode.LIGHT): AppState = AppState(FakePlatform(MemoryStore(), true, AwsTest.FakeAws())).also { s ->
            // Nothing pumps the main thread here, so the home's reads run on background threads.
            s.jobDispatcher = kotlinx.coroutines.Dispatchers.Default
            s.settings.update { it.copy(theme = ThemeId.IRIS, darkMode = dark) }
            runBlocking { s.vault.create("correct horse battery".toCharArray()) }
            s.setupInProgress = false
        }
        fun aws(dark: DarkMode = DarkMode.LIGHT, key: com.arkhins.akashic.sync.AwsKey = fake.KEY): AppState = base(dark).also { s ->
            runBlocking { s.aws.signIn(fake.file(key)) }
            // One value the same, one different, one secret the same.
            s.vault.saveEnv(EnvFile(project = "zz-api", environment = "production", entries = listOf(
                com.arkhins.akashic.vault.EnvEntry("ZZ_API_URL", "https://api.zz-example.com", secret = false),
                com.arkhins.akashic.vault.EnvEntry("ZZ_MODE", "test", secret = false),
                com.arkhins.akashic.vault.EnvEntry("ZZ_STRIPE_KEY", "zz-stripe-0001"))))
        }
        val acc = "111122223333"
        val r = "us-east-1"
        shoot("740-aws-connect-light", base().also { s -> s.push(Screen.Aws) }, heightDp = 1000)
        // The home reads every list at once on other threads: the picture is taken once they are all in.
        fun home(name: String, s: AppState, account: String = acc) {
            s.push(Screen.Aws)
            val scene = ImageComposeScene(824, 2800 * 2, Density(2f)) {
                androidx.compose.runtime.CompositionLocalProvider(com.arkhins.akashic.ui.LocalStillSky provides true) { AkashicApp(s) }
            }
            var t = 0L
            var waited = 0
            while (waited < 200 && !s.fetched.containsKey("aws-home:$r:$account")) { scene.render(t); t += 50_000_000L; Thread.sleep(50); waited++ }
            kotlin.test.assertTrue(s.fetched.containsKey("aws-home:$r:$account"), "The AWS home never finished reading")
            repeat(30) { scene.render(t); t += 50_000_000L }
            File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
        home("741-aws-home-light", aws())
        home("741a-aws-home-dark", aws(DarkMode.DARK))
        shoot("742-aws-secrets-light", aws().also { s -> s.push(Screen.AwsList("secrets", r, acc)) }, heightDp = 900)
        shoot("743-aws-secret-light", aws().also { s -> s.push(Screen.AwsRow("secrets", "zz/prod/stripe", "zz/prod/stripe", r, acc)) }, heightDp = 1300)
        shoot("744-aws-lambda-dark", aws(DarkMode.DARK).also { s -> s.push(Screen.AwsRow("lambda", "zz-api", "zz-api", r, acc)) }, heightDp = 1500)
        shoot("745-aws-bucket-light", aws().also { s -> s.push(Screen.AwsBucket("zz-files", "", r, acc)) }, heightDp = 900)
        shoot("746-aws-database-light", aws().also { s -> s.push(Screen.AwsRow("rds", "zz-db", "zz-db", r, acc)) }, heightDp = 1300)
        shoot("747-aws-mail-light", aws().also { s -> s.push(Screen.AwsRow("sesids", "zz-example.com", "zz-example.com", r, acc)) }, heightDp = 1300)
        home("748-aws-narrow-light", aws(key = fake.NARROW), "444455556666")
        shoot("749-aws-you-light", aws().also { s -> s.tab = Tab.YOU }, heightDp = 1900)
    }

    /** Cloudflare's kinds of credential, what it says about a kept token, and a rolled token on its page. ZZ data only. */
    @Test fun renderCloudflareTokens() {
        // Cloudflare as the fake has it, until a token is rolled: then the old value is refused.
        class Rolling(val inner: com.arkhins.akashic.sync.Http = CloudflareTest.FakeCloudflare()) : com.arkhins.akashic.sync.Http {
            var dead = ""
            override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = inner.post(url, body, contentType, headers)
            override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String) =
                if (dead.isNotEmpty() && headers["Authorization"] == "Bearer $dead") com.arkhins.akashic.sync.HttpResponse(401, """{"success":false,"errors":[{"code":1000,"message":"Invalid API Token"}]}""")
                else inner.request(method, url, body, headers, contentType)
        }
        val client = com.arkhins.akashic.sync.CloudflareClient(CloudflareTest.FakeCloudflare())
        val said = runBlocking { com.arkhins.akashic.sync.CloudflareTokens.note(client.look(CloudflareTest.TOKEN), client.reach(CloudflareTest.TOKEN), "2026-12-18") }
        fun vault(dark: DarkMode = DarkMode.LIGHT, http: com.arkhins.akashic.sync.Http = CloudflareTest.FakeCloudflare()): AppState = AppState(FakePlatform(MemoryStore(), true, http)).also { s ->
            s.settings.update { it.copy(theme = ThemeId.IRIS, darkMode = dark) }
            runBlocking { s.vault.create("correct horse battery".toCharArray()) }
            s.setupInProgress = false
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(
                name = "ZZ deploy", service = "Cloudflare", key = CloudflareTest.TOKEN, kind = "token", envName = "CLOUDFLARE_API_TOKEN",
                expiresAt = com.arkhins.akashic.sync.CloudflareTokens.endOf("2027-06-01"), details = said.toString()))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(
                name = "ZZ files", service = "Cloudflare", key = CloudflareTest.NARROW, kind = "token", sort = "r2", envName = "CLOUDFLARE_API_TOKEN",
                keyId = "0123456789abcdef0123456789abcdef", secret = "zz" + "0f".repeat(31), endpoint = "https://00000000000000000000000000000zzz.r2.cloudflarestorage.com"))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ account", service = "Cloudflare", key = CloudflareTest.ACCT, kind = "token", keyId = "acc_zz"))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ old key", service = "Cloudflare", key = "cfk_" + "zz0".repeat(11), kind = "key", keyId = "zz@zz.test"))
        }
        fun key(s: AppState, name: String) = s.vault.apiKeys.value.first { it.name == name }.id
        shoot("179-cloudflare-token-view-light", vault().also { s -> s.push(Screen.ApiKeyView(key(s, "ZZ deploy"))) }, heightDp = 2000)
        shoot("179a-cloudflare-token-view-dark", vault(DarkMode.DARK).also { s -> s.push(Screen.ApiKeyView(key(s, "ZZ deploy"))) }, heightDp = 2000)
        shoot("179b-cloudflare-r2-view-light", vault().also { s -> s.push(Screen.ApiKeyView(key(s, "ZZ files"))) }, heightDp = 1500)
        shoot("179c-cloudflare-r2-edit-light", vault().also { s -> s.push(Screen.ApiKeyEdit(key(s, "ZZ files"))) }, heightDp = 1500)
        shoot("179d-cloudflare-global-edit-dark", vault(DarkMode.DARK).also { s -> s.push(Screen.ApiKeyEdit(key(s, "ZZ old key"))) }, heightDp = 1300)
        shoot("179e-cloudflare-token-new-light", vault().also { s -> s.push(Screen.ApiKeyEdit(null, kind = "token")) }, heightDp = 1100)
        shoot("179f-cloudflare-tokens-light", vault().also { s -> runBlocking { s.cloudflare.signIn(CloudflareTest.TOKEN) }; s.push(Screen.Tokens) }, heightDp = 1500)
        // Several accounts of one service, and signing out of one: its token stays in the vault.
        fun part(name: String, s: AppState, heightDp: Int = 900, content: @Composable () -> Unit) {
            val scene = ImageComposeScene(824, heightDp * 2, Density(2f)) {
                com.arkhins.akashic.ui.theme.AkashicTheme(s.settings.state.value, null) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() }
                }
            }
            var t = 0L
            repeat(24) { scene.render(t); t += 50_000_000L }
            File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
        fun twice(dark: DarkMode = DarkMode.LIGHT) = vault(dark).also { s -> runBlocking { s.cloudflare.signIn(CloudflareTest.TOKEN); s.cloudflare.signIn(CloudflareTest.NARROW) } }
        twice().let { s ->
            part("179h-accounts-sheet-light", s) {
                com.arkhins.akashic.ui.screens.KeyAccountsSheet(s, s.cloudflare, "Cloudflare", com.arkhins.akashic.ui.components.Brands.Cloudflare, com.arkhins.akashic.ui.components.Tint.KEYSTORE, "API token", "cloudflare", {}, { s.cloudflare.signIn(it) }, {}) {}
            }
        }
        twice(DarkMode.DARK).let { s ->
            part("179i-sign-out-keeps-dark", s) { com.arkhins.akashic.ui.screens.KeySignOutSheet(s, s.cloudflare, "Cloudflare", "API token", "Cloudflare", {}) {} }
        }
        shoot("179j-cloudflare-two-accounts-light", twice().also { s -> s.push(Screen.Cloudflare) }, heightDp = 1100)
        // Signed out: the tokens kept in the vault are a tap from signing in.
        shoot("179k-sign-in-kept-light", vault().also { s -> s.push(Screen.Cloudflare) }, heightDp = 1200)
        // Other providers' kinds: a Supabase key from before the new ones, and Stripe's.
        fun kinds(): AppState = vault().also { s ->
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ older server key", service = "Supabase", key = "zz-older-service-role-key-0000", sort = "service_role", keyId = "zz-older-anon-key-0000", envName = "SUPABASE_SERVICE_ROLE_KEY", scope = "zz-project"))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ pay limited", service = "Stripe", key = "rk_test_" + "Zz0".repeat(10), envName = "STRIPE_RESTRICTED_KEY"))
        }
        shoot("179l-supabase-legacy-edit-light", kinds().also { s -> s.push(Screen.ApiKeyEdit(key(s, "ZZ older server key"))) }, heightDp = 1400)
        shoot("179m-stripe-restricted-view-dark", kinds().also { s -> s.settings.update { it.copy(darkMode = DarkMode.DARK) }; s.push(Screen.ApiKeyView(key(s, "ZZ pay limited"))) }, heightDp = 1200)
        // A bucket kept in a project: its names for an app, and the way back to its files.
        val kept = vault().also { s ->
            runBlocking { s.cloudflare.signIn(CloudflareTest.TOKEN) }
            val st = com.arkhins.akashic.ui.screens.CfStore("r2", "acc_zz", "zz-files")
            s.vault.saveEnv(EnvFile(project = "zz-files", environment = st.word, kind = com.arkhins.akashic.dev.Service.CLOUDFLARE.storedKind, service = com.arkhins.akashic.dev.Service.CLOUDFLARE.label, entries = st.entries("zz-files"), remoteId = st.remote))
        }
        shoot("179n-bucket-kept-set-light", kept.also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.project == "zz-files" }.id)) }, heightDp = 1300)
        shoot("179o-bucket-page-light", vault().also { s -> runBlocking { s.cloudflare.signIn(CloudflareTest.TOKEN) }; s.push(Screen.CloudflareBucket("acc_zz", "zz-files")) }, heightDp = 900)
        // The token the page was reading with is rolled: it offers the kept ones.
        val rolling = Rolling()
        shoot("179g-cloudflare-rolled-light", vault(http = rolling).also { s -> runBlocking { s.cloudflare.signIn(CloudflareTest.TOKEN) }; rolling.dead = CloudflareTest.TOKEN; s.push(Screen.Cloudflare) }, heightDp = 1100)
    }

    /**
     * Services as kinds of their own: the Vault tab's tiles, Netlify signed in, an app's page with its
     * hosting, services and latest release, how a service comes into a project, and tokens tagged by kind.
     */
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    @Test fun renderServices() {
        class Both : com.arkhins.akashic.sync.Http {
            private val gh = FakeGitHub()
            private val nf = ServicesTest.FakeNetlify()
            private fun of(url: String) = if (url.startsWith(com.arkhins.akashic.sync.NetlifyClient.API)) nf else gh
            override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = of(url).post(url, body, contentType, headers)
            override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String) = of(url).request(method, url, body, headers, contentType)
        }
        fun base(dark: DarkMode = DarkMode.LIGHT): AppState = AppState(FakePlatform(MemoryStore(), true, Both())).also { s ->
            s.settings.update { it.copy(theme = ThemeId.IRIS, darkMode = dark) }
            runBlocking {
                s.vault.create("correct horse battery".toCharArray())
                s.netlify.signIn(ServicesTest.TOKEN)
                s.github.signInWithToken("gho_zzzzzzzzzzzzzzzzzzzzzzzz", "cli")
            }
            s.setupInProgress = false
        }
        val e = listOf(EnvEntry("ZZ_API_URL", "https://api.zz-example.com", secret = false), EnvEntry("ZZ_STRIPE_KEY", "zz-stripe-0001"))
        val app = "zz-tester/zz-app"
        fun filled(dark: DarkMode = DarkMode.LIGHT): Pair<AppState, com.arkhins.akashic.vault.ProjectItem> = base(dark).let { s ->
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(
                name = "ZZ Shop", apps = listOf(com.arkhins.akashic.vault.ProjectApp("zz-web", "zz-web", app)),
            ).withRepos(listOf(app)))
            fun set(service: String, name: String, env: String, kind: String = "other") =
                s.vault.saveEnv(EnvFile(project = name, environment = env, entries = e, kind = kind, service = service, projectId = p.id, repo = app))
            set("Netlify", "zz-shop", "production"); set("Netlify", "zz-shop", "deploy-preview")
            set("Cloudflare", "zz-worker", "worker")
            set("Supabase", "zz-shop", ""); set("Neon", "zz-shop", "main"); set("Neon", "zz-shop", "development")
            set("ZZ Render", "zz-jobs", "prod"); set("", "zz-shop-fb", "android", kind = "firebase")
            // Saved before, in no project yet: offered to link.
            s.vault.saveEnv(EnvFile(project = "zz-docs", environment = "production", entries = e, kind = "other", service = "Netlify"))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ CI", service = "GitHub", key = "ghp_" + "Zz0".repeat(12), kind = "token", projectId = p.id, repo = app))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ Deploy", service = "GitHub", key = "github_pat_" + "Zz0".repeat(20), kind = "token"))
            s.vault.saveApiKey(com.arkhins.akashic.vault.ApiKeyItem(name = "ZZ Pay", service = "Stripe", key = "sk_test_" + "Zz0".repeat(10)))
            s to p
        }
        shoot("230-vault-services-light", filled().first.also { it.tab = Tab.VAULT }, heightDp = 1500)
        shoot("230a-vault-services-narrow-dark", filled(DarkMode.DARK).first.also { it.tab = Tab.VAULT }, widthDp = 360, heightDp = 1500)
        shoot("230b-category-netlify-light", filled().first.also { it.tab = Tab.VAULT; it.push(Screen.Category("netlify")) }, heightDp = 1000)
        shoot("231-netlify-home-light", base().also { it.push(Screen.Netlify) }, heightDp = 1100)
        shoot("232-netlify-site-light", base().also { s ->
            // The project that builds from the site's repo, and a copy of production that has fallen behind.
            val p = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(name = "ZZ Shop").withRepos(listOf("zz/shop")))
            s.vault.saveEnv(EnvFile(project = "zz-shop", environment = "production", kind = "other", service = "Netlify", remoteId = "site_zz_2", projectId = p.id,
                entries = listOf(EnvEntry("ZZ_API_URL", "https://old.zz-example.com", secret = false), EnvEntry("ZZ_STRIPE_KEY", "zz-stripe-0001"))))
            s.push(Screen.NetlifySite("site_zz_2", "zz-shop"))
        }, heightDp = 1700)
        shoot("232a-netlify-site-new-dark", base(DarkMode.DARK).also { it.push(Screen.NetlifySite("site_zz_2", "zz-shop")) }, widthDp = 360, heightDp = 1500)
        shoot("233-app-services-light", filled().let { (s, p) -> s.also { it.push(Screen.RepoView(p.id, "zz-web")) } }, heightDp = 2700)
        shoot("233a-app-services-narrow-dark", filled(DarkMode.DARK).let { (s, p) -> s.also { it.push(Screen.RepoView(p.id, "zz-web")) } }, widthDp = 360, heightDp = 2800)
        shoot("234-attach-netlify-light", filled().let { (s, p) -> s.also { it.push(Screen.RepoView(p.id, "zz-web")); it.attaching = com.arkhins.akashic.ui.Attach("netlify", p.id, app) } })
        shoot("234a-attach-supabase-dark", filled(DarkMode.DARK).let { (s, p) -> s.also { it.push(Screen.ProjectView(p.id)); it.attaching = com.arkhins.akashic.ui.Attach("supabase", p.id, "") } })
        shoot("235-project-services-light", filled().let { (s, p) -> s.also { it.push(Screen.ProjectView(p.id)) } }, heightDp = 1500)
        shoot("236-api-token-tags-light", filled().first.also { it.tab = Tab.VAULT; it.push(Screen.Category("api")) }, heightDp = 1000)
        shoot("237-token-classic-light", filled().first.also { s -> s.push(Screen.ApiKeyView(s.vault.apiKeys.value.first { it.name == "ZZ CI" }.id)) }, heightDp = 1200)
        shoot("237a-token-edit-light", filled().first.also { s -> s.push(Screen.ApiKeyEdit(s.vault.apiKeys.value.first { it.name == "ZZ Deploy" }.id)) }, heightDp = 1200)
        // What "Get from GitHub" lists before it saves: a place that folds, one with secrets only, a hidden value.
        val found = listOf(
            com.arkhins.akashic.ui.screens.RemotePlace("Repository", listOf(
                com.arkhins.akashic.ui.screens.RemoteName("ZZ_CHANNEL", "beta", false), com.arkhins.akashic.ui.screens.RemoteName("ZZ_API_URL", "https://api.zz-example.com/v2/a-long-path/that-wraps-over", false),
                com.arkhins.akashic.ui.screens.RemoteName("ZZ_EMPTY", "", false), com.arkhins.akashic.ui.screens.RemoteName("ZZ_TOKEN", "zz-token-0001", true),
            ) + (1..5).map { com.arkhins.akashic.ui.screens.RemoteName("ZZ_SIGNING_KEY_$it", null, true) }) { EnvFile(project = "zz", environment = "", entries = e) },
            com.arkhins.akashic.ui.screens.RemotePlace("production environment", listOf(com.arkhins.akashic.ui.screens.RemoteName("ZZ_DEPLOY_KEY_WITH_A_VERY_LONG_NAME_INDEED", null, true))) { EnvFile(project = "zz", environment = "", entries = e) },
        )
        listOf(DarkMode.LIGHT to 412, DarkMode.DARK to 360).forEach { (dark, width) ->
            shootPart("239-get-list-${dark.name.lowercase()}", dark, 760, widthDp = width) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) { com.arkhins.akashic.ui.screens.GetList("GitHub", found) }
            }
        }
        // The logos that had come out black, as the app draws them.
        com.arkhins.akashic.ui.components.Wordmarks.all.value = com.arkhins.akashic.ui.components.Wordmarks.parse(File("src/commonMain/composeResources/" + com.arkhins.akashic.ui.components.Wordmarks.FILE).readText())
        val names = listOf("WhatsApp", "Telegram", "Instagram", "Gmail", "App Store", "Auth0", "Behance", "1Password", "Trello", "Zoom", "Supabase", "ClickUp", "Grafana", "Linear", "Proton Mail", "Proton VPN", "Flutter", "Netflix", "Obsidian", "Atlassian", "Netlify", "Cloudflare", "Neon", "GitHub", "Apple", "Vercel")
        listOf(DarkMode.LIGHT, DarkMode.DARK).forEach { dark ->
            val s = sampleVault(dark = dark)
            shootPart("238-logos-${dark.name.lowercase()}", dark, 330) {
                androidx.compose.foundation.layout.FlowRow(
                    androidx.compose.ui.Modifier.padding(16.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                ) { names.forEach { n -> com.arkhins.akashic.ui.components.ItemIcon(s, "", n, 48.dp) } }
            }
        }
    }

    /** Config file types, signing files beyond keystores, and an app's "Built for". */
    @Test fun renderFileTypes() {
        fun base(dark: DarkMode = DarkMode.LIGHT): AppState = AppState(FakePlatform(MemoryStore(), true)).also { s ->
            s.settings.update { it.copy(theme = ThemeId.IRIS, darkMode = dark) }
            runBlocking { s.vault.create("correct horse battery".toCharArray()) }
            s.setupInProgress = false
        }
        val app = "zz-tester/zz-app"
        val day = 86_400_000L
        val now = com.arkhins.akashic.platform.nowMillis()
        fun filled(dark: DarkMode = DarkMode.LIGHT): Pair<AppState, com.arkhins.akashic.vault.ProjectItem> = base(dark).let { s ->
            val p0 = s.vault.saveProject(com.arkhins.akashic.vault.ProjectItem(
                name = "ZZ Shop", apps = listOf(com.arkhins.akashic.vault.ProjectApp("zz-app", "zz-app", app)),
            ).withRepos(listOf(app)))
            val p = s.vault.saveProject(com.arkhins.akashic.dev.Platforms.with(p0, "zz-app", listOf(com.arkhins.akashic.dev.AppPlatform.ANDROID, com.arkhins.akashic.dev.AppPlatform.APPLE)))
            s.vault.saveEnv(EnvFile(project = "zz-app", environment = "", format = "properties", fileName = "local.properties", projectId = p.id, repo = app,
                entries = com.arkhins.akashic.dev.EnvFormats.parse(com.arkhins.akashic.dev.EnvFormat.PROPERTIES, "sdk.dir=C\\:\\\\zz\\\\Sdk\nZZ_MAPS_KEY=zz-maps-0001\nZZ_API_URL=https\\://api.zz-example.com").entries))
            val bytes = javaClass.getResourceAsStream("/keystores/test.jks")!!.readBytes()
            val r = com.arkhins.akashic.keystore.KeystoreReader.read(bytes, "storepass1", mapOf("upload" to "keypass22")) as com.arkhins.akashic.keystore.KeystoreRead.Opened
            s.vault.saveKeystore(com.arkhins.akashic.vault.KeystoreItem(name = "ZZ upload key", fileName = "zz.jks", format = r.format,
                file = com.arkhins.akashic.vault.Vault.b64(bytes), storePassword = "storepass1", aliases = r.aliases, projectId = p.id, repo = app))
            s.vault.saveKeystore(com.arkhins.akashic.vault.KeystoreItem(name = "ZZ App Store", fileName = "ZZ_App_Store.mobileprovision", format = com.arkhins.akashic.dev.SigningFiles.PROFILE,
                file = "WlpaWg==", storePassword = "", aliases = emptyList(), projectId = p.id, repo = app,
                info = mapOf("name" to "ZZ App Store", "uuid" to "00000000-1111-2222-3333-444444444444", "teamName" to "ZZ Team", "teamId" to "ZZTEAM1234",
                    "appId" to "com.zz.app", "kind" to "App Store", "platforms" to "iOS", "created" to (now - 300 * day).toString(), "expires" to (now + 20 * day).toString())))
            s.vault.saveKeystore(com.arkhins.akashic.vault.KeystoreItem(name = "ZZ upload API", fileName = "AuthKey_ZZ12345678.p8", format = com.arkhins.akashic.dev.SigningFiles.P8,
                file = "WlpaWg==", storePassword = "", aliases = emptyList(), info = mapOf("keyId" to "ZZ12345678")))
            s to p
        }
        shoot("240-app-built-for-light", filled().let { (s, p) -> s.also { it.push(Screen.RepoView(p.id, "zz-app")) } }, heightDp = 2400)
        shoot("240a-app-built-for-narrow-dark", filled(DarkMode.DARK).let { (s, p) -> s.also { it.push(Screen.RepoView(p.id, "zz-app")) } }, widthDp = 360, heightDp = 2400)
        shoot("241-properties-set-light", filled().first.also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first().id)) }, heightDp = 1400)
        shoot("241a-properties-edit-light", filled().first.also { s -> s.push(Screen.EnvEdit(s.vault.envFiles.value.first().id, "env")) }, heightDp = 1400)
        shoot("242-profile-light", filled().first.also { s -> s.push(Screen.KeystoreView(s.vault.keystores.value.first { it.name == "ZZ App Store" }.id)) }, heightDp = 1800)
        shoot("243-p8-dark", filled(DarkMode.DARK).first.also { s -> s.push(Screen.KeystoreView(s.vault.keystores.value.first { it.name == "ZZ upload API" }.id)) }, heightDp = 1600)
        shoot("244-signing-list-light", filled().first.also { it.tab = Tab.VAULT; it.push(Screen.Category("keystores")) }, heightDp = 1100)
        shoot("245-add-signing-apple-light", base().also { it.push(Screen.KeystoreAdd(use = com.arkhins.akashic.dev.SigningFiles.APPLE)) }, heightDp = 900)

        // A build file with a name of its own beside the .env and the hosting: its keys are not missing
        // from the hosting, and one .env key was said not to be needed there.
        fun mapped(dark: DarkMode = DarkMode.LIGHT) = filled(dark).also { (s, p) ->
            fun e(k: String, v: String) = com.arkhins.akashic.vault.EnvEntry(k, v)
            s.vault.saveEnv(EnvFile(project = "zz-app", environment = "prod", projectId = p.id, repo = app,
                entries = listOf(e("ZZ_DB_URL", "postgres://zz-prod-0001"), e("ZZ_BUILD_ONLY", "zz-build-0001"), e("ZZ_FORGOTTEN", "zz-forgot-0001"),
                    e("ZZ_SIGNING_PASSWORD", "zz-sign-0001").copy(only = com.arkhins.akashic.vault.EnvEntry.GITHUB),
                    e("ZZ_EDGE_TOKEN", "zz-edge-0001").copy(only = com.arkhins.akashic.vault.EnvEntry.HOSTING), e("ZZ_PORT", "3000").copy(local = true, plain = true))))
            s.vault.saveEnv(EnvFile(project = "zz-app", environment = "prod", format = "properties", fileName = "gradle.properties", projectId = p.id, repo = app,
                entries = listOf(e("ZZ_RELEASE_KEY_ALIAS", "zz-upload"), e("ZZ_RELEASE_STORE_PASSWORD", "zz-store-0001"))))
            s.vault.saveEnv(EnvFile(project = "zz-web", environment = "production", kind = "vercel", projectId = p.id, repo = app, notNeeded = listOf("ZZ_BUILD_ONLY"),
                entries = listOf(com.arkhins.akashic.vault.EnvEntry("ZZ_DB_URL", "postgres://zz-prod-0001", targets = listOf("production")))))
        }
        fun ids(s: AppState) = s.vault.envFiles.value.map { it.id }
        shoot("246-map-build-files-light", mapped().let { (s, p) -> s.also { it.push(Screen.KeyMapView(ids(s), "ZZ Shop", p.id)) } }, heightDp = 1000)
        shoot("246a-map-build-files-narrow-dark", mapped(DarkMode.DARK).let { (s, p) -> s.also { it.push(Screen.KeyMapView(ids(s), "ZZ Shop", p.id)) } }, widthDp = 360, heightDp = 1000)
        listOf(DarkMode.LIGHT, DarkMode.DARK).forEach { dark ->
            val sets = mapped(dark).first.vault.envFiles.value
            val grid = com.arkhins.akashic.dev.KeyMap.grid(com.arkhins.akashic.dev.KeyMap.build(sets), sets)
            shootPart("246b-key-places-${dark.name.lowercase()}", dark, 420, widthDp = if (dark == DarkMode.DARK) 360 else 412) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    listOf("ZZ_FORGOTTEN", "ZZ_BUILD_ONLY").forEach { k ->
                        androidx.compose.material3.Text(k, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)
                        com.arkhins.akashic.ui.screens.KeyPlaces(grid.rows.first { it.key == k }, grid, sets, onNeed = { _, _ -> }) {}
                        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.padding(top = 20.dp))
                    }
                }
            }
        }
        shoot("247-file-name-light", mapped().first.also { s -> s.push(Screen.EnvEdit(s.vault.envFiles.value.first { it.fileName == "gradle.properties" }.id, "env")) }, heightDp = 1500)
        shoot("249-github-only-light", mapped().first.also { s -> s.push(Screen.EnvView(s.vault.envFiles.value.first { it.environment == "prod" && it.format.isEmpty() && it.kind != "vercel" }.id)) }, heightDp = 1300)
        shoot("248-checkup-files-light", mapped().first.also { it.push(Screen.Checkup) }, heightDp = 1100)
        // A value's own page: the places that lack it, each with "Not needed", and where it was said to go.
        listOf(DarkMode.LIGHT, DarkMode.DARK).forEach { dark ->
            val sets = mapped(dark).first.vault.envFiles.value
            val grid = com.arkhins.akashic.dev.KeyMap.grid(com.arkhins.akashic.dev.KeyMap.build(sets), sets)
            val env = sets.first { it.environment == "prod" && it.format.isEmpty() && it.kind != "vercel" }
            shootPart("250-goes-to-${dark.name.lowercase()}", dark, 640, widthDp = if (dark == DarkMode.DARK) 360 else 412) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.Text("NOT IN", style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = com.arkhins.akashic.ui.components.Tint.DANGER.ink)
                    androidx.compose.foundation.layout.Column {
                        com.arkhins.akashic.ui.screens.KeyPlaces(grid.rows.first { it.key == "ZZ_EDGE_TOKEN" }, grid, sets, onNeed = { _, _ -> }, only = setOf(com.arkhins.akashic.dev.CellState.MISSING, com.arkhins.akashic.dev.CellState.NOT_NEEDED)) {}
                    }
                    listOf("ZZ_EDGE_TOKEN", "ZZ_SIGNING_PASSWORD", "ZZ_DB_URL").forEach { k ->
                        com.arkhins.akashic.ui.screens.GoesToChoice(env.entries.first { it.key == k }, com.arkhins.akashic.ui.components.Tint.ENV, vercel = true) {}
                    }
                }
            }
        }
    }

    /** Help: the You tab's Help and About, the Guide and its pictures, Questions, Feedback and the short tour. */
    @Test fun renderHelp() {
        shoot("220-you-about-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.YOU }, heightDp = 1850)
        shoot("220a-you-about-narrow-dark", sampleVault().also { it.tab = Tab.YOU }, widthDp = 360, heightDp = 1850)
        shoot("221-guide-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.YOU; it.push(Screen.Guide) }, heightDp = 1300)
        val pictures: @Composable (List<com.arkhins.akashic.ui.screens.Feature>) -> Unit = { list ->
            list.forEach { f ->
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(horizontal = 30.dp, vertical = 6.dp)) { com.arkhins.akashic.ui.screens.PreviewFrame(f.tint, f.preview) }
            }
        }
        shootPart("222-guide-pictures-a-light", DarkMode.LIGHT, 1250) { pictures(com.arkhins.akashic.ui.screens.features.take(7)) }
        shootPart("222a-guide-pictures-b-dark", DarkMode.DARK, 1050) { pictures(com.arkhins.akashic.ui.screens.features.drop(7)) }
        shootPart("222b-guide-pictures-narrow-light", DarkMode.LIGHT, 1250, widthDp = 360) { pictures(com.arkhins.akashic.ui.screens.features.take(7)) }
        shoot("223-questions-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.YOU; it.push(Screen.Faq) }, heightDp = 1750)
        shoot("224-feedback-dark", sampleVault().also { it.tab = Tab.YOU; it.push(Screen.Feedback) })
        shoot("224a-feedback-light", sampleVault(dark = DarkMode.LIGHT).also { it.tab = Tab.YOU; it.push(Screen.Feedback) }, widthDp = 360)
        shoot("225-tour-light", sampleVault(dark = DarkMode.LIGHT).also { it.tutorial = true }, heightDp = 2000)
        shoot("225a-tour-narrow-dark", sampleVault().also { it.tutorial = true }, widthDp = 360, heightDp = 2000)
        val phone = { dark: DarkMode ->
            sampleVault(dark = dark).also { s ->
                (s.platform as FakePlatform).switches = listOf(
                    com.arkhins.akashic.platform.BackgroundSwitch("battery", "Run in the background", "Battery optimisation is off for Akashic", "The device may hold the hourly check back while it sleeps", true) {},
                    com.arkhins.akashic.platform.BackgroundSwitch("saver", "Battery saver", "", "Xiaomi's own, apart from Android's: set it to No restrictions", null) {},
                    com.arkhins.akashic.platform.BackgroundSwitch("autostart", "Autostart", "Akashic starts again after recent apps are cleared", "The hourly check stops once recent apps are cleared, until Akashic is opened", false) {},
                )
                s.settings.update { it.copy(deviceNotifications = true, backgroundChecks = true) }
                s.tab = Tab.YOU; s.push(Screen.Notifications)
            }
        }
        shoot("226-notifications-hourly-light", phone(DarkMode.LIGHT), heightDp = 1700)
        shoot("226a-notifications-hourly-narrow-dark", phone(DarkMode.DARK), widthDp = 360, heightDp = 1800)
    }
}
