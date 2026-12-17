package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.MainButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Autorenew
import com.arkhins.akashic.autofill.Autofill
import com.arkhins.akashic.autofill.SaveDraft
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.theme.AkashicTheme
import com.arkhins.akashic.vault.LoginItem

/**
 * Akashic shown over another app by the phone's autofill: the lock first when the vault is locked,
 * then the logins to choose from for [where] (a site, or an app's name).
 *
 * With [draft] (a sign-in Android handed over to save) there is nothing to choose: once the vault
 * is open, the sheet to save it (or update a password) shows, and [onSaved] gets what happened.
 */
@Composable
fun FillScreen(
    state: AppState,
    draft: SaveDraft?,
    where: String,
    webDomain: String,
    pkg: String,
    /** Fill straight away when exactly one login is saved for this place: the vault was opened for it. */
    fillOnlyMatch: Boolean,
    onSaved: (String) -> Unit,
    onPick: (LoginItem) -> Unit,
    onClose: () -> Unit,
) {
    val settings by state.settings.state.collectAsState()
    val unlocked by state.vault.unlocked.collectAsState()
    AkashicTheme(settings, state.platform.dynamicColors) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                when {
                    // No vault yet, or one half set up: nothing to fill from, and this is not the place to make one.
                    !state.vault.exists || state.setupInProgress -> LaunchedEffect(Unit) { onClose() }
                    !unlocked -> UnlockScreen(state)
                    draft != null -> SaveSheet(state, draft, where, onSaved, onClose)
                    else -> FillPicker(state, where, webDomain, pkg, fillOnlyMatch, onPick, onClose)
                }
            }
        }
    }
}

@Composable
private fun FillPicker(state: AppState, where: String, webDomain: String, pkg: String, fillOnlyMatch: Boolean, onPick: (LoginItem) -> Unit, onClose: () -> Unit) {
    val logins by state.vault.logins.collectAsState()
    var query by remember { mutableStateOf("") }
    val matches = remember(logins, webDomain, pkg) { Autofill.matches(logins, webDomain, pkg) }
    val guesses = remember(logins, webDomain, pkg) { if (webDomain.isBlank()) Autofill.guesses(logins, pkg) else emptyList() }
    val single = matches.singleOrNull()
    if (fillOnlyMatch && single != null) { LaunchedEffect(single.id) { onPick(single) }; return }

    val q = query.trim()
    fun List<LoginItem>.found() = if (q.isEmpty()) this else filter { it.title.contains(q, true) || it.username.contains(q, true) || it.url.contains(q, true) }
    val known = (matches + guesses).map { it.id }.toSet()
    val others = remember(logins, known) { logins.filter { it.id !in known }.sortedBy { it.title.lowercase() } }

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxWidth(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f))
                    ToolbarAction(Icons.Rounded.Close, "Close") { onClose() }
                }
            }
            item {
                DetailHeader("Fill in", where.ifBlank { "This app" }, if (webDomain.isBlank()) "Choose the login for this app" else "Choose the login for this site", Tint.LOGIN) {
                    TintTile(Icons.Rounded.Key, Tint.LOGIN, 64.dp)
                }
            }
            if (logins.isEmpty()) {
                item { EmptyState(Icons.Rounded.Key, "No logins yet", "Sign in as usual: Android will then ask to save the password in Akashic.") }
                return@LazyColumn
            }
            item { SearchField(query, "Search logins", { query = it }) }
            val a = matches.found(); val b = guesses.found(); val c = others.found()
            if (a.isNotEmpty()) {
                item { Section(if (webDomain.isBlank()) "Saved for this app" else "Saved for this site") }
                item { Group { a.forEach { l -> row { FillRow(state, l, onPick) } } } }
            }
            if (b.isNotEmpty()) {
                item { Section("May be this app") }
                item { Group { b.forEach { l -> row { FillRow(state, l, onPick) } } } }
            }
            if (c.isNotEmpty()) {
                item { Section(if (a.isEmpty() && b.isEmpty()) "Your logins" else "Other logins") }
                // A login saved for another site, filled here by hand: the one case to stop and look at the address.
                if (webDomain.isNotBlank()) item { SoftNote("These were saved for other sites. Check this is the real $where before filling one in.", Tint.API) }
                item { Group { c.forEach { l -> row { FillRow(state, l, onPick) } } } }
            }
            if (a.isEmpty() && b.isEmpty() && c.isEmpty()) item { EmptyState(Icons.Rounded.Search, "Nothing found", "No login matches \"$q\".") }
        }
    }
}

@Composable
private fun FillRow(state: AppState, l: LoginItem, onPick: (LoginItem) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick(l) }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemLogo(state, l.iconId, l.title, Category.PASSWORDS, 40)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(l.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(l.username, l.host().takeIf { !it.equals(l.title, true) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No username" },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
    }
}

/**
 * Akashic over a site or an app for a passkey: the lock when the vault is locked, then [onOpen]
 * once it is open. Nothing else of the vault shows.
 */
@Composable
fun PasskeyGate(state: AppState, onOpen: () -> Unit, onClose: () -> Unit) {
    val settings by state.settings.state.collectAsState()
    val unlocked by state.vault.unlocked.collectAsState()
    AkashicTheme(settings, state.platform.dynamicColors) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                when {
                    !state.vault.exists || state.setupInProgress -> LaunchedEffect(Unit) { onClose() }
                    !unlocked -> UnlockScreen(state)
                    else -> LaunchedEffect(Unit) { onOpen() }
                }
            }
        }
    }
}

/**
 * Saving a sign-in Android handed over, once the vault is open: it goes in at once, with no sheet
 * to check, and [onSaved] gets a line saying what was saved where.
 */
@Composable
private fun SaveSheet(state: AppState, draft: SaveDraft, where: String, onSaved: (String) -> Unit, onClose: () -> Unit) {
    LaunchedEffect(Unit) {
        val step = Autofill.toSave(state.vault.logins.value, draft.webDomain, draft.pkg, draft.appName, draft.username, draft.password)
        if (step == null) { onSaved("Already in Akashic"); return@LaunchedEffect }
        state.vault.saveLogin(step.login)
        onSaved(Autofill.savedNote(step, where))
    }
}
