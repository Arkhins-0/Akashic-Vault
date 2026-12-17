package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.LeakCheck

/** "seen 1,204 times", "seen once". */
internal fun leakTimes(n: Int): String = when {
    n == 1 -> "seen once"
    else -> "seen " + n.toString().reversed().chunked(3).joinToString(",").reversed() + " times"
}

/** Checks every password against the passwords known from leaks, on the user's say only. */
@Composable
fun LeakCheckSheet(state: AppState, onDismiss: () -> Unit, onShow: () -> Unit) {
    val logins by state.vault.logins.collectAsState()
    val prefs by state.vault.prefs.collectAsState()
    val busy = state.isRunning(AppState.LEAK_JOB)
    val passwords = remember(logins) { logins.map { it.password }.filter { it.isNotEmpty() }.distinct().size }
    val found = remember(logins, prefs.leaked) { LeakCheck.standing(logins, prefs.leaked) }
    val checked = prefs.leaksCheckedAt > 0
    KitSheet("Leak check", Tint.LOGIN, Icons.Rounded.Policy, onDismiss, subtitle = if (checked) "Checked ${ago(prefs.leaksCheckedAt)}" else "Not checked yet") { close ->
        if (checked) {
            StatTiles(listOf(
                Stat(if (found.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber, if (found.isEmpty()) Tint.ENV else Tint.DANGER, found.size.toString(), "In leaks"),
                Stat(Icons.Rounded.Key, Tint.LOGIN, passwords.toString(), "Passwords"),
            ))
            Spacer(Modifier.height(10.dp))
        }
        SoftNote("No password leaves this device: only the first 5 of the 40 characters of each one's hash go to Have I Been Pwned.", Tint.NEUTRAL, Icons.Rounded.Shield)
        Spacer(Modifier.height(14.dp))
        val (done, of) = state.leakStep
        BusyButton(
            when { busy && of > 0 -> "Checking $done of $of"; busy -> "Checking"; checked -> "Check again"; passwords == 1 -> "Check 1 password"; else -> "Check $passwords passwords" },
            busy, enabled = passwords > 0 && !busy,
        ) { state.checkLeaks() }
        if (found.isNotEmpty() && !busy) {
            Spacer(Modifier.height(8.dp))
            MainButton(if (found.size == 1) "Show the login" else "Show the ${found.size} logins", Modifier.fillMaxWidth(), destructive = true) { close { onShow() } }
        }
    }
}
