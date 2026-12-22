package com.oneuibook.siren.next.link

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.spotify.localDeviceName
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.Locale

/**
 * Siren 링크 (docs/SIREN_LINK_PLAN.md, L1 + L2; user 12-14 "사이렌 앱끼리는 이거 소통 되야", "로컬곡도", "내 사이렌끼리...
 * 멀티 디바이스 앱"; carried on the same Wi-Fi with no server, user "ㅇㅇ"): the user's Sirens sharing one group secret
 * (2.9.5: handed over by a one-time 6-digit code, [LinkPair]) show each other in the output list; picking one hands over what plays here (Spotify, YouTube Music, a shared
 * playlist, song files) and this device becomes its remote; "이 휴대폰" takes it back.
 *
 * Runs while the app is on screen or something plays here (or this device is a remote, or another's remote watches
 * it), and stops [IDLE_MS] after that. Everything here runs on the main thread.
 */
class Link(private val app: SirenApp) {
    private val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
    private val main = app.main
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val wall: () -> Long = System::currentTimeMillis
    private val clock: () -> Long = SystemClock::elapsedRealtime

    private var hub: LinkHub? = null
    private var net: LinkNet? = null
    private val peerFlow = MutableStateFlow<List<Peer>>(emptyList())
    private val runningFlow = MutableStateFlow(false)

    /** The user's other Sirens reachable now (the output list, Settings > 내 Siren 기기). */
    val peers: StateFlow<List<Peer>> = peerFlow
    /** Looking for and talking to the others now. */
    val running: StateFlow<Boolean> = runningFlow

    /** This device's id in the group (random, kept). */
    val myId: String = prefs.getString(PREF_ID, null)?.takeIf { Peer.validId(it) } ?: newId().also { prefs.edit().putString(PREF_ID, it).apply() }

    /** Devices watching this one as their remote: they get its `state`. */
    private val watchers = LinkedHashSet<String>()

    val remote = Remote()

    // ---------------------------------------------------------------- settings

