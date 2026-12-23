package com.oneuibook.siren.next.playback

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyPlayback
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
import java.time.Duration

/**
 * Spotify started on this phone from another device (Spotify Connect) while the phone's own player had the song: both
 * sounded, and the player kept showing the phone's song. The rules themselves: core/siren-play/tests/outside.rs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StartedHereTest {
    private class Web : InAppDevice {
        override var ready = true
        override var deviceId: String? = "PHONE"
        override var failed = false
        val calls = mutableListOf<String>()
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) { calls += if (wasPlaying) "pause" else "resume" }
        override fun next() { calls += "next" }
        override fun previous() {}
        override fun seek(ms: Long) {}
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) = send()
    }

    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val web = Web()
    private val sent = mutableListOf<String>()
    private val main = shadowOf(Looper.getMainLooper())

    @Before fun wire() {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val p = app.getSharedPreferences("started_here_test", Context.MODE_PRIVATE)
        p.edit().clear().putString("client_id", "c").apply()
        SecureVault.put(p, "refresh_token", "RT")
        val http = Http { method, url, _, _ ->
            if (url.startsWith("https://accounts")) HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
            else { sent += "$method $url"; HttpResponse(204, "") }
        }
        val api = SpotifyApi(SpotifyAuth(p, http) { System.currentTimeMillis() }, p, http, { System.currentTimeMillis() }, {})
        app.spotify = SpotifyPlayback(app.store, api, app.getSharedPreferences("siren", Context.MODE_PRIVATE), web,
            io = { it() }, later = { _, _ -> }, clock = SystemClock::elapsedRealtime)
        app.play = PlayRouter(app.local, app.spotify)
        main.idle()
    }

    private fun says(id: String, paused: Boolean, at: Long) {
        app.spotify.onSdkState(SdkState(paused, at, 200000, false, 0, "", id, "spotify:track:$id", "S", "Al", "", listOf("A"), emptyList(), emptyList()))
        main.idle()
    }

    /** The phone's own player has the player, as after one of its songs started. */
    private fun ownSong() {
        says("T0", true, 0)
        app.local.onTakeOver()
        assertTrue(app.spotify.yielded)
        main.idleFor(Duration.ofSeconds(30))
        web.calls.clear(); sent.clear()
    }

    @Test fun theSongStartedHereTakesThePlayer() {
        ownSong()
        says("T1", false, 0)
        assertTrue("not before it is seen moving on", app.spotify.yielded)
        main.idleFor(Duration.ofMillis(800))
        says("T1", false, 800)
        assertFalse(app.spotify.yielded)
        assertEquals("spotify:T1", app.store.value.track?.id?.value)
        assertTrue(app.store.value.playback.playing && !app.local.active)
        assertTrue("it plays already: $sent ${web.calls}", sent.none { "/me/player/play" in it } && web.calls.isEmpty())
        app.play.next()
        assertEquals("the buttons reach it", listOf("next"), web.calls)
    }

    @Test fun aSessionThatArrivesPausedChangesNothing() {
        ownSong()
        says("T1", true, 5_000)
        main.idleFor(Duration.ofSeconds(5))
        says("T1", true, 5_000)
        assertTrue(app.spotify.yielded && web.calls.isEmpty())
    }
}
