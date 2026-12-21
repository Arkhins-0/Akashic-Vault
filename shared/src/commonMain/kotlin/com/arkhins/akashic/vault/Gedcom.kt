package com.arkhins.akashic.vault

/**
 * The family tree as GEDCOM 5.5.1, the plain-text file every family-tree program reads and writes, and back.
 * What GEDCOM has no word for (who "you" are, a "?" kept for a place, the place in the line when it's set by
 * hand) goes in tags that start with "_", which other programs skip and Akashic reads again.
 */
object Gedcom {
    private val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    private fun date(d: FamilyDate, about: Boolean): String {
        val parts = listOfNotNull(d.day.takeIf { it in 1..31 && d.month in 1..12 }?.toString(), MONTHS.getOrNull(d.month - 1), d.year.takeIf { it > 0 }?.toString())
        return (if (about) "ABT " else "") + parts.joinToString(" ")
    }

    /** One line of text over as many GEDCOM lines as it needs: CONT for a new line, CONC for a long one. */
    private fun StringBuilder.text(level: Int, tag: String, value: String) {
        value.replace("\r", "").split("\n").forEachIndexed { i, line ->
            val pieces = line.chunked(200).ifEmpty { listOf("") }
            pieces.forEachIndexed { j, piece ->
                append(if (i == 0 && j == 0) "$level $tag" else "${level + 1} ${if (j == 0) "CONT" else "CONC"}")
                if (piece.isNotEmpty()) append(' ').append(piece)
                append('\n')
            }
        }
    }

    /**
     * [media] says each person's pictures as (file path, caption), by person id: they're written as OBJE records
     * pointing at those paths. With none, the text is the same as ever.
     */
    fun write(people: List<FamilyPerson>, media: Map<String, List<Pair<String, String>>> = emptyMap()): String {
        val index = Family.Index(people)
        val ref = people.withIndex().associate { (i, p) -> p.id to "@I${i + 1}@" }
        // A family: two people married, or the parents some children share.
        val families = linkedMapOf<List<String>, MutableList<FamilyPerson>>()
        for (p in people) for (s in index.spousesOf(p.id)) families.getOrPut(listOf(p.id, s.id).sorted()) { mutableListOf() }
        for (p in people) {
            val parents = p.parents.filter { it in ref }.sorted()
            if (parents.isNotEmpty()) families.getOrPut(parents) { mutableListOf() } += p
        }
        val famRef = families.keys.withIndex().associate { (i, k) -> k to "@F${i + 1}@" }
        return buildString {
            append("0 HEAD\n1 SOUR AKASHIC\n2 NAME Akashic Vault\n1 GEDC\n2 VERS 5.5.1\n2 FORM LINEAGE-LINKED\n1 CHAR UTF-8\n")
            for (p in people) {
                append("0 ${ref.getValue(p.id)} INDI\n")
                if (p.known && p.name.isNotBlank()) text(1, "NAME", p.name.trim().replace("/", " "))
                append("1 SEX ${when (p.gender) { "m" -> "M"; "f" -> "F"; else -> "U" }}\n")
                if (p.gender == "t") append("1 _GENDER trans\n")
                if (p.born.known) append("1 BIRT\n2 DATE ${date(p.born, p.bornAbout)}\n")
                if (p.died) { if (p.diedOn.known) append("1 DEAT\n2 DATE ${date(p.diedOn, false)}\n") else append("1 DEAT Y\n") }
                if (p.notes.isNotBlank()) text(1, "NOTE", p.notes.trim())
                for ((path, caption) in media[p.id].orEmpty()) {
                    append("1 OBJE\n2 FILE $path\n3 FORM ${path.substringAfterLast('.', "jpg").lowercase()}\n")
                    if (caption.isNotBlank()) append("2 TITL ${caption.replace("\r", " ").replace("\n", " ").trim()}\n")
                }
                if (!p.known) append("1 _UNKNOWN Y\n")
                if (p.me) append("1 _ME Y\n")
                if (p.birthOrder > 0) append("1 _ORDER ${p.birthOrder}\n")
                if (p.wedOrder > 0) append("1 _WED ${p.wedOrder}\n")
                ref[p.livesWith]?.let { append("1 _HOME $it\n"); if (p.livesSince > 0) append("2 DATE ${p.livesSince}\n") }
                if (p.relationEn.isNotBlank()) text(1, "_RELATION", p.relationEn.trim())
                if (p.relationTa.isNotBlank()) text(1, "_RELATION_TA", p.relationTa.trim())
                p.parents.filter { it in ref }.sorted().takeIf { it.isNotEmpty() }?.let { append("1 FAMC ${famRef.getValue(it)}\n") }
                for (key in families.keys) if (p.id in key) append("1 FAMS ${famRef.getValue(key)}\n")
            }
            for ((key, kids) in families) {
                append("0 ${famRef.getValue(key)} FAM\n")
                val pair = key.mapNotNull { index.byId[it] }
                val husband = pair.firstOrNull { it.gender == "m" } ?: pair.firstOrNull { it.gender != "f" }
                val wife = pair.firstOrNull { it.id != husband?.id }
                husband?.let { append("1 HUSB ${ref.getValue(it.id)}\n") }
                wife?.let { append("1 WIFE ${ref.getValue(it.id)}\n") }
                // A marriage's years, and how it ended. Living apart has no word in GEDCOM, so it gets one of ours.
                if (pair.size == 2 && index.spousesOf(pair[0].id).any { it.id == pair[1].id }) {
                    val m = index.marriage(pair[0].id, pair[1].id)
                    if (m.since > 0) append("1 MARR\n2 DATE ${m.since}\n")
                    val end = if (m.until > 0) "\n2 DATE ${m.until}\n" else " Y\n"
                    if (m.ended) append("1 DIV$end") else if (m.state == Marriage.SEPARATED) append("1 _SEPARATED$end")
                }
                Family.inOrder(kids).forEach { append("1 CHIL ${ref.getValue(it.id)}\n") }
            }
            append("0 TRLR\n")
        }
    }

