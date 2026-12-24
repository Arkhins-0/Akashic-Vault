package com.arkhins.akashic.vault

import kotlinx.serialization.Serializable

/**
 * A passkey Akashic keeps: a P-256 key a site [rpId] signs in with. Ids are base64url as WebAuthn
 * writes them; [privateKey] is the key in PKCS#8, base64, sealed with the rest of the vault.
 */
@Serializable
data class Passkey(
    val credentialId: String,
    val rpId: String,
    val userId: String,
    val userName: String = "",
    val displayName: String = "",
    val privateKey: String,
    val createdAt: Long = 0,
)

/** A password a login had until [changedAt]. */
@Serializable
data class OldPassword(val value: String, val changedAt: Long)

/** A saved sign-in. [totp] is an optional 2FA key (base32 or an otpauth:// link) shown live on the login. */
@Serializable
data class LoginItem(
    val id: String = "",
    val name: String,
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val notes: String = "",
    val totp: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** An uploaded picture shown instead of the letter tile: an [IconItem] id, "" for none. */
    val iconId: String = "",
    /** Other addresses the same account signs in at: amazon.com beside amazon.in, or the site's app. */
    val moreUrls: List<String> = emptyList(),
    /** The account also has a passkey. Set by hand for one kept elsewhere, and set for those in [passkeys]. */
    val passkey: Boolean = false,
    /** Passkeys Akashic made and keeps for this account (Android 14 and later signs in with them). */
    val passkeys: List<Passkey> = emptyList(),
    /** The passwords this login had before, newest first: each is kept when it's replaced. */
    val history: List<OldPassword> = emptyList(),
) {
    /** "github.com" from "https://www.github.com/login". For an app (android://…@com.github.android/), its package. */
    fun host(): String {
        val u = url.trim().lowercase()
        if (u.isEmpty()) return ""
        val noScheme = u.substringAfter("://", u)
        return noScheme.substringBefore('/').substringBefore('?').substringAfter('@').substringBefore(':').removePrefix("www.")
    }

    fun sameLoginAs(other: LoginItem) =
        host() == other.host() && username == other.username && password == other.password

    /** What the list shows: the name, or the site, or the username. */
    val title: String get() = name.ifBlank { host().ifBlank { username.ifBlank { "Login" } } }

    companion object {
        /** How many earlier passwords a login keeps. */
        const val HISTORY = 10
    }
}

/**
 * One KEY=VALUE. [comment] holds the comment lines directly above it.
 * [secret] false = a plain value shown as is (a GitHub variable, a Vercel setting, Firebase config).
 * [targets] = Vercel environments the value applies to (production, preview, development).
 */
@Serializable
data class EnvEntry(
    val key: String,
    val value: String,
    val comment: String = "",
    val secret: Boolean = true,
    val targets: List<String> = emptyList(),
    /** Removed on the service and kept here only as a record; sync leaves it alone. */
    val gone: Boolean = false,
    /** A .env value said to be only for this computer (PORT, a local address): nothing asks to put it on the hosting. */
    val local: Boolean = false,
    /**
     * Shown without dots: a plain setting such as a region or a branch. A GitHub variable or a
     * Vercel "plain" value is marked by the service; a .env value by the user. Never guessed from the name.
     */
    val plain: Boolean = false,
    /**
     * Where alone a .env value goes, said by hand: [GITHUB] for one that is for GitHub Actions
     * and never for the hosting (a signing password a release job reads), [HOSTING] for one that is
     * for the hosting and has no home in GitHub Actions. "" when nothing was said.
     */
    val only: String = "",
) {
    companion object {
        const val GITHUB = "github"
        const val HOSTING = "hosting"
    }
}

/**
 * A set of keys for one service: a .env file, a repo's GitHub Actions secrets and variables,
 * a Vercel project's env vars, a Firebase app's config, a Windows app's secrets, or another service.
 * Older vaults only have .env files; their items read as kind "env" with no project.
 */
