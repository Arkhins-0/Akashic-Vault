package com.arkhins.akashic

import com.arkhins.akashic.dev.Checkup
import com.arkhins.akashic.dev.Clashes
import com.arkhins.akashic.dev.Fill
import com.arkhins.akashic.dev.OnlyHere
import com.arkhins.akashic.dev.ValueLinks
import com.arkhins.akashic.ui.screens.firstChoice
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a value meets elsewhere while it goes in, and empty names the vault can fill. */
class MatchesTest {
    private val envProd = EnvFile(id = "env", project = "zz", environment = "prod", kind = "env", projectId = "p1", updatedAt = 5, entries = listOf(
        EnvEntry("DATABASE_URL", "postgres://zz-prod.example/db"), EnvEntry("STRIPE_KEY", "sk_live_zz_1111_abcdefgh"), EnvEntry("ONLY_ENV", "zz-only-here"),
    ))
    private val envDev = EnvFile(id = "dev", project = "zz", environment = "dev", kind = "env", projectId = "p1", updatedAt = 9, entries = listOf(
        EnvEntry("DATABASE_URL", "postgres://localhost/zz"), EnvEntry("DEV_ONLY", "zz-dev-value"),
    ))
    /** Vercel hides sensitive values: they come as names. */
    private val vercel = EnvFile(id = "vc", project = "zz-app", environment = "production", kind = "vercel", projectId = "p1", entries = listOf(
        EnvEntry("DATABASE_URL", ""), EnvEntry("STRIPE_KEY", ""), EnvEntry("DEV_ONLY", ""), EnvEntry("NOT_ANYWHERE", ""), EnvEntry("HAS_ONE", "zz-kept"),
    ))
    /** GitHub never shows a secret. */
    private val github = EnvFile(id = "gh", project = "zz/app", environment = "repository", kind = "github", projectId = "p1", entries = listOf(
        EnvEntry("stripe_key", ""), EnvEntry("STRIPE_SECRET", "sk_live_zz_1111_abcdefgh"),
    ))
    private val other = EnvFile(id = "x", project = "yy", environment = "prod", kind = "env", projectId = "p2", entries = listOf(EnvEntry("NOT_ANYWHERE", "yy-value")))
    private val all = listOf(envProd, envDev, vercel, github, other)

    @Test
    fun emptyNamesAreFilledFromTheSameProject() {
        val rows = Fill.forSet(vercel, all).associateBy { it.key }
        // A name no set of the project holds stays out; another project's value is never offered.
        assertEquals(setOf("DATABASE_URL", "STRIPE_KEY", "DEV_ONLY"), rows.keys)
        // Production takes the production file's value first; the dev one is there to choose, with a caution.
        val db = rows.getValue("DATABASE_URL")
        assertEquals(listOf("postgres://zz-prod.example/db", "postgres://localhost/zz"), db.options.map { it.value })
        assertEquals(listOf("", "for another environment"), db.options.map { it.caution })
        assertEquals("zz · .env · prod", db.options[0].from)
        assertTrue(db.sure && rows.getValue("STRIPE_KEY").sure)
        // Only the dev file has it: offered, but not ticked from the start.
        assertTrue(!rows.getValue("DEV_ONLY").sure)

        val filled = Fill.apply(vercel, mapOf("DATABASE_URL" to db.options[0].value, "HAS_ONE" to "zz-other"))
        assertEquals("postgres://zz-prod.example/db", filled.entries.first { it.key == "DATABASE_URL" }.value)
        // A name that has a value is left alone, and so is one that wasn't picked.
        assertEquals("zz-kept", filled.entries.first { it.key == "HAS_ONE" }.value)
        assertEquals("", filled.entries.first { it.key == "STRIPE_KEY" }.value)
    }

