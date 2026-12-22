package com.oneuibook.siren.next.art

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 3.3.0 E1, the user's own cover from a photo (docs/COVER_EDIT_PLAN.md 2, 5; user 12-20 "걍 커버 자체를 편집으로. 그리고
 * 사진도 비율 좀 자유롭게"): which crops of a picked photo are taken, and the crop's shape. Pure.
 *
 *  - The frame (the crop) is from 9:16 ([MIN_RATIO]) to 16:9 ([MAX_RATIO]), its short side at least [MIN_SIDE] px of the
 *    photo as it was read. The picked file is read up to [MAX_READ].
 *  - Shapes (user card 12-20 01:41 KST "B. 모양 그대로도"): a square one ([MyMotionGate.SQUARE_TOL]) is the cover; a tall
 *    one shows whole where a Canvas is; a wide one is the cover in its middle with its own sides beside it. The cover's
 *    box never changes shape.
 *  - A tall or wide crop has a "대표 네모" ([square]): the square shown where only a square fits (user 12-20 01:55 KST
 *    "1:1 필요로 하는데는 잘라서 보이게": cropped, never stretched or banded). A wide one's is always its middle, so its
 *    sides beside the cover go on from it.
 */
object MyCoverGate {
    const val MIN_RATIO = 9f / 16f
    const val MAX_RATIO = 16f / 9f
    /** Rounding of a frame's pixels: a ratio within this of the ends is taken as them. */
    const val RATIO_TOL = 0.01f
    const val MIN_SIDE = 480
    const val MAX_READ = 30L * 1024 * 1024
    /** The photo kept for cropping again, its long side at most (JPEG, no EXIF). */
    const val SRC_LONG = 2560
    /** A tall or wide crop as kept, its long side at most. */
    const val OUT_LONG = 1440
    /** A square crop (and the 대표 네모 of another), a side at most: the player reads covers up to 1280. */
    const val SQUARE_PX = 1080

    enum class Shape(val key: String) {
        SQUARE("square"), TALL("tall"), WIDE("wide");
        companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } }
    }

    enum class Rule { SHAPE, SIZE }

    fun shapeOf(w: Int, h: Int): Shape {
        val r = w.toFloat() / h.coerceAtLeast(1)
        return when {
            abs(r - 1f) <= MyMotionGate.SQUARE_TOL -> Shape.SQUARE
            r < 1f -> Shape.TALL
            else -> Shape.WIDE
        }
    }

    fun ratioOk(w: Int, h: Int): Boolean {
        if (w <= 0 || h <= 0) return false
        val r = w.toFloat() / h
        return r >= MIN_RATIO * (1f - RATIO_TOL) && r <= MAX_RATIO * (1f + RATIO_TOL)
    }

    /** The rules a [w] × [h] crop (photo px) breaks; empty: taken. */
    fun check(w: Int, h: Int): List<Rule> = listOfNotNull(
        Rule.SHAPE.takeIf { !ratioOk(w, h) },
        Rule.SIZE.takeIf { min(w, h) < MIN_SIDE },
    )

    /**
     * The 대표 네모 of a [w] × [h] crop: left, top, side (crop px). [at] 0..1 is its place along the long side (0 the
     * top / left); a wide crop's is always the middle.
     */
    fun square(w: Int, h: Int, at: Float): IntArray {
        val side = min(w, h)
        val a = if (shapeOf(w, h) == Shape.WIDE) 0.5f else at.coerceIn(0f, 1f)
        return if (h > w) intArrayOf(0, ((h - side) * a).roundToInt(), side) else intArrayOf(((w - side) * a).roundToInt(), 0, side)
    }

    /** Thinning while a [w] × [h] photo is read so its long side keeps [long] px or more (a power of two). */
    fun sample(w: Int, h: Int, long: Int = SRC_LONG): Int {
        var s = 1
        while (max(w, h) / (s * 2) >= long) s *= 2
        return s
    }

    /** [w] × [h] scaled down so its long side is at most [long] (never up). */
    fun fitLong(w: Int, h: Int, long: Int): IntArray {
        val m = max(w, h)
        if (m <= long) return intArrayOf(w, h)
        val k = long.toFloat() / m
        return intArrayOf((w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1))
    }
}

/**
 * A crop of a photo: its box in the photo as shares of its width and height (0..1), and its 대표 네모's place ([sq],
 * 0..1 along the long side). What the edit screen moves, and what is kept to crop again from.
 */
data class CropBox(val l: Float, val t: Float, val r: Float, val b: Float, val sq: Float = 0.5f) {
    fun w(pw: Int) = (r - l) * pw
    fun h(ph: Int) = (b - t) * ph

    /** The box in photo px: left, top, width, height (inside the photo). */
    fun px(pw: Int, ph: Int): IntArray {
        val x = (l * pw).roundToInt().coerceIn(0, pw - 1)
        val y = (t * ph).roundToInt().coerceIn(0, ph - 1)
        val w = (w(pw)).roundToInt().coerceIn(1, pw - x)
        val h = (h(ph)).roundToInt().coerceIn(1, ph - y)
        return intArrayOf(x, y, w, h)
    }
}

/**
 * The edit screen's arithmetic (3.3.0 E3), on a [pw] × [ph] photo: frames of a ratio, moving and zooming the photo under
 * the frame, dragging a frame's corner. Every answer stays inside the photo, between 9:16 and 16:9, and its short side at
 * least [MyCoverGate.MIN_SIDE] px where the photo has that much. Pure.
 */
