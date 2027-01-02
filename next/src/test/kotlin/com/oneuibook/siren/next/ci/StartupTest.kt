package com.oneuibook.siren.next.ci

import android.os.SystemClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Duration

/** docs/FULL_SPEC_PLAN.md F1: a start of the process and one of the window alone are told apart. */
@RunWith(RobolectricTestRunner::class)
class StartupTest {
    @Before @After fun fresh() = Startup.clearForTest()
    private fun pass(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(ms))
    private fun line() = Startup.recordLine().trim()

    @Test fun aWindowMadeAgainIsAWarmStart() {
        Startup.processStarted(RuntimeEnvironment.getApplication())
        pass(300); Startup.activityCreated(); pass(500); Startup.firstFrame(); pass(100); Startup.homeRow(false)
        val cold = line()
        assertTrue(cold, cold.startsWith("cold start: first frame ") && "warm" !in cold)
        for ((i, first) in listOf(200L, 400L, 260L).withIndex()) {
            pass(60_000); Startup.activityGone(anew = false)
            pass(60_000); Startup.activityCreated(); pass(first); Startup.firstFrame(); Startup.firstFrame()
            if (i > 0) { pass(40); Startup.homeRow(true); Startup.homeRow(true) }
        }
        assertEquals("$cold; warm starts: 3, first frame median 0.26 s, worst 0.40 s; home row median 0.30 s, worst 0.44 s", line())
        // (made anew by Android as the app stands in front: no start)
        Startup.activityGone(anew = true); Startup.activityCreated(); pass(100); Startup.firstFrame()
        assertTrue(line(), "warm starts: 3," in line())
    }

    /** A process begun by a service an hour before (the widget, the music): that hour was told as the time to the first frame. */
    @Test fun aProcessThatWasThereIsNoColdStart() {
        Startup.processStarted(RuntimeEnvironment.getApplication())
        pass(3_600_000); Startup.activityCreated(); pass(210); Startup.firstFrame()
        assertEquals("cold start: not seen, the process was there before the window; warm starts: 1, first frame median 0.21 s, worst 0.21 s; home row -", line())
        assertEquals(-1L, Startup.firstFrameMs)
    }
}
