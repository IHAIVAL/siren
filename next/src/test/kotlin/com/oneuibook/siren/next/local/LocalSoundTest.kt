package com.oneuibook.siren.next.local

import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.fadeCurve
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The sound's pure parts (PORT_PLAN P2): ReplayGain tags and levels, the crossfade curve (both moved from the old
 * F1FeaturesTest as they were), the left / right balance (old BitPerfect.channelGains, BitPerfectDsp's slider).
 */
@RunWith(RobolectricTestRunner::class)
class LocalSoundTest {

    // ---------------------------------------------------------------- ReplayGain tags
    private fun latin1(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    @Test fun vorbisCommentsTrackAndAlbum() {
        val b = latin1("\u0000\u0000\u0015\u0000\u0000\u0000REPLAYGAIN_TRACK_GAIN=-6.54 dB\u0017\u0000\u0000\u0000" +
                "replaygain_track_peak=0.988251\u0010\u0000\u0000\u0000REPLAYGAIN_ALBUM_GAIN=-7.10 dB" +
                "REPLAYGAIN_ALBUM_PEAK=1.000000")
        val t = ReplayGain.parse(b)
        assertEquals(-6.54f, t.trackGain!!, 0.001f)
        assertEquals(0.988251f, t.trackPeak!!, 0.0001f)
        assertEquals(-7.10f, t.albumGain!!, 0.001f)
        assertEquals(1.0f, t.albumPeak!!, 0.0001f)
    }

    @Test fun id3TxxxLatin1() {
        // TXXX frame: header, encoding 0, description NUL, value
        val b = latin1("ID3\u0003\u0000\u0000\u0000\u0000\u0001\u0000TXXX\u0000\u0000\u0000\u001f\u0000\u0000\u0000" +
                "REPLAYGAIN_TRACK_GAIN\u0000+2.10 dB")
        assertEquals(2.10f, ReplayGain.parse(b).trackGain!!, 0.001f)
    }

    @Test fun id3TxxxUtf16() {
        val desc = "﻿REPLAYGAIN_TRACK_GAIN".toByteArray(Charsets.UTF_16LE)
        val value = "﻿-3.25 dB".toByteArray(Charsets.UTF_16LE)
        val b = latin1("TXXX\u0000\u0000\u0000P\u0000\u0000\u0001") + desc + byteArrayOf(0, 0) + value
        assertEquals(-3.25f, ReplayGain.parse(b).trackGain!!, 0.001f)
    }

    @Test fun mp4FreeformAtom() {
        val b = latin1("\u0000\u0000\u00008----\u0000\u0000\u0000\u001cmean\u0000\u0000\u0000\u0000com.apple.iTunes" +
                "\u0000\u0000\u0000\u001dname\u0000\u0000\u0000\u0000replaygain_track_gain" +
                "\u0000\u0000\u0000\u0018data\u0000\u0000\u0000\u0001\u0000\u0000\u0000\u0000-8.40 dB")
        assertEquals(-8.40f, ReplayGain.parse(b).trackGain!!, 0.001f)
    }

    @Test fun opusR128() {
        // -2048/256 = -8 dB relative to -23 LUFS = -3 dB at ReplayGain's reference
        val t = ReplayGain.parse(latin1("OpusTags\u0000\u0000R128_TRACK_GAIN=-2048\u0000"))
        assertEquals(-3f, t.trackGain!!, 0.001f)
    }

    @Test fun noTagsPlaysAsIs() {
        val t = ReplayGain.parse(latin1("fLaC\u0000\u0000\u0000\u0021TITLE=Song\u0000ARTIST=Someone"))
        assertTrue(t.isEmpty())
        assertEquals(1f, ReplayGain.factor(t, ReplayGain.MODE_TRACK), 0f)
        assertEquals(1f, ReplayGain.factor(null, ReplayGain.MODE_TRACK), 0f)
    }

    @Test fun gainToVolume() {
        val t = ReplayGain.Tags(-6.0206f, null, -12.0412f, null)
        assertEquals(0.5f, ReplayGain.factor(t, ReplayGain.MODE_TRACK), 0.001f)
        assertEquals(0.25f, ReplayGain.factor(t, ReplayGain.MODE_ALBUM), 0.001f)
        // album mode without an album gain: the track's
        assertEquals(0.5f, ReplayGain.factor(ReplayGain.Tags(-6.0206f, null, null, null), ReplayGain.MODE_ALBUM), 0.001f)
        // a gain above 0 dB raises a quiet song (the core's mixer, not MediaPlayer's 1.0 any more), as far as its peak lets it
        assertEquals(1.5849f, ReplayGain.factor(ReplayGain.Tags(4f, null, null, null), ReplayGain.MODE_TRACK), 0.001f)
        assertEquals(1.25f, ReplayGain.factor(ReplayGain.Tags(4f, 0.8f, null, null), ReplayGain.MODE_TRACK), 0.001f)
        // the peak keeps it from clipping: -1 dB gain (0.891) with a 1.25 peak plays at 0.8
        assertEquals(0.8f, ReplayGain.factor(ReplayGain.Tags(-1f, 1.25f, null, null), ReplayGain.MODE_TRACK), 0.001f)
    }

    @Test fun nonsenseValuesIgnored() {
        assertNull(ReplayGain.parse(latin1("REPLAYGAIN_TRACK_GAIN=-999 dB")).trackGain)
        assertNull(ReplayGain.parse(latin1("REPLAYGAIN_TRACK_GAIN=")).trackGain)
    }

    // ---------------------------------------------------------------- audio focus
    @Test fun crossfadeCurve() {
        assertEquals(0f, fadeCurve(FadeCurve.SMOOTH, 0f), 0f)
        assertEquals(0.5f, fadeCurve(FadeCurve.SMOOTH, 0.5f), 0.001f)
        assertEquals(1f, fadeCurve(FadeCurve.SMOOTH, 1f), 0f)
        assertEquals(1f, fadeCurve(FadeCurve.SMOOTH, 2f), 0f)
        assertTrue(fadeCurve(FadeCurve.SMOOTH, 0.25f) < 0.25f)
    }

    @Test fun crossfadeIsEqualPower() {
        // (2.5.2 B-5) the two levels' power adds up to one all the way through
        for (i in 0..20) {
            val k = i / 20f
            val inK = fadeCurve(FadeCurve.CROSS_IN, k); val out = fadeCurve(FadeCurve.CROSS_OUT, k)
            assertEquals(1f, inK * inK + out * out, 0.0001f)
        }
        assertEquals(0f, fadeCurve(FadeCurve.CROSS_IN, 0f), 0f); assertEquals(1f, fadeCurve(FadeCurve.CROSS_OUT, 0f), 0f)
        assertEquals(1f, fadeCurve(FadeCurve.CROSS_IN, 1f), 0.0001f); assertEquals(0f, fadeCurve(FadeCurve.CROSS_OUT, 1f), 0f)
        assertEquals(0.7071f, fadeCurve(FadeCurve.CROSS_IN, 0.5f), 0.001f)
        assertEquals(1f, fadeCurve(FadeCurve.CROSS_IN, 3f), 0.0001f); assertEquals(0f, fadeCurve(FadeCurve.CROSS_OUT, -1f) - 1f, 0.0001f)
    }

    @Test fun balanceLowersTheOtherSide() {
        assertArrayEquals(floatArrayOf(1f, 1f), LocalSound.channelGains(0), 0f)
        assertArrayEquals(floatArrayOf(0.8f, 1f), LocalSound.channelGains(20), 0.0001f)   // R 20 %
        assertArrayEquals(floatArrayOf(1f, 0.6f), LocalSound.channelGains(-40), 0.0001f)  // L 40 %
        assertArrayEquals(floatArrayOf(0f, 1f), LocalSound.channelGains(250), 0f)         // held to 100
        // (the slider: 20 steps, within 5 of the centre it snaps there)
        assertEquals(0, LocalSound.balanceOf(0.5f))
        assertEquals(0, LocalSound.balanceOf(0.52f))
        assertEquals(10, LocalSound.balanceOf(0.55f))
        assertEquals(-100, LocalSound.balanceOf(0f))
        assertEquals(100, LocalSound.balanceOf(1f))
    }

    @Test fun gainsAreBalanceTimesReplayGain() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val p = app.getSharedPreferences("sound_test", android.content.Context.MODE_PRIVATE)
        p.edit().clear().putInt(LocalSound.PREF_BALANCE, 50).commit()
        val uri = "content://media/external/audio/media/9"
        ReplayGain.putForTest(uri, ReplayGain.Tags(-6.0206f, null, null, null))
        val s = LocalSound(p)
        // ReplayGain off: the balance only
        assertArrayEquals(floatArrayOf(0.5f, 1f), s.gains(uri), 0.001f)
        p.edit().putBoolean(ReplayGain.PREF, true).commit()
        assertArrayEquals(floatArrayOf(0.25f, 0.5f), s.gains(uri), 0.001f)
        // a song whose tags aren't read yet plays as it is
        assertArrayEquals(floatArrayOf(0.5f, 1f), s.gains("content://media/external/audio/media/10"), 0.001f)
        ReplayGain.clearForTest()
    }

    @Test fun settingsKeysAndDefaultsAsTheOldApp() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val p = app.getSharedPreferences("sound_test2", android.content.Context.MODE_PRIVATE)
        p.edit().clear().commit()
        val s = LocalSound(p)
        assertEquals(0, s.crossfadeMs()); assertTrue(s.gapless()); assertEquals(false, s.fadePause())
        assertEquals(0, LocalSound.pauseFadeMs(p))
        p.edit().putInt("crossfade_s", 40).putBoolean("fade_pause", true).putBoolean("gapless", false).commit()
        assertEquals("held to 12 s", 12_000, s.crossfadeMs())
        assertEquals(280, LocalSound.pauseFadeMs(p))
        assertEquals(false, s.gapless())
        assertNull(ReplayGain.cached(null))
    }
}
