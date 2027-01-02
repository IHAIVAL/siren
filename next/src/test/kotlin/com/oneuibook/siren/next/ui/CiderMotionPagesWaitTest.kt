package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.ci.Conditions
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.look.Moving
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The frame record of 2027-01-02 18:5x KST (폴드 울트라, 21 folds, unfolds and turns with the player open, 36 % of their refreshes missed): the pages
 * under the player over the whole window, which nobody sees then, were made anew for each window in the very frames the player was. They wait
 * ([PagesWait]) until the window stands still, and are right as soon as anything may show them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionPagesWaitTest : TabletRig() {
    // (a rest is told by the frames' time, not the wall's)
    @Before fun framesTime() { Moving.clearForTest(); Moving.clock = { android.os.SystemClock.uptimeMillis() } }
    @After fun wallsTime() = Moving.clearForTest()

    private val wait get() = motion.pagesWait
    private val inner = 823f to 707f
    private val turned = 707f to 823f
    private val cover = 369f to 905f

    private fun whole() { frame(); root(act.window.decorView)!!.measureAndLayoutForTest() }
    /** The window becomes [to], on the [screen], and has been drawn [frames] frames since. */
    private fun becomesAndDraws(to: Pair<Float, Float>, screen: Pair<Float, Float>? = null, frames: Int = 20) {
        becomes(to, screen); var n = 0
        while (!Conditions.window().startsWith("window ${Math.round(to.first)} x ${Math.round(to.second)} dp")) { assertTrue("no window of $to", n++ < 3); whole() }
        repeat(frames) { whole() }
    }
    private fun ultra() {
        becomes(null, inner); boot(inner.first, inner.second); device("fold_ultra", inner.first, inner.second); Ground.set(m.prefs, Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.HOME); settle(900)
    }
    /** The rig gives the screen's sides through a static local of its own, for which Compose makes everything under it once more; a device has none there. */
    private fun ofTheRig(way: Pair<Pair<Float, Float>, Pair<Float, Float>?>) = if (way.second == null) 0 else 1
    private val ways = listOf("turned" to (turned to null), "folded" to (cover to cover), "unfolded" to (inner to inner))

    @Test fun nothingIsMadeUnseenWhileTheWindowChanges() {
        ultra(); at(1f, expand = 1f); settle(1500)
        for ((what, way) in ways) {
            val made = Composed.pages
            becomesAndDraws(way.first, way.second)
            assertTrue("$what: they wait", wait.on)
            assertEquals("$what: the pages made while nobody sees them", ofTheRig(way), Composed.pages - made)
            val then = Composed.pages
            settle(1500)
            assertFalse("$what: at rest they are as they belong", wait.asked); assertEquals("$what: and drawn, where the player comes over them", !kind().split, motion.pagesKept)
            assertTrue("$what: made ${Composed.pages - then} times at rest", Composed.pages - then in 1..2)
        }
        // (one after another, never at rest between: once for all of them)
        val made = Composed.pages
        for ((_, way) in ways + ways) becomesAndDraws(way.first, way.second, 30)
        assertEquals("a row of them", (ways + ways).sumOf { ofTheRig(it.second) }, Composed.pages - made)
        settle(1500); assertFalse(wait.asked)
        done()
    }

    /** The song's lines, with the lyrics shut: laid out for the last window alone, once it stands still; opened before that, at once. */
    @Test fun theShutLyricsWaitToo() {
        ultra(); at(1f, expand = 1f); settle(2500); Thread.sleep(300); settle(300)
        val laid = LyricsHooks.laidOut
        for ((what, way) in ways) {
            val had = laid.get()
            becomesAndDraws(way.first, way.second); Thread.sleep(200); repeat(3) { whole() }
            // (the one or two of the player's own preview, which are seen)
            val seen = laid.get() - had; assertTrue("$what: $seen lines while it changes", seen <= 2)
            settle(1500); Thread.sleep(200); settle(300)
            assertEquals("$what: the song's four at rest", seen + 4, laid.get() - had)
        }
        becomesAndDraws(turned, turned, 4); val had = laid.get(); motion.toggleLyrics(); repeat(6) { whole(); Thread.sleep(50) }
        assertTrue("opened: ${laid.get() - had} lines", laid.get() - had >= 4)
        done()
    }

    /** What is seen of the pages once the player has gone is what stands there without it having been, whenever it goes. */
    @Test fun rightWheneverThePlayerLeaves() {
        ultra()
        val right = ways.associate { (what, way) -> at(0f); becomesAndDraws(way.first, way.second); at(0f); settle(1500); what to look(whole) }
        for (rests in listOf(true, false)) for ((what, way) in ways) {
            at(1f, expand = 1f); settle(1500)
            becomesAndDraws(way.first, way.second, 4)
            if (rests) settle(1500)
            val made = Composed.pages
            motion.run(motion.open, 0f)
            var n = 0; while (motion.open.value >= 1f) { whole(); assertTrue(n++ < 200) }
            assertFalse("$what: waited for before they are seen", wait.on)
            if (!rests) assertTrue("$what: made for this window before they are seen", Composed.pages > made)
            settle(1500)
            val off = right.getValue(what).off(look(whole)); assertTrue("$what, at rest $rests: $off", off < 1f)
        }
        done()
    }

    /** A finger on the player, which may pull it down next: the pages are made under it, and stay so as it is lifted again. */
    @Test fun aFingerHasThemMade() {
        ultra(); at(1f, expand = 1f); settle(1500)
        becomesAndDraws(cover, cover, 4); assertTrue(wait.on)
        val made = Composed.pages
        down(w / 2f to h * 0.3f); repeat(2) { whole() }
        assertFalse(wait.on); assertTrue("made under the finger", Composed.pages > made); assertTrue(motion.pagesKept)
        up(); settle(200); val after = Composed.pages
        settle(1500); assertFalse(wait.asked); assertTrue(motion.pagesKept); assertTrue("made again after it: ${Composed.pages - after}", Composed.pages - after <= 1)
        done()
    }
}
