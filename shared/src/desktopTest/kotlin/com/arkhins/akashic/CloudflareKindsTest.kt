package com.arkhins.akashic

import com.arkhins.akashic.dev.dotenv
import com.arkhins.akashic.dev.known
import com.arkhins.akashic.dev.knownApi
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.sync.CloudflareTokens
import com.arkhins.akashic.sync.TokenName
import com.arkhins.akashic.vault.ApiKeyItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The several credentials Cloudflare hands out, and what it says about a token, with ZZ values only. */
class CloudflareKindsTest {
    private fun cf(key: String, sort: String = "", keyId: String = "", secret: String = "", endpoint: String = "") =
        ApiKeyItem(name = "ZZ", service = "Cloudflare", key = key, keyId = keyId, secret = secret, endpoint = endpoint, kind = "token", sort = sort, envName = "")

    @Test fun theStartTellsTheKindUnlessOneWasPicked() {
        assertEquals("User token", cf("cfut_zz00000000").typeTag)
        assertEquals("Account token", cf("cfat_zz00000000").typeTag)
        assertEquals("Global API key", cf("cfk_zz00000000").typeTag)
        assertEquals("Origin CA key", cf("v1.0-zz00000000").typeTag)
        // R2 keys come from a person's token or an account's: what was picked wins over how the value starts.
        assertEquals("R2 keys", cf("zz-r2-token-0000", "r2").typeTag)
        // And the row says which of the two it came from.
        assertEquals("R2 keys · User token", cf("cfut_zz00000000", "r2").typeTag)
        assertEquals("R2 keys · Account token", cf("cfat_zz00000000", "r2").typeTag)
        assertNull(cf("zz-older-token").known()?.sort)
        assertEquals("Permissions", cf("zz-older-token").known()?.scopeLabel)
    }

    @Test fun onlyTokensAreAskedAboutAndOnlySomeEnd() {
        val sorts = knownApi("Cloudflare", true)!!.sorts.associateBy { it.id }
        assertEquals(setOf("user", "account", "r2"), sorts.values.filter { it.asks }.map { it.id }.toSet())
        assertTrue(sorts.getValue("r2").pair && sorts.getValue("access").pair && sorts.getValue("turnstile").pair && !sorts.getValue("user").pair)
        assertTrue(listOf("global", "origin", "tunnel").none { sorts.getValue(it).expires })
        // No two kinds share an id, and each has a name and a line of its own.
        assertEquals(sorts.size, knownApi("Cloudflare", true)!!.sorts.size)
        assertTrue(sorts.values.all { it.label.isNotBlank() && it.what.isNotBlank() && it.keyLabel.isNotBlank() })
    }

    @Test fun r2KeysCopyAsTheFourValuesTheyComeAs() {
        val k = cf("cfut_zz0000", "r2", keyId = "0123456789abcdef0123456789abcdef", secret = "zzsecret", endpoint = "https://00000000000000000000000000000zzz.r2.cloudflarestorage.com")
            .copy(envName = "CLOUDFLARE_API_TOKEN")
        assertEquals(
            listOf(
                "CLOUDFLARE_API_TOKEN=cfut_zz0000", "R2_ACCESS_KEY_ID=0123456789abcdef0123456789abcdef", "R2_SECRET_ACCESS_KEY=zzsecret",
                "R2_ENDPOINT=https://00000000000000000000000000000zzz.r2.cloudflarestorage.com",
            ),
            k.dotenv().lines(),
        )
        assertEquals(listOf("CLOUDFLARE_API_KEY=cfk_zz0000", "CLOUDFLARE_EMAIL=zz@zz.test"), cf("cfk_zz0000", keyId = "zz@zz.test").copy(envName = "CLOUDFLARE_API_KEY").dotenv().lines())
    }

    @Test fun theAccountComesFromTheEndpointOrTheAccountId() {
        val account = "0123456789abcdef0123456789abcdef"
        assertEquals(account, CloudflareTokens.accountOf("", "https://$account.r2.cloudflarestorage.com"))
        assertEquals(account, CloudflareTokens.accountOf("", "https://$account.eu.r2.cloudflarestorage.com/zz-bucket"))
        assertEquals(account, CloudflareTokens.accountOf(account.uppercase(), "").lowercase())
        assertEquals("", CloudflareTokens.accountOf("zz@zz.test", ""))
        assertEquals("", CloudflareTokens.accountOf("", "https://zz-example.com"))
    }

