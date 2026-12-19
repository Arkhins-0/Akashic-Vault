package com.arkhins.akashic.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.DevicePhoto
import com.arkhins.akashic.platform.PhotoAccess
import com.arkhins.akashic.platform.PhotoAsk
import com.arkhins.akashic.platform.PhotoLibrary
import com.arkhins.akashic.platform.PickedFile
import kotlinx.coroutines.launch

/**
 * Akashic's own photo picker, as a pull-up: the device's recent photos in a grid, by album. Without
 * access it asks once, the way the system does it (all photos, or a chosen few on Android 14+), and
 * the phone's own gallery app is always a tap away in the corner.
 */
@Composable
fun PhotoSheet(lib: PhotoLibrary, ask: PhotoAsk) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var access by remember { mutableStateOf(lib.access) }
    var round by remember { mutableIntStateOf(0) }
    var photos by remember { mutableStateOf<List<DevicePhoto>?>(null) }
    var album by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf<String?>(null) }
    // What was picked goes back when the sheet has closed; closing without one gives nothing back.
    var picked by remember { mutableStateOf<PickedFile?>(null) }
    LaunchedEffect(access, round) { photos = if (access == PhotoAccess.NONE) emptyList() else lib.recent() }
    fun again() { lib.ask { access = lib.access; round++ } }

    KitSheet(
        ask.title, Tint.NEUTRAL, Icons.Rounded.PhotoLibrary, onDismiss = { lib.finish(picked) },
        actions = { ToolbarAction(Icons.Rounded.Collections, "Open the gallery app") { lib.system { f -> if (f != null) lib.finish(f) } } },
    ) { close ->
        if (access == PhotoAccess.NONE) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TintTile(Icons.Rounded.AddPhotoAlternate, Tint.NEUTRAL, 64.dp)
                Spacer(Modifier.height(14.dp))
                Text("Your photos, right here", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                MainButton("Allow access", Modifier.fillMaxWidth()) { again() }
                Spacer(Modifier.height(6.dp))
                TextButton({ lib.system { f -> if (f != null) lib.finish(f) } }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
                    Text("Open the gallery app", style = MaterialTheme.typography.titleMedium)
                }
            }
            return@KitSheet
        }
        val all = photos
        val albums = remember(all) { all.orEmpty().groupingBy { it.album }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key } }
        val shown = remember(all, album) { all.orEmpty().filter { album == null || it.album == album } }
        ChipRow(Modifier.padding(bottom = 10.dp)) {
            Chip("Recents", Tint.NEUTRAL, selected = album == null, onClick = { album = null })
            albums.forEach { a -> Chip(a, Tint.NEUTRAL, selected = a == album, onClick = { album = a }) }
            // Only some photos shared: more can be added to them.
            if (access == PhotoAccess.SOME) Chip("+ More photos", Tint.CODE, onClick = { again() })
        }
        Box(Modifier.fillMaxWidth().height(460.dp), contentAlignment = Alignment.Center) {
            when {
                all == null -> CircularProgressIndicator()
                shown.isEmpty() -> Text(if (access == PhotoAccess.SOME) "No photos shared yet" else "No photos here", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(shown, key = { it.id }) { p ->
                        Thumb(lib, p, busy = reading == p.id) {
                            if (reading != null) return@Thumb
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            reading = p.id
                            scope.launch {
                                val f = lib.read(p.id)
                                reading = null
                                if (f != null) { picked = f; close {} }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One photo of the grid, its thumbnail read when it comes into view and let go with it. */
@Composable
private fun Thumb(lib: PhotoLibrary, p: DevicePhoto, busy: Boolean, onClick: () -> Unit) {
    val px = with(LocalDensity.current) { 128.dp.roundToPx() }
    val image by produceState<ImageBitmap?>(null, p.id) { value = lib.thumb(p.id, px) }
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (busy) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(26.dp))
        }
    }
}
