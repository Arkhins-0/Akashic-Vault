package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Save
import com.arkhins.akashic.ui.components.Bento
import com.arkhins.akashic.ui.components.BentoGroup
import com.arkhins.akashic.ui.components.BentoLead
import com.arkhins.akashic.ui.components.BentoSquares
import com.arkhins.akashic.dev.family
import com.arkhins.akashic.ui.components.sinkAway

import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.LinkRow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.rememberCoroutineScope
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.vault.allRepos
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import com.arkhins.akashic.ui.components.PullRefresh
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Support
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Token
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.dev.KeyMap
import com.arkhins.akashic.dev.countLine
import com.arkhins.akashic.dev.maskKey
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.placeTitle
import com.arkhins.akashic.dev.serviceKind
import com.arkhins.akashic.dev.serviceLabel
import com.arkhins.akashic.keystore.Expiry
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.AccountState
import com.arkhins.akashic.sync.SyncState
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.Tab
import com.arkhins.akashic.ui.components.BigIcon
import com.arkhins.akashic.ui.components.BigTintIcon
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.ItemIcon
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.TileGrid
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.LetterTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.components.isDark
import com.arkhins.akashic.ui.components.rememberLogo
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.fullName
import com.arkhins.akashic.dev.EnvFormat
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.fileLabel
import com.arkhins.akashic.dev.SigningFiles
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.vault.Site
import com.arkhins.akashic.vault.Sites
import com.arkhins.akashic.vault.PasswordHealth

// ---- categories ----

/** The kinds of things the vault keeps, each with its own colour and symbol everywhere. */
enum class Category(val id: String, val title: String, val one: String, val many: String, val tint: Tint, val icon: ImageVector, val blurb: String) {
    CODES("codes", "2FA codes", "code", "codes", Tint.CODE, Icons.Rounded.Shield, "Sign-in codes that change every 30 seconds"),
    PASSWORDS("passwords", "Passwords", "login", "logins", Tint.LOGIN, Icons.Rounded.Key, "Sites, usernames and passwords"),
    RECOVERY("recovery", "Recovery codes", "account", "accounts", Tint.RECOVERY, Icons.Rounded.Support, "One-time codes for when you lose this phone"),
    PASSCODES("passcodes", "Passcodes", "app", "apps", Tint.PASSCODE, Icons.Rounded.Dialpad, "The PIN or passcode an app or a site asks for"),
    CARDS("cards", "Cards", "card", "cards", Tint.CARD, Icons.Rounded.CreditCard, "Credit and debit cards, in their bank's colours"),
    BANKS("banks", "Bank accounts", "account", "accounts", Tint.BANK, Icons.Rounded.AccountBalance, "Account numbers, IFSC and who to call"),
    UPI("upi", "UPI apps", "app", "apps", Tint.UPI, Icons.Rounded.CurrencyRupee, "Google Pay, PhonePe, Paytm: their UPI IDs, numbers and PINs"),
    IDS("ids", "Personal IDs", "document", "documents", Tint.ID, Icons.Rounded.Badge, "Aadhaar, PAN, licence, passport and certificates"),
    VEHICLES("vehicles", "Vehicles", "vehicle", "vehicles", Tint.VEHICLE, Icons.Rounded.DirectionsCar, "RC, insurance, PUC, tax and service"),
    CONTACTS("contacts", "Contacts", "person", "people", Tint.CONTACT, Icons.Rounded.Contacts, "People, their numbers, birthdays and labels"),
    API("api", "API keys", "key", "keys", Tint.API, Icons.Rounded.Code, "API keys and access tokens"),
    ENV("env", "Env files", "file", "files", Tint.ENV, Icons.Rounded.Description, ".env files for each environment"),
    KEYSTORES("keystores", "Keystores", "keystore", "keystores", Tint.KEYSTORE, Icons.Rounded.VerifiedUser, "Signing keys and their certificates"),
    PROJECTS("projects", "Projects", "project", "projects", Tint.PROJECT, Icons.Rounded.Folder, "A repo with its secrets, keys and configs"),
    GITHUB("github", "GitHub", "repo", "repos", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.GitHub, "Actions secrets and variables, by repo"),
    VERCEL("vercel", "Vercel", "project", "projects", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.Vercel, "Env vars of your Vercel projects"),
    FIREBASE("firebase", "Firebase", "project", "projects", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.Firebase, "Web config and server secrets, by project"),
    WINDOWS("windows", "Windows apps", "app", "apps", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.Windows, "Store IDs and client secrets"),
    SUPABASE("supabase", "Supabase", "project", "projects", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.Supabase, "Keys and the database password, by project"),
    NEON("neon", "Neon", "project", "projects", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.Neon, "A database's connection, by branch"),
    CLOUDFLARE("cloudflare", "Cloudflare", "project", "projects", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.Cloudflare, "Values of your Pages projects and Workers"),
    NETLIFY("netlify", "Netlify", "site", "sites", Tint.CLOUD, com.arkhins.akashic.ui.components.Brands.Netlify, "Env vars of your Netlify sites, by context"),
    AWS("aws", "AWS", "copy", "copies", Tint.CLOUD, com.arkhins.akashic.ui.screens.AwsMark, "Secrets, parameters and what your apps use on AWS"),
    CLOUD("cloud", "Other services", "config", "configs", Tint.CLOUD, Icons.Rounded.Cloud, "Render, Railway, Fly and any other service");

    fun count(n: Int) = if (n == 1) "1 $one" else "$n $many"

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: PASSWORDS
    }
}

/**
 * Everything saved, each thing once: codes, logins, cards, bank accounts, sets, keystores, API keys and projects. The one
 * number Home and You both say. The Vault tab's cards don't add up to it: the GitHub and Vercel
 * cards count places (a repo, a project), and one place can hold several sets.
 */
@Composable
fun rememberTotal(state: AppState): Int {
    val codes by state.vault.entries.collectAsState()
    val logins by state.vault.logins.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val stores by state.vault.keystores.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    val cards by state.vault.cards.collectAsState()
    val banks by state.vault.bankAccounts.collectAsState()
    val pay by state.vault.upiApps.collectAsState()
    val passcodes by state.vault.passcodes.collectAsState()
    val ids by state.vault.idDocs.collectAsState()
    val vehicles by state.vault.vehicles.collectAsState()
    val contacts by state.vault.contacts.collectAsState()
    return codes.size + logins.size + envs.size + stores.size + keys.size + projects.size + cards.size + banks.size + pay.size + passcodes.size + ids.size + vehicles.size + contacts.size
}

/** How many items each category holds. */
@Composable
fun rememberCounts(state: AppState): Map<Category, Int> {
    val codes by state.vault.entries.collectAsState()
    val logins by state.vault.logins.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val stores by state.vault.keystores.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    val cards by state.vault.cards.collectAsState()
    val banks by state.vault.bankAccounts.collectAsState()
    val pay by state.vault.upiApps.collectAsState()
    val passcodes by state.vault.passcodes.collectAsState()
    val ids by state.vault.idDocs.collectAsState()
    val vehicles by state.vault.vehicles.collectAsState()
    val contacts by state.vault.contacts.collectAsState()
    return remember(codes, logins, envs, stores, projects, keys, cards, banks, pay, passcodes, ids, vehicles, contacts) {
        mapOf(
            Category.IDS to ids.size,
            Category.VEHICLES to vehicles.size,
            Category.CONTACTS to contacts.size,
            Category.CARDS to cards.size,
            Category.BANKS to banks.size,
            Category.UPI to pay.size,
            Category.PASSCODES to passcodes.size,
            Category.CODES to codes.size,
            Category.PASSWORDS to logins.size,
            Category.RECOVERY to codes.count { it.backupCodes.isNotEmpty() },
            Category.API to keys.size,
            Category.ENV to envs.count { it.serviceKind == Service.ENV },
            Category.KEYSTORES to stores.size,
            Category.PROJECTS to projects.size,
            // GitHub and Vercel count places (a repo, a Vercel project), as their pages show them; the rest count sets.
            Category.GITHUB to envs.filter { it.serviceKind == Service.GITHUB }.map { it.project.lowercase() }.distinct().size,
            Category.VERCEL to envs.filter { it.serviceKind == Service.VERCEL }.map { it.remoteId.ifBlank { it.project.lowercase() } }.distinct().size,
            Category.FIREBASE to envs.filter { it.serviceKind == Service.FIREBASE }.map { it.project.lowercase() }.distinct().size,
            Category.WINDOWS to envs.filter { it.serviceKind == Service.WINDOWS }.map { it.project.lowercase() }.distinct().size,
            Category.SUPABASE to envs.filter { it.serviceKind == Service.SUPABASE }.map { it.remoteId.ifBlank { it.project.lowercase() } }.distinct().size,
            Category.NEON to envs.filter { it.serviceKind == Service.NEON }.map { it.remoteId.substringBefore('/').ifBlank { it.project.lowercase() } }.distinct().size,
            Category.CLOUDFLARE to envs.filter { it.serviceKind == Service.CLOUDFLARE }.map { it.project.lowercase() }.distinct().size,
            Category.NETLIFY to envs.filter { it.serviceKind == Service.NETLIFY }.map { it.project.lowercase() }.distinct().size,
            Category.AWS to envs.count { it.serviceKind == Service.AWS },
            Category.CLOUD to envs.count { it.serviceKind !in OWN_CARDS },
        )
    }
}

/** Services with a card of their own on the Vault tab; Cloud configs holds the rest. */
private val OWN_CARDS = setOf(Service.ENV, Service.GITHUB, Service.VERCEL, Service.FIREBASE, Service.WINDOWS, Service.SUPABASE, Service.NEON, Service.CLOUDFLARE, Service.NETLIFY, Service.AWS)

