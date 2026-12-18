package com.arkhins.akashic

import com.arkhins.akashic.sync.CloudflareClient
import com.arkhins.akashic.sync.CloudflareException
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.cfPart
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cloudflare as the app reads it, from a fake with ZZ data only. */
class CloudflareTest {
    class FakeCloudflare : Http {
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = HttpResponse(404, "{}")
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            val token = headers["Authorization"]?.removePrefix("Bearer ")
            if (token != TOKEN && token != NARROW && token != ACCT) return HttpResponse(401, """{"success":false,"errors":[{"code":1000,"message":"Invalid API Token"}]}""")
            val path = url.removePrefix(CloudflareClient.API).substringBefore('?')
            fun ok(result: String, pages: Int = 1) = HttpResponse(200, """{"success":true,"errors":[],"result":$result,"result_info":{"page":1,"per_page":50,"total_pages":$pages,"count":1,"total_count":1}}""")
            val invalid = HttpResponse(401, """{"success":false,"errors":[{"code":1000,"message":"Invalid API Token"}]}""")
            val refused = HttpResponse(403, """{"success":false,"errors":[{"message":"Forbidden"}]}""")
            fun full(id: String, name: String, start: String) = """{"id":"$id","name":"$name","status":"active","issued_on":"2026-12-01T00:00:00Z","last_used_on":"2026-12-17T10:00:00Z",
                "expires_on":"2027-06-01T00:00:00Z","token_prefix":"$start","token_suffix":"0000","policies":[
                {"effect":"allow","permission_groups":[{"id":"p1","name":"Workers R2 Storage Read"},{"id":"p2","name":"D1 Read"}]},
                {"effect":"deny","permission_groups":[{"id":"p3","name":"Zone Write"}]}]}"""
            return when {
                // A token asks about itself the way it was made: a person's under /user, an account's under its account.
                path == "/user/tokens/verify" -> if (token == ACCT) invalid else ok("""{"id":"${if (token == NARROW) "tokzz0002" else "tokzz0001"}","status":"active","expires_on":"2027-06-01T00:00:00Z"}""")
                path == "/accounts/acc_zz/tokens/verify" -> if (token == ACCT) ok("""{"id":"tokzz0009","status":"active"}""") else invalid
                path == "/user/tokens/tokzz0001" -> if (token == TOKEN) ok(full("tokzz0001", "zz-deploy", "cfut")) else refused
                path == "/user/tokens/tokzz0002" -> if (token == TOKEN) ok(full("tokzz0002", "zz-narrow", "cfut")) else refused
                path == "/accounts/acc_zz/tokens/tokzz0009" -> if (token == ACCT) ok(full("tokzz0009", "zz-account-deploy", "cfat")) else refused
                path == "/accounts/acc_zz/tokens" -> if (token == NARROW) refused else ok("[" + full("tokzz0009", "zz-account-deploy", "cfat") + "]")
                // This list says how many tokens there are, never how many pages.
                path == "/user/tokens" -> if (token != TOKEN) refused else {
                    val second = "page=2" in url
                    val items = if (second) listOf(full("tokzz0051", "zz-last", "cfut")) else (1..50).map { """{"id":"tokzz${it.toString().padStart(4, '0')}","name":"zz-$it","status":"${if (it == 3) "expired" else "active"}"}""" }
                    HttpResponse(200, """{"success":true,"errors":[],"result":[${items.joinToString(",")}],"result_info":{"page":${if (second) 2 else 1},"per_page":50,"count":${items.size},"total_count":51}}""")
                }
                path == "/user" -> if (token == NARROW) HttpResponse(403, """{"success":false,"errors":[{"message":"Forbidden"}]}""") else ok("""{"email":"zz@zz.test","first_name":"Zed","last_name":"Zulu"}""")
                path == "/accounts" -> ok("""[{"id":"acc_zz","name":"ZZ Account"}]""")
                path == "/zones" -> ok("""[{"id":"zone_zz","name":"zz-example.com","status":"active","account":{"id":"acc_zz"},"plan":{"name":"Free Website"}}]""")
                path == "/zones/zone_zz/dns_records" -> ok("""[
                    {"type":"CNAME","name":"www.zz-example.com","content":"zz-example.com","proxied":true,"ttl":1},
                    {"type":"A","name":"zz-example.com","content":"192.0.2.10","proxied":true,"ttl":1},
                    {"type":"TXT","name":"zz-example.com","content":"zz-verification=abc","proxied":false,"ttl":3600},
                    {"type":"MX","name":"zz-example.com","content":"mx.zz-mail.test","proxied":false,"ttl":3600}]""")
                path == "/accounts/acc_zz/pages/projects" -> if (token == NARROW) HttpResponse(403, """{"success":false,"errors":[{"message":"Forbidden"}]}""") else ok("""[
                    {"name":"zz-site","subdomain":"zz-site.pages.dev","production_branch":"main","domains":["zz-site.pages.dev","zz-example.com"],
                     "deployment_configs":{
                        "production":{"env_vars":{"ZZ_API_URL":{"type":"plain_text","value":"https://api.zz-example.com"},"ZZ_STRIPE_KEY":{"type":"secret_text"},"ZZ_MODE":{"type":"plain_text","value":"live"}}},
                        "preview":{"env_vars":{"ZZ_API_URL":{"type":"plain_text","value":"https://staging.zz-example.com"}}}}}]""")
                path == "/accounts/acc_zz/workers/scripts" -> ok("""[{"id":"zz-worker","modified_on":"2026-12-10T09:00:00.000Z"}]""")
                path == "/accounts/acc_zz/workers/scripts/zz-worker/settings" -> ok("""{"bindings":[
                    {"type":"plain_text","name":"ZZ_REGION","text":"apac"},
                    {"type":"secret_text","name":"ZZ_WEBHOOK_SECRET"},
                    {"type":"kv_namespace","name":"ZZ_CACHE","namespace_id":"kvzz0001"},
                    {"type":"d1","name":"ZZ_DB","id":"d1zz-0001"},
                    {"type":"r2_bucket","name":"ZZ_FILES","bucket_name":"zz-files"}]}""")
                path == "/accounts/acc_zz/r2/buckets" -> HttpResponse(200, """{"success":true,"errors":[],"result":{"buckets":[{"name":"zz-files","creation_date":"2026-11-01T00:00:00Z"}]}}""")
                path == "/accounts/acc_zz/r2/buckets/zz-files/objects" -> HttpResponse(200, if ("prefix=img%2F" in url)
                    """{"success":true,"errors":[],"result":[{"key":"img/zz-logo.png","size":2048,"last_modified":"2026-12-01T00:00:00Z","http_metadata":{"contentType":"image/png"}}],"result_info":{"delimited":[],"is_truncated":false}}"""
                    else """{"success":true,"errors":[],"result":[{"key":"zz-readme.md","size":"640","last_modified":"2026-12-02T00:00:00Z","http_metadata":{"contentType":"text/markdown"}}],"result_info":{"delimited":["img/"],"is_truncated":false}}""")
                path == "/accounts/acc_zz/d1/database/d1zz-0001-0000-0000-000000000000/raw" && method == "POST" -> when {
                    token == NARROW -> HttpResponse(403, """{"success":false,"errors":[{"message":"Forbidden"}]}""")
                    "sqlite_master" in body.orEmpty() -> ok("""[{"results":{"columns":["name","type"],"rows":[["zz_users","table"],["zz_view","view"]]},"success":true}]""")
                    "union all" in body.orEmpty() -> ok("""[{"results":{"columns":["a","b"],"rows":[["zz_users",2]]},"success":true}]""")
                    "pragma_table_info" in body.orEmpty() -> ok("""[{"results":{"columns":["name","type","notnull","pk"],"rows":[["id","INTEGER",1,1],["email","TEXT",0,0],["paid","BOOLEAN",0,0],["avatar","BLOB",0,0]]},"success":true}]""")
                    "count(*)" in body.orEmpty() -> ok("""[{"results":{"columns":["count(*)"],"rows":[[2]]},"success":true}]""")
                    else -> ok("""[{"results":{"columns":["id","email","paid","avatar"],"rows":[[1,"zz@zz.test",1,512],[2,null,0,null]]},"success":true}]""")
                }
                path == "/accounts/acc_zz/storage/kv/namespaces" -> ok("""[{"id":"kvzz0001","title":"ZZ_CACHE"}]""")
                path == "/accounts/acc_zz/storage/kv/namespaces/kvzz0001/keys" -> ok("""[{"name":"zz:greeting"},{"name":"zz:session","expiration":1893456000}]""")
                path == "/accounts/acc_zz/storage/kv/namespaces/kvzz0001/values/zz%3Agreeting" -> HttpResponse(200, "hello from zz")
                path == "/accounts/acc_zz/d1/database" -> ok("""[{"uuid":"d1zz-0001-0000-0000-000000000000","name":"zz-db","created_at":"2026-10-01T00:00:00Z"}]""")
                else -> HttpResponse(404, """{"success":false,"errors":[{"message":"Not found"}]}""")
            }
        }
    }

    companion object {
        const val TOKEN = "cfut_zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz0000"
        const val NARROW = "cfut_zznarrowzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz0000"
        const val ACCT = "cfat_zzaccountzzzzzzzzzzzzzzzzzzzzzzzzzzzzz0000"
    }

    private val c = CloudflareClient(FakeCloudflare())

    @Test fun readsAccountsZonesAndDns() = runBlocking {
        assertEquals("ZZ Account", c.accounts(TOKEN).single().name)
        val zone = c.zones(TOKEN).single()
        assertEquals("zz-example.com", zone.name)
        val dns = c.dns(TOKEN, zone.id)
        // The bare domain first, then by name.
        assertEquals("zz-example.com", dns.first().name)
        assertEquals(2, dns.count { it.proxied })
    }

    @Test fun pagesValuesKeepSecretsHidden() = runBlocking {
        val p = c.pagesProjects(TOKEN, "acc_zz").single()
        assertEquals(listOf("ZZ_API_URL", "ZZ_MODE", "ZZ_STRIPE_KEY"), p.production.map { it.name })
        val secret = p.production.first { it.name == "ZZ_STRIPE_KEY" }
        assertTrue(secret.secret); assertNull(secret.value)
        assertEquals("https://staging.zz-example.com", p.preview.single().value)
    }

    @Test fun workerBindingsSplitIntoValuesAndTheRest() = runBlocking {
        val s = c.workerSettings(TOKEN, "acc_zz", "zz-worker")
        assertEquals(listOf("ZZ_REGION", "ZZ_WEBHOOK_SECRET"), s.vars.map { it.name })
        assertEquals("zz-files", s.other.first { it.name == "ZZ_FILES" }.target)
        assertEquals("kvzz0001", s.other.first { it.name == "ZZ_CACHE" }.target)
        assertEquals("zz-files", c.buckets(TOKEN, "acc_zz").single().name)
        assertEquals("zz-db", c.d1(TOKEN, "acc_zz").single().name)
    }

    @Test fun theNameIsThePersonsNotTheEmail() = runBlocking {
        assertEquals("Zed Zulu", c.me(TOKEN))
        assertEquals("zz", com.arkhins.akashic.sync.cfAccountName("zz's Account"))
        assertEquals("zz@zz.test", com.arkhins.akashic.sync.personName(null, " ", "zz@zz.test"))
        assertEquals("Zed", com.arkhins.akashic.sync.personName("Zed", null, "zz@zz.test"))
    }

    @Test fun storageIsReadLikeADatabase() = runBlocking {
        val top = c.objects(TOKEN, "acc_zz", "zz-files", "")
        assertEquals(listOf("img/"), top.folders)
        assertEquals(640L, top.files.single().bytes)
        assertEquals("img/zz-logo.png", c.objects(TOKEN, "acc_zz", "zz-files", "img/").files.single().key)
        val db = "d1zz-0001-0000-0000-000000000000"
        val tables = c.d1Query(TOKEN, "acc_zz", db, "select name, type from sqlite_master")
        assertEquals(listOf("zz_users", "zz_view"), tables.rows.map { it[0] })
        val rows = c.d1Query(TOKEN, "acc_zz", db, "select * from \"zz_users\" limit 26")
        assertEquals(listOf("id", "email", "paid", "avatar"), rows.columns)
        assertNull(rows.rows[1][1])
        assertEquals("1", rows.rows[0][0])
        assertEquals(403, assertFailsWith<CloudflareException> { c.d1Query(NARROW, "acc_zz", db, "select name from sqlite_master") }.status)
        assertEquals("ZZ_CACHE", c.kvNamespaces(TOKEN, "acc_zz").single().title)
        val (keys, more) = c.kvKeys(TOKEN, "acc_zz", "kvzz0001")
        assertEquals(2, keys.size); assertTrue(!more)
        assertEquals(1893456000L, keys.first { it.name == "zz:session" }.expires)
        assertEquals("hello from zz", c.kvValue(TOKEN, "acc_zz", "kvzz0001", "zz:greeting"))
    }

    @Test fun aTokenSaysWhatItIs() = runBlocking {
        val mine = c.look(TOKEN)
        assertEquals(listOf("tokzz0001", "zz-deploy", "active", "2027-06-01T00:00:00Z", ""), listOf(mine.id, mine.name, mine.note, mine.expires, mine.owner))
        // Only what it is allowed, never what it is denied.
        assertEquals(listOf("Workers R2 Storage Read", "D1 Read"), mine.scopes)
        assertTrue(mine.fits(TOKEN) && !mine.fits(ACCT) && !mine.fits("cfut_zz1111"))

        // A token that may not read tokens still says its ID and end; another of the same person's fills in the name.
        val alone = c.look(NARROW)
        assertEquals(listOf("tokzz0002", "", "2027-06-01T00:00:00Z"), listOf(alone.id, alone.name, alone.expires))
        assertEquals("zz-narrow", c.look(NARROW, helper = TOKEN).name)

        // An account's token is asked through its account, found from the one account it reaches.
        val theirs = c.look(ACCT)
        assertEquals(listOf("tokzz0009", "zz-account-deploy", "acc_zz"), listOf(theirs.id, theirs.name, theirs.owner))
        assertTrue(theirs.fits(ACCT) && !theirs.fits(TOKEN))

        assertEquals(401, assertFailsWith<CloudflareException> { c.look("cfut_wrong") }.status)
    }

    @Test fun everyTokenIsListedPastTheFirstPage() = runBlocking {
        val all = c.tokens(TOKEN)
        assertEquals(51, all.size)
        assertEquals("expired", all[2].note)
        assertEquals("zz-last", all.last().name)
        assertEquals(403, assertFailsWith<CloudflareException> { c.tokens(NARROW) }.status)
        assertEquals("acc_zz", c.accountTokens(TOKEN, "acc_zz").single().owner)
        assertNull(cfPart { c.accountTokens(NARROW, "acc_zz") })
    }

    @Test fun reachCountsWhatATokenCanRead() = runBlocking {
        val wide = c.reach(TOKEN)
        assertEquals(listOf(1, 1, 1, 1, 1, 1), listOf("account", "domain", "Worker", "R2 bucket", "D1 database", "KV namespace").map { wide[it] })
        assertTrue((wide["Pages project"] ?: 0) >= 1)
        // A part it may not read is left out, not counted as none.
        assertTrue("Pages project" !in c.reach(NARROW))
    }

    @Test fun aRefusedPartIsNullAndABadTokenFails() = runBlocking {
        assertNull(cfPart { c.pagesProjects(NARROW, "acc_zz") })
        assertEquals("", c.me(NARROW))
        val e = assertFailsWith<CloudflareException> { c.accounts("cfut_wrong") }
        assertEquals(401, e.status)
    }
}
