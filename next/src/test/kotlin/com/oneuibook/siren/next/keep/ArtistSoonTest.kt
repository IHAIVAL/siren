package com.oneuibook.siren.next.keep

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 2.0.0 b68 item 17 R5: the playing and the next song's artist made ready before the page is opened. */
class ArtistSoonTest {
    private var clock = 1_000_000_000_000L
    private val ran = ArrayList<String>()

    private fun t(id: String, artistId: String, artist: String, src: Source = Source.SPOTIFY) =
        Track(TrackId.of(src, id), "Song $id", artist, "Album $id", artistId = artistId)

    private fun st(vararg l: Track) = PlayerState(track = l.first(), upNext = l.drop(1))

    @Before fun on() { ArtistSoon.off = false; ArtistSoon.run = { it.run() } }
    @After fun back() { ArtistSoon.off = true }

    private fun follow(s: PlayerState, allowed: Boolean = true, due: (String) -> Boolean = { true }) =
        ArtistSoon.follow(s, { allowed }, due, { w -> ran += w.id + "|" + w.name + "|" + w.titles.joinToString("/") }, { clock })

    @Test fun thisSongsAndTheNextSongsFirstArtistsOnly() {
        val w = ArtistSoon.wanted(st(t("1", "aA", "Vaundy, milet"), t("2", "aA", "Vaundy"), t("3", "aC", "C")))
        assertEquals(1, w.size)
        assertEquals("aA", w[0].id)
        assertEquals("Vaundy", w[0].name)
        assertEquals(listOf("Song 1", "Album 1", "Song 2", "Album 2"), w[0].titles)
        // not a Spotify song, or no artist id: nothing
        assertTrue(ArtistSoon.wanted(st(t("x", "aL", "Local", Source.LOCAL), t("y", "", "Y"))).isEmpty())
    }

    @Test fun eachArtistAskedOnceInHalfAnHourWhenAllowedAndDue() {
        follow(st(t("s1", "soon1", "One"), t("s2", "soon2", "Two")))
        assertEquals(listOf("soon1|One|Song s1/Album s1", "soon2|Two|Song s2/Album s2"), ran)
        // the titles are there for the page at once (R1)
        assertTrue(ArtistFetch.hints("soon1").containsAll(listOf("Song s1", "Album s1")))
        // the same songs again (the player's every change): nothing
        follow(st(t("s1", "soon1", "One"), t("s2", "soon2", "Two")))
        assertEquals(2, ran.size)
        // the next song: soon2 was asked a moment ago, soon3 is new
        follow(st(t("s2", "soon2", "Two"), t("s3", "soon3", "Three")))
        assertEquals("soon3|Three|Song s3/Album s3", ran.last())
        assertEquals(3, ran.size)
        // half an hour on, asked again
        clock += ArtistSoon.AGAIN_MS
        follow(st(t("s1", "soon1", "One")))
        assertEquals("soon1|One|Song s1/Album s1", ran.last())
        // a record not due is not asked; nothing when not allowed (network rule, Apple's look off), hints still given
        follow(st(t("s4", "soon4", "Four")), due = { false })
        follow(st(t("s5", "soon5", "Five")), allowed = false)
        assertEquals(4, ran.size)
        assertTrue(ArtistFetch.hints("soon5").contains("Song s5"))
    }
}
