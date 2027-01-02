package com.oneuibook.siren.next.spotify.soloist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.state.Quality

/** What a player of Spotify's inside this app tells, on the window's thread. */
interface InAppListener {
    fun onReady(deviceId: String) {}
    fun onState(state: SdkState) {}
    /** Another device took the song over, or nothing is loaded. */
    fun onNoState() {}
    /** Something the user may have to know: what ("playback_error", "offline", …) and why. */
    fun onError(kind: String, message: String) {}
}

/** Spotify's own web player inside this app, as [OneSpotifyDevice] needs it: one that can leave Spotify's list of devices and come back. */
interface InAppWeb : InAppDevice, AutoCloseable {
    var listener: InAppListener
    /** It is not on Spotify's list of devices, as [rest] was asked last. */
    val resting: Boolean
    /** It is on its way to that list. */
    val connecting: Boolean
    /** Another player of this app's is in use: off the list, from its first start on when that is still to come. */
    fun rest()
    /** Back, with the account that is signed in now: a new player, which Spotify gives a new id. */
    fun connect()
    /** Siren's account is signed out. */
    fun signOut()
    /** The app's own level over the fades, 0–1. */
    fun setLevel(k: Float)
}

/**
 * This device as Spotify's rules know it ([com.oneuibook.siren.next.spotify.SpotifyPlayback]): one, behind which either
 * Spotify's web player plays or, when the user has it and it is ready, Soloist. Which one changes only while nothing plays or
 * when a song is asked for anew, and when the one in use is gone; the one not in use is not on Spotify's list of devices (the
 * web player), or stands idle there (Soloist). On the window's thread.
 */
class OneSpotifyDevice(private val web: InAppWeb, private val soloist: SpotifySoloist, private val later: (ms: Long, () -> Unit) -> Unit) : InAppDevice, AutoCloseable {
    interface Listener : InAppListener {
        /** This device's player is another one now, or one begun anew: [id] in place of [from], with no song. [going]: it stopped in the midst of one. */
        fun onMoved(from: String, id: String, going: Boolean) {}
        /** It is to go on and has no song. */
        fun onNothingLoaded() {}
        /** Soloist, which plays here, did not do [command]. */
        fun onRefused(command: String) {}
        /** [quality] is another now: it is told a moment after the song, and may change in its middle. */
        fun onQuality() {}
        /** [volume] is another now. */
        fun onVolume() {}
        /** Soloist did not take the shuffle, or else the repeat, it was asked for. */
        fun onOptionRefused(shuffle: Boolean) {}
    }

    var listener: Listener = object : Listener {}
    /** A song is about to be asked for: who keeps Soloist at rest ([SpotifySoloist.rest]) lets it go first. */
    var wakes: () -> Unit = {}

    private var use by mutableStateOf<InAppDevice>(web)
    /** Soloist is the one in use. */
    val hifi: Boolean get() = use === soloist
    /** What the song playing here comes in; null: not known. */
    val quality: Quality? get() = if (hifi) soloist.quality else Quality.SPOTIFY_WEB

    /** The one in use plays. */
    private var sounds = false
    /** It was playing when it went. */
    private var going = false
    /** The id this device has for Spotify's rules until the one in use has its own. */
    private var known: String? = null
    /** The one in use has begun anew: its next "ready" is to bring the song along. */
    private var anew = false
    /** As [anew], but it was only at rest: a song that is asked for waits for it. */
    private var rested = false
    /** The one before, while a song on it goes out. */
    private var leaving: InAppDevice? = null
    private var askedAt = 0L

    init {
        web.listener = object : InAppListener {
            override fun onReady(deviceId: String) { if (!hifi) arrived() }
            override fun onState(state: SdkState) { if (!hifi) told(state) }
            override fun onNoState() { if (!hifi) gone() }
            // (its sign-in is Siren's own, whoever plays)
            override fun onError(kind: String, message: String) { if (!hifi || kind in SIGN_IN) listener.onError(kind, message) }
        }
        soloist.listener = object : SpotifySoloist.Listener {
            override fun onReady(deviceId: String) { if (hifi) arrived() else settle() }
            override fun onState(state: SdkState) {
                // (played there from another device)
                if (!hifi && !state.paused) { change(soloist); known = soloist.deviceId; anew = false }
                if (hifi) told(state)
            }
            override fun onNoState() { if (hifi) gone() }
            override fun onChange() = settle()
            override fun onRest() { if (hifi) { rested = true; anew = false; going = false; sounds = false; leaving = null } }
            override fun onNothingLoaded() { if (hifi) listener.onNothingLoaded() }
            override fun onRefused(command: String) { if (hifi) listener.onRefused(command) }
            override fun onQuality() { if (hifi) listener.onQuality() }
            override fun onVolume() { if (hifi) listener.onVolume() }
            override fun onOptionRefused(shuffle: Boolean) { if (hifi) listener.onOptionRefused(shuffle) }
            override fun onEnd(left: SdkState?) {
                if (!hifi) return
                anew = true
                going = left != null
                left?.let { told(it.copy(paused = true)) }
                sounds = false
            }
        }
    }

