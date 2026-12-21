package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile

/*
 * What a value meets elsewhere in the vault, found while it is being typed or pasted and not
 * only later in the checkup: the same name holding another value, the same value under another
 * name, and empty names that a value saved elsewhere can fill.
 */

/** A set said in full: "zz-app · Vercel · Production". */
fun EnvFile.fullPlace(): String = listOf(fullName(), scopeName()).filter { it.isNotBlank() }.joinToString(" · ")

/** Whether two sets of one project are for the same app of it: the same app, or the same repo, or one of them kept for the whole project. */
private fun sameApp(a: EnvFile, b: EnvFile): Boolean {
    fun repoOf(s: EnvFile) = if (s.serviceKind == Service.GITHUB) s.project else s.repo
    val apps = a.app.isBlank() || b.app.isBlank() || a.app == b.app
    val repos = repoOf(a).isBlank() || repoOf(b).isBlank() || repoOf(a).equals(repoOf(b), true)
    return apps && repos
}

/** What every app of a Firebase project shares; the rest (apiKey, appId, measurementId…) is each app's own. */
private val FIREBASE_SHARED = setOf("projectid", "messagingsenderid", "storagebucket", "authdomain", "databaseurl")

/** Two Firebase sets that are different apps: the Android app and the web app, or two apps told apart by name. */
private fun otherFirebaseApp(a: EnvFile, b: EnvFile): Boolean =
    a.serviceKind == Service.FIREBASE && b.serviceKind == Service.FIREBASE &&
        !(a.environment.equals(b.environment, true) && a.label.trim().equals(b.label.trim(), true))

/** Something a value being entered runs into elsewhere in the vault. */
data class Clash(
    /** The name being entered. */
    val key: String,
    /** True: the same name holds another value there. False: the same value is saved there under [otherName]. */
    val otherValue: Boolean,
    /** What it is called there. */
    val otherName: String,
    /** Where: "zz-app · Vercel · Production". */
    val where: String,
    /** The value held there, to take over ([otherValue] only). */
    val value: String = "",
    val itemId: String = "",
)

object Clashes {
    /**
     * Names in [entries] that another set of the same project, for the same app and the same
     * stage (production, preview or development), holds with a different value. [self] is the set
     * being written; its id is "" while it is new. Values meant for different stages may differ,
     * so those are not compared.
     */
    fun otherValues(entries: List<EnvEntry>, self: EnvFile, all: List<EnvFile>): List<Clash> {
        val stage = Checkup.stage(self) ?: return emptyList()
        if (self.projectId.isBlank()) return emptyList()
        val near = all.filter {
            it.id != self.id && it.projectId == self.projectId && Checkup.stage(it) == stage && sameApp(it, self) &&
                // The set this one would replace is itself, not another place.
                !(it.kind == self.kind && it.project.equals(self.project, true) && it.environment.equals(self.environment, true))
        }
        return entries.filter { it.key.isNotBlank() && it.value.isNotBlank() }.flatMap { e ->
            near.mapNotNull { s ->
                val there = s.entries.firstOrNull { it.key.equals(e.key, true) && it.value.isNotBlank() && !it.gone } ?: return@mapNotNull null
                if (sameValueKey(there.value) == sameValueKey(e.value)) null else Clash(e.key, true, there.key, s.fullPlace(), there.value, s.id)
            }
        }
    }

    /**
     * Values in [entries] that a set already holds under another name, however they are written
     * (a key file as JSON here and as base64 there). [index] is [ValueLinks.index]; [canonical]
     * can be a remembering one, since working it out for a long value is slow.
     */
    fun otherNames(
        entries: List<EnvEntry>, selfId: String, index: Map<String, List<ValuePlace>>,
        canonical: (String) -> String? = { ValueLinks.canonical(it)?.first },
    ): List<Clash> =
        entries.filter { it.key.isNotBlank() && it.value.isNotBlank() && (it.secret || it.value.length >= 20) }.mapNotNull { e ->
            val what = canonical(e.value) ?: return@mapNotNull null
            val other = index[what].orEmpty().firstOrNull { it.kind == PlaceKind.SET && it.itemId != selfId && !it.name.equals(e.key, true) }
                ?: return@mapNotNull null
            Clash(e.key, false, other.name, other.where, itemId = other.itemId)
        }
}

