package com.arkhins.akashic.vault

import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.platform.Pixels
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A point on a picture, in its pixels. */
data class Pt(val x: Float, val y: Float)

/**
 * A photo of a card or a page made into a straight copy: its four corners found on the table, the
 * card pulled square from them, at its real size at 300 dpi.
 */
object DocPhoto {
    /** The longest side a photo is read at: enough for an A4 page at 300 dpi, little enough for a phone's memory. */
    const val MOST_SIDE = 3600

    /** The longest side the corner finder looks at; a card's edges show plainly at this size. */
    private const val LOOK_SIDE = 360

    /** Corners in the order top left, top right, bottom right, bottom left: the whole picture. */
    fun whole(w: Int, h: Int): List<Pt> = listOf(Pt(0f, 0f), Pt(w.toFloat(), 0f), Pt(w.toFloat(), h.toFloat()), Pt(0f, h.toFloat()))

    /** True when the corners are the picture's own four, in any turn. */
    fun isWhole(q: List<Pt>, w: Int, h: Int): Boolean = whole(w, h).all { c -> q.any { abs(it.x - c.x) < 1f && abs(it.y - c.y) < 1f } }

    /** The corners a quarter turn on: the copy comes out turned a quarter. */
    fun turn(q: List<Pt>): List<Pt> = q.drop(1) + q.first()

    /** The corners a quarter turn the other way: the copy comes out turned a quarter clockwise. */
    fun turnBack(q: List<Pt>): List<Pt> = listOf(q.last()) + q.dropLast(1)

    /**
     * How many quarter turns clockwise bring the corners' top edge to the top: 0 when the first two
     * run left to right. A picture shown turned this far looks the way its copy will come out.
     */
    fun facing(q: List<Pt>): Int {
        val dx = q[1].x - q[0].x
        val dy = q[1].y - q[0].y
        return when {
            abs(dx) >= abs(dy) -> if (dx >= 0) 0 else 2
            dy < 0 -> 1
            else -> 3
        }
    }

    /** How wide and tall the shape the corners mark is, on average. */
    fun sides(q: List<Pt>): Pair<Float, Float> {
        fun d(a: Pt, b: Pt) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
        return (d(q[0], q[1]) + d(q[3], q[2])) / 2 to (d(q[0], q[3]) + d(q[1], q[2])) / 2
    }

