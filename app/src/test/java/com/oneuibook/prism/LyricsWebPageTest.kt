package com.oneuibook.prism

import android.content.Context
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.nio.file.Files
import java.time.Duration
import java.util.Collections

/**
 * Pages the web search reads, yure.me's translations among them (user 2026-12-01: "https://www.yure.me/translation/vaundy-replica
 * 여기꺼 쓰고싶어"; 2026-12-02: its own source folded into the web search, "유레 강제가 아니라 웹 전체를 대상으로"), and entities
 * left in a source's lines (user 2026-12-01, 美電球: "&lsquo;정말 부족해&rsquo;" shown as is). No real network: a fake
 * [LyricsNet.transport]; [rscPage] has the real yure.me page's shape (read 2026-12-02), the others are other shapes a
 * page may have. Made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko")
class LyricsWebPageTest {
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
        LyricsPin.clearAll(ctx)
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

    private val lines = listOf(
        Triple("夕焼けの色を覚えている", "유우야케노 이로오 오보에테이루", "노을빛을 기억하고 있어"),
        Triple("空っぽの箱を満たすような何か", "카랏포노 하코오 미타스요-나 나니카", "빈 상자를 채우는 듯한 무언가"),
        Triple("窓の外の無数の何か", "마도노 소토노 무스-노 나니카", "창밖의 무수한 무언가"),
        Triple("差し出した手のひらの上で", "사시다시타 테노히라노 우에데", "내민 손바닥 위에서"))

    /** Each line's parts in spans side by side, furigana on the kanji. */
    private val spanPage = """<html><head><title>Someone - replica 가사 번역 | yure</title></head><body><main>
        <h1>replica</h1><p>Someone</p>""" + lines.joinToString("\n") {
        "<div class=\"line\"><span class=\"jp\">" + it.first.replace("夕焼け", "<ruby>夕焼<rt>ゆうや</rt></ruby>け") +
            "</span><span class=\"pron\">${it.second}</span><span class=\"ko\">${it.third}</span></div>" } +
        "</main></body></html>"

    /** The lyrics only in the page's data (drawn by its script). */
    private val dataPage = """<html><head><title>replica</title></head><body><div id="root"></div>
        <script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"song":{"title":"replica","artist":"Someone",
        "lines":[""" + lines.joinToString(",") {
        """{"time":0,"original":"${it.first}","pronunciation":"${it.second}","translation":"${it.third}"}""" } +
        """]}}}}</script></body></html>"""

    /**
     * The site's real shape (seen 2026-12-02): the article's HTML in a text row ("3c:T…,") of the Next.js data stream,
     * split over several `self.__next_f.push` chunks; the menu and "$L" references in the other rows and in the nav.
     */
    private val rscPage: String = run {
        val article = "<h2>Someone - replica<br>썸원 - 레플리카</h2><p>모방과 진실의 경계에서</p>" + lines.joinToString("") {
            "<p style=\"text-align: center;\">${it.first}</p><p style=\"text-align: center;\">${it.second}</p>" +
                "<p style=\"text-align: center;\"><mark class=\"bg-[#FFD966] text-[#69140E]\">${it.third}</mark></p><p></p>" }
        val rows = "0:[\"\$\",\"\$L9\",null,{\"children\":[\"J-POP 가사 번역\",\"애니메이션\",\"유레 매거진\"]}]\n" +
            "9:I[\"4417\",[],\"Nav\"]\n13:C\n32:null\n3c:T" + Integer.toHexString(article.length) + "," + article + "\n" +
            "4:[\"\$\",\"div\",null,{\"dangerouslySetInnerHTML\":{\"__html\":\"\$3c\"}}]\n"
        val cut = listOf(0, rows.length / 3, rows.length * 2 / 3, rows.length)
        "<html><head><title>replica | yure</title></head><body><nav><a href=\"/jpop\">J-POP 가사 번역</a> " +
            "<a href=\"/anime\">애니메이션</a></nav><div id=\"root\"></div>" +
            (0 until 3).joinToString("") { "<script>self.__next_f.push([1," + org.json.JSONObject.quote(rows.substring(cut[it], cut[it + 1])) + "])</script>" } +
            "</body></html>"
    }

    private val lrc = "[00:01.00]夕焼けの色を覚えている\n[00:05.00]空っぽの箱を満たすような何か 窓の外の無数の何か\n" +
        "[00:10.00]差し出した\n[00:12.00]手のひらの上で"

    private fun lrclib(name: String) = """[{"id":1,"trackName":"$name","artistName":"Someone","albumName":"","duration":200,"instrumental":false,
        "plainLyrics":"x","syncedLyrics":${org.json.JSONObject.quote(lrc)}}]"""

    @Test fun linesInSpansOrInThePagesData() {
        for (page in listOf(spanPage, dataPage)) {
            val p = LyricsWeb.pagePairs(page)
            assertEquals(page.take(60), 4, p.size)
            assertEquals("夕焼けの色を覚えている", p[0][0])
            assertEquals("빈 상자를 채우는 듯한 무언가", p[1][1])
            assertEquals("카랏포노 하코오 미타스요-나 나니카", p[1][2])
        }
    }

    @Test fun linesInTheNextJsDataStreamWithoutItsMenuOrReferences() {
        // (user 2026-12-02, "유레.미 연결 결과 왜이랴": "$L9 / J-POP 가사 번역 / $L9 / 애니메이션" shown as lyrics)
        val p = LyricsWeb.pagePairs(rscPage)
        for (l in lines) {
            val got = p.firstOrNull { it[0] == l.first }
            assertNotNull(l.first, got)
            assertEquals(l.third, got!![1])
            assertEquals(l.second, got[2])
        }
        for (x in p) {
            assertTrue(x.joinToString(" / "), !x[0].startsWith("$") && x.none { it.contains("J-POP") || it.contains("애니메이션") || it.contains("{") })
        }
        assertTrue(p.size <= 5)
    }

    @Test fun aLinkSavedFromTheOldReaderIsLinkedAgain() {
        only(Lyrics.SRC_LRCLIB)
        serve("lrclib.net/api/search" to lrclib("replica"), "yure.me/translation/someone-replica" to rscPage)
        val t = track("yure3", "replica", "Someone", 200_000L)
        val bad = Lyrics.Result()
        bad.synced = false
        bad.source = "yure.me"
        for (w in listOf("\$L9" to "J-POP 가사 번역", "\$L9" to "애니메이션", "\$L9" to "유레 매거진"))
            bad.lines.add(Lyrics.Line(-1, 0, w.first, w.second, null))
        val url = "https://www.yure.me/translation/someone-replica"
        assertTrue(LyricsPin.write(ctx, LyricsPin.keyOf(t)!!, LyricsCandidate("yure", url, "replica", "Someone", "", 0L,
            LyricsCandidate.SYNC_NO), bad))
        assertTrue(Lyrics.hasJunkLines(bad))
        val r = fetch(t)!!
        assertTrue(r.lines.joinToString { it.text }, r.lines.none { it.text.startsWith("$") })
        assertTrue("linked onto the synced lyrics", r.synced)
        assertTrue(r.lines.joinToString { it.text + "=" + it.trans }, r.lines.any { it.trans == "노을빛을 기억하고 있어" })
        assertEquals(url, LyricsPin.read(ctx, LyricsPin.keyOf(t))!!.id)
    }

    private fun ddgPage(url: String) = """<html><body><div class="results"><div class="result results_links">
        <h2 class="result__title"><a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=""" +
        java.net.URLEncoder.encode(url, "UTF-8") + """&amp;rut=abc">replica 가사 번역</a></h2></div></div></body></html>"""

    @Test fun theWebSearchFindsAYurePage() {
        // (user 2026-12-02, "웹 검색 가사 기능 자동으로 묶이게 좀 해줘. 유레 강제가 아니라 웹 전체를 대상으로")
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_NAMU, Lyrics.SRC_WEB)
        serve("lrclib.net/api/search" to lrclib("replica"), "html.duckduckgo.com" to ddgPage("https://www.yure.me/translation/someone-replica"),
            "yure.me/translation/someone-replica" to rscPage)
        val r = fetch(track("yure1", "replica", "Someone", 200_000L))
        assertNotNull(r)
        assertEquals("Web · LRCLIB", r!!.source)
        assertEquals("Web", Lyrics.translationSource(r))
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        assertEquals(10000L, r.lines[3].time)
        assertTrue(r.lines.none { it.text.startsWith("$") })
        // (user 2026-12-02, "가사 출처 블로그인데 안보여줌") the page is kept with the lyrics, on disk too
        assertEquals("https://www.yure.me/translation/someone-replica", r.webPage)
        assertEquals(r.webPage, Lyrics.fromJson(Lyrics.toJson("yure1", r))!!.webPage)
        assertEquals("yure.me", LyricsWeb.siteName(r.webPage))
        assertEquals("blog.naver.com/someone_fan", LyricsWeb.siteName("https://m.blog.naver.com/someone_fan/223344"))
        val d = LyricsWeb.diag("yure1")!!
        assertTrue(d, d.startsWith("asked: used (") && d.contains("www.yure.me"))
    }

    @Test fun theLinkButtonTakesAYurePage() {
        serve("yure.me/translation/someone-replica" to dataPage)
        val t = track("yure2", "replica", "Someone", 200_000L)
        assertEquals(LyricsPick.OK, LyricsPick.linkUrl(ctx, t, "https://www.yure.me/translation/someone-replica", null))
        assertEquals("웹 검색 · www.yure.me", LyricsPick.describe(ctx, t))
        val r = fetch(t)!!
        assertEquals("노을빛을 기억하고 있어", r.lines[0].trans)
    }

    // ---- entities (美電球) --------------------------------------------------------------------------------------------

    @Test fun entitiesAreDecodedEvenWhenEscapedTwice() {
        assertEquals("‘정말 부족해’ 희미하게", Lyrics.decodeHtmlEntities("&amp;lsquo;정말 부족해&amp;rsquo; 희미하게"))
        assertEquals("「마지」… A&B <3", Lyrics.decodeHtmlEntities("&#x300C;마지&#12301;&hellip; A&amp;B &lt;3"))
        assertEquals("unknown names stay", "&foo; x", Lyrics.decodeHtmlEntities("&foo; x"))
    }

    @Test fun savedLyricsWithEntitiesAreShownDecoded() {
        only(Lyrics.SRC_LRCLIB)
        serve()
        val saved = Lyrics.Result()
        saved.synced = true
        saved.source = "Namuwiki · LRCLIB"
        saved.lines.add(Lyrics.Line(1000, 0, "「マジタリナイ」かぼそく", "&lsquo;정말 부족해&rsquo; 희미하게 밝혀줘", null))
        saved.lines.add(Lyrics.Line(5000, 0, "この微熱の訳", "이 미열의 이유는", null))
        val dir = java.io.File(ctx.cacheDir, "lyrics_v10")
        dir.mkdirs()
        java.io.File(dir, Lyrics.fileName("bidenkyu")).writeText(Lyrics.toJson("bidenkyu", saved).toString())
        val r = fetch(track("bidenkyu", "美電球", "Vaundy", 200_000L))!!
        assertEquals("‘정말 부족해’ 희미하게 밝혀줘", r.lines[0].trans)
    }
}
