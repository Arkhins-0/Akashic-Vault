package com.arkhins.akashic.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arkhins.akashic.vault.Dates
import com.arkhins.akashic.vault.IdDocItem
import com.arkhins.akashic.vault.IdKinds

// ---- the ID drawn like the real card ----

/**
 * How a kind of ID looks: the wash across the card from left to right, the two sets of fine waves printed on it
 * (as on the real cards), the accent for the kind's name, line and caption, and the words in its heading.
 * No emblems or official logos, so the drawing can't pass for the card itself.
 */
private class CardLook(
    val wash: List<Color>,
    val waves: Pair<Color, Color>,
    val accent: Color,
    val stripe: List<Color>,
    val head: String,
    val sub: String?,
    val brand: String,
    val tag: String,
    val backHead: String = head,
    /** The brand drawn as a filled tag: a family card's type code, printed large. */
    val badge: Boolean = false,
)

/** The codes a Tamil Nadu smart family card prints for what the family draws. */
internal val rationTypes = listOf("PHH", "PHH-AAY", "NPHH", "NPHH-S", "NPHH-NC")

private fun rationType(d: IdDocItem): String = d.more.firstOrNull { it.label.equals("Card type", true) }?.value.orEmpty().trim().uppercase()

/** True for a Tamil Nadu family card: by who issued it, its address, or a type code only that state prints. */
private fun tamilNadu(d: IdDocItem): Boolean = d.kind == IdKinds.RATION && (
    d.issuer.contains("tamil", true) || d.address.replace(" ", "").contains("tamilnadu", true) || rationType(d) in listOf("PHH-AAY", "NPHH-S", "NPHH-NC")
)

private fun c(argb: Long) = Color(argb)

