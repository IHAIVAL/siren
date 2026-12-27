package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.meter.FrameMeter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.desktop.meter.WindowThread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The app's record of itself (desktop/.../meter): what the user copies for a report has to say where the time went. */
class MeterTest {
    private var at = 1_000 * MS
    private val frames = FrameMeter { at }
    private val thread = WindowThread(frames) { at }

    /** One frame as the window draws it: [held] ms of something else on its thread, [made] ms laying out, [drawn] ms on the card. */
    private fun frame(held: Long = 0, made: Long = 4, drawn: Long = 12) {
        thread.begin()
        at += held * MS
        thread.making(); at += made * MS; thread.made()
        thread.end()
        thread.drawing(); at += drawn * MS; thread.drawn()
    }

    private fun line(name: String) = frames.lines().first { it.startsWith("  $name") }

    @Test fun `each movement has its frames counted, and the late ones by what they waited for`() {
        frames.touched("scroll")
        repeat(18) { frame() }
        frames.touched("scroll")
        frame(held = 60)
        frame(drawn = 90)
        assertEquals("  scroll: 20 in 1 goes, middle 16.5, 95 % 76.5, longest 94.0 ms, 2 over 33.3 (thread held 1, made 0, drawn 1)", line("scroll"))
        assertTrue(line("the longest"), line("the longest").startsWith("  the longest: 94.0 scroll (held 0.0, made 4.0, drawn 90.0), 76.0 scroll (held 60.0"))
    }

    @Test fun `a screen that changes 144 times a second is told by its own measure`() {
        frames.period = 1_000_000_000L / 144
        frames.touched("scroll")
        frame(made = 2, drawn = 5); frame(made = 4, drawn = 11)
        assertEquals(2 to 1, frames.of("scroll"))
        assertTrue(frames.lines().first(), "6.9 ms" in frames.lines().first())
    }

    @Test fun `how often a movement is really drawn is told for each screen, without its pauses`() {
        fun rates() = frames.lines().filter { "pictures a second" in it }
        assertTrue(rates().isEmpty())
        frames.period = 1_000_000_000L / 120
        val id = frames.began("panel")
        // (one frame at a time: what takes longer than the screen's own is all it gets)
        repeat(11) { frame(made = 4, drawn = 6) }
        frames.ended(id)
        // (at rest; what comes after is another go, and the time before it is nobody's)
        at += 3_000 * MS
        val again = frames.began("panel")
        repeat(11) { frame(made = 4, drawn = 6) }
        frames.ended(again)
        assertEquals(100.0, frames.rate("panel", 120)!!, 0.01)
        assertEquals(listOf("  pictures a second on a screen of 120 Hz: panel 100.0 (20)"), rates())
        // (the window is moved to another screen; the wave asks for a picture only now and then)
        frames.period = 1_000_000_000L / 60
        frames.page("lyrics page")
        repeat(5) { at += 25 * MS; frame(made = 3, drawn = 12) }
        assertEquals(listOf("  pictures a second on a screen of 60 Hz: lyrics page 25.0 (5, 25.0 ms between them not asked for)", "  pictures a second on a screen of 120 Hz: panel 100.0 (20)"), rates())
    }

    @Test fun `a movement ends when it is said to, and one nobody ends soon after its last step`() {
        val id = frames.began("player open")
        frame(); frame()
        frames.ended(id)
        at += 5; frame()
        assertEquals(2, frames.of("player open")!!.first)
        frames.touched("page"); frame()
        at += 1_000 * MS; frame()
        assertEquals(1, frames.of("page")!!.first)
        frames.touched("page"); frame()
        assertTrue(line("page"), "2 in 2 goes" in line("page"))
    }

    @Test fun `the lyrics on the screen are one movement for as long as they are there`() {
        frames.page("lyrics page")
        repeat(3) { frame(); frames.page("lyrics page"); at += 3_000 * MS }
        frames.page(null); at += 1; frame()
        assertTrue(line("lyrics page"), "3 in 1 goes" in line("lyrics page"))
    }

