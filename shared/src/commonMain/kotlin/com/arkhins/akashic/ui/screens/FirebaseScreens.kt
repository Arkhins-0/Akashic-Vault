package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Web
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.sync.FbApp
import com.arkhins.akashic.sync.FbConfig
import com.arkhins.akashic.sync.FbPlatform
import com.arkhins.akashic.sync.FbProject
import com.arkhins.akashic.sync.FbSha
import com.arkhins.akashic.sync.FirebaseClient
import com.arkhins.akashic.sync.FirebaseException
import com.arkhins.akashic.sync.GoogleAppUnknown
import com.arkhins.akashic.sync.KeyState
import com.arkhins.akashic.sync.SignInResult
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.BentoLead
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Section
import androidx.compose.material.icons.rounded.VerifiedUser
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.EnvFile
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Firebase's own amber. */
private val FB = Tint.FIREBASE

/** Firebase as a tile on the You tab. */
@Composable
fun firebaseTile(state: AppState): GridTile {
    val v by state.firebase.state.collectAsState()
    return GridTile(Brands.Firebase, if (v == KeyState.NotSetUp) Tint.NEUTRAL else FB, "Firebase", v.line()) { state.push(Screen.Firebase) }
}

/** Firebase as a row among the connected services. */
@Composable
fun FirebaseLinkRow(state: AppState) {
    val v by state.firebase.state.collectAsState()
    LinkRow(Brands.Firebase, if (v == KeyState.NotSetUp) Tint.NEUTRAL else FB, "Firebase", v.line()) { state.push(Screen.Firebase) }
}

@Composable
fun FirebaseScreen(state: AppState) {
    val v by state.firebase.state.collectAsState()
    LaunchedEffect(Unit) { state.firebase.load() }
    when (v) {
        KeyState.NotSetUp -> NotHere(state, "Firebase", Brands.Firebase)
        KeyState.SignedOut -> FirebaseConnect(state)
        is KeyState.SignedIn -> FirebaseHome(state)
    }
}

/** Not connected yet: one Google sign-in, read only. Nothing secret is kept. */
@Composable
private fun FirebaseConnect(state: AppState) {
    val busy = state.isRunning("firebase-connect")
    var error by remember { mutableStateOf<String?>(null) }
    var unknown by remember { mutableStateOf<GoogleAppUnknown?>(null) }
    val scope = rememberCoroutineScope()
    Page {
        TopBar({ state.pop() })
        DetailHeader("Firebase", "Connect", "Projects, apps and their config", FB) { TintTile(Brands.Firebase, FB, 84.dp) }
        StatTiles(listOf(
            Stat(Brands.Google, Tint.LOGIN, "Google", "Sign in"),
            Stat(Icons.Rounded.Info, FB, "Read", "Only"),
            Stat(Icons.Rounded.Key, Tint.NEUTRAL, "None", "Kept"),
        ), words = true)
        val u = unknown
        if (u != null) GoogleAppSetup(state, u)
        else SoftNote("Google asks once which account to use and lets Akashic read your Firebase projects. It can't change anything, and no key is stored: the app asks Google again each time.", Tint.NEUTRAL, Icons.Rounded.Info)
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        androidx.compose.foundation.layout.Box(FormPadding.padding(top = 12.dp).sinkAway()) { BusyButton(if (u != null) "Try again" else "Sign in with Google", busy) {
            error = null
            state.run("firebase-connect") {
                try {
                    when (val r = state.firebase.connect()) {
                        is SignInResult.Done -> Unit
                        is SignInResult.Failed -> error = r.message
                        SignInResult.Denied, SignInResult.Expired -> error = "Google sign-in didn't finish. Try again."
                    }
                    unknown = null
                } catch (e: GoogleAppUnknown) { unknown = e }
            }
        } }
    }
}

/**
 * Google refused this copy of the app: what to register, each part a tap to copy. Adding the SHA-1 to
 * the matching Android app in Firebase makes Google's Android client for it on its own.
 */
@Composable
private fun GoogleAppSetup(state: AppState, u: GoogleAppUnknown) {
    val uri = LocalUriHandler.current
    SoftNote("Google doesn't know this copy of Akashic yet, so it closed at once. Add its SHA-1 to the matching Android app in Firebase › Project settings, wait a minute, then try again.", Tint.DANGER, Icons.Rounded.WarningAmber)
    Group {
        row { CopyRow(state, Icons.Rounded.Apps, "Package", u.pkg, "Package", u.pkg, FB) }
        if (u.sha1.isNotBlank()) row { CopyRow(state, Icons.Rounded.Key, "SHA-1", u.sha1, "SHA-1", u.sha1, FB) }
        row { LinkRow(Icons.AutoMirrored.Rounded.OpenInNew, FB, "Open Firebase", "Project settings › Your apps") { runCatching { uri.openUri(FirebaseClient.CONSOLE) } } }
    }
}

