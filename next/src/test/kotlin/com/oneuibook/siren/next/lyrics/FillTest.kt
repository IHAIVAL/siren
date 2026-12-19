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

    /**
     * b84 (user 12-12 "레플리카는 앞에 안붙고 뒤만 붙음", Vaundy replica on yure.me): lines the page leaves untranslated
     * (English) don't cut the lyrics in two, so the first part is read too; a footnote's line and marks are left out.
     */
    @Test fun untranslatedLinesDontCutThePage() {
        val page = """
            <html><body><h1>모방과 진실의 경계에서</h1>
            <p>描き溜めた</p><p>에가키타메타</p><p>그려 모아뒀어</p><p>but something refused</p>
            <p>これは前にも使った言葉</p><p>코레와 마에니모 츠캇타 코토바</p><p>이건 예전에도 썼던 말</p>
            <p>嘘を綴った言葉だらけ</p><p>우소오 츠즛타 코토바다라케</p><p>거짓을 엮어낸 말투성이야[1]</p>
            <p>Hey Space Oddity.</p><p>Hey answer me.</p><p>Why ignore me.</p><p>Oh… Look at that.</p><p>What a terrible news</p><p>“That's a replica.”</p>
            <p>けれども</p><p>케레도모</p><p>그렇지만</p>
            <p>「嘘じゃない」と言う</p><p>“우소쟈나이” 토 이우</p><p>‘거짓이 아니야’라고 말해</p>
            <p>僕もそう</p><p>보쿠모 소-</p><p>나도 그래</p>
            <p>「嘘じゃない」と思う</p><p>“우소쟈나이” 토 오모우</p><p>‘거짓이 아니야’라고 생각해</p>
            <div>[1] 거짓말로 가득하다는 뜻</div></body></html>
        """.trimIndent()
        val pairs = WebPage.pagePairs(page)
        assertEquals(listOf("描き溜めた", "これは前にも使った言葉", "嘘を綴った言葉だらけ", "けれども", "「嘘じゃない」と言う", "僕もそう", "「嘘じゃない」と思う"), pairs.map { it.orig })
        assertEquals("그려 모아뒀어", pairs[0].ko)
        assertEquals("거짓을 엮어낸 말투성이야", pairs[2].ko)
    }

    @Test
    fun blogLinesFoundWhateverTheLineBreaks() {
        val pairs = WebPage.pagePairs(blog)
        assertEquals(6, pairs.size)
        assertEquals(PageLine("夜に駆ける", "밤을 달리는", "요루니 카케루"), pairs[0])
        val r = Pairs.retime(synced, pairs, wantKo = true, keepMissing = Pairs.Keep.NONE)!!
        // the page's lines on the synced times, translations and pronunciations with them
        assertEquals("夜に駆ける", r.lines[0].text)
        assertEquals(10_000, r.lines[0].startMs)
        assertEquals("밤을 달리는", r.lines[0].trans)
        assertTrue(r.lines.first { it.text == "二人だけの空" }.startMs == 22_000L)
        assertTrue(r.lines.all { it.trans != null })
    }

    /**
     * 0.0.15 frame report 4 (裸の勇者 on yure.me, 「力が伴う」 left out): a page line the synced text lacks, between found
     * lines, stays on a time between its neighbours; the page's head and foot not found are still left out; a blog keeps
     * such a line only in kana or kanji.
     */
    @Test
    fun aLineTheSyncedTextLacksBetweenFoundOnesStays() {
        val page = listOf(
            PageLine("오늘의 번역 노래입니다", "", null),
            PageLine("夜に駆ける", "밤을 달리는"), PageLine("君の声", "너의 목소리"),
            PageLine("力が伴う", "힘이 따라오고"),
            PageLine("さよなら だけど", "안녕 그렇지만"), PageLine("沈むように", "가라앉듯이"), PageLine("溶けてゆくように", "녹아가듯이"),
            PageLine("Share this post", "공유하기"),
        )
        val r = Pairs.retime(synced, page, wantKo = true, keepMissing = Pairs.Keep.BETWEEN)!!
        val kept = r.lines.firstOrNull { it.text == "力が伴う" }
        assertNotNull("the line between found ones stays", kept)
        val before = r.lines.first { it.text == "君の声" }.startMs
        val after = r.lines.first { it.text == "さよなら だけど" }.startMs
        assertTrue("on a time between its neighbours: $before < ${kept!!.startMs} < $after", kept.startMs in (before + 1) until after)
        assertEquals("its translation with it", "힘이 따라오고", kept.trans)
        assertTrue("the page's head is left out", r.lines.none { it.text.startsWith("오늘의") })
        assertTrue("the page's foot is left out", r.lines.none { it.text.startsWith("Share") })
        // (a blog: only a line in kana or kanji is the song's)
        val blogPage = page.toMutableList().also { it[3] = PageLine("Thanks for reading", "읽어 주셔서 감사") }
        val b = Pairs.retime(synced, blogPage, wantKo = true, keepMissing = Pairs.Keep.BETWEEN_LYRIC)!!
        assertTrue("a blog's Latin line between found ones is left out", b.lines.none { it.text.startsWith("Thanks") })
        assertNotNull(Pairs.retime(synced, page, wantKo = true, keepMissing = Pairs.Keep.BETWEEN_LYRIC)!!.lines.firstOrNull { it.text == "力が伴う" })
        // (more than two in a row: not the song's)
        val long = page.toMutableList().also { it.addAll(4, listOf(PageLine("広告です", "광고"), PageLine("広告です二", "광고2"))) }
        assertTrue(Pairs.retime(synced, long, wantKo = true, keepMissing = Pairs.Keep.BETWEEN)!!.lines.none { it.text == "力が伴う" })
    }

    /**
     * b105 (user 12-13 NEO JAPAN "여기 누락": the list ended at ディストピア, NetEase + a Naver blog, data the cloud can't
     * reach): each page-on-synced pass is described for the self test: the synced lines' end, the page's, the page
     * lines left out, the result's end.
     */
    @Test
    fun eachRetimeIsDescribedForTheSelfTest() {
        Pairs.Log.clear()
        val page = listOf(
            PageLine("오늘의 번역 노래입니다", "", null),
            PageLine("夜に駆ける", "밤을 달리는"), PageLine("君の声", "너의 목소리"),
            PageLine("さよなら だけど", "안녕 그렇지만"), PageLine("沈むように", "가라앉듯이"), PageLine("溶けてゆくように", "녹아가듯이"),
            PageLine("Share this post", "공유하기"),
        )
        val r = Pairs.retime(synced, page, wantKo = true, keepMissing = Pairs.Keep.BETWEEN)!!
        val log = Pairs.Log.text()
        assertTrue(log, log.startsWith("retime "))
        assertTrue("the synced lines' count: $log", log.contains("synced ${synced.lines.size} lines"))
        assertTrue("the synced lyrics' last line: $log", log.contains(synced.lines.last().text.take(40)))
        assertTrue("the page's count: $log", log.contains("page ${page.size} lines"))
        assertTrue("the page lines left out, by number: $log", log.contains("page lines left out 2: #0 오늘의") && log.contains("#6 Share this post"))
        assertTrue("the result's end: $log", log.contains("result ${r.lines.size} lines") && log.contains(r.lines.last().text.take(40)))
        repeat(6) { Pairs.retime(synced, page, wantKo = true, keepMissing = Pairs.Keep.BETWEEN) }
        assertEquals("only the last few kept", 4, Pairs.Log.text().lines().count { it.startsWith("retime ") })
        Pairs.Log.clear()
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
        val fetched = java.util.Collections.synchronizedList(ArrayList<String>())
        val http = LyricsHttp { url, _, _ -> fetched += url; if (url.contains("tistory")) blog else null }
        val web = WebSearch(http) { searches += it; listOf("https://m.blog.naver.com/someone/1", "https://lyric.tistory.com/12", "https://example.com/yoasobi") }
        val found = Found(web)
        val q = LyricsQuery("YOASOBI", "夜に駆ける", "", 180_000)
        val t = WebFill(http, found, WebFill.TISTORY).fill(q, synced, true)
        assertEquals(listOf("https://lyric.tistory.com/12"), fetched)
        assertNotNull(t); assertTrue(t!!.source.startsWith("Tistory"))
        fetched.clear()
        assertNull(WebFill(http, found, WebFill.OTHERS).fill(q, synced, true))
        // pages are fetched three at once (2.0.1 Q4), so the order the requests start in is not fixed; the order they are
        // used in is Pages.inOrder's
        assertEquals(setOf("https://m.blog.naver.com/someone/1", "https://example.com/yoasobi"), fetched.filter { !it.contains("tistory") }.toSet())
        assertTrue("no Tistory post read twice", fetched.none { it.contains("tistory") })
        assertEquals("each query searched once for both turns", searches.distinct(), searches)
        // (b84, user 12-12 "걍 웹 최상단. 근데 읽기쉬운 순으로": changed on purpose, the web's pages are one turn, first)
        // (user 12-20 "웹 출처에 벅스 지우라니까": no Bugs)
        assertEquals(listOf("web", "namu", "youtube", "genius"), Fill.default(http, java.io.File.createTempFile("miss", ".json")).let { f ->
            val l = Fill::class.java.getDeclaredField("sources").apply { isAccessible = true }.get(f) as List<*>
            l.map { (it as FillSource).id }.take(4)
        })
    }

    /**
     * b84 (user 12-12 "가사 출처우선도 재조정", "걍 웹 최상단. 근데 읽기쉬운 순으로"): the search's top pages of any kind
     * are read in its order and the one whose Korean lines cover the most is taken; a page that covers nearly all ends
     * the reading.
     */
    @Test
    fun theWebsTopPagesTheEasiestToReadTaken() {
        val half = """<html><body>
            <p>夜に駆ける 君の声</p><p>요루니 카케루 키미노 코에</p><p>밤을 달리는 너의 목소리</p>
            <p>さよなら だけど</p><p>사요나라 다케도</p><p>안녕 하지만</p>
            <p>二人だけの空</p><p>후타리다케노 소라</p><p>둘만의 하늘</p></body></html>"""
        // pages are read three at once: each call gets its own list, so a page still being read when the first call
        // stops can't land in the second call's list
        fun reader(into: MutableList<String>) = LyricsHttp { url, _, _ -> into += url; when {
            url.contains("naver") -> half
            url.contains("tistory") -> blog
            else -> null
        } }
        val fetched = java.util.Collections.synchronizedList(ArrayList<String>())
        val http = reader(fetched)
        val web = WebSearch(http) { listOf("https://m.blog.naver.com/someone/1", "https://lyric.tistory.com/12", "https://example.com/yoasobi", "https://other.tistory.com/3") }
        val q = LyricsQuery("YOASOBI", "夜に駆ける", "", 180_000)
        val r = WebTop(http, Found(web), web).fill(q, synced, true)!!
        assertEquals("the Tistory post covers every line, the blog above it only some", "https://lyric.tistory.com/12", r.page)
        assertTrue(r.lines.all { !it.trans.isNullOrEmpty() })
        assertTrue("the page above it was read too", "https://m.blog.naver.com/someone/1" in fetched)
        // switched off in Settings: Tistory's pages are not read
        val fetched2 = java.util.Collections.synchronizedList(ArrayList<String>())
        val noTistory = WebTop(reader(fetched2), Found(web), web).only(setOf("yure", "web")).fill(q, synced, true)!!
        assertTrue(fetched2.none { it.contains("tistory") })
        assertEquals("https://m.blog.naver.com/someone/1", noTistory.page)
    }

    /**
     * User 12-20 "웹 출처에 벅스 지우라니까": Bugs is asked nowhere: not in the built-in fill order, not from an order saved
     * with it, not as a fill source.
     */
    @Test
    fun bugsIsNoLongerASource() {
        val ids = Fill.default(LyricsHttp { _, _, _ -> null }, java.io.File.createTempFile("miss", ".json")).let { f ->
            (Fill::class.java.getDeclaredField("sources").apply { isAccessible = true }.get(f) as List<*>).map { (it as FillSource).id }
        }
        assertTrue(ids.toString(), "bugs" !in ids)
        assertTrue("bugs" !in com.oneuibook.siren.next.settings.LyricsPrefs.FILL)
        assertTrue("bugs" !in com.oneuibook.siren.next.settings.LyricsPrefs.SYNC)
        val prefs = org.robolectric.RuntimeEnvironment.getApplication()
            .getSharedPreferences("bugs_gone", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString(com.oneuibook.siren.next.settings.LyricsPrefs.ORDER_FILL, "bugs,web,namu,youtube,genius").putBoolean("lyr_src_bugs", true).apply()
        val l = com.oneuibook.siren.next.settings.LyricsPrefs(prefs) { true }
        assertTrue("bugs" !in l.order(false))
        assertTrue("bugs" !in l.rows(false))
        assertTrue("bugs" !in l.asked(false))
        // the order Fill.run gets: an id it has no source for is skipped, so nothing named Bugs is in the trail
        val r = Fill.default(LyricsHttp { _, _, _ -> null }, java.io.File.createTempFile("miss", ".json"))
            .run(LyricsQuery("YOASOBI", "Yoru ni Kakeru", "", 180_000), synced, wantKo = true, key = "nobugs", ids = listOf("bugs"))
        assertEquals(synced, r)
        assertTrue(LyricsTrail.of("nobugs").orEmpty().none { it.source == "bugs" })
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

    /**
     * (user 12-07, "가중치는 성능 먹으니 단순하게"): the first source whose Korean lines cover 60 % of the lines is taken;
     * one that covers less is kept as the best so far and the next one is asked on the lyrics as they were.
     */
    @Test
    fun theFirstSourceCoveringSixtyPercentIsTakenElseTheBest() {
        val q = LyricsQuery("YOASOBI", "Yoru ni Kakeru", "", 180_000)
        fun some(n: Int) = { b: Lyrics? -> b!!.copy(lines = b.lines.mapIndexed { i, l -> if (i < n) l.copy(trans = "번역$i") else l }) }
        val yure = Src("yure", some(2))            // 2 of 5: too few
        val tistory = Src("tistory") { b -> assertTrue("asked on the lyrics as they were", b!!.lines.none { it.trans != null }); some(3)(b) }
        val namu = Src("namu") { error("not asked once 60 % is covered") }
        val r = Fill(listOf(yure, tistory, namu)).run(q, synced, wantKo = true, key = "k60")!!
        assertEquals(3, r.lines.count { it.trans != null })
        assertEquals(0.6f, Fill.share(r), 0.001f)
        assertEquals(listOf("yure" to LyricsTrail.What.OTHER, "tistory" to LyricsTrail.What.USED), LyricsTrail.of("k60")!!.map { it.source to it.what })
        // none covers enough: the one that covered the most
        val a = Src("a", some(1)); val b = Src("b", some(2)); val c = Src("c") { null }
        val best = Fill(listOf(a, b, c)).run(q, synced, wantKo = true, key = "kbest")!!
        assertEquals(2, best.lines.count { it.trans != null })
        assertEquals(1, c.asked)
        assertEquals(LyricsTrail.What.USED, LyricsTrail.of("kbest")!!.first { it.source == "b" }.what)
    }

    /** yure.me (user 12-07): its pages from the song's search first; a foreign song without Korean lines searches the site. */
    @Test
    fun yureMePagesFirstAndItsOwnSearchOnlyWhenNeeded() {
        val page = """<html><body>
            <p>夜に駆ける 君の声</p><p>요루니 카케루 키미노 코에</p><p>밤을 달리는 너의 목소리</p>
            <p>さよなら だけど</p><p>사요나라 다케도</p><p>안녕 하지만</p>
            <p>沈むように 溶けてゆくように</p><p>시즈무요오니 토케테 유쿠요오니</p><p>가라앉듯이 녹아가듯이</p>
            <p>二人だけの空</p><p>후타리다케노 소라</p><p>둘만의 하늘</p>
            <p>広がる夜に</p><p>히로가루 요루니</p><p>펼쳐지는 밤에</p></body></html>"""
        val fetched = ArrayList<String>(); val searches = ArrayList<String>()
        val http = LyricsHttp { url, _, _ -> fetched += url; if (url.contains("yure.me")) page else null }
        var results = listOf("https://lyric.tistory.com/12")
        val web = WebSearch(http) { searches += it; results }
        val q = LyricsQuery("YOASOBI", "夜に駆ける", "", 180_000)
        // not in the song's search: one site search, as the song is Japanese and has no Korean lines yet
        results = listOf("https://lyric.tistory.com/12")
        val y = YureFill(http, Found(web), web)
        assertNull(y.fill(q, synced, true))
        assertTrue(searches.any { it.startsWith("site:yure.me") })
        // in the song's search: read, no site search
        searches.clear(); fetched.clear()
        results = listOf("https://yure.me/song/yoasobi-yoru-ni-kakeru", "https://lyric.tistory.com/12")
        val r = YureFill(http, Found(web), web).fill(q, synced, true)!!
        assertTrue(r.source.startsWith("yure.me"))
        assertEquals("yure.me", LyricsInfo.translationSource(r))
        assertTrue(r.lines.all { !it.trans.isNullOrEmpty() })
        assertTrue(searches.none { it.startsWith("site:yure.me") })
        // the other web turn leaves yure.me's pages to it
        fetched.clear()
        WebFill(http, Found(web), WebFill.OTHERS).fill(q, synced, true)
        assertTrue(fetched.none { it.contains("yure.me") })
        // a song that already has Korean lines: no site search
        searches.clear(); results = emptyList()
        assertNull(YureFill(http, Found(web), web).fill(q, synced.copy(lines = synced.lines.map { it.copy(trans = "x") }), true))
        assertTrue(searches.none { it.startsWith("site:yure.me") })
    }

    @Test
    fun theSourceLineNamesTheLyricsAndTheirTranslation() {
        val ko = { s: String -> "가사 $s" }; val tr = { s: String -> "번역 $s" }
        val withTrans = synced.copy(lines = synced.lines.map { it.copy(trans = "번역") })
        assertEquals("가사 NetEase", LyricsInfo.sourceLine(synced, ko, tr))
        assertEquals("가사 LRCLIB · 번역 Namuwiki", LyricsInfo.sourceLine(withTrans.copy(source = "Namuwiki · LRCLIB"), ko, tr))
        assertEquals("가사 LRCLIB · 번역 lyric.tistory.com", LyricsInfo.sourceLine(withTrans.copy(source = "Tistory · LRCLIB", page = "https://lyric.tistory.com/12"), ko, tr))
        assertEquals("가사 LRCLIB · 번역 Namuwiki + DeepL", LyricsInfo.sourceLine(withTrans.copy(source = "Namuwiki · LRCLIB", transBy = "DeepL"), ko, tr))
        assertEquals("가사 blog.naver.com/someone", LyricsInfo.sourceLine(synced.copy(source = "Web", page = "https://m.blog.naver.com/someone/1"), ko, tr))
        assertNull(LyricsInfo.sourceLine(synced.copy(source = ""), ko, tr))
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
