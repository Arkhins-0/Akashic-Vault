package com.arkhins.akashic.ui.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.EnvFormats
import com.arkhins.akashic.dev.SigningKind
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.signing
import com.arkhins.akashic.ui.screens.summary
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.screens.currentCode
import com.arkhins.akashic.ui.screens.icon
import com.arkhins.akashic.ui.screens.tint
import com.arkhins.akashic.vault.EnvFile

/** The sidebar's items, in order. [native] ones have desktop panes; the rest show the phone's page for now. */
enum class Section(val label: String, val icon: ImageVector, val tint: Tint, val group: String, val native: Boolean, val newScreen: Screen? = null) {
    HOME("Home", Icons.Rounded.Home, Tint.CODE, "", false),
    CODES("2FA codes", Icons.Rounded.Shield, Tint.CODE, "", true, Screen.AddManual),
    LOGINS("Passwords", Icons.Rounded.Password, Tint.LOGIN, "", true, Screen.LoginEdit(null)),
    CARDS("Cards", Icons.Rounded.CreditCard, Tint.CARD, "", false, Screen.CardEdit(null)),
    BANKS("Bank accounts", Icons.Rounded.AccountBalance, Tint.BANK, "", false, Screen.BankEdit(null)),
    UPI("UPI apps", Icons.Rounded.CurrencyRupee, Tint.UPI, "", false, Screen.UpiEdit(null)),
    PASSCODES("Passcodes", Icons.Rounded.Dialpad, Tint.PASSCODE, "", false, Screen.PasscodeEdit(null)),
    PROJECTS("Projects", Icons.Rounded.Folder, Tint.PROJECT, "Developer", true, Screen.ProjectEdit(null)),
    GITHUB("GitHub", Brands.GitHub, Tint.NEUTRAL, "Developer", false),
    VERCEL("Vercel", Brands.Vercel, Tint.NEUTRAL, "Developer", false),
    FIREBASE("Firebase", Brands.Firebase, Tint.FIREBASE, "Developer", false),
    SETS("Env files and sets", Icons.Rounded.Description, Tint.ENV, "Developer", true, Screen.EnvEdit(null)),
    KEYSTORES("Keystores", Icons.Rounded.VpnKey, Tint.KEYSTORE, "Developer", true, Screen.KeystoreAdd()),
    API("API keys", Icons.Rounded.Key, Tint.API, "Developer", true, Screen.ApiKeyEdit(null)),
    CHECKUP("Checkup", Icons.Rounded.HealthAndSafety, Tint.RECOVERY, "Vault", false),
    BACKUP("Backup", Icons.Rounded.SaveAlt, Tint.ENV, "Vault", false),
    SETTINGS("Settings", Icons.Rounded.Settings, Tint.NEUTRAL, "Vault", false),
}

/** One row of a list: what it is, its name and the quiet line under it. [words] is what search reads; never a secret. */
class Item(
    val kind: Section, val id: String, val title: String, val sub: String, val iconId: String, val words: String,
    /** The symbol and colour when it has no picture or logo: the kind's, or for a set its service's. */
    val icon: ImageVector = kind.icon, val tint: Tint = kind.tint,
) {
    val key = kind.name + ":" + id
}

/** "GitHub Actions · production", ".env file · dev": what a set is and its part. */
fun EnvFile.where(): String {
    val service = Service.of(kind)
    val name = if (kind == "other" && this.service.isNotBlank()) this.service else service.label
    return listOf(name, label.ifBlank { environment }).filter { it.isNotBlank() }.joinToString(" · ")
}

/** Where the Windows app is: the sidebar item, the search, the chosen row, and the pane widths. */
class DesktopUi(val state: AppState) {
    var section by mutableStateOf(Section.HOME)
        private set
    var query by mutableStateOf("")
        private set
    /** The chosen row's [Item.key]. */
    var selected by mutableStateOf<String?>(null)
    /** The rows on show, for the arrow keys. */
    var shown: List<Item> = emptyList()
    var searchFocused by mutableStateOf(false)
    val searchFocus = FocusRequester()
    var listWidth by mutableStateOf(340.dp)
        private set
    /** Values shown in the clear, by a key of the pane's choosing. Emptied when the vault locks. */
    val revealed = mutableStateMapOf<String, Boolean>()

    init {
        state.platform.files.read(LAYOUT)?.trim()?.toFloatOrNull()?.let { listWidth = it.dp.coerceIn(MIN_LIST, MAX_LIST) }
    }

