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

/**
 * 0.0.17 T1–T9: Apple Music's TTML read and ranked, the hosts allowed, the ISRC and search paths (fixtures in
 * resources/apple-ttml: the cloud cannot reach the hosts).
 */
@RunWith(RobolectricTestRunner::class)
class AppleTtmlTest {

    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream("apple-ttml/$n")!!.readBytes().toString(Charsets.UTF_8)

    // ---------------------------------------------------------------- T3 reading

    @Test fun timesInEveryForm() {
        assertEquals(11_783L, Ttml.time("11.783"))
        assertEquals(61_557L, Ttml.time("1:01.557"))
        assertEquals(3_723_500L, Ttml.time("1:02:03.5"))
        assertEquals(12_500L, Ttml.time("12.5s"))
        assertEquals(500L, Ttml.time("500ms"))
        assertEquals(-1L, Ttml.time("soon"))
        assertEquals(-1L, Ttml.time(null))
    }

    @Test fun japaneseWordSyncLinesAndRecordingLength() {
        val p = Ttml.parse(res("ja-word.ttml"))!!
        val l = p.lyrics
        assertTrue(l.synced)
        assertTrue(l.wordSynced)
        assertEquals("body dur = the recording's length", 225_120L, l.srcDurationMs)
        assertEquals(listOf("夜空の下", "風が冷たい", "Hello again"), l.lines.map { it.text })
        assertEquals("Japanese syllables run together", listOf("夜", "空", "の", "下"), l.lines[0].words!!.map { it.text })
        assertEquals(11_783L, l.lines[0].startMs)
        assertEquals(13_500L, l.lines[0].endMs)
        val w = l.lines[1].words!!.last()
        assertEquals("m:ss.fff end", 61_557L, w.endMs)
        assertEquals("a space between Latin spans stays on the word", listOf("Hello ", "again"), l.lines[2].words!!.map { it.text })
        assertEquals(listOf("en-US"), p.transLangs)
        assertEquals(listOf("ja-Latn"), p.translitLangs)
        assertEquals(1, p.agents)
    }

    @Test fun romajiBecomesHangulByLineKey() {
        val l = Ttml.parse(res("ja-word.ttml"))!!.lyrics
        assertEquals(Romaji.romajiToHangul("yozora no shita"), l.lines[0].pron)
        assertNotNull(l.lines[0].pron)
        assertEquals(Romaji.romajiToHangul("kaze ga tsumetai"), l.lines[1].pron)
        assertNull("a Latin line has no pronunciation", l.lines[2].pron)
    }

    @Test fun englishTranslationIsNotShownKoreanIs() {
        val ja = Ttml.parse(res("ja-word.ttml"))!!.lyrics
        assertFalse("en-US never goes to trans", ja.hasTrans)
        val duet = Ttml.parse(res("duet.ttml"))!!
        assertEquals(listOf("ko", "en-US"), duet.transLangs)
        assertEquals("우리 같이 노래해", duet.lyrics.lines[0].trans)
        assertEquals("밤새도록", duet.lyrics.lines[1].trans)
        assertFalse("not asked for Korean: none", Ttml.parse(res("duet.ttml"), wantKorean = false)!!.lyrics.hasTrans)
    }

    @Test fun backgroundVocalsAreNotInTheLinesTextAndIndentationIsASpaceBetweenWords() {
        val p = Ttml.parse(res("duet.ttml"))!!
        val l = p.lyrics
        assertEquals(listOf("We sing together", "All night"), l.lines.map { it.text })
        assertEquals(listOf("We ", "sing ", "together"), l.lines[0].words!!.map { it.text })
        assertEquals(2, p.agents)
        assertEquals(200_500L, l.srcDurationMs)
        // (12-23, "듀엣 좌우 가사와 배경 보컬") kept beside the line, without their brackets, and who sings which line
        assertEquals(Backing(7_000, 8_000, "ooh ooh", listOf(Word(7_000, 500, "ooh "), Word(7_500, 500, "ooh"))), l.lines[0].backing)
        assertNull(l.lines[1].backing)
        assertEquals(listOf(1, 2), l.lines.map { it.voice })
    }

