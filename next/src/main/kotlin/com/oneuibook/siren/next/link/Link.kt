package com.oneuibook.siren.next.link

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.About
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Far
import com.oneuibook.siren.next.core.ffi.LinkNote
import com.oneuibook.siren.next.core.ffi.LinkShell
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.core.ffi.linkCode
import com.oneuibook.siren.next.core.ffi.linkNewId
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Siren 링크 (docs/SIREN_LINK_PLAN.md): the user's Sirens sharing one group secret (handed over by a one-time 6-digit code)
 * show each other in the output list; picking one hands over what plays here and this device becomes its remote; "이 휴대폰"
 * takes it back. The core has all of it (core/siren-link); here are the settings, the group's secret in [SecureVault], and what
 * the core asks of the app ([Shell]). The phone's and the PC's are this one: what differs is in [host]. Main thread.
 */
class Link(private val app: SirenApp, private val host: LinkHost) {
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

    private val peerFlow = MutableStateFlow<List<Peer>>(emptyList())
    private val runningFlow = MutableStateFlow(false)
    private val pairingFlow = MutableStateFlow<Pairing>(Pairing.Idle)

    /** The user's other Sirens reachable now (the output list, Settings > 내 Siren 기기). */
    val peers: StateFlow<List<Peer>> = peerFlow
    /** Looking for and talking to the others now. */
    val running: StateFlow<Boolean> = runningFlow
    /** What the pairing rows show. */
    val pairing: StateFlow<Pairing> = pairingFlow

    val remote = Remote()

    // ---------------------------------------------------------------- settings

