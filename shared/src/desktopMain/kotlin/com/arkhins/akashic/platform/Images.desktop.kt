package com.arkhins.akashic.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Data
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
        val side = minOf(src.width, src.height).toFloat()
        val left = (src.width - side) / 2f
        val top = (src.height - side) / 2f
        val surface = Surface.makeRasterN32Premul(size, size)
        surface.canvas.drawImageRect(
            src, Rect.makeXYWH(left, top, side, side), Rect.makeWH(size.toFloat(), size.toFloat()),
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
}
