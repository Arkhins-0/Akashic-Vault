package com.arkhins.akashic.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One answer from AWS as a tree, whichever way the service wrote it. Some services answer in XML and
 * some in JSON; both become the same nodes, so one way of picking values out serves all of them.
 * A JSON list is its items side by side under the list's name, as XML writes a list.
 */
class AwsNode(val name: String, val text: String = "", val kids: List<AwsNode> = emptyList()) {
    /** Every node at [path], a dotted list of names from here: "Buckets.Bucket". "." is this node. */
    fun all(path: String): List<AwsNode> {
        if (path.isEmpty() || path == ".") return listOf(this)
        var at = listOf(this)
        for (part in path.split('.')) at = at.flatMap { n -> n.kids.filter { it.name == part } }
        return at
    }

    fun at(path: String): AwsNode? = all(path).firstOrNull()

    /** The text at [path]; null when it isn't there or is empty. */
    fun str(path: String): String? = at(path)?.text?.takeIf { it.isNotEmpty() }

    /** The first node called [name] anywhere below, nearest first. */
    fun find(name: String): AwsNode? {
        var level = listOf(this)
        repeat(12) {
            level.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return it }
            level = level.flatMap { it.kids }
            if (level.isEmpty()) return null
        }
        return null
    }

    /** Every value below as "Path.To.It" and its text, lists numbered from 1, at most [max] of them. */
    fun leaves(max: Int = 400): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        fun walk(n: AwsNode, path: String) {
            if (out.size >= max) return
            if (n.kids.isEmpty()) { if (n.text.isNotEmpty() && path.isNotEmpty()) out += path to n.text; return }
            val counts = n.kids.groupingBy { it.name }.eachCount()
            val seen = HashMap<String, Int>()
            n.kids.forEach { k ->
                val i = (seen[k.name] ?: 0) + 1
                seen[k.name] = i
                // "member" and "item" only wrap the entries of an XML list.
                val label = if (k.name == "member" || k.name == "item" || k.name.isEmpty()) "$i" else if ((counts[k.name] ?: 1) > 1) "${k.name} $i" else k.name
                walk(k, if (path.isEmpty()) label else "$path.$label")
            }
        }
        walk(this, "")
        return out
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** An answer read as XML when it starts like XML, as JSON otherwise. Null when it is neither. */
        fun parse(text: String): AwsNode? {
            val t = text.trimStart()
            if (t.isEmpty()) return AwsNode("")
            return if (t.startsWith("<")) Xml(t).document()
            else runCatching { json.parseToJsonElement(t) }.getOrNull()?.let { e -> AwsNode("", kids = if (e is JsonObject) e.entries.flatMap { (k, v) -> of(k, v) } else of("", e)) }
        }

        private fun of(name: String, e: JsonElement): List<AwsNode> = when (e) {
            is JsonObject -> listOf(AwsNode(name, kids = e.entries.flatMap { (k, v) -> of(k, v) }))
            is JsonArray -> e.flatMap { of(name, it) }
            is JsonNull -> emptyList()
            is JsonPrimitive -> listOf(AwsNode(name, e.content))
        }
    }

    /**
     * Just enough XML for AWS's answers: elements and their text, with the usual escapes. Attributes
     * and namespaces are dropped. Nothing is fetched or expanded: a document type is refused.
     */
    private class Xml(private val s: String) {
        private var i = 0

        fun document(): AwsNode? {
            while (i < s.length) {
                when {
                    s[i].isWhitespace() -> i++
                    s.startsWith("<?", i) -> i = (s.indexOf("?>", i).takeIf { it >= 0 } ?: return null) + 2
                    s.startsWith("<!--", i) -> i = (s.indexOf("-->", i).takeIf { it >= 0 } ?: return null) + 3
                    s.startsWith("<!", i) -> return null
                    s[i] == '<' -> return element(0)
                    else -> return null
                }
            }
            return null
        }

        private fun element(depth: Int): AwsNode? {
            if (depth > 48) return null
            val end = s.indexOf('>', i)
            if (end < 0) return null
            var tag = s.substring(i + 1, end)
            val alone = tag.endsWith("/")
            if (alone) tag = tag.dropLast(1)
            val name = tag.trim().takeWhile { !it.isWhitespace() }.substringAfter(':')
            i = end + 1
            if (alone) return AwsNode(name)
            val text = StringBuilder()
            val kids = ArrayList<AwsNode>()
            while (i < s.length) {
                val lt = s.indexOf('<', i)
                if (lt < 0) return null
                if (lt > i) text.append(plain(s.substring(i, lt)))
                i = lt
                when {
                    s.startsWith("</", i) -> {
                        i = (s.indexOf('>', i).takeIf { it >= 0 } ?: return null) + 1
                        return AwsNode(name, if (kids.isEmpty()) text.toString() else "", kids)
                    }
                    s.startsWith("<![CDATA[", i) -> {
                        val e = s.indexOf("]]>", i).takeIf { it >= 0 } ?: return null
                        text.append(s.substring(i + 9, e))
                        i = e + 3
                    }
                    s.startsWith("<!--", i) -> i = (s.indexOf("-->", i).takeIf { it >= 0 } ?: return null) + 3
                    s.startsWith("<?", i) -> i = (s.indexOf("?>", i).takeIf { it >= 0 } ?: return null) + 2
                    else -> kids += element(depth + 1) ?: return null
                }
            }
            return null
        }

        private fun plain(t: String): String {
            if ('&' !in t) return t
            return Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-z]+);").replace(t) { m ->
                when (val e = m.groupValues[1]) {
                    "lt" -> "<"; "gt" -> ">"; "amp" -> "&"; "quot" -> "\""; "apos" -> "'"
                    else -> (if (e.startsWith("#x")) e.drop(2).toIntOrNull(16) else if (e.startsWith("#")) e.drop(1).toIntOrNull() else null)
                        ?.takeIf { it in 9..0xFFFF }?.toChar()?.toString() ?: m.value
                }
            }
        }
    }
}
