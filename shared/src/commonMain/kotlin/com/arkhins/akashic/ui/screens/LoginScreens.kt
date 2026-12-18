package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.heightIn
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.FieldRow
import androidx.compose.foundation.background

import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.softCard
import androidx.compose.foundation.clickable

import com.arkhins.akashic.ui.components.IconChooserRow
import com.arkhins.akashic.ui.components.ItemIcon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.logins.GeneratorOptions
import com.arkhins.akashic.logins.LoginImport
import com.arkhins.akashic.logins.PasswordGenerator
import com.arkhins.akashic.logins.strengthLabel
import com.arkhins.akashic.otp.Base32
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.otp.OtpUri
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.FlatCard
import com.arkhins.akashic.ui.components.InitialTile
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.Sites
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Fingerprint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The 2FA key attached to a login, as an entry the code generator can use. */
private fun LoginItem.otpDraft(): OtpDraft? {
    val t = totp.trim()
    if (t.isEmpty()) return null
    return OtpUri.parse(t) ?: if (Base32.isValid(t)) OtpDraft(name, username, t) else null
}

/** A search box on a card: no outline until it has focus. */
@Composable
fun SearchField(query: String, placeholder: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
    val c = MaterialTheme.colorScheme
    val card = com.arkhins.akashic.ui.components.cardColor()
    OutlinedTextField(
        query, onChange,
        placeholder = { Text(placeholder, color = c.onSurfaceVariant) },
        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.onSurfaceVariant) },
        trailingIcon = if (query.isNotEmpty()) { { IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, "Clear") } } } else null,
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedBorderColor = c.primary.copy(alpha = 0.6f),
            unfocusedContainerColor = card,
            focusedContainerColor = card,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * A search field with square tiles beside it (a tab's actions), the tiles as tall as the field.
 * [actions] holds [SearchSquare]s.
 */
@Composable
fun SearchRow(query: String, placeholder: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), actions: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { SearchField(query, placeholder, onChange, Modifier) }
        actions()
    }
}

/** A 54dp square action beside a search field: the card fill, or the main colour when [main]; [dot] marks something new. */
@Composable
fun SearchSquare(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, main: Boolean = false, tint: com.arkhins.akashic.ui.components.Tint? = null, dot: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(54.dp).clip(RoundedCornerShape(16.dp))
            .background(if (main) c.primary else com.arkhins.akashic.ui.components.cardColor())
            .clickable { haptics.performHapticFeedback(if (main) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(24.dp), tint = when { main -> c.onPrimary; tint != null -> tint.ink; else -> c.onSurface })
        if (dot) Box(
            Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).size(10.dp)
                .clip(CircleShape).background(com.arkhins.akashic.ui.components.cardColor()).padding(2.dp)
                .clip(CircleShape).background(com.arkhins.akashic.ui.components.Tint.DANGER.color),
        )
    }
}

@Composable
fun AddFab(text: String, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    // Rides just above the floating tab bar, and drops to the foot when the bar slides away.
    val bar = com.arkhins.akashic.ui.components.LocalBar.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val nav = androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density).toFloat()
    val lift by androidx.compose.animation.core.animateDpAsState(
        with(density) { maxOf(bar?.shownHeight ?: 0f, nav).toDp() }, androidx.compose.animation.core.tween(320),
    )
    ExtendedFloatingActionButton(
        onClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        icon = { Icon(Icons.Rounded.Add, null) },
        text = { Text(text, style = MaterialTheme.typography.titleSmall) },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(18.dp),
        elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
        modifier = modifier.padding(bottom = lift).padding(horizontal = 20.dp, vertical = 14.dp),
    )
}