    fun open(s: Section) { state.toTabRoot(); query = ""; section = s }

    fun search(text: String) { query = text; if (text.isNotBlank()) state.toTabRoot() }

    /** Shows [id] of [kind] in its own list. */
    fun jump(kind: Section, id: String) { open(kind); selected = kind.name + ":" + id }

    fun resize(by: Dp) { listWidth = (listWidth + by).coerceIn(MIN_LIST, MAX_LIST) }
    fun saveLayout() { state.platform.files.write(LAYOUT, listWidth.value.toInt().toString()) }

    /** The vault locked: nothing chosen or shown is kept. */
    fun forget() { revealed.clear(); query = ""; selected = null; shown = emptyList() }

    /** How many items each native section holds. */
    @Composable
    fun counts(): Map<Section, Int> {
        val v = state.vault
        val codes by v.entries.collectAsState(); val logins by v.logins.collectAsState(); val sets by v.envFiles.collectAsState()
        val stores by v.keystores.collectAsState(); val keys by v.apiKeys.collectAsState(); val projects by v.projects.collectAsState()
        val cards by v.cards.collectAsState(); val banks by v.bankAccounts.collectAsState()
        val pay by v.upiApps.collectAsState(); val passcodes by v.passcodes.collectAsState()
        return mapOf(Section.CARDS to cards.size, Section.BANKS to banks.size, Section.UPI to pay.size, Section.PASSCODES to passcodes.size, Section.CODES to codes.size, Section.LOGINS to logins.size, Section.SETS to sets.size, Section.KEYSTORES to stores.size, Section.API to keys.size, Section.PROJECTS to projects.size)
    }

    /** The rows to show: the section's own, or with something typed, every kind that matches. */
    @Composable
    fun items(): List<Item> {
        val v = state.vault
        val codes by v.entries.collectAsState(); val logins by v.logins.collectAsState(); val sets by v.envFiles.collectAsState()
        val stores by v.keystores.collectAsState(); val keys by v.apiKeys.collectAsState(); val projects by v.projects.collectAsState()
        val q = query.trim().lowercase()
        fun of(kind: Section): List<Item> = when (kind) {
            Section.CODES -> codes.map { Item(kind, it.id, it.title, it.account.takeIf { a -> a != it.title }.orEmpty(), it.iconId, "${it.issuer} ${it.account} ${it.tags.joinToString(" ")}") }
            Section.LOGINS -> logins.map { Item(kind, it.id, it.title, listOf(it.username, it.host()).filter { s -> s.isNotBlank() }.joinToString(" · "), it.iconId, "${it.name} ${it.url} ${it.username}") }
            Section.PROJECTS -> projects.map { p ->
                val n = sets.count { it.projectId == p.id } + stores.count { it.projectId == p.id } + keys.count { it.projectId == p.id }
                Item(kind, p.id, p.name, if (n == 1) "1 item" else "$n items", p.iconId, "${p.name} ${p.repo} ${p.repos.joinToString(" ")}")
            }
            Section.SETS -> sets.map { setItem(it) }
            Section.KEYSTORES -> stores.map { Item(kind, it.id, it.name, it.summary(), it.iconId, "${it.name} ${it.fileName} ${it.aliases.joinToString(" ") { a -> a.alias }}") }
            Section.API -> keys.map { Item(kind, it.id, it.title, listOf(it.service.takeIf { s -> s != it.title }, it.scope, it.kindLabel, it.typeTag).filter { s -> !s.isNullOrBlank() }.joinToString(" · "), it.iconId, "${it.name} ${it.service} ${it.envName} ${it.scope}") }
            else -> emptyList()
        }
        return if (q.isEmpty()) of(section).sortedBy { it.title.lowercase() }
        else Section.entries.filter { it.native }.flatMap { kind -> of(kind).filter { q in it.words.lowercase() || q in it.title.lowercase() }.sortedBy { it.title.lowercase() } }
    }

    private fun current(): Item? = shown.firstOrNull { it.key == selected } ?: shown.firstOrNull()

    private fun move(by: Int): Boolean {
        if (shown.isEmpty()) return false
        val at = shown.indexOfFirst { it.key == selected }.coerceAtLeast(0)
        selected = shown[(at + by).coerceIn(0, shown.lastIndex)].key
        return true
    }

