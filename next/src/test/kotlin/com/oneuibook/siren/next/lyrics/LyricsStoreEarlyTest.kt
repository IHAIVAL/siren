package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The keyless machine lines laid on the early synced lyrics (BitChord study 12-12): they replace the early lyrics while the
 * lookup runs, and the lookup's own answer (the web's human translation) replaces them; a machine answer that comes after
 * the lookup ended never covers it.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsStoreEarlyTest {
    @Test
    fun machineLinesShowEarlyAndTheLookupsAnswerWins() {
        val io = Executors.newSingleThreadExecutor()
        val plain = Lyrics(listOf(Line(1000, 3000, "夜の空")), true, "LRCLIB", 180_000)
        val machine = plain.copy(lines = listOf(plain.lines[0].copy(trans = "밤하늘")), transBy = "Google 기계 번역")
        val human = plain.copy(lines = listOf(plain.lines[0].copy(trans = "밤의 하늘")), source = "Tistory · LRCLIB")
        val t = Track(TrackId.of(Source.SPOTIFY, "1"), "Song", "A", durationMs = 180_000)
        val s = PlayerState().withTrack(t, PlayerState().palette, upNext = emptyList())
        val shownEarly = CountDownLatch(1)
        val webDone = CountDownLatch(1)
        lateinit var store: LyricsStore
        store = LyricsStore(Files.createTempDirectory("lyr_early").toFile(), io, { _, key ->
            store.early(key, plain)
            shownEarly.countDown()
            webDone.await(5, TimeUnit.SECONDS)
            human
        })
        store.follow(s)
        shownEarly.await(5, TimeUnit.SECONDS)
        assertEquals(plain, (store.lyrics.value[t.id] as LyricsFor.Found).lyrics)
        store.earlyMore(t.id.value, machine)
        assertEquals("machine lines on the early lyrics", machine, (store.lyrics.value[t.id] as LyricsFor.Found).lyrics)
        webDone.countDown()
        io.submit {}.get()
        assertEquals("the web's translation replaces them", human, (store.lyrics.value[t.id] as LyricsFor.Found).lyrics)
        store.earlyMore(t.id.value, machine)
        assertEquals("too late: the lookup's answer stays", human, (store.lyrics.value[t.id] as LyricsFor.Found).lyrics)
        io.shutdown()
    }

    @Test
    fun songsAheadWaitUntilAskedAndAreNotForgotten() {
        val io = Executors.newSingleThreadExecutor()
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val now = Track(TrackId.of(Source.SPOTIFY, "1"), "Now", "A", durationMs = 180_000)
        val next = Track(TrackId.of(Source.SPOTIFY, "2"), "Next", "A", durationMs = 180_000)
        val s = PlayerState().withTrack(now, PlayerState().palette, upNext = listOf(next))
        val store = LyricsStore(Files.createTempDirectory("lyr_ahead").toFile(), io, { q, _ ->
            asked += q.title; Lyrics(listOf(Line(1000, 3000, q.title)), true, "x", 180_000)
        }, aheadIo = io)
        store.follow(s, ahead = false)
        io.submit {}.get()
        assertEquals(listOf("Now"), asked.toList())
        store.follow(s)
        io.submit {}.get()
        assertEquals(listOf("Now", "Next"), asked.toList())
        store.follow(s, ahead = false)
        io.submit {}.get()
        assertEquals("what was found ahead stays", true, store.lyrics.value[next.id] is LyricsFor.Found)
        io.shutdown()
    }
}