/** The card a set is listed under. */
fun categoryOf(s: Service): Category = when (s) {
    Service.ENV -> Category.ENV
    Service.GITHUB -> Category.GITHUB
    Service.VERCEL -> Category.VERCEL
    Service.FIREBASE -> Category.FIREBASE
    Service.WINDOWS -> Category.WINDOWS
    Service.SUPABASE -> Category.SUPABASE
    Service.NEON -> Category.NEON
    Service.CLOUDFLARE -> Category.CLOUDFLARE
    Service.NETLIFY -> Category.NETLIFY
    Service.AWS -> Category.AWS
    else -> Category.CLOUD
}

/** Opens a category: the Codes tab for codes, its own page for the rest. */
fun AppState.open(c: Category, filter: String = "") {
    settings.update { it.copy(kindOpens = it.kindOpens + (c.id to (it.kindOpens[c.id] ?: 0) + 1)) }
    if (c == Category.CODES) tab = Tab.CODES else push(Screen.Category(c.id, filter))
}

// ---- things that need a look ----

class Attention(val key: String, val icon: ImageVector, val tint: Tint, val title: String, val detail: String, val badge: String, val onClick: () -> Unit)

@Composable
private fun rememberAttention(state: AppState, onRecovery: (String) -> Unit): List<Attention> {
    val codes by state.vault.entries.collectAsState()
    val logins by state.vault.logins.collectAsState()
    val stores by state.vault.keystores.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    val settings by state.settings.state.collectAsState()
    val account by state.account.state.collectAsState()
    val sets by state.vault.envFiles.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val gone by state.vercel.gone.collectAsState()
    val ids by state.vault.idDocs.collectAsState()
    val vehicles by state.vault.vehicles.collectAsState()
    val now = remember { nowMillis() }
    val leaks by state.vault.prefs.collectAsState()
    return remember(codes, logins, stores, keys, settings.lastBackupAt, account, sets, projects, gone, ids, vehicles, leaks.leaked) {
        buildList {
            // Papers that run out: a licence or passport, a vehicle's insurance, PUC, tax or fitness.
            ids.filter { it.validTill > 0 }.forEach { d ->
                val (line, due) = com.arkhins.akashic.vault.Dates.status(d.validTill, now, 60)
                if (due != com.arkhins.akashic.vault.Dates.Due.OK) add(Attention("i" + d.id, idIcon(d.kind), Tint.ID, d.title, line,
                    if (due == com.arkhins.akashic.vault.Dates.Due.EXPIRED) "Expired" else "Soon") { state.push(Screen.IdView(d.id)) })
            }
            vehicles.forEach { v ->
                v.deadlines().forEach { (what, till) ->
                    val (line, due) = com.arkhins.akashic.vault.Dates.status(till, now)
                    if (due != com.arkhins.akashic.vault.Dates.Due.OK) add(Attention("v" + v.id + what, vehicleIcon(v.kind), Tint.VEHICLE, "${v.title} · $what", line,
                        if (due == com.arkhins.akashic.vault.Dates.Due.EXPIRED) "Expired" else "Soon") { state.push(Screen.VehicleView(v.id)) })
                }
            }
            // Vercel projects that were deleted there while something here still points at them.
            goneInUse(gone.filterNot { it.quiet }, projects, sets).forEach { g ->
                add(Attention("g" + g.id, com.arkhins.akashic.ui.components.Brands.Vercel, Tint.DANGER, g.name,
                    "Deleted on Vercel · " + goneLine(g, sets).substringAfter(" · "), "Deleted") { state.push(Screen.VercelProjectView(g.id, g.name)) })
            }
            // Sets whose service changed since the last sync, as last seen; and names waiting for values.
            // Kept copies of deleted projects have nothing to sync with.
            val kept = goneSetIds(gone, sets)
            sets.filter { it.syncs() && it.synced != null && it.id !in kept }.forEach { set ->
                val changed = set.seenRows().orEmpty().filter { it.changedThere }
                if (changed.isNotEmpty()) add(Attention("c" + set.id, set.serviceKind.icon(), set.serviceKind.tint,
                    attentionTitle(set),
                    "${changed.size} changed on ${set.syncName()}: " + changed.take(3).joinToString(", ") { it.key } + if (changed.size > 3) "…" else "",
                    "Changed") { state.push(Screen.EnvView(set.id)) })
            }
            sets.filter { it.syncs() && it.id !in kept }.forEach { set ->
                val names = com.arkhins.akashic.dev.RemoteSync.emptyNames(set.entries, syncInclude(set))
                if (names.isNotEmpty()) add(Attention("v" + set.id, set.serviceKind.icon(), set.serviceKind.tint,
                    attentionTitle(set),
                    if (names.size == 1) "${names[0]} has no value yet" else "${names.size} names have no value yet", "Values") { state.push(Screen.EnvView(set.id)) })
            }
            codes.filter { it.backupCodes.isNotEmpty() && it.backupLeft <= 2 }.forEach { e ->
                add(Attention("r" + e.id, Category.RECOVERY.icon, Tint.RECOVERY, "${e.title} recovery codes",
                    if (e.backupLeft == 0) "Every code is used" else "Only ${e.backupLeft} of ${e.backupCodes.size} left",
                    if (e.backupLeft == 0) "Used up" else "Low") { onRecovery(e.id) })
            }
            stores.forEach { ks ->
                val x = ks.expiryLine(now) ?: return@forEach
                if (x.second != Expiry.OK) add(Attention("k" + ks.id, Category.KEYSTORES.icon, Tint.KEYSTORE, ks.name, x.first,
                    if (x.second == Expiry.EXPIRED) "Expired" else "Soon") { state.push(Screen.KeystoreView(ks.id)) })
            }
            keys.forEach { a ->
                val x = a.expiryLine(now) ?: return@forEach
                if (x.second != Expiry.OK) add(Attention("a" + a.id, Category.API.icon, Tint.API, a.title, x.first,
                    if (x.second == Expiry.EXPIRED) "Expired" else "Soon") { state.push(Screen.ApiKeyView(a.id)) })
            }
            val leaked = com.arkhins.akashic.vault.LeakCheck.standing(logins, leaks.leaked).size
            if (leaked > 0) add(Attention("leaked", Category.PASSWORDS.icon, Tint.DANGER,
                if (leaked == 1) "1 password is in a known leak" else "$leaked passwords are in known leaks", "Change them on the site", "Leaked") {
                state.open(Category.PASSWORDS, "leaked")
            })
            val weak = logins.count { PasswordHealth.isWeak(it.password) }
            if (weak > 0) add(Attention("weak", Category.PASSWORDS.icon, Tint.LOGIN,
                if (weak == 1) "1 weak password" else "$weak weak passwords", "Short or easy to guess. Change them on the site", "Weak") {
                state.open(Category.PASSWORDS, "weak")
            })
            val reused = PasswordHealth.reused(logins).size
            if (reused > 0) add(Attention("reused", Category.PASSWORDS.icon, Tint.LOGIN,
                "$reused logins share a password", "The same password on more than one site", "Reused") {
                state.open(Category.PASSWORDS, "reused")
            })
            // Errors across the sets: duplicate names, stray spaces, passwords that don't open their keystore.
            val errors = com.arkhins.akashic.dev.Checkup.run(sets, keys, stores, emptyList()).filter { it.level == com.arkhins.akashic.dev.Level.ERROR && it.id !in settings.ignoredChecks }
            if (errors.isNotEmpty()) add(Attention("checkup", Icons.Rounded.FactCheck, Tint.DANGER,
                if (errors.size == 1) "1 error in your configs" else "${errors.size} errors in your configs", errors.first().title, "Errors") { state.push(Screen.Checkup) })
            val total = codes.size + logins.size + stores.size + keys.size + state.vault.cards.value.size + state.vault.bankAccounts.value.size + state.vault.upiApps.value.size + state.vault.passcodes.value.size
            if (total > 0 && settings.lastBackupAt == 0L && account !is AccountState.SignedIn) {
                add(Attention("backup", Icons.Rounded.Backup, Tint.NEUTRAL, "No backup yet",
                    "Save a backup file or turn on sync", "Backup") { state.push(Screen.Backup) })
            }
        }
    }
}

// ---- one line for any item: search results and recently used ----

class Found(val id: String, val category: Category, val title: String, val detail: String, val iconId: String, /** The bank, for a card or an account: its logo is the picture. */ val bank: String = "",
    /** The variable names inside a set: searched, and shown as the reason when one of them is the match. */ val names: List<String> = emptyList(),
    /** Other text that is searched but not shown: a site's address, notes, aliases, values that aren't secret. Never a secret. */ val more: String = "",
    /**
     * Secret values, each with what it is ("password", "value of STRIPE_KEY"): found only by a whole
     * pasted value of [VALUE_SEARCH] characters or more, and never shown, so a key of unknown home can
     * be traced without letting anyone fish for a password a letter at a time.
     */
    val values: List<Pair<String, String>> = emptyList(),
    /** Why a search found it when that isn't in the title or line: a name inside, "Matches its password". */
    val reason: String = "",
    val open: () -> Unit)

/** The fewest characters a search needs before it looks inside secret values. */
const val VALUE_SEARCH = 8

private fun Found.because(why: String) = Found(id, category, title, detail, iconId, bank, names, more, values, why, open)

/** Which copy a set is, so two of the same project tell apart: "Production", "Preview · beta", "alpha", "Android app", with its app or repo. */
private fun envPlace(f: com.arkhins.akashic.vault.EnvFile): String {
    val scope = f.scopeName().ifBlank { if (f.serviceKind == com.arkhins.akashic.dev.Service.ENV) "No environment" else "" }
    return listOf(scope.replaceFirstChar { it.uppercase() }, f.repo.substringAfter('/').takeIf { it.isNotBlank() && !f.project.equals(it, true) }.orEmpty())
        .filter { it.isNotBlank() }.joinToString(" · ")
}

