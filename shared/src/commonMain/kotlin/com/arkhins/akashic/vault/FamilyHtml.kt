package com.arkhins.akashic.vault

/**
 * The family tree as one web page that needs nothing else: the map, drawn as it is in the app, and everyone
 * listed under it. It opens in any browser with no connection, and prints from there.
 */
object FamilyHtml {
    /** A person's map photo for the page: the picture as a data address and its size, which the cut needs. */
    class Face(val data: String, val width: Int, val height: Int, val square: PhotoSquare)

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun n(v: Float): String = ((v * 10).toInt() / 10f).toString().removeSuffix(".0")

    private fun gender(g: String) = when (g) { "m" -> "m"; "f" -> "f"; "t" -> "t"; else -> "u" }

    fun page(people: List<FamilyPerson>, faces: Map<String, Face>, today: IntArray, madeOn: String): String {
        val map = FamilyLayout.layTrees(people)
        val index = Family.Index(people)
        val line = Family.myLine(index)
        val joined = Family.Joined(people)
        val rels = people.associate { it.id to runCatching { joined.relation(it.id) }.getOrNull() }
        val cell = FamilyLayout.CELL
        val photo = FamilyLayout.PHOTO
        fun down(x1: Float, y1: Float, lane: Float, x2: Float, y2: Float): String {
            val across = kotlin.math.abs(x2 - x1)
            if (across < 0.5f) return "M${n(x1)} ${n(y1)}V${n(y2)}"
            val r = minOf(12f, across / 2, lane - y1, y2 - lane).coerceAtLeast(0f)
            val way = if (x2 > x1) 1f else -1f
            return "M${n(x1)} ${n(y1)}V${n(lane - r)}Q${n(x1)} ${n(lane)} ${n(x1 + way * r)} ${n(lane)}H${n(x2 - way * r)}Q${n(x2)} ${n(lane)} ${n(x2)} ${n(lane + r)}V${n(y2)}"
        }
        val grey = StringBuilder(); val mine = StringBuilder(); val dots = StringBuilder(); val faint = StringBuilder(); val marks = StringBuilder()
        for ((a, b) in map.couples) {
            val sa = map.spots[a] ?: continue
            val sb = map.spots[b] ?: continue
            val to = if (a in line && b in line) mine else grey
            if (kotlin.math.abs(sb.x - sa.x) <= FamilyLayout.STEP + 1) to.append("M${n(sa.x + cell / 2 + photo / 2 + 6)} ${n(sa.y + photo / 2)}H${n(sb.x + cell / 2 - photo / 2 - 6)}")
            else {
                val top = sa.y - FamilyLayout.TAG - 8
                val xa = sa.x + cell / 2 + photo / 2 - 4
                val xb = sb.x + cell / 2 - photo / 2 + 4
                to.append("M${n(xa)} ${n(sa.y - 5)}V${n(top + 10)}Q${n(xa)} ${n(top)} ${n(xa + 10)} ${n(top)}H${n(xb - 10)}Q${n(xb)} ${n(top)} ${n(xb)} ${n(top + 10)}V${n(sb.y - 5)}")
            }
            // Divorced, or living apart: a small mark on their line.
            val m = index.marriage(a, b)
            if (m.apart) {
                val near = kotlin.math.abs(sb.x - sa.x) <= FamilyLayout.STEP + 1
                val cx = (sa.x + sb.x) / 2 + cell / 2
                val cy = if (near) sa.y + photo / 2 else sa.y - FamilyLayout.TAG - 8
                marks.append("<g class=\"mark\" transform=\"translate(${n(cx)} ${n(cy)})\"><title>${if (m.ended) "Divorced" else "Separated"}${if (m.years.isNotEmpty()) " · " + esc(m.years) else ""}</title><circle r=\"10\"/>")
                marks.append(if (m.ended) "<path class=\"heart\" d=\"M0 5.2C-6.5 0-5.6-4.8-2.6-4.8-1.2-4.8-.4-4 0-3.2.4-4 1.2-4.8 2.6-4.8 5.6-4.8 6.5 0 0 5.2Z\"/><path class=\"crack\" d=\"M.6-3.4-1 -.8 1 .6-.4 3.6\"/>" else "<path class=\"pause\" d=\"M-2.4-3.4V3.4M2.4-3.4V3.4\"/>")
                marks.append("</g>")
            }
        }
        for (bus in map.buses) {
            val ps = bus.parents.mapNotNull { id -> map.spots[id]?.let { id to it } }
            val kids = bus.kids.mapNotNull { id -> map.spots[id]?.let { id to it } }
            if (ps.isEmpty() || kids.isEmpty()) continue
            val parentsMine = ps.any { it.first in line }
            val couple = ps.size == 2 && ps[0].second.row == ps[1].second.row && kotlin.math.abs(ps[0].second.x - ps[1].second.x) <= FamilyLayout.STEP + 1
            val trunks = if (couple) listOf(ps.map { it.second.x + cell / 2 }.average().toFloat() to ps[0].second.y + photo / 2)
            else ps.map { (_, s) -> (s.x + cell / 2) to (s.y + photo + 52) }
            for ((tx, ty) in trunks) for ((id, s) in kids) {
                val d = down(tx, ty, bus.laneY, s.x + cell / 2, s.y - 5)
                grey.append(d)
                if (parentsMine && id in line) mine.append(d)
            }
            for ((kid, parent) in bus.away) {
                val k = map.spots[kid] ?: continue
                val a = map.spots[parent] ?: continue
                faint.append(down(a.x + cell / 2, a.y + photo + 52, bus.laneY, k.x + cell / 2, k.y - 5))
            }
            if (couple) dots.append("<circle cx=\"${n(trunks[0].first)}\" cy=\"${n(trunks[0].second)}\" r=\"3.5\" class=\"${if (parentsMine && kids.any { it.first in line }) "mine" else "dot"}\"/>")
        }
        fun order(p: FamilyPerson): String? =
            if (p.birthOrder > 0 && p.parents.isNotEmpty()) Family.ordinal(p.birthOrder) + " " + when (p.gender) { "m" -> "son"; "f" -> "daughter"; else -> "child" } else null
        fun face(p: FamilyPerson, size: Int): String {
            val f = faces[p.id]
            return when {
                f != null -> {
                    val short = minOf(f.width, f.height).coerceAtLeast(1)
                    val side = (f.square.side * short).coerceIn(1f, short.toFloat())
                    val k = size / side
                    "<span class=\"face\" style=\"width:${size}px;height:${size}px;background-image:url(${f.data});background-size:${n(f.width * k)}px ${n(f.height * k)}px;background-position:-${n(f.square.left * f.width * k)}px -${n(f.square.top * f.height * k)}px\"></span>"
                }
                !p.known -> "<span class=\"face unknown\" style=\"width:${size}px;height:${size}px;font-size:${size * 2 / 5}px\">?</span>"
                else -> "<span class=\"face none ${gender(p.gender)}\" style=\"width:${size}px;height:${size}px\"><svg viewBox=\"0 0 24 24\" width=\"${size * 3 / 5}\" height=\"${size * 3 / 5}\"><path fill=\"#fff\" d=\"M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm0 2c-2.7 0-8 1.3-8 4v1a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-1c0-2.7-5.3-4-8-4z\"/></svg></span>"
            }
        }
        fun ageTag(p: FamilyPerson): String {
            val tag = Family.tag(p, today).removeSuffix(Family.genderLetter(p.gender))
            val sign = when (p.gender) { "m" -> "♂"; "f" -> "♀"; "t" -> "⚧"; else -> "" }
            return if (tag.isEmpty() && sign.isEmpty()) "" else "<span class=\"age\">${esc(tag)}<b class=\"${gender(p.gender)}\">$sign</b></span>"
        }
        val nodes = StringBuilder()
        for ((id, s) in map.spots) {
            val p = index.byId[id] ?: continue
            val word = Family.words(p, rels[id], tamil = false)
            val above = order(p)?.takeIf { p.parents.any { it in map.spots } } ?: Family.marriageTag(index, p) ?: order(p)
            nodes.append("<a class=\"node${if (p.me) " me" else ""}${if (id in line) " line" else ""}\" href=\"#p-${esc(id)}\" style=\"left:${n(s.x)}px;top:${n(s.y)}px\">")
            if (above != null) nodes.append("<span class=\"above\">${esc(above)}</span>")
            nodes.append("<span class=\"pic\">${face(p, photo.toInt())}${ageTag(p)}</span><span class=\"name${if (p.known) "" else " quiet"}\">${esc(p.shown)}</span>")
            if (word.isNotBlank()) nodes.append("<span class=\"rel\">${esc(word)}</span>")
            nodes.append("</a>")
        }
        val list = StringBuilder()
        for (p in people.filter { it.known }.sortedWith(compareBy<FamilyPerson> { !it.me }.thenBy { it.name.lowercase() })) {
            val r = rels[p.id]
            val word = Family.words(p, r, tamil = false)
            val ta = Family.words(p, r, tamil = true)
            val facts = mutableListOf<String>()
            if (p.born.known) facts += if (p.bornAbout) "Born about ${p.born.year}" else "Born ${p.born.show()}"
            Family.age(p, today)?.let { facts += (if (p.died) "Lived $it years" else (if (p.bornAbout) "About " else "") + "$it years old") }
            if (p.died) facts += "Passed away" + p.diedOn.show().let { if (it.isNotBlank()) " $it" else "" }
            Family.childLine(index, p).takeIf { it.isNotBlank() }?.let { facts += it }
            index.marriages(p.id).takeIf { it.isNotEmpty() }?.let { m -> facts += "Married to " + m.joinToString(", ") { it.shown } }
            index.childrenOf(p.id).filter { it.known }.takeIf { it.isNotEmpty() }?.let { c -> facts += "Children: " + c.joinToString(", ") { it.shown } }
            list.append("<article class=\"card\" id=\"p-${esc(p.id)}\" data-find=\"${esc((p.name + " " + word + " " + ta).lowercase())}\">${face(p, 56)}<div><h3>${esc(p.shown)}</h3>")
            val words = listOf(word, ta.takeIf { it.isNotBlank() && it != word }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            if (words.isNotBlank()) list.append("<p class=\"rel\">${esc(words)}</p>")
            if (facts.isNotEmpty()) list.append("<p>${facts.joinToString(" · ") { esc(it) }}</p>")
            if (p.notes.isNotBlank()) list.append("<p class=\"notes\">${esc(p.notes).replace("\n", "<br>")}</p>")
            list.append("</div></article>")
        }
        val known = people.count { it.known }
        return """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Family tree</title>
<style>
:root{--bg:#f4f6fb;--card:#fff;--ink:#111827;--quiet:#5b6474;--line:rgba(91,100,116,.4);--edge:rgba(15,23,42,.12);--tag:#fff;--family:#b45309;--mine:#059669}
@media(prefers-color-scheme:dark){:root{--bg:#0b0d14;--card:#151923;--ink:#edeef2;--quiet:#a3acba;--line:rgba(163,172,186,.4);--edge:rgba(255,255,255,.16);--tag:#1a1d26;--family:#fbbf24;--mine:#6ee7b7}}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:15px/1.45 "Plus Jakarta Sans",system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
header{display:flex;flex-wrap:wrap;gap:12px;align-items:center;padding:20px 20px 8px}h1{font-size:28px;margin:0;letter-spacing:-.5px}header p{margin:0;color:var(--quiet)}
.grow{flex:1;min-width:160px}input,button{font:inherit;color:inherit;background:var(--card);border:1px solid var(--edge);border-radius:14px;padding:10px 14px}button{font-weight:700;cursor:pointer}
.scroll{overflow:auto;margin:8px 12px;border-radius:22px;background:var(--card);border:1px solid var(--edge)}
.map{position:relative;margin:16px auto}.map svg.lines{position:absolute;inset:0}
.lines path{fill:none;stroke:var(--line);stroke-width:2;stroke-linecap:round;stroke-linejoin:round}.lines path.mine{stroke:var(--mine)}.lines circle.dot{fill:var(--quiet)}.lines circle.mine{fill:var(--mine)}.lines path.faint{stroke-width:1.5;stroke-dasharray:5 5;opacity:.5}.lines .mark circle{fill:var(--tag);stroke:var(--line);stroke-width:1.2}.lines .mark path{stroke:none}.lines .mark path.heart{fill:var(--family)}.lines .mark path.crack{fill:none;stroke:var(--tag);stroke-width:1.2}.lines .mark path.pause{fill:none;stroke:var(--quiet);stroke-width:2}
.node{position:absolute;width:${cell.toInt()}px;display:flex;flex-direction:column;align-items:center;text-decoration:none;color:inherit}
.pic{position:relative;display:block;width:${photo.toInt()}px;height:${photo.toInt()}px}
.face{display:flex;align-items:center;justify-content:center;border-radius:30%;background-repeat:no-repeat;flex:none}
.face.none.m{background:linear-gradient(135deg,#6f97f2,#2563eb)}.face.none.f{background:linear-gradient(135deg,#e868a5,#db2777)}.face.none.t{background:linear-gradient(135deg,#b08df9,#8b5cf6)}.face.none.u{background:linear-gradient(135deg,#939dab,#64748b)}
.face.unknown{border:1.5px dashed var(--quiet);color:var(--quiet);font-weight:800;background:rgba(127,127,127,.08)}
.node.me .face{outline:3px solid var(--mine);outline-offset:3px}
.age,.above{position:absolute;left:50%;transform:translateX(-50%);white-space:nowrap;background:var(--tag);border:1px solid var(--edge);border-radius:99px;font-weight:800;line-height:1}
.age{bottom:-8px;font-size:10px;padding:2px 5px}.age b{margin-left:1px}.m{color:#2563eb}.f{color:#db2777}.t{color:#8b5cf6}
.above{top:-${FamilyLayout.TAG.toInt()}px;font-size:9px;padding:2px 6px;color:var(--family)}.node.line .above,.node.line .rel{color:var(--mine)}
.name{margin-top:13px;font-weight:700;font-size:14px;max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.quiet{color:var(--quiet)}
.rel{color:var(--family);font-weight:700;font-size:11px;max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
main{display:grid;grid-template-columns:repeat(auto-fill,minmax(280px,1fr));gap:10px;padding:12px 12px 40px}
.card{display:flex;gap:14px;background:var(--card);border:1px solid var(--edge);border-radius:20px;padding:14px;scroll-margin-top:16px}.card:target{border-color:var(--mine)}
.card h3{margin:0;font-size:16px}.card p{margin:2px 0 0;color:var(--quiet);font-size:13px}.card p.rel{font-size:12px;color:var(--family)}.card p.notes{color:var(--ink)}
@media print{header input,header button{display:none}.scroll{overflow:visible;border:0}body{background:#fff}.card{break-inside:avoid}}
</style></head><body>
<header><div class="grow"><h1>Family tree</h1><p>$known ${if (known == 1) "person" else "people"} · ${esc(madeOn)}</p></div>
<input id="find" type="search" placeholder="Find a person" aria-label="Find a person"><button onclick="print()">Print</button></header>
<div class="scroll"><div class="map" style="width:${n(map.width)}px;height:${n(map.height)}px">
<svg class="lines" width="${n(map.width)}" height="${n(map.height)}" viewBox="0 0 ${n(map.width)} ${n(map.height)}"><path class="faint" d="$faint"/><path d="$grey"/><path class="mine" d="$mine"/>$dots$marks</svg>
$nodes</div></div>
<main>$list</main>
<script>
document.getElementById('find').addEventListener('input',function(e){var q=e.target.value.trim().toLowerCase();document.querySelectorAll('.card').forEach(function(c){c.style.display=!q||c.dataset.find.indexOf(q)>=0?'':'none'})});
</script></body></html>
"""
    }
}
