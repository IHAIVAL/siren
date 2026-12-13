package com.oneuibook.siren.next.ui

import androidx.compose.runtime.MonotonicFrameClock
import com.oneuibook.siren.next.state.Panel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tablet's two panes (old NowPlaying.pickPane, tabletFullWindowOpensTwoPanesSideBySide; user 12-03 16:35 KST):
 * another pane's way in opens it as the second, the same one again closes its own pane (the second moving into the
 * first's place), a third kind replaces the second, Back closes the second first, leaving the full window keeps the
 * first only. Ally QA 12-06: Next had one pane at a time on the tablet's full window.
 */
class PaneRulesTest {
    /** Every frame a second on: a run is over as soon as it is asked for. */
    private class Clock : MonotonicFrameClock {
        private var t = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { t += 1_000_000_000L; return onFrame(t) }
    }

    private fun motion(panes: Boolean) = PlayerMotion(CoroutineScope(Dispatchers.Unconfined + Clock()), open = true).also { it.panes = panes; it.onePane = true }

    private fun PlayerMotion.first(): Panel? = when {
        sheet.value > 0.5f -> if (info) Panel.INFO else Panel.QUEUE
        lyrics.value > 0.5f -> Panel.LYRICS
        else -> null
    }

    @Test fun secondPaneOpensSwapsMovesOverAndCloses() {
        val m = motion(panes = true)
        m.toggleLyrics()
        assertEquals("lyrics first", Panel.LYRICS, m.first())
        assertNull("no second pane", m.second)
        assertEquals(0f, m.pane2.value, 0f)

        m.toggleSheet()
        assertEquals("lyrics stay first", Panel.LYRICS, m.first())
        assertEquals("the queue second", Panel.QUEUE, m.second)
        assertEquals("a third each", 1f, m.pane2.value, 0f)

        m.openInfo()
        assertEquals("the song info replaces the second", Panel.INFO, m.second)
        assertEquals("lyrics still first", Panel.LYRICS, m.first())
        assertEquals(1f, m.pane2.value, 0f)
        m.openInfo()
        assertEquals("asked for again while it is up: nothing changes", Panel.INFO, m.second)

        m.toggleLyrics()
        assertEquals("the first closed: the song info moved into its place", Panel.INFO, m.first())
        assertNull("one pane again", m.second)
        assertEquals("cover 4 again", 0f, m.pane2.value, 0f)
        assertEquals("lyrics gone", 0f, m.lyrics.value, 0f)

        m.toggleSheet()
        assertEquals("the queue second beside the song info", Panel.QUEUE, m.second)
        assertEquals(Panel.INFO, m.first())
        assertTrue("back closes the second", m.back(split = true))
        assertNull("back: the second gone", m.second)
        assertEquals("back: the first stays", Panel.INFO, m.first())
        assertEquals(0f, m.pane2.value, 0f)

        m.toggleLyrics()
        assertEquals("lyrics second", Panel.LYRICS, m.second)
        m.openQueue()
        assertEquals("the lyrics' ☰ does nothing while they are the second pane", Panel.LYRICS, m.second)
        m.toggleLyrics()
        assertNull("the same way in again closes its own pane", m.second)
        m.toggleLyrics()
        m.dropSecond()
        assertNull("the split has no second pane", m.second)
        assertEquals(0f, m.pane2.value, 0f)
        assertEquals("the first stays", Panel.INFO, m.first())
    }

    @Test fun theQueueAskedForAsTheFirstMovesOver() {
        val m = motion(panes = true)
        m.toggleLyrics()
        m.toggleSheet()
        assertEquals(Panel.QUEUE, m.second)
        // (old lyrics ☰: setPanel(2), the queue takes the lyrics' place; it was the second, so that one goes at once)
        m.openQueue()
        assertNull(m.second)
        assertEquals(Panel.QUEUE, m.first())
        assertEquals("the lyrics closed under it", 0f, m.lyrics.value, 0f)
    }

    @Test fun elsewhereOnePaneAtATime() {
        val m = motion(panes = false)
        m.toggleLyrics()
        m.toggleSheet()
        assertNull("no second pane off the tablet's full window", m.second)
        assertEquals("the queue takes the lyrics' place", Panel.QUEUE, m.first())
        assertEquals(0f, m.pane2.value, 0f)
        assertTrue(m.back(split = true))
        assertFalse("closed to the player", m.sheet.value > 0f || m.lyrics.value > 0f)
    }
}
