package com.oneuibook.siren.next.scrobble

import android.content.Context
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.PlayerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.Executor

/** What ListenBrainz is told of the songs in [store], followed as the app does it (SirenApp): at each change of the state and at no other time. */
class Listens(store: PlayerStore, spotify: Boolean = false, clock: () -> Long) {
    /** The songs told as heard, by title, in order. */
    val heard = ArrayList<String>()
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())

    init {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("listens_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
        val http = Http { _, url, _, body ->
            if (url.endsWith("validate-token")) return@Http HttpResponse(200, """{"valid":true,"user_name":"me"}""")
            val o = JSONObject(body!!)
            if (o.getString("listen_type") != "playing_now") o.getJSONArray("payload").let { p -> for (i in 0 until p.length()) heard += p.getJSONObject(i).getJSONObject("track_metadata").getString("track_name") }
            HttpResponse(200, """{"status":"ok"}""")
        }
        val s = Scrobbler(prefs, http, Executor { it.run() }, clock)
        s.connectListenBrainz("TOKEN") {}
        s.setIncludeSpotify(spotify)
        scope.launch { store.state.collect { s.onState(it.track, it.playback.playing) } }
    }
}
