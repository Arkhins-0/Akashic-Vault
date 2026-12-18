package com.arkhins.akashic.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.platform.localNow
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.*
import com.arkhins.akashic.vault.Attachment
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.Labeled
import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyHtml
import com.arkhins.akashic.vault.Gedcom
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyMap
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.FamilyPhoto
import com.arkhins.akashic.vault.FamilySide
import com.arkhins.akashic.vault.Marriage
import com.arkhins.akashic.vault.FamilySpot
import com.arkhins.akashic.vault.PhotoSquare
import com.arkhins.akashic.vault.Phones
import com.arkhins.akashic.vault.Relation
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// ---- shared bits ----

internal fun ymd(): IntArray = localNow().let { intArrayOf(it[0], it[1], it[2]) }

private val MALE = Color(0xFF2563EB)
private val FEMALE = Color(0xFFDB2777)
private val TRANS = Color(0xFF8B5CF6)
private val UNSURE = Color(0xFF64748B)
/** The gender colours, lighter, for marks on the dark corner tag. */
private fun genderOnDark(g: String) = when (g) { "m" -> Color(0xFF60A5FA); "f" -> Color(0xFFF472B6); "t" -> Color(0xFFC084FC); else -> Color.White }

private fun genderColour(g: String) = when (g) { "m" -> MALE; "f" -> FEMALE; "t" -> TRANS; else -> UNSURE }

/** The map's square of a photo when none was picked: the middle across, a little above the middle down (faces sit high). */
internal fun autoSquare(w: Int, h: Int): PhotoSquare = when {
    w > h -> PhotoSquare(left = (w - h) / 2f / w, top = 0f, side = 1f)
    h > w -> PhotoSquare(left = 0f, top = (h - w) * 0.25f / h, side = 1f)
    else -> PhotoSquare()
}

internal const val FAMILY_PX = 1280

/** Family photos kept larger before [FAMILY_PX]: made smaller once, so the vault stays light. */
internal fun shrinkFamilyPhotos(vault: Vault) {
    fun tooBig(ph: FamilyPhoto) = ph.image.data.length > 300_000 &&
        runCatching { Images.decode(Vault.unb64(ph.image.data))?.let { maxOf(it.width, it.height) > FAMILY_PX } ?: false }.getOrDefault(false)
    val big = vault.family.value.filter { p -> p.photos.any(::tooBig) }
    if (big.isEmpty()) return
    vault.saveFamily(big.map { p ->
        p.copy(photos = p.photos.map { ph -> if (!tooBig(ph)) ph else familyPhoto(Vault.unb64(ph.image.data))?.let { s -> ph.copy(image = s.image) } ?: ph })
    })
}

/** A picked picture as a family photo: kept whole, up to [FAMILY_PX] on its long side, small enough for the vault. */
internal fun familyPhoto(bytes: ByteArray): FamilyPhoto? {
    val p = Images.pixels(bytes, FAMILY_PX) ?: return null
    val jpg = Images.jpeg(p, 82) ?: return null
    return FamilyPhoto(id = "ph${nowMillis()}-${p.width}x${p.height}", image = Attachment("photo.jpg", "image/jpeg", Vault.b64(jpg), nowMillis()))
}

@Composable
private fun rememberPicture(photo: FamilyPhoto?): ImageBitmap? =
    remember(photo?.id, photo?.image?.addedAt) { photo?.let { runCatching { Images.decode(Vault.unb64(it.image.data)) }.getOrNull() } }

/** The square of a person's map photo, cut once. */
@Composable
private fun rememberFace(p: FamilyPerson): BitmapPainter? {
    val ph = p.mapPhoto
    val bmp = rememberPicture(ph)
    return remember(bmp, ph?.square) {
        if (bmp == null) null else {
            val sq = ph?.square ?: autoSquare(bmp.width, bmp.height)
            val short = min(bmp.width, bmp.height)
            val side = (sq.side * short).toInt().coerceIn(1, short)
            val left = (sq.left * bmp.width).toInt().coerceIn(0, bmp.width - side)
            val top = (sq.top * bmp.height).toInt().coerceIn(0, bmp.height - side)
            BitmapPainter(bmp, IntOffset(left, top), IntSize(side, side))
        }
    }
}

/** "3rd son", "1st daughter", for the tag over a photo. */
private fun orderTag(p: FamilyPerson): String? =
    if (p.birthOrder > 0 && p.parents.isNotEmpty()) Family.ordinal(p.birthOrder) + " " + when (p.gender) { "m" -> "son"; "f" -> "daughter"; else -> "child" } else null

/** The small tags on the map: white by day, near black by night, so they read over a photo and over the sky. */
internal class TagLook(val fill: Color, val edge: Color, val ink: Color, val dark: Boolean)

@Composable
internal fun tagLook(): TagLook {
    val dark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    return if (dark) TagLook(Color(0xFF1A1D26), Color.White.copy(alpha = 0.16f), Color.White, true)
    else TagLook(Color.White, Color(0xFF0F172A).copy(alpha = 0.12f), Color(0xFF111827), false)
}

/**
 * A person's picture on the map: their photo's square, a blue, pink or violet person when there's none, a dashed
 * "?" for someone not known yet. The age and gender sit on its lower edge, a call badge when they're a contact.
 */
