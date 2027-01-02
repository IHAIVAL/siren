package com.oneuibook.siren.next.ui

import androidx.compose.ui.graphics.ImageBitmap
import com.oneuibook.siren.next.art.Art

/**
 * 2.0.0 b68 D1–D7 (user's card 12-07 23:48 KST, "저절로 넘어갈 때만"; docs bitchord-album-transition.md, written anew from
 * its behaviour and numbers, nothing of BitChord's GPL code): a song that changes without a slide (it ended, or another
 * device changed it) dissolves into the next in blotches: the leaving stage (its background, its cover and mirror as one
 * piece, or its clip's last picture) over the new one, a value-noise mask sweeping it away over [MS].
 *
 *  - D2 the pair is fixed at the change: the leaving art / picture is taken once and the incoming is the stage as it is;
 *  - D3 three octaves of value noise, [CELLS] cells across the cover, [SOFT] soft edge, a new seed each time; Android 13
 *    and later only (a runtime shader), else, with reduced motion or saving power, a plain cross-fade of [FADE_MS];
 *  - D5 [MS] long, on the frame clock, never back; smoothstep with a quarter straight line; a new change during one
 *    starts a new one from where the stage is;
 *  - D6 a clip leaves as its last picture; the new clip opens under it.
 */
class Dissolve(
    val leaving: Art?, val picture: ImageBitmap?, val clip: com.oneuibook.siren.next.art.Clip?, val seed: Float, val masked: Boolean,
    /**
     * 2.8.0 (ArtChange): the style this change runs (the noise mask is [ArtChange.Style.BLOTCH]'s alone, [masked]), the
     * way the song went (+1 the next, −1 the one before: push and wipe go that way) and its length.
     */
    val style: ArtChange.Style = if (masked) ArtChange.Style.BLOTCH else ArtChange.Style.FADE,
    val dir: Int = 1,
    val ms: Int = if (masked) MS else FADE_MS,
    /** How the leaving song's own video stood ([com.oneuibook.siren.next.layout.VideoPlace]); null: the cover did. */
    val at: com.oneuibook.siren.next.layout.VideoPlace.At? = null,
    /** How far the leaving song's record was turned ([Turntable]): it goes as it stood. */
    val turn: Float = 0f,
) {
    /** 2.0.1 D8: this dissolve's own progress (0..1 straight, on the frame clock), 0 on the frame the song changes. */
    val k = androidx.compose.animation.core.Animatable(0f)

    /** From 0 to 1 in its [ms], straight; in the frame record as a song's change. */
    suspend fun run() {
        val m = com.oneuibook.siren.next.ci.FrameStats.besideBegan("song change, ${style.key}")
        try { k.animateTo(1f, androidx.compose.animation.core.tween(ms, easing = androidx.compose.animation.core.LinearEasing)) }
        finally { com.oneuibook.siren.next.ci.FrameStats.moveEnded(m) }
    }

    private var knotsFor: Pair<Float, Float>? = null
    private var knotsNow = FloatArray(0)

    /** 2.0.1 D11: the progress on the first frame the dissolve was drawn (-1 before it). */
    var firstK = -1f

    /** D11, for the self test: the share still leaving at progress [t] (0..1 after the curve) by the mask's own sums. */
    fun leftAt(t: Float): Float {
        if (!masked) return 1f - t
        val (wc, hc) = knotsFor ?: (CELLS to CELLS)
        val k = knots(wc, hc)
        val nx = 48; val ny = (48 * hc / wc).toInt().coerceIn(12, 120)
        var sum = 0f
        for (j in 0 until ny) for (i in 0 until nx) sum += alpha(even(noise((i + 0.37f) / nx * wc, (j + 0.61f) / ny * hc, seed), k), t)
        return sum / (nx * ny)
    }

    /** D11: the self test's line for this dissolve. */
    fun line(): String {
        val f = if (firstK < 0f) "never drawn" else "%.0f %%".format(java.util.Locale.US, 100f * leftAt(curve(firstK)))
        val w = listOf(0.25f, 0.5f, 0.75f).joinToString(" / ") { "%.0f".format(java.util.Locale.US, 100f * (1f - leftAt(it))) }
        if (style != ArtChange.Style.BLOTCH && style != ArtChange.Style.FADE)
            return "${style.key} ${if (dir < 0) "back" else "on"} $ms ms: first frame at " +
                (if (firstK < 0f) "never drawn" else "%.0f %%".format(java.util.Locale.US, 100f * firstK))
        return (if (masked) "dissolve" else "cross-fade") + ": first frame covered $f, wiped at 25 / 50 / 75 % = $w %"
    }

    /** 2.0.1 D9: this picture's nine noise quantiles for a mask [wCells] by [hCells] cells, made once per size. */
    fun knots(wCells: Float, hCells: Float): FloatArray {
        val key = wCells to hCells
        if (knotsFor != key) { knotsNow = knots(wCells, hCells, seed); knotsFor = key }
        return knotsNow
    }

    companion object {
        const val MS = 1400
        const val FADE_MS = 400
        const val CELLS = 2.6f
        const val SOFT = 0.20f

        /** The eased progress for a straight [t] 0..1: smoothstep with a quarter straight line (D5). */
        fun curve(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return 0.75f * x * x * (3f - 2f * x) + 0.25f * x
        }

        /**
         * Whether a song change dissolves (D1): not after a slide, a song before it shown, art for both, the player open,
         * animations on.
         */
        fun wanted(slid: Boolean, hadSong: Boolean, leavingArt: Boolean, incomingArt: Boolean, open: Boolean, animations: Boolean): Boolean =
            !slid && hadSong && leavingArt && incomingArt && open && animations

        /** The mask's shader (AGSL): alpha 1 where the leaving stage still shows at threshold [th] (see [threshold]). */
        const val AGSL = """
            uniform float2 size;
            uniform float th;
            uniform float seed;
            uniform float cells;
            uniform float soft;
            uniform float4 qa;
            uniform float4 qb;
            uniform float q8;
            float hash(float2 p) {
                p = fract(p * float2(123.34, 456.21) + seed);
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }
            float vnoise(float2 p) {
                float2 i = floor(p);
                float2 f = fract(p);
                float a = hash(i);
                float b = hash(i + float2(1.0, 0.0));
                float c = hash(i + float2(0.0, 1.0));
                float d = hash(i + float2(1.0, 1.0));
                float2 u = f * f * (3.0 - 2.0 * f);
                return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
            }
            float seg(float n, float lo, float hi, float base) {
                return base + 0.125 * clamp((n - lo) / max(hi - lo, 1e-5), 0.0, 1.0);
            }
            float even(float n) {
                if (n < qa.y) return seg(n, qa.x, qa.y, 0.0);
                if (n < qa.z) return seg(n, qa.y, qa.z, 0.125);
                if (n < qa.w) return seg(n, qa.z, qa.w, 0.25);
                if (n < qb.x) return seg(n, qa.w, qb.x, 0.375);
                if (n < qb.y) return seg(n, qb.x, qb.y, 0.5);
                if (n < qb.z) return seg(n, qb.y, qb.z, 0.625);
                if (n < qb.w) return seg(n, qb.z, qb.w, 0.75);
                return seg(n, qb.w, q8, 0.875);
            }
            half4 main(float2 xy) {
                float2 p = xy / size.x * cells;
                float n = (0.5 * vnoise(p) + 0.25 * vnoise(p * 2.03 + 7.1) + 0.125 * vnoise(p * 4.01 + 3.3)) / 0.875;
                float a = smoothstep(th - soft, th + soft, even(n));
                return half4(0.0, 0.0, 0.0, a);
            }
        """

        /** The mask's alpha at an evened noise value [u] (0..1, see [even]) and progress [t] (the shader's own sum, for the tests). */
        fun alpha(u: Float, t: Float): Float {
            val th = threshold(t)
            val lo = th - SOFT; val hi = th + SOFT
            val x = ((u - lo) / (hi - lo)).coerceIn(0f, 1f)
            return x * x * (3f - 2f * x)
        }

        // ---- 2.0.1 D9 (b69 item 7, "자동전환 1초 튐"): the blotches spread evenly in time. The three octaves' sum sits
        // round 0.5 (nine tenths of it in 0.26..0.74), and with few cells across one picture's own spread differs again, so
        // a straight threshold found almost nothing to wipe for the first and last 0.55 s and wiped it all in 0.2 s. Now
        // the noise is first evened by this picture's own nine quantiles (made on the CPU from the same sums at the
        // change), and the threshold is the one that wipes the share [t] of an even spread, soft edge and all. ----

        /** The noise's octave sum at cell coordinates ([x], [y]) for [seed], in floats as the shader sums it. */
        fun noise(x: Float, y: Float, seed: Float): Float =
            (0.5f * vnoise(x, y, seed) + 0.25f * vnoise(x * 2.03f + 7.1f, y * 2.03f + 7.1f, seed) +
                0.125f * vnoise(x * 4.01f + 3.3f, y * 4.01f + 3.3f, seed)) / 0.875f

        private fun fract(v: Float) = v - kotlin.math.floor(v)
        private fun hash(ix: Float, iy: Float, seed: Float): Float {
            var px = fract(ix * 123.34f + seed); var py = fract(iy * 456.21f + seed)
            val d = px * (px + 45.32f) + py * (py + 45.32f)
            px += d; py += d
            return fract(px * py)
        }
        private fun vnoise(x: Float, y: Float, seed: Float): Float {
            val ix = kotlin.math.floor(x); val iy = kotlin.math.floor(y)
            val fx = x - ix; val fy = y - iy
            val a = hash(ix, iy, seed); val b = hash(ix + 1f, iy, seed)
            val c = hash(ix, iy + 1f, seed); val d = hash(ix + 1f, iy + 1f, seed)
            val ux = fx * fx * (3f - 2f * fx); val uy = fy * fy * (3f - 2f * fy)
            val top = a + (b - a) * ux; val bot = c + (d - c) * ux
            return top + (bot - top) * uy
        }

        /** The nine quantiles (0, 1/8 .. 1) of the noise over a picture [wCells] by [hCells] cells for [seed]. */
        fun knots(wCells: Float, hCells: Float, seed: Float): FloatArray {
            val nx = 64
            val ny = (64f * hCells / wCells.coerceAtLeast(0.01f)).toInt().coerceIn(16, 160)
            val v = FloatArray(nx * ny)
            for (j in 0 until ny) for (i in 0 until nx)
                v[j * nx + i] = noise((i + 0.5f) / nx * wCells, (j + 0.5f) / ny * hCells, seed)
            v.sort()
            return FloatArray(9) { q -> if (q == 0) 0f else if (q == 8) 1f else v[(q * v.size / 8).coerceAtMost(v.size - 1)] }
        }

        /** [n] evened by the picture's [k]nots: the share of the picture whose noise is below [n]. */
        fun even(n: Float, k: FloatArray): Float {
            for (q in 1..8) if (n < k[q] || q == 8) {
                val lo = k[q - 1]; val hi = k[q]
                return (q - 1) * 0.125f + 0.125f * ((n - lo) / (hi - lo).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
            }
            return 1f
        }

        private const val STEPS = 512
        /** The share of an even spread wiped at threshold th, for th from -SOFT to 1 + SOFT. */
        private val wiped: FloatArray by lazy {
            FloatArray(STEPS + 1) { i ->
                val th = -SOFT + (1f + 2f * SOFT) * i / STEPS
                var sum = 0f
                val m = 400
                for (j in 0 until m) {
                    val u = (j + 0.5f) / m
                    val x = ((u - th + SOFT) / (2f * SOFT)).coerceIn(0f, 1f)
                    sum += 1f - x * x * (3f - 2f * x)
                }
                sum / m
            }
        }

        /** The threshold that wipes the share [t] of an even spread: -SOFT (nothing) at 0, 1 + SOFT (all) at 1. */
        fun threshold(t: Float): Float {
            if (t <= 0f) return -SOFT
            if (t >= 1f) return 1f + SOFT
            val w = wiped
            var lo = 0; var hi = STEPS
            while (hi - lo > 1) { val mid = (lo + hi) / 2; if (w[mid] < t) lo = mid else hi = mid }
            val f = ((t - w[lo]) / (w[hi] - w[lo]).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            return -SOFT + (1f + 2f * SOFT) * (lo + f) / STEPS
        }
    }
}
