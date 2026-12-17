package com.arkhins.akashic.vault

import kotlin.math.max
import kotlin.math.min

/** How a card's two sides sit on the sheet. */
enum class SidesLayout(val id: String, val label: String) {
    SIDE_BY_SIDE("side", "Side by side"),
    STACKED("stacked", "Front above back"),
    WITH_DETAILS("details", "Side by side, with details");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: SIDE_BY_SIDE
    }
}

/** A JPEG and its size in pixels, read from its own header. */
class Jpeg(val bytes: ByteArray, val width: Int, val height: Int, val channels: Int) {
    val aspect: Float get() = width.toFloat() / height

    companion object {
        /** The JPEG's size and colours, or null when [bytes] isn't a JPEG a PDF can hold as it is. */
        fun read(bytes: ByteArray): Jpeg? {
            if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return null
            var i = 2
            while (i + 9 < bytes.size) {
                if (bytes[i] != 0xFF.toByte()) { i++; continue }
                val marker = bytes[i + 1].toInt() and 255
                if (marker == 0xFF) { i++; continue }
                if (marker == 0xD8 || marker in 0xD0..0xD7 || marker == 0x01) { i += 2; continue }
                val len = ((bytes[i + 2].toInt() and 255) shl 8) or (bytes[i + 3].toInt() and 255)
                // Start of frame: baseline, progressive and the rest, but not DHT (C4), JPG (C8) or DAC (CC).
                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    val h = ((bytes[i + 5].toInt() and 255) shl 8) or (bytes[i + 6].toInt() and 255)
                    val w = ((bytes[i + 7].toInt() and 255) shl 8) or (bytes[i + 8].toInt() and 255)
                    val n = bytes[i + 9].toInt() and 255
                    return if (w > 0 && h > 0 && n in listOf(1, 3, 4)) Jpeg(bytes, w, h, n) else null
                }
                if (marker == 0xDA) return null
                i += 2 + len
            }
            return null
        }
    }
}

/** One document for the sheet: its sides at their real size, and its whole A4 pages. */
class PrintDoc(
    /** Bold first line under the sides when details are printed: "Aadhaar". */
    val title: String,
    /** "Sam Rivera", the number: the lines under it. */
    val details: List<String>,
    val paper: Paper,
    val sides: List<Jpeg>,
    val pages: List<Jpeg>,
)

/** Builds the A4 PDF: cards at their real size sharing sheets, then each full page on its own. */
object A4Pdf {
    private const val PT_PER_MM = 72f / 25.4f
    const val PAGE_W = 210f
    const val PAGE_H = 297f
    private const val MARGIN = 15f
    private const val SIDE_GAP = 6f
    private const val BLOCK_GAP = 10f
    private const val LINE = 4.6f

    /** A picture or a line of text on a sheet, in millimetres from the sheet's top left. */
    sealed interface Mark
    class Pic(val jpeg: Jpeg, val x: Float, val y: Float, val w: Float, val h: Float) : Mark
    class Words(val text: String, val x: Float, val y: Float, val size: Float, val bold: Boolean) : Mark

    /** One document's sides placed together, its own size, before it is put on a sheet. */
    private class Block(val w: Float, val h: Float, val marks: List<Mark>)

    /**
     * The sheets, each a list of what is on it. [apart]: each document's sides on a sheet of their
     * own, followed by its full pages, instead of the cards sharing sheets.
     */
    fun layout(docs: List<PrintDoc>, how: SidesLayout, apart: Boolean = false): List<List<Mark>> {
        if (apart) return docs.flatMap { d ->
            val one = if (d.sides.isEmpty()) emptyList() else block(d, how).let { b -> listOf(b.marks.map { move(it, (PAGE_W - b.w) / 2, MARGIN) }) }
            one + fullPages(d.pages)
        }
        val sheets = ArrayList<List<Mark>>()
        val blocks = docs.filter { it.sides.isNotEmpty() }.map { block(it, how) }
        val width = PAGE_W - 2 * MARGIN
        val height = PAGE_H - 2 * MARGIN

        // Rows of blocks, as many as fit across; sheets of rows, as many as fit down.
        var sheet = ArrayList<Mark>()
        var y = 0f
        var i = 0
        while (i < blocks.size) {
            val row = ArrayList<Block>()
            var used = 0f
            while (i < blocks.size) {
                val b = blocks[i]
                val need = if (row.isEmpty()) b.w else used + BLOCK_GAP + b.w
                if (row.isNotEmpty() && need > width) break
                row += b; used = need; i++
            }
            val rowH = row.maxOf { it.h }
            if (y > 0f && y + rowH > height) { sheets += sheet; sheet = ArrayList(); y = 0f }
            var x = MARGIN + (width - used) / 2
            for (b in row) {
                b.marks.forEach { sheet += move(it, x, MARGIN + y) }
                x += b.w + BLOCK_GAP
            }
            y += rowH + BLOCK_GAP
        }
        if (sheet.isNotEmpty()) sheets += sheet

        sheets += fullPages(docs.flatMap { it.pages })
        return sheets
    }

