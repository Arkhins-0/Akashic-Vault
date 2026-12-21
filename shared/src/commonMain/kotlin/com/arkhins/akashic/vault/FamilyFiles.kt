@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.arkhins.akashic.vault

import com.arkhins.akashic.platform.Crypto
import com.arkhins.akashic.platform.Unpack
import com.arkhins.akashic.platform.wipe
import kotlin.io.encoding.Base64
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The family tree in and out as files other programs and other copies of Akashic read: a zip with the GEDCOM and
 * its pictures (GEDZIP), Akashic's own password-locked family file, a spreadsheet (CSV), and the family written
 * in the phone's contacts. Also what an import would change ([preview]) and the folding of it into the tree ([merge]).
 */
object FamilyFiles {
    // ---- zip ----

    private class Buf {
        var a = ByteArray(1024)
        var n = 0
        private fun grow(k: Int) { if (n + k > a.size) a = a.copyOf(maxOf(a.size * 2, n + k)) }
        fun byte(v: Int) { grow(1); a[n++] = v.toByte() }
        fun u16(v: Int) { byte(v and 0xFF); byte((v shr 8) and 0xFF) }
        fun u32(v: Long) { u16((v and 0xFFFF).toInt()); u16(((v shr 16) and 0xFFFF).toInt()) }
        fun bytes(b: ByteArray) { grow(b.size); b.copyInto(a, n); n += b.size }
        fun out(): ByteArray = a.copyOf(n)
    }