/** Signed in: every Firebase project the account can see. */
@Composable
private fun FirebaseHome(state: AppState) {
    var projects by state.fetchedState<List<FbProject>>("firebase-projects")
    var error by remember { mutableStateOf<String?>(null) }
    var needsGoogle by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var accountsOpen by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val sets by state.vault.envFiles.collectAsState()
    val who by state.firebase.state.collectAsState()
    LaunchedEffect(round) {
        val ask = round > 0
        state.run("firebase-projects") {
            val c = state.firebase.client ?: return@run
            error = null; needsGoogle = false
            val t = runCatching { state.firebase.accessToken(ask = ask) }.getOrNull()
            if (t == null) { needsGoogle = true; return@run }
            val done = withTimeoutOrNull(45_000) {
                try { projects = c.projects(t) } catch (e: FirebaseException) { if (e.status == 401) needsGoogle = true else error = e.message }
                true
            }
            if (done == null) error = "Firebase is taking too long to answer. Tap Reload to try again."
        }
    }
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open the Firebase console") { runCatching { uri.openUri(FirebaseClient.CONSOLE) } }
            RefreshAction { projects = null; round++ }
            ToolbarAction(Icons.Rounded.SwitchAccount, "Accounts") { accountsOpen = true }
        }
        val list = projects
        val name = (who as? KeyState.SignedIn)?.name?.takeIf { '@' in it }
        DetailHeader("Firebase", "Projects", listOfNotNull(name, list?.let { "${it.size} project${if (it.size == 1) "" else "s"}" }).joinToString(" · "), FB) { TintTile(Brands.Firebase, FB, 84.dp) }
        when {
            needsGoogle -> {
                SoftNote("Google needs you to say yes again before Firebase can be read.", FB, Icons.Rounded.Info)
                MainButton("Continue with Google", FormPadding.padding(top = 8.dp).sinkAway()) { round++ }
            }
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> Busy()
            list.isEmpty() -> SoftNote("This Google account has no Firebase projects.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                val kept = list.count { p -> sets.any { it.kind == "firebase" && it.project.equals(p.id, true) } }
                BentoLead(
                    Bento(Brands.Firebase, FB, "Projects", "${list.size}", dots = list.take(3).map { FB to it.name }) {},
                    listOf(
                        Bento(Icons.Rounded.Save, Tint.ENV, "In the vault", "$kept") {},
                        Bento(Icons.Rounded.Storage, Tint.CLOUD, "Storage", "${list.count { it.bucket.isNotBlank() }}") {},
                    ),
                )
                val keptSets = sets.count { it.kind == "firebase" }
                if (keptSets > 0) {
                    LayerHeader(Icons.Rounded.Folder, Tint.PROJECT, "Kept in projects")
                    BentoGroup(listOf(Bento(Icons.Rounded.Save, Tint.PROJECT, if (keptSets == 1) "Config set" else "Config sets", "$keptSets", if (kept == 1) "In 1 project" else "In $kept projects") {}))
                }
                LayerHeader(Brands.Firebase, FB, "Projects", "${list.size}")
                Group {
                    list.forEach { p ->
                        val saved = sets.count { it.kind == "firebase" && it.project.equals(p.id, true) }
                        row {
                            LinkRow(Brands.Firebase, FB, p.name, listOfNotNull(p.id.takeIf { it != p.name }, if (saved > 0) "$saved in the vault" else null).joinToString(" · ")) {
                                state.push(Screen.FirebaseProject(p.id, p.name))
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmSignOut) SignOutSheet("Firebase", "Google access", "Google", { confirmSignOut = false }) { confirmSignOut = false; state.firebase.signOut(); state.signedOutOf("firebase"); projects = null; round++ }
    if (accountsOpen) FirebaseAccountsSheet(state, { accountsOpen = false }, { confirmSignOut = true }) { projects = null; round++ }
}

/** The Google accounts Firebase is read with: a tap reads with another, one more is added through Google. */
@Composable
private fun FirebaseAccountsSheet(state: AppState, onDismiss: () -> Unit, onSignOut: () -> Unit, onChanged: () -> Unit) {
    val accounts by state.firebase.accounts.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    val busy = state.isRunning("firebase-connect")
    com.arkhins.akashic.ui.components.KitSheet("Firebase accounts", FB, Brands.Firebase, onDismiss) { close ->
        androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            accounts.forEach { a ->
                ChoiceRow(a.name, a.orgName.takeIf { it.isNotBlank() && it != a.name }, a.current, FB, Brands.Google) {
                    if (!a.current) { state.firebase.use(a.at); state.signedOutOf("firebase"); close { onChanged() } }
                }
            }
        }
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        Group {
            row {
                LinkRow(Icons.Rounded.Add, FB, if (busy) "Waiting for Google…" else "Add a Google account") {
                    if (busy) return@LinkRow
                    error = null
                    state.run("firebase-connect") {
                        try {
                            when (val r = state.firebase.connect(another = true)) {
                                is SignInResult.Done -> { state.say(state.appScope, "Reading Firebase as ${r.login}"); close { onChanged() } }
                                is SignInResult.Failed -> error = r.message
                                else -> error = "Google sign-in didn't finish. Try again."
                            }
                        } catch (e: GoogleAppUnknown) { error = "Google doesn't know this copy of Akashic (${e.pkg}). Add its SHA-1 to that Android app in Firebase." }
                    }
                }
            }
            row { LinkRow(Icons.AutoMirrored.Rounded.Logout, Tint.NEUTRAL, "Disconnect ${accounts.firstOrNull { it.current }?.name ?: "Google"}") { close { onSignOut() } } }
        }
    }
}

/** "2026-12-10T08:15:00.123Z" as "10 Dec 2026"; null when it isn't a date. */
internal fun rulesDate(rfc3339: String): String? {
    val p = rfc3339.take(10).split("-")
    val y = p.getOrNull(0)?.toIntOrNull() ?: return null
    val m = p.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    val d = p.getOrNull(2)?.toIntOrNull() ?: return null
    return "$d ${listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[m - 1]} $y"
}

/** One app as Firebase has it, with its config and, for Android, the certificates it's registered with. */
private class FbAppLoad(val app: FbApp, val config: FbConfig?, val shas: List<FbSha>)

/** One project: where its parts live, and each app's config against the vault. */
@Composable
fun FirebaseProjectScreen(state: AppState, projectId: String, name: String) {
    var project by remember(projectId) { mutableStateOf<FbProject?>(null) }
    var apps by remember(projectId) { mutableStateOf<List<FbAppLoad>?>(null) }
    var rules by remember(projectId) { mutableStateOf<com.arkhins.akashic.sync.FbRules?>(null) }
    var error by remember(projectId) { mutableStateOf<String?>(null) }
    var round by remember(projectId) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val sets by state.vault.envFiles.collectAsState()
    LaunchedEffect(projectId, round) {
        val c = state.firebase.client ?: return@LaunchedEffect
        error = null
        val t = try { state.firebase.accessToken(ask = true) } catch (e: GoogleAppUnknown) {
            error = "Google doesn't know this copy of Akashic (${e.pkg}). Add its SHA-1 ${e.sha1} to that Android app in Firebase."; return@LaunchedEffect
        } catch (e: Exception) { null } ?: run { error = "Google sign-in was closed."; return@LaunchedEffect }
        val done = withTimeoutOrNull(60_000) {
            try {
                coroutineScope {
                    val p = async { c.projects(t).firstOrNull { it.id == projectId } }
                    // Firestore and Storage, from their published rules; left out when that can't be read.
                    val r = async { runCatching { c.rules(t, projectId) }.getOrNull() }
                    val list = c.apps(t, projectId)
                    // Each app's config and certificates are read side by side; one refused leaves only its own blank.
                    apps = list.map { a ->
                        async {
                            val config = runCatching { c.config(t, a) }.getOrNull()
                            val shas = if (a.platform == FbPlatform.ANDROID) runCatching { c.shas(t, a.id) }.getOrDefault(emptyList()) else emptyList()
                            FbAppLoad(a, config, shas)
                        }
                    }.awaitAll()
                    project = p.await()
                    rules = r.await()
                }
            } catch (e: FirebaseException) { error = e.message }
            true
        }
        if (done == null) error = "Firebase is taking too long to answer. Tap Reload to try again."
    }
    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open in the Firebase console") { runCatching { uri.openUri("${FirebaseClient.CONSOLE}/project/$projectId/settings/general") } }
            RefreshAction { apps = null; round++ }
        }
        val list = apps
        DetailHeader("Firebase", name, projectId.takeIf { it != name }, FB) { TintTile(Brands.Firebase, FB, 84.dp) }
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> Busy()
            else -> {
                StatTiles(listOf(
                    Stat(Icons.Rounded.Android, Tint.CODE, "${list.count { it.app.platform == FbPlatform.ANDROID }}", "Android"),
                    Stat(Brands.Apple, Tint.NEUTRAL, "${list.count { it.app.platform == FbPlatform.IOS }}", "iOS"),
                    Stat(Icons.Rounded.Web, Tint.LOGIN, "${list.count { it.app.platform == FbPlatform.WEB }}", "Web"),
                ))
                project?.let { p ->
                    LayerHeader(Icons.Rounded.Tune, FB, "Project", "tap to copy")
                    Group {
                        row { CopyRow(state, Icons.Rounded.Badge, "Project ID", p.id, "Project ID", p.id, FB) }
                        if (p.number.isNotBlank()) row { CopyRow(state, Icons.Rounded.Numbers, "Project number", p.number, "Project number", p.number, FB) }
                        rules?.firestore?.forEach { d ->
                            row {
                                LinkRow(
                                    Icons.Rounded.Storage, FB, "Firestore · ${d.name}",
                                    listOfNotNull("Database", rulesDate(d.updated)?.let { "rules published $it" }).joinToString(" · "),
                                ) { runCatching { uri.openUri("${FirebaseClient.CONSOLE}/project/$projectId/firestore/databases/${if (d.name == "(default)") "-default-" else d.name}/data") } }
                            }
                        }
                        // Newer projects leave the old bucket field blank: the rules still name the bucket.
                        val buckets = (listOf(p.bucket).filter { it.isNotBlank() } + rules?.storage.orEmpty().map { it.name }).distinct()
                        buckets.forEach { b -> row { CopyRow(state, Icons.Rounded.Folder, "Storage bucket", b, "Storage bucket", b, FB) } }
                        if (p.hosting.isNotBlank()) row { CopyRow(state, Icons.Rounded.Language, "Hosting", "${p.hosting}.web.app", "Hosting address", "https://${p.hosting}.web.app", FB) }
                        if (p.database.isNotBlank()) row { CopyRow(state, Icons.Rounded.Storage, "Realtime Database", p.database, "Database", p.database, FB) }
                        if (p.location.isNotBlank()) row { CopyRow(state, Icons.Rounded.Place, "Location", p.location, "Location", p.location, FB) }
                    }
                }
                if (list.isEmpty()) SoftNote("No apps in this project yet.", Tint.NEUTRAL, Icons.Rounded.Info)
                list.forEach { l ->
                    FbAppSection(state, projectId, l, sets) { made -> state.say(scope, "Saved ${made.project} · ${l.app.platform.label}") }
                }
            }
        }
    }
}

