package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.oneuibook.siren.next.look.CoverGround.Companion.SIDE
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One of a [CoverGround]'s pictures while it is made, in memory and beside the screen's thread; the PC's own is in desktopMain. */
internal class GroundPixels private constructor(private val px: IntArray) {
    fun colour(x: Int, y: Int): Int = px[y * SIDE + x]

    /** [what] laid over it. */
    fun under(what: Color): GroundPixels {
        val a = what.alpha
        val r = what.red * 255f * a; val g = what.green * 255f * a; val b = what.blue * 255f * a
        for (i in px.indices) {
            val c = px[i]
            px[i] = argb((c shr 16 and 255) * (1f - a) + r, (c shr 8 and 255) * (1f - a) + g, (c and 255) * (1f - a) + b)
        }
        return this
    }

    fun copy() = GroundPixels(px.clone())

    fun done(): ImageBitmap = Bitmap.createBitmap(px, SIDE, SIDE, Bitmap.Config.ARGB_8888).also { it.setHasAlpha(false); it.prepareToDraw() }.asImageBitmap()

    /** The cover they are made from. */
    class Source(private val px: IntArray) {
        /** The cover as a square of [SIDE] px, blurred by [soft] of its side, its colours [colour] as strong. */
        fun blurred(soft: Float, colour: Float): GroundPixels {
            val out = IntArray(px.size) { i ->
                val c = px[i]
                val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
                val grey = (0.2126f * r + 0.7152f * g + 0.0722f * b) * (1f - colour)
                argb(grey + r * colour, grey + g * colour, grey + b * colour)
            }
            // (three boxes that spread as far as the bell of that width)
            val wide = SIDE * soft
            Blur.box3(out, SIDE, SIDE, ((sqrt(4f * wide * wide + 1f) - 1f) / 2f).roundToInt())
            return GroundPixels(out)
        }
    }

    companion object {
        fun <T> from(cover: Bitmap, make: (Source) -> T): T {
            val small = Bitmap.createScaledBitmap(cover, SIDE, SIDE, true)
            return make(Source(IntArray(SIDE * SIDE).also { small.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }))
        }

        private fun argb(r: Float, g: Float, b: Float): Int = (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
        private fun ch(v: Float) = v.roundToInt().coerceIn(0, 255)
    }
}
