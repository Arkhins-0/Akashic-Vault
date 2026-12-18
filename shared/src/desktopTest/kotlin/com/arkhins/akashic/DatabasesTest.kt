package com.arkhins.akashic

import com.arkhins.akashic.dev.CellKind
import com.arkhins.akashic.dev.DbBrowse
import com.arkhins.akashic.dev.DbColumn
import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.DbUses
import com.arkhins.akashic.dev.JwtClaims
import com.arkhins.akashic.dev.PgUrl
import com.arkhins.akashic.dev.SyncState
import com.arkhins.akashic.dev.UseState
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.sync.DbException
import com.arkhins.akashic.sync.DbLive
import com.arkhins.akashic.sync.DbSource
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.HttpResponse
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.NeonAccount
import com.arkhins.akashic.sync.NeonClient
import com.arkhins.akashic.sync.NeonException
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.sync.SupabaseAccount
import com.arkhins.akashic.sync.SupabaseClient
import com.arkhins.akashic.sync.SupabaseHealth
import com.arkhins.akashic.sync.SupabaseKey
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Reading Neon and Supabase, and telling which values in the vault point at them and which are out of date. */
class DatabasesTest {
    private class Store : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    companion object {
        const val NEON_KEY = "napi_zzzzzzzzzzzzzzzzzzzzzzzz"
        const val SUPA_TOKEN = "sbp_zzzzzzzzzzzzzzzzzzzzzzzz"
        /** A token that may list keys but not reveal them. */
        const val SUPA_SCOPED = "sbp_fczzzzzzzzzzzzzzzzzzzzzz"
        const val REF = "zzabcdefghijklmnopqr"
        const val HOST = "ep-zz-main-111111.us-east-2.aws.neon.tech"
        const val POOLED = "postgresql://neondb_owner:zzNEW%40pass@ep-zz-main-111111-pooler.us-east-2.aws.neon.tech/neondb?sslmode=require&channel_binding=require"
        const val DIRECT = "postgresql://neondb_owner:zzNEW%40pass@$HOST/neondb?sslmode=require&channel_binding=require"

