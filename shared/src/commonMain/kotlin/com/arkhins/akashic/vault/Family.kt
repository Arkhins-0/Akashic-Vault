package com.arkhins.akashic.vault

import kotlinx.serialization.Serializable

/** A day, any part of it left 0 when it isn't known: "1968", "Aug 1968" or "14 Aug 1968". */
@Serializable
data class FamilyDate(val year: Int = 0, val month: Int = 0, val day: Int = 0) {
    val known: Boolean get() = year > 0 || (month in 1..12 && day in 1..31)
    /** "14 Aug 1968", "Aug 1968", "1968", "14 Aug"; "" when nothing is known. */
    fun show(): String {
        val m = if (month in 1..12) Contacts.MONTHS[month - 1] else ""
        return listOfNotNull(day.takeIf { it in 1..31 && m.isNotEmpty() }?.toString(), m.ifEmpty { null }, year.takeIf { it > 0 }?.toString())
            .joinToString(" ")
    }
}

/** Where the map's square sits on a photo: its left and top edge and its side, each a share of the photo (0 to 1). */
@Serializable
data class PhotoSquare(val left: Float = 0f, val top: Float = 0f, val side: Float = 1f)

/** One photo of a person, kept whole whatever its shape, with a caption ("Wedding · 1994"). */
@Serializable
data class FamilyPhoto(
    val id: String = "",
    val image: Attachment,
    val caption: String = "",
    /** The part shown on the map, when this is the photo the map uses. */
    val square: PhotoSquare? = null,
)

/**
 * What's known about one marriage, kept by both of the two: [state] is "" while they're married, "sep" once
 * they live apart, "div" once divorced. The years are 0 when not known.
 */
@Serializable
data class Marriage(val with: String, val state: String = "", val since: Int = 0, val until: Int = 0) {
    val ended: Boolean get() = state == DIVORCED
    val apart: Boolean get() = state == DIVORCED || state == SEPARATED
    /** "2008 – 2019", "Since 2021", "Until 2019", or "". */
    val years: String get() = when {
        since > 0 && until > 0 -> "$since – $until"
        since > 0 -> "Since $since"
        until > 0 -> "Until $until"
        else -> ""
    }

    companion object {
        const val MARRIED = ""
        const val SEPARATED = "sep"
        const val DIVORCED = "div"
    }
}

/**
 * Someone in the family tree. Brothers and sisters aren't stored: they're the people who share a parent. A person
 * nobody knows yet ("Velu's 1st son") is kept with [known] off, so the birth order around them stays right.
 */
@Serializable
data class FamilyPerson(
    val id: String = "",
    /** Off for "?": no name or photo, yet gender, age, relation and birth order still count. */
    val known: Boolean = true,
    val name: String = "",
    /** "m", "f", "t" (trans), or "" when it isn't known. */
    val gender: String = "",
    /** The person the tree is centred on: you. One person has it. */
    val me: Boolean = false,
    /** Up to two ids: father and mother, in any order. */
    val parents: List<String> = emptyList(),
    /** Their one parent's husband or wife isn't their other parent: they were had alone, or with someone not in the tree. */
    val oneParent: Boolean = false,
    /** Which tree they stand in: "" for yours, else the id of the one whose own family that tree is. */
    val tree: String = "",
    /**
     * In another tree, the person this one is the same as: your mother in her own family's tree is the same as your
     * mother in yours. What's said about them lives on that one; this one holds only where they stand here.
     */
    val sameAs: String = "",
    val spouses: List<String> = emptyList(),
    /** 1 for the first child of their parents, 2 for the second…; 0 when not known. */
    val birthOrder: Int = 0,
    /** Their place among their husband's or wife's marriages: 1 for the first, 2 for the second; 0 for by when they were added. */
    val wedOrder: Int = 0,
    /** What's said about each marriage in [spouses]; one with nothing said is simply a marriage. */
    val marriages: List<Marriage> = emptyList(),
    /** The parent they live with, when their parents are apart; "" for both, or not said. */
    val livesWith: String = "",
    val livesSince: Int = 0,
    val born: FamilyDate = FamilyDate(),
    /** The birth year was worked out from "about N years old", so ages show with a "~". */
    val bornAbout: Boolean = false,
    val died: Boolean = false,
    val diedOn: FamilyDate = FamilyDate(),
    /** The contact this person is, for call and chat. */
    val contactId: String = "",
    val photos: List<FamilyPhoto> = emptyList(),
    /** The words for how they're related, set by hand; blank means worked out. */
    val relationEn: String = "",
    val relationTa: String = "",
    val notes: String = "",
    /**
     * Someone who isn't family: "friend", "partner" (business), "colleague", "neighbour", "mentor", or a kind of
     * your own. "" for family. They stand beside [tieOf] on the map, never in the tree's rows.
     */
    val tie: String = "",
    /** Whose friend or partner they are; "" for nobody in particular. */
    val tieOf: String = "",
    /** Your own marks, like a contact's labels: "Wedding guests". */
    val tags: List<String> = emptyList(),
    /** The check-up's questions answered "Not known" for them: never asked again. */
    val skip: List<String> = emptyList(),
    /** Kept off the map until shown again: [Family.HIDE_ONE] shows them as a "?", [Family.HIDE_LINE] leaves them and their line out. */
    val hide: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    /** Family, not a friend or partner beside it. */
    val kin: Boolean get() = tie.isEmpty()
    /** The name, or "Unknown" for a "?". */
    val shown: String get() = if (known) name.ifBlank { "No name" } else "Unknown"
    /** The photo the map shows: the one with a square, else the first. */
    val mapPhoto: FamilyPhoto? get() = photos.firstOrNull { it.square != null } ?: photos.firstOrNull()
}

