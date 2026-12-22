package com.arkhins.akashic.engine

import com.arkhins.akashic.platform.localNow
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.vault.Family
import com.arkhins.akashic.vault.FamilyDate
import com.arkhins.akashic.vault.FamilyEdits
import com.arkhins.akashic.vault.FamilyLayout
import com.arkhins.akashic.vault.FamilyPerson
import com.arkhins.akashic.vault.Marriage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Yggdrasil for the C# app: the family map already laid out (every card's place and every line as a
 * path, the same ones the phone draws), a person's page, and the changes someone can make to the tree.
 */
internal object Tree {
    /** The tree as it was before the last change, for Undo. */
    private var before: List<FamilyPerson>? = null

    private fun today(): IntArray = localNow().let { intArrayOf(it[0], it[1], it[2]) }
    private fun n(v: Float): Double = Math.round(v * 10f) / 10.0
    private fun JsonObject.flag(k: String): Boolean? = (this[k] as? JsonPrimitive)?.booleanOrNull

    private fun tamil(state: AppState) = state.settings.state.value.familyWords == "ta"

    fun map(state: AppState): JsonObject {
        val people = Family.withTwins(state.vault.family.value)
        // Friends and partners stand beside the tree, never in its rows.
        val kin = people.filter { it.kin }
        if (kin.isEmpty()) return buildJsonObject { put("empty", true) }
        val map = FamilyLayout.layTrees(kin)
        val index = Family.Index(kin)
        val line = Family.myLine(index)
        val joined = Family.Joined(people)
        val rels = people.associate { it.id to runCatching { joined.relation(it.id) }.getOrNull() }
        val today = today()
        val ta = tamil(state)
        val cell = FamilyLayout.CELL
        val photo = FamilyLayout.PHOTO
        val grey = StringBuilder(); val mine = StringBuilder(); val faint = StringBuilder()
        val marks = mutableListOf<JsonObject>()
        val dots = mutableListOf<JsonObject>()
        val wed = mutableListOf<JsonObject>()
        fun mark(m: Marriage, x: Float, y: Float) {
            marks += buildJsonObject {
                put("x", n(x)); put("y", n(y)); put("ended", m.ended)
                put("title", (if (m.ended) "Divorced" else "Separated") + if (m.years.isNotEmpty()) " · " + m.years else "")
            }
        }
        for ((a, b) in map.couples) {
            val sa = map.spots[a] ?: continue
            val sb = map.spots[b] ?: continue
            // Side by side only: every other marriage has a line that goes round, below.
            if (!FamilyLayout.beside(sa, sb)) continue
            (if (a in line && b in line) mine else grey).append("M${n(sa.x + cell / 2 + photo / 2 + 6)} ${n(sa.y + photo / 2)}H${n(sb.x + cell / 2 - photo / 2 - 6)}")
            val m = index.marriage(a, b)
            if (m.apart) mark(m, (sa.x + sb.x) / 2 + cell / 2, sa.y + photo / 2)
        }
        for (w in map.wires) {
            val m = index.marriage(w.a, w.b)
            wed += buildJsonObject { put("d", FamilyLayout.svg(w.points, w.hops)); put("mine", w.a in line && w.b in line); put("ended", m.ended) }
            if (m.apart) mark(m, w.mark.first, w.mark.second)
        }
        for (bus in map.buses) {
            val ps = bus.parents.mapNotNull { id -> map.spots[id]?.let { id to it } }
            val kids = bus.kids.mapNotNull { id -> map.spots[id]?.let { id to it } }
            if (ps.isEmpty() || kids.isEmpty()) continue
            val parentsMine = ps.any { it.first in line }
            val trunks = FamilyLayout.trunks(bus, map.spots)
            for (from in trunks) for ((id, s) in kids) {
                val d = FamilyLayout.svg(FamilyLayout.drop(bus, from, id, s))
                grey.append(d)
                if (parentsMine && id in line) mine.append(d)
            }
            for ((kid, parent) in bus.away) {
                val k = map.spots[kid] ?: continue
                val a = map.spots[parent] ?: continue
                faint.append(FamilyLayout.svg(FamilyLayout.drop(bus.copy(via = emptyMap()), (a.x + cell / 2) to (a.y + photo + 52), kid, k)))
            }
            if (trunks.isNotEmpty() && FamilyLayout.dotted(bus, map.spots)) dots += buildJsonObject {
                put("x", n(trunks[0].first)); put("y", n(trunks[0].second)); put("mine", parentsMine && kids.any { it.first in line })
            }
        }
        fun order(p: FamilyPerson): String? =
            if (p.birthOrder > 0 && p.parents.isNotEmpty()) Family.ordinal(p.birthOrder) + " " + when (p.gender) { "m" -> "son"; "f" -> "daughter"; else -> "child" } else null
        val trees = Family.trees(kin)
        return buildJsonObject {
            put("empty", false)
            put("w", n(map.width)); put("h", n(map.height)); put("cell", n(cell)); put("photo", n(photo))
            put("me", kin.firstOrNull { it.me }?.id.orEmpty())
            put("nodes", buildJsonArray {
                for ((id, s) in map.spots) {
                    val p = index.byId[id] ?: continue
                    val above = order(p)?.takeIf { p.parents.any { it in map.spots } } ?: Family.marriageTag(index, p) ?: order(p)
                    add(buildJsonObject {
                        put("id", id); put("x", n(s.x)); put("y", n(s.y)); put("name", p.shown); put("known", p.known); put("me", p.me)
                        put("line", id in line); put("gender", p.gender); put("above", above.orEmpty())
                        put("age", Family.tag(p, today).removeSuffix(Family.genderLetter(p.gender)))
                        put("rel", Family.words(p, rels[id], ta)); put("died", p.died)
                        put("photo", p.mapPhoto != null); put("stamp", p.updatedAt); put("tree", p.tree)
                    })
                }
            })
            put("grey", grey.toString()); put("mine", mine.toString()); put("faint", faint.toString())
            put("wed", JsonArray(wed)); put("dots", JsonArray(dots)); put("marks", JsonArray(marks))
            put("labels", buildJsonArray {
                if (trees.size >= 2) for (t in trees) {
                    val a = map.areas[t] ?: continue
                    val name = if (t.isEmpty()) "Your family" else (index.byId[t]?.shown ?: "Another") + "'s family"
                    add(buildJsonObject { put("tree", t); put("name", name); put("x", n(a.x0 + FamilyLayout.PAD)); put("y", n(a.y0 - FamilyLayout.TAG - 34)) })
                }
            })
            put("ties", JsonArray(people.filter { !it.kin }.map { p ->
                buildJsonObject { put("id", p.id); put("name", p.shown); put("tie", p.tie); put("of", people.firstOrNull { it.id == p.tieOf }?.shown.orEmpty()) }
            }))
        }
    }

