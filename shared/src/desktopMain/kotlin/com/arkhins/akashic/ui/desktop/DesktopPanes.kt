package com.arkhins.akashic.ui.desktop

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.dev.SigningKind
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.isStore
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.rememberLogo
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.screens.currentCode
import com.arkhins.akashic.ui.screens.nextCode
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.ProjectItem
import kotlinx.coroutines.delay

// The list's rows and the pane beside it: one item with its values laid out to read and copy.
// A click on a value copies it; the eye shows a hidden one; a right click offers the rest.

/** One row of the middle list. */
@Composable
fun ItemRow(ui: DesktopUi, item: Item, selected: Boolean) {
    val c = MaterialTheme.colorScheme
    HoverRow(selected, { ui.selected = item.key }, height = 46.dp, menu = { rowMenu(ui, item) }) {
        Mark(ui, item, 30.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            Text(item.title, style = Dt.strong, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.sub.isNotBlank()) Text(item.sub, style = Dt.small, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * An item's picture: its own uploaded one, the logo of the service it is named after in that
 * service's colours, or its kind's symbol on the kind's colour.
 */
@Composable
private fun Mark(ui: DesktopUi, item: Item, size: Dp) {
    val logo = rememberLogo(ui.state, item.iconId, item.title)
    if (logo.bitmap != null || logo.brand != null) BrandLogo(logo, item.title, size, item.tint, RoundedCornerShape(size * 0.28f))
    else TintTile(item.icon, item.tint, size)
}

private fun rowMenu(ui: DesktopUi, item: Item): List<MenuItem> = buildList {
    ui.mainValue(item)?.let { add(MenuItem("Copy ${it.first.lowercase()}") { ui.copy(it.first, it.second) }) }
    add(MenuItem("Open") { ui.openFull(item) })
    if (item.kind != Section.KEYSTORES) add(MenuItem("Edit") { ui.edit(item) })
}

/** The pane for [item]: its name and actions, then what it holds. */
@Composable
fun Detail(ui: DesktopUi, item: Item) {
    val v = ui.state.vault
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        // On a wide window the values stay in a column that reads, not stretched edge to edge.
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) { Column(Modifier.widthIn(max = 940.dp).fillMaxWidth().padding(start = 26.dp, end = 30.dp, top = 18.dp, bottom = 28.dp)) {
            Header(ui, item)
            when (item.kind) {
                Section.CODES -> { val all by v.entries.collectAsState(); all.firstOrNull { it.id == item.id }?.let { CodeBody(ui, item, it) } }
                Section.LOGINS -> { val all by v.logins.collectAsState(); all.firstOrNull { it.id == item.id }?.let { LoginBody(ui, item, it) } }
                Section.API -> { val all by v.apiKeys.collectAsState(); all.firstOrNull { it.id == item.id }?.let { ApiBody(ui, item, it) } }
                Section.SETS -> { val all by v.envFiles.collectAsState(); all.firstOrNull { it.id == item.id }?.let { SetBody(ui, item, it) } }
                Section.KEYSTORES -> { val all by v.keystores.collectAsState(); all.firstOrNull { it.id == item.id }?.let { KeystoreBody(ui, item, it) } }
                Section.PROJECTS -> { val all by v.projects.collectAsState(); all.firstOrNull { it.id == item.id }?.let { ProjectBody(ui, it) } }
                else -> {}
            }
        } }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp))
    }
}

@Composable
private fun Header(ui: DesktopUi, item: Item) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(ui, item, 46.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = Dt.title, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(item.kind.label, item.sub).filter { it.isNotBlank() }.joinToString(" · "), style = Dt.small, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        if (item.kind != Section.KEYSTORES) { TextBtn("Edit", Icons.Rounded.Edit) { ui.edit(item) }; Spacer(Modifier.width(8.dp)) }
        TextBtn("Open", Icons.Rounded.OpenInFull) { ui.openFull(item) }
    }
}

// ---- the parts every pane is built from ----

/** A titled block of rows on a card. */
@Composable
private fun Block(title: String, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CapsLabel(title, Modifier.weight(1f))
        trailing()
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cardColor()).border(1.dp, c.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp)).padding(4.dp),
        content = content,
    )
}

