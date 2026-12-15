package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.ActionsScope
import com.arkhins.akashic.sync.CliToken
import com.arkhins.akashic.sync.GitHubAccount
import com.arkhins.akashic.sync.GitHubCli
import com.arkhins.akashic.sync.GitHubClient
import com.arkhins.akashic.sync.GitHubState
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.PullPlan
import com.arkhins.akashic.sync.RemoteVariable
import com.arkhins.akashic.sync.RepoReach
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Signing in to GitHub with the CLI's token or a pasted one, and pulling what GitHub has. */
class GitHubCliTest {
    private class Store : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    /** A pretend api.github.com that knows one token, one repo with two environments, and its variables. */
    private class FakeGitHub(val good: String, val scopes: String? = null) : Http {
        val calls = mutableListOf<String>()
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = request("POST", url, body, headers, contentType)
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            calls += "$method ${url.removePrefix(GitHubClient.API)}"
            if (headers["Authorization"] != "Bearer $good") return HttpResponse(401, """{"message":"Bad credentials"}""")
            val path = url.removePrefix(GitHubClient.API).substringBefore('?')
            return when (path) {
                "/user" -> HttpResponse(200, """{"login":"zz-tester","name":"ZZ Tester","avatar_url":""}""", if (scopes == null) emptyMap() else mapOf("x-oauth-scopes" to scopes))
                "/user/repos" -> HttpResponse(
                    200, """[{"full_name":"zz/app","name":"app","private":true},{"full_name":"zz/site","name":"site","private":false}]""",
                    mapOf("x-github-sso" to "partial-results; organizations=1"),
                )
                "/repos/zz-org/tool" -> HttpResponse(200, """{"full_name":"zz-org/tool","name":"tool","private":true,"default_branch":"main"}""")
                "/repos/zz-org/tool/branches" -> HttpResponse(200, """[{"name":"main","commit":{"sha":"abc1234def"},"protected":true},{"name":"zz-feature","commit":{"sha":"0011223"},"protected":false}]""")
                "/repos/zz/app/environments" -> HttpResponse(200, """{"total_count":2,"environments":[{"name":"production"},{"name":"staging"}]}""")
                "/repos/zz/app/environments/staging/variables" -> HttpResponse(200, """{"total_count":1,"variables":[{"name":"ZZ_STAGE","value":"s","updated_at":""}]}""")
                else -> HttpResponse(404, """{"message":"Not Found"}""")
            }
        }
    }

    private fun openVault(): Vault = Vault(Store()).also { v -> runBlocking { v.create("correct horse battery".toCharArray()) } }

    @Test fun readsWhatTheCliPrints() {
        assertEquals(CliToken.Found("gho_zzzzzzzzzzzzzzzzzzzzzzzz"), GitHubCli.read(0, "gho_zzzzzzzzzzzzzzzzzzzzzzzz\r\n"))
        // gh couldn't be started: it isn't installed.
        assertEquals(CliToken.NoCli, GitHubCli.read(null, ""))
        // gh ran but has no account, or printed something that isn't a token.
        assertEquals(CliToken.SignedOut, GitHubCli.read(1, ""))
        assertEquals(CliToken.SignedOut, GitHubCli.read(0, "no oauth token found"))
    }

    @Test fun tidiesAPastedToken() {
        val t = "ghp_zzzzzzzzzzzzzzzzzzzzzzzzzzzz"
        assertEquals(t, GitHubCli.clean("  $t \n"))
        assertEquals(t, GitHubCli.clean("GH_TOKEN=\"$t\""))
        assertEquals(t, GitHubCli.clean("\n\n$t\nsomething else"))
        assertEquals("github_pat_11ZZZZZZZ0zzzzzzzzzzzz_zzzz", GitHubCli.clean("github_pat_11ZZZZZZZ0zzzzzzzzzzzz_zzzz"))
        assertNull(GitHubCli.clean(""))
        assertNull(GitHubCli.clean("short"))
        assertNull(GitHubCli.clean("https://github.com/settings/tokens"))
    }

    @Test fun signsInWithATokenAndNoClientId() = runBlocking {
        val token = "gho_zzzzzzzzzzzzzzzzzzzzzzzz"
        val http = FakeGitHub(token)
        val vault = openVault()
        val gh = GitHubAccount(vault, http, clientId = null)
        // No client ID no longer means "not set up": a token is enough.
        assertEquals(GitHubState.SignedOut, gh.state.value)
        assertFalse(gh.deviceFlow)

        // A wrong token is refused and nothing is kept.
        assertIs<SignInResult.Failed>(gh.signInWithToken("gho_wrongwrongwrongwrongwrong"))
        assertNull(gh.token())
        assertIs<SignInResult.Failed>(gh.signInWithToken("not a token"))

        assertEquals(SignInResult.Done("zz-tester"), gh.signInWithToken("  $token\n", "cli"))
        assertEquals(GitHubState.SignedIn("zz-tester", "ZZ Tester"), gh.state.value)
        assertEquals(token, gh.token())
        assertEquals("cli", gh.signedInWith())

        // It is kept sealed: the file doesn't hold the token in the clear, and a new session reads it back.
        assertFalse(vault.readLocalSecret(Vault.GITHUB_FILE).isNullOrEmpty())
        val again = GitHubAccount(vault, http, clientId = null).also { it.load() }
        assertEquals(token, again.token())

        gh.signOut()
        assertEquals(GitHubState.SignedOut, gh.state.value)
        assertNull(vault.readLocalSecret(Vault.GITHUB_FILE))
    }

    @Test fun listsEnvironmentsAndTheirVariables() = runBlocking {
        val token = "gho_zzzzzzzzzzzzzzzzzzzzzzzz"
        val client = GitHubClient(FakeGitHub(token))
        assertEquals(listOf("production", "staging"), client.environments(token, "zz", "app"))
        assertEquals(listOf(RemoteVariable("ZZ_STAGE", "s", "")), client.variables(token, ActionsScope("zz", "app", "staging")))
    }

    @Test fun pullBringsVariablesInAndLeavesSecretsAlone() {
        val entries = listOf(
            EnvEntry("API_KEY", "secret-stays"),
            EnvEntry("Mode", "old", secret = false),
            EnvEntry("SAME", "x", secret = false),
            // A secret with a variable's name is a different thing and is never overwritten.
            EnvEntry("REGION", "hidden"),
        )
        val remote = listOf(RemoteVariable("MODE", "new", ""), RemoteVariable("SAME", "x", ""), RemoteVariable("REGION", "eu", ""), RemoteVariable("ZZ_NEW", "n", ""))
        val plan = PullPlan.of(entries, remote)
        assertEquals(listOf("REGION", "ZZ_NEW"), plan.add.map { it.name })
        assertEquals(listOf(Triple("Mode", "old", "new")), plan.change)
        assertEquals(3, plan.size)

        val after = plan.applyTo(entries)
        assertEquals("secret-stays", after.first { it.key == "API_KEY" }.value)
        assertEquals("new", after.first { it.key == "Mode" }.value)
        assertEquals("hidden", after.first { it.key == "REGION" && it.secret }.value)
        assertEquals("eu", after.first { it.key == "REGION" && !it.secret }.value)
        assertEquals("n", after.last().value)
        assertFalse(after.last().secret)
        // Nothing left to pull once it's applied.
        assertTrue(PullPlan.of(after, remote).isEmpty)
    }

    @Test fun knowsWhetherATokenReachesPrivateRepos() = runBlocking {
        assertEquals(RepoReach.ALL, RepoReach.of("gho_x", "repo, read:org, workflow"))
        assertEquals(RepoReach.PUBLIC_ONLY, RepoReach.of("ghp_x", "public_repo, read:org"))
        assertEquals(RepoReach.PUBLIC_ONLY, RepoReach.of("ghp_x", ""))
        assertEquals(RepoReach.SELECTED, RepoReach.of("github_pat_x", null))
        assertEquals(RepoReach.UNKNOWN, RepoReach.of("ghu_x", null))

        val token = "ghp_zzzzzzzzzzzzzzzzzzzzzzzz"
        // A token with the repo scope: private repos are in reach, and the app says so.
        val full = GitHubAccount(openVault(), FakeGitHub(token, "repo, read:org"), clientId = null)
        assertIs<SignInResult.Done>(full.signInWithToken(token))
        assertEquals(GitHubState.SignedIn("zz-tester", "ZZ Tester", RepoReach.ALL), full.state.value)

        // One without it: public only.
        val narrow = GitHubAccount(openVault(), FakeGitHub(token, "public_repo"), clientId = null)
        assertIs<SignInResult.Done>(narrow.signInWithToken(token))
        assertEquals(RepoReach.PUBLIC_ONLY, (narrow.state.value as GitHubState.SignedIn).reach)
    }

    @Test fun anOlderSignInIsAskedOnceWhatItReaches() = runBlocking {
        val token = "ghp_zzzzzzzzzzzzzzzzzzzzzzzz"
        val store = Store()
        val vault = Vault(store).also { it.create("correct horse battery".toCharArray()) }
        // Signed in while GitHub sent no scopes, as a sign-in kept by an older build looks.
        assertIs<SignInResult.Done>(GitHubAccount(vault, FakeGitHub(token), clientId = null).signInWithToken(token))

        val http = FakeGitHub(token, "repo")
        val later = GitHubAccount(vault, http, clientId = null)
        later.load()
        assertEquals(RepoReach.UNKNOWN, (later.state.value as GitHubState.SignedIn).reach)
        later.refreshAccess()
        later.refreshAccess()
        assertEquals(RepoReach.ALL, (later.state.value as GitHubState.SignedIn).reach)
        assertEquals(1, http.calls.count { it == "GET /user" })
    }

    @Test fun listsPrivateReposAndFindsOneByName() = runBlocking {
        val token = "ghp_zzzzzzzzzzzzzzzzzzzzzzzz"
        val http = FakeGitHub(token)
        val client = GitHubClient(http)
        val list = client.repos(token)
        assertEquals(listOf("zz/app" to true, "zz/site" to false), list.repos.map { it.fullName to it.private })
        // An organisation held its repos back: the list says so.
        assertTrue(list.hidden)
        assertFalse(list.more)
        assertTrue(http.calls.single { it.startsWith("GET /user/repos") }.contains("visibility=all"))

        val one = client.repo(token, "https://github.com/zz-org/tool.git")
        assertEquals("zz-org/tool", one.fullName)
        assertTrue(one.private)
        assertEquals(404, runCatching { client.repo(token, "zz/none") }.exceptionOrNull().let { (it as com.arkhins.akashic.sync.GitHubException).status })
    }

    @Test fun readsARepoAndItsBranches() = runBlocking {
        val token = "ghp_zzzzzzzzzzzzzzzzzzzzzzzz"
        val client = GitHubClient(FakeGitHub(token))
        assertEquals("main", client.repo(token, "zz-org/tool").defaultBranch)
        val branches = client.branches(token, "zz-org/tool")
        assertEquals(listOf("main" to true, "zz-feature" to false), branches.map { it.name to it.protected })
        assertEquals("abc1234def", branches[0].sha)
    }

    @Test fun suggestsReposWhileTyping() {
        val known = listOf(
            com.arkhins.akashic.sync.GitHubRepo("zz/app", "app", "", true, ""),
            com.arkhins.akashic.sync.GitHubRepo("zz/site", "site", "", false, ""),
            com.arkhins.akashic.sync.GitHubRepo("zz-org/api", "api", "", true, ""),
        )
        assertEquals(listOf("zz/app", "zz/site"), com.arkhins.akashic.ui.screens.repoMatches(known, "zz/").map { it.fullName })
        assertEquals(listOf("zz-org/api"), com.arkhins.akashic.ui.screens.repoMatches(known, "https://github.com/ZZ-ORG").map { it.fullName })
        // Repos already in the project, and one typed in full, aren't offered again.
        assertEquals(listOf("zz/site"), com.arkhins.akashic.ui.screens.repoMatches(known, "zz/", skip = listOf("ZZ/App")).map { it.fullName })
        assertEquals(emptyList(), com.arkhins.akashic.ui.screens.repoMatches(known, "zz/app").map { it.fullName })
    }

    @Test fun tidiesPastedLineBreaks() {
        val tidy: (String) -> String = { com.arkhins.akashic.dev.tidyPasted(it) }
        assertEquals("{\n  \"a\": 1\n}", tidy("{\r\n  \"a\": 1\r\n}"))
        assertEquals("{\n  \"a\": 1,\n  \"b\": 2\n}\n", tidy("{\n\n  \"a\": 1,\n\n  \"b\": 2\n\n}\n"))
        assertEquals("one\ntwo\nthree", tidy("one\n\ntwo\n\nthree"))
        // Real paragraphs stay.
        assertEquals("one\ntwo\n\nthree\nfour", tidy("one\ntwo\n\nthree\nfour"))
    }
}
