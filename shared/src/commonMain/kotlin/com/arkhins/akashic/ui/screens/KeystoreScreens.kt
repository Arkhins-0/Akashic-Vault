package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.sinkAway
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.foundation.layout.heightIn
import com.arkhins.akashic.dev.Place
import com.arkhins.akashic.dev.ProfileInfo
import com.arkhins.akashic.dev.SigningFiles
import com.arkhins.akashic.dev.SigningKind
import com.arkhins.akashic.dev.isStore
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.ui.components.Brands
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.cardColor
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import com.arkhins.akashic.ui.components.IconChooserRow
import com.arkhins.akashic.ui.components.ItemIcon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.keystore.Expiry
import com.arkhins.akashic.keystore.KeepAlias
import com.arkhins.akashic.ui.components.SectionAction
import androidx.compose.material.icons.rounded.Add
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.keystore.base64SecretName
import com.arkhins.akashic.keystore.decodeBase64Loose
import com.arkhins.akashic.keystore.keystoreExtension
import com.arkhins.akashic.keystore.keystoreFormatOf
import com.arkhins.akashic.keystore.rebuildCommands
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.keystore.commonName
import com.arkhins.akashic.keystore.dnParts
import com.arkhins.akashic.keystore.detailsJson
import com.arkhins.akashic.keystore.keyName
import com.arkhins.akashic.keystore.signatureName
import com.arkhins.akashic.keystore.expiryOf
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.keystore.readableDn
import com.arkhins.akashic.keystore.relativeDays
import com.arkhins.akashic.platform.PickedFile
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.AllDetails
import com.arkhins.akashic.ui.components.FieldRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.StatStrip
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.FlatCard
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.vault.KeystoreAlias
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "JKS · 2 aliases · RSA 2048", for the list and the stat card. A certificate, key or profile says what it is first. */
fun KeystoreItem.summary(): String {
    val key = aliases.firstOrNull { it.isKey }?.cert?.publicKey ?: aliases.firstOrNull()?.cert?.publicKey
    return when (signing) {
        SigningKind.PROFILE -> listOfNotNull("Profile", info["kind"], info["appId"]).filter { it.isNotBlank() }.joinToString(" · ")
        SigningKind.APPLE_KEY -> listOfNotNull(signing.label, info["keyId"]).filter { it.isNotBlank() }.joinToString(" · ")
        SigningKind.APPLE_CERT, SigningKind.WINDOWS_CERT -> listOfNotNull(signing.label, if (aliases.isEmpty()) "not opened yet" else certKind(), key).joinToString(" · ")
        SigningKind.KEYSTORE -> listOfNotNull(format, if (aliases.isEmpty()) "not opened yet" else if (aliases.size == 1) "1 alias" else "${aliases.size} aliases", key).joinToString(" · ")
    }
}

/** What Apple issued a certificate for, from its name: "Apple Distribution", "Developer ID Application". Null when it doesn't say. */
fun KeystoreItem.certKind(): String? =
    aliases.firstOrNull { it.isKey }?.cert?.let { commonName(it.subject) }?.takeIf { ':' in it }?.substringBefore(':')?.trim()?.takeIf { it.isNotEmpty() && it.length <= 32 }

/** The picture of a signing file: the shield for a keystore, the maker's mark for a certificate, a key, a badge for a profile. */
fun KeystoreItem.symbol(): ImageVector = signing.icon()

fun SigningKind.icon(): ImageVector = when (this) {
    SigningKind.KEYSTORE -> Icons.Rounded.VerifiedUser
    SigningKind.APPLE_CERT -> Brands.Apple
    SigningKind.WINDOWS_CERT -> Brands.Windows
    SigningKind.APPLE_KEY -> Icons.Rounded.Key
    SigningKind.PROFILE -> Icons.Rounded.Badge
}

/**
 * The line about the soonest expiry, and whether it needs attention. Signing keys count first:
 * a trusted CA certificate running out matters less than the key itself.
 */
fun KeystoreItem.expiryLine(now: Long): Pair<String, Expiry>? {
    if (!isStore) {
        // A profile says its own end; a key file has none.
        val at = info["expires"]?.toLongOrNull() ?: return null
        val e = expiryOf(at, now)
        return when (e) {
            Expiry.EXPIRED -> "Expired ${formatDate(at)}" to e
            Expiry.SOON -> "Expires ${relativeDays(at, now)}, ${formatDate(at)}" to e
            Expiry.OK -> "Expires ${formatDate(at)}" to e
        }
    }
    val withCert = aliases.filter { it.cert != null }
    val pool = withCert.filter { it.isKey }.ifEmpty { withCert }
    val alias = pool.minByOrNull { it.cert!!.notAfter } ?: return null
    val at = alias.cert!!.notAfter
    val e = expiryOf(at, now)
    val who = if (aliases.size > 1) " · ${alias.alias}" else ""
    return when (e) {
        Expiry.EXPIRED -> "Expired ${formatDate(at)}$who" to e
        Expiry.SOON -> "Expires ${relativeDays(at, now)}, ${formatDate(at)}$who" to e
        Expiry.OK -> "Expires ${formatDate(at)}$who" to e
    }
}

/** What a .p12 can sign, for the choice on its page. */
internal val SIGNS = listOf("" to "Android", SigningFiles.APPLE to "Apple", SigningFiles.WINDOWS to "Windows")

/** Keys first, then trusted certificates, each by name. */
fun KeystoreItem.sortedAliases() = aliases.sortedWith(compareBy({ !it.isKey }, { it.alias.lowercase() }))

