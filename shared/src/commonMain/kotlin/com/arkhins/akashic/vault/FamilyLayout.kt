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
    /** Where the line starts when the parents stand in different rows: on their marriage line beside the lower one, or under that one's name. */
    val trunk: Pair<Float, Float>? = null,
    /** [trunk] is on the marriage line, so it gets the dot a couple's join has. */
    val joined: Boolean = false,
    /** A child more than a row below: the clear way down for their line, between the people in the rows it passes. Child id to x. */
    val via: Map<String, Float> = emptyMap(),
) {
    fun moved(dx: Float, dy: Float) = copy(laneY = laneY + dy, trunk = trunk?.let { (x, y) -> (x + dx) to (y + dy) }, via = via.mapValues { it.value + dx })
}

/**
 * The marriage line of two who can't stand side by side: brothers and sisters keep their birth order, so a sister's
 * husband may be a few places away, and a father is a row above. It goes round the people, never behind one:
 * [points] are its square corners, and [hops] where each stretch crosses another line (for a stretch across, the x; for
 * one down, the y), so the drawing can step over it.
 */
data class FamilyWire(
    val a: String, val b: String, val points: List<Pair<Float, Float>>, val hops: List<List<Float>>,
    /** Where a mark for a marriage that ended sits. */
    val mark: Pair<Float, Float>,
    /** Where their children's line starts, when it hangs from this one. */
    val join: Pair<Float, Float>? = null,
) {
    fun moved(dx: Float, dy: Float) = copy(
        points = points.map { (x, y) -> (x + dx) to (y + dy) },
        hops = hops.mapIndexed { i, h -> val flat = points[i].second == points[i + 1].second; h.map { it + if (flat) dx else dy } },
        mark = (mark.first + dx) to (mark.second + dy), join = join?.let { (x, y) -> (x + dx) to (y + dy) },
    )
}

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
    /** The marriage lines that go round: everyone married who isn't side by side. */
    val wires: List<FamilyWire> = emptyList(),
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

    /** The space between two trees' grounds. */
    const val GAP = 28f
    /** Room over a tree's first row for its name: its ground starts this far above the photos. */
    const val HEAD = 62f
    /** How much of the empty room under a tree's last row its ground leaves out. */
    const val FOOT = 44f
    /** The clear edge round the whole map, and the room over it for a tree's name shown large when the map is far out. */
    private const val EDGE = 10f
    private const val EDGE_TOP = 48f

    /** A tree's ground: the part of the map it's drawn on, in dp. */
    data class Ground(val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
        val width: Float get() = x1 - x0
        val height: Float get() = y1 - y0
        /** The same ground with its top-left at ([x], [y]). */
        fun at(x: Float, y: Float) = Ground(x, y, x + width, y + height)
        fun near(o: Ground, gap: Float) = x0 < o.x1 + gap && x1 + gap > o.x0 && y0 < o.y1 + gap && y1 + gap > o.y0
    }

    fun ground(a: TreeArea) = Ground(a.x0, a.y0 - HEAD, a.x1, a.y1 - FOOT)

    /** The place nearest to where [g] is that lies on none of [others], with the gap between them. */
    fun clear(g: Ground, others: List<Ground>): Ground {
        fun free(c: Ground) = others.none { c.near(it, GAP - 0.5f) }
        if (free(g)) return g
        var r = 14f
        while (r < 30000f) {
            val n = maxOf(8, (r / 12f).toInt())
            for (i in 0 until n) {
                val t = i * 2.0 * kotlin.math.PI / n
                val c = g.at(g.x0 + (kotlin.math.cos(t) * r).toFloat(), g.y0 + (kotlin.math.sin(t) * r).toFloat())
                if (free(c)) return c
            }
            r += 14f
        }
        return g
    }

    /**
     * Every tree's ground packed in lines, in the order given, to a screen [across] times as wide as it's tall:
     * the top-left each one gets. [sizes] is each tree with its ground's width and height.
     */
    fun tidy(sizes: List<Pair<String, Pair<Float, Float>>>, across: Float): Map<String, Pair<Float, Float>> {
        if (sizes.isEmpty()) return emptyMap()
        class Packed(val at: List<Pair<Float, Float>>, val w: Float, val h: Float)
        fun shelf(limit: Float): Packed {
            var x = 0f; var y = 0f; var tall = 0f; var wide = 0f
            val at = mutableListOf<Pair<Float, Float>>()
            for ((_, size) in sizes) {
                if (x > 0f && x + size.first > limit) { x = 0f; y += tall + GAP; tall = 0f }
                at += x to y
                x += size.first + GAP
                tall = maxOf(tall, size.second)
                wide = maxOf(wide, x - GAP)
            }
            return Packed(at, wide, y + tall)
        }
        val shape = across.takeIf { it.isFinite() && it > 0.1f } ?: 1f
        val total = sizes.sumOf { (it.second.first + GAP).toDouble() }.toFloat()
        var best: Packed? = null
        var fit = 0f
        var limit = sizes.maxOf { it.second.first }
        while (limit <= total + 40f) {
            val p = shelf(limit)
            // How large the whole of it shows on that screen.
            val f = minOf(shape / p.w, 1f / p.h)
            if (best == null || f > fit * 1.0005f) { best = p; fit = f }
            limit += 40f
        }
        return sizes.mapIndexed { i, (tree, _) -> tree to best!!.at[i] }.toMap()
    }

    /**
     * Where every tree's ground stands once [tree] is dropped [dx] and [dy] dp from where it is on [map]: there, or the
     * nearest place that lies on no other tree. The others stay where they are. Null when it hardly moved.
     */
    fun dropped(map: FamilyMap, tree: String, dx: Float, dy: Float): Map<String, Pair<Float, Float>>? {
        val a = map.areas[tree] ?: return null
        if (!dx.isFinite() || !dy.isFinite() || kotlin.math.abs(dx) + kotlin.math.abs(dy) < 6f) return null
        val g = ground(a)
        val to = clear(g.at(g.x0 + dx, g.y0 + dy), map.areas.filterKeys { it != tree }.values.map { ground(it) })
        return map.areas.mapValues { (t, area) -> (if (t == tree) to else ground(area)).let { it.x0 to it.y0 } }
    }

    /** Where every tree's ground stands once [trees], in that order, are packed to a screen [across] times as wide as it's tall. */
    fun tidied(map: FamilyMap, trees: List<String>, across: Float): Map<String, Pair<Float, Float>> =
        tidy(trees.mapNotNull { t -> map.areas[t]?.let { a -> ground(a).let { g -> t to (g.width to g.height) } } }, across)

    /**
     * Every tree on one map, each laid out on its own and standing on its own ground. One the user put somewhere
     * ([placed]: the top-left of its ground) stands there. The others stand to the right of everything, in the order
     * they were started, and someone standing in two trees is at the same height in both, so the line between them
     * runs across. No ground ever lies on another: one that has grown onto its neighbour goes to the nearest clear place.
     */
    fun layTrees(people: List<FamilyPerson>, placed: Map<String, Pair<Float, Float>> = emptyMap()): FamilyMap {
        val trees = Family.trees(people)
        if (trees.isEmpty()) return laySafe(people)
        class Part(val tree: String, val people: List<FamilyPerson>, val map: FamilyMap) {
            var dx = 0f
            var dy = 0f
            val top = map.spots.values.minOfOrNull { it.y } ?: TOP
            fun ground(dx: Float = this.dx, dy: Float = this.dy) = Ground(dx, dy + top - HEAD, dx + map.width, dy + map.height - FOOT)
        }
        val parts = trees.map { t -> (if (trees.size == 1) people else people.filter { it.tree == t }).let { Part(t, it, laySafe(it)) } }
        val done = mutableListOf<Part>()
        // Where everyone already on the map stands, to bring the next tree level with whoever it shares.
        val at = mutableMapOf<String, FamilySpot>()
        fun put(p: Part, dx: Float, dy: Float) {
            p.dx = dx; p.dy = dy
            p.map.spots.forEach { (id, s) -> at[id] = FamilySpot(s.x + dx, s.y + dy, s.row) }
            done += p
        }
        for (p in parts) {
            val (x, y) = placed[p.tree]?.takeIf { it.first.isFinite() && it.second.isFinite() } ?: continue
            val g = clear(p.ground(x, y + HEAD - p.top), done.map { it.ground() })
            put(p, g.x0, g.y0 + HEAD - p.top)
        }
        for (p in parts) {
            if (p in done) continue
            // Level with where the one they're the same as already stands.
            val dy = p.people.firstNotNullOfOrNull { q -> at[q.sameAs]?.let { a -> p.map.spots[q.id]?.let { b -> a.y - b.y } } }
                ?: people.firstNotNullOfOrNull { o -> p.people.firstOrNull { it.id == o.sameAs }?.let { q -> at[o.id]?.let { a -> p.map.spots[q.id]?.let { b -> a.y - b.y } } } }
                ?: (done.firstOrNull()?.let { it.dy + it.top - p.top } ?: 0f)
            put(p, if (done.isEmpty()) 0f else done.maxOf { it.dx + it.map.width } + GAP, dy)
        }
        // Nobody left of the map or above it, and room at the top for the names.
        val sx = EDGE - parts.minOf { it.ground().x0 }
        val sy = EDGE_TOP - parts.minOf { it.ground().y0 }
        val spots = mutableMapOf<String, FamilySpot>()
        val couples = mutableListOf<Pair<String, String>>()
        val buses = mutableListOf<FamilyBus>()
        val areas = mutableMapOf<String, TreeArea>()
        val wires = mutableListOf<FamilyWire>()
        for (p in parts) {
            val dx = p.dx + sx
            val dy = p.dy + sy
            val dr = kotlin.math.round(dy / ROW).toInt()
            p.map.spots.forEach { (id, s) -> spots[id] = FamilySpot(s.x + dx, s.y + dy, s.row + dr) }
            couples += p.map.couples
            p.map.buses.forEach { buses += it.moved(dx, dy) }
            p.map.wires.forEach { wires += it.moved(dx, dy) }
            areas[p.tree] = TreeArea(dx, dx + p.map.width, p.top + dy, dy + p.map.height)
        }
        val rows = spots.values.map { it.row }.let { r -> if (r.isEmpty()) 0 else r.max() - r.min() + 1 }
        return FamilyMap(spots, couples, buses, rows, areas.values.maxOf { it.x1 } + EDGE, areas.values.maxOf { it.y1 } - FOOT + EDGE, areas, wires)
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
            /** Someone a row or more below where their parents' children stand: they came down to stand beside a husband or wife. */
            fun cameDown(p: FamilyPerson) = p.parents.mapNotNull { gen[it] }.let { it.isNotEmpty() && it.max() < g - 1 }
            // [line] is the brothers and sisters being placed: each takes their own turn, in birth order, so none of
            // them is pulled out of it to stand beside a husband or wife they share a line with.
            fun take(p: FamilyPerson, into: MutableList<String>, line: Set<String> = emptySet()) {
                if (p.id in placed) return
                fun free(s: FamilyPerson) = gen[s.id] == g && s.id !in placed && s.id !in line
                val wed = index.marriages(p.id).filter(::free)
                if (wed.size >= 2) {
                    // Married more than once: the first on their left, the others on their right, in order. Each of
                    // those spouses' own other marriages stand on that spouse's far side, so every couple is side by side.
                    fun others(s: FamilyPerson) = index.marriages(s.id).filter { free(it) && it.id != p.id && wed.none { w -> w.id == it.id } }
                    others(wed[0]).reversed().forEach { put(it.id, into) }
                    put(wed[0].id, into); put(p.id, into)
                    wed.drop(1).forEach { s -> put(s.id, into); others(s).forEach { put(it.id, into) } }
                    return
                }
                put(p.id, into)
                wed.sortedBy { sides[it.id] ?: 9 }.forEach { s ->
                    put(s.id, into)
                    // Their spouse's other marriages stand on the spouse's far side.
                    index.marriages(s.id).filter(::free).forEach { put(it.id, into) }
                }
            }
            // Children of parents already on the map, family by family, left to right under their parents.
            // One who came down to a husband or wife here is placed beside that one, not as a line of their own.
            val families = here.filter { p -> p.parents.any { it in x } && !(cameDown(p) && index.spousesOf(p.id).any { s -> gen[s.id] == g && !cameDown(s) }) }
                .groupBy { p -> home(index, p) { it in x } }
            val ordered = families.entries.sortedBy { (parents, _) -> parents.mapNotNull { x[it] }.average() }
            for ((parents, kids) in ordered) {
                val run = mutableListOf<String>()
                val line = kids.map { it.id }.toSet()
                Family.inOrder(kids).forEach { take(it, run, line) }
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
        val drawn = wires(index, spots)
        val buses = lanes(index, spots, drawn)
        val wires = hopped(drawn, buses, couples, spots)
        val width = maxOf((spots.values.maxOfOrNull { it.x } ?: 0f) + CELL, wires.flatMap { it.points }.maxOfOrNull { it.first } ?: 0f) + PAD
        val height = TOP + (maxG - minG + 1) * ROW
        return FamilyMap(spots, couples, buses, maxG - minG + 1, width, height, wires = wires)
    }

    /**
     * Each person's generation: 0 for you, −1 for your parents, 1 for your children. A tree where that can't hold as
     * it is (someone married to their sister's daughter, or to their own father) is worked out by [layered].
     */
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
        val fits = index.people.all { p ->
            val g = gen.getValue(p.id)
            index.parents(p).all { gen.getValue(it.id) < g } && index.spousesOf(p.id).all { gen.getValue(it.id) == g }
        }
        return if (fits) gen else layered(index, gen)
    }

    /**
     * The rows when a marriage crosses generations. Every child is below both parents. A husband and wife share a row
     * when they can: the one who'd stand higher comes down, with their own family. They can't when one of them is
     * above the other by blood (a father and his daughter, a grandmother and her grandson): then each keeps their
     * row and their line goes round. [seed] is the plain reading, kept wherever it still holds.
     */
    private fun layered(index: Family.Index, seed: Map<String, Int>): Map<String, Int> {
        val ids = index.people.map { it.id }
        val leader = ids.associateWith { it }.toMutableMap()
        fun find(id: String): String {
            var r = id
            while (leader.getValue(r) != r) r = leader.getValue(r)
            var c = id
            while (leader.getValue(c) != r) { val n = leader.getValue(c); leader[c] = r; c = n }
            return r
        }
        fun kidsOf(id: String) = index.childrenOf(id).map { it.id }
        /** Is anyone in [to]'s row-group below someone in [from]'s, following children down? */
        fun above(from: String, to: String): Boolean {
            val members = ids.groupBy { find(it) }
            val goal = find(to)
            val seen = mutableSetOf<String>()
            val stack = ArrayDeque(listOf(find(from)))
            while (stack.isNotEmpty()) {
                val at = stack.removeLast()
                if (at == goal) return true
                if (!seen.add(at)) continue
                for (m in members.getValue(at)) for (k in kidsOf(m)) stack += find(k)
            }
            return false
        }
        // Marriages that still stand first, and the ones the plain reading already had in one row before the others.
        val pairs = buildList {
            val seen = mutableSetOf<String>()
            for (p in index.people) for (s in index.spousesOf(p.id)) if (seen.add(listOf(p.id, s.id).sorted().joinToString("|"))) add(p.id to s.id)
        }.sortedWith(compareBy<Pair<String, String>> { (a, b) -> if (index.ended(a, b)) 1 else 0 }.thenBy { (a, b) -> if (seed[a] == seed[b]) 0 else 1 })
        for ((a, b) in pairs) {
            if (find(a) == find(b) || above(a, b) || above(b, a)) continue
            leader[find(a)] = find(b)
        }
        val members = ids.groupBy { find(it) }
        val under = members.mapValues { (g, ms) -> ms.flatMap { kidsOf(it) }.map { find(it) }.filter { it != g }.distinct() }
        // Children before parents.
        val order = mutableListOf<String>()
        val state = mutableMapOf<String, Int>()
        fun visit(g: String) {
            if (state[g] != null) return
            state[g] = 1
            for (k in under.getValue(g)) visit(k)
            order += g
        }
        members.keys.forEach(::visit)
        val level = mutableMapOf<String, Int>()
        for (g in order.asReversed()) {
            val at = level.getOrPut(g) { 0 }
            for (k in under.getValue(g)) level[k] = maxOf(level[k] ?: 0, at + 1)
        }
        // Parents stand just above their first children, not at the top of the map.
        for (g in order) under.getValue(g).minOfOrNull { level.getValue(it) }?.let { level[g] = it - 1 }
        // Each family that hangs together keeps its place: you at 0, anyone apart from you where they were.
        val out = mutableMapOf<String, Int>()
        val me = index.people.firstOrNull { it.me }?.id
        for (start in listOfNotNull(me) + ids) {
            if (start in out) continue
            val part = mutableListOf<String>()
            val queue = ArrayDeque(listOf(start))
            val seen = mutableSetOf(start)
            while (queue.isNotEmpty()) {
                val id = queue.removeFirst()
                part += id
                val p = index.byId.getValue(id)
                for (n in index.parents(p).map { it.id } + kidsOf(id) + index.spousesOf(id).map { it.id }) if (seen.add(n)) queue += n
            }
            val shift = seed.getValue(start) - level.getValue(find(start))
            part.forEach { out[it] = level.getValue(find(it)) + shift }
        }
        return out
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
                val firstKin = us.indexOfFirst { wanted(it) != null }
                us.forEachIndexed { i, u ->
                    val least = if (cursor == Float.NEGATIVE_INFINITY) null else cursor + if (i == 0) STEP + APART else STEP
                    // Where their children stand now: a unit before them that was pushed right took those children along.
                    val own = wanted(u)
                    // Brothers and sisters before the first one with children stand packed up to them.
                    val want = own ?: if (i < firstKin) wanted(us[firstKin])!! - STEP * (i until firstKin).sumOf { us[it].size } else null
                    val left = when {
                        want == null -> least ?: 0f
                        least == null -> want
                        else -> maxOf(want, least)
                    }
                    if (own != null && left > own + 0.5f) push(u, left - own)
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
    private fun lanes(index: Family.Index, spots: Map<String, FamilySpot>, wires: List<FamilyWire>): List<FamilyBus> {
        val families = index.people.filter { p -> p.parents.isNotEmpty() && p.id in spots && p.parents.any { it in spots } }
            .groupBy { p -> home(index, p) { it in spots } }
        val cells = cells(index, spots)
        // Where the marriage lines that go round run down: a child's own way down takes another gap.
        val taken = wires.flatMap { w -> w.points.zipWithNext().filter { (a, b) -> a.first == b.first && kotlin.math.abs(a.second - b.second) > ROW / 2 }.map { (a, _) -> a.first } }
        class Span(val parents: List<String>, val kids: List<String>, val away: Map<String, String>, val row: Int, val from: Float, val to: Float, val trunk: Pair<Float, Float>?, val joined: Boolean, val via: Map<String, Float>)
        val spans = families.map { (parents, kids) ->
            val away = kids.mapNotNull { k -> k.parents.firstOrNull { it !in parents && it in spots }?.let { k.id to it } }.toMap()
            val row = parents.maxOf { spots.getValue(it).row }
            // Parents in two rows: the line starts on their marriage line beside the lower one, or under that one's name.
            var trunk: Pair<Float, Float>? = null
            var joined = false
            if (parents.size == 2 && spots.getValue(parents[0]).row != spots.getValue(parents[1]).row) {
                val low = spots.getValue(parents.maxBy { spots.getValue(it).row })
                val join = wires.firstOrNull { (it.a == parents[0] && it.b == parents[1]) || (it.a == parents[1] && it.b == parents[0]) }?.join
                trunk = join ?: ((low.x + CELL / 2) to (low.y + PHOTO + 52))
                joined = join != null
            }
            // A child more than a row down: their line goes between the people in the rows it passes.
            val via = kids.mapNotNull { k ->
                val s = spots.getValue(k.id)
                if (s.row <= row + 1) return@mapNotNull null
                val mid = s.x + CELL / 2
                val clear = cells.column(row + 1 until s.row, mid, mid) { x -> taken.any { kotlin.math.abs(it - x) < 4f } }
                if (kotlin.math.abs(clear - mid) < 0.5f) null else k.id to clear
            }.toMap()
            val tops = if (trunk != null) listOf(trunk.first) else (parents + away.values).map { spots.getValue(it).x + CELL / 2 }
            val xs = tops + kids.map { spots.getValue(it.id).x + CELL / 2 } + via.values
            Span(parents, kids.map { it.id }, away, row, xs.min(), xs.max(), trunk, joined, via)
        }
        val out = mutableListOf<FamilyBus>()
        for ((row, inRow) in spans.groupBy { it.row }) {
            val ends = mutableListOf<Float>()
            for (s in inRow.sortedBy { it.from }) {
                var lane = ends.indexOfFirst { it < s.from - 6f }
                if (lane < 0) { lane = ends.size; ends += s.to } else ends[lane] = s.to
                val y = TOP + row * ROW + LANE0 + (lane % 4) * LANE
                out += FamilyBus(s.parents, s.kids, y, s.away, s.trunk, s.joined, s.via)
            }
        }
        return out
    }

    // ---- marriage lines that go round ----

    /** How far over a row's photos a marriage line runs across, and how far over that a second one does. */
    private const val STRIP = TAG + 8f
    private const val STRIP_STEP = 6f
    /** How high over a child's photo their line turns in, when it came down a clear way beside them. */
    const val ELBOW = 43f
    /** How big the step over a crossed line is. */
    const val HOP = 4.5f

    /** Who stands where, row by row, to find a way between them. */
    private class Cells(spots: Map<String, FamilySpot>, couples: List<Pair<FamilySpot, FamilySpot>>) {
        val rows: Map<Int, List<FamilySpot>> = spots.values.groupBy { it.row }
        /** The gaps a side-by-side couple's line and their children's fill, row by row: a way down keeps out of them when another is near. */
        val held: Map<Int, List<Float>> = couples.groupBy({ it.first.row }, { (it.first.x + it.second.x) / 2 + CELL / 2 })
        fun blocked(row: Int, x: Float): Boolean = rows[row].orEmpty().any { x > it.x - 6f && x < it.x + CELL + 6f }
        /** A way down through [through] with nobody in it: the gap nearest to [near] and [also]. */
        fun column(through: IntRange, near: Float, also: Float, extra: List<Float> = emptyList(), busy: (Float) -> Boolean = { false }): Float {
            val gaps = through.flatMap { rows[it].orEmpty() }.flatMap { listOf(it.x - 8f, it.x + CELL + 8f) }
            fun far(x: Float) = kotlin.math.abs(x - near) + kotlin.math.abs(x - also) +
                (if (through.any { row -> held[row].orEmpty().any { kotlin.math.abs(it - x) < 2f } }) 4 * STEP else 0f) + if (busy(x)) 2.5f * STEP else 0f
            return (listOf(near, also) + extra + gaps).distinct().filter { x -> through.none { blocked(it, x) } }.minByOrNull(::far) ?: near
        }
    }

    private fun cells(index: Family.Index, spots: Map<String, FamilySpot>) = Cells(spots, buildList {
        for (p in index.people) for (s in index.spousesOf(p.id)) {
            val a = spots[p.id] ?: continue
            val b = spots[s.id] ?: continue
            if (a.x < b.x && beside(a, b)) add(a to b)
        }
    })

    /** A child's line from where their parents' starts, corner by corner: down to the lane, along it, and down to them. */
    fun drop(bus: FamilyBus, from: Pair<Float, Float>, kid: String, s: FamilySpot): List<Pair<Float, Float>> {
        val mid = s.x + CELL / 2
        val by = bus.via[kid]
        val all = if (by == null) listOf(from, from.first to bus.laneY, mid to bus.laneY, mid to s.y - 5)
        else listOf(from, from.first to bus.laneY, by to bus.laneY, by to s.y - ELBOW, mid to s.y - ELBOW, mid to s.y - 5)
        // A corner that isn't one (straight down from the parents) is left out.
        val out = mutableListOf(all.first())
        for (p in all.drop(1)) if (kotlin.math.abs(p.first - out.last().first) + kotlin.math.abs(p.second - out.last().second) >= 0.5f) out += p
        return out.filterIndexed { i, p -> i == 0 || i == out.lastIndex || !(out[i - 1].first == p.first && out[i + 1].first == p.first) && !(out[i - 1].second == p.second && out[i + 1].second == p.second) }
    }

    /** Where a family's line starts: the middle of a couple's line, a marriage line that went round, or under each parent's name. */
    fun trunks(bus: FamilyBus, spots: Map<String, FamilySpot>): List<Pair<Float, Float>> {
        val ps = bus.parents.mapNotNull { spots[it] }
        return when {
            bus.trunk != null -> listOf(bus.trunk)
            ps.size == 2 && beside(ps[0], ps[1]) -> listOf((ps[0].x + ps[1].x) / 2 + CELL / 2 to ps[0].y + PHOTO / 2)
            else -> ps.map { (it.x + CELL / 2) to (it.y + PHOTO + 52) }
        }
    }
    /** The line starts on a marriage line, so it gets a dot there. */
    fun dotted(bus: FamilyBus, spots: Map<String, FamilySpot>): Boolean =
        bus.joined || (bus.trunk == null && bus.parents.mapNotNull { spots[it] }.let { it.size == 2 && beside(it[0], it[1]) })

    /** A line through [points] as the path of a web page's drawing: the turns rounded, a small step over each line in [hops]. */
    fun svg(points: List<Pair<Float, Float>>, hops: List<List<Float>> = emptyList()): String {
        fun n(v: Float): String = ((v * 10).toInt() / 10f).toString().removeSuffix(".0")
        val out = StringBuilder("M${n(points[0].first)} ${n(points[0].second)}")
        for (i in 0 until points.size - 1) {
            val (ax, ay) = points[i]
            val (bx, by) = points[i + 1]
            val ux = kotlin.math.sign(bx - ax); val uy = kotlin.math.sign(by - ay)
            for (h in hops.getOrNull(i).orEmpty()) {
                val hx = if (uy == 0f) h else ax
                val hy = if (uy == 0f) ay else h
                out.append("L${n(hx - ux * HOP)} ${n(hy - uy * HOP)}A$HOP $HOP 0 0 ${if (ux + uy > 0) 1 else 0} ${n(hx + ux * HOP)} ${n(hy + uy * HOP)}")
            }
            val next = points.getOrNull(i + 2)
            if (next == null) { out.append("L${n(bx)} ${n(by)}"); continue }
            val r = minOf(10f, (kotlin.math.abs(bx - ax) + kotlin.math.abs(by - ay)) / 2, (kotlin.math.abs(next.first - bx) + kotlin.math.abs(next.second - by)) / 2)
            out.append("L${n(bx - ux * r)} ${n(by - uy * r)}Q${n(bx)} ${n(by)} ${n(bx + kotlin.math.sign(next.first - bx) * r)} ${n(by + kotlin.math.sign(next.second - by) * r)}")
        }
        return out.toString()
    }

    /** Side by side: one row, a step apart. */
    fun beside(a: FamilySpot, b: FamilySpot) = a.row == b.row && kotlin.math.abs(a.x - b.x) <= STEP + 1

    /**
     * A line for every marriage whose two aren't side by side, corners only; where it crosses others is found by
     * [hopped] once the families' lines are known. In one row it runs over the heads of the people between, as it
     * always has. Across rows it leaves the upper one, comes down a gap with nobody in it and reaches the lower one's
     * side: from their side when the gap is right beside them, else over their head.
     */
    private fun wires(index: Family.Index, spots: Map<String, FamilySpot>): List<FamilyWire> {
        val cells = cells(index, spots)
        val pairs = buildList {
            val seen = mutableSetOf<String>()
            for (p in index.people) for (s in index.spousesOf(p.id)) {
                val a = spots[p.id] ?: continue
                val b = spots[s.id] ?: continue
                if (seen.add(listOf(p.id, s.id).sorted().joinToString("|")) && !beside(a, b)) add(p.id to s.id)
            }
        }
        /** Someone married stands right beside [id] on that side, so their line already leaves from there. */
        fun taken(id: String, right: Boolean): Boolean {
            val s = spots.getValue(id)
            return index.spousesOf(id).any { o -> spots[o.id]?.let { beside(s, it) && (it.x > s.x) == right } == true }
        }
        // Lines across in the same strip sit one over the other where they'd overlap.
        val strips = mutableMapOf<Int, MutableList<Triple<Float, Float, Int>>>()
        fun strip(row: Int, y: Float, x1: Float, x2: Float): Float {
            val lo = minOf(x1, x2); val hi = maxOf(x1, x2)
            val used = strips.getOrPut(row) { mutableListOf() }
            val lane = (0..1).firstOrNull { l -> used.none { it.third == l && lo < it.second + 8f && hi > it.first - 8f } } ?: 1
            used += Triple(lo, hi, lane)
            return y - STRIP - lane * STRIP_STEP
        }
        // The stretches down that earlier lines took: a later one takes another gap when one is near, or runs beside it.
        val runs = mutableListOf<Triple<Float, Float, Float>>()
        fun busy(x: Float, y1: Float, y2: Float) = runs.any { kotlin.math.abs(it.first - x) < 4f && y1 < it.third && y2 > it.second }
        val out = mutableListOf<FamilyWire>()
        for ((p, q) in pairs) {
            val sp = spots.getValue(p); val sq = spots.getValue(q)
            if (sp.row == sq.row) {
                val (left, right) = if (sp.x < sq.x) sp to sq else sq to sp
                val xa = left.x + CELL / 2 + PHOTO / 2 - 4
                val xb = right.x + CELL / 2 - PHOTO / 2 + 4
                val top = strip(left.row, left.y, xa, xb)
                out += FamilyWire(p, q, listOf(xa to left.y - 5, xa to top, xb to top, xb to right.y - 5), emptyList(), (xa + xb) / 2 to top)
                continue
            }
            val (upId, lowId) = if (sp.row < sq.row) p to q else q to p
            val up = spots.getValue(upId); val low = spots.getValue(lowId)
            val upMid = up.x + CELL / 2; val lowMid = low.x + CELL / 2
            // The gaps right beside each of them come first: a line that leaves or arrives from the side is the shortest to read.
            val y1 = up.y - STRIP; val y2 = low.y + PHOTO / 2
            val middle = cells.column(up.row until low.row, lowMid, upMid, listOf(low.x - 8f, low.x + CELL + 8f, up.x - 8f, up.x + CELL + 8f)) { busy(it, y1, y2) }
            // Still a gap another line runs down: beside that line, on the lower one's side of it.
            val aside = if (lowMid < middle) -5f else 5f
            val gap = when { !busy(middle, y1, y2) -> middle; !busy(middle + aside, y1, y2) -> middle + aside; else -> middle - aside }
            val points = mutableListOf<Pair<Float, Float>>()
            val upRight = gap > upMid
            val upSide = (kotlin.math.abs(middle - (up.x - 8f)) < 0.5f || kotlin.math.abs(middle - (up.x + CELL + 8f)) < 0.5f) && !taken(upId, upRight)
            if (upSide) {
                points += (upMid + (if (upRight) 1 else -1) * (PHOTO / 2 + 6)) to (up.y + PHOTO / 2)
                points += gap to (up.y + PHOTO / 2)
            } else {
                val x = upMid + (if (upRight) 1 else -1) * (PHOTO / 2 - 4)
                val top = strip(up.row, up.y, x, gap)
                points += x to (up.y - 5)
                points += x to top
                points += gap to top
            }
            val lowRight = gap > lowMid
            val nextTo = kotlin.math.abs(middle - (low.x - 8f)) < 0.5f || kotlin.math.abs(middle - (low.x + CELL + 8f)) < 0.5f
            var join: Pair<Float, Float>? = null
            if (nextTo && !taken(lowId, lowRight)) {
                points += gap to (low.y + PHOTO / 2)
                points += (lowMid + (if (lowRight) 1 else -1) * (PHOTO / 2 + 6)) to (low.y + PHOTO / 2)
                join = gap to (low.y + PHOTO / 2)
            } else {
                val x = lowMid + (if (lowRight) 1 else -1) * (PHOTO / 2 - 4)
                val top = strip(low.row, low.y, gap, x)
                points += gap to top
                if (kotlin.math.abs(gap - x) >= 0.5f) { points += x to top; points += x to (low.y - 5) } else points += gap to (low.y - 5)
                // Their children hang where the line passes the gap beside the lower one, when it does and nobody is in the way.
                val by = if (lowRight) low.x + CELL + 8f else low.x - 8f
                if (by > minOf(gap, x) - 0.5f && by < maxOf(gap, x) + 0.5f && !taken(lowId, lowRight) && !cells.blocked(low.row, by)) join = by to top
            }
            val down = points.zipWithNext().filter { (a, b) -> a.first == b.first }.maxByOrNull { (a, b) -> kotlin.math.abs(a.second - b.second) }
            val mark = down?.let { (a, b) -> a.first to (a.second + b.second) / 2 } ?: points[points.size / 2]
            points.zipWithNext().forEach { (a, b) -> if (a.first == b.first) runs += Triple(a.first, minOf(a.second, b.second), maxOf(a.second, b.second)) }
            // Their children's line hangs from the join, down to the lanes under the row.
            join?.let { runs += Triple(it.first, it.second, low.y + LANE0 + 4 * LANE) }
            out += FamilyWire(upId, lowId, points, emptyList(), mark, join)
        }
        return out
    }

    /** A stretch of a line, straight across or straight down. */
    private class Seg(val x1: Float, val y1: Float, val x2: Float, val y2: Float)

    /** The stretches of every family's line and every side-by-side couple's, as the map draws them. */
    private fun drawn(buses: List<FamilyBus>, couples: List<Pair<String, String>>, spots: Map<String, FamilySpot>): List<Seg> {
        val out = mutableListOf<Seg>()
        for ((a, b) in couples) {
            val sa = spots[a] ?: continue
            val sb = spots[b] ?: continue
            if (beside(sa, sb)) out += Seg(sa.x + CELL / 2 + PHOTO / 2 + 6, sa.y + PHOTO / 2, sb.x + CELL / 2 - PHOTO / 2 - 6, sa.y + PHOTO / 2)
        }
        for (bus in buses) for (from in trunks(bus, spots)) for (k in bus.kids) {
            val spot = spots[k] ?: continue
            drop(bus, from, k, spot).zipWithNext().forEach { (a, b) -> out += Seg(a.first, a.second, b.first, b.second) }
        }
        return out
    }

    /** [wires] with the places each one crosses a family's line, a couple's line, or a line that went round before it. */
    private fun hopped(wires: List<FamilyWire>, buses: List<FamilyBus>, couples: List<Pair<String, String>>, spots: Map<String, FamilySpot>): List<FamilyWire> {
        val others = drawn(buses, couples, spots).toMutableList()
        fun inside(v: Float, a: Float, b: Float, pad: Float) = v > minOf(a, b) + pad && v < maxOf(a, b) - pad
        return wires.map { w ->
            val hops = w.points.zipWithNext().map { (a, b) ->
                val flat = a.second == b.second
                val at = others.filter { o ->
                    if (flat) o.x1 == o.x2 && inside(o.x1, a.first, b.first, 15f) && inside(a.second, o.y1, o.y2, 0.5f)
                    else o.y1 == o.y2 && inside(o.y1, a.second, b.second, 15f) && inside(a.first, o.x1, o.x2, 0.5f)
                }.map { if (flat) it.x1 else it.y1 }.sorted()
                // Lines that lie on each other cross at one place, and two crossings a hair apart are one step.
                val kept = mutableListOf<Float>()
                for (v in at) if (kept.isEmpty() || v - kept.last() > 11f) kept += v
                if ((if (flat) b.first - a.first else b.second - a.second) < 0) kept.asReversed().toList() else kept.toList()
            }
            w.points.zipWithNext().forEach { (a, b) -> others += Seg(a.first, a.second, b.first, b.second) }
            w.copy(hops = hops)
        }
    }

    /** The parents on the map that [p] hangs under, in a fixed order: the one they live with, or all of them. */
    private fun home(index: Family.Index, p: FamilyPerson, onMap: (String) -> Boolean): List<String> =
        index.home(p).filter(onMap).sorted().ifEmpty { p.parents.filter(onMap).sorted() }

    /** The middle of the photo, where lines join a person. */
    fun photoCentre(s: FamilySpot): Pair<Float, Float> = (s.x + CELL / 2) to (s.y + PHOTO / 2)
}