@Composable
fun LoginDetailScreen(state: AppState, id: String) {
    val logins by state.vault.logins.collectAsState()
    val l = logins.firstOrNull { it.id == id }
    if (l == null) { LaunchedEffect(Unit) { state.popIf(Screen.LoginDetail(id)) }; return }
    var showPassword by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var dropping by remember { mutableStateOf<com.arkhins.akashic.vault.Passkey?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    val reuse = remember(logins, id) { Sites.reuse(logins)[id] }
    val prefs by state.vault.prefs.collectAsState()
    val leak = remember(prefs.leaked, l.password) { com.arkhins.akashic.vault.LeakCheck.standing(listOf(l), prefs.leaked)[l.id] }
    var showHistory by remember { mutableStateOf(false) }
    var showReuse by remember { mutableStateOf(false) }
    var codeInfo by remember { mutableStateOf(false) }
    val draft = l.otpDraft()
    var now by remember { mutableLongStateOf(nowMillis()) }
    if (draft != null) LaunchedEffect(Unit) { while (true) { now = nowMillis(); delay(500) } }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Edit, "Edit login") { state.push(Screen.LoginEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete login", danger = true) { confirmDelete = true }
        }
        // A login with 2FA opens on its code, as the Codes tab shows it; the rest on their header.
        if (draft == null) DetailHeader("Login", l.title, Sites.places(l).joinToString(" · ").ifBlank { null }, Tint.LOGIN) {
            HeaderTile(state, l.iconId, l.title, Tint.LOGIN, null)
        } else {
            val entry = remember(draft, id) { draft.toEntry("login-$id", 0) }
            val codes by state.vault.entries.collectAsState()
            LoginCodeCard(
                state, l.title, (listOf(l.username) + Sites.places(l)).filter { it.isNotBlank() }.joinToString(" · "), l.iconId, entry, now,
                onCopy = { code -> copy("Code", code) },
                onOpen = {
                    // The same key on the Codes tab opens its page; a code kept only here shows what it is made of.
                    val key = Base32.normalize(entry.secret)
                    val match = codes.firstOrNull { runCatching { Base32.normalize(it.secret) }.getOrNull() == key }
                    if (match != null) state.push(Screen.CodeView(match.id)) else codeInfo = true
                },
            )
        }
        leak?.let { n ->
            Group { row { LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, "This password is in known leaks", "It was ${leakTimes(n)}. Change it on the site", danger = true) } }
        }
        reuse?.let { r ->
            Group { row { LinkRow(Icons.Rounded.WarningAmber, Tint.API, reuseTitle(r), onClick = { showReuse = true }) } }
        }
        Section("Sign in")
        Group {
            if (l.username.isNotEmpty()) row { FieldRow("Username", l.username, icon = Icons.Rounded.Person, tint = Tint.LOGIN) { copy("Username", l.username) } }
            if (l.password.isNotEmpty()) row {
                FieldRow("Password · ${strengthLabel(l.password).first}", l.password, secret = true, shown = showPassword, onToggle = { showPassword = !showPassword }, icon = Icons.Rounded.Lock, tint = Tint.LOGIN) { copy("Password", l.password) }
            }
            if (l.url.isNotEmpty()) row { FieldRow("Website", l.url, icon = Icons.Rounded.Language, tint = Tint.LOGIN) { copy("Website", l.url) } }
            l.moreUrls.forEach { u -> row { FieldRow("Also at", u, icon = Icons.Rounded.Language, tint = Tint.LOGIN) { copy("Website", u) } } }
            l.passkeys.forEach { pk ->
                row {
                    LinkRow(Icons.Rounded.Fingerprint, Tint.LOGIN, "Passkey in Akashic", "${pk.rpId} \u00b7 made ${com.arkhins.akashic.keystore.formatDate(pk.createdAt)}") { dropping = pk }
                }
            }
            if (l.passkey && l.passkeys.isEmpty()) row { LinkRow(Icons.Rounded.Fingerprint, Tint.LOGIN, "Has a passkey") }
            if (l.history.isNotEmpty()) row { LinkRow(androidx.compose.material.icons.Icons.Rounded.History, Tint.LOGIN, "Previous passwords", value = "${l.history.size}") { showHistory = true } }
        }
        if (l.notes.isNotEmpty()) { Section("Notes"); NotesCard(l.notes) }
    }

    if (showReuse) ReuseSheet(state, l, logins) { showReuse = false }
    if (showHistory) com.arkhins.akashic.ui.components.KitSheet(
        "Previous passwords", Tint.LOGIN, androidx.compose.material.icons.Icons.Rounded.History, { showHistory = false }, subtitle = l.title,
        actions = {
            ToolbarAction(androidx.compose.material.icons.Icons.Rounded.DeleteSweep, "Forget them", danger = true) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                state.vault.saveLogin(l.copy(history = emptyList()))
                showHistory = false
                state.say(scope, "Previous passwords forgotten")
            }
        },
    ) { _ ->
        var open by remember { mutableStateOf(-1) }
        l.history.forEachIndexed { i, old ->
            FieldRow(
                "Until ${com.arkhins.akashic.keystore.formatDate(old.changedAt)}", old.value, secret = true, shown = open == i,
                onToggle = { open = if (open == i) -1 else i }, icon = Icons.Rounded.Lock, tint = Tint.LOGIN,
            ) { copy("Password", old.value) }
        }
    }
    if (codeInfo && draft != null) LoginCodeSheet(l.title, draft.toEntry("login-$id", 0)) { codeInfo = false }
    dropping?.let { pk ->
        ConfirmDelete(
            title = "Delete this passkey?",
            body = "You can't sign in to ${pk.rpId} with it any more. Add another passkey on the site before deleting this one.",
            onCancel = { dropping = null },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val left = l.passkeys.filter { it.credentialId != pk.credentialId }
            state.vault.saveLogin(l.copy(passkeys = left, passkey = left.isNotEmpty() || l.passkey))
            dropping = null
            state.say(scope, "Passkey deleted")
        }
    }
    if (confirmDelete) {
        ConfirmDelete(
            title = "Delete ${l.title}?",
            body = "The username and password are removed from this device. The account itself isn't changed.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${l.title}")
        }
    }
}

