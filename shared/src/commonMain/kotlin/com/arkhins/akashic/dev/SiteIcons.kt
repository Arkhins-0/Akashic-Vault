package com.arkhins.akashic.dev

import com.arkhins.akashic.autofill.Autofill
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.sync.Http

/**
 * A login's icon from its own website. Off unless the user turns it on (Settings, Security,
 * Website icons), because asking a site for its icon shows that site the device's address.
 * Only the site itself is asked, never an icon service, and nothing about the login is sent.
 */
object SiteIcons {
    private val LOCAL = setOf("local", "localhost", "localdomain", "lan", "internal", "intranet", "home", "corp", "test", "invalid", "example")

    /** The public host to ask, or null for an app, a bare name, a number, or an address on a local network. */
    fun host(url: String): String? {
        if (url.isBlank() || Autofill.isApp(url)) return null
        val h = Autofill.hostOf(url)
        if ('.' !in h || h.startsWith('.') || h.endsWith('.')) return null
        if (h.any { !(it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-') }) return null
        if (h.all { it in '0'..'9' || it == '.' }) return null
        if (h.substringAfterLast('.') in LOCAL) return null
        return h
    }

    /** Where a site keeps its icon, the sharper one first. */
    fun addresses(host: String): List<String> = listOf(
        "https://$host/apple-touch-icon.png", "https://$host/favicon.ico",
        "https://www.$host/apple-touch-icon.png", "https://www.$host/favicon.ico",
    )

    /** The icon as a square PNG ready for the vault, or null when the site has none worth showing. */
    suspend fun fetch(http: Http, url: String): ByteArray? {
        val host = host(url) ?: return null
        for (a in addresses(host)) {
            val raw = runCatching { http.bytes(a) }.getOrNull() ?: continue
            val picture = runCatching { Images.decode(raw) }.getOrNull() ?: continue
            // A 16 px icon blown up to a tile is a smudge: the letter tile looks better.
            if (picture.width < 32 || picture.height < 32) continue
            return runCatching { Images.toIcon(raw) }.getOrNull() ?: continue
        }
        return null
    }
}
