package com.oneuibook.siren.next.ui

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.0.0 b68 item 6, plan S1: the self test's control set ends where the player's own buttons and gestures end, and
 * asks for nothing that is already so.
 */
class PlayerDriveTest {
    /** Every frame a second on: a run is over as soon as it is asked for. */
    private class Clock : MonotonicFrameClock {
        private var t = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { t += 1_000_000_000L; return onFrame(t) }
    }

    private fun motion(onePane: Boolean = false) = PlayerMotion(CoroutineScope(Dispatchers.Unconfined + Clock())).also { it.onePane = onePane }

    private fun values(m: PlayerMotion) = listOf(m.open.value, m.expand.value, m.lyrics.value, m.sheet.value, if (m.info) 1f else 0f)

    @Test fun eachWayInEndsWhereTheButtonsEnd() {
        for (onePane in listOf(false, true)) {
            val byHand = motion(onePane); val byTest = motion(onePane)
            val d = PlayerDrive(byTest)
            // the music bar's tap
            byHand.run(byHand.open, 1f); d.open(true)
            assertEquals("open ($onePane)", values(byHand), values(byTest))
            // the lyrics' button
            byHand.toggleLyrics(); d.lyrics(true)
            assertEquals("lyrics ($onePane)", values(byHand), values(byTest))
            byHand.toggleLyrics(); d.lyrics(false)
            assertEquals("lyrics shut ($onePane)", values(byHand), values(byTest))
            // the strip's queue, then the swipe up to the song info, then down
            byHand.toggleSheet(); d.queue(true)
            assertEquals("queue ($onePane)", values(byHand), values(byTest))
            byHand.openInfo(); d.info(true)
            assertEquals("info ($onePane)", values(byHand), values(byTest))
            byHand.run(byHand.sheet, 0f); d.info(false)
            assertEquals("info shut ($onePane)", values(byHand), values(byTest))
            // the handle, both ways
            byHand.run(byHand.expand, 1f); d.expand(true)
            assertEquals("full ($onePane)", values(byHand), values(byTest))
            byHand.run(byHand.expand, 0f); d.expand(false)
            assertEquals("split ($onePane)", values(byHand), values(byTest))
        }
    }

    @Test fun askingForWhatIsAlreadySoChangesNothing() {
        val m = motion(); val d = PlayerDrive(m)
        d.open(true); d.lyrics(true)
        d.lyrics(true)
        assertEquals("a second ask does not shut the lyrics", 1f, m.lyrics.value, 0f)
        d.lyrics(false); d.queue(true); d.queue(true)
        assertEquals("a second ask does not take the queue down", 1f, m.sheet.value, 0f)
        assertFalse(m.info)
        d.queue(false); d.info(false)
        assertEquals(0f, m.sheet.value, 0f)
    }

    @Test fun resetShutsEverythingAndTheStateSaysSo() {
        val m = motion(); val d = PlayerDrive(m)
        d.open(true); d.expand(true); d.info(true)
        val s0 = d.state()
        assertTrue(s0.isOpen && s0.isFull && s0.infoOn && !s0.queueOn)
        assertTrue("at rest", s0.settled)
        d.reset(true)
        val s = d.state()
        assertTrue(s.isOpen)
        assertFalse(s.isFull || s.lyricsOn || s.queueOn || s.infoOn)
        d.reset(false)
        assertFalse(d.state().isOpen)
    }
}
