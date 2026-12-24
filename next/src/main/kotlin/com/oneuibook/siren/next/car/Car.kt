package com.oneuibook.siren.next.car

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.SessionError
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.PlayActions
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Shelves
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import java.util.concurrent.ConcurrentLinkedDeque

/**
 * Android Auto (docs/ANDROID_AUTO_PLAN.md): the app's side of the car's screen. Nothing of it runs until a checked caller
 * connects to the playback service ([CarLibrary]); connecting plays nothing and asks nothing of any source. Main thread,
 * but the lists' reads.
 */
class Car(private val app: SirenApp) : CarDesk.Port {
    val pkg: String = app.packageName
    var callers = CarCallers(app)
        internal set // (the tests: no phone app there is signed by Google)
    private val prefs = app.getSharedPreferences("car", Context.MODE_PRIVATE)
    private val last = LastHere(prefs)
    val shelf: CarShelf by lazy {
        CarShelf(app, app.browse, Shelves(app, app.browse, object : PlayActions(app) {
            override fun openPlayer() {}
            override fun login() {}
        })) { desk.next() }
    }
    val desk: CarDesk by lazy { CarDesk(this, shelf, last) }

    /** The checked callers connected now. */
    private val here = HashSet<String>()
    /** What Android Auto says of itself: 0, no car; null, not known. */
    private var projecting: Int? = null
    private var was = false
    private var session: MediaLibrarySession? = null

    /** A checked caller is there: songs can be picked from outside. */
    val heard: Boolean get() = here.isNotEmpty()
    /** The car is on: Android Auto looks through the library, and has a car. */
    val on: Boolean get() = CarCallers.AUTO in here && projecting != 0

    // ---- the service

    fun opened(s: MediaLibrarySession) { session = s }

    /** The checked caller [caller] connects. */
    fun connected(caller: String) {
        app.dormant.wake("car")
        if (!here.add(caller)) return
        if (caller == CarCallers.AUTO) watch()
        look()
        // (that songs can be picked is said by the session)
        app.main.post { app.sessionPlayer.changed() }
    }

    /** The service ends. */
    fun closed() {
        session = null
        here.clear()
        projecting = null
        if (watching) { watching = false; runCatching { app.unregisterReceiver(news) } }
        look()
    }

    private fun look() {
        if (on == was) return
        was = on
        // (the car takes the phone's sound by itself; an output picked for this phone's own songs would keep them out of it)
        if (on) app.routes.release() else { desk.left(); app.io.execute { CarArt.forget(app) } }
        // (a device this phone only found playing is the phone's to show, not the car's, plan 5.1. The car going may be
        // the service's own end: looked at after it)
        if (on) app.sessionAgain() else app.main.post { app.sessionAgain() }
        app.dormant.look()
    }

    // ---- is there a car (the way androidx.car.app's CarConnection asks)

