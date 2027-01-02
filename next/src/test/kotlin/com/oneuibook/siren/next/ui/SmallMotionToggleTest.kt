package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.AccountSizes
import com.oneuibook.siren.next.browse.AccountSwipe
import com.oneuibook.siren.next.browse.TAG_ACCOUNT_CARD
import com.oneuibook.siren.next.browse.TAG_AVATAR
import com.oneuibook.siren.next.browse.TAG_SOURCE_TOGGLE
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The account popup's source toggle on the real pages (docs/SMALL_MOTION_PLAN.md 1). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionToggleTest : SmallMotionRig() {
    private val b get() = app.browse
    private val chosen get() = b.modes.indexOf(b.mode)

    /** The popup opened with place [i] chosen. */
    private fun open(i: Int) {
        if (b.accountOpen) { back(); settle(600) }
        b.pickMode(b.modes[i]); settle(900)
        val av = placeOf(TAG_AVATAR)!!
        // (at the page's right end, 16 dp off it: on home the search button stands before it)
        press(av.r - 16f - 23f to av.cy); settle(900)
    }
    private val pad = 26f + AccountSizes.BTN_DP / 2f
    private val track get() = placeOf(TAG_SOURCE_TOGGLE)!!
    private val step get() = (track.w - 2 * pad) / (b.modes.size - 1)
    /** The middle of place [i]'s button. */
    private fun spot(i: Float): Pair<Float, Float> = (track.l + pad + i * step) to (track.t + 10f + AccountSizes.BTN_DP / 2f)

    /** The lines on the card with their left ends, in widths of the card. */
    private fun onCard(): List<Pair<String, Float>> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        val card = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ACCOUNT_CARD }
        return all(card).filter { it.layoutInfo.isPlaced }.mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.let { it to n.positionInRoot.x / card.size.width } }
    }
    /** Each line of every place's card, its place and where it stands at rest there (every source as one lists the others' too). */
    private val lines = ArrayList<Triple<String, Int, Float>>()
    private var accent = 0

    /** Where the fill is drawn, in places: the middle of what has its colour. */
    private fun fill(): Float {
        val y = spot(0f).second
        val l = look(LBox(track.l, y - AccountSizes.BTN_DP / 2f - 2f, track.r, y + AccountSizes.BTN_DP / 2f + 2f))
        var lo = Float.MAX_VALUE; var hi = -1f
        l.each { x, _, c -> if (apart(c, accent) < 12) { lo = minOf(lo, x); hi = maxOf(hi, x) } }
        return ((lo + hi) / 2f - track.l - pad) / step
    }
    /** The fill and the card stand in the same place, whatever of the card is seen; where. */
    private fun together(what: String): Float {
        val f = fill()
        val cards = onCard().map { (t, x) -> lines.filter { it.first == t }.map { (_, i, x0) -> i - (x - x0) } }
        assertTrue("$what: the fill at $f, the card at $cards", cards.isNotEmpty() && cards.all { c -> c.any { abs(it - f) < 0.02f } })
        return f
    }

    @Test fun theToggle() {
        start()
        at(0f); b.select(Tab.HOME); settle(900)
        // the place that was chosen when the popup opened takes a tap again once another was picked (found 12-23 on the
        // film: nothing happened until the popup was opened anew)
        open(1)
        press(spot(2f)); settle(700)
        assertEquals("another place", 2, chosen)
        press(spot(1f)); settle(700)
        assertEquals("and back to the first", 1, chosen)

        // a tap: the fill and the card go there as one, at once, with no way past it, and the page behind turns at the end
        for (i in b.modes.indices) { open(i); lines += onCard().map { (t, x) -> Triple(t, i, x) } }
        open(1)
        accent = look(track).at(spot(1f).first + 15f, spot(1f).second + 9f)
        assertEquals("at rest", 1f, together("rest"), 0.02f)
        press(spot(3f))
        val way = ArrayList<Float>()
        while (chosen == 1 && way.size < 60) { frame(); way += together("tap, frame ${way.size}") }
        assertEquals("the page turned", 3, chosen)
        assertTrue("on its way by the second frame: $way", way[1] > 1.05f)
        assertTrue("never back, never past: $way", way.zipWithNext().all { (p, q) -> q >= p - 0.01f } && way.last() <= 3.01f)
        assertTrue("${way.size} frames for ${AccountSwipe.GLIDE_MS} ms", way.size in 28..36)
        settle(500)
        assertEquals("stays", 3f, together("landed"), 0.02f)

        // another place while it is on its way: on from where it is, and only the last one is picked
        press(spot(0f)); frame(6)
        val mid = together("on the way")
        assertTrue("$mid is on the way", mid in 0.3f..2.7f)
        press(spot(2f))
        var last = together("turned")
        repeat(40) { frame(); val f = together("turned $it"); assertTrue("no jump: $last to $f", abs(f - last) < 0.45f); last = f; assertTrue("$chosen", chosen == 3 || chosen == 2) }
        settle(300); assertEquals(2, chosen)
        // there and back before it rests: nothing is asked for
        press(spot(0f)); frame(4); press(spot(2f))
        repeat(50) { frame(); assertEquals(2, chosen) }

        // a finger on the toggle: the fill follows it, the card too; let go slowly it goes to the nearest place
        down(spot(2f)); frame(2)
        move(-0.3f * step, 0f, 8)
        val a = together("under the finger")
        move(-1.1f * step, 0f, 24) { together("drag") }
        assertEquals("as far as the finger", a - 1.1f, together("dragged"), 0.03f)
        assertEquals("nothing is picked under it", 2, chosen)
        frame(20); up()
        repeat(40) { frame(); together("let go $it") }
        settle(300); assertEquals("the nearest", 1, chosen)
        // past the end of the track it stays on it
        down(spot(1f)); move(-2f * step, 0f, 20) { assertTrue(together("the end") > -0.02f) }; frame(12); up(); settle(700)
        assertEquals(0, chosen)
        // a flick: the next one, however short
        down(spot(0f)); move(0.35f * step, 0f, 5); up(); settle(700)
        assertEquals("flicked", 1, chosen)
        // taken away: back where it was
        down(spot(1f)); move(0.8f * step, 0f, 10); taken(); settle(700)
        assertEquals("called off", 1, chosen)

        // a swipe on the card takes the fill with it
        val c = placeOf(TAG_ACCOUNT_CARD)!!
        down(c.cx + 60f to c.cy)
        move(-150f, 0f, 24) { together("card swipe") }
        assertTrue("the fill came with the card", together("card swipe") > 1.2f)
        frame(10); up()
        repeat(40) { frame(); together("card let go $it") }
        settle(300); assertEquals("the next", 2, chosen)

        // the popup closed while the fill is on its way: the place tapped is picked all the same
        press(spot(0f)); frame(5); act.onBackPressedDispatcher.onBackPressed(); settle(900)
        assertEquals("closed on the way", 0, chosen)
    }
}