        fun jwt(role: String, sig: String, ref: String = REF): String {
            fun b(s: String) = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray())
            return b("""{"alg":"HS256","typ":"JWT"}""") + "." + b("""{"iss":"supabase","ref":"$ref","role":"$role","iat":1700000000}""") + "." + sig
        }
        val ANON = jwt("anon", "zzsigAnonNow0001")
        val SERVICE = jwt("service_role", "zzsigServiceNow0001")
    }

    /** A pretend console.neon.tech and api.supabase.com. */
    class FakeDb : Http {
        val calls = mutableListOf<String>()
        /** The headers of the last query sent to a database. */
        var asked: Map<String, String> = emptyMap()
        /** A Neon that answers with the pooled string whichever one is asked for. */
        var alwaysPooled = false
        override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>) = request("POST", url, body, headers, contentType)
        override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
            calls += "$method $url"
            val auth = headers["Authorization"].orEmpty().removePrefix("Bearer ")
            if (method == "POST" && url == "https://api.us-east-2.aws.neon.tech/sql") { asked = headers; return neonSql(body.orEmpty(), headers) }
            if (method == "POST" && url == SupabaseClient.API + "/v1/projects/$REF/database/query/read-only") { asked = headers; return supabaseSql(body.orEmpty(), auth) }
            if (method != "GET") return HttpResponse(405, "{}")
            return if (url.startsWith(NeonClient.API)) neon(url.removePrefix(NeonClient.API), auth) else supabase(url.removePrefix(SupabaseClient.API), auth)
        }

        private fun neon(path: String, key: String): HttpResponse {
            if (key != NEON_KEY) return HttpResponse(401, """{"request_id":"r1","code":"","message":"supplied credentials do not pass authentication"}""")
            val p = path.substringBefore('?')
            return when {
                p == "/users/me/organizations" -> HttpResponse(200, """{"organizations":[{"id":"org-zz","name":"ZZ Org","handle":"zz-org","plan":"free"}]}""")
                p == "/users/me" -> HttpResponse(200, """{"id":"u1","email":"zz@example.com","name":"ZZ","last_name":"Tester"}""")
                p == "/projects" -> if ("org_id=org-zz" !in path) HttpResponse(400, """{"code":"","message":"org_id is required"}""") else HttpResponse(200, """{"projects":[
                    {"id":"zz-wind-123456","name":"zz-db","region_id":"aws-us-east-2","pg_version":17,"store_passwords":true,"org_id":"org-zz"},
                    {"id":"zz-lake-654321","name":"zz-analytics","region_id":"aws-eu-central-1","pg_version":16,"store_passwords":true,"org_id":"org-zz"}],"pagination":{"cursor":"zz-lake-654321"}}""")
                p == "/projects/zz-wind-123456/branches" -> HttpResponse(200, """{"branches":[
                    {"id":"br-zz-prev","name":"zz-preview","current_state":"ready","default":false,"protected":false},
                    {"id":"br-zz-main","name":"main","current_state":"ready","default":true,"protected":true,"logical_size":34600000}],"pagination":{"sort_by":"updated_at"}}""")
                p == "/projects/zz-wind-123456/endpoints" -> HttpResponse(200, """{"endpoints":[
                    {"id":"ep-zz-main-111111","host":"$HOST","branch_id":"br-zz-main","type":"read_write","current_state":"idle"},
                    {"id":"ep-zz-prev-222222","host":"ep-zz-prev-222222.us-east-2.aws.neon.tech","branch_id":"br-zz-prev","type":"read_write","current_state":"idle"}]}""")
                p.endsWith("/branches/br-zz-main/databases") -> HttpResponse(200, """{"databases":[{"id":1,"branch_id":"br-zz-main","name":"neondb","owner_name":"neondb_owner"}]}""")
                p.endsWith("/branches/br-zz-main/roles") -> HttpResponse(200, """{"roles":[{"branch_id":"br-zz-main","name":"neon_superuser","protected":true},{"branch_id":"br-zz-main","name":"neondb_owner","protected":false}]}""")
                p == "/projects/zz-wind-123456/connection_uri" -> HttpResponse(200, """{"uri":"${if ("pooled=true" in path || alwaysPooled) POOLED else DIRECT}"}""")
                else -> HttpResponse(404, """{"code":"","message":"not found"}""")
            }
        }

        private fun supabase(path: String, token: String): HttpResponse {
            if (token != SUPA_TOKEN && token != SUPA_SCOPED) return HttpResponse(401, """{"message":"Invalid access token"}""")
            val scoped = token == SUPA_SCOPED
            return when {
                path == "/v1/profile" -> if (scoped) HttpResponse(403, """{"message":"Forbidden action"}""") else HttpResponse(200, """{"gotrue_id":"g1","primary_email":"zz@example.com","username":"zz"}""")
                path == "/v1/organizations" -> HttpResponse(200, """[{"slug":"zzorg","name":"ZZ Org","id":"zzorg"}]""")
                path == "/v1/projects" -> HttpResponse(200, """[
                    {"ref":"$REF","name":"zz-base","region":"ap-south-1","status":"ACTIVE_HEALTHY","organization_slug":"zzorg","database":{"host":"db.$REF.supabase.co","postgres_engine":"17"}},
                    {"ref":"zzpausedpausedpaused","name":"zz-old","region":"us-east-1","status":"INACTIVE","organization_slug":"zzorg","database":{"host":"db.zzpausedpausedpaused.supabase.co","postgres_engine":"15"}}]""")
                path == "/v1/projects/$REF/api-keys?reveal=true" -> if (scoped) HttpResponse(403, """{"message":"Forbidden action"}""") else HttpResponse(200, """[
                    {"name":"anon","type":"legacy","api_key":"$ANON"},{"name":"service_role","type":"legacy","api_key":"$SERVICE"},
                    {"name":"default","type":"publishable","api_key":"sb_publishable_zzzzzzzzzzzzzzzzzzzz"},{"name":"default","type":"secret","api_key":"sb_secret_zzzzzzzzzzzzzzzzzzzzzz"}]""")
                path == "/v1/projects/$REF/api-keys" -> HttpResponse(200, """[
                    {"name":"anon","type":"legacy","api_key":"$ANON"},{"name":"service_role","type":"legacy","api_key":null},
                    {"name":"default","type":"secret","api_key":"sb_secret_zzzz····"}]""")
                path == "/v1/projects/$REF/config/database/pooler" -> if (scoped) HttpResponse(403, """{"message":"Forbidden action"}""") else HttpResponse(200,
                    """[{"identifier":"$REF","database_type":"PRIMARY","db_user":"postgres.$REF","db_host":"aws-1-ap-south-1.pooler.supabase.com","db_port":6543,"db_name":"postgres","pool_mode":"transaction"}]""")
                path == "/v1/projects/$REF/secrets" -> if (scoped) HttpResponse(403, """{"message":"Forbidden action"}""") else HttpResponse(200,
                    """[{"name":"ZZ_STRIPE_KEY","value":"digest","updated_at":"2026-12-01T00:00:00Z"},{"name":"ZZ_RESEND_KEY","value":"digest"},{"name":"ZZ_NOT_HELD","value":"digest"}]""")
                path == "/v1/projects/$REF/storage/buckets" -> HttpResponse(200, """[{"id":"zz-avatars","name":"zz-avatars","owner":"","public":true},{"id":"zz-private","name":"zz-private","owner":"","public":false}]""")
                else -> HttpResponse(404, """{"message":"Not found"}""")
            }
        }

        /** What a pretend database answers: the column names and the rows, typed as Postgres would hand them over. */
        private class Answer(val columns: List<String>, val rows: List<List<Any?>>)

        private fun answer(query: String, supabase: Boolean): Answer? = when {
            "from pg_class" in query -> Answer(listOf("s", "t", "r", "b", "k"), listOf(
                listOf("public", "zz_orders", 56210L, 9_400_000L, "r"), listOf("public", "zz_recent", 0L, 0L, "v"), listOf("public", "zz_users", 3L, 16_384L, "r")) +
                if (supabase) listOf(listOf("auth", "users", 3L, 90_000L, "r"), listOf("storage", "buckets", 2L, 24_000L, "r"), listOf("storage", "objects", 3L, 48_000L, "r")) else emptyList())
            "from pg_attribute" in query && "zz_missing" in query -> null
            "from pg_attribute" in query -> Answer(listOf("n", "t", "u", "k"), listOf(
                listOf("id", "uuid", "false", "true"), listOf("email", "text", "false", "false"), listOf("name", "text", "true", "false"),
                listOf("plan", "character varying(20)", "false", "false"), listOf("created_at", "timestamp with time zone", "false", "false"), listOf("meta", "jsonb", "true", "false")) +
                // The orders also hold a yes or no, an amount and a file.
                if ("zz_orders" in query) listOf(listOf("paid", "boolean", "false", "false"), listOf("total", "numeric(10,2)", "false", "false"), listOf("receipt", "bytea", "true", "false")) else emptyList())
            "count(*) from (select 1" in query -> Answer(listOf("c", "b"), listOf(if ("zz_orders" in query) listOf(100_001L, 9_400_000L) else listOf(3L, 16_384L)))
            "from storage.buckets" in query -> Answer(listOf("i", "n", "p", "f", "b"), listOf(listOf("zz-avatars", "zz-avatars", "true", 3L, 344_000L), listOf("zz-private", "zz-private", "false", 0L, 0L)))
            "count(*) as f" in query -> Answer(listOf("f", "b"), listOf(if ("zz-avatars" in query) listOf(3L, 344_000L) else listOf(0L, 0L)))
            "from storage.objects where" in query -> Answer(listOf("n", "b", "t", "u"), if ("zz-avatars" in query) listOf(
                listOf("readme.txt", 4_000L, "text/plain", "2026-11-03"), listOf("zz/one.png", 120_000L, "image/png", "2026-12-01"), listOf("zz/two photo.jpg", 220_000L, "image/jpeg", "2026-12-09")) else emptyList())
            // Asked for by name, a file comes back as its size and never as its bytes.
            "octet_length(\"receipt\") as \"receipt\"" in query -> Answer(listOf("id", "email", "name", "plan", "created_at", "meta", "paid", "total", "receipt"), (1..26).map { i ->
                listOf("00000000-0000-4000-8000-00000000000$i".takeLast(36), "zz$i@example.com", if (i == 2) null else "ZZ Person $i", if (i == 1) "pro" else "free", "2026-12-0${i % 9 + 1} 09:30:00+00",
                    if (i == 1) "{\"zz\": true}" else null, if (i % 3 == 0) "false" else "true", "${i * 12}.50", if (i % 4 == 0) null else i * 48_000L) })
            "select * from" in query -> Answer(listOf("id", "email", "name", "plan", "created_at", "meta"), (1..(if ("zz_orders" in query) 26 else 3)).map { i ->
                listOf("00000000-0000-4000-8000-00000000000$i".takeLast(36), "zz$i@example.com", if (i == 2) null else "ZZ Person $i", if (i == 1) "pro" else "free", "2026-12-0${i % 9 + 1} 09:30:00+00", if (i == 1) "{\"zz\": true}" else null) })
            else -> null
        }

        private fun text(v: Any?) = if (v == null) "null" else "\"" + v.toString().replace("\\", "\\\\").replace("\"", "\\\"") + "\""

        /** Neon over HTTP: one query in a read-only batch, every value back as text. */
        private fun neonSql(body: String, headers: Map<String, String>): HttpResponse {
            if (headers["Neon-Connection-String"] != DIRECT) return HttpResponse(400, """{"message":"password authentication failed for user 'neondb_owner'","code":""}""")
            val query = kotlinx.serialization.json.Json.parseToJsonElement(body).let { it as kotlinx.serialization.json.JsonObject }["queries"]
                .let { (it as kotlinx.serialization.json.JsonArray).single() as kotlinx.serialization.json.JsonObject }["query"].let { (it as kotlinx.serialization.json.JsonPrimitive).content }
            val a = answer(query, false) ?: return HttpResponse(400, """{"message":"relation \"public.zz_missing\" does not exist","code":"42P01","severity":"ERROR"}""")
            return HttpResponse(200, """{"results":[{"fields":[${a.columns.joinToString(",") { """{"name":"$it","dataTypeID":25}""" }}],"command":"SELECT","rowCount":${a.rows.size},"rowAsArray":true,"rows":[${
                a.rows.joinToString(",") { r -> "[" + r.joinToString(",") { text(it) } + "]" }}]}]}""")
        }

        /** Supabase's read-only query: rows as objects, numbers as numbers. */
        private fun supabaseSql(body: String, token: String): HttpResponse {
            if (token != SUPA_TOKEN) return HttpResponse(if (token == SUPA_SCOPED) 403 else 401, """{"message":"Forbidden action"}""")
            val query = (kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject)["query"].let { (it as kotlinx.serialization.json.JsonPrimitive).content }
            val a = answer(query, true) ?: return HttpResponse(400, """{"message":"Failed to run sql query: relation \"public.zz_missing\" does not exist"}""")
            return HttpResponse(201, "[" + a.rows.joinToString(",") { r -> "{" + a.columns.indices.joinToString(",") { i -> "\"${a.columns[i]}\":" + (r[i] as? Long)?.toString().orEmpty().ifEmpty { text(r[i]) } } + "}" } + "]")
        }
    }

    private fun set(id: String, vararg entries: Pair<String, String>, kind: String = "env", projectId: String = "p1") =
        EnvFile(id = id, project = "zz-$id", environment = "prod", kind = kind, projectId = projectId, entries = entries.map { EnvEntry(it.first, it.second) })

    @Test fun takesAConnectionStringApart() {
        val u = PgUrl.parse(POOLED)!!
        assertEquals("neondb_owner", u.user)
        assertEquals("zzNEW@pass", u.password)
        assertEquals("zzNEW%40pass", u.rawPassword)
        assertEquals("neondb", u.database)
        assertEquals("ep-zz-main-111111", u.neonEndpoint)
        assertTrue(u.neonPooled)
        assertTrue("zzNEW" !in u.shown, u.shown)
        assertEquals("5432", PgUrl.parse("postgres://postgres.$REF:pw@aws-1-ap-south-1.pooler.supabase.com:5432/postgres")!!.port)
        assertNull(PgUrl.parse("https://example.com/db"))
        assertNull(PgUrl.parse("postgresql://"))
        // Only the password changes; the options the string was written with stay.
        assertEquals("postgres://neondb_owner:zzNEW%40pass@$HOST/neondb?connect_timeout=10", PgUrl.withPassword("postgres://neondb_owner:zzOLDpass@$HOST/neondb?connect_timeout=10", "zzNEW%40pass"))
    }

    @Test fun readsNeon() = runBlocking {
        val http = FakeDb()
        val c = NeonClient(http)
        assertEquals("ZZ Org", c.orgs(NEON_KEY).single().name)
        val projects = c.projects(NEON_KEY, "org-zz")
        assertEquals(listOf("zz-db", "zz-analytics"), projects.map { it.name })
        assertEquals(17, projects[0].pgVersion)
        // The default branch comes first, whatever order Neon lists them in.
        assertEquals(listOf("main", "zz-preview"), c.branches(NEON_KEY, "zz-wind-123456").map { it.name })
        assertEquals(listOf("neondb"), c.databases(NEON_KEY, "zz-wind-123456", "br-zz-main"))
        assertEquals(POOLED, c.connectionUri(NEON_KEY, "zz-wind-123456", "br-zz-main", "neondb", "neondb_owner", true))
        assertTrue(http.calls.last().contains("database_name=neondb&role_name=neondb_owner&pooled=true"), http.calls.last())
        assertEquals(401, assertFailsWith<NeonException> { c.orgs("napi_wrongwrongwrongwrongwrong") }.status)
        assertEquals("", c.me("napi_wrongwrongwrongwrongwrong"))
    }

    @Test fun keepsThePooledAndTheDirectStringApart() = runBlocking {
        // Asked for the direct string, Neon is told so in as many words.
        val http = FakeDb()
        assertEquals(DIRECT, NeonClient(http).connectionUri(NEON_KEY, "zz-wind-123456", "br-zz-main", "neondb", "neondb_owner", false))
        assertTrue(http.calls.last().endsWith("&pooled=false"), http.calls.last())
        // And if it answers with the pooled one all the same, the direct one is still what comes back.
        val c = NeonClient(FakeDb().also { it.alwaysPooled = true })
        assertEquals(DIRECT, c.connectionUri(NEON_KEY, "zz-wind-123456", "br-zz-main", "neondb", "neondb_owner", false))
        assertEquals(POOLED, c.connectionUri(NEON_KEY, "zz-wind-123456", "br-zz-main", "neondb", "neondb_owner", true))
        assertEquals(POOLED, PgUrl.neon(DIRECT, true))
        assertEquals(POOLED, PgUrl.neon(POOLED, true))
        // Another service's address is left as it is.
        val other = "postgres://postgres.$REF:pw@aws-1-ap-south-1.pooler.supabase.com:6543/postgres"
        assertEquals(other, PgUrl.neon(other, false))
        val e = DbSets.neonEntries(c.connectionUri(NEON_KEY, "zz-wind-123456", "br-zz-main", "neondb", "neondb_owner", true), c.connectionUri(NEON_KEY, "zz-wind-123456", "br-zz-main", "neondb", "neondb_owner", false)).associateBy { it.key }
        assertTrue(PgUrl.parse(e.getValue("DATABASE_URL").value)!!.neonPooled)
        assertTrue(!PgUrl.parse(e.getValue("DATABASE_URL_UNPOOLED").value)!!.neonPooled)
        assertEquals(HOST, e.getValue("PGHOST_UNPOOLED").value)
    }

    private fun live(http: FakeDb, supabaseToken: String = SUPA_TOKEN): Pair<DbLive, Vault> = runBlocking {
        val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
        val neon = NeonAccount(vault, http).also { it.signIn(NEON_KEY) }
        val supabase = SupabaseAccount(vault, http).also { it.signIn(supabaseToken) }
        DbLive(neon, supabase) to vault
    }

    @Test fun looksInsideANeonDatabaseWithoutKeepingAnything() = runBlocking {
        val http = FakeDb()
        val (db, vault) = live(http)
        val source = DbSource.Neon("zz-wind-123456", "br-zz-main", "neondb", "neondb_owner")
        val tables = DbBrowse.tables(db.sql(source, DbBrowse.TABLES))
        assertEquals(listOf("zz_orders", "zz_recent", "zz_users"), tables.map { it.name })
        assertTrue(tables[1].view && !tables[0].view)
        assertEquals(56210L, tables[0].rows)
        // The query went to Neon's own address with the direct string, in a transaction that can only read.
        assertEquals("POST https://api.us-east-2.aws.neon.tech/sql", http.calls.last())
        assertEquals(DIRECT, http.asked["Neon-Connection-String"])
        assertEquals("true", http.asked["Neon-Batch-Read-Only"])
        assertTrue("Authorization" !in http.asked)

        val columns = DbBrowse.columns(db.sql(source, DbBrowse.columnsSql("public", "zz_users")))
        assertEquals(listOf("id", "email", "name", "plan", "created_at", "meta"), columns.map { it.name })
        assertTrue(columns[0].key && !columns[1].key && columns[2].nullable && !columns[1].nullable)
        val rows = db.sql(source, DbBrowse.rowsSql("public", "zz_users"))
        assertEquals(3, rows.rows.size)
        assertEquals("zz1@example.com", rows.rows[0][1])
        assertNull(rows.rows[1][2])
        assertEquals("{\"zz\": true}", rows.rows[0][5])
        // A row goes by its name when it has one, by the next best thing when it doesn't, and by its key when nothing names it.
        assertEquals("ZZ Person 1", DbBrowse.title(columns, rows.columns, rows.rows[0]))
        assertEquals("zz2@example.com", DbBrowse.title(columns, rows.columns, rows.rows[1]))
        assertEquals(0, DbBrowse.lead(columns, listOf("id", "plan"), listOf("zz-id", "pro")))
        // One more than is shown says there are more; the count stops at its cap.
        assertEquals(DbBrowse.PREVIEW + 1, db.sql(source, DbBrowse.rowsSql("public", "zz_orders")).rows.size)
        assertEquals("100001", db.sql(source, DbBrowse.countSql("public", "zz_orders")).rows[0][0])
        // The connection string was read once for all of that, and what the database says comes back in plain words.
        assertEquals(1, http.calls.count { "connection_uri" in it })
        val e = assertFailsWith<DbException> { db.sql(source, DbBrowse.columnsSql("public", "zz_missing")) }
        assertTrue("does not exist" in e.message.orEmpty(), e.message)
        // Nothing of it is in the vault.
        assertTrue(vault.envFiles.value.isEmpty())
        // A string that isn't Neon's never leaves the device.
        val before = http.calls.size
        assertFailsWith<NeonException> { NeonClient(http).sql("postgresql://u:p@db.example.com/x", "select 1") }
        assertFailsWith<NeonException> { NeonClient(http).sql("postgresql://u:p@ep-zz-1.neon.tech.example.com/x", "select 1") }
        assertEquals(before, http.calls.size)
    }

    @Test fun looksInsideASupabaseProject() = runBlocking {
        val http = FakeDb()
        val (db, _) = live(http)
        val source = DbSource.Supabase(REF)
        val tables = DbBrowse.tables(db.sql(source, DbBrowse.TABLES))
        assertEquals(setOf("public", "auth", "storage"), tables.map { it.schema }.toSet())
        assertTrue(tables.filter { it.schema in DbBrowse.SUPABASE_OWN }.map { it.name }.containsAll(listOf("users", "buckets", "objects")))
        assertEquals("POST ${SupabaseClient.API}/v1/projects/$REF/database/query/read-only", http.calls.last())
        // Numbers come back as numbers here, and read the same.
        assertEquals(16_384L, tables.first { it.name == "zz_users" }.bytes)
        val rows = db.sql(source, DbBrowse.rowsSql("public", "zz_users"))
        assertEquals(listOf("id", "email", "name", "plan", "created_at", "meta"), rows.columns)
        assertNull(rows.rows[1][2])

        val buckets = db.buckets(REF)
        assertEquals(listOf("zz-avatars" to 3L, "zz-private" to 0L), buckets.map { it.name to it.files })
        assertTrue(buckets[0].public && !buckets[1].public)
        val files = DbBrowse.files(db.sql(source, DbBrowse.filesSql("zz-avatars")))
        assertEquals(listOf("readme.txt", "zz/one.png", "zz/two photo.jpg"), files.map { it.name })
        assertEquals("image/png", files[1].type)
        assertEquals("120 kB", DbBrowse.size(files[1].bytes))
        assertEquals("1 Dec 2026", DbBrowse.day(files[1].updated))

        // A token that may not read the database is told so, and still sees the buckets by name.
        val (scoped, _) = live(FakeDb(), SUPA_SCOPED)
        val e = assertFailsWith<DbException> { scoped.sql(source, DbBrowse.TABLES) }
        assertTrue(e.refused)
        assertEquals(listOf("zz-avatars" to -1L, "zz-private" to -1L), scoped.buckets(REF).map { it.name to it.files })
    }

    @Test fun saysSizesCountsAndTypesShortly() {
        assertEquals(listOf("640 B", "34 kB", "3.4 MB", "12 MB", "1.2 GB"), listOf(640L, 34_400L, 3_400_000L, 12_400_000L, 1_240_000_000L).map { DbBrowse.size(it) })
        assertEquals(listOf("0", "1,204", "~3.4 million", "~56,210"), listOf(DbBrowse.count(0), DbBrowse.count(1204), DbBrowse.count(3_400_000, exact = false), DbBrowse.count(56_210, exact = false)))
        assertEquals(listOf("3", "1,204", "56k", "3.4M", "100k+"), listOf(DbBrowse.compact(3), DbBrowse.compact(1204), DbBrowse.compact(56_210), DbBrowse.compact(3_400_000), DbBrowse.compact(100_001, 100_000)))
        assertEquals(listOf("timestamptz", "varchar(20)", "float8", "uuid", "int[]"), listOf("timestamp with time zone", "character varying(20)", "double precision", "uuid", "integer[]").map { DbBrowse.type(it) })
        assertEquals("not a date", DbBrowse.day("not a date"))
        // A name can't break out of its quotes.
        assertEquals("\"zz\"\"; drop\"", DbBrowse.ident("zz\"; drop"))
        assertEquals("'o''k'", DbBrowse.literal("o'k"))
        assertTrue("'\"public\".\"zz''t\"'::regclass" in DbBrowse.columnsSql("public", "zz't"))
        assertEquals("null", DbBrowse.short(null))
        assertEquals("a b…", DbBrowse.short("a\nbcd", 3))
    }

    @Test fun showsAValueByWhatItIs() {
        fun cell(type: String, value: String?) = DbBrowse.cell(type, value).let { it.text to it.kind }
        assertEquals("null" to CellKind.NULL, cell("text", null))
        assertEquals("empty" to CellKind.EMPTY, cell("text", ""))
        // Neon says t and f, Supabase true and false.
        assertEquals(listOf(CellKind.YES, CellKind.NO, CellKind.YES, CellKind.NO), listOf("t", "f", "true", "false").map { DbBrowse.cell("boolean", it).kind })
        assertEquals("12.50" to CellKind.NUMBER, cell("numeric(10,2)", "12.50"))
        assertEquals("7" to CellKind.NUMBER, cell("bigint", "7"))
        assertEquals("{1,2}" to CellKind.TEXT, cell("integer[]", "{1,2}"))
        assertEquals("1 Dec 2026, 09:30" to CellKind.TEXT, cell("timestamp with time zone", "2026-12-01 09:30:00.123+00"))
        assertEquals("1 Dec 2026, 09:30" to CellKind.TEXT, cell("timestamp(3) without time zone", "2026-12-01T09:30:00"))
        assertEquals("1 Dec 2026" to CellKind.TEXT, cell("date", "2026-12-01"))
        assertEquals("not a date", DbBrowse.moment("not a date"))
        assertEquals("zzzz…", DbBrowse.cell("text", "zzzzzz", 4).text)
        assertEquals("00000000…", DbBrowse.cell("uuid", "00000000-0000-4000-8000-000000000001").text)
        // A column of bytes is asked for by its size, and shown as one.
        assertEquals("48 kB" to CellKind.BYTES, cell("bytea", "48000"))
        val cols = listOf(DbColumn("id", "uuid", false, true), DbColumn("zz\"file", "bytea", true, false))
        assertEquals("select \"id\", octet_length(\"zz\"\"file\") as \"zz\"\"file\" from \"public\".\"zz_t\" limit 26", DbBrowse.rowsSql("public", "zz_t", cols))
        assertEquals("select * from \"public\".\"zz_t\" limit 26", DbBrowse.rowsSql("public", "zz_t", cols.take(1)))
        assertEquals("select * from \"public\".\"zz_t\" limit 26", DbBrowse.rowsSql("public", "zz_t"))
    }

    @Test fun readsATableWithAFileInItWithoutTheFile() = runBlocking {
        val (db, _) = live(FakeDb())
        for (source in listOf(DbSource.Neon("zz-wind-123456", "br-zz-main", "neondb", "neondb_owner"), DbSource.Supabase(REF))) {
            val columns = DbBrowse.columns(db.sql(source, DbBrowse.columnsSql("public", "zz_orders")))
            assertEquals(listOf("paid", "total", "receipt"), columns.takeLast(3).map { it.name })
            val rows = db.sql(source, DbBrowse.rowsSql("public", "zz_orders", columns))
            assertEquals(columns.map { it.name }, rows.columns)
            val first = rows.rows[0].mapIndexed { i, v -> DbBrowse.cell(columns[i].type, v) }
            assertEquals(listOf(CellKind.YES to "Yes", CellKind.NUMBER to "12.50", CellKind.BYTES to "48 kB"), first.takeLast(3).map { it.kind to it.text })
            assertEquals(CellKind.NULL, DbBrowse.cell(columns[8].type, rows.rows[3][8]).kind)
        }
    }

    @Test fun signsInToNeonAndKeepsTheKeySealed() = runBlocking {
        val store = Store()
        val vault = Vault(store).also { it.create("correct horse battery".toCharArray()) }
        val neon = NeonAccount(vault, FakeDb())
        assertIs<SignInResult.Failed>(neon.signIn("napi_wrongwrongwrongwrongwrong"))
        assertIs<SignInResult.Failed>(neon.signIn("not a key"))
        assertIs<SignInResult.Done>(neon.signIn("  NEON_API_KEY=$NEON_KEY\n"))
        assertEquals(KeyState.SignedIn("ZZ Tester", "org-zz", "ZZ Org"), neon.state.value)
        assertTrue(NEON_KEY !in store.map.getValue(Vault.NEON_FILE))
        // Locked, then read back from the device.
        neon.forget()
        assertEquals(KeyState.SignedOut, neon.state.value)
        neon.load()
        assertEquals(NEON_KEY, neon.token())
        neon.signOut()
        assertNull(store.map[Vault.NEON_FILE])
        assertEquals(KeyState.NotSetUp, NeonAccount(vault, null).state.value)
    }

    @Test fun aNeonBranchBecomesTheNamesAppsRead() {
        val e = DbSets.neonEntries(POOLED, DIRECT).associateBy { it.key }
        assertEquals(listOf("DATABASE_URL", "DATABASE_URL_UNPOOLED", "PGHOST", "PGHOST_UNPOOLED", "PGUSER", "PGDATABASE", "PGPASSWORD"), e.keys.toList())
        assertEquals(POOLED, e.getValue("DATABASE_URL").value)
        assertEquals(HOST, e.getValue("PGHOST_UNPOOLED").value)
        assertEquals("zzNEW@pass", e.getValue("PGPASSWORD").value)
        assertTrue(e.getValue("PGPASSWORD").secret && !e.getValue("PGHOST").secret)
        // No pooler: the one string is the database's.
        assertEquals(listOf("DATABASE_URL", "PGHOST", "PGUSER", "PGDATABASE", "PGPASSWORD"), DbSets.neonEntries(null, DIRECT).map { it.key })
        assertTrue(DbSets.neonEntries(null, null).isEmpty())
    }

    @Test fun findsWhatPointsAtANeonDatabaseAndWhatIsOld() {
        val old = "postgresql://neondb_owner:zzOLDpass@ep-zz-main-111111-pooler.us-east-2.aws.neon.tech/neondb?sslmode=require&pgbouncer=true"
        val sets = listOf(
            set("api", "DATABASE_URL" to old, "ZZ_OTHER" to "zz-value"),
            set("web", "POSTGRES_URL" to DIRECT, kind = "vercel"),
            set("prev", "DATABASE_URL" to "postgresql://neondb_owner:zzprev@ep-zz-prev-222222.us-east-2.aws.neon.tech/neondb"),
            set("else", "DATABASE_URL" to "postgresql://u:p@ep-zz-nope-999999.us-east-2.aws.neon.tech/db"),
            set("mine", "DATABASE_URL" to POOLED),
        )
        val uses = DbUses.neon(sets, setOf("ep-zz-main-111111", "ep-zz-prev-222222"), listOf(POOLED, DIRECT), skip = setOf("mine"))
        assertEquals(listOf("api" to UseState.OLD, "web" to UseState.CURRENT, "prev" to UseState.UNKNOWN), uses.map { it.set.id to it.state })
        assertEquals("Pooled", uses[0].what)
        // The fix takes the new password and keeps the string's own options.
        assertEquals("postgresql://neondb_owner:zzNEW%40pass@ep-zz-main-111111-pooler.us-east-2.aws.neon.tech/neondb?sslmode=require&pgbouncer=true", uses[0].fix)
        val fixed = DbUses.fixed(sets[0], uses)
        assertEquals(uses[0].fix, fixed.entries.first { it.key == "DATABASE_URL" }.value)
        assertEquals("zz-value", fixed.entries.first { it.key == "ZZ_OTHER" }.value)
        assertTrue(DbUses.neon(listOf(fixed), setOf("ep-zz-main-111111"), listOf(POOLED, DIRECT)).all { it.state == UseState.CURRENT })
        // Everything that uses it is in one project, so a saved copy goes beside it.
        assertEquals("api", DbUses.home(uses)?.id)
        assertNull(DbUses.home(uses + uses[0].copy(set = sets[1].copy(id = "far", projectId = "p2"))))
    }

    @Test fun aSavedCopyIsBroughtUpToDate() {
        val saved = EnvFile(id = "n", project = "zz-db", environment = "main", kind = "other", service = "Neon", remoteId = DbSets.neonId("zz-wind-123456", "br-zz-main"),
            entries = DbSets.neonEntries(POOLED.replace("zzNEW%40pass", "zzOLDpass"), DIRECT.replace("zzNEW%40pass", "zzOLDpass")) + EnvEntry("ZZ_MY_NOTE", "kept"))
        assertTrue(DbSets.isNeon(saved) && !DbSets.isSupabase(saved))
        val live = DbSets.neonEntries(POOLED, DIRECT)
        val rows = DbSets.rows(saved, live)
        assertEquals(setOf("DATABASE_URL", "DATABASE_URL_UNPOOLED", "PGPASSWORD"), rows.filter { it.state == SyncState.CHANGED_THERE }.map { it.key }.toSet())
        assertTrue(rows.none { it.key == "ZZ_MY_NOTE" })
        val now = DbSets.refreshed(saved, live)
        assertTrue(DbSets.rows(now, live).all { it.state == SyncState.SAME })
        assertEquals("kept", now.entries.first { it.key == "ZZ_MY_NOTE" }.value)
        // A value the service keeps back never empties one kept here.
        val kept = DbSets.refreshed(now, live.map { if (it.key == "PGPASSWORD") it.copy(value = "") else it })
        assertEquals("zzNEW@pass", kept.entries.first { it.key == "PGPASSWORD" }.value)
    }

    @Test fun readsSupabase() = runBlocking {
        val c = SupabaseClient(FakeDb())
        val projects = c.projects(SUPA_TOKEN)
        assertEquals(listOf("zz-base", "zz-old"), projects.map { it.name })
        assertEquals("https://$REF.supabase.co", projects[0].url)
        assertEquals(listOf(SupabaseHealth.HEALTHY, SupabaseHealth.PAUSED), projects.map { it.health })
        val keys = c.keys(SUPA_TOKEN, REF)
        assertEquals(listOf("anon", "service_role", "default", "default"), keys.map { it.name })
        assertEquals(listOf(false, true, false, true), keys.map { it.secret })
        assertEquals("aws-1-ap-south-1.pooler.supabase.com", c.pooler(SUPA_TOKEN, REF).single().host)
        assertEquals(listOf("ZZ_NOT_HELD", "ZZ_RESEND_KEY", "ZZ_STRIPE_KEY"), c.secretNames(SUPA_TOKEN, REF))
        // A token limited to names: what Supabase holds back or cuts short comes without a value, and the rest still reads.
        val named = c.keys(SUPA_SCOPED, REF)
        assertEquals(listOf(ANON, null, null), named.map { it.value })
        assertTrue(c.pooler(SUPA_SCOPED, REF).isEmpty() && c.secretNames(SUPA_SCOPED, REF).isEmpty())
        assertEquals("", c.profile(SUPA_SCOPED))
    }

    @Test fun signsInToSupabase() = runBlocking {
        val vault = Vault(Store()).also { it.create("correct horse battery".toCharArray()) }
        val s = SupabaseAccount(vault, FakeDb())
        assertIs<SignInResult.Failed>(s.signIn("sbp_wrongwrongwrongwrongwrong"))
        assertIs<SignInResult.Done>(s.signIn(SUPA_TOKEN))
        assertEquals(KeyState.SignedIn("zz@example.com", "", ""), s.state.value)
        // A scoped token can't say whose it is: the organization names it.
        assertIs<SignInResult.Done>(s.signIn(SUPA_SCOPED))
        assertEquals(KeyState.SignedIn("ZZ Org", "", "", 1), s.state.value)   // a second key is a second account
    }

    @Test fun aSupabaseProjectBecomesItsUsualNames() {
        val keys = listOf(SupabaseKey("anon", "legacy", ANON), SupabaseKey("service_role", "legacy", null), SupabaseKey("zz mobile", "publishable", "sb_publishable_zzzzzzzzzzzzzzzzzzz2"),
            SupabaseKey("default", "publishable", "sb_publishable_zzzzzzzzzzzzzzzzzzzz"), SupabaseKey("default", "secret", "sb_secret_zzzzzzzzzzzzzzzzzzzzzz"))
        val e = DbSets.supabaseEntries(REF, keys)
        assertEquals(setOf("SUPABASE_URL", "SUPABASE_ANON_KEY", "SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_PUBLISHABLE_KEY", "SUPABASE_PUBLISHABLE_KEY_ZZ_MOBILE", "SUPABASE_SECRET_KEY"), e.map { it.key }.toSet())
        assertEquals("sb_publishable_zzzzzzzzzzzzzzzzzzzz", e.first { it.key == "SUPABASE_PUBLISHABLE_KEY" }.value)
        // The hidden key comes as a name to paste into, kept secret.
        assertEquals("" to true, e.first { it.key == "SUPABASE_SERVICE_ROLE_KEY" }.let { it.value to it.secret })
        assertTrue(!e.first { it.key == "SUPABASE_ANON_KEY" }.secret && e.first { it.key == "SUPABASE_SECRET_KEY" }.secret)
    }

    @Test fun findsWhatBelongsToASupabaseProjectAndWhatIsOld() {
        assertEquals(JwtClaims(REF, "anon"), JwtClaims.read(ANON))
        assertNull(JwtClaims.read("zz-not-a-token"))
        val keys = listOf(SupabaseKey("anon", "legacy", ANON), SupabaseKey("service_role", "legacy", SERVICE), SupabaseKey("default", "secret", "sb_secret_zzzzzzzzzzzzzzzzzzzzzz"))
        val oldService = jwt("service_role", "zzsigServiceOld0000")
        val sets = listOf(
            set("web", "NEXT_PUBLIC_SUPABASE_URL" to "https://$REF.supabase.co", "NEXT_PUBLIC_SUPABASE_ANON_KEY" to ANON),
            set("api", "SUPABASE_SERVICE_ROLE_KEY" to oldService, "DATABASE_URL" to "postgresql://postgres.$REF:zzpw@aws-1-ap-south-1.pooler.supabase.com:6543/postgres", "ZZ_KEY" to "sb_secret_zzzzzzzzzzzzzzzzzzzzzz"),
            set("other", "SUPABASE_ANON_KEY" to jwt("anon", "zzsigElse", ref = "zzotherotherotherotx"), "ZZ_PLAIN" to "zz-nothing"),
        )
        val uses = DbUses.supabase(sets, REF, keys)
        assertEquals(listOf("NEXT_PUBLIC_SUPABASE_URL" to UseState.CURRENT, "NEXT_PUBLIC_SUPABASE_ANON_KEY" to UseState.CURRENT, "SUPABASE_SERVICE_ROLE_KEY" to UseState.OLD,
            "DATABASE_URL" to UseState.UNKNOWN, "ZZ_KEY" to UseState.CURRENT), uses.map { it.key to it.state })
        assertEquals(SERVICE, uses[2].fix)
        assertEquals(SERVICE, DbUses.fixed(sets[1], uses).entries.first { it.key == "SUPABASE_SERVICE_ROLE_KEY" }.value)
        // With the keys hidden, an old key can't be told from a current one, so nothing is called old.
        assertTrue(DbUses.supabase(sets, REF, listOf(SupabaseKey("service_role", "legacy", null))).none { it.state == UseState.OLD })
    }
}
