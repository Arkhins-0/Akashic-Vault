package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The file a set of names and values is kept in on a computer. A website has a .env; an Android
 * app has local.properties, an iOS or macOS app an .xcconfig, a Flutter or .NET app a JSON file.
 * The set is the same names and values whichever it is: only reading and writing differ.
 */
enum class EnvFormat(val id: String, val label: String, /** Who uses it, for the choice. */ val detail: String) {
    DOTENV("", ".env", "Web, servers, Linux"),
    PROPERTIES("properties", "local.properties", "Android, Kotlin Multiplatform"),
    XCCONFIG("xcconfig", ".xcconfig", "iOS and macOS"),
    JSON("json", "JSON", "Flutter, .NET");

    companion object {
        fun of(id: String): EnvFormat = entries.firstOrNull { it.id == id } ?: DOTENV
    }
}

/** The file type of a .env set; every other kind of set has none. */
val EnvFile.envFormat: EnvFormat get() = if (serviceKind == Service.ENV) EnvFormat.of(format) else EnvFormat.DOTENV

/**
 * A file a build reads on a computer or a build server (local.properties, an .xcconfig, a JSON of
 * defines). The running app's hosting never needs its values, so it is not compared with Vercel
 * the way a .env is.
 */
val EnvFile.isBuildFile: Boolean get() = serviceKind == Service.ENV && envFormat != EnvFormat.DOTENV

/** What a file set is called: its own name when it has one (gradle.properties), else its type (local.properties, .env). */
val EnvFile.fileLabel: String get() = EnvFormats.customName(this).ifEmpty { envFormat.label }

