package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.SkeletonRows
import com.arkhins.akashic.ui.components.RefreshAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.GitHubChecks
import com.arkhins.akashic.sync.AccountKey
import com.arkhins.akashic.sync.AccountKeyKind
import com.arkhins.akashic.sync.GitHubException
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import kotlinx.coroutines.launch

private fun AccountKeyKind.word(): String = when (this) { AccountKeyKind.SSH -> "SSH key"; AccountKeyKind.SIGNING -> "Signing key"; AccountKeyKind.GPG -> "GPG key" }
private fun AccountKeyKind.icon() = when (this) { AccountKeyKind.SSH -> Icons.Rounded.Terminal; AccountKeyKind.SIGNING -> Icons.Rounded.Draw; AccountKeyKind.GPG -> Icons.Rounded.VerifiedUser }
private fun AccountKeyKind.section(): String = when (this) { AccountKeyKind.SSH -> "SSH keys"; AccountKeyKind.SIGNING -> "Signing keys"; AccountKeyKind.GPG -> "GPG keys" }

/** "2025-12-01T…" older than a year from [now] (both as ISO dates). */
private fun overAYear(iso: String, now: Long): Boolean {
    val p = iso.take(10).split('-').mapNotNull { it.toIntOrNull() }
    if (p.size != 3) return false
    val days = (p[0] - 1970) * 365L + p[0].minus(1969) / 4 + (p[1] - 1) * 30L + p[2]
    return now / 86_400_000L - days > 365
}

/**
 * The GitHub account's keys: SSH keys for git, SSH keys that sign commits, and GPG keys. Each
 * shows whether the vault holds it and how long since it was used; keys can be added from the
 * vault or pasted, and removed.
 */
@Composable
fun GitHubKeysScreen(state: AppState) {
    val sets by state.vault.envFiles.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    var keys by remember { mutableStateOf<List<AccountKey>?>(null) }
    var refused by remember { mutableStateOf<List<AccountKeyKind>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<AccountKey?>(null) }
    var removing by remember { mutableStateOf<AccountKey?>(null) }
    val scope = rememberCoroutineScope()
    val now = remember { com.arkhins.akashic.platform.nowMillis() }

    LaunchedEffect(round) {
        val c = state.github.client ?: return@LaunchedEffect
        val t = state.github.token() ?: run { error = "Sign in to GitHub first."; return@LaunchedEffect }
        error = null
        try {
            val (list, no) = c.accountKeys(t)
            keys = list; refused = no
        } catch (e: GitHubException) { error = e.message }
    }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Add, "Add a key") { adding = true }
            RefreshAction { keys = null; round++ }
        }
        DetailHeader("GitHub", "Keys", "SSH, signing and GPG keys on the account", GH) { TintTile(Icons.Rounded.Key, GH, 84.dp) }
        val list = keys
        when {
            error != null -> SoftNote(error!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            list == null -> SkeletonRows()
            else -> {
                val inVault = list.associate { it.id to GitHubChecks.keyInVault(it, sets, apiKeys) }
                StatTiles(listOf(
                    Stat(Icons.Rounded.Terminal, GH, "${list.count { it.kind == AccountKeyKind.SSH }}", "SSH"),
                    Stat(Icons.Rounded.Draw, Tint.API, "${list.count { it.kind == AccountKeyKind.SIGNING }}", "Signing"),
                    Stat(Icons.Rounded.Lock, Tint.ENV, "${inVault.count { it.value.isNotEmpty() }}", "In vault"),
                ))
                if (refused.isNotEmpty()) {
                    Group {
                        row {
                            LinkRow(Icons.Rounded.Lock, Tint.DANGER, "This token can't read ${refused.joinToString(" or ") { if (it == AccountKeyKind.GPG) "GPG keys" else it.section().lowercase() }}",
                                "Make a token with the key scopes, then change it", value = "Change") { state.push(Screen.GitHub) }
                        }
                    }
                }
                AccountKeyKind.entries.filter { it !in refused }.forEach { kind ->
                    val mine = list.filter { it.kind == kind }
                    Section(kind.section())
                    if (mine.isEmpty()) SoftNote("None on the account.", Tint.NEUTRAL)
                    Group {
                        mine.forEach { k ->
                            val found = inVault[k.id].orEmpty()
                            val stale = k.lastUsed.isNotBlank() && overAYear(k.lastUsed, now) || k.lastUsed.isBlank() && kind == AccountKeyKind.SSH && overAYear(k.createdAt, now)
                            row {
                                LinkRow(
                                    kind.icon(), if (found.isNotEmpty()) Tint.ENV else if (stale) Tint.API else Tint.NEUTRAL,
                                    k.title.ifBlank { kind.word() },
                                    listOfNotNull(
                                        GitHubChecks.keyLabel(k),
                                        repoDate(k.createdAt)?.let { "added $it" },
                                        k.lastUsed.takeIf { it.isNotBlank() }?.let { repoDate(it) }?.let { "used $it" },
                                        k.expiresAt.takeIf { it.isNotBlank() }?.let { repoDate(it) }?.let { "runs out $it" },
                                        if (found.isNotEmpty()) "in the vault" else null,
                                        if (stale) "not used in a year" else null,
                                    ).joinToString(" · "),
                                ) { open = k }
                            }
                        }
                    }
                }
            }
        }
    }

    open?.let { k ->
        val found = GitHubChecks.keyInVault(k, sets, apiKeys)
        KitSheet(k.title.ifBlank { k.kind.word() }, GH, k.kind.icon(), { open = null }) { close ->
            Text(k.kind.word() + (repoDate(k.createdAt)?.let { ", added $it" } ?: ""), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(k.key.ifBlank { k.keyId }.take(600), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(12.dp))
            if (found.isNotEmpty()) SoftNote("In the vault: ${found.joinToString(", ")}", Tint.ENV, Icons.Rounded.Lock)
            else if (k.kind != AccountKeyKind.GPG) SoftNote("Not in the vault. Keep its private key somewhere safe, or remove it if no device uses it.", Tint.NEUTRAL)
            Spacer(Modifier.height(12.dp))
            ChipRow {
                Chip("Copy public key", GH, onClick = { state.copy(scope, "Public key", k.key.ifBlank { k.keyId }) })
            }
            Spacer(Modifier.height(16.dp))
            MainButton("Remove from GitHub", Modifier.fillMaxWidth(), destructive = true) { close { removing = k } }
            Spacer(Modifier.height(8.dp))
            TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Close", style = MaterialTheme.typography.titleMedium) }
        }
    }
    removing?.let { k ->
        ConfirmSheet(
            "Remove ${k.title.ifBlank { k.kind.word() }}?",
            when (k.kind) {
                AccountKeyKind.SSH -> "Devices that push with this key will be refused by GitHub."
                AccountKeyKind.SIGNING -> "Commits signed with it will no longer show as verified."
                AccountKeyKind.GPG -> "Commits signed with it will no longer show as verified."
            },
            "Remove", Icons.Rounded.DeleteOutline, danger = true, onCancel = { removing = null },
        ) {
            removing = null
            state.run("github-key-remove:${k.id}") {
                val c = state.github.client ?: return@run
                val t = state.github.token() ?: return@run
                try { c.removeKey(t, k); state.say(state.appScope, "Removed from GitHub"); keys = null; round++ } catch (e: GitHubException) { state.say(state.appScope, e.message ?: "GitHub refused") }
            }
        }
    }
    if (adding) AddKeySheet(state, onDismiss = { adding = false }) { keys = null; round++ }
}