@Composable
internal fun FamilyFace(p: FamilyPerson, size: Dp, tag: String, ring: Color?, linked: Boolean) {
    val face = rememberFace(p)
    val cs = MaterialTheme.colorScheme
    val look = tagLook()
    val round = 0.3f
    val shape = RoundedCornerShape(size * round)
    val g = genderColour(p.gender)
    // The line round it: heavy with a glow for the one picked out, thin in their colour round a photo.
    val thin = if (face != null && p.gender.isNotEmpty()) g.copy(alpha = 0.7f) else null
    Box(
        Modifier.size(size).drawBehind {
            val gap = 3.dp.toPx()
            fun around(colour: Color, out: Float, width: Float) = drawRoundRect(
                colour, Offset(-out, -out), Size(this.size.width + out * 2, this.size.height + out * 2),
                CornerRadius(this.size.width * round + out), style = Stroke(width),
            )
            if (ring != null) {
                around(ring.copy(alpha = 0.22f), gap + 3.dp.toPx(), 5.dp.toPx())
                around(ring, gap, 3.dp.toPx())
            } else if (thin != null) around(thin, gap, 1.5.dp.toPx())
        },
    ) {
        when {
            face != null -> Image(face, p.shown, Modifier.fillMaxSize().clip(shape), contentScale = ContentScale.Crop)
            !p.known -> {
                val dash = cs.onSurfaceVariant.copy(alpha = 0.55f)
                Box(
                    Modifier.fillMaxSize().clip(shape).background(cs.onSurfaceVariant.copy(alpha = 0.08f)).drawBehind {
                        val inset = 1.dp.toPx()
                        drawRoundRect(dash, Offset(inset, inset), Size(this.size.width - inset * 2, this.size.height - inset * 2), CornerRadius(this.size.width * round - inset),
                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
                    },
                    contentAlignment = Alignment.Center,
                ) { Text("?", fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurfaceVariant.copy(alpha = 0.75f)) }
            }
            else -> Box(Modifier.fillMaxSize().clip(shape).background(Brush.linearGradient(listOf(g.copy(alpha = 0.7f), g))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Person, null, Modifier.size(size * 0.58f), tint = Color.White)
            }
        }
        val age = tag.removeSuffix(Family.genderLetter(p.gender))
        val sex = when (p.gender) { "m" -> Icons.Rounded.Male; "f" -> Icons.Rounded.Female; "t" -> Icons.Rounded.Transgender; else -> null }
        if (age.isNotEmpty() || sex != null) {
            val big = size > 64.dp
            Row(
                Modifier.align(Alignment.BottomCenter).offset(y = 8.dp).clip(CircleShape).background(look.fill).border(1.dp, look.edge, CircleShape)
                    .padding(start = if (age.isNotEmpty()) 6.dp else 3.dp, end = if (sex != null) 3.dp else 6.dp, top = 1.5.dp, bottom = 1.5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (age.isNotEmpty()) Text(age, color = look.ink, fontSize = (if (big) 12 else 10).sp, lineHeight = (if (big) 15 else 13).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                if (sex != null) Icon(sex, null, Modifier.size(if (big) 15.dp else 13.dp), tint = if (look.dark) genderOnDark(p.gender) else g)
            }
        }
    }
}

/** What the tree calls each person, worked out once for everyone. */
internal class TreeWords(val index: Family.Index, val rels: Map<String, Relation?>, val words: String, val eyes: String? = null) {
    fun of(p: FamilyPerson): String {
        val r = rels[p.id]
        if (eyes != null && p.id == eyes) return "Seen from here"
        // From someone else's eyes, the words written by hand for your own view don't apply.
        val en = if (eyes != null) r?.en.orEmpty() else Family.words(p, r, tamil = false)
        val ta = if (eyes != null) r?.ta.orEmpty() else Family.words(p, r, tamil = true)
        return when (words) { "ta" -> ta.ifBlank { en }; "both" -> if (ta.isNotBlank() && ta != en) "$ta · $en" else en; else -> en }
    }
}

@Composable
private fun rememberTreeWords(state: AppState, people: List<FamilyPerson>, eyes: String? = null): TreeWords {
    val settings by state.settings.state.collectAsState()
    val index = remember(people) { Family.Index(people) }
    val rels = remember(index) { people.associate { it.id to Family.relation(index, it.id) } }
    return remember(index, rels, settings.familyWords, eyes) { TreeWords(index, rels, settings.familyWords, eyes) }
}

// ---- the map's drawing: lines under, people over ----

/**
 * The whole tree at its own size, in dp. [dim] fades people out of a chosen side; [focus] rings one person in
 * amber; your own line is drawn in green.
 */
@Composable
private fun FamilyPlan(
    map: FamilyMap, words: TreeWords, line: Set<String>, focus: String?, dim: (String) -> Float,
    onBond: ((String, String) -> Unit)? = null, onTap: (FamilyPerson) -> Unit,
) {
    val today = remember { ymd() }
    val green = Tint.CONTACT.color
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val me = words.index.people.firstOrNull { it.me }?.id
    Box(Modifier.requiredSize(map.width.dp, map.height.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val d = density
            val cell = FamilyLayout.CELL
            val photo = FamilyLayout.PHOTO
            val pen = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            // One path for each colour and fade, drawn once: lines that share a stretch don't double up darker.
            val paths = mutableMapOf<Pair<Boolean, Float>, Path>()
            val joins = mutableListOf<Triple<Offset, Boolean, Float>>()
            // The faint lines from a parent to a child who lives with the other one.
            val aways = mutableMapOf<Float, Path>()
            fun path(mine: Boolean, fade: Float) = paths.getOrPut(mine to fade) { Path() }
            /** From (x1, y1) down to [lane], along it and down to (x2, y2), with the corners rounded. */
            fun down(to: Path, x1: Float, y1: Float, lane: Float, x2: Float, y2: Float) {
                to.moveTo(x1 * d, y1 * d)
                val across = abs(x2 - x1)
                if (across >= 0.5f) {
                    val r = minOf(12f, across / 2, lane - y1, y2 - lane).coerceAtLeast(0f)
                    val way = if (x2 > x1) 1f else -1f
                    to.lineTo(x1 * d, (lane - r) * d)
                    to.quadraticTo(x1 * d, lane * d, (x1 + way * r) * d, lane * d)
                    to.lineTo((x2 - way * r) * d, lane * d)
                    to.quadraticTo(x2 * d, lane * d, x2 * d, (lane + r) * d)
                }
                to.lineTo(x2 * d, y2 * d)
            }
            for ((a, b) in map.couples) {
                val sa = map.spots[a] ?: continue
                val sb = map.spots[b] ?: continue
                val to = path(a in line && b in line, min(dim(a), dim(b)))
                if (abs(sb.x - sa.x) <= FamilyLayout.STEP + 1) {
                    val y = (sa.y + photo / 2) * d
                    to.moveTo((sa.x + cell / 2 + photo / 2 + 6) * d, y)
                    to.lineTo((sb.x + cell / 2 - photo / 2 - 6) * d, y)
                } else {
                    // Not side by side: over the heads of the people between.
                    val top = sa.y - FamilyLayout.TAG - 8
                    val xa = sa.x + cell / 2 + photo / 2 - 4
                    val xb = sb.x + cell / 2 - photo / 2 + 4
                    val r = 10f
                    to.moveTo(xa * d, (sa.y - 5) * d)
                    to.lineTo(xa * d, (top + r) * d)
                    to.quadraticTo(xa * d, top * d, (xa + r) * d, top * d)
                    to.lineTo((xb - r) * d, top * d)
                    to.quadraticTo(xb * d, top * d, xb * d, (top + r) * d)
                    to.lineTo(xb * d, (sb.y - 5) * d)
                }
            }
            for (bus in map.buses) {
                val ps = bus.parents.mapNotNull { id -> map.spots[id]?.let { id to it } }
                val kids = bus.kids.mapNotNull { id -> map.spots[id]?.let { id to it } }
                if (ps.isEmpty() || kids.isEmpty()) continue
                val parentsMine = ps.any { it.first in line }
                val fade = (ps.map { dim(it.first) } + kids.map { dim(it.first) }).max()
                val couple = ps.size == 2 && ps[0].second.row == ps[1].second.row && abs(ps[0].second.x - ps[1].second.x) <= FamilyLayout.STEP + 1
                // A couple's children hang from the middle of their line; one parent's from under their name.
                val trunks = if (couple) listOf(ps.map { it.second.x + cell / 2 }.average().toFloat() to ps[0].second.y + photo / 2)
                else ps.map { (_, s) -> (s.x + cell / 2) to (s.y + photo + 52) }
                for ((tx, ty) in trunks) for ((id, s) in kids) {
                    down(path(false, fade), tx, ty, bus.laneY, s.x + cell / 2, s.y - 5)
                    if (parentsMine && id in line) down(path(true, fade), tx, ty, bus.laneY, s.x + cell / 2, s.y - 5)
                }
                if (couple) joins += Triple(Offset(trunks[0].first * d, trunks[0].second * d), parentsMine && kids.any { it.first in line }, fade)
                for ((kid, parent) in bus.away) {
                    val k = map.spots[kid] ?: continue
                    val a = map.spots[parent] ?: continue
                    down(aways.getOrPut(min(dim(kid), dim(parent))) { Path() }, a.x + cell / 2, a.y + photo + 52, bus.laneY, k.x + cell / 2, k.y - 5)
                }
            }
            val dashes = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
            aways.forEach { (fade, p) -> drawPath(p, grey.copy(alpha = 0.3f * fade), style = dashes) }
            fun ink(mine: Boolean, fade: Float) = if (mine) green.copy(alpha = fade) else grey.copy(alpha = 0.4f * fade)
            paths.entries.sortedBy { it.key.first }.forEach { (k, p) -> drawPath(p, ink(k.first, k.second), style = pen) }
            joins.sortedBy { it.second }.forEach { (at, mine, fade) -> drawCircle(if (mine) green.copy(alpha = fade) else grey.copy(alpha = 0.75f * fade), 3.5.dp.toPx(), at) }
        }
        // A marriage that ended, or two living apart: a small mark on their line, which opens what's said about it.
        for ((a, b) in map.couples) {
            val m = words.index.marriage(a, b)
            if (!m.apart) continue
            val sa = map.spots[a] ?: continue
            val sb = map.spots[b] ?: continue
            val near = abs(sb.x - sa.x) <= FamilyLayout.STEP + 1
            val cx = (sa.x + sb.x) / 2 + FamilyLayout.CELL / 2
            val cy = if (near) sa.y + FamilyLayout.PHOTO / 2 else sa.y - FamilyLayout.TAG - 8
            val fade = min(dim(a), dim(b))
            BondBadge(m, Modifier.offset((cx - 11).dp, (cy - 11).dp).graphicsLayer { alpha = fade }, onBond?.let { open -> { open(a, b) } })
        }
        map.spots.forEach { (id, s) ->
            val p = words.index.byId[id] ?: return@forEach
            val above = orderTag(p)?.takeIf { p.parents.any { it in map.spots } } ?: Family.marriageTag(words.index, p) ?: orderTag(p)
            PersonNode(p, s, words.of(p), Family.tag(p, today), above, ring = when (id) { focus -> Color(0xFFF59E0B); me -> green; else -> null }, mine = id in line, fade = dim(id)) { onTap(p) }
        }
    }
}

@Composable
private fun PersonNode(p: FamilyPerson, s: FamilySpot, relation: String, tag: String, above: String?, ring: Color?, mine: Boolean, fade: Float, onTap: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val look = tagLook()
    Box(Modifier.offset(s.x.dp, s.y.dp).width(FamilyLayout.CELL.dp).graphicsLayer { alpha = fade }) {
        Column(
            Modifier.fillMaxWidth().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTap() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FamilyFace(p, FamilyLayout.PHOTO.dp, tag, ring, p.contactId.isNotBlank())
            Text(
                p.shown, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (p.known) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 13.dp, start = 2.dp, end = 2.dp),
            )
            if (relation.isNotBlank()) Text(
                // Long words ("Uncle's ex-wife") are set a little smaller, so they still fit under the photo.
                relation, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).let { if (relation.length > 13) it.copy(fontSize = 9.5.sp, letterSpacing = 0.sp) else it },
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (mine) Tint.CONTACT.ink else Tint.FAMILY.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
        // "2nd son", "1st wife": over the photo, where their line comes down.
        if (above != null) Text(
            above, color = if (mine) Tint.CONTACT.ink else Tint.FAMILY.ink, fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.TopCenter).wrapContentWidth(unbounded = true).offset(y = (-FamilyLayout.TAG).dp).clip(CircleShape).background(look.fill).border(1.dp, look.edge, CircleShape)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/** Makes a change to the tree, and says why when it can't be made. Either all of it happens or none. */
internal fun AppState.changeFamily(work: (newId: () -> String, now: Long) -> List<FamilyPerson>): Boolean = try {
    vault.setFamily(work({ vault.newFamilyId() }, nowMillis()))
    true
} catch (e: FamilyEdits.Refused) {
    say(appScope, e.why)
    false
} catch (e: Exception) {
    say(appScope, "That didn't go through, and nothing was changed: " + (e.message ?: e::class.simpleName ?: "no reason given"))
    false
}

/** Asks before someone leaves the tree, in the words for what will really happen. */
@Composable
private fun TakeOut(state: AppState, p: FamilyPerson, people: List<FamilyPerson>, onCancel: () -> Unit, onDone: () -> Unit) {
    val what = remember(people, p.id) { FamilyEdits.removal(people, p.id) }
    if (what is FamilyEdits.Removal.Holds) {
        LaunchedEffect(p.id) {
            state.say(state.appScope, "${what.children} people are brothers and sisters through this \"?\". Fill it in, or take them out first.")
            onCancel()
        }
        return
    }
    val clears = what is FamilyEdits.Removal.BecomesUnknown
    ConfirmDelete(
        if (clears) "Clear ${p.shown}?" else "Take ${p.shown} out?", confirm = if (clears) "Clear" else "Take out",
        body = when {
            clears -> "They have children, so their place stays as a \"?\" and the children stay together. Their name, photos and notes go."
            what is FamilyEdits.Removal.Goes && what.closes -> "The ones born after them move up a place."
            else -> "They're removed from the tree."
        },
        onCancel = onCancel,
    ) {
        if (state.changeFamily { newId, now -> FamilyEdits.remove(people, p.id, newId, now) }) {
            state.sayUndo(if (clears) "${p.shown} cleared" else "${p.shown} taken out") { state.vault.setFamily(people); "Back as they were" }
            onDone()
        } else onCancel()
    }
}

// ---- pan and zoom ----

private data class TreeCam(val x: Float, val y: Float, val k: Float)

/** Holds where the map is looked at from, and glides it. */
private class Viewport(val scope: kotlinx.coroutines.CoroutineScope) {
    var cam by mutableStateOf(TreeCam(0f, 0f, 1f))
    fun clampK(k: Float) = k.coerceIn(0.3f, 2.4f)
    fun glide(to: TreeCam) {
        val from = cam
        scope.launch {
            animate(0f, 1f, animationSpec = tween(320, easing = FastOutSlowInEasing)) { v, _ ->
                cam = TreeCam(from.x + (to.x - from.x) * v, from.y + (to.y - from.y) * v, from.k + (to.k - from.k) * v)
            }
        }
    }
    fun zoomBy(f: Float, cx: Float, cy: Float) {
        val nk = clampK(cam.k * f)
        glide(TreeCam(cx - (cx - cam.x) * (nk / cam.k), cy - (cy - cam.y) * (nk / cam.k), nk))
    }
}

/** A box the map can be pinched, dragged and double-tapped in; taps still reach the people on it. */
@Composable
private fun PanZoom(view: Viewport, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.clipToBounds()
            .pointerInput(view) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var moving = false
                    var travel = Offset.Zero
                    var stretch = 1f
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (!moving) {
                            travel += pan
                            stretch *= zoom
                            val fingers = event.changes.count { it.pressed }
                            if (fingers > 1 || travel.getDistance() > viewConfiguration.touchSlop || abs(1f - stretch) > 0.02f) moving = true
                        }
                        if (moving) {
                            if (zoom != 1f || pan != Offset.Zero) {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val now = view.cam
                                val nk = view.clampK(now.k * zoom)
                                val f = nk / now.k
                                if (centroid != Offset.Unspecified) view.cam = TreeCam(centroid.x - (centroid.x - now.x) * f + pan.x, centroid.y - (centroid.y - now.y) * f + pan.y, nk)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(view) { detectTapGestures(onDoubleTap = { p -> view.zoomBy(1.6f, p.x, p.y) }) },
    ) {
        Box(
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                .graphicsLayer { translationX = view.cam.x; translationY = view.cam.y; scaleX = view.cam.k; scaleY = view.cam.k; transformOrigin = TransformOrigin(0f, 0f) },
        ) { content() }
    }
}

@Composable
internal fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(cardColor()).clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface) }
}

// ---- the map page ----

@Composable
fun YggdrasilScreen(state: AppState, focus: String, find: Boolean = false) {
    val people by state.vault.family.collectAsState()
    // Put right whatever an older version, or two devices at once, left out of order. A few goes at most.
    var mended by remember { mutableStateOf(0) }
    LaunchedEffect(people) {
        if (people.isEmpty() || mended >= 3) return@LaunchedEffect
        runCatching {
            val tidy = FamilyEdits.tidy(people, null, { state.vault.newFamilyId() }, nowMillis())
            if (tidy != people) { mended++; state.vault.setFamily(tidy) }
        }
    }
    if (people.isEmpty()) { YggdrasilEmpty(state); return }
    // Whose eyes the tree is seen through: yours, or someone picked. Only the view changes, never what's saved.
    var asId by remember { mutableStateOf<String?>(null) }
    val eyes = people.firstOrNull { it.id == asId && !it.me }
    val seen = remember(people, eyes?.id) { if (eyes == null) people else people.map { it.copy(me = it.id == eyes.id) } }
    val words = rememberTreeWords(state, seen, eyes?.id)
    val map = remember(seen) { FamilyLayout.laySafe(seen) }
    val line = remember(words.index) { Family.myLine(words.index) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val view = remember { Viewport(scope) }
    var side by remember { mutableStateOf<FamilySide?>(null) }
    var open by remember { mutableStateOf(focus.takeIf { id -> people.any { it.id == id } }) }
    var adding by remember { mutableStateOf<String?>(null) }
    var finding by remember { mutableStateOf(find) }
    var sharing by remember { mutableStateOf(false) }
    val me = eyes ?: people.firstOrNull { it.me }
    val barH = LocalBar.current?.shownHeight ?: 0f
    val found = remember { FindState() }
    // People picked out by the search, shown bright on the map while the rest fade.
    var marked by remember { mutableStateOf<Set<String>?>(null) }
    var bond by remember { mutableStateOf<Pair<String, String>?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = density.density
        val vw = with(density) { maxWidth.toPx() }
        val vh = with(density) { maxHeight.toPx() }
        val top = with(density) { (WindowInsets.statusBars.getTop(this) + 132.dp.roundToPx()).toFloat() }
        fun centreOn(id: String?, k: Float = 1f): TreeCam {
            val s = id?.let { map.spots[it] } ?: return TreeCam((vw - map.width * k * d) / 2, top, k)
            return TreeCam(vw / 2 - (s.x + FamilyLayout.CELL / 2) * k * d, top + (vh - top) * 0.38f - (s.y + FamilyLayout.PHOTO / 2) * k * d, k)
        }
        val foot = barH + with(density) { 92.dp.toPx() }
        /** The whole tree in view, when it fits at a size that still reads. */
        fun whole(): TreeCam? {
            val k = min(1f, min((vw - 20 * d) / (map.width * d), (vh - top - foot) / (map.height * d)))
            if (k < 0.62f) return null
            return TreeCam((vw - map.width * k * d) / 2, top + ((vh - top - foot) - map.height * k * d).coerceAtLeast(0f) * 0.3f, k)
        }
        var seen by remember { mutableStateOf<FamilyMap?>(null) }
        LaunchedEffect(vw, vh, map) {
            val was = seen
            seen = map
            if (was == null) view.cam = (if (open == null) whole() else null) ?: centreOn(open ?: me?.id)
            else if (was !== map) {
                // The tree changed: keep all of it in view while it fits, else hold the picked person where they were.
                val fit = whole()
                val id = open ?: me?.id
                val a = id?.let { was.spots[it] }
                val b = id?.let { map.spots[it] }
                if (fit != null && view.cam.k <= 1.05f) view.glide(fit)
                else if (a != null && b != null) view.cam = view.cam.copy(x = view.cam.x + (a.x - b.x) * view.cam.k * d, y = view.cam.y + (a.y - b.y) * view.cam.k * d)
            }
        }

        val only = marked
        val shown: (String) -> Float = { id ->
            if (only != null) (if (id in only) 1f else 0.16f) else if (side == null) 1f else {
                val s = words.rels[id]?.side
                if (s == side || s == FamilySide.YOU || (side == FamilySide.SPOUSE && s == FamilySide.CHILDREN)) 1f else 0.16f
            }
        }
        if (!finding) {
        // The map fades out under the header, so nobody on it shows through the title and the chips.
        val fadeTo = top - 14 * d
        val fadeFrom = fadeTo - 26 * d
        PanZoom(view, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            if (size.height > fadeTo) drawRect(
                Brush.verticalGradient(0f to Color.Transparent, (fadeFrom / size.height).coerceIn(0f, 1f) to Color.Transparent, (fadeTo / size.height).coerceIn(0f, 1f) to Color.Black, 1f to Color.Black),
                blendMode = BlendMode.DstIn,
            )
        }) {
            FamilyPlan(map, words, line, focus = open, dim = shown, onBond = { a, b -> bond = a to b }) { p -> open = p.id }
        }

        // ---- on top: the header and the sides ----
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { state.pop() }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Personal", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Tint.FAMILY.ink)
                    Text("Yggdrasil", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
                val settings by state.settings.state.collectAsState()
                RoundButton(Icons.Rounded.Translate, "Relation words: " + when (settings.familyWords) { "ta" -> "Tamil"; "both" -> "both"; else -> "English" }) {
                    state.settings.update { it.copy(familyWords = when (it.familyWords) { "en" -> "ta"; "ta" -> "both"; else -> "en" }) }
                }
                Spacer(Modifier.width(6.dp))
                RoundButton(Icons.Rounded.Search, "Find someone") { finding = true }
                Spacer(Modifier.width(6.dp))
                RoundButton(Icons.Rounded.IosShare, "Share or bring in") { sharing = true }
            }
            Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (eyes != null) Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Tint.FAMILY.solid).clickable { asId = null; side = null }.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Visibility, null, Modifier.size(16.dp), tint = Color.White)
                    Text(eyes.shown, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp).widthIn(max = 140.dp), overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.Close, "Back to your own view", Modifier.size(16.dp), tint = Color.White)
                }
                if (only != null) Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Tint.FAMILY.solid).clickable { marked = null }.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(16.dp), tint = Color.White)
                    Text("${only.size} found", color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp))
                    Icon(Icons.Rounded.Close, "Show everyone again", Modifier.size(16.dp), tint = Color.White)
                }
                Chip("Everyone · ${people.size}", selected = side == null) { side = null }
                Chip("Father's side", selected = side == FamilySide.FATHER) { side = FamilySide.FATHER }
                Chip("Mother's side", selected = side == FamilySide.MOTHER) { side = FamilySide.MOTHER }
                Chip("Spouse's side", selected = side == FamilySide.SPOUSE) { side = FamilySide.SPOUSE }
            }
        }
        val bottom = with(density) { barH.toDp() } + 16.dp
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = bottom).clip(RoundedCornerShape(16.dp)).background(Tint.FAMILY.solid)
                .clickable { adding = open ?: me?.id ?: people.first().id }.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PersonAdd, null, Modifier.size(20.dp), tint = Color.White)
            Text("Add relative", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RoundButton(Icons.Rounded.MyLocation, "Back to you") { view.glide(whole() ?: centreOn(me?.id, max(view.cam.k, 0.9f))) }
            RoundButton(Icons.Rounded.Add, "Zoom in") { view.zoomBy(1.35f, vw / 2, vh / 2) }
            RoundButton(Icons.Rounded.Remove, "Zoom out") { view.zoomBy(1 / 1.35f, vw / 2, vh / 2) }
        }
        } else FamilyFindPage(
            state, people, words, found, onClose = { finding = false },
            onMap = { ids -> marked = ids; side = null; finding = false },
            onPick = { id -> finding = false; open = id; view.cam = centreOn(id, max(view.cam.k, 0.9f)) },
        )
        open?.let { id ->
            val p = people.firstOrNull { it.id == id }
            if (p == null) open = null
            else PersonSheet(
                state, p, people, words, onOpen = { other -> open = other; view.glide(centreOn(other, max(view.cam.k, 0.9f))) }, onAdd = { adding = p.id }, onDismiss = { open = null },
                // Their eyes, or back to yours: from your own page, or theirs while it's already theirs.
                seeing = eyes != null && (p.id == eyes.id || p.me),
                onSee = if (p.me && eyes == null) null else ({ asId = if (p.me || p.id == eyes?.id) null else p.id; side = null; open = null }),
            )
        }
        adding?.let { id ->
            people.firstOrNull { it.id == id }?.let { base -> AddRelativeSheet(state, base, words.of(base)) { adding = null } } ?: run { adding = null }
        }
        if (sharing) ShareTreeSheet(state, people) { sharing = false }
        bond?.let { (a, b) -> MarriageSheet(state, people, a, b) { bond = null } }
    }
}

