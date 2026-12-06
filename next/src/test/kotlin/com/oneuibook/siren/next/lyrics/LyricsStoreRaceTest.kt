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
import java.util.concurrent.Executors

/**
 * The app follows every change of the player's state on the main thread while the lyrics arrive on the lookup thread
 * (CI run 41, 12-06: on the phone window the song's lyrics stayed "looking" until they were linked again; the preview,
 * the page and the raised block's line were all missing). A follow that read the map just before the lyrics were put
 * and wrote it just after threw them away, and nothing asked again for a song already asked.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsStoreRaceTest {
    @Test
    fun lyricsThatArriveDuringAFollowAreKept() {
        val io = Executors.newSingleThreadExecutor()
        val found = Lyrics(listOf(Line(1000, 3000, "line")), true, "x", 180_000)
        val t = Track(TrackId.of(Source.SPOTIFY, "1"), "Song", "A", durationMs = 180_000)
        val s = PlayerState().withTrack(t, PlayerState().palette, upNext = emptyList())
        val root = Files.createTempDirectory("lyr_race").toFile()
        var lost = 0
        repeat(ROUNDS) { n ->
            val store = LyricsStore(java.io.File(root, "r$n"), io, { _, _ -> found })
            store.follow(s)
            val until = System.nanoTime() + 50_000_000L
            while (store.lyrics.value[t.id] !is LyricsFor.Found && System.nanoTime() < until) store.follow(s)
            io.submit {}.get()
            store.follow(s)
            if (store.lyrics.value[t.id] !is LyricsFor.Found) lost++
        }
        io.shutdown()
        root.deleteRecursively()
        assertEquals("rounds in which the lyrics that had arrived were gone", 0, lost)
    }

    private companion object { const val ROUNDS = 300 }
}
