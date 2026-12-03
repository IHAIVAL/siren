package com.oneuibook.prism

import android.content.Context
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.net.URLEncoder
import java.nio.file.Files
import java.time.Duration
import java.util.Collections

/**
 * Lyrics from blogs a web search finds, and the Namuwiki article a web search finds (user 2026-12-01: "나무위키 아닌
 * 블로그, 웹에서도 가사 긁어오게", "구글에 서치를 해서 나무위키를 후크 하면 제목 차이는 살리겠는데"). No real network: a fake
 * [LyricsNet.transport] answers with pages shaped like DuckDuckGo's and Bing's results and a Naver blog post.
 * All lyrics are made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko")
class LyricsWebTest {
    private lateinit var ctx: Context
    private val savedTransport = LyricsNet.transport
    private val savedAppContext = Img.appContext
    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
        LyricsWeb.dirForTest = Files.createTempDirectory("web").toFile()
        asked.clear()
    }

    @After fun tearDown() {
        LyricsNet.transport = savedTransport
        LyricsGoogle.forTest = null
        Lyrics.clearCache(ctx)
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
        LyricsWeb.dirForTest = null
        Img.appContext = savedAppContext
    }

    private fun serve(vararg routes: Pair<String, String?>) {
        LyricsNet.transport = LyricsNet.Transport { url, _, _, _ ->
            asked.add(url)
            routes.firstOrNull { url.contains(it.first) }?.second
        }
    }

    private fun only(vararg ids: String) {
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.putBoolean(Lyrics.providerPrefKey(p), p in ids)
        e.commit()
    }

    private fun track(id: String, name: String, artist: String, durMs: Long): Player.Track {
        val t = Player.Track()
        t.id = id; t.name = name; t.artist = artist; t.album = ""; t.duration = durMs
        return t
    }

    private fun fetch(t: Player.Track): Lyrics.Result? {
        var got: Lyrics.Result? = null
        var done = false
        Lyrics.fetch(t) { r -> got = r; done = true }
        var i = 0
        while (!done && i++ < 500) { Thread.sleep(10); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        assertTrue("lookup finished", done)
        return got
    }

    // ---- made-up pages ---------------------------------------------------------------------------------------------

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun ddgResult(url: String, title: String) =
        """<div class="result results_links"><h2 class="result__title"><a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=${enc(url)}&amp;rut=abc">$title</a></h2>
           <a class="result__url" href="//duckduckgo.com/l/?uddg=${enc(url)}&amp;rut=abc">$url</a></div>"""

    private fun ddgPage(vararg results: String) = """<html><body><div class="results">
        <div class="result result--ad"><a class="result__a" href="https://duckduckgo.com/y.js?ad_domain=shop.example&amp;u3=x">광고</a></div>""" +
        results.joinToString("\n") + "</div></body></html>"

    private val namuPath = "https://namu.wiki/w/" + Spotify.enc("夕焼け(Someone)").replace("+", "%20")

    private val lines = listOf(
        Triple("夕焼けの色を覚えている", "유우야케노 이로오 오보에테이루", "노을빛을 기억하고 있어"),
        Triple("空っぽの箱を満たすような何か", "카랏포노 하코오 미타스요-나 나니카", "빈 상자를 채우는 듯한 무언가"),
        Triple("窓の外の無数の何か", "마도노 소토노 무스-노 나니카", "창밖의 무수한 무언가"),
        Triple("差し出した手のひらの上で", "사시다시타 테노히라노 우에데", "내민 손바닥 위에서"),
        Triple("まだ知らない明日へ", "마다 시라나이 아시타에", "아직 모르는 내일로"))

    /** A Naver blog post: a greeting, the song written out (original, pronunciation, translation), a copyright line. */
    private val blogPost = """<html><head><title>Someone - 夕焼け 가사 번역</title>
        <script>var x = "<p>夕焼けの色を覚えている</p><p>가짜 줄</p>";</script></head><body>
        <div class="se-main-container">
        <p class="se-text-paragraph"><span>Someone - 夕焼け</span></p>
        <p class="se-text-paragraph"><span>오늘 소개할 노래는 정말 좋아하는 곡이에요</span></p>
        <p class="se-text-paragraph"><span>뮤비도 꼭 보세요</span></p>
        <p>&#8203;</p><p>♪</p><p>♪</p><p>♪</p><p>♪</p>
        """ + lines.joinToString("\n") { "<p class=\"se-text-paragraph\"><span>${it.first}</span><br><span>${it.second}</span><br><span>${it.third}</span></p><p>​</p>" } +
        """
        <p>Thanks for reading</p><p>읽어 주셔서 감사합니다</p>
        <p>Copyright Someone Records</p><p>저작권은 소속사에 있습니다</p>
        </div><div class="comments"><p>공감 3</p></div></body></html>"""

    // the recording's synced lines break differently from the blog's
    private val lrc = "[00:01.00]夕焼けの色を覚えている\n[00:05.00]空っぽの箱を満たすような何か 窓の外の無数の何か\n" +
        "[00:10.00]差し出した\n[00:12.00]手のひらの上で\n[00:15.00]まだ知らない明日へ"

    private fun lrclib(name: String) = """[{"id":1,"trackName":"$name","artistName":"Someone","albumName":"","duration":200,"instrumental":false,
        "plainLyrics":"x","syncedLyrics":${org.json.JSONObject.quote(lrc)}}]"""

    // ---- parsing -------------------------------------------------------------------------------------------------

    @Test fun searchResultsAreUnwrapped() {
        val d = LyricsWeb.parseDuckDuckGo(ddgPage(ddgResult("https://blog.naver.com/someone_fan/223344", "夕焼け 가사"),
            ddgResult("https://www.youtube.com/watch?v=vid1", "MV")))
        assertEquals(listOf("https://blog.naver.com/someone_fan/223344", "https://www.youtube.com/watch?v=vid1"), d.map { it.url })
        assertEquals("夕焼け 가사", d[0].title)

        val tistory = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("https://someone.tistory.com/12".toByteArray())
        val bing = """<html><body><ol id="b_results">
            <li class="b_algo" data-id=""><h2><a href="https://www.bing.com/ck/a?!&amp;&amp;p=abc&amp;u=a1$tistory&amp;ntb=1">夕焼け</a></h2></li>
            <li class="b_algo"><div class="b_title"><h2><a href="$namuPath">夕焼け(Someone) - 나무위키</a></h2></div></li>
            <li class="b_ad"><a href="https://ads.example/x">ad</a></li></ol></body></html>"""
        assertEquals(listOf("https://someone.tistory.com/12", namuPath), LyricsWeb.parseBing(bing).map { it.url })

        assertEquals("https://example.com/a", LyricsWeb.unwrap("https://www.google.com/url?q=https%3A%2F%2Fexample.com%2Fa&sa=U"))
        assertEquals("https://m.blog.naver.com/someone_fan/223344", LyricsWeb.pageUrl("https://blog.naver.com/someone_fan/223344"))
        assertEquals("https://m.blog.naver.com/someone_fan/223344",
            LyricsWeb.pageUrl("http://blog.naver.com/PostView.naver?blogId=someone_fan&logNo=223344"))
        assertNull(LyricsWeb.pageUrl("https://www.youtube.com/watch?v=vid1"))
        assertNull(LyricsWeb.pageUrl(namuPath))
        assertEquals("https://someone.tistory.com/12", LyricsWeb.pageUrl("http://someone.tistory.com/12#comment"))
    }

    @Test fun aBlogsLyricsLinesAreFoundAmongItsOtherText() {
        val pairs = LyricsWeb.extractPairs(LyricsWeb.pageLines(blogPost))
        assertEquals("the greeting is not a lyric line: ${pairs.map { it[0] }}", "夕焼けの色を覚えている", pairs[0][0])
        assertEquals(6, pairs.size)   // the five lines and the line of thanks right under them (not the copyright line)
        assertEquals("Thanks for reading", pairs[5][0])
        assertEquals("노을빛을 기억하고 있어", pairs[0][1])
        assertEquals("유우야케노 이로오 오보에테이루", pairs[0][2])
        assertTrue("the script's text is not read", pairs.none { it[1] == "가짜 줄" })

        // translation first, pronunciation second
        val swapped = lines.flatMap { listOf(it.first, it.third, it.second) }
        val p2 = LyricsWeb.extractPairs(swapped)
        assertEquals("빈 상자를 채우는 듯한 무언가", p2[1][1])
        assertEquals("카랏포노 하코오 미타스요-나 나니카", p2[1][2])

        // Japanese lines with their pronunciation only: no translation there
        assertTrue(LyricsWeb.extractPairs(lines.flatMap { listOf(it.first, it.second) }).isEmpty())
        // an English song with its translation
        val en = LyricsWeb.extractPairs(listOf("I remember the sunset", "노을을 기억해", "Something to fill the empty box", "빈 상자를 채울 무언가",
            "Over my open hand", "내민 손 위에서"))
        assertEquals(3, en.size)
        assertEquals("내민 손 위에서", en[2][1])
        assertTrue(LyricsWeb.koreanScore("노을빛을 기억하고 있어") > 0.3)
        assertEquals(0.0, LyricsWeb.koreanScore("유우야케노 이로오 오보에테이루"), 0.0)
    }

    // ---- lookups -------------------------------------------------------------------------------------------------

    @Test fun aBlogsTranslationGoesOnTheSyncedLyrics() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB)
        serve("lrclib.net/api/search" to lrclib("夕焼け"),
            "html.duckduckgo.com" to ddgPage(ddgResult("https://www.youtube.com/watch?v=vid1", "MV"),
                ddgResult("https://blog.naver.com/someone_fan/223344", "Someone - 夕焼け 가사 번역")),
            "m.blog.naver.com/someone_fan/223344" to blogPost)
        val r = fetch(track("web1", "夕焼け", "Someone", 200_000L))
        assertNotNull(r)
        assertTrue(r!!.synced)
        assertEquals("Web · LRCLIB", r.source)
        assertEquals("Web", Lyrics.translationSource(r))
        assertEquals(listOf("夕焼けの色を覚えている", "空っぽの箱を満たすような何か", "窓の外の無数の何か", "差し出した手のひらの上で", "まだ知らない明日へ"),
            r.lines.map { it.text })
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        assertEquals(10000L, r.lines[3].time)
        assertEquals("유우야케노 이로오 오보에테이루", r.lines[0].pron)
        assertTrue("the blog's own line is left out", r.lines.none { (it.text ?: "").contains("Thanks") })
        assertTrue(LyricsWeb.diag("web1")!!, LyricsWeb.diag("web1")!!.startsWith("asked: used (5 translated lines, m.blog.naver.com)"))
        assertTrue("the video site is not read: $asked", asked.none { it.contains("youtube.com/watch") })
    }

    /**
     * User 2026-12-03, "싱크 가사 고르기랑 번역가사 고르기 별도로 돌게. 지금은 싱크만 잡아도 번역이 날아감": synced lyrics
     * picked by hand with the translation left on automatic still get the blog's translation.
     */
    @Test fun syncedLyricsPickedByHandKeepTheAutomaticTranslation() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB)
        serve("html.duckduckgo.com" to ddgPage(ddgResult("https://blog.naver.com/someone_fan/223344", "Someone - 夕焼け 가사 번역")),
            "m.blog.naver.com/someone_fan/223344" to blogPost)
        val t = track("web-pick-sync", "夕焼け", "Someone", 200_000L)
        try {
            val c = LyricsCandidate(Lyrics.SRC_LRCLIB, "1", "夕焼け", "Someone", "", 200_000L, LyricsCandidate.SYNC_YES)
            c.syncedText = lrc; c.plainText = ""
            assertEquals(LyricsPick.OK, LyricsPick.linkCandidate(ctx, t, c, null))
            assertEquals("LRCLIB · 夕焼け" to null, LyricsPick.picked(ctx, t))
            val r = fetch(t)!!
            assertTrue(r.synced)
            assertTrue(r.pinned)
            assertEquals("the picked timing", 10000L, r.lines.first { it.text == "差し出した手のひらの上で" }.time)
            assertEquals("the translation still filled in", "Web", Lyrics.translationSource(r))
            assertEquals("창밖의 무수한 무언가", r.lines.first { it.text == "窓の外の無数の何か" }.trans)
        } finally {
            LyricsPin.clearAll(ctx)
        }
    }

    /** Bugs' answers for the same song: a search row, its synced original lines and plain lines with Korean ones under them. */
    private val bugsRoutes = arrayOf(
        "music.bugs.co.kr/search/track" to """<table><tr albumId="1" trackId="102" rowType="track"><th scope="row"><p class="title">
            <a href="javascript:;" title="夕焼け">夕焼け</a></p></th><td class="left"><p class="artist">
            <a href="https://music.bugs.co.kr/artist/2" title="Someone">Someone</a></p></td></tr></table>""",
        "player/lyrics/T/102" to """{"lyrics":""" + org.json.JSONObject.quote(lines.withIndex().joinToString("＃") { (i, l) -> "${1 + i * 3}|" + l.first }) + "}",
        "player/lyrics/N/102" to """{"lyrics":""" + org.json.JSONObject.quote(lines.joinToString("\r\n") { it.first + "\r\n" + it.second + "\r\n" + "벅스 " + it.third }) + "}")

    /** User 2026-12-02, "벅스가사는 웹 아래 중요도로 빼ㅡ 여기 좀 퀄이": a blog's translation wins and Bugs is not asked. */
    @Test fun bugsIsAskedOnlyAfterTheWebSearch() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB, Lyrics.SRC_BUGS)
        serve("lrclib.net/api/search" to lrclib("夕焼け"),
            "html.duckduckgo.com" to ddgPage(ddgResult("https://blog.naver.com/someone_fan/223344", "Someone - 夕焼け 가사 번역")),
            "m.blog.naver.com/someone_fan/223344" to blogPost, *bugsRoutes)
        val r = fetch(track("bugs-web1", "夕焼け", "Someone", 200_000L))!!
        assertEquals("Web · LRCLIB", r.source)
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        assertTrue("Bugs not asked: $asked", asked.none { it.contains("bugs.co.kr") })
    }

    /** ... and when the web search has nothing, Bugs' Korean lines go on the synced lyrics (theirs, not Bugs' timing). */
    @Test fun bugsTranslatesWhenTheWebHasNothing() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB, Lyrics.SRC_BUGS)
        serve("lrclib.net/api/search" to lrclib("夕焼け"), "html.duckduckgo.com" to ddgPage(), *bugsRoutes)
        val r = fetch(track("bugs-web2", "夕焼け", "Someone", 200_000L))!!
        assertEquals("Bugs · LRCLIB", r.source)
        assertEquals("Bugs", Lyrics.translationSource(r))
        assertEquals("벅스 창밖의 무수한 무언가", r.lines[2].trans)
        assertEquals("LRCLIB's timing", 10000L, r.lines[3].time)
    }

    /** A Tistory post as written on 2026-12-02 (user: Google listed it first and it was not found): one `<p>` per line. */
    private val tistoryPost = """<html><body><div class="tt_article_useless_p_margin contents_style">
        <h3 style="text-align: center;"><span><b>Someone - 夕焼け<br /><span>(썸원 - 노을)</span></b></span></h3>
        <p style="text-align: center;">가수: Someone</p><p style="text-align: center;">TJ: 52482</p>""" + lines.joinToString("") {
        "<p style=\"text-align: center;\">" + it.first.replaceFirst("の", "<span>の</span>") + "</p>" +
            "<p style=\"text-align: center;\"><span style=\"color: #ef5369;\">${it.second}</span></p>" +
            "<p style=\"text-align: center;\"><span style=\"color: #409d00;\">${it.third}</span></p>" +
            "<p style=\"text-align: center;\">&nbsp;</p>" } + "</div></body></html>"

    /** Naver's blog search: each post in a `data-url` (the blog's front page too). */
    private fun naverPage(vararg urls: String) = "<html><body>" + urls.joinToString("") {
        "<div class=\"sds-comps-profile\"><button type=\"button\" data-url=\"$it\" aria-label=\"옵션 메뉴 열기\"></button></div>" } +
        "</body></html>"

    @Test fun koreanBlogSearchesListTheirPosts() {
        assertEquals(listOf("https://someone-lyrics.tistory.com/12", "https://blog.naver.com/someone_fan/223344"),
            LyricsWeb.parseNaverBlog(naverPage("https://someone-lyrics.tistory.com/", "https://someone-lyrics.tistory.com/12",
                "https://blog.naver.com/someone_fan/223344", "https://someone-lyrics.tistory.com/12")).map { it.url })
        val daum = """<q-share-document><script slot="data" type="application/json">{ "data": {"TITLE":"Someone - 夕焼け [가사 / 발음 / 번역]",
            "TH_MOBILE_WEB_URL_0":"https://someone-lyrics.tistory.com/12", "TH_WEB_URL_0": "https://someone-lyrics.tistory.com/12"}}</script>
            <script slot="data" type="application/json">{"data": {"TH_WEB_URL_0": "https://blog.naver.com/someone_fan/223344"}}</script>"""
        assertEquals(listOf("https://someone-lyrics.tistory.com/12", "https://blog.naver.com/someone_fan/223344"),
            LyricsWeb.parseDaumBlog(daum).map { it.url })
    }

    @Test fun aTistoryPostANaverSearchFindsGoesOnTheSyncedLyrics() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB)
        serve("lrclib.net/api/search" to lrclib("夕焼け"),
            "search.naver.com" to naverPage("https://someone-lyrics.tistory.com/", "https://someone-lyrics.tistory.com/12"),
            "someone-lyrics.tistory.com/12" to tistoryPost)
        val r = fetch(track("web6", "夕焼け", "Someone", 200_000L))
        assertNotNull(r)
        assertEquals("Web · LRCLIB", r!!.source)
        assertEquals("https://someone-lyrics.tistory.com/12", r.webPage)
        assertEquals("someone-lyrics.tistory.com", LyricsWeb.siteName(r.webPage))
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        assertEquals("유우야케노 이로오 오보에테이루", r.lines[0].pron)
        assertTrue("Naver answered, so no other search: $asked", asked.none { it.contains("duckduckgo") || it.contains("bing.com") })
    }

    @Test fun googleIsAskedFirst() {
        // (user 2026-12-02, "구글은 안됨?") Google's results (read in a hidden WebView on the phone) come before Naver's
        LyricsGoogle.forTest = { q -> if (q.contains("가사 번역")) listOf("https://someone-lyrics.tistory.com/12") else null }
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB)
        serve("lrclib.net/api/search" to lrclib("夕焼け"), "someone-lyrics.tistory.com/12" to tistoryPost)
        val r = fetch(track("web7", "夕焼け", "Someone", 200_000L))!!
        assertEquals("https://someone-lyrics.tistory.com/12", r.webPage)
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        assertTrue("no other search: $asked", asked.none { it.contains("search.naver.com") || it.contains("duckduckgo") })
        // what the page's script hands back: a JSON string holding the links
        assertEquals(listOf("https://a.tistory.com/1", "https://blog.naver.com/b/2"),
            LyricsGoogle.parse("\"[\\\"https://a.tistory.com/1\\\",\\\"https://blog.naver.com/b/2\\\"]\""))
        assertTrue(LyricsGoogle.parse("null").isEmpty())
        assertTrue(LyricsGoogle.allowed(android.net.Uri.parse("https://www.google.com/search?q=x")))
        assertFalse(LyricsGoogle.allowed(android.net.Uri.parse("https://accounts.google.com/")))
    }

    /**
     * User 2026-12-02 (星街すいせい "駆けろ": "웹가사 후킹 안되는거 꽤 많네"): Spotify names the artist "Hoshimachi Suisei", the
     * Korean blog "호시마치 스이세이(星街すいせい)". The name read in Hangul finds the post and counts as the artist's name on it.
     */
    @Test fun aJapaneseArtistInRomajiIsSearchedAndFoundInHangul() {
        assertEquals("호시마치 스이세이", Lyrics.artistReading("Hoshimachi Suisei"))
        assertNull("an English name is not read", Lyrics.artistReading("Taylor Swift"))
        val more = lines + Triple("走り出した夜の向こうへ", "하시리다시타 요루노 무코-에", "달리기 시작한 밤 너머로")
        val post = """<html><head><title>달려라(駆けろ) - 호시마치 스이세이(星街すいせい) [가사 번역]</title></head><body>
            <div class="tt_article_useless_p_margin contents_style"><p>달려라(駆けろ) / 호시마치 스이세이</p>""" + more.joinToString("") {
            "<p>${it.first}</p><p>${it.second}</p><p>${it.third}</p><p>&nbsp;</p>" } + "</div></body></html>"
        LyricsGoogle.forTest = { q -> if (q.contains("호시마치 스이세이")) listOf("https://lushad-like.tistory.com/88") else emptyList() }
        only(Lyrics.SRC_WEB)
        serve("lushad-like.tistory.com/88" to post)
        val r = fetch(track("web-hoshi", "駆けろ", "Hoshimachi Suisei", 200_000L))
        assertNotNull(LyricsWeb.diag("web-hoshi"), r)
        assertEquals("https://lushad-like.tistory.com/88", r!!.webPage)
        assertEquals("走り出した夜の向こうへ", r.lines[5].text)
        assertEquals("달리기 시작한 밤 너머로", r.lines[5].trans)
    }

    /**
     * User 2026-12-02, "나무위키보다 웹 검색 결과(순위순 우선으로)": the web search is asked before Namuwiki, and its pages
     * are read in the search's own order (a Naver post ranked above a Tistory post is read first).
     */
    @Test fun theWebSearchComesFirstInItsOwnOrder() {
        assertEquals(Lyrics.PROVIDER_IDS.indexOf(Lyrics.SRC_WEB) + 1, Lyrics.PROVIDER_IDS.indexOf(Lyrics.SRC_NAMU))
        LyricsGoogle.forTest = { q -> if (q.contains("가사 번역")) listOf("https://blog.naver.com/someone_fan/223344", "https://someone-lyrics.tistory.com/12") else null }
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB)
        serve("lrclib.net/api/search" to lrclib("夕焼け"), "m.blog.naver.com/someone_fan/223344" to blogPost, "someone-lyrics.tistory.com/12" to tistoryPost)
        val r = fetch(track("web-rank", "夕焼け", "Someone", 200_000L))!!
        assertEquals("https://m.blog.naver.com/someone_fan/223344", r.webPage)
        assertTrue("the second page is not read: $asked", asked.none { it.contains("someone-lyrics.tistory.com") })
    }

    @Test fun theNamuwikiArticleNaversWebSearchFinds() {
        // (user 2026-12-02, "그럼 나무위키는?") Naver keeps "site:"; its page links the article among Namuwiki's own pages
        val ibara = "https://namu.wiki/w/" + Spotify.enc("いばら").replace("+", "%20")
        val naver = "<html><body>" + listOf("https://namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8",
            "https://namu.wiki/w/Ado/%EB%94%94%EC%8A%A4%EC%BD%94%EA%B7%B8%EB%9E%98%ED%94%BC", ibara, "$ibara#s-1",
            "https://namu.wiki/w/Ado", "https://search.naver.com/search.naver?query=x").joinToString("") {
            "<a class=\"fds-anchor-layout\" nocr=\"1\" href=\"$it\" target=\"_blank\">x</a>" } + "</body></html>"
        serve("search.naver.com/search.naver?ssc=tab.web.all" to naver)
        assertEquals(listOf("いばら"), LyricsWeb.namuDocs("web8", "Ado", "Ibara", StringBuilder()))
        assertTrue("Naver answered: $asked", asked.none { it.contains("duckduckgo") || it.contains("bing.com") })
    }

    @Test fun aNamuwikiArticleOfAnotherSongIsNotTaken() {
        // 0.9.53 on the phone: "Vaundy - Gift" read the article of "1リッター分の愛をこめて", which the search listed
        val doc = { d: String -> "https://namu.wiki/w/" + Spotify.enc(d).replace("+", "%20") }
        val naver = "<html><body>" + listOf(doc("Vaundy/디스코그래피"), doc("1リッター分の愛をこめて"), doc("Bye by me"),
            doc("benefits"), doc("Vaundy")).joinToString("") { "<a href=\"$it\">x</a>" } + "</body></html>"
        serve("search.naver.com/search.naver?ssc=tab.web.all" to naver)
        val log = StringBuilder()
        assertTrue(LyricsWeb.namuDocs("web11", "Vaundy", "Gift", log).isEmpty())
        assertTrue(log.toString(), log.contains("left out: 1リッター分の愛をこめて, Bye by me, benefits"))

        assertTrue(Lyrics.namuDocFits("Gift(Vaundy)", "Gift"))
        assertTrue(Lyrics.namuDocFits("Vaundy/Gift", "Gift"))
        assertFalse(Lyrics.namuDocFits("1リッター分の愛をこめて", "Gift"))
        // a Japanese title in Latin letters may find its article named in Japanese
        assertTrue(Lyrics.namuDocFits("夕焼け(Someone)", "Yuyake"))
        assertTrue(Lyrics.namuDocFits("怪獣の花唄", "Kaiju no Hanauta"))
        assertTrue(Lyrics.namuDocFits("いばら", "Ibara"))
        assertFalse(Lyrics.namuDocFits("Bye by me", "Yuyake"))
    }

    @Test fun daumAndBingAreAskedAsSirenNotAPhoneBrowser() {
        // 0.9.53 on the phone: asked as a phone browser both sent a page without results (HTTP 200, 0 links)
        val agents = Collections.synchronizedMap(HashMap<String, String?>())
        LyricsNet.transport = LyricsNet.Transport { url, name, value, _ ->
            asked.add(url)
            agents[url.substringBefore('?')] = if ("User-Agent" == name) value else null
            "<html><body></body></html>"
        }
        LyricsWeb.blogSearch("Vaundy Gift 가사 번역", StringBuilder())
        assertNull(agents.toString(), agents["https://search.daum.net/search"])
        assertNull(agents.toString(), agents["https://www.bing.com/search"])
        assertNotNull(agents.toString(), agents["https://search.naver.com/search.naver"])
    }

    @Test fun bingsOtherResultShapesAreRead() {
        // 0.9.81 on the phone: Bing's page (64 KB) gave no link
        val ck = "https://www.bing.com/ck/a?!&&p=x&u=a1" + android.util.Base64.encodeToString("https://b.tistory.com/7".toByteArray(),
            android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE).trimEnd('=') + "&ntb=1"
        val divs = "<html><body><div class=\"b_algo b_mob\"><a class=\"tilk\" href=\"https://a.tistory.com/1\">a</a><div>x</div></div>" +
            "<div class=\"b_algo\"><a href=\"https://www.bing.com/images\">i</a><a href=\"$ck\">b</a></div></body></html>"
        assertEquals(listOf("https://a.tistory.com/1", "https://b.tistory.com/7"), LyricsWeb.parseBing(divs).map { it.url })
        val bare = "<html><body><a href=\"$ck\">b</a><a href=\"https://www.bing.com/ck/a?u=a1" +
            android.util.Base64.encodeToString("https://www.bing.com/x".toByteArray(), android.util.Base64.NO_WRAP) + "\">own</a></body></html>"
        assertEquals(listOf("https://b.tistory.com/7"), LyricsWeb.parseBing(bare).map { it.url })
    }

    @Test fun theOnDeviceCheckNamesEachSearch() {
        LyricsGoogle.forTest = { listOf("https://someone-lyrics.tistory.com/12") }
        serve("search.naver.com/search.naver?ssc=tab.blog" to naverPage("https://someone-lyrics.tistory.com/12"),
            "html.duckduckgo.com" to null, "someone-lyrics.tistory.com/12" to tistoryPost)
        // one engine at a time, for the self test
        val log = StringBuilder()
        assertEquals(listOf("https://someone-lyrics.tistory.com/12"), LyricsWeb.probe("naver", "Someone 夕焼け 가사 번역", log)!!.map { it.url })
        assertTrue(log.toString(), log.startsWith("naver: 1 links"))
        val bad = StringBuilder()
        assertNull(LyricsWeb.probe("ddg", "Someone 夕焼け 가사 번역", bad))
        assertTrue(bad.toString(), bad.startsWith("blocked: ddg"))
        assertEquals(listOf("google", "naver", "daum", "ddg", "bing", "namu"), LyricsWeb.ENGINES.toList())
        // the whole report
        val report = LyricsWeb.probeReport(track("web9", "夕焼け", "Someone", 200_000L), "Someone 夕焼け 가사 번역")
        for (e in listOf("■ google: 1 links", "■ naver: 1 links", "■ blocked: daum", "■ blocked: ddg", "■ blocked: bing", "■ namu:",
            "■ Namuwiki articles found", "someone-lyrics.tistory.com/12 → "))
            assertTrue("$e in\n$report", report.contains(e))
        assertTrue(report, Regex("tistory.com/12 → ([0-9]+) lines").find(report)!!.groupValues[1].toInt() >= 5)
    }

    @Test fun aPageIsNamedByItsSiteNotItsAddress() {
        // (user 2026-12-02, "주소로 쓰면 너무 길고 이름만 떼와")
        assertEquals("짱짱이의 짱짱한 일상", LyricsWeb.pageName("<head><meta property=\"og:site_name\" content=\"짱짱이의 짱짱한 일상\"/></head>"))
        assertEquals("유레 揺れ", LyricsWeb.pageName("<meta content=\"유레 揺れ\" property=\"og:site_name\">"))
        assertEquals("노을 팬", LyricsWeb.pageName("<meta property=\"og:site_name\" content=\"네이버 블로그\"><meta property=\"naverblog:nickname\" content=\"노을 팬\">"))
        assertNull(LyricsWeb.pageName("<title>x</title>"))
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_WEB)
        val named = tistoryPost.replace("<html>", "<html><head><meta property=\"og:site_name\" content=\"노을 가사집\"/></head>")
        serve("lrclib.net/api/search" to lrclib("夕焼け"),
            "search.naver.com" to naverPage("https://someone-lyrics.tistory.com/12"), "someone-lyrics.tistory.com/12" to named)
        val r = fetch(track("web10", "夕焼け", "Someone", 200_000L))!!
        assertEquals("노을 가사집", r.webName)
        assertEquals("노을 가사집", Lyrics.fromJson(Lyrics.toJson("web10", r))!!.webName)
        assertEquals("가사 LRCLIB · 번역 노을 가사집", Lyrics.sourceLine(ctx, r))
    }

    @Test fun aBlogsLinesAreTheLyricsWhenNothingElseHasAny() {
        only(Lyrics.SRC_WEB)
        serve("html.duckduckgo.com" to ddgPage(ddgResult("https://blog.naver.com/someone_fan/223344", "Someone - 夕焼け 가사 번역")),
            "m.blog.naver.com/someone_fan/223344" to blogPost)
        val r = fetch(track("web2", "夕焼け", "Someone", 200_000L))
        assertNotNull(r)
        assertFalse(r!!.synced)
        assertEquals("Web", r.source)
        assertEquals("夕焼けの色を覚えている", r.lines[0].text)
        assertEquals("노을빛을 기억하고 있어", r.lines[0].trans)
    }

    @Test fun theNamuwikiArticleAWebSearchFinds() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_NAMU, Lyrics.SRC_WEB)
        val article = """<html><head><title>夕焼け(Someone) - 나무위키</title></head><body>
            <h1>夕焼け(Someone)</h1><h2><a>1.</a> 개요</h2><div>Someone의 싱글. 작사 작곡 누군가. 발매 2026년.</div>
            <h2><a>2.</a> <span id="가사">가사</span></h2>
            <div><table><tbody><tr><td><div>""" + lines.joinToString("<br><br>") { "${it.first}<br>${it.second}<br>${it.third}" } +
            "</div></td></tr></tbody></table></div></body></html>"
        serve("lrclib.net/api/search" to lrclib("Yuyake"),
            "q=site%3Anamu.wiki" to ddgPage(ddgResult("https://namu.wiki/w/Someone", "Someone - 나무위키"),
                ddgResult(namuPath, "夕焼け(Someone) - 나무위키")),
            namuPath.removePrefix("https://") to article)
        // Spotify has the song under its title in Latin letters; the article is named in Japanese
        val r = fetch(track("web3", "Yuyake", "Someone", 200_000L))
        assertNotNull(r)
        assertTrue(r!!.source, r.source.startsWith("Namuwiki"))
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        val d = Lyrics.namuDiag("web3")!!
        assertTrue(d, d.contains("web search: 夕焼け(Someone)"))
        assertTrue("the artist's own page is not read: $asked", asked.none { it.endsWith("namu.wiki/w/Someone") })
    }

    @Test fun nothingFoundIsNotAskedAgainSoon() {
        serve("html.duckduckgo.com" to "<html><body>no results</body></html>", "www.bing.com" to "<html><body></body></html>")
        val log = StringBuilder()
        assertTrue(LyricsWeb.namuDocs("web4", "Someone", "Yuyake", log).isEmpty())
        assertEquals("Naver's web search, DuckDuckGo, Bing (Google has no WebView here): $asked", 3, asked.size)
        asked.clear()
        val again = StringBuilder()
        assertTrue(LyricsWeb.namuDocs("web4", "Someone", "Yuyake", again).isEmpty())
        assertTrue(asked.toString(), asked.isEmpty())
        assertTrue(again.toString(), again.contains("kept 3 days"))
        // "다시 찾기" (user 2026-12-02): the song's misses are forgotten and it is asked again
        LyricsWeb.forgetSong("web4")
        asked.clear()
        assertTrue(LyricsWeb.namuDocs("web4", "Someone", "Yuyake", StringBuilder()).isEmpty())
        assertEquals("asked again after 다시 찾기: $asked", 3, asked.size)

        val t = track("web5", "夕焼け", "Someone", 200_000L)
        val r = Lyrics.Result()
        r.synced = true
        r.lines.add(Lyrics.Line(1000, "夕焼けの色を覚えている"))
        assertFalse(LyricsWeb.addTranslation(t, r))
        asked.clear()
        assertFalse(LyricsWeb.addTranslation(t, r))
        assertTrue(asked.toString(), asked.isEmpty())
        assertTrue(LyricsWeb.diag("web5")!!, LyricsWeb.diag("web5")!!.startsWith("not asked"))
    }

    @Test fun blogsAreOnByDefaultInAKoreanApp() {
        assertTrue(LyricsWeb.enabled(ctx))
        Img.appContext = null
        try {
            assertFalse("no app to ask: off", Lyrics.isProviderEnabled(null, Lyrics.SRC_WEB))
        } finally {
            Img.appContext = ctx
        }
    }
}
