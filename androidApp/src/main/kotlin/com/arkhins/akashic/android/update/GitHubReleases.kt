package com.arkhins.akashic.android.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/**
 * Akashic's builds on GitHub Releases. Release builds take the latest release (tag v0.0.0.0);
 * beta builds take the newest pre-release tagged beta-0.0.0.0. Each release carries
 * akashic-release.apk or akashic-beta.apk, and optionally SHA256SUMS and VERSION_CODE.
 */
object GitHubReleases {
    const val REPO = "Arkhins-0/Akashic-Vault"
    private val json = Json { ignoreUnknownKeys = true }

    class Release(
        val version: String,
        val htmlUrl: String,
        val notes: String,
        val apkUrl: String?,
        val apkName: String?,
        val sumsUrl: String?,
        val versionCodeUrl: String?,
    )

    private fun get(url: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Akashic-Android")
        return try {
            val code = try { c.responseCode } catch (e: java.io.IOException) {
                throw com.arkhins.akashic.sync.NetworkException(com.arkhins.akashic.sync.describeFailure(e, url, 20, 30), e)
            }
            code to (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally { c.disconnect() }
    }

    fun getText(url: String): String? = runCatching { get(url).takeIf { it.first in 200..299 }?.second }.getOrNull()

    /** The newest build for this channel; null when there isn't one. Throws when GitHub can't be reached. */
    fun latest(beta: Boolean): Release? {
        if (!beta) {
            val (code, body) = get("https://api.github.com/repos/$REPO/releases/latest")
            if (code == 404) return null
            check(code in 200..299) { failure(code, body) }
            return parse(json.parseToJsonElement(body).jsonObject)
        }
        val (code, body) = get("https://api.github.com/repos/$REPO/releases?per_page=30")
        check(code in 200..299) { failure(code, body) }
        return (json.parseToJsonElement(body) as JsonArray).map { it.jsonObject }
            .filter { it.bool("prerelease") && !it.bool("draft") && it.str("tag_name").startsWith("beta-") }
            .mapNotNull(::parse)
            .reduceOrNull { a, b -> if (isNewerVersion(b.version, a.version)) b else a }
    }

    /** What GitHub answered, in full: "GitHub answered 403 (forbidden): API rate limit exceeded for …". */
    private fun failure(code: Int, body: String): String {
        val said = runCatching { json.parseToJsonElement(body).jsonObject.str("message") }.getOrNull()
        val plain = if (code == 403 && said.orEmpty().contains("rate limit", ignoreCase = true)) "GitHub's hourly limit for this network is used up" else null
        return com.arkhins.akashic.sync.httpFail("GitHub", code, said, plain)
    }

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.content.orEmpty()
    private fun JsonObject.bool(k: String) = this[k]?.jsonPrimitive?.booleanOrNull == true

    private fun parse(o: JsonObject): Release? {
        val tag = o.str("tag_name").ifEmpty { return null }
        val version = if (tag.startsWith("beta-")) tag.removePrefix("beta-") + "-beta" else tag.removePrefix("v")
        val assets = o["assets"]?.jsonArray.orEmpty().map { it.jsonObject }
        fun url(a: JsonObject) = a.str("browser_download_url")
        val apk = assets.firstOrNull { val n = it.str("name"); n.endsWith(".apk") && "debug" !in n && "alpha" !in n }
        return Release(
            version = version,
            htmlUrl = o.str("html_url"),
            notes = o.str("body"),
            apkUrl = apk?.let(::url),
            apkName = apk?.str("name"),
            sumsUrl = assets.firstOrNull { it.str("name") in setOf("SHA256SUMS", "SHA256SUMS.txt") }?.let(::url),
            versionCodeUrl = assets.firstOrNull { it.str("name") in setOf("VERSION_CODE", "VERSION_CODE.txt") }?.let(::url),
        )
    }

    private fun numbers(v: String) = v.removePrefix("v").substringBefore('-').substringBefore('+').split('.').map { it.toIntOrNull() ?: 0 }

    /** True when [remote] is a later version than [local]: 0.0.1.0 after 0.0.0.9; a release after its own beta. */
    fun isNewerVersion(remote: String, local: String): Boolean {
        val r = numbers(remote); val l = numbers(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return '-' in local && '-' !in remote
    }

    /** The sha256 for [name] in a sha256sum file. */
    fun sumFor(sums: String, name: String): String? =
        sums.lineSequence().map { it.trim().split(Regex("\\s+\\*?")) }
            .firstOrNull { it.size >= 2 && it[1] == name }?.get(0)?.lowercase()
}
