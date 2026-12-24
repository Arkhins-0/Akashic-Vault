package com.arkhins.akashic.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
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
import com.arkhins.akashic.vault.FamilyFiles
import com.arkhins.akashic.vault.FamilyCheck
import androidx.compose.ui.text.input.ImeAction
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
import com.arkhins.akashic.vault.TreeArea
import com.arkhins.akashic.vault.TreeLook
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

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
internal fun rememberPicture(photo: FamilyPhoto?): ImageBitmap? =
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
internal class TreeWords(val index: Family.Index, val rels: Map<String, Relation?>, val words: String, val eyes: String? = null, val joined: Family.Joined = Family.Joined(index.people)) {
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
    // Relations are worked out with everyone counted once: your mother's parents in her family's tree are your grandparents.
    val joined = remember(people) { Family.Joined(people) }
    val rels = remember(joined) { people.associate { it.id to joined.relation(it.id) } }
    return remember(index, rels, settings.familyWords, eyes) { TreeWords(index, rels, settings.familyWords, eyes, joined) }
}

// ---- the map's drawing: lines under, people over ----

/** Each tree's colour, yours first. */
private val TREE_TINTS = listOf(Tint.FAMILY, Tint.RECOVERY, Tint.CLOUD, Tint.LOGIN, Tint.CARD, Tint.BANK)

/** A tree's colour: the one picked for it, else the next in the order the trees were started. */
internal fun treeTintOf(tree: String, trees: List<String>, looks: Map<String, TreeLook>): Tint =
    looks[tree]?.tint?.let { n -> TREE_PALETTE.firstOrNull { it.name == n } } ?: TREE_TINTS[trees.indexOf(tree).coerceAtLeast(0) % TREE_TINTS.size]

/** The line between someone in one tree and the same person in another: faint in the back until it's needed. */
private class TreeLink(val a: String, val b: String, val colour: Color, val on: Boolean)

/** The colours a tree can be given by hand. */
internal val TREE_PALETTE = listOf(Tint.FAMILY, Tint.RECOVERY, Tint.CLOUD, Tint.LOGIN, Tint.CARD, Tint.BANK, Tint.KEYSTORE, Tint.ENV, Tint.CODE, Tint.PROJECT, Tint.ID, Tint.PASSCODE)

/** A tree's name on a tab at the top-left of its ground, in its colour. */
private class TreeLabel(val tree: String, val name: String, val tint: Tint, val x: Float, val y: Float, val area: TreeArea)

/**
 * A tree picked up by its tab: which one, and how far it has been dragged, in dp. The map shows its ground's outline
 * there until it's dropped; the tree itself is put there once, on the drop.
 */
internal class TreeMover {
    var tree by mutableStateOf<String?>(null)
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
    /** Set by the page each time it's drawn, so a drag in progress always reaches the map as it is now. */
    var onLift: () -> Unit = {}
    var onDrop: (tree: String, dx: Float, dy: Float) -> Unit = { _, _, _ -> }
    var onEnd: () -> Unit = {}
}

/** How much larger a tree's tab is drawn when the map is far out, so it still reads and can be held: never wider than its ground. */
private fun tabScale(zoom: Float, room: Float, width: Float): Float =
    min((1f / zoom.coerceAtLeast(0.05f)).coerceIn(1f, 2.6f), max(1f, room / width.coerceAtLeast(1f)))

/**
 * The whole tree at its own size, in dp. [dim] fades people out of a chosen side; [focus] rings one person in
 * amber; your own line is drawn in green.
 */
@Composable
private fun FamilyPlan(
    map: FamilyMap, words: TreeWords, line: Set<String>, focus: String?, dim: (String) -> Float,
    onBond: ((String, String) -> Unit)? = null,
    links: List<TreeLink> = emptyList(), labels: List<TreeLabel> = emptyList(), discs: Map<String, Color> = emptyMap(),
    onLabel: ((String) -> Unit)? = null,
    /** With it, a tree's tab can be held and dragged. [zoom] is how large the map is drawn now. */
    mover: TreeMover? = null, zoom: () -> Float = { 1f },
    onHold: ((FamilyPerson) -> Unit)? = null,
    beside: Map<String, List<FamilyPerson>> = emptyMap(), dots: Set<String> = emptySet(), onBeside: ((String) -> Unit)? = null,
    onTap: (FamilyPerson) -> Unit,
) {
    val today = remember { ymd() }
    val green = Tint.CONTACT.color
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val amber = Tint.FAMILY.color
    val me = words.index.people.firstOrNull { it.me }?.id
    // A clear line between trees flows, so the eye follows it from one to the other.
    val phase = if (links.any { it.on }) rememberInfiniteTransition().animateFloat(0f, 13f, infiniteRepeatable(tween(1000, easing = LinearEasing))).value else 0f
    // Each tree's ground: a soft field of its colour behind it, so two trees read apart wherever they stand.
    val grounds = labels.map { FamilyLayout.ground(it.area) to it.tint.color }
    val haptics = LocalHapticFeedback.current
    Box(Modifier.requiredSize(map.width.dp, map.height.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val d = density
            val cell = FamilyLayout.CELL
            val photo = FamilyLayout.PHOTO
            grounds.forEach { (g, colour) ->
                val at = Offset(g.x0 * d, g.y0 * d)
                val size = Size(g.width * d, g.height * d)
                val round = CornerRadius(26.dp.toPx())
                drawRoundRect(colour.copy(alpha = 0.075f), at, size, round)
                drawRoundRect(colour.copy(alpha = 0.38f), at, size, round, style = Stroke(1.5.dp.toPx()))
            }
            // Straight across, behind the pictures, sagging a little so it never lies on a couple's line.
            links.forEachIndexed { i, l ->
                val sa = map.spots[l.a] ?: return@forEachIndexed
                val sb = map.spots[l.b] ?: return@forEachIndexed
                val ax = sa.x + cell / 2; val ay = sa.y + photo / 2; val bx = sb.x + cell / 2; val by = sb.y + photo / 2
                val third = (bx - ax) / 3
                val sag = 60f + 22f * (i % 3)
                val fall = by - ay
                val way = Path().apply {
                    moveTo(ax * d, ay * d)
                    // Level with each other, it sags between them; one well above the other, it runs down in one sweep.
                    if (abs(fall) < FamilyLayout.ROW / 2) cubicTo((ax + third) * d, (ay + sag) * d, (bx - third) * d, (by + sag) * d, bx * d, by * d)
                    else cubicTo((ax + third / 2) * d, (ay + fall / 2) * d, (bx - third / 2) * d, (by - fall / 2) * d, bx * d, by * d)
                }
                val dash = floatArrayOf(7.dp.toPx(), 6.dp.toPx())
                drawPath(way, l.colour.copy(alpha = if (l.on) 1f else 0.22f),
                    style = Stroke((if (l.on) 2.8f else 2f).dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(dash, if (l.on) -phase.dp.toPx() else 0f)))
            }
            val pen = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            // One path for each colour and fade, drawn once: lines that share a stretch don't double up darker.
            val paths = mutableMapOf<Pair<Boolean, Float>, Path>()
            val joins = mutableListOf<Triple<Offset, Boolean, Float>>()
            // The faint lines from a parent to a child who lives with the other one.
            val aways = mutableMapOf<Float, Path>()
            fun path(mine: Boolean, fade: Float) = paths.getOrPut(mine to fade) { Path() }
            /** Through [pts] corner by corner, the turns rounded, with a small step over each line crossed ([hops], stretch by stretch). */
            fun trace(to: Path, pts: List<Pair<Float, Float>>, hops: List<List<Float>> = emptyList()) {
                val hop = FamilyLayout.HOP
                to.moveTo(pts[0].first * d, pts[0].second * d)
                for (i in 0 until pts.size - 1) {
                    val (ax, ay) = pts[i]
                    val (bx, by) = pts[i + 1]
                    val ux = sign(bx - ax); val uy = sign(by - ay)
                    for (h in hops.getOrNull(i).orEmpty()) {
                        val hx = if (uy == 0f) h else ax
                        val hy = if (uy == 0f) ay else h
                        to.lineTo((hx - ux * hop) * d, (hy - uy * hop) * d)
                        to.arcTo(Rect(Offset(hx * d, hy * d), hop * d), if (uy == 0f) (if (ux > 0) 180f else 0f) else (if (uy > 0) 270f else 90f), if (ux + uy > 0) 180f else -180f, false)
                    }
                    val next = pts.getOrNull(i + 2)
                    if (next == null) { to.lineTo(bx * d, by * d); continue }
                    val r = minOf(10f, (abs(bx - ax) + abs(by - ay)) / 2, (abs(next.first - bx) + abs(next.second - by)) / 2)
                    to.lineTo((bx - ux * r) * d, (by - uy * r) * d)
                    to.quadraticTo(bx * d, by * d, (bx + sign(next.first - bx) * r) * d, (by + sign(next.second - by) * r) * d)
                }
            }
            for ((a, b) in map.couples) {
                val sa = map.spots[a] ?: continue
                val sb = map.spots[b] ?: continue
                val fade = min(dim(a), dim(b))
                val to = path(a in line && b in line, fade)
                if (abs(sb.x - sa.x) <= FamilyLayout.STEP + 1) {
                    val y = (sa.y + photo / 2) * d
                    val x1 = (sa.x + cell / 2 + photo / 2 + 6) * d
                    val x2 = (sb.x + cell / 2 - photo / 2 - 6) * d
                    to.moveTo(x1, y)
                    to.lineTo(x2, y)
                    // Only one of them is on the way, down to a child of both: their half, to where the children hang.
                    if ((a in line) != (b in line) && words.index.childrenOf(a).any { it.id in line && b in it.parents }) {
                        val mid = ((sa.x + sb.x) / 2 + cell / 2) * d
                        val half = path(true, fade)
                        half.moveTo(if (a in line) x1 else mid, y)
                        half.lineTo(if (a in line) mid else x2, y)
                    }
                }
            }
            for (bus in map.buses) {
                val ps = bus.parents.mapNotNull { id -> map.spots[id]?.let { id to it } }
                val kids = bus.kids.mapNotNull { id -> map.spots[id]?.let { id to it } }
                if (ps.isEmpty() || kids.isEmpty()) continue
                val parentsMine = ps.any { it.first in line }
                val fade = (ps.map { dim(it.first) } + kids.map { dim(it.first) }).max()
                // A couple's children hang from the middle of their line; one parent's from under their name.
                val trunks = FamilyLayout.trunks(bus, map.spots)
                for (from in trunks) for ((id, s) in kids) {
                    val way = FamilyLayout.drop(bus, from, id, s)
                    trace(path(false, fade), way)
                    if (parentsMine && id in line) trace(path(true, fade), way)
                }
                if (FamilyLayout.dotted(bus, map.spots)) joins += Triple(Offset(trunks[0].first * d, trunks[0].second * d), parentsMine && kids.any { it.first in line }, fade)
                for ((kid, parent) in bus.away) {
                    val k = map.spots[kid] ?: continue
                    val a = map.spots[parent] ?: continue
                    trace(aways.getOrPut(min(dim(kid), dim(parent))) { Path() }, FamilyLayout.drop(bus.copy(via = emptyMap()), (a.x + cell / 2) to (a.y + photo + 52), kid, k))
                }
            }
            // The marriage lines that go round: their own colour, so they read apart from the families' lines they cross.
            val rounds = mutableMapOf<Triple<Boolean, Float, Boolean>, Path>()
            for (w in map.wires) {
                val ended = words.index.ended(w.a, w.b)
                trace(rounds.getOrPut(Triple(w.a in line && w.b in line, min(dim(w.a), dim(w.b)), ended)) { Path() }, w.points, w.hops)
            }
            val dashes = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
            aways.forEach { (fade, p) -> drawPath(p, grey.copy(alpha = 0.3f * fade), style = dashes) }
            fun ink(mine: Boolean, fade: Float) = if (mine) green.copy(alpha = fade) else grey.copy(alpha = 0.4f * fade)
            paths.entries.sortedBy { it.key.first }.forEach { (k, p) -> drawPath(p, ink(k.first, k.second), style = pen) }
            val broken = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
            rounds.entries.sortedBy { it.key.first }.forEach { (k, p) -> drawPath(p, if (k.first) green.copy(alpha = k.second) else amber.copy(alpha = 0.85f * k.second), style = if (k.third) broken else pen) }
            joins.sortedBy { it.second }.forEach { (at, mine, fade) -> drawCircle(if (mine) green.copy(alpha = fade) else grey.copy(alpha = 0.75f * fade), 3.5.dp.toPx(), at) }
        }
        // A marriage that ended, or two living apart: a small mark on their line, which opens what's said about it.
        for ((a, b) in map.couples) {
            val m = words.index.marriage(a, b)
            if (!m.apart) continue
            val sa = map.spots[a] ?: continue
            val sb = map.spots[b] ?: continue
            if (!FamilyLayout.beside(sa, sb)) continue
            val cx = (sa.x + sb.x) / 2 + FamilyLayout.CELL / 2
            val cy = sa.y + FamilyLayout.PHOTO / 2
            val fade = min(dim(a), dim(b))
            BondBadge(m, Modifier.offset((cx - 11).dp, (cy - 11).dp).graphicsLayer { alpha = fade }, onBond?.let { open -> { open(a, b) } })
        }
        for (w in map.wires) {
            val m = words.index.marriage(w.a, w.b)
            if (!m.apart) continue
            val fade = min(dim(w.a), dim(w.b))
            BondBadge(m, Modifier.offset((w.mark.first - 11).dp, (w.mark.second - 11).dp).graphicsLayer { alpha = fade }, onBond?.let { open -> { open(w.a, w.b) } })
        }
        labels.forEach { l ->
            val room = l.area.x1 - l.area.x0 - 2 * FamilyLayout.PAD
            Row(
                Modifier.offset(l.x.dp, l.y.dp).widthIn(max = room.dp)
                    // Far out, the tab is drawn larger from its foot, so its name still reads and it can still be held.
                    .graphicsLayer { val k = tabScale(zoom(), room * density, size.width); scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 1f) }
                    .clip(RoundedCornerShape(10.dp)).background(l.tint.soft)
                    .pointerInput(l.tree, mover) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val held = if (mover != null) awaitLongPressOrCancellation(down.id) else null
                            if (held == null) {
                                // Let go where it was pressed: a tap opens the tree's sheet. With no drag to wait for, the up is waited for here.
                                var up = mover != null && currentEvent.changes.all { it.changedToUpIgnoreConsumed() }
                                if (mover == null) {
                                    var gone = false
                                    while (!up && !gone) {
                                        val e = awaitPointerEvent()
                                        if (e.changes.any { it.isConsumed }) gone = true else if (e.changes.all { it.changedToUpIgnoreConsumed() }) up = true
                                    }
                                }
                                if (up) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onLabel?.invoke(l.tree) }
                                return@awaitEachGesture
                            }
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            mover!!.dx = 0f; mover.dy = 0f; mover.tree = l.tree
                            mover.onLift()
                            val k = tabScale(zoom(), room * density, size.width.toFloat())
                            val dropped = drag(held.id) { c ->
                                val by = c.positionChange()
                                mover.dx += by.x * k / density
                                mover.dy += by.y * k / density
                                c.consume()
                            }
                            val t = mover.tree
                            mover.tree = null
                            mover.onEnd()
                            if (dropped && t != null) mover.onDrop(t, mover.dx, mover.dy)
                        }
                    }
                    .padding(start = if (mover != null) 3.dp else 9.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (mover != null) Icon(Icons.Rounded.DragIndicator, null, Modifier.size(17.dp), tint = l.tint.ink.copy(alpha = 0.7f))
                else Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(l.tint.color))
                Text(l.name, color = l.tint.ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = if (mover != null) 2.dp else 6.dp))
            }
        }
        if (mover != null) TreeGhost(mover, labels)
        map.spots.forEach { (id, s) ->
            val p = words.index.byId[id] ?: return@forEach
            val above = orderTag(p)?.takeIf { p.parents.any { it in map.spots } } ?: Family.marriageTag(words.index, p) ?: orderTag(p)
            PersonNode(p, s, words.of(p), Family.tag(p, today), above, ring = when (id) { focus -> Color(0xFFF59E0B); me -> green; else -> null }, mine = id in line, fade = dim(id), other = discs[id], onHold = onHold?.let { hold -> { hold(p) } }) { onTap(p) }
            // A tag picked at the top: a small rose dot on everyone who has it.
            if (id in dots) Box(
                Modifier.offset((s.x + (FamilyLayout.CELL + FamilyLayout.PHOTO) / 2 - 12).dp, (s.y + FamilyLayout.PHOTO - 14).dp).size(14.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background).padding(2.dp).clip(CircleShape).background(Tint.PROJECT.color),
            )
            beside[id]?.let { list -> TieCluster(p, s.x, s.y, list, dim(id)) { onBeside?.invoke(id) } }
        }
    }
}

