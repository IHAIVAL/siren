package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.browse.BrowseItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 폴백 모드 (2.8.0): when it steps in, which songs it looks for, and which YouTube Music row it takes. */
class YtmFallbackTest {
    private fun song(id: String, title: String, artist: String, ms: Long = 0, kind: YtmKind = YtmKind.SONG) =
        YtmItem(kind, id, title, artist, artist, durationMs = ms)

    @Test fun onlyAnAccountKnownNotToBePremiumGoesStraightToYouTubeMusic() {
        assertTrue(YtmFallback.cantPlay("free"))
        assertTrue(YtmFallback.cantPlay("open"))
        assertFalse(YtmFallback.cantPlay("premium"))
        assertFalse("not known yet: Spotify is tried first", YtmFallback.cantPlay(null))
        assertFalse(YtmFallback.cantPlay(""))
    }

    @Test fun aWaitOrAnotherDeviceGoneIsNotAnsweredByTheFallback() {
        val starting = 900; val remote = intArrayOf(901, 902)
        assertFalse(YtmFallback.answers(starting, starting, remote))
        assertFalse(YtmFallback.answers(901, starting, remote))
        assertTrue("Premium required", YtmFallback.answers(403, starting, remote))
        assertTrue("the request limit", YtmFallback.answers(429, starting, remote))
        assertTrue("no device", YtmFallback.answers(0, starting, remote))
    }

    @Test fun aSongsNameIsKeptFromTheListItWasShownIn() {
        BrowseItem("track", "fb1", "spotify:track:fb1", "夜に駆ける", "YOASOBI", image = "https://i/1.jpg", durationMs = 261_000, albumUri = "spotify:album:book", albumName = "THE BOOK")
        BrowseItem("album", "fbA", "spotify:album:fbA", "THE BOOK", "YOASOBI")
        val w = YtmFallback.wanted("spotify:track:fb1")!!
        assertEquals(listOf("夜に駆ける", "YOASOBI", "https://i/1.jpg", "THE BOOK", "book"), listOf(w.title, w.artist, w.art, w.album, w.albumId))
        assertNull("an album is not a song", YtmFallback.wanted("spotify:album:fbA"))
        assertEquals("夜に駆ける YOASOBI", YtmFallback.query(w))
        assertEquals("IU", YtmFallback.query(YtmFallback.Want("u", "x", "IU, SUGA", 0)).removePrefix("x "))
        // (the player's own row of the song, without a picture, keeps the list's picture)
        YtmFallback.saw("spotify:track:fb1", "夜に駆ける", "YOASOBI", 0)
        assertEquals("https://i/1.jpg", YtmFallback.wanted("spotify:track:fb1")?.art)
        assertEquals(261_000L, YtmFallback.wanted("spotify:track:fb1")?.durationMs)
    }

    @Test fun theSameSongIsTakenOverAVideoOrAnotherVersion() {
        val w = YtmFallback.Want("spotify:track:1", "夜に駆ける", "YOASOBI", 261_000)
        val live = song("live", "夜に駆ける", "YOASOBI", 330_000)
        val mv = song("mv", "YOASOBI「夜に駆ける」 Official Music Video", "Ayase / YOASOBI", 270_000, YtmKind.VIDEO)
        val same = song("same", "夜に駆ける", "YOASOBI", 262_000)
        assertEquals("same", YtmFallback.pick(w, listOf(mv, live, same))?.id)
        assertEquals("no same name: a song of about the length", "near",
            YtmFallback.pick(w, listOf(live, song("near", "Racing into the Night", "YOASOBI", 258_000)))?.id)
        assertEquals("only a video: the video", "mv", YtmFallback.pick(w, listOf(mv))?.id)
        assertNull(YtmFallback.pick(w, listOf(YtmItem(YtmKind.ALBUM, "a", "夜に駆ける"))))
    }

