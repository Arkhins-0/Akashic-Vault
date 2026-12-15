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
        Group {
            row {
                FormToggle(
                    Icons.Rounded.Key, Tint.LOGIN, "Fill in with Akashic", on,
                    detail = if (on) "Akashic is this device's autofill app" else "Choose Akashic on Android's list",
                ) { want ->
                    if (want) {
                        if (!auto.turnOn()) state.say(scope, "In the device settings, search for Autofill service and choose Akashic")
                    } else {
                        auto.turnOff(); setOn(false)
                    }
                }
            }
        }
        Section("What it does")
        Group {
            row { LinkRow(Icons.Rounded.Password, Tint.LOGIN, "Fills a sign-in", "Tap a login under the box, in an app or on a site") }
            row { LinkRow(Icons.Rounded.Save, Tint.ENV, "Asks to save", "After a sign-in with a password that isn't here yet") }
            row { LinkRow(Icons.Rounded.Autorenew, Tint.API, "Asks to update", "After a sign-in with a password you changed") }
        }
        Section("Browsers")
        Group {
            row { LinkRow(Icons.Rounded.Language, Tint.CLOUD, "Chrome", "In Chrome's Settings, open Autofill services and choose Autofill using another service") }
        }
        if (switches.isNotEmpty()) {
            Section(if (switches.any { it.allowed == false }) "This device holds it back" else "On this device")
            Group { switches.forEach { sw -> row { SwitchLine(sw) } } }
        }
        SoftNote(
            if (state.testingMode) "Test build: the vault is never locked, so logins are offered without unlocking."
            else "A login is offered at a tap only where it was saved. While the vault is locked, the list shows Unlock Akashic first.",
            Tint.LOGIN, Icons.Rounded.Info,
        )
        SoftNote(
            "Android uses one autofill app at a time, so Akashic takes the place of Google's for passwords. Passkeys stay with Google Password Manager: Akashic can hold them only on Android 14 and later.",
            Tint.NEUTRAL, Icons.Rounded.Info,
        )
    }
}
