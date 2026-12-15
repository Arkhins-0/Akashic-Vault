package com.arkhins.akashic.dev

/** The answer to one query: the column names, and each row's values as text. A null in the database stays null. */
data class SqlResult(val columns: List<String>, val rows: List<List<String?>>)

/** A table or view of a database. [rows] is Postgres's own estimate, below zero when it has none yet. */
data class DbTable(val schema: String, val name: String, val rows: Long, val bytes: Long, val view: Boolean)

data class DbColumn(val name: String, val type: String, val nullable: Boolean, val key: Boolean)

/** A storage bucket with what is in it. [files] is below zero when it couldn't be counted. */
data class DbBucket(val id: String, val name: String, val public: Boolean, val files: Long, val bytes: Long)

data class DbFile(val name: String, val bytes: Long, val type: String, val updated: String)

/** What a value is, for how a grid draws it: a tick, a number to the right, quiet for nothing there. */
enum class CellKind { NULL, EMPTY, YES, NO, NUMBER, BYTES, TEXT }

/** One value of a table as a grid shows it. */
data class DbCell(val text: String, val kind: CellKind)

/**
 * Looking inside a database with plain queries: its tables, one table's columns and first rows,
 * and (on Supabase) the storage buckets and their files. Everything is read as it is asked for
 * and nothing is kept: the queries only read.
 */
object DbBrowse {
    /** How many rows of a table are shown. */
    const val PREVIEW = 25
    /** How many files of a bucket are listed. */
    const val FILES = 200
    /** Counting stops here, so a huge table doesn't hold the page up. */
    const val COUNT_CAP = 100_000

    /** Schemas Supabase keeps for itself: listed after the user's own. */
    val SUPABASE_OWN = setOf("auth", "storage", "realtime", "vault", "extensions", "graphql", "graphql_public", "pgbouncer", "net", "cron", "pgsodium", "pgsodium_masks",
        "supabase_functions", "supabase_migrations", "_realtime", "_analytics", "_supavisor", "pgmq", "pgtle", "tiger", "topology")

    fun ident(name: String) = "\"" + name.replace("\"", "\"\"") + "\""
    fun literal(text: String) = "'" + text.replace("'", "''") + "'"
    private fun at(schema: String, table: String) = ident(schema) + "." + ident(table)

    /** Every table and view outside Postgres's own schemas. */
    const val TABLES = "select n.nspname as s, c.relname as t, c.reltuples::bigint as r, " +
        "case when c.relkind in ('r','p','m') then pg_total_relation_size(c.oid) else 0 end as b, c.relkind::text as k " +
        "from pg_class c join pg_namespace n on n.oid = c.relnamespace " +
        "where c.relkind in ('r','p','v','m') and n.nspname not in ('information_schema') and n.nspname !~ '^pg_' " +
        "order by 1, 2 limit 1000"

    fun tables(r: SqlResult): List<DbTable> = r.rows.mapNotNull { v ->
        DbTable(v.getOrNull(0) ?: return@mapNotNull null, v.getOrNull(1) ?: return@mapNotNull null, v.getOrNull(2)?.toDoubleOrNull()?.toLong() ?: -1,
            v.getOrNull(3)?.toLongOrNull() ?: 0, v.getOrNull(4).let { it == "v" || it == "m" })
    }

    fun columnsSql(schema: String, table: String) =
        "select a.attname as n, format_type(a.atttypid, a.atttypmod) as t, (not a.attnotnull)::text as u, " +
            "exists(select 1 from pg_index i where i.indrelid = a.attrelid and i.indisprimary and a.attnum = any(i.indkey))::text as k " +
            "from pg_attribute a where a.attrelid = ${literal(at(schema, table))}::regclass and a.attnum > 0 and not a.attisdropped order by a.attnum"

    fun columns(r: SqlResult): List<DbColumn> = r.rows.mapNotNull { v ->
        DbColumn(v.getOrNull(0) ?: return@mapNotNull null, v.getOrNull(1).orEmpty(), truth(v.getOrNull(2)), truth(v.getOrNull(3)))
    }

