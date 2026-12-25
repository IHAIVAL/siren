package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.widget.WidgetOpen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a widget's tap opens in the whole app (user 12-13: its cover the player, its lyrics the lyrics page, its list
 * 이어서 재생), with the player shut before it and with the app only just started. Code audit 12-25, section 1 E: the shell
 * stopped its own work as it took the request, so all but the player's opening was lost.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w891dp-h891dp-xhdpi")
class WidgetTapShellTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    // (a screen left by the test before would take this one's request: there is one for the whole app)
    @Before fun fresh() { Frames.fresh(); Frames.alone(); WidgetOpen.taken() }
    @After fun forget() = WidgetOpen.taken()

    private val lyricsUp get() = motion.lyrics.value > 0.99f && motion.sheet.value < 0.01f
    private val queueUp get() = motion.sheet.value > 0.99f && !motion.info
    private fun state() = "player ${motion.open.value}, lyrics ${motion.lyrics.value}, sheet ${motion.sheet.value}, info ${motion.info}, asked ${WidgetOpen.asked.value}"

    /** The app on a phone, its player shut, a song in it. */
    private fun shut() {
        boot(411f, 891f)
        assertEquals("the player is shut at first", 0f, motion.open.value, 0f)
    }

    /** The app as a tap has just started it: the last song is not back yet. Returns what brings it. */
    private fun started(): () -> Unit {
        shut()
        val last = app.store.value
        app.store.update { it.copy(track = null, upNext = emptyList()) }
        settle(500)
        return { app.store.update { it.copy(track = last.track, upNext = last.upNext) } }
    }

    @Test fun theLyricsOpenOverAShutPlayer() {
        shut()
        WidgetOpen.ask(WidgetOpen.Target.LYRICS)
        settle(1500)
        assertEquals("the player opened (${state()})", 1f, motion.open.value, 0f)
        assertTrue("and its lyrics page (${state()})", lyricsUp)
        assertNull("the request is used up", WidgetOpen.asked.value)
        // (the same again leaves them open: the button in the player would shut them)
        WidgetOpen.ask(WidgetOpen.Target.LYRICS)
        settle(1500)
        assertTrue("tapped again, still open (${state()})", lyricsUp)
    }

    @Test fun theQueueOpensOverAShutPlayer() {
        shut()
        WidgetOpen.ask(WidgetOpen.Target.QUEUE)
        settle(1500)
        assertEquals("the player opened (${state()})", 1f, motion.open.value, 0f)
        assertTrue("and its queue (${state()})", queueUp)
        assertNull("the request is used up", WidgetOpen.asked.value)
    }

    @Test fun thePlayerOpensOnceTheLastSongIsBack() {
        val songBack = started()
        WidgetOpen.ask(WidgetOpen.Target.PLAYER)
        settle(300)
        assertEquals("nothing to open yet (${state()})", 0f, motion.open.value, 0f)
        songBack()
        settle(1500)
        assertEquals("the player opened (${state()})", 1f, motion.open.value, 0f)
        assertFalse("and nothing in it (${state()})", lyricsUp || queueUp)
    }

    @Test fun theLastOfTwoTapsIsWhatOpens() {
        val songBack = started()
        WidgetOpen.ask(WidgetOpen.Target.QUEUE)
        settle(300)
        WidgetOpen.ask(WidgetOpen.Target.LYRICS)
        settle(300)
        songBack()
        settle(1500)
        assertTrue("the lyrics, asked for last (${state()})", lyricsUp)
    }

    @Test fun aSongThatComesMuchLaterOpensNothing() {
        val songBack = started()
        WidgetOpen.ask(WidgetOpen.Target.PLAYER)
        // (the wait ends once both the test's clock and the wall's are past it: the thread that keeps it reads the one and
        // sleeps by the other)
        settle(WidgetOpen.WAIT_MS + 500)
        Thread.sleep(WidgetOpen.WAIT_MS)
        settle(300)
        songBack()
        settle(1500)
        assertEquals("the pages stay (${state()})", 0f, motion.open.value, 0f)
    }
}