    /** User 12-12 "풀백되는 노래 가끔 딴거 나옴": Coda's BLOODY STREAM played as a stranger's cover video. */
    @Test fun aStrangersVideoOrAnotherSongIsNeverTaken() {
        val w = YtmFallback.Want("spotify:track:b", "BLOODY STREAM", "Coda", 262_000)
        val cover = song("cover", "Coda - Bloody Stream Acoustic Cover", "Agunkinz", 267_000, YtmKind.VIDEO)
        val other = song("other", "Sono Chi no Sadame", "Hiroaki Tommy Tominaga", 262_500)
        assertNull("a cover by someone else, a song of the same length by another artist: none", YtmFallback.pick(w, listOf(cover, other)))
        val right = song("right", "BLOODY STREAM", "Coda", 263_000)
        assertEquals("right", YtmFallback.pick(w, listOf(cover, other, right))?.id)
        // (a name written in another script: the same artist at the same length)
        val jp = YtmFallback.Want("spotify:track:j", "死ぬか生きるか", "千葉雄喜", 165_000)
        assertEquals("romaji", YtmFallback.pick(jp, listOf(song("romaji", "Shinuka Ikiruka", "千葉雄喜", 166_000)))?.id)
        assertNull("the same artist, another length: another song", YtmFallback.pick(jp, listOf(song("x", "Shinuka Ikiruka", "千葉雄喜", 200_000))))
    }

    private fun row(type: String, id: String, title: String, artist: String, ms: Long) =
        YtmItem(YtmKind.SONG, id, title, artist, artist, durationMs = ms, videoType = "MUSIC_VIDEO_TYPE_$type")

    /**
     * User 12-13 "곡 누르면 정식곡 안나오고 다른거 나옴". The rows are what YouTube Music's search answered on 12-13 (CI probe):
     * everything comes as a "song", a stranger's cover and a slowed upload included, and other songs of the same name.
     */
    @Test fun aUsersUploadACoverOrASameNamedSongByAnotherArtistIsNeverTheSong() {
        val spin = YtmFallback.Want("spotify:track:spin", "SPIN", "Kroi", 229_000)
        val rows = listOf(
            row("OMV", "soAEvo5G9IU", "SPIN (Cover)", "tian nya", 229_000),
            row("UGC", "TqIfNZS_Wo0", "SPIN - Kroi (slowed + reverb)", "Trixie", 336_000),
            row("UGC", "azHD7yPK_GM", "Steel Ball Run: JoJo's Bizarre Adventure OP / Opening 12 \"SPIN\" by Kroi [4K]", "Kroi", 229_000),
            row("ATV", "goTC4l5HNJE", "SPIN", "BAND-MAID", 0),
            row("ATV", "1eBJQDj9eG8", "Spin", "Kurt Darren", 229_000),
            row("ATV", "imNaxVBf6y8", "スピン - SPIN", "WEST.", 248_000))
        assertNull("no row is Kroi's SPIN: none, not the nearest thing", YtmFallback.pick(spin, rows))
        assertEquals("kroi", YtmFallback.pick(spin, rows + row("ATV", "kroi", "SPIN", "Kroi", 230_000))?.id)
        assertTrue(YtmFallback.upload(rows[1]))
        assertTrue(YtmFallback.otherVersion("SPIN", "SPIN (Cover)"))
        assertFalse("the wanted title's own word", YtmFallback.otherVersion("Live and Let Die", "Live and Let Die"))
    }

