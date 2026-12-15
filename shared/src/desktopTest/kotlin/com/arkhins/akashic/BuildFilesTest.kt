package com.arkhins.akashic

import com.arkhins.akashic.dev.CellState
import com.arkhins.akashic.dev.Checkup
import com.arkhins.akashic.dev.EnvFormat
import com.arkhins.akashic.dev.EnvFormats
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.OnlyHere
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.fileLabel
import com.arkhins.akashic.dev.fullName
import com.arkhins.akashic.dev.isBuildFile
import com.arkhins.akashic.dev.placeTitle
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A local.properties, an .xcconfig and a JSON of defines are read by a build: they are files of
 * their own beside the .env, with names of their own, and nothing on the hosting is measured
 * against them.
 */
class BuildFilesTest {
    private val props = EnvFile(
        id = "lp", project = "zz", environment = "prod", projectId = "p1", repo = "zz/app", format = "properties",
        entries = listOf(EnvEntry("sdk.dir", "C:/zz/Sdk", local = true, plain = true), EnvEntry("ZZ_KEY_ALIAS", "zz-upload"), EnvEntry("ZZ_STORE_PASSWORD", "zz-store-pass")),
    )
    private val env = EnvFile(
        id = "env", project = "zz", environment = "prod", projectId = "p1", repo = "zz/app",
        entries = listOf(EnvEntry("ZZ_DB_URL", "postgres://zz-prod"), EnvEntry("ZZ_ONLY_ENV", "zz-only-env-1")),
    )
    private val vercel = EnvFile(
        id = "v", project = "zz-web", environment = "production", kind = "vercel", projectId = "p1", repo = "zz/app",
        entries = listOf(EnvEntry("ZZ_DB_URL", "postgres://zz-prod", targets = listOf("production")), EnvEntry("ZZ_ONLY_HOST", "zz-only-host-1", targets = listOf("production"))),
    )

    @Test fun aBuildFilesKeysAreNeverMissingFromTheHosting() {
        val sets = listOf(props, env, vercel)
        val rows = KeyMap.build(sets).associateBy { it.key }
        assertTrue(props.isBuildFile && !env.isBuildFile && !vercel.isBuildFile)
        assertEquals(emptyList(), rows.getValue("ZZ_KEY_ALIAS").problems)
        assertEquals(emptyList(), rows.getValue("ZZ_STORE_PASSWORD").problems)
        // The .env is still held against the hosting, both ways.
        assertEquals(listOf("Not in Vercel Production"), rows.getValue("ZZ_ONLY_ENV").problems.map { it.text })
        assertEquals(listOf("Not in the production .env"), rows.getValue("ZZ_ONLY_HOST").problems.map { it.text })
        // …and the set to open for a key missing from the .env is the .env, not the build file.
        assertEquals(listOf("env"), rows.getValue("ZZ_ONLY_HOST").problems.flatMap { it.open }.map { it.setId })

        val grid = KeyMap.grid(rows.values.toList(), sets)
        assertEquals(listOf(".env.prod", "local.properties", "Production"), grid.columns.map { it.label })
        val host = grid.columns.first { it.service == Service.VERCEL }
        assertEquals(CellState.NONE, grid.cell(rows.getValue("ZZ_KEY_ALIAS"), host).state)
        assertFalse(grid.needsLook(rows.getValue("ZZ_KEY_ALIAS")))
        assertEquals(CellState.LOCAL, grid.cell(rows.getValue("sdk.dir"), grid.columns.first { it.label == "local.properties" }).state)
    }

    @Test fun aBuildFileAloneDoesNotMakeTheHostingsKeysMissing() {
        val rows = KeyMap.build(listOf(props, vercel))
        assertTrue(rows.all { it.problems.isEmpty() }, rows.filter { it.problems.isNotEmpty() }.joinToString { it.key })
        // Nor is the build file asked where its values go.
        assertNull(OnlyHere.forFile(props, listOf(props, vercel)))
        assertTrue(Checkup.run(listOf(props, vercel), emptyList(), emptyList()).none { it.id.startsWith("only:") || it.id.startsWith("alone:") })
    }

