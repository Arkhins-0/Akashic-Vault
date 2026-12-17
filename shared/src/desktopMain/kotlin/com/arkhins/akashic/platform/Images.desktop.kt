package com.arkhins.akashic.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength
import org.jetbrains.skia.svg.SVGLengthContext
import org.jetbrains.skia.svg.SVGLengthUnit

actual object Images {
    actual fun toIcon(bytes: ByteArray, size: Int): ByteArray? {
        if (looksLikeSvg(bytes)) return svgIcon(bytes, size)
        val src = runCatching { Image.makeFromEncoded(bytes) }.getOrNull() ?: return null
        // The whole picture, fitted inside the square: a wide logo keeps its ends.
        val k = size.toFloat() / maxOf(src.width, src.height)
        val w = src.width * k
        val h = src.height * k
        val surface = Surface.makeRasterN32Premul(size, size)
        surface.canvas.drawImageRect(
            src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeXYWH((size - w) / 2f, (size - h) / 2f, w, h),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), Paint(), true,
        )
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)?.bytes
    }

    /** An SVG drawn whole into the square, keeping its shape, on a see-through ground. */
    private fun svgIcon(bytes: ByteArray, size: Int): ByteArray? = runCatching {
        val dom = SVGDOM(Data.makeFromBytes(bytes))
        val root = dom.root ?: return null
        if (root.viewBox == null) {
            val own = root.getIntrinsicSize(SVGLengthContext(size.toFloat(), size.toFloat()))
            if (own.x > 0 && own.y > 0) root.viewBox = Rect.makeWH(own.x, own.y)
        }
        root.width = SVGLength(100f, SVGLengthUnit.PERCENTAGE)
        root.height = SVGLength(100f, SVGLengthUnit.PERCENTAGE)
        dom.setContainerSize(size.toFloat(), size.toFloat())
        val surface = Surface.makeRasterN32Premul(size, size)
        dom.render(surface.canvas)
        surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)?.bytes
    }.getOrNull()

    actual fun decode(bytes: ByteArray): ImageBitmap? =
        runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

    // Skia turns a photo upright by its camera tag as it decodes.
    actual fun pixels(bytes: ByteArray, maxSide: Int): Pixels? = runCatching {
        val src = Image.makeFromEncoded(bytes)
        val k = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height))
        val w = maxOf(1, (src.width * k).toInt())
        val h = maxOf(1, (src.height * k).toInt())
        val bmp = Bitmap().apply { allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL)) }
        Canvas(bmp).drawImageRect(
            src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), Paint(), true,
        )
        val raw = bmp.readPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL), w * 4, 0, 0) ?: return null
        val out = IntArray(w * h) { i ->
            val o = i * 4
            ((raw[o + 3].toInt() and 255) shl 24) or ((raw[o + 2].toInt() and 255) shl 16) or ((raw[o + 1].toInt() and 255) shl 8) or (raw[o].toInt() and 255)
        }
        Pixels(w, h, out)
    }.getOrNull()

    actual fun pdfPages(bytes: ByteArray, maxSide: Int, most: Int): List<ByteArray>? = runCatching {
        org.apache.pdfbox.Loader.loadPDF(bytes).use { pdf ->
            val draw = org.apache.pdfbox.rendering.PDFRenderer(pdf)
            (0 until minOf(pdf.numberOfPages, most)).map { i ->
                val box = pdf.getPage(i).mediaBox
                val dpi = maxSide / (maxOf(box.width, box.height) / 72f)
                val img = draw.renderImageWithDPI(i, dpi, org.apache.pdfbox.rendering.ImageType.RGB)
                val out = java.io.ByteArrayOutputStream()
                javax.imageio.ImageIO.write(img, "jpg", out)
                out.toByteArray()
            }
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    actual fun jpeg(p: Pixels, quality: Int): ByteArray? = runCatching {
        val raw = ByteArray(p.width * p.height * 4)
        for (i in p.argb.indices) {
            val c = p.argb[i]
            val o = i * 4
            raw[o] = c.toByte(); raw[o + 1] = (c shr 8).toByte(); raw[o + 2] = (c shr 16).toByte(); raw[o + 3] = 255.toByte()
        }
        val bmp = Bitmap().apply { installPixels(ImageInfo(p.width, p.height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), raw, p.width * 4) }
        Image.makeFromBitmap(bmp).encodeToData(EncodedImageFormat.JPEG, quality)?.bytes
    }.getOrNull()
}
