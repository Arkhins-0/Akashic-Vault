package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Save
import androidx.compose.runtime.Composable
import com.arkhins.akashic.autofill.FillNotes
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.BackgroundSwitch
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Akashic as the device's autofill app: the switch, what it does once it is on, and the two things
 * outside Akashic it depends on (the browser's own setting, and the device letting it run).
 */
@Composable
fun AutofillScreen(state: AppState) {
    val auto = state.platform.autofill
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(auto?.isOn() == true) }
    // It is chosen on Android's own page: read again every second, so back from there the switch already shows it.
    LaunchedEffect(auto) {
        if (auto == null) return@LaunchedEffect
        while (true) { on = auto.isOn(); delay(1000) }
    }
    val read = state.platform.backgroundSwitches
    var switches by remember { mutableStateOf(emptyList<BackgroundSwitch>()) }
    LaunchedEffect(on) {
        if (!on || read == null) { switches = emptyList(); return@LaunchedEffect }
        while (true) {
            if (state.platform.inFront || switches.isEmpty()) switches = withContext(Dispatchers.Default) { runCatching(read).getOrDefault(emptyList()) }
            delay(1000)
        }
    }

    Page {
        PageTop({ state.pop() }, "Settings", "Autofill", "Sign in without typing", Tint.LOGIN, Icons.Rounded.Password)
        if (auto == null) SoftNote("Autofill is for Android devices. On this one, copy a login from its page.", Tint.NEUTRAL, Icons.Rounded.Info)
        else AutofillBody(state, auto, on, switches, scope) { on = it }
        Spacer(Modifier.padding(bottom = 24.dp))
    }
}

@Composable
private fun AutofillBody(state: AppState, auto: com.arkhins.akashic.platform.AutofillSwitch, on: Boolean, switches: List<BackgroundSwitch>, scope: kotlinx.coroutines.CoroutineScope, setOn: (Boolean) -> Unit) {
    run {
        CfgPanel(
            Icons.Rounded.Key, Tint.LOGIN, "Fill in with Akashic",
            line = if (on) "Akashic is this device's autofill app" else "Choose Akashic on Android's list",
            checked = on,
            onToggle = { want ->
                if (want) {
                    if (!auto.turnOn()) state.say(scope, "In the device settings, search for Autofill service and choose Akashic")
                } else {
                    auto.turnOff(); setOn(false)
                }
            },
        )
        val st by state.settings.state.collectAsState()
        LayerHeader(Icons.Rounded.LockOpen, Tint.LOGIN, "While Akashic is locked")
        CfgGrid {
            tile { m ->
                CfgTile(
                    Icons.Rounded.LockOpen, Tint.LOGIN, "Fill while locked", m, checked = st.fillWhileLocked,
                    line = if (st.fillWhileLocked) "Logins for the site you're on, without unlocking" else "Only while Akashic is unlocked",
                    onToggle = { v -> state.settings.update { it.copy(fillWhileLocked = v) } },
                )
            }
            if (st.fillWhileLocked) tile { m ->
                CfgTile(
                    Icons.Rounded.Fingerprint, Tint.LOGIN, "Fingerprint to fill", m, checked = st.fillFingerprint,
                    line = if (st.fillFingerprint) "Or the phone's PIN, before each fill" else "Fills at a tap, with no check",
                    onToggle = { v -> state.settings.update { it.copy(fillFingerprint = v) } },
                )
            }
        }
        if (st.fillWhileLocked) SoftNote(
            "For this, each login's site, username and password are kept apart from the vault, sealed by this phone's secure hardware and readable only while the phone is unlocked. Turning it off deletes them.",
            Tint.NEUTRAL, Icons.Rounded.Info,
        )
        if (st.fillWhileLocked && !st.fillFingerprint) SoftNote("Anyone holding this phone unlocked can fill your passwords on the sites they belong to.", Tint.DANGER, Icons.Rounded.Warning)
        LayerHeader(Icons.Rounded.Password, Tint.LOGIN, "What it does")
        CfgGrid {
            tile { m -> CfgTile(Icons.Rounded.Password, Tint.LOGIN, "Fills a sign-in", m, line = "Tap a login under the box, in an app or on a site") }
            tile { m -> CfgTile(Icons.Rounded.Save, Tint.ENV, "Asks to save", m, line = "After a sign-in with a password that isn't here yet") }
            tile { m -> CfgTile(Icons.Rounded.Autorenew, Tint.API, "Asks to update", m, line = "After a sign-in with a password you changed") }
            tile { m -> CfgTile(Icons.Rounded.Language, Tint.CLOUD, "Chrome", m, line = "In Chrome's Settings, open Autofill services and choose Autofill using another service") }
        }
        val notes = remember { FillNotes.read(state.platform.files) }
        if (notes.isNotEmpty()) {
            Section("Last sign-in screens")
            Group {
                notes.take(10).forEach { n ->
                    val ok = n.what == FillNotes.OFFERED
                    row { LinkRow(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, if (ok) Tint.ENV else Tint.API, n.where, FillNotes.meaning(n)) }
                }
            }
        }
        if (switches.isNotEmpty()) {
            Section(if (switches.any { it.allowed == false }) "This device holds it back" else "On this device")
            Group { switches.forEach { sw -> row { SwitchLine(sw) } } }
        }
        SoftNote(
            if (state.testingMode) "Test build: the vault is never locked, so logins are offered without unlocking."
            else "A login is offered at a tap only on the site or app it was saved for, and on every page of that site.",
            Tint.LOGIN, Icons.Rounded.Info,
        )
        state.platform.passkeySettings?.let { open ->
            LayerHeader(Icons.Rounded.Fingerprint, Tint.LOGIN, "Passkeys")
            CfgGrid {
                tile { m -> CfgTile(Icons.Rounded.Fingerprint, Tint.LOGIN, "Keep passkeys in Akashic", m, line = "Turn on Akashic Vault in Android's list of passkey managers", onClick = { open() }) }
            }
        }
        SoftNote(
            if (state.platform.passkeySettings != null) "Android uses one autofill app at a time, so Akashic takes the place of Google's for passwords. New passkeys can be kept in Akashic too, and sync with the vault."
            else "Android uses one autofill app at a time, so Akashic takes the place of Google's for passwords. Passkeys stay with Google Password Manager: Akashic can keep them on Android 14 and later.",
            Tint.NEUTRAL, Icons.Rounded.Info,
        )
    }
}