/** A value as it is compared: spaces and dashes left out, so a card number matches however it is grouped. */
private fun bare(s: String) = s.filterNot { it.isWhitespace() || it == '-' }

@Composable
private fun rememberEverything(state: AppState, onRecovery: (String) -> Unit): List<Found> {
    val codes by state.vault.entries.collectAsState()
    val logins by state.vault.logins.collectAsState()
    val envs by state.vault.envFiles.collectAsState()
    val stores by state.vault.keystores.collectAsState()
    val projects by state.vault.projects.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    val cards by state.vault.cards.collectAsState()
    val banks by state.vault.bankAccounts.collectAsState()
    val pay by state.vault.upiApps.collectAsState()
    val passcodes by state.vault.passcodes.collectAsState()
    val ids by state.vault.idDocs.collectAsState()
    val vehicles by state.vault.vehicles.collectAsState()
    val contacts by state.vault.contacts.collectAsState()
    return remember(codes, logins, envs, stores, projects, keys, cards, banks, pay, passcodes, ids, vehicles, contacts) {
        buildList {
            contacts.forEach { c -> add(Found(c.id, Category.CONTACTS, c.name.ifBlank { c.company.ifBlank { "No name" } }, c.line().ifBlank { c.emails.firstOrNull()?.value ?: c.work }, "", "",
                more = (listOf(c.nickname, c.company, c.jobTitle, c.notes) + c.labels + c.emails.map { it.value } + c.phones.map { it.value.filter(Char::isDigit) }).joinToString(" ")) { state.push(Screen.ContactView(c.id)) }) }
            // A document by its kind and the name on it; an Aadhaar never by its number.
            ids.forEach { d -> add(Found(d.id, Category.IDS, d.title, d.line().ifBlank { d.kindInfo.label }, "", d.kind,
                more = listOf(d.kindInfo.label, d.issuer, d.notes, if (d.kind == com.arkhins.akashic.vault.IdKinds.AADHAAR) "" else d.number).joinToString(" "),
                values = listOf(d.kindInfo.numberLabel to d.number) + d.more.map { it.label.ifBlank { "detail" } to it.value }) { state.push(Screen.IdView(d.id)) }) }
            vehicles.forEach { v -> add(Found(v.id, Category.VEHICLES, v.title, v.line(), v.iconId, v.maker,
                more = listOf(v.number, v.owner, v.insurer, v.policyNumber, v.notes).joinToString(" "),
                values = listOf("chassis number" to v.chassis, "engine number" to v.engine, "FASTag ID" to v.fastagId, "PUC number" to v.pucNumber)) { state.push(Screen.VehicleView(v.id)) }) }
            // A UPI ID is what you hand out, so it is searched; a PIN or a passcode never is.
            pay.forEach { a -> add(Found(a.id, Category.UPI, a.title, listOf(a.app.takeIf { !it.equals(a.title, true) }.orEmpty(), a.line(), a.holder).filter { it.isNotBlank() }.joinToString(" · "), a.iconId, a.app) { state.push(Screen.UpiView(a.id)) }) }
            passcodes.forEach { p -> add(Found(p.id, Category.PASSCODES, p.title, p.line().ifBlank { "Passcode" }, p.iconId, p.app) { state.push(Screen.PasscodeView(p.id)) }) }
            // Only what a list shows is searched: the bank, your name for it and the last four digits, never a whole number.
            cards.forEach { k -> add(Found(k.id, Category.CARDS, k.title, listOf(k.bank.takeIf { it != k.title }.orEmpty(), k.line(), k.holder).filter { it.isNotBlank() }.joinToString(" · "), k.iconId, k.bank, values = listOf("card number" to k.number)) { state.push(Screen.CardView(k.id)) }) }
            banks.forEach { a -> add(Found(a.id, Category.BANKS, a.title, listOf(a.bank.takeIf { it != a.title }.orEmpty(), a.line(), a.holder).filter { it.isNotBlank() }.joinToString(" · "), a.iconId, a.bank,
                values = listOf("account number" to a.number, "customer ID" to a.customerId, "IFSC" to a.ifsc, "MICR" to a.micr, "SWIFT" to a.swift)) { state.push(Screen.BankView(a.id)) }) }
            codes.forEach { e -> add(Found(e.id, Category.CODES, e.title, listOf("2FA code", e.account).filter { it.isNotBlank() }.joinToString(" · "), e.iconId,
                values = listOf("2FA secret key" to e.secret) + e.backupCodes.map { "recovery code" to it.code }) { state.tab = Tab.CODES }) }
            codes.filter { it.backupCodes.isNotEmpty() }.forEach { e -> add(Found("r" + e.id, Category.RECOVERY, "${e.title} recovery codes", "${e.backupLeft} of ${e.backupCodes.size} left", e.iconId) { onRecovery(e.id) }) }
            logins.forEach { l -> add(Found(l.id, Category.PASSWORDS, l.title, listOf("Login", l.username).filter { it.isNotBlank() }.joinToString(" · "), l.iconId, more = l.url + " " + l.notes,
                values = listOf("password" to l.password, "2FA secret key" to l.totp)) { state.push(Screen.LoginDetail(l.id)) }) }
            keys.forEach { a -> add(Found(a.id, Category.API, a.title, listOf(a.kindLabel, a.service).filter { it.isNotBlank() }.joinToString(" · "), a.iconId, more = a.url + " " + a.notes,
                values = listOf("key" to a.key, "key ID" to a.keyId, "secret" to a.secret)) { state.push(Screen.ApiKeyView(a.id)) }) }
            envs.forEach { f ->
                val c = categoryOf(f.serviceKind)
                // Every variable name is searched, and the values that aren't secret (a project ID, a package name).
                add(Found(f.id, c, f.fullName(), envPlace(f), f.iconId,
                    names = f.entries.filter { !it.gone }.map { it.key },
                    more = (f.entries.filter { !it.secret }.map { it.value } + f.entries.map { it.comment } + listOf(f.project, f.environment, f.repo)).joinToString(" "),
                    values = f.entries.filter { it.secret && !it.gone }.map { "value of ${it.key}" to it.value },
                ) { state.push(Screen.EnvView(f.id)) })
            }
            stores.forEach { k -> add(Found(k.id, Category.KEYSTORES, k.name, "${k.signing.label} · ${k.fileName}", k.iconId, more = (k.aliases.map { it.alias } + listOf(k.format, k.repo, k.notes)).joinToString(" "),
                values = listOf("store password" to k.storePassword) + k.aliases.map { "password of ${it.alias}" to it.keyPassword }) { state.push(Screen.KeystoreView(k.id)) }) }
            projects.forEach { p -> add(Found(p.id, Category.PROJECTS, p.name, (listOf("Project") + p.allRepos).joinToString(" · "), p.iconId, more = p.notes) { state.push(Screen.ProjectView(p.id)) }) }
        }
    }
}

private fun List<Found>.matching(q: String): List<Found> {
    val t = q.trim()
    if (t.isEmpty()) return emptyList()
    val value = bare(t).takeIf { it.length >= VALUE_SEARCH }
    return mapNotNull { f ->
        if (f.title.contains(t, true) || f.detail.contains(t, true)) return@mapNotNull f
        // Found by something inside it: the row says what, so it explains itself.
        val names = f.names.filter { it.contains(t, true) }
        when {
            names.isNotEmpty() -> f.because(names.take(3).joinToString(", ") + if (names.size > 3) " +${names.size - 3}" else "")
            f.more.contains(t, true) -> f.because("Found inside")
            // A pasted key or number: the row names what it matched, never the value.
            value != null -> f.values.firstOrNull { (_, v) -> v.isNotBlank() && bare(v).contains(value, ignoreCase = true) }?.let { (what, _) -> f.because("Matches its $what") }
            else -> null
        }
    }.sortedWith(compareBy({ it.category.ordinal }, { !it.title.startsWith(t, true) }, { it.title.lowercase() }))
}

/** Search results under a heading for each kind, in the Vault tab's order. */
private fun LazyListScope.foundByKind(state: AppState, results: List<Found>) {
    results.groupBy { it.category }.forEach { (cat, found) ->
        item { LayerHeader(cat.icon, cat.tint, cat.title) { CountBadge(found.size) } }
        item { Group { found.take(40).forEach { f -> row { FoundRow(state, f) } } } }
    }
}