/**
 * A name and its value. A click copies the value. A [secret] one shows as dots until its eye is
 * pressed; [id] is what remembers that while the vault stays open.
 */
@Composable
private fun Field(ui: DesktopUi, label: String, value: String, id: String = "", secret: Boolean = false, mono: Boolean = false) {
    if (value.isBlank()) return
    val c = MaterialTheme.colorScheme
    val open = !secret || ui.revealed[id] == true
    HoverRow(
        false, { ui.copy(label, value) }, height = 36.dp,
        menu = {
            buildList {
                add(MenuItem("Copy ${label.lowercase()}") { ui.copy(label, value) })
                if (secret) add(MenuItem(if (open) "Hide" else "Show") { ui.revealed[id] = !open })
            }
        },
    ) {
        Text(label, style = Dt.small, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(148.dp))
        Text(
            if (open) value else MASK, style = if (mono || secret) Dt.mono else Dt.body, color = c.onSurface,
            maxLines = if (open) 6 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (secret) IconBtn(if (open) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (open) "Hide" else "Show", size = 28.dp) { ui.revealed[id] = !open }
        IconBtn(Icons.Rounded.ContentCopy, "Copy", size = 28.dp) { ui.copy(label, value) }
    }
}

/** Words that are read, not copied: notes. */
@Composable
private fun Notes(text: String) {
    if (text.isBlank()) return
    Block("Notes") { Text(text, style = Dt.body, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) }
}

// ---- 2FA code ----

@Composable
private fun CodeBody(ui: DesktopUi, item: Item, e: OtpEntry) {
    val c = MaterialTheme.colorScheme
    val settings by ui.state.settings.state.collectAsState()
    var now by remember { mutableStateOf(nowMillis()) }
    LaunchedEffect(Unit) { while (true) { now = nowMillis(); delay(500) } }
    val code = currentCode(e, now)
    val shown = !settings.hideCodes || ui.revealed[item.key] == true
    val timed = e.type == OtpType.TOTP
    val left = if (timed) Otp.remainingSeconds(e.period, now) else 0
    val ink = if (timed && left <= 5) Tint.DANGER.ink else Tint.CODE.ink
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Tint.CODE.soft).border(1.dp, Tint.CODE.color.copy(alpha = 0.22f), RoundedCornerShape(12.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (shown) Otp.grouped(code) else "••• •••",
                style = Dt.mono.copy(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp), color = ink, maxLines = 1, modifier = Modifier.weight(1f),
            )
            if (settings.hideCodes) IconBtn(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show", size = 32.dp) { ui.revealed[item.key] = !shown }
            Spacer(Modifier.width(6.dp))
            TextBtn("Copy", Icons.Rounded.ContentCopy, primary = true) { ui.copy("Code", code) }
        }
        if (timed) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(c.onSurface.copy(alpha = 0.08f))) {
                    Box(Modifier.fillMaxWidth(left.toFloat() / e.period.coerceAtLeast(1)).fillMaxHeight().background(ink))
                }
                Spacer(Modifier.width(12.dp))
                Text("${left}s", style = Dt.strong, color = ink)
                nextCode(e, now)?.let { next ->
                    Spacer(Modifier.width(14.dp))
                    Text("Next " + if (shown) Otp.grouped(next) else "••• •••", style = Dt.small, color = c.onSurfaceVariant)
                }
            }
        }
    }
    Block("Details") {
        Field(ui, "Service", e.issuer)
        Field(ui, "Account", e.account)
        Field(ui, "Tags", e.tags.joinToString(", "))
        Field(ui, "Kind", listOf(e.type.name, e.algorithm.name, "${e.digits} digits", if (timed) "${e.period} s" else "").filter { it.isNotBlank() }.joinToString(" · "))
        if (e.backupCodes.isNotEmpty()) Field(ui, "Recovery codes", "${e.backupLeft} of ${e.backupCodes.size} left")
    }
}

// ---- password ----

