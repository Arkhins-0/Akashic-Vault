package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.Notes
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.ProjectTrees
import com.arkhins.akashic.ui.components.Brands

import com.arkhins.akashic.dev.Inspect
import androidx.compose.material.icons.rounded.Token
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.dev.guessIssuer
import com.arkhins.akashic.dev.tokenKind
import com.arkhins.akashic.dev.tokenPage
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.dev.GITHUB_CLASSIC_TOKENS
import com.arkhins.akashic.dev.KNOWN_TOKENS
import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.CloudSync
import kotlinx.coroutines.launch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.KNOWN_APIS
import com.arkhins.akashic.dev.dotenv
import com.arkhins.akashic.dev.isoDate
import com.arkhins.akashic.dev.knownApi
import com.arkhins.akashic.dev.family
import com.arkhins.akashic.dev.siblings
import com.arkhins.akashic.dev.maskKey
import com.arkhins.akashic.dev.parseIsoDate
import com.arkhins.akashic.keystore.Expiry
import com.arkhins.akashic.keystore.expiryOf
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.keystore.relativeDays
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ItemCard
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.FieldRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.AllDetails
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.FlatCard
import com.arkhins.akashic.ui.components.IconChooserRow
import com.arkhins.akashic.ui.components.ItemIcon
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SectionLabel
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.vault.ApiKeyItem

/** "Expires 31 Mar 2027 · in 4 months", with how urgent it is. Null when it doesn't expire. */
fun ApiKeyItem.expiryLine(now: Long): Pair<String, Expiry>? {
    if (expiresAt <= 0) return null
    val e = expiryOf(expiresAt, now)
    val verb = if (e == Expiry.EXPIRED) "Expired" else "Expires"
    return "$verb ${formatDate(expiresAt)} · ${relativeDays(expiresAt, now)}" to e
}

@Composable
fun ApiKeyCard(state: AppState, a: ApiKeyItem, now: Long) {
    val expiry = a.expiryLine(now)?.takeIf { it.second != Expiry.OK }
    ItemCard(
        Tint.API, a.title,
        listOf(a.kindLabel, a.typeTag.orEmpty(), a.service.takeIf { it != a.title } ?: "", a.scope, maskKey(a.key)).filter { it.isNotBlank() }.joinToString(" · "),
        tile = { ItemIcon(state, a.iconId, a.service.ifBlank { a.title }, 48.dp, tint = Tint.API) },
        below = expiry?.let { e -> { Chip(e.first, Tint.DANGER) } },
        onClick = { state.push(Screen.ApiKeyView(a.id)) },
    )
}

