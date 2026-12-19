package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.known
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.sync.CfAccount
import com.arkhins.akashic.sync.CfBucket
import com.arkhins.akashic.sync.CfD1
import com.arkhins.akashic.sync.CfDns
import com.arkhins.akashic.sync.CfPages
import com.arkhins.akashic.sync.CfVar
import com.arkhins.akashic.sync.CfWorker
import com.arkhins.akashic.sync.CfWorkerSettings
import com.arkhins.akashic.sync.CfZone
import com.arkhins.akashic.sync.CloudflareClient
import com.arkhins.akashic.sync.cfAccountName
import com.arkhins.akashic.sync.CloudflareException
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.cfPart
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Cloudflare's own orange. */
internal val CF = Tint.KEYSTORE

/** The site where tokens are made and kept. */
private const val CF_SITE = "Cloudflare"

/** What Cloudflare holds of one account, read together. Null parts are ones the token may not read. */
private class CfLoad(
    val accounts: List<CfAccount>, val zones: List<CfZone>?, val pages: List<CfPages>?, val workers: List<CfWorker>?,
    val buckets: List<CfBucket>?, val d1: List<CfD1>?, val kv: List<com.arkhins.akashic.sync.CfKv>?,
)

/** Cloudflare as a tile on the You tab. */
@Composable
fun cloudflareTile(state: AppState): GridTile {
    val v by state.cloudflare.state.collectAsState()
    return GridTile(Brands.Cloudflare, if (v == KeyState.NotSetUp) Tint.NEUTRAL else CF, "Cloudflare", v.line()) { state.push(Screen.Cloudflare) }
}

@Composable
fun CloudflareScreen(state: AppState) {
    val v by state.cloudflare.state.collectAsState()
    LaunchedEffect(Unit) { state.cloudflare.load() }
    when (val s = v) {
        KeyState.NotSetUp -> NotHere(state, "Cloudflare", Brands.Cloudflare)
        KeyState.SignedOut -> KeySignIn(
            state, "Cloudflare", Brands.Cloudflare, "Domains and DNS, Pages and Workers values, and what R2, D1 and KV hold", "API token", CloudflareClient.NEW_TOKEN_URL, CF_SITE,
            "Create token › Start from scratch (Custom), then add Read for: Account › Cloudflare Pages, Workers Scripts, Workers R2 Storage, Workers KV Storage, D1 (Edit, to see a database's tables); Zone › Zone, DNS; User › User Details, for your name. Leave out what you don't use.",
            kept = { it.known()?.sort?.asks != false },
        ) { state.cloudflare.signIn(it) }
        is KeyState.SignedIn -> CloudflareHome(state, s)
    }
}

