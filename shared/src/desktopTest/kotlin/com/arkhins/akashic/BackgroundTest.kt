package com.arkhins.akashic

import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.VercelClient
import com.arkhins.akashic.ui.AlertKind
import com.arkhins.akashic.ui.Background
import com.arkhins.akashic.ui.WatchList
import com.arkhins.akashic.ui.WatchedPlace
import com.arkhins.akashic.ui.screens.FeedbackLink
import com.arkhins.akashic.ui.screens.features
import com.arkhins.akashic.ui.screens.questions
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The hourly check with the vault locked: what it notices, and what it keeps. Also the help pages' words. */
class BackgroundTest {
    /** A pretend api.vercel.com with one project and its variables, both changeable. */
    private class FakeVercel : Http {
        var envs = env("ZZ_A", "zzvalue1") + "," + env("ZZ_B", "zzvalue2")
        var projects = """[{"id":"prj_zz","name":"zz-app"}]"""
        var down = false
        val calls = mutableListOf<String>()
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = request("POST", url, body, headers, contentType)
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            val path = url.removePrefix(VercelClient.API).substringBefore('?')
            calls += "$method $path"
            if (down) return HttpResponse(500, "{}")
            if (headers["Authorization"] != "Bearer $TOKEN") return HttpResponse(403, """{"error":{"code":"forbidden","message":"Not authorized"}}""")
            return when {
                method != "GET" -> HttpResponse(405, "{}")
                path.endsWith("/projects/prj_zz/env") -> HttpResponse(200, """{"envs":[$envs]}""")
                path.endsWith("/projects") -> HttpResponse(200, projects)
                else -> HttpResponse(404, """{"error":{"code":"not_found","message":"Not found"}}""")
            }
        }
        companion object {
            fun env(key: String, value: String) = """{"id":"id_$key","key":"$key","value":"$value","type":"plain","target":["production"]}"""
            /** An encrypted value with its date; without [value] Vercel's list leaves it out, as it does now. */
            fun locked(key: String, value: String?, at: Long) =
                """{"id":"id_$key","key":"$key",""" + (if (value != null) """"value":"$value",""" else "") + """"type":"encrypted","target":["production"],"updatedAt":$at}"""
        }
    }

    private fun list() = WatchList(
        salt = "zz-salt", vercel = TOKEN,
        places = listOf(WatchedPlace("set1", "zz-app · Production", "Vercel", "prj_zz", "production")),
        projects = mapOf("prj_zz" to "zz-app"), items = 3,
    )

    @Test fun theFirstLookOnlyRemembersAndASecondWithNothingNewSaysNothing() = runBlocking {
        val http = FakeVercel()
        val (first, found) = Background.check(list(), http)
        assertTrue(found.isEmpty())
        assertEquals(2, first.places.single().marks?.size)
        val (second, again) = Background.check(first, http)
        assertTrue(again.isEmpty())
        assertEquals(first, second)
    }

    @Test fun aChangedValueIsNamedAndNeitherNamesNorValuesAreKept() = runBlocking {
        val http = FakeVercel()
        val (first, _) = Background.check(list(), http)
        http.envs = FakeVercel.env("ZZ_A", "zzvalue9") + "," + FakeVercel.env("ZZ_B", "zzvalue2")
        val (next, found) = Background.check(first, http)
        val f = found.single()
        assertEquals(AlertKind.SERVICE_CHANGED, f.kind)
        assertEquals("zz-app · Production changed on Vercel", f.title)
        assertEquals("1 value: ZZ_A", f.text)
        assertEquals("set:set1", f.open)
        // What is written to the device holds marks only.
        val kept = Background.encode(next)
        listOf("ZZ_A", "ZZ_B", "zzvalue").forEach { assertFalse(it in kept, it) }
        // Told once: the next look starts from what was just seen.
        assertTrue(Background.check(next, http).second.isEmpty())
    }

    @Test fun aHiddenValueThatBecomesReadableIsNoChange() = runBlocking {
        val http = FakeVercel()
        http.envs = FakeVercel.locked("ZZ_A", null, 1765000000000) + "," + FakeVercel.env("ZZ_B", "zzvalue2")
        val (first, _) = Background.check(list(), http)
        // The app learns to read it: same value on Vercel, same date. Nothing to tell.
        http.envs = FakeVercel.locked("ZZ_A", "zzvalue1", 1765000000000) + "," + FakeVercel.env("ZZ_B", "zzvalue2")
        val (second, found) = Background.check(first, http)
        assertTrue(found.isEmpty(), found.joinToString { it.text })
        // A real change after that, with a new date, is still told.
        http.envs = FakeVercel.locked("ZZ_A", "zzvalue7", 1766000000000) + "," + FakeVercel.env("ZZ_B", "zzvalue2")
        assertEquals("1 value: ZZ_A", Background.check(second, http).second.single().text)
    }

    @Test fun addedAndRemovedValuesAreBothTold() = runBlocking {
        val http = FakeVercel()
        val (first, _) = Background.check(list(), http)
        http.envs = FakeVercel.env("ZZ_B", "zzvalue2") + "," + FakeVercel.env("ZZ_C", "zzvalue3")
        assertEquals("1 value: ZZ_C · 1 value removed", Background.check(first, http).second.single().text)
    }

    @Test fun aServiceThatCannotBeReachedKeepsWhatWasSeenAndSaysNothing() = runBlocking {
        val http = FakeVercel()
        val (first, _) = Background.check(list(), http)
        http.down = true
        val (next, found) = Background.check(first, http)
        assertTrue(found.isEmpty())
        assertEquals(first, next)
        // A sign-in that stopped working is no reason to call a project deleted either.
        http.down = false
        val (other, none) = Background.check(first.copy(vercel = "zzWrongTokenzzzzzzzzzzzzz"), http)
        assertTrue(none.isEmpty())
        assertEquals(first.places, other.places)
    }

    @Test fun aDeletedProjectIsToldOnce() = runBlocking {
        val http = FakeVercel()
        val two = list().let { it.copy(projects = it.projects + ("prj_gone" to "zz-old")) }
        val (next, found) = Background.check(two, http)
        assertEquals(listOf("zz-old was deleted on Vercel"), found.filter { it.kind == AlertKind.PROJECT_GONE }.map { it.title })
        assertEquals(listOf("prj_gone"), next.told)
        assertTrue(Background.check(next, http).second.isEmpty())
        // An empty answer where several projects were is not believed.
        http.projects = "[]"
        assertTrue(Background.check(two, http).second.none { it.kind == AlertKind.PROJECT_GONE })
    }

    @Test fun kindsTurnedOffAreNotLookedFor() = runBlocking {
        val http = FakeVercel()
        val (next, found) = Background.check(list(), http, setOf(AlertKind.SERVICE_CHANGED.name, AlertKind.PROJECT_GONE.name))
        assertTrue(found.isEmpty())
        assertTrue(http.calls.isEmpty())
        assertNull(next.places.single().marks)
    }

    @Test fun marksDependOnTheSaltAndTheListSurvivesBeingWritten() = runBlocking {
        val http = FakeVercel()
        val (a, _) = Background.check(list(), http)
        val (b, _) = Background.check(list().copy(salt = "zz-other"), http)
        assertTrue(a.places.single().marks!!.keys.intersect(b.places.single().marks!!.keys).isEmpty())
        assertEquals(a, Background.decode(Background.encode(a)))
        assertNotNull(Background.decode("""{"salt":"zz","later":"a field from a newer version"}"""))
        assertNull(Background.decode("not a list"))
    }

    @Test fun feedbackBecomesAGitHubIssueLink() {
        val url = FeedbackLink.url("Idea", "Dark icons, please & thanks\nSecond line: é", "Akashic 0.0.0.0 · phone")
        assertTrue(url.startsWith("https://github.com/"), url)
        assertTrue("/issues/new?title=Idea%3A%20Dark%20icons%2C%20please%20%26%20thanks&body=" in url, url)
        assertTrue(url.endsWith("Second%20line%3A%20%C3%A9%0A%0AAkashic%200.0.0.0%20%C2%B7%20phone"), url)
        // Without the version line nothing is added, and a long first line is cut for the title only.
        val long = "z".repeat(90)
        val plain = FeedbackLink.url("Problem", long, "")
        assertTrue("title=Problem%3A%20" + "z".repeat(59) + "%E2%80%A6&body=" + long in plain, plain)
        assertTrue(plain.endsWith(long))
    }

    @Test fun aPastedKeyIsNoticedInFeedback() {
        assertFalse(FeedbackLink.looksSecret("The Codes tab is slow on my phone when there are 40 codes."))
        assertFalse(FeedbackLink.looksSecret("https://zz.example/a-long-path-with-no-digits-in-it-at-all"))
        assertTrue(FeedbackLink.looksSecret("it says zz_live_4f2aZZ00112233445566778899aabb is wrong"))
        assertTrue(FeedbackLink.looksSecret("-----BEGIN PRIVATE KEY-----"))
    }

    @Test fun theGuideAndTheQuestionsAreWhole() {
        assertEquals(features.size, features.map { it.title }.toSet().size)
        features.forEach { f -> assertTrue(f.points.size in 2..4 && f.line.isNotBlank() && f.go.isNotBlank(), f.title) }
        val all = questions.flatMap { it.items }
        assertEquals(all.size, all.map { it.first }.toSet().size)
        all.forEach { (q, a) -> assertTrue(q.endsWith("?") && a.length > 30, q) }
    }

    private companion object { const val TOKEN = "zzVercelTokenzzzzzzzzzzzz" }
}
