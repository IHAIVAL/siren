package com.oneuibook.siren.next.spotify.soloist

import android.os.Looper
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.output.OutputPick
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.rest.Dormant
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.util.concurrent.Executors

/** The app itself in a build that holds the runtime (SirenApp): who is Spotify's device on this phone, from when on, and that it sleeps with the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoloistInAppTest {
    companion object {
        private val real = LinuxRuntime.libraries
        private val folder: File = Files.createTempDirectory("soloist_in_app").toFile()
        // (before the application is made: it looks for the runtime then, and starts asleep, as on a phone)
        @BeforeClass @JvmStatic fun on() { File(folder, "libsoloistrun.so").writeText("#!/bin/sh\nexit 1\n"); LinuxRuntime.libraries = { folder }; Dormant.forTests = true }
        @AfterClass @JvmStatic fun off() { LinuxRuntime.libraries = real; Dormant.forTests = false; folder.deleteRecursively(); Quality.ofSpotify = { Quality.SPOTIFY_WEB } }
    }

    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val prefs get() = app.getSharedPreferences("siren", 0)
    private val phone get() = app.soloist!!

    @Before fun up() {
        app.noSession = true
        app.dormant.exit = {}
        app.lyrics = LyricsStore(File(folder, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
    }
    @After fun down() { phone.one.close(); if (SpotifyWebDevice.off) SpotifyWebDevice.comeBack(app); SpotifyWebDevice.stop(); WiredLossless.spotify(false) }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun until(what: String, f: () -> Boolean) { repeat(500) { pass(10); if (f()) return; Thread.sleep(10) }; throw AssertionError("still waiting for $what: ${phone.report()}") }

    @Test fun `it is there and off at first, and all is the web player's`() {
        assertSame("the settings have it", phone, app.lossless.player)
        assertNull("and say of nothing that it is missing", app.lossless.missing)
        app.dormant.wake("test"); app.onScreen = true
        until("the look at what lies there") { phone.soloist.step == Step.OFF }
        assertFalse(SpotifyWebDevice.off || phone.one.hifi || phone.soloist.on)
        assertEquals(Quality.SPOTIFY_WEB, Quality.ofSpotify())
        SpotifyWebDevice.ready("dev1")
        assertEquals("dev1", app.spotify.ownId)
        assertTrue(app.spotify.ownReady && app.spotify.owns("dev1") && !app.spotify.owns("dev2"))
    }

    @Test fun `switched on, the web player has no page from the start, and gets one where Soloist cannot play`() {
        prefs.edit().putBoolean(PhoneLossless.PREF, true).commit()
        pass(100)
        assertFalse("asleep nothing starts", phone.soloist.on || SpotifyWebDevice.off)
        app.dormant.wake("test")
        assertTrue("before anything asks for the web player's page", SpotifyWebDevice.off && phone.soloist.on && phone.one.hifi)
        assertTrue(WiredLossless.state.value.spotify)
        assertNull("what it plays is not known", Quality.ofSpotify())
        app.onScreen = true
        // (there is no program yet, and nobody is signed in)
        until("the web player") { !SpotifyWebDevice.off }
        assertEquals(listOf(false, Step.SIGNED_OUT), listOf(phone.one.hifi, phone.soloist.step))
        assertEquals(Quality.SPOTIFY_WEB, Quality.ofSpotify())
        assertTrue(phone.report(), phone.report().startsWith("on, step SIGNED_OUT, in use web player"))
    }

    @Test fun `it sleeps with the app`() {
        prefs.edit().putBoolean(PhoneLossless.PREF, true).commit()
        app.dormant.wake("test"); app.onScreen = true
        app.onScreen = false
        assertFalse(phone.busy)
        app.dormant.closed()
        pass(Dormant.CLOSED_MS + 100)
        assertFalse(app.dormant.awake)
        assertFalse("nothing of either is left", SpotifyWebDevice.running || phone.soloist.ready)
    }

    @Test fun `this phone is not listed as another device, while others are`() {
        app.dormant.wake("test")
        SpotifyWebDevice.ready("web1")
        app.store.update { it.copy(track = Track(TrackId.of(Source.SPOTIFY, "a"), "T", "A", "", 1000, null), output = OutputDevice.THIS_PHONE) }
        val rows = OutputPick(app).rows(listOf(Device("web1", "Phone", "Computer"), Device("tv", "TV", "TV")), limited = false)
        assertEquals(listOf("tv"), rows.filterIsInstance<Outputs.Row.Connect>().map { it.device.id })
    }
}