    private val CRC_TABLE = IntArray(256) { i ->
        var c = i
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor -306674912 else c ushr 1 }
        c
    }

    /** The CRC-32 of [b], as a zip file keeps it. */
    private fun crc32(b: ByteArray): Long {
        var c = -1
        for (x in b) c = CRC_TABLE[(c xor x.toInt()) and 0xFF] xor (c ushr 8)
        return (c xor -1).toLong() and 0xFFFFFFFFL
    }

    /** A zip file of [entries] (name and bytes), stored without squeezing: the pictures are JPEGs already. */
    fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = Buf()
        class Done(val name: ByteArray, val crc: Long, val size: Int, val at: Int)
        val done = mutableListOf<Done>()
        for ((name, data) in entries) {
            val nb = name.encodeToByteArray()
            val crc = crc32(data)
            done += Done(nb, crc, data.size, out.n)
            out.u32(0x04034b50L); out.u16(20); out.u16(0x0800); out.u16(0); out.u16(0); out.u16(0x21)
            out.u32(crc); out.u32(data.size.toLong()); out.u32(data.size.toLong()); out.u16(nb.size); out.u16(0)
            out.bytes(nb); out.bytes(data)
        }
        val start = out.n
        for (d in done) {
            out.u32(0x02014b50L); out.u16(20); out.u16(20); out.u16(0x0800); out.u16(0); out.u16(0); out.u16(0x21)
            out.u32(d.crc); out.u32(d.size.toLong()); out.u32(d.size.toLong()); out.u16(d.name.size)
            out.u16(0); out.u16(0); out.u16(0); out.u16(0); out.u32(0); out.u32(d.at.toLong())
            out.bytes(d.name)
        }
        val size = out.n - start
        out.u32(0x06054b50L); out.u16(0); out.u16(0); out.u16(done.size); out.u16(done.size)
        out.u32(size.toLong()); out.u32(start.toLong()); out.u16(0)
        return out.out()
    }

    private fun u16(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, o: Int): Long = u16(b, o).toLong() or (u16(b, o + 2).toLong() shl 16)

    private const val MOST_BYTES = 200_000_000L

    /** The files in a zip, by name (stored or deflated); null when [bytes] isn't a zip file or is damaged. Never throws. */
    fun unzip(bytes: ByteArray): Map<String, ByteArray>? = runCatching { readZip(bytes) }.getOrNull()

    private fun readZip(b: ByteArray): Map<String, ByteArray>? {
        if (b.size < 22) return null
        var end = -1
        for (i in b.size - 22 downTo maxOf(0, b.size - 22 - 65535)) if (u32(b, i) == 0x06054b50L) { end = i; break }
        if (end < 0) return null
        val count = u16(b, end + 10)
        var p = u32(b, end + 16).toInt()
        val out = linkedMapOf<String, ByteArray>()
        var total = 0L
        repeat(count) {
            if (u32(b, p) != 0x02014b50L) return null
            val flags = u16(b, p + 8)
            val method = u16(b, p + 10)
            val csize = u32(b, p + 20)
            val usize = u32(b, p + 24)
            val nl = u16(b, p + 28)
            val el = u16(b, p + 30)
            val cl = u16(b, p + 32)
            val local = u32(b, p + 42)
            val name = b.decodeToString(p + 46, p + 46 + nl)
            p += 46 + nl + el + cl
            if (flags and 1 != 0 || csize > MOST_BYTES || usize > MOST_BYTES || local >= b.size) return null
            total += usize
            if (total > MOST_BYTES) return null
            val at = local.toInt()
            if (u32(b, at) != 0x04034b50L) return null
            val start = at + 30 + u16(b, at + 26) + u16(b, at + 28)
            val data = b.copyOfRange(start, start + csize.toInt())
            val plain = when (method) {
                0 -> data
                8 -> Unpack.inflate(data) ?: return null
                else -> return null
            }
            if (plain.size.toLong() != usize) return null
            if (!name.endsWith("/")) out[name] = plain
        }
        return out
    }

    // ---- GEDZIP ----

    private fun extOf(type: String, name: String): String = when {
        type.contains("png") || name.lowercase().endsWith(".png") -> "png"
        type.contains("gif") || name.lowercase().endsWith(".gif") -> "gif"
        type.contains("webp") || name.lowercase().endsWith(".webp") -> "webp"
        else -> "jpg"
    }

    private fun mimeOf(path: String): String? = when (path.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        else -> null
    }

    /**
     * A GEDZIP: "gedcom.ged" for the family (not friends' copies in a second tree) and each person's pictures under
     * "media/<id>-<n>.jpg", the file the GEDCOM's OBJE lines point at.
     */
    fun gedzip(people: List<FamilyPerson>): ByteArray {
        val own = people.filter { it.kin && it.sameAs.isEmpty() }
        val files = mutableListOf<Pair<String, ByteArray>>()
        val media = mutableMapOf<String, List<Pair<String, String>>>()
        for (p in own) {
            val refs = mutableListOf<Pair<String, String>>()
            for (photo in p.photos) {
                val data = runCatching { Base64.Default.decode(photo.image.data) }.getOrNull() ?: continue
                val path = "media/${p.id}-${refs.size + 1}.${extOf(photo.image.type, photo.image.name)}"
                files += path to data
                refs += path to photo.caption
            }
            if (refs.isNotEmpty()) media[p.id] = refs
        }
        val text = Gedcom.write(own, media)
        return zip(listOf("gedcom.ged" to text.encodeToByteArray()) + files)
    }

    /** The people in a GEDZIP, pictures back on them; null when it isn't one or has no GEDCOM in it. */
    fun readGedzip(bytes: ByteArray, newId: () -> String, now: Long): Gedcom.Read? {
        val files = unzip(bytes) ?: return null
        val ged = files.entries.firstOrNull { it.key.equals("gedcom.ged", true) } ?: files.entries.firstOrNull { it.key.lowercase().endsWith(".ged") } ?: return null
        val read = runCatching { Gedcom.read(ged.value.decodeToString(), newId, now) }.getOrNull() ?: return null
        fun clean(path: String) = path.replace('\\', '/').removePrefix("./").trimStart('/')
        val byPath = files.mapKeys { clean(it.key) }
        val byLower = byPath.mapKeys { it.key.lowercase() }
        val people = read.people.map { p ->
            val photos = read.media[p.id].orEmpty().mapNotNull { (path, caption) ->
                val key = clean(path)
                val data = byPath[key] ?: byLower[key.lowercase()] ?: return@mapNotNull null
                val type = mimeOf(key) ?: return@mapNotNull null
                FamilyPhoto(id = newId(), image = Attachment(name = key.substringAfterLast('/'), type = type, data = Base64.Default.encode(data), addedAt = now), caption = caption)
            }
            if (photos.isEmpty()) p else p.copy(photos = p.photos + photos)
        }
        return Gedcom.Read(people, read.skipped)
    }

    // ---- Akashic family file ----

    private val MAGIC = "AKFAM1".encodeToByteArray()
    private const val SALT = 16
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val list = ListSerializer(FamilyPerson.serializer())

    /** Whether [bytes] begin like one of Akashic's own family files (it may still be damaged or need a password). */
    fun isFamilyFile(bytes: ByteArray): Boolean =
        bytes.size > MAGIC.size + SALT && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    /** Everyone in [people], copies and friends too, locked with [password]. */
    fun seal(people: List<FamilyPerson>, password: String): ByteArray {
        val salt = Crypto.randomBytes(SALT)
        val key = Crypto.argon2id(password.encodeToByteArray(), salt, 65536, 3, 1)
        try {
            val sealed = Crypto.seal(key, json.encodeToString(list, people).encodeToByteArray(), MAGIC)
            return MAGIC + salt + sealed
        } finally { key.wipe() }
    }

    /** The people in a family file; null for a wrong password, a damaged file, or one that isn't a family file. */
    fun open(bytes: ByteArray, password: String): List<FamilyPerson>? {
        if (!isFamilyFile(bytes)) return null
        return runCatching {
            val salt = bytes.copyOfRange(MAGIC.size, MAGIC.size + SALT)
            val key = Crypto.argon2id(password.encodeToByteArray(), salt, 65536, 3, 1)
            try {
                val plain = Crypto.open(key, bytes.copyOfRange(MAGIC.size + SALT, bytes.size), MAGIC)
                json.decodeFromString(list, plain.decodeToString())
            } finally { key.wipe() }
        }.getOrNull()
    }

    // ---- CSV ----

    private fun cell(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** "14/8/1968", "8/1968", "1968", "14/8" or "". */
    private fun day(d: FamilyDate): String = when {
        d.year > 0 && d.month in 1..12 && d.day in 1..31 -> "${d.day}/${d.month}/${d.year}"
        d.year > 0 && d.month in 1..12 -> "${d.month}/${d.year}"
        d.year > 0 -> "${d.year}"
        d.month in 1..12 && d.day in 1..31 -> "${d.day}/${d.month}"
        else -> ""
    }

    /**
     * A spreadsheet of the family: one row per person who is family and not a copy of someone in another tree
     * (and not a "?"), parents and husbands and wives by name. [relationOf] gives the words for how someone is
     * related to you, by id.
     */
    fun csv(people: List<FamilyPerson>, relationOf: (String) -> String): String {
        val index = Family.Joined(people).index
        val sb = StringBuilder("Name,Gender,Born,Died,Relation,Father,Mother,Spouses,Tags,Notes\r\n")
        for (p in people) {
            if (!p.kin || p.sameAs.isNotEmpty() || !p.known) continue
            val q = index.byId[p.id] ?: p
            val parents = index.parents(q)
            val father = parents.firstOrNull { it.gender == "m" } ?: parents.firstOrNull { it.gender != "f" }
            val mother = parents.firstOrNull { it.gender == "f" } ?: parents.firstOrNull { it !== father }
            val cols = listOf(
                p.name.trim(),
                when (p.gender) { "m" -> "Male"; "f" -> "Female"; "t" -> "Trans"; else -> "" },
                day(p.born),
                if (p.died) day(p.diedOn).ifEmpty { "Yes" } else "",
                relationOf(p.id),
                father?.name?.trim().orEmpty(),
                mother?.name?.trim().orEmpty(),
                index.spousesOf(q.id).filter { it.known }.joinToString("; ") { it.name.trim() },
                p.tags.joinToString("; "),
                p.notes.trim(),
            )
            sb.append(cols.joinToString(",") { cell(it) }).append("\r\n")
        }
        return sb.toString()
    }

    // ---- contacts ----

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    private enum class Kin { PARENT, SPOUSE, SIBLING, CHILD }

    /** What a contact's relation word means: who they are to the contact, and the gender the word gives them. */
    private val WORDS: Map<String, Pair<Kin, String>> = mapOf(
        "mother" to (Kin.PARENT to "f"), "father" to (Kin.PARENT to "m"), "parent" to (Kin.PARENT to ""),
        "spouse" to (Kin.SPOUSE to ""), "husband" to (Kin.SPOUSE to "m"), "wife" to (Kin.SPOUSE to "f"), "partner" to (Kin.SPOUSE to ""),
        "brother" to (Kin.SIBLING to "m"), "sister" to (Kin.SIBLING to "f"), "sibling" to (Kin.SIBLING to ""),
        "child" to (Kin.CHILD to ""), "son" to (Kin.CHILD to "m"), "daughter" to (Kin.CHILD to "f"),
    )

    /**
     * The family the contacts' relations say ("Mother: ZZ Mina"), tied as [FamilyEdits.add] would. Someone already in
     * [existing] (same contact, else same name) is used as they are. The people are the NEW ones, with ties to
     * existing people by their existing ids, plus any existing person who gained a tie (their parents or spouses
     * changed): hand the lot to [preview] and [merge], which match those back to the tree by contact or name.
     */
    fun fromContacts(contacts: List<ContactItem>, existing: List<FamilyPerson>, newId: () -> String, now: Long): Gedcom.Read {
        val before = existing.associateBy { it.id }
        var all = existing
        fun find(contactId: String, name: String): FamilyPerson? {
            val key = norm(name)
            return all.firstOrNull { it.kin && it.sameAs.isEmpty() && it.known && ((contactId.isNotEmpty() && it.contactId == contactId) || (key.isNotEmpty() && norm(it.name) == key)) }
        }
        fun born(c: ContactItem?): FamilyDate = c?.birthday?.takeIf { it.valid }?.let { FamilyDate(it.year, it.month, it.day) } ?: FamilyDate()
        fun put(p: FamilyPerson, how: FamilyEdits.How, base: String?): FamilyPerson? {
            val next = try { FamilyEdits.add(all, p, how, base, newId = newId, now = now) } catch (_: FamilyEdits.Refused) { return null }
            all = next
            return next.firstOrNull { it.id == p.id }
        }
        fun change(id: String, f: (FamilyPerson) -> FamilyPerson) { all = all.map { if (it.id == id) f(it) else it } }

        for (c in contacts) {
            val rels = c.relations.mapNotNull { r -> WORDS[r.type.trim().lowercase()]?.takeIf { r.value.isNotBlank() }?.let { r to it } }
            if (rels.isEmpty()) continue
            val subject = find(c.id, c.name) ?: put(FamilyPerson(id = newId(), name = c.name, contactId = c.id, born = born(c), createdAt = now, updatedAt = now), FamilyEdits.How.ALONE, null) ?: continue
            for ((r, word) in rels) {
                val (kin, gender) = word
                val s = all.firstOrNull { it.id == subject.id } ?: continue
                val other = contacts.firstOrNull { it.id != c.id && norm(it.name) == norm(r.value) }
                val there = find(other?.id.orEmpty(), r.value)
                if (there == null) {
                    val fresh = FamilyPerson(id = newId(), name = r.value.trim(), gender = gender, contactId = other?.id.orEmpty(), born = born(other), createdAt = now, updatedAt = now)
                    put(fresh, when (kin) { Kin.PARENT -> FamilyEdits.How.PARENT; Kin.SPOUSE -> FamilyEdits.How.SPOUSE; Kin.SIBLING -> FamilyEdits.How.SIBLING; Kin.CHILD -> FamilyEdits.How.CHILD }, s.id)
                    continue
                }
                if (there.id == s.id) continue
                when (kin) {
                    Kin.PARENT -> if (there.id !in s.parents && s.parents.size < 2) change(s.id) { it.copy(parents = it.parents + there.id) }
                    Kin.CHILD -> if (s.id !in there.parents && there.parents.size < 2) change(there.id) { it.copy(parents = it.parents + s.id) }
                    Kin.SPOUSE -> if (there.id !in s.spouses && s.id !in there.spouses) change(s.id) { it.copy(spouses = it.spouses + there.id) }
                    Kin.SIBLING -> when {
                        s.parents.isNotEmpty() && there.parents.isEmpty() -> change(there.id) { it.copy(parents = s.parents) }
                        there.parents.isNotEmpty() && s.parents.isEmpty() -> change(s.id) { it.copy(parents = there.parents) }
                        s.parents.isEmpty() && there.parents.isEmpty() -> {
                            val holder = FamilyPerson(id = newId(), known = false, createdAt = now, updatedAt = now)
                            all = all.map { if (it.id == s.id || it.id == there.id) it.copy(parents = listOf(holder.id)) else it } + holder
                        }
                    }
                }
            }
        }
        all = FamilyEdits.tidy(all, null, newId, now)
        val out = all.filter { p -> before[p.id].let { was -> was == null || was.parents != p.parents || was.spouses != p.spouses } }
        return Gedcom.Read(out, 0)
    }

    // ---- preview and merge ----

    /** What an import brings: the people it holds. */
    class Incoming(val people: List<FamilyPerson>)

    /** One thing said differently: [field] is "name", "gender", "born", "died" or "notes". */
    data class Diff(val field: String, val mine: String, val theirs: String)

    /**
     * [fresh]: people not in the tree yet. [same]: people already there, said the same way (mine, theirs).
     * [differs]: people already there, said differently (mine, theirs, what differs).
     */
    class Preview(
        val fresh: List<FamilyPerson>,
        val same: List<Pair<FamilyPerson, FamilyPerson>>,
        val differs: List<Triple<FamilyPerson, FamilyPerson, List<Diff>>>,
    )

    /** Each of [theirs] with the one of [mine] they are (by contact, else by name with gender and birth year agreeing), or null. One to one. */
    private fun pairs(mine: List<FamilyPerson>, theirs: List<FamilyPerson>): List<Pair<FamilyPerson, FamilyPerson?>> {
        val pool = mine.filter { it.sameAs.isEmpty() && it.known }.toMutableList()
        return theirs.map { t ->
            if (t.sameAs.isNotEmpty() || !t.known) return@map t to null
            val key = norm(t.name)
            val hit = pool.firstOrNull { it.kin == t.kin && t.contactId.isNotEmpty() && it.contactId == t.contactId }
                ?: pool.firstOrNull {
                    it.kin == t.kin && key.isNotEmpty() && norm(it.name) == key &&
                        (it.gender.isEmpty() || t.gender.isEmpty() || it.gender == t.gender) &&
                        (it.born.year <= 0 || t.born.year <= 0 || it.born.year == t.born.year)
                }
            if (hit != null) pool.remove(hit)
            t to hit
        }
    }

    private fun genderWord(g: String) = when (g) { "m" -> "Male"; "f" -> "Female"; "t" -> "Trans"; else -> "" }
    private fun diedWord(p: FamilyPerson) = if (!p.died) "" else p.diedOn.show().ifEmpty { "Yes" }

    private fun diffs(m: FamilyPerson, t: FamilyPerson): List<Diff> = listOfNotNull(
        Diff("name", m.name.trim(), t.name.trim()),
        Diff("gender", genderWord(m.gender), genderWord(t.gender)),
        Diff("born", m.born.show(), t.born.show()),
        Diff("died", diedWord(m), diedWord(t)),
        Diff("notes", m.notes.trim(), t.notes.trim()),
    ).filter { it.mine != it.theirs }

    /** What bringing [theirs] into [mine] would do: who's new, who's already there the same, who's there said differently. */
    fun preview(mine: List<FamilyPerson>, theirs: List<FamilyPerson>): Preview {
        val fresh = mutableListOf<FamilyPerson>()
        val same = mutableListOf<Pair<FamilyPerson, FamilyPerson>>()
        val differs = mutableListOf<Triple<FamilyPerson, FamilyPerson, List<Diff>>>()
        for ((t, m) in pairs(mine, theirs)) {
            if (m == null) { if (t.known && t.sameAs.isEmpty()) fresh += t; continue }
            val d = diffs(m, t)
            if (d.isEmpty()) same += m to t else differs += Triple(m, t, d)
        }
        return Preview(fresh, same, differs)
    }

    /**
     * [theirs] folded into [mine]. Someone already there keeps what [mine] says, except the fields in [keepTheirs]
     * (their id in [mine] and the field, as in [Diff]); what [mine] has blank is filled from [theirs], and photos
     * come across when [mine] has none. Everyone else is added, their ties to the people matched pointing at
     * the ones already there. Put in order by [FamilyEdits.tidy]. Whoever is "you" in [theirs] stays so only
     * if [mine] has no "you".
     */
    fun merge(
        mine: List<FamilyPerson>, theirs: List<FamilyPerson>, keepTheirs: Set<Pair<String, String>>,
        newId: () -> String, now: Long,
    ): List<FamilyPerson> {
        val pr = pairs(mine, theirs)
        val taken = mine.map { it.id }.toMutableSet()
        val idMap = mutableMapOf<String, String>()
        for ((t, m) in pr) idMap[t.id] = m?.id ?: if (t.id.isNotBlank() && taken.add(t.id)) t.id else newId().also { taken += it }
        fun at(id: String) = idMap[id] ?: id
        fun remap(t: FamilyPerson) = t.copy(
            parents = t.parents.map(::at).distinct(), spouses = t.spouses.map(::at).distinct(), tieOf = at(t.tieOf), sameAs = at(t.sameAs),
            tree = at(t.tree), livesWith = at(t.livesWith), marriages = t.marriages.map { it.copy(with = at(it.with)) },
        )
        val hasMe = mine.any { it.me }
        val partner = pr.filter { it.second != null }.associate { it.second!!.id to it.first }

        fun fold(m: FamilyPerson, theirsRaw: FamilyPerson): FamilyPerson {
            val t = remap(theirsRaw)
            fun keep(f: String) = (m.id to f) in keepTheirs
            var r = m
            if (keep("name")) r = r.copy(name = t.name) else if (r.name.isBlank()) r = r.copy(name = t.name)
            r = r.copy(known = r.known || t.known)
            if (keep("gender")) r = r.copy(gender = t.gender) else if (r.gender.isEmpty()) r = r.copy(gender = t.gender)
            if (keep("born") || !m.born.known) r = r.copy(born = t.born, bornAbout = t.bornAbout)
            if (keep("died")) r = r.copy(died = t.died, diedOn = t.diedOn)
            else if (m.died && !m.diedOn.known && t.diedOn.known) r = r.copy(diedOn = t.diedOn)
            if (keep("notes")) r = r.copy(notes = t.notes) else if (r.notes.isBlank()) r = r.copy(notes = t.notes)
            r = r.copy(
                contactId = r.contactId.ifBlank { t.contactId }, relationEn = r.relationEn.ifBlank { t.relationEn }, relationTa = r.relationTa.ifBlank { t.relationTa },
                photos = if (r.photos.isEmpty()) t.photos else r.photos, tags = (r.tags + t.tags).distinct(), skip = (r.skip + t.skip).distinct(),
                me = m.me || (!hasMe && t.me),
            )
            val parents = when {
                m.parents.isEmpty() -> t.parents.filter { it != m.id }
                m.parents.size == 1 && m.parents[0] in t.parents -> (m.parents + t.parents).distinct().filter { it != m.id }.take(2)
                else -> m.parents
            }
            r = r.copy(
                parents = parents, spouses = (m.spouses + t.spouses).distinct().filter { it != m.id },
                marriages = (m.marriages + t.marriages).distinctBy { it.with }.filter { it.with != m.id },
            )
            return if (r != m) r.copy(updatedAt = now) else m
        }

        val updated = mine.map { m -> partner[m.id]?.let { fold(m, it) } ?: m }
        val added = pr.filter { it.second == null }.map { (t, _) -> remap(t).copy(id = idMap.getValue(t.id), me = t.me && !hasMe) }
        return FamilyEdits.tidy(updated + added, null, newId, now)
    }
}
