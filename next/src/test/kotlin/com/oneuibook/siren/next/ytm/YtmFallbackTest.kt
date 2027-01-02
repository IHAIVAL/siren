package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.spotify.SpotifyPlayback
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
        assertFalse(YtmFallback.answers(SpotifyPlayback.STARTING))
        assertFalse(YtmFallback.answers(SpotifyPlayback.REMOTE_GONE))
        assertTrue("Premium required", YtmFallback.answers(403))
        assertTrue("the request limit", YtmFallback.answers(429))
        assertTrue("no device", YtmFallback.answers(0))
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
        // (b106: a song of about the length by the same artist under another name is not taken for it; "Racing into the
        // Night" is the song's English take, another recording)
        assertNull("no same name: a song of about the length is not it",
            YtmFallback.pick(w, listOf(live, song("near", "Racing into the Night", "YOASOBI", 258_000))))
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
        // (a title written in another script: the same artist at the same length is not enough (b106, below); the same
        // album as well is)
        val jp = YtmFallback.Want("spotify:track:j", "死ぬか生きるか", "千葉雄喜", 165_000, album = "億万長者")
        // (2.8.5: the title's reading is a word that the titles are one, the album or not; a title that is not its reading is not)
        assertEquals("romaji", YtmFallback.pick(jp, listOf(song("romaji", "Shinuka Ikiruka", "千葉雄喜", 166_000)))?.id)
        assertNull("no word that the titles are one", YtmFallback.pick(jp, listOf(song("tomo", "Team Tomodachi", "千葉雄喜", 166_000))))
        assertEquals("romaji", YtmFallback.pick(jp, listOf(song("romaji", "Shinuka Ikiruka", "千葉雄喜", 166_000).copy(album = "億万長者")))?.id)
        assertNull("the same artist, another length: another song", YtmFallback.pick(jp, listOf(song("x", "Shinuka Ikiruka", "千葉雄喜", 200_000).copy(album = "億万長者"))))
        assertNull("two of the album at that length, neither the title's reading: which one is not known", YtmFallback.pick(jp, listOf(
            song("a", "Dareda", "千葉雄喜", 166_000).copy(album = "億万長者"), song("b", "Team Tomodachi", "千葉雄喜", 164_000).copy(album = "億万長者"))))
        assertEquals("the one that is the title's reading", "a", YtmFallback.pick(jp, listOf(
            song("a", "Shinuka Ikiruka", "千葉雄喜", 166_000).copy(album = "億万長者"), song("b", "Team Tomodachi", "千葉雄喜", 164_000).copy(album = "億万長者")))?.id)
    }

    /**
     * User 12-13 on b106 "블러디 스트림 대체곡인데 왜 죠죠 그 피의 운명이 나오는거야" (screenshot: the bar plays ジョジョ その血の記憶
     * ～END OF THE WORLD by JO☆STARS ～TOMMY,Coda,JIN～ for Coda's BLOODY STREAM, 4:22 both): another song the artist
     * sings in, of the same length, its title in another script, is not the song.
     */
    @Test fun anotherSongOfTheArtistsAtTheSameLengthIsNotTheSong() {
        val w = YtmFallback.Want("spotify:track:bs", "BLOODY STREAM", "Coda", 262_000, album = "BLOODY STREAM")
        val kioku = row("ATV", "kioku", "ジョジョ その血の記憶〜END OF THE WORLD", "JO☆STARS ～TOMMY,Coda,JIN～", 263_000).copy(album = "JoJo Sonochino Kioku～end of THE WORLD～")
        val kioku2 = row("ATV", "kioku2", "JoJo Sonochino Kioku～end of THE WORLD～", "JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁", 263_000)
        assertNull(YtmFallback.pick(w, listOf(kioku, kioku2)))
        assertNull("nor without its album known", YtmFallback.pick(w.copy(album = ""), listOf(kioku.copy(album = ""))))
        // (the song itself, when it is there, as before)
        assertEquals("uz9NT98_ulk", YtmFallback.pick(w, listOf(kioku, row("ATV", "uz9NT98_ulk", "BLOODY STREAM", "Coda", 262_000)))?.id)
        // (the other wrong picks of the same report's "fallback mode: last stand-ins" row, each as logged)
        val sadame = YtmFallback.Want("spotify:track:sd", "ジョジョ〜その血の運命", "Hiroaki Tommy Tominaga", 262_000)
        val karaoke = row("ATV", "kara", "ジョジョ～その血の運命～ (原曲歌手:富永TOMMY弘明)", "歌っちゃ王", 263_000)
        assertNull("a karaoke label's take, its artist in another script", YtmFallback.pick(sadame, listOf(karaoke)))
        assertEquals("tommy", YtmFallback.pick(sadame, listOf(karaoke, row("ATV", "tommy", "ジョジョ～その血の運命～", "富永TOMMY弘明", 263_000)))?.id)
        assertNull("two artists under another script's names: which is the cover is not known", YtmFallback.pick(sadame, listOf(
            row("ATV", "tommy", "ジョジョ～その血の運命～", "富永TOMMY弘明", 263_000), row("ATV", "x", "ジョジョ～その血の運命～", "道玄坂下り隊", 262_000))))
        val giorno = YtmFallback.Want("spotify:track:gv", "裏切り者のレクイエム - Giorno Ver.", "Yugo Kanno", 219_000)
        val diavolo = row("ATV", "dia", "裏切り者のレクイエム Diavolo Ver. - Uragirimonono Requiem Diavolo Ver.", "Yugo Kanno", 0)
        assertNull("the Diavolo Ver. off the album's page (no length there) is not the Giorno Ver.", YtmFallback.pick(giorno, listOf(diavolo)))
        assertEquals("gio", YtmFallback.pick(giorno, listOf(diavolo, row("ATV", "gio", "裏切り者のレクイエム Giorno Ver. - Uragirimonono Requiem Giorno Ver.", "Yugo Kanno", 0)))?.id)
        val edm = YtmFallback.Want("spotify:track:edm", "CRAZY NOISY BIZARRE TOWN - EDM ARRANGE VER.", "THE DU", 187_000)
        assertNull("the song without the version the list names", YtmFallback.pick(edm, listOf(row("ATV", "plain", "CRAZY NOISY BIZARRE TOWN", "THE DU", 187_000))))
        assertEquals("edm", YtmFallback.pick(edm, listOf(row("ATV", "plain", "CRAZY NOISY BIZARRE TOWN", "THE DU", 187_000),
            row("ATV", "edm", "CRAZY NOISY BIZARRE TOWN (EDM ARRANGE VER.)", "THE DU", 187_000)))?.id)
        // (the right picks of that row stay: a version the list names, written without the dash; capitals; a plain "Single Version")
        assertEquals("mito", YtmFallback.pick(YtmFallback.Want("u", "BLOODY STREAM - 〜mito remix ver.〜", "Coda", 309_000),
            listOf(row("ATV", "mito", "BLOODY STREAM ～mito remix ver.～", "Coda", 310_000)))?.id)
        assertEquals("dr", YtmFallback.pick(YtmFallback.Want("u", "STAND PROUD - Dramatic Ver.", "Jin Hashimoto", 309_000),
            listOf(row("ATV", "dr", "STAND PROUD Dramatic Ver.", "JIN HASHIMOTO", 310_000)))?.id)
        assertEquals("sv", YtmFallback.pick(YtmFallback.Want("u", "Great Days - Single Version", "Karen Aoki", 243_000),
            listOf(row("ATV", "sv", "Great Days", "Karen Aoki 및 Daisuke Hasegawa", 0)))?.id)
        // (a video's title holds the song's as whole words only)
        val spin = YtmFallback.Want("spotify:track:sp", "SPIN", "Kroi", 200_000)
        assertNull(YtmFallback.pick(spin, listOf(row("OMV", "v1", "Kroi - Spinning Around [Official Video]", "Kroi", 201_000))))
        assertEquals("v2", YtmFallback.pick(spin, listOf(row("OMV", "v2", "Kroi - SPIN [Official Video]", "Kroi", 201_000)))?.id)
    }

    /**
     * User 12-13 on b108, a playlist with both greyed and YouTube's own search showing each: "없는건 아닌데 못잡네". The
     * rows are the live probe's (run 49096664320), in the order they came: the song first, its title in Latin letters
     * and its artist in kanji, the other way round from Spotify's list.
     */
    @Test fun aSongListedUnderItsReadingAndItsArtistsOtherNameIsFound() {
        val sadame = YtmFallback.Want("spotify:track:sd", "ジョジョ〜その血の運命", "Hiroaki Tommy Tominaga", 262_000)
        val anthology = "JOJO'S BIZARRE ADVENTURE -The anthology songs 1"
        val rows = listOf(
            row("ATV", "_N_Uqd7JBcM", "JOJO SONO CHINO SADAME", "富永TOMMY弘明", 263_000).copy(album = "JOJO SONO CHINO SADAME"),
            row("ATV", "T9kx9-mNKVU", "ジョジョ〜その血の運命〜 Archetype Mix Ver.", "HIROAKI TOMMY TOMINAGA", 267_000).copy(album = anthology),
            row("ATV", "xP6iYISIocw", "ジョジョ その血の記憶〜END OF THE WORLD〜", "JO☆STARS ～TOMMY,Coda,JIN～", 264_000),
            row("ATV", "qpwjDV9IIl0", "JOJO SONO CHINO SADAME(instrumental)", "富永TOMMY弘明", 263_000).copy(album = "JOJO SONO CHINO SADAME"),
            row("ATV", "tSLRBe_F9qU", "JoJo Sonochino Kioku～end of THE WORLD～", "JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁", 264_000),
            row("ATV", "yUmBqqeIKYM", "Fire of Soul", "富永TOMMY弘明", 270_000).copy(album = anthology),
            row("ATV", "uz9NT98_ulk", "BLOODY STREAM", "Coda", 262_000).copy(album = "BLOODY STREAM"),
            row("ATV", "zyoozNqEGEY", "ジョジョ～その血の運命～(カラオケ)[原曲歌手:富永TOMMY弘明]", "歌っちゃ王", 263_000),
            row("ATV", "FV9v6gpY6S4", "ジョジョ～その血の運命～ +3Key(原曲歌手:富永TOMMY弘明)", "歌っちゃ王", 263_000),
            row("ATV", "DYbbwephdns", "JOJO SONO CHINO SADAME -Archetype Mix Ver.", "富永TOMMY弘明", 267_000).copy(album = anthology),
            row("ATV", "UMZmG7VEGbY", "ジョジョ～その血の運命～ (Cover) - Jojo Sono Chino Sadame (Cover)", "Norton Beat", 244_000))
        assertEquals("_N_Uqd7JBcM", YtmFallback.pick(sadame, rows)?.id)
        // (without it none of the rest is the song: not その血の記憶 a second on, by four artists, whose title is not its reading)
        assertNull(YtmFallback.pick(sadame, rows.drop(1)))
        assertNull("その血の記憶 alone, under its Latin name", YtmFallback.pick(sadame, listOf(rows[4])))
        assertNull("nor by one artist: the title is still not その血の運命's reading", YtmFallback.pick(sadame, listOf(rows[4].copy(artist = "富永TOMMY弘明", subtitle = "富永TOMMY弘明"))))
        // (BLOODY STREAM is still not その血の記憶, under either of its names: b106's wrong song)
        val bloody = YtmFallback.Want("spotify:track:bs", "BLOODY STREAM", "Coda", 262_000, album = "BLOODY STREAM")
        assertNull(YtmFallback.pick(bloody, listOf(rows[2], rows[4], rows[0])))

        val giorno = YtmFallback.Want("spotify:track:gv", "裏切り者のレクイエム - Giorno Ver.", "Yugo Kanno", 219_000)
        val finare = "JOJO'S BIZARRE ADVENTURE -Golden Wind O.S.T vol.3 Finare"
        val g = listOf(
            row("ATV", "AMC6BpF1sxE", "Uragirimonono Requiem Giorno Ver.", "菅野祐悟", 220_000).copy(album = finare),
            row("ATV", "zbqSjq15Tbo", "Uragirimonono Requiem Diavolo Ver.", "菅野祐悟", 225_000).copy(album = finare),
            row("ATV", "x06wB8UDxMI", "裏切り者のレクイエム", "ハセガワダイスケ", 211_000),
            row("ATV", "z2HYlFfWFJk", "裏切り者のレクイエム", "Ichigon", 234_000),
            row("ATV", "tdVbx2tHo0s", "Uragirimonono Requiem - English Ver.-", "ハセガワダイスケ", 212_000),
            row("ATV", "YSohCHJWwg0", "Traitor's Requiem (From \"JoJo's Bizarre Adventure: Golden Wind\") (Spanish Cover)", "Tricker", 218_000),
            row("ATV", "eeZDGb8mDFs", "incontrollabile", "菅野祐悟", 131_000).copy(album = finare))
        assertEquals("AMC6BpF1sxE", YtmFallback.pick(giorno, g)?.id)
        assertNull("the Diavolo Ver. is not the Giorno Ver., at whatever length", YtmFallback.pick(giorno, listOf(g[1].copy(durationMs = 220_000)) + g.drop(2)))
        assertNull("its length unknown: not sure enough", YtmFallback.pick(giorno, listOf(g[0].copy(durationMs = 0))))
        assertNull("another length: another recording", YtmFallback.pick(giorno, listOf(g[0].copy(durationMs = 231_000))))
        // (two artists with that reading at that length: which is the cover is not known; the song's album settles it)
        val twin = g[0].copy(id = "twin", artist = "誰か", subtitle = "誰か", album = "")
        assertNull(YtmFallback.pick(giorno, listOf(g[0], twin)))
        assertEquals("AMC6BpF1sxE", YtmFallback.pick(giorno.copy(album = finare), listOf(twin, g[0]))?.id)
        // (a Latin name that is another artist's, not the same one's other spelling, is never taken)
        assertNull(YtmFallback.pick(giorno, listOf(g[0].copy(artist = "Someone Else", subtitle = "Someone Else"))))
    }

    @Test fun aLatinTitleIsAJapaneseOnesReadingOnlyWhenItsKanaAndWordsStandInIt() {
        assertTrue(KanaReading.same("ジョジョ〜その血の運命", "JOJO SONO CHINO SADAME"))
        assertTrue("either way round", KanaReading.same("JOJO SONO CHINO SADAME", "ジョジョ〜その血の運命"))
        assertTrue(KanaReading.same("裏切り者のレクイエム - Giorno Ver.", "Uragirimonono Requiem Giorno Ver."))
        assertTrue(KanaReading.same("夜に駆ける", "Yoru ni Kakeru"))
        assertTrue(KanaReading.same("死ぬか生きるか", "Shinukaikiruka"))
        assertTrue("a small っ, a long う", KanaReading.same("ずっと真夜中でいいのに。", "Zutto Mayonaka de Iinoni"))
        assertTrue(KanaReading.same("シャルル", "Charles").not())
        assertFalse("too long after its の", KanaReading.same("ジョジョ〜その血の運命", "JoJo Sonochino Kioku～end of THE WORLD～"))
        assertFalse("the other version's word", KanaReading.same("裏切り者のレクイエム - Giorno Ver.", "Uragirimonono Requiem Diavolo Ver."))
        assertFalse(KanaReading.same("夜に駆ける", "Racing into the Night"))
        assertFalse("END OF THE WORLD is not in BLOODY STREAM", KanaReading.same("ジョジョ その血の記憶〜END OF THE WORLD〜", "BLOODY STREAM"))
        assertFalse("kanji alone: nothing to check", KanaReading.same("運命", "Sadame"))
        assertFalse("both Japanese", KanaReading.same("夜に駆ける", "夜に駆ける"))
        assertFalse("both Latin", KanaReading.same("Sono Chi no Sadame", "BLOODY STREAM"))
        assertFalse("Hangul is not read", KanaReading.same("밤을 달리다", "Yoru ni Kakeru"))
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
        assertNull("a user's upload, the song itself or not", YtmFallback.pick(spin, listOf(row("UGC", "up", "SPIN", "Kroi", 229_000))))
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

    /** The search set 01-02: the song, its "replica" and its concert take were one row, and could be played for each other. */
    @Test fun aReplicaOrAConcertTakeIsNotTheSong() {
        val w = YtmFallback.Want("u", "怪獣の花唄", "Vaundy", 225_000)
        val replica = row("ATV", "r", "怪獣の花唄 - replica -", "Vaundy", 229_000)
        val tour = row("ATV", "t", "怪獣の花唄 (DOME TOUR 2026 \"SILENCE\")", "Vaundy", 0)
        val song = row("ATV", "s", "怪獣の花唄", "Vaundy", 225_000)
        assertNull(YtmFallback.pick(w, listOf(replica, tour)))
        assertEquals("s", YtmFallback.pick(w, listOf(replica, tour, song))?.id)
        assertEquals("the replica itself is still found", "r", YtmFallback.pick(w.copy(title = "怪獣の花唄 - replica -", durationMs = 229_000), listOf(song, tour, replica))?.id)
        assertNull("and never the song for it", YtmFallback.pick(w.copy(title = "怪獣の花唄 - replica -"), listOf(song)))
        // (a song that only says "(Live)" is no one concert, unless the length says it is)
        val live = YtmFallback.Want("l", "Hotel California (Live)", "Eagles", 432_000)
        val forum = "Hotel California (Live at The Forum, Los Angeles, CA, 10/20-22/1976)"
        assertNull(YtmFallback.pick(live, listOf(row("ATV", "f", forum, "Eagles", 0))))
        assertNull(YtmFallback.pick(live, listOf(row("ATV", "f", forum, "Eagles", 440_000))))
        assertEquals("f", YtmFallback.pick(live, listOf(row("ATV", "f", forum, "Eagles", 433_000)))?.id)
        assertEquals("its album says the concert", "f", YtmFallback.pick(live.copy(album = "Live at The Forum, Los Angeles, CA, 10/20-22/1976"), listOf(row("ATV", "f", forum, "Eagles", 0)))?.id)
        assertEquals("p", YtmFallback.pick(live, listOf(row("ATV", "p", "Hotel California (Live)", "Eagles", 0)))?.id)
        for (t in listOf("Lithium (MTV Unplugged)", "Lithium - Rehearsal", "Lithium (Outtake)", "Lithium / THE FIRST TAKE", "Lithium (콘서트)"))
            assertTrue(t, YtmFallback.otherVersion("Lithium", t))
        for (t in listOf("Tour de France", "Take On Me")) assertFalse("its own words", YtmFallback.otherVersion(t, t))
        assertFalse("take alone says nothing", YtmFallback.otherVersion("受け取って", "受け取って - Take It"))
    }

    /** 3.8.1 (the golden records' finding, user "ㅇㅇ" 12-22): YouTube Music writes some originals with the release's name. */
    @Test fun theOriginalWithItsReleasesNameIsTheSong() {
        val w = YtmFallback.Want("u", "Strobe", "deadmau5", 200_000)
        for (t in listOf("Strobe (Original Mix)", "Strobe - Original Mix", "Strobe [Original Mix]", "Strobe - Single Version", "Strobe (Single Ver.)",
            "Strobe - Album Version", "Strobe (Album Ver.) [Remastered]", "Strobe（Original Version）"))
            assertEquals(t, "a", YtmFallback.pick(w, listOf(row("ATV", "a", t, "deadmau5", 201_000)))?.id)
        // real other versions stay refused, the plain part beside them or not
        for (t in listOf("Strobe (Remix)", "Strobe - Extended Mix", "Strobe (Club Mix)", "Strobe (Archetype Mix Ver.)", "Strobe - Radio Edit", "Strobe (Mix)",
            "Strobe (Live)", "Strobe - Live Version", "Strobe (Original Mix) [Live]", "Strobe - Original Mix (Cover)", "Strobe (Original Karaoke Version)",
            "Strobe - Single Version - Acoustic Ver.", "Strobe (English Ver.)", "Strobe (Cover)", "Strobe - Instrumental Version", "Strobe (Album Mix) (Slowed)"))
            assertNull(t, YtmFallback.pick(w, listOf(row("ATV", "a", t, "deadmau5", 201_000))))
        // a version the list names is still asked for
        assertNull(YtmFallback.pick(w.copy(title = "Strobe - Club Mix"), listOf(row("ATV", "a", "Strobe (Original Mix)", "deadmau5", 201_000))))
        assertNull("another length is another take", YtmFallback.pick(w, listOf(row("ATV", "a", "Strobe (Original Mix)", "deadmau5", 260_000))))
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
        YtmFallback.logClock = { 0L }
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