    @Test
    fun valuesOnlyInTheFileAreAddedOrKeptLocal() {
        val file = EnvFile(id = "f", project = "zz", environment = "prod", kind = "env", projectId = "p1", entries = listOf(
            EnvEntry("DATABASE_URL", "postgres://zz-prod.example/db"), EnvEntry("ZZ_NEW_KEY", "zz-new-0001"), EnvEntry("PORT", "3000"),
            EnvEntry("ZZ_LOCAL_DB", "postgres://localhost/zz"), EnvEntry("ZZ_RENAMED", "zz-same-value"), EnvEntry("ZZ_EMPTY", ""), EnvEntry("ZZ_SAID_LOCAL", "zz-mine", local = true),
        ))
        val beta = file.copy(id = "b", environment = "beta", entries = listOf(EnvEntry("ZZ_BETA_ONLY", "zz-beta-0001")))
        val production = EnvFile(id = "v", project = "zz-app", environment = "production", kind = "vercel", projectId = "p1", entries = listOf(
            EnvEntry("database_url", ""), EnvEntry("ZZ_OTHER_NAME", "zz-same-value", targets = listOf("production")),
        ))
        val preview = production.copy(id = "w", environment = "preview", entries = emptyList())
        val actions = EnvFile(id = "g", project = "zz/app", environment = "repository", kind = "github", projectId = "p1", entries = emptyList())
        val elsewhere = production.copy(id = "x", projectId = "p2")
        val all = listOf(file, beta, production, preview, actions, elsewhere)

        // A value with no home is asked about once, with the places it could go to, the hosting first. A name
        // there in another case, a value there under another name, an empty value and one marked local have one.
        val found = OnlyHere.forFile(file, all)!!
        assertEquals(listOf("v", "g"), found.places.map { it.id })
        assertEquals(listOf("ZZ_NEW_KEY" to false, "PORT" to true, "ZZ_LOCAL_DB" to true), found.rows.map { it.key to it.local })
        // beta goes with Preview, never with Production or the repo-wide Actions.
        assertEquals(listOf("w") to listOf("ZZ_BETA_ONLY"), OnlyHere.forFile(beta, all)!!.let { t -> t.places.map { it.id } to t.rows.map { it.key } })
        // From the hosting's side it is the same question. The repo's Actions don't ask while there is hosting to ask on.
        assertEquals(listOf("f"), OnlyHere.forPlace(production, all).map { it.file.id })
        assertEquals(emptyList(), OnlyHere.forPlace(actions, all))
        // With nothing but Actions beside the file, the file says nothing by itself and the Actions page asks.
        assertNull(OnlyHere.forFile(file, listOf(file, actions)))
        assertEquals(5, OnlyHere.forPlace(actions, listOf(file, actions)).single().rows.size)

        // Not every value is for the hosting: one the repo's Actions hold, or another service's set, has its home there.
        val built = actions.copy(entries = listOf(EnvEntry("ZZ_NEW_KEY", "zz-new-0001")))
        val database = EnvFile(id = "n", project = "zz-db", environment = "main", kind = "other", service = "Neon", projectId = "p1", entries = listOf(EnvEntry("ZZ_DB_URL", "postgres://localhost/zz")))
        assertEquals(listOf("PORT", "ZZ_LOCAL_DB"), OnlyHere.forFile(file, listOf(file, production, built))!!.rows.map { it.key })
        assertEquals(listOf("PORT"), OnlyHere.forFile(file, listOf(file, production, built, database))!!.rows.map { it.key })
        // A short value under another name says nothing; a place of another stage or project isn't a home.
        val flags = production.copy(id = "v2", entries = listOf(EnvEntry("ZZ_FLAG", "3000", targets = listOf("production"))))
        assertEquals(listOf("PORT"), OnlyHere.forFile(file, listOf(file, flags, built, database, preview.copy(entries = listOf(EnvEntry("PORT", "1"))), elsewhere.copy(entries = listOf(EnvEntry("PORT", "1")))))!!
            .rows.filter { it.key == "PORT" }.map { it.key })
        // The first answer is the hosting, or the place whose page asked; the Actions are never guessed.
        assertEquals("v", found.firstChoice(null))
        assertEquals("g", found.firstChoice("g"))
        assertNull(found.copy(places = listOf(actions)).firstChoice(null))

        // Added values wait in the place as its own, for its environment; marked ones are never asked about again.
        val added = OnlyHere.add(production, found.rows.filter { !it.local })
        assertEquals(EnvEntry("ZZ_NEW_KEY", "zz-new-0001", targets = listOf("production")), added.entries.last())
        assertEquals(added, OnlyHere.add(added, found.rows.filter { !it.local }))
        val kept = OnlyHere.keepLocal(file, setOf("PORT", "ZZ_LOCAL_DB"))
        assertNull(OnlyHere.forFile(kept, listOf(kept, added)))
        assertEquals(listOf("PORT"), OnlyHere.between(OnlyHere.keepLocal(kept, setOf("PORT"), local = false), added).map { it.key })

        // The checkup says it once per file, and stops once each value has its answer.
        fun only(sets: List<EnvFile>) = Checkup.run(sets, emptyList(), emptyList()).filter { it.id.startsWith("only:") }.map { it.title }
        assertEquals(listOf("3 values in zz · .env · prod have no place yet"), only(listOf(file, production, actions)))
        assertEquals(emptyList(), only(listOf(kept, added)))
    }

    @Test
    fun aFirebaseAppKeepsItsOwnKeyAndAppId() {
        fun c(k: String, v: String) = EnvEntry(k, v, secret = false)
        val web = EnvFile(id = "w", project = "zz-fire", environment = "web", kind = "firebase", projectId = "p1", entries = listOf(
            c("apiKey", "AIzaZZwebwebwebwebweb"), c("appId", "1:1:web:zz"), c("storageBucket", "zz-fire.firebasestorage.app"), c("messagingSenderId", "1234567")))
        val android = EnvFile(id = "a", project = "zz-fire", environment = "android", kind = "firebase", projectId = "p1", entries = listOf(
            c("apiKey", ""), c("appId", ""), c("storageBucket", ""), c("messagingSenderId", "")))
        // The web app's key and app ID are its own; only what the whole Firebase project shares is offered.
        assertEquals(listOf("storageBucket", "messagingSenderId"), Fill.forSet(android, listOf(web, android)).map { it.key })
    }

