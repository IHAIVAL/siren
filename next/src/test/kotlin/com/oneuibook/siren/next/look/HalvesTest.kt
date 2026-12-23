package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player's cover drawn as the album side's small one (docs/COVER_TURN_PLAN.md): its fine lines neither break nor crawl. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HalvesTest {
    /** At its own size the picture itself, whatever its pixels: the first frame is the one before it. Then no step on the way. */
    @Test fun itStartsAsThePlayerDrawsItAndNeverSteps() {
        for (full in listOf(0.4f, 0.65f, 1f, 1.3f, 2.4f)) {
            assertEquals("$full", 0f, Halves.level(full, 1f), 1e-4f)
            var was = 0f
            for (i in 0..860) {
                val l = Halves.level(full, 1f - i / 1000f)
                assertTrue("$full at $i: $was to $l", l >= was - 1e-4f && l - was < 0.03f)
                was = l
            }
        }
        assertEquals(2f, Halves.level(1f, 0.25f), 1e-3f)
        assertEquals(1f, Halves.level(0.5f, 0.25f), 1e-3f)
    }

    /** Lines a pixel wide, white and black: seven times smaller they are grey, on every place they are drawn at. */
    @Test fun fineLinesMeltInsteadOfBreaking() {
        val src = Bitmap.createBitmap(448, 448, Bitmap.Config.ARGB_8888)
        val px = IntArray(448 * 448) { if (it % 448 % 2 == 0) -1 else 0xFF000000.toInt() }
        src.setPixels(px, 0, 448, 0, 0, 448, 448)
        val halves = Halves()
        for (off in listOf(0f, 0.3f, 0.7f)) {
            val out = Bitmap.createBitmap(70, 70, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.translate(off, off); c.scale(1f / 7f, 1f / 7f)
            halves.draw(c, src, RectF(0f, 0f, 448f, 448f), 1f / 7f)
            val row = (4 until 60).map { out.getPixel(it, 30) shr 8 and 255 }
            assertTrue("at $off: ${row.min()} to ${row.max()}", row.max() - row.min() <= 6 && row.min() in 115..140)
        }
    }
}
