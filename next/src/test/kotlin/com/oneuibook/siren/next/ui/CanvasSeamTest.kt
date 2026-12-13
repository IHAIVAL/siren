package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.CanvasFit
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.0.1 b69 item 6 W4 (user "캔버스일땐 가사색블러로"): on two columns with a clip shown, nothing of the stage (the clip,
 * its glow) is drawn past the clip's column, so the band's outer half is the lyrics pane's still colours; the clip
 * itself melts over the band's inner half, as wide as the old melt.
 */
class CanvasSeamTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    private val wins = listOf(WindowSpec(823f, 707f, bars), WindowSpec(872f, 750f, bars, density = 2.477f), WindowSpec(933f, 704f, bars),
        WindowSpec(1400f, 876f, bars, density = 2f), WindowSpec(750f, 872f, bars, density = 2.477f))

    @Test fun clipMeltsAtItsColumnTheBandBeyondIsStill() {
        var seen = 0
        for (win in wins) for (lyrics in listOf(0f, 1f)) {
            val l = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = lyrics))
            val st = l.stage ?: continue
            val col = l.clipStage ?: continue
            if (l.stageMelt <= 0.5f) continue
            seen++
            val end = CanvasSeam.meltRight(st.r, l.stageMelt, 1f)
            assertEquals("$win: the melt ends at the column's edge", col.r, end, 0.01f)
            assertEquals("$win: the still band as wide as the melt", l.stageMelt, st.r - end, 0.01f)
            assertEquals("$win: no clip, the old melt", st.r, CanvasSeam.meltRight(st.r, l.stageMelt, 0f), 0f)
            for ((cw, ch) in listOf(1080 to 1920, 1080 to 1080, 1920 to 1080)) {
                val f = CanvasFit.box(col, cw, ch)
                val band = CanvasSeam.bandStage(st, col)
                assertTrue("$win $cw×$ch: no glow band at a clip's right edge on its column's edge", !(f.r < band.r - 0.5f) || f.r < col.r - 0.5f)
            }
        }
        assertTrue("two-column forms seen", seen >= 3)
    }

    @Test fun meltMovesSmoothlyWithTheClip() {
        var last = 1000f
        for (i in 0..10) { val r = CanvasSeam.meltRight(1000f, 40f, i / 10f); assertTrue(r <= last); assertTrue(last - r <= 4.01f); last = r }
    }
}
