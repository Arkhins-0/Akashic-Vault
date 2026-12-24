package com.arkhins.akashic.vault

/**
 * Every change to the family tree, worked out as the whole tree after it. Nothing here touches the vault:
 * a change takes the people as they are and gives back the people as they should be, already put in order
 * by [tidy], so the page that asks and the tests that check use the very same rules.
 *
 * The rules [tidy] keeps, whatever was done:
 *  - nobody points at someone who isn't in the tree, at themselves, or at their own descendant as a parent;
 *  - anyone may be married to anyone else in their tree, a parent or a child included: the tree records, it doesn't judge;
 *  - one person at most is "you";
 *  - someone's only husband or wife is the other parent of their children, unless another parent is known or
 *    the child is said to be that parent's alone: a couple and their children are one family, whichever of them
 *    was added first;
 *  - among the children of the same parents no two share a birth-order place;
 *  - a "?" exists only to hold a place: one with no place, no children and no spouse goes, and a place
 *    nobody holds (the 2nd, when there's a 1st and a 3rd) gets a "?", less one for each known child whose
 *    place isn't known yet (they're one of those);
 *  - someone married more than once has their marriages numbered 1, 2, 3 with no gaps;
 *  - brothers and sisters an older version left without the parent that joined them get a "?" parent back.
 */
object FamilyEdits {
    /** A change that can't be made, and why, in words for the screen. */
    class Refused(val why: String) : Exception(why)

    /** A "?" nobody has filled anything in for. */
    fun bare(p: FamilyPerson): Boolean = !p.known && !p.me && p.name.isBlank() && p.gender.isEmpty() && p.photos.isEmpty() && p.notes.isBlank() &&
        !p.born.known && !p.died && p.contactId.isBlank() && p.relationEn.isBlank() && p.relationTa.isBlank()

    /** The most children one family is given places for. */
    const val MOST = 30

    private fun groupKey(p: FamilyPerson): List<String> = p.parents.sorted()

    /** Tells a "?" that only holds a place (nothing known, no children, no spouse) from everyone else. */
    private fun freeIn(people: List<FamilyPerson>): (FamilyPerson) -> Boolean {
        val hasKids = people.flatMap { it.parents }.toSet()
        val married = (people.filter { it.spouses.isNotEmpty() }.map { it.id } + people.flatMap { it.spouses }).toSet()
        return { p -> bare(p) && p.id !in hasKids && p.id !in married }
    }

    /** The children of the same parents as [p], without [p]. */
    private fun others(people: List<FamilyPerson>, p: FamilyPerson): List<FamilyPerson> =
        if (p.parents.isEmpty()) emptyList() else groupKey(p).let { key -> people.filter { it.id != p.id && groupKey(it) == key } }

    /** Where [p] stands in the line: their place, or the open one they're counted in while theirs isn't known. */
    private fun seat(people: List<FamilyPerson>, p: FamilyPerson): Int =
        if (p.parents.isEmpty()) 0 else Family.seats(others(people, p) + p)[p.id] ?: 0

    /**
     * [id] put at [place] among their brothers and sisters, the others moving as people in a line do. [from] is
     * the place they leave (0 when they had none): moving up or down the line shifts the ones between; coming
     * in new fills a "?" there, or pushes everyone from there on one place down. A place past the end of the
     * line moves nobody: what was said about the others stays, and the place left behind becomes a "?".
     */
    private fun moveTo(people: List<FamilyPerson>, id: String, from: Int, place: Int, now: Long): List<FamilyPerson> {
        val p = people.firstOrNull { it.id == id } ?: return people
        if (p.parents.isEmpty() || place <= 0) return people.map { if (it.id == id) it.copy(birthOrder = 0) else it }
        val group = others(people, p).map { it.id }.toSet()
        val free = freeIn(people)
        val holder = people.firstOrNull { it.id in group && it.birthOrder == place }
        val top = people.filter { it.id in group }.maxOfOrNull { it.birthOrder } ?: 0
        var gone: String? = null
        var pushFrom = 0
        if (from <= 0 && holder != null) { if (free(holder)) gone = holder.id else pushFrom = place }
        fun shift(o: Int): Int = when {
            from > 0 && place < from && o in place until from -> o + 1
            from > 0 && place > from && place <= top && o in (from + 1)..place -> o - 1
            pushFrom > 0 && o >= pushFrom -> o + 1
            else -> o
        }
        return people.filter { it.id != gone }.map { q ->
            when {
                q.id == id -> q.copy(birthOrder = place)
                q.id in group && q.birthOrder > 0 && shift(q.birthOrder) != q.birthOrder -> q.copy(birthOrder = shift(q.birthOrder), updatedAt = now)
                else -> q
            }
        }
    }

