package com.arkhins.akashic.vault

/**
 * Every change to the family tree, worked out as the whole tree after it. Nothing here touches the vault:
 * a change takes the people as they are and gives back the people as they should be, already put in order
 * by [tidy], so the page that asks and the tests that check use the very same rules.
 *
 * The rules [tidy] keeps, whatever was done:
 *  - nobody points at someone who isn't in the tree, at themselves, or at their own descendant as a parent;
 *  - one person at most is "you";
 *  - someone's only husband or wife is the other parent of their children, unless another parent is known:
 *    a couple and their children are one family, whichever of them was added first;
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
        list = list.map { p ->
            val parents = p.parents.filter { it in ids && it != p.id }.distinct().take(2)
            val spouses = p.spouses.filter { it in ids && it != p.id && it !in parents }.distinct()
            if (parents == p.parents && spouses == p.spouses) p else p.copy(parents = parents, spouses = spouses)
        }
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
        val lost = list.filter { it.parents.isEmpty() && it.birthOrder > 0 }
        if (lost.size >= 2 && lost.map { it.birthOrder }.toSet().size == lost.size) {
            val parent = FamilyPerson(id = newId(), known = false, createdAt = now, updatedAt = now)
            val together = lost.map { it.id }.toSet()
            list = list.map { if (it.id in together) it.copy(parents = listOf(parent.id)) else it } + parent
        } else if (lost.isNotEmpty()) list = list.map { if (it.parents.isEmpty() && it.birthOrder != 0) it.copy(birthOrder = 0) else it }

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
                    else added += FamilyPerson(id = newId(), known = false, parents = parents, birthOrder = place, createdAt = now, updatedAt = now)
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

    /**
     * Children whose other parent isn't known, when the parent they have has one husband or wife: that one is
     * their other parent. A "?" that only stood in for the other parent gives them its place and goes.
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
                if (c.id in parents || c.id == one.id || one.id in c.parents || one.id in c.spouses || c.id in one.spouses) continue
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
     * [otherParent] is the child's second parent, one of [base]'s spouses. [order] is their birth-order place (0 for
     * not known), [inAll] how many children there are in all (0 for not said), [wed] which marriage of [base]'s
     * this is (0 for the latest).
     */
    fun add(
        people: List<FamilyPerson>, person: FamilyPerson, how: How, base: String? = null, otherParent: String? = null,
        order: Int = 0, inAll: Int = 0, wed: Int = 0, newId: () -> String, now: Long,
    ): List<FamilyPerson> {
        require(person.id.isNotBlank()) { "A new person needs an id" }
        if (people.any { it.id == person.id }) throw Refused("They're already in the tree.")
        val b = base?.let { id -> people.firstOrNull { it.id == id } }
        if (how != How.ALONE && b == null) throw Refused("The person this was added to isn't in the tree any more.")
        var list = people
        var p = person.copy(createdAt = if (person.createdAt > 0) person.createdAt else now, updatedAt = now, birthOrder = 0, parents = emptyList())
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
                p = p.copy(parents = listOfNotNull(b!!.id, other))
            }
            How.SIBLING -> {
                var parents = b!!.parents
                if (parents.isEmpty()) {
                    // No parents yet: a "?" joins them, so they count as brother and sister.
                    val holder = FamilyPerson(id = newId(), known = false, createdAt = now, updatedAt = now)
                    parents = listOf(holder.id)
                    list = list.map { if (it.id == b.id) it.copy(parents = parents, updatedAt = now) else it } + holder
                }
                p = p.copy(parents = parents)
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

    /** [person] as changed on their page, at birth-order place [order] (null to leave it) and marriage [wed] of [partner]. */
    fun change(
        people: List<FamilyPerson>, person: FamilyPerson, order: Int? = null, partner: String? = null, wed: Int = 0,
        newId: () -> String, now: Long,
    ): List<FamilyPerson> {
        val old = people.firstOrNull { it.id == person.id } ?: throw Refused("They aren't in the tree any more.")
        // Who they're tied to isn't changed from their page: only what's said about them.
        val p = person.copy(parents = old.parents, spouses = old.spouses, createdAt = old.createdAt, updatedAt = now, birthOrder = old.birthOrder, wedOrder = old.wedOrder)
        var list = people.map { if (it.id == p.id) p else it }
        if (p.me) list = list.map { if (it.me && it.id != p.id) it.copy(me = false, updatedAt = now) else it }
        if (p.parents.isNotEmpty()) {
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
        val p = people.firstOrNull { it.id == id } ?: return people
        return when (val r = removal(people, id)) {
            is Removal.Holds -> throw Refused("${r.children} people are brothers and sisters through this \"?\". Take them out first, or fill this person in.")
            Removal.BecomesUnknown -> tidy(people.map {
                if (it.id == id) FamilyPerson(id = p.id, known = false, parents = p.parents, spouses = p.spouses, birthOrder = p.birthOrder, wedOrder = p.wedOrder, marriages = p.marriages, livesWith = p.livesWith, livesSince = p.livesSince, createdAt = p.createdAt, updatedAt = now) else it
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
        return people + fill.map { FamilyPerson(id = newId(), known = false, parents = parents, birthOrder = it, createdAt = now, updatedAt = now) }
    }

    /** The children of the same parents as [id], in order, as the page shows them: the line-up. */
    fun lineUp(people: List<FamilyPerson>, id: String): List<FamilyPerson> {
        val p = people.firstOrNull { it.id == id } ?: return emptyList()
        if (p.parents.isEmpty()) return listOf(p)
        val key = groupKey(p)
        return Family.inOrder(people.filter { groupKey(it) == key })
    }
}
