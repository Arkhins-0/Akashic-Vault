package com.arkhins.akashic.vault

/** Where one person sits on the map: the top-left of their cell, in dp, and their generation's row. */
data class FamilySpot(val x: Float, val y: Float, val row: Int)

/**
 * One family's line: from the parents a child hangs under (a couple's join, or one parent) down to a lane, along it, and down to each
 * child. Each family gets its own lane in the gap between rows, so two families' lines never lie on each other.
 */
data class FamilyBus(
    val parents: List<String>, val kids: List<String>, val laneY: Float,
    /** For a child who lives with one parent: the other one, who a faint line still reaches. Child id to parent id. */
    val away: Map<String, String> = emptyMap(),
)

/** The whole map: each person's spot, the couples joined side by side, each family's line, and the size. */
class FamilyMap(
    val spots: Map<String, FamilySpot>,
    val couples: List<Pair<String, String>>,
    val buses: List<FamilyBus>,
    val rows: Int,
    val width: Float,
    val height: Float,
    /** Where each tree stands, when there's more than one: "" for yours. */
    val areas: Map<String, TreeArea> = emptyMap(),
)

/** The part of the map one tree takes, in dp. */
data class TreeArea(val x0: Float, val x1: Float, val y0: Float, val y1: Float)

/**
 * Lays the tree out as rows of generations, centred on you: grandparents above, children below. Brothers and
 * sisters stand together in birth order, each spouse beside them, and a family's children sit under their parents
 * where there's room. Your father's side comes left of your mother's, your spouse's family on the right.
 */
object FamilyLayout {
    /** A person's cell: the photo and two lines under it. */
    const val CELL = 96f
    /** From one person to the next. */
    const val STEP = 112f
    /** From one generation to the next. */
    const val ROW = 176f
    /** The photo's side. */
    const val PHOTO = 60f
    /** Room above the first row for the tags over the photos, and a far couple's line over those. */
    const val TOP = 34f
    /** How far above a photo its tag starts. */
    const val TAG = 19f
    const val PAD = 16f
    /** Where the lanes start under a row, and how far apart they are. */
    private const val LANE0 = 118f
    private const val LANE = 10f

    /**
     * [lay], and when it can't (a tree it never met, a place that isn't a number, someone left off) everyone in
     * plain rows instead: the map always opens.
     */
    fun laySafe(people: List<FamilyPerson>): FamilyMap {
        val map = runCatching { lay(people) }.getOrNull()
        val whole = map != null && people.all { it.id in map.spots } && map.spots.values.all { it.x.isFinite() && it.y.isFinite() } &&
            map.couples.all { (a, b) -> a in map.spots && b in map.spots } && map.buses.all { it.laneY.isFinite() }
        return if (whole) map!! else rows(people)
    }

    /** The space between two trees. */
    const val GAP = 150f
    /** Room over the trees for their names. */
    const val LABEL = 34f