    /**
     * The tree put right. [first] is the person just placed: they keep their birth-order place over anyone
     * else who has it. New "?" get their ids from [newId].
     */
    fun tidy(people: List<FamilyPerson>, first: String? = null, newId: () -> String, now: Long): List<FamilyPerson> {
        // 1. Links that lead nowhere, to oneself, or round in a circle.
        var list = people.filter { it.id.isNotBlank() }.distinctBy { it.id }
        val ids = list.map { it.id }.toSet()
        // A "?" made without a tree (an older version, a holder) belongs to the one tree everyone it's tied to is in.
        run {
            val at = list.associate { it.id to it.tree }
            val kids = mutableMapOf<String, MutableList<String>>()
            for (c in list) for (q in c.parents) kids.getOrPut(q) { mutableListOf() } += c.id
            val wedBy = mutableMapOf<String, MutableList<String>>()
            for (q in list) for (w in q.spouses) wedBy.getOrPut(w) { mutableListOf() } += q.id
            list = list.map { q ->
                if (q.tree.isNotEmpty() || q.known || q.me || q.sameAs.isNotEmpty()) return@map q
                val near = (q.parents + q.spouses + kids[q.id].orEmpty() + wedBy[q.id].orEmpty()).mapNotNull { at[it] }.toSet()
                near.singleOrNull()?.takeIf { it.isNotEmpty() }?.let { q.copy(tree = it) } ?: q
            }
        }
        // Ties stay inside a tree; only "the same as" reaches into another.
        val treeOf = list.associate { it.id to it.tree }
        // Friends and partners stand beside someone, never in the rows: no parents, husbands or wives, no place in a line.
        val kinIds = list.filter { it.kin }.map { it.id }.toSet()
        list = list.map { p ->
            if (!p.kin) {
                val of = p.tieOf.takeIf { it in ids && it != p.id }.orEmpty()
                return@map if (p.parents.isEmpty() && p.spouses.isEmpty() && p.birthOrder == 0 && p.sameAs.isEmpty() && !p.me && of == p.tieOf) p
                    else p.copy(parents = emptyList(), spouses = emptyList(), birthOrder = 0, sameAs = "", me = false, oneParent = false, tieOf = of)
            }
            val parents = p.parents.filter { it in kinIds && it != p.id && treeOf[it] == p.tree }.distinct().take(2)
            val spouses = p.spouses.filter { it in kinIds && it != p.id && treeOf[it] == p.tree }.distinct()
            val one = p.oneParent && parents.size == 1
            val same = p.sameAs.takeIf { it in kinIds && it != p.id && treeOf[it] != p.tree }.orEmpty()
            if (parents == p.parents && spouses == p.spouses && one == p.oneParent && same == p.sameAs && p.tieOf.isEmpty()) p
            else p.copy(parents = parents, spouses = spouses, oneParent = one, sameAs = same, tieOf = "")
        }
        list = twins(list, now)
        list = otherParents(list, now)
        list = breakCircles(list)
        // What's said about a marriage, or who a child lives with, goes when the tie it's about does.
        val wedTo = Family.Index(list).spouses
        list = list.map { p ->
            val said = p.marriages.filter { it.with in wedTo[p.id].orEmpty() }.distinctBy { it.with }
            val home = p.livesWith.takeIf { it in p.parents }.orEmpty()
            if (said == p.marriages && home == p.livesWith) p else p.copy(marriages = said, livesWith = home, livesSince = if (home.isEmpty()) 0 else p.livesSince)
        }
        list = list.map { p -> if (p.birthOrder < 0) p.copy(birthOrder = 0) else p }
        // A place in the line with no parents: an older version took their parent out from over them. Places
        // that fit one line are one family, and get a "?" parent back; otherwise the places mean nothing now.
        // Each tree on its own: two trees' lost places are never one family.
        for ((tree, lost) in list.filter { it.parents.isEmpty() && it.birthOrder > 0 }.groupBy { it.tree }) {
            val together = lost.map { it.id }.toSet()
            if (lost.size >= 2 && lost.map { it.birthOrder }.toSet().size == lost.size) {
                val parent = FamilyPerson(id = newId(), known = false, tree = tree, createdAt = now, updatedAt = now)
                list = list.map { if (it.id in together) it.copy(parents = listOf(parent.id)) else it } + parent
            } else list = list.map { if (it.id in together) it.copy(birthOrder = 0) else it }
        }

        // 2. One "you".
        val mes = list.filter { it.me }
        if (mes.size > 1) {
            val keep = mes.firstOrNull { it.id == first } ?: mes.maxByOrNull { it.updatedAt }!!
            list = list.map { if (it.me && it.id != keep.id) it.copy(me = false) else it }
        }

        // 3. Birth order, family by family.
        repeat(2) {
            val free = freeIn(list)
            val changed = mutableMapOf<String, FamilyPerson>()
            val gone = mutableSetOf<String>()
            val added = mutableListOf<FamilyPerson>()
            for ((parents, members) in list.filter { it.parents.isNotEmpty() }.groupBy(::groupKey)) {
                val holders = members.filter(free)
                val real = members.filter { !free(it) }
                val taken = mutableMapOf<Int, String>()
                // Known people take their places: the one just placed first, then by place, the latest change winning a tie.
                real.filter { it.birthOrder > 0 }
                    .sortedWith(compareBy<FamilyPerson> { if (it.id == first) 0 else 1 }.thenBy { it.birthOrder }.thenByDescending { it.updatedAt }.thenBy { it.createdAt })
                    .forEach { p ->
                        var at = p.birthOrder
                        while (at in taken) at++
                        taken[at] = p.id
                        if (at != p.birthOrder) changed[p.id] = p.copy(birthOrder = at)
                    }
                // Each "?" keeps its place if it's still open; the rest are spare.
                val spare = mutableListOf<FamilyPerson>()
                holders.sortedWith(compareBy<FamilyPerson> { it.birthOrder }.thenBy { it.createdAt }).forEach { h ->
                    if (h.birthOrder > 0 && h.birthOrder !in taken) taken[h.birthOrder] = h.id else spare += h
                }
                // Places nobody holds, less one for each known child whose place isn't known yet.
                val top = taken.keys.maxOrNull() ?: 0
                val unplaced = real.count { it.birthOrder <= 0 }
                val open = (1..top).filter { it !in taken }
                val fill = open.take((open.size - unplaced).coerceAtLeast(0))
                fill.forEachIndexed { i, place ->
                    val h = spare.getOrNull(i)
                    if (h != null) changed[h.id] = h.copy(birthOrder = place)
                    else added += FamilyPerson(id = newId(), known = false, parents = parents, birthOrder = place, tree = members.first().tree, createdAt = now, updatedAt = now)
                }
                spare.drop(fill.size).forEach { gone += it.id }
            }
            // A "?" tied to nobody at all.
            if (list.size > 1) list.filter { it.parents.isEmpty() && free(it) }.forEach { gone += it.id }
            if (changed.isEmpty() && gone.isEmpty() && added.isEmpty()) return@repeat
            list = list.filter { it.id !in gone }.map { changed[it.id] ?: it } + added
        }

        // 4. Marriages numbered, for anyone married more than once.
        val index = Family.Index(list)
        val wed = mutableMapOf<String, Int>()
        for (p in list) {
            val all = index.marriages(p.id)
            if (all.size < 2) continue
            all.forEachIndexed { i, s -> if (s.id !in wed) wed[s.id] = i + 1 }
        }
        list = list.map { p ->
            val n = wed[p.id] ?: if (index.spousesOf(p.id).isEmpty()) 0 else p.wedOrder
            if (n != p.wedOrder) p.copy(wedOrder = n) else p
        }
        return list
    }

    /** What's said about [from], given to [to]: the name, the dates, the photos, the notes. Not where they stand. */
    fun details(from: FamilyPerson, to: FamilyPerson): FamilyPerson = to.copy(
        known = from.known, name = from.name, gender = from.gender, born = from.born, bornAbout = from.bornAbout, died = from.died, diedOn = from.diedOn,
        contactId = from.contactId, photos = from.photos, relationEn = from.relationEn, relationTa = from.relationTa, notes = from.notes,
    )

    /**
     * Someone in a second tree is the same person as in their first: what's said about them is kept there, and here only
     * the words to know them by (their photos aren't kept twice). They're never "you"; you are in your own tree.
     */
    private fun twins(people: List<FamilyPerson>, now: Long): List<FamilyPerson> {
        if (people.none { it.sameAs.isNotEmpty() }) return people
        val byId = people.associateBy { it.id }.toMutableMap()
        for (c in people.filter { it.sameAs.isNotEmpty() }) {
            var o = byId[c.sameAs] ?: continue
            // Photos put on them here, before there were any there, go there.
            if (o.photos.isEmpty() && c.photos.isNotEmpty()) { o = o.copy(photos = c.photos, updatedAt = now); byId[o.id] = o }
            val next = details(o, c).copy(photos = emptyList(), me = false)
            if (next != byId[c.id]) byId[c.id] = next
        }
        return people.map { byId.getValue(it.id) }
    }

    /**
     * [id]'s own family, as a tree of its own beside yours: they stand in it as the same person, and their parents,
     * brothers and sisters are added there. Gives the tree and the id they have in it.
     */
    fun startTree(people: List<FamilyPerson>, id: String, newId: () -> String, now: Long): Pair<List<FamilyPerson>, String> {
        val p = people.firstOrNull { it.id == id } ?: throw Refused("They aren't in the tree any more.")
        val first = people.firstOrNull { it.id == p.sameAs } ?: p
        if (!first.known || first.name.isBlank()) throw Refused("Give them a name first, so their family's tree can be called after them.")
        people.firstOrNull { it.sameAs == first.id || (it.id == first.sameAs) }?.let { throw Refused("${first.shown} already stands in another tree.") }
        val copy = details(first, FamilyPerson(id = newId(), createdAt = now, updatedAt = now)).let { it.copy(tree = it.id, sameAs = first.id, photos = emptyList()) }
        return tidy(people + copy, copy.id, newId, now) to copy.id
    }

