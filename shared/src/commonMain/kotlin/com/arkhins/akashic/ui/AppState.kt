package com.arkhins.akashic.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arkhins.akashic.otp.GoogleMigration
import com.arkhins.akashic.otp.Importer
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.otp.OtpUri
import com.arkhins.akashic.platform.PickedFile
import com.arkhins.akashic.platform.Platform
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.AddResult
import com.arkhins.akashic.vault.SettingsStore
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class Tab(val label: String) { HOME("Home"), CODES("Codes"), VAULT("Vault"), YOU("You") }

sealed interface Screen {
    /** One category's page; [kind] is a [com.arkhins.akashic.ui.screens.Category] id, [filter] a starting filter. */
    data class Category(val kind: String, val filter: String = "") : Screen
    data object Tabs : Screen
    data object Scanner : Screen
    data object AddManual : Screen
    data object Import : Screen
    /** One 2FA account: its code, big, and its recovery codes. */
    data class CodeView(val id: String) : Screen
    data class EditCode(val id: String) : Screen
    /** The camera, to read a new key for the code [id] that already has one. */
    data class ScanKey(val id: String) : Screen
    data object Appearance : Screen
    data object Security : Screen
    data object Account : Screen
    data object ChangePassword : Screen
    data object RecoveryKit : Screen
    /** What was deleted in the last 30 days. */
    data object Bin : Screen
    /** The vault as it was at earlier moments. */
    data object Points : Screen
    data class LoginDetail(val id: String) : Screen
    /** id null = new login. */
    data class LoginEdit(val id: String?, val url: String = "", val name: String = "") : Screen
    /** One site's folder: its accounts, passkeys and 2FA codes. */
    data class Site(val key: String) : Screen
    data object ImportLogins : Screen
    data class EnvView(val id: String) : Screen
    /** A whole place on one page: every app of a Firebase project, every environment of a Vercel project or repo. [ids] are its sets. */
    data class PlaceView(val ids: List<String>) : Screen
    /** id null = a new set of [kind] (a Service id), linked to [projectId] when given. */
    data class EnvEdit(
        val id: String?, val kind: String = "env", val projectId: String = "", val repo: String = "",
        /** For a new set under a parent: the Vercel project, Firebase project or app name, and an other service's name. */
        val name: String = "", val service: String = "",
        /** For a new set: the environment it starts in ("preview", "staging"…). */
        val environment: String = "",
        /** For a new .env set: the type of file it is ("properties", "xcconfig", "json"), "" for a .env. */
        val format: String = "",
        /** For a new stage of a file with a name of its own (gradle.properties): that name. */
        val fileName: String = "",
    ) : Screen
    /** A new signing file. [use] says what was asked for ("apple", "windows"), which only changes the words until a file is picked. */
    data class KeystoreAdd(val projectId: String = "", val repo: String = "", val use: String = "") : Screen
    /** A new keystore, or with [addTo] new keys inside that keystore. */
    data class KeystoreCreate(val projectId: String = "", val repo: String = "", val addTo: String = "") : Screen
    /** Bring keys into keystore [id] from another copy of its file. */
    data class KeystoreMerge(val id: String) : Screen
    data class ApiKeyView(val id: String) : Screen
    data class CardView(val id: String) : Screen
    /** id null = a new card. */
    data class CardEdit(val id: String?) : Screen
    data class BankView(val id: String) : Screen
    /** id null = a new bank account. */
    data class BankEdit(val id: String?) : Screen
    data class UpiView(val id: String) : Screen
    /** id null = a new payment app. */
    data class UpiEdit(val id: String?) : Screen
    data class PasscodeView(val id: String) : Screen
    /** One personal document: Aadhaar, PAN, a licence, a certificate. */
    data class IdView(val id: String) : Screen
    /** id null = a new document, of [kind] when given (else it asks which). */
    data class IdEdit(val id: String?, val kind: String = "") : Screen
    data class VehicleView(val id: String) : Screen
    /** id null = a new vehicle. */
    data class VehicleEdit(val id: String?) : Screen
    data class ContactView(val id: String) : Screen
    /** id null = a new contact. */
    data class ContactEdit(val id: String?) : Screen
    /** Contacts' labels, as folders. */
    data object ContactLabels : Screen
    /** Contacts settings: birthday reminders, the country code, the chat app. */
    data object ContactSettings : Screen
    /** Everything a developer keeps: projects, env files, keys, keystores and each service. */
    data object Developer : Screen
    /** Yggdrasil, the family tree; [focus] is the person to open on it ("" for you). */
    data class Yggdrasil(val focus: String = "", val find: Boolean = false) : Screen
    /** A person in the tree; id null = someone new, added to [base] as [how] (parent, spouse, child, sibling, me). */
    data class FamilyEdit(val id: String?, val base: String = "", val how: String = "") : Screen
    /** A4 copies of documents and RCs to save, share or print; [start] is the one it opened from ("" for all). */
    data class PrintIds(val start: String = "") : Screen
    /** Settings → What Akashic keeps: each section of the vault on or off. */
    data object Keep : Screen
    /** id null = a new app's passcodes. */
    data class PasscodeEdit(val id: String?) : Screen
    data class ApiKeyEdit(val id: String?, val projectId: String = "", val kind: String = "key", val repo: String = "") : Screen
    data class ProjectView(val id: String) : Screen
    /** A project drawn as a map: its apps and services, one icon per kind of thing they keep. */
    data class ProjectMap(val id: String) : Screen
    /** One app of a project, with everything placed under it. [repo] is the app's id, or a repo for its app. */
    data class RepoView(val projectId: String, val repo: String) : Screen
    /** id null = new project. */
    data class ProjectEdit(val id: String?) : Screen
    data object Backup : Screen
    /** Backup → passwords as a CSV file a browser imports. */
    data object ExportPasswords : Screen
    /** Backup → 2FA codes as QR codes or a file another authenticator imports. */
    data object ExportCodes : Screen
    data class KeystoreView(val id: String) : Screen
    /** The GitHub connection: sign in, sign out, import repos. */
    data object GitHub : Screen
    data object GitHubImport : Screen
    /** Every repo the GitHub sign-in can see, in a project or not. */
    data object GitHubRepos : Screen
    /** The Vercel connection, and the projects it reaches. */
    data object Vercel : Screen
    /** One Vercel project: its domains and deployments. */
    data class VercelProjectView(val id: String, val name: String) : Screen
    /** The Neon connection, and the projects it reaches. */
    data object Neon : Screen
    /** One Neon project: its branches and connection strings. */
    data class NeonProjectView(val id: String, val name: String) : Screen
    /** The Supabase connection, and the projects it reaches. */
    data object Supabase : Screen
    /** The Cloudflare connection: accounts, domains, Pages, Workers and storage. */
    data object Cloudflare : Screen
    /** The Netlify connection: the sites the token reaches. */
    data object Netlify : Screen
    /** The AWS connection: an account read with an access key. */
    data object Aws : Screen
    /** One list of an AWS account: its secrets, its functions, its buckets. */
    data class AwsList(val list: String, val region: String, val account: String) : Screen
    /** One thing in such a list, with all AWS says of it. */
    data class AwsRow(val list: String, val key: String, val title: String, val region: String, val account: String) : Screen
    /** An S3 bucket's files and folders under [prefix]. */
    data class AwsBucket(val bucket: String, val prefix: String, val region: String, val account: String) : Screen
    /** One Netlify site and its environment variables for each deploy context. */
    data class NetlifySite(val id: String, val name: String) : Screen
    /** One Cloudflare domain and its DNS records. */
    data class CloudflareZone(val accountId: String, val zoneId: String, val name: String) : Screen
    /** One Cloudflare Pages project and its values. */
    data class CloudflarePages(val accountId: String, val name: String) : Screen
    /** One Cloudflare Worker and its values and bindings. */
    data class CloudflareWorker(val accountId: String, val name: String) : Screen
    /** An R2 bucket's files and folders under [prefix]. */
    data class CloudflareBucket(val accountId: String, val bucket: String, val prefix: String = "") : Screen
    /** A D1 database and its tables. */
    data class CloudflareD1(val accountId: String, val id: String, val name: String) : Screen
    /** One D1 table as a grid. */
    data class CloudflareD1Table(val accountId: String, val dbId: String, val dbName: String, val table: String) : Screen
    /** A KV namespace's keys, each value a tap away. */
    data class CloudflareKv(val accountId: String, val id: String, val title: String) : Screen
    /** The Firebase connection: the projects the Google account can see. */
    data object Firebase : Screen
    /** One Firebase project, its apps and their config. */
    data class FirebaseProject(val id: String, val name: String) : Screen
    /** One Supabase project: its address, API keys and database. */
    data class SupabaseProjectView(val ref: String, val name: String) : Screen
    /** One table of a connected database, read live: its columns and first rows. [where] names the service and database. */
    data class DbTableView(val source: com.arkhins.akashic.sync.DbSource, val where: String, val schema: String, val table: String) : Screen
    /** One Supabase storage bucket, read live: its files. */
    data class DbBucketView(val ref: String, val bucket: String, val name: String, val public: Boolean) : Screen
    /** One GitHub repo, owner/name: its branches and the projects it's in. */
    data class GitHubRepoView(val fullName: String) : Screen
    /** The GitHub account's SSH, signing and GPG keys. */
    data object GitHubKeys : Screen
    /** The whole vault checked: errors and things to look at. */
    data object Checkup : Screen
    /** The checkup findings set aside, to bring back. */
    data object CheckupIgnored : Screen
    /** The keys of the sets [ids] as a map: names down, places across. [projectId] splits it by repo when it is a whole project's. */
    data class KeyMapView(val ids: List<String>, val title: String, val projectId: String = "") : Screen
    /** Where the same value lives, and what's kept apart: good to know, nothing to do. */
    data object Links : Screen
    /** What Akashic told you lately, and which alerts it may show. */
    data object Notifications : Screen
    /** Akashic as the device's autofill app. */
    data object Autofill : Screen
    /** Everything Akashic does, each with a small picture. */
    data object Guide : Screen
    /** Questions and their answers. */
    data object Faq : Screen
    /** A message to the developer. */
    data object Feedback : Screen
    /** Website icons: the choice to ask a login's own site for its icon, and what that shows the site. */
    data object WebsiteIcons : Screen
    /** The tokens each signed-in service lists, by name. */
    data object Tokens : Screen
    /** Encode and decode: base64, hex, URL, JWT and more, with a history. */
    data object Codec : Screen
    data object Motion : Screen
    /** Settings → Look → Sky time: the sky kept at one time of day. */
    data object SkyTime : Screen
}

