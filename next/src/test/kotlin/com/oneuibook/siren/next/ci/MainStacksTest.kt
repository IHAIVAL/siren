package com.oneuibook.siren.next.ci

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.PowerManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** docs/STUTTER_ROUND4_PLAN.md V0: the record says how warm the phone was, what the main thread was at, and what came before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainStacksTest {
    private val ms = 1_000_000L
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private fun frame(vsync: Long, total: Long = 12, told: String = "?") =
        FrameStats.countMoves(vsync, longArrayOf(1 * ms, 0, 2 * ms, 0, 2 * ms, 1 * ms, 2 * ms, 0, 2 * ms, total * ms), false, total > 16) { told }

    @Before @After fun clean() { FrameStats.report(true); PhoneHeat.clearForTest(); MainStacks.lines(true) }

    private fun at(vararg calls: String) = calls.map { StackTraceElement(it.substringBeforeLast('.'), it.substringAfterLast('.'), "A.kt", 7) }.toTypedArray()

    @Test fun aStackIsToldByItsPartOfTheFrameAndOurOwnNames() {
        val queue = at("androidx.compose.ui.node.LayoutNode.detach", "com.oneuibook.siren.next.ui.QueueRowsKt.Queue", "com.oneuibook.siren.next.ui.QueueRowsKt.Queue",
            "com.oneuibook.siren.next.ui.PlayerScreenKt.PanelsPart", "androidx.compose.runtime.CompositionImpl.recompose", "android.os.Looper.loop")
        val waits = at("android.graphics.HardwareRenderer.nSyncAndDrawFrame", "android.view.ThreadedRenderer.draw", "android.os.Looper.loop")
        val idle = at("android.os.MessageQueue.nativePollOnce", "android.os.Looper.loop")
        val k = MainStacks.kinds(listOf(waits, queue, queue, idle, queue))
        assertEquals("compose: QueueRowsKt.Queue < PlayerScreenKt.PanelsPart (in LayoutNode.detach)" to 3, k[0])
        assertEquals(setOf("waits for the RenderThread", "waits for work"), k.drop(1).map { it.first.substringBefore(":") }.toSet())
        assertEquals("other: -", MainStacks.kinds(listOf(emptyArray())).single().first.substringBefore(" ("))
    }

    @Test fun aGapSaysWhereItWas() {
        val t = 1_000_000_000L
        val a = FrameStats.began("player close", t)
        FrameStats.moveStarted(a, t, null) { ns -> ns / 100f / ms }
        val s = listOf(at("com.oneuibook.siren.next.ui.QueueRowsKt.Queue"))
        MainStacks.came(t + 50 * ms, t + 90 * ms, s)
        FrameStats.ended(a, t + 100 * ms)
        MainStacks.came(t + 112 * ms, t + 172 * ms, s + s)
        FrameStats.happened("the window came", t + 500 * ms)
        MainStacks.came(t + 600 * ms, t + 640 * ms, s)
        // (the longest three of a kind)
        for (i in 1..4) MainStacks.came(t + (600 + 100 * i) * ms, t + (640 + 100 * i + i) * ms, s)
        val l = MainStacks.lines(true).lines()
        assertEquals("  40 ms in player close, at 50 to 90 % of its way, 1 stacks", l[1])
        assertEquals("    1x other: QueueRowsKt.Queue (in QueueRowsKt.Queue)", l[2])
        assertEquals("  60 ms 12 ms after player close, 2 stacks", l[3])
        assertEquals(listOf(44, 43, 42), l.filter { "after the window came" in it }.map { it.trim().substringBefore(" ").toInt() })
        assertTrue(MainStacks.lines(), MainStacks.lines().endsWith("not watched\n"))
    }

    /** A gap of 802 ms in MediaDrm's making did not say whether the app held Widevine then. */
    @Test fun aGapInWidevineSaysHowItWasHeld() {
        val drm = at("android.media.MediaDrm.<init>", "org.chromium.media.MediaDrmBridge.<init>", "android.os.Looper.loop")
        val other = at("com.oneuibook.siren.next.ui.QueueRowsKt.Queue")
        assertEquals("Widevine not held", MainStacks.widevine(drm))
        assertEquals(null, MainStacks.widevine(other))
        val t = 1_000_000_000L
        FrameStats.happened("the window came", t)
        MainStacks.came(t + 100 * ms, t + 902 * ms, listOf(drm), "Widevine held by catalog")
        MainStacks.came(t + 1000 * ms, t + 1040 * ms, listOf(other))
        val l = MainStacks.lines(true).lines().filter { "after the window came" in it }
        assertEquals(2, l.size)
        assertTrue(l[0], l[0].startsWith("  802 ms ") && l[0].endsWith(", 1 stacks, Widevine held by catalog"))
        assertTrue(l[1], l[1].endsWith(", 1 stacks"))
    }

    /** What a movement left behind ends where the next one is asked for: that one's preparation was counted in it. */
    @Test fun afterEndsAtTheNextAsk() {
        val t = 1_000_000_000L
        val a = FrameStats.began("page into its tile", t); frame(t + 8 * ms); FrameStats.ended(a, t + 10 * ms)
        frame(t + 20 * ms); frame(t + 30 * ms, total = 20)
        FrameStats.asked(t + 35 * ms)
        frame(t + 40 * ms, total = 70, told = "the next page")
        val l = FrameStats.movesLine()
        assertTrue(l, l.lines()[1].endsWith("0.5 s after: 2 frames, late 1, over 2 refreshes 0, longest ?"))
        // (long, and in no movement: told by itself, with what it came after)
        assertTrue(l, l.contains("over 50 ms in no movement:\n  the next page, 30 ms after page into its tile\n"))
    }

    @Test fun aMovementSaysWhatItHadBefore() {
        val a = FrameStats.began("player close", 1_000L)
        val was = com.oneuibook.siren.next.ui.Lives.worked
        FrameStats.moveNoted(a, "stood 812 ms, by finger, pages under it made")
        com.oneuibook.siren.next.ui.Lives.worked += 90; com.oneuibook.siren.next.browse.Composed.player += 2
        for (i in 1..10) frame(1_000L + i * 16 * ms)
        FrameStats.ended(a, 200 * ms)
        com.oneuibook.siren.next.ui.Lives.worked = was
        val l = FrameStats.movesLine()
        assertTrue(l, l.contains(" | values worked out 9 a frame, player composed 2 | line pictures "))
        assertTrue(l, l.contains("\n    before it: stood 812 ms, by finger, pages under it made\n"))
    }

    @Test fun aHotPhoneIsSaidFirst() {
        val power = shadowOf(app.getSystemService(PowerManager::class.java))
        power.setCurrentThermalStatus(PowerManager.THERMAL_STATUS_NONE)
        @Suppress("DEPRECATION") app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_TEMPERATURE, 361))
        assertEquals("phone: not watched\n", PhoneHeat.line())
        PhoneHeat.start(app)
        assertTrue(PhoneHeat.line(), PhoneHeat.line().startsWith("phone: thermal none; battery 36.1 → 36.1 °C; power saving off; app started "))
        PhoneHeat.told(PowerManager.THERMAL_STATUS_LIGHT)
        assertFalse("lightly warm is as always", FrameStats.report(false).startsWith("뜨거움"))
        PhoneHeat.told(PowerManager.THERMAL_STATUS_SEVERE); PhoneHeat.told(PowerManager.THERMAL_STATUS_SEVERE)
        val r = FrameStats.report(false)
        assertTrue(r, r.startsWith("뜨거움: 다른 기록과 견주지 말 것 (HOT, thermal severe: "))
        assertTrue(r, r.contains("phone: thermal none, light after 0 s, severe after 0 s; battery"))
        assertTrue("a refused sample says what is left", LyricsProbe.LIMITED.contains("rate_limiter.disabled true"))
    }
}
