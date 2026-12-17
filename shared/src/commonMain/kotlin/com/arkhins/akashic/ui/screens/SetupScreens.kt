package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.CheckCircle
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.softCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Print
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.PlatformBackHandler
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.FlatCard
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.NoteCard
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.ui.components.VaultMark
import kotlinx.coroutines.launch

private enum class SetupStep { WELCOME, PASSWORD, RECOVERY, RESTORE, ACCOUNT }

@Composable
fun SetupFlow(state: AppState) {
    var step by remember { mutableStateOf(SetupStep.WELCOME) }
    var recoveryCode by remember { mutableStateOf("") }

    PlatformBackHandler(enabled = step == SetupStep.PASSWORD || step == SetupStep.RESTORE) { step = SetupStep.WELCOME }
    when (step) {
        SetupStep.WELCOME -> Welcome(
            fromAccount = state.sync.available,
            onStart = { step = SetupStep.PASSWORD },
            onAccount = { step = SetupStep.ACCOUNT },
            onRestore = { step = SetupStep.RESTORE },
        )
        SetupStep.ACCOUNT -> FromAccount(state, onBack = { step = SetupStep.WELCOME })
        SetupStep.RESTORE -> RestoreScreen(state, onBack = { step = SetupStep.WELCOME })
        SetupStep.PASSWORD -> CreatePassword(state, onBack = { step = SetupStep.WELCOME }) { code ->
            recoveryCode = code
            step = SetupStep.RECOVERY
        }
        SetupStep.RECOVERY -> RecoveryCodeShown(
            state = state,
            code = recoveryCode,
            title = "Recovery kit",
            intro = "Opens your vault if you forget the master password. Shown only now.",
            doneLabel = "Open my vault",
        ) {
            recoveryCode = ""
            state.setupInProgress = false
            // A new vault opens on the short tour; a restored or synced one belongs to someone who knows the app.
            state.tutorial = true
        }
    }
}

@Composable
private fun Welcome(fromAccount: Boolean, onStart: () -> Unit, onAccount: () -> Unit, onRestore: () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 860.dp) WideWelcome(fromAccount, onStart, onAccount, onRestore)
        else Page(bottomBar = {
            Column {
                MainButton("Create vault", Modifier.fillMaxWidth(), onClick = onStart)
                if (fromAccount) TextButton(onAccount, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
                    Text("Bring my vault from my account", style = MaterialTheme.typography.titleMedium)
                }
                TextButton(onRestore, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Restore from a backup file", style = MaterialTheme.typography.titleMedium) }
            }
        }) {
            PageHeader("Akashic Vault", subtitle = "Codes and secrets, on this device") { VaultMark() }
            WelcomePoints()
        }
    }
}

@Composable
private fun WelcomePoints() {
    Group {
        row { LinkRow(Icons.Rounded.Shield, Tint.CODE, "2FA codes", "Scan a QR code or import them") }
        row { LinkRow(Icons.Rounded.Lock, Tint.LOGIN, "One master password", "Everything is encrypted with it") }
        row { LinkRow(Icons.Rounded.CloudOff, Tint.ENV, "Works offline", "Sync is optional") }
    }
}

/** On a computer: what Akashic is on the left, the three ways in on the right, side by side. */
@Composable
private fun WideWelcome(fromAccount: Boolean, onStart: () -> Unit, onAccount: () -> Unit, onRestore: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 1040.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                VaultMark(88.dp)
                Spacer(Modifier.height(24.dp))
                Text("Codes and secrets, on this device", style = MaterialTheme.typography.titleSmall, color = c.primary)
                Text("Akashic Vault", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp), color = c.onBackground)
                Spacer(Modifier.height(20.dp))
                WelcomePoints()
            }
            Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Get started", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = c.onBackground, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                StartChoice(Icons.Rounded.Add, Tint.CODE, "New vault", "Start empty on this computer", main = true, onClick = onStart)
                if (fromAccount) StartChoice(Icons.Rounded.CloudSync, Tint.API, "From my account", "Bring the vault you sync to this computer", onClick = onAccount)
                StartChoice(Icons.Rounded.Restore, Tint.RECOVERY, "From a backup file", "Open an .akashic file you saved", onClick = onRestore)
            }
        }
    }
}

