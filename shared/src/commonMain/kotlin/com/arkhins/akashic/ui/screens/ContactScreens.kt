package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.platform.localNow
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.*
import com.arkhins.akashic.vault.Attachment
import com.arkhins.akashic.vault.Birthdays
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.ContactLabel
import com.arkhins.akashic.vault.Contacts
import com.arkhins.akashic.vault.GoogleCsv
import com.arkhins.akashic.vault.Labeled
import com.arkhins.akashic.vault.Phones
import com.arkhins.akashic.vault.VCard
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---- shared bits ----

/** Today on this device's clock. */
internal fun today(): Birthdays.Day = localNow().let { Birthdays.Day(it[0], it[1], it[2]) }

/** A picked or downloaded picture as a contact's photo: a small JPEG. */
internal fun contactPhoto(bytes: ByteArray): Attachment? {
    val p = Images.pixels(bytes, Contacts.PHOTO_PX) ?: return null
    val jpg = Images.jpeg(p, 86) ?: return null
    return Attachment("photo.jpg", "image/jpeg", Vault.b64(jpg), nowMillis())
}

private val faces = listOf(
    Color(0xFFF97316) to Color(0xFFE11D48), Color(0xFF0EA5E9) to Color(0xFF6366F1), Color(0xFF22C55E) to Color(0xFF0D9488),
    Color(0xFFA855F7) to Color(0xFFEC4899), Color(0xFFF59E0B) to Color(0xFFCA8A04), Color(0xFF64748B) to Color(0xFF334155),
)

/** A person's round picture: their photo, else their initials on a colour of their own. */
@Composable
internal fun ContactAvatar(c: ContactItem, size: Dp, cake: Boolean = false) {
    val photo = remember(c.photo) { c.photo?.let { runCatching { Images.decode(Vault.unb64(it.data)) }.getOrNull() } }
    Box(Modifier.size(size)) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        else {
            val (a, b) = faces[(c.name.hashCode() and 0x7fffffff) % faces.size]
            Box(Modifier.fillMaxSize().clip(CircleShape).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                Text(c.initials, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.36f).sp, maxLines = 1)
            }
        }
        if (cake) Box(
            Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp).size(size * 0.42f).clip(CircleShape).background(Tint.CONTACT.color)
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Cake, null, Modifier.size(size * 0.26f), tint = Color.White) }
    }
}

/** The links a contact's buttons open, and a word for any that fails. */
@Composable
private fun rememberOpener(state: AppState): (String) -> Unit {
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    return remember(uri) { { url -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); runCatching { uri.openUri(url) }.onFailure { state.say(scope, "Couldn't open it: ${it.message ?: "no app for this"}") } } }
}

/** The chat app picked in Settings, its link and icon. */
private fun chatLink(app: String, number: String) = if (app == "telegram") Phones.telegram(number) else Phones.whatsapp(number)
/** An app's own logo and colour, or a plain icon in a kind's colour when the catalog lacks it. */
internal class Mark(val icon: ImageVector, val color: Color, /** Drawn in its own colours. */ val full: Boolean = false)

@Composable
private fun mark(slug: String, fallback: ImageVector, tint: Tint): Mark = BrandCatalog.bySlug(slug)?.let { b -> ColourLogos.of(b.title)?.let { Mark(it, b.color, full = true) } ?: Mark(b.icon, b.color) } ?: Mark(fallback, tint.color)

@Composable
internal fun chatMark(app: String): Mark = if (app == "telegram") mark("telegram", Icons.AutoMirrored.Rounded.Send, Tint.UPI) else mark("whatsapp", Icons.Rounded.Chat, Tint.ENV)

// ---- the list ----

/** The contacts page worked out once: who's shown, whose day is coming, the labels and how many each holds. */
internal class ContactPage(val all: List<ContactItem>, val shown: List<ContactItem>, val soon: List<Birthdays.Upcoming>, val labels: List<Pair<String, Int>>, val today: Birthdays.Day)

internal const val STARRED = "★"

@Composable
internal fun rememberContactPage(state: AppState, query: String, filter: String): ContactPage {
    val all by state.vault.contacts.collectAsState()
    val labels by state.vault.contactLabels.collectAsState()
    val day = remember { today() }
    return remember(all, labels, query, filter) {
        val q = query.trim()
        val shown = Contacts.sorted(all.filter { c ->
            (filter.isEmpty() || (filter == STARRED && c.starred) || c.labels.any { it.equals(filter, true) }) && c.matches(q)
        })
        val names = (labels.sortedBy { it.name.lowercase() }.map { it.name } + all.flatMap { it.labels }.sortedBy { it.lowercase() }).distinctBy { it.lowercase() }
        ContactPage(all, shown, Birthdays.upcoming(all, day, 30), names.map { n -> n to all.count { c -> c.labels.any { it.equals(n, true) } } }, day)
    }
}

internal fun LazyListScope.contactList(state: AppState, page: ContactPage, query: String, filter: String, onFilter: (String) -> Unit) {
    item {
        var importing by remember { mutableStateOf(false) }
        var exporting by remember { mutableStateOf(false) }
        var google by remember { mutableStateOf(false) }
        Section("People") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionAction(Brands.Google, "Google Contacts", Tint.CONTACT) { google = true }
                SectionAction(Icons.Rounded.FolderShared, "Labels", Tint.CONTACT) { state.push(Screen.ContactLabels) }
                SectionAction(Icons.Rounded.Download, "Import", Tint.CONTACT) { importing = true }
                if (page.all.isNotEmpty()) SectionAction(Icons.Rounded.IosShare, "Export", Tint.CONTACT) { exporting = true }
                SectionAction(Icons.Rounded.NotificationsActive, "Birthday reminders", Tint.CONTACT) { state.push(Screen.ContactSettings) }
            }
        }
        if (importing) ImportSheet(state) { importing = false }
        if (google) GoogleContactsSheet(state) { google = false }
        if (exporting) ExportSheet(state, page) { exporting = false }
    }
    if (page.all.isEmpty()) { item { EmptyState(Category.CONTACTS.icon, "No contacts yet", "Import from the phone or a .vcf file, or add one.") }; return }
    if (query.isBlank() && filter.isEmpty()) item {
        StatTiles(listOf(
            Stat(Icons.Rounded.Contacts, Tint.CONTACT, "${page.all.size}", if (page.all.size == 1) "Person" else "People"),
            Stat(Icons.Rounded.Cake, Tint.CONTACT, "${page.soon.count { it.inDays <= 7 }}", "Birthdays soon"),
        ) + listOfNotNull(page.labels.size.takeIf { it > 0 }?.let { n -> Stat(Icons.Rounded.FolderShared, Tint.CONTACT, "$n", if (n == 1) "Label" else "Labels") { state.push(Screen.ContactLabels) } }))
    }
    if (query.isBlank() && filter.isEmpty() && page.soon.isNotEmpty()) item {
        Section("Birthdays coming up")
        BirthdayStrip(state, page.soon.take(12), page.today)
    }
    if (page.labels.isNotEmpty() || page.all.any { it.starred } || filter.isNotEmpty()) item {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("All · ${page.all.size}", Tint.CONTACT, selected = filter.isEmpty()) { onFilter("") }
            val starred = page.all.count { it.starred }
            if (starred > 0) Chip("Starred · $starred", Tint.CONTACT, selected = filter == STARRED) { onFilter(if (filter == STARRED) "" else STARRED) }
            page.labels.forEach { (n, count) -> Chip("$n · $count", Tint.CONTACT, selected = filter.equals(n, true)) { onFilter(if (filter.equals(n, true)) "" else n) } }
        }
    }
    if (page.shown.isEmpty()) { item { EmptyState(Icons.Rounded.Search, "Nothing found", if (query.isNotBlank()) "No one matches \"${query.trim()}\"." else "No one under this label.") }; return }
    page.shown.groupBy { it.letter }.forEach { (letter, people) ->
        item(key = "letter-$letter") {
            Text(letter.toString(), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = Tint.CONTACT.ink, modifier = Modifier.padding(start = 26.dp, top = 12.dp, bottom = 4.dp))
        }
        items(people, key = { it.id }) { c -> ContactRow(state, c, page.today) }
    }
}