    private class Line(val level: Int, val ref: String, val tag: String, val value: String)

    private fun lines(text: String): List<Line> = text.removePrefix("\uFEFF").lineSequence().mapNotNull { raw ->
        val parts = raw.trim().split(' ', limit = 3)
        val level = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
        val second = parts.getOrNull(1) ?: return@mapNotNull null
        if (second.startsWith("@") && second.endsWith("@")) {
            val rest = parts.getOrNull(2).orEmpty().split(' ', limit = 2)
            Line(level, second, rest[0].uppercase(), rest.getOrNull(1).orEmpty())
        } else Line(level, "", second.uppercase(), parts.getOrNull(2).orEmpty())
    }.toList()

    /** "14 AUG 1968", "AUG 1968", "1968", "ABT 1968", "BEF 1950": the date, and whether it's only about right. */
    private fun readDate(text: String): Pair<FamilyDate, Boolean> {
        val words = text.uppercase().replace(",", " ").split(Regex("\\s+")).filter { it.isNotEmpty() }
        val about = words.any { it in setOf("ABT", "ABT.", "EST", "CAL", "BEF", "AFT", "BET", "FROM", "TO", "ABOUT", "CIRCA", "C.") }
        var day = 0; var month = 0; var year = 0
        for (w in words) {
            val n = w.toIntOrNull()
            val m = MONTHS.indexOfFirst { w.startsWith(it) } + 1
            when {
                m > 0 && month == 0 -> month = m
                n != null && n > 31 && year == 0 -> year = n
                n != null && n in 1..31 && day == 0 && month == 0 -> day = n
                n != null && year == 0 -> year = n
            }
        }
        if (month == 0) day = 0
        return FamilyDate(year.coerceIn(0, 9999), month, day) to (about && year > 0)
    }

    /** [media]: the pictures each person has in the file, as (file path, caption), by the new id of the person. */
    class Read(val people: List<FamilyPerson>, val skipped: Int, val media: Map<String, List<Pair<String, String>>> = emptyMap())