/**
 * Holds the vault, the settings and where the user is. Made once per process, so it outlives
 * screen rotation; the vault key lives in [vault] and is wiped on lock.
 */
class AppState(val platform: Platform) {
    val vault = Vault(platform.files)
    val settings = SettingsStore(platform.files)
    /** The optional account (email sign-in with a verification email), for sync. */
    val account = com.arkhins.akashic.sync.Account(vault, platform.firebaseApp, platform.http)
    val sync = com.arkhins.akashic.sync.CloudSync(
        vault, account,
        platform.firebaseApp?.let { platform.http?.takeIf { com.arkhins.akashic.sync.CloudSync.SERVER.isNotBlank() }?.let { com.arkhins.akashic.sync.CloudStore(com.arkhins.akashic.sync.CloudSync.SERVER, it) } },
        platform.name,
        legacy = platform.firebaseApp?.let { app -> platform.http?.let { com.arkhins.akashic.sync.CloudVault(app, it) } },
    )
    /** Where zips of source code go: the user's own Google Drive or bucket first, the Akashic cloud last. */
    val zipStorage = com.arkhins.akashic.sync.ZipStorage(vault, platform.http, account, platform.googleAccess)
    /** Zips of source code, kept only in the cloud, each in the store it was put in. */
    val cloudFiles = platform.http?.let { com.arkhins.akashic.sync.CloudFiles { id -> zipStorage.storeOf(id) } }
    /** How far each running upload or download is, by its job key: bytes done, of how many. */
    val transferred = androidx.compose.runtime.mutableStateMapOf<String, Pair<Long, Long>>()

