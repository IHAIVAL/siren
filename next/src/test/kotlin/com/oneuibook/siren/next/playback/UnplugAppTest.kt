package com.oneuibook.siren.next.playback

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.output.LocalRoutes
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.output.SystemRoutes
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.OutputDevice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * 3.8.1 (AUDIO_OUTPUT_PLAN O5, user "ㅇㅇ" 12-22): the phone's own "headphones gone" broadcast, through the app, while
 * Spotify plays: in Siren's own player it pauses at once; not for an output picked in Siren, not on another device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UnplugAppTest {
    private class Web : InAppDevice {
        override var ready = true
        override var deviceId: String? = "PHONE"
        override var failed = false
        val calls = mutableListOf<String>()
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) { calls += (if (wasPlaying) "pause" else "resume") + " fade $fadeMs" }
        override fun next() {}
        override fun previous() {}
        override fun seek(ms: Long) {}
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) = send()
    }

    private class Phone : SystemRoutes {
        val speaker = Outputs.Route(0, "", Kind.THIS_PHONE, "s:SPEAKER")
        val buds = Outputs.Route(0, "Buds", Kind.BLUETOOTH, "s:BUDS")
        var routes = listOf(speaker, buds)
        var selected = buds
        override fun allowed() = true
        override fun start(changed: () -> Unit, refused: () -> Unit) {}
        override fun seen() = SystemRoutes.Seen(routes, selected)
        override fun transfer(sys: String): Boolean { selected = routes.first { it.sys == sys }; return true }
    }

    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
    private val web = Web()
    private val phone = Phone()
    private val sent = mutableListOf<String>()
    private val main = shadowOf(Looper.getMainLooper())

    @Before fun wire() {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val p = app.getSharedPreferences("unplug_test", Context.MODE_PRIVATE)
        p.edit().clear().putString("client_id", "c").apply()
        SecureVault.put(p, "refresh_token", "RT")
        val http = Http { method, url, _, _ ->
            if (url.startsWith("https://accounts")) HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
            else { sent += "$method $url"; HttpResponse(204, "") }
        }
        val api = SpotifyApi(SpotifyAuth(p, http) { System.currentTimeMillis() }, p, http, { System.currentTimeMillis() }, {})
        app.spotify = SpotifyPlayback(app.store, api, prefs, web, io = { it() }, later = { _, _ -> }, clock = SystemClock::elapsedRealtime)
        app.play = PlayRouter(app.local, app.spotify)
        app.routes = LocalRoutes(app, phone)
        main.idle()
        prefs.edit().putBoolean(LocalSound.PREF_FADE_PAUSE, true).remove(LocalPlayback.PREF_UNPLUG).commit()
        plays()
    }

    private fun plays() {
        app.spotify.onSdkState(SdkState(false, 1000, 200000, false, 0, "", "T1", "spotify:track:T1", "S", "Al", "", listOf("A"), emptyList(), emptyList()))
        assertTrue(app.store.value.playback.playing)
        web.calls.clear(); sent.clear()
    }

    private fun gone() { app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); main.idle() }
    private fun pick(r: Outputs.Route?) = app.routes.pick(Robolectric.buildActivity(Activity::class.java).setup().get(), r, own = false)

    @Test fun headphonesOutPausesSpotifyAtOnce() {
        gone()
        assertEquals("no soft fade: it would come from the speaker", listOf("pause fade 0"), web.calls)
        assertFalse(app.store.value.playback.playing)
        gone()
        assertEquals("a second word doesn't start it again", 1, web.calls.size)
    }

    @Test fun theSwitchInSettingsIsKept() {
        prefs.edit().putBoolean(LocalPlayback.PREF_UNPLUG, false).commit()
        gone()
        assertTrue(web.calls.isEmpty() && app.store.value.playback.playing)
    }

    @Test fun anOutputPickedInSirenDoesNotPause() {
        pick(null)
        gone()
        assertTrue("the phone's speaker was picked: it plays on, ${web.calls}", web.calls.isEmpty())
        assertTrue(app.store.value.playback.playing)
        // later the headphones really go
        main.idleFor(Duration.ofMillis(LocalRoutes.VERIFY_MS + 500))
        gone()
        assertEquals(1, web.calls.size)
    }

    @Test fun thePickedHeadphonesThemselvesGonePauses() {
        phone.selected = phone.speaker
        pick(phone.buds)
        phone.routes = listOf(phone.speaker); phone.selected = phone.speaker
        gone()
        assertEquals(1, web.calls.size)
    }

    @Test fun spotifyOnAnotherDeviceIsLeftAlone() {
        app.spotify.applyApi(org.json.JSONObject("""{"is_playing":true,"progress_ms":5000,"shuffle_state":false,"repeat_state":"off",
           "item":{"id":"T1","name":"S","duration_ms":200000,"artists":[{"name":"A"}],"album":{"name":"Al","images":[]}},
           "device":{"id":"PC","name":"PC","type":"Computer","is_active":true}}"""), SystemClock.elapsedRealtime())
        assertTrue(app.store.value.playback.playing)
        web.calls.clear(); sent.clear()
        gone()
        assertTrue("$sent ${web.calls}", web.calls.isEmpty() && sent.isEmpty())
        assertTrue(app.store.value.playback.playing)
    }
}
