package com.oneuibook.siren.next.spotify

import android.media.MediaDrm
import android.os.SystemClock
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Android's DRM services, held on to while the in-app player's page lives.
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
 * Opened on a thread of its own, and nothing waits for it: the page and the song start no later. It opens no session, asks for
 * no key and sees no content.
 */
internal object WidevineHold {
    private val WIDEVINE = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-widevine").apply { isDaemon = true } }
    /** (Tests: a stand-in.) */
    internal var open: () -> AutoCloseable = { MediaDrm(WIDEVINE) }
    /** Only on [io]. */
    private var held: AutoCloseable? = null
    @Volatile private var note = "not held"
    @Volatile private var holds = false

    fun take() = io.execute {
        if (held != null) return@execute
        val t0 = SystemClock.elapsedRealtime()
        val got = runCatching { open() }
        held = got.getOrNull(); holds = held != null
        note = got.exceptionOrNull()?.let { "not held (" + it.javaClass.simpleName + ")" } ?: "held, opened in ${SystemClock.elapsedRealtime() - t0} ms"
    }

    fun letGo() = io.execute {
        val h = held ?: return@execute
        held = null; holds = false; note = "let go"
        runCatching { h.close() }
    }

    /** (Tests: once all that was asked is done.) */
    internal fun after(then: () -> Unit) = io.execute(then)

    /** The self test's line, and what the page's question would take now (asked only while held, since a question starts those services). Not the main thread. */
    fun line(): String {
        if (!holds) return "Widevine: $note"
        val t0 = SystemClock.elapsedRealtimeNanos()
        val has = runCatching { MediaDrm.isCryptoSchemeSupported(WIDEVINE) }.getOrNull()
        return "Widevine: $note; asked now: $has in ${(SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000} ms"
    }
}