    /**
     * Every tree on one map: yours first, the others to its right in the order they were started, each laid out on its
     * own. Someone standing in two trees is at the same height in both, so the line between them runs across.
     */
    fun layTrees(people: List<FamilyPerson>): FamilyMap {
        val trees = Family.trees(people)
        if (trees.size <= 1) return laySafe(people)
        val spots = mutableMapOf<String, FamilySpot>()
        val couples = mutableListOf<Pair<String, String>>()
        val buses = mutableListOf<FamilyBus>()
        val areas = mutableMapOf<String, TreeArea>()
        var right = 0f
        for (t in trees) {
            val part = people.filter { it.tree == t }
            val m = laySafe(part)
            // Level with where the one they're the same as already stands.
            val dy = part.firstNotNullOfOrNull { p -> spots[p.sameAs]?.let { a -> m.spots[p.id]?.let { b -> a.y - b.y } } }
                ?: people.firstNotNullOfOrNull { o -> part.firstOrNull { it.id == o.sameAs }?.let { p -> spots[o.id]?.let { a -> m.spots[p.id]?.let { b -> a.y - b.y } } } }
                ?: 0f
            val dx = if (right == 0f) 0f else right + GAP - PAD
            val dr = kotlin.math.round(dy / ROW).toInt()
            m.spots.forEach { (id, s) -> spots[id] = FamilySpot(s.x + dx, s.y + dy, s.row + dr) }
            couples += m.couples
            m.buses.forEach { buses += it.copy(laneY = it.laneY + dy) }
            areas[t] = TreeArea(dx, dx + m.width, (m.spots.values.minOfOrNull { it.y } ?: TOP) + dy, dy + m.height)
            right = dx + m.width
        }
        // Nobody above the top, and room there for each tree's name: everything moved down as far as that needs.
        val lift = (TOP + LABEL - (spots.values.minOfOrNull { it.y } ?: TOP)).coerceAtLeast(0f)
        if (lift > 0f) {
            spots.replaceAll { _, s -> s.copy(y = s.y + lift) }
            buses.replaceAll { it.copy(laneY = it.laneY + lift) }
            areas.replaceAll { _, a -> a.copy(y0 = a.y0 + lift, y1 = a.y1 + lift) }
        }
        val height = (spots.values.maxOfOrNull { it.y } ?: 0f) + ROW
        val rows = spots.values.map { it.row }.let { r -> if (r.isEmpty()) 0 else r.max() - r.min() + 1 }
        return FamilyMap(spots, couples, buses, rows, right, height, areas)
    }

    private fun rows(people: List<FamilyPerson>): FamilyMap {
        val across = kotlin.math.ceil(kotlin.math.sqrt(people.size.toDouble())).toInt().coerceAtLeast(1)
        val spots = people.distinctBy { it.id }.withIndex().associate { (i, p) -> p.id to FamilySpot(PAD + (i % across) * STEP, TOP + (i / across) * ROW, i / across) }
        val down = (people.size + across - 1) / across
        return FamilyMap(spots, emptyList(), emptyList(), down, PAD * 2 + (across - 1) * STEP + CELL, TOP + down * ROW)
    }

    fun lay(people: List<FamilyPerson>): FamilyMap {
        if (people.isEmpty()) return FamilyMap(emptyMap(), emptyList(), emptyList(), 0, 0f, 0f)
        val index = Family.Index(people)
        val gen = generations(index)
        val sides = sideKeys(index)
        val minG = gen.values.min()
        val maxG = gen.values.max()
        val x = mutableMapOf<String, Float>()
        val placed = mutableSetOf<String>()
        // Each row as a run of groups: brothers and sisters with their spouses, and the parents above them.
        val rows = mutableMapOf<Int, MutableList<Pair<List<String>, List<String>>>>()

        for (g in minG..maxG) {
            val groups = mutableListOf<Pair<List<String>, List<String>>>()
            val here = people.filter { gen[it.id] == g }
            fun put(id: String, into: MutableList<String>) { into += id; placed += id }
            fun take(p: FamilyPerson, into: MutableList<String>) {
                if (p.id in placed) return
                val wed = index.marriages(p.id).filter { gen[it.id] == g && it.id !in placed }
                if (wed.size >= 2) {
                    // Married more than once: the first on their left, the others on their right, in order. Each of
                    // those spouses' own other marriages stand on that spouse's far side, so every couple is side by side.
                    fun others(s: FamilyPerson) = index.marriages(s.id).filter { gen[it.id] == g && it.id !in placed && it.id != p.id && wed.none { w -> w.id == it.id } }
                    others(wed[0]).reversed().forEach { put(it.id, into) }
                    put(wed[0].id, into); put(p.id, into)
                    wed.drop(1).forEach { s -> put(s.id, into); others(s).forEach { put(it.id, into) } }
                    return
                }
                put(p.id, into)
                wed.sortedBy { sides[it.id] ?: 9 }.forEach { s ->
                    put(s.id, into)
                    // Their spouse's other marriages stand on the spouse's far side.
                    index.marriages(s.id).filter { gen[it.id] == g && it.id !in placed }.forEach { put(it.id, into) }
                }
            }
            // Children of parents already on the map, family by family, left to right under their parents.
            val families = here.filter { p -> p.parents.any { it in x } }.groupBy { p -> home(index, p) { it in x } }
            val ordered = families.entries.sortedBy { (parents, _) -> parents.mapNotNull { x[it] }.average() }
            for ((parents, kids) in ordered) {
                val run = mutableListOf<String>()
                Family.inOrder(kids).forEach { take(it, run) }
                if (run.isNotEmpty()) groups += run to parents
            }
            // Everyone else in the row: the top row, and people whose parents aren't in the tree.
            here.filter { it.id !in placed }.sortedWith(compareBy<FamilyPerson> { sides[it.id] ?: 9 }.thenBy { it.createdAt }).forEach { p ->
                val run = mutableListOf<String>()
                take(p, run)
                if (run.isNotEmpty()) groups += run to emptyList()
            }
            rows[g] = groups
            placeRow(groups, x, fromParents = true)
        }
        // From the bottom up: each couple centred over their own children, each family's block kept whole.
        centred(rows, minG, maxG, index, x)

        val shift = PAD - (x.values.minOrNull() ?: 0f)
        val spots = people.filter { it.id in x }.associate { p ->
            val r = gen.getValue(p.id) - minG
            p.id to FamilySpot(x.getValue(p.id) + shift, TOP + r * ROW, r)
        }
        val couples = buildList {
            val seen = mutableSetOf<String>()
            for (p in people) for (s in index.spousesOf(p.id)) {
                val key = listOf(p.id, s.id).sorted().joinToString("|")
                if (seen.add(key) && spots[p.id]?.row == spots[s.id]?.row) add(if (spots.getValue(p.id).x < spots.getValue(s.id).x) p.id to s.id else s.id to p.id)
            }
        }
        val buses = lanes(index, spots)
        val width = (spots.values.maxOfOrNull { it.x } ?: 0f) + CELL + PAD
        val height = TOP + (maxG - minG + 1) * ROW
        return FamilyMap(spots, couples, buses, maxG - minG + 1, width, height)
    }

