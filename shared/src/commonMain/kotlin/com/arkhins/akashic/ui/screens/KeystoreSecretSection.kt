package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.dev.SigningKind
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.ui.components.SoftNote
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.FirebaseConfig
import com.arkhins.akashic.dev.KeystoreSecret
import com.arkhins.akashic.dev.fullPlace
import com.arkhins.akashic.dev.KeystoreSecrets
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.serviceLabel
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.keystore.keystoreExtension
import com.arkhins.akashic.keystore.keystoreFormatOf
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * On a set's page, for each secret that holds a keystore file: the saved keystore it's the same
 * file as, or a way to save it as one (reading the alias with the set's password key), and a way
 * to fill the secrets from a keystore already in the vault.
 */
@Composable
fun KeystoreSecretSection(state: AppState, set: EnvFile) {
    // Files known by their value, then names made for one that hold nothing yet.
    val found = remember(set.entries) { KeystoreSecrets.find(set.entries) + KeystoreSecrets.slots(set.entries) }
    if (found.isEmpty()) return
    val keystores by state.vault.keystores.collectAsState()
    found.forEach { secret -> OneKeystoreSecret(state, set, secret, keystores, found.size > 1) }
}

@Composable
private fun OneKeystoreSecret(state: AppState, set: EnvFile, secret: KeystoreSecret, keystores: List<KeystoreItem>, named: Boolean) {
    val scope = rememberCoroutineScope()
    val saving = state.isRunning("keystore-from-secret:${set.id}:${secret.fileKey}")
    var choosing by remember(secret.fileKey) { mutableStateOf(false) }
    /** The saved keystore and which of its keys to put in, waiting for the user's yes. */
    var replaceWith by remember(secret.fileKey) { mutableStateOf<Pair<KeystoreItem, String?>?>(null) }
    /** Only the name says keystore: nothing is in it yet. */
    val empty = secret.bytes.isEmpty()
    val match = remember(secret, keystores) { if (empty) null else KeystoreSecrets.match(secret, keystores) }
    val targets = listOfNotNull(secret.fileKey, secret.storePasswordKey, secret.aliasKey, secret.keyPasswordKey)
    val emptyBeside = KeystoreSecrets.emptyCompanions(set.entries, secret)
    /** This project's own keystores come first as the suggestion. */
    val mine = keystores.filter { it.signing == SigningKind.KEYSTORE && set.projectId.isNotEmpty() && it.projectId == set.projectId }

    /** Nothing to lose when every name is empty; otherwise ask before replacing. */
    fun use(ks: KeystoreItem, a: String?) {
        if (empty && emptyBeside.size == KeystoreSecrets.companions(secret).size) {
            state.vault.saveEnv(set.copy(entries = KeystoreSecrets.fill(set.entries, secret, ks, a)))
            state.say(scope, "Filled ${targets.size} from ${ks.name}")
        } else replaceWith = ks to a
    }
    val storePassword = secret.value(set.entries, secret.storePasswordKey)
    val aliasNow = secret.value(set.entries, secret.aliasKey)
    /** Every key in every saved keystore, each a choice of its own; a locked keystore is one choice. */
    val choices = keystores.filter { it.signing == SigningKind.KEYSTORE }.flatMap { ks -> ks.aliases.filter { it.isKey }.map { ks to it.alias }.ifEmpty { listOf(ks to null) } }

    fun saveAsKeystore() {
        if (saving) return
        val me = state.top
        state.run("keystore-from-secret:${set.id}:${secret.fileKey}") {
            val read = if (storePassword.isEmpty()) null else withContext(Dispatchers.Default) {
                val keyPassword = secret.value(set.entries, secret.keyPasswordKey)
                val alias = secret.value(set.entries, secret.aliasKey)
                KeystoreReader.read(secret.bytes, storePassword, if (alias.isNotEmpty() && keyPassword.isNotEmpty()) mapOf(alias to keyPassword) else emptyMap())
            }
            val opened = read as? KeystoreRead.Opened
            val repoName = set.project.substringAfterLast('/').ifBlank { "App" }
            val inRepo = set.projectId.isNotEmpty()
            val saved = state.vault.saveKeystore(
                KeystoreItem(
                    name = "$repoName signing key",
                    fileName = "${repoName.lowercase()}.${keystoreExtension(secret.bytes)}",
                    format = opened?.format ?: keystoreFormatOf(secret.bytes),
                    file = Vault.b64(secret.bytes),
                    storePassword = if (opened != null) storePassword else "",
                    aliases = opened?.aliases.orEmpty(),
                    notes = "From ${secret.fileKey} in ${set.project.ifBlank { set.serviceLabel }}",
                    projectId = set.projectId,
                    repo = if (!inRepo) "" else if (set.serviceKind == Service.GITHUB) set.project else set.repo,
                )
            )
            if (state.top == me) state.push(Screen.KeystoreView(saved.id))
            state.say(state.appScope, if (opened != null) "Saved ${saved.name}" else "Saved without opening it: enter its password on its page")
        }
    }

    Section(if (named) "Keystore · ${secret.fileKey}" else "Keystore")
    /** Another key or keystore could go in these secrets. */
    val canSwap = choices.any { (ks, a) -> !(ks.id == match?.id && (a == null || a == aliasNow)) }
    if (match != null) {
        // The keystore it is, and beside it a square to swap it for another saved key.
        WithSwap(Tint.KEYSTORE, "Use another saved key", if (canSwap) ({ choosing = true }) else null) {
            LinkRow(
                Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Same file as ${match.name}",
                "${match.format} · ${match.fileName}",
            ) { state.push(Screen.KeystoreView(match.id)) }
        }
    }
    if (empty) {
        // One row for the keystore to use, this project's first, and the square for any other.
        val names = if (targets.size == 1) secret.fileKey else "${targets.size} names"
        val suggested = mine.firstOrNull() ?: keystores.singleOrNull { it.signing == SigningKind.KEYSTORE }
        SoftNote("To check: ${secret.fileKey} has no keystore yet", Tint.DANGER, Icons.Rounded.ErrorOutline)
        Spacer(Modifier.height(8.dp))
        when {
            suggested != null -> WithSwap(Tint.KEYSTORE, "Choose another keystore", if (choices.size > 1) ({ choosing = true }) else null) {
                LinkRow(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Use ${suggested.name}", (if (suggested in mine) "This project's keystore fills $names" else "Fills $names"), value = "Fill") { use(suggested, null) }
            }
            choices.isNotEmpty() -> WithSwap(Tint.KEYSTORE, "", null) {
                LinkRow(Icons.Rounded.SyncAlt, Tint.KEYSTORE, "Choose a keystore", "Any saved keystore fills $names") { choosing = true }
            }
            else -> WithSwap(Tint.KEYSTORE, "", null) {
                LinkRow(Icons.Rounded.SaveAlt, Tint.KEYSTORE, "Add a keystore", "Save or make one, then fill $names from it") {
                    state.push(Screen.KeystoreAdd(set.projectId, if (set.projectId.isEmpty()) "" else if (set.serviceKind == Service.GITHUB) set.project else set.repo))
                }
            }
        }
    }
    if (!empty && match == null) {
        SoftNote("To check: this keystore isn't saved as a keystore file", Tint.DANGER, Icons.Rounded.ErrorOutline)
        Spacer(Modifier.height(8.dp))
    }
    QuickActions(Tint.KEYSTORE, buildList {
        if (empty) return@buildList
        if (match != null && match.aliases.isNotEmpty() && emptyBeside.isNotEmpty()) add(
            QuickAction(Icons.Rounded.VerifiedUser, if (emptyBeside.size == 1) "Fill 1 empty value" else "Fill ${emptyBeside.size} empty values",
                "${emptyBeside.joinToString(", ")} from ${match.name}", Icons.Rounded.ChevronRight) {
                state.vault.saveEnv(set.copy(entries = KeystoreSecrets.fillEmpty(set.entries, secret, match)))
                state.say(scope, "Filled from ${match.name}")
            }
        )
        if (match == null) add(
            QuickAction(
                Icons.Rounded.SaveAlt, if (saving) "Saving…" else "Save as keystore",
                if (secret.storePasswordKey != null) "Opens it with ${secret.storePasswordKey}, so its page shows the alias, certificate and fingerprints"
                else "Keeps the file; its page asks for the password when you want the details",
                Icons.Rounded.ChevronRight,
            ) { saveAsKeystore() }
        )
        if (match == null && canSwap) add(
            QuickAction(
                Icons.Rounded.SyncAlt, "Use saved key",
                (if (match != null && match.aliases.count { it.isKey } > 1) "Another key in ${match.name}, or another keystore" else "Put another keystore's file" + (if (secret.storePasswordKey != null || secret.aliasKey != null) ", password and alias" else "")) + " in these secrets",
                Icons.Rounded.ChevronRight,
            ) { choosing = true }
        )
    })

    if (choosing) {
        KitSheet("Use a saved keystore", Tint.KEYSTORE, Icons.Rounded.VerifiedUser, { choosing = false }) { close ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.forEach { (ks, a) ->
                    val inUse = ks.id == match?.id && (a == null || a == aliasNow)
                    val many = ks.aliases.count { it.isKey } > 1
                    ChoiceRow(
                        if (many && a != null) "${ks.name} · $a" else ks.name,
                        listOfNotNull(ks.format, a?.let { "alias $it" } ?: "not opened yet", "in use".takeIf { inUse }).joinToString(" · "),
                        inUse, Tint.KEYSTORE, icon = Icons.Rounded.VerifiedUser,
                    ) { if (!inUse) close { use(ks, a) } }
                }
            }
        }
    }

    replaceWith?.let { (ks, a) ->
        val changed = listOfNotNull(secret.fileKey, secret.storePasswordKey, secret.aliasKey, secret.keyPasswordKey)
        ConfirmDelete(
            "Use ${ks.name}${a?.let { " · $it" }.orEmpty()}?",
            "${changed.joinToString(", ")} get ${ks.name}'s values. The old ones are replaced here only; GitHub keeps them until you push.",
            confirm = "Replace",
            onCancel = { replaceWith = null },
        ) {
            state.vault.saveEnv(set.copy(entries = KeystoreSecrets.fill(set.entries, secret, ks, a)))
            replaceWith = null
            state.say(scope, "Filled from ${ks.name}${a?.let { " · $it" }.orEmpty()}")
        }
    }
}

/**
 * After [fileKey] was changed to hold a different keystore: offers to bring the store password,
 * alias and key password beside it up to date, in each set of [setIds] that has them. From a
 * saved keystore with the same file when there is one, otherwise by opening the new file.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun KeystoreFollowUp(state: AppState, setIds: List<String>, fileKey: String, onDone: () -> Unit) {
    val envs by state.vault.envFiles.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val sets = setIds.mapNotNull { id -> envs.firstOrNull { it.id == id } }
    val first = sets.firstOrNull()
    val secret = remember(first?.entries) { first?.let { s -> KeystoreSecrets.find(s.entries).firstOrNull { it.fileKey == fileKey } } }
    if (first == null || secret == null || KeystoreSecrets.companions(secret).isEmpty()) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onDone() }
        return
    }
    val match = remember(secret, keystores) { KeystoreSecrets.match(secret, keystores)?.takeIf { it.aliases.isNotEmpty() } }
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf(secret.value(first.entries, secret.storePasswordKey)) }
    var opened by remember { mutableStateOf<KeystoreRead.Opened?>(null) }
    var wrong by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var alias by remember { mutableStateOf("") }
    var keyPassword by remember { mutableStateOf("") }
    val companions = KeystoreSecrets.companions(secret)

    fun apply(store: String, a: String, keyPw: String) {
        sets.forEach { s ->
            val here = KeystoreSecrets.find(s.entries).firstOrNull { it.fileKey == fileKey } ?: return@forEach
            state.vault.saveEnv(s.copy(entries = KeystoreSecrets.fillValues(s.entries, here, store, a, keyPw)))
        }
        state.say(scope, "Updated ${companions.joinToString(", ")}")
    }

    fun open() {
        busy = true; wrong = false; problem = null
        scope.launch {
            val r = withContext(Dispatchers.Default) { KeystoreReader.read(secret.bytes, password, if (alias.isNotEmpty() && keyPassword.isNotEmpty()) mapOf(alias to keyPassword) else emptyMap()) }
            busy = false
            when (r) {
                is KeystoreRead.Opened -> { opened = r; if (alias.isEmpty()) alias = r.aliases.firstOrNull { it.isKey }?.alias ?: r.aliases.firstOrNull()?.alias.orEmpty() }
                KeystoreRead.WrongPassword -> wrong = true
                is KeystoreRead.Unreadable -> problem = r.message
            }
        }
    }

    KitSheet("Update the other values?", Tint.KEYSTORE, Icons.Rounded.VerifiedUser, onDone) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.Text(
                "$fileKey now holds a different keystore. ${companions.joinToString(", ")} still have the old one's values.",
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (match != null) {
                val key = match.aliases.firstOrNull { it.isKey } ?: match.aliases.first()
                ChoiceRow(match.name, "Same file · alias ${key.alias}", true, Tint.KEYSTORE, icon = Icons.Rounded.VerifiedUser) {}
                MainButton("Use ${match.name}'s password and alias", Modifier.fillMaxWidth()) {
                    close { apply(match.storePassword, key.alias, key.keyPassword.ifEmpty { match.storePassword }) }
                }
            } else {
                val o = opened
                PasswordField(
                    password, { password = it; wrong = false; opened = null }, "Store password of the new file",
                    error = if (wrong) "That password doesn't open it" else null,
                    supporting = if (o != null) "Opened · ${o.format}" else null,
                    onDone = { if (password.isNotEmpty()) open() },
                )
                problem?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.ErrorOutline) }
                if (o == null) {
                    MainButton(if (busy) "Opening…" else "Open it", Modifier.fillMaxWidth(), enabled = !busy && password.isNotEmpty()) { open() }
                } else {
                    val keys = o.aliases.filter { it.isKey }.ifEmpty { o.aliases }
                    if (keys.size > 1) {
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            keys.forEach { k -> com.arkhins.akashic.ui.components.Chip(k.alias, Tint.KEYSTORE, selected = alias == k.alias, onClick = { alias = k.alias }) }
                        }
                    } else {
                        ChoiceRow(alias, "The key in this file", true, Tint.KEYSTORE, icon = Icons.Rounded.VerifiedUser) {}
                    }
                    val needsOwn = alias in o.needKeyPassword
                    if (needsOwn && secret.keyPasswordKey != null) {
                        PasswordField(keyPassword, { keyPassword = it }, "Key password for $alias")
                    }
                    MainButton("Update ${companions.size} values", Modifier.fillMaxWidth(), enabled = !needsOwn || keyPassword.isNotEmpty() || secret.keyPasswordKey == null) {
                        close { apply(password, alias, if (needsOwn) keyPassword else password) }
                    }
                }
            }
            androidx.compose.material3.TextButton({ close {} }, Modifier.fillMaxWidth()) { androidx.compose.material3.Text("Leave them as they are") }
        }
    }
}

/** A card for the thing in use, and beside it a square to swap it for another; no square without [onSwap]. */
@Composable
private fun WithSwap(tint: Tint, label: String, onSwap: (() -> Unit)?, card: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(cardColor()), contentAlignment = Alignment.CenterStart) { card() }
        if (onSwap != null) Box(
            Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(20.dp)).background(cardColor()).clickable(onClick = onSwap),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.SyncAlt, label, Modifier.size(24.dp), tint = tint.ink) }
    }
}

