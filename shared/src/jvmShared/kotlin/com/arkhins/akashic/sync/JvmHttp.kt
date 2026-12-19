package com.arkhins.akashic.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * [Http] on the JVM (Android and Windows) with the built-in HttpURLConnection. HTTPS only.
 * Android's connection takes PATCH; the desktop JDK's doesn't, so the Windows app uses DesktopHttp.
 */
object JvmHttp : Http {
    override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponse =
        send("POST", url, body, contentType, headers)

    override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse =
        send(method, url, body, contentType, headers)

    override suspend fun bytes(url: String, max: Int): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "GET"
                c.connectTimeout = 8_000
                c.readTimeout = 10_000
                c.useCaches = false
                c.setRequestProperty("Accept", "image/*")
                // A plain browser-like name: the site must not learn which app asked.
                c.setRequestProperty("User-Agent", "Mozilla/5.0")
                if (c.responseCode !in 200..299 || c.url.protocol != "https") null
                else c.inputStream.use { s ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var ok = true
                    while (ok) {
                        val n = s.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > max) ok = false
                    }
                    if (ok) out.toByteArray() else null
                }
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    override suspend fun exchange(url: String, body: ByteArray?, headers: Map<String, String>): BytesReply = fetch("POST", url, body ?: ByteArray(0), headers)

    override suspend fun fetch(method: String, url: String, body: ByteArray?, headers: Map<String, String>): BytesReply = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "HTTPS only" }
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = CONNECT_SECONDS * 1000
                // A part is megabytes: a slow line needs longer than a JSON call.
                c.readTimeout = 120_000
                c.useCaches = false
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/octet-stream")
                }
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) {
                    c.setFixedLengthStreamingMode(body.size)
                    c.outputStream.use { it.write(body) }
                }
                val status = c.responseCode
                val stream = if (status in 200..299) c.inputStream else c.errorStream
                BytesReply(status, stream?.use { it.readBytes() } ?: ByteArray(0))
            } finally {
                c.disconnect()
            }
        } catch (e: java.io.IOException) {
            throw NetworkException(describeFailure(e, url, CONNECT_SECONDS, 120), e)
        }
    }

    private suspend fun send(method: String, url: String, body: String?, contentType: String, headers: Map<String, String>): HttpResponse =
        try {
            open(method, url, body, contentType, headers)
        } catch (e: java.io.IOException) {
            // Said with the real reason: DNS, refused, timed out, TLS. Never just "no connection".
            throw NetworkException(describeFailure(e, url, CONNECT_SECONDS, READ_SECONDS), e)
        }

    private const val CONNECT_SECONDS = 15
    private const val READ_SECONDS = 20

    private suspend fun open(method: String, url: String, body: String?, contentType: String, headers: Map<String, String>): HttpResponse =
        withContext(Dispatchers.IO) {
            require(url.startsWith("https://")) { "HTTPS only" }
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = CONNECT_SECONDS * 1000
                c.readTimeout = READ_SECONDS * 1000
                c.useCaches = false
                c.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "$contentType; charset=utf-8")
                }
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) c.outputStream.use { it.write(body.encodeToByteArray()) }
                val status = c.responseCode
                val stream = if (status in 200..299) c.inputStream else c.errorStream
                // The status line sits under a null name; the rest are kept by lower-case name.
                val heads = buildMap { c.headerFields?.forEach { (k, v) -> if (k != null) put(k.lowercase(), v.joinToString(", ")) } }
                HttpResponse(status, stream?.use { it.readBytes().decodeToString() } ?: "", heads)
            } finally {
                c.disconnect()
            }
        }
}
