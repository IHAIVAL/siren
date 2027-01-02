package com.oneuibook.siren.next.link

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.About
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Far
import com.oneuibook.siren.next.core.ffi.Friend
import com.oneuibook.siren.next.core.ffi.KeptFile
import com.oneuibook.siren.next.core.ffi.LinkNote
import com.oneuibook.siren.next.core.ffi.LinkShell
import com.oneuibook.siren.next.core.ffi.OwnerTook
import com.oneuibook.siren.next.core.ffi.OwnerWord
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Typed
import com.oneuibook.siren.next.core.ffi.Parcel
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.core.ffi.Press
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.core.ffi.linkCode
import com.oneuibook.siren.next.core.ffi.linkNewId
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.core
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Siren 링크 (docs/SIREN_LINK_PLAN.md): the user's Sirens sharing one group secret (handed over by a one-time 6-digit code)
 * show each other in the output list; picking one hands over what plays here and this device becomes its remote; "이 휴대폰"
 * takes it back. The core has all of it (core/siren-link); here are the settings, the group's secret in [SecureVault], and what
 * the core asks of the app ([Shell]). The phone's and the PC's are this one: what differs is in [host]. Main thread.
 */
class Link(private val app: SirenApp, private val host: LinkHost) : Giving {
    private val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
    private val main = app.main
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val names = host.names({ core }, ::idTaken)

    /** This device's id in the group (random, kept); another one after [idTaken]. */
    @Volatile var myId: String = prefs.getString(PREF_ID, null)?.takeIf { validId(it) } ?: newId()
        private set

    /** Another clock in a test. */
    internal var wall: () -> Long = System::currentTimeMillis
    @Volatile internal var core: SirenLink = made()
        private set
    /** Told of each [core] made after the first ([LinkShare]). */
    internal var again: (SirenLink) -> Unit = {}

    /** The other devices' songs played here. */
    val lent = LentSongs(File(app.filesDir, LentSongs.FILE), app.io)
    private val parcelFlow = MutableStateFlow<List<Parcel>>(emptyList())

    internal val peerFlow = MutableStateFlow<List<Peer>>(emptyList())
    private val runningFlow = MutableStateFlow(false)
    private val pairingFlow = MutableStateFlow<Pairing>(Pairing.Idle)
    private val problemFlow = MutableStateFlow("")

    /** The user's other Sirens reachable now (the output list, Settings > 내 Siren 기기). */
    override val peers: StateFlow<List<Peer>> = peerFlow
    internal val known = Friends(prefs) { wall() }
    /** Whose a player on Spotify Connect is, in reach over the link or not ([Outputs.friendOf]). */
    val friends: StateFlow<List<Friend>> = known.all
    /** The user's devices that were in reach not long ago, and what is known of them while they are not. */
    val met: StateFlow<List<Met>> = known.met
    internal val reachFlow = MutableStateFlow(Reach())
    val reach: StateFlow<Reach> = reachFlow
    /** Where the others can dial this device, as it is typed there ([reachAt]); null: they can't. */
    val address: String? get() = reachFlow.value.port.takeIf { it > 0 }?.let { port -> runCatching { host.address }.getOrNull()?.hostAddress?.let { "$it:$port" } }
    /** What became of the address typed last. */
    val typed: StateFlow<Typed> get() = typedFlow
    internal val typedFlow = MutableStateFlow<Typed>(Typed.Idle)
    override fun glyph(peer: Peer) = Outputs.sirenGlyph(peer.form)
    /** Looking for and talking to the others now. */
    val running: StateFlow<Boolean> = runningFlow
    /** What the pairing rows show. */
    val pairing: StateFlow<Pairing> = pairingFlow
    /** [problem] as it changes. */
    val problems: StateFlow<String> = problemFlow

    val remote = Remote()
    /** The user's sign-ins to their other devices, and from them. */
    val handover = Handover(app, { core }, host.handover) { on && paired() && permitted() }

    // ---------------------------------------------------------------- settings

