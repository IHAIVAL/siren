package com.oneuibook.siren.next.ci

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import com.oneuibook.siren.next.GraphicsRoom
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.SirenApp
import java.io.File
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** docs/PROGRESS.md "그래픽 확인": one press, and what the frame record says of it, whatever becomes of the process that opens Vulkan. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GraphicsCheckTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val probe get() = File(app.cacheDir, GraphicsCheck.PROBE)
    private val hold get() = app.getSharedPreferences("graphics_check", Context.MODE_PRIVATE)

    @Before fun fresh() { WayTrial.stop(); WayTrial.reset(); GraphicsRoom.clearForTest(); GraphicsCheck.clearForTest(app.cacheDir); hold.edit().clear().commit() }
    @After fun gone() = fresh()

    /** The main thread's time goes on until [until]; file reads are on threads of their own. */
    private fun wait(what: String, until: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000L
        while (!until() && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); Thread.sleep(2) }
        assertTrue(what, until())
    }

    private val whole = listOf("started", "pid 4711", "begin our own library", "our own library: there", "the first time, graphics 0.0 MB, all 20.0 MB", "begin library", "library: 1.20 ms",
        "begin device", "device: 11.00 ms", "ended")

    @Test fun whatTheProbeWroteIsTold() {
        assertEquals("", GraphicsCheck.told(emptyList()))
        val l = GraphicsCheck.told(whole).lines()
        assertEquals(listOf("  our own library: there", "  the first time, graphics 0.0 MB, all 20.0 MB", "  library: 1.20 ms", "  device: 11.00 ms", ""), l.drop(1))
        assertTrue(l[0], l[0].startsWith("Vulkan opened by ourselves, in a process of its own"))
        // (the driver ended its process in the middle)
        val cut = whole.takeWhile { it != "device: 11.00 ms" }
        assertTrue(GraphicsCheck.told(cut + "stopped: its process was ended there, the app's went on").endsWith("  library: 1.20 ms\n  in the middle of \"device\"\n  stopped: its process was ended there, the app's went on\n"))
        // (and the app with it, or before it could say so)
        assertTrue(GraphicsCheck.told(cut).endsWith("  library: 1.20 ms\n  not at its end, in the middle of \"device\"\n"))
    }

    /** No larger display is off: no beginning anew, Vulkan alone. */
    @Test fun onAnotherPhoneOnlyVulkanIsOpened() {
        var again = 0
        GraphicsCheck.press(app, again = { again++ })
        assertEquals(GraphicsCheck.Now.VULKAN, GraphicsCheck.now)
        GraphicsCheck.press(app, again = { again++ })
        wait("its process is asked for") { shadowOf(app).boundServiceConnections.isNotEmpty() || probe.isFile && shadowOf(app).nextStartedService != null }
        wait("the file is there") { probe.isFile && probe.readText() == "started\n" }
        probe.writeText(whole.joinToString("\n", postfix = "\n"))
        wait("it is over") { GraphicsCheck.now == GraphicsCheck.Now.IDLE }
        assertTrue(GraphicsCheck.done); assertEquals(0, again)
        val r = FrameStats.report(false)
        assertTrue(r, "the graphics room was not compared: no larger built-in display is off" in r && "  device: 11.00 ms\n" in r && "stopped" !in r)
        assertTrue("before the record's own numbers", r.indexOf("device: 11.00") < r.indexOf("movements"))
        FrameStats.report(true)
        assertFalse("a new record begins without it", GraphicsCheck.done || probe.exists() || GraphicsCheck.lines().isNotEmpty())
    }

    @Test fun aProcessThatNeverAnswersIsGivenUp() {
        GraphicsCheck.press(app, again = { })
        wait("it is over") { GraphicsCheck.now == GraphicsCheck.Now.IDLE }
        assertTrue(GraphicsCheck.lines(), "stopped: " in GraphicsCheck.lines())
        assertTrue("and nobody asks for it any more", shadowOf(app).boundServiceConnections.isEmpty())
    }

    /** Begun anew for the comparison: once, and only soon after the press. */
    @Test fun theFrameIsKeptBackOnceAfterThePress() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        GraphicsCheck.came(app)
        assertEquals("not asked for", GraphicsCheck.Now.IDLE, GraphicsCheck.now)

        GraphicsCheck.clearForTest(app.cacheDir)
        hold.edit().putLong("hold", android.os.SystemClock.elapsedRealtime() - 61_000).commit()
        GraphicsCheck.came(app)
        assertEquals("too long ago", GraphicsCheck.Now.IDLE, GraphicsCheck.now)
        assertFalse(hold.contains("hold"))

        GraphicsCheck.clearForTest(app.cacheDir)
        hold.edit().putLong("hold", android.os.SystemClock.elapsedRealtime() - 2_000).commit()
        GraphicsCheck.came(app)
        assertEquals(GraphicsCheck.Now.SONG, GraphicsCheck.now)
        assertFalse("the next start is an ordinary one, whatever becomes of this", hold.contains("hold"))
        assertTrue(GraphicsRoom.line(), "kept back for the comparison" in GraphicsRoom.line())
        var made = 0
        GraphicsRoom.shown(app) { made++ }; Thread.sleep(50)
        assertEquals("nor by the app's own way", 0, made)
        // (no song comes: it says so, the frame is made as ever, and Vulkan is opened all the same)
        wait("it is over") { GraphicsCheck.now == GraphicsCheck.Now.IDLE }
        assertTrue(GraphicsCheck.lines(), "not compared: no song with lyrics came within 180 s\n" in GraphicsCheck.lines() && "Vulkan opened" in GraphicsCheck.lines())
        assertFalse(GraphicsRoom.line(), "kept back" in GraphicsRoom.line())
    }

    @Test fun theHalvesAreAlikeButForTheFrame() {
        var made = 0
        val p = GraphicsCheck.plan { made++ }
        assertEquals(1 + 6 + 6, p.conditions.size)
        assertEquals("names of their own", p.conditions.size, p.conditions.map { it.name }.toSet().size)
        val (a, b) = p.conditions.drop(1).chunked(6)
        assertEquals(a.map { listOf(it.restMs, it.without, it.trial, it.lyrics) }, b.map { listOf(it.restMs, it.without, it.trial, it.lyrics) })
        assertEquals("before the second half, once", listOf(7), p.conditions.indices.filter { p.conditions[it].first != null })
        runBlocking { p.conditions[7].first!!() }
        assertEquals(1, made)
    }

    @Test fun betterOnlyByMoreThanTheRoundsDiffer() {
        val names = GraphicsCheck.plan { }.conditions.drop(1).map { it.name }
        fun said(vararg missed: Float) = GraphicsCheck.verdict(true) { n -> names.indexOf(n).let { if (missed[it] < 0) null else missed[it] to 4f } }.lines()
        // (as it is, heavy, as it is, …: three rounds kept back, three drawn)
        val l = said(6f, 52f, 20f, 50f, 9f, 55f, 5f, 5f, 8f, 6f, 7f, 4f)
        assertEquals("  as it is, kept back → drawn: missed 6.0 / 20.0 / 9.0 → 5.0 / 8.0 / 7.0 (no more than its own spread) %; render 4.0 / 4.0 / 4.0 → 4.0 / 4.0 / 4.0 (no more than its own spread) ms", l[0])
        assertTrue(l[1], l[1].startsWith("  heavy, kept back → drawn: missed 52.0 / 50.0 / 55.0 → 5.0 / 6.0 / 4.0 (better) %"))
        assertTrue(said(1f, 1f, 1f, 1f, 1f, 1f, 9f, 1f, 9f, 1f, 9f, 1f)[0].contains("(worse)"))
        assertTrue(said(1f, -1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f)[1].endsWith("no verdict, a round without frames"))
        GraphicsRoom.clearForTest()
        assertEquals("  no verdict: the frame was not drawn (not yet)\n", GraphicsCheck.verdict(false) { 1f to 1f })
    }

    /** src/testapp's own: both in the process where nothing of the app runs, neither open to others. */
    @Test fun theyAreInAProcessOfTheirOwn() {
        val pm = app.packageManager
        val s = pm.getServiceInfo(ComponentName(app, GpuProbeService::class.java), 0); val a = pm.getActivityInfo(ComponentName(app, AgainActivity::class.java), 0)
        for (i in listOf(s, a)) { assertTrue(i.name, i.processName.endsWith(GraphicsCheck.PROCESS)); assertFalse(i.name, i.exported) }
    }

    @Test fun theProbeRunsOnceAndSaysWhatFailed() {
        val s = Robolectric.buildService(GpuProbeService::class.java).create().get()
        probe.writeText("started\n")
        s.onBind(null)
        // (this computer has no library of the phone's)
        wait("it is at its end") { probe.readLines().last() == "ended" }
        assertTrue(probe.readText(), "begin our own library\nfailed: UnsatisfiedLinkError\nended\n" in probe.readText())
        val said = probe.readText()
        s.onBind(null); Thread.sleep(100)
        assertEquals("started again by the system: nothing more", said, probe.readText())
    }

    @Test fun theAppIsOpenedAgain() {
        val a = Robolectric.buildActivity(AgainActivity::class.java, android.content.Intent().putExtra("pid", 4711)).create()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        val next = shadowOf(a.get()).nextStartedActivity
        assertNotNull(next); assertEquals(MainActivity::class.java.name, next.component!!.className)
        assertTrue(a.get().isFinishing)
    }

    @Test fun whatDrawsIsTold() {
        val maps = sequenceOf("7f00-7f01 r-xp 00000000 fe:01 12 /vendor/lib64/hw/vulkan.adreno.so", "7f01-7f02 r--p 00000000 fe:01 12 /vendor/lib64/hw/vulkan.adreno.so", "7f02-7f03 rw-p 0 00:00 0",
            "7f03-7f04 r-xp 0 fe:01 13 /vendor/lib64/egl/libGLESv2_adreno.so", "7f04-7f05 r-xp 0 fe:02 9 /data/user/0/x/files/vulkan song.so", "7f05-7f06 r-xp 0 fe:01 14 /system/lib64/libvulkan.so", "7f05-7f06 r-xp 0 fe:01 14 /system/lib64/libc.so")
        assertEquals("debug.hwui.renderer empty, ro.hwui.use_vulkan true, ro.hardware.vulkan adreno, ro.hardware.egl not readable; drivers here: libGLESv2_adreno.so, libvulkan.so, vulkan.adreno.so",
            DrawnBy.read({ mapOf("debug.hwui.renderer" to "", "ro.hwui.use_vulkan" to "true", "ro.hardware.vulkan" to "adreno")[it] }) { maps })
        assertTrue(DrawnBy.read({ null }) { null }.endsWith("drivers here: not readable"))
        assertTrue(DrawnBy.read({ "" }) { throw SecurityException() }.endsWith("drivers here: not readable"))
        // (and the real ones do not throw on a system that has neither)
        DrawnBy.read()
        assertTrue(FrameStats.report(false).contains("\ndrawn by (hints): "))
    }

    @Test fun theGpusTimesAreTold() {
        val s = FrameStats.Spread()
        assertEquals("not told", s.toString())
        s.add(0L); s.add(-1L)
        assertEquals("what Android did not tell is not a frame of 0 ms", 0, s.n)
        repeat(98) { s.add(3_100_000L) }; s.add(6_000_000L); s.add(140_000_000L)
        assertEquals("p50 3.3, p90 3.3, p99 6.3, longest 140.0", s.toString())
    }

    /** On the emulator the last frames' times came after the comparison was written down: the record had it once or twice, by chance. */
    @Test
    fun theComparisonStandsInTheRecordOnce() {
        val kept = "the graphics room, before and after in one process: 13 of 13 conditions\n  room drawn, heavy 3: missed 4.0 %\n"
        assertTrue("its last numbers came later", GraphicsCheck.twice(kept, kept.replace("4.0", "4.2")))
        assertFalse("the app was begun anew", GraphicsCheck.twice(kept, ""))
        assertFalse("another diagnosis came after", GraphicsCheck.twice(kept, "the lyrics way: 36 of 36 conditions\n"))
        assertFalse("none was made", GraphicsCheck.twice("", ""))
    }
}
