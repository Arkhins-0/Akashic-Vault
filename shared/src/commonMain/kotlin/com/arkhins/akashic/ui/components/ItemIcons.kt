package com.arkhins.akashic.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.vault.IconItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Decoded icons, kept while the app runs so lists don't decode on every frame. */
private val decoded = HashMap<String, ImageBitmap?>()

private fun bitmapOf(icon: IconItem): ImageBitmap? =
    decoded.getOrPut(icon.id + ":" + icon.png.length) { runCatching { Images.decode(Vault.unb64(icon.png)) }.getOrNull() }

/** Corners in step with the letter tile: 12dp at 44dp. */
private fun cornerFor(size: Dp) = (size.value * 0.29f).dp

/** An item's icon id when the person picked a logo from the catalog, not an uploaded picture. */
const val BRAND_ICON = "brand:"

fun brandIconId(brand: Brand) = BRAND_ICON + brand.slug

/** The brand picked for [iconId], if it is a catalog logo. */
fun brandOf(iconId: String): Brand? =
    if (iconId.startsWith(BRAND_ICON)) BrandCatalog.bySlug(iconId.removePrefix(BRAND_ICON)) else null

/**
 * What an item looks like: its uploaded picture, a brand, or neither; and the colour that goes with
 * it. With an uploaded picture, [platform] is still the service the name says it is for (GitHub
 * behind your own photo), and [fit] says how a see-through picture sits in a frame.
 */
class Logo(val bitmap: ImageBitmap?, val brand: Brand?, val color: Color?, val fit: Fit? = null, val platform: Brand? = null)

/**
 * How an uploaded picture with see-through parts (a logo cut out of its background, an SVG) sits in
 * a frame: the middle of its drawing and how far the drawing reaches from there, in the picture's
 * own pixels. [full] is a round drawing, which fills a round frame to the edge; anything else is
 * set inside the frame on [backing], like the catalog's logos on their white disc.
 */
class Fit(val cx: Float, val cy: Float, val radius: Float, val full: Boolean, val backing: Color?)

/** How much of a frame a cut-out drawing takes, corner to corner. */
private const val GLYPH_SHARE = 0.8f

private val fits = HashMap<String, Fit?>()

private fun fitFor(icon: IconItem, bitmap: ImageBitmap): Fit? {
    val key = icon.id + ":" + icon.png.length
    if (key !in fits) fits[key] = fitOf(bitmap)
    return fits[key]
}

/**
 * Null for a picture that covers the round middle of its square (a photo, a round badge, an app
 * icon with rounded corners): it simply fills the frame. Otherwise where its drawing sits.
 */
internal fun fitOf(bitmap: ImageBitmap): Fit? = runCatching {
    val px = bitmap.toPixelMap()
    val w = px.width
    val h = px.height
    val step = maxOf(1, minOf(w, h) / 128)
    val midX = w / 2f
    val midY = h / 2f
    val inner = minOf(w, h) / 2f
    var inside = 0; var insideSolid = 0
    var minX = w; var minY = h; var maxX = -1; var maxY = -1
    var light = 0f; var solid = 0
    for (y in 0 until h step step) for (x in 0 until w step step) {
        val c = px[x, y]
        val opaque = c.alpha >= 0.5f
        val dx = x + 0.5f - midX
        val dy = y + 0.5f - midY
        if (dx * dx + dy * dy <= inner * inner) { inside++; if (opaque) insideSolid++ }
        if (!opaque) continue
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
        light += c.luminance(); solid++
    }
    if (solid == 0 || inside == 0 || insideSolid >= inside * 0.97f) return null
    val cx = (minX + maxX + step) / 2f
    val cy = (minY + maxY + step) / 2f
    var far = 0f
    for (y in 0 until h step step) for (x in 0 until w step step) {
        if (px[x, y].alpha < 0.5f) continue
        val dx = x + step / 2f - cx
        val dy = y + step / 2f - cy
        far = maxOf(far, dx * dx + dy * dy)
    }
    val radius = sqrt(far).coerceAtLeast(1f)
    // A round drawing covers its own circle; a letter or a mark leaves most of it empty.
    val covers = solid * step * step / (kotlin.math.PI.toFloat() * radius * radius)
    val full = covers >= 0.9f
    Fit(cx, cy, radius, full, if (full) null else if (light / solid > 0.8f) Color(0xFF1A1418) else Color.White)
}.getOrNull()