private fun copyIcon(): @Composable () -> Unit = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) }

@Composable
fun ConfirmDelete(title: String, body: String, confirm: String = "Delete", typed: String? = null, onCancel: () -> Unit, onConfirm: () -> Unit) {
    com.arkhins.akashic.ui.components.ConfirmSheet(title, body, confirm, Icons.Rounded.DeleteOutline, danger = true, typed = typed, onCancel = onCancel, onConfirm = onConfirm)
}

@Composable
fun LoginEditScreen(state: AppState, id: String?, startUrl: String = "", startName: String = "") {
    val existing = id?.let { i -> state.vault.logins.value.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(existing?.name ?: startName) }
    var url by remember { mutableStateOf(existing?.url ?: startUrl) }
    // The same account's other addresses, one a line.
    var more by remember { mutableStateOf(existing?.moreUrls?.joinToString("\n") ?: "") }
    var showMore by remember { mutableStateOf(more.isNotBlank()) }
    var passkey by remember { mutableStateOf(existing?.passkey ?: false) }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var password by remember { mutableStateOf(existing?.password ?: "") }
    var totp by remember { mutableStateOf(existing?.totp ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    var showGenerator by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val totpError = totp.trim().takeIf { it.isNotEmpty() }?.let {
        if (OtpUri.parse(it) == null && !Base32.isValid(it)) "Paste the setup key or an otpauth:// link" else null
    }
    val canSave = (name.isNotBlank() || url.isNotBlank()) && (username.isNotBlank() || password.isNotEmpty()) && totpError == null
    val strength = strengthLabel(password).first

    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.saveLogin(
            (existing ?: LoginItem(name = "")).copy(
                name = name.trim(), url = url.trim(), username = username.trim(), password = password, totp = totp.trim(), notes = notes.trim(), iconId = iconId,
                moreUrls = more.lines().map { it.trim() }.filter { it.isNotEmpty() && it != url.trim() }.distinct(), passkey = passkey,
            ),
        )
        if (saved.iconId.isEmpty()) state.fetchSiteIcon(saved.id)
        state.pop()
        if (existing == null) state.push(Screen.LoginDetail(saved.id))
        state.say(scope, "Saved")
    }

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() })
        val title = LoginItem(name = name.trim(), url = url.trim()).title
        DetailHeader(if (existing == null) "New login" else "Edit login", title.ifBlank { "Login" }, username.trim().ifBlank { null }, Tint.LOGIN) {
            HeaderTile(state, iconId, title.ifBlank { "?" }, Tint.LOGIN, null) { iconId = it }
        }
        Group {
            row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.LOGIN, "Name", name, { name = it }, "GitHub", capitalize = true) }
            row {
                FormField(
                    Icons.Rounded.Language, Tint.LOGIN, "Website", url, { url = it }, "github.com", keyboardType = KeyboardType.Uri,
                    trailing = if (showMore) null else { { SectionAction(Icons.Rounded.Add, "Another address", Tint.LOGIN) { showMore = true } } },
                )
            }
            if (showMore) row { FormField(Icons.Rounded.Link, Tint.LOGIN, "Other addresses", more, { more = it }, "One a line", keyboardType = KeyboardType.Uri, singleLine = false) }
        }
        Section("Sign in")
        Group {
            row { FormField(Icons.Rounded.Person, Tint.LOGIN, "Username or email", username, { username = it }, keyboardType = KeyboardType.Email) }
            row {
                FormSecret(
                    Icons.Rounded.Lock, Tint.LOGIN, if (strength.isEmpty()) "Password" else "Password · $strength", password, { password = it },
                    trailing = { SectionAction(Icons.Rounded.AutoAwesome, "Make a strong password", Tint.LOGIN) { showGenerator = !showGenerator } },
                )
            }
            if (showGenerator) row { Generator { password = it; showGenerator = false; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
        }
        Section("More")
        Group {
            row { FormField(Icons.Rounded.Pin, Tint.CODE, "2FA key", totp, { totp = it.trim() }, "Setup key or otpauth:// link", error = totpError) }
            row { FormToggle(Icons.Rounded.Fingerprint, Tint.LOGIN, "Has a passkey", passkey) { passkey = it } }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
    }
}

/** A random password with its length and what goes into it; the tick uses it. */
@Composable
private fun Generator(onUse: (String) -> Unit) {
    var opts by remember { mutableStateOf(GeneratorOptions()) }
    var generated by remember(opts) { mutableStateOf(PasswordGenerator.generate(opts)) }
    val bits = PasswordGenerator.bits(opts)
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                generated,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                color = Tint.LOGIN.ink, modifier = Modifier.weight(1f),
            )
            SectionAction(Icons.Rounded.Refresh, "Make another", Tint.LOGIN) { generated = PasswordGenerator.generate(opts) }
            SectionAction(Icons.Rounded.Check, "Use this password", Tint.LOGIN) { onUse(generated) }
        }
        LinearProgressIndicator(
            progress = { (bits / 128f).coerceIn(0.05f, 1f) },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = if (bits < 60) c.error else if (bits < 80) c.tertiary else Tint.LOGIN.color,
            trackColor = c.surfaceContainerHighest, gapSize = 0.dp, drawStopIndicator = {},
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${opts.length}", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, modifier = Modifier.padding(end = 10.dp))
            Slider(opts.length.toFloat(), { opts = opts.copy(length = it.toInt()) }, valueRange = 8f..64f, modifier = Modifier.weight(1f))
        }
        ChipRow {
            Chip("a–z", selected = opts.lower, onClick = { opts = opts.copy(lower = !opts.lower) })
            Chip("A–Z", selected = opts.upper, onClick = { opts = opts.copy(upper = !opts.upper) })
            Chip("0–9", selected = opts.digits, onClick = { opts = opts.copy(digits = !opts.digits) })
            Chip("!@#", selected = opts.symbols, onClick = { opts = opts.copy(symbols = !opts.symbols) })
            Chip("No look-alikes", selected = opts.avoidSimilar, onClick = { opts = opts.copy(avoidSimilar = !opts.avoidSimilar) })
        }
    }
}