/** A value the vault holds for an empty name, and the set it comes from. */
data class FillOption(
    val value: String,
    val setId: String,
    /** The set it comes from: "zz · .env · prod". */
    val from: String,
    /** Why to look before taking it: "for another environment", "not in a project". "" when it fits as it is. */
    val caution: String = "",
) {
    /** It is safe to take without asking: the same project and app, and not for another stage. */
    val fits: Boolean get() = caution.isEmpty()
}

/** One empty name of a set and the values that could fill it, the best first, one per different value. */
data class FillRow(val key: String, val options: List<FillOption>) {
    /** Ticked to begin with: the best value fits, and no other fitting source says otherwise. */
    val sure: Boolean get() = options.first().fits && options.count { it.fits } == 1
}

/** A set with empty names the vault can fill. */
data class FillTarget(val set: EnvFile, val rows: List<FillRow>)

/**
 * Empty names and the values that fit them. GitHub never shows a secret and Vercel hides a
 * sensitive value, so their sets arrive as names only; a .env file saved for the same project
 * often holds exactly those values under exactly those names.
 */
object Fill {
    fun isEmpty(e: EnvEntry) = e.key.isNotBlank() && e.value.isEmpty() && !e.gone

    /** [target]'s empty names that another set holds a value for. A set outside any project looks among the other sets outside any project. */
    fun forSet(target: EnvFile, all: List<EnvFile>): List<FillRow> {
        val empties = target.entries.filter(::isEmpty)
        if (empties.isEmpty()) return emptyList()
        val stage = Checkup.stage(target)
        val linked = target.projectId.isNotBlank()
        val sources = all.filter { it.id != target.id && it.projectId == target.projectId && (!linked || sameApp(it, target)) }
        return empties.mapNotNull { e ->
            val options = sources.mapNotNull { s ->
                // Another app of the Firebase project has its own key and app ID; only the project's values carry over.
                if (otherFirebaseApp(s, target) && e.key.lowercase() !in FIREBASE_SHARED) return@mapNotNull null
                val there = s.entries.firstOrNull { it.key.equals(e.key, true) && it.value.isNotEmpty() && !it.gone } ?: return@mapNotNull null
                val theirs = Checkup.stage(s)
                val caution = when {
                    !linked -> "not in a project"
                    stage != null && theirs != null && stage != theirs -> "for another environment"
                    else -> ""
                }
                Triple(FillOption(there.value, s.id, s.fullPlace(), caution), s.serviceKind == Service.ENV, s.updatedAt)
            // The best source of each value: one that fits, then a .env file (the usual origin), then the newest.
            }.sortedWith(compareBy({ !it.first.fits }, { !it.second }, { -it.third })).map { it.first }.distinctBy { it.value }
            if (options.isEmpty()) null else FillRow(e.key, options)
        }
    }

    /** Every set in [sets] with empty names the vault can fill. */
    fun targets(sets: List<EnvFile>, all: List<EnvFile>): List<FillTarget> =
        sets.mapNotNull { s -> forSet(s, all).takeIf { it.isNotEmpty() }?.let { FillTarget(s, it) } }

    /** The sets whose empty names [source] can fill, with only what it gives. */
    fun fromSet(source: EnvFile, all: List<EnvFile>): List<FillTarget> =
        all.filter { it.id != source.id }.mapNotNull { t -> forSet(t, listOf(source)).takeIf { it.isNotEmpty() }?.let { FillTarget(t, it) } }

    /**
     * [set] with [picks] (name to value) written into its empty names. The copy from the last
     * sync takes them too, like values pasted by hand: they count as the service's own.
     */
    fun apply(set: EnvFile, picks: Map<String, String>): EnvFile {
        val (entries, base) = RemoteSync.fill(set.entries, set.synced, picks, fold = set.serviceKind == Service.GITHUB)
        return set.copy(entries = entries, synced = base)
    }
}

/** A value a .env file holds that no place of its app does. */
data class Missing(
    val key: String,
    val value: String,
    /** It reads like a setting for this computer (PORT, a localhost address), so it starts as "only here". */
    val local: Boolean,
)

/**
 * A .env file, the values of it that have no home yet, and the [places] one could go to: the
 * hosting and the repo's Actions of the same app and stage, hosting first.
 */
data class MissingTarget(val file: EnvFile, val places: List<EnvFile>, val rows: List<Missing>)

/**
 * Values that are in a .env file and nowhere else. A value needs one home, not every place: some
 * go to the hosting, some to the repo's Actions, some to a database's or another service's set,
 * some to several. So a value any of those already holds is never asked about. One that none
 * holds is forgotten somewhere (the deployed app breaks without it) or only for this computer.
 * The vault can't tell, so it asks once: where does it go, or is it local.
 */