// ---- sharing the tree, and bringing one in ----

/** Each person's map photo, made small, for the web page: enough for a face on the map and in the list. */
private fun facesFor(people: List<FamilyPerson>): Map<String, FamilyHtml.Face> = people.mapNotNull { p ->
    val ph = p.mapPhoto ?: return@mapNotNull null
    runCatching {
        val px = Images.pixels(Vault.unb64(ph.image.data), 360) ?: return@runCatching null
        val jpg = Images.jpeg(px, 78) ?: return@runCatching null
        p.id to FamilyHtml.Face("data:image/jpeg;base64," + Vault.b64(jpg), px.width, px.height, ph.square ?: autoSquare(px.width, px.height))
    }.getOrNull()
}.toMap()

@Composable
private fun ShareTreeSheet(state: AppState, people: List<FamilyPerson>, onDismiss: () -> Unit) {
    var withPhotos by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var incoming by remember { mutableStateOf<Gedcom.Read?>(null) }
    val scope = rememberCoroutineScope()

    fun page(then: (String) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val html = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    FamilyHtml.page(people, if (withPhotos) facesFor(people) else emptyMap(), ymd(), com.arkhins.akashic.keystore.formatDate(nowMillis()))
                }
            }
            busy = false
            html.fold(then) { state.say(state.appScope, "The page couldn't be made: " + (it.message ?: it::class.simpleName)) }
        }
    }

    incoming?.let { read ->
        val n = read.people.size
        ConfirmSheet(
            "Bring in ${if (n == 1) "1 person" else "$n people"}?",
            "They're added beside the people already here, tied to each other as the file says. Nobody here is changed." +
                if (read.skipped > 0) " ${read.skipped} lines about things Akashic doesn't keep (places, sources, other events) are left out." else "",
            "Bring in", Icons.Rounded.FileDownload, danger = false, onCancel = { incoming = null },
        ) {
            incoming = null
            state.vault.keepPoint("Before bringing in a family file", force = true)
            val mine = people.any { it.me }
            if (state.changeFamily { newId, now -> FamilyEdits.tidy(people + read.people.map { if (mine) it.copy(me = false) else it }, null, newId, now) }) {
                state.sayUndo(if (n == 1) "1 person brought in" else "$n people brought in") { state.vault.setFamily(people); "Taken back out" }
                onDismiss()
            }
        }
        return
    }

    KitSheet("Share the tree", Tint.FAMILY, Icons.Rounded.IosShare, onDismiss, subtitle = if (people.size == 1) "1 person" else "${people.size} people") { close ->
        TileGrid(listOfNotNull(
            GridTile(Icons.Rounded.Language, Tint.FAMILY, "Web page", "Opens in any browser, offline. Prints to PDF from there") {
                page { html -> state.platform.saveTextFile("family-tree.html", html) { ok -> state.say(state.appScope, if (ok) "Saved. Open it in a browser" else "The page wasn't saved"); if (ok) onDismiss() } }
            },
            state.platform.shareFile?.let { send ->
                GridTile(Icons.Rounded.Share, Tint.FAMILY, "Send the page", "To a chat, mail or another app") { page { html -> send("family-tree.html", html.encodeToByteArray()); onDismiss() } }
            },
            GridTile(Icons.Rounded.AccountTree, Tint.FAMILY, "GEDCOM file", "For other family tree apps. No photos") {
                state.platform.saveTextFile("family-tree.ged", Gedcom.write(people)) { ok -> state.say(state.appScope, if (ok) "GEDCOM file saved" else "The file wasn't saved"); if (ok) onDismiss() }
            },
            GridTile(Icons.Rounded.FileDownload, Tint.FAMILY, "Bring in", "A GEDCOM file from another app") {
                state.platform.pickTextFile { text ->
                    if (text != null) {
                        val read = runCatching { Gedcom.read(text, { state.vault.newFamilyId() }, nowMillis()) }.getOrNull()
                        when {
                            read == null -> state.say(state.appScope, "That isn't a GEDCOM file")
                            read.people.isEmpty() -> state.say(state.appScope, "That GEDCOM file has nobody in it")
                            else -> incoming = read
                        }
                    }
                }
            },
        ))
        Spacer(Modifier.height(10.dp))
        Group { row { FormToggle(Icons.Rounded.PhotoLibrary, Tint.FAMILY, "Photos in the page", withPhotos) { withPhotos = it } } }
        SoftNote("The page and the GEDCOM file aren't locked: anyone who has the file can read it.", Tint.API, Icons.Rounded.WarningAmber)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp), color = Tint.FAMILY.color)
    }
}