    val on: Boolean get() = prefs.getBoolean(PREF_ON, false)
    /** A 2.9.0 group's 20-character code (kept for those groups: its characters are the secret), or null. */
    fun code(): String? = SecureVault.get(prefs, PREF_CODE)?.let { linkCode(it.wire()) }
    /** The group secret (2.9.5: 32 random bytes; a 2.9.0 group's code), or null when this device is in no group yet. */
    private fun secret(): ByteArray? =
        SecureVault.get(prefs, PREF_SECRET)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }?.takeIf { it.isNotEmpty() }
            ?: code()?.toByteArray()
    /** The two kept values, sealed as they lie there, that [paired] last found a group in (never what is in them). */
    @Volatile private var pairedBy: Pair<String?, String?>? = null
    /**
     * In a group: made here or paired with another device. The settings' first page asks on every drawing and the link each time the app
     * comes to the front, and opening the secret goes through the Keystore (docs/STUTTER_ROUND5_PLAN.md W3): values it was found in once
     * are not opened again.
     */
    fun paired(): Boolean {
        val kept = prefs.getString(PREF_SECRET, null) to prefs.getString(PREF_CODE, null)
        if (kept == pairedBy) return true
        if (kept.first == null && kept.second == null) return false
        return (secret() != null).also { if (it) pairedBy = kept }
    }
    fun name(): String = prefs.getString(PREF_NAME, null)?.takeIf { it.isNotBlank() } ?: host.name()
    /** What went wrong on the network last, for the settings page and the self test ("" fine). */
    val problem: String get() = core.now().problem

    fun setOn(v: Boolean) {
        prefs.edit().putBoolean(PREF_ON, v).apply()
        if (v) wake() else { core.stop(); host.stayOn(false) }
    }

    /** "쓰지 않을 때도 연결": the user's other devices reach this one, and the song files on it, while Siren is neither on screen nor playing. */
    val stays: Boolean get() = staying.value
    /** [stays], for the page that shows it: the notification switches it off too. */
    val staying: StateFlow<Boolean> get() = stayingNow
    private val stayingNow by lazy { MutableStateFlow(prefs.getBoolean(PREF_STAYS, false)) }
    fun setStays(v: Boolean) {
        prefs.edit().putBoolean(PREF_STAYS, v).apply()
        stayingNow.value = v
        wake()
    }

    fun setName(n: String) {
        prefs.edit().putString(PREF_NAME, n.trim().take(40)).apply()
        core.stateChanged()
    }

    /** Android 17 (targetSdk 37) gates the local network behind [PERMISSION] (plan §2, A). */
    fun permitted(): Boolean = host.permitted()

    /** Whether others may dial this device changed ([LinkHost.listens]): the link starts anew with it. */
    fun again() { core.stop(); wake() }

    // ---------------------------------------------------------------- this device's id

    private fun newId() = (host.idStart + linkNewId()).also { prefs.edit().putString(PREF_ID, it).apply() }
    private fun made() = SirenLink(myId, Shell(), app.local.brain, host.spotify.player, app.store.core)

    /** The id [renew] is to take. */
    private var nextId: String? = null
    private var renewed = false

    /**
     * Another Siren on this Wi-Fi has this device's id: a settings backup read here brought it along (up to 3.17.1), and the
     * two take each other for themselves. This one gets a new id, once in a run; the group is the same, so no pairing again.
     */
    internal fun idTaken() {
        if (renewed) return
        renewed = true
        nextId = newId()
        renew()
    }

    /** The link starts again with the new id; not in the middle of a pairing or a hand-over, or while a remote ([Shell.changed] comes back). */
    private fun renew() {
        val id = nextId ?: return
        val now = core.now()
        if (now.busy || now.remote != null) return
        nextId = null
        core.stop()
        myId = id
        core = made()
        app.net.lendFrom(core)
        again(core)
        core.start()
    }

    // ---------------------------------------------------------------- pairing

    /** "기기 추가": a one-time 6-digit code shown here; the first device that tries it gets the group (made now if there is none). */
    fun startPairing() = core.startPairing()
    /** "코드 입력": false when [typed] is not 6 digits; else looks for the device showing it and takes its group. */
    fun join(typed: String): Boolean = core.join(typed.wire())
    /** The code or the search stops (the page left, the switch off, a new try). */
    fun cancelPairing() = core.cancelPairing()
    /** "새 그룹 만들기": a new secret here; every other device must be paired again. */
    fun newGroup() = core.newGroup()

    /** "주소로 연결": [typed] is the [address] another device shows. False: that is none. */
    fun reachAt(typed: String): Boolean = core.reachAt(typed.wire())
    /** The page that showed what became of it is left. */
    fun typedSeen() = core.typedSeen()

    // ---------------------------------------------------------------- running

    fun install() {
        app.play.remote = remote
        host.spotify.owner = ::pressThere
        host.spotify.said = ::saidThere
        app.library.lent = lent::song
        app.net.lendFrom(core)
        scope.launch { app.store.state.collect { core.stateChanged(); showTold() } }
        scope.launch { peerFlow.collect { showTold() } }
        // (the first answer to [paired] is opened off the screen's thread, before anything asks for it there)
        scope.launch { withContext(Dispatchers.Default) { paired() }; wake() }
    }

    private val told = ToldQuality()
    /** The quality another Siren tells of its song, where that is what this device shows. */
    private fun showTold() {
        val s = app.store.value
        if (told.on(s, peerFlow.value) !== s) app.store.update { told.on(it, peerFlow.value) }
    }

    /** What this device tells of itself may be another now (its Spotify player's id, what its song comes in): the others hear it if so. */
    fun tellOfMe() = core.stateChanged()

    /** The app came on screen, something started playing, a setting changed: start if wanted; stop later if not. */
    fun wake() {
        host.stayOn(stays && on && permitted() && paired())
        core.start()
    }
    /** The system lets the app run on, or no longer ([LinkHost.stayOn]). */
    internal fun staysOn() = core.start()
    /** A song on its way to or from another device, or a pairing going on. */
    val busy: Boolean get() = core.now().busy
    /** The app goes to sleep (rest/Dormant): off the Wi-Fi now, not a minute later. */
    fun rest() { core.stop(); host.stayOn(false) }

    // ---------------------------------------------------------------- handing over

    /** "내 Siren 기기" row picked while something is here (or this device is a remote): it goes on over there (plan §5, 넘김). */
    fun hand(peer: Peer) = core.hand(peer)
    /** Nothing here and [peer] has a song: this device becomes its remote (붙기). */
    fun attach(peer: Peer) = core.attach(peer)
    /**
     * The Siren in reach on whose own Spotify player the song is that this device follows by Spotify Connect (its lossless player is
     * called "Speaker", as any speaker is); null: the device that plays is no Siren's, or nothing is followed that way.
     */
    fun ownerThere(): Peer? = app.store.value.output.takeIf { it.kind == com.oneuibook.siren.next.state.OutputDevice.Kind.CONNECT }
        ?.let { Outputs.ownerOf(it.id, it.name, core.now().peers) }

    /**
     * A play with a song that is not Spotify's, while Spotify plays on another Siren's own player (user 01-02, a YouTube Music song
     * tapped on the phone while the tablet played Spotify: "왜이래", "정작 탭에서는 누르니 재생 잘 됨"): that Siren takes every source's
     * songs, so this device becomes its remote, as if picked in the list, and the play goes there. Nothing starts or stops by it.
     * False: it plays here, or the device that plays is a speaker, which takes Spotify's songs only.
     */
    fun joinOwner(): Boolean {
        if (remote.on) return true
        val to = ownerThere()?.takeIf { app.store.value.playback.playing } ?: return false
        core.attach(to)
        return remote.on
    }

    /** "이 휴대폰" while this device is a remote: the other device hands its playback back here (돌려받기). */
    fun giveBack() = core.giveBack()
    /**
     * What played here before this device followed another Siren's playback, by its title; "": nothing. It waits until it is picked in
     * the device list, or comes back by itself when nothing has played over there for a while (docs/SIREN_LINK_PLAN.md 4).
     */
    val kept: String get() = core.now().kept
    /** That plays on here, and this device is no remote any more. */
    fun ownAgain() = core.ownAgain()
    /** What began, was followed or was refused here last, with its time: for the self test. Devices by the start of their id only. */
    val trail: List<String> get() = core.now().trail

    /**
     * A button for the song on [d], which this device sees on Spotify Connect: where [d] is the own player of a Siren in reach, that Siren
     * presses it (user 12-26 "PC 무손실 켜둔 상태에서는 리모컨 및 가사 눌러서 이동 등이 안되는듯": its lossless player hears it on its own PC, and
     * whether it hears Spotify's servers is not known).
     */
    private fun pressThere(d: Device, what: Press): OwnerTook {
        val to = Outputs.ownerOf(d.id, d.name, core.now().peers)
        return when {
            to != null && core.press(to.id, what) -> OwnerTook.TOOK
            to != null || DeviceNames.isRegistered(d.name) || DeviceNames.isPcName(d.name) -> OwnerTook.UNREACHABLE
            else -> OwnerTook.NO_OWNER
        }
    }

    /** What the Siren whose own player [d] is says of it (docs/SPOTIFY_ROLES_PLAN.md): Spotify need not be asked meanwhile. */
    private fun saidThere(d: Device): OwnerWord? = core.let { c -> Outputs.ownerOf(d.id, d.name, c.now().peers)?.let { c.says(it.id) } }

    // ---------------------------------------------------------------- song files sent to be kept

    override val givable: Boolean get() = on && paired()
    override val parcels: StateFlow<List<Parcel>> = parcelFlow
    override fun give(to: Peer, songs: List<LocalSong>) = core.give(to, songs.filter(LocalSong::own).map { it.core() })
    override fun stopParcel(id: String) = core.stopParcel(id)
    override fun parcelsSeen() = core.parcelsSeen()

    /** [s], a song file of another of the user's devices that is to play here: with its album's picture, and known by its id from now on. */
    fun borrowed(s: LocalSong): LocalSong = LocalSong.of(app.net.lent(s.core())).also { b ->
        lent.add(b, peers.value.firstOrNull { it.id == b.lender }?.name)
    }

    /** What the device whose song [s] is, is called. */
    fun lenderName(s: LocalSong): String? = s.lender?.let(::nameOf)

    private fun nameOf(id: String): String? =
        peers.value.firstOrNull { it.id == id }?.name ?: lent.nameOf(id) ?: known.all.value.firstOrNull { it.id == id }?.name ?: known.met.value.firstOrNull { it.id == id }?.name

    /** [s] can't be had: its device is not in reach. True: said; false: it is no other device's song. */
    fun sayAway(s: LocalSong): Boolean {
        if (s.lender == null) return false
        // (the queue's end after a song that did not open: one word for both)
        val now = SystemClock.elapsedRealtime()
        if (now - saidAway > AWAY_MS) say(away(s.lender))
        saidAway = now
        return true
    }
    private var saidAway = -AWAY_MS

    /** The song is on the device [id], which is not in reach. A phone or tablet rests when nobody uses it: what helps is done there. */
    private fun away(id: String?): String {
        val name = id?.let(::nameOf) ?: app.getString(R.string.sig_away_other)
        val form = id?.let { i -> known.met.value.firstOrNull { it.id == i }?.form ?: known.all.value.firstOrNull { it.id == i }?.form }
        return app.getString(if (form == null || form == "PC") R.string.link_song_away else R.string.link_song_away_phone, name)
    }

    /** The song [id] of a device in reach did not play here: it has no such file any more, or this one can't read it. False: it is no other device's song. */
    fun sayFailed(id: String): Boolean {
        val s = lent.song(id) ?: return false
        say(app.getString(R.string.link_song_failed, lenderName(s) ?: app.getString(R.string.sig_away_other)))
        return true
    }

    /** The playing song stopped in its middle since its device went away. False: it is no other device's song. */
    fun sayHeld(id: String): Boolean {
        val s = lent.song(id) ?: return false
        say(app.getString(R.string.link_song_held, lenderName(s) ?: return false))
        return true
    }

    /** This device as another Siren's remote (plan §5): the store shows that device's playback; the buttons and new plays go there. */
    inner class Remote : PlayRouter.Remote {
        override val on: Boolean get() = core.isRemote()
        override fun far(what: Far) = core.far(what)
        /** The device this is the remote of. */
        val peer: Peer? get() = core.now().remote
        /** It went away: what is shown is only what was last heard of it. */
        val lost: Boolean get() = core.now().lost
        /** That device began, and this one followed: nobody picked it in the list. */
        val byItself: Boolean get() = core.now().byItself

        internal val leftFlow = MutableStateFlow(false)
        /**
         * The other device went away: the open player, which showed that device, closes ([AppShell]; user 12-23 "탭이
         * 안꺼짐?", "화면만", "뒤로가기하니까 꺼진다"). The song stays in the music bar, paused.
         */
        val left: StateFlow<Boolean> = leftFlow
        fun leftSeen() = core.leftSeen()

        /** A shared playlist started while a remote; false: this device is none, and it is to play here. */
        fun playMixed(pl: UnifiedPlaylists.Playlist, index: Int, shuffle: Boolean): Boolean = core.playShared(pl.wire(), index, shuffle).also {
            // (for the self-test's record: the core writes the line of a pick that goes over)
            if (!it) com.oneuibook.siren.next.playback.EventLogs.link.add("list pick row ${index + 1} of ${pl.tracks.size}${if (shuffle) ", shuffled" else ""}: not a remote, plays here")
        }
        /** How loud the device playing is, 0–100; -1: it does not say, or this device is no remote. */
        val volume: Int get() = volumeFlow.value
        internal val volumeFlow = MutableStateFlow(-1)
        /** [volume] as it changes. */
        val volumes: StateFlow<Int> = volumeFlow
        /** It is made so loud: shown here at once, and sent now and then while it is moved. */
        fun setVolume(percent: Int) = core.far(Far.Volume(percent))
        /** No longer a remote; [tell]: the other device is told it is not watched any more. */
        fun end(tell: Boolean) = core.endRemote(tell)
    }

    /** A row of 이어서 재생 tapped: that song, wherever it plays. */
    fun jump(i: Int) = core.jump(i)

    // ---------------------------------------------------------------- what the core asks

    /** Another device is this one's remote, so [LinkHost.followVolume] is on. */
    private var watched = false

    private inner class Shell : LinkShell {
        override fun wall() = this@Link.wall()
        override fun clock() = SystemClock.elapsedRealtime()
        // (the core that asks: another may be there by then)
        override fun later(ms: Long, token: ULong) { val of = core; main.postDelayed({ of.due(token) }, ms) }
        override fun wake() { main.post { core.work() } }

        override fun allowed() = host.awake && on && paired() && permitted()
        override fun onScreen() = host.onScreen
        override fun stays() = host.stays
        override fun listens() = host.listens
        override fun about() = About(name().wire(), host.form.name, BuildConfig.VERSION_NAME, host.spotifyDevice.wire(), host.spotifyName.wire())
        override fun spotifyQuality() = Quality.ofSpotify()?.core()
        override fun spotifyVolume() = host.spotify.ownVolume
        override fun volume() = host.volume
        override fun setVolume(pct: Int) = host.setVolume(pct)
        override fun secret() = this@Link.secret()
        override fun keepSecret(secret: ByteArray) {
            SecureVault.put(prefs, PREF_SECRET, Base64.encodeToString(secret, Base64.NO_WRAP))
            SecureVault.remove(prefs, PREF_CODE)
            known.forget()
            prefs.edit().putBoolean(PREF_ON, true).apply()
        }
        override fun remembered() = prefs.getString(PREF_REMOTE, null).orEmpty()
        override fun remember(remote: String) { prefs.edit().apply { if (remote.isEmpty()) remove(PREF_REMOTE) else putString(PREF_REMOTE, remote) }.apply() }

        override fun places() = prefs.getString(PREF_PLACES, null).orEmpty()
        override fun keepPlaces(places: String) = prefs.edit().putString(PREF_PLACES, places).apply()

        override fun announce(what: Service, name: String, port: UShort) = names.announce(what, name, port.toInt())
        override fun look(what: Service) = names.look(what)
        override fun quiet(what: Service) = names.quiet(what)
        override fun resolve(what: Service, name: String): Address? = names.resolve(what, name)

        override fun log(line: String) = com.oneuibook.siren.next.playback.EventLogs.link.add(line)
        override fun say(n: LinkNote) = say(when (n) {
            is LinkNote.HandFailed -> app.getString(R.string.link_hand_failed, n.name)
            LinkNote.NothingPlayable -> app.getString(R.string.link_nothing_playable)
            is LinkNote.Missing -> app.getString(R.string.link_songs_missing, n.songs.toInt())
            is LinkNote.Cut -> app.getString(R.string.link_queue_cut, n.kept.toInt(), n.total.toInt())
            is LinkNote.Lost -> app.getString(R.string.link_lost, n.name)
            is LinkNote.CameBack -> app.getString(R.string.link_came_back, n.name)
            is LinkNote.NotThere -> app.getString(R.string.link_not_there, n.name)
            is LinkNote.AwayThere -> away(n.owner)
            is LinkNote.Added -> app.getString(if (n.next) R.string.play_next_added else R.string.added_to_queue)
            is LinkNote.NotAdded -> app.getString(R.string.link_not_added, n.name)
            is LinkNote.NeedsNew -> app.getString(R.string.link_needs_new, n.name)
            is LinkNote.Parcel -> wordsOf(app, n.parcel)
        })
        override fun changed() {
            val n = core.now()
            parcelFlow.value = n.parcels
            if (unread.get()) readKept()
            fun lenders(l: List<Peer>) = l.filter { it.files }.map { it.id }.toSet()
            val (before, after) = lenders(peerFlow.value) to lenders(n.peers)
            known.hear(n.peers, myId)
            val spoke = peerFlow.value != n.peers
            peerFlow.value = n.peers
            if (spoke) host.spotify.ownerSpoke()
            if (before != after) {
                app.net.lendersChanged((after - before).isNotEmpty())
                // (the song made ready to follow was the next that could be had before)
                main.post { app.local.queueChanged() }
            }
            runningFlow.value = n.running
            reachFlow.value = Reach(n)
            typedFlow.value = n.typed
            pairingFlow.value = n.pairing
            problemFlow.value = n.problem
            handover.told(n.passing, n.taking)
            remote.leftFlow.value = n.left
            remote.volumeFlow.value = n.volume
            if (watched != n.watched) {
                watched = n.watched
                host.followVolume(if (n.watched) ({ core.volumeChanged() }) else null)
            }
            if (nextId != null) main.post { renew() }
        }
        override fun file(id: String): PhoneSong? = songHere(id)?.takeIf(app.local.playable)?.core()
        override fun files(): List<PhoneSong> = app.library.songs.map { it.core() }
        override fun onYtm(title: String, artist: String, durationMs: Long): PhoneSong? =
            runCatching { host.onYtm(title, artist, durationMs) }.getOrNull()?.let { LocalSong.ofYtm(it).core() }

        /**
         * The library's song [id]. The other devices call a shared playlist's file by the id it was put in with; the phone gives
         * a file another number when it is put there anew, and the row here knows it by that.
         */
        private fun songHere(id: String): LocalSong? = app.library.byId().let { l ->
            l["local:$id"] ?: app.playlists.list().firstNotNullOfOrNull { p -> p.tracks.firstOrNull { it.oid == id && it.dev == myId } }?.let { l["local:" + it.id] }
        }
        /** The same when it is a file of this device's own: nothing else is lent. */
        private fun ownSong(id: String): LocalSong? = songHere(id)?.takeIf(LocalSong::own)
        override fun lend(id: String) = ownSong(id)?.also { host.lending() }?.let { runCatching { host.file(it) }.getOrNull() }
        override fun lendWords(id: String) = ownSong(id)?.let { runCatching { host.words(it) }.getOrNull() }?.wire()
        override fun lendArt(id: String): ByteArray? = ownSong(id)?.let { s ->
            runCatching {
                val b = host.picture(s) ?: return null
                ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
            }.getOrNull()
        }
        override fun borrowed(song: PhoneSong): PhoneSong = borrowed(LocalSong.of(song)).core()

        override fun parts(): String? = File(app.cacheDir, PARTS).path.wire()
        override fun free() = runCatching { host.room }.getOrDefault(0L)
        override fun keep(song: KeptFile) = runCatching { host.keep(song) }.getOrDefault(false).also { if (it) { unread.set(true); readKept() } }
        override fun signInsCame(from: Peer, id: String, piece: ByteArray) = handover.came(from, id, piece)
    }

    /** Songs were kept that the library has not read yet. */
    private val unread = AtomicBoolean()

    /** The library reads them once none is on its way any more, however that ended. */
    private fun readKept() = main.post { if (parcelFlow.value.none { !it.sent && !it.ended } && unread.getAndSet(false)) host.kept() }

    private fun say(text: String) = android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show()

    companion object {
        const val PREF_ON = "link_on"
        /** Off until the user switches it on: it keeps a notification and the Wi-Fi in use. */
        const val PREF_STAYS = "link_stays"
        const val PREF_CODE = "link_code"
        /** 2.9.5: the group secret, Base64, in [SecureVault] only. */
        const val PREF_SECRET = "link_secret"
        const val PREF_ID = "link_id"
        const val PREF_NAME = "link_name"
        /** The device this one is the remote of, for when the app is opened again. */
        private const val PREF_REMOTE = "link_remote"
        private const val PREF_PLACES = "link_places"
        const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
        /** Half-fetched files of songs sent here (in the cache). */
        const val PARTS = "link_songs"
        /** How [problem] begins when another device's clock is too far off to be heard (the core's word for it). */
        const val CLOCK = "clock"
        private const val AWAY_MS = 5_000L

        private fun validId(id: String) = id.length in 8..32 && id.all { it.isLetterOrDigit() }
    }
}
