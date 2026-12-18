package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.GitHubAccount
import com.arkhins.akashic.sync.GitHubState
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.sync.VercelAccount
import com.arkhins.akashic.sync.VercelState
import com.arkhins.akashic.sync.VercelTeam
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** GitHub and Vercel keep several accounts, read with one at a time, like the services signed in with a key. */
class ManyAccountsTest {
    private class Store : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    /** Knows three tokens: two people, and a second token of the first. */
    private class FakeUsers : Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = request("POST", url, body, headers, contentType)
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            val who = when (headers["Authorization"]?.removePrefix("Bearer ")) {
                ONE, ONE_AGAIN -> "zz-one" to "ZZ One"
                TWO -> "zz-two" to "ZZ Two"
                else -> return HttpResponse(401, """{"message":"Bad credentials","error":{"code":"forbidden","message":"Not authorized"}}""")
            }
            return when {
                url.contains("api.github.com/user") -> HttpResponse(200, """{"login":"${who.first}","name":"${who.second}"}""", mapOf("x-oauth-scopes" to "repo"))
                url.contains("api.vercel.com/v2/user") -> HttpResponse(200, """{"user":{"id":"u","username":"${who.first}","name":"${who.second}"}}""")
                else -> HttpResponse(404, "{}")
            }
        }
    }

    private fun openVault(): Vault = Vault(Store()).also { v -> runBlocking { v.create("correct horse battery".toCharArray()) } }

    @Test fun gitHubKeepsSeveralAccounts() = runBlocking {
        val vault = openVault()
        val gh = GitHubAccount(vault, FakeUsers(), clientId = null)
        assertIs<SignInResult.Done>(gh.signInWithToken(ONE))
        assertIs<SignInResult.Done>(gh.signInWithToken(TWO))
        // The newest is in use; the first waits beside it.
        assertEquals("zz-two", (gh.state.value as GitHubState.SignedIn).login)
        assertEquals(1, (gh.state.value as GitHubState.SignedIn).more)
        assertEquals(listOf("zz-one", "zz-two"), gh.accounts.value.map { it.name })
        assertTrue(gh.holds(ONE) && gh.holds(TWO))

        // A tap reads with the other.
        gh.use(gh.accounts.value.first { !it.current }.at)
        assertEquals(ONE, gh.token())

        // A new token for the same person replaces theirs; it isn't a third account.
        assertIs<SignInResult.Done>(gh.signInWithToken(ONE_AGAIN))
        assertEquals(2, gh.accounts.value.size)
        assertEquals(ONE_AGAIN, gh.token())

        // All of it is sealed and comes back after a lock.
        gh.forget(); gh.load()
        assertEquals(listOf("zz-one", "zz-two"), gh.accounts.value.map { it.name })
        assertEquals(ONE_AGAIN, gh.token())

        // Signing out of one leaves the other in use; the last one out signs out.
        gh.signOut()
        assertEquals(TWO, gh.token())
        gh.signOut()
        assertEquals(GitHubState.SignedOut, gh.state.value)
        assertNull(vault.readLocalSecret(Vault.GITHUB_FILE))
    }

    @Test fun vercelKeepsSeveralAccountsEachWithItsTeam() = runBlocking {
        val vault = openVault()
        val v = VercelAccount(vault, FakeUsers())
        assertIs<SignInResult.Done>(v.signInWithToken(ONE))
        v.useTeam(VercelTeam("team_zz", "zz-team", "ZZ Team"))
        assertIs<SignInResult.Done>(v.signInWithToken(TWO))
        assertEquals(VercelState.SignedIn("zz-two", "ZZ Two", "", "", 1), v.state.value)

        // Back to the first: its team comes with it.
        v.use(v.accounts.value.first { !it.current }.at)
        assertEquals("team_zz", v.teamId())
        assertEquals(ONE, v.token())

        // A rolled token for the same person keeps the team picked.
        assertIs<SignInResult.Done>(v.signInWithToken(ONE_AGAIN))
        assertEquals("team_zz", v.teamId())
        assertEquals(2, v.accounts.value.size)

        v.forget(); v.load()
        assertEquals(2, v.accounts.value.size)
        v.signOut()
        assertEquals(TWO, v.token())
    }

    /** Google hands out a token per account; Firebase answers with that account's projects and email. */
    private class FakeGoogle : Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = request("POST", url, body, headers, contentType)
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            val t = headers["Authorization"]?.removePrefix("Bearer ").orEmpty()
            val email = t.removePrefix("tok-")
            return when {
                url.contains("tokeninfo") -> HttpResponse(200, """{"email":"$email"}""")
                url.contains("/projects") -> HttpResponse(200, """{"results":[{"projectId":"zz-${email.substringBefore('@')}","displayName":"ZZ App"}]}""")
                else -> HttpResponse(404, "{}")
            }
        }
    }

    @Test fun firebaseKeepsSeveralGoogleAccounts() = runBlocking {
        val vault = openVault()
        val asked = mutableListOf<String?>()
        // The first sign-in lets Google pick; "Add" chooses another of the device's accounts.
        var picks = listOf("zz-one@example.com", "zz-two@example.com")
        val fb = com.arkhins.akashic.sync.FirebaseAccount(vault, FakeGoogle()) { _, _, account ->
            asked += account
            "tok-" + when (account) {
                null -> picks[0]
                "" -> picks[1]
                else -> account
            }
        }
        assertIs<SignInResult.Done>(fb.connect())
        assertIs<SignInResult.Done>(fb.connect(another = true))
        assertEquals(listOf("zz-one@example.com", "zz-two@example.com"), fb.accounts.value.map { it.name })
        // Tokens are asked for the account in use, by email.
        assertEquals("tok-zz-two@example.com", fb.accessToken())
        fb.use(fb.accounts.value.first { !it.current }.at)
        assertEquals("tok-zz-one@example.com", fb.accessToken())
        assertEquals("zz-one@example.com", asked.last())
        // The same account again isn't a third.
        picks = listOf("zz-one@example.com", "zz-one@example.com")
        fb.connect(another = true)
        assertEquals(2, fb.accounts.value.size)
    }

    private companion object {
        const val ONE = "ghp_zzoneoneoneoneoneoneoneone"
        const val ONE_AGAIN = "ghp_zzoneagainagainagainagain"
        const val TWO = "ghp_zztwotwotwotwotwotwotwotwo"
    }
}
