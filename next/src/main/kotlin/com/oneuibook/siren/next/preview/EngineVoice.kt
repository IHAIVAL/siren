package com.oneuibook.siren.next.preview

import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.local.Voice

/** One preview heard with a voice [v] of the core's engine, as the player's own are, on the phone and on the PC. Main thread. */
class EngineVoice(
    private val v: Voice,
    /** Runs a block after some ms on the main thread. */
    private val later: (Long, () -> Unit) -> Unit,
    /** The levels of the two channels, the user's balance. */
    private val balance: () -> FloatArray,
) : PreviewVoice {
    /** Counts what is asked, so that a pause waiting for its fade is dropped by the play after it. */
    private var asked = 0
    private var gone = false

    override fun prepare(at: Long, ready: () -> Unit, ended: () -> Unit, failed: () -> Unit) {
        v.prepare(at, false, ready, ended, failed)
        balance().let { v.setVolume(it[0], it[1]) }
    }

    override fun play(fadeMs: Int) {
        if (gone) return
        asked++
        v.fade(FadeCurve.SMOOTH, if (v.playing) null else 0f, 1f, fadeMs)
        v.start()
    }

    override fun pause(fadeMs: Int) { if (!gone) fadeOut(fadeMs) { v.pause() } }

    private fun fadeOut(ms: Int, then: () -> Unit) {
        val n = ++asked
        if (ms <= 0 || !v.playing) { then(); return }
        v.fade(FadeCurve.SMOOTH, null, 0f, ms)
        later(ms.toLong()) { if (n == asked) then() }
    }

    override fun seek(ms: Long) = v.seekTo(ms)
    override val position: Long get() = v.position
    override val duration: Long get() = v.duration

    override fun release(fadeMs: Int) {
        if (gone) return
        gone = true
        fadeOut(fadeMs) { v.release() }
    }
}
