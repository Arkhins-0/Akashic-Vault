package com.arkhins.akashic.vault

import kotlinx.serialization.Serializable

/** A value with its kind, as Google keeps them: a number and "Mobile", an email and "Work". */
@Serializable
data class Labeled(val value: String, val type: String = "")

/** A day in the year, the year left 0 when it isn't known: a birthday, an anniversary. */
@Serializable
data class ContactDate(val month: Int, val day: Int, val year: Int = 0, val type: String = "") {
    val valid: Boolean get() = month in 1..12 && day in 1..31
    /** "20 Dec 1995", or "20 Dec" without a year. */
    fun show(): String = if (!valid) "" else "$day ${Contacts.MONTHS[month - 1]}" + if (year > 0) " $year" else ""
    /** "1995-12-20", or "--12-20" without a year, as vCard and Google's CSV write it. */
    fun iso(): String = (if (year > 0) year.toString().padStart(4, '0') else "-") + "-" + month.toString().padStart(2, '0') + "-" + day.toString().padStart(2, '0')
}

/** A label people are kept under, like a folder in Google Contacts: its name, its colour and its icon. */
@Serializable
data class ContactLabel(
    val id: String = "",
    val name: String = "",
    /** One of [Contacts.LABEL_COLOURS]' ids; "" for the contacts colour. */
    val colour: String = "",
    /** One of [Contacts.LABEL_ICONS]' ids. */
    val icon: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** A person, with what Google Contacts keeps about them. */
@Serializable
data class ContactItem(
    val id: String = "",
    val prefix: String = "",
    val first: String = "",
    val middle: String = "",
    val last: String = "",
    val suffix: String = "",
    val nickname: String = "",
    val phoneticFirst: String = "",
    val phoneticLast: String = "",
    /** Numbers kept as +91… (E.164) when they could be read as one, else as typed. */
    val phones: List<Labeled> = emptyList(),
    val emails: List<Labeled> = emptyList(),
    /** Each address written out, lines apart. */
    val addresses: List<Labeled> = emptyList(),
    val company: String = "",
    val department: String = "",
    val jobTitle: String = "",
    val birthday: ContactDate? = null,
    /** Other days: "Anniversary", or a name of the person's own. */
    val events: List<ContactDate> = emptyList(),
    /** Someone they're related to: the name, and "Spouse", "Mother", "Friend"… as its kind. */
    val relations: List<Labeled> = emptyList(),
    val websites: List<Labeled> = emptyList(),
    /** The names of the labels they're under. */
    val labels: List<String> = emptyList(),
    val notes: String = "",
    /** A square JPEG, at most [Contacts.PHOTO_PX] across. */
    val photo: Attachment? = null,
    val starred: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** Google Contacts' name for them ("people/c123") once linked, and the version Google last gave. */
    val googleId: String = "",
    val googleEtag: String = "",
    /** [updatedAt] as of the last sync with Google: a later [updatedAt] is a change still to send. */
    val googleSynced: Long = 0,
) {
    /** Changed here since Google last had it, or not in Google yet. */
    val unsent: Boolean get() = googleId.isBlank() || updatedAt > googleSynced

    /** "Sam Rivera": the parts of the name, else the nickname, the company, a number or an email. */
    val name: String get() = listOf(prefix, first, middle, last, suffix).filter { it.isNotBlank() }.joinToString(" ")
        .ifBlank { nickname }.ifBlank { company }.ifBlank { phones.firstOrNull()?.value?.let(Phones::pretty).orEmpty() }
        .ifBlank { emails.firstOrNull()?.value.orEmpty() }.ifBlank { "No name" }

    /** "SR": one or two letters for the round picture. */
    val initials: String get() {
        val words = listOf(first, last).filter { it.isNotBlank() }.ifEmpty { name.split(' ').filter { it.isNotBlank() } }
        val letters = words.mapNotNull { w -> w.firstOrNull { it.isLetterOrDigit() } }
        return (if (letters.size >= 2) "${letters.first()}${letters.last()}" else letters.joinToString("")).uppercase().ifBlank { "#" }
    }

    /** The letter it's filed under in the A to Z list. */
    val letter: Char get() = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'

    /** "Designer · Example Studio". */
    val work: String get() = listOf(jobTitle, company).filter { it.isNotBlank() }.joinToString(" · ")

    /** The quiet line under the name: the first number, else an email, else the work. */
    fun line(): String = phones.firstOrNull()?.let { p -> Phones.pretty(p.value) + (p.type.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") }
        ?: emails.firstOrNull()?.value ?: work

    /** Everything a search looks through. */
    fun matches(q: String): Boolean {
        if (q.isBlank()) return true
        val digits = q.filter { it.isDigit() }
        return name.contains(q, true) || nickname.contains(q, true) || company.contains(q, true) || jobTitle.contains(q, true) ||
            emails.any { it.value.contains(q, true) } || labels.any { it.contains(q, true) } || notes.contains(q, true) ||
            (digits.length >= 3 && phones.any { it.value.filter(Char::isDigit).contains(digits) })
    }

    /** The same person: they share a number (by its last 10 digits) or an email. */
    fun sameAs(o: ContactItem): Boolean {
        val mine = phones.map { Phones.key(it.value) }.filter { it.length >= 7 }.toSet()
        if (o.phones.any { Phones.key(it.value) in mine }) return true
        val mail = emails.map { it.value.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (o.emails.any { it.value.trim().lowercase() in mail }) return true
        return mine.isEmpty() && mail.isEmpty() && o.phones.isEmpty() && o.emails.isEmpty() && name.equals(o.name, true)
    }

    /** This contact with what [o] has and it lacks: blanks filled, new numbers, emails and labels added. Nothing typed is replaced. */
    fun fillFrom(o: ContactItem): ContactItem {
        fun f(a: String, b: String) = a.ifBlank { b }
        fun <T> add(a: List<T>, b: List<T>, key: (T) -> String) = a + b.filter { x -> a.none { key(it) == key(x) } }
        return copy(
            prefix = f(prefix, o.prefix), first = f(first, o.first), middle = f(middle, o.middle), last = f(last, o.last), suffix = f(suffix, o.suffix),
            nickname = f(nickname, o.nickname), phoneticFirst = f(phoneticFirst, o.phoneticFirst), phoneticLast = f(phoneticLast, o.phoneticLast),
            phones = add(phones, o.phones) { Phones.key(it.value) }, emails = add(emails, o.emails) { it.value.trim().lowercase() },
            addresses = add(addresses, o.addresses) { it.value.trim().lowercase() },
            company = f(company, o.company), department = f(department, o.department), jobTitle = f(jobTitle, o.jobTitle),
            birthday = birthday ?: o.birthday, events = add(events, o.events) { it.type.lowercase() + it.iso() },
            relations = add(relations, o.relations) { it.value.lowercase() + it.type.lowercase() }, websites = add(websites, o.websites) { it.value.lowercase() },
            labels = add(labels, o.labels) { it.lowercase() }, notes = f(notes, o.notes), photo = photo ?: o.photo, starred = starred || o.starred,
        )
    }

    /** Its anniversary, when it has one. */
    val anniversary: ContactDate? get() = events.firstOrNull { it.type.equals("anniversary", true) && it.valid }
}

object Contacts {
    val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    /** How big a contact's photo is kept: sharp on its page, small in the vault. */
    const val PHOTO_PX = 256

    val phoneTypes = listOf("Mobile", "Home", "Work", "Other")
    val emailTypes = listOf("Personal", "Work", "Other")
    val relationTypes = listOf("Spouse", "Mother", "Father", "Brother", "Sister", "Child", "Friend", "Partner", "Relative", "Manager", "Assistant")

    /** The colours a label can take, by id: the app's tints that read well on a folder. */
    val LABEL_COLOURS = listOf("rose", "sky", "amber", "violet", "green", "teal", "orange", "pink", "slate")
    /** The icons a label can take, by id; the UI maps each to a Material icon. */
    val LABEL_ICONS = listOf("folder", "family", "friends", "work", "school", "sport", "home", "star", "travel", "health", "money", "church")

    /** A guess at the icon for a label Google sent: "Family" gets the family icon. */
    fun iconFor(name: String): String {
        val n = name.lowercase()
        return when {
            listOf("family", "relative", "home").any { it in n } -> "family"
            listOf("friend").any { it in n } -> "friends"
            listOf("work", "office", "colleague", "client", "business").any { it in n } -> "work"
            listOf("school", "college", "class", "uni").any { it in n } -> "school"
            listOf("cricket", "football", "gym", "sport", "team").any { it in n } -> "sport"
            listOf("doctor", "hospital", "health").any { it in n } -> "health"
            else -> "folder"
        }
    }

    /** Labels Google uses for itself, never shown as a label: "My Contacts", "Starred", "Other contacts". */
    fun isSystemLabel(name: String): Boolean = name.trim().lowercase().replace(" ", "").let {
        it in setOf("mycontacts", "starred", "othercontacts", "*mycontacts", "*starred", "imported", "allcontacts") || it.startsWith("importedon") || it.startsWith("system")
    }

    /** A–Z by name, starred people first only when [starredFirst]. */
    fun sorted(list: List<ContactItem>, starredFirst: Boolean = false): List<ContactItem> =
        list.sortedWith(compareBy<ContactItem> { if (starredFirst && it.starred) 0 else 1 }.thenBy { if (it.letter == '#') 1 else 0 }.thenBy { it.name.lowercase() })

    /**
     * New people from an import, and those already here: the ones that match someone are filled in (when [fill])
     * rather than added twice. Returns the whole list after the import and how many were new and how many matched.
     */
    fun merge(existing: List<ContactItem>, incoming: List<ContactItem>, fill: Boolean, newId: () -> String, now: Long): Triple<List<ContactItem>, Int, Int> {
        val out = existing.toMutableList()
        var added = 0
        var matched = 0
        incoming.forEach { c ->
            val i = out.indexOfFirst { it.sameAs(c) }
            if (i >= 0) {
                matched++
                if (fill) { val m = out[i].fillFrom(c); if (m != out[i]) out[i] = m.copy(updatedAt = now) }
            } else {
                added++
                out += c.copy(id = newId(), createdAt = now, updatedAt = now)
            }
        }
        return Triple(out, added, matched)
    }
}

/** Phone numbers: kept as +91…, shown as the country writes them, turned into call and chat links. */
object Phones {
    /** Country, its calling code, its two-letter code. India first: the default. */
    class Country(val name: String, val code: String, val iso: String)

    val countries = listOf(
        Country("India", "91", "IN"), Country("United States", "1", "US"), Country("United Kingdom", "44", "GB"),
        Country("United Arab Emirates", "971", "AE"), Country("Saudi Arabia", "966", "SA"), Country("Qatar", "974", "QA"),
        Country("Kuwait", "965", "KW"), Country("Oman", "968", "OM"), Country("Bahrain", "973", "BH"), Country("Singapore", "65", "SG"),
        Country("Malaysia", "60", "MY"), Country("Sri Lanka", "94", "LK"), Country("Nepal", "977", "NP"), Country("Bangladesh", "880", "BD"),
        Country("Pakistan", "92", "PK"), Country("Australia", "61", "AU"), Country("New Zealand", "64", "NZ"), Country("Canada", "1", "CA"),
        Country("Germany", "49", "DE"), Country("France", "33", "FR"), Country("Netherlands", "31", "NL"), Country("Ireland", "353", "IE"),
        Country("Italy", "39", "IT"), Country("Spain", "34", "ES"), Country("Switzerland", "41", "CH"), Country("Sweden", "46", "SE"),
        Country("Japan", "81", "JP"), Country("South Korea", "82", "KR"), Country("China", "86", "CN"), Country("Hong Kong", "852", "HK"),
        Country("Thailand", "66", "TH"), Country("Indonesia", "62", "ID"), Country("Philippines", "63", "PH"), Country("Vietnam", "84", "VN"),
        Country("South Africa", "27", "ZA"), Country("Nigeria", "234", "NG"), Country("Kenya", "254", "KE"), Country("Brazil", "55", "BR"),
        Country("Mexico", "52", "MX"), Country("Russia", "7", "RU"), Country("Maldives", "960", "MV"), Country("Bhutan", "975", "BT"),
    )

    /** The country of a +number, by its longest matching code; null for a number without one. */
    fun countryOf(number: String): Country? {
        if (!number.startsWith("+")) return null
        val d = number.drop(1)
        return countries.filter { d.startsWith(it.code) }.maxByOrNull { it.code.length }
    }

    /**
     * A number as it is kept: "+919876543210". One typed without a code gets [defaultCode]; a 0 in front
     * of a national number is dropped; 00 is read as +. Short numbers (100, 1800 toll-free) stay as typed.
     */
    fun normalize(raw: String, defaultCode: String = "91"): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        val plus = t.startsWith("+")
        val d = t.filter { it.isDigit() }
        if (d.isEmpty()) return t
        return when {
            plus -> "+$d"
            d.startsWith("00") && d.length > 9 -> "+" + d.drop(2)
            d.length < 7 || d.startsWith("1800") || d.startsWith("1860") -> d
            defaultCode == "91" && d.length == 12 && d.startsWith("91") -> "+$d"
            d.startsWith("0") && d.length >= 9 -> "+$defaultCode" + d.drop(1)
            else -> "+$defaultCode$d"
        }
    }

    /** The last 10 digits: the same number whichever way it was typed. */
    fun key(number: String): String = number.filter { it.isDigit() }.takeLast(10)

    /** "+91 98765 43210": the code, then the number grouped as its country writes it. */
    fun pretty(number: String): String {
        val c = countryOf(number) ?: return number
        val n = number.drop(1 + c.code.length)
        val groups = when {
            c.code == "91" && n.length == 10 && n[0] in "6789" -> listOf(5, 5)
            c.code == "91" && n.length == 10 -> listOf(2, 4, 4)
            c.code == "1" && n.length == 10 -> listOf(3, 3, 4)
            c.code == "44" && n.length == 10 -> listOf(4, 6)
            n.length <= 4 -> listOf(n.length)
            else -> { val g = mutableListOf<Int>(); var left = n.length; while (left > 4) { g += 3; left -= 3 }; g += left; g }
        }
        var i = 0
        val parts = groups.map { g -> n.substring(i, minOf(n.length, i + g)).also { i += g } }.filter { it.isNotEmpty() }
        val rest = if (i < n.length) n.substring(i) else ""
        return "+${c.code} " + (parts + listOfNotNull(rest.ifEmpty { null })).joinToString(" ")
    }

    fun call(number: String) = "tel:" + number.filter { it.isDigit() || it == '+' }
    fun sms(number: String) = "sms:" + number.filter { it.isDigit() || it == '+' }
    /** WhatsApp wants the number with its code and nothing else. */
    fun whatsapp(number: String) = "https://wa.me/" + number.filter { it.isDigit() }
    fun telegram(number: String) = "https://t.me/+" + number.filter { it.isDigit() }
    fun mail(email: String) = "mailto:" + email.trim()
    /** A Google Meet call: a new meeting, to send them. */
    const val MEET = "https://meet.google.com/new"
}

/** Birthdays and anniversaries: how many days to the next one, and who's due on the days the reminders are set for. */
object Birthdays {
    /** A local day. */
    data class Day(val year: Int, val month: Int, val day: Int)

    /** Days since 1 Jan 1970 for a day: the civil-calendar sum, no time zones. */
    fun epochDay(y: Int, m: Int, d: Int): Long {
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val mp = (m + 9) % 12
        val doy = (153 * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    fun leap(y: Int) = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

    /** The next time [date] comes round, today counting: 29 Feb falls on 28 Feb in other years. */
    fun next(date: ContactDate, today: Day): Day {
        fun on(y: Int) = Day(y, date.month, if (date.month == 2 && date.day == 29 && !leap(y)) 28 else date.day)
        val thisYear = on(today.year)
        return if (epochDay(thisYear.year, thisYear.month, thisYear.day) >= epochDay(today.year, today.month, today.day)) thisYear else on(today.year + 1)
    }

    fun daysUntil(date: ContactDate, today: Day): Int {
        val n = next(date, today)
        return (epochDay(n.year, n.month, n.day) - epochDay(today.year, today.month, today.day)).toInt()
    }

    /** The age they turn (or the years married) the next time; null without a year. */
    fun turning(date: ContactDate, today: Day): Int? = if (date.year <= 0) null else next(date, today).year - date.year

    /** "Today", "Tomorrow", "In 3 days", else "20 Dec". */
    fun whenText(date: ContactDate, today: Day): String = when (val n = daysUntil(date, today)) {
        0 -> "Today"; 1 -> "Tomorrow"; in 2..13 -> "In $n days"; else -> "${date.day} ${Contacts.MONTHS[date.month - 1]}"
    }

    /** One day coming up: whose, which, in how many days, and the age or years. */
    data class Upcoming(val contact: ContactItem, val date: ContactDate, val anniversary: Boolean, val inDays: Int, val turns: Int?)

    /** Everyone's next birthday (and anniversary, when [anniversaries]) within [within] days, soonest first. */
    fun upcoming(list: List<ContactItem>, today: Day, within: Int, anniversaries: Boolean = false): List<Upcoming> = list.flatMap { c ->
        listOfNotNull(
            c.birthday?.takeIf { it.valid }?.let { Upcoming(c, it, false, daysUntil(it, today), turning(it, today)) },
            c.anniversary?.takeIf { anniversaries }?.let { Upcoming(c, it, true, daysUntil(it, today), turning(it, today)) },
        )
    }.filter { it.inDays <= within }.sortedWith(compareBy({ it.inDays }, { it.contact.name.lowercase() }))

    /** Those a reminder is due for today: their day is one of [days] away (0 is the day itself). */
    fun due(list: List<ContactItem>, today: Day, days: Set<Int>, anniversaries: Boolean): List<Upcoming> =
        upcoming(list, today, days.maxOrNull() ?: 0, anniversaries).filter { it.inDays in days }

    /** The notification's title and text for one. */
    fun notice(u: Upcoming): Pair<String, String> {
        val name = u.contact.name
        val what = if (u.anniversary) "anniversary" else "birthday"
        val title = when (u.inDays) { 0 -> "$name's $what today"; 1 -> "$name's $what tomorrow"; else -> "$name · $what in ${u.inDays} days" }
        val text = listOfNotNull(
            if (u.inDays > 1) u.date.let { "${it.day} ${Contacts.MONTHS[it.month - 1]}" } else null,
            u.turns?.let { if (u.anniversary) "$it years" else "turns $it" },
            u.contact.phones.firstOrNull()?.value?.let(Phones::pretty),
        ).joinToString(" · ")
        return title to text
    }
}

/** vCard files: Google Contacts' Export, an iPhone's, any phone's. Reads 2.1, 3.0 and 4.0; writes 3.0. */
object VCard {
    /** A person read from a file, and the link to their photo when the file only had a link. */
    class Read(val contact: ContactItem, val photoUrl: String?)

    private class Prop(val group: String, val name: String, val params: Map<String, List<String>>, val value: String) {
        fun types(): List<String> = (params["TYPE"].orEmpty() + params[""].orEmpty()).map { it.uppercase() }
    }

    /** The lines with folded ones joined back, and vCard 2.1's soft line breaks undone. */
    private fun unfold(text: String): List<String> {
        val raw = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = mutableListOf<String>()
        for (line in raw) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) out[out.size - 1] = out.last() + line.drop(1)
            else if (out.isNotEmpty() && out.last().endsWith("=") && out.last().uppercase().contains("QUOTED-PRINTABLE")) out[out.size - 1] = out.last().dropLast(1) + line
            else out += line
        }
        return out.filter { it.isNotBlank() }
    }

    private fun parse(line: String): Prop? {
        // The name and its parameters end at the first colon outside quotes.
        var quoted = false
        var at = -1
        for ((i, ch) in line.withIndex()) { if (ch == '"') quoted = !quoted; if (ch == ':' && !quoted) { at = i; break } }
        if (at < 0) return null
        val head = line.substring(0, at)
        var value = line.substring(at + 1)
        val bits = head.split(';')
        val full = bits.first()
        val group = full.substringBefore('.', "").takeIf { full.contains('.') }.orEmpty()
        val name = full.substringAfter('.').uppercase()
        val params = mutableMapOf<String, MutableList<String>>()
        bits.drop(1).forEach { p ->
            val k = if (p.contains('=')) p.substringBefore('=').uppercase() else ""
            val v = if (p.contains('=')) p.substringAfter('=') else p
            params.getOrPut(k) { mutableListOf() } += v.trim('"').split(',').map { it.trim() }
        }
        if (params["ENCODING"]?.any { it.equals("QUOTED-PRINTABLE", true) } == true) value = quotedPrintable(value)
        return Prop(group, name, params, value)
    }

    private fun quotedPrintable(s: String): String {
        val bytes = mutableListOf<Byte>()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '=' && i + 2 < s.length && s.substring(i + 1, i + 3).all { it.isDigit() || it.uppercaseChar() in 'A'..'F' }) {
                bytes += s.substring(i + 1, i + 3).toInt(16).toByte(); i += 3
            } else { ch.toString().encodeToByteArray().forEach { bytes += it }; i++ }
        }
        return bytes.toByteArray().decodeToString()
    }

    private fun unescape(s: String) = buildString {
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) { 'n', 'N' -> append('\n'); else -> append(n) }
                i += 2
            } else { append(ch); i++ }
        }
    }

    /** A structured value cut at unescaped semicolons: N, ADR, ORG. */
    private fun parts(s: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) { cur.append(ch).append(s[i + 1]); i += 2; continue }
            if (ch == ';') { out += unescape(cur.toString()); cur.clear() } else cur.append(ch)
            i++
        }
        out += unescape(cur.toString())
        return out
    }

    /** "1995-12-20", "19951220", "--12-20", "--1220", "1995-12-20T00:00:00Z". */
    fun date(s: String, type: String = ""): ContactDate? {
        val t = s.trim().substringBefore('T')
        val m = Regex("""^(\d{4}|-{1,2})-?(\d{2})-?(\d{2})$""").find(t) ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: 0
        return ContactDate(m.groupValues[2].toInt(), m.groupValues[3].toInt(), if (y in 1..1604) 0 else y, type).takeIf { it.valid }
    }

    private fun phoneType(types: List<String>, custom: String?): String = custom ?: when {
        "CELL" in types || "MOBILE" in types || "IPHONE" in types -> "Mobile"
        "HOME" in types -> "Home"
        "WORK" in types -> "Work"
        "MAIN" in types -> "Main"
        "FAX" in types -> "Fax"
        else -> "Other"
    }

    private fun mailType(types: List<String>, custom: String?): String = custom ?: when {
        "HOME" in types -> "Personal"; "WORK" in types -> "Work"; else -> "Other"
    }

    /** Google's own words for a kind it marks in angle brackets: "_$!<Anniversary>!$_" is "Anniversary". */
    private fun label(s: String?): String? = s?.let { Regex("_\\\$!<(.+)>!\\\$_").find(it)?.groupValues?.get(1) ?: it }?.trim()?.takeIf { it.isNotEmpty() }

    /** Everyone in a .vcf file; the numbers kept with [defaultCode] where they had none. */
    fun read(text: String, defaultCode: String = "91"): List<Read> {
        val lines = unfold(text)
        val out = mutableListOf<Read>()
        var props = mutableListOf<Prop>()
        var inside = false
        for (line in lines) {
            val up = line.uppercase()
            when {
                up.startsWith("BEGIN:VCARD") -> { inside = true; props = mutableListOf() }
                up.startsWith("END:VCARD") -> { if (inside) build(props, defaultCode)?.let { out += it }; inside = false }
                inside -> parse(line)?.let { props += it }
            }
        }
        return out
    }

    private fun build(props: List<Prop>, defaultCode: String): Read? {
        val labels = props.filter { it.name == "X-ABLABEL" }.associate { it.group to label(unescape(it.value)) }
        fun custom(p: Prop) = p.group.takeIf { it.isNotEmpty() }?.let { labels[it] }
        var c = ContactItem()
        var photoUrl: String? = null
        var photoData: String? = null
        var photoType = "image/jpeg"
        val phones = mutableListOf<Labeled>()
        val emails = mutableListOf<Labeled>()
        val addresses = mutableListOf<Labeled>()
        val events = mutableListOf<ContactDate>()
        val relations = mutableListOf<Labeled>()
        val websites = mutableListOf<Labeled>()
        val labelNames = mutableListOf<String>()
        var fn = ""
        for (p in props) {
            val v = p.value
            when (p.name) {
                "FN" -> fn = unescape(v).trim()
                "N" -> { val n = parts(v); c = c.copy(last = n.getOrElse(0) { "" }.trim(), first = n.getOrElse(1) { "" }.trim(), middle = n.getOrElse(2) { "" }.trim(), prefix = n.getOrElse(3) { "" }.trim(), suffix = n.getOrElse(4) { "" }.trim()) }
                "NICKNAME" -> c = c.copy(nickname = unescape(v).substringBefore(',').trim())
                "X-PHONETIC-FIRST-NAME" -> c = c.copy(phoneticFirst = unescape(v).trim())
                "X-PHONETIC-LAST-NAME" -> c = c.copy(phoneticLast = unescape(v).trim())
                "TEL" -> { val num = Phones.normalize(unescape(v).removePrefix("tel:"), defaultCode); if (num.isNotEmpty()) phones += Labeled(num, phoneType(p.types(), custom(p))) }
                "EMAIL" -> { val e = unescape(v).trim(); if (e.isNotEmpty()) emails += Labeled(e, mailType(p.types(), custom(p))) }
                "ADR" -> {
                    val a = parts(v).map { it.trim() }
                    // PO box, extended, street, city, region, postcode, country.
                    val written = listOf(a.getOrElse(0) { "" }, a.getOrElse(1) { "" }, a.getOrElse(2) { "" }).filter { it.isNotEmpty() }.joinToString("\n")
                    val place = listOf(a.getOrElse(3) { "" }, a.getOrElse(4) { "" }).filter { it.isNotEmpty() }.joinToString(", ") +
                        a.getOrElse(5) { "" }.takeIf { it.isNotEmpty() }?.let { " $it" }.orEmpty()
                    val full = listOf(written, place.trim(), a.getOrElse(6) { "" }).filter { it.isNotBlank() }.joinToString("\n")
                    if (full.isNotBlank()) addresses += Labeled(full, custom(p) ?: if ("WORK" in p.types()) "Work" else if ("HOME" in p.types()) "Home" else "Other")
                }
                "ORG" -> { val o = parts(v); c = c.copy(company = o.getOrElse(0) { "" }.trim(), department = o.getOrElse(1) { "" }.trim()) }
                "TITLE" -> c = c.copy(jobTitle = unescape(v).trim())
                "BDAY" -> c = c.copy(birthday = date(v))
                "ANNIVERSARY", "X-ANNIVERSARY" -> date(v, "Anniversary")?.let { events += it }
                "X-ABDATE" -> date(v, custom(p) ?: "Other")?.let { events += it }
                "X-ABRELATEDNAMES", "RELATED" -> unescape(v).trim().takeIf { it.isNotEmpty() }?.let { relations += Labeled(it, custom(p) ?: p.types().firstOrNull()?.lowercase()?.replaceFirstChar { ch -> ch.uppercaseChar() } ?: "Relative") }
                "URL" -> unescape(v).trim().takeIf { it.isNotEmpty() }?.let { websites += Labeled(it, custom(p) ?: "Website") }
                "NOTE" -> c = c.copy(notes = unescape(v).trim())
                "CATEGORIES" -> v.split(',').map { unescape(it).trim() }.filter { it.isNotEmpty() }.forEach { l ->
                    if (l.equals("starred", true)) c = c.copy(starred = true) else if (!Contacts.isSystemLabel(l)) labelNames += l
                }
                "PHOTO" -> {
                    val enc = p.params["ENCODING"].orEmpty().map { it.uppercase() }
                    val t = p.types().firstOrNull { it in setOf("JPEG", "JPG", "PNG", "GIF") }
                    when {
                        v.startsWith("data:", true) -> { photoType = v.substringAfter(':').substringBefore(';'); photoData = v.substringAfter(','); }
                        "B" in enc || "BASE64" in enc -> { photoData = v.filterNot { it.isWhitespace() }; if (t == "PNG") photoType = "image/png" }
                        v.startsWith("http", true) -> photoUrl = v.trim()
                    }
                }
            }
        }
        if (c.first.isBlank() && c.last.isBlank() && fn.isNotEmpty()) {
            val w = fn.split(' ').filter { it.isNotBlank() }
            c = c.copy(first = w.dropLast(1).joinToString(" ").ifBlank { w.firstOrNull().orEmpty() }, last = if (w.size > 1) w.last() else "")
        }
        c = c.copy(
            phones = phones.distinctBy { Phones.key(it.value) }, emails = emails.distinctBy { it.value.lowercase() }, addresses = addresses,
            events = events, relations = relations, websites = websites, labels = labelNames.distinct(),
            photo = photoData?.let { Attachment("photo.jpg", photoType, it) },
        )
        val empty = c.name == "No name" && c.phones.isEmpty() && c.emails.isEmpty()
        return if (empty) null else Read(c, photoUrl.takeIf { photoData == null })
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace(";", "\\;").replace(",", "\\,")

    /** Lines longer than 75 bytes folded, as the standard asks. */
    private fun fold(line: String): String {
        if (line.encodeToByteArray().size <= 75) return line
        val out = StringBuilder()
        var count = 0
        var first = true
        for (ch in line) {
            val n = ch.toString().encodeToByteArray().size
            if (count + n > (if (first) 75 else 74)) { out.append("\r\n "); count = 0; first = false }
            out.append(ch); count += n
        }
        return out.toString()
    }

    private fun telType(t: String) = when (t.lowercase()) { "mobile" -> "CELL"; "home" -> "HOME"; "work" -> "WORK"; "main" -> "MAIN"; "fax" -> "FAX"; else -> "VOICE" }

    /** A .vcf of [list], one vCard 3.0 each, photos inside. */
    fun write(list: List<ContactItem>): String = buildString {
        list.forEach { c ->
            val lines = mutableListOf("BEGIN:VCARD", "VERSION:3.0")
            lines += "N:" + listOf(c.last, c.first, c.middle, c.prefix, c.suffix).joinToString(";") { esc(it) }
            lines += "FN:" + esc(c.name)
            if (c.nickname.isNotBlank()) lines += "NICKNAME:" + esc(c.nickname)
            if (c.phoneticFirst.isNotBlank()) lines += "X-PHONETIC-FIRST-NAME:" + esc(c.phoneticFirst)
            if (c.phoneticLast.isNotBlank()) lines += "X-PHONETIC-LAST-NAME:" + esc(c.phoneticLast)
            var item = 0
            c.phones.forEach { p ->
                val std = p.type.lowercase() in setOf("mobile", "home", "work", "main", "fax", "other", "")
                if (std) lines += "TEL;TYPE=${telType(p.type)}:${p.value}"
                else { item++; lines += "item$item.TEL:${p.value}"; lines += "item$item.X-ABLabel:" + esc(p.type) }
            }
            c.emails.forEach { e -> lines += "EMAIL;TYPE=INTERNET" + when (e.type.lowercase()) { "personal", "home" -> ";TYPE=HOME"; "work" -> ";TYPE=WORK"; else -> "" } + ":" + e.value }
            c.addresses.forEach { a -> lines += "ADR;TYPE=" + (if (a.type.equals("work", true)) "WORK" else if (a.type.equals("home", true)) "HOME" else "OTHER") + ":;;" + esc(a.value) + ";;;;" }
            if (c.company.isNotBlank() || c.department.isNotBlank()) lines += "ORG:" + esc(c.company) + (if (c.department.isNotBlank()) ";" + esc(c.department) else "")
            if (c.jobTitle.isNotBlank()) lines += "TITLE:" + esc(c.jobTitle)
            c.birthday?.takeIf { it.valid }?.let { lines += "BDAY:" + it.iso() }
            c.events.filter { it.valid }.forEach { e -> item++; lines += "item$item.X-ABDATE:" + e.iso(); lines += "item$item.X-ABLabel:" + (if (e.type.equals("anniversary", true)) "_\$!<Anniversary>!\$_" else esc(e.type.ifBlank { "Other" })) }
            c.relations.forEach { r -> item++; lines += "item$item.X-ABRELATEDNAMES:" + esc(r.value); lines += "item$item.X-ABLabel:" + esc(r.type) }
            c.websites.forEach { w -> lines += "URL:" + esc(w.value) }
            if (c.notes.isNotBlank()) lines += "NOTE:" + esc(c.notes)
            val cats = c.labels + listOfNotNull("starred".takeIf { c.starred })
            if (cats.isNotEmpty()) lines += "CATEGORIES:" + cats.joinToString(",") { esc(it) }
            c.photo?.let { ph -> lines += "PHOTO;ENCODING=b;TYPE=" + (if (ph.type == "image/png") "PNG" else "JPEG") + ":" + ph.data }
            lines += "END:VCARD"
            lines.forEach { append(fold(it)).append("\r\n") }
        }
    }
}

