package com.arkhins.akashic.autofill

import com.arkhins.akashic.vault.LoginItem

/**
 * One box of a screen, as Android describes it to an autofill service. Plain values, so the
 * reading of them can be tested off a phone.
 */
class SeenField(
    /** The app's own hints: "username", "password", "emailAddress". */
    val hints: List<String> = emptyList(),
    /** Of a web page's input: its type, its autocomplete and its name or id. */
    val htmlType: String = "",
    val htmlAutocomplete: String = "",
    val htmlName: String = "",
    /** The view's id name and the grey text shown while it is empty. */
    val idName: String = "",
    val hint: String = "",
    /** Android's input type bits (android.text.InputType). */
    val inputType: Int = 0,
    /** What the browser itself takes the box for (Chrome: "USERNAME", "PASSWORD", "UNKNOWN_TYPE"). */
    val browserGuess: String = "",
)

enum class FieldRole { USERNAME, PASSWORD }

/** What saving a sign-in does to the vault: a new login, or one already there with something changed. */
class SaveStep(val login: LoginItem, val isNew: Boolean)

/** The thinking of autofill that needs no phone: which box is which, which logins belong to a place, what a save changes. */
object Autofill {

    // ---- which box is which ----

    private val userWords = listOf("user", "email", "e-mail", "login", "phone", "mobile", "identifier", "account")
    private val passWords = listOf("password", "passwd", "pwd", "passcode")
    /** Boxes that look like a name or a secret but are something else. */
    private val otherWords = listOf("search", "otp", "captcha", "one-time", "onetime", "verification", "coupon", "promo", "cvv", "cvc", "card")

    private fun has(text: String, words: List<String>) = words.any { text.contains(it, true) }

    /**
     * What a box is for, or null when it is neither a username nor a password.
     * What the app or the page says about itself counts first, then how the box is typed into,
     * then its name.
     */
    fun role(f: SeenField): FieldRole? {
        val hints = realHints(f)
        if (hints.isNotEmpty()) {
            return when {
                hints.any { "password" in it } -> FieldRole.PASSWORD
                hints.any { it == "username" || it == "newusername" || "email" in it || it == "phone" || it == "phonenumber" } -> FieldRole.USERNAME
                // The app named it as something else: a card number, a one-time code, a postal code.
                else -> null
            }
        }
        val auto = f.htmlAutocomplete.lowercase()
        val type = f.htmlType.lowercase()
        val names = listOf(f.htmlName, f.idName, f.hint).joinToString(" ")
        if (auto.isNotEmpty() && auto != "on" && auto != "off") {
            return when {
                "password" in auto -> FieldRole.PASSWORD
                auto == "username" || auto == "email" || auto == "tel" || auto.startsWith("tel-") -> FieldRole.USERNAME
                else -> null
            }
        }
        // The browser's own reading of the page, which still knows a sign-in under autocomplete="off".
        val browser = f.browserGuess.uppercase()
        when {
            "PASSWORD" in browser -> return FieldRole.PASSWORD
            "USERNAME" in browser || browser == "EMAIL_ADDRESS" -> return FieldRole.USERNAME
        }
        if (type == "password") return FieldRole.PASSWORD
        if (has(names, otherWords)) return null
        if (type == "email" || type == "tel") return FieldRole.USERNAME

        val kind = f.inputType and 0xF
        val variation = f.inputType and 0xFF0
        if (kind == 1) when (variation) {
            // A password, or a web page's password.
            0x80, 0xE0 -> return FieldRole.PASSWORD
            // Shown as typed: apps also use this for boxes that aren't passwords, so its name has to say so.
            0x90 -> if (has(names, passWords)) return FieldRole.PASSWORD
            // An email address, or a web page's.
            0x20, 0xD0 -> return FieldRole.USERNAME
        }
        // A number pad that hides what is typed: a password only when it is named one (else a PIN or a code).
        if (kind == 2 && variation == 0x10) return if (has(names, passWords)) FieldRole.PASSWORD else null
        if (type.isNotEmpty() && type != "text") return null
        if (has(names, passWords)) return FieldRole.PASSWORD
        if (has(names, userWords)) return FieldRole.USERNAME
        return null
    }