    /** [p] made smaller so its longer side is [side], each new pixel the mean of those it covers. */
    fun shrink(p: Pixels, side: Int): Pixels {
        val k = side.toFloat() / max(p.width, p.height)
        if (k >= 1f) return p
        val w = max(1, (p.width * k).roundToInt())
        val h = max(1, (p.height * k).roundToInt())
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = y * p.height / h
            val y1 = max(y0 + 1, (y + 1) * p.height / h)
            for (x in 0 until w) {
                val x0 = x * p.width / w
                val x1 = max(x0 + 1, (x + 1) * p.width / w)
                var r = 0; var g = 0; var b = 0; var n = 0
                var yy = y0
                while (yy < y1) {
                    var xx = x0
                    val row = yy * p.width
                    while (xx < x1) {
                        val c = p.argb[row + xx]
                        r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++
                        xx++
                    }
                    yy++
                }
                out[y * w + x] = (255 shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
        return Pixels(w, h, out)
    }

    /**
     * Finds the card or page on the table: what differs most from the picture's edges, taken as one
     * piece, and its four outermost corners. The whole picture when nothing stands out (a photo with
     * no table showing, or a scan). [paper] turns the corners so a card comes out the right way round.
     */
    fun corners(p: Pixels, paper: Paper): List<Pt> {
        val small = shrink(p, LOOK_SIDE)
        val w = small.width
        val h = small.height
        val all = whole(p.width, p.height)
        if (w < 16 || h < 16) return all

        // The table's colour: the middle of the colours in a ring round the picture's edge.
        val ring = max(2, min(w, h) * 3 / 100)
        val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            if (x >= ring && y >= ring && x < w - ring && y < h - ring) continue
            val c = small.argb[y * w + x]
            rs += (c shr 16) and 255; gs += (c shr 8) and 255; bs += c and 255
        }
        rs.sort(); gs.sort(); bs.sort()
        val br = rs[rs.size / 2]; val bg = gs[gs.size / 2]; val bb = bs[bs.size / 2]

        // How far each pixel is from the table, and the split between table and card (Otsu's).
        val dist = IntArray(w * h) { i ->
            val c = small.argb[i]
            (abs(((c shr 16) and 255) - br) + abs(((c shr 8) and 255) - bg) + abs((c and 255) - bb)) / 3
        }
        val hist = IntArray(256)
        dist.forEach { hist[it]++ }
        val total = dist.size
        var sum = 0.0
        for (i in 0..255) sum += i.toDouble() * hist[i]
        var sumB = 0.0; var wB = 0; var best = 0.0; var split = 0
        for (i in 0..255) {
            wB += hist[i]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += i.toDouble() * hist[i]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; split = i }
        }
        if (split < 12) return all

        // The biggest piece that stands out from the table.
        val on = BooleanArray(total) { dist[it] > split }
        val seen = BooleanArray(total)
        val stack = IntArray(total)
        var bestPiece: IntArray? = null
        var bestSize = 0
        for (start in 0 until total) {
            if (!on[start] || seen[start]) continue
            var top = 0
            stack[top++] = start
            seen[start] = true
            val piece = ArrayList<Int>()
            while (top > 0) {
                val i = stack[--top]
                piece += i
                val x = i % w
                val y = i / w
                if (x > 0 && on[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[top++] = i - 1 }
                if (x < w - 1 && on[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[top++] = i + 1 }
                if (y > 0 && on[i - w] && !seen[i - w]) { seen[i - w] = true; stack[top++] = i - w }
                if (y < h - 1 && on[i + w] && !seen[i + w]) { seen[i + w] = true; stack[top++] = i + w }
            }
            if (piece.size > bestSize) { bestSize = piece.size; bestPiece = piece.toIntArray() }
        }
        val piece = bestPiece ?: return all
        if (bestSize < total * 8 / 100) return all

        // Its outermost point toward each corner.
        var tl = piece[0]; var tr = piece[0]; var brr = piece[0]; var bl = piece[0]
        fun sx(i: Int) = i % w
        fun sy(i: Int) = i / w
        for (i in piece) {
            val s = sx(i) + sy(i)
            val d = sx(i) - sy(i)
            if (s < sx(tl) + sy(tl)) tl = i
            if (s > sx(brr) + sy(brr)) brr = i
            if (d > sx(tr) - sy(tr)) tr = i
            if (d < sx(bl) - sy(bl)) bl = i
        }
        val kx = p.width.toFloat() / w
        val ky = p.height.toFloat() / h
        var q = listOf(tl, tr, brr, bl).map { Pt((sx(it) + 0.5f) * kx, (sy(it) + 0.5f) * ky) }

        // A card's rounded corners pull the points in a little: push them back out from the middle.
        val cx = q.sumOf { it.x.toDouble() }.toFloat() / 4
        val cy = q.sumOf { it.y.toDouble() }.toFloat() / 4
        q = q.map { Pt((cx + (it.x - cx) * 1.012f).coerceIn(0f, p.width.toFloat()), (cy + (it.y - cy) * 1.012f).coerceIn(0f, p.height.toFloat())) }

        val (qw, qh) = sides(q)
        if (qw < kx * 8 || qh < ky * 8) return all
        // A card lying the other way round in the photo: turn it to its own shape.
        return if ((qw > qh) != (paper.aspect > 1f)) turn(q) else q
    }

    /**
     * The shape the corners [q] mark on [src], pulled into a straight [outW] by [outH] picture: each
     * pixel of the copy read from where it falls on the photo, between its four nearest pixels.
     */
    fun warp(src: Pixels, q: List<Pt>, outW: Int, outH: Int): Pixels {
        // The square-to-shape mapping (Heckbert): u, v in 0..1 to a point on the photo.
        val (x0, y0) = q[0]; val (x1, y1) = q[1]; val (x2, y2) = q[2]; val (x3, y3) = q[3]
        val dx1 = x1 - x2; val dx2 = x3 - x2; val sx = x0 - x1 + x2 - x3
        val dy1 = y1 - y2; val dy2 = y3 - y2; val sy = y0 - y1 + y2 - y3
        val den = dx1 * dy2 - dx2 * dy1
        val g = if (den == 0f) 0f else (sx * dy2 - dx2 * sy) / den
        val hh = if (den == 0f) 0f else (dx1 * sy - sx * dy1) / den
        val a = x1 - x0 + g * x1; val b = x3 - x0 + hh * x3; val c = x0
        val d = y1 - y0 + g * y1; val e = y3 - y0 + hh * y3; val f = y0
        val out = IntArray(outW * outH)
        val sw = src.width; val sh = src.height; val px = src.argb
        for (y in 0 until outH) {
            val v = (y + 0.5f) / outH
            for (x in 0 until outW) {
                val u = (x + 0.5f) / outW
                val z = g * u + hh * v + 1f
                val fx = ((a * u + b * v + c) / z - 0.5f).coerceIn(0f, sw - 1f)
                val fy = ((d * u + e * v + f) / z - 0.5f).coerceIn(0f, sh - 1f)
                val ix = fx.toInt(); val iy = fy.toInt()
                val ax = fx - ix; val ay = fy - iy
                val ix1 = min(ix + 1, sw - 1); val iy1 = min(iy + 1, sh - 1)
                val c00 = px[iy * sw + ix]; val c10 = px[iy * sw + ix1]; val c01 = px[iy1 * sw + ix]; val c11 = px[iy1 * sw + ix1]
                fun mix(shift: Int): Int {
                    val top = ((c00 shr shift) and 255) * (1 - ax) + ((c10 shr shift) and 255) * ax
                    val bottom = ((c01 shr shift) and 255) * (1 - ax) + ((c11 shr shift) and 255) * ax
                    return (top * (1 - ay) + bottom * ay).roundToInt().coerceIn(0, 255)
                }
                out[y * outW + x] = (255 shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
            }
        }
        return Pixels(outW, outH, out)
    }

    /**
     * The straight copy of [src] inside [q] for [paper], at the paper's size at 300 dpi and turned the
     * way the corners say. With the whole picture kept, its own shape stays (only made small enough),
     * so nothing is stretched. A JPEG no bigger than a vault file may be; null if it can't be made so.
     */
    fun copy(src: Pixels, q: List<Pt>, paper: Paper): ByteArray? {
        val (qw, qh) = sides(q)
        if (qw < 1f || qh < 1f) return null
        val wide = qw >= qh
        val pw = if (wide == (paper.widthPx >= paper.heightPx)) paper.widthPx else paper.heightPx
        val ph = if (pw == paper.widthPx) paper.heightPx else paper.widthPx
        val (ow, oh) = if (isWhole(q, src.width, src.height)) {
            val k = min(1f, min(pw / qw, ph / qh))
            max(1, (qw * k).roundToInt()) to max(1, (qh * k).roundToInt())
        } else pw to ph
        // Read from a photo at most twice the copy's size, so each pixel of the copy is smooth, not a lone sample.
        val need = max(ow / qw, oh / qh) * 2f
        val (from, fq) = if (need < 1f) {
            val small = shrink(src, max(16, (max(src.width, src.height) * need).roundToInt()))
            val f = small.width.toFloat() / src.width
            small to q.map { Pt(it.x * f, it.y * f) }
        } else src to q
        val pixels = warp(from, fq, ow, oh)
        for (quality in listOf(88, 80, 70, 60, 50)) {
            val jpeg = Images.jpeg(pixels, quality) ?: return null
            if (jpeg.size <= Attachment.MAX_BYTES) return jpeg
        }
        return null
    }
}
