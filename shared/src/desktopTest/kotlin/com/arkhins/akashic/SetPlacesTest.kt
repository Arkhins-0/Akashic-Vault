package com.arkhins.akashic

import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SetPlacesTest {
    private fun e(k: String, v: String, vararg t: String, secret: Boolean = true) = EnvEntry(key = k, value = v, secret = secret, targets = t.toList())

    @Test fun splitsAMixedVercelSet() {
        val mixed = EnvFile(id = "m", project = "zz-web", environment = "", kind = "vercel", entries = listOf(
            e("DB", "all"),
            e("API", "prod", "production"),
            e("API", "prev", "preview"),
            e("DEBUG", "1", "development"),
            e("TEAM_ID", "team_zz", secret = false),
        ))
        val parts = SetPlaces.splitVercel(mixed).associateBy { it.environment }
        assertEquals(setOf("production", "preview", "development"), parts.keys)
        assertEquals(mapOf("DB" to "all", "API" to "prod", "TEAM_ID" to "team_zz"), parts.getValue("production").entries.associate { it.key to it.value })
        assertEquals("prev", parts.getValue("preview").entries.first { it.key == "API" }.value)
        assertEquals(listOf("DEBUG", "DB", "TEAM_ID").sorted(), parts.getValue("development").entries.map { it.key }.sorted())
        assertTrue(parts.values.all { p -> p.id == "" && p.entries.filter { it.secret }.all { it.targets == listOf(p.environment) } })
    }

    @Test fun keysAreComparedInsideOneRepoOnly() {
        val p = com.arkhins.akashic.vault.ProjectItem(id = "p1", name = "ZZ", repos = listOf("zz/laps", "zz/sports"))
        val lapsVercel = EnvFile(id = "v", project = "zz", environment = "production", kind = "vercel", projectId = "p1", repo = "zz/laps", entries = listOf(e("API_URL", "a", "production")))
        val lapsEnv = EnvFile(id = "le", project = "zz", environment = "prod", kind = "env", projectId = "p1", repo = "zz/laps", entries = listOf(e("API_URL", "a"), e("LAPS_ONLY", "1")))
        val sportsEnv = EnvFile(id = "se", project = "zz", environment = "prod", kind = "env", projectId = "p1", repo = "zz/sports", entries = listOf(e("SPORTS_BRANCH", "main")))
        val rows = com.arkhins.akashic.dev.KeyMap.forProject(p, listOf(lapsVercel, lapsEnv, sportsEnv))
        // A key in the sports repo's .env is not expected in the laps repo's Vercel project.
        assertEquals(emptyList(), rows.first { it.key == "SPORTS_BRANCH" }.problems)
        assertEquals("sports", rows.first { it.key == "SPORTS_BRANCH" }.where)
        // Inside one repo it still is, and the problem names the set to open.
        val missing = rows.first { it.key == "LAPS_ONLY" }
        assertEquals("laps", missing.where)
        assertEquals(listOf(com.arkhins.akashic.dev.KeyTarget("v", "Vercel Production")), missing.problems.single().open)
        assertEquals("Missing in", missing.problems.single().lead)
    }

    @Test fun theSameNameUnderAnotherRepoIsADifferentSet() {
        val laps = EnvFile(id = "a", project = "ZZ", environment = "prod", kind = "env", projectId = "p1", repo = "zz/laps", entries = listOf(e("A", "1")))
        fun same(repo: String, projectId: String = "p1", env: String = "prod", name: String = "zz") =
            SetPlaces.sameSet(laps, laps.repo, Service.ENV, "", name, env, projectId, repo)
        assertTrue(same("zz/laps"))
        assertTrue(same("ZZ/Laps"))
        assertTrue(!same("zz/sports"))
        assertTrue(!same("zz/laps", projectId = "p2"))
        assertTrue(!same("zz/laps", env = "beta"))
        assertTrue(!same(""))
        // A GitHub set is named by its repo, so the name and environment decide.
        val gh = EnvFile(id = "g", project = "zz/laps", environment = GITHUB_REPO_SCOPE, kind = "github", projectId = "p1", entries = emptyList())
        assertTrue(SetPlaces.sameSet(gh, "zz/laps", Service.GITHUB, "", "zz/laps", GITHUB_REPO_SCOPE, "p1", ""))
        assertTrue(!SetPlaces.sameSet(gh, "zz/laps", Service.GITHUB, "", "zz/sports", GITHUB_REPO_SCOPE, "p1", ""))
        // Sets under different repos are not each other's environments.
        val sports = laps.copy(id = "b", repo = "zz/sports", environment = "beta")
        val whole = laps.copy(id = "c", repo = "", environment = "alpha")
        assertEquals(setOf("a", "c"), SetPlaces.siblings(laps, listOf(laps, sports, whole)).map { it.id }.toSet())
    }

    @Test fun findsValuesSharedAcrossEnvironments() {
        val prod = EnvFile(id = "a", project = "zz-web", environment = "production", kind = "vercel", entries = listOf(
            e("API_URL", "https://zz.test"), e("DB", "prod-db"), e("FLAG", "1"), e("EMPTY", ""), e("ONLY_PROD", "x")))
        val prev = EnvFile(id = "b", project = "zz-web", environment = "preview", kind = "vercel", entries = listOf(
            e("API_URL", "https://zz.test"), e("DB", "preview-db"), e("FLAG", "1"), e("EMPTY", "")))
        val dev = EnvFile(id = "c", project = "zz-web", environment = "development", kind = "vercel", entries = listOf(e("FLAG", "1")))
        val other = EnvFile(id = "x", project = "zz-other", environment = "preview", kind = "vercel", entries = listOf(e("ONLY_PROD", "x")))
        val old = EnvFile(id = "m", project = "zz-web", environment = "", kind = "vercel", entries = listOf(e("ONLY_PROD", "x")))
        val all = listOf(prod, prev, dev, other, old)
        // The same name with the same value counts; a different value, an empty one, another project or an all-in-one set don't.
        assertEquals(mapOf("API_URL" to listOf("preview"), "FLAG" to listOf("preview", "development")), SetPlaces.shared(prod, all))
        assertEquals(mapOf("API_URL" to "Shared · Preview", "FLAG" to "Shared · Preview, Development"), SetPlaces.sharedTags(prod, all))
        assertEquals(mapOf("FLAG" to "Shared · Production, Preview"), SetPlaces.sharedTags(dev, all))
        assertEquals(emptyMap(), SetPlaces.shared(old, all))
        // Shared values go to the bottom; both groups keep their order.
        assertEquals(listOf("DB", "EMPTY", "ONLY_PROD", "API_URL", "FLAG"), SetPlaces.sharedLast(prod.entries, SetPlaces.shared(prod, all).keys).map { it.key })
        // .env files and GitHub environments are tagged the same way, by their own names.
        val envProd = EnvFile(id = "e1", project = "zz-api", environment = "prod", kind = "env", entries = listOf(e("PORT", "8080"), e("DB", "p")))
        val envBeta = EnvFile(id = "e2", project = "zz-api", environment = "beta", kind = "env", entries = listOf(e("PORT", "8080"), e("DB", "b")))
        assertEquals(mapOf("PORT" to "Shared · beta"), SetPlaces.sharedTags(envProd, listOf(envProd, envBeta)))
        val ghRepo = EnvFile(id = "g1", project = "zz/web", environment = GITHUB_REPO_SCOPE, kind = "github", entries = listOf(e("TOKEN", "t")))
        val ghEnv = EnvFile(id = "g2", project = "zz/web", environment = "production", kind = "github", entries = listOf(e("TOKEN", "t")))
        assertEquals(mapOf("TOKEN" to "Shared · Repository"), SetPlaces.sharedTags(ghEnv, listOf(ghRepo, ghEnv)))
        assertEquals(emptyMap(), SetPlaces.shared(other, all))
    }

    @Test fun siblingsAreTheSameProjectInOrder() {
        val sets = listOf(
            EnvFile(id = "b", project = "zz-web", environment = "preview", kind = "vercel", entries = emptyList()),
            EnvFile(id = "a", project = "ZZ-web", environment = "production", kind = "vercel", entries = emptyList()),
            EnvFile(id = "c", project = "zz-web", environment = "development", kind = "vercel", entries = emptyList()),
            EnvFile(id = "x", project = "zz-other", environment = "production", kind = "vercel", entries = emptyList()),
            EnvFile(id = "g", project = "zz-web", environment = GITHUB_REPO_SCOPE, kind = "github", entries = emptyList()),
        )
        assertEquals(listOf("a", "b", "c"), SetPlaces.siblings(sets[0], sets).map { it.id })
        assertEquals(emptyList(), SetPlaces.missing(Service.VERCEL, SetPlaces.siblings(sets[0], sets)))
        assertEquals(listOf("production", "staging", "preview"), SetPlaces.missing(Service.GITHUB, listOf(sets[4])))
        assertEquals("Development", SetPlaces.label(Service.VERCEL, "development"))
        assertEquals("Preview · main", SetPlaces.label(Service.VERCEL, "preview:main"))
    }

    @Test fun putAddsReplacesAndRenames() {
        val list = listOf(e("A", "1"), e("B", "2"), e("C", "3"))
        assertEquals(listOf("A", "B", "C", "D"), SetPlaces.put(list, e("D", "4")).map { it.key })
        assertEquals("9", SetPlaces.put(list, e("B", "9")).first { it.key == "B" }.value)
        assertEquals(listOf("A", "BB", "C"), SetPlaces.put(list, e("BB", "2"), oldKey = "B").map { it.key })
        assertEquals(listOf("A" to "1", "C" to "x"), SetPlaces.put(list, e("C", "x"), oldKey = "B").map { it.key to it.value })
    }

    @Test fun pastedIntoANameSplits() {
        assertEquals(null, com.arkhins.akashic.ui.screens.splitPasted("DATABASE_URL"))
        assertEquals(listOf("A" to "1"), com.arkhins.akashic.ui.screens.splitPasted("A=1")?.map { it.key to it.value })
        val many = com.arkhins.akashic.ui.screens.splitPasted("A=1\nB=\"two words\"\n# note\nC='{\n  \"x\": 1\n}'")
        assertEquals(listOf("A", "B", "C"), many?.map { it.key })
        assertEquals("{\n  \"x\": 1\n}", many?.last()?.value)
    }
}