    /**
     * A plain box that says nothing about itself, which may still be the username when it sits
     * right before a password. Never one that is named as something else.
     */
    fun mayBeUsername(f: SeenField): Boolean {
        if (realHints(f).isNotEmpty() || role(f) != null) return false
        val auto = f.htmlAutocomplete.lowercase()
        if (auto.isNotEmpty() && auto != "on" && auto != "off") return false
        val type = f.htmlType.lowercase()
        if (type.isNotEmpty() && type != "text") return false
        if (has(listOf(f.htmlName, f.idName, f.hint).joinToString(" "), otherWords)) return false
        val kind = f.inputType and 0xF
        return kind == 0 || kind == 1
    }

    /**
     * The hints that say what a box is. A web page's autocomplete="off" (or "on") arrives as a hint
     * too, but only asks the browser not to remember: it says nothing about the box.
     */
    private fun realHints(f: SeenField): List<String> =
        f.hints.map { it.trim().lowercase() }.filter { it.isNotEmpty() && it != "off" && it != "on" }

    // ---- whose site is it ----

    /** The host of an address: "github.com" from "https://www.github.com/login"; an app's package from "android://…@com.github.android/". */
    fun hostOf(url: String): String {
        val u = url.trim().lowercase()
        if (u.isEmpty()) return ""
        return u.substringAfter("://", u).substringBefore('/').substringBefore('?').substringAfter('@').substringBefore(':').removePrefix("www.")
    }

    fun isApp(url: String): Boolean = url.trim().startsWith("android://", true)

    /** Second-level names a country's addresses are registered under: example.co.in, example.com.au. */
    private val under = setOf("co", "com", "net", "org", "gov", "ac", "edu", "nic", "res", "or", "ne", "go", "mil", "gen", "ind", "firm")

    /** Hosts where each name before the ending is someone else's site: a login for one must never be offered on another. */
    private val shared = listOf(
        "github.io", "gitlab.io", "vercel.app", "netlify.app", "web.app", "firebaseapp.com", "pages.dev", "workers.dev", "herokuapp.com",
        "blogspot.com", "appspot.com", "azurewebsites.net", "cloudfront.net", "amazonaws.com", "onrender.com", "fly.dev", "railway.app",
        "glitch.me", "repl.co", "replit.app", "wixsite.com", "wordpress.com", "weebly.com", "myshopify.com", "webflow.io", "framer.app",
        "surge.sh", "ngrok.io", "ngrok-free.app", "trycloudflare.com", "duckdns.org", "000webhostapp.com", "godaddysites.com", "square.site",
    )

