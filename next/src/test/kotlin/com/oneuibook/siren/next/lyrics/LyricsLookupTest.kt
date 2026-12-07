package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** 2.0.0 b68 bundle 나 (items 8, 12, 18): how a song's lyrics are looked up, kept and shown (LyricsStore). */
@RunWith(RobolectricTestRunner::class)
class LyricsLookupTest {
    private val t = Track(TrackId.of(Source.SPOTIFY, "hana"), "花占い", "Vaundy", durationMs = 207_000)
    private fun state(up: List<Track> = emptyList()) = PlayerState().withTrack(t, PlayerState().palette, upNext = up)
    private fun lyr(source: String) = Lyrics(listOf(Line(1000, 3000, "line")), true, source, 207_000)
    private fun drain(io: ExecutorService) { repeat(3) { io.submit {}.get() } }

    @Test fun l4FoundWithoutTheIsrcLookedUpOnceMoreForTheSongsNextStart() {
        val dir = Files.createTempDirectory("lyr_l4").toFile()
        val io = Executors.newSingleThreadExecutor()
        // first play: no ISRC anywhere, QQ's lyrics
        LyricsStore(dir, io, { _, _ -> lyr("QQ Music") }, isrcKnown = { false }).follow(state())
        drain(io)
        // next start: the ISRC is known now (the song info panel was opened): what was kept shows, Apple's is looked up
        var asked = 0
        val s2 = LyricsStore(dir, io, { _, _ -> asked++; lyr(AppleTtml.NAME) }, isrcKnown = { true }, lateIsrc = { true })
        s2.follow(state())
        drain(io)
        assertEquals("never swapped while it plays", "QQ Music", (s2.lyrics.value[t.id] as LyricsFor.Found).lyrics.source)
        assertEquals(1, asked)
        // the start after that: Apple's, and no more lookups
        val s3 = LyricsStore(dir, io, { _, _ -> asked++; lyr("x") }, isrcKnown = { true }, lateIsrc = { true })
        s3.follow(state())
        drain(io)
        assertEquals(AppleTtml.NAME, (s3.lyrics.value[t.id] as LyricsFor.Found).lyrics.source)
        assertEquals("looked up once only", 1, asked)
        io.shutdown(); dir.deleteRecursively()
    }

    @Test fun l4LinkedByHandIsNeverLookedUpAgain() {
        val dir = Files.createTempDirectory("lyr_l4b").toFile()
        val io = Executors.newSingleThreadExecutor()
        LyricsStore(dir, io, { _, _ -> lyr("QQ Music") }, isrcKnown = { false }).follow(state())
        drain(io)
        var asked = 0
        val s2 = LyricsStore(dir, io, { _, _ -> asked++; lyr(AppleTtml.NAME) }, pinned = { LyricsFor.Found(lyr("Pasted")) }, isrcKnown = { true }, lateIsrc = { true })
        s2.follow(state())
        drain(io)
        assertEquals(0, asked)
        assertTrue((s2.lyrics.value[t.id] as LyricsFor.Found).lyrics.source == "Pasted")
        io.shutdown(); dir.deleteRecursively()
    }
}
