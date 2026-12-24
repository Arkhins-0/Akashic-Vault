package com.arkhins.akashic.vault

/**
 * The tree's check-up: what's missing about whom, one kind of gap at a time. A gap answered "Not known" is kept on the
 * person ([FamilyPerson.skip]) and never asked again; a rule switches a question off for a whole group.
 */
object FamilyCheck {
    enum class Kind(val id: String, val title: String) {
        PHOTO("photo", "No photo"),
        BIRTHDAY("birthday", "Birthday missing"),
        GENDER("gender", "Gender not set"),
        PHONE("phone", "No phone"),
        UNKNOWN("unknown", "\"?\" to fill in"),
        ORDER("order", "Birth order not known"),
        CONTACT_BIRTHDAY("cbirthday", "Birthday differs from the contact"),
        DUPLICATE("dup", "May be the same person"),
        ;
        // "year" was a check of its own once: what was said to it belongs to the birthday now.
        companion object { fun of(id: String) = id.substringBefore(':').let { k -> if (k == "year") BIRTHDAY else entries.firstOrNull { it.id == k } } }
    }

    class Rule(val id: String, val title: String, val kind: Kind)

    val RULES = listOf(
        Rule("photo-old", "No photos asked for people who died before 1950", Kind.PHOTO),
        Rule("phone-dead", "No phone asked for people who have died", Kind.PHONE),
        Rule("birthday-dead", "No birthday asked for people who have died", Kind.BIRTHDAY),
        Rule("phone-ties", "No phone asked for friends and partners", Kind.PHONE),
    )

    /** One gap: the people it's about. For [Kind.DUPLICATE], pairs, the two side by side. */
    class Gap(val kind: Kind, val ids: List<String>, val pairs: List<Pair<String, String>> = emptyList()) {
        val size: Int get() = if (kind == Kind.DUPLICATE) pairs.size else ids.size
    }

    private fun norm(s: String) = s.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    /** Is [kind] a question for [p] at all, before what they've said "Not known" to? */
    private fun asks(p: FamilyPerson, kind: Kind, rules: Set<String>): Boolean = when (kind) {
        Kind.PHOTO -> !("photo-old" in rules && p.died && p.diedOn.year in 1..1949)
        Kind.PHONE -> !("phone-dead" in rules && p.died) && !("phone-ties" in rules && !p.kin)
        Kind.BIRTHDAY -> !("birthday-dead" in rules && p.died)
        else -> true
    }

    /** Everything missing, kind by kind, without what's been said "Not known" to or switched off by a rule. */
    fun gaps(people: List<FamilyPerson>, contacts: List<ContactItem>, rules: Set<String>): List<Gap> {
        val byContact = contacts.associateBy { it.id }
        // Someone standing in a second tree is asked about once, where they first stand.
        val own = people.filter { it.sameAs.isEmpty() }
        val known = own.filter { it.known }
        fun open(p: FamilyPerson, k: Kind) = k.id !in p.skip && asks(p, k, rules)
        val out = mutableListOf<Gap>()
        fun add(k: Kind, list: List<FamilyPerson>) { if (list.isNotEmpty()) out += Gap(k, list.map { it.id }) }
        add(Kind.PHOTO, known.filter { it.photos.isEmpty() && open(it, Kind.PHOTO) })
        // Any part of it: the day, the month or the year. A year once said "Not known" isn't asked again.
        add(Kind.BIRTHDAY, known.filter { p ->
            val part = birthdayGap(p.born) ?: return@filter false
            open(p, Kind.BIRTHDAY) && !(part == YEAR_MISSING && "year" in p.skip)
        })
        add(Kind.GENDER, known.filter { it.gender.isEmpty() && open(it, Kind.GENDER) })
        add(Kind.PHONE, known.filter { p -> open(p, Kind.PHONE) && byContact[p.contactId]?.phones?.isNotEmpty() != true })
        add(Kind.UNKNOWN, own.filter { it.kin && !it.known && open(it, Kind.UNKNOWN) })
        val index = Family.Index(own.filter { it.kin })
        add(Kind.ORDER, own.filter { p ->
            p.kin && p.parents.isNotEmpty() && p.birthOrder <= 0 && open(p, Kind.ORDER) &&
                index.childrenOf(p.parents).any { it.id != p.id }
        })
        add(Kind.CONTACT_BIRTHDAY, known.filter { p ->
            val b = byContact[p.contactId]?.birthday ?: return@filter false
            b.valid && p.born.month > 0 && open(p, Kind.CONTACT_BIRTHDAY) &&
                (b.month != p.born.month || b.day != p.born.day || (b.year > 0 && p.born.year > 0 && b.year != p.born.year))
        })
        // The same name, a gender and a birth year that don't disagree.
        val pairs = mutableListOf<Pair<String, String>>()
        for ((_, group) in known.filter { it.name.isNotBlank() }.groupBy { norm(it.name) }) {
            if (group.size < 2) continue
            for (i in group.indices) for (j in i + 1 until group.size) {
                val a = group[i]; val b = group[j]
                if (a.gender.isNotEmpty() && b.gender.isNotEmpty() && a.gender != b.gender) continue
                if (a.born.year > 0 && b.born.year > 0 && a.born.year != b.born.year) continue
                if ("dup:${b.id}" in a.skip || "dup:${a.id}" in b.skip) continue
                pairs += a.id to b.id
            }
        }
        if (pairs.isNotEmpty()) out += Gap(Kind.DUPLICATE, pairs.flatMap { listOf(it.first, it.second) }.distinct(), pairs)
        return out
    }

    const val MISSING = "Missing"
    const val YEAR_MISSING = "Year missing"
    const val DAY_MISSING = "Day missing"

    /** What of a birthday isn't known: all of it, the year, or the day (and month); null when it's whole. */
    fun birthdayGap(d: FamilyDate): String? {
        val day = d.month in 1..12 && d.day in 1..31
        return when {
            !d.known -> MISSING
            d.year <= 0 -> YEAR_MISSING
            !day -> DAY_MISSING
            else -> null
        }
    }

    /** How many questions there are, for the dot on the ✓. */
    fun count(gaps: List<Gap>): Int = gaps.sumOf { it.size }

    /** [id] won't be asked [key] again ("photo", or "dup:<other id>"). */
    fun skip(people: List<FamilyPerson>, id: String, key: String, now: Long): List<FamilyPerson> =
        people.map { if (it.id == id && key !in it.skip) it.copy(skip = it.skip + key, updatedAt = now) else it }

    /** [id] asked [key] again. */
    fun unskip(people: List<FamilyPerson>, id: String, key: String, now: Long): List<FamilyPerson> =
        people.map { if (it.id == id && key in it.skip) it.copy(skip = it.skip - key, updatedAt = now) else it }

    /** Everything said "Not known", kind by kind: the person and the key. */
    fun ignored(people: List<FamilyPerson>): List<Pair<Kind, List<Pair<FamilyPerson, String>>>> =
        people.flatMap { p -> p.skip.map { k -> p to k } }
            .mapNotNull { (p, k) -> Kind.of(k)?.let { Triple(it, p, k) } }
            .groupBy({ it.first }, { it.second to it.third })
            .toList().sortedBy { it.first.ordinal }
}
