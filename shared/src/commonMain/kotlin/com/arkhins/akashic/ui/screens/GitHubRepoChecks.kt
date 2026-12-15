package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.GitHubChecks
import com.arkhins.akashic.dev.LeakMatch
import com.arkhins.akashic.dev.RemoteSync
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.SyncState
import com.arkhins.akashic.dev.WorkflowUsage
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.ActionsScope
import com.arkhins.akashic.sync.GitHubException
import com.arkhins.akashic.sync.RemoteSecret
import com.arkhins.akashic.sync.RemoteVariable
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.ProjectItem
import kotlinx.coroutines.launch
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue

/** One place of a repo's Actions values as GitHub holds them now: repo-wide ([environment] null) or one environment. */
class LiveScope(val environment: String?, val secrets: List<RemoteSecret>, val variables: List<RemoteVariable>) {
    val label: String get() = environment?.let { "$it environment" } ?: "Repository"
    val values: List<RemoteValue> get() =
        (secrets.map { RemoteValue(it.name, null, it.name, sensitive = true, stamp = it.updatedAt) } +
            variables.map { RemoteValue(it.name, it.value, it.name, sensitive = false, stamp = it.updatedAt) }).distinctBy { it.key }
    val count: String get() = listOfNotNull(
        secrets.size.takeIf { it > 0 }?.let { if (it == 1) "1 secret" else "$it secrets" },
        variables.size.takeIf { it > 0 }?.let { if (it == 1) "1 variable" else "$it variables" },
    ).joinToString(" · ").ifEmpty { "Nothing set" }
}

/** What a leak check found: the alerts, or why there are none to show. */
private sealed interface Leaks {
    class Found(val list: List<LeakMatch>) : Leaks
    data object Off : Leaks
    /** Scanning is on, but its alerts can't be read with this sign-in: they're on GitHub's Security tab. */
    class OnUnread(val pushProtection: Boolean) : Leaks
    /** A private repo GitHub doesn't scan without paid Secret Protection: nothing to turn on. */
    data object NotOffered : Leaks
    data object NoAccess : Leaks
}

/** A vault set made from one place on GitHub: variables with their values, secrets as names to fill in. */
fun setFromGitHub(fullName: String, live: LiveScope, project: ProjectItem?): EnvFile {
    val entries = live.variables.map { EnvEntry(it.name, it.value, secret = false) } + live.secrets.map { EnvEntry(it.name, "", secret = true) }
    val at = nowMillis()
    return EnvFile(
        project = fullName, environment = live.environment ?: GITHUB_REPO_SCOPE, kind = Service.GITHUB.id, entries = entries,
        projectId = project?.id.orEmpty(),
        synced = RemoteSync.baseAfter(live.values, entries, at, { true }, fold = true),
        seen = RemoteCopy(at, live.values),
    )
}

/**
 * On a repo's page: its Actions secrets and variables, place by place, as GitHub has them now and
 * against the vault's copy; what its workflows use; and GitHub's alerts for leaked keys.
 */