    /** Removes [zips] from wherever each is kept, in the background: a zip whose app or project went. */
    fun dropCloudFiles(zips: List<com.arkhins.akashic.vault.SourceZip>) {
        val f = cloudFiles ?: return
        if (zips.isEmpty()) return
        appScope.launch { zips.groupBy { it.store }.forEach { (store, list) -> runCatching { f.drop(list.map { it.file }, store) } } }
    }

    /** The optional GitHub sign-in, for importing repos and pushing Actions secrets. */
    val github = com.arkhins.akashic.sync.GitHubAccount(vault, platform.http)
    val vercel = com.arkhins.akashic.sync.VercelAccount(vault, platform.http)
    val neon = com.arkhins.akashic.sync.NeonAccount(vault, platform.http)
    val supabase = com.arkhins.akashic.sync.SupabaseAccount(vault, platform.http)
    val cloudflare = com.arkhins.akashic.sync.CloudflareAccount(vault, platform.http)
    val netlify = com.arkhins.akashic.sync.NetlifyAccount(vault, platform.http)
    val aws = com.arkhins.akashic.sync.AwsAccount(vault, platform.http)
    val firebase = com.arkhins.akashic.sync.FirebaseAccount(vault, platform.http, platform.googleAccess)
    /** The vault's contacts kept the same as Google Contacts, through the same Google authorization. */
    val googleContacts = com.arkhins.akashic.sync.GoogleContactsAccount(vault, platform.http, platform.googleAccess) { settings.state.value.contactCountry }
    /** Live reads of a connected database. Nothing they return is saved. */
    val db = com.arkhins.akashic.sync.DbLive(neon, supabase)
    /** Looks at GitHub and Vercel for changes to the sets that sync with them. */
    val watch = com.arkhins.akashic.ui.screens.RemoteWatch(this)
    /** The tokens Vercel, Cloudflare and Neon list for the accounts signed in to, by name. */
    val tokens = com.arkhins.akashic.ui.screens.TokenWatch(this)
    /** Free projects near their limits, or paused (Neon, Supabase). */
    val limits = com.arkhins.akashic.ui.screens.LimitWatch(this)
    /** Neon projects' storage and compute day by day, for the charts. */
    val usage = com.arkhins.akashic.sync.UsageLog(vault)

    /** The app whose page the user is on, so something added from there is filed into it. */
    var addingTo: AddTarget? = null

