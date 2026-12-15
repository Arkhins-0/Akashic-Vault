package com.arkhins.akashic

import com.arkhins.akashic.dev.FirebaseConfig
import com.arkhins.akashic.dev.CellState
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.firebaseConfigJs
import com.arkhins.akashic.dev.firebaseDotenv
import com.arkhins.akashic.dev.githubCommands
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.shellQuote
import com.arkhins.akashic.dev.upperSnake
import com.arkhins.akashic.dev.vercelCommands
import com.arkhins.akashic.dev.vercelDotenv
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Fake values only. */
class DevServicesTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    @Test fun oldEnvFilesStillRead() {
        val old = """{"id":"a","project":"api","environment":"prod","entries":[{"key":"K","value":"V","comment":""}],"createdAt":1,"updatedAt":2}"""
        val e = Json { ignoreUnknownKeys = true }.decodeFromString<EnvFile>(old)
        assertEquals(Service.ENV, e.serviceKind)
        assertEquals("", e.projectId)
        assertTrue(e.entries.single().secret)
    }

    @Test fun shellQuoting() {
        assertEquals("'it'\\''s'", shellQuote("it's"))
        val gh = EnvFile(project = "arkhins/akashic", environment = "production", kind = "github", entries = listOf(
            EnvEntry("TOKEN", "a'b"), EnvEntry("REGION", "asia", secret = false),
        ))
        assertEquals(
            "gh secret set TOKEN --repo 'arkhins/akashic' --env 'production' --body 'a'\\''b'\n" +
                "gh variable set REGION --repo 'arkhins/akashic' --env 'production' --body 'asia'\n",
            githubCommands(gh),
        )
        assertTrue(githubCommands(gh.copy(environment = "repository")).lines().first().endsWith("--repo 'arkhins/akashic' --body 'a'\\''b'"))
    }

    @Test fun vercelTargets() {
        val v = EnvFile(project = "web", environment = "", kind = "vercel", entries = listOf(
            EnvEntry("DB", "prod-db", targets = listOf("production")),
            EnvEntry("DB", "dev-db", targets = listOf("preview", "development")),
            EnvEntry("SHARED", "x"),
            EnvEntry("VERCEL_PROJECT_ID", "prj_1", secret = false),
        ))
        assertEquals("DB=prod-db\nSHARED=x\n", vercelDotenv(v, "production"))
        assertEquals("DB=dev-db\nSHARED=x\n", vercelDotenv(v, "preview"))
        val cmds = vercelCommands(v).lines().filter { it.isNotBlank() }
        assertEquals(6, cmds.size) // 1 + 2 + 3, settings left out
        assertTrue(cmds.first() == "printf '%s' 'prod-db' | vercel env add DB production")
    }

    @Test fun firebaseConfigPaste() {
        val js = """
            // Import the functions you need
            const firebaseConfig = {
              apiKey: "AIzaFAKE-123",
              authDomain: "demo-fake.firebaseapp.com",
              projectId: "demo-fake",
              appId: '1:123:web:abc',
            };
        """.trimIndent()
        assertTrue(FirebaseConfig.looksLikeConfig(js))
        val entries = FirebaseConfig.parse(js)
        assertEquals(listOf("apiKey", "authDomain", "projectId", "appId"), entries.map { it.key })
        assertTrue(entries.none { it.secret })
        val set = EnvFile(project = "demo-fake", environment = "web", kind = "firebase", entries = entries)
        assertTrue(firebaseConfigJs(set).contains("  apiKey: \"AIzaFAKE-123\",\n"))
        assertTrue(firebaseDotenv(set, "NEXT_PUBLIC_FIREBASE_").startsWith("NEXT_PUBLIC_FIREBASE_API_KEY=AIzaFAKE-123\n"))
        assertEquals("MESSAGING_SENDER_ID", upperSnake("messagingSenderId"))
        assertTrue(FirebaseConfig.isServiceAccount("""{ "type": "service_account", "project_id": "x" }"""))
        // JSON form too.
        assertEquals(2, FirebaseConfig.parse("""{"apiKey":"a","appId":"b"}""").size)
    }

    @Test fun keysAcrossPlaces() {
        val envProd = EnvFile(id = "e1", project = "api", environment = "prod", entries = listOf(EnvEntry("DB", "prod-db"), EnvEntry("ONLY_ENV", "1")))
        val envDev = EnvFile(id = "e2", project = "api", environment = "dev", entries = listOf(EnvEntry("DB", "dev-db")))
        val vercel = EnvFile(id = "v", project = "web", environment = "", kind = "vercel", entries = listOf(
            EnvEntry("DB", "prod-db-OLD", targets = listOf("production")),
            EnvEntry("DB", "dev-db", targets = listOf("preview", "development")),
            EnvEntry("ONLY_VERCEL", "y", targets = listOf("production")),
        ))
        val gh = EnvFile(id = "g", project = "o/r", environment = "repository", kind = "github", entries = listOf(EnvEntry("DB", "whatever")))
        val rows = KeyMap.build(listOf(envProd, envDev, vercel, gh)).associateBy { it.key }

        val db = rows.getValue("DB")
        assertEquals(listOf("Different in .env.prod and Vercel Production"), db.problems.map { it.text })
        assertEquals(6, db.places.size) // env prod, env dev, vercel ×3, github
        assertEquals(listOf("Not in Vercel Production"), rows.getValue("ONLY_ENV").problems.map { it.text })
        assertEquals(listOf("Not in the production .env"), rows.getValue("ONLY_VERCEL").problems.map { it.text })
        // Problems sort first.
        assertTrue(KeyMap.build(listOf(envProd, envDev, vercel, gh)).first().problems.isNotEmpty())
    }

    @Test fun theMapSaysWhatEachPlaceHoldsForAKey() {
        val env = EnvFile(id = "e1", project = "api", environment = "prod", entries = listOf(
            EnvEntry("ZZ_DB", "zz-db-new-1"), EnvEntry("ZZ_API_URL", "https://api.zz.test"), EnvEntry("ZZ_NEW", "zz-new-0001"),
            EnvEntry("PORT", "3000", local = true), EnvEntry("ZZ_TOKEN", "zz-token-01"), EnvEntry("ZZ_SAME", "zz-same-001"),
        ))
        val vercel = EnvFile(id = "v", project = "web", environment = "", kind = "vercel", entries = listOf(
            EnvEntry("ZZ_DB", "zz-db-old-0", targets = listOf("production")), EnvEntry("NEXT_PUBLIC_ZZ_API_URL", "https://api.zz.test", targets = listOf("production")),
            EnvEntry("ZZ_SAME", "zz-same-001", targets = listOf("production")),
        ))
        val actions = EnvFile(id = "g", project = "o/r", environment = "repository", kind = "github", entries = listOf(EnvEntry("ZZ_TOKEN", "")))
        val sets = listOf(env, vercel, actions)
        val grid = KeyMap.grid(KeyMap.build(sets), sets)
        // Production's places side by side, then the repo's Actions, which has no stage.
        assertEquals(listOf(".env.prod", "Production", "Actions"), grid.columns.map { it.label })
        fun states(key: String) = grid.rows.first { it.key == key }.let { r -> grid.columns.map { grid.cell(r, it).state } }
        assertEquals(listOf(CellState.DIFFERENT, CellState.DIFFERENT, CellState.NONE), states("ZZ_DB"))
        assertEquals(listOf(CellState.SAME, CellState.SAME, CellState.NONE), states("ZZ_SAME"))
        assertEquals(listOf(CellState.SAME, CellState.MISSING, CellState.NONE), states("ZZ_NEW"))
        assertEquals(listOf(CellState.LOCAL, CellState.NONE, CellState.NONE), states("PORT"))
        // In the repo's Actions, where the value isn't given back: there, and not missing from the hosting.
        assertEquals(listOf(CellState.SAME, CellState.NONE, CellState.HIDDEN), states("ZZ_TOKEN"))
        // The same address under the hosting's own name: said from both sides, and not a key that is missing.
        val url = grid.rows.first { it.key == "ZZ_API_URL" }
        assertEquals(CellState.RENAMED, grid.cell(url, grid.columns[1]).state)
        assertEquals("NEXT_PUBLIC_ZZ_API_URL", grid.cell(url, grid.columns[1]).otherName)
        assertEquals(listOf(CellState.RENAMED, CellState.SAME, CellState.NONE), states("NEXT_PUBLIC_ZZ_API_URL"))
        assertFalse(grid.needsLook(url))
        // What needs a look comes first.
        assertEquals(setOf("ZZ_DB", "ZZ_NEW"), grid.rows.filter(grid::needsLook).map { it.key }.toSet())
        assertTrue(grid.needsLook(grid.rows.first()))
    }

    @Test fun aKeyOnAnotherServiceIsNotMissingFromTheHosting() {
        val env = EnvFile(id = "e1", project = "api", environment = "prod", entries = listOf(EnvEntry("ZZ_DEPLOY_TOKEN", "zz-t"), EnvEntry("ZZ_ONLY_ENV", "1"), EnvEntry("ZZ_STAGED", "s")))
        val vercel = EnvFile(id = "v", project = "web", environment = "production", kind = "vercel", entries = listOf(EnvEntry("ZZ_URL", "https://zz.test", targets = listOf("production"))))
        val actions = EnvFile(id = "g", project = "o/r", environment = "repository", kind = "github", entries = listOf(EnvEntry("ZZ_DEPLOY_TOKEN", "zz-t")))
        val staging = EnvFile(id = "g2", project = "o/r", environment = "staging", kind = "github", entries = listOf(EnvEntry("ZZ_STAGED", "s")))
        val rows = KeyMap.build(listOf(env, vercel, actions, staging)).associateBy { it.key }
        // The build's own secret lives in the repo's Actions: that is its place.
        assertEquals(emptyList(), rows.getValue("ZZ_DEPLOY_TOKEN").problems)
        // One that is nowhere but the file is still asked about, and so is one held only for another stage.
        assertEquals(listOf("Not in Vercel Production"), rows.getValue("ZZ_ONLY_ENV").problems.map { it.text })
        assertEquals(listOf("Not in Vercel Production"), rows.getValue("ZZ_STAGED").problems.map { it.text })
    }

    @Test fun aValueKeptForThisComputerIsNeverAProblem() {
        fun env(vararg e: EnvEntry) = EnvFile(id = "e1", project = "api", environment = "beta", entries = e.toList())
        val vercel = EnvFile(id = "v", project = "web", environment = "preview", kind = "vercel", entries = listOf(
            EnvEntry("ZZ_URL", "https://zz.test", targets = listOf("preview")),
            EnvEntry("ZZ_OLD", "x", targets = listOf("preview"), gone = true),
        ))
        fun rows(file: EnvFile) = KeyMap.build(listOf(file, vercel)).associateBy { it.key }
        // Asked about until it is marked local; then it is listed, without a warning.
        assertEquals(listOf("Not in Vercel Preview"), rows(env(EnvEntry("ZZ_DEMO", "true"))).getValue("ZZ_DEMO").problems.map { it.text })
        val local = rows(env(EnvEntry("ZZ_DEMO", "true", local = true), EnvEntry("ZZ_URL", "http://localhost:3000", local = true), EnvEntry("ZZ_OLD", "x")))
        assertEquals(emptyList(), local.getValue("ZZ_DEMO").problems)
        assertTrue(local.getValue("ZZ_DEMO").places.single().local)
        // A local value may differ from the hosting's too.
        assertEquals(emptyList(), local.getValue("ZZ_URL").problems)
        // What the service removed isn't there any more, so the file's copy is the only one.
        assertEquals(listOf("Not in Vercel Preview"), local.getValue("ZZ_OLD").problems.map { it.text })
        assertEquals(1, local.getValue("ZZ_OLD").places.size)
    }

    @Test fun projectsLinkAndUnlink() = runBlocking {
        val v = Vault(MemoryStore())
        v.create("pw".toCharArray())
        val p = v.saveProject(ProjectItem(name = "Akashic", repo = "arkhins/akashic"))
        val e = v.saveEnv(EnvFile(project = "arkhins/akashic", environment = "repository", kind = "github", projectId = p.id, entries = listOf(EnvEntry("T", "x"))))
        val k = v.saveKeystore(KeystoreItem(name = "Store cert", fileName = "a.pfx", format = "PKCS12", file = "AA==", storePassword = "p", aliases = emptyList(), projectId = p.id))
        v.lock()
        assertTrue(v.unlock("pw".toCharArray()))
        assertEquals(p, v.projects.value.single())
        assertEquals(p.id, v.envFiles.value.single().projectId)

        v.deleteProject(p.id)
        assertTrue(v.projects.value.isEmpty())
        assertEquals("", v.envFiles.value.single { it.id == e.id }.projectId)
        assertEquals("", v.keystores.value.single { it.id == k.id }.projectId)
    }

    @Test fun mergeRelinksToTheProjectAlreadyHere() = runBlocking {
        val a = Vault(MemoryStore()); a.create("a".toCharArray())
        val pa = a.saveProject(ProjectItem(name = "Akashic", repo = "arkhins/akashic"))
        a.saveEnv(EnvFile(project = "web", environment = "", kind = "vercel", projectId = pa.id, entries = listOf(EnvEntry("K", "V"))))

        val b = Vault(MemoryStore()); b.create("b".toCharArray())
        val pb = b.saveProject(ProjectItem(name = "Akashic", repo = "arkhins/akashic"))
        val r = b.merge(b.parseBackup(a.backup()!!)!!, "a")!!
        assertEquals(1, r.added); assertEquals(1, r.skipped)
        assertEquals(pb.id, b.envFiles.value.single().projectId)
    }
}
