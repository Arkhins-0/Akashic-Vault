package com.arkhins.akashic.sync

/**
 * A request that got no answer, with the real reason in [message]: the name didn't resolve, the
 * connection was refused or timed out, the secure connection failed. Http implementations throw it.
 * The message names the host only, never the address with its path or query (an API key or a bot
 * token can sit there).
 */
class NetworkException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * What to say when a request to [service] threw [e]: the real reason, never just "no connection".
 * Work that was stopped (the page it ran for was left, the vault locked) isn't a failure: that goes on
 * up as it is, so nothing is told about a request nobody is waiting for any more.
 */
fun requestFailed(service: String, e: Throwable): String {
    if (e is kotlinx.coroutines.CancellationException) throw e
    return if (e is NetworkException) "Couldn't reach $service. ${e.message}"
    else "The request to $service failed: ${e.message?.takeIf { it.isNotBlank() } ?: e::class.simpleName ?: "unknown error"}."
}

/** The usual name of an HTTP status. */
fun statusName(status: Int): String = when (status) {
    400 -> "bad request"
    401 -> "not signed in"
    402 -> "payment required"
    403 -> "forbidden"
    404 -> "not found"
    405 -> "method not allowed"
    408 -> "request timed out"
    409 -> "conflict"
    410 -> "gone"
    412 -> "precondition failed"
    413 -> "too large"
    422 -> "not accepted"
    423 -> "locked"
    429 -> "too many requests"
    500 -> "server error"
    502 -> "bad gateway"
    503 -> "service unavailable"
    504 -> "gateway timeout"
    507 -> "too much at once"
    else -> if (status >= 500) "server error" else "error"
}

/**
 * An HTTP error said in full: what it means for the user ([plain], when known), then what the
 * server answered, with its code and its own words ([said]).
 * "The token expired or was revoked. Vercel answered 401 (not signed in): Invalid token."
 */
fun httpFail(service: String, status: Int, said: String?, plain: String? = null): String {
    val words = said?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() && it.length < 400 }
    val reply = "$service answered $status (${statusName(status)})" + (words?.let { ": $it" } ?: "") + "."
    return if (plain.isNullOrBlank()) reply else "${plain.trim().trimEnd('.')}. $reply"
}
