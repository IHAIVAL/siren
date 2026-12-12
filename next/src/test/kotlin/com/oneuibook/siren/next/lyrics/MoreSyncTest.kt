package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.ytm.YtmLyrics
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Collections
import java.util.concurrent.Executors

/**
 * 12-12 (user "프리즘도 재탐구 · 신기능도", item 1): upstream Prism's lyrics sources — LyricsPlus, BetterLyrics, Portato,
 * Unison, a YouTube Music song's own tab — read, asked only on their hosts, and ranked as word-sync backups after
 * Apple's TTML. Answers are fixtures (the cloud cannot reach the hosts).
 */
@RunWith(RobolectricTestRunner::class)
class MoreSyncTest {

    private val q = LyricsQuery("Vaundy", "踊り子", "踊り子", 214_000, key = "spotify:track:abc")

    private val lpBody = """{"type":"Word","lyrics":[
        {"time":12000,"duration":2000,"text":"","syllabus":[{"time":12000,"duration":500,"text":"お"},{"time":12500,"duration":400,"text":"ど"},
          {"time":12900,"duration":300,"text":"(ah)","isBackground":true},{"time":13000,"duration":900,"text":"り"}]},
        {"time":15000,"duration":1500,"text":"line only"}]}"""

    @Test fun lyricsPlusSyllablesWithoutBackgroundVocals() {
        val l = LyricsPlus.parse(lpBody)!!
        assertTrue(l.synced)
        assertTrue(l.wordSynced)
        assertEquals("おどり", l.lines[0].text)
        assertEquals(listOf(12_000L, 12_500L, 13_000L), l.lines[0].words!!.map { it.startMs })
        assertEquals(14_000L, l.lines[0].endMs)
        assertEquals("line only", l.lines[1].text)
        assertNull(l.lines[1].words)
        assertNull(LyricsPlus.parse("""{"lyrics":[]}"""))
        assertNull(LyricsPlus.parse("not json"))
    }

    @Test fun lyricsPlusRacesTheMirrorsAndAsksTheLastGoodOneFirst() {
        LyricsPlus.lastGood = null
        val asked = Collections.synchronizedList(ArrayList<String>())
        val good = MoreSync.LP_MIRRORS[2]
        val http = LyricsHttp { url, _, _ -> asked += url; if (java.net.URI(url).host == good) lpBody else null }
        val r = LyricsPlus(http, pool = Executors.newCachedThreadPool()).lookup(q, false)!!
        assertEquals("LyricsPlus", r.source)
        assertEquals("the server matched by the asked length", 214_000L, r.srcDurationMs)
        assertEquals(good, LyricsPlus.lastGood)
        assertEquals(good, LyricsPlus.hosts().first())
        assertEquals(MoreSync.LP_MIRRORS.toSet(), LyricsPlus.hosts().toSet())
        assertTrue(asked.all { it.startsWith("https://") && "/v2/lyrics/get?title=" in it && "&duration=214" in it })
        LyricsPlus.lastGood = null
    }

    @Test fun onlyTheirOwnHostsOverHttps() {
        assertTrue(MoreSync.allowed("https://lyrics-api.boidu.dev/getLyrics?s=a"))
        assertTrue(MoreSync.allowed("https://unison.boidu.dev/lyrics?song=a"))
        assertTrue(MoreSync.allowed("https://lyricsplus.atomix.one/v2/lyrics/get"))
        assertFalse(MoreSync.allowed("http://lyrics-api.boidu.dev/getLyrics"))
        assertFalse(MoreSync.allowed("https://evil.boidu.dev/x"))
        assertFalse(MoreSync.allowed("https://user@unison.boidu.dev/lyrics"))
        assertFalse(MoreSync.allowed("https://unison.boidu.dev:8443/lyrics"))
        assertFalse(MoreSync.allowed(null))
    }

