package com.oneuibook.siren.next.art

/** Plain ARGB pixel work (no Bitmap), so the mirror and colours are tested on the JVM. Box blur as the old app's Blur. */
object Pixels {
    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF
    fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun mix(a: Int, b: Int, t: Float): Int {
        val u = 1f - t
        return argb((r(a) * u + r(b) * t + 0.5f).toInt(), (g(a) * u + g(b) * t + 0.5f).toInt(), (b(a) * u + b(b) * t + 0.5f).toInt())
    }

    fun scale(c: Int, k: Float) = argb((r(c) * k + 0.5f).toInt(), (g(c) * k + 0.5f).toInt(), (b(c) * k + 0.5f).toInt())

    /** Three box passes of radius [r] each way (close to a Gaussian). */
    fun box3(px: IntArray, w: Int, h: Int, r: Int) {
        if (r <= 0) return
        val tmp = IntArray(px.size)
        repeat(3) {
            boxH(px, tmp, w, h, r)
            boxV(tmp, px, w, h, r)
        }
    }

    private fun boxH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) { val c = src[row + i.coerceIn(0, w - 1)]; sr += r(c); sg += g(c); sb += b(c) }
            for (x in 0 until w) {
                dst[row + x] = argb(sr / div, sg / div, sb / div)
                val out = src[row + (x - r).coerceIn(0, w - 1)]
                val inn = src[row + (x + r + 1).coerceIn(0, w - 1)]
                sr += r(inn) - r(out); sg += g(inn) - g(out); sb += b(inn) - b(out)
            }
        }
    }

    private fun boxV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) { val c = src[i.coerceIn(0, h - 1) * w + x]; sr += r(c); sg += g(c); sb += b(c) }
            for (y in 0 until h) {
                dst[y * w + x] = argb(sr / div, sg / div, sb / div)
                val out = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inn = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sr += r(inn) - r(out); sg += g(inn) - g(out); sb += b(inn) - b(out)
            }
        }
    }

    /** Whole radii 0, 1, 2, 3, then growing by half, up to at least [max] (the old Blur.levelRadii). */
    fun levelRadii(max: Float): IntArray {
        val l = mutableListOf(0)
        var r = 1
        while (true) { l += r; if (r >= max) break; r = if (r < 3) r + 1 else Math.round(r * 1.5f) }
        return l.toIntArray()
    }

    /** Ordered dither so the long dark gradients do not band. */
    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    fun dither(px: IntArray, w: Int) {
        for (i in px.indices) {
            val d = (BAYER[((i / w) and 3) * 4 + ((i % w) and 3)] - 8) / 16
            if (d == 0) continue
            val c = px[i]
            px[i] = argb(r(c) + d, g(c) + d, b(c) + d)
        }
    }
}
