package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.Icons
import com.arkhins.akashic.ui.components.SectionAction
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.arkhins.akashic.dev.Finding
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.dev.CheckArea
import com.arkhins.akashic.dev.Checkup
import com.arkhins.akashic.dev.Level
import com.arkhins.akashic.dev.LinkGroup
import com.arkhins.akashic.dev.PlaceKind
import com.arkhins.akashic.dev.ValueLinks
import com.arkhins.akashic.dev.ValuePlace
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar

/** Opens the item a place or finding points at. */
fun AppState.openPlace(kind: PlaceKind?, id: String) {
    when (kind) {
        PlaceKind.SET -> push(Screen.EnvView(id))
        PlaceKind.API_KEY -> push(Screen.ApiKeyView(id))
        PlaceKind.KEYSTORE -> push(Screen.KeystoreView(id))
        null -> {}
    }
}

private fun Level.tint() = when (this) { Level.ERROR -> Tint.DANGER; Level.CHECK -> Tint.API; Level.INFO -> Tint.NEUTRAL }
private fun Level.icon() = when (this) { Level.ERROR -> Icons.Rounded.ErrorOutline; Level.CHECK -> Icons.Rounded.WarningAmber; Level.INFO -> Icons.Rounded.Info }

/** The vault's values linked across places, worked out once per change. */
@Composable
fun rememberLinks(state: AppState): List<LinkGroup> {
    val sets by state.vault.envFiles.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    return remember(sets, apiKeys, keystores) { ValueLinks.groups(sets, apiKeys, keystores) }
}

/**
 * The whole vault checked at once, and only what asks for something: what's wrong and what to
 * look at. What is merely so (a value kept in two places, a keystore also held as base64) is on
 * [LinksScreen], one tap away, so this page is empty when there is nothing to do.
 */
/** Everything the checkup finds in the vault now, ignored or not. */
@Composable
fun rememberFindings(state: AppState): List<Finding> {
    val sets by state.vault.envFiles.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val links = rememberLinks(state)
    val projects by state.vault.projects.collectAsState()
    val goneAll by state.vercel.gone.collectAsState()
    // Kept copies of deleted projects have nothing to sync with.
    val keptIds = remember(goneAll, sets) { goneSetIds(goneAll, sets) }
    val unreachable = state.watch.unreachable.toMap()
    return remember(sets, apiKeys, keystores, links, keptIds, projects, unreachable) {
        Checkup.run(sets, apiKeys, keystores, links, changedThere = { s -> s.seenRows().orEmpty().count { it.changedThere } }, syncs = { it.syncs() && it.id !in keptIds },
            differs = { s -> s.seenRows().orEmpty().count { it.moves } }, skip = keptIds, projects = projects, unreachable = { unreachable[it.id] })
    }
}

/**
 * How many things the checkup asks for now, counted as its page counts them: errors (with deleted
 * projects still in use) and things to check, without the ones ignored. Home shows this number.
 */
@Composable
fun rememberCheckupTodo(state: AppState): Int {
    val findings = rememberFindings(state)
    val sets by state.vault.envFiles.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val goneAll by state.vercel.gone.collectAsState()
    val settings by state.settings.state.collectAsState()
    val prefs by state.vault.prefs.collectAsState()
    val gone = remember(goneAll, projects, sets) { goneInUse(goneAll.filterNot { it.quiet }, projects, sets) }
    val ignored = (settings.ignoredChecks + prefs.ignoredChecks).toSet()
    return findings.count { it.level != Level.INFO && it.id !in ignored } + gone.size
}