    /** Each person's generation: 0 for you, −1 for your parents, 1 for your children. */
    private fun generations(index: Family.Index): Map<String, Int> {
        val gen = mutableMapOf<String, Int>()
        val starts = listOfNotNull(index.people.firstOrNull { it.me }) + index.people
        for (start in starts) {
            if (start.id in gen) continue
            gen[start.id] = 0
            val queue = ArrayDeque(listOf(start))
            while (queue.isNotEmpty()) {
                val p = queue.removeFirst()
                val g = gen.getValue(p.id)
                for (q in index.parents(p)) if (q.id !in gen) { gen[q.id] = g - 1; queue += q }
                for (q in index.childrenOf(p.id)) if (q.id !in gen) { gen[q.id] = g + 1; queue += q }
                for (q in index.spousesOf(p.id)) if (q.id !in gen) { gen[q.id] = g; queue += q }
            }
        }
        return gen
    }

    /** Left to right: your father's side, your own line, your mother's side, your spouse's, then anyone else. */
    private fun sideKeys(index: Family.Index): Map<String, Int> = index.people.associate { p ->
        p.id to when (Family.relation(index, p.id)?.side) {
            FamilySide.FATHER -> 0
            FamilySide.YOU, FamilySide.CHILDREN -> 1
            FamilySide.MOTHER -> 2
            FamilySide.SPOUSE -> 3
            FamilySide.OTHER -> 4
            null -> 5
        }
    }

    /** Puts a row's groups left to right without overlap, each group centred under its parents where it can be. */
    private fun placeRow(groups: List<Pair<List<String>, List<String>>>, x: MutableMap<String, Float>, fromParents: Boolean) {
        var cursor = Float.NEGATIVE_INFINITY
        for ((run, parents) in groups) {
            val anchor = parents.mapNotNull { x[it] }.takeIf { it.isNotEmpty() && fromParents }?.average()?.toFloat()
            run.forEachIndexed { j, id ->
                val want = if (anchor != null) anchor - (run.size - 1) * STEP / 2 + j * STEP else x[id] ?: if (cursor == Float.NEGATIVE_INFINITY) 0f else cursor + STEP
                val at = if (cursor == Float.NEGATIVE_INFINITY) want else maxOf(want, cursor + STEP)
                x[id] = at
                cursor = at
            }
        }
    }