    /**
     * The site a host belongs to: "accounts.google.com" and "mail.google.com" are both "google.com",
     * "shop.zz.co.in" is "zz.co.in". A host on a shared ending ("me.github.io"), a bare number
     * address or a single name stays whole.
     */
    fun site(host: String): String {
        val h = host.trim().lowercase().removePrefix("www.").trimEnd('.')
        val parts = h.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2 || parts.all { p -> p.all(Char::isDigit) } || ':' in h) return h
        if (shared.any { h == it || h.endsWith(".$it") }) return h
        val keep = if (parts.last().length == 2 && parts[parts.size - 2] in under) 3 else 2
        return parts.takeLast(keep).joinToString(".")
    }

    fun sameSite(a: String, b: String): Boolean = a.isNotBlank() && b.isNotBlank() && site(a) == site(b)

    /** Browsers: a box in one with no page behind it (its address bar, its own sign-in) is never a site's. */
    private val browsers = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.chromium.chrome", "com.brave.browser",
        "com.microsoft.emmx", "com.opera.browser", "com.opera.mini.native", "com.vivaldi.browser", "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android", "com.kiwibrowser.browser", "com.mi.globalbrowser", "com.android.browser",
        "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus", "com.UCMobile.intl",
    )

    fun isBrowser(pkg: String): Boolean = pkg in browsers

    /** Logins saved for exactly [web], the one changed last first. */
    private fun exactly(logins: List<LoginItem>, web: String): List<LoginItem> =
        logins.filter { l -> webHosts(l).any { it == web } }.sortedByDescending { it.updatedAt }

    private fun webHosts(l: LoginItem): List<String> = (listOf(l.url) + l.moreUrls).filter { !isApp(it) }.map(::hostOf).filter { it.isNotEmpty() }
    private fun appHosts(l: LoginItem): List<String> = (listOf(l.url) + l.moreUrls).filter(::isApp).map(::hostOf).filter { it.isNotEmpty() }

    /**
     * The logins saved for where the user is: a page's site ([webDomain]), or with no page an app
     * by its package. A page with logins saved for its exact address (staff.zz.in) gets only those:
     * a sub-domain is often another service with its own account. With none, the site's: the
     * main address's (zz.in) first, then other sub-domains', each the one changed last first.
     */
    fun matches(logins: List<LoginItem>, webDomain: String, pkg: String): List<LoginItem> {
        val web = hostOf(webDomain)
        if (web.isNotEmpty()) {
            val exact = exactly(logins, web)
            if (exact.isNotEmpty()) return exact
            val main = site(web)
            return logins.filter { l -> webHosts(l).any { sameSite(it, web) } }
                .sortedWith(compareBy<LoginItem> { l -> webHosts(l).none { it == main } }.thenByDescending { it.updatedAt })
        }
        if (pkg.isBlank() || isBrowser(pkg)) return emptyList()
        return logins.filter { l -> appHosts(l).any { it == pkg.lowercase() } }.sortedByDescending { it.updatedAt }
    }

    /** The site an app's package name points at: "com.instagram.android" → "instagram.com", "in.amazon.mShop.android.shopping" → "amazon.in". */
    fun siteOfPackage(pkg: String): String? {
        val parts = pkg.lowercase().split('.').filter { it.isNotEmpty() }
        if (parts.size < 2 || parts[0] !in endings) return null
        return "${parts[1]}.${parts[0]}"
    }

    private val endings = setOf("com", "org", "net", "in", "io", "co", "app", "dev", "me", "tv", "us", "uk", "de", "fr", "jp", "ru", "br", "au", "ca", "eu", "info", "ai", "gg", "xyz")

    /**
     * Logins that may be an app's, going by its package name. Offered in Akashic's own list only,
     * never filled at a tap: a package name is only what an app says about itself.
     */
    fun guesses(logins: List<LoginItem>, pkg: String): List<LoginItem> {
        if (isBrowser(pkg)) return emptyList()
        val site = siteOfPackage(pkg) ?: return emptyList()
        val name = site.substringBefore('.')
        return logins.filter { l -> pkg.lowercase() !in appHosts(l) && (webHosts(l).any { site(it) == site || site(it).substringBefore('.') == name }) }
            .sortedByDescending { it.updatedAt }
    }

    /** A login chosen by hand for an app, with the app added to where it signs in, so next time it is offered at once. Null when nothing changes. */
    fun linked(login: LoginItem, webDomain: String, pkg: String): LoginItem? {
        if (webDomain.isNotBlank() || pkg.isBlank() || isBrowser(pkg) || pkg.lowercase() in appHosts(login)) return null
        return login.copy(moreUrls = login.moreUrls + "android://$pkg")
    }

    // ---- saving ----

    /**
     * What saving [username] and [password] for a place does: a new login, the password of the
     * login with that username changed, or nothing when it is already saved (null).
     * A password with no username never overwrites a login that has one: it can't be known whose it is.
     */
    fun toSave(logins: List<LoginItem>, webDomain: String, pkg: String, appName: String, username: String, password: String): SaveStep? {
        if (password.isEmpty()) return null
        val user = username.trim()
        val web = hostOf(webDomain)
        // Already saved anywhere on the site, just like this (a sibling's login filled here): nothing to ask.
        if (web.isNotEmpty()) {
            val site = logins.filter { l -> webHosts(l).any { sameSite(it, web) } }
            if (site.any { it.password == password && (user.isEmpty() || it.username.trim().equals(user, true)) }) return null
        }
        // Only a login saved for this exact address is changed: another sub-domain's (or the main
        // address's) may be another account with the same email, so a new one is saved for this page.
        val mine = if (web.isNotEmpty()) exactly(logins, web) else matches(logins, webDomain, pkg)
        if (user.isNotEmpty()) {
            mine.firstOrNull { it.username.trim().equals(user, true) }?.let { same ->
                return if (same.password == password) null else SaveStep(same.copy(password = password), false)
            }
            // Saved before without its username, and now it is known.
            mine.firstOrNull { it.username.isBlank() && it.password == password }?.let { return SaveStep(it.copy(username = user), false) }
        } else {
            if (mine.any { it.password == password }) return null
            mine.singleOrNull { it.username.isBlank() }?.let { return SaveStep(it.copy(password = password), false) }
        }
        return SaveStep(
            LoginItem(name = if (web.isNotEmpty()) "" else appName.trim(), url = if (web.isNotEmpty()) "https://$web" else "android://$pkg", username = user, password = password),
            true,
        )
    }

    /** What a direct save says: saved or updated, then where, the username and the password as dots. */
    fun savedNote(step: SaveStep, where: String): String {
        val place = where.ifBlank { hostOf(step.login.url) }
        val line = listOf(place, step.login.username.trim(), "\u2022".repeat(8)).filter { it.isNotBlank() }.joinToString(" \u00b7 ")
        return (if (step.isNew) "Saved to Akashic" else "Password updated in Akashic") + "\n" + line
    }
}