@Composable
fun RepoChecksSection(state: AppState, fullName: String, holders: List<ProjectItem>) {
    val envs by state.vault.envFiles.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    var live by remember(fullName) { mutableStateOf<List<LiveScope>?>(null) }
    var liveError by remember(fullName) { mutableStateOf<String?>(null) }
    var usage by remember(fullName) { mutableStateOf<WorkflowUsage?>(null) }
    var leaks by remember(fullName) { mutableStateOf<Leaks?>(null) }
    var round by remember(fullName) { mutableStateOf(0) }
    var saving by remember(fullName) { mutableStateOf<List<LiveScope>?>(null) }
    var showUsage by remember(fullName) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var turningOn by remember(fullName) { mutableStateOf(false) }
    val owner = fullName.substringBefore('/')
    val repo = fullName.substringAfter('/')

    LaunchedEffect(fullName, round) {
        val client = state.github.client ?: return@LaunchedEffect
        val token = state.github.token() ?: return@LaunchedEffect
        liveError = null
        val scopes = try {
            val names = runCatching { client.environments(token, owner, repo) }.getOrDefault(emptyList())
            (listOf<String?>(null) + names).map { env ->
                val s = ActionsScope(owner, repo, env)
                LiveScope(env, client.secrets(token, s), client.variables(token, s))
            }
        } catch (e: GitHubException) { liveError = e.message; null }
        live = scopes
        // What the workflows name, against everything they can reach: the repo, its environments and its organisation.
        usage = try {
            val files = client.workflows(token, owner, repo)
            if (files.isEmpty()) null else {
                val org = runCatching { client.orgSecrets(token, owner, repo) }.getOrDefault(emptyList())
                val orgVars = runCatching { client.orgVariables(token, owner, repo) }.getOrDefault(emptyList())
                GitHubChecks.usage(
                    files,
                    repoSecrets = scopes?.firstOrNull { it.environment == null }?.secrets.orEmpty().map { it.name },
                    definedSecrets = scopes.orEmpty().flatMap { s -> s.secrets.map { it.name } } + org,
                    definedVariables = scopes.orEmpty().flatMap { s -> s.variables.map { it.name } } + orgVars,
                )
            }
        } catch (e: GitHubException) { null }
        leaks = try {
            Leaks.Found(GitHubChecks.leaks(client.leakAlerts(token, owner, repo), state.vault.envFiles.value, state.vault.apiKeys.value))
        } catch (e: GitHubException) {
            // GitHub says "not found" both when scanning is off and when its alerts can't be read:
            // the repo's own settings tell which.
            val settings = runCatching { client.scanning(token, owner, repo) }.getOrNull()
            when {
                settings?.scanning == true -> Leaks.OnUnread(settings.pushProtection)
                settings?.offered == false -> Leaks.NotOffered
                e.status == 404 -> Leaks.Off
                else -> Leaks.NoAccess
            }
        }
    }

    // The vault's sets for this repo, by place (null = repo-wide).
    val saved = envs.filter { it.serviceKind == Service.GITHUB }.mapNotNull { s ->
        ActionsScope.of(s.project, s.environment)?.takeIf { it.owner.equals(owner, true) && it.repo.equals(repo, true) }?.let { it.environment?.lowercase() to s }
    }.toMap()

    LayerHeader(Icons.Rounded.Key, GH, "Secrets and variables") { SectionAction(Icons.Rounded.Refresh, "Check again", GH) { live = null; usage = null; leaks = null; round++ } }
    val scopes = live
    when {
        liveError != null -> SoftNote(liveError!!, Tint.DANGER, Icons.Rounded.WarningAmber)
        scopes == null -> com.arkhins.akashic.ui.components.SkeletonRows(2)
        else -> {
            val missing = scopes.filter { saved[it.environment?.lowercase()] == null && (it.secrets.isNotEmpty() || it.variables.isNotEmpty()) }
            // One tile per place (the repository, each environment): what GitHub holds, and how the saved copy stands.
            // An environment with nothing in it (Vercel makes Production and Preview just to report deploys) has no tile.
            val tiles = scopes.filter { it.environment == null || it.secrets.isNotEmpty() || it.variables.isNotEmpty() || saved[it.environment.lowercase()] != null }.map { sc ->
                val set = saved[sc.environment?.lowercase()]
                val rows = set?.let { RemoteSync.rows(it.entries, it.synced, sc.values, { true }, fold = true) }
                val n = sc.secrets.size + sc.variables.size
                val st = if (set == null || rows == null) TileState("Tap to save", Tint.NEUTRAL)
                    else syncTileState(rows, set.synced == null, RemoteSync.emptyNames(set.entries) { true }.size)
                EnvTile(sc.label, n, if (n == 1) "value" else "values", st, onCompare = set?.let { s -> { state.comparing = s.id } }) { if (set != null) state.push(Screen.EnvView(set.id)) else saving = listOf(sc) }
            }
            if (tiles.isNotEmpty()) TileCard { EnvTileGrid(tiles, GH) }
            if (missing.size > 1) Group {
                row { LinkRow(Icons.Rounded.CloudDownload, GH, "Save all ${missing.size} in Akashic", "Each place becomes a config, ready to sync", value = "Save") { saving = missing } }
            }
            val names = scopes.flatMap { s -> s.secrets.map { it.name } + s.variables.map { "${it.name}=${it.value}" } }
            if (names.isNotEmpty()) {
                // The names at a glance, with each variable's value; secrets show as names only.
                ChipRow(FormPadding.padding(top = 6.dp, bottom = 4.dp)) {
                    scopes.flatMap { it.secrets }.map { it.name }.distinct().take(12).forEach { Chip(it, Tint.API) }
                    scopes.flatMap { it.variables }.distinctBy { it.name }.take(8).forEach { Chip("${it.name} = ${it.value.take(24)}") }
                }
            }
        }
    }

    // ---- workflows ----
    usage?.let { u ->
        LayerHeader(Icons.Rounded.PlayCircle, GH, "Workflows")
        Group {
            if (u.missingSecrets.isNotEmpty()) row {
                LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, if (u.missingSecrets.size == 1) "1 secret used but not set" else "${u.missingSecrets.size} secrets used but not set",
                    u.missingSecrets.joinToString(", ") + ". Runs that need them will fail")
            }
            if (u.missingVariables.isNotEmpty()) row {
                LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, if (u.missingVariables.size == 1) "1 variable used but not set" else "${u.missingVariables.size} variables used but not set",
                    u.missingVariables.joinToString(", "))
            }
            if (u.unusedSecrets.isNotEmpty()) row {
                LinkRow(Icons.Rounded.Info, Tint.NEUTRAL, if (u.unusedSecrets.size == 1) "1 secret no workflow uses" else "${u.unusedSecrets.size} secrets no workflow uses",
                    u.unusedSecrets.joinToString(", ") + ". Maybe left over")
            }
            if (u.missingSecrets.isEmpty() && u.missingVariables.isEmpty()) row {
                LinkRow(Icons.Rounded.CheckCircle, Tint.ENV, "Everything the workflows use is set",
                    "${u.files} ${if (u.files == 1) "workflow" else "workflows"} · ${u.secrets.size} secrets · ${u.variables.size} variables")
            }
            row {
                LinkRow(Icons.Rounded.PlayCircle, GH, "Which workflow uses what", null, value = if (showUsage) "Hide" else "See") { showUsage = !showUsage }
            }
        }
        if (showUsage) Group {
            (u.secrets.map { it to true } + u.variables.map { it to false }).forEach { (entry, secret) ->
                val missingIt = entry.key in (if (secret) u.missingSecrets else u.missingVariables)
                row {
                    LinkRow(if (secret) Icons.Rounded.Lock else Icons.Rounded.Sync, if (missingIt) Tint.DANGER else if (secret) Tint.API else Tint.ENV,
                        entry.key, (if (missingIt) "Not set · " else "") + entry.value.distinct().joinToString(", "))
                }
            }
        }
    }

    // ---- leaked secrets ----
    when (val l = leaks) {
        null -> {}
        is Leaks.Found -> {
            LayerHeader(Icons.Rounded.WarningAmber, Tint.DANGER, "Leaked secrets")
            Group {
                if (l.list.isEmpty()) row { LinkRow(Icons.Rounded.CheckCircle, Tint.ENV, "No open leak alerts", "GitHub's secret scanning found no keys in this repo") }
                l.list.forEach { m ->
                    row {
                        LinkRow(Icons.Rounded.WarningAmber, Tint.DANGER, m.alert.type,
                            listOfNotNull(
                                if (m.matches.isNotEmpty()) "It's ${m.matches.joinToString(", ")}. Change it" else "Not in the vault",
                                repoDate(m.alert.createdAt)?.let { "found $it" },
                                if (m.alert.bypassed) "pushed past protection" else null,
                            ).joinToString(" · "),
                            value = "Open",
                        ) { if (m.alert.url.isNotBlank()) runCatching { uri.openUri(m.alert.url) } }
                    }
                }
            }
        }
        Leaks.Off -> {
            // After turning it on in the browser, the refresh looks again.
            LayerHeader(Icons.Rounded.WarningAmber, Tint.DANGER, "Leaked secrets") { SectionAction(Icons.Rounded.Refresh, "Check again", GH) { leaks = null; round++ } }
            Group {
                row {
                    // One tap turns it on from here; a token that may not change the repo opens GitHub's own page.
                    LinkRow(Icons.Rounded.Info, Tint.NEUTRAL, "Secret scanning is off", "Turn it on to hear when a key is pushed to this repo", value = if (turningOn) "Turning on" else "Turn on") {
                        val client = state.github.client
                        if (!turningOn) {
                            turningOn = true
                            scope.launch {
                                val token = state.github.token()
                                val done = client != null && token != null && runCatching { client.turnOnScanning(token, owner, repo) }.isSuccess &&
                                    runCatching { client.scanning(token, owner, repo)?.scanning == true }.getOrDefault(false)
                                turningOn = false
                                if (done) { state.say(scope, "Secret scanning is on"); leaks = null; round++ }
                                else { state.say(scope, "Turn it on at GitHub"); runCatching { uri.openUri("https://github.com/$fullName/settings/security_analysis") } }
                            }
                        }
                    }
                }
            }
        }
        Leaks.NotOffered -> {
            LayerHeader(Icons.Rounded.WarningAmber, Tint.DANGER, "Leaked secrets")
            Group {
                row {
                    LinkRow(Icons.Rounded.Info, Tint.NEUTRAL, "Not scanned on GitHub", "Private repos get secret scanning only with GitHub's paid Secret Protection")
                }
            }
        }
        is Leaks.OnUnread -> {
            LayerHeader(Icons.Rounded.WarningAmber, Tint.DANGER, "Leaked secrets") { SectionAction(Icons.Rounded.Refresh, "Check again", GH) { leaks = null; round++ } }
            Group {
                row {
                    LinkRow(
                        Icons.Rounded.CheckCircle, Tint.ENV, "Secret scanning is on",
                        (if (l.pushProtection) "Push protection on" else "Push protection off") + " · its alerts open on GitHub",
                        value = "Alerts",
                    ) { runCatching { uri.openUri("https://github.com/$fullName/security/secret-scanning") } }
                }
            }
        }
        Leaks.NoAccess -> {}
    }

    saving?.let { list ->
        val project = holders.firstOrNull()
        val secrets = list.sumOf { it.secrets.size }
        ConfirmSheet(
            if (list.size == 1) "Save ${list[0].label.lowercase()} in Akashic?" else "Save ${list.size} places in Akashic?",
            "Variables come with their values. " +
                (if (secrets > 0) "GitHub never shows secrets, so ${if (secrets == 1) "1 comes" else "$secrets come"} as names to paste values into. " else "") +
                (if (project != null) "They go in ${project.name}." else "They go under $fullName."),
            "Save", Icons.Rounded.CloudDownload, danger = false, onCancel = { saving = null },
        ) {
            val made = list.map { state.vault.saveEnv(setFromGitHub(fullName, it, project)) }
            saving = null
            made.singleOrNull()?.let { state.push(Screen.EnvView(it.id)) }
        }
    }
}
