package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.DeployStatus
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.sync.VercelAccount
import com.arkhins.akashic.sync.VercelClient
import com.arkhins.akashic.sync.VercelState
import com.arkhins.akashic.sync.VercelTeam
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Reading Vercel: the sign-in, projects, domains and their DNS, and deployments. */
class VercelTest {
    private class Store : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    /** A pretend api.vercel.com with one token, two projects and one team. */
    private class FakeVercel(val good: String) : Http {
        val calls = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = request("POST", url, body, headers, contentType)
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            calls += "$method ${url.removePrefix(VercelClient.API)}"
            if (headers["Authorization"] != "Bearer $good") return HttpResponse(403, """{"error":{"code":"forbidden","message":"Not authorized"}}""")
            val path = url.removePrefix(VercelClient.API).substringBefore('?')
            // Asked for on its own, a value Vercel's list left locked comes back decrypted.
            if (method == "GET" && path == "/v1/projects/zz-app/env/e6")
                return HttpResponse(200, """{"id":"e6","key":"ZZ_LOCKED","value":"zz-unlocked","type":"encrypted","decrypted":true,"target":["production"]}""")
            if (path.startsWith("/v10/projects/zz-app/env") || path.startsWith("/v9/projects/zz-app/env")) {
                bodies += "$method $path ${body.orEmpty()}"
                return when (method) {
                    "GET" -> HttpResponse(200, """{"envs":[
                        {"id":"e1","key":"ZZ_PLAIN","value":"p1","type":"plain","target":["production","preview"],"gitBranch":null},
                        {"id":"e2","key":"ZZ_ENC","value":"secret1","type":"encrypted","decrypted":true,"target":["production"]},
                        {"id":"e3","key":"ZZ_SENS","value":"","type":"sensitive","target":["production"]},
                        {"id":"e4","key":"ZZ_DEV","value":"d","type":"encrypted","decrypted":true,"target":"development"},
                        {"id":"e5","key":"ZZ_BRANCH","value":"b","type":"plain","target":["preview"],"gitBranch":"zz-feature"},
                        {"id":"e6","key":"ZZ_LOCKED","value":"zzEncryptedBlob","type":"encrypted","decrypted":false,"target":["production"]}
                    ]}""")
                    "POST" -> HttpResponse(201, """{"created":{"id":"e9"},"failed":[]}""")
                    else -> HttpResponse(200, "{}")
                }
            }
            if (method != "GET") return HttpResponse(405, "{}")
            return when (path) {
                "/v2/user" -> HttpResponse(200, """{"user":{"id":"u1","username":"zz-tester","name":"ZZ Tester"}}""")
                "/v2/teams" -> HttpResponse(200, """{"teams":[{"id":"team_zz","slug":"zz-team","name":"ZZ Team"}],"pagination":{"count":1,"next":null,"prev":null}}""")
                "/v10/projects" -> HttpResponse(200, """[{"id":"prj_zz1","name":"zz-app","framework":"nextjs","updatedAt":1765500000000,   "link":{"type":"github","org":"zz-tester","repo":"zz-app","productionBranch":"main"},   "latestDeployments":[{"uid":"dpl_1","url":"zz-app-1.vercel.app","createdAt":1765500000000,"readyState":"READY","target":"production"}]},  {"id":"prj_zz2","name":"zz-site","framework":"vite","updatedAt":1765400000000,   "latestDeployments":[{"uid":"dpl_2","url":"zz-site-2.vercel.app","createdAt":1765400000000,"readyState":"ERROR","target":"production"}]}]""")
                "/v9/projects/prj_zz1/domains" -> HttpResponse(200, """{"domains":[{"name":"zz-app.vercel.app","verified":true},{"name":"zz-example.com","verified":true},{"name":"www.zz-example.com","verified":true,"redirect":"zz-example.com"},{"name":"beta.zz-example.com","verified":true,"gitBranch":"zz-feature"}],"pagination":{"count":4,"next":null,"prev":null}}""")
                "/v6/domains/zz-example.com/config" -> HttpResponse(200, """{"misconfigured":true,"configuredBy":null,"recommendedCNAME":[],"recommendedIPv4":[{"rank":1,"value":["76.76.21.21"]}],"acceptedChallenges":[]}""")
                "/v6/domains/beta.zz-example.com/config" -> HttpResponse(200, """{"misconfigured":false,"configuredBy":"CNAME","recommendedCNAME":[{"rank":1,"value":"cname.vercel-dns.com."}],"recommendedIPv4":[],"acceptedChallenges":[]}""")
                "/v7/deployments" -> HttpResponse(200, """{"deployments":[  {"uid":"dpl_1","url":"zz-app-1.vercel.app","createdAt":1765500000000,"readyState":"READY","target":"production","meta":{"githubCommitRef":"main","githubCommitSha":"9f1c2ab77aa","githubCommitMessage":"ZZ fix the login page"}},  {"uid":"dpl_3","url":"zz-app-3.vercel.app","createdAt":1765490000000,"readyState":"BUILDING","target":null,"meta":{"githubCommitRef":"zz-feature","githubCommitSha":"c0ffee1234","githubCommitMessage":"ZZ try a new header"}},  {"uid":"dpl_4","url":"zz-app-4.vercel.app","createdAt":1765480000000,"readyState":"ERROR","target":null,"errorMessage":"Command \"npm run build\" exited with 1","meta":{"githubCommitRef":"zz-feature","githubCommitSha":"0011223344","githubCommitMessage":"ZZ broken build"}} ],"pagination":{"count":3,"next":null,"prev":null}}""")
                else -> HttpResponse(404, """{"error":{"code":"not_found","message":"Not found"}}""")
            }
        }
    }

    private val token = "zzVercelTokenzzzzzzzzzzzz"

    @Test fun signsInAndPicksATeam() = runBlocking {
        val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
        val http = FakeVercel(token)
        val v = VercelAccount(vault, http)
        assertIs<SignInResult.Failed>(v.signInWithToken("zzWrongTokenzzzzzzzzzzzzz"))
        assertIs<SignInResult.Done>(v.signInWithToken(token))
        assertEquals(VercelState.SignedIn("zz-tester", "ZZ Tester", "", ""), v.state.value)
        v.useTeam(VercelTeam("team_zz", "zz-team", "ZZ Team"))
        assertEquals("team_zz", v.teamId())
        // Kept sealed in the vault, and read back after a lock.
        v.forget(); v.load()
        assertEquals(VercelState.SignedIn("zz-tester", "ZZ Tester", "team_zz", "ZZ Team"), v.state.value)
        v.client!!.projects(token, v.teamId())
        assertTrue(http.calls.last().contains("teamId=team_zz"))
        v.signOut()
        assertEquals(VercelState.SignedOut, v.state.value)
    }

    @Test fun readsProjectsDomainsAndDeployments() = runBlocking {
        val c = VercelClient(FakeVercel(token))
        val projects = c.projects(token, null)
        assertEquals(listOf("zz-app", "zz-site"), projects.map { it.name })
        assertEquals("zz-tester/zz-app", projects[0].repo)
        assertEquals(DeployStatus.READY, projects[0].current?.status)
        assertEquals(DeployStatus.ERROR, projects[1].current?.status)

        val domains = c.domains(token, "prj_zz1", null)
        assertEquals(4, domains.size)
        assertEquals("zz-example.com", domains.first { it.name.startsWith("www.") }.redirect)
        val bad = c.domainCheck(token, "zz-example.com", null)
        assertTrue(bad.misconfigured)
        assertEquals("76.76.21.21", bad.ipv4)
        assertEquals("cname.vercel-dns.com.", c.domainCheck(token, "beta.zz-example.com", null).cname)

        val deps = c.deployments(token, "prj_zz1", null)
        assertEquals(listOf(DeployStatus.READY, DeployStatus.BUILDING, DeployStatus.ERROR), deps.map { it.status })
        assertTrue(deps[0].production)
        assertEquals("zz-feature", deps[1].branch)
        assertTrue(deps[2].errorMessage.contains("npm run build"))
    }

    @Test fun readsAndWritesEnvironmentVariables() = runBlocking {
        val http = FakeVercel(token)
        val c = VercelClient(http)
        val envs = c.envs(token, "zz-app", "team_zz")
        assertTrue(http.calls.any { it.contains("/env?decrypt=true") && it.contains("teamId=team_zz") })
        // Only the locked one is asked for again, with the team.
        assertEquals(listOf("GET /v1/projects/zz-app/env/e6?teamId=team_zz"), http.calls.filter { it.contains("/v1/projects/") })
        val prod = envs.filter { it.usedIn("production", "") }.associateBy { it.key }
        assertEquals(setOf("ZZ_PLAIN", "ZZ_ENC", "ZZ_SENS", "ZZ_LOCKED"), prod.keys)
        assertEquals("secret1", prod["ZZ_ENC"]!!.value)
        assertEquals("zz-unlocked", prod["ZZ_LOCKED"]!!.value)
        assertNull(prod["ZZ_SENS"]!!.value)
        assertEquals(listOf("ZZ_DEV"), envs.filter { it.usedIn("development", "") }.map { it.key })
        assertEquals(listOf("ZZ_BRANCH"), envs.filter { it.usedIn("preview", "zz-feature") }.map { it.key })

        c.addEnv(token, "zz-app", "team_zz", "ZZ_NEW", "v", false, "production")
        assertTrue(http.bodies.last().startsWith("POST /v10/projects/zz-app/env"))
        assertTrue(http.bodies.last().contains("\"target\":[\"production\"]") && http.bodies.last().contains("\"type\":\"encrypted\""))
        assertTrue(http.calls.last().endsWith("?teamId=team_zz"))
        c.editEnv(token, "zz-app", null, "e1", targets = listOf("preview"))
        assertTrue(http.bodies.last().startsWith("PATCH /v9/projects/zz-app/env/e1") && http.bodies.last().contains("\"target\":[\"preview\"]"))
        c.removeEnv(token, "zz-app", null, "e2")
        assertTrue(http.bodies.last().startsWith("DELETE /v9/projects/zz-app/env/e2"))
    }

    @Test fun readsTheCliToken() {
        assertEquals(token, VercelAccount.cliToken("""{"// Note": "This is your Vercel credentials file.", "token": "$token"}"""))
        assertNull(VercelAccount.cliToken("""{"// Note": "signed out"}"""))
        assertNull(VercelAccount.cliToken("not json"))
    }

    /** A pretend Vercel whose project list can change between reads, or fail. */
    private class Changing(var names: List<Pair<String, String>>, var status: Int = 200) : Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "{}")
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse = when {
            url.contains("/v2/user") -> HttpResponse(200, """{"user":{"id":"u1","username":"zz-tester","name":"ZZ Tester"}}""")
            url.contains("/v2/teams") -> HttpResponse(200, """{"teams":[]}""")
            url.contains("/v10/projects") -> if (status != 200) HttpResponse(status, """{"error":{"message":"zz down"}}""")
                else HttpResponse(200, names.joinToString(",", "[", "]") { """{"id":"${it.first}","name":"${it.second}"}""" })
            else -> HttpResponse(404, "{}")
        }
    }

    @Test fun aProjectDeletedOnVercelIsNoticedOnceAndKeptOnRecord() = runBlocking {
        val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
        val http = Changing(listOf("prj_zz1" to "zz-app", "prj_zz2" to "zz-site"))
        val v = VercelAccount(vault, http)
        assertIs<SignInResult.Done>(v.signInWithToken(token))
        // The first read only records what's there.
        assertTrue(v.refreshProjects().isEmpty())
        assertTrue(v.gone.value.isEmpty())

        http.names = listOf("prj_zz1" to "zz-app")
        assertEquals(listOf("zz-site"), v.refreshProjects().map { it.name })
        assertEquals(listOf("prj_zz2"), v.gone.value.map { it.id })
        assertTrue(v.gone.value.single().goneAt > 0)
        // Told once, not at every read; and the page's own project list no longer holds it.
        assertTrue(v.refreshProjects().isEmpty())
        assertEquals(listOf("zz-app"), v.knownProjects().map { it.name })

        // Still on record after a lock.
        v.forget(); v.load()
        assertEquals(listOf("zz-site"), v.gone.value.map { it.name })

        // Keeping the copy leaves it marked; forgetting drops it.
        v.quietGone("prj_zz2")
        assertTrue(v.gone.value.single().quiet)
        v.forgetGone("prj_zz2")
        assertTrue(v.gone.value.isEmpty())
        assertTrue(v.refreshProjects().isEmpty())
    }

    @Test fun nothingIsCalledDeletedWhenVercelCannotBeReadOrTheListMayBeCut() = runBlocking {
        val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
        val http = Changing(listOf("prj_zz1" to "zz-app", "prj_zz2" to "zz-site"))
        val v = VercelAccount(vault, http)
        v.signInWithToken(token); v.refreshProjects()
        // Vercel is down, or the token stopped working: nothing is deleted.
        http.status = 500
        assertTrue(v.refreshProjects().isEmpty())
        http.status = 403
        assertTrue(v.refreshProjects().isEmpty())
        assertTrue(v.gone.value.isEmpty())
        // A full page may have more projects behind it, so a missing one proves nothing.
        http.status = 200
        http.names = (1..VercelClient.PAGE).map { "prj_zzn$it" to "zz-n$it" }
        assertTrue(v.refreshProjects().isEmpty())
        assertTrue(v.gone.value.isEmpty())
        // An empty answer where many projects were: more likely a token that sees less than a mass deletion.
        http.names = emptyList()
        assertTrue(v.refreshProjects().isEmpty())
        assertTrue(v.gone.value.isEmpty())
    }

    @Test fun aProjectMadeAgainUnderItsNameIsNotGoneAndA404MarksOneSeenBefore() = runBlocking {
        val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
        val http = Changing(listOf("prj_zz1" to "zz-app", "prj_zz2" to "zz-site"))
        val v = VercelAccount(vault, http)
        v.signInWithToken(token); v.refreshProjects()
        // The project's own page got "not found".
        assertEquals("zz-site", v.markGone("prj_zz2")?.name)
        assertNull(v.markGone("prj_zz2"))
        assertNull(v.markGone("prj_never_seen"))
        assertEquals(listOf("zz-site"), v.gone.value.map { it.name })
        // Made again on Vercel under the same name, with a new id.
        http.names = listOf("prj_zz1" to "zz-app", "prj_zz9" to "zz-site")
        assertTrue(v.refreshProjects().isEmpty())
        assertTrue(v.gone.value.isEmpty())
    }

    @Test fun whatTheVaultPointsAtButVercelNeverHadIsFoundDeleted() = runBlocking {
        val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
        val http = Changing(listOf("prj_zz1" to "zz-app", "prj_zz2" to "zz-site"))
        val v = VercelAccount(vault, http)
        v.signInWithToken(token); v.refreshProjects()
        // Everything the vault points at is there: nothing is asked and nothing found.
        assertTrue(v.findLost(mapOf("prj_zz1" to "ZZ Main"), setOf("zz-site")).isEmpty())
        // Vercel can't be read: nothing is decided.
        http.status = 500
        assertTrue(v.findLost(mapOf("prj_zzold" to "zz-old"), setOf("zz-lost")).isEmpty())
        assertTrue(v.gone.value.isEmpty())
        // A set linked to a project deleted before it was ever recorded, and a connected name that's nowhere.
        http.status = 200
        val found = v.findLost(mapOf("prj_zzold" to "zz-old", "prj_zz1" to "ZZ Main"), setOf("zz-lost", "zz-app", "zz-old"))
        assertEquals(setOf("prj_zzold", "name:zz-lost"), found.map { it.id }.toSet())
        assertEquals(setOf("zz-old", "zz-lost"), v.gone.value.map { it.name }.toSet())
        // Found once.
        assertTrue(v.findLost(mapOf("prj_zzold" to "zz-old"), setOf("zz-lost")).isEmpty())
        // Removing it from Akashic drops the record.
        v.forgetGone("prj_zzold"); v.forgetGone("name:zz-lost")
        assertTrue(v.gone.value.isEmpty())
    }
}
