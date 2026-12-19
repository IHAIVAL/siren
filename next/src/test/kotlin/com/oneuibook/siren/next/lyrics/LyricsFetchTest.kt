package com.oneuibook.siren.next.lyrics

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files

/**
 * 3.0.1 (user 12-19 "OCR이 이상하게 가져오는 경우", "나무위키 가사 있는데 못가져올때 있음", "back shot이 OCR에서도, 나무위키도
 * 오류남"): the lyric video search, Namuwiki's article judged by its lyrics, misses only for a real "nothing there".
 * Made-up pages and lines.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsFetchTest {
    private val synced = Lyrics(listOf(
        Line(10_000, 0, "隠さないで教えて your back shot"), Line(14_000, 0, "振り向いたその瞬間"), Line(18_000, 0, "遠ざかる背中を見ていた"),
        Line(22_000, 0, "夜明けまで走り続けて"), Line(26_000, 0, "君の名前を呼んでいる"), Line(30_000, 0, "もう一度だけ笑って"),
    ), true, "LRCLIB", 183_800)

    private fun namuPage(artistWritten: String, lines: List<Triple<String, String, String>>) = """<html><head><title>back shot - 나무위키</title></head><body>
        <p>$artistWritten 의 노래. 작사 작곡 $artistWritten</p>
        <h2>1. 개요</h2><p>애니메이션 오프닝</p>
        <h2>2. 가사</h2><details><summary>[ 가사 보기 ]</summary>
        ${lines.joinToString("") { (a, b, c) -> "$a<br>$b<br>$c<br>" }}
        </details><h2>3. 여담</h2></body></html>"""

    private val backShot = listOf(
        Triple("隠さないで教えて your back shot", "카쿠사나이데 오시에테 your back shot", "숨기지 말고 알려줘 your back shot"),
        Triple("振り向いたその瞬間", "후리무이타 소노 슌칸", "뒤돌아본 그 순간"),
        Triple("遠ざかる背中を見ていた", "토오자카루 세나카오 미테이타", "멀어지는 등을 보고 있었어"),
        Triple("夜明けまで走り続けて", "요아케마데 하시리츠즈케테", "새벽까지 계속 달려서"),
        Triple("君の名前を呼んでいる", "키미노 나마에오 욘데이루", "너의 이름을 부르고 있어"),
        Triple("もう一度だけ笑って", "모오 이치도다케 와랏테", "한 번만 더 웃어줘"),
    )

    private fun namuHttp(pages: Map<String, String>, asked: MutableList<String> = ArrayList()) = LyricsHttp { url, _, _ ->
        asked += url
        val doc = Namuwiki.docOf(url)
        pages[doc]
    }

    /** O1: the reading's search goes out as the desktop page wants it (the app's name without "(Android)"). */
    @Test fun videoSearchAsksForTheDesktopPage() {
        val desktop = "<script>var ytInitialData = " + JSONObject().put("contents", JSONArray()
            .put(JSONObject().put("videoRenderer", JSONObject().put("videoId", "abcdefghijk")
                .put("title", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "YOASOBI - 夜に駆ける [가사/발음/한글 자막]"))))
                .put("lengthText", JSONObject().put("simpleText", "4:21"))))).toString() + ";</script>"
        val uas = ArrayList<String?>()
        val old = VideoOcr.http
        VideoOcr.http = LyricsHttp { url, h, _ ->
            assertTrue(url.startsWith("https://www.youtube.com/results?search_query="))
            uas += h["User-Agent"]
            // (a phone's UA gets m.youtube.com's page, no videoRenderer)
            if (h["User-Agent"] == "SirenNext") desktop else "<html>m.youtube.com</html>"
        }
        try {
            val p = VideoOcr.probeSearch()
            assertEquals(listOf<String?>("SirenNext"), uas)
            assertEquals("PASS", p.status)
            assertEquals(1, YouTube.parseSearch(YouTube.searchPage(VideoOcr.http, "x")).size)
        } finally { VideoOcr.http = old }
    }

    /** O1: the misses written while the search found nothing go once, then misses are kept again. */
    @Test fun searchMissesGoOnce() {
        val d = Files.createTempDirectory("ocr").toFile()
        java.io.File(d, "spotify_1.miss").writeText("")
        java.io.File(d, "spotify_1.json").writeText("{}")
        VideoOcr.dropSearchMisses(d)
        assertFalse(java.io.File(d, "spotify_1.miss").exists())
        assertTrue("lines read are kept", java.io.File(d, "spotify_1.json").exists())
        java.io.File(d, "spotify_2.miss").writeText("")
        VideoOcr.dropSearchMisses(d)
        assertTrue("a miss written after it stays", java.io.File(d, "spotify_2.miss").exists())
        d.deleteRecursively()
    }

    /**
     * N1 (back shot): Spotify spells the artist 音田 雅則, the article writes 오토다 마사노리; with synced lyrics the
     * article is taken by its lines.
     */
    @Test fun namuwikiArticleTakenByItsLyricsNotTheArtistsSpelling() {
        val q = LyricsQuery("音田 雅則", "back shot", "", 183_800)
        val http = namuHttp(mapOf("back shot" to namuPage("오토다 마사노리", backShot)))
        val r = NamuFill(Namuwiki(http, null)).fill(q, synced, wantKo = true)
        assertNotNull(r)
        assertEquals("숨기지 말고 알려줘 your back shot", r!!.lines[0].trans)
        assertTrue(r.source.startsWith("Namuwiki"))
        assertTrue(Fill.share(r) >= 0.99f)
    }

    /** N1: an article of the same name whose lines are another song's is not taken, and the next candidate is read. */
    @Test fun sameNameArticleWithOtherLyricsIsPassedOver() {
        val other = listOf(
            Triple("全然違う歌の言葉", "젠젠 치가우 우타노 코토바", "전혀 다른 노래의 말"), Triple("雨が降る街角で", "아메가 후루 마치카도데", "비가 내리는 길모퉁이에서"),
            Triple("ひとりきりの部屋", "히토리키리노 헤야", "혼자뿐인 방"), Triple("カーテンを閉めて", "카텐오 시메테", "커튼을 닫고"),
        )
        val q = LyricsQuery("音田 雅則", "back shot", "", 183_800)
        val asked = ArrayList<String>()
        val http = namuHttp(mapOf("back shot" to namuPage("다른 가수", other), "back shot(노래)" to namuPage("오토다 마사노리", backShot)), asked)
        val r = NamuFill(Namuwiki(http, null)).fill(q, synced, wantKo = true)
        assertNotNull("the next candidate's article", r)
        assertEquals("뒤돌아본 그 순간", r!!.lines[1].trans)
        // only another song's article: nothing, and why
        val only = namuHttp(mapOf("back shot" to namuPage("다른 가수", other)))
        val dir = Files.createTempDirectory("miss").toFile()
        val fill = Fill(listOf(NamuFill(Namuwiki(only, null))), Misses(java.io.File(dir, "m.json")))
        val got = fill.run(q, synced, wantKo = true, key = "bs1")
        assertFalse(got!!.hasTrans)
        val step = LyricsTrail.of("bs1")!!.single { it.source == "namu" }
        assertEquals(LyricsTrail.What.NONE, step.what)
        assertTrue(step.detail, step.detail!!.contains("did not fit") || step.detail!!.contains("not this song"))
        dir.deleteRecursively()
    }

    /** N1 with no synced lyrics: the artist's name is still looked for, spaces and marks left out. */
    @Test fun artistNameComparedWithoutSpaces() {
        assertTrue(Namuwiki.namesArtist("<p>音田雅則의 노래</p>", "音田 雅則"))
        assertFalse(Namuwiki.namesArtist("<p>오토다 마사노리의 노래</p>", "音田 雅則"))
        assertTrue(Namuwiki.namesArtist("<p>YOASOBI</p>", "yoasobi"))
    }

    /** N3: a bot check (or no answer) is not remembered as "none": the next lookup asks again. A real miss is remembered. */
    @Test fun aBotCheckIsNotRememberedAsNone() {
        val dir = Files.createTempDirectory("miss").toFile()
        val misses = Misses(java.io.File(dir, "m.json"))
        val q = LyricsQuery("音田 雅則", "back shot", "", 183_800)
        var calls = 0
        val bot = LyricsHttp { _, _, _ -> calls++; "<html><head><title>Just a moment...</title></head><body>checking</body></html>" }
        val fill = Fill(listOf(NamuFill(Namuwiki(bot, null))), misses)
        fill.run(q, synced, wantKo = true, key = "bs2")
        val first = calls
        assertTrue(first > 0)
        fill.run(q, synced, wantKo = true, key = "bs2")
        assertTrue("asked again", calls > first)
        assertEquals("bot check", LyricsTrail.of("bs2")!!.last { it.source == "namu" }.detail!!.substringAfter(": "))
        // a source that threw (no answer) is not remembered either
        var thrown = 0
        val failing = object : FillSource { override val id = "web"; override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? { thrown++; throw java.io.IOException("timeout") } }
        val f2 = Fill(listOf(failing), misses)
        f2.run(q, synced, wantKo = true, key = "bs3"); f2.run(q, synced, wantKo = true, key = "bs3")
        assertEquals(2, thrown)
        // no such article (404 on every name): remembered
        var asked404 = 0
        val none = LyricsHttp { _, _, _ -> asked404++; null }
        val f3 = Fill(listOf(NamuFill(Namuwiki(none, null))), misses)
        f3.run(q, synced, wantKo = true, key = "bs4")
        val n = asked404
        f3.run(q, synced, wantKo = true, key = "bs4")
        assertEquals("not asked again within three days", n, asked404)
        assertEquals(LyricsTrail.What.SKIPPED, LyricsTrail.of("bs4")!!.last().what)
        dir.deleteRecursively()
    }

    /** N3: the misses written before 3.0.1 for Namuwiki and the web's Korean lines go once; others stay. */
    @Test fun oldNamuwikiMissesGoOnce() {
        val dir = Files.createTempDirectory("miss").toFile()
        val f = java.io.File(dir, "m.json")
        Misses(f).apply { miss("s1", "namu:ko"); miss("s1", "namu:plain"); miss("s1", "web:ko"); miss("s1", "genius:ko") }
        val misses = Misses(f)
        misses.dropBefore301()
        assertFalse(misses.isMiss("s1", "namu:ko")); assertFalse(misses.isMiss("s1", "namu:plain")); assertFalse(misses.isMiss("s1", "web:ko"))
        assertTrue(misses.isMiss("s1", "genius:ko"))
        // once: a miss written now stays at the next start
        misses.miss("s1", "namu:ko")
        Misses(f).dropBefore301()
        assertTrue(Misses(f).isMiss("s1", "namu:ko"))
        // the app's own fill drops them at its start
        Misses(f).miss("s2", "web:ko")
        java.io.File(dir, "m2.json").writeText(f.readText().replace("dropped-3.0.1", "x"))
        Fill.default(LyricsHttp { _, _, _ -> null }, java.io.File(dir, "m2.json"))
        assertFalse(Misses(java.io.File(dir, "m2.json")).isMiss("s2", "web:ko"))
        dir.deleteRecursively()
    }

    /** N5: an article with a TV ver. and a Full ver. foldout: the one that covers the synced lines (Full). */
    @Test fun ofSeveralFoldoutsTheOneCoveringTheLyrics() {
        val tv = backShot.take(2)
        val html = """<html><head><title>back shot - 나무위키</title></head><body>작사 작곡
            <h2>1. 개요</h2><p>노래</p>
            <h2>2. 가사</h2>
            <details><summary>[ TV ver. 가사 ]</summary>${tv.joinToString("") { (a, b, c) -> "$a<br>$b<br>$c<br>" }}${tv.joinToString("") { (a, b, c) -> "$a<br>$b<br>$c<br>" }}</details>
            <details><summary>[ Full ver. 가사 ]</summary>${backShot.joinToString("") { (a, b, c) -> "$a<br>$b<br>$c<br>" }}</details>
            <h2>3. 여담</h2></body></html>"""
        val m = Namuwiki.parse(html, "back shot")
        assertEquals(2, m.options.size)
        val r = NamuFill(Namuwiki(namuHttp(mapOf("back shot" to html)), null)).fill(LyricsQuery("音田 雅則", "back shot", "", 183_800), synced, true)!!
        assertEquals("한 번만 더 웃어줘", r.lines.last().trans)
    }

    /**
     * N6: "[Intro]" marks and English lines the article leaves untranslated don't make a Japanese song's article read as
     * a Korean song's; a romaji line under the Japanese one is its sound.
     */
    @Test fun partMarksAndUntranslatedEnglishKeepTheTranslationLayout() {
        val lines = listOf("[Intro]", "your back shot", "your back shot", "[Verse 1]") +
            backShot.take(4).flatMap { (a, b, c) -> listOf(a, b, c) } + listOf("[Chorus]", "Hey, hey, hey", "oh yeah") +
            backShot.drop(4).flatMap { (a, b, c) -> listOf(a, b, c) }
        assertTrue(Namuwiki.isTranslationLayout(lines))
        val p = Pairs.fromSequential(lines)
        assertEquals("숨기지 말고 알려줘 your back shot", p.first { it.orig.startsWith("隠さない") }.ko)
        assertTrue(p.none { it.orig.startsWith("[") })
        // romaji under each line
        val romaji = listOf("振り向いたその瞬間", "furimuita sono shunkan", "뒤돌아본 그 순간", "遠ざかる背中を見ていた", "tōzakaru senaka o miteita", "멀어지는 등을 보고 있었어",
            "夜明けまで走り続けて", "yoake made hashiri tsuzukete", "새벽까지 계속 달려서", "君の名前を呼んでいる", "kimi no namae o yonde iru", "너의 이름을 부르고 있어")
        assertTrue(Namuwiki.isTranslationLayout(romaji))
        val rp = Pairs.fromSequential(romaji)
        assertEquals(4, rp.size)
        assertEquals(PageLine("振り向いたその瞬間", "뒤돌아본 그 순간", "furimuita sono shunkan"), rp[0])
        assertFalse(Pairs.isRomajiLine("your back shot"))
        assertTrue(Pairs.isMetaLine("[Verse 1]"))
        // a Korean song with English lines is still not read as translations
        assertFalse(Namuwiki.isTranslationLayout(listOf("Baby I love you", "너를 처음 본 순간", "가슴이 뛰었어", "숨이 멎을 것 같아", "oh my love", "멈출 수 없는 마음",
            "너에게 달려가", "하루 종일 네 생각", "every day", "매일 너를 생각해", "잠들 수 없는 밤", "창밖을 바라봐", "you and me")))
    }

    /** N4: the article a search finds named otherwise (the anime's music article) is read at the song's part, by its lyrics. */
    @Test fun anArticleNamedOtherwiseIsReadAtTheSongsPart() {
        val album = """<html><head><title>황천의 츠가이/음악 - 나무위키</title></head><body>
            <h2>1. 개요</h2><p>애니메이션의 음악</p>
            <h2>2. 오프닝</h2><h3>2.1. 아무개</h3><details><summary>[ 가사 ]</summary>全然違う歌<br>젠젠 치가우 우타<br>전혀 다른 노래<br></details>
            <h3>2.2. back shot</h3><p>작사 작곡 오토다 마사노리</p>
            <details><summary>[ 가사 ]</summary>${backShot.joinToString("") { (a, b, c) -> "$a<br>$b<br>$c<br>" }}</details>
            <h2>3. 엔딩</h2></body></html>"""
        val http = LyricsHttp { url, _, _ ->
            when {
                url.contains("search.naver.com") -> """<a href="https://namu.wiki/w/%ED%99%A9%EC%B2%9C%EC%9D%98%20%EC%B8%A0%EA%B0%80%EC%9D%B4/%EC%9D%8C%EC%95%85">x</a>"""
                Namuwiki.docOf(url) == "황천의 츠가이/음악" -> album
                else -> null
            }
        }
        val r = NamuFill(Namuwiki(http, WebSearch(http))).fill(LyricsQuery("音田 雅則", "back shot", "", 183_800), synced, true)
        assertNotNull(r)
        assertEquals("뒤돌아본 그 순간", r!!.lines[1].trans)
    }

    /** N7: plain (unsynced) lyrics get the article's Korean lines too, when a quarter of their lines match. */
    @Test fun plainLyricsGetTheArticlesLines() {
        val plain = synced.copy(lines = synced.lines.map { it.copy(startMs = -1) }, synced = false)
        val r = NamuFill(Namuwiki(namuHttp(mapOf("back shot" to namuPage("오토다 마사노리", backShot))), null))
            .fill(LyricsQuery("音田 雅則", "back shot", "", 183_800), plain, true)
        assertNotNull(r)
        assertEquals("새벽까지 계속 달려서", r!!.lines[3].trans)
    }
}
