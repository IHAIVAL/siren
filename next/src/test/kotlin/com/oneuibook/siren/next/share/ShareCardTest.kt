package com.oneuibook.siren.next.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.text.StaticLayout
import android.text.TextPaint
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.look.BlurBitmapCache
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.share.ShareCard.Look
import com.oneuibook.siren.next.share.ShareCard.Size
import com.oneuibook.siren.next.state.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** The pictures to share: whole, their letters in sight, drawn off the main thread and without a trace in what the player keeps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShareCardTest {
    private val short = ShareCard.Words("Paper Moon", "Made Up Band", listOf(ShareLine("one line of it", "그 한 줄")))
    private val long = ShareCard.Words("A title that goes on for longer than a header has room for, and on", "Made Up Band",
        List(5) { ShareLine("word ".repeat(22).trim(), "긴 번역 한 줄이 이어지고 ".repeat(6).trim()) })
    private val alone = ShareCard.Words("Paper Moon", "Made Up Band")

    private fun cover(a: Int, b: Int) = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it); c.drawColor(a); c.drawRect(0f, 320f, 640f, 640f, Paint().apply { color = b }) }
    private fun art(a: Int = 0xFF204080.toInt(), b: Int = 0xFF803020.toInt()) = cover(a, b).let { Art(it, CoverPalette.pick(CoverPalette.corners(it))) }
    private val black = Art(cover(Color.BLACK, Color.BLACK), Palette(base = Color.BLACK, glow = listOf(Color.BLACK, Color.BLACK)))

    /** The rows of [b] that have a letter's white on them. */
    private fun lettered(b: Bitmap): IntRange {
        val px = IntArray(b.width)
        val at = (0 until b.height).filter { y -> b.getPixels(px, 0, b.width, 0, y, b.width, 1); px.count { p -> Color.red(p) > 225 && Color.green(p) > 225 && Color.blue(p) > 225 } >= 2 }
        return at.first()..at.last()
    }

    @Test fun aCardIsAsTallAsItsWordsAndAStoryAPhone() {
        for (l in Look.entries) {
            assertEquals(ShareCard.STORY_H, ShareCard.plan(l, Size.STORY, long).h)
            // (short ones: a card over CARD_MAX makes its letters smaller)
            val hs = listOf(1, 2, 5).map { n -> ShareCard.plan(l, Size.CARD, short.copy(lines = List(n) { short.lines[0] })).h }
            assertTrue("$l $hs", hs[0] < hs[1] && hs[1] < hs[2])
            assertTrue("$l: without the translation", ShareCard.plan(l, Size.CARD, short.copy(lines = List(5) { short.lines[0].copy(trans = null) })).h < hs[2])
            for (z in Size.entries) for (w in listOf(short, alone)) {
                val b = ShareCard.draw(ShareCard.plan(l, z, w), art())
                assertEquals("$l $z", ShareCard.W to ShareCard.plan(l, z, w).h, b.width to b.height)
                // (a picture with see-through parts gets a black or white ground of the other app's choice)
                assertFalse(b.hasAlpha())
                for (x in listOf(0, b.width - 1)) for (y in listOf(0, b.height - 1)) assertEquals("$l $z $x,$y", 255, Color.alpha(b.getPixel(x, y)))
            }
        }
    }

    /** What a story's own buttons cover, at its top and foot, has no letters under it, however much there is to say. */
    @Test fun aStorysLettersStandClearOfItsButtons() {
        for (l in Look.entries) for (w in listOf(short, long, alone)) {
            val at = lettered(ShareCard.draw(ShareCard.plan(l, Size.STORY, w), black))
            assertTrue("$l ${w.lines.size}: $at", at.first >= 240 && at.last <= ShareCard.STORY_H - 260)
        }
        for (l in Look.entries) for (w in listOf(short, long, alone)) {
            val p = ShareCard.plan(l, Size.CARD, w)
            val at = lettered(ShareCard.draw(p, black))
            assertTrue("$l card ${w.lines.size}: $at of ${p.h}", at.first >= 40 && at.last <= p.h - 40)
        }
    }

    private fun sung(n: Int, main: String, trans: String?) = ShareCard.Words("Paper Moon", "Made Up Band", List(n) { ShareLine(main, trans) })
    private fun StaticLayout.cut() = getEllipsisCount(lineCount - 1) > 0

    /** As many lines as can be chosen (user 12-25 "최대 줄 좀 늘려줘"), each with its translation: on every picture whole, and large enough to read. */
    @Test fun theMostLinesAreWholeOnEveryPicture() {
        assertEquals(8, ShareJob.MOST)
        for ((main, trans) in listOf("When the river learns to run uphill" to "강물이 거슬러 오르는 법을 배우면", "忘れないように 忘れないように" to "잊지 않도록, 잊지 않도록", "돌아보면 늘 같은 자리였는데" to null))
            for (l in Look.entries) for (z in Size.entries) {
                val p = ShareCard.plan(l, z, sung(ShareJob.MOST, main, trans))
                val spots = ShareCard.parts(p, black).spots
                assertEquals(ShareJob.MOST, spots.size)
                for (s in spots) {
                    assertFalse("$l $z $main", s.main.cut() || s.sub?.cut() == true)
                    assertEquals("$l $z", trans != null, s.sub != null)
                    assertTrue("$l $z: ${s.main.paint.textSize}", s.main.paint.textSize >= 42f)
                }
                assertTrue("$l $z: ${p.h}", p.h <= ShareCard.CARD_MAX)
                val at = lettered(ShareCard.draw(p, black))
                if (z == Size.STORY) assertTrue("$l: $at", at.first >= 240 && at.last <= ShareCard.STORY_H - 260)
            }
    }

    private fun StaticLayout.left() = (0 until lineCount).minOf { getLineLeft(it) }
    private fun StaticLayout.right() = (0 until lineCount).maxOf { getLineRight(it) }

    /** (user 12-26, "공유할때 좌우로 안떠") a duet: one singer's lines at the left edge, the other's at the right, what is under a line with it; the most lines whole on every picture. */
    @Test fun aDuetStandsOnItsTwoSides() {
        val eight = List(ShareJob.MOST) { ShareLine("When the river runs uphill", "강물이 거슬러 오르면", right = it % 2 == 1, behind = if (it < 2) "uphill" else null) }
        for (l in Look.entries) for (z in Size.entries) {
            val p = ShareCard.plan(l, z, ShareCard.Words("Paper Moon", "Made Up Band", eight))
            val spots = ShareCard.parts(p, black).spots
            assertEquals("$l $z", ShareJob.MOST, spots.size)
            val lefts = spots.filterIndexed { i, _ -> i % 2 == 0 }.flatMap { s -> listOfNotNull(s.main, s.sub, s.behind).map { s.x + it.left() } }
            val rights = spots.filterIndexed { i, _ -> i % 2 == 1 }.flatMap { s -> listOfNotNull(s.main, s.sub, s.behind).map { s.x + it.right() } }
            assertTrue("$l $z: $lefts", lefts.max() - lefts.min() < 2f)
            assertTrue("$l $z: $rights", rights.max() - rights.min() < 4f && rights.min() > ShareCard.W - lefts.min() - 4f)
            for (s in spots) assertFalse("$l $z", s.main.cut() || s.sub!!.cut() || s.behind?.cut() == true)
            assertTrue("$l $z: ${p.h}", p.h <= ShareCard.CARD_MAX)
            val at = lettered(ShareCard.draw(p, black))
            if (z == Size.STORY) assertTrue("$l: $at", at.first >= 240 && at.last <= ShareCard.STORY_H - 260)
            else assertEquals("$l", listOf("uphill", "uphill"), spots.mapNotNull { it.behind?.text?.toString() })
        }
        // letters read from the right stand on the singer's side too
        val arabic = ShareCard.Words("Paper Moon", "Made Up Band", listOf(ShareLine("نور في النافذة"), ShareLine("سأعود", right = true)))
        val (a, b) = ShareCard.parts(ShareCard.plan(Look.PAGE, Size.CARD, arabic), black).spots
        assertTrue("${b.x + b.main.right()}", b.x + b.main.right() > ShareCard.W - a.x - 4f)
    }

    /** A duet too full for a story gives up its background vocals first, then the translations, never a line. */
    @Test fun aFullDuetKeepsItsLines() {
        val full = ShareCard.Words("Paper Moon", "Made Up Band", List(ShareJob.MOST) {
            ShareLine("I left the porch light burning all night long so you could find", "네가 돌아오는 길을 찾을 수 있도록 밤새 현관 불을 켜 두고 기다렸어", right = it % 2 == 1, behind = "all night long") })
        for (l in Look.entries - Look.COVER) {
            val spots = ShareCard.parts(ShareCard.plan(l, Size.STORY, full), black).spots
            assertTrue("$l", spots.size == ShareJob.MOST && spots.none { it.main.cut() || it.behind != null })
            assertTrue("$l", spots[1].x + spots[1].main.right() > ShareCard.W - spots[0].x - 4f)
        }
    }

    /** Lines too long for a story lose their translations before their own letters; on a card they lose nothing. */
    @Test fun theLyricsStayBeforeTheirTranslations() {
        val w = sung(ShareJob.MOST, "I left the porch light burning all night long so you could find the way", "네가 돌아오는 길을 찾을 수 있도록 밤새 현관 불을 켜 두고 기다리고 있었어")
        for (l in Look.entries - Look.COVER) {
            val spots = ShareCard.parts(ShareCard.plan(l, Size.STORY, w), black).spots
            assertTrue("$l", spots.none { it.main.cut() } && spots.all { it.sub == null })
        }
        for (l in Look.entries) {
            val spots = ShareCard.parts(ShareCard.plan(l, Size.CARD, w), black).spots
            assertTrue("$l", spots.none { it.main.cut() || it.sub!!.cut() })
        }
    }

    /** Korean is broken at its spaces, not inside a word; a word wider than the picture breaks where it must. */
    @Test fun linesBreakAtSpaces() {
        val p = TextPaint().apply { textSize = 66f }
        val t = "돌아보면 늘 같은 자리였는데 손을 놓던 그 순간에도 나는 너를 미워할 수 없었어"
        val rows = ShareCard.rows(t, p, 700)!!
        assertEquals(t, rows.joinToString(" "))
        assertTrue(rows.size > 1 && rows.all { p.measureText(it) <= 700f })
        assertEquals(listOf("짧은 줄"), ShareCard.rows("짧은 줄", p, 700))
        val cut = ShareCard.rows("가".repeat(40), p, 700)!!
        assertEquals("가".repeat(40), cut.joinToString(""))
        assertTrue("$cut", cut.all { p.measureText(it) <= 700f })
    }

    /** 3.16.0 (user "이런거", the picture of 呼び声: 輝いて消えない / ものに手を伸ばして): Japanese after its particle, as wide as the cards' letters stand. */
    @Test fun japaneseBreaksAfterItsParticle() {
        val p = TextPaint().apply { textSize = 66f }
        for (w in listOf(808, 932)) assertEquals("$w", listOf("輝いて消えないものに", "手を伸ばして"), ShareCard.rows("輝いて消えないものに手を伸ばして", p, w))
        assertEquals(listOf("このイデアが描くでしょう", "(イデアが溢れて眠れない)"), ShareCard.rows("このイデアが描くでしょう (イデアが溢れて眠れない)", p, 932))
    }

    /** Without a cover the look that is made of one is not there; the others stand on a plain ground. */
    @Test fun withoutACover() {
        assertEquals(listOf(Look.COVER, Look.PAGE, Look.GLASS), ShareCard.looks(true))
        assertEquals(listOf(Look.PAGE, Look.GLASS), ShareCard.looks(false))
        for (l in ShareCard.looks(false)) for (z in Size.entries) for (w in listOf(short, alone)) {
            val b = ShareCard.draw(ShareCard.plan(l, z, w), null)
            assertTrue("$l $z", lettered(b).let { it.last > it.first })
        }
    }

    /** All three at a time on worker threads, as the picker makes them: the same pictures as one after another. */
    @Test fun drawnAtTheSameTimeTheyAreTheSame() {
        val a = art()
        val plans = Look.entries.flatMap { l -> Size.entries.map { z -> ShareCard.plan(l, z, short) } }
        val one = plans.map { ShareCard.draw(it, a) }
        val pool = Executors.newFixedThreadPool(6)
        val all = pool.invokeAll((plans + plans).map { p -> Callable { ShareCard.draw(p, a) } }).map { it.get() }
        pool.shutdown()
        for ((i, b) in all.withIndex()) assertTrue("${plans[i % plans.size].look} ${plans[i % plans.size].size}", b.sameAs(one[i % plans.size]))
    }

    /** The backgrounds and poured pages the player keeps for its next songs are not pushed out by pictures to share. */
    @Test fun whatThePlayerKeepsIsLeftAlone() {
        val states = BlurBitmapCache.states.snapshot().keys
        val poured = Stage.pouredMade.get()
        for (n in 0 until 3) for (l in Look.entries) for (z in Size.entries) ShareCard.draw(ShareCard.plan(l, z, short), art(b = Color.rgb(40 * n, 90, 30)))
        assertEquals(states, BlurBitmapCache.states.snapshot().keys)
        assertEquals(poured, Stage.pouredMade.get())
    }

    @Test fun thePictureIsWrittenAndOnlyPlainNamesInItsFolderAreServed() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val b = ShareCard.draw(ShareCard.plan(Look.GLASS, Size.CARD, short), art())
        val f = ShareCard.write(ctx, b, "lyrics")
        assertNotNull(f)
        assertTrue(f!!.length() > 0)
        assertTrue(BitmapFactory.decodeFile(f.path).let { it.width == b.width && it.height == b.height })
        val sp = ShareProvider
        assertEquals(f.canonicalFile, sp.fileFor(ctx, sp.uriFor(ctx, "lyrics.png")))
        assertNull(sp.fileFor(ctx, Uri.parse("content://" + sp.authority(ctx) + "/..%2Fprefs.xml")))
        assertNull(sp.fileFor(ctx, Uri.parse("content://" + sp.authority(ctx) + "/a/lyrics.png")))
        assertNull(sp.fileFor(ctx, sp.uriFor(ctx, "nothing.png")))
        // a film goes the same way; one not whole yet, or anything else in the folder, is not served
        for (n in listOf("lyrics.mp4", "lyrics.part", "lyrics.txt")) java.io.File(sp.dir(ctx), n).writeText("x")
        assertNotNull(sp.fileFor(ctx, sp.uriFor(ctx, "lyrics.mp4")))
        for (n in listOf("lyrics.part", "lyrics.txt")) assertNull(n, sp.fileFor(ctx, sp.uriFor(ctx, n)))
        assertEquals(listOf("image/png", "video/mp4", "application/zip"), listOf("lyrics.png", "lyrics.mp4", "a.zip").map { n -> ShareProvider().getType(sp.uriFor(ctx, n)) })
        assertEquals("video/mp4", ShareCard.intent(ctx, java.io.File(sp.dir(ctx), "lyrics.mp4"), "", "").getParcelableExtra(android.content.Intent.EXTRA_INTENT, android.content.Intent::class.java)!!.type)
    }
}
