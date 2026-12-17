package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.sync.GoogleAppUnknown
import com.arkhins.akashic.sync.GoogleContactsClient
import com.arkhins.akashic.sync.LinkPreview
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.*

/** The Google Contacts link: sign in, see what linking does, then it keeps itself in step. */
@Composable
internal fun GoogleContactsSheet(state: AppState, onDismiss: () -> Unit) {
    val g by state.googleContacts.state.collectAsState()
    val uri = LocalUriHandler.current
    var preview by remember { mutableStateOf<LinkPreview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var unknown by remember { mutableStateOf<GoogleAppUnknown?>(null) }
    var unlinking by remember { mutableStateOf(false) }
    val busy = state.isRunning("gcontacts") || g.busy
    val subtitle = when { !g.available -> "Links on Android"; g.linked -> g.email.ifBlank { "Linked" }; else -> "Both ways, always" }
    KitSheet("Google Contacts", Tint.CONTACT, Brands.Google, onDismiss, subtitle = subtitle) { _ ->
        when {
            !g.available -> SoftNote("Link it on the phone. The contacts reach this device through the vault's own sync.", Tint.NEUTRAL, Icons.Rounded.Info)
            g.linked -> {
                StatTiles(listOf(
                    Stat(Icons.Rounded.Sync, Tint.CONTACT, if (g.busy) "Now" else if (g.at > 0) ago(g.at) else "Not yet", if (g.busy) "Syncing" else "Synced"),
                    Stat(Icons.Rounded.Contacts, Tint.CONTACT, "${state.vault.contacts.value.count { it.googleId.isNotBlank() }}", "Linked"),
                ), words = true)
                if (g.last.isNotBlank()) Text(g.last, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
                g.error?.let { e ->
                    SoftNote(e, Tint.DANGER, Icons.Rounded.WarningAmber)
                    if ("People API" in e || "SERVICE_DISABLED" in e || "has not been used" in e) {
                        TextButton({ runCatching { uri.openUri(GoogleContactsClient.CONSOLE) } }, Modifier.fillMaxWidth()) { Text("Turn on the People API", fontWeight = FontWeight.Bold) }
                    }
                }
                if (g.needsYes) SoftNote("Google wants a yes again before it syncs.", Tint.API, Icons.Rounded.Key)
                Spacer(Modifier.height(10.dp))
                BusyButton(if (g.needsYes) "Sign in and sync" else "Sync now", busy) { state.run("gcontacts") { state.googleContacts.sync(ask = true) } }
                if (unlinking) {
                    SoftNote("They stay in both places and stop following each other.", Tint.NEUTRAL, Icons.Rounded.LinkOff)
                    MainButton("Unlink", Modifier.fillMaxWidth().padding(top = 8.dp), destructive = true) { unlinking = false; state.googleContacts.unlink() }
                } else TextButton({ unlinking = true }, Modifier.fillMaxWidth().padding(top = 4.dp), enabled = !busy) { Text("Unlink", color = Tint.DANGER.color, fontWeight = FontWeight.Bold) }
            }
            else -> {
                val p = preview
                if (p == null) {
                    StatTiles(listOf(
                        Stat(Brands.Google, Tint.LOGIN, "Google", "Sign in"),
                        Stat(Icons.Rounded.SyncAlt, Tint.CONTACT, "Both", "Ways"),
                        Stat(Icons.Rounded.Key, Tint.NEUTRAL, "None", "Kept"),
                    ), words = true)
                    unknown?.let { u -> SoftNote("Google doesn't know this copy of Akashic yet (${u.pkg}). Add its SHA-1 ${u.sha1} to the matching Android app in Firebase, then try again.", Tint.DANGER, Icons.Rounded.WarningAmber) }
                    error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
                    Spacer(Modifier.height(10.dp))
                    BusyButton("Sign in with Google", busy) {
                        error = null
                        state.run("gcontacts") {
                            try { preview = state.googleContacts.preview(); unknown = null }
                            catch (e: GoogleAppUnknown) { unknown = e }
                            catch (e: Exception) { error = e.message ?: "Google sign-in didn't finish." }
                        }
                    }
                } else {
                    StatTiles(listOf(
                        Stat(Icons.Rounded.Link, Tint.CONTACT, "${p.matched}", "In both"),
                        Stat(Icons.Rounded.Download, Tint.CONTACT, "${p.fromGoogle}", "From Google"),
                        Stat(Icons.Rounded.Upload, Tint.CONTACT, "${p.toGoogle}", "To Google"),
                    ))
                    SoftNote("Nothing is deleted. People in both are joined, not doubled.", Tint.NEUTRAL, Icons.Rounded.Info)
                    error?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
                    Spacer(Modifier.height(10.dp))
                    BusyButton("Link and sync", busy) {
                        error = null
                        state.run("gcontacts") {
                            try { state.googleContacts.link(p.email); preview = null } catch (e: Exception) { error = e.message ?: "The sync stopped." }
                        }
                    }
                }
            }
        }
    }
}
