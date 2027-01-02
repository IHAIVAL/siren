package com.oneuibook.siren.next.spotify.soloist

import android.content.SharedPreferences
import android.os.Looper
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.PipeVoice
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.state.Quality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Spotify on a phone that can run Soloist (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.4): [device] is what
 * [com.oneuibook.siren.next.spotify.SpotifyPlayback] has instead of the web player alone, and behind it either of the two
 * plays ([OneSpotifyDevice]). What a phone adds around Soloist is here: when it is needed at all ([SoloistRest]), the audio
 * focus and the Wi-Fi while it plays (the web player's own page has both from Android's browser), and its switch. On the
 * window's thread but for what [device] says.
 */
class PhoneLossless(
    private val prefs: SharedPreferences,
    private val host: SoloistHost,
    private val web: InAppWeb,
    devices: () -> List<Device>,
    signedIn: () -> Boolean,
    private val later: (ms: Long, () -> Unit) -> Unit,
    private val clock: () -> Long,
    focus: (changed: (Int) -> Unit) -> Focus,
    private val wifi: (Boolean) -> Unit = {},
    times: SoloistTimes = SoloistTimes(),
) : LosslessPlayer {
    /** What the app does with what is played here. */
    interface App {
        /** This phone's own player of Spotify is the one that plays there, or would go on. */
        val here: Boolean
        val playing: Boolean
        /** Another of the user's Sirens plays: the end of a call here does not take the playback from it. */
        val othersPlay: Boolean get() = false
        /** It stops at once, or goes on: as when the user's own hand does it. */
        fun pause()
        fun play()
        /** Soloist plays [song], and what it comes in is known. */
        fun came(song: String, lossless: Boolean)
    }

    override val soloist = SpotifySoloist(host, devices, signedIn, later, times, object : SpotifySoloist.Kept {
        override var id: String get() = prefs.getString(PREF_ID, "").orEmpty(); set(v) { prefs.edit().putString(PREF_ID, v).apply() }
    })
    val one = OneSpotifyDevice(web, soloist, later)
    private val rest = SoloistRest(soloist, clock, later)

    // ---- the switch

    /** The app is awake: before the web player's page is made, which then need not be. */
    fun begin() {
        even(prefs.getBoolean(PREF_EVEN, false))
        prefs.getBoolean(PREF, false).let { WiredLossless.spotify(it); one.begin(it) }
    }

    override fun use(on: Boolean) {
        prefs.edit().putBoolean(PREF, on).apply()
        WiredLossless.spotify(on)
        one.turn(on)
    }

    override fun even(on: Boolean) {
        prefs.edit().putBoolean(PREF_EVEN, on).apply()
        WiredLossless.evened(on)
        soloist.even(on)
    }

    override fun erase() {
        prefs.edit().putBoolean(PREF, false).apply()
        WiredLossless.spotify(false)
        soloist.erase()
    }

    // ---- when it is needed

    fun screen(on: Boolean) = rest.screen(on)
    /** Siren sleeps in a moment. */
    fun sleep() = rest.sleep()
    /** The user waits for something that ends by itself. */
    val busy: Boolean get() = soloist.job != null || soloist.step == SpotifySoloist.Step.PAIRING && !soloist.resting

    // ---- what plays

    private val _quality = MutableStateFlow(one.quality)
    /** What the song that plays here comes in, as it is told: it may come after the song. */
    val quality: StateFlow<Quality?> = _quality

    private var plays = false
    /** Paused for another's sound that ends. */
    private var paused = false
    private var song = ""
    private var app: App? = null
    private val focus = focus(::focused)

    /** [to] is told of all that [one] tells. */
    fun tells(app: App, to: OneSpotifyDevice.Listener) {
        this.app = app
        one.wakes = rest::wake
        one.listener = object : OneSpotifyDevice.Listener by to {
            override fun onState(state: SdkState) { heard(state); to.onState(state) }
            override fun onNoState() { silent(); to.onNoState() }
            override fun onReady(deviceId: String) { seen(); to.onReady(deviceId) }
            override fun onMoved(from: String, id: String, going: Boolean) { seen(); to.onMoved(from, id, going) }
            override fun onQuality() { seen(); to.onQuality() }
        }
    }

    private fun seen() { _quality.value = one.quality }

    private fun heard(s: SdkState) {
        seen()
        rest.sound(!s.paused)
        val mine = one.hifi
        val voice = PipeVoice.now
        if (!s.paused) {
            if (mine) { if (song.isNotEmpty() && song != s.trackId) voice?.nextSong() } else voice?.away()
            song = if (mine) s.trackId else ""
            if (mine) soloist.quality?.let { app?.came(s.trackId, it.lossless) }
        }
        if (s.paused) letGo()
        sounds(mine && !s.paused)
        if (mine) measure(s)
    }

    private fun silent() {
        seen()
        rest.sound(false)
        song = ""
        letGo()
        sounds(false)
        paused = false
        focus.abandon()
    }

    private fun sounds(on: Boolean) {
        if (on == plays) return
        plays = on
        wifi(on)
        if (!on) { if (!one.hifi) focus.abandon(); return }
        paused = false
        // (a call, which gives it to nobody)
        if (!focus.request()) app?.pause()
    }

    /** As for the user's own songs (the core's `phone_focus`). */
    private fun focused(change: Int) {
        val a = app ?: return
        when (change) {
            LocalPlayback.LOSS, LocalPlayback.LOSS_TRANSIENT -> {
                if (plays && a.here) { a.pause(); paused = change == LocalPlayback.LOSS_TRANSIENT } else if (change == LocalPlayback.LOSS) paused = false
            }
            LocalPlayback.GAIN -> if (a.othersPlay) paused = false else if (paused && a.here && !a.playing && prefs.getBoolean(LocalPlayback.PREF_RESUME, true)) { paused = false; a.play() }
        }
    }

    // ---- silent at once: a pause without a fade is one for a call or for headphones that are out

    private var held = 0
    private fun hold() {
        PipeVoice.now?.pause()
        val mine = ++held
        // (it did not hear of the pause: then it plays, and is heard)
        later(HOLD_MS) { if (mine == held) letGo() }
    }
    private fun letGo() { if (held > 0) { held = 0; PipeVoice.now?.play() } }

    // ---- whether the place it tells is the one that is heard (plan 4.6)

    /** Sought there, and not looked at yet; -1: nothing is. */
    private var soughtTo = -1L
    private var apart: Long? = null
    private fun sought(ms: Long) {
        soughtTo = -1L
        later(LOOK_MS) { if (plays) { soughtTo = ms; soloist.askState() } }
    }
    private fun measure(s: SdkState) {
        val from = soughtTo.takeIf { it >= 0 && !s.paused } ?: return
        soughtTo = -1L
        val heard = (host as? PhoneSoloist)?.heardMs ?: return
        apart = s.positionMs - (from + heard)
    }

    // ---- the device

    /** It is the one that plays Spotify here, not the web player. */
    val chosen: Boolean get() = one.hifi

    /** [one] for the core, whose own threads ask some of this. */
    val device: InAppDevice = object : InAppDevice by one {
        // (its last id stands in for one that is made anew only where there are two players to change between)
        override val deviceId: String? get() = if (soloist.on || one.hifi) one.deviceId else web.deviceId
        override fun wake() { if (here()) one.wake() else later(0) { one.wake() } }
        override fun restart() {
            // (the web player's own way is for any thread, as it ever was)
            if (!one.hifi || here()) return one.restart()
            val done = CountDownLatch(1)
            later(0) { try { one.restart() } finally { done.countDown() } }
            done.await(RESTART_MS, TimeUnit.MILLISECONDS)
        }
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) {
            if (!one.hifi) return one.togglePlay(wasPlaying, fadeMs)
            // (유선 무손실 has no fades: nothing is to be waited for)
            val ms = if (WiredLossless.acting) 0 else fadeMs
            if (!wasPlaying) letGo() else if (ms <= 0) hold()
            one.togglePlay(wasPlaying, ms)
        }
        override fun seek(ms: Long) { one.seek(ms); if (one.hifi) sought(ms) }
    }
    private fun here() = Looper.myLooper() == Looper.getMainLooper()

    /** For the report and the self test: steps, kinds and numbers, nothing of the songs, the account, the key or the network. */
    fun report(): String {
        val s = soloist
        val state = when { !s.on -> "off"; s.resting -> "on, at rest"; else -> "on" }
        return "$state, step ${s.step}, in use ${if (one.hifi) "soloist" else "web player"}, job ${s.job ?: "none"}" +
            "\ntrouble: ${s.trouble?.let { "${it.kind} ${it.number}" } ?: "none"}, refused: ${s.refused?.let { (j, t) -> "$j ${t.kind} ${t.number}" } ?: "none"}" +
            "\nversion ${s.version?.number ?: "not known"}, days left ${s.daysLeft ?: "not known"}, file ${s.hasFile}, key ${s.hasKey}, newer one waits ${s.hasNew}" +
            "\nstarted again ${s.restarts}, rests ${s.rests}, ready after ${took(s.firstTook)}, after a rest ${took(s.wokeIn)}" +
            "\nlisted: ${s.looked ?: "not looked"}${s.lookedKinds.ifEmpty { null }?.let { " ($it)" } ?: ""}" +
            "\nquality ${one.quality?.let { "${it.codec} ${it.bits} bit ${it.khz} kHz" } ?: "not known"}, said ${s.lastTier ?: "nothing"}, loudness ${if (host.leveled) "evened by Spotify" else "as it comes"}" +
            "\n${(host as? PhoneSoloist)?.report() ?: "no program"}" +
            "\nits place after a seek is ${apart?.let { "$it ms from what is heard" } ?: "not measured"}" +
            "\ncontrols: ${s.controlsLine()}"
    }
    private fun took(ms: Long) = if (ms < 0) "not yet" else "$ms ms"

    companion object {
        /** The user's switch, this phone's alone; and the id Spotify gave Soloist here last. */
        const val PREF = "spotify_lossless"
        /** Whether Spotify evens out the loudness of what Soloist plays. */
        const val PREF_EVEN = "spotify_lossless_even"
        const val PREF_ID = "spotify_lossless_id"
        private const val HOLD_MS = 2_000L
        private const val LOOK_MS = 3_000L
        private const val RESTART_MS = 2_000L
    }
}
