package com.arkhins.akashic.dev

import com.arkhins.akashic.keystore.decodeBase64Loose
import com.arkhins.akashic.sync.SupabaseKey
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A Postgres connection string taken apart. [rawPassword] is the password as written, still percent-encoded. */
data class PgUrl(val user: String, val password: String, val rawPassword: String, val host: String, val port: String, val database: String) {
    /** Safe to show: the password as dots. */
    val shown: String get() = "postgresql://$user:••••@$host" + (if (port.isBlank()) "" else ":$port") + "/$database"

    /** The first part of a Neon host without the pooler mark: the compute endpoint's ID. */
    val neonEndpoint: String get() = host.substringBefore('.').removeSuffix("-pooler")
    val neonPooled: Boolean get() = host.substringBefore('.').endsWith("-pooler")

    companion object {
        private fun split(text: String): Triple<String, String, String>? {
            val t = text.trim().trim('"', '\'')
            val scheme = listOf("postgresql://", "postgres://").firstOrNull { t.startsWith(it, ignoreCase = true) } ?: return null
            val rest = t.substring(scheme.length)
            val end = rest.indexOfFirst { it == '/' || it == '?' }.let { if (it < 0) rest.length else it }
            return Triple(t.substring(0, scheme.length), rest.substring(0, end), rest.substring(end))
        }

        fun parse(text: String): PgUrl? {
            val (_, authority, tail) = split(text) ?: return null
            val at = authority.lastIndexOf('@')
            val info = if (at >= 0) authority.substring(0, at) else ""
            val hostPort = authority.substring(at + 1)
            val host = hostPort.substringBefore(':').lowercase()
            if (host.isBlank() || host.any { it.isWhitespace() }) return null
            val raw = info.substringAfter(':', "")
            return PgUrl(unescape(info.substringBefore(':')), unescape(raw), raw, host, hostPort.substringAfter(':', ""), tail.removePrefix("/").substringBefore('?'))
        }

        /**
         * A Neon connection string through the pooler or straight to the database, whichever
         * [text] was: the two differ only by "-pooler" after the endpoint's ID. Anything that isn't
         * a Neon address comes back as it was.
         */
        fun neon(text: String, pooled: Boolean): String {
            val (scheme, authority, tail) = split(text) ?: return text
            val at = authority.lastIndexOf('@')
            val hostPort = authority.substring(at + 1)
            val first = hostPort.substringBefore('.')
            if (!first.startsWith("ep-") || '.' !in hostPort) return text
            val id = first.removeSuffix("-pooler")
            return scheme + authority.substring(0, at + 1) + id + (if (pooled) "-pooler" else "") + hostPort.substring(first.length) + tail
        }

        /** [text] with its password replaced by [rawPassword]; everything else, options included, stays as written. */
        fun withPassword(text: String, rawPassword: String): String? {
            val (scheme, authority, tail) = split(text) ?: return null
            val at = authority.lastIndexOf('@')
            if (at < 0) return null
            val user = authority.substring(0, at).substringBefore(':')
            return scheme + user + ":" + rawPassword + authority.substring(at) + tail
        }

        private fun unescape(s: String): String {
            if ('%' !in s) return s
            val out = ArrayList<Byte>()
            var i = 0
            while (i < s.length) {
                val hex = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
                if (hex != null) { out += hex.toByte(); i += 3 } else { s[i].toString().encodeToByteArray().forEach { out += it }; i++ }
            }
            return out.toByteArray().decodeToString()
        }
    }
}

/** What a JWT says it is for: a Supabase legacy key names its project and its role. */
data class JwtClaims(val ref: String, val role: String) {
    companion object {
        fun read(value: String): JwtClaims? {
            val parts = value.trim().split('.')
            if (parts.size != 3 || !parts[0].startsWith("eyJ")) return null
            val body = decodeBase64Loose(parts[1])?.decodeToString() ?: return null
            val o = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            return JwtClaims(s("ref"), s("role")).takeIf { it.ref.isNotBlank() || it.role.isNotBlank() }
        }
    }
}

/**
 * What Neon and Supabase show, as a set in the vault. They are kept as sets of an "other"
 * service named after them, with the service's own ID in [EnvFile.remoteId].
 */
object DbSets {
    const val NEON = "Neon"
    const val SUPABASE = "Supabase"

    fun isNeon(s: EnvFile) = s.serviceKind == Service.NEON
    fun isSupabase(s: EnvFile) = s.serviceKind == Service.SUPABASE

