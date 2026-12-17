package com.arkhins.akashic.platform

import androidx.compose.ui.graphics.ImageBitmap

/** Icon pictures: made small once when uploaded, drawn from the vault after that. */
expect object Images {
    /**
     * A picked picture as a [size] px square PNG, drawn whole: a wide or tall picture (a PNG, JPEG,
     * WebP, GIF, BMP or SVG) is fitted inside the square, never cut, with the rest see-through.
     * Null if it isn't a picture.
     */
    fun toIcon(bytes: ByteArray, size: Int = ICON_PX): ByteArray?

    fun decode(bytes: ByteArray): ImageBitmap?

    /**
     * A photo's pixels, turned upright the way the camera was held, shrunk so its longer side is at
     * most [maxSide]. Null if it isn't a picture.
     */
    fun pixels(bytes: ByteArray, maxSide: Int): Pixels?

    /** [p] as a JPEG at [quality] (0 to 100). */
    fun jpeg(p: Pixels, quality: Int): ByteArray?

    /**
     * A PDF's pages drawn as JPEGs on white, each with its longer side [maxSide] px, at most [most]
     * pages. Null if it isn't a PDF this device can draw.
     */
    fun pdfPages(bytes: ByteArray, maxSide: Int, most: Int = 12): List<ByteArray>?
}

/** True when [bytes] is a PDF file. */
fun looksLikePdf(bytes: ByteArray): Boolean =
    bytes.size > 5 && bytes.decodeToString(0, minOf(bytes.size, 1024)).contains("%PDF-")

/** About how many pages a PDF has, read from its page objects; 0 when they're packed out of sight. */
fun pdfPageCount(bytes: ByteArray): Int {
    val text = bytes.decodeToString().let { if (it.length > 4_000_000) it.take(4_000_000) else it }
    return Regex("""/Type\s*/Page(?![a-zA-Z])""").findAll(text).count()
}

/** A picture's pixels row by row, each 0xAARRGGBB. */
class Pixels(val width: Int, val height: Int, val argb: IntArray) {
    init { require(argb.size == width * height) }
}

const val ICON_PX = 128

/** True when [bytes] is an SVG drawing: text that opens an svg element, not a bitmap. */
fun looksLikeSvg(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val head = bytes.decodeToString(0, minOf(bytes.size, 4096)).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    return head.startsWith("<") && head.contains("<svg", ignoreCase = true)
}
