package com.oneuibook.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Lines that end where their singing does (user 2026-12-02, "가끔 싱크 가사중에 가사+간주를 합쳐놔서 가사 진도가 엄청
 * 길어지는 애들이 있네"): a line or its last word timed through the interlude after it is cut short. Made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsEndsTest {
    private fun synced(vararg l: Lyrics.Line) = Lyrics.Result().also { r -> r.synced = true; r.lines.addAll(l) }

    @Test fun aLastWordHeldThroughTheInterludeIsCut() {
        val words = arrayListOf(Lyrics.Word(10_000, 400, "夕焼け"), Lyrics.Word(10_400, 500, "の"), Lyrics.Word(10_900, 450, "色"),
            Lyrics.Word(11_350, 14_000, "を"))
        val r = Lyrics.fitEnds(synced(Lyrics.Line(10_000, 25_350, "夕焼けの色を", words), Lyrics.Line(26_000, "まだ知らない明日へ")), 200_000)
        val line = r.lines[0]
        assertEquals("three times the usual word", 1350L, line.words.last().duration)
        assertEquals(11_350L + 1350L, line.endTime)
        assertTrue("a gap the interlude dots show in", r.lines[1].time - line.endTime >= 1800L)
        // a held note as long as the others are is left alone
        val held = arrayListOf(Lyrics.Word(0, 600, "あ"), Lyrics.Word(600, 700, "い"), Lyrics.Word(1300, 1800, "う"))
        assertEquals(1800L, Lyrics.fitEnds(synced(Lyrics.Line(0, 3100, "あいう", held), Lyrics.Line(5000, "えお")), 0).lines[0].words.last().duration)
    }

    @Test fun aLineWhoseOwnEndRunsThroughTheInterludeEndsWhenItsSung() {
        val est = Lyrics.estimateVocalDurationMs("空っぽの箱")
        val r = Lyrics.fitEnds(synced(Lyrics.Line(5_000, 25_000, "空っぽの箱", null), Lyrics.Line(26_000, 30_000, "窓の外", null)), 200_000)
        assertEquals(5_000L + est, r.lines[0].endTime)
        assertEquals("a line of its own length stays", 30_000L, r.lines[1].endTime)
        // the same again changes nothing
        Lyrics.fitEnds(r, 200_000)
        assertEquals(5_000L + est, r.lines[0].endTime)
    }

    /** User 2026-12-02 ("가사 아닌부분에 포커스 안들어가게", NetEase's "作词 : なとり/Kobo Kanaeru" lines got the focus). */
    @Test fun creditLinesAreNeverTheSungLine() {
        val r = synced(Lyrics.Line(0, "作词 : なとり/Kobo Kanaeru"), Lyrics.Line(500, "作曲 : なとり"),
            Lyrics.Line(12_000, "星みたいに隠れて、合わないピント"), Lyrics.Line(16_000, "Composer: Someone"),
            Lyrics.Line(18_000, "天使は、もうこの部屋にはいない"))
        assertEquals("before the singing: none", -1, Lyrics.lineAt(r, 3_000))
        assertEquals(2, Lyrics.lineAt(r, 12_500))
        assertEquals("a credit in the middle is passed over", 2, Lyrics.lineAt(r, 17_000))
        assertEquals(4, Lyrics.lineAt(r, 19_000))
        assertTrue(Lyrics.isCreditLine(r.lines[0]) && !Lyrics.isCreditLine(r.lines[2]))
    }
}