// ---- which part of a photo the map shows ----

/** [photo] with a square to drag and size over it; [onPick] gets where the square was left. */
@Composable
private fun SquarePickerSheet(photo: FamilyPhoto, onDismiss: () -> Unit, onPick: (PhotoSquare) -> Unit) {
    val bmp = rememberPicture(photo)
    KitSheet("On the map", Tint.FAMILY, Icons.Rounded.Crop, onDismiss) { close ->
        if (bmp == null) { SoftNote("This photo doesn't open.", Tint.DANGER); return@KitSheet }
        val first = remember(photo.id) { photo.square ?: autoSquare(bmp.width, bmp.height) }
        var left by remember(photo.id) { mutableStateOf(first.left) }
        var top by remember(photo.id) { mutableStateOf(first.top) }
        var side by remember(photo.id) { mutableStateOf(first.side.coerceIn(0.2f, 1f)) }
        var box by remember { mutableStateOf(IntSize.Zero) }
        // The square's side is a share of the photo's short edge; its corner a share of the width and of the height.
        fun settle(l: Float, t: Float, sd: Float) {
            val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
            val px = sd.coerceIn(0.2f, 1f) * min(w, h)
            side = px / min(w, h)
            left = l.coerceIn(0f, (1f - px / w).coerceAtLeast(0f))
            top = t.coerceIn(0f, (1f - px / h).coerceAtLeast(0f))
        }
        fun resize(to: Float) {
            val w = bmp.width.toFloat(); val h = bmp.height.toFloat(); val short = min(w, h)
            val cx = left + side * short / w / 2; val cy = top + side * short / h / 2
            val sd = to.coerceIn(0.2f, 1f)
            settle(cx - sd * short / w / 2, cy - sd * short / h / 2, sd)
        }
        val tall = bmp.height > bmp.width
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                (if (tall) Modifier.height(340.dp).aspectRatio(bmp.width / bmp.height.toFloat()) else Modifier.fillMaxWidth().aspectRatio(bmp.width / bmp.height.toFloat()))
                    .clip(RoundedCornerShape(14.dp)).onSizeChanged { box = it }
                    .pointerInput(photo.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (box.width > 0 && box.height > 0) {
                                if (zoom != 1f) resize(side * zoom)
                                settle(left + pan.x / box.width, top + pan.y / box.height, side)
                            }
                        }
                    },
            ) {
                Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                Canvas(Modifier.fillMaxSize()) {
                    val px = side * min(size.width, size.height)
                    val x = left * size.width; val y = top * size.height
                    val dim = Color(0x99000000)
                    drawRect(dim, Offset.Zero, Size(size.width, y))
                    drawRect(dim, Offset(0f, y + px), Size(size.width, (size.height - y - px).coerceAtLeast(0f)))
                    drawRect(dim, Offset(0f, y), Size(x, px))
                    drawRect(dim, Offset(x + px, y), Size((size.width - x - px).coerceAtLeast(0f), px))
                    drawRoundRect(Color.White, Offset(x, y), Size(px, px), CornerRadius(px * 0.24f), style = Stroke(2.5.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ZoomOut, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            // To the right is closer in: a smaller square of the photo.
            Slider(1.2f - side, { resize(1.2f - it) }, Modifier.weight(1f).padding(horizontal = 10.dp), valueRange = 0.2f..1f)
            Icon(Icons.Rounded.ZoomIn, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MainButton("Use this part", Modifier.fillMaxWidth().padding(top = 6.dp)) { val sq = PhotoSquare(left, top, side); close { onPick(sq) } }
    }
}

@Composable
private fun YggdrasilEmpty(state: AppState) {
    Page {
        TopBar({ state.pop() })
        PageHeader("Yggdrasil", subtitle = "Your family as a tree") { BigTintIcon(Icons.Rounded.AccountTree, Tint.FAMILY) }
        EmptyState(Icons.Rounded.Diversity3, "Start with you", "Then add your parents, brothers and sisters, and grow it from there. People nobody knows yet can stay as \"?\".")
        MainButton("Add yourself", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { state.push(Screen.FamilyEdit(null, "", "me")) }
    }
}

// ---- one person ----

/** The person, their parents, brothers and sisters, spouses and children: their own small tree. */
private fun ownFamily(index: Family.Index, p: FamilyPerson): List<FamilyPerson> {
    val ids = linkedSetOf(p.id)
    index.parents(p).forEach { ids += it.id }
    index.siblings(p).forEach { ids += it.id }
    index.spousesOf(p.id).forEach { ids += it.id }
    index.childrenOf(p.id).forEach { ids += it.id }
    // Centred on them: for laying out only, they stand where you'd stand.
    return ids.mapNotNull { index.byId[it] }.map { q ->
        q.copy(me = q.id == p.id, parents = q.parents.filter { it in ids }, spouses = q.spouses.filter { it in ids })
    }
}

/** A small dark button that sits on a photo. */
@Composable
private fun PhotoButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color(0x99000000)).clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(20.dp), tint = Color.White) }
}

