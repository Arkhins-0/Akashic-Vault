package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.LinkRow
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Key
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import com.arkhins.akashic.ui.components.growIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.dev.Codec
import com.arkhins.akashic.dev.CodecEntry
import com.arkhins.akashic.dev.CodecKind
import com.arkhins.akashic.dev.CodecLog
import com.arkhins.akashic.dev.CodecResult
import com.arkhins.akashic.dev.Inspect
import com.arkhins.akashic.keystore.relativeDays
import com.arkhins.akashic.platform.Crypto
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.delay
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Each format's colour and its short name on a history row's tile. */
private val CodecKind.tint: Tint get() = when (this) {
    CodecKind.BASE64, CodecKind.BASE64_URL -> Tint.API
    CodecKind.HEX -> Tint.ENV
    CodecKind.URL -> Tint.LOGIN
    CodecKind.JWT -> Tint.CLOUD
    CodecKind.HTML -> Tint.KEYSTORE
    CodecKind.UNICODE -> Tint.PASSCODE
    CodecKind.BINARY -> Tint.NEUTRAL
}
private val CodecKind.short: String get() = when (this) {
    CodecKind.BASE64 -> "B64"; CodecKind.BASE64_URL -> "B64U"; CodecKind.HEX -> "HEX"; CodecKind.URL -> "URL"
    CodecKind.JWT -> "JWT"; CodecKind.HTML -> "HTML"; CodecKind.UNICODE -> "\\u"; CodecKind.BINARY -> "01"
}

/**
 * The history, kept on this device only, sealed with the vault key like the account's tokens: it
 * reads only while the vault is open, and never goes into a backup or a sync.
 */
private class CodecHistory(private val vault: Vault) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(CodecEntry.serializer())
    var entries by mutableStateOf<List<CodecEntry>>(emptyList())
        private set

    fun load() {
        entries = vault.readLocalSecret(Vault.CODEC_FILE)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()
    }
    fun record(e: CodecEntry) = set(CodecLog.record(entries, e))
    fun delete(ids: Set<String>) = set(entries.filterNot { it.id in ids })
    fun clear() = set(emptyList())
    private fun set(list: List<CodecEntry>) {
        entries = list
        vault.writeLocalSecret(Vault.CODEC_FILE, if (list.isEmpty()) null else json.encodeToString(serializer, list))
    }
}