object OnlyHere {
    private val LOCAL_NAMES = setOf("PORT", "HOST", "HOSTNAME", "NODE_ENV", "DEBUG", "LOG_LEVEL", "TZ", "BROWSER", "CI", "NODE_OPTIONS")
    private val LOCAL_VALUES = listOf("localhost", "127.0.0.1", "0.0.0.0", "host.docker.internal")
    /** A value this long found under another name is the same value; a shorter one ("true", "3000") says nothing. */
    private const val TELLING = 6

    /** A name or value that is usually just for the computer the file is on. Vercel sets its own VERCEL_ values on every deploy. */
    fun looksLocal(e: EnvEntry): Boolean {
        val k = e.key.uppercase()
        return k in LOCAL_NAMES || k.startsWith("VERCEL_") || LOCAL_VALUES.any { e.value.contains(it, true) } || e.value.startsWith("file:") || e.value.startsWith("./")
    }

    /** Whether [file]'s values are meant for [place]: the same project and app, and the same stage (prod with Production, beta with Preview). */
    private fun goesWith(file: EnvFile, place: EnvFile): Boolean {
        val stage = Checkup.stage(file) ?: return false
        // Only a .env: what a build reads (local.properties, an .xcconfig) is never the hosting's to hold.
        return file.serviceKind == Service.ENV && !file.isBuildFile && place.id != file.id && file.projectId.isNotBlank() && place.projectId == file.projectId &&
            Checkup.stage(place) == stage && sameApp(file, place)
    }

    /**
     * Whether a value of [file] found in [place] has its home there: another service's set of the
     * same project and app, for the same stage or for none (a database, a Firebase app).
     */
    private fun homeOf(file: EnvFile, place: EnvFile): Boolean =
        file.serviceKind == Service.ENV && place.serviceKind != Service.ENV && place.id != file.id && file.projectId.isNotBlank() &&
            place.projectId == file.projectId && sameApp(file, place) && Checkup.stage(place).let { it == null || it == Checkup.stage(file) }

    /**
     * What [file] holds that [place] doesn't, by name. A value [place] has under another name is
     * there already; an empty value, and one marked local, are left out.
     */
    fun between(file: EnvFile, place: EnvFile): List<Missing> =
        // What is for the hosting alone is never GitHub's to be given.
        outside(if (place.serviceKind == Service.GITHUB) file.copy(entries = file.entries.filter { it.only != EnvEntry.HOSTING }) else file, listOf(place))

    /** What [file] holds that none of [homes] does. A value a service removed (kept there as a record) isn't there. */
    private fun outside(file: EnvFile, homes: List<EnvFile>): List<Missing> {
        val there = homes.flatMap { h -> h.entries.filter { !it.gone } }
        val names = there.map { it.key.uppercase() }.toSet()
        val values = there.map { it.value.trim() }.filter { it.isNotEmpty() }.toSet()
        fun held(e: EnvEntry) = e.key.uppercase() in names || e.value.trim().let { v -> v.length >= TELLING && v in values }
        // One said to be for this computer, or for GitHub Actions alone, has been answered already.
        return file.entries.filter { it.key.isNotBlank() && it.value.isNotBlank() && !it.local && it.only != EnvEntry.GITHUB && !it.gone && !held(it) }
            .distinctBy { it.key.uppercase() }.map { Missing(it.key, it.value, looksLocal(it)) }
    }

    /** [file]'s values that no place of its app holds. */
    fun unplaced(file: EnvFile, all: List<EnvFile>): List<Missing> {
        val homes = all.filter { homeOf(file, it) }
        // One said to be for the hosting alone has its home only there: the repo's Actions holding it too doesn't place it.
        val (hosting, rest) = file.entries.partition { it.only == EnvEntry.HOSTING }
        return outside(file.copy(entries = rest), homes) + outside(file.copy(entries = hosting), homes.filter { it.serviceKind == Service.VERCEL })
    }

