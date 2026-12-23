package com.oneuibook.siren.next.ytm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/VIDEO_PLAN.md 2.3: a video's pictures go by the song's clock, and the sound is never asked to wait for them. */
class PicturePaceTest {
    /** 25 pictures a second for [ms]; every [key] ms one that can be started from. [cost]: what decoding one takes, ms. */
    private inner class Film(val ms: Long = 60_000, val key: Long = 5_000, var cost: Long = 1) : Pictures {
        var at = 0L
        var stuck = false
        val shown = ArrayList<Pair<Long, Long>>()
        val seeks = ArrayList<Long>()
        override fun next(): Long? { now += 1; return if (stuck || at >= ms) null else at }
        override fun show() { shown += now to at; now += cost; at += 40 }
        override fun skip() { now += cost; at += 40 }
        override fun seek(ms: Long) { seeks += ms; now += 5; at = ms / key * key }
        override val ended get() = at >= ms
    }

    /** The song: plays from [from] at [since]; [mark] counts the seeks. */
    private var now = 1_000L
    private var from = 0L
    private var since = 1_000L
    private var playing = true
    private var mark = 0
    private fun song() = SongPlace(if (playing) from + now - since else from, playing, mark)
    private fun play(on: Boolean) { from = song().ms; since = now; playing = on }
    private fun jump(ms: Long, told: Boolean = true) { from = ms; since = now; if (told) mark++ }

    private val pace = PicturePace()
    private fun run(f: Film, ms: Long, on: Boolean = true) {
        val until = now + ms
        // (the film moves the clock too, by what decoding takes)
        while (now < until) { val wait = pace.step(now, song(), on, f); now += maxOf(wait, 1L) }
    }

    /** How far a picture was from the song when it was let go, with the frame it takes to get on the screen. */
    private fun off(s: Pair<Long, Long>) = s.second - (from + s.first + PicturePace.LEAD - since)

    @Test fun picturesComeWithTheSong() {
        val f = Film()
        run(f, 4_000)
        assertTrue("all of them: ${f.shown.size}", f.shown.size in 97..101)
        assertEquals("none left out", 0, pace.skipped)
        assertEquals(0, pace.behind)
        // (the first is there as soon as it can be, the others wait for their time)
        for (s in f.shown.drop(1)) assertTrue("${s.second} let go ${off(s)} ms off", off(s) in -PicturePace.WAIT - 5..1)
    }

    @Test fun startsWhereTheSongIs() {
        from = 23_000
        val f = Film()
        run(f, 1_000)
        assertEquals("asked for once, at the song's place", listOf(23_000L), f.seeks)
        assertTrue("those before it are gone through unseen: ${f.shown.first()}", f.shown.first().second >= 23_000 - PicturePace.LATE)
        assertEquals("the way there is not falling behind", 0, pace.behind)
    }

    @Test fun aPauseLeavesTheLastPicture() {
        val f = Film()
        run(f, 1_000)
        play(false)
        run(f, 200)
        val n = f.shown.size
        val at = pace.at
        run(f, 5_000)
        assertEquals("nothing more", n, f.shown.size)
        assertEquals(at, pace.at)
        play(true)
        run(f, 1_000)
        assertEquals("on from there, no new start", listOf(0L), f.seeks)
        assertEquals("nothing left out", 0, pace.skipped)
        assertTrue(f.shown.size > n + 20)
    }

    @Test fun turnedOnWhilePausedShowsThatPlace() {
        from = 12_340; playing = false
        val f = Film()
        run(f, 2_000)
        assertEquals("one picture", 1, f.shown.size)
        assertEquals("the one of the place", 12_340f, f.shown[0].second.toFloat(), 40f)
    }

    @Test fun aSeekWhilePausedShowsTheNewPlace() {
        val f = Film()
        run(f, 500)
        play(false)
        run(f, 500)
        val n = f.shown.size
        jump(30_000)
        run(f, 1_000)
        assertEquals(n + 1, f.shown.size)
        assertEquals(30_000f, pace.at.toFloat(), 40f)
    }

