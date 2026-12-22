package com.oneuibook.siren.next.look

import com.oneuibook.siren.next.art.Pixels
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The Canvas clip's ambient glow over the rest of the stage (docs/CANVAS_PLAN.md 4.3; user 12-07 "youtube 전체화면
 * 앰비언트"): the clip's own colours, read from a tiny frame, laid where the clip stands and run out past its edges, then
 * blurred wide and darkened with the distance from the clip. Pure: a frame's pixels in, the glow's pixels out, on a grid
 * of [CELLS] across the stage's long side, drawn scaled up with filtering.
 */
object Ambient {
    const val CELLS = 64
    /** The blur's radius, a share of the stage's long side. */
    const val BLUR = 0.045f
    const val SATURATION = 1.25f
    /**
     * Brightness at the clip's edge and far from it; half way at [MID] of the clip's long side. At the edge the clip's own
     * light, so no step there (0.0.16 C4, was 0.80).
     */
    const val NEAR = 1.0f
    const val FAR = 0.34f
    const val MID = 0.25f
    /** A new glow replaces the last over this long (no flicker), and frames are read this often. */
    const val FADE_MS = 250L
    const val EVERY_MS = 250L

    class Glow(val px: IntArray, val w: Int, val h: Int)

    /**
     * The clip's frames as one (b84, user 12-12 "앰비언트 모든 화면에서 실시간 제거하고 걍 평균값 블러 하나만 띄우기"):
     * each pixel the average of that pixel over all [frames], so the glow is made once per clip and stays, never
     * following the clip's moving colours. Null when there are none.
     */
    fun average(frames: List<IntArray>): IntArray? {
        val n = frames.size
        if (n == 0) return null
        val len = frames.minOf { it.size }
        val out = IntArray(len)
        for (i in 0 until len) {
            var a = 0L; var r = 0L; var g = 0L; var b = 0L
            for (f in frames) { val c = f[i]; a += (c ushr 24) and 0xFF; r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF }
            out[i] = ((a / n).toInt() shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        }
        return out
    }

    /** The grid's size for a [sw] × [sh] stage. */
    fun grid(sw: Float, sh: Float): Pair<Int, Int> {
        val cell = max(sw, sh) / CELLS
        return max(1, ceil(sw / cell).toInt()) to max(1, ceil(sh / cell).toInt())
    }

    /** The most [strength] the settings give (12-08 앰비언트 강도, 200 %). */
    const val STRENGTH_MAX = 2f

    /**
     * Brightness at [d] (px) from the clip, whose long side is [clipLong]. [strength] (12-08 앰비언트 강도) scales the far
     * brightness only: at the edge it is always [NEAR], the clip's own light, so no step there; 1 = the built-in glow.
     */
    fun light(d: Float, clipLong: Float, strength: Float = 1f): Float {
        if (d <= 0f) return NEAR
        val far = FAR * strength.coerceIn(0f, STRENGTH_MAX)
        val x = d / max(1f, clipLong * MID)
        return far + (NEAR - far) / (1f + x * x)
    }

    /**
     * The glow for a stage [sw] × [sh] (px) with the clip at [l],[t],[r],[b] in it (it may reach past the stage), from a
     * [fw] × [fh] frame of the clip, [strength] strong away from it ([light]).
     */
    fun make(frame: IntArray, fw: Int, fh: Int, sw: Float, sh: Float, l: Float, t: Float, r: Float, b: Float, strength: Float = 1f): Glow {
        val (gw, gh) = grid(sw, sh)
        val cx = sw / gw; val cy = sh / gh
        val px = IntArray(gw * gh)
        val cw = max(1f, r - l); val ch = max(1f, b - t)
        for (y in 0 until gh) for (x in 0 until gw) {
            // (the cell's middle in the clip's own place, held to its edge: the edge's colours run on outwards)
            val u = (((x + 0.5f) * cx - l) / cw).coerceIn(0f, 1f)
            val v = (((y + 0.5f) * cy - t) / ch).coerceIn(0f, 1f)
            val fx = min(fw - 1, (u * fw).toInt()); val fy = min(fh - 1, (v * fh).toInt())
            px[y * gw + x] = saturate(frame[fy * fw + fx], SATURATION)
        }
        val radius = max(1, (BLUR * CELLS).toInt())
        Pixels.box3(px, gw, gh, radius)
        val long = max(cw, ch)
        for (y in 0 until gh) for (x in 0 until gw) {
            val mx = (x + 0.5f) * cx; val my = (y + 0.5f) * cy
            val dx = max(0f, max(l - mx, mx - r)); val dy = max(0f, max(t - my, my - b))
            val i = y * gw + x
            px[i] = Pixels.scale(px[i], light(sqrt(dx * dx + dy * dy), long, strength))
        }
        return Glow(px, gw, gh)
    }

    /** [c] with its saturation times [k] (around its own grey). */
    fun saturate(c: Int, k: Float): Int {
        val r = Pixels.r(c); val g = Pixels.g(c); val b = Pixels.b(c)
        val grey = 0.299f * r + 0.587f * g + 0.114f * b
        return Pixels.argb((grey + (r - grey) * k).toInt(), (grey + (g - grey) * k).toInt(), (grey + (b - grey) * k).toInt())
    }
}
