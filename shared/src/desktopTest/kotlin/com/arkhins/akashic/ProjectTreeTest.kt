package com.arkhins.akashic

import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ProjectApp
import com.arkhins.akashic.vault.ProjectItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProjectTreeTest {
    private val e = listOf(EnvEntry(key = "K", value = "v", secret = true))
    private fun set(kind: String, name: String, env: String, pid: String = "p", repo: String = "", id: String = "$kind-$name-$env") =
        EnvFile(id = id, project = name, environment = env, entries = e, kind = kind, projectId = pid, repo = repo)
    private fun ks(name: String, repo: String = "", pid: String = "p") =
        KeystoreItem(id = "ks-$name", name = name, fileName = "$name.jks", format = "JKS", file = "", storePassword = "", aliases = emptyList(), projectId = pid, repo = repo)
    private fun key(name: String, repo: String = "") = ApiKeyItem(id = "k-$name", name = name, key = "x", projectId = "p", repo = repo)

    private val two = ProjectItem(id = "p", name = "Akashic", repos = listOf("zz/web", "zz/app"))
    private val one = ProjectItem(id = "p", name = "Solo", repos = listOf("zz/solo"))

    @Test fun githubSetsGoUnderTheirRepo() {
        val t = ProjectTrees.build(two, listOf(set("github", "ZZ/App", GITHUB_REPO_SCOPE), set("github", "zz/app", "production"), set("github", "zz/web", GITHUB_REPO_SCOPE)), emptyList(), emptyList())
        assertEquals(listOf("zz/web", "zz/app"), t.apps.map { it.repo })
        assertEquals(2, t.appFor("zz/app")!!.actions.size)
        assertEquals("Repository", t.appFor("zz/app")!!.actions.first().childLabel())
        assertTrue(t.shared.isEmpty)
    }

    @Test fun vercelEnvironmentsNestUnderOneHostingNode() {
        val t = ProjectTrees.build(two, listOf(
            set("vercel", "akashic-web", "preview:main", repo = "zz/web"),
            set("vercel", "akashic-web", "production", repo = "zz/web"),
            set("vercel", "akashic-web", "preview", repo = "zz/web"),
        ), emptyList(), emptyList())
        val hosting = t.appFor("zz/web")!!.hosting
        assertEquals(1, hosting.size)
        assertEquals(listOf("Production", "Preview", "Preview · main"), hosting[0].sets.map { it.childLabel() })
    }

    @Test fun unplacedItemsFollowTheOnlyRepoButCloudStaysProjectWide() {
        val t = ProjectTrees.build(one, listOf(set("vercel", "solo", "production"), set("env", "solo", "prod"), set("firebase", "solo-fb", "web"), set("firebase", "solo-fb", "android")),
            listOf(ks("upload")), listOf(key("OpenAI")))
        val r = t.appFor("zz/solo")!!
        assertEquals(1, r.hosting.size)
        assertEquals(1, r.envFiles.size)
        assertEquals(1, r.keystores.size)
        assertEquals(1, t.shared.cloud.size)
        assertEquals(2, t.shared.cloud[0].sets.size)
        assertEquals(1, t.shared.apiKeys.size)
    }

    @Test fun withSeveralReposUnplacedItemsAreProjectWide() {
        val t = ProjectTrees.build(two, listOf(set("env", "x", "prod")), listOf(ks("upload"), ks("web", repo = "zz/web")), emptyList())
        assertEquals(1, t.shared.envFiles.size)
        assertEquals(listOf("upload"), t.shared.keystores.map { it.name })
        assertEquals(listOf("web"), t.appFor("zz/web")!!.keystores.map { it.name })
    }

    @Test fun aRepoOnlyAnItemNamesStillShows() {
        val t = ProjectTrees.build(one, listOf(set("github", "zz/other", GITHUB_REPO_SCOPE)), emptyList(), emptyList())
        assertEquals(listOf("zz/solo" to true, "zz/other" to false), t.apps.map { it.repo to it.listed })
    }

    @Test fun otherProjectsItemsAreLeftOut() {
        val t = ProjectTrees.build(one, listOf(set("env", "x", "prod", pid = "q")), listOf(ks("a", pid = "q")), emptyList())
        assertTrue(t.apps.all { it.isEmpty } && t.shared.isEmpty)
    }

    // ---- apps (subfolders) ----

    private val ctr = ProjectItem(
        id = "p", name = "ZZ Group", repos = listOf("zz/laps", "zz/mono"),
        apps = listOf(
            ProjectApp("site", "zz-site", "zz/mono", vercel = listOf("zz-site")),
            ProjectApp("api", "zz-api", "zz/mono", vercel = listOf("zz-api")),
            ProjectApp("tool", "zz-tool"),
        ),
    )

    @Test fun eachRepoIsAnAppUntilTheUserNamesApps() {
        val t = ProjectTrees.build(two, emptyList(), emptyList(), emptyList())
        assertEquals(listOf("web", "app"), t.apps.map { it.name })
        assertEquals(listOf("repo:zz/web", "repo:zz/app"), t.apps.map { it.id })
    }

    @Test fun twoAppsInOneRepoSplitByTheirVercelProjects() {
        val t = ProjectTrees.build(ctr, listOf(
            set("vercel", "zz-site", "production", repo = "zz/mono"),
            set("vercel", "zz-api", "production", repo = "zz/mono"),
            set("env", "laps", "prod", repo = "zz/laps"),
        ), emptyList(), emptyList())
        // Named apps sit where their repo is in the list; a repo without one is its own app; no-repo apps last.
        assertEquals(listOf("laps", "zz-site", "zz-api", "zz-tool"), t.apps.map { it.name })
        assertEquals(listOf("zz-site"), t.app("site")!!.hosting.map { it.name })
        assertEquals(listOf("zz-api"), t.app("api")!!.hosting.map { it.name })
        assertEquals(1, t.appFor("zz/laps")!!.envFiles.size)
    }

    @Test fun anItemTaggedWithAnAppStaysThereWhateverItsRepo() {
        val t = ProjectTrees.build(ctr, listOf(set("env", "tool", "dev", repo = "zz/laps").copy(app = "tool")), listOf(ks("upload").copy(app = "api")), emptyList())
        assertEquals(1, t.app("tool")!!.envFiles.size)
        assertEquals(listOf("upload"), t.app("api")!!.keystores.map { it.name })
        assertTrue(t.appFor("zz/laps")!!.isEmpty)
    }

    @Test fun connectedVercelProjectsGoToTheAppOfTheirRepo() {
        val t = ProjectTrees.build(two, listOf(set("vercel", "zz-web-site", "production")), emptyList(), emptyList(), mapOf("zz-web-site" to "zz/web"))
        assertEquals(listOf("zz-web-site"), t.appFor("zz/web")!!.hosting.map { it.name })
        val linked = listOf("zz-web-site" to "zz/web", "zz-other" to "zz/elsewhere")
        assertEquals(listOf("zz-web-site"), t.vercelFor(t.appFor("zz/web")!!, linked))
        assertEquals(listOf("zz-other"), t.sharedVercel(linked))
    }

    @Test fun aSetLinkedByIdShowsUnderItsVercelProjectWhateverItsName() {
        val t = ProjectTrees.build(one, listOf(
            set("vercel", "ZZ Main", "preview").copy(remoteId = "prj_1"),
            set("vercel", "zz-solo-site", "production"),
        ), emptyList(), emptyList(), vercelIds = mapOf("prj_1" to "zz-solo-site"))
        val hosting = t.appFor("zz/solo")!!.hosting
        assertEquals(listOf("zz-solo-site"), hosting.map { it.name })
        assertEquals(2, hosting[0].sets.size)
    }

    @Test fun repoForKinds() {
        assertEquals("zz/solo", ProjectTrees.repoFor(one, "", Service.VERCEL))
        assertEquals("", ProjectTrees.repoFor(one, "", Service.FIREBASE))
        assertEquals("", ProjectTrees.repoFor(one, "", Service.OTHER))
        assertEquals("zz/solo", ProjectTrees.repoFor(one, "", null))
        assertEquals("", ProjectTrees.repoFor(two, "", Service.VERCEL))
        assertEquals("zz/web", ProjectTrees.repoFor(two, "ZZ/WEB", Service.ENV))
    }
}
