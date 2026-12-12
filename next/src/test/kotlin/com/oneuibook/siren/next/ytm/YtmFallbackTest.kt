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
}
