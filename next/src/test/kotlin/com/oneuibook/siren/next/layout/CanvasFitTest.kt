package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/CANVAS_PLAN.md V3 / F1–F3 with 2.0.0 b68 item 16 (user 12-08 "그건 블랙바 들어간거만 하기로 했잖아": only a clip
 * with baked black bands fills the main screen; an ordinary one stands whole, the plan's 12-07 rule, the sides the clip's
 * own glow). b65 G6's "always as wide as the stage" is withdrawn by that.
 */
class CanvasFitTest {
    private fun close(what: String, want: Float, got: Float, eps: Float = 0.005f) = assertEquals(what, want, got, eps)

    /** As wide as the stage, from its top, its own shape kept. */
    private fun fills(s: Box, f: Box, cw: Int, ch: Int) {
        assertEquals("from the left", s.l, f.l, 0.01f); assertEquals("as wide", s.w, f.w, 0.01f); assertEquals("from the top", s.t, f.t)
        close("shape kept", cw.toFloat() / ch, f.w / f.h)
    }

    /** As tall as the stage, in its middle, from its top: nothing cut. */
    private fun standsWhole(s: Box, f: Box, cw: Int, ch: Int) {
        assertEquals("from the top", s.t, f.t); assertEquals("as tall", s.h, f.h, 0.01f)
        assertEquals("in the middle", s.cx, f.cx, 0.01f)
        assertTrue("never wider than the stage", f.w <= s.w + 0.01f)
        close("shape kept", cw.toFloat() / ch, f.w / f.h)
    }

    @Test fun phoneAndCoverScreenUpright() {
        val s = Box(0f, 0f, 968f, 2376f)
        val f = CanvasFit.box(s, 1080, 1920)
        fills(s, f, 1080, 1920)
        close("72 % of the height", 0.72f, f.h / s.h)
    }

    @Test fun ultraSplitLeftPane() {
        val s = Box(0f, 0f, 928f, 2160f)
        val f = CanvasFit.box(s, 720, 1280)
        fills(s, f, 720, 1280)
        close("76 % of the height", 0.76f, f.h / s.h)
    }

    @Test fun ultraFullInnerStandsWholeInTheMiddle() {
        // (b68 item 16: was as wide as the screen, 1.92× the cover screen's, 230dp cut top and foot; now the plan's
        // table: as tall, 65 % of the width, in the middle, the glow either side)
        val s = Box(0f, 0f, 1856f, 2160f)
        val f = CanvasFit.box(s, 1080, 1920)
        standsWhole(s, f, 1080, 1920)
        close("65 % of the width", 0.655f, f.w / s.w, 0.01f)
        // (in dp: 750 × 872 → 490 wide)
        val dp = CanvasFit.box(Box(0f, 0f, 750f, 872f), 1080, 1920)
        close("490dp", 490.5f, dp.w, 0.5f)
    }

    @Test fun ultraSideHalfFillsLosingItsFoot() {
        // (F3: 1.7 % either side would be left: the width is filled, 3.4 % cut, all at the foot)
        val s = Box(1080f, 0f, 2160f, 1856f)
        val f = CanvasFit.box(s, 1080, 1920)
        fills(s, f, 1080, 1920)
        close("3.4 % cut, all at the foot", 0.034f, (f.b - s.b) / s.h, 0.001f)
    }

    @Test fun wolfClipNarrowerThanNineSixteen() {
        // (the wolf clip of the b65 capture, 0.46 wide to tall: as wide on the upright stages, whole in the middle on the
        // wide ones)
        for (s in listOf(Box(0f, 0f, 968f, 2376f), Box(0f, 0f, 928f, 2160f))) fills(s, CanvasFit.box(s, 460, 1000), 460, 1000)
        for (s in listOf(Box(0f, 0f, 1856f, 2160f), Box(1080f, 0f, 2160f, 1856f))) standsWhole(s, CanvasFit.box(s, 460, 1000), 460, 1000)
    }

