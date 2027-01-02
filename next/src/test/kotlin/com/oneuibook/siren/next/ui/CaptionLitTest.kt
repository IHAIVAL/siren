package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import org.robolectric.RuntimeEnvironment
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.captionLitAt
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.CAPTION_PART
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.drawCaption
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.ui.internal.playback.LyricsPlaybackTimeline
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.captionDone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.0.1 b69 item 2 L2 (and item 8 T2): the sung line's caption is lit without a layer of its own: no saveLayer while it
 * is drawn, its first letters as bright as the line, its last ones dim, as with the layer it had before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CaptionLitTest {
    @After fun reset() { LyricsHooks.probe = LyricsHooks.PROBE_NONE }

    private class Counting(b: Bitmap) : android.graphics.Canvas(b) {
        var layers = 0
        override fun saveLayer(bounds: RectF?, paint: Paint?): Int { layers++; return super.saveLayer(bounds, paint) }
        override fun saveLayer(left: Float, top: Float, right: Float, bottom: Float, paint: Paint?): Int { layers++; return super.saveLayer(left, top, right, bottom, paint) }
        @Suppress("DEPRECATION") override fun saveLayer(bounds: RectF?, paint: Paint?, saveFlags: Int): Int { layers++; return super.saveLayer(bounds, paint, saveFlags) }
        @Suppress("DEPRECATION") override fun saveLayer(left: Float, top: Float, right: Float, bottom: Float, paint: Paint?, saveFlags: Int): Int { layers++; return super.saveLayer(left, top, right, bottom, paint, saveFlags) }
        override fun saveLayerAlpha(bounds: RectF?, alpha: Int): Int { layers++; return super.saveLayerAlpha(bounds, alpha) }
        override fun saveLayerAlpha(left: Float, top: Float, right: Float, bottom: Float, alpha: Int): Int { layers++; return super.saveLayerAlpha(left, top, right, bottom, alpha) }
    }

    private fun bright(b: Bitmap, x0: Int, x1: Int, min: Int): Int {
        var n = 0
        for (y in 0 until b.height) for (x in x0.coerceAtLeast(0) until x1.coerceAtMost(b.width)) {
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) > min && (c shr 8 and 255) > min && (c and 255) > min) n++
        }
        return n
    }

    /** The caption "가나다라마바사아자차" drawn white on black with [k] of it sung: the picture and the layers opened. [first]: drawn so before, the same laid out text. */
    private fun draw(k: Float, text: String = "가나다라마바사아자차", over: Boolean = true, first: Float? = null): Pair<Bitmap, Int> {
        val ctx = RuntimeEnvironment.getApplication()
        val density = Density(2f)
        val measurer = TextMeasurer(createFontFamilyResolver(ctx), density, LayoutDirection.Ltr)
        val layout = measurer.measure(text, TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold), constraints = Constraints(maxWidth = 2000))
        val w = layout.size.width + 20; val h = layout.size.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLACK) }
        val c = Counting(bmp)
        fun once(k: Float, lit: Boolean) = CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(c), Size(w.toFloat(), h.toFloat())) {
            drawCaption(layout, Color.White, k, lit = lit)
        }
        if (first != null) { once(first, false); bmp.eraseColor(android.graphics.Color.BLACK) }
        once(k, over)
        return bmp to c.layers
    }

    @Test fun sungPartLitWithoutALayer() {
        val (half, layers) = draw(0.3f)
        assertEquals("layers opened for the lit caption", 0, layers)
        val w = half.width
        assertTrue("the first letters lit", bright(half, 0, w / 5, 200) > 20)
        assertTrue("the last letters not lit", bright(half, w * 3 / 5, w, 200) == 0)
        assertTrue("the last letters drawn dim", bright(half, w * 3 / 5, w, 25) > 20)
        // (all of it sung: lit to the end; none: the phonetic row as published, all lit)
        val (all, _) = draw(1f)
        assertTrue("all lit", bright(all, w * 3 / 5, w, 200) > 20)
        // (b68 K2 probe: the lit part not drawn, the caption dim)
        LyricsHooks.probe = LyricsHooks.PROBE_NO_CAPTION_FILL
        val (probe, _) = draw(0.3f)
        assertTrue("probe: nothing lit", bright(probe, 0, w, 200) == 0)
        assertTrue("probe: drawn dim", bright(probe, 0, w / 5, 25) > 20)
    }

    /**
     * User 12-29 23:2x KST (a known fault of 26.1229.5): the translation of the line being sung stayed half dim in its sung
     * part. A caption waits dim before its line; the gradient that lights it was then drawn with the alpha the dim colour had
     * left on the laid out text's own paint.
     */
    @Test fun aCaptionThatWaitedDimIsAsBrightAsOneThatDidNot() {
        for (k in listOf(0.3f, 0.7f, 1f)) {
            val (fresh, _) = draw(k)
            val (waited, _) = draw(k, first = 0f)
            assertTrue("$k: the sung letters are lit: ${bright(waited, 0, waited.width / 5, 200)}", bright(waited, 0, waited.width / 5, 200) > 20)
            assertTrue("$k: the same picture", fresh.sameAs(waited))
        }
    }

    /** User 12-29 14:14 KST: the translation of a line not sung yet was fully lit under the line's dim letters. */
    @Test fun theCaptionOfALineToComeIsDim() {
        val line = KaraokeLine.MainKaraokeLine(listOf(KaraokeSyllable("ab ", 1000, 2000), KaraokeSyllable("cd", 2000, 3000)), null, KaraokeAlignment.Unspecified, 1000, 3000, "번역")
        val next = KaraokeLine.MainKaraokeLine(listOf(KaraokeSyllable("ef", 4000, 4200)), null, KaraokeAlignment.Unspecified, 4000, 4200, "번역")
        val ctx = RuntimeEnvironment.getApplication()
        val style = TextStyle(fontSize = 20.sp)
        val prepared = com.mocharealm.accompanist.lyrics.ui.preparation.prepareLyrics(
            com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics(listOf(line, next)), emptyList(),
            TextMeasurer(createFontFamilyResolver(ctx), Density(2f), LayoutDirection.Ltr), style, style, style, 800f, 2f, true, translationStyle = style)
        val at = LyricsPlaybackTimeline(com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics(listOf(line, next)), prepared)
        val (a, b) = prepared.allLines
        fun lit(t: Int): List<Boolean> { at.update(t); return listOf(a, b).map { captionDone(at.state, it) { t } } }
        assertEquals(listOf(false, false), lit(0))
        assertEquals("as it begins", listOf(false, false), lit(1000))
        assertEquals(listOf(false, false), lit(1900)); assertEquals(listOf(true, false), lit(3001))
        lit(3800)
        assertEquals("one sung between two looks", listOf(true, true), lit(4300))
        assertEquals("sought back", listOf(false, false), lit(500))
        val (dim, _) = draw(0f, over = false)
        assertEquals(0, bright(dim, 0, dim.width, 200)); assertTrue(bright(dim, 0, dim.width, 25) > 20)
    }

    /**
     * 2.10.5 (user "sing 켰을때 번역이랑 새트로 단어추종됨", "번역이랑 발음줄을 하나로 봐서 추종함"): with Sing on the caption is
     * the translation and the pronunciation on two lines; each follows the sung line on its own, by the same share, so
     * half sung lights the first half of both, never all of the translation and then the pronunciation.
     */
    @Test fun translationAndPronunciationFollowEachOnTheirOwn() {
        // (the pronunciation begins at the app's mark, CAPTION_PART, right after the line break: LyricsAcc.caption)
        val text = "가나다라마바사아자차\n${CAPTION_PART}카타파하가나다라마바"
        assertEquals(5.5f, captionLitAt(text, 0, 0.5f), 0.01f)
        assertEquals(16.5f, captionLitAt(text, 11, 0.5f), 0.01f)
        assertEquals(11f, captionLitAt(text, 11, 0f), 0.01f)
        assertEquals(22f, captionLitAt(text, 11, 1f), 0.01f)
        // (one paragraph: as before, the share of the whole)
        assertEquals(3f, captionLitAt("가나다라마바사아자차", 0, 0.3f), 0.01f)
        // (drawn: at 0.3 the second line's first letters are lit and its last ones dim)
        val (b, _) = draw(0.3f, text)
        val w = b.width; val h = b.height
        val second = Bitmap.createBitmap(b, 0, h / 2, w, h - h / 2)
        val first = Bitmap.createBitmap(b, 0, 0, w, h / 2)
        assertTrue("the pronunciation's first letters lit", bright(second, 0, w / 5, 200) > 20)
        assertTrue("the pronunciation's last letters not lit", bright(second, w * 3 / 5, w, 200) == 0)
        assertTrue("the translation's last letters not lit", bright(first, w * 3 / 5, w, 200) == 0)
    }

    /**
     * 2.11.3 (user, screen recording "번역이 두줄인걸 왜 동시에 싱크 따라가고"): a translation the library balanced onto two
     * rows (its own line break, no CAPTION_PART) fills as one text: its first row left to right, then its second; 2.10.5
     * lit both rows by the same share at once.
     */
    @Test fun aTranslationOnTwoRowsFillsItsFirstRowThenItsSecond() {
        val text = "가나다라마바사아자차\n카타파하가나다라마바"
        assertEquals(6.3f, captionLitAt(text, 0, 0.3f), 0.01f)
        assertEquals("the second row's own share is not taken", 6.3f, captionLitAt(text, 11, 0.3f), 0.01f)
        val (early, _) = draw(0.3f, text)
        val w = early.width; val h = early.height
        val first = Bitmap.createBitmap(early, 0, 0, w, h / 2)
        val second = Bitmap.createBitmap(early, 0, h / 2, w, h - h / 2)
        assertTrue("the first row's first letters lit", bright(first, 0, w / 5, 200) > 20)
        assertEquals("nothing of the second row lit yet", 0, bright(second, 0, w, 200))
        assertTrue("the second row drawn dim", bright(second, 0, w / 5, 25) > 20)
        val (late, _) = draw(0.8f, text)
        val first2 = Bitmap.createBitmap(late, 0, 0, w, h / 2)
        val second2 = Bitmap.createBitmap(late, 0, h / 2, w, h - h / 2)
        assertTrue("the first row all lit", bright(first2, w * 3 / 5, w, 200) > 20)
        assertTrue("the second row's first letters lit", bright(second2, 0, w / 5, 200) > 20)
        assertEquals("the second row's last letters not yet", 0, bright(second2, w * 4 / 5, w, 200))
    }
}
