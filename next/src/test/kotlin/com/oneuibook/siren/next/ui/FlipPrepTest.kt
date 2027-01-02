package com.oneuibook.siren.next.ui

import android.os.Looper
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 4, user 12-21 "전환시 아래 깜빡이는거 뭐지?"): the first long-press turn's first frame
 * jumped, the 30–50 ms that frame took to build the slab counted as turn time. The turn now stands just past flat
 * ([FlipFrame.PREP]) for the frame that builds the slab, and its clock starts after it: a late first slab frame moves
 * nothing.
 */
@RunWith(RobolectricTestRunner::class)
class FlipPrepTest {
    private var frameT = 0L
    private var moves: CoverMoves? = null
    private var lateDone = false
    /** How much of the player's ⋮ there was before each frame's step. */
    private val menu = ArrayList<Float>()
    /** Frames 16 ms apart, but the first frame drawn with the slab up (turning) comes 50 ms late, as the device's did. */
    private val clock = object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            val slab = moves?.flip?.value?.let { FlipFrame.turning(it) } == true
            val ms = if (slab && !lateDone) { lateDone = true; 50L } else 16L
            kotlinx.coroutines.delay(ms); frameT += ms * 1_000_000L
            return onFrame(frameT).also { moves?.let { menu += it.moreK() } }
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + clock)

    @After fun end() { scope.cancel() }

    private fun frame() {
        val l = shadowOf(Looper.getMainLooper())
        l.idleFor(Duration.ofMillis(16)); l.idle()
    }

    @Test fun theLateSlabFrameMovesNothing() {
        val m = CoverMoves(scope)
        moves = m
        m.toggleFlip()
        val seen = ArrayList<Float>()
        repeat(60) { frame(); seen += m.flip.value; if (lateDone && seen.size > 3 && m.flip.value >= 1f) return@repeat }
        assertTrue("the slab frame came late", lateDone)
        // (the frames after the late one start from the prepared place: no turn time was counted for it)
        val firstTurning = seen.indexOfFirst { FlipFrame.turning(it) }
        assertEquals(FlipFrame.PREP, seen[firstTurning], 1e-6f)
        val firstMoved = seen.indexOfFirst { it > FlipFrame.PREP + 1e-6f }
        assertTrue("prepared for at least the slab frame: $seen", firstMoved > firstTurning)
        // (the turn's first moved frame is a frame's share from the prepared place, not the late frame's 50 ms on top)
        assertTrue("first step: $seen", seen[firstMoved] - FlipFrame.PREP < 0.05f)
        assertEquals(1f, m.flip.value, 1e-6f)
    }

    @Test fun turningBackNeedsNoPreparing() {
        val m = CoverMoves(scope)
        moves = m
        m.toggleFlip()
        repeat(60) { frame() }
        assertEquals(1f, m.flip.value, 1e-6f)
        m.toggleFlip()
        frame(); frame()
        assertTrue(m.flip.value < 1f)
    }

    /** The player's ⋮ goes as the album side's songs come and comes as they go; it stays where the side has no menu. */
    @Test fun theMenuFadesWithTheSongs() {
        val m = CoverMoves(scope)
        moves = m
        fun all(): List<Float> { repeat(60) { frame() }; return menu.toList() + m.moreK() }
        fun way(): List<Float> { menu.clear(); m.toggleFlip(); return all() }
        // (as quick as the songs themselves, which are there within a few frames: seen on its way, not switched)
        fun fades(l: List<Float>) = l.filter { it > 0.02f && it < 0.98f }.distinct().size >= 2
        assertEquals(1f, m.moreK(), 0f)
        val out = way()
        assertTrue("$out", out.zipWithNext().all { (a, b) -> b <= a } && fades(out) && out.last() == 0f)
        val back = way()
        assertTrue("$back", back.zipWithNext().all { (a, b) -> b >= a } && fades(back) && back.last() == 1f)
        // (the album turned out unreadable while its side is up: it fades in)
        way()
        scope.launch { m.albumMenu(false) }
        menu.clear()
        val late = all()
        assertTrue("$late", late.zipWithNext().all { (a, b) -> b >= a } && fades(late) && late.last() == 1f)
    }
}
