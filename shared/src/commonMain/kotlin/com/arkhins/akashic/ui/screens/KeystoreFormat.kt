package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.keystore.KeystoreMaker
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val KEYSTORE_FORMATS = listOf("PKCS12", "JKS")

fun formatBlurb(format: String) =
    if (format == "JKS") "The older Java format, for builds that still ask for a .jks"
    else "The standard format. Gradle, keytool, Play and Windows all read it"

/** The file name with the extension that fits [to]; other names are left alone. */
fun fileNameFor(name: String, to: String): String {
    val base = name.substringBeforeLast('.', name)
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        to == "JKS" && ext in setOf("p12", "pfx", "") -> "$base.jks"
        to == "PKCS12" && ext in setOf("jks", "keystore", "") -> "$base.p12"
        else -> name
    }
}

/**
 * The keystore rewritten in [to], read back and checked to hold exactly the same certificates,
 * so apps signed before and after are the same signer. Null if anything doesn't line up.
 */
suspend fun convertKeystore(bytes: ByteArray, storePassword: String, keyPasswords: Map<String, String>, to: String): Pair<ByteArray, KeystoreRead.Opened>? =
    withContext(Dispatchers.Default) {
        runCatching {
            val before = KeystoreReader.read(bytes, storePassword, keyPasswords) as? KeystoreRead.Opened ?: return@runCatching null
            val out = KeystoreMaker.convert(bytes, storePassword, keyPasswords, to, nowMillis()) ?: return@runCatching null
            val after = KeystoreReader.read(out, storePassword) as? KeystoreRead.Opened ?: return@runCatching null
            if (after.format != to || after.needKeyPassword.isNotEmpty()) return@runCatching null
            fun certs(o: KeystoreRead.Opened) = o.aliases.flatMap { a -> a.chain.map { it.sha256 } }.toSet()
            if (certs(before) != certs(after)) return@runCatching null
            out to after
        }.getOrNull()
    }

/** Two choices as cards: the format, what it's for, and a tick on the chosen one. */
@Composable
fun FormatChoice(selected: String, current: String?, onSelect: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KEYSTORE_FORMATS.forEach { f ->
            val on = f == selected
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (on) Tint.KEYSTORE.soft else cardColor())
                    .border(1.dp, if (on) Tint.KEYSTORE.color else c.outlineVariant, RoundedCornerShape(18.dp))
                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(f) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (f == "JKS") "JKS (.jks)" else "PKCS12 (.p12)", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                        if (f == current) { Spacer(Modifier.width(8.dp)); MiniTag("Now", Tint.KEYSTORE) }
                    }
                    Text(formatBlurb(f), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(if (on) Tint.KEYSTORE.solid else Color.Transparent)
                        .border(1.5.dp, if (on) Tint.KEYSTORE.solid else c.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (on) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = Color.White) }
            }
        }
    }
}

/** Says what the file really is and rewrites it in the other format on request. */
@Composable
fun KeystoreFormatSheet(state: com.arkhins.akashic.ui.AppState, ks: KeystoreItem, onDismiss: () -> Unit, onConverted: (String) -> Unit) {
    var target by remember { mutableStateOf(ks.format) }
    var fileName by remember { mutableStateOf(ks.fileName) }
    val busy = state.isRunning("keystore-convert:${ks.id}")
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val ownKeyPasswords = ks.aliases.filter { it.keyPassword.isNotEmpty() }
    KitSheet("File format", Tint.KEYSTORE, Icons.Rounded.SwapHoriz, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                buildString {
                    append("Inside, ${ks.fileName} is ${ks.format}.")
                    append(" Gradle reads both, so it signs the same either way.")
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FormatChoice(target, ks.format) { f -> target = f; fileName = if (f == ks.format) ks.fileName else fileNameFor(ks.fileName, f); failed = false }
            if (target != ks.format) {
                VaultTextField(fileName, { fileName = it }, "File name", error = fileNameError(fileName))
                SoftNote(
                    "Same keys, so app updates keep working." +
                        if (ownKeyPasswords.isNotEmpty()) " Keys will use the store password." else "",
                    Tint.KEYSTORE,
                )
            }
            if (failed) SoftNote("Couldn't convert it: the keys didn't open or didn't match afterwards. Nothing was changed.", Tint.DANGER)
            Spacer(Modifier.height(4.dp))
            MainButton(
                when { busy -> "Converting…"; target == ks.format -> "Keep ${ks.format}"; else -> "Convert to $target" },
                Modifier.fillMaxWidth(), enabled = !busy && fileNameError(fileName) == null,
            ) {
                if (target == ks.format) { close {}; return@MainButton }
                val ownPasswords = ownKeyPasswords.associate { it.alias to it.keyPassword }
                val fileNameNow = fileName.trim()
                state.run("keystore-convert:${ks.id}") {
                    val result = convertKeystore(Vault.unb64(ks.file), ks.storePassword, ownPasswords, target)
                    if (result == null) { failed = true; state.say(state.appScope, "Couldn't convert ${ks.name}. Nothing was changed."); return@run }
                    val (bytes, opened) = result
                    state.vault.saveKeystore(ks.copy(format = opened.format, file = Vault.b64(bytes), aliases = opened.aliases, fileName = fileNameNow))
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    close { onConverted(opened.format) }
                }
            }
        }
    }
}
