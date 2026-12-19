package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.SkeletonRows
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.family
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.dev.DbUse
import com.arkhins.akashic.dev.DbUses
import com.arkhins.akashic.dev.PgUrl
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SyncState
import com.arkhins.akashic.dev.UseState
import com.arkhins.akashic.dev.fullPlace
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.appList
import kotlinx.coroutines.launch

/** Neon and Supabase sit with the other connected services. */
internal val DBT = Tint.CLOUD

/** How a key sign-in stands, in the same words as GitHub and Vercel. */
internal fun KeyState.line(): String = when (this) {
    KeyState.NotSetUp -> "Not available here"
    KeyState.SignedOut -> "Not connected"
    is KeyState.SignedIn -> "Signed in as $name" + if (more > 0) " +$more" else ""
}

/** Neon as a tile on the You tab. */
@Composable
fun neonTile(state: AppState): GridTile {
    val v by state.neon.state.collectAsState()
    return GridTile(Brands.Neon, if (v == KeyState.NotSetUp) Tint.NEUTRAL else DBT, "Neon", v.line()) { state.push(Screen.Neon) }
}

/** Supabase as a tile on the You tab. */
@Composable
fun supabaseTile(state: AppState): GridTile {
    val v by state.supabase.state.collectAsState()
    return GridTile(Brands.Supabase, if (v == KeyState.NotSetUp) Tint.NEUTRAL else DBT, "Supabase", v.line()) { state.push(Screen.Supabase) }
}

/** The Neon row in a card, on the Account page. */
@Composable
fun NeonLinkRow(state: AppState) {
    val v by state.neon.state.collectAsState()
    if (v == KeyState.NotSetUp) LinkRow(Brands.Neon, Tint.NEUTRAL, "Neon", v.line()) else LinkRow(Brands.Neon, DBT, "Neon", v.line()) { state.push(Screen.Neon) }
}

/** The Supabase row in a card, on the Account page. */
@Composable
fun SupabaseLinkRow(state: AppState) {
    val v by state.supabase.state.collectAsState()
    if (v == KeyState.NotSetUp) LinkRow(Brands.Supabase, Tint.NEUTRAL, "Supabase", v.line()) else LinkRow(Brands.Supabase, DBT, "Supabase", v.line()) { state.push(Screen.Supabase) }
}

@Composable
internal fun Busy() {
    SkeletonRows()
}

/** A service that isn't there on this device. */
@Composable
internal fun NotHere(state: AppState, name: String, brand: ImageVector) {
    Page {
        TopBar({ state.pop() })
        DetailHeader(name, "Not available here", null, Tint.NEUTRAL) { TintTile(brand, Tint.NEUTRAL, 84.dp) }
    }
}

/** Sign in by pasting a key the service made: [keyWord] is what the service calls it. */
@Composable
internal fun KeySignIn(
    state: AppState, name: String, brand: ImageVector, about: String, keyWord: String, newUrl: String, site: String, note: String,
    /** Which of the service's kept keys can sign in: a Supabase access token can, its project keys can't. */
    kept: (ApiKeyItem) -> Boolean = { it.isToken },
    signIn: suspend (String) -> SignInResult,
) {
    var sheet by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    // "API key" keeps its capitals inside a sentence.
    val word = if (keyWord.take(2).all { it.isUpperCase() }) keyWord else keyWord.lowercase()
    Page {
        TopBar({ state.pop() })
        DetailHeader(name, "Connect $name", about, DBT) { TintTile(brand, DBT, 84.dp) }
        QuickActions(DBT, listOf(
            QuickAction(Icons.Rounded.Key, keyWord, "Paste one made on $site") { sheet = true },
            QuickAction(Icons.Rounded.Add, "New $word", "Opens $site to make one", Icons.AutoMirrored.Rounded.OpenInNew) { runCatching { uri.openUri(newUrl) } },
        ))
        KeptTokens(state, name, null, DBT, kept, signIn) {}
        SoftNote("Read only: the app looks, it doesn't change anything on $name. The $word stays encrypted on this device.", Tint.NEUTRAL, Icons.Rounded.Lock)
        SoftNote(note, Tint.NEUTRAL, Icons.Rounded.Shield)
    }
    if (sheet) {
        var token by remember { mutableStateOf("") }
        val busy = state.isRunning("connect:$name")
        var error by remember { mutableStateOf<String?>(null) }
        fun go() {
            if (busy || token.isBlank()) return
            error = null
            val typed = token
            state.run("connect:$name") {
                when (val r = signIn(typed)) {
                    is SignInResult.Done -> { state.say(state.appScope, "Connected $name as ${r.login}"); sheet = false }
                    is SignInResult.Failed -> { error = r.message; state.say(state.appScope, r.message) }
                    else -> {}
                }
            }
        }
        KitSheet("$name $word", DBT, Icons.Rounded.Key, { sheet = false }) { _ ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PasswordField(token, { token = it; error = null }, keyWord, error = error, onDone = { go() })
                MainButton(if (busy) "Checking…" else "Connect", Modifier.fillMaxWidth(), enabled = !busy && token.isNotBlank()) { go() }
            }
        }
    }
}

