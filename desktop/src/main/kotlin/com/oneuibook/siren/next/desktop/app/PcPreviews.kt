package com.oneuibook.siren.next.desktop.app

import android.os.SystemClock
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcVoices
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.preview.EngineVoice
import com.oneuibook.siren.next.preview.PreviewClip
import com.oneuibook.siren.next.preview.PreviewSound
import com.oneuibook.siren.next.preview.PreviewVoice

/**
 * The preview feed's sound on this PC: voices of the core's engine that the player does not have ([PcVoices]). Windows lets every
 * app sound beside the others, so only the output's going takes it away ([outputGone]). On the window's thread.
 */
internal class PcPreviews(private val app: PcApp) : PreviewSound {
    private var lost: ((PreviewSound.Lost) -> Unit)? = null
    /** How the last ones came, for the report: from where and how fast, not of which song. */
    private val came = ArrayDeque<String>()

    override fun take(lost: (PreviewSound.Lost) -> Unit): Boolean { this.lost = lost; return true }
    override fun letGo() { lost = null }

    /** The output could not be opened, or was pulled out: the preview stands, and the player's song does not go on by itself elsewhere. */
    fun outputGone() { lost?.invoke(PreviewSound.Lost.FOR_GOOD) }

    override fun open(clip: PreviewClip): PreviewVoice? {
        val voice = when (clip) {
            is PreviewClip.Public -> app.voices.preview(clip.url)
            is PreviewClip.Ytm -> app.ytmVoice(clip.videoId)
            is PreviewClip.Mine -> app.voiceOf(clip.song)
        } ?: return null
        val from = when (clip) { is PreviewClip.Public -> "spotify's 30 s"; is PreviewClip.Ytm -> "youtube music"; is PreviewClip.Mine -> "own file" }
        return Told(from, EngineVoice(voice, { ms, what -> app.main.postDelayed(what, ms) }) { LocalSound.channelGains(LocalSound.balance(app.prefs)) })
    }

    fun line(): String = came.joinToString(" | ").ifEmpty { "none" }

    private inner class Told(private val from: String, private val v: PreviewVoice) : PreviewVoice by v {
        override fun prepare(at: Long, ready: () -> Unit, ended: () -> Unit, failed: () -> Unit) {
            val since = SystemClock.elapsedRealtime()
            fun tell(how: String) { came += "$from $how"; if (came.size > KEPT) came.removeFirst() }
            v.prepare(at, { tell("${SystemClock.elapsedRealtime() - since} ms"); ready() }, ended, { tell("failed"); failed() })
        }
    }

    private companion object { const val KEPT = 8 }
}
