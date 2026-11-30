package com.oneuibook.prism

import android.content.Context
import android.os.Looper
import android.util.Base64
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
import java.io.IOException
import java.time.Duration
import java.util.Collections

/**
 * L1 stage 1 (docs/LYRICS_DIRECTIVE_L1.md 4.1–4.5): lyrics requests, candidate search, picked lyrics, Musixmatch,
 * sync arithmetic and per-line translation. No real network: every request goes through a fake [LyricsNet.transport].
 * All lyrics here are made-up sentences.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsL1Test {
    private lateinit var ctx: Context
    private val savedTransport = LyricsNet.transport
    private val savedAppContext = Img.appContext

    /** URLs asked, in order (thread-safe: the candidate search asks from several threads). */
    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
        asked.clear()
    }

    @After fun tearDown() {
        LyricsNet.transport = savedTransport
        Lyrics.clearCache(ctx)
        Img.appContext = savedAppContext
    }

    /** Answers by the first matching URL part; unmatched URLs get HTTP 404 (null). */
    private fun serve(vararg routes: Pair<String, String?>) {
        LyricsNet.transport = LyricsNet.Transport { url, _, _, _ ->
            asked.add(url)
            routes.firstOrNull { url.contains(it.first) }?.second
        }
    }

    private fun offline() {
        LyricsNet.transport = LyricsNet.Transport { url, _, _, _ ->
            asked.add(url)
            throw IOException("no route to host for $url")
        }
    }

    private fun idle(ms: Long) {
        var t = 0L
        while (t < ms) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); t += 16 }
    }

    /** Runs Lyrics.fetch and waits for its callback. */
    private fun fetch(t: Player.Track): Lyrics.Result? {
        var got: Lyrics.Result? = null
        var done = false
        Lyrics.fetch(t) { r -> got = r; done = true }
        var i = 0
        while (!done && i++ < 500) { Thread.sleep(10); idle(16) }
        assertTrue("lookup finished", done)
        return got
    }

    private fun track(id: String, name: String, artist: String, durMs: Long): Player.Track {
        val t = Player.Track()
        t.id = id; t.name = name; t.artist = artist; t.album = ""; t.duration = durMs
        return t
    }

    private fun onlyProvider(id: String) {
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.putBoolean(Lyrics.providerPrefKey(p), p == id)
        e.commit()
    }

    private fun allProviders() {
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
    }

    private fun b64(s: String) = Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP)

    private val lrc2 = "[00:01.00]First line of the song\n[00:05.00]Second line of the song"

    // ------------------------------------------------------------------------------------------------ L1-A

    @Test fun netEaseBothAnswerShapesAreRead() {
        val web = """{"result":{"songs":[{"id":11,"name":"Made Up Song","duration":200000,
            "artists":[{"name":"Some Band"},{"name":"Guest"}],"album":{"name":"Record"}}]},"code":200}"""
        val cloud = """{"result":{"songs":[{"id":12,"name":"Made Up Song","dt":201000,
            "ar":[{"name":"Some Band"}],"al":{"name":"Record"}}]},"code":200}"""
        val a = LyricsSearch.parseNetEaseSongs(web)!!.single()
        assertEquals("11", a.id); assertEquals(200000L, a.durationMs); assertEquals("Some Band, Guest", a.artist)
        assertEquals("Record", a.album)
        val b = LyricsSearch.parseNetEaseSongs(cloud)!!.single()
        assertEquals("12", b.id); assertEquals(201000L, b.durationMs); assertEquals("Some Band", b.artist)
        assertNull("encrypted result string", LyricsSearch.parseNetEaseSongs("""{"result":"3F2A9C...","code":200}"""))
        assertNull("no songs", LyricsSearch.parseNetEaseSongs("""{"result":{"songCount":0},"code":200}"""))
    }

    @Test fun netEaseFallsBackToCloudsearchOnce() {
        serve("search/get/web" to """{"result":"3F2A9C0B","code":200}""",
            "cloudsearch/pc" to """{"result":{"songs":[{"id":12,"name":"Made Up Song","dt":201000,"ar":[{"name":"Some Band"}]}]}}""")
        val got = LyricsSearch.netEaseSongs("Some Band Made Up Song")
        assertEquals(listOf("12"), got.map { it.id })
        assertEquals(2, asked.size)
        assertTrue(asked[1].startsWith("https://music.163.com/api/cloudsearch/pc?s=") && asked[1].endsWith("&type=1&limit=10"))
    }

    @Test fun netEaseDoesNotRetryWhenTheFirstRequestGotNoAnswer() {
        offline()
        assertTrue(LyricsSearch.netEaseSongs("Some Band Made Up Song").isEmpty())
        assertEquals("a failed request is not repeated", 1, asked.size)
    }

    @Test fun netEaseLookupStillWorksThroughTheSplitDownload() {
        onlyProvider(Lyrics.SRC_NETEASE)
        try {
            serve("search/get/web" to """{"result":{"songs":[{"id":7,"name":"Made Up Song","duration":200000,"artists":[{"name":"Some Band"}]}]}}""",
                "song/lyric?id=7&" to """{"lrc":{"lyric":"$lrc2"}}""")
            val r = fetch(track("l1a-ne", "Made Up Song", "Some Band", 200000))
            assertNotNull(r); r!!
            assertTrue(r.synced); assertEquals("NetEase", r.source)
            assertEquals(listOf("First line of the song", "Second line of the song"), r.lines.map { it.text })
        } finally { allProviders() }
    }

    @Test fun qqAndKugouLookupsStillWorkThroughTheSplitDownloads() {
        try {
            onlyProvider(Lyrics.SRC_QQ)
            serve("client_search_cp" to """{"data":{"song":{"list":[{"songmid":"m1","songname":"Made Up Song","interval":200}]}}}""",
                "fcg_query_lyric_new.fcg?songmid=m1&" to """{"lyric":"${b64(lrc2)}"}""")
            val q = fetch(track("l1a-qq", "Made Up Song", "Some Band", 200000))!!
            assertEquals("QQ Music", q.source); assertEquals(2, q.lines.size)

            onlyProvider(Lyrics.SRC_KUGOU)
            serve("krcs.kugou.com/search" to """{"candidates":[{"id":"5","accesskey":"k5","duration":200000}]}""",
                "lyrics.kugou.com/download?ver=1&client=pc&id=5&accesskey=k5&" to """{"content":"${b64(lrc2)}"}""")
            val k = fetch(track("l1a-kg", "Made Up Song", "Some Band", 200000))!!
            assertEquals("Kugou", k.source); assertEquals(2, k.lines.size)
        } finally { allProviders() }
    }

    @Test fun anOfflineLookupIsAFailureNotNoLyrics() {
        offline()
        val t = track("l1a-off", "Made Up Song", "Some Band", 200000)
        assertNull(fetch(t))
        assertTrue("remembered as failed", Lyrics.lastFailed(t.id))
        val first = asked.size
        assertTrue(first > 0)
        assertNull(fetch(t))
        assertTrue("not kept as \"no lyrics\": the next fetch asks again", asked.size > first)

        // a server answered (nothing found): "no lyrics" for 10 minutes, as before
        serve()
        assertNull(fetch(t))
        assertFalse(Lyrics.lastFailed(t.id))
        val afterAnswer = asked.size
        assertNull(fetch(t))
        assertEquals("kept as \"no lyrics\"", afterAnswer, asked.size)
    }

    @Test fun requestFailuresNeverCarryTheUrl() {
        LyricsNet.transport = LyricsNet.Transport { url, _, _, _ -> throw IOException("failed: $url") }
        try {
            LyricsNet.get("https://api.musixmatch.com/ws/1.1/track.search?apikey=SECRETKEY123", 1000)
            throw AssertionError("expected a failure")
        } catch (e: IOException) {
            assertFalse(e.message!!.contains("SECRETKEY123"))
            assertFalse(e.message!!.contains("musixmatch"))
            assertNull("the original exception (with the URL) is not kept as the cause", e.cause)
        }
    }

    // ------------------------------------------------------------------------------------------------ L1-B

    @Test fun baseTitleDropsVersionParts() {
        val cases = listOf(
            "Made Up Song (feat. Someone)" to "Made Up Song",
            "Made Up Song [Live at the Hall]" to "Made Up Song",
            "Made Up Song {Demo}" to "Made Up Song",
            "Made Up Song - 2011 Remaster" to "Made Up Song",
            "Made Up Song - Live (2020)" to "Made Up Song",
            "Made Up Song ~acoustic~" to "Made Up Song",
            "作り歌 〜TV size〜" to "作り歌",
            "作り歌 ～Short Ver.～" to "作り歌",
            "作り歌（Live）" to "作り歌",
            "作り歌［Remix］" to "作り歌",
            "作り歌【MV】" to "作り歌",
            "作り歌 〈Remix〉" to "作り歌",
            "作り歌《OST》" to "作り歌",
            "「作り歌」 (Live)" to "「作り歌」",
            "『作り歌』" to "『作り歌』",
            "Made Up Song (a (b) c)" to "Made Up Song",
            "Made-Up-Song" to "Made-Up-Song",
            "(Intro)" to "",
        )
        for ((title, want) in cases) assertEquals(title, want, LyricsSearch.baseTitle(title))
    }

    @Test fun instrumentalTitlesAreRecognised() {
        for (t in listOf("Made Up Song (Instrumental)", "Made Up Song (Inst.)", "Made Up Song (off vocal)", "Made Up Song (Karaoke)",
                "Made Up Song - Backing Track", "作り歌 (オリジナル・カラオケ)", "作り歌 (インスト)", "만든 노래 (반주)", "만든 노래 노래방"))
            assertTrue(t, LyricsSearch.isInstrumentalTitle(t))
        for (t in listOf("Made Up Song", "Instant Love", "Installation", "Made Up Song (Live)"))
            assertFalse(t, LyricsSearch.isInstrumentalTitle(t))
    }

    private fun cand(provider: String, title: String, artist: String, durMs: Long, synced: Int) =
        LyricsCandidate(provider, "$provider-$title-$durMs", title, artist, "", durMs, synced)

    @Test fun candidatesAreRankedByScore() {
        val t = "Made Up Song"; val a = "Some Band"; val d = 200_000L
        val exact = cand(Lyrics.SRC_NETEASE, t, a, 200_000, LyricsCandidate.SYNC_UNKNOWN)
        val close = cand(Lyrics.SRC_LRCLIB, t, a, 201_500, LyricsCandidate.SYNC_YES)
        val plain = cand(Lyrics.SRC_LRCLIB, t, a, 200_000, LyricsCandidate.SYNC_NO)
        val live = cand(Lyrics.SRC_QQ, "$t (Live)", a, 260_000, LyricsCandidate.SYNC_UNKNOWN)
        val contains = cand(Lyrics.SRC_QQ, "$t Extended", a, 200_000, LyricsCandidate.SYNC_UNKNOWN)
        val other = cand(Lyrics.SRC_KUGOU, "Another Tune", a, 200_000, LyricsCandidate.SYNC_UNKNOWN)
        val stranger = cand(Lyrics.SRC_KUGOU, t, "Nobody Else", 200_000, LyricsCandidate.SYNC_UNKNOWN)
        val unknownLen = cand(Lyrics.SRC_NETEASE, t, a, 0, LyricsCandidate.SYNC_UNKNOWN)
        assertEquals(0, LyricsSearch.score(t, a, d, exact))
        assertEquals(1, LyricsSearch.score(t, a, d, close))
        assertEquals(150, LyricsSearch.score(t, a, d, plain))
        assertEquals(60 + 100, LyricsSearch.score(t, a, d, live))
        assertEquals(400, LyricsSearch.score(t, a, d, contains))
        assertEquals(800, LyricsSearch.score(t, a, d, other))
        assertEquals(400, LyricsSearch.score(t, a, d, stranger))
        assertEquals(30, LyricsSearch.score(t, a, d, unknownLen))
        assertEquals(600, LyricsSearch.score(t, a, d, cand(Lyrics.SRC_QQ, t, a, 1_200_000, LyricsCandidate.SYNC_UNKNOWN)))
        val ranked = LyricsSearch.rank(t, a, d, listOf(other, live, plain, stranger, close, contains, unknownLen, exact))
        assertEquals(listOf(exact, close, unknownLen, plain, live, contains, stranger, other), ranked)
        // equal scores: LRCLIB, NetEase, QQ, Kugou, Musixmatch
        val q = cand(Lyrics.SRC_QQ, t, a, d, LyricsCandidate.SYNC_UNKNOWN)
        val m = cand(Lyrics.SRC_MUSIXMATCH, t, a, d, LyricsCandidate.SYNC_UNKNOWN)
        val l = cand(Lyrics.SRC_LRCLIB, t, a, d, LyricsCandidate.SYNC_UNKNOWN)
        val k = cand(Lyrics.SRC_KUGOU, t, a, d, LyricsCandidate.SYNC_UNKNOWN)
        assertEquals(listOf(l, q, k, m), LyricsSearch.rank(t, a, d, listOf(m, k, q, l)))
    }

    private fun lrclibItem(title: String, artist: String, durSec: Int, synced: Boolean, instrumental: Boolean = false): String {
        val s = if (synced) "\"[00:01.00]First line of the song\\n[00:05.00]Second line of the song\"" else "null"
        return """{"id":${title.length + durSec},"trackName":"$title","artistName":"$artist","albumName":"","duration":$durSec,
            "instrumental":$instrumental,"plainLyrics":"First line of the song\nSecond line of the song","syncedLyrics":$s}"""
    }

    @Test fun looseLookupTakesAnotherVersionOfTheSameSong() {
        onlyProvider(Lyrics.SRC_LRCLIB)
        try {
            serve("lrclib.net/api/search?track_name=" to "[" + listOf(
                lrclibItem("Made Up Song Extended", "Some Band", 200, true),     // title only contains the base title
                lrclibItem("Made Up Song", "Somebody Else", 200, true),          // another artist
                lrclibItem("Made Up Song", "Some Band", 200, true, instrumental = true),
                lrclibItem("Made Up Song", "Some Band", 210, false),             // plain, ranked first (closer)
                lrclibItem("Made Up Song", "Some Band", 200, true),              // synced, loaded second
            ).joinToString(",") + "]")
            val t = track("l1b-loose", "Made Up Song - Live at the Hall", "Some Band", 300_000)
            val r = LyricsSearch.loose(ctx, t, false)!!
            assertTrue("the synced one wins over the plain one loaded first", r.synced)
            assertTrue(r.loose)
            assertEquals(200_000L, r.srcDurationMs)
            assertEquals("LRCLIB", r.source)
            assertTrue("one search, by the base title", asked.single().contains("track_name=Made%20Up%20Song&artist_name=Some%20Band"))

            // same length (within 4.5 s): not a loose result
            val near = track("l1b-near", "Made Up Song (Remastered)", "Some Band", 203_000)
            assertFalse(LyricsSearch.loose(ctx, near, false)!!.loose)
        } finally { allProviders() }
    }

    @Test fun looseLookupSkipsWhatItMustNotTake() {
        onlyProvider(Lyrics.SRC_LRCLIB)
        try {
            serve("lrclib.net/api/search?track_name=" to "[" + lrclibItem("Made Up Song Extended", "Some Band", 200, true) + "]",
                "lrclib.net/api/search?q=" to "[" + lrclibItem("Made Up Song", "Somebody Else", 200, true) + "]")
            assertNull("title only contains it / other artist", LyricsSearch.loose(ctx, track("l1b-x", "Made Up Song (Live)", "Some Band", 300_000), false))
            asked.clear()
            assertNull(LyricsSearch.loose(ctx, track("l1b-inst", "Made Up Song (Instrumental)", "Some Band", 300_000), false))
            assertTrue("karaoke titles are not even looked up", asked.isEmpty())
            MainActivity.prefs(ctx).edit().putBoolean(LyricsSearch.PREF_LOOSE, false).commit()
            assertNull(LyricsSearch.loose(ctx, track("l1b-off", "Made Up Song (Live)", "Some Band", 300_000), false))
            assertTrue("switched off", asked.isEmpty())
        } finally {
            MainActivity.prefs(ctx).edit().remove(LyricsSearch.PREF_LOOSE).commit()
            allProviders()
        }
    }

    @Test fun searchCollectsCandidatesFromEachProvider() {
        serve("lrclib.net/api/search?track_name=" to "[" + lrclibItem("Made Up Song", "Some Band", 200, true) + "]",
            "search/get/web" to """{"result":{"songs":[{"id":7,"name":"Made Up Song","duration":200000,"artists":[{"name":"Some Band"}]}]}}""",
            "client_search_cp" to """{"data":{"song":{"list":[{"songmid":"m1","songname":"Made Up Song (Live)","singer":[{"name":"Some Band"}],"interval":260}]}}}""",
            "krcs.kugou.com/search" to """{"candidates":[{"id":"5","accesskey":"k5","song":"Made Up Song","singer":"Some Band","duration":200000},
                {"id":"6","accesskey":"k6","duration":200000}]}""")
        val got = LyricsSearch.searchNow(ctx, track("l1b-s", "Made Up Song", "Some Band", 200_000), null)
        assertEquals(listOf(Lyrics.SRC_LRCLIB, Lyrics.SRC_NETEASE, Lyrics.SRC_KUGOU, Lyrics.SRC_QQ), got.map { it.provider })
        assertTrue("Kugou without a title is left out", got.none { it.id == "6" })
        assertTrue("no length condition on the Kugou search", asked.first { it.contains("krcs.kugou.com") }.let { !it.contains("duration=") })
        // a candidate's lyrics
        serve("song/lyric?id=7&" to """{"lrc":{"lyric":"$lrc2"}}""")
        val r = LyricsSearch.load(ctx, got[1], false)!!
        assertEquals("NetEase", r.source); assertEquals(200_000L, r.srcDurationMs)
        val l = LyricsSearch.load(ctx, got[0], false)!!
        assertTrue(l.synced); assertEquals("LRCLIB", l.source)
    }

    @Test fun pickedLyricsWinWithoutAnyRequest() {
        val t = track("l1b-pin", "Made Up Song", "Some Band", 200_000)
        val picked = Lyrics.parse(lrc2, "")!!
        picked.source = "QQ Music"; picked.srcDurationMs = 260_000; picked.loose = true
        assertTrue(LyricsPin.write(ctx, t.id, cand(Lyrics.SRC_QQ, "Made Up Song (Live)", "Some Band", 260_000, LyricsCandidate.SYNC_YES), picked))
        serve()
        val r = fetch(t)!!
        assertTrue(asked.isEmpty())
        assertTrue(r.pinned); assertTrue(r.loose); assertEquals("QQ Music", r.source); assertEquals(260_000L, r.srcDurationMs)
        assertEquals("First line of the song", r.lines[0].text)

        Lyrics.clearCache(ctx)
        assertTrue("clearing the cache keeps picked lyrics", LyricsPin.has(ctx, t.id))
        assertTrue(fetch(t)!!.pinned)
        assertTrue(asked.isEmpty())

        // "no lyrics for this song"
        assertTrue(LyricsPin.writeNone(ctx, t.id))
        Lyrics.forget(ctx, t.id)
        assertNull(fetch(t))
        assertTrue(asked.isEmpty())
        assertTrue(LyricsPin.read(ctx, t.id)!!.none)

        // back to automatic
        assertEquals(1, LyricsPin.count(ctx))
        assertTrue(LyricsPin.remove(ctx, t.id))
        Lyrics.forget(ctx, t.id)
        assertNull(fetch(t))
        assertTrue("looked up again", asked.isNotEmpty())
        LyricsPin.writeNone(ctx, "l1b-other")
        assertEquals(1, LyricsPin.clearAll(ctx))
        assertEquals(0, LyricsPin.count(ctx))
    }

    @Test fun newResultFieldsSurviveTheDiskAndOldFilesStillRead() {
        val r = Lyrics.parse(lrc2, "")!!
        r.source = "Musixmatch"; r.loose = true; r.pinned = true; r.srcDurationMs = 123_000
        r.copyright = "Lyrics © Made Up Publisher"; r.trackingUrl = "https://tracking.example/p.gif"
        val back = Lyrics.fromJson(Lyrics.toJson("l1b-disk", r))!!
        assertTrue(back.loose); assertTrue(back.pinned); assertEquals(123_000L, back.srcDurationMs)
        assertEquals("Lyrics © Made Up Publisher", back.copyright); assertEquals("https://tracking.example/p.gif", back.trackingUrl)
        val old = org.json.JSONObject("""{"id":"x","synced":true,"src":"LRCLIB","lines":[{"t":1000,"e":0,"x":"First line of the song"}]}""")
        val o = Lyrics.fromJson(old)!!
        assertFalse(o.loose); assertFalse(o.pinned); assertEquals(0L, o.srcDurationMs); assertNull(o.copyright); assertNull(o.trackingUrl)
        assertEquals("First line of the song", o.lines[0].text)
        assertFalse("unset fields are not written", Lyrics.toJson("x", o).has("lz"))
    }

    @Test fun forgetLooksTheSongUpAgain() {
        onlyProvider(Lyrics.SRC_LRCLIB)
        try {
            serve("lrclib.net/api/get-cached" to """{"duration":200,"syncedLyrics":"$lrc2"}""")
            val t = track("l1b-forget", "Made Up Song", "Some Band", 200_000)
            assertNotNull(fetch(t))
            val n = asked.size
            assertNotNull(fetch(t))
            assertEquals("cached", n, asked.size)
            Lyrics.forget(ctx, t.id)
            assertNotNull(fetch(t))
            assertTrue("memory and disk cache dropped", asked.size > n)
        } finally { allProviders() }
    }
}