    /** Each full page fills its own sheet, kept to its shape. */
    private fun fullPages(pages: List<Jpeg>): List<List<Mark>> = pages.map { p ->
        val k = min(PAGE_W / p.width, PAGE_H / p.height)
        val w = p.width * k
        val h = p.height * k
        listOf(Pic(p, (PAGE_W - w) / 2, (PAGE_H - h) / 2, w, h))
    }

    /** A document's sides beside each other or one above the other, at the paper's size, with its details under. */
    private fun block(d: PrintDoc, how: SidesLayout): Block {
        // Each side at the paper's real size, turned as its photo lies.
        val sizes = d.sides.map { j ->
            val long = max(d.paper.widthMm, d.paper.heightMm)
            val short = min(d.paper.widthMm, d.paper.heightMm)
            if (j.width >= j.height) fit(j, long, short) else fit(j, short, long)
        }
        val across = how != SidesLayout.STACKED && sizes.sumOf { it.first.toDouble() } + SIDE_GAP * (sizes.size - 1) <= PAGE_W - 2 * MARGIN
        val marks = ArrayList<Mark>()
        var x = 0f
        var y = 0f
        d.sides.forEachIndexed { i, j ->
            val (w, h) = sizes[i]
            marks += Pic(j, x, y, w, h)
            if (across) x += w + SIDE_GAP else y += h + SIDE_GAP
        }
        val w = if (across) x - SIDE_GAP else sizes.maxOf { it.first }
        var h = if (across) sizes.maxOf { it.second } else y - SIDE_GAP
        if (how == SidesLayout.WITH_DETAILS) {
            val lines = listOf(d.title to true) + d.details.filter { it.isNotBlank() }.map { it to false }
            h += 2f
            lines.forEach { (text, bold) -> h += LINE; marks += Words(text, 0f, h - 1.2f, if (bold) 10f else 9f, bold) }
        }
        return Block(w, h, marks)
    }

    /** The picture fitted into a [w] by [h] mm box, its own shape kept. */
    private fun fit(j: Jpeg, w: Float, h: Float): Pair<Float, Float> {
        val k = min(w / j.width, h / j.height)
        return j.width * k to j.height * k
    }

    private fun move(m: Mark, dx: Float, dy: Float): Mark = when (m) {
        is Pic -> Pic(m.jpeg, m.x + dx, m.y + dy, m.w, m.h)
        is Words -> Words(m.text, m.x + dx, m.y + dy, m.size, m.bold)
    }

    /** The PDF of [docs]: plain PDF 1.4, the photos kept as the JPEGs they are. */
    fun build(docs: List<PrintDoc>, how: SidesLayout, apart: Boolean = false): ByteArray = write(layout(docs, how, apart))