    /**
     * One more row than is shown, to know whether there are more. A column of bytes ([columns] says
     * which) is read as its size only: a file kept in a table would otherwise come down whole.
     */
    fun rowsSql(schema: String, table: String, columns: List<DbColumn> = emptyList()): String {
        val what = if (columns.none { binary(it.type) }) "*"
        else columns.joinToString(", ") { if (binary(it.type)) "octet_length(${ident(it.name)}) as ${ident(it.name)}" else ident(it.name) }
        return "select $what from ${at(schema, table)} limit ${PREVIEW + 1}"
    }

    private fun base(type: String) = type.lowercase().substringBefore('(').trim()
    private val NUMBERS = setOf("smallint", "integer", "bigint", "numeric", "decimal", "real", "double precision", "money", "oid")

    /** A column of raw bytes. */
    fun binary(type: String) = base(type) == "bytea" || base(type) == "blob"

    /** [value] of a column of [type], as a grid shows it: short, and said by what it is. */
    fun cell(type: String, value: String?, max: Int = 22): DbCell {
        if (value == null) return DbCell("null", CellKind.NULL)
        val b = base(type)
        return when {
            type.trim().endsWith("[]") -> DbCell(short(value, max), if (value.isEmpty()) CellKind.EMPTY else CellKind.TEXT)
            // An id is told apart by its start; the whole of it is a tap away.
            b == "uuid" && value.length > 9 -> DbCell(value.take(8) + "…", CellKind.TEXT)
            b == "boolean" -> if (truth(value)) DbCell("Yes", CellKind.YES) else DbCell("No", CellKind.NO)
            b == "bytea" || b == "blob" -> value.toLongOrNull()?.let { DbCell(size(it), CellKind.BYTES) } ?: DbCell(short(value, max), CellKind.TEXT)
            b in NUMBERS -> DbCell(short(value, max), CellKind.NUMBER)
            b.startsWith("timestamp") || b == "date" -> DbCell(moment(value), CellKind.TEXT)
            value.isEmpty() -> DbCell("empty", CellKind.EMPTY)
            else -> DbCell(short(value, max), CellKind.TEXT)
        }
    }

    /** The exact count up to [COUNT_CAP], and the space the table takes. */
    fun countSql(schema: String, table: String) = "select (select count(*) from (select 1 from ${at(schema, table)} limit ${COUNT_CAP + 1}) s) as c, " +
        "pg_total_relation_size(${literal(at(schema, table))}::regclass) as b"

    /** A type as short as people write it: "timestamp with time zone" is "timestamptz". */
    fun type(t: String): String = t.replace("timestamp with time zone", "timestamptz").replace("timestamp without time zone", "timestamp")
        .replace("time with time zone", "timetz").replace("time without time zone", "time").replace("character varying", "varchar")
        .replace("double precision", "float8").replace("character", "char").replace("boolean", "bool").replace("integer", "int")

    /** The empty file Supabase keeps so that an empty folder shows. */
    private const val PLACEHOLDER = ".emptyFolderPlaceholder"

    const val BUCKETS = "select b.id as i, b.name as n, b.public::text as p, count(o.id) as f, coalesce(sum((o.metadata->>'size')::bigint), 0) as b " +
        "from storage.buckets b left join storage.objects o on o.bucket_id = b.id and o.name not like '%$PLACEHOLDER' group by b.id, b.name, b.public order by b.name"

    fun buckets(r: SqlResult): List<DbBucket> = r.rows.mapNotNull { v ->
        DbBucket(v.getOrNull(0) ?: return@mapNotNull null, v.getOrNull(1) ?: v[0]!!, truth(v.getOrNull(2)), v.getOrNull(3)?.toLongOrNull() ?: -1, v.getOrNull(4)?.toDoubleOrNull()?.toLong() ?: 0)
    }

    fun filesSql(bucket: String) = "select name as n, coalesce((metadata->>'size')::bigint, 0) as b, coalesce(metadata->>'mimetype', '') as t, coalesce(updated_at::date::text, '') as u " +
        "from storage.objects where bucket_id = ${literal(bucket)} and name not like '%$PLACEHOLDER' order by name limit ${FILES + 1}"

