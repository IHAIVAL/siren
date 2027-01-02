package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import com.oneuibook.siren.next.ci.Ci
import com.oneuibook.siren.next.core.ffi.Heard
import com.oneuibook.siren.next.core.ffi.OwnerTook
import com.oneuibook.siren.next.core.ffi.OwnerWord
import com.oneuibook.siren.next.core.ffi.Page
import com.oneuibook.siren.next.core.ffi.PageState
import com.oneuibook.siren.next.core.ffi.PlayerAnswer
import com.oneuibook.siren.next.core.ffi.Press
import com.oneuibook.siren.next.core.ffi.Refusal
import com.oneuibook.siren.next.core.ffi.Repeat
import com.oneuibook.siren.next.core.ffi.Session
import com.oneuibook.siren.next.core.ffi.Setting
import com.oneuibook.siren.next.core.ffi.SpotifyPlayer
import com.oneuibook.siren.next.core.ffi.SpotifyShell
import com.oneuibook.siren.next.core.ffi.spotifyTarget
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.core
import com.oneuibook.siren.next.state.keep
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import com.oneuibook.siren.next.core.ffi.Device as CoreDevice
import com.oneuibook.siren.next.core.ffi.Problem as CoreProblem

/** The in-app Connect device as the controller sees it (SpotifyWebDevice on a phone, a fake in tests). */
interface InAppDevice {
    val ready: Boolean
    val deviceId: String?
    val failed: Boolean
    /** This app's own name on Spotify Connect, whichever of its players this is; "" before it has one. */
    val connectName: String get() = ""
    /** [id] is this device: one of this app's own players, whichever of them it is now. */
    fun owns(id: String): Boolean = id == deviceId
    /** Pause when [wasPlaying], else play (never a toggle: 2.0.1 b69 P1-3), with a fade of [fadeMs] (0: at once). */
    fun togglePlay(wasPlaying: Boolean, fadeMs: Int)
    fun next()
    fun previous()
    fun seek(ms: Long)
    fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit)
    /** The page's level from where it is to [to] over [ms] ([tag]: what the fade is for; crossfade "end" / "in"). */
    fun fade(to: Float, ms: Int, tag: String) {}
    /** The level back to full at once, silently (a song that stopped at the end of its fade). */
    fun restoreVolume() {}
    /** The user wants sound: start the device if it is not running or has failed (old Player.play did this). */
    fun wake() {}
    /** The device's page exists (it may not be ready yet); false when it could not be started at all. */
    val running: Boolean get() = true
    /** The device's last error, for the note when a play made no sound. */
    val lastError: String? get() = null
    /**
     * C3 (Prism SpotifyWeb.restartForStaleDevice): Spotify no longer knows this device's id: a new page, which registers
     * with a new id. [running] stays true meanwhile.
     */
    fun restart() {}
    /**
     * The page says its state once more, as it is now (the SDK's getCurrentState). 2.11.1: a song's reports can stop at
     * "playing 0.1s" while it plays on (siren-play's list.rs asks before taking it for stuck).
     */
    fun askState() {}
    /**
     * The player itself takes its shuffle, its repeat (0 off, 1 the place, 2 the song) and its volume on Spotify Connect (0–100). False: it
     * can't, now or ever, and Spotify's Web API is asked. From any thread, but for the volume.
     */
    fun setShuffle(on: Boolean): Boolean = false
    fun setRepeat(mode: Int): Boolean = false
    fun setVolume(percent: Int): Boolean = false
    /** That volume; -1: not known. */
    val volume: Int get() = -1
}

/**
 * Spotify playback (§4 Connect rules, as the old Player): the core decides (siren-play's spotify.rs, where the rules are
 * written down); this has the in-app device, the Web API's requests and the settings it asks for.
 */