@Composable
private fun FoundRow(state: AppState, f: Found, trailing: (@Composable () -> Unit)? = null) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); f.open() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (f.category == Category.UPI) PayLogo(state, f.iconId, f.bank, 40.dp)
        else if (f.category == Category.IDS) TintTile(idIcon(f.bank), Tint.ID, 40.dp)
        else if (f.category == Category.VEHICLES) VehicleLogo(state, f.iconId, f.bank, "car", 40.dp)
        else if (f.category == Category.CONTACTS) state.vault.contacts.value.firstOrNull { it.id == f.id }?.let { ContactAvatar(it, 40.dp) } ?: TintTile(Category.CONTACTS.icon, Tint.CONTACT, 40.dp)
        else if (f.category == Category.CARDS || f.category == Category.BANKS || f.category == Category.PASSCODES) BankLogo(state, f.iconId, f.bank, 40.dp, f.category.tint, f.category.icon)
        else ItemLogo(state, f.iconId, f.title, f.category, 40)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(f.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (f.detail.isNotBlank()) Text(f.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (f.reason.isNotBlank()) Text(f.reason, style = MaterialTheme.typography.bodySmall, color = f.category.tint.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke() ?: Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
    }
}

/**
 * An item's picture in lists: its uploaded icon or picked logo, the service's logo when its name
 * is a known service, or the category's symbol on its soft tile.
 */
@Composable
fun ItemLogo(state: AppState, iconId: String, name: String, category: Category, size: Int = 40) {
    val logo = rememberLogo(state, iconId, name)
    if (logo.bitmap != null || logo.brand != null) BrandLogo(logo, name, size.dp, category.tint)
    // Accounts read best by their first letter, as on the Codes page; other things by their kind.
    else if (category == Category.CODES || category == Category.RECOVERY) LetterTile(name, category.tint, size.dp)
    else TintTile(category.icon, category.tint, size.dp)
}

// ---- search bar ----

/** A search box on a card, with the symbol and a clear button. */
@Composable
fun SearchBox(query: String, placeholder: String, onChange: (String) -> Unit) {
    SearchField(query, placeholder, onChange)
}

// ---- Home ----

@Composable
fun HomeTab(state: AppState) {
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var recoveryFor by remember { mutableStateOf<String?>(null) }
    var lookSheet by remember { mutableStateOf(false) }
    val counts = rememberCounts(state)
    val attention = rememberAttention(state) { recoveryFor = it }
    val soonBirthdays = rememberSoonBirthdays(state)
    val everything = rememberEverything(state) { recoveryFor = it }
    val settings by state.settings.state.collectAsState()
    val total = rememberTotal(state)
    val results = remember(everything, query) { everything.matching(query) }
    val recent = remember(everything, settings.recent) {
        val byId = everything.associateBy { it.id }
        settings.recent.mapNotNull { byId[it] }.take(5)
    }
    val projects by state.vault.projects.collectAsState()

    // Look at GitHub and Vercel for changes to the sets that sync with them (at most every 15 minutes each).
    // What changed shows as an alert banner (Notifications).
    LaunchedEffect(Unit) { state.watch.checkAll() }
    PullRefresh(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(bottom = 112.dp),
    ) {
        item {
            PageHeader("Your vault", subtitle = if (total == 1) "1 item, encrypted" else "$total items, encrypted") {}
        }
        item {
            // Alerts, checkup and lock sit beside the search; on a computer the sidebar already holds them.
            if (com.arkhins.akashic.ui.LocalSideBar.current) SearchBox(query, "Search everything", { query = it })
            else SearchRow(query, "Search", { query = it }) {
                SearchSquare(Icons.Rounded.Notifications, "Notifications", dot = state.unread > 0) { state.push(Screen.Notifications) }
                SearchSquare(Icons.Rounded.Lock, "Lock now") { state.lockNow() }
            }
        }
        if (query.isNotBlank()) {
            if (results.isEmpty()) item { EmptyState(Icons.Rounded.Search, "Nothing found", "Nothing in the vault matches \"${query.trim()}\".") }
            else {
                foundByKind(state, results)
            }
            return@LazyColumn
        }
        // Today: what needs a look, the check-up, sync and backup, as tiles.
        item { LayerHeader(Icons.Rounded.PriorityHigh, Tint.API, "Today") }
        item { TodayTiles(state, attention) { lookSheet = true } }
        if (soonBirthdays.isNotEmpty() && settings.keeps(VaultSection.CONTACTS)) item { HomeBirthdays(state, soonBirthdays) }
        // Your work: each project, the first one large. Every other kind is on the Vault tab.
        if (settings.keeps(VaultSection.DEV)) item {
            LayerHeader(Icons.Rounded.Folder, Tint.PROJECT, "Projects") {
                SectionAction(Icons.Rounded.Add, "Add a project", Tint.PROJECT) { state.push(Screen.ProjectEdit(null)) }
            }
        }
        if (settings.keeps(VaultSection.DEV)) {
            if (projects.isEmpty()) item { SoftNote("A project keeps a site's or app's repo, hosting and keys in one place. Tap + to start one.", Tint.PROJECT, Icons.Rounded.Folder) }
            else item { ProjectTiles(state, projects.sortedBy { it.name.lowercase() }) }
        }
        if (recent.isNotEmpty()) {
            item { LayerHeader(Icons.Rounded.History, Tint.NEUTRAL, "Recently used") }
            item { BentoSquares(recent.take(4).map { f -> Bento(f.category.icon, f.category.tint, f.title, line = f.category.one, picture = { s -> ItemLogo(state, f.iconId, f.title, f.category, s.value.toInt()) }, onClick = f.open) }) }
        }
    }
    }
    if (lookSheet) KitSheet("Needs a look", Tint.API, Icons.Rounded.PriorityHigh, { lookSheet = false }, subtitle = if (attention.size == 1) "1 thing" else "${attention.size} things") { close ->
        Group {
            attention.forEach { a ->
                row {
                    Row(
                        Modifier.fillMaxWidth().clickable { close { a.onClick() } }.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TintTile(a.icon, a.tint, 38.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                            Text(a.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        WarnTag(a.badge)
                    }
                }
            }
        }
    }
    recoveryFor?.let { id -> RecoveryCodesSheet(state, id) { recoveryFor = null } }
}

@Composable
fun CountBadge(n: Int) {
    Text(
        "$n", style = MaterialTheme.typography.labelMedium, color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF59E0B)).padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

/** A small amber tag for something that needs a look: "Low", "Soon", "Weak". */
@Composable
fun WarnTag(text: String) {
    val dark = isDark()
    Text(
        text, style = MaterialTheme.typography.labelMedium, maxLines = 1,
        color = if (dark) Color(0xFFFBBF5A) else Color(0xFF9A5B00),
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (dark) Color(0xFF3A2C0E) else Color(0xFFFDF2DD)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/**
 * The card at the top of Home: all good and where the vault is kept. When something needs a look,
 * the list right below says what, so the card only says how the vault is kept, in calm colours.
 */
@Composable
private fun StatusCard(state: AppState, problems: Int) {
    val sync by state.sync.state.collectAsState()
    val theme = state.settings.state.collectAsState().value.theme
    val account by state.account.state.collectAsState()
    val (head, tail) = when (val s = sync) {
        // The day and the time, in this device's own clock.
        is SyncState.Synced -> "Synced ${com.arkhins.akashic.platform.localStamp(s.at)}" to "Encrypted end to end"
        SyncState.Working -> "Syncing now" to "Encrypted end to end"
        is SyncState.Failed -> "Sync didn't finish" to "Your vault is safe on this device"
        is SyncState.OtherVault -> "Another vault is in the cloud" to "Open Account to choose"
        SyncState.Off -> (if (account is AccountState.SignedIn) "Sync starts in a moment" else "On this device") to "Encrypted"
    }
    val good = problems == 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(com.arkhins.akashic.ui.theme.heroGradient(theme)))
            .clickable { state.push(Screen.Account) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(if (good) Icons.Rounded.CheckCircle else Icons.Rounded.Lock, null, Modifier.size(26.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(if (good) "Everything looks good" else head, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = Color.White)
            Text(if (good) "$head · ${tail.replaceFirstChar { it.lowercase() }}" else tail, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.86f))
        }
    }
}

// ---- Vault ----

@Composable
fun VaultTab(state: AppState) {
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var recoveryFor by remember { mutableStateOf<String?>(null) }
    val counts = rememberCounts(state)
    val everything = rememberEverything(state) { recoveryFor = it }
    val results = remember(everything, query) { everything.matching(query) }
    val settings by state.settings.state.collectAsState()
    val total = rememberTotal(state)
    val peeks = rememberPeeks(state)

    PullRefresh(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(bottom = 112.dp),
        ) {
            item {
                PageHeader("Vault", subtitle = if (total == 1) "1 thing" else "$total things") {}
            }
            item {
                SearchRow(query, "Search, or paste a key", { query = it }) {
                    SearchSquare(Icons.Rounded.SwapHoriz, "Encode and decode", tint = Tint.API) { state.push(Screen.Codec) }
                    SearchSquare(Icons.Rounded.Add, "Add", main = true) { showAdd = true }
                }
            }
            if (query.isNotBlank()) {
                if (results.isEmpty()) item { EmptyState(Icons.Rounded.Search, "Nothing found", "Nothing in the vault matches \"${query.trim()}\".") }
                else foundByKind(state, results)
            } else {
                // Each section as a bento: the kind you open most is the big tile, with one useful line.
                val opens = settings.kindOpens
                item { LayerHeader(Icons.Rounded.Lock, Tint.LOGIN, "Sign-ins") }
                item { KindBento(state, listOf(Category.PASSWORDS, Category.CODES, Category.RECOVERY, Category.PASSCODES), counts, opens, peeks) }
                if (settings.keeps(VaultSection.MONEY)) {
                    item { LayerHeader(Icons.Rounded.AccountBalanceWallet, Tint.CARD, "Money") }
                    item { KindBento(state, listOf(Category.CARDS, Category.BANKS, Category.UPI), counts, opens, peeks) }
                }
                // Your own papers and your vehicles, each a section that can be turned off on its own.
                val personal = listOfNotNull(
                    Category.CONTACTS.takeIf { settings.keeps(VaultSection.CONTACTS) },
                    Category.IDS.takeIf { settings.keeps(VaultSection.IDS) }, Category.VEHICLES.takeIf { settings.keeps(VaultSection.VEHICLES) },
                )
                if (personal.isNotEmpty()) {
                    item { LayerHeader(Icons.Rounded.Badge, Tint.ID, "Personal") }
                    item { KindBento(state, personal, counts, opens, peeks) }
                    if (settings.keeps(VaultSection.CONTACTS)) item { YggdrasilBar(state) }
                }
                // Projects, env files, keys and keystores as a bento; every service as a small square under them.
                if (settings.keeps(VaultSection.DEV)) {
                    item { LayerHeader(Icons.Rounded.Code, Tint.API, "Developer") }
                    item { KindBento(state, listOf(Category.PROJECTS, Category.ENV, Category.API, Category.KEYSTORES), counts, opens, peeks) }
                    item { LayerHeader(Icons.Rounded.Cloud, Tint.CLOUD, "Services") }
                    item { KindSquares(state, SERVICE_CATEGORIES, counts) }
                }
                item {
                    Group(Modifier.padding(top = 14.dp)) {
                        row { LinkRow(Icons.Rounded.Tune, Tint.NEUTRAL, "What Akashic keeps", "Turn sections on or off") { state.push(Screen.Keep) } }
                    }
                }
            }
        }
    }
    if (showAdd) AddAnythingSheet(state) { showAdd = false }
    recoveryFor?.let { id -> RecoveryCodesSheet(state, id) { recoveryFor = null } }
}

/** Everything that can be added, each in its kind's colour. */
@Composable
fun AddAnythingSheet(state: AppState, onDismiss: () -> Unit) {
    val settings by state.settings.state.collectAsState()
    KitSheet("Add to the vault", Tint.CODE, Icons.Rounded.Add, onDismiss) { close ->
        fun go(s: Screen) = close { state.push(s) }
        val money = settings.keeps(VaultSection.MONEY)
        val first = listOfNotNull(
            GridTile(Icons.Rounded.QrCodeScanner, Tint.CODE, "2FA code", "Scan a QR or type the key") {
                go(if (state.platform.qrScanner != null) Screen.Scanner else Screen.AddManual)
            },
            GridTile(Icons.Rounded.Key, Tint.LOGIN, "Login", "A site and its password") { go(Screen.LoginEdit(null)) },
            GridTile(Icons.Rounded.Support, Tint.RECOVERY, "Recovery codes", "For one of your 2FA codes") { close { state.open(Category.RECOVERY) } },
            GridTile(Icons.Rounded.CreditCard, Tint.CARD, "Card", "Credit, debit or prepaid") { go(Screen.CardEdit(null)) }.takeIf { money },
            GridTile(Icons.Rounded.AccountBalance, Tint.BANK, "Bank account", "Number, IFSC and contacts") { go(Screen.BankEdit(null)) }.takeIf { money },
            GridTile(Icons.Rounded.CurrencyRupee, Tint.UPI, "UPI app", "Google Pay, PhonePe, Paytm") { go(Screen.UpiEdit(null)) }.takeIf { money },
            GridTile(Icons.Rounded.Dialpad, Tint.PASSCODE, "Passcode", "The PIN an app or site asks for") { go(Screen.PasscodeEdit(null)) },
            GridTile(Icons.Rounded.Badge, Tint.ID, "Personal ID", "Aadhaar, PAN, licence…") { go(Screen.IdEdit(null)) }.takeIf { settings.keeps(VaultSection.IDS) },
            GridTile(Icons.Rounded.DirectionsCar, Tint.VEHICLE, "Vehicle", "RC, insurance, PUC") { go(Screen.VehicleEdit(null)) }.takeIf { settings.keeps(VaultSection.VEHICLES) },
            GridTile(Icons.Rounded.Contacts, Tint.CONTACT, "Contact", "A number, email, birthday") { go(Screen.ContactEdit(null)) }.takeIf { settings.keeps(VaultSection.CONTACTS) },
        )
        TileGrid(first + if (settings.keeps(VaultSection.DEV)) addTiles(state, "", close) else emptyList())
    }
}

// ---- one category's page ----

@Composable
fun CategoryScreen(state: AppState, kind: String, startFilter: String) {
    val cat = Category.of(kind)
    var query by androidx.compose.runtime.saveable.rememberSaveable(kind) { mutableStateOf("") }
    var filter by androidx.compose.runtime.saveable.rememberSaveable(kind) { mutableStateOf(startFilter) }
    var showAdd by remember(kind) { mutableStateOf(false) }
    var leakCheck by remember { mutableStateOf(false) }
    var recoveryFor by remember { mutableStateOf<String?>(null) }
    val counts = rememberCounts(state)
    val n = counts[cat] ?: 0
    val settings by state.settings.state.collectAsState()
    val rows = cat.id in settings.listRows
    // Worked out here, once, so the list itself can be lazy.
    val passwords = if (cat == Category.PASSWORDS) rememberPasswordPage(state, query, filter) else null
    val contactPage = if (cat == Category.CONTACTS) rememberContactPage(state, query, filter) else null

    PullRefresh(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentPadding = PaddingValues(bottom = 112.dp)) {
            item {
                PageHeader(cat.title, onBack = { state.pop() }, subtitle = cat.count(n)) { BigTintIcon(cat.icon, cat.tint) }
            }
            if (n > 0) item {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(end = 10.dp)) { SearchField(query, "Search ${cat.many}", { query = it }, Modifier) }
                    ListViewToggle(rows) {
                        state.settings.update { s -> s.copy(listRows = if (rows) s.listRows - cat.id else s.listRows + cat.id) }
                    }
                    if (cat == Category.PASSWORDS) {
                        Spacer(Modifier.width(8.dp))
                        com.arkhins.akashic.ui.components.ToolbarAction(androidx.compose.material.icons.Icons.Rounded.Policy, "Check for leaks") { leakCheck = true }
                    }
                    if (cat == Category.IDS || cat == Category.VEHICLES) {
                        Spacer(Modifier.width(8.dp))
                        com.arkhins.akashic.ui.components.ToolbarAction(androidx.compose.material.icons.Icons.Rounded.Print, "A4 copies") { state.push(Screen.PrintIds()) }
                    }
                }
            }
            when (cat) {
                Category.PASSWORDS -> passwordList(state, passwords!!, filter, rows) { filter = it }
                Category.RECOVERY -> recoveryList(state, query, rows) { recoveryFor = it }
                Category.CARDS -> cardList(state, query, rows)
                Category.BANKS -> bankList(state, query, rows)
                Category.UPI -> upiList(state, query, rows)
                Category.PASSCODES -> passcodeList(state, query, rows)
                Category.IDS -> idList(state, query, rows, filter) { filter = it }
                Category.VEHICLES -> vehicleList(state, query, rows)
                Category.CONTACTS -> contactList(state, contactPage!!, query, filter) { filter = it }
                Category.API -> apiList(state, query, filter, rows) { filter = it }
                Category.ENV -> envList(state, query, rows)
                Category.KEYSTORES -> keystoreList(state, query, rows)
                Category.PROJECTS -> projectList(state, query, rows)
                Category.CLOUD -> cloudList(state, query, filter, rows, Service.entries.toSet() - OWN_CARDS) { filter = it }
                Category.GITHUB -> cloudList(state, query, "", rows, setOf(Service.GITHUB)) {}
                Category.VERCEL -> cloudList(state, query, "", rows, setOf(Service.VERCEL)) {}
                Category.FIREBASE -> cloudList(state, query, "", rows, setOf(Service.FIREBASE)) {}
                Category.WINDOWS -> cloudList(state, query, "", rows, setOf(Service.WINDOWS)) {}
                Category.SUPABASE -> cloudList(state, query, "", rows, setOf(Service.SUPABASE)) {}
                Category.NEON -> cloudList(state, query, "", rows, setOf(Service.NEON)) {}
                Category.CLOUDFLARE -> cloudList(state, query, "", rows, setOf(Service.CLOUDFLARE)) {}
                Category.NETLIFY -> cloudList(state, query, "", rows, setOf(Service.NETLIFY)) {}
                Category.AWS -> cloudList(state, query, "", rows, setOf(Service.AWS)) {}
                Category.CODES -> {}
            }
        }
        if (cat != Category.RECOVERY) AddFab("Add", Modifier.align(Alignment.BottomEnd)) {
            when (cat) {
                Category.ENV -> state.push(Screen.EnvEdit(null, "env"))
                Category.PROJECTS -> state.push(Screen.ProjectEdit(null))
                Category.CARDS -> state.push(Screen.CardEdit(null))
                Category.BANKS -> state.push(Screen.BankEdit(null))
                Category.UPI -> state.push(Screen.UpiEdit(null))
                Category.PASSCODES -> state.push(Screen.PasscodeEdit(null))
                Category.IDS -> state.push(Screen.IdEdit(null, filter))
                Category.VEHICLES -> state.push(Screen.VehicleEdit(null))
                Category.CONTACTS -> state.push(Screen.ContactEdit(null))
                Category.WINDOWS -> state.push(Screen.EnvEdit(null, Service.WINDOWS.id))
                Category.CLOUD -> state.push(Screen.EnvEdit(null, Service.OTHER.id))
                else -> showAdd = true
            }
        }
    }
    if (showAdd) CategoryAddSheet(state, cat) { showAdd = false }
    if (leakCheck) LeakCheckSheet(state, { leakCheck = false }) { filter = "leaked" }
    recoveryFor?.let { id -> RecoveryCodesSheet(state, id) { recoveryFor = null } }
}

