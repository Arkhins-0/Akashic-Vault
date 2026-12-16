package com.arkhins.akashic.sync

import java.io.EOFException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Why a request to [url] got no answer, in words: which step failed and how. Only the host is
 * named; the path and query are left out, and scrubbed from any message that repeats them.
 */
fun describeFailure(e: Throwable, url: String, connectSeconds: Int, readSeconds: Int): String {
    val host = runCatching { java.net.URI(url).host }.getOrNull() ?: "the server"
    val chain = generateSequence(e) { it.cause.takeIf { c -> c !== it } }.take(6).toList()
    fun clean(m: String?): String? = m?.replace(url, host)?.replace(url.substringBefore('?'), host)?.trim()?.takeIf { it.isNotBlank() }
    fun has(name: String) = chain.any { it::class.java.name.endsWith(name) }
    val first = chain.firstOrNull { it !is java.util.concurrent.CompletionException && it !is java.util.concurrent.ExecutionException } ?: e
    return when {
        chain.any { it is UnknownHostException } ->
            "Looking up $host failed (DNS): the device is offline, or its network can't resolve the name."
        has("HttpConnectTimeoutException") || chain.any { it is SocketTimeoutException && it.message.orEmpty().contains("connect", ignoreCase = true) } ->
            "$host didn't accept a connection within $connectSeconds seconds (connect timed out)."
        has("HttpTimeoutException") || chain.any { it is SocketTimeoutException } ->
            "$host took the request but didn't answer within $readSeconds seconds (read timed out)."
        chain.any { it is NoRouteToHostException } ->
            "There's no route to $host from this network."
        chain.any { it is ConnectException } ->
            "$host refused the connection" + (clean(chain.first { it is ConnectException }.message)?.let { " ($it)" } ?: "") + "."
        chain.any { it is SSLPeerUnverifiedException || it is SSLHandshakeException } ->
            "The secure connection to $host failed: " + (clean(chain.first { it is SSLException }.message) ?: "the certificate wasn't accepted") +
                ". The device's date may be wrong, or this network intercepts HTTPS."
        chain.any { it is SSLException } ->
            "The secure connection to $host broke: " + (clean(chain.first { it is SSLException }.message) ?: "TLS error") + "."
        chain.any { it is EOFException } ->
            "$host closed the connection before the answer was complete."
        chain.any { it is PortUnreachableException || it is SocketException } ->
            "The connection to $host broke: " + (clean(chain.first { it is SocketException }.message) ?: "socket error") + "."
        chain.any { it is InterruptedIOException } ->
            "The request to $host was interrupted before it finished."
        else -> "The request to $host failed: ${first::class.java.simpleName}" + (clean(first.message)?.let { ": $it" } ?: "") + "."
    }
}