/** Signed in: every account the token reaches, with its domains, Pages, Workers and storage. */
@Composable
private fun CloudflareHome(state: AppState, s: KeyState.SignedIn) {
    var load by state.fetchedState<CfLoad>("cloudflare-home")
    var error by remember { mutableStateOf<String?>(null) }
    // True when Cloudflare no longer takes the token (rolled, deleted or run out), so another one is offered.
    var refused by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var accountsOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(round) { state.run("cloudflare-home") {
        val c = state.cloudflare.client ?: return@run
        val t = state.cloudflare.token() ?: return@run
        error = null
        refused = false
        val done = withTimeoutOrNull(60_000) {
            try {
                coroutineScope {
                    val accounts = c.accounts(t)
                    state.cloudflare.reaches(accounts.map { it.id })
                    launch { state.cloudflare.refreshName(accounts) }
                    val zones = async { cfPart { c.zones(t) } }
                    // Each account is read on its own; a part refused on one is left out of the total.
                    fun <T> each(read: suspend (String) -> List<T>) = async {
                        val parts = accounts.map { a -> cfPart { read(a.id) } }
                        if (parts.all { it == null }) null else parts.filterNotNull().flatten()
                    }
                    val pages = each { c.pagesProjects(t, it) }
                    val workers = each { c.workers(t, it) }
                    val buckets = each { c.buckets(t, it) }
                    val d1 = each { c.d1(t, it) }
                    val kv = each { c.kvNamespaces(t, it) }
                    load = CfLoad(accounts, zones.await(), pages.await(), workers.await(), buckets.await(), d1.await(), kv.await())
                }
            } catch (e: CloudflareException) { error = e.message; refused = e.status == 401 }
            true
        }
        if (done == null) error = "Cloudflare is taking too long to answer. Tap Reload to try again."
    } }

    Page {
        TopBar({ state.pop() }) {
            RefreshAction { load = null; round++ }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { accountsOpen = true }
        }
        val l = load
        DetailHeader("Cloudflare", s.name, l?.accounts?.let { if (it.size == 1) cfAccountName(it[0].name).takeIf { n -> n != s.name } else "${it.size} accounts" }, CF) {
            TintTile(Brands.Cloudflare, CF, 84.dp)
        }
        when {
            error != null -> {
                SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
                if (refused) SavedCfTokens(state) { load = null; round++ }
            }
            l == null -> Busy()
            else -> {
                val many = l.accounts.size > 1
                fun owner(id: String) = if (many) l.accounts.firstOrNull { it.id == id }?.name else null
                StatTiles(listOf(
                    Stat(Icons.Rounded.Language, CF, l.zones?.size?.toString() ?: "–", "Domains"),
                    Stat(Icons.Rounded.Web, Tint.LOGIN, l.pages?.size?.toString() ?: "–", "Pages"),
                    Stat(Icons.Rounded.Terminal, Tint.CODE, l.workers?.size?.toString() ?: "–", "Workers"),
                    Stat(Icons.Rounded.Storage, Tint.ENV, ((l.buckets?.size ?: 0) + (l.d1?.size ?: 0) + (l.kv?.size ?: 0)).toString(), "Storage"),
                ))
                val refused = listOfNotNull(
                    "domains".takeIf { l.zones == null }, "Pages".takeIf { l.pages == null }, "Workers".takeIf { l.workers == null },
                    "R2".takeIf { l.buckets == null }, "D1".takeIf { l.d1 == null }, "KV".takeIf { l.kv == null },
                )
                if (refused.isNotEmpty()) SoftNote("This token can't read ${refused.joinToString(", ")}. Add Read for them to the token on Cloudflare to see them here.", Tint.NEUTRAL, Icons.Rounded.Info)

                l.zones?.takeIf { it.isNotEmpty() }?.let { zones ->
                    LayerHeader(Icons.Rounded.Language, CF, "Domains", "${zones.size}")
                    Group {
                        zones.forEach { z ->
                            row {
                                LinkRow(Icons.Rounded.Language, if (z.status == "active") CF else Tint.NEUTRAL, z.name,
                                    listOfNotNull(z.status.replaceFirstChar { it.uppercase() }, z.plan.takeIf { it.isNotBlank() }, owner(z.accountId)).joinToString(" · ")) {
                                    state.push(Screen.CloudflareZone(z.accountId, z.id, z.name))
                                }
                            }
                        }
                    }
                }
                l.pages?.takeIf { it.isNotEmpty() }?.let { pages ->
                    LayerHeader(Icons.Rounded.Web, Tint.LOGIN, "Pages", "${pages.size}")
                    Group {
                        pages.forEach { p ->
                            row {
                                LinkRow(Icons.Rounded.Web, Tint.LOGIN, p.name,
                                    listOfNotNull(p.subdomain.takeIf { it.isNotBlank() }, "${p.production.size} values", owner(p.accountId)).joinToString(" · ")) {
                                    state.push(Screen.CloudflarePages(p.accountId, p.name))
                                }
                            }
                        }
                    }
                }
                l.workers?.takeIf { it.isNotEmpty() }?.let { workers ->
                    LayerHeader(Icons.Rounded.Terminal, Tint.CODE, "Workers", "${workers.size}")
                    Group {
                        workers.forEach { w ->
                            row {
                                LinkRow(Icons.Rounded.Terminal, Tint.CODE, w.name, listOfNotNull(repoDate(w.modified)?.let { "Changed $it" }, owner(w.accountId)).joinToString(" · ")) {
                                    state.push(Screen.CloudflareWorker(w.accountId, w.name))
                                }
                            }
                        }
                    }
                }
                val buckets = l.buckets.orEmpty()
                val dbs = l.d1.orEmpty()
                val kvs = l.kv.orEmpty()
                // Storage opens like a database does on Neon: a bucket's files, a database's tables, a namespace's keys.
                if (buckets.isNotEmpty() || dbs.isNotEmpty() || kvs.isNotEmpty()) {
                    LayerHeader(Icons.Rounded.Storage, Tint.ENV, "Storage", "${buckets.size + dbs.size + kvs.size}")
                    Group {
                        buckets.forEach { b ->
                            row { LinkRow(Icons.Rounded.CloudQueue, Tint.ENV, b.name, listOfNotNull("R2 bucket", repoDate(b.created), owner(b.accountId)).joinToString(" · ")) { state.push(Screen.CloudflareBucket(b.accountId, b.name)) } }
                        }
                        dbs.forEach { d ->
                            row { LinkRow(Icons.Rounded.Storage, Tint.ENV, d.name, listOfNotNull("D1 database", owner(d.accountId)).joinToString(" · ")) { state.push(Screen.CloudflareD1(d.accountId, d.id, d.name)) } }
                        }
                        kvs.forEach { k ->
                            row { LinkRow(Icons.Rounded.Key, DBT, k.title, listOfNotNull("KV namespace", owner(k.accountId)).joinToString(" · ")) { state.push(Screen.CloudflareKv(k.accountId, k.id, k.title)) } }
                        }
                    }
                }
                if (l.zones.isNullOrEmpty() && l.pages.isNullOrEmpty() && l.workers.isNullOrEmpty() && buckets.isEmpty() && dbs.isEmpty() && kvs.isEmpty() && refused.isEmpty()) {
                    SoftNote("Nothing here yet on this account.", Tint.NEUTRAL, Icons.Rounded.Info)
                }
            }
        }
    }
    if (confirmSignOut) KeySignOutSheet(state, state.cloudflare, "Cloudflare", "API token", CF_SITE, { confirmSignOut = false }) { confirmSignOut = false; state.signedOutOf("cloudflare"); load = null; round++ }
    if (accountsOpen) KeyAccountsSheet(state, state.cloudflare, "Cloudflare", Brands.Cloudflare, CF, "API token", "cloudflare", { accountsOpen = false }, { state.cloudflare.signIn(it) }, { confirmSignOut = true }, kept = { it.known()?.sort?.asks != false }) { load = null; round++ }
}

