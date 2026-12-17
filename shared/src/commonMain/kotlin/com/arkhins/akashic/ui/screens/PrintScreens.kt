package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.A4Pdf
import com.arkhins.akashic.vault.Attachment
import com.arkhins.akashic.vault.DocPhoto
import com.arkhins.akashic.vault.IdDocItem
import com.arkhins.akashic.vault.Jpeg
import com.arkhins.akashic.vault.Paper
import com.arkhins.akashic.vault.PrintDoc
import com.arkhins.akashic.vault.SidesLayout
import com.arkhins.akashic.vault.Vault
import com.arkhins.akashic.vault.VehicleItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A kept photo as a JPEG a PDF can hold: as it is when it already is one, else made into one. */
private fun jpegOf(a: Attachment?): Jpeg? {
    val bytes = a?.let { runCatching { Vault.unb64(it.data) }.getOrNull() } ?: return null
    return Jpeg.read(bytes) ?: Images.pixels(bytes, DocPhoto.MOST_SIDE)?.let { Images.jpeg(it, 88) }?.let(Jpeg::read)
}

/** A whole-page document as sheets: each page of a PDF drawn at 300 dpi, or the photo of the page. */
private fun pagesOf(a: Attachment?): List<Jpeg> {
    if (a == null) return emptyList()
    if (!a.isPdf) return listOfNotNull(jpegOf(a))
    val bytes = runCatching { Vault.unb64(a.data) }.getOrNull() ?: return emptyList()
    return Images.pdfPages(bytes, Paper.A4.heightPx).orEmpty().mapNotNull(Jpeg::read)
}

/** A document ready for the sheet: its sides at the paper's size, its whole pages on their own. */
private fun printDoc(d: IdDocItem): PrintDoc {
    val k = d.kindInfo
    val sides = if (k.card) listOfNotNull(jpegOf(d.front), jpegOf(d.back)) else emptyList()
    val pages = if (k.card) pagesOf(d.page) else pagesOf(d.front) + pagesOf(d.back)
    return PrintDoc(d.title, listOf(d.name, d.shownNumber), k.paper, sides, pages)
}

private fun printDoc(v: VehicleItem): PrintDoc = PrintDoc(
    "RC · ${v.plate.ifBlank { v.title }}", listOf(v.title, v.owner), Paper.CARD,
    listOfNotNull(jpegOf(v.front), jpegOf(v.back)), pagesOf(v.insurancePage) + pagesOf(v.pucPage),
)

private enum class Hand(val word: String) { SAVE("Saved"), SHARE("Shared"), PRINT("Sent to print") }

/**
 * A4 copies of documents: their cards at the real size sharing sheets, sides placed as the person
 * likes, then each certificate or full page on a sheet of its own; saved, shared or printed as a PDF.
 */
