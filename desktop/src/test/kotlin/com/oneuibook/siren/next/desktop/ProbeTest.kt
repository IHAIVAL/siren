package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.WavFile
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.core.ffi.writeTestWav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class ProbeTest {
    @Before fun libraries() = Libraries.find()

    @Test fun `the phone's core answers here and hands over its sound`() {
        assertTrue(Regex("""\d+\.\d+\.\d+""").matches(coreVersion()))
        val f = File.createTempFile("siren", ".wav")
        try {
            writeTestWav(f.path)
            WavFile.open(f.path).use { w ->
                assertEquals(44_100u, w.info().sampleRate)
                assertTrue(w.read(4_410uL, 882u).any { it != 0.toByte() })
            }
        } finally { f.delete() }
    }

    @Test fun `only a Client ID goes into the page's script`() {
        assertTrue(SpotifyCheck.isClientId("0123456789abcdef0123456789ABCDEF"))
        assertFalse(SpotifyCheck.isClientId("0123456789abcdef0123456789abcde"))
        assertFalse(SpotifyCheck.isClientId("0123456789abcdef0123456789abcd')"))
    }

    @Test fun `the player's words become the steps the window shows`() {
        val s = SpotifyCheck("")
        s.heard(listOf("signed-in"))
        assertEquals(SpotifyCheck.Step.CONNECTING, s.step)
        s.heard(listOf("ready"))
        assertEquals(SpotifyCheck.Step.READY, s.step)
        // (before the song asked for is heard, what the player reports is an older one)
        s.heard(listOf("state", "paused", "0", "a", "b"))
        assertEquals(SpotifyCheck.Step.READY, s.step)
        s.heard(listOf("started", "840"))
        s.heard(listOf("state", "playing", "1200", "Song", "Singer"))
        assertEquals(SpotifyCheck.Step.PLAYING, s.step)
        assertEquals(840, s.startMs)
        assertEquals("Song · Singer", s.song)
        s.heard(listOf("drm", "yes", "no (x)", "7"))
        assertEquals(7, s.widevineAfterS)
        s.heard(listOf("error", "authentication_error", "gone"))
        assertEquals(SpotifyCheck.Step.SIGNED_OUT, s.step)
    }

    @Test fun `the report carries neither the song nor the return address`() {
        val p = Probe("0")
        p.spotify.heard(listOf("started", "840"))
        p.spotify.heard(listOf("state", "playing", "1200", "Secret Song", "Singer"))
        p.spotify.signedIn("sirenmusic://callback?code=abc'")
        val r = Report.text(p)
        assertFalse(r, "Secret Song" in r || "Singer" in r || "code=" in r)
        assertTrue(r, "840 ms" in r)
        assertNull(p.spotifyHeard)
    }
}