/**
 * The kept Cloudflare tokens the page could read with, shown when the one it holds stopped working:
 * a token rolled on Cloudflare and pasted into its kept item is one tap from being used here.
 */
@Composable
private fun SavedCfTokens(state: AppState, onUsed: () -> Unit) {
    val keys by state.vault.apiKeys.collectAsState()
    val now = state.cloudflare.token()
    val mine = remember(keys, now) { keys.filter { k -> k.key.trim() != now && k.known().let { it?.service == "Cloudflare" && it.sort?.asks != false } } }
    var failed by remember { mutableStateOf<String?>(null) }
    if (mine.isEmpty()) return
    com.arkhins.akashic.ui.components.Section("Read with a kept token")
    failed?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
    Group {
        mine.forEach { k ->
            row {
                LinkRow(Icons.Rounded.Key, CF, k.title, listOfNotNull(k.typeTag, com.arkhins.akashic.dev.maskKey(k.key)).joinToString(" · ")) {
                    failed = null
                    state.run("cf-use:${k.id}") {
                        when (val r = state.cloudflare.signIn(k.key)) {
                            is com.arkhins.akashic.sync.SignInResult.Failed -> failed = r.message
                            // The key that stopped working is let go of, so it isn't offered as an account.
                            else -> { now?.let { state.cloudflare.drop(it) }; state.signedOutOf("cloudflare"); onUsed() }
                        }
                    }
                }
            }
        }
    }
}