    @Test fun otherShapes() {
        // (a square clip on a phone: as wide, from the top, the rest below)
        val phone = Box(0f, 0f, 400f, 880f)
        assertEquals(Box(0f, 0f, 400f, 400f), CanvasFit.box(phone, 600, 600))
        // (a 4:3 clip on a wide stage: as tall, in the middle, nothing cut)
        val wide = Box(0f, 0f, 1600f, 800f)
        standsWhole(wide, CanvasFit.box(wide, 1080, 810), 1080, 810)
        // (nothing to place: the stage)
        val s = Box(0f, 0f, 100f, 160f)
        assertEquals(s, CanvasFit.box(s, 0, 0))
    }

    /** C5: the screens (dp), an ordinary 9:16 clip: never wider than the height-fit unless the sides would be thin, only the foot ever cut. */
    @Test fun screensTable() {
        val screens = mapOf(
            "폴드 울트라 cover" to Box(0f, 0f, 391f, 960f),
            "폴드 울트라 main full" to Box(0f, 0f, 750f, 872f),
            "폴드 울트라 split pane" to Box(0f, 0f, 375f, 872f),
            "폴드 울트라 two columns" to Box(0f, 0f, 436f, 750f),
            "와이드 폴드 main" to Box(0f, 0f, 823f, 707f),
            "tablet upright" to Box(0f, 0f, 876f, 1400f),
            "tablet on its side, left half" to Box(0f, 0f, 700f, 876f),
        )
        for ((name, s) in screens) for ((cw, ch) in listOf(1080 to 1920, 720 to 1280, 460 to 1000, 1080 to 1350)) {
            val f = CanvasFit.box(s, cw, ch)
            val ar = cw.toFloat() / ch
            assertEquals("$name $cw×$ch from the top", s.t, f.t)
            assertTrue("$name $cw×$ch inside the sides", f.l >= s.l - 0.01f && f.r <= s.r + 0.01f)
            val tallW = s.h * ar
            if (f.b > s.b + 0.01f) {
                // (cut: only where the sides would be thin, F3, and then only at the foot)
                assertTrue("$name $cw×$ch cut although its sides are wide: ${tallW / s.w}", tallW / s.w > CanvasFit.FILL_AT - CanvasFit.RAMP)
                assertTrue("$name $cw×$ch cut more than an eighth: ${f.b - s.b}", (f.b - s.b) / s.h < 0.12f)
            } else assertTrue("$name $cw×$ch: as wide (F1) or as tall (F2), nothing cut: $f in $s",
                kotlin.math.abs(f.w - s.w) < 0.01f || kotlin.math.abs(f.h - s.h) < 0.01f)
        }
        // (폴드 울트라 main full: 490dp, the plateau's 542 wider; the cover screen and the split as before)
        close("main full width", 490.5f, CanvasFit.box(screens.getValue("폴드 울트라 main full"), 1080, 1920).w, 0.5f)
    }

    /** C4: a picture with bands cut away (HERO, 0.82) fills the main screen from 90 %; an ordinary clip that shape does not. */
    @Test fun bandedClipFillsFromNinetyPercent() {
        val main = Box(0f, 0f, 750f, 872f)
        // (HERO's picture 1080 × 1317: tall-fit 715 = 95 % of 750)
        val hero = CanvasFit.box(main, 1080, 1317, banded = true)
        fills(main, hero, 1080, 1317)
        assertTrue("only its foot behind the plateau", hero.b > main.b && hero.b - main.b < 50f)
        // (a banded picture far narrower stands whole, as an ordinary clip)
        standsWhole(main, CanvasFit.box(main, 1080, 1920, banded = true), 1080, 1920)
        // (the split pane: as wide as before, from the top)
        fills(Box(0f, 0f, 375f, 872f), CanvasFit.box(Box(0f, 0f, 375f, 872f), 1080, 1317, banded = true), 1080, 1317)
    }

