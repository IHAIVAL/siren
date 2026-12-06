package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.lyrics.LyricsTrail.Step
import com.oneuibook.siren.next.lyrics.LyricsTrail.What
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executors

/** 0.0.7 feedback 12 ("가사출처 자세히"): each source's answer is kept for the source sheet, and the page's site. */
@RunWith(RobolectricTestRunner::class)
class LyricsTrailTest {
    private val q = LyricsQuery("YOASOBI", "Idol", "", 200_000)
    private fun lines(words: Boolean) = listOf(Line(1000, 0, "a", if (words) listOf(Word(1000, 500, "a")) else null), Line(3000, 0, "b"))

    private class P(override val id: String, val give: Lyrics?) : SyncProvider {
        override val name = id
        override fun lookup(q: LyricsQuery, wantKorean: Boolean) = give
    }

    @Test fun eachSourcesAnswerIsKept() {
        val key = "spotify:trail"
        LyricsTrail.begin(key)
        val word = Lyrics(lines(true), true, "QQ", 200_000)
        val line = Lyrics(lines(false), true, "NetEase", 200_000)
        val pick = SyncPick(listOf(P("netease", line), P("lrclib", null), P("qq", word)), Executors.newFixedThreadPool(3))
        val got = pick.find(q, false, null, key)
        assertEquals(word.source, got?.source)
        val misses = Misses(java.io.File.createTempFile("miss", ".json").apply { delete() })
        misses.miss(key, "namu:ko")
        val fill = Fill(listOf(object : FillSource {
            override val id = "tistory"
            override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean) = null
        }, object : FillSource {
            override val id = "namu"
            override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean) = error("remembered miss: not asked")
        }, object : FillSource {
            override val id = "web"
            override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean) =
                base!!.copy(lines = base.lines.map { it.copy(trans = "번역") }, page = "https://m.blog.naver.com/someone/123")
        }), misses)
        val r = fill.run(q, Lyrics(listOf(Line(10_000, 0, "夜に駆ける 君の声"), Line(14_000, 0, "さよなら だけど"),
            Line(18_000, 0, "沈むように 溶けてゆくように"), Line(22_000, 0, "二人だけの空"), Line(26_000, 0, "広がる夜に")), true, "QQ", 180_000), true, key)
        assertEquals("https://m.blog.naver.com/someone/123", r?.page)
        assertEquals(listOf(Step("lrclib", What.NONE), Step("netease", What.OTHER, "line"), Step("qq", What.USED, "word"),
            Step("tistory", What.NONE), Step("namu", What.SKIPPED), Step("web", What.USED, "blog.naver.com/someone")),
            LyricsTrail.of(key)!!.let { l -> l.take(3).sortedBy { it.source } + l.drop(3) })
    }

    @Test fun thePageIsKeptWithTheLyrics() {
        val l = Lyrics(lines(false), true, "Web · NetEase", 1, "https://someone.tistory.com/9")
        assertEquals(l, LyricsJson.from(JSONObject(LyricsJson.to(l).toString())))
        assertEquals("someone.tistory.com", LyricsTrail.site(l.page))
        assertEquals(null, LyricsTrail.site(null))
    }
}