    val on: Boolean get() = prefs.getBoolean(PREF_ON, false)
    /** A 2.9.0 group's 20-character code (kept for those groups: its characters are the secret), or null. */
    fun code(): String? = SecureVault.get(prefs, PREF_CODE)?.let { linkCode(it.wire()) }
    /** The group secret (2.9.5: 32 random bytes; a 2.9.0 group's code), or null when this device is in no group yet. */
    private fun secret(): ByteArray? =
        SecureVault.get(prefs, PREF_SECRET)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }?.takeIf { it.isNotEmpty() }
            ?: code()?.toByteArray()
    /** In a group: made here or paired with another device. */
    fun paired(): Boolean = secret() != null
    fun name(): String = prefs.getString(PREF_NAME, null)?.takeIf { it.isNotBlank() } ?: host.name()
    /** What went wrong on the network last, for the settings page and the self test ("" fine). */
    val problem: String get() = core.now().problem

    fun setOn(v: Boolean) {
        prefs.edit().putBoolean(PREF_ON, v).apply()
        if (v) wake() else core.stop()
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

    // ---------------------------------------------------------------- running

    fun install() {
        app.play.remote = remote
        scope.launch { app.store.state.collect { core.stateChanged() } }
        wake()
    }

    /** The app came on screen, something started playing, a setting changed: start if wanted; stop later if not. */
    fun wake() = core.start()
    /** A song on its way to or from another device, or a pairing going on. */
    val busy: Boolean get() = core.now().busy
    /** The app goes to sleep (rest/Dormant): off the Wi-Fi now, not a minute later. */
    fun rest() = core.stop()

    // ---------------------------------------------------------------- handing over

    /** "내 Siren 기기" row picked while something is here (or this device is a remote): it goes on over there (plan §5, 넘김). */
    fun hand(peer: Peer) = core.hand(peer)
    /** Nothing here and [peer] has a song: this device becomes its remote (붙기). */
    fun attach(peer: Peer) = core.attach(peer)
    /** "이 휴대폰" while this device is a remote: the other device hands its playback back here (돌려받기). */
    fun giveBack() = core.giveBack()

    /** This device as another Siren's remote (plan §5): the store shows that device's playback; the buttons and new plays go there. */
    inner class Remote : PlayRouter.Remote {
        override val on: Boolean get() = core.isRemote()
        override fun far(what: Far) = core.far(what)
        /** The device this is the remote of. */
        val peer: Peer? get() = core.now().remote
        /** It went away: what is shown is only what was last heard of it. */
        val lost: Boolean get() = core.now().lost

        internal val leftFlow = MutableStateFlow(false)
        /**
         * The other device went away: the open player, which showed that device, closes ([AppShell]; user 12-23 "탭이
         * 안꺼짐?", "화면만", "뒤로가기하니까 꺼진다"). The song stays in the music bar, paused.
         */
        val left: StateFlow<Boolean> = leftFlow
        fun leftSeen() = core.leftSeen()

        /** A shared playlist started while a remote; false: this device is none, and it is to play here. */
        fun playMixed(pl: UnifiedPlaylists.Playlist, index: Int, shuffle: Boolean): Boolean = core.playShared(pl.wire(), index, shuffle)
        /** No longer a remote; [tell]: the other device is told it is not watched any more. */
        fun end(tell: Boolean) = core.endRemote(tell)
    }

    /** A row of 이어서 재생 tapped: that song, wherever it plays. */
    fun jump(i: Int) = core.jump(i)

    // ---------------------------------------------------------------- what the core asks

    private inner class Shell : LinkShell {
        override fun wall() = this@Link.wall()
        override fun clock() = SystemClock.elapsedRealtime()
        // (the core that asks: another may be there by then)
        override fun later(ms: Long, token: ULong) { val of = core; main.postDelayed({ of.due(token) }, ms) }
        override fun wake() { main.post { core.work() } }

        override fun allowed() = host.awake && on && paired() && permitted()
        override fun onScreen() = host.onScreen
        override fun listens() = host.listens
        override fun about() = About(name().wire(), host.form.name, BuildConfig.VERSION_NAME, host.spotifyDevice.wire())
        override fun secret() = this@Link.secret()
        override fun keepSecret(secret: ByteArray) {
            SecureVault.put(prefs, PREF_SECRET, Base64.encodeToString(secret, Base64.NO_WRAP))
            SecureVault.remove(prefs, PREF_CODE)
            prefs.edit().putBoolean(PREF_ON, true).apply()
        }

        override fun announce(what: Service, name: String, port: UShort) = names.announce(what, name, port.toInt())
        override fun look(what: Service) = names.look(what)
        override fun quiet(what: Service) = names.quiet(what)
        override fun resolve(what: Service, name: String): Address? = names.resolve(what, name)

        override fun say(n: LinkNote) = say(when (n) {
            is LinkNote.HandFailed -> app.getString(R.string.link_hand_failed, n.name)
            LinkNote.NothingPlayable -> app.getString(R.string.link_nothing_playable)
            is LinkNote.Lost -> app.getString(R.string.link_lost, n.name)
        })
        override fun changed() {
            val n = core.now()
            peerFlow.value = n.peers
            runningFlow.value = n.running
            pairingFlow.value = n.pairing
            remote.leftFlow.value = n.left
            if (nextId != null) main.post { renew() }
        }
        override fun file(id: String): PhoneSong? = app.library.byId()["local:$id"]?.takeIf(app.local.playable)?.core()
        override fun files(): List<PhoneSong> = app.library.songs.map { it.core() }
        override fun onYtm(title: String, artist: String, durationMs: Long): PhoneSong? =
            runCatching { host.onYtm(title, artist, durationMs) }.getOrNull()?.let { LocalSong.ofYtm(it).core() }
    }

    private fun say(text: String) = android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show()

    companion object {
        const val PREF_ON = "link_on"
        const val PREF_CODE = "link_code"
        /** 2.9.5: the group secret, Base64, in [SecureVault] only. */
        const val PREF_SECRET = "link_secret"
        const val PREF_ID = "link_id"
        const val PREF_NAME = "link_name"
        const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

        private fun validId(id: String) = id.length in 8..32 && id.all { it.isLetterOrDigit() }
    }
}
