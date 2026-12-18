package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Image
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
import com.arkhins.akashic.dev.known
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
    val known = a.known()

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

    // Cloudflare's API tokens: ask Cloudflare about the token, only when tapped.
    val isCf = known?.service == "Cloudflare" && known?.sort?.asks != false && state.cloudflare.client != null
    val said = remember(details) { details?.let(com.arkhins.akashic.sync.CloudflareTokens::read) }
    var cfError by remember(a.key) { mutableStateOf<String?>(null) }
    val cfBusy = state.isRunning("cf-check:${a.id}")
    fun checkCf() {
        val c = state.cloudflare.client ?: return
        cfError = null
        state.run("cf-check:${a.id}") {
            try {
                state.cloudflare.load()
                val t = c.look(a.key, com.arkhins.akashic.sync.CloudflareTokens.accountOf(if (known?.sort?.pair == true) "" else a.keyId, a.endpoint), state.cloudflare.token())
                val raw = com.arkhins.akashic.sync.CloudflareTokens.note(t, c.reach(a.key.trim()), com.arkhins.akashic.dev.isoDate(nowMillis()))
                // Kept with the token, so it's there offline too; the end Cloudflare gives becomes the token's own.
                val all = kotlinx.serialization.json.JsonObject(details.orEmpty() + raw)
                state.vault.saveApiKey(a.copy(details = all.toString(), expiresAt = com.arkhins.akashic.sync.CloudflareTokens.endOf(t.expires)))
                state.say(state.appScope, "Saved what Cloudflare said about ${t.name.ifBlank { a.title }}")
            } catch (e: com.arkhins.akashic.sync.CloudflareException) {
                cfError = e.message
                state.say(state.appScope, e.message ?: "Cloudflare didn't answer")
            }
        }
    }
    // The Cloudflare page reads with one token at a time; this makes it this one.
    val cfSession by state.cloudflare.state.collectAsState()
    fun browseCf() {
        cfError = null
        state.run("cf-use:${a.id}") {
            state.cloudflare.load()
            if (state.cloudflare.token() != a.key.trim()) {
                when (val r = state.cloudflare.signIn(a.key)) {
                    is com.arkhins.akashic.sync.SignInResult.Failed -> { cfError = r.message; state.say(state.appScope, r.message); return@run }
                    else -> state.signedOutOf("cloudflare")
                }
            }
            state.push(Screen.Cloudflare)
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
            if (a.endpoint.isNotBlank()) row { FieldRow(known?.endpointLabel ?: "Endpoint", a.endpoint, mono = true, icon = Icons.Rounded.Language, tint = Tint.API) { copy(known?.endpointLabel ?: "Endpoint", a.endpoint) } }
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
            if (isCf) QuickAction(
                Icons.Rounded.CloudSync, if (cfBusy) "Asking…" else if (said == null) "Check token" else "Check again",
                "Asks api.cloudflare.com if it works, when it ends and what it reaches",
            ) { if (!cfBusy) checkCf() } else null,
        ), Modifier.padding(top = 4.dp))

        if (isCf) {
            cfError?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
            if (said != null && !said.active) SoftNote("Cloudflare says this token is ${said.status}. Nothing can use it as it is.", Tint.DANGER, Icons.Rounded.WarningAmber)
            Section("On Cloudflare" + (said?.checkedAt?.takeIf { it.isNotBlank() }?.let { " · checked ${repoDate(it) ?: it}" } ?: ""))
            Group {
                if (said != null) {
                    row { FieldRow("Status", said.status.ifBlank { "active" }.replaceFirstChar { it.uppercase() }, icon = Icons.Rounded.CloudSync, tint = if (said.active) Tint.ENV else Tint.DANGER) }
                    if (said.name.isNotBlank()) row { FieldRow("Name there", said.name, icon = Icons.AutoMirrored.Rounded.Label, tint = Tint.API) { copy("Name", said.name) } }
                    row { FieldRow("Ends", said.expires.takeIf { it.isNotBlank() }?.let { repoDate(it) ?: it.take(10) } ?: "Never", icon = Icons.Rounded.Event, tint = Tint.API) }
                    if (said.used.isNotBlank()) row { FieldRow("Last used", repoDate(said.used) ?: said.used.take(10)) }
                    if (said.issued.isNotBlank()) row { FieldRow("Made", repoDate(said.issued) ?: said.issued.take(10)) }
                    if (said.scopes.isNotEmpty()) row { FieldRow("May", said.scopes.joinToString(", "), icon = Icons.Rounded.Tune, tint = Tint.API) { copy("Permissions", said.scopes.joinToString(", ")) } }
                    if (said.reachLine.isNotBlank()) row { FieldRow("Reaches", said.reachLine) }
                    row { FieldRow("Token ID", said.id, mono = true) { copy("Token ID", said.id) } }
                }
                // Its domains, Pages, Workers, buckets and databases, on the Cloudflare page.
                row {
                    val mine = (cfSession as? com.arkhins.akashic.sync.KeyState.SignedIn) != null && state.cloudflare.token() == a.key.trim()
                    LinkRow(Brands.Cloudflare, Tint.CLOUD, "Browse what it reaches", if (mine) "The Cloudflare page reads with this token" else "Domains, Pages, Workers, R2, D1 and KV, read with this token") {
                        browseCf()
                    }
                }
            }
        }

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
    var sort by remember { mutableStateOf(existing?.sort ?: "") }
    var endpoint by remember { mutableStateOf(existing?.endpoint ?: "") }
    var picking by remember { mutableStateOf(false) }
    var expires by remember { mutableStateOf(com.arkhins.akashic.vault.Dates.field(existing?.expiresAt ?: 0L)) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    val projectId = existing?.projectId ?: projectIdArg
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    // The provider as this sort of its credentials has it: an R2 pair's field names aren't an account token's.
    fun usual() = knownApi(service, token)?.let { it.of(it.sortOf(sort, key)) }
    val known = usual()
    val expiresAt = if (expires.isBlank()) 0L else com.arkhins.akashic.vault.Dates.parse(expires)
    val envOk = envName.isBlank() || Regex("[A-Za-z_][A-Za-z0-9_]*").matches(envName.trim())
    val issuer = remember(key) { guessIssuer(key) }
    val inside = remember(key) { Inspect.value(key) }

    /** Typing the service fills in what the app knows about it, unless the user changed those fields. */
    fun shift(change: () -> Unit) {
        val old = usual()
        change()
        val k = usual()
        if (envName.isBlank() || envName == old?.envName) envName = k?.envName ?: ""
        if (url.isBlank() || url == old?.url) url = k?.url ?: ""
    }
    fun onService(v: String) = shift { service = v }

    // What the .env line is called when nothing was typed: OPENAI_API_KEY, GOOGLE_MAPS_API_KEY.
    val defaultEnv = known?.envName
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
                sort = known?.sort?.id.orEmpty(), endpoint = endpoint.trim(),
                app = existing?.app?.takeIf { existing.projectId == projectId } ?: state.appFor(projectId, repoArg),
                kind = if (token) "token" else "key",
            )
        )
        // A rolled token: where the Cloudflare page was reading with the old value, it reads with the new one.
        val before = existing?.key?.trim().orEmpty()
        if (before.isNotEmpty() && before != saved.key.trim() && known?.service == "Cloudflare") state.run("cf-follow:${saved.id}") {
            state.cloudflare.load()
            if (state.cloudflare.holds(before)) {
                val reading = state.cloudflare.token()
                if (state.cloudflare.signIn(saved.key) is com.arkhins.akashic.sync.SignInResult.Done) {
                    state.cloudflare.drop(before)
                    // Another account was the one in use: it still is.
                    if (reading != null && reading != before) state.cloudflare.useKey(reading)
                    state.signedOutOf("cloudflare")
                }
            }
        }
        state.pop()
        if (existing == null) state.push(Screen.ApiKeyView(saved.id))
        state.say(scope, "Saved ${saved.title}")
    }

    val pair = known?.sort?.pair == true
    // The rarely needed fields stay folded away unless this key already uses one.
    var more by remember {
        mutableStateOf(existing != null && listOf(existing.keyId, existing.secret, existing.scope, existing.notes, existing.endpoint).any { it.isNotBlank() } ||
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
                val tail = if (isTok) "token" else "key"
                val told = tokenKind(key)?.lowercase()?.let { if (it.endsWith(tail)) it else "$it $tail" } ?: tail
                if (typed.isBlank() || typed.equals(who, true)) "$who $told, by how it starts"
                else "Starts like $who's ${if (isTok) "tokens" else "keys"}, not $typed"
            },
            Tint.API,
        ) { HeaderTile(state, iconId, service.ifBlank { name }, Tint.API, Brands.of(service) ?: if (token) Icons.Rounded.Token else Icons.Rounded.VpnKey) { iconId = it } }
        Group {
            row { FormField(Icons.Rounded.Business, Tint.API, "Service", service, ::onService, if (token) "GitHub, npm…" else "OpenAI, Stripe…", capitalize = true) }
            // A provider with several credentials under one name: which one this is decides the fields below.
            if (known?.sorts?.isNotEmpty() == true) row {
                LinkRow(Icons.Rounded.Category, Tint.API, "Kind", known?.sort?.what, known?.sort?.label ?: "Choose") { picking = true }
            }
            if (siblings.isNotEmpty()) row {
                FormField(
                    Icons.AutoMirrored.Rounded.Label, Tint.API, "Label", name, { name = it }, "Work, personal, CI…",
                    error = sameTitle?.let { "Another $family key is called ${it.title}. Give this one its own label" },
                )
            }
            row {
                FormSecret(Icons.Rounded.Key, Tint.API, known?.keyLabel ?: if (token) "Token" else "API key", key, { v ->
                    // How it starts can say which sort it is, and with that its variable and page.
                    shift { key = v.trim() }
                    // Fill in who issued it from how it starts, when the service is still empty.
                    if (service.isBlank()) guessIssuer(key)?.let { onService(knownApi(it.first, token)?.service ?: it.first) }
                    // A classic GitHub token is managed on another page than a fine-grained one.
                    val page = usual()?.url.orEmpty()
                    if (url.isBlank() || url == page || url == GITHUB_CLASSIC_TOKENS) url = tokenPage(key) ?: page
                })
            }
            // What comes as several values at once (an R2 token's S3 pair and endpoint) is asked for here, not under More.
            if (pair) {
                known?.keyIdLabel?.let { l -> row { FormField(Icons.Rounded.Badge, Tint.API, l, keyId, { keyId = it.trim() }, mono = true) } }
                known?.secretLabel?.let { l -> row { FormSecret(Icons.Rounded.Lock, Tint.API, l, secret, { secret = it.trim() }) } }
                known?.endpointLabel?.let { l -> row { FormField(Icons.Rounded.Language, Tint.API, l, endpoint, { endpoint = it.trim() }, known?.endpointHint.orEmpty(), keyboardType = KeyboardType.Uri, mono = true) } }
            }
            if (inside != null) row { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) { InspectionBlock(inside, Tint.API, shown = false) { _, _ -> } } }
            // What never runs out (a global key, a Turnstile secret) has no date to ask for.
            if (known?.sort?.expires != false || expires.isNotBlank()) row {
                FormDate(Icons.Rounded.Event, Tint.API, "Expires", expires) { expires = it }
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
            if ((!pair || known?.keyIdLabel == null) && (known?.hasExtras != false && (known?.sort == null || known?.keyIdLabel != null) || keyId.isNotBlank()))
                row { FormField(Icons.Rounded.Badge, Tint.API, known?.keyIdLabel ?: "Key or client ID", keyId, { keyId = it.trim() }, mono = true) }
            if ((!pair || known?.secretLabel == null) && (known?.hasExtras != false && (known?.sort == null || known?.secretLabel != null) || secret.isNotBlank()))
                row { FormSecret(Icons.Rounded.Lock, Tint.API, known?.secretLabel ?: "Second secret", secret, { secret = it.trim() }) }
            if ((!pair || known?.endpointLabel == null) && (known?.endpointLabel != null || endpoint.isNotBlank()))
                row { FormField(Icons.Rounded.Language, Tint.API, known?.endpointLabel ?: "Endpoint", endpoint, { endpoint = it.trim() }, known?.endpointHint.orEmpty(), keyboardType = KeyboardType.Uri, mono = true) }
            row { FormField(Icons.Rounded.Language, Tint.API, "Dashboard link", url, { url = it.trim() }, known?.url ?: "", keyboardType = KeyboardType.Uri) }
            if (urlTip != null) row { TipChip("Use $family's keys page") { url = urlTip } }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
    }
    if (picking) {
        val sorts = known?.sorts.orEmpty()
        com.arkhins.akashic.ui.components.KitSheet("Which $family ${if (token) "token" else "key"}", Tint.API, Icons.Rounded.Category, { picking = false }) { close ->
            com.arkhins.akashic.ui.components.TileGrid(sorts.map { s ->
                com.arkhins.akashic.ui.components.GridTile(sortIcon(s.id), if (s.id == known?.sort?.id) Tint.API else Tint.NEUTRAL, s.label, s.what) { close { shift { sort = s.id } } }
            }, Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp))
        }
    }
}