    @Test fun aPlaceSaidNotToNeedAKeyIsNotMissingIt() {
        // The hosting doesn't need a key that is only for the build…
        val spared = vercel.copy(notNeeded = listOf("zz_only_env"))
        var sets = listOf(env, spared)
        var rows = KeyMap.build(sets).associateBy { it.key }
        assertEquals(emptyList(), rows.getValue("ZZ_ONLY_ENV").problems)
        var grid = KeyMap.grid(rows.values.toList(), sets)
        assertEquals(CellState.NOT_NEEDED, grid.cell(rows.getValue("ZZ_ONLY_ENV"), grid.columns.first { it.service == Service.VERCEL }).state)
        assertFalse(grid.needsLook(rows.getValue("ZZ_ONLY_ENV")))
        // …and the other key is still missing there: it is said name by name.
        assertEquals(listOf("Not in the production .env"), rows.getValue("ZZ_ONLY_HOST").problems.map { it.text })

        // The .env doesn't need a key the hosting makes for itself.
        sets = listOf(env.copy(notNeeded = listOf("ZZ_ONLY_HOST")), vercel)
        rows = KeyMap.build(sets).associateBy { it.key }
        assertEquals(emptyList(), rows.getValue("ZZ_ONLY_HOST").problems)
        grid = KeyMap.grid(rows.values.toList(), sets)
        assertEquals(CellState.NOT_NEEDED, grid.cell(rows.getValue("ZZ_ONLY_HOST"), grid.columns.first { it.service == Service.ENV }).state)
        assertEquals(CellState.MISSING, grid.cell(rows.getValue("ZZ_ONLY_ENV"), grid.columns.first { it.service == Service.VERCEL }).state)
    }

    @Test fun aKeySaidNotNeededIsNotAskedAboutAgain() {
        fun asked(host: EnvFile) = OnlyHere.forFile(env, listOf(env, host))?.rows.orEmpty().map { it.key }
        assertEquals(listOf("ZZ_ONLY_ENV"), asked(vercel))
        assertEquals(emptyList(), asked(vercel.copy(notNeeded = listOf("ZZ_ONLY_ENV"))))
    }

    @Test fun aValueForGitHubAloneIsNotMissingFromTheHosting() {
        val marked = OnlyHere.keepFor(env, setOf("zz_only_env"), EnvEntry.GITHUB)
        assertEquals(listOf(EnvEntry.GITHUB), marked.entries.filter { it.key == "ZZ_ONLY_ENV" }.map { it.only })
        assertEquals("", marked.entries.first { it.key == "ZZ_DB_URL" }.only)
        val rows = KeyMap.build(listOf(marked, vercel)).associateBy { it.key }
        assertEquals(emptyList(), rows.getValue("ZZ_ONLY_ENV").problems)
        assertTrue(rows.getValue("ZZ_ONLY_ENV").places.single().githubOnly)
        // The rest of the file is still held against the hosting.
        assertEquals(listOf("Not in the production .env"), rows.getValue("ZZ_ONLY_HOST").problems.map { it.text })
        // The checkup doesn't ask where it goes either.
        assertNull(OnlyHere.forFile(marked, listOf(marked, vercel)))
        // It is for this computer or for GitHub, never both; taking the mark off asks again.
        val local = OnlyHere.keepLocal(marked, setOf("ZZ_ONLY_ENV"))
        assertTrue(local.entries.first { it.key == "ZZ_ONLY_ENV" }.let { it.local && it.only.isEmpty() })
        assertTrue(OnlyHere.keepFor(local, setOf("ZZ_ONLY_ENV"), EnvEntry.GITHUB).entries.first { it.key == "ZZ_ONLY_ENV" }.let { !it.local && it.only == EnvEntry.GITHUB })
        val cleared = OnlyHere.keepFor(marked, setOf("ZZ_ONLY_ENV"), "")
        assertEquals(listOf("Not in Vercel Production"), KeyMap.build(listOf(cleared, vercel)).first { it.key == "ZZ_ONLY_ENV" }.problems.map { it.text })
        // A value saved before the mark existed has none.
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        assertEquals("", json.decodeFromString(EnvEntry.serializer(), """{"key":"ZZ_A","value":"zz"}""").only)
    }