    /** The extra room between two families' blocks in a row, so each family reads as its own. */
    private const val APART = 28f

    /**
     * The tree as a centred hierarchy, row by row from the bottom: a row's people stand in units (a person with the
     * husbands and wives beside them), each unit centred over the children it has, the units in their order with a
     * step between and a little more between two families. A unit that has to stand further right than its children
     * takes them, and everyone under and right of them, along, so the children stay centred under it.
     */
    private fun centred(rows: Map<Int, List<Pair<List<String>, List<String>>>>, minG: Int, maxG: Int, index: Family.Index, x: MutableMap<String, Float>) {
        val rowOf = mutableMapOf<String, Int>()
        rows.forEach { (g, groups) -> groups.forEach { (run, _) -> run.forEach { rowOf[it] = g } } }
        val inRow = rowOf.entries.groupBy({ it.value }, { it.key })
        val kids = rowOf.keys.associateWith { id ->
            val g = rowOf.getValue(id)
            index.childrenOf(id).filter { k -> rowOf[k.id] == g + 1 && id in home(index, k) { it in rowOf } }.map { it.id }
        }
        fun units(run: List<String>): List<List<String>> {
            val out = mutableListOf<MutableList<String>>()
            for (id in run) {
                val last = out.lastOrNull()?.last()
                if (last != null && index.marriages(id).any { it.id == last }) out.last() += id else out += mutableListOf(id)
            }
            return out
        }
        // Each person's unit's first member: a move takes a couple whole, never one of the two.
        val head = mutableMapOf<String, String>()
        rows.values.forEach { groups -> groups.forEach { (run, _) -> units(run).forEach { u -> u.forEach { head[it] = u.first() } } } }
        /** Where a unit's left end wants to be: each couple in it over the middle of their children. */
        fun wanted(u: List<String>): Float? {
            val families = u.flatMap { kids.getValue(it) }.distinct().groupBy { k -> home(index, index.byId.getValue(k)) { it in rowOf }.filter { it in u } }
            if (families.isEmpty()) return null
            return families.map { (parents, ks) ->
                val xs = ks.map { x.getValue(it) }
                (xs.min() + xs.max()) / 2 - parents.map { u.indexOf(it) }.average().toFloat() * STEP
            }.average().toFloat()
        }
        /** Everyone under [u], and everyone right of them in each row, moved [d] to the right. */
        fun push(u: List<String>, d: Float) {
            val under = mutableSetOf<String>()
            val q = ArrayDeque(u.flatMap { kids.getValue(it) })
            while (q.isNotEmpty()) { val k = q.removeFirst(); if (under.add(k)) q += kids.getValue(k) }
            for ((_, ids) in under.groupBy { rowOf.getValue(it) }) {
                val from = ids.minOf { x.getValue(head[it] ?: it) }
                inRow.getValue(rowOf.getValue(ids.first())).forEach { id -> if (x.getValue(id) >= from - 0.5f) x[id] = x.getValue(id) + d }
            }
        }
        for (g in maxG downTo minG) {
            var cursor = Float.NEGATIVE_INFINITY
            for ((run, _) in rows[g].orEmpty()) {
                val us = units(run)
                val wants = us.map { wanted(it) }
                val firstKin = wants.indexOfFirst { it != null }
                us.forEachIndexed { i, u ->
                    val least = if (cursor == Float.NEGATIVE_INFINITY) null else cursor + if (i == 0) STEP + APART else STEP
                    // Brothers and sisters before the first one with children stand packed up to them.
                    val want = wants[i] ?: if (i < firstKin) wants[firstKin]!! - STEP * (i until firstKin).sumOf { us[it].size } else null
                    val left = when {
                        want == null -> least ?: 0f
                        least == null -> want
                        else -> maxOf(want, least)
                    }
                    if (wants[i] != null && left > wants[i]!! + 0.5f) push(u, left - wants[i]!!)
                    u.forEachIndexed { j, id -> x[id] = left + j * STEP }
                    cursor = left + (u.size - 1) * STEP
                }
            }
        }
    }