// ---- add ----

@Composable
fun KeystoreAddScreen(state: AppState, projectIdArg: String = "", repoArg: String = "", useArg: String = "") {
    var picked by remember { mutableStateOf<PickedFile?>(null) }
    /** What a certificate signs: "" an Android app, "apple" or "windows". Read from the file where it says. */
    var use by remember { mutableStateOf(useArg) }
    /** A file with no password to open: [SigningFiles.P8] or [SigningFiles.PROFILE]; "" for a keystore or certificate. */
    var plain by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf<ProfileInfo?>(null) }
    var keyId by remember { mutableStateOf("") }
    var issuerId by remember { mutableStateOf("") }
    var fileProblem by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    val keyPasswords = remember { mutableStateMapOf<String, String>() }
    /** The key passwords the last check used, to say which ones were wrong. */
    var tried by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var read by remember { mutableStateOf<KeystoreRead?>(null) }
    var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var pasting by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var pasteError by remember { mutableStateOf<String?>(null) }
    var iconId by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf(projectIdArg) }
    val projects by state.vault.projects.collectAsState()
    var repo by remember { mutableStateOf(repoArg.ifEmpty { projects.firstOrNull { it.id == projectIdArg }?.let { ProjectTrees.repoFor(it, "", null) } ?: "" }) }
    var choosingProject by remember { mutableStateOf(false) }
    /** The format to save in; null keeps the file as it is. */
    var saveAs by remember { mutableStateOf<String?>(null) }
    var converting by remember { mutableStateOf(false) }
    var convertFailed by remember { mutableStateOf(false) }
    /** Keep the file without opening it; its page can open it later. */
    var skipPassword by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun take(file: PickedFile) {
        fileProblem = null
        val isProfile = SigningFiles.isProfile(file.name, file.bytes)
        val p = if (isProfile) SigningFiles.readProfile(file.bytes) else null
        if (isProfile && p == null) { fileProblem = "That profile can't be read. Download it again from the Apple developer site."; return }
        picked = file
        read = null
        saveAs = null
        skipPassword = false
        keyPasswords.clear()
        profile = p
        plain = when { p != null -> SigningFiles.PROFILE; SigningFiles.isP8(file.name, file.bytes) -> SigningFiles.P8; else -> "" }
        when {
            p != null -> if (name.isBlank()) name = p.name
            plain == SigningFiles.P8 -> keyId = SigningFiles.p8KeyId(file.name)
            // A .jks only ever signs an Android app; a .pfx is how Windows names its certificates.
            file.name.endsWith(".jks", ignoreCase = true) || file.name.endsWith(".keystore", ignoreCase = true) -> use = ""
            file.name.endsWith(".pfx", ignoreCase = true) && use.isEmpty() -> use = SigningFiles.WINDOWS
        }
        if (name.isBlank()) name = file.name.substringBeforeLast('.').ifBlank { file.name }
        fileName = file.name
    }

    // A file picked while Android had stopped the app.
    LaunchedEffect(Unit) { state.takeRestoredFile()?.let(::take) }

    fun open() {
        val file = picked ?: return
        busy = true
        tried = keyPasswords.toMap()
        scope.launch {
            // PKCS12 runs a slow key derivation on purpose; keep it off the UI thread.
            val r = withContext(Dispatchers.Default) { KeystoreReader.read(file.bytes, password, keyPasswords.toMap()) }
            read = r
            busy = false
            if (r is KeystoreRead.Opened) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                // The first look inside: who the certificate was issued to says what it signs.
                if (tried.isEmpty()) use = if (r.format != "PKCS12") "" else SigningFiles.useOf(file.name, r.aliases).ifEmpty { use }
            }
        }
    }

    val r = read
    val opened = r as? KeystoreRead.Opened
        ?: picked?.takeIf { plain.isNotEmpty() }?.let { KeystoreRead.Opened(plain, emptyList(), emptyList()) }
        ?: picked?.takeIf { skipPassword }?.let { KeystoreRead.Opened(keystoreFormatOf(it.bytes), emptyList(), emptyList()) }
    val kind = when {
        plain == SigningFiles.P8 -> SigningKind.APPLE_KEY
        plain == SigningFiles.PROFILE -> SigningKind.PROFILE
        picked == null -> null
        opened?.format == "JKS" -> SigningKind.KEYSTORE
        use == SigningFiles.APPLE -> SigningKind.APPLE_CERT
        use == SigningFiles.WINDOWS -> SigningKind.WINDOWS_CERT
        else -> SigningKind.KEYSTORE
    }
    fun save() {
        val o = opened ?: return
        val file = picked ?: return
        val me = state.top
        state.run("keystore-save") {
            var bytes = file.bytes
            var result = o
            val to = saveAs
            if (plain.isEmpty() && use.isEmpty() && to != null && to != o.format) {
                converting = true
                val done = convertKeystore(file.bytes, password, keyPasswords.toMap(), to)
                converting = false
                if (done == null) { convertFailed = true; state.say(state.appScope, "Couldn't convert it. Check the key passwords"); return@run }
                bytes = done.first; result = done.second
            }
            val saved = state.vault.saveKeystore(
                KeystoreItem(
                    name = name.trim(), fileName = fileName.trim(), format = result.format, file = Vault.b64(bytes),
                    storePassword = if (skipPassword || plain.isNotEmpty()) "" else password, aliases = result.aliases, notes = notes.trim(), projectId = projectId, repo = if (projectId.isEmpty()) "" else repo, iconId = iconId, app = state.appFor(projectId, repo),
                    use = if (plain.isNotEmpty() || result.format != "PKCS12") "" else use,
                    info = when (plain) {
                        SigningFiles.PROFILE -> profile?.let(SigningFiles::profileInfo).orEmpty()
                        SigningFiles.P8 -> buildMap { if (keyId.isNotBlank()) put("keyId", keyId.trim()); if (issuerId.isNotBlank()) put("issuerId", issuerId.trim()) }
                        else -> emptyMap()
                    },
                )
            )
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (state.top == me) { state.pop(); state.push(Screen.KeystoreView(saved.id)) }
            state.say(state.appScope, "Saved ${saved.name}")
        }
    }

    val pick = { state.platform.pickFile { f -> if (f != null) take(f) } }
    val saving = converting || state.isRunning("keystore-save")
    Page(bottomBar = if (opened != null) ({ MainButton(if (saving) "Saving…" else "Save", Modifier.fillMaxWidth(), enabled = !saving && name.isNotBlank() && fileNameError(fileName) == null) { save() } }) else null) {
        TopBar({ state.pop() })
        DetailHeader(
            when (kind) {
                null -> "New signing file"; SigningKind.KEYSTORE -> "New keystore"; SigningKind.APPLE_CERT -> "New Apple certificate"
                SigningKind.WINDOWS_CERT -> "New Windows certificate"; SigningKind.APPLE_KEY -> "New App Store Connect key"; SigningKind.PROFILE -> "New provisioning profile"
            },
            name.ifBlank { kind?.label ?: "Signing file" },
            when {
                profile != null -> listOf(profile!!.kind, profile!!.appId).filter { it.isNotBlank() }.joinToString(" · ")
                plain == SigningFiles.P8 -> "Uploads builds to App Store Connect"
                opened != null -> if (skipPassword) "${opened.format} · not opened yet" else "${opened.format} · ${opened.aliases.joinToString { a -> a.alias }}"
                useArg == SigningFiles.APPLE -> "A .p12 certificate, a .p8 key or a profile"
                useArg == SigningFiles.WINDOWS -> "A .pfx or .p12 certificate"
                else -> "A keystore, certificate, key or profile"
            },
            Tint.KEYSTORE,
        ) { HeaderTile(state, iconId, name.ifBlank { kind?.label ?: "Signing file" }, Tint.KEYSTORE, (kind ?: SigningKind.KEYSTORE).icon()) { iconId = it } }

        // 1 · the file
        StepLabel(1, "The file", done = picked != null)
        val file = picked
        if (file == null) {
            QuickActions(Tint.KEYSTORE, listOfNotNull(
                QuickAction(
                    Icons.Rounded.FolderOpen, "Choose file",
                    when (useArg) { SigningFiles.APPLE -> ".p12, .p8 or profile"; SigningFiles.WINDOWS -> ".pfx or .p12"; else -> ".jks, .p12, .pfx, .p8, profile" },
                    Icons.Rounded.ChevronRight,
                ) { pick() },
                QuickAction(Icons.Rounded.ContentPaste, "Paste base64", "From a CI secret", Icons.Rounded.ChevronRight) { pasting = !pasting },
                // Only an Android keystore is made here; Apple and Windows certificates are issued to you.
                QuickAction(Icons.Rounded.AddCircleOutline, "New key", "Made here", Icons.Rounded.ChevronRight) {
                    state.pop(); state.push(Screen.KeystoreCreate(projectId, repo))
                }.takeIf { useArg.isEmpty() },
            ))
            fileProblem?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.ErrorOutline) }
            if (pasting) {
                Group(Modifier.padding(top = 8.dp)) {
                    row {
                        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(16.dp)) {
                            BareField(pasted, { pasted = it; pasteError = null }, "Base64 of the file", singleLine = false, maxLines = 8, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                        }
                    }
                }
                pasteError?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.ErrorOutline) }
                MainButton("Use this", FormPadding.sinkAway().fillMaxWidth().padding(top = 8.dp), enabled = pasted.isNotBlank()) {
                    val bytes = decodeBase64Loose(pasted)
                    if (bytes == null || bytes.size < 32) {
                        pasteError = "That isn't base64 of a signing file"
                    } else {
                        // The bytes say what it is; a secret carries no file name.
                        take(PickedFile(
                            when {
                                SigningFiles.isProfile("", bytes) -> "profile.mobileprovision"
                                SigningFiles.isP8("", bytes) -> "AuthKey.p8"
                                useArg == SigningFiles.WINDOWS && keystoreExtension(bytes) == "p12" -> "certificate.pfx"
                                useArg == SigningFiles.APPLE && keystoreExtension(bytes) == "p12" -> "certificate.p12"
                                else -> "keystore.${keystoreExtension(bytes)}"
                            },
                            bytes,
                        ))
                        if (picked != null) { pasting = false; pasted = "" } else pasteError = fileProblem
                    }
                }
            }
        } else {
            Group { row { LinkRow((kind ?: SigningKind.KEYSTORE).icon(), Tint.KEYSTORE, file.name, "${(file.bytes.size + 1023) / 1024} KB", onClick = { pick() }) } }
            fileProblem?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.ErrorOutline) }
        }

        // 2 · a profile says what it is for; a key file needs the two IDs Apple shows beside it
        val prof = profile
        if (file != null && prof != null) {
            StepLabel(2, "What it says", done = true)
            ProfileFacts(SigningFiles.profileInfo(prof), nowMillis(), null)
        } else if (file != null && plain == SigningFiles.P8) {
            StepLabel(2, "Its IDs", done = keyId.isNotBlank() && issuerId.isNotBlank())
            Group {
                row { FormField(Icons.Rounded.Key, Tint.KEYSTORE, "Key ID", keyId, { keyId = it }, "ABC123DEFG", mono = true) }
                row { FormField(Icons.Rounded.Badge, Tint.KEYSTORE, "Issuer ID", issuerId, { issuerId = it }, "On the same page as the key", mono = true) }
            }
        }

        // 2 · unlock it
        if (file != null && plain.isEmpty()) {
            StepLabel(2, "Unlock it", done = opened != null && opened.needKeyPassword.isEmpty())
            if (skipPassword) {
                Group { row { LinkRow(Icons.Rounded.Lock, Tint.KEYSTORE, "Saved locked", "Tap to enter the password now") { skipPassword = false } } }
            } else {
                Group {
                    row {
                        FormSecret(
                            Icons.Rounded.Lock, Tint.KEYSTORE, (if (use.isEmpty()) "Store password" else "Password") + if (opened != null) " · opened" else "",
                            password, { password = it; if (read is KeystoreRead.WrongPassword) read = null },
                            error = if (r is KeystoreRead.WrongPassword) "That password doesn't open this file" else null,
                            imeAction = ImeAction.Done, onDone = { open() },
                        )
                    }
                    opened?.needKeyPassword?.forEach { alias ->
                        row {
                            FormSecret(
                                Icons.Rounded.Key, Tint.KEYSTORE, "Key password for $alias", keyPasswords[alias] ?: "", { keyPasswords[alias] = it },
                                error = if (!tried[alias].isNullOrEmpty() && tried[alias] == keyPasswords[alias]) "That isn't this key's password" else null,
                                imeAction = ImeAction.Done, onDone = { open() },
                            )
                        }
                    }
                }
                if (r is KeystoreRead.Unreadable) SoftNote(r.message, Tint.DANGER, Icons.Rounded.ErrorOutline)
                if (opened == null) {
                    MainButton(if (busy) "Opening…" else "Open", FormPadding.sinkAway().fillMaxWidth().padding(top = 8.dp), enabled = !busy && password.isNotEmpty()) { open() }
                    TextButton({ skipPassword = true; read = null }, Modifier.padding(horizontal = 12.dp)) { Text("Save without the password") }
                } else if (opened.needKeyPassword.isNotEmpty()) {
                    MainButton(if (busy) "Checking…" else "Check key password", FormPadding.sinkAway().fillMaxWidth().padding(top = 8.dp), enabled = !busy && opened.needKeyPassword.any { !keyPasswords[it].isNullOrEmpty() }) { open() }
                }
            }
        }

        // 3 · name it
        if (opened != null) {
            StepLabel(3, "Name it", done = name.isNotBlank())
            Group {
                row {
                    FormField(Icons.Rounded.Badge, Tint.KEYSTORE, "Name", name, { name = it }, when (kind) {
                        SigningKind.APPLE_CERT -> "Distribution certificate"; SigningKind.WINDOWS_CERT -> "Code signing certificate"
                        SigningKind.APPLE_KEY -> "App Store Connect key"; SigningKind.PROFILE -> "App Store profile"; else -> "Play upload key"
                    })
                }
                // A .p12 is the same kind of file whoever it signs for; only its use differs.
                if (plain.isEmpty() && opened.format == "PKCS12") row {
                    FormChoice(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Signs", SIGNS, use) { u -> use = u; saveAs = null; convertFailed = false }
                }
                if (!skipPassword && plain.isEmpty() && use.isEmpty()) row {
                    FormChoice(
                        Icons.Rounded.SwapHoriz, Tint.KEYSTORE, "Save as",
                        KEYSTORE_FORMATS.map { it to (if (it == "JKS") "JKS (.jks)" else "PKCS12 (.p12)") + if (it == opened.format) " · now" else "" }, saveAs ?: opened.format,
                    ) { f ->
                        saveAs = f; convertFailed = false
                        fileName = if (f == opened.format) picked?.name ?: fileName else fileNameFor(fileName, f)
                    }
                }
                if (projects.isNotEmpty()) row {
                    val linked = projects.firstOrNull { it.id == projectId }
                    FormRow(Icons.Rounded.Folder, Tint.PROJECT, "Project", onClick = { choosingProject = true }) {
                        Text(
                            listOfNotNull(linked?.name, repo.substringAfter('/').takeIf { linked != null && it.isNotBlank() }).joinToString(" › ").ifBlank { "None" },
                            style = MaterialTheme.typography.bodyLarge, color = if (linked == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                row { FormField(Icons.AutoMirrored.Rounded.InsertDriveFile, Tint.KEYSTORE, "File name", fileName, { fileName = it }, error = fileNameError(fileName), mono = true) }
                row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
            }
            if (convertFailed) SoftNote("Couldn't convert it: a key didn't open with the passwords given. Save it as ${opened.format}, or check the key passwords.", Tint.DANGER, Icons.Rounded.ErrorOutline)
        }
        Spacer(Modifier.height(24.dp))
    }
    if (choosingProject) {
        ChoosePlaceSheet(projects, Place(projectId, repo), defaultRepo = { ProjectTrees.repoFor(it, "", null) }, onDismiss = { choosingProject = false }) { place ->
            projectId = place.projectId; repo = place.repo
        }
    }
}

/** A numbered step heading: a small circle with the number, or a tick once it's done. */
@Composable
internal fun StepLabel(n: Int, title: String, done: Boolean, tint: Tint = Tint.KEYSTORE) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 10.dp).sinkAway(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (done) tint.solid else c.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = Color.White)
            else Text("$n", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant)
    }
}

