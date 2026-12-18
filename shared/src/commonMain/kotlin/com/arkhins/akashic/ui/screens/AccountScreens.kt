package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.AccountState
import com.arkhins.akashic.sync.AuthException
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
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
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.softCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The words for an [AccountState] on the You tab. */
fun AccountState.line(): Pair<String, String> = when (this) {
    AccountState.NotSetUp -> "Sync" to "Not set up in this build"
    AccountState.SignedOut -> "Sync" to "Sign in to use your other devices"
    is AccountState.Unverified -> "Verify your email" to email
    is AccountState.SignedIn -> email to "Signed in"
}

private enum class Mode { CREATE, SIGN_IN }

@Composable
fun AccountScreen(state: AppState) {
    val account by state.account.state.collectAsState()
    LaunchedEffect(Unit) { state.account.load() }
    when (val a = account) {
        AccountState.NotSetUp -> NotSetUp(state)
        AccountState.SignedOut -> SignedOut(state)
        is AccountState.Unverified -> Unverified(state, a.email)
        is AccountState.SignedIn -> SignedIn(state, a.email, a.name)
    }
}

@Composable
private fun Header(state: AppState, eyebrow: String, title: String, subtitle: String?, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    TopBar({ state.pop() })
    DetailHeader(eyebrow, title, subtitle, Tint.API) { TintTile(icon, Tint.API, 84.dp) }
}

@Composable
private fun NotSetUp(state: AppState) {
    Page {
        Header(state, "Account", "Sync isn't set up", "This build has no Firebase settings. Everything still works on this device", Icons.Rounded.CloudOff)
        ConnectedServices(state)
    }
}