class SpotifyPlayback(
    private val store: PlayerStore,
    private val api: SpotifyApi,
    private val prefs: SharedPreferences,
    private val device: InAppDevice,
    /** Runs network work off the main thread. */
    private val io: (() -> Unit) -> Unit,
    /** Runs [block] after [ms]. */
    private val later: (Long, () -> Unit) -> Unit,
    private val clock: () -> Long,
    inAppName: String = SpotifyWebDevice.NAME_PREFIX,
    /** The Spotify app's media session (none in the app since 12-05, see AppSession.kt): state and remote for a song on another device. */
    private val session: AppSession = AppSession.NONE,
) {
    companion object {
        /** Where a command goes: [reported] unless it is this phone's other Siren app and nothing plays, then [own]. */
        fun target(reported: Device?, own: String?, playing: Boolean, ownName: String): String? = spotifyTarget(reported?.core(), own, playing, ownName)

        /** A device list is taken to say what is there for this long ([lastDevices]). */
        const val LISTED_MS = 10 * 60_000L

        // [Problem.code] below 0 (siren-play's spotify.rs)
        /** Spotify took the play, the in-app device never started. */
        const val NO_SOUND = -2
        /** The other device that was playing is gone ([Problem.detail] its name; S2). */
        const val REMOTE_GONE = -3
        /** Playback could not be moved to the device picked ([Problem.detail] its name; N3). */
        const val TRANSFER_FAILED = -4
        /** Not a failure, a note: the in-app player is being started again (C3, Prism "플레이어 시작 중"). */
        const val STARTING = -5
        /** The longest time between two looks at another device's playback ([pollMs]); the wait when none is needed. */
        const val POLL_MAX_MS = 90_000L
    }

    /**
     * A play / pause / skip the user asked for went nowhere (b25, user "스트리밍 노래가 안나와": it failed silently):
     * [Problem.code] the API's answer, or 0 when no device could take it. The app shows it.
     */
    data class Problem(val code: Int, val detail: String = "", val message: String = "", val reason: String = "")
    @Volatile var onProblem: (Problem) -> Unit = {}

    /** A button for the song on this device, which is not this app's own player: another Siren of the user's whose player it is presses it itself (Siren 링크). */
    @Volatile var owner: (Device, Press) -> OwnerTook = { _, _ -> OwnerTook.NO_OWNER }
    /** What that Siren says it plays there; null: it is no Siren's, or not heard now. While it is, Spotify is not asked what plays. */
    @Volatile var said: (Device) -> OwnerWord? = { null }

    /** Another Siren said something of itself ([said]). */
    fun ownerSpoke() = player.ownerSpoke()

    /** The core's half ([com.oneuibook.siren.next.playback.PlayRouter] hands it to the players' brain). */
    internal val player = SpotifyPlayer(Phone(), store.core, inAppName)
    /** What to call when Spotify refuses a transfer, by its ticket. */
    private val refusals = ConcurrentHashMap<ULong, () -> Unit>()
    private val tickets = AtomicLong()

    /** How the last "no device" was handled (self-test): "listed", "restarted", "restarted+transfer", "none". */
    val lastRecovery: String get() = player.lastRecovery()

    /** The device Spotify last reported playing (null: no session anywhere, or not known yet). */
    val reportedDevice: Device? get() = player.reported()?.device()

    /**
     * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): the Connect device's volume, 0–100, as Spotify last said it or
     * as the bar last set it; -1: none (no remote device, or one that takes no volume).
     */
    val remoteVolume: Int get() = player.remoteVolume()

    /** Sets the Connect device's volume to [pct]: now and then while the bar is dragged ([done] false), always when it is let go. */
    fun setRemoteVolume(pct: Int, done: Boolean) = player.setRemoteVolume(pct, done)

    /** When the in-app device first named the song it names now (clock ms). */
    val heardFrom: Long get() = player.heardFrom()

    /** How far the in-app device itself said song [trackId] got (0: not reported). */
    fun heardMs(trackId: String): Long = player.heardMs(trackId)

    /** This phone's own player plays song [trackId] and has said so since [since] (clock ms; 2.10.3, a handed-over song). */
    fun playsHere(trackId: String, since: Long): Boolean = player.playsHere(trackId, since)

    /**
     * 2.11.1 (user 12-15 "갑자기 소리 안나", toast "Cannot perform operation; no list was loaded."): the in-app device
     * lost the song it still shows playing: it is played on it again from where the bar is. False: nothing done.
     */
    fun relist(): Boolean = player.relist()

    /** 2.11.1: the in-app device, when it plays here, is asked where its song is now; the answer comes as a state. */
    fun askState() = player.askState()

    /**
     * Another source plays (on-device music): Spotify's reports are left alone and nothing is asked of it until a
     * Spotify play is asked for (old Player.refresh / apply: `if (local()) return`).
     */
    val yielded: Boolean get() = player.yielded()

    /** The on-device player starts: Spotify pauses if it is the one playing (two engines never play together), and yields. */
    fun yieldToOther() = player.yieldToOther()

    /**
     * 2.11.0: this phone's own player stops if it plays (another Siren has the song now, or this device became a remote);
     * nothing is asked of Spotify, which would stop the account's playback where it plays now.
     */
    fun pauseOwn() = player.pauseOwn()

    /** 2.11.0: just after [pauseOwn] the player may refuse that pause (the playback is already elsewhere): its error is not said. */
    fun quietErrors(): Boolean = player.quietErrors()

    /** The in-app player's own volume on Spotify Connect, 0–100; -1: not known. */
    val ownVolume: Int get() = device.volume

    /** This phone on Spotify Connect: its id and name there, whether it can be played on, and whether [id] is it too. */
    val ownId: String? get() = device.deviceId
    val ownReady: Boolean get() = device.ready
    val ownName: String get() = device.connectName
    fun owns(id: String): Boolean = device.owns(id)

    /** The in-app device is the one playing. */
    val inAppActive: Boolean get() = player.inAppActive()

    /** How long until the next `/me/player` while the player is on screen (0: none needed, the in-app device reports). */
    fun pollMs(): Long = player.pollMs()

    /** [pollMs] for the app off screen ([AwayFollow], 2.8.7): only while another device plays what this phone sent to it. */
    fun awayPollMs(): Long = player.awayPollMs()

    /**
     * b83 item 11: this run of the app sent the playback to another device (a transfer or a play there), so its media
     * session follows that device's songs (SessionGate); false when it only found another device playing.
     */
    var sentAway: Boolean
        get() = player.sentAway()
        set(v) = player.setSentAway(v)

    /** The Spotify app's session changed: [songChanged], or only its place and whether it plays. */
    fun onAppSession(songChanged: Boolean) = player.sessionChanged(songChanged)

    /** Asks `/me/player`, at most every 4 s unless [force]. */
    fun refresh(force: Boolean = false) = player.refresh(force)

    /** For who looks now and then at what plays elsewhere: as the Siren there says ([said]), else [refresh]. */
    fun look(force: Boolean = false) = player.look(force)

    /** The in-app player refused the shuffle, or else the repeat, it had taken: Spotify is asked for it. */
    fun optionRefused(shuffle: Boolean) = player.optionRefused(shuffle)

    /** A `/me/player` answer asked at [requestedAt]. */
    fun applyApi(o: JSONObject, requestedAt: Long) = player.answer(SpotifyMapping.fromPlayer(o)?.core(), requestedAt)

    /** The app came on screen (API_MIN_PLAN C8). */
    fun onForeground() = player.foreground()

    /** Item 25 O2: the player was opened or expanded while a song plays elsewhere: another device that took it is named. */
    fun onPlayerShown() = player.shown()

    /** N1: the page reported no state (the SDK does this when playback is no longer on this device). */
    fun onSdkLost() = player.pageLost()

    /** A state from the in-app device. */
    fun onSdkState(s: SdkState) = player.pageState(PageState(s.paused, s.positionMs, s.durationMs, s.trackId, s.trackUri, SpotifyMapping.trackOf(s)?.core(),
        s.shuffle, s.repeatMode, s.contextUri))

    /** The in-app device registered: it takes the session only when nothing plays or waits anywhere (12-03). */
    fun onDeviceReady(id: String) = player.pageReady(id)

    fun toggle() = player.toggle()

    /** The in-app player pauses at once, without the soft fade (3.8.1: headphones out, the fade would come from the speaker). */
    fun pauseHere() = player.pauseHere()

    fun next() = player.next()
    /** ⏮: past 3 s from the start of the song, else the song before. */
    fun previous() = player.previous()
    fun seek(ms: Long) = player.seek(ms)
    fun toggleShuffle() = player.toggleShuffle()

    /** Off → all → one → off; the mode it went to. */
    fun cycleRepeat(): RepeatMode = RepeatMode.entries[player.cycleRepeat().ordinal]

    /**
     * Plays [contextUri] from [offsetUri]; if Spotify refuses the context, the [fallbackUris] list from [fallbackIndex].
     * [positionMs]: where in the song it starts. [here]: on this phone's own player, whatever plays elsewhere (2.10.3: a
     * song handed over from another Siren).
     */
    fun playContext(contextUri: String, offsetUri: String? = null, fallbackUris: List<String> = emptyList(), fallbackIndex: Int = 0,
                    positionMs: Long = 0, here: Boolean = false) = player.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex, positionMs, here)

    /** [positionMs], [here]: as [playContext]. */
    fun playUris(uris: List<String>, index: Int, positionMs: Long = 0, here: Boolean = false) = player.playUris(uris, index, positionMs, here)

    /**
     * 2.10.3: the next play goes to this phone's own player like [playContext]'s `here`: a shared playlist handed over from
     * another Siren, whose first song may be a Spotify one.
     */
    fun playNextHere() = player.playNextHere()

    @Volatile private var listed: List<Device> = emptyList()
    @Volatile private var listedAt = 0L
    /** The Connect list as last asked for ([devices]), while it is no older than [LISTED_MS]: nothing is asked for it. */
    val lastDevices: List<Device> get() = if (android.os.SystemClock.elapsedRealtime() - listedAt < LISTED_MS) listed else emptyList()

    /** The Connect list for the picker (official Spotify app on phones and tablets hidden). */
    fun devices(done: (List<Device>) -> Unit, failed: (ApiError) -> Unit) = io {
        try {
            val all = SpotifyMapping.devices(api.call("GET", "/me/player/devices"))
            onDeviceList(all)
            val seen = SpotifyMapping.visibleDevices(all, device.deviceId, device.connectName)
            listed = seen; listedAt = android.os.SystemClock.elapsedRealtime()
            done(seen)
        } catch (e: ApiError) {
            failed(e)
        }
    }

    /** 2.0.0 item 25 O1: a device list names another active device than the player shows: it is taken at once. */
    fun onDeviceList(all: List<Device>) = player.deviceList(all.map { it.core() })

    /** The user picked this phone in the output picker: playback comes to the in-app device (once it is there). */
    fun takeHere(play: Boolean = store.value.playback.playing) = player.takeHere(play)

    /** 2.10.5: the in-app device refused a command ([PlayReasons.Kind.REFUSED]). True: it was a seek, sent again; nothing is said. */
    fun retryRefusedSeek(): Boolean = player.retryRefusedSeek()

    /**
     * The user picked [d]: playback moves there. [play]: whether it plays there (default: as the player shows now).
     * [refused] (2.10.3, Siren 링크): called instead of the "couldn't move" note when Spotify refuses the request at once,
     * so the caller can hand over another way.
     */
    fun transfer(d: Device, play: Boolean = store.value.playback.playing, refused: (() -> Unit)? = null) =
        player.transfer(d.core(), play, refused?.let { f -> tickets.incrementAndGet().toULong().also { refusals[it] = f } })

    /** Starts the end's fade near the song's end (crossfade on the in-app player). */
    fun endFadeTick() = player.endFadeTick()

    /** What the core asks of this phone. */
    private inner class Phone : SpotifyShell {
        override fun text(name: String): String? = prefs.getString(name, null)
        override fun flag(name: String, or: Boolean) = prefs.getBoolean(name, or)
        override fun number(name: String, or: Int) = prefs.getInt(name, or)
        override fun long(name: String, or: Long) = prefs.getLong(name, or)
        override fun keep(settings: List<Setting>) = prefs.keep(settings)

        override fun clock() = this@SpotifyPlayback.clock()
        override fun work(token: ULong) = io { player.run(token) }
        override fun later(ms: Long, token: ULong) = this@SpotifyPlayback.later(ms) { player.run(token) }

        override fun player(episodes: Boolean): PlayerAnswer? =
            runCatching { api.call("GET", if (episodes) "/me/player?additional_types=track,episode" else "/me/player") }.getOrNull()
                ?.let { PlayerAnswer(SpotifyMapping.fromPlayer(it)?.core()) }
        override fun devices(): List<CoreDevice> =
            runCatching { SpotifyMapping.devices(api.call("GET", "/me/player/devices")) }.getOrDefault(emptyList()).map { it.core() }
        override fun send(method: String, path: String, body: String?): Refusal? = try {
            api.call(method, path, body); null
        } catch (e: ApiError) { Refusal(e.code, e.message.orEmpty(), e.reason, false) } catch (e: Exception) { Refusal(-1, "", e.javaClass.simpleName, true) }

        override fun page() = Page(device.ready, device.deviceId, device.failed, device.running)
        override fun pageError() = device.lastError.orEmpty()
        override fun ownName() = device.connectName
        override fun pageToggle(was: Boolean, fade: Int) = device.togglePlay(was, fade)
        override fun pageNext() = device.next()
        override fun pagePrevious() = device.previous()
        override fun pageSeek(ms: Long) = device.seek(ms)
        override fun pageShuffle(on: Boolean) = device.setShuffle(on)
        override fun pageRepeat(mode: Repeat) = device.setRepeat(mode.ordinal)
        override fun pageVolume(pct: Int) = device.setVolume(pct)
        override fun pageSwitch(playing: Boolean, id: String, token: ULong) = device.switchTrack(playing, id) { player.run(token) }
        override fun pageFade(to: Float, ms: Int, tag: String) = device.fade(to, ms, tag)
        override fun pageFullLevel() = device.restoreVolume()
        override fun pageWake() = device.wake()
        override fun pageRestart() = device.restart()
        override fun pageAsk() = device.askState()

        override fun session() = Session(session.live, session.title, session.playing, session.position())
        override fun sessionPress(what: Press) = when (what) {
            Press.Play -> session.play()
            Press.Pause -> session.pause()
            Press.Next -> session.next()
            Press.Previous -> session.previous()
            is Press.Seek -> session.seek(what.v1)
            is Press.Shuffle, is Press.Repeat, is Press.Volume -> false
        }
        override fun ownerPress(on: CoreDevice, what: Press) = owner(on.device(), what)
        override fun ownerSays(on: CoreDevice) = said(on.device())

        override fun say(p: CoreProblem) = onProblem(Problem(p.code, p.detail, p.message, p.reason))
        override fun refused(ticket: ULong) { refusals.remove(ticket)?.invoke() }
        override fun log(line: String) = EventLogs.connect.add(line)
        override fun note(line: String) = Ci.note(line)
        override fun trace(who: String, playing: Boolean?, positionMs: Long?, outcome: String) = InAppTrace.answer(who, playing, positionMs, outcome)
    }
}

private fun CoreDevice.device() = Device(id, name, kind, active, restricted, volume)

private fun SpotifySnapshot.core() = Heard(track?.core(), playing, positionMs, shuffle, Repeat.entries[repeat.ordinal], contextUri, device?.core())
