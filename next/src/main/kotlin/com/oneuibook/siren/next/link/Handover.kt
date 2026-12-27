package com.oneuibook.siren.next.link

import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Passing
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.core.ffi.Taking
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.settings.SignIns
import com.oneuibook.siren.next.settings.SignIns.Kind
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What a handover of sign-ins asks that the phone and the PC answer each in their own way. The main thread. */
interface HandoverHost {
    /** Opens Spotify's page for one more sign-in ([SpotifyAuth.grantUrl]); what comes back goes to [Handover.returned]. False: it can't. */
    fun openSpotify(address: String): Boolean
    /** The user called it off: that page has nothing more to do, where it can be closed. */
    fun closeSpotify() {}
    /** Somebody else may sign in to Spotify here now: what is shown and kept of the account goes, as with a sign-out. */
    fun spotifyGoes()
    /** Signed in to Spotify, as after its page. */
    fun spotifyCame()
    /** The translators have other keys. */
    fun keysCame()
    /** The session of Spotify's web player; null: this build neither gives nor takes it. */
    val web: WebSession?

    interface WebSession {
        val there: Boolean
        /** [then], on any thread; null: nobody is signed in, or it could not be read. */
        fun read(then: (SignIns.Web?) -> Unit)
        fun put(s: SignIns.Web, then: (Boolean) -> Unit)
    }
}

/**
 * The user's sign-ins from this Siren to another of theirs, and from another to here (docs/ACCOUNT_HANDOVER_PLAN.md): picked and
 * started on the device that gives, which shows a six-digit code; typed on the one that takes. The way over is the core's
 * (core/siren-link, acct); here is what goes in, where it comes from, and where it goes. What is on its way is in memory only, and
 * nothing of it is ever said, written down or put in a report. Main thread, but for [returned].
 */
class Handover(private val app: SirenApp, private val core: () -> SirenLink, private val host: HandoverHost, private val reaches: () -> Boolean) {
    /** Where the giving stands before there is a code. */
    enum class Trip {
        NONE,
        /** Spotify's page is open for the other device's sign-in. */
        AT_SPOTIFY,
        /** What goes is being put together. */
        PACKING,
        /** The user said no there. */
        DENIED,
        /** Spotify gave none, or there was nothing to give. */
        FAILED,
    }

    /** What came from [name], by the kinds' names. */
    class Came(val name: String, val took: List<String>, val failed: List<String>)

    private val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
    private val tripFlow = MutableStateFlow(Trip.NONE)
    private val passingFlow = MutableStateFlow<Passing>(Passing.Idle)
    private val takingFlow = MutableStateFlow<Taking>(Taking.Idle)
    private val cameFlow = MutableStateFlow<Came?>(null)
    val trip: StateFlow<Trip> = tripFlow
    val passing: StateFlow<Passing> = passingFlow
    val taking: StateFlow<Taking> = takingFlow
    /** What came last, once it is put away; null while that goes on, too. */
    val came: StateFlow<Came?> = cameFlow

    /** Another number for each giving: what an older one still brings is dropped. */
    private var turn = 0
    /** What goes along with the sign-in the user is getting on Spotify's page. */
    private var waiting: Set<Kind>? = null

    /** What there is here to give. */
    fun here(): Set<Kind> = SignIns.here(prefs, app.auth, app.browse.scrobbler, host.web?.there == true)

    /** The user's other devices can be reached at all. */
    val linked: Boolean get() = reaches()

    // ---------------------------------------------------------------- giving

    /** [kinds] go to the device on which the code is typed that is shown next ([passing]). */
    fun give(kinds: Set<Kind>) {
        stopGiving()
        val what = kinds.intersect(here())
        if (Kind.SPOTIFY !in what) return pack(what, null)
        val page = runCatching { app.auth.grantUrl() }.getOrNull()
        waiting = what
        tripFlow.value = Trip.AT_SPOTIFY
        if (page == null || !host.openSpotify(page)) { stopGiving(); tripFlow.value = Trip.FAILED }
    }

