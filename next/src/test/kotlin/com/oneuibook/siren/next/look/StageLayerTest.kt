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
 *
 * §11-5 F1: and none is needed ([MeltedSheet]): the sheet and its melts are one paint. The layer rounded to 8 bits after each melt, the
 * paint rounds once. With room for more than 8 bits both are the same picture; in 8 they are [OFF] of 255 apart, wherever the cover is and
 * however strong the mirrors are, and at one place in ten thousand at the very most [FAR_OFF].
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

    private fun shot(as_: Trial?, draw: () -> Unit): Pair<IntArray, Int> {
        Trial.set(setOfNotNull(as_))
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
                val (now, n) = shot(Trial.MIRROR_LAYER, whole); val (was, w) = shot(Trial.STAGE_LAYER, whole)
                assertArrayEquals(said, was, now)
                if (m == 0f && k == 1f) without = now
                if (m == 0.5f && k == 1f) { assertEquals("$said: one layer fewer", w - 1, n); assertTrue("$said: the mirrors are seen", !now.contentEquals(without!!)) }
                val ground = { stage.drawGround(c, cover, sheet, where.first, where.second, 1f, one, mirrorK = m) }
                assertArrayEquals("$said, the plateau's ground", shot(Trial.STAGE_LAYER, ground).first, shot(Trial.MIRROR_LAYER, ground).first)
            }
        }
    }

    /** The same drawing with sixteen bits for each colour, its layers' too: nothing is rounded. */
    private val fine = Bitmap.createBitmap(300, 600, Bitmap.Config.RGBA_F16)
    private fun unrounded(as_: Trial?, draw: (Canvas) -> Unit): FloatArray {
        Trial.set(setOfNotNull(as_))
        fine.eraseColor(0); draw(Canvas(fine))
        val all = java.nio.ByteBuffer.allocate(fine.byteCount).order(java.nio.ByteOrder.nativeOrder()).also { fine.copyPixelsToBuffer(it); it.rewind() }.asShortBuffer()
        return FloatArray(all.remaining()) { android.util.Half.toFloat(all.get(it)) }
    }

    /** What is drawn inside [pane], drawn both ways. (A pane that ends in the middle of a pixel had the melts stop one pixel before the sheet: only whole ones are compared.) */
    private fun same(said: String, pane: RectF = RectF(0f, 0f, 300f, 600f), draw: (Canvas) -> Unit) {
        val (now, n) = shot(null) { draw(c) }; val (was, w) = shot(Trial.MIRROR_LAYER) { draw(c) }
        val wide = pane.right.toInt()
        var most = 0; var far = 0
        for (i in now.indices) if (i % 300 < wide) {
            val d = (0..24 step 8).maxOf { kotlin.math.abs((now[i] ushr it and 255) - (was[i] ushr it and 255)) }
            most = maxOf(most, d); if (d > OFF) far++
        }
        val a = unrounded(null, draw); val b = unrounded(Trial.MIRROR_LAYER, draw)
        val apart = a.indices.maxOf { if (it / 4 % 300 < wide) kotlin.math.abs(a[it] - b[it]) * 255f else 0f }
        println("StageLayerTest $said: $most of 255 at the most, $far places more than $OFF; unrounded $apart")
        assertTrue("$said: $most of 255 apart, $far places", most <= FAR_OFF && far <= now.size / 10_000)
        assertTrue("$said: not the same picture, $apart of 255", apart <= 0.5f)
        assertEquals("$said: no layer (there was one)", listOf(0, 1), listOf(n, w))
    }

    @Test fun onePaintIsThePictureOfTheLayer() {
        val pane = RectF(0f, 0f, 300f, 600f)
        // (whole; on its way to the lyrics' corner, at places no pixel begins at; there; a video wider than the cover; past the pane's top)
        val places = listOf("whole" to RectF(0f, 60f, 300f, 360f), "on its way" to RectF(3.3f, 47.7f, 251.9f, 296.3f), "farther" to RectF(9.61f, 31.2f, 170.4f, 191.99f),
            "in the corner" to RectF(16f, 24f, 72f, 80f), "beside" to RectF(60f, 150f, 240f, 330f), "past the top" to RectF(0f, -40f, 300f, 260f), "over all of it" to RectF(-20f, -10f, 320f, 610f))
        for (still in listOf(false, true)) for (one in listOf(true, false)) {
            val stage = Stage(still) { }
            for ((what, at) in places) for (m in listOf(1f, 0.5f, 3f / 255f)) {
                val video = RectF(at).apply { inset(-at.width() / 12f, 0f) }
                same("$what, still $still, one column $one, mirrors $m") { c -> stage.draw(c, cover, sheet, pane, at, 1f, 0f, one, mirrorK = m) }
                if (!still) same("$what, a video's edges, one column $one, mirrors $m") { c -> stage.draw(c, cover, sheet, pane, at, 1f, 0f, one, mirrorK = m, edges = video) }
                if (one) same("$what, still $still, the plateau's ground, mirrors $m") { c -> stage.drawGround(c, cover, sheet, pane, at, 1f, true, mirrorK = m) }
            }
        }
    }

    /** The pane between two places it rests in (the split's handle): the melt beside the cover is there in part. And another cover's sheet on the same stage, and back. */
    @Test fun onTheHandlesWayToo() {
        val stage = Stage { }
        stage.rests = listOf(Stage.Rest(150f, 600f) { 0f to 0f }, Stage.Rest(300f, 600f) { 60f to 60f })
        val quick = MirrorCanvas.build(cover, MirrorCanvas.QUICK_CELL)
        for (w in listOf(150f, 151.5f, 180f, 225f, 290f, 300f)) for (s in listOf(sheet, quick, sheet)) {
            val x = (w - 150f) / 2f
            same("a pane $w wide, a sheet of ${s.cell}", RectF(0f, 0f, w, 600f)) { c -> stage.draw(c, cover, s, RectF(0f, 0f, w, 600f), RectF(x, 100f, x + 150f, 250f), 1f, 0f, false) }
        }
    }

    /** An Android before 13 would draw the sheet unsmoothed in one paint: it keeps the layer. */
    @org.robolectric.annotation.Config(sdk = [32])
    @Test fun beforeAndroid13TheLayerStays() {
        val stage = Stage { }
        val draw = { stage.draw(c, cover, sheet, RectF(0f, 0f, 300f, 600f), RectF(0f, 60f, 300f, 360f), 1f, 0f, true) }
        val (now, n) = shot(null, draw); val (was, w) = shot(Trial.MIRROR_LAYER, draw)
        assertArrayEquals(was, now); assertEquals(listOf(1, 1), listOf(n, w))
    }

    private companion object { const val OFF = 2; const val FAR_OFF = 3 }
}
