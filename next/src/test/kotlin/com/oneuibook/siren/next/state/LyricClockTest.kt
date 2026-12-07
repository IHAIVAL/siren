package com.oneuibook.siren.next.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * b67 C1 (0.0.17 plan B): the lyrics' own clock eases toward the player's reports, never back, and takes one at once
 * only on a seek, a song change, play ↔ pause or a big lag.
 */
class LyricClockTest {
    private val song = "spotify:track:x"

    private fun near(want: Long, got: Long, tol: Long, what: String = "") =
        assertTrue("$what: want $want ± $tol, got $got", kotlin.math.abs(want - got) <= tol)

    /** Runs the clock frame by frame (16 ms) from [from] to [to], the playback given by [p] at each time. */
    private fun run(c: LyricClock, from: Long, to: Long, p: (Long) -> Playback): List<Long> {
        val out = ArrayList<Long>()
        var t = from
        while (t <= to) { out += c.at(p(t), song, t); t += 16 }
        return out
    }

    @Test fun evenReportsGiveTheSameTimeAsNow() {
        val c = LyricClock()
        val p = Playback(playing = true, positionMs = 10_000, reportedAtMs = 1_000, durationMs = 200_000)
        val got = run(c, 1_000, 5_000) { p }
        near(p.positionAt(1_000 + (got.size - 1) * 16L), got.last(), 2)
    }

    @Test fun aLateReportIsMetWithoutGoingBack() {
        val c = LyricClock()
        val a = Playback(playing = true, positionMs = 10_000, reportedAtMs = 0, durationMs = 200_000)
        run(c, 0, 2_000) { a }
        // (a report 120 ms behind: the clock is ahead, slows, never steps back)
        val b = a.copy(positionMs = a.positionAt(2_016) - 120, reportedAtMs = 2_016)
        val got = run(c, 2_016, 5_016) { b }
        for (i in 1 until got.size) assertTrue("never back at $i: ${got[i - 1]} → ${got[i]}", got[i] >= got[i - 1])
        near(b.positionAt(2_016 + (got.size - 1) * 16L), got.last(), 20, "met within 3 s")
        assertEquals(0, c.snaps)
    }

    @Test fun aReportFarAheadIsTakenAtOnce() {
        val c = LyricClock()
        val a = Playback(playing = true, positionMs = 10_000, reportedAtMs = 0, durationMs = 200_000)
        run(c, 0, 1_000) { a }
        val b = a.copy(positionMs = a.positionAt(1_016) + 600, reportedAtMs = 1_016)
        assertEquals(b.positionAt(1_016), c.at(b, song, 1_016))
        assertEquals(1, c.snaps)
    }

    @Test fun aSmallLeadIsEasedNotJumped() {
        val c = LyricClock()
        val a = Playback(playing = true, positionMs = 10_000, reportedAtMs = 0, durationMs = 200_000)
        run(c, 0, 1_000) { a }
        val before = c.at(a, song, 1_016)
        val b = a.copy(positionMs = a.positionAt(1_032) + 150, reportedAtMs = 1_032)
        val now = c.at(b, song, 1_032)
        assertTrue("eased: ${now - before}", now - before in 15L..20L)
        val got = run(c, 1_048, 4_048) { b }
        near(b.positionAt(1_048 + (got.size - 1) * 16L), got.last(), 20)
    }

    @Test fun aSeekBackTheUserAskedForIsTakenAtOnce() {
        val c = LyricClock()
        val a = Playback(playing = true, positionMs = 60_000, reportedAtMs = 0, durationMs = 200_000)
        run(c, 0, 1_000) { a }
        val b = a.copy(positionMs = 59_500, reportedAtMs = 1_016).seeked()
        assertEquals(59_500L, c.at(b, song, 1_016))
    }

    @Test fun pausedStandsStill() {
        val c = LyricClock()
        val a = Playback(playing = true, positionMs = 10_000, reportedAtMs = 0, durationMs = 200_000)
        run(c, 0, 1_000) { a }
        val b = a.copy(playing = false, positionMs = 11_020, reportedAtMs = 1_016)
        val got = run(c, 1_016, 3_000) { b }
        assertTrue(got.all { it == 11_020L })
    }

    @Test fun speedIsKept() {
        val c = LyricClock()
        val a = Playback(playing = true, positionMs = 10_000, reportedAtMs = 0, speed = 1.25f, durationMs = 200_000)
        val got = run(c, 0, 4_000) { a }
        near(a.positionAt((got.size - 1) * 16L), got.last(), 2)
    }

    @Test fun aSongChangeIsTakenAtOnce() {
        val c = LyricClock()
        val a = Playback(playing = true, positionMs = 100_000, reportedAtMs = 0, durationMs = 200_000)
        run(c, 0, 1_000) { a }
        val b = Playback(playing = true, positionMs = 0, reportedAtMs = 1_016, durationMs = 180_000)
        assertEquals(0L, c.at(b, "spotify:track:y", 1_016))
    }

    /** C4: where the bar kept its own clock, the lyrics follow what the player said. */
    @Test fun theHeardReportIsFollowedNotTheKeptOne() {
        val p = Playback(playing = true, positionMs = 10_000, reportedAtMs = 500, durationMs = 200_000, heardMs = 10_300, heardAtMs = 500)
        assertEquals(10_800L, p.heardAt(1_000))
        assertEquals(10_500L, p.positionAt(1_000))
        // (any later change leaves it behind)
        assertEquals(10_500L, p.copy(reportedAtMs = 501, positionMs = 9_999).heardAt(1_002))
    }
}
