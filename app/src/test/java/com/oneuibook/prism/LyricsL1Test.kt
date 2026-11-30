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
}