    /** The app starts: [on] as the user has the switch. Before the web player, which then need not connect. */
    fun begin(on: Boolean) {
        if (on) { use = soloist; web.rest() }
        soloist.load(on) { settle() }
    }

    /** The user moved the switch. */
    fun turn(on: Boolean) = soloist.turn(on)

    /** The account is signed in now, perhaps another one. */
    fun signedIn() {
        soloist.tryAgain()
        forget()
        if (soloist.hope) { use = soloist; web.rest() } else { use = web; web.connect() }
    }

    fun signOut() {
        soloist.follow()
        forget()
        use = web
        web.signOut()
    }

    private fun forget() { known = null; anew = false; rested = false; going = false; sounds = false; leaving = null }

    /** One of this app's own devices, whichever is in use. */
    override fun owns(id: String) = id == web.deviceId || id == soloist.deviceId || id == known

    /** The song that stopped with its player stands where it is, until the user wants it to go on; false: none was to go on. */
    fun stand(): Boolean = going.also { going = false }

    // ---- which one

    /** The one that is to play is the one in use, if that is possible now. [asked]: a song is about to be asked for. */
    private fun settle(asked: Boolean = false) {
        val to = if (soloist.ready || hifi && soloist.hope && (soloist.renewing || !(asked && anew))) soloist else web
        if (to === use) return
        if (sounds && !asked) return
        change(to)
        if (!to.ready) return
        if (asked) { known = to.deviceId; anew = false } else arrived()
    }

    private fun change(to: InAppDevice) {
        val from = use
        known = from.deviceId ?: known
        anew = known != null
        rested = false
        leaving = from.takeIf { sounds }
        sounds = false
        use = to
        if (to === soloist) later(LEAVE_MS, ::leave) else if (web.resting || !web.ready) { askedAt = now(); web.connect() }
    }

    /** The web player is not needed any more. */
    private fun leave() { if (hifi) { leaving = null; if (!web.resting) web.rest() } }

    /** The one in use is there. */
    private fun arrived() {
        val id = use.deviceId ?: return
        val from = known
        val (moved, on) = (anew || rested) to going
        known = id; anew = false; rested = false; going = false
        if (from != null && moved) listener.onMoved(from, id, on) else listener.onReady(id)
    }

    private fun told(s: SdkState) {
        sounds = !s.paused
        if (sounds) { going = false; if (leaving != null) { leaving = null; later(AFTER_MS, ::leave) } } else quiet()
        listener.onState(s)
    }

    private fun gone() { sounds = false; quiet(); listener.onNoState() }

    /** Nothing plays: when it stays so for a moment, the one that is to play from now on takes over. */
    private fun quiet() = later(QUIET_MS) { if (!sounds) settle() }

    private fun now() = System.nanoTime() / 1_000_000

    // ---- what Spotify's rules ask of it

    override val connectName: String get() = use.connectName
    override val ready: Boolean get() = use.ready
    override val deviceId: String? get() = use.deviceId ?: known
    override val failed: Boolean get() = use.failed
    override val running: Boolean get() = use.running
    override val lastError: String? get() = use.lastError

    /** The app's own level over the fades, 0–1. */
    fun setLevel(k: Float) { web.setLevel(k); soloist.setLevel(k) }

    /** The user wants sound: from here on it is their own play, not one that goes on by itself. */
    override fun wake() {
        wakes()
        if (rested) askedAt = now()
        going = false
        if (sounds || hifi && !use.ready && anew) settle(asked = true)
        use.wake()
    }

    override fun restart() {
        // (it was only at rest, and is on its way)
        if (hifi && rested && soloist.hope && now() - askedAt <= CONNECT_MS) return
        if (hifi) { soloist.restart(); if (hifi) change(web) } else if (!web.connecting || now() - askedAt > CONNECT_MS) web.restart()
    }

    override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) {
        val from = leaving ?: return use.switchTrack(playingHere, currentId, send)
        // (the song goes out where it plays, and the new one begins here)
        from.switchTrack(true, currentId) { use.switchTrack(false, "", send) }
    }

    override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) = use.togglePlay(wasPlaying, fadeMs)
    override fun next() = use.next()
    override fun previous() = use.previous()
    override fun seek(ms: Long) = use.seek(ms)
    override fun fade(to: Float, ms: Int, tag: String) = use.fade(to, ms, tag)
    override fun restoreVolume() = use.restoreVolume()
    override fun askState() = use.askState()
    override fun setShuffle(on: Boolean) = use.setShuffle(on)
    override fun setRepeat(mode: Int) = use.setRepeat(mode)
    override fun setVolume(percent: Int) = use.setVolume(percent).also { if (it) listener.onVolume() }
    override val volume: Int get() = use.volume

    override fun close() { soloist.close(); web.close() }

    private companion object {
        /** What the web player says of the account's sign-in, not of a song. */
        val SIGN_IN = setOf("token", "sign-in")
        /** So long without a sound is no gap between two songs. */
        const val QUIET_MS = 1_500L
        /** The web player goes this long after Soloist plays in its place, or at the latest after the change. */
        const val AFTER_MS = 500L
        const val LEAVE_MS = 12_000L
        /** A player that connects for longer than this is made anew when asked. */
        const val CONNECT_MS = 8_000L
    }
}
