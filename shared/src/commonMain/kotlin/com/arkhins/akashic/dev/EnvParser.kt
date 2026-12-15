package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry

/**
 * Reads and writes `.env` files the way dotenv tools do:
 * - `KEY=value`, `export KEY=value`, spaces around `=` allowed
 * - `# comments` on their own line (kept with the next key) and after unquoted values (dropped)
 * - 'single quotes' are literal; "double quotes" understand \n \t \" \\ and may span several lines
 * - a backtick-quoted value is literal too
 */
object EnvParser {

    data class Result(val entries: List<EnvEntry>, val skipped: List<Int>)

    private val KEY = Regex("[A-Za-z_][A-Za-z0-9_.\\-]*")

    fun parse(text: String): Result {
        val lines = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val entries = mutableListOf<EnvEntry>()
        val skipped = mutableListOf<Int>()
        val comment = StringBuilder()
        var i = 0
        while (i < lines.size) {
            val lineNo = i + 1
            val raw = lines[i]
            val line = raw.trim()
            i++
            if (line.isEmpty()) { comment.clear(); continue }
            if (line.startsWith("#")) {
                if (comment.isNotEmpty()) comment.append('\n')
                comment.append(line.removePrefix("#").trim())
                continue
            }
            val body = line.removePrefix("export ").trimStart()
            val eq = body.indexOf('=')
            val key = if (eq > 0) body.substring(0, eq).trim() else ""
            if (eq <= 0 || !KEY.matches(key)) { skipped += lineNo; comment.clear(); continue }

            var rest = body.substring(eq + 1).trimStart()
            val value: String
            val quote = rest.firstOrNull()
            if (quote == '"' || quote == '\'' || quote == '`') {
                // Find the closing quote, reading on to later lines if needed.
                val sb = StringBuilder()
                var s = rest.substring(1)
                var closed = false
                while (true) {
                    val end = closingQuote(s, quote)
                    if (end >= 0) { sb.append(s, 0, end); closed = true; break }
                    sb.append(s)
                    if (i >= lines.size) break
                    sb.append('\n'); s = lines[i]; i++
                }
                if (!closed) { skipped += lineNo; comment.clear(); continue }
                value = if (quote == '"') unescape(sb.toString()) else sb.toString()
            } else if (rest.startsWith("{") || rest.startsWith("[")) {
                // Raw JSON pasted as a value (a service account, a config): read on until its brackets close.
                val sb = StringBuilder(rest)
                while (!jsonClosed(sb) && i < lines.size) { sb.append('\n').append(lines[i]); i++ }
                value = sb.toString().trim()
            } else if (rest.startsWith("-----BEGIN")) {
                // A PEM key or certificate pasted as it is: read on to its END line.
                val sb = StringBuilder(rest)
                while (!Regex("-----END [^-]+-----\\s*$").containsMatchIn(sb) && i < lines.size) { sb.append('\n').append(lines[i].trim()); i++ }
                value = sb.toString().trim()
            } else {
                // Unquoted: an inline comment starts at " #".
                val hash = Regex("\\s#").find(rest)?.range?.first
                if (hash != null) rest = rest.substring(0, hash)
                value = rest.trim()
            }
            entries += EnvEntry(key, value, comment.toString())
            comment.clear()
        }
        // A key set twice: the last one wins, as in dotenv.
        val last = entries.withIndex().associateBy({ it.value.key }, { it.index })
        return Result(entries.filterIndexed { idx, e -> last[e.key] == idx }, skipped)
    }

    /** True once every { and [ outside a string has its partner. */
    private fun jsonClosed(text: CharSequence): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in text) {
            when {
                escaped -> escaped = false
                c == '\\' && inString -> escaped = true
                c == '"' -> inString = !inString
                inString -> {}
                c == '{' || c == '[' -> depth++
                c == '}' || c == ']' -> depth--
            }
        }
        return depth <= 0 && !inString
    }

    /** Writes entries back as a .env file, quoting only when the value needs it. */
    fun format(entries: List<EnvEntry>): String = buildString {
        entries.forEachIndexed { n, e ->
            if (e.comment.isNotEmpty()) {
                if (n > 0) append('\n')
                e.comment.split('\n').forEach { append("# ").append(it).append('\n') }
            }
            append(e.key).append('=').append(quote(e.value)).append('\n')
        }
    }

    fun quote(v: String): String {
        if (v.isEmpty()) return ""
        val plain = v.none { it.isWhitespace() || it in "#\"'`\\$" }
        if (plain) return v
        // Single quotes keep everything as it is, over several lines too, so JSON and keys stay readable
        // (dotenv reads multi-line quoted values). Backticks when the value has a ' of its own.
        if (!v.contains('\'')) return "'$v'"
        if (!v.contains('`')) return "`$v`"
        return "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\t", "\\t") + "\""
    }

    private fun closingQuote(s: String, q: Char): Int {
        var k = 0
        while (k < s.length) {
            val c = s[k]
            if (q == '"' && c == '\\') { k += 2; continue }
            if (c == q) return k
            k++
        }
        return -1
    }

    private fun unescape(s: String) = buildString {
        var k = 0
        while (k < s.length) {
            val c = s[k]
            if (c == '\\' && k + 1 < s.length) {
                when (val n = s[k + 1]) {
                    'n' -> append('\n'); 't' -> append('\t'); 'r' -> append('\r')
                    '"' -> append('"'); '\\' -> append('\\')
                    else -> { append('\\'); append(n) }
                }
                k += 2
            } else { append(c); k++ }
        }
    }
}
