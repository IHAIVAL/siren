package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.RectF
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.runBlocking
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
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** 3.15.0 (number 1 of the ideas of 12-23): work nobody waits for stands back while something moves, and none waits for ever. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MovingTest {
    private val ms = AtomicLong(1_000_000)
    @Before fun clock() { Moving.clearForTest(); Moving.clock = { ms.get() } }
    @After fun clean() = Moving.clearForTest()

    /** Runs [work] on a thread of its own, which has asked (or is through) as this returns; true once it is through. */
    private fun off(work: () -> Unit): () -> Boolean {
        val t = Thread(work).apply { isDaemon = true; start() }
        repeat(100) { if (t.isAlive && t.state != Thread.State.TIMED_WAITING) Thread.sleep(5) }
        return { t.join(200); !t.isAlive }
    }

    /** [there] comes true within two seconds (work put off is looked at on a thread of its own, now and then). */
    private fun soon(there: () -> Boolean) { repeat(200) { if (there()) return; Thread.sleep(10) }; assertTrue(there()) }

    @Test fun workAheadGoesOnAfterARest() {
        val put = java.util.concurrent.atomic.AtomicInteger()
        Moving.atRest { put.incrementAndGet() }
        assertEquals("nothing moves: at once", 1, put.get())
        Moving.begin()
        Moving.atRest { put.incrementAndGet() }
        val thread = off { Moving.awaitRest() }
        ms.addAndGet(400); assertFalse(thread())
        Moving.end()
        // (another movement before the rest is over: it waits on)
        ms.addAndGet(300); Moving.step(); ms.addAndGet(300)
        assertFalse(thread()); assertEquals(1, put.get())
        ms.addAndGet(400)
        assertTrue(thread()); soon { put.get() == 2 }
        // (both of these; in the whole suite a worker another test left running may have waited in the meantime too)
        val line = Moving.line()
        val times = Regex(": (\\d+) times, 1400 ms at most").find(line)?.groupValues?.get(1)?.toInt()
        assertTrue(line, times != null && times >= 2)
    }

    /** A list scrolled on and on, or a movement that never ends, holds nothing for ever. */
    @Test fun nothingWaitsForEver() {
        Moving.begin()
        val put = java.util.concurrent.atomic.AtomicBoolean()
        Moving.atRest { put.set(true) }
        val asked = off { Moving.awaitStill() }; val ahead = off { runBlocking { Moving.rest() } }
        ms.addAndGet(Moving.STILL_MOST_MS)
        assertTrue(asked()); assertFalse(ahead()); assertFalse(put.get())
        ms.addAndGet(Moving.REST_MOST_MS - Moving.STILL_MOST_MS)
        assertTrue(ahead()); soon { put.get() }
    }

    /** A frame record can be taken without it. */
    @Test fun itCanBeLeftOut() {
        Moving.begin(covers = true)
        Without.set(Without.REST, true)
        try {
            var done = false
            Moving.atRest { done = true }
            assertTrue(done)
            assertTrue(off { Moving.awaitRest(); Moving.awaitStill(); Moving.awaitCovered() }())
        } finally { Without.set(Without.REST, false) }
        assertFalse(off { Moving.awaitRest() }())
    }

    /** What somebody waits for goes on as the movement ends; a scrolled list does not hold it, nor the pages' pictures. */
    @Test fun whatIsWaitedForGoesOnAtOnce() {
        Moving.scroll()
        assertTrue(off { Moving.awaitStill() }()); assertTrue(off { Moving.awaitCovered() }())
        assertFalse(off { Moving.awaitRest() }())
        Moving.begin()
        val asked = off { Moving.awaitStill() }
        assertTrue("the player goes: its pages are seen", off { Moving.awaitCovered() }())
        assertFalse(asked())
        Moving.end(); assertTrue(asked())
        Moving.begin(covers = true)
        val picture = off { Moving.awaitCovered() }
        assertFalse(picture())
        Moving.end(covers = true); assertTrue(picture())
        // (the main thread never waits)
        Moving.begin(covers = true); Moving.awaitStill(); Moving.awaitRest(); Moving.awaitCovered()
    }

    private fun track(n: Int) = Track(TrackId("spotify:song$n"), "곡 $n", "가수", "앨범", 200_000L, "https://i.scdn.co/image/$n")
    private fun picture(): ByteArray = ByteArrayOutputStream().also { o ->
        Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(200, 80, 40)) }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()

    /** The next songs' covers and mirrors wait; the song shown has its own at once, also one that waited and is now shown. */
    @Test fun onlyTheSongsAheadWait() {
        val dir = java.nio.file.Files.createTempDirectory("moving").toFile()
        val one = Executors.newSingleThreadExecutor()
        val store = TrackArtStore(dir, one, one, fetch = { picture() })
        fun whole(n: Int): Boolean { repeat(40) { if (store.ready.value[TrackId("spotify:song$n")]?.whole == true) return true; Thread.sleep(50) }; return false }
        Moving.begin()
        store.follow(PlayerState(track = track(1), upNext = listOf(track(2), track(3))))
        assertTrue("the song shown", whole(1))
        assertEquals("the next ones wait", setOf(TrackId("spotify:song1")), store.ready.value.keys)
        store.follow(PlayerState(track = track(2), upNext = listOf(track(3))))
        assertTrue("shown now: it does not wait on", whole(2))
        assertFalse(TrackId("spotify:song3") in store.ready.value)
        store.want(track(3))
        assertTrue("swiped in", whole(3))
        one.shutdown()
    }

    /**
     * A sheet for a song further ahead, begun at a rest, stands back as soon as something moves, while it is made and while it
     * is packed onto the disk, and is finished after it (docs/PLAYER_STUTTER_PLAN.md 10.4: it went on into the player's way).
     */
    @Test fun aSheetMadeAheadStandsBackInItsMiddle() {
        for (packing in listOf(false, true)) {
            var made = false
            val build = { c: Bitmap, cell: Int ->
                if (!packing) Moving.begin()
                MirrorCanvas.build(c, cell).also { if (packing) Moving.begin(); made = true }
            }
            val store = TrackArtStore(java.nio.file.Files.createTempDirectory("moving").toFile(), Executors.newSingleThreadExecutor(), build = build, fetch = { picture() })
            var thread: Thread? = null
            store.farIo = object : java.util.concurrent.AbstractExecutorService() {
                override fun execute(command: Runnable) { thread = Thread(command).apply { isDaemon = true; start() } }
                override fun shutdown() {}
                override fun shutdownNow() = mutableListOf<Runnable>()
                override fun isShutdown() = false
                override fun isTerminated() = false
                override fun awaitTermination(timeout: Long, unit: java.util.concurrent.TimeUnit) = true
            }
            store.farGapMs = 0
            val t = track(9)
            store.followFar(listOf(t))
            // (through, or standing: whichever comes; the sheet is a second's work here)
            var stands = 0
            repeat(3_000) { if (stands < 20 && thread!!.isAlive) { stands = if (thread!!.state == Thread.State.TIMED_WAITING) stands + 1 else 0; Thread.sleep(5) } }
            assertTrue("it stands, packing $packing", thread!!.isAlive)
            assertEquals("the sheet itself", packing, made)
            assertFalse(store.hasSheet(t.artUrl!!))
            Moving.end(); ms.addAndGet(Moving.REST_MS)
            thread!!.join(20_000)
            assertTrue("finished after the rest, packing $packing", store.hasSheet(t.artUrl!!))
        }
    }

    /** The next song's blurred ground waits; the shown one's is made. */
    @Test fun theNextSongsGroundWaits() {
        Poured.clear(); Stage.pouredMade.set(0)
        fun cover(c: Int) = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
        val a = cover(-0x10000); val b = cover(-0xff0100)
        val pane = RectF(0f, 0f, 100f, 200f); val at = RectF(0f, 0f, 100f, 100f)
        Moving.begin()
        Poured.ahead(a, pane, at); Poured.ahead(b, pane, at, next = true)
        fun made(n: Int): Boolean { repeat(20) { if (Stage.pouredMade.get() == n) return true; Thread.sleep(20) }; return false }
        assertTrue(made(1)); assertFalse(made(2))
        Moving.end(); ms.addAndGet(Moving.REST_MS)
        assertTrue(made(2))
    }
}
