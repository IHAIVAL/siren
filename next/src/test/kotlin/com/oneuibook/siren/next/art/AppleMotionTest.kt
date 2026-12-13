package com.oneuibook.siren.next.art

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.0.0 b68, Apple's moving album cover step M0 (bitchord-apple-motion-cover.md): the album found without a token, only
 * when artist and album name are both the same (any script); the public page's moving cover addresses read, only from
 * Apple's hosts; the playlist's shape told. Answers come from saved text, no network.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppleMotionTest {
    private val asked = ArrayList<String>()
    private fun net(answers: Map<String, String>) {
        AppleMotion.net = AppleMotion.Net { url, _ ->
            asked.add(url)
            answers.entries.firstOrNull { url.startsWith(it.key) }?.let { AppleMotion.Got(200, it.value.toByteArray()) } ?: AppleMotion.Got(404, null)
        }
    }

    @After fun back() { AppleMotion.net = AppleMotion.Net { _, _ -> null } }

    private val search = """{"resultCount":3,"results":[
        {"artistName":"아이유","collectionName":"꽃갈피 (Deluxe)","collectionId":11},
        {"artistName":"Someone","collectionName":"꽃갈피","collectionId":12},
        {"artistName":"아이유","collectionName":"꽃갈피","collectionId":13}]}"""

    @Test fun albumNeedsTheSameArtistAndName() {
        net(mapOf("https://itunes.apple.com/search" to search))
        assertEquals("13", AppleMotion.album("아이유", "꽃갈피", "KR").first)
        assertEquals("", AppleMotion.album("아이유", "꽃갈피 2", "KR").first)
        assertTrue(asked.all { it.contains("country=kr") })
    }

    /** b83 (user 12-12 Mercury "움직이는 커버 안옴"): a Spotify song's artist line holds all its artists. */
    @Test fun aSongWithSeveralArtistsFindsTheAlbumByTheFirst() {
        net(mapOf("https://itunes.apple.com/search" to """{"resultCount":2,"results":[
            {"artistName":"Imagine Dragons","collectionName":"Mercury - Acts 1 & 2","collectionId":1630230209},
            {"artistName":"JID","collectionName":"Mercury - Acts 1 & 2","collectionId":9}]}"""))
        assertEquals("1630230209", AppleMotion.album("Imagine Dragons, JID, Arcane, League of Legends", "Mercury - Acts 1 & 2", "kr").first)
        assertTrue(asked.last().contains("term=Imagine+Dragons+Mercury"))
        assertTrue(AppleMotion.sameArtist("Imagine Dragons & JID", "Imagine Dragons, JID"))
        assertTrue(AppleMotion.sameArtist("Tyler, The Creator", "Tyler, The Creator"))
        assertFalse(AppleMotion.sameArtist("JID", "Imagine Dragons, JID"))
        assertFalse(AppleMotion.sameArtist("", "Imagine Dragons"))
    }

    /**
     * b92 (user 12-12 "움직이는 커버 아직도 안오는듯", Mercury - Acts 1 & 2): the search's words only, no "-" or "&"; when
     * the first search has no such album, the album's name alone, then its name without the edition, in turn.
     */
    @Test fun theSearchTriesWordsOnlyThenTheNameAloneThenWithoutTheEdition() {
        assertEquals(listOf("Imagine Dragons Mercury Acts 1 2", "Mercury Acts 1 2", "Imagine Dragons Mercury"),
            AppleMotion.searchTerms("Imagine Dragons, JID", "Mercury - Acts 1 & 2"))
        assertEquals("꽃갈피 둘", AppleMotion.words("「꽃갈피」 둘!"))
        net(mapOf("https://itunes.apple.com/search?term=Imagine+Dragons+Mercury+Acts" to """{"resultCount":0,"results":[]}""",
            "https://itunes.apple.com/search?term=Mercury+Acts" to """{"resultCount":1,"results":[
                {"artistName":"Imagine Dragons","collectionName":"Mercury – Acts 1 & 2","collectionId":1630230209}]}"""))
        assertEquals("1630230209", AppleMotion.album("Imagine Dragons, JID, Arcane, League of Legends", "Mercury - Acts 1 & 2", "kr").first)
        assertEquals(2, asked.size)
        assertTrue(asked.none { it.contains("%26") || it.contains("-") && it.substringAfter("term=").substringBefore("&").contains("-") })
        // (none of the three: no such album, and three searches, no more)
        asked.clear(); net(mapOf("https://itunes.apple.com/search" to """{"resultCount":1,"results":[
            {"artistName":"Imagine Dragons","collectionName":"Mercury - Act 1","collectionId":5}]}"""))
        assertEquals("", AppleMotion.album("Imagine Dragons", "Mercury - Acts 1 & 2", "kr").first)
        assertEquals(3, asked.size)
    }

    private val page = """<html><script type="application/json" id="serialized-server-data">
        [{"data":{"sections":[{"items":[{"editorialVideo":{"motionDetailSquare":{"video":"https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8?x=1"},
        "motionDetailTall":{"video":"https://mvod.itunes.apple.com/itunes-assets/b/T.m3u8"},
        "motionOther":{"video":"https://evil.example.com/v.m3u8"}}}]}]}}]</script></html>"""

    @Test fun pageGivesAppleVideoAddressesOnly() {
        val (m, keys) = AppleMotion.parsePage(page)
        assertEquals(listOf("motionDetailSquare", "motionDetailTall"), m.map { it.key })
        assertTrue(keys.containsAll(listOf("editorialVideo", "motionDetailSquare", "motionDetailTall")))
        assertTrue(m.none { it.url.contains("example.com") })
        assertTrue(AppleMotion.parsePage("<html>nothing</html>").first.isEmpty())
    }

    @Test fun playlistShapeOneFile() {
        val master = """#EXTM3U
#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=720x720,CODECS="avc1.640020"
v720.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1080x1080,CODECS="avc1.640028"
v1080.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=6000000,RESOLUTION=2048x2048,CODECS="hvc1.2.4.L150"
v2048.m3u8"""
        val media = """#EXTM3U
#EXT-X-MAP:URI="clip.mp4",BYTERANGE="800@0"
#EXTINF:6.0,
#EXT-X-BYTERANGE:500000@800
clip.mp4
#EXTINF:4.5,
#EXT-X-BYTERANGE:400000@500800
clip.mp4"""
        net(mapOf(
            "https://music.apple.com/us/album/13" to page,
            "https://itunes.apple.com/search" to search,
            "https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8" to master,
            "https://mvod.itunes.apple.com/itunes-assets/a/v1080.m3u8" to media,
        ))
        val o = AppleMotion.look("아이유", "꽃갈피", "")
        assertTrue(o.line(), o.found)
        val s = o.shape!!
        assertEquals(3, s.variants.size)
        assertEquals("1080x1080 avc1", s.picked)
        assertTrue(s.oneFile)
        assertEquals(900000L, s.bytes)
        assertEquals(10.5, s.seconds, 0.01)
        assertEquals("mp4", s.ext)
        assertTrue(o.line(), o.line().startsWith("apple motion: album 13, video on the page (motionDetailSquare, motionDetailTall), 3 variants"))
        // (only Apple's hosts were asked)
        assertTrue(asked.toString(), asked.all { it.startsWith("https://itunes.apple.com/") || it.startsWith("https://music.apple.com/") || it.startsWith("https://mvod.itunes.apple.com/") })
    }

    @Test fun noVideoSaysWhichKeysThereWere() {
        net(mapOf("https://itunes.apple.com/search" to search,
            "https://music.apple.com/us/album/13" to """<script id="serialized-server-data">[{"editorialVideo":{}}]</script>"""))
        val o = AppleMotion.look("아이유", "꽃갈피", "us")
        assertFalse(o.found)
        assertEquals("apple motion: album 13, none: no video address on the album page (keys: editorialVideo)", o.line())
    }

    @Test fun hostsAllowed() {
        assertTrue(AppleMotion.videoAllowed("https://mvod.itunes.apple.com/a.m3u8"))
        assertFalse(AppleMotion.videoAllowed("http://mvod.itunes.apple.com/a.m3u8"))
        assertFalse(AppleMotion.videoAllowed("https://apple.com.evil.net/a.m3u8"))
        assertFalse(AppleMotion.videoAllowed("https://music.apple.com/a.m3u8"))
    }

    // ---- 2.5.2 M1 / M3 ----

    private val master = """#EXTM3U
#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=720x720,CODECS="avc1.640020"
v720.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1080x1080,CODECS="avc1.640028"
v1080.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=6000000,RESOLUTION=2048x2048,CODECS="avc1.640033"
v2048.m3u8"""
    private val oneMedia = """#EXTM3U
#EXT-X-MAP:URI="clip.mp4",BYTERANGE="800@0"
#EXTINF:6.0,
#EXT-X-BYTERANGE:500000@800
clip.mp4"""

    @Test fun oneFileIsThe1080H264VariantsFile() {
        net(mapOf("https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8" to master,
            "https://mvod.itunes.apple.com/itunes-assets/a/v1080.m3u8" to oneMedia))
        val (f, why) = AppleMotion.oneFile("https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8?x=1")
        assertEquals(why, "https://mvod.itunes.apple.com/itunes-assets/a/clip.mp4", f!!.url)
        assertEquals(1080, f.w); assertEquals(1080, f.h)
    }

    @Test fun piecesAreNotTakenThisRound() {
        net(mapOf("https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8" to master,
            "https://mvod.itunes.apple.com/itunes-assets/a/v1080.m3u8" to "#EXTM3U\n#EXTINF:6.0,\ns1.ts\n#EXTINF:6.0,\ns2.ts"))
        val (f, why) = AppleMotion.oneFile("https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8")
        assertEquals(null, f)
        assertEquals("2 pieces", why)
    }

    @Test fun pageSquareTakesTheSquareOneOnly() {
        net(mapOf("https://music.apple.com/kr/album/13" to page))
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8?x=1", AppleMotion.pageSquare("13", "KR").first)
        // (a tall one alone is not used this round)
        net(mapOf("https://music.apple.com/us/album/14" to """<script id="serialized-server-data">[{"editorialVideo":{"motionDetailTall":{"video":"https://mvod.itunes.apple.com/t/T.m3u8"}}}]</script>"""))
        val t = AppleMotion.pageSquare("14", "us")
        assertEquals(null, t.first); assertFalse(t.third)
        // (no answer: asked again later, not written down as none)
        AppleMotion.net = AppleMotion.Net { _, _ -> null }
        assertTrue(AppleMotion.pageSquare("15", "us").third)
    }

    /**
     * 2.8.2, user 12-13 on b105 "음직이는 머시기 아직도 안됨" (self test 12:33: the account's store had no such album and
     * it was written down as none, while the US store's page had Mercury - Acts 1 & 2's moving cover): the album is
     * looked for in the account's store, then the US and the Japanese one; and its cover on the first store's page
     * that has the album.
     */
    @Test fun anAlbumTheAccountsStoreLacksIsFoundInTheNextStore() {
        assertEquals(listOf("kr", "us", "jp"), AppleMotion.stores("KR"))
        assertEquals(listOf("us", "jp"), AppleMotion.stores("US"))
        assertEquals(listOf("us", "jp"), AppleMotion.stores(""))
        val mercury = """{"resultCount":1,"results":[{"artistName":"Imagine Dragons","collectionName":"Mercury - Acts 1 & 2","collectionId":1617908569}]}"""
        AppleMotion.net = AppleMotion.Net { url, _ ->
            asked.add(url)
            when {
                url.startsWith("https://itunes.apple.com/search") && url.endsWith("country=us") -> AppleMotion.Got(200, mercury.toByteArray())
                url.startsWith("https://itunes.apple.com/search") -> AppleMotion.Got(200, """{"resultCount":0,"results":[]}""".toByteArray())
                url == "https://music.apple.com/us/album/1617908569" -> AppleMotion.Got(200, page.toByteArray())
                else -> AppleMotion.Got(404, null)
            }
        }
        val (id, why, _) = AppleMotion.albumAnywhere("Imagine Dragons, JID, Arcane, League of Legends", "Mercury - Acts 1 & 2", "KR")
        assertEquals(why, "1617908569", id)
        assertTrue("the account's store first", asked.first().endsWith("country=kr"))
        assertTrue("Japan's is not asked once the US one has it", asked.none { it.endsWith("country=jp") })
        // (its page: the account's store answers 404 for the album, the US store's has the cover)
        asked.clear()
        val webAsked = ArrayList<String>()
        val (url, _, _) = AppleMotion.squareAnywhere("1617908569", "KR") { _, c -> webAsked += c; Triple(null, "web: token: browse page: HTTP 301", false) }
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/a/P.m3u8?x=1", url)
        assertEquals(listOf("https://music.apple.com/kr/album/1617908569", "https://music.apple.com/us/album/1617908569"), asked)
        assertEquals(listOf("kr", "us"), webAsked)
        // (nowhere: every store is named in why, and the catalog's search is asked in the first two)
        val webStores = ArrayList<String>()
        val none = AppleMotion.albumAnywhere("Nobody", "Nothing", "KR") { _, _, c -> webStores += c; Triple("", "web: no album with the same artist and name (0 results)", false) }
        assertEquals("", none.first)
        assertTrue(none.second, none.second.startsWith("kr: no album") && none.second.contains("us: no album") && none.second.contains("jp: no album"))
        assertEquals(listOf("kr", "us"), webStores)
        assertFalse(none.third)
    }

    /** A store whose page shows the album without a moving cover ends the look: the other stores are not asked for the same album. */
    @Test fun anAlbumWithoutAMovingCoverIsNotAskedOfEveryStore() {
        net(mapOf("https://music.apple.com/kr/album/20" to """<script id="serialized-server-data">[{"x":1}]</script>"""))
        val (url, why, retry) = AppleMotion.squareAnywhere("20", "KR")
        assertEquals(null, url)
        assertEquals("kr page: none on the page", why)
        assertFalse(retry)
        assertEquals(listOf("https://music.apple.com/kr/album/20"), asked)
    }

    @Test fun aSearchWithNoAnswerIsAskedAgain() {
        AppleMotion.net = AppleMotion.Net { _, _ -> null }
        assertTrue(AppleMotion.albumLook("아이유", "꽃갈피", "kr").third)
        net(mapOf("https://itunes.apple.com/search" to search))
        assertFalse(AppleMotion.albumLook("아이유", "꽃갈피 2", "kr").third)
    }

    // ---- b83 item 8: editor's notes (made-up sentences, never Apple's text) ----

    @Test fun notesArePlainText() {
        assertEquals("A record of \"firsts\" & more.\nSecond part.", AppleMotion.plain("<p>A <i>record</i> of &quot;firsts&quot; &amp; more.</p><p>Second   part.</p>"))
        assertEquals("one\ntwo", AppleMotion.plain("one<br />two"))
        assertEquals("가나 'x'", AppleMotion.plain("가나 &#39;x&#x27;"))
    }

    @Test fun notesFromTheApiNameAnywhereOnThePage() {
        val html = """<html><script id="serialized-server-data">[{"data":{"sections":[{"items":[{"title":"A","editorialNotes":{"short":"Short made-up line.","standard":"<p>Long made-up text.</p>"}}]}]}}]</script></html>"""
        val n = AppleMotion.notesOnPage(html)!!
        assertEquals("Short made-up line.", n.short); assertEquals("Long made-up text.", n.full); assertEquals("editorialNotes", n.key)
        assertEquals("Short made-up line.", n.lead)
        // (only a long one: the two lines show it)
        val l = AppleMotion.notesOnPage("""<script id="serialized-server-data">{"editorialNotes":{"standard":"Only long."}}</script>""")!!
        assertEquals("", l.short); assertEquals("Only long.", l.lead)
        // (the web page's modal name)
        val m = AppleMotion.notesOnPage("""<script id="serialized-server-data">[{"modalPresentationDescriptor":{"headerTitle":"x","paragraphText":"Made-up modal text."}}]</script>""")!!
        assertEquals("Made-up modal text.", m.full); assertEquals("modalPresentationDescriptor.paragraphText", m.key)
        // (none, or empty ones)
        assertEquals(null, AppleMotion.notesOnPage("""<script id="serialized-server-data">[{"editorialNotes":{"short":""}}]</script>"""))
        assertEquals(null, AppleMotion.notesOnPage("<html>no data</html>"))
    }

    @Test fun theProbeTellsKeysAndLengthsOnly() {
        val html = """<script id="serialized-server-data">[{"description":"Made-up words here","editorialNotes":{"short":"s","standard":"t"}}]</script>"""
        val keys = AppleMotion.noteKeys(html)
        assertTrue(keys.contains("description(18)"))
        assertTrue(keys.any { it.startsWith("editorialNotes{") })
        assertFalse(keys.any { it.contains("Made-up") })
        net(mapOf("https://music.apple.com/kr/album/13?l=ko" to html))
        val line = AppleMotion.notesProbe("13", "KR", "ko")
        assertTrue(line, line.contains("notes from editorialNotes (short 1, whole 1 chars)"))
        assertFalse(line.contains("Made-up"))
    }

    @Test fun pageNotesInTheDevicesLanguage() {
        net(mapOf("https://music.apple.com/jp/album/13?l=ja" to """<script id="serialized-server-data">[{"editorialNotes":{"standard":"作り話の文。"}}]</script>"""))
        assertEquals("作り話の文。", AppleMotion.pageNotes("13", "JP", "ja").first!!.full)
        val none = AppleMotion.pageNotes("14", "JP", "ja")
        assertEquals(null, none.first); assertFalse(none.third)
        AppleMotion.net = AppleMotion.Net { _, _ -> null }
        assertTrue(AppleMotion.pageNotes("13", "JP", "ja").third)
        assertEquals("en-US", AppleMotion.pageLang("de"))
    }
}
