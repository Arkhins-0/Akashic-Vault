package com.arkhins.akashic.platform

import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.util.zip.GZIPInputStream

actual object Unpack {
    actual fun decimalToBytes(digits: String): ByteArray? {
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
        val b = BigInteger(digits).toByteArray()
        // BigInteger adds a 0 byte in front when the top bit is set; it isn't part of the data.
        return if (b.size > 1 && b[0] == 0.toByte()) b.copyOfRange(1, b.size) else b
    }

    actual fun gunzip(bytes: ByteArray): ByteArray? = runCatching {
        // A document's QR is a few kilobytes; anything that unpacks far bigger isn't one.
        GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > 1_000_000) return null
            }
            out.toByteArray()
        }
    }.getOrNull()

    actual fun inflate(raw: ByteArray): ByteArray? = runCatching {
        val inflater = java.util.zip.Inflater(true)
        try {
            // A raw stream wants one spare byte after its end.
            inflater.setInput(raw + byteArrayOf(0))
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) return@runCatching null
                out.write(buf, 0, n)
                if (out.size() > 200_000_000) return@runCatching null
            }
            out.toByteArray()
        } finally { inflater.end() }
    }.getOrNull()
}
