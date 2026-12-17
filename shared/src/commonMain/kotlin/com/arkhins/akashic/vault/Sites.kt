package com.arkhins.akashic.vault

/** One site and every login saved for it. amazon.in, amazon.com and the Amazon app are one site. */
class Site(val key: String, val title: String, val logins: List<LoginItem>) {
    /** Where its logins sign in: "amazon.in", "amazon.com", "Android app". */
    val places: List<String> get() = logins.flatMap { Sites.places(it) }.distinct()
}

/**
 * Why a login's password is flagged.
 * [strong]: other sites use it too, named in [others]. One leak would open all of them.
 * Not strong: another account on the same site has it; [others] are those usernames.
 */
class Reuse(val strong: Boolean, val others: List<String>)

/**
 * Groups logins by site, the way a password manager's list does, and decides what counts as a
 * reused password. All on the device.
 */
object Sites {
    /** "co" in amazon.co.uk: the label under a country ending that isn't the site's name. */
    private val secondLevel = setOf("co", "com", "org", "net", "gov", "ac", "edu", "or", "ne", "go")

    /** Hosts that give every customer a subdomain: each subdomain is its own site. */
    private val hosting = setOf(
        "vercel.app", "web.app", "firebaseapp.com", "netlify.app", "github.io", "pages.dev", "herokuapp.com",
        "azurewebsites.net", "appspot.com", "onrender.com", "workers.dev", "blogspot.com", "wordpress.com",
    )

    /** Names that sign in with another site's account. */
    private val family = mapOf(
        "youtube" to "google", "gmail" to "google", "googlemail" to "google",
        "live" to "microsoft", "outlook" to "microsoft", "hotmail" to "microsoft", "office" to "microsoft",
        "microsoftonline" to "microsoft", "xbox" to "microsoft",
        "primevideo" to "amazon", "audible" to "amazon",
        "twitter" to "x", "fb" to "facebook", "messenger" to "facebook",
    )

    private fun related(name: String) = family[name] ?: name

    private fun isApp(url: String) = url.trim().startsWith("android://", ignoreCase = true)

    private fun hostOf(url: String): String {
        val u = url.trim().lowercase()
        if (u.isEmpty()) return ""
        return u.substringAfter("://", u).substringBefore('/').substringBefore('?').substringAfter('@').substringBefore(':').removePrefix("www.")
    }

    /** "amazon" from https://www.amazon.co.uk/ap/signin or from the Amazon app's package. "" with no address. */
    fun brand(url: String): String {
        val host = hostOf(url)
        if (host.isEmpty()) return ""
        val parts = host.split('.').filter { it.isNotEmpty() }
        // localhost, or an IP address: the whole host is the site.
        if (parts.size < 2 || parts.all { p -> p.all(Char::isDigit) }) return host
        // An app's package reads the other way round: com.amazon.mshop.
        if (isApp(url)) return related(parts[1])
        if (parts.size >= 3 && parts.takeLast(2).joinToString(".") in hosting) return parts.takeLast(3).joinToString(".")
        val ending = if (parts.size >= 3 && parts.last().length == 2 && parts[parts.size - 2] in secondLevel) 2 else 1
        return related(parts[parts.size - ending - 1])
    }

    /** The site a login belongs to: from its address, or else its name. */
    fun key(login: LoginItem): String =
        brand(login.url).ifEmpty {
            val name = login.name.trim().lowercase()
            if (name.isEmpty()) "login:${login.id}" else related(name)
        }

    /** Where one login signs in, for showing: its hosts, with "Android app" for an app. */
    fun places(login: LoginItem): List<String> =
        (listOf(login.url) + login.moreUrls).filter { it.isNotBlank() }.map { if (isApp(it)) "Android app" else hostOf(it) }.distinct()

    /** Every site, by name. */
    fun groups(logins: List<LoginItem>): List<Site> =
        logins.groupBy { key(it) }.map { (key, list) -> Site(key, titleOf(key, list), list.sortedBy { it.username.lowercase() }) }
            .sortedBy { it.title.lowercase() }