    @Test
    fun checkupLeavesOutWhatIsNotWrong() {
        fun file(id: String, repo: String, projectId: String = "p1") = EnvFile(id = id, project = "zz", environment = "prod", kind = "env", projectId = projectId, repo = repo, entries = listOf(EnvEntry("ZZ_A", "1")))
        fun twice(sets: List<EnvFile>) = Checkup.run(sets, emptyList(), emptyList()).count { it.id.startsWith("twice:") }
        // One name under two apps, or in two projects, is two files; under one app it is saved twice.
        assertEquals(0, twice(listOf(file("a", "zz/api"), file("b", "zz/web"))))
        assertEquals(0, twice(listOf(file("a", "zz/api"), file("b", "zz/api", projectId = "p2"))))
        assertEquals(1, twice(listOf(file("a", "zz/api"), file("b", "ZZ/API"))))
        // A set that is the same as its service has nothing to say, synced before or not.
        val gh = listOf(github.copy(entries = listOf(EnvEntry("STRIPE_SECRET", "sk_live_zz_1111_abcdefgh"))))
        fun never(differs: Int) = Checkup.run(gh, emptyList(), emptyList(), syncs = { true }, differs = { differs }).filter { it.id.startsWith("never:") }
        assertEquals(emptyList(), never(0))
        assertEquals(listOf("zz/app · Actions · Repository isn't the same as GitHub" to "2 names differ. Open it to sync"), never(2).map { it.title to it.detail })
    }

    @Test
    fun aSetSaysWhichEmptyNamesItFillsElsewhere() {
        val gives = Fill.fromSet(envProd, all)
        // GitHub's name differs only in case: it still matches.
        assertEquals(mapOf("vc" to listOf("DATABASE_URL", "STRIPE_KEY"), "gh" to listOf("stripe_key")), gives.associate { it.set.id to it.rows.map { r -> r.key } })
        assertEquals(emptyList(), Fill.fromSet(other, all))
        // The checkup points at each set that can be filled.
        val found = Checkup.run(all, emptyList(), emptyList()).filter { it.id.startsWith("fill:") }
        assertEquals(setOf("fill:vc", "fill:gh"), found.map { it.id }.toSet())
        assertTrue(found.first { it.id == "fill:vc" }.title.startsWith("3 empty names in zz-app"))
    }

    @Test
    fun setsOutsideAnyProjectAreOfferedButNeverTicked() {
        val a = EnvFile(id = "a", project = "zz-app", environment = "production", kind = "vercel", entries = listOf(EnvEntry("TOKEN", "")))
        val b = EnvFile(id = "b", project = "zz", environment = "prod", kind = "env", entries = listOf(EnvEntry("TOKEN", "zz-token-value")))
        val row = Fill.forSet(a, listOf(a, b, envProd)).single()
        assertEquals("not in a project", row.options.single().caution)
        assertTrue(!row.sure)
    }

    @Test
    fun aNameWithAnotherValueIsPointedOutBeforeSaving() {
        // Going into Vercel Production: the production file holds another value; the dev file's doesn't count.
        val typed = listOf(EnvEntry("DATABASE_URL", "postgres://zz-new.example/db"), EnvEntry("ONLY_ENV", "zz-only-here"), EnvEntry("BRAND_NEW", "zz-brand-new"))
        val clashes = Clashes.otherValues(typed, vercel, all)
        assertEquals(listOf("DATABASE_URL"), clashes.map { it.key })
        assertEquals("zz · .env · prod", clashes[0].where)
        assertEquals("postgres://zz-prod.example/db", clashes[0].value)
        // A set outside a project, or one whose stage isn't known, compares with nothing.
        assertEquals(emptyList(), Clashes.otherValues(typed, vercel.copy(projectId = ""), all))
        assertEquals(emptyList(), Clashes.otherValues(typed, vercel.copy(environment = ""), all))
    }

    @Test
    fun aValueUnderAnotherNameIsPointedOut() {
        val index = ValueLinks.index(all)
        val typed = listOf(EnvEntry("STRIPE_LIVE", "sk_live_zz_1111_abcdefgh"), EnvEntry("FRESH", "zz-fresh-value-0001"), EnvEntry("PORT", "3000", secret = false))
        val clashes = Clashes.otherNames(typed, "new", index)
        assertEquals(listOf("STRIPE_LIVE"), clashes.map { it.key })
        assertTrue(!clashes[0].otherValue && clashes[0].otherName in setOf("STRIPE_KEY", "STRIPE_SECRET"))
        // The same value under its own name is simply shared: nothing to say. Its own set is not "elsewhere".
        assertEquals(emptyList(), Clashes.otherNames(listOf(EnvEntry("ONLY_ENV", "zz-only-here")), "env", index))
    }
}
