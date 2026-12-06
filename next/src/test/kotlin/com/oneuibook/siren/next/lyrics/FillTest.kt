package com.oneuibook.siren.next.lyrics

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files

/** N5 (§3.3): the fill sources after the synced providers, in the user's order, on made-up pages. */
@RunWith(RobolectricTestRunner::class)
class FillTest {
    private val synced = Lyrics(listOf(
        Line(10_000, 0, "夜に駆ける 君の声"), Line(14_000, 0, "さよなら だけど"), Line(18_000, 0, "沈むように 溶けてゆくように"),
        Line(22_000, 0, "二人だけの空"), Line(26_000, 0, "広がる夜に"),
    ), true, "NetEase", 180_000)

    private val blog = """
        <html><body><div>오늘은 좋아하는 노래 번역입니다</div>
        <p>夜に駆ける</p><p>요루니 카케루</p><p>밤을 달리는</p>
        <p>君の声 さよなら</p><p>키미노 코에 사요나라</p><p>너의 목소리 안녕</p>
        <p>だけど 沈むように</p><p>다케도 시즈무요오니</p><p>그렇지만 가라앉듯이</p>
        <p>溶けてゆくように</p><p>토케테 유쿠요오니</p><p>녹아가듯이</p>
        <p>二人だけの空</p><p>후타리다케노 소라</p><p>둘만의 하늘</p>
        <p>広がる夜に</p><p>히로가루 요루니</p><p>펼쳐지는 밤에</p>
        <div>Share · 3</div></body></html>
    """.trimIndent()

    @Test
    fun blogLinesFoundWhateverTheLineBreaks() {
        val pairs = WebPage.pagePairs(blog)
        assertEquals(6, pairs.size)
        assertEquals(PageLine("夜に駆ける", "밤을 달리는", "요루니 카케루"), pairs[0])
        val r = Pairs.retime(synced, pairs, wantKo = true, keepMissing = false)!!
        // the page's lines on the synced times, translations and pronunciations with them
        assertEquals("夜に駆ける", r.lines[0].text)
        assertEquals(10_000, r.lines[0].startMs)
        assertEquals("밤을 달리는", r.lines[0].trans)
        assertTrue(r.lines.first { it.text == "二人だけの空" }.startMs == 22_000L)
        assertTrue(r.lines.all { it.trans != null })
    }

    @Test
    fun anotherSongsPageIsNotUsed() {
        val other = (1..6).map { PageLine("Completely different line $it", "전혀 다른 줄 $it") }
        assertNull(Pairs.retime(synced, other, wantKo = true))
        assertNull(enough(synced, other))
    }

    /**
     * 0.0.7 feedback 18 ("웹가사 우선도 티스토리 나무위키 블로그"): one search; the Tistory turn reads only the Tistory
     * posts it found and the other turn (after Namuwiki) only the rest, each from the search's rank order.
     */
    @Test
    fun tistoryPostsFirstThenTheOtherPages() {
        val searches = ArrayList<String>()
        val fetched = ArrayList<String>()
        val http = LyricsHttp { url, _, _ -> fetched += url; if (url.contains("tistory")) blog else null }
        val web = WebSearch(http) { searches += it; listOf("https://m.blog.naver.com/someone/1", "https://lyric.tistory.com/12", "https://example.com/yoasobi") }
        val found = Found(web)
        val q = LyricsQuery("YOASOBI", "夜に駆ける", "", 180_000)
        val t = WebFill(http, found, WebFill.TISTORY).fill(q, synced, true)
        assertEquals(listOf("https://lyric.tistory.com/12"), fetched)
        assertNotNull(t); assertTrue(t!!.source.startsWith("Tistory"))
        fetched.clear()
        assertNull(WebFill(http, found, WebFill.OTHERS).fill(q, synced, true))
        assertEquals(listOf("https://m.blog.naver.com/someone/1", "https://example.com/yoasobi"), fetched.filter { !it.contains("tistory") }.take(2))
        assertTrue("no Tistory post read twice", fetched.none { it.contains("tistory") })
        assertEquals("each query searched once for both turns", searches.distinct(), searches)
        assertEquals(listOf("tistory", "namu", "web"), Fill.default(http, java.io.File.createTempFile("miss", ".json")).let { f ->
            val l = Fill::class.java.getDeclaredField("sources").apply { isAccessible = true }.get(f) as List<*>
            l.map { (it as FillSource).id }.take(3)
        })
    }

    private class Src(override val id: String, val give: (Lyrics?) -> Lyrics?) : FillSource {
        var asked = 0
        override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? { asked++; return give(base) }
    }

