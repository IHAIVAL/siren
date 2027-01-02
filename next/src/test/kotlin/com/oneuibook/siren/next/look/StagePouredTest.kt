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
        // (made in the drawing itself, so that it is there for the next one: [Stage.inline])
        Stage.inline = true
        try {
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
        } finally { Stage.inline = false; MusicBackgroundEffect.inline = false }
    }

    /** A cover with something to see in it: four fields, a bright one among them. */
    private fun cover() = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 64) for (x in 0 until 64) setPixel(x, y, if (x < 32) (if (y < 32) Color.rgb(200, 80, 40) else Color.rgb(20, 60, 160)) else if (y < 32) Color.rgb(240, 230, 210) else Color.rgb(20, 90, 50))
    }

    /**
     * 3.15.0 (docs/CIDER_MOTION_PLAN.md §7 step 3): every stage draws the same page, and on the way between two places the
     * cover rests in (the split's lyrics to the whole window's and back) nothing is blurred: 85 pages in one such way before.
     * The picture goes from the one end's to the other's without a jump, the ends the pages themselves.
     */
    @Test fun betweenTwoPlacesNothingIsBlurred() {
        val cover = cover()
        val out = Bitmap.createBitmap(200, 150, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        fun shot(stage: Stage, e: Float, moves: Boolean): IntArray {
            fun l(a: Float, b: Float) = a + (b - a) * e
            // (the split's pane at the window's right, the cover as wide; the whole window's, the cover in its middle)
            val pane = RectF(l(100f, 0f), 0f, 200f, 150f)
            val at = RectF(l(100f, 50f), l(10f, 5f), l(200f, 150f), l(110f, 105f))
            out.eraseColor(0)
            stage.drawBack(c, cover, pane, 1f, pour = 1f, pourAt = at, pourMoves = moves)
            return IntArray(200 * 150).also { out.getPixels(it, 0, 200, 0, 0, 200, 150) }
        }
        fun apart(a: IntArray, b: IntArray): Double = a.indices.sumOf { i ->
            (0..2).sumOf { s -> kotlin.math.abs(((a[i] shr (8 * s)) and 0xFF) - ((b[i] shr (8 * s)) and 0xFF)) } } / (3.0 * a.size)
        Stage.inline = true; MusicBackgroundEffect.inline = true
        try {
            Stage.pouredMade.set(0)
            val stage = Stage { }
            val from = shot(stage, 0f, false); val to = shot(stage, 1f, false)
            assertEquals(2, Stage.pouredMade.get())
            // (another stage finds them)
            assertEquals(0.0, apart(from, shot(Stage { }, 0f, false)), 0.0)
            var last = from; var most = 0.0
            for (i in 0..40) {
                val now = shot(stage, i / 40f, true)
                most = maxOf(most, apart(last, now)); last = now
                if (System.getenv("POURED_SHOTS") != null && i % 8 == 0) java.io.FileOutputStream(java.io.File("build/outputs/poured_way_$i.png")).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            assertEquals("nothing blurred on the way", 2, Stage.pouredMade.get())
            assertEquals("it ends as the page there", 0.0, apart(to, last), 0.0)
            org.junit.Assert.assertTrue("no jump on the way: $most of ${apart(from, to)}", most <= apart(from, to) / 6)
        } finally { Stage.inline = false; MusicBackgroundEffect.inline = false }
    }

    /** What a drawing of the lyrics' ground on a pane 200 x 300 is, the cover at [at]. */
    private fun ground(stage: Stage, cover: Bitmap, at: RectF, moves: Boolean = false): IntArray {
        val out = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        stage.drawBack(Canvas(out), cover, RectF(0f, 0f, 200f, 300f), 1f, pour = 1f, pourAt = at, pourMoves = moves)
        return IntArray(200 * 300).also { out.getPixels(it, 0, 200, 0, 0, 200, 300) }
    }
    private fun far(a: IntArray, b: IntArray): Double = a.indices.sumOf { i ->
        (0..2).sumOf { s -> kotlin.math.abs(((a[i] shr (8 * s)) and 0xFF) - ((b[i] shr (8 * s)) and 0xFF)) } } / (3.0 * a.size)
    /** Until [there], the main thread's messages done in between. */
    private fun until(there: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!there() && System.currentTimeMillis() < end) { Thread.sleep(5); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
        org.junit.Assert.assertTrue("in five seconds", there())
    }
    /** The album background there first: it is made elsewhere too, and told of. */
    private fun background(cover: Bitmap) { MusicBackgroundEffect.build(null, cover, 200, 300, 1f, true) }
    private fun counts() { Poured.clear(); Stage.pouredMade.set(0); Stage.pouredHere.set(0) }

    /**
     * 01-02 (docs/FULL_SPEC_PLAN.md A2): a drawing that found no page blurred one itself, on the main thread in the middle of
     * the movement. It has it made elsewhere, once however many stages and frames ask, is told, and then is that page.
     */
    @Test fun aDrawingBlursNothingItself() {
        val cover = cover(); val at = RectF(10f, 20f, 190f, 200f)
        counts()
        var told = 0
        val one = Stage { told++ }; val two = Stage { told++ }
        background(cover)
        // (the worker held until both have asked)
        val go = java.util.concurrent.CountDownLatch(1)
        Poured.WORK.execute { go.await() }
        repeat(5) { ground(one, cover, at); ground(two, cover, at) }
        go.countDown()
        assertEquals("blurred by a drawing", 0, Stage.pouredHere.get())
        until { told == 2 }
        assertEquals("made once for both", 1, Stage.pouredMade.get())
        val now = ground(one, cover, at)
        val same = Stage(still = true) { }
        assertEquals("the page itself", 0.0, far(ground(same, cover, at), now), 0.0)
        assertEquals(1, Stage.pouredMade.get()); assertEquals(0, Stage.pouredHere.get())
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("told once each", 2, told)
    }

    /** Until its own page comes, a place the cover stands in shows the page of another place, the cover's picture where the cover is. */
    @Test fun untilItComesTheNearestPageStandsThere() {
        val cover = cover(); val there = RectF(10f, 20f, 190f, 200f); val here = RectF(16f, 30f, 184f, 198f)
        counts()
        var told = 0
        val stage = Stage { told++ }
        background(cover)
        ground(stage, cover, there); until { told == 1 }
        ground(stage, cover, there)
        val first = ground(stage, cover, here)
        until { told == 2 }
        val then = ground(stage, cover, here)
        val bare = IntArray(200 * 300).also { px -> val out = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
            stage.drawBack(Canvas(out), cover, RectF(0f, 0f, 200f, 300f), 1f); out.getPixels(px, 0, 200, 0, 0, 200, 300) }
        println("StagePouredTest: nearest ${far(first, then)}, none ${far(bare, then)} of 255 from its own")
        org.junit.Assert.assertTrue("nearest ${far(first, then)}, none ${far(bare, then)}", far(first, then) < 3.0 && far(first, then) < far(bare, then) / 4)
        assertEquals(0, Stage.pouredHere.get())
    }

    /** A page asked for that is waited for already is not made again. */
    @Test fun whatIsAskedForTwiceIsMadeOnce() {
        val covers = List(6) { cover() }
        counts()
        val pane = RectF(0f, 0f, 200f, 300f); val at = RectF(0f, 0f, 200f, 200f)
        repeat(20) { for (c in covers) Poured.ahead(c, pane, at) }
        val place = FloatArray(5).also { Poured.place(pane, at, it) }
        until { covers.all { Poured.find(it, place) != null } }
        assertEquals(covers.size, Stage.pouredMade.get())
    }
}
