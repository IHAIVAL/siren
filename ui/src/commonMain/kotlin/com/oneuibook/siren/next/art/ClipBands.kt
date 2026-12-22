package com.oneuibook.siren.next.art

/**
 * 2.0.0 b68 item 1 B1 (strict, user "분명 아닌데 짤리는게 생길거야"): black bands baked into a Canvas clip's file, above
 * and below its picture (user "3:4, 위아래 대칭"). Judged once per clip from small frames every [EVERY_MS] over the whole
 * clip; a band is cut on the main screens only (B2'), and only when every rule holds. When in doubt nothing is cut: the
 * worst a wrong verdict can do is cut rows that were black in every frame seen.
 *
 *  1. a band row is dark ([DARK] or under) in at least [DARK_SHARE] of its pixels, in every frame;
 *  2. a band at the top AND at the foot, their heights within [SYMMETRY] of the frame's height (2.0.3: 15 %, the two
 *     need not be equal; ドライフラワー's 25.7 % / 17.9 % was refused at 2 %, user "블랙바 있는 영상인데 왜 확대 안하지");
 *  3. the band's edge on the same row in every frame, within [WOBBLE] row (2.5.0 D4: or in at least [STEADY_SHARE] of
 *     the lit frames, [steady]; a dark scene moves it); a wholly dark frame
 *     (a loop's black seam) has no edge and is left out of the rules but the first;
 *  4. the picture's first row inside each edge clearly bright ([brightRow]) in at least half the frames that are not
 *     wholly dark;
 *  5. each band at least [MIN_BAND] of the height, the picture between them at least [MIN_PICTURE].
 *
 * 2.5.0 (user "블랙바 반대로 자르고 있는데?", Vaundy HERO): not cut the wrong way, never judged at all: every frame was
 * thrown away for being one row short of the size asked for (D1, [of]); a clip with no frame read is no verdict (D2).
 */
object ClipBands {
    const val EVERY_MS = 250L
    /** The frames' long side, px. */
    const val LONG_SIDE = 360
    /** At most this many frames (a 30 s clip). */
    const val MAX_FRAMES = 120
    const val DARK = 16
    const val DARK_SHARE = 0.995f
    const val SYMMETRY = 0.15f
    /** The rules' version: a clip judged under older rules is judged once again (2.0.3 C2: SYMMETRY 0.02 → 0.15). */
    const val RULES = 3
    const val WOBBLE = 1
    /** 2.5.0 D4: the share of lit frames whose edge must be within [WOBBLE] of the shallowest. */
    const val STEADY_SHARE = 0.60f
    const val MIN_BAND = 0.03f
    const val MIN_PICTURE = 0.40f
    /** A row is clearly bright when its mean is at least [BRIGHT_MEAN], or [BRIGHT_SHARE] of its pixels are over [BRIGHT]. */
    const val BRIGHT_MEAN = 24f
    const val BRIGHT = 48
    const val BRIGHT_SHARE = 0.05f

    /**
     * What the frames said. [top] / [bottom]: band rows at the frames' height [h] (0: none); [failed]: the first rule
     * that failed (null: banded; "none": no dark row at an edge at all).
     */
    data class Verdict(val top: Int, val bottom: Int, val h: Int, val frames: Int, val wobble: Int, val failed: String?,
                       /** 2.5.0 D3: how the frames were read ([lastRead]); null when given straight (the tests). */
                       val read: String? = null) {
        /** 2.5.0 D2: no frame was read: not a verdict, the clip is judged again later. */
        val unread: Boolean get() = frames == 0
        val banded: Boolean get() = failed == null && top > 0 && bottom > 0
        /** Asymmetry, share of the height. */
        val asym: Float get() = if (h > 0) kotlin.math.abs(top - bottom) / h.toFloat() else 0f

        /** The band rows at a file [fileH] rows high: only rows wholly inside the bands seen (rounded down). */
        fun cut(fileH: Int): Cut? = if (!banded || h <= 0) null else Cut(top * fileH / h, bottom * fileH / h)

        /** The self-test's words for it. */
        fun line(): String = lineOf() + (read?.let { " [$it]" } ?: "")

        private fun lineOf(): String = when {
            banded -> "top $top / bottom $bottom of $h rows, $frames frames, edge wobble $wobble, asym ${"%.1f".format(asym * 100f)}%"
            failed == "none" -> "none ($frames frames)"
            else -> "none: $failed (top $top / bottom $bottom of $h rows, $frames frames, wobble $wobble)"
        }
    }

    /** The rows cut at the clip file's own size: [top] above the picture, [bottom] under it. */
    data class Cut(val top: Int, val bottom: Int)

    /** [frames]: luminance 0–255, [w] × [h] each, row by row. */
    fun judge(frames: List<IntArray>, w: Int, h: Int): Verdict {
        val n = frames.size
        if (n == 0 || w <= 0 || h <= 0) return Verdict(0, 0, h, n, 0, "no frames")
        val tops = IntArray(n); val foots = IntArray(n)
        val allDark = BooleanArray(n)
        for ((i, f) in frames.withIndex()) {
            var t = 0
            while (t < h && darkRow(f, w, t)) t++
            var b = 0
            while (b < h - t && darkRow(f, w, h - 1 - b)) b++
            tops[i] = t; foots[i] = b
            allDark[i] = t >= h
        }
        // (a wholly dark frame has no edge to say anything about: it neither moves the edge nor makes a band, rule 3)
        val lit = frames.indices.filter { !allDark[it] }
        if (lit.isEmpty()) return Verdict(0, 0, h, n, 0, "all frames dark")
        val top = lit.minOf { tops[it] }; val foot = lit.minOf { foots[it] }
        val wobble = maxOf(lit.maxOf { tops[it] } - top, lit.maxOf { foots[it] } - foot)
        fun v(why: String?) = Verdict(top, foot, h, n, wobble, why)
        return v(bothBands(frames, lit, tops, foots, w, h, top, foot, wobble))
    }

