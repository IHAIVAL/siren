package com.oneuibook.siren.next.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.os.Looper
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * b30 (user 12-05 "재생 안되고"; proven on the emulator with the real APK, next-compare run 3 play_proof.txt): the app
 * asked for audio focus as soon as the state said playing, the WebView then asked for it for the Web Playback SDK's
 * sound, the app was told it had lost focus and paused the song, ~1 s after every play. The in-app device's sound is
 * the WebView's own: the app must never take focus away from it, on a play, a resume or a song change.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoOwnFocusTest {
    @Test fun playingOnThisPhoneTakesNoFocusFromTheWebView() {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // (the media session's service cannot be bound under Robolectric; the session is not what this test is about)
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val song = Track(TrackId("spotify:track:focus1"), "Song", "Artist", "Album", 200_000)
        fun state(playing: Boolean, t: Track = song) = app.store.update {
            it.copy(track = t, playback = Playback(playing = playing, positionMs = 1_000, durationMs = 200_000), output = OutputDevice.THIS_PHONE)
        }
        state(false); shadowOf(Looper.getMainLooper()).idle()
        state(true); shadowOf(Looper.getMainLooper()).idle()          // play
        state(false); shadowOf(Looper.getMainLooper()).idle()         // pause
        state(true); shadowOf(Looper.getMainLooper()).idle()          // resume
        state(true, Track(TrackId("spotify:track:focus2"), "Next", "Artist", "Album", 180_000)); shadowOf(Looper.getMainLooper()).idle()
        assertNull("the app asked for audio focus while the in-app device played", shadowOf(am).lastAudioFocusRequest)
    }
}
