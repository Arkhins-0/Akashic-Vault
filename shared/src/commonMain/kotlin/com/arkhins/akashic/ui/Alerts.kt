package com.arkhins.akashic.ui

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.RemoteValue

/**
 * What Akashic can tell you about. Each can be turned off on the Notifications page. Akashic
 * looks while the vault is open; with the hourly check on (see Background.kt) it also looks every
 * hour while it's locked, for all but [SYNC_FAILED]: syncing needs the vault open.
 */
enum class AlertKind(val label: String, val detail: String) {
    SERVICE_CHANGED("A value changed", "On GitHub or Vercel, for a config that syncs"),
    PROJECT_GONE("A project was deleted", "A Vercel project the vault keeps values for"),
    SYNC_FAILED("Sync stopped", "This device couldn't sync with your account"),
    BACKUP_OLD("Backup is old", "No backup file saved for 30 days"),
    UPDATE("New version", "A newer Akashic is ready to install"),
    TOKEN_NEW("A new token", "A token made on Vercel, Cloudflare or Neon, by its name"),
    FREE_LIMIT("Free plan limits", "A Neon project near its limit, a Supabase project paused"),
    BIRTHDAY("Birthdays", "On the days picked in Contacts settings"),
}

/**
 * Something that happened. [open] says which page it leads to: "set:<id>", "checkup", "account",
 * "backup", "update" or "notifications". Kept in memory only, so names never reach the settings file.
 */
data class Alert(val id: Int, val kind: AlertKind, val title: String, val text: String, val open: String, val at: Long = nowMillis())

/** How long the same alert stays quiet after it was shown once. */
internal const val ALERT_QUIET_MS = 6 * 60 * 60_000L

/** How old a backup may get before Akashic says so, and how often it says it. */
internal const val BACKUP_OLD_MS = 30L * 24 * 60 * 60_000L
internal const val BACKUP_NAG_MS = 24L * 60 * 60_000L

/** The most alerts kept in the Recent list. */
internal const val ALERTS_KEPT = 30

/** True when an alert like [next] (same kind, page and title) was shown within [ALERT_QUIET_MS]. */
internal fun repeats(recent: List<Alert>, next: Alert): Boolean =
    recent.any { it.kind == next.kind && it.open == next.open && it.title == next.title && next.at - it.at < ALERT_QUIET_MS }

/**
 * The values that changed between two looks at a service, by name: added, removed, given a new
 * date, or holding another value. A value the service showed one time and kept hidden the next
 * (Vercel reads each encrypted value on its own, and one of those reads can fail) didn't change:
 * only whether it could be read did. With a date on both sides, the date alone decides.
 */
internal fun changedNames(before: List<RemoteValue>, after: List<RemoteValue>): List<String> {
    val a = before.associateBy { it.key.uppercase() }
    val b = after.associateBy { it.key.uppercase() }
    return (a.keys + b.keys).filter { k ->
        val x = a[k]; val y = b[k]
        when {
            x == null || y == null -> true
            x.stamp.isNotEmpty() && y.stamp.isNotEmpty() -> x.stamp != y.stamp
            x.stamp != y.stamp -> true
            x.value == null || y.value == null -> false
            else -> x.value != y.value
        }
    }.map { k -> (b[k] ?: a[k])!!.key }.sorted()
}

/** "3 values: API_KEY, DB_URL and 1 more", naming at most two. */
internal fun changedLine(names: List<String>): String {
    val shown = names.take(2).joinToString(", ")
    val more = names.size - 2
    val head = if (names.size == 1) "1 value" else "${names.size} values"
    return if (more > 0) "$head: $shown and $more more" else "$head: $shown"
}

/** True when a backup reminder is due: never saved or older than [BACKUP_OLD_MS], and not said in the last day. */
internal fun backupDue(lastBackupAt: Long, nagAt: Long, now: Long): Boolean =
    now - lastBackupAt >= BACKUP_OLD_MS && now - nagAt >= BACKUP_NAG_MS
