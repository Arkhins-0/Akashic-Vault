package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.AppSettings

/** The sections of the Vault tab, each of which can be turned off in What Akashic keeps once it is empty. */
enum class VaultSection(val id: String, val title: String, val detail: String, val icon: ImageVector, val tint: Tint, val kinds: List<Category>, val canTurnOff: Boolean = true) {
    SIGNINS("signins", "Sign-ins", "2FA codes, passwords, recovery codes, passcodes", Icons.Rounded.Lock, Tint.LOGIN,
        listOf(Category.CODES, Category.PASSWORDS, Category.RECOVERY, Category.PASSCODES), canTurnOff = false),
    MONEY("money", "Money", "Cards, bank accounts, UPI apps", Icons.Rounded.AccountBalanceWallet, Tint.CARD, listOf(Category.CARDS, Category.BANKS, Category.UPI)),
    IDS("ids", "Personal IDs", "Aadhaar, PAN, licence, passport, certificates", Icons.Rounded.Badge, Tint.ID, listOf(Category.IDS)),
    VEHICLES("vehicles", "Vehicles", "RC, insurance, PUC, tax, service", Icons.Rounded.DirectionsCar, Tint.VEHICLE, listOf(Category.VEHICLES)),
    CONTACTS("contacts", "Contacts", "People, numbers, birthdays, labels", Icons.Rounded.Contacts, Tint.CONTACT, listOf(Category.CONTACTS)),
    DEV("dev", "For developers", "Projects, env files, keystores, API keys and services", Icons.Rounded.Code, Tint.API,
        listOf(Category.PROJECTS, Category.ENV, Category.KEYSTORES, Category.API, Category.GITHUB, Category.VERCEL, Category.FIREBASE,
            Category.SUPABASE, Category.NEON, Category.CLOUDFLARE, Category.NETLIFY, Category.AWS, Category.WINDOWS, Category.CLOUD)),
}

/** True when the section is kept: on, or one that can't be turned off. */
fun AppSettings.keeps(s: VaultSection): Boolean = !s.canTurnOff || s.id !in sectionsOff

/** True when the category's section is kept. */
fun AppSettings.keeps(c: Category): Boolean = VaultSection.entries.firstOrNull { c in it.kinds }?.let { keeps(it) } ?: true

/** The ids of everything each section holds, for its count and for Delete all. */
@Composable
private fun rememberSectionItems(state: AppState): Map<VaultSection, List<String>> {
    val cards by state.vault.cards.collectAsState()
    val banks by state.vault.bankAccounts.collectAsState()
    val pay by state.vault.upiApps.collectAsState()
    val ids by state.vault.idDocs.collectAsState()
    val vehicles by state.vault.vehicles.collectAsState()
    val contacts by state.vault.contacts.collectAsState()
    val contactLabels by state.vault.contactLabels.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val stores by state.vault.keystores.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    return remember(cards, banks, pay, ids, vehicles, contacts, contactLabels, projects, envs, stores, keys) {
        mapOf(
            VaultSection.MONEY to cards.map { it.id } + banks.map { it.id } + pay.map { it.id },
            VaultSection.IDS to ids.map { it.id },
            VaultSection.VEHICLES to vehicles.map { it.id },
            VaultSection.CONTACTS to contacts.map { it.id } + contactLabels.map { it.id },
            VaultSection.DEV to projects.map { it.id } + envs.map { it.id } + stores.map { it.id } + keys.map { it.id },
        )
    }
}

@Composable
fun KeepScreen(state: AppState) {
    val settings by state.settings.state.collectAsState()
    val items = rememberSectionItems(state)
    val total = rememberTotal(state)
    var deleting by remember { mutableStateOf<VaultSection?>(null) }
    var proving by remember { mutableStateOf<VaultSection?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    Page {
        TopBar({ state.pop() })
        DetailHeader("Settings", "What Akashic keeps", "Turn off what you don't use", Tint.CODE) { TintTile(Icons.Rounded.Inventory2, Tint.CODE, 84.dp) }
        fun count(s: VaultSection) = if (s == VaultSection.SIGNINS) total - items.values.sumOf { it.size } else items[s].orEmpty().size
        CfgGrid {
            VaultSection.entries.forEach { s ->
                val on = settings.keeps(s)
                val n = count(s)
                tile { m ->
                    CfgTile(
                        s.icon, s.tint, s.title, m, checked = on,
                        // Off only once empty, so turning a section off never hides anything kept.
                        enabled = s.canTurnOff && (!on || n == 0),
                        line = when {
                            !s.canTurnOff -> "Always kept · ${s.detail}"
                            on && n > 0 -> "${if (n == 1) "1 item" else "$n items"} · empty it to turn it off"
                            on -> s.detail
                            else -> "Off · ${s.detail}"
                        },
                        onToggle = { keep ->
                            state.settings.update { st -> st.copy(sectionsOff = if (keep) st.sectionsOff - s.id else (st.sectionsOff + s.id).distinct()) }
                        },
                    )
                }
            }
        }
        val deletable = VaultSection.entries.filter { it.canTurnOff && settings.keeps(it) && count(it) > 0 }
        if (deletable.isNotEmpty()) {
            LayerHeader(Icons.Rounded.DeleteOutline, Tint.DANGER, "Delete")
            Group {
                deletable.forEach { s ->
                    val n = count(s)
                    row { LinkRow(Icons.Rounded.DeleteOutline, Tint.DANGER, "Delete all ${s.title.lowercase()}", "${if (n == 1) "1 item" else "$n items"}, for good", danger = true) { deleting = s } }
                }
            }
        }
        SoftNote("A section that's off leaves the Vault tab, Add and search. With For developers off, Services leave the You tab too.", Tint.NEUTRAL, Icons.Rounded.Inventory2)
    }

    deleting?.let { s ->
        val n = items[s].orEmpty().size
        ConfirmDelete(
            title = "Delete all ${s.title.lowercase()}?",
            body = "${if (n == 1) "1 item is" else "$n items are"} removed from the vault and from your other devices at the next sync. A backup file saved before keeps them.",
            confirm = "Delete $n",
            typed = "Confirm Delete",
            onCancel = { deleting = null },
        ) { deleting = null; proving = s }
    }
    proving?.let { s ->
        val ids = items[s].orEmpty()
        ProveItsYou(state, "To delete ${ids.size} in ${s.title}", onDismiss = { proving = null }, action = "Delete") {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.deleteAll(ids)
            proving = null
            state.say(scope, "Deleted ${ids.size} in ${s.title}")
        }
    }
}