@Composable
fun ImportLoginsScreen(state: AppState) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    // The ids of what this import added, to show which they were.
    var addedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val logins by state.vault.logins.collectAsState()
    val haptics = LocalHapticFeedback.current

    fun run(input: String) {
        result = when (val r = LoginImport.read(input)) {
            is LoginImport.Result.Problem -> false to r.message
            is LoginImport.Result.Found -> {
                val done = state.vault.importLogins(r.logins)
                val added = done.added.size
                val changed = done.updated.size
                addedIds = (done.added + done.updated).map { it.id }
                text = ""
                true to buildString {
                    append(
                        when {
                            added == 0 && changed == 0 -> "Nothing new"
                            changed == 0 -> if (added == 1) "Added 1 login" else "Added $added logins"
                            added == 0 -> if (changed == 1) "Updated 1 password" else "Updated $changed passwords"
                            else -> "Added $added, updated $changed"
                        }
                    )
                    append(" from ${r.source}")
                    if (done.same > 0) append(if (done.same == 1) ". 1 was already here" else ". ${done.same} were already here")
                    // The export holds every password in plain text.
                    append(". Delete the export file now")
                }
            }
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // A file picked while Android had stopped the app.
    LaunchedEffect(Unit) { state.takeRestoredText()?.let { run(it) } }

    ImportPage(
        state, "Passwords", "Import logins", Tint.LOGIN, result,
        fileTitle = "Choose a CSV file", fileDetail = "A Chrome or Bitwarden export",
        pasteHint = "CSV with a header row", text = text, onText = { text = it; result = null }, onRun = ::run,
        below = {
            // One deleted since drops out.
            val added = remember(addedIds, logins) { val ids = addedIds.toSet(); logins.filter { it.id in ids } }
            AddedLogins(state, added)
        },
    )
}

/** What an import added, each a tap from its page. */
@Composable
internal fun AddedLogins(state: AppState, added: List<LoginItem>) {
    if (added.isEmpty()) return
    Section(if (added.size == 1) "Added just now" else "Added just now · ${added.size}")
    Group {
        added.take(60).forEach { l ->
            row {
                LinkRow(Icons.Rounded.Key, Tint.LOGIN, l.title, l.username.ifBlank { l.host() }.ifBlank { null }, trailing = { ItemLogo(state, l.iconId, l.host().ifBlank { l.title }, Category.PASSWORDS, 28) }) { state.push(Screen.LoginDetail(l.id)) }
            }
        }
    }
    SoftNote(
        if (added.size > 60) "And ${added.size - 60} more. On the Passwords page, sort by Newest to see them all."
        else "Later, find them on the Passwords page: sort by Newest.",
        Tint.LOGIN,
    )
}

/** An import page: pick a file, or paste its text and import. [extra] adds other ways in. */
@Composable
fun ImportPage(
    state: AppState,
    eyebrow: String,
    title: String,
    tint: Tint,
    result: Pair<Boolean, String>?,
    fileTitle: String,
    fileDetail: String,
    pasteHint: String,
    text: String,
    onText: (String) -> Unit,
    onRun: (String) -> Unit,
    /** Shown under the result: what an import added. */
    below: (@Composable () -> Unit)? = null,
    extra: (com.arkhins.akashic.ui.components.GroupScope.() -> Unit)? = null,
) {
    Page(bottomBar = { MainButton("Import", Modifier.fillMaxWidth(), enabled = text.isNotBlank()) { onRun(text) } }) {
        PageTop({ state.pop() }, eyebrow, title, null, tint, Icons.Rounded.Download)
        result?.let { (ok, message) -> SoftNote(message, if (ok) Tint.ENV else Tint.DANGER, if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline) }
        below?.invoke()
        if (below != null) androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
        Group {
            row { LinkRow(Icons.Rounded.FolderOpen, tint, fileTitle, fileDetail) { state.platform.pickTextFile { content -> if (content != null) onRun(content) } } }
            extra?.invoke(this)
        }
        Section("Or paste")
        Group {
            row {
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(16.dp)) {
                    BareField(text, onText, pasteHint, singleLine = false, maxLines = 12, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                }
            }
        }
    }
}