    /** Between standing whole and filling, the width moves on: no jump as the stage changes. */
    @Test fun noJumpAcrossTheFill() {
        for (banded in listOf(false, true)) {
            var last: Box? = null
            for (i in 0..2800) {
                val s = Box(0f, 0f, 300f + i * 0.25f, 872f)
                val f = CanvasFit.box(s, 1080, 1920, banded)
                last?.let { p -> assertTrue("w ${s.w}: ${p.w} → ${f.w}, ${p.h} → ${f.h}", kotlin.math.abs(f.w - p.w) < 2f && kotlin.math.abs(f.h - p.h) < 4f) }
                last = f
            }
        }
    }

    /**
     * b68 item 1 B2' / C4: a clip with baked bands shows its picture alone on the main screens, fitted as its picture (HERO,
     * 1080 × 2340 round a 1080 × 1317 picture: the 폴드 울트라 main screen's whole width), the file laid round it; the
     * cover screen and phones keep the whole file. A clip without bands stands the same everywhere.
     */
    @Test fun bandedClipsShowTheirPictureOnTheMainScreens() {
        val main = Box(0f, 0f, 750f, 872f)
        val p = CanvasFit.placed(main, 1080, 2340, 511, 512, crops = true)
        assertTrue(p.cropped)
        assertEquals(750f, p.pic.w, 0.01f)
        assertEquals(0f, p.pic.t, 0.01f)
        assertEquals(750f * 1317f / 1080f, p.pic.h, 0.01f)
        val s = 750f / 1080f
        assertEquals(-511f * s, p.file.t, 0.01f)
        assertEquals(p.pic.b + 512f * s, p.file.b, 0.01f)
        assertEquals(p.pic.w, p.file.w, 0.01f)
        // (the cover screen: the whole file, bands and all; 2.5.0 V1: its picture at the top of the open space at 0 %,
        // the top band above the screen, CanvasFit.shift)
        val cover = Box(0f, 0f, 391f, 960f)
        val whole = CanvasFit.box(cover, 1080, 2340)
        val cs = whole.w / 1080f
        assertEquals(CanvasFit.Placed(whole.offset(0f, -511f * cs), whole.offset(0f, -511f * cs)),
            CanvasFit.placed(cover, 1080, 2340, 511, 512, crops = false))
        // (no bands: the same box whatever the window)
        assertEquals(CanvasFit.placed(main, 720, 1280, 0, 0, crops = false).pic, CanvasFit.placed(main, 720, 1280, 0, 0, crops = true).pic)
        assertFalse(CanvasFit.placed(main, 720, 1280, 0, 0, crops = true).cropped)
        for (k in WindowKind.entries) assertEquals(k.name, k in setOf(WindowKind.UPRIGHT_SINGLE, WindowKind.WIDE_SINGLE, WindowKind.WIDE_SIDE,
            WindowKind.FOLD_SPLIT, WindowKind.TABLET_SPLIT), CanvasFit.cropsBands(k))
    }

