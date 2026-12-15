package com.arkhins.akashic

import com.arkhins.akashic.dev.GitHubChecks
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.Side
import com.arkhins.akashic.dev.SyncState
import com.arkhins.akashic.sync.AccountKey
import com.arkhins.akashic.sync.AccountKeyKind
import com.arkhins.akashic.sync.GitHubClient
import com.arkhins.akashic.sync.GitHubException
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.LeakAlert
import com.arkhins.akashic.sync.WorkflowFile
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue
import kotlinx.coroutines.runBlocking
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Secret names that come without values, Pull and Push, and what the GitHub page checks. */
class GitHubChecksTest {

    @Test fun scanningSettingsTellOffFromNotOffered() {
        fun read(json: String) = com.arkhins.akashic.sync.scanSettingsOf(kotlinx.serialization.json.Json.parseToJsonElement(json) as kotlinx.serialization.json.JsonObject)
        val on = read("""{"private":false,"owner":{"type":"User"},"security_and_analysis":{"secret_scanning":{"status":"enabled"},"secret_scanning_push_protection":{"status":"enabled"}}}""")
        assertEquals(com.arkhins.akashic.sync.ScanSettings(true, true), on)
        val off = read("""{"private":false,"owner":{"type":"User"},"security_and_analysis":{"secret_scanning":{"status":"disabled"}}}""")
        assertEquals(com.arkhins.akashic.sync.ScanSettings(false, false), off)
        // A person's private repo: GitHub doesn't offer it, whatever the field says.
        assertEquals(false, read("""{"private":true,"owner":{"type":"User"},"security_and_analysis":{"secret_scanning":{"status":"disabled"}}}""")?.offered)
        assertEquals(false, read("""{"private":true,"owner":{"type":"User"},"security_and_analysis":{"dependabot_security_updates":{"status":"disabled"}}}""")?.offered)
        // An organisation's private repo with it off can still turn it on.
        assertEquals(true, read("""{"private":true,"owner":{"type":"Organization"},"security_and_analysis":{"secret_scanning":{"status":"disabled"}}}""")?.offered)
        // Not an admin: GitHub doesn't say.
        assertEquals(null, read("""{"private":true,"owner":{"type":"User"}}"""))
    }

    private val all = { _: EnvEntry -> true }
    private fun sec(k: String, stamp: String = "2026-12-01") = RemoteValue(k, null, k, true, stamp = stamp)

    @Test fun hiddenNamesComeEmptyAndFillWithoutBeingSent() {
        val base = RemoteCopy(1, emptyList())
        val there = listOf(sec("ZZ_TOKEN"), RemoteValue("ZZ_MODE", "live", "ZZ_MODE"))
        val rows = RemoteSync.rows(emptyList(), base, there, all)
        assertEquals(Side.THERE, rows.first { it.key == "ZZ_TOKEN" }.default)
        val plan = RemoteSync.plan(emptyList(), rows, emptyMap(), all) { it.sensitive }
        val token = plan.entries.first { it.key == "ZZ_TOKEN" }
        assertEquals("", token.value)
        assertTrue(token.secret)
        assertFalse(plan.entries.first { it.key == "ZZ_MODE" }.secret)
        val after = RemoteSync.baseAfter(there, plan.entries, 2, all)
        // Waiting for its value: nothing to do, and never sent while empty.
        val again = RemoteSync.rows(plan.entries, after, there, all)
        assertEquals(SyncState.EMPTY_HERE, again.first { it.key == "ZZ_TOKEN" }.state)
        assertTrue(again.none { it.moves })
        assertEquals(listOf("ZZ_TOKEN"), RemoteSync.emptyNames(plan.entries, all))
        // Pasted: it counts as GitHub's own value.
        val (filled, base2) = RemoteSync.fill(plan.entries, after, mapOf("ZZ_TOKEN" to "t-123"))
        assertEquals("t-123", filled.first { it.key == "ZZ_TOKEN" }.value)
        assertEquals(SyncState.HIDDEN, RemoteSync.rows(filled, base2, there, all).first { it.key == "ZZ_TOKEN" }.state)
        // Typed in by hand instead: still not taken as a change to send.
        val typed = plan.entries.map { if (it.key == "ZZ_TOKEN") it.copy(value = "t-999") else it }
        assertEquals(SyncState.HIDDEN, RemoteSync.rows(typed, after, there, all).first { it.key == "ZZ_TOKEN" }.state)
    }