/** How someone is related to you, in English and Tamil: the word, and the path it comes from. */
data class Relation(
    /** "Uncle". */
    val en: String,
    /** "Periyappa". */
    val ta: String,
    /** "Father's elder brother"; the same as [en] for one step. */
    val pathEn: String,
    /** "Appa's anna". */
    val pathTa: String,
    val side: FamilySide,
    /** The steps from you: U up to a parent, D down to a child, S to a spouse, B to a brother or sister. */
    val steps: String,
)

enum class FamilySide { YOU, FATHER, MOTHER, SPOUSE, CHILDREN, OTHER }

object Family {
    /** Each person's father and mother, children, spouses and brothers and sisters, looked up once. */
    class Index(val people: List<FamilyPerson>) {
        val byId: Map<String, FamilyPerson> = people.associateBy { it.id }
        val children: Map<String, List<FamilyPerson>> = buildMap<String, MutableList<FamilyPerson>> {
            for (p in people) for (parent in p.parents.distinct()) getOrPut(parent) { mutableListOf() } += p
        }.mapValues { (_, kids) -> inOrder(kids) }
        val spouses: Map<String, List<String>> = buildMap<String, MutableSet<String>> {
            for (p in people) for (s in p.spouses) if (s != p.id && s in byId.keys) {
                getOrPut(p.id) { linkedSetOf() } += s
                getOrPut(s) { linkedSetOf() } += p.id
            }
        }.mapValues { it.value.toList() }

        fun parents(p: FamilyPerson): List<FamilyPerson> = p.parents.mapNotNull { byId[it] }
        fun childrenOf(id: String): List<FamilyPerson> = children[id].orEmpty()
        fun spousesOf(id: String): List<FamilyPerson> = spouses[id].orEmpty().mapNotNull { byId[it] }
        /** What's said about the marriage of [a] and [b], as [a] would say it; a plain marriage when nothing is. */
        fun marriage(a: String, b: String): Marriage =
            byId[a]?.marriages?.firstOrNull { it.with == b } ?: byId[b]?.marriages?.firstOrNull { it.with == a }?.copy(with = b) ?: Marriage(b)
        /** Divorced: they stay in the tree, but aren't husband and wife any more. */
        fun ended(a: String, b: String): Boolean = marriage(a, b).ended
        /** Husbands and wives now: not the ones divorced. */
        fun wedNow(id: String): List<FamilyPerson> = spousesOf(id).filter { !ended(id, it.id) }
        /**
         * The parents a child hangs under on the map: both, or the one they live with once those two are apart.
         */
        fun home(p: FamilyPerson): List<String> {
            val here = p.parents.filter { it in byId }
            val with = p.livesWith.takeIf { it in here && here.size == 2 && marriage(here[0], here[1]).apart }
            return if (with != null) listOf(with) else here
        }
        /** [id]'s husbands or wives in order of marriage: the order set, else when they were added. */
        fun marriages(id: String): List<FamilyPerson> =
            spousesOf(id).sortedWith(compareBy<FamilyPerson> { if (it.wedOrder > 0) it.wedOrder else Int.MAX_VALUE }.thenBy { it.createdAt })
        /** Brothers and sisters, by birth order: anyone sharing a parent. */
        fun siblings(p: FamilyPerson): List<FamilyPerson> =
            inOrder(p.parents.flatMap { childrenOf(it) }.distinctBy { it.id }.filter { it.id != p.id })
        /** The children of two parents together (or one parent alone), in birth order. */
        fun childrenOf(parents: Collection<String>): List<FamilyPerson> {
            val set = parents.toSet()
            return inOrder(people.filter { it.parents.isNotEmpty() && it.parents.toSet() == set })
        }
    }

    // ---- several trees ----

    /** The trees there are: yours first, then the others in the order they were started. */
    fun trees(people: List<FamilyPerson>): List<String> {
        val byId = people.associateBy { it.id }
        val others = people.map { it.tree }.filter { it.isNotEmpty() }.distinct()
            .sortedBy { t -> byId[t]?.createdAt ?: people.filter { it.tree == t }.minOf { it.createdAt } }
        return (if (people.any { it.tree.isEmpty() }) listOf("") else emptyList()) + others
    }