    /** The app a new item of [projectId] and [repo] goes in: the open app's, when they match it. */
    fun appFor(projectId: String, repo: String): String =
        addingTo?.takeIf { it.projectId == projectId && it.repo.equals(repo, ignoreCase = true) }?.appId ?: ""
    val snackbar = SnackbarHostState()
    /** For messages that must outlive the page that sends them (a sign-in that closes its own page). */
    val appScope: CoroutineScope by lazy { CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default) }

    /** Debug builds: no auto-lock, and the vault opens by itself with a remembered key. Never in release. */
    val testingMode = platform.debugBuild

    init {
        // What the user decided about a deleted Vercel project is kept in the settings, so it holds
        // through a new sign-in, a lost sign-in file and every later look at Vercel.
        vercel.settled = { settings.state.value.vercelSettled.toSet() }
        vercel.onSettle = { keys -> settings.update { s -> s.copy(vercelSettled = (s.vercelSettled + keys).distinct()) } }
        if (testingMode) {
            vault.onOpened = { k -> platform.files.write(DEBUG_KEY, Vault.b64(k)); k.fill(0) }
            platform.files.read(DEBUG_KEY)?.let { runCatching { vault.unlockWithKey(Vault.unb64(it)) } }
        }
    }

    /** True from "Create vault" until the recovery kit has been saved. */
    var setupInProgress by mutableStateOf(!vault.exists)
    private var shownTab by mutableStateOf(Tab.HOME)

    /**
     * The tab on show. Each tab keeps its own pages: switching saves this tab's pages and brings back the
     * other tab's, so coming back finds you where you left off.
     */
    var tab: Tab
        get() = shownTab
        set(t) {
            if (t == shownTab) return
            tabStacks[shownTab] = stack.toList() to keys.toList()
            shownTab = t
            val (screens, ids) = tabStacks.remove(t) ?: (listOf<Screen>(Screen.Tabs) to listOf(ROOT_KEY))
            stack.clear(); stack.addAll(screens)
            keys.clear(); keys.addAll(ids)
        }
    /** The set whose compare pull-up is open: its values against its service, with when each changed. Null for none. */
    var comparing by mutableStateOf<String?>(null)
    /** A service being added to a project while its pull-up asks how: from its account, from the vault, or typed. Null for none. */
    var attaching by mutableStateOf<Attach?>(null)

    /**
     * The project page, or the app's page in it, that the open page was reached from. What is
     * saved from a service's own page is offered that place first.
     */
    fun cameFrom(): AddTarget? = stack.asReversed().firstNotNullOfOrNull { s ->
        when (s) {
            is Screen.RepoView -> addingTo?.takeIf { it.projectId == s.projectId } ?: AddTarget(s.projectId, "", "")
            is Screen.ProjectView -> AddTarget(s.id, "", "")
            is Screen.ProjectMap -> AddTarget(s.id, "", "")
            else -> null
        }
    }
    val stack = mutableStateListOf<Screen>(Screen.Tabs)
    val top: Screen get() = stack.last()

    /** One key per open page, for keeping its scroll and other state while it stays open. */
    private val keys = mutableStateListOf(ROOT_KEY)
    private val tabStacks = mutableMapOf<Tab, Pair<List<Screen>, List<String>>>()
    private var nextKey = 0
    val topKey: String get() = keys.last()

    /** Keys of every page still open, in any tab. */
    fun openKeys(): Set<String> = (keys + tabStacks.values.flatMap { it.second }).toSet()

    // ---- navigation ----
    fun push(s: Screen) {
        stack.add(s)
        keys.add("page-${nextKey++}")
        when (s) {
            is Screen.LoginDetail -> s.id
            is Screen.ApiKeyView -> s.id
            is Screen.CardView -> s.id
            is Screen.BankView -> s.id
            is Screen.UpiView -> s.id
            is Screen.PasscodeView -> s.id
            is Screen.IdView -> s.id
            is Screen.VehicleView -> s.id
            is Screen.ContactView -> s.id
            is Screen.EnvView -> s.id
            is Screen.KeystoreView -> s.id
            is Screen.ProjectView -> s.id
            is Screen.ProjectMap -> s.id
            else -> null
        }?.let { settings.used(it) }
    }
    /** Swaps the page on show for [s] in place, so Back still leads where it did. */
    fun replaceTop(s: Screen) { if (stack.size > 1) stack[stack.lastIndex] = s else push(s) }
    fun pop(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); keys.removeAt(keys.lastIndex); true } else false

    /** Back to the first page of the tab on show. */
    fun toTabRoot() { while (pop()) Unit }

    /** Set by a layout that has no tabs (the Windows sidebar): where a tab's content lives there. */
    var tabHandler: ((Tab) -> Unit)? = null

    /** Shows [t]'s first page, from anywhere. */
    fun goTab(t: Tab) {
        val handler = tabHandler
        if (handler != null) { handler(t); return }
        if (t == tab) toTabRoot() else tab = t
    }

    /**
     * Goes back only while [s] is still the page on top. A page whose item was just deleted
     * stays composed during the exit animation; this keeps it from going back a second time.
     */
    fun popIf(s: Screen) { if (stack.lastOrNull() == s) pop() }
    fun resetNavigation() {
        stack.clear(); stack.add(Screen.Tabs)
        keys.clear(); keys.add(ROOT_KEY)
        tabStacks.clear()
    }

    // ---- auto-lock ----
    private var lastTouch = nowMillis()
    private var wentAway: Long? = null

    fun touch() { lastTouch = nowMillis() }

    /** The app left the screen (Android onStop, desktop window lost focus or minimised). */
    fun onBackground() { if (wentAway == null) wentAway = nowMillis() }

    /**
     * Goes up each time the user comes back to the app (opened again, or the phone unlocked into it).
     * The unlock screen watches it to open the fingerprint prompt by itself. Only a real return counts:
     * the fingerprint prompt's own dialog never calls [onBackground], so closing it can't reopen it.
     */
    var returns by mutableStateOf(0)
        private set

    /**
     * Locked with the Lock button. The fingerprint prompt then waits for the user to tap it, and only
     * opens by itself again once the app is left and opened again.
     */
    var lockedByHand by mutableStateOf(false)
        private set

    /** The Lock button: locks now, without the fingerprint prompt popping straight back up. */
    fun lockNow() {
        if (!vault.unlocked.value) return
        lock()
        lockedByHand = true
    }

    fun onForeground() {
        val away = wentAway ?: return
        wentAway = null
        lockedByHand = false
        returns++
        if (testingMode) return
        val limit = settings.state.value.autoLockSeconds * 1000L
        if (nowMillis() - away >= limit) lock()
        touch()
    }

    /**
     * For a caller with no screen of its own (autofill): the lock that coming back to the app would
     * apply, applied now. Without it a vault left open stays open for as long as the app isn't looked at.
     */
    fun lockIfAway() {
        val away = wentAway ?: return
        if (testingMode) return
        if (nowMillis() - away >= settings.state.value.autoLockSeconds * 1000L) lock()
    }

    /** Called every second while unlocked. Untouched for the auto-lock time (at least 2 minutes when set to right away). */
    fun checkIdle() {
        if (testingMode) return
        val seconds = settings.state.value.autoLockSeconds.let { if (it == 0) 120 else it }
        if (vault.unlocked.value && nowMillis() - lastTouch > seconds * 1000L) lock()
    }

    fun lock() {
        if (!vault.unlocked.value) return
        lockedByHand = false
        cancelJobs()
        fetched.clear()
        repoLoads.clear()
        vault.lock()
        account.forget()
        github.forget()
        vercel.forget()
        neon.forget()
        supabase.forget()
        zipStorage.forget()
        usage.forget()
        cloudflare.forget()
        netlify.forget()
        aws.forget()
        firebase.forget()
        googleContacts.forget()
        db.forget()
        comparing = null
        newKey = null
        watch.reset()
        alerts.clear(); popup = null; unread = 0
        restoredFile = null
        resetNavigation()
        tab = Tab.HOME
    }

    // ---- files picked while the app was stopped ----
    // Android can stop the app while a file picker is open (low memory, or a one-time permission
    // running out). The picked file then arrives in a fresh process: these put the user back on the
    // screen they picked from, after unlock if needed, and hand the text over.

    /** Where a pick started, as a string the activity can keep in its saved state. */
    fun pickKey(): String? = when (val s = top) {
        Screen.Import -> "import-codes"
        Screen.ImportLogins -> "import-logins"
        is Screen.EnvEdit -> if (s.kind == "env") "env-edit:" + (s.id ?: "") + ":" + s.projectId + ":" + s.repo else null
        is Screen.KeystoreAdd -> "keystore-add:" + s.projectId + ":" + s.repo
        is Screen.KeystoreMerge -> "keystore-merge:" + s.id
        Screen.Backup -> "backup"
        else -> null
    }

    private var pendingPick: Pair<Screen, PickedFile>? = null

    /** A restored pick, waiting for its screen to take it. */
    var restoredFile by mutableStateOf<PickedFile?>(null)
        private set

    fun restorePick(key: String, file: PickedFile) {
        val screen = when {
            key == "import-codes" -> Screen.Import
            key == "import-logins" -> Screen.ImportLogins
            key.startsWith("env-edit:") -> key.removePrefix("env-edit:").split(':').let { p ->
                Screen.EnvEdit(p[0].ifEmpty { null }, projectId = p.getOrElse(1) { "" }, repo = p.getOrElse(2) { "" })
            }
            key.startsWith("keystore-merge:") -> Screen.KeystoreMerge(key.removePrefix("keystore-merge:"))
            key.startsWith("keystore-add") -> key.substringAfter(':', "").split(':').let { p -> Screen.KeystoreAdd(p[0], p.getOrElse(1) { "" }) }
            key == "backup" -> Screen.Backup
            else -> return
        }
        pendingPick = screen to file
        applyPendingPick()
    }

    /** Called on restore and again once the vault is unlocked. */
    fun applyPendingPick() {
        if (!vault.unlocked.value) return
        val (screen, file) = pendingPick ?: return
        pendingPick = null
        resetNavigation()
        tab = when (screen) { Screen.Import -> Tab.CODES; Screen.Backup -> Tab.YOU; else -> Tab.VAULT }
        push(screen)
        restoredFile = file
    }

    fun takeRestoredFile(): PickedFile? = restoredFile.also { restoredFile = null }

    /** A restored pick as text, for the import and .env screens. */
    fun takeRestoredText(): String? = takeRestoredFile()?.bytes?.decodeToString()

    // ---- alerts ----

    /** What Akashic told you since the vault was opened, newest first. Never saved. */
    val alerts = mutableStateListOf<Alert>()
    /** The alert showing as a banner on top of the app, or null. */
    var popup by mutableStateOf<Alert?>(null)
    /** Alerts not seen on the Notifications page yet. */
    var unread by mutableStateOf(0)
    private var nextAlert = 1

    /**
     * Says that something happened: a banner when the app is in front, a device notification when
     * it isn't (if turned on). Quiet when its kind is turned off or the same was said lately.
     */
    fun alert(kind: AlertKind, title: String, text: String, open: String) {
        val s = settings.state.value
        if (kind.name in s.notifyOff) return
        val a = Alert(nextAlert++, kind, title, text, open)
        if (repeats(alerts, a)) return
        alerts.add(0, a)
        while (alerts.size > ALERTS_KEPT) alerts.removeAt(alerts.lastIndex)
        unread++
        val notify = platform.notify
        if (!platform.inFront && s.deviceNotifications && notify != null) notify(a.id, title, text, open)
        else popup = a
    }

    /**
     * Brings what the hourly check may use up to date: the sign-ins and the places to look at.
     * With the check off, the box is emptied. Only written while the vault is open.
     */
    suspend fun saveWatchList() {
        val box = platform.deviceBox ?: return
        val s = settings.state.value
        if (!s.backgroundChecks && !s.birthdayReminders) { if (box.read() != null) box.write(null); return }
        if (!vault.unlocked.value) return
        val old = box.read()?.let(Background::decode)
        val salt = old?.salt ?: com.arkhins.akashic.platform.Crypto.randomBytes(16).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        // Birthdays alone keep no sign-ins: only the hourly check needs those.
        val base = if (s.backgroundChecks) com.arkhins.akashic.ui.screens.watchList(this, salt, old?.told.orEmpty()) else WatchList(salt, items = vault.savedCount())
        val list = base.copy(birthdays = if (s.birthdayReminders) birthdayMarks(vault.contacts.value, s.birthdayAnniversaries) else emptyList())
        // Locked while the list was being made: the sign-ins it read may already be gone.
        val now = settings.state.value
        if (vault.unlocked.value && (now.backgroundChecks || now.birthdayReminders) && list != old) box.write(Background.encode(list))
    }

    /** Turns birthday reminders on or off: the device's daily wake-up, and the names kept for it. */
    suspend fun setBirthdays(on: Boolean) {
        settings.update { it.copy(birthdayReminders = on, deviceNotifications = it.deviceNotifications || on) }
        platform.birthdays?.invoke(on)
        saveWatchList()
    }

    /** Turns the hourly check on or off: the device's wake-up, and the box it reads from. */
    suspend fun setHourly(on: Boolean) {
        settings.update { it.copy(backgroundChecks = on, deviceNotifications = it.deviceNotifications || on) }
        platform.hourly?.invoke(on)
        saveWatchList()
    }

    /** A page an alert or a notification asked to open, waiting for the vault to be unlocked. */
    private var pendingOpen: String? = null

    /** Opens the page an alert leads to; after unlock when the vault is locked. */
    fun openAlert(open: String) {
        popup = null
        if (!vault.unlocked.value) { pendingOpen = open; return }
        val (t, screen) = when {
            open.startsWith("set:") -> {
                val id = open.removePrefix("set:")
                Tab.VAULT to (if (vault.envFiles.value.any { it.id == id }) Screen.EnvView(id) else null)
            }
            open.startsWith("contact:") -> {
                val id = open.removePrefix("contact:")
                Tab.VAULT to (if (vault.contacts.value.any { it.id == id }) Screen.ContactView(id) else Screen.Category("contacts"))
            }
            open == "checkup" -> Tab.HOME to Screen.Checkup
            open == "account" -> Tab.YOU to Screen.Account
            open == "tokens" -> Tab.YOU to Screen.Tokens
            // "neon:<id>:<name>", "supabase:<ref>:<name>": the project's own page.
            open.startsWith("neon:") -> open.removePrefix("neon:").let { Tab.YOU to Screen.NeonProjectView(it.substringBefore(':'), it.substringAfter(':', "")) }
            open.startsWith("supabase:") -> open.removePrefix("supabase:").let { Tab.YOU to Screen.SupabaseProjectView(it.substringBefore(':'), it.substringAfter(':', "")) }
            open == "backup" -> Tab.YOU to Screen.Backup
            open == "update" -> Tab.YOU to null
            open == "notifications" -> Tab.YOU to Screen.Notifications
            else -> return
        }
        tab = t
        toTabRoot()
        screen?.let { push(it) }
    }

    /** Called once the vault is unlocked: opens the page a notification asked for. */
    fun applyPendingOpen() { pendingOpen?.let { pendingOpen = null; openAlert(it) } }

    /** Erase: also forget the debug key. */
    fun forgetDebugKey() = platform.files.delete(DEBUG_KEY)

    companion object {
        const val DEBUG_KEY = "debug-key.txt"
        /** The job the leak check runs under. */
        const val LEAK_JOB = "leak-check"
        /** The key of the tabs page; each tab keeps its own state inside it. */
        const val ROOT_KEY = "root"
    }

    // ---- adding codes ----

    /** Text read from a QR code: one account, or a Google Authenticator transfer batch. */
    /** A new key read for a code that has one, shown on that code's page for a yes or no. Gone on lock. */
    var newKey by mutableStateOf<com.arkhins.akashic.otp.NewKey?>(null)

    /** Takes [text] (a QR code's, or a typed key) as the new key for the code [id], or says why not. */
    fun keyFromQr(id: String, text: String, scope: CoroutineScope) {
        val entry = vault.entries.value.firstOrNull { it.id == id } ?: return
        val draft = com.arkhins.akashic.otp.NewKeys.read(text, entry)
        when {
            draft != null -> newKey = com.arkhins.akashic.otp.NewKey(id, draft)
            GoogleMigration.isMigrationUri(text) -> say(scope, "That QR holds several accounts. Use the one the site shows")
            else -> say(scope, "That isn't a 2FA key")
        }
    }

    fun addFromQr(text: String, scope: CoroutineScope) {
        val drafts: List<OtpDraft>? = when {
            GoogleMigration.isMigrationUri(text) -> GoogleMigration.parse(text)?.drafts
            else -> OtpUri.parse(text)?.let(::listOf)
        }
        if (drafts.isNullOrEmpty()) {
            say(scope, "That QR code isn't a 2FA code.")
            return
        }
        report(vault.add(drafts), scope, source = null)
    }

    /** Returns a line for the import page. */
    fun importText(text: String): Pair<Boolean, String> = when (val r = Importer.read(text)) {
        is Importer.Result.Problem -> false to r.message
        is Importer.Result.Found -> {
            val res = vault.add(r.drafts)
            true to describe(res, r.source)
        }
    }

    fun report(res: AddResult, scope: CoroutineScope, source: String?) = say(scope, describe(res, source))

    private fun describe(res: AddResult, source: String?): String {
        val from = source?.let { " from $it" } ?: ""
        val added = when (res.added.size) {
            0 -> "Nothing new to add$from"
            1 -> "Added ${res.added.single().title}$from"
            else -> "Added ${res.added.size} codes$from"
        }
        val skipped = when (res.skipped) {
            0 -> ""
            1 -> ". 1 was already here"
            else -> ". ${res.skipped} were already here"
        }
        return added + skipped
    }

    /**
     * Copies [value] and clears it after the time chosen in Security (or leaves it, if that's off),
     * then says so in a snackbar.
     */
    fun copy(scope: CoroutineScope, label: String, value: String) {
        val seconds = settings.state.value.clipboardClearSeconds
        platform.clipboard.copySecret(value, seconds * 1000L)
        say(scope, if (seconds <= 0) "$label copied" else "$label copied · clears in ${clearLabel(seconds)}")
    }

    private fun clearLabel(seconds: Int) = if (seconds < 60) "$seconds s" else if (seconds % 60 == 0) "${seconds / 60} min" else "$seconds s"

    /** A login that Website icons would ask its site about: no picture of its own, no known brand, a public website. */
    fun needsSiteIcon(l: com.arkhins.akashic.vault.LoginItem): Boolean =
        l.iconId.isEmpty() && com.arkhins.akashic.dev.SiteIcons.host(l.url) != null && com.arkhins.akashic.ui.components.Brands.of(l.name) == null

    /** With Website icons on, a login just saved gets its site's icon by itself. A miss changes nothing. */
    fun fetchSiteIcon(loginId: String) {
        if (!settings.state.value.siteIcons) return
        appScope.launch(kotlinx.coroutines.Dispatchers.Main) { runCatching { siteIconFor(loginId) } }
    }

    /** Asks the login's own site for its icon and keeps it in the vault. True when one was kept. Call on the main thread. */
    suspend fun siteIconFor(loginId: String): Boolean {
        if (!settings.state.value.siteIcons) return false
        val login = vault.logins.value.firstOrNull { it.id == loginId } ?: return false
        if (!needsSiteIcon(login)) return false
        val http = platform.http ?: return false
        val png = com.arkhins.akashic.dev.SiteIcons.fetch(http, login.url) ?: return false
        // The vault may have locked, or the login changed, while the site answered.
        if (!vault.unlocked.value) return false
        val now = vault.logins.value.firstOrNull { it.id == loginId } ?: return false
        if (now.iconId.isNotEmpty()) return false
        val icon = vault.saveIcon(png, com.arkhins.akashic.dev.SiteIcons.host(now.url) ?: "website", fetched = true)
        vault.saveLogin(now.copy(iconId = icon.id))
        return true
    }

    /**
     * The short message. It is shown from the app's own scope, not [scope]: a message sent as its page is
     * left (a save that finishes after a back) still shows. [scope] stays for the callers that pass one.
     */
    @Suppress("UNUSED_PARAMETER")
    fun say(scope: CoroutineScope, message: String) {
        // Said right after a delete: the message carries an Undo, which brings the item back from the bin.
        val undo = vault.binned.value?.takeIf { it !== undoOffered && com.arkhins.akashic.platform.nowMillis() - it.at < 2500 }
        if (undo != null) { undoOffered = undo; sayUndo(message) { fromBin(undo) }; return }
        appScope.launch(jobDispatcher) {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    /** The delete an Undo was last offered for, so each is offered once. */
    private var undoOffered: com.arkhins.akashic.vault.BinEvent? = null

    private fun fromBin(ev: com.arkhins.akashic.vault.BinEvent): String = when (val n = vault.restoreFromBin(ev.ids)) {
        0 -> "That didn't come back: it's no longer in the bin"
        1 -> "Back in the vault"
        else -> "$n back in the vault"
    }

    /** How far the leak check is: requests done, of how many. */
    var leakStep by mutableStateOf(0 to 0)
        private set

    /**
     * Looks every password up in the passwords known from leaks (Have I Been Pwned), and keeps which logins
     * were found. Only the first 5 characters of each password's hash leave the device.
     */
    fun checkLeaks() {
        val http = platform.http
        if (http == null) { say(appScope, "Akashic can't reach the internet on this device"); return }
        leakStep = 0 to 0
        run(LEAK_JOB, failed = "The leak check didn't finish") {
            val logins = vault.logins.value.filter { it.password.isNotEmpty() }
            val counts = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.arkhins.akashic.vault.LeakCheck(http).counts(logins.map { it.password }) { done, of -> leakStep = done to of }
            }
            val found = logins.mapNotNull { l -> counts[l.password]?.takeIf { it > 0 }?.let { com.arkhins.akashic.vault.Leaked(l.id, com.arkhins.akashic.vault.LeakCheck.mark(l.password), it) } }
            if (!vault.savePrefs(vault.prefs.value.copy(leaked = found, leaksCheckedAt = com.arkhins.akashic.platform.nowMillis()))) throw IllegalStateException("the vault locked meanwhile")
            say(appScope, when (found.size) { 0 -> "None of your passwords is in a known leak"; 1 -> "1 login's password is in a known leak"; else -> "${found.size} logins' passwords are in known leaks" })
        }
    }

    /** A message with an Undo beside it. [undo] puts things back and gives the words to say after. */
    fun sayUndo(message: String, undo: () -> String) {
        appScope.launch(jobDispatcher) {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(message, actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                val said = runCatching(undo).getOrElse { "That didn't come back: " + (it.message ?: it::class.simpleName) }
                snackbar.showSnackbar(said)
            }
        }
    }

    /** Offers an Undo for a delete that said nothing itself. Runs for as long as the app does. */
    suspend fun watchBin() {
        vault.binned.collectLatest { ev ->
            if (ev == null) return@collectLatest
            kotlinx.coroutines.delay(600)
            if (ev !== undoOffered && vault.binned.value === ev) {
                undoOffered = ev
                sayUndo(if (ev.ids.size == 1) "Moved to the bin" else "${ev.ids.size} moved to the bin") { fromBin(ev) }
            }
        }
    }

    // ---- work that outlives its page ----
    // A page that starts a push, a sync or an import with its own coroutine scope loses the work when
    // the user leaves: the page is gone, the scope is cancelled. [run] keeps the work on the app instead.

    /** Where [run] puts its work: the UI thread, so state writes stay where they were. Tests swap it. */
    var jobDispatcher: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.Main

    private val jobs = HashMap<String, kotlinx.coroutines.Job>()
    private var runningKeys by mutableStateOf(emptySet<String>())

    /** True while the job started under [key] is still going: what a page shows as busy, also after coming back. */
    fun isRunning(key: String): Boolean = key in runningKeys

    /** True while any job whose key starts with [prefix] is going. */
    fun isRunningAny(prefix: String): Boolean = runningKeys.any { it.startsWith(prefix) }

    /**
     * Runs [block] on the app, not on the page, so it carries on when the user goes elsewhere. A second
     * start under the same [key] while the first is going does nothing and returns the running job. When it
     * ends, [done] (if given) is shown as the short message; if it throws, the message is [failed] and the
     * reason. It is cancelled, quietly, when the vault locks.
     */
    fun run(key: String, done: String? = null, failed: String? = null, block: suspend () -> Unit): kotlinx.coroutines.Job {
        jobs[key]?.takeIf { it.isActive }?.let { return it }
        val job = appScope.launch(jobDispatcher, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                block()
                if (done != null) say(appScope, done)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                say(appScope, (failed ?: "That didn't finish") + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""))
            }
        }
        jobs[key] = job
        runningKeys = runningKeys + key
        job.invokeOnCompletion {
            if (jobs[key] === job) jobs.remove(key)
            runningKeys = runningKeys - key
        }
        job.start()
        return job
    }

    /** Stops every [run] job: the vault locked, and none of them may write to it now. */
    fun cancelJobs() {
        jobs.values.toList().forEach { it.cancel() }
    }

    /** A service was signed out of: its running jobs stop and what they fetched goes, so another account never sees it. */
    fun signedOutOf(prefix: String) {
        jobs.entries.filter { it.key.startsWith(prefix) }.forEach { it.value.cancel() }
        fetched.keys.filter { it.startsWith(prefix) }.forEach { fetched.remove(it) }
        if (prefix == "github") repoLoads.clear()
    }

    /**
     * What a fetch brought back (a list of projects, of repos), kept here and not in the page, so a page
     * that is left while it loads finds the answer when you come back. Emptied when the vault locks.
     */
    val fetched = androidx.compose.runtime.mutableStateMapOf<String, Any>()

    /** The account's repos as last read, so the Repos pages find them again (with and without release marks). */
    val repoLoads = HashMap<Boolean, com.arkhins.akashic.ui.screens.RepoLoad>()

    /** A page's `by` property over [fetched]: null until a fetch has answered; set null to clear it. */
    fun <T : Any> fetchedState(key: String) = Fetched<T>(this, key)

    class Fetched<T : Any>(private val state: AppState, private val key: String) {
        @Suppress("UNCHECKED_CAST")
        operator fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T? = state.fetched[key] as? T
        operator fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: T?) {
            if (value == null) state.fetched.remove(key) else state.fetched[key] = value
        }
    }

    /** The What's new sheet is open. */
    var whatsNew by mutableStateOf(false)

    /** The "How Akashic works" sheet is open. */
    var tutorial by mutableStateOf(false)

    /** While the Sky time clock turns: the minute the sky shows, before it is saved. */
    var skyPreview by mutableStateOf<Int?>(null)

    /**
     * Once after each update, once the vault is open: "Akashic updated" with a What's new button. A fresh
     * install has nothing to compare with and only notes the version; so does a vault with nothing in it.
     */
    fun offerWhatsNew(scope: CoroutineScope, version: String, hasItems: Boolean) {
        val seen = settings.state.value.seenVersion
        if (seen == version) return
        settings.update { it.copy(seenVersion = version) }
        if (seen.isEmpty() && !hasItems) return
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Akashic updated to $version", actionLabel = "What's new", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) whatsNew = true
        }
    }
}

/** An app page that is open: new items from there go into [appId]. */
data class AddTarget(val projectId: String, val appId: String, val repo: String)

/** A service ([service], a Service id) on its way into [projectId], under [repo] when one is given. */
data class Attach(val service: String, val projectId: String, val repo: String)
