package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.6.1 (user 12-20 "커스텀 커버 3:4이미지인데 맨 위부터 시작하네. 위쪽 미러도 있어야할듯", 폴드 울트라 split pane): a user's
 * own tall cover photo (a still with no clip) stands from the cover's top, the glow above it as the cover's mirror; a
 * Canvas clip keeps the stage's top (F1).
 */
class StillPhotoTopTest {
    private val bars = Insets(top = 24f, bottom = 24f)

    private fun place(win: WindowSpec, p: Progress, w: Int, h: Int, still: Boolean): Pair<CanvasFit.Placed, PlayerLayout> {
        val lay = Layout.compute(win, p, 0.5f)
        val rests = ClipPlace.restsOf(p, lay) { q -> Layout.compute(win, q, 0.5f) }
        val crops = CanvasFit.cropsBands(WindowKind.of(win))
        return ClipPlace.place(rests, w, h, 0, 0, crops, 0f, CanvasFit.splitZoom(WindowKind.of(win)), still = still) to lay
    }

    @Test fun aTallPhotoStandsFromTheCoversTop() {
        // (폴드 울트라 main, split: the pane 351.5dp wide, its square cover 39dp down)
        val split = WindowSpec(707f, 823f, bars)
        val (photo, lay) = place(split, Progress(open = 1f), 900, 1200, still = true)
        val o = lay.content
        val cover = lay.cover.offset(-o.l, -o.t)
        assertTrue("the cover stands under the status bar ${lay.cover}", cover.t > bars.top)
        assertEquals("from the cover's top", cover.t, photo.pic.t, 0.01f)
        assertEquals("as wide as the pane", o.w, photo.pic.w, 0.01f)
        assertEquals(photo.pic.w * 4f / 3f, photo.pic.h, 0.01f)
        val (clip, _) = place(split, Progress(open = 1f), 900, 1200, still = false)
        assertEquals("a clip keeps the stage's top", 0f, clip.pic.t, 0.01f)
        // (the whole window: the photo from the cover's top too, as tall as the room under it)
        val (whole, wl) = place(split, Progress(open = 1f, expand = 1f), 900, 1200, still = true)
        assertEquals(wl.cover.t - wl.content.t, whole.pic.t, 0.01f)
        assertTrue("its top under the status bar ${whole.pic}", whole.pic.t >= bars.top - 0.01f)
        // (폴드 울트라 cover screen: a 9:16 photo from its cover's top, full width)
        val phone = WindowSpec(369f, 905f, bars)
        val (tall, pl) = place(phone, Progress(open = 1f), 1080, 1920, still = true)
        assertEquals(pl.cover.t, tall.pic.t, 0.01f)
        assertEquals(369f, tall.pic.w, 0.01f)
    }

    /** On one column of two (폴드 울트라 unfolded on its side, whole window) the photo's middle is the cover's, inside the column. */
    @Test fun inAColumnThePhotoStandsOnTheCoversMiddle() {
        val side = WindowSpec(823f, 707f, bars)
        val p = Progress(open = 1f, expand = 1f)
        val lay = Layout.compute(side, p, 0.5f)
        val rests = ClipPlace.restsOf(p, lay) { q -> Layout.compute(side, q, 0.5f) }
        assertTrue("one column of two ${rests[0].col}", rests[0].inColumn)
        val (photo, _) = place(side, p, 900, 1200, still = true)
        val col = rests[0].col
        val cover = rests[0].cover!!
        assertTrue("inside the column ${photo.pic} in $col", photo.pic.t >= col.t - 0.01f && photo.pic.b <= col.b + 0.01f)
        if (photo.pic.h < col.h - 1f) {
            val lo = col.t + photo.pic.h / 2f; val hi = col.b - photo.pic.h / 2f
            assertEquals(cover.cy.coerceIn(lo, hi), photo.pic.cy, 0.01f)
        }
    }

    @Test fun theColumnOnlyMovesItsTop() {
        val col = Box(0f, 0f, 350f, 800f)
        assertEquals(Box(0f, 39f, 350f, 800f), ClipPlace.stillCol(col, Box(0f, 39f, 350f, 389f)))
        assertEquals("no cover: as it was", col, ClipPlace.stillCol(col, null))
        assertEquals("a cover at the top: as it was", col, ClipPlace.stillCol(col, Box(0f, 0f, 350f, 350f)))
    }
}