    /** [uri] came back from Spotify. False: it is no answer to [give], and the sign-in of this device's own. Any thread. */
    fun returned(uri: Uri): Boolean {
        if (!app.auth.isGrant(uri)) return false
        app.main.post {
            val what = waiting
            waiting = null
            if (what == null) {
                // (called off meanwhile, or the app was started anew: a sign-in nobody waits for is not even fetched)
                app.auth.dropGrant()
                say(R.string.handover_lost)
                return@post
            }
            tripFlow.value = Trip.PACKING
            val mine = turn
            app.io.execute {
                val got = runCatching { app.auth.grantFrom(uri) }
                app.main.post {
                    if (mine == turn) got.fold({ pack(what, it) }) { tripFlow.value = if ("denied" in (it as? ApiError)?.message.orEmpty()) Trip.DENIED else Trip.FAILED }
                }
            }
        }
        return true
    }

    /** Spotify's page was closed without an answer. */
    fun leftSpotify() { if (waiting != null) stopGiving() }

    private fun pack(what: Set<Kind>, grant: SpotifyAuth.Grant?) {
        tripFlow.value = Trip.PACKING
        val mine = turn
        fun send(web: SignIns.Web?) = app.io.execute {
            val piece = runCatching { SignIns.pack(what, prefs, app.browse.scrobbler, grant, web) }.getOrNull()
            app.main.post {
                if (mine == turn) {
                    if (piece == null) tripFlow.value = Trip.FAILED
                    else {
                        core().passOn(piece)
                        tripFlow.value = Trip.NONE
                    }
                }
                piece?.fill(0)
            }
        }
        val web = host.web?.takeIf { Kind.WEB in what }
        if (web == null) send(null) else web.read(::send)
    }

    /** The code goes, and with it what was to be given; what was said of the last one, too. */
    fun stopGiving() {
        turn++
        if (waiting != null) { app.auth.dropGrant(); host.closeSpotify() }
        waiting = null
        tripFlow.value = Trip.NONE
        core().cancelPassing()
    }

    // ---------------------------------------------------------------- taking

    /** False: [typed] is not six digits. Else the device that shows it is looked for. */
    fun take(typed: String): Boolean {
        cameFlow.value = null
        return core().takeOver(typed.wire())
    }

    fun stopTaking() {
        cameFlow.value = null
        core().cancelTaking()
    }

    /** The page is left: nothing goes on behind it but the way to Spotify and back, during which the page may be gone. */
    fun leave() {
        if (tripFlow.value != Trip.AT_SPOTIFY) stopGiving()
        stopTaking()
    }

    /** From the core: [piece] is what `from` gave in the exchange [id]. */
    internal fun came(from: Peer, id: String, piece: ByteArray) {
        val of = core()
        app.io.execute {
            val c = runCatching { SignIns.read(piece) }.getOrNull()
            piece.fill(0)
            val took = ArrayList<Kind>()
            val failed = ArrayList(c?.odd.orEmpty())
            fun was(k: Kind, ok: Boolean) { if (ok) took += k else failed += k.key }
            c?.translate?.takeIf { it.isNotEmpty() }?.let { keys -> was(Kind.TRANSLATE, keys.map { (k, v) -> SecureVault.put(prefs, k, v) }.all { it }) }
            val scrobbler = app.browse.scrobbler
            c?.lastfm?.let { was(Kind.LASTFM, scrobbler.takeLastfm(it.key, it.secret, it.session, it.user)) }
            c?.listenBrainz?.let { was(Kind.LISTENBRAINZ, scrobbler.takeListenBrainz(it.token, it.user)) }
            // (asked before anything here goes: a sign-in Spotify refuses costs this device nothing)
            val spotify = c?.spotify?.let { app.auth.tryGrant(it) }
            if (c?.spotify != null) was(Kind.SPOTIFY, spotify != null)
            app.main.post {
                if (Kind.TRANSLATE in took) host.keysCame()
                if (spotify != null) {
                    if (app.auth.loggedIn) host.spotifyGoes()
                    app.auth.take(spotify)
                    host.spotifyCame()
                }
                fun end() {
                    if (took.isNotEmpty()) count(TAKEN)
                    val names = took.map { it.key }
                    cameFlow.value = Came(from.name, names, failed.distinct())
                    of.took(from.id, id, names, failed.distinct().map { it.wire() })
                }
                val session = c?.web
                val web = host.web
                if (session == null) end()
                else if (web == null) { was(Kind.WEB, false); end() }
                else web.put(session) { ok -> app.main.post { was(Kind.WEB, ok); end() } }
            }
        }
    }