@Composable
fun ApiKeyViewScreen(state: AppState, id: String) {
    val all by state.vault.apiKeys.collectAsState()
    val a = all.firstOrNull { it.id == id }
    if (a == null) { LaunchedEffect(Unit) { state.popIf(Screen.ApiKeyView(id)) }; return }
    val shown = remember(id) { mutableStateSetOf<String>() }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val now = remember { nowMillis() }
    val known = knownApi(a.service, a.isToken)

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    fun toggle(key: String) { if (key in shown) shown.remove(key) else shown.add(key) }

    // Telegram bots: ask the Bot API about the bot, only when tapped.
    val isBot = remember(a.key) { com.arkhins.akashic.dev.Telegram.isBotToken(a.key) }
    // Everything kept with the key (what Telegram said, say), and the important part of it.
    val details = remember(a.details) {
        a.details.takeIf { it.isNotBlank() }?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) as? kotlinx.serialization.json.JsonObject }.getOrNull() }
    }
    val bot = remember(details) { details?.takeIf { isBot && "bot" in it }?.let { com.arkhins.akashic.dev.Telegram.read(it) } }
    var botError by remember(a.key) { mutableStateOf<String?>(null) }
    val botBusy = state.isRunning("telegram-check:${a.id}")
    fun checkBot() {
        val http = state.platform.http ?: return
        botError = null
        state.run("telegram-check:${a.id}") {
            try {
                val raw = com.arkhins.akashic.dev.Telegram.check(http, a.key, com.arkhins.akashic.dev.isoDate(nowMillis()))
                val info = com.arkhins.akashic.dev.Telegram.read(raw)
                // Keep all of it with the token, so it's there offline too; the username goes in its own field.
                state.vault.saveApiKey(a.copy(details = raw.toString(), keyId = a.keyId.ifBlank { info.username?.let { "@$it" } ?: "" }))
                state.say(state.appScope, "Saved what Telegram said about ${info.name}")
            } catch (e: com.arkhins.akashic.dev.Telegram.Problem) {
                botError = e.message
                state.say(state.appScope, e.message ?: "Telegram didn't answer")
            }
        }
    }

    Page {
        TopBar(onBack = { state.pop() }) {
            ToolbarAction(Icons.Rounded.Edit, "Edit") { state.push(Screen.ApiKeyEdit(a.id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete", danger = true) { confirmDelete = true }
        }
        DetailHeader(listOf(a.kindLabel, a.service.takeIf { it != a.title } ?: "").filter { it.isNotBlank() }.joinToString(" · "), a.title, null, Tint.API) {
            HeaderTile(state, a.iconId, a.service.ifBlank { a.title }, Tint.API, null)
        }
        // What it's for and how long it lasts, as chips. A key that's running out gets the red note instead.
        val expiry = a.expiryLine(now)
        val expiring = expiry != null && expiry.second != Expiry.OK
        val type = a.typeTag
        if (type != null || a.scope.isNotBlank() || (expiry != null && !expiring)) {
            ChipRow(FormPadding.padding(bottom = 8.dp)) {
                // Fine-grained or classic, live or test: read from how the value starts.
                if (type != null) Chip(type, Tint.API)
                if (a.scope.isNotBlank()) Chip(a.scope, Tint.API)
                if (expiry != null && !expiring) Chip(expiry.first, Tint.ENV)
            }
        }
        if (expiry != null && expiring) {
            SoftNote(expiry.first + ". Make a new one and update where it's used.", Tint.DANGER, Icons.Rounded.WarningAmber)
        }
        PlaceRow(state, placeOf(state, a), { ProjectTrees.repoFor(it, "", Service.OTHER) }, a.id) { pl -> state.vault.saveApiKey(a.copy(projectId = pl.projectId, repo = pl.repo, app = "")) }

        // The key itself, big, with Copy and Show.
        Spacer(Modifier.height(6.dp))
        SecretHero(
            a.envName.ifBlank { known?.keyLabel ?: a.kindLabel }, a.key, maskKey(a.key), "key" in shown, Tint.API,
            monoLabel = a.envName.isNotBlank(), onToggle = { toggle("key") },
        ) { copy(a.kindLabel, a.key) }
        // What's inside the key or secret, such as a Supabase JWT or a base64 service account.
        val insides = remember(a.key, a.secret) { listOf("key" to a.key, "secret" to a.secret).mapNotNull { (which, value) -> Inspect.value(value)?.let { which to it } } }
        Group {
            if (a.keyId.isNotBlank()) row { FieldRow(known?.keyIdLabel ?: "Key ID", a.keyId, mono = true, icon = Icons.Rounded.Badge, tint = Tint.API) { copy(known?.keyIdLabel ?: "Key ID", a.keyId) } }
            if (a.secret.isNotBlank()) row {
                FieldRow(known?.secretLabel ?: "Secret", a.secret, secret = true, shown = "secret" in shown, masked = maskKey(a.secret), onToggle = { toggle("secret") }, icon = Icons.Rounded.Lock, tint = Tint.API) { copy(known?.secretLabel ?: "Secret", a.secret) }
            }
            insides.forEach { (which, inside) ->
                row {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
                        InspectionBlock(inside, Tint.API, which in shown) { l, v -> copy(l, v) }
                    }
                }
            }
        }
        QuickActions(Tint.API, listOfNotNull(
            QuickAction(Icons.Rounded.Terminal, "Copy .env", "${a.kindLabel} as NAME=value lines for a .env file", Icons.Rounded.ContentCopy) { copy(".env lines", a.dotenv()) },
            a.url.takeIf { it.isNotBlank() }?.let { QuickAction(Icons.Rounded.Language, "Dashboard link", it, Icons.Rounded.ContentCopy) { copy("Link", it) } },
            if (isBot && state.platform.http != null) QuickAction(
                Icons.Rounded.CloudSync, if (botBusy) "Asking…" else if (bot == null) "Check bot" else "Check again",
                "Asks api.telegram.org about the bot",
            ) { if (!botBusy) checkBot() } else null,
        ), Modifier.padding(top = 4.dp))

        if (isBot) {
            val id = com.arkhins.akashic.dev.Telegram.botId(a.key)
            botError?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
            val info = bot
            if (info == null) {
                Section("Telegram bot")
                Group {
                    if (id != null) row { FieldRow("Bot ID", id, mono = true) { copy("Bot ID", id) } }
                    a.keyId.takeIf { it.isNotBlank() }?.removePrefix("@")?.let { u ->
                        row { FieldRow("Link", "https://t.me/$u") { copy("Link", "https://t.me/$u") } }
                    }
                }
            } else {
                Section("Telegram bot" + (info.checkedAt?.let { " · checked $it" } ?: ""))
                // The essentials here; everything Telegram said is under All details.
                val important = setOf("Bot ID", "Name", "Username", "Link", "Privacy mode")
                val hook = info.webhook.toMap()
                Group {
                    info.about.filter { it.first in important }.forEach { (l, v) -> row { FieldRow(l, v, mono = l == "Bot ID") { copy(l, v) } } }
                    hook["Webhook"]?.let { v -> row { FieldRow("Webhook", v) { copy("Webhook", v) } } }
                    hook["Last error"]?.let { v -> row { FieldRow("Last webhook error", v) } }
                    row {
                        FieldRow(
                            "Commands",
                            if (info.commands.isEmpty()) "None set. Add them with /setcommands in @BotFather"
                            else info.commands.joinToString("  ") { it.first },
                        )
                    }
                }
            }
        }

        // The provider's other keys, one tap away: which is which shows by label and the key's last letters.
        val others = a.siblings(all)
        if (others.isNotEmpty()) {
            Section("Other ${a.family()} ${if (a.isToken) "tokens" else "keys"} · ${others.size}")
            others.forEach { o -> ApiKeyCard(state, o, now) }
        }

        details?.let { AllDetails(it, Tint.API) { l, v -> copy(l, v) } }

        if (a.notes.isNotEmpty()) { Section("Notes"); NotesCard(a.notes) }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDelete) {
        ConfirmDelete("Delete ${a.title}?", "Revoke the ${a.kindLabel.lowercase()} at ${a.service.ifBlank { "the provider" }} too if you no longer use it.", onCancel = { confirmDelete = false }) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(a.id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${a.title}")
        }
    }
}

@Composable
fun ApiKeyEditScreen(state: AppState, id: String?, projectIdArg: String = "", kindArg: String = "key", repoArg: String = "") {
    val existing = id?.let { i -> state.vault.apiKeys.value.firstOrNull { it.id == i } }
    val token = (existing?.kind ?: kindArg) == "token"
    val word = if (token) "token" else "API key"
    var service by remember { mutableStateOf(existing?.service ?: "") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var key by remember { mutableStateOf(existing?.key ?: "") }
    var envName by remember { mutableStateOf(existing?.envName ?: "") }
    var keyId by remember { mutableStateOf(existing?.keyId ?: "") }
    var secret by remember { mutableStateOf(existing?.secret ?: "") }
    var url by remember { mutableStateOf(existing?.url ?: "") }
    var scopeText by remember { mutableStateOf(existing?.scope ?: "") }
    var expires by remember { mutableStateOf(existing?.expiresAt?.takeIf { it > 0 }?.let(::isoDate) ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    val projectId = existing?.projectId ?: projectIdArg
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val known = knownApi(service, token)
    val expiresAt = if (expires.isBlank()) 0L else parseIsoDate(expires)
    val envOk = envName.isBlank() || Regex("[A-Za-z_][A-Za-z0-9_]*").matches(envName.trim())
    val issuer = remember(key) { guessIssuer(key) }
    val inside = remember(key) { Inspect.value(key) }

    /** Typing the service fills in what the app knows about it, unless the user changed those fields. */
    fun onService(v: String) {
        val old = knownApi(service, token)
        service = v
        val k = knownApi(v, token)
        if (envName.isBlank() || envName == old?.envName) envName = k?.envName ?: ""
        if (url.isBlank() || url == old?.url) url = k?.url ?: ""
    }

    // What the .env line is called when nothing was typed: OPENAI_API_KEY, GOOGLE_MAPS_API_KEY.
    val defaultEnv = knownApi(service, token)?.envName
        ?: service.trim().uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').takeIf { it.isNotEmpty() }
            ?.let { if (it.first().isDigit()) "_$it" else it }?.plus(if (token) "_TOKEN" else "_API_KEY")
        ?: ""

    // Several keys from one provider: each needs its own label, and two keys in one project can't share a variable.
    val allKeys by state.vault.apiKeys.collectAsState()
    val draft = ApiKeyItem(id = existing?.id ?: "", name = name.trim(), service = service.trim(), key = key.trim(), kind = if (token) "token" else "key")
    val family = draft.family()
    val siblings = draft.siblings(allKeys)
    val sameTitle = siblings.firstOrNull { it.title.equals(draft.title, true) }
    val finalEnv = envName.trim().ifBlank { defaultEnv }
    val sameEnv = allKeys.firstOrNull { it.id != draft.id && projectId.isNotBlank() && it.projectId == projectId && finalEnv.isNotBlank() && it.envName.equals(finalEnv, true) }
    val sameKey = allKeys.firstOrNull { it.id != draft.id && draft.key.isNotEmpty() && it.key.trim() == draft.key }
    val canSave = (name.isNotBlank() || service.isNotBlank()) && key.isNotBlank() && expiresAt != null && envOk && sameTitle == null
    // The provider's usual variable and keys page, offered when this key has something else.
    val envTip = known?.envName?.takeIf { envName.isNotBlank() && !envName.trim().startsWith(it, true) }
    val urlTip = known?.url?.takeIf { url.isNotBlank() && !url.trim().startsWith(it, true) && url.trim() != tokenPage(key) }

    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.saveApiKey(
            (existing ?: ApiKeyItem(name = "", key = "")).copy(
                name = name.trim().ifBlank { service.trim() }, service = service.trim(), key = key, envName = envName.trim().ifBlank { defaultEnv }, keyId = keyId, secret = secret,
                url = url, scope = scopeText.trim(), expiresAt = expiresAt ?: 0, notes = notes.trim(), projectId = projectId, repo = existing?.repo ?: repoArg, iconId = iconId,
                app = existing?.app?.takeIf { existing.projectId == projectId } ?: state.appFor(projectId, repoArg),
                kind = if (token) "token" else "key",
            )
        )
        state.pop()
        if (existing == null) state.push(Screen.ApiKeyView(saved.id))
        state.say(scope, "Saved ${saved.title}")
    }

    // The rarely needed fields stay folded away unless this key already uses one.
    var more by remember {
        mutableStateOf(existing != null && listOf(existing.keyId, existing.secret, existing.scope, existing.notes).any { it.isNotBlank() } ||
            existing?.name?.let { it.isNotBlank() && !it.equals(existing.service, true) } == true || envTip != null || urlTip != null)
    }
    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() })
        DetailHeader(
            listOfNotNull(if (existing == null) "New" else "Edit", if (token) "token" else "API key", state.vault.projects.value.firstOrNull { it.id == projectId }?.let { "in ${it.name}" }).joinToString(" "),
            name.ifBlank { service.ifBlank { if (token) "Token" else "API key" } },
            issuer?.let { (who, isTok) ->
                // Says whose key it is by how it starts, and says so plainly when that isn't the service typed.
                val typed = known?.service ?: service.trim()
                // "GitHub fine-grained token", "GitHub classic token", "Stripe live key".
                val sort = tokenKind(key)?.lowercase()?.plus(" ").orEmpty()
                if (typed.isBlank() || typed.equals(who, true)) "$who $sort${if (isTok) "token" else "key"}, by how it starts"
                else "Starts like $who's ${if (isTok) "tokens" else "keys"}, not $typed"
            },
            Tint.API,
        ) { HeaderTile(state, iconId, service.ifBlank { name }, Tint.API, Brands.of(service) ?: if (token) Icons.Rounded.Token else Icons.Rounded.VpnKey) { iconId = it } }
        Group {
            row { FormField(Icons.Rounded.Business, Tint.API, "Service", service, ::onService, if (token) "GitHub, npm…" else "OpenAI, Stripe…", capitalize = true) }
            if (siblings.isNotEmpty()) row {
                FormField(
                    Icons.AutoMirrored.Rounded.Label, Tint.API, "Label", name, { name = it }, "Work, personal, CI…",
                    error = sameTitle?.let { "Another $family key is called ${it.title}. Give this one its own label" },
                )
            }
            row {
                FormSecret(Icons.Rounded.Key, Tint.API, known?.keyLabel ?: if (token) "Token" else "API key", key, { v ->
                    key = v.trim()
                    // Fill in who issued it from how it starts, when the service is still empty.
                    if (service.isBlank()) guessIssuer(key)?.let { onService(knownApi(it.first, token)?.service ?: it.first) }
                    // A classic GitHub token is managed on another page than a fine-grained one.
                    val usual = knownApi(service, token)?.url.orEmpty()
                    if (url.isBlank() || url == usual || url == GITHUB_CLASSIC_TOKENS) url = tokenPage(key) ?: usual
                })
            }
            if (inside != null) row { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) { InspectionBlock(inside, Tint.API, shown = false) { _, _ -> } } }
            row {
                FormField(
                    Icons.Rounded.Event, Tint.API, expiresAt?.takeIf { it > 0 }?.let { "Expires · ${formatDate(it)}" } ?: "Expires", expires, { expires = it.trim() }, "2027-03-31, or empty",
                    error = if (expiresAt == null) "Use year-month-day, like 2027-03-31" else null, keyboardType = KeyboardType.Number,
                    trailing = { com.arkhins.akashic.ui.components.DatePickButton(expiresAt ?: 0L, Tint.API, "expiry date") { expires = isoDate(it) } },
                )
            }
        }
        if (sameKey != null) SoftNote("This ${if (token) "token" else "key"} is already saved as ${sameKey.title}", Tint.API, Icons.Rounded.WarningAmber)
        if (sameEnv != null) SoftNote("${sameEnv.title} in this project also fills $finalEnv. A .env file keeps one value per name, so give one another name, like ${finalEnv}_2", Tint.API, Icons.Rounded.WarningAmber)
        // The provider's other keys, so it's clear which one this is.
        if (siblings.isNotEmpty()) {
            Section("Other $family ${if (token) "tokens" else "keys"}")
            ChipRow(FormPadding) { siblings.take(6).forEach { Chip(it.title, Tint.API) } }
        }
        // The rarely needed fields stay folded away unless this key already uses one.
        Section("More") { SectionAction(if (more) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (more) "Fewer details" else "More details", Tint.API) { more = !more } }
        if (more) Group {
            if (siblings.isEmpty()) row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.API, "Label", name, { name = it }, if (token) "GitHub CI" else "Stripe live") }
            row {
                FormField(
                    Icons.Rounded.Terminal, Tint.API, "Variable name", envName, { envName = it.trim() }, defaultEnv.ifEmpty { "SERVICE_API_KEY" },
                    error = if (envOk) null else "Letters, digits and _ only", mono = true,
                )
            }
            if (envTip != null) row { TipChip("Use $envTip, what $family's tools read") { envName = envTip } }
            row {
                FormField(
                    Icons.Rounded.Tune, Tint.API, known?.scopeLabel ?: if (token) "Scopes" else "Scope", scopeText, { scopeText = it },
                    known?.scopeHint ?: if (token) "repo, workflow…" else "Live, test, read-only…",
                )
            }
            // A provider with one key per item (Anthropic, OpenAI) has no ID or second secret to fill in.
            if (known?.hasExtras != false || keyId.isNotBlank()) row { FormField(Icons.Rounded.Badge, Tint.API, known?.keyIdLabel ?: "Key or client ID", keyId, { keyId = it.trim() }, mono = true) }
            if (known?.hasExtras != false || secret.isNotBlank()) row { FormSecret(Icons.Rounded.Lock, Tint.API, known?.secretLabel ?: "Second secret", secret, { secret = it.trim() }) }
            row { FormField(Icons.Rounded.Language, Tint.API, "Dashboard link", url, { url = it.trim() }, known?.url ?: "", keyboardType = KeyboardType.Uri) }
            if (urlTip != null) row { TipChip("Use $family's keys page") { url = urlTip } }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
    }
}

/** A one-tap fix under a form field: "Use ANTHROPIC_API_KEY". */
@Composable
private fun TipChip(text: String, onClick: () -> Unit) {
    Box(Modifier.padding(start = 72.dp, end = 16.dp, top = 2.dp, bottom = 12.dp)) { Chip(text, Tint.API, maxLines = 2, onClick = onClick) }
}
