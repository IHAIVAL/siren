package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * 01-02 (docs/FULL_SPEC_PLAN.md 3.3): what the turned cover leaves and lies on, and the ground until the album background is
 * there, were blurred by the drawing that needed them first. They are made on a worker, once for every stage, and told of.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoftsTest {
    private val pane = RectF(0f, 0f, 200f, 300f)
    private val at = RectF(40f, 60f, 160f, 180f)

    private fun cover(c: Int = Color.rgb(200, 80, 40)) = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 64) for (x in 0 until 64) setPixel(x, y, if (x < 32) c else if (y < 32) Color.rgb(240, 230, 210) else Color.rgb(20, 90, 50))
    }
    private fun shot(draw: (Canvas) -> Unit): IntArray {
        val out = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        draw(Canvas(out))
        return IntArray(200 * 300).also { out.getPixels(it, 0, 200, 0, 0, 200, 300) }
    }
    private fun turned(s: Stage, b: Bitmap) = shot { s.draw(it, b, null, pane, at, 1f, 0f, phone = true, left = 1f) }
    private fun bed(s: Stage, b: Bitmap) = shot { s.drawBed(it, b, pane) }
    private fun until(there: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!there() && System.currentTimeMillis() < end) { Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }
        assertTrue("in five seconds", there())
    }

    @Before fun none() { Stage.inline = false; Softs.clear(); Softs.reset() }
    @After fun done() { Stage.inline = false; Softs.clear() }

    /** The turned cover's place and the album side's ground, on two stages: nothing made by a drawing, each picture once, and then as one made in place. */
    @org.robolectric.annotation.Config(sdk = [32, 35])   // (before Android 13 too, where the mirrors keep their layer)
    @Test fun theTurnedCoverIsBlurredByNoDrawing() {
        val cover = cover()
        MusicBackgroundEffect.build(null, cover, 200, 300, 1f, true)   // (the background itself, so that its stand-in is not asked for)
        var told = 0
        val one = Stage { told++ }; val two = Stage { told++ }
        // (the worker held until both have asked)
        val go = java.util.concurrent.CountDownLatch(1)
        Poured.WORK.execute { go.await() }
        repeat(5) { turned(one, cover); bed(two, cover) }
        go.countDown()
        assertEquals("blurred on the main thread", 0, Softs.here)
        until { Softs.find(cover, Softs.SPILL) != null && Softs.find(cover, Softs.BED) != null && told == 3 }
        val now = turned(one, cover); val ground = bed(two, cover)
        assertEquals("one of each", 2, Softs.made.get())
        assertEquals(0, Softs.here)
        Softs.clear()
        Stage.inline = true
        assertTrue("the turned cover's place as it was", now.contentEquals(turned(Stage { }, cover)))
        assertTrue("the album side's ground as it was", ground.contentEquals(bed(Stage { }, cover)))
    }

    /** The ground that stands until the album background is there: none by a drawing, and the last cover's background until it comes. */
    @Test fun theGroundUntilTheBackgroundComes() {
        // (colours of no other test: backgrounds are kept by what the cover looks like)
        val a = cover(Color.rgb(120, 10, 90)); val b = cover(Color.rgb(30, 60, 200))
        val kind = Softs.ground(200f, 300f, 1f)
        val stage = Stage { }
        MusicBackgroundEffect.build(null, a, 200, 300, 1f, true)
        val first = shot { stage.drawBack(it, a, pane, 1f) }
        // (never idle before the last drawing: the background is told of on the main thread, so b's is not there)
        val next = shot { stage.drawBack(it, b, pane, 1f) }
        assertEquals("blurred on the main thread", 0, Softs.here)
        assertTrue("the last one's background, not a bare one", first.contentEquals(next))
        val end = System.currentTimeMillis() + 5_000
        while (Softs.find(b, kind) == null && System.currentTimeMillis() < end) Thread.sleep(5)
        val then = shot { stage.drawBack(it, b, pane, 1f) }
        assertEquals(0, Softs.here)
        assertTrue("its own ground", !first.contentEquals(then))
    }

    /** A song with a wide picture (its video's): the album side lies on the cover, the place it left on the picture. Each keeps its own, frame after frame. */
    @Test fun aWidePictureAndItsCoverKeepTheirOwn() {
        val cover = cover(); val wide = Bitmap.createBitmap(128, 72, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(20, 90, 120)) }
        MusicBackgroundEffect.build(null, cover, 200, 300, 1f, true)
        val stage = Stage { }
        fun frame() {
            bed(stage, cover)
            shot { stage.draw(it, cover, null, pane, at, 1f, 0f, phone = true, left = 1f, edges = RectF(0f, 60f, 200f, 172f), wide = wide) }
        }
        frame()
        until { listOf(cover to Softs.BED, wide to Softs.BED, wide to Softs.SPILL).all { (b, k) -> Softs.find(b, k) != null } }
        repeat(20) { frame() }
        assertEquals("one of each", 3, Softs.made.get())
        assertEquals(0, Softs.here)
    }

    /** What is asked for ahead is there for the first drawing. */
    @Test fun aheadItIsThereAtOnce() {
        val cover = cover()
        repeat(3) { Softs.ahead(cover, Softs.BED, Softs.SPILL) }
        until { Softs.find(cover, Softs.SPILL) != null }
        var told = 0
        bed(Stage { told++ }, cover)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, Softs.made.get()); assertEquals(0, told); assertEquals(0, Softs.here)
    }

    /** A picture to share, drawn once on its own, has them in that drawing and leaves nothing kept. */
    @Test fun aStillHasThemAtOnce() {
        val cover = cover()
        val still = turned(Stage(still = true) { }, cover)
        assertEquals(null, Softs.find(cover, Softs.BED)); assertEquals(null, Softs.find(cover, Softs.SPILL))
        Stage.inline = true
        MusicBackgroundEffect.build(null, cover, 200, 300, 1f, true)
        assertTrue(still.contentEquals(turned(Stage { }, cover)))
    }
}
