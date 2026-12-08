package com.oneuibook.siren.next.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.0.1 b69 item 1 R1–R5 (user "canvas 상황 롱프레스 앨범전환 개선 필요"): the frames of a long-press turn over a clip. */
class FlipFrameTest {
    /** A turn there and back as the frames give it: SINE_80 over 400 ms at 120 fps, both ways. */
    private fun frames(): List<Float> {
        val out = ArrayList<Float>()
        val n = 48
        for (i in 0..n) out += CoverMoves.SINE_80.transform(i / n.toFloat())
        for (i in 0..n) out += 1f - CoverMoves.SINE_80.transform(i / n.toFloat())
        return out
    }

    /** R1: with the clip's picture turning, no frame shows the cover and its mirror in the cover's place. */
    @Test fun noCoverFrameThereAndBack() {
        for (fk in frames()) assertNotEquals("turn $fk", FlipFrame.Region.COVER, FlipFrame.region(fk, face = true, away = 0f))
    }

    /** R2 / R3: the clip outside the slab, and its glow behind it, never change by more than a frame's share of the turn. */
    @Test fun surroundingsCrossOverWithTheTurn() {
        val f = frames()
        for (i in 1 until f.size) {
            val step = kotlin.math.abs(f[i] - f[i - 1])
            assertTrue("clip outside the slab, frame $i", kotlin.math.abs(FlipFrame.clipK(f[i], true, 0f) - FlipFrame.clipK(f[i - 1], true, 0f)) <= step + 1e-6f)
            assertTrue("glow on the bed, frame $i", kotlin.math.abs(FlipFrame.bedGlow(f[i], true) - FlipFrame.bedGlow(f[i - 1], true)) <= step + 1e-6f)
            assertTrue("never a one-frame jump of a quarter or more, frame $i", kotlin.math.abs(FlipFrame.clipK(f[i], true, 0f) - FlipFrame.clipK(f[i - 1], true, 0f)) < 0.25f)
        }
        assertEquals("the clip whole before the turn", 1f, FlipFrame.clipK(0f, true, 0f), 0f)
        assertEquals("gone with the album side whole", 0f, FlipFrame.clipK(1f, true, 0f), 0f)
    }

    /** R5: the live clip is back as soon as the slab is under 1°, not when the curve's tail ends. */
    @Test fun liveClipBackUnderOneDegree() {
        assertTrue(FlipFrame.turning(1.01f / 180f))
        assertEquals(FlipFrame.Region.CLIP, FlipFrame.region(0.99f / 180f, face = true, away = 0f))
        val back = frames().drop(49)
        val firstLive = back.indexOfFirst { !FlipFrame.turning(it) }
        val tail = back.indexOfFirst { it <= 0.001f }
        assertTrue("live at frame $firstLive, before the old 0.001 at $tail", firstLive < tail)
    }

    /** X4 kept: with no picture, the clip is taken away over its switch time before the turn, the cover turns. */
    @Test fun noPictureTheOldWay() {
        assertEquals(FlipFrame.Region.COVER, FlipFrame.region(0.2f, face = false, away = 1f))
        assertEquals(0f, FlipFrame.clipK(0.2f, false, 1f), 0f)
        assertEquals(0f, FlipFrame.bedGlow(0.2f, false), 0f)
    }

    /** R6: the self test's flip line counts no cover frame and no jump for a turn there and back over a clip. */
    @Test fun selfTestLine() {
        ClipTrace.clear()
        ClipTrace.flip("clip picture")
        val f = frames()
        f.forEachIndexed { i, fk ->
            val back = i >= 49
            ClipTrace.flipFrame(true, FlipFrame.region(fk, true, 0f), FlipFrame.clipK(fk, true, 0f), back && !FlipFrame.turning(fk))
        }
        val line = ClipTrace.flipLine()!!
        assertTrue(line, line.contains("cover frames 0, one-frame jumps 0") && !line.contains("not back"))
        // (the old way: the clip snapped away a frame late, the cover showed whole on the frame after the slab went)
        ClipTrace.flip("clip picture")
        ClipTrace.flipFrame(true, FlipFrame.Region.CLIP, 1f, false)
        ClipTrace.flipFrame(true, FlipFrame.Region.PICTURE, 0f, false)
        ClipTrace.flipFrame(true, FlipFrame.Region.COVER, 0f, true)
        assertTrue(ClipTrace.flipLine()!!, ClipTrace.flipLine()!!.contains("cover frames 1, one-frame jumps 1"))
        ClipTrace.clear()
    }
}