@Serializable
data class EnvFile(
    val id: String = "",
    /** The name: the .env project, the GitHub repo (owner/name), the Vercel project, the Firebase project ID or the app. */
    val project: String,
    /** The scope: the .env environment, the GitHub environment ("repository" for repo-wide), the Firebase app. */
    val environment: String,
    val entries: List<EnvEntry>,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** env, github, vercel, firebase, windows or other. */
    val kind: String = "env",
    /** For kind other: the service's name, like Netlify. */
    val service: String = "",
    /** The project this set belongs to, "" for none. */
    val projectId: String = "",
    /** The project repo (owner/name) it sits under; "" = the project as a whole. */
    val repo: String = "",
    /** The app of its project it belongs to ([ProjectApp.id]); "" places it by its repo. */
    val app: String = "",
    /** An uploaded picture shown instead of the letter tile: an [IconItem] id, "" for none. */
    val iconId: String = "",
    /** What the service held at the last sync, the base for telling who changed what. Null until the first sync. */
    val synced: RemoteCopy? = null,
    /** What the service held when last checked, kept so it can be shown offline. */
    val seen: RemoteCopy? = null,
    /** A picture per app in the set (a Firebase set's Android apps): package name to [IconItem] id. */
    val appIcons: Map<String, String> = emptyMap(),
    /**
     * The file it was read from, kept whole when it holds more than the entries do: a Firebase
     * set's google-services.json (every app, OAuth clients, services). "" for none.
     */
    val source: String = "",
    /** The service's own ID for what this set syncs with (a Vercel project ID); "" = found by name, project or repo. */
    val remoteId: String = "",
    /** A name typed for this part, shown in place of its kind ("Android app"): a Firebase app's own name. "" for none. */
    val label: String = "",
    /**
     * When each value last changed here, by name. Kept by the vault as the set is saved; a name
     * removed here keeps its time while the service may still hold it. Nothing for values from
     * before this was kept.
     */
    val changedAt: Map<String, Long> = emptyMap(),
    /**
     * For a .env set, the type of file it is on a computer: "" for a .env, "properties" for an
     * Android local.properties, "xcconfig" for Xcode, "json". Older versions read it as a .env.
     */
    val format: String = "",
    /** The file's own name (gradle.properties, keystore.properties): the one it was read from or typed for it, used when it is saved to a device. "" for the usual name of its type. */
    val fileName: String = "",
    /**
     * Names this place doesn't need, said by hand on the value map: a signing password that is
     * for GitHub Actions and never for the hosting. Such a name is not missing here.
     */
    val notNeeded: List<String> = emptyList(),
)

/**
 * A project: the top of the tree. It can span several GitHub repos, and its .env files,
 * GitHub Actions secrets, Vercel and Firebase configs, API keys and keystores link to it.
 */
@Serializable
data class ProjectItem(
    val id: String = "",
    val name: String,
    /** The first repo, owner/name, kept so older app versions and vaults still read it. Use [allRepos]. */
    val repo: String = "",
    /** Every GitHub repo of the project, owner/name each. Older vaults have only [repo]. */
    val repos: List<String> = emptyList(),
    val notes: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** An uploaded picture shown instead of the letter tile: an [IconItem] id, "" for none. */
    val iconId: String = "",
    /** The Vercel projects connected to it, by name. Connected only when the user says so. */
    val vercel: List<String> = emptyList(),
    /**
     * Its apps (subfolders), each with its repo, hosting and .env files. Empty in older vaults:
     * then every repo is an app of its own (see [appList]).
     */
    val apps: List<ProjectApp> = emptyList(),
    /**
     * What each app is built for, by app id: "android", "ios", "web", "windows", "linux", "flutter".
     * Kept here, not on the app, so an app a repo makes by itself can have them too.
     */
    val platforms: Map<String, List<String>> = emptyMap(),
    /**
     * Zips of each app's source code, by app id, newest first, at most [SourceZip.KEEP]. Only the key and
     * facts are here: the bytes live in the cloud alone, never on a device or in a backup.
     */
    val sources: Map<String, List<SourceZip>> = emptyMap(),
)