    @Test fun aTtmlWithoutHeadExtrasAndLineTimingReads() {
        val x = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:itunes="http://music.apple.com/lyric-ttml-internal" itunes:timing="Line"><body>""" +
            """<div><p begin="1.0" end="3.0">first line</p><p begin="4.0" end="6.0"><span begin="4.0" end="6.0">second line</span></p></div></body></tt>"""
        val l = Ttml.parse(x)!!.lyrics
        assertTrue(l.synced)
        assertFalse("line timing: no words", l.wordSynced)
        assertEquals(listOf("first line", "second line"), l.lines.map { it.text })
        assertEquals(0L, l.srcDurationMs)
    }

    @Test fun refusesWhatIsNotTtml() {
        assertNull(Ttml.parse(null))
        assertNull(Ttml.parse("{\"error\":\"not found\"}"))
        assertNull(Ttml.parse("<html><body><p>404</p></body></html>"))
        assertNull("entities are never read",
            Ttml.parse("<!DOCTYPE tt [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><tt><body><p begin=\"1\" end=\"2\">&x;</p></body></tt>"))
        assertNull("too large", Ttml.parse("<tt>" + "a".repeat(Ttml.MAX_CHARS) + "</tt>"))
    }

    // ---------------------------------------------------------------- T5 hosts

    @Test fun onlyTheTwoHostsOverHttps() {
        assertTrue(AppleTtml.allowed("https://lrc.red/s/JPR652100061.ttml"))
        assertTrue(AppleTtml.allowed("https://lyrics-api.binimum.org/?isrc=JPR652100061"))
        assertFalse(AppleTtml.allowed("http://lrc.red/s/JPR652100061.ttml"))
        assertFalse(AppleTtml.allowed("https://lrc.red.evil.example/s/x.ttml"))
        assertFalse(AppleTtml.allowed("https://evil.example/lrc.red/x.ttml"))
        assertFalse(AppleTtml.allowed("https://user@lrc.red/s/x.ttml"))
        assertFalse(AppleTtml.allowed("https://lrc.red:8443/s/x.ttml"))
        assertFalse(AppleTtml.allowed(null))
    }

    @Test fun isrcShape() {
        assertEquals("JPR652100061", AppleTtml.isrc(" jp-r65-21-00061 "))
        assertNull(AppleTtml.isrc("JPR65210006"))
        assertNull(AppleTtml.isrc("../../etc/passwd"))
        assertNull(AppleTtml.isrc(null))
    }

    /** A fake network: url → body; every url asked is written down. */
    private class Net(val pages: Map<String, String>) : LyricsHttp {
        val asked = ArrayList<String>()
        override fun get(url: String, headers: Map<String, String>, timeoutMs: Int): String? { synchronized(asked) { asked += url }; return pages[url] }
    }

    private fun search(vararg r: JSONObject) = JSONObject().put("results", JSONArray(r.toList())).toString()
    private fun hit(url: String, title: String, artist: String, dur: Number, timing: String = "word") =
        JSONObject().put("lyricsUrl", url).put("track_name", title).put("artist_name", artist).put("duration", dur).put("timing_type", timing)

    @Test fun byIsrcOneRequestToLrcRed() {
        val net = Net(mapOf(AppleTtml.ttmlUrl("JPR652100061") to res("ja-word.ttml")))
        val p = AppleTtml(net, isrcOf = { k -> if (k == "spotify:abc") "JPR652100061" else null })
        val r = p.lookup(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:abc"), true)!!
        assertEquals(AppleTtml.NAME, r.source)
        assertTrue(r.wordSynced)
        assertEquals(listOf("https://lrc.red/s/JPR652100061.ttml"), net.asked)
        val d = AppleTtml.diag("spotify:abc")!!
        assertTrue(d, d.startsWith("isrc yes, by isrc, host lrc.red, answer 200, 3 lines, word sync true"))
        assertTrue("T9: the languages", d.endsWith("tr=en-US tl=ja-Latn"))
    }

    @Test fun withoutIsrcTheSearchByTitleAndLength() {
        val good = "https://lrc.red/s/USAAA2400001.ttml"
        val net = Net(mapOf(
            "https://lyrics-api.binimum.org/?track=All+night&artist=Duo" to search(
                hit("https://evil.example/x.ttml", "All Night", "Duo", 200.5),
                hit("https://lrc.red/s/USAAA2400009.ttml", "All Night", "Duo", 260.0),
                hit(good, "All Night", "Duo", 201.0)),
            good to res("duet.ttml")))
        val r = AppleTtml(net).lookup(LyricsQuery("Duo", "All night", "", 200_000, key = "local:1"), true)!!
        assertEquals(listOf("We sing together", "All night"), r.lines.map { it.text })
        assertFalse("another host's url is never followed", net.asked.any { "evil" in it })
        assertFalse("another length is not taken", net.asked.any { "USAAA2400009" in it })
        assertTrue(AppleTtml.diag("local:1")!!.startsWith("isrc no, by search, host lrc.red, answer 200"))
    }

    @Test fun isrcMissFallsBackToSearchAndMissesAreKept() {
        val f = java.io.File.createTempFile("ttml", ".json").also { it.delete() }
        val misses = Misses(f, AppleTtml.MISS_TTL_MS)
        val net = Net(emptyMap())
        val p = AppleTtml(net, misses = misses)
        assertNull(p.lookup(LyricsQuery("A", "B", "", 100_000, key = "spotify:x", isrc = "JPR652100061"), true))
        assertEquals(listOf("https://lrc.red/s/JPR652100061.ttml", "https://lyrics-api.binimum.org/?track=B&artist=A"), net.asked)
        net.asked.clear()
        assertNull(p.lookup(LyricsQuery("A", "B", "", 100_000, key = "spotify:x", isrc = "JPR652100061"), true))
        assertTrue("a miss is not asked again for 7 days", net.asked.isEmpty())
        misses.forget("spotify:x")
        p.lookup(LyricsQuery("A", "B", "", 100_000, key = "spotify:x"), true)
        assertTrue("asked again after the user asks again", net.asked.isNotEmpty())
    }

    @Test fun searchLengthsInSecondsOrMs() {
        val h = AppleTtml.hits(JSONObject(search(hit("https://lrc.red/s/a.ttml", "t", "a", 201.5), hit("https://lrc.red/s/b.ttml", "t", "a", 201500))))
        assertEquals(listOf(201_500L, 201_500L), h.map { it.durationMs })
    }

    @Test fun candidatesForTheLinkSheetOnlyAllowedUrls() {
        val net = Net(mapOf("https://lyrics-api.binimum.org/?track=B&artist=A" to search(
            hit("https://lrc.red/s/X.ttml", "B", "A", 100.0), hit("ftp://lrc.red/s/Y.ttml", "B", "A", 100.0)), "https://lrc.red/s/X.ttml" to res("duet.ttml")))
        val p = AppleTtml(net)
        val c = p.candidates("A B", LyricsQuery("A", "B", "", 100_000))
        assertEquals(listOf("https://lrc.red/s/X.ttml"), c.map { it.id })
        assertEquals(AppleTtml.ID, c[0].provider)
        assertNotNull(p.load(c[0], true))
        assertNull("load refuses another host", p.load(c[0].copy(id = "https://evil.example/X.ttml"), true))
    }

    // ---------------------------------------------------------------- T4 order

    private fun lrc(first: Long, n: Int = 4) = (0 until n).joinToString("\n") { i ->
        val ms = first + i * 4000L
        "[%02d:%02d.%02d]line %d".format(ms / 60000, ms / 1000 % 60, ms % 1000 / 10, i)
    }

    @Test fun sameLengthWordSyncTtmlBeatsLineSyncLrclib() {
        val ttml = AppleTtml.ttmlUrl("JPR652100061")
        val lrclib = JSONObject().put("syncedLyrics", lrc(11_800)).put("plainLyrics", "").put("duration", 225.0).toString()
        val net = Net(mapOf(ttml to res("ja-word.ttml"))).let { n ->
            LyricsHttp { url, h, t -> if (url.startsWith("https://lrclib.net/api/get-cached")) lrclib else n.get(url, h, t) }
        }
        val pick = SyncPick(listOf(AppleTtml(net), Lrclib(net)))
        val r = pick.find(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:t4", isrc = "JPR652100061"), false, null, "spotify:t4")!!
        assertEquals(AppleTtml.NAME, r.source)
    }

    @Test fun farOffLengthTtmlGoesBehind() {
        val ttml = AppleTtml.ttmlUrl("JPR652100061")
        val lrclib = JSONObject().put("syncedLyrics", lrc(11_800)).put("plainLyrics", "").put("duration", 180.0).toString()
        val net = Net(mapOf(ttml to res("ja-word.ttml"))).let { n ->
            LyricsHttp { url, h, t -> if (url.startsWith("https://lrclib.net/api/get-cached")) lrclib else n.get(url, h, t) }
        }
        val pick = SyncPick(listOf(AppleTtml(net), Lrclib(net)))
        // (the TTML is for a 3:45 recording, the track is 3:00)
        val r = pick.find(LyricsQuery("Someone", "夜空", "", 180_000, key = "spotify:t4b", isrc = "JPR652100061"), false, null, "spotify:t4b")!!
        assertEquals("LRCLIB", r.source)
    }

    @Test fun builtInOrderPutsItFirst() {
        assertEquals(AppleTtml.ID, SyncPick.default(LyricsHttp { _, _, _ -> null }).providers.first().id)
    }

    // ---------------------------------------------------------------- 2.0.0 b68 item 8 (花占い: no ISRC at hand)

    private fun enc(x: String) = java.net.URLEncoder.encode(x, "UTF-8")
    private fun deezerUrl(artist: String, title: String) = "https://api.deezer.com/search?limit=15&q=" + enc("$artist $title")
    private fun dz(id: Long, title: String, artist: String, sec: Int, isrc: String?) =
        JSONObject().put("id", id).put("title", title).put("duration", sec).put("artist", JSONObject().put("name", artist)).apply { isrc?.let { put("isrc", it) } }
    private fun deezer(vararg d: JSONObject) = JSONObject().put("data", JSONArray(d.toList())).toString()

    @Test fun l1NoIsrcAtHandDeezerGivesItAndItIsKept() {
        val f = java.io.File.createTempFile("isrc", ".json").also { it.delete() }
        val net = Net(mapOf(
            // (karaoke first in the shop's own order, then the original under its romanized title, as for 花占い)
            deezerUrl("Vaundy", "花占い") to deezer(dz(9, "花占い (Originally Performed by Vaundy)", "Karaoke Hits", 207, "XXA000000001"),
                dz(1, "hanauranai", "Vaundy", 207, "JPR652100020")),
            AppleTtml.ttmlUrl("JPR652100020") to res("ja-word.ttml")))
        val q = LyricsQuery("Vaundy", "花占い", "", 207_000, key = "spotify:hana")
        val r = AppleTtml(net, isrcs = IsrcFind(net, f)).lookup(q, true)!!
        assertEquals(AppleTtml.NAME, r.source)
        assertEquals(listOf(deezerUrl("Vaundy", "花占い"), AppleTtml.ttmlUrl("JPR652100020")), net.asked)
        assertTrue(AppleTtml.diag("spotify:hana")!!.contains("isrc from deezer"))
        // kept for the song: asked of no one again, also after a restart
        net.asked.clear()
        assertNotNull(AppleTtml(net, isrcs = IsrcFind(net, f)).lookup(q, true))
        assertEquals(listOf(AppleTtml.ttmlUrl("JPR652100020")), net.asked)
        assertEquals("JPR652100020", IsrcFind(net, f).saved("spotify:hana"))
    }

    @Test fun l1DeezerHitNeedsTheArtistAndTheLengthWithin2s() {
        val o = JSONObject(deezer(dz(1, "hanauranai", "Vaundy", 210, "JPR652100020"), dz(2, "花占い", "Osamu", 207, "JPA000000002"),
            dz(3, "花占い", "VAUNDY", 208, "JPR652100020"), dz(4, "花占い - Live", "Vaundy", 207, "JPR652100099")))
        val h = IsrcFind.pick(o, LyricsQuery("Vaundy", "花占い", "", 207_000))!!
        assertEquals("the same artist (any case) within 2 s; 3 s off, another singer and a live take left out", 3L, h.id)
        assertNull(IsrcFind.pick(JSONObject(deezer(dz(1, "hanauranai", "Vaundy", 211, "JPR652100020"))), LyricsQuery("Vaundy", "花占い", "", 207_000)))
    }

    @Test fun l1OnlyDeezerOverHttps() {
        assertTrue(IsrcFind.allowed("https://api.deezer.com/search?q=a"))
        assertFalse(IsrcFind.allowed("http://api.deezer.com/search?q=a"))
        assertFalse(IsrcFind.allowed("https://api.deezer.com.evil.example/search"))
        assertFalse(IsrcFind.allowed("https://user@api.deezer.com/search"))
        assertFalse(IsrcFind.allowed("https://api.deezer.com:8443/search"))
    }

    @Test fun l1DeezerHitWithoutIsrcAsksTheTrack() {
        val net = Net(mapOf(
            deezerUrl("Vaundy", "しわあわせ") to deezer(dz(77, "Shiwaawase", "Vaundy", 273, null)),
            "https://api.deezer.com/track/77" to JSONObject().put("id", 77).put("isrc", "JPR652100006").toString()))
        val g = IsrcFind(net, null).find(LyricsQuery("Vaundy", "しわあわせ", "", 273_000, key = "spotify:shi"))
        assertEquals("JPR652100006", g.isrc)
        assertEquals(IsrcFind.From.DEEZER, g.from)
    }

    /**
     * b84 (user 12-12 "곡코드로 찾는다메", 세계의 비밀 / 융해싱크 / 주름맞추기 on a Korean Spotify): the title Spotify gives
     * finds nothing, so the artist's recordings of this length are searched, whatever their title. An old "nothing fits"
     * kept by the title search alone is asked again.
     */
    @Test fun aTitleSpotifyWritesOtherwiseIsFoundByTheArtistAndTheLength() {
        val f = java.io.File.createTempFile("isrc", ".json").also { it.delete() }
        f.writeText(JSONObject().put("spotify:yuu", JSONArray().put("").put(System.currentTimeMillis())).toString())
        val byLen = "https://api.deezer.com/search?limit=15&q=" + enc(IsrcFind.byLength("Vaundy", 215_000))
        assertEquals("artist:\"Vaundy\" dur_min:213 dur_max:217", IsrcFind.byLength("Vaundy", 215_000))
        val net = Net(mapOf(
            deezerUrl("Vaundy", "융해싱크") to deezer(),
            byLen to deezer(dz(5, "踊り子", "Vaundy", 214, "JPR652100099"), dz(6, "融解sink", "Vaundy", 215, "JPR652100050"))))
        val g = IsrcFind(net, f).find(LyricsQuery("Vaundy", "융해싱크", "", 215_000, key = "spotify:yuu"))
        assertEquals("the nearest length (214 s is a second further off)", "JPR652100050", g.isrc)
        assertEquals(listOf(deezerUrl("Vaundy", "융해싱크"), byLen), net.asked)
        // two about as near: which is this song can't be told, none taken
        val two = JSONObject(deezer(dz(5, "踊り子", "Vaundy", 215, "JPR652100099"), dz(6, "融解sink", "Vaundy", 215, "JPR652100050")))
        assertNull(IsrcFind.byLengthPick(two, LyricsQuery("Vaundy", "융해싱크", "", 215_000)))
    }

    @Test fun l2RomanizedTitleWithArtistAndTheFilesOwnLength() {
        // (しわあわせ on 12-07: the search by its title found only another singer's cover; the original is indexed as
        // "Shiwaawase" / VAUNDY, the search answer says 278 s, the file 4:33.5, the track is 273 s)
        val url = "https://lrc.red/s/JPR652100006.ttml"
        val net = Net(mapOf(
            "https://lyrics-api.binimum.org/?track=" + enc("しわあわせ") + "&artist=Vaundy" to search(
                hit("https://lrc.red/s/COVER.ttml", "しわあわせ (cover)", "Micah Blue", 0, "line"),
                hit("https://lrc.red/s/OTHER.ttml", "Kaiju no Hanauta", "Vaundy", 275.0),
                hit(url, "Shiwaawase", "VAUNDY", 278.0)),
            url to res("ja-word.ttml").replace("3:45.120", "4:33.500")))
        val r = AppleTtml(net).lookup(LyricsQuery("Vaundy", "しわあわせ", "", 273_000, key = "spotify:shiwa"), true)
        assertNotNull("the romanized title is taken by the artist and the file's length", r)
        assertEquals(273_500L, r!!.srcDurationMs)
        assertFalse("a cover is never read", net.asked.any { "COVER" in it })
    }

    @Test fun l2TheFilesLengthDecidesNotTheSearchAnswers() {
        val url = "https://lrc.red/s/JPR652100006.ttml"
        val net = Net(mapOf(
            "https://lyrics-api.binimum.org/?track=" + enc("しわあわせ") + "&artist=Vaundy" to search(hit(url, "Shiwaawase", "VAUNDY", 273.0)),
            url to res("ja-word.ttml")))   // (the file says 3:45)
        assertNull(AppleTtml(net).lookup(LyricsQuery("Vaundy", "しわあわせ", "", 273_000, key = "spotify:shiwa2"), true))
        val c = AppleTtml.ranked(listOf(AppleTtml.Hit(url, "Shiwaawase", "Someone Else", 273_000, true)), LyricsQuery("Vaundy", "しわあわせ", "", 273_000))
        assertTrue("a romanized title needs the artist", c.isEmpty())
        val far = AppleTtml.ranked(listOf(AppleTtml.Hit(url, "しわあわせ", "Vaundy", 284_000, true)), LyricsQuery("Vaundy", "しわあわせ", "", 273_000))
        assertTrue("the search answer may be off up to 10 s only", far.isEmpty())
    }

    @Test fun l3ATimeOutIsNotRememberedAsNothingThere() {
        val misses = Misses(java.io.File.createTempFile("ttml", ".json").also { it.delete() }, AppleTtml.MISS_TTL_MS)
        var calls = 0
        val down = LyricsHttp { _, _, _ -> calls++; throw java.net.SocketTimeoutException("slow") }
        val q = LyricsQuery("A", "B", "", 100_000, key = "spotify:slow", isrc = "JPR652100061")
        assertNull(AppleTtml(down, misses = misses).lookup(q, true))
        val first = calls
        assertNull(AppleTtml(down, misses = misses).lookup(q, true))
        assertEquals("asked again: no answer is not \"nothing there\"", first * 2, calls)
    }

    @Test fun l3ASearchMissIsIgnoredOnceTheIsrcArrivesAndKeptOneDay() {
        var now = 1_000_000_000L
        val misses = Misses(java.io.File.createTempFile("ttml", ".json").also { it.delete() }, AppleTtml.MISS_TTL_MS) { now }
        val net = Net(mapOf(AppleTtml.ttmlUrl("JPR652100061") to res("ja-word.ttml")))
        val p = AppleTtml(net, misses = misses)
        assertNull(p.lookup(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:late"), true))
        net.asked.clear()
        assertNull(p.lookup(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:late"), true))
        assertTrue("the search's miss is kept", net.asked.isEmpty())
        assertNotNull("an ISRC learned later is asked at once", p.lookup(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:late", isrc = "JPR652100061"), true))
        net.asked.clear()
        now += 25L * 3600 * 1000
        p.lookup(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:late"), true)
        assertTrue("a day later the search is asked again", net.asked.isNotEmpty())
    }

    @Test fun l5TheOldMissesGoOnce() {
        val f = java.io.File.createTempFile("ttml", ".json").also { it.delete() }
        Misses(f, AppleTtml.MISS_TTL_MS).miss("spotify:old", AppleTtml.ID)   // (as 2.0.0 wrote it)
        val net = Net(mapOf(AppleTtml.ttmlUrl("JPR652100061") to res("ja-word.ttml")))
        val r = AppleTtml(net, misses = Misses(f, AppleTtml.MISS_TTL_MS)).lookup(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:old", isrc = "JPR652100061"), true)
        assertNotNull("the old miss no longer stops the lookup", r)
        assertFalse(Misses(f, AppleTtml.MISS_TTL_MS).isMiss("spotify:old", AppleTtml.ID))
    }

    @Test fun l6TheSelfTestLineSaysWhereTheIsrcCameFromAndWhyHitsWereDropped() {
        val url = "https://lrc.red/s/JPR652100006.ttml"
        val net = Net(mapOf(
            "https://lyrics-api.binimum.org/?track=" + enc("しわあわせ") + "&artist=Vaundy" to search(
                hit("https://lrc.red/s/COVER.ttml", "しわあわせ (cover)", "Micah Blue", 0, "line"),
                hit("https://lrc.red/s/FAR.ttml", "しわあわせ", "Vaundy", 300.0),
                hit(url, "Shiwaawase", "VAUNDY", 278.0)),
            url to res("ja-word.ttml")))
        assertNull(AppleTtml(net, isrcs = IsrcFind(net, null)).lookup(LyricsQuery("Vaundy", "しわあわせ", "", 273_000, key = "spotify:l6"), true))
        val d = AppleTtml.diag("spotify:l6")!!
        assertTrue(d, d.contains("isrc from none (deezer: no answer)"))
        assertTrue(d, d.contains("\"しわあわせ (cover)\" version"))
        assertTrue(d, d.contains("\"しわあわせ\" length 300s"))
        assertTrue(d, d.contains("\"Shiwaawase\" file length 225s"))
    }

    // ---------------------------------------------------------------- 2.0.0 b68 item 12 M3

    @Test fun m3TheSheetNamesTheTranslationsApplesFileHas() {
        val net = Net(mapOf(AppleTtml.ttmlUrl("JPR652100061") to res("ja-word.ttml")))
        AppleTtml(net).lookup(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:m3", isrc = "JPR652100061"), true)
        assertEquals(listOf("en-US"), AppleTtml.transLangs("spotify:m3"))
        assertEquals("영어", AppleTtml.langNames(listOf("en-US"), java.util.Locale.KOREAN))
        assertNull("no Apple file read: nothing to say", AppleTtml.transLangs("spotify:never"))
    }
}
