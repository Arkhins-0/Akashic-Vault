package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.BinEntry
import com.arkhins.akashic.vault.PointDiff
import com.arkhins.akashic.vault.PointFailed
import com.arkhins.akashic.vault.PointInfo
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a kind of item is called in the bin, with its colour and picture. */
private class BinKind(val word: String, val tint: Tint, val icon: ImageVector)

private fun binKind(type: String): BinKind = when (type) {
    Vault.TYPE_OTP -> BinKind("2FA code", Tint.CODE, Icons.Rounded.Shield)
    Vault.TYPE_LOGIN -> BinKind("Login", Tint.LOGIN, Icons.Rounded.Key)
    Vault.TYPE_ENV -> BinKind("Env file", Tint.ENV, Icons.Rounded.Description)
    Vault.TYPE_KEYSTORE -> BinKind("Keystore", Tint.KEYSTORE, Icons.Rounded.VerifiedUser)
    Vault.TYPE_PROJECT -> BinKind("Project", Tint.PROJECT, Icons.Rounded.Folder)
    Vault.TYPE_APIKEY -> BinKind("API key", Tint.API, Icons.Rounded.Code)
    Vault.TYPE_CARD -> BinKind("Card", Tint.CARD, Icons.Rounded.CreditCard)
    Vault.TYPE_BANK -> BinKind("Bank account", Tint.BANK, Icons.Rounded.AccountBalance)
    Vault.TYPE_UPI -> BinKind("UPI app", Tint.UPI, Icons.Rounded.CurrencyRupee)
    Vault.TYPE_PASSCODE -> BinKind("Passcode", Tint.PASSCODE, Icons.Rounded.Dialpad)
    Vault.TYPE_IDDOC -> BinKind("Personal ID", Tint.ID, Icons.Rounded.Badge)
    Vault.TYPE_VEHICLE -> BinKind("Vehicle", Tint.VEHICLE, Icons.Rounded.DirectionsCar)
    Vault.TYPE_CONTACT -> BinKind("Contact", Tint.CONTACT, Icons.Rounded.Contacts)
    Vault.TYPE_FAMILY -> BinKind("Family", Tint.FAMILY, Icons.Rounded.AccountTree)
    else -> BinKind("Item", Tint.NEUTRAL, Icons.Rounded.Inventory2)
}

/** "29 days left", "1 day left", "Goes today". */
internal fun binDaysLeft(at: Long, now: Long): String {
    val left = Vault.BIN_DAYS - ((now - at).coerceAtLeast(0) / Vault.DAY).toInt()
    return when {
        left <= 0 -> "Goes today"
        left == 1 -> "1 day left"
        else -> "$left days left"
    }
}

/** What was deleted in the last 30 days: put it back, or delete it for good. */
@Composable
fun BinScreen(state: AppState) {
    val size by state.vault.binSize.collectAsState()
    val changes by state.vault.changes.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var rows by remember { mutableStateOf<List<BinEntry>?>(null) }
    var open by remember { mutableStateOf<BinEntry?>(null) }
    var emptying by remember { mutableStateOf(false) }
    var all by remember { mutableStateOf(false) }
    LaunchedEffect(size, changes) { rows = withContext(Dispatchers.Default) { state.vault.binEntries() } }
    val list = rows.orEmpty()
    val now = remember(list) { nowMillis() }

    fun back(ids: List<String>) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val n = state.vault.restoreFromBin(ids)
        state.say(scope, when (n) { 0 -> "That didn't come back: it's no longer in the bin"; 1 -> "Back in the vault"; else -> "$n back in the vault" })
    }

    Page {
        TopBar({ state.pop() }) {
            if (list.size > 1) ToolbarAction(Icons.Rounded.Restore, "Put all back") { back(list.map { it.id }) }
            if (list.isNotEmpty()) ToolbarAction(Icons.Rounded.DeleteSweep, "Empty the bin", danger = true) { emptying = true }
        }
        DetailHeader("Vault", "Bin", if (list.isEmpty()) null else "Kept for ${Vault.BIN_DAYS} days, on this device", Tint.NEUTRAL) {
            TintTile(Icons.Rounded.DeleteOutline, Tint.NEUTRAL, 84.dp)
        }
        if (rows != null && list.isEmpty()) EmptyState(Icons.Rounded.DeleteOutline, "Nothing in the bin", "What you delete waits here for ${Vault.BIN_DAYS} days")
        val shown = if (all) list else list.take(60)
        Group {
            shown.forEach { e ->
                val kind = binKind(e.type)
                row {
                    LinkRow(
                        kind.icon, kind.tint, e.title.ifBlank { if (e.type == Vault.TYPE_FAMILY) "Unknown" else kind.word },
                        listOf(kind.word, e.detail, binDaysLeft(e.at, now)).filter { it.isNotBlank() }.joinToString(" · "),
                        trailing = { SectionAction(Icons.Rounded.Restore, "Put back", kind.tint) { back(listOf(e.id)) } },
                    ) { open = e }
                }
            }
            if (list.size > shown.size) row { LinkRow(Icons.Rounded.Inventory2, Tint.NEUTRAL, "Show all ${list.size}") { all = true } }
        }
    }

    open?.let { e ->
        val kind = binKind(e.type)
        KitSheet(e.title.ifBlank { kind.word }, kind.tint, kind.icon, { open = null }, subtitle = "${kind.word} · deleted ${ago(e.at)}") { close ->
            QuickActions(kind.tint, listOf(
                QuickAction(Icons.Rounded.Restore, "Put back", "Back in the vault as it was") { close { back(listOf(e.id)) } },
                QuickAction(Icons.Rounded.DeleteForever, "Delete for good", "Gone from this device now") {
                    close {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        state.vault.deleteFromBin(listOf(e.id))
                        state.say(scope, "Deleted for good")
                    }
                },
            ), inset = false)
        }
    }
    if (emptying) ConfirmDelete(
        "Empty the bin?", "${if (list.size == 1) "1 item is" else "${list.size} items are"} deleted for good. This can't be undone.",
        onCancel = { emptying = false },
        onConfirm = { emptying = false; state.vault.emptyBin(); state.say(scope, "Bin emptied") },
    )
}