/** Encode and decode: base64, hex, URL, JWT and more, with a history that can be cleared or picked from. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CodecScreen(state: AppState) {
    val history = remember { CodecHistory(state.vault) }
    LaunchedEffect(Unit) { history.load() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme

    var encode by remember { mutableStateOf(false) }
    /** Null is Auto: decoding finds the format by itself. */
    var picked by remember { mutableStateOf<CodecKind?>(null) }
    var input by remember { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var askClear by remember { mutableStateOf(false) }

    val kind = picked ?: if (encode) CodecKind.BASE64 else Codec.detect(input)
    val result = remember(encode, kind, input) {
        when {
            input.isBlank() -> CodecResult()
            kind == null -> CodecResult(error = "Not a format it knows. Pick one above")
            encode -> Codec.encode(kind, input)
            else -> Codec.decode(kind, input)
        }
    }
    val inside = remember(encode, result.text) { if (!encode && result.ok) result.text?.let { Inspect.value(it) } else null }

    // Whether what's pasted, or what it turns into, is saved in the vault already, and where.
    val sets by state.vault.envFiles.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val index by produceState<Map<String, List<com.arkhins.akashic.dev.ValuePlace>>?>(null, sets, apiKeys, keystores) {
        value = withContext(Dispatchers.Default) { com.arkhins.akashic.dev.ValueLinks.index(sets, apiKeys, keystores) }
    }
    val inVault by produceState<List<com.arkhins.akashic.dev.ValuePlace>?>(null, index, input, result.text) {
        val idx = index
        value = if (idx == null || input.isBlank()) null else withContext(Dispatchers.Default) {
            listOfNotNull(input, result.text?.takeIf { result.ok })
                .mapNotNull { com.arkhins.akashic.dev.ValueLinks.canonical(it)?.first }
                .flatMap { idx[it].orEmpty() }
                .distinctBy { it.itemId + "|" + it.name }
        }
    }

    fun keep() {
        val k = kind ?: return
        val out = result.text ?: return
        if (input.isBlank()) return
        history.record(CodecEntry(Crypto.randomBytes(8).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }, k.name, encode, input, out, nowMillis()))
    }
    // A pause in typing keeps the conversion; while still typing, the same entry grows.
    LaunchedEffect(encode, kind, input, result.text) { if (result.ok && input.isNotBlank()) { delay(1_200); keep() } }

    Page {
        PageTop({ state.pop() }, "Vault", "Encode and decode", "Base64, hex, URL, JWT and more", Tint.API, Icons.Rounded.SwapHoriz)

        // Decode or encode: one choice, the main colour on the side that's on.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).growIn().clip(RoundedCornerShape(16.dp)).background(cardColor()).padding(4.dp)) {
            listOf(false to "Decode", true to "Encode").forEach { (enc, label) ->
                val on = encode == enc
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) c.primary else Color.Transparent)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            encode = enc
                            if (enc && (picked == null || picked?.canEncode == false)) picked = null
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = if (on) c.onPrimary else c.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!encode) Chip("Auto", selected = picked == null) { picked = null }
            CodecKind.entries.filter { !encode || it.canEncode }.forEach { k ->
                Chip(k.label, selected = picked == k || (encode && picked == null && k == CodecKind.BASE64)) { picked = k }
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            input, { input = it },
            placeholder = { Text(if (encode) "Type or paste the text" else "Paste what to decode", color = c.onSurfaceVariant) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            trailingIcon = if (input.isNotEmpty()) { { IconButton({ input = "" }) { Icon(Icons.Rounded.Close, "Clear") } } } else null,
            minLines = 3, maxLines = 10,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Color.Transparent, focusedBorderColor = c.primary.copy(alpha = 0.6f),
                unfocusedContainerColor = cardColor(), focusedContainerColor = cardColor(),
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )

        // The result, with copy and "use this", or what went wrong in plain words.
        if (result.ok || result.error != null) {
            Spacer(Modifier.height(10.dp))
            val tint = if (result.error != null) Tint.DANGER else kind?.tint ?: Tint.NEUTRAL
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).growIn().clip(RoundedCornerShape(18.dp)).background(cardColor()).padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (result.error != null) "Can't ${if (encode) "encode" else "decode"}" else "${kind?.label} · ${if (encode) "encoded" else "decoded"}",
                        style = MaterialTheme.typography.labelLarge, color = tint.ink, modifier = Modifier.weight(1f),
                    )
                    if (!encode && picked == null && kind != null && result.ok) Chip("Found by itself", Tint.NEUTRAL)
                }
                Spacer(Modifier.height(4.dp))
                if (result.error != null) {
                    Text(result.error, style = MaterialTheme.typography.bodyMedium, color = c.onSurface, modifier = Modifier.padding(bottom = 4.dp))
                } else {
                    val out = result.text.orEmpty()
                    val shown = if (out.length > 6_000) out.take(6_000) + "…" else out
                    SelectionContainer {
                        com.arkhins.akashic.ui.components.LinedText(shown, MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), c.onSurface)
                    }
                    result.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                        ToolbarAction(Icons.Rounded.SwapVert, if (encode) "Decode this" else "Encode this") {
                            input = out; encode = !encode
                            if (encode && picked == null) picked = kind?.takeIf { it.canEncode }
                        }
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.primary)
                                .clickable { haptics.performHapticFeedback(HapticFeedbackType.LongPress); keep(); state.copy(scope, if (encode) "Encoded" else "Decoded", out) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(20.dp), tint = c.onPrimary) }
                    }
                }
            }
        }
        // In the vault already, or not.
        inVault?.let { places ->
            if (input.trim().length >= 8) {
                if (places.isEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    SoftNote("Not in the vault. Nothing saved holds this value.", Tint.NEUTRAL, Icons.Rounded.Info)
                } else {
                    Section(if (places.size == 1) "In the vault · 1 place" else "In the vault · ${places.size} places")
                    Group {
                        places.sortedWith(compareBy({ it.service?.ordinal ?: 99 }, { it.where })).forEach { p ->
                            row {
                                val (icon, t) = when (p.kind) {
                                    com.arkhins.akashic.dev.PlaceKind.SET -> (p.service ?: com.arkhins.akashic.dev.Service.ENV).let { ((if (it == com.arkhins.akashic.dev.Service.FIREBASE) firebaseAppIcon(p.part) else null) ?: it.icon()) to it.tint }
                                    com.arkhins.akashic.dev.PlaceKind.API_KEY -> Icons.Rounded.Key to Tint.API
                                    com.arkhins.akashic.dev.PlaceKind.KEYSTORE -> Icons.Rounded.VerifiedUser to Tint.KEYSTORE
                                }
                                LinkRow(icon, t, p.name, p.where) { state.openPlace(p.kind, p.itemId) }
                            }
                        }
                    }
                }
            }
        }

        // What the decoded value holds, when it's something the app knows (a JWT, a service account key…).
        inside?.let { ins ->
            Section("Inside · ${ins.kind}")
            Group { ins.details.forEach { (k, v) -> row { com.arkhins.akashic.ui.components.FieldRow(k, v) } } }
        }

        // ---- history ----
        val list = history.entries
        Section(
            when {
                selecting -> if (selected.isEmpty()) "Pick what to delete" else "${selected.size} selected"
                list.isEmpty() -> "History"
                else -> "History · ${list.size}"
            },
            trailing = {
                if (list.isEmpty()) return@Section
                if (selecting) {
                    SectionAction(Icons.Rounded.SelectAll, "Select all", Tint.NEUTRAL) { selected = if (selected.size == list.size) emptySet() else list.map { it.id }.toSet() }
                    if (selected.isNotEmpty()) SectionAction(Icons.Rounded.DeleteOutline, "Delete selected", Tint.DANGER) {
                        val n = selected.size
                        history.delete(selected); selected = emptySet(); selecting = false
                        state.say(scope, if (n == 1) "1 deleted" else "$n deleted")
                    }
                    SectionAction(Icons.Rounded.Close, "Done", Tint.NEUTRAL) { selecting = false; selected = emptySet() }
                } else {
                    SectionAction(Icons.Rounded.Checklist, "Select", Tint.NEUTRAL) { selecting = true }
                    SectionAction(Icons.Rounded.DeleteSweep, "Clear all", Tint.DANGER) { askClear = true }
                }
            },
        )
        if (list.isEmpty()) {
            SoftNote("Each conversion is kept here, on this device only and sealed with your vault.", Tint.NEUTRAL, Icons.Rounded.Info)
        } else Group {
            list.forEach { e ->
                val k = CodecKind.of(e.kind) ?: return@forEach
                row {
                    val on = e.id in selected
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp)
                            .combinedClickable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (selecting) selected = if (on) selected - e.id else selected + e.id
                                    else { encode = e.encode; picked = k; input = e.input }
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selecting = true; selected = selected + e.id
                                },
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(k.tint.soft), contentAlignment = Alignment.Center) {
                            Text(k.short, color = k.tint.ink, maxLines = 1, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = if (k.short.length > 3) 9.sp else 11.sp))
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                            Text(e.output.replace('\n', ' '), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${k.label} · ${if (e.encode) "encoded" else "decoded"} · ${relativeDays(e.at, nowMillis())}", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
                        }
                        if (selecting) Icon(
                            if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (on) "Selected" else "Not selected",
                            Modifier.size(24.dp), tint = if (on) c.primary else c.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
    }
    if (askClear) ConfirmSheet(
        "Clear the history?", "All ${history.entries.size} conversions are deleted from this device.", "Clear all", Icons.Rounded.DeleteSweep,
        onCancel = { askClear = false },
        onConfirm = { askClear = false; history.clear(); selecting = false; selected = emptySet() },
    )
}