    @Test fun anotherVersionOfTheSameLengthByTheSameArtistIsNotTheSong() {
        val w = YtmFallback.Want("spotify:track:h", "Heaven's falling down", "sana (sajou no hana)", 216_000)
        val inst = row("ATV", "jCoe1pewES0", "Heaven’s falling down（Instrumental）", "sana (sajou no hana)", 216_000)
        val eng = row("ATV", "Yop7XmqwMSk", "Heaven’s falling down -English Ver.-", "sana (sajou no hana)", 216_000)
        val dawn = row("ATV", "rA6qySUVGBs", "Heaven’s falling down -Dawning Ver.", "sana (sajou no hana)", 94_000)
        val song = row("ATV", "EKYxjtNRekM", "Heaven’s falling down", "sana (sajou no hana)", 216_000)
        assertEquals("EKYxjtNRekM", YtmFallback.pick(w, listOf(inst, eng, dawn, song))?.id)
        assertNull(YtmFallback.pick(w, listOf(inst, eng, dawn)))
        // (YouTube Music lists the artist under the name in the brackets)
        assertEquals("band", YtmFallback.pick(w, listOf(inst, row("ATV", "band", "Heaven’s falling down", "sajou no hana", 216_000)))?.id)
    }

    @Test fun aNameWrittenInAnotherScriptIsTheSameAtTheSameLength() {
        val w = YtmFallback.Want("spotify:track:s", "死ぬか生きるか", "千葉雄喜", 166_000)
        val real = row("ATV", "R48VvxBN78Q", "死ぬか生きるか - Shinukaikiruka", "Yuki Chiba", 166_000)
        val other = row("ATV", "rUfeedH7bbc", "勝つか死ぬか？", "New Brazil", 69_000)
        assertEquals("R48VvxBN78Q", YtmFallback.pick(w, listOf(other, real))?.id)
        assertNull("its length unknown: not sure enough", YtmFallback.pick(w, listOf(real.copy(durationMs = 0))))
        val vento = YtmFallback.Want("spotify:track:v", "il vento d'oro", "Yugo Kanno", 296_000)
        assertEquals("the artist's own spelling first", "U0TXIXTzJEY", YtmFallback.pick(vento, listOf(
            row("ATV", "FPyIMtXsIcY", "il vento d'oro", "菅野祐悟", 296_000), row("ATV", "U0TXIXTzJEY", "il vento d'oro", "Yugo Kanno", 296_000),
            row("ATV", "EEzTK6Pwq0E", "il vento d’oro", "Uiia Cat", 124_000)))?.id)
    }