// ---- view ----

@Composable
fun KeystoreViewScreen(state: AppState, id: String) {
    val all by state.vault.keystores.collectAsState()
    val ks = all.firstOrNull { it.id == id }
    if (ks == null) { LaunchedEffect(Unit) { state.popIf(Screen.KeystoreView(id)) }; return }
    // A key file or a profile has nothing to unlock and no keys to pick: its own, shorter page.
    if (!ks.isStore) { SigningFileScreen(state, ks); return }
    val kind = ks.signing
    val android = kind == SigningKind.KEYSTORE
    val shown = remember(id) { mutableStateSetOf<String>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var changingFormat by remember { mutableStateOf(false) }
    var keysSheet by remember { mutableStateOf(false) }
    var takingOut by remember { mutableStateOf<KeystoreAlias?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val now = remember { nowMillis() }

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }
    fun toggle(key: String) { if (key in shown) shown.remove(key) else shown.add(key) }

    val keys = ks.sortedAliases().filter { it.isKey }
    val trusted = ks.sortedAliases().filter { !it.isKey }
    var chosen by remember(id) { mutableStateOf(keys.firstOrNull()?.alias ?: trusted.firstOrNull()?.alias) }
    val alias = ks.aliases.firstOrNull { it.alias == chosen } ?: keys.firstOrNull() ?: trusted.firstOrNull()
    val cert = alias?.cert
    val secretName = base64SecretName(ks.name)

    Page {
        TopBar(onBack = { state.pop() }) {
            state.platform.shareFile?.let { share -> ToolbarAction(Icons.Rounded.Share, "Share ${ks.fileName}") { share(ks.fileName, Vault.unb64(ks.file)) } }
            ToolbarAction(Icons.Rounded.Edit, "Edit details") { editing = true }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete", danger = true) { confirmDelete = true }
        }
        KeystoreHero(state, ks, alias, now) { if (ks.aliases.isNotEmpty()) changingFormat = true else state.say(scope, "Open it with its password first, then you can convert it") }

        val expiry = ks.expiryLine(now)
        if (expiry != null && expiry.second != Expiry.OK) {
            SoftNote(
                expiry.first + ". " + when {
                    !android -> if (expiry.second == Expiry.EXPIRED) "Ask for a new certificate." else "Renew it before then."
                    expiry.second == Expiry.EXPIRED -> "Make a new key for new work."
                    else -> "Plan a new key."
                },
                Tint.DANGER, Icons.Rounded.WarningAmber,
            )
        }

        PlaceRow(state, placeOf(state, ks), { ProjectTrees.repoFor(it, "", null) }, ks.id) { pl -> state.vault.saveKeystore(ks.copy(projectId = pl.projectId, repo = pl.repo, app = "")) }

        if (ks.aliases.isEmpty()) KeystoreUnlock(state, ks) { state.say(scope, "Opened ${ks.name}") }

        // Every key the file holds, one picked at a time; + makes a key here, brings keys in from a copy, or takes one out.
        // A certificate file holds the one key it was issued for; there is nothing to add to it.
        if (ks.aliases.isNotEmpty() && android) {
            Section(if (keys.size == 1) "Key in this file" else "Keys in this file") { SectionAction(Icons.Rounded.Add, "Add, bring in or take out keys", Tint.KEYSTORE) { keysSheet = true } }
            ChipRow(Modifier.padding(horizontal = 20.dp)) { keys.forEach { a -> Chip(a.alias, selected = a.alias == alias?.alias, onClick = { chosen = a.alias }) } }
        } else if (keys.size > 1) {
            Section("Certificates in this file")
            ChipRow(Modifier.padding(horizontal = 20.dp)) { keys.forEach { a -> Chip(a.cert?.let { commonName(it.subject) }?.ifBlank { null } ?: a.alias, selected = a.alias == alias?.alias, onClick = { chosen = a.alias }) } }
        }

        // What a build needs, together: the alias, both passwords, then the ready-made config.
        if (!android && ks.aliases.isNotEmpty()) {
            Section("Password")
            Group { row { FieldRow("Password", ks.storePassword, secret = true, shown = "store" in shown, onToggle = { toggle("store") }, icon = Icons.Rounded.Lock, tint = Tint.KEYSTORE) { copy("Password", ks.storePassword) } } }
            Spacer(Modifier.height(4.dp))
            QuickActions(Tint.KEYSTORE, listOf(
                QuickAction(Icons.Rounded.Save, "Save file", "${ks.fileName}, to this device", Icons.Rounded.Download) {
                    state.platform.saveFile(ks.fileName, Vault.unb64(ks.file)) { ok -> if (ok) state.say(scope, "Certificate saved") }
                },
            ))
        } else if (alias != null && alias.isKey) {
            Section("Sign your app")
            Group {
                row { FieldRow("Key alias", alias.alias, icon = Icons.Rounded.Badge, tint = Tint.KEYSTORE) { copy("Key alias", alias.alias) } }
                row { FieldRow("Store password", ks.storePassword, secret = true, shown = "store" in shown, onToggle = { toggle("store") }, icon = Icons.Rounded.Lock, tint = Tint.KEYSTORE) { copy("Store password", ks.storePassword) } }
                row {
                    if (alias.keyPassword.isNotEmpty()) FieldRow("Key password", alias.keyPassword, secret = true, shown = "key" in shown, onToggle = { toggle("key") }, icon = Icons.Rounded.Key, tint = Tint.KEYSTORE) { copy("Key password", alias.keyPassword) }
                    else FieldRow("Key password", "Same as store", icon = Icons.Rounded.Key, tint = Tint.KEYSTORE)
                }
            }
            Spacer(Modifier.height(4.dp))
            QuickActions(Tint.KEYSTORE, listOf(
                QuickAction(Icons.Rounded.Settings, "Gradle properties", "For keystore.properties", Icons.Rounded.ContentCopy) { copy("keystore.properties", signingProperties(ks, alias)) },
                QuickAction(Icons.Rounded.Save, "Save file", "${ks.fileName}, to this device", Icons.Rounded.Download) {
                    state.platform.saveFile(ks.fileName, Vault.unb64(ks.file)) { ok -> if (ok) state.say(scope, "Keystore saved") }
                },
            ))
        } else if (ks.aliases.isNotEmpty()) {
            Section("Passwords")
            Group { row { FieldRow("Store password", ks.storePassword, secret = true, shown = "store" in shown, onToggle = { toggle("store") }, icon = Icons.Rounded.Lock, tint = Tint.KEYSTORE) { copy("Store password", ks.storePassword) } } }
        }

        // Fingerprints go into the Firebase, Google Cloud and Play consoles, so they're whole and one tap to copy.
        if (cert != null) {
            Section("Fingerprints")
            Group {
                // Windows calls the SHA-1 the thumbprint, and signtool takes it without the colons.
                if (kind == SigningKind.WINDOWS_CERT) row {
                    val thumb = cert.sha1.filter { it.isLetterOrDigit() }.uppercase()
                    FieldRow("Thumbprint", thumb, mono = true, icon = Icons.Rounded.Fingerprint, tint = Tint.KEYSTORE) { copy("Thumbprint", thumb) }
                }
                row { FieldRow("SHA-1", cert.sha1, mono = true, icon = Icons.Rounded.Fingerprint, tint = Tint.KEYSTORE) { copy("SHA-1", cert.sha1) } }
                row { FieldRow("SHA-256", cert.sha256, mono = true, icon = Icons.Rounded.Fingerprint, tint = Tint.KEYSTORE) { copy("SHA-256", cert.sha256) } }
            }
        }

        if (!android) SigningCi(ks) { l, v -> copy(l, v) } else {
            Section("Use it in CI")
            QuickActions(Tint.KEYSTORE, listOf(
                QuickAction(Icons.Rounded.DataObject, "Copy base64", "For a secret named $secretName", Icons.Rounded.ContentCopy) { copy("Base64 · store it as $secretName", ks.file) },
                QuickAction(Icons.Rounded.Badge, "Secret name", secretName, Icons.Rounded.ContentCopy) { copy("Secret name", secretName) },
                QuickAction(Icons.Rounded.Terminal, "CI commands", "Rebuild ${ks.fileName} in a job", Icons.Rounded.ContentCopy) { copy("Rebuild commands", rebuildCommands(ks.fileName, secretName)) },
            ))
        }

        if (cert != null && alias != null) {
            Section(if (keys.size > 1) "Certificate · ${alias.alias}" else "Certificate")
            val selfSigned = cert.issuer == cert.subject
            StatTiles(listOf(
                Stat(Icons.Rounded.Key, Tint.KEYSTORE, cert.publicKey, "Key"),
                Stat(Icons.Rounded.Edit, Tint.CLOUD, signatureName(cert.signatureAlgorithm).substringBefore(" with"), "Signature"),
                Stat(Icons.Rounded.VerifiedUser, Tint.ENV, if (selfSigned) "Self-signed" else if (alias.chain.size > 1) "Chain of ${alias.chain.size}" else "Issued", "Issuer"),
            ), words = true)
            Group {
                row { FieldRow("Issued to", readableDn(cert.subject), icon = Icons.Rounded.Badge, tint = Tint.KEYSTORE) { copy("Issued to", readableDn(cert.subject)) } }
                if (!selfSigned) row { FieldRow("Issued by", readableDn(cert.issuer), icon = Icons.Rounded.VerifiedUser, tint = Tint.KEYSTORE) { copy("Issued by", readableDn(cert.issuer)) } }
                row { FieldRow("Serial number", cert.serial, mono = true, icon = Icons.Rounded.Numbers, tint = Tint.KEYSTORE) { copy("Serial number", cert.serial) } }
            }
        }

        if (trusted.isNotEmpty()) {
            Section("Trusted certificates")
            Group {
                trusted.forEach { t ->
                    row {
                        val c = t.cert
                        LinkRow(
                            Icons.Rounded.VerifiedUser, Tint.KEYSTORE, t.alias,
                            c?.let { "${commonName(it.subject).ifBlank { readableDn(it.subject) }} · until ${formatDate(it.notAfter)}" } ?: "No certificate",
                        )
                    }
                }
            }
        }

        if (ks.notes.isNotEmpty()) { Section("Notes"); NotesCard(ks.notes) }
        val details = remember(ks) { ks.detailsJson() }
        AllDetails(details, Tint.KEYSTORE) { l, v -> copy(l, v) }
        Spacer(Modifier.height(24.dp))
    }

    if (keysSheet) {
        KeystoreKeysSheet(state, ks, alias, onDismiss = { keysSheet = false }) { takingOut = it }
    }

    takingOut?.let { out ->
        ConfirmDelete(
            "Take ${out.alias} out of ${ks.fileName}?",
            "Apps signed with ${out.alias} can't be updated without it. Save the file first if this is your only copy of the key.",
            confirm = "Take out",
            onCancel = { takingOut = null },
        ) {
            takingOut = null
            state.run("keystore-takeout:${ks.id}") {
                val keep = ks.aliases.filter { it.alias != out.alias }.map { KeepAlias(0, it.alias) }
                val updated = rebuildKeystore(ks, listOf(ks.source()), listOf(ks.aliases), keep, emptyList())
                if (updated == null) { state.say(state.appScope, "Couldn't take it out. Nothing was changed"); return@run }
                state.vault.saveKeystore(updated)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                chosen = updated.aliases.firstOrNull { it.isKey }?.alias
                state.say(state.appScope, "Took out ${out.alias} · save the file to your computer too")
            }
        }
    }

    if (changingFormat) {
        KeystoreFormatSheet(state, ks, onDismiss = { changingFormat = false }) { f -> state.say(scope, "Now a $f file") }
    }

    if (editing) {
        KeystoreDetailsSheet(state, ks, onDismiss = { editing = false }) { changed ->
            state.vault.saveKeystore(changed)
            state.say(scope, "Saved")
        }
    }

    if (confirmDelete) {
        ConfirmDelete(
            "Delete ${ks.name}?",
            if (android) "The file and its passwords are removed from the vault. Save the file first if this is your only copy: a lost upload key can't be recovered."
            else "The file and its password are removed from the vault. Save the file first if this is your only copy.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${ks.name}")
        }
    }
}