/** Google's CSV, the one contacts.google.com exports and imports. */
object GoogleCsv {
    private fun q(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun write(list: List<ContactItem>): String {
        val phones = maxOf(1, list.maxOfOrNull { it.phones.size } ?: 0)
        val emails = maxOf(1, list.maxOfOrNull { it.emails.size } ?: 0)
        val addrs = list.maxOfOrNull { it.addresses.size } ?: 0
        val rels = list.maxOfOrNull { it.relations.size } ?: 0
        val sites = list.maxOfOrNull { it.websites.size } ?: 0
        val events = list.maxOfOrNull { it.events.size } ?: 0
        val head = mutableListOf(
            "First Name", "Middle Name", "Last Name", "Phonetic First Name", "Phonetic Middle Name", "Phonetic Last Name", "Name Prefix", "Name Suffix",
            "Nickname", "File As", "Organization Name", "Organization Title", "Organization Department", "Birthday", "Notes", "Photo", "Labels",
        )
        (1..emails).forEach { head += listOf("E-mail $it - Label", "E-mail $it - Value") }
        (1..phones).forEach { head += listOf("Phone $it - Label", "Phone $it - Value") }
        (1..addrs).forEach { head += listOf("Address $it - Label", "Address $it - Formatted") }
        (1..rels).forEach { head += listOf("Relation $it - Label", "Relation $it - Value") }
        (1..sites).forEach { head += listOf("Website $it - Label", "Website $it - Value") }
        (1..events).forEach { head += listOf("Event $it - Label", "Event $it - Value") }
        val rows = list.map { c ->
            val r = mutableListOf(
                c.first, c.middle, c.last, c.phoneticFirst, "", c.phoneticLast, c.prefix, c.suffix, c.nickname, "", c.company, c.jobTitle, c.department,
                c.birthday?.takeIf { it.valid }?.iso().orEmpty(), c.notes, "",
                (c.labels + "* myContacts" + listOfNotNull("* starred".takeIf { c.starred })).joinToString(" ::: "),
            )
            (0 until emails).forEach { i -> val e = c.emails.getOrNull(i); r += listOf(e?.type.orEmpty().let { if (it == "Personal") "Home" else it }, e?.value.orEmpty()) }
            (0 until phones).forEach { i -> val p = c.phones.getOrNull(i); r += listOf(p?.type.orEmpty(), p?.value.orEmpty()) }
            (0 until addrs).forEach { i -> val a = c.addresses.getOrNull(i); r += listOf(a?.type.orEmpty(), a?.value.orEmpty()) }
            (0 until rels).forEach { i -> val a = c.relations.getOrNull(i); r += listOf(a?.type.orEmpty(), a?.value.orEmpty()) }
            (0 until sites).forEach { i -> val a = c.websites.getOrNull(i); r += listOf(a?.type.orEmpty(), a?.value.orEmpty()) }
            (0 until events).forEach { i -> val a = c.events.getOrNull(i); r += listOf(a?.type.orEmpty(), a?.iso().orEmpty()) }
            r.joinToString(",") { q(it) }
        }
        return (listOf(head.joinToString(",") { q(it) }) + rows).joinToString("\r\n") + "\r\n"
    }
}