/** True when a prepared icon shows nothing at all: an SVG with no drawing in it, or one cut short. */
internal fun blankPicture(png: ByteArray): Boolean = runCatching {
    val px = (Images.decode(png) ?: return true).toPixelMap()
    for (y in 0 until px.height step 2) for (x in 0 until px.width step 2) if (px[x, y].alpha > 0.05f) return false
    true
}.getOrDefault(true)

/** An uploaded picture in a frame of [shape]: filling it, or set inside it as its [fit] says. */
@Composable
internal fun Picture(bitmap: ImageBitmap, fit: Fit?, name: String?, size: Dp, shape: Shape) {
    if (fit == null) {
        Image(bitmap, name, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        return
    }
    Canvas(Modifier.size(size).clip(shape).background(fit.backing ?: Color.Transparent)) {
        val k = this.size.minDimension / 2f * (if (fit.full) 1f else GLYPH_SHARE) / fit.radius
        drawImage(
            bitmap,
            dstOffset = IntOffset((center.x - fit.cx * k).roundToInt(), (center.y - fit.cy * k).roundToInt()),
            dstSize = IntSize((bitmap.width * k).roundToInt(), (bitmap.height * k).roundToInt()),
            filterQuality = FilterQuality.High,
        )
    }
}

/**
 * Works out an item's logo: the uploaded picture or the picked logo when it has one, otherwise the
 * brand its [name] matches. The colour is the brand's, or the main colour of the uploaded picture.
 */
@Composable
fun rememberLogo(state: AppState, iconId: String, name: String): Logo {
    val icons by state.vault.icons.collectAsState()
    val icon = if (iconId.isEmpty() || iconId.startsWith(BRAND_ICON)) null else icons.firstOrNull { it.id == iconId }
    val bitmap = icon?.let { remember(it.id, it.png.length) { bitmapOf(it) } }
    val named = remember(name) { Brands.find(name) }
    val brand = remember(iconId, name) { brandOf(iconId) ?: named }
    val fit = if (bitmap != null) remember(icon.id, icon.png.length) { fitFor(icon, bitmap) } else null
    val color = when {
        bitmap != null -> remember(icon.id, icon.png.length) { accents.getOrPut(icon.id + ":" + icon.png.length) { accentOf(bitmap) } }
        else -> brand?.color
    }
    return Logo(bitmap, if (bitmap != null) null else brand, color, fit, if (bitmap != null) named else null)
}

/** Main colours of uploaded pictures, kept while the app runs. */
private val accents = HashMap<String, Color?>()

/**
 * A picture's own main colour, for the banner behind it: the average of its coloured pixels,
 * skipping see-through, white, black and grey ones. A picture with no colour (a black or grey
 * logo) gives the average of its dark pixels, so a black logo gets a near-black banner.
 */
internal fun accentOf(bitmap: ImageBitmap): Color? = runCatching {
    val px = bitmap.toPixelMap()
    val step = maxOf(1, minOf(px.width, px.height) / 48)
    var r = 0f; var g = 0f; var b = 0f; var n = 0
    var dr = 0f; var dg = 0f; var db = 0f; var dn = 0
    for (y in 0 until px.height step step) for (x in 0 until px.width step step) {
        val c = px[x, y]
        if (c.alpha < 0.8f) continue
        val max = maxOf(c.red, c.green, c.blue)
        val min = minOf(c.red, c.green, c.blue)
        if (max - min >= 0.18f && max >= 0.12f) { r += c.red; g += c.green; b += c.blue; n++ }
        else if (max < 0.85f) { dr += c.red; dg += c.green; db += c.blue; dn++ }
    }
    when {
        n >= 12 -> Color(r / n, g / n, b / n)
        dn >= 12 -> Color(dr / dn, dg / dn, db / dn)
        else -> null
    }
}.getOrNull()

/** Text and marks on top of a brand colour: white, or near-black on light colours like Snapchat's yellow. */
fun Color.contentOn(): Color = if (luminance() > 0.55f) Color(0xFF1A1418) else Color.White

/** A brand colour as a fill: black brands (GitHub, X) are lifted a little in dark mode so the tile shows. */
@Composable
fun brandFill(color: Color): Color {
    val c = MaterialTheme.colorScheme
    return if (c.background.luminance() < 0.5f && color.luminance() < 0.03f) c.surfaceContainerHighest else color
}

/**
 * A logo in its own colour, like an authenticator's list: the uploaded picture, the brand's mark
 * on its colour, or the first letter on [tint]. Round by default.
 *
 * With [ring] (the colour behind the logo), an uploaded picture also wears the service's own logo
 * as a small disc at its bottom right, so your photo still says which service the account is on.
 */
@Composable
fun BrandLogo(logo: Logo, name: String, size: Dp, tint: Tint, shape: Shape = CircleShape, ring: Color? = null) {
    if (ring == null || logo.bitmap == null) { BrandFace(logo, name, size, tint, shape); return }
    Box(Modifier.size(size)) {
        BrandFace(logo, name, size, tint, shape)
        // A thin light rim: the banner takes the picture's own colour, and without it a blue
        // picture on its blue banner has no edge.
        Box(Modifier.matchParentSize().border(1.5.dp, Color.White.copy(alpha = 0.85f), shape))
        val mark = logo.platform ?: return@Box
        val disc = size * 0.46f
        val edge = size * 0.035f
        Box(Modifier.align(Alignment.BottomEnd).offset(x = size * 0.1f, y = size * 0.1f).size(disc).clip(CircleShape).background(ring).padding(edge)) {
            BrandDisc(mark, disc - edge * 2)
        }
    }
}

/** Brands drawn white on their own colour in dark mode, as they show themselves on dark pages. */
private val WHITE_ON_OWN_IN_DARK = setOf("visa")

/**
 * [brand] on a white disc, like the service's own app icon: the logo in its own colours when the
 * app carries it (Google's four-colour G), else the one-colour mark in the brand's colour.
 */
@Composable
fun BrandDisc(brand: Brand, size: Dp, shape: Shape = CircleShape) {
    val full = rememberColorLogo(brand)
    // In dark mode a brand that shows itself white on its own colour (Visa) does so here too.
    val own = isDark() && full == null && brand.slug in WHITE_ON_OWN_IN_DARK
    val mark = if (own) Color.White else brand.color.let { if (it.luminance() > 0.75f) androidx.compose.ui.graphics.lerp(it, Color.Black, 0.35f) else it }
    Box(Modifier.size(size).clip(shape).background(if (own) brand.color else Color.White), contentAlignment = Alignment.Center) {
        // An app's own icon fills the disc, as the app shows on a phone's home screen.
        if (full != null && full.app) Image(full.image, null, Modifier.fillMaxSize())
        // A wide logo (a bank's name beside its mark) gets the disc's width, or it would be too small to read.
        else if (full != null && full.ratio > 1.3f) Image(full.image, null, Modifier.width(size * 0.8f).height(size * 0.8f / full.ratio))
        else if (full != null) Image(full.image, null, Modifier.size(size * 0.58f))
        else {
            // The one-colour mark cut to its edges and fitted inside the disc: wide ones get its width.
            val fit = brand.fitted
            if (fit == null) Icon(brand.icon, null, Modifier.size(size * 0.52f), tint = mark)
            else {
                val r = fit.second
                val w = androidx.compose.ui.unit.min(size * (0.82f * r / kotlin.math.sqrt(1f + r * r)), size * (0.58f * r))
                Icon(fit.first, null, Modifier.size(w, w / r), tint = mark)
            }
        }
    }
}

@Composable
private fun BrandFace(logo: Logo, name: String, size: Dp, tint: Tint, shape: Shape) {
    when {
        logo.bitmap != null -> Picture(logo.bitmap, logo.fit, name, size, shape)
        logo.brand != null -> BrandDisc(logo.brand, size, shape)
        else -> Box(Modifier.size(size).clip(shape).background(tint.soft), contentAlignment = Alignment.Center) {
            Text(
                name.trim().firstOrNull()?.uppercase() ?: "?", color = tint.ink, maxLines = 1,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.5f).sp, fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

/**
 * An item's picture: its uploaded icon or picked logo when it has one; otherwise [fallback] (a
 * service symbol) when given, the brand mark when [name] is a known service (GitHub, Stripe…), or
 * the letter tile.
 */
@Composable
fun ItemIcon(state: AppState, iconId: String, name: String, size: Dp = 44.dp, fallback: ImageVector? = null, tint: Tint? = null) {
    val icons by state.vault.icons.collectAsState()
    val icon = if (iconId.isEmpty()) null else icons.firstOrNull { it.id == iconId }
    val bitmap = icon?.let { remember(it.id, it.png.length) { bitmapOf(it) } }
    val fallback = remember(iconId) { brandOf(iconId)?.icon } ?: fallback ?: remember(name) { Brands.of(name) }
    when {
        bitmap != null -> Picture(bitmap, remember(icon.id, icon.png.length) { fitFor(icon, bitmap) }, name, size, RoundedCornerShape(cornerFor(size)))
        tint != null && fallback != null -> TintTile(fallback, tint, size)
        tint != null -> LetterTile(name, tint, size)
        fallback != null -> SymbolTile(fallback, size)
        else -> InitialTile(name, size)
    }
}

@Composable
fun SymbolTile(icon: ImageVector, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(cornerFor(size))).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.55f), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** The "Icon" row in an editor: shows the current picture, opens the chooser. */
@Composable
fun IconChooserRow(state: AppState, iconId: String, name: String, fallback: ImageVector? = null, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 32.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemIcon(state, iconId, name.ifBlank { "?" }, 44.dp, fallback)
        Column(Modifier.weight(1f).padding(start = 20.dp)) {
            Text("Icon", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(
                if (iconId.isEmpty()) "Find a logo, upload one, or pick one already in the vault" else "Tap to change it",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
    }
    if (open) IconSheet(state, iconId, name, fallback, onChange) { open = false }
}

/**
 * Upload a picture, reuse one you uploaded, or go back to the letter. Pictures fetched from websites
 * stay on their logins but aren't listed here. Long-press a picture to delete it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun IconSheet(state: AppState, current: String, name: String, fallback: ImageVector?, onChange: (String) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val icons by state.vault.icons.collectAsState()
    val uploaded = remember(icons) { icons.filter { !it.fromSite } }
    var deleting by remember { mutableStateOf<com.arkhins.akashic.vault.IconItem?>(null) }
    val haptics = LocalHapticFeedback.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun choose(id: String) { onChange(id); scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }

    ModalBottomSheet(onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Icon", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(start = 32.dp, bottom = 12.dp))
            fun took(f: com.arkhins.akashic.platform.PickedFile?) {
                if (f == null) return
                busy = true
                error = null
                scope.launch {
                    val png = withContext(Dispatchers.Default) { Images.toIcon(f.bytes)?.takeUnless { blankPicture(it) } }
                    busy = false
                    if (png == null) error = "That file isn't a picture this app can read. Try a PNG, JPEG or SVG."
                    else choose(state.vault.saveIcon(png, f.name).id)
                }
            }
            val gallery = state.platform.hasGallery
            SettingsRow(
                Icons.Rounded.Image, if (busy) "Preparing…" else if (gallery) "From the gallery" else "Upload a picture",
                if (gallery) "Kept small, encrypted with the rest" else "PNG, JPEG, WebP or SVG. Kept small, encrypted with the rest",
                onClick = { if (!busy) state.platform.pickPicture { took(it) } },
            )
            if (gallery) SettingsRow(Icons.Rounded.FolderOpen, "From a file", "PNG, JPEG, WebP or SVG", onClick = { if (!busy) state.platform.pickPictureFile { took(it) } })
            error?.let { NoteCard(it, Icons.Rounded.Image, warning = true, modifier = Modifier.padding(horizontal = 24.dp)) }
            SectionLabel("Find a logo")
            var query by remember { mutableStateOf("") }
            // A filled search box with no outline until it has focus, like the app's other search boxes.
            OutlinedTextField(
                query, { query = it },
                placeholder = { Text("Search ${BrandCatalog.all.size} logos", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            // Before anything is typed: the item's own match, the popular ones, then every other logo, to scroll through.
            // The logo in use leads, so it is seen without scrolling for it.
            val found = remember(query, name, current) {
                val matched = if (query.isBlank()) Brands.find(name) else null
                if (query.isBlank()) (listOfNotNull(brandOf(current), matched) + BrandCatalog.search("") + BrandCatalog.all).distinct()
                else BrandCatalog.search(query, limit = 60)
            }
            if (found.isEmpty()) {
                Text(
                    "No logo for \"$query\". Upload a picture of it instead.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 14.dp),
                )
            } else {
                // Five and a half rows show, the half row saying there are more. The rest scroll inside this
                // box, with no scrollbar, so the letter and your own pictures stay close below.
                val grid = rememberLazyGridState()
                LaunchedEffect(query) { grid.scrollToItem(0) }
                val line = MaterialTheme.typography.labelMedium.lineHeight
                val row = 74.dp + (if (line.isSp) with(LocalDensity.current) { line.toDp() } else 16.dp)
                val gap = 10.dp
                Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp)) {
                    LazyVerticalGrid(
                        GridCells.Adaptive(64.dp), Modifier.fillMaxWidth().heightIn(max = row * 5.5f + gap * 5).padding(horizontal = 20.dp), grid,
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        items(found, key = { it.slug }) { b -> BrandChoice(b, brandIconId(b) == current) { choose(brandIconId(b)) } }
                    }
                    // A soft edge where the rows run on.
                    if (grid.canScrollForward) Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(30.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerLow))),
                    )
                }
            }
            SettingsRow(Icons.Rounded.FontDownload, if (fallback != null) "Use the symbol" else "Use the letter", "No picture", onClick = { choose("") }, trailing = {
                if (fallback != null) SymbolTile(fallback, 32.dp) else InitialTile(name.ifBlank { "?" }, 32.dp)
            })
            if (uploaded.isNotEmpty()) {
                SectionLabel("Uploaded")
                FlowRow(Modifier.padding(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    uploaded.forEach { icon ->
                        val bitmap = remember(icon.id, icon.png.length) { bitmapOf(icon) } ?: return@forEach
                        val selected = icon.id == current
                        Image(
                            bitmap, icon.label,
                            Modifier.size(56.dp).clip(RoundedCornerShape(15.dp))
                                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(15.dp)) else Modifier)
                                .combinedClickable(
                                    onClick = { choose(icon.id) },
                                    onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); deleting = icon },
                                ),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
                Text(
                    "Long-press a picture to delete it.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 12.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    deleting?.let { icon ->
        val uses = state.vault.iconUses(icon.id)
        ConfirmSheet(
            "Delete this picture?",
            when (uses) {
                0 -> "Nothing uses it."
                1 -> "One item uses it. It goes back to its logo or letter."
                else -> "$uses items use it. They go back to their logo or letter."
            },
            "Delete", Icons.Rounded.Image,
            onCancel = { deleting = null },
        ) {
            state.vault.deleteIcon(icon.id)
            if (icon.id == current) onChange("")
            deleting = null
        }
    }
}

/** One logo in the search results: the mark on its colour, its name under it. */
@Composable
private fun BrandChoice(brand: Brand, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).then(if (selected) Modifier.border(3.dp, c.primary, CircleShape) else Modifier).padding(if (selected) 5.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            BrandLogo(Logo(null, brand, brand.color), brand.title, if (selected) 46.dp else 56.dp, Tint.CODE)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            brand.title, style = MaterialTheme.typography.labelMedium, color = c.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

/** An account's own picture, large, in a sheet: what a tap on the picture opens. */
@Composable
fun PictureSheet(picture: ImageBitmap, name: String, onDismiss: () -> Unit) {
    KitSheet(name, Tint.CODE, Icons.Rounded.Image, onDismiss) {
        Image(
            picture, name,
            Modifier.fillMaxWidth().aspectRatio(picture.width.toFloat() / picture.height.coerceAtLeast(1)).clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.Fit,
        )
    }
}

/**
 * [BrandLogo], and when it is the account's own picture a tap opens it large ([PictureSheet]);
 * a platform's logo leaves the tap to what is under it.
 */
@Composable
fun OpenableLogo(logo: Logo, name: String, size: Dp, tint: Tint, ring: Color? = null) {
    val picture = logo.bitmap
    if (picture == null) { BrandLogo(logo, name, size, tint, ring = ring); return }
    var open by remember { mutableStateOf(false) }
    // No clip: the platform's small disc sits past the circle's edge.
    Box(Modifier.clickable(onClickLabel = "Open the picture") { open = true }) { BrandLogo(logo, name, size, tint, ring = ring) }
    if (open) PictureSheet(picture, name) { open = false }
}
