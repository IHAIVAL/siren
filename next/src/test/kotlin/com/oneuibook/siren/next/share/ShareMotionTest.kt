package com.oneuibook.siren.next.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.browse.ShareSung
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Span
import com.oneuibook.siren.next.share.ShareCard.Look
import com.oneuibook.siren.next.share.ShareCard.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** A picture that moves (docs/SHARE_MOTION_PLAN.md §7): when its lines are sung, and every frame of it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShareMotionTest {
    /** Sung in two pieces: its first word quickly, the rest after a rest. */
    private fun line(from: Long, ms: Long) = ShareLine("word and more of it", "그 한 줄",
        ShareSung(from, listOf(Span(4, from, from + ms / 10), Span(19, from + ms / 2, from + ms))))
    private val three = listOf(line(8_000, 3_000), line(40_000, 2_000), line(60_000, 2_500))

    private fun art() = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).let {
        val c = Canvas(it); c.drawColor(0xFF204080.toInt()); c.drawRect(0f, 320f, 640f, 640f, Paint().apply { color = 0xFF803020.toInt() })
        Art(it, CoverPalette.pick(CoverPalette.corners(it)))
    }
    private fun motion(l: Look, z: Size, lines: List<ShareLine>, art: Art? = art()): ShareMotion {
        val words = ShareCard.Words("Paper Moon", "Made Up Band", lines)
        val p = ShareCard.plan(l, z, words)
        return ShareMotion(p, art, ShareCard.draw(p, art), words)
    }
    private fun px(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    private fun drawn(m: ShareMotion, i: Int) = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888).also { m.Brush().draw(Canvas(it), m.frame(i)) }
    /** The largest difference of a colour between two pictures. */
    private fun apart(a: IntArray, b: IntArray) = a.indices.maxOf { i -> maxOf(abs(Color.red(a[i]) - Color.red(b[i])), abs(Color.green(a[i]) - Color.green(b[i])), abs(Color.blue(a[i]) - Color.blue(b[i]))) }

    @Test fun aLineTakesItsTimeInTheSongWithinBounds() {
        assertEquals(listOf(3f, 2f, 2.5f), ShareTimes(three).secs.toList())
        assertEquals(listOf(1.2f, 4.5f), ShareTimes(listOf(line(0, 300), line(900, 20_000))).secs.toList())
        // five long ones: as long as all may take together, each its share of it
        val five = ShareTimes(List(5) { line(it * 9_000L, if (it == 0) 2_250 else 9_000) })
        assertEquals(12f, five.secs.sum(), 0.01f)
        assertEquals(five.secs[1] / 2f, five.secs[0], 0.01f)
        assertTrue("${five.length}", five.length < 16.5f)
        // the most lines there can be: no quicker each than five are
        val most = ShareTimes(List(ShareJob.MOST) { line(it * 9_000L, 9_000) })
        assertEquals(12f / 5, most.secs[0], 0.01f)
        assertTrue("${most.length}", most.length < 25f)
        // without times: by its letters
        assertEquals(listOf(1.6f, 2.8f, 3.6f), ShareTimes(listOf(ShareLine("a b"), ShareLine("ab ".repeat(10)), ShareLine("abc ".repeat(20)))).secs.toList())
    }

    @Test fun lettersFillAsTheyAreSungAndNeverGoBack() {
        val s = ShareTimes(three)
        // (the first word of four letters, of 15, in a tenth of the time; nothing in the rest after it)
        assertEquals(4 / 15f, s.sung(0, s.from[0] + 0.31f), 0.01f)
        assertEquals(4 / 15f, s.sung(0, s.from[0] + 1.45f), 0.01f)
        assertEquals(1f, s.sung(0, s.from[0] + 3f), 0f)
        val back = ShareTimes(listOf(ShareLine("one two", sung = ShareSung(100, listOf(Span(3, 900, 400), Span(2, 300, 200), Span(7, 1_000, 3_000))))))
        for (t in listOf(s, back)) for (i in t.from.indices) {
            var last = 0f
            for (n in 0..600) { val now = t.sung(i, n / 30f); assertTrue("$i at $n: $now after $last", now >= last && now in 0f..1f); last = now }
            assertEquals(1f, last, 0f)
        }
        // one line sung at a time, and all of them whole at both ends
        assertEquals(listOf(1f, 1f), listOf(0f, s.length).map(s::low))
        assertEquals(listOf(0f, 1f, 0f), List(3) { s.on(it, s.from[1] + 1f) })
    }

    /** The film's first and last frames are the picture sent standing still, whatever it is of. */
    @Test fun bothEndsAreTheStillPicture() {
        for (l in Look.entries) for (z in Size.entries) {
            val m = motion(l, z, three)
            assertTrue("$l $z", m.frame(0).still && m.frame(m.frames - 1).still)
            val still = px(ShareCard.draw(m.plan, art()))
            assertTrue("$l $z", px(drawn(m, 0)).contentEquals(still) && px(drawn(m, m.frames - 1)).contentEquals(still))
        }
    }

    /** Leaving the still picture and coming back to it is no jump: put together from its parts, it is the same. */
    @Test fun thePartsMakeTheSamePicture() {
        for (l in Look.entries) for (z in Size.entries) {
            val m = motion(l, z, three)
            val b = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
            // (a hair of light away from the still picture, so that it is put together)
            m.Brush().draw(Canvas(b), ShareMotion.Frame(255, IntArray(3) { 255 }, IntArray(3), IntArray(3), 0.0001f))
            val now = px(b); val still = px(m.still)
            val d = apart(now, still)
            // (the card's lights are drawn small and made larger: the grain of their shading is another one)
            assertTrue("$l $z: $d", d <= if (l == Look.GLASS) 12 else 4)
            assertEquals("$l $z", 0.0, now.indices.sumOf { i -> (Color.green(now[i]) - Color.green(still[i])).toDouble() } / now.size, 1.0)
        }
    }

    /** (user 12-26, "공유할때 좌우로 안떠") a duet's film stands as its picture does: both ends the still one, its parts together the same, the other singer's letters filled where they are. */
    @Test fun aDuetsFilmStandsAsItsPicture() {
        val duet = listOf(line(0, 3_000), line(4_000, 3_000).copy(right = true, behind = "more of it"))
        for (l in Look.entries) for (z in Size.entries) {
            val m = motion(l, z, duet)
            val still = px(ShareCard.draw(m.plan, art()))
            assertTrue("$l $z", px(drawn(m, 0)).contentEquals(still) && px(drawn(m, m.frames - 1)).contentEquals(still))
            val b = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
            m.Brush().draw(Canvas(b), ShareMotion.Frame(255, IntArray(2) { 255 }, IntArray(2), IntArray(2), 0.0001f))
            // (where the lines stand: the glass card's lower edge has a grain of its own, whatever is written on it)
            val spots = ShareCard.parts(m.plan, null).spots
            val at = spots.first().y.toInt() * ShareCard.W until spots.last().let { it.behindY + it.behind!!.height }.toInt() * ShareCard.W
            val d = apart(px(b).sliceArray(at), still.sliceArray(at))
            assertTrue("$l $z: $d", d <= if (l == Look.GLASS) 12 else 4)
        }
        // while the second line is sung: its first letters lit before its last, on the right half
        val m = motion(Look.PAGE, Size.CARD, duet, null)
        val s = ShareCard.parts(m.plan, null).spots[1]
        val from = s.x + s.main.getLineLeft(0); val to = s.x + s.main.getLineRight(0)
        val times = ShareTimes(duet)
        val p = px(drawn(m, ((times.from[1] + times.secs[1] * 0.45f) * ShareMotion.FPS).toInt()))
        fun light(x0: Float, x1: Float) = (s.y.toInt() until (s.y + s.main.height).toInt()).maxOf { y -> (x0.toInt() until x1.toInt()).maxOf { x -> Color.red(p[y * ShareCard.W + x]) } }
        assertTrue("$from", from > ShareCard.W * 0.25f)
        val a = light(from, from + 60); val z = light(to - 60, to)
        assertTrue("$a, $z", a > z + 40)
    }

    /** Frame by frame: a line's letters light up from left to right, with no flash and no step back. */
    @Test fun aLineLightsUpFromLeftToRight() {
        val m = motion(Look.PAGE, Size.CARD, listOf(line(0, 3_000)), null)
        val white = px(m.still)
        val at = white.indices.filter { Color.red(white[it]) > 240 && it / ShareCard.W in 300..370 }
        assertTrue(at.size > 500)
        val left = at.filter { it % ShareCard.W < 200 }
        val right = at.groupBy { it % ShareCard.W }.toSortedMap().entries.toList().takeLast(20).flatMap { it.value }
        fun light(p: IntArray, of: List<Int>) = of.sumOf { Color.red(p[it]) } / of.size
        val b = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
        val brush = m.Brush()
        val first = ((ShareTimes.HEAD + ShareTimes.DOWN) * ShareMotion.FPS).toInt() + 1
        var l0 = 0; var r0 = 0; var leads = 0
        for (i in first until m.frames) {
            brush.draw(Canvas(b), m.frame(i))
            val p = px(b)
            val l = light(p, left); val r = light(p, right)
            assertTrue("frame $i: $l after $l0, $r after $r0", l >= l0 - 1 && r >= r0 - 1)
            if (l > r + 60) leads++
            l0 = l; r0 = r
        }
        assertTrue("the first letters are lit well before the last: $leads frames", leads > 45)
        assertEquals(light(white, right), r0)
        // the last letters are whole once the line is sung, not only when the picture stands still again
        brush.draw(Canvas(b), m.frame(m.frames - ((ShareTimes.TAIL + ShareTimes.UP + 0.1f) * ShareMotion.FPS).toInt()))
        assertTrue(light(px(b), right) >= light(white, right) - 3)
    }

    /** Lines of any kind: cut off, right to left, without a letter that can be measured. */
    @Test fun anyLineCanBeSung() {
        for (t in listOf("word ".repeat(120).trim(), "가".repeat(60), "كلمات الأغنية هنا", "👩‍👩‍👧 🎵 la la", "…", "ไม่มีวันที่ฉันจะลืม")) for (z in Size.entries) {
            val m = motion(Look.COVER, z, listOf(ShareLine(t), ShareLine("after it", "다음")))
            for (i in 0 until m.frames step 15) drawn(m, i)
        }
    }
}
