package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.look.CoverGround.Companion.SIDE
import org.jetbrains.skia.Bitmap as Pixels
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/** One of a [CoverGround]'s pictures while it is made, by Skia; the phone's own is in androidMain. */
internal class GroundPixels private constructor(private val b: Pixels) {
    fun colour(x: Int, y: Int): Int = b.getColor(x, y)

    /** [what] laid over it. */
    fun under(what: Color): GroundPixels {
        org.jetbrains.skia.Canvas(b).drawRect(Rect.makeWH(SIDE.toFloat(), SIDE.toFloat()), Paint().apply { color = what.toArgb() })
        return this
    }

    fun copy() = GroundPixels(Image.makeFromBitmap(b).use { Pixels.makeFromImage(it) })

    // (one that may still change is copied each time it is drawn)
    fun done(): ImageBitmap = b.setImmutable().asComposeImageBitmap()

    /** The cover they are made from. */
    class Source(private val from: Image) {
        /** The cover as a square of [SIDE] px, blurred by [soft] of its side, its colours [colour] as strong. */
        fun blurred(soft: Float, colour: Float): GroundPixels {
            val all = Rect.makeWH(SIDE.toFloat(), SIDE.toFloat())
            val paint = Paint().apply {
                colorFilter = ColorFilter.makeMatrix(saturation(colour))
                imageFilter = ImageFilter.makeBlur(SIDE * soft, SIDE * soft, FilterTileMode.CLAMP)
            }
            return Surface.makeRasterN32Premul(SIDE, SIDE).use { to ->
                to.canvas.drawImageRect(from, Rect.makeWH(from.width.toFloat(), from.height.toFloat()), all, SamplingMode.LINEAR, paint, true)
                GroundPixels(to.makeImageSnapshot().use { Pixels.makeFromImage(it) })
            }
        }

        private fun saturation(s: Float): ColorMatrix {
            val r = 0.2126f * (1 - s); val g = 0.7152f * (1 - s); val b = 0.0722f * (1 - s)
            return ColorMatrix(r + s, g, b, 0f, 0f, r, g + s, b, 0f, 0f, r, g, b + s, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        }
    }

    companion object {
        fun <T> from(cover: Bitmap, make: (Source) -> T): T = Image.makeFromBitmap(cover.asImageBitmap().asSkiaBitmap()).use { make(Source(it)) }
    }
}
