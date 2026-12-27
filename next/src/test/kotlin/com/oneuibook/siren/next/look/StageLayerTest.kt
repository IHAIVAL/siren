package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND5_PLAN.md §10-4: the mirrors of a cover on their way in or out were drawn into two layers off the screen, the
 * outer one for their strength, the inner one for their melting edges. One does both, and what is seen is the same to the pixel:
 * the player's stage, the plateau's ground and a still stage (a shared card), on a one-column pane and beside.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StageLayerTest {
    private val out = Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888)
    private var layers = 0
    private val c = object : Canvas(out) {
        override fun saveLayer(bounds: RectF?, paint: Paint?): Int { layers++; return super.saveLayer(bounds, paint) }
        override fun saveLayerAlpha(bounds: RectF?, alpha: Int): Int { layers++; return super.saveLayerAlpha(bounds, alpha) }
    }
    private val cover = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 128) for (x in 0 until 128) setPixel(x, y, Color.HSVToColor(floatArrayOf((x * 5 + y * 3) % 360f, 0.5f + x / 256f, if ((x / 9 + y / 7) % 2 == 0) 0.9f else 0.35f)))
    }
    private val sheet = MirrorCanvas.build(cover)

    @Before fun inline() { Stage.inline = true; MusicBackgroundEffect.inline = true }
    @After fun back() { Stage.inline = false; MusicBackgroundEffect.inline = false; Trial.set(emptySet()) }

    private fun shot(old: Boolean, draw: () -> Unit): Pair<IntArray, Int> {
        Trial.set(if (old) setOf(Trial.STAGE_LAYER) else emptySet())
        out.eraseColor(0); layers = 0; draw()
        return IntArray(300 * 600).also { out.getPixels(it, 0, 300, 0, 0, 300, 600) } to layers
    }

    @Test fun oneLayerIsThePictureOfTheTwo() {
        val phone = RectF(0f, 0f, 300f, 600f) to RectF(0f, 60f, 300f, 360f); val beside = RectF(0f, 0f, 300f, 600f) to RectF(60f, 150f, 240f, 330f)
        for (still in listOf(false, true)) for ((where, one) in listOf(phone to true, beside to false)) {
            val stage = Stage(still) { }
            var without: IntArray? = null
            for (m in listOf(0f, 0.01f, 0.37f, 0.5f, 0.93f, 0.9985f, 1f)) for (k in listOf(1f, 0.6f)) {
                val said = "still $still, one column $one, mirrors $m, stage $k"
                val whole = { stage.draw(c, cover, sheet, where.first, where.second, 1f, 0f, one, k = k, mirrorK = m) }
                val (now, n) = shot(false, whole); val (was, w) = shot(true, whole)
                assertArrayEquals(said, was, now)
                if (m == 0f && k == 1f) without = now
                if (m == 0.5f && k == 1f) { assertEquals("$said: one layer fewer", w - 1, n); assertTrue("$said: the mirrors are seen", !now.contentEquals(without!!)) }
                val ground = { stage.drawGround(c, cover, sheet, where.first, where.second, 1f, one, mirrorK = m) }
                assertArrayEquals("$said, the plateau's ground", shot(true, ground).first, shot(false, ground).first)
            }
        }
    }
}