    private fun titleOf(key: String, logins: List<LoginItem>): String {
        if (logins.size == 1) return logins.first().title
        val names = logins.map { it.name.trim() }.filter { it.isNotEmpty() }
        // Someone typed the name with its own capitals: "GitHub".
        names.firstOrNull { it.equals(key, ignoreCase = true) }?.let { return it }
        if (names.size == logins.size) names.distinct().singleOrNull()?.let { return it }
        return key.replaceFirstChar { it.uppercase() }
    }

    /** The same person on the same site: the usernames match, or one of them wasn't saved. */
    private fun sameAccount(a: LoginItem, b: LoginItem) =
        a.username.isBlank() || b.username.isBlank() || a.username.trim().equals(b.username.trim(), ignoreCase = true)

    /**
     * Which logins share a password that matters, by login id. The same account saved under two
     * of a site's addresses is one account, not a reused password.
     */
    fun reuse(logins: List<LoginItem>): Map<String, Reuse> {
        val siteOf = HashMap<String, Site>()
        groups(logins).forEach { s -> s.logins.forEach { siteOf[it.id] = s } }
        val out = HashMap<String, Reuse>()
        logins.filter { it.password.isNotEmpty() }.groupBy { it.password }.values.filter { it.size > 1 }.forEach { same ->
            same.forEach { l ->
                val mine = siteOf[l.id]?.key
                val elsewhere = same.filter { siteOf[it.id]?.key != mine }.mapNotNull { siteOf[it.id]?.title }.distinct()
                if (elsewhere.isNotEmpty()) out[l.id] = Reuse(true, elsewhere)
                else {
                    val others = same.filter { it.id != l.id && !sameAccount(it, l) }.map { it.username.trim() }.distinct()
                    if (others.isNotEmpty()) out[l.id] = Reuse(false, others)
                }
            }
        }
        return out
    }

    /** The other logins that share [login]'s password, leaving out copies of the same account on its own site. */
    fun sharing(login: LoginItem, logins: List<LoginItem>): List<LoginItem> {
        if (login.password.isEmpty()) return emptyList()
        val mine = key(login)
        return logins.filter { it.id != login.id && it.password == login.password && (key(it) != mine || !sameAccount(it, login)) }
    }

    /** True when a 2FA code's issuer ("Amazon", "GitHub") names this site. */
    fun matches(site: Site, issuer: String): Boolean {
        val name = issuer.trim()
        if (name.isEmpty()) return false
        return related(name.lowercase().filter { it.isLetterOrDigit() }) == site.key || site.logins.any { it.name.trim().equals(name, ignoreCase = true) }
    }

    /** Logins on one site that are the same account saved more than once: same username and password. */
    fun duplicates(site: Site): List<List<LoginItem>> =
        site.logins.groupBy { it.username.trim().lowercase() to it.password }.values.filter { it.size > 1 }

    /** One login out of several copies of an account: the newest, with every address, the 2FA key and the notes kept. */
    fun merged(same: List<LoginItem>): LoginItem {
        val keep = same.maxBy { it.updatedAt }
        val urls = (listOf(keep) + same).flatMap { listOf(it.url) + it.moreUrls }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val main = keep.url.trim().ifEmpty { urls.firstOrNull().orEmpty() }
        return keep.copy(
            url = main,
            moreUrls = urls - main,
            totp = keep.totp.ifBlank { same.firstOrNull { it.totp.isNotBlank() }?.totp.orEmpty() },
            notes = same.map { it.notes.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n\n"),
            iconId = keep.iconId.ifBlank { same.firstOrNull { it.iconId.isNotBlank() }?.iconId.orEmpty() },
            passkey = same.any { it.passkey },
            passkeys = same.flatMap { it.passkeys }.distinctBy { it.credentialId },
        )
    }
}
