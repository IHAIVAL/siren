@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)

package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import com.oneuibook.siren.next.look.Moving
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND4_PLAN.md V5 (3.19.0's record of a cool 폴드 울트라: a frame of 46 ms at 100 % of the player's way down):
 * in the frame after the one in which the player ends shut, all that home reads began anew, and the rows of the queue made
 * ahead were let go of. That frame composes little now, and what home reads begins one a frame, once nothing moves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionShutTest : SmallMotionRig() {
    private var made = 0
    private fun rests() { repeat(30) { settle(100); Thread.sleep(5) } }

    @Test fun littleIsDoneAsThePlayerEndsShut() {
        start(); Moving.clock = { android.os.SystemClock.uptimeMillis() }; settle(1500)
        // (drawn once: the bar says where it is)
        look(com.oneuibook.siren.next.layout.Box(0f, 0f, 391f, 960f)); val bar = Dock.drawn!!.mini!!.let { it.cx to it.cy }
        val home = app.browse.flow!!.here.values.single()
        var starts = 0; home.starts.began = { starts++ }
        for (i in 0..1) { press(bar); settle(1500); rests(); assertEquals(1f, motion.open.value); motion.run(motion.open, 0f); settle(1500); rests() }
        assertTrue("home reads again what it shows: $starts", starts >= 10)
        press(bar); settle(1500); rests()
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { made++ }
            override fun traceEventEnd() {}
        })
        val after = ArrayList<Pair<Int, Int>>()
        try {
            starts = 0; motion.run(motion.open, 0f)
            var n = 0; while (motion.open.value > 0f && n++ < 200) { made = 0; frame() }
            assertEquals("the pages take the last frame of the way as it is", 0, starts)
            // (what is waited for by the wall clock is looked for once a frame)
            repeat(400) { made = 0; starts = 0; frame(); Thread.sleep(2); after += made to starts }
        } finally { Composer.setTracer(null); Moving.clearForTest() }
        println("MEASURE V5 composed and begun, a frame: ${after.take(8)}, begun in all ${after.sumOf { it.second }} in frames ${after.indices.filter { after[it].second > 0 }}")
        assertTrue("the frame after the end composes ${after[0].first}", after[0].first <= 60)
        assertEquals("and none begins in it", 0, after[0].second)
        assertTrue("one a frame: ${after.map { it.second }}", after.all { it.second <= 1 })
        assertTrue("all of them: ${after.sumOf { it.second }}", after.sumOf { it.second } >= 5)
        val waits = after.indices.filter { after[it].second > 0 }
        assertTrue("most of them once nothing has moved for a while: $waits", waits.count { it * 8 >= Moving.REST_MS - 100 } >= 4)
    }
}