    /**
     * Who could go with [id] to their own family's tree: everyone on their side, as [goes] (ticked to begin with) and
     * [tied] (also married into the other side, so they stay unless picked, and their children with them). [id]'s
     * husbands, wives and children are never on it: they belong where [id] is.
     */
    class Side(val goes: List<String>, val tied: List<String>, val own: List<String> = emptyList())

    fun sideOf(people: List<FamilyPerson>, id: String): Side {
        val byId = people.associateBy { it.id }
        val x = byId[id]?.let { p -> byId[p.sameAs]?.takeIf { p.sameAs.isNotEmpty() } ?: p } ?: return Side(emptyList(), emptyList())
        val index = Family.Index(people.filter { it.tree == x.tree })
        fun down(from: String): Set<String> {
            val out = mutableSetOf<String>()
            val q = ArrayDeque(listOf(from))
            while (q.isNotEmpty()) for (k in index.childrenOf(q.removeFirst())) if (out.add(k.id)) q += k.id
            return out
        }
        val mine = down(x.id) + x.id + index.spousesOf(x.id).map { it.id }
        // Up through the parents, then down from each of them: everyone of their blood.
        val up = mutableListOf<String>()
        val q = ArrayDeque(index.parents(x).map { it.id })
        while (q.isNotEmpty()) { val a = q.removeFirst(); if (a !in up) { up += a; index.byId[a]?.let { p -> q += index.parents(p).map { it.id } } } }
        val blood = (up + up.flatMap { down(it) }).distinct().filter { it !in mine }
        val inBlood = blood.toSet()
        // Everyone else, and which of them hang together with [id]'s own side without going through their blood.
        val rest = index.people.map { it.id }.filter { it !in inBlood && it != x.id }.toSet()
        fun near(a: String): List<String> = index.byId[a]?.let { p -> index.parents(p).map { it.id } } .orEmpty() +
            index.childrenOf(a).map { it.id } + index.spousesOf(a).map { it.id }
        fun reach(from: Collection<String>, within: Set<String>): Set<String> {
            val out = from.filter { it in within }.toMutableSet()
            val q = ArrayDeque(out.toList())
            while (q.isNotEmpty()) for (n in near(q.removeFirst())) if (n in within && out.add(n)) q += n
            return out
        }
        val ours = reach(mine - x.id, rest)
        // A husband or wife whose people are on [id]'s own side ties the one they married to it; any other goes with
        // the one they married, and their own people with them.
        val tiedTo = mutableSetOf<String>()
        val wed = mutableListOf<String>()
        for (b in blood) for (s in index.spousesOf(b)) {
            if (s.id in inBlood) continue
            // Married to one of [id]'s own (a daughter married to her mother's brother, a sister to her husband) or to
            // someone on their side: they stay unless picked.
            if (s.id in mine || s.id in ours) tiedTo += b
            else reach(listOf(s.id), rest - ours).forEach { if (it !in wed) wed += it }
        }
        val tied = (tiedTo + tiedTo.flatMap { down(it) }).filter { it in inBlood }.toSet()
        val all = (blood + wed).distinct()
        // Their own husband or wife and their children's line can go too, if picked: never you, or those you come from.
        val me = index.people.firstOrNull { it.me }
        val mineUp = mutableSetOf<String>()
        if (me != null) { val up2 = ArrayDeque(listOf(me)); while (up2.isNotEmpty()) { val a = up2.removeFirst(); if (mineUp.add(a.id)) up2 += index.parents(a) } }
        val own = if (x.id in mineUp) emptyList() else {
            val line = down(x.id)
            (index.spousesOf(x.id).map { it.id } + line + line.flatMap { k -> index.spousesOf(k).map { it.id } })
                .distinct().filter { it != x.id && it !in mineUp && it !in inBlood && index.byId[it]?.kin == true }
        }
        // Someone of your own blood who isn't one you come from (an aunt, a cousin): where they come from is your
        // family, which stays here. Only their own husband or wife and children can go.
        val kinOfMine = x.id !in mineUp && up.any { it in mineUp }
        if (kinOfMine) return Side(emptyList(), emptyList(), own)
        // You never move out of your own tree.
        val keep = all.filter { it != me?.id }
        return Side(keep.filter { it !in tied }, keep.filter { it in tied }, own)
    }

