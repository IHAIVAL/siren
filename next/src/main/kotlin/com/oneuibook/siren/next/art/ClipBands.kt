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
 *  3. the band's edge on the same row in every frame, within [WOBBLE] row (a dark scene moves it); a wholly dark frame
 *     (a loop's black seam) has no edge and is left out of the rules but the first;
 *  4. the picture's first row inside each edge clearly bright ([brightRow]) in at least half the frames that are not
 *     wholly dark;
 *  5. each band at least [MIN_BAND] of the height, the picture between them at least [MIN_PICTURE].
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
    const val RULES = 2
    const val WOBBLE = 1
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
    data class Verdict(val top: Int, val bottom: Int, val h: Int, val frames: Int, val wobble: Int, val failed: String?) {
        val banded: Boolean get() = failed == null && top > 0 && bottom > 0
        /** Asymmetry, share of the height. */
        val asym: Float get() = if (h > 0) kotlin.math.abs(top - bottom) / h.toFloat() else 0f

        /** The band rows at a file [fileH] rows high: only rows wholly inside the bands seen (rounded down). */
        fun cut(fileH: Int): Cut? = if (!banded || h <= 0) null else Cut(top * fileH / h, bottom * fileH / h)

        /** The self-test's words for it. */
        fun line(): String = when {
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
        if (top == 0 && foot == 0) return v("none")
        if (top == 0 || foot == 0) return v("one side only")
        if (top < MIN_BAND * h || foot < MIN_BAND * h) return v("band under ${(MIN_BAND * 100).toInt()} %")
        if (h - top - foot < MIN_PICTURE * h) return v("picture under ${(MIN_PICTURE * 100).toInt()} %")
        if (kotlin.math.abs(top - foot) > SYMMETRY * h) return v("not symmetric")
        if (wobble > WOBBLE) return v("edge moves")
        val upper = lit.count { i -> brightRow(frames[i], w, top) || (top + 1 < h && brightRow(frames[i], w, top + 1)) }
        val lower = lit.count { i -> brightRow(frames[i], w, h - 1 - foot) || (h - 2 - foot >= 0 && brightRow(frames[i], w, h - 2 - foot)) }
        if (2 * upper < lit.size || 2 * lower < lit.size) return v("edge not bright")
        return v(null)
    }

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
            val px = IntArray(fw * fh)
            while (t <= dur && frames.size < MAX_FRAMES) {
                val bm = r.getScaledFrameAtTime(t * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST, fw, fh)
                if (bm != null) {
                    try {
                        if (bm.width == fw && bm.height == fh) {
                            bm.getPixels(px, 0, fw, 0, 0, fw, fh)
                            frames += IntArray(fw * fh) { i -> val c = px[i]; (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000 }
                        }
                    } finally { bm.recycle() }
                }
                if (dur <= 0L) break
                t += EVERY_MS
            }
            return judge(frames, fw, fh)
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { r.release() }
        }
    }
}
