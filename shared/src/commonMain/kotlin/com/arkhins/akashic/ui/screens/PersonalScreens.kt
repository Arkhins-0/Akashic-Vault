package com.arkhins.akashic.ui.screens

import androidx.compose.runtime.produceState
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.arkhins.akashic.platform.Pixels
import com.arkhins.akashic.vault.DocPhoto
import com.arkhins.akashic.vault.Paper
import com.arkhins.akashic.vault.Pt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChildFriendly
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DriveEta
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Factory
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Portrait
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.platform.QrResult
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.FieldRow
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.IconSheet
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.TileGrid
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.rememberLogo
import com.arkhins.akashic.vault.Attachment
import com.arkhins.akashic.vault.Dates
import com.arkhins.akashic.vault.IdDocItem
import com.arkhins.akashic.vault.IdField
import com.arkhins.akashic.vault.IdKinds
import com.arkhins.akashic.vault.IdScan
import com.arkhins.akashic.vault.ServiceVisit
import com.arkhins.akashic.vault.Vault
import com.arkhins.akashic.vault.VehicleItem
import com.arkhins.akashic.vault.VehicleKinds

// ---- pictures for the kinds ----

/** The symbol for a kind of document. */
fun idIcon(kind: String): ImageVector = when (kind) {
    IdKinds.AADHAAR -> Icons.Rounded.Fingerprint
    IdKinds.PAN -> Icons.Rounded.Badge
    IdKinds.DL -> Icons.Rounded.DriveEta
    IdKinds.VOTER -> Icons.Rounded.HowToVote
    IdKinds.PASSPORT -> Icons.Rounded.FlightTakeoff
    IdKinds.RATION -> Icons.Rounded.ShoppingBasket
    IdKinds.ABHA -> Icons.Rounded.HealthAndSafety
    IdKinds.COMMUNITY -> Icons.Rounded.Groups
    IdKinds.BIRTH -> Icons.Rounded.ChildFriendly
    else -> Icons.Rounded.Description
}

/** The symbol for a kind of vehicle. */
fun vehicleIcon(kind: String): ImageVector = if (kind == "motorcycle" || kind == "scooter") Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar

/** A vehicle's picture: the uploaded one, the maker's logo, else the maker's initials in the vehicle colour. */
@Composable
fun VehicleLogo(state: AppState, iconId: String, maker: String, kind: String, size: Dp, shape: Shape = CircleShape) {
    val logo = rememberLogo(state, iconId, maker)
    when {
        logo.bitmap != null || logo.brand != null -> BrandLogo(logo, maker, size, Tint.VEHICLE, shape)
        maker.isNotBlank() -> Box(Modifier.size(size).clip(shape).background(Tint.VEHICLE.solid), contentAlignment = Alignment.Center) {
            val letters = maker.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase()
            Text(letters, color = Color.White, maxLines = 1, style = MaterialTheme.typography.titleLarge.copy(fontSize = (size.value * if (letters.length > 1) 0.36f else 0.46f).sp, fontWeight = FontWeight.ExtraBold))
        }
        else -> Box(Modifier.size(size).clip(shape).background(Tint.VEHICLE.soft), contentAlignment = Alignment.Center) {
            Icon(vehicleIcon(kind), null, Modifier.size(size * 0.52f), tint = Tint.VEHICLE.ink)
        }
    }
}

/** How soon a date runs out, as a tag word for lists: null while it's far off. */
private fun dueWord(millis: Long): String? = if (millis <= 0) null else when (Dates.status(millis).second) {
    Dates.Due.EXPIRED -> "Expired"
    Dates.Due.SOON -> "Soon"
    Dates.Due.OK -> null
}

/** A date's state as a figure tile: green while valid, amber when near, red once past. */
private fun dueStat(icon: ImageVector, label: String, millis: Long, now: Long): Stat {
    val left = Dates.daysLeft(millis, now)
    val (_, due) = Dates.status(millis, now)
    val value = when (due) {
        Dates.Due.EXPIRED -> "Expired"
        Dates.Due.SOON -> if (left == 0L) "Today" else "${left}d left"
        Dates.Due.OK -> Dates.show(millis).substringAfter(' ')
    }
    return Stat(icon, when (due) { Dates.Due.EXPIRED -> Tint.DANGER; Dates.Due.SOON -> Tint.API; Dates.Due.OK -> Tint.ENV }, value, label)
}

// ---- dates and files in forms ----

/** The classes printed on an RC, as Parivahan names them. */
private val rcClasses = listOf(
    "M-CYCLE/SCOOTER (2WN)", "MOPED (2WN)", "MOTOR CAR (LMV)", "MOTOR CAB", "THREE WHEELER", "GOODS CARRIER", "TRACTOR", "E-RICKSHAW",
)

/** The classes a driving licence covers: the code as printed, and what it lets you drive. */
private val licenceClasses = listOf(
    "MCWOG" to "Scooter", "MCWG" to "Motorcycle", "LMV" to "Car", "LMV-NT" to "Car, not for hire", "LMV-TR" to "Taxi",
    "TRANS" to "Transport", "HMV" to "Heavy", "HGMV" to "Heavy goods", "HPMV" to "Heavy passenger", "E-RICKSHAW" to "E-rickshaw",
)

/**
 * A value that can be several classes at once (a licence for MCWG and LMV): tap the buttons to tick as many as
 * apply, or type others. Kept as one line, "MCWG, LMV".
 */
@Composable
private fun FormClasses(icon: ImageVector, tint: Tint, label: String, value: String, options: List<Pair<String, String?>>, onChange: (String) -> Unit) {
    val picked = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    FormRow(icon, tint, label) {
        BareField(value, { onChange(it.uppercase()) }, options.take(2).joinToString(", ") { it.first }, capitalization = KeyboardCapitalization.Characters)
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (code, means) ->
                val on = picked.any { it.equals(code, true) }
                Chip(if (means != null) "$code · $means" else code, tint, selected = on, onClick = {
                    onChange((if (on) picked.filterNot { it.equals(code, true) } else picked + code).joinToString(", "))
                })
            }
        }
    }
}

/** True when every date typed in [texts] reads as a day (or is empty). */
private fun datesRead(texts: Collection<String>) = texts.all { it.isBlank() || Dates.parse(it) != null }

private fun sizeLabel(bytes: Int) = if (bytes < 1024 * 1024) "${(bytes + 1023) / 1024} KB" else "${(bytes * 10 / (1024 * 1024)) / 10.0} MB"

/** Lets the user pick a file to keep, refusing one too big for the vault. */
private fun pickAttachment(state: AppState, scope: kotlinx.coroutines.CoroutineScope, onPicked: (Attachment) -> Unit) {
    state.platform.pickFile { f ->
        if (f == null) return@pickFile
        if (f.bytes.size > Attachment.MAX_BYTES) {
            state.say(scope, "${f.name} is ${sizeLabel(f.bytes.size)}: the most a file can be is ${sizeLabel(Attachment.MAX_BYTES)}")
            return@pickFile
        }
        onPicked(Attachment(f.name, Attachment.typeOf(f.name, f.bytes), Vault.b64(f.bytes), nowMillis()))
    }
}

