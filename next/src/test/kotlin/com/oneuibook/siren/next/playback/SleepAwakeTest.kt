package com.oneuibook.siren.next.playback

import android.content.ComponentName
import android.os.Looper
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager
import java.time.Duration

/** Audit 12-25 PLAY-5: the sleep timer over a song on a speaker: the phone's processor stays up until the music stops. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SleepAwakeTest {
    private val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
    private val main = shadowOf(Looper.getMainLooper())
    private val speaker = OutputDevice("spk", "Speaker", OutputDevice.Kind.CONNECT, "Speaker")
    /** Something of the app holds the phone awake (for the timer: nothing sounds here). */
    private fun held() = ShadowPowerManager.getLatestWakeLock()?.isHeld == true

    private fun plays(on: OutputDevice, playing: Boolean = true) {
        app.store.update { it.copy(track = Track(TrackId("spotify:t"), "Song", "A", durationMs = 200_000), output = on,
            playback = Playback(playing = playing, positionMs = 1_000, durationMs = 200_000)) }
        main.idle()
    }

    @Before fun quiet() {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        main.idle()
    }

    /** What the last step left for the main thread is done: the next test's page would wait for it for good ([Frames.fresh]). */
    @After fun rest() { shadowOf(Looper.getMainLooper()).idle(); Frames.fresh() }

    @Test fun thePhoneStaysUpForATimerOverASpeaker() {
        plays(speaker)
        assertFalse("no timer", held())
        app.play.sleep.start(app, 30)
        main.idle()
        assertTrue(held())
        plays(speaker, playing = false)
        main.idleFor(Duration.ofSeconds(20))
        assertFalse("paused: the phone may sleep", held())
        plays(speaker)
        assertTrue("it goes on with the song", held())
        app.play.sleep.cancel(app)
        main.idleFor(Duration.ofSeconds(20))
        assertFalse(held())
    }

    @Test fun theEndOfTheSongIsWaitedForAwakeToo() {
        plays(speaker)
        app.play.sleep.stopAtEndOfSong(app)
        main.idle()
        assertTrue(held())
        app.play.sleep.cancel(app)
        main.idleFor(Duration.ofSeconds(20))
        assertFalse(held())
    }

    @Test fun aSongSoundingHereNeedsNoSuchThing() {
        plays(OutputDevice.THIS_PHONE)
        app.play.sleep.start(app, 30)
        main.idle()
        assertFalse(held())
        app.play.sleep.cancel(app)
    }
}
