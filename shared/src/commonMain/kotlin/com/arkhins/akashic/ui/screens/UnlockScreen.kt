package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Password
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.PageTop
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.wipe
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.PlatformBackHandler
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.VaultMark
import com.arkhins.akashic.vault.RecoveryCode
import kotlinx.coroutines.launch

@Composable
fun UnlockScreen(state: AppState) {
    var recovering by remember { mutableStateOf(false) }
    PlatformBackHandler(enabled = recovering) { recovering = false }
    if (recovering) RecoverWithCode(state) { recovering = false } else PasswordUnlock(state) { recovering = true }
}

@Composable
private fun PasswordUnlock(state: AppState, onForgot: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val focus = remember { FocusRequester() }
    val bio = state.platform.biometrics?.takeIf { it.isOn() }
    val count = state.vault.itemCount

    fun unlock() {
        if (password.isEmpty() || busy) return
        busy = true; error = null
        scope.launch {
            val ok = state.vault.unlock(password.toCharArray())
            busy = false
            if (ok) {
                password = ""
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                state.touch()
            } else {
                error = "That password isn't right"
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    fun fingerprint() {
        val b = bio ?: return
        scope.launch {
            val key = b.unlock() ?: return@launch
            val ok = state.vault.unlockWithKey(key)
            key.wipe()
            if (ok) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress); state.touch()
            } else {
                // The stored key no longer matches (vault replaced): fall back to the password.
                b.turnOff()
                error = "Fingerprint unlock was reset. Use your master password"
            }
        }
    }

    LaunchedEffect(Unit) {
        if (bio != null) fingerprint() else runCatching { focus.requestFocus() }
    }

    Page {
        PageHeader(
            "Unlock",
            subtitle = when (count) { 0 -> "Your vault is empty"; 1 -> "1 item · on this device"; else -> "$count items · on this device" },
        ) { VaultMark() }
        Group { row { FormSecret(Icons.Rounded.Lock, Tint.CODE, "Master password", password, { password = it; error = null }, error = error, imeAction = ImeAction.Go, onDone = ::unlock, focusRequester = focus) } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BusyButton("Unlock", busy, enabled = password.isNotEmpty()) { unlock() } }
            // Fingerprint is a button beside Unlock, not a row of words.
            if (bio != null) {
                Box(
                    Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Tint.CODE.soft).clickable { fingerprint() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Fingerprint, "Use fingerprint", Modifier.size(28.dp), tint = Tint.CODE.ink) }
            }
        }
        TextButton(onForgot, Modifier.align(Alignment.CenterHorizontally)) { Text("Forgot it?", style = MaterialTheme.typography.titleSmall) }
    }
}

@Composable
private fun RecoverWithCode(state: AppState, onBack: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val (hint, okay) = passwordHint(p1)
    val canReset = RecoveryCode.looksValid(code) && okay && p1 == p2 && !busy

    fun reset() {
        if (!canReset) return
        busy = true; error = null
        scope.launch {
            val ok = state.vault.recover(code, p1.toCharArray())
            busy = false
            if (ok) {
                state.platform.biometrics?.turnOff()
                code = ""; p1 = ""; p2 = ""
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                state.say(scope, "New master password set")
            } else {
                error = "That recovery code isn't right"
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    Page(bottomBar = { BusyButton("Set new password", busy, enabled = canReset) { reset() } }) {
        PageTop(onBack, "Unlock", "Recovery", "Opens the vault and sets a new master password", Tint.RECOVERY, Icons.Rounded.LockReset)
        Group {
            row { FormField(Icons.Rounded.Key, Tint.RECOVERY, "Recovery code", code, { code = it; error = null }, "25 letters and numbers", error = error, mono = true) }
            row { FormSecret(Icons.Rounded.Password, Tint.CODE, hint?.let { "New master password · $it" } ?: "New master password", p1, { p1 = it }) }
            row {
                FormSecret(
                    Icons.Rounded.Password, Tint.CODE, "Type it again", p2, { p2 = it },
                    error = if (p2.isNotEmpty() && p1 != p2) "The passwords don't match" else null, imeAction = ImeAction.Done, onDone = ::reset,
                )
            }
        }
    }
}
