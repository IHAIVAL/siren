package com.oneuibook.prism

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The lyrics' captions (user 12-03 21:58 / 22:01): the translation, then the pronunciation with Sing, bright. */
@RunWith(RobolectricTestRunner::class)
class LyricsCaptionTest {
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

    /** User 12-03 22:25, "싱크가사 검색시에 단어 싱크 최우선 ... 인기도 대부분 안주면 출처순 우선": word-timed lyrics win. */
    @Test fun wordTimedLyricsWin() {
        fun res(words: Boolean, trans: String?): Lyrics.Result {
            val r = Lyrics.Result()
            r.synced = true
            val w = if (words) listOf(Lyrics.Word(1000, 500, "君の"), Lyrics.Word(1500, 500, "名前")) else null
            // (12 letters at least: a foreign song that wants its Korean lines, see Lyrics.needsKoreanTranslation)
            val l = Lyrics.Line(1000, 2000, "君の名前を呼んでいたあの夏の日", w)
            l.trans = trans
            r.lines.add(l)
            return r
        }
        val wordsKo = Lyrics.syncRank(res(true, "너의 이름"), true)
        val words = Lyrics.syncRank(res(true, null), true)
        val lineKo = Lyrics.syncRank(res(false, "너의 이름"), true)
        val line = Lyrics.syncRank(res(false, null), true)
        org.junit.Assert.assertTrue("word-timed with Korean lines first ($wordsKo)", wordsKo == 0)
        org.junit.Assert.assertTrue("word-timed before line-timed, even with Korean lines ($words < $lineKo)", words < lineKo)
        org.junit.Assert.assertTrue("line-timed with Korean lines before without ($lineKo < $line)", lineKo < line)
        org.junit.Assert.assertEquals("no Korean lines asked for: word-timed is complete", 0, Lyrics.syncRank(res(true, null), false))
    }

    /**
     * User 12-03 22:47 ("음표랑 저 맨위 작사작곡 이런게 겹침"): credit lines and the tags before the first lyric are not
     * lines of the lyrics page or the preview, so they are never the sung line; the time before the first lyric is the
     * intro.
     */
    @Test fun creditLinesAreLeftOut() {
        val r = Lyrics.Result()
        r.synced = true
        for ((t, s) in listOf(0L to "作词 : Vaundy", 1500L to "作曲 : Vaundy", 3000L to "编曲 : Vaundy", 4500L to "Anime ver. MV",
                8000L to "坂道を見ていたせいで", 12000L to "眼の奥が痛む")) r.lines.add(Lyrics.Line(t, s))
        val out = LyricsLab.toAccompanist(r, "Song").lines
        assertEquals("only the lyrics", 2, out.size)
        assertEquals("the first one starts the song's lyrics", 8000, out[0].start)
        // (the lyrics page keeps them in view, never the focused line: no time span)
        val page = LyricsLab.toAccompanist(r, "Song", true).lines
        assertEquals("the page keeps every line", 6, page.size)
        for (k in 0 until 4) assertEquals("credit line $k has no time span", page[k].start, page[k].end)
        assertEquals("the lyrics as in the preview", 8000, page[4].start)
    }
}
