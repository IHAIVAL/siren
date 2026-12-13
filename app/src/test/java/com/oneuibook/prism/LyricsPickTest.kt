package com.oneuibook.prism

import android.content.Context
import android.os.Looper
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.Collections

/**
 * Lyrics linked by hand (user 2026-12-01: "일부 못찾아오는 노래들 내가 직접 후크할수 있게 해줘", files on the phone too).
 * No real network: a fake [LyricsNet.transport]. All lyrics are made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko")
class LyricsPickTest {
    private lateinit var ctx: Context
    private val savedTransport = LyricsNet.transport
    private val savedAppContext = Img.appContext
    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
        asked.clear()
        serve()
    }

    @After fun tearDown() {
        LyricsNet.transport = savedTransport
        LyricsPin.clearAll(ctx)
        Lyrics.clearCache(ctx)
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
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

    /** Synced lyrics as LRCLIB would give them; the third line is two of the pasted lines. */
    private fun synced(): Lyrics.Result {
        val r = Lyrics.Result()
        r.synced = true
        r.source = "LRCLIB"
        r.lines.add(Lyrics.Line(1000, "その棘の道で"))
        r.lines.add(Lyrics.Line(5000, "願いをひとつ聞いてくれよ"))
        r.lines.add(Lyrics.Line(9000, "もう この冷めきった 浅い夢に印をつけてさ"))
        r.lines.add(Lyrics.Line(14000, "約束を超えるその眩しい声で"))
        return r
    }

    private val pasted = """
        その棘の道で
        소노 토게노 미치데
        그 가시밭길에서

        願いをひとつ聞いてくれよ
        네가이오 히토츠 키이테쿠레요
        소원을 하나 들어줘

        もう この冷めきった
        모- 코노 사메킷타
        이제 이 식어버린

        浅い夢に印をつけてさ
        아사이 유메니 시루시오 츠케테사
        얕은 꿈에 표시를 남기고

        約束を超えるその眩しい声で
        야쿠소쿠오 코에루 소노 마부시이 코에데
        약속을 넘어서는 그 눈부신 목소리로
    """.trimIndent()

    @Test fun pastedNamuwikiTextBecomesOriginalPronunciationAndTranslation() {
        val m = LyricsPick.parsePasted(pasted)
        assertEquals(5, m.pairs.size)
        assertEquals("その棘の道で", m.pairs[0][0])
        assertEquals("그 가시밭길에서", m.pairs[0][1])
        assertEquals("소노 토게노 미치데", m.pairs[0][2])
        val twoLines = LyricsPick.parsePasted("夜の歌を\n밤의 노래를\n朝まで歌う\n아침까지 불러\n星を数えて\n별을 세며\n")
        assertEquals(3, twoLines.pairs.size)
        assertEquals(2, twoLines.pairs[1].size)
        val korean = LyricsPick.parsePasted("밤하늘을 걸어\n너에게 가는 길\nOh baby\n같이 걸어가\n끝까지 가자\n")
        assertTrue("a Korean song is not taken for translations", korean.pairs.isEmpty())
        assertEquals(5, korean.plain.size)
    }

    @Test fun pastedLyricsGoOnTheSongsSyncedLinesAndStay() {
        only(Lyrics.SRC_LRCLIB)
        val t = track("pick1", "Toge", "Someone", 200_000L)
        assertEquals(LyricsPick.OK, LyricsPick.linkText(ctx, t, pasted, synced()))
        assertTrue(LyricsPin.has(ctx, "pick1"))
        val r = fetch(t)
        assertNotNull(r)
        assertTrue(r!!.synced)
        assertTrue(r.pinned)
        assertEquals("직접 입력 · LRCLIB", r.source)
        assertEquals("이제 이 식어버린", r.lines[2].trans)
        assertEquals(9000L, r.lines[2].time)
        assertEquals("얕은 꿈에 표시를 남기고", r.lines[3].trans)
        assertTrue("${r.lines[3].time}", r.lines[3].time in 9001L..13999L)
        assertTrue("no provider asked for linked lyrics: $asked", asked.none { it.contains("lrclib") })
        assertEquals("직접 입력", LyricsPick.describe(ctx, t))
        // the lyrics cache can be cleared; linked lyrics stay
        Lyrics.clearCache(ctx)
        assertEquals("얕은 꿈에 표시를 남기고", fetch(t)!!.lines[3].trans)
        LyricsPick.backToAutomatic(ctx, t)
        assertFalse(LyricsPin.has(ctx, "pick1"))
        assertNull(LyricsPick.describe(ctx, t))
    }

    private val lrc = "[00:01.00]その棘の道で\n[00:05.00]願いをひとつ聞いてくれよ\n" +
        "[00:09.00]もう この冷めきった 浅い夢に印をつけてさ\n[00:14.00]約束を超えるその眩しい声で"

    // (user 2026-12-02, "가사 직접 선택할때 가끔 싱크용 가사를 못물어 오던데 둘 다 설정 가능하게")
    @Test fun syncedLyricsAndFilledLinesArePickedApart() {
        val t = track("pick-both", "Toge", "Someone", 200_000L)
        assertEquals(LyricsPick.OK, LyricsPick.linkText(ctx, t, pasted, synced()))
        assertEquals(null to "직접 입력", LyricsPick.picked(ctx, t))

        // synced lyrics picked afterwards: the pasted lines stay, now on these
        val c = LyricsCandidate(Lyrics.SRC_LRCLIB, "77", "Toge", "Someone", "", 200_000L, LyricsCandidate.SYNC_YES)
        c.syncedText = lrc; c.plainText = ""
        assertEquals(LyricsPick.OK, LyricsPick.linkCandidate(ctx, t, c, null))
        assertEquals("LRCLIB · Toge" to "직접 입력", LyricsPick.picked(ctx, t))
        var r = fetch(t)!!
        assertTrue(r.synced)
        assertEquals(5000L, r.lines[1].time)
        assertEquals("소원을 하나 들어줘", r.lines[1].trans)
        assertTrue(r.source, r.source.startsWith("직접 입력 · LRCLIB"))

        // the filled lines back to automatic: the picked synced lyrics stay, as loaded
        LyricsPick.fillToAutomatic(ctx, t)
        assertEquals("LRCLIB · Toge" to null, LyricsPick.picked(ctx, t))
        r = fetch(t)!!
        assertTrue(r.synced)
        assertNull(r.lines[1].trans)

        // a page picked again goes on the picked synced lyrics, not on what was shown
        val other = Lyrics.Result(); other.synced = true; other.source = "QQ"
        for (i in 0 until 6) other.lines.add(Lyrics.Line(i * 2000L, "まったく別の歌の行 $i"))
        assertEquals(LyricsPick.OK, LyricsPick.linkText(ctx, t, pasted, other))
        assertEquals("LRCLIB · Toge" to "직접 입력", LyricsPick.picked(ctx, t))
        assertEquals("소원을 하나 들어줘", fetch(t)!!.lines[1].trans)
    }

    @Test fun aPageOnLyricsWithoutTimingLooksTheSyncedOnesUp() {
        only(Lyrics.SRC_LRCLIB)
        serve("lrclib.net/api/get-cached" to JSONObject().put("duration", 200).put("syncedLyrics", lrc).put("plainLyrics", "").toString())
        val t = track("pick-look", "Toge", "Someone", 200_000L)
        val plain = Lyrics.Result(); plain.synced = false; plain.source = "Web"
        for (l in synced().lines) plain.lines.add(Lyrics.Line(0, l.text))
        assertEquals(LyricsPick.OK, LyricsPick.linkText(ctx, t, pasted, plain))
        val r = fetch(t)!!
        assertTrue("timed from the providers", r.synced)
        assertEquals(9000L, r.lines[2].time)
        assertEquals("그 가시밭길에서", r.lines[0].trans)
    }

    @Test fun pastedLyricsThatAreNotTheseLinesAreShownAsTheyAre() {
        val t = track("pick2", "Toge", "Someone", 200_000L)
        val other = Lyrics.Result()
        other.synced = true
        other.source = "LRCLIB"
        for (i in 0 until 10) other.lines.add(Lyrics.Line(i * 3000L, "まったく別の歌の行 $i"))
        assertEquals(LyricsPick.OK, LyricsPick.linkText(ctx, t, pasted, other))
        val r = fetch(t)!!
        assertFalse(r.synced)
        assertEquals("직접 입력", r.source)
        assertEquals("もう この冷めきった", r.lines[2].text)
        assertEquals("이제 이 식어버린", r.lines[2].trans)
    }

    @Test fun aNamuwikiArticleByNameOrAddress() {
        only(Lyrics.SRC_NAMU)
        val article = """<html><head><title>とげ(Someone) - 나무위키</title></head><body>
            <h1>とげ(Someone)</h1><h2><a>1.</a> 개요</h2><div>Someone의 싱글.</div>
            <h2><a>2.</a> <span id="가사">가사</span></h2>
            <div><table><tbody><tr><td><div>
              その棘の道で<br>소노 토게노 미치데<br>그 가시밭길에서<br><br>
              願いをひとつ聞いてくれよ<br>네가이오 히토츠 키이테쿠레요<br>소원을 하나 들어줘<br><br>
              もう この冷めきった<br>모- 코노 사메킷타<br>이제 이 식어버린<br><br>
              浅い夢に印をつけてさ<br>아사이 유메니 시루시오 츠케테사<br>얕은 꿈에 표시를 남기고<br>
            </div></td></tr></tbody></table></div></body></html>"""
        val path = "namu.wiki/w/" + Spotify.enc("とげ(Someone)").replace("+", "%20")
        serve(path to article)
        assertEquals("とげ(Someone)", LyricsPick.namuDocOf("https://$path#s-2"))
        assertNull(LyricsPick.namuDocOf("http://$path"))
        assertNull(LyricsPick.namuDocOf("https://example.com/w/x"))

        val t = track("pick3", "Toge", "Someone", 200_000L)
        assertEquals(LyricsPick.OK, LyricsPick.linkAddress(ctx, t, "とげ(Someone)", synced()))
        assertEquals("나무위키 · とげ(Someone)", LyricsPick.describe(ctx, t))
        val r = fetch(t)!!
        assertEquals("Namuwiki · LRCLIB", r.source)
        assertEquals("소원을 하나 들어줘", r.lines[1].trans)

        val t2 = track("pick4", "Toge", "Someone", 200_000L)
        assertEquals(LyricsPick.OK, LyricsPick.linkUrl(ctx, t2, "https://$path", null))
        assertFalse("no synced lyrics: the article's lines as they are", fetch(t2)!!.synced)
    }

    @Test fun anotherSiteIsNotAsked() {
        val t = track("pick5", "Toge", "Someone", 200_000L)
        assertEquals(LyricsPick.UNSUPPORTED, LyricsPick.linkUrl(ctx, t, "https://www.google.com/search?q=toge", null))
        assertEquals(LyricsPick.UNSUPPORTED, LyricsPick.linkUrl(ctx, t, "http://genius.com/x", null))
        assertTrue(asked.toString(), asked.isEmpty())
        assertFalse(LyricsPin.has(ctx, "pick5"))
    }

    @Test fun aFileOnThePhoneKeepsItsLyricsWhenTheLibraryIdChanges() {
        only(Lyrics.SRC_LRCLIB)
        val before = track("local:41", "Toge", "Someone", 200_400L)
        val after = track("local:977", "Toge", "Someone", 200_100L)
        assertEquals(LyricsPin.keyOf(before), LyricsPin.keyOf(after))
        assertEquals("spotify ids are kept as they are", "abc", LyricsPin.keyOf(track("abc", "Toge", "Someone", 1L)))
        assertEquals(LyricsPick.OK, LyricsPick.linkText(ctx, before, pasted, synced()))
        val r = fetch(after)
        assertNotNull(r)
        assertTrue(r!!.pinned)
        assertEquals("그 가시밭길에서", r.lines[0].trans)
    }

    @Test fun noLyricsForThisSong() {
        only(Lyrics.SRC_LRCLIB)
        val t = track("pick6", "Toge", "Someone", 200_000L)
        LyricsPick.noLyrics(ctx, t)
        assertNull(fetch(t))
        assertTrue(asked.toString(), asked.isEmpty())
        assertEquals("이 곡은 가사 표시 안 함", LyricsPick.describe(ctx, t))
    }

    // ---- Namuwiki's lines on the synced times (user 2026-12-01, Vaundy 呼び声: "나무위키 맞아?", "어차피 줄바꿈 문제니까
    // 대충 맞는것만 싱크 찾아서 나무위키껄 통째로 때려박으면 되잖아"). Made-up lines in the same shapes.

    private val yuyake = listOf(
        arrayOf("夕焼けの色を覚えている", "노을빛을 기억하고 있어", "유야케노 이로오 오보에테이루"),
        arrayOf("空っぽの箱を満たすような何か", "빈 상자를 채우는 듯한 무언가", "카랏포노 하코오 미타스요-나 나니카"),
        arrayOf("窓の外の無数の何か", "창밖의 무수한 무언가", "마도노 소토노 무스-노 나니카"),
        arrayOf("差し出した手のひらの上で", "내민 손바닥 위에서", "사시다시타 테노히라노 우에데"))

    private fun yuyakeSynced(): Lyrics.Result {
        val r = Lyrics.Result()
        r.synced = true
        r.source = "LRCLIB"
        r.lines.add(Lyrics.Line(1000, "夕焼けの色を覚えている"))
        r.lines.add(Lyrics.Line(5000, "空っぽの箱を満たすような何か 窓の外の無数の何か"))   // two article lines
        r.lines.add(Lyrics.Line(10000, "差し出した"))                                     // one article line, in two
        r.lines.add(Lyrics.Line(12000, "手のひらの上で"))
        r.lines.add(Lyrics.Line(15000, "夕焼けの色を覚えている"))                          // a repeat the article leaves out
        r.lines.add(Lyrics.Line(19000, "라라라 같이 불러"))                                // a Korean line
        return r
    }

    @Test fun namuwikiLinesGoOnTheSyncedTimesWhateverTheLineBreaks() {
        val r = yuyakeSynced()
        assertTrue(Lyrics.namuRetime(r, yuyake, true))
        val text = r.lines.map { it.text }
        assertEquals(listOf("夕焼けの色を覚えている", "空っぽの箱を満たすような何か", "窓の外の無数の何か", "差し出した手のひらの上で",
            "夕焼けの色を覚えている", "라라라 같이 불러"), text)
        assertEquals(1000L, r.lines[0].time)
        assertEquals(5000L, r.lines[1].time)
        assertTrue("${r.lines[2].time}", r.lines[2].time in 7000L..9000L)   // 14 of 23 characters into the line
        assertEquals(10000L, r.lines[3].time)
        assertEquals(15000L, r.lines[4].time)
        assertEquals(listOf("노을빛을 기억하고 있어", "빈 상자를 채우는 듯한 무언가", "창밖의 무수한 무언가", "내민 손바닥 위에서",
            "노을빛을 기억하고 있어", null), r.lines.map { it.trans })
        assertEquals("카랏포노 하코오 미타스요-나 나니카", r.lines[1].pron)
        // another song's article: nothing changes
        val other = yuyakeSynced()
        assertFalse(Lyrics.namuRetime(other, listOf(arrayOf("全然違う歌の一行目", "a"), arrayOf("全然違う歌の二行目", "b"),
            arrayOf("全然違う歌の三行目", "c")), true))
        assertEquals(6, other.lines.size)
        assertNull(other.lines[1].trans)
    }

    @Test fun savedLyricsWithEngineLinesAskNamuwikiAgain() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_NAMU)
        val article = """<html><head><title>夕焼け(Someone) - 나무위키</title></head><body>
            <h1>夕焼け(Someone)</h1><h2><a>1.</a> 개요</h2><div>Someone의 싱글. 작사 작곡 누군가. 발매 2026년.</div>
            <h2><a>2.</a> <span id="가사">가사</span></h2>
            <div><table><tbody><tr><td><div>""" + yuyake.joinToString("<br><br>") { "${it[0]}<br>${it[2]}<br>${it[1]}" } +
            "</div></td></tr></tbody></table></div></body></html>"
        serve("namu.wiki/w/" + Spotify.enc("夕焼け(Someone)").replace("+", "%20") to article)
        // what an earlier version kept: Namuwiki on some lines, an engine's guesses on the merged one
        val saved = yuyakeSynced()
        saved.source = "Namuwiki · LRCLIB"
        saved.transEngine = "Google Cloud Translation"
        saved.lines[0].trans = "노을빛을 기억하고 있어"
        saved.lines[1].trans = "기계가 옮긴 줄"
        val dir = java.io.File(ctx.cacheDir, "lyrics_v10")
        dir.mkdirs()
        java.io.File(dir, Lyrics.fileName("yuyake1")).writeText(Lyrics.toJson("yuyake1", saved).toString())
        val t = track("yuyake1", "夕焼け", "Someone", 200_000L)
        val r = fetch(t)!!
        assertEquals("빈 상자를 채우는 듯한 무언가", r.lines[1].trans)
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        assertTrue(r.lines.none { it.trans == "기계가 옮긴 줄" })
        assertEquals("Namuwiki · LRCLIB", r.source)
        assertTrue(Lyrics.namuDiag("yuyake1")!!, Lyrics.namuDiag("yuyake1")!!.startsWith("asked again: Namuwiki's translation replaced"))
    }
}
