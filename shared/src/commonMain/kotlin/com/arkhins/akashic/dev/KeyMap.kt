package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.EnvFile

/** Where a deployment runs. Keys are only compared between places of the same stage. */
enum class Stage(val label: String) { DEVELOPMENT("development"), PREVIEW("preview"), PRODUCTION("production") }

/**
 * A value as it is compared: trimmed, and an address's query in a fixed order, so
 * `?sslmode=require&channel_binding=require` and `?channel_binding=require&sslmode=require` are one value.
 * A Postgres address is the database it reaches: `postgres://` and `postgresql://` are one scheme, and how
 * the connection is secured (`sslmode`, `channel_binding`) doesn't make it another database.
 */
fun sameValueKey(value: String): String {
    val v = value.trim()
    if (!v.contains("://") || v.any { it.isWhitespace() }) return v
    val pg = PG_SCHEME.find(v)
    val s = if (pg != null) "postgres://" + v.substring(pg.range.last + 1) else v
    val q = s.indexOf('?')
    if (q < 0) return s
    val hash = s.indexOf('#', q).let { if (it < 0) s.length else it }
    val params = s.substring(q + 1, hash).split('&')
        .filter { it.isNotEmpty() && (pg == null || it.substringBefore('=').lowercase() !in PG_TRANSPORT) }
    val base = s.substring(0, q)
    return (if (params.isEmpty()) base else base + "?" + params.sorted().joinToString("&")) + s.substring(hash)
}

private val PG_SCHEME = Regex("^postgres(ql)?://", RegexOption.IGNORE_CASE)
private val PG_TRANSPORT = setOf("sslmode", "channel_binding")

/** dev, local → development; staging, preview, test → preview; prod, live, main → production. Anything else has no stage. The one list every check reads. */
fun stageOf(name: String): Stage? = when (name.trim().lowercase()) {
    "dev", "development", "local", "alpha" -> Stage.DEVELOPMENT
    "staging", "stage", "preview", "test", "beta" -> Stage.PREVIEW
    "prod", "production", "live", "main" -> Stage.PRODUCTION
    else -> null
}

/** One key in one place. [local] is a .env value said to be only for this computer: nothing expects it anywhere else. */
data class KeyPlace(
    val setId: String, val label: String, val stage: Stage?, val value: String, val secret: Boolean, val local: Boolean = false,
    /** The service of the set, so a place is never told by the start of its label. */
    val service: Service = Service.OTHER,
    /** A .env name that reads as being for this computer (PORT, a localhost address), not marked either way. */
    val localLooking: Boolean = false,
    /** A build file's value (local.properties, an .xcconfig): for a computer or a build server, never expected on the hosting. */
    val build: Boolean = false,
    /** A .env value said to be for GitHub Actions alone: there, and not expected on the hosting. */
    val githubOnly: Boolean = false,
    /** A .env value said to be for the hosting alone: expected there even when GitHub Actions has it too. */
    val hostingOnly: Boolean = false,
)

/** A set to open from a problem, and what to call it: ".env.prod", "Vercel Production". */
data class KeyTarget(val setId: String, val label: String)

/**
 * Something worth a look: a key missing where its stage is deployed, or two values that disagree.
 * [lead] is the short start ("Missing in", "Different in") and [open] the sets to open to put it
 * right: the one the key is missing from, or the ones that disagree.
 */
data class KeyProblem(val text: String, val lead: String = "", val open: List<KeyTarget> = emptyList())

/** One key and its places. [where] is the repo they are in (or "Whole project"), "" when the list is one place's own. */
data class KeyRow(val key: String, val places: List<KeyPlace>, val problems: List<KeyProblem>, val where: String = "")

/** What a place holds for a key, as the map draws it. */
enum class CellState {
    /** It is there, and nothing disagrees with it. */
    SAME,
    /** It is there with another value than a place of the same stage. */
    DIFFERENT,
    /** It is there, and the service doesn't give the value back. */
    HIDDEN,
    /** It is there for this computer only. */
    LOCAL,
    /** The value is there under another name. */
    RENAMED,
    /** It should be there and isn't. */
    MISSING,
    /** It isn't there, and this place was said not to need it. */
    NOT_NEEDED,
    /** It isn't there, and the name reads as one for this computer: maybe it belongs only in the .env. */
    MAYBE_LOCAL,
    /** It isn't there, and nothing says it should be. */
    NONE,
}