@Composable
private fun BirthdayStrip(state: AppState, soon: List<Birthdays.Upcoming>, day: Birthdays.Day) {
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        soon.forEach { u ->
            val today = u.inDays == 0
            Column(
                Modifier.width(98.dp).clip(RoundedCornerShape(18.dp)).background(if (today) Tint.CONTACT.soft else cardColor())
                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.push(Screen.ContactView(u.contact.id)) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ContactAvatar(u.contact, 42.dp, cake = today)
                Text(u.contact.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Text(
                    Birthdays.whenText(u.date, day) + (u.turns?.takeIf { today }?.let { " · $it" } ?: "") + if (u.anniversary) " ♥" else "",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Tint.CONTACT.ink, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ContactRow(state: AppState, c: ContactItem, day: Birthdays.Day) {
    val settings by state.settings.state.collectAsState()
    val open = rememberOpener(state)
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val phone = c.phones.firstOrNull()?.value?.takeIf { it.startsWith("+") || it.length >= 7 }
    val bday = c.birthday?.takeIf { it.valid }?.let { Birthdays.daysUntil(it, day) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).growIn().clip(RoundedCornerShape(18.dp)).background(cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.push(Screen.ContactView(c.id)) }
            .padding(start = 12.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(c, 42.dp, cake = bday == 0)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (c.starred) Icon(Icons.Rounded.Star, null, Modifier.padding(start = 4.dp).size(15.dp), tint = Tint.API.color)
                c.labels.firstOrNull()?.let { l ->
                    Text(l, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = Tint.CONTACT.ink, maxLines = 1,
                        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(6.dp)).background(Tint.CONTACT.soft).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            val line = if (bday != null && bday <= 7) "Birthday " + (if (bday == 0) "today" else if (bday == 1) "tomorrow" else "in $bday days") + (phone?.let { " · " + Phones.pretty(it) } ?: "") else c.line()
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = if (bday != null && bday <= 7) Tint.CONTACT.ink else cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (phone != null) {
            val app = settings.contactChat
            val chat = chatMark(app)
            MiniAction(chat.icon, if (app == "telegram") "Telegram" else "WhatsApp", chat.color, chat.color.copy(alpha = 0.15f)) { open(chatLink(app, phone)) }
            Spacer(Modifier.width(8.dp))
            MiniAction(Icons.Rounded.Call, "Call", Tint.CONTACT.ink, Tint.CONTACT.soft) { open(Phones.call(phone)) }
        }
    }
}

@Composable
internal fun MiniAction(icon: ImageVector, label: String, ink: Color, fill: Color, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(fill)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(20.dp), tint = ink) }
}

// ---- import and export ----

@Composable
private fun ImportSheet(state: AppState, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by state.settings.state.collectAsState()
    var found by remember { mutableStateOf<List<ContactItem>?>(null) }
    var photoLinks by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var fill by remember { mutableStateOf(true) }
    val all by state.vault.contacts.collectAsState()
    KitSheet("Import contacts", Tint.CONTACT, Icons.Rounded.Download, onDismiss, dismissible = busy == null, subtitle = found?.let { "${it.size} found" }) { close ->
        val list = found
        if (list == null) {
            val phone = state.platform.readContacts
            TileGrid(listOfNotNull(
                phone?.let { read ->
                    GridTile(Icons.Rounded.ContactPhone, Tint.CONTACT, "Phone contacts", "Your Google account's contacts on this phone") {
                        busy = "Reading the phone's contacts…"
                        scope.launch {
                            val got = runCatching { read() }.getOrNull()
                            busy = null
                            if (got == null) { state.say(scope, "Couldn't read the contacts: the Contacts permission wasn't given"); return@launch }
                            val made = withContext(Dispatchers.Default) {
                                got.map { pc -> pc.contact.copy(phones = pc.contact.phones.map { it.copy(value = Phones.normalize(it.value, settings.contactCountry)) }.distinctBy { Phones.key(it.value) },
                                    photo = pc.photo?.let(::contactPhoto)) }
                            }
                            photoLinks = emptyMap(); found = made
                        }
                    }
                },
                GridTile(Icons.Rounded.Description, Tint.CONTACT, "vCard file", ".vcf from contacts.google.com → Export") {
                    state.platform.pickTextFile { text ->
                        if (text == null) return@pickTextFile
                        val read = VCard.read(text, settings.contactCountry)
                        if (read.isEmpty()) { state.say(scope, "No contacts in that file: it isn't a vCard (.vcf)"); return@pickTextFile }
                        photoLinks = read.mapIndexedNotNull { i, r -> r.photoUrl?.let { i to it } }.toMap()
                        found = read.map { it.contact }
                    }
                },
            ))
            busy?.let { b -> Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text(b, Modifier.padding(start = 10.dp)) } }
        } else {
            val matched = remember(list, all) { list.count { c -> all.any { it.sameAs(c) } } }
            StatTiles(listOf(
                Stat(Icons.Rounded.Contacts, Tint.CONTACT, "${list.size}", "Found"),
                Stat(Icons.Rounded.PersonAdd, Tint.CONTACT, "${list.size - matched}", "New"),
                Stat(Icons.Rounded.People, Tint.NEUTRAL, "$matched", "Already here"),
            ))
            if (matched > 0) FormToggle(Icons.Rounded.AutoFixHigh, Tint.CONTACT, "Fill in what's missing on the $matched", fill) { fill = it }
            busy?.let { b -> Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text(b, Modifier.padding(start = 10.dp)) } }
            Spacer(Modifier.height(12.dp))
            MainButton(if (list.size - matched > 0) "Import ${list.size - matched}" else "Fill in $matched", Modifier.fillMaxWidth(), enabled = busy == null && (list.size > matched || fill)) {
                scope.launch {
                    var people = list
                    val http = state.platform.http
                    if (photoLinks.isNotEmpty() && http != null) {
                        // Google's file only links each photo: fetched once, then kept in the vault.
                        var done = 0
                        people = people.mapIndexed { i, c ->
                            val link = photoLinks[i]
                            if (link == null || c.photo != null) c else {
                                busy = "Fetching photos ${++done} of ${photoLinks.size}…"
                                val bytes = runCatching { http.bytes(link, 3_000_000) }.getOrNull()
                                c.copy(photo = bytes?.let { withContext(Dispatchers.Default) { contactPhoto(it) } })
                            }
                        }
                    }
                    busy = "Saving…"
                    val (added, filled) = state.vault.importContacts(people, fill)
                    busy = null
                    close { state.say(scope, listOfNotNull("$added added".takeIf { added > 0 }, "$filled filled in".takeIf { filled > 0 }).joinToString(" · ").ifBlank { "Nothing new" }) }
                }
            }
        }
    }
}

@Composable
private fun ExportSheet(state: AppState, page: ContactPage, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf("") }
    val people = remember(page.all, label) { Contacts.sorted(if (label.isEmpty()) page.all else page.all.filter { c -> c.labels.any { it.equals(label, true) } }) }
    fun hand(name: String, text: String) {
        val bytes = text.encodeToByteArray()
        val share = state.platform.shareFile
        if (share != null) share(name, bytes) else state.platform.saveFile(name, bytes) { ok -> if (ok) state.say(scope, "Saved $name") }
    }
    KitSheet("Export contacts", Tint.CONTACT, Icons.Rounded.IosShare, onDismiss, subtitle = "${people.size} people") { close ->
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("All · ${page.all.size}", Tint.CONTACT, selected = label.isEmpty()) { label = "" }
            page.labels.forEach { (n, count) -> Chip("$n · $count", Tint.CONTACT, selected = label == n) { label = n } }
        }
        val base = "contacts" + label.takeIf { it.isNotEmpty() }?.let { "-" + it.lowercase().replace(' ', '-') }.orEmpty()
        TileGrid(listOf(
            GridTile(Icons.Rounded.ContactPage, Tint.CONTACT, "vCard (.vcf)", "Google, iPhone, any phone. Photos included") { close { hand("$base.vcf", VCard.write(people)) } },
            GridTile(Icons.Rounded.TableChart, Tint.CONTACT, "Google CSV", "Opens in Sheets; contacts.google.com imports it") { close { hand("$base.csv", GoogleCsv.write(people)) } },
        ))
        SoftNote("The file isn't encrypted. Anyone with it sees the numbers.", Tint.DANGER, Icons.Rounded.LockOpen, Modifier.padding(top = 10.dp))
    }
}

