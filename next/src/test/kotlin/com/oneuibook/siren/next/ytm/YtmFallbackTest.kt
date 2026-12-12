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

    @Test fun theSongsToFindAreTheShownOnesFromTheTappedOn() {
        BrowseItem("track", "fb1", "spotify:track:fb1", "夜に駆ける", "YOASOBI", durationMs = 261_000)
        BrowseItem("track", "fb2", "spotify:track:fb2", "アイドル", "YOASOBI", durationMs = 213_000)
        BrowseItem("album", "fbA", "spotify:album:fbA", "THE BOOK", "YOASOBI")
        val w = YtmFallback.wants(listOf("spotify:track:fbX", "spotify:track:fb1", "spotify:track:fb2"), 1)
        assertEquals(listOf("夜に駆ける", "アイドル"), w.map { it.title })
        assertNull("an album is not a song", YtmFallback.wanted("spotify:album:fbA"))
        assertEquals("夜に駆ける YOASOBI", YtmFallback.query(w[0]))
        assertEquals("IU", YtmFallback.query(YtmFallback.Want("u", "x", "IU, SUGA", 0)).removePrefix("x "))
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

    @Test fun theFoundSongsKeepTheListsOrder() {
        val wants = listOf(YtmFallback.Want("1", "A", "X", 0), YtmFallback.Want("2", "B", "X", 0), YtmFallback.Want("3", "C", "X", 0))
        val got = YtmFallback.resolve(wants) { q -> if (q.startsWith("B")) emptyList() else listOf(song(q.take(1), q.take(1), "X")) }
        assertEquals("a song not found is left out", listOf("A", "C"), got.map { it.id })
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

    @Test fun theWholeListIsLookedUpNotOnlyTheFirstSongs() {
        val uris = (1..30).map { "spotify:track:whole$it" }
        uris.forEachIndexed { i, u -> YtmFallback.saw(u, "Song $i", "X", 0) }
        assertEquals(YtmFallback.AHEAD, YtmFallback.wants(uris, 2).size)
        assertEquals(28, YtmFallback.wants(uris, 2, YtmFallback.LIST_MAX).size)
    }
}