@Composable
private fun LoginBody(ui: DesktopUi, item: Item, l: LoginItem) {
    Block("Sign-in") {
        Field(ui, "Username", l.username)
        Field(ui, "Password", l.password, item.key + "/password", secret = true)
        if (l.passkey) Field(ui, "Passkey", "This account has a passkey")
        if (l.totp.isNotBlank()) Field(ui, "2FA", "A code is kept with this password")
    }
    if (l.url.isNotBlank() || l.moreUrls.isNotEmpty()) Block("Websites") {
        Field(ui, "Website", l.url)
        l.moreUrls.forEach { Field(ui, "Also", it) }
    }
    Notes(l.notes)
    Changed(ui, l.createdAt, l.updatedAt)
}

// ---- API key ----

@Composable
private fun ApiBody(ui: DesktopUi, item: Item, k: ApiKeyItem) {
    Block(k.kindLabel) {
        Field(ui, k.kindLabel, k.key, item.key + "/key", secret = true)
        Field(ui, "Key ID", k.keyId, mono = true)
        Field(ui, "Secret", k.secret, item.key + "/secret", secret = true)
        Field(ui, "Name in .env", k.envName, mono = true)
    }
    Block("Details") {
        Field(ui, "Service", k.service)
        Field(ui, "Scope", k.scope)
        Field(ui, "Website", k.url)
        if (k.expiresAt > 0) Field(ui, "Expires", formatDate(k.expiresAt))
        Field(ui, "More", k.details)
        ProjectField(ui, k.projectId)
    }
    Notes(k.notes)
    Changed(ui, k.createdAt, k.updatedAt)
}

// ---- env file or a service's set ----

@Composable
private fun SetBody(ui: DesktopUi, item: Item, set: EnvFile) {
    val c = MaterialTheme.colorScheme
    val live = set.entries.filter { !it.gone }
    val allKey = item.key + "/all"
    val all = ui.revealed[allKey] == true
    Block(
        if (live.size == 1) "1 value" else "${live.size} values",
        trailing = {
            if (live.any { it.secret && !it.plain }) { TextBtn(if (all) "Hide all" else "Show all", if (all) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility) { ui.revealed[allKey] = !all }; Spacer(Modifier.width(8.dp)) }
            TextBtn("Copy as ${set.envFormat.label}", Icons.Rounded.ContentCopy) { ui.copy("${set.envFormat.label} text", DesktopUi.dotEnv(set)) }
        },
    ) {
        if (live.isEmpty()) Text("No values in this one yet.", style = Dt.body, color = c.onSurfaceVariant, modifier = Modifier.padding(10.dp))
        live.forEach { e ->
            val id = item.key + "/" + e.key
            val secret = e.secret && !e.plain
            val open = !secret || all || ui.revealed[id] == true
            HoverRow(
                false, { ui.copy(e.key, e.value) }, height = 34.dp,
                menu = {
                    buildList {
                        add(MenuItem("Copy value") { ui.copy(e.key, e.value) })
                        add(MenuItem("Copy name") { ui.copy("Name", e.key) })
                        add(MenuItem("Copy NAME=value") { ui.copy(e.key, "${e.key}=${e.value}") })
                        if (secret && !all) add(MenuItem(if (open) "Hide" else "Show") { ui.revealed[id] = !open })
                    }
                },
            ) {
                Text(e.key, style = Dt.mono.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.42f).padding(end = 12.dp))
                Text(if (open) e.value else MASK, style = Dt.mono, color = if (open) c.onSurface else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.58f))
                if (secret && !all) IconBtn(if (open) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (open) "Hide" else "Show", size = 26.dp) { ui.revealed[id] = !open }
                IconBtn(Icons.Rounded.ContentCopy, "Copy value", size = 26.dp) { ui.copy(e.key, e.value) }
            }
        }
    }
    val gone = set.entries.size - live.size
    Block("Details") {
        Field(ui, "Kind", set.where())
        Field(ui, "Repo", set.repo)
        ProjectField(ui, set.projectId)
        if (gone > 0) Field(ui, "Removed", if (gone == 1) "1 value was removed on the service" else "$gone values were removed on the service")
    }
    Changed(ui, set.createdAt, set.updatedAt)
}

// ---- keystore ----