    @Test fun betterLyricsReadsTtmlInItsJsonEnvelope() {
        val ttml = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:itunes="http://music.apple.com/lyric-ttml-internal"><body dur="3:34.100"><div>""" +
            """<p begin="12.000" end="14.000"><span begin="12.000" end="12.500">Hel</span><span begin="12.500" end="13.000">lo</span> <span begin="13.000" end="14.000">you</span></p>""" +
            """</div></body></tt>"""
        var url = ""
        val http = LyricsHttp { u, _, _ -> url = u; JSONObject().put("ttml", ttml).toString() }
        val r = BetterLyrics(http, portato = false).lookup(q, false)!!
        assertTrue(url.startsWith("https://lyrics-api.boidu.dev/getLyrics?s="))
        assertTrue("&d=214" in url)
        assertEquals("BetterLyrics", r.source)
        assertTrue(r.wordSynced)
        assertEquals("Hello you", r.lines[0].text)
        assertEquals("the file's own length", 214_100L, r.srcDurationMs)
    }

    @Test fun portatoReadsQqKaraoke() {
        var url = ""
        val body = JSONObject().put("lyrics", "[1000,2000]Hel(1000,500)lo(1500,500)\n[3000,1000]world(3000,1000)").toString()
        val r = BetterLyrics(LyricsHttp { u, _, _ -> url = u; body }, portato = true).lookup(q, false)!!
        assertTrue(url.startsWith("https://lyrics-api.boidu.dev/qq/getLyrics?s="))
        assertEquals("portato", BetterLyrics(LyricsHttp { _, _, _ -> null }, true).id)
        assertEquals("BetterLyrics Portato", r.source)
        assertEquals(listOf("Hello", "world"), r.lines.map { it.text })
        assertEquals(listOf(1000L, 1500L), r.lines[0].words!!.map { it.startMs })
    }

    @Test fun karaokeTellsYrcFromQrc() {
        val yrc = MoreSync.karaoke("[1000,2000](1000,500,0)Hel(1500,500,0)lo")!!
        assertEquals("Hello", yrc.lines[0].text)
        assertEquals(1500L, yrc.lines[0].words!![1].startMs)
        assertNull("plain LRC is not karaoke", MoreSync.karaoke("[00:01.00]Hello"))
    }

    @Test fun unisonTtmlLrcOrPlain() {
        val lrc = Unison.parse("""{"success":true,"data":{"lyrics":"[00:12.00]Hello\n[00:15.00]You","format":"lrc","syncType":"line"}}""")!!
        assertTrue(lrc.synced)
        assertEquals(15_000L, lrc.lines[1].startMs)
        val plain = Unison.parse("""{"success":true,"data":{"lyrics":"Hello\nYou","format":"lrc","syncType":"plain"}}""")!!
        assertFalse(plain.synced)
        assertNull(Unison.parse("""{"success":false}"""))
        var url = ""
        val r = Unison(LyricsHttp { u, _, _ -> url = u; """{"success":true,"data":{"lyrics":"[00:12.00]Hello","format":"lrc"}}""" }).lookup(q, false)!!
        assertTrue(url.startsWith("https://unison.boidu.dev/lyrics?song="))
        assertEquals("Unison", r.source)
    }

    @Test fun youTubeMusicTabOnlyForYouTubeMusicSongs() {
        val asked = ArrayList<String>()
        val src = YtmLyricsSource { v -> asked += v; "[00:01.00]Hi\n[00:03.00]There" }
        assertNull("a Spotify song is not asked", src.lookup(q, false))
        assertTrue(asked.isEmpty())
        val r = src.lookup(q.copy(key = "ytm:dQw4w9WgXcQ"), false)!!
        assertEquals(listOf("dQw4w9WgXcQ"), asked)
        assertTrue(r.synced)
        assertEquals("YouTube Music", r.source)
        assertEquals("the very recording", 214_000L, r.srcDurationMs)
        assertFalse(YtmLyricsSource { "Hi\nThere" }.lookup(q.copy(key = "ytm:dQw4w9WgXcQ"), false)!!.synced)
        assertNull("a bad video id is not asked", YtmLyricsSource { "x" }.lookup(q.copy(key = "ytm:bad"), false))
    }

    @Test fun youTubeMusicTabAndItsLines() {
        val next = JSONObject("""{"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[
            {"tabRenderer":{"title":"Up next"}},
            {"tabRenderer":{"title":"Lyrics","endpoint":{"browseEndpoint":{"browseId":"MPLYt_abc","params":"p1"}}}}]}}}}}""")
        assertEquals("MPLYt_abc" to "p1", YtmLyrics.tab(next))
        assertNull(YtmLyrics.tab(JSONObject("""{"contents":{}}""")))
        val timed = JSONObject("""{"contents":{"x":{"timedLyricsData":[
            {"lyricLine":"Hi","cueRange":{"startTimeMilliseconds":"61230"}},{"lyricLine":"","cueRange":{"startTimeMilliseconds":"62000"}}]}}}""")
        assertEquals("[01:01.23]Hi\n", YtmLyrics.text(timed))
        val plain = JSONObject("""{"contents":{"musicDescriptionShelfRenderer":{"description":{"runs":[{"text":"Hi\n"},{"text":"There"}]}}}}""")
        assertEquals("Hi\nThere", YtmLyrics.text(plain))
        assertNull(YtmLyrics.text(JSONObject("{}")))
    }

    @Test fun builtInOrderAndWordSyncBackupsRankOverLineSync() {
        val ids = SyncPick.default(LyricsHttp { _, _, _ -> null }, Executors.newSingleThreadExecutor()).providers.map { it.id }
        assertEquals("the lookup asks in the settings' built-in order", LyricsPrefs.SYNC, ids)
        assertEquals(listOf("apple_ttml", "lyricsplus", "betterlyrics", "portato", "unison", "ytm_lyrics", "netease", "lrclib", "qq", "kugou"), ids)
        val word = LyricsPlus.parse(lpBody)!!.copy(srcDurationMs = 214_000)
        val line = LyricsText.parse("[00:12.00]おどり\n[00:15.00]line only", "")!!.copy(srcDurationMs = 213_000)
        val ranked = SyncOrder.rank(listOf(SyncOrder.Cand(line, 6), SyncOrder.Cand(word, 1)), 214_000)
        assertEquals(1, ranked.first().order)
    }
}
