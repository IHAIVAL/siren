package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.playback.MediaClips
import java.awt.EventQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whether anybody sees the window is asked while a song's own video plays, and the screen is kept on only while one is watched. */
class ClipRestTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val rest = ClipRest(scope, everyMs = 40)
    @Volatile private var there = true
    private val asked = AtomicInteger()
    private val awake = AtomicInteger()

    init { rest.seen = { asked.incrementAndGet(); there }; rest.awake = { awake.incrementAndGet() } }

    @After fun after() { EventQueue.invokeAndWait { MediaClips.film = false; rest.close() }; scope.cancel() }

    private fun during(n: AtomicInteger): Int { Thread.sleep(120); val was = n.get(); Thread.sleep(300); return n.get() - was }

    @Test fun theScreenStaysOnOnlyWhileAVideoIsWatched() {
        assertEquals(0, during(asked))
        EventQueue.invokeAndWait { MediaClips.film = true }
        assertTrue(during(awake) > 2)
        assertFalse(MediaClips.rest)
        there = false
        assertEquals(0, during(awake))
        assertTrue(MediaClips.rest)
        there = true
        assertTrue(during(awake) > 2)
        assertFalse(MediaClips.rest)
        EventQueue.invokeAndWait { MediaClips.film = false }
        assertEquals(0, during(awake))
        assertEquals(0, during(asked))
    }
}