    /**
     * [ids] moved into [id]'s own family's tree, started now if it isn't yet: their ties among themselves kept. Whoever
     * stays but has parents among them (like [id]) stands in that tree too, as the same person, so they stay their
     * parents' child there. Gives the tree as it is after, and [id]'s id in that tree.
     */
    fun moveSide(people: List<FamilyPerson>, id: String, ids: Set<String>, newId: () -> String, now: Long): Pair<List<FamilyPerson>, String> {
        val first = people.firstOrNull { it.id == id }?.let { p -> people.firstOrNull { it.id == p.sameAs } ?: p } ?: throw Refused("They aren't in the tree any more.")
        val (start, copyId) = people.firstOrNull { it.sameAs == first.id }?.let { people to it.id } ?: startTree(people, first.id, newId, now)
        val target = start.first { it.id == copyId }.tree
        val allowed = sideOf(start, first.id).let { (it.goes + it.tied + it.own).toSet() }
        val moving = ids.filter { it in allowed }.toSet()
        if (moving.isEmpty()) return start to copyId
        // Their children and husband or wife going with them are theirs there: tied to the one standing for them.
        var list = start.map { p ->
            if (p.id !in moving) p
            else p.copy(
                parents = p.parents.map { if (it == first.id) copyId else it },
                spouses = p.spouses.map { if (it == first.id) copyId else it },
                marriages = p.marriages.map { if (it.with == first.id) it.copy(with = copyId) else it },
                livesWith = if (p.livesWith == first.id) copyId else p.livesWith,
            )
        }
        // Married to them, stored on their side: the one standing for them there is married to whoever goes.
        val wedGoing = first.spouses.filter { it in moving }
        val firstSaid = first.marriages.filter { it.with in moving }
        if (wedGoing.isNotEmpty() || firstSaid.isNotEmpty()) list = list.map {
            if (it.id == copyId) it.copy(spouses = (it.spouses + wedGoing).distinct(), marriages = it.marriages + firstSaid.filter { m -> it.marriages.none { o -> o.with == m.with } }) else it
        }
        // Going, but married to someone who stays (picked though tied): they stand here too, as the same person, so the
        // marriage and the children they had stay where they are. A tie never reaches across trees, so it would go.
        val wedIndex = Family.Index(list)
        for (m in moving) {
            val p = list.first { it.id == m }
            if (!p.kin) continue
            val wedHere = wedIndex.spousesOf(m).filter { it.id !in moving && it.id != first.id && it.tree == first.tree && it.kin }.map { it.id }.toSet()
            if (wedHere.isEmpty()) continue
            if (p.sameAs.isNotEmpty() || list.any { it.sameAs == m })
                throw Refused("${p.shown} already stands in another tree, so their marriage here would be lost. Leave them unticked.")
            val here = details(p, FamilyPerson(id = newId(), createdAt = now, updatedAt = now)).copy(
                tree = first.tree, sameAs = m, photos = emptyList(),
                spouses = p.spouses.filter { it in wedHere }, marriages = p.marriages.filter { it.with in wedHere },
            )
            list = list.map { q ->
                when {
                    q.id == m -> q.copy(spouses = q.spouses.filter { it !in wedHere }, marriages = q.marriages.filter { it.with !in wedHere })
                    q.id in moving -> q
                    else -> q.copy(
                        spouses = q.spouses.map { if (it == m) here.id else it },
                        marriages = q.marriages.map { if (it.with == m) it.copy(with = here.id) else it },
                        // Their children with the one staying keep them both; a child whose other parent goes too goes with the pair.
                        parents = if (q.parents.none { it != m && it in moving }) q.parents.map { if (it == m) here.id else it } else q.parents,
                        livesWith = if (q.livesWith == m && q.parents.none { it != m && it in moving }) here.id else q.livesWith,
                    )
                }
            } + here
        }
        // Those staying behind whose parents go: they stand in the new tree too, where they're their parents' child.
        val staying = list.filter { it.id !in moving && it.tree == first.tree && it.parents.any { p -> p in moving } }
        val copies = mutableMapOf<String, FamilyPerson>()
        for (r in staying) {
            val there = list.firstOrNull { it.sameAs == r.id && it.tree == target }
                ?: details(r, FamilyPerson(id = newId(), createdAt = now)).copy(tree = target, sameAs = r.id, photos = emptyList())
            copies[r.id] = there.copy(parents = r.parents.filter { it in moving }, birthOrder = r.birthOrder, oneParent = r.oneParent, updatedAt = now)
        }
        list = list.map { p ->
            when {
                p.id in moving || (!p.kin && p.tieOf in moving) -> p.copy(tree = target, updatedAt = now)
                p.id in copies -> {
                    val left = p.parents.filter { it !in moving }
                    p.copy(parents = left, birthOrder = if (left.isEmpty()) 0 else p.birthOrder, oneParent = p.oneParent && left.size == 1, updatedAt = now)
                }
                else -> copies.values.firstOrNull { it.id == p.id } ?: p
            }
        }
        list = list + copies.values.filter { c -> list.none { it.id == c.id } }
        return tidy(list, null, newId, now) to copyId
    }

    /** The ones that stand for [id] elsewhere take all that's said about them, photos too, and stand on their own. */
    private fun promote(people: List<FamilyPerson>, id: String, now: Long): List<FamilyPerson> {
        val o = people.firstOrNull { it.id == id } ?: return people
        return people.map { if (it.sameAs == id) details(o, it).copy(sameAs = "", updatedAt = now) else it }
    }

    /**
     * [id] hidden from the map as [how] ([Family.HIDE_ONE], [Family.HIDE_LINE]), or shown again with "". Kept on the one
     * they first are, so it holds in every tree they stand in. You, and a line you're in, can't be hidden.
     */
    fun hide(people: List<FamilyPerson>, id: String, how: String, now: Long): List<FamilyPerson> {
        val byId = people.associateBy { it.id }
        val copies = people.filter { it.sameAs.isNotEmpty() }.groupBy { it.sameAs }
        val both = Family.bothOf(byId, copies, id)
        if (both.isEmpty()) throw Refused("They aren't in the tree any more.")
        if (how.isNotEmpty()) {
            if (both.any { byId[it]?.me == true }) throw Refused("You stay on the map: hide someone else.")
            if (how == Family.HIDE_LINE) {
                val me = people.firstOrNull { it.me }
                val kids = HashMap<String, MutableList<String>>()
                for (c in people) for (q in c.parents) kids.getOrPut(q) { mutableListOf() } += c.id
                val line = mutableSetOf<String>()
                val q = ArrayDeque(both)
                while (q.isNotEmpty()) for (x in Family.bothOf(byId, copies, q.removeFirst())) if (line.add(x)) kids[x].orEmpty().forEach { q += it }
                if (me != null && me.id in line) throw Refused("You're in their line: hide someone below you instead.")
            }
        }
        return people.map { p ->
            val want = if (p.id == both.first()) how else if (p.id in both) "" else p.hide
            if (want == p.hide) p else p.copy(hide = want, updatedAt = now)
        }
    }

    /** Each of [ids] shown again, in every tree they stand in. */
    fun unhide(people: List<FamilyPerson>, ids: Collection<String>, now: Long): List<FamilyPerson> {
        val byId = people.associateBy { it.id }
        val copies = people.filter { it.sameAs.isNotEmpty() }.groupBy { it.sameAs }
        val all = ids.flatMap { Family.bothOf(byId, copies, it) }.toSet()
        return people.map { if (it.id in all && it.hide.isNotEmpty()) it.copy(hide = "", updatedAt = now) else it }
    }

    /**
     * [id] no longer the same person as in another tree: each of the two keeps their own place, and the one in the second
     * tree keeps all that's said about them, photos too, from now on apart. The second tree stays, with its people.
     */
    fun unlink(people: List<FamilyPerson>, id: String, newId: () -> String, now: Long): List<FamilyPerson> {
        val p = people.firstOrNull { it.id == id } ?: throw Refused("They aren't in the tree any more.")
        val copy = if (p.sameAs.isNotEmpty()) p else people.firstOrNull { it.sameAs == id } ?: throw Refused("${p.shown} stands in only one tree.")
        val o = people.firstOrNull { it.id == copy.sameAs } ?: return people
        return tidy(people.map { if (it.id == copy.id) details(o, it).copy(sameAs = "", updatedAt = now) else it }, null, newId, now)
    }

    /**
     * [a] and [b], in two trees, said to be the same person: the one in the later tree stands for the one in the earlier,
     * which keeps what's said about them (its own first, the other's where it has nothing), photos from both.
     */
    fun link(people: List<FamilyPerson>, a: String, b: String, newId: () -> String, now: Long): List<FamilyPerson> {
        val x = people.firstOrNull { it.id == a } ?: throw Refused("They aren't in the tree any more.")
        val y = people.firstOrNull { it.id == b } ?: throw Refused("They aren't in the tree any more.")
        if (x.tree == y.tree) throw Refused("${x.shown} and ${y.shown} are in the same tree.")
        listOf(x, y).firstOrNull { p -> p.sameAs.isNotEmpty() || people.any { it.sameAs == p.id } }?.let { throw Refused("${it.shown} already stands in another tree.") }
        val order = Family.trees(people)
        val (first, copy) = if (order.indexOf(x.tree) <= order.indexOf(y.tree)) x to y else y to x
        val merged = first.copy(
            known = first.known || copy.known, name = first.name.ifBlank { copy.name }, gender = first.gender.ifEmpty { copy.gender },
            born = if (first.born.known) first.born else copy.born, bornAbout = first.bornAbout || (!first.born.known && copy.bornAbout),
            died = first.died || copy.died, diedOn = if (first.diedOn.known) first.diedOn else copy.diedOn,
            contactId = first.contactId.ifBlank { copy.contactId }, photos = (first.photos + copy.photos).distinctBy { it.image.data },
            relationEn = first.relationEn.ifBlank { copy.relationEn }, relationTa = first.relationTa.ifBlank { copy.relationTa },
            notes = listOf(first.notes, copy.notes).filter { it.isNotBlank() }.distinct().joinToString("\n\n"),
            me = first.me || copy.me, updatedAt = now,
        )
        return tidy(people.map {
            when (it.id) {
                first.id -> merged
                copy.id -> details(merged, it).copy(sameAs = first.id, photos = emptyList(), me = false, updatedAt = now)
                else -> it
            }
        }, first.id, newId, now)
    }