@Composable
internal fun SignOutSheet(name: String, keyWord: String, site: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    ConfirmSheet(
        "Sign out of $name?", "The ${if (keyWord.take(2).all { it.isUpperCase() }) keyWord else keyWord.lowercase()} is removed from this device. It still works until you delete it on $site.",
        "Sign out", Icons.AutoMirrored.Rounded.Logout, danger = false, onCancel = onCancel, onConfirm = onConfirm,
    )
}

/**
 * The keys of a service kept in the vault, each a tap from being signed in with, so nothing is pasted
 * twice. Those already signed in with ([account]) are left out.
 */
@Composable
internal fun KeptTokens(
    state: AppState, name: String, account: com.arkhins.akashic.sync.ManyAccounts?, tint: Tint, fits: (ApiKeyItem) -> Boolean,
    signIn: suspend (String) -> SignInResult, inSheet: Boolean = false, onDone: () -> Unit,
) {
    val keys by state.vault.apiKeys.collectAsState()
    val held = account?.accounts?.collectAsState()?.value
    val mine = remember(keys, held) { keys.filter { it.key.isNotBlank() && it.family().equals(name, ignoreCase = true) && fits(it) && account?.holds(it.key) != true } }
    var failed by remember { mutableStateOf<String?>(null) }
    if (mine.isEmpty()) return
    if (!inSheet) com.arkhins.akashic.ui.components.Section("Kept in the vault")
    failed?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
    Group {
        mine.forEach { k ->
            row {
                LinkRow(Icons.Rounded.Key, tint, k.title, listOfNotNull(k.typeTag, com.arkhins.akashic.dev.maskKey(k.key)).joinToString(" · ")) {
                    failed = null
                    state.run("connect:$name") {
                        when (val r = signIn(k.key)) {
                            is SignInResult.Done -> { state.say(state.appScope, "Reading $name as ${r.login}"); onDone() }
                            is SignInResult.Failed -> { failed = r.message; state.say(state.appScope, r.message) }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}

/**
 * Signing out of one account of a service. Its key leaves the sign-in and stays in the vault as a
 * token, unless that is switched off: signing in again is then a tap, and it is there until deleted.
 */
@Composable
internal fun KeySignOutSheet(
    state: AppState, account: com.arkhins.akashic.sync.KeyAccount, name: String, keyWord: String, site: String, onCancel: () -> Unit, onDone: () -> Unit,
) {
    val word = if (keyWord.take(2).all { it.isUpperCase() }) keyWord else keyWord.lowercase()
    val v by account.state.collectAsState()
    val who = (v as? KeyState.SignedIn)?.name.orEmpty()
    val keys by state.vault.apiKeys.collectAsState()
    val token = account.token().orEmpty()
    val there = remember(keys, token) { keys.firstOrNull { it.key.trim() == token } }
    var keep by remember { mutableStateOf(true) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    KitSheet("Sign out of $name?", Tint.PROJECT, Icons.AutoMirrored.Rounded.Logout, onCancel, subtitle = who.takeIf { it.isNotBlank() && it != name }) { close ->
        if (there != null) androidx.compose.material3.Text("The $word stays in the vault as ${there.title}.", style = MaterialTheme.typography.bodyLarge, color = quiet)
        else {
            ChoiceRow("Keep the $word in the vault", null, keep, Tint.API, Icons.Rounded.Key) { keep = !keep }
            if (!keep) {
                androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                androidx.compose.material3.Text("The $word is removed from this device. It still works until you delete it on $site.", style = MaterialTheme.typography.bodyMedium, color = quiet)
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.size(20.dp))
        MainButton("Sign out", Modifier.fillMaxWidth()) {
            close {
                if (there == null && keep && token.isNotEmpty()) {
                    val known = com.arkhins.akashic.dev.knownApi(name, true)
                    state.vault.saveApiKey(ApiKeyItem(
                        name = listOf(name, who).filter { it.isNotBlank() }.distinct().joinToString(" · "), service = name, key = token, kind = "token",
                        envName = known?.let { it.of(it.sortOf("", token)).envName }.orEmpty(), url = known?.let { it.of(it.sortOf("", token)).url }.orEmpty(),
                    ))
                }
                account.signOut()
                onDone()
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
        androidx.compose.material3.TextButton({ close {} }, Modifier.fillMaxWidth()) { androidx.compose.material3.Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}

/**
 * The accounts a service is signed in with: one key for each organization or person. A tap reads
 * with another; one more is added from the vault's kept tokens or by pasting its key.
 */
@Composable
internal fun KeyAccountsSheet(
    state: AppState, account: com.arkhins.akashic.sync.ManyAccounts, name: String, brand: ImageVector, tint: Tint, keyWord: String, prefix: String,
    onDismiss: () -> Unit, signIn: suspend (String) -> SignInResult, onSignOut: () -> Unit,
    kept: (ApiKeyItem) -> Boolean = { it.isToken }, onChanged: () -> Unit,
) {
    val accounts by account.accounts.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val busy = state.isRunning("connect:$name")
    KitSheet("$name accounts", tint, brand, onDismiss) { close ->
        fun go() {
            if (busy || token.isBlank()) return
            error = null
            val typed = token
            state.run("connect:$name") {
                when (val r = signIn(typed)) {
                    is SignInResult.Done -> { state.signedOutOf(prefix); state.say(state.appScope, "Reading $name as ${r.login}"); close { onChanged() } }
                    is SignInResult.Failed -> { error = r.message; state.say(state.appScope, r.message) }
                    else -> {}
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { a ->
                ChoiceRow(a.name, listOfNotNull(a.orgName.takeIf { it.isNotBlank() && it != a.name }, "••••" + a.tail).joinToString(" · "), a.current, tint, Icons.Rounded.AccountCircle) {
                    if (!a.current) { account.use(a.at); state.signedOutOf(prefix); close { onChanged() } }
                }
            }
            if (adding) {
                KeptTokens(state, name, account, tint, kept, signIn, inSheet = true) { state.signedOutOf(prefix); close { onChanged() } }
                PasswordField(token, { token = it; error = null }, keyWord, error = error, onDone = { go() })
                MainButton(if (busy) "Checking…" else "Add", Modifier.fillMaxWidth(), enabled = !busy && token.isNotBlank()) { go() }
            }
        }
        if (!adding) Group {
            row { LinkRow(Icons.Rounded.Add, tint, "Add an account") { adding = true } }
            row { LinkRow(Icons.AutoMirrored.Rounded.Logout, Tint.NEUTRAL, "Sign out of ${accounts.firstOrNull { it.current }?.name ?: name}") { close { onSignOut() } } }
        }
    }
}

/** A value shown safely, with a tap to copy it. */
@Composable
internal fun CopyRow(state: AppState, icon: ImageVector, title: String, shown: String, label: String, value: String?, tint: Tint = DBT) {
    val scope = rememberCoroutineScope()
    if (value == null) LinkRow(icon, Tint.NEUTRAL, title, shown, trailing = { Icon(Icons.Rounded.Lock, "Hidden", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline) })
    else LinkRow(icon, tint, title, shown, trailing = { Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(20.dp), tint = tint.ink) }) { state.copy(scope, label, value) }
}

/** The last characters of a secret, the rest as dots. */
internal fun tail(v: String): String = if (v.length <= 8) "•".repeat(v.length) else "••••" + v.takeLast(4)

/**
 * The copy of a service's values kept in the vault, against what the service shows now: saved
 * in one tap, and brought up to date in one tap when something changed there.
 */
@Composable
internal fun SavedCopy(
    state: AppState, where: String, saved: EnvFile?, live: List<EnvEntry>, uses: List<DbUse>,
    /** A project to offer first, with the repo in it the set belongs under: the one that builds from the same repo. */
    suggest: Pair<ProjectItem, String>? = null,
    /** The new set, without the project it goes in. */
    make: () -> EnvFile,
) {
    var picking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LayerHeader(Icons.Rounded.Lock, DBT, "In Akashic", if (saved == null) "not saved yet" else null)
    if (live.isEmpty()) { SoftNote("Nothing to save yet.", Tint.NEUTRAL, Icons.Rounded.Info); return }
    if (saved == null) {
        Group { row { LinkRow(Icons.Rounded.CloudDownload, DBT, "Add to a project", live.take(3).joinToString(", ") { it.key } + if (live.size > 3) " +${live.size - 3}" else "", value = "Add") { picking = true } } }
    } else {
        val rows = DbSets.rows(saved, live)
        val changed = rows.count { it.state != SyncState.SAME }
        Group {
            row {
                // Linked with no values yet: they come from here or from the card's Get.
                if (saved.entries.none { !it.gone && it.value.isNotEmpty() }) LinkRow(Icons.Rounded.Link, DBT, saved.fullPlace(), "Linked · no values", value = "Get all") {
                    state.vault.saveEnv(DbSets.refreshed(state.vault.envFiles.value.firstOrNull { it.id == saved.id } ?: saved, live))
                    state.say(scope, "Got ${live.size} values from $where")
                }
                else if (changed == 0) LinkRow(Icons.Rounded.CheckCircle, Tint.ENV, saved.fullPlace(), "Same as $where") { state.push(Screen.EnvView(saved.id)) }
                else LinkRow(Icons.Rounded.Sync, Tint.API, saved.fullPlace(), "$changed ${if (changed == 1) "value" else "values"} changed on $where", value = "Update") {
                    state.vault.saveEnv(DbSets.refreshed(state.vault.envFiles.value.firstOrNull { it.id == saved.id } ?: saved, live))
                    state.say(scope, "Updated from $where")
                }
            }
        }
        // Two connection strings end the same way; what tells them apart is the password inside.
        if (changed > 0 && saved.entries.any { !it.gone && it.value.isNotEmpty() }) CompareTable(rows, where) { v -> PgUrl.parse(v)?.takeIf { it.password.isNotEmpty() }?.let { tail(it.password) } }
    }
    if (picking) SaveInSheet(state, DbUses.home(uses), suggest, { picking = false }, values = live.size) { projectId, repo, app, withValues ->
        val made = make()
        val set = state.vault.saveEnv(made.copy(projectId = projectId, repo = repo, app = app, entries = if (withValues) made.entries else emptyList()))
        state.say(scope, if (withValues) "Saved ${set.entries.size} values" else "Linked ${set.project}")
    }
}

/** Where in the project the user came from a copy read from a service is filed: the repo, and the app. */
internal object SavePlace {
    /**
     * From an app's page it is that app. From the project's own page nothing says which app, so
     * what is known about the service does: the set of [projectId] that already uses it ([home]),
     * else the repo it builds from ([suggest], a project id and its repo). Else the project as a whole.
     */
    fun from(from: com.arkhins.akashic.ui.AddTarget, projectId: String, home: EnvFile?, suggest: Pair<String, String>?): Pair<String, String> = when {
        from.appId.isNotEmpty() || from.repo.isNotEmpty() -> from.repo to from.appId
        home != null && home.projectId == projectId -> home.repo to home.app
        suggest != null && suggest.first == projectId -> suggest.second to ""
        else -> "" to ""
    }
}

/**
 * Asks which project something read from a service is saved in. Offered first: the project that
 * already uses it ([home], a set holding one of its values), then the one that builds from the
 * same repo ([suggest]). [save] gets the project, and the repo and app in it.
 */
@Composable
internal fun SaveInSheet(
    state: AppState, home: EnvFile?, suggest: Pair<ProjectItem, String>?, onDismiss: () -> Unit,
    /** How many values could come along; above 0 a switch offers them, off by default so the place is only linked. */
    values: Int = 0,
    save: (projectId: String, repo: String, app: String, withValues: Boolean) -> Unit,
) {
    var bring by remember { mutableStateOf(false) }
    val projects by state.vault.projects.collectAsState()
    // Reached from a project's page, or an app's page in it: that place comes first.
    val from = remember { state.cameFrom() }
    val here = from?.let { f -> projects.firstOrNull { it.id == f.projectId } }
    val first = home?.let { h -> projects.firstOrNull { it.id == h.projectId } }?.takeIf { it.id != here?.id }
    val second = suggest?.takeIf { it.first.id != first?.id && it.first.id != here?.id }
    KitSheet(if (values > 0 && !bring) "Link to" else "Save in", Tint.PROJECT, Icons.Rounded.Folder, onDismiss) { close ->
        if (values > 0) Group { row { FormToggle(Icons.Rounded.CloudDownload, Tint.API, "Bring the ${if (values == 1) "value" else "$values values"}", bring) { bring = it } } }
        Group {
            if (here != null && from != null) {
                val app = here.appList.firstOrNull { it.id == from.appId }
                val place = SavePlace.from(from, here.id, home, suggest?.let { it.first.id to it.second })
                row {
                    LinkRow(Icons.Rounded.Folder, Tint.PROJECT, listOfNotNull(here.name, app?.name).joinToString(" › "), "Where you came from", value = "Save") {
                        close { save(here.id, place.first, place.second.ifEmpty { state.appFor(here.id, place.first) }, bring) }
                    }
                }
            }
            if (first != null && home != null) {
                row { LinkRow(Icons.Rounded.Folder, Tint.PROJECT, first.name, "Already uses this in ${home.fullPlace()}", value = "Save") { close { save(first.id, home.repo, home.app, bring) } } }
            }
            second?.let { (p, repo) ->
                row { LinkRow(Icons.Rounded.Folder, Tint.PROJECT, p.name, "Builds from the same repo", value = "Save") { close { save(p.id, repo, state.appFor(p.id, repo), bring) } } }
            }
            projects.filter { it.id != here?.id && it.id != first?.id && it.id != second?.first?.id }.sortedBy { it.name.lowercase() }.forEach { p: ProjectItem ->
                row { LinkRow(Icons.Rounded.Folder, Tint.PROJECT, p.name) { close { save(p.id, "", "", bring) } } }
            }
            row { LinkRow(Icons.Rounded.FolderOff, Tint.NEUTRAL, "No project") { close { save("", "", "", bring) } } }
        }
    }
}

/**
 * The values in the vault that point at what's on this page, each said to be current or not.
 * Out-of-date ones are replaced in one tap: a password reset or a rolled key then reaches every
 * set that holds it.
 */
@Composable
internal fun UsedIn(state: AppState, where: String, uses: List<DbUse>, oldWord: String) {
    var fixing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val old = uses.filter { it.state == UseState.OLD && it.fix != null }
    LayerHeader(Icons.Rounded.Link, DBT, "Used in", if (uses.isEmpty()) null else "${uses.size} ${if (uses.size == 1) "value" else "values"}")
    if (uses.isEmpty()) { SoftNote("Nothing else in the vault points here yet.", Tint.NEUTRAL, Icons.Rounded.Info); return }
    if (old.isNotEmpty()) Group {
        row {
            LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, "${old.size} ${if (old.size == 1) "value holds" else "values hold"} $oldWord",
                old.map { it.set.fullPlace() }.distinct().take(2).joinToString(", "), value = "Update") { fixing = true }
        }
    }
    Group {
        uses.sortedBy { it.state != UseState.OLD }.forEach { u ->
            val (tint, word) = when (u.state) {
                UseState.CURRENT -> Tint.ENV to "Current"
                UseState.OLD -> Tint.DANGER to "Old"
                UseState.UNKNOWN -> Tint.NEUTRAL to null
            }
            row { LinkRow(u.set.symbol(), tint, u.key, listOf(u.set.fullPlace(), u.what).filter { it.isNotBlank() }.joinToString(" · "), value = word) { state.push(Screen.EnvView(u.set.id)) } }
        }
    }
    if (fixing) {
        val syncing = old.map { it.set }.distinctBy { it.id }.count { it.serviceKind == Service.VERCEL || it.serviceKind == Service.GITHUB }
        ConfirmSheet(
            "Update ${old.size} ${if (old.size == 1) "value" else "values"}?",
            "Each takes what $where gives now. Nothing else in those configs changes." +
                if (syncing > 0) " ${if (syncing == 1) "One of them syncs" else "$syncing of them sync"} with GitHub or Vercel: open ${if (syncing == 1) "it" else "them"} after to send the new value on." else "",
            "Update", Icons.Rounded.Sync, danger = false, onCancel = { fixing = false },
        ) {
            fixing = false
            old.map { it.set.id }.distinct().forEach { id ->
                state.vault.envFiles.value.firstOrNull { it.id == id }?.let { now -> state.vault.saveEnv(DbUses.fixed(now, old)) }
            }
            state.say(scope, "Updated ${old.size} ${if (old.size == 1) "value" else "values"}")
        }
    }
}

/** On the page of a set saved from Neon or Supabase: a way back to what the service shows now. */
@Composable
fun DatabaseSetLink(state: AppState, set: EnvFile) {
    if (set.remoteId.isBlank()) return
    when {
        DbSets.isNeon(set) -> Group { row { LinkRow(Brands.Neon, DBT, "Check with Neon", "See what Neon gives now, and what else uses it") { state.push(Screen.NeonProjectView(set.remoteId.substringBefore('/'), set.project)) } } }
        DbSets.isSupabase(set) -> Group { row { LinkRow(Brands.Supabase, DBT, "Check with Supabase", "See the keys Supabase gives now, and what else uses them") { state.push(Screen.SupabaseProjectView(set.remoteId, set.project)) } } }
        set.serviceKind == Service.NETLIFY -> Group { row { LinkRow(Brands.Netlify, DBT, "Check with Netlify", "See the site's variables as Netlify has them now") { state.push(Screen.NetlifySite(set.remoteId, set.project)) } } }
        set.serviceKind == Service.AWS -> com.arkhins.akashic.sync.AwsRemote.parse(set.remoteId)?.let { r ->
            Group { row { LinkRow(AwsMark, DBT, "Check with AWS", "See it as AWS has it now") { state.push(r.screen(set.project)) } } }
        }
        set.serviceKind == Service.CLOUDFLARE && CfStore.parse(set.remoteId) != null -> CfStore.parse(set.remoteId)?.let { st ->
            Group { row { LinkRow(Brands.Cloudflare, DBT, "Look inside", "What the ${st.word} holds on Cloudflare now") { state.push(st.screen(set.project)) } } }
        }
        set.serviceKind == Service.CLOUDFLARE -> CfRemote.parse(set.remoteId)?.let { r ->
            Group {
                row {
                    LinkRow(Brands.Cloudflare, DBT, "Check with Cloudflare", "See its values as Cloudflare has them now") {
                        state.push(if (r.worker) Screen.CloudflareWorker(r.accountId, r.name) else Screen.CloudflarePages(r.accountId, r.name))
                    }
                }
            }
        }
    }
}
