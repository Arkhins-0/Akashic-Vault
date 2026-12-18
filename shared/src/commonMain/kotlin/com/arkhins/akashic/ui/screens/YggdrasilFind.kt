package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.PlatformBackHandler
import com.arkhins.akashic.ui.components.*
import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyFilter
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilySearch
import com.arkhins.akashic.vault.FamilySort
import com.arkhins.akashic.vault.Marriage
import com.arkhins.akashic.vault.Phones

// ---- a marriage: married, separated, divorced ----

/** The one word for a marriage as it stands. [widowed]: one of the two has passed away. */
internal fun bondWord(m: Marriage, widowed: Boolean): String = when {
    m.ended -> "Divorced"
    m.state == Marriage.SEPARATED -> "Separated"
    widowed -> "Widowed"
    else -> "Married"
}

/** The mark on a couple's line on the map: a broken heart once divorced, a pause while they live apart. */
@Composable
internal fun BondBadge(m: Marriage, modifier: Modifier, onClick: (() -> Unit)?) {
    val look = tagLook()
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.size(22.dp).clip(CircleShape).background(look.fill).border(1.dp, look.edge, CircleShape)
            .then(if (onClick != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (m.ended) Icon(Icons.Rounded.HeartBroken, "Divorced", Modifier.size(14.dp), tint = Tint.FAMILY.color)
        else Icon(Icons.Rounded.Pause, "Separated", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One choice of a few, as a tile: the picked one is filled and edged in its colour. */
@Composable
private fun StateTile(icon: ImageVector, label: String, tint: Tint, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(if (selected) tint.soft else cardColor()).border(2.dp, if (selected) tint.color else Color.Transparent, shape)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }.padding(12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint.color)
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun yearTyped(text: String): String = text.filter { it.isDigit() }.take(4)
private fun yearWrong(text: String): String? = if (text.isEmpty() || (text.toIntOrNull() ?: 0) in 1800..2100) null else "A year, like 2008"

/** What's said about the marriage of [a] and [b]: how it stands, and the years. */
@Composable
internal fun MarriageSheet(state: AppState, people: List<FamilyPerson>, a: String, b: String, onDismiss: () -> Unit) {
    val pa = people.firstOrNull { it.id == a }
    val pb = people.firstOrNull { it.id == b }
    if (pa == null || pb == null) { LaunchedEffect(Unit) { onDismiss() }; return }
    val was = remember(a, b) { Family.Index(people).marriage(a, b) }
    val widowed = pa.died || pb.died
    var how by remember { mutableStateOf(was.state) }
    var since by remember { mutableStateOf(was.since.takeIf { it > 0 }?.toString().orEmpty()) }
    var until by remember { mutableStateOf(was.until.takeIf { it > 0 }?.toString().orEmpty()) }
    KitSheet("${pa.shown} & ${pb.shown}", Tint.FAMILY, Icons.Rounded.Favorite, onDismiss) { close ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // With one of them gone, a marriage that never ended is a widowing.
            StateTile(if (widowed) Icons.Rounded.LocalFlorist else Icons.Rounded.Favorite, if (widowed) "Widowed" else "Married", if (widowed) Tint.NEUTRAL else Tint.ENV, how == Marriage.MARRIED, Modifier.weight(1f)) { how = Marriage.MARRIED }
            StateTile(Icons.Rounded.PauseCircle, "Separated", Tint.NEUTRAL, how == Marriage.SEPARATED, Modifier.weight(1f)) { how = Marriage.SEPARATED }
            StateTile(Icons.Rounded.HeartBroken, "Divorced", Tint.FAMILY, how == Marriage.DIVORCED, Modifier.weight(1f)) { how = Marriage.DIVORCED }
        }
        Spacer(Modifier.height(10.dp))
        Group {
            row { FormField(Icons.Rounded.Favorite, Tint.FAMILY, "Married in", since, { since = yearTyped(it) }, placeholder = "Year", error = yearWrong(since), keyboardType = KeyboardType.Number) }
            if (how != Marriage.MARRIED) row {
                FormField(
                    if (how == Marriage.DIVORCED) Icons.Rounded.HeartBroken else Icons.Rounded.PauseCircle, Tint.FAMILY,
                    if (how == Marriage.DIVORCED) "Divorced in" else "Separated in", until, { until = yearTyped(it) },
                    placeholder = "Year", error = yearWrong(until), keyboardType = KeyboardType.Number,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        MainButton("Save", enabled = yearWrong(since) == null && yearWrong(until) == null) {
            if (state.changeFamily { _, now -> FamilyEdits.setMarriage(people, a, b, how, since.toIntOrNull() ?: 0, until.toIntOrNull() ?: 0, now) }) close {}
        }
    }
}

/** Who a child lives with now their parents are apart: both, or one of the two. */
@Composable
internal fun HomeSheet(state: AppState, people: List<FamilyPerson>, child: String, onDismiss: () -> Unit) {
    val c = people.firstOrNull { it.id == child }
    val parents = c?.parents.orEmpty().mapNotNull { id -> people.firstOrNull { it.id == id } }
    if (c == null || parents.size != 2) { LaunchedEffect(Unit) { onDismiss() }; return }
    var with by remember { mutableStateOf(c.livesWith) }
    var since by remember { mutableStateOf(c.livesSince.takeIf { it > 0 }?.toString().orEmpty()) }
    KitSheet(c.shown, Tint.FAMILY, Icons.Rounded.Home, onDismiss, subtitle = "Lives with") { close ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StateTile(Icons.Rounded.Group, "Both", Tint.FAMILY, with.isEmpty(), Modifier.weight(1f)) { with = "" }
            parents.forEach { p -> StateTile(Icons.Rounded.Person, p.shown, Tint.FAMILY, with == p.id, Modifier.weight(1f)) { with = p.id } }
        }
        if (with.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Group { row { FormField(Icons.Rounded.Event, Tint.FAMILY, "Since", since, { since = yearTyped(it) }, placeholder = "Year", error = yearWrong(since), keyboardType = KeyboardType.Number) } }
        }
        Spacer(Modifier.height(14.dp))
        MainButton("Save", enabled = yearWrong(since) == null) {
            if (state.changeFamily { _, now -> FamilyEdits.setHome(people, child, with, since.toIntOrNull() ?: 0, now) }) close {}
        }
    }
}

// ---- the search page ----

/** What the search page was asked, kept while the map is looked at so it comes back as it was left. */
internal class FindState {
    var filter by mutableStateOf(FamilyFilter())
    var sort by mutableStateOf(FamilySort.NEAR)
}

/**
 * Everyone in the tree as a list that can be searched and narrowed: by name, relation, number, age or year
 * typed in, and by the choices under it. A tap opens that person on the map.
 */
@Composable
internal fun FamilyFindPage(
    state: AppState, people: List<FamilyPerson>, words: TreeWords, find: FindState,
    onClose: () -> Unit, onMap: (Set<String>) -> Unit, onPick: (String) -> Unit,
) {
    val contacts by state.vault.contacts.collectAsState()
    val today = remember { ymd() }
    val facts = remember(words, contacts) {
        val byId = contacts.associateBy { it.id }
        val linked = people.mapNotNull { p -> byId[p.contactId] }.associate { c -> c.id to (c.name to c.phones.map { ph -> ph.value.filter(Char::isDigit) }) }
        FamilySearch.Facts(words.index, words.rels, linked, today)
    }
    val firstPhone = remember(contacts) { contacts.associate { c -> c.id to c.phones.firstOrNull()?.value } }
    val f = find.filter
    val found = remember(facts, f, find.sort) { FamilySearch.find(f, facts, find.sort) }
    var tuning by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val uri = LocalUriHandler.current
    PlatformBackHandler(true) { onClose() }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to the map") { onClose() }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Yggdrasil", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Tint.FAMILY.ink)
                Text("Find someone", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
            if (f.any && found.isNotEmpty()) {
                RoundButton(Icons.Rounded.Map, "Show these on the map") { onMap(found.map { it.id }.toSet()) }
                Spacer(Modifier.width(6.dp))
            }
            Box {
                RoundButton(Icons.Rounded.Tune, "Filters") { tuning = true }
                if (f.set > 0) Text(
                    "${f.set}", color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).clip(CircleShape).background(Tint.FAMILY.solid).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        SearchField(f.text, "Name, relation, number, year", { find.filter = f.copy(text = it) }, Modifier.padding(horizontal = 12.dp))
        Row(
            Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Chip("Men", selected = f.gender == "m") { find.filter = f.copy(gender = if (f.gender == "m") null else "m") }
            Chip("Women", selected = f.gender == "f") { find.filter = f.copy(gender = if (f.gender == "f") null else "f") }
            Chip("Living", selected = f.living == true) { find.filter = f.copy(living = if (f.living == true) null else true) }
            Chip("Passed away", selected = f.living == false) { find.filter = f.copy(living = if (f.living == false) null else false) }
            SIDES.forEach { (key, label) -> Chip(label, selected = f.side == key) { find.filter = f.copy(side = if (f.side == key) null else key) } }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (found.size == people.size) "${people.size} people" else "${found.size} of ${people.size}",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    find.sort = FamilySort.entries[(find.sort.ordinal + 1) % FamilySort.entries.size]
                }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SwapVert, "Sort", Modifier.size(16.dp), tint = Tint.FAMILY.ink)
                Text(find.sort.label, style = MaterialTheme.typography.labelLarge, color = Tint.FAMILY.ink, modifier = Modifier.padding(start = 4.dp))
            }
        }
        if (found.isEmpty()) EmptyState(Icons.Rounded.PersonSearch, "Nobody fits", "Nobody in the tree matches all of that.")
        else LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(found, key = { it.id }) { p ->
                Row(
                    Modifier.fillMaxWidth().growIn().clip(RoundedCornerShape(18.dp)).background(cardColor())
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick(p.id) }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FamilyFace(p, 44.dp, Family.tag(p, today), null, false)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(p.shown, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val w = words.of(p)
                        if (w.isNotBlank()) Text(w, style = MaterialTheme.typography.bodySmall, color = Tint.FAMILY.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val wed = facts.wed(p)
                        val line = listOfNotNull(
                            p.born.takeIf { it.known }?.let { if (p.bornAbout) "Born about ${it.year}" else "Born ${it.show()}" },
                            if (p.died) "Passed away" + p.diedOn.show().let { if (it.isNotBlank()) " $it" else "" } else null,
                        ).plus(
                            // An empty place in the tree has no marriage of its own to tell.
                            if (!p.known) emptyList()
                            else FamilySearch.WED.filter { it in wed && it != FamilySearch.MARRIED && it != FamilySearch.SINGLE }.map { it.replaceFirstChar { c -> c.uppercase() } },
                        ).joinToString(" · ")
                        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    firstPhone[p.contactId]?.let { phone ->
                        MiniAction(Icons.Rounded.Call, "Call", Tint.CONTACT.ink, Tint.CONTACT.soft) { runCatching { uri.openUri(Phones.call(phone)) } }
                    }
                }
            }
        }
    }
    if (tuning) FindFilters(find) { tuning = false }
}

private val SIDES = listOf("father" to "Father's side", "mother" to "Mother's side", "spouse" to "Spouse's side", "children" to "Children", "line" to "My line")
private val AGES = listOf("Under 18" to (0 to 17), "18–39" to (18 to 39), "40–59" to (40 to 59), "60 and over" to (60 to 0))
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp, start = 4.dp))