    /** Who stands in both [tree] and [into]: the id each has in [tree] to the id they have in [into]. */
    fun inBoth(people: List<FamilyPerson>, tree: String, into: String): Map<String, String> {
        val byId = people.associateBy { it.id }
        val pairs = linkedMapOf<String, String>()
        for (c in people) {
            val o = c.sameAs.takeIf { it.isNotEmpty() }?.let { byId[it] } ?: continue
            if (c.tree == tree && o.tree == into) pairs[c.id] = o.id
            else if (c.tree == into && o.tree == tree) pairs[o.id] = c.id
        }
        return pairs
    }

    /**
     * [tree] merged into [into]: everyone in it stands in [into] from now on, and the two are one tree. Whoever stood
     * in both is one person again, with their parents, marriages and children from both and all that's said about them.
     * Your own tree is only ever merged into. With nobody in both, the two families stand side by side in one tree.
     */
    fun mergeTree(people: List<FamilyPerson>, tree: String, into: String, newId: () -> String, now: Long): List<FamilyPerson> {
        if (tree == into) throw Refused("That's one and the same tree.")
        if (tree.isEmpty()) throw Refused("Your own tree stays: merge the other tree into it.")
        if (people.none { it.tree == tree } || people.none { it.tree == into }) throw Refused("That tree isn't there any more.")
        val byId = people.associateBy { it.id }
        val pairs = inBoth(people, tree, into).toMutableMap()
        // Someone in both with more parents than two between the trees: a "?" in one tree gives its place to a parent
        // known in the other, and goes. (A "?" can't be linked to anyone, so there'd be no other way to merge.)
        for ((gone, stays) in pairs.toMap()) {
            val here = byId.getValue(stays).parents
            val there = byId.getValue(gone).parents.map { pairs[it] ?: it }
            var over = (here + there).distinct().size - 2
            for (blank in (here + there).distinct()) {
                if (over <= 0) break
                if (byId[blank]?.let(::bare) != true || blank in pairs || blank in pairs.values) continue
                val takes = (if (blank in here) there else here).firstOrNull { byId[it]?.let(::bare) == false && it !in pairs && it !in pairs.values } ?: continue
                pairs[blank] = takes
                over--
            }
        }
        val kept = pairs.entries.associate { (gone, stays) -> stays to gone }
        fun to(id: String): String = pairs[id] ?: id
        val list = people.filter { it.id !in pairs }.map { p ->
            // Ties to someone who stood in both now point at the one who stays.
            var q = p.copy(
                tree = if (p.tree == tree) into else p.tree,
                parents = p.parents.map(::to).distinct().filter { it != p.id },
                spouses = p.spouses.map(::to).distinct().filter { it != p.id },
                marriages = p.marriages.map { if (it.with in pairs) it.copy(with = to(it.with)) else it }.distinctBy { it.with },
                livesWith = to(p.livesWith), tieOf = to(p.tieOf), sameAs = to(p.sameAs),
            )
            val o = kept[p.id]?.let { byId[it] }
            if (o != null) {
                // What's said about them lives on the first of the two: when that's the one going, it comes along.
                if (p.sameAs == o.id) q = details(o, q)
                val had = q.parents.isNotEmpty()
                // Two fathers and two mothers can't both be kept, and which pair is right isn't for the merge to say.
                // Nor a father from each tree, or a mother from each: most likely one person put in twice.
                val theirs = o.parents.map(::to).filter { it != p.id }
                val all = (q.parents + theirs).distinct().filter { it != p.id }
                val twice = q.parents.filter { it !in theirs }.mapNotNull { byId[it]?.gender?.takeIf { g -> g == "m" || g == "f" } }
                    .intersect(theirs.filter { it !in q.parents }.mapNotNull { byId[it]?.gender }.toSet())
                if (all.size > 2 || twice.isNotEmpty())
                    throw Refused("${q.shown} has parents in both trees who aren't said to be the same people. Link them as the same first, then merge.")
                q = q.copy(
                    sameAs = "", me = q.me || o.me,
                    photos = (q.photos + o.photos).distinctBy { it.image.data },
                    parents = (q.parents + o.parents.map(::to)).distinct().filter { it != p.id }.take(2),
                    spouses = (q.spouses + o.spouses.map(::to)).distinct().filter { it != p.id },
                    marriages = (q.marriages + o.marriages.map { it.copy(with = to(it.with)) }).distinctBy { it.with },
                    // Their place among brothers and sisters comes from the tree their parents stood in.
                    birthOrder = if (had || o.parents.isEmpty()) q.birthOrder else o.birthOrder,
                    oneParent = if (had || o.parents.isEmpty()) q.oneParent else o.oneParent,
                    wedOrder = if (q.wedOrder > 0) q.wedOrder else o.wedOrder,
                    livesWith = q.livesWith.ifEmpty { to(o.livesWith) }, livesSince = if (q.livesWith.isNotEmpty()) q.livesSince else o.livesSince,
                    tags = (q.tags + o.tags).distinct(), skip = (q.skip + o.skip).distinct(),
                    createdAt = listOf(q.createdAt, o.createdAt).filter { it > 0 }.minOrNull() ?: q.createdAt,
                )
            }
            if (q == p) p else q.copy(updatedAt = now)
        }
        return tidy(list, null, newId, now)
    }

    /**
     * Everyone in [tree] taken out at once. Whoever stands for one of them elsewhere keeps all that's said about them.
     * Your own tree can't go this way.
     */
    fun removeTree(people: List<FamilyPerson>, tree: String, newId: () -> String, now: Long): List<FamilyPerson> {
        if (tree.isEmpty()) throw Refused("Your own tree can't be taken out all at once.")
        val going = people.filter { it.tree == tree }.map { it.id }.toSet()
        var list = people
        for (id in going) if (list.any { it.sameAs == id && it.tree != tree }) list = promote(list, id, now)
        return tidy(list.filter { it.id !in going }, null, newId, now)
    }

