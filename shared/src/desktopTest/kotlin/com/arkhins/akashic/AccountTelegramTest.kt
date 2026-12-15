package com.arkhins.akashic

import com.arkhins.akashic.dev.FirebaseConfig
import com.arkhins.akashic.dev.Inspect
import com.arkhins.akashic.dev.Telegram
import com.arkhins.akashic.dev.firebaseConfigJs
import com.arkhins.akashic.dev.guessIssuer
import com.arkhins.akashic.dev.knownApi
import com.arkhins.akashic.keystore.dnParts
import com.arkhins.akashic.keystore.keyName
import com.arkhins.akashic.keystore.signatureName
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.Account
import com.arkhins.akashic.sync.AccountState
import com.arkhins.akashic.sync.AuthClient
import com.arkhins.akashic.sync.AuthError
import com.arkhins.akashic.sync.AuthException
import com.arkhins.akashic.sync.FirebaseApp
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Account sign-up and verification against a fake Firebase, Telegram details, and the spelled-out keystore names. Fake values only. */
class AccountTelegramTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    /** Answers by URL, and records what was sent. */
    private class FakeHttp(val answer: (url: String, body: String) -> HttpResponse) : Http {
        val sent = mutableListOf<Triple<String, String, Map<String, String>>>()
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponse {
            sent += Triple(url, body, headers)
            return answer(url, body)
        }
    }

    private val app = FirebaseApp("zz-fake", "AIzaZZFake", mapOf("X-Android-Package" to "com.example.zz"))

    /** A small fake Firebase: one account, verified once [verified] is set. */
    private class FakeFirebase {
        var verified = false
        var exists = false
        fun answer(url: String, body: String): HttpResponse = when {
            "accounts:signUp" in url ->
                if (exists) HttpResponse(400, """{"error":{"code":400,"message":"EMAIL_EXISTS"}}""")
                else { exists = true; ok("""{"localId":"u1","email":"zz@example.com","idToken":"id1","refreshToken":"r1","expiresIn":"3600"}""") }
            "accounts:signInWithPassword" in url ->
                if ("\"password\":\"right-password\"" in body) ok("""{"localId":"u1","email":"zz@example.com","idToken":"id2","refreshToken":"r2","expiresIn":"3600"}""")
                else HttpResponse(400, """{"error":{"code":400,"message":"INVALID_LOGIN_CREDENTIALS"}}""")
            "accounts:sendOobCode" in url -> ok("""{"email":"zz@example.com"}""")
            "accounts:lookup" in url -> ok("""{"users":[{"localId":"u1","emailVerified":$verified}]}""")
            "securetoken" in url -> ok("""{"id_token":"id3","refresh_token":"r3","expires_in":"3600"}""")
            "accounts:delete" in url -> ok("{}")
            else -> HttpResponse(404, "{}")
        }
        private fun ok(b: String) = HttpResponse(200, b)
    }

    @Test fun signUpSendsVerificationAndMovesOnOnceVerified() = runBlocking {
        val store = MemoryStore()
        val vault = Vault(store); vault.create("pw".toCharArray())
        val fb = FakeFirebase()
        val http = FakeHttp(fb::answer)
        val account = Account(vault, app, http)
        assertEquals(AccountState.SignedOut, account.state.value)

        account.create("zz@example.com", "a-long-password-1")
        assertEquals(AccountState.Unverified("zz@example.com"), account.state.value)
        val oob = http.sent.single { "sendOobCode" in it.first }
        assertTrue("VERIFY_EMAIL" in oob.second && "id1" in oob.second)
        assertEquals("com.example.zz", oob.third["X-Android-Package"])
        assertTrue(http.sent.all { it.first.endsWith("key=AIzaZZFake") })
        assertTrue(account.resendAllowedAt > 0)

        // The session is sealed in the vault, not written as plain text.
        val onDisk = store.map[Vault.ACCOUNT_FILE]
        assertNotNull(onDisk)
        assertFalse("id1" in onDisk || "zz@example.com" in onDisk)

        assertFalse(account.checkVerified())
        fb.verified = true
        assertTrue(account.checkVerified())
        assertEquals(AccountState.SignedIn("zz@example.com"), account.state.value)

        // Lock and unlock: the session comes back from the vault.
        account.forget()
        account.load()
        assertEquals(AccountState.SignedIn("zz@example.com"), account.state.value)

        account.deleteAccount()
        assertEquals(AccountState.SignedOut, account.state.value)
        assertNull(store.map[Vault.ACCOUNT_FILE])
    }

    @Test fun errorsBecomePlainSentences() = runBlocking {
        val fb = FakeFirebase().apply { exists = true }
        val client = AuthClient(app, FakeHttp(fb::answer))
        assertEquals(AuthError.EMAIL_TAKEN, assertFailsWith<AuthException> { client.signUp("zz@example.com", "x") }.error)
        assertEquals(AuthError.WRONG_LOGIN, assertFailsWith<AuthException> { client.signIn("zz@example.com", "wrong") }.error)
        val offline = AuthClient(app, FakeHttp { _, _ -> throw java.io.IOException("offline") })
        assertEquals(AuthError.NETWORK, assertFailsWith<AuthException> { offline.sendPasswordReset("zz@example.com") }.error)
        assertEquals(AuthError.WEAK_PASSWORD, AuthClient.errorFor("WEAK_PASSWORD", "WEAK_PASSWORD : Password should be at least 6 characters"))
    }

    @Test fun noFirebaseMeansNotSetUp() = runBlocking {
        val vault = Vault(MemoryStore()); vault.create("pw".toCharArray())
        val account = Account(vault, null, null)
        assertEquals(AccountState.NotSetUp, account.state.value)
        assertEquals(AuthError.BAD_SETUP, assertFailsWith<AuthException> { account.signIn("a@b.co", "x") }.error)
    }

    // ---- Telegram ----

    private val botToken = "1234567890:AAZZfakefakefakefakefakefakefakefak"

    @Test fun telegramTokenIsRecognised() {
        assertTrue(Telegram.isBotToken(botToken))
        assertEquals("1234567890", Telegram.botId(botToken))
        assertEquals("Telegram Bot" to true, guessIssuer(botToken))
        assertEquals("Telegram bot token", Inspect.value(botToken)?.kind)
        assertEquals("Bot token", knownApi("Telegram Bot", token = true)?.keyLabel)
        assertEquals("api_id", knownApi("Telegram API")?.keyIdLabel)
        assertTrue(Telegram.isApiHash("0123456789abcdef0123456789abcdef"))
        assertFalse(Telegram.isBotToken("not:a token"))
    }

    @Test fun telegramCheckReadsTheBot() = runBlocking {
        val http = FakeHttp { url, _ ->
            HttpResponse(200, when {
                url.endsWith("/getMe") -> """{"ok":true,"result":{"id":1234567890,"is_bot":true,"first_name":"ZZ Test Bot","username":"zz_test_bot",
                    "can_join_groups":true,"can_read_all_group_messages":false,"supports_inline_queries":true,"some_new_flag":true}}"""
                url.endsWith("/getWebhookInfo") -> """{"ok":true,"result":{"url":"","pending_update_count":3}}"""
                url.endsWith("/getMyCommands") -> """{"ok":true,"result":[{"command":"start","description":"Start"}]}"""
                url.endsWith("/getMyDescription") -> """{"ok":true,"result":{"description":""}}"""
                else -> """{"ok":true,"result":{"short_description":"A fake bot"}}"""
            })
        }
        val raw = Telegram.check(http, botToken, "2026-12-10")
        // Everything Telegram said is kept, so the page works offline and All details can show it.
        assertTrue("bot" in raw && "webhook" in raw && "commands" in raw)
        val info = Telegram.read(kotlinx.serialization.json.Json.parseToJsonElement(raw.toString()) as kotlinx.serialization.json.JsonObject)
        assertEquals("2026-12-10", info.checkedAt)
        assertEquals(1234567890L, info.id)
        assertEquals("zz_test_bot", info.username)
        val about = info.about.toMap()
        assertEquals("https://t.me/zz_test_bot", about["Link"])
        assertTrue(about["Privacy mode"]!!.startsWith("On"))
        assertEquals("A fake bot", about["Short description"])
        assertEquals("Yes", about["Some new flag"])
        assertTrue(info.webhook.toMap()["Webhook"]!!.startsWith("None"))
        assertEquals(listOf("/start" to "Start"), info.commands)
        assertTrue(http.sent.all { it.first.startsWith("https://api.telegram.org/bot$botToken/") })

        val revoked = FakeHttp { _, _ -> HttpResponse(401, """{"ok":false,"error_code":401,"description":"Unauthorized"}""") }
        assertTrue("revoked" in assertFailsWith<Telegram.Problem> { Telegram.check(revoked, botToken) }.message!!)
    }

    // ---- Firebase project with several apps ----

    @Test fun googleServicesKeepsEveryApp() {
        val json = """{"project_info":{"project_number":"123456","project_id":"zz-fake"},"client":[
            {"client_info":{"mobilesdk_app_id":"1:123456:android:aaa","android_client_info":{"package_name":"com.example.zz"}},"api_key":[{"current_key":"AIzaFake"}]},
            {"client_info":{"mobilesdk_app_id":"1:123456:android:bbb","android_client_info":{"package_name":"com.example.zz.alpha"}},"api_key":[{"current_key":"AIzaFake"}]}]}"""
        val entries = FirebaseConfig.parseGoogleServices(json)
        assertEquals(
            listOf("com.example.zz" to "1:123456:android:aaa", "com.example.zz.alpha" to "1:123456:android:bbb"),
            FirebaseConfig.androidApps(entries),
        )
        // The web config leaves out the Android-only values.
        val js = firebaseConfigJs(EnvFile(project = "zz-fake", environment = "", entries = entries))
        assertTrue("messagingSenderId: \"123456\"" in js)
        assertFalse("appId." in js || "packageName" in js)
    }

    // ---- keystore wording ----

    @Test fun distinguishedNamesAreSpelledOut() {
        val parts = dnParts("CN=ZZ Test, OU=Dev, O=ZZ Studio\\, Ltd, L=Salem, ST=TN, C=IN").associate { it.label to it.value }
        assertEquals("ZZ Test", parts["Name (CN)"])
        assertEquals("ZZ Studio, Ltd", parts["Organisation (O)"])
        assertEquals("India (IN)", parts["Country (C)"])
        assertEquals("SHA-256 with RSA", signatureName("SHA256withRSA"))
        assertEquals("SHA-384 with ECDSA", signatureName("SHA384withECDSA"))
        assertEquals("RSA, 2048-bit", keyName("RSA 2048"))
        assertEquals("Elliptic curve (EC), 256-bit", keyName("EC 256"))
    }
}
