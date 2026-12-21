package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.components.AppIconMark
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
    var prompting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val focus = remember { FocusRequester() }
    val bio = state.platform.biometrics?.takeIf { it.isOn() }
    val count = state.vault.shownCount
    val c = MaterialTheme.colorScheme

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
        if (prompting) return
        prompting = true
        scope.launch {
            try {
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
            } finally {
                prompting = false
            }
        }
    }

    // The fingerprint prompt opens by itself: when this screen first shows, and again each time the
    // user comes back to the app (opened, or the phone unlocked into it). It waits until the app is
    // really in front. "Use password" closes it until the next return.
    // The password box never takes focus by itself: the keyboard comes up only when the box is tapped.
    LaunchedEffect(state.returns) {
        if (bio != null && !state.lockedByHand) fingerprint()
    }
    val focusManager = LocalFocusManager.current

    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
            // A tap anywhere but the password box lets go of it and puts the keyboard away.
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 8.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Column(Modifier.widthIn(max = 440.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIconMark(80.dp)
                    Spacer(Modifier.height(20.dp))
                    Text("Unlock", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp), color = c.onBackground)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (count) { 0 -> "Your vault is empty"; 1 -> "1 item · on this device"; else -> "$count items · on this device" },
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                    )
                    if (bio != null) {
                        Spacer(Modifier.height(36.dp))
                        FingerprintButton(prompting) { fingerprint() }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (prompting) "Touch the sensor" else "Tap to use fingerprint",
                            style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(if (bio != null) 36.dp else 32.dp))
                    Group { row { FormSecret(Icons.Rounded.Lock, Tint.CODE, "Master password", password, { password = it; error = null }, error = error, imeAction = ImeAction.Go, onDone = ::unlock, focusRequester = focus) } }
                    // The button comes in once something is typed; an empty grey button only said "not yet".
                    AnimatedVisibility(password.isNotEmpty() || busy) {
                        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) { BusyButton("Unlock", busy) { unlock() } }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onForgot) { Text("Forgot it?", style = MaterialTheme.typography.titleSmall) }
                }
            }
        }
    }
}

/** The big fingerprint button. While the prompt is open a soft ring breathes around it. */
@Composable
private fun FingerprintButton(prompting: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val pulse = rememberInfiniteTransition()
    val grow by pulse.animateFloat(1f, 1.28f, infiniteRepeatable(tween(1400), RepeatMode.Restart))
    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        if (prompting) {
            Box(
                Modifier.size(88.dp).graphicsLayer { scaleX = grow; scaleY = grow; alpha = (1.28f - grow) / 0.28f }
                    .clip(CircleShape).background(c.primary.copy(alpha = 0.18f)),
            )
        }
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(c.primary.copy(alpha = if (prompting) 0.16f else 0.11f)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Fingerprint, "Use fingerprint", Modifier.size(46.dp), tint = c.primary) }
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