private fun cardLook(d: IdDocItem): CardLook = when (d.kind) {
    IdKinds.AADHAAR -> CardLook(
        listOf(c(0xFFFFFEFC), c(0xFFFFFCF6), c(0xFFFFF5E8)), c(0xFFFF9933).copy(alpha = 0.22f) to c(0xFF138808).copy(alpha = 0.14f),
        c(0xFFB91C1C), listOf(c(0xFFFF9933), c(0xFFFF9933), c(0xFFE5E7EB), c(0xFFE5E7EB), c(0xFF138808), c(0xFF138808)),
        "GOVERNMENT OF INDIA", null, "Aadhaar", "My Aadhaar, my identity", backHead = "UNIQUE IDENTIFICATION AUTHORITY OF INDIA",
    )
    IdKinds.PAN -> CardLook(
        listOf(c(0xFFFBFDFF), c(0xFFF1F7FF), c(0xFFDFECFF), c(0xFFCFE2FF)), c(0xFF2563EB).copy(alpha = 0.16f) to c(0xFF0EA5E9).copy(alpha = 0.10f),
        c(0xFF1D4ED8), listOf(c(0xFF1D4ED8), c(0xFF60A5FA), Color.Transparent),
        "INCOME TAX DEPARTMENT", "GOVT. OF INDIA", "PAN", "Permanent Account Number Card",
    )
    IdKinds.VOTER -> CardLook(
        listOf(c(0xFFFFFEFB), c(0xFFFFF8EC), c(0xFFFFE9C7), c(0xFFFFD9A3)), c(0xFFEC5F46).copy(alpha = 0.18f) to c(0xFFEC5F46).copy(alpha = 0.09f),
        c(0xFFC2410C), listOf(c(0xFFC2410C), c(0xFFFB923C), Color.Transparent),
        "ELECTION COMMISSION OF INDIA", "ELECTOR PHOTO IDENTITY CARD", "EPIC", "Elector Photo Identity Card",
    )
    IdKinds.DL -> CardLook(
        listOf(c(0xFFFBFEFD), c(0xFFEFFBF8), c(0xFFD9F5EE), c(0xFFC6EFE5)), c(0xFF0D9488).copy(alpha = 0.17f) to c(0xFF22C55E).copy(alpha = 0.09f),
        c(0xFF0F766E), listOf(c(0xFF0F766E), c(0xFF5EEAD4), Color.Transparent),
        "INDIAN UNION DRIVING LICENCE", d.issuer.uppercase().ifBlank { null }, "DL", "Indian Union Driving Licence",
    )
    // Green and white as the smart family card is: the department above, "Family Card" in the band's green.
    // Front: the state and the department, the type code large. Back: the family, the shop and the number.
    IdKinds.RATION -> CardLook(
        listOf(c(0xFFFCFEF9), c(0xFFF3FBEA), c(0xFFE6F6D6), c(0xFFD7F0C2)), c(0xFF15803D).copy(alpha = 0.16f) to c(0xFF65A30D).copy(alpha = 0.10f),
        c(0xFF166534), listOf(c(0xFF166534), c(0xFF166534), c(0xFF86EFAC), Color.Transparent),
        if (tamilNadu(d)) "GOVERNMENT OF TAMIL NADU" else "CIVIL SUPPLIES & CONSUMER PROTECTION",
        if (tamilNadu(d)) "CIVIL SUPPLIES & CONSUMER PROTECTION" else d.issuer.uppercase().ifBlank { null },
        rationType(d).ifBlank { "Family Card" }, "Smart Ration Card",
        backHead = if (d.members.isEmpty()) "FAMILY CARD" else "FAMILY MEMBERS · ${d.members.size}",
        badge = rationType(d).isNotBlank(),
    )
    // The passport's navy, with its gold for the name.
    IdKinds.PASSPORT -> CardLook(
        listOf(c(0xFFFBFCFF), c(0xFFF0F3FB), c(0xFFE0E7F6), c(0xFFD2DCF1)), c(0xFF1E3A8A).copy(alpha = 0.15f) to c(0xFFB45309).copy(alpha = 0.08f),
        c(0xFF1E3A8A), listOf(c(0xFF1E3A8A), c(0xFFB45309), Color.Transparent),
        "REPUBLIC OF INDIA", d.issuer.uppercase().ifBlank { null }, "Passport", "Passport · Republic of India",
    )
    IdKinds.ABHA -> CardLook(
        listOf(c(0xFFFFFDFB), c(0xFFFFF5EE), c(0xFFFEE7DA), c(0xFFFDDCC8)), c(0xFFEA580C).copy(alpha = 0.15f) to c(0xFF1D4ED8).copy(alpha = 0.08f),
        c(0xFFC2410C), listOf(c(0xFFC2410C), c(0xFF1D4ED8), Color.Transparent),
        "AYUSHMAN BHARAT HEALTH ACCOUNT", null, "ABHA", "Ayushman Bharat Health Account",
    )
    else -> CardLook(
        listOf(c(0xFFFBFEFF), c(0xFFF0FAFD), c(0xFFDBF3FA), c(0xFFCBEDF7)), c(0xFF0891B2).copy(alpha = 0.16f) to c(0xFF06B6D4).copy(alpha = 0.09f),
        c(0xFF0E7490), listOf(c(0xFF0E7490), c(0xFF67E8F9), Color.Transparent),
        d.issuer.ifBlank { d.kindInfo.issuerHint }.uppercase().ifBlank { "GOVERNMENT OF INDIA" }, null, d.kindInfo.label, d.title,
    )
}

/** The short name of the relation as the card prints it. */
private fun relationLabel(d: IdDocItem): String = when (d.kind) {
    IdKinds.PAN -> "Father's name"
    IdKinds.VOTER -> "Father / husband"
    IdKinds.DL -> "S/D/W of"
    IdKinds.RATION -> "Father / husband"
    IdKinds.PASSPORT -> "Father"
    IdKinds.AADHAAR -> "Care of"
    else -> d.kindInfo.relation ?: "Relation"
}

private fun day(t: Long) = if (t > 0) Dates.field(t).replace('-', '/') else ""