    @Test fun aValueForTheHostingAloneIsMissingThereWhateverGitHubHolds() {
        val actions = EnvFile(id = "gh", project = "zz/app", environment = "", kind = "github", projectId = "p1", repo = "zz/app", entries = listOf(EnvEntry("ZZ_ONLY_ENV", "")))
        val sets = listOf(env, vercel, actions)
        // In the repo's Actions it has a home, so the hosting isn't missing it…
        assertEquals(emptyList(), KeyMap.build(sets).first { it.key == "ZZ_ONLY_ENV" }.problems)
        assertNull(OnlyHere.forFile(env, sets))
        // …until it is said to be for the hosting alone.
        val marked = OnlyHere.goesTo(env, setOf("ZZ_ONLY_ENV"), EnvEntry.HOSTING)
        assertEquals(EnvEntry.HOSTING, OnlyHere.goes(marked.entries.first { it.key == "ZZ_ONLY_ENV" }))
        val row = KeyMap.build(listOf(marked, vercel, actions)).first { it.key == "ZZ_ONLY_ENV" }
        assertEquals(listOf("Not in Vercel Production"), row.problems.map { it.text })
        assertTrue(row.places.first { it.service == Service.ENV }.hostingOnly)
        assertEquals(listOf("ZZ_ONLY_ENV"), OnlyHere.forFile(marked, listOf(marked, vercel, actions))?.rows.orEmpty().map { it.key })
        // GitHub is never asked to take it: not as what the file has more than it, nor when there is no hosting.
        assertEquals(emptyList(), OnlyHere.between(marked, actions.copy(entries = emptyList())).map { it.key }.filter { it == "ZZ_ONLY_ENV" })
        assertNull(OnlyHere.forFile(marked.copy(entries = marked.entries.filter { it.key == "ZZ_ONLY_ENV" }), listOf(marked, actions.copy(entries = emptyList())), hosting = false))
        // Once the hosting has it, nothing is left to say.
        val held = vercel.copy(entries = vercel.entries + EnvEntry("ZZ_ONLY_ENV", "zz-only-env-1", targets = listOf("production")))
        assertEquals(emptyList(), KeyMap.build(listOf(marked, held, actions)).first { it.key == "ZZ_ONLY_ENV" }.problems)
        // One answer at a time: local takes the mark off, and "everywhere" takes both off.
        assertEquals(OnlyHere.LOCAL, OnlyHere.goes(OnlyHere.goesTo(marked, setOf("ZZ_ONLY_ENV"), OnlyHere.LOCAL).entries.first { it.key == "ZZ_ONLY_ENV" }))
        assertEquals(EnvEntry.GITHUB, OnlyHere.goes(OnlyHere.goesTo(OnlyHere.keepLocal(env, setOf("ZZ_ONLY_ENV")), setOf("ZZ_ONLY_ENV"), EnvEntry.GITHUB).entries.first { it.key == "ZZ_ONLY_ENV" }))
        assertEquals("", OnlyHere.goes(OnlyHere.goesTo(OnlyHere.keepLocal(env, setOf("ZZ_ONLY_ENV")), setOf("ZZ_ONLY_ENV"), "").entries.first { it.key == "ZZ_ONLY_ENV" }))
    }

    @Test fun differentFilesOfOneAppAreNotOneSavedTwice() {
        fun twice(vararg sets: EnvFile) = Checkup.run(sets.toList(), emptyList(), emptyList()).count { it.id.startsWith("twice:") }
        // A .env and a local.properties for the same stage.
        assertEquals(0, twice(env, props))
        // A local.properties and a gradle.properties.
        assertEquals(0, twice(props, props.copy(id = "gp", fileName = "gradle.properties")))
        assertEquals(0, twice(props.copy(fileName = "keystore.properties"), props.copy(id = "gp", fileName = "gradle.properties")))
        // The same file twice still is.
        assertEquals(1, twice(props, props.copy(id = "lp2")))
        assertEquals(1, twice(props, props.copy(id = "lp2", fileName = "local.properties")))
        assertEquals(1, twice(props.copy(fileName = "gradle.properties"), props.copy(id = "gp", fileName = "Gradle.properties")))
        assertEquals(1, twice(env, env.copy(id = "env2", fileName = ".env.production")))
    }