    /** The song's own audio is looked for first; what was found, or not found, is kept; a failed search is asked again. */
    @Test fun aLookupAsksTheSongsSearchFirstAndKeepsWhatItFound() {
        YtmFallback.forgetLookups()
        YtmFallback.logClock = { 0L }
        val w = YtmFallback.Want("spotify:track:lk1", "BLOODY STREAM", "Coda", 262_000)
        val song = row("ATV", "uz9NT98_ulk", "BLOODY STREAM", "Coda", 262_000)
        var songs = 0; var all = 0
        val got = YtmFallback.lookup(w, 0, { songs++; listOf(song) }, { all++; emptyList() })
        assertEquals("uz9NT98_ulk", (got as YtmFallback.Found.Song).item.id)
        assertEquals("the plain search is not needed", 1 to 0, songs to all)
        YtmFallback.lookup(w, 1000, { songs++; emptyList() }, { all++; emptyList() })
        assertEquals("kept: no search the second time", 1 to 0, songs to all)
        // (only a music video has it: the plain search's rows)
        val v = YtmFallback.Want("spotify:track:lk2", "夜に駆ける", "YOASOBI", 261_000)
        val mv = YtmItem(YtmKind.VIDEO, "mv", "YOASOBI「夜に駆ける」 Official Music Video", "YOASOBI", "YOASOBI", durationMs = 270_000, videoType = "MUSIC_VIDEO_TYPE_OMV")
        assertEquals("mv", (YtmFallback.lookup(v, 0, { emptyList() }, { listOf(mv) }) as YtmFallback.Found.Song).item.id)
        // (on neither: remembered for a while, then looked for again)
        val n = YtmFallback.Want("spotify:track:lk3", "Nowhere", "Nobody", 100_000)
        var asked = 0
        // (2.8.2: "on neither" is an answer that has songs and not this one; an answer with no row at all is not one,
        // see aSearchWithoutOneSongRowIsNotTheSongMissing)
        assertEquals(YtmFallback.Found.None, YtmFallback.lookup(n, 0, { asked++; listOf(song) }, { emptyList() }))
        assertEquals(false, YtmFallback.known(n.uri, 1))
        assertEquals(YtmFallback.Found.None, YtmFallback.lookup(n, YtmFallback.MISS_MS - 1, { asked++; listOf(song) }, { emptyList() }))
        assertEquals(1, asked)
        assertNull("looked for again after a while", YtmFallback.known(n.uri, YtmFallback.MISS_MS + 1))
        YtmFallback.lookup(n, YtmFallback.MISS_MS + 1, { asked++; listOf(song) }, { emptyList() })
        assertEquals(2, asked)
        assertEquals(true, YtmFallback.known(w.uri, 0))
        assertNull(YtmFallback.known("spotify:track:never", 0))
        // (the search itself failed: said as such, and not remembered)
        val f = YtmFallback.Want("spotify:track:lk4", "Offline", "Nobody", 100_000)
        assertEquals(YtmFallback.Found.Failed, YtmFallback.lookup(f, 0, { throw java.io.IOException("no network") }, { throw java.io.IOException("no network") }))
        assertEquals("uz9NT98_ulk", (YtmFallback.lookup(f.copy(title = "BLOODY STREAM", artist = "Coda", durationMs = 262_000), 1, { listOf(song) }, { emptyList() }) as YtmFallback.Found.Song).item.id)
    }
    /**
     * User 12-13 on b105 "당연히 있는 노래를 못찾고 있음" and "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴"
     * (recording 12:39; the app was signed out of YouTube Music): the phone's search answered without one song row,
     * while the BLOODY STREAM album was there and its page listed and played the song. The song is read from its
     * album's page; and an answer with no row at all is "the search gave no songs", never "not on YouTube Music".
     */
    @Test fun aSearchWithoutOneSongRowIsNotTheSongMissing() {
        YtmFallback.forgetLookups()
        YtmFallback.logClock = { 0L }
        val w = YtmFallback.Want("spotify:track:al1", "BLOODY STREAM", "Coda", 262_000, album = "BLOODY STREAM")
        val track = YtmItem(YtmKind.SONG, "uz9NT98_ulk", "BLOODY STREAM", "Coda", "Coda", durationMs = 262_000)
        var albums = 0
        val got = YtmFallback.lookup(w, 0, { emptyList() }, { emptyList() }, { albums++; listOf(track, track.copy(id = "inst", title = "BLOODY STREAM (Instrumental)")) })
        assertEquals("uz9NT98_ulk", (got as YtmFallback.Found.Song).item.id)
        assertEquals(1, albums)
        assertTrue(YtmFallback.log.lines(0).last().contains("from its album's page"))
        assertEquals(true, YtmFallback.known(w.uri, 0))
        assertEquals("uz9NT98_ulk", YtmFallback.hit(w.uri)?.id)
        // (the songs search has it: no album page is opened)
        val v = w.copy(uri = "spotify:track:al2")
        YtmFallback.lookup(v, 0, { listOf(track) }, { emptyList() }, { albums++; emptyList() })
        assertEquals(1, albums)
        // (nothing anywhere: failed, said as such, asked again after a minute and not kept as missing for ten)
        val n = w.copy(uri = "spotify:track:al3")
        var asked = 0
        assertEquals(YtmFallback.Found.Failed, YtmFallback.lookup(n, 0, { asked++; emptyList() }, { emptyList() }, { emptyList() }))
        assertTrue(YtmFallback.log.lines(0).last().contains("search gave no song rows"))
        assertEquals(false, YtmFallback.known(n.uri, 1000))
        assertEquals(YtmFallback.Found.Failed, YtmFallback.lookup(n, YtmFallback.FAIL_MS - 1, { asked++; emptyList() }, { emptyList() }))
        assertEquals("not asked again within the minute", 1, asked)
        assertNull(YtmFallback.known(n.uri, YtmFallback.FAIL_MS + 1))
        assertEquals("uz9NT98_ulk", (YtmFallback.lookup(n, YtmFallback.FAIL_MS + 1, { asked++; listOf(track) }, { emptyList() }) as YtmFallback.Found.Song).item.id)
        // (signing in: what was not found is looked for again at once)
        val m = w.copy(uri = "spotify:track:al4")
        YtmFallback.lookup(m, 0, { emptyList() }, { emptyList() })
        assertEquals(false, YtmFallback.known(m.uri, 1))
        YtmFallback.forgetMisses()
        assertNull(YtmFallback.known(m.uri, 1))
        assertEquals("what was found stays", true, YtmFallback.known(w.uri, 1))
    }