    @Test fun whatCloudflareSaidIsKeptWithoutTheValue() {
        val t = TokenName(
            "Cloudflare", "tokzz0001", "zz-deploy", created = "2026-12-01T00:00:00Z", used = "2026-12-17T10:00:00Z", expires = "2027-06-01T00:00:00Z",
            note = "active", prefix = "cfut", suffix = "0000", scopes = listOf("Workers R2 Storage Read", "D1 Read"), owner = "",
        )
        val kept = CloudflareTokens.note(t, linkedMapOf("account" to 1, "domain" to 0, "R2 bucket" to 2, "Worker" to 1), "2026-12-18")
        val text = kept.toString()
        // The ID and the dates are kept; how the value starts and ends is not.
        assertTrue("cfut" !in text)
        val said = CloudflareTokens.read(Json.parseToJsonElement(text) as JsonObject)!!
        assertEquals(listOf("tokzz0001", "zz-deploy", "active", "2027-06-01T00:00:00Z", "2026-12-18"), listOf(said.id, said.name, said.status, said.expires, said.checkedAt))
        assertEquals(listOf("Workers R2 Storage Read", "D1 Read"), said.scopes)
        assertEquals("1 account · 2 R2 buckets · 1 Worker", said.reachLine)
        assertTrue(said.active)
        assertNull(CloudflareTokens.read(JsonObject(emptyMap())))
        // The day a token ends, as the Expires field keeps it; none is 0.
        assertEquals(com.arkhins.akashic.vault.Dates.parse("01-06-2027"), CloudflareTokens.endOf("2027-06-01T00:00:00Z"))
        assertEquals(0L, CloudflareTokens.endOf(""))
    }

    @Test fun storageIsKeptByWhereItIsNotWhatItHolds() {
        val account = "0123456789abcdef0123456789abcdef"
        val bucket = com.arkhins.akashic.ui.screens.CfStore("r2", account, "zz-files")
        assertEquals("r2:$account/zz-files", bucket.remote)
        assertEquals("R2 bucket", bucket.word)
        assertEquals(
            listOf("R2_BUCKET" to "zz-files", "R2_ACCOUNT_ID" to account, "R2_ENDPOINT" to "https://$account.r2.cloudflarestorage.com"),
            bucket.entries("zz-files").map { it.key to it.value },
        )
        assertTrue(bucket.entries("zz-files").none { it.secret })
        val db = com.arkhins.akashic.ui.screens.CfStore.parse("d1:$account/d1zz-0001")!!
        assertEquals(listOf("d1", account, "d1zz-0001", "D1 database"), listOf(db.kind, db.accountId, db.id, db.word))
        assertEquals(listOf("D1_DATABASE_NAME" to "zz-db", "D1_DATABASE_ID" to "d1zz-0001", "CLOUDFLARE_ACCOUNT_ID" to account), db.entries("zz-db").map { it.key to it.value })
        assertEquals("KV namespace", com.arkhins.akashic.ui.screens.CfStore.parse("kv:$account/kvzz0001")!!.word)
        // A Pages project or a Worker is not storage, and the other way round.
        assertNull(com.arkhins.akashic.ui.screens.CfStore.parse("pages:$account/zz-site"))
        assertNull(com.arkhins.akashic.ui.screens.CfStore.parse("r2:/zz-files"))
        assertNull(com.arkhins.akashic.ui.screens.CfRemote.parse(bucket.remote))
    }

    @Test fun aListedTokenIsKnownByItsStartAndEnd() {
        val t = TokenName("Cloudflare", "tokzz0001", "zz-deploy", prefix = "cfut", suffix = "0000")
        assertTrue(t.fits("cfut_zzzz0000") && t.fits("  cfut_zzzz0000 "))
        assertTrue(!t.fits("cfat_zzzz0000") && !t.fits("cfut_zzzz0001") && !t.fits("cfut0000") && !t.fits(""))
        // Older tokens carry neither, so nothing is guessed.
        assertTrue(!TokenName("Cloudflare", "tokzz0002", "zz-old").fits("cfut_zzzz0000"))
    }
}