/** The facts beside the photo on the front, and those printed on the back, each as (label, value), only those it has. */
private fun frontFacts(d: IdDocItem): List<Pair<String, String>> = when (d.kind) {
    IdKinds.AADHAAR -> listOf("DOB" to day(d.dob), "Gender" to d.gender)
    IdKinds.PAN -> listOf("Father's name" to d.relation, "DOB" to day(d.dob))
    IdKinds.VOTER -> listOf(relationLabel(d) to d.relation, "Gender" to d.gender)
    IdKinds.DL -> listOf("DOB" to day(d.dob), "Valid (NT)" to day(d.validTill), "Blood group" to d.more.firstOrNull { it.label == "Blood group" }?.value.orEmpty())
    IdKinds.RATION -> listOf(relationLabel(d) to d.relation, "DOB" to day(d.dob))
    IdKinds.PASSPORT -> listOf("DOB" to day(d.dob), "Gender" to d.gender, "Valid till" to day(d.validTill))
    else -> listOf("DOB" to day(d.dob), "Valid till" to day(d.validTill), "Gender" to d.gender)
}.filter { it.second.isNotBlank() }.take(3)

private fun backFacts(d: IdDocItem): List<Pair<String, String>> {
    fun more(label: String) = d.more.firstOrNull { it.label == label }?.value.orEmpty()
    return when (d.kind) {
        IdKinds.AADHAAR -> listOf("Care of" to d.relation)
        IdKinds.PAN -> listOf("Aadhaar linked" to more("Aadhaar linked"), "Issued on" to day(d.issuedOn))
        IdKinds.VOTER -> listOf("DOB" to day(d.dob))
        IdKinds.DL -> listOf(
            relationLabel(d) to d.relation, "Issued on" to day(d.issuedOn), "First issued" to more("First issued"),
            "Classes" to more("Vehicle classes"), "Valid (TR)" to more("Valid (transport)"), "Organ donor" to more("Organ donor"),
        )
        IdKinds.RATION -> listOf("Fair price shop" to more("Fair price shop"), "Taluk" to more("Taluk"))
        IdKinds.PASSPORT -> listOf(relationLabel(d) to d.relation, "Spouse" to more("Spouse"), "File number" to more("File number"))
        else -> listOf(relationLabel(d) to d.relation, "Issued on" to day(d.issuedOn))
    }.filter { it.second.isNotBlank() }
}

/** Draws the fine waves: rings of ellipses around a point off the card's edge, as security print does. */
private fun DrawScope.waves(color: Color, cx: Float, cy: Float, stretch: Float, step: Float, width: Float) {
    var ry = step
    val far = size.width * 2.6f
    while (ry * stretch < far) {
        val rx = ry * stretch
        drawOval(color, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2), style = Stroke(width))
        ry += step
    }
}

/** An ID as a small picture of itself for a list row: its kind's wash and line, a face, and the kind's short mark. */
@Composable
internal fun IdMiniCard(d: IdDocItem) {
    val look = remember(d) { cardLook(d) }
    Box(
        Modifier.size(width = 50.dp, height = 32.dp).clip(RoundedCornerShape(6.dp)).background(Brush.horizontalGradient(look.wash))
            .border(0.5.dp, Color.Black.copy(alpha = 0.10f), RoundedCornerShape(6.dp)),
    ) {
        Box(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp).fillMaxWidth().height(1.5.dp).clip(RoundedCornerShape(1.dp)).background(Brush.horizontalGradient(look.stripe)))
        Box(
            Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = 4.dp).size(width = 11.dp, height = 15.dp).clip(RoundedCornerShape(2.dp))
                .background(Brush.verticalGradient(listOf(c(0xFFE5E7EB), c(0xFFD1D5DB)))),
            contentAlignment = Alignment.BottomCenter,
        ) { Icon(Icons.Rounded.Person, null, Modifier.size(11.dp), tint = c(0xFF9CA3AF)) }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 5.dp), horizontalAlignment = Alignment.End) {
            Box(Modifier.size(width = 22.dp, height = 2.5.dp).clip(RoundedCornerShape(1.dp)).background(look.accent.copy(alpha = 0.85f)))
            Spacer(Modifier.height(2.5.dp))
            Box(Modifier.size(width = 15.dp, height = 2.5.dp).clip(RoundedCornerShape(1.dp)).background(Color.Black.copy(alpha = 0.22f)))
        }
    }
}

