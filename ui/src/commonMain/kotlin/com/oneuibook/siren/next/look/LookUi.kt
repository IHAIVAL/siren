package com.oneuibook.siren.next.look

import android.animation.TimeInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The few helpers of the old Ui.java the ported drawing code uses (same arithmetic). */
object Ui {
    @JvmField val STANDARD: TimeInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
    /** The theme the drawing is for (set by the player; the old app's Ui.dark). */
    @JvmField var dark: Boolean = false

    fun alpha(color: Int, a: Float): Int = ((android.graphics.Color.alpha(color) * max(0f, min(1f, a))).roundToInt() shl 24) or (color and 0xFFFFFF)

    fun mix(a: Int, b: Int, t0: Float): Int {
        val t = max(0f, min(1f, t0))
        val ar = (a shr 16) and 255; val ag = (a shr 8) and 255; val ab = a and 255; val aa = a ushr 24
        val br = (b shr 16) and 255; val bg = (b shr 8) and 255; val bb = b and 255; val ba = b ushr 24
        return ((aa + (ba - aa) * t).toInt() shl 24) or ((ar + (br - ar) * t).toInt() shl 16) or
            ((ag + (bg - ag) * t).toInt() shl 8) or (ab + (bb - ab) * t).toInt()
    }

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    fun clamp(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v
}