    /**
     * The people in a GEDCOM file, with new ids, tied to each other as the file says. Null when it isn't GEDCOM.
     * [skipped] counts the lines about things Akashic doesn't keep (places, sources, events other than birth and death).
     */
    fun read(text: String, newId: () -> String, now: Long): Read? {
        val all = lines(text)
        if (all.none { it.level == 0 && it.tag == "HEAD" } && all.none { it.level == 0 && it.tag == "INDI" }) return null
        // Akashic's own files say each place in the line; in anyone else's, the order children are listed in is it.
        val ours = all.any { it.level == 1 && it.tag == "SOUR" && it.value.trim() == "AKASHIC" }
        val people = linkedMapOf<String, FamilyPerson>()
        class Fam(
            var husband: String? = null, var wife: String? = null, val kids: MutableList<String> = mutableListOf(),
            var state: String = Marriage.MARRIED, var since: Int = 0, var until: Int = 0,
        )
        val homes = mutableMapOf<String, Pair<String, Int>>()   // who each child lives with (the file's name for them), and since when
        val fams = mutableListOf<Fam>()
        val asked = mutableMapOf<String, Int>()   // the place in the line each was given by hand
        val media = mutableMapOf<String, MutableList<Pair<String, String>>>()
        var skipped = 0
        var i = 0
        var stamp = now
        while (i < all.size) {
            val head = all[i]
            var j = i + 1
            while (j < all.size && all[j].level > 0) j++
            val body = all.subList(i + 1, j)
            /** The value of a line with the lines that carry it on. */
            fun whole(at: Int): String {
                val sb = StringBuilder(body[at].value)
                var k = at + 1
                while (k < body.size && body[k].level > body[at].level && body[k].tag in setOf("CONT", "CONC")) {
                    if (body[k].tag == "CONT") sb.append('\n')
                    sb.append(body[k].value); k++
                }
                return sb.toString()
            }
            when (head.tag) {
                "INDI" -> {
                    var p = FamilyPerson(id = newId(), createdAt = stamp, updatedAt = stamp)
                    stamp++
                    var notes = ""
                    body.forEachIndexed { at, l ->
                        if (l.level != 1) return@forEachIndexed
                        val sub = body.drop(at + 1).takeWhile { it.level > 1 }
                        fun dated() = sub.firstOrNull { it.tag == "DATE" }?.let { readDate(it.value) }
                        when (l.tag) {
                            "NAME" -> if (p.name.isBlank()) p = p.copy(name = whole(at).replace("/", " ").replace(Regex("\\s+"), " ").trim())
                            "SEX" -> p = p.copy(gender = when (l.value.trim().uppercase()) { "M" -> "m"; "F" -> "f"; "X" -> "t"; else -> p.gender })
                            "_GENDER" -> if (l.value.trim().lowercase().startsWith("t")) p = p.copy(gender = "t")
                            "BIRT" -> dated()?.let { (d, about) -> p = p.copy(born = d, bornAbout = about && d.month == 0) }
                            "DEAT" -> p = p.copy(died = true, diedOn = dated()?.first ?: FamilyDate())
                            "NOTE" -> notes = listOf(notes, whole(at)).filter { it.isNotBlank() }.joinToString("\n")
                            "_UNKNOWN" -> p = p.copy(known = false)
                            "_ME" -> p = p.copy(me = true)
                            "_ORDER" -> l.value.trim().toIntOrNull()?.let { asked[p.id] = it }
                            "_WED" -> p = p.copy(wedOrder = l.value.trim().toIntOrNull()?.coerceIn(0, 50) ?: 0)
                            "_HOME" -> homes[p.id] = l.value.trim() to (dated()?.first?.year ?: 0)
                            "_RELATION" -> p = p.copy(relationEn = whole(at).trim())
                            "_RELATION_TA" -> p = p.copy(relationTa = whole(at).trim())
                            "OBJE" -> sub.firstOrNull { it.tag == "FILE" }?.let { f ->
                                media.getOrPut(p.id) { mutableListOf() } += f.value.trim() to sub.firstOrNull { it.tag == "TITL" }?.value?.trim().orEmpty()
                            }
                            "FAMC", "FAMS", "CHAN", "RIN", "REFN", "_UID" -> {}
                            else -> skipped += 1 + sub.size
                        }
                    }
                    // A file from elsewhere marks nobody as not known: no name is the sign.
                    if (p.name.isBlank()) p = p.copy(known = false)
                    people[head.ref] = p.copy(notes = notes)
                }
                "FAM" -> {
                    val f = Fam()
                    body.forEachIndexed { at, l ->
                        if (l.level != 1) return@forEachIndexed
                        fun year() = body.drop(at + 1).takeWhile { it.level > 1 }.firstOrNull { it.tag == "DATE" }?.let { readDate(it.value).first.year } ?: 0
                        when (l.tag) {
                            "HUSB" -> f.husband = l.value.trim()
                            "WIFE" -> f.wife = l.value.trim()
                            "CHIL" -> f.kids += l.value.trim()
                            "MARR" -> f.since = year()
                            "DIV" -> { f.state = Marriage.DIVORCED; f.until = year() }
                            "_SEPARATED" -> if (f.state != Marriage.DIVORCED) { f.state = Marriage.SEPARATED; f.until = year() }
                            "CHAN", "RIN", "REFN", "_UID", "NCHI" -> {}
                            else -> skipped++
                        }
                    }
                    fams += f
                }
                "HEAD", "TRLR", "SUBM", "SUBN" -> {}
                else -> skipped += 1 + body.size
            }
            i = j
        }
        val single = mutableListOf<String>()
        for (f in fams) {
            val pair = listOfNotNull(f.husband, f.wife).mapNotNull { people[it] }.distinctBy { it.id }
            if (pair.size == 2) people.entries.first { it.value.id == pair[0].id }.let { e -> e.setValue(e.value.copy(spouses = (e.value.spouses + pair[1].id).distinct())) }
            // What the file says about the marriage, kept by both of them.
            if (pair.size == 2 && (f.state != Marriage.MARRIED || f.since > 0)) for ((one, other) in listOf(pair[0] to pair[1], pair[1] to pair[0])) {
                people.entries.first { it.value.id == one.id }.let { e ->
                    e.setValue(e.value.copy(marriages = e.value.marriages.filter { it.with != other.id } + Marriage(other.id, f.state, f.since.coerceIn(0, 9999), f.until.coerceIn(0, 9999))))
                }
            }
            val kids = f.kids.distinct().mapNotNull { r -> people[r]?.let { r to it } }
            val places = kids.map { asked[it.second.id] ?: 0 }
            // Places set by hand are kept; otherwise the order the children are listed in is their order, once there are parents to be children of.
            val byHand = places.any { it > 0 }
            kids.forEachIndexed { n, (r, kid) ->
                if (pair.isEmpty() || kid.parents.isNotEmpty()) return@forEachIndexed
                people[r] = kid.copy(parents = pair.map { it.id }, birthOrder = (if (byHand || ours) places[n] else if (kids.size > 1) n + 1 else 0).coerceIn(0, FamilyEdits.MOST))
                if (pair.size == 1) single += r
            }
        }
        // A family with one parent says so: that parent's husband or wife, if they have one, isn't the other.
        for (r in single) people[r]?.let { kid ->
            val parent = kid.parents.singleOrNull() ?: return@let
            if (people.values.any { (it.id == parent && it.spouses.isNotEmpty()) || parent in it.spouses }) people[r] = kid.copy(oneParent = true)
        }
        for ((child, home) in homes) {
            val parent = people[home.first]?.id ?: continue
            people.entries.firstOrNull { it.value.id == child && parent in it.value.parents }?.let { e -> e.setValue(e.value.copy(livesWith = parent, livesSince = home.second.coerceIn(0, 9999))) }
        }
        return Read(people.values.toList(), skipped, media)
    }
}
