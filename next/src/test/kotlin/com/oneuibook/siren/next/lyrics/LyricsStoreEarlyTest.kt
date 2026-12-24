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

    /**
     * (12-23, "듀엣 좌우 가사와 배경 보컬") Apple's lyrics kept before the app read who sings a line: shown as they are, looked
     * up once more behind them, and the song's next start has the singers. Another source's answer never replaces them.
     */
    @Test
    fun appleLyricsKeptBeforeTheSingersWereReadAreLookedUpOnce() {
        val t = Track(TrackId.of(Source.SPOTIFY, "1"), "Song", "A", durationMs = 180_000)
        val s = PlayerState().withTrack(t, PlayerState().palette, upNext = emptyList())
        val old = Lyrics(listOf(Line(1000, 3000, "one"), Line(4000, 6000, "two")), true, "Apple Music (lrc.red)", 180_000)
        val duet = old.copy(lines = listOf(old.lines[0].copy(voice = 1, backing = Backing(2500, 3500, "ooh")), old.lines[1].copy(voice = 2)))
        val other = old.copy(source = "LRCLIB", lines = listOf(Line(1000, 3000, "another")))
        val dir = Files.createTempDirectory("lyr_singers").toFile()
        var asked = 0
        // the song started in a new run of the app: what it shows, once every lookup has ended
        fun start(answer: Lyrics): Lyrics {
            val io = Executors.newSingleThreadExecutor()
            val ahead = Executors.newSingleThreadExecutor()
            val store = LyricsStore(dir, io, { _, _ -> asked++; answer }, aheadIo = ahead)
            store.follow(s)
            io.submit {}.get()
            ahead.submit {}.get()
            io.shutdown(); ahead.shutdown()
            return (store.lyrics.value[t.id] as LyricsFor.Found).lyrics
        }
        assertEquals(old, start(old))
        assertEquals(1, asked)
        val file = dir.walk().single { it.isFile }
        file.writeText(file.readText().also { assertEquals(true, "\"r\":5" in it) }.replace("\"r\":5", "\"r\":3"))
        assertEquals("the kept ones show", old, start(other))
        assertEquals(2, asked)
        assertEquals("another source's do not replace them", old, start(duet))
        assertEquals(3, asked)
        assertEquals("the next start has the singers", duet, start(other))
        assertEquals("and no lookup more", 3, asked)
    }
}
