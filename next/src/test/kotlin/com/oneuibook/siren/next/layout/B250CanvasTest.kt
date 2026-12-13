package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.ui.CanvasSeam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.5.0 (2.0.3 b71 round, docs: /mnt/project-files/next-009-feedback/2.0.3-round.md):
 *  - V1/V2 (user "커버에서도 조금은 위로 올려야겠다. 위치 배분이 이상해" / "이 위치배분 문제를 앱내 설정값으로"): a clip's
 *    picture stands at the setting's share of the open space between the stage's top and the plateau's.
 *  - S1–S3 (user "분할 블러 가사만인것도 이상하네. 반반"): the two-column seam band, half the clip's glow at the line.
 */
class B250CanvasTest {
    /** The 폴드 울트라 cover screen (dp) and its plateau, from the user's HERO screenshot. */
    private val cover = Box(0f, 0f, 391f, 960f)
    private val plate = Box(8f, 685f, 383f, 900f)

    /** Vaundy HERO: a 1080 × 2340 file round a 1080 × 1317 picture. */
    private fun hero(pos: Float, crops: Boolean = false, stage: Box = cover, plateau: Box? = plate) =
        CanvasFit.placed(stage, 1080, 2340, 511, 512, crops, plateau, pos)

    @Test fun heroOnTheCoverScreenStandsWhereTheSettingSays() {
        val s = 391f / 1080f
        val picH = 1317f * s
        val free = plate.t - cover.t - picH
        for (pos in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val p = hero(pos)
            val picT = p.file.t + 511f * s
            assertEquals("$pos", pos * free, picT, 0.01f)
            // (the whole file still, bands and all: the window keeps it)
            assertEquals(2340f * s, p.file.h, 0.01f)
            assertEquals(p.pic, p.file)
        }
        // (the default: as much dark above the picture as between it and the plateau, about 104dp each)
        val p = hero(CanvasFit.POS_COVER)
        val picT = p.file.t + 511f * s
        assertEquals(plate.t - (picT + picH), picT, 0.01f)
        assertEquals(104f, picT, 1f)
    }

    @Test fun onTheMainScreenZeroKeepsTheTopAndTheSliderMovesOnlyAShortPicture() {
        val main = Box(0f, 0f, 750f, 872f)
        val mPlate = Box(103f, 640f, 647f, 840f)
        val at0 = hero(CanvasFit.POS_MAIN, crops = true, stage = main, plateau = mPlate)
        assertEquals(CanvasFit.placed(main, 1080, 2340, 511, 512, true, mPlate), at0)
        assertEquals(0f, at0.pic.t, 0.01f)
        // (HERO's picture there is taller than the space, its foot behind the plateau (2.0.3 C4): nothing to move)
        assertEquals(at0.pic.t, hero(1f, crops = true, stage = main, plateau = mPlate).pic.t, 0.01f)
        // (a wide one, shorter than the space: 100 % sets its foot on the plateau)
        val wide = CanvasFit.placed(main, 1920, 1080, 0, 0, true, mPlate, 1f)
        assertTrue(wide.pic.h < mPlate.t)
        assertEquals(mPlate.t, wide.pic.b, 0.01f)
    }

    @Test fun anOrdinaryClipFillingTheSpaceIsNotMoved() {
        // (a 9:16 clip on the cover screen reaches the plateau: every position leaves it at the top)
        for (pos in listOf(0f, 0.5f, 1f)) {
            val p = CanvasFit.placed(cover, 720, 1280, 0, 0, false, plate, pos)
            assertEquals(CanvasFit.box(cover, 720, 1280, minW = CanvasFit.sharpFloor(plate.w, 720f / 1280f)), p.pic)
        }
    }

    @Test fun theSeamBandIsHalfTheClipsGlowOnTheLine() {
        val col = Box(0f, 0f, 436f, 750f)
        val band = CanvasSeam.band(col, 22f)
        assertEquals(414f, band.l, 0.01f); assertEquals(458f, band.r, 0.01f)
        assertEquals(1f, CanvasSeam.glowAt(band.l, band.l, band.r), 1e-4f)
        assertEquals(0.5f, CanvasSeam.glowAt(col.r, band.l, band.r), 1e-4f)
        assertEquals(0f, CanvasSeam.glowAt(band.r, band.l, band.r), 1e-4f)
        var last = 2f
        for (i in 0..44) { val g = CanvasSeam.glowAt(band.l + i, band.l, band.r); assertTrue(g <= last); last = g }
    }
}