/** One domain: its DNS records, each value a tap from the clipboard. */
@Composable
fun CloudflareZoneScreen(state: AppState, accountId: String, zoneId: String, name: String) {
    var records by remember(zoneId) { mutableStateOf<List<CfDns>?>(null) }
    var error by remember(zoneId) { mutableStateOf<String?>(null) }
    var round by remember(zoneId) { mutableStateOf(0) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable(zoneId) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    LaunchedEffect(zoneId, round) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: run { error = "Connect Cloudflare first."; return@LaunchedEffect }
        error = null
        try { records = c.dns(t, zoneId) } catch (e: CloudflareException) { error = e.message }
    }
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Cloudflare") { runCatching { uri.openUri("https://dash.cloudflare.com/$accountId/$name/dns/records") } }
            RefreshAction { records = null; round++ }
        }
        DetailHeader("Cloudflare", name, records?.let { "${it.size} DNS records" }, CF) { TintTile(Icons.Rounded.Language, CF, 84.dp) }
        val list = records
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> Busy()
            list.isEmpty() -> SoftNote("No DNS records.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                StatTiles(listOf(
                    Stat(Icons.Rounded.Dns, CF, "${list.size}", "Records"),
                    Stat(Icons.Rounded.Cloud, Tint.KEYSTORE, "${list.count { it.proxied }}", "Proxied"),
                    Stat(Icons.Rounded.Tune, Tint.NEUTRAL, "${list.map { it.type }.distinct().size}", "Types"),
                ))
                if (list.size > 12) VaultTextField(filter, { filter = it }, "Search records", FormPadding.padding(top = 8.dp, bottom = 8.dp).sinkAway())
                val shown = list.filter { r -> filter.isBlank() || listOf(r.name, r.content, r.type).any { it.contains(filter.trim(), ignoreCase = true) } }
                LayerHeader(Icons.Rounded.Dns, CF, "DNS", "tap to copy the value")
                Group {
                    shown.forEach { r -> row { DnsRow(r, name) { state.copy(scope, "${r.type} ${r.name}", r.content) } } }
                }
                if (shown.isEmpty()) SoftNote("No record matches.", Tint.NEUTRAL)
            }
        }
    }
}

/** A DNS record: its type as a tile, the name (short under the domain), the value, and the orange cloud when proxied. */
@Composable
private fun DnsRow(r: CfDns, zone: String, onCopy: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onCopy).padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(r.type, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace), color = CF.ink, modifier = Modifier.padding(end = 12.dp).size(width = 52.dp, height = 20.dp))
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            val short = if (r.name == zone) "@" else r.name.removeSuffix(".$zone")
            Text(short, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.content, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (r.proxied) Icon(Icons.Rounded.Cloud, "Proxied", Modifier.padding(end = 8.dp).size(20.dp), tint = CF.color)
        Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(18.dp), tint = c.outline)
    }
}

/** Every value in the vault by upper-case name, to say which of the service's values the vault holds. */
@Composable
internal fun rememberHeld(state: AppState): Map<String, Set<String>> {
    val sets by state.vault.envFiles.collectAsState()
    return remember(sets) {
        sets.flatMap { s -> s.entries.filter { !it.gone }.map { it.key.uppercase() to it.value } }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
    }
}

/**
 * A variable as the service has it, against the vault: the same value kept, kept with another
 * value, or not kept. A secret shows only its name; one with a different value opens both in full.
 */
@Composable
internal fun CfVarRow(
    state: AppState, v: CfVar, held: Map<String, Set<String>>, where: String, tint: Tint = CF, keeper: String = "Cloudflare",
    /** A value the service gives back but that is a secret: dots until tapped, whatever else shows. */
    hide: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val values = held[v.name.uppercase()].orEmpty().filter { it.isNotEmpty() }
    val same = v.value != null && v.value in values
    val differs = v.value != null && values.isNotEmpty() && !same
    var open by remember(v.name) { mutableStateOf(false) }
    val shown = v.value != null && shownByDefault(hide, false, LocalValueView.current)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable { if (differs || (hide && !shown)) open = !open else if (v.value != null) state.copy(scope, v.name, v.value) }
                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(com.arkhins.akashic.dev.Cut.middle(v.name, 34), style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace), color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (v.value == null) {
                        Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp), tint = c.outline)
                        Text("Secret, kept by $keeper", style = MaterialTheme.typography.bodyMedium, color = c.outline, maxLines = 1)
                    } else Text(
                        when { v.value.isEmpty() -> "Empty"; shown || open -> v.value; else -> "•".repeat(minOf(v.value.length, 12).coerceAtLeast(6)) },
                        style = MaterialTheme.typography.bodyLarge, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    when {
                        same || (v.value == null && held.containsKey(v.name.uppercase())) -> Chip("In the vault", Tint.ENV)
                        differs -> Chip("Differs", Tint.API)
                        else -> Chip("Not kept", Tint.NEUTRAL)
                    }
                }
            }
            if (v.value != null && v.value.isNotEmpty()) {
                androidx.compose.material3.IconButton({ state.copy(scope, v.name, v.value) }) {
                    Icon(Icons.Rounded.ContentCopy, "Copy ${v.name}", Modifier.size(22.dp), tint = tint.ink)
                }
            }
        }
        if (open && differs) FullValues(where, values.first(), v.value, false, Tint.API, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))
    }
}

