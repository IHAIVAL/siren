package com.oneuibook.siren.next.lyrics

import org.json.JSONArray
import org.json.JSONObject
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
import java.io.File
import java.net.URLEncoder
import java.nio.file.Files

/** P4 4.2 (old LyricsGeniusTest's title cases): a Latin Spotify title, a Japanese Namuwiki article (Ado "Ibara"). */
@RunWith(RobolectricTestRunner::class)
class LyricsTitleTest {
    private lateinit var dir: File

    @Before fun setUp() {
        dir = Files.createTempDirectory("titles").toFile()
        LyricsTitle.file = File(dir, LyricsTitle.FILE)
        LyricsTitle.reload()
    }

    @After fun tearDown() {
        LyricsTitle.clear()
        LyricsTitle.file = null
        LyricsTitle.lookup = null
        LyricsTitle.now = System::currentTimeMillis
        LyricsTitle.reload()
        dir.deleteRecursively()
    }

    private fun c(title: String, artist: String, dur: Long) = LyricsCand("netease", "1", title, artist, dur)

    private fun geniusSearch(vararg hits: JSONObject): String =
        JSONObject().put("response", JSONObject().put("sections", JSONArray().put(JSONObject().put("hits", JSONArray().apply { hits.forEach { put(it) } })))).toString()

    private fun hit(id: Long, title: String, artist: String, path: String) = JSONObject().put("type", "song").put("result",
        JSONObject().put("id", id).put("title", title).put("artist_names", artist).put("url", "https://genius.com/$path")
            .put("primary_artist", JSONObject().put("name", artist)))

    @Test fun latinTitlesReadLikeTheirKana() {
        assertTrue(LyricsTitle.isLatinOnly("Ibara"))
        assertFalse(LyricsTitle.isLatinOnly("イバラ"))
        assertTrue(LyricsTitle.readsSame("Ibara", "イバラ"))
        assertFalse(LyricsTitle.readsSame("Ibara", "イバラギ"))
        assertFalse("kanji can't be read", LyricsTitle.readsSame("Ibara", "茨"))
    }

    @Test fun ownScriptTitleNeedsTheSameArtistAndTheSameReadingOrLength() {
        assertEquals("イバラ", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("ハナタバ", "Ado", 150_000L), c("イバラ", "Ado", 0L))))
        assertEquals("kanji title by length", "茨の道", LyricsTitle.pick("Ibara no Michi", "Ado", 200_000L, listOf(c("茨の道", "Ado", 201_500L))))
        assertNull("another artist", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("イバラ", "Someone", 200_000L))))
        assertNull("another length, another reading", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("唱", "Ado", 189_000L))))
        assertNull("a Latin hit is no help", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("Ibara", "Ado", 200_000L))))
    }

    @Test fun geniusGivesTheTitleInBrackets() {
        val hits = Genius.parseSearch(geniusSearch(
            hit(1, "Ado - イバラ (Ibara) (한국어 번역)", "Genius Korean Translations (한국어 번역)", "Genius-korean-ado-ibara"),
            hit(2, "唱 (Show)", "Ado", "Ado-show-lyrics"),
            hit(3, "イバラ (Ibara)", "Ado", "Ado-ibara-lyrics")))
        assertEquals("イバラ", LyricsTitle.originalTitleIn("Ado", "Ibara", hits))
        assertEquals("唱", LyricsTitle.originalTitleIn("Ado", "Show", hits))
        assertNull(LyricsTitle.originalTitleIn("Someone", "Ibara", hits))
    }

    @Test fun noneIsRememberedForTwoWeeksThenAskedAgain() {
        var t = 1_000_000L
        LyricsTitle.now = { t }
        var asked = 0
        val http = LyricsHttp { url, _, _ -> if ("music.163.com" in url) { asked++; """{"result":{"songs":[]},"code":200}""" } else null }
        LyricsTitle.lookup = LyricsTitle.Lookup(null, { false }, NetEase(http), null)
        assertNull(LyricsTitle.resolve("s1", "Ibara", "Ado", 200_000L))
        assertEquals("", LyricsTitle.cached("s1"))
        val n = asked
        assertNull(LyricsTitle.resolve("s1", "Ibara", "Ado", 200_000L))
        assertEquals("not asked again", n, asked)
        t += LyricsTitle.NONE_TTL_MS + 1
        assertNull(LyricsTitle.cached("s1"))
        LyricsTitle.resolve("s1", "Ibara", "Ado", 200_000L)
        assertTrue(asked > n)
        assertNull("a non-Latin title is never looked up", LyricsTitle.resolve("s2", "イバラ", "Ado", 200_000L))
    }

    @Test fun namuwikiIsAskedByTheJapaneseTitle() {
        val article = """<html><head><title>イバラ(Ado) - 나무위키</title></head><body>
            <h1>イバラ(Ado)</h1><h2><a>1.</a> 개요</h2><div>Ado의 싱글. 작사 작곡 누군가. 발매 2026년.</div>
            <h2><a>2.</a> <span id="가사">가사</span></h2>
            <div><table><tbody><tr><td><div>
              棘の道を行く<br>이바라노 미치오 유쿠<br>가시밭길을 걸어가<br><br>
              声を枯らしても<br>코에오 카라시테모<br>목이 쉬어도<br><br>
              夜が明けるまで<br>요루가 아케루마데<br>밤이 밝을 때까지<br><br>
              歌い続ける<br>우타이츠즈케루<br>계속 노래해<br>
            </div></td></tr></tbody></table></div></body></html>"""
        val asked = ArrayList<String>()
        val doc = "https://namu.wiki/w/" + URLEncoder.encode("イバラ(Ado)", "UTF-8").replace("+", "%20")
        val http = LyricsHttp { url, _, _ ->
            asked += url
            when {
                url.startsWith("https://music.163.com/api/search/get/web") ->
                    """{"result":{"songs":[{"id":7,"name":"イバラ","duration":200000,"artists":[{"name":"Ado"}],"album":{"name":"x"}}]},"code":200}"""
                url == doc -> article
                else -> null
            }
        }
        LyricsTitle.lookup = LyricsTitle.Lookup(null, { false }, NetEase(http), null)
        val q = LyricsQuery("Ado", "Ibara", "", 200_000L, key = "ibara1")
        val r = NamuFill(Namuwiki(http, null)).fill(q, null, wantKo = true)
        assertNotNull(r)
        assertEquals("Namuwiki", r!!.source)
        assertEquals("棘の道を行く", r.lines[0].text)
        assertEquals("가시밭길을 걸어가", r.lines[0].trans)
        assertEquals("イバラ", LyricsTitle.cached("ibara1"))
        assertEquals("NetEase", LyricsTitle.cachedSource("ibara1"))
        assertTrue("the Latin title was tried first", asked.indexOfFirst { it.contains("namu.wiki/w/Ibara") } in 0 until asked.indexOf(doc))
        // kept in the file: a new run reads it, and the own-script title is asked first
        LyricsTitle.reload()
        assertEquals("イバラ", LyricsTitle.known("ibara1"))
        asked.clear()
        assertNotNull(NamuFill(Namuwiki(http, null)).fill(q.copy(alt = LyricsTitle.known("ibara1")), null, wantKo = true))
        assertEquals(doc, asked.first())
    }
}
