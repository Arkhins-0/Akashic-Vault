package com.arkhins.akashic.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyCheck
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyMap
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilySide
import com.arkhins.akashic.vault.Phones
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ---- people who aren't family ----

/** A kind of tie: a friend, a partner, and so on. [work] puts them on the Work layer, the rest are on Friends. */
internal class TieKind(val id: String, val label: String, val detail: String, val icon: ImageVector, val tint: Tint, val work: Boolean)

internal val TIE_KINDS = listOf(
    TieKind("friend", "Friend", "Close to them", Icons.Rounded.Diversity3, Tint.RECOVERY, false),
    TieKind("partner", "Business partner", "Works with them", Icons.Rounded.Handshake, Tint.LOGIN, true),
    TieKind("colleague", "Colleague", "Same workplace", Icons.Rounded.Work, Tint.LOGIN, true),
    TieKind("neighbour", "Neighbour", "Lives nearby", Icons.Rounded.House, Tint.RECOVERY, false),
    TieKind("mentor", "Mentor", "Teacher or guide", Icons.Rounded.School, Tint.RECOVERY, false),
)

internal fun tieKind(id: String): TieKind? = TIE_KINDS.firstOrNull { it.id == id }
/** "Friend", or the words of a kind of your own ("Landlord"). */
internal fun tieLabel(id: String): String = tieKind(id)?.label ?: id.trim().ifBlank { "Someone" }.replaceFirstChar { it.uppercaseChar() }
internal fun tieTint(id: String): Tint = tieKind(id)?.tint ?: Tint.CLOUD
internal fun tieIcon(id: String): ImageVector = tieKind(id)?.icon ?: Icons.Rounded.Star
internal fun tieAtWork(id: String): Boolean = tieKind(id)?.work == true

/**
 * The friends and partners beside someone on the map: their faces, overlapped, at the photo's top-left corner, and a
 * "+N" when there are more than three. A tap lists them.
 */
