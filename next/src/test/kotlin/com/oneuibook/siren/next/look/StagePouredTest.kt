package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * 2.0.3 M1–M3 (RenderThread sample of 2.0.2: Stage.poured → Blur.box3 on the main thread, frame after frame, while the
 * lyrics page's plateau dipped): the plateau's ground is drawn in the plateau's coordinates, so moving the plateau moves
 * the pane and the cover's place alike; the poured page is blurred once, not once a frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StagePouredTest {
    @Test fun movingThePlateauBlursThePouredPageOnce() {
        val cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 80, 40)) }
        val out = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val stage = Stage { }
        Stage.pouredMade.set(0)
        // (the plateau dips 12dp and comes back, a pixel a frame: the pane and the cover's place in its coordinates move together)
        for (dy in (0..30) + (30 downTo 0)) {
            val pane = RectF(-20f, -500f - dy, 380f, 300f - dy)
            val pourAt = RectF(40f, -460f - dy, 320f, -180f - dy)
            stage.drawGround(c, cover, null, pane, pourAt, 2f, phone = true, pour = 1f, pourAt = pourAt)
        }
        assertEquals("blurred once", 1, Stage.pouredMade.get())
        // (another cover, or the cover at another place on the page: made again)
        stage.drawGround(c, cover, null, RectF(-20f, -500f, 380f, 300f), RectF(40f, -400f, 320f, -120f), 2f, phone = true, pour = 1f,
            pourAt = RectF(40f, -400f, 320f, -120f))
        assertEquals(2, Stage.pouredMade.get())
    }
}
