package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.layout.Layout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The cover with its mirrors on all four sides, made once per track (docs/APP_REWRITE.md §3.2). Every screen shows only
 * the window it needs ([Layout.sheetOf] around the cover's place) and transitions only move and resize that window: the
 * sheet is never rebuilt for a new size.
 *
 * Fixed size, independent of any window: the cover at [COVER] px, [Layout.SHEET_EXTENT] covers of mirror on every side.
 * The mirrors are soft (colour and light, not a picture, user 12-01): blur grows quickly from the cover's edge
 * ([blurCurve]), and each side darkens towards its end, the bottom most (70%, the controls sit
 * on it, user 12-03), the top 35%, the sides 40%. The sharp first stretch at the cover's edge is drawn from the
 * full-resolution cover on screen ([EDGE_DP]), so there is no seam where a softer mirror meets the cover.
 */
object MirrorSheet {
    const val COVER = 256
    val EXTENT = (COVER * Layout.SHEET_EXTENT).roundToInt()
    val SIZE = COVER + 2 * EXTENT

    /** Full blur radius at a mirror's far end, in sheet pixels (old: ~104dp under a ~400dp cover). */
    val BLUR_MAX = COVER * 104f / 400f
    const val DARK_BOTTOM = 0.7f
    const val DARK_TOP = 0.35f
    const val DARK_SIDE = 0.4f
    /** The sharp start drawn from the real cover on screen (old MIRROR_EDGE_DP). */
    const val EDGE_DP = 18f

    /** Mirrored once across the nearest edge, row for row; past a whole cover the far row carries on (a second copy would show). */
    private fun reflect(i: Int, n: Int): Int = when {
        i < 0 -> (-1 - i).coerceAtMost(n - 1)
        i >= n -> (2 * n - 1 - i).coerceAtLeast(0)
        else -> i
    }

    /** How far out of the cover (0 at its edge, 1 at the sheet's edge) and how dark, for sheet pixel (x, y). */
    private fun reach(x: Int, y: Int): Pair<Float, Float> {
        val cx = x - EXTENT
        val cy = y - EXTENT
        val dx = if (cx < 0) -cx else if (cx >= COVER) cx - COVER + 1 else 0
        val dy = if (cy < 0) -cy else if (cy >= COVER) cy - COVER + 1 else 0
        val t = max(dx, dy) / EXTENT.toFloat()
        val tx = dx / EXTENT.toFloat()
        val ty = dy / EXTENT.toFloat()
        val darkY = if (cy >= COVER) DARK_BOTTOM else DARK_TOP
        val dark = max(DARK_SIDE * curve(tx), darkY * curve(ty))
        return t.coerceIn(0f, 1f) to dark
    }

    fun curve(t: Float) = t.coerceIn(0f, 1f).let { it * it }

    /**
     * Blur along a mirror: it comes in quickly past the sharp start and is near full by a third of the way, so the
     * mirror reads as colour and light, not a picture (user 12-01 "미러하니까 보기 좀 그런데", 12-03 Cider's wash).
     */
    fun blurCurve(t: Float) = 1f - (1f - t.coerceIn(0f, 1f)).let { it * it * it }

    /** [cover] is [COVER]×[COVER] ARGB; the answer is [SIZE]×[SIZE]. */
    fun build(cover: IntArray): IntArray {
        require(cover.size == COVER * COVER)
        val n = SIZE
        val base = IntArray(n * n)
        for (y in 0 until n) {
            val sy = reflect(y - EXTENT, COVER)
            for (x in 0 until n) base[y * n + x] = cover[sy * COVER + reflect(x - EXTENT, COVER)]
        }
        // progressive blur: blurred copies at growing radii, each pixel mixed between the two around its radius
        val radii = Pixels.levelRadii(BLUR_MAX)
        val want = FloatArray(n * n)
        val dark = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val (t, d) = reach(x, y)
            want[y * n + x] = BLUR_MAX * blurCurve(t)
            dark[y * n + x] = d
        }
        val out = base.copyOf()
        var prev = base
        for (l in 1 until radii.size) {
            val r0 = radii[l - 1]
            val r1 = radii[l]
            val cur = base.copyOf()
            Pixels.box3(cur, n, n, r1)
            for (i in out.indices) {
                val r = want[i]
                if (r <= r0 || (r > r1 && l < radii.size - 1)) continue
                out[i] = Pixels.mix(prev[i], cur[i], ((r - r0) / (r1 - r0)).coerceAtMost(1f))
            }
            prev = cur
        }
        for (i in out.indices) if (dark[i] > 0f) out[i] = Pixels.scale(out[i], 1f - dark[i])
        // the cover itself, untouched
        for (y in 0 until COVER) System.arraycopy(cover, y * COVER, out, (y + EXTENT) * n + EXTENT, COVER)
        Pixels.dither(out, n)
        return out
    }

    /** Mean absolute difference between neighbours in a row band: how sharp a part of the sheet is (tests). */
    fun detail(px: IntArray, y0: Int, y1: Int): Float {
        var s = 0L; var c = 0
        for (y in y0 until y1) for (x in EXTENT + 1 until EXTENT + COVER) {
            val a = px[y * SIZE + x]; val b = px[y * SIZE + x - 1]
            s += abs(Pixels.r(a) - Pixels.r(b)) + abs(Pixels.g(a) - Pixels.g(b)); c++
        }
        return s / c.toFloat()
    }
}
