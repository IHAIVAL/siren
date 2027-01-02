package com.oneuibook.siren.next.local

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import com.oneuibook.siren.next.core.ffi.SoundEngine
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.output.ExactTest
import com.oneuibook.siren.next.output.HardwareOut
import com.oneuibook.siren.next.output.WiredLossless
import com.sun.jna.Native
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Where the on-device songs sound, and Spotify's that come through [PipeVoice]: the core mixes them ([SoundEngine]) and a
 * thread of its own keeps one AudioTrack filled with that. The track has the songs' own rate and is opened again when it changes; it stands still while nothing plays.
 * Every song goes through the same audio session, so the phone's equalizer takes them all; only in [WiredLossless]' mode the
 * track has one of its own that no equalizer is told of.
 */
object SongOut {
    /** What is mixed and not heard yet: at least this, more when the phone was too slow for it, at most [ROOM_MS]. */
    private const val AHEAD_MS = 120
    private const val ROOM_MS = 500
    /** The first sound does not wait for more than this. */
    private const val START_MS = 40
    private const val BLOCK_MS = 20
    private const val LOOK_MS = 40L
    /** The way from the track to the ear is measured this often, and is never this long. */
    private const val MEASURE_MS = 500L
    private const val FAR_MS = 1000
    /** Silence before the first sound of an output opened by [WiredLossless]: a DAC that changes its rate swallows some. */
    private const val LEAD_MS = 150

    private val main = Handler(Looper.getMainLooper())
    val engine: SoundEngine by lazy { SoundEngine(48_000u) }

    private lateinit var app: Context
    private val lock = Object()
    // ---- all of these under [lock]
    private var thread: Thread? = null
    private var track: AudioTrack? = null
    private var rate = 48_000
    /** The track is to run; false: it stands still, and [heldFor] says for which song's pause (null: nothing was left to play). */
    private var running = false
    private var heldFor: SoundVoice? = null
    private var awake: PowerManager.WakeLock? = null
    /** The engine's frame that is the track's first, and the track's frames taken in and played (its own count wraps around). */
    private var base = 0L
    private var written = 0L
    private var played = 0L
    private var lastHead = 0
    /** Frames between the track's count and the ear. */
    private var way = 0L
    private var measured = 0L
    private var told = 0L
    /** What the track had no room for. */
    private val block: ByteBuffer = ByteBuffer.allocateDirect(192_000 / 1000 * BLOCK_MS * FRAME).order(ByteOrder.nativeOrder())
    private val address: ULong by lazy { com.sun.jna.Pointer.nativeValue(Native.getDirectBufferPointer(block)).toULong() }
    /** The songs go on at another rate: when what the track holds was heard, it is opened again. */
    private var nextRate = 0
    private var changeBy = 0L
    /** It is to be opened otherwise ([WiredLossless]), at the rate it has: when what it holds was heard, as above. */
    private var change = false
    /** Something [WiredLossless] goes by may have changed. */
    private var again = false
    /** The last song started is one of the user's own, a file or a music server's, or came through [PipeVoice]. */
    private var own = false
    private var last: SoundVoice? = null
    /** The track's first frames are silence, not the engine's: how many, and how many of them it has not taken yet. */
    private var lead = 0L
    private var leadLeft = 0L
    /** The engine's frame after the last one that was not a song's sample as it was decoded. */
    private var touched = 0L
    /** The engine's frame from which on nothing plays; -1: something does. */
    private var quietFrom = -1L
    private var underruns = 0
    /** The same of all tracks so far (for the user's copy of the state). */
    @Volatile var breaks = 0
        private set
    /** Counts the tracks opened. */
    private var turn = 0
    /** The track was opened in [WiredLossless]' mode. */
    private var wired = false

    private const val FRAME = 8
    internal val MUSIC: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val SILENCE: ByteBuffer = ByteBuffer.allocateDirect(192_000 / 1000 * BLOCK_MS * FRAME)

    @Volatile private var preferred: AudioDeviceInfo? = null

    /** 3.7.4: told on the main thread when the sound moved to another output. */
    @Volatile var routed: (() -> Unit)? = null
        set(value) { field = value; LocalVoice.routed = value }

    /** The output could not be opened: told on the main thread, for the songs that wait for it. */
    internal val broken = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    fun attach(c: Context) { if (!::app.isInitialized) app = c.applicationContext }