/** A zip of an app's source code kept in the cloud: [file] names it there, [key] opens it (base64, AES-256). */
@Serializable
data class SourceZip(
    val file: String,
    val name: String,
    val size: Long,
    val parts: Int,
    val key: String,
    val at: Long,
    val device: String = "",
    /** Where its parts are: "" the Akashic cloud, "drive" the user's Google Drive, "s3" their own bucket. */
    val store: String = "",
) {
    companion object {
        /** Versions kept for each app; a new one pushes the oldest out of the cloud. */
        const val KEEP = 3
    }
}

/** [zip] as the newest of [appId]'s zips, and the files that fell out (to drop from the cloud). */
fun ProjectItem.withSource(appId: String, zip: SourceZip): Pair<ProjectItem, List<SourceZip>> {
    val all = listOf(zip) + sources[appId].orEmpty().filter { it.file != zip.file }
    val kept = all.take(SourceZip.KEEP)
    return copy(sources = sources + (appId to kept)) to all.drop(SourceZip.KEEP)
}

/** The project without [file] among [appId]'s zips. */
fun ProjectItem.withoutSource(appId: String, file: String): ProjectItem {
    val left = sources[appId].orEmpty().filter { it.file != file }
    return copy(sources = if (left.isEmpty()) sources - appId else sources + (appId to left))
}

/** Every zip file of the project, or of one app. */
fun ProjectItem.sourceFiles(appId: String? = null): List<SourceZip> =
    if (appId == null) sources.values.flatten() else sources[appId].orEmpty()

/** One app of a project (a site, an API, a mobile app): its repo, the Vercel projects that host it. */
@Serializable
data class ProjectApp(
    val id: String,
    val name: String,
    /** owner/name, "" for an app with no repo (deployed from a computer, or not on GitHub). */
    val repo: String = "",
    /** The Vercel projects that host it, by name. */
    val vercel: List<String> = emptyList(),
    val iconId: String = "",
)

/** The id of the app a repo makes by itself when the project names no app for it. */
fun autoAppId(repo: String) = "repo:" + repo.lowercase()

/**
 * Every app of the project, in the order of its repos: the apps the user named, and one app
 * for each repo none of them covers. Apps without a repo come last.
 */
val ProjectItem.appList: List<ProjectApp>
    get() {
        val repos = allRepos
        val byRepo = repos.flatMap { r ->
            apps.filter { it.repo.equals(r, true) }.ifEmpty { listOf(ProjectApp(autoAppId(r), r.substringAfter('/'), r)) }
        }
        return byRepo + apps.filter { a -> byRepo.none { it.id == a.id } }
    }

/** True when [id] is an app the user named, not one a repo makes by itself. */
fun ProjectItem.ownsApp(id: String) = apps.any { it.id == id }

/** True when the Vercel project [name] is connected to this project. */
fun ProjectItem.hasVercel(name: String): Boolean = vercel.any { it.equals(name, ignoreCase = true) }

/** The project's repos, old single-repo projects included. */
val ProjectItem.allRepos: List<String> get() = repos.ifEmpty { listOfNotNull(repo.takeIf { it.isNotBlank() }) }

/** A copy holding [list] as its repos, with [ProjectItem.repo] kept as the first for older versions. */
fun ProjectItem.withRepos(list: List<String>): ProjectItem {
    val clean = list.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    return copy(repos = clean, repo = clean.firstOrNull() ?: "")
}

/** One certificate from a keystore, read once when the file is added. */
@Serializable
data class CertInfo(
    val subject: String,
    val issuer: String,
    val serial: String,
    val notBefore: Long,
    val notAfter: Long,
    val signatureAlgorithm: String,
    /** "RSA 2048", "EC 256". */
    val publicKey: String,
    val sha1: String,
    val sha256: String,
)

/** One alias in a keystore: a private key with its chain, or a trusted certificate on its own. */
@Serializable
data class KeystoreAlias(
    val alias: String,
    val isKey: Boolean,
    /** The key's own password, when it differs from the store password. Empty = same as the store. */
    val keyPassword: String = "",
    /** Leaf first. */
    val chain: List<CertInfo> = emptyList(),
) {
    val cert: CertInfo? get() = chain.firstOrNull()
}

