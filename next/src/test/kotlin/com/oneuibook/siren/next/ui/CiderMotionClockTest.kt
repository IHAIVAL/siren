package com.oneuibook.siren.next.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LongState
import com.oneuibook.siren.next.browse.LocalPageLife
import com.oneuibook.siren.next.browse.PageFlow
import com.oneuibook.siren.next.browse.PageLife
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Shown
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.TileGrow
import com.oneuibook.siren.next.browse.Turn
import com.oneuibook.siren.next.browse.rememberPageClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** docs/ALBUM_STUTTER_PLAN.md S2: the playing bars, the stand-ins' light and the turning arc hold while their page is not standing, and go on from there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CiderMotionClockTest {
    @Before fun pace() = Frames.pace()

    @Test fun thePagesClockHoldsWhileThePageDoesNotStand() {
        val home = Shown(Tab.HOME, 0, null)
        val flow = PageFlow(home, TileGrow())
        lateinit var on: LongState; lateinit var off: LongState; lateinit var free: LongState
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalPageLife provides PageLife(flow, home)) { on = rememberPageClock(); off = rememberPageClock(false) }
            free = rememberPageClock()
        }
        Frames.run(500)
        val a = on.longValue; Frames.run(320); val b = on.longValue
        assertTrue("$a, $b", b - a in 300..340)
        flow.want(Shown(Tab.HOME, 1, Route.Settings("main"))); Frames.run(100)
        val held = on.longValue; val f = free.longValue
        Frames.run(960)
        assertEquals("held", held, on.longValue)
        assertTrue("outside the pages it goes on", free.longValue - f in 900..1000)
        flow.want(home); Frames.run(320)
        assertTrue("on from there: ${on.longValue - held}", on.longValue - held in 250..340)
        assertEquals(0L, off.longValue)
    }

    @Test fun aTurnBeginsWithItsFirstFrame() {
        var now = 0L
        val t = Turn(object : LongState { override val longValue get() = now; override val value get() = now }, 1000)
        assertEquals(0f, t.value, 0f)
        now = 123_456L; assertEquals(0f, t.value, 0f)
        now += 250; assertEquals(0.25f, t.value, 1e-6f)
        now += 1000; assertEquals(0.25f, t.value, 1e-6f)
    }
}