@Composable
private fun KeystoreBody(ui: DesktopUi, item: Item, k: KeystoreItem) {
    Block(k.signing.label) {
        Field(ui, "File", k.fileName)
        if (k.isStore) {
            Field(ui, "Format", k.format)
            Field(ui, if (k.signing == SigningKind.KEYSTORE) "Store password" else "Password", k.storePassword, item.key + "/store", secret = true)
        }
        // A profile's or key file's own facts; dates are kept as milliseconds.
        k.info.forEach { (key, v) ->
            val shown = if (key == "created" || key == "expires") v.toLongOrNull()?.let(::formatDate) ?: v else v
            Field(ui, key.replaceFirstChar { it.uppercase() }, shown, mono = key in setOf("uuid", "keyId", "issuerId", "appId", "teamId"))
        }
        ProjectField(ui, k.projectId)
    }
    k.aliases.forEach { a ->
        Block(if (a.isKey) "Key · ${a.alias}" else "Certificate · ${a.alias}") {
            Field(ui, "Alias", a.alias, mono = true)
            Field(ui, "Key password", a.keyPassword, item.key + "/" + a.alias, secret = true)
            a.cert?.let { cert ->
                Field(ui, "SHA-1", cert.sha1, mono = true)
                Field(ui, "SHA-256", cert.sha256, mono = true)
                Field(ui, "Expires", formatDate(cert.notAfter))
                Field(ui, "Owner", cert.subject)
            }
        }
    }
    Notes(k.notes)
    Changed(ui, k.createdAt, k.updatedAt)
}

// ---- project ----

@Composable
private fun ProjectBody(ui: DesktopUi, p: ProjectItem) {
    val v = ui.state.vault
    val sets by v.envFiles.collectAsState(); val stores by v.keystores.collectAsState(); val keys by v.apiKeys.collectAsState()
    val c = MaterialTheme.colorScheme
    val mine = sets.filter { it.projectId == p.id }.map { DesktopUi.setItem(it) } +
        stores.filter { it.projectId == p.id }.map { Item(Section.KEYSTORES, it.id, it.name, it.format, it.iconId, "") } +
        keys.filter { it.projectId == p.id }.map { Item(Section.API, it.id, it.title, it.kindLabel, it.iconId, "") }
    if (p.repo.isNotBlank() || p.repos.isNotEmpty() || p.vercel.isNotEmpty() || p.apps.isNotEmpty()) Block("Where it lives") {
        (listOf(p.repo) + p.repos).filter { it.isNotBlank() }.distinct().forEach { Field(ui, "Repo", it, mono = true) }
        p.vercel.forEach { Field(ui, "Vercel", it) }
        p.apps.forEach { Field(ui, "App", it.name) }
    }
    Block(if (mine.size == 1) "1 item" else "${mine.size} items") {
        if (mine.isEmpty()) Text("Nothing is linked to this project yet.", style = Dt.body, color = c.onSurfaceVariant, modifier = Modifier.padding(10.dp))
        mine.forEach { item ->
            HoverRow(false, { ui.jump(item.kind, item.id) }, height = 44.dp, menu = { rowMenu(ui, item) }) {
                Mark(ui, item, 28.dp)
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = Dt.strong, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.sub, style = Dt.small, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(when (item.kind) { Section.SETS -> "Set"; Section.KEYSTORES -> "Keystore"; else -> "Key" }, style = Dt.small, color = item.tint.ink, maxLines = 1)
            }
        }
    }
    Notes(p.notes)
    Changed(ui, p.createdAt, p.updatedAt)
}

/** The project an item belongs to, by name. */
@Composable
private fun ProjectField(ui: DesktopUi, projectId: String) {
    if (projectId.isBlank()) return
    val projects by ui.state.vault.projects.collectAsState()
    projects.firstOrNull { it.id == projectId }?.let { Field(ui, "Project", it.name) }
}

/** When an item was made and last changed. */
@Composable
private fun Changed(ui: DesktopUi, created: Long, updated: Long) {
    if (created <= 0 && updated <= 0) return
    Block("History") {
        if (created > 0) Field(ui, "Added", formatDate(created))
        if (updated > 0 && formatDate(updated) != formatDate(created)) Field(ui, "Changed", formatDate(updated))
    }
}
