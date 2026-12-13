package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The songs-ahead work held back after a song change (BitChord study 12-12): when each stage comes, and only once. */
class SongStagesTest {
    private var now = 10_000L
    private val waiting = ArrayList<Pair<Long, () -> Unit>>()
    private val stages = SongStages({ now }) { ms, f -> waiting += (now + ms) to f }
    private var kicks = 0

    private fun id(n: Int) = TrackId.of(Source.SPOTIFY, "s$n")
    private fun advance(ms: Long) {
        now += ms
        val due = waiting.filter { it.first <= now }
        waiting.removeAll(due.toSet())
        due.forEach { it.second() }
    }

    @Test fun theFirstSongWaitsForNothing() {
        stages.follow(id(1)) { kicks++ }
        assertTrue(stages.due(SongStages.ART_AHEAD_MS))
        assertTrue(stages.due(SongStages.LYRICS_AHEAD_MS))
        assertTrue(waiting.isEmpty())
    }

    @Test fun aSongChangeHoldsTheStagesAndKicksAsEachComes() {
        stages.follow(id(1)) { kicks++ }
        stages.follow(id(2)) { kicks++ }
        assertFalse(stages.due(SongStages.ART_AHEAD_MS))
        advance(599); assertFalse(stages.due(SongStages.ART_AHEAD_MS)); assertEquals(0, kicks)
        advance(1); assertTrue(stages.due(SongStages.ART_AHEAD_MS)); assertFalse(stages.due(SongStages.LYRICS_AHEAD_MS)); assertEquals(1, kicks)
        advance(650); assertTrue(stages.due(SongStages.LYRICS_AHEAD_MS)); assertEquals(2, kicks)
        // (the same song again: nothing new)
        stages.follow(id(2)) { kicks++ }
        assertTrue(waiting.isEmpty())
    }

    @Test fun anotherSkipStartsOverAndTheOldKicksAreDropped() {
        stages.follow(id(1)) { kicks++ }
        stages.follow(id(2)) { kicks++ }
        advance(400)
        stages.follow(id(3)) { kicks++ }
        advance(300)
        assertEquals("the first skip's 600 ms kick is stale", 0, kicks)
        assertFalse(stages.due(SongStages.ART_AHEAD_MS))
        advance(300)
        assertEquals(1, kicks)
    }
}