    @Test fun `frames drawn while nothing moves are told apart, with and without a song`() {
        frames.seen = true
        at += 11_000 * MS
        frame()
        frames.playing = true
        repeat(10) { at += 1_000 * MS; frame() }
        // (hidden: nobody sees a frame there, and none is missed)
        frames.seen = false
        at += 60_000 * MS
        assertEquals("  still for 10 s: 1 frames; while a song played, 10 s: 10", line("still"))
        // (what follows a hand on the mouse within a second is its own)
        frames.seen = true; frames.playing = false
        frames.input(); at += 200 * MS; frame()
        assertEquals("  still for 10 s: 1 frames; while a song played, 10 s: 10", line("still"))
    }

    @Test fun `work long before a frame does not count as what the frame waited for`() {
        frames.touched("scroll")
        thread.begin(); at += 100 * MS; thread.end()
        at += 100 * MS
        frame()
        assertEquals(1 to 0, frames.of("scroll"))
        thread.begin(); at += 100 * MS; thread.end()
        frames.touched("scroll")
        frame()
        assertEquals(2 to 1, frames.of("scroll"))
    }

    @Test fun `long work on the window's thread is counted, a dialog waited for is not`() {
        thread.begin(); at += 80 * MS; thread.end()
        thread.started = true
        // (an event that has others handled inside it, as an open file dialog does)
        thread.begin(); at += 5_000 * MS
        thread.begin(); at += 60 * MS; thread.end()
        at += 5_000 * MS; thread.end()
        val l = thread.lines()
        assertTrue("$l", "the window's thread was held over 50 ms while it started: 1 times, 80 ms, longest 80 ms" in l)
        assertTrue("$l", "the window's thread was held over 50 ms since then: 1 times, 60 ms, longest 60 ms" in l)
    }

    @Test fun `the place it was at is told by the names in our code, and what that waited for`() {
        fun e(c: String, m: String) = StackTraceElement(c, m, "Some.kt", 1)
        val stack = arrayOf(e("java.io.FileInputStream", "readBytes"), e("java.util.Properties", "load"),
            e("com.oneuibook.siren.next.desktop.PcSettings\$get\$1", "invoke\$lambda\$0"), e("com.oneuibook.siren.next.desktop.PcApp", "<init>"))
        assertEquals("PcSettings.invoke < FileInputStream.readBytes", WindowThread.place(stack))
        assertEquals("PcApp.<init>", WindowThread.place(stack.copyOfRange(3, 4)))
        assertEquals("D.d < A.a", WindowThread.place(arrayOf(e("x.A", "a"), e("x.B", "b"), e("x.C", "c"), e("x.D", "d"), e("x.E", "e"))))
        assertNull(WindowThread.place(emptyArray()))
        // (the way every event comes there says nothing)
        val queue = arrayOf(e("com.oneuibook.siren.next.desktop.meter.WindowThread", "event"), e("com.oneuibook.siren.next.desktop.Touch", "dispatchEvent"))
        assertEquals("PcApp.<init>", WindowThread.place(queue + stack[3]))
        assertEquals("A.a", WindowThread.place(arrayOf(e("x.A", "a")) + queue))
    }

    @Test fun `the steps of the start are kept as they came the first time`() {
        var now = Instant.ofEpochMilli(5_000)
        val start = StartTimes(Instant.ofEpochMilli(4_000)) { now }
        start.mark("java"); now = now.plusMillis(700); start.mark(StartTimes.WINDOW); now = now.plusMillis(700); start.mark("java")
        assertEquals("java 1000, window 1700 ms", start.line())
        assertNull(start[StartTimes.SCREEN])
        assertEquals("900", StartTimes.log(null, 900))
        assertEquals("2 3 4 5 6 7", StartTimes.log("1 2 3 4 x 5 6", 7))
    }

    @Test fun `what the record says holds nothing but its own words and numbers`() {
        frames.touched("scroll"); frame()
        assertFalse((frames.lines() + thread.lines()).any { "/" in it || "\\" in it || "http" in it })
    }

    private companion object { const val MS = 1_000_000L }
}