    /** The session of the wired lossless mode's tracks: told to no equalizer. */
    private val alone: Int by lazy { (app.getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId() }

    /**
     * [voice] plays from here on; the output runs. [own]: one of the songs [WiredLossless] is for, the user's own or
     * [PipeVoice]'s; [look]: whether it is may have changed since the last one.
     */
    internal fun play(voice: SoundVoice, own: Boolean, look: Boolean = false): Unit = synchronized(lock) {
        if (look || own != this.own || (voice !== last && WiredLossless.next())) again = true
        this.own = own
        last = voice
        if (heldFor != null && heldFor !== voice) forget()
        heldFor = null
        voice.play()
        // (also while it still runs out the song before: it would come to rest under this one)
        quietFrom = -1
        if (running) return
        running = true
        wake(true)
        runCatching { track?.play() }
        // (paused before it could be seen how the output was opened)
        if (wired && track != null) HardwareOut.look()
        if (thread == null) thread = Thread(::feed, "siren-output").apply { isDaemon = true; start() }
        lock.notifyAll()
    }

    /** [voice] pauses; with [now], at once and to the frame: the output stands still with what it holds and goes on there. */
    internal fun pause(voice: SoundVoice, now: Boolean): Unit = synchronized(lock) {
        if (now && running) {
            runCatching { track?.pause() }
            running = false
            heldFor = voice
            wake(false)
        }
        voice.pause()
    }

    /** [voice] went elsewhere or was let go: what the output, standing still, holds of it is not played any more. */
    internal fun moved(voice: SoundVoice): Unit = synchronized(lock) { if (heldFor === voice) { forget(); heldFor = null } }

    /** A song went to the phone's own player: the output is not kept as [WiredLossless] had it for the one before. */
    internal fun elsewhere(): Unit = synchronized(lock) { if (own) { own = false; recheck() } }

    /** [WiredLossless]: what it goes by may have changed. The output's thread looks, and opens it anew where it did. */
    internal fun recheck(): Unit = synchronized(lock) { again = true; lock.notifyAll() }

    /** [ExactTest] is to have the output's device for a moment: the output, standing still, is let go. False: it runs. */
    internal fun aside(): Boolean = synchronized(lock) { if (running) false else { if (track != null) rest(); true } }

    /** Where Siren itself sends the on-device songs; null: where the phone does. */
    internal fun sentTo(): AudioDeviceInfo? = preferred

    /** The song that sounds has gone out as it was decoded for half a second and more; null: none sounds. */
    fun untouched(): Boolean? = synchronized(lock) { track?.takeIf { running && quietFrom < 0 }?.let { plainNow() } }

    private fun plainNow() = heardNow() - touched > rate / 2

    /** How many of the engine's frames were heard. */
    fun heard(): ULong = synchronized(lock) { heardNow() }.toULong()

    /**
     * b83 item 12: the on-device songs, and the ones opened later, play to [d] (null: where the system says). False when it
     * was refused.
     */
    fun prefer(d: AudioDeviceInfo?): Boolean {
        preferred = d
        WiredLossless.look()
        val taken = synchronized(lock) { track?.let { t -> runCatching { t.setPreferredDevice(d) }.getOrDefault(false) || !running } ?: true }
        return LocalVoice.prefer(d) && taken
    }

    /** 3.7.4: where the on-device song playing now really goes; null when none plays or the system does not say. */
    fun playsTo(): AudioDeviceInfo? =
        synchronized(lock) { track?.takeIf { running && quietFrom < 0 }?.let { runCatching { it.routedDevice }.getOrNull() } } ?: LocalVoice.playsTo()

    /** The frames a second of the output while a song sounds through it; 0 when none does. Only read (the signal path page). */
    fun rateNow(): Int = synchronized(lock) { track?.takeIf { running && quietFrom < 0 }?.let { t -> runCatching { t.sampleRate }.getOrNull() } ?: 0 }

    /** How the track of the song that sounds was opened, for [HardwareOut] to ask in the same way; null: none sounds. */
    fun asking(): HardwareOut.Ask? = synchronized(lock) {
        track?.takeIf { running && quietFrom < 0 }?.let { t ->
            // (Android itself makes a track with room for this much a power saving one)
            runCatching { HardwareOut.Ask(turn, t.sampleRate, t.audioSessionId, preferred?.id ?: 0, t.performanceMode == AudioTrack.PERFORMANCE_MODE_POWER_SAVING, t.routedDevice?.id ?: 0, wired) }.getOrNull()
        }
    }

    /** The formats the core did not read, for the self test: how many songs went to the phone's own player and why. */
    private val others = LinkedHashMap<String, Int>()
    internal fun wentToPhone(why: String) = synchronized(others) { others.merge(why, 1, Int::plus) }

    /** The output for the self test. */
    fun report(): String {
        val out = synchronized(lock) {
            track?.let { t -> "$rate Hz, ${t.bufferSizeInFrames * 1000L / rate} ms ahead, ${way * 1000 / rate} ms to the ear, " + runCatching { "${t.underrunCount} underruns" }.getOrDefault("?") }
        } ?: "nothing played yet"
        val o = synchronized(others) { others.entries.joinToString { "${it.value} × ${it.key}" } }
        return out + if (o.isEmpty()) "" else "; by the phone's player: $o"
    }

    // ---- the output's own thread

    private fun feed() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
        while (true) {
            synchronized(lock) { while (!running && !again) lock.wait() }
            mode()
            val heard = synchronized(lock) {
                if (!running) return@synchronized null
                try { step() } catch (e: Exception) { lost(e) }
                if (wired && track != null) WiredLossless.plain(plainNow())
                heardNow()
            } ?: continue
            engine.tend(heard.toULong())
            // (between two tracks there is nothing to wait for)
            synchronized(lock) { if (running && !again && track != null) lock.wait(LOOK_MS) }
        }
    }