    /**
     * b84 (user 12-12, 폴드 울트라 main on its side, a tall clip 0.78 of its column with blurred sides: "캔버스 이정도면
     * 좌우 블러넣지말고 위아래를 잘라"): in the cover's column of two (no plateau under the clip) a clip from 0.75 of the
     * column's width fills it, losing its top and its foot alike; narrower ones and stages with the plateau as before.
     */
    @Test fun aColumnCropsTopAndFootInsteadOfBlurredSides() {
        val col = Box(0f, 0f, 411f, 707f)
        for ((cw, ch) in listOf(460 to 1000, 1080 to 1920)) {
            val tallW = col.h * cw / ch
            assertTrue("$cw×$ch over the line: ${tallW / col.w}", tallW / col.w >= CanvasFit.COLUMN_FILL_AT)
            val p = CanvasFit.placed(col, cw, ch, 0, 0, crops = true)
            assertEquals("$cw×$ch as wide", col.w, p.pic.w, 0.01f)
            assertEquals("$cw×$ch centred: as much cut at the top as at the foot", col.t - p.pic.t, p.pic.b - col.b, 0.01f)
            assertTrue("$cw×$ch cut", p.pic.t < col.t)
        }
        // (with the plateau under it, the one-column rule: whole, from the top)
        val plate = Box(20f, 500f, 391f, 690f)
        val withPlate = CanvasFit.placed(col, 460, 1000, 0, 0, crops = true, plateau = plate)
        assertEquals(col.t, withPlate.pic.t, 0.01f)
        // (a clip far narrower than the column stands whole)
        val narrow = CanvasFit.placed(Box(0f, 0f, 700f, 707f), 460, 1000, 0, 0, crops = true)
        assertEquals(707f, narrow.pic.h, 0.01f)
        // (b84, user "이거 왜 축소되는거지?": one column of two with the plateau in it (lyrics open) frames the clip as without it)
        val c2 = Box(0f, 0f, 436f, 750f); val p2 = Box(16f, 476f, 420f, 706f)
        assertEquals(CanvasFit.placed(c2, 330, 720, 0, 0, true).pic, CanvasFit.placed(c2, 330, 720, 0, 0, true, p2, inColumn = true).pic)
    }

    @Test fun noLiveGlowOnThePhoneShapedWindows() {
        // (2.5.0 round CA1: a phone and the cover screens, upright or on their sides, keep the cover's mirror round a clip)
        val phoneShaped = setOf(WindowKind.PHONE, WindowKind.SHORT_COVER, WindowKind.PHONE_SIDE, WindowKind.SHORT_SIDE)
        for (k in WindowKind.entries) assertEquals(k.name, k !in phoneShaped, CanvasFit.liveGlow(k))
    }

    @Test fun theSplitPaneZoomsABandedPictureToThePlateau() {
        // (2.5.0 round item 1: a square picture in a 375dp split pane: grown until its foot meets the plateau, its sides
        // cut by at most 12 % each; without the zoom, as wide as the pane)
        val stage = Box(0f, 0f, 375f, 800f)
        val low = Box(8f, 560f, 367f, 760f)
        val flat = CanvasFit.placed(stage, 720, 1280, 280, 280, crops = true, plateau = low)
        assertEquals(375f, flat.pic.w, 0.5f)
        val far = CanvasFit.placed(stage, 720, 1280, 280, 280, crops = true, plateau = low, zoom = CanvasFit.SPLIT_ZOOM)
        assertEquals("12 % a side at most", 375f / (1f - 2f * CanvasFit.SPLIT_ZOOM), far.pic.w, 0.5f)
        assertEquals("centred", stage.cx, far.pic.cx, 0.5f)
        assertTrue("foot above the plateau", far.pic.b <= low.t + 0.5f)
        val near = Box(8f, 420f, 367f, 620f)
        val met = CanvasFit.placed(stage, 720, 1280, 280, 280, crops = true, plateau = near, zoom = CanvasFit.SPLIT_ZOOM)
        assertEquals("grown until its foot meets the plateau", near.t, met.pic.b, 0.5f)
        assertTrue("less than 12 % a side there", (met.pic.w - stage.w) / 2f / met.pic.w < CanvasFit.SPLIT_ZOOM)
        // (a clip without bands, and the windows with no split pane: as they were)
        assertEquals(CanvasFit.placed(stage, 720, 1280, 0, 0, crops = true, plateau = low),
            CanvasFit.placed(stage, 720, 1280, 0, 0, crops = true, plateau = low, zoom = CanvasFit.SPLIT_ZOOM))
        for (k in WindowKind.entries) assertEquals(k.name,
            if (k == WindowKind.FOLD_SPLIT || k == WindowKind.TABLET_SPLIT) CanvasFit.SPLIT_ZOOM else 0f, CanvasFit.splitZoom(k), 0f)
    }
}
