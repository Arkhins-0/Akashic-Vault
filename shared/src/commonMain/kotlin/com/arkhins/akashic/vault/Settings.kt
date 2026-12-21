package com.arkhins.akashic.vault

import com.arkhins.akashic.platform.FileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class ThemeId(val label: String) {
    IRIS("Iris"), ARKHIME("Rose"), BLUE("Blue"), GREEN("Green"), PURPLE("Purple"), PINK("Pink"), ORANGE("Orange"),
    MAGENTA("Magenta"), RED("Red"), LAVENDER("Lavender"), OCEAN("Ocean"), MONOCHROME("Monochrome"),
}

@Serializable
enum class DarkMode(val label: String) { SYSTEM("Follow system"), DARK("Dark"), LIGHT("Light") }

/** Look and lock settings. Not secret, kept outside the vault so the lock screen can use them. */
@Serializable
data class AppSettings(
    val theme: ThemeId = ThemeId.IRIS,
    val oled: Boolean = false,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    val materialYou: Boolean = false,
    val autoLockSeconds: Int = 60,
    val hideCodes: Boolean = false,
    /** The Codes tab as a big card with a grid of logos (true) or as a list of cards. */
    val codesGrid: Boolean = true,
    /** The order of the Codes tab: "" as added, "az", "za", or "mine" for [codesOrder]. */
    val codesSort: String = "",
    /** The order of the Passwords page: "" A to Z, "za", "new" for the one added last first, "changed" for the one edited last. */
    val loginsSort: String = "",
    /** Ids of the codes in the order the user dragged their platforms into. Only ids. */
    val codesOrder: List<String> = emptyList(),
    /** How values show on set pages and in compares: 0 all behind dots, 1 the plain ones shown, 2 all shown. */
    val valueView: Int = 1,
    /** Vault list pages (by category id) shown as compact rows; the rest show tiles. */
    val listRows: List<String> = emptyList(),
    /** How long copied secrets stay on the clipboard, 0 = until something else is copied. */
    val clipboardClearSeconds: Int = 30,
    /** When a backup file was last saved, 0 = never. */
    val lastBackupAt: Long = 0,
    /** Ids of the items opened or copied most recently, newest first. Only ids, never names or values. */
    val recent: List<String> = emptyList(),
    /** Ids of new codes that have been copied once: their "New" tag is gone for good. Only ids. */
    val seenCodes: List<String> = emptyList(),
    /** Ids of the codes looked at last, newest first, one for each platform: its card opens on that account again. Only ids. */
    val shownCodes: List<String> = emptyList(),
    /** The design the settings were last saved under; 2 = Calm. Older settings move to Calm's Iris theme once. */
    val look: Int = 0,
    /** Kinds of alert turned off (AlertKind names). */
    val notifyOff: List<String> = emptyList(),
    /** Alerts also show as device notifications while Akashic is open but not in front. */
    val deviceNotifications: Boolean = false,
    /** When the old-backup reminder last showed, so it says it at most once a day. */
    val backupNagAt: Long = 0,
    /** Checkup findings (by id) the user said are fine: an API key that belongs to no project, say. */
    val ignoredChecks: List<String> = emptyList(),
    /**
     * The hourly check: with the vault locked, Akashic still looks for a new version, an old
     * backup, and changes on GitHub and Vercel, using sign-ins kept for it in the device's secure box.
     */
    val backgroundChecks: Boolean = false,
    /** When the hourly check last ran, 0 = never. */
    val hourlyAt: Long = 0,
    /** The new version the hourly check already told about, so it says it once. */
    val toldVersion: String = "",
    /** The app version whose changes were last offered, so What's new is offered once after each update. */
    val seenVersion: String = "",
    /**
     * Deleted Vercel projects the user already settled (kept as a copy, forgotten or removed): their
     * ids and "name:" keys. Kept here, apart from the Vercel sign-in, so a later look at Vercel
     * never brings one back to ask again.
     */
    val vercelSettled: List<String> = emptyList(),
    /**
     * Website icons: a login with no icon asks its own website for one. Off until the user turns
     * it on, because the website then sees the device's address.
     */
    val siteIcons: Boolean = false,
    /**
     * Tokens already seen on a service, as "Service:id", with "Service:*" once its list was read
     * the first time: only one that appears after that is told as new. Only ids, never names.
     */
    val knownTokens: List<String> = emptyList(),
    /** The living sky behind the pages, following the time of day. */
    val sky: Boolean = true,
    /** Where the sky shows: 0 the unlock screen, 1 also the four tabs, 2 every page. */
    val skyScope: Int = 2,
    /** The sky kept at one time of day, in minutes after midnight; -1 follows the clock. */
    val skyMinute: Int = -1,
    /** Cards stack at the top and bottom edges while scrolling, like the iPhone's notifications. */
    val growRows: Boolean = true,
    /** A light tick as each row settles while scrolling. */
    val scrollHaptics: Boolean = true,
    /** How strong the scroll ticks are: 0 light, 1 normal, 2 strong. */
    val hapticStrength: Int = 1,
    /** The tab bar slides away while scrolling down. */
    val hideBar: Boolean = true,
    /** A tick on taps of buttons, tabs and switches. */
    val tapHaptics: Boolean = true,
    /** A pulse when a hold copies or opens something. */
    val holdHaptics: Boolean = true,
    /** Autofill offers and fills logins while the vault is locked, from a copy sealed in the device's keystore. */
    val fillWhileLocked: Boolean = true,
    /** Filling while locked asks for a fingerprint (or the device's PIN) first. */
    val fillFingerprint: Boolean = true,
    /**
     * Sections of the vault turned off in What Akashic keeps ("money", "dev", "ids", "vehicles"): their
     * tiles, adds and search go away. Only an empty section can be turned off.
     */
    val sectionsOff: List<String> = emptyList(),
    /** How a card's two sides sit on an A4 copy: "side", "stacked" or "details" (SidesLayout). */
    val printLayout: String = "",
    /** The cards page's order: a [com.arkhins.akashic.vault.CardSort] id. */
    val cardSort: String = "added",
    /** How often each kind (a Category id) was opened: the Vault tab's big tiles go to the most opened. */
    val kindOpens: Map<String, Int> = emptyMap(),
    /** The country code a contact's number gets when it's typed without one: "91" is India. */
    val contactCountry: String = "91",
    /** The chat app a contact's chat button opens: "whatsapp" or "telegram". */
    val contactChat: String = "whatsapp",
    /** The words the family tree uses for relations: "en", "ta" (Tamil) or "both". */
    val familyWords: String = "en",
    /** The tree check-up's rules that switch a whole question off for a group ("photo-old", "phone-dead"). */
    val familyRules: List<String> = emptyList(),
    /** The minimap in the corner of a tree wider or taller than the screen. */
    val familyMinimap: Boolean = true,
    /** Whether Akashic reminds you of birthdays. */
    val birthdayReminders: Boolean = false,
    /** The days before a birthday it reminds you: 0 is the day itself. */
    val birthdayDays: List<Int> = listOf(0, 1, 7),
    /** The minute of the day the reminders come at: 540 is 9:00. */
    val birthdayAt: Int = 540,
    /** Whether anniversaries are reminded too. */
    val birthdayAnniversaries: Boolean = false,
    /** Whether a reminder shows the name while the vault is locked. */
    val birthdayNames: Boolean = true,
    /** The day (yyyy-mm-dd) the reminders were last given, so each day's come once. */
    val birthdayToldOn: String = "",
)

