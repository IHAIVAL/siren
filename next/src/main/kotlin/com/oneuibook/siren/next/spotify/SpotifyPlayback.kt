package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** The in-app Connect device as the controller sees it (SpotifyWebDevice on a phone, a fake in tests). */
interface InAppDevice {
    val ready: Boolean
    val deviceId: String?
    val failed: Boolean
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
     * "playing 0.1s" while it plays on ([com.oneuibook.siren.next.ytm.ListFallback] asks before taking it for stuck).
     */
    fun askState() {}
}

/**
 * Spotify playback (§4 Connect rules, as the old Player): the in-app device is driven directly when it plays; any other
 * device through the Web API. Rules carried over:
 *  - playback never moves to another device unless the user picks one ([transfer]); a command names the device Spotify
 *    reports playing, never this app's own device while the session is elsewhere (12-03 "폰 ↔ 탭" bug);
 *  - the in-app device takes a session only when there is none anywhere ([onDeviceReady]);
 *  - `/me/player` is asked at most every 4 s, answers older than the last command are dropped, and right after ⏭/⏮ on a
 *    remote device an answer still naming the song left is ignored for a moment;
 *  - the user's repeat choice is put back when Spotify drops it, at most twice per song.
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
    private val inAppName: String = SpotifyWebDevice.NAME_PREFIX,
    /** The Spotify app's media session (none in the app since 12-05, see AppSession.kt): state and remote for a song on another device. */
    private val session: AppSession = AppSession.NONE,
) {
    companion object {
        /** [targetDeviceId]'s rule: [reported] unless it is this phone's other Siren app and nothing plays, then [own]. */
        fun target(reported: Device?, own: String?, playing: Boolean, ownName: String): String? {
            val r = reported ?: return own
            if (own != null && !playing && DeviceNames.isSibling(r.id, r.name, own, ownName)) return own
            return r.id
        }
        const val REFRESH_MIN_MS = 4000L
        const val SKIP_GUARD_MS = 4000L
        /** C11: after ⏭/⏮ on another device, `/me/player` once this much later. */
        const val SKIP_CHECK_MS = 1500L
        const val READY_WAIT_MS = 8000L
        /** A play sent to the in-app device that has not started sounding by then is reported. */
        const val SOUND_WAIT_MS = 6000L
        /** [Problem.code]: Spotify took the play, the in-app device never started. */
        const val NO_SOUND = -2
        /** [Problem.code]: the other device that was playing is gone ([Problem.detail] its name; S2). */
        const val REMOTE_GONE = -3
        /** [Problem.code]: not a failure, a note: the in-app player is being started again (C3, Prism "플레이어 시작 중"). */
        const val STARTING = -5
        /** C3: after a transfer to the new in-app device, the play is sent again this much later (Prism). */
        const val RETRY_AFTER_TRANSFER_MS = 350L
        /** N1: a command to the in-app device with no state back by then asks `/me/player`. */
        const val STATE_WAIT_MS = 1500L
        /** [Problem.code]: playback could not be moved to the device picked ([Problem.detail] its name; N3). */
        const val TRANSFER_FAILED = -4
        /**
         * N3: answers naming another device than the one picked are ignored this long; then the real state is shown.
         * 2.0.0 item 24 E2 (user "PC 스포티파이는 연결이 되서 넘겨주다가 갑자기 사용불가라 나옴"): 8 s was too short for a
         * resting PC app; 15 s, asked at 1.5, 4, 8 and 15 s.
         */
        const val TRANSFER_CONFIRM_MS = 15_000L
        /** b83 item 10: after a playing transfer is found there not playing yet, asked again this long after (at most 3). */
        val WAKE_CHECKS_MS = longArrayOf(2_000L, 5_000L, 10_000L)
        /** Item 24 E2: a transfer said to have failed is looked for once more this long after it was asked; there: taken silently. */
        const val TRANSFER_LATE_MS = 30_000L
        /**
         * `/me/player` while a song plays elsewhere and the app is on screen: just after the shown song should end (the
         * next one is known at once), never more than 90 s apart (b19 review, user "API로 재생 확인이면 소모량"); every
         * 3 min while the app session follows it; none while the in-app device plays.
         */
        const val POLL_MAX_MS = 90_000L
        /** How long after the song's expected end the player is asked. */
        const val POLL_END_MARGIN_MS = 1_500L
        const val POLL_SESSION_MS = 180_000L
        /**
         * API_MIN_PLAN C8: coming on screen asks nothing while the in-app device plays here and said something this
         * recently (it says when playback leaves it, onSdkLost).
         */
        const val FOREGROUND_FRESH_MS = 5 * 60_000L
        /** C8: the in-app device registering uses a `/me/player` answer this recent instead of asking again. */
        const val ANSWER_REUSE_MS = 15_000L
        /** C7: a reported position this close to the player's own clock keeps the clock (Prism 1.2 s). */
        const val SMOOTH_MS = 1200L
        /** b67 C4: a longer wait than this (a queue before the request) is not taken as the way there and back. */
        const val TRIP_MAX_MS = 3000L
        /** Item 23 A2: a new play for another device trusts a `/me/player` answer this recent; an older one is checked first. */
        const val REMOTE_FRESH_MS = 10_000L
        /** Item 23 A3: a play sent to another device is looked for there this long after, and once more at the second. */
        const val REMOTE_CHECK_MS = 1500L
        const val REMOTE_LAST_CHECK_MS = 4000L
        /** After ⏭/⏮ through the session: if by then it names another song than the one shown, ask once (old rule). */
        const val SESSION_SKIP_CHECK_MS = 2500L
        /** The crossfade's check while the in-app player plays (old FadeTicker). */
        const val TICK_MS = 250L
        /** 2.10.3: a pause from this phone's player this long after any command here is not this app's own. */
        const val OWN_PAUSE_MS = 3_000L
        /** 2.10.3: how long [playNextHere] holds for the play it is meant for. */
        const val HERE_NEXT_MS = 10_000L
        /** 2.10.5: a refused seek this recent is sent again ([retryRefusedSeek]), this much later. */
        const val SEEK_RETRY_WINDOW_MS = 3_000L
        const val SEEK_RETRY_MS = 1_000L
        /** 3.6.4: the volume bar's requests while it is dragged, at most this often. */
        const val VOLUME_SEND_MS = 150L
        /** 2.11.1: [relist] at most this often. */
        const val RELIST_MS = 20_000L
        /** 2.11.0: how long the player's errors after [pauseOwn] are not said. */
        const val QUIET_MS = 4_000L
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    }

    /**
     * A play / pause / skip the user asked for went nowhere (b25, user "스트리밍 노래가 안나와": it failed silently):
     * [Problem.code] the API's answer, or 0 when no device could take it. The app shows it.
     */
    data class Problem(val code: Int, val detail: String = "", val message: String = "", val reason: String = "")

    /** Item 24: Spotify's reasons for a state it already has (a pause of a paused song): no failure, nothing said. */
    private fun alreadyThere(reason: String) = reason in setOf("ALREADY_PAUSED", "NOT_PAUSED", "ALREADY_PLAYING")
    @Volatile var onProblem: (Problem) -> Unit = {}

    /** How the last "no device" was handled (self-test): "listed", "restarted", "restarted+transfer", "none". */
    @Volatile var lastRecovery: String = "-"
        private set

    /** The device Spotify last reported playing (null: no session anywhere, or not known yet). */
    @Volatile var reportedDevice: Device? = null
        private set
    @Volatile private var lastRefresh = Long.MIN_VALUE / 2

    /**
     * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): the Connect device's volume, 0–100, as Spotify last said it or
     * as the bar last set it; -1: none (no remote device, or one that takes no volume).
     */
    val remoteVolume: Int get() = reportedDevice?.takeIf { it.id != device.deviceId && !it.restricted }?.volume ?: -1
    @Volatile private var volumeSentAt = Long.MIN_VALUE / 2

    /**
     * Sets the Connect device's volume to [pct]: while the bar is dragged ([done] false) at most every
     * [VOLUME_SEND_MS], always when it is let go (old Player.setVolume01).
     */
    fun setRemoteVolume(pct: Int, done: Boolean) {
        val d = reportedDevice?.takeIf { it.id != device.deviceId && !it.restricted } ?: return
        val v = pct.coerceIn(0, 100)
        reportedDevice = d.copy(volume = v)
        val now = clock()
        if (!done && now - volumeSentAt < VOLUME_SEND_MS) return
        volumeSentAt = now
        io { send("PUT", "/me/player/volume?volume_percent=$v&device_id=${enc(d.id)}", null) }
    }
    @Volatile private var lastCommand = Long.MIN_VALUE / 2
    private var skipFrom: String? = null
    /** C11: checks left after a skip on another device whose answer still names the song left. */
    @Volatile private var skipRecheck = 0
    private var skipUntil = 0L
    private var repeatFixTrack: String? = null
    private var repeatFixes = 0
    /** The song the in-app device last named and the furthest place it reported in it (폴백 모드's watch). */
    @Volatile private var heard: Pair<String, Long> = "" to 0L

    /** When the in-app device first named the song it names now (clock ms). */
    @Volatile var heardFrom = Long.MIN_VALUE / 2
        private set

    /** How far the in-app device itself said song [trackId] got (0: not reported). */
    fun heardMs(trackId: String): Long = heard.takeIf { it.first == trackId }?.second ?: 0L

    /**
     * 2.11.1 (user 12-15 "갑자기 소리 안나", toast "Cannot perform operation; no list was loaded."): the in-app device
     * lost the song it played (its connection dropped, as when the phone leaves the Wi-Fi) while the player still shows
     * it playing here. The song is played on it again from where the bar is, in its playlist or album when it has one.
     * At most once in [RELIST_MS]; false: nothing done (not a Spotify song playing here, or tried a moment ago).
     */
    fun relist(): Boolean {
        val st = store.value
        val t = st.track ?: return false
        val now = clock()
        if (t.id.source != com.oneuibook.siren.next.state.Source.SPOTIFY || !st.playback.playing || !inAppActive) return false
        if (now - relistAt < RELIST_MS) return false
        relistAt = now
        val uri = "spotify:track:" + t.id.local
        val pos = st.playback.positionAt(now).coerceAtLeast(0)
        val ctx = st.context.uri?.takeIf { it.startsWith("spotify:playlist:") || it.startsWith("spotify:album:") }
        if (ctx != null) playContext(ctx, uri, listOf(uri), 0, pos, here = true) else playUris(listOf(uri), 0, pos, here = true)
        return true
    }
    @Volatile private var relistAt = Long.MIN_VALUE / 2

    /** 2.11.1: the in-app device, when it plays here, is asked where its song is now; the answer comes as a state. */
    fun askState() { if (device.ready) device.askState() }

    /** When the in-app device last said it plays; and which play the "no sound" check belongs to. */
    @Volatile private var soundAt = Long.MIN_VALUE / 2
    /**
     * 2.10.5: when the in-app device last said its song moved on from one playing state to the next (clock ms). Its first
     * states of a new play say "playing 0.0s" while the song still loads, and a seek sent then is refused ("The operation
     * is not allowed", user 12-14 "이거 뜨면서 처음으로 돌아감").
     */
    @Volatile private var movedAt = Long.MIN_VALUE / 2
    private var lastSdk: Triple<String, Long, Boolean>? = null
    /** 2.10.5: the last seek on the in-app device (place, clock ms), sent again once if the device refused it. */
    private var lastSeek: Pair<Long, Long>? = null
    @Volatile private var playSeq = 0
    /** Fade on play / pause (ms; Settings > 재생 > 일시정지·재생 페이드, old LocalMusic.PAUSE_FADE_MS). */
    val pauseFadeMs: Int get() = com.oneuibook.siren.next.local.LocalSound.pauseFadeMs(prefs)
    /** Crossfade on the in-app player: the song fading out at its end (null: none). */
    private var endFadeId: String? = null
    private var ticking = false

    val wantedRepeat: RepeatMode get() = SpotifyMapping.repeatOf(prefs.getString("repeat", "off"))

    /**
     * Another source plays (on-device music): Spotify's reports are left alone and nothing is asked of it until a
     * Spotify play is asked for (old Player.refresh / apply: `if (local()) return`).
     */
    @Volatile var yielded = false
        private set

    /** The on-device player starts: Spotify pauses if it is the one playing (two engines never play together), and yields. */
    fun yieldToOther() {
        val st = store.value
        if (!yielded && st.playback.playing && st.track?.id?.source == com.oneuibook.siren.next.state.Source.SPOTIFY) {
            lastCommand = clock()
            if (inAppActive) device.togglePlay(true, 0)
            else if (!(sessionCtl() && session.pause())) command("PUT", "/me/player/pause", user = false)
        }
        yielded = true
    }

    /**
     * 2.11.0: this phone's own player stops if it plays (another Siren has the song now, or this device became a remote);
     * nothing is asked of Spotify, which would stop the account's playback where it plays now.
     */
    fun pauseOwn() {
        if (!device.ready) return
        quietUntil = clock() + QUIET_MS
        val last = lastSdk ?: return
        if (last.third) return
        lastCommand = clock()
        device.togglePlay(true, 0)
        store.update { if (inAppActive) it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(clock()), reportedAtMs = clock())) else it }
    }

    @Volatile private var quietUntil = Long.MIN_VALUE / 2
    /**
     * 2.11.0: just after [pauseOwn] the player may refuse that pause (the account's playback is already elsewhere): its
     * error is not said.
     */
    fun quietErrors(): Boolean = clock() < quietUntil

    /** The in-app device is the one playing. */
    val inAppActive: Boolean get() = device.ready && reportedDevice?.id == device.deviceId

    /** The Spotify app's session names the song shown and the sound is not ours: it takes ⏯ ⏭ ⏮ and seeking. */
    private fun sessionCtl(): Boolean = !inAppActive && session.names(store.value.track?.title)

    /** How long until the next `/me/player` while the player is on screen (0: none needed, the in-app device reports). */
    fun pollMs(): Long = when {
        inAppActive -> 0L
        sessionCtl() -> POLL_SESSION_MS
        else -> {
            val p = store.value.playback
            if (!p.playing || p.durationMs <= 0) POLL_MAX_MS
            else ((p.durationMs - p.positionAt(clock())) / p.speed.coerceAtLeast(0.1f) + POLL_END_MARGIN_MS).toLong()
                .coerceIn(REFRESH_MIN_MS, POLL_MAX_MS)
        }
    }

    /**
     * [pollMs] for the app off screen ([AwayFollow], 2.8.7): only while another device plays what this phone sent to it
     * ([sentAway]), the case the media session is kept for (SessionGate); 0 otherwise.
     */
    fun awayPollMs(): Long {
        val st = store.value
        return if (yielded || !sentAway || !st.output.remote || st.track == null) 0L else pollMs()
    }

    /**
     * The Spotify app's session changed: a new song is asked for once (its id, device and context); otherwise its play
     * state and position are taken as the shown song's, with no request.
     */
    fun onAppSession(songChanged: Boolean) {
        if (inAppActive || yielded) return
        if (songChanged) { if (session.live) refresh(force = true); return }
        if (!session.names(store.value.track?.title)) return
        val pos = session.position()
        val now = clock()
        store.update { it.copy(playback = it.playback.copy(playing = session.playing, positionMs = if (pos >= 0) pos else it.playback.positionAt(now), reportedAtMs = now)) }
    }

    /**
     * Where a command goes: the device Spotify reports; the in-app one only when none is known, or when the one reported is
     * the other Siren app on this phone and it is not playing (b84, user 12-12 "테스트앱 쓸때 자꾸 본앱 잡혀서": a play in
     * one app went to the other's player, called the same, last active on Spotify). While that one plays, it is where the
     * sound is: commands go to it, nothing is moved.
     */
    fun targetDeviceId(): String? = target(reportedDevice, device.deviceId?.takeIf { device.ready }, store.value.playback.playing, ownName())

    /** This app's own Connect name (the in-app player's), "" before its page is made. */
    private fun ownName(): String = (device as? SpotifyWebDevice)?.connectName ?: ""

    // ---- state in ----

    fun refresh(force: Boolean = false) {
        if (yielded) return
        val now = clock()
        if (!force && now - lastRefresh < REFRESH_MIN_MS) return
        lastRefresh = now
        io {
            val o = runCatching { api.call("GET", "/me/player?additional_types=track,episode") }.getOrNull() ?: return@io
            answeredAt = clock()
            applyApi(o, now)
        }
    }

    /** When `/me/player` last answered (C8). */
    @Volatile private var answeredAt = Long.MIN_VALUE / 2

    /**
     * The app came on screen (API_MIN_PLAN C8): `/me/player`, unless the in-app device plays here and its last state is
     * recent (it says itself when playback leaves it).
     */
    fun onForeground() {
        if (inAppActive && !device.failed && clock() - sdkAt < FOREGROUND_FRESH_MS) return
        refresh(force = true)
    }

    private var refreshQueued = false

    /** `/me/player` now, or once the 4 s limit allows it (asked at most once meanwhile). */
    private fun refreshSoon() {
        val wait = lastRefresh + REFRESH_MIN_MS - clock()
        if (wait <= 0) { refresh(); return }
        if (refreshQueued) return
        refreshQueued = true
        later(wait) { refreshQueued = false; refresh() }
    }

    /** A `/me/player` answer asked at [requestedAt]. */
    fun applyApi(o: JSONObject, requestedAt: Long) {
        if (yielded || requestedAt < lastCommand) { trace(SpotifyMapping.fromPlayer(o), if (yielded) "ignored (yielded)" else "ignored (older than a command)"); return }
        val snap = SpotifyMapping.fromPlayer(o)
        val moving = transferTo
        if (moving != null) {
            when {
                snap?.device?.id == moving.id -> {
                    transferTo = null
                    // (b83 item 10: a playing transfer found there but "not playing" yet, its player about to start:
                    // asked again at 2, 5 and 10 s until it says playing, not left paused till the 90 s check)
                    if (transferPlay && !snap.playing) {
                        waking = moving
                        for (ms in WAKE_CHECKS_MS) later(ms) { if (waking === moving) refresh(force = true) }
                    }
                }
                // (Spotify still names the device left: not moved yet)
                requestedAt < transferUntil -> { trace(snap, "ignored (transfer)"); return }
                else -> { transferTo = null; lateTransfer = moving; say(Problem(TRANSFER_FAILED, moving.name)) }
            }
        }
        waking?.let { w -> if (snap?.device?.id != w.id || snap.playing) waking = null }
        com.oneuibook.siren.next.ci.Ci.note("api answer playing=${snap?.playing} device=${snap?.device?.id}")
        logAnswer(snap)
        if (snap == null) {
            trace(null, "no session: paused")
            reportedDevice = null
            store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(clock()), reportedAtMs = clock())) }
            return
        }
        val id = snap.track?.id?.local
        if (id != null && skipFrom != null) {
            if (id == skipFrom && clock() < skipUntil) {
                trace(snap, "ignored (song skipped from)")
                if (skipRecheck > 0) { skipRecheck--; later(SKIP_CHECK_MS) { refresh(force = true) } }
                return
            }
            skipFrom = null
        }
        // (b67 C4: the answer stood where it says about half way between asking and hearing back)
        val heard = clock()
        val trip = heard - requestedAt
        trace(snap, "merged")
        merge(snap, smooth = true, at = if (trip in 0L..TRIP_MAX_MS) requestedAt + trip / 2 else heard)
    }

    /** 2.0.1 b69 P1: a `/me/player` answer and what was done with it, for the self test's in-app player line. */
    private fun trace(snap: SpotifySnapshot?, outcome: String) {
        val d = snap?.device
        val who = if (d == null) "no session" else if (d.id == device.deviceId) "this phone" else com.oneuibook.siren.next.playback.EventLogs.device(d.type, d.id)
        InAppTrace.answer(who, snap?.playing, snap?.positionMs, outcome)
    }

    /** Item 24 E1: the last answer logged (device and play state); an answer that changed neither is not logged again. */
    @Volatile private var lastLogged = ""
    private fun logAnswer(snap: SpotifySnapshot?) {
        val d = snap?.device
        val line = "answer " + (if (d == null) "no session" else (if (d.id == device.deviceId) "this phone" else com.oneuibook.siren.next.playback.EventLogs.device(d.type, d.id)) + " playing=" + snap.playing)
        if (line != lastLogged) { lastLogged = line; com.oneuibook.siren.next.playback.EventLogs.connect.add(line) }
    }

    /** The user is told [p] (item 24 E1: logged too). */
    private fun say(p: Problem) {
        com.oneuibook.siren.next.playback.EventLogs.connect.add("note " + p.code + (if (p.reason.isNotEmpty() || (p.code > 0 && p.detail.isNotEmpty())) " " + p.reason.ifEmpty { p.detail } else ""))
        onProblem(p)
    }

    /** When the in-app device last sent any state (N1). */
    @Volatile private var sdkAt = Long.MIN_VALUE / 2

    /**
     * N1 (a): the page reported no state (the SDK does this when playback is no longer on this device, e.g. taken by the
     * PC's Spotify): `/me/player` once, so the player names where it went. Not in the SDK's documentation: checked on a
     * phone; (b) stands in if it never comes (API_MIN_PLAN C7: the 90 s check that also stood in is gone).
     */
    fun onSdkLost() {
        if (yielded || !inAppActive) return
        refresh(force = true)
    }

    /**
     * N1 (b): a ⏯ ⏭ ⏮ or seek sent to the in-app device must bring a state back; if none came in 1.5 s, playback may have
     * left this device without a word: `/me/player` once. (Next asked nothing while the in-app device played, so the
     * player stayed on "이 휴대폰, 일시정지" and ▶ did nothing.)
     */
    private fun expectState() {
        val at = clock()
        later(STATE_WAIT_MS) { if (sdkAt <= at && inAppActive && !yielded) refresh(force = true) }
    }

    /** A state from the in-app device. */
    fun onSdkState(s: SdkState) {
        sdkAt = clock()
        val mine = device.deviceId ?: return
        endFadeIn(s)
        if (!s.paused) soundAt = clock()
        lastSdk?.let { (t, pos, paused) -> if (!s.paused && !paused && t == s.trackId && s.positionMs > pos) movedAt = clock() }
        lastSdk = Triple(s.trackId, s.positionMs, s.paused)
        if (heard.first != s.trackId) heardFrom = clock()
        heard = if (heard.first == s.trackId) s.trackId to maxOf(heard.second, s.positionMs) else s.trackId to s.positionMs
        if (yielded) return
        if (transferTo?.id == mine) transferTo = null
        if (reportedDevice != null && reportedDevice!!.id != mine) {
            // N2: another device was playing and this one now plays (the PC's Spotify picked "Siren Next"): Next ignored
            // these states and showed the old device for up to 90 s. `/me/player` once (the 4 s limit kept)
            if (!s.paused && transferTo == null) refreshSoon()
            return
        }
        if (repeatOneNet(s)) return
        // 2.10.3 (user 12-14 "이 기기가 한번 뜨면 안바뀌네"): playback taken by another device (another Siren picked over
        // the link, the PC) often comes as a plain "paused" from the page, not the empty state N1 waits for; and while
        // this phone's player plays nothing else asks. A pause nobody here asked for asks where it went (once).
        // (asked after the page's own state is in, so the answer is the last word)
        val unasked = s.paused && store.value.playback.playing && clock() - lastCommand > OWN_PAUSE_MS
        merge(SpotifyMapping.fromSdk(s, mine, inAppName))
        if (unasked) refreshSoon()
        if (!s.paused) ensureTicker()
    }

    // ---- crossfade on the in-app player (old SpotifyWeb F1): the SDK plays one song at a time, so the songs don't
    // overlap: the last seconds fade out and the next song fades in.

    /** A light tick (4 a second) while the in-app player plays (old FadeTicker). */
    private fun ensureTicker() {
        if (ticking) return
        ticking = true
        later(TICK_MS) { tick() }
    }

    private fun tick() {
        if (yielded || !inAppActive || !store.value.playback.playing) { ticking = false; return }
        endFadeTick()
        later(TICK_MS) { tick() }
    }

    /** Starts the end fade near the song's end; seeking back out of it brings the level back (old endFadeTick). */
    fun endFadeTick() {
        val st = store.value
        val id = st.track?.id?.local ?: return
        if (!inAppActive || !st.playback.playing) return
        val xf = com.oneuibook.siren.next.local.LocalSound.crossfadeMs(prefs)
        val dur = st.playback.durationMs.takeIf { it > 0 } ?: st.track.durationMs
        if (xf <= 0 || dur <= 0) return
        val len = minOf(xf.toLong(), dur / 3)
        val left = dur - st.playback.positionAt(clock())
        val fadingId = endFadeId
        if (fadingId != null) {
            // seeked back out of the fade: the level back up
            if (fadingId == id && left > len + 1500) { endFadeId = null; device.fade(1f, 300, "in") }
            return
        }
        if (len < 1000 || left > len || left < 300) return
        endFadeId = id
        device.fade(0f, maxOf(200L, left - 250).toInt(), "end")
    }

    /** The in-app player moved on after an end fade (another song, or the same one from the top): fade in. */
    private fun endFadeIn(s: SdkState) {
        val fadingId = endFadeId ?: return
        if (s.paused) {
            // stopped at the end (nothing after it): the level back up for the next play, silently
            endFadeId = null
            device.restoreVolume()
            return
        }
        if (s.trackId == fadingId && s.positionMs >= 2000) return
        endFadeId = null
        val xf = com.oneuibook.siren.next.local.LocalSound.crossfadeMs(prefs)
        device.fade(1f, (xf / 2).coerceIn(300, 4000), "in")
    }

    /** The in-app device's last state, for the repeat-one safety net. */
    private var prevSdk: SdkState? = null
    /** When the user last skipped or started a song (the safety net leaves those alone). */
    private var lastUserSkip = Long.MIN_VALUE / 2

    /**
     * Repeat-one safety net (old SpotifyWeb, Prism 9.5 A1A1): Spotify sometimes drops repeat on its side, and the song
     * ends or moves on. Then the same song starts again, unless the user skipped in the last 3 s. True: handled.
     */
    private fun repeatOneNet(s: SdkState): Boolean {
        val prev = prevSdk
        prevSdk = s
        if (wantedRepeat != RepeatMode.ONE || s.repeatMode == 2 || prev == null) return false
        if (clock() - lastUserSkip <= 3000L || prev.trackId.isEmpty() || prev.durationMs <= 5000L) return false
        val endedHere = s.paused && s.positionMs == 0L && !prev.paused && prev.positionMs >= prev.durationMs - 3500L && s.trackId == prev.trackId
        val autoSkipped = s.trackId.isNotEmpty() && s.trackId != prev.trackId && prev.positionMs >= prev.durationMs - 4000L && prev.trackUri.isNotEmpty()
        if (!endedHere && !autoSkipped) return false
        prevSdk = prev.copy(positionMs = 0L, paused = true)
        if (endedHere) {
            device.seek(0)
            device.togglePlay(wasPlaying = false, fadeMs = 0)
        } else {
            command("PUT", withDevice("/me/player/play"), JSONObject().put("uris", JSONArray().put(prev.trackUri)).toString(), user = false)
        }
        sendRepeat(RepeatMode.ONE, user = false)
        return true
    }

    /** The in-app device registered: it takes the session only when nothing plays or waits anywhere (12-03). */
    fun onDeviceReady(id: String) {
        if (store.value.playback.playing || reportedDevice != null) return
        // (C8: the app's start asked `/me/player` a moment ago and Spotify had no session: not asked twice)
        val known = clock() - answeredAt < ANSWER_REUSE_MS
        io {
            if (!known) {
                val o = runCatching { api.call("GET", "/me/player") }.getOrNull() ?: return@io
                if (o.length() > 0) { applyApi(o, clock()); return@io }
            }
            if (store.value.playback.playing || reportedDevice != null || device.deviceId != id) return@io
            runCatching {
                api.call("PUT", "/me/player", JSONObject().put("device_ids", JSONArray().put(id)).put("play", false).toString())
                if (reportedDevice == null) reportedDevice = Device(id, inAppName, "Smartphone", active = true)
            }
        }
    }

    /**
     * [smooth] (C7, Prism Player.apply): a `/me/player` answer for the same song, still playing, within 1.2 s of the
     * player's own clock keeps the clock (the answer is late by the request's time; taking it made the bar and the
     * lyrics jump a little at every check).
     */
    private fun merge(s: SpotifySnapshot, smooth: Boolean = false, at: Long = clock()) {
        reportedDevice = s.device
        val now = at
        store.update { st ->
            val local = st.playback.positionAt(now)
            val keepClock = smooth && s.track != null && s.track.id == st.track?.id && st.playback.playing && s.playing &&
                kotlin.math.abs(s.positionMs - local) <= SMOOTH_MS
            var n: PlayerState = st
            val t = s.track
            if (t != null && t.id != st.track?.id) n = n.withTrack(t, st.palette)
            else if (t != null && st.track != null && st.track.durationMs <= 0 && t.durationMs > 0) n = n.copy(track = st.track.copy(durationMs = t.durationMs))
            val dur = n.track?.durationMs ?: 0
            n.copy(
                // (b67 C4: where the bar keeps its clock, the report itself goes along for the lyrics' clock)
                playback = n.playback.copy(playing = s.playing, positionMs = if (keepClock) local else s.positionMs, reportedAtMs = now, durationMs = dur,
                    heardMs = if (keepClock) s.positionMs else -1L, heardAtMs = now),
                shuffle = s.shuffle,
                repeat = wantedRepeat,
                // (the same place keeps the name the queue found for it)
                context = SpotifyMapping.contextOf(s.contextUri).let { c -> if (c.uri == st.context.uri) st.context else c },
                output = SpotifyMapping.output(s.device, device.deviceId),
            )
        }
        val trackId = s.track?.id?.local
        if (trackId != null && s.repeat != wantedRepeat) fixRepeat(trackId)
    }

    private fun fixRepeat(trackId: String) {
        // (item 24 E3: not while a transfer is on its way; once it arrived, the answer naming it puts it back once)
        if (transferTo != null) return
        if (repeatFixTrack != trackId) { repeatFixTrack = trackId; repeatFixes = 0 }
        if (repeatFixes >= 2) return
        repeatFixes++
        sendRepeat(wantedRepeat, user = false)
    }

    // ---- commands ----

    private fun optimistic(f: (PlayerState) -> PlayerState) {
        lastCommand = clock()
        store.update(f)
    }

    /** [user]: the user pressed something (a vanished remote device is then said, S2); false for the app's own fixes. */
    private fun command(method: String, path: String, body: String? = null, user: Boolean = true) {
        // (where the command was meant to go, read now: the answer comes later)
        val remote = reportedDevice?.takeIf { it.id != device.deviceId }
        io {
        com.oneuibook.siren.next.ci.Ci.note("command $method $path")
        try {
            api.call(method, path, body)
        } catch (e: ApiError) {
            // (old Player.command: only a missing device, no Premium and a lost login are said; anything else just reads
            // the state again. b32: every failed skip, seek, shuffle or repeat was toasted as a failed play)
            when {
                // S2: the device playing (a TV, a PC) is gone. Prism moved the song to this phone or another device
                // without asking; Siren says so and shows what Spotify really has. Picking "이 휴대폰" brings it here.
                e.code == 404 && remote != null -> if (user) failedPlay(Problem(REMOTE_GONE, remote.name)) else refresh(force = true)
                e.code == 404 -> recoverNoDevice(method, path, body) { p -> p?.let(::failedPlay) }
                // (item 24 E3: the app's own follow-up (repeat put back) refused by a PC just taken over said "재생 요청
                // 실패 (403 …)" with nothing pressed: only the user's own commands are said; a state Spotify already
                // had (already paused, …) is no failure either)
                (e.code == 401 || e.code == 403) && user && !alreadyThere(e.reason) -> failedPlay(Problem(e.code, e.reason, e.message.orEmpty()))
                else -> refresh(force = true)
            }
        } catch (e: Exception) { refresh(force = true) }
        }
    }

    private fun withDevice(path: String, id: String? = targetDeviceId()): String =
        if (id == null) path else path + (if ('?' in path) "&" else "?") + "device_id=" + enc(id)

    fun toggle() {
        val st = store.value
        if (st.track == null && reportedDevice == null) return
        val was = st.playback.playing
        com.oneuibook.siren.next.ci.Ci.note("toggle wasPlaying=$was inApp=$inAppActive")
        if (!was) device.wake()
        optimistic { it.copy(playback = it.playback.copy(playing = !was, positionMs = it.playback.positionAt(clock()), reportedAtMs = clock())) }
        if (inAppActive) {
            val fade = pauseFadeMs
            // (the soft toggle sets the level itself; old SpotifyWeb.togglePlay)
            if (fade > 0) endFadeId = null
            device.togglePlay(was, fade)
            expectState()
            return
        }
        if (sessionCtl() && (if (was) session.pause() else session.play())) return
        command("PUT", if (was) "/me/player/pause" else "/me/player/play")
        later(1200) { refresh(force = true) }
    }

    /** The in-app player pauses at once, without the soft fade (3.8.1: headphones out, the fade would come from the speaker). */
    fun pauseHere() {
        if (!inAppActive || !store.value.playback.playing) return
        optimistic { it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(clock()), reportedAtMs = clock())) }
        device.togglePlay(true, 0)
        expectState()
    }

    fun next() = skip(1)
    /** ⏮: past 3 s from the start of the song, else the song before. */
    fun previous() = if (store.value.playback.positionAt(clock()) > 3000) seek(0) else skip(-1)

    private fun skip(dir: Int) {
        lastUserSkip = clock()
        val st = store.value
        optimistic { it.copy(playback = it.playback.copy(positionMs = 0, reportedAtMs = clock()).seeked()) }
        if (inAppActive) {
            endFadeId = null
            device.switchTrack(st.playback.playing, st.track?.id?.local.orEmpty()) { if (dir > 0) device.next() else device.previous() }
            expectState()
            return
        }
        if (sessionCtl() && (if (dir > 0) session.next() else session.previous())) {
            later(SESSION_SKIP_CHECK_MS) { if (!session.names(store.value.track?.title)) refresh(force = true) }
            return
        }
        skipFrom = st.track?.id?.local
        skipUntil = clock() + SKIP_GUARD_MS
        command("POST", if (dir > 0) "/me/player/next" else "/me/player/previous")
        // (API_MIN_PLAN C11: one check, was two at 1.2 and 3 s; a second only when it still named the song left)
        skipRecheck = 1
        later(SKIP_CHECK_MS) { refresh(force = true) }
    }

    fun seek(ms: Long) {
        optimistic { it.copy(playback = it.playback.copy(positionMs = ms, reportedAtMs = clock()).seeked()) }
        if (inAppActive) { lastSeek = ms to clock(); device.seek(ms); expectState(); return }
        if (sessionCtl() && session.seek(ms)) return
        command("PUT", "/me/player/seek?position_ms=$ms")
    }

    fun toggleShuffle() {
        val on = !store.value.shuffle
        optimistic { it.copy(shuffle = on) }
        command("PUT", withDevice("/me/player/shuffle?state=$on"))
    }

    /** Off → all → one → off; the mode it went to. */
    fun cycleRepeat(): RepeatMode {
        val next = when (wantedRepeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }
        prefs.edit().putString("repeat", SpotifyMapping.repeatName(next)).apply()
        repeatFixes = 0
        optimistic { it.copy(repeat = next) }
        sendRepeat(next)
        return next
    }

    private fun sendRepeat(r: RepeatMode, user: Boolean = true) =
        command("PUT", withDevice("/me/player/repeat?state=${SpotifyMapping.repeatName(r)}"), user = user)

    /**
     * Plays [contextUri] from [offsetUri]; if Spotify refuses the context, the [fallbackUris] list from [fallbackIndex].
     * [positionMs]: where in the song it starts (Spotify's `position_ms`, in the same request: 2.10.3, a seek sent after
     * the play arrived first and the song started from 0). [here]: on this phone's own player, whatever plays elsewhere
     * (2.10.3: a song handed over from another Siren; [startPlay]'s item-23 rule sent it back to the device it came from).
     */
    fun playContext(contextUri: String, offsetUri: String? = null, fallbackUris: List<String> = emptyList(), fallbackIndex: Int = 0,
                    positionMs: Long = 0, here: Boolean = false) {
        val b = JSONObject().put("context_uri", contextUri)
        if (offsetUri != null && (offsetUri.startsWith("spotify:track:") || offsetUri.startsWith("spotify:episode:")))
            b.put("offset", JSONObject().put("uri", offsetUri))
        if (positionMs > 0) b.put("position_ms", positionMs)
        val fb = fallbackUris.takeIf { it.isNotEmpty() }?.let { uriBody(it, fallbackIndex, positionMs) }
        val one = (offsetUri ?: fallbackUris.getOrNull(fallbackIndex))?.takeIf { it.startsWith("spotify:track:") || it.startsWith("spotify:episode:") }
        startPlay(b.toString(), fb, one?.let { uriBody(listOf(it), 0, positionMs) }, here)
    }

    /** [positionMs], [here]: as [playContext]. */
    fun playUris(uris: List<String>, index: Int, positionMs: Long = 0, here: Boolean = false) =
        startPlay(uriBody(uris, index, positionMs), null, uriBody(listOfNotNull(uris.getOrNull(index)), 0, positionMs), here)

    private fun uriBody(uris: List<String>, index: Int, positionMs: Long = 0) = JSONObject().put("uris", JSONArray(uris))
        .put("offset", JSONObject().put("position", index.coerceIn(0, (uris.size - 1).coerceAtLeast(0))))
        .also { if (positionMs > 0) it.put("position_ms", positionMs) }.toString()

    /**
     * A song the user picked plays on this phone, as the old Player.play, unless another device plays it now (item 23,
     * [playThere]): the in-app device is woken, waited for (up to
     * 8 s) and named; only when it cannot come up does the request go out with no device (Spotify's active one). b27
     * (user "재생은 시바 아직도 안되네"): the play went to the device Spotify last reported (often the Spotify app, no longer
     * running), Spotify said yes, nothing sounded, and the next answer put the play button back with no word why.
     */
    /**
     * 2.10.3: the next play (within [HERE_NEXT_MS]) goes to this phone's own player like [playContext]'s `here`: a shared
     * playlist handed over from another Siren, whose first song may be a Spotify one.
     */
    fun playNextHere() { hereUntil = clock() + HERE_NEXT_MS }
    @Volatile private var hereUntil = Long.MIN_VALUE / 2

    private fun startPlay(body: String, fallback: String?, single: String?, hereAsked: Boolean = false) {
        val here = hereAsked || clock() < hereUntil
        hereUntil = Long.MIN_VALUE / 2
        val wasYielded = yielded
        yielded = false
        lastUserSkip = clock()
        val seq = ++playSeq
        val st = store.value
        // 2.0.0 item 23 (user "커넥트로 타 기기에 보내놓고 … 다른 앨범, 플리 등을 틀면 조작 기기로 사운드 나옴"): a song picked
        // while another device plays goes to that device, the one the player shows; this phone's player is left alone
        val remote = reportedDevice?.takeIf { !here && it.id != device.deviceId && !wasYielded && st.playback.playing &&
            st.track?.id?.source == com.oneuibook.siren.next.state.Source.SPOTIFY }
        if (remote != null) { playThere(seq, remote, body, fallback, single); return }
        startHere(seq, body, fallback, single, only = here)
    }

    /**
     * Item 23 A2: a new play for [remote], the device the player shows playing. An answer older than [REMOTE_FRESH_MS]
     * is checked once first (b27: Spotify kept naming a closed Spotify app): the play goes to the device Spotify says
     * plays now (the one shown, or one that took over meanwhile, item 25), and to this phone only when nothing plays.
     */
    private fun playThere(seq: Int, remote: Device, body: String, fallback: String?, single: String?) {
        if (remote.id != device.deviceId) sentAway = true
        val fresh = clock() - answeredAt <= REMOTE_FRESH_MS
        optimistic { it.copy(playback = it.playback.copy(playing = true, positionMs = 0, reportedAtMs = clock()).seeked()) }
        io {
            var target: Device? = remote
            if (!fresh) {
                val o = runCatching { api.call("GET", "/me/player?additional_types=track,episode") }.getOrNull()
                answeredAt = clock()
                val snap = o?.let { SpotifyMapping.fromPlayer(it) }
                target = snap?.device?.takeIf { snap.playing && it.id != device.deviceId }
                if (target != null && target.id != remote.id) {
                    reportedDevice = target
                    store.update { it.copy(output = SpotifyMapping.output(target, device.deviceId)) }
                }
            }
            if (seq != playSeq) return@io
            val there = target
            if (there == null) { startHere(seq, body, fallback, single); return@io }
            com.oneuibook.siren.next.ci.Ci.note("play there ${there.id}")
            com.oneuibook.siren.next.playback.EventLogs.connect.add("new play to " + com.oneuibook.siren.next.playback.EventLogs.device(there.type, there.id) + (if (fresh) "" else " (checked first)"))
            commandPlay(seq, there.id, body, fallback, single, fastRetry = false, allowSingle = true, remote = there)
        }
    }

    /** Item 23 A3: a play Spotify took for [remote] must show there by 1.5 or 4 s; else "〈기기〉에 연결할 수 없어요", not moved. */
    private fun confirmThere(seq: Int, remote: Device) {
        val seen = java.util.concurrent.atomic.AtomicBoolean(false)
        fun check(last: Boolean) = io {
            if (seq != playSeq || yielded || seen.get()) return@io
            val asked = clock()
            val o = runCatching { api.call("GET", "/me/player?additional_types=track,episode") }.getOrNull() ?: return@io
            answeredAt = clock()
            val snap = SpotifyMapping.fromPlayer(o)
            val there = snap?.device?.id == remote.id && snap.playing
            seen.set(there)
            if (!there && !last) return@io
            applyApi(o, asked)
            if (!there && seq == playSeq) say(Problem(REMOTE_GONE, remote.name))
        }
        later(REMOTE_CHECK_MS) { check(last = false) }
        later(REMOTE_LAST_CHECK_MS) { check(last = true) }
    }

    /** A new play on this phone's in-app device (the play's sequence number [seq]). */
    /**
     * [only]: a play that must sound on this phone's own player (another Siren's hand-over, 2.11.0 as Prism's
     * overrideStartGuard): with no in-app player it fails here, never going out without a device (Spotify would play it
     * on the device active now: the one that handed it over).
     */
    private fun startHere(seq: Int, body: String, fallback: String?, single: String?, only: Boolean = false) {
        device.wake()
        val st = store.value
        val wasHere = inAppActive && st.playback.playing
        optimistic { it.copy(playback = it.playback.copy(playing = true, positionMs = 0, reportedAtMs = clock()).seeked()) }
        val send = { id: String? -> commandPlay(seq, id, body, fallback, single, fastRetry = true, allowSingle = true) }
        whenReady {
            if (seq != playSeq) return@whenReady
            val here = device.deviceId?.takeIf { device.ready }
            // (C3 + S1: a page that is there but did not register in 8 s is made again; the play never goes out with no
            // device then, which would sound on whatever Spotify has active. Only a phone that cannot have the in-app
            // player at all, or whose player failed for good, still sends it that way: Spotify's answer then says why.)
            if (here == null && device.running && !device.failed) {
                recoverNoDevice("PUT", "/me/player/play", body, restart = true) { p -> if (p != null) failedPlay(p) else played(seq, device.deviceId) }
                return@whenReady
            }
            if (here == null) { if (only) failedPlay(Problem(0)) else send(null); return@whenReady }
            reportedDevice = Device(here, inAppName, "Smartphone", active = true)
            endFadeId = null
            device.switchTrack(wasHere, st.track?.id?.local.orEmpty()) { send(here) }
        }
    }

    /**
     * C4, Prism Player.commandPlay's order (MIT, 259c566a): a 404 for the in-app device is tried once more 250 ms later
     * (it is often just registering); then the [fallback] track list; then the no-device recovery. Another refusal of the
     * context goes to the [fallback] list, a refused list to the [single] song tapped; no Premium, a lost sign-in and the
     * request limit are said at once. Taken: the user's repeat sent again 250 ms later on another device (Spotify drops it
     * on a new play); on the in-app device only when its state shows another one (C9).
     */
    private fun commandPlay(seq: Int, id: String?, body: String, fallback: String?, single: String?, fastRetry: Boolean, allowSingle: Boolean,
                            remote: Device? = null): Unit = io {
        if (seq != playSeq) return@io
        val path = if (id == null) "/me/player/play" else withDevice("/me/player/play", id)
        com.oneuibook.siren.next.ci.Ci.note("play $path")
        // (item 23: a play for another device keeps to it through every fallback; never this phone's player)
        val here = if (remote != null) remote.id else device.deviceId?.takeIf { device.ready }
        try {
            api.call("PUT", path, body)
            played(seq, id)
            if (remote != null) confirmThere(seq, remote)
        } catch (e: ApiError) {
            if (seq != playSeq) return@io
            val premium = e.code == 403 && (e.reason.contains("PREMIUM", true) || e.message.orEmpty().contains("premium", true))
            when {
                // A3 + S2: the device shown is gone: said, the real state shown, nothing moved here
                e.code == 404 && remote != null -> failedPlay(Problem(REMOTE_GONE, remote.name))
                e.code == 404 && fastRetry && id != null && device.ready ->
                    later(250) { commandPlay(seq, id, body, fallback, single, fastRetry = false, allowSingle = allowSingle) }
                e.code == 404 && fallback != null -> commandPlay(seq, here, fallback, null, single, false, allowSingle, remote)
                e.code == 404 -> recoverNoDevice("PUT", "/me/player/play", body) { p -> if (p != null) failedPlay(p) else played(seq, device.deviceId) }
                e.code == 401 || e.code == 429 || premium -> failedPlay(Problem(e.code, e.reason, e.message.orEmpty()))
                fallback != null -> commandPlay(seq, here, fallback, null, single, false, allowSingle, remote)
                allowSingle && single != null && single != body -> commandPlay(seq, here, single, null, null, false, false, remote)
                else -> failedPlay(Problem(e.code, e.reason, e.message.orEmpty()))
            }
        } catch (e: Exception) { failedPlay(Problem(-1, e.javaClass.simpleName)) }
    }

    /** Spotify took play [seq] on [id]. */
    private fun played(seq: Int, id: String?) {
        if (seq != playSeq) return
        val here = id != null && id == device.deviceId
        if (here) checkSound(seq, clock())
        // (API_MIN_PLAN C9: on the in-app device its own state says the repeat Spotify has, and a different one is put
        // back from there ([merge] → fixRepeat); only a play on another device, whose state comes later, sends it at once)
        if (!here && wantedRepeat != RepeatMode.OFF) later(250) { if (seq == playSeq && !yielded) sendRepeat(wantedRepeat, user = false) }
    }

    /** Spotify took a play for the in-app device: it must say it plays within [SOUND_WAIT_MS], else the user is told. */
    private fun checkSound(seq: Int, sentAt: Long) = later(SOUND_WAIT_MS) {
        if (seq != playSeq || soundAt >= sentAt || !store.value.playback.playing) return@later
        failedPlay(Problem(NO_SOUND, device.lastError.orEmpty()))
    }

    /** Runs [r] once the in-app device is there (up to 8 s). */
    private fun whenReady(r: () -> Unit) {
        if (device.ready || device.failed || !device.running) { r(); return }
        val until = clock() + READY_WAIT_MS
        fun check() { if (device.ready || device.failed || !device.running || clock() >= until) r() else later(250) { check() } }
        later(250) { check() }
    }

    /** The request failed: say so, and show again what Spotify really plays (the optimistic state was wrong). */
    private fun failedPlay(p: Problem) {
        say(p)
        refresh(force = true)
    }

    /**
     * No active device (Prism Player.recoverNoDevice, C3): the in-app device if Spotify lists it; else a new in-app page
     * (its id went stale, e.g. after a long pause or a network change), the request to its new id, and if Spotify still
     * says 404, a transfer to it (play=false) and the request again 350 ms later. [done] gets null when it played, else
     * what went wrong (code 0: no device). S1: never another device (Prism's pickFallbackOtherDevice is not taken).
     * [restart]: make the page again even if it has no id yet (it did not register in time).
     */
    private fun recoverNoDevice(method: String, path: String, body: String?, restart: Boolean = false, done: (Problem?) -> Unit) = io {
        val clean = path.replace(Regex("[?&]device_id=[^&]*"), "")
        val list = runCatching { SpotifyMapping.devices(api.call("GET", "/me/player/devices")) }.getOrDefault(emptyList())
        val mine = device.deviceId?.takeIf { device.ready }
        if (!restart && mine != null && list.any { it.id == mine }) {
            lastRecovery = "listed"
            done(send(method, withDevice(clean, mine), body))
            later(1200) { refresh(force = true) }
            return@io
        }
        if (device.failed || !device.running) { lastRecovery = "none"; done(Problem(0)); return@io }
        say(Problem(STARTING))
        if (restart || device.deviceId != null) device.restart()
        whenReady {
            val id = device.deviceId?.takeIf { device.ready }
            if (id == null) { lastRecovery = "none"; done(Problem(0)); return@whenReady }
            io {
                val target = withDevice(clean, id)
                val p = send(method, target, body)
                if (p?.code != 404) { lastRecovery = "restarted"; done(p); later(1200) { refresh(force = true) }; return@io }
                lastRecovery = "restarted+transfer"
                val moved = send("PUT", "/me/player", JSONObject().put("device_ids", JSONArray().put(id)).put("play", false).toString())
                if (moved != null) { done(moved); return@io }
                later(RETRY_AFTER_TRANSFER_MS) { io { done(send(method, target, body)); later(1200) { refresh(force = true) } } }
            }
        }
    }

    /** One request; null when Spotify took it, else what it said. */
    private fun send(method: String, path: String, body: String?): Problem? = try {
        api.call(method, path, body); null
    } catch (e: ApiError) { Problem(e.code, e.reason, e.message.orEmpty()) } catch (e: Exception) { Problem(-1, e.javaClass.simpleName) }

    /** The Connect list for the picker (official Spotify app on phones and tablets hidden). */
    fun devices(done: (List<Device>) -> Unit, failed: (ApiError) -> Unit) = io {
        try {
            val all = SpotifyMapping.devices(api.call("GET", "/me/player/devices"))
            onDeviceList(all)
            done(SpotifyMapping.visibleDevices(all, device.deviceId, ownName()))
        } catch (e: ApiError) {
            failed(e)
        }
    }

    /**
     * 2.0.0 item 25 O1 (user: A sent it to B, then B or C moved it to C, and A still showed B): the device list names the
     * active device; one other than the player shows is taken at once (the picker's check mark too) and `/me/player`
     * asked once for the rest. Not while a transfer the user picked is on its way, nor while another source plays.
     */
    fun onDeviceList(all: List<Device>) {
        if (yielded || transferTo != null) return
        val active = all.firstOrNull { it.active } ?: return
        if (active.id == reportedDevice?.id) return
        // (this phone's player said nothing yet: its own state, not the list, says when it plays)
        if (active.id == device.deviceId && !device.ready) return
        reportedDevice = active
        store.update { it.copy(output = SpotifyMapping.output(active, device.deviceId)) }
        refresh(force = true)
    }

    /**
     * Item 25 O2: the player was opened or expanded while a song plays elsewhere: `/me/player` once (the 4 s limit kept),
     * so another device that took it is named. The poll's interval stays as it is (user 12-07 "간격 그대로").
     */
    fun onPlayerShown() {
        if (yielded || inAppActive || sessionCtl() || reportedDevice == null) return
        refresh()
    }

    /** The user picked this phone in the output picker: playback comes to the in-app device (once it is there). */
    fun takeHere(play: Boolean = store.value.playback.playing) = whenReady {
        val id = device.deviceId?.takeIf { device.ready } ?: return@whenReady
        transfer(Device(id, inAppName, "Smartphone"), play)
    }

    /** This phone's own player plays song [trackId] and has said so since [since] (clock ms; 2.10.3, a handed-over song). */
    fun playsHere(trackId: String, since: Long): Boolean = inAppActive && heard.first == trackId && soundAt >= since && movedAt >= since

    /**
     * 2.10.5: the in-app device refused a command ([PlayReasons.Kind.REFUSED]). A seek sent in the last
     * [SEEK_RETRY_WINDOW_MS] (one that came while the song still loaded) goes again once, [SEEK_RETRY_MS] later, and
     * nothing is said: true. False: not a seek of ours, the caller says it.
     */
    fun retryRefusedSeek(): Boolean {
        val sent = lastSeek ?: return false
        val (ms, at) = sent
        if (clock() - at > SEEK_RETRY_WINDOW_MS) return false
        val track = store.value.track?.id
        later(SEEK_RETRY_MS) {
            // (sought again, another song, or no longer here meanwhile: that one stands)
            if (lastSeek !== sent || !inAppActive || store.value.track?.id != track) return@later
            seek(ms + (clock() - at))
            // (once: a second refusal is said)
            lastSeek = null
        }
        return true
    }

    /** N3: the device the user just picked, until Spotify names it (or [TRANSFER_CONFIRM_MS] passed). */
    @Volatile private var transferTo: Device? = null
    /** Item 24 E2: the transfer last said to have failed, looked for once more at [TRANSFER_LATE_MS]. */
    @Volatile private var lateTransfer: Device? = null
    @Volatile private var transferUntil = 0L

    /**
     * The user picked [d]: playback moves there, and the player names it at once (12-03). N3: Spotify often needs more
     * than the one check at 1.5 s; its answer then named the device left and the name flipped back. Now it is asked at
     * 1.5, 4 and 8 s, answers naming another device are ignored until it names [d], and after 8 s the real state is shown
     * with "〈이름〉(으)로 옮기지 못했어요". A refused transfer says the same and runs no recovery (Next's 404 recovery could
     * start the song elsewhere).
     */
    /**
     * b83 item 11: this run of the app sent the playback to another device (a transfer or a play there), so its media
     * session follows that device's songs (SessionGate); false when it only found another device playing.
     */
    @Volatile var sentAway: Boolean = false

    /** b83 item 10: the last transfer was sent playing. */
    @Volatile private var transferPlay = false
    /** b83 item 10: the device a playing transfer reached that said "not playing" yet: asked again at [WAKE_CHECKS_MS]. */
    @Volatile private var waking: Device? = null

    /**
     * [play]: whether it plays there (default: as the player shows now). [refused] (2.10.3, Siren 링크): called instead of
     * the "couldn't move" note when Spotify refuses the request at once, so the caller can hand over another way.
     */
    fun transfer(d: Device, play: Boolean = store.value.playback.playing, refused: (() -> Unit)? = null) {
        sentAway = d.id != device.deviceId
        yielded = false
        lateTransfer = null
        val playing = play
        transferPlay = playing
        waking = null
        reportedDevice = d
        transferTo = d
        transferUntil = clock() + TRANSFER_CONFIRM_MS
        optimistic { it.copy(output = SpotifyMapping.output(d, device.deviceId)) }
        com.oneuibook.siren.next.playback.EventLogs.connect.add("transfer to " + (if (d.id == device.deviceId) "this phone" else com.oneuibook.siren.next.playback.EventLogs.device(d.type, d.id)) + " play=" + playing)
        io {
            val p = send("PUT", "/me/player", JSONObject().put("device_ids", JSONArray().put(d.id)).put("play", playing).toString())
            com.oneuibook.siren.next.playback.EventLogs.connect.add("transfer answer " + (p?.let { it.code.toString() + " " + it.detail } ?: "ok"))
            if (p != null && transferTo === d) {
                transferTo = null
                if (refused != null) { refused(); refresh(force = true) }
                else failedPlay(Problem(TRANSFER_FAILED, d.name, p.message, reason = p.detail))
            }
        }
        later(1500) { if (transferTo === d) refresh(force = true) }
        later(4000) { if (transferTo === d) refresh(force = true) }
        later(8000) { if (transferTo === d) refresh(force = true) }
        later(TRANSFER_CONFIRM_MS) { if (transferTo === d) refresh(force = true) }
        // (E2: said to have failed, it may still arrive late: once more; an answer naming it is then simply taken)
        later(TRANSFER_LATE_MS) { if (lateTransfer === d) { lateTransfer = null; refresh(force = true) } }
    }
}
