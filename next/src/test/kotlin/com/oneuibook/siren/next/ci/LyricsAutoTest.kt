package com.oneuibook.siren.next.ci

import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.playback.HeavyPages
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2.0.1 b69 item 2 L4 (b): the automatic lyrics measurement goes through every probe for 5 s of lyrics page time, twice,
 * counts no time away from the page, and always ends with nothing switched off (item 8 T1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LyricsAutoTest {
    @After fun end() { LyricsProbe.autoStop(); LyricsProbe.reset(); LyricsProbe.autoDone.value = false }

    @Test fun everyProbeTwiceThenNothing() {
        LyricsProbe.autoStart(RuntimeEnvironment.getApplication())
        val t0 = android.os.SystemClock.elapsedRealtime()
        assertEquals(LyricsHooks.PROBE_NONE, LyricsHooks.probe)
        val seen = ArrayList<Int>()
        var at = t0
        // (away from the lyrics page: nothing counted)
        repeat(40) { at += 250; LyricsProbe.step(250, onPage = false, at = at) }
        assertEquals(0, LyricsProbe.autoMs.intValue)
        while (LyricsProbe.autoMs.intValue >= 0) {
            at += 250
            LyricsProbe.step(250, onPage = true, at = at)
            if (LyricsProbe.autoMs.intValue >= 0 && seen.lastOrNull() != LyricsHooks.probe) seen.add(LyricsHooks.probe)
            if (LyricsHooks.probe == LyricsHooks.PROBE_WEB_HOLD) assertFalse(HeavyPages.mayOpen()) else assertTrue(HeavyPages.mayOpen())
        }
        assertEquals((LyricsProbe.AUTO.toList() + LyricsProbe.AUTO.toList()), seen)
        assertEquals(LyricsHooks.PROBE_NONE, LyricsHooks.probe)
        assertEquals(LyricsHooks.PROBE_NONE, LyricsProbe.state.intValue)
        assertTrue(HeavyPages.mayOpen())
        assertTrue(LyricsProbe.autoDone.value)
        assertTrue(LyricsProbe.line(), LyricsProbe.line().startsWith("lyrics auto measurement: done"))
    }

    @Test fun endsByItselfAfterTenMinutes() {
        LyricsProbe.autoStart(RuntimeEnvironment.getApplication())
        val t0 = android.os.SystemClock.elapsedRealtime()
        LyricsProbe.step(5_000, onPage = true, at = t0 + 1000)
        assertEquals(LyricsHooks.PROBE_CAPTION_FROZEN, LyricsHooks.probe)
        LyricsProbe.step(250, onPage = false, at = t0 + LyricsProbe.AUTO_MAX_MS + 1)
        assertEquals(-1, LyricsProbe.autoMs.intValue)
        assertEquals(LyricsHooks.PROBE_NONE, LyricsHooks.probe)
    }
}