    /** The one [p] is the same as in another tree, when there is one. */
    fun twinOf(people: Map<String, FamilyPerson>, p: FamilyPerson): FamilyPerson? =
        p.sameAs.takeIf { it.isNotEmpty() && it != p.id }?.let { people[it] }?.takeIf { it.tree != p.tree }
            ?: people.values.firstOrNull { it.sameAs == p.id && it.tree != p.tree }

    /** Everyone as they show: someone standing in another tree shows what's said about them in their first one, photos too. */
    fun withTwins(people: List<FamilyPerson>): List<FamilyPerson> {
        if (people.none { it.sameAs.isNotEmpty() }) return people
        val byId = people.associateBy { it.id }
        return people.map { p ->
            val o = p.sameAs.takeIf { it.isNotEmpty() }?.let { byId[it] } ?: return@map p
            p.copy(
                known = o.known, name = o.name, gender = o.gender, born = o.born, bornAbout = o.bornAbout, died = o.died, diedOn = o.diedOn,
                contactId = o.contactId, photos = o.photos, relationEn = o.relationEn, relationTa = o.relationTa, notes = o.notes,
            )
        }
    }

    const val HIDE_ONE = "one"
    const val HIDE_LINE = "line"

    /** Who's hidden from the map: [blank] show as a "?", [gone] aren't on it. Nothing saved changes. */
    class Hidden(val blank: Set<String>, val gone: Set<String>) {
        val any: Boolean get() = blank.isNotEmpty() || gone.isNotEmpty()
    }

    /** [id] and whoever stands for the same person in another tree: the one they first are, then the others. */
    fun bothOf(people: Map<String, FamilyPerson>, copies: Map<String, List<FamilyPerson>>, id: String): List<String> {
        val p = people[id] ?: return emptyList()
        val first = p.sameAs.takeIf { it.isNotEmpty() && it in people } ?: p.id
        return listOf(first) + copies[first].orEmpty().map { it.id }
    }

    /**
     * Who's hidden, with the trees in [trees] hidden whole. Hidden on either of someone's two trees is hidden in both.
     * A line is the one hidden and everyone come from them; with them go the husbands and wives who married into it
     * and have nothing else holding them on the map. You are never hidden.
     */
    fun hidden(people: List<FamilyPerson>, trees: Set<String> = emptySet()): Hidden {
        if (people.none { it.hide.isNotEmpty() } && trees.isEmpty()) return Hidden(emptySet(), emptySet())
        val byId = people.associateBy { it.id }
        val copies = people.filter { it.sameAs.isNotEmpty() }.groupBy { it.sameAs }
        fun how(p: FamilyPerson): String {
            val all = bothOf(byId, copies, p.id).mapNotNull { byId[it]?.hide }
            return if (HIDE_LINE in all) HIDE_LINE else if (HIDE_ONE in all) HIDE_ONE else ""
        }
        val kids = HashMap<String, MutableList<String>>()
        for (c in people) for (q in c.parents) kids.getOrPut(q) { mutableListOf() } += c.id
        val wed = HashMap<String, MutableSet<String>>()
        for (p in people) for (s in p.spouses) if (s in byId) { wed.getOrPut(p.id) { mutableSetOf() } += s; wed.getOrPut(s) { mutableSetOf() } += p.id }
        val gone = mutableSetOf<String>()
        people.filter { it.tree.isNotEmpty() && it.tree in trees }.forEach { gone += it.id }
        val roots = people.filter { how(it) == HIDE_LINE }.map { it.id }
        val line = mutableSetOf<String>()
        val q = ArrayDeque(roots)
        while (q.isNotEmpty()) for (x in bothOf(byId, copies, q.removeFirst())) if (line.add(x)) kids[x].orEmpty().forEach { q += it }
        gone += line
        val rootSet = roots.flatMap { bothOf(byId, copies, it) }.toSet()
        if (line.isNotEmpty()) repeat(3) {
            for (p in people) {
                if (p.id in gone || p.me) continue
                val ws = wed[p.id].orEmpty()
                val ks = kids[p.id].orEmpty()
                // The parents of the one hidden stay: they're above the line, not in it.
                if (ks.any { it in rootSet }) continue
                val held = ws.any { it !in gone } || ks.any { it !in gone } || p.parents.any { it in byId && it !in gone }
                if (!held && (ws.isNotEmpty() || ks.isNotEmpty())) gone += p.id
            }
        }
        // Friends and partners of someone left off go with them.
        people.filter { !it.kin && it.tieOf.isNotEmpty() && it.tieOf in gone }.forEach { gone += it.id }
        people.filter { it.me }.forEach { gone -= it.id }
        val blank = people.filter { it.id !in gone && how(it) == HIDE_ONE }.map { it.id }.toSet()
        return Hidden(blank, gone)
    }