    @Test fun aJumpGoesOnFromTheNewPlace() {
        val f = Film()
        run(f, 1_000)
        jump(41_000)
        run(f, 1_000)
        assertEquals(listOf(0L, 41_000L), f.seeks)
        jump(10_000, told = false)
        run(f, 1_000)
        assertEquals("one the clock alone shows", listOf(0L, 41_000L, 10_000L), f.seeks)
        assertTrue("with the song again", off(f.shown.last()) in -PicturePace.LATE..1)
        assertEquals(0, pace.behind)
    }

    /** A little ahead is gone through: a new start would take longer, and it would fetch again. */
    @Test fun aSmallJumpForwardGoesThrough() {
        val f = Film()
        run(f, 1_000)
        jump(2_500)
        run(f, 500)
        assertEquals(listOf(0L), f.seeks)
        assertTrue(off(f.shown.last()) in -PicturePace.LATE..1)
    }

    /** Decoding slower than the song: known within a second or two (one step less is fetched then), and never quite still. */
    @Test fun tooSlowIsKnownSoon() {
        val f = Film(cost = 55)
        run(f, 1_500)
        assertTrue("${pace.behind} times after 1.5 s", pace.behind >= 2)
        run(f, 18_500)
        assertTrue("most are left out: ${pace.skipped}", pace.skipped > f.shown.size * 3)
        assertTrue("some are left: ${f.shown.size}", f.shown.size > 10)
        assertTrue("not a new start all the time: ${f.seeks.size}", f.seeks.size <= 1 + 20_000 / PicturePace.AGAIN)
    }

    /** Slower for a moment only: caught up by leaving pictures out, and not counted. */
    @Test fun aMomentsLatenessIsMadeUp() {
        val f = Film()
        run(f, 1_000)
        now += 600
        run(f, 1_000)
        assertTrue(pace.skipped in 10..20)
        assertEquals(0, pace.behind)
        assertTrue(off(f.shown.last()) in -PicturePace.LATE..1)
    }

    /** What is fetched stops for a while: the last picture stays, and afterwards it is with the song again. */
    @Test fun aStopInFetchingLeavesTheLastPicture() {
        val f = Film()
        run(f, 1_000)
        val n = f.shown.size
        f.stuck = true
        run(f, 6_000)
        assertEquals(n, f.shown.size)
        f.stuck = false
        run(f, 1_000)
        assertTrue("with the song: ${off(f.shown.last())}", off(f.shown.last()) in -PicturePace.LATE..1)
    }

    /** The slide of the player, or a page over it: the pictures stand, then go on where the song is. */
    @Test fun heldThenOnFromTheSongsPlace() {
        val f = Film()
        run(f, 1_000)
        val n = f.shown.size
        run(f, 6_000, on = false)
        assertEquals(n, f.shown.size)
        run(f, 1_000)
        assertTrue("with the song: ${off(f.shown.last())}", off(f.shown.last()) in -PicturePace.LATE..1)
        assertEquals("it did not fall behind", 0, pace.behind)
    }

    @Test fun theEndLeavesTheLastPicture() {
        val f = Film(ms = 2_000)
        run(f, 5_000)
        assertEquals(1_960L, pace.at)
        jump(500)
        run(f, 500)
        assertTrue("back into it", pace.at in 500L..1_100L)
    }

    /** No place known (the song is not there yet): nothing is asked for. */
    @Test fun noSongAsksForNothing() {
        val f = Film()
        assertEquals(PicturePace.IDLE, pace.step(now, null, true, f))
        assertTrue(f.seeks.isEmpty() && f.shown.isEmpty())
    }

    /** Another size takes over: it starts where the song is, and that is not falling behind. */
    @Test fun anotherSizeTakesOver() {
        run(Film(), 3_000)
        val g = Film()
        pace.over()
        run(g, 1_000)
        assertEquals(1, g.seeks.size)
        assertTrue(g.seeks[0] in 2_900L..3_200L)
        assertTrue(off(g.shown.last()) in -PicturePace.LATE..1)
        assertEquals(0, pace.behind)
    }
}
