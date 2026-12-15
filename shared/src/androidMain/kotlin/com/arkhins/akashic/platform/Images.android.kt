package com.arkhins.akashic.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.caverock.androidsvg.SVG
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

actual object Images {
    actual fun toIcon(bytes: ByteArray, size: Int): ByteArray? {
        if (looksLikeSvg(bytes)) return svgIcon(bytes, size)
        // Read the size first, then decode at a reduced scale so a big photo doesn't fill memory.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val side = minOf(src.width, src.height)
        val crop = Rect((src.width - side) / 2, (src.height - side) / 2, (src.width + side) / 2, (src.height + side) / 2)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, crop, Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        src.recycle()
        return ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.PNG, 100, it); out.recycle() }.toByteArray()
    }

    /** An SVG drawn whole into the square, keeping its shape, on a see-through ground. */
    private fun svgIcon(bytes: ByteArray, size: Int): ByteArray? = runCatching {
        // A drawing is only read, never trusted: no entities of its own, and nothing fetched from outside.
        SVG.setInternalEntitiesEnabled(false)
        val svg = SVG.getFromInputStream(bytes.inputStream())
        val w = svg.documentWidth
        val h = svg.documentHeight
        if (svg.documentViewBox == null && w > 0 && h > 0) svg.setDocumentViewBox(0f, 0f, w, h)
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(out), RectF(0f, 0f, size.toFloat(), size.toFloat()))
        ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.PNG, 100, it); out.recycle() }.toByteArray()
    }.getOrNull()

    actual fun decode(bytes: ByteArray): ImageBitmap? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
