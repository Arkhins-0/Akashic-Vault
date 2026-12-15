package com.arkhins.akashic.dev

/** Shortening text for narrow places without hiding the part that tells two apart. */
object Cut {
    /** [s] cut in the middle to at most [max] characters: "ep-zz-ma…c-pooler". */
    fun middle(s: String, max: Int): String {
        if (s.length <= max || max < 3) return s
        val keep = max - 1
        val head = (keep + 1) / 2
        return s.take(head) + "…" + s.takeLast(keep - head)
    }

    /**
     * Two values cut to at most [max] characters each so the first place they differ shows:
     * "…zz-mb-pool" against "…zz-ma-pool", rather than the same start on both.
     */
    fun aroundDifference(a: String, b: String, max: Int): Pair<String, String> {
        if (a.length <= max && b.length <= max) return a to b
        val at = a.zip(b).indexOfFirst { (x, y) -> x != y }.let { if (it < 0) minOf(a.length, b.length) else it }
        // A little of what comes before the difference, so it still reads as part of the value.
        val from = (at - 3).coerceAtLeast(0)
        fun one(s: String): String {
            if (s.length <= max) return s
            if (from == 0) return middle(s, max)
            val rest = s.substring(minOf(from, s.length))
            return "…" + if (rest.length + 1 <= max) rest else middle(rest, max - 1)
        }
        return one(a) to one(b)
    }
}
