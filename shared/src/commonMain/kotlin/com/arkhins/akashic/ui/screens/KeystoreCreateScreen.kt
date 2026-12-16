package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TopBar
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.keystore.KeepAlias
import com.arkhins.akashic.keystore.freeAlias
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.keystore.KeyType
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.keystore.KeystoreMaker
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.keystore.NewKeystore
import com.arkhins.akashic.logins.GeneratorOptions
import com.arkhins.akashic.logins.PasswordGenerator
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Letters and digits only, so the password is safe in keystore.properties, YAML and shell lines. */
private fun keystorePassword() = PasswordGenerator.generate(GeneratorOptions(length = 24, symbols = false))

/** One part of a distinguished name as written, "" when it has none: dnParts spells countries out. */
private fun dnRaw(dn: String, key: String): String =
    dn.split(Regex("""(?<!\\),""")).map { it.trim() }.firstOrNull { it.substringBefore('=').trim().equals(key, true) }
        ?.substringAfter('=')?.trim()?.replace("\\,", ",").orEmpty()

/** A name for one more key beside [taken]: release beside an upload key, else key, key-2… */
private fun nextAlias(taken: List<String>): String =
    freeAlias(if (taken.any { it.equals("upload", true) } && taken.none { it.equals("release", true) }) "release" else "key", taken)