// ---- a contact's page ----

@Composable
fun ContactViewScreen(state: AppState, id: String) {
    val all by state.vault.contacts.collectAsState()
    val c = all.firstOrNull { it.id == id } ?: run { LaunchedEffect(Unit) { state.pop() }; return }
    val settings by state.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    val open = rememberOpener(state)
    val day = remember { today() }
    var confirmDelete by remember { mutableStateOf(false) }
    var big by remember { mutableStateOf(false) }
    fun copy(label: String, value: String) = state.copy(scope, label, value)
    val phone = c.phones.firstOrNull()?.value
    val mail = c.emails.firstOrNull()?.value

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(if (c.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (c.starred) "Unstar" else "Star") { state.vault.saveContact(c.copy(starred = !c.starred)) }
            ToolbarAction(Icons.Rounded.IosShare, "Share as vCard") {
                val name = c.name.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifBlank { "contact" } + ".vcf"
                val bytes = VCard.write(listOf(c)).encodeToByteArray()
                val share = state.platform.shareFile
                if (share != null) share(name, bytes) else state.platform.saveFile(name, bytes) { ok -> if (ok) state.say(scope, "Saved $name") }
            }
            ToolbarAction(Icons.Rounded.Edit, "Edit") { state.push(Screen.ContactEdit(c.id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete", danger = true) { confirmDelete = true }
        }
        Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.clip(CircleShape).clickable(enabled = c.photo != null) { big = true }) { ContactAvatar(c, 96.dp) }
            Text(c.name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, start = 24.dp, end = 24.dp))
            if (c.work.isNotBlank()) Text(c.work, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (c.labels.isNotEmpty()) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { c.labels.forEach { Chip(it, Tint.CONTACT) } }
        }
        // What can be done with them, as tiles: a call, a message, their chat apps, an email, a video call.
        val acts = listOfNotNull(
            phone?.let { p -> Triple(Mark(Icons.Rounded.Call, Tint.CONTACT.color), "Call") { open(Phones.call(p)) } },
            phone?.let { p -> Triple(mark("googlemessages", Icons.Rounded.Sms, Tint.CODE), "Message") { open(Phones.sms(p)) } },
            phone?.let { p -> Triple(mark("whatsapp", Icons.Rounded.Chat, Tint.ENV), "WhatsApp") { open(Phones.whatsapp(p)) } },
            phone?.let { p -> Triple(mark("telegram", Icons.AutoMirrored.Rounded.Send, Tint.UPI), "Telegram") { open(Phones.telegram(p)) } },
            mail?.let { m -> Triple(if (m.endsWith("@gmail.com", true) || m.endsWith("@googlemail.com", true)) mark("gmail", Icons.Rounded.Mail, Tint.LOGIN) else Mark(Icons.Rounded.Mail, Tint.LOGIN.color), "Email") { open(Phones.mail(m)) } },
            Triple(mark("googlemeet", Icons.Rounded.VideoCall, Tint.ENV), "Meet") { open(Phones.MEET) },
        )
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            acts.chunked(if (acts.size > 4) 3 else acts.size.coerceAtLeast(1)).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    line.forEach { (look, label, go) ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(cardColor()).clickable(onClick = go).padding(top = 14.dp, bottom = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(look.color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                Icon(look.icon, null, Modifier.size(22.dp), tint = if (look.full) Color.Unspecified else look.color)
                            }
                            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(top = 6.dp), maxLines = 1)
                        }
                    }
                }
            }
        }
        InTheTree(state, c.id)
        if (c.phones.isNotEmpty()) {
            Section(if (c.phones.size == 1) "Phone" else "Phones")
            Group {
                c.phones.forEach { p ->
                    row {
                        InfoRow(if (p.type == "Work") Icons.Rounded.Work else if (p.type == "Home") Icons.Rounded.Home else Icons.Rounded.Smartphone, Tint.CONTACT,
                            p.type.ifBlank { "Phone" } + (Phones.countryOf(p.value)?.takeIf { it.code != settings.contactCountry }?.let { " · ${it.name}" } ?: ""),
                            Phones.pretty(p.value), mono = true, onCopy = { copy("Number", p.value) }) {
                            val chat = chatMark(settings.contactChat)
                            MiniAction(chat.icon, "Chat", chat.color, chat.color.copy(alpha = 0.15f)) { open(chatLink(settings.contactChat, p.value)) }
                            Spacer(Modifier.width(8.dp))
                            MiniAction(Icons.Rounded.Call, "Call", Tint.CONTACT.ink, Tint.CONTACT.soft) { open(Phones.call(p.value)) }
                        }
                    }
                }
            }
        }
        if (c.emails.isNotEmpty()) {
            Section("Email")
            Group {
                c.emails.forEach { e -> row { InfoRow(Icons.Rounded.Mail, Tint.LOGIN, e.type.ifBlank { "Email" }, e.value, onCopy = { copy("Email", e.value) }) { MiniAction(Icons.Rounded.Send, "Write", Tint.LOGIN.ink, Tint.LOGIN.soft) { open(Phones.mail(e.value)) } } } }
            }
        }
        val dates = listOfNotNull(c.birthday?.takeIf { it.valid }?.let { "Birthday" to it }) + c.events.filter { it.valid }.map { it.type.ifBlank { "Date" } to it }
        if (dates.isNotEmpty()) {
            Section("Dates")
            Group {
                dates.forEach { (what, d) ->
                    val n = Birthdays.daysUntil(d, day)
                    val turns = Birthdays.turning(d, day)
                    val soon = when (n) { 0 -> "today"; 1 -> "tomorrow"; else -> "in $n days" }
                    val extra = if (what == "Birthday") (turns?.let { " · turns $it $soon" } ?: " · $soon") else (turns?.let { " · $it years $soon" } ?: " · $soon")
                    row { InfoRow(if (what == "Birthday") Icons.Rounded.Cake else if (what.equals("Anniversary", true)) Icons.Rounded.Favorite else Icons.Rounded.Event, Tint.CONTACT, what, d.show() + extra) }
                }
            }
        }
        if (c.addresses.isNotEmpty()) {
            Section(if (c.addresses.size == 1) "Address" else "Addresses")
            Group {
                c.addresses.forEach { a ->
                    row {
                        InfoRow(if (a.type == "Work") Icons.Rounded.Work else Icons.Rounded.Home, Tint.CONTACT, a.type.ifBlank { "Address" }, a.value, lines = 4, onCopy = { copy("Address", a.value) }) {
                            MiniAction(Icons.Rounded.Map, "Map", Tint.CONTACT.ink, Tint.CONTACT.soft) { open("https://www.google.com/maps/search/?api=1&query=" + mapQuery(a.value.replace('\n', ' '))) }
                        }
                    }
                }
            }
        }
        val more = listOfNotNull(
            c.nickname.takeIf { it.isNotBlank() }?.let { Triple(Icons.Rounded.Badge, "Nickname", it) },
            listOf(c.phoneticFirst, c.phoneticLast).filter { it.isNotBlank() }.joinToString(" ").takeIf { it.isNotBlank() }?.let { Triple(Icons.Rounded.RecordVoiceOver, "Said as", it) },
            c.department.takeIf { it.isNotBlank() }?.let { Triple(Icons.Rounded.Apartment, "Department", it) },
        ) + c.relations.map { Triple(Icons.Rounded.Diversity3, it.type.ifBlank { "Relation" }, it.value) }
        if (more.isNotEmpty() || c.websites.isNotEmpty()) {
            Section("More")
            Group {
                more.forEach { (icon, label, value) -> row { InfoRow(icon, Tint.CONTACT, label, value, onCopy = { copy(label, value) }) } }
                c.websites.forEach { w -> row { InfoRow(Icons.Rounded.Language, Tint.CONTACT, w.type.ifBlank { "Website" }, w.value, onCopy = { copy("Website", w.value) }) { MiniAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open", Tint.CONTACT.ink, Tint.CONTACT.soft) { open(if (w.value.contains("://")) w.value else "https://${w.value}") } } } }
            }
        }
        if (c.notes.isNotBlank()) { Section("Notes"); NotesCard(c.notes) }
    }
    if (big) c.photo?.let { ph -> remember(ph) { Images.decode(Vault.unb64(ph.data)) } }?.let { bmp -> ZoomViewer(bmp, c.name, emptyList(), 0, {}, { big = false }) }
    if (confirmDelete) ConfirmDelete("Delete ${c.name}?", "They're removed from the vault. The phone's own contacts aren't touched.", onCancel = { confirmDelete = false }) {
        confirmDelete = false
        state.googleContacts.deleted(c)
        state.vault.delete(c.id)
        state.pop()
    }
}

/** A value on a contact's page: its icon tile, its kind above it, buttons at the end; a tap copies it. */
@Composable
private fun InfoRow(icon: ImageVector, tint: Tint, label: String, value: String, mono: Boolean = false, lines: Int = 2, onCopy: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).then(if (onCopy != null) Modifier.clickable(onClick = onCopy) else Modifier).padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(icon, tint, 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1)
            Text(value, style = if (mono) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum") else MaterialTheme.typography.bodyLarge,
                color = cs.onSurface, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

// ---- adding and changing one ----

/** A number while it's typed: its country's code apart from the rest. */
private data class PhoneDraft(val code: String, val number: String, val type: String)

private fun draftOf(p: Labeled, fallback: String): PhoneDraft {
    val c = Phones.countryOf(p.value)
    return if (c != null) PhoneDraft(c.code, p.value.drop(1 + c.code.length), p.type) else PhoneDraft(fallback, p.value, p.type)
}

/** "20/12/1995" or "20/12": the day first, as written in India. */
private fun parseDay(text: String): ContactDate? {
    val n = text.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toInt() }
    if (n.size < 2) return null
    val y = n.getOrNull(2)?.let { if (it in 0..99) (if (it + 2000 > today().year) 1900 + it else 2000 + it) else it } ?: 0
    return ContactDate(n[1], n[0], y).takeIf { it.valid && (it.year == 0 || it.year in 1900..2100) }
}

private fun dayText(d: ContactDate?) = d?.takeIf { it.valid }?.let { "${it.day.toString().padStart(2, '0')}/${it.month.toString().padStart(2, '0')}" + if (it.year > 0) "/${it.year}" else "" }.orEmpty()

@Composable
fun ContactEditScreen(state: AppState, id: String?) {
    val all by state.vault.contacts.collectAsState()
    val labels by state.vault.contactLabels.collectAsState()
    val settings by state.settings.state.collectAsState()
    val existing = remember(id) { id?.let { i -> all.firstOrNull { it.id == i } } }
    val scope = rememberCoroutineScope()
    var c by remember { mutableStateOf(existing ?: ContactItem()) }
    var phones by remember { mutableStateOf(existing?.phones?.map { draftOf(it, settings.contactCountry) }?.ifEmpty { null } ?: listOf(PhoneDraft(settings.contactCountry, "", "Mobile"))) }
    var emails by remember { mutableStateOf(existing?.emails?.ifEmpty { null } ?: listOf(Labeled("", "Personal"))) }
    var birthday by remember { mutableStateOf(dayText(existing?.birthday)) }
    var anniversary by remember { mutableStateOf(dayText(existing?.anniversary)) }
    var newLabel by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf(setOf<String>()) }
    var picking by remember { mutableStateOf(false) }
    fun has(k: String, v: Boolean) = v || k in shown
    val bday = parseDay(birthday)
    val ann = parseDay(anniversary)

    fun save() {
        val code = settings.contactCountry
        val made = c.copy(
            first = c.first.trim(), last = c.last.trim(), middle = c.middle.trim(), prefix = c.prefix.trim(), suffix = c.suffix.trim(), nickname = c.nickname.trim(),
            phones = phones.filter { it.number.isNotBlank() }.map { p -> Labeled(if (p.number.trim().startsWith("+")) Phones.normalize(p.number, code) else Phones.normalize(p.number, p.code), p.type) }
                .distinctBy { Phones.key(it.value) },
            emails = emails.map { it.copy(value = it.value.trim()) }.filter { it.value.isNotEmpty() },
            addresses = c.addresses.map { it.copy(value = it.value.trim()) }.filter { it.value.isNotEmpty() },
            relations = c.relations.map { it.copy(value = it.value.trim()) }.filter { it.value.isNotEmpty() },
            websites = c.websites.map { it.copy(value = it.value.trim()) }.filter { it.value.isNotEmpty() },
            birthday = bday, events = c.events.filterNot { it.type.equals("anniversary", true) } + listOfNotNull(ann?.copy(type = "Anniversary")),
            company = c.company.trim(), department = c.department.trim(), jobTitle = c.jobTitle.trim(), notes = c.notes.trim(),
        )
        val saved = state.vault.saveContact(made)
        state.pop()
        if (existing == null) state.push(Screen.ContactView(saved.id))
    }

    val canSave = (c.first.isNotBlank() || c.last.isNotBlank() || c.company.isNotBlank() || c.nickname.isNotBlank() || phones.any { it.number.isNotBlank() } || emails.any { it.value.isNotBlank() }) &&
        (birthday.isBlank() || bday != null) && (anniversary.isBlank() || ann != null)

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() }) {
            if (c.photo != null) ToolbarAction(Icons.Rounded.HideImage, "Remove the photo") { c = c.copy(photo = null) }
            ToolbarAction(Icons.Rounded.AddAPhoto, "Photo") { picking = true }
        }
        PageHeader(existing?.name ?: "Add person", subtitle = if (existing == null) "New contact" else "Edit") {
            Box(Modifier.clip(CircleShape).clickable { picking = true }) { ContactAvatar(c, 60.dp) }
        }
        Group {
            row { FormField(Icons.Rounded.Badge, Tint.CONTACT, "First name", c.first, { c = c.copy(first = it) }, capitalize = true) }
            row { FormField(Icons.Rounded.Badge, Tint.CONTACT, "Last name", c.last, { c = c.copy(last = it) }, capitalize = true) }
            if (has("name", c.middle.isNotBlank() || c.prefix.isNotBlank() || c.suffix.isNotBlank())) {
                row { FormField(Icons.Rounded.Badge, Tint.CONTACT, "Middle name", c.middle, { c = c.copy(middle = it) }, capitalize = true) }
                row { FormField(Icons.Rounded.Badge, Tint.CONTACT, "Prefix", c.prefix, { c = c.copy(prefix = it) }, "Dr", capitalize = true) }
                row { FormField(Icons.Rounded.Badge, Tint.CONTACT, "Suffix", c.suffix, { c = c.copy(suffix = it) }, "Jr", capitalize = true) }
            }
            if (has("nick", c.nickname.isNotBlank())) row { FormField(Icons.Rounded.Face, Tint.CONTACT, "Nickname", c.nickname, { c = c.copy(nickname = it) }, capitalize = true) }
        }
        Section("Phone") { SectionAction(Icons.Rounded.Add, "Add a number", Tint.CONTACT) { phones = phones + PhoneDraft(settings.contactCountry, "", "Mobile") } }
        Group {
            phones.forEachIndexed { i, p ->
                row {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CountryPicker(p.code) { code -> phones = phones.mapIndexed { j, x -> if (j == i) x.copy(code = code) else x } }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            BareField(p.number, { v -> phones = phones.mapIndexed { j, x -> if (j == i) x.copy(number = v.filter { ch -> ch.isDigit() || ch in "+ -()" }) else x } }, "98765 43210",
                                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), keyboardType = KeyboardType.Phone)
                            Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                (Contacts.phoneTypes + listOfNotNull(p.type.takeIf { it.isNotBlank() && it !in Contacts.phoneTypes })).forEach { t ->
                                    Chip(t, Tint.CONTACT, selected = p.type == t) { phones = phones.mapIndexed { j, x -> if (j == i) x.copy(type = t) else x } }
                                }
                            }
                        }
                        IconButton({ phones = phones.filterIndexed { j, _ -> j != i } }, Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        Section("Email") { SectionAction(Icons.Rounded.Add, "Add an email", Tint.CONTACT) { emails = emails + Labeled("", "Personal") } }
        Group {
            emails.forEachIndexed { i, e ->
                row {
                    FormRow(Icons.Rounded.Mail, Tint.LOGIN, e.type.ifBlank { "Email" }, trailing = {
                        IconButton({ emails = emails.filterIndexed { j, _ -> j != i } }, Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }) {
                        BareField(e.value, { v -> emails = emails.mapIndexed { j, x -> if (j == i) x.copy(value = v.trim()) else x } }, "name@example.com", keyboardType = KeyboardType.Email, capitalization = KeyboardCapitalization.None)
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Contacts.emailTypes.forEach { t -> Chip(t, Tint.LOGIN, selected = e.type == t) { emails = emails.mapIndexed { j, x -> if (j == i) x.copy(type = t) else x } } }
                        }
                    }
                }
            }
        }
        Section("Dates")
        Group {
            row { DayField(Icons.Rounded.Cake, "Birthday", birthday, bday) { birthday = it } }
            if (has("ann", anniversary.isNotBlank())) row { DayField(Icons.Rounded.Favorite, "Anniversary", anniversary, ann) { anniversary = it } }
        }
        Section("Labels")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val names = (labels.map { it.name } + all.flatMap { it.labels } + c.labels).distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
            names.forEach { n ->
                val on = c.labels.any { it.equals(n, true) }
                Chip(n, Tint.CONTACT, selected = on) { c = c.copy(labels = if (on) c.labels.filterNot { it.equals(n, true) } else c.labels + n) }
            }
            Chip("+ New label", Tint.CONTACT) { newLabel = "" }
        }
        newLabel?.let { nl ->
            Group(Modifier.padding(top = 6.dp)) {
                row {
                    FormRow(Icons.Rounded.CreateNewFolder, Tint.CONTACT, "New label", trailing = {
                        IconButton({
                            val n = nl.trim()
                            if (n.isNotEmpty()) { state.vault.saveContactLabel(ContactLabel(name = n, icon = Contacts.iconFor(n))); c = c.copy(labels = (c.labels + n).distinctBy { it.lowercase() }) }
                            newLabel = null
                        }, Modifier.size(40.dp)) { Icon(Icons.Rounded.Done, "Add the label", tint = Tint.CONTACT.ink) }
                    }) { BareField(nl, { newLabel = it }, "Family", capitalization = KeyboardCapitalization.Words) }
                }
            }
        }
        // The rest stays out of the way until asked for.
        if (has("work", c.company.isNotBlank() || c.jobTitle.isNotBlank())) {
            Section("Work")
            Group {
                row { FormField(Icons.Rounded.Business, Tint.CONTACT, "Company", c.company, { c = c.copy(company = it) }, capitalize = true) }
                row { FormField(Icons.Rounded.Apartment, Tint.CONTACT, "Department", c.department, { c = c.copy(department = it) }, capitalize = true) }
                row { FormField(Icons.Rounded.Work, Tint.CONTACT, "Job title", c.jobTitle, { c = c.copy(jobTitle = it) }, capitalize = true) }
            }
        }
        if (c.addresses.isNotEmpty()) {
            Section("Address") { SectionAction(Icons.Rounded.Add, "Add an address", Tint.CONTACT) { c = c.copy(addresses = c.addresses + Labeled("", "Home")) } }
            Group { c.addresses.forEachIndexed { i, a -> row { ListedField(Icons.Rounded.Home, a, listOf("Home", "Work", "Other"), "Street, city, PIN", multi = true, { v -> c = c.copy(addresses = c.addresses.mapIndexed { j, x -> if (j == i) v else x }) }) { c = c.copy(addresses = c.addresses.filterIndexed { j, _ -> j != i }) } } } }
        }
        if (c.relations.isNotEmpty()) {
            Section("Relations") { SectionAction(Icons.Rounded.Add, "Add a relation", Tint.CONTACT) { c = c.copy(relations = c.relations + Labeled("", "Spouse")) } }
            Group { c.relations.forEachIndexed { i, a -> row { ListedField(Icons.Rounded.Diversity3, a, Contacts.relationTypes, "Their name", multi = false, { v -> c = c.copy(relations = c.relations.mapIndexed { j, x -> if (j == i) v else x }) }) { c = c.copy(relations = c.relations.filterIndexed { j, _ -> j != i }) } } } }
        }
        if (c.websites.isNotEmpty()) {
            Section("Websites") { SectionAction(Icons.Rounded.Add, "Add a website", Tint.CONTACT) { c = c.copy(websites = c.websites + Labeled("", "Website")) } }
            Group { c.websites.forEachIndexed { i, a -> row { ListedField(Icons.Rounded.Language, a, emptyList(), "example.com", multi = false, { v -> c = c.copy(websites = c.websites.mapIndexed { j, x -> if (j == i) v else x }) }) { c = c.copy(websites = c.websites.filterIndexed { j, _ -> j != i }) } } } }
        }
        if (has("notes", c.notes.isNotBlank())) {
            Section("Notes")
            Group { row { FormRow(Icons.Rounded.Notes, Tint.CONTACT, "Notes") { BareField(c.notes, { c = c.copy(notes = it) }, "Anything else", singleLine = false, maxLines = 8) } } }
        }
        val offers = listOfNotNull(
            ("work" to "+ Company").takeUnless { has("work", c.company.isNotBlank() || c.jobTitle.isNotBlank()) },
            ("addr" to "+ Address").takeIf { c.addresses.isEmpty() },
            ("ann" to "+ Anniversary").takeUnless { has("ann", anniversary.isNotBlank()) },
            ("rel" to "+ Relation").takeIf { c.relations.isEmpty() },
            ("web" to "+ Website").takeIf { c.websites.isEmpty() },
            ("nick" to "+ Nickname").takeUnless { has("nick", c.nickname.isNotBlank()) },
            ("name" to "+ Middle name, prefix").takeUnless { has("name", c.middle.isNotBlank() || c.prefix.isNotBlank() || c.suffix.isNotBlank()) },
            ("notes" to "+ Notes").takeUnless { has("notes", c.notes.isNotBlank()) },
        )
        if (offers.isNotEmpty()) {
            Section("More")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                offers.forEach { (k, label) ->
                    Chip(label, Tint.CONTACT) {
                        when (k) {
                            "addr" -> c = c.copy(addresses = listOf(Labeled("", "Home")))
                            "rel" -> c = c.copy(relations = listOf(Labeled("", "Spouse")))
                            "web" -> c = c.copy(websites = listOf(Labeled("", "Website")))
                            else -> shown = shown + k
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (picking) KitSheet("Photo", Tint.CONTACT, Icons.Rounded.AddAPhoto, { picking = false }) { close ->
        fun use(bytes: ByteArray?) { val a = bytes?.let(::contactPhoto); if (a != null) c = c.copy(photo = a) else if (bytes != null) state.say(scope, "That file isn't a picture") }
        TileGrid(listOfNotNull(
            state.platform.takePhoto?.let { take -> GridTile(Icons.Rounded.PhotoCamera, Tint.CONTACT, "Camera", "Take one now") { close { take { f -> use(f?.bytes) } } } },
            GridTile(Icons.Rounded.PhotoLibrary, Tint.CONTACT, "Gallery", "Pick a picture") { close { state.platform.pickPicture { f -> use(f?.bytes) } } },
        ))
    }
}

/** A typed day, "20-12-1995" or "20-12", with the calendar beside it. */
@Composable
private fun DayField(icon: ImageVector, label: String, text: String, parsed: ContactDate?, onChange: (String) -> Unit) {
    val digits = dayDigits(text)
    FormRow(icon, Tint.CONTACT, label, error = if ((digits.length == 4 || digits.length == 8) && parsed == null) "$label: not a real day" else null, trailing = {
        val at = parsed?.let { com.arkhins.akashic.vault.Dates.of(if (it.year > 0) it.year else 2000, it.month, it.day) } ?: 0L
        DatePickButton(at, Tint.CONTACT, label.lowercase()) { picked ->
            val iso = com.arkhins.akashic.dev.isoDate(picked)
            onChange("${iso.substring(8, 10)}/${iso.substring(5, 7)}/${iso.substring(0, 4)}")
        }
    }) {
        BareField(digits, { v -> onChange(slashed(v.filter { it.isDigit() }.take(8))) }, "DD-MM-YYYY · year optional", keyboardType = KeyboardType.Number, visualTransformation = DayDashes)
        parsed?.let { Text(it.show(), style = MaterialTheme.typography.bodySmall, color = Tint.CONTACT.ink) }
    }
}

/** An address, relation or website: its value, its kind as chips, and a way to take it off. */
@Composable
private fun ListedField(icon: ImageVector, v: Labeled, kinds: List<String>, hint: String, multi: Boolean, onChange: (Labeled) -> Unit, onRemove: () -> Unit) {
    FormRow(icon, Tint.CONTACT, v.type.ifBlank { "Value" }, trailing = {
        IconButton(onRemove, Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }) {
        BareField(v.value, { onChange(v.copy(value = it)) }, hint, singleLine = !multi, maxLines = if (multi) 4 else 1, capitalization = if (hint == "example.com") KeyboardCapitalization.None else KeyboardCapitalization.Words)
        if (kinds.isNotEmpty()) Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            (kinds + listOfNotNull(v.type.takeIf { it.isNotBlank() && it !in kinds })).forEach { t -> Chip(t, Tint.CONTACT, selected = v.type == t) { onChange(v.copy(type = t)) } }
        }
    }
}

/** The calling code before a number, "IN +91", dropping down the countries. */
@Composable
private fun CountryPicker(code: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val c = Phones.countries.firstOrNull { it.code == code }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { open = true }.padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${c?.iso ?: ""} +$code".trim(), style = MaterialTheme.typography.labelLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontWeight = FontWeight.Bold), maxLines = 1)
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 360.dp)) {
            Phones.countries.forEach { k ->
                DropdownMenuItem(
                    text = { Text("${k.name}  +${k.code}", fontWeight = if (k.code == code) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onPick(k.code) },
                    trailingIcon = { if (k.code == code && k.iso == c?.iso) Icon(Icons.Rounded.Done, null, tint = Tint.CONTACT.ink) },
                )
            }
        }
    }
}

// ---- labels, as folders ----

internal val labelColours: Map<String, Tint> = mapOf(
    "rose" to Tint.PROJECT, "sky" to Tint.LOGIN, "amber" to Tint.API, "violet" to Tint.CLOUD, "green" to Tint.ENV,
    "teal" to Tint.RECOVERY, "orange" to Tint.KEYSTORE, "pink" to Tint.CARD, "slate" to Tint.NEUTRAL,
)

internal fun labelIcon(id: String): ImageVector = when (id) {
    "family" -> Icons.Rounded.FamilyRestroom; "friends" -> Icons.Rounded.Groups; "work" -> Icons.Rounded.Work; "school" -> Icons.Rounded.School
    "sport" -> Icons.Rounded.SportsCricket; "home" -> Icons.Rounded.Home; "star" -> Icons.Rounded.Star; "travel" -> Icons.Rounded.Flight
    "health" -> Icons.Rounded.LocalHospital; "money" -> Icons.Rounded.Payments; "church" -> Icons.Rounded.TempleHindu
    else -> Icons.Rounded.Folder
}

@Composable
fun ContactLabelsScreen(state: AppState) {
    val all by state.vault.contacts.collectAsState()
    val kept by state.vault.contactLabels.collectAsState()
    val haptics = LocalHapticFeedback.current
    // Labels kept on their own, and any a contact carries that has none yet.
    val labels = remember(all, kept) {
        kept + all.flatMap { it.labels }.distinctBy { it.lowercase() }.filter { n -> kept.none { it.name.equals(n, true) } }.map { ContactLabel(name = it, icon = Contacts.iconFor(it)) }
    }.sortedBy { it.name.lowercase() }
    var editing by remember { mutableStateOf<ContactLabel?>(null) }
    var viewing by remember { mutableStateOf<String?>(null) }
    Page {
        TopBar({ state.pop() }) { ToolbarAction(Icons.Rounded.CreateNewFolder, "New label") { editing = ContactLabel() } }
        PageHeader("Labels", subtitle = "Contacts") { BigTintIcon(Icons.Rounded.FolderShared, Tint.CONTACT) }
        if (labels.isEmpty()) EmptyState(Icons.Rounded.FolderShared, "No labels yet", "Make one for family, friends or work.")
        labels.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { l ->
                    val tint = labelColours[l.colour] ?: Tint.CONTACT
                    val count = all.count { c -> c.labels.any { it.equals(l.name, true) } }
                    Column(
                        Modifier.weight(1f).heightIn(min = 120.dp).clip(RoundedCornerShape(20.dp)).background(cardColor())
                            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); viewing = l.name }.padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            TintTile(labelIcon(l.icon), tint, 42.dp)
                            Spacer(Modifier.weight(1f))
                            IconButton({ editing = l }, Modifier.size(34.dp)) { Icon(Icons.Rounded.Edit, "Edit ${l.name}", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Text(l.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
                        Text(if (count == 1) "1 person" else "$count people", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    editing?.let { l -> LabelSheet(state, l, all) { editing = null } }
    viewing?.let { name -> LabelPeopleSheet(state, name, all) { viewing = null } }
}

/** Make a label or change one: its name, colour and icon; or delete it (the people stay). */
@Composable
private fun LabelSheet(state: AppState, label: ContactLabel, all: List<ContactItem>, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(label.name) }
    var colour by remember { mutableStateOf(label.colour) }
    var icon by remember { mutableStateOf(label.icon.ifBlank { "folder" }) }
    var deleting by remember { mutableStateOf(false) }
    val isNew = label.name.isBlank()
    KitSheet(if (isNew) "New label" else label.name, labelColours[colour] ?: Tint.CONTACT, labelIcon(icon), onDismiss, actions = {
        if (!isNew) ToolbarAction(Icons.Rounded.DeleteOutline, "Delete label", danger = true) { deleting = true }
    }) { close ->
        Group {
            row { FormField(Icons.Rounded.Label, Tint.CONTACT, "Name", name, { name = it }, "Family", capitalize = true) }
        }
        Text("Colour", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("" to Tint.CONTACT) + labelColours.toList()).forEach { (id, t) ->
                Box(Modifier.size(36.dp).clip(CircleShape).background(t.color).clickable { colour = id }, contentAlignment = Alignment.Center) {
                    if (colour == id) Icon(Icons.Rounded.Done, null, Modifier.size(20.dp), tint = Color.White)
                }
            }
        }
        Text("Icon", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Contacts.LABEL_ICONS.forEach { id ->
                val t = labelColours[colour] ?: Tint.CONTACT
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(if (icon == id) t.soft else cardColor()).clickable { icon = id }, contentAlignment = Alignment.Center) {
                    Icon(labelIcon(id), null, Modifier.size(22.dp), tint = if (icon == id) t.ink else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        val clash = name.isNotBlank() && !name.trim().equals(label.name, true) && (state.vault.contactLabels.value.any { it.name.equals(name.trim(), true) } || all.any { c -> c.labels.any { it.equals(name.trim(), true) } })
        if (clash) SoftNote("There's already a label called ${name.trim()}", Tint.DANGER)
        MainButton(if (isNew) "Make label" else "Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank() && !clash) {
            close { state.vault.renameContactLabel(label, label.copy(name = name.trim(), colour = colour, icon = icon)) }
        }
    }
    if (deleting) ConfirmDelete("Delete ${label.name}?", "The label goes; the people in it stay.", onCancel = { deleting = false }) {
        deleting = false
        state.vault.deleteContactLabel(label)
        onDismiss()
    }
}

/** The people under a label, to open, and to take out of it. */
@Composable
private fun LabelPeopleSheet(state: AppState, name: String, all: List<ContactItem>, onDismiss: () -> Unit) {
    val people = remember(all, name) { Contacts.sorted(all.filter { c -> c.labels.any { it.equals(name, true) } }) }
    var adding by remember { mutableStateOf(false) }
    KitSheet(name, Tint.CONTACT, Icons.Rounded.FolderShared, onDismiss, subtitle = if (people.size == 1) "1 person" else "${people.size} people", actions = {
        ToolbarAction(Icons.Rounded.PersonAdd, "Add people") { adding = !adding }
    }) { close ->
        val list = if (adding) Contacts.sorted(all.filter { c -> c.labels.none { it.equals(name, true) } }) else people
        if (list.isEmpty()) Text(if (adding) "Everyone is already in it." else "No one in it yet. Add with the person button.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        Column(Modifier.heightIn(max = 460.dp).verticalScrollSafe()) {
            list.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(cardColor()).clickable { if (!adding) close { state.push(Screen.ContactView(c.id)) } }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ContactAvatar(c, 36.dp)
                    Text(c.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
                    if (adding) IconButton({ state.vault.saveContact(c.copy(labels = c.labels + name)) }, Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "Add ${c.name}", tint = Tint.CONTACT.ink) }
                    else IconButton({ state.vault.saveContact(c.copy(labels = c.labels.filterNot { it.equals(name, true) })) }, Modifier.size(36.dp)) { Icon(Icons.Rounded.Close, "Take ${c.name} out", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun Modifier.verticalScrollSafe(): Modifier = this.then(Modifier.verticalScroll(rememberScrollState()))

// ---- Settings → Contacts ----

@Composable
fun ContactSettingsScreen(state: AppState) {
    val settings by state.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    val days = listOf(0 to "On the day", 1 to "Day before", 2 to "Days before", 3 to "Days before", 7 to "A week before", 14 to "Two weeks")
    var countryOpen by remember { mutableStateOf(false) }
    Page {
        TopBar({ state.pop() })
        PageHeader("Contacts", subtitle = "Settings") { BigTintIcon(Icons.Rounded.Cake, Tint.CONTACT) }
        Group {
            row {
                FormToggle(Icons.Rounded.NotificationsActive, Tint.CONTACT, "Birthday reminders", settings.birthdayReminders,
                    detail = if (settings.birthdayReminders) "At ${clock(settings.birthdayAt)} on the days below" else null) { on ->
                    scope.launch {
                        if (on && !state.platform.askToNotify()) { state.say(scope, "Notifications are off for Akashic in the device's settings"); return@launch }
                        state.setBirthdays(on)
                    }
                }
            }
        }
        var google by remember { mutableStateOf(false) }
        val g by state.googleContacts.state.collectAsState()
        Group(Modifier.padding(top = 8.dp)) {
            row { LinkRow(Brands.Google, Tint.CONTACT, "Google Contacts", when { !g.available -> "Links on Android"; g.linked -> (g.email.ifBlank { "Linked" }) + (if (g.at > 0) " · synced " + ago(g.at) else ""); else -> "Not linked" }) { google = true } }
        }
        if (google) GoogleContactsSheet(state) { google = false }
        if (settings.birthdayReminders) {
            Section("Remind me")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                days.chunked(3).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        line.forEach { (n, label) ->
                            val on = n in settings.birthdayDays
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Tint.CONTACT.soft else cardColor())
                                    .clickable { state.settings.update { s -> s.copy(birthdayDays = if (on) (s.birthdayDays - n).ifEmpty { s.birthdayDays } else (s.birthdayDays + n).sorted()) } }
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("$n", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (on) Tint.CONTACT.ink else MaterialTheme.colorScheme.onSurface)
                                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (on) Tint.CONTACT.ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Group(Modifier.padding(top = 8.dp)) {
                row {
                    FormRow(Icons.Rounded.Schedule, Tint.CONTACT, "At") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(7 * 60, 8 * 60, 9 * 60, 10 * 60, 12 * 60, 18 * 60, 21 * 60).forEach { m -> Chip(clock(m), Tint.CONTACT, selected = settings.birthdayAt == m) { state.settings.update { it.copy(birthdayAt = m) } } }
                        }
                    }
                }
                row { FormToggle(Icons.Rounded.Favorite, Tint.CONTACT, "Anniversaries too", settings.birthdayAnniversaries) { on -> state.settings.update { it.copy(birthdayAnniversaries = on) }; scope.launch { state.saveWatchList() } } }
                row { FormToggle(Icons.Rounded.Visibility, Tint.CONTACT, "Names in the notification", settings.birthdayNames, detail = if (settings.birthdayNames) null else "\"A birthday today\", the name after unlock") { on -> state.settings.update { it.copy(birthdayNames = on) }; scope.launch { state.saveWatchList() } } }
            }
        }
        Section("Numbers")
        Group {
            row {
                FormRow(Icons.Rounded.Public, Tint.CONTACT, "Default country code") {
                    Box {
                        val k = Phones.countries.firstOrNull { it.code == settings.contactCountry }
                        Text("${k?.name ?: "Code"} · +${settings.contactCountry}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clickable { countryOpen = true }.padding(vertical = 4.dp))
                        DropdownMenu(countryOpen, { countryOpen = false }, Modifier.heightIn(max = 360.dp)) {
                            Phones.countries.distinctBy { it.code }.forEach { c -> DropdownMenuItem(text = { Text("${c.name}  +${c.code}") }, onClick = { countryOpen = false; state.settings.update { it.copy(contactCountry = c.code) } }) }
                        }
                    }
                }
            }
            row {
                FormRow(Icons.Rounded.Chat, Tint.CONTACT, "Chat button on rows") {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("whatsapp" to "WhatsApp", "telegram" to "Telegram").forEach { (id, label) -> Chip(label, Tint.CONTACT, selected = settings.contactChat == id) { state.settings.update { it.copy(contactChat = id) } } }
                    }
                }
            }
        }
    }
}

private fun clock(minutes: Int) = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

// ---- Home ----

/** Birthdays in the next week, for Home's strip; empty when there are none. */
@Composable
internal fun rememberSoonBirthdays(state: AppState): List<Birthdays.Upcoming> {
    val all by state.vault.contacts.collectAsState()
    val settings by state.settings.state.collectAsState()
    val day = remember { today() }
    return remember(all, settings.birthdayAnniversaries) { Birthdays.upcoming(all, day, 7, settings.birthdayAnniversaries) }
}

@Composable
internal fun HomeBirthdays(state: AppState, soon: List<Birthdays.Upcoming>) {
    if (soon.isEmpty()) return
    LayerHeader(Icons.Rounded.Cake, Tint.CONTACT, "Coming up")
    BirthdayStrip(state, soon, remember { today() })
}

/** An address made safe for a maps link: letters, digits and -_.~ stay, the rest are %XX (UTF-8). */
private fun mapQuery(text: String): String = buildString {
    text.encodeToByteArray().forEach { b ->
        val c = (b.toInt() and 0xFF)
        if (c.toChar().let { it.isLetterOrDigit() && c < 128 || it in "-_.~" }) append(c.toChar())
        else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
    }
}