/** One way to start, as a card: its tile, a title and a line, and an arrow. */
@Composable
private fun StartChoice(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Tint, title: String, detail: String, main: Boolean = false, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 84.dp)
            .then(if (main) Modifier.clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.primaryContainer) else Modifier.softCard(tint, RoundedCornerShape(22.dp)))
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.arkhins.akashic.ui.components.TintTile(icon, tint, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Setup → "From my account": signs in to the Akashic account and opens the vault it syncs with
 * that vault's master password. An empty vault is made first only to hold the sign-in; it takes
 * on the cloud vault (its key, password and recovery code), or goes again when this is left.
 */
@Composable
private fun FromAccount(state: AppState, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var master by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val canGo = email.contains('@') && password.isNotEmpty() && master.isNotEmpty() && !busy

    fun leave() {
        if (busy) return
        // The empty vault made here only to hold the sign-in goes again, so setup starts clean.
        if (made && state.vault.itemCount == 0) { state.account.forget(); state.vault.destroy() }
        onBack()
    }
    fun go(signIn: suspend () -> Boolean) {
        if (busy || master.isEmpty()) return
        busy = true; error = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            error = try {
                if (!made) { state.vault.create(master.toCharArray()); made = true }
                when {
                    !signIn() -> null
                    state.account.verifiedUid() == null && !state.account.checkVerified() -> "Open the link in the verification email first, then try again."
                    !state.sync.hasOtherVault() -> "This account has no vault in the cloud yet. Go back and create a new vault."
                    !state.sync.joinCloudVault(master) -> "That master password doesn't open the vault in this account."
                    else -> {
                        master = ""; password = ""
                        state.say(scope, "Your vault is here")
                        state.setupInProgress = false
                        null
                    }
                }
            } catch (e: com.arkhins.akashic.sync.AuthException) {
                e.text
            } catch (e: Exception) {
                e.message?.takeIf { it.isNotBlank() } ?: "${e::class.simpleName ?: "Error"} with no message."
            }
            busy = false
        }
    }

    PlatformBackHandler(enabled = true) { leave() }
    Page(bottomBar = { BusyButton("Bring my vault", busy, enabled = canGo) { go { state.account.signIn(email.trim(), password); true } } }) {
        PageTop(if (busy) null else ({ leave() }), "Set up", "From my account", "Sign in, then open the vault you sync", Tint.API, Icons.Rounded.CloudSync)
        val google = state.platform.googleSignIn
        val googleClient = com.arkhins.akashic.sync.FirebaseApp.googleClientId
        Group {
            row { FormSecret(Icons.Rounded.Password, Tint.CODE, "The vault's master password", master, { master = it; error = null }) }
        }
        if (google != null && googleClient != null) {
            OutlinedButton(
                onClick = {
                    go {
                        val token = google(googleClient)
                        if (token != null) { state.account.signInWithGoogle(token); true } else false
                    }
                },
                enabled = master.isNotEmpty() && !busy,
                modifier = FormPadding.padding(top = 12.dp).sinkAway().fillMaxWidth().heightIn(min = 52.dp),
                shape = CircleShape,
            ) {
                Icon(com.arkhins.akashic.ui.components.Brands.Google, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Continue with Google", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            com.arkhins.akashic.ui.components.Section("Or with email")
        } else com.arkhins.akashic.ui.components.Section("Your account")
        Group {
            row { FormField(Icons.Rounded.Email, Tint.API, "Email", email, { email = it.trim(); error = null }, keyboardType = androidx.compose.ui.text.input.KeyboardType.Email) }
            row {
                FormSecret(
                    Icons.Rounded.Password, Tint.API, "Account password", password, { password = it; error = null },
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done, onDone = { if (canGo) go { state.account.signIn(email.trim(), password); true } },
                )
            }
        }
        error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        SoftNote("The master password stays on this device. Afterwards, sign in to GitHub and your other services again: those sign-ins aren't kept in the cloud.", Tint.NEUTRAL, Icons.Rounded.Info)
    }
}

@Composable
private fun CreatePassword(state: AppState, onBack: () -> Unit, onCreated: (String) -> Unit) {
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val (hint, okay) = passwordHint(p1)
    val matches = p2.isEmpty() || p1 == p2
    val canCreate = okay && p1 == p2 && !busy

    fun create() {
        if (!canCreate) return
        busy = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val code = state.vault.create(p1.toCharArray())
            p1 = ""; p2 = ""
            onCreated(code)
        }
    }

    Page(bottomBar = { BusyButton("Create vault", busy, enabled = canCreate) { create() } }) {
        PageTop(if (busy) null else onBack, "Set up", "Master password", "The one password that opens the vault", Tint.CODE, Icons.Rounded.Password)
        Group {
            row { FormSecret(Icons.Rounded.Password, Tint.CODE, hint?.let { "Master password · $it" } ?: "Master password", p1, { p1 = it }) }
            row {
                FormSecret(
                    Icons.Rounded.Password, Tint.CODE, "Type it again", p2, { p2 = it },
                    error = if (!matches) "The passwords don't match" else null, imeAction = androidx.compose.ui.text.input.ImeAction.Done, onDone = ::create,
                )
            }
        }
        SoftNote("Nobody can reset it. If you forget it, only your recovery code opens the vault.", Tint.DANGER, Icons.Rounded.WarningAmber)
    }
}

/** Shows a recovery code once, with copy and an "I saved it" switch. Used at setup and when making a new one. */
@Composable
fun RecoveryCodeShown(
    state: AppState,
    code: String,
    title: String,
    intro: String,
    doneLabel: String,
    onBack: (() -> Unit)? = null,
    onDone: () -> Unit,
) {
    var saved by remember { mutableStateOf(false) }
    var sheetSaved by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    fun saveSheet() {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val account = (state.account.state.value as? com.arkhins.akashic.sync.AccountState.SignedIn)?.email.orEmpty()
        val page = com.arkhins.akashic.vault.EmergencyKit.page(code, com.arkhins.akashic.keystore.formatDate(com.arkhins.akashic.platform.nowMillis()), account)
        state.platform.saveTextFile("akashic-emergency-sheet.html", page) { ok ->
            if (ok) sheetSaved = true
            state.say(scope, if (ok) "Emergency sheet saved. Open it to print" else "The sheet wasn't saved")
        }
    }
    fun copy() {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.platform.clipboard.copySecret(code, clearAfterMillis = 60_000)
        state.say(scope, "Copied. Clears in 60 s")
    }
    Page(bottomBar = {
        MainButton(doneLabel, Modifier.fillMaxWidth(), enabled = saved) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onDone()
        }
    }) {
        PageTop(onBack, "Recovery code", title, intro, Tint.RECOVERY, Icons.Rounded.Key)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(Tint.RECOVERY).padding(start = 18.dp, end = 12.dp, top = 22.dp, bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(
                    code.replace("-", " "),
                    style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    color = Tint.RECOVERY.ink,
                )
            }
            SectionAction(Icons.Rounded.ContentCopy, "Copy code", Tint.RECOVERY) { copy() }
        }
        Group {
            row { com.arkhins.akashic.ui.components.LinkRow(androidx.compose.material.icons.Icons.Rounded.Print, Tint.RECOVERY, "Emergency sheet", "A page to print: the code and the way back in") { saveSheet() } }
            row { FormToggle(Icons.Rounded.CheckCircle, Tint.RECOVERY, "I saved it somewhere safe", saved) { saved = it } }
        }
        if (sheetSaved) com.arkhins.akashic.ui.components.SoftNote("The saved file holds the code in plain text. Print it, then delete the file.", Tint.API, androidx.compose.material.icons.Icons.Rounded.WarningAmber)
    }
}