    /** The photo the map shows for someone, whole, and the square of it to show. */
    fun face(state: AppState, id: String): JsonElement {
        val p = Family.withTwins(state.vault.family.value).firstOrNull { it.id == id } ?: return JsonNull
        val ph = p.mapPhoto ?: return JsonNull
        return buildJsonObject {
            put("data", ph.image.data); put("type", ph.image.type)
            ph.square?.let { q -> put("left", q.left); put("top", q.top); put("side", q.side) }
        }
    }

    fun person(state: AppState, id: String): JsonElement {
        val saved = state.vault.family.value
        val people = Family.withTwins(saved)
        val p = people.firstOrNull { it.id == id } ?: return JsonNull
        val index = Family.Index(people)
        val today = today()
        val rel = runCatching { Family.Joined(people).relation(id) }.getOrNull()
        val facts = mutableListOf<String>()
        if (p.born.known) facts += if (p.bornAbout) "Born about ${p.born.year}" else "Born ${p.born.show()}"
        Family.age(p, today)?.let { facts += (if (p.died) "Lived $it years" else (if (p.bornAbout) "About " else "") + "$it years old") }
        if (p.died) facts += "Passed away" + p.diedOn.show().let { if (it.isNotBlank()) " $it" else "" }
        Family.childLine(index, p).takeIf { it.isNotBlank() }?.let { facts += it }
        val removal = FamilyEdits.removal(saved, id)
        val clears = removal is FamilyEdits.Removal.BecomesUnknown
        return buildJsonObject {
            put("id", p.id); put("name", p.name); put("shown", p.shown); put("known", p.known); put("gender", p.gender); put("me", p.me)
            put("born", p.born.show()); put("bornAbout", p.bornAbout); put("died", p.died); put("diedOn", p.diedOn.show()); put("notes", p.notes)
            put("rel", Family.words(p, rel, tamil(state)))
            put("way", (if (tamil(state)) rel?.pathTa else rel?.pathEn).orEmpty())
            put("facts", JsonArray(facts.map(::JsonPrimitive)))
            put("kin", p.kin); put("tie", p.tie)
            put("parents", p.parents.size)
            put("photo", p.mapPhoto != null); put("stamp", p.updatedAt)
            put("links", links(saved, id))
            put("spouses", JsonArray(index.spousesOf(id).map { s ->
                val m = index.marriage(id, s.id)
                buildJsonObject { put("id", s.id); put("name", s.shown); put("state", m.state); put("years", m.years) }
            }))
            put("removal", buildJsonObject {
                put("holds", removal is FamilyEdits.Removal.Holds)
                put("title", if (clears) "Clear ${p.shown}?" else "Take ${p.shown} out?")
                put("confirm", if (clears) "Clear" else "Take out")
                put("body", when {
                    removal is FamilyEdits.Removal.Holds -> "${removal.children} children are brothers and sisters through this place. Give them a parent first, or take them out."
                    clears -> "They have children, so their place stays as a \"?\" and the children stay together. Their name, photos and notes go."
                    removal is FamilyEdits.Removal.Goes && removal.closes -> "The ones born after them move up a place."
                    else -> "They're removed from the tree."
                })
            })
        }
    }