    /**
     * Children whose other parent isn't known, when the parent they have has one husband or wife: that one is
     * their other parent, unless the child is said to be the parent's alone. A "?" that only stood in for the
     * other parent gives them its place and goes.
     */
    private fun otherParents(people: List<FamilyPerson>, now: Long): List<FamilyPerson> {
        val byId = people.associateBy { it.id }
        val wed = mutableMapOf<String, MutableSet<String>>()
        for (p in people) for (s in p.spouses) if (s in byId && s != p.id) {
            wed.getOrPut(p.id) { linkedSetOf() } += s
            wed.getOrPut(s) { linkedSetOf() } += p.id
        }
        val kidsOf = mutableMapOf<String, MutableList<FamilyPerson>>()
        for (c in people) for (parent in c.parents) kidsOf.getOrPut(parent) { mutableListOf() } += c
        /** A "?" with nothing said about it and no parents of its own: nobody in particular. */
        fun standIn(q: FamilyPerson) = bare(q) && q.parents.isEmpty()
        val parents = mutableMapOf<String, List<String>>()
        for (p in people) {
            val one = wed[p.id].orEmpty().mapNotNull { byId[it] }.filter { !standIn(it) }.singleOrNull() ?: continue
            for (c in kidsOf[p.id].orEmpty()) {
                if (c.oneParent || c.id in parents || c.id == one.id || one.id in c.parents || one.id in c.spouses || c.id in one.spouses) continue
                val other = c.parents.firstOrNull { it != p.id }
                if (other == null || byId[other]?.let(::standIn) == true) parents[c.id] = listOf(p.id, one.id)
            }
        }
        if (parents.isEmpty()) return people
        val moved = people.map { c -> parents[c.id]?.let { c.copy(parents = it, updatedAt = now) } ?: c }
        // A stand-in all of whose children now have someone known in its place has nothing left to hold.
        val still = moved.flatMap { it.parents }.toSet()
        val gone = people.filter { standIn(it) && it.id in kidsOf && it.id !in still }.map { it.id }.toSet()
        return moved.filter { it.id !in gone }.map { p -> if (p.spouses.any { it in gone }) p.copy(spouses = p.spouses - gone) else p }
    }

    /** Drops a parent link wherever following parents upward would come back to the same person. */
    private fun breakCircles(people: List<FamilyPerson>): List<FamilyPerson> {
        val byId = people.associateBy { it.id }.toMutableMap()
        fun reaches(from: String, target: String): Boolean {
            val seen = mutableSetOf<String>()
            val stack = ArrayDeque(listOf(from))
            while (stack.isNotEmpty()) {
                val at = stack.removeLast()
                if (at == target) return true
                if (!seen.add(at)) continue
                byId[at]?.parents?.forEach { stack += it }
            }
            return false
        }
        for (p in people) {
            val ok = byId.getValue(p.id).parents.filter { parent -> !reaches(parent, p.id) }
            if (ok.size != p.parents.size) byId[p.id] = byId.getValue(p.id).copy(parents = ok)
        }
        return people.map { byId.getValue(it.id) }
    }

    /** How a new person joins: on their own, or as [base]'s parent, spouse, child, or brother or sister. */
    enum class How { ALONE, PARENT, SPOUSE, CHILD, SIBLING }

    /**
     * [person] (with their new id) added to the tree.
     * [otherParent] is the child's second parent, one of [base]'s spouses; [alone] says they have none, so [base]'s
     * husband or wife isn't taken as theirs. [order] is their birth-order place (0 for
     * not known), [inAll] how many children there are in all (0 for not said), [wed] which marriage of [base]'s
     * this is (0 for the latest).
     */
    fun add(
        people: List<FamilyPerson>, person: FamilyPerson, how: How, base: String? = null, otherParent: String? = null,
        order: Int = 0, inAll: Int = 0, wed: Int = 0, newId: () -> String, now: Long, alone: Boolean = false,
    ): List<FamilyPerson> {
        require(person.id.isNotBlank()) { "A new person needs an id" }
        if (people.any { it.id == person.id }) throw Refused("They're already in the tree.")
        val b = base?.let { id -> people.firstOrNull { it.id == id } }
        if (how != How.ALONE && b == null) throw Refused("The person this was added to isn't in the tree any more.")
        var list = people
        // Someone added to a person joins the tree that person stands in.
        var p = person.copy(createdAt = if (person.createdAt > 0) person.createdAt else now, updatedAt = now, birthOrder = 0, parents = emptyList(), tree = b?.tree ?: person.tree, sameAs = "")
        if (how == How.ALONE && bare(p) && people.isNotEmpty()) throw Refused("Say something about them first: a name, or whose relative they are.")
        var place = order.coerceIn(0, MOST)
        when (how) {
            How.ALONE -> {}
            How.PARENT -> {
                b!!
                if (b.parents.size >= 2) throw Refused("${b.shown} already has two parents.")
                // Brothers and sisters share their parents: the new parent is everyone's.
                val key = groupKey(b)
                val together = if (b.parents.isEmpty()) setOf(b.id) else people.filter { groupKey(it) == key }.map { it.id }.toSet()
                list = list.map { if (it.id in together) it.copy(parents = (it.parents + p.id).distinct().take(2), updatedAt = now) else it }
                p = p.copy(spouses = (p.spouses + b.parents).distinct())
            }
            How.SPOUSE -> p = p.copy(spouses = (p.spouses + b!!.id).distinct())
            How.CHILD -> {
                val other = otherParent?.takeIf { o -> people.any { it.id == o } && o != b!!.id }
                p = p.copy(parents = listOfNotNull(b!!.id, other), oneParent = other == null && alone)
            }
            How.SIBLING -> {
                var parents = b!!.parents
                if (parents.isEmpty()) {
                    // No parents yet: a "?" joins them, so they count as brother and sister.
                    val holder = FamilyPerson(id = newId(), known = false, tree = b.tree, createdAt = now, updatedAt = now)
                    parents = listOf(holder.id)
                    list = list.map { if (it.id == b.id) it.copy(parents = parents, updatedAt = now) else it } + holder
                }
                p = p.copy(parents = parents, oneParent = b.oneParent && parents == b.parents)
            }
        }
        list = list + p
        if (p.parents.isNotEmpty()) {
            // A "?" is only there to hold a place: one added without a place takes the next.
            if (place == 0 && bare(p)) place = (others(list, p).maxOfOrNull { it.birthOrder } ?: 0).coerceAtLeast(others(list, p).size) + 1
            list = moveTo(list, p.id, 0, place.coerceAtMost(MOST), now)
        }
        if (how == How.SPOUSE && wed > 0) list = wedAt(list, p.id, b!!.id, wed)
        if (p.me) list = list.map { if (it.me && it.id != p.id) it.copy(me = false, updatedAt = now) else it }
        if (inAll > 0 && p.parents.isNotEmpty()) list = fillTo(list, p.parents, inAll.coerceAtMost(MOST), newId, now)
        return tidy(list, p.id, newId, now)
    }

