package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import com.oneuibook.siren.next.state.Quality

/**
 * The quality line's two moving looks (old PlayerBadge, PORT_PLAN P1), with its values:
 * - the rainbow (Settings > 사운드 > 무지개 음질 글자, off by default, user 12-02 "심심하니 무지개 옵션으로"): muted, the
 *   hues at half saturation mixed 80 % into the letters' own colour (50 % on the light plateau, 2.0.1), a gradient 1.2× the line's width moving 0.35 widths a
 *   second; it wins over the shine;
 * - the shine of a high-resolution file: a soft band of light (#FFF4DC, #6B5A2E on the light plateau) passing over the
 *   letters' own colour at 0.25 widths a second, with a faint 5dp glow.
 * Both move 20 frames a second. Plain: the line's colour as before.
 */
object QualityLook {
    /** Red, orange, yellow, green, cyan, blue, violet, magenta and back to red. */
    val RAINBOW_HUES = floatArrayOf(0f, 30f, 55f, 130f, 190f, 225f, 275f, 320f, 360f)
    const val RAINBOW_MIX = 0.8f
    /**
     * 2.0.1: on the light plateau the hues are mixed only this much into the dark letters (they were 80 %, light pastel
     * letters on a light card, near unreadable on a pink one).
     */
    const val RAINBOW_MIX_LIGHT = 0.5f
    const val FRAME_MS = 50L
    const val LIT = 0xFFFFF4DC.toInt()
    const val LIT_ON_LIGHT = 0xFF6B5A2E.toInt()
    const val GLOW = 0x55FFF4DC
    /** Tests: the light held at this time (ms); -1: the clock. */
    var testMs = -1L

    fun now(): Long = if (testMs >= 0L) testMs else SystemClock.uptimeMillis()

    /**
     * The shine's condition (old AudioInfo.evaluateHiResTier without the bit-perfect output, which 0.20.0 had switched off:
     * PORT_PLAN Q2): the file's own figures, more than 16 bits or 96 kHz and up.
     */
    fun hiRes(q: Quality?): Boolean = q != null && (q.bits > 16 || q.khz >= 96f)

    /** The rainbow's colours over [base] (ARGB); [ink] 0 on the dark plateau … 1 on the light one (darker hues, old v 1 → 0.7). */
    fun rainbow(base: Int, ink: Float): List<Color> {
        val v = 1f + (0.7f - 1f) * ink.coerceIn(0f, 1f)
        val k = RAINBOW_MIX + (RAINBOW_MIX_LIGHT - RAINBOW_MIX) * ink.coerceIn(0f, 1f)
        return RAINBOW_HUES.map { h -> Color(mix(base, android.graphics.Color.HSVToColor(0xE6, floatArrayOf(h, 0.5f, v)), k)) }
    }

    /** The rainbow as it stands now over letters that begin at [x] px in a line [w] px wide. */
    fun brush(w: Float, base: Int, ink: Float, x: Float = 0f): Brush {
        val period = maxOf(1f, w * 1.2f)
        val off = shift(now(), w, period, 0.35) - x
        return Brush.horizontalGradient(rainbow(base, ink), off, off + period, TileMode.Repeated)
    }

    /** Where the moving gradient starts (px) at [ms] for a line [w] wide whose gradient repeats every [period] and moves [speed] widths a second. */
    fun shift(ms: Long, w: Float, period: Float, speed: Double): Float = if (period <= 0f) 0f else ((ms / 1000.0 * w * speed) % period).toFloat()

    /** Old Ui.mix: [a] towards [b] by [t], alpha too. */
    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(s: Int) = ((a ushr s and 255) + ((b ushr s and 255) - (a ushr s and 255)) * k).toInt() shl s
        return ch(24) or ch(16) or ch(8) or ch(0)
    }
}
