package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * docs/STUTTER_ROUND5_PLAN.md §11-5 F1 on the PC, whose paints and shaders are Siren's own in Android's names: the mirror and its melts as
 * one paint are the picture they were in a layer. (The phone's own is held to it in StageLayerTest.)
 */
class MeltedSheetTest {
    private val w = 300; private val h = 600
    private val cover = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 128) for (x in 0 until 128) setPixel(x, y, Color.rgb((x * 5 + y * 3) % 256, 40 + x, if ((x / 9 + y / 7) % 2 == 0) 230 else 90))
    }
    private val sheet = MirrorCanvas.build(cover)

    @Before fun inline() { Stage.inline = true; MusicBackgroundEffect.inline = true }
    @After fun back() { Stage.inline = false; MusicBackgroundEffect.inline = false; Trial.set(emptySet()) }

    private fun shot(as_: Trial?, draw: (Canvas) -> Unit): IntArray {
        Trial.set(setOfNotNull(as_))
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(out))
        return IntArray(w * h).also { out.getPixels(it, 0, w, 0, 0, w, h) }
    }

    @Test fun onePaintIsThePictureOfTheLayer() {
        val pane = RectF(0f, 0f, 300f, 600f)
        val places = listOf("whole" to RectF(0f, 60f, 300f, 360f), "on its way" to RectF(3.3f, 47.7f, 251.9f, 296.3f), "in the corner" to RectF(16f, 24f, 72f, 80f), "beside" to RectF(60f, 150f, 240f, 330f))
        for (one in listOf(true, false)) for ((what, at) in places) for (m in listOf(1f, 0.5f, 3f / 255f)) {
            val stage = Stage { }
            val draw = { c: Canvas -> stage.draw(c, cover, sheet, pane, at, 1f, 0f, one, mirrorK = m) }
            val now = shot(null, draw); val was = shot(Trial.MIRROR_LAYER, draw)
            val off = now.indices.map { i -> (0..24 step 8).maxOf { abs((now[i] ushr it and 255) - (was[i] ushr it and 255)) } }
            println("MeltedSheetTest $what, one column $one, mirrors $m: ${off.max()} of 255 at the most, ${off.count { it > 2 }} places more than 2")
            assertTrue("$what, one column $one, mirrors $m: ${off.max()} of 255, ${off.count { it > 2 }} places", off.max() <= 3 && off.count { it > 2 } <= now.size / 10_000)
            if (m == 1f) { Without.set(Without.MIRROR, true); val none = try { shot(null, draw) } finally { Without.set(Without.MIRROR, false) }; assertTrue("$what: the mirror is seen", !none.contentEquals(now)) }
        }
    }
}