    /** Everyone as the map shows them: those hidden as a "?" without a name, photos or dates; a hidden line left out. */
    fun visible(people: List<FamilyPerson>, h: Hidden): List<FamilyPerson> {
        if (!h.any) return people
        return people.filter { it.id !in h.gone }.map { p ->
            val q = if (p.id in h.blank) p.copy(
                known = false, name = "", born = FamilyDate(), bornAbout = false, died = false, diedOn = FamilyDate(), contactId = "",
                photos = emptyList(), relationEn = "", relationTa = "", notes = "", tags = emptyList(),
            ) else p
            if (q.parents.none { it in h.gone } && q.spouses.none { it in h.gone }) q
            else q.copy(
                parents = q.parents.filter { it !in h.gone }, spouses = q.spouses.filter { it !in h.gone },
                marriages = q.marriages.filter { it.with !in h.gone }, livesWith = q.livesWith.takeIf { it !in h.gone }.orEmpty(),
                oneParent = q.oneParent && q.parents.none { it in h.gone },
            )
        }
    }

    /**
     * Everyone as one family, for working out relations: someone in two trees counted once, under the id they have
     * in their first tree, with their ties from both. Your mother's parents in her family's tree are your grandparents.
     */
    class Joined(people: List<FamilyPerson>) {
        private val byId = people.associateBy { it.id }
        /** The id someone is counted under. */
        fun canon(id: String): String {
            var at = id
            repeat(8) { at = byId[at]?.sameAs?.takeIf { it.isNotEmpty() && it != at && it in byId } ?: return at }
            return at
        }
        val index: Index = Index(if (people.none { it.sameAs.isNotEmpty() }) people else {
            val all = linkedMapOf<String, FamilyPerson>()
            for (p in people.sortedBy { if (canon(it.id) == it.id) 0 else 1 }) {
                val c = canon(p.id)
                val q = p.copy(
                    id = c, sameAs = "", parents = p.parents.map(::canon).distinct(), spouses = p.spouses.map(::canon).distinct(),
                    marriages = p.marriages.map { it.copy(with = canon(it.with)) }, livesWith = if (p.livesWith.isEmpty()) "" else canon(p.livesWith),
                )
                val was = all[c]
                all[c] = if (was == null) q else was.copy(
                    me = was.me || q.me,
                    parents = (was.parents + q.parents).distinct().filter { it != c }.take(2),
                    spouses = (was.spouses + q.spouses).distinct().filter { it != c },
                    marriages = (was.marriages + q.marriages).distinctBy { it.with },
                    birthOrder = if (was.birthOrder > 0) was.birthOrder else q.birthOrder,
                    oneParent = if (was.parents.isEmpty()) q.oneParent else was.oneParent,
                )
            }
            all.values.toList()
        })
        /** How [id] is related to you, whichever tree they stand in. */
        fun relation(id: String): Relation? = relation(index, canon(id))
        /** Everyone on the way from you to [id], in every tree they stand in. */
        fun way(id: String): Set<String> {
            val on = pathIds(index, canon(id))
            return byId.keys.filter { canon(it) in on }.toSet()
        }
    }

    /**
     * What [b] is to [a] by blood, when they're close: "father", "grandmother", "great-grandfather", "son",
     * "granddaughter", "brother". Null for anyone further, or not of their blood at all.
     */
    fun closeKin(index: Index, a: String, b: String): String? {
        val pa = index.byId[a] ?: return null
        val pb = index.byId[b] ?: return null
        if (a == b) return null
        /** How many steps up from [from] its ancestor [to] is; 0 when it isn't one. */
        fun up(from: FamilyPerson, to: String): Int {
            val seen = mutableSetOf(from.id)
            var level = listOf(from)
            var n = 0
            while (level.isNotEmpty() && n < 12) {
                n++
                level = level.flatMap { parents(index, it) }.filter { seen.add(it.id) }
                if (level.any { it.id == to }) return n
            }
            return 0
        }
        fun word(steps: Int, near: String, far: String) = when (steps) { 1 -> near; 2 -> far; else -> "great-".repeat(steps - 2) + far }
        val above = up(pa, b)
        if (above > 0) return word(above, g(pb, "father", "mother", "parent"), g(pb, "grandfather", "grandmother", "grandparent"))
        val below = up(pb, a)
        if (below > 0) return word(below, g(pb, "son", "daughter", "child"), g(pb, "grandson", "granddaughter", "grandchild"))
        if (pa.parents.any { it in pb.parents }) return g(pb, "brother", "sister", "sibling")
        return null
    }
    private fun parents(index: Index, p: FamilyPerson) = index.parents(p)

    /** "2nd wife", "1st husband": where someone married more than once, which marriage this one is. */
    fun marriageTag(index: Index, p: FamilyPerson): String? {
        for (s in index.spousesOf(p.id)) {
            val all = index.marriages(s.id)
            if (all.size >= 2) return ordinal(all.indexOfFirst { it.id == p.id } + 1) + " " + when (p.gender) { "m" -> "husband"; "f" -> "wife"; else -> "spouse" }
        }
        return null
    }