    private fun links(saved: List<FamilyPerson>, id: String): JsonArray = JsonArray(FamilyEdits.links(saved, id).map { (q, how) ->
        buildJsonObject { put("id", q.id); put("name", q.shown); put("link", how.name) }
    })

    /** People by name, to marry someone already in the tree to [of]: who they are to you, and to [of] when close. */
    fun find(state: AppState, q: String, of: String): JsonArray {
        val people = Family.withTwins(state.vault.family.value).filter { it.kin }
        val t = q.trim().lowercase()
        if (t.isEmpty()) return JsonArray(emptyList())
        val index = Family.Index(people)
        val joined = Family.Joined(people)
        val wed = index.spousesOf(of).map { it.id }.toSet()
        return JsonArray(people.filter { it.known && it.id != of && it.id !in wed && t in it.name.lowercase() }.sortedBy { it.name.lowercase() }.take(12).map { p ->
            buildJsonObject {
                put("id", p.id); put("name", p.shown)
                put("rel", Family.words(p, runCatching { joined.relation(p.id) }.getOrNull(), tamil(state)))
                put("close", Family.closeKin(index, of, p.id).orEmpty())
            }
        })
    }

    private fun date(text: String, label: String): FamilyDate {
        if (text.isBlank()) return FamilyDate()
        val (y, m, d) = Days.read(text) ?: throw IllegalArgumentException("$label isn't a date. Write it like 14 Aug 1968, Aug 1968, 1968 or 14 Aug.")
        return FamilyDate(year = y, month = m, day = d)
    }

    /** Saves the tree [work] makes of it, keeping the one before for Undo. A refusal says why and changes nothing. */
    private fun commit(state: AppState, work: (saved: List<FamilyPerson>, newId: () -> String, now: Long) -> List<FamilyPerson>) {
        val v = state.vault
        val was = v.family.value
        val next = work(was, { v.newFamilyId() }, nowMillis())
        v.setFamily(next)
        before = was
    }