@Composable
internal fun TieCluster(owner: FamilyPerson, x: Float, y: Float, ties: List<FamilyPerson>, fade: Float, onTap: () -> Unit) {
    if (ties.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val bg = MaterialTheme.colorScheme.background
    val shown = ties.take(3)
    val width = 18f * (shown.size - 1) + 26f + if (ties.size > 3) 22f else 0f
    Row(
        Modifier.offset((x + (FamilyLayout.CELL - FamilyLayout.PHOTO) / 2 - width + 14f).dp, (y - 12f).dp).graphicsLayer { alpha = fade }
            .clip(CircleShape).clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTap() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEachIndexed { i, t ->
            Box(Modifier.offset(x = (-8 * i).dp).size(26.dp).clip(CircleShape).background(bg).padding(2.dp).clip(CircleShape).background(tieTint(t.tie).color.copy(alpha = 0.25f))) {
                FamilyFace(t, 22.dp, "", null, false)
            }
        }
        if (ties.size > 3) Text(
            "+${ties.size - 3}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            modifier = Modifier.offset(x = (-8 * shown.size).dp).clip(CircleShape).background(tieTint(ties[3].tie).solid).padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

/** Someone who isn't family: who they are, whose they are, call and chat, and their page. */
@Composable
internal fun TieSheet(state: AppState, p: FamilyPerson, owner: FamilyPerson?, onDismiss: () -> Unit) {
    val contacts by state.vault.contacts.collectAsState()
    val contact = contacts.firstOrNull { it.id == p.contactId }
    val uri = LocalUriHandler.current
    val people by state.vault.family.collectAsState()
    var sure by remember { mutableStateOf(false) }
    if (sure) {
        com.arkhins.akashic.ui.screens.ConfirmDelete("Take ${p.shown} out?", "They're removed from beside ${owner?.shown ?: "the tree"}.", confirm = "Take out", onCancel = { sure = false }) {
            if (state.changeFamily { newId, now -> FamilyEdits.remove(people, p.id, newId, now) }) {
                state.sayUndo("${p.shown} taken out") { state.vault.setFamily(people); "Back as they were" }
                onDismiss()
            } else sure = false
        }
        return
    }
    val tint = tieTint(p.tie)
    KitSheet(p.shown, tint, tieIcon(p.tie), onDismiss, subtitle = tieLabel(p.tie) + (owner?.let { " of ${it.shown}" } ?: ""), actions = {
        ToolbarAction(Icons.Rounded.Edit, "Edit") { onDismiss(); state.push(Screen.FamilyEdit(p.id)) }
        ToolbarAction(Icons.Rounded.DeleteOutline, "Take out", danger = true) { sure = true }
    }) { close ->
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FamilyFace(p, 60.dp, Family.tag(p, ymd()), null, p.contactId.isNotBlank())
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(p.shown, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(tieLabel(p.tie), style = MaterialTheme.typography.labelLarge, color = tint.ink)
            }
        }
        if (p.born.known) FactRow(Icons.Rounded.Cake, tint, if (p.bornAbout) "Born about ${p.born.year}" else "Born ${p.born.show()}", value = Family.age(p, ymd())?.let { "$it yrs" })
        if (contact != null) {
            val phone = contact.phones.firstOrNull()?.value
            FactRow(Icons.Rounded.Contacts, Tint.CONTACT, contact.name, phone?.let(Phones::pretty) ?: "Open the contact", trailing = {
                if (phone != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolbarAction(Icons.Rounded.Call, "Call") { runCatching { uri.openUri(Phones.call(phone)) } }
                }
            }) { close { state.push(Screen.ContactView(contact.id)) } }
        }
        if (p.tags.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            p.tags.forEach { Chip(it, Tint.PROJECT) }
        }
        if (p.notes.isNotBlank()) {
            PanelLabel("Notes")
            Text(p.notes, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Everyone beside [owner], as a list: a tap opens them. */
@Composable
internal fun TieListSheet(owner: FamilyPerson, ties: List<FamilyPerson>, onDismiss: () -> Unit, onOpen: (FamilyPerson) -> Unit, onAdd: () -> Unit) {
    KitSheet("Beside ${owner.shown}", Tint.RECOVERY, Icons.Rounded.Diversity3, onDismiss, subtitle = if (ties.size == 1) "1 person" else "${ties.size} people", actions = {
        ToolbarAction(Icons.Rounded.PersonAdd, "Add someone") { onAdd() }
    }) { close ->
        ties.sortedBy { it.shown.lowercase() }.forEach { t ->
            PersonRow(t, tieLabel(t.tie), tieTint(t.tie)) { close { onOpen(t) } }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
internal fun PersonRow(p: FamilyPerson, line: String, tint: Tint, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FamilyFace(p, 40.dp, "", null, false)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(p.shown, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

// ---- the minimap ----

/** Each side's colour on the minimap and in the circles. */
@Composable
internal fun sideColours(): Map<FamilySide?, Color> = mapOf(
    FamilySide.YOU to Tint.CONTACT.color, FamilySide.FATHER to Tint.LOGIN.color, FamilySide.MOTHER to Tint.CARD.color,
    FamilySide.SPOUSE to Tint.CLOUD.color, FamilySide.CHILDREN to Tint.FAMILY.color, FamilySide.OTHER to Tint.NEUTRAL.color, null to Tint.NEUTRAL.color,
)

/**
 * The whole tree as dots in each side's colour, with an amber box for what's on screen. Drag the box to move, tap to
 * jump there, double-tap to see everyone. It fades after a few seconds without moving and comes back on the next move.
 */
@Composable
internal fun Minimap(
    map: FamilyMap, sideOf: (String) -> FamilySide?, cam: TreeCam, viewW: Float, viewH: Float, viewTop: Float,
    modifier: Modifier, onMove: (TreeCam) -> Unit, onAll: () -> Unit,
) {
    val density = LocalDensity.current.density
    val colours = sideColours()
    val amber = Color(0xFFF59E0B)
    // Awake while the map moves; faded a few seconds after.
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(cam) { awake = true; kotlinx.coroutines.delay(2600); awake = false }
    val alpha by animateFloatAsState(if (awake) 1f else 0.35f, tween(400))
    val maxW = 124f
    val maxH = 150f
    val s = min(maxW / map.width.coerceAtLeast(1f), maxH / map.height.coerceAtLeast(1f))
    val w = map.width * s
    val h = map.height * s
    val camNow by rememberUpdatedState(cam)
    /** Where the screen's middle goes for a point [at] on the minimap, in dp of the minimap. */
    fun centreOn(at: Offset): TreeCam {
        val c = camNow
        val tx = at.x / density / s
        val ty = at.y / density / s
        return TreeCam(viewW / 2 - tx * c.k * density, viewTop + (viewH - viewTop) / 2 - ty * c.k * density, c.k)
    }
    Box(
        modifier.size(w.dp + 12.dp, h.dp + 12.dp).graphicsLayer { this.alpha = alpha }.clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.82f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(14.dp)).padding(6.dp),
    ) {
        Canvas(
            Modifier.size(w.dp, h.dp)
                .pointerInput(map) { detectTapGestures(onDoubleTap = { onAll() }, onTap = { awake = true; onMove(centreOn(it)) }) }
                .pointerInput(map) {
                    detectDragGestures(onDragStart = { awake = true }) { change, drag ->
                        change.consume()
                        val c = camNow
                        // The box follows the finger: the map moves the other way, at the map's scale.
                        onMove(c.copy(x = c.x - drag.x / s * c.k, y = c.y - drag.y / s * c.k))
                    }
                },
        ) {
            val d = density
            for ((id, spot) in map.spots) {
                val col = colours[sideOf(id)] ?: colours.getValue(null)
                drawCircle(col, radius = 2.2f * d, center = Offset((spot.x + FamilyLayout.CELL / 2) * s * d, (spot.y + FamilyLayout.PHOTO / 2) * s * d))
            }
            // What's on screen, in the map's own units.
            val x0 = (-cam.x) / (cam.k * d)
            val y0 = (viewTop - cam.y) / (cam.k * d)
            val x1 = (viewW - cam.x) / (cam.k * d)
            val y1 = (viewH - cam.y) / (cam.k * d)
            val l = (x0 * s * d).coerceIn(0f, size.width)
            val t = (y0 * s * d).coerceIn(0f, size.height)
            val r = (x1 * s * d).coerceIn(0f, size.width)
            val b = (y1 * s * d).coerceIn(0f, size.height)
            if (r > l && b > t) {
                drawRoundRect(amber.copy(alpha = 0.14f), Offset(l, t), Size(r - l, b - t), CornerRadius(3 * d))
                drawRoundRect(amber, Offset(l, t), Size(r - l, b - t), CornerRadius(3 * d), style = Stroke(1.6f * d))
            }
        }
    }
}

// ---- circles: you in the middle ----

/**
 * You in the middle, then rings: family close by, friends, work. A tap on a ring's name lists who's on it. A tap on a
 * face says who they are and what they are to you, with an arrow to their page; a tap anywhere else puts that away.
 */
@Composable
internal fun CirclesPage(
    me: FamilyPerson?, close: List<FamilyPerson>, friends: List<FamilyPerson>, work: List<FamilyPerson>,
    lineOf: (FamilyPerson) -> String, picked: String?, onPick: (String?) -> Unit, onClose: () -> Unit, onOpen: (FamilyPerson) -> Unit,
) {
    var listing by remember { mutableStateOf<Int?>(null) }
    val rings = listOf(Triple("Family close by", Tint.FAMILY, close), Triple("Friends", Tint.RECOVERY, friends), Triple("Work", Tint.LOGIN, work))
    val haptics = LocalHapticFeedback.current
    val quiet = remember { MutableInteractionSource() }
    com.arkhins.akashic.ui.PlatformBackHandler(true) { if (picked != null) onPick(null) else onClose() }
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)
            .clickable(quiet, indication = null) { onPick(null) },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to the tree") { onClose() }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Yggdrasil", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Tint.FAMILY.ink)
                    Text("Circles", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rings.forEachIndexed { i, (name, tint, list) -> Chip("$name · ${list.size}", tint, selected = listing == i) { onPick(null); listing = i } }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(12.dp), contentAlignment = Alignment.Center) {
                val side = min(maxWidth.value, maxHeight.value)
                val step = side / 2f / (rings.size + 0.6f)
                val colours = rings.map { it.second.color.copy(alpha = 0.35f) }
                Canvas(Modifier.size(side.dp)) {
                    rings.indices.forEach { i ->
                        drawCircle(colours[i], radius = step * (i + 1.3f) * density, style = Stroke(1.5f * density))
                    }
                }
                me?.let { Box(Modifier.size(56.dp)) { FamilyFace(it, 56.dp, "", Tint.CONTACT.color, false) } }
                // Where each face stands, from the middle.
                val faces = rings.flatMapIndexed { i, (_, tint, list) ->
                    val r = step * (i + 1.3f)
                    // As many faces as fit round the ring; the rest are counted on its chip.
                    val shown = list.take(((2 * PI * r) / 40.0).toInt().coerceAtLeast(1))
                    shown.mapIndexed { j, p ->
                        val a = -PI / 2 + 2 * PI * j / shown.size + i * 0.35
                        CircleFace(p, tint, (r * cos(a)).toFloat(), (r * sin(a)).toFloat())
                    }
                }
                faces.forEach { f ->
                    val on = f.p.id == picked
                    Box(
                        // Not clipped: the gender sits half under the face and would be cut off.
                        Modifier.offset(f.x.dp, f.y.dp).size(34.dp).clickable(quiet, indication = null) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPick(if (on) null else f.p.id)
                        },
                    ) { FamilyFace(f.p, 34.dp, "", f.tint.color.takeIf { on }, false) }
                }
                faces.firstOrNull { it.p.id == picked }?.let { f ->
                    val halfW = maxWidth.value / 2f
                    val halfH = maxHeight.value / 2f
                    val line = lineOf(f.p)
                    Row(
                        // Over the face, or under it where there's no room over; never off the side of the page.
                        Modifier.layout { measurable, constraints ->
                            val box = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                            layout(box.width, box.height) {
                                val w = box.width / density
                                val h = box.height / density
                                val reach = (halfW - w / 2f).coerceAtLeast(0f)
                                val over = f.y - 17f - 8f - h / 2f
                                val y = if (over - h / 2f < -halfH) f.y + 17f + 8f + h / 2f else over
                                box.place((f.x.coerceIn(-reach, reach) * density).roundToInt(), (y * density).roundToInt())
                            }
                        }.widthIn(max = 250.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, f.tint.color.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onOpen(f.p) }
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(f.p.shown, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // A long way of being related ("Grandmother's younger brother") is said whole, on two lines.
                            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = f.tint.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.padding(start = 10.dp).size(34.dp).clip(RoundedCornerShape(10.dp)).background(f.tint.soft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.NorthEast, "Open ${f.p.shown}", Modifier.size(18.dp), tint = f.tint.ink)
                        }
                    }
                }
            }
        }
    }
    listing?.let { i ->
        val (name, tint, list) = rings[i]
        KitSheet(name, tint, Icons.Rounded.Groups, { listing = null }, subtitle = if (list.size == 1) "1 person" else "${list.size} people") { closeSheet ->
            if (list.isEmpty()) Text("Nobody here yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
            list.forEach { p -> PersonRow(p, lineOf(p), tint) { closeSheet { onOpen(p) } } }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Someone on a ring: who, the ring's colour, and where they stand from the middle. */
private class CircleFace(val p: FamilyPerson, val tint: Tint, val x: Float, val y: Float)

// ---- the tree's check-up ----

private fun checkIcon(k: FamilyCheck.Kind): ImageVector = when (k) {
    FamilyCheck.Kind.PHOTO -> Icons.Rounded.AddAPhoto
    FamilyCheck.Kind.BIRTHDAY -> Icons.Rounded.Cake
    FamilyCheck.Kind.GENDER -> Icons.Rounded.Wc
    FamilyCheck.Kind.PHONE -> Icons.Rounded.Call
    FamilyCheck.Kind.UNKNOWN -> Icons.Rounded.PersonSearch
    FamilyCheck.Kind.ORDER -> Icons.Rounded.FormatListNumbered
    FamilyCheck.Kind.CONTACT_BIRTHDAY -> Icons.Rounded.EventBusy
    FamilyCheck.Kind.DUPLICATE -> Icons.Rounded.ContentCopy
}

private fun checkTint(k: FamilyCheck.Kind): Tint = when (k) {
    FamilyCheck.Kind.PHOTO, FamilyCheck.Kind.BIRTHDAY, FamilyCheck.Kind.GENDER, FamilyCheck.Kind.ORDER -> Tint.FAMILY
    FamilyCheck.Kind.PHONE, FamilyCheck.Kind.CONTACT_BIRTHDAY -> Tint.CONTACT
    FamilyCheck.Kind.UNKNOWN -> Tint.NEUTRAL
    FamilyCheck.Kind.DUPLICATE -> Tint.API
}

/** The check-up's gaps as worked out now: from the vault, the contacts and the rules. */
@Composable
internal fun rememberGaps(state: AppState, saved: List<FamilyPerson>): List<FamilyCheck.Gap> {
    val contacts by state.vault.contacts.collectAsState()
    val settings by state.settings.state.collectAsState()
    val prefs by state.vault.prefs.collectAsState()
    return remember(saved, contacts, settings.familyRules, prefs.trees) {
        // Nothing is asked about anyone hidden.
        val h = Family.hidden(saved, prefs.trees.filter { it.hidden && it.tree.isNotEmpty() }.map { it.tree }.toSet())
        val off = h.blank + h.gone
        FamilyCheck.gaps(saved, contacts, settings.familyRules.toSet()).mapNotNull { g ->
            val pairs = g.pairs.filter { it.first !in off && it.second !in off }
            FamilyCheck.Gap(g.kind, g.ids.filter { it !in off }, pairs).takeIf { it.size > 0 }
        }
    }
}

/**
 * Opened from the ✓: each row one kind of gap, with the faces it's about; Ignored and the rules at the foot. A row lists
 * its people ([listing]); one picked goes to the map with its question at the foot ([onPick]: an id, or "a|b" for a pair).
 */
@Composable
internal fun CheckupSheet(
    state: AppState, listing: FamilyCheck.Kind?, onList: (FamilyCheck.Kind?) -> Unit, listScroll: ScrollState,
    onDismiss: () -> Unit, onPick: (String) -> Unit,
) {
    val saved by state.vault.family.collectAsState()
    val people = remember(saved) { Family.withTwins(saved).associateBy { it.id } }
    val gaps = rememberGaps(state, saved)
    var ignored by remember { mutableStateOf(false) }
    listing?.let { k ->
        val gap = gaps.firstOrNull { it.kind == k }
        // Nobody left in it: back to the check-up.
        if (gap == null) { LaunchedEffect(k) { onList(null) }; return }
        GapListSheet(state, gap, people, listScroll, onDismiss = { onList(null) }, onPick = onPick)
        return
    }
    if (ignored) { IgnoredSheet(state) { ignored = false }; return }
    val n = FamilyCheck.count(gaps)
    KitSheet("Tree check-up", Tint.ENV, Icons.Rounded.FactCheck, onDismiss, subtitle = if (n == 0) "Nothing to fill in" else if (n == 1) "1 thing to fill in" else "$n things to fill in") { _ ->
        gaps.forEach { g ->
            val faces = g.ids.mapNotNull { people[it] }
            FactRow(checkIcon(g.kind), checkTint(g.kind), g.kind.title, faces.take(4).joinToString(", ") { it.shown } + if (faces.size > 4) " +${faces.size - 4}" else "", trailing = {
                Text("${g.size}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = checkTint(g.kind).ink)
            }) { onList(g.kind) }
        }
        val skipped = saved.sumOf { it.skip.size }
        FactRow(Icons.Rounded.VisibilityOff, Tint.NEUTRAL, "Ignored", if (skipped == 0) "Nothing said \"Not known\" yet" else "$skipped said \"Not known\" · rules") { ignored = true }
        Spacer(Modifier.height(8.dp))
    }
}

/** What they have now and what's missing of it, for the rows and the panel: ("21 Dec", "Year missing"). Null: nothing to add. */
private fun gapNow(k: FamilyCheck.Kind, p: FamilyPerson, contact: ContactItem?): Pair<String?, String>? = when (k) {
    FamilyCheck.Kind.BIRTHDAY -> FamilyCheck.birthdayGap(p.born)?.let { part -> p.born.show().ifBlank { null } to part }
    FamilyCheck.Kind.CONTACT_BIRTHDAY -> "Tree ${p.born.show()}" to "Contact ${contact?.birthday?.show().orEmpty()}"
    FamilyCheck.Kind.PHONE -> contact?.name to (if (contact == null) "No contact" else "No phone")
    else -> null
}

@Composable
private fun NowText(now: Pair<String?, String>, tint: Tint) {
    Column(Modifier.padding(start = 8.dp).widthIn(max = 150.dp), horizontalAlignment = Alignment.End) {
        now.first?.let { Text(it, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Text(now.second, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One gap's people as a list, each with what they have now beside the arrow; a tap shows them on the map. */
@Composable
private fun GapListSheet(state: AppState, gap: FamilyCheck.Gap, people: Map<String, FamilyPerson>, scroll: ScrollState, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val saved by state.vault.family.collectAsState()
    val contacts by state.vault.contacts.collectAsState()
    val joined = remember(saved) { Family.Joined(saved) }
    val k = gap.kind
    val tint = checkTint(k)
    val byContact = remember(contacts) { contacts.associateBy { it.id } }
    val arrow: @Composable () -> Unit = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    KitSheet(k.title, tint, checkIcon(k), onDismiss, subtitle = if (gap.size == 1) (if (k == FamilyCheck.Kind.DUPLICATE) "1 pair" else "1 person") else if (k == FamilyCheck.Kind.DUPLICATE) "${gap.size} pairs" else "${gap.size} people", scroll = scroll) { _ ->
        if (k == FamilyCheck.Kind.DUPLICATE) gap.pairs.forEach { (a, b) ->
            val x = people[a] ?: return@forEach
            val y = people[b] ?: return@forEach
            val years = listOf(x, y).map { it.born.show().ifBlank { "?" } }
            PersonRow(x, "and ${y.shown}" + (joined.relation(y.id)?.en?.let { " · $it" } ?: ""), tint, trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (years.any { it != "?" }) NowText(years[0] to years[1], tint)
                    arrow()
                }
            }) { onPick("$a|$b") }
        } else gap.ids.forEach { id ->
            val p = people[id] ?: return@forEach
            val now = gapNow(k, p, byContact[p.contactId])
            PersonRow(p, joined.relation(p.id)?.en.orEmpty(), tint, trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    now?.let { NowText(it, tint) }
                    arrow()
                }
            }) { onPick(id) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * One gap of one person (or a pair) while the map shows them: at the foot, so the map above still pans and zooms, until
 * Back takes the list back where it was. Only the missing part is asked. Once it's filled in, here or on their page,
 * the list comes back on its own.
 */
@Composable
internal fun CheckPanel(
    state: AppState, k: FamilyCheck.Kind, key: String, people: Map<String, FamilyPerson>, modifier: Modifier,
    onBack: () -> Unit, onOpenPerson: (String) -> Unit, onHeight: (Float) -> Unit,
) {
    val saved by state.vault.family.collectAsState()
    val contacts by state.vault.contacts.collectAsState()
    val gaps = rememberGaps(state, saved)
    val joined = remember(saved) { Family.Joined(saved) }
    val dup = k == FamilyCheck.Kind.DUPLICATE
    val gap = gaps.firstOrNull { it.kind == k }
    val still = gap != null && (if (dup) gap.pairs.any { "${it.first}|${it.second}" == key } else key in gap.ids)
    val p = people[key.substringBefore('|')]
    if (!still || p == null) { LaunchedEffect(key) { onBack() }; return }
    val other = if (dup) people[key.substringAfter('|')] else null
    val contact = contacts.firstOrNull { it.id == p.contactId }
    val tint = checkTint(k)
    // What's known already, or the contact's, ready to finish; for a contact that differs, the contact's.
    var day by remember(key) { mutableStateOf(run {
        val theirs = contact?.birthday?.takeIf { it.valid }?.let { dayOf(FamilyDate(it.year.coerceAtLeast(0), it.month, it.day)) }.orEmpty()
        if (k == FamilyCheck.Kind.CONTACT_BIRTHDAY) theirs.ifEmpty { dayOf(p.born) } else dayOf(p.born).ifEmpty { theirs }
    }) }
    var gender by remember(key) { mutableStateOf("") }
    var name by remember(key) { mutableStateOf("") }
    var linking by remember(key) { mutableStateOf(false) }
    fun change(work: (List<FamilyPerson>, () -> String, Long) -> List<FamilyPerson>): Boolean = state.changeFamily { newId, now -> work(saved, newId, now) }
    fun notKnown() { if (change { list, _, now -> FamilyCheck.skip(list, p.id, if (dup && other != null) "dup:${other.id}" else k.id, now) }) onBack() }
    fun update(q: FamilyPerson) { if (change { list, newId, now -> FamilyEdits.change(list, q, newId = newId, now = now) }) onBack() }
    com.arkhins.akashic.ui.PlatformBackHandler(true) { onBack() }
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier.widthIn(max = 640.dp).fillMaxWidth().onSizeChanged { onHeight(it.height.toFloat()) }
            .shadow(18.dp, shape, clip = false).clip(shape).background(MaterialTheme.colorScheme.background)
            // The map under it doesn't take its taps and drags.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 12.dp),
    ) {
        CompositionLocalProvider(com.arkhins.akashic.ui.components.LocalMotion provides null, com.arkhins.akashic.ui.components.LocalInSheet provides true) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ToolbarAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back to the list") { onBack() }
            Spacer(Modifier.width(12.dp))
            FamilyFace(p, 48.dp, Family.tag(p, ymd()), null, p.contactId.isNotBlank())
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(p.shown, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = if (p.kin) joined.relation(p.id)?.en.orEmpty() else tieLabel(p.tie)
                if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                gapNow(k, p, contact)?.let { (have, missing) ->
                    Text(listOfNotNull(have, missing).joinToString(" · "), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            ToolbarAction(Icons.Rounded.OpenInNew, "Open ${p.shown}") { onOpenPerson(p.id) }
        }
        Spacer(Modifier.height(10.dp))
        var save: (() -> Unit)? = null
        var ready = false
        when (k) {
            FamilyCheck.Kind.BIRTHDAY, FamilyCheck.Kind.CONTACT_BIRTHDAY -> {
                val parsed = parseFamilyDay(day)
                val digits = dayDigits(day)
                // A year already known stays when only the day and month are typed.
                val merged = parsed?.let { if (it.year <= 0 && p.born.year > 0) it.copy(year = p.born.year) else it }
                FormField(
                    Icons.Rounded.Event, tint, "Birthday", digits, { v -> day = slashed(v.filter { it.isDigit() }.take(8)) },
                    if (p.born.year > 0 && p.born.month !in 1..12) "DD-MM, born ${p.born.year}" else "DD-MM-YYYY or DD-MM",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, visualTransformation = DayDashes,
                    error = if (digits.length == 8 && parsed == null) "Not a real day" else null,
                    trailing = { DayPick(merged, tint, "birthday") { day = it } },
                )
                ready = merged != null && merged != p.born
                save = { merged?.let { update(p.copy(born = it, bornAbout = false)) } }
            }
            FamilyCheck.Kind.GENDER -> {
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("m" to "Male", "f" to "Female", "t" to "Trans").forEach { (g, label) -> Chip(label, tint, selected = gender == g) { gender = g } }
                }
                ready = gender.isNotEmpty()
                save = { update(p.copy(gender = gender)) }
            }
            FamilyCheck.Kind.UNKNOWN -> {
                androidx.compose.material3.OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().padding(vertical = 4.dp), label = { Text("Their name") }, singleLine = true)
                ready = name.isNotBlank()
                save = { update(p.copy(known = true, name = name.trim())) }
            }
            FamilyCheck.Kind.PHONE -> FactRow(Icons.Rounded.Contacts, Tint.CONTACT, contact?.name ?: "Link a contact", if (contact != null) "The contact has no phone" else "Their phone comes from it") { linking = true }
            // Kept open: back from their page, the panel is here again, or the list once it's filled in.
            FamilyCheck.Kind.PHOTO, FamilyCheck.Kind.ORDER ->
                FactRow(Icons.Rounded.Edit, tint, if (k == FamilyCheck.Kind.PHOTO) "Add a photo on their page" else "Set their place on their page") { state.push(Screen.FamilyEdit(p.id)) }
            FamilyCheck.Kind.DUPLICATE -> if (other != null) PersonRow(
                other, listOfNotNull(joined.relation(other.id)?.en, other.born.takeIf { it.known }?.show(), tieLabel(other.tie).takeIf { !other.kin }).joinToString(" · "), tint,
                trailing = { Icon(Icons.Rounded.OpenInNew, "Open ${other.shown}", tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            ) { onOpenPerson(other.id) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when { dup -> "Not the same"; k == FamilyCheck.Kind.CONTACT_BIRTHDAY -> "Keep the tree's"; else -> "Not known" },
                color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(com.arkhins.akashic.ui.components.cardColor()).clickable { notKnown() }.padding(14.dp),
            )
            save?.let { s -> MainButton("Save", Modifier.weight(1f), enabled = ready) { s() } }
        }
        }
    }
    if (linking) ContactPicker(contacts, p.name, make = { n, number ->
        val words = n.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val phone = number.trim().takeIf { it.isNotEmpty() }?.let { Phones.normalize(it, state.settings.state.value.contactCountry) }
        state.vault.saveContact(ContactItem(first = if (words.size > 1) words.dropLast(1).joinToString(" ") else words.firstOrNull().orEmpty(), last = if (words.size > 1) words.last() else "",
            phones = listOfNotNull(phone?.let { com.arkhins.akashic.vault.Labeled(it, "Mobile") })))
    }, onDismiss = { linking = false }, onUnlink = null) { c ->
        linking = false
        update(p.copy(contactId = c.id))
    }
}

/** Everything said "Not known", by check, each with ↺ to ask it again; above them, the rules. */
@Composable
private fun IgnoredSheet(state: AppState, onDismiss: () -> Unit) {
    val saved by state.vault.family.collectAsState()
    val settings by state.settings.state.collectAsState()
    val groups = remember(saved) { FamilyCheck.ignored(saved) }
    KitSheet("Ignored", Tint.NEUTRAL, Icons.Rounded.VisibilityOff, onDismiss) { _ ->
        PanelLabel("Rules")
        FamilyCheck.RULES.forEach { r ->
            val on = r.id in settings.familyRules
            FactRow(checkIcon(r.kind), if (on) Tint.ENV else Tint.NEUTRAL, r.title, trailing = {
                androidx.compose.material3.Switch(on, { v -> state.settings.update { s -> s.copy(familyRules = if (v) s.familyRules + r.id else s.familyRules - r.id) } })
            })
        }
        groups.forEach { (kind, list) ->
            PanelLabel(kind.title)
            list.forEach { (p, key) ->
                val other = key.substringAfter(':', "").takeIf { it.isNotEmpty() }?.let { o -> saved.firstOrNull { it.id == o }?.shown }
                PersonRow(p, other?.let { "Not the same as $it" } ?: "Not known", Tint.NEUTRAL, trailing = {
                    ToolbarAction(Icons.Rounded.Replay, "Ask again") {
                        state.changeFamily { _, now -> FamilyCheck.unskip(saved, p.id, key, now) }
                    }
                }) {}
            }
        }
        if (groups.isEmpty()) Text("Nothing said \"Not known\" yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
        Spacer(Modifier.height(12.dp))
    }
}

/** Everything kept off the map: trees, lines and people, each to tick and show again. */
@Composable
private fun HiddenSheet(state: AppState, onDismiss: () -> Unit) {
    val saved by state.vault.family.collectAsState()
    val prefs by state.vault.prefs.collectAsState()
    val settings by state.settings.state.collectAsState()
    val people = remember(saved) { Family.withTwins(saved) }
    val byId = remember(people) { people.associateBy { it.id } }
    val joined = remember(saved) { Family.Joined(saved) }
    val trees = remember(prefs.trees, saved) { prefs.trees.filter { it.hidden && it.tree.isNotEmpty() && saved.any { p -> p.tree == it.tree } } }
    // One row for each person, under the id they first are.
    val marked = remember(saved) {
        saved.filter { it.hide.isNotEmpty() }.map { p -> (p.sameAs.takeIf { it.isNotEmpty() && it in byId } ?: p.id) to p.hide }.distinctBy { it.first }
    }
    val inLine = remember(saved, marked) {
        marked.filter { it.second == Family.HIDE_LINE }.associate { (id, _) -> id to Family.hidden(saved.map { q -> if (q.hide.isNotEmpty() && q.id != id && q.sameAs != id) q.copy(hide = "") else q }).gone.size }
    }
    var picked by remember { mutableStateOf(setOf<String>()) }
    fun treeTitle(t: String): String = prefs.trees.firstOrNull { it.tree == t }?.name?.takeIf { it.isNotBlank() }
        ?: (byId[t]?.let { root -> (joined.relation(root.id)?.let { r -> if (settings.familyWords == "ta") r.ta else r.en }?.takeIf { it.isNotBlank() } ?: root.shown) + "'s family" } ?: "Another family")
    val all = trees.map { "tree:${it.tree}" } + marked.map { it.first }
    KitSheet("Hidden", Tint.NEUTRAL, Icons.Rounded.VisibilityOff, onDismiss, subtitle = if (all.isEmpty()) "Nothing hidden" else "${all.size} kept off the map") { close ->
        if (all.isEmpty()) { Spacer(Modifier.height(8.dp)); return@KitSheet }
        @Composable fun Tick(key: String) = androidx.compose.material3.Checkbox(key in picked, { v -> picked = if (v) picked + key else picked - key })
        FactRow(Icons.Rounded.DoneAll, Tint.FAMILY, if (picked.size == all.size) "Untick all" else "Tick all") { picked = if (picked.size == all.size) emptySet() else all.toSet() }
        if (trees.isNotEmpty()) {
            PanelLabel("Trees")
            trees.forEach { t ->
                val key = "tree:${t.tree}"
                val n = saved.count { it.tree == t.tree }
                FactRow(Icons.Rounded.AccountTree, Tint.NEUTRAL, treeTitle(t.tree), if (n == 1) "1 person" else "$n people", trailing = { Tick(key) }) { picked = if (key in picked) picked - key else picked + key }
            }
        }
        val lines = marked.filter { it.second == Family.HIDE_LINE }
        if (lines.isNotEmpty()) {
            PanelLabel("Lines")
            lines.forEach { (id, _) ->
                val p = byId[id] ?: return@forEach
                val n = inLine[id] ?: 1
                PersonRow(p, listOfNotNull(joined.relation(id)?.en?.takeIf { it.isNotBlank() }, if (n == 1) "Just them" else "$n people").joinToString(" · "), Tint.NEUTRAL, trailing = { Tick(id) }) { picked = if (id in picked) picked - id else picked + id }
            }
        }
        val ones = marked.filter { it.second == Family.HIDE_ONE }
        if (ones.isNotEmpty()) {
            PanelLabel("People")
            ones.forEach { (id, _) ->
                val p = byId[id] ?: return@forEach
                PersonRow(p, joined.relation(id)?.en.orEmpty(), Tint.NEUTRAL, trailing = { Tick(id) }) { picked = if (id in picked) picked - id else picked + id }
            }
        }
        Spacer(Modifier.height(10.dp))
        MainButton(if (picked.isEmpty()) "Show again" else "Show ${picked.size} again", Modifier.fillMaxWidth(), enabled = picked.isNotEmpty()) {
            val treesBack = picked.filter { it.startsWith("tree:") }.map { it.removePrefix("tree:") }.toSet()
            val peopleBack = picked.filter { !it.startsWith("tree:") }
            if (treesBack.isNotEmpty()) state.vault.savePrefs(prefs.copy(trees = prefs.trees.map { if (it.tree in treesBack) it.copy(hidden = false) else it }.filter { !it.plain }))
            val everything = picked.size == all.size
            if (peopleBack.isEmpty() || state.changeFamily { _, now -> FamilyEdits.unhide(saved, peopleBack, now) }) { picked = emptySet(); if (everything) close {} }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** The ⋯ menu: the views and the switches that aren't used every time. */
@Composable
internal fun TreeMoreSheet(
    state: AppState, onDismiss: () -> Unit, onCircles: () -> Unit, onShare: () -> Unit,
    /** With more than one tree: packs them to the screen's shape. */
    onTidy: (() -> Unit)? = null,
) {
    val settings by state.settings.state.collectAsState()
    val saved by state.vault.family.collectAsState()
    val prefs by state.vault.prefs.collectAsState()
    var hiddenOpen by remember { mutableStateOf(false) }
    if (hiddenOpen) { HiddenSheet(state) { hiddenOpen = false }; return }
    val nHidden = saved.count { it.hide.isNotEmpty() && it.sameAs.isEmpty() } + saved.count { it.hide.isNotEmpty() && it.sameAs.isNotEmpty() && saved.none { o -> o.id == it.sameAs && o.hide.isNotEmpty() } } +
        prefs.trees.count { it.hidden && it.tree.isNotEmpty() && saved.any { p -> p.tree == it.tree } }
    KitSheet("Yggdrasil", Tint.FAMILY, Icons.Rounded.AccountTree, onDismiss) { close ->
        FactRow(Icons.Rounded.TripOrigin, Tint.RECOVERY, "Circles", "You in the middle; family, friends and work around") { close { onCircles() } }
        FactRow(Icons.Rounded.IosShare, Tint.FAMILY, "Save, share or bring in", "Web page, GEDCOM, GEDZIP, family file, spreadsheet") { close { onShare() } }
        if (onTidy != null) FactRow(Icons.Rounded.Dashboard, Tint.FAMILY, "Tidy the trees", "Packs them to the shape of this screen") { close { onTidy() } }
        FactRow(Icons.Rounded.Translate, Tint.FAMILY, "Relation words", when (settings.familyWords) { "ta" -> "Tamil"; "both" -> "Both"; else -> "English" }, trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("en" to "EN", "ta" to "TA", "both" to "Both").forEach { (k, l) -> Chip(l, Tint.FAMILY, selected = settings.familyWords == k) { state.settings.update { it.copy(familyWords = k) } } }
            }
        })
        FactRow(Icons.Rounded.VisibilityOff, Tint.NEUTRAL, "Hidden", if (nHidden == 0) "Nothing hidden" else "$nHidden hidden · pick to show again") { hiddenOpen = true }
        FactRow(Icons.Rounded.Map, Tint.FAMILY, "Minimap", "In the corner when the tree is bigger than the screen", trailing = {
            androidx.compose.material3.Switch(settings.familyMinimap, { v -> state.settings.update { it.copy(familyMinimap = v) } })
        })
        Spacer(Modifier.height(12.dp))
    }
}
