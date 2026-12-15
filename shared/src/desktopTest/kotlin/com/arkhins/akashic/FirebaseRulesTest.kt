package com.arkhins.akashic

import com.arkhins.akashic.sync.rulesOf
import com.arkhins.akashic.ui.screens.rulesDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FirebaseRulesTest {
    private fun releases(text: String): List<JsonObject> =
        Json.parseToJsonElement(text).jsonObject["releases"]!!.jsonArray.map { it.jsonObject }

    @Test fun firestoreAndStorageAreFoundByTheirRules() {
        val r = rulesOf(releases("""
            {"releases": [
              {"name": "projects/zz-app/releases/firebase.storage/zz-app.firebasestorage.app", "updateTime": "2026-11-02T10:00:00Z"},
              {"name": "projects/zz-app/releases/cloud.firestore/zz-logs", "updateTime": "2026-12-01T10:00:00Z"},
              {"name": "projects/zz-app/releases/cloud.firestore", "updateTime": "2026-12-10T08:15:00.123Z"},
              {"name": "projects/zz-app/releases/zz-test-release"}
            ]}
        """))
        assertEquals(listOf("(default)", "zz-logs"), r.firestore.map { it.name })
        assertEquals(listOf("zz-app.firebasestorage.app"), r.storage.map { it.name })
        assertEquals("10 Dec 2026", rulesDate(r.firestore.first().updated))
    }

    @Test fun noRulesMeansNothingFound() {
        val r = rulesOf(emptyList())
        assertEquals(0, r.firestore.size + r.storage.size)
        assertNull(rulesDate(""))
    }
}