private fun FbPlatform.icon(): ImageVector = when (this) {
    FbPlatform.ANDROID -> Icons.Rounded.Android
    FbPlatform.IOS -> Brands.Apple
    FbPlatform.WEB -> Icons.Rounded.Web
}

private fun FbPlatform.tint(): Tint = when (this) {
    FbPlatform.ANDROID -> Tint.CODE
    FbPlatform.IOS -> Tint.NEUTRAL
    FbPlatform.WEB -> Tint.LOGIN
}

/** The vault's set for this app: the one holding its app ID, else the only one for its kind of app with no app ID. */
internal fun firebaseSetFor(sets: List<EnvFile>, projectId: String, app: FbApp): EnvFile? {
    val mine = sets.filter { it.kind == "firebase" && it.project.equals(projectId, true) }
    fun appIds(s: EnvFile) = s.entries.filter { !it.gone && it.key.startsWith("appId") }.map { it.value }
    // A set with another app's ID is that other app's, even when it's the only one of its kind.
    return mine.firstOrNull { s -> s.entries.any { !it.gone && it.value == app.id } }
        ?: mine.filter { it.environment == app.platform.environment && appIds(it).isEmpty() }.singleOrNull()
}

/** Whether the set holds every config value as Firebase has it. */
internal fun firebaseSetMatches(set: EnvFile, config: FbConfig): Boolean =
    config.entries.all { e -> set.entries.any { !it.gone && it.key == e.key && it.value == e.value } }

