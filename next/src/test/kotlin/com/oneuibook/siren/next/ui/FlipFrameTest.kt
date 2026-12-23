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
        // (3.7.2, docs/CANVAS_ROUND_PLAN.md 4, user card 12-22 01:37 KST "가: 아래는 그대로 둠": was 0, the clip below the
        // region gone with the album side whole, which bared the cover's stage there, the flash the user saw)
        assertEquals("still whole with the album side whole", 1f, FlipFrame.clipK(1f, true, 0f), 0f)
    }

    /**
     * 3.7.2 (user 12-21 "전환시 아래 깜빡이는거 뭐지?", card "가: 아래는 그대로 둠"): with the clip's picture turning, the clip
     * below the turning region and its glow are the same on every frame, there and back (fk 0, 0.25, 0.5, 0.75, 1 and
     * all the frames between).
     */
    @Test fun nothingChangesBelowTheRegion() {
        for (fk in listOf(0f, 0.25f, 0.5f, 0.75f, 1f) + frames()) assertEquals("turn $fk", 1f, FlipFrame.clipK(fk, true, 0f), 0f)
        // (the prepared start is turning, and under 1.1°)
        assertTrue(FlipFrame.turning(FlipFrame.PREP))
        assertTrue(FlipFrame.PREP * 180f < 1.11f)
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

    /** docs/COVER_TURN_PLAN.md 4-1: the prepared frames show no move, the whole way is 0..1 and never goes back. */
    @Test fun shrinkStartsWhereThePictureStands() {
        assertEquals(0f, FlipFrame.shrink(0f), 0f)
        assertEquals(0f, FlipFrame.shrink(FlipFrame.PREP), 0f)
        assertEquals(1f, FlipFrame.shrink(1f), 0f)
        val f = frames().take(49).map { FlipFrame.shrink(it) }
        for (i in 1 until f.size) assertTrue("frame $i", f[i] >= f[i - 1])
        // (the ground is whole by 40 % of the way, the songs by half)
        assertEquals(0f, FlipFrame.bedK(0f), 0f); assertEquals(1f, FlipFrame.bedK(0.4f), 1e-5f)
        assertEquals(0f, FlipFrame.listK(0.05f), 1e-5f); assertEquals(1f, FlipFrame.listK(0.5f), 1e-5f)
    }

    /** The picture's cover place, by its scale and move, goes straight from the cover's box to the small cover's, whole or art alone. */
    @Test fun theCoverLandsOnTheSmallCover() {
        val pane = com.oneuibook.siren.next.layout.Box(0f, 0f, 391f, 960f)
        val cover = com.oneuibook.siren.next.layout.Box.square(0f, 40f, 391f)
        val thumb = com.oneuibook.siren.next.layout.Box.square(24f, 59f, 64f)
        for (whole in listOf(true, false)) {
            val f = Flight(whole, if (whole) pane else cover, cover, thumb, 4f)
            assertEquals(if (whole) pane else cover, f.frame(0f))
            for (m in listOf(0f, 0.2f, 0.5f, 0.9f, 1f)) {
                val s = f.scale(m); val want = com.oneuibook.siren.next.layout.lerp(cover, thumb, m)
                assertEquals(want.l, f.dx(m) + s * cover.l, 1e-2f); assertEquals(want.t, f.dy(m) + s * cover.t, 1e-2f)
                assertEquals(want.r, f.dx(m) + s * cover.r, 1e-2f); assertEquals(want.b, f.dy(m) + s * cover.b, 1e-2f)
                // (the frame inside the picture's own places comes out where it shows on the screen)
                val i = f.frameInside(m); val at = f.frame(m)
                assertEquals(at.l, f.dx(m) + s * i.l, 1e-2f); assertEquals(at.b, f.dy(m) + s * i.b, 1e-2f)
            }
            f.frame(1f).let { assertEquals(thumb.l, it.l, 1e-2f); assertEquals(thumb.t, it.t, 1e-2f); assertEquals(thumb.r, it.r, 1e-2f); assertEquals(thumb.b, it.b, 1e-2f) }
            // (it only ever gets smaller, and is square, the cover's, before it is there)
            for (i in 1..50) assertTrue("$i", f.frame(i / 50f).h < f.frame((i - 1) / 50f).h && f.frame(i / 50f).w < f.frame((i - 1) / 50f).w)
            f.frame(0.9f).let { assertEquals(1f, it.h / it.w, 0.06f) }
            assertEquals(Flight.THUMB_RADIUS, f.radius(1f), 1e-5f)
            // (it starts as it stood: a pane's square corners, the cover's own round ones; no light on its edge at either end)
            assertEquals(if (whole) 0f else 4f, f.radius(0f), 1e-5f)
            assertEquals(0f, f.rim(0f), 0f); assertEquals(0f, f.rim(1f), 0f)
        }
    }

    /** User 12-23 20:48 KST "맨 위는 앨범을 보여줘야지": the clip alone where it stands, the album's cover alone well before it lands. */
    @Test fun theClipTurnsIntoTheCoverOnTheWay() {
        assertEquals(0f, FlipFrame.coverK(0f), 0f)
        assertEquals(0f, FlipFrame.coverK(0.1f), 0f)
        assertEquals(1f, FlipFrame.coverK(0.8f), 1e-5f)
        assertEquals(1f, FlipFrame.coverK(1f), 0f)
        val k = frames().take(49).map { FlipFrame.coverK(FlipFrame.shrink(it)) }
        for (i in 1 until k.size) assertTrue("frame $i", k[i] >= k[i - 1] && k[i] - k[i - 1] < 0.25f)
        // (what it fills on the picture is the cover's own place once landed, and never past the player's pane)
        val pane = com.oneuibook.siren.next.layout.Box(0f, 0f, 391f, 960f)
        val cover = com.oneuibook.siren.next.layout.Box.square(0f, 40f, 391f)
        val f = Flight(true, pane, cover, com.oneuibook.siren.next.layout.Box.square(24f, 59f, 64f), 4f)
        for (i in 0..20) f.frameInside(i / 20f).let { assertTrue("$it", it.l > -0.01f && it.t > -0.01f && it.r < 391.01f && it.b < 960.01f) }
        f.frameInside(1f).let { assertEquals(cover.t, it.t, 1e-2f); assertEquals(cover.b, it.b, 1e-2f); assertEquals(cover.r, it.r, 1e-2f) }
    }
}
