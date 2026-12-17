package com.arkhins.akashic.ui

import com.arkhins.akashic.otp.OtpAlgorithm
import com.arkhins.akashic.platform.hmac
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.ActionsScope
import com.arkhins.akashic.sync.GitHubClient
import com.arkhins.akashic.sync.Http
import com.arkhins.akashic.sync.VercelClient
import com.arkhins.akashic.vault.RemoteValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The hourly check: what Akashic can look at while the vault is locked. The vault itself is never
// opened for it. With the check turned on, a copy of the GitHub and Vercel sign-ins and a list of
// the places to look at are kept in a box that the device's secure hardware locks (see
// Platform.deviceBox); turning the check off deletes the box.

/** One place on a service the hourly check looks at. */
@Serializable
data class WatchedPlace(
    val setId: String,
    /** "akashic-web · Production": names the place in a notification. */
    val title: String,
    /** "GitHub" or "Vercel". */
    val service: String,
    /** GitHub: the repo ("owner/name") and its environment. Vercel: the project's id, the target and the preview branch. */
    val project: String,
    val environment: String = "",
    val branch: String = "",
    /** What the place held at the last look: a mark per name, never a name or a value. Null before the first look. */
    val marks: Map<String, String>? = null,
)

/** Everything the hourly check needs while the vault is locked. */
@Serializable
data class WatchList(
    /** Mixed into every mark, so marks can't be compared across devices or guessed from a name. */
    val salt: String,
    val github: String = "",
    val vercel: String = "",
    val vercelTeam: String = "",
    val places: List<WatchedPlace> = emptyList(),
    /** Vercel projects the vault points at, id to name, to notice one deleted. */
    val projects: Map<String, String> = emptyMap(),
    /** Deleted projects already told about. */
    val told: List<String> = emptyList(),
    /** How many items the vault holds: an empty vault isn't reminded to back up. */
    val items: Int = 0,
    /**
     * People with a birthday or anniversary, cut down to what a reminder needs (name, one number, the days),
     * so reminders come while the vault is locked. Empty with birthday reminders off.
     */
    val birthdays: List<com.arkhins.akashic.vault.ContactItem> = emptyList(),
)

/** Something the hourly check found. */
class Found(val kind: AlertKind, val title: String, val text: String, val open: String)

object Background {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(list: WatchList): String = json.encodeToString(WatchList.serializer(), list)
    fun decode(text: String): WatchList? = runCatching { json.decodeFromString(WatchList.serializer(), text) }.getOrNull()

    private fun mark(salt: String, text: String): String =
        hmac(OtpAlgorithm.SHA256, salt.encodeToByteArray(), text.encodeToByteArray()).take(12).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    private fun nameMark(salt: String, v: RemoteValue) = mark(salt, "n:" + v.key.uppercase())

    /** A mark per name for what a place holds: it changes when the value or its date does. Beside it, a mark of the date alone. */
    fun marks(salt: String, values: List<RemoteValue>): Map<String, String> =
        values.associate { nameMark(salt, it) to valueMark(salt, it.value, it.stamp) } +
            values.filter { it.stamp.isNotEmpty() }.associate { nameMark(salt, it) + DATE to mark(salt, "d:" + it.stamp) }

    /** Ends the key of a date mark. */
    private const val DATE = "#d"

    private fun valueMark(salt: String, value: String?, stamp: String) = mark(salt, "v:" + (value ?: "") + "\u0000" + stamp)