    private val byBirth = compareBy<FamilyPerson> { if (it.born.year > 0) it.born.year * 10000 + it.born.month * 100 + it.born.day else Int.MAX_VALUE }.thenBy { it.createdAt }

    /**
     * Each child's place in the line: their birth order, and for one whose order isn't known yet a place nobody
     * holds (they're one of those), the earliest born first. 0 when there's no place to give them.
     */
    fun seats(kids: List<FamilyPerson>): Map<String, Int> {
        val taken = kids.map { it.birthOrder }.filter { it > 0 }.toSet()
        val unplaced = kids.filter { it.birthOrder <= 0 }.sortedWith(byBirth).map { it.id }
        if (unplaced.isEmpty() || taken.isEmpty()) return kids.associate { it.id to it.birthOrder.coerceAtLeast(0) }
        val open = (1..taken.max()).filter { it !in taken }.takeLast(unplaced.size)
        return kids.associate { k -> k.id to if (k.birthOrder > 0) k.birthOrder else open.getOrNull(unplaced.indexOf(k.id)) ?: 0 }
    }

    /** Children in birth order: the number when set, an open place when it isn't, else by when they were born. */
    fun inOrder(kids: List<FamilyPerson>): List<FamilyPerson> {
        val seat = seats(kids)
        return kids.sortedWith(compareBy<FamilyPerson> { seat[it.id]?.takeIf { s -> s > 0 } ?: Int.MAX_VALUE }.then(byBirth))
    }

