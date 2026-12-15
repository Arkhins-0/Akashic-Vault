package com.arkhins.akashic

import com.arkhins.akashic.dev.Checkup
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SetPlaces
import com.arkhins.akashic.dev.ValueLinks
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.placeTitle
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A Firebase app's own name: typed once, shown in place of "Android app" wherever the app is named. */
class AppNameTest {
    private val bucket = EnvEntry("storageBucket", "zz-fire.firebasestorage.app", secret = false)
    private val android = EnvFile(id = "a", project = "zz-fire", environment = "android", kind = "firebase", projectId = "p1", entries = listOf(bucket))
    private val web = EnvFile(id = "w", project = "zz-fire", environment = "web", kind = "firebase", projectId = "p1", entries = listOf(bucket))

    @Test
    fun aTypedNameStandsInForTheKindOfApp() {
        assertEquals("Android app", android.childLabel())
        assertEquals("Android app", android.scopeName())
        val named = android.copy(label = "ZZ Reader")
        assertEquals("ZZ Reader", named.childLabel())
        assertEquals("ZZ Reader", named.scopeName())
        assertEquals("Firebase · ZZ Reader", named.placeTitle())
        // Where a value also lives says the Firebase project first, then the app by its name.
        val place = ValueLinks.setPlace(named, "storageBucket")
        assertEquals("zz-fire", place.owner)
        assertEquals("Firebase · ZZ Reader", place.spot)
        assertEquals("android", place.part)
        // The tag on a value the apps share names the other app the same way.
        assertEquals(mapOf("storageBucket" to "Shared · ZZ Reader"), SetPlaces.sharedTags(web, listOf(web, named)))
        assertEquals(mapOf("storageBucket" to "Shared · Web app"), SetPlaces.sharedTags(named, listOf(web, named)))
    }

    @Test
    fun twoAppsOfOneKindAreToldApartByName() {
        assertTrue(SetPlaces.sameSet(android, "", Service.FIREBASE, "", "zz-fire", "android", "p1", ""))
        assertTrue(!SetPlaces.sameSet(android, "", Service.FIREBASE, "", "zz-fire", "android", "p1", "", label = "ZZ Lite"))
        assertTrue(SetPlaces.sameSet(android.copy(label = "ZZ Lite"), "", Service.FIREBASE, "", "zz-fire", "android", "p1", "", label = "zz lite "))
        fun twice(sets: List<EnvFile>) = Checkup.run(sets, emptyList(), emptyList()).count { it.id.startsWith("twice:") }
        assertEquals(1, twice(listOf(android, android.copy(id = "b"))))
        assertEquals(0, twice(listOf(android, android.copy(id = "b", label = "ZZ Lite"))))
    }

    @Test
    fun twoPlacesThatReadTheSameAreSavedTwice() {
        val one = ValueLinks.setPlace(android, "storageBucket")
        val other = ValueLinks.setPlace(android.copy(id = "b"), "storageBucket")
        val lite = ValueLinks.setPlace(android.copy(id = "c", label = "ZZ Lite"), "storageBucket")
        assertEquals(setOf("zz-fire · Firebase · Android app"), ValueLinks.repeated(listOf(one, other, lite)))
    }
}
