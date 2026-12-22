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

    /**
     * The cover's four colours as the old player took them (Img.palette): the cover scaled to 2×2 with filtering (a few
     * pixels around each quarter's centre, not the quarter's average), a little more colour, brightness 0.28–0.72.
     */
    fun corners(cover: android.graphics.Bitmap): IntArray {
        val s = android.graphics.Bitmap.createScaledBitmap(cover, 2, 2, true)
        return IntArray(4) { i ->
            val hsv = hsv(s.getPixel(i % 2, i / 2))
            hsv[1] = minOf(1f, hsv[1] * 1.15f + 0.05f)
            hsv[2] = hsv[2].coerceIn(0.28f, 0.72f)
            color(hsv)
        }
    }

    /**
     * A clip's colours from its frames averaged into one still ([px], [w] × [h], rows [top] until [bottom]: its baked bands
     * left out), as [corners] takes a cover's: each quarter's mean, a little more colour, brightness 0.28–0.72. User
     * 12-12 "이제 어디든 앰비언트 실시간이 없으니 커버도 걍 평균값 벹어": while a Canvas plays, the plateau and the bar take
     * the clip's colours, not the cover's (Imagine Dragons' Wrecked: a white and orange clip on a red glow).
     */
    fun ofFrame(px: IntArray, w: Int, h: Int, top: Int = 0, bottom: Int = h): Palette? {
        val t = top.coerceIn(0, h); val b = bottom.coerceIn(t, h)
        if (w < 2 || b - t < 2 || px.size < w * h) return null
        val midX = w / 2; val midY = t + (b - t) / 2
        val q = IntArray(4) { i ->
            val x0 = if (i % 2 == 0) 0 else midX; val x1 = if (i % 2 == 0) midX else w
            val y0 = if (i / 2 == 0) t else midY; val y1 = if (i / 2 == 0) midY else b
            var r = 0L; var g = 0L; var bl = 0L; var n = 0
            for (y in y0 until y1) for (x in x0 until x1) { val c = px[y * w + x]; r += Pixels.r(c); g += Pixels.g(c); bl += Pixels.b(c); n++ }
            val hsv = hsv(Pixels.argb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt()))
            hsv[1] = minOf(1f, hsv[1] * 1.15f + 0.05f)
            hsv[2] = hsv[2].coerceIn(0.28f, 0.72f)
            color(hsv)
        }
        return pick(q)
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