    @Test
    fun orderStopsOnceTranslatedAndRemembersMisses() {
        val dir = Files.createTempDirectory("miss").toFile()
        val q = LyricsQuery("YOASOBI", "Yoru ni Kakeru", "", 180_000)
        val web = Src("web") { null }
        val namu = Src("namu") { b -> b!!.copy(lines = b.lines.map { it.copy(trans = "번역") }) }
        val genius = Src("genius") { error("not asked after a translation") }
        val fill = Fill(listOf(web, namu, genius), Misses(java.io.File(dir, "m.json")))
        val r = fill.run(q, synced, wantKo = true, key = "spotify:1")!!
        assertTrue(r.hasTrans)
        assertEquals(1, web.asked); assertEquals(0, genius.asked)
        // the web found nothing for this song: not asked again within three days
        fill.run(q, synced, wantKo = true, key = "spotify:1")
        assertEquals(1, web.asked)
        // a Korean app only: no Korean lines looked for
        val plainOnly = Fill(listOf(Src("x") { error("no fill without Korean") }))
        assertEquals(synced, plainOnly.run(q, synced, wantKo = false, key = "k"))
        dir.deleteRecursively()
    }

    @Test
    fun namuwikiFoldoutAsPairs() {
        val html = """<html><head><title>夜に駆ける - 나무위키</title></head><body>작사 Ayase YOASOBI
            <h2>1. 개요</h2><p>YOASOBI의 노래</p>
            <h2>2. 가사</h2><details><summary>[ 가사 보기 ]</summary>
            夜に駆ける<br>요루니 카케루<br>밤을 달리는<br>
            君の声<br>키미노 코에<br>너의 목소리<br>
            さよなら<br>사요나라<br>안녕<br>
            二人だけの空<br>후타리다케노 소라<br>둘만의 하늘<br>
            </details><h2>3. 여담</h2></body></html>"""
        assertTrue(Namuwiki.isSongArticle(html, "YOASOBI", "夜に駆ける", "夜に駆ける"))
        val m = Namuwiki.parse(html, "夜に駆ける")
        assertEquals(4, m.pairs.size)
        assertEquals(PageLine("君の声", "너의 목소리", "키미노 코에"), m.pairs[1])
        assertEquals(listOf("夜に駆ける(YOASOBI)", "夜に駆ける", "夜に駆ける(노래)", "夜に駆ける(곡)"), Namuwiki.candidates("YOASOBI", "夜に駆ける", "夜に駆ける"))
    }

    @Test
    fun bugsSyncedWithKoreanUnderTheOriginal() {
        val s = "10.0|Hello＃10.0|안녕＃14.0|World＃14.0|세상＃18.0|Again＃18.0|다시"
        val r = Bugs.parseSynced(s)!!
        assertEquals(listOf("Hello", "World", "Again"), r.lines.map { it.text })
        assertEquals(listOf("안녕", "세상", "다시"), r.lines.map { it.trans })
    }

    @Test
    fun youtubeCaptionsPairedByTime() {
        val orig = listOf(YouTube.Cue(1000, 2000, "Hello"), YouTube.Cue(3000, 2000, "World"))
        val ko = listOf(YouTube.Cue(1100, 1800, "안녕"), YouTube.Cue(3200, 1500, "세상"))
        assertEquals(listOf(PageLine("Hello", "안녕"), PageLine("World", "세상")), YouTube.pairCues(orig, ko))
        val json = JSONObject().put("events", JSONArray().put(JSONObject().put("tStartMs", 1000).put("dDurationMs", 2000)
            .put("segs", JSONArray().put(JSONObject().put("utf8", "♪ Hello ♪"))))).toString()
        assertEquals("Hello", YouTube.parseJson3(json).single().text)
    }

    @Test
    fun geniusSectionsPairedLineByLine() {
        val orig = listOf("[Verse 1]", "Hello there", "General Kenobi", "[Chorus]", "Sing it")
        val tr = listOf("[1절]", "안녕하세요", "케노비 장군", "[후렴]", "노래해")
        assertEquals(3, Genius.pair(orig, tr).size)
        assertEquals(PageLine("Sing it", "노래해"), Genius.pair(orig, tr)[2])
    }

    @Test
    fun searchResultsReadInRankOrder() {
        val html = """<a href="x" data-url="https://blog.naver.com/someone/22334455">a</a><a data-url="https://foo.tistory.com/12">b</a><a data-url="https://foo.tistory.com/">front</a>"""
        val links = WebSearch(LyricsHttp { _, _, _ -> null }).parseNaverBlog(html)
        assertEquals(listOf("https://blog.naver.com/someone/22334455", "https://foo.tistory.com/12"), links.map { it.url })
        assertEquals("https://m.blog.naver.com/someone/22334455", WebPage.pageUrl(links[0].url))
        assertNull(WebPage.pageUrl("https://namu.wiki/w/x"))
        assertNotNull(WebPage.pageUrl("https://foo.tistory.com/12"))
    }
}
