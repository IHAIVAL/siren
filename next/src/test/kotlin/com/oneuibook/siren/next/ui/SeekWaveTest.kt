package com.oneuibook.siren.next.ui

import android.content.Context
import org.robolectric.RuntimeEnvironment
import com.oneuibook.siren.next.settings.Looks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Now-playing bar §2 (user 12-20 "재생바 물결효과도 끌수 있게"): a switch takes the seek bar's wave away; on by default. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SeekWaveTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("seek_wave_test", Context.MODE_PRIVATE)

    @After fun back() { Looks.set(prefs, Looks.WAVE, true) }

    @Test fun theWaveIsOnByDefaultAndTheSwitchIsKept() {
        prefs.edit().clear().commit()
        Looks.load(prefs)
        assertTrue("on at first, as before", Looks.wave)
        Looks.set(prefs, Looks.WAVE, false)
        assertFalse(Looks.wave)
        Looks.set(prefs, Looks.WAVE, true)
        Looks.set(prefs, Looks.WAVE, false)
        Looks.load(prefs)
        assertFalse("read back at the next start", Looks.wave)
    }

    @Test fun offTheBarIsFlatWhilePlaying() {
        assertEquals("on, playing: the form's own wave", 1f, SeekWave.k(1f, 1f, scrubbing = false, on = true), 0f)
        assertEquals("on, half eased out on pause", 0.5f, SeekWave.k(1f, 0.5f, scrubbing = false, on = true), 0f)
        assertEquals("the raised block stays flat", 0f, SeekWave.k(0f, 1f, scrubbing = false, on = true), 0f)
        assertEquals("scrubbing: flat", 0f, SeekWave.k(1f, 1f, scrubbing = true, on = true), 0f)
        assertEquals("off: flat while playing", 0f, SeekWave.k(1f, 1f, scrubbing = false, on = false), 0f)
    }
}