/**
 * A keystore saved without its password: the file is kept, but its keys and certificate can't be read
 * until the store password is given. Opening it fills them in.
 */
@Composable
private fun KeystoreUnlock(state: AppState, ks: KeystoreItem, onOpened: () -> Unit) {
    var password by remember(ks.id) { mutableStateOf(ks.storePassword) }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun open() {
        busy = true; wrong = false; problem = null
        scope.launch {
            val r = withContext(Dispatchers.Default) { KeystoreReader.read(Vault.unb64(ks.file), password, emptyMap()) }
            busy = false
            when (r) {
                is KeystoreRead.Opened -> {
                    // Now that it is open, who it was issued to may say what it signs.
                    val use = if (r.format != "PKCS12") "" else ks.use.ifEmpty { SigningFiles.useOf(ks.fileName, r.aliases) }
                    state.vault.saveKeystore(ks.copy(storePassword = password, format = r.format, aliases = r.aliases, use = use)); onOpened()
                }
                KeystoreRead.WrongPassword -> wrong = true
                is KeystoreRead.Unreadable -> problem = r.message
            }
        }
    }
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val ready = !busy && password.isNotEmpty()
    Section("Locked")
    Group {
        row {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    FormSecret(
                        Icons.Rounded.Lock, Tint.KEYSTORE, if (ks.signing == SigningKind.KEYSTORE) "Store password" else "Password", password, { password = it; wrong = false },
                        error = if (wrong) "Wrong password" else null, imeAction = ImeAction.Done, onDone = { if (ready) open() },
                    )
                }
                // Open: a round button beside the password, in place of a wide one under it.
                Box(
                    Modifier.padding(end = 12.dp).size(48.dp).clip(CircleShape).background(if (ready) Tint.KEYSTORE.solid else c.surfaceContainerHigh)
                        .clickable(enabled = ready) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); open() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), color = c.onSurfaceVariant, strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.LockOpen, "Open", Modifier.size(22.dp), tint = if (ready) Color.White else c.outline)
                }
            }
        }
    }
    problem?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.ErrorOutline) }
}

