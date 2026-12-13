package com.oneuibook.siren.next.selftest

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager
import java.io.File

/**
 * Fable 0.0.13 b62 analysis, fix 1 ("무거워지고 가끔 튕김", a 13 s freeze nobody could trace: Next kept no record of
 * crashes or freezes): the self-test and feedback reports carry the app's last exits as the system lists them, an
 * ANR's main-thread stack, and the stacks of uncaught exceptions the app wrote down before it went.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExitsTest {
    private val trace = """
        ----- pid 1234 at 2026-12-07 11:37:40 -----
        Cmd line: com.oneuibook.siren.next

        "Signal Catcher" daemon prio=10 tid=7 Runnable
          at nothing.Here(Here.java:1)

        "main" prio=5 tid=1 Blocked
          | group="main" sCount=1
          at androidx.compose.ui.text.Paragraph.layout(Paragraph.kt:42)
          at com.oneuibook.siren.next.browse.HomeKt.ShelfRow(Home.kt:300)
          at android.os.Looper.loop(Looper.java:288)

        "RenderThread" daemon prio=7 tid=12 Native
          at nothing.Else(Else.java:1)
    """.trimIndent()

    @Test fun theSystemsExitsWithAFreezesMainStackGoInTheReport() {
        val c = RuntimeEnvironment.getApplication() as Context
        val am = shadowOf(c.getSystemService(ActivityManager::class.java))
        val now = System.currentTimeMillis()
        am.addApplicationExitInfo(ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setProcessName(c.packageName)
            .setReason(ApplicationExitInfo.REASON_ANR).setTimestamp(now - 60_000).setDescription("Input dispatching timed out")
            .setTraceInputStream(trace.byteInputStream()).build())
        am.addApplicationExitInfo(ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setProcessName(c.packageName)
            .setReason(ApplicationExitInfo.REASON_USER_REQUESTED).setTimestamp(now - 3_600_000).build())
        val ex = Exits.system(c)
        assertEquals(2, ex.size)
        val text = Exits.text(ex, emptyList())
        assertTrue(text, text.contains("ANR (not responding)") && text.contains("Input dispatching timed out"))
        assertTrue("the main thread's stack: $text", text.contains("HomeKt.ShelfRow(Home.kt:300)") && text.contains("Looper.loop"))
        assertFalse("only the main thread: $text", text.contains("RenderThread") || text.contains("Signal Catcher"))
        assertTrue(Exits.summary(ex, now), Exits.summary(ex, now).startsWith("last 24 h: 0 crash(es), 1 freeze(s)"))
    }

    @Test fun anUncaughtExceptionIsWrittenDownTheLastThreeNewestFirst() {
        val dir = File(RuntimeEnvironment.getApplication().filesDir, "selftest-exits").apply { deleteRecursively() }
        for (i in 1..4) Exits.keep(dir, 1_000L * i, "main", IllegalStateException("boom $i"))
        val kept = Exits.kept(dir)
        assertEquals(3, kept.size)
        assertTrue(kept[0], kept[0].contains("boom 4") && kept[0].contains("IllegalStateException") && kept[0].contains("ExitsTest"))
        assertTrue(kept[2].contains("boom 2"))
        val text = Exits.text(emptyList(), kept)
        assertTrue(text, text.contains("uncaught exceptions") && text.contains("boom 3"))
    }

    @Test fun addressesLoseTheirQueries() {
        assertEquals("GET https://api.spotify.com/v1/me/tracks?‹…› failed",
            Exits.noQueries("GET https://api.spotify.com/v1/me/tracks?limit=50&offset=100&token=abc failed"))
    }
}
