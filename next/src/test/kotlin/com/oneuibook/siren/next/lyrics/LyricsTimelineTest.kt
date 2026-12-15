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

    /** b42, user "가사 시작할때 곡? 작곡? 이런거 한글로 나오게": the credit lines' labels in Korean, the names as they are. */
    @Test
    fun creditLabelsInKorean() {
        assertEquals("작사: Vaundy", LyricsText.creditInKorean("词：Vaundy"))
        assertEquals("작곡: Vaundy", LyricsText.creditInKorean("作曲 : Vaundy"))
        assertEquals("편곡: Vaundy", LyricsText.creditInKorean("编曲：Vaundy"))
        assertEquals("프로듀서: Vaundy", LyricsText.creditInKorean("制作人：Vaundy"))
        assertEquals("작사: A / B", LyricsText.creditInKorean("Written by: A / B"))
        assertEquals("OP : Some Publisher", LyricsText.creditInKorean("OP : Some Publisher"))
        assertEquals("First line", LyricsText.creditInKorean("First line"))
        val page = LyricsTimeline.shown(song, sing = false, preview = false, koreanCredits = true)
        assertEquals("작사: Someone", page[1].text)
        assertEquals("First line", page[2].text)
        assertEquals("作词 : Someone", LyricsTimeline.shown(song, sing = false, preview = false)[1].text)
    }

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

    /** Where the library may break a line: after a word, or at any Chinese character or kana (0.0.7 feedback 2). */
    @Test
    fun linesBreakBetweenWords() {
        val u = com.oneuibook.siren.next.ui.LyricsAcc::units
        assertEquals(listOf("밤을 ", "달리는 ", "너의 ", "목소리가"), u("밤을 달리는 너의 목소리가"))
        assertEquals(listOf("夜", "に", "駆", "け", "る ", "君", "の", "声", "が"), u("夜に駆ける 君の声が"))
        assertEquals(listOf("Hello, ", "world!"), u("Hello, world!"))
        assertEquals(listOf(" a ", "b"), u(" a b"))
        assertEquals("夜に駆ける 君の声が", u("夜に駆ける 君の声が").joinToString(""))
    }

    /**
     * The fill is the library's now (b32, user 12-06: Accompanist lyrics-ui draws the lines; this replaces the check of
     * our own LyricsTimeline.filled): what it is given is the words' own times, or, where only the line is timed, its
     * words sharing the line's fill (at most 0.45 s a letter).
     */
    @Test
    fun theLibraryGetsWordsOrLetters() {
        val p = LyricsTimeline.shown(song, sing = false, preview = true)
        val second = com.oneuibook.siren.next.ui.LyricsAcc.syllables(p[1])
        assertEquals(listOf("Sec", "ond"), second.map { it.content })
        assertEquals(listOf(12000 to 13000, 13000 to 15000), second.map { it.start to it.end })
        val first = com.oneuibook.siren.next.ui.LyricsAcc.syllables(p[0])
        assertEquals("First line", first.joinToString("") { it.content })
        // (0.0.7 feedback 2, "줄바꿈 이상한": a line timed as a whole goes to the library in words, which it breaks
        // between, each its letters' share of the span; until 0.0.7 letter by letter, and the library broke inside words)
        assertEquals(listOf("First ", "line"), first.map { it.content })
        assertEquals(8000, first.first().start)
        assertEquals(8000 + Math.round(3000 * 5 / 9.0).toInt(), first[0].end)
        assertEquals(first[0].end, first[1].start)
        assertEquals(11000, first.last().end)
        // the caption rides in the row the library draws bright; a credit line has no span and is never the sung one
        val page = LyricsTimeline.shown(song, sing = true, preview = false)
        val lines = com.oneuibook.siren.next.ui.LyricsAcc.convert(page).lines
        assertEquals(page.size, lines.size)
        assertEquals(0, lines[0].end - lines[0].start)
        val l = lines[2] as com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
        // (the pronunciation marked where it begins, for the caption's lighting: 2.11.3)
        assertEquals("첫 줄\n\u200B퍼스트", l.phonetic)
        assertNull(l.translation)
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