    /** "2 values: API_KEY, DB_URL", "1 value removed", or both. */
    internal fun line(names: List<String>, removed: Int): String {
        val gone = if (removed == 0) "" else if (removed == 1) "1 value removed" else "$removed values removed"
        return listOf(if (names.isEmpty()) "" else changedLine(names), gone).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    /**
     * Looks at every place of [list] and at the Vercel project list. Returns the list with what
     * was seen now, and what changed since the look before. A place that can't be reached keeps
     * its marks and says nothing. Kinds in [off] aren't looked for.
     */
    suspend fun check(list: WatchList, http: Http, off: Set<String> = emptySet()): Pair<WatchList, List<Found>> {
        val found = mutableListOf<Found>()
        var next = list
        val github = GitHubClient(http)
        val vercel = VercelClient(http)
        val team = list.vercelTeam.takeIf { it.isNotBlank() }
        if (AlertKind.SERVICE_CHANGED.name !in off) {
            next = next.copy(places = list.places.map { p ->
                val values = try {
                    when {
                        p.service == "GitHub" && list.github.isNotBlank() -> ActionsScope.of(p.project, p.environment)?.let { githubValues(github, list.github, it) }
                        p.service == "Vercel" && list.vercel.isNotBlank() -> vercelValues(vercel, list.vercel, p.project, team, p.environment, p.branch)
                        else -> null
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null } ?: return@map p
                val now = marks(list.salt, values)
                val before = p.marks
                // Only a change since the last look counts; the first look has nothing to compare.
                if (before != null && before != now) {
                    // A value the service used to hide and now shows, with the same date, didn't change:
                    // only how much of it can be read did (Vercel's encrypted values, readable again).
                    val names = values.filter { v ->
                        val n = nameMark(list.salt, v)
                        val was = before[n] ?: return@filter true
                        val wasDate = before[n + DATE]; val nowDate = now[n + DATE]
                        when {
                            // Both looks have its date: the date alone says whether it changed.
                            wasDate != null && nowDate != null -> wasDate != nowDate
                            // Hidden now, or hidden before with the same date: only how much could be read changed.
                            v.value == null -> false
                            was == valueMark(list.salt, null, v.stamp) -> false
                            else -> was != now[n]
                        }
                    }.map { it.key }.sorted()
                    val removed = before.keys.count { !it.endsWith(DATE) && it !in now }
                    if (names.isNotEmpty() || removed > 0) found += Found(AlertKind.SERVICE_CHANGED, "${p.title} changed on ${p.service}", line(names, removed), "set:${p.setId}")
                }
                p.copy(marks = now)
            })
        }
        if (AlertKind.PROJECT_GONE.name !in off && list.vercel.isNotBlank() && list.projects.isNotEmpty()) {
            val all = try { vercel.projects(list.vercel, team) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
            // Nothing is called gone on thin evidence: a full page may have more behind it, and an
            // empty answer where several projects were is more likely a token that sees less.
            if (all != null && all.size < VercelClient.PAGE && !(all.isEmpty() && list.projects.size > 1)) {
                val ids = all.map { it.id }.toSet()
                val gone = list.projects.filterKeys { it !in ids && it !in list.told }
                gone.values.forEach { name -> found += Found(AlertKind.PROJECT_GONE, "$name was deleted on Vercel", "Open Akashic to see what it kept", "checkup") }
                if (gone.isNotEmpty()) next = next.copy(told = list.told + gone.keys)
            }
        }
        return next to found
    }
}

/** A GitHub Actions place's secrets and variables. GitHub never gives secret values back, so a secret changed there shows by its date. */
internal suspend fun githubValues(client: GitHubClient, token: String, target: ActionsScope): List<RemoteValue> {
    val secrets = client.secrets(token, target).map { RemoteValue(it.name, null, it.name, sensitive = true, stamp = it.updatedAt) }
    val vars = client.variables(token, target).map { RemoteValue(it.name, it.value, it.name, sensitive = false, stamp = it.updatedAt, plain = true) }
    return (secrets + vars).distinctBy { it.key }
}

/** One environment (and preview branch) of a Vercel project. */
internal suspend fun vercelValues(client: VercelClient, token: String, project: String, team: String?, target: String, branch: String): List<RemoteValue> =
    client.envs(token, project, team).filter { it.usedIn(target, branch) }.map { it.remote() }

/** The least of each person a birthday reminder needs, for the watch list. */
internal fun birthdayMarks(people: List<com.arkhins.akashic.vault.ContactItem>, anniversaries: Boolean): List<com.arkhins.akashic.vault.ContactItem> =
    people.filter { c -> c.birthday?.valid == true || (anniversaries && c.anniversary != null) }.map { c ->
        com.arkhins.akashic.vault.ContactItem(
            id = c.id, first = c.name, phones = c.phones.take(1), birthday = c.birthday?.takeIf { it.valid },
            events = if (anniversaries) listOfNotNull(c.anniversary) else emptyList(),
        )
    }

/**
 * Birthday reminders, once a day from the minute set in Contacts settings: whoever is due on the days picked.
 * Reads the vault when it's open and the watch list's copy when it's locked. Run often; it does its work once a day.
 */
suspend fun birthdayCheck(state: AppState) {
    val s = state.settings.state.value
    if (!s.birthdayReminders || AlertKind.BIRTHDAY.name in s.notifyOff) return
    val now = com.arkhins.akashic.platform.localNow()
    val stamp = "${now[0]}-${now[1].toString().padStart(2, '0')}-${now[2].toString().padStart(2, '0')}"
    if (s.birthdayToldOn == stamp || now[3] < s.birthdayAt) return
    val people = if (state.vault.unlocked.value) state.vault.contacts.value
        else state.platform.deviceBox?.read()?.let(Background::decode)?.birthdays ?: return
    state.settings.update { it.copy(birthdayToldOn = stamp) }
    val today = com.arkhins.akashic.vault.Birthdays.Day(now[0], now[1], now[2])
    com.arkhins.akashic.vault.Birthdays.due(people, today, s.birthdayDays.toSet(), s.birthdayAnniversaries).forEach { u ->
        val (title, text) = com.arkhins.akashic.vault.Birthdays.notice(u)
        val open = "contact:${u.contact.id}"
        if (s.birthdayNames) state.alert(AlertKind.BIRTHDAY, title, text, open)
        else {
            val what = if (u.anniversary) "An anniversary" else "A birthday"
            state.alert(AlertKind.BIRTHDAY, when (u.inDays) { 0 -> "$what today"; 1 -> "$what tomorrow"; else -> "$what in ${u.inDays} days" }, "Open Akashic to see whose", open)
        }
    }
}

/**
 * One hourly look, started by the device while Akashic isn't in front. With the vault open (the
 * app is only in the background) the usual look runs; with it locked, the watch list's places are
 * read with the sign-ins kept for this. Then the backup's age and, through [newerVersion], a new
 * release. Everything found goes out as an alert.
 */
suspend fun hourlyCheck(state: AppState, newerVersion: suspend () -> String? = { null }) {
    val s = state.settings.state.value
    if (!s.backgroundChecks) return
    val now = nowMillis()
    var items = 0
    if (state.vault.unlocked.value) {
        val v = state.vault
        items = v.savedCount()
        // In front, the app's own look every few minutes already does this.
        if (!state.platform.inFront) { state.watch.checkAll(); state.saveWatchList() }
    } else {
        val box = state.platform.deviceBox
        val http = state.platform.http
        val list = box?.read()?.let(Background::decode)
        if (box != null && http != null && list != null) {
            items = list.items
            val (next, found) = Background.check(list, http, s.notifyOff.toSet())
            // Opened meanwhile, the vault has written a fresher list: that one stays.
            if (!state.vault.unlocked.value && next != list) box.write(Background.encode(next))
            found.forEach { state.alert(it.kind, it.title, it.text, it.open) }
        }
    }
    if (items > 0 && !state.setupInProgress && backupDue(s.lastBackupAt, s.backupNagAt, now)) {
        state.settings.update { it.copy(backupNagAt = now) }
        state.alert(AlertKind.BACKUP_OLD, if (s.lastBackupAt == 0L) "No backup yet" else "Backup is over a month old", "Save a backup file somewhere safe", "backup")
    }
    val version = runCatching { newerVersion() }.getOrNull()
    if (version != null && version != s.toldVersion) {
        state.settings.update { it.copy(toldVersion = version) }
        state.alert(AlertKind.UPDATE, "Akashic $version is ready", "Tap to update", "update")
    }
    state.settings.update { it.copy(hourlyAt = now) }
}