@Composable
private fun PersonSheet(
    state: AppState, p: FamilyPerson, people: List<FamilyPerson>, words: TreeWords, onOpen: (String) -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit,
    seeing: Boolean = false, onSee: (() -> Unit)? = null,
) {
    val rel = words.rels[p.id]
    val today = remember { ymd() }
    val contacts by state.vault.contacts.collectAsState()
    val contact = contacts.firstOrNull { it.id == p.contactId }
    val uri = LocalUriHandler.current
    var viewing by remember(p.id) { mutableStateOf<Int?>(null) }
    val photoScope = rememberCoroutineScope()
    fun photoFile(i: Int): Pair<String, ByteArray>? {
        val ph = p.photos.getOrNull(i) ?: return null
        val ext = when { "png" in ph.image.type -> "png"; "webp" in ph.image.type -> "webp"; else -> "jpg" }
        val name = p.shown.filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(' ', '-').ifBlank { "photo" } + (if (p.photos.size > 1) "-${i + 1}" else "") + ".$ext"
        return runCatching { name to Vault.unb64(ph.image.data) }.getOrNull()
    }
    fun savePhoto(i: Int) { val (name, bytes) = photoFile(i) ?: return; state.platform.saveFile(name, bytes) { ok -> if (ok) state.say(photoScope, "Saved $name") } }
    fun sharePhoto(i: Int) { val (name, bytes) = photoFile(i) ?: return; state.platform.shareFile?.invoke(name, bytes) }
    var confirm by remember(p.id) { mutableStateOf(false) }
    var bond by remember(p.id) { mutableStateOf<String?>(null) }
    var homing by remember(p.id) { mutableStateOf(false) }
    val parents = words.index.parents(p)
    val siblings = words.index.siblings(p)
    val kids = words.index.childrenOf(p.id)
    KitSheet(
        p.shown, Tint.FAMILY, Icons.Rounded.Person, onDismiss,
        subtitle = listOfNotNull(words.of(p).ifBlank { null }, rel?.pathEn?.takeIf { it != rel.en && it != "You" }).joinToString(" · "),
        actions = {
            if (onSee != null) ToolbarAction(if (seeing) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (seeing) "Back to my own view" else "See the tree as them") { onSee() }
            ToolbarAction(Icons.Rounded.PersonAdd, "Add a relative") { onAdd() }
            ToolbarAction(Icons.Rounded.Edit, "Edit") { onDismiss(); state.push(Screen.FamilyEdit(p.id)) }
        },
    ) { close ->
        val hero = p.photos.firstOrNull()
        val big = rememberPicture(hero)
        if (big != null) {
            val pager = androidx.compose.foundation.pager.rememberPagerState { p.photos.size }
            LaunchedEffect(p.id) { pager.scrollToPage(0) }
            // The viewer and this card stay on the same photo.
            LaunchedEffect(viewing) { viewing?.let { if (it != pager.currentPage && it in 0 until pager.pageCount) pager.scrollToPage(it) } }
            Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(20.dp))) {
                androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = p.photos.size > 1) { i ->
                    val bmp = if (i == 0) big else rememberPicture(p.photos.getOrNull(i))
                    Box(Modifier.fillMaxSize().clickable { viewing = i }) {
                        if (bmp != null) {
                            Image(bmp, null, Modifier.fillMaxSize().blur(28.dp).graphicsLayer { alpha = 0.85f }, contentScale = ContentScale.Crop)
                            Image(bmp, p.shown, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                    }
                }
                Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhotoButton(Icons.Rounded.Download, "Save a copy") { savePhoto(pager.currentPage) }
                    if (state.platform.shareFile != null) PhotoButton(Icons.Rounded.Share, "Share") { sharePhoto(pager.currentPage) }
                }
                if (p.photos.size > 1) Text(
                    "${pager.currentPage + 1} / ${p.photos.size}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                FamilyFace(p, 72.dp, Family.tag(p, today), null, p.contactId.isNotBlank())
                Column(Modifier.padding(start = 16.dp)) {
                    val line = Family.childLine(words.index, p)
                    if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (p.died) Text("Passed away" + p.diedOn.show().let { if (it.isNotBlank()) " · $it" else "" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val age = Family.age(p, today)
        StatTilesIn(listOfNotNull(
            Stat(Icons.Rounded.Cake, Tint.FAMILY, age?.let { (if (p.bornAbout && !p.died) "~" else "") + it } ?: "–", if (p.died) "Age at death" else if (p.born.year > 0) "Age · ${today[0]}" else "Age"),
            if (p.birthOrder > 0 && parents.isNotEmpty()) Stat(Icons.Rounded.FormatListNumbered, Tint.FAMILY, Family.ordinal(p.birthOrder), "Child of ${siblings.size + 1}") else null,
            Stat(Icons.Rounded.ChildCare, Tint.FAMILY, "${kids.size}", if (kids.size == 1) "Child" else "Children"),
        ))
        Spacer(Modifier.height(8.dp))
        Group {
            if (p.born.known) row { LinkRow(Icons.Rounded.Cake, Tint.FAMILY, if (p.bornAbout) "Born about ${p.born.year}" else "Born ${p.born.show()}", null) }
            if (p.died) row { LinkRow(Icons.Rounded.LocalFlorist, Tint.NEUTRAL, "Passed away", p.diedOn.show().ifBlank { "Date not known" }) }
            // Their parents are apart: who they live with decides where they hang on the map.
            if (parents.size == 2 && words.index.marriage(parents[0].id, parents[1].id).apart) row {
                val with = parents.firstOrNull { it.id == p.livesWith }
                LinkRow(Icons.Rounded.Home, Tint.FAMILY, "Lives with", if (with != null && p.livesSince > 0) "Since ${p.livesSince}" else null, value = with?.shown ?: "Both") { homing = true }
            }
            // Nobody is "you" yet: without one, nobody can be named father, aunt or cousin.
            if (p.known && people.none { it.me }) row {
                LinkRow(Icons.Rounded.MyLocation, Tint.CONTACT, "This is me", "Everyone is named from you") { state.changeFamily { newId, now -> FamilyEdits.change(people, p.copy(me = true), newId = newId, now = now) } }
            }
            if (contact != null) row {
                val phone = contact.phones.firstOrNull()?.value
                LinkRow(Icons.Rounded.Contacts, Tint.CONTACT, contact.name, phone?.let(Phones::pretty) ?: "Open the contact", trailing = {
                    if (phone != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val app = state.settings.state.collectAsState().value.contactChat
                        val chat = chatMark(app)
                        MiniAction(chat.icon, "Chat", chat.color, chat.color.copy(alpha = 0.15f)) { runCatching { uri.openUri(if (app == "telegram") Phones.telegram(phone) else Phones.whatsapp(phone)) } }
                        MiniAction(Icons.Rounded.Call, "Call", Tint.CONTACT.ink, Tint.CONTACT.soft) { runCatching { uri.openUri(Phones.call(phone)) } }
                    }
                }) { close { state.push(Screen.ContactView(contact.id)) } }
            }
        }
        val wed = words.index.marriages(p.id)
        if (wed.isNotEmpty()) {
            Text("Married to", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp))
            Group {
                wed.forEach { s ->
                    val m = words.index.marriage(p.id, s.id)
                    val widowed = p.died || s.died
                    row {
                        LinkRow(
                            if (m.ended) Icons.Rounded.HeartBroken else if (m.state == Marriage.SEPARATED) Icons.Rounded.PauseCircle else Icons.Rounded.Favorite,
                            if (m.ended) Tint.FAMILY else if (m.apart || widowed) Tint.NEUTRAL else Tint.ENV, s.shown, m.years.ifBlank { null },
                            trailing = { Chip(bondWord(m, widowed), if (m.ended) Tint.FAMILY else if (m.apart || widowed) Tint.NEUTRAL else Tint.ENV) },
                        ) { bond = s.id }
                    }
                }
            }
        }
        if (p.notes.isNotBlank()) {
            Text("Notes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp))
            Text(p.notes, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cardColor()).padding(14.dp))
        }
        // Their own family, as a small tree: the same look as the map, zoom and tap.
        val own = remember(words.index, p.id) { ownFamily(words.index, p) }
        if (own.size > 1) {
            Text("Family", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp))
            MiniTree(own, words, p.id) { id -> if (id != p.id) onOpen(id) }
        }
        Spacer(Modifier.height(12.dp))
        TextButton({ confirm = true }, Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(18.dp), tint = Tint.DANGER.color)
            Text("  Take out of the tree", color = Tint.DANGER.color, fontWeight = FontWeight.Bold)
        }
    }
    viewing?.let { i ->
        val ph = p.photos.getOrNull(i)
        val bmp = rememberPicture(ph)
        if (bmp == null) viewing = null
        else ZoomViewer(bmp, p.shown + (ph?.caption?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), emptyList(), i, { viewing = it }, { viewing = null }, count = p.photos.size) {
            ViewerAction(Icons.Rounded.Download, "Save a copy") { savePhoto(i) }
            if (state.platform.shareFile != null) ViewerAction(Icons.Rounded.Share, "Share") { sharePhoto(i) }
        }
    }
    if (confirm) TakeOut(state, p, people, onCancel = { confirm = false }) { confirm = false; onDismiss() }
    bond?.let { other -> MarriageSheet(state, people, p.id, other) { bond = null } }
    if (homing) HomeSheet(state, people, p.id) { homing = false }
}

/** Figures as small tinted tiles, sized for inside a sheet. */
@Composable
private fun StatTilesIn(stats: List<Stat>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.forEach { st ->
            Column(Modifier.weight(1f).tintCard(st.tint).padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TileIcon(st.icon, Modifier.size(22.dp), st.tint.ink)
                Spacer(Modifier.height(6.dp))
                Text(st.value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, letterSpacing = (-0.4).sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(st.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MiniTree(own: List<FamilyPerson>, words: TreeWords, focus: String, onTap: (String) -> Unit) {
    val map = remember(own) { FamilyLayout.laySafe(own) }
    val scope = rememberCoroutineScope()
    val view = remember(own) { Viewport(scope) }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(18.dp)).background(cardColor())) {
        val d = density.density
        val vw = with(density) { maxWidth.toPx() }
        val vh = with(density) { maxHeight.toPx() }
        val k0 = 0.7f
        fun centre(): TreeCam {
            val s = map.spots[focus] ?: return TreeCam(0f, 0f, k0)
            return TreeCam(vw / 2 - (s.x + FamilyLayout.CELL / 2) * k0 * d, vh / 2 - (s.y + FamilyLayout.PHOTO / 2) * k0 * d, k0)
        }
        LaunchedEffect(map) { view.cam = centre() }
        PanZoom(view, Modifier.fillMaxSize()) {
            FamilyPlan(map, words, emptySet(), focus, { 1f }) { onTap(it.id) }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            RoundButton(Icons.Rounded.Add, "Zoom in") { view.zoomBy(1.3f, vw / 2, vh / 2) }
            RoundButton(Icons.Rounded.Remove, "Zoom out") { view.zoomBy(1 / 1.3f, vw / 2, vh / 2) }
            RoundButton(Icons.Rounded.CenterFocusStrong, "Centre") { view.glide(centre()) }
        }
    }
}

// ---- adding a relative ----

@Composable
private fun AddRelativeSheet(state: AppState, base: FamilyPerson, words: String, onDismiss: () -> Unit) {
    KitSheet("Add to ${base.shown}", Tint.FAMILY, Icons.Rounded.PersonAdd, onDismiss, subtitle = words.ifBlank { null }) { close ->
        fun go(how: String) = close { state.push(Screen.FamilyEdit(null, base.id, how)) }
        val index = Family.Index(state.vault.family.value)
        // A parent kept as "?" is filled in, not added again beside itself.
        val unknown = index.parents(base).firstOrNull { !it.known }
        TileGrid(listOfNotNull(
            unknown?.let { u -> GridTile(Icons.Rounded.PersonSearch, Tint.FAMILY, "Fill in the ?", "The parent not known yet") { close { state.push(Screen.FamilyEdit(u.id)) } } },
            GridTile(Icons.Rounded.Elderly, Tint.FAMILY, if (base.parents.isEmpty()) "Parent" else "Other parent", "Father or mother") { go("parent") }.takeIf { base.parents.size < 2 },
            run {
                val n = index.spousesOf(base.id).size
                val who = when (base.gender) { "m" -> "wife"; "f" -> "husband"; else -> "husband or wife" }
                GridTile(Icons.Rounded.Favorite, Tint.FAMILY, if (n == 0) "Spouse" else "Another spouse", if (n == 0) "Husband or wife" else "${Family.ordinal(n + 1)} $who") { go("spouse") }
            },
            GridTile(Icons.Rounded.ChildCare, Tint.FAMILY, "Child", "Son or daughter") { go("child") },
            GridTile(Icons.Rounded.Group, Tint.FAMILY, "Brother or sister", "Same parents") { go("sibling") },
        ))
    }
}

// ---- adding and changing a person ----

/** "14/08/1968": the day first. */
private fun parseFamilyDay(text: String): FamilyDate? {
    val n = text.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toInt() }
    if (n.size != 3) return null
    val d = FamilyDate(n[2], n[1], n[0])
    return d.takeIf { it.month in 1..12 && it.day in 1..31 && it.year in 1800..2100 }
}

/** The day as read, and the calendar that picks one: what it hands back is kept like a typed day, 14/08/1968. */
@Composable
private fun DayPick(parsed: FamilyDate?, tint: Tint, label: String, onPick: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        parsed?.let { Text(it.show(), style = MaterialTheme.typography.labelMedium, color = tint.ink, modifier = Modifier.padding(start = 6.dp)) }
        val at = parsed?.let { com.arkhins.akashic.vault.Dates.of(it.year, it.month, it.day) } ?: 0L
        com.arkhins.akashic.ui.components.DatePickButton(at, tint, label) { picked ->
            val iso = com.arkhins.akashic.dev.isoDate(picked)
            onPick("${iso.substring(8, 10)}/${iso.substring(5, 7)}/${iso.substring(0, 4)}")
        }
    }
}

private fun dayOf(d: FamilyDate): String =
    if (d.year > 0 && d.month in 1..12 && d.day in 1..31) "${d.day.toString().padStart(2, '0')}/${d.month.toString().padStart(2, '0')}/${d.year}" else ""

@Composable
fun FamilyEditScreen(state: AppState, id: String?, baseId: String, how: String) {
    val people by state.vault.family.collectAsState()
    val contacts by state.vault.contacts.collectAsState()
    val scope = rememberCoroutineScope()
    val existing = remember(id) { id?.let { i -> people.firstOrNull { it.id == i } } }
    val base = remember(baseId) { people.firstOrNull { it.id == baseId } }
    val index = remember(people) { Family.Index(people) }
    val year = remember { ymd()[0] }

    var p by remember {
        mutableStateOf(existing ?: FamilyPerson(
            me = how == "me",
            gender = when {
                how == "parent" && base != null -> if (index.parents(base).any { it.gender == "m" }) "f" else if (index.parents(base).any { it.gender == "f" }) "m" else ""
                how == "spouse" && base != null -> when (base.gender) { "m" -> "f"; "f" -> "m"; else -> "" }
                else -> ""
            },
            spouses = if (how == "parent" && base != null) index.parents(base).map { it.id } else emptyList(),
        ))
    }
    // Whose child: the person added to, and which of their spouses (or none).
    val spouses = base?.let { index.marriages(it.id) }.orEmpty()
    var otherParent by remember { mutableStateOf(if (how == "child") spouses.firstOrNull()?.id else null) }
    val parentsOfNew: List<String> = when {
        existing != null -> existing.parents
        how == "child" && base != null -> listOfNotNull(base.id, otherParent)
        how == "sibling" && base != null -> base.parents
        else -> emptyList()
    }
    val siblings = remember(parentsOfNew, people) {
        if (parentsOfNew.isEmpty()) emptyList() else index.childrenOf(parentsOfNew).filter { it.id != existing?.id }
    }
    val showOrder = parentsOfNew.isNotEmpty() || how == "sibling"
    // The partner whose marriages this one is counted among: the one added to, or a spouse married more than once.
    val partner: FamilyPerson? = if (existing == null) base?.takeIf { how == "spouse" && index.spousesOf(it.id).isNotEmpty() }
        else index.spousesOf(existing.id).firstOrNull { index.marriages(it.id).size >= 2 }
    var wed by remember { mutableStateOf(partner?.let { pt -> if (existing != null) index.marriages(pt.id).indexOfFirst { it.id == existing.id } + 1 else index.marriages(pt.id).size + 1 } ?: 0) }
    var order by remember { mutableStateOf((existing?.birthOrder ?: if (showOrder) max(siblings.maxOfOrNull { it.birthOrder } ?: 0, siblings.size) + 1 else 0).coerceIn(0, FamilyEdits.MOST)) }
    var inAll by remember { mutableStateOf(0) }

    var bornMode by remember { mutableStateOf(when { existing == null -> "none"; existing.bornAbout -> "age"; existing.born.month > 0 -> "day"; existing.born.year > 0 -> "year"; else -> "none" }) }
    var bornDay by remember { mutableStateOf(existing?.let { dayOf(it.born) }.orEmpty()) }
    var bornAge by remember { mutableStateOf(existing?.takeIf { it.bornAbout }?.let { Family.age(it, ymd()) } ?: 0) }
    var bornYear by remember { mutableStateOf(existing?.born?.year?.takeIf { it > 0 }?.toString().orEmpty()) }
    var diedMode by remember { mutableStateOf(when { existing == null || !existing.died -> "year"; existing.diedOn.month > 0 -> "day"; existing.diedOn.year > 0 -> "year"; else -> "none" }) }
    var diedDay by remember { mutableStateOf(existing?.let { dayOf(it.diedOn) }.orEmpty()) }
    var diedYear by remember { mutableStateOf(existing?.diedOn?.year?.takeIf { it > 0 }?.toString().orEmpty()) }
    var picking by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf<Int?>(null) }
    var linking by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    val bornParsed = parseFamilyDay(bornDay)
    val diedParsed = parseFamilyDay(diedDay)
    val born: FamilyDate = when (bornMode) {
        "day" -> bornParsed ?: FamilyDate()
        "age" -> if (bornAge > 0) Family.bornFromAge(bornAge, year) else FamilyDate()
        "year" -> bornYear.toIntOrNull()?.takeIf { it in 1800..year }?.let { FamilyDate(it) } ?: FamilyDate()
        else -> FamilyDate()
    }
    val diedOn: FamilyDate = when (diedMode) {
        "day" -> diedParsed ?: FamilyDate()
        "year" -> diedYear.toIntOrNull()?.takeIf { it in 1800..year }?.let { FamilyDate(it) } ?: FamilyDate()
        else -> FamilyDate()
    }
    val worked = remember(index, existing?.id) { existing?.let { Family.relation(index, it.id) } }
    val canSave = (!p.known || p.name.isNotBlank()) && (bornMode != "day" || bornDay.isBlank() || bornParsed != null) && (!p.died || diedMode != "day" || diedDay.isBlank() || diedParsed != null)

    /** The tree as it will be once this is saved, by the same rules the save uses. */
    fun outcome(myId: String, newId: () -> String): List<FamilyPerson> {
        val person = p.copy(
            id = myId, name = p.name.trim(), born = born, bornAbout = bornMode == "age" && bornAge > 0,
            diedOn = if (p.died) diedOn else FamilyDate(), notes = p.notes.trim(), relationEn = p.relationEn.trim(), relationTa = p.relationTa.trim(),
        )
        val now = nowMillis()
        return if (existing != null) FamilyEdits.change(people, person, if (showOrder) order else null, partner?.id, wed, newId, now)
        else FamilyEdits.add(
            people, person,
            when (how) { "parent" -> FamilyEdits.How.PARENT; "spouse" -> FamilyEdits.How.SPOUSE; "child" -> FamilyEdits.How.CHILD; "sibling" -> FamilyEdits.How.SIBLING; else -> FamilyEdits.How.ALONE },
            baseId.ifBlank { null }, otherParent, if (showOrder) order else 0, inAll, if (partner != null) wed else 0, newId, now,
        )
    }

    fun save() {
        if (state.changeFamily { newId, _ -> outcome(existing?.id ?: newId(), newId) }) state.pop()
    }

    // Brothers and sisters as they'll stand after the save: nothing is guessed, it's the save run on a copy.
    val lineUp = remember(people, p.known, p.name, p.gender, order, inAll, otherParent, showOrder) {
        if (!showOrder) emptyList() else runCatching {
            var n = 0
            val self = existing?.id ?: "preview-self"
            FamilyEdits.lineUp(outcome(self) { "preview-${n++}" }, self).map { it to (it.id == self) }
        }.getOrDefault(emptyList())
    }

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() }) {
            if (existing != null) ToolbarAction(Icons.Rounded.DeleteOutline, "Take out of the tree", danger = true) { confirm = true }
        }
        val title = existing?.shown ?: when (how) {
            "me" -> "You"; "parent" -> "A parent"; "spouse" -> "A spouse"; "child" -> "A child"; "sibling" -> "A brother or sister"; else -> "Someone new"
        }
        PageHeader(title, subtitle = base?.let { "Of ${it.shown}" } ?: if (existing == null) "Yggdrasil" else "Edit") {
            FamilyFace(p.copy(born = born), 60.dp, Family.tag(p.copy(born = born, bornAbout = bornMode == "age", diedOn = diedOn), ymd()), null, p.contactId.isNotBlank())
        }
        Group {
            row { FormToggle(Icons.Rounded.PersonSearch, Tint.FAMILY, "Known", p.known) { p = p.copy(known = it) } }
            if (p.known) row { FormField(Icons.Rounded.Badge, Tint.FAMILY, "Name", p.name, { p = p.copy(name = it) }, capitalize = true) }
            row {
                FormRow(Icons.Rounded.Wc, Tint.FAMILY, "Gender") {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GenderButton("m", Icons.Rounded.Male, "Male", p.gender) { p = p.copy(gender = it) }
                        GenderButton("f", Icons.Rounded.Female, "Female", p.gender) { p = p.copy(gender = it) }
                        GenderButton("t", Icons.Rounded.Transgender, "Trans", p.gender) { p = p.copy(gender = it) }
                    }
                }
            }
        }
        if (partner != null) {
            val count = index.marriages(partner.id).size + if (existing == null) 1 else 0
            val who = when (p.gender) { "m" -> "husband"; "f" -> "wife"; else -> "spouse" }
            Section("Marriage")
            Group {
                row {
                    Stepper(Icons.Rounded.Favorite, if (wed > 0) "${Family.ordinal(wed)} $who of ${partner.shown}" else "Order not set", "$count marriages", wed, 1) { wed = it.coerceAtMost(count) }
                }
            }
        }
        if (how == "child" && spouses.isNotEmpty() && existing == null) {
            Section("Child of")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                spouses.forEach { s -> Chip("${base?.shown} & ${s.shown}", Tint.FAMILY, selected = otherParent == s.id) { otherParent = s.id } }
                Chip("${base?.shown} alone", Tint.FAMILY, selected = otherParent == null) { otherParent = null }
            }
        }
        if (showOrder) {
            Section("Born as")
            Group {
                row {
                    val child = when (p.gender) { "m" -> "son"; "f" -> "daughter"; else -> "child" }
                    Stepper(Icons.Rounded.FormatListNumbered, if (order > 0) "${Family.ordinal(order)} $child" else "Place not known",
                        if (lineUp.size > 1) "Of ${lineUp.size} children" else "", order, 0) { order = it.coerceAtMost(FamilyEdits.MOST) }
                }
                if (existing == null) row {
                    Stepper(Icons.Rounded.Groups, if (inAll > 0) "$inAll children in all" else "Children in all", if (inAll > 0) "" else "Not set", inAll, 0) { inAll = it.coerceAtMost(FamilyEdits.MOST) }
                }
            }
            // Everyone in their place as it will be; a tap on a place takes it.
            if (lineUp.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                lineUp.forEach { (q, self) ->
                    val name = if (self) p.name.trim().ifBlank { if (p.known) "New" else "?" } else if (q.known) q.shown else "?"
                    Chip((if (q.birthOrder > 0) "${q.birthOrder}  " else "") + name, Tint.FAMILY, selected = self, onClick = if (self || q.birthOrder <= 0) null else ({ order = q.birthOrder }))
                }
            }
        }
        Section("Born")
        Group {
            row {
                FormRow(Icons.Rounded.Cake, Tint.FAMILY, "Born") {
                    FormChips {
                        listOf("day" to "Birthday", "age" to "Age", "year" to "Year only", "none" to "Not known").forEach { (k, label) -> Chip(label, selected = bornMode == k, onClick = { bornMode = k }) }
                    }
                }
            }
            when (bornMode) {
                "day" -> row { FormField(Icons.Rounded.Event, Tint.FAMILY, "Birthday", dayDigits(bornDay), { v -> bornDay = slashed(v.filter { it.isDigit() }.take(8)) }, "DD-MM-YYYY", keyboardType = KeyboardType.Number, visualTransformation = DayDashes, error = if (dayDigits(bornDay).length == 8 && bornParsed == null) "Not a real day" else null, trailing = { DayPick(bornParsed, Tint.FAMILY, "birthday") { bornDay = it } }) }
                "age" -> row { Stepper(Icons.Rounded.Cake, if (bornAge > 0) "About $bornAge" else "Age not set", if (bornAge > 0) "Set in $year · ${bornAge + 1} next year" else "Type only the number; it grows each year", bornAge, 0, typed = true) { bornAge = it } }
                "year" -> row { FormField(Icons.Rounded.Event, Tint.FAMILY, "Year", bornYear, { v -> bornYear = v.filter { it.isDigit() }.take(4) }, "1968", keyboardType = KeyboardType.Number) }
            }
        }
        Section("Passed away")
        Group {
            row { FormToggle(Icons.Rounded.LocalFlorist, Tint.NEUTRAL, "Passed away", p.died) { p = p.copy(died = it) } }
            if (p.died) {
                row {
                    FormRow(Icons.Rounded.Event, Tint.NEUTRAL, "When") {
                        FormChips { listOf("day" to "Date", "year" to "Year only", "none" to "Don't know").forEach { (k, label) -> Chip(label, selected = diedMode == k, onClick = { diedMode = k }) } }
                    }
                }
                when (diedMode) {
                    "day" -> row { FormField(Icons.Rounded.Event, Tint.NEUTRAL, "Date", dayDigits(diedDay), { v -> diedDay = slashed(v.filter { it.isDigit() }.take(8)) }, "DD-MM-YYYY", keyboardType = KeyboardType.Number, visualTransformation = DayDashes, error = if (dayDigits(diedDay).length == 8 && diedParsed == null) "Not a real day" else null, trailing = { DayPick(diedParsed, Tint.NEUTRAL, "date") { diedDay = it } }) }
                    "year" -> row { FormField(Icons.Rounded.Event, Tint.NEUTRAL, "Year", diedYear, { v -> diedYear = v.filter { it.isDigit() }.take(4) }, "2011", keyboardType = KeyboardType.Number) }
                }
            }
        }
        if (p.known) {
            Section("Photos") { SectionAction(Icons.Rounded.AddAPhoto, "Add a photo", Tint.FAMILY) { picking = true } }
            if (p.photos.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                p.photos.forEachIndexed { i, ph ->
                    val bmp = rememberPicture(ph)
                    Box(Modifier.size(92.dp).clip(RoundedCornerShape(16.dp)).background(cardColor()).clickable { cropping = i }) {
                        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        if (i == 0) Text("Map", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(6.dp)).background(Tint.FAMILY.solid).padding(horizontal = 5.dp, vertical = 1.dp))
                        else Text("Use", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x99000000)).clickable { cropping = i }.padding(horizontal = 5.dp, vertical = 1.dp))
                        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape).background(Color(0x99000000)).clickable { p = p.copy(photos = p.photos.filterIndexed { j, _ -> j != i }) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, "Remove", Modifier.size(15.dp), tint = Color.White)
                        }
                    }
                }
            }
        }
        Section("More")
        Group {
            val linked = contacts.firstOrNull { it.id == p.contactId }
            row { LinkRow(Icons.Rounded.Contacts, Tint.CONTACT, linked?.name ?: "Link a contact", if (linked != null) "Call and chat from their page" else "Fills in the name, birthday and photo") { linking = true } }
            row { FormField(Icons.Rounded.AutoAwesome, Tint.FAMILY, "Relation in English", p.relationEn, { p = p.copy(relationEn = it) }, worked?.en ?: "Worked out from the tree", capitalize = true) }
            row { FormField(Icons.Rounded.Translate, Tint.FAMILY, "Relation in Tamil", p.relationTa, { p = p.copy(relationTa = it) }, worked?.ta ?: "Worked out from the tree", capitalize = true) }
            row { FormRow(Icons.Rounded.Notes, Tint.FAMILY, "Notes") { BareField(p.notes, { p = p.copy(notes = it) }, "Anything to remember", singleLine = false, maxLines = 8) } }
            if (how == "me" || existing != null) row { FormToggle(Icons.Rounded.MyLocation, Tint.CONTACT, "This is me", p.me) { p = p.copy(me = it) } }
        }
        Spacer(Modifier.height(12.dp))
    }
    cropping?.let { at ->
        val ph = p.photos.getOrNull(at)
        // The photo with the square is the one the map shows: it goes first, and the others lose theirs.
        if (ph == null) cropping = null
        else SquarePickerSheet(ph, { cropping = null }) { sq -> p = p.copy(photos = listOf(ph.copy(square = sq)) + p.photos.filterIndexed { j, _ -> j != at }.map { it.copy(square = null) }) }
    }
    if (picking) KitSheet("Photo", Tint.FAMILY, Icons.Rounded.AddAPhoto, { picking = false }) { close ->
        fun use(bytes: ByteArray?) {
            val f = bytes?.let(::familyPhoto)
            if (f != null) { val first = p.photos.isEmpty(); p = p.copy(photos = p.photos + f); if (first) cropping = 0 }
            else if (bytes != null) state.say(scope, "That file isn't a picture")
        }
        TileGrid(listOfNotNull(
            state.platform.takePhoto?.let { take -> GridTile(Icons.Rounded.PhotoCamera, Tint.FAMILY, "Camera", "Take one now") { close { take { f -> use(f?.bytes) } } } },
            GridTile(Icons.Rounded.PhotoLibrary, Tint.FAMILY, "Gallery", "Any shape, kept whole") { close { state.platform.pickPicture { f -> use(f?.bytes) } } },
        ))
    }
    if (linking) ContactPicker(contacts, p.name, make = { name, number ->
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val phone = number.trim().takeIf { it.isNotEmpty() }?.let { Phones.normalize(it, state.settings.state.value.contactCountry) }
        state.vault.saveContact(ContactItem(first = if (words.size > 1) words.dropLast(1).joinToString(" ") else words.firstOrNull().orEmpty(), last = if (words.size > 1) words.last() else "",
            phones = listOfNotNull(phone?.let { Labeled(it, "Mobile") }), birthday = born.takeIf { it.known && it.month > 0 && it.day > 0 }?.let { ContactDate(it.month, it.day, it.year) }))
    }, onDismiss = { linking = false }, onUnlink = if (p.contactId.isNotBlank()) { { p = p.copy(contactId = ""); linking = false } } else null) { c ->
        linking = false
        var next = p.copy(contactId = c.id, known = true, name = p.name.ifBlank { c.name })
        val b = c.birthday
        if (!born.known && b != null && b.valid) {
            if (b.year > 0) { bornDay = "${b.day.toString().padStart(2, '0')}/${b.month.toString().padStart(2, '0')}/${b.year}"; bornMode = "day" }
        }
        if (next.photos.isEmpty()) c.photo?.let { ph -> next = next.copy(photos = listOf(FamilyPhoto(id = "c" + c.id, image = ph))) }
        p = next
    }
    if (confirm && existing != null) TakeOut(state, existing, people, onCancel = { confirm = false }) { confirm = false; state.pop() }
}

