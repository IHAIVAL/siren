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
        m.toggleLyrics()
        assertNull("the same way in again closes its own pane", m.second)
        m.toggleLyrics()
        m.dropSecond()
        assertNull("the split has no second pane", m.second)
        assertEquals(0f, m.pane2.value, 0f)
        assertEquals("the first stays", Panel.INFO, m.first())
    }

    /**
     * User 12-23 "가사 펼치고재생중들어가면 삼분할이 아니라대체됨. 그후 가사 누르면 삼분할됨": the lyrics' ☰ opens the queue
     * beside them, whichever opened first there are two panes, and either's button closes its own pane again. (Was old
     * setPanel(2): the queue took the lyrics' place, and ☰ did nothing while the lyrics were the second pane.)
     */
    @Test fun theLyricsAndTheQueueOpenBesideEachOtherInEitherOrder() {
        val a = motion(panes = true)
        a.toggleLyrics(); a.lyricsQueue()
        assertEquals("lyrics, then the queue: the lyrics stay", Panel.LYRICS, a.first())
        assertEquals("the queue beside them", Panel.QUEUE, a.second)
        assertEquals("a third each", 1f, a.pane2.value, 0f)
        a.lyricsQueue()
        assertNull("☰ again: the queue gone", a.second)
        assertEquals("the lyrics stay", Panel.LYRICS, a.first())

        val b = motion(panes = true)
        b.toggleSheet(); b.toggleLyrics()
        assertEquals("the queue, then the lyrics: the queue stays", Panel.QUEUE, b.first())
        assertEquals("the lyrics beside it", Panel.LYRICS, b.second)
        assertEquals(1f, b.pane2.value, 0f)
        b.lyricsQueue()
        assertNull("☰ there: the queue gone", b.second)
        assertEquals("the lyrics in its place", Panel.LYRICS, b.first())
        assertEquals(0f, b.sheet.value, 0f)
    }

    /** ⋮'s "이어서 재생", the widget and the strip's stand-in button ask for the queue to be up: beside what is open, never shut. */
    @Test fun theQueueAskedForStaysUp() {
        val m = motion(panes = true)
        m.toggleLyrics()
        repeat(2) {
            m.openQueue()
            assertEquals(Panel.LYRICS, m.first())
            assertEquals(Panel.QUEUE, m.second)
        }
        m.toggleLyrics()
        assertEquals("the queue first now", Panel.QUEUE, m.first())
        m.openQueue()
        assertEquals(Panel.QUEUE, m.first())
        assertNull(m.second)
        m.toggleLyrics()
        m.openQueue()
        assertEquals("the lyrics second, the queue up already: nothing changes", Panel.LYRICS, m.second)
        assertEquals(Panel.QUEUE, m.first())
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
        m.toggleLyrics()
        m.lyricsQueue()
        assertNull("the lyrics' ☰ too", m.second)
        assertEquals(Panel.QUEUE, m.first())
        assertEquals("the lyrics closed under it", 0f, m.lyrics.value, 0f)
    }
}
