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
 * 3.0.1 (user 12-17 "유튜브 자막을 못가져오던데 그거 고쳐달라고 안했네", "OCR말고 자막말하는거야 알지? 그건 싱크도 될걸"):
 * an official video's captions as a lyrics source. The addresses a watch page lists are served empty without a token
 * made in YouTube's player; the player API's (asked as a native client, as a song's audio is) are served as they are,
 * in "srv3" unless "json3" is asked for in the place of their own `fmt`. Shapes as YouTube answered on 12-19.
 */
@RunWith(RobolectricTestRunner::class)
class YouTubeCaptionsTest {
    private val vid = "SX_ViT4Ra7k"
    /** A track's address: the player API's names its format ("srv3"); a watch page's names none and wants the player's token ("exp=xpe"). */
    private fun address(lang: String, fmt: String? = "srv3", kind: String? = null) =
        "https://www.youtube.com/api/timedtext?v=$vid&ei=x&caps=asr&opi=1&xoaf=5&xowf=1&hl=ko&ip=0.0.0.0&ipbits=0&expire=1&sparams=ip,ipbits,expire,v,ei,caps,opi,xoaf&signature=S&key=yt8" +
            (if (kind != null) "&kind=$kind" else "") + "&lang=$lang" + (if (fmt != null) "&fmt=$fmt" else "&exp=xpe")

    private fun track(lang: String, fmt: String? = "srv3", kind: String? = null) = JSONObject().put("baseUrl", address(lang, fmt, kind))
        .put("languageCode", lang).put("vssId", (if (kind != null) "a." else ".") + lang).apply { if (kind != null) put("kind", kind) }

    /** A player answer as the player API gives it (and as a watch page's `ytInitialPlayerResponse`). */
    private fun answer(vararg tracks: JSONObject, seconds: Int = 274) = JSONObject()
        .put("playabilityStatus", JSONObject().put("status", "OK"))
        .put("videoDetails", JSONObject().put("videoId", vid).put("lengthSeconds", seconds.toString()))
        .put("captions", JSONObject().put("playerCaptionsTracklistRenderer", JSONObject().put("captionTracks", JSONArray(tracks.toList()))))

    private fun json3(cues: List<YouTube.Cue>) = JSONObject().put("wireMagic", "pb3").put("events", JSONArray(cues.map { c ->
        JSONObject().put("tStartMs", c.startMs).put("dDurationMs", c.durMs).put("segs", JSONArray().put(JSONObject().put("utf8", c.text)))
    })).toString()

    private fun watchPage(a: JSONObject) = "<html><script>var ytInitialPlayerResponse = $a;</script></html>"

    private val ja = listOf("夢ならばどれほどよかったでしょう", "未だにあなたのことを夢にみる", "忘れた物を取りに帰るように", "古びた思い出の埃を払う",
        "戻らない幸せがあることを", "最後にあなたが教えてくれた", "言えずに隠してた昏い過去も", "あなたがいなきゃ永遠に昏いまま")
    private val ko = listOf("꿈이라면 얼마나 좋았을까요", "아직껏 당신이 나오는 꿈을 꿔", "잃어버린 것을 되찾으러 돌아가듯이", "낡은 추억의 먼지를 털어내",
        "돌아올 수 없는 행복이 있다는 것을", "마지막으로 당신이 알려주었어", "말하지 못하고 숨겼던 어두운 과거도", "당신이 있지 않으면 영원히 어두운 채")
    private val en = listOf("If only it were a dream", "I still dream of you", "As if going back for something I forgot", "I brush the dust off old memories",
        "That there is happiness that never returns", "You taught me in the end", "The dark past I kept hidden", "Without you it stays dark forever")
    /** The recording's lines (a synced provider's), 5 s apart from 1.5 s. */
    private val starts = ja.indices.map { 1500L + it * 5000L }
    private val synced = Lyrics(ja.indices.map { Line(starts[it], starts[it] + 4600, ja[it]) }, true, "NetEase", 256_000)
    /** A video's cues for the same lines: the song [shift] later, each cue a little off its line as captions are. */
    private fun cues(text: List<String>, shift: Long) = text.indices.map { YouTube.Cue(starts[it] + shift + listOf(-180L, 90L, 240L, -60L)[it % 4], 4400, text[it]) }

    @Test fun anAddressesOwnFormatIsReplaced() {
        assertEquals(address("ko", "json3"), YouTube.withFormat(address("ko", "srv3"), "json3"))
        assertEquals(address("ko", null) + "&fmt=json3", YouTube.withFormat(address("ko", null), "json3"))
        assertEquals("https://www.youtube.com/api/timedtext?fmt=json3&v=x&xfmt=1", YouTube.withFormat("https://www.youtube.com/api/timedtext?fmt=srv1&v=x&xfmt=1", "json3"))
    }

    @Test fun srv3AndTheOlderXmlAreRead() {
        val srv3 = """<?xml version="1.0" encoding="utf-8" ?><timedtext format="3">
<body>
<p t="2880" d="4940">꿈이라면 얼마나 좋았을까요</p>
<p t="7830" d="5590">아직껏 당신이 나오는 꿈을 꿔</p>
<p t="13820" d="4520" w="1"><s ac="0">잃어버린</s><s t="320" ac="0"> 것을 &amp;amp; 되찾으러</s></p>
<p t="18800" d="900">[음악]</p>
<p t="20000" d="10" a="1">
</p>
</body></timedtext>"""
        assertEquals(listOf(YouTube.Cue(2880, 4940, "꿈이라면 얼마나 좋았을까요"), YouTube.Cue(7830, 5590, "아직껏 당신이 나오는 꿈을 꿔"),
            YouTube.Cue(13820, 4520, "잃어버린 것을 & 되찾으러")), YouTube.parseXml(srv3))
        // (the older form's `dur` was never read: the pattern's optional group gave way to the rest of the tag)
        val old = """<?xml version="1.0" encoding="utf-8" ?><transcript><text start="2.88" dur="4.94">꿈이라면 얼마나 좋았을까요</text><text dur="5.59" start="7.83">아직껏 당신이 나오는 꿈을 꿔</text></transcript>"""
        assertEquals(listOf(YouTube.Cue(2880, 4940, "꿈이라면 얼마나 좋았을까요"), YouTube.Cue(7830, 5590, "아직껏 당신이 나오는 꿈을 꿔")), YouTube.parseXml(old))
        assertTrue(YouTube.parseXml("").isEmpty())
    }

    /** The tracks come from the player API and their cues are asked for as json3; the watch page is not opened. */
    @Test fun captionsListedByThePlayerApi() {
        val asked = ArrayList<String>()
        val http = LyricsHttp { url, _, _ ->
            asked += url
            when (url) {
                address("ja", "json3") -> json3(cues(ja, 0))
                address("ko", "json3") -> json3(cues(ko, 0))
                else -> null
            }
        }
        val yt = YouTube(http) { id -> assertEquals(vid, id); answer(track("ja"), track("ko"), track("ja", kind = "asr")) }
        val l = yt.listed(vid)!!
        assertEquals(YouTube.VIA_PLAYER, l.via)
        assertEquals(274_000L, l.lengthMs)
        assertEquals(listOf("ja" to false, "ko" to false, "ja" to true), l.tracks.map { it.lang to it.auto })
        val r = yt.fromVideo(YouTube.Video(vid, "Lemon", "米津玄師", 274_000, true), synced, wantKo = true)!!
        assertEquals(ko, r.lines.map { it.trans })
        assertEquals("YouTube · NetEase", r.source)
        assertTrue("no watch page: $asked", asked.none { "/watch" in it })
        assertTrue("asked as json3 only: $asked", asked.all { "fmt=json3" in it && "srv3" !in it })
        // with no lyrics yet: the captions themselves, timed, with their Korean lines
        val own = yt.fromVideo(YouTube.Video(vid, "Lemon", "米津玄師", 0, true), null, wantKo = true)!!
        assertTrue(own.synced)
        assertEquals(ja, own.lines.map { it.text }); assertEquals(ko, own.lines.map { it.trans })
        assertEquals(274_000L, own.srcDurationMs)
    }

    /** srv3 is read when json3 does not come (the address's own format). */
    @Test fun theAddressesOwnFormatIsReadWhenJson3DoesNotCome() {
        val http = LyricsHttp { url, _, _ -> if (url == address("ko", "srv3")) "<timedtext format=\"3\"><body><p t=\"1500\" d=\"4000\">꿈이라면</p></body></timedtext>" else "" }
        assertEquals(listOf(YouTube.Cue(1500, 4000, "꿈이라면")), YouTube(http).cues(address("ko", "srv3")))
    }

    /**
     * The player API gave no answer: the watch page's tracks. Theirs come empty (the token): that is "could not read",
     * said so, not "this video has none".
     */
    @Test fun theWatchPagesEmptyCaptionsAreNotNone() {
        val asked = ArrayList<String>()
        val http = LyricsHttp { url, _, _ ->
            asked += url
            if (url == "https://www.youtube.com/watch?v=$vid&hl=ko") watchPage(answer(track("ja", fmt = null), track("ko", fmt = null))) else ""
        }
        val yt = YouTube(http) { null }
        assertEquals(YouTube.VIA_PAGE, yt.listed(vid)!!.via)
        FillWhy.clear()
        assertNull(yt.fromVideo(YouTube.Video(vid, "Lemon", "米津玄師", 274_000, true), synced, wantKo = true))
        val why = FillWhy.take()!!
        assertTrue(why.text, why.flaky && "came empty" in why.text && YouTube.VIA_PAGE in why.text)
        assertTrue(asked.any { it == address("ko", null) + "&fmt=json3" })
        // a video without Korean captions is "none there"
        val none = YouTube(http) { answer(track("ja"), track("en")) }
        assertNull(none.fromVideo(YouTube.Video(vid, "Lemon", "米津玄師", 274_000, true), synced, wantKo = true))
        FillWhy.take()!!.let { assertTrue(it.text, !it.flaky && "no Korean captions (ja, en)" in it.text) }
    }

    /**
     * Lemon's official video: English, Chinese and Korean captions, none in Japanese. Nothing pairs the Korean cues with
     * the lyrics by text, so they are laid by their times, the video's later start found from the cues themselves.
     */
    @Test fun koreanCaptionsWithNoneInTheSongsLanguageAreLaidByTime() {
        val http = LyricsHttp { url, _, _ ->
            when (url) {
                address("en", "json3") -> json3(cues(en, 1300))
                address("ko", "json3") -> json3(cues(ko, 1300))
                else -> null
            }
        }
        val yt = YouTube(http) { answer(track("en"), track("id", kind = "asr"), track("zh-Hans"), track("ko")) }
        val r = yt.fromVideo(YouTube.Video(vid, "Lemon", "米津玄師", 274_000, true), synced, wantKo = true)!!
        assertEquals(ko, r.lines.map { it.trans })
        assertEquals(synced.lines.map { it.startMs }, r.lines.map { it.startMs })
        assertEquals("YouTube · NetEase", r.source)
    }

    @Test fun cuesLaidByTime() {
        // a long intro; a line in two cues; a cue over two lines; a credit line and a Korean line take none
        val base = Lyrics(listOf(Line(0, 0, "作詞：米津玄師")) + synced.lines + Line(starts.last() + 5000, starts.last() + 9000, "사랑해"), true, "LRCLIB", 256_000)
        val shift = 42_000L
        val c = ArrayList(cues(ko, shift))
        c[2] = YouTube.Cue(starts[2] + shift + 100, 2000, "잃어버린 것을"); c.add(3, YouTube.Cue(starts[2] + shift + 2300, 2000, "되찾으러 돌아가듯이"))
        c.removeAt(6)   // (the 6th line's cue: its words are in the 5th's)
        c.add(YouTube.Cue(starts.last() + 5000 + shift, 3000, "사랑해"))
        c.add(YouTube.Cue(400_000, 3000, "번역: 누군가"))
        val r = YouTube.byTime(base, c)!!
        assertNull(r.lines[0].trans)
        assertEquals("잃어버린 것을 되찾으러 돌아가듯이", r.lines[3].trans)
        assertEquals(ko[4], r.lines[5].trans); assertNull(r.lines[6].trans); assertEquals(ko[6], r.lines[7].trans)
        assertEquals(ko[7], r.lines[8].trans)
        assertNull("a Korean line takes no Korean line", r.lines.last().trans)
        assertEquals(base.lines.map { it.text }, r.lines.map { it.text })
    }

    @Test fun captionsOfAnotherCutAreNotLaid() {
        // cues at times that fit the lines under no shift: nothing is laid
        val off = listOf(0L, 2100L, 3900L, 9100L, 9900L, 17300L, 19000L, 31000L)
        assertNull(YouTube.byTime(synced, ko.indices.map { YouTube.Cue(20_000 + off[it], 1500, ko[it]) }))
        // too few to tell, borrowed times, unsynced lyrics
        assertNull(YouTube.byTime(synced, cues(ko, 0).take(4)))
        assertNull(YouTube.byTime(synced.copy(loose = true), cues(ko, 0)))
        assertNull(YouTube.byTime(synced.copy(synced = false), cues(ko, 0)))
        assertNotNull(YouTube.byTime(synced, cues(ko, 0)))
    }

    private fun searchPage() = "<script>var ytInitialData = " + JSONObject().put("contents", JSONArray()
        .put(JSONObject().put("videoRenderer", JSONObject().put("videoId", vid)
            .put("title", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "米津玄師 - Lemon"))))
            .put("ownerText", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "米津玄師"))))
            .put("lengthText", JSONObject().put("simpleText", "4:34"))))).toString() + ";</script>"

    /** Captions that could not be read are asked for again at the next lookup; a video without Korean ones is remembered. */
    @Test fun unreadCaptionsAreAskedAgain() {
        val dir = Files.createTempDirectory("ytmiss").toFile()
        val q = LyricsQuery("米津玄師", "Lemon", "Lemon", 256_000)
        var served = false
        var searches = 0
        val http = LyricsHttp { url, _, _ ->
            when {
                url.startsWith("https://www.youtube.com/results?") -> { searches++; searchPage() }
                url == address("ja", "json3") && served -> json3(cues(ja, 1300))
                url == address("ko", "json3") && served -> json3(cues(ko, 1300))
                else -> ""
            }
        }
        var tracks = arrayOf(track("ja"), track("ko"))
        val fill = Fill(listOf(YouTubeFill(YouTube(http) { answer(*tracks) })), Misses(java.io.File(dir, "m.json")))
        assertNull(fill.run(q, synced, wantKo = true, key = "lemon")?.takeIf { it.hasTrans })
        assertEquals(1, searches)
        assertTrue(LyricsTrail.of("lemon")!!.last().detail.orEmpty().contains("came empty"))
        served = true
        val r = fill.run(q, synced, wantKo = true, key = "lemon")!!
        assertEquals("asked again", 2, searches)
        assertEquals(ko, r.lines.map { it.trans })
        // no Korean captions on the video: remembered, not asked again
        tracks = arrayOf(track("ja"))
        fill.run(q, synced, wantKo = true, key = "lemon2")
        fill.run(q, synced, wantKo = true, key = "lemon2")
        assertEquals(3, searches)
        assertEquals(LyricsTrail.What.SKIPPED, LyricsTrail.of("lemon2")!!.last().what)
        dir.deleteRecursively()
    }

    /** The misses YouTube wrote while every video's captions came empty go once with 3.0.1's others. */
    @Test fun oldYouTubeMissesGoOnce() {
        val dir = Files.createTempDirectory("ytmiss").toFile()
        val f = java.io.File(dir, "m.json")
        Misses(f).apply { miss("s1", "youtube:ko"); miss("s1", "youtube:plain"); miss("s1", "bugs:ko") }
        val m = Misses(f)
        m.dropBefore301()
        assertFalse(m.isMiss("s1", "youtube:ko")); assertFalse(m.isMiss("s1", "youtube:plain")); assertTrue(m.isMiss("s1", "bugs:ko"))
        m.miss("s1", "youtube:ko")
        Misses(f).dropBefore301()
        assertTrue(Misses(f).isMiss("s1", "youtube:ko"))
        dir.deleteRecursively()
    }

    /** The self test's look: PASS by the player API though the watch page's captions come empty. */
    @Test fun theSelfTestsLook() {
        val http = LyricsHttp { url, _, _ ->
            when {
                url == "https://www.youtube.com/watch?v=${YouTube.PROBE_VIDEO}&hl=ko" -> watchPage(answer(track("en", fmt = null), track("ko", fmt = null)))
                url == address("ko", "json3") -> json3(cues(ko, 0))
                else -> ""
            }
        }
        val p = YouTube.probe(YouTube(http) { answer(track("en"), track("ko")) }) { "ANDROID_VR 1.65.10: OK" }
        assertEquals("PASS", p.status)
        assertTrue(p.detail, "player API: 2 tracks (en, ko), Korean cues 8 [ANDROID_VR 1.65.10: OK]" in p.detail && "watch page: 2 tracks (en, ko), Korean cues 0 (served empty)" in p.detail)
        assertEquals("FAIL", YouTube.probe(YouTube(http) { null }).status)
    }
}
