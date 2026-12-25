package com.oneuibook.siren.next.scrobble

import android.content.Context
import android.os.Looper
import android.os.PowerManager
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The app's own wiring, the screen off: a song that plays on by itself changes nothing in the state until the next one comes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScrobbleAppTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    @Test fun songsHeardThroughWithTheScreenOffAreScrobbledOnceEach() {
        app.noSession = true
        val prefs = app.browse.prefs
        SecureVault.put(prefs, Scrobbler.K_LB_TOKEN, "TOKEN")
        app.browse.scrobbler.setIncludeSpotify(true)
        shadowOf(app.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(false)
        app.onScreen = false
        fun plays(id: TrackId?) {
            app.store.update { it.copy(track = id?.let { i -> Track(i, i.value, "Singer", "Album", 200_000, null) }, playback = Playback(playing = id != null, durationMs = 200_000)) }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(200))
        }
        plays(TrackId.of(Source.LOCAL, "1")); plays(TrackId.of(Source.YTM, "video000001")); plays(TrackId.of(Source.SPOTIFY, "T1")); plays(null)
        // (nothing is sent here: what was to be told waits)
        val waiting = JSONArray(prefs.getString(Scrobbler.P_PENDING, "[]"))
        assertEquals(listOf("local:1", "ytm:video000001", "spotify:T1"), (0 until waiting.length()).map { waiting.getJSONObject(it).getString("track") })
    }
}