/** A tree being moved: its ground's outline under the finger. Drawn on its own, so the people on the map aren't drawn again as it moves. */
@Composable
private fun TreeGhost(mover: TreeMover, labels: List<TreeLabel>) {
    val l = mover.tree?.let { t -> labels.firstOrNull { it.tree == t } } ?: return
    val g = FamilyLayout.ground(l.area)
    Box(
        Modifier.offset(g.x0.dp, g.y0.dp).size(g.width.dp, g.height.dp)
            .graphicsLayer { translationX = mover.dx * density; translationY = mover.dy * density }
            .clip(RoundedCornerShape(26.dp)).background(l.tint.color.copy(alpha = 0.22f)).border(2.5.dp, l.tint.color, RoundedCornerShape(26.dp)),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonNode(p: FamilyPerson, s: FamilySpot, relation: String, tag: String, above: String?, ring: Color?, mine: Boolean, fade: Float, other: Color? = null, onHold: (() -> Unit)? = null, onTap: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val look = tagLook()
    // A faded person is drawn into a layer of their own, and a layer cuts off what's drawn outside it: the tag and the
    // link sign above the photo, the ring round it. So the layer is a margin larger than the person all the way round.
    val margin = 24f
    Box(Modifier.offset((s.x - margin).dp, (s.y - margin).dp).graphicsLayer { alpha = fade }.padding(margin.dp).width(FamilyLayout.CELL.dp)) {
        Column(
            Modifier.fillMaxWidth().combinedClickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onLongClick = onHold) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTap() },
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
        // Also in another tree: a link sign on the photo's corner, in that tree's colour.
        if (other != null) Box(
            Modifier.offset(x = ((FamilyLayout.CELL + FamilyLayout.PHOTO) / 2 - 15).dp, y = (-8).dp).size(24.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.background).padding(2.5.dp).clip(CircleShape).background(other),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Link, null, Modifier.size(13.dp), tint = Color.White) }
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

internal data class TreeCam(val x: Float, val y: Float, val k: Float)

/** Holds where the map is looked at from, and glides it. Kept while another page is on top, so coming back finds it as left. */
internal class Viewport {
    lateinit var scope: kotlinx.coroutines.CoroutineScope
    var cam by mutableStateOf(TreeCam(0f, 0f, 1f))
    /** Placed by the page once; a page coming back keeps where it was. */
    var placed = false
    /** A tree is being dragged by its tab: the map itself stays where it is. */
    var held = false
    companion object {
        val Keep = androidx.compose.runtime.saveable.Saver<Viewport, ArrayList<Float>>(
            save = { arrayListOf(it.cam.x, it.cam.y, it.cam.k, if (it.placed) 1f else 0f) },
            restore = { v -> Viewport().apply { cam = TreeCam(v[0], v[1], v[2]); placed = v[3] > 0f } },
        )
    }
    /** As far out as the map goes: set by the page, so a big tree can always be seen whole with room round it. */
    var least = 0.15f
    fun clampK(k: Float) = k.coerceIn(least, 2.4f)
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

/** What the map does when the tree next changes under it. */
private class MapAfter {
    /** A tree to keep exactly where it is on the screen. */
    var still: String? = null
    /** Show the whole of it. */
    var all = false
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
                        if (view.held) continue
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
    val saved by state.vault.family.collectAsState()
    // Someone in a second tree shows what's said about them in their first: their photos, their dates.
    val people = remember(saved) { Family.withTwins(saved) }
    // Put right whatever an older version, or two devices at once, left out of order. A few goes at most.
    var mended by remember { mutableStateOf(0) }
    LaunchedEffect(saved) {
        if (saved.isEmpty() || mended >= 3) return@LaunchedEffect
        runCatching {
            val tidy = FamilyEdits.tidy(saved, null, { state.vault.newFamilyId() }, nowMillis())
            if (tidy != saved) { mended++; state.vault.setFamily(tidy) }
        }
    }
    if (people.isEmpty()) { YggdrasilEmpty(state); return }
    // Each tree's own name, colour and place, kept in the vault so every device shows the same.
    val prefs by state.vault.prefs.collectAsState()
    // Who's kept off the map: one as a "?", a line left out, a tree hidden whole. Only the view; edits use [people].
    val hiddenTrees = remember(prefs.trees) { prefs.trees.filter { it.hidden && it.tree.isNotEmpty() }.map { it.tree }.toSet() }
    val hidden = remember(people, hiddenTrees) { Family.hidden(people, hiddenTrees) }
    val shownPeople = remember(people, hidden) { Family.visible(people, hidden) }
    // Whose eyes the tree is seen through: yours, or someone picked. Only the view changes, never what's saved.
    var asId by rememberSaveable { mutableStateOf<String?>(null) }
    val eyes = people.firstOrNull { it.id == asId && !it.me }
    val seen = remember(shownPeople, eyes?.id) { if (eyes == null) shownPeople else shownPeople.map { it.copy(me = it.id == eyes.id) } }
    // Friends and partners stand beside the tree, never in its rows.
    val kinSeen = remember(seen) { seen.filter { it.kin } }
    val ties = remember(shownPeople) { shownPeople.filter { !it.kin } }
    val words = rememberTreeWords(state, kinSeen, eyes?.id)
    val looks = remember(prefs.trees) { prefs.trees.associateBy { it.tree } }
    val placedAt = remember(prefs.trees) { prefs.trees.filter { it.placed }.associate { it.tree to (it.x to it.y) } }
    val map = remember(kinSeen, placedAt) { FamilyLayout.layTrees(kinSeen, placedAt) }
    val line = remember(words.index) { Family.myLine(words.index) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val view = rememberSaveable(saver = Viewport.Keep) { Viewport() }
    view.scope = scope
    var side by rememberSaveable { mutableStateOf<FamilySide?>(null) }
    var open by rememberSaveable { mutableStateOf(focus.takeIf { id -> people.any { it.id == id } }) }
    var adding by remember { mutableStateOf<String?>(null) }
    // Whose family is being picked out to go to their own tree.
    var moving by remember { mutableStateOf<String?>(null) }
    // A tree whose label was tapped, and a person being said to be someone in another tree.
    var treeOpen by remember { mutableStateOf<String?>(null) }
    var linking by remember { mutableStateOf<String?>(null) }
    var finding by remember { mutableStateOf(find) }
    var sharing by remember { mutableStateOf(false) }
    // The ⋯ menu, the check-up, the circles; layers of friends and work, and a tag picked out.
    var more by remember { mutableStateOf(false) }
    var checking by rememberSaveable { mutableStateOf(false) }
    // The check-up's list, and one of it shown on the map with its question at the foot. Back is the list again, where
    // it was left; kept while their page is open, so coming back from it lands here too.
    var checkKindId by rememberSaveable { mutableStateOf<String?>(null) }
    val checkKind = checkKindId?.let { FamilyCheck.Kind.of(it) }
    var checkOne by rememberSaveable { mutableStateOf<String?>(null) }
    val checkScroll = rememberSaveable(checkKindId, saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }
    var checkPx by remember { mutableFloatStateOf(0f) }
    var circles by rememberSaveable { mutableStateOf(false) }
    // Who's picked on the circles, and whether the open person's page was reached from there.
    var circlePick by rememberSaveable { mutableStateOf<String?>(null) }
    var fromCircles by rememberSaveable { mutableStateOf(false) }
    var showFriends by rememberSaveable { mutableStateOf(true) }
    var showWork by rememberSaveable { mutableStateOf(true) }
    var tagOn by rememberSaveable { mutableStateOf<String?>(null) }
    var tieOpen by remember { mutableStateOf<String?>(null) }
    var besideOf by remember { mutableStateOf<String?>(null) }
    val gaps = rememberGaps(state, saved)
    val tags = remember(people) { people.flatMap { it.tags }.distinct().sorted() }
    val beside = remember(ties, showFriends, showWork, people) {
        // Someone's friends stand beside them in every tree they're in; with nobody named, beside you.
        val meId = people.firstOrNull { it.me }?.id
        ties.filter { if (tieAtWork(it.tie)) showWork else showFriends }
            .groupBy { it.tieOf.ifEmpty { meId.orEmpty() } }
            .let { by -> by + people.filter { it.sameAs.isNotEmpty() && it.sameAs in by }.associate { it.id to by.getValue(it.sameAs) } }
    }
    val dots = remember(tagOn, people) { tagOn?.let { t -> people.filter { t in it.tags }.flatMap { listOf(it.id) + people.filter { c -> c.sameAs == it.id }.map { c -> c.id } }.toSet() }.orEmpty() }
    val me = eyes ?: people.firstOrNull { it.me }
    val barH = LocalBar.current?.shownHeight ?: 0f
    val found = remember { FindState() }
    // People picked out by the search, shown bright on the map while the rest fade.
    var marked by remember { mutableStateOf<Set<String>?>(null) }
    var bond by remember { mutableStateOf<Pair<String, String>?>(null) }
    // The people opened before this one, the last on top, for the panel's back.
    var history by rememberSaveable { mutableStateOf(listOf<String>()) }
    fun show(id: String) {
        val now = open
        if (now != null && now != id) history = (history.filter { it != id } + now).takeLast(40)
        open = id
    }
    // How much of the screen the person's panel takes at rest, so the one picked sits in the middle of what's left.
    var peekPx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(open) { if (open == null) { history = emptyList(); peekPx = 0f; fromCircles = false } }
    // The way from you to the one picked is drawn in green; with nobody picked, your own line.
    val lit = remember(words.index, line, open) {
        val o = open
        if (o == null || words.index.byId[o]?.me == true) line else words.joined.way(o)
    }
    // ---- several trees: their names and colours, and the lines between them ----
    val settings by state.settings.state.collectAsState()
    val trees = remember(people) { Family.trees(people) }
    val byId = remember(people) { people.associateBy { it.id } }
    fun treeTint(t: String): Tint = treeTintOf(t, trees, looks)
    /** The name the app gives a tree: what its first person is to you, or their name. */
    fun treeAuto(t: String): String {
        if (t.isEmpty()) return "Your family"
        val root = byId[t] ?: return "Another family"
        val r = words.rels[t]
        val word = (if (settings.familyWords == "ta") r?.ta else r?.en)?.takeIf { it.isNotBlank() && r?.steps?.isNotEmpty() == true }
        return (word ?: root.shown) + "'s family"
    }
    fun treeName(t: String): String = looks[t]?.name?.takeIf { it.isNotBlank() } ?: treeAuto(t)
    /** Writes the trees' looks as [change] leaves them; a tree no longer there, or one with nothing of its own, is dropped. */
    fun saveLooks(change: (Map<String, TreeLook>) -> Map<String, TreeLook>) {
        state.vault.savePrefs(prefs.copy(trees = TreeLook.changed(prefs.trees, trees, change)))
    }
    // What the map does when it next changes: hold one tree still on the screen, or show all of it.
    val after = remember { MapAfter() }
    val mover = remember { TreeMover() }
    val twin = remember(open, people) { open?.let { o -> byId[o]?.let { Family.twinOf(byId, it) } } }
    val links = remember(people, lit, open, trees) {
        if (trees.size < 2) emptyList() else people.filter { it.sameAs.isNotEmpty() && it.sameAs in byId && it.id in map.spots && it.sameAs in map.spots }.map { c ->
            val openHere = open == c.id || open == c.sameAs
            // Clear when one of them is open, or the green way crosses here from one tree into the other.
            val crosses = c.id in lit && c.sameAs in lit && lit.any { it != c.id && byId[it]?.tree == c.tree } && lit.any { it != c.sameAs && byId[it]?.tree == byId[c.sameAs]?.tree }
            TreeLink(c.sameAs, c.id, Color.Unspecified, openHere || crosses)
        }
    }
    val green = Tint.CONTACT.color
    val linkLines = links.map { l -> TreeLink(l.a, l.b, if (l.on && l.a in lit && l.b in lit && open != l.a && open != l.b) green else treeTint(byId[l.b]?.tree.orEmpty()).color, l.on) }
    val labels = trees.mapNotNull { t ->
        val a = map.areas[t] ?: return@mapNotNull null
        TreeLabel(t, treeName(t), treeTint(t), a.x0 + FamilyLayout.PAD, a.y0 - FamilyLayout.TAG - 34, a)
    }
    val discColours = TREE_TINTS.associateWith { it.color }
    val discs = if (trees.size < 2) emptyMap() else people.mapNotNull { p -> Family.twinOf(byId, p)?.let { o -> p.id to discColours.getValue(treeTint(o.tree)) } }.toMap()
    // The floating bar steps aside while a person is open: the panel sits at the foot.
    val bar = LocalBar.current
    if ((open != null || checkOne != null) && bar != null) DisposableEffect(bar) { bar.forms++; onDispose { bar.forms-- } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = density.density
        val vw = with(density) { maxWidth.toPx() }
        val vh = with(density) { maxHeight.toPx() }
        val top = with(density) { (WindowInsets.statusBars.getTop(this) + 132.dp.roundToPx()).toFloat() }
        fun centreOn(id: String?, k: Float = 1f): TreeCam {
            val s = id?.let { map.spots[it] } ?: return TreeCam((vw - map.width * k * d) / 2, top, k)
            return TreeCam(vw / 2 - (s.x + FamilyLayout.CELL / 2) * k * d, top + (vh - top) * 0.38f - (s.y + FamilyLayout.PHOTO / 2) * k * d, k)
        }
        /** [id] in the middle of the map that shows between the header and the person's panel. */
        fun centreAbove(id: String, k: Float): TreeCam? {
            val s = map.spots[id] ?: return null
            val floor = (vh - peekPx).coerceAtLeast(top + 140 * d)
            return TreeCam(vw / 2 - (s.x + FamilyLayout.CELL / 2) * k * d, top + (floor - top) / 2 - (s.y + FamilyLayout.PHOTO / 2) * k * d, k)
        }
        // Back from their page with them still open: the map isn't moved under the user.
        var settle by remember { mutableStateOf(view.placed) }
        LaunchedEffect(open, peekPx) {
            val id = open ?: run { settle = false; return@LaunchedEffect }
            if (peekPx > 0f) {
                if (settle) { settle = false; return@LaunchedEffect }
                centreAbove(id, max(view.cam.k, 0.9f))?.let { view.glide(it) }
            }
        }
        val foot = barH + with(density) { 92.dp.toPx() }
        /** The whole tree in view, when it fits at a size that still reads. */
        fun whole(): TreeCam? {
            val k = min(1f, min((vw - 20 * d) / (map.width * d), (vh - top - foot) / (map.height * d)))
            if (k < 0.62f) return null
            return TreeCam((vw - map.width * k * d) / 2, top + ((vh - top - foot) - map.height * k * d).coerceAtLeast(0f) * 0.3f, k)
        }
        // Out far enough to see the whole tree with room round it, however big it grows.
        view.least = (min((vw - 20 * d) / (map.width * d), (vh - top - foot) / (map.height * d)) * 0.6f).coerceIn(0.02f, 0.15f)
        /** All of it in view, as small as it has to be. */
        fun everything(): TreeCam {
            val k = view.clampK(min((vw - 20 * d) / (map.width * d), (vh - top - foot) / (map.height * d)))
            return TreeCam((vw - map.width * k * d) / 2, top, k)
        }
        var seen by remember { mutableStateOf<FamilyMap?>(null) }
        LaunchedEffect(vw, vh, map) {
            val was = seen
            seen = map
            val still = after.still
            val showAll = after.all
            after.still = null; after.all = false
            // Back from a person's page: the map stays where it was left.
            if (was == null) { if (!view.placed) view.cam = (if (open == null) whole() else null) ?: centreOn(open ?: me?.id); view.placed = true }
            else if (was !== map && showAll) view.glide(everything())
            else if (was !== map && still != null && was.areas[still] != null && map.areas[still] != null) {
                // A tree was dropped somewhere: the others stay under the finger's eye, exactly where they were.
                val a = was.areas.getValue(still); val b = map.areas.getValue(still)
                view.cam = view.cam.copy(x = view.cam.x + (a.x0 - b.x0) * view.cam.k * d, y = view.cam.y + (a.y0 - b.y0) * view.cam.k * d)
            }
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

        // Who the check-up is on (both, for a pair), bright in every tree they stand in.
        val checkIds = checkOne?.split('|')?.toSet()?.let { ids -> ids + people.filter { it.sameAs in ids }.map { it.id } }
        val only = checkIds ?: marked
        val shown: (String) -> Float = { id ->
            val chosen = if (only != null) (if (id in only) 1f else 0.16f) else if (tagOn != null) (if (id in dots) 1f else 0.2f) else if (side == null) 1f else {
                val s = words.rels[id]?.side
                if (s == side || s == FamilySide.YOU || (side == FamilySide.SPOUSE && s == FamilySide.CHILDREN)) 1f else 0.16f
            }
            // With several trees and someone open, only the way to them stays bright, and them in their other tree.
            if (open != null && trees.size > 1 && id !in lit && id != open && id != twin?.id) min(chosen, 0.4f) else chosen
        }
        /** Both trees [id] stands in, fitted between the header and the panel, for the user to zoom into. */
        fun seeBoth(id: String) {
            val p = byId[id] ?: return
            val o = Family.twinOf(byId, p) ?: return
            val a = map.areas[p.tree] ?: return
            val b = map.areas[o.tree] ?: return
            val x0 = min(a.x0, b.x0); val x1 = max(a.x1, b.x1)
            val y0 = min(a.y0, b.y0) - FamilyLayout.TAG - 40; val y1 = max(a.y1, b.y1)
            val floor = (vh - peekPx).coerceAtLeast(top + 140 * d)
            val k = view.clampK(min((vw - 20 * d) / ((x1 - x0) * d), (floor - top - 10 * d) / ((y1 - y0) * d)).coerceAtMost(1f))
            view.glide(TreeCam(vw / 2 - (x0 + x1) / 2 * k * d, top + (floor - top) / 2 - (y0 + y1) / 2 * k * d, k))
        }
        /** Who the check-up is on, in the middle of the map between the header and its panel; a friend, by whom they're beside. */
        fun fitCheck(ids: List<String>) {
            val spots = ids.mapNotNull { id -> map.spots[id] ?: byId[id]?.let { p -> map.spots[p.tieOf.ifEmpty { me?.id.orEmpty() }] } }
            if (spots.isEmpty()) return
            val floor = (vh - checkPx).coerceAtLeast(top + 140 * d)
            val x0 = spots.minOf { it.x }; val x1 = spots.maxOf { it.x } + FamilyLayout.CELL
            val y0 = spots.minOf { it.y }; val y1 = spots.maxOf { it.y } + FamilyLayout.PHOTO
            val fit = min((vw - 40 * d) / ((x1 - x0) * d), (floor - top - 40 * d) / ((y1 - y0) * d))
            val k = view.clampK(min(fit, max(view.cam.k, 0.9f)))
            view.glide(TreeCam(vw / 2 - (x0 + x1) / 2 * k * d, top + (floor - top) / 2 - (y0 + y1) / 2 * k * d, k))
        }
        // Once, when someone is picked and their panel has its size; from then on the map is the user's to move.
        LaunchedEffect(checkOne, checkPx > 0f) {
            val key = checkOne ?: run { checkPx = 0f; return@LaunchedEffect }
            if (checkPx > 0f) fitCheck(key.split('|'))
        }
        // A tree dropped where the finger left it, or the nearest place there that lies on no other tree. From then on
        // every tree stands where it is now: the first one moved by hand fixes them all.
        mover.onLift = { view.held = true }
        mover.onEnd = { view.held = false }
        mover.onDrop = drop@{ t, dx, dy ->
            val at = FamilyLayout.dropped(map, t, dx, dy) ?: return@drop
            after.still = trees.firstOrNull { it != t && it in map.areas }
            saveLooks { now -> TreeLook.put(now, at) }
        }
        if (!finding && !circles) {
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
            FamilyPlan(map, words, lit, focus = open ?: checkOne?.substringBefore('|'), dim = shown, onBond = { a, b -> bond = a to b }, links = linkLines, labels = labels, discs = discs, onLabel = { treeOpen = it },
                // One tree alone has nowhere to go.
                mover = mover.takeIf { trees.size > 1 }, zoom = { view.cam.k },
                // Held: their family's way to a tree of its own, when they have family here that could go.
                onHold = if (eyes != null) null else ({ p ->
                    val first = if (p.sameAs.isNotEmpty()) byId[p.sameAs] ?: p else p
                    if (p.known && p.name.isNotBlank() && FamilyEdits.sideOf(saved, first.id).let { it.goes.isNotEmpty() || it.tied.isNotEmpty() || it.own.isNotEmpty() }) moving = first.id
                }),
                beside = beside, dots = dots, onBeside = { besideOf = it }) { p -> if (checkOne == null) show(p.id) }
        }

        // ---- on top: the header and the sides ----
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { state.pop() }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Personal", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Tint.FAMILY.ink)
                    Text("Yggdrasil", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
                // The check-up, with a dot while there's something to fill in.
                Box {
                    RoundButton(Icons.Rounded.FactCheck, "Tree check-up") { checking = true }
                    if (FamilyCheck.count(gaps) > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).size(11.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(2.dp).clip(CircleShape).background(Tint.API.color))
                }
                Spacer(Modifier.width(6.dp))
                RoundButton(Icons.Rounded.Search, "Find someone") { finding = true }
                Spacer(Modifier.width(6.dp))
                RoundButton(Icons.Rounded.MoreHoriz, "More") { more = true }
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
                val searched = marked
                if (searched != null && checkIds == null) Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Tint.FAMILY.solid).clickable { marked = null }.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(16.dp), tint = Color.White)
                    Text("${searched.size} found", color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp))
                    Icon(Icons.Rounded.Close, "Show everyone again", Modifier.size(16.dp), tint = Color.White)
                }
                Chip("Everyone · ${shownPeople.count { it.sameAs.isEmpty() && it.kin && it.id !in hidden.blank }}", selected = side == null && tagOn == null) { side = null; tagOn = null }
                Chip("Father's side", selected = side == FamilySide.FATHER) { side = FamilySide.FATHER; tagOn = null }
                Chip("Mother's side", selected = side == FamilySide.MOTHER) { side = FamilySide.MOTHER; tagOn = null }
                Chip("Spouse's side", selected = side == FamilySide.SPOUSE) { side = FamilySide.SPOUSE; tagOn = null }
                // Layers: friends and work beside the people they belong to.
                val friendN = ties.count { !tieAtWork(it.tie) }
                val workN = ties.count { tieAtWork(it.tie) }
                if (friendN > 0) Chip("Friends · $friendN", Tint.RECOVERY, selected = showFriends) { showFriends = !showFriends }
                if (workN > 0) Chip("Work · $workN", Tint.LOGIN, selected = showWork) { showWork = !showWork }
                tags.forEach { t -> Chip("# $t", Tint.PROJECT, selected = tagOn == t) { tagOn = if (tagOn == t) null else t; side = null } }
            }
        }
        val bottom = with(density) { barH.toDp() } + 16.dp
        if (open == null && checkOne == null) Row(
            Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = bottom).clip(RoundedCornerShape(16.dp)).background(Tint.FAMILY.solid)
                .clickable { adding = open ?: me?.id ?: people.first().id }.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PersonAdd, null, Modifier.size(20.dp), tint = Color.White)
            Text("Add relative", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
        if (open == null && checkOne == null) Column(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RoundButton(Icons.Rounded.MyLocation, "Back to you") { view.glide(whole() ?: centreOn(me?.id, max(view.cam.k, 0.9f))) }
            RoundButton(Icons.Rounded.Add, "Zoom in") { view.zoomBy(1.35f, vw / 2, vh / 2) }
            RoundButton(Icons.Rounded.Remove, "Zoom out") { view.zoomBy(1 / 1.35f, vw / 2, vh / 2) }
        }
        // The minimap, only while the tree is bigger than the screen.
        val k = view.cam.k
        if (settings.familyMinimap && (map.width * k * d > vw * 1.05f || map.height * k * d > (vh - top) * 1.05f)) Minimap(
            map, { id -> words.rels[id]?.side }, view.cam, vw, vh, top,
            Modifier.align(Alignment.TopEnd).padding(top = with(density) { top.toDp() } + 4.dp, end = 12.dp),
            onMove = { view.cam = it },
        ) {
            // Everyone: the whole tree, as small as it has to be.
            view.glide(everything())
        }
        } else if (finding) FamilyFindPage(
            state, shownPeople.filter { it.sameAs.isEmpty() && it.kin && it.id !in hidden.blank }, words, found, onClose = { finding = false },
            // Found ones are bright in every tree they stand in.
            onMap = { ids -> marked = ids + people.filter { it.sameAs in ids }.map { it.id }; side = null; finding = false },
            onPick = { id -> finding = false; show(id); view.cam = centreOn(id, max(view.cam.k, 0.9f)) },
        )
        if (!finding) open?.let { id ->
            val p = people.firstOrNull { it.id == id }
            if (p == null) open = null
            // Hidden: a "?" on the map, and nothing more of them until they're shown again.
            else if (id in hidden.blank) KitSheet("Hidden", Tint.NEUTRAL, Icons.Rounded.VisibilityOff, { open = null }) { close ->
                FactRow(Icons.Rounded.Visibility, Tint.FAMILY, "Show them again", "Name, photos and dates come back") {
                    if (state.changeFamily { _, now -> FamilyEdits.unhide(saved, listOf(id), now) }) close {}
                }
                Spacer(Modifier.height(8.dp))
            }
            else {
                val before = history.lastOrNull { h -> people.any { it.id == h } }?.let { h -> people.first { it.id == h } }
                PersonPanel(
                    state, p, people, words, lit,
                    before = before,
                    onBack = { history = history.dropLastWhile { h -> people.none { it.id == h } }.let { it.dropLast(1) }; open = before?.id },
                    onOpen = { other -> show(other) }, onAdd = { adding = p.id }, onDismiss = { open = null; if (fromCircles) { fromCircles = false; circles = true } },
                    onPeek = { peekPx = it },
                    // Their eyes, or back to yours: from your own page, or theirs while it's already theirs.
                    seeing = eyes != null && (p.id == eyes.id || p.me),
                    onSee = if (p.me && eyes == null) null else ({ asId = if (p.me || p.id == eyes?.id) null else p.id; side = null; open = null }),
                    also = Family.twinOf(byId, p)?.let { o -> AlsoIn(treeName(o.tree), treeTint(o.tree), Family.childLine(words.index, o).ifBlank { Family.marriageTag(words.index, o) }) },
                    onSeeBoth = { seeBoth(p.id) },
                    unlink = Family.twinOf(byId, p)?.takeIf { eyes == null }?.let { o ->
                        val from = treeName(if (p.sameAs.isNotEmpty()) o.tree else p.tree)
                        "Unlink from $from" to {
                            if (state.changeFamily { newId, now -> FamilyEdits.unlink(saved, p.id, newId, now) })
                                state.sayUndo("${p.shown} unlinked") { state.vault.setFamily(saved); "Linked again" }
                        }
                    },
                    onLink = if (eyes == null && trees.size > 1 && p.known && Family.twinOf(byId, p) == null) ({ linking = p.id }) else null,
                    treeAction = run {
                        val o = Family.twinOf(byId, p)
                        val first = if (p.sameAs.isNotEmpty()) byId[p.sameAs] ?: p else p
                        val side = remember(saved, first.id) { FamilyEdits.sideOf(saved, first.id) }
                        val any = side.goes.isNotEmpty() || side.tied.isNotEmpty() || side.own.isNotEmpty()
                        when {
                            eyes != null || !p.known || p.name.isBlank() -> null
                            // Their family already in your tree: pick who goes with them, then move.
                            any -> (if (o == null) "Start ${p.shown}'s family tree" else "Move ${p.shown}'s family to ${treeName(o.tree)}") to { moving = first.id }
                            o == null -> "Start ${p.shown}'s family tree" to {
                                var made: String? = null
                                if (state.changeFamily { newId, now -> FamilyEdits.startTree(saved, p.id, newId, now).let { (list, id) -> made = id; list } }) made?.let { open = it; adding = it }
                            }
                            // In both trees with nothing left to move: the two can be one tree again.
                            else -> {
                                val (gone, stays) = listOf(p.tree, o.tree).sortedBy { trees.indexOf(it) }.let { it[1] to it[0] }
                                "Merge ${treeName(gone)} into ${treeName(stays)}" to {
                                    if (state.changeFamily { newId, now -> FamilyEdits.mergeTree(saved, gone, stays, newId, now) })
                                        state.sayUndo("${treeName(gone)} merged into ${treeName(stays)}") { state.vault.setFamily(saved); "Two trees again" }
                                }
                            }
                        }
                    },
                )
            }
        }
        if (circles) {
            val center = me?.let { m -> words.index.byId[m.id] }
            val close = remember(words.index, center?.id) {
                center?.let { c -> (words.index.parents(c) + words.index.spousesOf(c.id) + words.index.childrenOf(c.id) + words.index.siblings(c)).distinctBy { it.id }.filter { it.known } }.orEmpty()
            }
            CirclesPage(
                center, close, ties.filter { !tieAtWork(it.tie) }, ties.filter { tieAtWork(it.tie) },
                lineOf = { q -> if (q.kin) words.of(q) else tieLabel(q.tie) + (byId[q.tieOf]?.let { " of ${it.shown}" } ?: "") },
                picked = circlePick, onPick = { circlePick = it },
                onClose = { circles = false; circlePick = null },
            ) { q ->
                // Their page opens over the tree, and its Back comes here again, to the one who was picked. A friend's
                // sheet opens over the circles as they are.
                if (q.kin) { circles = false; history = emptyList(); open = q.id; fromCircles = true; view.cam = centreOn(q.id, max(view.cam.k, 0.9f)) } else tieOpen = q.id
            }
        }
        adding?.let { id ->
            people.firstOrNull { it.id == id }?.let { base -> AddRelativeSheet(state, base, words.of(base)) { adding = null } } ?: run { adding = null }
        }
        if (sharing) ShareTreeSheet(state, people, words) { sharing = false }
        if (more) TreeMoreSheet(
            state, onDismiss = { more = false }, onCircles = { circles = true }, onShare = { sharing = true },
            // The trees packed to the shape of this screen, each kept whole.
            onTidy = if (trees.size < 2) null else ({
                val before = prefs
                val at = FamilyLayout.tidied(map, trees, vw / (vh - top - foot).coerceAtLeast(1f))
                after.all = true
                saveLooks { now -> TreeLook.put(now, at) }
                state.sayUndo("Trees tidied") { state.vault.savePrefs(before); "Back where they were" }
            }),
        )
        if (checking && checkOne == null) CheckupSheet(
            state, checkKind, onList = { checkKindId = it?.id }, listScroll = checkScroll,
            onDismiss = { checking = false; checkKindId = null },
        ) { key -> open = null; checkOne = key }
        checkOne?.let { key ->
            val k = checkKind
            if (k == null || !checking) LaunchedEffect(key) { checkOne = null }
            else CheckPanel(
                state, k, key, byId, Modifier.align(Alignment.BottomCenter),
                onBack = { checkOne = null },
                onOpenPerson = { id ->
                    checkOne = null; checking = false; checkKindId = null
                    val p = byId[id]
                    if (p != null && !p.kin) tieOpen = id else if (p != null) { show(id); view.cam = centreOn(id, max(view.cam.k, 0.9f)) }
                },
                onHeight = { checkPx = it },
            )
        }
        besideOf?.let { o ->
            val owner = byId[o]
            val first = owner?.let { if (it.sameAs.isNotEmpty()) byId[it.sameAs] ?: it else it }
            val list = beside[o].orEmpty()
            if (owner == null || list.isEmpty()) besideOf = null
            else TieListSheet(owner, list, onDismiss = { besideOf = null }, onOpen = { besideOf = null; tieOpen = it.id }, onAdd = { besideOf = null; adding = first?.id ?: o })
        }
        tieOpen?.let { id ->
            val t = byId[id]
            if (t == null) tieOpen = null else TieSheet(state, t, byId[t.tieOf]) { tieOpen = null }
        }
        treeOpen?.let { t ->
            TreeSheet(
                state, saved, t, treeName(t), treeTint(t), others = trees.filter { it != t }.map { Triple(it, treeName(it), treeTint(it)) },
                typed = looks[t]?.name.orEmpty(), auto = treeAuto(t),
                onName = { name -> saveLooks { now -> now + (t to (now[t] ?: TreeLook(t)).copy(name = name)) } },
                onTint = { tint -> saveLooks { now -> now + (t to (now[t] ?: TreeLook(t)).copy(tint = tint.name)) } },
                onHide = if (t.isEmpty()) null else ({ saveLooks { now -> now + (t to (now[t] ?: TreeLook(t)).copy(hidden = true)) }; state.sayUndo("${treeName(t)} hidden") { saveLooks { now -> now + (t to (now[t] ?: TreeLook(t)).copy(hidden = false)) }; "Shown again" } }),
                onDismiss = { treeOpen = null },
            ) { treeOpen = null; open = null }
        }
        linking?.let { id ->
            val p = byId[id]
            if (p == null) linking = null
            else LinkPickSheet(state, saved, people, words, p, ::treeName, ::treeTint, onDismiss = { linking = null }) { linking = null; seeBoth(id) }
        }
        moving?.let { id ->
            val o = byId[id]?.let { Family.twinOf(byId, it) }
            // Named as the tree will be: after what they are to you ("Mother's family"), else their name.
            val r = words.rels[id]
            val name = o?.let { treeName(it.tree) } ?: ((r?.en?.takeIf { it.isNotBlank() && r.steps.isNotEmpty() } ?: byId[id]?.shown ?: "Their") + "'s family")
            MoveSideSheet(state, saved, words, id, name, o?.let { treeTint(it.tree) } ?: TREE_TINTS[trees.size % TREE_TINTS.size], onDismiss = { moving = null }) { copy -> moving = null; open = copy }
        }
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

/**
 * Who goes in a saved file: "all" (the whole family, friends kept out), "side:FATHER" and the like, or "tag:x".
 * A part comes out joined (copies folded into the person they stand for), with ties to people left out cut.
 */
private fun pickFamily(people: List<FamilyPerson>, who: String, words: TreeWords): List<FamilyPerson> {
    val kin = people.filter { it.kin }
    if (who == "all") return kin
    val keep: (FamilyPerson) -> Boolean = if (who.startsWith("tag:")) {
        val t = who.removePrefix("tag:"); { p -> t in p.tags }
    } else {
        val side = FamilySide.entries.firstOrNull { it.name == who.removePrefix("side:") };
        { p -> val s = words.rels[p.id]?.side; s == side || s == FamilySide.YOU || (side == FamilySide.SPOUSE && s == FamilySide.CHILDREN) }
    }
    val inn = Family.Joined(kin).index.people.filter(keep)
    val ids = inn.map { it.id }.toSet()
    return inn.map { p ->
        p.copy(
            tree = "", sameAs = "", parents = p.parents.filter { it in ids }, spouses = p.spouses.filter { it in ids },
            marriages = p.marriages.filter { it.with in ids }, livesWith = p.livesWith.takeIf { it in ids }.orEmpty(),
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ShareTreeSheet(state: AppState, people: List<FamilyPerson>, words: TreeWords, onDismiss: () -> Unit) {
    var withPhotos by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var who by remember { mutableStateOf("all") }
    var sealing by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf<ByteArray?>(null) }
    var incoming by remember { mutableStateOf<Gedcom.Read?>(null) }
    val scope = rememberCoroutineScope()
    val tags = remember(people) { people.flatMap { it.tags }.distinct().sorted() }
    val chosen = remember(people, who, words) { pickFamily(people, who, words) }
    val count = chosen.count { it.sameAs.isEmpty() && it.known }
    fun say(s: String) = state.say(state.appScope, s)
    fun why(e: Throwable) = e.message ?: e::class.simpleName ?: "unknown"

    /** Makes a file away from the screen, then hands it on. */
    fun <T> make(what: String, build: () -> T, then: (T) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val r = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { build() } }
            busy = false
            r.fold(then) { say("The $what couldn't be made: " + why(it)) }
        }
    }
    fun saved(what: String): (Boolean) -> Unit = { ok -> say(if (ok) "$what saved" else "The $what wasn't saved"); if (ok) onDismiss() }
    fun page(then: (String) -> Unit) = make("page", {
        FamilyHtml.page(chosen, if (withPhotos) facesFor(chosen) else emptyMap(), ymd(), com.arkhins.akashic.keystore.formatDate(nowMillis()))
    }, then)
    fun took(read: Gedcom.Read?, what: String) = when {
        read == null -> say("That isn't a $what")
        read.people.isEmpty() -> say("That $what has nobody in it")
        else -> incoming = read
    }

    // ---- a locked family file: its password ----
    locked?.let { bytes ->
        var pw by remember { mutableStateOf("") }
        var wrong by remember { mutableStateOf(false) }
        KitSheet("Unlock the family file", Tint.FAMILY, Icons.Rounded.Lock, { locked = null }) { close ->
            Group { row { FormSecret(Icons.Rounded.Key, Tint.FAMILY, "Password", pw, { pw = it; wrong = false }, error = if (wrong) "Wrong password, or the file is damaged" else null, imeAction = ImeAction.Done) } }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp), color = Tint.FAMILY.color)
            MainButton("Open", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), enabled = pw.isNotEmpty() && !busy) {
                make("family file", { FamilyFiles.open(bytes, pw) }) { list ->
                    if (list == null) wrong = true
                    else { locked = null; took(Gedcom.Read(list, 0), "family file") }
                }
            }
        }
        return
    }

    // ---- a family file: its password ----
    if (sealing) {
        var pw by remember { mutableStateOf("") }
        var again by remember { mutableStateOf("") }
        KitSheet("Akashic family file", Tint.FAMILY, Icons.Rounded.Lock, { sealing = false }, subtitle = if (count == 1) "1 person" else "$count people") { close ->
            Group {
                row { FormSecret(Icons.Rounded.Key, Tint.FAMILY, "Password", pw, { pw = it }, error = if (pw.isNotEmpty() && pw.length < 8) "At least 8 characters" else null) }
                row { FormSecret(Icons.Rounded.Key, Tint.FAMILY, "Again", again, { again = it }, error = if (again.isNotEmpty() && again != pw) "Not the same" else null, imeAction = ImeAction.Done) }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp), color = Tint.FAMILY.color)
            MainButton("Save", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), enabled = pw.length >= 8 && pw == again && !busy) {
                val all = if (who == "all") people else chosen
                make("family file", { FamilyFiles.seal(all, pw) }) { bytes ->
                    state.platform.saveFile("family.akfam", bytes) { ok -> say(if (ok) "Family file saved. Keep the password: it can't be read without it" else "The family file wasn't saved"); if (ok) { sealing = false; onDismiss() } }
                }
            }
        }
        return
    }

    // ---- what a file brings, before anything changes ----
    incoming?.let { read ->
        val preview = remember(read, people) { FamilyFiles.preview(people, read.people) }
        var keep by remember(read) { mutableStateOf(setOf<Pair<String, String>>()) }
        KitSheet("Bring in", Tint.FAMILY, Icons.Rounded.FileDownload, { incoming = null }, subtitle = read.people.count { it.known }.let { if (it == 1) "1 person in the file" else "$it people in the file" }) { close ->
            StatTiles(listOf(
                Stat(Icons.Rounded.PersonAdd, Tint.ENV, preview.fresh.count { it.known }.toString(), "New"),
                Stat(Icons.Rounded.CheckCircle, Tint.NEUTRAL, preview.same.size.toString(), "Already here"),
                Stat(Icons.Rounded.Edit, Tint.API, preview.differs.size.toString(), "Differ"),
            ))
            if (preview.differs.isNotEmpty()) {
                PanelLabel("Pick what to keep")
                preview.differs.forEach { (mine, _, diffs) ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(18.dp)).background(com.arkhins.akashic.ui.components.cardColor()).padding(12.dp)) {
                        Text(mine.shown, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        diffs.forEach { d ->
                            val k = mine.id to d.field
                            Text(d.field.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Chip("Here: " + d.mine.ifBlank { "—" }, Tint.FAMILY, selected = k !in keep, maxLines = 2) { keep = keep - k }
                                Chip("File: " + d.theirs.ifBlank { "—" }, Tint.API, selected = k in keep, maxLines = 2) { keep = keep + k }
                            }
                        }
                    }
                }
            }
            if (read.skipped > 0) SoftNote("${read.skipped} lines about things Akashic doesn't keep (places, sources, other events) are left out.", Tint.NEUTRAL, Icons.Rounded.Info)
            val nothing = preview.fresh.none { it.known } && keep.isEmpty() && preview.differs.isEmpty() && read.people.none { t -> preview.same.none { it.second.id == t.id } && t !in preview.fresh }
            MainButton(if (preview.fresh.isEmpty() && keep.isEmpty()) "Nothing new" else "Bring in", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), enabled = !(nothing || (preview.fresh.isEmpty() && keep.isEmpty() && preview.same.isEmpty()))) {
                state.vault.keepPoint("Before bringing in family", force = true)
                if (state.changeFamily { newId, now -> FamilyFiles.merge(people, read.people, keep, newId, now) }) {
                    val n = preview.fresh.count { it.known }
                    state.sayUndo(when { n == 1 -> "1 person brought in"; n > 1 -> "$n people brought in"; else -> "Brought in" }) { state.vault.setFamily(people); "Taken back out" }
                    incoming = null
                    onDismiss()
                }
            }
        }
        return
    }

    KitSheet("Save or share", Tint.FAMILY, Icons.Rounded.IosShare, onDismiss, subtitle = if (count == 1) "1 person" else "$count people") { close ->
        PanelLabel("Who goes in")
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Everyone", selected = who == "all") { who = "all" }
            Chip("Father's side", selected = who == "side:FATHER") { who = "side:FATHER" }
            Chip("Mother's side", selected = who == "side:MOTHER") { who = "side:MOTHER" }
            Chip("Spouse's side", selected = who == "side:SPOUSE") { who = "side:SPOUSE" }
            tags.forEach { t -> Chip("# $t", Tint.PROJECT, selected = who == "tag:$t") { who = "tag:$t" } }
        }
        PanelLabel("Save")
        TileGrid(listOfNotNull(
            GridTile(Icons.Rounded.Language, Tint.FAMILY, "Web page", "Opens in any browser, offline") {
                page { html -> state.platform.saveTextFile("family-tree.html", html, saved("Page")) }
            },
            state.platform.shareFile?.let { send ->
                GridTile(Icons.Rounded.Share, Tint.FAMILY, "Send the page", "To a chat, mail or another app") { page { html -> send("family-tree.html", html.encodeToByteArray()); onDismiss() } }
            },
            GridTile(Icons.Rounded.AccountTree, Tint.FAMILY, "GEDCOM", "For other family tree apps. No photos") {
                make("GEDCOM file", { Gedcom.write(if (who == "all") Family.Joined(chosen).index.people else chosen) }) { text -> state.platform.saveTextFile("family-tree.ged", text, saved("GEDCOM file")) }
            },
            GridTile(Icons.Rounded.FolderZip, Tint.FAMILY, "GEDZIP", "GEDCOM with the photos inside") {
                make("GEDZIP file", { FamilyFiles.gedzip(if (who == "all") Family.Joined(chosen).index.people else chosen) }) { bytes -> state.platform.saveFile("family-tree.gdz", bytes, saved("GEDZIP file")) }
            },
            GridTile(Icons.Rounded.Lock, Tint.FAMILY, "Family file", "Everything, locked with a password. For Akashic") { if (count > 0) sealing = true },
            GridTile(Icons.Rounded.TableChart, Tint.FAMILY, "Spreadsheet", "CSV: name, dates, relation, parents") {
                make("spreadsheet", { FamilyFiles.csv(chosen) { id -> words.index.byId[id]?.let(words::of).orEmpty() } }) { text -> state.platform.saveTextFile("family-tree.csv", text, saved("Spreadsheet")) }
            },
        ))
        Spacer(Modifier.height(6.dp))
        Group { row { FormToggle(Icons.Rounded.PhotoLibrary, Tint.FAMILY, "Photos in the page", withPhotos) { withPhotos = it } } }
        PanelLabel("Bring in")
        TileGrid(listOf(
            GridTile(Icons.Rounded.FileDownload, Tint.FAMILY, "From a file", "GEDCOM, GEDZIP or a family file") {
                state.platform.pickFile { f ->
                    if (f == null) return@pickFile
                    val b = f.bytes
                    when {
                        FamilyFiles.isFamilyFile(b) -> locked = b
                        FamilyFiles.unzip(b) != null -> make("import", { FamilyFiles.readGedzip(b, { state.vault.newFamilyId() }, nowMillis()) }) { took(it, "GEDZIP file") }
                        else -> make("import", { runCatching { Gedcom.read(b.decodeToString(), { state.vault.newFamilyId() }, nowMillis()) }.getOrNull() }) { took(it, "GEDCOM file") }
                    }
                }
            },
            GridTile(Icons.Rounded.Contacts, Tint.FAMILY, "From contacts", "Their relation field: Mother, Spouse…") {
                val contacts = state.vault.contacts.value
                if (contacts.none { c -> c.relations.any { it.value.isNotBlank() } }) say("No contact has a relation set (Mother, Spouse…)")
                else make("import", { FamilyFiles.fromContacts(contacts, people, { state.vault.newFamilyId() }, nowMillis()) }) { r ->
                    if (r.people.isEmpty()) say("The contacts' relations are all in the tree already") else incoming = r
                }
            },
        ))
        SoftNote("The page, GEDCOM, GEDZIP and spreadsheet aren't locked: anyone who has the file can read it.", Tint.API, Icons.Rounded.WarningAmber)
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

