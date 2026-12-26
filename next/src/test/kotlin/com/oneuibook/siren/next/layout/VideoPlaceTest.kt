package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/VIDEO_PLAN.md 4 (user card 12-23 17:29 KST "영상인 곡부터"): where a song's own video stands in each kind of window. */
class VideoPlaceTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    private class Win(val name: String, val win: WindowSpec, val expand: Float = 1f)
    private val wins = listOf(
        Win("bar phone", WindowSpec(411f, 891f, bars)),
        Win("bar phone on its side", WindowSpec(891f, 411f, bars)),
        Win("폴드 울트라 cover", WindowSpec(391f, 960f, bars)),
        Win("폴드 울트라 cover on its side", WindowSpec(960f, 391f, bars)),
        Win("폴드 울트라 inner, beside the pages", WindowSpec(750f, 872f, bars, density = 2.477f), expand = 0f),
        Win("폴드 울트라 inner", WindowSpec(750f, 872f, bars, density = 2.477f)),
        Win("폴드 울트라 inner on its side", WindowSpec(872f, 750f, bars, density = 2.477f)),
        Win("폴드 울트라 inner on its side, beside the pages", WindowSpec(872f, 750f, bars, density = 2.477f), expand = 0f),
        Win("와이드 폴드 cover", WindowSpec(453f, 680f, bars)),
        Win("와이드 폴드 inner", WindowSpec(704f, 933f, bars)),
        Win("와이드 폴드 inner on its side", WindowSpec(933f, 704f, bars)),
        Win("tablet", WindowSpec(876f, 1400f, bars, density = 2f)),
        Win("tablet on its side", WindowSpec(1400f, 876f, bars, density = 2f)),
        Win("tablet on its side, beside the pages", WindowSpec(1400f, 876f, bars, density = 2f), expand = 0f),
    )
    private val shapes = listOf(16f / 9f, 4f / 3f, 1f, 9f / 16f, 2.39f)

    private fun lay(w: Win, video: VideoPlace.At?, lyrics: Float = 0f, sheet: Float = 0f, controls: Float = 1f, open: Float = 1f, expand: Float = w.expand) =
        Layout.compute(w.win, Progress(open = open, expand = expand, lyrics = lyrics, sheet = sheet, controls = controls), video = video)

    @Test fun offIsTheCoverToTheDot() {
        for (w in wins) for (l in listOf(0f, 0.4f, 1f)) {
            val a = lay(w, null, lyrics = l)
            // (a picture on its way out ends where the cover is, whatever its shape was)
            assertEquals(w.name, a, lay(w, VideoPlace.At(0f), lyrics = l))
            assertTrue("${w.name}: the cover's own square", near(a.cover, a.picture, 0.01f))
        }
    }

    @Test fun theWholePictureInTheCoversColumn() {
        for (w in wins) for (shape in shapes) {
            val a = lay(w, null)
            val b = lay(w, VideoPlace.At(1f, aspect = shape))
            val pic = b.picture
            assertEquals("${w.name} $shape: its own shape", shape, pic.w / pic.h, 0.01f)
            assertTrue("${w.name} $shape: whole inside the pane", b.pane.contains(pic, 0.5f))
            assertEquals("${w.name} $shape: its middle on the cover's", a.cover.cy, pic.cy, 0.5f)
            assertTrue("${w.name} $shape: never larger than the cover asks for", b.cover.h <= a.cover.h + 0.5f)
            // (what is under and beside it stays where it is)
            assertEquals("${w.name}: the plateau", a.plateau, b.plateau)
            assertEquals("${w.name}: the lyric line", a.preview, b.preview)
            assertEquals("${w.name}: the strip", a.strip, b.strip)
            assertEquals("${w.name}: ⋮", a.more, b.more)
            assertEquals("${w.name}: the stage", a.stage, b.stage)
            // (on two columns it ends at its own column, before the melt)
            b.stage?.let { assertTrue("${w.name} $shape: in its column, ${pic.r} of ${it.r - b.stageMelt}", pic.r <= it.r - b.stageMelt + 0.5f) }
        }
    }

    /** The plan's sizes for a 16:9 picture, and that it fills the cover's column. */
    @Test fun thePlansSizes() {
        fun size(name: String, w: Float, h: Float) {
            val p = lay(wins.first { it.name == name }, VideoPlace.At(1f)).picture
            assertEquals("$name wide", w, p.w, 1.5f)
            assertEquals("$name tall", h, p.h, 1.5f)
        }
        size("폴드 울트라 cover", 391f, 220f)
        size("폴드 울트라 inner", 750f, 422f)
        size("폴드 울트라 inner on its side", 436f, 245f)
        size("tablet", 876f, 493f)
        size("tablet on its side", 560f, 315f)
    }

    /** From the cover to the picture and back nothing jumps, and the middle stays where it is. */
    @Test fun theCoverShrinksInPlace() {
        for (w in wins) for (l in listOf(0f, 0.5f, 1f)) {
            var last = lay(w, VideoPlace.At(0f), lyrics = l)
            for (i in 1..100) {
                val now = lay(w, VideoPlace.At(i / 100f), lyrics = l)
                assertTrue("${w.name} l=$l at $i: the picture jumps", near(last.picture, now.picture, w.win.w * 0.03f))
                assertEquals("${w.name} l=$l at $i: its middle", last.picture.cy, now.picture.cy, 0.5f)
                last = now
            }
        }
    }

    @Test fun theSmallCoverOfTheLyricsPageIsASquareAgain() {
        for (w in wins) {
            val a = lay(w, null, lyrics = 1f)
            if (a.stage != null) continue
            assertEquals(w.name, a.picture, lay(w, VideoPlace.At(1f), lyrics = 1f).picture)
        }
    }

    @Test fun openingAndExpandingRunThrough() {
        for (w in wins) {
            val at = VideoPlace.At(1f)
            assertEquals("${w.name}: out of the bar's own picture", lay(w, null, open = 0.001f).cover.w, lay(w, at, open = 0.001f).picture.w, 2f)
            for (l in listOf(0f, 1f)) {
                var last = lay(w, at, lyrics = l, expand = 0f)
                for (i in 1..200) {
                    val now = lay(w, at, lyrics = l, expand = i / 200f)
                    // (with the lyrics open the big cover takes over from the small one as the movement starts, as without a video)
                    if (i > 1 && i < 200) assertTrue("${w.name} l=$l expand $i", near(last.picture, now.picture, w.win.w * 0.05f))
                    last = now
                }
            }
        }
    }

    @Test fun theWholeWindow() {
        for (w in wins.filter { it.win.landscape && it.expand == 1f }) for (shape in shapes) {
            val at = VideoPlace.At(1f, 1f, shape)
            val l = lay(w, at)
            val pic = l.picture
            val win = w.win.box
            assertTrue("${w.name} $shape: whole", win.contains(pic, 0.5f))
            assertEquals("${w.name} $shape: centred", win.cx, pic.cx, 0.5f)
            assertEquals("${w.name} $shape: centred", win.cy, pic.cy, 0.5f)
            assertTrue("${w.name} $shape: as large as it can be", kotlin.math.abs(pic.w - win.w) < 0.5f || kotlin.math.abs(pic.h - win.h) < 0.5f)
            assertEquals("${w.name}: the small plateau", 1f, l.plateauCompact, 0f)
            assertEquals("${w.name}: in the middle", win.cx, l.plateau.cx, 0.5f)
            assertTrue("${w.name}: over the gesture bar", l.plateau.b <= win.b - w.win.insets.bottom)
            assertTrue("${w.name}: the lyric line over it", l.preview.b <= l.plateau.t)
            assertEquals("${w.name}: no strip", 0f, l.stripAlpha, 0f)
            assertEquals("${w.name}: the mirror runs to every edge", win, l.stage)
            // (the controls gone: only the picture and the lyric line, lower)
            val f = lay(w, at, controls = 0f)
            assertEquals(0f, f.plateauAlpha, 0f)
            assertEquals(0f, f.moreAlpha, 0f)
            assertEquals("${w.name}: the picture stays", pic, f.picture)
            assertTrue("${w.name}: the line comes down", f.preview.b > l.preview.b && f.preview.b <= win.b - w.win.insets.bottom)
            // (the lyrics or the queue opened: back in its column)
            for (o in listOf(lay(w, at, lyrics = 1f), lay(w, at, sheet = 1f)))
                assertTrue("${w.name}: beside the lyrics again", o.picture.r <= o.stage!!.r - o.stageMelt + 0.5f && o.plateauAlpha == 1f)
            assertEquals("${w.name}", lay(w, VideoPlace.At(1f, 0f, shape), lyrics = 1f), lay(w, at, lyrics = 1f))
        }
    }

    /** The lyric line goes down through the title's place and back up: never the one over the other, and no jump on the way. */
    @Test fun theLineAndTheControlsTakeTurns() {
        for (w in wins.filter { it.win.landscape && it.expand == 1f }) {
            val top = lay(w, VideoPlace.At(1f, 1f)); val low = lay(w, VideoPlace.At(1f, 1f), controls = 0f)
            var last = low
            for (i in 1..100) {
                val now = lay(w, VideoPlace.At(1f, 1f), controls = i / 100f)
                if (now.preview.b > now.plateau.t) assertTrue("${w.name} at $i: over the title at ${now.plateauAlpha}", now.plateauAlpha < 0.12f)
                assertTrue("${w.name} at $i: one way", now.preview.b <= last.preview.b && now.plateauAlpha >= last.plateauAlpha && now.moreAlpha >= last.moreAlpha)
                assertTrue("${w.name} at $i: no jump", last.preview.b - now.preview.b < (low.preview.b - top.preview.b) * 0.03f && now.plateauAlpha - last.plateauAlpha < 0.04f)
                last = now
            }
            assertEquals("${w.name}: all there", top, last)
        }
    }

    @Test fun beingLargeRunsThrough() {
        for (w in wins.filter { it.win.landscape && it.expand == 1f }) for (c in listOf(0f, 1f)) {
            var last = lay(w, VideoPlace.At(1f, 0f), controls = c)
            for (i in 1..100) {
                val now = lay(w, VideoPlace.At(1f, i / 100f), controls = c)
                assertTrue("${w.name} at $i", near(last.picture, now.picture, w.win.w * 0.03f) && near(last.plateau, now.plateau, w.win.w * 0.03f) && near(last.preview, now.preview, w.win.w * 0.03f))
                last = now
            }
        }
    }

    private fun near(a: Box, b: Box, by: Float) = listOf(a.l - b.l, a.t - b.t, a.r - b.r, a.b - b.b).all { kotlin.math.abs(it) <= by }
}