/** A picture for each sort of credential a provider hands out. */
private fun sortIcon(id: String): androidx.compose.ui.graphics.vector.ImageVector = when (id) {
    "user", "personal", "oauth" -> Icons.Rounded.Person
    "account", "org" -> Icons.Rounded.Apartment
    "r2" -> Icons.Rounded.Storage
    "global", "publishable", "anon" -> Icons.Rounded.Public
    "origin", "jwt" -> Icons.Rounded.VerifiedUser
    "tunnel" -> Icons.Rounded.Cable
    "access" -> Icons.Rounded.Badge
    "turnstile", "admin" -> Icons.Rounded.Security
    "stream" -> Icons.Rounded.PlayCircle
    "images" -> Icons.Rounded.Image
    "secret", "service_role", "restricted" -> Icons.Rounded.Lock
    "project" -> Icons.Rounded.Folder
    "service" -> Icons.Rounded.SmartToy
    "webhook" -> Icons.Rounded.Webhook
    "deploy" -> Icons.Rounded.RocketLaunch
    "runner" -> Icons.Rounded.DirectionsRun
    "trigger" -> Icons.Rounded.Bolt
    "fine" -> Icons.Rounded.Tune
    "read" -> Icons.Rounded.Visibility
    "write" -> Icons.Rounded.Edit
    else -> Icons.Rounded.Key
}

/** A one-tap fix under a form field: "Use ANTHROPIC_API_KEY". */
@Composable
private fun TipChip(text: String, onClick: () -> Unit) {
    Box(Modifier.padding(start = 72.dp, end = 16.dp, top = 2.dp, bottom = 12.dp)) { Chip(text, Tint.API, maxLines = 2, onClick = onClick) }
}