    /** How many files a bucket holds and what they weigh. */
    fun totalSql(bucket: String) = "select count(*) as f, coalesce(sum((metadata->>'size')::bigint), 0) as b from storage.objects " +
        "where bucket_id = ${literal(bucket)} and name not like '%$PLACEHOLDER'"

    fun files(r: SqlResult): List<DbFile> = r.rows.mapNotNull { v ->
        DbFile(v.getOrNull(0) ?: return@mapNotNull null, v.getOrNull(1)?.toLongOrNull() ?: 0, v.getOrNull(2).orEmpty(), v.getOrNull(3).orEmpty())
    }

    private fun truth(v: String?) = v == "true" || v == "t"

    /** "640 B", "34 kB", "3.4 MB", "1.2 GB". */
    fun size(bytes: Long): String = when {
        bytes < 1000 -> "$bytes B"
        bytes < 1_000_000 -> "${(bytes + 500) / 1000} kB"
        bytes < 1_000_000_000 -> tenth(bytes / 100_000) + " MB"
        else -> tenth(bytes / 100_000_000) + " GB"
    }
    /** A number given in tenths: 34 is "3.4", 30 is "3", 124 is "12". */
    private fun tenth(n: Long) = if (n >= 100 || n % 10 == 0L) "${(n + 5) / 10}" else "${n / 10}.${n % 10}"

    /** "0", "1,204", "~3.4 million": an estimate reads as one. */
    fun count(n: Long, exact: Boolean = true): String {
        val text = when {
            n < 1_000_000 -> n.toString().reversed().chunked(3).joinToString(",").reversed()
            else -> tenth(n / 100_000) + " million"
        }
        return if (exact) text else "~$text"
    }

    /** A count small enough for a tile: "1,204", "34k", "3.4M". Over [cap] reads as "100k+". */
    fun compact(n: Long, cap: Long = Long.MAX_VALUE): String = when {
        n > cap -> compact(cap) + "+"
        n < 10_000 -> count(n)
        n < 1_000_000 -> "${n / 1000}k"
        else -> tenth(n / 100_000) + "M"
    }

    /** "2026-12-01" as "1 Dec 2026"; anything else as it came. */
    fun day(date: String): String {
        val p = date.take(10).split('-').mapNotNull { it.toIntOrNull() }
        if (p.size != 3 || p[1] !in 1..12) return date
        return "${p[2]} ${listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[p[1] - 1]} ${p[0]}"
    }

    /** "2026-12-01 09:30:00+00" as "1 Dec 2026, 09:30"; a date alone as [day]; anything else as it came. */
    fun moment(text: String): String {
        val d = day(text)
        if (d == text) return text
        val time = Regex("^\\d{4}-\\d{2}-\\d{2}[ T](\\d{2}:\\d{2})").find(text)?.groupValues?.get(1)
        return if (time == null) d else "$d, $time"
    }

    /** A value short enough for a row: one line, cut with a mark. */
    fun short(value: String?, max: Int = 60): String = when {
        value == null -> "null"
        value.isEmpty() -> "empty"
        else -> value.replace('\n', ' ').let { if (it.length > max) it.take(max) + "…" else it }
    }

    /** Columns a person would know a row by, best first. */
    private val NAMING = listOf("name", "title", "full_name", "display_name", "username", "email", "slug", "label")

    /**
     * The column a row is named by on the list: one a person would know it by when it has a
     * value (a name, a title, an email), else its key, else its first.
     */
    fun lead(columns: List<DbColumn>, names: List<String>, row: List<String?>): Int {
        NAMING.forEach { n ->
            val i = names.indexOfFirst { it.equals(n, ignoreCase = true) }
            if (i >= 0 && !row.getOrNull(i).isNullOrBlank()) return i
        }
        return names.indexOfFirst { n -> columns.any { it.key && it.name == n } }.coerceAtLeast(0)
    }

    /** The row's name on the list. */
    fun title(columns: List<DbColumn>, names: List<String>, row: List<String?>): String = short(row.getOrNull(lead(columns, names, row)), 40)
}
