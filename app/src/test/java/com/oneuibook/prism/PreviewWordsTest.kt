package com.oneuibook.prism

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * User 12-03 21:57, "미리보기에서 단어 추적 가사 안됨": the preview line over the plateau lights its words as they are sung,
 * by the word timing; without word timing, across the line's time.
 */
@RunWith(RobolectricTestRunner::class)
class PreviewWordsTest {
    private fun litText(s: androidx.compose.ui.text.AnnotatedString): String =
        s.spanStyles.filter { it.item.color == Color.White }.joinToString("") { s.text.substring(it.start, it.end) }

    @Test fun wordsLightUpAsTheyAreSung() {
        val words = listOf(Lyrics.Word(1000, 400, "君の"), Lyrics.Word(1400, 400, "笑顔"), Lyrics.Word(1800, 400, "が"))
        val line = Lyrics.Line(1000, 2200, "君の笑顔が", words)
        assertEquals("before the line", "", litText(PreviewWords.sungText(line, 900, 2200)))
        assertEquals("the first word", "君の", litText(PreviewWords.sungText(line, 1100, 2200)))
        assertEquals("two words", "君の笑顔", litText(PreviewWords.sungText(line, 1500, 2200)))
        assertEquals("all of it", "君の笑顔が", litText(PreviewWords.sungText(line, 2100, 2200)))
        assertEquals("the whole line shown", "君の笑顔が", PreviewWords.sungText(line, 1500, 2200).text)
    }

    @Test fun withoutWordTimingAcrossTheLine() {
        val line = Lyrics.Line(0, 1000, "abcdefghij", null)
        assertEquals("half way", "abcde", litText(PreviewWords.sungText(line, 500, 1000)))
        assertEquals("the end", "abcdefghij", litText(PreviewWords.sungText(line, 1000, 1000)))
    }

    /** User 12-03 21:58, "번역 말고 발음 추적하는거 그대로네": on the lyrics page the translation is the bright row. */
    @Test fun lyricsPageTranslationIsTheBrightRow() {
        val r = Lyrics.Result()
        r.synced = true
        val l = Lyrics.Line(1000, 3000, "君の名前を", null)
        l.trans = "너의 이름을"
        l.pron = "키미노 나마에오"
        r.lines.add(l)
        val acc = LyricsLab.translationBright(LyricsLab.toAccompanist(r, "Song"))
        val line = acc.lines[0]
        val (bright, dim) = when (line) {
            is com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine -> line.phonetic to line.translation
            is com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine -> line.phonetic to line.translation
            else -> null to null
        }
        // (Accompanist draws its phonetic row at full strength, its translation row dimmed)
        assertEquals("the translation in the bright row", "너의 이름을", bright)
        assertEquals("the pronunciation in the dim row", "키미노 나마에오", dim)
    }
}
