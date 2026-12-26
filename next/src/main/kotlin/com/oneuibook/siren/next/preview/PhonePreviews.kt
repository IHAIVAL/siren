package com.oneuibook.siren.next.preview

import android.media.AudioManager
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalFocus
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.SongVoice
import com.oneuibook.siren.next.local.Voice
import java.io.File
import java.util.concurrent.Executor

/**
 * The preview feed's sound on a phone: a voice of the core's engine that the player's brain does not have, and an audio
 * focus of its own, so that another app's sound stops it as it stops the player (and goes on after it).
 */
class PhonePreviews(
    private val opens: (PreviewClip) -> Voice?,
    focus: ((Int) -> Unit, () -> Unit) -> Focus,
    /** Runs a block after some ms on the main thread. */
    private val later: (Long, () -> Unit) -> Unit,
    /** The levels of the two channels, the user's balance. */
    private val balance: () -> FloatArray = { floatArrayOf(1f, 1f) },
    /** The headphones did not go: the app itself is switching the output. */
    private val switching: () -> Boolean = { false },
) : PreviewSound {
    private var lost: ((PreviewSound.Lost) -> Unit)? = null
    private val focus = focus({ change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> lost?.invoke(PreviewSound.Lost.FOR_GOOD)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> lost?.invoke(PreviewSound.Lost.FOR_NOW)
        }
    }, { if (!switching()) lost?.invoke(PreviewSound.Lost.FOR_GOOD) })

    override fun take(lost: (PreviewSound.Lost) -> Unit): Boolean = focus.request().also { this.lost = if (it) lost else null }
    override fun letGo() { lost = null; focus.abandon() }

    override fun open(clip: PreviewClip): PreviewVoice? = opens(clip)?.let(::Heard)

    private inner class Heard(private val v: Voice) : PreviewVoice {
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

    companion object {
        /**
         * For the self test: whether [url]'s 30 seconds open in the engine, with how long they are, in ms; null: they do
         * not. Nothing is heard. A worker thread.
         */
        internal fun opens(app: SirenApp, url: String): Long? {
            val came = java.util.concurrent.CompletableFuture<Long?>()
            var v: Voice? = null
            app.main.post {
                v = SongVoice.openPreview(app, url)
                v?.prepare(0, false, { came.complete(v?.duration) }, {}, { came.complete(null) }) ?: came.complete(null)
            }
            return runCatching { came.get(15, java.util.concurrent.TimeUnit.SECONDS) }.getOrNull().also { app.main.post { v?.release() } }
        }

        /** The feed of [app], with the phone's own sound. */
        internal fun feed(app: SirenApp, io: Executor, switching: () -> Boolean): PreviewFeed {
            val sound = PhonePreviews(
                opens = { c ->
                    when (c) {
                        is PreviewClip.Public -> SongVoice.openPreview(app, c.url)
                        is PreviewClip.Ytm -> SongVoice.openYtm(app, c.videoId, io)
                        is PreviewClip.Mine -> c.song.net?.let { SongVoice.openNet(app, io, app.net, it) } ?: SongVoice.open(app, c.song)
                    }
                },
                focus = { changed, noisy -> LocalFocus(app, changed, noisy, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) },
                later = { ms, what -> app.main.postDelayed(what, ms) },
                balance = { LocalSound.channelGains(LocalSound.balance(app.browse.prefs)) },
                switching = switching,
            )
            return PreviewFeed.of(app, sound)
        }
    }
}