/** The files kept with an item. In a form [onRemove] takes one out; on a page a tap opens it. */
@Composable
private fun FilesGroup(state: AppState, files: List<Attachment>, tint: Tint, onOpen: ((Attachment) -> Unit)?, onRemove: ((Int) -> Unit)?) {
    if (files.isEmpty()) return
    Group {
        files.forEachIndexed { i, a ->
            row {
                val bytes = remember(a.data.length, a.name) { runCatching { Vault.unb64(a.data) }.getOrNull() }
                val picture = remember(a.data.length, a.name) { if (a.isPicture && bytes != null) Images.decode(bytes) else null }
                Row(
                    Modifier.fillMaxWidth().then(if (onOpen != null) Modifier.clickable { onOpen(a) } else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (picture != null) Image(picture, null, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                    else TintTile(if (a.isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description, tint, 44.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(if (a.isPdf) "PDF" else if (a.isPicture) "Picture" else "File", bytes?.let { sizeLabel(it.size) }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (onRemove != null) IconButton({ onRemove(i) }, Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Close, "Remove ${a.name}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/**
 * Opens a kept file: a picture full screen to pinch and zoom, anything else handed to the device to open or save.
 * With [sides] (Front, Back…) the viewer switches between them; [onReplace] adds a button to take another.
 */
@Composable
private fun FileViewer(
    state: AppState,
    file: Attachment?,
    sides: List<Pair<String, Attachment>> = emptyList(),
    onReplace: ((Attachment) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val first = file ?: return
    var a by remember(first) { mutableStateOf(first) }
    val scope = rememberCoroutineScope()
    val bytes = remember(a) { runCatching { Vault.unb64(a.data) }.getOrNull() }
    val pdf = remember(bytes) { bytes != null && com.arkhins.akashic.platform.looksLikePdf(bytes) }
    val picture = remember(a) { if (a.isPicture && bytes != null) Images.decode(bytes) else null }
    fun handOver() {
        val b = bytes ?: return
        val share = state.platform.shareFile
        if (share != null) share(a.name, b) else state.platform.saveFile(a.name, b) { ok -> if (ok) state.say(scope, "Saved ${a.name}") }
    }
    fun openPdf() {
        val b = bytes ?: return
        val open = state.platform.openFile
        if (open != null) open(a.name.let { if (it.endsWith(".pdf", true)) it else "$it.pdf" }, b, "application/pdf") else handOver()
    }
    // A PDF opens here as its pages, to zoom like a photo, with a button to read it in a PDF app instead.
    if (pdf) {
        val pages by produceState<List<ImageBitmap>?>(null, a) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                bytes?.let { Images.pdfPages(it, 2200, 12) }.orEmpty().mapNotNull { Images.decode(it) }
            }
        }
        val list = pages ?: return
        if (list.isEmpty()) { LaunchedEffect(a) { openPdf(); onDismiss() }; return }
        var page by remember(list) { mutableStateOf(0) }
        ZoomViewer(list[page], a.name, if (list.size > 1) list.indices.map { "Page ${it + 1}" } else emptyList(), page, { page = it }, onDismiss) {
            ViewerAction(Icons.Rounded.PictureAsPdf, "Open in a PDF app") { openPdf() }
            ViewerAction(Icons.Rounded.Share, if (state.platform.shareFile != null) "Share" else "Save a copy") { handOver() }
        }
        return
    }
    if (picture == null) { LaunchedEffect(a) { handOver(); onDismiss() }; return }
    val tabs = sides.takeIf { s -> s.size > 1 && s.any { it.second == first } }.orEmpty()
    val at = tabs.indexOfFirst { it.second == a }
    ZoomViewer(picture, tabs.getOrNull(at)?.first ?: a.name, tabs.map { it.first }, at, { i -> a = tabs[i].second }, onDismiss) {
        if (onReplace != null) ViewerAction(Icons.Rounded.AddAPhoto, "Take or pick another") { val now = a; onDismiss(); onReplace(now) }
        ViewerAction(Icons.Rounded.Share, if (state.platform.shareFile != null) "Open in another app" else "Save a copy") { handOver() }
    }
}

/** The pictures among a document's photo places, named by their place: what the viewer switches between. */
internal fun sidesOf(slots: List<PhotoSlot>): List<Pair<String, Attachment>> =
    slots.mapNotNull { s -> s.photo?.takeIf { it.isPicture }?.let { s.label to it } }

// ---- photos of the sides and pages ----

/** One place for a photo on a form or a page: what it is called, its photo, and the paper it prints on. */
internal class PhotoSlot(val id: Int, val label: String, val photo: Attachment?, val paper: Paper) {
    /** A whole A4 page is a document (a PDF or a photo of it); sides of a card or passport are photos. */
    val doc: Boolean get() = paper == Paper.A4
}

/** A document's photo places: its sides, and for a card its full A4 page too. */
internal fun idSlots(d: IdDocItem): List<PhotoSlot> {
    val k = d.kindInfo
    val sides = k.sides.take(2).mapIndexed { i, name -> PhotoSlot(i, name, if (i == 0) d.front else d.back, k.paper) }
    return if (k.card) sides + PhotoSlot(2, "Full page", d.page, Paper.A4) else sides
}

internal fun IdDocItem.withPhoto(slot: Int, a: Attachment?): IdDocItem = when (slot) { 0 -> copy(front = a); 1 -> copy(back = a); FACE_SLOT -> copy(face = a); else -> copy(page = a) }

/** The slot of the photo printed on the card: the face, cut from any photo. */
internal const val FACE_SLOT = 9

/** A vehicle's photo places: the RC's two sides, the insurance policy and the PUC certificate. */
internal fun vehicleSlots(v: VehicleItem): List<PhotoSlot> = listOf(
    PhotoSlot(0, "RC front", v.front, Paper.CARD), PhotoSlot(1, "RC back", v.back, Paper.CARD),
    PhotoSlot(2, "Insurance", v.insurancePage, Paper.A4), PhotoSlot(3, "PUC", v.pucPage, Paper.A4),
)

internal fun VehicleItem.withPhoto(slot: Int, a: Attachment?): VehicleItem = when (slot) {
    0 -> copy(front = a); 1 -> copy(back = a); 2 -> copy(insurancePage = a); else -> copy(pucPage = a)
}

/** True when it has a photo to print. */
internal val IdDocItem.hasPhotos: Boolean get() = front != null || back != null || page != null
internal val VehicleItem.hasPhotos: Boolean get() = front != null || back != null || insurancePage != null || pucPage != null

/** A picked photo waiting for its corners: which slot it's for and what it prints at. */
internal class CropJob(val slot: Int, val label: String, val bytes: ByteArray, val paper: Paper)

/** The biggest photo taken in to be cut out: a phone camera's is well under this. */
private const val MOST_PHOTO_BYTES = 40 * 1024 * 1024

/** Lets the user pick a photo for a slot and hands it to the corner editor, refusing a file that isn't one. */
internal fun pickForCrop(
    state: AppState, scope: kotlinx.coroutines.CoroutineScope, slot: Int, label: String, paper: Paper,
    onPdf: ((Attachment) -> Unit)? = null, onPicked: (CropJob) -> Unit, files: Boolean = false,
) {
    val pick: ((com.arkhins.akashic.platform.PickedFile?) -> Unit) -> Unit = { r -> if (files) state.platform.pickPictureFile(r) else state.platform.pickPicture(r) }
    pick pickPicture@{ f ->
        if (f == null) return@pickPicture
        if (com.arkhins.akashic.platform.looksLikePdf(f.bytes)) {
            when {
                onPdf == null -> state.say(scope, "A PDF can't go here: pick a photo")
                f.bytes.size > Attachment.MAX_BYTES -> state.say(scope, "That PDF is ${sizeLabel(f.bytes.size)}: the most is ${sizeLabel(Attachment.MAX_BYTES)}")
                else -> onPdf(Attachment(f.name.ifBlank { "$label.pdf" }, "application/pdf", Vault.b64(f.bytes), nowMillis()))
            }
            return@pickPicture
        }
        if (f.bytes.size > MOST_PHOTO_BYTES) { state.say(scope, "That picture is ${sizeLabel(f.bytes.size)}: the most is ${sizeLabel(MOST_PHOTO_BYTES)}"); return@pickPicture }
        onPicked(CropJob(slot, label, f.bytes, paper))
    }
}

/** Takes a photo for a slot with the camera and hands it to the corner editor. */
internal fun shootForCrop(state: AppState, scope: kotlinx.coroutines.CoroutineScope, slot: Int, label: String, paper: Paper, onPicked: (CropJob) -> Unit) {
    val take = state.platform.takePhoto ?: return pickForCrop(state, scope, slot, label, paper, onPicked = onPicked)
    take { f ->
        if (f == null) return@take
        if (f.bytes.size > MOST_PHOTO_BYTES) { state.say(scope, "That photo is ${sizeLabel(f.bytes.size)}: the most is ${sizeLabel(MOST_PHOTO_BYTES)}"); return@take }
        onPicked(CropJob(slot, label, f.bytes, paper))
    }
}

/** Where a slot's photo comes from: the camera or a picture already on the device. Straight to the picker where there's no camera. */
@Composable
internal fun PhotoSource(state: AppState, slot: PhotoSlot?, tint: Tint, onPicked: (CropJob) -> Unit, onPdf: (Int, Attachment) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    if (slot == null) return
    // A document takes a PDF as it is; a photo of it goes through the corners like a card's side.
    val pdf: ((Attachment) -> Unit)? = if (slot.doc) { a -> onPdf(slot.id, a) } else null
    if (state.platform.takePhoto == null) {
        LaunchedEffect(slot) { onDismiss(); pickForCrop(state, scope, slot.id, slot.label, slot.paper, pdf, onPicked, files = true) }
        return
    }
    KitSheet(slot.label, tint, if (slot.doc) Icons.Rounded.Description else Icons.Rounded.AddAPhoto, onDismiss) { close ->
        TileGrid(listOfNotNull(
            GridTile(Icons.Rounded.PhotoCamera, tint, "Camera", "Take it now") { close { shootForCrop(state, scope, slot.id, slot.label, slot.paper, onPicked) } },
            GridTile(Icons.Rounded.PhotoLibrary, tint, "Gallery", "Pick a picture") { close { pickForCrop(state, scope, slot.id, slot.label, slot.paper, onPicked = onPicked) } },
            if (slot.doc) GridTile(Icons.Rounded.PictureAsPdf, tint, "Files", "A PDF or a picture") { close { pickForCrop(state, scope, slot.id, slot.label, slot.paper, pdf, onPicked, files = true) } } else null,
        ))
    }
}

/** A document's line: a PDF's pages and size, a photo's size, or what it takes while empty. */
private fun docDetail(a: Attachment?): String {
    if (a == null) return "Add a PDF or a photo"
    val bytes = runCatching { Vault.unb64(a.data) }.getOrNull()
    val size = bytes?.let { sizeLabel(it.size) }
    return if (a.isPdf) {
        val pages = bytes?.let { com.arkhins.akashic.platform.pdfPageCount(it) } ?: 0
        listOfNotNull("PDF", pages.takeIf { it > 0 }?.let { if (it == 1) "1 page" else "$it pages" }, size).joinToString(" · ")
    } else listOfNotNull("Photo", size).joinToString(" · ")
}

/**
 * Whole-page documents (a card's full page, a certificate, a policy) as slim rows, not A4-sized
 * boxes. In a form a tap adds or replaces one ([onPick]) and the cross takes it out ([onRemove]); on
 * a page only the kept ones show, and a tap opens it.
 */
@Composable
internal fun DocRows(slots: List<PhotoSlot>, tint: Tint, onPick: ((Int) -> Unit)?, onRemove: ((Int) -> Unit)?, onOpen: (Attachment) -> Unit) {
    val shown = slots.filter { it.doc && (onPick != null || it.photo != null) }
    if (shown.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    Group {
        shown.forEach { slot ->
            row {
                val a = slot.photo
                val detail = remember(a?.data?.length, a?.type) { docDetail(a) }
                val picture = remember(a?.data?.length, a?.name) { a?.takeIf { it.isPicture }?.let { runCatching { Images.decode(Vault.unb64(it.data)) }.getOrNull() } }
                Row(
                    Modifier.fillMaxWidth().clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (a != null) onOpen(a) else onPick?.invoke(slot.id)
                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (picture != null) Image(picture, null, Modifier.size(width = 32.dp, height = 44.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                    else TintTile(if (a?.isPdf == true) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description, tint, 44.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                        Text(slot.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (a != null && onRemove != null) IconButton({ onRemove(slot.id) }, Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Close, "Remove the ${slot.label}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else if (a == null && onPick != null) Icon(Icons.Rounded.Add, null, Modifier.size(22.dp), tint = tint.ink)
                }
            }
        }
    }
}

/** One photo, as wide as its share of the row and shaped like what it prints as (a card, a passport page, A4). */
@Composable
private fun SlotPhoto(slot: PhotoSlot, tint: Tint, modifier: Modifier, onClick: () -> Unit, onRemove: (() -> Unit)?) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val photo = slot.photo
    val picture = remember(photo?.data?.length, photo?.name) { photo?.let { a -> runCatching { Images.decode(Vault.unb64(a.data)) }.getOrNull() } }
    Box(
        modifier.aspectRatio(slot.paper.aspect).clip(RoundedCornerShape(16.dp)).background(tint.soft)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        // A photo turned the other way (a card stood on end) shows whole, not cut to the slot.
        if (picture != null) Image(picture, slot.label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.AddAPhoto, null, Modifier.size(28.dp), tint = tint.ink)
            Spacer(Modifier.height(6.dp))
            Text(slot.label, style = MaterialTheme.typography.labelLarge, color = tint.ink)
        }
        if (picture != null) Text(slot.label, color = Color.White, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 2.dp))
        if (picture != null && onRemove != null) IconButton(onRemove, Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))) {
            Icon(Icons.Rounded.Close, "Remove the ${slot.label}", Modifier.size(18.dp), tint = Color.White)
        }
        if (picture == null && photo != null) Text(photo.name, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

/**
 * Photo slots two to a row. In a form a tap picks a photo ([onPick]) and the cross takes it out
 * ([onRemove]); on a page only the slots with a photo show, and a tap opens it large.
 */
@Composable
internal fun PhotoSlots(slots: List<PhotoSlot>, tint: Tint, onPick: ((Int) -> Unit)?, onRemove: ((Int) -> Unit)?, onOpen: (Attachment) -> Unit) {
    val shown = slots.withIndex().filter { !it.value.doc && (onPick != null || it.value.photo != null) }
    if (shown.isEmpty()) return
    shown.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            pair.forEach { (_, slot) ->
                SlotPhoto(slot, tint, Modifier.weight(1f),
                    onClick = { val p = slot.photo; if (p != null) onOpen(p) else onPick?.invoke(slot.id) },
                    onRemove = onRemove?.let { r -> { r(slot.id) } })
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * Lines up a photo's corners on the card or page in it: found by themselves, dragged where they
 * aren't right, then the card pulled straight at its real size at 300 dpi.
 */
@Composable
internal fun CropScreen(state: AppState, job: CropJob, tint: Tint, onDone: (Attachment) -> Unit, onCancel: () -> Unit) {
    class Opened(val src: Pixels, val preview: ImageBitmap, val found: List<Pt>)
    var opened by remember(job) { mutableStateOf<Opened?>(null) }
    var quad by remember(job) { mutableStateOf<List<Pt>?>(null) }
    // The quarter turns clockwise the picture is shown at, so the copy's top is up. Counted on, never back to 0, so a turn always goes the same way round.
    var spin by remember(job) { mutableStateOf(0) }
    fun place(q: List<Pt>) {
        quad = q
        spin += ((DocPhoto.facing(q) - spin).mod(4) + 2) % 4 - 2
    }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(job) {
        val o = withContext(Dispatchers.Default) {
            runCatching {
                val p = Images.pixels(job.bytes, DocPhoto.MOST_SIDE) ?: return@runCatching null
                val bmp = Images.jpeg(DocPhoto.shrink(p, 1400), 85)?.let { Images.decode(it) } ?: return@runCatching null
                Opened(p, bmp, DocPhoto.corners(p, job.paper))
            }.getOrNull()
        }
        if (o == null) { state.say(scope, "That isn't a picture the app can read"); onCancel(); return@LaunchedEffect }
        opened = o
        quad = o.found
        spin = DocPhoto.facing(o.found)
    }

    fun use() {
        val o = opened ?: return
        val q = quad ?: return
        busy = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val jpeg = withContext(Dispatchers.Default) { runCatching { DocPhoto.copy(o.src, q, job.paper) }.getOrNull() }
            busy = false
            if (jpeg == null) { state.say(scope, "Couldn't make the copy small enough to keep"); return@launch }
            val name = job.label.lowercase().replace(' ', '-') + ".jpg"
            onDone(Attachment(name, "image/jpeg", Vault.b64(jpeg), nowMillis()))
        }
    }

    Page(bottomBar = { MainButton(if (busy) "Making the copy…" else "Use this", Modifier.fillMaxWidth(), enabled = quad != null && !busy) { use() } }) {
        TopBar(onCancel) {
            val o = opened
            if (o != null) {
                ToolbarAction(Icons.Rounded.AutoFixHigh, "Find the edges again") { place(o.found) }
                ToolbarAction(Icons.Rounded.CropFree, "Keep the whole picture") {
                    // The whole picture the way it is turned now.
                    var all = DocPhoto.whole(o.src.width, o.src.height)
                    repeat(spin.mod(4)) { all = DocPhoto.turnBack(all) }
                    place(all)
                }
                ToolbarAction(Icons.Rounded.Rotate90DegreesCw, "Turn a quarter") { quad?.let { place(DocPhoto.turnBack(it)) } }
            }
        }
        Text(job.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        val o = opened
        val q = quad
        if (o == null || q == null) {
            Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = tint.color) }
            return@Page
        }
        CropPreview(o.preview, o.src.width, o.src.height, q, spin, tint.color, job.label) { quad = it }
    }
}

/**
 * A picture with its four corners to drag, shown [spin] quarter turns clockwise so its top is the
 * copy's top. [quad], and what [onQuad] gets, are in the picture's own pixels whichever way it is turned.
 */
@Composable
internal fun CropPreview(picture: ImageBitmap, width: Int, height: Int, quad: List<Pt>, spin: Int, edge: Color, label: String, onQuad: (List<Pt>) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val now by rememberUpdatedState(quad)
    val move by rememberUpdatedState(onQuad)
    val r = spin.mod(4)
    val angle by androidx.compose.animation.core.animateFloatAsState(spin * 90f, androidx.compose.animation.core.tween(260))
    val sw = width.toFloat()
    val sh = height.toFloat()
    // On its side the picture is as wide as it was tall.
    val across = if (r % 2 == 0) sw else sh
    val dim = Color.Black.copy(alpha = 0.5f)
    Box(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(if (r % 2 == 0) sw / sh else sh / sw).clip(RoundedCornerShape(12.dp))) {
            var held by remember { mutableStateOf(-1) }
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = label }.pointerInput(picture, r) {
                    val k = size.width / across
                    // A touch on the screen as a point on the picture: the turn taken back out.
                    fun onPicture(at: Offset): Pt = when (r) {
                        1 -> Pt(at.y / k, sh - at.x / k)
                        2 -> Pt(sw - at.x / k, sh - at.y / k)
                        3 -> Pt(sw - at.y / k, at.x / k)
                        else -> Pt(at.x / k, at.y / k)
                    }
                    detectDragGestures(
                        onDragStart = { at ->
                            val p = onPicture(at)
                            held = now.indices.minBy { i -> (now[i].x - p.x).let { it * it } + (now[i].y - p.y).let { it * it } }
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onDragEnd = { held = -1 },
                        onDragCancel = { held = -1 },
                    ) { change, drag ->
                        change.consume()
                        if (held !in now.indices) return@detectDragGestures
                        val by = when (r) {
                            1 -> Offset(drag.y, -drag.x)
                            2 -> Offset(-drag.x, -drag.y)
                            3 -> Offset(-drag.y, drag.x)
                            else -> drag
                        }
                        move(now.mapIndexed { i, p -> if (i != held) p else Pt((p.x + by.x / k).coerceIn(0f, sw), (p.y + by.y / k).coerceIn(0f, sh)) })
                    }
                },
            ) {
                val k = size.width / across
                val w = sw * k
                val h = sh * k
                // The picture and its corners drawn as one, turned about the middle.
                withTransform({
                    translate(size.width / 2f, size.height / 2f)
                    rotate(angle, Offset.Zero)
                    translate(-w / 2f, -h / 2f)
                }) {
                    drawImage(picture, dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)))
                    val pts = quad.map { Offset(it.x * k, it.y * k) }
                    val shape = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                    // Everything outside the card dimmed, so what will be kept stands out.
                    val outside = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(0f, 0f, w, h)); addPath(shape) }
                    drawPath(outside, dim)
                    drawPath(shape, edge, style = Stroke(2.5.dp.toPx()))
                    pts.forEachIndexed { i, p ->
                        val rad = if (i == held) 16.dp.toPx() else 12.dp.toPx()
                        drawCircle(Color.White, rad, p)
                        drawCircle(edge, rad, p, style = Stroke(3.dp.toPx()))
                    }
                }
            }
        }
    }
}

/** Scan and From a picture, for a form whose item has a QR. [onText] gets what the QR holds. */
@Composable
private fun ScanActions(state: AppState, tint: Tint, detail: String, onCamera: () -> Unit, extra: List<QuickAction> = emptyList(), onText: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val camera = state.platform.qrScanner != null
    val fromPicture = QuickAction(Icons.Rounded.Image, "From a picture", "A photo or screenshot of the QR") {
        state.platform.pickQrImage { r ->
            when (r) {
                is QrResult.Found -> onText(r.text)
                QrResult.NotFound -> state.say(scope, "No QR code in that picture")
                QrResult.Cancelled -> Unit
            }
        }
    }
    QuickActions(tint, listOfNotNull(QuickAction(Icons.Rounded.QrCodeScanner, "Scan QR", detail) { onCamera() }.takeIf { camera }, fromPicture) + extra)
}

// ---- personal IDs: the list ----

internal fun LazyListScope.idList(state: AppState, query: String, rows: Boolean, filter: String, onFilter: (String) -> Unit) {
    item {
        val all by state.vault.idDocs.collectAsState()
        val kinds = remember(all) { all.map { it.kind }.toSet() }
        if (kinds.size > 1) FilterChips(listOf("" to "All") + IdKinds.all.filter { it.id in kinds }.map { it.id to it.label }, filter, onFilter)
        val q = query.trim()
        // Found by the kind, the name and your own label; never by an Aadhaar number.
        val shown = remember(all, q, filter) {
            all.filter { d ->
                (filter.isEmpty() || d.kind == filter) &&
                    (q.isEmpty() || d.title.contains(q, true) || d.name.contains(q, true) || d.kindInfo.label.contains(q, true) ||
                        (d.kind != IdKinds.AADHAAR && q.length >= 3 && d.number.contains(q.filter { !it.isWhitespace() }, true)))
            }.sortedWith(compareBy({ d -> IdKinds.all.indexOfFirst { it.id == d.kind } }, { it.name.lowercase() }))
        }
        when {
            all.isEmpty() -> EmptyState(Category.IDS.icon, "No IDs yet", "Keep your Aadhaar, PAN, licence, passport and certificates: read from their QR or typed in.")
            shown.isEmpty() -> EmptyState(Icons.Rounded.Search, "Nothing found", "No document matches \"$q\".")
            rows -> Group { shown.forEach { d -> row { IdRow(d) { state.push(Screen.IdView(d.id)) } } } }
            else -> IdWallet(state, shown)
        }
    }
}

/** An ID as a row: the name on it first, the kind after it in the ID colour, the number as lists show it under them. */
@Composable
private fun IdRow(d: IdDocItem, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val who = d.name.ifBlank { d.title }
    val kind = d.title.takeIf { !it.equals(who, true) }
    Row(
        Modifier.fillMaxWidth().clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IdMiniCard(d)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(who, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (kind != null) Text(
                    kind, style = MaterialTheme.typography.labelLarge, color = Tint.ID.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.maskedNumber.ifBlank { d.kindInfo.label }, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                dueWord(d.validTill)?.let { ExpiryPill(it) }
            }
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = cs.outline)
    }
}

/** The IDs drawn as the real cards, stacked as in a wallet like the payment cards; the open one's moves under them. */
@Composable
private fun IdWallet(state: AppState, docs: List<IdDocItem>) {
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(20.dp)
    val front = WalletStack(docs, { it.id }, maxWidth = 460.dp, onOpen = { state.push(Screen.IdView(it.id)) }) { d, m, tap ->
        IdRealCard(
            d, rememberFace(d), shown = false,
            modifier = m.shadow(14.dp, shape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.32f)),
            onTap = tap,
        ) {}
    }
    Spacer(Modifier.height(8.dp))
    QuickActions(Tint.ID, listOfNotNull(
        QuickAction(Icons.Rounded.ContentCopy, "Number", "Copies the ${front.kindInfo.numberLabel.lowercase()}") { state.copy(scope, front.kindInfo.numberLabel, front.number) }.takeIf { front.number.isNotEmpty() },
        QuickAction(Icons.Rounded.Visibility, "Details", "Opens the document's page") { state.push(Screen.IdView(front.id)) },
        QuickAction(Icons.Rounded.Edit, "Edit", "Change its details") { state.push(Screen.IdEdit(front.id)) },
        QuickAction(Icons.Rounded.Print, "A4 copy", "Its photos on one page to print") { state.push(Screen.PrintIds(front.id)) }.takeIf { front.hasPhotos },
    ))
}

// ---- a document's page ----

/** The holder's photo from the QR, ready to draw; null when there is none. */
@Composable
private fun rememberFace(d: IdDocItem): androidx.compose.ui.graphics.ImageBitmap? {
    val f = d.face
    return remember(f?.data?.length, f?.name) { f?.let { runCatching { Images.decode(Vault.unb64(it.data)) }.getOrNull() } }
}

/** A document's own mark: the holder's photo when the QR gave one, otherwise its kind's tile. */
@Composable
internal fun IdMark(d: IdDocItem, size: androidx.compose.ui.unit.Dp) {
    // The kind's own icon: the face from the QR shows only on the card.
    TintTile(idIcon(d.kind), Tint.ID, size)
}

/** The card's photo small, in its row on the form. */
@Composable
private fun IdFaceThumb(d: IdDocItem) {
    val face = rememberFace(d) ?: return
    Image(face, "Card photo", Modifier.height(48.dp).aspectRatio(0.78f).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.FillBounds,
        filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
}

/** Turns the JPEG 2000 photo from a QR into the small JPEG kept on the item; null when it doesn't open. */
internal fun faceFromQr(photo: ByteArray?): Attachment? {
    val p = photo?.let { com.arkhins.akashic.platform.jp2Lenient(it) } ?: return null
    val jpeg = Images.jpeg(p, 92) ?: return null
    return Attachment("photo.jpg", "image/jpeg", Vault.b64(jpeg), nowMillis())
}


@Composable
fun IdViewScreen(state: AppState, id: String) {
    val all by state.vault.idDocs.collectAsState()
    val d = all.firstOrNull { it.id == id }
    if (d == null) { LaunchedEffect(Unit) { state.popIf(Screen.IdView(id)) }; return }
    var confirmDelete by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val k = d.kindInfo
    val now = remember { nowMillis() }

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    Page {
        TopBar({ state.pop() }) {
            if (d.hasPhotos) ToolbarAction(Icons.Rounded.Print, "A4 copy") { state.push(Screen.PrintIds(id)) }
            ToolbarAction(Icons.Rounded.Edit, "Edit ${k.label}") { state.push(Screen.IdEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete ${k.label}", danger = true) { confirmDelete = true }
        }
        IdRealCard(d, rememberFace(d), shown) { shown = !shown }
        PhotoSlots(idSlots(d), Tint.ID, null, null) { viewing = it }
        DocRows(idSlots(d), Tint.ID, null, null) { viewing = it }
        val stats = listOfNotNull(
            d.validTill.takeIf { it > 0 }?.let { dueStat(Icons.Rounded.EventAvailable, "Valid", it, now) },
        )
        if (stats.isNotEmpty()) StatTiles(stats, words = true)
        Section("Details")
        Group {
            if (d.number.isNotEmpty()) row {
                FieldRow(
                    k.numberLabel, d.shownNumber, secret = d.kind == IdKinds.AADHAAR, shown = shown, mono = true, masked = d.maskedNumber,
                    onToggle = { shown = !shown }, icon = idIcon(d.kind), tint = Tint.ID,
                ) { copy(k.numberLabel, d.number) }
            }
            if (d.name.isNotEmpty()) row { FieldRow("Name", d.name, icon = Icons.Rounded.Person, tint = Tint.ID) { copy("Name", d.name) } }
            if (d.dob > 0) row { FieldRow("Date of birth", Dates.show(d.dob), icon = Icons.Rounded.Cake, tint = Tint.ID) { copy("Date of birth", Dates.field(d.dob)) } }
            if (d.gender.isNotEmpty()) row { FieldRow("Gender", d.gender, icon = Icons.Rounded.Wc, tint = Tint.ID) }
            if (d.relation.isNotEmpty()) row { FieldRow(k.relation ?: "Relation", d.relation, icon = Icons.Rounded.Groups, tint = Tint.ID) { copy(k.relation ?: "Name", d.relation) } }
            if (d.address.isNotEmpty()) row { FieldRow("Address", d.address, icon = Icons.Rounded.Home, tint = Tint.ID) { copy("Address", d.address) } }
            if (d.issuer.isNotEmpty()) row { FieldRow("Issued by", d.issuer, icon = Icons.Rounded.AccountBalance, tint = Tint.ID) }
            if (d.issuedOn > 0) row { FieldRow("Issued on", Dates.show(d.issuedOn), icon = Icons.Rounded.Event, tint = Tint.ID) }
            if (d.validTill > 0) row { FieldRow("Valid till", "${Dates.show(d.validTill)} · ${Dates.status(d.validTill, now).first}", icon = Icons.Rounded.EventAvailable, tint = Tint.ID) }
            d.more.filter { it.value.isNotBlank() }.forEach { f ->
                row { FieldRow(f.label.ifBlank { "More" }, f.value, icon = Icons.AutoMirrored.Rounded.Label, tint = Tint.ID) { copy(f.label.ifBlank { "Value" }, f.value) } }
            }
        }
        if (d.members.isNotEmpty()) {
            Section("Family members · ${d.members.size}")
            Group { d.members.forEachIndexed { i, n -> row { FieldRow("Member ${i + 1}", n, icon = Icons.Rounded.Person, tint = Tint.ID) { copy("Name", n) } } } }
        }
        if (d.kind == IdKinds.AADHAAR && d.number.isEmpty()) SoftNote("The QR holds only the last 4 digits. Edit to type the whole number.", Tint.ID, Icons.Rounded.Fingerprint)
        if (d.files.isNotEmpty()) { Section(if (d.files.size == 1) "File" else "Files"); FilesGroup(state, d.files, Tint.ID, { viewing = it }, null) }
        if (d.notes.isNotEmpty()) { Section("Notes"); NotesCard(d.notes) }
    }
    FileViewer(state, viewing, sides = sidesOf(idSlots(d))) { viewing = null }
    if (confirmDelete) {
        ConfirmDelete(
            title = "Delete ${d.title}?",
            body = "It and its files are removed from the vault. The document itself isn't changed.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${d.title}")
        }
    }
}

// ---- adding or changing a document ----

@Composable
fun IdEditScreen(state: AppState, id: String?, startKind: String) {
    val existing = id?.let { i -> state.vault.idDocs.value.firstOrNull { it.id == i } }
    var d by remember { mutableStateOf(existing ?: IdDocItem(kind = startKind.ifBlank { "" })) }
    val dates = remember {
        mutableStateMapOf(
            "dob" to Dates.field(existing?.dob ?: 0), "issued" to Dates.field(existing?.issuedOn ?: 0), "valid" to Dates.field(existing?.validTill ?: 0),
        )
    }
    var numberText by remember { mutableStateOf(existing?.shownNumber ?: "") }
    var scanning by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf<CropJob?>(null) }
    var source by remember { mutableStateOf<PhotoSlot?>(null) }
    // The photo open full screen, from a tap on a filled slot.
    var looking by remember { mutableStateOf<Attachment?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun applyScan(text: String) {
        val found = IdScan.read(d.kind.ifBlank { IdKinds.OTHER }, text)
        if (found == null) { state.say(scope, "Nothing in that QR to fill in"); return }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val more = d.more.filterNot { old -> found.more.any { it.label == old.label } } + found.more
        d = d.copy(
            kind = found.kind,
            name = found.name.ifBlank { d.name }, gender = found.gender.ifBlank { d.gender },
            relation = found.relation.ifBlank { d.relation }, address = found.address.ifBlank { d.address }, more = more,
            issuer = if (found.kind == IdKinds.AADHAAR && d.issuer.isBlank()) "UIDAI" else d.issuer,
            face = faceFromQr(found.photo) ?: d.face,
        )
        if (found.number.isNotEmpty()) numberText = IdKinds.group(found.kind, found.number)
        if (found.dob > 0) dates["dob"] = Dates.field(found.dob)
        state.say(scope, if (found.photo != null && d.face == null) "Read the Aadhaar's Secure QR, but its photo didn't open" else found.said)
    }

    // The camera takes the whole page while it looks; everything typed stays.
    val scanner = state.platform.qrScanner
    if (scanning && scanner != null) { scanner({ text -> scanning = false; applyScan(text) }, { scanning = false }); return }
    // So does the corner editor for a photo.
    cropping?.let { job -> CropScreen(state, job, Tint.ID, { a -> d = d.withPhoto(job.slot, a); cropping = null }) { cropping = null }; return }

    // A new document starts with what it is.
    if (d.kind.isBlank()) {
        Page {
            TopBar({ state.pop() })
            DetailHeader("New", "Which document?", "Pick it, then scan its QR or type it in", Tint.ID) { TintTile(Category.IDS.icon, Tint.ID, 84.dp) }
            TileGrid(IdKinds.all.map { k ->
                GridTile(idIcon(k.id), Tint.ID, k.label, if (k.scan != null) "Scan or type" else "Type it in") { d = d.copy(kind = k.id) }
            }, Modifier.padding(horizontal = 16.dp))
        }
        return
    }

    val k = d.kindInfo
    val number = IdKinds.clean(d.kind, numberText)
    val problem = IdKinds.problem(d.kind, number)
    val canSave = (number.isNotEmpty() || d.name.isNotBlank() || d.files.isNotEmpty() || d.label.isNotBlank() || d.hasPhotos) && datesRead(dates.values)

    // A PAN, a driving licence and a voter ID are written in capitals only.
    val caps = d.kind == IdKinds.PAN || d.kind == IdKinds.DL || d.kind == IdKinds.VOTER
    fun String.up() = if (caps) uppercase() else this
    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.saveIdDoc(
            d.copy(
                number = number, label = d.label.trim(), name = d.name.trim().up(), relation = d.relation.trim().up(), address = d.address.trim().up(),
                issuer = d.issuer.trim().up(), notes = d.notes.trim(),
                dob = Dates.parse(dates["dob"].orEmpty()) ?: 0, issuedOn = Dates.parse(dates["issued"].orEmpty()) ?: 0,
                validTill = Dates.parse(dates["valid"].orEmpty()) ?: 0,
                more = d.more.map { IdField(it.label.trim(), it.value.trim().up()) }.filter { it.value.isNotEmpty() },
                members = d.members.map { it.trim() }.filter { it.isNotEmpty() },
            ),
        )
        state.pop()
        if (existing == null) state.push(Screen.IdView(saved.id))
        state.say(scope, "Saved")
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalAllCaps provides caps) {
        Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
            TopBar({ state.pop() }) {
                if (d.face != null) ToolbarAction(Icons.Rounded.HideImage, "Remove the photo") { d = d.copy(face = null) }
            }
            DetailHeader(if (existing == null) "New ${k.label}" else "Edit ${k.label}", d.name.trim().ifBlank { d.label.ifBlank { k.label } },
                IdKinds.group(d.kind, number).ifBlank { null }, Tint.ID) { IdMark(d, 84.dp) }
            k.scan?.let { what -> ScanActions(state, Tint.ID, what, onCamera = { scanning = true }, onText = ::applyScan) }
            val pickSlot: (Int) -> Unit = { slot -> source = idSlots(d).first { it.id == slot } }
            if (k.card) {
                Section("Card photo")
                Group {
                    row {
                        LinkRow(
                            Icons.Rounded.Portrait, Tint.ID, if (d.face == null) "Add the card's photo" else "The card's photo",
                            if (d.face == null) "Take or pick one, then crop it to the face" else "Tap to take or pick another",
                            trailing = { if (d.face != null) IdFaceThumb(d) },
                        ) { source = PhotoSlot(FACE_SLOT, "Card photo", d.face, Paper.PHOTO) }
                    }
                }
                Section("Photos")
                PhotoSlots(idSlots(d), Tint.ID, pickSlot, { slot -> d = d.withPhoto(slot, null) }) { looking = it }
            }
            Section(if (k.card) "Document" else "Pages")
            DocRows(idSlots(d), Tint.ID, pickSlot, { slot -> d = d.withPhoto(slot, null) }) { looking = it }
            PhotoSource(state, source, Tint.ID, { cropping = it }, { slot, a -> d = d.withPhoto(slot, a) }) { source = null }
            FileViewer(state, looking, sides = sidesOf(idSlots(d)), onReplace = { a -> source = idSlots(d).firstOrNull { it.photo == a } }) { looking = null }
            Group {
                row {
                    FormField(
                        idIcon(d.kind), Tint.ID, k.numberLabel, numberText, { numberText = it }, k.numberHint, error = problem?.let { "${k.numberLabel}: $it" },
                        keyboardType = if (k.digits) KeyboardType.Number else KeyboardType.Ascii, mono = true,
                    )
                }
                row { FormField(Icons.Rounded.Person, Tint.ID, "Name on it", d.name, { d = d.copy(name = it) }, "As printed", capitalize = true) }
                if (k.hasDob) row { FormDate(Icons.Rounded.Cake, Tint.ID, "Date of birth", dates["dob"].orEmpty()) { dates["dob"] = it } }
                if (k.hasGender) row {
                    FormChoice(Icons.Rounded.Wc, Tint.ID, "Gender", listOf("Male" to "Male", "Female" to "Female", "Transgender" to "Transgender"), d.gender) {
                        d = d.copy(gender = if (d.gender == it) "" else it)
                    }
                }
                k.relation?.let { r -> row { FormField(Icons.Rounded.Groups, Tint.ID, r, d.relation, { d = d.copy(relation = it) }, capitalize = true) } }
                if (k.hasAddress) row { FormField(Icons.Rounded.Home, Tint.ID, "Address", d.address, { d = d.copy(address = it) }, singleLine = false) }
            }
            Section("Issue")
            Group {
                row { FormField(Icons.Rounded.AccountBalance, Tint.ID, "Issued by", d.issuer, { d = d.copy(issuer = it) }, k.issuerHint, capitalize = true) }
                if (k.hasIssued) row { FormDate(Icons.Rounded.Event, Tint.ID, "Issued on", dates["issued"].orEmpty()) { dates["issued"] = it } }
                if (k.hasValid) row { FormDate(Icons.Rounded.EventAvailable, Tint.ID, "Valid till", dates["valid"].orEmpty()) { dates["valid"] = it } }
            }
            if (d.kind == IdKinds.RATION || d.members.isNotEmpty()) {
                // The family on the card: one name a row, added with the plus.
                Section("Family members" + (d.members.size.takeIf { it > 0 }?.let { " · $it" } ?: "")) {
                    SectionAction(Icons.Rounded.PersonAdd, "Add a member", Tint.ID) { d = d.copy(members = d.members + "") }
                }
                Group {
                    if (d.members.isEmpty()) row { LinkRow(Icons.Rounded.PersonAdd, Tint.ID, "Add a member", "Each name on the card's back") { d = d.copy(members = listOf("")) } }
                    d.members.forEachIndexed { i, n ->
                        row {
                            FormRow(Icons.Rounded.Person, Tint.ID, "Member ${i + 1}", trailing = {
                                IconButton({ d = d.copy(members = d.members.filterIndexed { j, _ -> j != i }) }, Modifier.size(40.dp)) {
                                    Icon(Icons.Rounded.Close, "Remove member", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }) {
                                BareField(n, { v -> d = d.copy(members = d.members.mapIndexed { j, x -> if (j == i) v.uppercase() else x }) }, "Name as on the card",
                                    capitalization = KeyboardCapitalization.Characters)
                            }
                        }
                    }
                }
            }
            Section("More details") { SectionAction(Icons.Rounded.Add, "Add a detail", Tint.ID) { d = d.copy(more = d.more + IdField("", "")) } }
            val unused = k.extras.filter { e -> d.more.none { it.label.equals(e, true) } }
            if (unused.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                unused.forEach { e -> Chip("+ $e", Tint.ID, onClick = { d = d.copy(more = d.more + IdField(e, "")) }) }
            }
            d.more.forEachIndexed { i, f ->
                Group {
                    row {
                        FormRow(Icons.AutoMirrored.Rounded.Label, Tint.ID, "What it is", trailing = {
                            IconButton({ d = d.copy(more = d.more.filterIndexed { j, _ -> j != i }) }, Modifier.size(40.dp)) {
                                Icon(Icons.Rounded.Close, "Remove this detail", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }) { BareField(f.label, { v -> d = d.copy(more = d.more.mapIndexed { j, x -> if (j == i) x.copy(label = v) else x }) }, "Blood group", capitalization = KeyboardCapitalization.Sentences) }
                    }
                    val setValue: (String) -> Unit = { v -> d = d.copy(more = d.more.mapIndexed { j, x -> if (j == i) x.copy(value = v) else x }) }
                    if (f.label.equals("Vehicle classes", true)) row { FormClasses(Icons.Rounded.DirectionsCar, Tint.ID, "Vehicle classes", f.value, licenceClasses, setValue) }
                    else row { FormField(Icons.Rounded.Numbers, Tint.ID, f.label.ifBlank { "Value" }, f.value, setValue) }
                    // A family card's type is one of a few printed codes: a tap fills it in.
                    if (d.kind == IdKinds.RATION && f.label.equals("Card type", true)) row {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rationTypes.forEach { t -> Chip(t, Tint.ID, selected = f.value.trim().equals(t, true), onClick = { setValue(t) }) }
                        }
                    }
                }
            }
            if (d.kind == IdKinds.OTHER || d.label.isNotBlank()) Group {
                row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.NEUTRAL, "Your name for it", d.label, { d = d.copy(label = it) }, "Ration card, Amma's PAN", capitalize = true) }
            }
            // Photos and the full page have their own places above; files kept before those existed still show here.
            if (d.files.isNotEmpty()) {
                Section(if (d.files.size == 1) "File" else "Files")
                FilesGroup(state, d.files, Tint.ID, null) { i -> d = d.copy(files = d.files.filterIndexed { j, _ -> j != i }) }
            }
            Section("Notes")
            Group { row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", d.notes, { d = d.copy(notes = it) }, singleLine = false) } }
            if (existing == null) TextButton({ d = d.copy(kind = "") }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Another kind of document") }
        }
    }
}

// ---- vehicles: the list ----

internal fun LazyListScope.vehicleList(state: AppState, query: String, rows: Boolean) {
    item {
        val all by state.vault.vehicles.collectAsState()
        val q = query.trim()
        val qq = VehicleKinds.clean(q)
        val shown = remember(all, q) {
            all.filter { v ->
                q.isEmpty() || v.title.contains(q, true) || v.owner.contains(q, true) || (qq.isNotEmpty() && v.number.contains(qq)) || v.insurer.contains(q, true)
            }.sortedBy { it.title.lowercase() }
        }
        when {
            all.isEmpty() -> EmptyState(Category.VEHICLES.icon, "No vehicles yet", "Keep each vehicle's RC, insurance, PUC and tax dates, its FASTag and its service history.")
            shown.isEmpty() -> EmptyState(Icons.Rounded.Search, "Nothing found", "No vehicle matches \"$q\".")
            else -> VaultEntries(shown.map { v ->
                val soonest = v.deadlines().minByOrNull { it.second }
                VaultEntry(
                    title = v.title, line = v.line(),
                    warn = soonest?.let { dueWord(it.second) }?.let { w -> if (w == "Expired") "${soonest.first} expired" else w },
                    logo = { VehicleLogo(state, v.iconId, v.maker, v.kind, it) },
                    onClick = { state.push(Screen.VehicleView(v.id)) },
                )
            }, rows)
        }
    }
}

// ---- a vehicle's page ----

/** The registration number as a plate: white, green for an electric vehicle, yellow for a commercial one, with the IND band. */
@Composable
fun NumberPlate(number: String, kind: String, fuel: String, modifier: Modifier = Modifier) {
    val ev = VehicleKinds.electric(fuel)
    val commercial = VehicleKinds.commercial(kind)
    val back = when { ev -> Color(0xFF15803D); commercial -> Color(0xFFFACC15); else -> Color.White }
    val ink = when { ev && commercial -> Color(0xFFFACC15); ev -> Color.White; else -> Color(0xFF111111) }
    val shape = RoundedCornerShape(10.dp)
    Row(modifier.clip(shape).background(back).border(2.dp, ink.copy(alpha = 0.8f), shape), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.background(Color(0xFF1D4ED8)).padding(horizontal = 6.dp, vertical = 12.dp)) {
            Text("IND", color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp))
        }
        Text(
            VehicleKinds.plate(number).ifBlank { "No number" }, color = ink, maxLines = 1,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun VehicleViewScreen(state: AppState, id: String) {
    val all by state.vault.vehicles.collectAsState()
    val v = all.firstOrNull { it.id == id }
    if (v == null) { LaunchedEffect(Unit) { state.popIf(Screen.VehicleView(id)) }; return }
    var confirmDelete by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(setOf<String>()) }
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    // The visit being added (-1) or changed (its place), null with no sheet open.
    var visitAt by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val uri = LocalUriHandler.current
    val now = remember { nowMillis() }

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }
    fun toggle(key: String) { shown = if (key in shown) shown - key else shown + key }

    Page {
        TopBar({ state.pop() }) {
            if (v.hasPhotos) ToolbarAction(Icons.Rounded.Print, "A4 copy") { state.push(Screen.PrintIds(id)) }
            ToolbarAction(Icons.Rounded.Edit, "Edit vehicle") { state.push(Screen.VehicleEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete vehicle", danger = true) { confirmDelete = true }
        }
        DetailHeader(
            VehicleKinds.label(v.kind), v.title,
            listOf(v.variant, v.colour, VehicleKinds.fuelLabel(v.fuel), if (v.year > 0) "${v.year}" else "").filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null },
            Tint.VEHICLE,
            below = { NumberPlate(v.number, v.kind, v.fuel, Modifier.padding(top = 12.dp)) },
        ) { VehicleLogo(state, v.iconId, v.maker, v.kind, 84.dp, RoundedCornerShape(24.dp)) }
        val stats = listOfNotNull(
            v.insuredTill.takeIf { it > 0 }?.let { dueStat(Icons.Rounded.Policy, "Insurance", it, now) },
            v.pucTill.takeIf { it > 0 }?.let { dueStat(Icons.Rounded.LocalGasStation, "PUC", it, now) },
            v.taxTill.takeIf { it > 0 }?.let { dueStat(Icons.Rounded.ReceiptLong, "Tax", it, now) },
            v.fitnessTill.takeIf { it > 0 }?.let { dueStat(Icons.Rounded.Build, "Fitness", it, now) },
        )
        if (stats.isNotEmpty()) StatTiles(stats.take(3), words = true)
        PhotoSlots(vehicleSlots(v), Tint.VEHICLE, null, null) { viewing = it }
        DocRows(vehicleSlots(v), Tint.VEHICLE, null, null) { viewing = it }
        QuickActions(Tint.VEHICLE, listOfNotNull(
            QuickAction(Icons.Rounded.ContentCopy, "Copy number", "The registration number") { copy("Number", v.number) }.takeIf { v.number.isNotEmpty() },
            QuickAction(Icons.Rounded.Build, "Add service", "A visit to the workshop") { visitAt = -1 },
        ))
        VehicleMissing(v) { state.push(Screen.VehicleEdit(id)) }
        VehicleLookups(v, sms = state.platform.name == "phone") { url ->
            if (v.number.isNotEmpty()) copy("Number", v.number)
            runCatching { uri.openUri(url) }.onFailure { state.say(scope, "Couldn't open it: ${it.message ?: "no app for this link"}") }
        }
        val reg = listOf(v.owner, v.rto, v.vehicleClass, v.chassis, v.engine, v.cc, v.norms, v.financier, v.ownerAddress, v.bodyType).any { it.isNotBlank() } || v.regDate > 0 || v.seats > 0
        if (reg) {
            Section("Registration")
            Group {
                if (v.owner.isNotEmpty()) row {
                    FieldRow(if (v.ownerSerial > 0) "Owner · ${ordinal(v.ownerSerial)} owner" else "Owner", v.owner, icon = Icons.Rounded.Person, tint = Tint.VEHICLE) { copy("Owner", v.owner) }
                }
                if (v.ownerRelation.isNotEmpty()) row { FieldRow("Son / wife / daughter of", v.ownerRelation, icon = Icons.Rounded.Groups, tint = Tint.VEHICLE) }
                if (v.ownerAddress.isNotEmpty()) row { FieldRow("Address", v.ownerAddress, icon = Icons.Rounded.Home, tint = Tint.VEHICLE) { copy("Address", v.ownerAddress) } }
                if (v.regDate > 0) row { FieldRow("Registered on", Dates.show(v.regDate) + (v.regValidTill.takeIf { it > 0 }?.let { " · valid till ${Dates.show(it)}" } ?: ""), icon = Icons.Rounded.Event, tint = Tint.VEHICLE) }
                if (v.rto.isNotEmpty()) row { FieldRow("RTO", v.rto, icon = Icons.Rounded.AccountBalance, tint = Tint.VEHICLE) }
                if (v.vehicleClass.isNotEmpty()) row { FieldRow("Vehicle class", v.vehicleClass, icon = vehicleIcon(v.kind), tint = Tint.VEHICLE) }
                if (v.chassis.isNotEmpty()) row {
                    FieldRow("Chassis number", v.chassis, secret = true, shown = "chassis" in shown, mono = true, masked = "•••• " + v.chassis.takeLast(5),
                        onToggle = { toggle("chassis") }, icon = Icons.Rounded.Numbers, tint = Tint.VEHICLE) { copy("Chassis number", v.chassis) }
                }
                if (v.engine.isNotEmpty()) row {
                    FieldRow("Engine number", v.engine, secret = true, shown = "engine" in shown, mono = true, masked = "•••• " + v.engine.takeLast(5),
                        onToggle = { toggle("engine") }, icon = Icons.Rounded.Factory, tint = Tint.VEHICLE) { copy("Engine number", v.engine) }
                }
                val spec = listOf(v.cc.takeIf { it.isNotBlank() }?.let { if (it.all { c -> c.isDigit() }) "$it cc" else it }, v.seats.takeIf { it > 0 }?.let { "$it seats" }, v.norms.ifBlank { null })
                    .filterNotNull().joinToString(" · ")
                if (spec.isNotEmpty()) row { FieldRow("Engine and seats", spec, icon = Icons.Rounded.Speed, tint = Tint.VEHICLE) }
                if (v.bodyType.isNotEmpty()) row { FieldRow("Body type", v.bodyType, icon = vehicleIcon(v.kind), tint = Tint.VEHICLE) }
                val build = listOfNotNull(
                    v.cylinders.ifBlank { null }?.let { "$it cyl" }, v.power.ifBlank { null }?.let { "$it BHP/kW" }, v.wheelBase.ifBlank { null }?.let { "$it mm wheel base" },
                ).joinToString(" · ")
                if (build.isNotEmpty()) row { FieldRow("Build", build, icon = Icons.Rounded.Speed, tint = Tint.VEHICLE) }
                val weight = listOfNotNull(v.unladen.ifBlank { null }?.let { "$it kg unladen" }, v.laden.ifBlank { null }?.let { "$it kg laden" }).joinToString(" · ")
                if (weight.isNotEmpty()) row { FieldRow("Weight", weight, icon = Icons.Rounded.Scale, tint = Tint.VEHICLE) }
                if (v.financier.isNotEmpty()) row { FieldRow("Hypothecated to", v.financier, icon = Icons.Rounded.AccountBalance, tint = Tint.BANK) }
                if (v.cardIssued > 0) row { FieldRow("Card issued", Dates.show(v.cardIssued), icon = Icons.Rounded.Event, tint = Tint.VEHICLE) }
            }
        }
        if (v.insurer.isNotEmpty() || v.policyNumber.isNotEmpty() || v.insuredTill > 0) {
            Section("Insurance")
            Group {
                if (v.insurer.isNotEmpty()) row { FieldRow("Insurer", listOf(v.insurer, v.policyType).filter { it.isNotBlank() }.joinToString(" · "), icon = Icons.Rounded.Policy, tint = Tint.VEHICLE) }
                if (v.policyNumber.isNotEmpty()) row { FieldRow("Policy number", v.policyNumber, mono = true, icon = Icons.Rounded.Numbers, tint = Tint.VEHICLE) { copy("Policy number", v.policyNumber) } }
                if (v.insuredTill > 0) row {
                    FieldRow("Cover", listOfNotNull(v.insuredFrom.takeIf { it > 0 }?.let { Dates.show(it) }, Dates.show(v.insuredTill)).joinToString(" to ") + " · " + Dates.status(v.insuredTill, now).first,
                        icon = Icons.Rounded.EventAvailable, tint = Tint.VEHICLE)
                }
                val money = listOfNotNull(v.idv.ifBlank { null }?.let { "IDV ₹$it" }, v.ncb.ifBlank { null }?.let { "NCB $it" }).joinToString(" · ")
                if (money.isNotEmpty()) row { FieldRow("Value", money, icon = Icons.Rounded.ReceiptLong, tint = Tint.VEHICLE) }
            }
        }
        if (v.pucNumber.isNotEmpty() || v.pucTill > 0 || v.taxTill > 0 || v.fitnessTill > 0) {
            Section("PUC, tax and fitness")
            Group {
                if (v.pucNumber.isNotEmpty() || v.pucTill > 0) row {
                    FieldRow("PUC", listOf(v.pucNumber, v.pucTill.takeIf { it > 0 }?.let { Dates.status(it, now).first }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                        icon = Icons.Rounded.LocalGasStation, tint = Tint.VEHICLE) { if (v.pucNumber.isNotEmpty()) copy("PUC number", v.pucNumber) }
                }
                if (v.taxTill > 0) row { FieldRow("Road tax", Dates.status(v.taxTill, now).first, icon = Icons.Rounded.ReceiptLong, tint = Tint.VEHICLE) }
                if (v.fitnessTill > 0) row { FieldRow("Fitness", Dates.status(v.fitnessTill, now).first, icon = Icons.Rounded.Build, tint = Tint.VEHICLE) }
            }
        }
        if (v.fastagBank.isNotEmpty() || v.fastagId.isNotEmpty()) {
            Section("FASTag")
            Group {
                if (v.fastagBank.isNotEmpty()) row { FieldRow("Issued by", v.fastagBank, icon = Icons.Rounded.Toll, tint = Tint.VEHICLE) }
                if (v.fastagId.isNotEmpty()) row { FieldRow("Tag ID", v.fastagId, mono = true, icon = Icons.Rounded.Numbers, tint = Tint.VEHICLE) { copy("Tag ID", v.fastagId) } }
            }
        }
        Section("Service history") { SectionAction(Icons.Rounded.Add, "Add a service", Tint.VEHICLE) { visitAt = -1 } }
        if (v.services.isEmpty()) SoftNote("Each visit to the workshop: the day, the km and what it cost.", Tint.NEUTRAL, Icons.Rounded.Build)
        else Group {
            v.services.withIndex().sortedByDescending { it.value.date }.forEach { (i, s) ->
                row {
                    LinkRow(Icons.Rounded.Build, Tint.VEHICLE, listOf(Dates.show(s.date), if (s.km > 0) "${s.km} km" else "").filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Service" },
                        listOf(s.workshop, s.notes).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null },
                        value = s.cost.ifBlank { null }?.let { "₹$it" }) { visitAt = i }
                }
            }
        }
        if (v.files.isNotEmpty()) { Section(if (v.files.size == 1) "File" else "Files"); FilesGroup(state, v.files, Tint.VEHICLE, { viewing = it }, null) }
        if (v.notes.isNotEmpty()) { Section("Notes"); NotesCard(v.notes) }
    }
    FileViewer(state, viewing, sides = sidesOf(vehicleSlots(v))) { viewing = null }
    visitAt?.let { at ->
        VisitSheet(v.services.getOrNull(at), onDismiss = { visitAt = null }, onDelete = if (at >= 0) { {
            state.vault.saveVehicle(v.copy(services = v.services.filterIndexed { j, _ -> j != at }))
            state.say(scope, "Removed the visit")
        } } else null) { visit ->
            state.vault.saveVehicle(v.copy(services = if (at >= 0) v.services.mapIndexed { j, s -> if (j == at) visit else s } else v.services + visit))
            state.say(scope, "Saved")
        }
    }
    if (confirmDelete) {
        ConfirmDelete(
            title = "Delete ${v.title}?",
            body = "Its details, service history and files are removed from the vault.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${v.title}")
        }
    }
}

/** The details still empty that matter most, as one row: a tap opens the form to type or paste them. */
@Composable
private fun VehicleMissing(v: VehicleItem, onEdit: () -> Unit) {
    val electric = v.fuel == "electric"
    val missing = listOfNotNull(
        "insurance till".takeIf { v.insuredTill == 0L },
        "PUC till".takeIf { v.pucTill == 0L && !electric },
        "road tax".takeIf { v.taxTill == 0L },
        "RC valid till".takeIf { v.regValidTill == 0L && v.fitnessTill == 0L },
        "registered on".takeIf { v.regDate == 0L },
        "owner".takeIf { v.owner.isBlank() },
        "chassis number".takeIf { v.chassis.isBlank() },
        "engine number".takeIf { v.engine.isBlank() },
        "insurer".takeIf { v.insurer.isBlank() },
        "policy number".takeIf { v.policyNumber.isBlank() },
        "RC photos".takeIf { v.front == null && v.back == null },
    )
    if (missing.isEmpty()) return
    Group {
        row {
            LinkRow(
                Icons.Rounded.EditNote, Tint.API, "${missing.size} ${if (missing.size == 1) "detail" else "details"} missing",
                missing.joinToString(", ").replaceFirstChar { it.uppercase() } + ". Tap to type them, or paste a page from below",
            ) { onEdit() }
        }
    }
}

/** Where each detail can be looked up for free. A tap copies the number and opens the site. */
@Composable
private fun VehicleLookups(v: VehicleItem, sms: Boolean, onOpen: (String) -> Unit) {
    val plate = v.number
    Section("Look it up")
    Group {
        row { LinkRow(Icons.Rounded.TravelExplore, Tint.VEHICLE, "Parivahan", "Owner, model, fuel, class, fitness, tax, insurance and PUC dates") { onOpen("https://vahan.parivahan.gov.in/nrservices/faces/user/citizen/searchstatus.xhtml") } }
        row { LinkRow(Icons.Rounded.Folder, Tint.VEHICLE, "DigiLocker", "The RC itself, with chassis and engine numbers. Sign in, then Issued documents") { onOpen("https://www.digilocker.gov.in/") } }
        row { LinkRow(Icons.Rounded.PhoneAndroid, Tint.VEHICLE, "mParivahan", "The government's app: the virtual RC and its details") { onOpen("https://play.google.com/store/search?q=mParivahan&c=apps") } }
        row { LinkRow(Icons.Rounded.Policy, Tint.VEHICLE, "Insurance (IIB)", "Who insures it and till when, from the Insurance Information Bureau") { onOpen("https://iib.gov.in/") } }
        row {
            LinkRow(Icons.Rounded.LocalGasStation, Tint.VEHICLE, "PUC certificate",
                "Its number and till when. Needs the last 5 of the chassis" + (v.chassis.takeIf { it.length >= 5 }?.let { ": ${it.takeLast(5)}" } ?: "")) {
                onOpen("https://puc.parivahan.gov.in/puc/")
            }
        }
        row { LinkRow(Icons.Rounded.Gavel, Tint.VEHICLE, "Challans", "Traffic fines on it, from eChallan") { onOpen("https://echallan.parivahan.gov.in/index/accused-challan") } }
        if (sms && plate.isNotEmpty()) row {
            LinkRow(Icons.Rounded.Sms, Tint.VEHICLE, "SMS to VAHAN", "Texts VAHAN $plate to 7738299899 for the basics. It may not answer any more") {
                onOpen("sms:7738299899?body=VAHAN%20$plate")
            }
        }
    }
    SoftNote("Each copies the number first: paste it on the site. Nothing is sent from the app.", Tint.NEUTRAL, Icons.Rounded.Info)
}

private fun ordinal(n: Int) = when {
    n % 100 in 11..13 -> "${n}th"
    n % 10 == 1 -> "${n}st"
    n % 10 == 2 -> "${n}nd"
    n % 10 == 3 -> "${n}rd"
    else -> "${n}th"
}

/** Adds or changes one visit to the workshop. */
@Composable
private fun VisitSheet(visit: ServiceVisit?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (ServiceVisit) -> Unit) {
    var date by remember { mutableStateOf(Dates.field(visit?.date ?: nowMillis().let { it - it % 86_400_000L })) }
    var km by remember { mutableStateOf(visit?.km?.takeIf { it > 0 }?.toString() ?: "") }
    var workshop by remember { mutableStateOf(visit?.workshop ?: "") }
    var cost by remember { mutableStateOf(visit?.cost ?: "") }
    var notes by remember { mutableStateOf(visit?.notes ?: "") }
    KitSheet(if (visit == null) "Add a service" else "Service", Tint.VEHICLE, Icons.Rounded.Build, onDismiss, actions = {
        if (onDelete != null) ToolbarAction(Icons.Rounded.DeleteOutline, "Remove this visit", danger = true) { onDelete(); onDismiss() }
    }) { close ->
        Group {
            row { FormDate(Icons.Rounded.CalendarMonth, Tint.VEHICLE, "Day", date) { date = it } }
            row { FormField(Icons.Rounded.Speed, Tint.VEHICLE, "Odometer (km)", km, { km = it.filter(Char::isDigit) }, "24500", keyboardType = KeyboardType.Number) }
            row { FormField(Icons.Rounded.Build, Tint.VEHICLE, "Workshop", workshop, { workshop = it }, "The service centre", capitalize = true) }
            row { FormField(Icons.Rounded.ReceiptLong, Tint.VEHICLE, "Cost (₹)", cost, { cost = it }, "4,250", keyboardType = KeyboardType.Number) }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "What was done", notes, { notes = it }, "Oil change, brake pads", singleLine = false) }
        }
        Spacer(Modifier.height(16.dp))
        MainButton("Save", Modifier.fillMaxWidth(), enabled = Dates.parse(date) != null) {
            close { onSave(ServiceVisit(Dates.parse(date) ?: 0, km.toIntOrNull() ?: 0, workshop.trim(), cost.trim(), notes.trim())) }
        }
    }
}

// ---- adding or changing a vehicle ----

@Composable
fun VehicleEditScreen(state: AppState, id: String?) {
    val existing = id?.let { i -> state.vault.vehicles.value.firstOrNull { it.id == i } }
    var v by remember { mutableStateOf(existing ?: VehicleItem()) }
    var numberText by remember { mutableStateOf(existing?.plate ?: "") }
    val dates = remember {
        mutableStateMapOf(
            "reg" to Dates.field(existing?.regDate ?: 0), "regValid" to Dates.field(existing?.regValidTill ?: 0), "card" to Dates.field(existing?.cardIssued ?: 0),
            "insFrom" to Dates.field(existing?.insuredFrom ?: 0), "insTill" to Dates.field(existing?.insuredTill ?: 0),
            "puc" to Dates.field(existing?.pucTill ?: 0), "tax" to Dates.field(existing?.taxTill ?: 0), "fitness" to Dates.field(existing?.fitnessTill ?: 0),
        )
    }
    var scanning by remember { mutableStateOf(false) }
    var pickIcon by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf<CropJob?>(null) }
    var source by remember { mutableStateOf<PhotoSlot?>(null) }
    // The photo open full screen, from a tap on a filled slot.
    var looking by remember { mutableStateOf<Attachment?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    fun apply(f: IdScan.FoundVehicle, said: String) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        fun pick(key: String, old: String) = f.values[key]?.takeIf { it.isNotBlank() }?.uppercase() ?: old
        if (f.number.isNotEmpty()) numberText = VehicleKinds.plate(f.number)
        v = v.copy(
            chassis = f.chassis.ifBlank { v.chassis }, engine = f.engine.ifBlank { v.engine },
            owner = pick("owner", v.owner), maker = pick("maker", v.maker), model = pick("model", v.model), colour = pick("colour", v.colour),
            rto = pick("rto", v.rto), vehicleClass = pick("class", v.vehicleClass), financier = pick("financier", v.financier),
            insurer = pick("insurer", v.insurer), policyNumber = pick("policy", v.policyNumber), norms = pick("norms", v.norms),
            fuel = f.values["fuel"]?.let { t -> VehicleKinds.fuels.firstOrNull { t.contains(it.second, true) }?.first } ?: v.fuel,
            pucNumber = pick("pucNumber", v.pucNumber),
        )
        listOf(
            "regDate" to "reg", "regValidTill" to "regValid", "insuredFrom" to "insFrom", "insuredTill" to "insTill",
            "pucTill" to "puc", "taxTill" to "tax", "fitnessTill" to "fitness",
        ).forEach { (from, to) -> f.values[from]?.let { Dates.parse(it) }?.let { dates[to] = Dates.field(it) } }
        state.say(scope, said)
    }

    fun applyScan(text: String) {
        val f = IdScan.vehicle(text)
        if (f == null) { state.say(scope, "No registration number in that QR"); return }
        apply(f, if (f.values.isEmpty()) "Read the number" else "Read the RC's details")
    }

    // The page copied from Parivahan, DigiLocker, the insurer or the PUC site: whatever it has fills the form.
    fun applyPaste() {
        val text = clipboard.getText()?.text.orEmpty()
        if (text.isBlank()) { state.say(scope, "Nothing copied. Copy the whole page first (select all, copy)"); return }
        val f = IdScan.vehiclePage(text) ?: IdScan.vehicle(text)
        if (f == null || (f.values.isEmpty() && f.chassis.isEmpty() && f.engine.isEmpty() && f.number.isEmpty())) { state.say(scope, "Couldn't read any vehicle details in the copied text"); return }
        val n = f.values.size + listOf(f.number, f.chassis, f.engine).count { it.isNotEmpty() }
        apply(f, "Filled $n ${if (n == 1) "detail" else "details"}. Check them, then Save")
    }

    val scanner = state.platform.qrScanner
    if (scanning && scanner != null) { scanner({ text -> scanning = false; applyScan(text) }, { scanning = false }); return }
    cropping?.let { job -> CropScreen(state, job, Tint.VEHICLE, { a -> v = v.withPhoto(job.slot, a); cropping = null }) { cropping = null }; return }

    val number = VehicleKinds.clean(numberText)
    val canSave = (number.isNotEmpty() || v.maker.isNotBlank() || v.model.isNotBlank()) && datesRead(dates.values)

    fun date(key: String) = Dates.parse(dates[key].orEmpty()) ?: 0L
    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.saveVehicle(
            v.copy(
                // An RC is written in capitals only.
                number = number, maker = v.maker.trim().uppercase(), model = v.model.trim().uppercase(), variant = v.variant.trim().uppercase(), colour = v.colour.trim().uppercase(),
                owner = v.owner.trim().uppercase(), ownerRelation = v.ownerRelation.trim().uppercase(), ownerAddress = v.ownerAddress.trim().uppercase(),
                bodyType = v.bodyType.trim().uppercase(), cylinders = v.cylinders.trim(), power = v.power.trim(), wheelBase = v.wheelBase.trim(),
                unladen = v.unladen.trim(), laden = v.laden.trim(), cardIssued = date("card"), rto = v.rto.trim().uppercase(), vehicleClass = v.vehicleClass.trim().uppercase(), chassis = v.chassis.trim().uppercase(),
                engine = v.engine.trim().uppercase(), cc = v.cc.trim().uppercase(), norms = v.norms.trim().uppercase(), financier = v.financier.trim().uppercase(),
                insurer = v.insurer.trim().uppercase(), policyNumber = v.policyNumber.trim().uppercase(), idv = v.idv.trim(), ncb = v.ncb.trim(),
                pucNumber = v.pucNumber.trim().uppercase(), fastagBank = v.fastagBank.trim().uppercase(), fastagId = v.fastagId.trim().uppercase(), notes = v.notes.trim(),
                regDate = date("reg"), regValidTill = date("regValid"), insuredFrom = date("insFrom"), insuredTill = date("insTill"),
                pucTill = date("puc"), taxTill = date("tax"), fitnessTill = date("fitness"),
            ),
        )
        state.pop()
        if (existing == null) state.push(Screen.VehicleView(saved.id))
        state.say(scope, "Saved")
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalAllCaps provides true) {
        Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
            TopBar({ state.pop() })
            DetailHeader(if (existing == null) "New vehicle" else "Edit vehicle", listOf(v.maker, v.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { VehicleKinds.label(v.kind) }, null, Tint.VEHICLE,
                below = { NumberPlate(number, v.kind, v.fuel, Modifier.padding(top = 12.dp)) }) {
                VehicleLogo(state, v.iconId, v.maker, v.kind, 84.dp, RoundedCornerShape(24.dp))
            }
            ScanActions(
                state, Tint.VEHICLE, "The QR on the RC card, mParivahan or DigiLocker", onCamera = { scanning = true },
                extra = listOf(QuickAction(Icons.Rounded.ContentPaste, "Paste details", "The page copied from Parivahan, the insurer or PUC") { applyPaste() }),
                onText = ::applyScan,
            )
            val pickSlot: (Int) -> Unit = { slot -> source = vehicleSlots(v).first { it.id == slot } }
            Section("RC photos")
            PhotoSlots(vehicleSlots(v), Tint.VEHICLE, pickSlot, { slot -> v = v.withPhoto(slot, null) }) { looking = it }
            Section("Documents")
            DocRows(vehicleSlots(v), Tint.VEHICLE, pickSlot, { slot -> v = v.withPhoto(slot, null) }) { looking = it }
            PhotoSource(state, source, Tint.VEHICLE, { cropping = it }, { slot, a -> v = v.withPhoto(slot, a) }) { source = null }
            FileViewer(state, looking, sides = sidesOf(vehicleSlots(v)), onReplace = { a -> source = vehicleSlots(v).firstOrNull { it.photo == a } }) { looking = null }
            Group {
                row {
                    FormField(Icons.Rounded.Numbers, Tint.VEHICLE, "Registration number", numberText, { numberText = it.uppercase() }, "KA 01 AB 1234", mono = true,
                        keyboardType = KeyboardType.Ascii, error = if (number.isNotEmpty() && !VehicleKinds.looksLikePlate(number)) "Registration number: doesn't look like KA 01 AB 1234" else null)
                }
                row { FormChoice(vehicleIcon(v.kind), Tint.VEHICLE, "Kind", VehicleKinds.all, v.kind) { v = v.copy(kind = it) } }
                row {
                    FormRow(Icons.Rounded.Factory, Tint.VEHICLE, "Maker") {
                        BareField(v.maker, { v = v.copy(maker = it.uppercase()) }, "MARUTI SUZUKI", capitalization = KeyboardCapitalization.Characters)
                        Row(Modifier.padding(top = 8.dp).fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VehicleKinds.makersFor(v.kind, v.maker).forEach { m -> Chip(m, selected = m.equals(v.maker.trim(), true), onClick = { v = v.copy(maker = m.uppercase()) }) }
                        }
                    }
                }
                row { FormField(vehicleIcon(v.kind), Tint.VEHICLE, "Model", v.model, { v = v.copy(model = it) }, "Swift", capitalize = true) }
                row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.VEHICLE, "Variant", v.variant, { v = v.copy(variant = it) }, "ZXi AMT", capitalize = true) }
                row { FormChoice(Icons.Rounded.LocalGasStation, Tint.VEHICLE, "Fuel", VehicleKinds.fuels, v.fuel) { v = v.copy(fuel = if (v.fuel == it) "" else it) } }
                row { FormField(Icons.Rounded.ColorLens, Tint.VEHICLE, "Colour", v.colour, { v = v.copy(colour = it) }, "Pearl white", capitalize = true) }
                row { FormField(Icons.Rounded.CalendarMonth, Tint.VEHICLE, "Year made", if (v.year > 0) "${v.year}" else "", { v = v.copy(year = it.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) }, "2021", keyboardType = KeyboardType.Number) }
            }
            Section("Registration")
            Group {
                row { FormField(Icons.Rounded.Person, Tint.VEHICLE, "Owner", v.owner, { v = v.copy(owner = it) }, "As on the RC", capitalize = true) }
                row { FormField(Icons.Rounded.Groups, Tint.VEHICLE, "Son / wife / daughter of", v.ownerRelation, { v = v.copy(ownerRelation = it.uppercase()) }, "For an individual owner", capitalize = true) }
                row {
                    FormRow(Icons.Rounded.Home, Tint.VEHICLE, "Address") {
                        BareField(v.ownerAddress, { v = v.copy(ownerAddress = it.uppercase()) }, "As on the RC", singleLine = false, maxLines = 4, capitalization = KeyboardCapitalization.Characters)
                    }
                }
                row { FormChoice(Icons.Rounded.Groups, Tint.VEHICLE, "Owner number", (1..4).map { it to ordinal(it) }, v.ownerSerial) { v = v.copy(ownerSerial = if (v.ownerSerial == it) 0 else it) } }
                row { FormDate(Icons.Rounded.Event, Tint.VEHICLE, "Registered on", dates["reg"].orEmpty()) { dates["reg"] = it } }
                row { FormDate(Icons.Rounded.EventAvailable, Tint.VEHICLE, "Registration valid till", dates["regValid"].orEmpty()) { dates["regValid"] = it } }
                row { FormField(Icons.Rounded.AccountBalance, Tint.VEHICLE, "RTO", v.rto, { v = v.copy(rto = it) }, "Bengaluru Central, KA01", capitalize = true) }
                row { FormClasses(vehicleIcon(v.kind), Tint.VEHICLE, "Vehicle class", v.vehicleClass, rcClasses.map { it to null }) { v = v.copy(vehicleClass = it) } }
                row { FormSecret(Icons.Rounded.Numbers, Tint.VEHICLE, "Chassis number", v.chassis, { v = v.copy(chassis = it) }, keyboardType = KeyboardType.Ascii) }
                row { FormSecret(Icons.Rounded.Factory, Tint.VEHICLE, "Engine number", v.engine, { v = v.copy(engine = it) }, keyboardType = KeyboardType.Ascii) }
                row { FormField(Icons.Rounded.Speed, Tint.VEHICLE, "Engine (cc)", v.cc, { v = v.copy(cc = it) }, "1197") }
                row { FormField(Icons.Rounded.Person, Tint.VEHICLE, "Seats", if (v.seats > 0) "${v.seats}" else "", { v = v.copy(seats = it.filter(Char::isDigit).take(2).toIntOrNull() ?: 0) }, "5", keyboardType = KeyboardType.Number) }
                row { FormField(Icons.Rounded.LocalGasStation, Tint.VEHICLE, "Emission norms", v.norms, { v = v.copy(norms = it) }, "BS VI") }
                row { FormField(vehicleIcon(v.kind), Tint.VEHICLE, "Body type", v.bodyType, { v = v.copy(bodyType = it.uppercase()) }, "SALOON", capitalize = true) }
                row { FormField(Icons.Rounded.Speed, Tint.VEHICLE, "Cylinders", v.cylinders, { v = v.copy(cylinders = it.filter(Char::isDigit).take(2)) }, "4", keyboardType = KeyboardType.Number) }
                row { FormField(Icons.Rounded.Speed, Tint.VEHICLE, "Horse power (BHP/kW)", v.power, { v = v.copy(power = it) }, "88.5", keyboardType = KeyboardType.Decimal) }
                row { FormField(Icons.Rounded.Straighten, Tint.VEHICLE, "Wheel base (mm)", v.wheelBase, { v = v.copy(wheelBase = it.filter(Char::isDigit).take(5)) }, "2450", keyboardType = KeyboardType.Number) }
                row { FormField(Icons.Rounded.Scale, Tint.VEHICLE, "Unladen weight (kg)", v.unladen, { v = v.copy(unladen = it.filter(Char::isDigit).take(6)) }, "910", keyboardType = KeyboardType.Number) }
                row { FormField(Icons.Rounded.Scale, Tint.VEHICLE, "Laden weight (kg)", v.laden, { v = v.copy(laden = it.filter(Char::isDigit).take(6)) }, "1355", keyboardType = KeyboardType.Number) }
                row { FormDate(Icons.Rounded.Event, Tint.VEHICLE, "Card issued", dates["card"].orEmpty()) { dates["card"] = it } }
                row { FormField(Icons.Rounded.AccountBalance, Tint.BANK, "Hypothecated to", v.financier, { v = v.copy(financier = it) }, "The lender, until the loan is paid", capitalize = true) }
            }
            Section("Insurance")
            Group {
                row { FormField(Icons.Rounded.Policy, Tint.VEHICLE, "Insurer", v.insurer, { v = v.copy(insurer = it) }, "The insurance company", capitalize = true) }
                row { FormField(Icons.Rounded.Numbers, Tint.VEHICLE, "Policy number", v.policyNumber, { v = v.copy(policyNumber = it) }, mono = true) }
                row { FormChoice(Icons.Rounded.Policy, Tint.VEHICLE, "Cover", VehicleKinds.policyTypes.map { it to it }, v.policyType) { v = v.copy(policyType = if (v.policyType == it) "" else it) } }
                row { FormDate(Icons.Rounded.Event, Tint.VEHICLE, "From", dates["insFrom"].orEmpty()) { dates["insFrom"] = it } }
                row { FormDate(Icons.Rounded.EventAvailable, Tint.VEHICLE, "Till", dates["insTill"].orEmpty()) { dates["insTill"] = it } }
                row { FormField(Icons.Rounded.ReceiptLong, Tint.VEHICLE, "IDV (₹)", v.idv, { v = v.copy(idv = it) }, "5,40,000", keyboardType = KeyboardType.Number) }
                row { FormField(Icons.Rounded.ReceiptLong, Tint.VEHICLE, "No-claim bonus", v.ncb, { v = v.copy(ncb = it) }, "25%") }
            }
            Section("PUC, tax and fitness")
            Group {
                row { FormField(Icons.Rounded.LocalGasStation, Tint.VEHICLE, "PUC certificate number", v.pucNumber, { v = v.copy(pucNumber = it) }, mono = true) }
                row { FormDate(Icons.Rounded.EventAvailable, Tint.VEHICLE, "PUC valid till", dates["puc"].orEmpty()) { dates["puc"] = it } }
                row { FormDate(Icons.Rounded.ReceiptLong, Tint.VEHICLE, "Road tax paid till", dates["tax"].orEmpty()) { dates["tax"] = it } }
                row { FormDate(Icons.Rounded.Build, Tint.VEHICLE, "Fitness valid till", dates["fitness"].orEmpty()) { dates["fitness"] = it } }
            }
            Section("FASTag")
            Group {
                row { FormField(Icons.Rounded.Toll, Tint.VEHICLE, "Issued by", v.fastagBank, { v = v.copy(fastagBank = it) }, "The bank or app", capitalize = true) }
                row { FormField(Icons.Rounded.Numbers, Tint.VEHICLE, "Tag ID", v.fastagId, { v = v.copy(fastagId = it) }, mono = true) }
            }
            // The RC, insurance and PUC have their own places above; files kept before those existed still show here.
            if (v.files.isNotEmpty()) {
                Section(if (v.files.size == 1) "File" else "Files")
                FilesGroup(state, v.files, Tint.VEHICLE, null) { i -> v = v.copy(files = v.files.filterIndexed { j, _ -> j != i }) }
            }
            Section("More")
            Group {
                row {
                    LinkRow(
                        Icons.Rounded.Image, Tint.NEUTRAL, "Picture", if (v.iconId.isEmpty()) "The maker's logo. Tap to use another" else "Your own. Tap to change it",
                        trailing = { VehicleLogo(state, v.iconId, v.maker, v.kind, 34.dp) },
                    ) { pickIcon = true }
                }
                row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", v.notes, { v = v.copy(notes = it) }, singleLine = false) }
            }
        }
    }
    if (pickIcon) IconSheet(state, v.iconId, v.maker.ifBlank { "?" }, vehicleIcon(v.kind), { v = v.copy(iconId = it) }) { pickIcon = false }
}
