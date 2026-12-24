package com.arkhins.akashic.vault

/** What the tree's search page is asked for. Everything left as it starts means everyone. */
data class FamilyFilter(
    /** Words typed: a name, a relation, a number, an age, a year. Every word has to fit. */
    val text: String = "",
    /** "m", "f", "t", or "" for not known; null for any. */
    val gender: String? = null,
    /** True for the living, false for those who passed away. */
    val living: Boolean? = null,
    /** "father", "mother", "spouse", "children" or "line" (your own line up and down). */
    val side: String? = null,
    /** Ages from and to, both counted in; 0 for no end on that side. */
    val ageFrom: Int = 0,
    val ageTo: Int = 0,
    /** Born from this year to that one; 0 for no end on that side. */
    val bornFrom: Int = 0,
    val bornTo: Int = 0,
    /** One of [FamilySearch.WED]. */
    val wed: String? = null,
    /** Tied to a contact, or not. */
    val contact: Boolean? = null,
    /** With a photo, or without. */
    val photo: Boolean? = null,
    /** Only the "?" nobody has named yet. */
    val unknown: Boolean = false,
    /** A birthday in this month (1 to 12); 0 for any. */
    val birthMonth: Int = 0,
) {
    val any: Boolean get() = this != FamilyFilter()
    /** How many of the choices under the search box are set. */
    val set: Int get() = listOf(gender != null, living != null, side != null, ageFrom > 0 || ageTo > 0, bornFrom > 0 || bornTo > 0, wed != null, contact != null, photo != null, unknown, birthMonth > 0).count { it }
}

enum class FamilySort(val label: String) { NEAR("Nearest to you"), NAME("Name"), OLDEST("Oldest first"), YOUNGEST("Youngest first"), NEWEST("Last added") }

/** Finds people in the tree: by what's typed and by the choices under it. Nothing here touches the tree. */
object FamilySearch {
    const val MARRIED = "married"
    const val SINGLE = "single"
    const val DIVORCED = "divorced"
    const val SEPARATED = "separated"
    const val WIDOWED = "widowed"
    val WED = listOf(MARRIED, SINGLE, DIVORCED, SEPARATED, WIDOWED)

    private val MONTHS = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")

    /** What the search needs to know beside the people: how each is related, their numbers, and today. */
    class Facts(
        val index: Family.Index,
        val relations: Map<String, Relation?>,
        /** Each person's contact: its name and its numbers, digits only. */
        val contacts: Map<String, Pair<String, List<String>>>,
        /** Year, month, day. */
        val today: IntArray,
    ) {
        val line: Set<String> = Family.myLine(index)
        private val wedOf = HashMap<String, Set<String>>()
        fun wed(p: FamilyPerson): Set<String> = wedOf.getOrPut(p.id) { wedStates(index, p) }
    }

    /** Whether [w] is in [text] at the start of a word. */
    private fun starts(text: String, w: String): Boolean {
        var at = text.indexOf(w, 0, ignoreCase = true)
        while (at >= 0) {
            if (at == 0 || !text[at - 1].isLetterOrDigit()) return true
            at = text.indexOf(w, at + 1, ignoreCase = true)
        }
        return false
    }

    /** Where someone stands on marriage, as the tree has it; someone married twice can be two of these. */
    fun wedStates(index: Family.Index, p: FamilyPerson): Set<String> {
        val all = index.spousesOf(p.id)
        if (all.isEmpty()) return setOf(SINGLE)
        return all.map { s ->
            val m = index.marriage(p.id, s.id)
            when {
                m.ended -> DIVORCED
                m.state == Marriage.SEPARATED -> SEPARATED
                s.died && !p.died -> WIDOWED
                else -> MARRIED
            }
        }.toSet()
    }

    fun find(filter: FamilyFilter, facts: Facts, sort: FamilySort = FamilySort.NEAR): List<FamilyPerson> {
        val words = filter.text.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        // Someone standing in two trees is one person: listed once, where they first stand.
        val found = facts.index.people.filter { p -> (p.sameAs.isEmpty() || p.sameAs !in facts.index.byId) && choices(p, filter, facts) && words.all { word(p, it, facts) } }
        val name = compareBy<FamilyPerson> { !it.known }.thenBy { it.shown.lowercase() }
        fun born(p: FamilyPerson) = if (p.born.year > 0) p.born.year * 10000 + p.born.month * 100 + p.born.day else null
        return when (sort) {
            FamilySort.NAME -> found.sortedWith(name)
            FamilySort.OLDEST -> found.sortedWith(compareBy<FamilyPerson> { born(it) ?: Int.MAX_VALUE }.then(name))
            FamilySort.YOUNGEST -> found.sortedWith(compareByDescending<FamilyPerson> { born(it) ?: Int.MIN_VALUE }.then(name))
            FamilySort.NEWEST -> found.sortedWith(compareByDescending<FamilyPerson> { it.createdAt }.then(name))
            FamilySort.NEAR -> {
                val q = filter.text.trim()
                // A name that starts with what was typed comes first; then the nearest to you.
                found.sortedWith(compareBy<FamilyPerson> { q.isNotEmpty() && !it.shown.startsWith(q, true) }
                    .thenBy { facts.relations[it.id]?.steps?.length ?: Int.MAX_VALUE }.then(name))
            }
        }
    }