/**
 * The ID drawn like the real card, in its own colours, light in every theme as a card is. A tap turns it over
 * to the back (when the back has anything); a tap on an Aadhaar's number shows or hides it.
 */
@Composable
internal fun IdRealCard(
    d: IdDocItem, face: ImageBitmap?, shown: Boolean, turned: Boolean = false,
    modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), onTap: (() -> Unit)? = null, onNumber: () -> Unit,
) {
    val look = remember(d) { cardLook(d) }
    val haptics = LocalHapticFeedback.current
    val back = remember(d) { backFacts(d) }
    val ration = d.kind == IdKinds.RATION
    // A family card's number is on its back, and its address on the front.
    val hasBack = back.isNotEmpty() || d.members.isNotEmpty() || if (ration) d.number.isNotBlank() else d.address.isNotBlank()
    var flipped by remember { mutableStateOf(turned) }
    val turn by animateFloatAsState(if (flipped && hasBack) 180f else 0f, tween(550))
    val density = LocalDensity.current.density
    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(
        modifier.fillMaxWidth().widthIn(max = 460.dp).aspectRatio(1.586f)
            .graphicsLayer { rotationY = turn; cameraDistance = 14f * density }
            .clip(shape)
            .clickable(enabled = hasBack || onTap != null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (onTap != null) onTap() else flipped = !flipped
            },
    ) {
        val u = maxWidth.value / 400f
        fun s(v: Float) = (v * u).sp
        val ink = c(0xFF111827)
        val soft = c(0xFF374151)
        val quiet = c(0xFF9CA3AF)
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { if (turn > 90f) rotationY = 180f }
                .background(Brush.horizontalGradient(look.wash))
                .drawBehind {
                    val px = density
                    waves(look.waves.first, size.width * 1.12f, size.height * 0.55f, 2.45f, 6f * px * u, 0.8f * px)
                    waves(look.waves.second, -size.width * 0.10f, size.height * 1.2f, 2.35f, 7f * px * u, 0.8f * px)
                }
                .border(1.dp, Color.Black.copy(alpha = 0.06f), shape),
        ) {
            val front = turn <= 90f
            Column(Modifier.fillMaxSize().padding(horizontal = (20 * u).dp, vertical = (16 * u).dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(if (front) look.head else look.backHead, color = soft, fontSize = s(10f), fontWeight = FontWeight.Bold, letterSpacing = (1.5f * u).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (front && look.sub != null) Text(look.sub, color = quiet, fontSize = s(9f), fontWeight = FontWeight.SemiBold, letterSpacing = (1.2f * u).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (front && look.badge) Text(
                        look.brand, color = Color.White, fontSize = s(13f), fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape((7 * u).dp)).background(look.accent).padding(horizontal = (9 * u).dp, vertical = (2 * u).dp),
                    )
                    else if (front) Text(look.brand, color = look.accent, fontSize = s(15f), fontWeight = FontWeight.Bold, maxLines = 1)
                    // A family card's number heads its back, which leaves the foot's room to the names.
                    else if (ration && d.number.isNotBlank()) Text(d.shownNumber, color = ink, fontSize = s(15f), fontWeight = FontWeight.SemiBold, letterSpacing = (1.5f * u).sp, maxLines = 1)
                }
                Box(Modifier.padding(top = (10 * u).dp).fillMaxWidth().height(2.dp).clip(RoundedCornerShape(2.dp)).background(Brush.horizontalGradient(look.stripe)))
                if (front) {
                    Row(Modifier.padding(top = (14 * u).dp), verticalAlignment = Alignment.CenterVertically) {
                        if (face != null) {
                            // The QR keeps the portrait photo squeezed into a small square: drawn back at the printed
                            // card's 3:4 it gets its real shape again. A photo already upright keeps its own.
                            val own = face.width.toFloat() / face.height.coerceAtLeast(1)
                            val square = own in 0.92f..1.08f
                            Image(
                                face, "Photo", Modifier.width((88 * u).dp).aspectRatio(if (square) 0.78f else own.coerceIn(0.6f, 1f))
                                    .clip(RoundedCornerShape((9 * u).dp)).background(Color.White),
                                contentScale = if (square) ContentScale.FillBounds else ContentScale.Crop,
                                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                            )
                        } else {
                            Box(Modifier.width((88 * u).dp).aspectRatio(0.78f).clip(RoundedCornerShape((9 * u).dp)).background(Brush.verticalGradient(listOf(c(0xFFE5E7EB), c(0xFFD1D5DB)))), contentAlignment = Alignment.BottomCenter) {
                                Icon(Icons.Rounded.Person, null, Modifier.fillMaxWidth(0.95f).aspectRatio(1f), tint = quiet)
                            }
                        }
                        Spacer(Modifier.width((16 * u).dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name.ifBlank { "No name yet" }, color = if (d.name.isBlank()) quiet else ink, fontSize = s(17f), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = s(20f))
                            Facts(frontFacts(d), u, quiet, ink)
                            if (ration && d.address.isNotBlank()) {
                                Text("ADDRESS", color = quiet, fontSize = s(9f), fontWeight = FontWeight.SemiBold, letterSpacing = (1.1f * u).sp, maxLines = 1, modifier = Modifier.padding(top = (7 * u).dp))
                                Text(d.address.replace('\n', ' '), color = soft, fontSize = s(10.5f), lineHeight = s(14f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else {
                    Column(Modifier.padding(top = (14 * u).dp).fillMaxWidth(0.86f)) {
                        if (back.isNotEmpty()) Facts(back, u, quiet, ink)
                        // A ration card's members, two columns of names, as the back of the card lists them.
                        if (d.members.isNotEmpty()) {
                            val names = d.members.take(10)
                            val half = (names.size + 1) / 2
                            Row(Modifier.padding(top = (8 * u).dp)) {
                                listOf(names.take(half), names.drop(half)).forEach { col ->
                                    Column(Modifier.weight(1f)) {
                                        col.forEach { n -> Text("•  $n", color = ink, fontSize = s(11.5f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = s(16f)) }
                                    }
                                }
                            }
                        }
                        if (d.address.isNotBlank() && d.members.isEmpty() && !ration) {
                            Text("ADDRESS", color = quiet, fontSize = s(9f), fontWeight = FontWeight.SemiBold, letterSpacing = (1.2f * u).sp, modifier = Modifier.padding(top = if (back.isEmpty()) 0.dp else (10 * u).dp))
                            Text(d.address, color = soft, fontSize = s(12.5f), lineHeight = s(19f), maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
            // The number, the fine line and the caption, at the foot of both sides.
            if (!(ration && front && d.address.isNotBlank())) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = (20 * u).dp).padding(bottom = (12 * u).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val aadhaar = d.kind == IdKinds.AADHAAR
                val number = if (aadhaar && !shown) d.maskedNumber else d.shownNumber.ifBlank { d.maskedNumber }
                val text = buildAnnotatedString {
                    if (number.isBlank()) withStyle(SpanStyle(color = quiet)) { append("No number yet") }
                    else if (aadhaar && !shown && number.startsWith("XXXX XXXX")) {
                        withStyle(SpanStyle(color = quiet)) { append("XXXX XXXX") }
                        append(number.removePrefix("XXXX XXXX"))
                    } else append(number)
                }
                if (!ration) Text(
                    text, color = ink, maxLines = 1, textAlign = TextAlign.Center,
                    style = TextStyle(fontSize = s(22f), fontWeight = FontWeight.SemiBold, letterSpacing = (4f * u).sp, fontFeatureSettings = "tnum"),
                    modifier = if (aadhaar && d.number.isNotEmpty()) Modifier.clip(RoundedCornerShape(8.dp)).clickable(remember { MutableInteractionSource() }, null) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onNumber()
                    }.padding(horizontal = 6.dp) else Modifier,
                )
                Box(Modifier.padding(top = (7 * u).dp, bottom = (5 * u).dp).fillMaxWidth(0.78f).height(1.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, look.accent, look.accent, look.accent, look.accent, Color.Transparent))))
                // The back of a Tamil Nadu card ends with where to ask: the portal and its two helplines.
                Text(if (!front && tamilNadu(d)) "tnpds.gov.in · 1967 · 1800 425 5901" else look.tag, color = look.accent, fontSize = s(10.5f), letterSpacing = (0.5f * u).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Facts(facts: List<Pair<String, String>>, u: Float, quiet: Color, ink: Color) {
    if (facts.isEmpty()) return
    // Three to a line, so a licence's back with six facts still fits.
    facts.chunked(3).forEach { line -> Row(Modifier.padding(top = (8 * u).dp), horizontalArrangement = Arrangement.spacedBy((18 * u).dp)) {
        line.forEach { (k, v) ->
            Column(Modifier.widthIn(max = (150 * u).dp)) {
                Text(k.uppercase(), color = quiet, fontSize = (9 * u).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (1.1f * u).sp, maxLines = 1)
                Text(v, color = ink, fontSize = (13 * u).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            }
        }
    } }
}

// ---- a picture full screen: pinch, drag, double-tap ----

/**
 * A picture over the whole screen on black: pinch to zoom (up to 8 times), drag to move about, double-tap to
 * zoom in where tapped or back out. With [tabs] (Front, Back), a tab switches the picture.
 */
@Composable
internal fun ZoomViewer(
    picture: ImageBitmap,
    title: String,
    tabs: List<String>,
    at: Int,
    onTab: (Int) -> Unit,
    onDismiss: () -> Unit,
    /** Pictures to swipe through with no tab each: the corner then says which one this is. */
    count: Int = 0,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val haptics = LocalHapticFeedback.current
        var scale by remember(picture) { mutableStateOf(1f) }
        var offset by remember(picture) { mutableStateOf(Offset.Zero) }
        var area by remember { mutableStateOf(IntSize.Zero) }
        // Several pictures: a sideways swipe on one that isn't zoomed goes to the next, or the one before.
        val many = maxOf(tabs.size, count)
        var swipe by remember(picture) { mutableStateOf(0f) }
        val far = with(LocalDensity.current) { 56.dp.toPx() }
        val go by androidx.compose.runtime.rememberUpdatedState(onTab)
        fun clamp(o: Offset, s: Float): Offset {
            val mx = area.width * (s - 1f) / 2f
            val my = area.height * (s - 1f) / 2f
            return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Image(
                picture, title, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().onSizeChanged { area = it }
                    .pointerInput(picture, many, at) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            do { val e = awaitPointerEvent(PointerEventPass.Initial) } while (e.changes.any { it.pressed })
                            val to = when { swipe < -far -> at + 1; swipe > far -> at - 1; else -> at }
                            swipe = 0f
                            if (to != at && to in 0 until many) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); go(to) }
                        }
                    }
                    .pointerInput(picture, many) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val s = (scale * zoom).coerceIn(1f, 8f)
                            swipe = if (many > 1 && scale <= 1.01f && s <= 1.01f) swipe + pan.x else 0f
                            val z = s / scale
                            val fromMiddle = centroid - Offset(area.width / 2f, area.height / 2f)
                            offset = clamp(fromMiddle * (1f - z) + offset * z + pan, s)
                            scale = s
                        }
                    }
                    .pointerInput(picture) {
                        detectTapGestures(onDoubleTap = { p ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (scale > 1.05f) { scale = 1f; offset = Offset.Zero }
                            else {
                                val s = 3f
                                offset = clamp((Offset(area.width / 2f, area.height / 2f) - p) * (s - 1f), s)
                                scale = s
                            }
                        })
                    }
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x + swipe; translationY = offset.y },
            )
            Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ViewerAction(Icons.Rounded.Close, "Close") { onDismiss() }
                Spacer(Modifier.width(10.dp))
                if (tabs.size > 1) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tabs.forEachIndexed { i, t ->
                            val on = i == at
                            Text(
                                t, color = if (on) Color.Black else Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.14f))
                                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTab(i) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                } else {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
            }
            if (count > 1) Text(
                "${at + 1} / $count", color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(16.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

/** A round white-on-glass button for the viewer's bar. */
@Composable
internal fun ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    IconButton({ haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }, Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.14f))) {
        Icon(icon, label, tint = Color.White)
    }
}