    /** From the core: its state is another. */
    internal fun told(p: Passing, t: Taking) {
        if (p is Passing.Done && passingFlow.value !is Passing.Done && p.took.isNotEmpty()) count(SENT)
        passingFlow.value = p
        takingFlow.value = t
    }

    // ---------------------------------------------------------------- the report

    private fun count(k: String) = prefs.edit().putInt(k, prefs.getInt(k, 0) + 1).apply()
    /** For the reports: how often, and nothing else. */
    fun line() = "sign-in handover: sent ${prefs.getInt(SENT, 0)}, taken ${prefs.getInt(TAKEN, 0)}"

    private fun say(id: Int) = Toast.makeText(app, app.getString(id), Toast.LENGTH_LONG).show()

    companion object {
        private const val SENT = "handover_sent"
        private const val TAKEN = "handover_taken"

        /** The kinds as the pages name them, by the names the devices say them by. */
        fun words(c: Context, kinds: List<String>): String = kinds.map { k ->
            when (Kind.entries.firstOrNull { it.key == k }) {
                Kind.SPOTIFY -> c.getString(R.string.handover_spotify)
                Kind.TRANSLATE -> c.getString(R.string.handover_translate)
                Kind.LASTFM -> "Last.fm"
                Kind.LISTENBRAINZ -> "ListenBrainz"
                Kind.WEB -> c.getString(R.string.handover_web)
                null -> c.getString(R.string.handover_unknown)
            }
        }.distinct().joinToString(", ")

        /** How the giving ended, to be read under its button; null: it did not. */
        fun words(c: Context, trip: Trip, p: Passing): String? = when {
            trip == Trip.DENIED -> c.getString(R.string.handover_denied)
            trip == Trip.FAILED -> c.getString(R.string.handover_spotify_failed)
            p is Passing.Done -> listOfNotNull(
                if (p.took.isEmpty()) null else c.getString(R.string.handover_sent, p.name, words(c, p.took)),
                if (p.failed.isEmpty() && p.took.isNotEmpty()) null else c.getString(R.string.handover_sent_failed, p.name, words(c, p.failed)),
            ).joinToString("\n")
            p is Passing.Unsure -> c.getString(R.string.handover_unsure, p.name)
            p == Passing.Expired -> c.getString(R.string.handover_expired)
            p == Passing.Failed -> c.getString(R.string.handover_failed)
            else -> null
        }

        /** How the taking stands or ended; null: nothing was typed yet. */
        fun words(c: Context, t: Taking, came: Came?): String? = when (t) {
            Taking.Idle -> null
            Taking.Looking -> c.getString(R.string.handover_looking)
            is Taking.Came -> if (came == null) c.getString(R.string.handover_putting) else listOfNotNull(
                if (came.took.isEmpty()) null else c.getString(R.string.handover_took, came.name, words(c, came.took)),
                if (came.failed.isEmpty() && came.took.isNotEmpty()) null else c.getString(R.string.handover_took_failed, words(c, came.failed)),
            ).joinToString("\n")
            Taking.NotFound -> c.getString(R.string.handover_not_found)
            Taking.Several -> c.getString(R.string.handover_several)
            Taking.Used -> c.getString(R.string.handover_used)
            Taking.Failed -> c.getString(R.string.handover_failed)
        }
    }
}
