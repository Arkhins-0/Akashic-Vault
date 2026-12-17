package com.arkhins.akashic.platform

/** JPEG 2000, the format of the photo inside an Aadhaar Secure QR: neither Android nor Skia opens it by itself. */
expect object Jp2 {
    /** The picture's pixels, or null when [bytes] aren't a JPEG 2000 picture this can read. */
    fun decode(bytes: ByteArray): Pixels?
}

/** [bytes] opened, or else with 32 or 64 bytes taken off the end (an Aadhaar QR's hashes after the photo). */
fun jp2Lenient(bytes: ByteArray): Pixels? =
    listOf(0, 32, 64).firstNotNullOfOrNull { cut -> if (bytes.size - cut > 64) Jp2.decode(bytes.copyOf(bytes.size - cut)) else null }

/** Where a JPEG 2000 picture starts in [data] (its JP2 box or a bare codestream), or -1. */
fun jp2Start(data: ByteArray, from: Int = 0): Int {
    val box = byteArrayOf(0, 0, 0, 0x0C, 0x6A, 0x50, 0x20, 0x20)
    val code = byteArrayOf(0xFF.toByte(), 0x4F, 0xFF.toByte(), 0x51)
    for (i in from until data.size - 8) {
        if ((0 until 8).all { data[i + it] == box[it] }) return i
        if ((0 until 4).all { data[i + it] == code[it] }) return i
    }
    return -1
}
