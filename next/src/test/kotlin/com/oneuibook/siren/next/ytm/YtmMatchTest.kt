package com.oneuibook.siren.next.ytm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A YouTube Music song handed to Spotify, Apple Music or the phone to play (user 12-11): no YouTube audio. */
class YtmMatchTest {
    /** The title and artist a video is looked for by. */
    private fun named(title: String, channel: String) = YtmMatch.wanted(YtmItem(YtmKind.VIDEO, "v", title, artist = channel))!!.let { it.title to it.artist }

    private fun accepts(w: YtmMatch.Wanted, title: String, artist: String, durationMs: Long) =
        YtmMatch.pick(w, listOf(title), { it }, { artist }, { durationMs }) != null

    @Test fun onlySongsAndVideosAreHandedOver() {
        assertNull(YtmMatch.wanted(YtmItem(YtmKind.ALBUM, "MPREb_1", "LILAC")))
        assertNull(YtmMatch.wanted(YtmItem(YtmKind.ARTIST, "UC1", "IU")))
        assertNull(YtmMatch.wanted(YtmItem(YtmKind.PLAYLIST, "VLPL1", "Mix")))
        val w = YtmMatch.wanted(YtmItem(YtmKind.SONG, "v7bnOxV4jAc", "라일락", artist = "아이유", durationMs = 214_000))!!
        assertEquals("라일락", w.title)
        assertEquals("아이유", w.artist)
        assertEquals(214_000L, w.durationMs)
        assertEquals("v7bnOxV4jAc", w.videoId)
    }

    @Test fun aVideoTitleLosesItsTagsAndNamesItsArtist() {
        assertEquals("Celebrity" to "IU(아이유)", named("[MV] IU(아이유) _ Celebrity", "1theK (원더케이)"))
        assertEquals("LOVE DIVE" to "IVE", named("IVE - LOVE DIVE (Official Video)", "starshipTV"))
        assertEquals("LOVE DIVE" to "IVE 아이브", named("IVE 아이브 'LOVE DIVE' MV", "STARSHIP"))
        assertEquals("Love wins all" to "IU", named("IU 'Love wins all' MV", "이지금 [IU Official]"))
        // the channel is the artist: kept
        assertEquals("Hype Boy" to "NewJeans", named("NewJeans - Hype Boy [Lyric Video]", "NewJeans"))
        // a plain title stays as it is ('n' is not a quoted title)
        assertEquals("Rock 'n' Roll Star" to "Oasis", named("Rock 'n' Roll Star", "Oasis"))
        assertEquals("Don't Start Now" to "Dua Lipa", named("Don't Start Now (Official Music Video)", "Dua Lipa"))
    }

    @Test fun theLookupsUseTheFirstArtist() {
        val w = YtmMatch.Wanted("Seven", "Jung Kook & Latto", 184_000, "x")
        assertEquals("track:\"Seven\" artist:\"Jung Kook\"", YtmMatch.spotifyQueries(w)[0])
        assertEquals("Seven Jung Kook", YtmMatch.appleTerm(w))
    }

    @Test fun aCandidateIsTheSameSongByTitleArtistAndLength() {
        val w = YtmMatch.Wanted("라일락", "아이유", 214_000, "v7bnOxV4jAc")
        assertTrue(accepts(w, "라일락", "아이유", 215_000))
        assertTrue("an unknown length does not reject", accepts(w, "라일락", "아이유", 0))
        assertFalse("a live take is another recording", accepts(w, "라일락", "아이유", 260_000))
        assertFalse(accepts(w, "Flu", "아이유", 214_000))
        val picked = YtmMatch.pick(w, listOf("Flu" to 188_000L, "라일락 (Live)" to 300_000L, "라일락" to 214_500L),
            { it.first }, { "아이유" }, { it.second })
        assertEquals("라일락" to 214_500L, picked)
        assertNull(YtmMatch.pick(w, listOf("Flu" to 188_000L), { it.first }, { "아이유" }, { it.second }))
    }
}
