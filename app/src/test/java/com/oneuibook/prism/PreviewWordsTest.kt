package com.oneuibook.prism

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * User 12-03 21:57, "미리보기에서 단어 추적 가사 안됨": the preview line over the plateau lights its words as they are sung,
 * by the word timing; without word timing, the line whole.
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

    /** User 12-03 22:11, "미리보기의 이 끔찍한 애니메이션은 도대체?": no letter-by-letter guess without word timing. */
    @Test fun withoutWordTimingTheLineIsWhole() {
        val line = Lyrics.Line(0, 1000, "abcdefghij", null)
        for (p in longArrayOf(0, 100, 500, 999)) assertEquals("at $p", "abcdefghij", litText(PreviewWords.sungText(line, p, 1000)))
    }

    /**
     * User 12-03 21:58 / 22:01 ("번역 말고 발음 추적하는거 그대로네", "셋 다 밝아도 되잖아"): on the lyrics page the
     * translation is in the bright caption right under the line; the pronunciation follows it there with Sing on only.
     */
    @Test fun lyricsPageTranslationIsTheBrightRow() {
        val r = Lyrics.Result()
        r.synced = true
        val l = Lyrics.Line(1000, 3000, "君の名前を", null)
        l.trans = "너의 이름을"
        l.pron = "키미노 나마에오"
        r.lines.add(l)
        fun caps(sing: Boolean): Pair<String?, String?> = when (val line = LyricsLab.captionsBright(LyricsLab.toAccompanist(r, "Song"), sing).lines[0]) {
            is com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine -> line.phonetic to line.translation
            is com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine -> line.phonetic to line.translation
            else -> null to null
        }
        // (Accompanist draws its phonetic row at full strength, its translation row at 20%)
        assertEquals("Sing off: the translation, bright", "너의 이름을" to null, caps(false))
        assertEquals("Sing on: the translation, then the pronunciation, bright", "너의 이름을\n키미노 나마에오" to null, caps(true))
    }
}