    /** "1st", "2nd", "3rd", "4th", "11th", "21st". */
    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$suffix"
    }

    /** The letter on the map: "M", "F", "T", or "" when not known. */
    fun genderLetter(g: String): String = when (g) { "m" -> "M"; "f" -> "F"; "t" -> "T"; else -> "" }

    /** Their age today ([today] is year, month, day), or at their death; null when the birth year isn't known. */
    fun age(p: FamilyPerson, today: IntArray): Int? {
        if (p.born.year <= 0) return null
        val end = if (p.died) p.diedOn.takeIf { it.year > 0 } ?: return null else FamilyDate(today[0], today[1], today[2])
        var years = end.year - p.born.year
        if (p.born.month in 1..12 && end.month in 1..12) {
            val before = end.month < p.born.month || (end.month == p.born.month && p.born.day in 1..31 && end.day in 1..31 && end.day < p.born.day)
            if (before) years--
        }
        return years.coerceAtLeast(0)
    }

    /** The tag on a photo's corner: "58M", "~68M", "†53M", "†", "M", or "". */
    fun tag(p: FamilyPerson, today: IntArray): String {
        val age = age(p, today)
        val number = when {
            age == null -> ""
            p.bornAbout && !p.died -> "~$age"
            else -> "$age"
        }
        return (if (p.died) "†" else "") + number + genderLetter(p.gender)
    }

    /** "About [age] in [year]" kept as a birth year, so the age goes up by itself each year. */
    fun bornFromAge(age: Int, thisYear: Int): FamilyDate = FamilyDate(year = (thisYear - age).coerceAtLeast(1))

    /** "Velu's 1st son", "Meena's daughter", or "" without a parent. */
    fun childLine(index: Index, p: FamilyPerson): String {
        val parents = index.parents(p)
        if (parents.isEmpty()) return ""
        val kind = when (p.gender) { "m" -> "son"; "f" -> "daughter"; else -> "child" }
        val order = if (p.birthOrder > 0) ordinal(p.birthOrder) + " " else ""
        // Named after a parent who has a name; with only "?" parents it's just "4th son".
        val named = parents.filter { it.known && it.name.isNotBlank() }
        val parent = named.firstOrNull { it.gender == "m" } ?: named.firstOrNull() ?: return "$order$kind".replaceFirstChar { it.uppercase() }
        return "${parent.shown}'s $order$kind"
    }

    /**
     * The birth-order places among [parents]' children, 1 to [upTo], that nobody fills yet: adding the 3rd son
     * leaves 1 and 2 open, and each becomes a "?" so the order stays right.
     */
    fun gaps(index: Index, parents: Collection<String>, upTo: Int, except: String? = null): List<Int> {
        val taken = index.childrenOf(parents).filter { it.id != except }.map { it.birthOrder }.toSet()
        return (1..upTo).filter { it !in taken }
    }

    /** One unknown child per place in [orders], ready to save. */
    fun placeholders(parents: List<String>, orders: List<Int>, newId: () -> String, now: Long): List<FamilyPerson> =
        orders.map { FamilyPerson(id = newId(), known = false, parents = parents, birthOrder = it, createdAt = now, updatedAt = now) }

    /** You, your parents and theirs up the tree, your spouses, children and theirs down it: the line drawn in colour. */
    fun myLine(index: Index): Set<String> {
        val me = index.people.firstOrNull { it.me } ?: return emptySet()
        val out = mutableSetOf(me.id)
        val up = ArrayDeque(listOf(me))
        while (up.isNotEmpty()) for (parent in index.parents(up.removeFirst())) if (out.add(parent.id)) up += parent
        val down = ArrayDeque(listOf(me.id))
        while (down.isNotEmpty()) for (kid in index.childrenOf(down.removeFirst())) if (out.add(kid.id)) down += kid.id
        index.wedNow(me.id).forEach { out += it.id }
        return out
    }

    /** Is [a] older than [b]? Birth order first when they share parents, then the dates; null when nobody knows. */
    fun elder(a: FamilyPerson, b: FamilyPerson): Boolean? {
        if (a.birthOrder > 0 && b.birthOrder > 0 && a.parents.any { it in b.parents } && a.birthOrder != b.birthOrder) return a.birthOrder < b.birthOrder
        if (a.born.year > 0 && b.born.year > 0) {
            if (a.born.year != b.born.year) return a.born.year < b.born.year
            if (a.born.month > 0 && b.born.month > 0 && a.born.month != b.born.month) return a.born.month < b.born.month
            if (a.born.month == b.born.month && a.born.day > 0 && b.born.day > 0 && a.born.day != b.born.day) return a.born.day < b.born.day
        }
        return null
    }

    /** One step on the way to someone. [ex]: a step to a husband or wife who is divorced from the one before. */
    private class Hop(val step: Char, val from: FamilyPerson, val to: FamilyPerson, val ex: Boolean = false)

    /** The shortest way from you to [id]: up to parents, across to brothers, sisters and spouses, down to children. */
    private fun path(index: Index, id: String): List<Hop>? {
        val me = index.people.firstOrNull { it.me } ?: return null
        if (id == me.id) return emptyList()
        val came = mutableMapOf<String, Hop?>(me.id to null)
        val queue = ArrayDeque(listOf(me))
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            val next = index.parents(p).map { Hop('U', p, it) } + index.siblings(p).map { Hop('B', p, it) } +
                // A husband or wife now comes before one divorced, so the nearer word wins where both lead there.
                index.spousesOf(p.id).map { Hop('S', p, it, index.ended(p.id, it.id)) }.sortedBy { it.ex } +
                index.childrenOf(p.id).map { Hop('D', p, it) }
            for (h in next) {
                if (h.to.id in came) continue
                came[h.to.id] = h
                if (h.to.id == id) {
                    val hops = mutableListOf<Hop>()
                    var at: Hop? = h
                    while (at != null) { hops += at; at = came[at.from.id] }
                    return hops.reversed()
                }
                queue += h.to
            }
        }
        return null
    }

    /**
     * Everyone on the way from you to [id], to draw that way in colour. A step to a brother or sister goes up through
     * the parents they share and down again, as the lines on the map do. Empty when there's no you or no way there.
     */
    fun pathIds(index: Index, id: String): Set<String> {
        val hops = path(index, id) ?: return emptySet()
        val me = index.people.firstOrNull { it.me } ?: return emptySet()
        val out = linkedSetOf(me.id)
        for (h in hops) {
            if (h.step == 'B') h.from.parents.filter { it in h.to.parents && it in index.byId }.forEach { out += it }
            out += h.to.id
        }
        return out
    }

    /** How [id] is related to you, worked out from the tree; null when there's no you or no way to them. */
    fun relation(index: Index, id: String): Relation? {
        val hops = path(index, id) ?: return null
        val steps = hops.joinToString("") { it.step.toString() }
        val target = index.byId[id] ?: return null
        val me = index.people.firstOrNull { it.me } ?: return null
        val side = when {
            hops.isEmpty() -> FamilySide.YOU
            steps[0] == 'U' -> when (hops[0].to.gender) { "m" -> FamilySide.FATHER; "f" -> FamilySide.MOTHER; else -> FamilySide.OTHER }
            steps[0] == 'S' -> FamilySide.SPOUSE
            steps[0] == 'D' -> FamilySide.CHILDREN
            else -> FamilySide.OTHER
        }
        val pathEn = hops.mapIndexed { i, h -> wordEn(h).let { if (i == 0) it.replaceFirstChar { c -> c.uppercase() } else it } }.joinToString("'s ")
        val pathTa = hops.mapIndexed { i, h -> wordTa(h).let { if (i == 0) it else it.lowercase() } }.joinToString("'s ")
        // A parent's husband or wife is a step-parent only when the other parent is someone else who is known.
        val step = steps != "US" || index.parents(me).count { !FamilyEdits.bare(it) } >= 2
        val en = (if (step) titleEn(steps, hops, target) else null) ?: spell(steps, hops, pathEn.ifEmpty { "You" }, { s, h -> titleEn(s, h, h.last().to) }, ::wordEn)
        val ta = titleTa(steps, hops, target, me) ?: spell(steps, hops, pathTa.ifEmpty { "Neenga" }, { s, h -> titleTa(s, h, h.last().to, me) }) { wordTa(it).lowercase() }
        val apart = if (steps == "S" && index.marriage(me.id, id).state == Marriage.SEPARATED) " · separated" else ""
        return Relation(if (hops.isEmpty()) "You" else en + apart, if (hops.isEmpty()) "Neenga" else ta, pathEn.ifEmpty { "You" }, pathTa.ifEmpty { "Neenga" }, side, steps)
    }

    /**
     * Someone there's no one word for: the longest start of the way to them that has a word, then the rest
     * step by step. "Grandfather's wife", not "Father's father's wife".
     */
    private fun spell(steps: String, hops: List<Hop>, whole: String, title: (String, List<Hop>) -> String?, word: (Hop) -> String): String {
        for (n in steps.length - 1 downTo 2) {
            val start = title(steps.take(n), hops.take(n)) ?: continue
            return (listOf(start) + hops.drop(n).map(word)).joinToString("'s ")
        }
        return whole
    }

    /** The words shown for [p]: theirs set by hand when there are any, else worked out. */
    fun words(p: FamilyPerson, worked: Relation?, tamil: Boolean): String =
        if (tamil) p.relationTa.ifBlank { worked?.ta.orEmpty() } else p.relationEn.ifBlank { worked?.en.orEmpty() }

    private fun g(p: FamilyPerson, m: String, f: String, n: String) = when (p.gender) { "m" -> m; "f" -> f; else -> n }

    private fun wordEn(h: Hop): String = when (h.step) {
        'U' -> g(h.to, "father", "mother", "parent")
        'D' -> g(h.to, "son", "daughter", "child")
        'S' -> (if (h.ex) "ex-" else "") + g(h.to, "husband", "wife", "spouse")
        else -> when (elder(h.to, h.from)) { true -> "elder "; false -> "younger "; null -> "" } + g(h.to, "brother", "sister", "sibling")
    }

    private fun wordTa(h: Hop): String = when (h.step) {
        'U' -> g(h.to, "Appa", "Amma", "Petror")
        'D' -> g(h.to, "Magan", "Magal", "Pillai")
        'S' -> (if (h.ex) "Munnaal " else "") + g(h.to, "Kanavar", "Manaivi", "Thunai").let { if (h.ex) it.lowercase() else it }
        else -> sibTa(h.to, elder(h.to, h.from))
    }

    private fun sibTa(p: FamilyPerson, elder: Boolean?): String = when (p.gender) {
        "m" -> when (elder) { true -> "Anna"; false -> "Thambi"; null -> "Sagodharan" }
        "f" -> when (elder) { true -> "Akka"; false -> "Thangai"; null -> "Sagodhari" }
        else -> "Udanpirappu"
    }

    private fun greats(n: Int) = "Great-".repeat((n - 2).coerceAtLeast(0))

    private fun titleEn(steps: String, hops: List<Hop>, t: FamilyPerson): String? {
        if (steps.isNotEmpty() && steps.all { it == 'U' }) return when (steps.length) {
            1 -> g(t, "Father", "Mother", "Parent")
            else -> greats(steps.length) + g(t, "Grandfather", "Grandmother", "Grandparent").let { if (steps.length > 2) it.lowercase() else it }
        }
        if (steps.isNotEmpty() && steps.all { it == 'D' }) return when (steps.length) {
            1 -> g(t, "Son", "Daughter", "Child")
            else -> greats(steps.length) + g(t, "Grandson", "Granddaughter", "Grandchild").let { if (steps.length > 2) it.lowercase() else it }
        }
        // Through a marriage that ended: an ex, and the ex's family as it was. Anyone further is spelled out.
        if (hops.any { it.ex }) return when (steps) {
            "S" -> g(t, "Ex-husband", "Ex-wife", "Ex-spouse")
            "SU" -> g(t, "Former father-in-law", "Former mother-in-law", "Former parent-in-law")
            "SB", "BS" -> g(t, "Former brother-in-law", "Former sister-in-law", "Former sibling-in-law")
            "DS" -> g(t, "Former son-in-law", "Former daughter-in-law", "Former child-in-law")
            else -> null
        }
        return when (steps) {
            "S" -> g(t, "Husband", "Wife", "Spouse").let { if (t.died) "Late " + it.lowercase() else it }
            "B" -> g(t, "Brother", "Sister", "Sibling")
            "UB", "UBS" -> g(t, "Uncle", "Aunt", "Parent's sibling")
            "UUB", "UUBS" -> g(t, "Grand-uncle", "Grand-aunt", "Grand-relative")
            "UBD" -> "Cousin"
            "UBDS" -> "Cousin-in-law"
            "UBDD" -> g(t, "Cousin's son", "Cousin's daughter", "Cousin's child")
            "BD", "SBD" -> g(t, "Nephew", "Niece", "Sibling's child")
            "BDD" -> g(t, "Grand-nephew", "Grand-niece", "Sibling's grandchild")
            "BS", "SB" -> g(t, "Brother-in-law", "Sister-in-law", "Sibling-in-law")
            "SBS" -> g(t, "Co-brother", "Co-sister", "Co-sibling-in-law")
            "SU" -> g(t, "Father-in-law", "Mother-in-law", "Parent-in-law")
            "SUU" -> g(t, "Grandfather-in-law", "Grandmother-in-law", "Grandparent-in-law")
            "DS" -> g(t, "Son-in-law", "Daughter-in-law", "Child-in-law")
            "SD" -> g(t, "Stepson", "Stepdaughter", "Stepchild")
            "US" -> g(t, "Stepfather", "Stepmother", "Step-parent")
            "BDS" -> g(t, "Nephew-in-law", "Niece-in-law", "Sibling's child-in-law")
            else -> null
        }
    }

    private fun titleTa(steps: String, hops: List<Hop>, t: FamilyPerson, me: FamilyPerson): String? {
        val sideMale = hops.firstOrNull()?.to?.gender == "m"
        if (hops.any { it.ex }) return when (steps) {
            "S" -> "Munnaal " + g(t, "kanavar", "manaivi", "thunai")
            "SU" -> "Munnaal " + g(t, "maamanaar", "maamiyaar", "maamanaar/maamiyaar")
            "DS" -> "Munnaal " + g(t, "maappillai", "marumagal", "maappillai/marumagal")
            else -> null
        }
        return when (steps) {
            "U" -> g(t, "Appa", "Amma", "Petror")
            "UU" -> g(t, "Thatha", "Paati", "Thatha/Paati")
            "UUU" -> g(t, "Kollu thatha", "Kollu paati", "Kollu thatha/paati")
            "D" -> g(t, "Magan", "Magal", "Pillai")
            "DD" -> g(t, "Peran", "Pethi", "Peran/Pethi")
            "DDD" -> g(t, "Kollu peran", "Kollu pethi", "Kollu peran/pethi")
            "S" -> g(t, "Kanavar", "Manaivi", "Thunai").let { if (t.died) "Kaalamaana " + it.lowercase() else it }
            "B" -> sibTa(t, elder(t, me)).takeIf { t.gender == "m" || t.gender == "f" }
            "UB" -> {
                val parent = hops[0].to
                val older = elder(t, parent)
                when {
                    sideMale && t.gender == "m" -> when (older) { true -> "Periyappa"; false -> "Chithappa"; null -> null }
                    sideMale && t.gender == "f" -> "Athai"
                    !sideMale && parent.gender == "f" && t.gender == "m" -> "Mama"
                    !sideMale && parent.gender == "f" && t.gender == "f" -> when (older) { true -> "Periyamma"; false -> "Chithi"; null -> null }
                    else -> null
                }
            }
            "UBS" -> {
                val parent = hops[0].to
                val sib = hops[1].to
                val older = elder(sib, parent)
                when {
                    sideMale && sib.gender == "m" -> when (older) { true -> "Periyamma"; false -> "Chithi"; null -> null }
                    sideMale && sib.gender == "f" -> "Mama"
                    parent.gender == "f" && sib.gender == "m" -> "Athai"
                    parent.gender == "f" && sib.gender == "f" -> when (older) { true -> "Periyappa"; false -> "Chithappa"; null -> null }
                    else -> null
                }
            }
            "UBD" -> {
                val parent = hops[0].to
                val sib = hops[1].to
                // Father's brother's and mother's sister's children are called brother and sister; the others are cross cousins.
                val parallel = parent.gender.isNotEmpty() && parent.gender == sib.gender
                if (parallel) sibTa(t, elder(t, me)).takeIf { t.gender == "m" || t.gender == "f" }
                else g(t, "Machan", "Machini", "Machan/Machini")
            }
            "UUB" -> g(t, "Thatha", "Paati", "Thatha/Paati")
            "BD", "SBD" -> g(t, "Marumagan", "Marumagal", "Marumagan/Marumagal")
            "BS" -> {
                val sib = hops[0].to
                val older = elder(sib, me)
                when {
                    sib.gender == "m" && older == true -> "Anni"
                    sib.gender == "f" && older == true -> "Mama"
                    sib.gender == "f" && older == false -> "Machan"
                    else -> null
                }
            }
            "SB" -> {
                val spouse = hops[0].to
                when {
                    t.gender == "m" -> "Machan"
                    t.gender == "f" && spouse.gender == "m" -> "Naathanaar"
                    t.gender == "f" -> "Machini"
                    else -> null
                }
            }
            "SU" -> g(t, "Maamanaar", "Maamiyaar", "Maamanaar/Maamiyaar")
            "DS" -> g(t, "Maappillai", "Marumagal", "Maappillai/Marumagal")
            "US" -> g(t, "Chithappa", "Chithi", "Chithappa/Chithi")
            else -> null
        }
    }
}
