package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.lyrics.LyricsTimeline.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** N5 (§3.3): what the one lyrics renderer draws, for the page and the preview. */
class LyricsTimelineTest {
    private val song = Lyrics(listOf(
        Line(0, 0, "Anime ver. MV"),
        Line(500, 0, "作词 : Someone"),
        Line(8000, 11000, "First line", trans = "첫 줄", pron = "퍼스트"),
        Line(12000, 15000, "Second", words = listOf(Word(12000, 1000, "Sec"), Word(13000, 2000, "ond"))),
        Line(15000, 0, ""),
        Line(24000, 27000, "After the break"),
    ), synced = true)

    @Test
    fun pageKeepsCreditsDimmedPreviewDropsThem() {
        val page = LyricsTimeline.shown(song, sing = false, preview = false)
        assertEquals(listOf("Anime ver. MV", "作词 : Someone", "First line", "Second", "After the break"), page.map { it.text })
        assertTrue(page[0].credit && page[1].credit && !page[2].credit)
        // a credit line has no time span: never the sung one
        assertEquals(page[0].startMs, page[0].endMs)
        val preview = LyricsTimeline.shown(song, sing = true, preview = true)
        assertEquals(listOf("First line", "Second", "After the break"), preview.map { it.text })
    }

    @Test
    fun translationFirstPronunciationOnlyWithSingAndNeverInThePreview() {
        assertEquals("첫 줄", LyricsTimeline.shown(song, sing = false, preview = false)[2].caption)
        assertEquals("첫 줄\n퍼스트", LyricsTimeline.shown(song, sing = true, preview = false)[2].caption)
        assertEquals("첫 줄", LyricsTimeline.shown(song, sing = true, preview = true)[0].caption)
    }

    @Test
    fun slotsIntroLinesAndBreaks() {
        val p = LyricsTimeline.shown(song, sing = false, preview = true)
        // the first line starts after 5 s: the intro dots (pending bug: interlude indicator in the preview)
        assertEquals(Slot.Break(0, 0, 8000), LyricsTimeline.slot(p, 3000))
        assertEquals(Slot.Sung(0), LyricsTimeline.slot(p, 9000))
        assertEquals(Slot.Sung(0), LyricsTimeline.slot(p, 11300))      // held 0.4 s after its end
        assertEquals(Slot.Quiet, LyricsTimeline.slot(p, 11600))         // a short gap: nothing
        assertEquals(Slot.Sung(1), LyricsTimeline.slot(p, 12500))
        // 15 s → 24 s: a break over 5 s, the dots before the next line
        assertEquals(Slot.Break(2, 15000, 24000), LyricsTimeline.slot(p, 18000))
        assertEquals(Slot.Sung(2), LyricsTimeline.slot(p, 26000))
        // credit lines are never the sung line on the page either
        val page = LyricsTimeline.shown(song, sing = false, preview = false)
        assertEquals(Slot.Break(2, 0, 8000), LyricsTimeline.slot(page, 600))
    }

    @Test
    fun fillFollowsWordsOrLetters() {
        val p = LyricsTimeline.shown(song, sing = false, preview = true)
        val second = p[1]
        assertEquals(0f, LyricsTimeline.filled(second, 11999), 0.01f)
        assertEquals(1.5f, LyricsTimeline.filled(second, 12500), 0.01f)    // half of "Sec"
        assertEquals(3f, LyricsTimeline.filled(second, 13000), 0.01f)
        assertEquals(6f, LyricsTimeline.filled(second, 16000), 0.01f)
        // no word timing: letters evenly, at most 0.45 s each ("First line": 9 letters, 3 s)
        val first = p[0]
        assertEquals(first.text.length / 2f, LyricsTimeline.filled(first, 9500), 0.6f)
        assertEquals(first.text.length.toFloat(), LyricsTimeline.filled(first, 11000), 0.01f)
    }

    @Test
    fun plainLyricsHaveNoTimes() {
        val plain = Lyrics(listOf(Line(-1, 0, "a"), Line(-1, 0, "b")), synced = false)
        val s = LyricsTimeline.shown(plain, sing = false, preview = false)
        assertEquals(2, s.size)
        assertTrue(s.all { it.startMs < 0 })
        assertEquals(Slot.Quiet, LyricsTimeline.slot(s, 5000))
        assertFalse(s[0].credit)
        assertNull(s[0].caption)
    }
}
