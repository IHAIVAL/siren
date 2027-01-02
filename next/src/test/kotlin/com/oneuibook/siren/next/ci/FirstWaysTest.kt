package com.oneuibook.siren.next.ci

import android.os.Handler
import android.os.Looper
import com.oneuibook.siren.next.GraphicsRoom
import com.oneuibook.siren.next.look.Moving
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Duration

/** docs/FULL_SPEC_PLAN.md F2: what a process draws large for the first time, kept start by start. */
@RunWith(RobolectricTestRunner::class)
class FirstWaysTest {
    private val c get() = RuntimeEnvironment.getApplication()
    private val file get() = File(c.filesDir, "first-ways.txt")
    private val main get() = shadowOf(Looper.getMainLooper())
    @Before @After fun fresh() { FirstWays.clearForTest(); GraphicsRoom.clearForTest(); FrameStats.report(true); FrameStats.trial = null }

    private fun start() { FirstWays.clearForTest(); FirstWays.start(c, Handler(Looper.getMainLooper())); main.idle() }
    private fun frame(at: Long, ms: Long) = FrameStats.keep(at, LongArray(10) { if (it == 9) ms * 1_000_000L else 0L })
    /** (the memory is asked for at a rest, on another thread's word) */
    private fun told(what: String) {
        val end = System.nanoTime() + 8_000_000_000L
        while (what !in FirstWays.lines() && System.nanoTime() < end) { main.idleFor(Duration.ofMillis(600)); Thread.sleep(20) }
        assertTrue(FirstWays.lines(), what in FirstWays.lines())
    }

    @Test fun theFirstOfEachAndOnlyThat() {
        start()
        assertEquals("", FirstWays.lines())
        val a = FrameStats.moveBegan("player open")
        frame(a - 40_000_000L, 90); frame(a + 1, 31); frame(a + 2, 48); frame(a + 3, 12)
        FrameStats.moveEnded(a)
        told("player open: slowest 48.0 ms of 3 frames, room not yet")
        val b = FrameStats.moveBegan("player open"); frame(b + 1, 99); FrameStats.moveEnded(b)
        // (a bar of the system's, the phone turned: the same display)
        FirstWays.window(1080, 2520); FirstWays.window(1080, 2400); FirstWays.window(2520, 1080)
        FirstWays.window(1968, 2184); frame(System.nanoTime() + 1_000, 77); FirstWays.window(1080, 2520)
        told("| window 1080 x 2520 → 1968 x 2184: slowest 99.0 ms")
        assertEquals("one line a start", 2, FirstWays.lines().trim().lines().size)
        assertEquals(FirstWays.lines().trim().lines()[1].trim(), file.readText().trim())
        assertTrue("it goes with the record", FirstWays.lines() in FrameStats.report(false))
    }

    /** What a diagnosis opened was the first: there is none of the user's to tell. */
    @Test fun aDiagnosisTakesIt() {
        start()
        FrameStats.trial = ""
        FrameStats.moveEnded(FrameStats.moveBegan("player open"))
        FrameStats.trial = null; FrameStats.trialsGone()
        FrameStats.moveEnded(FrameStats.moveBegan("player open"))
        main.idleFor(Duration.ofSeconds(5)); Thread.sleep(50); main.idle()
        assertEquals("", FirstWays.lines())
    }

    @Test fun theLastTenStartsAreKept() {
        file.writeText((1..14).joinToString("\n") { "01-02 10:%02d player open: no frames, room drawn".format(it) })
        start()
        FirstWays.keep(FirstWays.told("player open", listOf(LongArray(10) { 5_500_000L }), 120, "left out"))
        val l = FirstWays.lines().trim().lines()
        assertEquals(11, l.size)
        assertTrue(l[1], l[1].startsWith("  01-02 10:06 ")); assertTrue(l[10], l[10].endsWith(" player open: slowest 5.5 ms of 1 frames, graphics 120 MB, room left out"))
        start()
        assertTrue("and there at the next start", "graphics 120 MB, room left out" in FirstWays.lines())
    }
}
