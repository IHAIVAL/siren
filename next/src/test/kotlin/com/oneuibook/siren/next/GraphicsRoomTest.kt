package com.oneuibook.siren.next

import android.content.Context
import com.oneuibook.siren.next.GraphicsRoom.Displays
import com.oneuibook.siren.next.GraphicsRoom.Size
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicInteger

/**
 * docs/STUTTER_ROUND5_PLAN.md §11-5 F3, §11-6: the empty frame as large as the largest built-in display. Whether it helps only the
 * phone's record can say; here: once a process, only where a larger display is, and a failure is a line in the record and nothing else.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class GraphicsRoomTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val cover = Size(1080, 2520)
    private val inner = Size(1968, 2184)
    private val drawn = ArrayList<Size>()
    private fun make(d: Displays) = GraphicsRoom.make(c, { d }) { drawn += it }
    private fun says(what: String) = GraphicsRoom.line().let { assertTrue(it, what in it && it.endsWith("\n") && it.count { c -> c == '\n' } == 1) }

    @Before @After fun fresh() = GraphicsRoom.clearForTest()

    @Test fun foldedItIsDrawnAtTheLargeDisplaysSize() {
        says("largest built-in display not told"); says("size: not yet")
        GraphicsRoom.window(0, 0); GraphicsRoom.window(cover.w, cover.h)
        make(Displays(inner, cover))
        assertEquals(listOf(inner), drawn)
        says("graphics room: largest built-in display 1968 x 2184, of those on 1080 x 2520, window 1080 x 2520, largest drawn by this process 1080 x 2520; a frame of the largest display's size: drawn, in ")
    }

    @Test fun notWhereNoDisplayIsLarger() {
        // one display; a foldable that is open; one that was open before this and is shut now
        GraphicsRoom.window(cover.w, cover.h)
        make(Displays(cover, cover)); says("size: not needed")
        make(Displays(inner, inner)); says("size: not needed")
        GraphicsRoom.window(inner.w, inner.h); GraphicsRoom.window(cover.w, cover.h)
        make(Displays(inner, cover)); says("window 1080 x 2520, largest drawn by this process 1968 x 2184; "); says("size: not needed")
        make(Displays(null, cover, "no built-in display told")); says("size: not possible, no built-in display told")
        assertEquals(emptyList<Size>(), drawn)
    }

    @Test fun aFailureIsALineInTheRecord() {
        GraphicsRoom.make(c, { Displays(inner, cover) }) { throw UnsatisfiedLinkError("no such thing") }
        says("size: not possible, UnsatisfiedLinkError")
        GraphicsRoom.make(c, { throw SecurityException("no") }) { drawn += it }
        says("size: not possible, SecurityException")
        assertEquals(emptyList<Size>(), drawn)
    }

    /** With the phone's own classes, as far as they go here. */
    @Test fun theRealOnesDoNotThrow() {
        GraphicsRoom.make(c)
        println("GraphicsRoomTest looked: " + GraphicsRoom.line())
        says("of those on "); assertTrue(GraphicsRoom.line(), "of those on not told" !in GraphicsRoom.line())
        GraphicsRoom.make(c, { Displays(Size(300, 400), Size(200, 300)) })
        println("GraphicsRoomTest drew: " + GraphicsRoom.line())
        says("largest built-in display 300 x 400")
    }

    /** Before 16 QPR2 Android has no word for a display that is off: nothing is guessed. */
    @Config(sdk = [31]) @Test fun beforeAndroidTellsOfThem() {
        GraphicsRoom.make(c) { drawn += it }
        says("size: not possible, Android tells of a display that is off from 16 QPR2 on")
        assertEquals(emptyList<Size>(), drawn)
    }

    @Test fun onceAProcess() {
        val n = AtomicInteger(); val on = java.util.Collections.synchronizedSet(HashSet<Boolean>())
        val make: (Context) -> Unit = { n.incrementAndGet(); on += android.os.Looper.myLooper() == android.os.Looper.getMainLooper() }
        repeat(3) { GraphicsRoom.shown(c, make) }
        assertEquals("not with the first frame", 0, n.get())
        val until = System.nanoTime() + 20_000_000_000L
        while (n.get() == 0 && System.nanoTime() < until) Thread.sleep(50)
        GraphicsRoom.shown(c, make); Thread.sleep(2_600)
        assertEquals(1, n.get()); assertEquals("never on the screen's thread", setOf(false), on.toSet())
    }

    /** Settings > Debug: every other start goes without, and a start kept back for the comparison takes no turn. Off, every start draws. */
    @Test fun byTurnsEveryOtherStartGoesWithout() {
        val n = AtomicInteger()
        fun start(): String {
            val was = n.get(); GraphicsRoom.clearForTest()
            GraphicsRoom.shown(c) { n.incrementAndGet() }
            if (GraphicsRoom.state == "left out") return "out"
            val until = System.nanoTime() + 20_000_000_000L
            while (n.get() == was && System.nanoTime() < until) Thread.sleep(20)
            return if (n.get() == was + 1) "drawn" else "?"
        }
        assertEquals("as ever", "drawn", start())
        GraphicsRoom.setTurns(c, true)
        assertEquals("out", start())
        says("size: left out, its turn")
        GraphicsRoom.clearForTest(); assertTrue(GraphicsRoom.hold()); GraphicsRoom.shown(c) { n.incrementAndGet() }
        assertEquals("drawn", start()); assertEquals("out", start())
        GraphicsRoom.setTurns(c, false)
        assertEquals("drawn", start()); assertEquals("drawn", start())
    }

    /** From Android's own word for the built-in ones, off or on. */
    @Config(sdk = [37]) @Test fun sinceAndroidTellsOfThem() {
        GraphicsRoom.make(c) { drawn += it }
        println("GraphicsRoomTest on 17: " + GraphicsRoom.line())
        assertTrue(GraphicsRoom.line(), "Android tells" !in GraphicsRoom.line() && "of those on not told" !in GraphicsRoom.line())
        assertEquals("one display, on", emptyList<Size>(), drawn)
    }

    /** The app itself asks for it, with its first frame, and tells how large its window is. */
    @Config(sdk = [35], qualifiers = "w391dp-h960dp-400dpi") @Test fun theAppAsks() {
        val a = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            says("window 977 x 2400, largest drawn by this process 977 x 2400"); says("size: not yet")
            val v = a.get().window.decorView
            v.viewTreeObserver.dispatchOnDraw(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val until = System.nanoTime() + 20_000_000_000L
            while ("size: not yet" in GraphicsRoom.line() && System.nanoTime() < until) Thread.sleep(50)
            says("size: not possible, Android tells of a display that is off from 16 QPR2 on")
        } finally { a.destroy() }
    }
}