/** One app: its config values to copy, its file, and where the vault stands. */
@Composable
private fun FbAppSection(state: AppState, projectId: String, l: FbAppLoad, sets: List<EnvFile>, onSaved: (EnvFile) -> Unit) {
    val a = l.app
    val scope = rememberCoroutineScope()
    val config = l.config
    val held = firebaseSetFor(sets, projectId, a)
    val same = held != null && config != null && firebaseSetMatches(held, config)
    LayerHeader(a.platform.icon(), a.platform.tint(), a.name.ifBlank { a.platform.label }, listOfNotNull(a.platform.label.takeIf { a.name.isNotBlank() }, a.namespace.takeIf { it.isNotBlank() }).joinToString(" · ")) {
        if (config != null && config.entries.isNotEmpty() && !same) ToolbarAction(Icons.Rounded.Save, if (held == null) "Save as a config" else "Update the config") {
            val entries = config.entries
            val made = if (held == null) state.vault.saveEnv(EnvFile(project = projectId, environment = a.platform.environment, kind = "firebase", entries = entries))
            else state.vault.saveEnv(held.copy(entries = held.entries.filter { old -> entries.none { it.key == old.key } } + entries))
            onSaved(made)
        }
    }
    when {
        config == null -> SoftNote("Firebase didn't give this app's config.", Tint.NEUTRAL, Icons.Rounded.Info)
        else -> {
            ChipRowFor(held, same) { held?.let { state.push(Screen.EnvView(it.id)) } }
            Group {
                if (config.file.isNotBlank()) row {
                    LinkRow(Icons.Rounded.FolderZip, a.platform.tint(), config.fileName, "Copy the whole file") { state.copy(scope, config.fileName, config.file) }
                }
                config.entries.forEach { e -> row { CopyRow(state, Icons.Rounded.Key, e.key, e.value, e.key, e.value, a.platform.tint()) } }
                l.shas.forEach { s -> row { CopyRow(state, Icons.Rounded.Fingerprint, s.type, s.hash, "${s.type} fingerprint", s.hash, a.platform.tint()) } }
            }
            if (a.platform == FbPlatform.ANDROID) FbSigningKeys(state, l, held)
        }
    }
}