/** A list of variables under a header, with a button that keeps them as a set. */
@Composable
private fun CfVars(state: AppState, title: String, vars: List<CfVar>, held: Map<String, Set<String>>, where: String, tint: Tint, onSave: (() -> Unit)?) {
    LayerHeader(Icons.Rounded.Tune, tint, title, if (vars.isEmpty()) "none" else "${vars.size}") {
        if (onSave != null && vars.isNotEmpty()) ToolbarAction(Icons.Rounded.Save, "Save as a config", onClick = onSave)
    }
    if (vars.isEmpty()) QuietLine("No values")
    else Group { vars.forEach { v -> row { CfVarRow(state, v, held, where) } } }
}

/**
 * Where on Cloudflare a saved set came from, kept in its remote ID: "pages:<account>/<name>" or
 * "worker:<account>/<name>". It leads back to that page, and lets a second save update the set.
 */
class CfRemote(val worker: Boolean, val accountId: String, val name: String) {
    val id: String get() = (if (worker) "worker:" else "pages:") + accountId + "/" + name

    companion object {
        fun parse(id: String): CfRemote? {
            val worker = id.startsWith("worker:")
            if (!worker && !id.startsWith("pages:")) return null
            val rest = id.substringAfter(':')
            val account = rest.substringBefore('/', "")
            val name = rest.substringAfter('/', "")
            return if (account.isEmpty() || name.isEmpty()) null else CfRemote(worker, account, name)
        }
    }
}

/**
 * A bucket, database or namespace of Cloudflare kept in a project, by its remote ID: "r2:<account>/<bucket>",
 * "d1:<account>/<id>" or "kv:<account>/<id>". The set holds the names an app reaches it by, never what is in it,
 * and leads back to its page.
 */
class CfStore(val kind: String, val accountId: String, val id: String) {
    val remote: String get() = "$kind:$accountId/$id"

    /** "R2 bucket", "D1 database", "KV namespace". */
    val word: String get() = when (kind) { "r2" -> "R2 bucket"; "d1" -> "D1 database"; else -> "KV namespace" }

    /** Its page, where what it holds is read live. */
    fun screen(name: String): Screen = when (kind) {
        "r2" -> Screen.CloudflareBucket(accountId, id)
        "d1" -> Screen.CloudflareD1(accountId, id, name)
        else -> Screen.CloudflareKv(accountId, id, name)
    }

    /** What an app needs to reach it. None of it is secret: the keys are kept as a token of their own. */
    fun entries(name: String): List<EnvEntry> = when (kind) {
        "r2" -> listOf("R2_BUCKET" to id, "R2_ACCOUNT_ID" to accountId, "R2_ENDPOINT" to "https://$accountId.r2.cloudflarestorage.com")
        "d1" -> listOf("D1_DATABASE_NAME" to name, "D1_DATABASE_ID" to id, "CLOUDFLARE_ACCOUNT_ID" to accountId)
        else -> listOf("KV_NAMESPACE_NAME" to name, "KV_NAMESPACE_ID" to id, "CLOUDFLARE_ACCOUNT_ID" to accountId)
    }.map { (key, value) -> EnvEntry(key, value, secret = false) }

    companion object {
        fun parse(remote: String): CfStore? {
            val kind = remote.substringBefore(':', "")
            if (kind != "r2" && kind != "d1" && kind != "kv") return null
            val rest = remote.substringAfter(':')
            val account = rest.substringBefore('/', "")
            val id = rest.substringAfter('/', "")
            return if (account.isEmpty() || id.isEmpty()) null else CfStore(kind, account, id)
        }
    }
}

/**
 * The top-bar tile that keeps a bucket, database or namespace in a project. Once kept, the tile opens
 * what was kept.
 */