/** Every way to narrow the search, as chips: tap one to set it, again to let it go. */
@Composable
private fun FindFilters(find: FindState, onDismiss: () -> Unit) {
    val f = find.filter
    fun set(next: FamilyFilter) { find.filter = next }
    KitSheet(
        "Filters", Tint.FAMILY, Icons.Rounded.Tune, onDismiss,
        actions = { if (f.set > 0) ToolbarAction(Icons.Rounded.FilterAltOff, "Clear all") { set(FamilyFilter(text = f.text)) } },
    ) { close ->
        Text("Gender", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp, start = 4.dp))
        ChipRow {
            listOf("m" to "Male", "f" to "Female", "t" to "Trans", "" to "Not known").forEach { (g, label) ->
                Chip(label, selected = f.gender == g) { set(f.copy(gender = if (f.gender == g) null else g)) }
            }
        }
        Label("Living")
        ChipRow {
            Chip("Living", selected = f.living == true) { set(f.copy(living = if (f.living == true) null else true)) }
            Chip("Passed away", selected = f.living == false) { set(f.copy(living = if (f.living == false) null else false)) }
        }
        Label("Side of the family")
        ChipRow { SIDES.forEach { (key, label) -> Chip(label, selected = f.side == key) { set(f.copy(side = if (f.side == key) null else key)) } } }
        Label("Marriage")
        ChipRow {
            FamilySearch.WED.forEach { w -> Chip(w.replaceFirstChar { it.uppercase() }, selected = f.wed == w) { set(f.copy(wed = if (f.wed == w) null else w)) } }
        }
        Label("Age")
        ChipRow {
            AGES.forEach { (label, range) ->
                val on = f.ageFrom == range.first && f.ageTo == range.second && (f.ageFrom > 0 || f.ageTo > 0)
                Chip(label, selected = on) { set(if (on) f.copy(ageFrom = 0, ageTo = 0) else f.copy(ageFrom = range.first, ageTo = range.second)) }
            }
        }
        Label("Born")
        Group {
            row { FormField(Icons.Rounded.Cake, Tint.FAMILY, "From year", f.bornFrom.takeIf { it > 0 }?.toString().orEmpty(), { set(f.copy(bornFrom = yearTyped(it).toIntOrNull() ?: 0)) }, placeholder = "1960", keyboardType = KeyboardType.Number) }
            row { FormField(Icons.Rounded.Cake, Tint.FAMILY, "To year", f.bornTo.takeIf { it > 0 }?.toString().orEmpty(), { set(f.copy(bornTo = yearTyped(it).toIntOrNull() ?: 0)) }, placeholder = "1975", keyboardType = KeyboardType.Number) }
        }
        Label("Birthday in")
        ChipRow { MONTHS.forEachIndexed { i, m -> Chip(m, selected = f.birthMonth == i + 1) { set(f.copy(birthMonth = if (f.birthMonth == i + 1) 0 else i + 1)) } } }
        Label("More")
        ChipRow {
            Chip("Has a contact", selected = f.contact == true) { set(f.copy(contact = if (f.contact == true) null else true)) }
            Chip("No contact", selected = f.contact == false) { set(f.copy(contact = if (f.contact == false) null else false)) }
            Chip("Has a photo", selected = f.photo == true) { set(f.copy(photo = if (f.photo == true) null else true)) }
            Chip("No photo", selected = f.photo == false) { set(f.copy(photo = if (f.photo == false) null else false)) }
            Chip("Not named yet", selected = f.unknown) { set(f.copy(unknown = !f.unknown)) }
        }
        Label("Sort by")
        ChipRow { FamilySort.entries.forEach { s -> Chip(s.label, selected = find.sort == s) { find.sort = s } } }
        Spacer(Modifier.height(16.dp))
        MainButton("Show") { close {} }
    }
}
