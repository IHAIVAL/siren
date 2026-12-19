package com.oneuibook.siren.next.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files

/**
 * 3.0.1 bundle C (user 12-19 "웹 가사 우선도, 알고리즘 최적화"; card 13:59 KST "yure·나무위키 먼저"): Namuwiki is judged in
 * the web's turn with the pages, the one covering the most lines taken, and on a near tie yure.me and Namuwiki, then
 * Tistory, then Naver's blogs, then the others. Made-up pages and lines.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsPoolTest {
    private val lines = listOf(
        Triple("隠さないで教えて your back shot", "카쿠사나이데 오시에테 your back shot", "숨기지 말고 알려줘 your back shot"),
        Triple("振り向いたその瞬間", "후리무이타 소노 슌칸", "뒤돌아본 그 순간"),
        Triple("遠ざかる背中を見ていた", "토오자카루 세나카오 미테이타", "멀어지는 등을 보고 있었어"),
        Triple("夜明けまで走り続けて", "요아케마데 하시리츠즈케테", "새벽까지 계속 달려서"),
        Triple("君の名前を呼んでいる", "키미노 나마에오 욘데이루", "너의 이름을 부르고 있어"),
        Triple("もう一度だけ笑って", "모오 이치도다케 와랏테", "한 번만 더 웃어줘"),
    )
    private val synced = Lyrics(lines.mapIndexed { i, t -> Line(10_000L + 4_000L * i, 0, t.first) }, true, "LRCLIB", 183_800)
    private val q = LyricsQuery("音田 雅則", "back shot", "", 183_800)

    /** A blog post with the first [n] lines translated. */
    private fun post(n: Int) = "<html><head><title>back shot 가사 번역</title></head><body><div>오늘의 노래 번역</div>" +
        lines.take(n).joinToString("") { (a, b, c) -> "<p>$a</p><p>$b</p><p>$c</p>" } + "<div>공감 3</div></body></html>"

    private fun article(n: Int) = """<html><head><title>back shot - 나무위키</title></head><body>
        <p>오토다 마사노리의 노래. 작사·작곡 오토다 마사노리</p><h2>1. 개요</h2><p>애니메이션 오프닝</p>
        <h2>2. 가사</h2><details><summary>[ 가사 보기 ]</summary>
        ${lines.take(n).joinToString("") { (a, b, c) -> "$a<br>$b<br>$c<br>" }}
        </details><h2>3. 여담</h2></body></html>"""

    private fun http(pages: Map<String, String>, namu: String?, asked: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())) =
        LyricsHttp { url, _, _ ->
            asked += url
            when {
                Namuwiki.docOf(url) != null -> if (Namuwiki.docOf(url) == "back shot") namu else null
                else -> pages[url]
            }
        }

    private fun top(h: LyricsHttp, google: List<String>, withNamu: Boolean = true): WebTop {
        val web = WebSearch(h) { google }
        // (Settings > Lyrics' Namuwiki row switched on: [Fill.run] gives the turn its kinds)
        return if (withNamu) WebTop(h, Found(web), web, namu = NamuFill(Namuwiki(h, null))).only(WebTop.KINDS + WebTop.NAMU)
        else WebTop(h, Found(web), web)
    }

    /**
     * N2 = P1: a Tistory post covers 4 of 6 lines (enough before 3.0.1, so Namuwiki was never asked); Namuwiki's article
     * covers all six and is taken, and the source sheet names Namuwiki.
     */
    @Test fun namuwikiCoveringMoreBeatsAPageThatCoveredEnough() {
        val tistory = "https://lyric.tistory.com/1"
        val h = http(mapOf(tistory to post(4)), namu = article(6))
        val google = listOf(tistory, "https://www.youtube.com/watch?v=abcdefghijk", "https://namu.wiki/w/back%20shot", "https://example.com/x", "https://other.tistory.com/2")
        val webTop = top(h, google)
        val r = webTop.fill(q, synced, true)!!
        assertEquals(Namuwiki.articleUrl("back shot"), r.page)
        assertEquals("한 번만 더 웃어줘", r.lines[5].trans)
        // in the fill order: the web's turn takes Namuwiki, and its step is Namuwiki's
        val dir = Files.createTempDirectory("pool").toFile()
        val namu = NamuFill(Namuwiki(h, null))
        val webTop2 = WebTop(h, Found(WebSearch(h) { google }), WebSearch(h) { google }, namu = namu)
        val got = Fill(listOf(webTop2, namu), Misses(java.io.File(dir, "m.json"))).run(q, synced, wantKo = true, key = "pool1")!!
        assertEquals(6, got.lines.count { it.trans != null })
        val steps = LyricsTrail.of("pool1")!!
        assertEquals(LyricsTrail.What.USED, steps.single { it.source == "namu" }.what)
        assertEquals("namu.wiki", steps.single { it.source == "namu" }.detail)
        dir.deleteRecursively()
    }

    /** The order on a near tie (each page 4 of 6 lines): Tistory before a Naver blog before the others; yure.me first. */
    @Test fun aNearTieGoesByTheChosenOrder() {
        val other = "https://example.com/backshot"; val naver = "https://m.blog.naver.com/someone/223"
        val tistory = "https://lyric.tistory.com/7"; val yure = "https://yure.me/song/backshot"
        val pages = mapOf(other to post(4), naver to post(4), tistory to post(4), yure to post(4))
        val noYure = top(http(pages, namu = null), listOf(other, naver, tistory), withNamu = false).fill(q, synced, true)!!
        assertEquals("Tistory before the blog and the other page above it", tistory, noYure.page)
        val noTistory = top(http(pages, namu = null), listOf(other, naver, "https://example.org/a"), withNamu = false).fill(q, synced, true)!!
        assertEquals("a Naver blog before the other page", naver, noTistory.page)
        val all = top(http(pages, namu = null), listOf(other, naver, tistory, yure), withNamu = false).fill(q, synced, true)!!
        assertEquals("yure.me first, though last in the search", yure, all.page)
        // Namuwiki ties with yure.me's place: before Tistory
        val withNamu = top(http(pages, namu = article(4)), listOf(other, tistory, "https://namu.wiki/w/back%20shot"))
            .fill(q, synced, true)!!
        assertEquals(Namuwiki.articleUrl("back shot"), withNamu.page)
    }

    /** A page more than [WebTop.TIE] ahead is taken whatever its place in the order. */
    @Test fun clearlyMoreLinesBeatTheOrder() {
        val other = "https://example.com/full"; val tistory = "https://lyric.tistory.com/9"
        // 5 of 6 (83 %) against Tistory's 3 of 6 (50 %)
        val r = top(http(mapOf(other to post(5), tistory to post(3)), namu = null), listOf(tistory, other, "https://example.org/z"), withNamu = false)
            .fill(q, synced, true)!!
        assertEquals(other, r.page)
    }

    /** A page with every line stops the reading; Namuwiki, asked at the same time and first on a tie, is still heard. */
    @Test fun aFullPageStillWaitsForNamuwiki() {
        val tistory = "https://lyric.tistory.com/full"
        val h = http(mapOf(tistory to post(6), "https://example.com/later" to post(6)), namu = article(6))
        val r = top(h, listOf(tistory, "https://example.com/later", "https://example.org/x")).fill(q, synced, true)!!
        assertEquals(Namuwiki.articleUrl("back shot"), r.page)
        // without Namuwiki: the full page at once
        val alone = top(http(mapOf(tistory to post(6)), namu = null), listOf(tistory, "https://example.com/a", "https://example.org/b"), withNamu = false)
            .fill(q, synced, true)!!
        assertEquals(tistory, alone.page)
    }

    /** P6: with no synced lyrics a page counts only when it is plainly this song's lyrics, not a karaoke number list. */
    @Test fun withoutSyncedLyricsAListPageIsRefused() {
        fun page(title: String, body: String) = "<html><head><title>$title</title></head><body>$body</body></html>"
        val list = (1..14).map { i -> PageLine("曲$i", "곡$i", null) }
        val listHtml = page("음전아사노리 노래방 번호 모음", list.joinToString("") { "<p>${it.orig}</p><p>${it.ko}</p>" })
        assertFalse(WebTop.plainFits(listHtml, list, q))
        val full = (lines + lines + lines).map { (a, b, c) -> PageLine(a, c, b) }
        val songHtml = page("back shot - 音田雅則 가사 번역", "<p>音田 雅則</p>")
        assertTrue(WebTop.plainFits(songHtml, full, q))
        assertFalse("the artist not named", WebTop.plainFits(page("back shot 가사", ""), full, q))
        assertFalse("fewer than 12 lines", WebTop.plainFits(songHtml, full.take(6), q))
    }

    /** P3: Google's list with fewer than 3 pages to read (videos only) gets Naver's blog posts after it. */
    @Test fun aGoogleListWithoutPagesGetsNaversPosts() {
        val naverPage = """<div data-url="https://blog.naver.com/someone/22334455"></div><div data-url="https://blog.naver.com/other/99887766"></div>"""
        val uas = ArrayList<String?>()
        val h = LyricsHttp { url, hd, _ -> if (url.startsWith("https://search.naver.com/")) { uas += hd["User-Agent"]; naverPage } else null }
        val links = WebSearch(h) { listOf("https://www.youtube.com/watch?v=abcdefghijk", "https://music.apple.com/x") }.blogSearch("back shot 가사 번역", null)!!
        assertEquals(listOf("https://www.youtube.com/watch?v=abcdefghijk", "https://music.apple.com/x",
            "https://blog.naver.com/someone/22334455", "https://blog.naver.com/other/99887766"), links.map { it.url })
        // P4: the desktop page (a phone's is sent on to m.search.naver.com)
        assertFalse(uas.single()!!.contains("Mobile"))
        assertTrue(uas.single()!!.contains("Windows"))
        // enough pages: Google's list alone
        var naverAsked = 0
        val h2 = LyricsHttp { url, _, _ -> if (url.contains("naver")) naverAsked++; null }
        val g = listOf("https://a.tistory.com/1", "https://example.com/2", "https://m.blog.naver.com/x/3")
        assertEquals(g, WebSearch(h2) { g }.blogSearch("q", null)!!.map { it.url })
        assertEquals(0, naverAsked)
    }

    /** P2: one search for the turn; its namu.wiki link names the article (no site:namu.wiki search of its own). */
    @Test fun oneSearchItsNamuwikiLinkUsed() {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val searches = java.util.concurrent.atomic.AtomicInteger()
        val h = LyricsHttp { url, _, _ ->
            asked += url
            if (Namuwiki.docOf(url) == "back shot (오토다 마사노리의 노래)") article(6) else null
        }
        val web = WebSearch(h) { searches.incrementAndGet(); listOf("https://namu.wiki/w/back%20shot%20(%EC%98%A4%ED%86%A0%EB%8B%A4%20%EB%A7%88%EC%82%AC%EB%85%B8%EB%A6%AC%EC%9D%98%20%EB%85%B8%EB%9E%98)") }
        val r = WebTop(h, Found(web), web, namu = NamuFill(Namuwiki(h, web))).only(WebTop.KINDS + WebTop.NAMU).fill(q, synced, true)
        assertNotNull("the article the search named", r)
        assertEquals("뒤돌아본 그 순간", r!!.lines[1].trans)
        assertTrue("no search of namu.wiki alone", searches.get() <= 2)
    }
}
