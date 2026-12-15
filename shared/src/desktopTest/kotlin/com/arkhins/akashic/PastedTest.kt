package com.arkhins.akashic

import com.arkhins.akashic.dev.Pasted
import com.arkhins.akashic.dev.Service
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PastedTest {
    private val googleServices = """
        {
          "project_info": { "project_number": "123456789", "project_id": "zz-test", "storage_bucket": "zz-test.firebasestorage.app" },
          "client": [
            {
              "client_info": { "mobilesdk_app_id": "1:123456789:android:abc", "android_client_info": { "package_name": "com.zz.test" } },
              "oauth_client": [],
              "api_key": [ { "current_key": "AIzaZZTestKey" } ]
            }
          ],
          "configuration_version": "1"
        }
    """.trimIndent()

    private val expected = mapOf(
        "apiKey" to "AIzaZZTestKey", "projectId" to "zz-test", "messagingSenderId" to "123456789",
        "storageBucket" to "zz-test.firebasestorage.app", "appId" to "1:123456789:android:abc", "packageName" to "com.zz.test",
    )

    @Test fun googleServicesInAFirebaseSetBecomesItsValues() {
        // Whichever box it lands in, the values are plain config and the file is kept whole.
        for (secret in listOf(false, true)) {
            val r = Pasted.read(Service.FIREBASE, secret, googleServices)
            assertEquals(expected, r.entries.associate { it.key to it.value })
            assertTrue(r.entries.none { it.secret })
            assertEquals(googleServices, r.source)
        }
        assertEquals(6, Pasted.whole(Service.FIREBASE, true, googleServices)?.entries?.size)
    }

    @Test fun aFileCutShortStillGivesItsValues() {
        val cut = googleServices.substringBefore("\"configuration_version\"")
        val r = Pasted.read(Service.FIREBASE, false, cut)
        assertEquals(expected, r.entries.associate { it.key to it.value })
        assertNull(r.source)
        // Curly quotes from a chat app.
        val curly = googleServices.replace("\"project_info\"", "\u201Cproject_info\u201D")
        assertEquals("zz-test", Pasted.read(Service.FIREBASE, false, curly).entries.first { it.key == "projectId" }.value)
    }

    @Test fun inAnotherSetTheFileIsOneValue() {
        val r = Pasted.read(Service.GITHUB, true, googleServices)
        assertEquals(listOf("GOOGLE_SERVICES_JSON"), r.entries.map { it.key })
        assertEquals(googleServices, r.entries.single().value)
        assertTrue(r.entries.single().secret)
    }

    @Test fun aServiceAccountKeyIsAlwaysASecret() {
        val key = "{\n  \"type\": \"service_account\",\n  \"project_id\": \"zz-test\",\n  \"private_key\": \"zz\"\n}"
        val inFirebase = Pasted.read(Service.FIREBASE, false, key).entries.single()
        assertEquals("zz_test_FIREBASE_SERVICE_ACCOUNT.json", inFirebase.key)
        assertTrue(inFirebase.secret)
        // As base64 it is decoded and kept as the same file, whichever box it lands in.
        val b64 = com.arkhins.akashic.vault.Vault.b64(key.encodeToByteArray())
        listOf(true, false).forEach { box ->
            val decoded = Pasted.read(Service.FIREBASE, box, b64).entries.single()
            assertEquals("zz_test_FIREBASE_SERVICE_ACCOUNT.json", decoded.key)
            assertEquals(key, decoded.value)
            assertTrue(decoded.secret)
        }
        // The name survives the edit box: it reads back as one entry with the whole file.
        val back = com.arkhins.akashic.dev.EnvParser.parse(com.arkhins.akashic.dev.EnvParser.format(listOf(inFirebase))).entries.single()
        assertEquals("zz_test_FIREBASE_SERVICE_ACCOUNT.json", back.key)
        // Elsewhere base64 stays base64, under a name the service accepts.
        assertEquals("SERVICE_ACCOUNT_BASE64", Pasted.read(Service.GITHUB, true, b64).entries.single().key)
        assertEquals("FIREBASE_SERVICE_ACCOUNT_ZZ_TEST", Pasted.read(Service.GITHUB, true, key).entries.single().key)
    }

    @Test fun keyValueLinesStayInTheirPart() {
        val lines = "ZZ_ONE=1\nZZ_TWO=\"two\""
        assertTrue(Pasted.read(Service.GITHUB, true, lines).entries.all { it.secret })
        assertTrue(Pasted.read(Service.GITHUB, false, lines).entries.none { it.secret })
        assertEquals(listOf("ZZ_ONE", "ZZ_TWO"), Pasted.read(Service.VERCEL, true, lines).entries.map { it.key })
    }

    @Test fun firebaseConfigSnippetIsRead() {
        val snippet = "const firebaseConfig = {\n  apiKey: \"AIzaZZ\",\n  projectId: \"zz-test\"\n};"
        assertEquals(mapOf("apiKey" to "AIzaZZ", "projectId" to "zz-test"), Pasted.read(Service.FIREBASE, false, snippet).entries.associate { it.key to it.value })
        assertEquals(2, Pasted.whole(Service.FIREBASE, true, snippet)?.entries?.size)
    }

    private val infoPlist = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        <plist version="1.0">
        <dict>
        	<key>API_KEY</key>
        	<string>AIzaZZiOSKey</string>
        	<key>GCM_SENDER_ID</key>
        	<string>123456789</string>
        	<key>PLIST_VERSION</key>
        	<string>1</string>
        	<key>BUNDLE_ID</key>
        	<string>com.zz.test</string>
        	<key>PROJECT_ID</key>
        	<string>zz-test</string>
        	<key>STORAGE_BUCKET</key>
        	<string>zz-test.firebasestorage.app</string>
        	<key>IS_ADS_ENABLED</key>
        	<false></false>
        	<key>IS_GCM_ENABLED</key>
        	<true/>
        	<key>GOOGLE_APP_ID</key>
        	<string>1:123456789:ios:abc</string>
        </dict>
        </plist>
    """.trimIndent()

    private val iosExpected = mapOf(
        "apiKey" to "AIzaZZiOSKey", "projectId" to "zz-test", "messagingSenderId" to "123456789",
        "storageBucket" to "zz-test.firebasestorage.app", "appId" to "1:123456789:ios:abc", "bundleId" to "com.zz.test",
    )

    @Test fun anIosPlistInAFirebaseSetBecomesItsValues() {
        // The only thing Firebase gives for an iOS app: read whole, from either box, and kept beside its values.
        for (secret in listOf(false, true)) {
            val r = Pasted.read(Service.FIREBASE, secret, infoPlist)
            assertEquals(iosExpected, r.entries.associate { it.key to it.value })
            assertTrue(r.entries.none { it.secret })
            assertEquals(infoPlist, r.source)
        }
        assertEquals(6, Pasted.whole(Service.FIREBASE, false, infoPlist)?.entries?.size)
        // Cut short by the clipboard: the values it still has, and no file kept.
        val cut = Pasted.read(Service.FIREBASE, false, infoPlist.substringBefore("<key>GOOGLE_APP_ID</key>"))
        assertEquals("com.zz.test", cut.entries.first { it.key == "bundleId" }.value)
        assertNull(cut.source)
        // Both ways Firebase and Xcode write a switch are read.
        val all = com.arkhins.akashic.dev.FirebaseConfig.plistValues(infoPlist)
        assertEquals("false", all["IS_ADS_ENABLED"])
        assertEquals("true", all["IS_GCM_ENABLED"])
    }

    @Test fun anIosPlistElsewhereIsOneValueAndIsKnownAsBase64() {
        val r = Pasted.read(Service.GITHUB, true, infoPlist)
        assertEquals(listOf("GOOGLE_SERVICE_INFO_PLIST"), r.entries.map { it.key })
        assertEquals(infoPlist, r.entries.single().value)
        val b64 = com.arkhins.akashic.dev.FirebaseConfig.base64(infoPlist)
        assertEquals("GoogleService-Info.plist", com.arkhins.akashic.dev.Inspect.value(b64)?.kind)
        assertEquals(listOf("GOOGLE_SERVICE_INFO_PLIST_BASE64"), Pasted.read(Service.GITHUB, true, b64).entries.map { it.key })
    }

    @Test fun aPlistMadeFromTypedValuesReadsBackTheSame() {
        val entries = iosExpected.map { (k, v) -> com.arkhins.akashic.vault.EnvEntry(k, v, secret = false) }
        val made = com.arkhins.akashic.dev.FirebaseConfig.infoPlist(entries)!!
        assertTrue(com.arkhins.akashic.dev.FirebaseConfig.isInfoPlist(made))
        assertEquals(iosExpected, com.arkhins.akashic.dev.FirebaseConfig.parseInfoPlist(made).associate { it.key to it.value })
        // Without the app's own IDs there is no file to make.
        assertNull(com.arkhins.akashic.dev.FirebaseConfig.infoPlist(entries.filter { it.key != "bundleId" }))
    }

    @Test fun anUnfinishedOrOrdinaryValueIsLeftAlone() {
        assertNull(Pasted.whole(Service.FIREBASE, false, googleServices.dropLast(20)))
        assertNull(Pasted.whole(Service.GITHUB, true, "{ \"hello\": \"world\" }"))
        assertNull(Pasted.whole(Service.GITHUB, true, "ZZ_NAME"))
    }
}