/**
 * A signing file: an Android keystore (JKS or PKCS12), an Apple or Windows certificate (PKCS12),
 * an App Store Connect key (.p8) or a provisioning profile. The file itself, its passwords and
 * what was read from it.
 */
@Serializable
data class KeystoreItem(
    val id: String = "",
    val name: String,
    val fileName: String,
    /** "JKS" or "PKCS12" for a keystore or certificate; "P8" for an Apple key file; "PROFILE" for a provisioning profile. */
    val format: String,
    /** The file, base64. */
    val file: String,
    val storePassword: String,
    val aliases: List<KeystoreAlias>,
    val notes: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** The project this keystore belongs to, "" for none. */
    val projectId: String = "",
    /** The project repo (owner/name) it sits under; "" = the project as a whole. */
    val repo: String = "",
    /** The app of its project it belongs to ([ProjectApp.id]); "" places it by its repo. */
    val app: String = "",
    /** An uploaded picture shown instead of the letter tile: an [IconItem] id, "" for none. */
    val iconId: String = "",
    /** What it signs: "" for an Android app, "apple" for an iOS or macOS app, "windows" for a Windows app. */
    val use: String = "",
    /**
     * What a file without aliases says about itself: a profile's name, team, app ID, kind and when
     * it expires (milliseconds, as text); an Apple key's key ID and issuer ID.
     */
    val info: Map<String, String> = emptyMap(),
) {
    /** The certificate that runs out first, or for a provisioning profile the day it does. */
    val firstExpiry: Long? get() = aliases.mapNotNull { it.cert?.notAfter }.minOrNull() ?: info["expires"]?.toLongOrNull()
}

/**
 * An API key: OpenAI, Stripe, Google Maps, anything with a key. [key] is the secret part;
 * [keyId] the public or client ID some services pair with it; [secret] a second secret
 * such as a client secret or signing secret.
 */
@Serializable
data class ApiKeyItem(
    val id: String = "",
    val name: String,
    /** "OpenAI", "Stripe". */
    val service: String = "",
    val key: String,
    val keyId: String = "",
    val secret: String = "",
    /** Where it is managed, like the provider's dashboard. */
    val url: String = "",
    /** The variable it usually lives in, like OPENAI_API_KEY, for "Copy as .env". */
    val envName: String = "",
    /** live, test, read-only… free text. */
    val scope: String = "",
    /** 0 = doesn't expire. */
    val expiresAt: Long = 0,
    val notes: String = "",
    val projectId: String = "",
    /** The project repo (owner/name) it sits under; "" = the project as a whole. */
    val repo: String = "",
    /** The app of its project it belongs to ([ProjectApp.id]); "" places it by its repo. */
    val app: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val iconId: String = "",
    /** "key" for an API key, "token" for an access token (GitHub, npm, Vercel…). */
    val kind: String = "key",
    /** Which of its provider's credentials it is, where a provider has several ("account", "r2" for Cloudflare); "" = told by how it starts. */
    val sort: String = "",
    /** A plain address that goes with it, like an R2 token's S3 endpoint. */
    val endpoint: String = "",
    /**
     * Everything else known about it, as JSON text: what the provider said when checked (a Telegram
     * bot's getMe, webhook and commands). The page shows the important parts and keeps the rest
     * under All details. "" for nothing.
     */
    val details: String = "",
) {
    val isToken: Boolean get() = kind == "token"
    /** "API key" or "Token". */
    val kindLabel: String get() = if (isToken) "Token" else "API key"
    val title: String get() = name.ifBlank { service.ifBlank { kindLabel } }
}

/**
 * How one tree looks on Yggdrasil's map: a name and a colour of the user's own, and where they dragged it to.
 * Whatever is left as it came stays blank, and the app works it out.
 */