    @Test fun pullTakesTheirChangesAndPushSendsMine() {
        val v = { k: String, x: String -> RemoteValue(k, x, k) }
        val base = RemoteCopy(1, listOf(v("ZZ_MINE", "a"), v("ZZ_THEIRS", "a"), v("ZZ_BOTH", "a")))
        val here = listOf(EnvEntry("ZZ_MINE", "b", secret = false), EnvEntry("ZZ_THEIRS", "a", secret = false), EnvEntry("ZZ_BOTH", "mine", secret = false), EnvEntry("ZZ_NEW_HERE", "n", secret = false))
        val there = listOf(v("ZZ_MINE", "a"), v("ZZ_THEIRS", "b"), v("ZZ_BOTH", "theirs"), v("ZZ_NEW_THERE", "t"))
        val rows = RemoteSync.rows(here, base, there, all)

        val pull = RemoteSync.preset(rows, Side.THERE)
        assertEquals(Side.SKIP, pull["ZZ_MINE"]); assertEquals(Side.SKIP, pull["ZZ_NEW_HERE"])
        assertEquals(Side.THERE, pull["ZZ_BOTH"]); assertEquals(Side.THERE, pull["ZZ_NEW_THERE"])
        val pulled = RemoteSync.plan(here, rows, pull, all) { false }
        assertTrue(pulled.send.isEmpty())
        assertEquals("theirs", pulled.entries.first { it.key == "ZZ_BOTH" }.value)
        assertEquals("b", pulled.entries.first { it.key == "ZZ_MINE" }.value)

        val push = RemoteSync.preset(rows, Side.HERE)
        assertEquals(Side.SKIP, push["ZZ_NEW_THERE"])
        val pushed = RemoteSync.plan(here, rows, push, all) { false }
        assertEquals(setOf("ZZ_MINE", "ZZ_BOTH", "ZZ_THEIRS", "ZZ_NEW_HERE"), pushed.send.map { it.first.key }.toSet())
        assertTrue(pushed.remove.isEmpty())

        // After the pull, what was left for later still waits.
        val nowThere = there
        val base2 = RemoteSync.baseAfterSkipping(nowThere, pulled.entries, 2, all, base, pull.filterValues { it == Side.SKIP }.keys)
        val later = RemoteSync.rows(pulled.entries, base2, nowThere, all).associateBy { it.key }
        assertEquals(SyncState.CHANGED_HERE, later["ZZ_MINE"]!!.state)
        assertEquals(SyncState.NEW_HERE, later["ZZ_NEW_HERE"]!!.state)
        assertEquals(SyncState.SAME, later["ZZ_BOTH"]!!.state)
    }

    @Test fun findsWhatWorkflowsUse() {
        val deploy = WorkflowFile(".github/workflows/deploy.yml", """
            env:
              TOKEN: ${'$'}{{ secrets.ZZ_DEPLOY_TOKEN }}
              GH: ${'$'}{{ secrets.GITHUB_TOKEN }}
              MODE: ${'$'}{{ vars.ZZ_MODE }}
              KEY: ${'$'}{{ secrets['zz_store_pass'] }}
            # ${'$'}{{ secrets.ZZ_COMMENTED_OUT }}
        """.trimIndent())
        val ci = WorkflowFile(".github/workflows/ci.yml", "run: echo ${'$'}{{ secrets.ZZ_DEPLOY_TOKEN }} ${'$'}{{ secrets.ZZ_MISSING }}")
        val u = GitHubChecks.usage(listOf(deploy, ci), repoSecrets = listOf("ZZ_DEPLOY_TOKEN", "ZZ_OLD"), definedSecrets = listOf("ZZ_DEPLOY_TOKEN", "ZZ_OLD", "ZZ_STORE_PASS"), definedVariables = emptyList())
        assertEquals(setOf("ZZ_DEPLOY_TOKEN", "ZZ_STORE_PASS", "ZZ_MISSING"), u.secrets.keys)
        assertEquals(listOf("deploy.yml", "ci.yml"), u.secrets["ZZ_DEPLOY_TOKEN"])
        assertEquals(listOf("ZZ_MISSING"), u.missingSecrets)
        assertEquals(listOf("ZZ_MODE"), u.missingVariables)
        assertEquals(listOf("ZZ_OLD"), u.unusedSecrets)
    }