/**
 * On a set's page, for each empty name made for a google-services.json: one row to fill it from
 * this project's Firebase Android set, and a square to pick another set that keeps the file.
 */
@Composable
fun GoogleServicesSection(state: AppState, set: EnvFile) {
    val slots = remember(set.entries) { com.arkhins.akashic.dev.GoogleServicesSecrets.slots(set.entries) }
    if (slots.isEmpty()) return
    val envs by state.vault.envFiles.collectAsState()
    val scope = rememberCoroutineScope()
    val sources = remember(envs, set.projectId) { com.arkhins.akashic.dev.GoogleServicesSecrets.sources(envs.filter { it.id != set.id }, set.projectId) }
    /** The name whose file is being chosen from the list of every source. */
    var choosingFor by remember { mutableStateOf<String?>(null) }
    fun fill(key: String, from: EnvFile) {
        state.vault.saveEnv(set.copy(entries = com.arkhins.akashic.dev.GoogleServicesSecrets.fill(set.entries, key, from)))
        state.say(scope, "Filled $key")
    }
    fun note(from: EnvFile, key: String) =
        (if (com.arkhins.akashic.dev.GoogleServicesSecrets.wantsBase64(key)) "As base64" else "As the file") + if (FirebaseConfig.isGoogleServices(from.source)) "" else " · made from its values"
    slots.forEach { key ->
        Section(if (slots.size > 1) "google-services.json · $key" else "google-services.json")
        val suggested = sources.firstOrNull()
        if (suggested == null) {
            SoftNote("None saved yet. Add the file to a Firebase Android config, then fill $key from it", Tint.FIREBASE, Icons.Rounded.ErrorOutline)
            return@forEach
        }
        val own = set.projectId.isNotEmpty() && suggested.projectId == set.projectId
        SoftNote("To check: $key has no file yet", Tint.DANGER, Icons.Rounded.ErrorOutline)
        Spacer(Modifier.height(8.dp))
        WithSwap(Tint.FIREBASE, "Choose another Firebase config", if (sources.size > 1) ({ choosingFor = key }) else null) {
            LinkRow(Icons.Rounded.SaveAlt, Tint.FIREBASE, "Use ${suggested.project.ifBlank { suggested.fullPlace() }}",
                (if (own) "This project's Firebase · " else "") + note(suggested, key), value = "Fill") { fill(key, suggested) }
        }
    }
    choosingFor?.let { key ->
        KitSheet("Choose a google-services.json", Tint.FIREBASE, Icons.Rounded.SaveAlt, { choosingFor = null }) { close ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sources.forEach { from ->
                    val own = set.projectId.isNotEmpty() && from.projectId == set.projectId
                    ChoiceRow(from.fullPlace(), (if (own) "This project's Firebase · " else "") + note(from, key), false, Tint.FIREBASE, icon = Icons.Rounded.SaveAlt) { close { fill(key, from) } }
                }
            }
        }
    }
}