    /**
     * What the output is to be opened as, before it is and whenever [recheck] asks: [WiredLossless] may have Android open
     * it at the song's own rate, which it does between two tracks and without this lock, for play and pause must not wait
     * for Android.
     */
    private fun mode() {
        val hz: Int
        val own: Boolean
        // (a tone of the signal path page's test is over, and its output with it, before anything is opened for a song)
        if (synchronized(lock) { running && track == null }) ExactTest.end()
        synchronized(lock) {
            val new = running && track == null
            if (!again && !new) return
            again = false
            // (the rate of the song that is to be heard, before anything is opened at another)
            if (new) rate = engine.fill(address, 0u).rate.toInt()
            hz = rate
            own = this.own
        }
        val w = WiredLossless.wanted(own, hz)
        val same = WiredLossless.settled(w)
        val opens = synchronized(lock) {
            if (track != null) {
                if (same) return
                if (running) { change = true; return }
                rest()
            }
            running
        }
        WiredLossless.take(if (opens) w else null)
    }

    /** The output, standing still, is let go: the song it is held for goes on from the same place on the next one. */
    private fun rest() {
        heldFor?.let { v -> v.seek(v.positionMs(heardNow().toULong())) }
        heldFor = null
        forget()
        letGo()
    }

    private fun step() {
        val t = track ?: open()
        head(t)
        measure(t)
        val short = t.underrunCount
        if (short > underruns) { breaks += short - underruns; underruns = short; if (written > rate) t.bufferSizeInFrames = t.bufferSizeInFrames * 3 / 2 }
        if (nextRate > 0) {
            // (the frames of the old rate first; silence behind them keeps the track going to the last)
            if (heardNow() - base < changeBy - lead) { silence(t); return }
            letGo()
            start()
            // (nothing plays any more: no new one for it)
            if (quietFrom >= 0) { running = false; heldFor = null; again = true; wake(false) }
            return
        }
        // (never more than its room at once: a track that takes everything would hold this thread for good)
        var room = t.bufferSizeInFrames
        while (room > 0) {
            if (leadLeft > 0) {
                val n = silence(t, leadLeft)
                leadLeft -= n
                room -= n.toInt()
                if (n == 0L) break
                continue
            }
            if (!block.hasRemaining()) {
                // (not a frame of the next song before it is known what it goes out as)
                if (again) return
                if (change) { nextRate = rate; changeBy = written; return }
                val frames = rate / 1000 * BLOCK_MS
                val f = engine.fill(address, frames.toUInt())
                if (!f.playing) { if (quietFrom < 0) quietFrom = engine.mixed().toLong() } else quietFrom = -1
                if (f.rate.toInt() != rate) { nextRate = f.rate.toInt(); changeBy = written; return }
                if (!f.plain) touched = engine.mixed().toLong()
                block.position(0).limit(f.frames.toInt() * FRAME)
                if (f.frames == 0u) return
            }
            val n = t.write(block, block.remaining(), AudioTrack.WRITE_NON_BLOCKING)
            if (n < 0) throw IllegalStateException("AudioTrack.write: $n")
            written += n / FRAME
            room -= n / FRAME
            if (block.hasRemaining()) break
        }
        if (quietFrom in 0..heardNow()) {
            // (nothing plays and all that did was heard: the output rests)
            running = false
            heldFor = null
            t.pause()
            forget()
            wake(false)
        }
    }

