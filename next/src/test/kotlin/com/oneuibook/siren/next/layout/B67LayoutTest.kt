package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.0.17 b67 device feedback, the layout parts (2.0.0): the gaps at the foot, the lyrics page's plateau, the mirror on expand. */
class B67LayoutTest {
    private val gestures = Insets(top = 24f, bottom = 0f, gesture = 24f)
    private val bars = Insets(top = 24f, bottom = 24f)
    private val all = listOf(WindowSpec(411f, 891f, gestures), WindowSpec(369f, 905f, gestures), WindowSpec(475f, 751f, gestures),
        WindowSpec(704f, 933f, gestures), WindowSpec(876f, 1400f, gestures), WindowSpec(707f, 823f, gestures), WindowSpec(823f, 707f, gestures),
        WindowSpec(891f, 411f, gestures), WindowSpec(1400f, 876f, gestures))
    private val splits = listOf(WindowSpec(707f, 823f, bars), WindowSpec(823f, 707f, bars), WindowSpec(1400f, 876f, bars))

    /**
     * User "스와이프 제스처-재생중바-플래토 사이 간격은 줄여": the card's foot STRIP_DOCK_GAP (8dp) over the strip on every
     * window, beside the pages too; on a gesture window the strip's foot 16dp over the window's edge.
     */
    @Test fun cardEightOverTheStripAndTheStripSixteenOverTheEdge() {
        for (win in all) for (e in floatArrayOf(0f, 1f)) {
            val kind = WindowKind.of(win)
            if (e > 0f && !kind.split) continue
            val lay = Layout.compute(win, Progress(open = 1f, expand = e))
            assertEquals("card over the strip on $win e=$e (${lay.plateau} ${lay.strip})", Classic.STRIP_DOCK_GAP, lay.strip.t - lay.plateau.b, 0.6f)
            val r = Layout.rest(kind, lay.pane, win, inSplit = kind.split && e < 1f)
            if (r.form == Classic.Form.BLEED || r.form == Classic.Form.BLEED_SIDE)
                assertEquals("strip foot over the edge on $win e=$e", Classic.STRIP_GESTURE_MAX + Classic.STRIP_GAP, lay.pane.b - lay.strip.b, 0.6f)
        }
    }

    /** User "축소 플래토 안하기로 했잖아": the lyrics page keeps the player's whole plateau, its title rows and all. */
    @Test fun lyricsPageHasTheWholePlateau() {
        for (win in all) {
            val player = Layout.compute(win, Progress(open = 1f))
            val lyrics = Layout.compute(win, Progress(open = 1f, lyrics = 1f))
            if (lyrics.form.kind != Classic.Form.BLEED && lyrics.form.kind != Classic.Form.BLEED_SIDE) continue
            // (b68 P2: as far down as the strip goes)
            assertEquals("plateau on $win", player.plateau.offset(0f, player.strip.h - Layout.STRIP_PEEK), lyrics.plateau)
            assertEquals("whole card's rows on $win", player.plateau.h, PlateauRows.of(lyrics.plateau.w, 0f, lyrics.form).height, 0.05f)
            assertTrue("chips over the plateau on $win", lyrics.chips.b <= lyrics.plateau.t - 7.99f)
        }
    }

    /**
     * User "가사에서 전체로 갈때 꺼내지는 아래쪽 미러가 약하네": the split's lyrics page to the whole window, the mirror at its
     * end's strength from a quarter of the way on, and the poured cover gone by then; never a jump on the way.
     */
    @Test fun mirrorComesInEarlyOnExpandFromTheLyrics() {
        for (win in splits) {
            val end = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = 1f))
            var last = Layout.compute(win, Progress(open = 1f, expand = 0f, lyrics = 1f)).mirror
            for (i in 1..100) {
                val e = i / 100f
                val l = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f))
                if (e >= Layout.MIRROR_WAY) {
                    assertEquals("mirror at $e on $win", end.mirror, l.mirror, 1e-4f)
                    assertEquals("pour at $e on $win", end.pour, l.pour, 1e-4f)
                }
                assertTrue("no jump at $e on $win: $last → ${l.mirror}", kotlin.math.abs(l.mirror - last) <= 0.05f)
                last = l.mirror
            }
        }
    }
}
