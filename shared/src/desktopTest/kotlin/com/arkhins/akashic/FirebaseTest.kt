package com.arkhins.akashic

import com.arkhins.akashic.sync.FbPlatform
import com.arkhins.akashic.sync.FirebaseClient
import com.arkhins.akashic.sync.FirebaseException
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.ui.screens.firebaseSetFor
import com.arkhins.akashic.ui.screens.firebaseSetMatches
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlinx.coroutines.runBlocking
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Firebase as the app reads it, from a fake of Google's Firebase Management API with ZZ data only. */
@OptIn(ExperimentalEncodingApi::class)
class FirebaseTest {
    private val googleServices = """{"project_info":{"project_number":"100000000001","project_id":"zz-demo","storage_bucket":"zz-demo.appspot.com"},
        "client":[{"client_info":{"mobilesdk_app_id":"1:100000000001:android:zz01","android_client_info":{"package_name":"com.zz.demo"}},
        "api_key":[{"current_key":"AIzaZZ-android-key"}]}],"configuration_version":"1"}"""

    inner class FakeGoogle : Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "{}")
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            if (headers["Authorization"] != "Bearer zz-token") return HttpResponse(401, """{"error":{"code":401,"message":"Request had invalid authentication credentials."}}""")
            val path = url.removePrefix(FirebaseClient.API)
            return when {
                path.startsWith("/projects?") && "pageToken=p2" in path -> HttpResponse(200, """{"results":[{"projectId":"zz-other","projectNumber":"100000000002","displayName":"ZZ Other"}]}""")
                path.startsWith("/projects?") -> HttpResponse(200, """{"results":[{"projectId":"zz-demo","projectNumber":"100000000001","displayName":"ZZ Demo",
                    "resources":{"storageBucket":"zz-demo.appspot.com","hostingSite":"zz-demo","locationId":"asia-south1"}}],"nextPageToken":"p2"}""")
                path.startsWith("/projects/zz-demo:searchApps") -> HttpResponse(200, """{"apps":[
                    {"appId":"1:100000000001:web:zz03","displayName":"ZZ Web","platform":"WEB","state":"ACTIVE"},
                    {"appId":"1:100000000001:android:zz01","displayName":"ZZ Android","platform":"ANDROID","namespace":"com.zz.demo","state":"ACTIVE"},
                    {"appId":"1:100000000001:android:zz02","displayName":"ZZ Old","platform":"ANDROID","namespace":"com.zz.old","state":"DELETED"}]}""")
                path == "/projects/-/webApps/1:100000000001:web:zz03/config" -> HttpResponse(200, """{"projectId":"zz-demo","appId":"1:100000000001:web:zz03",
                    "apiKey":"AIzaZZ-web-key","authDomain":"zz-demo.firebaseapp.com","storageBucket":"zz-demo.appspot.com","messagingSenderId":"100000000001"}""")
                path == "/projects/-/androidApps/1:100000000001:android:zz01/config" ->
                    HttpResponse(200, """{"configFilename":"google-services.json","configFileContents":"${Base64.encode(googleServices.encodeToByteArray())}"}""")
                path == "/projects/-/androidApps/1:100000000001:android:zz01/sha" -> HttpResponse(200, """{"certificates":[{"shaHash":"aabbccdd","certType":"SHA_1"}]}""")
                else -> HttpResponse(404, """{"error":{"code":404,"message":"Not found"}}""")
            }
        }
    }

    private val c = FirebaseClient(FakeGoogle())

    @Test fun projectsAreReadAcrossPages() = runBlocking {
        val p = c.projects("zz-token")
        assertEquals(listOf("zz-demo", "zz-other"), p.map { it.id })
        assertEquals("zz-demo.appspot.com", p[0].bucket)
        assertEquals("asia-south1", p[0].location)
    }

    @Test fun appsSkipRemovedOnesAndAndroidComesFirst() = runBlocking {
        val apps = c.apps("zz-token", "zz-demo")
        assertEquals(listOf(FbPlatform.ANDROID, FbPlatform.WEB), apps.map { it.platform })
        assertEquals("com.zz.demo", apps[0].namespace)
    }

    @Test fun eachAppsConfigComesAsValuesAndTheFile() = runBlocking {
        val apps = c.apps("zz-token", "zz-demo")
        val android = c.config("zz-token", apps[0])
        assertEquals("google-services.json", android.fileName)
        assertTrue("project_info" in android.file)
        assertTrue(android.entries.any { it.key == "apiKey" && it.value == "AIzaZZ-android-key" })
        val web = c.config("zz-token", apps[1])
        assertEquals("zz-demo.firebaseapp.com", web.entries.first { it.key == "authDomain" }.value)
        assertEquals(listOf("AA:BB:CC:DD"), c.shas("zz-token", apps[0].id).map { it.hash })
    }

    @Test fun anExpiredTokenSaysToSignInAgain() = runBlocking {
        val e = assertFailsWith<FirebaseException> { c.projects("zz-stale") }
        assertEquals(401, e.status)
    }

    @Test fun theVaultSetIsFoundByItsAppId() = runBlocking {
        val apps = c.apps("zz-token", "zz-demo")
        val web = c.config("zz-token", apps[1])
        val kept = EnvFile(id = "zz1", project = "zz-demo", environment = "web", kind = "firebase", entries = web.entries)
        val other = EnvFile(id = "zz2", project = "zz-demo", environment = "android", kind = "firebase",
            entries = listOf(EnvEntry("appId", "1:100000000001:android:zz09")))
        assertEquals("zz1", firebaseSetFor(listOf(kept, other), "zz-demo", apps[1])?.id)
        assertTrue(firebaseSetMatches(kept, web))
        assertFalse(firebaseSetMatches(kept.copy(entries = web.entries.map { if (it.key == "apiKey") it.copy(value = "AIzaZZ-old") else it }), web))
        // The Android set holds another app's ID, so this Android app has none yet.
        assertEquals(null, firebaseSetFor(listOf(kept, other), "zz-demo", apps[0]))
    }
}
