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
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        // The whole picture, fitted inside the square: a wide logo keeps its ends.
        val k = size.toFloat() / maxOf(src.width, src.height)
        val w = src.width * k
        val h = src.height * k
        val place = RectF((size - w) / 2f, (size - h) / 2f, (size + w) / 2f, (size + h) / 2f)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, null, place, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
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

    actual fun pixels(bytes: ByteArray, maxSide: Int): Pixels? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // Decode at a power-of-two scale still at least maxSide, then shrink the rest of the way.
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: return null
        val k = minOf(1f, maxSide.toFloat() / maxOf(bmp.width, bmp.height))
        val turn = runCatching {
            when (android.media.ExifInterface(bytes.inputStream()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
            }
        }.getOrDefault(0f)
        if (k < 1f || turn != 0f) {
            val m = android.graphics.Matrix().apply { postScale(k, k); postRotate(turn) }
            val next = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (next !== bmp) bmp.recycle()
            bmp = next
        }
        val out = IntArray(bmp.width * bmp.height)
        bmp.getPixels(out, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        Pixels(bmp.width, bmp.height, out).also { bmp.recycle() }
    }.getOrNull()

    actual fun pdfPages(bytes: ByteArray, maxSide: Int, most: Int): List<ByteArray>? = runCatching {
        // Android's PDF reader wants a file it can seek in: one in the cache, gone straight after.
        val file = java.io.File.createTempFile("page", ".pdf")
        try {
            file.writeBytes(bytes)
            android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                android.graphics.pdf.PdfRenderer(fd).use { pdf ->
                    (0 until minOf(pdf.pageCount, most)).map { i ->
                        pdf.openPage(i).use { page ->
                            val k = maxSide.toFloat() / maxOf(page.width, page.height)
                            val w = (page.width * k).toInt().coerceAtLeast(1)
                            val h = (page.height * k).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val out = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                            bmp.recycle()
                            out.toByteArray()
                        }
                    }
                }
            }
        } finally { file.delete() }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    actual fun jpeg(p: Pixels, quality: Int): ByteArray? = runCatching {
        val bmp = Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888)
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it); bmp.recycle() }.toByteArray()
    }.getOrNull()
}