    /** Rules 2–5 for the two bands together: null when they hold, else the first that failed. */
    private fun bothBands(frames: List<IntArray>, lit: List<Int>, tops: IntArray, foots: IntArray, w: Int, h: Int, top: Int, foot: Int, wobble: Int): String? {
        if (top == 0 && foot == 0) return "none"
        if (top == 0 || foot == 0) return "one side only"
        if (top < MIN_BAND * h || foot < MIN_BAND * h) return "band under ${(MIN_BAND * 100).toInt()} %"
        if (h - top - foot < MIN_PICTURE * h) return "picture under ${(MIN_PICTURE * 100).toInt()} %"
        if (kotlin.math.abs(top - foot) > SYMMETRY * h) return "not symmetric"
        if (wobble > WOBBLE && !(steady(lit, tops, top) && steady(lit, foots, foot))) return "edge moves"
        val upper = lit.count { i -> brightRow(frames[i], w, top) || (top + 1 < h && brightRow(frames[i], w, top + 1)) }
        val lower = lit.count { i -> brightRow(frames[i], w, h - 1 - foot) || (h - 2 - foot >= 0 && brightRow(frames[i], w, h - 2 - foot)) }
        if (2 * upper < lit.size || 2 * lower < lit.size) return "edge not bright"
        return null
    }

    /**
     * 2.5.0 D4: an edge that moves in dark scenes (HERO, black and white) still holds when at least [STEADY_SHARE] of the
     * lit frames have it within [WOBBLE] row of the shallowest one, [least]; only rows dark in every frame are cut.
     */
    internal fun steady(lit: List<Int>, edges: IntArray, least: Int): Boolean =
        lit.count { edges[it] - least <= WOBBLE } >= STEADY_SHARE * lit.size

    internal fun darkRow(f: IntArray, w: Int, row: Int): Boolean {
        val o = row * w
        var dark = 0
        for (x in 0 until w) if (f[o + x] <= DARK) dark++
        return dark >= DARK_SHARE * w
    }

    internal fun brightRow(f: IntArray, w: Int, row: Int): Boolean {
        val o = row * w
        var sum = 0L; var bright = 0
        for (x in 0 until w) { val y = f[o + x]; sum += y; if (y > BRIGHT) bright++ }
        return sum / w.toFloat() >= BRIGHT_MEAN || bright >= BRIGHT_SHARE * w
    }

    /**
     * 2.5.0 D1: the frames' size is the first frame's own (Android keeps the clip's shape inside the size asked for, so
     * it may be a row or a column short); a frame of another size is left out.
     */
    internal class Sizer {
        var w = 0; private set
        var h = 0; private set
        fun take(bw: Int, bh: Int): Boolean {
            if (w == 0 && bw > 0 && bh > 0) { w = bw; h = bh }
            return w > 0 && bw == w && bh == h
        }
    }

    /** 2.5.0 D3: how the last [of] read its frames (asked size, given size, frames read / asked, nulls), for the self test. */
    @Volatile var lastRead: String? = null
        private set

    /** Reads [file]'s frames (every [EVERY_MS], long side [LONG_SIDE]) and judges them; null when it could not read it. */
    fun of(file: java.io.File): Verdict? {
        val r = android.media.MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            val w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rot = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (vw, vh) = if (rot == 90 || rot == 270) h to w else w to h
            if (vw <= 0 || vh <= 0) return null
            val dur = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val k = minOf(1f, LONG_SIDE / maxOf(vw, vh).toFloat())
            val fw = (vw * k).toInt().coerceAtLeast(1); val fh = (vh * k).toInt().coerceAtLeast(1)
            val frames = ArrayList<IntArray>()
            var t = 0L
            // (2.5.0 D1: Android keeps the clip's shape inside the size asked for (202 × 360 asked → 202 × 359 given) and
            // every frame was thrown away for that one row, so no clip was ever found banded: the first frame's own size
            // is the size, frames of any other size are counted and left out)
            val size = Sizer()
            var px = IntArray(0)
            var nulls = 0; var odd = 0; var asked = 0
            while (t <= dur && frames.size < MAX_FRAMES) {
                asked++
                val bm = r.getScaledFrameAtTime(t * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST, fw, fh)
                if (bm == null) nulls++ else {
                    try {
                        if (size.take(bm.width, bm.height)) {
                            val gw = size.w; val gh = size.h
                            if (px.size != gw * gh) px = IntArray(gw * gh)
                            bm.getPixels(px, 0, gw, 0, 0, gw, gh)
                            frames += IntArray(gw * gh) { i -> val c = px[i]; (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000 }
                        } else odd++
                    } finally { bm.recycle() }
                }
                if (dur <= 0L) break
                t += EVERY_MS
            }
            lastRead = "asked ${fw}x$fh, got ${size.w}x${size.h}, read ${frames.size}/$asked" + (if (nulls > 0) ", $nulls null" else "") + (if (odd > 0) ", $odd other size" else "")
            if (frames.isEmpty()) return judge(frames, fw, fh).copy(read = lastRead)
            return judge(frames, size.w, size.h).copy(read = lastRead)
        } catch (e: Exception) {
            lastRead = "could not read: ${e.javaClass.simpleName}"
            return null
        } finally {
            runCatching { r.release() }
        }
    }
}
