package com.oneuibook.siren.next.selftest

import com.oneuibook.siren.next.layout.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.0.0 b68 item 6, plan S6: the bottom bar while the player opens (old judgeDock) and the mirror's seams, to Next's rules. */
class OpenAndSeamsTest {
    private val pill = Box(10f, 800f, 390f, 871f)
    private val mini = Box(10f, 721f, 390f, 792f)

    private fun frames(n: Int, pillAt: (Int) -> Box = { pill }, openAt: (Int) -> Float = { i -> (i / (n - 1f)) }) =
        List(n) { i -> Frame(pillAt(i), mini, null, Box(10f, 721f - 700f * openAt(i), 390f, 792f), openAt(i)) }

    @Test fun aSteadyBarAndAGrowingPlayerPass() {
        val (status, summary, _) = Round.judgeOpen(frames(26), split = false)
        assertEquals(summary, "PASS", status)
    }

    @Test fun aBarThatJumpsInOneFrameIsAWarning() {
        val (status, summary, _) = Round.judgeOpen(frames(26, pillAt = { i -> if (i < 12) pill else pill.offset(0f, -60f) }), split = false)
        assertEquals("WARN", status)
        assertTrue(summary, summary.contains("tabs jumped 60dp"))
    }

    @Test fun onASplitTheTabsStayWhereTheyWere() {
        val drifting = frames(26, pillAt = { i -> pill.offset(i * 1f, 0f) })
        assertEquals("1dp a frame is no jump, but 25dp in all is a move", "WARN", Round.judgeOpen(drifting, split = true).first)
        assertEquals("the same off a split is fine", "PASS", Round.judgeOpen(drifting, split = false).first)
    }

    @Test fun aPlayerThatIsOpenAtOnceIsAWarning() {
        val (status, summary, _) = Round.judgeOpen(frames(26, openAt = { i -> if (i == 0) 0f else 1f }), split = false)
        assertEquals("WARN", status)
        assertTrue(summary, summary.contains("jumped open"))
    }

    @Test fun tooFewFramesIsNotJudged() {
        assertEquals("PASS", Round.judgeOpen(frames(2), split = false).first)
    }

    private fun lines(f: (Int, Int) -> Int) = Array(2 * Seams.ROWS) { y -> IntArray(60) { x -> f(x, y) } }

    @Test fun aMirrorThatGoesOnSmoothlyHasNoSeam() {
        // a gradient across the edge, the mirror side a soft copy
        val s = Seams.score(lines { x, y -> 100 + (x % 7) * 3 + y }, Seams.ROWS, outsideFirst = false)
        assertFalse(s.toString(), s.line)
    }

    @Test fun aHardStepAtTheEdgeIsASeamEvenOnAPlainPicture() {
        // the cover's side plain grey, the mirror's side starting dark: the line a person sees
        val s = Seams.score(lines { _, y -> if (y < Seams.ROWS) 150 else 40 }, Seams.ROWS, outsideFirst = false)
        assertTrue(s.toString(), s.line)
        val top = Seams.score(lines { _, y -> if (y < Seams.ROWS) 40 else 150 }, Seams.ROWS, outsideFirst = true)
        assertTrue(top.toString(), top.line)
    }

    @Test fun theCoverAndPlateauAreReadFromThePlayersText() {
        val (c, p) = Seams.boxes("window 400x800 kind PHONE open=1.0 expand=0.0\ninsets: x\npane: 0.0,0.0,400.0,800.0\ncover: 20.0,80.0,380.5,440.0\nplateau: 8.0,600.0,392.0,780.0\nsheet: 0,0,0,0")
        assertEquals(Box(20f, 80f, 380.5f, 440f), c)
        assertEquals(Box(8f, 600f, 392f, 780f), p)
    }
}
