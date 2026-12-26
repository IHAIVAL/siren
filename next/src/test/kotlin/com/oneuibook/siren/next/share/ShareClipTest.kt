package com.oneuibook.siren.next.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipBands
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.art.StillClip
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.share.ShareCard.Look
import com.oneuibook.siren.next.share.ShareCard.Size
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** docs/SHARE_CLIP_PLAN.md 9: which clip a shared song has, how long its film is, and the picture that lies over it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShareClipTest {
    private val id = TrackId("spotify:1")
    private fun clip(n: String, onCover: Boolean = false) = Clip(File("/x/$n.mp4"), 720, if (onCover) 720 else 1280, onCover = onCover)
    private val asked = ArrayList<String>()

    private fun pick(mine: Clip? = null, photo: Boolean = false, appleFirst: Boolean = false, canvas: Clip? = clip("canvas"), apple: Clip? = clip("apple", true),
                     mode: CanvasStore.Mode = CanvasStore.Mode.WIFI, motion: Boolean = true): String? {
        asked.clear()
        return ShareClip.pick(id, mine, photo, appleFirst, { asked += "canvas"; canvas }, { asked += "apple"; apple },
            { c, a, m -> CanvasLook.lists(c, a, m, motion, mode, off = false) })?.file?.nameWithoutExtension
    }

    @After fun on() { CanvasLook.offForNow = false }

    @Test fun theClipIsTheOneThePlayerShows() {
        assertEquals("mine", pick(mine = clip("mine")))
        assertEquals("nothing is looked for", emptyList<String>(), asked)
        assertEquals("canvas", pick()); assertEquals(listOf("canvas"), asked)
        assertEquals("apple", pick(canvas = null)); assertEquals(listOf("canvas", "apple"), asked)
        assertEquals("apple", pick(appleFirst = true)); assertEquals(listOf("apple"), asked)
        assertEquals("canvas", pick(appleFirst = true, apple = null))
        assertNull(pick(canvas = null, apple = null))
        // what the settings have off is not there; the user's own always is
        assertEquals("apple", pick(mode = CanvasStore.Mode.OFF))
        assertEquals("canvas", pick(motion = false))
        assertNull(pick(mode = CanvasStore.Mode.OFF, motion = false))
        assertEquals("mine", pick(mine = clip("mine"), mode = CanvasStore.Mode.OFF, motion = false))
        // a photo in the cover's place is no clip, and none plays over it
        assertNull(pick(photo = true))
        assertNull(pick(mine = StillClip(File("/x/photo.jpg"), 900, 1200), photo = true))
        assertEquals(emptyList<String>(), asked)
        // the player's "Canvas 잠시 끄기" is the player's
        CanvasLook.offForNow = true
        assertEquals("canvas", ShareClip.pick(id, null, false, false, { clip("canvas") }, { null })?.file?.nameWithoutExtension)
    }

    private fun times(s: Double, fps: Int) = (s * fps).toInt().let { n -> ClipTimes(0, (n - 1) * 1_000_000L / fps, n) }

    @Test fun aClipIsPlayedWholeUntilThereAreEightSeconds() {
        for ((s, want) in listOf(3.0 to 9.0, 4.0 to 8.0, 6.0 to 12.0, 8.0 to 8.0, 7.95 to 7.95, 15.0 to 15.0, 30.0 to 20.0)) {
            val t = times(s, 30)
            assertEquals("$s s", want, t.endUs / 1e6, 0.02)
            if (s <= 20) assertEquals("$s s: whole rounds", 0.0, (t.endUs.toDouble() / t.roundUs) % 1.0, 1e-9)
        }
        for ((fps, want) in listOf(24 to (24 to 1), 25 to (25 to 1), 30 to (30 to 1), 50 to (25 to 2), 60 to (30 to 2), 120 to (30 to 4)))
            assertEquals("$fps", want, times(6.0, fps).let { it.fps to it.step })
        // one picture only, and times that do not start at 0
        assertTrue(ClipTimes(0, 0, 1).let { it.rounds in 1..60 && it.endUs > 0 })
        assertEquals(6.0, ClipTimes(66_666, 66_666 + 179 * 1_000_000L / 30, 180).roundUs / 1e6, 0.001)
    }

    /** With a part of the song heard, the clip goes round for as long as that lasts, its last round cut there. */
    @Test fun aClipWithSoundLastsAsLongAsTheSound() {
        for (s in listOf(3.0, 8.0, 15.0, 40.0)) for (want in listOf(5_500_000L, 30_000_000L)) {
            val n = (s * 30).toInt()
            val t = ClipTimes(0, (n - 1) * 1_000_000L / 30, n, want)
            assertEquals("$s s", want, t.endUs)
            assertTrue("$s s: ${t.rounds}", t.rounds * t.roundUs >= want && (t.rounds - 1) * t.roundUs < want)
        }
    }

    private val alone = ShareCard.Words("Paper Moon", "Made Up Band")
    private fun art(top: Int = 0xFF204080.toInt(), foot: Int = 0xFF803020.toInt()) = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).let {
        val c = Canvas(it); c.drawColor(top); c.drawRect(0f, 320f, 640f, 640f, Paint().apply { color = foot })
        Art(it, CoverPalette.pick(CoverPalette.corners(it)))
    }
    private fun px(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    /** A square clip: its place is open, and every point outside it is the still picture's. */
    @Test fun aSquareClipPlaysInTheCoversPlace() {
        for (a in listOf(art(), null)) for (l in ShareCard.looks(a != null)) for (z in Size.entries) {
            val p = ShareCard.plan(l, z, alone)
            val still = px(ShareCard.draw(p, a))
            val o = ShareCard.over(p, a)
            val got = px(o.picture)
            assertEquals("$l $z: square", o.at.width(), o.at.height(), 0.01f)
            assertTrue("$l $z ${o.at}", o.at.left >= 0 && o.at.top >= 0 && o.at.right <= ShareCard.W && o.at.bottom <= p.h && o.at.width() >= 300)
            val near = RectF(o.at).apply { inset(-1.5f, -1.5f) }
            var off = 0
            for (y in 0 until p.h) for (x in 0 until ShareCard.W) if (!near.contains(x + 0.5f, y + 0.5f) && got[y * ShareCard.W + x] != still[y * ShareCard.W + x]) off++
            assertEquals("$l $z: points outside that are not the still's", 0, off)
            // (the cover screen's dark starts over the cover's foot)
            for ((x, y) in listOf(0.5f to 0.5f, 0.1f to 0.5f, 0.5f to 0.1f, 0.5f to 0.85f))
                assertEquals("$l $z $x,$y", 0, Color.alpha(o.picture.getPixel((o.at.left + o.at.width() * x).toInt(), (o.at.top + o.at.height() * y).toInt())))
        }
    }

    /** A tall clip fills the picture's width: a 9:16 one a whole story, and a card's middle; a 3:4 one ends in the ground. */
    @Test fun aTallClipFillsThePicture() {
        assertEquals(listOf(Look.COVER, Look.GLASS), ShareCard.TALL)
        for (a in listOf(art(), null)) for (l in ShareCard.TALL) for (z in Size.entries) for ((w, h) in listOf(720 to 1280, 720 to 960)) {
            val p = ShareCard.tall(l, z, alone, w, h)
            val what = "$l $z $w x $h"
            assertEquals(what, if (z == Size.STORY) 1920 else 1350, p.h)
            val o = ShareCard.over(p, a)
            val ch = 1080f * h / w
            assertEquals(what, RectF(0f, if (z == Size.STORY) 0f else (1350 - ch) / 2, 1080f, if (z == Size.STORY) ch else (1350 + ch) / 2), o.at)
            fun clear(y: Int) = 255 - Color.alpha(o.picture.getPixel(540, y))
            assertEquals(what, 255, clear(0)); assertEquals(what, 255, clear(600))
            if (z == Size.STORY && h == 960) {
                assertEquals("$what: the ground under it", 0, clear(1445))
                assertTrue("$what: it melts", (1..9).map { clear(1240 + it * 20) }.zipWithNext().all { (x, y) -> y <= x })
            } else assertTrue("$what: to the foot", clear(p.h - 2) > 0)
            // the names: on a story clear of its buttons, on a card off its edge
            val ink = (0 until p.h).filter { y -> (0 until 1080 step 3).any { x -> o.picture.getPixel(x, y).let { q -> Color.alpha(q) > 250 && Color.red(q) > 235 && Color.green(q) > 235 && Color.blue(q) > 235 } } }
            assertTrue("$what: ${ink.first()}..${ink.last()}", ink.isNotEmpty() && ink.last() <= p.h - (if (z == Size.STORY) 260 else 40) && ink.first() > p.h / 2)
        }
    }

    /** A clip with black bands baked in stands by its picture alone, the bands outside its place. */
    @Test fun bandsAreLeftOut() {
        val c = Clip(File("/x/b.mp4"), 720, 1280, ClipBands.Cut(100, 60))
        val o = ShareCard.over(ShareCard.tall(Look.COVER, Size.STORY, alone, c.w, c.picH), art())
        assertEquals(1080f * 1120 / 720, o.at.height(), 0.01f)
        val all = ShareClip.whole(c, o.at)
        assertEquals(-150f, all.top, 0.01f)
        assertEquals(o.at.bottom + 90f, all.bottom, 0.01f)
        assertEquals("the ground covers the band under it", 255, Color.alpha(o.picture.getPixel(540, (o.at.bottom + 20).toInt())))
        assertEquals(o.at, ShareClip.whole(Clip(File("/x/a.mp4"), 720, 1120), o.at))
    }
}