    @Test fun matchesLeaksAndKeysToTheVault() {
        val set = EnvFile(project = "zz/app", environment = "repository", kind = "github", entries = listOf(EnvEntry("ZZ_STRIPE", "sk_live_zz123456789")))
        val api = ApiKeyItem(name = "ZZ OpenAI", key = "sk-zz-abcdefghijkl")
        val found = GitHubChecks.leaks(listOf(LeakAlert(1, "Stripe key", "2026-12-01T00:00:00Z", "u", "sk_live_zz123456789"), LeakAlert(2, "OpenAI", "", "u", "sk-zz-abcdefghijkl"), LeakAlert(3, "Other", "", "u", "nothing-like-it")), listOf(set), listOf(api))
        assertEquals(listOf("zz/app · ZZ_STRIPE"), found[0].matches)
        assertEquals(listOf("ZZ OpenAI"), found[1].matches)
        assertTrue(found[2].matches.isEmpty())
        // The leaked text itself isn't kept.
        assertTrue(found.all { it.alert.secret.isEmpty() })

        val pub = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIZZzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz zz@laptop"
        assertTrue(GitHubChecks.isSshPublicKey(pub))
        assertFalse(GitHubChecks.isSshPublicKey("-----BEGIN OPENSSH PRIVATE KEY-----"))
        val onGitHub = AccountKey(7, AccountKeyKind.SSH, "ZZ laptop", pub.substringBeforeLast(' '), "2026-01-01T00:00:00Z")
        val vaultKey = ApiKeyItem(name = "ZZ laptop key", key = "private", keyId = pub)
        assertEquals(listOf("ZZ laptop key"), GitHubChecks.keyInVault(onGitHub, emptyList(), listOf(vaultKey)))
        assertTrue(GitHubChecks.keyInVault(onGitHub, emptyList(), emptyList()).isEmpty())
    }

    /** A pretend GitHub for the new calls. */
    private class Fake : Http {
        val calls = mutableListOf<String>()
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "{}")
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            calls += "$method ${url.removePrefix("https://api.github.com")}"
            val b64 = { t: String -> Base64.getMimeEncoder().encodeToString(t.toByteArray()) }
            return when {
                url.contains("/zz/off/secret-scanning") -> HttpResponse(404, """{"message":"Secret scanning is disabled on this repository."}""")
                url.contains("/secret-scanning/alerts") -> HttpResponse(200, """[{"number":3,"secret_type_display_name":"ZZ Token","created_at":"2026-12-02T00:00:00Z","html_url":"https://github.com/zz/app/security/secret-scanning/3","secret":"zz-leaked-value"}]""")
                url.endsWith("/contents/.github/workflows") -> HttpResponse(200, """[{"name":"ci.yml","path":".github/workflows/ci.yml","type":"file"},{"name":"README.md","path":".github/workflows/README.md","type":"file"}]""")
                url.endsWith("/contents/.github/workflows/ci.yml") -> HttpResponse(200, """{"content":"${b64("run: \${{ secrets.ZZ_A }}").replace("\r\n", "\\n")}","encoding":"base64"}""")
                url.contains("/actions/organization-secrets") -> HttpResponse(200, """{"total_count":1,"secrets":[{"name":"ZZ_ORG"}]}""")
                url.endsWith("/user/keys?per_page=100") -> HttpResponse(200, """[{"id":11,"key":"ssh-ed25519 AAAAzz","title":"ZZ laptop","created_at":"2026-01-01T00:00:00Z","read_only":false}]""")
                url.contains("/user/ssh_signing_keys") && method == "GET" -> HttpResponse(404, """{"message":"Not Found"}""")
                url.contains("/user/gpg_keys") && method == "GET" -> HttpResponse(200, """[{"id":22,"name":null,"key_id":"ZZ12AB34","public_key":"xsBN","emails":[{"email":"zz@example.com"}],"created_at":"2026-02-01T00:00:00Z","expires_at":null}]""")
                method == "POST" || method == "DELETE" -> HttpResponse(if (method == "POST") 201 else 204, "{}")
                else -> HttpResponse(404, "{}")
            }
        }
    }

    @Test fun readsAlertsWorkflowsAndKeys() = runBlocking {
        val http = Fake()
        val c = GitHubClient(http)
        val alerts = c.leakAlerts("t", "zz", "app")
        assertEquals("ZZ Token", alerts.single().type)
        assertEquals("zz-leaked-value", alerts.single().secret)
        assertEquals(404, assertFailsWith<GitHubException> { c.leakAlerts("t", "zz", "off") }.status)
        val files = c.workflows("t", "zz", "app")
        assertEquals(listOf(".github/workflows/ci.yml"), files.map { it.path })
        assertTrue(files.single().text.contains("secrets.ZZ_A"))
        assertEquals(listOf("ZZ_ORG"), c.orgSecrets("t", "zz", "app"))
        val (keys, refused) = c.accountKeys("t")
        assertEquals(listOf(AccountKeyKind.SSH, AccountKeyKind.GPG), keys.map { it.kind })
        assertEquals("zz@example.com", keys[1].title)
        assertEquals(listOf(AccountKeyKind.SIGNING), refused)
        c.addKey("t", AccountKeyKind.SSH, "ZZ phone", "ssh-ed25519 AAAAzz2")
        c.removeKey("t", keys[0])
        assertTrue("POST /user/keys" in http.calls)
        assertTrue("DELETE /user/keys/11" in http.calls)
    }
}