/** The other tree someone stands in: its name and colour, and who they are there ("Ravi's 1st daughter"). */
private class AlsoIn(val tree: String, val tint: Tint, val line: String?)

/** One fact about a person: a small tinted mark, the words, and a figure or buttons at the end. No card: rows float. */
@Composable
internal fun FactRow(
    icon: ImageVector, tint: Tint, title: String, detail: String? = null, value: String? = null,
    trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() } else Modifier)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.soft), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), tint = tint.ink)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = tint.ink, maxLines = 1)
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = c.outline)
        }
    }
}

@Composable
internal fun PanelLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 4.dp))
}

/**
 * A person's panel over the map. At rest it shows them down to when they were born, so the map stays in view above it
 * with them in the middle; pulled up, it shows the rest. Pulled down, it goes. [before] is the one opened before them.
 */
@Composable
private fun PersonPanel(
    state: AppState, p: FamilyPerson, people: List<FamilyPerson>, words: TreeWords, lit: Set<String>,
    before: FamilyPerson?, onBack: () -> Unit, onOpen: (String) -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit, onPeek: (Float) -> Unit,
    seeing: Boolean = false, onSee: (() -> Unit)? = null,
    also: AlsoIn? = null, onSeeBoth: () -> Unit = {}, treeAction: Pair<String, () -> Unit>? = null,
    unlink: Pair<String, () -> Unit>? = null, onLink: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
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
    var linksOpen by remember(p.id) { mutableStateOf(false) }
    val tied = remember(people, p.id) { if (p.kin) FamilyEdits.links(people, p.id).size else 0 }
    val rel = words.rels[p.id]
    val parents = words.index.parents(p)
    val siblings = words.index.siblings(p)
    val kids = words.index.childrenOf(p.id)
    val scroll = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()
        val full = (constraints.maxHeight - statusTop - with(density) { 48.dp.toPx() }).coerceAtLeast(1f)
        // What shows at rest: the handle, the name and the birth, measured as laid out.
        var top by remember { mutableFloatStateOf(0f) }
        val peek = (top + navBottom).coerceIn(1f, full)
        LaunchedEffect(peek, top > 0f) { if (top > 0f) onPeek(peek) }
        var shown by remember { mutableFloatStateOf(0f) }
        var high by remember { mutableStateOf(false) }
        var dragging by remember { mutableStateOf(false) }
        var closing by remember { mutableStateOf(false) }
        val goal = when { closing -> 0f; high -> full; else -> peek }
        LaunchedEffect(goal, dragging, top > 0f) {
            if (dragging || top <= 0f) return@LaunchedEffect
            animate(shown, goal, animationSpec = tween(280, easing = FastOutSlowInEasing)) { v, _ -> shown = v }
            if (closing) onDismiss()
        }
        // Someone new: back to rest, at the top, so the map shows them.
        LaunchedEffect(p.id) { high = false; scroll.scrollTo(0) }
        val fullNow by rememberUpdatedState(full)
        val peekNow by rememberUpdatedState(peek)
        fun settle(v: Float) {
            val stops = listOf(0f, peekNow, fullNow)
            val to = when {
                v < -900f -> stops.firstOrNull { it > shown + 1f } ?: fullNow
                v > 900f -> stops.lastOrNull { it < shown - 1f } ?: 0f
                else -> stops.minBy { abs(it - shown) }
            }
            when (to) { 0f -> closing = true; fullNow -> high = true; else -> high = false }
            dragging = false
        }
        val pull = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y >= 0f || shown >= fullNow - 0.5f) return Offset.Zero
                    dragging = true
                    val take = min(-available.y, fullNow - shown)
                    shown += take
                    return Offset(0f, -take)
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                    dragging = true
                    shown = (shown - available.y).coerceAtLeast(0f)
                    return Offset(0f, available.y)
                }
                override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    if (!dragging) return androidx.compose.ui.unit.Velocity.Zero
                    settle(available.y)
                    return available
                }
            }
        }
        com.arkhins.akashic.ui.PlatformBackHandler(enabled = !closing) { if (before != null) onBack() else if (high) high = false else closing = true }

        Box(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth().height(with(density) { full.toDp() })
                .offset { IntOffset(0, (full - shown).toInt()) }
                .shadow(18.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), clip = false)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(MaterialTheme.colorScheme.background)
                .nestedScroll(pull),
        ) {
            CompositionLocalProvider(LocalMotion provides null, LocalInSheet provides true) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp)) {
                // ---- what shows at rest ----
                Column(Modifier.onSizeChanged { top = it.height.toFloat() }) {
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        // The back chip takes what the buttons leave, so they always sit at the right edge.
                        Box(Modifier.weight(1f).padding(end = 8.dp)) {
                            if (before != null) Row(
                                Modifier.clip(RoundedCornerShape(12.dp)).background(cardColor()).clickable { onBack() }.padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to ${before.shown}", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                                Text(before.shown, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (onSee != null) ToolbarAction(if (seeing) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (seeing) "Back to my own view" else "See the tree as them") { onSee() }
                            ToolbarAction(Icons.Rounded.PersonAdd, "Add a relative") { onAdd() }
                            ToolbarAction(Icons.Rounded.Edit, "Edit") { onDismiss(); state.push(Screen.FamilyEdit(p.id)) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Not clipped: the age and gender sit half under the photo and would be cut off.
                        Box(if (p.photos.isNotEmpty()) Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { viewing = 0 } else Modifier) {
                            FamilyFace(p, 60.dp, Family.tag(p, today), null, p.contactId.isNotBlank())
                        }
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(p.shown, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.4).sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            // A short way there goes on this line; a long one gets its own row below, where it can wrap.
                            val path = rel?.pathEn?.takeIf { it != rel.en && it != "You" }
                            val line = listOfNotNull(words.of(p).ifBlank { null }, path?.takeIf { it.length <= 28 }).joinToString(" · ")
                            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodyMedium, color = if (p.id in lit) Tint.CONTACT.ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    val age = Family.age(p, today)
                    val ageText = age?.let { (if (p.bornAbout && !p.died) "~" else "") + "$it yrs" }
                    when {
                        p.born.known -> FactRow(Icons.Rounded.Cake, Tint.FAMILY, if (p.bornAbout) "Born about ${p.born.year}" else "Born ${p.born.show()}", if (p.died) "Age at death" else null, value = ageText)
                        !p.died -> FactRow(Icons.Rounded.Cake, Tint.NEUTRAL, "Birthday not known", value = ageText)
                    }
                    if (p.died) FactRow(Icons.Rounded.LocalFlorist, Tint.NEUTRAL, "Passed away", p.diedOn.show().ifBlank { "Date not known" })
                    // In another tree too: the line to them there is clear now; this zooms out to both ends of it.
                    if (also != null) FactRow(Icons.Rounded.AccountTree, also.tint, "Also in ${also.tree}", also.line, trailing = { Chip("See both", also.tint) }) { onSeeBoth() }
                    Spacer(Modifier.height(10.dp))
                }
                // ---- the rest, pulled up ----
                if (parents.isNotEmpty()) {
                    val line = Family.childLine(words.index, p)
                    val of = siblings.size + 1
                    FactRow(
                        Icons.Rounded.FormatListNumbered, Tint.FAMILY, line.ifBlank { "Child" },
                        when {
                            p.birthOrder > 0 && of > 1 -> "${Family.ordinal(p.birthOrder)} of $of children"
                            of > 1 -> "One of $of children"
                            else -> "An only child"
                        },
                    )
                }
                if (kids.isNotEmpty()) FactRow(Icons.Rounded.ChildCare, Tint.FAMILY, if (kids.size == 1) "1 child" else "${kids.size} children", kids.joinToString(", ") { it.shown })
                rel?.pathEn?.takeIf { it != rel.en && it != "You" && it.length > 28 }?.let { path ->
                    FactRow(Icons.Rounded.AccountTree, Tint.CONTACT, path, rel.pathTa.takeIf { it != path })
                }
                // Their parents are apart: who they live with decides where they hang on the map.
                if (parents.size == 2 && words.index.marriage(parents[0].id, parents[1].id).apart) {
                    val with = parents.firstOrNull { it.id == p.livesWith }
                    FactRow(Icons.Rounded.Home, Tint.FAMILY, "Lives with " + (with?.shown ?: "both"), if (with != null && p.livesSince > 0) "Since ${p.livesSince}" else null) { homing = true }
                }
                // Nobody is "you" yet: without one, nobody can be named father, aunt or cousin.
                if (p.known && p.sameAs.isEmpty() && people.none { it.me }) FactRow(Icons.Rounded.MyLocation, Tint.CONTACT, "This is me", "Everyone is named from you") {
                    state.changeFamily { newId, now -> FamilyEdits.change(people, p.copy(me = true), newId = newId, now = now) }
                }
                if (contact != null) {
                    val phone = contact.phones.firstOrNull()?.value
                    FactRow(Icons.Rounded.Contacts, Tint.CONTACT, contact.name, phone?.let(Phones::pretty) ?: "Open the contact", trailing = {
                        if (phone != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val app = state.settings.state.collectAsState().value.contactChat
                            val chat = chatMark(app)
                            MiniAction(chat.icon, "Chat", chat.color, chat.color.copy(alpha = 0.15f)) { runCatching { uri.openUri(if (app == "telegram") Phones.telegram(phone) else Phones.whatsapp(phone)) } }
                            MiniAction(Icons.Rounded.Call, "Call", Tint.CONTACT.ink, Tint.CONTACT.soft) { runCatching { uri.openUri(Phones.call(phone)) } }
                        }
                    }) { onDismiss(); state.push(Screen.ContactView(contact.id)) }
                }
                val wed = words.index.marriages(p.id)
                if (wed.isNotEmpty()) {
                    PanelLabel("Married to")
                    wed.forEach { s ->
                        val m = words.index.marriage(p.id, s.id)
                        val widowed = p.died || s.died
                        FactRow(
                            if (m.ended) Icons.Rounded.HeartBroken else if (m.state == Marriage.SEPARATED) Icons.Rounded.PauseCircle else Icons.Rounded.Favorite,
                            if (m.ended) Tint.FAMILY else if (m.apart || widowed) Tint.NEUTRAL else Tint.ENV, s.shown, m.years.ifBlank { null },
                            trailing = { Chip(bondWord(m, widowed), if (m.ended) Tint.FAMILY else if (m.apart || widowed) Tint.NEUTRAL else Tint.ENV) },
                        ) { bond = s.id }
                    }
                }
                if (p.notes.isNotBlank()) {
                    PanelLabel("Notes")
                    Text(p.notes, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                }
                if (p.photos.isNotEmpty()) {
                    PanelLabel(if (p.photos.size == 1) "Photo" else "Photos · ${p.photos.size}")
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.photos.forEachIndexed { i, ph ->
                            val bmp = rememberPicture(ph)
                            Box(Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)).background(cardColor()).clickable { viewing = i }) {
                                if (bmp != null) Image(bmp, ph.caption.ifBlank { p.shown }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                    }
                }
                if (tied > 0) FactRow(Icons.Rounded.Hub, Tint.FAMILY, "Links", value = "$tied") { linksOpen = true }
                if (treeAction != null) FactRow(Icons.Rounded.AccountTree, Tint.FAMILY, treeAction.first) { treeAction.second() }
                if (unlink != null) FactRow(Icons.Rounded.LinkOff, Tint.NEUTRAL, unlink.first, "Each keeps their own place") { unlink.second() }
                if (onLink != null) FactRow(Icons.Rounded.Link, Tint.FAMILY, "Same person as someone in another tree") { onLink() }
                // Their own family, as a small tree: the same look as the map; a tap opens that person.
                val own = remember(words.index, p.id) { ownFamily(words.index, p) }
                if (own.size > 1) {
                    PanelLabel("Family")
                    MiniTree(own, words, p.id, lit) { id -> if (id != p.id) onOpen(id) }
                }
                Spacer(Modifier.height(8.dp))
                TextButton({ confirm = true }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(18.dp), tint = Tint.DANGER.color)
                    Text("  Take out of the tree", color = Tint.DANGER.color, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(with(density) { navBottom.toDp() } + 16.dp))
            }
            }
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
    if (linksOpen) LinksSheet(state, people, p) { linksOpen = false }
}

@Composable
private fun MiniTree(own: List<FamilyPerson>, words: TreeWords, focus: String, lit: Set<String>, onTap: (String) -> Unit) {
    val map = remember(own) { FamilyLayout.laySafe(own) }
    val scope = rememberCoroutineScope()
    val view = remember(own) { Viewport().also { it.scope = scope } }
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
            FamilyPlan(map, words, lit, focus, { 1f }) { onTap(it.id) }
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
        val unknown = index.parents(base).firstOrNull { !it.known }
        PanelLabel("Family")
        // A parent kept as "?" is filled in, not added again beside itself.
        if (unknown != null) AddRow(Icons.Rounded.PersonSearch, Tint.FAMILY, "Fill in the ?", "The parent not known yet") { close { state.push(Screen.FamilyEdit(unknown.id)) } }
        if (base.parents.size < 2) AddRow(Icons.Rounded.Elderly, Tint.FAMILY, if (base.parents.isEmpty()) "Parent" else "Other parent", "Father or mother") { go("parent") }
        val n = index.spousesOf(base.id).size
        val who = when (base.gender) { "m" -> "wife"; "f" -> "husband"; else -> "husband or wife" }
        AddRow(Icons.Rounded.Favorite, Tint.FAMILY, if (n == 0) "Spouse" else "Another spouse", if (n == 0) "Husband or wife" else "${Family.ordinal(n + 1)} $who") { go("spouse") }
        AddRow(Icons.Rounded.ChildCare, Tint.FAMILY, "Child", "Son or daughter") { go("child") }
        AddRow(Icons.Rounded.Group, Tint.FAMILY, "Brother or sister", "Same parents") { go("sibling") }
        // Someone who isn't family: a tie beside them, never in the rows.
        PanelLabel("Not family")
        TIE_KINDS.forEach { k -> AddRow(k.icon, k.tint, k.label, k.detail) { go("tie:${k.id}") } }
        AddRow(Icons.Rounded.Star, Tint.CLOUD, "Your own…", "Any other tie") { go("tie:own") }
        Spacer(Modifier.height(8.dp))
    }
}

/** One way to add someone: a small tile, what they'd be, and a quiet word for it at the right. */
@Composable
private fun AddRow(icon: ImageVector, tint: Tint, title: String, detail: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.soft), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(19.dp), tint = tint.ink) }
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 12.dp, end = 4.dp))
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = c.outline)
    }
}