/**
 * The top of a signing file's page: its tile, name and file, pills for what it is (a keystore's
 * format is a button that converts it), and a bar showing how much of its life has gone.
 */
@Composable
internal fun KeystoreHero(state: AppState, ks: KeystoreItem, alias: KeystoreAlias?, now: Long, onFormat: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val cert = alias?.cert
    val kind = ks.signing
    // A profile says when it was made and when it ends; a certificate carries both.
    val from = cert?.notBefore ?: ks.info["created"]?.toLongOrNull()
    val until = cert?.notAfter ?: ks.info["expires"]?.toLongOrNull()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).growIn().clip(RoundedCornerShape(26.dp)).background(cardColor()).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeaderTile(state, ks.iconId, ks.name, Tint.KEYSTORE, ks.symbol(), 68.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(kind.label, style = MaterialTheme.typography.labelLarge, color = Tint.KEYSTORE.ink)
                Text(ks.name, style = MaterialTheme.typography.headlineSmall, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(ks.fileName, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(16.dp))
        ChipRow {
            when (kind) {
                SigningKind.KEYSTORE -> {
                    // The format is a button: it says what the file is and offers to convert it.
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(Tint.KEYSTORE.soft).clickable(onClick = onFormat).padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(ks.format, style = MaterialTheme.typography.labelLarge, color = Tint.KEYSTORE.ink)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.SwapHoriz, "Change the format", Modifier.size(16.dp), tint = Tint.KEYSTORE.ink)
                    }
                    cert?.let { Chip(it.publicKey) }
                    Chip(if (ks.aliases.isEmpty()) "Not opened yet" else if (ks.aliases.size == 1) "1 alias" else "${ks.aliases.size} aliases")
                }
                SigningKind.APPLE_CERT, SigningKind.WINDOWS_CERT -> {
                    Chip(ks.certKind() ?: "PKCS12", Tint.KEYSTORE)
                    cert?.let { Chip(it.publicKey) }
                    if (ks.aliases.isEmpty()) Chip("Not opened yet")
                }
                SigningKind.PROFILE -> {
                    ks.info["kind"]?.let { Chip(it, Tint.KEYSTORE) }
                    ks.info["platforms"]?.let { Chip(it) }
                    ks.info["devices"]?.let { Chip(if (it == "1") "1 device" else "$it devices") }
                }
                SigningKind.APPLE_KEY -> {
                    Chip(ks.info["keyId"]?.let { "Key ID $it" } ?: "No key ID yet", Tint.KEYSTORE)
                    Chip("Does not expire")
                }
            }
        }
        if (until != null) {
            Spacer(Modifier.height(18.dp))
            val e = expiryOf(until, now)
            val tint = when (e) { Expiry.OK -> Tint.ENV; Expiry.SOON -> Tint.API; Expiry.EXPIRED -> Tint.DANGER }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (e == Expiry.EXPIRED) "Expired ${formatDate(until)}" else "Valid until ${formatDate(until)}",
                    style = MaterialTheme.typography.titleSmall, color = c.onSurface, modifier = Modifier.weight(1f),
                )
                Text(
                    if (e == Expiry.EXPIRED) relativeDays(until, now) else relativeDays(until, now).removePrefix("in ") + " left",
                    style = MaterialTheme.typography.labelLarge, color = tint.ink,
                )
            }
            if (from != null) {
                Spacer(Modifier.height(8.dp))
                val span = (until - from).coerceAtLeast(1)
                val gone = ((now - from).toFloat() / span).coerceIn(0.02f, 1f)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(c.surfaceContainerHighest)) {
                    Box(Modifier.fillMaxWidth(gone).height(8.dp).clip(RoundedCornerShape(50)).background(tint.solid))
                }
                Spacer(Modifier.height(6.dp))
                Text("Made ${formatDate(from)}", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
    }
}