/**
 * Which saved keystore signs this Android app: each fingerprint Firebase holds, matched against the
 * certificates of every keystore in the vault. A fingerprint no keystore has means the key that
 * signs the app isn't saved here, or Firebase holds an old one.
 */
@Composable
private fun FbSigningKeys(state: AppState, l: FbAppLoad, held: EnvFile?) {
    val keystores by state.vault.keystores.collectAsState()
    val matches = l.shas.map { s ->
        s to keystores.firstNotNullOfOrNull { ks ->
            ks.aliases.firstOrNull { al -> al.cert?.let { it.sha1.equals(s.hash, true) || it.sha256.equals(s.hash, true) } == true }?.let { ks to it }
        }
    }
    Section("Signing key")
    Group {
        if (l.shas.isEmpty()) row {
            LinkRow(Icons.Rounded.WarningAmber, Tint.API, "No fingerprint in Firebase", "Google sign-in won't work until the SHA-1 of the key that signs ${l.app.namespace.ifBlank { "the app" }} is added")
        }
        // One row per keystore found, then one per fingerprint nothing matches.
        matches.mapNotNull { it.second }.distinctBy { it.first.id to it.second.alias }.forEach { (ks, alias) ->
            row { LinkRow(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, ks.name, "Signs it · ${alias.alias}", value = "Open") { state.push(Screen.KeystoreView(ks.id)) } }
        }
        matches.filter { it.second == null }.forEach { (s, _) ->
            row {
                LinkRow(
                    Icons.Rounded.WarningAmber, Tint.API, "No saved keystore has this ${s.type}", s.hash.take(17) + "… · save the keystore that signs the app", value = "Add",
                ) { state.push(Screen.KeystoreAdd(held?.projectId.orEmpty(), held?.repo.orEmpty())) }
            }
        }
    }
}

/** Where the vault stands for an app: kept the same, kept with other values, or not kept. */
@Composable
private fun ChipRowFor(held: EnvFile?, same: Boolean, open: () -> Unit) {
    androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.padding(start = 20.dp, bottom = 8.dp)) {
        when {
            held == null -> Chip("Not in the vault", Tint.NEUTRAL)
            same -> Chip("In the vault", Tint.ENV, selected = true, onClick = open)
            else -> Chip("The vault differs", Tint.KEYSTORE, selected = true, onClick = open)
        }
    }
}