    val on: Boolean get() = prefs.getBoolean(PREF_ON, false)
    /** A 2.9.0 group's 20-character code (kept for those groups: its characters are the secret), or null. */
    fun code(): String? = SecureVault.get(prefs, PREF_CODE)?.let(LinkCode::normalize)
    /** The group secret (2.9.5: 32 random bytes; a 2.9.0 group's code), or null when this device is in no group yet. */
    private fun secret(): ByteArray? =
        SecureVault.get(prefs, PREF_SECRET)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }?.takeIf { it.isNotEmpty() }
            ?: code()?.toByteArray()
    /** In a group: made here or paired with another device. */
    fun paired(): Boolean = secret() != null
    fun name(): String = prefs.getString(PREF_NAME, null)?.takeIf { it.isNotBlank() } ?: DeviceNames.localDeviceName(app)
    val problem: String get() = net?.problem.orEmpty()

    fun setOn(v: Boolean) {
        prefs.edit().putBoolean(PREF_ON, v).apply()
        if (v) wake() else { cancelPairing(); stop() }
    }

    fun setName(n: String) {
        prefs.edit().putString(PREF_NAME, n.trim().take(40)).apply()
        hub?.me = me()
    }

    // ---------------------------------------------------------------- pairing (2.9.5, [LinkPair])

    /** What the pairing rows show. */
    sealed interface Pairing {
        data object Idle : Pairing
        /** This device shows [code] until [until] (elapsedRealtime). */
        data class Showing(val code: String, val until: Long) : Pairing
        /** Looking for the device that shows the typed code. */
        data object Joining : Pairing
        /** Another device got the group from this one ([added]) or this one joined. */
        data class Done(val added: Boolean) : Pairing
        data object Expired : Pairing
        data object Failed : Pairing
    }

    private val pairingFlow = MutableStateFlow<Pairing>(Pairing.Idle)
    val pairing: StateFlow<Pairing> = pairingFlow
    private var pairNet: LinkPairNet? = null
    private val expire = Runnable {
        if (pairingFlow.value is Pairing.Showing) { pairNet?.cancel(); pairNet = null; pairingFlow.value = Pairing.Expired }
    }

    /**
     * "기기 추가": a one-time 6-digit code shown here for [LinkPair.CODE_MS]; the first device that tries it gets the
     * group (made now if this device has none yet). One try: right or wrong, the code is gone after it.
     */
    fun startPairing() {
        cancelPairing()
        val s = secret() ?: LinkCode.newSecret().also { keep(it) }
        val code = LinkPair.makeCode()
        val pn = LinkPairNet(app, main)
        pairNet = pn
        pairingFlow.value = Pairing.Showing(code, clock() + LinkPair.CODE_MS)
        main.postDelayed(expire, LinkPair.CODE_MS)
        pn.host(myId, code, s) { ok ->
            if (pairNet !== pn) return@host
            pairNet = null
            main.removeCallbacks(expire)
            pairingFlow.value = if (ok) Pairing.Done(added = true) else Pairing.Failed
        }
    }

    /** "코드 입력": false when [typed] is not 6 digits; else looks for the device showing it and takes its group. */
    fun join(typed: String): Boolean {
        val code = LinkPair.normalize(typed) ?: return false
        cancelPairing()
        val pn = LinkPairNet(app, main)
        pairNet = pn
        pairingFlow.value = Pairing.Joining
        pn.join(code) { got ->
            if (pairNet !== pn) return@join
            pairNet = null
            if (got == null) { pairingFlow.value = Pairing.Failed; return@join }
            keep(got)
            pairingFlow.value = Pairing.Done(added = false)
        }
        return true
    }

    /** The code or the search stops (the page left, the switch off, a new try). */
    fun cancelPairing() {
        main.removeCallbacks(expire)
        pairNet?.cancel()
        pairNet = null
        pairingFlow.value = Pairing.Idle
    }

    /** "새 그룹 만들기": a new secret here; every other device must be paired again. */
    fun newGroup() {
        cancelPairing()
        keep(LinkCode.newSecret())
    }

    /** Keeps [secret] as this device's group (the old code goes) and starts again with it. */
    private fun keep(secret: ByteArray) {
        SecureVault.put(prefs, PREF_SECRET, Base64.encodeToString(secret, Base64.NO_WRAP))
        SecureVault.remove(prefs, PREF_CODE)
        prefs.edit().putBoolean(PREF_ON, true).apply()
        stop()
        wake()
    }

    /** Android 17 (targetSdk 37) gates the local network behind this permission (plan §2, A). */
    fun permitted(): Boolean = Build.VERSION.SDK_INT < 37 || app.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    // ---------------------------------------------------------------- running

    fun install() {
        app.play.remote = remote
        scope.launch { app.store.state.collect { onStore(it) } }
        wake()
    }

    private fun wanted(): Boolean = app.dormant.awake && on && paired() && permitted() &&
        (app.onScreen || app.store.value.playback.playing || remote.on || watchers.isNotEmpty() || handing != null)

    /** The app came on screen, something started playing, a setting changed: start if wanted; stop later if not. */
    fun wake() {
        if (wanted()) start()
        main.removeCallbacks(idle)
        main.postDelayed(idle, IDLE_MS)
    }

    /** A song on its way to or from another device, or a pairing going on. */
    val busy: Boolean get() = handing != null || pairNet != null

    /** The app goes to sleep (rest/Dormant): off the Wi-Fi now, not a minute later. */
    fun rest() {
        main.removeCallbacks(idle)
        cancelPairing()
        stop()
    }

    private val idle = Runnable { if (!wanted()) stop() else wake() }

    private fun start() {
        if (net?.isRunning == true) return
        val c = secret() ?: return
        val h = LinkHub(myId, LinkCrypto(LinkCode.key(c), LinkCode.group(c)), wall)
        h.listener = listener
        h.me = me()
        hub = h
        scope.launch {
            h.peers.collect { l ->
                if (hub !== h) return@collect
                val before = peerFlow.value
                peerFlow.value = l
                if (LinkHand.playbackMoved(before, l)) followMoved()
                // a paired device just came into reach: the shared things are put together (L3, LinkShare)
                for (p in l) if (seen.add(p.id)) app.share.found(p.id)
                seen.retainAll(l.map { it.id }.toSet())
            }
        }
        net = LinkNet(app, h, myId, LinkCode.group(c), main).also { it.start() }
        runningFlow.value = net?.isRunning == true
    }

    /**
     * User 12-14 "재생기기 넘어갈때 다른 기기에서도 실시간으로 바뀌질 않음": another Siren started, stopped or changed what
     * it plays, so a Spotify song this device shows playing elsewhere may have moved: `/me/player` once, 1.5 s later
     * (Spotify needs a moment to name the new device; several changes in a row ask once), also while this device's own
     * player had it (user "이 기기가 한번 뜨면 안바뀌네": its page did not always say it lost it). Not as another Siren's
     * remote (that one tells it).
     */
    private fun followMoved() {
        main.removeCallbacks(askMoved)
        main.postDelayed(askMoved, MOVED_ASK_MS)
    }

    private val askMoved = Runnable {
        val t = app.store.value.track
        if (remote.on || t == null || t.id.source != Source.SPOTIFY) return@Runnable
        app.spotify.refresh(force = true)
    }

    /** (tests: [h] as this device's talk to the others, with no network) */
    internal fun hubForTest(h: LinkHub) {
        hub = h
        h.listener = listener
        h.me = me()
    }

    /** The devices in reach that [LinkShare] was told of. */
    private val seen = HashSet<String>()

    /** A sync message (L3, [LinkShare]) to [to]; false when it is not reachable now. */
    fun sendSync(to: String, kind: String, body: JSONObject): Boolean = hub?.send(to, kind, body) ?: false

    private fun stop() {
        net?.stop()
        net = null
        hub = null
        seen.clear()
        peerFlow.value = emptyList()
        watchers.clear()
        if (remote.on) remote.lost()
        runningFlow.value = false
    }

    private fun me(): Peer {
        val st = app.store.value
        // (a remote does not offer its song: the one playing it does)
        val t = if (remote.on) null else st.track
        return Peer(myId, name(), DeviceForm.of(app).name, BuildConfig.VERSION_NAME, SpotifyWebDevice.deviceId.orEmpty(),
            t?.title.orEmpty(), t?.artist.orEmpty(), t != null && st.playback.playing)
    }

    // ---------------------------------------------------------------- what plays here

    private var lastSig: List<Any?> = emptyList()
    private var lastPlaying = false

    private fun onStore(st: PlayerState) {
        if (st.playback.playing != lastPlaying) { lastPlaying = st.playback.playing; if (lastPlaying) wake() }
        hub?.let { h -> h.me = me() }
        seekWaiting?.let { w -> w(st) }
        if (watchers.isEmpty()) return
        val sig = listOf(st.track?.id, st.playback.playing, st.shuffle, st.repeat, st.context.uri, st.playback.seekMark, st.upNext.take(3).map { it.id },
            // (known a moment after the song starts: said again then)
            Quality.of(st))
        if (sig != lastSig) {
            lastSig = sig
            main.removeCallbacks(pushState)
            main.postDelayed(pushState, 250)
        }
    }

    private val pushState: Runnable = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            val h = hub ?: return
            if (watchers.isEmpty()) return
            current(LinkWire.STATE_NEXT + 1, 0)?.let { LinkSessions.withQuality(it, app.store.value) }?.let { s -> watchers.toList().forEach { h.state(it, s) } }
            // (the time runs on by itself over there; once in a while it is put right)
            main.postDelayed(this, STATE_EVERY_MS)
        }
    }

    /**
     * What plays here as a session: a shared playlist's queue, this phone's player's, else Spotify's song and those
     * after it; while this device is a remote, the other device's as last heard.
     */
    fun current(max: Int = LinkWire.MAX_SONGS, before: Int = LinkSessions.BEFORE): LinkSession? {
        if (remote.on) return remote.last?.let { it.copy(positionMs = it.positionAt(wall()), atMs = wall()) }
        val st = app.store.value
        val now = wall(); val clk = clock()
        if (app.mixed.isActive) return LinkSessions.mixed(app.mixed.fullQueue(), app.mixed.index, app.mixed.playlistId, st.context.name,
            st.context.artUrl, st, now, clk, myId, max, before)
        if (app.local.owns) return LinkSessions.device(app.local.fullQueue(), app.local.currentIndex(), st, now, clk, myId,
            radio = st.context.uri?.startsWith(LocalPlayback.RADIO_PREFIX) == true, max = max, before = before)
        return LinkSessions.spotify(st, now, clk, myId, next = max - 1)
    }

    /**
     * This phone's own sound stops: its own players only (2.10.3: never Spotify's `/me/player/pause`, which stops the
     * account's playback wherever it plays now).
     */
    private fun pauseHere() {
        app.local.pauseNow()
        app.spotify.pauseOwn()
    }

    /**
     * 2.11.0 (Prism's handoff, user 12-15 "프리즘꺼 넘기기 좀 봐야할거같은데"): what played here went to another Siren, or
     * this device is a remote now: nothing plays here and nothing here waits to play. Its own sound stops ([pauseHere]),
     * the shared playlist's queue and 폴백 모드's stand-in list are put away. Left on, they read this player's stop
     * (Spotify gives the account's playback to the other device) as a song's end and started the next song here too
     * (user 12-14 "둘이 동시에 뜸", "폴드6는 안넘어감").
     */
    private fun emptyHere() {
        pauseHere()
        app.mixed.clearActive()
        app.play.clearStandIn()
    }

    // ---------------------------------------------------------------- handing over (Prism's handoff)

    /**
     * A hand-over sent and not answered yet: [hid] its id, [to] the device asked to play [s]. [back]: the answer to that
     * device's "back" (this one stays empty after it). [forRemote]: a remote of this device asked for it (its "hand"):
     * this one stays empty and the remote follows the song there.
     */
    private class Handing(val hid: String, val to: Peer, val s: LinkSession, val back: Boolean, val forRemote: String?)
    private var handing: Handing? = null
    private val handFailed = Runnable {
        val h = handing ?: return@Runnable
        handing = null
        // (nothing changed here: it plays on)
        if (h.forRemote == null) say(app.getString(R.string.link_hand_failed, h.to.name))
    }

    /** What plays here goes to [to]: it answers "got" at once and only then does this device stop (Prism's ack). */
    private fun sendHand(to: Peer, s: LinkSession, back: Boolean, forRemote: String?) {
        val h = hub ?: return
        val hid = newId()
        handing = Handing(hid, to, s, back, forRemote)
        main.removeCallbacks(handFailed)
        if (!h.take(to.id, s, back = back, hid = hid, watch = !back && forRemote == null)) { main.post(handFailed); return }
        main.postDelayed(handFailed, GOT_MS)
        wake()
    }

    /** [to] has the song: nothing plays here any more; this device becomes its remote when the user handed it from here. */
    private fun handed(h: Handing) {
        emptyHere()
        // (the remotes of this device follow the song there)
        val talk = hub
        for (w in watchers.toList()) talk?.handTo(w, h.to.id, done = true)
        watchers.clear()
        if (!h.back && h.forRemote == null) remote.begin(h.to, h.s)
    }

    /** "내 Siren 기기" row picked while something is here (or this device is a remote): it goes on over there (plan §5, 넘김). */
    fun hand(peer: Peer) {
        val h = hub ?: return
        if (remote.on) { remote.moveTo(peer); return }
        val s = current() ?: run { attach(peer); return }
        sendHand(peer, s, back = false, forRemote = null)
        h.me = me()
    }

    /** Nothing here and [peer] has a song: this device becomes its remote (붙기). */
    fun attach(peer: Peer) {
        if (remote.on) remote.end(true)
        remote.begin(peer, null)
    }

    /** "이 휴대폰" while this device is a remote: the other device hands its playback back here (돌려받기). */
    fun giveBack() {
        val p = remote.peer
        val h = hub
        if (p == null || h == null || !h.send(p.id, LinkWire.CMD, org.json.JSONObject().put("c", "back").put("arg", 0))) {
            // (the other device is gone: what was last heard of it plays here)
            remote.resumeHere()
        }
    }

    // ---------------------------------------------------------------- what the others say

    /** Hand-overs taken lately (the same one never starts twice). */
    private val taken = LinkedHashSet<String>()

    /** (internal: the tests say what another Siren says) */
    internal val listener = object : LinkHub.Listener {
        override fun onHandOver(from: Peer, s: LinkSession, back: Boolean, hid: String, watch: Boolean) {
            // (answered at once, before anything starts: the sender stops on it)
            if (hid.isNotEmpty()) {
                hub?.got(from.id, hid)
                if (!taken.add(hid)) return
                while (taken.size > 32) taken.remove(taken.first())
            }
            if (back) { if (remote.peer?.id == from.id) remote.end(false) }
            else if (remote.on) remote.end(true)
            // (a new song here: whatever waited to play here goes; the sender watches it when it is its remote now)
            handing?.let { handing = null; main.removeCallbacks(handFailed) }
            if (watch) watchers += from.id
            startHere(s)
            wake()
        }

        override fun onGot(from: Peer, hid: String) {
            val h = handing?.takeIf { it.hid == hid && it.to.id == from.id } ?: return
            handing = null
            main.removeCallbacks(handFailed)
            handed(h)
        }

        override fun onHand(from: Peer, to: String, done: Boolean) {
            if (done) { if (remote.peer?.id == from.id) remote.followed(to); return }
            // (a remote of this device picked [to]: what plays here goes there, and that remote follows it)
            if (from.id !in watchers) return
            val target = hub?.peer(to) ?: return
            val s = current() ?: return
            if (to == from.id) { sendHand(target, s, back = true, forRemote = null); return }
            sendHand(target, s, back = false, forRemote = from.id)
        }

        override fun onState(from: Peer, s: LinkSession) {
            if (remote.peer?.id == from.id) remote.update(from, s)
        }

        override fun onWatch(from: Peer, on: Boolean) {
            if (on) { watchers += from.id; lastSig = emptyList(); main.post(pushState) } else watchers -= from.id
        }

        override fun onCmd(from: Peer, cmd: String, arg: Long) {
            val play = app.play
            when (cmd) {
                "toggle" -> play.toggle()
                "next" -> play.next()
                "prev" -> play.previous()
                "seek" -> play.seek(arg.coerceAtLeast(0))
                "shuffle" -> play.toggleShuffle()
                "repeat" -> play.cycleRepeat()
                "jump" -> app.playFromQueue(arg.toInt())
                // (the remote wants it there: handed over as any hand-over; this device is empty once it answers)
                "back" -> {
                    val p = hub?.peer(from.id) ?: return
                    watchers -= from.id
                    val s = current() ?: return
                    sendHand(p, s, back = true, forRemote = null)
                }
            }
        }

        override fun onSync(p: Peer, kind: String, body: JSONObject) = app.share.received(p.id, p.name, kind, body)

        override fun onGone(p: Peer) {
            watchers -= p.id
            if (remote.peer?.id == p.id) remote.lost()
            if (handing?.to?.id == p.id) main.post(handFailed)
        }
    }

    // ---------------------------------------------------------------- starting a session here

    /** [s] plays here through the player's own ways in (plan §5: no new way of playing). */
    private fun startHere(s: LinkSession) {
        when (s.owner) {
            LinkSession.SPOTIFY -> startSpotify(s)
            else -> app.io.execute {
                val r = resolve(s)
                main.post { startResolved(s, r) }
            }
        }
    }

    /**
     * 2.10.3: on this device's own player (Spotify may name another device playing: item 23 sent it there, back to where
     * it came from), from the session's place in the same request (a seek sent after it came first and was lost).
     */
    private fun startSpotify(s: LinkSession) {
        val ids = s.songs.filter { it.src == "spotify" }
        if (ids.isEmpty()) return
        val uris = ids.map { "spotify:track:" + it.id }
        val found = ids.indexOf(s.current)
        val at = found.coerceAtLeast(0)
        val ms = if (found >= 0) s.positionAt(wall()).coerceAtLeast(0) else 0L
        val ctx = s.contextUri.takeIf { it.contains(":playlist:") || it.contains(":album:") }
        if (ctx != null) app.play.playContext(ctx, uris[at], uris, at, positionMs = ms, here = true) else app.play.playUris(uris, at, positionMs = ms, here = true)
        afterStart(TrackId.of(Source.SPOTIFY, ids[at].id), s, placed = true)
    }

    /** The songs of [s] this device can play, each with its place in [s]: its own files, YouTube Music for the rest. */
    private class Resolved(val songs: List<Pair<Int, LocalSong?>>, val entries: List<Pair<Int, UnifiedPlaylists.Entry>>)

    private fun resolve(s: LinkSession): Resolved {
        val lib = app.library.songs
        val byId = if (s.device == myId) app.library.byId() else emptyMap()
        val deadline = clock() + RESOLVE_MS
        // (a song file the other device has and this one doesn't: the same song from YouTube Music, for the playing
        // one and a few after it; the rest wait for L4, streaming from that device)
        fun file(x: LinkSong, i: Int): LocalSong? {
            // (a music server's song has the same id on every device that has the server)
            (if (x.id.startsWith("net.")) app.library.byId() else byId)["local:" + x.id]?.takeIf(app.local.playable)?.let { return it }
            LinkMatch.file(x, lib)?.let { return it }
            if (i < s.index || i > s.index + YTM_AHEAD || clock() > deadline) return null
            return runCatching { app.ytmSame(x.title, x.artist, x.durationMs) }.getOrNull()?.let { LocalSong.ofYtm(it) }
        }
        fun ytm(x: LinkSong) = LocalSong.ofYtm(x.id, x.title, x.artist, x.album, x.durationMs, x.art, x.albumId, x.artistId)
        return if (s.owner == LinkSession.DEVICE) Resolved(s.songs.mapIndexed { i, x ->
            i to when (x.src) { "ytm" -> ytm(x); "local" -> file(x, i); else -> null }
        }, emptyList())
        else Resolved(emptyList(), s.songs.mapIndexedNotNull { i, x ->
            val e = when (x.src) {
                "spotify" -> UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, x.id, "spotify:track:" + x.id, x.title, x.artist, x.album, x.art,
                    if (x.artistId.isNotEmpty()) "spotify:artist:" + x.artistId else "", if (x.albumId.isNotEmpty()) "spotify:album:" + x.albumId else "",
                    x.isrc, x.durationMs)
                "ytm" -> UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, x.id, UnifiedPlaylists.YTM_URI + x.id, x.title, x.artist, x.album, x.art, durationMs = x.durationMs)
                else -> file(x, i)?.let { f -> if (f.ytm != null) UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, f.ytm, UnifiedPlaylists.YTM_URI + f.ytm,
                    f.title, f.artist, f.album, f.art, durationMs = f.durationMs) else UnifiedPlaylists.Entry.fromItem(LocalLibrary.item(f)) }
            }
            e?.let { i to it }
        })
    }

    private fun startResolved(s: LinkSession, r: Resolved) {
        if (s.owner == LinkSession.DEVICE) {
            val ok = r.songs.filter { it.second != null }
            val at = ok.indexOfFirst { it.first >= s.index }.takeIf { it >= 0 } ?: run { say(app.getString(R.string.link_nothing_playable)); return }
            val list = ok.map { it.second!! }
            val cur = list[at]
            if (s.radio && cur.ytm != null) app.play.playYtmRadio(cur, s.contextName)
            else app.play.playLocal(list, at, s.contextUri.ifEmpty { null }, s.contextName.ifEmpty { null })
            if (ok[at].first == s.index) afterStart(cur.trackId, s) else afterStart(cur.trackId, s.copy(positionMs = 0, atMs = 0))
        } else {
            val at = r.entries.indexOfFirst { it.first >= s.index }.takeIf { it >= 0 } ?: run { say(app.getString(R.string.link_nothing_playable)); return }
            val pl = UnifiedPlaylists.Playlist("link." + s.playlistId.ifEmpty { "x" }, s.contextName, tracks = r.entries.map { it.second })
            val first = r.entries[at].second
            val same = r.entries[at].first == s.index
            // (2.10.5: a Spotify first song starts at the session's place in the play itself, as [startSpotify]; the seek
            // sent after it came while the song still loaded, was refused and it played from 0, user "이거 뜨면서
            // 처음으로 돌아감")
            val spotifyFirst = first.source == UnifiedPlaylists.SRC_SPOTIFY
            val startMs = if (spotifyFirst && same) s.positionAt(wall()).coerceAtLeast(0) else 0L
            // (2.10.3: its first song, if a Spotify one, on this device's own player, as [startSpotify])
            app.spotify.playNextHere()
            app.mixed.play(pl, at, false, startMs)
            val id = first.trackId() ?: return
            afterStart(id, if (same) s else s.copy(positionMs = 0, atMs = 0), placed = spotifyFirst)
        }
    }

    /**
     * Once [id] plays here: to the session's time (unless [placed]: the play itself started there), paused if it was, its
     * repeat. 2.10.3: a Spotify song counts as playing once this device's own player says it plays it (the store named it
     * playing at once, before the request went out, and the seek and pause came before the play).
     */
    private var seekWaiting: ((PlayerState) -> Unit)? = null
    private fun afterStart(id: TrackId, s: LinkSession, placed: Boolean = false) {
        val ms = s.positionAt(wall())
        val since = clock()
        val until = since + 20_000
        seekWaiting = w@{ st ->
            if (clock() > until) { seekWaiting = null; return@w }
            if (st.track?.id != id || !st.playback.playing) return@w
            if (id.source == Source.SPOTIFY && !app.spotify.playsHere(id.local, since)) return@w
            seekWaiting = null
            main.post {
                if (!placed && ms > 1500) app.play.seek(ms)
                if (!s.playing) app.play.toggle()
                val want = LinkSessions.repeatOf(s.repeat)
                var r = app.store.value.repeat
                var n = 0
                while (r != want && n++ < 2) r = app.play.repeat()
            }
        }
    }

    private fun say(text: String) { main.post { android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show() } }

    // ---------------------------------------------------------------- remote

    /**
     * This device as another Siren's remote (plan §5): the store shows that device's playback ([PlayerStore.pin]); the
     * buttons go there, and a new play plays there ([PlayRouter.Remote]).
     */
    inner class Remote : PlayRouter.Remote {
        var peer: Peer? = null
            private set
        /** The other device's last state. */
        var last: LinkSession? = null
            private set
        /** The other device went away: its last state stays shown, paused; ▶ plays it here. */
        private var orphan = false
        private var shown: PlayerState? = null
        /** Since when the other device is shown playing without a break (its silence counts from here at the earliest). */
        private var playingFrom = 0L

        private val leftFlow = MutableStateFlow(false)
        /**
         * The other device went away: the open player, which showed that device, closes ([AppShell]; user 12-23 "탭이
         * 안꺼짐?", "화면만", "뒤로가기하니까 꺼진다"). The song stays in the music bar, paused.
         */
        val left: StateFlow<Boolean> = leftFlow
        fun leftSeen() { leftFlow.value = false }

        /**
         * A phone that leaves the Wi-Fi closes nothing: its connection just goes quiet, and the hub's own watch takes up
         * to a minute to see it, the song shown playing all the while. Shown playing, it says its state every
         * [STATE_EVERY_MS]; quiet for [QUIET_MS], it is gone.
         */
        private val listening = object : Runnable {
            override fun run() {
                if (peer == null || orphan) return
                hear()
                if (peer != null && !orphan) main.postDelayed(this, HEAR_EVERY_MS)
            }
        }

        /** One look of [listening] (tests call it themselves). */
        internal fun hear() {
            val p = peer ?: return
            if (orphan || shown?.playback?.playing != true || clock() - playingFrom <= QUIET_MS) return
            hub?.check(p.id, QUIET_MS)
        }

        /** What is shown from now on. */
        private fun show(st: PlayerState) {
            if (st.playback.playing && shown?.playback?.playing != true) playingFrom = clock()
            shown = st
        }

        override val on: Boolean get() = peer != null
        /** The device this is the remote of went away: what is shown is only what was last heard of it. */
        val lost: Boolean get() = peer != null && orphan

        fun begin(p: Peer, s: LinkSession?) {
            // (2.11.0: a remote plays nothing itself and has nothing waiting to play: only the other device's view and
            // its buttons)
            emptyHere()
            peer = p
            orphan = false
            leftFlow.value = false
            main.removeCallbacks(listening)
            main.postDelayed(listening, HEAR_EVERY_MS)
            hub?.watch(p.id, true)
            // (the quality is the last device's: this one says its own)
            if (s != null) update(p, s.copy(quality = null))
            hub?.me = me()
            wake()
        }

        fun update(p: Peer, s: LinkSession) {
            peer = p
            last = s
            val mine: (LinkSong) -> TrackId? = { x -> if (x.src == "local" && s.device == myId) runCatching { TrackId.of(Source.LOCAL, x.id) }.getOrNull() else null }
            app.store.pin = null
            app.store.update { st -> LinkSessions.view(st, s, p, wall(), clock(), mine).also(::show) }
            app.store.pin = ::overlay
        }

        private fun overlay(n: PlayerState): PlayerState {
            val v = shown ?: return n
            return n.copy(track = if (n.track?.id == v.track?.id) n.track else v.track, upNext = v.upNext, context = v.context, playback = v.playback,
                shuffle = v.shuffle, repeat = v.repeat, output = v.output, fileQuality = v.fileQuality)
        }

        /** Shown at once, before the other device answers (it answers with its own state). */
        private fun optimistic(f: (PlayerState) -> PlayerState) {
            val v = shown ?: return
            show(f(v))
            app.store.update { it }
        }

        override fun cmd(c: String, arg: Long) {
            val p = peer ?: return
            if (orphan) { if (c == "toggle") resumeHere(); return }
            val clk = clock()
            when (c) {
                "toggle" -> optimistic { it.copy(playback = it.playback.copy(playing = !it.playback.playing, positionMs = it.playback.positionAt(clk), reportedAtMs = clk)) }
                "seek" -> optimistic { it.copy(playback = it.playback.copy(positionMs = arg, reportedAtMs = clk).seeked()) }
                "shuffle" -> optimistic { it.copy(shuffle = !it.shuffle) }
                "repeat" -> optimistic { it.copy(repeat = PlayRouter.nextRepeat(it.repeat)) }
            }
            hub?.cmd(p.id, c, arg)
        }

        /** The device this remote asked to hand its song to (2.11.0), until the device playing says it went. */
        private var moving: String? = null
        private val moveFailed = Runnable {
            val to = moving ?: return@Runnable
            moving = null
            say(app.getString(R.string.link_hand_failed, hub?.peer(to)?.name.orEmpty()))
        }

        /**
         * Another Siren picked while this one is a remote: the device playing is asked to hand its song there (as its
         * own hand-over: it stops once that one has it), and this remote then follows the song ([followed]).
         */
        fun moveTo(to: Peer) {
            val p = peer ?: return
            if (to.id == p.id) {
                // (it went away and is in the list again: picked by hand, this is its remote again and it says what it
                // plays now. Never by itself)
                if (orphan) begin(to, null)
                return
            }
            if (orphan) { val s = last ?: return; end(false); sendHand(to, s.copy(positionMs = s.positionAt(wall()), atMs = wall()), back = false, forRemote = null); return }
            if (hub?.handTo(p.id, to.id) != true) { lost(); return }
            moving = to.id
            main.removeCallbacks(moveFailed)
            main.postDelayed(moveFailed, MOVE_MS)
        }

        /** The device this one controlled handed its song to [to]: this remote is [to]'s now, the song shown as last heard. */
        fun followed(to: String) {
            moving = null
            main.removeCallbacks(moveFailed)
            val target = hub?.peer(to)
            if (target == null || to == myId) { end(false); return }
            val s = last
            if (s == null) { end(false); attach(target); return }
            begin(target, s)
        }

        /** A row of 이어서 재생 tapped: that song over there. */
        fun jump(i: Int) { peer?.let { hub?.cmd(it.id, "jump", i.toLong()) } }

        private fun send(s: LinkSession?) {
            val p = peer ?: return
            if (s == null) return
            if (orphan) { end(false); startHere(s); return }
            hub?.take(p.id, s)
        }

        override fun playSpotify(contextUri: String?, uris: List<String>, index: Int) = send(LinkSessions.spotifyList(contextUri, uris, index, wall(), myId))
        override fun playDevice(list: List<LocalSong>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) =
            send(LinkSessions.deviceList(list, if (shuffle) (list.indices).random() else index, sourceKey, sourceTitle, wall(), myId))
        override fun playRadio(seed: LocalSong, name: String) =
            send(LinkSessions.deviceList(listOf(seed), 0, LocalPlayback.RADIO_PREFIX + seed.ytm, name, wall(), myId, radio = true))

        /** A shared playlist started while a remote. */
        fun playMixed(pl: UnifiedPlaylists.Playlist, index: Int, shuffle: Boolean) = send(LinkSessions.mixedList(pl, index, shuffle, wall(), myId))

        /** The other device is gone (left the Wi-Fi, closed): what it played stays shown, paused, and the player closes. */
        fun lost() {
            if (peer == null) return
            orphan = true
            main.removeCallbacks(listening)
            leftFlow.value = true
            optimistic { it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(clock()), reportedAtMs = clock())) }
            say(app.getString(R.string.link_lost, peer?.name.orEmpty()))
        }

        /** What was last heard plays here. */
        fun resumeHere() {
            val s = last?.let { it.copy(positionMs = it.positionAt(wall()), atMs = 0, playing = true) }
            end(false)
            if (s != null) startHere(s)
        }

        /** No longer a remote; [tell]: the other device is told it is not watched any more. */
        fun end(tell: Boolean) {
            val p = peer ?: return
            if (tell && !orphan) hub?.watch(p.id, false)
            peer = null; last = null; shown = null; orphan = false
            moving = null
            leftFlow.value = false
            main.removeCallbacks(listening)
            main.removeCallbacks(moveFailed)
            app.store.pin = null
            app.store.update { it.copy(output = OutputDevice.THIS_PHONE, playback = it.playback.copy(playing = false), fileQuality = null) }
            hub?.me = me()
        }
    }

    companion object {
        const val PREF_ON = "link_on"
        const val PREF_CODE = "link_code"
        /** 2.9.5: the group secret, Base64, in [SecureVault] only. */
        const val PREF_SECRET = "link_secret"
        const val PREF_ID = "link_id"
        const val PREF_NAME = "link_name"
        const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
        const val IDLE_MS = 60_000L
        /** 2.11.0: how long a hand-over waits for the other device's "got" (Prism's ack); nothing changes here without it. */
        const val GOT_MS = 5_000L
        /** 2.11.0: how long a remote waits for the device it controls to say its song went where the remote asked. */
        const val MOVE_MS = 12_000L
        const val STATE_EVERY_MS = 10_000L
        /** The device this one is the remote of, shown playing: gone after this long without a word (two states missed). */
        const val QUIET_MS = 25_000L
        const val HEAR_EVERY_MS = 5_000L
        const val RESOLVE_MS = 6_000L
        /** 2.10.3: after another Siren's playback changed, `/me/player` this much later ([followMoved]). */
        const val MOVED_ASK_MS = 1_500L
        const val YTM_AHEAD = 10

        private fun newId(): String {
            val r = SecureRandom()
            val a = "abcdefghijklmnopqrstuvwxyz0123456789"
            return buildString { repeat(12) { append(a[r.nextInt(a.length)]) } }
        }
    }
}

/** A song file of another device found among this one's (plan §6, 1): same title and artist, length within 2 s. */
object LinkMatch {
    private fun norm(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    fun file(x: LinkSong, songs: List<LocalSong>): LocalSong? {
        val t = norm(x.title)
        val a = norm(x.artist)
        if (t.isEmpty()) return null
        return songs.firstOrNull { s ->
            s.ytm == null && norm(s.title) == t && norm(s.artist) == a && (x.durationMs <= 0 || s.durationMs <= 0 || kotlin.math.abs(s.durationMs - x.durationMs) <= 2000)
        }
    }
}