/** The usual Android keystore.properties, read by the app's signingConfigs block. */
private fun signingProperties(ks: KeystoreItem, alias: KeystoreAlias) = buildString {
    appendLine("storeFile=${ks.fileName}")
    appendLine("storePassword=${ks.storePassword}")
    appendLine("keyAlias=${alias.alias}")
    appendLine("keyPassword=${alias.keyPassword.ifEmpty { ks.storePassword }}")
}

/** Null when [name] works as a file name on Android and Windows. */
fun fileNameError(name: String): String? {
    val n = name.trim()
    return when {
        n.isEmpty() -> "Give the file a name"
        n.any { it in "\\/:*?\"<>|" } -> "Leave out \\ / : * ? \" < > |"
        n.startsWith(".") -> "Start with a letter or digit"
        else -> null
    }
}

/**
 * Rename a signing file, its file name and its notes; say what a .p12 signs; give a key file the
 * two IDs Apple shows beside it. The file's contents don't change.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun KeystoreDetailsSheet(state: AppState, ks: KeystoreItem, onDismiss: () -> Unit, onSave: (KeystoreItem) -> Unit) {
    var name by remember { mutableStateOf(ks.name) }
    var iconId by remember { mutableStateOf(ks.iconId) }
    var fileName by remember { mutableStateOf(ks.fileName) }
    var notes by remember { mutableStateOf(ks.notes) }
    var use by remember { mutableStateOf(ks.use) }
    var keyId by remember { mutableStateOf(ks.info["keyId"].orEmpty()) }
    var issuerId by remember { mutableStateOf(ks.info["issuerId"].orEmpty()) }
    val isKey = ks.signing == SigningKind.APPLE_KEY
    val ext = ks.fileName.substringAfterLast('.', "").lowercase()
    val newExt = fileName.trim().substringAfterLast('.', "").lowercase()
    KitSheet("Edit details", Tint.KEYSTORE, Icons.Rounded.Edit, onDismiss) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The picture, changed here with the rest: the page itself only shows it.
            var picking by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { picking = true }.padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.arkhins.akashic.ui.components.ItemIcon(state, iconId, name.ifBlank { ks.name }, 48.dp, ks.symbol(), Tint.KEYSTORE)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text("Picture", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        if (iconId.isEmpty()) "Find a logo or upload one" else "Tap to change it",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (picking) com.arkhins.akashic.ui.components.IconSheet(state, iconId, name.ifBlank { ks.name }, ks.symbol(), { iconId = it }) { picking = false }
            VaultTextField(name, { name = it }, "Name")
            VaultTextField(fileName, { fileName = it }, "File name", error = fileNameError(fileName),
                supporting = if (ext.isNotEmpty() && newExt != ext) "Usually ends in .$ext" else null)
            if (isKey) {
                VaultTextField(keyId, { keyId = it }, "Key ID")
                VaultTextField(issuerId, { issuerId = it }, "Issuer ID", supporting = "On the same page as the key, in App Store Connect")
            }
            if (ks.isStore && ks.format == "PKCS12") {
                Text("Signs", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
                ChipRow { SIGNS.forEach { (id, label) -> Chip(label, selected = use == id, onClick = { use = id }) } }
            }
            VaultTextField(notes, { notes = it }, "Notes", singleLine = false, minLines = 2, imeAction = ImeAction.Default)
            Spacer(Modifier.height(8.dp))
            MainButton("Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank() && fileNameError(fileName) == null) {
                val info = if (!isKey) ks.info else buildMap {
                    putAll(ks.info - "keyId" - "issuerId")
                    if (keyId.isNotBlank()) put("keyId", keyId.trim())
                    if (issuerId.isNotBlank()) put("issuerId", issuerId.trim())
                }
                close { onSave(ks.copy(name = name.trim(), fileName = fileName.trim(), notes = notes.trim(), use = use, info = info, iconId = iconId)) }
            }
        }
    }
}