    /** Silence, [most] frames of it at most; how many the track took. */
    private fun silence(t: AudioTrack, most: Long = Long.MAX_VALUE): Long {
        SILENCE.clear()
        val n = t.write(SILENCE, minOf(SILENCE.capacity().toLong(), most.coerceAtMost(Int.MAX_VALUE.toLong()) * FRAME).toInt(), AudioTrack.WRITE_NON_BLOCKING)
        if (n < 0) throw IllegalStateException("AudioTrack.write: $n")
        written += n / FRAME
        return (n / FRAME).toLong()
    }

    private fun open(): AudioTrack {
        wired = WiredLossless.acting
        change = false
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val least = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder().setAudioAttributes(MUSIC).setAudioFormat(format).setSessionId(if (wired) alone else LocalVoice.session(app))
            .setBufferSizeInBytes(maxOf(least, rate / 1000 * ROOM_MS * FRAME)).build()
        check(t.state == AudioTrack.STATE_INITIALIZED) { "no AudioTrack at $rate Hz" }
        t.bufferSizeInFrames = maxOf(least / FRAME, rate / 1000 * AHEAD_MS)
        runCatching { t.startThresholdInFrames = rate / 1000 * START_MS }
        preferred?.let { d -> runCatching { t.setPreferredDevice(d) } }
        t.addOnRoutingChangedListener(AudioRouting.OnRoutingChangedListener { routed?.invoke(); HardwareOut.look(); WiredLossless.look() }, main)
        track = t
        turn++
        way = 0
        start()
        if (wired) { lead = rate / 1000L * LEAD_MS; leadLeft = lead }
        t.play()
        HardwareOut.look()
        return t
    }

    /** The track is empty: its next frame is the engine's next, after what is left of the silence before it. */
    private fun start() {
        block.limit(0)
        base = engine.mixed().toLong()
        touched = base
        lead = if (track == null) 0 else (lead - told).coerceAtLeast(0)
        leadLeft = lead
        written = 0
        played = 0
        lastHead = 0
        told = 0
        underruns = 0
        measured = SystemClock.elapsedRealtime()
    }

    /** What the track holds is thrown away. */
    private fun forget() {
        val t = track ?: return
        runCatching { t.pause(); t.flush() }
        engine.cut()
        start()
        underruns = runCatching { t.underrunCount }.getOrDefault(0)
        if (nextRate > 0) letGo()
    }

    private fun letGo() {
        runCatching { track?.release() }
        track = null
        if (nextRate > 0) rate = nextRate
        nextRate = 0
        change = false
        lead = 0
        leadLeft = 0
    }

    /** The track is gone (its audio server died, or none could be opened): a new one, and if that fails too the songs are told. */
    private fun lost(e: Exception) {
        val had = track != null
        letGo()
        engine.cut()
        start()
        if (had) return
        // (asked of Android for the wired lossless mode and not to be had: it is opened as it always was)
        if (WiredLossless.broke()) return
        android.util.Log.w("SirenOut", "no output", e)
        running = false
        heldFor = null
        wake(false)
        broken.forEach { main.post(it) }
    }

    private fun head(t: AudioTrack) {
        val h = t.playbackHeadPosition
        played = minOf(played + (h - lastHead).toUInt().toLong(), written)
        lastHead = h
    }

    /** How long a frame the track counts as played is still on its way (Bluetooth: a good part of a second). */
    private fun measure(t: AudioTrack) {
        val now = SystemClock.elapsedRealtime()
        if (now - measured < if (way == 0L) MEASURE_MS / 5 else MEASURE_MS) return
        measured = now
        val at = AudioTimestamp()
        if (!runCatching { t.getTimestamp(at) }.getOrDefault(false) || at.framePosition <= 0) return
        val out = at.framePosition + (System.nanoTime() - at.nanoTime) * rate / 1_000_000_000
        val w = played - out
        if (w in 0..rate.toLong() * FAR_MS / 1000 && kotlin.math.abs(w - way) > rate / 50) way = w
    }

    private fun heardNow(): Long {
        val t = track ?: return base
        if (running) runCatching { head(t) }
        // (never back: a longer way found while a song plays holds its place for that long)
        told = maxOf(told, played - way)
        return base + ((if (nextRate > 0) minOf(told, changeBy) else told) - lead).coerceAtLeast(0)
    }

    private fun wake(on: Boolean) {
        val w = awake ?: (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "siren:output").apply { setReferenceCounted(false) }.also { awake = it }
        runCatching { @Suppress("WakelockTimeout") if (on) w.acquire() else w.release() }
    }
}