object CropMath {
    /** The largest box of [ratio] (w / h, clamped to the frame's range) round ([cx], [cy]) in the photo. */
    fun fit(pw: Int, ph: Int, ratio: Float, cx: Float = 0.5f, cy: Float = 0.5f, sq: Float = 0.5f): CropBox {
        val r = clampRatio(ratio)
        var w = pw.toFloat(); var h = w / r
        if (h > ph) { h = ph.toFloat(); w = h * r }
        return place(pw, ph, w, h, cx * pw, cy * ph, sq)
    }

    /** The whole photo's own shape, within the frame's range. */
    fun original(pw: Int, ph: Int): Float = clampRatio(pw.toFloat() / ph.coerceAtLeast(1))

    fun clampRatio(r: Float): Float = r.coerceIn(MyCoverGate.MIN_RATIO, MyCoverGate.MAX_RATIO)

    /** The smallest a box's short side may be (photo px): [MyCoverGate.MIN_SIDE], or the photo's when it is smaller. */
    fun minSide(pw: Int, ph: Int): Float = min(MyCoverGate.MIN_SIDE.toFloat(), min(pw, ph).toFloat())

    /** The photo moved by ([dx], [dy]) photo px under the frame: the box goes the other way. */
    fun pan(c: CropBox, pw: Int, ph: Int, dx: Float, dy: Float): CropBox {
        val w = c.w(pw); val h = c.h(ph)
        val cx = (c.l + c.r) / 2f * pw - dx
        val cy = (c.t + c.b) / 2f * ph - dy
        return place(pw, ph, w, h, cx, cy, c.sq)
    }

    /**
     * The photo zoomed by [k] (above 1: closer) round ([fx], [fy]), shares of the box (0.5, 0.5 its middle): the box
     * shrinks by [k] keeping that point where it is, never past the photo or under [minSide].
     */
    fun zoom(c: CropBox, pw: Int, ph: Int, k: Float, fx: Float = 0.5f, fy: Float = 0.5f): CropBox {
        if (k <= 0f) return c
        val w0 = c.w(pw); val h0 = c.h(ph)
        val r = w0 / h0
        var w = w0 / k; var h = h0 / k
        // (not larger than the photo, not smaller than the short side's floor)
        val shrink = min(1f, min(pw / w, ph / h))
        w *= shrink; h *= shrink
        val floor = minSide(pw, ph)
        if (min(w, h) < floor) { if (w < h) { w = floor; h = w / r } else { h = floor; w = h * r } }
        if (w > pw || h > ph) return c
        val px = c.l * pw + fx * w0; val py = c.t * ph + fy * h0
        val l = px - fx * w; val t = py - fy * h
        return place(pw, ph, w, h, l + w / 2f, t + h / 2f, c.sq)
    }

    /**
     * The frame's corner dragged by ([dx], [dy]) photo px: [right] / [bottom] which corner (the opposite one stays). The
     * ratio stays in the frame's range and the box in the photo.
     */
    fun corner(c: CropBox, pw: Int, ph: Int, right: Boolean, bottom: Boolean, dx: Float, dy: Float): CropBox {
        var l = c.l * pw; var t = c.t * ph; var r = c.r * pw; var b = c.b * ph
        if (right) r = (r + dx).coerceIn(l + 1f, pw.toFloat()) else l = (l + dx).coerceIn(0f, r - 1f)
        if (bottom) b = (b + dy).coerceIn(t + 1f, ph.toFloat()) else t = (t + dy).coerceIn(0f, b - 1f)
        var w = r - l; var h = b - t
        val floor = minSide(pw, ph)
        if (w < floor) w = floor
        if (h < floor) h = floor
        // (the ratio's range: the side being dragged gives way)
        val ratio = w / h
        if (ratio < MyCoverGate.MIN_RATIO) h = w / MyCoverGate.MIN_RATIO
        if (ratio > MyCoverGate.MAX_RATIO) w = h * MyCoverGate.MAX_RATIO
        if (w > pw) { w = pw.toFloat(); h = min(h, w / MyCoverGate.MIN_RATIO) }
        if (h > ph) { h = ph.toFloat(); w = min(w, h * MyCoverGate.MAX_RATIO) }
        val nl = if (right) l else r - w
        val nt = if (bottom) t else b - h
        return place(pw, ph, w, h, nl + w / 2f, nt + h / 2f, c.sq)
    }

    /** The 대표 네모 moved by [d] photo px along the box's long side. */
    fun moveSquare(c: CropBox, pw: Int, ph: Int, d: Float): CropBox {
        val w = c.w(pw); val h = c.h(ph)
        val room = kotlin.math.abs(w - h)
        if (room < 1f) return c
        return c.copy(sq = (c.sq + d / room).coerceIn(0f, 1f))
    }

    /** A [w] × [h] (photo px) box centred near ([cx], [cy]), moved inside the photo. */
    private fun place(pw: Int, ph: Int, w0: Float, h0: Float, cx: Float, cy: Float, sq: Float): CropBox {
        val w = w0.coerceAtMost(pw.toFloat()); val h = h0.coerceAtMost(ph.toFloat())
        val l = (cx - w / 2f).coerceIn(0f, pw - w)
        val t = (cy - h / 2f).coerceIn(0f, ph - h)
        return CropBox(l / pw, t / ph, (l + w) / pw, (t + h) / ph, sq)
    }
}
