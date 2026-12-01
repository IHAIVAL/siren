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
            serve("krcs.kugou.com/search" to """{"candidates":[{"id":"5","accesskey":"k5","song":"Made Up Song","singer":"Some Band","duration":200000}]}""",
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

    @Test fun anotherSongByTheSameArtistIsNotTaken() {
        // user 2026-12-01: a local file of Vaundy's "逆光" (a live recording) showed another Vaundy song's lyrics
        assertTrue("same artist, another title, close length", Lyrics.unrelated("Vaundy", "逆光", "忘れられない世界で", "Vaundy", true))
        assertFalse(Lyrics.unrelated("Vaundy", "逆光", "逆光", "Vaundy", false))
        assertFalse(Lyrics.unrelated("Vaundy", "逆光", "逆光 (Live)", "Vaundy", false))
        assertFalse("romanized title, close length", Lyrics.unrelated("Vaundy", "Fukakoryoku", "不可抗力", "Vaundy", true))
        assertTrue("romanized title, length unknown or far", Lyrics.unrelated("Vaundy", "Fukakoryoku", "不可抗力", "Vaundy", false))
        assertFalse("a cover: exact title, close length", Lyrics.unrelated("Some Band", "Made Up Song", "Made Up Song", "Other Band", true))
        assertTrue(Lyrics.unrelated("Some Band", "Made Up Song", "Made Up Song", "Other Band", false))
        assertTrue(Lyrics.unrelated("Some Band", "Made Up Song", "Made Up Song Extended", "Other Band", true))
        assertFalse("artist in another script", Lyrics.unrelated("IU", "Blueming", "Blueming", "아이유", false))
        assertFalse("artist unknown", Lyrics.unrelated("Some Band", "Made Up Song", "Made Up Song", "", false))
        assertTrue(Lyrics.unrelated("Some Band", "Made Up Song", "Other Song", "Other Band", true))

        onlyProvider(Lyrics.SRC_LRCLIB)
        try {
            serve("lrclib.net/api/search" to "[" + lrclibItem("Another Made Up Tune", "Some Band", 246, true) + "]")
            assertNull("no lyrics rather than another song's", fetch(track("l1-wrong", "Made Up Song", "Some Band", 246_000)))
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

    // ------------------------------------------------------------------------------------------------ L1-C

    private val mxmKey = "testkey123SECRET"
    private var fakeNow = 1_000_000_000L

    private fun mxm(status: Int, body: String = "[]") = """{"message":{"header":{"status_code":$status},"body":$body}}"""
    private val subBody = """{"subtitle":{"subtitle_body":"$lrc2","lyrics_copyright":"Lyrics © Made Up Publisher",
        "pixel_tracking_url":"http://tracking.example/p.gif"}}"""
    private val lyricsBody = """{"lyrics":{"lyrics_body":"First line of the song\nSecond line of the song\n...\n\n******* This Lyrics is NOT for Commercial use *******\n(1409623811111)",
        "lyrics_copyright":"Lyrics © Made Up Publisher","pixel_tracking_url":"https://tracking.example/l.gif"}}"""

    private fun withMusixmatch(body: () -> Unit) {
        val p = MainActivity.prefs(ctx)
        SecureVault.put(p, Lyrics.PREF_MXM_KEY, mxmKey)
        val savedClock = Musixmatch.clock
        val savedIsrc = Musixmatch.isrcLookup
        Musixmatch.clock = { fakeNow }
        Musixmatch.isrcLookup = { null }
        try { body() } finally {
            Musixmatch.clock = savedClock
            Musixmatch.isrcLookup = savedIsrc
            SecureVault.remove(p, Lyrics.PREF_MXM_KEY)
            p.edit().remove(Musixmatch.PREF_STATE).commit()
        }
    }

    private fun isrcTrack(id: String, isrc: String?): Player.Track {
        val t = track(id, "Made Up Song", "Some Band", 200_000)
        t.isrc = isrc
        return t
    }

    @Test fun musixmatchSyncedByIsrcWithCopyrightAndTracking() = withMusixmatch {
        serve("matcher.subtitle.get?track_isrc=" to mxm(200, subBody))
        val r = Musixmatch.lookup(ctx, isrcTrack("l1c-isrc", "ZZZZZ2600001"), "Some Band", "Made Up Song", 200_000)!!
        assertTrue(r.synced); assertEquals("Musixmatch", r.source)
        assertEquals("Lyrics © Made Up Publisher", r.copyright)
        assertEquals("https://tracking.example/p.gif", r.trackingUrl)
        assertEquals(1, asked.size)
        assertTrue(asked[0].contains("track_isrc=ZZZZZ2600001")); assertFalse(asked[0].contains("q_track"))
        assertTrue(Musixmatch.syncConfirmed(ctx))
    }

    @Test fun musixmatchWithoutSyncedLyricsSkipsSubtitleCallsAfterwards() = withMusixmatch {
        serve("matcher.subtitle.get" to mxm(403), "matcher.lyrics.get" to mxm(200, lyricsBody))
        val t = track("l1c-free", "Made Up Song", "Some Band", 200_000)
        val r = Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000)!!
        assertFalse(r.synced); assertEquals("Musixmatch (일부)", r.source)
        assertEquals(listOf("First line of the song", "Second line of the song", "..."), r.lines.map { it.text })
        assertEquals("https://tracking.example/l.gif", r.trackingUrl)
        assertEquals(2, asked.size)
        assertTrue(Musixmatch.syncMissing(ctx))
        asked.clear()
        assertNotNull(Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000))
        assertEquals("one call once \"no synced lyrics\" is known", 1, asked.size)
        assertTrue(asked[0].contains("matcher.lyrics.get"))
        fakeNow += Musixmatch.NO_SUBTITLES_MS + 1
        asked.clear()
        Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000)
        assertTrue("asked again after 7 days", asked[0].contains("matcher.subtitle.get"))
    }

    @Test fun musixmatchQuotaPausesCallsForSixHours() = withMusixmatch {
        serve("matcher.subtitle.get" to mxm(402))
        val t = track("l1c-402", "Made Up Song", "Some Band", 200_000)
        assertNull(Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000))
        assertEquals(1, asked.size)
        asked.clear()
        fakeNow += Musixmatch.LIMIT_PAUSE_MS - 1
        assertNull(Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000))
        assertTrue(Musixmatch.candidates(ctx, "Some Band", "Made Up Song", null).isEmpty())
        assertTrue("no calls during the pause", asked.isEmpty())
        fakeNow += 2
        Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000)
        assertTrue(asked.isNotEmpty())
    }

    @Test fun musixmatchWrongKeyStopsUntilTheKeyChanges() = withMusixmatch {
        serve("matcher.subtitle.get" to mxm(401), "matcher.lyrics.get" to mxm(401))
        val t = track("l1c-401", "Made Up Song", "Some Band", 200_000)
        assertNull(Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000))
        assertEquals(2, asked.size)
        asked.clear()
        assertNull(Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000))
        assertTrue(asked.isEmpty())
        val state = MainActivity.prefs(ctx).getString(Musixmatch.PREF_STATE, "")!!
        assertFalse("the key itself is not stored in the state", state.contains(mxmKey))
        SecureVault.put(MainActivity.prefs(ctx), Lyrics.PREF_MXM_KEY, "anotherKey456")
        serve("matcher.subtitle.get" to mxm(200, subBody))
        assertNotNull(Musixmatch.lookup(ctx, t, "Some Band", "Made Up Song", 200_000))
        assertTrue("a new key clears what was remembered", asked.isNotEmpty())
    }

    @Test fun musixmatchFallsBackToTitleWhenTheIsrcIsNotFound() = withMusixmatch {
        serve("track_isrc=" to mxm(404), "matcher.subtitle.get?q_track=" to mxm(404), "matcher.lyrics.get?q_track=" to mxm(200, lyricsBody))
        val r = Musixmatch.lookup(ctx, isrcTrack("l1c-404", "ZZZZZ2600002"), "Some Band", "Made Up Song", 200_000)
        assertNotNull(r)
        assertEquals("at most 4 calls", 4, asked.size)
        assertTrue(asked[0].contains("matcher.subtitle.get?track_isrc=")); assertTrue(asked[1].contains("matcher.subtitle.get?q_track="))
        assertTrue(asked[2].contains("matcher.lyrics.get?track_isrc=")); assertTrue(asked[3].contains("matcher.lyrics.get?q_track="))
        for (u in asked) assertTrue(u.contains("apikey="))
    }

    @Test fun musixmatchIsrcComesFromTheTrackOrOneWebApiCall() = withMusixmatch {
        val t = Player.Track.from(org.json.JSONObject("""{"id":"sp1","name":"Made Up Song","duration_ms":200000,"external_ids":{"isrc":"ZZZZZ2600003"}}"""))
        assertEquals("ZZZZZ2600003", Musixmatch.isrcOf(t))
        var lookups = 0
        Musixmatch.isrcLookup = { id -> lookups++; if (id == "sp2") "ZZZZZ2600004" else null }
        val t2 = track("sp2", "Made Up Song", "Some Band", 200_000)
        assertEquals("ZZZZZ2600004", Musixmatch.isrcOf(t2))
        assertEquals("ZZZZZ2600004", Musixmatch.isrcOf(t2))
        assertEquals("asked once while the app runs", 1, lookups)
        val local = track("local:5", "Made Up Song", "Some Band", 200_000)
        assertNull("device songs have no ISRC", Musixmatch.isrcOf(local))
        assertEquals(1, lookups)
    }

    @Test fun musixmatchCandidatesAndCheck() = withMusixmatch {
        serve("track.search?q_track=" to mxm(200, """{"track_list":[{"track":{"commontrack_id":901,"track_name":"Made Up Song",
                "artist_name":"Some Band","album_name":"Record","track_length":201,"has_subtitles":1}},{"track":{"commontrack_id":0}}]}"""),
            "track.subtitle.get?commontrack_id=901" to mxm(200, subBody))
        val cs = Musixmatch.candidates(ctx, "Some Band", "Made Up Song", null)
        val c = cs.single()
        assertEquals("901", c.id); assertEquals(201_000L, c.durationMs); assertEquals(LyricsCandidate.SYNC_YES, c.synced)
        assertTrue(asked[0].contains("page_size=10") && asked[0].contains("f_has_lyrics=1"))
        val r = LyricsSearch.load(ctx, c, false)!!
        assertTrue(r.synced); assertEquals(201_000L, r.srcDurationMs)

        serve("track.search" to mxm(200, """{"track_list":[]}"""), "matcher.subtitle.get" to mxm(403))
        assertEquals(Musixmatch.Check.OK_SYNC_UNKNOWN, Musixmatch.checkNow(ctx, null))
        asked.clear()
        assertEquals(Musixmatch.Check.OK_NO_SYNC, Musixmatch.checkNow(ctx, track("l1c-chk", "Made Up Song", "Some Band", 200_000)))
        assertEquals("at most 2 calls", 2, asked.size)
        serve("track.search" to mxm(200, """{"track_list":[]}"""), "matcher.subtitle.get" to mxm(200, subBody))
        assertEquals(Musixmatch.Check.OK_SYNC, Musixmatch.checkNow(ctx, track("l1c-chk", "Made Up Song", "Some Band", 200_000)))
        serve("track.search" to mxm(402))
        assertEquals(Musixmatch.Check.LIMIT, Musixmatch.checkNow(ctx, null))
        serve("track.search" to mxm(401))
        assertEquals(Musixmatch.Check.BAD_KEY, Musixmatch.checkNow(ctx, null))
        offline()
        assertEquals(Musixmatch.Check.FAILED, Musixmatch.checkNow(ctx, null))
    }

    @Test fun musixmatchRunsInTheLookupThroughLyrics() = withMusixmatch {
        onlyProvider(Lyrics.SRC_MUSIXMATCH)
        try {
            serve("matcher.subtitle.get" to mxm(200, subBody))
            val r = fetch(track("l1c-fetch", "Made Up Song", "Some Band", 200_000))!!
            assertEquals("Musixmatch", r.source); assertEquals("Lyrics © Made Up Publisher", r.copyright)
        } finally { allProviders() }
    }

    // ------------------------------------------------------------------------------------------------ L1-D

    private val dur = 300_000L
    private fun la(vararg v: Long) = v
    private fun shown(p: Long, rate: Double = 1.0, nudge: Long = 0, ap: LongArray = la(), al: LongArray = la()) =
        LyricsSync.lyricsTime(p, rate, nudge, ap, al, ap.size)
    private fun seek(l: Long, rate: Double = 1.0, nudge: Long = 0, ap: LongArray = la(), al: LongArray = la(), d: Long = dur) =
        LyricsSync.playbackTime(l, rate, nudge, ap, al, ap.size, d)

    /** docs/LYRICS_DIRECTIVE_L1.md 4.4 D6, every row. */
    @Test fun syncArithmeticMatchesTheDirectiveTable() {
        assertEquals(4000L, shown(6000, nudge = -2000)); assertEquals(12000L, seek(10000, nudge = -2000))

        val a1p = la(42000); val a1l = la(30000)
        assertEquals(listOf(30000L, 38000L, 0L), listOf(42000L, 50000L, 10000L).map { shown(it, ap = a1p, al = a1l) })
        assertEquals(listOf(42000L, 72000L, 12000L), listOf(30000L, 60000L, 0L).map { seek(it, ap = a1p, al = a1l) })

        val a2p = la(12000, 100000); val a2l = la(10000, 80000)
        assertEquals(listOf(48000L, 80000L, 90000L), listOf(50000L, 100000L, 110000L).map { shown(it, ap = a2p, al = a2l) })
        assertEquals(listOf(50000L, 87000L, 7000L), listOf(48000L, 85000L, 5000L).map { seek(it, ap = a2p, al = a2l) })

        assertEquals(100000L, shown(80000, rate = 1.25)); assertEquals(80000L, seek(100000, rate = 1.25, d = 160000))

        assertEquals(1.25, LyricsSync.rateFromAnchors(la(10000, 130000), la(12000, 162000), 2)!!, 1e-9)

        val a3p = la(0, 60000); val a3l = la(0, 90000)
        assertEquals(listOf(59000L, 90000L), listOf(59000L, 60000L).map { shown(it, ap = a3p, al = a3l) })
        assertEquals(listOf(59999L, 65000L), listOf(75000L, 95000L).map { seek(it, ap = a3p, al = a3l) })

        val a4p = la(20000, 150000); val a4l = la(20000, 60000)
        assertEquals(listOf(100000L, 70000L), listOf(100000L, 160000L).map { shown(it, ap = a4p, al = a4l) })
        assertEquals(70000L, seek(70000, ap = a4p, al = a4l))

        assertEquals(86000L, shown(90000, rate = 1.1, ap = la(30000), al = la(20000)))
        assertEquals(90000L, seek(86000, rate = 1.1, ap = la(30000), al = la(20000)))
    }

    private fun lyrics(n: Int, source: String = "LRCLIB"): Lyrics.Result {
        val r = Lyrics.Result(); r.synced = true; r.source = source
        for (i in 0 until n) r.lines.add(Lyrics.Line(i * 10_000L, "Made up line $i"))
        return r
    }

    private fun clearSync(id: String) {
        LyricsSync.reset(ctx, id)
        LyricsSync.invalidate(id)
    }

    @Test fun anchorsAreStoredAgainstTheNudge() {
        val id = "l1d-anchor"; val r = lyrics(20)
        try {
            Lyrics.setSyncOffsetMs(ctx, id, 500)
            assertTrue(LyricsSync.anchorHere(ctx, id, r, 30000, 42000))
            assertEquals(29500L, LyricsSync.anchors(ctx, id, r).single()[1])
            assertEquals(30000L, LyricsSync.lyricsPos(ctx, id, r, 42000))
            assertEquals("seek lands on the tapped line", 42000L, LyricsSync.seekPos(ctx, id, r, 30000, dur))
        } finally { clearSync(id) }
    }

    @Test fun anchorReplacementRulesAndLimit() {
        val id = "l1d-limit"; val r = lyrics(40)
        try {
            assertTrue(LyricsSync.anchorHere(ctx, id, r, 10000, 12000))
            assertTrue("within 1.5 s: replaces", LyricsSync.anchorHere(ctx, id, r, 20000, 13000))
            assertEquals(listOf(13000L), LyricsSync.anchors(ctx, id, r).map { it[0] })
            assertTrue("same lyrics time: replaces", LyricsSync.anchorHere(ctx, id, r, 20000, 50000))
            assertEquals(listOf(50000L), LyricsSync.anchors(ctx, id, r).map { it[0] })
            assertTrue("going back in the lyrics is fine", LyricsSync.anchorHere(ctx, id, r, 5000, 80000))
            assertEquals(listOf(50000L, 80000L), LyricsSync.anchors(ctx, id, r).map { it[0] })
            for (i in 2 until 16) assertTrue(LyricsSync.anchorHere(ctx, id, r, 100_000L + i * 1000, 100_000L + i * 5000))
            assertEquals(16, LyricsSync.anchorCount(ctx, id, r))
            assertFalse("17th refused", LyricsSync.anchorHere(ctx, id, r, 390_000, 290_000))
            assertEquals(16, LyricsSync.anchorCount(ctx, id, r))
            assertTrue("replacing still works when full", LyricsSync.anchorHere(ctx, id, r, 390_000, 80_500))
            assertEquals(16, LyricsSync.anchorCount(ctx, id, r))
            val ps = LyricsSync.anchors(ctx, id, r).map { it[0] }
            assertEquals("kept in playback order", ps.sorted(), ps)
        } finally { clearSync(id) }
    }

    @Test fun rangesAreClamped() {
        val id = "l1d-range"; val r = lyrics(10)
        try {
            Lyrics.setSyncOffsetMs(ctx, id, 90_000)
            assertEquals(60_000L, LyricsSync.nudge(ctx, id))
            LyricsSync.addNudge(ctx, id, -200_000)
            assertEquals(-60_000L, LyricsSync.nudge(ctx, id))
            LyricsSync.reset(ctx, id)
            repeat(250) { LyricsSync.stepRate(ctx, id, r, true) }
            assertEquals(2.0, LyricsSync.rate(ctx, id, r), 1e-9)
            repeat(400) { LyricsSync.stepRate(ctx, id, r, false) }
            assertEquals(0.5, LyricsSync.rate(ctx, id, r), 1e-9)
            LyricsSync.resetRate(ctx, id, r)
            LyricsSync.stepRate(ctx, id, r, true)
            assertEquals(1.005, LyricsSync.rate(ctx, id, r), 1e-9)
        } finally { clearSync(id) }
    }

    @Test fun rateFromLengthOrAnchors() {
        assertEquals(1.25, LyricsSync.rateFromLength(200_000, 160_000)!!, 1e-9)
        assertNull("under 1 % apart", LyricsSync.rateFromLength(200_000, 199_000))
        assertNull("too short", LyricsSync.rateFromLength(25_000, 20_000))
        assertNull("out of range", LyricsSync.rateFromLength(500_000, 160_000))
        assertNull("anchors too close", LyricsSync.rateFromAnchors(la(10000, 35000), la(10000, 40000), 2))
        assertNull("one anchor", LyricsSync.rateFromAnchors(la(10000), la(10000), 1))

        val id = "l1d-rate"; val r = lyrics(30); r.srcDurationMs = 200_000
        try {
            assertTrue(LyricsSync.applyRateFromLength(ctx, id, r, 160_000))
            assertEquals(100_000L, LyricsSync.lyricsPos(ctx, id, r, 80_000))
            LyricsSync.resetRate(ctx, id, r)
            LyricsSync.anchorHere(ctx, id, r, 12000, 10000)
            LyricsSync.anchorHere(ctx, id, r, 162000, 130000)
            assertTrue(LyricsSync.applyRateFromAnchors(ctx, id, r))
            assertEquals(1.25, LyricsSync.rate(ctx, id, r), 1e-9)
            assertEquals("only the first anchor stays", listOf(10000L), LyricsSync.anchors(ctx, id, r).map { it[0] })
        } finally { clearSync(id) }
    }

    @Test fun otherLyricsIgnoreRateAndAnchorsButKeepTheNudge() {
        val id = "l1d-fp"; val a = lyrics(20); val b = lyrics(25, "NetEase")
        try {
            Lyrics.setSyncOffsetMs(ctx, id, -2000)
            LyricsSync.stepRate(ctx, id, a, true)
            LyricsSync.anchorHere(ctx, id, a, 30000, 42000)
            assertTrue(LyricsSync.isAdjusted(ctx, id, a))
            assertEquals(4000L, LyricsSync.lyricsPos(ctx, id, b, 6000))
            assertEquals(12000L, LyricsSync.seekPos(ctx, id, b, 10000, dur))
            assertEquals(0, LyricsSync.anchorCount(ctx, id, b))
            assertEquals(1.0, LyricsSync.rate(ctx, id, b), 1e-9)
            assertTrue("the nudge alone counts as adjusted", LyricsSync.isAdjusted(ctx, id, b))
            Lyrics.setSyncOffsetMs(ctx, id, 0)
            assertFalse(LyricsSync.isAdjusted(ctx, id, b))
            assertTrue(LyricsSync.isAdjusted(ctx, id, a))
            // survives a reload from the settings
            LyricsSync.invalidate(id)
            assertEquals(1, LyricsSync.anchorCount(ctx, id, a))
        } finally { clearSync(id) }
    }

    @Test fun undoResetCountAndSummary() {
        val id = "l1d-undo"; val r = lyrics(20)
        try {
            assertFalse(LyricsSync.isAdjusted(ctx, id, r))
            LyricsSync.addNudge(ctx, id, 1200)
            LyricsSync.stepRate(ctx, id, r, true)
            LyricsSync.anchorHere(ctx, id, r, 30000, 42000)
            LyricsSync.anchorHere(ctx, id, r, 90000, 99000)
            assertEquals("+1.2초 · 100.5% · 기준점 2", LyricsSync.summary(ctx, id, r, "초", "기준점"))
            assertTrue(LyricsSync.undo(ctx, id))
            assertEquals(1, LyricsSync.anchorCount(ctx, id, r))
            assertTrue(LyricsSync.undo(ctx, id))
            assertTrue(LyricsSync.undo(ctx, id))
            assertEquals(1.0, LyricsSync.rate(ctx, id, r), 1e-9)
            assertEquals(1200L, LyricsSync.nudge(ctx, id))
            assertEquals("+1.2s · 100.0%", LyricsSync.summary(ctx, id, r, "s", "anchors"))
            assertEquals("-0.5s · 104.5% · anchors 3", LyricsSync.summary(-500, 1.045, 3, "s", "anchors"))
            LyricsSync.useAsIs(ctx, "l1d-undo2", r)
            assertTrue(LyricsSync.isAdjusted(ctx, "l1d-undo2", r))
            assertEquals(2, LyricsSync.adjustedCount(ctx))
            LyricsSync.reset(ctx, id)
            assertFalse(LyricsSync.isAdjusted(ctx, id, r))
            assertFalse(MainActivity.prefs(ctx).contains("lyr_off_$id"))
            assertEquals(1, LyricsSync.resetAll(ctx))
            assertEquals(0, LyricsSync.adjustedCount(ctx))
        } finally { clearSync(id); clearSync("l1d-undo2") }
    }

    @Test fun anOldNudgeOnlySongStillWorks() {
        val id = "l1d-old"; val r = lyrics(5)
        try {
            MainActivity.prefs(ctx).edit().putLong("lyr_off_$id", -2000L).commit()
            LyricsSync.invalidate(id)
            assertEquals(4000L, LyricsSync.lyricsPos(ctx, id, r, 6000))
            assertEquals(12000L, LyricsSync.seekPos(ctx, id, r, 10000, dur))
            assertEquals(-2000L, Lyrics.syncOffsetMs(ctx, id))
        } finally { clearSync(id) }
    }

    // ------------------------------------------------------------------------------------------------ L1-E1

    @Test fun lineLanguageIsJudgedPerLine() {
        assertEquals("ja", LocalTranslate.lineLang("つくった歌の一行目", "en"))
        assertEquals("ja", LocalTranslate.lineLang("世界", "ja"))
        assertEquals("zh", LocalTranslate.lineLang("世界", "zh"))
        assertEquals("zh", LocalTranslate.lineLang("世界", "en"))
        assertEquals("en", LocalTranslate.lineLang("Made up line in English", "ja"))
        assertEquals("ko", LocalTranslate.lineLang("만든 노래 first line", "ja"))
        assertEquals("ja", LocalTranslate.lineLang("♪ ~ !!", "ja"))
        assertEquals("ja", LocalTranslate.lineLang("Made up 世界", "ja"))
    }

    @Test fun mixedLyricsAreTranslatedInGroupsAndKeepTheirOrder() {
        val lines = listOf("つくった歌の一行目", "Made up line in English", "世界の二行目", "만든 노래", "♪♪", "Another made up line")
        val calls = ArrayList<String>()
        val fake = LocalTranslator { texts, from, to -> calls.add("$from>$to:${texts.size}"); texts.map { "[$from]$it" } }
        val out = LocalTranslate.byLine(lines, "ja", "ko", fake)
        assertEquals(listOf("ja>ko:3", "en>ko:2"), calls)
        assertEquals(listOf("[ja]つくった歌の一行目", "[en]Made up line in English", "[ja]世界の二行目", null, "[ja]♪♪", "[en]Another made up line"), out)
    }

    @Test fun oneFailedGroupKeepsTheOthers() {
        val lines = listOf("つくった歌の一行目", "Made up line in English")
        val fake = LocalTranslator { texts, from, _ -> if (from == "en") throw IllegalStateException("no model") else texts.map { "x$it" } }
        assertEquals(listOf("xつくった歌の一行目", null), LocalTranslate.byLine(lines, "ja", "ko", fake))
        val short = LocalTranslator { _, _, _ -> emptyList() }
        assertEquals("a wrong-sized answer is not used", listOf(null, null), LocalTranslate.byLine(lines, "ja", "ko", short))
    }

    // ------------------------------------------------------------------------------------------------ device feedback 2026-12-01

    @Test fun aLiveRecordingGetsTheStudioLyricsAsAnotherVersion() {
        onlyProvider(Lyrics.SRC_LRCLIB)
        try {
            serve("lrclib.net/api/search?track_name=" to "[" + lrclibItem("Made Up Song", "Some Band", 200, true) + "]")
            val t = track("l1f-live", "Made Up Song - Live at the Hall", "Some Band", 300_000)
            val r = fetch(t)!!
            assertTrue("found by the loose lookup", r.loose)
            assertTrue(r.synced)
            // shown without timing, under a note, until its sync is adjusted (forDisplay; the note is a string resource);
            // the result itself is left as it is
            val shown = Lyrics.withoutTiming(t.id, r, "(made-up note)")
            assertFalse(shown.synced)
            assertEquals("(made-up note)", shown.lines[0].text)
            assertEquals(r.lines.size + 1, shown.lines.size)
            assertTrue(r.synced)
            // same length: shown as it is
            val same = lyrics(3); same.loose = false
            assertTrue(Lyrics.forDisplay(ctx, "l1f-same", same) === same)
        } finally { allProviders() }
    }

    @Test fun kanaBecomesHangul() {
        assertEquals("츠쿳타 우타", LyricsPron.kanaToHangul("つくった うた"))
        assertEquals("샤신", LyricsPron.kanaToHangul("しゃしん"))
        assertEquals("쿄우", LyricsPron.kanaToHangul("きょう"))
        assertEquals("촛토", LyricsPron.kanaToHangul("ちょっと"))
        assertEquals("판", LyricsPron.kanaToHangul("ファン"))
        assertEquals("티", LyricsPron.kanaToHangul("ティ"))
        assertEquals("라라라, 나나", LyricsPron.kanaToHangul("ららら、なな"))
        assertNull("kanji: the reading is unknown", LyricsPron.kanaToHangul("世界のうた"))
        assertNull("no kana", LyricsPron.kanaToHangul("Made up line"))
    }

    @Test fun romajiBecomesHangul() {
        assertEquals("츠쿳타 우타", LyricsPron.romajiToHangul("tsukutta uta"))
        assertEquals("콘나 세카이", LyricsPron.romajiToHangul("Konna sekai"))
        assertEquals("키미 토 보쿠", LyricsPron.romajiToHangul("kimi to boku"))
        assertEquals("신분", LyricsPron.romajiToHangul("shimbun"))
        assertEquals("콘야", LyricsPron.romajiToHangul("kon'ya"))
        assertEquals("NetEase's syllable-split romaji is read together", "멘도우요리모", LyricsPron.romajiToHangul("me n do u yo ri mo"))
        assertEquals("타베레나이유에니", LyricsPron.romajiToHangul("ta be re na i yu e ni"))
        assertEquals("an English word stays as it is", "키미 love", LyricsPron.romajiToHangul("kimi love"))
        assertNull("nothing readable", LyricsPron.romajiToHangul("..."))
    }

    @Test fun pronunciationLinesComeFromRomajiOrKanaOnly() {
        val r = Lyrics.Result(); r.synced = true
        r.lines.add(Lyrics.Line(1000L, "世界のうた"))          // kanji: from the romaji line
        r.lines.add(Lyrics.Line(5000L, "ららら"))              // kana only
        r.lines.add(Lyrics.Line(9000L, "Made up line"))       // English: none
        r.lines.add(Lyrics.Line(13000L, "空のうた"))           // kanji with no romaji near it: none
        val roma = Lyrics.Result(); roma.synced = true
        roma.lines.add(Lyrics.Line(1100L, "sekai no uta"))
        roma.lines.add(Lyrics.Line(5000L, "rarara"))
        roma.lines.add(Lyrics.Line(9000L, "Made up line"))
        assertTrue(LyricsPron.fill(r, roma))
        assertEquals(listOf("세카이 노 우타", "라라라", null, null), r.lines.map { it.pron })
        // kept in the disk format
        val back = Lyrics.fromJson(Lyrics.toJson("x", r))!!
        assertEquals("세카이 노 우타", back.lines[0].pron)
        assertNull(back.lines[2].pron)
        // not Japanese: nothing
        val en = lyrics(3)
        assertFalse(LyricsPron.fill(en, null))
    }

    @Test fun keptTranslationsSurviveAndStayBounded() {
        val dir = java.nio.file.Files.createTempDirectory("tm").toFile()
        LyricsTransMemory.dirForTest = dir
        try {
            LyricsTransMemory.clear(null)
            LyricsTransMemory.putAll(null, "google", "ko", mapOf("Made up line" to "지어낸 줄", "Blank" to " "))
            assertEquals("지어낸 줄", LyricsTransMemory.get(null, "google", "ko", "Made up line"))
            assertNull("another engine is asked again", LyricsTransMemory.get(null, "deepl", "ko", "Made up line"))
            assertNull("another language too", LyricsTransMemory.get(null, "google", "ja", "Made up line"))
            assertNull("an empty answer is not kept", LyricsTransMemory.get(null, "google", "ko", "Blank"))
            // read again from the file (as after the app restarts)
            LyricsTransMemory.dropLoaded()
            assertEquals("지어낸 줄", LyricsTransMemory.get(null, "google", "ko", "Made up line"))
            // bounded: the oldest go first, a line just used stays
            val many = LinkedHashMap<String, String>()
            for (i in 0 until LyricsTransMemory.MAX) many["line $i"] = "줄 $i"
            LyricsTransMemory.get(null, "google", "ko", "Made up line")
            LyricsTransMemory.putAll(null, "google", "ko", many)
            assertEquals(LyricsTransMemory.MAX, LyricsTransMemory.size(null))
            assertNull(LyricsTransMemory.get(null, "google", "ko", "Made up line"))
            assertEquals("줄 0", LyricsTransMemory.get(null, "google", "ko", "line 0"))
            LyricsTransMemory.clear(null)
            LyricsTransMemory.dropLoaded()
            assertEquals(0, LyricsTransMemory.size(null))
        } finally {
            LyricsTransMemory.clear(null)
            LyricsTransMemory.dirForTest = null
            dir.deleteRecursively()
        }
    }

    /**
     * User 2026-12-01 (Namuwiki's own lines over the app's): a Japanese song on Namuwiki is written in threes, the
     * original, how it sounds in Hangul, the Korean translation. Both Korean lines are kept: the translation as the
     * line's translation and the first one as its pronunciation, which then wins over the app's own.
     */
    @Test fun namuwikiThreeLineBlocksKeepPronunciationAndTranslation() {
        val lines = listOf(
            "ねぇ今日はどうかな", "네- 쿄-와 도-카나", "있잖아, 오늘은 어떨까",
            "そう少しだけ眠い", "소- 스코시다케 네무이", "그래, 조금 졸려",
            "空はまだ青いまま", "소라와 마다 아오이 마마", "하늘은 아직 파란 채",
            "えっ？", "엣?", "어?",
            "歩いていこう", "아루이테 이코-", "걸어가자")
        assertTrue("a translated layout", Lyrics.isTranslationLayout(lines))
        val m = Lyrics::class.java.getDeclaredMethod("extractPairsFromSequentialLines", List::class.java, List::class.java)
        m.isAccessible = true
        val pairs = ArrayList<Array<String>>()
        m.invoke(null, lines, pairs)
        assertEquals(5, pairs.size)
        assertEquals("있잖아, 오늘은 어떨까", pairs[0][1])
        assertEquals("네- 쿄-와 도-카나", pairs[0][2])
        val r = Lyrics.Result()
        r.synced = true
        r.lines.add(Lyrics.Line(1000, "ねぇ今日はどうかな"))
        r.lines.add(Lyrics.Line(4000, "そう少しだけ眠い"))
        r.lines[0].pron = "네에쿄우와도우카나"   // the app's own, made before
        assertEquals(2, Lyrics.applyNamuwikiPairs(r, pairs))
        assertEquals("있잖아, 오늘은 어떨까", r.lines[0].trans)
        assertEquals("Namuwiki's pronunciation wins", "네- 쿄-와 도-카나", r.lines[0].pron)
        assertEquals("소- 스코시다케 네무이", r.lines[1].pron)
    }

    /**
     * User 2026-12-01: on the device SPECIALZ (King Gnu) gave "article found, 0 translated lines": the article was
     * read but nothing came out. Namuwiki writes a translated song's lyrics in a few ways, all handled here:
     * straight in a "가사" section's table cell (no foldout), in its own {@code <dt>[ 가사 보기 ]</dt><dd>} folding
     * box, and one line per table row. These pages are written by hand from those formats (namu.wiki can't be
     * reached from the build machine), not saved copies of the real articles.
     */
    @Test fun namuwikiLyricsInASectionCellWithoutAFoldout() {
        val html = """<html><head><title>SPECIALZ - 나무위키</title></head><body>
            <h1>SPECIALZ</h1><h2><a>1.</a> 개요<span>[편집]</span></h2><div>King Gnu의 싱글. 작사 작곡 츠네타 다이키.</div>
            <h2><a>4.</a> <span id="가사">가사</span></h2>
            <div><table><tbody><tr><td><div>
              <ruby>濁<rp>(</rp><rt>にご</rt><rp>)</rp></ruby>った<ruby>瞳<rt>め</rt></ruby>で<br><span style="color:gray">니곳타 메데</span><br>흐려진 눈으로<br><br>
              Unique, special<br><span style="color:gray">유니크, 스페셜</span><br>유일무이하고 특별한<br><br>
              <span>今夜</span>だけは<br><span style="color:gray">콘야다케와</span><br>오늘 밤만큼은<br><br>
              You are my special<br>너는 나의 특별한 사람<br><br>
              誰にも渡さない<br><span style="color:gray">다레니모 와타사나이</span><br>누구에게도 넘기지 않아<br>
            </div></td></tr></tbody></table></div>
            <h2><a>5.</a> 여담</h2><div>Ado가 커버했다. 발매 2023년.</div></body></html>"""
        val pairs = Lyrics.parseNamuwikiHtml(html, "SPECIALZ")
        assertEquals(5, pairs.size)
        assertEquals("濁った瞳で", pairs[0][0])
        assertEquals("흐려진 눈으로", pairs[0][1])
        assertEquals("니곳타 메데", pairs[0][2])
        assertEquals("You are my special", pairs[3][0])
        assertEquals("an English line with only a translation has no pronunciation", 2, pairs[3].size)
        assertTrue("not shown as plain lyrics as well", Lyrics.parseNamuwikiPlainLines(html, "SPECIALZ").isEmpty())
    }

    @Test fun namuwikiLyricsInADtFoldingBox() {
        val html = """<html><head><title>美電球 - 나무위키</title></head><body>
            <h2>2. 가사</h2>
            <dl class="wiki-folding"><dt><span>[ 가사 보기 ]</span></dt><dd><div class="x">
              <div>明かりを灯して</div><div>아카리오 토모시테</div><div>불빛을 밝히고</div>
              <div>君の顔を見る</div><div>키미노 카오오 미루</div><div>너의 얼굴을 봐</div>
              <div>綺麗な電球</div><div>키레이나 덴큐-</div><div>아름다운 전구</div>
              <div>消えないで</div><div>키에나이데</div><div>꺼지지 말아줘</div>
            </div></dd></dl>
            <h2>3. 여담</h2></body></html>"""
        val pairs = Lyrics.parseNamuwikiHtml(html, "美電球")
        assertEquals(4, pairs.size)
        assertEquals("明かりを灯して", pairs[0][0])
        assertEquals("불빛을 밝히고", pairs[0][1])
        assertEquals("아카리오 토모시테", pairs[0][2])
        assertEquals("꺼지지 말아줘", pairs[3][1])
    }

    @Test fun namuwikiLyricsOneLinePerTableRow() {
        val rows = listOf(
            "1リッター分の愛をこめて", "이치릿타-분노 아이오 코메테", "1리터만큼의 사랑을 담아",
            "君に届けたいんだ", "키미니 토도케타인다", "너에게 전하고 싶어",
            "溢れそうなこの気持ち", "아후레소-나 코노 키모치", "넘쳐흐를 것 같은 이 마음",
            "こぼさないように", "코보사나이 요-니", "흘리지 않도록")
        val table = rows.joinToString("") { "<tr><td>$it</td></tr>" }
        val html = """<html><head><title>1リッター分の愛をこめて - 나무위키</title></head><body>
            <h2>3. 가사</h2><table>$table</table><h2>4. 여담</h2></body></html>"""
        val pairs = Lyrics.parseNamuwikiHtml(html, "1リッター分の愛をこめて")
        assertEquals(4, pairs.size)
        assertEquals("1リッター分の愛をこめて", pairs[0][0])
        assertEquals("1리터만큼의 사랑을 담아", pairs[0][1])
        assertEquals("이치릿타-분노 아이오 코메테", pairs[0][2])
        assertEquals("흘리지 않도록", pairs[3][1])
    }

    @Test fun namuwikiKoreanSongSectionStaysPlainLyrics() {
        val html = """<html><head><title>노래 - 나무위키</title></head><body>
            <h2>2. 가사</h2><div>
              Look at me go<br>재미 좀 볼 빛나는 나<br>오늘도 달려가<br>Yeah yeah<br>멈추지 않아<br>끝까지 가볼래<br>
            </div><h2>3. 여담</h2></body></html>"""
        assertTrue(Lyrics.parseNamuwikiHtml(html, "노래").isEmpty())
        assertEquals(6, Lyrics.parseNamuwikiPlainLines(html, "노래").size)
    }
}
