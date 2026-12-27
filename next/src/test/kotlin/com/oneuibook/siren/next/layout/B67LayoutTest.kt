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
            // (12-27 "플레이어 걍 좀 더 아래로 붙이자": down to the strip's foot line)
            // (12-27: the tablet's player alone is in its wide form, whose card is 10dp lower: the page has the whole one of its own)
            val card = if (WindowKind.of(win) == WindowKind.TABLET_SPLIT) Layout.rest(WindowKind.TABLET_SPLIT, lyrics.pane, win, inSplit = true).let { r -> player.plateau.copy(t = player.plateau.b - r.card.h).offset(0f, r.strip.b - player.strip.b) } else player.plateau
            assertEquals("plateau on $win", card.offset(0f, player.strip.b - player.plateau.b), lyrics.plateau)
            assertEquals("whole card's rows on $win", card.h, PlateauRows.of(lyrics.plateau.w, 0f, lyrics.form).height, 0.05f)
            assertTrue("chips over the plateau on $win", lyrics.chips.b <= lyrics.plateau.t - 7.99f)
        }
    }

    /**
     * User "가사에서 전체로 갈때 꺼내지는 아래쪽 미러가 약하네": the split's lyrics page to the whole window, the mirror at its
     * end's strength against the cover all the way. b84 T1 + T2 (user 12-12 "미러-아래미러가 들어갈때 혼자 흐려짐", "들어가기
     * 마지막 단계와 들어간 후 흐림 레벨이 다름"; this check changed on purpose): the mirror has no schedule of its own (it
     * was full from a quarter of the way while the cover was still faint), so what shows of it (mirror × the cover's layer)
     * and the poured cover move on the cover's one curve, never a jump, at the start and at the end too.
     */
    @Test fun mirrorComesInEarlyOnExpandFromTheLyrics() {
        for (win in splits) {
            val start = Layout.compute(win, Progress(open = 1f, expand = 0f, lyrics = 1f))
            val end = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = 1f))
            var lastSeen = start.mirror * start.coverAlpha
            var lastPour = start.pour
            for (i in 1..100) {
                val e = i / 100f
                val l = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f))
                assertEquals("mirror at $e on $win: the big cover's own", end.mirror, l.mirror, 1e-4f)
                val seen = l.mirror * l.coverAlpha
                assertTrue("no jump at $e on $win: $lastSeen → $seen", kotlin.math.abs(seen - lastSeen) <= 0.05f)
                assertTrue("pour, no jump at $e on $win: $lastPour → ${l.pour}", kotlin.math.abs(l.pour - lastPour) <= 0.05f)
                assertEquals("the poured cover gives way as the cover comes, at $e on $win", 1f, l.pour + l.coverAlpha, 1e-3f)
                lastSeen = seen; lastPour = l.pour
            }
            assertEquals(end.pour, lastPour, 1e-4f)
        }
    }
}