@Composable
internal fun CfStoreKeep(state: AppState, store: CfStore, name: String) {
    val sets by state.vault.envFiles.collectAsState()
    val saved = remember(sets, store.remote) { sets.firstOrNull { it.serviceKind == Service.CLOUDFLARE && it.remoteId == store.remote } }
    var asking by remember(store.remote) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun keep(projectId: String, repo: String, app: String) {
        val made = state.vault.saveEnv(EnvFile(
            project = name, environment = store.word, kind = Service.CLOUDFLARE.storedKind, service = Service.CLOUDFLARE.label,
            entries = store.entries(name), remoteId = store.remote, projectId = projectId, repo = repo, app = app,
        ))
        val where = state.vault.projects.value.firstOrNull { it.id == projectId }?.name
        state.say(scope, if (where != null) "Kept ${made.project} in $where" else "Kept ${made.project}")
    }
    if (saved == null) ToolbarAction(Icons.Rounded.CreateNewFolder, "Keep in a project") { if (state.vault.projects.value.isEmpty()) keep("", "", "") else asking = true }
    else ToolbarAction(Icons.Rounded.FolderSpecial, "Kept in a project") { state.push(Screen.EnvView(saved.id)) }
    if (asking) SaveInSheet(state, null, null, { asking = false }) { projectId, repo, app, _ -> keep(projectId, repo, app) }
}

/** The variables as entries to keep: secrets go in by name, to be filled in here. */
internal fun cfEntries(vars: List<CfVar>): List<EnvEntry> = vars.map { EnvEntry(it.name, it.value.orEmpty(), secret = it.secret) }

/** The saved set that is a copy of this place on Cloudflare: made from it, or (before sets remembered that) saved under its name. */
internal fun cfSaved(sets: List<EnvFile>, remote: CfRemote, environment: String): EnvFile? =
    sets.firstOrNull { it.serviceKind == Service.CLOUDFLARE && it.remoteId == remote.id && it.environment == environment }
        ?: sets.firstOrNull { it.serviceKind == Service.CLOUDFLARE && it.remoteId.isBlank() && it.project.equals(remote.name, ignoreCase = true) && it.environment == environment }

/**
 * Keeps what Cloudflare shows as a set. A set saved before is brought up to date where it is (a
 * secret typed in here is never emptied); a new one asks which project it goes in.
 */
@Composable
private fun rememberCfSave(state: AppState, remote: CfRemote): (String, List<CfVar>) -> Unit {
    val scope = rememberCoroutineScope()
    var asking by remember(remote.id) { mutableStateOf<Pair<String, List<CfVar>>?>(null) }
    asking?.let { (env, vars) ->
        SaveInSheet(state, null, null, { asking = null }, values = vars.size) { projectId, repo, app, withValues ->
            val made = state.vault.saveEnv(EnvFile(
                project = remote.name, environment = env, kind = Service.CLOUDFLARE.storedKind, service = Service.CLOUDFLARE.label,
                entries = if (withValues) cfEntries(vars) else emptyList(), remoteId = remote.id, projectId = projectId, repo = repo, app = app,
            ))
            state.say(scope, if (withValues) "Saved ${made.project} · $env" else "Linked ${made.project} · $env")
        }
    }
    return { env, vars ->
        val saved = cfSaved(state.vault.envFiles.value, remote, env)
        if (saved != null) {
            state.vault.saveEnv(com.arkhins.akashic.dev.DbSets.refreshed(saved, cfEntries(vars)).copy(remoteId = remote.id))
            state.say(scope, "Updated ${saved.project} · $env")
        } else if (state.vault.projects.value.isEmpty()) {
            val made = state.vault.saveEnv(EnvFile(project = remote.name, environment = env, kind = Service.CLOUDFLARE.storedKind, service = Service.CLOUDFLARE.label, entries = cfEntries(vars), remoteId = remote.id))
            state.say(scope, "Saved ${made.project} · $env")
        } else asking = env to vars
    }
}