    /** What's said about someone, changed on their page. */
    fun save(state: AppState, p: JsonObject): String {
        val id = p.s("id")
        commit(state) { saved, newId, now ->
            val old = saved.firstOrNull { it.id == id } ?: throw FamilyEdits.Refused("They aren't in the tree any more.")
            val name = p.s("name").trim()
            val died = p.flag("died") ?: old.died
            val person = old.copy(
                known = old.known || name.isNotEmpty(), name = name, gender = p.s("gender").takeIf { it in listOf("", "m", "f", "t") } ?: old.gender,
                born = date(p.s("born"), "Born"), bornAbout = p.flag("bornAbout") ?: old.bornAbout, died = died,
                diedOn = if (died) date(p.s("diedOn"), "Passed away") else FamilyDate(), notes = p.s("notes").trim(), me = p.flag("me") ?: old.me,
            )
            FamilyEdits.change(saved, person, newId = newId, now = now)
        }
        return id
    }

    /**
     * Someone new as [how] of "base" (PARENT, SPOUSE, CHILD, SIBLING, or ALONE for the first), or with "existing"
     * two people already in the tree married. The id of the one added or married.
     */
    fun add(state: AppState, p: JsonObject): String {
        val how = runCatching { FamilyEdits.How.valueOf(p.s("how")) }.getOrElse { throw IllegalArgumentException("No such way to add someone: ${p.s("how")}") }
        val base = p.s("base").ifEmpty { null }
        val existing = p.s("existing")
        if (existing.isNotEmpty()) {
            if (how != FamilyEdits.How.SPOUSE || base == null) throw IllegalArgumentException("Only a husband or wife can be picked from the tree.")
            commit(state) { saved, newId, now -> FamilyEdits.marry(saved, base, existing, shareKids = p.flag("shareKids") ?: true, newId = newId, now = now) }
            return existing
        }
        val id = state.vault.newFamilyId()
        commit(state) { saved, newId, now ->
            val name = p.s("name").trim()
            val person = FamilyPerson(
                id = id, known = name.isNotEmpty() || p.s("gender").isNotEmpty(), name = name, gender = p.s("gender").takeIf { it in listOf("m", "f", "t") }.orEmpty(),
                born = date(p.s("born"), "Born"), me = saved.isEmpty() || p.flag("me") == true,
            )
            FamilyEdits.add(saved, person, how, base, otherParent = p.s("otherParent").ifEmpty { null }, newId = newId, now = now, alone = p.flag("alone") == true)
        }
        return id
    }

    /** "father", "sister", … when [a] and [b] are close family, for asking before they're married; "" when not. */
    fun close(state: AppState, a: String, b: String): String =
        Family.closeKin(Family.Index(Family.withTwins(state.vault.family.value).filter { it.kin }), a, b).orEmpty()

    /** A tie that was never true, undone: both stay in the tree. */
    fun disconnect(state: AppState, a: String, b: String) = commit(state) { saved, newId, now -> FamilyEdits.disconnect(saved, a, b, newId, now) }

    /** Married, living apart or divorced, and the years when known. */
    fun marriage(state: AppState, p: JsonObject) = commit(state) { saved, _, now ->
        val what = p.s("state").takeIf { it in listOf("", Marriage.SEPARATED, Marriage.DIVORCED) } ?: throw IllegalArgumentException("No such state of a marriage: ${p.s("state")}")
        FamilyEdits.setMarriage(saved, p.s("a"), p.s("b"), what, p.s("since").toIntOrNull() ?: 0, p.s("until").toIntOrNull() ?: 0, now)
    }

    fun remove(state: AppState, id: String) = commit(state) { saved, newId, now -> FamilyEdits.remove(saved, id, newId, now) }

    /** [id]'s own family started as a tree beside yours; the id they have in it. */
    fun start(state: AppState, id: String): String {
        var made = ""
        commit(state) { saved, newId, now -> FamilyEdits.startTree(saved, id, newId, now).let { (list, copy) -> made = copy; list } }
        return made
    }

    /** A tree beside another made one with it: whoever stood in both is one person again. */
    fun merge(state: AppState, tree: String, into: String) = commit(state) { saved, newId, now -> FamilyEdits.mergeTree(saved, tree, into, newId, now) }

    /** Puts the tree back as it was before the last change; false when there's nothing to undo. */
    fun undo(state: AppState): Boolean {
        val was = before ?: return false
        state.vault.setFamily(was)
        before = null
        return true
    }
}