    /**
     * [person] as changed on their page, at birth-order place [order] (null to leave it) and marriage [wed] of
     * [partner]. [parents] is whose child they are, when that was changed: one of the parents they have, alone or
     * with one of that parent's husbands or wives.
     */
    fun change(
        people: List<FamilyPerson>, person: FamilyPerson, order: Int? = null, partner: String? = null, wed: Int = 0,
        newId: () -> String, now: Long, parents: List<String>? = null,
    ): List<FamilyPerson> {
        val old = people.firstOrNull { it.id == person.id } ?: throw Refused("They aren't in the tree any more.")
        // Who they're tied to isn't changed from their page, only what's said about them, and whose child they are.
        val ids = people.map { it.id }.toSet()
        val childOf = parents?.filter { it in ids && it != old.id }?.distinct()?.take(2)?.takeIf { it.isNotEmpty() && it.toSet() != old.parents.toSet() }
        var list = people
        if (childOf != null) {
            // They leave their old line: the ones after them move up a place.
            val key = old.parents.sorted()
            if (old.birthOrder > 0) list = list.map { q ->
                if (q.id != old.id && q.parents.sorted() == key && q.birthOrder > old.birthOrder) q.copy(birthOrder = q.birthOrder - 1, updatedAt = now) else q
            }
        }
        val p = person.copy(
            parents = childOf ?: old.parents, oneParent = if (childOf != null) childOf.size == 1 else old.oneParent,
            spouses = old.spouses, createdAt = old.createdAt, updatedAt = now,
            birthOrder = if (childOf != null) 0 else old.birthOrder, wedOrder = old.wedOrder,
            tree = old.tree, sameAs = old.sameAs, me = person.me && old.sameAs.isEmpty(),
        )
        list = list.map { if (it.id == p.id) p else it }
        // Changed where they stand in a second tree: what's said about them goes to their first one.
        val first = list.firstOrNull { it.id == old.sameAs && it.tree != old.tree }
        if (first != null) list = list.map { if (it.id == first.id) details(p, first).copy(updatedAt = now) else it }
        if (p.me) list = list.map { if (it.me && it.id != p.id) it.copy(me = false, updatedAt = now) else it }
        if (childOf != null) {
            // Into the new line as someone new there: at the place asked for, or after the others.
            var place = (order ?: 0).coerceIn(0, MOST)
            if (place == 0 && freeIn(list)(p)) place = (others(list, p).maxOfOrNull { it.birthOrder } ?: 0).coerceAtLeast(others(list, p).size) + 1
            list = moveTo(list, p.id, 0, place, now)
        } else if (p.parents.isNotEmpty()) {
            var place = (order ?: old.birthOrder).coerceIn(0, MOST)
            // Without a place of their own they were counted in an open one.
            val from = if (old.birthOrder > 0) old.birthOrder else seat(list, p)
            if (place == 0 && freeIn(list)(p)) place = if (from > 0) from else (others(list, p).maxOfOrNull { it.birthOrder } ?: 0).coerceAtLeast(others(list, p).size) + 1
            if (place != old.birthOrder) list = moveTo(list, p.id, from, place, now)
        } else if (p.birthOrder != 0) list = list.map { if (it.id == p.id) it.copy(birthOrder = 0) else it }
        if (partner != null && wed > 0 && Family.Index(list).spousesOf(p.id).any { it.id == partner }) list = wedAt(list, p.id, partner, wed)
        return tidy(list, p.id, newId, now)
    }

    /** What taking [id] out would do, said before it's done. */
    sealed class Removal {
        /** They go; [closes] when brothers and sisters after them move up a place. */
        class Goes(val closes: Boolean) : Removal()
        /** They have children, so they become a "?" and the children stay together. */
        object BecomesUnknown : Removal()
        /** A "?" that [children] children are brothers and sisters through. */
        class Holds(val children: Int) : Removal()
    }

    fun removal(people: List<FamilyPerson>, id: String): Removal {
        val p = people.firstOrNull { it.id == id } ?: return Removal.Goes(false)
        val kids = people.filter { id in it.parents }
        if (kids.isNotEmpty()) {
            if (!bare(p)) return Removal.BecomesUnknown
            val alone = kids.filter { it.parents.size == 1 }
            if (alone.size >= 2) return Removal.Holds(alone.size)
        }
        val place = if (p.birthOrder > 0) p.birthOrder else if (freeIn(people)(p)) 0 else seat(people, p)
        return Removal.Goes(place > 0 && others(people, p).any { it.birthOrder > place })
    }

    /** [id] taken out of the tree, as [removal] said it would be. */
    fun remove(people: List<FamilyPerson>, id: String, newId: () -> String, now: Long): List<FamilyPerson> {
        val p0 = people.firstOrNull { it.id == id } ?: return people
        // Where they also stand in another tree, they stay there with all that's said about them, as themselves.
        val people = if (p0.sameAs.isEmpty() && p0.known && people.any { it.sameAs == id }) promote(people, id, now) else people
        val p = people.first { it.id == id }
        return when (val r = removal(people, id)) {
            is Removal.Holds -> throw Refused("${r.children} people are brothers and sisters through this \"?\". Take them out first, or fill this person in.")
            Removal.BecomesUnknown -> tidy(people.map {
                if (it.id == id) FamilyPerson(id = p.id, known = false, parents = p.parents, spouses = p.spouses, birthOrder = p.birthOrder, wedOrder = p.wedOrder, marriages = p.marriages, livesWith = p.livesWith, livesSince = p.livesSince, tree = p.tree, createdAt = p.createdAt, updatedAt = now) else it
            }, null, newId, now)
            is Removal.Goes -> {
                val place = if (p.birthOrder > 0) p.birthOrder else if (freeIn(people)(p)) 0 else seat(people, p)
                val after = if (place > 0) others(people, p).filter { it.birthOrder > place }.map { it.id }.toSet() else emptySet()
                val list = people.filter { it.id != id }.map { q ->
                    var x = q
                    if (id in x.parents || id in x.spouses) x = x.copy(parents = x.parents - id, spouses = x.spouses - id, updatedAt = now)
                    // The ones born after them move up a place.
                    if (q.id in after) x = x.copy(birthOrder = q.birthOrder - 1, updatedAt = now)
                    x
                }
                tidy(list, null, newId, now)
            }
        }
    }

    /**
     * What's said about the marriage of [a] and [b]: married, separated or divorced, and the years. Both of them
     * keep it, so it holds whichever of the two a later change comes through.
     */
    fun setMarriage(people: List<FamilyPerson>, a: String, b: String, state: String, since: Int, until: Int, now: Long): List<FamilyPerson> {
        if (Family.Index(people).spousesOf(a).none { it.id == b }) throw Refused("They aren't married in the tree any more.")
        if (state != Marriage.MARRIED && since > 0 && until > 0 && until < since) throw Refused("It ended in $until, before it began in $since. Check the two years.")
        val end = if (state == Marriage.MARRIED) 0 else until
        val plain = state == Marriage.MARRIED && since == 0
        return people.map { p ->
            val other = when (p.id) { a -> b; b -> a; else -> return@map p }
            val next = p.marriages.filter { it.with != other } + if (plain) emptyList() else listOf(Marriage(other, state, since, end))
            if (next == p.marriages) p else p.copy(marriages = next, updatedAt = now)
        }
    }

    /** The parent [child] lives with now their parents are apart; "" for both. */
    fun setHome(people: List<FamilyPerson>, child: String, parent: String, since: Int, now: Long): List<FamilyPerson> {
        val c = people.firstOrNull { it.id == child } ?: throw Refused("They aren't in the tree any more.")
        if (parent.isNotEmpty() && parent !in c.parents) throw Refused("That isn't one of their parents any more.")
        val year = if (parent.isEmpty()) 0 else since
        return people.map { if (it.id == child && (it.livesWith != parent || it.livesSince != year)) it.copy(livesWith = parent, livesSince = year, updatedAt = now) else it }
    }

