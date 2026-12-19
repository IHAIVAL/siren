package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.art.MyMotionGate.Probe
import com.oneuibook.siren.next.art.MyMotionGate.Rule
import com.oneuibook.siren.next.art.MyMotionGate.Shape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.2.0 C1 (docs/CUSTOM_MOTION_PLAN.md 2): each rule of the user's own moving covers, at its edges. */
class MyMotionGateTest {
    private fun p(w: Int = 1080, h: Int = 1080, ms: Long = 10_000, frames: Int = 300, mime: String = "video/avc", hdr: Boolean = false,
                  bytes: Long = 5_000_000, plays: Boolean = true) = Probe(mime, w, h, ms, frames, hdr, bytes, plays)

    private fun failed(pr: Probe) = MyMotionGate.check(pr).failed

    @Test fun aGoodSquareAndAGoodTallPass() {
        val sq = MyMotionGate.check(p())
        assertTrue(sq.ok); assertEquals(Shape.SQUARE, sq.shape)
        val tall = MyMotionGate.check(p(1080, 1920))
        assertTrue(tall.ok); assertEquals(Shape.TALL, tall.shape)
        assertTrue(MyMotionGate.check(p(720, 960)).ok) // 3:4
        assertEquals(8, sq.lines.size)
    }

    @Test fun shapes() {
        assertEquals(Shape.SQUARE, MyMotionGate.shapeOf(1000, 1030)) // 2.9 % off
        // (3.3.0 E1, docs/COVER_EDIT_PLAN.md 2.5: tall reaches up to the square's tolerance; was: 3.8 % off = neither)
        assertEquals(Shape.TALL, MyMotionGate.shapeOf(1000, 1040)) // 3.8 % off
        assertEquals(Shape.TALL, MyMotionGate.shapeOf(1080, 1920))
        assertEquals(Shape.TALL, MyMotionGate.shapeOf(540, 975)) // a little narrower than 9:16, within 2 %
        assertNull(MyMotionGate.shapeOf(500, 1000)) // 1:2
        assertNull(MyMotionGate.shapeOf(1920, 1080)) // 16:9 wide
        assertEquals(Shape.TALL, MyMotionGate.shapeOf(800, 1000)) // 4:5 (3.3.0 E1; was refused)
        assertNull(MyMotionGate.shapeOf(1040, 1000)) // a little wider than square
        assertEquals(listOf(Rule.SHAPE), failed(p(1920, 1080)).filter { it == Rule.SHAPE })
    }

    @Test fun size() {
        assertTrue(Rule.SIZE !in failed(p(480, 480)))
        assertTrue(Rule.SIZE in failed(p(479, 479)))
        assertTrue(Rule.SIZE in failed(p(2160, 2160))) // 4K square
        assertTrue(Rule.SIZE !in failed(p(480, 854)))
        assertTrue(Rule.SIZE in failed(p(1440, 2560)))
    }

    @Test fun length() {
        assertTrue(Rule.LENGTH !in failed(p(ms = 3_000, frames = 90)))
        assertTrue(Rule.LENGTH in failed(p(ms = 2_999, frames = 90)))
        assertTrue(Rule.LENGTH !in failed(p(ms = 40_040, frames = 1200)))
        assertTrue(Rule.LENGTH in failed(p(ms = 52_000, frames = 1560)))
    }

    @Test fun framesPerSecond() {
        assertTrue(Rule.FPS !in failed(p(ms = 10_000, frames = 600)))
        assertTrue(Rule.FPS in failed(p(ms = 10_000, frames = 1200)))
        assertTrue(Rule.FPS in failed(p(frames = 0)))
    }

    @Test fun codecColourBytesAndPlays() {
        assertTrue(Rule.FORMAT !in failed(p(mime = "video/hevc")))
        assertTrue(Rule.FORMAT in failed(p(mime = "video/x-vnd.on2.vp9")))
        assertTrue(Rule.COLOUR in failed(p(hdr = true)))
        assertTrue(Rule.BYTES !in failed(p(bytes = MyMotionGate.MAX_BYTES)))
        assertTrue(Rule.BYTES in failed(p(bytes = MyMotionGate.MAX_BYTES + 1)))
        assertTrue(Rule.BYTES in failed(p(bytes = -1)))
        assertTrue(Rule.PLAYS in failed(p(plays = false)))
    }

    @Test fun hdrIsReadFromTransferOrTenBitHevc() {
        assertTrue(MyMotionGate.hdr("video/hevc", 6, -1))
        assertTrue(MyMotionGate.hdr("video/avc", 7, -1))
        assertTrue(MyMotionGate.hdr("video/hevc", -1, 2))
        assertFalse(MyMotionGate.hdr("video/hevc", 3, 1))
        assertFalse(MyMotionGate.hdr("video/avc", -1, 2))
    }
}
