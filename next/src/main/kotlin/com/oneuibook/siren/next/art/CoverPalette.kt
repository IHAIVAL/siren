package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.Palette

/**
 * The plateau glow's colours from a cover (§3.1), as the old app picked them: the cover's four corner colours; point =
 * the most colourful, sub = the one whose hue is farthest from it (or the point darker on a one-colour cover); both
 * softened (saturation ≤ 0.75, brightness 0.35–0.85) so the glow stays calm.
 */
object CoverPalette {
    fun hsv(c: Int): FloatArray {
        val r = Pixels.r(c) / 255f; val g = Pixels.g(c) / 255f; val b = Pixels.b(c) / 255f
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val d = mx - mn
        val h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }.let { if (it < 0) it + 360f else it }
        return floatArrayOf(h, if (mx == 0f) 0f else d / mx, mx)
    }

    fun color(h: FloatArray): Int {
        val (hh, s, v) = Triple(h[0], h[1], h[2])
        val c = v * s; val x = c * (1 - kotlin.math.abs((hh / 60f) % 2f - 1)); val m = v - c
        val (r, g, b) = when ((hh / 60f).toInt() % 6) {
            0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        return Pixels.argb(((r + m) * 255 + 0.5f).toInt(), ((g + m) * 255 + 0.5f).toInt(), ((b + m) * 255 + 0.5f).toInt())
    }

    /** The four corners' average colours of a [w]×[h] cover (old Img.palette: a 2×2 scale, a little more colour). */
    fun corners(px: IntArray, w: Int, h: Int): IntArray = IntArray(4) { i ->
        val x0 = (i % 2) * w / 2; val y0 = (i / 2) * h / 2
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (y in y0 until y0 + h / 2) for (x in x0 until x0 + w / 2) { val c = px[y * w + x]; r += Pixels.r(c); g += Pixels.g(c); b += Pixels.b(c); n++ }
        val hsv = hsv(Pixels.argb((r / n).toInt(), (g / n).toInt(), (b / n).toInt()))
        hsv[1] = minOf(1f, hsv[1] * 1.15f + 0.05f)
        hsv[2] = hsv[2].coerceIn(0.28f, 0.72f)
        color(hsv)
    }

    private fun soften(h: FloatArray) = color(floatArrayOf(h[0], minOf(0.75f, h[1]), h[2].coerceIn(0.35f, 0.85f)))

    fun pick(pal: IntArray): Palette {
        val hs = pal.map { hsv(it) }
        val pi = hs.indices.maxBy { hs[it][1] * hs[it][2] }
        var si = -1
        var best = 0f
        for (i in hs.indices) {
            if (i == pi) continue
            var d = kotlin.math.abs(hs[i][0] - hs[pi][0])
            if (d > 180f) d = 360f - d
            val score = d * maxOf(0.2f, hs[i][1])
            if (score > best) { best = score; si = i }
        }
        val point = soften(hs[pi])
        val sub = if (si < 0 || best < 12f) soften(floatArrayOf(hs[pi][0], hs[pi][1], hs[pi][2] * 0.7f)) else soften(hs[si])
        val base = Pixels.scale(Pixels.mix(point, sub, 0.5f), 0.25f)
        return Palette(base = base, glow = listOf(point, sub, Pixels.mix(point, sub, 0.5f)), corners = pal.toList())
    }
}
