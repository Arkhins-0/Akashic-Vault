package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.Tint
import kotlinx.coroutines.launch

/**
 * Website icons. The one place Akashic would contact a website the user didn't sign in to from
 * here, so it is off until turned on, and this page says plainly what the website then sees.
 */
@Composable
fun SiteIconsScreen(state: AppState) {
    val s by state.settings.state.collectAsState()
    val logins by state.vault.logins.collectAsState()
    val scope = rememberCoroutineScope()
    val waiting = remember(logins) { logins.filter { state.needsSiteIcon(it) } }
    val running = state.isRunning("site-icons")
    var done by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }

    Page {
        PageTop({ state.pop() }, "Settings", "Website icons", null, Tint.LOGIN, Icons.Rounded.Public)
        Group {
            row {
                FormToggle(
                    Icons.Rounded.Public, Tint.LOGIN, "Get icons from websites", s.siteIcons,
                    detail = if (s.siteIcons) "A login with no icon asks its own site for one" else "Off: Akashic asks no website for an icon",
                ) { on -> state.settings.update { it.copy(siteIcons = on) } }
            }
        }
        Section("What turning it on means")
        Group {
            row { LinkRow(Icons.Rounded.Language, Tint.LOGIN, "Only the login's own site is asked", "No icon service sits in between, and a known brand is never asked") }
            row { LinkRow(Icons.Rounded.Visibility, Tint.API, "That site sees your device's address", "As it does when you open it in a browser. It can't tell which app asked") }
            row { LinkRow(Icons.Rounded.Lock, Tint.ENV, "Nothing from the vault is sent", "No name, no password, no cookie. The icon is kept in the vault, so a site is asked once") }
        }
        if (s.siteIcons) {
            Section("Logins saved before")
            Group {
                row {
                    LinkRow(
                        Icons.Rounded.Download, Tint.LOGIN, if (running) "Getting icons" else "Get icons now",
                        when {
                            running -> if (total == 0) "Still going in the background" else "$done of $total"
                            waiting.isEmpty() -> "No login is waiting for an icon"
                            waiting.size == 1 -> "1 login has no icon"
                            else -> "${waiting.size} logins have no icon"
                        },
                        value = if (running || waiting.isEmpty()) null else "Get",
                    ) {
                        if (!running && waiting.isNotEmpty()) {
                            val ids = waiting.map { it.id }
                            done = 0; total = ids.size
                            state.run("site-icons") {
                                var found = 0
                                for (id in ids) {
                                    if (runCatching { state.siteIconFor(id) }.getOrDefault(false)) found++
                                    done++
                                }
                                state.say(state.appScope, when (found) { 0 -> "No icons found"; 1 -> "1 icon added"; else -> "$found icons added" })
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