class SettingsStore(private val files: FileStore) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(
        (files.read(FILE)?.let { runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull() } ?: AppSettings())
            .let { if (it.look < LOOK) it.copy(theme = ThemeId.IRIS, look = LOOK) else it }
    )
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    fun update(change: (AppSettings) -> AppSettings) {
        val next = change(_state.value)
        _state.value = next
        files.write(FILE, json.encodeToString(next))
    }

    /** Puts [id] first in the recently used list. */
    fun used(id: String) {
        if (id.isEmpty() || _state.value.recent.firstOrNull() == id) return
        update { it.copy(recent = (listOf(id) + it.recent.filter { r -> r != id }).take(12)) }
    }

    /** Notes that the code [id] has been copied, so its "New" tag never shows again. */
    fun seenCode(id: String) {
        if (id.isEmpty() || id in _state.value.seenCodes) return
        update { it.copy(seenCodes = (listOf(id) + it.seenCodes).take(SEEN_CODES)) }
    }

    /**
     * Notes that the code [id] is the one on show for its platform, whose accounts are [siblings]
     * (ids, [id] among them or not): the platform's card opens on it the next time too.
     */
    fun shownCode(id: String, siblings: List<String> = emptyList()) {
        if (id.isEmpty() || _state.value.shownCodes.firstOrNull() == id) return
        update { it.copy(shownCodes = (listOf(id) + it.shownCodes.filter { s -> s != id && s !in siblings }).take(SEEN_CODES)) }
    }

    companion object {
        /** A code is only new for a day, so the list never needs to be long. */
        const val SEEN_CODES = 200
        const val FILE = "settings.json"
        const val LOOK = 2
        val CLIPBOARD_CHOICES = listOf(15 to "After 15 seconds", 30 to "After 30 seconds", 60 to "After 1 minute", 120 to "After 2 minutes", 300 to "After 5 minutes", 0 to "Never")
        const val VALUES_HIDDEN = 0
        const val VALUES_PLAIN = 1
        const val VALUES_ALL = 2
        val VALUE_CHOICES = listOf(VALUES_HIDDEN to "All hidden", VALUES_PLAIN to "Plain ones shown", VALUES_ALL to "All shown")
        val AUTO_LOCK_CHOICES = listOf(0 to "Right away", 30 to "After 30 seconds", 60 to "After 1 minute", 300 to "After 5 minutes", 900 to "After 15 minutes")
    }
}