    @Test fun aFileGoesByItsOwnName() {
        fun own(format: EnvFormat, env: String, name: String) = EnvFormats.customName(format, env, name)
        assertEquals("gradle.properties", own(EnvFormat.PROPERTIES, "prod", " gradle.properties "))
        assertEquals("", own(EnvFormat.PROPERTIES, "prod", "local.properties"))
        // A name that only says the type and stage again is not a name of its own.
        assertEquals("", own(EnvFormat.DOTENV, "prod", ".env.production"))
        assertEquals("", own(EnvFormat.DOTENV, "dev", ".env.local"))
        assertEquals(".env.production.local", own(EnvFormat.DOTENV, "prod", ".env.production.local"))
        assertEquals("", own(EnvFormat.XCCONFIG, "prod", "Release.xcconfig"))
        assertEquals("Secrets.xcconfig", own(EnvFormat.XCCONFIG, "prod", "Secrets.xcconfig"))
        assertEquals("appsettings.json", own(EnvFormat.JSON, "", "appsettings.json"))
        // A name of another type's doesn't count.
        assertEquals("", own(EnvFormat.PROPERTIES, "prod", "config.json"))

        val gradle = props.copy(fileName = "gradle.properties")
        assertEquals("gradle.properties", gradle.fileLabel)
        assertEquals("gradle.properties · prod", gradle.placeTitle())
        assertEquals("zz · gradle.properties", gradle.fullName())
        assertEquals("gradle.properties", EnvFormats.fileName(gradle))
        assertEquals("local.properties", props.fileLabel)
        assertEquals(".env", env.fileLabel)
        assertEquals(".env", env.copy(fileName = ".env.production").fileLabel)
        assertEquals("gradle.properties", KeyMap.places(gradle).first().second.label)

        assertNull(EnvFormats.fileNameProblem("gradle.properties"))
        assertNull(EnvFormats.fileNameProblem(""))
        assertTrue(EnvFormats.fileNameProblem("app/gradle.properties") != null)
    }

    @Test fun savingReplacesOnlyTheSameFile() {
        fun same(other: EnvFile, format: EnvFormat, fileName: String = "") =
            SetPlaces.sameSet(other, "zz/app", Service.ENV, "", "zz", "prod", "p1", "zz/app", format = format, fileName = fileName)
        assertTrue(same(props, EnvFormat.PROPERTIES))
        assertTrue(same(props, EnvFormat.PROPERTIES, "local.properties"))
        assertFalse(same(props, EnvFormat.PROPERTIES, "gradle.properties"))
        assertFalse(same(props, EnvFormat.DOTENV))
        assertTrue(same(props.copy(fileName = "gradle.properties"), EnvFormat.PROPERTIES, "gradle.properties"))
        // The stages of one file are each other's; another file's are not.
        val dev = props.copy(id = "lpd", environment = "dev")
        val gradle = props.copy(id = "gp", fileName = "gradle.properties")
        assertEquals(setOf("lp", "lpd"), SetPlaces.siblings(props, listOf(props, dev, gradle, env)).map { it.id }.toSet())
    }

    @Test fun aSetSavedBeforeStillLoadsAndKeepsWhatIsNew() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = json.decodeFromString(EnvFile.serializer(), """{"id":"zz1","project":"zz","environment":"prod","entries":[]}""")
        assertEquals(emptyList(), old.notNeeded)
        val kept = json.decodeFromString(EnvFile.serializer(), json.encodeToString(EnvFile.serializer(), old.copy(notNeeded = listOf("ZZ_A"), fileName = "gradle.properties", format = "properties")))
        assertEquals(listOf("ZZ_A"), kept.notNeeded)
        assertEquals("gradle.properties", kept.fileLabel)
    }
}
