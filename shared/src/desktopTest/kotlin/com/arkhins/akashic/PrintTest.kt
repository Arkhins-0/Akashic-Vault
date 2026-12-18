package com.arkhins.akashic

import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.platform.Pixels
import com.arkhins.akashic.vault.A4Pdf
import com.arkhins.akashic.vault.DocPhoto
import com.arkhins.akashic.vault.Jpeg
import com.arkhins.akashic.vault.Paper
import com.arkhins.akashic.vault.PrintDoc
import com.arkhins.akashic.vault.Pt
import com.arkhins.akashic.vault.SidesLayout
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A4 copies: finding a card on a table, pulling it straight, and the PDF it goes into. */
class PrintTest {
    private val table = 0xFF5A3A22.toInt()
    private val card = 0xFFF2F2EE.toInt()

    /** A brown table with a light card on it, its corners at [q]. */
    private fun photo(w: Int, h: Int, q: List<Pt>): Pixels {
        fun inside(x: Float, y: Float): Boolean {
            var on = false
            var j = 3
            for (i in 0..3) {
                val a = q[i]; val b = q[j]
                if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) on = !on
                j = i
            }
            return on
        }
        return Pixels(w, h, IntArray(w * h) { i -> if (inside(i % w + 0.5f, i / w + 0.5f)) card else table })
    }

    private fun near(a: Pt, b: Pt, by: Float) = abs(a.x - b.x) <= by && abs(a.y - b.y) <= by

    @Test
    fun findsACardOnATable() {
        val q = listOf(Pt(220f, 160f), Pt(980f, 210f), Pt(950f, 690f), Pt(190f, 640f))
        val found = DocPhoto.corners(photo(1200, 900, q), Paper.CARD)
        q.zip(found).forEach { (want, got) -> assertTrue(near(want, got, 20f), "wanted $want, found $got") }
    }

    @Test
    fun turnsACardStoodOnEnd() {
        // The card lies tall in the photo: the corners come back with a long edge on top.
        val q = listOf(Pt(300f, 100f), Pt(620f, 100f), Pt(620f, 800f), Pt(300f, 800f))
        val found = DocPhoto.corners(photo(1000, 900, q), Paper.CARD)
        val (w, h) = DocPhoto.sides(found)
        assertTrue(w > h, "top edge $w should be the long one, side $h")
    }

    @Test
    fun aTurnBringsTheNextSideUp() {
        var q = DocPhoto.whole(400, 300)
        assertEquals(0, DocPhoto.facing(q))
        for (want in listOf(1, 2, 3, 0)) { q = DocPhoto.turnBack(q); assertEquals(want, DocPhoto.facing(q)) }
        assertEquals(3, DocPhoto.facing(DocPhoto.turn(DocPhoto.whole(400, 300))))
        // A card lying a little askew still faces the way its top edge mostly runs.
        assertEquals(0, DocPhoto.facing(listOf(Pt(220f, 160f), Pt(980f, 210f), Pt(950f, 690f), Pt(190f, 640f))))
    }

    @Test
    fun keepsTheWholePictureWhenNothingStandsOut() {
        val plain = Pixels(400, 300, IntArray(400 * 300) { card })
        assertEquals(DocPhoto.whole(400, 300), DocPhoto.corners(plain, Paper.CARD))
    }

    @Test
    fun pullsTheCardStraightAtItsRealSize() {
        val q = listOf(Pt(220f, 160f), Pt(980f, 210f), Pt(950f, 690f), Pt(190f, 640f))
        val src = photo(1200, 900, q)
        val out = DocPhoto.warp(src, q, Paper.CARD.widthPx, Paper.CARD.heightPx)
        assertEquals(1011, out.width)
        assertEquals(637, out.height)
        // Inside the straight copy it is all card, a few pixels in from the edges.
        for ((x, y) in listOf(8 to 8, out.width - 9 to 8, 8 to out.height - 9, out.width / 2 to out.height / 2)) {
            assertEquals(card, out.argb[y * out.width + x], "pixel $x,$y")
        }
        val jpeg = assertNotNull(DocPhoto.copy(src, q, Paper.CARD))
        val j = assertNotNull(Jpeg.read(jpeg))
        assertEquals(1011 to 637, j.width to j.height)
    }

    @Test
    fun keepsAWholePicturesOwnShape() {
        val src = Pixels(3000, 1000, IntArray(3000 * 1000) { card })
        val j = assertNotNull(Jpeg.read(assertNotNull(DocPhoto.copy(src, DocPhoto.whole(3000, 1000), Paper.CARD))))
        assertEquals(3f, j.aspect, 0.01f)
    }

    private fun jpeg(w: Int, h: Int): Jpeg = assertNotNull(Jpeg.read(assertNotNull(Images.jpeg(Pixels(w, h, IntArray(w * h) { card }), 80))))

    @Test
    fun cardsShareASheetAtTheirRealSize() {
        val side = jpeg(1011, 637)
        val docs = List(5) { PrintDoc("Aadhaar", listOf("ZZ Sam Rivera"), Paper.CARD, listOf(side, side), emptyList()) }
        val sheets = A4Pdf.layout(docs, SidesLayout.SIDE_BY_SIDE)
        assertEquals(2, sheets.size, "four pairs to a sheet, the fifth on the next")
        val pic = sheets[0].filterIsInstance<A4Pdf.Pic>().first()
        assertEquals(85.6f, pic.w, 0.1f)
        assertEquals(53.9f, pic.h, 0.2f)
        assertTrue(sheets.flatten().filterIsInstance<A4Pdf.Pic>().all { it.x >= 0 && it.x + it.w <= 210 && it.y + it.h <= 297 })

        val stacked = A4Pdf.layout(docs.take(1), SidesLayout.STACKED)[0].filterIsInstance<A4Pdf.Pic>()
        assertEquals(stacked[0].x, stacked[1].x, 0.01f)
        assertTrue(stacked[1].y > stacked[0].y + stacked[0].h)

        val details = A4Pdf.layout(docs.take(1), SidesLayout.WITH_DETAILS)[0].filterIsInstance<A4Pdf.Words>()
        assertEquals(listOf("Aadhaar", "ZZ Sam Rivera"), details.map { it.text })
    }

    @Test
    fun aPassportStandsItsPagesOneAboveTheOther() {
        val page = jpeg(1476, 1039)
        val pics = A4Pdf.layout(listOf(PrintDoc("Passport", emptyList(), Paper.PASSPORT, listOf(page, page), emptyList())), SidesLayout.SIDE_BY_SIDE)[0]
            .filterIsInstance<A4Pdf.Pic>()
        assertEquals(125f, pics[0].w, 0.2f)
        assertTrue(pics[1].y > pics[0].y, "too wide to sit side by side")
    }

    @Test
    fun writesAPdfWithEachFullPageOnItsOwnSheet() {
        val side = jpeg(1011, 637)
        val page = jpeg(2480, 3508)
        val pdf = A4Pdf.build(listOf(
            PrintDoc("PAN (ZZ)", listOf("ZZ Sam Rivera"), Paper.CARD, listOf(side, side), listOf(page)),
            PrintDoc("Birth certificate", emptyList(), Paper.A4, emptyList(), listOf(page)),
        ), SidesLayout.WITH_DETAILS)
        // Byte for byte, so the table's offsets line up with the text.
        val text = String(pdf, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
        assertTrue("/Count 3" in text, "one sheet of cards and two full pages")
        assertEquals(2, Regex("/Subtype /Image").findAll(text).count(), "each photo kept once")
        assertTrue("(PAN \\(ZZ\\)) Tj" in text)
        // The table at the end points at each object.
        val start = Regex("startxref\\n(\\d+)").find(text)!!.groupValues[1].toInt()
        assertTrue(text.substring(start).startsWith("xref"))
        Regex("(\\d{10}) 00000 n").findAll(text.substring(start)).forEachIndexed { i, m ->
            val at = m.groupValues[1].toInt()
            assertTrue(text.substring(at).startsWith("${i + 1} 0 obj"), "object ${i + 1}")
        }
    }

    @Test
    fun drawsAKeptPdfsPagesForTheSheets() {
        val page = jpeg(2480, 3508)
        val pdf = A4Pdf.build(listOf(PrintDoc("Birth certificate", emptyList(), Paper.A4, emptyList(), listOf(page, page))), SidesLayout.SIDE_BY_SIDE)
        assertTrue(com.arkhins.akashic.platform.looksLikePdf(pdf))
        assertEquals(2, com.arkhins.akashic.platform.pdfPageCount(pdf))
        val drawn = assertNotNull(Images.pdfPages(pdf, Paper.A4.heightPx))
        assertEquals(2, drawn.size)
        val first = assertNotNull(Jpeg.read(drawn[0]))
        assertTrue(abs(first.height - Paper.A4.heightPx) <= 2, "A4's long side at 300 dpi, was ${first.height}")
        assertTrue(abs(first.width.toFloat() / first.height - 210f / 297f) < 0.01f, "A4's shape")
        assertEquals(null, Images.pdfPages("not a pdf".encodeToByteArray(), 1000))
    }
}