@Composable
private fun SignedOut(state: AppState) {
    var mode by remember { mutableStateOf(Mode.CREATE) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val emailOk = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+").matches(email.trim())
    val (hint, strong) = passwordHint(password)
    val canGo = !busy && emailOk && when (mode) {
        Mode.CREATE -> strong && password == confirm
        Mode.SIGN_IN -> password.isNotEmpty()
    }

    fun go() {
        if (!canGo) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        busy = true; error = null; info = null
        scope.launch {
            try {
                if (mode == Mode.CREATE) state.account.create(email, password) else state.account.signIn(email, password)
                password = ""; confirm = ""
            } catch (e: AuthException) {
                error = e.text
            } finally {
                busy = false
            }
        }
    }

    Page(bottomBar = {
        BusyButton(if (mode == Mode.CREATE) "Create account" else "Sign in", busy, enabled = canGo) { go() }
    }) {
        Header(
            state, "Account",
            if (mode == Mode.CREATE) "Make an account" else "Sign in",
            "Your master password never leaves this device", Icons.Rounded.CloudSync,
        )
        val google = state.platform.googleSignIn
        val googleClient = com.arkhins.akashic.sync.FirebaseApp.googleClientId
        if (google != null && googleClient != null) {
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    if (busy) return@OutlinedButton
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    busy = true; error = null; info = null
                    scope.launch {
                        try {
                            val token = google(googleClient)
                            if (token != null) state.account.signInWithGoogle(token)
                        } catch (e: AuthException) {
                            error = e.text
                        } catch (e: Exception) {
                            error = "Google sign-in didn't work on this device. Try again, or use your email and password."
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = FormPadding.sinkAway().fillMaxWidth().heightIn(min = 52.dp),
                shape = CircleShape,
            ) {
                Icon(com.arkhins.akashic.ui.components.Brands.Google, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Continue with Google", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            com.arkhins.akashic.ui.components.Section("Or with email")
        }
        ChipRow(FormPadding.padding(bottom = 8.dp)) {
            Chip("Create account", Tint.API, selected = mode == Mode.CREATE, onClick = { mode = Mode.CREATE; error = null; info = null })
            Chip("Sign in", Tint.API, selected = mode == Mode.SIGN_IN, onClick = { mode = Mode.SIGN_IN; error = null; info = null })
        }
        Group {
            row {
                FormField(
                    Icons.Rounded.MarkEmailUnread, Tint.API, "Email", email, { email = it.trim(); error = null }, keyboardType = KeyboardType.Email,
                    error = if (email.isNotEmpty() && !emailOk) "That email address doesn't look right" else null,
                )
            }
            row {
                FormSecret(
                    Icons.Rounded.Password, Tint.API, if (mode == Mode.CREATE) "Account password · ${hint ?: "At least 10 characters"}" else "Account password",
                    password, { password = it; error = null }, imeAction = if (mode == Mode.CREATE) ImeAction.Next else ImeAction.Done, onDone = { go() },
                )
            }
            if (mode == Mode.CREATE) row {
                FormSecret(
                    Icons.Rounded.Password, Tint.API, "Type it again", confirm, { confirm = it }, imeAction = ImeAction.Done, onDone = { go() },
                    error = if (confirm.isNotEmpty() && confirm != password) "The two don't match" else null,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        info?.let { SoftNote(it, Tint.API, Icons.Rounded.MarkEmailUnread) }
        if (mode == Mode.SIGN_IN) {
            TextButton({
                if (!emailOk) { error = "Type your email above first"; return@TextButton }
                busy = true; error = null
                scope.launch {
                    try {
                        state.account.sendPasswordReset(email)
                        info = "If there's an account for ${email.trim()}, a reset link is on its way. Open it, choose a new password, then sign in here."
                    } catch (e: AuthException) {
                        error = e.text
                    } finally { busy = false }
                }
            }, Modifier.padding(horizontal = 12.dp), enabled = !busy) { Text("Forgot your password?", style = MaterialTheme.typography.titleSmall) }
        }
        ConnectedServices(state)
    }
}

@Composable
private fun Unverified(state: AppState, email: String) {
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var now by remember { mutableLongStateOf(nowMillis()) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    // Check now and then while the page is open, so it moves on by itself once the link is opened.
    LaunchedEffect(email) {
        repeat(40) {
            delay(8_000)
            runCatching { state.account.checkVerified() }
        }
    }
    LaunchedEffect(Unit) { while (true) { now = nowMillis(); delay(1000) } }
    val wait = ((state.account.resendAllowedAt - now) / 1000).coerceAtLeast(0)

    Page(bottomBar = {
        Column {
            BusyButton("I've opened the link", busy) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                busy = true; message = null
                scope.launch {
                    try {
                        if (!state.account.checkVerified()) message = "Not verified yet. Open the link in the email first, and check the spam folder too." to false
                    } catch (e: AuthException) {
                        message = e.text to false
                    } finally { busy = false }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                {
                    busy = true; message = null
                    scope.launch {
                        try {
                            state.account.resendVerification()
                            message = "Sent again to $email." to true
                        } catch (e: AuthException) {
                            message = e.text to false
                        } finally { busy = false }
                    }
                },
                Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !busy && wait == 0L, shape = CircleShape,
                border = BorderStroke(1.dp, Tint.API.color.copy(alpha = 0.45f)),
            ) { Text(if (wait > 0) "Send again in $wait s" else "Send the email again", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Tint.API.color) }
            TextButton({ state.account.signOut() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy, shape = CircleShape) {
                Text("Use a different email", style = MaterialTheme.typography.titleMedium)
            }
        }
    }) {
        Header(state, "Account", "Check your email", null, Icons.Rounded.MarkEmailUnread)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(Tint.API).padding(16.dp)) {
            Text("WE SENT A LINK TO", style = MaterialTheme.typography.labelSmall, color = Tint.API.color)
            Spacer(Modifier.height(2.dp))
            Text(email, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(
                "Open the email from Firebase and tap the link. This page moves on by itself once it's done. Sync starts only after the address is verified.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        message?.let { (text, good) -> SoftNote(text, if (good) Tint.ENV else Tint.DANGER, if (good) Icons.Rounded.MarkEmailUnread else Icons.Rounded.WarningAmber) }
    }
}

@Composable
private fun SignedIn(state: AppState, email: String, name: String = "") {
    var changing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    Page {
        // The name when the sign-in has one; the email when it doesn't.
        Header(state, "Account", name.ifBlank { email }, email.takeIf { name.isNotBlank() }, Icons.Rounded.VerifiedUser)
        Row(Modifier.padding(start = 24.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Email verified", Tint.ENV)
        }
        SyncSection(state)
        ConnectedServices(state)
        LayerHeader(Icons.Rounded.VerifiedUser, Tint.API, "Account")
        CfgGrid {
            tile { m -> CfgTile(Icons.Rounded.Password, Tint.API, "Account password", m, line = "Not your master password", onClick = { changing = true }) }
            tile { m ->
                CfgTile(Icons.Rounded.LockReset, Tint.API, "Email me a reset link", m, onClick = {
                    state.run("account-reset") {
                        try { state.account.sendPasswordReset(email); state.say(state.appScope, "Reset link sent to $email") }
                        catch (e: AuthException) { state.say(state.appScope, e.text) }
                    }
                })
            }
        }
        Spacer(Modifier.height(8.dp))
        Group {
            row { LinkRow(Icons.AutoMirrored.Rounded.Logout, Tint.DANGER, "Sign out", danger = true) { confirmSignOut = true } }
            row { LinkRow(Icons.Rounded.DeleteOutline, Tint.DANGER, "Delete account", danger = true) { confirmDelete = true } }
        }
    }

    if (changing) ChangeAccountPasswordSheet(state) { changing = false }
    if (confirmSignOut) {
        ConfirmSheet("Sign out?", "Your vault stays on this device. Sign in again any time.", "Sign out", Icons.AutoMirrored.Rounded.Logout, danger = false,
            onCancel = { confirmSignOut = false }) { confirmSignOut = false; state.account.signOut() }
    }
    if (confirmDelete) {
        ConfirmSheet(
            "Delete your account?", "The account $email and its encrypted cloud copy are removed from Firebase. The vault on this device stays as it is.",
            "Delete account", Icons.Rounded.DeleteOutline, onCancel = { confirmDelete = false },
        ) {
            confirmDelete = false
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.run("account-delete") {
                try {
                    runCatching { state.sync.deleteCloudCopy() }
                    state.account.deleteAccount(); state.say(state.appScope, "Account deleted")
                } catch (e: AuthException) { state.say(state.appScope, e.text) }
            }
        }
    }
}

@Composable
private fun ChangeAccountPasswordSheet(state: AppState, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val (hint, strong) = passwordHint(password)
    KitSheet("Account password", Tint.API, Icons.Rounded.Password, onDismiss) { close ->
        Group(Modifier.padding(horizontal = 0.dp)) {
            row { FormSecret(Icons.Rounded.Password, Tint.API, "New password · ${hint ?: "At least 10 characters"}", password, { password = it; error = null }) }
            row { FormSecret(Icons.Rounded.Password, Tint.API, "Type it again", confirm, { confirm = it }, error = if (confirm.isNotEmpty() && confirm != password) "The two don't match" else null, imeAction = ImeAction.Done) }
        }
        error?.let { Spacer(Modifier.height(8.dp)); Text(it, style = MaterialTheme.typography.bodyMedium, color = Tint.DANGER.color) }
        Spacer(Modifier.height(18.dp))
        BusyButton("Change password", busy, enabled = strong && password == confirm && !busy) {
            busy = true
            scope.launch {
                try {
                    state.account.changePassword(password)
                    close { state.say(scope, "Account password changed") }
                } catch (e: AuthException) {
                    error = e.text
                } finally { busy = false }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}

/** The main pill, with a small spinner while it works. */
@Composable
fun BusyButton(text: String, busy: Boolean, enabled: Boolean = !busy, onClick: () -> Unit) {
    if (busy) {
        Row(Modifier.fillMaxWidth().height(56.dp).softCard(Tint.API, CircleShape), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Tint.API.color)
            Spacer(Modifier.width(12.dp))
            Text("One moment…", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    } else {
        MainButton(text, Modifier.fillMaxWidth(), enabled = enabled, onClick = onClick)
    }
}

@Suppress("unused")
private val unusedShape = RoundedCornerShape(0.dp)

/**
 * Sync: what happened last and "Sync now". When the cloud holds a vault made on another device, its
 * master password brings it here, with this device's items added to it.
 */
@Composable
private fun SyncSection(state: AppState) {
    val sync by state.sync.state.collectAsState()
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    val busy = state.isRunning("account-join")
    var error by remember { mutableStateOf<String?>(null) }
    LayerHeader(Icons.Rounded.CloudSync, Tint.API, "Sync")
    when (val s = sync) {
        is com.arkhins.akashic.sync.SyncState.OtherVault -> {
            SoftNote(
                "The cloud has a vault from ${s.device.ifBlank { "another device" }}. Its master password moves this device's items into it and becomes this device's.",
                Tint.API, Icons.Rounded.CloudSync,
            )
            Group { row { FormSecret(Icons.Rounded.Lock, Tint.API, "The cloud vault's master password", password, { password = it; error = null }, error = error, imeAction = ImeAction.Done) } }
            Column(FormPadding.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BusyButton("Use the cloud vault", busy, enabled = password.isNotEmpty()) {
                    error = null
                    val pw = password
                    state.run("account-join") {
                        val ok = runCatching { state.sync.joinCloudVault(pw) }.getOrElse { false }
                        if (ok) {
                            password = ""
                            state.github.resave()
                            state.vercel.resave()
                            state.neon.resave()
                            state.supabase.resave()
                            state.cloudflare.resave()
                            state.netlify.resave()
                            state.firebase.resave()
                            // The fingerprint key held the old vault key.
                            state.platform.biometrics?.takeIf { it.isOn() }?.let {
                                it.turnOff(); state.say(state.appScope, "Done. Turn fingerprint unlock on again in Security.")
                            } ?: state.say(state.appScope, "This device now uses the cloud vault")
                        } else error = "That password doesn't open the cloud vault."
                    }
                }
            }
        }
        else -> {
            val line = when (s) {
                com.arkhins.akashic.sync.SyncState.Off -> "Starts once your email is verified"
                com.arkhins.akashic.sync.SyncState.Working -> "Syncing…"
                is com.arkhins.akashic.sync.SyncState.Synced -> "Synced ${com.arkhins.akashic.platform.localStamp(s.at)} · end-to-end encrypted"
                is com.arkhins.akashic.sync.SyncState.Failed -> s.message
                else -> ""
            }
            val failed = s is com.arkhins.akashic.sync.SyncState.Failed
            BentoGroup(listOf(
                Bento(
                    Icons.Rounded.CloudSync, if (failed) Tint.DANGER else Tint.API, "Sync now",
                    figure = when (s) {
                        is com.arkhins.akashic.sync.SyncState.Synced -> "Synced"
                        com.arkhins.akashic.sync.SyncState.Working -> "Working"
                        is com.arkhins.akashic.sync.SyncState.Failed -> "Failed"
                        else -> "Off"
                    },
                    figureTint = when { failed -> Tint.DANGER; s is com.arkhins.akashic.sync.SyncState.Synced -> Tint.ENV; else -> null },
                    line = line,
                ) { state.run("sync") { state.sync.syncNow() } },
            ))
        }
    }
}
