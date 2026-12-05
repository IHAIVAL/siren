package com.oneuibook.siren.next

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.output.LocalRoutes
import com.oneuibook.siren.next.playback.AudioFocus
import com.oneuibook.siren.next.playback.PlaybackService
import com.oneuibook.siren.next.playback.PlayerControls
import com.oneuibook.siren.next.playback.StorePlayer
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAppSession
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import com.oneuibook.siren.next.lyrics.Fill
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.lyrics.SyncPick

/** The app's single objects (one store, one Spotify client, one session), wired once. */
class SirenApp : Application() {
    lateinit var store: PlayerStore
        private set
    lateinit var auth: SpotifyAuth
        private set
    lateinit var api: SpotifyApi
        private set
    lateinit var spotify: SpotifyPlayback
        private set
    lateinit var sessionPlayer: StorePlayer
        private set
    lateinit var art: TrackArtStore
        internal set // tests put in a store with a made-up cover
    lateinit var routes: LocalRoutes
        private set
    lateinit var lyrics: LyricsStore
        internal set // tests put in a store with made-up lyrics

    val main = Handler(Looper.getMainLooper())
    val io = Executors.newFixedThreadPool(4)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var focus: AudioFocus
    private var controller: ListenableFuture<MediaController>? = null

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("siren", Context.MODE_PRIVATE)
        store = PlayerStore()
        auth = SpotifyAuth(prefs)
        api = SpotifyApi(auth, prefs)
        spotify = SpotifyPlayback(
            store, api, prefs, SpotifyWebDevice,
            io = { io.execute(it) },
            later = { ms, f -> main.postDelayed(f, ms) },
            clock = SystemClock::elapsedRealtime,
            session = SpotifyAppSession,
        )
        SpotifyAppSession.onChange = { changed -> spotify.onAppSession(changed) }
        SpotifyAppSession.attach(this)
        SpotifyWebDevice.tokenSource = { auth.token() }
        SpotifyWebDevice.listener = object : SpotifyWebDevice.Listener {
            override fun onReady(deviceId: String) = spotify.onDeviceReady(deviceId)
            override fun onState(state: SdkState) = spotify.onSdkState(state)
        }
        val controls = object : PlayerControls {
            override fun toggle() = spotify.toggle()
            override fun next() = spotify.next()
            override fun previous() = spotify.previous()
            override fun seek(ms: Long) = spotify.seek(ms)
            override fun toggleShuffle() = spotify.toggleShuffle()
            override fun cycleRepeat() = spotify.cycleRepeat()
        }
        sessionPlayer = StorePlayer({ store.value }, controls)
        focus = AudioFocus(this, pause = { if (store.value.playback.playing) spotify.toggle() },
            resume = { if (!store.value.playback.playing) spotify.toggle() }, level = SpotifyWebDevice::setLevel)
        art = TrackArtStore(cacheDir, Executors.newSingleThreadExecutor())
        routes = LocalRoutes(this)
        // the source's own Korean lines are looked for in a Korean app only (old rule)
        val korean = java.util.Locale.getDefault().language == "ko"
        val pick = SyncPick.default(LyricsHttp.URL, Executors.newFixedThreadPool(4))
        val fill = Fill.default(LyricsHttp.URL, java.io.File(cacheDir, "lyrics_miss.json"))
        lyrics = LyricsStore(java.io.File(cacheDir, "lyrics"), Executors.newSingleThreadExecutor(), { q, key ->
            fill.run(q, pick.find(q, korean), korean, key)?.let { com.oneuibook.siren.next.lyrics.LyricsText.fitEnds(it, q.durationMs) }
        })
        scope.launch {
            var was: PlayerState? = null
            store.state.collect { s ->
                sessionPlayer.changed()
                gate(was, s)
                art.follow(s)
                lyrics.follow(s)
                was = s
            }
        }
        // the cover's colours become the player's once its art is made (the plateau glow follows, §3.1)
        scope.launch {
            combine(store.state, art.ready) { s, ready -> s.track?.let { t -> ready[t.id]?.palette } }.collect { p ->
                if (p != null && p != store.value.palette) store.update { it.copy(palette = p) }
            }
        }
    }

    /**
     * Sound on this phone: a session (notification, lock screen) and audio focus. A remote Connect device: neither
     * (old rule: no session then, so the volume keys stay the phone's).
     */
    private fun gate(was: PlayerState?, s: PlayerState) {
        val here = s.output.kind != OutputDevice.Kind.CONNECT && s.track != null
        if (here && controller == null) {
            controller = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        } else if (!here && controller != null) {
            controller?.let { MediaController.releaseFuture(it) }
            controller = null
            stopService(Intent(this, PlaybackService::class.java))
        }
        val playing = here && s.playback.playing
        when {
            playing && was?.playback?.playing != true -> focus.gain()
            !here -> focus.abandon()
            !playing && was?.playback?.playing == true -> focus.pausedHere()
        }
    }

    /** Sing (§3.3): on for this song only, and only when its lyrics have a pronunciation line. */
    fun toggleSing() {
        val s = store.value
        val l = (s.track?.let { lyrics.lyrics.value[it.id] } as? LyricsFor.Found)?.lyrics
        store.update { it.withSing(!it.singOn, l?.hasPron == true) }
    }

    fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