    private var watching = false
    private val news = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = ask() }

    private fun watch() {
        if (!watching) watching = runCatching { app.registerReceiver(news, IntentFilter(CHANGED), if (Build.VERSION.SDK_INT >= 33) Context.RECEIVER_EXPORTED else 0) }.isSuccess
        ask()
    }

    private fun ask() {
        app.io.execute {
            val n = runCatching {
                app.contentResolver.query(Uri.parse(STATE), arrayOf(COLUMN), null, null, null)?.use { if (it.moveToFirst()) it.getInt(it.getColumnIndexOrThrow(COLUMN)) else null }
            }.getOrNull()
            app.main.post { if (CarCallers.AUTO in here) { projecting = n; look() } }
        }
    }

    // ---- lists

    /** The last lists read, how long each took, for the self test. */
    private val reads = ConcurrentLinkedDeque<String>()

    /** The list [id], read on its own thread, made into [make]'s; [done] there. */
    fun <T> list(id: String, make: (List<CarShelf.Row>) -> List<T>, done: (List<T>) -> Unit) {
        val t0 = SystemClock.elapsedRealtime()
        reader.execute {
            val p = runCatching { shelf.page(id) }.getOrElse { CarShelf.Page(emptyList(), app.getString(R.string.load_failed)) }
            val l = runCatching { make(p.rows) }.getOrDefault(emptyList())
            reads.addLast(kindOf(id) + " " + (SystemClock.elapsedRealtime() - t0) + " ms " + l.size + " rows")
            while (reads.size > 12) reads.pollFirst()
            done(l)
            // (an empty list says why)
            if (l.isEmpty() && p.note.isNotEmpty()) app.main.post { tell(p.note) }
        }
    }
    /** (no names of lists or songs in the self test: only what kind of list it was) */
    private fun kindOf(id: String) = CarShelf.TABS.indexOf(id).let { if (it >= 0) "tab " + (it + 1) else "list" }
    private val reader by lazy {
        java.util.concurrent.ThreadPoolExecutor(4, 4, 30, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { r -> Thread(r, "siren-car") }
            .apply { allowCoreThreadTimeOut(true) }
    }

    /** The picture of a row for the app [to]: its own, else its icon. */
    fun picture(r: CarShelf.Row, tab: Boolean, to: String): Uri? =
        r.image?.takeIf { !tab && it.isNotEmpty() }?.let { CarArt.give(app, it, to) } ?: CarArt.icon(app, r.icon ?: BIcon.NOTE, tile = !tab, to = to)

    /** What the tabs show is another source's now, or the first tab's place moved on: the car reads them again. */
    private fun again(tabs: List<String>) { if (heard) session?.let { s -> tabs.forEach { s.notifyChildrenChanged(it, CarShelf.SHOWN, null) } } }
    private var shown: List<Any?>? = null
    private var place: String? = null

    /** The player's state, or what the phone's pages show, changed. */
    fun follow() {
        val s = app.store.value
        if (s.track != null && s.playback.playing && !s.output.remote && !app.link.remote.on) last.played(s)
        if (!heard) { shown = null; return }
        desk.follow(s)
        val b = app.browse
        val now = listOf(b.mode, b.loggedIn(), com.oneuibook.siren.next.ytm.YtmAuth.signedIn)
        val at = s.context.uri ?: s.context.name
        if (shown != null && shown != now) again(CarShelf.TABS) else if (shown != null && place != at) again(listOf(CarShelf.HOME_TAB))
        shown = now
        place = at
    }

    // ---- the session

    /** The state as the session shows it: no song while this phone is only another device's remote (b83 item 11's rule, plan 5.1). */
    override fun shows(s: PlayerState): Boolean = app.shows(s)

    /** The session's id for the playing song while a car looks (its "now playing" mark). */
    fun idOf(t: Track): String? = if (on) desk.idOf(t) else null

    /** ▶ with no song shown, [from] whom: the car goes on with the last one. false: not the car's. */
    fun play(from: String?): Boolean {
        if (!heard || !(on || from in here)) return false
        desk.resume()
        return true
    }

    // ---- what the desk asks

    override val state: PlayerState get() = app.store.value
    override fun here() {
        if (app.link.remote.on) app.link.remote.end(true)
        app.spotify.playNextHere()
    }
    override fun toggle() = app.play.toggle()
    override fun play(l: LastHere.Last) {
        val uri = "spotify:track:" + l.track.substringAfter(':')
        if (l.place.startsWith("spotify:")) app.play.playContext(l.place, uri, listOf(uri), 0) else app.play.playUris(listOf(uri), 0)
    }
    override fun clock(): Long = SystemClock.elapsedRealtime()
    override fun later(ms: Long, f: () -> Unit) { app.main.postDelayed(f, ms) }
    override fun <T> read(f: () -> T, then: (T) -> Unit) = reader.execute { val r = f(); app.main.post { then(r) } }
    override fun changed() = app.sessionPlayer.changed()
    override fun tell(what: Int) = tell(app.getString(what))

    /** A word on the car's screen (Android Auto shows the session's error text for a moment). */
    fun tell(text: String) { if (heard) runCatching { session?.sendError(SessionError(SessionError.ERROR_UNKNOWN, text)) } }

    /** The app says [text] on the phone's screen: on the car's too, when it is about a song picked there. */
    fun said(text: String) { if (heard && desk.asked()) { desk.failed(); tell(text) } }

    /** A play that found no device: with no page of Siren's to play in, the phone has to be opened once. */
    fun noDevice(): String? = if (heard && desk.asked() && !SpotifyWebDevice.ready) app.getString(R.string.car_open_phone) else null

    // ---- the in-app player without a window (plan 4.1)

    /** Settings > 디버그 (test app only, until a phone has shown that it plays): the in-app Spotify player is started from the car. */
    var alone: Boolean
        get() = BuildConfig.TEST_APP && prefs.getBoolean(ALONE, true)
        set(v) { prefs.edit().putBoolean(ALONE, v).apply() }

    /** Where the page may be made with no window of Siren's open; null: nowhere. */
    fun pageHome(): Context? = if (on && alone && app.auth.loggedIn && app.auth.hasScope("streaming")) app else null

    /** What became of the last page made so: kept, since the self test is asked for later on the phone's screen. */
    fun noteAlone(what: String) = prefs.edit().putString(ALONE_LAST, java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date()) + " " + what).apply()

    // ---- the self test

    /** One line for the list, and the rest under it. */
    fun report(): Pair<String, String> {
        val sb = StringBuilder()
        sb.append("callers:")
        callers.answers().ifEmpty { null }?.forEach { sb.append("\n  ").append(it.pkg).append(": ").append(if (it.ok) "let in" else "empty list").append(" (").append(it.why).append(")")
            .append(if (it.print.isEmpty()) "" else "\n    certificate " + it.print) } ?: sb.append(" none since the app started")
        sb.append("\ncar connected: ").append(on).append(", Android Auto says: ").append(projecting ?: "nothing")
        sb.append("\nlists read (last 12): ").append(reads.toList().ifEmpty { listOf("none") }.joinToString(" | "))
        sb.append("\npictures handed over: ").append(CarArt.served).append(", refused or not read: ").append(CarArt.missed)
        sb.append("\nin-app Spotify player without a window: ").append(if (alone) "allowed" else "off").append(", last: ").append(prefs.getString(ALONE_LAST, null) ?: "never made")
        return (if (on) "connected" else if (callers.answers().any { it.pkg == CarCallers.AUTO && it.ok }) "was connected" else "not connected since the app started") to sb.toString()
    }

    private companion object {
        const val ALONE = "alone"
        const val ALONE_LAST = "alone_last"
        const val STATE = "content://androidx.car.app.connection"
        const val COLUMN = "CarConnectionState"
        const val CHANGED = "androidx.car.app.connection.action.CAR_CONNECTION_UPDATED"
    }
}