    /** A Neon set's ID: one branch of one project. */
    fun neonId(projectId: String, branchId: String) = "$projectId/$branchId"

    /**
     * A branch's connection as the names most apps read: DATABASE_URL (through the pooler when
     * there is one), DATABASE_URL_UNPOOLED and the PG* parts.
     */
    fun neonEntries(pooled: String?, direct: String?): List<EnvEntry> {
        val p = pooled?.let(PgUrl::parse)
        val d = direct?.let(PgUrl::parse)
        val any = d ?: p
        return buildList {
            (pooled ?: direct)?.let { add(EnvEntry("DATABASE_URL", it)) }
            if (pooled != null && direct != null) add(EnvEntry("DATABASE_URL_UNPOOLED", direct))
            (p ?: d)?.let { add(EnvEntry("PGHOST", it.host, secret = false)) }
            if (p != null && d != null) add(EnvEntry("PGHOST_UNPOOLED", d.host, secret = false))
            if (any != null) {
                add(EnvEntry("PGUSER", any.user, secret = false))
                add(EnvEntry("PGDATABASE", any.database, secret = false))
                if (any.password.isNotEmpty()) add(EnvEntry("PGPASSWORD", any.password))
            }
        }
    }

    /** The name a Supabase key is kept under. Keys beyond the first of a kind carry their own name. */
    fun supabaseName(key: SupabaseKey, firstOfKind: Boolean): String {
        val base = when {
            key.type == "legacy" && key.name == "anon" -> return "SUPABASE_ANON_KEY"
            key.type == "legacy" && key.name == "service_role" -> return "SUPABASE_SERVICE_ROLE_KEY"
            key.secret -> "SUPABASE_SECRET_KEY"
            else -> "SUPABASE_PUBLISHABLE_KEY"
        }
        val own = key.name.uppercase().map { if (it.isLetterOrDigit()) it else '_' }.joinToString("").trim('_')
        return if (firstOfKind || own.isEmpty() || own == "DEFAULT") base else base + "_" + own
    }

    /** A project's address and API keys. A key Supabase kept back comes as its name, to paste the value into. */
    fun supabaseEntries(ref: String, keys: List<SupabaseKey>): List<EnvEntry> {
        val names = mutableSetOf<String>()
        // The key called default takes the plain name of its kind.
        return listOf(EnvEntry("SUPABASE_URL", "https://$ref.supabase.co", secret = false)) + keys.sortedBy { !it.name.equals("default", ignoreCase = true) }.mapNotNull { k ->
            val plain = supabaseName(k, true)
            val name = if (plain !in names) plain else supabaseName(k, false)
            if (!names.add(name)) null else EnvEntry(name, k.value.orEmpty(), secret = k.secret)
        }
    }

    /** [live], or the value kept here when it is the same one written in another order. */
    private fun sameOrder(kept: String?, live: String): String =
        if (kept != null && sameValueKey(kept) == sameValueKey(live)) kept else live

    /** How [set] stands against what the service shows now ([live]), for the names the service gives a value for. */
    fun rows(set: EnvFile, live: List<EnvEntry>): List<SyncRow> {
        val given = live.filter { it.value.isNotEmpty() }
        val names = given.map { it.key }.toSet()
        val here = set.entries.filter { it.key in names && !it.gone }.distinctBy { it.key }
        val mine = here.associate { it.key to it.value }
        // The set as it is counts as the last sync: whatever differs changed on the service.
        // An address with the same settings in another order is the same value.
        return RemoteSync.rows(here, RemoteCopy(0, here.map { RemoteValue(it.key, it.value) }), given.map { g -> RemoteValue(g.key, sameOrder(mine[g.key], g.value), sensitive = g.secret) }, { true })
    }

    /**
     * [set] after taking what the service shows now: changed values are replaced and new names
     * added. A value the service kept back never empties one kept here, and anything else in the
     * set stays.
     */
    fun refreshed(set: EnvFile, live: List<EnvEntry>): EnvFile {
        val by = live.associateBy { it.key }
        val kept = set.entries.map { e -> by[e.key]?.takeIf { it.value.isNotEmpty() && !e.gone }?.let { e.copy(value = sameOrder(e.value, it.value)) } ?: e }
        val names = set.entries.map { it.key }.toSet()
        return set.copy(entries = kept + live.filter { it.key !in names })
    }
}

