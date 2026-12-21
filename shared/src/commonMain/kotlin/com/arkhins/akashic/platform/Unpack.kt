package com.arkhins.akashic.platform

/** Byte work common code has no library for. */
expect object Unpack {
    /** The bytes of a big decimal number, most significant first. Null when [digits] isn't one. */
    fun decimalToBytes(digits: String): ByteArray?

    /** [bytes] unzipped (gzip), or null when they aren't gzip or are damaged. */
    fun gunzip(bytes: ByteArray): ByteArray?

    /** [raw] inflated (a raw deflate stream, as inside a zip file), or null when it's damaged or unreasonably big. */
    fun inflate(raw: ByteArray): ByteArray?
}
