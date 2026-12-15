package com.arkhins.akashic.platform

import androidx.compose.ui.graphics.ImageBitmap

/** Icon pictures: made small once when uploaded, drawn from the vault after that. */
expect object Images {
    /**
     * A picked picture as a [size] px square PNG: a PNG, JPEG, WebP, GIF or BMP is cropped to its
     * middle square; an SVG is drawn whole, fitted inside the square with the rest see-through.
     * Null if it isn't a picture.
     */
    fun toIcon(bytes: ByteArray, size: Int = ICON_PX): ByteArray?

    fun decode(bytes: ByteArray): ImageBitmap?
}

const val ICON_PX = 128

/** True when [bytes] is an SVG drawing: text that opens an svg element, not a bitmap. */
fun looksLikeSvg(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val head = bytes.decodeToString(0, minOf(bytes.size, 4096)).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    return head.startsWith("<") && head.contains("<svg", ignoreCase = true)
}
