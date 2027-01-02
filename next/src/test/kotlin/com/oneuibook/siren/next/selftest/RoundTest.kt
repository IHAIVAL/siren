package com.oneuibook.siren.next.selftest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 2.0.0 b68 item 6 (plan S2–S5, S7): the self test's own round through the player, its pictures and its way back.
 * A made-up player that is at rest at once stands in for the screen.
 */
@RunWith(RobolectricTestRunner::class)
class RoundTest {
    /**
     * The player's state, moved at once (no animation). [panes]: as on the tablet's whole window, where what closes is still
     * open to all that is asked in the same breath, until the next [rest]; a panel asked for beside it is a second pane,
     * which goes along with it.
     */
    private class FakeDrive(var split: Boolean = false, open: Boolean = false, val playing: Boolean = true, val panes: Boolean = false) : Drive {
        private var lyricsGo = false; private var sheetGoes = false
        /** Time passes: what was closing is closed. */
        fun rest() {
            if (lyricsGo) lyrics = false
            if (sheetGoes) { sheet = false; info = false }
            lyricsGo = false; sheetGoes = false
        }
        /** Taken by what is still open: nothing of it is left once that has closed. */
        private fun second(what: String): Boolean = (panes && (lyrics || sheet)).also { if (it) calls += "$what as a second pane" }
        var open = open; var expand = false; var lyrics = false; var sheet = false; var info = false
        val calls = ArrayList<String>()
        override fun state() = DriveState(f(open), f(expand), f(lyrics), f(sheet), info, split, settled = !lyricsGo && !sheetGoes,
            controls = if (lyrics && playing) 0f else 1f)
        private fun f(b: Boolean) = if (b) 1f else 0f
        override fun open(on: Boolean) { calls += "open $on"; open = on }
        override fun lyrics(on: Boolean) {
            if (panes && !on) { lyricsGo = lyrics; return }
            if (on != lyrics) calls += "lyrics $on"; lyrics = on; if (on) sheet = false
        }
        override fun queue(on: Boolean) {
            if (panes && !on) { if (sheet && !info) sheetGoes = true; return }
            if (on && second("queue")) return
            if (on) { calls += "queue"; sheet = true; info = false; lyrics = false } else if (sheet && !info) sheet = false
        }
        override fun info(on: Boolean) {
            if (panes && !on) { if (sheet && info) sheetGoes = true; return }
            if (on && second("info")) return
            if (on) { calls += "info"; sheet = true; info = true } else if (sheet && info) { sheet = false; info = false }
        }
        override fun expand(on: Boolean) { if (on != expand) calls += "expand $on"; expand = on }
        override fun reset(open: Boolean) { calls += "reset $open"; this.open = open; expand = false; lyrics = false; sheet = false; info = false }
        override fun clip(): String? = null
    }

    private class Env(var drive: Drive?, var left: Int = Round.MAX_SHOTS) : RoundEnv {
        val shots = ArrayList<String>()
        val reports = ArrayList<Triple<String, String, String>>()
        var onShot: (String) -> Unit = {}
        override fun drive() = drive
        override fun <T> main(f: () -> T): T? = f()
        override fun sleep(ms: Long) { (drive as? FakeDrive)?.rest() }
        /** Added to the layout's first line (a value the screen shows that the drive does not). */
        var tail = ""
        override fun layout(): String? = drive?.let { "window 400x800 kind PHONE open=${it.state().open}$tail" }
        override fun shotsLeft() = left
        override fun shoot(name: String, seams: Boolean): Shot? {
            if (left <= 0) return null
            left--; shots += name; onShot(name); return Shot("$name.jpg")
        }
        override fun watch(ms: Long, action: () -> Unit): List<Frame> { action(); return emptyList() }
        override fun report(section: String, name: String, status: String, summary: String, detail: String) { reports += Triple(name, status, summary) }
    }

    private fun FakeDrive.where() = listOf(open, expand, lyrics, sheet, info)

    @Test fun theRoundGoesThroughEveryPanelAndComesBack() {
        val d = FakeDrive(open = true).also { it.lyrics = true }
        val start = d.where()
        val env = Env(d)
        Round(env).full(song = true)
        assertEquals(listOf("r1_pages", "r2_cover", "r2_lyrics", "r2_lyrics_quiet", "r2_queue", "r2_song_info"), env.shots)
        assertTrue("queue and song info asked for", d.calls.containsAll(listOf("queue", "info")))
        assertEquals("back as it was", start, d.where())
        assertFalse("nothing failed: " + env.reports, env.reports.any { it.second == "FAIL" || it.second == "WARN" })
    }