@Composable
fun PrintScreen(state: AppState, start: String) {
    val docs by state.vault.idDocs.collectAsState()
    val vehicles by state.vault.vehicles.collectAsState()
    val settings by state.settings.state.collectAsState()
    val how = SidesLayout.of(settings.printLayout)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    // Opened from one document's page: only that document, not the others too.
    val one = start.isNotEmpty() && (docs.any { it.id == start && it.hasPhotos } || vehicles.any { it.id == start && it.hasPhotos })
    val withPhotos = remember(docs, one) { docs.filter { it.hasPhotos && (!one || it.id == start) } }
    val carsWithPhotos = remember(vehicles, one) { vehicles.filter { it.hasPhotos && (!one || it.id == start) } }
    var include by remember { mutableStateOf(Include.BOTH) }
    var apart by remember { mutableStateOf(false) }
    val everyId = remember(withPhotos, carsWithPhotos) { withPhotos.map { it.id } + carsWithPhotos.map { it.id } }
    var picked by remember { mutableStateOf(if (start.isNotEmpty()) setOf(start) else everyId.toSet()) }
    var asking by remember { mutableStateOf<Hand?>(null) }
    var proven by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun chosen(): List<PrintDoc> = (withPhotos.filter { it.id in picked }.map(::printDoc) + carsWithPhotos.filter { it.id in picked }.map(::printDoc))
        .map { d ->
            when (include) {
                Include.BOTH -> d
                Include.SIDES -> PrintDoc(d.title, d.details, d.paper, d.sides, emptyList())
                Include.PAGES -> PrintDoc(d.title, d.details, d.paper, emptyList(), d.pages)
            }
        }

    // The sheets as they'll print, worked out away from the screen: reading the photos takes a moment.
    val sheets by produceState<List<List<A4Pdf.Mark>>?>(null, picked, how, include, apart, withPhotos, carsWithPhotos) {
        value = withContext(Dispatchers.Default) { runCatching { A4Pdf.layout(chosen(), how, apart) }.getOrDefault(emptyList()) }
    }

    fun fileName(): String {
        val one = (withPhotos.filter { it.id in picked }.map { it.title } + carsWithPhotos.filter { it.id in picked }.map { it.plate.ifBlank { it.title } }).singleOrNull()
        return (one ?: "ID copies") + ".pdf"
    }

    fun hand(h: Hand) {
        if (busy) return
        busy = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val pdf = withContext(Dispatchers.Default) { runCatching { A4Pdf.build(chosen(), how, apart) }.getOrNull() }
            busy = false
            if (pdf == null) { state.say(scope, "Couldn't make the PDF: a photo couldn't be read"); return@launch }
            val name = fileName()
            when (h) {
                Hand.SAVE -> state.platform.saveFile(name, pdf) { ok -> if (ok) state.say(scope, "Saved $name") }
                Hand.SHARE -> state.platform.shareFile?.invoke(name, pdf)
                Hand.PRINT -> state.platform.printPdf?.invoke(name, pdf)
            }
        }
    }

    // Once proven, the next PDF on this page needs no second proof.
    fun ask(h: Hand) { if (proven) hand(h) else asking = h }

    Page {
        TopBar({ state.pop() })
        DetailHeader("A4 copy", "Print your documents", "Cards at their real size", Tint.ID) { TintTile(Icons.Rounded.Print, Tint.ID, 84.dp) }
        if (everyId.isEmpty()) {
            EmptyState(Icons.Rounded.Print, "No photos yet", "Add the photos of a card or a page, then print it here")
            return@Page
        }
        val count = sheets?.size
        StatTiles(listOf(
            Stat(Icons.Rounded.CheckCircle, Tint.ID, "${picked.size}", if (picked.size == 1) "Document" else "Documents"),
            Stat(Icons.Rounded.Print, Tint.NEUTRAL, count?.toString() ?: "…", if (count == 1) "A4 sheet" else "A4 sheets"),
        ), words = true)

        Section("What to print")
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Include.entries.forEach { i ->
                IncludeTile(i, i == include, Modifier.weight(1f)) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    include = i
                }
            }
        }

        if (include != Include.PAGES) {
            Section("The two sides")
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SidesLayout.entries.forEach { l ->
                    LayoutTile(l, l == how, Modifier.weight(1f)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        state.settings.update { it.copy(printLayout = l.id) }
                    }
                }
            }
        }

        if (!one && include != Include.PAGES) Group {
            row { FormToggle(Icons.Rounded.Print, Tint.ID, "Each document on its own sheet", apart) { apart = it } }
        }

        val shown = sheets
        if (!shown.isNullOrEmpty()) {
            Section("Sheets")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val ink = Tint.ID.color
                val paper = MaterialTheme.colorScheme.surface
                shown.forEach { marks -> SheetPreview(marks, ink, paper) }
            }
        }

        if (!one) {
            Section("Documents") {
                SectionAction(if (picked.size == everyId.size) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    if (picked.size == everyId.size) "Pick none" else "Pick all", Tint.ID) {
                    picked = if (picked.size == everyId.size) emptySet() else everyId.toSet()
                }
            }
            Group {
                withPhotos.forEach { d ->
                    row {
                        PickRow(idIcon(d.kind), d.title, listOf(d.name, photoCount(idSlots(d))).filter { it.isNotBlank() }.joinToString(" · "), d.id in picked) {
                            picked = if (d.id in picked) picked - d.id else picked + d.id
                        }
                    }
                }
                carsWithPhotos.forEach { v ->
                    row {
                        PickRow(vehicleIcon(v.kind), v.plate.ifBlank { v.title }, listOf(v.title, photoCount(vehicleSlots(v))).filter { it.isNotBlank() }.joinToString(" · "), v.id in picked) {
                            picked = if (v.id in picked) picked - v.id else picked + v.id
                        }
                    }
                }
            }
            if (docs.size + vehicles.size > everyId.size) SoftNote("Only documents with photos are listed", Tint.NEUTRAL, Icons.Rounded.Print)
        }
        if (picked.isNotEmpty() && sheets?.isEmpty() == true) SoftNote(
            if (include == Include.PAGES) "No full page saved: add one, or print the front and back" else "No front or back photo saved",
            Tint.NEUTRAL, Icons.Rounded.Print,
        )

        val can = picked.isNotEmpty() && !busy && (sheets?.isNotEmpty() == true)
        QuickActions(Tint.ID, listOfNotNull(
            QuickAction(Icons.Rounded.Download, if (busy) "Making…" else "Save PDF", "Keep it as a file") { if (can) ask(Hand.SAVE) },
            state.platform.shareFile?.let { QuickAction(Icons.Rounded.Share, "Share", "Send it to an app") { if (can) ask(Hand.SHARE) } },
            state.platform.printPdf?.let { QuickAction(Icons.Rounded.Print, "Print", "On A4, at 100%") { if (can) ask(Hand.PRINT) } },
        ))
    }
    asking?.let { h ->
        ProveItsYou(state, "The PDF shows your documents as they are", onDismiss = { asking = null }, action = "Export") {
            proven = true
            asking = null
            hand(h)
        }
    }
}