/**
 * Who someone is tied to in the tree, each tie with a way to undo it: for one that was never true. Both of them stay
 * in the tree; a marriage that ended is said on the marriage instead.
 */
@Composable
private fun LinksSheet(state: AppState, people: List<FamilyPerson>, p: FamilyPerson, onDismiss: () -> Unit) {
    val tied = remember(people, p.id) { FamilyEdits.links(people, p.id) }
    var asking by remember { mutableStateOf<String?>(null) }
    fun word(q: FamilyPerson, m: String, f: String, other: String) = when (q.gender) { "m" -> m; "f" -> f; else -> other }
    KitSheet("Links", Tint.FAMILY, Icons.Rounded.Hub, onDismiss, subtitle = p.shown) { close ->
        tied.forEach { (q, link) ->
            val key = q.id + "|" + link.name
            val what = when (link) {
                FamilyEdits.Link.SPOUSE -> word(q, "Husband", "Wife", "Spouse")
                FamilyEdits.Link.PARENT -> word(q, "Father", "Mother", "Parent")
                FamilyEdits.Link.CHILD -> word(q, "Son", "Daughter", "Child")
            }
            PersonRow(q, what, Tint.FAMILY, trailing = {
                MiniAction(Icons.Rounded.LinkOff, "Disconnect ${q.shown}", Tint.DANGER.ink, Tint.DANGER.soft) { asking = if (asking == key) null else key }
            }) { asking = if (asking == key) null else key }
            if (asking == key) Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(Tint.DANGER.soft).padding(12.dp)) {
                Text(
                    when (link) {
                        FamilyEdits.Link.SPOUSE -> "${p.shown} and ${q.shown} will no longer be married in the tree."
                        FamilyEdits.Link.PARENT -> "${q.shown} will no longer be ${p.shown}'s ${what.lowercase()}."
                        FamilyEdits.Link.CHILD -> "${q.shown} will no longer be ${p.shown}'s ${what.lowercase()}."
                    } + " Both stay in the tree.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
                )
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ asking = null }, Modifier.weight(1f)) { Text("Cancel", fontWeight = FontWeight.Bold) }
                    MainButton("Disconnect", Modifier.weight(1f), destructive = true) {
                        close {
                            if (state.changeFamily { newId, now -> FamilyEdits.disconnect(people, p.id, q.id, newId, now) })
                                state.sayUndo("${q.shown} disconnected") { state.vault.setFamily(people); "Back as they were" }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * A tree, from its tab: its name and colour, and for one beside yours, merging it into another, unlinking it from
 * yours, or taking it out whole. [typed] is the name given by hand, [auto] the one the app gives.
 */
@Composable
private fun TreeSheet(
    state: AppState, saved: List<FamilyPerson>, tree: String, name: String, tint: Tint, others: List<Triple<String, String, Tint>>,
    typed: String, auto: String, onName: (String) -> Unit, onTint: (Tint) -> Unit,
    onDismiss: () -> Unit, onHide: (() -> Unit)? = null, onGone: () -> Unit,
) {
    val inIt = remember(saved, tree) { saved.filter { it.tree == tree } }
    // As the sheet opened: once the tree is merged away, the sheet closes still saying what it was.
    val count = remember { inIt.size }
    val into = remember { others }
    val ids = inIt.map { it.id }.toSet()
    // The ties to other trees: someone here standing for someone there, or the other way round.
    val ties = remember(saved, tree) { saved.filter { (it.tree == tree && it.sameAs.isNotEmpty()) || (it.tree != tree && it.sameAs in ids) } }
    var sure by remember { mutableStateOf(false) }
    if (sure) {
        ConfirmDelete(
            "Take out $name?", confirm = "Take out",
            body = (if (inIt.size == 1) "The 1 person in it goes." else "The ${inIt.size} people in it go.") +
                (if (ties.isNotEmpty()) " Whoever also stands in another tree stays there, with their name and photos." else ""),
            onCancel = { sure = false },
        ) {
            if (state.changeFamily { newId, now -> FamilyEdits.removeTree(saved, tree, newId, now) }) {
                state.sayUndo("$name taken out") { state.vault.setFamily(saved); "Back as it was" }
                onGone()
            } else sure = false
        }
        return
    }
    // The name is kept when typing is done, or when the sheet goes, never letter by letter.
    var text by remember { mutableStateOf(typed) }
    val keep = rememberUpdatedState(onName)
    val was = rememberUpdatedState(typed)
    fun keepName() { text.trim().take(TreeLook.NAME_MAX).let { if (it != was.value) keep.value(it) } }
    DisposableEffect(tree) { onDispose { keepName() } }
    KitSheet(name, tint, Icons.Rounded.AccountTree, onDismiss, subtitle = if (count == 1) "1 person" else "$count people") { close ->
        FormField(Icons.Rounded.Edit, tint, "Name", text, { text = it.take(TreeLook.NAME_MAX) }, placeholder = auto, capitalize = true, imeAction = ImeAction.Done, onDone = { keepName() })
        PanelLabel("Colour")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val haptics = LocalHapticFeedback.current
            TREE_PALETTE.forEach { t ->
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(t.color)
                        .then(if (t == tint) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTint(t) },
                    contentAlignment = Alignment.Center,
                ) { if (t == tint) Icon(Icons.Rounded.Check, "Picked", Modifier.size(20.dp), tint = Color.White) }
            }
        }
        // Your own tree has only its looks: the others join it from their own sheets.
        if (tree.isEmpty()) { Spacer(Modifier.height(12.dp)); return@KitSheet }
        PanelLabel("This tree")
        // One row for each other tree: this one joins it, and whoever stands in both is one person again.
        into.forEach { (other, otherName, otherTint) ->
            val both = remember(saved, tree, other) { FamilyEdits.inBoth(saved, tree, other).size }
            FactRow(
                Icons.Rounded.Merge, otherTint, "Merge into $otherName",
                when (both) { 0 -> "Nobody is in both: the two stand side by side"; 1 -> "The 1 person in both becomes one"; else -> "The $both people in both become one" },
            ) {
                if (state.changeFamily { newId, now -> FamilyEdits.mergeTree(saved, tree, other, newId, now) }) {
                    state.sayUndo("$name merged into $otherName") { state.vault.setFamily(saved); "Two trees again" }
                    close { onGone() }
                }
            }
        }
        if (ties.isNotEmpty()) FactRow(Icons.Rounded.LinkOff, Tint.NEUTRAL, if (ties.size == 1) "Unlink the 1 person in both trees" else "Unlink the ${ties.size} people in both trees", "The tree stays, on its own") {
            if (state.changeFamily { newId, now -> ties.fold(saved) { list, t -> if (list.any { it.id == t.id && it.sameAs.isNotEmpty() }) FamilyEdits.unlink(list, t.id, newId, now) else list } }) {
                state.sayUndo("$name unlinked") { state.vault.setFamily(saved); "Linked again" }
                close {}
            }
        }
        onHide?.let { hide -> FactRow(Icons.Rounded.VisibilityOff, Tint.NEUTRAL, "Hide this tree", "Show it again from ⋯ · Hidden") { close { hide(); onGone() } } }
        FactRow(Icons.Rounded.DeleteOutline, Tint.DANGER, "Take out the whole tree", if (inIt.size == 1) "1 person" else "${inIt.size} people") { sure = true }
        Spacer(Modifier.height(8.dp))
    }
}

/** Someone said to be the same person as someone in another tree: everyone there not yet in two trees, to pick from. */
@Composable
private fun LinkPickSheet(
    state: AppState, saved: List<FamilyPerson>, people: List<FamilyPerson>, words: TreeWords, p: FamilyPerson,
    treeName: (String) -> String, treeTint: (String) -> Tint, onDismiss: () -> Unit, onLinked: () -> Unit,
) {
    val linked = remember(people) { people.filter { it.sameAs.isNotEmpty() }.flatMap { listOf(it.id, it.sameAs) }.toSet() }
    val byTree = remember(people, p.id) {
        people.filter { it.tree != p.tree && it.known && it.id !in linked }
            .sortedWith(compareBy<FamilyPerson> { it.gender != p.gender }.thenBy { !it.name.equals(p.name, true) }.thenBy { it.shown.lowercase() })
            .groupBy { it.tree }
    }
    val haptics = LocalHapticFeedback.current
    KitSheet("Same person as", Tint.FAMILY, Icons.Rounded.Link, onDismiss, subtitle = p.shown) { close ->
        if (byTree.isEmpty()) Text("Everyone in the other trees already stands in two.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
        byTree.forEach { (tree, list) ->
            PanelLabel(treeName(tree))
            list.forEach { q ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (state.changeFamily { newId, now -> FamilyEdits.link(saved, p.id, q.id, newId, now) }) {
                            state.sayUndo("${p.shown} linked") { state.vault.setFamily(saved); "Unlinked again" }
                            close { onLinked() }
                        }
                    }.padding(horizontal = 4.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FamilyFace(q, 40.dp, "", null, false)
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                        Text(q.shown, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val line = words.of(q).ifBlank { Family.childLine(words.index, q) }
                        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(treeTint(tree).color))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Who goes with [id] to their own family's tree: everyone on their side, ticked, and those also married into yours,
 * not ticked. Moving starts the tree when there isn't one yet.
 */
@Composable
private fun MoveSideSheet(state: AppState, saved: List<FamilyPerson>, words: TreeWords, id: String, into: String, tint: Tint, onDismiss: () -> Unit, onMoved: (String) -> Unit) {
    val side = remember(saved, id) { FamilyEdits.sideOf(saved, id) }
    var picked by remember(id) { mutableStateOf(side.goes.toSet()) }
    val p = words.index.byId[id] ?: return
    val haptics = LocalHapticFeedback.current
    KitSheet(into, tint, Icons.Rounded.AccountTree, onDismiss, subtitle = "Who goes there with ${p.shown}") { close ->
        val blood = (side.goes + side.tied).filter { words.index.byId[it] != null }
        val own = side.own.filter { words.index.byId[it] != null }
        /** A group's name, and one tap to tick or untick all of it. */
        @Composable
        fun Head(text: String, group: List<String>) {
            val all = group.all { it in picked }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PanelLabel(text) }
                Row(
                    Modifier.padding(top = 12.dp).clip(RoundedCornerShape(10.dp)).background(tint.soft)
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); picked = if (all) picked - group.toSet() else picked + group }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (all) Icons.Rounded.RemoveDone else Icons.Rounded.DoneAll, null, Modifier.size(16.dp), tint = tint.ink)
                    Text(if (all) "None" else "All", style = MaterialTheme.typography.labelLarge, color = tint.ink, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        if (blood.isEmpty() && own.isEmpty()) SoftNote("Nobody else to take: ${p.shown} starts the tree alone.", Tint.NEUTRAL, Icons.Rounded.Info)
        (blood + own).forEach { pid ->
            val q = words.index.byId[pid] ?: return@forEach
            if (pid == blood.firstOrNull()) Head("Where ${p.shown} comes from", blood)
            if (pid == own.firstOrNull()) Head("${p.shown}'s own family", own)
            val on = pid in picked
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); picked = if (on) picked - pid else picked + pid }
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FamilyFace(q, 40.dp, "", null, false)
                Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                    Text(q.shown, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = listOfNotNull(
                        words.of(q).ifBlank { null }, "Also married into your side".takeIf { pid in side.tied },
                    ).joinToString(" · ")
                    if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (on) "Goes" else "Stays", Modifier.size(24.dp), tint = if (on) tint.color else MaterialTheme.colorScheme.outline)
            }
        }
        Spacer(Modifier.height(14.dp))
        MainButton(if (picked.isEmpty()) "Start with only ${p.shown}" else "Move ${picked.size}", Modifier.fillMaxWidth()) {
            var made: String? = null
            if (state.changeFamily { newId, now -> FamilyEdits.moveSide(saved, id, picked, newId, now).let { (list, c) -> made = c; list } }) {
                if (picked.isNotEmpty()) state.sayUndo("${picked.size} moved to $into") { state.vault.setFamily(saved); "Back as they were" }
                close { made?.let(onMoved) }
            }
        }
    }
}

// ---- adding and changing a person ----

/** "14/08/1968": the day first. */
internal fun parseFamilyDay(text: String): FamilyDate? {
    val n = text.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toInt() }
    // A day and month without the year ("20/12"), as contacts often keep a birthday, is a day too.
    if (n.size == 2) return FamilyDate(0, n[1], n[0]).takeIf { it.month in 1..12 && it.day in 1..31 }
    if (n.size != 3) return null
    val d = FamilyDate(n[2], n[1], n[0])
    return d.takeIf { it.month in 1..12 && it.day in 1..31 && it.year in 1800..2100 }
}

/** The day as read, and the calendar that picks one: what it hands back is kept like a typed day, 14/08/1968. */
@Composable
internal fun DayPick(parsed: FamilyDate?, tint: Tint, label: String, onPick: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        parsed?.let { Text(it.show(), style = MaterialTheme.typography.labelMedium, color = tint.ink, modifier = Modifier.padding(start = 6.dp)) }
        val at = parsed?.takeIf { it.year > 0 }?.let { com.arkhins.akashic.vault.Dates.of(it.year, it.month, it.day) } ?: 0L
        com.arkhins.akashic.ui.components.DatePickButton(at, tint, label) { picked ->
            val iso = com.arkhins.akashic.dev.isoDate(picked)
            onPick("${iso.substring(8, 10)}/${iso.substring(5, 7)}/${iso.substring(0, 4)}")
        }
    }
}

