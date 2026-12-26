package com.oneuibook.siren.next.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * How strongly the seek bar's wave shows: the form's own [row] (flat on the raised block), times [playing] (it eases out on
 * pause), none while scrubbing or with the setting [on] off (now-playing bar §2, user 12-20 "재생바 물결효과도 끌수 있게").
 */
object SeekWave {
    fun k(row: Float, playing: Float, scrubbing: Boolean, on: Boolean): Float = if (!on || scrubbing) 0f else row * playing

    /** The wave's height over the line, dp; what it does under it, and the handle with its glow under a finger, is less. */
    const val HEIGHT = 23f
}

/**
 * The three layers of the wave over the played part of a seek bar, [len] px long on the line [y]: at most [height] px high, [wave] of
 * it (0: none), as it stands at [now] (ms). One for the phone's plateau and the PC's bars.
 */
fun DrawScope.seekWave(len: Float, y: Float, height: Float, wave: Float, now: Long, accent: Color) = seekWave(len, y, height, wave, now, accent, null)

internal fun DrawScope.seekWave(len: Float, y: Float, height: Float, wave: Float, now: Long, accent: Color, lift: WaveLift?) {
    if (wave <= 0.001f || len <= 0f) return
    val phase = (now % 3_600_000L) / 1000.0 * 2.7
    val light = mix(accent, Color.White, 0.5f)
    val cols = listOf(light.copy(alpha = 112 / 255f), Color.White.copy(alpha = 144 / 255f), accent.copy(alpha = 144 / 255f))
    for (layer in 0 until 3) {
        val amp = min(height * (1 - layer * .14f) * wave, len * 0.5f)
        drawPath(wavePath(len, y, amp, phase, layer, lift), cols[layer])
    }
}

/** One wave layer over the played part (old MediaWave height, eased at both ends). */
internal fun waveHeight(t: Double, phase: Double, layer: Int): Pair<Float, Float> {
    val angle = PI * t
    val frequency = PI * (4.2 + layer * .6)
    val osc = frequency * t - phase * (1 + layer * .12) + layer * 1.8
    val env = sin(angle)
    val level = .71 + .29 * sin(osc)
    val slope = PI * sin(2 * angle) * level + env * env * .29 * frequency * cos(osc)
    return (env * env * level).toFloat() to slope.toFloat()
}

/**
 * b68 item 4 (user 12-07 23:18 KST "그걸로 하고": the wave kept low only where the artist's name is): over the name's
 * drawn width ([x0]..[x1], px from the bar's left) the wave rises at most [cap] px above the line (to 2dp under the
 * letters' foot); over [fade] px on either side it goes back to its own height, without a step (smoothstep). One rule for
 * every card (W3): where the cap is above the wave's own height (the bar far from the artist's line) nothing changes.
 */
internal class WaveLift(val x0: Float, val x1: Float, val cap: Float, val fade: Float, private val also: WaveLift? = null) {
    /** This and [o] together (§1: the artist's name and the output's on one line): the lower of the two everywhere. */
    fun and(o: WaveLift?): WaveLift = if (o == null) this else WaveLift(x0, x1, cap, fade, also?.and(o) ?: o)

    /** The share of [amp] the wave may rise to at [x]. */
    fun k(x: Float, amp: Float): Float = minOf(own(x, amp), also?.k(x, amp) ?: 1f)

    private fun own(x: Float, amp: Float): Float {
        if (amp <= 0f || amp <= cap) return 1f
        val low = (cap / amp).coerceIn(0f, 1f)
        val d = if (x < x0) x0 - x else if (x > x1) x - x1 else 0f
        if (d >= fade) return 1f
        val e = d / fade
        return low + (1f - low) * e * e * (3f - 2f * e)
    }

    companion object {
        /** Under the letters' foot, dp. */
        const val GAP_DP = 2f
        /** The way back to the wave's own height on either side of the name, dp. */
        const val FADE_DP = 20f

        /**
         * From the artist's box ([artist], dp in the card), the name's drawn width [textW], its line's height [lineH] and
         * baseline [baseline] (dp, the line centred up and down in its box as [Label] lays it) and the bar's box [bar] (its
         * line through the middle): the lift in the bar canvas's px, or null when the name is not over the bar. The letters'
         * foot = the baseline + half the descent (most letters end at the baseline; g, y, p half way down).
         */
        fun of(artist: com.oneuibook.siren.next.layout.Box, textW: Float, lineH: Float, baseline: Float,
               bar: com.oneuibook.siren.next.layout.Box, density: Float): WaveLift? {
            if (textW <= 0f) return null
            val top = artist.cy - lineH / 2f
            val foot = top + baseline + (lineH - baseline) * 0.5f
            val line = bar.cy
            val capDp = line - foot - GAP_DP
            val l = artist.l - bar.l
            val r = l + textW
            if (r <= 0f || l >= bar.w) return null
            return WaveLift(l * density, r * density, maxOf(0f, capDp) * density, FADE_DP * density)
        }
    }
}

/** The wave layer's points: x, y and the two control points' y of the curve that ends there (index 0 = the start). */
internal fun wavePoints(length: Float, base: Float, amp: Float, phase: Double, layer: Int, lift: WaveLift? = null): FloatArray {
    val samples = max(16, min(64, (length / 40f).toInt() + 1))
    val step = 1f / samples
    val out = FloatArray((samples + 1) * 4)
    val h = max(0.5f, length * step / 8f)
    fun kAt(x: Float) = lift?.k(x, amp) ?: 1f
    fun dkAt(x: Float) = if (lift == null) 0f else (lift.k(x + h, amp) - lift.k(x - h, amp)) / (2f * h)
    val (lv0, s0) = waveHeight(0.0, phase, layer)
    var prevSlope = kAt(0f) * s0 + lv0 * dkAt(0f) * length
    var px = 0f
    var py = base
    var pk = kAt(0f)
    out[0] = 0f; out[1] = base; out[2] = base; out[3] = base
    for (i in 1..samples) {
        val t = i * step
        val (lv, slope) = waveHeight(t.toDouble(), phase, layer)
        val nx = length * t
        val k = kAt(nx)
        // (the slope of amp · k(x) · level(t): k's own slope too, so the curve bends smoothly into the low part)
        val sl = k * slope + lv * dkAt(nx) * length
        val ny = base - amp * k * lv
        val ceil = base - amp * max(pk, k)
        out[i * 4] = nx
        out[i * 4 + 1] = ny
        out[i * 4 + 2] = (py - amp * prevSlope * step / 3f).coerceIn(ceil, base)
        out[i * 4 + 3] = (ny + amp * sl * step / 3f).coerceIn(ceil, base)
        px = nx; py = ny; prevSlope = sl; pk = k
    }
    return out
}

private fun wavePath(length: Float, base: Float, amp: Float, phase: Double, layer: Int, lift: WaveLift? = null): Path {
    val pts = wavePoints(length, base, amp, phase, layer, lift)
    val out = Path()
    val n = pts.size / 4
    out.moveTo(0f, base)
    for (i in 1 until n) {
        val px = pts[(i - 1) * 4]
        val nx = pts[i * 4]
        val third = (nx - px) / 3f
        out.cubicTo(px + third, pts[i * 4 + 2], nx - third, pts[i * 4 + 3], nx, pts[i * 4 + 1])
    }
    out.close()
    return out
}
