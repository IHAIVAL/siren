package com.oneuibook.siren.next.local

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.system.Os
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.PipeCame
import com.oneuibook.siren.next.core.ffi.PipeEvents
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.output.WiredLossless
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * What another program plays, heard as the on-device songs are: Spotify's Soloist writes its sound into a named pipe, the
 * core mixes it as it comes and [SongOut] sends it out (docs/SOLOIST_PHONE_SIREN_PLAN.md 4). It is only ever in memory.
 * It sounds by itself whenever there is something to be heard, unless Siren holds it ([pause]). One for each run of the
 * program; opening another lets the one before go.
 */
class PipeVoice private constructor(private val prefs: SharedPreferences, private val told: Told) {
    /** Told on the main thread, nothing any more after [release]. */
    interface Told {
        /** There is something to be heard from now on (held or not), or nothing for now. */
        fun flows(on: Boolean) {}
        /** The pipe lost its step or can't be read, or the phone gives no output: this voice is over, and so is the program's run. */
        fun failed(why: String) {}
        /** What comes is in a format Siren does not take ([why] names it): as above, and no other run would do better. */
        fun unsupported(why: String) {}
    }

    /** Taken before [SongOut]'s, and by the core's thread too. */
    private val lock = Any()
    // ---- under [lock]
    private var voice: SoundVoice? = null
    private var flows = false
    private var held = false
    private var gone = false
    /** A fade to nothing is over then ([SystemClock.elapsedRealtime]). */
    private var silentAt = Long.MAX_VALUE

    /** The level Spotify's own volume bar gives this device, as a factor for the samples. */
    @Volatile var volume = 1f
        private set

    /** It is one of the songs that sound now. */
    @Volatile internal var sounds = false
        private set
    private val broke: () -> Unit = { over { failed("no output") } }

    private fun tell(what: Told.() -> Unit) { MAIN.post { if (!synchronized(lock) { gone }) told.what() } }

    private fun over(what: Told.() -> Unit) {
        synchronized(lock) { flows = false; sound() }
        away()
        tell(what)
    }