enum class UseState {
    /** The value is what the service gives now. */
    CURRENT,
    /** The service gives another value now: a password was reset, a key rolled. */
    OLD,
    /** It points there, but what it should hold can't be told from here. */
    UNKNOWN,
}

/**
 * One value in the vault that points at a database or project of a service. [what] says which
 * part ("Pooled", "service_role key"); [fix] is what it should hold now when it is [UseState.OLD].
 */
data class DbUse(val set: EnvFile, val key: String, val value: String, val state: UseState, val what: String, val fix: String? = null)

object DbUses {
    /**
     * The connection strings in [sets] that go to a Neon project, known by its [endpoints] (their
     * IDs). Each is held against [live], the strings Neon gives now for the branch, database and
     * role being looked at; one for another branch, database or role is only listed.
     */
    fun neon(sets: List<EnvFile>, endpoints: Set<String>, live: List<String>, skip: Set<String> = emptySet()): List<DbUse> {
        val now = live.mapNotNull(PgUrl::parse)
        return each(sets, skip) { s, e ->
            val u = PgUrl.parse(e.value) ?: return@each null
            if (u.neonEndpoint !in endpoints) return@each null
            val what = if (u.neonPooled) "Pooled" else "Direct"
            val same = now.filter { it.neonEndpoint == u.neonEndpoint && it.user == u.user && it.database == u.database }
            when {
                same.any { it.password == u.password } -> DbUse(s, e.key, e.value, UseState.CURRENT, what)
                same.isNotEmpty() && same[0].password.isNotEmpty() -> DbUse(s, e.key, e.value, UseState.OLD, what, PgUrl.withPassword(e.value, same[0].rawPassword))
                else -> DbUse(s, e.key, e.value, UseState.UNKNOWN, what)
            }
        }
    }

    /**
     * The values in [sets] that belong to the Supabase project [ref]: its address, its API keys
     * (a legacy key says its project and role inside, so an old one is recognised), and
     * connection strings to its database, whose password Supabase never shows.
     */
    fun supabase(sets: List<EnvFile>, ref: String, keys: List<SupabaseKey>, skip: Set<String> = emptySet()): List<DbUse> {
        val live = keys.filter { !it.value.isNullOrEmpty() }
        fun label(k: SupabaseKey) = if (k.type == "legacy") "${k.name} key" else if (k.secret) "Secret key" else "Publishable key"
        return each(sets, skip) { s, e ->
            val v = e.value.trim()
            live.firstOrNull { it.value == v }?.let { return@each DbUse(s, e.key, e.value, UseState.CURRENT, label(it)) }
            JwtClaims.read(v)?.takeIf { it.ref == ref }?.let { c ->
                val current = live.firstOrNull { it.type == "legacy" && it.name == c.role }
                return@each if (current != null) DbUse(s, e.key, e.value, UseState.OLD, "${c.role} key", current.value)
                else DbUse(s, e.key, e.value, UseState.UNKNOWN, "${c.role.ifBlank { "API" }} key")
            }
            val pg = PgUrl.parse(v)
            when {
                pg != null && (pg.host == "db.$ref.supabase.co" || pg.user == "postgres.$ref") -> DbUse(s, e.key, e.value, UseState.UNKNOWN, "Database")
                v.contains("$ref.supabase.co", ignoreCase = true) -> DbUse(s, e.key, e.value, UseState.CURRENT, "Project URL")
                else -> null
            }
        }
    }

    private fun each(sets: List<EnvFile>, skip: Set<String>, find: (EnvFile, EnvEntry) -> DbUse?): List<DbUse> =
        sets.filter { it.id !in skip }.flatMap { s -> s.entries.filter { !it.gone && it.value.isNotBlank() }.mapNotNull { find(s, it) } }

    /** [set] with its out-of-date values from [uses] replaced by what the service gives now. */
    fun fixed(set: EnvFile, uses: List<DbUse>): EnvFile {
        val mine = uses.filter { it.set.id == set.id && it.state == UseState.OLD && it.fix != null }
        if (mine.isEmpty()) return set
        return set.copy(entries = set.entries.map { e -> mine.firstOrNull { it.key == e.key && it.value == e.value }?.let { e.copy(value = it.fix!!) } ?: e })
    }

    /** Where a copy of the service's values belongs: beside the set that already uses them, when one project does. */
    fun home(uses: List<DbUse>): EnvFile? =
        uses.map { it.set }.filter { it.projectId.isNotBlank() }.distinctBy { it.id }.takeIf { l -> l.map { it.projectId }.distinct().size == 1 }?.firstOrNull()
}