    /**
     * [a] and [b], both already in the tree, married. Anyone may marry anyone: a sister's husband, a mother's brother,
     * a father. [wed] is which of [a]'s marriages this is (0 for the latest). With [shareKids] off, the children each
     * has alone stay theirs alone; on, the tree's usual rule holds and an only husband or wife is their other parent.
     */
    fun marry(people: List<FamilyPerson>, a: String, b: String, wed: Int = 0, shareKids: Boolean = true, newId: () -> String, now: Long): List<FamilyPerson> {
        val x = people.firstOrNull { it.id == a } ?: throw Refused("The person this was added to isn't in the tree any more.")
        val y = people.firstOrNull { it.id == b } ?: throw Refused("They aren't in the tree any more.")
        if (a == b) throw Refused("Nobody is married to themselves.")
        if (!x.kin || !y.kin) throw Refused("${(if (x.kin) y else x).shown} stands beside the family, not in it. Add them as family first.")
        if (x.tree != y.tree) throw Refused("${x.shown} and ${y.shown} stand in different trees.")
        val index = Family.Index(people)
        if (index.spousesOf(a).any { it.id == b }) throw Refused("${x.shown} and ${y.shown} are already married in the tree.")
        // Each one's marriages so far keep their order; this one comes after them unless a place is asked for.
        val mine = index.marriages(a).map { it.id }
        val theirs = index.marriages(b).map { it.id }
        val alone = if (shareKids) emptySet() else people.filter { c -> c.parents.size == 1 && (c.parents[0] == a || c.parents[0] == b) }.map { it.id }.toSet()
        var list = people.map { p ->
            when {
                p.id == a -> p.copy(spouses = (p.spouses + b).distinct(), updatedAt = now)
                p.id == b -> p.copy(updatedAt = now)
                p.id in alone -> p.copy(oneParent = true, updatedAt = now)
                else -> p
            }
        }
        /** [who]'s husbands or wives numbered in [order]: each one's place among [who]'s marriages. */
        fun number(order: List<String>) { list = list.map { p -> order.indexOf(p.id).takeIf { it >= 0 }?.let { i -> if (p.wedOrder != i + 1) p.copy(wedOrder = i + 1) else p } ?: p } }
        if (theirs.isNotEmpty()) number(theirs + a)
        if (mine.isNotEmpty()) number(mine.toMutableList().also { it.add((if (wed in 1..mine.size) wed else mine.size + 1) - 1, b) })
        return tidy(list, a, newId, now)
    }

    /** How two people are tied directly, for [disconnect]: married, or parent and child. */
    enum class Link { SPOUSE, PARENT, CHILD }

    /** Everyone [id] is tied to directly, and how: their husbands and wives, their parents, their children. */
    fun links(people: List<FamilyPerson>, id: String): List<Pair<FamilyPerson, Link>> {
        val index = Family.Index(people)
        val p = index.byId[id] ?: return emptyList()
        return index.marriages(id).map { it to Link.SPOUSE } + index.parents(p).map { it to Link.PARENT } + index.childrenOf(id).map { it to Link.CHILD }
    }

    /**
     * The tie between [a] and [b] undone, both of them staying in the tree: no longer husband and wife, or no longer
     * parent and child. For a tie that was never true; a marriage that ended is a divorce, said on the marriage.
     * Their children stay the children of both. A child let go of one parent stays the other's alone.
     */
    fun disconnect(people: List<FamilyPerson>, a: String, b: String, newId: () -> String, now: Long): List<FamilyPerson> {
        val x = people.firstOrNull { it.id == a } ?: throw Refused("They aren't in the tree any more.")
        val y = people.firstOrNull { it.id == b } ?: throw Refused("They aren't in the tree any more.")
        val wed = b in x.spouses || a in y.spouses
        val child = when { b in x.parents -> x; a in y.parents -> y; else -> null }
        if (!wed && child == null) throw Refused("${x.shown} and ${y.shown} aren't tied to each other directly.")
        var list = people
        if (wed) list = list.map { p ->
            val other = when (p.id) { a -> b; b -> a; else -> return@map p }
            p.copy(spouses = p.spouses - other, marriages = p.marriages.filter { it.with != other }, updatedAt = now)
        }
        // Married and parent and child at once: the marriage goes first, the other tie on a second ask.
        if (!wed && child != null) {
            val parent = if (child.id == a) b else a
            val key = child.parents.sorted()
            val left = child.parents - parent
            list = list.map { q ->
                when {
                    q.id == child.id -> q.copy(parents = left, oneParent = left.size == 1, birthOrder = 0, livesWith = "", livesSince = 0, updatedAt = now)
                    // The ones born after them in the line they leave move up a place.
                    child.birthOrder > 0 && q.parents.sorted() == key && q.birthOrder > child.birthOrder -> q.copy(birthOrder = q.birthOrder - 1, updatedAt = now)
                    else -> q
                }
            }
        }
        return tidy(list, null, newId, now)
    }

    /** Makes [id] the [place]th marriage of [partner], the others keeping their order around it. */
    private fun wedAt(people: List<FamilyPerson>, id: String, partner: String, place: Int): List<FamilyPerson> {
        val others = Family.Index(people).marriages(partner).filter { it.id != id }.map { it.id }.toMutableList()
        others.add((place - 1).coerceIn(0, others.size), id)
        val at = others.withIndex().associate { (i, x) -> x to i + 1 }
        return people.map { p -> at[p.id]?.let { n -> if (p.wedOrder != n) p.copy(wedOrder = n) else p } ?: p }
    }

    /** "?" for the places up to [inAll] that nobody holds among [parents]' children. */
    private fun fillTo(people: List<FamilyPerson>, parents: List<String>, inAll: Int, newId: () -> String, now: Long): List<FamilyPerson> {
        val key = parents.sorted()
        val group = people.filter { groupKey(it) == key }
        val taken = group.map { it.birthOrder }.filter { it > 0 }.toSet()
        val unplaced = group.count { it.birthOrder <= 0 }
        val open = (1..inAll.coerceAtMost(40)).filter { it !in taken }
        // From the top down, so the places kept open for the unplaced are the low ones tidy would fill anyway.
        val fill = open.takeLast((open.size - unplaced).coerceAtLeast(0))
        val tree = people.firstOrNull { it.id in parents }?.tree.orEmpty()
        return people + fill.map { FamilyPerson(id = newId(), known = false, parents = parents, birthOrder = it, tree = tree, createdAt = now, updatedAt = now) }
    }

    /** The children of the same parents as [id], in order, as the page shows them: the line-up. */
    fun lineUp(people: List<FamilyPerson>, id: String): List<FamilyPerson> {
        val p = people.firstOrNull { it.id == id } ?: return emptyList()
        if (p.parents.isEmpty()) return listOf(p)
        val key = groupKey(p)
        return Family.inOrder(people.filter { groupKey(it) == key })
    }
}
