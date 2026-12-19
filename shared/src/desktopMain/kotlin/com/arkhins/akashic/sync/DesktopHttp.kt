package com.arkhins.akashic.sync

import kotlinx.coroutines.future.await
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.time.Duration

/**
 * [Http] for the Windows app. POST goes through [JvmHttp] as before; [request] uses the JDK's
 * HttpClient, because the desktop HttpURLConnection refuses PATCH (GitHub updates variables with it).
 */
object DesktopHttp : Http {
    private val client: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    override suspend fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponse =
        JvmHttp.post(url, body, contentType, headers)

    override suspend fun bytes(url: String, max: Int): ByteArray? = JvmHttp.bytes(url, max)

    override suspend fun exchange(url: String, body: ByteArray?, headers: Map<String, String>): BytesReply = JvmHttp.exchange(url, body, headers)
    override suspend fun fetch(method: String, url: String, body: ByteArray?, headers: Map<String, String>): BytesReply = JvmHttp.fetch(method, url, body, headers)

    override suspend fun request(method: String, url: String, body: String?, headers: Map<String, String>, contentType: String): HttpResponse {
        require(url.startsWith("https://")) { "HTTPS only" }
        val b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
        b.header("Accept", "application/json")
        if (body != null) b.header("Content-Type", "$contentType; charset=utf-8")
        headers.forEach { (k, v) -> b.setHeader(k, v) }
        val publisher = if (body != null) HttpRequest.BodyPublishers.ofString(body) else HttpRequest.BodyPublishers.noBody()
        b.method(method, publisher)
        val r = try {
            client.sendAsync(b.build(), BodyHandlers.ofString()).await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Said with the real reason: DNS, refused, timed out, TLS. Never just "no connection".
            throw NetworkException(describeFailure(e, url, 15, 20), e)
        }
        val heads = buildMap { r.headers().map().forEach { (k, v) -> put(k.lowercase(), v.joinToString(", ")) } }
        return HttpResponse(r.statusCode(), r.body() ?: "", heads)
    }
}