/** One place across the top of the map: a .env file, one Vercel environment, a repo's Actions, another service's set. */
data class KeyColumn(val id: String, val setId: String, val service: Service, val label: String, val stage: Stage?)

/** A key in a column. [place] is what the column holds for it, under [otherName] when it goes by another name there. */
data class KeyCell(val state: CellState, val place: KeyPlace? = null, val otherName: String = "")

/** Keys down the side, places across the top, and what each place holds for each key. */
class KeyGrid(val columns: List<KeyColumn>, val rows: List<KeyRow>, private val cells: Map<Pair<String, String>, KeyCell>) {
    fun cell(row: KeyRow, column: KeyColumn): KeyCell = cells[row.key to column.id] ?: KeyCell(CellState.NONE)
    /** A value that differs within a stage, or a key missing where it is expected. */
    fun needsLook(row: KeyRow): Boolean = columns.any { cell(row, it).state.let { s -> s == CellState.DIFFERENT || s == CellState.MISSING } }
}

/**
 * Lines up every key of a project's sets: which places have it, and where they disagree.
 *
 * - **Differs:** two places of the same stage hold different values (.env.prod and Vercel Production).
 * - **Missing:** a .env file and Vercel both cover a stage, and the key is in only one of them.
 *   GitHub Actions isn't checked for missing keys: CI usually needs only a few of them. Only a
 *   .env is compared this way: a local.properties, an .xcconfig or a JSON of defines is read by a
 *   build, so its keys are never missing from the hosting, nor the hosting's from it.
 * - **GitHub only:** a .env value said to be for GitHub Actions alone ([com.arkhins.akashic.vault.EnvEntry.only]) is never missing from the hosting.
 * - **Vercel only:** a .env value said to be for the hosting alone is missing there even when the
 *   repo's Actions hold it, which would otherwise count as its home.
 * - **Not needed:** a place said by hand not to need a name ([EnvFile.notNeeded]) is not missing it.
 *
 * A key that is also in the repo's Actions or another service's set has its home there, and isn't
 * missing from the hosting. A .env value marked "local only" is never a problem: it isn't missing from the hosting and may differ
 * from it. A value the service removed (kept here as a record) doesn't count as being there.
 */
object KeyMap {
    fun places(set: EnvFile): List<Pair<String, KeyPlace>> = places(set, set.entries.filter { !it.gone })

    private fun places(set: EnvFile, entries: List<com.arkhins.akashic.vault.EnvEntry>): List<Pair<String, KeyPlace>> = when (set.serviceKind) {
        Service.VERCEL -> entries.filter { it.secret }.flatMap { e ->
            e.targets.ifEmpty { targetsOf(set) }.map { t ->
                val branch = if (t == "preview") vercelBranch(set.environment).takeIf { it.isNotEmpty() }?.let { " ($it)" } ?: "" else ""
                e.key to KeyPlace(set.id, "Vercel ${t.replaceFirstChar { it.uppercase() }}$branch", stageOf(t), e.value, true, service = Service.VERCEL)
            }
        }
        Service.ENV -> entries.map { e ->
            val build = set.isBuildFile
            // A file with a name of its own goes by it; a .env by its stage.
            val label = if (build || EnvFormats.customName(set).isNotEmpty()) set.fileLabel else if (set.environment.isBlank()) ".env" else ".env.${set.environment}"
            e.key to KeyPlace(set.id, label, stageOf(set.environment), e.value, true, e.local, Service.ENV, localLooking = !e.local && !build && e.only.isEmpty() && OnlyHere.looksLocal(e), build = build, githubOnly = e.only == com.arkhins.akashic.vault.EnvEntry.GITHUB, hostingOnly = e.only == com.arkhins.akashic.vault.EnvEntry.HOSTING)
        }
        Service.GITHUB -> {
            val repoWide = set.environment.isBlank() || set.environment == GITHUB_REPO_SCOPE
            entries.map { e ->
                val what = if (e.secret) "secret" else "variable"
                e.key to KeyPlace(
                    set.id,
                    if (repoWide) "GitHub $what" else "GitHub ${set.environment} $what",
                    if (repoWide) null else stageOf(set.environment), e.value, e.secret, service = Service.GITHUB,
                )
            }
        }
        else -> entries.map { e -> e.key to KeyPlace(set.id, set.placeTitle(), stageOf(set.environment), e.value, e.secret, service = set.serviceKind) }
    }

