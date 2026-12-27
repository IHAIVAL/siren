package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import com.oneuibook.siren.next.look.Trial
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND5_PLAN.md §11-3, §11-5 F2: what the pages hold off the screen while the player stands over them. On the phone the
 * lyrics' way was held up by the graphics memory of all that is kept, and without these pages it was not: 7.02 M pixels in
 * 26.1227.1, 2.34 M of them the backing of a header bar at nothing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionHeldTest : SmallMotionRig() {
    @Test fun whatThePagesHoldUnderThePlayer() {
        start(); settle(1500); at(1f); settle(3000)
        var n = 0; while (!motion.pagesKept && n++ < 40) { Thread.sleep(20); settle(200) }
        assertTrue("the pages are kept as a picture", motion.pagesKept)
        val bmp = Bitmap.createBitmap((391 * dd).toInt(), (960 * dd).toInt(), Bitmap.Config.ARGB_8888)
        // (a layer has its size as it is drawn)
        fun held(): Double = act.window.decorView.let { it.draw(Canvas(bmp)); RecordedLayers.apart(it) }.sumOf { (w, h) -> w.toDouble() * h } / 1e6
        val px = held(); val now = RecordedLayers.apart(act.window.decorView)
        Trial.set(setOf(Trial.BAR_BACK))
        val then = try { settle(300); held() } finally { Trial.set(emptySet()) }
        println("CiderMotionHeldTest off the screen: %.2f M px, as in 26.1227.1 %.2f; %s".format(px, then, now))
        val page = (391 * dd).toInt().toDouble() * (960 * dd).toInt() / 1e6
        assertTrue("one page's picture less: $px, before $then, a page is $page", then - px > page * 0.95)
        assertTrue("$px", px <= 4.7)
    }
}