    /**
     * [file]'s values with no home, and where they could go; null when each has one. Only a file
     * with hosting is asked about by itself ([hosting]): a repo's Actions usually hold a few build
     * secrets, so a file with nothing but Actions beside it is normal. [skip] are sets with
     * nothing to sync with (a deleted Vercel project's kept copy).
     */
    fun forFile(file: EnvFile, all: List<EnvFile>, skip: Set<String> = emptySet(), hosting: Boolean = true): MissingTarget? {
        val places = all.filter { it.id !in skip && (it.serviceKind == Service.VERCEL || it.serviceKind == Service.GITHUB) && goesWith(file, it) }
            .sortedBy { it.serviceKind != Service.VERCEL }
        if (places.isEmpty() || (hosting && places.none { it.serviceKind == Service.VERCEL })) return null
        // A name one of these places was said not to need has been dealt with: it isn't asked about again.
        val spared = places.flatMap { it.notNeeded }.map { it.uppercase() }.toSet()
        // With no hosting to ask on, what is for the hosting alone is left alone: Actions are not asked to take it.
        val noHost = if (places.any { it.serviceKind == Service.VERCEL }) emptySet() else file.entries.filter { it.only == EnvEntry.HOSTING }.map { it.key.uppercase() }.toSet()
        val rows = unplaced(file, all).filter { it.key.uppercase() !in spared && it.key.uppercase() !in noHost }.takeIf { it.isNotEmpty() } ?: return null
        return MissingTarget(file, places, rows)
    }

    /**
     * The same from a place's side: the .env files with values that have no home and could go to
     * [place]. A repo's Actions say so only when there is no hosting to ask on.
     */
    fun forPlace(place: EnvFile, all: List<EnvFile>, skip: Set<String> = emptySet()): List<MissingTarget> = when (place.serviceKind) {
        Service.VERCEL -> all.filter { goesWith(it, place) }.mapNotNull { forFile(it, all, skip) }.filter { t -> t.places.any { it.id == place.id } }
        Service.GITHUB -> all.filter { goesWith(it, place) }.mapNotNull { forFile(it, all, skip, hosting = false) }
            .filter { t -> t.places.any { it.id == place.id } && t.places.none { it.serviceKind == Service.VERCEL } }
        else -> emptyList()
    }

    /**
     * [place] with [rows] added as its own values, waiting to be sent on its next sync. A name it
     * already has is left alone; one it only keeps as a record of something removed is taken over.
     */
    fun add(place: EnvFile, rows: List<Missing>): EnvFile {
        val have = place.entries.filter { !it.gone }.map { it.key.uppercase() }.toSet()
        val more = rows.filter { it.key.uppercase() !in have }.distinctBy { it.key.uppercase() }
            .map { EnvEntry(it.key, it.value, secret = true, targets = SetPlaces.targetsFor(place, true)) }
        val taken = more.map { it.key.uppercase() }.toSet()
        return if (more.isEmpty()) place else place.copy(entries = place.entries.filterNot { it.gone && it.key.uppercase() in taken } + more)
    }

    /** [file] with the values named [keys] marked as only for this computer, or ([local] false) no longer so. */
    fun keepLocal(file: EnvFile, keys: Set<String>, local: Boolean = true): EnvFile =
        if (keys.isEmpty()) file else keys.map { it.uppercase() }.toSet().let { names -> file.copy(entries = file.entries.map { if (it.key.uppercase() in names) it.copy(local = local, only = if (local) "" else it.only) else it }) }

    /** For this computer alone, as [goesTo] takes it. */
    const val LOCAL = "local"

    /**
     * [file] with the values named [keys] said to go to [where]: "" for everywhere, [EnvEntry.GITHUB]
     * or [EnvEntry.HOSTING] for that place alone, [LOCAL] for this computer alone. One answer at a time.
     */
    fun goesTo(file: EnvFile, keys: Set<String>, where: String): EnvFile =
        if (where == LOCAL) keepLocal(file, keys) else keepFor(keepLocal(file, keys, false), keys, where)

    /** Where [e] was said to go, as [goesTo] takes it. */
    fun goes(e: EnvEntry): String = if (e.local) LOCAL else e.only

    /**
     * [file] with the values named [keys] said to go to one place alone ([EnvEntry.GITHUB], [EnvEntry.HOSTING]), or with ""
     * no longer so. A value is for this computer or for one place, not both, so "local" is taken off.
     */
    fun keepFor(file: EnvFile, keys: Set<String>, only: String): EnvFile =
        if (keys.isEmpty()) file else keys.map { it.uppercase() }.toSet().let { names ->
            file.copy(entries = file.entries.map { if (it.key.uppercase() in names) it.copy(only = only, local = if (only.isNotEmpty()) false else it.local) else it })
        }
}
