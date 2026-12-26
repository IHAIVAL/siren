package com.oneuibook.siren.next.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import kotlin.coroutines.CoroutineContext

/** docs/STUTTER_ROUND4_PLAN.md V1-b: the player's values worked out once a step, before anyone who reads them is asked. */
class LivesTest {
    /** The screen's thread's own queue, gone through by hand. */
    private val queue = LinkedBlockingQueue<Runnable>()
    private val lives = Lives(CoroutineScope(object : CoroutineDispatcher() { override fun dispatch(context: CoroutineContext, block: Runnable) { queue += block } })).also { it.onRemembered() }
    private var way by mutableFloatStateOf(0f)
    private var other by mutableStateOf("a")

    private fun <T> value(what: () -> T) = Live(lives, what).also { it.onRemembered() }
    private fun worked(run: () -> Unit): Long {
        // (a state's first write is told of only once the state itself was: a frame has always gone by in the app)
        Snapshot.notifyObjectsInitialized()
        val from = Lives.worked; run(); Snapshot.sendApplyNotifications(); return Lives.worked - from
    }

    @After fun over() = lives.onForgotten()

    @Test fun aStepIsInAllOfThemAsItIsTold() {
        val twice = value { way * 2f }
        val more = value { twice.value + 1f }
        val far by value { way > 0.5f }
        assertEquals(1f, more.value); assertFalse(far)
        assertEquals("each once", 3L, worked { way = 0.25f })
        assertEquals(0.5f, twice.value); assertEquals(1.5f, more.value); assertFalse(far)
        worked { way = 1f }
        assertEquals(3f, more.value); assertTrue(far)
    }

    /** What reads one of them is asked again only as that one comes out another. */
    @Test fun aReaderIsToldOnlyOfAnotherValue() {
        val far by value { way > 0.5f }
        var drawn = 0; val seen = ArrayList<Boolean>()
        val layer = SnapshotStateObserver { it() }.also { it.start() }
        fun draw() { layer.observeReads(Unit, { drawn++; draw() }) { seen += far } }
        draw()
        for (k in 1..5) worked { way = k / 10f }
        assertEquals(0, drawn)
        for (k in 6..10) worked { way = k / 10f }
        assertEquals("once, and with what it is now", 1 to listOf(false, true), drawn to seen)
        layer.stop()
    }

    @Test fun whatTheyDoNotReadIsNothingToThem() {
        val twice = value { way * 2f }
        val length = value { other.length }
        value { way + 1f } // (nobody reads it: it is never worked out)
        twice.value; length.value
        assertEquals(1L, worked { way = 0.3f })
        assertEquals(1L, worked { other = "b" })
        // (the same after all: who reads that one is not worked out)
        val from = value { length.value * 10 }; from.value
        assertEquals(1L, worked { other = "c" })
        assertEquals(2L, worked { other = "cc" })
        assertEquals(20, from.value)
    }

    /** One made anew after those that read it, as another song or another window does. */
    @Test fun whateverTheOrderTheyCameIn() {
        lateinit var late: Live<Float>
        val first = Live(lives) { late.value + 1f }
        late = Live(lives) { way * 2f }
        first.onRemembered(); late.onRemembered()
        assertEquals(1f, first.value)
        worked { way = 1f }
        assertEquals(3f, first.value)
    }

    @Test fun oneThatIsGoneIsLeftAlone() {
        val twice = value { way * 2f }; twice.value
        twice.onForgotten()
        assertEquals(0L, worked { way = 0.5f })
    }

    /** A change told on another thread reaches them on their own. */
    @Test fun toldOnAnotherThread() {
        val length = value { other.length }; length.value
        Snapshot.notifyObjectsInitialized()
        Thread { Snapshot.withMutableSnapshot { other = "long" } }.apply { start(); join() }
        while (true) (queue.poll() ?: break).run()
        assertEquals(4, length.value)
    }

    /**
     * A snapshotFlow reads where nothing may be written. One made since the last step was worked out once more for whoever read
     * it first there, because what it reads had come out another in that step, and told of it: the write threw, and with it went
     * the frames of the whole screen (a Canvas song, 3.20.0 b209).
     */
    @Test fun aFirstReadWhereNothingMayBeWritten() {
        val far = value { way > 0.5f }; far.value
        worked { way = 1f }
        val made = value { listOf(Any().takeIf { far.value }) }
        val kept = made.value
        val first = value { made.value.size }
        val only = Snapshot.takeSnapshot()
        try { only.enter { assertEquals(1, first.value) } } finally { only.dispose() }
        assertTrue("it is what it was", kept === made.value)
        worked { way = 0f }
        assertEquals("and goes on with the steps", listOf<Any?>(null), made.value)
    }
}