@Composable
fun CheckupScreen(state: AppState) {
    val sets by state.vault.envFiles.collectAsState()
    val links = rememberLinks(state)
    var refreshing by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    // Look at GitHub and Vercel now, so the sync part is current.
    val projects by state.vault.projects.collectAsState()
    val goneAll by state.vercel.gone.collectAsState()
    val gone = remember(goneAll, projects, sets) { goneInUse(goneAll.filterNot { it.quiet }, projects, sets) }
    LaunchedEffect(refreshing) { state.watch.checkAll(force = refreshing > 0) }
    val findings = rememberFindings(state)
    val settings by state.settings.state.collectAsState()
    val prefs by state.vault.prefs.collectAsState()
    // The list is kept in the vault, so it syncs. One left in this device's settings moves over once.
    LaunchedEffect(settings.ignoredChecks) {
        val old = settings.ignoredChecks
        if (old.isNotEmpty() && runCatching { state.vault.savePrefs(state.vault.prefs.value.let { p -> p.copy(ignoredChecks = (p.ignoredChecks + old).distinct()) }) }.getOrDefault(false))
            state.settings.update { s -> s.copy(ignoredChecks = emptyList()) }
    }
    val ignored = (settings.ignoredChecks + prefs.ignoredChecks).toSet()
    val todo = findings.filter { it.level != Level.INFO && it.id !in ignored }
    val ignoredNow = findings.count { it.level != Level.INFO && it.id in ignored }
    val notes = findings.count { it.level == Level.INFO }
    val errors = todo.count { it.level == Level.ERROR } + gone.size
    val checks = todo.count { it.level == Level.CHECK }
    val clear = errors == 0 && checks == 0

    Page {
        TopBar({ state.pop() }) { RefreshAction("Check GitHub and Vercel again") { refreshing++ } }
        DetailHeader("Vault", "Checkup", if (clear) "Nothing to do" else "What needs a look", if (errors > 0) Tint.DANGER else Tint.ENV) {
            TintTile(Icons.Rounded.FactCheck, if (errors > 0) Tint.DANGER else Tint.ENV, 84.dp)
        }
        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        BentoGroup(listOfNotNull(
            Bento(Icons.Rounded.VerifiedUser, if (errors > 0) Tint.DANGER else Tint.ENV, "To fix", "${errors + checks}",
                line = if (clear) "Nothing to do" else "What needs a look") { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) },
            Bento(Icons.Rounded.ErrorOutline, Tint.DANGER, if (errors == 1) "Error" else "Errors", "$errors") { },
            Bento(Icons.Rounded.WarningAmber, Tint.API, "To check", "$checks") { },
            Bento(Icons.Rounded.Link, Tint.ENV, "Linked", "${links.size}") { state.push(Screen.Links) },
            gone.firstOrNull()?.let { g -> Bento(Icons.Rounded.DeleteOutline, Tint.DANGER, "Gone", "${gone.size}", line = "Deleted on Vercel") { state.push(Screen.VercelProjectView(g.id, g.name)) } },
            ignoredNow.takeIf { it > 0 }?.let { n -> Bento(Icons.Rounded.VisibilityOff, Tint.NEUTRAL, "Ignored", "$n") { state.push(Screen.CheckupIgnored) } },
        ))
        if (clear) SoftNote("Nothing wrong and nothing waiting.", Tint.ENV, Icons.Rounded.CheckCircle)

        if (gone.isNotEmpty()) {
            Section("Deleted on Vercel")
            Group {
                gone.forEach { g -> row { LinkRow(Icons.Rounded.DeleteOutline, Tint.DANGER, g.name, goneLine(g, sets), value = "See") { state.push(Screen.VercelProjectView(g.id, g.name)) } } }
            }
        }
        CheckArea.entries.forEach { area ->
            val list = todo.filter { it.area == area }.sortedBy { it.level.ordinal }
            if (list.isEmpty()) return@forEach
            // Without a real error in it, the first part is only things to look at.
            Section(if (area == CheckArea.ERRORS && list.none { it.level == Level.ERROR }) "To check" else area.title)
            Group {
                list.forEach { f ->
                    row {
                        // Set aside what is fine as it is (a key for no project); it waits on the Ignored page.
                        LinkRow(f.level.icon(), f.level.tint(), f.title, f.detail, trailing = {
                            SectionAction(Icons.Rounded.VisibilityOff, "Ignore", Tint.NEUTRAL) {
                                state.vault.savePrefs(state.vault.prefs.value.let { p -> p.copy(ignoredChecks = (p.ignoredChecks + f.id).distinct()) })
                                state.say(scope, "Ignored · it's under Ignored at the end")
                            }
                        }) { state.openPlace(f.kind, f.itemId) }
                    }
                }
            }
        }
        if (links.isNotEmpty() || notes > 0 || ignoredNow > 0) {
            Section("Good to know")
            Group {
                if (links.isNotEmpty() || notes > 0) row { LinkRow(Icons.Rounded.Link, Tint.ENV, "What's linked", "Where the same value lives. Nothing to do there") { state.push(Screen.Links) } }
                if (ignoredNow > 0) row {
                    LinkRow(Icons.Rounded.VisibilityOff, Tint.NEUTRAL, "Ignored", if (ignoredNow == 1) "1 thing you said is fine" else "$ignoredNow things you said are fine", value = "$ignoredNow") { state.push(Screen.CheckupIgnored) }
                }
            }
        }
    }
}

private fun open(state: AppState, p: ValuePlace) = state.openPlace(p.kind, p.itemId)

/** The parts of [LinksScreen], one shown at a time. */
private enum class LinkPart(val label: String, val line: String) {
    RENAMED("Other names", "One value under more than one name. Change it in one place, change it in all."),
    SAME("Same name", "One value under one name, in more than one place."),
    KEYSTORES("Keystores", "A saved keystore that a config also holds as base64."),
    GOOGLE("Google keys", "A Google key and the Firebase project it is for."),
    APART("Kept apart", "In one place only. Fine when that is meant."),
}

/**
 * A map, not a list of jobs: every value the vault holds in more than one place, so a value
 * that changes can be changed everywhere, and what sits alone. One kind is shown at a time.
 */
