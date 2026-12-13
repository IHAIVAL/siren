package com.oneuibook.siren.next.ui

import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.captionProgress
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 0.0.8 b49 feedback 1 ("번역가사 단어추종이 미리보기에서만 작동"): the lyrics page's caption (the vendored lyrics-ui's
 * PreparedLineText) lights with its line by the same measure as the preview's: the letters sung; nothing outside the
 * line's time.
 */
class PageCaptionTest {
    private val line = KaraokeLine.MainKaraokeLine(
        listOf(KaraokeSyllable("ab ", 1000, 2000), KaraokeSyllable("cd", 2000, 3000)), null, KaraokeAlignment.Unspecified, 1000, 3000, "번역")

    @Test fun sameMeasureAsThePreview() {
        for (t in listOf(1000, 1500, 2000, 2500, 3000)) assertEquals("t=$t", LyricsAcc.progress(line, t), captionProgress(line, t), 1e-4f)
        assertEquals(0.5f, captionProgress(line, 2000), 1e-4f)
        assertEquals("before the line", 0f, captionProgress(line, 900), 0f)
        assertEquals("after the line", 0f, captionProgress(line, 3100), 0f)
    }
}