/**
 * Makes a new keystore with one or more self-signed keys, like keytool -genkeypair, and saves it in
 * the vault. With [addTo], makes the keys inside that keystore instead, beside the keys it holds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeystoreCreateScreen(state: AppState, projectId: String = "", repo: String = "", addTo: String = "") {
    val target = remember(addTo) { state.vault.keystores.value.firstOrNull { it.id == addTo } }
    if (addTo.isNotEmpty() && target == null) { androidx.compose.runtime.LaunchedEffect(Unit) { state.pop() }; return }
    val taken = target?.aliases?.map { it.alias }.orEmpty()
    val subject = target?.aliases?.firstOrNull { it.isKey }?.cert?.subject.orEmpty()
    val projectName = state.vault.projects.value.firstOrNull { it.id == projectId }?.name
    var format by remember { mutableStateOf(target?.format ?: "PKCS12") }
    var type by remember { mutableStateOf(KeyType.RSA_2048) }
    var name by remember { mutableStateOf(projectName?.let { "$it upload key" } ?: "Upload key") }
    var alias by remember { mutableStateOf(if (target != null) nextAlias(taken) else "upload") }
    /** More keys made beside the first, with the same details. */
    val extra = remember { mutableStateListOf<String>() }
    var storePassword by remember { mutableStateOf(target?.storePassword ?: keystorePassword()) }
    var ownKeyPassword by remember { mutableStateOf(false) }
    var keyPassword by remember { mutableStateOf("") }
    var years by remember { mutableStateOf("25") }
    var commonName by remember { mutableStateOf(dnRaw(subject, "CN")) }
    var unit by remember { mutableStateOf(dnRaw(subject, "OU")) }
    var organization by remember { mutableStateOf(dnRaw(subject, "O")) }
    var locality by remember { mutableStateOf(dnRaw(subject, "L")) }
    var region by remember { mutableStateOf(dnRaw(subject, "ST")) }
    var country by remember { mutableStateOf(dnRaw(subject, "C")) }
    val busy = state.isRunning("keystore-create")
    var iconId by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val yearsN = years.toIntOrNull()
    val allAliases = listOf(alias) + extra
    fun aliasError(i: Int): String? {
        val a = allAliases[i].trim()
        return when {
            a.isEmpty() || !a.all { it.isLetterOrDigit() || it in "-_." } -> "Letters, digits, - _ and . only"
            taken.any { it.equals(a, true) } -> "The file already has $a"
            allAliases.take(i).any { it.trim().equals(a, true) } -> "Used above"
            else -> null
        }
    }
    val aliasOk = allAliases.indices.all { aliasError(it) == null }
    val countryOk = country.isBlank() || Regex("[A-Za-z]{2}").matches(country)
    val passwordOk = storePassword.length >= 6
    val keyPasswordOk = !ownKeyPassword || keyPassword.length >= 6
    val ready = name.isNotBlank() && aliasOk && passwordOk && keyPasswordOk && countryOk && yearsN != null && yearsN in 1..100 && commonName.isNotBlank() && !busy
    val ext = if (format == "JKS") "jks" else "p12"
    /** Follows the alias and format until the user types their own. */
    var customFileName by remember { mutableStateOf<String?>(null) }
    val fileName = customFileName ?: (alias.ifBlank { "upload" }.lowercase() + "-keystore.$ext")

    fun create() {
        failed = null
        val me = state.top
        val spec = NewKeystore(
            format, alias.trim(), storePassword, if (format == "JKS" && ownKeyPassword) keyPassword else "",
            type, yearsN ?: 25, commonName.trim(), unit.trim(), organization.trim(), locality.trim(), region.trim(), country.trim(),
            moreAliases = extra.map { it.trim() },
        )
        if (target != null) {
            state.run("keystore-create") {
                val newKeys = listOf(spec.copy(moreAliases = emptyList())) + spec.moreAliases.map { spec.copy(alias = it, moreAliases = emptyList()) }
                val updated = rebuildKeystore(target, listOf(target.source()), listOf(target.aliases), target.aliases.map { KeepAlias(0, it.alias) }, newKeys)
                if (updated == null) { failed = "Couldn't add the key. Nothing was changed."; state.say(state.appScope, failed!!); return@run }
                state.vault.saveKeystore(updated)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (state.top == me) state.pop()
                state.say(state.appScope, "Added ${newKeys.joinToString { it.alias }} · save the file to your computer too")
            }
            return
        }
        state.run("keystore-create") {
            // Key generation (RSA 4096 above all) takes a moment; keep the UI responsive.
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = KeystoreMaker.make(spec, nowMillis())
                    // Read it back the same way a picked file is read, so the item is complete and proven to open.
                    val names = listOf(spec.alias) + spec.moreAliases
                    bytes to KeystoreReader.read(bytes, spec.storePassword, names.flatMap { listOf(it.lowercase() to spec.keyPassword, it to spec.keyPassword) }.toMap())
                }
            }
            val (bytes, read) = result.getOrElse { failed = "Couldn't make the key: ${it.message ?: it::class.simpleName}"; state.say(state.appScope, failed!!); return@run }
            if (read !is KeystoreRead.Opened || read.needKeyPassword.isNotEmpty()) { failed = "The new keystore didn't open again, so it wasn't saved."; state.say(state.appScope, failed!!); return@run }
            val saved = state.vault.saveKeystore(
                KeystoreItem(
                    name = name.trim(), fileName = fileName.trim(), format = read.format, file = Vault.b64(bytes),
                    storePassword = storePassword, aliases = read.aliases, projectId = projectId,
                    repo = repo.ifEmpty { state.vault.projects.value.firstOrNull { it.id == projectId }?.let { ProjectTrees.repoFor(it, "", null) } ?: "" },
                    notes = "Made in Akashic Vault.", iconId = iconId, app = state.appFor(projectId, repo),
                )
            )
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (state.top == me) { state.pop(); state.push(Screen.KeystoreView(saved.id)) }
            state.say(state.appScope, "Made ${saved.name}")
        }
    }

    var more by remember { mutableStateOf(false) }
    val count = allAliases.size
    val action = if (target != null) (if (count == 1) "Add the key" else "Add $count keys") else (if (count == 1) "Make the key" else "Make $count keys")
    Page(bottomBar = {
        MainButton(if (busy) (if (count == 1) "Making the key…" else "Making the keys…") else action, Modifier.fillMaxWidth(), enabled = ready && (target != null || fileNameError(fileName) == null)) { create() }
    }) {
        TopBar({ state.pop() })
        if (target != null) {
            DetailHeader("Add a key", target.name, "Into ${target.fileName}, beside ${taken.joinToString()}", Tint.KEYSTORE) {
                HeaderTile(state, target.iconId, target.name, Tint.KEYSTORE, Icons.Rounded.VerifiedUser)
            }
        } else DetailHeader("New signing key", name.ifBlank { "Upload key" }, projectName?.let { "For $it" }, Tint.KEYSTORE) {
            HeaderTile(state, iconId, name.ifBlank { "Upload key" }, Tint.KEYSTORE, Icons.Rounded.VerifiedUser) { iconId = it }
        }
        failed?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.ErrorOutline) }

        // Who it's for: the only thing that has to be typed. The rarer certificate fields open with the arrow.
        Section("Certificate") { SectionAction(if (more) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, "More certificate details", Tint.KEYSTORE) { more = !more } }
        Group {
            row { FormField(Icons.Rounded.Person, Tint.KEYSTORE, "Your name or the app's", commonName, { commonName = it }) }
            row { FormField(Icons.Rounded.Business, Tint.KEYSTORE, "Organisation", organization, { organization = it }) }
            row { FormField(Icons.Rounded.Public, Tint.KEYSTORE, "Country code", country, { country = it.take(2) }, "IN", error = if (countryOk) null else "Two letters, like IN") }
            if (more) {
                row { FormField(Icons.Rounded.Groups, Tint.KEYSTORE, "Team (OU)", unit, { unit = it }) }
                row { FormField(Icons.Rounded.LocationCity, Tint.KEYSTORE, "City (L)", locality, { locality = it }) }
                row { FormField(Icons.Rounded.Map, Tint.KEYSTORE, "State (ST)", region, { region = it }) }
            }
        }

        Section("Key")
        Group {
            row { FormChoice(Icons.Rounded.Key, Tint.KEYSTORE, type.detail, KeyType.entries.map { it to it.label }, type) { type = it } }
            row {
                FormField(
                    Icons.Rounded.Event, Tint.KEYSTORE, "Valid for (years)", years, { years = it.filter(Char::isDigit).take(3) }, keyboardType = KeyboardType.Number,
                    error = if (yearsN != null && yearsN in 1..100) null else "1 to 100 years",
                )
            }
            row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.KEYSTORE, "Key alias", alias, { alias = it }, error = aliasError(0), mono = true) }
            extra.forEachIndexed { i, v ->
                row {
                    FormField(
                        Icons.AutoMirrored.Rounded.Label, Tint.KEYSTORE, "Another key's alias", v, { extra[i] = it }, error = aliasError(i + 1), mono = true,
                        trailing = { SectionAction(Icons.Rounded.RemoveCircleOutline, "Leave this key out", Tint.KEYSTORE) { extra.removeAt(i) } },
                    )
                }
            }
            row {
                LinkRow(Icons.Rounded.AddCircleOutline, Tint.KEYSTORE, "One more key", "In the same file, with the same details") {
                    extra += nextAlias(taken + allAliases)
                }
            }
            if (target == null) row {
                FormSecret(
                    Icons.Rounded.Lock, Tint.KEYSTORE, "Store password", storePassword, { storePassword = it }, error = if (passwordOk) null else "At least 6 characters",
                    trailing = { SectionAction(Icons.Rounded.Refresh, "Make a new password", Tint.KEYSTORE) { storePassword = keystorePassword() } },
                )
            }
            if (format == "JKS") row {
                FormToggle(Icons.Rounded.Key, Tint.KEYSTORE, "Own key password", ownKeyPassword) { on -> ownKeyPassword = on; if (on && keyPassword.isEmpty()) keyPassword = keystorePassword() }
            }
            if (format == "JKS" && ownKeyPassword) row {
                FormSecret(Icons.Rounded.Lock, Tint.KEYSTORE, "Key password", keyPassword, { keyPassword = it }, error = if (keyPasswordOk) null else "At least 6 characters")
            }
        }

        if (target == null) Section("File")
        if (target == null) Group {
            row { FormChoice(Icons.Rounded.SwapHoriz, Tint.KEYSTORE, "Format", KEYSTORE_FORMATS.map { it to if (it == "JKS") "JKS (.jks)" else "PKCS12 (.p12)" }, format) { format = it } }
            row { FormField(Icons.Rounded.Badge, Tint.KEYSTORE, "Name", name, { name = it }) }
            row { FormField(Icons.AutoMirrored.Rounded.InsertDriveFile, Tint.KEYSTORE, "File name", fileName, { customFileName = it }, error = fileNameError(fileName), mono = true, imeAction = androidx.compose.ui.text.input.ImeAction.Done) }
        }
    }
}
