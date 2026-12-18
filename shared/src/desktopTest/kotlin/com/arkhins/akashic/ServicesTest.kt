package com.arkhins.akashic

import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.GITHUB_CLASSIC_TOKENS
import com.arkhins.akashic.dev.guessIssuer
import com.arkhins.akashic.dev.tokenKind
import com.arkhins.akashic.dev.tokenPage
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.ui.AddTarget
import com.arkhins.akashic.ui.screens.SavePlace
import com.arkhins.akashic.ui.screens.GetHere
import com.arkhins.akashic.ui.screens.Into
import com.arkhins.akashic.ui.screens.LiveScope
import com.arkhins.akashic.ui.screens.RemoteName
import com.arkhins.akashic.sync.RemoteSecret
import com.arkhins.akashic.sync.RemoteVariable
import com.arkhins.akashic.sync.VercelEnv
import com.arkhins.akashic.sync.CfVar
import com.arkhins.akashic.ui.screens.connection
import com.arkhins.akashic.ui.screens.looseOf
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.fullName
import com.arkhins.akashic.dev.netlifyContextLabel
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.serviceLabel
import com.arkhins.akashic.platform.localStamp
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.NetlifyClient
import com.arkhins.akashic.sync.NetlifyEnv
import com.arkhins.akashic.sync.NetlifyException
import com.arkhins.akashic.ui.screens.CfRemote
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.ProjectItem
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Supabase, Neon, Cloudflare and Netlify as kinds of their own, and Netlify as the app reads it. ZZ data only. */
class ServicesTest {
    class FakeNetlify : Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "{}")
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            if (headers["Authorization"] != "Bearer $TOKEN") return HttpResponse(401, """{"code":401,"message":"Access Denied"}""")
            if (method != "GET") return HttpResponse(405, "{}")
            val path = url.removePrefix(NetlifyClient.API).substringBefore('?')
            val query = url.substringAfter('?', "")
            return when {
                path == "/user" -> HttpResponse(200, """{"id":"u_zz","full_name":"Zed Zulu","email":"zz@zz.test"}""")
                path == "/sites" -> HttpResponse(200, if ("page=1" in query) """[
                    {"id":"site_zz_2","name":"zz-shop","url":"http://zz-shop.netlify.app","ssl_url":"https://zz-shop.netlify.app","custom_domain":"shop.zz-example.com",
                     "account_id":"acc_zz","account_name":"ZZ Team","account_slug":"zz-team","updated_at":"2026-12-01T10:00:00Z",
                     "build_settings":{"provider":"github","repo_path":"zz/shop","repo_branch":"main"}},
                    {"id":"site_zz_1","name":"zz-docs","url":"http://zz-docs.netlify.app","account_id":"acc_zz","account_slug":"zz-team","build_settings":{}}]""" else "[]")
                path == "/sites/site_zz_2" -> HttpResponse(200, """{"id":"site_zz_2","name":"zz-shop","ssl_url":"https://zz-shop.netlify.app","account_id":"acc_zz","account_name":"ZZ Team","build_settings":{"repo_path":"zz/shop","repo_branch":"main"}}""")
                path == "/accounts/acc_zz/env" && "site_id=site_zz_2" in query -> HttpResponse(200, """[
                    {"key":"ZZ_API_URL","scopes":["builds","runtime"],"is_secret":false,"values":[
                        {"id":"v1","value":"https://api.zz-example.com","context":"all"},
                        {"id":"v2","value":"http://localhost:8888","context":"dev"},
                        {"id":"v3","value":"https://next.zz-example.com","context":"branch","context_parameter":"next"}]},
                    {"key":"ZZ_STRIPE_KEY","scopes":["functions"],"is_secret":true,"values":[
                        {"id":"v4","value":"","context":"production"},
                        {"id":"v5","value":"zz_test_key","context":"dev"}]},
                    {"key":"ZZ_PREVIEW_ONLY","is_secret":false,"values":[{"id":"v6","value":"1","context":"deploy-preview"}]}]""")
                else -> HttpResponse(404, """{"code":404,"message":"Not Found"}""")
            }
        }
    }

    companion object {
        const val TOKEN = "nfp_zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"
    }

    private fun set(kind: String, service: String, project: String = "zz-app", environment: String = "") =
        EnvFile(project = project, environment = environment, entries = emptyList(), kind = kind, service = service)

    @Test fun namedServicesAreKindsOfTheirOwnAndStoredAsBefore() {
        // The four are told from the name an older version typed in under "Other service".
        assertEquals(Service.SUPABASE, set("other", "Supabase").serviceKind)
        assertEquals(Service.NEON, set("other", "neon").serviceKind)
        assertEquals(Service.CLOUDFLARE, set("other", " Cloudflare ").serviceKind)
        assertEquals(Service.NETLIFY, set("other", "NETLIFY").serviceKind)
        assertEquals(Service.AWS, set("other", "AWS").serviceKind)
        assertEquals(Service.OTHER, set("other", "ZZ Render").serviceKind)
        assertEquals(Service.VERCEL, set("vercel", "").serviceKind)
        assertEquals(Service.ENV, set("zz-unknown", "").serviceKind)
        // What is written stays what older versions and other devices read.
        Service.entries.filter { it.named }.forEach { s ->
            assertEquals("other", s.storedKind)
            assertEquals(s.label, s.storedService("zz typed"))
            assertEquals(s, Service.of(s.storedKind, s.storedService("")))
            // The editor is opened with the service's own word.
            assertEquals(s, Service.of(s.id))
        }
        assertEquals(setOf(Service.SUPABASE, Service.NEON, Service.CLOUDFLARE, Service.NETLIFY, Service.AWS), Service.entries.filter { it.named }.toSet())
        assertEquals("ZZ Render", Service.OTHER.storedService(" ZZ Render "))
        assertEquals("", Service.VERCEL.storedService("zz"))
        assertEquals("vercel", Service.VERCEL.storedKind)
    }

    @Test fun namesAndPlacesReadByService() {
        val netlify = set("other", "Netlify", "zz-shop", "deploy-preview")
        assertEquals("Netlify", netlify.serviceLabel)
        assertEquals("zz-shop · Netlify", netlify.fullName())
        assertEquals("Deploy previews", netlify.scopeName())
        assertEquals("Deploy previews", netlify.childLabel())
        assertEquals("Branch · next", netlifyContextLabel("branch:next"))
        assertEquals("Worker", set("other", "Cloudflare", "zz-worker", "worker").childLabel())
        assertEquals("Keys", set("other", "Supabase").childLabel())
        assertEquals("ZZ Render", set("other", "ZZ Render").serviceLabel)
        // Sets saved from Neon and Supabase before are still found as theirs.
        assertTrue(DbSets.isNeon(set("other", DbSets.NEON)) && DbSets.isSupabase(set("other", DbSets.SUPABASE)))
        assertTrue(!DbSets.isNeon(set("other", "ZZ Render")) && !DbSets.isSupabase(set("neon", "")))
    }

    @Test fun aSetIsTheSameUnderItsNewKind() {
        val kept = set("other", "Netlify", "zz-shop", "production")
        // Saved again from the Netlify editor, or typed under "Other service" as Netlify: the same set.
        assertTrue(SetPlaces.sameSet(kept, "", Service.NETLIFY, "", "zz-shop", "production", "", ""))
        assertTrue(SetPlaces.sameSet(kept, "", Service.OTHER, "netlify", "zz-shop", "production", "", ""))
        assertTrue(!SetPlaces.sameSet(kept, "", Service.CLOUDFLARE, "", "zz-shop", "production", "", ""))
        assertTrue(!SetPlaces.sameSet(kept, "", Service.NETLIFY, "", "zz-shop", "dev", "", ""))
        val other = set("other", "ZZ Render", "zz-shop", "prod")
        assertTrue(SetPlaces.sameSet(other, "", Service.OTHER, "zz render", "zz-shop", "prod", "", ""))
        assertTrue(!SetPlaces.sameSet(other, "", Service.OTHER, "ZZ Fly", "zz-shop", "prod", "", ""))
        assertEquals(listOf("deploy-preview", "branch-deploy", "dev"), SetPlaces.missing(Service.NETLIFY, listOf(kept)))
    }

    @Test fun hostingSitsWithTheAppsRepo() {
        val one = ProjectItem(name = "ZZ Shop", repos = listOf("zz/shop"))
        // Where it runs belongs to the one repo; what it connects to belongs to the project.
        assertEquals("zz/shop", ProjectTrees.repoFor(one, "", Service.NETLIFY))
        assertEquals("zz/shop", ProjectTrees.repoFor(one, "", Service.CLOUDFLARE))
        assertEquals("", ProjectTrees.repoFor(one, "", Service.SUPABASE))
        assertEquals("", ProjectTrees.repoFor(one, "", Service.NEON))
        assertEquals(setOf(Service.VERCEL, Service.NETLIFY, Service.CLOUDFLARE), Service.HOSTING)
    }

    @Test fun savedCopiesGoWhereTheUserCameFrom() {
        val home = set("other", "Neon").copy(projectId = "p_zz", repo = "zz/api", app = "app_zz_api")
        // From an app's page: that app, whatever else is known.
        assertEquals("zz/shop" to "app_zz_shop", SavePlace.from(AddTarget("p_zz", "app_zz_shop", "zz/shop"), "p_zz", home, "p_zz" to "zz/other"))
        assertEquals("" to "app_zz_norepo", SavePlace.from(AddTarget("p_zz", "app_zz_norepo", ""), "p_zz", null, null))
        // From the project's own page: beside the set that already uses it, else under the repo it builds from.
        assertEquals("zz/api" to "app_zz_api", SavePlace.from(AddTarget("p_zz", "", ""), "p_zz", home, "p_zz" to "zz/other"))
        assertEquals("zz/other" to "", SavePlace.from(AddTarget("p_zz", "", ""), "p_zz", null, "p_zz" to "zz/other"))
        // What is known about another project says nothing here.
        assertEquals("" to "", SavePlace.from(AddTarget("p_zz", "", ""), "p_zz", home.copy(projectId = "p_other"), "p_other" to "zz/other"))
    }

    @Test fun savedSetsNotInAProjectAreOfferedToLink() {
        val projects = listOf(ProjectItem(id = "p_zz", name = "ZZ Shop"))
        val sets = listOf(
            set("other", "Netlify", "zz-shop", "production"), set("other", "Netlify", "zz-shop", "dev"),
            set("other", "Netlify", "zz-docs", "production").copy(projectId = "p_zz"),
            // A set whose project was deleted counts as loose.
            set("other", "Netlify", "zz-old", "production").copy(projectId = "p_gone"),
            set("other", "Supabase", "zz-shop"), set("other", "ZZ Render", "zz-api", "prod"),
        )
        val netlify = looseOf(sets, projects, Service.NETLIFY)
        assertEquals(listOf("zz-old", "zz-shop"), netlify.map { it.name })
        assertEquals(listOf("production", "dev"), netlify.last().sets.map { it.environment }.sortedByDescending { it })
        assertEquals(listOf("zz-shop"), looseOf(sets, projects, Service.SUPABASE).map { it.name })
        assertEquals(listOf("ZZ Render"), looseOf(sets, projects, Service.OTHER).map { it.label })
        assertTrue(looseOf(sets, projects, Service.NEON).isEmpty())
        // The four the app signs in to can be picked from the account.
        assertEquals(Service.entries.filter { it.named }, Service.entries.filter { it.connection() != null })
    }

    @Test fun tokensSayTheirKind() {
        val tail = "Zz0".repeat(12)
        assertEquals("Fine-grained", tokenKind("github_pat_$tail"))
        assertEquals("Classic", tokenKind(" ghp_$tail "))
        assertEquals("OAuth", tokenKind("gho_$tail"))
        assertEquals("Live", tokenKind("sk_live_$tail"))
        assertEquals("Test", tokenKind("rk_test_$tail"))
        assertEquals("User token", tokenKind("cfut_$tail"))
        assertEquals("Account token", tokenKind("cfat_$tail"))
        assertEquals("Secret", tokenKind("sb_secret_$tail"))
        assertNull(tokenKind("ghp_short"))
        assertNull(tokenKind("npm_$tail"))
        assertNull(tokenKind(""))
        // Both are GitHub's, and each has its own page.
        assertEquals("GitHub" to true, guessIssuer("github_pat_$tail"))
        assertEquals("GitHub" to true, guessIssuer("ghp_$tail"))
        assertEquals(GITHUB_CLASSIC_TOKENS, tokenPage("ghp_$tail"))
        assertNull(tokenPage("github_pat_$tail"))
        // The tag is left out when the scope already says it.
        val key = ApiKeyItem(name = "ZZ CI", service = "GitHub", key = "ghp_$tail", kind = "token")
        assertEquals("Classic", key.typeTag)
        assertNull(key.copy(scope = "classic, repo").typeTag)
        assertNull(key.copy(key = "zz-plain-value-0000").typeTag)
    }

    @Test fun whatAServiceHoldsBecomesSetsOnlyWhereNothingIsSavedYet() = runBlocking {
        val into = Into("p_zz", "zz/shop", "app_zz_shop")
        // GitHub: the repository and each environment; a variable with its value, a secret as its name.
        val live = listOf(
            LiveScope(null, listOf(RemoteSecret("ZZ_SIGNING_KEY", "2026-12-01T10:00:00Z")), listOf(RemoteVariable("ZZ_CHANNEL", "beta", "2026-12-01T10:00:00Z"))),
            LiveScope("production", listOf(RemoteSecret("ZZ_DEPLOY_KEY", "2026-12-01T10:00:00Z")), emptyList()),
            LiveScope("empty-zz", emptyList(), emptyList()),
        )
        val project = ProjectItem(id = "p_zz", name = "ZZ Shop", repos = listOf("zz/shop"))
        val both = GetHere.github("zz/shop", live, emptyList(), project)
        assertEquals(listOf("Repository", "production environment"), both.map { it.label })
        assertEquals(listOf(2 to 1, 1 to 1), both.map { it.values to it.hidden })
        // What the pull-up lists: the variable with its value first, then the secret by its name.
        fun List<RemoteName>.told() = map { Triple(it.name, it.value, it.secret) }
        assertEquals(listOf(Triple("ZZ_CHANNEL", "beta", false), Triple("ZZ_SIGNING_KEY", null, true)), both.first().names.told())
        val repoSet = both.first().make()
        assertEquals("p_zz", repoSet.projectId)
        assertEquals(mapOf("ZZ_CHANNEL" to "beta", "ZZ_SIGNING_KEY" to ""), repoSet.entries.associate { it.key to it.value })
        assertEquals(listOf(false, true), repoSet.entries.map { it.secret })
        // Once the repository's set is kept, only the environment is still to get; another repo's set doesn't count.
        val other = repoSet.copy(project = "zz/other")
        assertEquals(listOf("production environment"), GetHere.github("zz/shop", live, listOf(repoSet, other), project).map { it.label })
        assertEquals(2, GetHere.github("zz/shop", live, listOf(other), project).size)
        assertEquals(
            "Each of Repository, production environment becomes a config here, with 1 value filled in. 2 secrets come as names to paste into: GitHub never gives those back.",
            GetHere.says("GitHub", both),
        )
        assertEquals("Preview becomes a config here, with 1 value filled in.", GetHere.says("Vercel", GetHere.vercel("prj_zz", "zz-shop", listOf(VercelEnv("e1", "ZZ_API_URL", "x", "plain", listOf("preview"), "", 0)), emptyList(), Into("", "", ""))))

        // Vercel: one set per environment that holds something, and per preview branch with values of its own.
        val envs = listOf(
            VercelEnv("e1", "ZZ_API_URL", "https://api.zz-example.com", "plain", listOf("production", "preview"), "", 0),
            VercelEnv("e2", "ZZ_STRIPE_KEY", null, "sensitive", listOf("production"), "", 0),
            VercelEnv("e3", "ZZ_API_URL", "https://next.zz-example.com", "plain", listOf("preview"), "next", 0),
        )
        val vercel = GetHere.vercel("prj_zz", "zz-shop", envs, emptyList(), into, at = 1_000)
        assertEquals(listOf("Production", "Preview", "Preview · next"), vercel.map { it.label })
        assertEquals(listOf(2 to 1, 1 to 0, 1 to 0), vercel.map { it.values to it.hidden })
        assertEquals(listOf(Triple("ZZ_API_URL", "https://api.zz-example.com", false), Triple("ZZ_STRIPE_KEY", null, true)), vercel.first().names.told())
        // An encrypted value comes back, and is still a secret: it shows as dots until tapped.
        val encrypted = GetHere.vercel("prj_zz", "zz-shop", listOf(VercelEnv("e9", "ZZ_TOKEN", "zz-token-0001", "encrypted", listOf("production"), "", 0)), emptyList(), into)
        assertEquals(listOf(Triple("ZZ_TOKEN", "zz-token-0001", true)), encrypted.first().names.told())
        val production = vercel.first().make()
        assertEquals(listOf("vercel", "production", "prj_zz", "p_zz", "zz/shop", "app_zz_shop"), production.run { listOf(kind, environment, remoteId, projectId, repo, app) })
        assertEquals(mapOf("ZZ_API_URL" to "https://api.zz-example.com", "ZZ_STRIPE_KEY" to ""), production.entries.associate { it.key to it.value })
        assertEquals(listOf("Preview", "Preview · next"), GetHere.vercel("prj_zz", "zz-shop", envs, listOf(production), into).map { it.label })

        // Netlify: each deploy context that has variables; the ones kept already are left alone.
        val c = NetlifyClient(FakeNetlify())
        val site = c.site(TOKEN, "site_zz_2")!!
        val vars = c.env(TOKEN, "acc_zz", "site_zz_2")
        val netlify = GetHere.netlify(site, "zz-shop", vars, emptyList(), into)
        assertEquals(listOf("Production", "Deploy previews", "Branch deploys", "Local development", "Branch · next"), netlify.map { it.label })
        assertEquals(1, netlify.first().hidden)
        assertEquals(listOf(Triple("ZZ_API_URL", "https://api.zz-example.com", false), Triple("ZZ_STRIPE_KEY", null, true)), netlify.first().names.told())
        // Local development is the one context Netlify gives a secret's value for.
        assertEquals(Triple("ZZ_STRIPE_KEY", "zz_test_key", true), netlify.first { it.label == "Local development" }.names.told().last())
        val kept = netlify.first().make()
        assertEquals(Service.NETLIFY, kept.serviceKind)
        assertEquals(listOf("production", "site_zz_2", "p_zz", "zz/shop", "app_zz_shop"), kept.run { listOf(environment, remoteId, projectId, repo, app) })
        assertEquals(4, GetHere.netlify(site, "zz-shop", vars, listOf(kept), into).size)

        // Cloudflare: Pages' production and preview, skipping an empty one and one kept before.
        val remote = CfRemote(false, "acc_zz", "zz-site")
        val pages = listOf("production" to listOf(CfVar("ZZ_MODE", "live", false), CfVar("ZZ_STRIPE_KEY", null, true)), "preview" to emptyList())
        val cloudflare = GetHere.cloudflare(remote, "zz-site", pages, emptyList(), into)
        assertEquals(listOf("Production"), cloudflare.map { it.label })
        assertEquals(2 to 1, cloudflare.first().let { it.values to it.hidden })
        assertEquals(listOf(Triple("ZZ_MODE", "live", false), Triple("ZZ_STRIPE_KEY", null, true)), cloudflare.first().names.told())
        val cfSet = cloudflare.first().make()
        assertEquals(Service.CLOUDFLARE, cfSet.serviceKind)
        assertEquals(remote.id, cfSet.remoteId)
        assertTrue(GetHere.cloudflare(remote, "zz-site", pages, listOf(cfSet), into).isEmpty())
        Unit
    }

    @Test fun cloudflareSetsRememberWhereTheyCameFrom() {
        val pages = CfRemote(false, "acc_zz", "zz-site")
        assertEquals("pages:acc_zz/zz-site", pages.id)
        val back = CfRemote.parse("worker:acc_zz/zz-worker")!!
        assertTrue(back.worker && back.accountId == "acc_zz" && back.name == "zz-worker")
        assertEquals(pages.id, CfRemote.parse(pages.id)!!.id)
        assertNull(CfRemote.parse(""))
        assertNull(CfRemote.parse("zz-site"))
        assertNull(CfRemote.parse("pages:acc_zz"))
    }

    @Test fun readsNetlifySitesAndVariables() = runBlocking {
        val c = NetlifyClient(FakeNetlify())
        assertEquals("Zed Zulu", c.me(TOKEN))
        val sites = c.sites(TOKEN)
        assertEquals(listOf("zz-docs", "zz-shop"), sites.map { it.name })
        val shop = sites.last()
        assertEquals("zz/shop", shop.repo)
        assertEquals("https://zz-shop.netlify.app", shop.url)
        assertEquals("ZZ Team", shop.accountName)
        assertEquals("zz-team", sites.first().accountName)
        assertEquals("zz-shop", c.site(TOKEN, "site_zz_2")?.name)

        val vars = c.env(TOKEN, shop.accountId, shop.id)
        assertEquals(listOf("ZZ_API_URL", "ZZ_PREVIEW_ONLY", "ZZ_STRIPE_KEY"), vars.map { it.key })
        // A secret outside local development is kept back; in dev it is given.
        val stripe = vars.last()
        assertNull(stripe.values.first { it.context == "production" }.value)
        assertEquals("zz_test_key", stripe.values.first { it.context == "dev" }.value)

        fun at(context: String) = NetlifyEnv.entries(vars, context).associate { it.key to it.value }
        // Each context takes its own value, else the one for every context; a variable not set there is left out.
        assertEquals(mapOf("ZZ_API_URL" to "https://api.zz-example.com", "ZZ_STRIPE_KEY" to ""), at("production"))
        assertEquals(mapOf("ZZ_API_URL" to "http://localhost:8888", "ZZ_STRIPE_KEY" to "zz_test_key"), at("dev"))
        assertEquals(mapOf("ZZ_API_URL" to "https://api.zz-example.com", "ZZ_PREVIEW_ONLY" to "1"), at("deploy-preview"))
        assertEquals(mapOf("ZZ_API_URL" to "https://next.zz-example.com"), at("branch:next"))
        assertEquals(listOf("production", "deploy-preview", "branch-deploy", "dev", "branch:next"), NetlifyEnv.contexts(vars))
        assertEquals(1, NetlifyEnv.hidden(vars, "production"))
        // The set kept for a context carries the site's ID as a setting.
        val kept = NetlifyEnv.set(shop, vars, "production")
        assertEquals(EnvEntry(NetlifyEnv.SITE_ID, "site_zz_2", secret = false), kept.last())
        assertTrue(kept.dropLast(1).all { it.secret })

        // A saved set is brought up to date without losing a secret typed in here.
        val saved = EnvFile(project = "zz-shop", environment = "production", kind = "other", service = "Netlify", remoteId = shop.id,
            entries = listOf(EnvEntry("ZZ_API_URL", "https://old.zz-example.com"), EnvEntry("ZZ_STRIPE_KEY", "zz_typed_here")))
        val fresh = DbSets.refreshed(saved, kept).entries.associate { it.key to it.value }
        assertEquals("https://api.zz-example.com", fresh["ZZ_API_URL"])
        assertEquals("zz_typed_here", fresh["ZZ_STRIPE_KEY"])
        assertEquals("site_zz_2", fresh[NetlifyEnv.SITE_ID])

        assertEquals(401, assertFailsWith<NetlifyException> { c.sites("nfp_wrong") }.status)
        Unit
    }

    @Test fun syncTimeSaysTheDayAndTheClock() {
        val now = 1_797_000_000_000L
        val hour = 3_600_000L
        // Noon of that day in this computer's own zone, so an hour either way stays inside the day.
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 30) }
        val noon = cal.timeInMillis
        assertTrue(localStamp(noon - hour, noon).startsWith("today, "))
        assertTrue(localStamp(noon - 24 * hour, noon).startsWith("yesterday, "))
        val older = localStamp(noon - 40 * 24 * hour, noon)
        assertTrue(Regex("""\d{1,2} [A-Z][a-z]{2}( \d{4})?, .*\d{1,2}[:.]\d{2}.*""").matches(older), older)
        // Nothing the app's font can't draw.
        assertTrue(localStamp(noon, noon).none { it == ' ' || it == ' ' })
    }

    @Test fun logosKeepTheirColours() {
        val real = com.arkhins.akashic.ui.components.Wordmarks.parse(java.io.File("src/commonMain/composeResources/" + com.arkhins.akashic.ui.components.Wordmarks.FILE).readText())
        // Each of these had come out black where the brand's own colour belongs.
        val black = androidx.compose.ui.graphics.Color.Black
        listOf("whatsapp", "telegram", "instagram", "appstore", "auth0", "behance", "1password", "trello", "zoom", "gmail", "supabase", "clickup", "grafana", "linear").forEach { slug ->
            assertTrue(real.getValue(slug).paths.none { it.color == black }, slug)
        }
        // WhatsApp is its app icon now: the green square first, green, not black.
        real.getValue("whatsapp").paths.first().color.let { assertTrue(it.green > 0.7f && it.green > it.red && it.green > it.blue, "$it") }
        // Brands whose mark really is black stay black.
        assertTrue(real.getValue("apple").paths.all { it.color == black })
        real.values.forEach { it.image }
    }
}