object EnvFormats {
    private val json = Json { isLenient = true }
    private val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }

    /** The type a file of this name is, or null when the name doesn't say. */
    fun byFileName(name: String): EnvFormat? {
        val n = name.trim().lowercase()
        return when {
            n.endsWith(".properties") -> EnvFormat.PROPERTIES
            n.endsWith(".xcconfig") -> EnvFormat.XCCONFIG
            n.endsWith(".json") -> EnvFormat.JSON
            n.startsWith(".env") || n.endsWith(".env") -> EnvFormat.DOTENV
            else -> null
        }
    }

    private val XC_LINE = Regex("""^\s*[A-Za-z_][A-Za-z0-9_]*(\[[^\]]+\])*\s*=""")
    private val GRADLE_KEY = Regex("""^\s*(sdk\.dir|ndk\.dir|cmake\.dir|flutter\.sdk|org\.gradle\.[A-Za-z.]+|android\.[A-Za-z.]+|kotlin\.[A-Za-z.]+)\s*[=:]""", RegexOption.MULTILINE)

    /** The type pasted [text] plainly is, or null when it reads as .env lines like any other. */
    fun guess(text: String): EnvFormat? {
        val t = text.trim()
        if (t.startsWith("{") && t.endsWith("}") && runCatching { json.parseToJsonElement(t) }.getOrNull() is JsonObject) return EnvFormat.JSON
        val lines = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.any { it.startsWith("#include") } || (lines.any { it.startsWith("//") } && lines.any { XC_LINE.containsMatchIn(it) })) return EnvFormat.XCCONFIG
        if (GRADLE_KEY.containsMatchIn(t)) return EnvFormat.PROPERTIES
        return null
    }

    fun parse(format: EnvFormat, text: String): EnvParser.Result = when (format) {
        EnvFormat.DOTENV -> EnvParser.parse(text)
        EnvFormat.PROPERTIES -> parseProperties(text)
        EnvFormat.XCCONFIG -> parseXcconfig(text)
        EnvFormat.JSON -> parseJson(text)
    }

    /** [entries] as the text of a [format] file. Values a service removed stay out, as they do everywhere. */
    fun write(format: EnvFormat, entries: List<EnvEntry>): String = when (format) {
        EnvFormat.DOTENV -> EnvParser.format(entries)
        EnvFormat.PROPERTIES -> writeProperties(entries)
        EnvFormat.XCCONFIG -> writeXcconfig(entries)
        EnvFormat.JSON -> writeJson(entries)
    }

    /** What a set's file is called when saved: the name it was read from, else the usual one for its type and stage. */
    fun fileName(set: EnvFile): String =
        set.fileName.trim().takeIf { fits(it, set.envFormat) } ?: usualName(set.envFormat, set.environment)

    /** A name that can be this type's: its ending says so, or says nothing ("secrets"). */
    private fun fits(name: String, format: EnvFormat) = name.isNotEmpty() && byFileName(name).let { it == null || it == format }

    /** What a file of [format] is called when nothing names it. */
    fun usualName(format: EnvFormat, environment: String): String {
        val stage = environment.lowercase().filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        val local = stage in setOf("", "dev", "development", "local")
        return when (format) {
            EnvFormat.DOTENV -> if (local) ".env" else ".env.$stage"
            EnvFormat.PROPERTIES -> "local.properties"
            EnvFormat.XCCONFIG -> (if (stage.isEmpty()) "Config" else stage.replaceFirstChar { it.uppercase() }) + ".xcconfig"
            EnvFormat.JSON -> if (local) "config.json" else "config.$stage.json"
        }
    }

    /** The names that only say the type and the stage again: .env.production for a prod .env, Release.xcconfig for a prod .xcconfig. */
    private fun usualNames(format: EnvFormat, environment: String): Set<String> {
        val env = environment.trim().lowercase()
        val stage = stageOf(env)
        return buildSet {
            add(usualName(format, environment).lowercase())
            when (format) {
                EnvFormat.DOTENV -> {
                    add(".env"); add(".env.$env"); stage?.let { add(".env.${it.label}") }
                    if (stage == Stage.DEVELOPMENT) { add(".env.local"); add(".env.dev") }
                    if (stage == Stage.PRODUCTION) add(".env.prod")
                }
                EnvFormat.PROPERTIES -> Unit
                EnvFormat.XCCONFIG -> {
                    add("config.xcconfig"); stage?.let { add("${it.label}.xcconfig") }
                    if (stage == Stage.DEVELOPMENT) add("debug.xcconfig")
                    if (stage == Stage.PRODUCTION) add("release.xcconfig")
                }
                EnvFormat.JSON -> { add("config.json"); add("config.$env.json"); stage?.let { add("config.${it.label}.json") } }
            }
        }
    }

    /**
     * A file's own name, when it has one that says more than its type and stage: gradle.properties,
     * keystore.properties, Secrets.xcconfig, appsettings.json. "" otherwise. Two files of one type
     * and stage with different names of their own are two files, not one saved twice.
     */
    fun customName(format: EnvFormat, environment: String, fileName: String): String {
        val n = fileName.trim()
        return if (!fits(n, format) || n.lowercase() in usualNames(format, environment)) "" else n
    }

    fun customName(set: EnvFile): String = if (set.serviceKind == Service.ENV) customName(set.envFormat, set.environment, set.fileName) else ""

    /** Null when [name] can be a file's name; a blank one is fine and means the usual name. */
    fun fileNameProblem(name: String): String? = when {
        name.any { it in "\\/:*?\"<>|" } -> "Leave out \\ / : * ? \" < > |"
        name.trim().length > 80 -> "Too long for a file name"
        else -> null
    }

    /** Names people give a file of each type, to pick from. */
    fun commonNames(format: EnvFormat): List<String> = when (format) {
        EnvFormat.PROPERTIES -> listOf("local.properties", "gradle.properties", "keystore.properties")
        EnvFormat.JSON -> listOf("config.json", "appsettings.json")
        else -> emptyList()
    }

    /** Names that only mean something on one computer: where its SDKs are. Never offered to a build server or hosting. */
    private val MACHINE_KEYS = setOf("sdk.dir", "ndk.dir", "cmake.dir", "flutter.sdk", "flutter.buildmode", "flutter.versionname", "flutter.versioncode")

    fun isMachineKey(key: String) = key.lowercase() in MACHINE_KEYS

    // ---- Java properties (local.properties, keystore.properties, gradle.properties) ----

    private fun parseProperties(text: String): EnvParser.Result {
        val lines = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val entries = mutableListOf<EnvEntry>()
        val skipped = mutableListOf<Int>()
        val comment = StringBuilder()
        var i = 0
        while (i < lines.size) {
            val lineNo = i + 1
            var line = lines[i].trimStart()
            i++
            if (line.isEmpty()) { comment.clear(); continue }
            if (line[0] == '#' || line[0] == '!') {
                if (comment.isNotEmpty()) comment.append('\n')
                comment.append(line.drop(1).trim())
                continue
            }
            // A line ending in an odd number of backslashes carries on with the next, without its indent.
            while (line.takeLastWhile { it == '\\' }.length % 2 == 1 && i < lines.size) { line = line.dropLast(1) + lines[i].trimStart(); i++ }
            var at = 0
            val key = StringBuilder()
            while (at < line.length) {
                val ch = line[at]
                if (ch == '\\' && at + 1 < line.length) { key.append(ch).append(line[at + 1]); at += 2; continue }
                if (ch == '=' || ch == ':' || ch.isWhitespace()) break
                key.append(ch); at++
            }
            while (at < line.length && line[at].isWhitespace()) at++
            if (at < line.length && (line[at] == '=' || line[at] == ':')) at++
            while (at < line.length && line[at].isWhitespace()) at++
            val name = unescapeProperty(key.toString())
            if (name.isEmpty()) { skipped += lineNo; comment.clear(); continue }
            entries += EnvEntry(name, unescapeProperty(line.substring(at)), comment = comment.toString(), local = isMachineKey(name), plain = isMachineKey(name))
            comment.clear()
        }
        return EnvParser.Result(entries.distinctLast(), skipped)
    }

    private fun unescapeProperty(s: String): String = buildString {
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch != '\\' || i + 1 >= s.length) { append(ch); i++; continue }
            val n = s[i + 1]
            i += 2
            when (n) {
                't' -> append('\t'); 'n' -> append('\n'); 'r' -> append('\r'); 'f' -> append('\u000C')
                'u' -> {
                    val hex = s.substring(i, minOf(i + 4, s.length))
                    val code = hex.takeIf { it.length == 4 }?.toIntOrNull(16)
                    if (code != null) { append(code.toChar()); i += 4 } else append('u')
                }
                else -> append(n)
            }
        }
    }

    /** The way java.util.Properties writes a name or value, so Gradle reads back exactly what was kept. */
    private fun escapeProperty(s: String, key: Boolean): String = buildString {
        s.forEachIndexed { i, ch ->
            when {
                ch == '\\' -> append("\\\\")
                ch == '\t' -> append("\\t"); ch == '\n' -> append("\\n"); ch == '\r' -> append("\\r"); ch == '\u000C' -> append("\\f")
                ch == ' ' -> if (key || i == 0) append("\\ ") else append(' ')
                ch == '=' || ch == ':' || ch == '#' || ch == '!' -> append('\\').append(ch)
                // Gradle reads these files as Latin-1: anything past it is written as its code.
                ch.code < 0x20 || ch.code > 0x7E -> append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                else -> append(ch)
            }
        }
    }

    private fun writeProperties(entries: List<EnvEntry>): String = buildString {
        for (e in entries.filterNot { it.gone }) {
            if (e.comment.isNotBlank()) e.comment.lines().forEach { append("# ").append(it).append('\n') }
            append(escapeProperty(e.key, key = true)).append('=').append(escapeProperty(e.value, key = false)).append('\n')
        }
    }

    // ---- Xcode build configuration (.xcconfig) ----

    private val XC_KEY = Regex("""[A-Za-z_][A-Za-z0-9_]*(\[[^\]]+\])*""")

    private fun parseXcconfig(text: String): EnvParser.Result {
        val lines = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val entries = mutableListOf<EnvEntry>()
        val skipped = mutableListOf<Int>()
        val comment = StringBuilder()
        lines.forEachIndexed { index, raw ->
            val line = raw.trim()
            when {
                line.isEmpty() -> comment.clear()
                line.startsWith("//") -> { if (comment.isNotEmpty()) comment.append('\n'); comment.append(line.removePrefix("//").trim()) }
                // Another file pulled in: nothing of this set's own.
                line.startsWith("#include") -> comment.clear()
                else -> {
                    // A key may carry conditions, each with its own "=": the value starts at the first "=" outside brackets.
                    var depth = 0
                    val eq = line.indices.firstOrNull { at -> when (line[at]) { '[' -> { depth++; false }; ']' -> { depth--; false }; '=' -> depth == 0; else -> false } } ?: -1
                    val key = if (eq > 0) line.substring(0, eq).trim() else ""
                    if (!XC_KEY.matches(key)) { skipped += index + 1; comment.clear(); return@forEachIndexed }
                    // Everything after // is a comment, which is why a URL is written https:/$()/host: the empty $() is taken out again here.
                    val value = line.substring(eq + 1).substringBefore("//").trim().removeSuffix(";").trim().replace("$()", "")
                    entries += EnvEntry(key, value, comment = comment.toString())
                    comment.clear()
                }
            }
        }
        return EnvParser.Result(entries.distinctLast(), skipped)
    }

    private fun writeXcconfig(entries: List<EnvEntry>): String = buildString {
        for (e in entries.filterNot { it.gone }) {
            if (e.comment.isNotBlank()) e.comment.lines().forEach { append("// ").append(it).append('\n') }
            // "//" would start a comment and cut the value short; a line break can't be written at all.
            append(e.key).append(" = ").append(e.value.replace("\r", "").replace("\n", " ").replace("//", "/$()/")).append('\n')
        }
    }

    // ---- JSON (Flutter's --dart-define-from-file, .NET's appsettings.json) ----

    /** What joins the names of a value inside sections: ConnectionStrings:Default, as .NET writes it. */
    const val JSON_PATH = ":"

    private fun parseJson(text: String): EnvParser.Result {
        val root = runCatching { json.parseToJsonElement(text.removePrefix("﻿").trim()) }.getOrNull() as? JsonObject
            ?: return EnvParser.Result(emptyList(), listOf(1))
        val entries = mutableListOf<EnvEntry>()
        fun walk(path: String, el: JsonElement) {
            when (el) {
                is JsonObject -> if (el.isEmpty() && path.isNotEmpty()) entries += EnvEntry(path, "{}") else el.forEach { (k, v) -> walk(if (path.isEmpty()) k else path + JSON_PATH + k, v) }
                is JsonArray -> if (el.isEmpty()) entries += EnvEntry(path, "[]") else el.forEachIndexed { i, v -> walk(path + JSON_PATH + i, v) }
                is JsonNull -> entries += EnvEntry(path, "")
                is JsonPrimitive -> entries += EnvEntry(path, el.content)
            }
        }
        walk("", root)
        return EnvParser.Result(entries.distinctLast(), emptyList())
    }

    private val NUMBER = Regex("""-?(0|[1-9][0-9]{0,14})(\.[0-9]{1,10})?""")

    private fun leaf(value: String): JsonElement = when {
        value == "true" || value == "false" -> JsonPrimitive(value == "true")
        value == "{}" -> JsonObject(emptyMap())
        value == "[]" -> JsonArray(emptyList())
        NUMBER.matches(value) -> value.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(value.toDouble())
        else -> JsonPrimitive(value)
    }

    /** A tree being built: a value, or names leading to more of them, in the order they came. */
    private class Node(var value: String? = null, val children: LinkedHashMap<String, Node> = LinkedHashMap())

    private fun Node.toJson(): JsonElement {
        val v = value
        if (children.isEmpty()) return leaf(v.orEmpty())
        // Children numbered 0, 1, 2… in order were a list.
        val isList = children.keys.withIndex().all { (i, k) -> k == i.toString() }
        return if (isList) JsonArray(children.values.map { it.toJson() }) else JsonObject(children.mapValues { it.value.toJson() })
    }

    private fun writeJson(entries: List<EnvEntry>): String {
        val root = Node()
        for (e in entries.filterNot { it.gone }) {
            var node = root
            // A name that is also the start of another name can't be both a value and a section: the section wins.
            e.key.split(JSON_PATH).forEach { part -> node = node.children.getOrPut(part) { Node() } }
            node.value = e.value
        }
        val out = if (root.children.isEmpty()) JsonObject(emptyMap()) else JsonObject(root.children.mapValues { it.value.toJson() })
        return pretty.encodeToString(JsonElement.serializer(), out) + "\n"
    }

    /** A name used twice keeps its last value, at the place it first stood. */
    private fun List<EnvEntry>.distinctLast(): List<EnvEntry> {
        val last = associateBy { it.key }
        return map { it.key }.distinct().map { last.getValue(it) }
    }
}
