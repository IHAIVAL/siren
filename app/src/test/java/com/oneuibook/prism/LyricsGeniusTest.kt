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
import java.nio.file.Files
import java.time.Duration
import java.util.Collections

/**
 * Genius as the web fallback after Namuwiki (2026-12-01). No real network: answers come from a fake
 * [LyricsNet.transport], shaped like Genius's web endpoints and song pages. All lyrics are made-up sentences.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsGeniusTest {
    private lateinit var ctx: Context
    private val savedTransport = LyricsNet.transport
    private val savedAppContext = Img.appContext
    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
        LyricsGenius.dirForTest = Files.createTempDirectory("genius").toFile()
        asked.clear()
    }

    @After fun tearDown() {
        LyricsNet.transport = savedTransport
        Lyrics.clearCache(ctx)
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
        LyricsGenius.dirForTest = null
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

    // ---- made-up Genius answers ------------------------------------------------------------------------------------

    private fun hit(id: Long, title: String, artist: String, path: String) =
        """{"type":"song","result":{"id":$id,"title":"$title","artist_names":"$artist","primary_artist":{"name":"$artist"},
            "url":"https://genius.com/$path","instrumental":false,"lyrics_state":"complete"}}"""

    private fun search(vararg hits: String) =
        """{"meta":{"status":200},"response":{"sections":[{"type":"top_hit","hits":[${hits.first()}]},
            {"type":"song","hits":[${hits.joinToString(",")}]},{"type":"artist","hits":[{"type":"artist","result":{"id":5,"name":"x"}}]}]}}"""

    private val songWithKo = """{"response":{"song":{"id":101,"title":"Made Up Song","translation_songs":[
        {"id":201,"language":"en","title":"Made Up Song (English)","url":"https://genius.com/Genius-english-made-up-song"},
        {"id":202,"language":"ko","title":"Some Band - Made Up Song (한국어 번역)","url":"https://genius.com/Genius-korean-made-up-song"}]}}}"""

    private fun page(vararg containers: String) = """<html><head><script>var x = "<div data-lyrics-container=\"true\">no</div>";</script></head><body>
        <div class="Header">Made Up Song Lyrics</div>""" + containers.joinToString("<div class=\"Ad\">ad</div>") {
        """<div data-lyrics-container="true" class="Lyrics__Container-sc-1">$it</div>"""
    } + "<div>Footer 12 Embed</div></body></html>"

    private val origPage = page(
        """<div data-exclude-from-selection="true" class="LyricsHeader"><div>3 Contributors</div><div>Translations<a href="/x">한국어</a></div>
            <div>Made Up Song Lyrics</div><div class="About"><p>A song about <b>nothing</b>.</p></div></div>
            [Verse 1]<br/><a href="/1" class="ReferentFragment"><span>Walking down the quiet river<br/>Counting every stone</span></a><br/>
            Singing to the morning light<br/>Never on my own""",
        """[Chorus]<br/>Hold the lantern high tonight<br/><i>Let the city fade away</i><br/>&quot;Hold on&quot; to the line""")
    private val koPage = page(
        """<div data-exclude-from-selection="true"><div>1 Contributor</div></div>
            [Verse 1]<br/>조용한 강을 따라 걸어<br/>돌 하나하나 세면서<br/>아침 햇살에 노래해<br/>절대 혼자가 아니야""",
        """[Chorus]<br/>오늘 밤 등불을 높이 들어<br/>도시가 사라지게 둬<br/>그 선을 &quot;꼭 잡아&quot;""")

    private val lrc = "[00:01.00]Walking down the quiet river\n[00:05.00]Counting every stone\n[00:09.00]Singing to the morning light\n" +
        "[00:13.00]Never on my own\n[00:17.00]Hold the lantern high tonight\n[00:21.00]Let the city fade away\n[00:25.00]\"Hold on\" to the line"

    private fun lrclib(title: String, artist: String) =
        """[{"id":1,"trackName":"$title","artistName":"$artist","albumName":"","duration":200,"instrumental":false,
            "plainLyrics":"x","syncedLyrics":${org.json.JSONObject.quote(lrc)}}]"""

    // ---- parsing -----------------------------------------------------------------------------------------------------

    @Test fun searchKeepsSongHitsOnceAndMarksTranslationAccounts() {
        val hits = LyricsGenius.parseSearch(search(
            hit(101, "Made Up Song", "Some Band", "Some-band-made-up-song-lyrics"),
            hit(202, "Some Band - Made Up Song (한국어 번역)", "Genius Korean Translations (한국어 번역)", "Genius-korean-made-up-song"),
            hit(203, "Some Band - Made Up Song (Romanized)", "Genius Romanizations", "Genius-romanizations-made-up-song")))
        assertEquals(listOf(101L, 202L, 203L), hits.map { it.id })
        assertEquals(listOf(false, true, true), hits.map { it.translation })
        assertEquals("https://genius.com/Some-band-made-up-song-lyrics", hits[0].url)
        assertTrue(LyricsGenius.parseSearch("""{"response":{"sections":[]}}""").isEmpty())
        assertTrue(LyricsGenius.parseSearch(null).isEmpty())
    }

    @Test fun koreanTranslationComesFromTranslationSongs() {
        assertEquals("https://genius.com/Genius-korean-made-up-song", LyricsGenius.parseKoreanTranslation(songWithKo))
        assertNull(LyricsGenius.parseKoreanTranslation("""{"response":{"song":{"id":1,"translation_songs":[]}}}"""))
        assertNull(LyricsGenius.parseKoreanTranslation("""{"response":{"song":{"id":1}}}"""))
        assertEquals("a path is made a Genius URL", "https://genius.com/Genius-korean-x",
            LyricsGenius.parseKoreanTranslation("""{"response":{"song":{"translation_songs":[{"language":"ko","path":"/Genius-korean-x"}]}}}"""))
        assertNull("other hosts are not followed",
            LyricsGenius.parseKoreanTranslation("""{"response":{"song":{"translation_songs":[{"language":"ko","url":"https://example.com/x"}]}}}"""))
    }

    @Test fun pageLinesReadOnlyTheLyricsContainers() {
        val lines = LyricsGenius.pageLines(origPage)
        assertEquals(listOf("[Verse 1]", "Walking down the quiet river", "Counting every stone", "Singing to the morning light",
            "Never on my own", "[Chorus]", "Hold the lantern high tonight", "Let the city fade away", "\"Hold on\" to the line"), lines)
        assertTrue(LyricsGenius.pageLines("<html>no lyrics</html>").isEmpty())
        assertTrue(LyricsGenius.pageLines(null).isEmpty())
    }

    @Test fun pairsFollowSectionsAndSkipMismatchedOnes() {
        val pairs = LyricsGenius.pair(LyricsGenius.pageLines(origPage), LyricsGenius.pageLines(koPage))
        assertEquals(7, pairs.size)
        assertEquals("Counting every stone", pairs[1][0]); assertEquals("돌 하나하나 세면서", pairs[1][1])
        // the chorus translated in fewer lines: only the verse is paired (the totals differ too)
        val short = LyricsGenius.pair(listOf("[A]", "one line here", "two line here", "three line here", "[B]", "four", "five"),
            listOf("[A]", "하나", "둘", "셋", "[B]", "넷과 다섯"))
        assertEquals(listOf("하나", "둘", "셋"), short.map { it[1] })
        // a Korean song's own lines are not "translations"
        assertTrue(LyricsGenius.pair(listOf("한국어 가사", "또 한 줄", "세 번째"), listOf("한국어 가사", "또 한 줄", "세 번째")).isEmpty())
    }

    @Test fun applyLeavesAnotherSongsLyricsAlone() {
        val r = Lyrics.Result()
        for (s in listOf("Completely other words", "Nothing like the page", "Some more lines here", "And the last one"))
            r.lines.add(Lyrics.Line(0, s))
        val pairs = LyricsGenius.pair(LyricsGenius.pageLines(origPage), LyricsGenius.pageLines(koPage))
        assertEquals(0, LyricsGenius.apply(r, pairs))
        assertTrue(r.lines.all { it.trans == null })
    }

    // ---- lookups through Lyrics.fetch -------------------------------------------------------------------------------

    @Config(qualifiers = "ko")
    @Test fun geniusAddsKoreanTranslationToSyncedLyricsAndIsCached() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_GENIUS)
        serve("lrclib.net/api/search" to lrclib("Made Up Song", "Some Band"),
            "genius.com/api/search/multi" to search(hit(101, "Made Up Song", "Some Band", "Some-band-made-up-song-lyrics")),
            "genius.com/api/songs/101" to songWithKo,
            "genius.com/Some-band-made-up-song-lyrics" to origPage,
            "genius.com/Genius-korean-made-up-song" to koPage)
        val t = track("gen1", "Made Up Song", "Some Band", 200_000L)
        val r = fetch(t)
        assertNotNull(r)
        assertTrue(r!!.synced)
        assertEquals("Genius · LRCLIB", r.source)
        assertEquals("조용한 강을 따라 걸어", r.lines[0].trans)
        assertEquals("그 선을 \"꼭 잡아\"", r.lines[6].trans)
        assertEquals("Genius", Lyrics.translationSource(r))
        assertTrue(LyricsGenius.diag("gen1")!!.startsWith("asked: used (7"))
        // kept on disk: a new run (memory emptied) asks nobody
        Lyrics.clearCacheMemoryForTest()
        asked.clear()
        val again = fetch(t)
        assertEquals("조용한 강을 따라 걸어", again!!.lines[0].trans)
        assertTrue("no Genius request for saved lyrics: $asked", asked.none { it.contains("genius.com") })
    }

    @Config(qualifiers = "ko")
    @Test fun geniusGivesPlainLyricsWhenNoProviderHasAny() {
        only(Lyrics.SRC_GENIUS)
        serve("genius.com/api/search/multi" to search(
                hit(202, "Some Band - Made Up Song (한국어 번역)", "Genius Korean Translations (한국어 번역)", "Genius-korean-made-up-song"),
                hit(101, "Made Up Song", "Some Band", "Some-band-made-up-song-lyrics")),
            "genius.com/api/songs/101" to songWithKo,
            "genius.com/Some-band-made-up-song-lyrics" to origPage,
            "genius.com/Genius-korean-made-up-song" to koPage)
        val r = fetch(track("gen2", "Made Up Song", "Some Band", 200_000L))
        assertNotNull(r)
        assertFalse(r!!.synced)
        assertEquals("Genius", r.source)
        assertEquals(7, r.lines.size)
        assertEquals("Walking down the quiet river", r.lines[0].text)
        assertEquals("조용한 강을 따라 걸어", r.lines[0].trans)
    }

    @Config(qualifiers = "ko")
    @Test fun anotherArtistsSongIsNotTaken() {
        only(Lyrics.SRC_GENIUS)
        serve("genius.com/api/search/multi" to search(hit(301, "Totally Different", "Other Band", "Other-band-totally-different-lyrics")),
            "genius.com/Other-band-totally-different-lyrics" to origPage)
        assertNull(fetch(track("gen3", "Made Up Song", "Some Band", 200_000L)))
        assertTrue(asked.none { it.contains("Other-band-totally-different-lyrics") })
    }

    @Config(qualifiers = "ko")
    @Test fun aSongGeniusHasNothingForIsNotAskedAgainSoon() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_GENIUS)
        serve("lrclib.net/api/search" to lrclib("Made Up Song", "Some Band"),
            "genius.com/api/search/multi" to search(hit(101, "Made Up Song", "Some Band", "Some-band-made-up-song-lyrics")),
            "genius.com/api/songs/101" to """{"response":{"song":{"id":101,"translation_songs":[]}}}""")
        val t = track("gen4", "Made Up Song", "Some Band", 200_000L)
        val r = fetch(t)
        assertEquals("LRCLIB", r!!.source)
        assertTrue(LyricsGenius.diag("gen4")!!.contains("no Korean translation"))
        assertTrue(LyricsGenius.isMiss("gen4\u0001ko"))
        // the saved lyrics' once-a-run retry finds the "nothing there" note and asks nothing
        Lyrics.clearCacheMemoryForTest()
        asked.clear()
        fetch(t)
        assertTrue("$asked", asked.none { it.contains("genius.com") })
    }

    @Test fun geniusIsOffByDefaultOutsideAKoreanApp() {
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
        assertFalse(LyricsGenius.enabled(ctx))
        assertTrue(Lyrics.PROVIDER_IDS.contains(Lyrics.SRC_GENIUS))
    }

    // ---- a Latin Spotify title, a Japanese Namuwiki article (user 2026-12-01: Ado "Ibara") ---------------------------

    @Test fun latinTitlesReadLikeTheirKana() {
        assertTrue(LyricsTitle.isLatinOnly("Ibara"))
        assertFalse(LyricsTitle.isLatinOnly("イバラ"))
        assertTrue(LyricsTitle.readsSame("Ibara", "イバラ"))
        assertFalse(LyricsTitle.readsSame("Ibara", "イバラギ"))
        assertFalse("kanji can't be read", LyricsTitle.readsSame("Ibara", "茨"))
    }

    @Test fun ownScriptTitleNeedsTheSameArtistAndTheSameReadingOrLength() {
        fun c(title: String, artist: String, dur: Long) = LyricsCandidate(Lyrics.SRC_NETEASE, "1", title, artist, "", dur, LyricsCandidate.SYNC_UNKNOWN)
        assertEquals("イバラ", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("ハナタバ", "Ado", 150_000L), c("イバラ", "Ado", 0L))))
        assertEquals("kanji title by length", "茨の道", LyricsTitle.pick("Ibara no Michi", "Ado", 200_000L, listOf(c("茨の道", "Ado", 201_500L))))
        assertNull("another artist", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("イバラ", "Someone", 200_000L))))
        assertNull("another length, another reading", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("唱", "Ado", 189_000L))))
        assertNull("a Latin hit is no help", LyricsTitle.pick("Ibara", "Ado", 200_000L, listOf(c("Ibara", "Ado", 200_000L))))
    }

    @Test fun geniusGivesTheTitleInBrackets() {
        val hits = LyricsGenius.parseSearch(search(
            hit(1, "Ado - イバラ (Ibara) (한국어 번역)", "Genius Korean Translations (한국어 번역)", "Genius-korean-ado-ibara"),
            hit(2, "唱 (Show)", "Ado", "Ado-show-lyrics"),
            hit(3, "イバラ (Ibara)", "Ado", "Ado-ibara-lyrics")))
        assertEquals("イバラ", LyricsGenius.originalTitleIn("Ado", "Ibara", hits))
        assertEquals("唱", LyricsGenius.originalTitleIn("Ado", "Show", hits))
        assertNull(LyricsGenius.originalTitleIn("Someone", "Ibara", hits))
    }

    @Config(qualifiers = "ko")
    @Test fun namuwikiIsAskedByTheJapaneseTitle() {
        val dir = Files.createTempDirectory("titles").toFile()
        LyricsTitle.dirForTest = dir
        try {
            only(Lyrics.SRC_NAMU)
            val article = """<html><head><title>イバラ(Ado) - 나무위키</title></head><body>
                <h1>イバラ(Ado)</h1><h2><a>1.</a> 개요</h2><div>Ado의 싱글. 작사 작곡 누군가. 발매 2026년.</div>
                <h2><a>2.</a> <span id="가사">가사</span></h2>
                <div><table><tbody><tr><td><div>
                  棘の道を行く<br>이바라노 미치오 유쿠<br>가시밭길을 걸어가<br><br>
                  声を枯らしても<br>코에오 카라시테모<br>목이 쉬어도<br><br>
                  夜が明けるまで<br>요루가 아케루마데<br>밤이 밝을 때까지<br><br>
                  歌い続ける<br>우타이츠즈케루<br>계속 노래해<br>
                </div></td></tr></tbody></table></div></body></html>"""
            serve("music.163.com/api/search/get/web" to
                    """{"result":{"songs":[{"id":7,"name":"イバラ","duration":200000,"artists":[{"name":"Ado"}],"album":{"name":"x"}}]},"code":200}""",
                "namu.wiki/w/" + Spotify.enc("イバラ(Ado)").replace("+", "%20") to article)
            val t = track("ibara1", "Ibara", "Ado", 200_000L)
            val r = fetch(t)
            assertNotNull(r)
            assertEquals("Namuwiki", r!!.source)
            assertEquals("棘の道を行く", r.lines[0].text)
            assertEquals("가시밭길을 걸어가", r.lines[0].trans)
            assertEquals("イバラ", LyricsTitle.cached("ibara1"))
            assertEquals("NetEase", LyricsTitle.cachedSource("ibara1"))
            assertTrue(Lyrics.namuDiag("ibara1")!!, Lyrics.namuDiag("ibara1")!!.contains("title: Ibara → イバラ (NetEase)"))
            assertTrue("the Latin title was tried first", asked.any { it.contains("namu.wiki/w/Ibara") })
        } finally {
            LyricsTitle.clear(null)
            LyricsTitle.dirForTest = null
            dir.deleteRecursively()
        }
    }

    // the device case (user 2026-12-01: "이바라 나무위키 아닌데?"): the title came from Genius, the synced lyrics run two of
    // the article's lines together, and those lines were left to the translation engine. Made-up lines in the same shape.
    @Test fun aSyncedLineMadeOfTwoArticleLinesGetsBothTranslations() {
        val r = Lyrics.Result()
        r.synced = true
        r.lines.add(Lyrics.Line(1000, "その棘の道で"))
        r.lines.add(Lyrics.Line(5000, "もう この冷めきった 浅い夢に印をつけてさ"))
        r.lines.add(Lyrics.Line(9000, "約束を超えるその眩しい声で"))
        // [original, translation, pronunciation] as parseNamuwikiHtml gives them
        val pairs = listOf(
            arrayOf("その棘の道で", "그 가시밭길에서", "소노 토게노 미치데"),
            arrayOf("もう この冷めきった", "이제 이 식어버린", "모- 코노 사메킷타"),
            arrayOf("浅い夢に印をつけてさ", "얕은 꿈에 표시를 남기고", "아사이 유메니 시루시오 츠케테사"),
            arrayOf("約束を超えるその眩しい声で", "약속을 넘어서는 그 눈부신 목소리로", "야쿠소쿠오 코에루 소노 마부시이 코에데"))
        assertEquals(3, Lyrics.applyNamuwikiPairs(r, pairs))
        assertEquals("그 가시밭길에서", r.lines[0].trans)
        assertEquals("이제 이 식어버린 얕은 꿈에 표시를 남기고", r.lines[1].trans)
        assertEquals("모- 코노 사메킷타 아사이 유메니 시루시오 츠케테사", r.lines[1].pron)
        assertEquals("약속을 넘어서는 그 눈부신 목소리로", r.lines[2].trans)
    }

    @Config(qualifiers = "ko")
    @Test fun ibaraFromGeniusTitleGetsNamuwikiTranslationOnSyncedLyrics() {
        val dir = Files.createTempDirectory("titles").toFile()
        LyricsTitle.dirForTest = dir
        try {
            only(Lyrics.SRC_LRCLIB, Lyrics.SRC_NAMU, Lyrics.SRC_GENIUS)
            val article = """<html><head><title>いばら(Ado) - 나무위키</title></head><body>
                <h1>いばら(Ado)</h1><h2><a>1.</a> 개요</h2><div>Ado의 싱글. 작사 작곡 누군가. 발매 2026년.</div>
                <h2><a>2.</a> <span id="가사">가사</span></h2>
                <div><table><tbody><tr><td><div>
                  その棘の道で<br>소노 토게노 미치데<br>그 가시밭길에서<br><br>
                  願いをひとつ聞いてくれよ<br>네가이오 히토츠 키이테쿠레요<br>소원을 하나 들어줘<br><br>
                  もう この冷めきった<br>모- 코노 사메킷타<br>이제 이 식어버린<br><br>
                  浅い夢に印をつけてさ<br>아사이 유메니 시루시오 츠케테사<br>얕은 꿈에 표시를 남기고<br><br>
                  約束を超えるその眩しい声で<br>야쿠소쿠오 코에루 소노 마부시이 코에데<br>약속을 넘어서는 그 눈부신 목소리로<br>
                </div></td></tr></tbody></table></div></body></html>"""
            val lrcIbara = "[00:01.00]その棘の道で\n[00:05.00]願いをひとつ聞いてくれよ\n" +
                "[00:09.00]もう この冷めきった 浅い夢に印をつけてさ\n[00:14.00]約束を超えるその眩しい声で"
            serve("lrclib.net/api/search" to """[{"id":1,"trackName":"Ibara","artistName":"Ado","albumName":"","duration":200,
                    "instrumental":false,"plainLyrics":"x","syncedLyrics":${org.json.JSONObject.quote(lrcIbara)}}]""",
                "genius.com/api/search/multi" to search(hit(3, "いばら (Ibara)", "Ado", "Ado-ibara-lyrics")),
                "namu.wiki/w/" + Spotify.enc("いばら(Ado)").replace("+", "%20") to article)
            val t = track("ibara2", "Ibara", "Ado", 200_000L)
            val r = fetch(t)
            assertNotNull(r)
            assertTrue(r!!.synced)
            assertEquals("Namuwiki · LRCLIB", r.source)
            assertEquals("Namuwiki", Lyrics.translationSource(r))
            assertEquals("소원을 하나 들어줘", r.lines[1].trans)
            // (user 2026-12-01, "나무위키껄 통째로 때려박으면 되잖아") Namuwiki's own lines on the synced times
            assertEquals("もう この冷めきった", r.lines[2].text)
            assertEquals("이제 이 식어버린", r.lines[2].trans)
            assertEquals(9000L, r.lines[2].time)
            assertEquals("浅い夢に印をつけてさ", r.lines[3].text)
            assertEquals("얕은 꿈에 표시를 남기고", r.lines[3].trans)
            assertTrue("${r.lines[3].time}", r.lines[3].time in 9001L..13999L)
            assertEquals("약속을 넘어서는 그 눈부신 목소리로", r.lines[4].trans)
            val diag = Lyrics.namuDiag("ibara2")!!
            assertTrue(diag, diag.lines()[1].startsWith("title: Ibara → いばら (Genius)"))
            assertTrue(diag, diag.lines()[2].startsWith("いばら(Ado): article found"))
        } finally {
            LyricsTitle.clear(null)
            LyricsTitle.dirForTest = null
            dir.deleteRecursively()
        }
    }
}