    /** Moves parents over the middle of their children, keeping the row's order and gaps. */
    private fun centreOverChildren(groups: List<Pair<List<String>, List<String>>>, index: Family.Index, x: MutableMap<String, Float>) {
        val order = groups.flatMap { it.first }
        val place = order.withIndex().associate { (i, id) -> id to i }
        // A child who lives with one parent stands under that one alone.
        val homes = order.associateWith { id -> index.childrenOf(id).filter { id in index.home(it) } }
        val kidsAt = order.map { id -> homes.getValue(id).mapNotNull { x[it.id] } }
        /** Where a parent wants to stand: over the middle of their children, half a step aside when the other parent is next to them. */
        fun over(i: Int): Float {
            val id = order[i]
            val next = order.getOrNull(i + 1)
            val prev = order.getOrNull(i - 1)
            val middle = kidsAt[i].average().toFloat()
            return when {
                next != null && homes.getValue(id).any { k -> next in index.home(k) } -> middle - STEP / 2
                prev != null && homes.getValue(id).any { k -> prev in index.home(k) } -> middle + STEP / 2
                else -> middle
            }
        }
        var cursor = Float.NEGATIVE_INFINITY
        order.forEachIndexed { i, id ->
            val want = if (kidsAt[i].isNotEmpty()) over(i) else {
                // Nobody's parent on the map: they stay beside their husband or wife, wherever that one moves to.
                val wed = index.spousesOf(id).mapNotNull { place[it.id] }
                val before = wed.filter { it < i }.maxOrNull()?.takeIf { j -> (j + 1 until i).all { kidsAt[it].isEmpty() } }
                val after = wed.filter { it > i }.minOrNull()?.takeIf { j -> kidsAt[j].isNotEmpty() && (i + 1 until j).all { kidsAt[it].isEmpty() } }
                when {
                    before != null && cursor != Float.NEGATIVE_INFINITY -> cursor + STEP
                    after != null -> over(after) - (after - i) * STEP
                    else -> x.getValue(id)
                }
            }
            val at = if (cursor == Float.NEGATIVE_INFINITY) want else maxOf(want, cursor + STEP)
            x[id] = at
            cursor = at
        }
    }

    /** One line per family, each on a lane of its own in the gap under the parents' row. */
    private fun lanes(index: Family.Index, spots: Map<String, FamilySpot>): List<FamilyBus> {
        val families = index.people.filter { p -> p.parents.isNotEmpty() && p.id in spots && p.parents.any { it in spots } }
            .groupBy { p -> home(index, p) { it in spots } }
        class Span(val parents: List<String>, val kids: List<String>, val away: Map<String, String>, val row: Int, val from: Float, val to: Float)
        val spans = families.map { (parents, kids) ->
            val away = kids.mapNotNull { k -> k.parents.firstOrNull { it !in parents && it in spots }?.let { k.id to it } }.toMap()
            val xs = (parents + away.values).map { spots.getValue(it).x + CELL / 2 } + kids.map { spots.getValue(it.id).x + CELL / 2 }
            Span(parents, kids.map { it.id }, away, parents.maxOf { spots.getValue(it).row }, xs.min(), xs.max())
        }
        val out = mutableListOf<FamilyBus>()
        for ((row, inRow) in spans.groupBy { it.row }) {
            val ends = mutableListOf<Float>()
            for (s in inRow.sortedBy { it.from }) {
                var lane = ends.indexOfFirst { it < s.from - 6f }
                if (lane < 0) { lane = ends.size; ends += s.to } else ends[lane] = s.to
                val y = TOP + row * ROW + LANE0 + (lane % 4) * LANE
                out += FamilyBus(s.parents, s.kids, y, s.away)
            }
        }
        return out
    }

    /** The parents on the map that [p] hangs under, in a fixed order: the one they live with, or all of them. */
    private fun home(index: Family.Index, p: FamilyPerson, onMap: (String) -> Boolean): List<String> =
        index.home(p).filter(onMap).sorted().ifEmpty { p.parents.filter(onMap).sorted() }

    /** The middle of the photo, where lines join a person. */
    fun photoCentre(s: FamilySpot): Pair<Float, Float> = (s.x + CELL / 2) to (s.y + PHOTO / 2)
}
