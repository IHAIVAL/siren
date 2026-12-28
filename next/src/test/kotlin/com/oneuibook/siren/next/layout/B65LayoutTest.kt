package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 0.0.15 b65 device feedback: the layout parts (E, G5/G1, G6). */
class B65LayoutTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    private val splits = listOf(WindowSpec(707f, 823f, bars), WindowSpec(823f, 707f, bars), WindowSpec(1400f, 876f, bars),
        WindowSpec(843f, 982f, bars, density = 2.2f))
    private val oneColumn = listOf(WindowSpec(411f, 891f, bars), WindowSpec(369f, 905f, bars), WindowSpec(475f, 751f, bars),
        WindowSpec(704f, 933f, bars), WindowSpec(876f, 1400f, bars))

    /**
     * E (recording 97cec114, "가운데 선이 툭 나타남"): opening and closing beside the pages, the band and the grip are there
     * at the pane's left edge; from 0.98 to 1 they go on where they were. The grip takes no touch until the player is open.
     * 12-28 ("그냥 쭝 나타나서 같이 늘어나거든"): the band has no width before the last [Layout.BAND_WAY] of the way, and opens there.
     */
    @Test fun bandAndGripComeInWithThePane() {
        for (win in splits) {
            var last: PlayerLayout? = null
            for (i in 5..100) {
                val open = i / 100f
                val l = Layout.compute(win, Progress(open = open))
                val band = assertNotNull("band at open $open on $win", l.band).let { l.band!! }
                assertNotNull("grip at open $open on $win", l.handle)
                assertEquals("band at the pane's left edge, open $open", l.pane.l, band.r, 0.5f)
                assertEquals("touch only once open", open >= 1f, l.handleTouch)
                assertEquals("the grip comes with the gap, open $open", l.band!!.w / SplitShare.BAND, l.bandAlpha, 1e-3f)
                last?.let { p ->
                    val step = abs(p.band!!.r - band.r) + abs(p.band.t - band.t) + abs(p.band.b - band.b)
                    assertTrue("band moves on, no jump at open $open on $win ($step dp)", step < 0.08f * win.w)
                    assertTrue("alpha goes on at open $open", abs(p.bandAlpha - l.bandAlpha) < 0.3f)
                }
                last = l
            }
            val near = Layout.compute(win, Progress(open = 0.98f)).band!!
            val at = Layout.compute(win, Progress(open = 1f)).band!!
            assertTrue("0.98 → 1 on $win: $near → $at", abs(near.l - at.l) < 12f && abs(near.r - at.r) < 12f)
        }
    }

    /**
     * G6 with the user's "플래토를 좀 내려서 가리자": a 9:16 clip and the wolf's 0.46 one, as wide as the stage from its
     * top, never end in the open stage above the plateau: behind its card, under it (the gap to the strip, where the
     * soft band takes the seam, 0.0.16 C3) or past the stage.
     */
    @Test fun clipFootIsBehindThePlateauOrPastTheStage() {
        for (win in oneColumn + splits) for (e in listOf(0f, 1f)) {
            val l = Layout.compute(win, Progress(open = 1f, expand = e))
            val stage = l.stage ?: l.content
            for ((cw, ch) in listOf(1080 to 1920, 460 to 1000)) {
                val f = CanvasFit.box(stage, cw, ch)
                assertTrue("$cw×$ch on $win e=$e: foot ${f.b}, plateau ${l.plateau}, stage $stage",
                    f.b >= stage.b || f.b > l.plateau.t + 16f || l.plateau.l >= stage.r - 1f)
            }
        }
    }

    /** 0.0.16 C1 (recording: the clip jumped as the lyrics opened): the clip's place moves on, never jumps, as the stage does. */
    @Test fun clipPlaceMovesOnWithTheStage() {
        for (win in splits + oneColumn) for (pair in listOf(1080 to 1920, 460 to 1000)) {
            val stages = (0..100).map { i ->
                val l = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = i / 100f))
                l.stage ?: l.content
            }
            val boxes = stages.map { CanvasFit.box(it, pair.first, pair.second) }
            val total = abs(boxes.last().w - boxes.first().w) + abs(boxes.last().h - boxes.first().h) + 1f
            for (i in 1..100) {
                val d = abs(boxes[i].w - boxes[i - 1].w) + abs(boxes[i].h - boxes[i - 1].h) + abs(boxes[i].t - boxes[i - 1].t)
                // (b68 item 16: a clip standing whole at the start and as wide at the end changes little in all, so a
                // step is also allowed what the stage's own step moves it, at most: as wide, its height growing by its own shape's share)
                val ds = abs(stages[i].w - stages[i - 1].w) + abs(stages[i].h - stages[i - 1].h) + abs(stages[i].t - stages[i - 1].t)
                assertTrue("step $i on $win: $d of $total (stage $ds)", d <= maxOf(0.03f * total, (1f + pair.second.toFloat() / pair.first) * ds * 1.05f) + 0.5f)
            }
        }
    }
}
