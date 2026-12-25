package com.oneuibook.siren.next.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.BroadcastFrameClock
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.asCoroutineDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Audit 12-25 PLAYER1-2: a pull on the cover while the song asked for by the one before it is still on its way (Spotify's
 * answer takes a moment). The finger's own way counts then, from the cover that stands there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoverMovesTest {
    private val main = shadowOf(Looper.getMainLooper())
    private val clock = BroadcastFrameClock()
    private var now = 0L
    private val moves = CoverMoves(CoroutineScope(Handler(Looper.getMainLooper()).asCoroutineDispatcher() + clock))
    private val asked = ArrayList<Int>()
    private val w = 400f
    private val songs = listOf("a", "b", "c").map { Track(TrackId("spotify:$it"), it, "") }
    /** The song the player shows. */
    private var at = 1
    private val shown get() = songs[at].id

    private fun pass(ms: Int) = repeat(ms / 16) {
        now += 16
        main.idleFor(Duration.ofMillis(16))
        clock.sendFrame(now * 1_000_000)
        main.idle()
    }

    private fun pull(by: Float) { moves.drag(by, w, { true }, { d -> songs.getOrNull(at + d) }); main.idle() }
    private fun letGo(v: Float = 0f) { moves.release(v, w, { true }, { asked += it }, shown); main.idle() }
    private fun swipe(by: Float, v: Float = 0f) {
        moves.grab(); main.idle()
        pull(by / 2); pull(by)
        letGo(v)
    }
    private fun comes(i: Int) { at = i; moves.shown(shown); main.idle() }

    /** What the last step left for the main thread is done: the next test's page would wait for it for good ([Frames.fresh]). */
    @After fun rest() { shadowOf(Looper.getMainLooper()).idle(); Frames.fresh() }

    @Test fun aPullBackWhileTheNextSongIsWaitedForBringsTheSongBefore() {
        swipe(-240f)
        pass(400)
        assertEquals(listOf(1), asked)
        assertEquals("the next song's cover stands in the middle", -w, moves.swipe.value, 0.5f)
        swipe(150f)
        assertEquals("back, not on", listOf(1, -1), asked)
        pass(400)
        assertEquals("the song it came from is in its place", 0f, moves.swipe.value, 0.5f)
        assertFalse(moves.busy)
        // (and the same the other way round)
        asked.clear()
        swipe(240f); pass(400)
        assertEquals(w, moves.swipe.value, 0.5f)
        swipe(-150f); pass(400)
        assertEquals(listOf(-1, 1), asked)
        assertFalse(moves.busy)
    }

    @Test fun aSmallPullWhileTheNextSongIsWaitedForAsksNothing() {
        swipe(-240f); pass(400)
        for (by in listOf(5f, -5f, 100f, -100f)) {
            swipe(by); pass(600)
            assertEquals("$by", listOf(1), asked)
            assertEquals("$by: it waits on", -w, moves.swipe.value, 0.5f)
        }
        comes(2); pass(100)
        assertEquals(0f, moves.swipe.value, 0.5f)
        assertFalse(moves.busy)
        // (a tap's worth of pull as the slide is still under way)
        asked.clear(); at = 1
        swipe(-240f); pass(48)
        swipe(3f); pass(600)
        assertEquals(listOf(1), asked)
        assertEquals(-w, moves.swipe.value, 0.5f)
    }

    @Test fun aSecondPullOnGoesOneSongFurther() {
        swipe(-240f); pass(400)
        swipe(-240f); pass(400)
        assertEquals(listOf(1, 1), asked)
        // (a quick one is as good as a long one, that way only)
        swipe(-30f, v = -1200f); pass(400)
        assertEquals(listOf(1, 1, 1), asked)
        swipe(-30f, v = 1200f); pass(600)
        assertEquals(listOf(1, 1, 1), asked)
        swipe(30f, v = 1200f); pass(400)
        assertEquals(listOf(1, 1, 1, -1), asked)
    }

    /** The song comes while the finger pulls: its own cover is the stage's from then on, where the finger has it. */
    @Test fun theSongComingUnderTheFingerStaysUnderIt() {
        swipe(-240f); pass(400)
        moves.grab(); main.idle()
        pull(60f)
        assertEquals(-w + 60f, moves.swipe.value, 0.5f)
        comes(2)
        assertEquals("no jump", 60f, moves.swipe.value, 0.5f)
        assertEquals("the song it came from beside it", -1 to songs[1], moves.dir to moves.incoming)
        pull(150f)
        assertEquals(150f, moves.swipe.value, 0.5f)
        letGo(); pass(400)
        assertEquals(listOf(1, -1), asked)
        comes(1); pass(100)
        assertFalse(moves.busy)
    }

    /** Nothing comes: the hold is over after its time, also when it was touched meanwhile. */
    @Test fun theWaitEndsByItself() {
        swipe(-240f); pass(400)
        swipe(5f); pass(600)
        assertTrue(moves.busy)
        pass(3200)
        assertFalse(moves.busy)
        assertEquals(0f, moves.swipe.value, 0.5f)
        // the plain rules are as they were
        asked.clear()
        swipe(-100f); pass(600)
        assertEquals(emptyList<Int>(), asked)
        assertFalse(moves.busy)
        swipe(150f); comes(0); pass(400)
        assertEquals(listOf(-1), asked)
        assertFalse(moves.busy)
    }
}
