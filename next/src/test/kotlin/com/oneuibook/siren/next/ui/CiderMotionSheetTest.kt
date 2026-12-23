package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The queue's sheet goes up in two steps (user 12-23 "이단 확장", docs/CIDER_MOTION_PLAN.md 8-4), by a finger, frame by frame: by its
 * head and by its list, one step a gesture, over the player's block, which stays where it is.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionSheetTest : SmallMotionRig() {
    private fun strip() = lay().strip
    private fun head() = strip().cx to strip().t + 14f
    /** Where the [i]-th row's title is drawn, dp from the window's top; null: not made. */
    private fun row(i: Int): SemanticsNode? = nodes().lastOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "다음 $i" } == true }
    private fun rowY(i: Int) = row(i)!!.positionInRoot.y / dd
    private fun states() = "sheet=${motion.sheet.value} tall=${motion.tall.value}"
    private fun rests(sheet: Float, tall: Float, what: String) {
        settle(700)
        assertEquals("$what: ${states()}", sheet, motion.sheet.value, 0f); assertEquals("$what: ${states()}", tall, motion.tall.value, 0f)
    }
    /** Every frame after the finger is up until it rests: the head's top. */
    private fun after(): List<Float> { val out = ArrayList<Float>(); repeat(60) { frame(); out += strip().t }; return out }
    private fun oneWay(what: String, y: List<Float>, up: Boolean) =
        assertTrue("$what goes one way: $y", y.zipWithNext().all { (a, b) -> if (up) b <= a + 0.05f else b >= a - 0.05f })
    /** How often the stage was drawn while [f] ran. */
    private fun stageDraws(f: () -> Unit): Int { FrameStats.report(true); f(); return Regex("(?m)^ {2}stage: [\\d.]+, (\\d+),").find(FrameStats.report(true))?.groupValues?.get(1)?.toInt() ?: 0 }

    @Test fun theSheetGoesUpInTwoSteps() {
        start()
        app.store.update { it.copy(upNext = (0 until 30).map { i -> Track(TrackId("spotify:n$i"), "다음 $i", "가수 $i", durationMs = 180_000L) }, playback = it.playback.copy(playing = false)) }
        at(1f); settle(1500)
        val top = spec().insets.top

        // one swipe up on the strip: the first step, and no further however far the finger goes
        down(strip().cx to strip().cy); move(0f, -880f, 40); up()
        rests(1f, 0f, "one long swipe")
        val one = lay()
        val block = placeOf(TAG_PREVIEW)!!
        val first = rowY(0)
        val before = look(LBox(0f, 0f, 391f, one.strip.t - 1f))

        // a second one, slow: the head goes with the finger, 1:1, over the block, which stays where it is
        down(head())
        val from = head().second
        move(0f, -16f, 8)
        val slop = from - finger.second - (one.strip.t - strip().t)
        assertTrue("it starts at the touch slop: $slop", slop in 0f..20f)
        val height = nodes().first { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.size
        move(0f, -120f, 30) {
            frame(); val go = one.strip.t - strip().t
            assertEquals("the head under the finger", from - finger.second - slop, go, 2f)
            assertEquals("the list with it", go, first - rowY(0), 1.5f)
            assertEquals("the lyric line stays", block.t, placeOf(TAG_PREVIEW)!!.t, 0.1f)
            assertEquals("the list is as large as it was", height, nodes().first { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.size)
        }
        val part = look(before.box)
        val face = part.at(195f, strip().t + 4f)
        val over = strip().t - lay().faceOver
        for (y in listOf(top + 4f, over - 40f)) for (x in listOf(20f, 200f, 370f))
            assertTrue("the picture over the sheet has not moved ($x, $y)", SmallMotionRig.apart(before.at(x, y), part.at(x, y)) <= 6)
        assertTrue("the sheet is over the block under its edge", SmallMotionRig.apart(face, part.at(60f, over + 20f)) <= 3 && SmallMotionRig.apart(face, before.at(60f, over + 20f)) > 6)
        // flicked: up under the status bar, no way past
        move(0f, -40f, 4); up()
        val rise = after()
        oneWay("the head", rise, up = true)
        rests(1f, 1f, "the second swipe")
        assertEquals("under the status bar", top + PlateauRows.SHEET_TALL_TOP, strip().t, 0.5f)
        // the whole pane is the sheet, and nothing under it is drawn
        val tall = look(LBox(0f, 0f, 391f, 960f))
        for (x in listOf(2f, 100f, 389f)) for (y in listOf(1f, 12f, top + 2f)) assertTrue("the sheet to the very top ($x, $y)", SmallMotionRig.apart(tall.at(x, y), tall.at(8f, strip().t + 6f)) <= 3)
        assertEquals("the stage rests", 0, stageDraws { frame(5); look(LBox(0f, 0f, 391f, 960f)) })
        assertTrue("the block takes no touch", placeOf(TAG_PREVIEW) == null)

        // the list: up, it scrolls; down in one go, it comes to its top and then the sheet comes down, one step only
        val y0 = rowY(3)
        down(200f to 700f); move(0f, -260f, 26); frame(12); up(); rests(1f, 1f, "the list scrolled")
        assertTrue("scrolled: ${y0 - rowY(3)}", y0 - rowY(3) in 230f..262f)
        down(200f to 250f)
        val heads = ArrayList<Float>(); move(0f, 640f, 64) { heads += strip().t }
        assertTrue("the list first: $heads", heads[15] == heads[0] && heads.last() > one.strip.t - 0.5f)
        oneWay("the head", heads, up = false)
        up(); rests(1f, 0f, "pulled down by the list")
        assertEquals("the list at its top", first, rowY(0), 0.6f)

        // and up by the list: the sheet first, then the rows
        down(200f to 800f); val rows = ArrayList<Float>(); val tops = ArrayList<Float>()
        move(0f, -500f, 50) { frame(); rows += rowY(4) - strip().t; tops += strip().t }
        val there = tops.indexOfFirst { it <= top + PlateauRows.SHEET_TALL_TOP + 0.5f }
        assertTrue("up before the finger stops: $tops", there in 5..45)
        assertTrue("the rows ride on the sheet: $rows", rows.take(there).all { abs(it - rows[0]) < 1f })
        assertTrue("then they are scrolled: $rows", rows.last() < rows[0] - 60f)
        frame(12); up(); rests(1f, 1f, "pulled up by the list")

        // the end of the list: whole at either rest
        repeat(4) { down(200f to 900f); move(0f, -800f, 10); up(); settle(900) }
        assertTrue("the last row at the second rest", rowY(29) + 30f < 960f)
        assertTrue("no room left under it: ${rowY(29)}", rowY(29) > 860f)
        // Back: one step, then shut
        act.onBackPressedDispatcher.onBackPressed(); oneWay("Back", after(), up = false); rests(1f, 0f, "Back")
        repeat(3) { val s = motion.tall.value; if (s == 0f) { down(200f to 940f); move(0f, -30f, 10); frame(12); up(); settle(500) } }
        rests(1f, 0f, "a short pull goes back")
        act.onBackPressedDispatcher.onBackPressed(); rests(0f, 0f, "Back again")
        assertEquals("the player as it was", 0f, lay().headUp, 0f)

        // the strip's own taps: up, and from the second rest one step a tap
        press(strip().cx to strip().t + 5f); rests(1f, 0f, "a tap")
        down(head()); move(0f, -150f, 8); up(); rests(1f, 1f, "a flick")
        press(head().first to strip().t + 5f); rests(1f, 0f, "a tap at the second rest")
        // pulled down from the first rest by the list: shut
        down(200f to 500f); move(0f, 260f, 16); up(); rests(0f, 0f, "pulled shut by the list")

        // the song info is the same sheet
        down(lay().plateau.cx to lay().plateau.t + 20f); move(0f, -160f, 10); up(); rests(1f, 0f, "the song info")
        assertTrue(motion.info)
        down(200f to 700f); move(0f, -160f, 10); up(); rests(1f, 1f, "the song info, higher")
        // let down all the way at once, as when a page opens from it: one way
        motion.run(motion.sheet, 0f); oneWay("all the way", after(), up = false); rests(0f, 0f, "let down")
        // taken by the system on its way: to the nearer rest
        press(strip().cx to strip().t + 5f); settle(700)
        down(head()); move(0f, -60f, 10); taken(); rests(1f, 0f, "taken")
    }
}