    /** The phone's own page for [item], with everything it can do. */
    fun openFull(item: Item) {
        state.push(when (item.kind) {
            Section.CODES -> Screen.CodeView(item.id)
            Section.LOGINS -> Screen.LoginDetail(item.id)
            Section.PROJECTS -> Screen.ProjectView(item.id)
            Section.SETS -> Screen.EnvView(item.id)
            Section.KEYSTORES -> Screen.KeystoreView(item.id)
            Section.API -> Screen.ApiKeyView(item.id)
            else -> return
        })
    }

    /** The edit page for [item], or false when it has none. */
    fun edit(item: Item): Boolean {
        state.push(when (item.kind) {
            Section.CODES -> Screen.EditCode(item.id)
            Section.LOGINS -> Screen.LoginEdit(item.id)
            Section.PROJECTS -> Screen.ProjectEdit(item.id)
            Section.SETS -> Screen.EnvEdit(item.id)
            Section.API -> Screen.ApiKeyEdit(item.id)
            else -> return false
        })
        return true
    }

    /** What Ctrl+C and a row's first menu line copy, as a label and the value. */
    fun mainValue(item: Item): Pair<String, String>? {
        val v = state.vault
        return when (item.kind) {
            Section.CODES -> v.entries.value.firstOrNull { it.id == item.id }?.let { "Code" to currentCode(it, nowMillis()) }
            Section.LOGINS -> v.logins.value.firstOrNull { it.id == item.id }?.let { "Password" to it.password }
            Section.API -> v.apiKeys.value.firstOrNull { it.id == item.id }?.let { it.kindLabel to it.key }
            Section.SETS -> v.envFiles.value.firstOrNull { it.id == item.id }?.let { "${it.envFormat.label} text" to dotEnv(it) }
            Section.KEYSTORES -> v.keystores.value.firstOrNull { it.id == item.id }?.let { (if (it.signing == SigningKind.KEYSTORE) "Store password" else "Password") to it.storePassword }
            else -> null
        }?.takeIf { it.second.isNotEmpty() }
    }

    fun copy(label: String, value: String) = state.copy(state.appScope, label, value)

    fun copyMain(item: Item) { mainValue(item)?.let { copy(it.first, it.second) } }

    /**
     * The keyboard: Ctrl+K search, Ctrl+L lock, Ctrl+N new, Ctrl+1 to 9 the sidebar, Esc and
     * Alt+Left back; in a list, the arrows move, Enter opens, Ctrl+C copies and Ctrl+E edits.
     */
    fun key(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val panes = state.stack.size == 1 && (section.native || query.isNotBlank())
        if (e.key == Key.Escape) return when {
            state.stack.size > 1 -> state.pop()
            query.isNotEmpty() -> { search(""); true }
            else -> false
        }
        if (e.isAltPressed && e.key == Key.DirectionLeft) return state.pop()
        if (e.isCtrlPressed) {
            when (e.key) {
                Key.K -> { state.toTabRoot(); runCatching { searchFocus.requestFocus() }; return true }
                Key.L -> { state.lock(); return true }
                Key.N -> return section.newScreen?.let { state.toTabRoot(); state.push(it); true } ?: false
                Key.C -> if (panes && !searchFocused) { current()?.let { copyMain(it) }; return true }
                Key.E -> if (panes) return current()?.let { edit(it) } ?: false
                else -> {}
            }
            val n = DIGITS.indexOf(e.key)
            if (n >= 0 && n < Section.entries.size) { open(Section.entries[n]); return true }
            return false
        }
        if (!panes) return false
        return when (e.key) {
            Key.DirectionDown -> move(1)
            Key.DirectionUp -> move(-1)
            Key.Enter, Key.NumPadEnter -> current()?.let { openFull(it); true } ?: false
            else -> false
        }
    }

    companion object {
        private const val LAYOUT = "desktop-layout.txt"
        private val MIN_LIST = 240.dp
        private val MAX_LIST = 560.dp
        private val DIGITS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

        /** A set as a row: named by its project, with its service's symbol and colour. */
        fun setItem(set: EnvFile): Item {
            val service = Service.of(set.kind, set.service)
            return Item(
                Section.SETS, set.id, set.project.ifBlank { "Unnamed" }, set.where(), set.iconId,
                "${set.project} ${set.environment} ${set.service} ${set.kind} ${set.entries.joinToString(" ") { e -> e.key }}", service.icon(), service.tint,
            )
        }

        /** A set as .env text: NAME=value lines, without the values removed on the service. */
        /** The set as its own kind of file: .env, local.properties, .xcconfig or JSON. */
    fun dotEnv(set: EnvFile): String = EnvFormats.write(set.envFormat, set.entries.filter { !it.gone })
    }
}
