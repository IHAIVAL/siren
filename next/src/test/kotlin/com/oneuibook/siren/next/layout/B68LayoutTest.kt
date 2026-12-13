package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.0.0 b68 device feedback: the layout parts (item 7 V1–V5). */
class B68LayoutTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    /** The two-column screens: 폴드 울트라 inner on its side (two densities), 와이드 폴드 inner on its side, the tablet on its side. */
    private val twoCol = listOf(WindowSpec(823f, 707f, bars), WindowSpec(872f, 750f, bars, density = 2.477f), WindowSpec(933f, 704f, bars),
        WindowSpec(1400f, 876f, bars, density = 2f))
    /** Upright ones whose stage melts once the lyrics open beside the cover. */
    private val upright = listOf(WindowSpec(707f, 823f, bars), WindowSpec(750f, 872f, bars, density = 2.477f), WindowSpec(876f, 1400f, bars, density = 2f))
    private val clips = listOf(1080 to 1920, 460 to 1000, 1080 to 1080, 1080 to 1317)

    /** V1 / V4 (user "침범시발 침범"): wherever the stage melts, a clip never runs past its own column, its melt the mirror's alone. */
    @Test fun clipNeverPastItsColumn() {
        for (win in twoCol + upright) for (e in listOf(0f, 1f)) for (i in 0..10) {
            val l = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = i / 10f))
            val stage = l.stage ?: continue
            val col = assertNotNull(l.clipStage).let { l.clipStage!! }
            assertEquals("$win e=$e l=${i / 10f}: the column is the stage less its melt", stage.r - l.stageMelt, col.r, 0.01f)
            // (the column ends where the cover's does, or, the tablet's cover made smaller in its middle (b68 Z3), at its
            // column's edge: before the lyrics' panel, never in it)
            if (l.stageMelt > 0.5f && i == 10) assertTrue("$win e=$e: the column ends before the lyrics, ${col.r} vs ${l.cover.r} / ${l.lyrics.l}",
                col.r <= l.cover.r + 0.5f || col.r <= l.lyrics.l - LyricsLook.BIG_PAD + 0.5f)
            for ((cw, ch) in clips) for (banded in listOf(false, true)) {
                val f = CanvasFit.box(col, cw, ch, banded)
                assertTrue("$win e=$e l=${i / 10f} $cw×$ch: clip ${f.r} past its column ${col.r}", f.r <= col.r + 0.01f && f.l >= col.l - 0.01f)
            }
        }
    }

    /**
     * V3: on two columns the plateau and the 재생 중 strip stand the same from the middle and from the window's edge (they
     * began on the middle line, 0 / 16; 8 / 8 in 2.0.0; Classic.TWO_COL_M since the 2.5.0 round Q1), and at rest no clip
     * lies under them.
     */
    @Test fun twoColumnCardSameFromEitherSide() {
        for (win in twoCol) {
            val l = Layout.compute(win, Progress(open = 1f, expand = 1f))
            if (l.form.kind != Classic.Form.TWO_COL) continue
            // (the cover's column: half; the tablet's full window a third, 2.5.0 round T3–T5, its block a half's width
            // centred in the rest)
            val colR = l.pane.l + l.pane.w * (if (WindowKind.of(win) == WindowKind.TABLET_SPLIT) Layout.TABLET_ONE_PANE else 0.5f)
            assertEquals("$win plateau centred right of the column", (colR + l.pane.r) / 2f, l.plateau.cx, 0.5f)
            assertEquals("$win plateau a half's width", l.pane.w / 2f - 2f * Classic.TWO_COL_M, l.plateau.w, 0.5f)
            assertEquals("$win strip as the plateau", l.plateau.l, l.strip.l, 0.5f)
            assertEquals("$win strip as the plateau", l.plateau.r, l.strip.r, 0.5f)
            val col = l.clipStage!!
            for ((cw, ch) in clips) {
                val f = CanvasFit.box(col, cw, ch)
                assertTrue("$win $cw×$ch: the clip ${f.r} clear of the plateau ${l.plateau.l}", f.r <= l.plateau.l - Classic.PLATEAU_FLOAT + 0.5f)
                assertTrue("$win $cw×$ch: the clip ${f.r} clear of the strip ${l.strip.l}", f.r <= l.strip.l - Classic.PLATEAU_FLOAT + 0.5f)
            }
        }
    }

    /**
     * 2.0.1 b69 item 5 F4 (user "영상 조금 더 넓혀", 폴드 울트라 main), 2.0.3 G1 (user "여전히 플래토보다 좁은데. 더 넓히고"):
     * on the upright main screens a standing clip's sharp part, inside its side soft bands, is as wide as the plateau under
     * it (2.0.1 put the box's edges on the plateau's and the bands fell inside it), from the stage's top.
     */
    @Test fun standingClipAtLeastThePlateauWide() {
        for (win in upright) {
            val l = Layout.compute(win, Progress(open = 1f, expand = 1f))
            val col = l.clipStage ?: l.stage ?: continue
            assertNotNull("$win: the plateau stands in the clip's column", CanvasFit.plateauIn(col, l.plateau))
            for ((cw, ch) in listOf(1080 to 1920, 460 to 1000)) {
                val plain = CanvasFit.box(col, cw, ch)
                val p = CanvasFit.placed(col, cw, ch, 0, 0, crops = true, plateau = l.plateau)
                val f = p.pic
                assertEquals("$win $cw×$ch from the top", col.t, f.t, 0.01f)
                if (plain.w < l.plateau.w + 2f * p.soft) {
                    assertEquals("$win $cw×$ch sharp part's left on the plateau's", l.plateau.l, f.l + p.soft, 1f)
                    assertEquals("$win $cw×$ch sharp part's right on the plateau's", l.plateau.r, f.r - p.soft, 1f)
                } else assertEquals("$win $cw×$ch: wide enough already", plain.w, f.w, 0.01f)
                assertTrue("$win $cw×$ch within its column", f.l >= col.l - 0.01f && f.r <= col.r + 0.01f)
            }
        }
        val ultra = Layout.compute(upright[1], Progress(open = 1f, expand = 1f))
        val f = CanvasFit.placed(ultra.clipStage ?: ultra.stage!!, 1080, 1920, 0, 0, crops = true, plateau = ultra.plateau).pic
        assertTrue("폴드 울트라 main: wider than 2.0.2's 543dp (${f.w})", f.w > 600f)
    }
}
