package com.arkhins.akashic.ui.components

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }

/** [json] as indented JSON text, for "Copy as JSON". */
fun prettyJson(json: JsonElement): String = pretty.encodeToString(JsonElement.serializer(), json)

/** One line of a JSON file as it is written: its step in, its name, what follows the name, and whether a comma ends it. */
private class JsonLine(val depth: Int, val key: String?, val text: String, val string: Boolean, val value: String?, val comma: Boolean)

/** [json] line by line, the way a file holds it: braces on their own lines, names in quotes, commas between. */
private fun jsonLines(json: JsonElement): List<JsonLine> {
    val out = ArrayList<JsonLine>()
    fun walk(key: String?, v: JsonElement, depth: Int, last: Boolean) {
        when (v) {
            is JsonObject, is JsonArray -> {
                val obj = v is JsonObject
                val kids: List<Pair<String?, JsonElement>> = if (v is JsonObject) v.entries.map { it.key to it.value } else (v as JsonArray).map { null to it }
                if (kids.isEmpty()) { out += JsonLine(depth, key, if (obj) "{}" else "[]", false, null, !last); return }
                out += JsonLine(depth, key, if (obj) "{" else "[", false, null, false)
                kids.forEachIndexed { i, (k, e) -> walk(k, e, depth + 1, i == kids.lastIndex) }
                out += JsonLine(depth, null, if (obj) "}" else "]", false, null, !last)
            }
            else -> {
                val p = v as? JsonPrimitive
                val string = p?.isString == true
                // The text as the file writes it, quotes and escapes included; a tap copies the bare value.
                out += JsonLine(depth, key, v.toString(), string, if (v is JsonNull) "null" else p?.content ?: v.toString(), !last)
            }
        }
    }
    walk(null, json, 0, true)
    return out
}

/**
 * Everything an item knows, shown in full as the JSON it is, plus "Copy as JSON". The important
 * facts are shown above it on the page; this holds the rest. A tap on a value copies it.
 */
@Composable
fun AllDetails(json: JsonElement, tint: Tint, title: String = "All details", onCopy: (label: String, value: String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(true) }
    val lines = remember(json) { jsonLines(json) }
    val c = MaterialTheme.colorScheme
    // Small type and a narrow step in, so a whole file fits on a screen or two.
    val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 17.sp)
    Section(title) {
        SectionAction(Icons.Rounded.ContentCopy, "Copy all as JSON", tint) { onCopy("JSON", prettyJson(json)) }
        SectionAction(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Hide the details" else "Show the details", tint) { open = !open }
    }
    AnimatedVisibility(open) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).growIn().softCard(Tint.NEUTRAL).padding(vertical = 8.dp)) {
            // Line numbers down the side, as a code editor shows them; a wrapped value keeps one number.
            val gutter = (lines.size.toString().length * 7.8f + 2f).dp
            val quiet = c.onSurfaceVariant.copy(alpha = 0.55f)
            lines.forEachIndexed { n, l ->
                Row(Modifier.fillMaxWidth()) {
                Text("${n + 1}", style = mono.copy(textAlign = TextAlign.End), color = quiet, maxLines = 1, modifier = Modifier.padding(start = 10.dp, top = 1.dp).width(gutter))
                Text(
                    buildAnnotatedString {
                        if (l.key != null) {
                            withStyle(SpanStyle(color = tint.color)) { append(JsonPrimitive(l.key).toString()) }
                            withStyle(SpanStyle(color = c.onSurfaceVariant)) { append(": ") }
                        }
                        withStyle(SpanStyle(color = when { l.value == null -> c.onSurfaceVariant; l.string -> c.onSurface; else -> tint.color })) { append(l.text) }
                        if (l.comma) withStyle(SpanStyle(color = c.onSurfaceVariant)) { append(",") }
                    },
                    style = mono,
                    // The step in is padding, so a long value that wraps stays under its own line.
                    modifier = Modifier.weight(1f)
                        .then(if (l.value == null) Modifier else Modifier.clickable { onCopy(l.key ?: "Value", l.value) })
                        .padding(start = (10 + l.depth * 12).dp, end = 12.dp, top = 1.dp, bottom = 1.dp),
                )
                }
            }
        }
    }
}