/** One Pages project: where it's served, its domains, and its production and preview values against the vault. */
@Composable
fun CloudflarePagesScreen(state: AppState, accountId: String, name: String) {
    var project by remember(name) { mutableStateOf<CfPages?>(null) }
    var error by remember(name) { mutableStateOf<String?>(null) }
    var round by remember(name) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val held = rememberHeld(state)
    LaunchedEffect(name, round) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: run { error = "Connect Cloudflare first."; return@LaunchedEffect }
        error = null
        try { project = c.pagesProject(t, accountId, name) ?: run { error = "This project is no longer on Cloudflare."; null } } catch (e: CloudflareException) { error = e.message }
    }
    val save = rememberCfSave(state, remember(accountId, name) { CfRemote(false, accountId, name) })
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Cloudflare") { runCatching { uri.openUri("https://dash.cloudflare.com/$accountId/pages/view/$name") } }
            RefreshAction { project = null; round++ }
        }
        val p = project
        DetailHeader("Cloudflare Pages", name, p?.branch?.takeIf { it.isNotBlank() }?.let { "Builds $it" }, Tint.LOGIN) { TintTile(Icons.Rounded.Web, Tint.LOGIN, 84.dp) }
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            p == null -> Busy()
            else -> {
                val links = (listOf(p.subdomain) + p.domains).filter { it.isNotBlank() }.distinct()
                if (links.isNotEmpty()) {
                    LayerHeader(Icons.Rounded.Link, Tint.LOGIN, "Addresses", "tap to copy")
                    Group { links.forEach { d -> row { CopyRow(state, Icons.Rounded.Language, d, if (d == p.subdomain) "pages.dev" else "Custom domain", "Address", "https://$d", Tint.LOGIN) } } }
                }
                CfVars(state, "Production", p.production, held, "Cloudflare", Tint.ENV) { save("production", p.production) }
                CfVars(state, "Preview", p.preview, held, "Cloudflare", Tint.API) { save("preview", p.preview) }
                if ((p.production + p.preview).any { it.secret }) SoftNote("Cloudflare never gives secrets back, so they're matched by name. A saved config keeps their names for you to fill in.", Tint.NEUTRAL, Icons.Rounded.Lock)
            }
        }
    }
}

/** One Worker: its variables and secrets against the vault, and what else it's bound to. */
@Composable
fun CloudflareWorkerScreen(state: AppState, accountId: String, name: String) {
    var settings by remember(name) { mutableStateOf<CfWorkerSettings?>(null) }
    var error by remember(name) { mutableStateOf<String?>(null) }
    var round by remember(name) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val held = rememberHeld(state)
    LaunchedEffect(name, round) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: run { error = "Connect Cloudflare first."; return@LaunchedEffect }
        error = null
        try { settings = c.workerSettings(t, accountId, name) } catch (e: CloudflareException) { error = e.message }
    }
    val save = rememberCfSave(state, remember(accountId, name) { CfRemote(true, accountId, name) })
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Cloudflare") { runCatching { uri.openUri("https://dash.cloudflare.com/$accountId/workers/services/view/$name/production/settings") } }
            RefreshAction { settings = null; round++ }
        }
        val s = settings
        DetailHeader("Cloudflare Worker", name, s?.let { "${it.vars.size} values · ${it.other.size} bindings" }, Tint.CODE) { TintTile(Icons.Rounded.Terminal, Tint.CODE, 84.dp) }
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            s == null -> Busy()
            else -> {
                CfVars(state, "Values", s.vars, held, "Cloudflare", Tint.CODE) { save("worker", s.vars) }
                if (s.other.isNotEmpty()) {
                    LayerHeader(Icons.Rounded.Link, Tint.NEUTRAL, "Bindings", "tap to copy what it points at")
                    Group {
                        s.other.forEach { b ->
                            row {
                                CopyRow(state, Icons.Rounded.Link, b.name, listOf(b.type.replace('_', ' '), b.target).filter { it.isNotBlank() }.joinToString(" · "), b.name, b.target.ifBlank { b.name }, Tint.NEUTRAL)
                            }
                        }
                    }
                }
                if (s.vars.any { it.secret }) SoftNote("Cloudflare never gives secrets back, so they're matched by name.", Tint.NEUTRAL, Icons.Rounded.Lock)
            }
        }
    }
}

/** The Cloudflare row in a card, on the Account page. */
@Composable
fun CloudflareLinkRow(state: AppState) {
    val v by state.cloudflare.state.collectAsState()
    LinkRow(Brands.Cloudflare, if (v == KeyState.NotSetUp) Tint.NEUTRAL else CF, "Cloudflare", v.line()) { state.push(Screen.Cloudflare) }
}
