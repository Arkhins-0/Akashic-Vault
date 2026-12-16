package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.RemoteCopy
import com.arkhins.akashic.vault.RemoteValue

/** How one key stands between the vault and the service, judged against the last sync. */
enum class SyncState {
    /** The same on both sides. */
    SAME,
    /** On both sides, but the service won't show its value, and nothing changed here since the last sync. */
    HIDDEN,
    /** Only here, never synced: to send. */
    NEW_HERE,
    /** Only on the service, never synced: to get. */
    NEW_THERE,
    /** Changed here since the last sync: to send. */
    CHANGED_HERE,
    /** Changed on the service since the last sync: to get. */
    CHANGED_THERE,
    /** Changed on both sides, or different with no sync to tell who changed it: the user picks. */
    CONFLICT,
    /** Removed on the service, still here: the user picks. */
    GONE_THERE,
    /** Removed here, still on the service: the user picks. */
    GONE_HERE,
    /** Removed on the service and kept here, marked: nothing to do. */
    MARKED,
    /** On both sides, the service hides the value and here has only the name: waiting for a value to be pasted. */
    EMPTY_HERE,
}

/**
 * Which side wins for one key; [KEEP] keeps a value removed on the service here, marked as
 * removed; [SKIP] leaves it as it is on both sides, still to sync another time.
 */
enum class Side { HERE, THERE, KEEP, SKIP }

class SyncRow(val key: String, val state: SyncState, val here: EnvEntry?, val there: RemoteValue?) {
    /** True when the user has to choose. */
    val asks: Boolean get() = state == SyncState.CONFLICT || state == SyncState.GONE_THERE || state == SyncState.GONE_HERE || hiddenChange
    /** The side that wins without asking; null when nothing moves or the user must choose. */
    val default: Side? get() = when (state) {
        // An empty value is never sent: it is a name waiting for its value.
        SyncState.NEW_HERE, SyncState.CHANGED_HERE -> if (here?.value.isNullOrEmpty()) null else Side.HERE
        // A hidden value comes as its name, to paste the value into.
        SyncState.NEW_THERE -> Side.THERE
        SyncState.CHANGED_THERE -> if (there?.value == null) null else Side.THERE
        else -> null
    }
    /** Changed on the service, but the service won't show the new value. */
    val hiddenChange: Boolean get() = state == SyncState.CHANGED_THERE && there?.value == null
    val moves: Boolean get() = asks || default != null
    /** Something changed on the service's side since the last sync. */
    val changedThere: Boolean get() = state == SyncState.NEW_THERE || state == SyncState.CHANGED_THERE || state == SyncState.CONFLICT || state == SyncState.GONE_THERE
}

/** What a sync does: the set's new entries, the values to write on the service, and those to remove there. */
class SyncPlan(
    val entries: List<EnvEntry>,
    val send: List<Pair<EnvEntry, RemoteValue?>>,
    val remove: List<RemoteValue>,
    val got: Int,
    val droppedHere: Int,
) {
    val isEmpty: Boolean get() = send.isEmpty() && remove.isEmpty() && got == 0 && droppedHere == 0
}

/**
 * Compares a set's values with a service's, three ways: here, there, and the copy from the last
 * sync. Only secret entries take part; a set's plain entries are its own settings.
 */
object RemoteSync {
    /**
     * A tile's few words for how a set stands with its service, and whether it needs the user to
     * choose; null when nothing differs. [never] is a set with no sync behind it. A value changed
     * here counts as much as one changed there.
     */
    fun standing(rows: List<SyncRow>, never: Boolean): Pair<String, Boolean>? {
        val asks = rows.count { it.asks }
        val get = rows.count { !it.asks && it.default == Side.THERE }
        val send = rows.count { !it.asks && it.default == Side.HERE }
        val moves = asks + get + send
        return when {
            moves == 0 -> null
            never -> (if (moves == 1) "1 differs" else "$moves differ") to false
            asks == moves -> (if (asks == 1) "1 conflict" else "$asks conflicts") to true
            asks > 0 -> "$moves to sync" to true
            get > 0 && send > 0 -> "$moves to sync" to false
            send > 0 -> "$send to send" to false
            else -> "$get to get" to false
        }
    }