@Composable
fun LinksScreen(state: AppState) {
    val sets by state.vault.envFiles.collectAsState()
    val apiKeys by state.vault.apiKeys.collectAsState()
    val keystores by state.vault.keystores.collectAsState()
    val links = rememberLinks(state)
    val notes = remember(sets, apiKeys, keystores, links) { Checkup.run(sets, apiKeys, keystores, links).filter { it.level == Level.INFO } }
    val renamed = links.filter { it.renamed }
    val same = links.filter { !it.renamed }
    fun notes(area: CheckArea) = notes.filter { it.area == area }
    val counts = mapOf(
        LinkPart.RENAMED to renamed.size, LinkPart.SAME to same.size, LinkPart.KEYSTORES to notes(CheckArea.KEYSTORES).size,
        LinkPart.GOOGLE to notes(CheckArea.GOOGLE).size, LinkPart.APART to notes(CheckArea.SEPARATE).size,
    )
    val parts = LinkPart.entries.filter { counts.getValue(it) > 0 }
    var picked by remember { mutableStateOf<LinkPart?>(null) }
    val part = picked?.takeIf { it in parts } ?: parts.firstOrNull()

    Page {
        TopBar({ state.pop() })
        DetailHeader("Checkup", "What's linked", "Where the same value lives. Nothing to do here", Tint.ENV) { TintTile(Icons.Rounded.Link, Tint.ENV, 84.dp) }
        if (part == null) SoftNote("No value is in more than one place yet.", Tint.NEUTRAL, Icons.Rounded.Info)
        else {
            ChipRow(FormPadding.padding(top = 4.dp)) {
                parts.forEach { p -> Chip("${p.label} ${counts.getValue(p)}", Tint.ENV, selected = p == part) { picked = p } }
            }
            Text(part.line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 6.dp).sinkAway())
            when (part) {
                LinkPart.RENAMED -> LinkedGroups(state, renamed)
                LinkPart.SAME -> Group {
                    same.take(100).forEach { g ->
                        row { LinkRow(Icons.Rounded.Link, Tint.ENV, g.names.first(), g.what + " in " + g.places.joinToString(", ") { it.where }) { open(state, g.places.first()) } }
                    }
                }
                LinkPart.KEYSTORES -> Notes(state, notes(CheckArea.KEYSTORES), Icons.Rounded.VerifiedUser, Tint.KEYSTORE)
                LinkPart.GOOGLE -> Notes(state, notes(CheckArea.GOOGLE), Brands.Firebase, Tint.FIREBASE)
                LinkPart.APART -> Notes(state, notes(CheckArea.SEPARATE), Icons.Rounded.Info, Tint.NEUTRAL)
            }
        }
    }
}

@Composable
private fun Notes(state: AppState, list: List<Finding>, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Tint) {
    Group {
        list.forEach { f ->
            row { LinkRow(icon, tint, f.title, f.detail, onClick = if (f.kind != null) ({ state.openPlace(f.kind, f.itemId) }) else null) }
        }
    }
}

/** Each value that goes by more than one name, with every place and the name it has there. */
@Composable
private fun LinkedGroups(state: AppState, groups: List<LinkGroup>) {
    groups.forEach { g ->
        ChipRow(FormPadding.padding(top = 10.dp, bottom = 2.dp)) {
            Chip(g.what, Tint.ENV)
            g.names.forEach { Chip(it) }
        }
        Group {
            g.places.forEach { p -> row { LinkRow(Icons.Rounded.Link, Tint.ENV, p.name, p.where) { open(state, p) } } }
        }
    }
}

/** The checkup findings set aside as fine, each one tap from its item and one from coming back. */
@Composable
fun CheckupIgnoredScreen(state: AppState) {
    val findings = rememberFindings(state)
    val settings by state.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    val prefs by state.vault.prefs.collectAsState()
    val ignoredIds = (settings.ignoredChecks + prefs.ignoredChecks).toSet()
    val list = findings.filter { it.level != Level.INFO && it.id in ignoredIds }
    fun back(ids: Collection<String>) {
        state.settings.update { s -> s.copy(ignoredChecks = s.ignoredChecks - ids.toSet()) }
        state.vault.savePrefs(state.vault.prefs.value.let { p -> p.copy(ignoredChecks = p.ignoredChecks - ids.toSet()) })
    }
    Page {
        TopBar({ state.pop() }) {
            if (list.size > 1) ToolbarAction(Icons.Rounded.Visibility, "Bring all back") { back(list.map { it.id }); state.say(scope, "All back in the checkup") }
        }
        DetailHeader("Checkup", "Ignored", if (list.isEmpty()) "Nothing set aside" else "Fine as they are, so the checkup leaves them out", Tint.NEUTRAL) {
            TintTile(Icons.Rounded.VisibilityOff, Tint.NEUTRAL, 84.dp)
        }
        if (list.isEmpty()) SoftNote("Nothing is ignored. Tap the eye on a checkup item to set it aside here.", Tint.NEUTRAL, Icons.Rounded.Info)
        else CheckArea.entries.forEach { area ->
            val part = list.filter { it.area == area }
            if (part.isEmpty()) return@forEach
            Section(if (area == CheckArea.ERRORS) "To check" else area.title)
            Group {
                part.forEach { f ->
                    row {
                        LinkRow(f.level.icon(), Tint.NEUTRAL, f.title, f.detail, trailing = {
                            SectionAction(Icons.Rounded.Visibility, "Bring back", Tint.NEUTRAL) { back(listOf(f.id)); state.say(scope, "Back in the checkup") }
                        }) { state.openPlace(f.kind, f.itemId) }
                    }
                }
            }
        }
    }
}