@Composable
private fun GenderButton(value: String, icon: ImageVector, label: String, current: String, onPick: (String) -> Unit) {
    val on = current == value
    val colour = genderColour(value)
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (on) colour else colour.copy(alpha = 0.12f))
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick(if (on) "" else value) },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label + if (on) " (picked)" else "", Modifier.size(24.dp), tint = if (on) Color.White else colour) }
}

/** A number set with − and +, and typed too when [typed]. */
@Composable
private fun Stepper(icon: ImageVector, title: String, detail: String, value: Int, least: Int, typed: Boolean = false, onChange: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TintTile(icon, Tint.FAMILY, 36.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        StepButton(Icons.Rounded.Remove, "Less") { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onChange(max(least, value - 1)) }
        Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
            val look = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Tint.FAMILY.ink)
            if (value <= 0) Text("–", style = look.copy(color = MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth())
            if (typed) BareField(if (value > 0) value.toString() else "", { v -> onChange(v.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0) }, "",
                Modifier.fillMaxWidth(), style = look, keyboardType = KeyboardType.Number)
            else if (value > 0) Text("$value", style = look, modifier = Modifier.fillMaxWidth())
        }
        StepButton(Icons.Rounded.Add, "More") { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onChange(value + 1) }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Tint.FAMILY.soft)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp), tint = Tint.FAMILY.ink) }
}