    /** Where a Vercel value with no targets of its own goes: the set's one environment, or all three for an older set that has none. */
    private fun targetsOf(set: EnvFile) = if (set.environment.isBlank()) VERCEL_TARGETS else listOf(vercelTarget(set.environment))

    fun build(sets: List<EnvFile>): List<KeyRow> {
        // Names that differ only by case are one name: GitHub and many tools upper-case them anyway.
        val all = sets.flatMap(::places)
        val spelling = all.groupBy { it.first.uppercase() }.mapValues { (_, l) -> l.groupingBy { it.first }.eachCount().maxWith(compareBy({ it.value }, { it.key })).key }
        val byKey = all.groupBy({ spelling.getValue(it.first.uppercase()) }, { it.second })
        val envStages = sets.filter { it.serviceKind == Service.ENV && !it.isBuildFile }.mapNotNull { stageOf(it.environment) }.toSet()
        // Only the stages Vercel actually has values for: a project on Production and Preview isn't missing Development.
        val vercelStages = sets.filter { it.serviceKind == Service.VERCEL }
            .flatMap { s -> s.entries.filter { it.secret && !it.gone }.flatMap { it.targets.ifEmpty { targetsOf(s) } } }
            .mapNotNull(::stageOf).toSet()
        val bothCover = envStages intersect vercelStages
        fun name(stage: Stage) = stage.label.replaceFirstChar { it.uppercase() }
        // The set to open when a key is missing from a stage.
        fun vercelFor(stage: Stage) =
            sets.firstOrNull { it.serviceKind == Service.VERCEL && it.environment.isNotBlank() && stageOf(vercelTarget(it.environment)) == stage }
                ?: sets.firstOrNull { it.serviceKind == Service.VERCEL }
        fun envFor(stage: Stage) = sets.firstOrNull { it.serviceKind == Service.ENV && !it.isBuildFile && stageOf(it.environment) == stage }
        fun spared(set: EnvFile?, key: String) = set != null && set.notNeeded.any { it.equals(key, true) }

        return byKey.map { (key, places) ->
            val problems = mutableListOf<KeyProblem>()
            for (stage in Stage.entries) {
                val here = places.filter { it.stage == stage }
                // A value kept for this computer may well differ from the hosting's.
                val shared = here.filter { !it.local }
                // A value the service doesn't give back can't be told apart from anything: it is there, no more.
                val known = shared.filter { it.value.isNotEmpty() }
                if (known.map { sameValueKey(it.value) }.distinct().size > 1) problems += KeyProblem(
                    "Different in ${known.joinToString(" and ") { it.label }}", "Different in",
                    known.distinctBy { it.setId }.map { KeyTarget(it.setId, it.label) },
                )
                if (stage in bothCover) {
                    val inEnv = here.any { it.service == Service.ENV && !it.build }
                    val inVercel = here.any { it.service == Service.VERCEL }
                    // In the repo's Actions or another service's set, it has its home: not every key is for the hosting.
                    val elsewhere = places.any { it.service != Service.ENV && it.service != Service.VERCEL && (it.stage == null || it.stage == stage) }
                    // PORT, a localhost address: shown as "only here?" on the map, not as missing.
                    val forHosting = shared.filter { it.service == Service.ENV && !it.build && !it.localLooking && !it.githubOnly }
                    // Said to be for the hosting alone: another place holding it doesn't make up for it.
                    val hostingOnly = forHosting.any { it.hostingOnly }
                    if (inEnv && !inVercel && (!elsewhere || hostingOnly) && forHosting.isNotEmpty() && !spared(vercelFor(stage), key)) problems += KeyProblem(
                        "Not in Vercel ${name(stage)}", "Missing in",
                        listOfNotNull(vercelFor(stage)?.let { KeyTarget(it.id, "Vercel ${name(stage)}") }),
                    )
                    if (inVercel && !inEnv && !spared(envFor(stage), key)) problems += KeyProblem(
                        "Not in the ${stage.label} .env", "Missing in",
                        listOfNotNull(envFor(stage)?.let { KeyTarget(it.id, ".env.${it.environment}") }),
                    )
                }
            }
            KeyRow(key, places, problems)
        }.sortedWith(compareBy({ it.problems.isEmpty() }, { it.key }))
    }

    /** A value shorter than this says nothing about being the same one: "true", "3000". */
    private const val TELLING = 6

