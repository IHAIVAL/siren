package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Rect
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The old app's Blur.java, line for line (user 12-05: the look comes from the old code). Smooth CPU blur for the
 * player's pictures: halving downscales, three-pass box blur on premultiplied channels, Bayer dither, the row-growing
 * progressive blur the mirrors use.
 */
object Blur {
    fun outW(cropW: Int): Int = max(96, min(256, cropW / 4))

    fun downscale(src: Bitmap, crop: Rect, outW: Int): Bitmap {
        val cw = max(1, crop.width()); val ch = max(1, crop.height())
        val outH = max(1, (outW * ch / cw.toFloat()).roundToInt())
        var b = if (crop.left == 0 && crop.top == 0 && cw == src.width && ch == src.height) src else Bitmap.createBitmap(src, crop.left, crop.top, cw, ch)
        while (b.width > 2 * outW && b.height > 2 * outH) b = Bitmap.createScaledBitmap(b, max(outW, b.width / 2), max(outH, b.height / 2), true)
        val out = Bitmap.createScaledBitmap(b, outW, outH, true)
        return if (out === src) src.copy(Bitmap.Config.ARGB_8888, true) else out
    }

    fun box3(px: IntArray, w: Int, h: Int, r: Int) {
        if (r < 1 || w < 1 || h < 1) return
        val n = w * h
        val ch = Array(4) { IntArray(n) }
        for (i in 0 until n) {
            val c = px[i]; val a = c ushr 24
            ch[0][i] = a shl 8
            ch[1][i] = ((c shr 16) and 0xFF) * a
            ch[2][i] = ((c shr 8) and 0xFF) * a
            ch[3][i] = (c and 0xFF) * a
        }
        val tmp = IntArray(n)
        for (p in ch) repeat(3) { boxH(p, tmp, w, h, r); boxV(tmp, p, w, h, r) }
        for (i in 0 until n) {
            val a16 = ch[0][i]; val a = min(255, (a16 + 128) shr 8)
            var rr = 0; var gg = 0; var bb = 0
            if (a16 > 0) {
                val k = 256f / a16
                rr = min(255, (ch[1][i] * k).roundToInt()); gg = min(255, (ch[2][i] * k).roundToInt()); bb = min(255, (ch[3][i] * k).roundToInt())
            }
            px[i] = (a shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
    }

    private fun boxH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1; val half = div / 2
        for (y in 0 until h) {
            if (y and 31 == 0) Moving.breath()
            val row = y * w
            var sum = 0L
            for (i in -r..r) sum += src[row + max(0, min(w - 1, i))]
            for (x in 0 until w) {
                dst[row + x] = ((sum + half) / div).toInt()
                sum += src[row + min(w - 1, x + r + 1)] - src[row + max(0, x - r)]
            }
        }
    }

    private fun boxV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1; val half = div / 2
        for (x in 0 until w) {
            if (x and 31 == 0) Moving.breath()
            var sum = 0L
            for (i in -r..r) sum += src[max(0, min(h - 1, i)) * w + x]
            for (y in 0 until h) {
                dst[y * w + x] = ((sum + half) / div).toInt()
                sum += src[min(h - 1, y + r + 1) * w + x] - src[max(0, y - r) * w + x]
            }
        }
    }

    fun blurred(small: Bitmap, r: Int): Bitmap {
        val w = small.width; val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        box3(px, w, h, r)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
    }

    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

    fun dither(px: IntArray, w: Int) {
        for (i in px.indices) {
            val x = i % w; val y = i / w
            val d = ((BAYER[(y and 3) * 4 + (x and 3)] - 7.5f) / 7.5f).roundToInt()
            if (d == 0) continue
            val c = px[i]
            val r = max(0, min(255, ((c shr 16) and 0xFF) + d))
            val g = max(0, min(255, ((c shr 8) and 0xFF) + d))
            val b = max(0, min(255, (c and 0xFF) + d))
            px[i] = (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        val aa = a ushr 24; val ar = (a shr 16) and 0xFF; val ag = (a shr 8) and 0xFF; val ab = a and 0xFF
        val ba = b ushr 24; val br = (b shr 16) and 0xFF; val bg = (b shr 8) and 0xFF; val bb = b and 0xFF
        return ((aa + (ba - aa) * t).roundToInt() shl 24) or ((ar + (br - ar) * t).roundToInt() shl 16) or
            ((ag + (bg - ag) * t).roundToInt() shl 8) or (ab + (bb - ab) * t).roundToInt()
    }

    fun progressive(px: IntArray, w: Int, h: Int, r: FloatArray): IntArray {
        var rMax = 0f
        for (v in r) rMax = max(rMax, v)
        val out = px.clone()
        if (rMax <= 0.01f) return out
        val radii = levelRadii(rMax)
        var prev = px
        for (l in 1 until radii.size) {
            val r0 = radii[l - 1]; val r1 = radii[l]
            val cur = px.clone()
            box3(cur, w, h, r1)
            for (y in 0 until h) {
                val ry = r[y]
                if (ry <= r0 || (ry > r1 && l < radii.size - 1)) continue
                val u = min(1f, (ry - r0) / (r1 - r0).toFloat())
                val row = y * w
                for (x in 0 until w) out[row + x] = mix(prev[row + x], cur[row + x], u)
            }
            prev = cur
        }
        return out
    }

    fun levelRadii(rMax: Float): IntArray {
        val l = ArrayList<Int>()
        l.add(0)
        var r = 1
        while (true) {
            l.add(r)
            if (r >= rMax) break
            r = if (r < 3) r + 1 else (r * 1.5f).roundToInt()
        }
        return l.toIntArray()
    }

    fun soft(src: Bitmap, outW: Int, r: Int): Bitmap {
        val small = downscale(src, Rect(0, 0, src.width, src.height), outW)
        val w = small.width; val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        box3(px, w, h, r)
        dither(px, w)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
    }
}