/** A sign-in Android handed over to save, waiting for Akashic's sheet: where it was typed, and what. */
class SaveDraft(val webDomain: String, val pkg: String, val appName: String, val username: String, val password: String)

/** One screen autofill was asked about: when, where, what came of it, the boxes found ("u", "p", "g" guessed) and the logins matched. */
class FillNote(val at: Long, val where: String, val what: String, val boxes: String, val count: Int)

/**
 * The last screens autofill was asked about, kept in a small file beside the settings so the
 * Autofill page can show why a site got nothing. Never a username or a password.
 */
object FillNotes {
    const val OFFERED = "offered"
    const val NOTHING_SAVED = "none"
    const val LOCKED = "locked"
    const val NO_BOXES = "noboxes"
    const val NO_SITE = "nosite"
    private const val FILE = "autofill_notes.txt"
    private const val KEEP = 20

    fun read(files: com.arkhins.akashic.platform.FileStore): List<FillNote> =
        files.read(FILE).orEmpty().lines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 5) null else FillNote(p[0].toLongOrNull() ?: 0, p[1], p[2], p[3], p[4].toIntOrNull() ?: 0)
        }

    fun add(files: com.arkhins.akashic.platform.FileStore, at: Long, where: String, what: String, boxes: String, count: Int) {
        val clean = where.replace('\t', ' ').replace('\n', ' ').take(120)
        val last = read(files).firstOrNull()
        // The same screen asks again as each box is tapped: one line for it.
        val rest = read(files).let { if (last != null && last.where == clean && last.what == what && at - last.at < 60_000) it.drop(1) else it }
        val lines = listOf(FillNote(at, clean, what, boxes, count)) + rest
        files.write(FILE, lines.take(KEEP).joinToString("\n") { "${it.at}\t${it.where}\t${it.what}\t${it.boxes}\t${it.count}" })
    }

    fun clear(files: com.arkhins.akashic.platform.FileStore) = files.delete(FILE)

    /** What a note means, in a few words. */
    fun meaning(n: FillNote): String {
        val boxes = when {
            'u' in n.boxes && 'p' in n.boxes -> "Name and password boxes"
            'p' in n.boxes -> "Password box"
            'g' in n.boxes -> "One unnamed box, taken for the name"
            'u' in n.boxes -> "Name box"
            else -> ""
        }
        val result = when (n.what) {
            OFFERED -> if (n.count == 1) "1 login offered" else "${n.count} logins offered"
            NOTHING_SAVED -> "Nothing saved for this site"
            LOCKED -> "Locked, and Fill while locked is off"
            NO_BOXES -> "No name or password box found"
            NO_SITE -> "The browser didn't say which site"
            else -> n.what
        }
        return listOf(boxes, result).filter { it.isNotBlank() }.joinToString(" · ")
    }
}
