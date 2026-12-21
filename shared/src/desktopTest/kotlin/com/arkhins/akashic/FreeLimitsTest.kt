package com.arkhins.akashic

import com.arkhins.akashic.dev.sameValueKey
import com.arkhins.akashic.sync.NeonProject
import com.arkhins.akashic.sync.S3Place
import com.arkhins.akashic.sync.SupabaseProject
import com.arkhins.akashic.sync.stampMillis
import com.arkhins.akashic.ui.components.chartBytes
import com.arkhins.akashic.ui.components.chartCount
import com.arkhins.akashic.ui.components.chartDay
import com.arkhins.akashic.ui.components.chartDays
import com.arkhins.akashic.ui.screens.FreeLimits
import com.arkhins.akashic.ui.screens.neonFree
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FreeLimitsTest {
    private fun neon(bytes: Long, seconds: Long) = NeonProject("zz-proj", "zz-db", "zz-region", 17, "", true, bytes, seconds)
    private fun supabase(status: String) = SupabaseProject("zzref", "zz-shop", "zz-region", status, "zz-org", "", "")

    @Test fun neonSaysWhatIsNearTheLimit() {
        assertNull(FreeLimits.neon(neon(100_000_000, 3600)))
        assertEquals("Storage 0.9 GB of 1 GB", FreeLimits.neon(neon(900_000_000, 0)))
        assertEquals("Storage 1 GB of 1 GB · Compute 95 of 100 hours", FreeLimits.neon(neon(1_000_000_000, 95L * 3600)))
        assertTrue(FreeLimits.neonOver(neon(1_000_000_000, 0)))
    }

    @Test fun supabaseSaysPausedAndUnhealthy() {
        assertNull(FreeLimits.supabase(supabase("ACTIVE_HEALTHY")))
        assertEquals("zz-shop is paused on Supabase", FreeLimits.supabase(supabase("INACTIVE"))!!.first)
        assertTrue("init failed" in FreeLimits.supabase(supabase("INIT_FAILED"))!!.second)
    }

    @Test fun addressesWithTheSameSettingsInAnotherOrderAreOneValue() {
        val a = "postgresql://zz:zz@ep-zz.zz-example.com/zzdb?sslmode=require&channel_binding=require"
        val b = "postgresql://zz:zz@ep-zz.zz-example.com/zzdb?channel_binding=require&sslmode=require"
        assertEquals(sameValueKey(a), sameValueKey(b))
        assertNotEquals(sameValueKey(a), sameValueKey(a.replace("zz:zz@", "zz:zy@")))
        assertEquals("plain value", sameValueKey("  plain value "))
    }

    @Test fun aDatabaseAddressWithOrWithoutSslSettingsIsOneDatabase() {
        val bare = "postgres://zz:zz@ep-zz.zz-example.com/zzdb"
        val full = "postgresql://zz:zz@ep-zz.zz-example.com/zzdb?sslmode=require&channel_binding=require"
        assertEquals(sameValueKey(bare), sameValueKey(full))
        assertEquals(sameValueKey(bare), sameValueKey("$bare?sslmode=require"))
        // Other settings still count, in any order; another database or host is another value.
        assertEquals(sameValueKey("$bare?application_name=zz&sslmode=require"), sameValueKey("$full&application_name=zz"))
        assertNotEquals(sameValueKey(bare), sameValueKey("$bare?application_name=zz"))
        assertNotEquals(sameValueKey(bare), sameValueKey(bare.replace("/zzdb", "/zzbeta")))
        assertNotEquals(sameValueKey(bare), sameValueKey(bare.replace("ep-zz.", "ep-zz-pooler.")))
        // Only database addresses lose their SSL settings.
        assertNotEquals(sameValueKey("https://zz.example.com/a"), sameValueKey("https://zz.example.com/a?sslmode=require"))
    }

    @Test fun aBucketEndpointIsReadAsItsHost() {
        assertEquals("zz.r2.cloudflarestorage.com", S3Place.host("https://zz.r2.cloudflarestorage.com/"))
        assertEquals("R2 · zz-zips", S3Place("zz.r2.cloudflarestorage.com", "auto", "zz-zips", "k", "s").label)
    }

    @Test fun chartsWriteAmountsShort() {
        assertEquals("120 MB", chartBytes(120_000_000.0))
        assertEquals("1.2 GB", chartBytes(1_234_000_000.0))
        assertEquals("940", chartCount(940.0))
        assertEquals("1.2k", chartCount(1_234.0))
        assertEquals("35k", chartCount(35_200.0))
    }

    @Test fun chartDaysRunFromTheFirstToTheLast() {
        val day = 86_400_000L
        val days = chartDays(20_000 * day + 5_000, 20_002 * day + 9_000)
        assertEquals(listOf(20_000 * day, 20_001 * day, 20_002 * day), days)
        assertEquals("19 Dec", chartDay(20_441 * day))
    }

    @Test fun supabaseTimesAreReadInAnyForm() {
        val at = 1_766_102_400_000L // 19 Dec 2025 00:00 UTC
        assertEquals(at, stampMillis(JsonPrimitive("2025-12-19T00:00:00.000Z")))
        assertEquals(at + 3_600_000, stampMillis(JsonPrimitive("2025-12-19T01:00:00")))
        assertEquals(at, stampMillis(JsonPrimitive(at * 1000)))
        assertEquals(at, stampMillis(JsonPrimitive(at)))
        assertEquals(at, stampMillis(JsonPrimitive(at / 1000)))
        assertNull(stampMillis(JsonPrimitive("soon")))
    }

    @Test fun aNeonPlanIsFreeUnlessItSaysOtherwise() {
        assertTrue(neonFree(null)); assertTrue(neonFree("")); assertTrue(neonFree("free_v3"))
        assertTrue(!neonFree("launch"))
    }
}