@Serializable
data class TreeLook(
    /** Which tree: "" for yours, else the tree's id. */
    val tree: String = "",
    /** The name typed for it; blank for the app's own ("Mother's family"). */
    val name: String = "",
    /** The colour picked for it, by its name in the app; blank for the next one in order. */
    val tint: String = "",
    /** Put somewhere by hand: [x] and [y] are the top-left of its ground, in dp. */
    val placed: Boolean = false,
    val x: Float = 0f,
    val y: Float = 0f,
    /** Kept off the map until shown again. Never yours. */
    val hidden: Boolean = false,
) {
    /** Nothing of the user's own in it: not worth keeping. */
    val plain: Boolean get() = name.isBlank() && tint.isBlank() && !placed && !hidden

    companion object {
        /** The longest name a tree can be given. */
        const val NAME_MAX = 40

        /**
         * The looks as [change] leaves them, given every tree in [trees] with its look (a plain one where it has none).
         * A tree no longer there, or a look with nothing of the user's own, is dropped.
         */
        fun changed(saved: List<TreeLook>, trees: List<String>, change: (Map<String, TreeLook>) -> Map<String, TreeLook>): List<TreeLook> {
            val now = saved.associateBy { it.tree }
            return change(trees.associateWith { t -> now[t] ?: TreeLook(t) }).values.filter { it.tree in trees && !it.plain }
        }

        /** Every tree in [at] put there: the top-left of its ground. */
        fun put(looks: Map<String, TreeLook>, at: Map<String, Pair<Float, Float>>): Map<String, TreeLook> =
            looks.mapValues { (t, l) -> at[t]?.let { (x, y) -> l.copy(placed = true, x = x, y = y) } ?: l }
    }
}

/** Choices kept inside the vault, so they sync with it: ids, and how the family trees are named, coloured and placed. */
@Serializable
data class VaultPrefs(
    /** Checkup findings (by id) the user said are fine. */
    val ignoredChecks: List<String> = emptyList(),
    /** What the last leak check found, by login. Nothing of a password is here but a mark that tells a changed one apart. */
    val leaked: List<Leaked> = emptyList(),
    /** When passwords were last checked against leaks; 0 for never. */
    val leaksCheckedAt: Long = 0,
    /** Each family tree's own name, colour and place on the map. */
    val trees: List<TreeLook> = emptyList(),
)

/** A small square picture (PNG, base64) any item can use as its icon. One icon can serve many items. */
@Serializable
data class IconItem(
    val id: String = "",
    val png: String,
    /** What it was made from, like "github.png", or the website it came from. */
    val label: String = "",
    val createdAt: Long = 0,
    /** Fetched from a login's website by Website icons, not uploaded. */
    val fetched: Boolean = false,
) {
    /**
     * Came from a website rather than an upload. Icons fetched before [fetched] existed are known by
     * their label: the site's host ("zz.example.com"), never a file name ("logo.png").
     */
    val fromSite: Boolean
        get() = fetched || label == "website" ||
            (ICON_SITE_LABEL.matches(label) && label.substringAfterLast('.') !in ICON_PICTURE_ENDINGS)
}

private val ICON_SITE_LABEL = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}$")
private val ICON_PICTURE_ENDINGS = setOf("png", "jpg", "jpeg", "webp", "svg", "gif", "ico", "bmp", "avif", "heic")

/** One value as a service holds it. [value] is null when the service won't give it back (Vercel's sensitive values). */
@Serializable
data class RemoteValue(
    val key: String,
    val value: String? = null,
    /** The service's id for it, needed to change or remove it. */
    val id: String = "",
    /** Write-only on the service: the name is visible, the value never is. */
    val sensitive: Boolean = false,
    /** Every environment the one value is used in on the service (Vercel can share one value across several). */
    val targets: List<String> = emptyList(),
    /** When the service last changed it, as the service writes it; tells a change to a hidden value. */
    val stamp: String = "",
    /** The service shows this value openly: a GitHub variable, a Vercel "plain" value. */
    val plain: Boolean = false,
)

/** A copy of what a service held, and when it was read. */
@Serializable
data class RemoteCopy(val at: Long, val values: List<RemoteValue>)