    /**
     * When a service says it last changed a value, in milliseconds: GitHub writes a date
     * ("2026-12-14T04:19:42Z"), Vercel a number. Null when there is nothing to read.
     */
    fun stampMillis(stamp: String): Long? {
        val s = stamp.trim()
        if (s.isEmpty()) return null
        s.toLongOrNull()?.let { return if (it <= 0) null else if (it < 100_000_000_000L) it * 1000 else it }
        val m = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})?$""").find(s) ?: return null
        val part = m.groupValues.subList(1, 7).map { it.toLong() }
        val year = part[0]; val month = part[1]; val day = part[2]; val hour = part[3]; val minute = part[4]; val second = part[5]
        if (month !in 1..12 || day !in 1..31) return null
        // Days from the civil date (Howard Hinnant), so common code needs no date library.
        val y = year - if (month <= 2) 1 else 0
        val era = y.floorDiv(400L)
        val yoe = y - era * 400
        val doy = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1
        val days = era * 146097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719468
        val zone = m.groupValues[7].takeIf { it.length > 1 }?.let { z ->
            val digits = z.drop(1).replace(":", "")
            (if (z[0] == '-') -1 else 1) * (digits.take(2).toLong() * 60 + digits.drop(2).toLong())
        } ?: 0L
        return ((days * 24 + hour) * 60 + minute - zone) * 60_000 + second * 1000
    }

    /**
     * A value without the blank lines and spaces around it: a JSON pasted with an empty line on top
     * is the same JSON, here and on the service.
     */
    fun bare(value: String?): String? = value?.trim()

    /** Two values that are the same once the blank lines around them are set aside. */
    fun same(a: String?, b: String?): Boolean = bare(a) == bare(b)

    /**
     * Sync's choices: a value changed on both sides goes the way of the newer change, by the time
     * it changed here ([changedAt]) and the service's stamp. One the service hides can only be sent.
     * A conflict with no time on one side, and a value removed on one side, still ask.
     */
    fun newest(rows: List<SyncRow>, changedAt: Map<String, Long>): Map<String, Side> = rows.filter { it.state == SyncState.CONFLICT }.mapNotNull { r ->
        val mine = changedAt[r.key] ?: return@mapNotNull null
        val theirs = stampMillis(r.there?.stamp.orEmpty()) ?: return@mapNotNull null
        when {
            mine >= theirs && !r.here?.value.isNullOrEmpty() -> r.key to Side.HERE
            mine < theirs && r.there?.value != null -> r.key to Side.THERE
            else -> null
        }
    }.toMap()

    /** How a name is matched across sides: GitHub stores names in capitals, so its sets match them without case ([fold]). */
    fun nameOf(key: String, fold: Boolean): String = if (fold) key.uppercase() else key

    fun rows(here: List<EnvEntry>, synced: RemoteCopy?, there: List<RemoteValue>, include: (EnvEntry) -> Boolean = { it.secret }, fold: Boolean = false): List<SyncRow> {
        val h = here.filter { include(it) && it.key.isNotBlank() }.associateBy { nameOf(it.key, fold) }
        val t = there.associateBy { nameOf(it.key, fold) }
        val b = synced?.values?.associateBy { nameOf(it.key, fold) }
        return (h.keys + t.keys).distinct().sortedBy { it.lowercase() }.map { name ->
            val mine = h[name]; val theirs = t[name]; val base = b?.get(name)
            // The row goes by the name used here, so the plan finds its entry.
            val key = mine?.key ?: theirs?.key ?: name
            val state = when {
                mine != null && theirs != null -> when {
                    // The service hides the value: a change here shows against the base, one there by its stamp.
                    theirs.value == null && mine.value.isEmpty() -> SyncState.EMPTY_HERE
                    theirs.value == null -> {
                        // A base with no value means the name came alone: a value typed in later fills it, it isn't a change.
                        val mineChanged = !base?.value.isNullOrEmpty() && !same(base?.value, mine.value)
                        val theirsChanged = base != null && base.stamp.isNotEmpty() && theirs.stamp.isNotEmpty() && base.stamp != theirs.stamp
                        when {
                            mineChanged && theirsChanged -> SyncState.CONFLICT
                            mineChanged -> SyncState.CHANGED_HERE
                            theirsChanged -> SyncState.CHANGED_THERE
                            else -> SyncState.HIDDEN
                        }
                    }
                    same(mine.value, theirs.value) -> SyncState.SAME
                    // Emptied here: nothing to send, so the service's value is one to get back.
                    mine.value.isEmpty() -> SyncState.CHANGED_THERE
                    base == null -> SyncState.CONFLICT
                    same(base.value, mine.value) -> SyncState.CHANGED_THERE
                    same(base.value, theirs.value) -> SyncState.CHANGED_HERE
                    else -> SyncState.CONFLICT
                }
                mine != null -> if (mine.gone) SyncState.MARKED else if (base != null) SyncState.GONE_THERE else SyncState.NEW_HERE
                else -> if (base != null) SyncState.GONE_HERE else SyncState.NEW_THERE
            }
            SyncRow(key, state, mine, theirs)
        }
    }

    /** The sync for these rows, each key going the way [choices] says, or its default. */
    fun plan(
        here: List<EnvEntry>, rows: List<SyncRow>, choices: Map<String, Side>,
        include: (EnvEntry) -> Boolean = { it.secret },
        /** Whether a value got from the service is kept as a secret here. */
        gotSecret: (RemoteValue) -> Boolean = { true },
    ): SyncPlan {
        var entries = here
        val send = mutableListOf<Pair<EnvEntry, RemoteValue?>>()
        val remove = mutableListOf<RemoteValue>()
        var got = 0; var dropped = 0
        rows.forEach { r ->
            when (choices[r.key] ?: r.default) {
                Side.KEEP -> if (r.here != null) entries = entries.map { if (include(it) && it.key == r.key) it.copy(gone = true) else it }
                Side.HERE -> when {
                    r.here != null -> {
                        send += r.here.copy(gone = false) to r.there
                        if (r.here.gone) entries = entries.map { if (include(it) && it.key == r.key) it.copy(gone = false) else it }
                    }
                    r.there != null -> remove += r.there
                }
                Side.THERE -> when {
                    r.there?.value != null -> {
                        val v = r.there.value
                        entries = if (entries.any { include(it) && it.key == r.key }) entries.map { if (include(it) && it.key == r.key) it.copy(value = v, gone = false) else it }
                        else entries + EnvEntry(r.key, v, secret = gotSecret(r.there), plain = r.there.plain)
                        got++
                    }
                    r.there != null && r.here == null -> { entries = entries + EnvEntry(r.key, "", secret = gotSecret(r.there), plain = r.there.plain); got++ }
                    r.there == null && r.here != null -> { entries = entries.filterNot { include(it) && it.key == r.key }; dropped++ }
                }
                Side.SKIP, null -> {}
            }
        }
        return SyncPlan(entries, send, remove, got, dropped)
    }

    /**
     * One answer for everything. Pull ([Side.THERE]) takes every change made on the service and
     * leaves changes made here for later; push ([Side.HERE]) sends everything here and leaves what
     * exists only on the service alone. Nothing that exists on one side only is removed unless it
     * was removed since the last sync.
     */
    fun preset(rows: List<SyncRow>, side: Side): Map<String, Side> = rows.filter { it.moves }.associate { r ->
        r.key to when (side) {
            Side.THERE -> if (r.state == SyncState.NEW_HERE || r.state == SyncState.CHANGED_HERE) Side.SKIP else Side.THERE
            Side.HERE -> if (r.state == SyncState.NEW_THERE) Side.SKIP else if (r.here?.value.isNullOrEmpty() && r.here != null) Side.SKIP else Side.HERE
            else -> side
        }
    }

    /**
     * The copy to keep after a sync in which [skipped] keys were left alone: those keep their
     * old base, so they still show as waiting next time.
     */
    fun baseAfterSkipping(there: List<RemoteValue>, here: List<EnvEntry>, at: Long, include: (EnvEntry) -> Boolean, old: RemoteCopy?, skipped: Set<String>, fold: Boolean = false): RemoteCopy {
        val fresh = baseAfter(there, here, at, include, fold)
        if (skipped.isEmpty()) return fresh
        val skip = skipped.map { nameOf(it, fold) }.toSet()
        val before = old?.values?.associateBy { nameOf(it.key, fold) }.orEmpty()
        val kept = fresh.values.mapNotNull { v -> val k = nameOf(v.key, fold); if (k in skip) before[k] else v } +
            skip.mapNotNull { k -> before[k]?.takeIf { fresh.values.none { nameOf(it.key, fold) == k } } }
        return RemoteCopy(at, kept)
    }

    /**
     * The copy to keep after a sync that wrote only some of its values (one was refused, or it
     * was stopped): names that went through take what the service holds now, the rest keep
     * their old base so they still show as waiting rather than as changed on both sides.
     */
    fun baseAfterPartial(there: List<RemoteValue>, here: List<EnvEntry>, at: Long, include: (EnvEntry) -> Boolean, old: RemoteCopy?, done: Set<String>, fold: Boolean = false): RemoteCopy {
        val fresh = baseAfter(there, here, at, include, fold).values.associateBy { nameOf(it.key, fold) }
        val went = done.map { nameOf(it, fold) }.toSet()
        val before = old?.values?.associateBy { nameOf(it.key, fold) }.orEmpty()
        val names = (fresh.keys + before.keys).distinct()
        return RemoteCopy(at, names.mapNotNull { k -> if (k in went) fresh[k] else before[k] })
    }

    /**
     * The copy to keep when a look at the service finds nothing to send, get or ask about and no
     * sync was ever made: the two are in step, which is all a sync would have left. Null when a
     * copy is already kept, or when something differs.
     */
    fun inStep(here: List<EnvEntry>, synced: RemoteCopy?, there: List<RemoteValue>, at: Long, include: (EnvEntry) -> Boolean = { it.secret }, fold: Boolean = false): RemoteCopy? =
        if (synced == null && rows(here, null, there, include, fold).none { it.moves }) baseAfter(there, here, at, include, fold) else null

    /** The entries shown openly where the service shows them openly ([RemoteValue.plain]) and hidden where it doesn't. Itself when nothing changed. */
    fun showPlain(entries: List<EnvEntry>, there: List<RemoteValue>, fold: Boolean = false): List<EnvEntry> {
        val t = there.associateBy { nameOf(it.key, fold) }
        if (entries.none { e -> t[nameOf(e.key, fold)]?.let { it.plain != e.plain } == true }) return entries
        return entries.map { e -> t[nameOf(e.key, fold)]?.takeIf { it.plain != e.plain }?.let { e.copy(plain = it.plain) } ?: e }
    }

    /** The entries with the "removed" mark taken off each name the service holds again. Itself when none is marked. */
    fun unmark(entries: List<EnvEntry>, there: List<RemoteValue>, include: (EnvEntry) -> Boolean = { it.secret }, fold: Boolean = false): List<EnvEntry> {
        if (entries.none { it.gone }) return entries
        val names = there.map { nameOf(it.key, fold) }.toSet()
        return entries.map { if (it.gone && include(it) && nameOf(it.key, fold) in names) it.copy(gone = false) else it }
    }

    /** The names here that wait for a value: hidden on the service, so only the name came. */
    fun emptyNames(entries: List<EnvEntry>, include: (EnvEntry) -> Boolean = { it.secret }): List<String> =
        entries.filter { include(it) && it.secret && it.key.isNotBlank() && it.value.isEmpty() && !it.gone }.map { it.key }

    /**
     * Pasted values for names that had none. The copy from the last sync takes them too, so they
     * count as the service's own values and aren't sent back as changes.
     */
    fun fill(entries: List<EnvEntry>, synced: RemoteCopy?, values: Map<String, String>, fold: Boolean = false): Pair<List<EnvEntry>, RemoteCopy?> {
        val v = values.filterValues { it.isNotEmpty() }.mapKeys { nameOf(it.key, fold) }
        val filled = entries.map { e -> if (e.value.isEmpty()) v[nameOf(e.key, fold)]?.let { e.copy(value = it) } ?: e else e }
        // Only what the service hides: an empty value it shows is its real value, and a pasted one is a change to send.
        val base = synced?.let { c -> c.copy(values = c.values.map { r -> if (r.value == null || (r.sensitive && r.value.isEmpty())) v[nameOf(r.key, fold)]?.let { r.copy(value = it) } ?: r else r }) }
        return filled to base
    }

    /**
     * The copy to keep after a sync: what the service holds now, with each value it hides filled
     * in from here, so a later change here can still be told apart.
     */
    fun baseAfter(there: List<RemoteValue>, here: List<EnvEntry>, at: Long, include: (EnvEntry) -> Boolean = { it.secret }, fold: Boolean = false): RemoteCopy {
        val mine = here.filter(include).associateBy { nameOf(it.key, fold) }
        return RemoteCopy(at, there.map { if (it.value == null) it.copy(value = mine[nameOf(it.key, fold)]?.value) else it })
    }
}