@Composable
private fun CategoryAddSheet(state: AppState, cat: Category, onDismiss: () -> Unit) {
    KitSheet("Add ${cat.one}", cat.tint, Icons.Rounded.Add, onDismiss) { close ->
        fun go(s: Screen) = close { state.push(s) }
        fun set(kind: Service) = go(Screen.EnvEdit(null, kind.id))
        val tiles = when (cat) {
            Category.PASSWORDS -> listOf(
                GridTile(Icons.Rounded.Edit, Tint.LOGIN, "New login", "Type it in or make a strong one") { go(Screen.LoginEdit(null)) },
                GridTile(Icons.Rounded.Download, Tint.LOGIN, "Import", "From Chrome, Bitwarden or Firefox") { go(Screen.ImportLogins) },
            )
            Category.API -> listOf(
                GridTile(Icons.Rounded.VpnKey, Tint.API, "API key", "OpenAI, Stripe, Maps…") { go(Screen.ApiKeyEdit(null)) },
                GridTile(Icons.Rounded.Token, Tint.API, "Token", "GitHub, npm, Vercel, Expo…") { go(Screen.ApiKeyEdit(null, kind = "token")) },
            )
            Category.KEYSTORES -> listOf(
                GridTile(Icons.Rounded.VerifiedUser, Tint.KEYSTORE, "Keystore", "Add a file or make a new key") { go(Screen.KeystoreAdd()) },
                GridTile(Brands.Apple, Tint.KEYSTORE, "Apple", ".p12, .p8 or a profile") { go(Screen.KeystoreAdd(use = SigningFiles.APPLE)) },
                GridTile(Brands.Windows, Tint.KEYSTORE, "Windows", "A .pfx certificate") { go(Screen.KeystoreAdd(use = SigningFiles.WINDOWS)) },
            )
            Category.GITHUB -> listOf(
                GridTile(Service.GITHUB.icon(), Tint.CLOUD, "A repo's secrets", "Actions secrets and variables") { set(Service.GITHUB) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From GitHub", "Bring in your repos") { go(Screen.GitHubImport) },
            )
            Category.VERCEL -> listOf(
                GridTile(Service.VERCEL.icon(), Tint.CLOUD, "A project's env vars", "Per environment") { set(Service.VERCEL) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From Vercel", "Your Vercel projects") { go(Screen.Vercel) },
            )
            Category.FIREBASE -> listOf(
                GridTile(Service.FIREBASE.icon(), Tint.CLOUD, "A project's config", "Web config and server secrets") { set(Service.FIREBASE) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From Firebase", "Your Firebase projects") { go(Screen.Firebase) },
            )
            Category.SUPABASE -> listOf(
                GridTile(Service.SUPABASE.icon(), Tint.CLOUD, "A project's keys", "Keys and the database password") { set(Service.SUPABASE) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From Supabase", "Your Supabase projects") { go(Screen.Supabase) },
            )
            Category.NEON -> listOf(
                GridTile(Service.NEON.icon(), Tint.CLOUD, "A branch's connection", "The database URL and its parts") { set(Service.NEON) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From Neon", "Your Neon projects") { go(Screen.Neon) },
            )
            Category.CLOUDFLARE -> listOf(
                GridTile(Service.CLOUDFLARE.icon(), Tint.CLOUD, "A project's values", "Pages or Worker variables") { set(Service.CLOUDFLARE) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From Cloudflare", "Your Pages projects and Workers") { go(Screen.Cloudflare) },
            )
            Category.NETLIFY -> listOf(
                GridTile(Service.NETLIFY.icon(), Tint.CLOUD, "A site's env vars", "Per deploy context") { set(Service.NETLIFY) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From Netlify", "Your Netlify sites") { go(Screen.Netlify) },
            )
            Category.AWS -> listOf(
                GridTile(Service.AWS.icon(), Tint.CLOUD, "AWS values", "Typed or pasted") { set(Service.AWS) },
                GridTile(Icons.Rounded.Download, Tint.CLOUD, "From AWS", "Secrets, parameters, functions, buckets") { go(Screen.Aws) },
            )
            else -> emptyList()
        }
        TileGrid(tiles)
    }
}

/** Filter chips that scroll sideways. */
@Composable
fun FilterChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (id, label) -> Chip(label, selected = selected == id, onClick = { onSelect(id) }) }
    }
}

private fun LazyListScope.empty(cat: Category, query: String, body: String) {
    item {
        if (query.isNotBlank()) EmptyState(Icons.Rounded.Search, "Nothing found", "No ${cat.one} matches \"${query.trim()}\".")
        else EmptyState(cat.icon, "No ${cat.many} yet", body)
    }
}

/** The Passwords page's list, worked out once per change; [passwordList] draws it lazily. */
private class PasswordPage(
    val any: Boolean,
    /** A leak check has found something, so the list can be narrowed to it. */
    val leaks: Boolean,
    val empty: String?,
    /** Groups in order: a heading (a letter, or "Today") and its entries. */
    val groups: List<Pair<String?, List<VaultEntry>>>,
    val sortShort: String,
)

@Composable
private fun rememberPasswordPage(state: AppState, query: String, filter: String): PasswordPage {
    val logins by state.vault.logins.collectAsState()
    val settings by state.settings.state.collectAsState()
    val prefs by state.vault.prefs.collectAsState()
    val rows = Category.PASSWORDS.id in settings.listRows
    val sort = LoginSort.of(settings.loginsSort)
    return remember(logins, query, filter, sort, rows, prefs.leaked) {
        val leaked = com.arkhins.akashic.vault.LeakCheck.standing(logins, prefs.leaked).keys
        val reused = PasswordHealth.reused(logins)
        val weak = logins.filter { PasswordHealth.isWeak(it.password) }.map { it.id }.toSet()
        val q = query.trim()
        val shown = logins.filter { l ->
            (q.isEmpty() || l.title.contains(q, true) || l.username.contains(q, true) || l.host().contains(q, true)) &&
                when (filter) {
                    "2fa" -> l.totp.isNotBlank()
                    "weak" -> l.id in weak
                    "reused" -> l.id in reused
                    "leaked" -> l.id in leaked
                    else -> true
                }
        }
        fun warnOf(l: LoginItem) = when { l.id in leaked -> "Leaked"; l.id in weak -> "Weak"; l.id in reused -> "Reused"; else -> null }
        fun entry(s: Site): VaultEntry {
            val one = s.logins.singleOrNull()
            val shownIcon = s.logins.firstOrNull { it.iconId.isNotBlank() } ?: s.logins.first()
            val web = s.places.firstOrNull { it != "Android app" }
            return VaultEntry(
                title = s.title,
                line = if (one != null) listOf(one.username, web.orEmpty()).filter { it.isNotBlank() && it != s.title }.joinToString(" · ") else "${s.logins.size} accounts",
                tags = listOfNotNull(
                    EntryTag("2FA", Tint.CODE).takeIf { s.logins.any { l -> l.totp.isNotBlank() } },
                    EntryTag("Passkey", Tint.LOGIN).takeIf { s.logins.any { l -> l.passkey } },
                ),
                warn = s.logins.mapNotNull(::warnOf).let { w -> w.firstOrNull { it == "Leaked" } ?: w.firstOrNull { it == "Weak" } ?: w.firstOrNull() },
                logo = { ItemLogo(state, shownIcon.iconId, web ?: s.title, Category.PASSWORDS, it.value.toInt()) },
                onClick = { state.push(if (one != null) Screen.LoginDetail(one.id) else Screen.Site(s.key)) },
            )
        }
        // By a time, every login stands alone: the site it belongs to would hide which one is new.
        fun alone(l: LoginItem, now: Long) = VaultEntry(
            title = l.title,
            // A login from before times were kept has none to show.
            line = listOf(l.username, if (sort.at(l) <= 0L) "" else (if (sort == LoginSort.NEWEST) "added " else "changed ") + ago(sort.at(l), now)).filter { it.isNotBlank() }.joinToString(" · "),
            tags = listOfNotNull(EntryTag("2FA", Tint.CODE).takeIf { l.totp.isNotBlank() }, EntryTag("Passkey", Tint.LOGIN).takeIf { l.passkey }),
            warn = warnOf(l),
            logo = { ItemLogo(state, l.iconId, l.host().ifBlank { l.title }, Category.PASSWORDS, it.value.toInt()) },
            onClick = { state.push(Screen.LoginDetail(l.id)) },
        )
        val groups: List<Pair<String?, List<VaultEntry>>> = when {
            shown.isEmpty() -> emptyList()
            sort.byTime -> {
                val now = nowMillis()
                shown.sortedByDescending { sort.at(it) }.groupBy { LoginSort.bucket(sort.at(it), now) }.map { (label, list) -> label to list.map { alone(it, now) } }
            }
            else -> {
                // One entry per site, like a folder: amazon.in, amazon.com and the app are all "Amazon".
                val sites = Sites.groups(shown).let { g -> if (sort == LoginSort.ZA) g.sortedByDescending { it.title.lowercase() } else g }
                // Rows read like a phone book, by letter; tiles are one calm grid.
                if (rows) sites.groupBy { it.title.firstOrNull()?.uppercaseChar()?.takeIf(Char::isLetter) ?: '#' }.map { (letter, list) -> "$letter" to list.map(::entry) }
                else listOf(null to sites.map(::entry))
            }
        }
        val empty = when {
            logins.isEmpty() -> null
            shown.isEmpty() -> when (filter) { "weak" -> "No weak passwords."; "reused" -> "No password is used on two sites."; "leaked" -> "None of these passwords is in a known leak."; else -> "No login matches." }
            else -> null
        }
        PasswordPage(logins.isNotEmpty(), leaked.isNotEmpty() || filter == "leaked", empty, groups, sort.short)
    }
}

private fun LazyListScope.passwordList(state: AppState, page: PasswordPage, filter: String, rows: Boolean, onFilter: (String) -> Unit) {
    item(key = "pw-head") {
        var showSort by remember { mutableStateOf(false) }
        Column {
            if (page.any) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { FilterChips(listOfNotNull("" to "All", ("leaked" to "Leaked").takeIf { page.leaks }, "2fa" to "With 2FA", "weak" to "Weak", "reused" to "Reused"), filter, onFilter) }
                Box(Modifier.padding(end = 16.dp, bottom = 10.dp)) { SortButton(page.sortShort) { showSort = true } }
            }
            when {
                !page.any -> EmptyState(Category.PASSWORDS.icon, "No logins yet", "Add one, or import from a browser.")
                page.empty != null -> EmptyState(Icons.Rounded.CheckCircle, "Nothing here", page.empty)
            }
        }
        if (showSort) LoginSortSheet(state) { showSort = false }
    }
    page.groups.forEachIndexed { g, (label, entries) ->
        if (label != null) item(key = "pw-label-$g-$label") {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 26.dp, top = 12.dp, bottom = 6.dp).sinkAway())
        }
        vaultEntries(entries, rows, "pw-$g-${label.orEmpty()}")
    }
}

@Composable
fun MiniTag(text: String, tint: Tint) {
    Text(
        text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = tint.ink, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(tint.soft).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

private fun LazyListScope.recoveryList(state: AppState, query: String, rows: Boolean, onOpen: (String) -> Unit) {
    item {
        val codes by state.vault.entries.collectAsState()
        val match: (OtpEntry) -> Boolean = { query.isBlank() || it.title.contains(query.trim(), true) || it.account.contains(query.trim(), true) }
        val with = codes.filter { it.backupCodes.isNotEmpty() && match(it) }.sortedBy { it.title.lowercase() }
        val without = codes.filter { it.backupCodes.isEmpty() && match(it) }.sortedBy { it.title.lowercase() }
        fun entry(e: OtpEntry) = VaultEntry(
            title = e.title,
            line = e.backupSummary() ?: e.account,
            tags = listOfNotNull(EntryTag("Add codes", Tint.RECOVERY).takeIf { e.backupCodes.isEmpty() }),
            warn = when { e.backupCodes.isEmpty() -> null; e.backupLeft == 0 -> "Used up"; e.backupLeft <= 2 -> "Low"; else -> null },
            logo = { ItemLogo(state, e.iconId, e.issuer.ifBlank { e.title }, Category.RECOVERY, it.value.toInt()) },
            onClick = { onOpen(e.id) },
        )
        Column {
            if (codes.isEmpty()) {
                EmptyState(Category.RECOVERY.icon, "Add a 2FA code first", "Recovery codes are kept with an account's 2FA code.")
                return@Column
            }
            if (with.isNotEmpty()) VaultEntries(with.map(::entry), rows)
            else if (query.isBlank()) EmptyState(Category.RECOVERY.icon, "No recovery codes yet", "Save the one-time codes a site gave you with its account below.")
            if (without.isNotEmpty()) {
                Section("Accounts without recovery codes")
                VaultEntries(without.map(::entry), rows)
            }
        }
    }
}

private fun LazyListScope.apiList(state: AppState, query: String, filter: String, rows: Boolean, onFilter: (String) -> Unit) {
    item {
        val keys by state.vault.apiKeys.collectAsState()
        val now = remember { nowMillis() }
        val shown = keys.filter { a ->
            (query.isBlank() || a.title.contains(query.trim(), true) || a.service.contains(query.trim(), true)) &&
                when (filter) {
                    "keys" -> !a.isToken
                    "tokens" -> a.isToken
                    "expiring" -> a.expiryLine(now)?.second?.let { it != Expiry.OK } == true
                    else -> true
                }
        }.sortedBy { it.title.lowercase() }
        Column {
            if (keys.isNotEmpty()) FilterChips(listOf("" to "All", "keys" to "API keys", "tokens" to "Tokens", "expiring" to "Expiring"), filter, onFilter)
            if (shown.isEmpty()) {
                if (keys.isEmpty()) EmptyState(Category.API.icon, "No API keys yet", "Keys and tokens, with their service and expiry.")
                else EmptyState(Icons.Rounded.Search, "Nothing here", "No key matches.")
            }
            fun entry(a: com.arkhins.akashic.vault.ApiKeyItem, grouped: Boolean): VaultEntry {
                val expiry = a.expiryLine(now)?.second
                return VaultEntry(
                    title = a.title,
                    // Under its provider's heading the line tells the keys apart; elsewhere it names the service.
                    line = listOf(if (grouped) "" else a.service.takeIf { it != a.title } ?: "", maskKey(a.key)).filter { it.isNotBlank() }.joinToString(" · "),
                    tags = listOfNotNull(EntryTag(a.kindLabel, Tint.API), a.typeTag?.let { EntryTag(it, Tint.API) }, a.scope.takeIf { it.isNotBlank() }?.let { EntryTag(it, Tint.API) }),
                    warn = when (expiry) { Expiry.EXPIRED -> "Expired"; Expiry.SOON -> "Expires soon"; else -> null },
                    // A row shows one tag, so Classic or Fine-grained goes in its line.
                    rowLine = listOf(if (grouped) "" else a.service.takeIf { it != a.title } ?: "", a.typeTag.orEmpty(), maskKey(a.key)).filter { it.isNotBlank() }.joinToString(" · "),
                    logo = { ItemIcon(state, a.iconId, a.service.ifBlank { a.title }, it, tint = Tint.API) },
                    onClick = { state.push(Screen.ApiKeyView(a.id)) },
                )
            }
            // A provider with two or more keys gets its own heading ("Anthropic · 2"); the rest stay together below.
            val families = shown.groupBy { it.family().lowercase() }.values.filter { g -> g.size > 1 && g.first().family().isNotBlank() }
            if (families.isEmpty()) VaultEntries(shown.map { entry(it, false) }, rows)
            else {
                val inGroups = families.flatten().map { it.id }.toSet()
                families.sortedBy { it.first().family().lowercase() }.forEach { g ->
                    Section("${g.first().family()} · ${g.size}")
                    VaultEntries(g.map { entry(it, true) }, rows)
                }
                val rest = shown.filter { it.id !in inGroups }
                if (rest.isNotEmpty()) {
                    Section("Other ${if (filter == "tokens") "tokens" else "keys"}")
                    VaultEntries(rest.map { entry(it, false) }, rows)
                }
            }
        }
    }
}

private fun LazyListScope.envList(state: AppState, query: String, rows: Boolean) {
    item {
        val envs by state.vault.envFiles.collectAsState()
        val files = envs.filter { it.serviceKind == Service.ENV && (query.isBlank() || it.project.contains(query.trim(), true) || it.environment.contains(query.trim(), true)) }
        // A local.properties and a .env of the same project are separate files, so separate entries.
        val byProject = files.groupBy { Triple(it.envFormat, com.arkhins.akashic.dev.EnvFormats.customName(it).lowercase(), it.project) }.entries
            .sortedWith(compareBy({ it.key.third.lowercase() }, { it.key.first.ordinal }, { it.key.second }))
        Column {
            if (byProject.isEmpty()) {
                if (envs.none { it.serviceKind == Service.ENV }) EmptyState(Category.ENV.icon, "No config files yet", "Paste a .env, local.properties or .xcconfig to keep its values.")
                else EmptyState(Icons.Rounded.Search, "Nothing found", "No config file matches.")
            }
            VaultEntries(byProject.map { (key, unsorted) ->
                val (format, _, project) = key
                val list = unsorted.sortedBy { it.environment }
                val label = list.first().fileLabel
                val keys = list.sumOf { it.entries.size }
                VaultEntry(
                    title = project.ifBlank { "No project" },
                    line = (if (label == EnvFormat.DOTENV.label) "" else "$label · ") + "${list.size} ${if (list.size == 1) "environment" else "environments"} · $keys ${if (keys == 1) "key" else "keys"}",
                    // Each environment opens straight from its tag.
                    tags = list.map { f -> EntryTag(f.environment.ifBlank { "default" }, Tint.ENV) { state.push(Screen.EnvView(f.id)) } },
                    logo = { ItemIcon(state, list.firstOrNull { f -> f.iconId.isNotEmpty() }?.iconId ?: "", project, it, format.icon(), Tint.ENV) },
                    onClick = { state.push(Screen.EnvView(list.first().id)) },
                )
            }, rows)
        }
    }
}

private fun LazyListScope.keystoreList(state: AppState, query: String, rows: Boolean) {
    item {
        val stores by state.vault.keystores.collectAsState()
        val now = remember { nowMillis() }
        val shown = stores.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.fileName.contains(query.trim(), true) }.sortedBy { it.name.lowercase() }
        Column {
            if (shown.isEmpty()) {
                if (stores.isEmpty()) EmptyState(Category.KEYSTORES.icon, "No signing files yet", "Add a keystore, a .p12 or .pfx certificate, a .p8 key or a profile, or make a signing key.")
                else EmptyState(Icons.Rounded.Search, "Nothing found", "No signing file matches.")
            }
            VaultEntries(shown.map { ks ->
                val expiry = ks.expiryLine(now)
                VaultEntry(
                    title = ks.name,
                    line = listOfNotNull(ks.summary(), expiry?.first?.takeIf { expiry.second == Expiry.OK }).joinToString(" · "),
                    warn = when (expiry?.second) { Expiry.EXPIRED -> "Expired"; Expiry.SOON -> "Expires soon"; else -> null },
                    logo = { ItemIcon(state, ks.iconId, ks.name, it, ks.symbol(), Tint.KEYSTORE) },
                    onClick = { state.push(Screen.KeystoreView(ks.id)) },
                )
            }, rows)
        }
    }
}

private fun LazyListScope.projectList(state: AppState, query: String, rows: Boolean) {
    item {
        val projects by state.vault.projects.collectAsState()
        val envs by state.vault.envFiles.collectAsState()
        val stores by state.vault.keystores.collectAsState()
        val keys by state.vault.apiKeys.collectAsState()
        val shown = projects.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.allRepos.any { r -> r.contains(query.trim(), true) } }.sortedBy { it.name.lowercase() }
        val problems = remember(projects, envs) { projects.associate { p -> p.id to envs.filter { it.projectId == p.id }.let { sets -> keyGrids(KeyMap.forProject(p, sets), sets).sumOf { (_, g) -> g.rows.count(g::needsLook) } } } }
        Column {
            if (shown.isEmpty()) {
                if (projects.isEmpty()) EmptyState(Category.PROJECTS.icon, "No projects yet", "A project holds a repo's configs, keys and keystores.")
                else EmptyState(Icons.Rounded.Search, "Nothing found", "No project matches.")
            }
            VaultEntries(shown.map { p ->
                val tree = com.arkhins.akashic.dev.ProjectTrees.build(p, envs, stores, keys)
                val bad = problems[p.id] ?: 0
                VaultEntry(
                    title = p.name,
                    line = when (tree.apps.size) { 0 -> "No apps yet"; 1 -> "1 app"; else -> "${tree.apps.size} apps" },
                    tags = tree.apps.map { a -> EntryTag(a.name, Tint.PROJECT) { state.push(Screen.RepoView(p.id, a.id)) } } +
                        listOfNotNull(tree.shared.count.takeIf { it > 0 }?.let { EntryTag("Shared · $it", Tint.NEUTRAL) }),
                    warn = bad.takeIf { it > 0 }?.let { if (it == 1) "1 to check" else "$it to check" },
                    logo = { ItemIcon(state, p.iconId, p.name, it, Icons.Rounded.Folder, Tint.PROJECT) },
                    onClick = { state.push(Screen.ProjectView(p.id)) },
                )
            }, rows)
        }
    }
}

private fun LazyListScope.cloudList(state: AppState, query: String, filter: String, rows: Boolean, only: Set<Service>, onFilter: (String) -> Unit) {
    item {
        val envs by state.vault.envFiles.collectAsState()
        val live = rememberVercelProjects(state)
        val sets = envs.filter { it.serviceKind in only }
        val services = sets.map { it.serviceKind }.distinct().sortedBy { it.ordinal }
        // One card per repo, Vercel project or Firebase project; its environments sit inside it.
        val places = remember(sets, live) { cloudPlaces(sets, live.associate { it.id to it.name }) }
        val q = query.trim()
        val shown = places.filter { n ->
            (filter.isEmpty() || n.service.id == filter) &&
                (q.isBlank() || n.name.contains(q, true) || n.label.contains(q, true) || n.sets.any { it.project.contains(q, true) || it.scopeName().contains(q, true) })
        }
        Column {
            if (services.size > 1) FilterChips(listOf("" to "All") + services.map { it.id to sets.first { s -> s.serviceKind == it }.serviceLabel }, filter, onFilter)
            val card = categoryOf(only.first())
            // Vercel projects with nothing saved yet, so the page shows the whole account and each is a tap from its env vars.
            val unsaved = if (Service.VERCEL !in only) emptyList() else live.filter { p ->
                sets.none { s -> s.serviceKind == Service.VERCEL && (s.remoteId == p.id || s.project.equals(p.name, true)) } &&
                    (q.isBlank() || p.name.contains(q, true))
            }
            if (shown.isEmpty() && unsaved.isEmpty()) {
                if (sets.isEmpty()) EmptyState(card.icon, "No ${card.many} yet", card.blurb + ".")
                else EmptyState(Icons.Rounded.Search, "Nothing found", "No ${card.one} matches.")
            }
            CloudPlaces(state, shown, detailed = !rows, grouped = filter.isEmpty() && services.size > 1)
            if (unsaved.isNotEmpty()) {
                LayerHeader(Service.VERCEL.icon(), Tint.CLOUD, "On Vercel", "nothing saved here yet")
                Group {
                    unsaved.forEach { p -> row { LinkRow(Service.VERCEL.icon(), Tint.CLOUD, p.name, p.framework.ifBlank { "Vercel project" }) { state.push(Screen.VercelProjectView(p.id, p.name)) } } }
                }
            }
            // The account's own pages, one tap away: every repo, or every Vercel project.
            if (only == setOf(Service.GITHUB)) Group(Modifier.padding(top = 8.dp)) {
                row { LinkRow(Service.GITHUB.icon(), Tint.CLOUD, "Your GitHub repos", "Every repo of the account, and which project holds it") { state.push(Screen.GitHubRepos) } }
            }
            if (only == setOf(Service.FIREBASE)) Group(Modifier.padding(top = 8.dp)) {
                row { LinkRow(Service.FIREBASE.icon(), Tint.CLOUD, "Your Firebase projects", "Every project the Google account can see, and its apps") { state.push(Screen.Firebase) } }
            }
            if (only == setOf(Service.SUPABASE)) Group(Modifier.padding(top = 8.dp)) {
                row { LinkRow(Service.SUPABASE.icon(), Tint.CLOUD, "Your Supabase projects", "Every project of the account, with its keys and tables") { state.push(Screen.Supabase) } }
            }
            if (only == setOf(Service.NEON)) Group(Modifier.padding(top = 8.dp)) {
                row { LinkRow(Service.NEON.icon(), Tint.CLOUD, "Your Neon projects", "Every project of the account, with its branches") { state.push(Screen.Neon) } }
            }
            if (only == setOf(Service.CLOUDFLARE)) Group(Modifier.padding(top = 8.dp)) {
                row { LinkRow(Service.CLOUDFLARE.icon(), Tint.CLOUD, "Your Cloudflare account", "Domains, Pages, Workers and storage") { state.push(Screen.Cloudflare) } }
            }
            if (only == setOf(Service.AWS)) Group(Modifier.padding(top = 8.dp)) {
                row { LinkRow(Service.AWS.icon(), Tint.CLOUD, "Your AWS account", "Keys, secrets, functions, buckets, email and domains") { state.push(Screen.Aws) } }
            }
            if (only == setOf(Service.NETLIFY)) Group(Modifier.padding(top = 8.dp)) {
                row { LinkRow(Service.NETLIFY.icon(), Tint.CLOUD, "Your Netlify sites", "Every site of the account, with its env vars") { state.push(Screen.Netlify) } }
            }
        }
    }
}

/** A set's name for a Home row: the part that tells it apart first, the long place cut in the middle, no stray dots. */
private fun attentionTitle(set: com.arkhins.akashic.vault.EnvFile): String =
    listOf(set.scopeName(), com.arkhins.akashic.dev.Cut.middle(set.fullName(), 26)).filter { it.isNotBlank() }.distinct().joinToString(" · ")

/**
 * Home's first tiles: what needs a look (a few lines, all of them in a pull-up), the check-up,
 * sync and the last backup.
 */
@Composable
private fun TodayTiles(state: AppState, attention: List<Attention>, onLook: () -> Unit) {
    val settings by state.settings.state.collectAsState()
    val account by state.account.state.collectAsState()
    val sets by state.vault.envFiles.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    val stores by state.vault.keystores.collectAsState()
    val issues = remember(sets, keys, stores, settings.ignoredChecks) {
        com.arkhins.akashic.dev.Checkup.run(sets, keys, stores, emptyList())
            .count { it.level != com.arkhins.akashic.dev.Level.INFO && it.id !in settings.ignoredChecks }
    }
    val on = account is com.arkhins.akashic.sync.AccountState.SignedIn
    val backedUp = settings.lastBackupAt > 0
    BentoGroup(listOf(
        if (attention.isEmpty()) Bento(Icons.Rounded.CheckCircle, Tint.ENV, "All good", line = "Nothing needs a look") {}
        else Bento(Icons.Rounded.PriorityHigh, Tint.API, "Needs a look", "${attention.size}",
            dots = attention.take(3).map { a -> a.tint to a.title }, onClick = onLook),
        Bento(Icons.Rounded.FactCheck, Tint.CODE, "Check-up", if (issues == 0) "0" else "$issues", if (issues == 0) "Nothing to fix" else "To look at",
            figureTint = if (issues == 0) Tint.ENV else Tint.DANGER) { state.push(Screen.Checkup) },
        Bento(Icons.Rounded.CloudSync, Tint.API, "Sync", if (on) "On" else "Off", figureTint = if (on) Tint.ENV else Tint.API) { state.push(Screen.Account) },
        Bento(Icons.Rounded.Save, if (backedUp) Tint.ENV else Tint.DANGER, "Backup",
            if (backedUp) com.arkhins.akashic.keystore.formatDate(settings.lastBackupAt).substringBeforeLast(' ') else "Never") { state.push(Screen.Backup) },
    ))
}

/** The projects as tiles: the first one large with its apps and what needs a look, two beside it, the rest small. */
@Composable
private fun ProjectTiles(state: AppState, projects: List<com.arkhins.akashic.vault.ProjectItem>) {
    val envs by state.vault.envFiles.collectAsState()
    val keys by state.vault.apiKeys.collectAsState()
    val tiles = projects.map { p ->
        val tree = rememberTree(state, p.id)
        val problems = remember(p, envs) { envs.filter { it.projectId == p.id }.let { sets -> keyGrids(KeyMap.forProject(p, sets), sets).sumOf { (_, g) -> g.rows.count(g::needsLook) } } }
        val apps = tree?.apps.orEmpty()
        val held = envs.count { it.projectId == p.id } + keys.count { it.projectId == p.id }
        Bento(Icons.Rounded.Folder, Tint.PROJECT, p.name, "$held",
            listOf(when (apps.size) { 0 -> "No apps yet"; 1 -> "1 app"; else -> "${apps.size} apps" }, if (held == 1) "1 key" else "$held keys").joinToString(" · "),
            chip = if (problems > 0) Tint.DANGER to (if (problems == 1) "1 key changed" else "$problems keys changed") else null,
            picture = { s -> ItemIcon(state, p.iconId, p.name, s, Icons.Rounded.Folder, Tint.PROJECT) }) { state.push(Screen.ProjectView(p.id)) }
    }
    BentoLead(tiles.first(), tiles.drop(1).take(2))
    if (tiles.size > 3) {
        Spacer(Modifier.height(8.dp))
        BentoSquares(tiles.drop(3))
    }
}