internal fun dayOf(d: FamilyDate): String = when {
    d.month !in 1..12 || d.day !in 1..31 -> ""
    d.year > 0 -> "${d.day.toString().padStart(2, '0')}/${d.month.toString().padStart(2, '0')}/${d.year}"
    else -> "${d.day.toString().padStart(2, '0')}/${d.month.toString().padStart(2, '0')}"
}

@Composable
fun FamilyEditScreen(state: AppState, id: String?, baseId: String, how: String) {
    val saved by state.vault.family.collectAsState()
    val people = remember(saved) { Family.withTwins(saved) }
    val contacts by state.vault.contacts.collectAsState()
    val scope = rememberCoroutineScope()
    val existing = remember(id) { id?.let { i -> people.firstOrNull { it.id == i } } }
    val base = remember(baseId) { people.firstOrNull { it.id == baseId } }
    val index = remember(people) { Family.Index(people) }
    val year = remember { ymd()[0] }
    // Someone who isn't family: a friend, a partner, a kind of your own.
    val tieMode = existing?.let { !it.kin } ?: how.startsWith("tie:")
    var tieKind by remember { mutableStateOf(existing?.tie ?: how.removePrefix("tie:").let { if (it == "own") "" else it }) }
    var tagText by remember { mutableStateOf("") }
    val allTags = remember(people, contacts) { (people.flatMap { it.tags } + contacts.flatMap { it.labels }).filter { it.isNotBlank() }.distinct().sorted() }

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
    // Whose child someone already in the tree is: one of their parents, alone or with one of that parent's husbands or wives.
    val childChoices = remember(existing?.id, people) {
        existing?.let { e ->
            val ps = e.parents.mapNotNull { index.byId[it] }
            val out = mutableListOf<List<String>>()
            if (ps.size == 2) out += ps.map { it.id }
            for (a in ps) {
                out += listOf(a.id)
                index.marriages(a.id).filter { it.id != e.id }.forEach { s -> out += listOf(a.id, s.id) }
            }
            out.distinctBy { it.toSet() }
        }.orEmpty()
    }
    var childOf by remember { mutableStateOf(existing?.parents.orEmpty()) }
    val parentsOfNew: List<String> = when {
        existing != null -> childOf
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
    // How they stand on the map, as kept for them or for whoever they are in another tree.
    var hideAs by remember { mutableStateOf(existing?.let { e -> listOf(e.hide) + saved.filter { o -> (o.id == e.sameAs || (o.sameAs == e.id && o.sameAs.isNotEmpty())) }.map { it.hide } }.orEmpty().let { all -> if (Family.HIDE_LINE in all) Family.HIDE_LINE else if (Family.HIDE_ONE in all) Family.HIDE_ONE else "" }) }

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
    // A husband or wife who is already in the tree: found under the name as it's typed, and married, not added again.
    var pick by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf<String?>(null) }
    var asNew by remember { mutableStateOf("") }
    var shareKids by remember { mutableStateOf(true) }
    val picked = pick?.let { index.byId[it] }
    val treeWords = rememberTreeWords(state, people)
    val matches = remember(people, p.name, pick, asNew) {
        val of = base?.takeIf { how == "spouse" && existing == null } ?: return@remember emptyList<FamilyPerson>()
        val q = p.name.trim()
        if (pick != null || q.isEmpty() || p.name == asNew) return@remember emptyList<FamilyPerson>()
        val wed = index.spousesOf(of.id).map { it.id }.toSet()
        people.filter { it.kin && it.known && it.id != of.id && it.tree == of.tree && it.id !in wed && it.shown.contains(q, ignoreCase = true) }
            .sortedWith(compareBy<FamilyPerson> { !it.shown.startsWith(q, ignoreCase = true) }.thenBy { it.shown.lowercase() }).take(6)
    }
    val whose = when (base?.gender) { "m" -> "his"; "f" -> "her"; else -> "their" }
    // Their children with nobody else: the two of them can be both parents, when that's how it is.
    val soleKids = remember(people, pick) {
        val of = base ?: return@remember emptyList<FamilyPerson>()
        val other = pick ?: return@remember emptyList<FamilyPerson>()
        if (Family.closeKin(index, of.id, other) != null) return@remember emptyList<FamilyPerson>()
        people.filter { c -> c.parents.size == 1 && !c.oneParent && c.id != of.id && c.id != other &&
            ((c.parents[0] == of.id && index.spousesOf(of.id).isEmpty()) || (c.parents[0] == other && index.spousesOf(other).isEmpty())) }
    }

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
    val worked = remember(people, existing?.id) { existing?.let { Family.Joined(people).relation(it.id) } }
    val canSave = (!tieMode || tieKind.isNotBlank()) && (!p.known || p.name.isNotBlank()) && (bornMode != "day" || bornDay.isBlank() || bornParsed != null) && (!p.died || diedMode != "day" || diedDay.isBlank() || diedParsed != null)

    /** The tree as it will be once this is saved, by the same rules the save uses. */
    fun outcome(myId: String, newId: () -> String): List<FamilyPerson> {
        val person = p.copy(
            id = myId, name = p.name.trim(), born = born, bornAbout = bornMode == "age" && bornAge > 0,
            diedOn = if (p.died) diedOn else FamilyDate(), notes = p.notes.trim(), relationEn = p.relationEn.trim(), relationTa = p.relationTa.trim(),
        ).let { q -> if (tieMode) q.copy(known = true, me = false, tie = tieKind.trim(), tieOf = existing?.tieOf ?: baseId) else q }
        val now = nowMillis()
        return if (tieMode && existing == null) FamilyEdits.add(people, person, FamilyEdits.How.ALONE, baseId.ifBlank { null }, newId = newId, now = now)
        else if (existing != null) FamilyEdits.change(people, person, if (showOrder) order else null, partner?.id, wed, newId, now, parents = childOf)
            .let { if (tieMode || person.me) it else FamilyEdits.hide(it, myId, hideAs, now) }
        else FamilyEdits.add(
            people, person,
            when (how) { "parent" -> FamilyEdits.How.PARENT; "spouse" -> FamilyEdits.How.SPOUSE; "child" -> FamilyEdits.How.CHILD; "sibling" -> FamilyEdits.How.SIBLING; else -> FamilyEdits.How.ALONE },
            baseId.ifBlank { null }, otherParent, if (showOrder) order else 0, inAll, if (partner != null) wed else 0, newId, now,
            alone = how == "child" && otherParent == null && spouses.isNotEmpty(),
        )
    }

    fun save() {
        if (state.changeFamily { newId, _ -> outcome(existing?.id ?: newId(), newId) }) state.pop()
    }

    fun marry(other: FamilyPerson) {
        val of = base ?: return
        val share = shareKids && soleKids.isNotEmpty()
        if (state.changeFamily { newId, now -> FamilyEdits.marry(people, of.id, other.id, if (partner != null) wed else 0, share, newId, now) }) {
            state.pop()
            state.sayUndo("${of.shown} and ${other.shown} married") { state.vault.setFamily(saved); "Back as they were" }
        }
    }

    // Brothers and sisters as they'll stand after the save: nothing is guessed, it's the save run on a copy.
    val lineUp = remember(people, p.known, p.name, p.gender, order, inAll, otherParent, childOf, showOrder) {
        if (!showOrder) emptyList() else runCatching {
            var n = 0
            val self = existing?.id ?: "preview-self"
            FamilyEdits.lineUp(outcome(self) { "preview-${n++}" }, self).map { it to (it.id == self) }
        }.getOrDefault(emptyList())
    }

    Page(bottomBar = { MainButton(if (picked != null) "Marry ${picked.shown}" else "Save", Modifier.fillMaxWidth(), enabled = picked != null || canSave) { if (picked != null) marry(picked) else save() } }) {
        TopBar({ state.pop() }) {
            if (existing != null) ToolbarAction(Icons.Rounded.DeleteOutline, "Take out of the tree", danger = true) { confirm = true }
        }
        val title = existing?.shown ?: if (tieMode) tieLabel(tieKind).let { "A " + it.lowercase() } else when (how) {
            "me" -> "You"; "parent" -> "A parent"; "spouse" -> "A spouse"; "child" -> "A child"; "sibling" -> "A brother or sister"; else -> "Someone new"
        }
        PageHeader(title, subtitle = base?.let { "Of ${it.shown}" } ?: if (existing == null) "Yggdrasil" else "Edit") {
            if (picked != null) FamilyFace(picked, 60.dp, Family.tag(picked, ymd()), null, picked.contactId.isNotBlank())
            else FamilyFace(p.copy(born = born), 60.dp, Family.tag(p.copy(born = born, bornAbout = bornMode == "age", diedOn = diedOn), ymd()), null, p.contactId.isNotBlank())
        }
        if (tieMode) {
            Section("Who they are")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TIE_KINDS.forEach { k -> Chip(k.label, k.tint, selected = tieKind == k.id) { tieKind = k.id } }
                Chip("Your own…", Tint.CLOUD, selected = TIE_KINDS.none { it.id == tieKind }) { if (TIE_KINDS.any { it.id == tieKind }) tieKind = "" }
            }
            if (TIE_KINDS.none { it.id == tieKind }) Group { row { FormField(Icons.Rounded.Star, Tint.CLOUD, "Kind of tie", tieKind, { tieKind = it }, "Teacher, landlord, doctor…", capitalize = true) } }
        }
        if (picked != null) Group {
            row {
                Box(Modifier.padding(horizontal = 10.dp, vertical = 3.dp)) {
                    PersonRow(picked, treeWords.of(picked), Tint.FAMILY, trailing = { MiniAction(Icons.Rounded.Close, "Choose someone else", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant) { pick = null } }) { pick = null }
                }
            }
        }
        else Group {
            if (!tieMode) row { FormToggle(Icons.Rounded.PersonSearch, Tint.FAMILY, "Known", p.known) { p = p.copy(known = it) } }
            if (p.known) row { FormField(Icons.Rounded.Badge, Tint.FAMILY, "Name", p.name, { p = p.copy(name = it) }, capitalize = true) }
            // Already in the tree under that name: a tap marries them, and nobody is added twice.
            matches.forEach { q ->
                val kin = base?.let { Family.closeKin(index, it.id, q.id) }
                row {
                    Box(Modifier.padding(horizontal = 10.dp, vertical = 1.dp)) {
                        PersonRow(q, treeWords.of(q), Tint.FAMILY, trailing = kin?.let { k -> { Chip("${whose.replaceFirstChar { it.uppercaseChar() }} $k", Tint.API) } }) { if (kin != null) asking = q.id else pick = q.id }
                    }
                }
            }
            if (matches.isNotEmpty()) row { LinkRow(Icons.Rounded.PersonAdd, Tint.NEUTRAL, "Add “${p.name.trim()}” as someone new") { asNew = p.name } }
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
        if (partner != null && !tieMode) {
            val count = index.marriages(partner.id).size + if (existing == null) 1 else 0
            val who = when ((picked ?: p).gender) { "m" -> "husband"; "f" -> "wife"; else -> "spouse" }
            Section("Marriage")
            Group {
                row {
                    Stepper(Icons.Rounded.Favorite, if (wed > 0) "${Family.ordinal(wed)} $who of ${partner.shown}" else "Order not set", "$count marriages", wed, 1) { wed = it.coerceAtMost(count) }
                }
            }
        }
        if (picked != null && soleKids.isNotEmpty()) Group {
            row { FormToggle(Icons.Rounded.ChildCare, Tint.FAMILY, "Children of both", shareKids, detail = soleKids.joinToString(", ") { it.shown }) { shareKids = it } }
        }
        if (how == "child" && spouses.isNotEmpty() && existing == null) {
            Section("Child of")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                spouses.forEach { s -> Chip("${base?.shown} & ${s.shown}", Tint.FAMILY, selected = otherParent == s.id) { otherParent = s.id } }
                Chip("${base?.shown} alone", Tint.FAMILY, selected = otherParent == null) { otherParent = null }
            }
        }
        if (existing != null && childChoices.size > 1) {
            Section("Child of")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                childChoices.forEach { c ->
                    val names = c.map { index.byId[it]?.shown.orEmpty() }
                    Chip(if (c.size == 1) "${names[0]} alone" else names.joinToString(" & "), Tint.FAMILY, selected = c.toSet() == childOf.toSet()) {
                        childOf = c
                        // Their place in the line they move to: the one they had, back home, else after the others there.
                        order = if (c.toSet() == existing.parents.toSet()) existing.birthOrder
                            else index.childrenOf(c).filter { it.id != existing.id }.let { o -> max(o.maxOfOrNull { it.birthOrder } ?: 0, o.size) + 1 }.coerceAtMost(FamilyEdits.MOST)
                    }
                }
            }
        }
        if (picked == null) {
            if (showOrder && !tieMode) {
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
                    "day" -> row { FormField(Icons.Rounded.Event, Tint.FAMILY, "Birthday", dayDigits(bornDay), { v -> bornDay = slashed(v.filter { it.isDigit() }.take(8)) }, "DD-MM-YYYY or DD-MM", keyboardType = KeyboardType.Number, visualTransformation = DayDashes, error = if (dayDigits(bornDay).length == 8 && bornParsed == null) "Not a real day" else null, trailing = { DayPick(bornParsed, Tint.FAMILY, "birthday") { bornDay = it } }) }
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
            // Kept off the map, not taken out: their name, photos and dates come back when shown again.
            if (!tieMode && existing != null && !p.me) {
                Section("On the map")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Shown", Tint.FAMILY, selected = hideAs.isEmpty()) { hideAs = "" }
                    Chip("Hide this person", Tint.NEUTRAL, selected = hideAs == Family.HIDE_ONE) { hideAs = Family.HIDE_ONE }
                    Chip("Hide their line", Tint.NEUTRAL, selected = hideAs == Family.HIDE_LINE) { hideAs = Family.HIDE_LINE }
                }
            }
            Section("More")
            Group {
                val linked = contacts.firstOrNull { it.id == p.contactId }
                row { LinkRow(Icons.Rounded.Contacts, Tint.CONTACT, linked?.name ?: "Link a contact", if (linked != null) "Call and chat from their page" else "Fills in the name, birthday and photo") { linking = true } }
                if (!tieMode) row { FormField(Icons.Rounded.AutoAwesome, Tint.FAMILY, "Relation in English", p.relationEn, { p = p.copy(relationEn = it) }, worked?.en ?: "Worked out from the tree", capitalize = true) }
                if (!tieMode) row { FormField(Icons.Rounded.Translate, Tint.FAMILY, "Relation in Tamil", p.relationTa, { p = p.copy(relationTa = it) }, worked?.ta ?: "Worked out from the tree", capitalize = true) }
                row { FormRow(Icons.Rounded.Notes, Tint.FAMILY, "Notes") { BareField(p.notes, { p = p.copy(notes = it) }, "Anything to remember", singleLine = false, maxLines = 8) } }
                if (!tieMode && (how == "me" || existing != null) && existing?.sameAs.isNullOrEmpty()) row { FormToggle(Icons.Rounded.MyLocation, Tint.CONTACT, "This is me", p.me) { p = p.copy(me = it) } }
            }
            // Your own marks, like a contact's labels: "Wedding guests".
            Section("Tags")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                p.tags.forEach { t -> Chip("$t  ×", Tint.PROJECT, selected = true) { p = p.copy(tags = p.tags - t) } }
                allTags.filter { it !in p.tags }.forEach { t -> Chip("+ $t", Tint.PROJECT) { p = p.copy(tags = p.tags + t) } }
            }
            Group {
                row {
                    FormField(Icons.Rounded.Sell, Tint.PROJECT, "New tag", tagText, { tagText = it }, "Wedding guests", capitalize = true, trailing = {
                        if (tagText.isNotBlank()) Chip("Add", Tint.PROJECT) { val t = tagText.trim(); if (t !in p.tags) p = p.copy(tags = p.tags + t); tagText = "" }
                    })
                }
            }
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
        // The contact's birthday, with or without its year, when the tree has none for them yet.
        if (!born.known && b != null && b.valid) {
            bornDay = dayOf(FamilyDate(b.year.coerceAtLeast(0), b.month, b.day))
            bornMode = "day"
        }
        if (next.photos.isEmpty()) c.photo?.let { ph -> next = next.copy(photos = listOf(FamilyPhoto(id = "c" + c.id, image = ph))) }
        p = next
    }
    if (confirm && existing != null) TakeOut(state, existing, people, onCancel = { confirm = false }) { confirm = false; state.pop() }
    // Their own father, a grandchild, a sister: the tree takes it, and asks first so it isn't a slip of the thumb.
    asking?.let { id ->
        val q = index.byId[id]
        val kin = base?.let { Family.closeKin(index, it.id, id) }
        if (q == null || base == null || kin == null) asking = null
        else ConfirmSheet("Marry $whose $kin?", "${q.shown} is ${base.shown}'s $kin.", "Choose ${q.shown}", Icons.Rounded.Favorite, danger = false, onCancel = { asking = null }) { pick = id; asking = null }
    }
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
internal fun ContactPicker(contacts: List<ContactItem>, suggest: String, make: (name: String, number: String) -> ContactItem, onDismiss: () -> Unit, onUnlink: (() -> Unit)?, onPick: (ContactItem) -> Unit) {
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
            // The list keeps its room while the search narrows it, so the sheet doesn't shrink and drop under the finger.
            val window = androidx.compose.ui.platform.LocalWindowInfo.current
            val roomy = with(LocalDensity.current) { (window.containerSize.height * 0.6f).toDp() }
            Column(Modifier.heightIn(min = roomy)) {
            if (shown.isEmpty()) Text("Nobody by that name or number", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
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
            // Someone in two trees is one person.
            val own = people.filter { it.sameAs.isEmpty() }
            val known = own.count { it.known }
            Text(if (people.isEmpty()) "Your family tree · start with you" else "$known ${if (known == 1) "person" else "people"}" + (own.size - known).let { if (it > 0) " · $it not known yet" else "" },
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
