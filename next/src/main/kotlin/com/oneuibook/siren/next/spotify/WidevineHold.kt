package com.oneuibook.siren.next.spotify

import android.media.MediaDrm
import android.os.SystemClock
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Android's DRM services, held on to while a hidden page of Spotify's lives: the in-app player's, and the catalog's ([SpotifyOpen]).
 *
 * As the SDK loads, the page's engine asks Android whether it has Widevine, on the app's main thread
 * (`MediaDrm.isCryptoSchemeSupported`). Every such question goes to all of the device's DRM services, and one that runs only
 * while somebody uses it may have to be started for it. Now and then the question then waits a whole second (seen on two
 * emulators); most likely that is how the tablet's player stood still for 1.2 s as it first opened (self test, 3.21.0).
 * While the app holds a [MediaDrm] the services stay up, and the question takes a few ms (numbers: docs/PROGRESS.md).
 *
 * To ask once ahead and let go is not enough: the services leave again a few seconds later, and both waits of a second came
 * after such a question.
 *
 * Each page holds it for itself ([Owner]), and the services are let go of with the last one.
 *
 * Opened on a thread of its own, and nothing waits for it: the page and the song start no later. It opens no session, asks for
 * no key and sees no content.
 */
internal object WidevineHold {
    /** Who holds it, and its name in the self test and the frame record. Each page has its own: one that goes late takes nothing from the next. */
    class Owner(val name: String)

    private val WIDEVINE = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-widevine").apply { isDaemon = true } }
    /** (Tests: a stand-in.) */
    internal var open: () -> AutoCloseable = { MediaDrm(WIDEVINE) }
    /** Only on [io]. */
    private var held: AutoCloseable? = null
    /** Only on [io]. */
    private val owners = LinkedHashSet<Owner>()
    @Volatile private var note = "not held"
    @Volatile private var holds = false
    /** How it stands this moment, in a word or two ("held by player + catalog"): only read, so the frame record may ask at any time. */
    @Volatile var now = "not held"
        private set
    private fun names() = owners.map { it.name }.distinct().joinToString(" + ")

    fun take(owner: Owner) = io.execute {
        owners += owner
        if (held != null) { now = "held by " + names(); return@execute }
        now = "still opening for " + names()
        val t0 = SystemClock.elapsedRealtime()
        val got = runCatching { open() }
        held = got.getOrNull(); holds = held != null
        note = got.exceptionOrNull()?.let { "not held (" + it.javaClass.simpleName + ")" } ?: "held, opened in ${SystemClock.elapsedRealtime() - t0} ms"
        now = if (holds) "held by " + names() else note
    }

    fun letGo(owner: Owner) = io.execute {
        if (!owners.remove(owner)) return@execute
        val h = held ?: return@execute
        if (owners.isNotEmpty()) { now = "held by " + names(); return@execute }
        held = null; holds = false; note = "let go"; now = "not held"
        runCatching { h.close() }
    }

    /** (Tests: once all that was asked is done.) */
    internal fun after(then: () -> Unit) = io.execute(then)

    /** The Debug switch that has the catalog page do without, where it is on. */
    private fun refused() = if (SpotifyOpen.refusesDrm()) "; refused in the catalog page (Debug switch)" else ""

    /** The self test's line, and what the page's question would take now (asked only while held, since a question starts those services). Not the main thread. */
    fun line(): String {
        if (!holds) return "Widevine: $note" + refused()
        val by = now
        val t0 = SystemClock.elapsedRealtimeNanos()
        val has = runCatching { MediaDrm.isCryptoSchemeSupported(WIDEVINE) }.getOrNull()
        return "Widevine: $note; $by; asked now: $has in ${(SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000} ms" + refused()
    }
}