    /** From the core's own thread that reads the pipe, or the output's. */
    private inner class Events : PipeEvents {
        override fun ready() { runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) } }
        override fun flows(on: Boolean) {
            // (that it flows may be told again: the output may have come to rest in between)
            val new = synchronized(lock) { (flows != on).also { flows = on; sound() } }
            if (new) tell { flows(on) }
        }
        override fun flushed() { synchronized(lock) { voice?.let { SongOut.moved(it) } } }
        override fun ended() {
            synchronized(lock) {
                // (more may have come while this was on its way)
                if (gone || voice?.came()?.flows != false) return
                flows = false
                // (all of it was heard: the output comes to rest by itself)
                sounds = false
            }
            tell { flows(false) }
        }
        override fun failed(why: String) = over { failed(why) }
        override fun unsupported(why: String) = over { unsupported(why) }
    }

    private fun sound() {
        val v = voice ?: return
        val on = flows && !held && !gone
        if (on) {
            val first = !sounds
            sounds = true
            if (now === this) _plays.value = true
            SongOut.play(v, own = true, look = first)
        } else if (sounds) {
            sounds = false
            val at = SystemClock.elapsedRealtime() < silentAt && !SongVoice.anySounds()
            SongOut.pause(v, now = at)
            // (thrown away just before: what the output holds is the sound of before, and it starts with the new one again)
            if (at && v.positionMs(SongOut.heard()) == 0uL) { v.seek(0uL); SongOut.moved(v) }
        }
    }

    /** Held by Siren: silent at once, whatever still comes; what is not heard yet stays (the program waits) until [play]. */
    fun pause() = synchronized(lock) { held = true; sound() }

    /** Not held any more: it sounds as soon as there is something to be heard. */
    fun play() = synchronized(lock) { held = false; sound() }

    /** Spotify's volume bar for this device was moved ([volume]): 1 leaves the samples as they are. */
    fun setVolume(k: Float) = synchronized(lock) { volume = k.coerceIn(0f, 1f); levels() }

    /**
     * As [Voice.fade], over this voice's levels: how long it takes, in ms. In [WiredLossless]' mode there are no fades: the
     * voice is at its own level, and 0 says that nothing is to be waited for.
     */
    fun fade(curve: FadeCurve, from: Float?, to: Float, ms: Int): Int = synchronized(lock) {
        val off = WiredLossless.acting
        silentAt = if (to == 0f && !off) SystemClock.elapsedRealtime() + ms - FADE_SLACK_MS else Long.MAX_VALUE
        if (off) voice?.fade(FadeCurve.SMOOTH, null, 1f, 0u) else voice?.fade(curve, from, to, ms.toUInt())
        if (off) 0 else ms
    }

    /** Balance and the sleep timer, as for the user's own songs (these have no ReplayGain); the volume bar is the user's own hand. */
    private fun levels() {
        val (l, r) = if (WiredLossless.acting) floatArrayOf(1f, 1f) else LocalSound.channelGains(LocalSound.balance(prefs)).also { it[0] *= timer; it[1] *= timer }
        voice?.gain(l * volume, r * volume)
    }

    /** What came so far; null once it is let go. */
    fun came(): PipeCame? = synchronized(lock) { voice?.came() }

    /** How much was heard since the last time everything was thrown away (a seek or another song), in ms. */
    fun heardMs(): Long = synchronized(lock) { voice?.positionMs(SongOut.heard())?.toLong() ?: 0L }

    /** Another song comes through the pipe: an output that another app chose meanwhile is asked for again, as between two songs of one's own. */
    fun nextSong() { if (WiredLossless.next()) SongOut.recheck() }

    /** Spotify's songs on this phone come another way from here on, until this one sounds again. */
    fun away() { if (now === this) _plays.value = false }

    fun release() {
        synchronized(lock) {
            if (gone) return
            gone = true
            flows = false
            sounds = false
            SongOut.broken -= broke
            voice?.let { it.release(); SongOut.moved(it); it.destroy() }
            voice = null
        }
        away()
        if (now === this) now = null
    }

    companion object {
        private val MAIN = Handler(Looper.getMainLooper())
        private const val FADE_SLACK_MS = 20
        private const val OWNER_ONLY = 384 // 0600

        /** The one there is. */
        @Volatile internal var now: PipeVoice? = null
            private set
        private val _plays = MutableStateFlow(false)
        /** Spotify's songs on this phone are heard through [now]: one sounds, or it was the last one that did (paused). */
        val plays: StateFlow<Boolean> = _plays

        /** The sleep timer's level. */
        @Volatile private var timer = 1f

        /** Tests: the JVM's Android makes no named pipes. */
        internal var make: (File) -> Unit = { Os.mkfifo(it.path, OWNER_ONLY) }

        /**
         * A voice for what is written into [pipe] from now on: a new named pipe is made there, before the program is started
         * with it. [ahead]: the file of one number (SLR_PULSE_AHEAD) the core keeps up to date.
         */
        fun open(c: Context, pipe: File, ahead: File?, told: Told): PipeVoice {
            SongOut.attach(c)
            now?.release()
            val v = PipeVoice(c.getSharedPreferences("siren", Context.MODE_PRIVATE), told)
            now = v
            // (one that can't be made is told as one that can't be read)
            runCatching { pipe.delete(); make(pipe) }
            synchronized(v.lock) {
                SongOut.broken += v.broke
                v.voice = SongOut.engine.openPipe(pipe.path, ahead?.path, v.Events())
                v.levels()
            }
            return v
        }

        /** The sleep timer lowers what plays to [k] of itself. */
        fun setLevel(k: Float) { timer = k.coerceIn(0f, 1f); soundChanged() }

        /** The balance, or what [WiredLossless] does, changed. */
        fun soundChanged() { now?.run { synchronized(lock) { levels() } } }
    }
}
