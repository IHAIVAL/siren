package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.UnderPlayer
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Layout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The music bar pulled up (user 12-23 "하단바 올리기", docs/CIDER_MOTION_PLAN.md 8-3), by a finger, frame by frame: the player's top
 * edge goes with it, the pages behind get a little smaller about their middle and the tabs go down out of the window; shut
 * again, everything is as it was.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionBarTest : SmallMotionRig() {
    private val window = LBox(0f, 0f, 391f, 960f)
    /** A heading of the page behind, where it is drawn (dp). */
    private fun heading(): LBox = nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith("오늘의 추천") } == true }
        .boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) }
    private fun open() = motion.open.value
    /**
     * What stands at [rest] in [before] is drawn [s] times as large now, about the window's middle: the picture of it fits
     * better there than 0.8 dp to any side, at either end of it, and better than one of its size at rest.
     */
    private fun drawnAboutTheMiddle(before: Look, rest: LBox, s: Float) {
        val now = look(window)
        fun off(from: Float, to: Float, s: Float, dx: Float = 0f, dy: Float = 0f): Float {
            var sum = 0L; var n = 0
            // (from the middle of one pixel to the middle of the next)
            val step = 1f / dd
            var y = rest.t + step / 2f
            while (y < rest.b) {
                var x = from + step / 2f
                while (x < to) {
                    sum += apart(before.at(x, y), now.at(195.5f + (x - 195.5f) * s + dx, 480f + (y - 480f) * s + dy)); n++
                    x += step
                }
                y += step
            }
            return sum / (3f * n)
        }
        // (the row is as wide as the page, the writing is not)
        val ground = before.at(rest.r - 1f, rest.cy)
        val end = generateSequence(rest.r - 1f) { it - 1f }.first { x -> generateSequence(rest.t) { it + 1f }.takeWhile { it < rest.b }.any { apart(before.at(x, it), ground) > 200 } } + 2f
        assertTrue("the writing ends at $end", end > rest.l + 60f)
        for ((from, to) in listOf(rest.l to rest.l + 40f, end - 40f to end)) {
            val fits = off(from, to, s)
            for ((dx, dy) in listOf(-0.8f to 0f, 0.8f to 0f, 0f to -0.8f, 0f to 0.8f)) {
                val aside = off(from, to, s, dx, dy)
                assertTrue("at $s, $from to $to: $fits there, $aside at $dx, $dy", fits < aside)
            }
            if (s < 0.98f) assertTrue("at $s, $from to $to: $fits, at rest ${off(from, to, 1f)}", fits < 0.5f * off(from, to, 1f))
        }
    }
    private fun shut(what: String) { settle(900); assertEquals(what, 0f, open(), 0f) }

    @Test fun thePlayerComesUpWithTheFinger() {
        start(); settle(1500)
        // (the clip, the wave, the clock and home's slowly breathing glow stand still for the pictures)
        app.browse.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(1500)
        val before = look(window)
        val bar = Dock.drawn!!.mini!!
        val pill = Dock.drawn!!.pill
        val on = bar.cx to bar.cy
        val rest = heading()

        // pulled up slowly, back a little, and up again: the edge is where the finger has it, the page as small as that says
        down(on); move(0f, -7f, 7)
        assertEquals("not before it is meant", 0f, open(), 0f)
        move(0f, -5f, 5)
        var last = 0f; var steps = 0; var looked = 0f
        fun follow(up: Boolean): () -> Unit = {
            frame()
            assertEquals("the edge under the finger", bar.t - (on.second - finger.second), lay().pane.t, 2f)
            assertTrue("open ${open()}", open() in 0f..1f && if (up) open() >= last else open() <= last)
            last = open()
            // (drawn smaller, not moved: whatever is on the page has the same place all the way, docs/PLAYER_STUTTER_PLAN.md T3)
            assertEquals("the heading's place", rest, heading())
            // (as long as the player is not over it)
            if (steps++ % 5 == 0 && lay().pane.t > rest.b + 4f) { drawnAboutTheMiddle(before, rest, 1f - 0.08f * open()); looked = open() }
        }
        move(0f, -140f, 35, follow(true)); move(0f, 60f, 15, follow(false)); move(0f, -330f, 60, follow(true))
        assertTrue("over half of the way: ${open()}", open() > 0.5f)
        assertTrue("the page was looked at up to $looked", looked > 0.3f)
        val part = look(window)
        assertEquals("black behind the pages' corner", 0, SmallMotionRig.apart(part.at(1f, 1f), 0xFF000000.toInt()))
        assertEquals("and above them", 0, SmallMotionRig.apart(part.at(195f, 4f), 0xFF000000.toInt()))

        // let go slowly far up: open, and never past it
        frame(12); up()
        repeat(80) { frame(); assertTrue("open ${open()} after $last", open() in last..1f); last = open() }
        assertEquals(1f, open(), 0f)
        // shut by Back: the page grows back, and is what it was to the pixel
        act.onBackPressedDispatcher.onBackPressed()
        repeat(80) { frame(); assertTrue("shut ${open()} after $last", open() in 0f..last); last = open() }
        shut("shut by Back")
        settle(600)
        assertEquals("the page where it was", rest, heading())
        assertEquals("the window as before", 0f, look(window).off(before), 0.02f)

        // the tabs: down, and out of the window before the player's foot is there
        down(on); move(0f, -60f, 12); frame()
        val low = look(window)
        val y = pill.t + 4f
        assertTrue("the tabs on their way down", SmallMotionRig.apart(low.at(pill.cx, y), before.at(pill.cx, y)) > 6)
        assertEquals("the way they have gone", UnderPlayer.sink(open()), open() / 0.35f, 1e-4f)
        // let go before 100dp: shut again, whatever share of the way that is
        move(0f, -34f, 40); up(); shut("94dp are not enough")
        down(on); move(0f, -106f, 100); up(); settle(900); assertEquals("106dp are", 1f, open(), 0f)
        act.onBackPressedDispatcher.onBackPressed(); shut("shut")
        // a flick up opens it, one down again shuts it
        down(on); move(0f, -60f, 6); up(); settle(900); assertEquals("a flick", 1f, open(), 0f)
        act.onBackPressedDispatcher.onBackPressed(); shut("shut")
        down(on); move(0f, -260f, 30); move(0f, 60f, 6); up(); shut("flung down")
        // taken by the system on its way: to the nearer rest by the same rule
        down(on); move(0f, -60f, 12); taken(); shut("taken")
        assertEquals("the window as before", 0f, look(window).off(before), 0.02f)

        // a tap: the same way by itself, one way only
        press(on); last = 0f
        repeat(80) { frame(); assertTrue("open ${open()} after $last", open() in last..1f); last = open() }
        assertEquals(1f, open(), 0f)
        assertTrue("the pane covers the bar before it is taken away", Layout.opaqueAt(lay().kind, Dock.spot(spec())) in 0.02f..Layout.GROW_OPAQUE)
    }

    @Test fun whatIsBehindThePagesIsSaidToTheStatusBar() {
        assertTrue(!UnderPlayer.blackAtBar(0f, 960f, 24f) && !UnderPlayer.blackAtBar(0.2f, 960f, 24f) && UnderPlayer.blackAtBar(0.5f, 960f, 24f) && !UnderPlayer.blackAtBar(1f, 960f, 0f))
        assertEquals(false, StatusInk.playerSays(fullTop = false, clipUnderBar = false, lyrics = false, light = true, gap = true))
        assertEquals(null, StatusInk.playerSays(fullTop = false, clipUnderBar = false, lyrics = false, light = true))
        assertEquals(true, StatusInk.playerSays(fullTop = true, clipUnderBar = false, lyrics = false, light = true, gap = true))
        assertTrue(abs(UnderPlayer.scale(1f) - 0.92f) < 1e-6f && UnderPlayer.scale(0f) == 1f && UnderPlayer.corner(0f) == 0f)
    }
}