    /** The tablet's self test, 2027-01-02: the queue asked for while the lyrics were only on their way out "did not come up: open". */
    @Test fun whatIsOpenHasClosedBeforeTheNextIsAskedFor() {
        val d = FakeDrive(open = true, panes = true)
        val env = Env(d)
        Round(env).full(song = true)
        for (p in listOf("cover", "lyrics", "queue", "song info")) assertEquals(p, listOf("PASS"), env.reports.filter { it.first == "round · player · $p" }.map { it.second })
        assertFalse(d.calls.toString(), d.calls.any { "second pane" in it })
    }

    @Test fun aSplitAlsoShowsTheFullWindowAndGoesBackToTheSplit() {
        val d = FakeDrive(split = true, open = true)
        val env = Env(d)
        Round(env).full(song = true)
        assertTrue(env.shots.containsAll(listOf("r3_cover", "r3_lyrics")))
        assertTrue(d.calls.contains("expand true"))
        assertEquals(listOf(true, false, false, false, false), d.where())
    }

    /** 와이드 폴드 self test 12-20: the sheet rested at 0.10 under every step and nothing failed. */
    @Test fun aPlayerRestingPartWayFailsEachStep() {
        val env = Env(FakeDrive(open = true)).also { it.tail = " expand=0.0 lyrics=0.0 sheet=0.1" }
        Round(env).full(song = true)
        val steps = env.reports.filter { r -> listOf("cover", "lyrics", "queue", "song info").any { r.first == "round · player · $it" } }
        assertEquals(4, steps.size)
        assertTrue(env.reports.toString(), steps.all { it.second == "FAIL" && it.third.contains("sheet=0.1") })
        env.reports.clear(); env.tail = " expand=0.0 lyrics=0.0 sheet=0.0"
        Round(env).full(song = true)
        assertFalse(env.reports.toString(), env.reports.any { it.second == "FAIL" })
    }

    @Test fun withNoSongNothingMoves() {
        val d = FakeDrive(open = true)
        val env = Env(d)
        Round(env).full(song = false)
        assertTrue(d.calls.isEmpty())
        assertTrue(env.shots.isEmpty())
        assertEquals("SKIP", env.reports.single().second)
        assertFalse(Round(env).short(song = false, label = "1. landscape", file = "t1", pictures = 2))
        assertTrue(d.calls.isEmpty())
    }

    @Test fun aScreenMadeAgainMidwayIsPutBackToo() {
        val first = FakeDrive(open = true).also { it.expand = true; it.split = true }
        val again = FakeDrive(split = true, open = true)
        val env = Env(first)
        // (the screen is made again while the queue is up: the new one starts as a fresh split)
        env.onShot = { if (it == "r2_queue") env.drive = again }
        Round(env).full(song = true)
        assertEquals("the new screen ends as the round found the old one", listOf(true, true, false, false, false), again.where())
    }

    @Test fun neverMoreThanTwentyFourPictures() {
        // the first round, then eight asked-for steps (a foldable: six, and the two split-screen steps)
        val d = FakeDrive(split = true, open = true)
        val env = Env(d, left = Round.MAX_SHOTS - 1)   // (the run's picture of the window as it was, taken before)
        val r = Round(env)
        r.full(song = true)
        val steps = 8
        var shortShots = 0
        for (i in 0 until steps) {
            val before = env.shots.size
            r.short(true, "${i + 1}. step", "t${i + 1}", Round.stepShots(env.left, steps - i - 1))
            shortShots += env.shots.size - before
            assertTrue("every step has its lyrics picture", env.shots.last().endsWith("_lyrics"))
        }
        assertTrue("at most 24: " + env.shots.size, env.shots.size <= Round.MAX_SHOTS)
        assertEquals("the run's own picture of the window, the round's eight, and fifteen for the steps", Round.MAX_SHOTS, 1 + env.shots.size)
        assertEquals(15, shortShots)
    }

    /** Plan S3: Android's split screen and back come last again (old app), only when the window is not in one already. */
    @Test fun splitScreenStepsComeLastWhenTheWindowIsWhole() {
        assertEquals(listOf("landscape", "portrait", "split screen", "whole screen"), SelfTest.planKeys(411, 891, foldable = false, canSplit = true))
        assertEquals(listOf("landscape", "portrait", "unfolded", "landscape", "portrait", "folded", "split screen", "whole screen"),
            SelfTest.planKeys(369, 905, foldable = true, canSplit = true))
        assertEquals(listOf("landscape", "portrait"), SelfTest.planKeys(411, 891, foldable = false, canSplit = false))
    }

    @Test fun stepPicturesShrinkToTheLyricsOnlyBeforeRunningOut() {
        assertEquals(2, Round.stepShots(left = 10, stepsAfter = 3))
        assertEquals(1, Round.stepShots(left = 3, stepsAfter = 3))
        assertEquals(1, Round.stepShots(left = 1, stepsAfter = 0))
        assertEquals(0, Round.stepShots(left = 0, stepsAfter = 0))
    }
}
