package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * User 12-28 "좌우 충분하면 16:9 다 보여주게 되어있던거 같은데", "ㅇㅇ" to the unfolded screen: a cover that is the middle of a wider picture
 * (a video's still, the user's wide photo) stands whole on a foldable's inner screen held upright, the player over all of it, in the
 * place the song's video has. Everywhere else, and for a square cover, nothing is another.
 */
class WholeCoverTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    private val cover = VideoPlace.At(0f, whole = 1f, wideAs = 16f / 9f)
    private val unfolded = mapOf(
        "폴드 울트라, the user's" to WindowSpec(750f, 872f, bars, density = 2.375f),
        "폴드 울트라 inner" to WindowSpec(707f, 823f, bars),
        "폴드 울트라 inner 2.2" to WindowSpec(843f, 982f, bars, density = 2.2f),
        "와이드 폴드 inner" to WindowSpec(704f, 933f, bars),
    )
    private val others = mapOf(
        "phone" to WindowSpec(411f, 891f, bars), "phone side" to WindowSpec(891f, 411f, bars),
        "폴드 울트라 cover" to WindowSpec(391f, 960f, bars), "폴드 울트라 cover side" to WindowSpec(960f, 391f, bars),
        "폴드 울트라 inner side" to WindowSpec(872f, 750f, bars), "와이드 폴드 cover" to WindowSpec(475f, 751f, bars),
        "와이드 폴드 cover side" to WindowSpec(751f, 475f, bars), "와이드 폴드 inner side" to WindowSpec(933f, 704f, bars),
        "Tab S10+" to WindowSpec(876f, 1400f, bars), "Tab S10+ side" to WindowSpec(1244f, 779f, bars, density = 2.25f),
        // (half of the tablet, another app beside it: the display is a tablet's)
        "Tab S10+, shared" to WindowSpec(696f, 876f, bars, displayLong = 1400f, displayShort = 876f, multiWindow = true),
        "폴드 울트라 inner, shared" to WindowSpec(373f, 872f, bars, displayLong = 872f, displayShort = 750f, multiWindow = true),
    )

    private fun lay(win: WindowSpec, at: VideoPlace.At?, expand: Float = 1f, lyrics: Float = 0f, sheet: Float = 0f) =
        Layout.compute(win, Progress(open = 1f, expand = expand, lyrics = lyrics, sheet = sheet), video = at)

    private fun near(what: String, a: Box, b: Box) =
        assertTrue("$what: $a, not $b", listOf(a.l - b.l, a.t - b.t, a.r - b.r, a.b - b.b).all { abs(it) < 0.05f })

    @Test fun onTheUnfoldedScreenTheWholePictureShows() {
        for ((name, win) in unfolded) {
            val was = lay(win, null); val l = lay(win, cover)
            assertTrue(name, Layout.wholeCovers(win))
            assertTrue("$name: its sides were cut: ${VideoPlace.picture(was.cover, 16f / 9f)}", was.cover.w * 16f / 9f > win.w + 40f)
            assertEquals("$name: as wide as the window", win.w, l.picture.w, 0.05f)
            assertEquals("$name: from its left edge", 0f, l.picture.l, 0.05f)
            assertEquals("$name: its own shape", 16f / 9f, l.picture.w / l.picture.h, 1e-3f)
            assertEquals("$name: its middle where the cover's was", was.cover.cy, l.picture.cy, 0.05f)
            assertTrue("$name: over the title", l.picture.b < l.plateau.t)
            // (the controls, the line and ⋮ stay)
            near("$name plateau", l.plateau, was.plateau); near("$name preview", l.preview, was.preview)
            near("$name strip", l.strip, was.strip); near("$name more", l.more, was.more)
            assertEquals("$name: the blur behind the lyrics stays the cover's", was.pourAt, l.pourAt)
        }
        // (the numbers told to the user)
        val mine = unfolded.getValue("폴드 울트라, the user's")
        assertEquals(537f, lay(mine, null).cover.h, 1f)
        assertEquals(422f, lay(mine, cover).picture.h, 1f)
    }

    /** The 영상 button there: the picture is in the video's place already, so on and off nothing moves. */
    @Test fun theVideoComesWhereTheCoverIs() {
        for ((name, win) in unfolded) {
            val at = lay(win, cover).picture
            for (i in 0..10) near("$name at $i", lay(win, cover.copy(on = i / 10f)).picture, at)
            near("$name: the video's own place", lay(win, VideoPlace.At(1f)).picture, at)
        }
    }

    @Test fun nowhereElseIsAnythingAnother() {
        for ((name, win) in others) {
            assertFalse(name, Layout.wholeCovers(win))
            for (e in listOf(0f, 0.5f, 1f)) for (y in listOf(0f, 0.5f, 1f)) for (s in listOf(0f, 0.5f, 1f)) {
                assertEquals("$name $e $y $s", lay(win, null, e, y, s), lay(win, cover, e, y, s))
                assertEquals("$name $e $y $s, its video", lay(win, VideoPlace.At(1f), e, y, s), lay(win, cover.copy(on = 1f), e, y, s))
                assertEquals("$name $e $y $s, its video half way", lay(win, VideoPlace.At(0.5f), e, y, s), lay(win, cover.copy(on = 0.5f), e, y, s))
            }
        }
        for ((name, win) in unfolded) {
            assertEquals("$name: a square cover", lay(win, null), Layout.compute(win, Progress(open = 1f, expand = 1f)))
            if (!WindowKind.of(win).split) continue
            assertEquals("$name: beside the pages", lay(win, null, expand = 0f), lay(win, cover, expand = 0f))
            assertEquals("$name: beside the lyrics", lay(win, null, lyrics = 1f).cover, lay(win, cover, lyrics = 1f).cover)
            assertEquals("$name: beside the lyrics", 1f, lay(win, cover, lyrics = 1f).shape, 1e-4f)
            assertEquals("$name: beside the queue", lay(win, null, sheet = 1f).cover, lay(win, cover, sheet = 1f).cover)
        }
    }

    /** Between the split and the whole window, and as the lyrics or the queue come: in small steps, one way, never past the pane's edges by more than at the ends. */
    @Test fun itGoesInSmallSteps() {
        for ((name, win) in unfolded) {
            val ways = listOf<Pair<String, (Float) -> PlayerLayout>>("the window" to { lay(win, cover, expand = it) }, "the lyrics" to { lay(win, cover, lyrics = it) }, "the queue" to { lay(win, cover, sheet = it) },
                "a clip taking the place" to { lay(win, cover.copy(whole = it)) })
            for ((way, at) in ways) {
                val seen = (0..100).map { at(it / 100f) }
                val whole = maxOf(abs(seen.first().picture.w - seen.last().picture.w), 60f)
                for ((a, b) in seen.zipWithNext()) {
                    for (d in listOf(a.picture.l - b.picture.l, a.picture.t - b.picture.t, a.picture.w - b.picture.w, a.picture.h - b.picture.h, a.cover.cx - b.cover.cx))
                        assertTrue("$name, $way: ${a.picture} then ${b.picture}", abs(d) < whole * 0.06f + 2f)
                    assertTrue("$name, $way: inside the pane: ${b.picture} in ${b.pane}", b.lyricsAlpha > 0f || b.picture.l >= b.pane.l - 1f && b.picture.r <= b.pane.r + 1f)
                }
            }
        }
    }

    /** Another shape: the user's 4:3 photo is as large as it can be whole, never larger than its cover was high. */
    @Test fun aPhotoOfAnotherShape() {
        for ((name, win) in unfolded) {
            val l = lay(win, cover.copy(wideAs = 4f / 3f)); val was = lay(win, null)
            assertEquals(name, 4f / 3f, l.picture.w / l.picture.h, 1e-3f)
            assertEquals(name, minOf(was.cover.h, win.w * 3f / 4f), l.picture.h, 0.05f)
            assertTrue(name, l.picture.l >= -0.05f && l.picture.r <= win.w + 0.05f)
        }
    }
}