    fun write(sheets: List<List<Mark>>): ByteArray {
        val out = PdfOut()
        val pics = sheets.flatten().filterIsInstance<Pic>().map { it.jpeg }.distinct()
        // Objects: 1 catalog, 2 page tree, 3 and 4 the fonts, then the pictures, then each sheet's page and drawing.
        val firstPic = 5
        val firstPage = firstPic + pics.size
        val pageIds = sheets.indices.map { firstPage + it * 2 }
        val count = firstPage + sheets.size * 2 - 1

        out.text("%PDF-1.4\n%âãÏÓ\n")
        out.obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
        out.obj(2, "<< /Type /Pages /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Count ${sheets.size} >>")
        out.obj(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        out.obj(4, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
        pics.forEachIndexed { i, j ->
            val colours = when (j.channels) { 1 -> "/DeviceGray"; 4 -> "/DeviceCMYK /Decode [1 0 1 0 1 0 1 0]"; else -> "/DeviceRGB" }
            out.stream(
                firstPic + i,
                "/Type /XObject /Subtype /Image /Width ${j.width} /Height ${j.height} /ColorSpace $colours /BitsPerComponent 8 /Filter /DCTDecode",
                j.bytes,
            )
        }
        val w = num(PAGE_W * PT_PER_MM)
        val h = num(PAGE_H * PT_PER_MM)
        sheets.forEachIndexed { s, marks ->
            val pageId = pageIds[s]
            val used = marks.filterIsInstance<Pic>().map { pics.indexOf(it.jpeg) }.distinct()
            val images = used.joinToString(" ") { "/Im$it ${firstPic + it} 0 R" }
            out.obj(pageId, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> /XObject << $images >> >> /Contents ${pageId + 1} 0 R >>")
            val draw = StringBuilder()
            marks.forEach { m ->
                when (m) {
                    is Pic -> draw.append("q ${num(m.w * PT_PER_MM)} 0 0 ${num(m.h * PT_PER_MM)} ${num(m.x * PT_PER_MM)} ${num((PAGE_H - m.y - m.h) * PT_PER_MM)} cm /Im${pics.indexOf(m.jpeg)} Do Q\n")
                    is Words -> draw.append("BT /${if (m.bold) "F2" else "F1"} ${num(m.size)} Tf ${num(m.x * PT_PER_MM)} ${num((PAGE_H - m.y) * PT_PER_MM)} Td (${escape(m.text)}) Tj ET\n")
                }
            }
            out.stream(pageId + 1, "", latin(draw.toString()))
        }
        return out.finish(count)
    }

    private fun num(f: Float): String {
        val r = kotlin.math.round(f * 100) / 100
        return if (r == r.toLong().toFloat()) r.toLong().toString() else r.toString()
    }

    /**
     * Text as WinAnsi bytes: Latin letters and the PDF's own line breaks kept, anything else (Tamil,
     * Hindi) a question mark the fonts can draw. Words on the sheet are cleaned by [escape] first.
     */
    private fun latin(s: String): ByteArray = ByteArray(s.length) { i -> s[i].code.let { if (it in 0..255) it.toByte() else '?'.code.toByte() } }

    private fun escape(s: String): String = buildString {
        s.forEach { c ->
            when {
                c == '(' || c == ')' || c == '\\' -> append('\\').append(c)
                c.code < 32 -> append(' ')
                c.code > 255 -> append('?')
                else -> append(c)
            }
        }
    }

    /** The PDF's bytes as they are written, with where each object starts for the table at the end. */
    private class PdfOut {
        private val parts = ArrayList<ByteArray>()
        private var size = 0
        private val starts = HashMap<Int, Int>()

        fun bytes(b: ByteArray) { parts += b; size += b.size }
        fun text(s: String) = bytes(latin(s))

        fun obj(id: Int, body: String) {
            starts[id] = size
            text("$id 0 obj\n$body\nendobj\n")
        }

        fun stream(id: Int, dict: String, data: ByteArray) {
            starts[id] = size
            text("$id 0 obj\n<< $dict /Length ${data.size} >>\nstream\n")
            bytes(data)
            text("\nendstream\nendobj\n")
        }

        fun finish(count: Int): ByteArray {
            val table = size
            val sb = StringBuilder("xref\n0 ${count + 1}\n0000000000 65535 f \n")
            for (id in 1..count) sb.append((starts[id] ?: 0).toString().padStart(10, '0')).append(" 00000 n \n")
            sb.append("trailer\n<< /Size ${count + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n")
            text(sb.toString())
            val all = ByteArray(size)
            var at = 0
            parts.forEach { it.copyInto(all, at); at += it.size }
            return all
        }
    }
}