    /** Which album pages are opened for a song: those by its artist or named as it or its album, never a stranger's, three at most. */
    @Test fun albumPagesOpenedForASongAreItsArtistsOrItsOwn() {
        val w = YtmFallback.Want("spotify:track:al5", "il vento d'oro", "Yugo Kanno", 296_000, album = "JoJo's Bizarre Adventure -Golden Wind O.S.T vol.1 Overture")
        fun album(id: String, title: String, sub: String) = YtmItem(YtmKind.ALBUM, id, title, subtitle = sub)
        val asked = ArrayList<String>()
        val opened = ArrayList<String>()
        val rows = YtmFallback.albumTracks(w, { q ->
            asked += q
            listOf(album("MPREb_cover", "Golden Wind Piano Covers", "앨범 • Some Pianist • 2020"),
                album("MPREb_ost", "JoJo's Bizarre Adventure -Golden Wind O.S.T vol.1 Overture", "앨범 • Yugo Kanno • 2018"),
                album("MPREb_single", "il vento d'oro", "싱글 • 菅野祐悟 • 2018"),
                YtmItem(YtmKind.ARTIST, "UCkanno", "Yugo Kanno"))
        }, { id -> opened += id; listOf(YtmItem(YtmKind.SONG, "song_$id", "il vento d'oro", "Yugo Kanno", "Yugo Kanno", durationMs = 296_000)) })
        assertEquals("the song's words, then its album's", listOf("il vento d'oro Yugo Kanno", "JoJo's Bizarre Adventure -Golden Wind O.S.T vol.1 Overture Yugo Kanno"), asked)
        assertEquals("the artist's own album of that name first, then the one named as the song; the stranger's never", listOf("MPREb_ost", "MPREb_single"), opened)
        assertEquals(listOf("song_MPREb_ost", "song_MPREb_single"), rows.map { it.id })
        assertNull("no album known, or it is the song's own name: one search only", YtmFallback.albumQuery(w.copy(album = "Il Vento d'Oro")))
        assertNull(YtmFallback.albumQuery(w.copy(album = "")))
    }

    /** A list's row that says Spotify can't play the song is kept; a later row of the same song that says nothing (the player's own) leaves it. */
    @Test fun aSongTheListSaysCantPlayStaysMarked() {
        YtmFallback.saw("spotify:track:np1", "il vento d'oro", "Yugo Kanno", 296_000, playable = false)
        assertTrue(YtmFallback.unplayable("spotify:track:np1"))
        YtmFallback.saw("spotify:track:np1", "il vento d'oro", "Yugo Kanno", 296_000)
        assertTrue(YtmFallback.unplayable("spotify:track:np1"))
        YtmFallback.saw("spotify:track:np1", "il vento d'oro", "Yugo Kanno", 296_000, playable = true)
        assertFalse(YtmFallback.unplayable("spotify:track:np1"))
        assertFalse("a song never listed", YtmFallback.unplayable("spotify:track:np2"))
        // (a row made from the list: its mark goes with its name)
        BrowseItem("track", "np3", "spotify:track:np3", "BLOODY STREAM", "Coda", null, durationMs = 262_000, playable = false)
        assertTrue(YtmFallback.unplayable("spotify:track:np3"))
    }
}
