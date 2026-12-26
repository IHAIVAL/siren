package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.ffi.savingBattery
import com.oneuibook.siren.next.lyrics.VideoDevice
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.pregen.Pregen
import com.oneuibook.siren.next.pregen.PregenDevice
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * When the liked songs are made ready ahead on the PC ([Pregen]; the phone leaves this to Android's job scheduler): while Siren
 * is up, in its window or in the tray, every [EVERY_MS], with the PC on mains power, no song playing here and the window not in
 * front. A run that has to stop goes on once it is quiet again, [AGAIN_MS] later at the earliest; until the next one is due the
 * two ask Spotify no more than one run may: its list is still kept then, and [CLIPS] counts the clips of both.
 */
internal class Ahead(private val app: PcApp, private val scope: CoroutineScope) : AutoCloseable, PregenDevice.Here {
    /** Siren's window has the keyboard. */
    @Volatile var front = false

    // (a test has its own)
    var mains: () -> Boolean = { VideoDevice.charging(app) }
    var saving: () -> Boolean = { runCatching { savingBattery() }.getOrDefault(false) }
    var now: () -> Long = System::currentTimeMillis
    var run: (byHand: Boolean, clips: Int, done: (Boolean) -> Unit) -> Boolean = { byHand, clips, done -> Pregen.start(app, byHand, done, clips) }

    private val prefs get() = app.prefs
    private var watch: Job? = null
    private var quiet = 0

    init { PregenDevice.here = this }

    /** Looks once a minute whether to run, some time after the start: that has enough to do. */
    fun start() {
        if (watch != null) return
        watch = scope.launch {
            delay(FIRST_MS)
            while (true) {
                // (Windows is asked for the power off the window's thread)
                withContext(Dispatchers.IO) { look() }
                delay(LOOK_MS)
            }
        }
    }

    /** A look around: a run begins when one is due and it was quiet the last time too. True when it began. */
    fun look(): Boolean {
        if (Pregen.running || !Pregen.enabled(app) || !app.auth.loggedIn || now() < prefs.getLong(NEXT, 0L) || busy()) { quiet = 0; return false }
        if (++quiet < QUIET) return false
        quiet = 0
        return begin(false)
    }

    /** "지금 실행". */
    fun runNow(): Boolean = begin(true)

    private fun begin(byHand: Boolean): Boolean {
        val at = now()
        // (what is left of the clips one run may ask, where this one carries on from one that had to stop)
        val fresh = byHand || at - prefs.getLong(SINCE, 0L) !in 0 until EVERY_MS
        val clips = if (fresh) Pregen.CANVAS_PER_RUN else prefs.getInt(CLIPS, 0)
        val since = if (fresh) at else prefs.getLong(SINCE, 0L)
        val before = Triple(prefs.getLong(NEXT, 0L), prefs.getLong(SINCE, 0L), prefs.getInt(CLIPS, 0))
        // (should Siren be closed meanwhile: it carries on the next time, without clips, as nobody counted them)
        keep(at + AGAIN_MS, since, 0)
        val began = run(byHand, clips) { ended(byHand, since, clips) }
        if (!began) before.let { (next, from, left) -> keep(next, from, left) }
        return began
    }

    private fun ended(byHand: Boolean, since: Long, clips: Int) {
        val cut = !byHand && (Pregen.stopped == Pregen.STOP_BUSY || Pregen.stopped == Pregen.STOP_NETWORK)
        keep(now() + if (cut) AGAIN_MS else EVERY_MS, since, (clips - Pregen.clipsAsked).coerceAtLeast(0))
    }

    private fun keep(next: Long, since: Long, clips: Int) = prefs.edit().putLong(NEXT, next).putLong(SINCE, since).putInt(CLIPS, clips).apply()

    /** Something plays on this PC. (What another device plays is not told while nobody looks, and is no work here.) */
    private fun plays() = app.store.value.let { it.playback.playing && !it.output.elsewhere }

    override val likedFile: File get() = File(app.filesDir, PcApp.LIKED)
    override fun onScreen() = app.visible || plays()
    override fun busy() = (front && app.visible) || plays() || saving() || (Pregen.chargingOnly(app) && !mains())
    // (Spotify's page tells of the clips only who is signed in to it: [makeCanvas])
    override fun canvas() = MediaClips.engine != null && app.spotifyOpen.signedIn.value

    /** For the report: no song. */
    fun line(): String = (if (!Pregen.enabled(app)) "off" else if (Pregen.running) "running, ${Pregen.position} of ${Pregen.total} songs" else "resting") + ", last run " + (Pregen.lastRunLine ?: "none since the start")

    override fun close() {
        watch?.cancel()
        Pregen.stop()
        if (PregenDevice.here === this) PregenDevice.here = null
    }

    companion object {
        const val EVERY_MS = 6 * 3_600_000L
        const val AGAIN_MS = 30 * 60_000L
        private const val FIRST_MS = 5 * 60_000L
        private const val LOOK_MS = 60_000L
        /** So many looks in a row have to find it quiet. */
        const val QUIET = 3
        internal const val NEXT = "pc_ahead_next"
        internal const val SINCE = "pc_ahead_since"
        internal const val CLIPS = "pc_ahead_clips"
    }
}
