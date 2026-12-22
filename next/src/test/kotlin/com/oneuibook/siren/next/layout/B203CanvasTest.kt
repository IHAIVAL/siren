package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.0.2 b70 item 1 (user 12-08 14:13–14:27 KST, 폴드 울트라 main, ドライフラワー): "전체화면 캔버스 여전히 플래토보다
 * 좁은데. 더 넓히고 전환 애니메이션 꿀렁이는거 없애기", "블랙바 있는 영상인데 왜 확대 안하지", card "플래토 위에 전부 보임".
 */
class B203CanvasTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    /** 폴드 울트라 main upright, and the other upright main screens. */
    private val ultra = WindowSpec(750f, 872f, bars, density = 2.477f)
    private val upright = listOf(WindowSpec(707f, 823f, bars), ultra, WindowSpec(876f, 1400f, bars, density = 2f))

    private fun full(win: WindowSpec, lyrics: Float = 0f) = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = lyrics))
    private fun colOf(l: PlayerLayout) = l.clipStage ?: l.stage ?: l.content

    /** A 9:16 file round a picture [pw] × [ph] (file pixels), its bands [top] / the rest under it. */
    private class Banded(val pw: Int, val ph: Int, val top: Int) {
        val fh = pw * 16 / 9
        val bottom = fh - ph - top
    }
    /** ドライフラワー: a square picture, bands 25.7 % above and 17.9 % under. */
    private val square = Banded(540, 540, 247)
    private val tall = Banded(1080, 1317, 600)
    private val wide = Banded(1080, 810, 600)

    /** On its side: the plateau in the right column, the clip in the left. */
    private val ultraSide = WindowSpec(872f, 750f, bars, density = 2.477f)

    private fun placeAtRest(win: WindowSpec, b: Banded, lyrics: Float = 0f): CanvasFit.Placed {
        val l = full(win, lyrics)
        return CanvasFit.placed(colOf(l), b.pw, b.fh, b.top, b.bottom, crops = CanvasFit.cropsBands(WindowKind.of(win)), plateau = l.plateau)
    }

    /** C3: a banded picture stands from the top, the biggest whose foot stays above the plateau; its sharp part at least the plateau's. */
    @Test fun bandedSquareStandsWholeAboveThePlateau() {
        for (win in upright) {
            val l = full(win)
            val col = colOf(l)
            assertTrue("$win crops bands", CanvasFit.cropsBands(WindowKind.of(win)))
            assertNotNull(CanvasFit.plateauIn(col, l.plateau))
            val p = placeAtRest(win, square)
            assertTrue(p.cropped)
            assertEquals("$win from the stage's top", col.t, p.pic.t, 0.01f)
            assertEquals("$win square", p.pic.w, p.pic.h, 0.01f)
            val want = minOf(col.w, maxOf(l.plateau.t - col.t, l.plateau.w))
            assertEquals("$win as big as fits above the plateau", want, p.pic.w, 0.5f)
            if (l.plateau.t - col.t >= l.plateau.w)
                assertTrue("$win foot ${p.pic.b} above the plateau ${l.plateau.t}", p.pic.b <= l.plateau.t + 0.5f)
            assertEquals("$win in the middle", col.cx, p.pic.cx, 0.5f)
            if (p.pic.w < col.w - 0.5f) {
                assertTrue("$win soft bands ${p.soft} at least ${CanvasFit.MIN_SOFT}", p.soft >= CanvasFit.MIN_SOFT - 0.01f)
                assertTrue("$win sharp part ${p.pic.w - 2f * p.soft} the plateau's ${l.plateau.w} where it can",
                    p.pic.w - 2f * p.soft >= minOf(l.plateau.w, p.pic.w - 2f * CanvasFit.MIN_SOFT) - 0.5f)
            }
            // (the file round it: its bands outside the picture, scaled alike)
            val s = p.pic.w / square.pw
            assertEquals(p.pic.t - square.top * s, p.file.t, 0.01f)
            assertEquals(p.pic.b + square.bottom * s, p.file.b, 0.01f)
        }
        // (폴드 울트라 main: wider than the plateau, the whole picture above it)
        val l = full(ultra)
        val p = placeAtRest(ultra, square)
        assertTrue("폴드 울트라 ${p.pic.w} wider than the plateau ${l.plateau.w}", p.pic.w > l.plateau.w)
        assertTrue("폴드 울트라 foot ${p.pic.b}, plateau ${l.plateau.t}", p.pic.b <= l.plateau.t + 0.5f)
    }

    /** C4: a tall picture is never narrower than the plateau (its foot behind it); C5: a wide one fills the width above it. */
    @Test fun tallAndWideBandedPictures() {
        for (win in upright) {
            val l = full(win)
            val col = colOf(l)
            val t = placeAtRest(win, tall)
            assertEquals("$win tall: the plateau's width", minOf(col.w, maxOf(l.plateau.w, (l.plateau.t - col.t) * 1080f / 1317f)), t.pic.w, 0.5f)
            assertEquals(col.t, t.pic.t, 0.01f)
            val w = placeAtRest(win, wide)
            if ((l.plateau.t - col.t) * 1080f / 810f >= col.w) {
                assertEquals("$win wide: as wide as the stage", col.w, w.pic.w, 0.5f)
                assertTrue("$win wide: above the plateau", w.pic.b <= l.plateau.t + 0.5f)
            }
        }
    }

    /**
     * Where the plateau stands in the other column (on its side), a banded picture fills its column as before (2.0.0 C4);
     * the 폴드 울트라 main with the lyrics open keeps the plateau under the cover and the picture fills its column too.
     */
    @Test fun twoColumnsKeepTheColumnRule() {
        val l = full(ultraSide)
        val col = colOf(l)
        assertNull("the plateau is in the other column", CanvasFit.plateauIn(col, l.plateau))
        val p = placeAtRest(ultraSide, square)
        assertEquals(CanvasFit.box(col, square.pw, square.ph, banded = true), p.pic)
        val open = full(ultra, lyrics = 1f)
        assertEquals("폴드 울트라 lyrics open: as wide as its column", colOf(open).w, placeAtRest(ultra, square, lyrics = 1f).pic.w, 0.5f)
    }

    /**
     * K3: the lyrics opening and closing on the 폴드 울트라 main: the clip's width only ever moves one way (2.0.2 went
     * 546 → 496 → 531 → 377dp), for an ordinary clip and a banded one, and each end is its resting place.
     */
    @Test fun lyricsTransitionWidthMovesOneWay() {
        val crops = CanvasFit.cropsBands(WindowKind.of(ultra))
        val now = { p: Progress -> Layout.compute(ultra, p) }
        for (clip in listOf(Triple(1080, 1920, 0 to 0), Triple(square.pw, square.fh, square.top to square.bottom), Triple(460, 1000, 0 to 0))) {
            val (cw, ch, cut) = clip
            val widths = (0..200).map { i ->
                val p = Progress(open = 1f, expand = 1f, lyrics = i / 200f)
                ClipPlace.place(ClipPlace.restsOf(p, now(p), layout = now), cw, ch, cut.first, cut.second, crops).pic.w
            }
            val ends = listOf(0f, 1f).map { v ->
                val l = full(ultra, v)
                CanvasFit.placed(colOf(l), cw, ch, cut.first, cut.second, crops, l.plateau).pic.w
            }
            assertEquals("$cw×$ch closed: its resting width", ends[0], widths.first(), 0.01f)
            assertEquals("$cw×$ch open: its resting width", ends[1], widths.last(), 0.01f)
            val dir = Math.signum(widths.last() - widths.first())
            var back = 0
            for (i in 1 until widths.size) if ((widths[i] - widths[i - 1]) * dir < -0.01f) back++
            assertEquals("$cw×$ch frames going back (${widths.first()} → ${widths.last()})", 0, back)
        }
    }

    /** K1: the rests and their weights. */
    @Test fun restsMixOnlyWhatIsOnItsWay() {
        assertEquals(listOf(Progress(open = 1f, expand = 1f) to 1f), ClipPlace.rests(Progress(open = 1f, expand = 1f, controls = 0.3f)))
        val r = ClipPlace.rests(Progress(open = 1f, expand = 0.25f, lyrics = 0.5f))
        assertEquals(4, r.size)
        assertEquals(1f, r.sumOf { it.second.toDouble() }.toFloat(), 1e-5f)
        assertTrue(r.all { (q, _) -> q.expand in setOf(0f, 1f) && q.lyrics in setOf(0f, 1f) && q.controls == 1f })
    }
}
