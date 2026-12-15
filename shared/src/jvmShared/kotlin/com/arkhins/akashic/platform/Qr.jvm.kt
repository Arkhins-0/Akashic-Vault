package com.arkhins.akashic.platform

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** [text] as a QR code: its squares row by row, true for a dark one. Null when the text doesn't fit a code. */
fun qrGridOf(text: String): List<BooleanArray>? = runCatching {
    val m = Encoder.encode(text, ErrorCorrectionLevel.M).matrix
    List(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y).toInt() == 1 } }
}.getOrNull()
