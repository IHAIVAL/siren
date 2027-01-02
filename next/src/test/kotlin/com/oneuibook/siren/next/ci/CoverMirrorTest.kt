package com.oneuibook.siren.next.ci

import com.oneuibook.siren.next.layout.Box
import com.oneuibook.siren.next.ui.MirrorPlace
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** docs/LIVE_MIRROR_PLAN.md 4: the frame record's line of a moving cover's mirror, following the clip and standing still. */
class CoverMirrorTest {
    private val ms = 1_000_000L
    @Before @After fun clean() = CoverMirror.reset()

    @Test fun theTwoAreToldApart() {
        assertEquals("moving cover's mirror: not shown\n", CoverMirror.line())
        // (a frame with no clip on the player is nobody's)
        CoverMirror.frame(0, 2 * ms, late = true, onWay = true)
        // 2 s of 30 pictures a second and 120 frames a second, the mirror following; every 40th frame late, the first 48 on a way
        var at = 10_000 * ms
        for (i in 0..60) CoverMirror.picture(true, at + i * 100 * ms / 3)
        for (i in 0 until 240) CoverMirror.frame(at + i * 25 * ms / 3, if (i % 10 == 0) 5 * ms else 2 * ms, late = i % 40 == 0, onWay = i < 48)
        // the song rests for 5 s: neither that nor its frames count
        for (i in 0 until 100) CoverMirror.frame(at + 3_000 * ms + i * 25 * ms / 3, 1 * ms, late = true, onWay = false)
        // on again for 1 s with the switch on
        at += 7_000 * ms
        for (i in 0..30) CoverMirror.picture(false, at + i * 100 * ms / 3)
        for (i in 0 until 120) CoverMirror.frame(at + i * 25 * ms / 3, 1 * ms, late = false, onWay = false)
        assertEquals("moving cover's mirror: live 2 s, 61 pictures (30.5/s), frames 240, late 6 (2.5 %), gpu 2.3 / 5.0 ms (median / p95), on a way: frames 48, late 2; " +
            "still 1 s, 31 pictures (31.0/s), frames 120, late 0 (0.0 %), gpu 1.0 / 1.0 ms (median / p95), on a way: frames 0, late 0\n", CoverMirror.line())
        CoverMirror.reset()
        assertEquals("moving cover's mirror: not shown\n", CoverMirror.line())
    }

    /** The mirror is there where it was made for, gone a little off it, and goes one way between. */
    @Test fun itLeavesWithTheCover() {
        val rest = MirrorPlace(Box(0f, 30f, 391f, 421f), Box(0f, 0f, 391f, 900f), Box(0f, 0f, 391f, 900f), true)
        fun at(off: Float) = rest.near(rest.copy(cover = Box(0f, 30f, 391f - off, 421f - off)))
        assertEquals(1f, at(0f), 0f)
        assertEquals(0f, at(16f), 0.001f)
        var last = 1f
        for (i in 1..32) at(i / 2f).let { assertTrue("$i: $it after $last", it <= last && last - it < 0.06f); last = it }
        // (the room round it is another: the handle)
        assertEquals(0f, rest.near(rest.copy(stage = Box(0f, 0f, 420f, 900f))), 0f)
    }
}
