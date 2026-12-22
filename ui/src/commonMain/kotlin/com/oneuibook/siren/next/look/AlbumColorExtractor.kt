package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * MusicBackgroundEffect: the cover's colours ([ExtractedColors]).
 *
 * The cover is read at [SAMPLE] x [SAMPLE]. Coloured pixels go into [BINS] hue groups (each keeps its pixel count, its
 * mean colour weighted towards its vivid pixels and its mean saturation); grey ones only count towards the overall tone.
 * - primary: the group with the most weight (count, more for vivid pixels);
 * - secondary: the strongest group at least [MIN_HUE_APART] degrees from the primary, a group farther round the hue
 *   circle counting for more (so the background shows the cover's range, mint to lime, not two greens);
 * - accent: the most vivid remaining group apart from both;
 * - background: the mean of all pixels;
 * - dark: the share of near-black pixels ([DARK_V]), for how strong the glows may be.
 * A cover without a second or third colour gets a neighbour of its own colour (its hue moved a little, lighter or darker),
 * never a colour from outside the cover; a grey cover stays grey.
 *
 * Then each colour is made usable: too dark ones lifted, too bright ones lowered, over-saturated ones calmed, and two
 * colours that came out alike pushed apart in brightness. Results are cached by cover ([BlurBitmapCache.colors]).
 * Called on the module's worker thread.
 */
object AlbumColorExtractor {
    const val SAMPLE = 48
    const val BINS = 36
    const val MIN_HUE_APART = 20f
    /** A pixel with less saturation (or brightness) than this counts as grey. */
    const val GREY_S = 0.14f
    const val GREY_V = 0.10f
    /** A pixel darker than this (HSV value) counts as black for [ExtractedColors.dark]. */
    const val DARK_V = 0.16f
    /** Brightness kept between these (HSV value) and saturation under [MAX_S]. */
    const val MIN_V = 0.32f
    const val MAX_V = 0.90f
    const val MAX_S = 0.80f
    /** Two picked colours closer than this (RGB distance) are pushed apart. */
    const val MIN_RGB_APART = 48.0

    @JvmStatic
    fun extract(cover: Bitmap, coverKey: String): ExtractedColors {
        BlurBitmapCache.colors.get(coverKey)?.let { return it }
        val c = extract(cover)
        BlurBitmapCache.colors.put(coverKey, c)
        return c
    }

    /** No cache. */
    @JvmStatic
    fun extract(cover: Bitmap): ExtractedColors {
        if (cover.isRecycled || cover.width < 1 || cover.height < 1) return ExtractedColors.NONE
        val s = Bitmap.createScaledBitmap(cover, SAMPLE, SAMPLE, true)
        val px = IntArray(SAMPLE * SAMPLE)
        s.getPixels(px, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        if (s !== cover) s.recycle()
        BlurBitmapCache.colorBuilds++

        val count = FloatArray(BINS)
        val weight = FloatArray(BINS)
        val sr = FloatArray(BINS); val sg = FloatArray(BINS); val sb = FloatArray(BINS)
        val sat = FloatArray(BINS)
        var ar = 0.0; var ag = 0.0; var ab = 0.0
        var coloured = 0
        var black = 0
        val hsv = FloatArray(3)
        for (p in px) {
            val r = Color.red(p); val g = Color.green(p); val b = Color.blue(p)
            ar += r; ag += g; ab += b
            Color.RGBToHSV(r, g, b, hsv)
            if (hsv[2] < DARK_V) black++
            if (hsv[1] < GREY_S || hsv[2] < GREY_V) continue
            coloured++
            val i = ((hsv[0] / 360f) * BINS).toInt().coerceIn(0, BINS - 1)
            // vivid, lit pixels weigh more: they are what one sees as "the colour" of a cover
            val w = 0.35f + hsv[1] * min(1f, hsv[2] * 1.4f)
            count[i] += 1f
            weight[i] += w
            sr[i] += r * w; sg[i] += g * w; sb[i] += b * w
            sat[i] += hsv[1]
        }
        val n = px.size
        val dark = black / n.toFloat()
        val background = correctBackground(Color.rgb((ar / n).toInt(), (ag / n).toInt(), (ab / n).toInt()))
        // a cover with (almost) no colour: its own greys
        if (coloured < n * 0.03f) {
            val grey = correct(background)
            return separate(ExtractedColors(grey, shade(grey, 0.78f), shade(grey, 1.18f), background, dark))
        }

        fun mean(i: Int) = Color.rgb((sr[i] / weight[i]).toInt(), (sg[i] / weight[i]).toInt(), (sb[i] / weight[i]).toInt())
        // neighbouring groups of the same hue are one colour: smooth the weights over the neighbours before choosing
        val score = FloatArray(BINS) { i ->
            weight[i] + 0.5f * (weight[(i + BINS - 1) % BINS] + weight[(i + 1) % BINS])
        }
        val used = ArrayList<Int>()
        var pi = 0
        for (i in 0 until BINS) if (score[i] > score[pi]) pi = i
        used += pi
        val primary = correct(mean(pi))

        val minShare = n * 0.02f
        var si = -1
        var siScore = 0f
        for (i in 0 until BINS) {
            if (count[i] < minShare || hueApart(i, pi) < MIN_HUE_APART) continue
            val sc = score[i] * min(1.6f, 0.6f + hueApart(i, pi) / 60f)
            if (si < 0 || sc > siScore) { si = i; siScore = sc }
        }
        val secondary = if (si >= 0) { used += si; correct(mean(si)) } else neighbour(primary, 18f, 0.82f)

        var ai = -1
        var best = 0f
        for (i in 0 until BINS) {
            if (count[i] < n * 0.008f || used.any { hueApart(i, it) < MIN_HUE_APART * 0.8f }) continue
            val vivid = sat[i] / count[i]
            val v = vivid * (0.6f + 0.4f * min(1f, count[i] / (n * 0.1f)))
            if (v > best) { best = v; ai = i }
        }
        val accent = if (ai >= 0) correct(mean(ai)) else neighbour(if (si >= 0) secondary else primary, -16f, 1.16f)
        return separate(ExtractedColors(primary, secondary, accent, background, dark))
    }

    /** Degrees between the middles of hue groups [a] and [b]. */
    private fun hueApart(a: Int, b: Int): Float {
        val d = abs(a - b) * (360f / BINS)
        return min(d, 360f - d)
    }

    /** [c] kept usable: not too dark, not glaring, not over-saturated. */
    @JvmStatic
    fun correct(c: Int): Int {
        val h = FloatArray(3)
        Color.colorToHSV(c, h)
        h[1] = min(h[1], MAX_S)
        h[2] = h[2].coerceIn(MIN_V, MAX_V)
        // (a bright, vivid colour is also calmed a little: a full yellow or cyan would glare across the screen)
        if (h[2] > 0.8f && h[1] > 0.6f) h[1] = 0.6f + (h[1] - 0.6f) * 0.6f
        return Color.HSVToColor(h)
    }

    /** The overall tone: may be dark (a dark cover keeps a dark base) but never black or pure white. */
    private fun correctBackground(c: Int): Int {
        val h = FloatArray(3)
        Color.colorToHSV(c, h)
        h[1] = min(h[1], 0.6f)
        h[2] = h[2].coerceIn(0.08f, 0.92f)
        return Color.HSVToColor(h)
    }

    /** [c]'s hue moved [dh] degrees and its brightness times [dv]: a colour that still belongs to the cover. */
    private fun neighbour(c: Int, dh: Float, dv: Float): Int {
        val h = FloatArray(3)
        Color.colorToHSV(c, h)
        h[0] = (h[0] + dh + 360f) % 360f
        h[2] = (h[2] * dv).coerceIn(MIN_V, MAX_V)
        return Color.HSVToColor(h)
    }

    private fun shade(c: Int, dv: Float): Int {
        val h = FloatArray(3)
        Color.colorToHSV(c, h)
        h[2] = (h[2] * dv).coerceIn(MIN_V, MAX_V)
        return Color.HSVToColor(h)
    }

    /** Secondary and accent pushed apart in brightness from the colours before them where they came out alike. */
    private fun separate(e: ExtractedColors): ExtractedColors {
        var sec = e.secondary
        if (dist(sec, e.primary) < MIN_RGB_APART) sec = awayFrom(sec, e.primary)
        var acc = e.accent
        if (dist(acc, e.primary) < MIN_RGB_APART || dist(acc, sec) < MIN_RGB_APART) acc = awayFrom(acc, if (dist(acc, e.primary) < dist(acc, sec)) e.primary else sec)
        return e.copy(secondary = sec, accent = acc)
    }

    private fun awayFrom(c: Int, from: Int): Int {
        val h = FloatArray(3)
        Color.colorToHSV(c, h)
        val hf = FloatArray(3)
        Color.colorToHSV(from, hf)
        // lighter when there is room, else darker
        h[2] = if (hf[2] < 0.65f) min(MAX_V, max(h[2], hf[2]) + 0.22f) else max(MIN_V, min(h[2], hf[2]) - 0.22f)
        return Color.HSVToColor(h)
    }

    @JvmStatic
    fun dist(a: Int, b: Int): Double {
        val dr = (Color.red(a) - Color.red(b)).toDouble()
        val dg = (Color.green(a) - Color.green(b)).toDouble()
        val db = (Color.blue(a) - Color.blue(b)).toDouble()
        return Math.sqrt(dr * dr + dg * dg + db * db)
    }
}