    private fun choices(p: FamilyPerson, f: FamilyFilter, facts: Facts): Boolean {
        if (f.gender != null && p.gender != f.gender) return false
        if (f.living != null && p.died == f.living) return false
        if (f.unknown && p.known) return false
        if (f.contact != null && (p.contactId in facts.contacts) != f.contact) return false
        if (f.photo != null && p.photos.isNotEmpty() != f.photo) return false
        if (f.birthMonth > 0 && p.born.month != f.birthMonth) return false
        if (f.wed != null && f.wed !in facts.wed(p)) return false
        if (f.side != null) {
            val side = facts.relations[p.id]?.side
            val fits = when (f.side) {
                "father" -> side == FamilySide.FATHER
                "mother" -> side == FamilySide.MOTHER
                "spouse" -> side == FamilySide.SPOUSE
                "children" -> side == FamilySide.CHILDREN
                "line" -> p.id in facts.line
                else -> true
            }
            if (!fits) return false
        }
        if (f.ageFrom > 0 || f.ageTo > 0) {
            val age = Family.age(p, facts.today) ?: return false
            if (age < f.ageFrom || (f.ageTo > 0 && age > f.ageTo)) return false
        }
        if (f.bornFrom > 0 || f.bornTo > 0) {
            if (p.born.year <= 0 || p.born.year < f.bornFrom || (f.bornTo > 0 && p.born.year > f.bornTo)) return false
        }
        return true
    }

    /**
     * Whether one typed word fits [p]: part of their name, relation, notes or contact; a number that is their
     * age, a year of theirs or part of their phone number; "40-60", "60+" or "1960s"; a month; or a plain word
     * such as "late", "living", "divorced", "women".
     */
    private fun word(p: FamilyPerson, w: String, facts: Facts): Boolean {
        val rel = facts.relations[p.id]
        val contact = facts.contacts[p.contactId]
        if (listOfNotNull(p.shown, p.notes, contact?.first).any { it.contains(w, true) }) return true
        // Relation words fit from the start of a word, so "aug" isn't "Daughter" and "son" isn't "Grandson".
        if (listOfNotNull(p.relationEn, p.relationTa, rel?.en, rel?.ta, rel?.pathEn, rel?.pathTa).any { starts(it, w) }) return true
        val age = Family.age(p, facts.today)
        val years = listOf(p.born.year, if (p.died) p.diedOn.year else 0) + p.marriages.flatMap { listOf(it.since, it.until) }
        val digits = w.filter { it.isDigit() }
        // "40-60", "1960-1975": ages, or the years they were born in.
        Regex("^(\\d{1,4})\\s*[-–]\\s*(\\d{1,4})$").matchEntire(w)?.let { m ->
            val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toInt()
            return if (a >= 1000) p.born.year in a..b else age != null && age in a..b
        }
        // "60+", ">60", "<18".
        Regex("^(\\d{1,3})\\+$|^>=?(\\d{1,3})$").matchEntire(w)?.let { m -> val n = (m.groupValues[1] + m.groupValues[2]).toInt(); return age != null && age >= n }
        Regex("^<=?(\\d{1,3})$").matchEntire(w)?.let { m -> return age != null && age <= m.groupValues[1].toInt() }
        // "1960s".
        Regex("^(\\d{3})0s$").matchEntire(w)?.let { m -> return p.born.year / 10 == m.groupValues[1].toInt() }
        // "14/08/1968", "14-8": a day as it's written here, the day first.
        Regex("^(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{2,4}))?$").matchEntire(w)?.let { m ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); val y = m.groupValues[3].toIntOrNull()
            fun same(x: FamilyDate) = x.day == d && x.month == mo && (y == null || x.year == y || x.year % 100 == y)
            return same(p.born) || (p.died && same(p.diedOn))
        }
        if (digits.isNotEmpty() && digits.length == w.count { !it.isWhitespace() && it != '+' }) {
            val n = digits.toIntOrNull()
            if (digits.length == 4 && n != null && n in years) return true
            if (digits.length <= 3 && n != null && age == n) return true
            if (digits.length >= 3 && contact?.second.orEmpty().any { it.contains(digits) }) return true
            return false
        }
        // "aug", "august": born in that month.
        if (w.length >= 3) MONTHS.indexOfFirst { it.startsWith(w) }.takeIf { it >= 0 }?.let { if (p.born.month == it + 1) return true }
        val wed = facts.wed(p)
        return when (w) {
            "male", "man", "men", "boy", "boys" -> p.gender == "m"
            "female", "woman", "women", "girl", "girls" -> p.gender == "f"
            "trans" -> p.gender == "t"
            "late", "rip", "died", "dead", "passed", "deceased" -> p.died
            "alive", "living" -> !p.died
            // "ex" is left to the relation words, so it finds your ex and not you.
            "divorced" -> DIVORCED in wed
            "separated" -> SEPARATED in wed
            "widow", "widower", "widowed" -> WIDOWED in wed
            "married" -> MARRIED in wed
            "single", "unmarried" -> SINGLE in wed
            "unknown", "?" -> !p.known
            else -> false
        }
    }
}