/** Adds a public key to the account: pasted, or one the vault already holds. */
@Composable
private fun AddKeySheet(state: AppState, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val sets by state.vault.envFiles.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    var kind by remember { mutableStateOf(AccountKeyKind.SSH) }
    var title by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    val busy = state.isRunning("github-key-add")
    var error by remember { mutableStateOf<String?>(null) }
    // Public keys the vault holds, to pick instead of pasting.
    val fromVault = remember(sets, apiKeys) {
        (apiKeys.flatMap { a -> listOf(a.key, a.keyId).filter { GitHubChecks.isSshPublicKey(it) }.map { a.title to it.trim() } } +
            sets.flatMap { s -> s.entries.filter { GitHubChecks.isSshPublicKey(it.value) }.map { "${s.project} · ${it.key}" to it.value.trim() } }).distinctBy { it.second }
    }
    val ok = when (kind) {
        AccountKeyKind.GPG -> key.contains("BEGIN PGP PUBLIC KEY BLOCK")
        else -> GitHubChecks.isSshPublicKey(key)
    }
    KitSheet("Add a key", GH, Icons.Rounded.Key, onDismiss) { close ->
        ChipRow {
            AccountKeyKind.entries.forEach { k -> Chip(k.word(), GH, selected = kind == k, onClick = { kind = k; error = null }) }
        }
        Spacer(Modifier.height(12.dp))
        VaultTextField(title, { title = it }, if (kind == AccountKeyKind.GPG) "Name" else "Title, like the device", inCard = true)
        Spacer(Modifier.height(6.dp))
        VaultTextField(key, { key = it; error = null }, if (kind == AccountKeyKind.GPG) "Public key block" else "Public key (ssh-ed25519 AAAA…)", singleLine = false, minLines = 3, inCard = true)
        if (kind != AccountKeyKind.GPG && fromVault.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("FROM THE VAULT", style = MaterialTheme.typography.labelSmall, color = GH.ink)
            ChipRow { fromVault.take(8).forEach { (name, k) -> Chip(name, GH, selected = key.trim() == k, onClick = { key = k; if (title.isBlank()) title = name }) } }
        }
        Spacer(Modifier.height(6.dp))
        Text("Only the public part goes to GitHub. Never paste a private key here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { Spacer(Modifier.height(8.dp)); SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        Spacer(Modifier.height(16.dp))
        val private = key.contains("PRIVATE KEY")
        MainButton(
            when { busy -> "Adding…"; private -> "That's a private key"; key.isBlank() -> "Paste a public key"; !ok -> "Not a public key"; else -> "Add to GitHub" },
            Modifier.fillMaxWidth(), enabled = ok && !busy && !private,
        ) {
            val c = state.github.client ?: return@MainButton
            val t = state.github.token() ?: return@MainButton
            val (name, pub, which) = Triple(title.trim().ifBlank { "Akashic" }, key, kind)
            state.run("github-key-add") {
                try {
                    c.addKey(t, which, name, pub)
                    close { onAdded(); state.say(state.appScope, "Added to GitHub") }
                } catch (e: GitHubException) {
                    error = if (e.status == 403 || e.status == 404) "This token can't add keys. It needs the key scopes; change it on the GitHub page." else e.message
                    state.say(state.appScope, error ?: "GitHub refused")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}