private fun pointIcon(why: String): ImageVector = when {
    why.startsWith("Daily") -> Icons.Rounded.Event
    why.contains("sync", true) -> Icons.Rounded.CloudSync
    why.contains("delet", true) -> Icons.Rounded.DeleteOutline
    why.contains("going back", true) -> Icons.Rounded.Restore
    else -> Icons.Rounded.History
}

private fun items(n: Int) = if (n == 1) "1 item" else "$n items"

/** The vault as it was at earlier moments, kept on this device: pick one and go back to it. */
@Composable
fun PointsScreen(state: AppState) {
    val count by state.vault.pointCount.collectAsState()
    val changes by state.vault.changes.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val points = remember(count, changes) { state.vault.points() }
    var open by remember { mutableStateOf<PointInfo?>(null) }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.AddCircleOutline, "Keep one now") {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                state.say(scope, if (state.vault.keepPoint("Kept by hand", force = true)) "Restore point kept" else "Nothing changed since the last one")
            }
        }
        DetailHeader("Vault", "Restore points", "The vault as it was, on this device", Tint.RECOVERY) {
            TintTile(Icons.Rounded.History, Tint.RECOVERY, 84.dp)
        }
        if (points.isEmpty()) EmptyState(Icons.Rounded.History, "No restore points yet", "One is kept each day, and before a sync, an import or a big delete changes things")
        Group {
            points.forEach { p ->
                row { LinkRow(pointIcon(p.why), Tint.RECOVERY, ago(p.at).replaceFirstChar { it.uppercase() }, "${p.why} · ${items(p.items)}") { open = p } }
            }
        }
    }

    open?.let { p ->
        var diff by remember(p.name) { mutableStateOf<PointDiff?>(null) }
        var read by remember(p.name) { mutableStateOf(false) }
        LaunchedEffect(p.name, changes) { diff = withContext(Dispatchers.Default) { state.vault.comparePoint(p.name) }; read = true }
        KitSheet(ago(p.at).replaceFirstChar { it.uppercase() }, Tint.RECOVERY, pointIcon(p.why), { open = null }, subtitle = "${p.why} · ${items(p.items)}") { close ->
            val d = diff
            when {
                !read -> {}
                d == null -> SoftNote("This restore point can't be read any more.", Tint.DANGER)
                d.nothing -> SoftNote("The vault is the same now as it was then.", Tint.ENV)
                else -> {
                    StatTiles(listOf(
                        Stat(Icons.Rounded.Restore, Tint.ENV, d.back.toString(), "Come back"),
                        Stat(Icons.Rounded.History, Tint.API, d.changed.toString(), "Change back"),
                        Stat(Icons.Rounded.DeleteOutline, Tint.NEUTRAL, d.away.toString(), "To the bin"),
                    ))
                    Spacer(Modifier.height(14.dp))
                    MainButton("Go back to this", Modifier.fillMaxWidth()) {
                        close {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val said = try {
                                val done = state.vault.goBackTo(p.name)
                                listOfNotNull(
                                    "${done.back} back".takeIf { done.back > 0 },
                                    "${done.changed} changed back".takeIf { done.changed > 0 },
                                    "${done.away} to the bin".takeIf { done.away > 0 },
                                ).joinToString(", ").ifEmpty { "Nothing needed changing" }
                            } catch (e: PointFailed) {
                                e.message ?: "That didn't go through, and nothing was changed"
                            } catch (e: Exception) {
                                "That didn't go through: ${e.message ?: e::class.simpleName}"
                            }
                            state.say(scope, said)
                        }
                    }
                }
            }
        }
    }
}
