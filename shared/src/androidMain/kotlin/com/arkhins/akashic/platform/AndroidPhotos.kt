package com.arkhins.akashic.platform

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * The phone's photos for Akashic's own picker, newest first. Reading them needs "Photos": all of
 * them, or on Android 14+ only the ones the person chose to share. Nothing is copied or kept: a
 * thumbnail lives as long as the picker, and only the photo picked is read whole.
 */
class AndroidPhotos(private val context: Context, private val platform: AndroidPlatform) : PhotoLibrary {
    /** What to ask for: Android 14+ may answer with a chosen few; 13 asks for photos; older, for storage. */
    private val permissions: Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    override val access: PhotoAccess get() = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !has(Manifest.permission.READ_MEDIA_IMAGES) && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PhotoAccess.SOME
        permissions.any(::has) -> PhotoAccess.ALL
        else -> PhotoAccess.NONE
    }

    override fun ask(onDone: () -> Unit) {
        val h = platform.host ?: return onDone()
        platform.externalScreenOpen = true
        h.requestPermissions(permissions) { platform.externalScreenOpen = false; onDone() }
    }

    private val pending = MutableStateFlow<PhotoAsk?>(null)
    override val asking: StateFlow<PhotoAsk?> = pending

    override fun request(ask: PhotoAsk) { pending.value = ask }

    override fun finish(file: PickedFile?) {
        val ask = pending.value ?: return
        pending.value = null
        ask.onResult(file)
    }

    override fun system(onResult: (PickedFile?) -> Unit) = platform.pickFromGalleryApp(onResult)

    override suspend fun recent(limit: Int): List<DevicePhoto> = withContext(Dispatchers.IO) {
        if (access == PhotoAccess.NONE) return@withContext emptyList()
        val out = ArrayList<DevicePhoto>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.BUCKET_DISPLAY_NAME),
                "${MediaStore.Images.Media.MIME_TYPE} != ?", arrayOf("image/gif"),
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { c ->
                val id = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val album = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                while (c.moveToNext() && out.size < limit) out += DevicePhoto(c.getLong(id).toString(), c.getString(album) ?: "Other")
            }
        }
        out
    }

    private fun uri(id: String) = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toLong())

    override suspend fun thumb(id: String, px: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.loadThumbnail(uri(id), Size(px, px), null).asImageBitmap() }.getOrNull()
            ?: runCatching {
                val o = BitmapFactory.Options().apply { inSampleSize = 8 }
                context.contentResolver.openInputStream(uri(id))?.use { BitmapFactory.decodeStream(it, null, o) }?.asImageBitmap()
            }.getOrNull()
    }

    override suspend fun read(id: String): PickedFile? = withContext(Dispatchers.IO) { platform.readFile(uri(id), PICTURE_MAX) }

    companion object {
        /** A camera photo runs to several megabytes, well under this. */
        const val PICTURE_MAX = 24 shl 20
    }
}
