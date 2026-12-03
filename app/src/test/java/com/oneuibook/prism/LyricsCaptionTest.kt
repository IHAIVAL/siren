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
}