private fun photoCount(slots: List<PhotoSlot>): String {
    val n = slots.count { it.photo != null }
    return if (n == 1) "1 photo" else "$n photos"
}

/** A document with a tick: tap to put it on the sheets or take it off. */
@Composable
private fun PickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, line: String, on: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(icon, Tint.ID, 40.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (on) "On the sheets" else "Not on the sheets",
            Modifier.size(26.dp), tint = if (on) Tint.ID.color else MaterialTheme.colorScheme.outline)
    }
}

/** What of each document goes on the sheets: its card sides, its full pages, or both. */
private enum class Include(val label: String) { SIDES("Front and back"), PAGES("Full page"), BOTH("Both") }

/** One choice of [Include], drawn as a little A4 sheet holding it. */
@Composable
private fun IncludeTile(i: Include, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = Tint.ID.color
    val paper = MaterialTheme.colorScheme.surface
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Tint.ID.soft else cardColor())
            .then(if (on) Modifier.border(2.dp, ink, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (i != Include.PAGES) Canvas(Modifier.width(if (i == Include.BOTH) 40.dp else 58.dp).aspectRatio(210f / 297f)) {
                drawRect(paper)
                val k = size.width / 210f
                drawRoundRect(ink, Offset(16f * k, 15f * k), Size(85.6f * k, 54f * k), androidx.compose.ui.geometry.CornerRadius(3f * k))
                drawRoundRect(ink.copy(alpha = 0.45f), Offset(108f * k, 15f * k), Size(85.6f * k, 54f * k), androidx.compose.ui.geometry.CornerRadius(3f * k))
            }
            if (i != Include.SIDES) Canvas(Modifier.width(if (i == Include.BOTH) 40.dp else 58.dp).aspectRatio(210f / 297f)) {
                drawRect(paper)
                val k = size.width / 210f
                drawRect(ink.copy(alpha = 0.7f), Offset(12f * k, 12f * k), Size(186f * k, 273f * k))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(i.label, style = MaterialTheme.typography.labelMedium, color = if (on) Tint.ID.ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

/** One way to place the two sides, drawn as a little A4 sheet. */
@Composable
private fun LayoutTile(l: SidesLayout, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = Tint.ID.color
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val paper = MaterialTheme.colorScheme.surface
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Tint.ID.soft else cardColor())
            .then(if (on) Modifier.border(2.dp, ink, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.width(58.dp).aspectRatio(210f / 297f)) {
            drawRect(paper)
            val k = size.width / 210f
            // One document: the front solid, the back lighter, placed as the layout places them.
            fun card(x: Float, y: Float, back: Boolean = false) =
                drawRoundRect(if (back) ink.copy(alpha = 0.45f) else ink, Offset(x * k, y * k), Size(85.6f * k, 54f * k), androidx.compose.ui.geometry.CornerRadius(3f * k))
            when (l) {
                SidesLayout.SIDE_BY_SIDE -> { card(16f, 15f); card(108f, 15f, back = true) }
                SidesLayout.STACKED -> { card(16f, 15f); card(16f, 75f, back = true) }
                SidesLayout.WITH_DETAILS -> {
                    card(16f, 15f); card(108f, 15f, back = true)
                    listOf(73f, 79f, 85f).forEachIndexed { i, y -> drawRect(quiet, Offset(16f * k, y * k), Size((if (i == 0) 50f else 70f) * k, 3f * k)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(l.label, style = MaterialTheme.typography.labelMedium, color = if (on) Tint.ID.ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

/** A sheet as it will print: where each photo and line of text goes. */
@Composable
private fun SheetPreview(marks: List<A4Pdf.Mark>, ink: Color, paper: Color) {
    Box(Modifier.width(110.dp).aspectRatio(210f / 297f).clip(RoundedCornerShape(6.dp)).border(1.dp, ink.copy(alpha = 0.35f), RoundedCornerShape(6.dp))) {
        Canvas(Modifier.matchParentSize()) { drawSheet(marks, ink, paper) }
    }
}

private fun DrawScope.drawSheet(marks: List<A4Pdf.Mark>, ink: Color, paper: Color) {
    drawRect(paper)
    val k = size.width / A4Pdf.PAGE_W
    marks.forEach { m ->
        when (m) {
            is A4Pdf.Pic -> drawRect(ink.copy(alpha = 0.55f), Offset(m.x * k, m.y * k), Size(m.w * k, m.h * k))
            is A4Pdf.Words -> drawRect(ink.copy(alpha = 0.3f), Offset(m.x * k, (m.y - m.size * 0.3f) * k), Size(minOf(m.text.length * m.size * 0.18f, 80f) * k, m.size * 0.3f * k))
        }
    }
}