    /** GitHub's secrets and variables are one place; a Vercel set is a place for each environment. */
    private fun columnOf(p: KeyPlace) = if (p.service == Service.GITHUB) p.setId else p.setId + "|" + p.label

    /**
     * [rows] as a map: a column for each place, production first, then the places with no stage.
     * A key a place lacks is [CellState.RENAMED] when the place holds the same value under another
     * name, which is no longer a key that is missing there.
     */
    fun grid(rows: List<KeyRow>, sets: List<EnvFile>): KeyGrid {
        val byId = sets.associateBy { it.id }
        val held = sets.associateWith { places(it) }
        val columns = rows.flatMap { it.places }.distinctBy(::columnOf).mapNotNull { p ->
            val set = byId[p.setId] ?: return@mapNotNull null
            val label = when (set.serviceKind) {
                Service.VERCEL -> p.label.removePrefix("Vercel ")
                Service.GITHUB -> if (set.environment.isBlank() || set.environment == GITHUB_REPO_SCOPE) "Actions" else set.environment
                Service.ENV -> p.label
                else -> set.serviceLabel
            }
            KeyColumn(columnOf(p), p.setId, set.serviceKind, label, p.stage)
        }.sortedWith(compareBy({ it.stage?.let { s -> Stage.entries.size - s.ordinal } ?: (Stage.entries.size + 1) }, { it.service.ordinal }, { it.label }))

        val cells = HashMap<Pair<String, String>, KeyCell>()
        rows.forEach { r ->
            val differs = r.problems.filter { it.lead == "Different in" }.flatMap { it.open }.map { it.setId to it.label }.toSet()
            val missing = r.problems.filter { it.lead == "Missing in" }.flatMap { it.open }
            val values = r.places.map { sameValueKey(it.value) }.filter { it.length >= TELLING }.toSet()
            val localStages = r.places.filter { it.localLooking }.map { it.stage }.toSet()
            columns.forEach { col ->
                val here = r.places.filter { columnOf(it) == col.id }
                val p = here.firstOrNull()
                cells[r.key to col.id] = when {
                    p == null -> {
                        val other = byId[col.setId]?.let { held[it] }.orEmpty()
                            .firstOrNull { (k, pl) -> columnOf(pl) == col.id && !k.equals(r.key, true) && sameValueKey(pl.value) in values }
                        when {
                            other != null -> KeyCell(CellState.RENAMED, other.second, other.first)
                            missing.any { it.setId == col.setId && (col.service != Service.VERCEL || it.label.equals("Vercel " + col.label.substringBefore(" ("), true)) } -> KeyCell(CellState.MISSING)
                            byId[col.setId]?.notNeeded.orEmpty().any { it.equals(r.key, true) } -> KeyCell(CellState.NOT_NEEDED)
                            col.service == Service.VERCEL && col.stage != null && col.stage in localStages -> KeyCell(CellState.MAYBE_LOCAL)
                            else -> KeyCell(CellState.NONE)
                        }
                    }
                    here.any { (it.setId to it.label) in differs } -> KeyCell(CellState.DIFFERENT, p)
                    p.local -> KeyCell(CellState.LOCAL, p)
                    p.value.isEmpty() -> KeyCell(CellState.HIDDEN, p)
                    else -> KeyCell(CellState.SAME, p)
                }
            }
        }
        val grid = KeyGrid(columns, rows, cells)
        return KeyGrid(columns, rows.sortedWith(compareBy({ !grid.needsLook(it) }, { it.key })), cells)
    }

    /**
     * [build] for a whole project, one app at a time, as the project's tree places each set: a key
     * in one app's .env is not expected in another app's Vercel project, even when both live in one
     * repo, so apps are never compared with each other. What spans the project is its own group.
     * Each row says which app it is about when there are several.
     */
    fun forProject(project: ProjectItem, sets: List<EnvFile>): List<KeyRow> {
        val tree = ProjectTrees.build(project, sets, emptyList(), emptyList())
        val appOf = tree.apps.flatMap { a -> a.sets.map { it.id to a } }.toMap()
        val groups = sets.groupBy { appOf[it.id] }
        return groups.flatMap { (app, list) ->
            val where = when { groups.size == 1 -> ""; app == null -> "Shared"; else -> app.name }
            build(list).map { it.copy(where = where) }
        }.sortedWith(compareBy({ it.problems.isEmpty() }, { it.where }, { it.key }))
    }
}
