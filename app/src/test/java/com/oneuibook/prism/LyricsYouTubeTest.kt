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
 * Official YouTube captions as lyrics (user 2026-12-01: "유튜브에 공식이 있고 거기에 자막이 있잖아"). No real network: a fake
 * [LyricsNet.transport] answers with pages shaped like YouTube's search and watch pages and its json3 captions.
 * All lyrics are made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko")
class LyricsYouTubeTest {
    private lateinit var ctx: Context
    private val savedTransport = LyricsNet.transport
    private val savedAppContext = Img.appContext
    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
        LyricsYouTube.dirForTest = Files.createTempDirectory("yt").toFile()
        asked.clear()
    }

    @After fun tearDown() {
        LyricsNet.transport = savedTransport
        Lyrics.clearCache(ctx)
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
        LyricsYouTube.dirForTest = null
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

    // ---- made-up YouTube pages -----------------------------------------------------------------------------------

    private fun video(id: String, title: String, channel: String, len: String, badge: String?) =
        """{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"$channel"}]},
            "lengthText":{"simpleText":"$len"}""" +
            (if (badge != null) ""","ownerBadges":[{"metadataBadgeRenderer":{"style":"$badge"}}]""" else "") + "}}"

    private val searchPage = """<html><script>var ytInitialData = {"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":
        {"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[""" + listOf(
        video("cov1", "夕焼け / Someone (cover) 歌ってみた", "Fan Channel", "3:22", null),
        video("top1", "夕焼け", "Someone - Topic", "3:20", null),
        video("vid1", "Someone - 夕焼け [Official Music Video]", "Someone", "3:35", "BADGE_STYLE_TYPE_VERIFIED_ARTIST"),
        video("oth1", "Another Song", "Someone", "4:00", "BADGE_STYLE_TYPE_VERIFIED_ARTIST"),
    ).joinToString(",") + """]}}]}}}}};</script></html>"""

    private fun watchPage(vararg tracks: String) = """<html><script>var ytInitialPlayerResponse = {"videoDetails":{"videoId":"vid1",
        "lengthSeconds":"215"},"captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[""" + tracks.joinToString(",") +
        """]}}};var meta = {"a":"}"};</script></html>"""

    private fun captionTrack(lang: String, asr: Boolean) =
        """{"baseUrl":"https://www.youtube.com/api/timedtext?v=vid1&lang=$lang""" + (if (asr) "\\u0026kind=asr" else "") +
            """","languageCode":"$lang","vssId":"${if (asr) "a." else "."}$lang"""" + (if (asr) ""","kind":"asr"""" else "") + "}"

    private fun json3(vararg cues: Triple<Long, Long, String>) = """{"events":[{"tStartMs":0,"dDurationMs":5000,"segs":[{"utf8":"♪"}]},""" +
        cues.joinToString(",") { """{"tStartMs":${it.first},"dDurationMs":${it.second},"segs":[{"utf8":${org.json.JSONObject.quote(it.third)}}]}""" } + "]}"

    // the video starts 5 s earlier than the recording (an intro): the times differ, the lines are the same
    private val jaCaptions = json3(
        Triple(6000, 4000, "夕焼けの色を覚えている"),
        Triple(10000, 4000, "空っぽの箱を\n満たすような何か"),
        Triple(14000, 4000, "差し出した手のひらの上で"),
        Triple(18000, 4000, "まだ知らない明日へ"))
    private val koCaptions = json3(
        Triple(6000, 4000, "노을빛을 기억하고 있어"),
        Triple(10000, 4000, "빈 상자를 채우는 듯한 무언가"),
        Triple(14000, 4000, "내민 손바닥 위에서"),
        Triple(18000, 4000, "아직 모르는 내일로"))

    private val lrc = "[00:01.00]夕焼けの色を覚えている\n[00:05.00]空っぽの箱を満たすような何か\n[00:09.00]差し出した手のひらの上で\n[00:13.00]まだ知らない明日へ"

    private fun lrclib() = """[{"id":1,"trackName":"夕焼け","artistName":"Someone","albumName":"","duration":200,"instrumental":false,
        "plainLyrics":"x","syncedLyrics":${org.json.JSONObject.quote(lrc)}}]"""

    // ---- parsing -------------------------------------------------------------------------------------------------

    @Test fun theOfficialVideoIsPicked() {
        val all = LyricsYouTube.parseSearch(searchPage)
        assertEquals(listOf("cov1", "top1", "vid1", "oth1"), all.map { it.id })
        assertEquals(215_000L, all[2].lengthMs)
        assertTrue(all[2].verified)
        val picked = LyricsYouTube.pick(all, "Someone", "夕焼け", null, 200_000L)
        assertEquals("no cover, no Topic art track, no other song", listOf("vid1"), picked.map { it.id })
        assertTrue("a video much shorter than the song is another cut",
            LyricsYouTube.pick(all, "Someone", "夕焼け", null, 300_000L).isEmpty())
    }

    @Test fun thePhonePagesQuotedDataIsReadToo() {
        // m.youtube.com (where YouTube sends a phone) holds its data in a string with "\xHH" escapes
        val json = searchPage.substringAfter("var ytInitialData = ").substringBefore(";</script>")
        val esc = json.map { c -> if (c == '{' || c == '}' || c == '"' || c == '[' || c == ']') "\\x" + "%02x".format(c.code) else c.toString() }.joinToString("")
        val phone = "<html><script>var ytInitialData = '$esc';</script></html>"
        assertEquals(listOf("cov1", "top1", "vid1", "oth1"), LyricsYouTube.parseSearch(phone).map { it.id })
    }

    @Test fun captionTracksAndCues() {
        val tracks = LyricsYouTube.parseTracks(watchPage(captionTrack("ja", true), captionTrack("ja", false), captionTrack("ko", false)))
        assertEquals(3, tracks.size)
        assertTrue(tracks[0].auto)
        assertFalse(tracks[1].auto)
        assertEquals("https://www.youtube.com/api/timedtext?v=vid1&lang=ko", tracks[2].url)
        val cues = LyricsYouTube.parseJson3(jaCaptions)
        assertEquals("the ♪ cue is not a line", 4, cues.size)
        assertEquals("空っぽの箱を 満たすような何か", cues[1].text)
        assertEquals(10000L, cues[1].startMs)
        val xml = LyricsYouTube.parseXml("""<transcript><text start="6.0" dur="4.0">夕焼けの色を&amp;#39;覚えている</text><text start="10" dur="2">[音楽]</text></transcript>""")
        assertEquals(1, xml.size)
        assertEquals("夕焼けの色を'覚えている", xml[0].text)
        val pairs = LyricsYouTube.pairCues(cues, LyricsYouTube.parseJson3(koCaptions))
        assertEquals(4, pairs.size)
        assertEquals("빈 상자를 채우는 듯한 무언가", pairs[1][1])
    }

    // ---- lookups -------------------------------------------------------------------------------------------------

    @Test fun officialKoreanCaptionsTranslateTheSyncedLyrics() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_YOUTUBE)
        serve("lrclib.net/api/search" to lrclib(),
            "youtube.com/results?search_query=" to searchPage,
            "youtube.com/watch?v=vid1" to watchPage(captionTrack("ja", true), captionTrack("ja", false), captionTrack("ko", false)),
            "lang=ja&fmt=json3" to jaCaptions,
            "lang=ko&fmt=json3" to koCaptions)
        val r = fetch(track("yt1", "夕焼け", "Someone", 200_000L))
        assertNotNull(r)
        assertTrue(r!!.synced)
        assertEquals("YouTube · LRCLIB", r.source)
        assertEquals("YouTube", Lyrics.translationSource(r))
        assertEquals(5000L, r.lines[1].time)
        assertEquals("빈 상자를 채우는 듯한 무언가", r.lines[1].trans)
        assertEquals("아직 모르는 내일로", r.lines[3].trans)
        assertTrue(LyricsYouTube.diag("yt1")!!, LyricsYouTube.diag("yt1")!!.startsWith("asked: used (4"))
        assertTrue("the auto-generated track is not read: $asked", asked.none { it.contains("kind=asr") })
    }

    /**
     * The lyrics browser is Siren's own now (user 2026-12-02, "삼브 호출 하지 말고 그걸로 링크 따자고"): a link to the
     * YouTube app or another scheme never leaves it; an app link's https fallback opens in it.
     */
    @Test fun theInAppBrowserKeepsLinksInside() {
        assertEquals("https://m.youtube.com/watch?v=abc", LyricsPick.inAppTarget("https://m.youtube.com/watch?v=abc"))
        assertNull(LyricsPick.inAppTarget("vnd.youtube:abc"))
        assertNull(LyricsPick.inAppTarget("market://details?id=x"))
        assertNull(LyricsPick.inAppTarget("http://example.com/"))
        assertEquals("https://m.youtube.com/watch?v=abc", LyricsPick.inAppTarget(
            "intent://m.youtube.com/watch?v=abc#Intent;scheme=https;package=com.google.android.youtube;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3Dabc;end"))
        assertNull(LyricsPick.inAppTarget("intent://x#Intent;package=com.google.android.youtube;end"))
        assertNull(LyricsPick.inAppTarget("intent://x#Intent;S.browser_fallback_url=javascript%3Aalert(1);end"))
    }

    /** The video watched for its picture stays on YouTube's pages (user 2026-12-02, "그럼 해결법 찾아"). */
    @Test fun theWatchedVideoStaysOnYouTube() {
        assertTrue(LyricsVideoWeb.allowed(android.net.Uri.parse("https://m.youtube.com/watch?v=abc")))
        assertTrue(LyricsVideoWeb.allowed(android.net.Uri.parse("https://www.youtube.com/watch?v=abc")))
        assertFalse(LyricsVideoWeb.allowed(android.net.Uri.parse("http://m.youtube.com/watch?v=abc")))
        assertFalse(LyricsVideoWeb.allowed(android.net.Uri.parse("https://m.youtube.com.evil.example/watch")))
        assertFalse(LyricsVideoWeb.allowed(android.net.Uri.parse("https://accounts.google.com/")))
        assertFalse(LyricsVideoWeb.allowed(null))
        // no WebView in unit tests: nothing is played
        assertEquals(-1, LyricsVideoWeb.play("abcdefghijk", 500, StringBuilder()) { _, _ -> })
    }

    /** A lyric video read by hand answers once, on the main thread (off in tests: nothing is downloaded). */
    @Test fun aLyricVideoReadByHandAnswers() {
        var got = -1
        val t = Player.Track(); t.id = "sp:ocr1"; t.name = "Made Up Song"; t.artist = "Some Band"
        val was = LyricsVideoOcr.off
        LyricsVideoOcr.off = true
        try {
            LyricsVideoOcr.readNow(RuntimeEnvironment.getApplication(), t, "abcdefghijk") { got = it }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertEquals(LyricsVideoOcr.SKIPPED, got)
        } finally { LyricsVideoOcr.off = was }
    }

    @Test fun aVideoLinkPastedByHandGivesItsCaptions() {
        // (user 2026-12-02, "유튜브는 앱으로 넘어가져서 손택이 안됨", "아니면 링크 붙여넣기를 넣어줘")
        LyricsPin.clearAll(ctx)
        assertEquals("vid1", LyricsYouTube.videoIdOf("https://youtu.be/vid1?si=abc"))
        assertEquals("vid1", LyricsYouTube.videoIdOf("https://m.youtube.com/watch?v=vid1&feature=share"))
        assertEquals("vid1", LyricsYouTube.videoIdOf("https://www.youtube.com/shorts/vid1"))
        assertNull(LyricsYouTube.videoIdOf("https://www.youtube.com/results?search_query=x"))
        serve("youtube.com/watch?v=vid1" to watchPage(captionTrack("ja", false), captionTrack("ko", false)),
            "lang=ja&fmt=json3" to jaCaptions,
            "lang=ko&fmt=json3" to koCaptions)
        val t = track("yt9", "夕焼け", "Someone", 200_000L)
        assertEquals(LyricsPick.OK, LyricsPick.linkUrl(ctx, t, "https://youtu.be/vid1?si=abc", null))
        val r = fetch(t)!!
        assertEquals("夕焼けの色を覚えている", r.lines[0].text)
        assertEquals("노을빛을 기억하고 있어", r.lines[0].trans)
    }

    @Test fun captionsAreTheLyricsWhenNothingElseHasAny() {
        only(Lyrics.SRC_YOUTUBE)
        serve("youtube.com/results?search_query=" to searchPage,
            "youtube.com/watch?v=vid1" to watchPage(captionTrack("ja", false), captionTrack("ko", false)),
            "lang=ja&fmt=json3" to jaCaptions,
            "lang=ko&fmt=json3" to koCaptions)
        val r = fetch(track("yt2", "夕焼け", "Someone", 200_000L))
        assertNotNull(r)
        assertTrue(r!!.synced)
        assertEquals("YouTube", r.source)
        assertEquals("夕焼けの色を覚えている", r.lines[0].text)
        assertEquals(6000L, r.lines[0].time)
        assertEquals("노을빛을 기억하고 있어", r.lines[0].trans)
        assertTrue("the video is 15 s longer: another version", r.loose)
    }

    @Test fun onlyAutoGeneratedCaptionsAreNotUsedAndNotAskedAgainSoon() {
        only(Lyrics.SRC_LRCLIB, Lyrics.SRC_YOUTUBE)
        serve("lrclib.net/api/search" to lrclib(),
            "youtube.com/results?search_query=" to searchPage,
            "youtube.com/watch?v=vid1" to watchPage(captionTrack("ja", true)))
        val t = track("yt3", "夕焼け", "Someone", 200_000L)
        val r = fetch(t)
        assertNotNull(r)
        assertNull(r!!.lines[0].trans)
        assertTrue(LyricsYouTube.diag("yt3")!!, LyricsYouTube.diag("yt3")!!.contains("no Korean captions by the uploader"))
        Lyrics.clearCacheMemoryForTest()
        asked.clear()
        fetch(t)
        assertTrue("YouTube not asked again: $asked", asked.none { it.contains("youtube.com") })
    }

    @Test fun youtubeIsOnByDefaultInAKoreanApp() {
        assertTrue(LyricsYouTube.enabled(ctx))
    }
}