@Composable
private fun ContactPicker(contacts: List<ContactItem>, suggest: String, make: (name: String, number: String) -> ContactItem, onDismiss: () -> Unit, onUnlink: (() -> Unit)?, onPick: (ContactItem) -> Unit) {
    var find by remember { mutableStateOf("") }
    var making by remember { mutableStateOf(contacts.isEmpty()) }
    var newName by remember { mutableStateOf(suggest) }
    var newNumber by remember { mutableStateOf("") }
    KitSheet(if (making) "New contact" else "Link a contact", Tint.CONTACT, if (making) Icons.Rounded.PersonAdd else Icons.Rounded.Contacts, onDismiss, subtitle = if (making) "Saved to the vault and linked" else "${contacts.size} contacts") { close ->
        if (making) {
            Group {
                row { FormField(Icons.Rounded.Badge, Tint.CONTACT, "Name", newName, { newName = it }, capitalize = true) }
                row { FormField(Icons.Rounded.Smartphone, Tint.CONTACT, "Number", newNumber, { v -> newNumber = v.filter { it.isDigit() || it in "+ -" } }, "+91 98765 43210", keyboardType = KeyboardType.Phone, imeAction = androidx.compose.ui.text.input.ImeAction.Done) }
            }
            Spacer(Modifier.height(12.dp))
            MainButton("Save and link", Modifier.fillMaxWidth(), enabled = newName.isNotBlank()) { val c = make(newName, newNumber); close { onPick(c) } }
            if (contacts.isNotEmpty()) TextButton({ making = false }, Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("Pick one instead", fontWeight = FontWeight.Bold) }
        } else {
            Group { row { LinkRow(Icons.Rounded.PersonAdd, Tint.CONTACT, "New contact", find.trim().ifBlank { suggest }.ifBlank { null }) { newName = find.trim().ifBlank { suggest }; making = true } } }
            Spacer(Modifier.height(8.dp))

            SearchField(find, "Find a person", { find = it }, Modifier.padding(bottom = 8.dp))
            val q = find.trim().lowercase()
            val shown = contacts.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.phones.any { ph -> ph.value.contains(q) } }.sortedBy { it.name.lowercase() }.take(60)
            Group {
                shown.forEach { c ->
                    row {
                        Row(Modifier.fillMaxWidth().clickable { close { onPick(c) } }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ContactAvatar(c, 40.dp)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                c.phones.firstOrNull()?.let { Text(Phones.pretty(it.value), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
        }
        if (onUnlink != null) TextButton({ close { onUnlink() } }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Unlink the contact", color = Tint.DANGER.color, fontWeight = FontWeight.Bold) }
    }
}

// ---- elsewhere in the app ----

/** The Vault tab's way in: the tree, how many are in it. */
@Composable
fun YggdrasilBar(state: AppState) {
    val people by state.vault.family.collectAsState()
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(22.dp)).background(cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.push(Screen.Yggdrasil()) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(Icons.Rounded.AccountTree, Tint.FAMILY, 42.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text("Yggdrasil", style = MaterialTheme.typography.titleMedium, maxLines = 1)
            val known = people.count { it.known }
            Text(if (people.isEmpty()) "Your family tree · start with you" else "$known ${if (known == 1) "person" else "people"}" + (people.size - known).let { if (it > 0) " · $it not known yet" else "" },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

/** On a contact's page: who they are in the tree, and the way to them there. */
@Composable
fun InTheTree(state: AppState, contactId: String) {
    val people by state.vault.family.collectAsState()
    val p = people.firstOrNull { it.contactId == contactId } ?: return
    val words = rememberTreeWords(state, people)
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(Tint.FAMILY.soft)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.push(Screen.Yggdrasil(p.id)) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Tint.FAMILY.solid), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.AccountTree, null, Modifier.size(22.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("In the family tree", style = MaterialTheme.typography.labelMedium, color = Tint.FAMILY.ink)
            Text(words.of(p).ifBlank { p.shown }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("Show in tree", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Tint.FAMILY.ink)
        Icon(Icons.Rounded.ChevronRight, null, tint = Tint.FAMILY.ink)
    }
}
