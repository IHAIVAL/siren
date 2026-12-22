package com.oneuibook.siren.next.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.core.ffi.AaudioPlayer
import com.oneuibook.siren.next.core.ffi.WavFile
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.settings.SystemEq
import java.io.File
import java.util.Locale

/**
 * RC0's sound output comparison (docs/RUST_PC_PLAN.md 6 "Android 출력"), test builds only: the same WAV by AAudio opened in
 * Rust, or by an AudioTrack fed from the core, with the figures that decide which one the audio engine (RC3) uses. Goes
 * away with RC3. Everything but [state]'s readers runs on one thread of its own.
 */
class OutputTest(context: Context, private val outputKind: () -> String) {
    enum class Way { AAUDIO, AUDIO_TRACK }

    private val app = context.applicationContext
    private val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val thread = HandlerThread("siren-output-test", Process.THREAD_PRIORITY_AUDIO).apply { start() }
    private val on = Handler(thread.looper)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(MUSIC)
        .setOnAudioFocusChangeListener({ if (it < 0) halt() }, on).build()

    /** Both ways play on one session, the one [equalizer] is opened for. */
    val session: Int = am.generateAudioSessionId()

    /** The way that plays now. */
    var playing by mutableStateOf<Way?>(null)
        private set
    /** The output picked here (an AudioDeviceInfo id), 0: where the system sends music. */
    var device by mutableStateOf(0)
        private set

    private var wav: WavFile? = null
    private var out: Out? = null
    private var gaps: Gaps? = null

    fun toggle(way: Way) = post(way) {
        val was = playing
        halt()
        if (was != way) begin(way)
    }

    fun pick(id: Int) = post(playing) {
        device = id
        out?.setDevice(id)
    }

    fun close() {
        on.post { halt(); wav?.close(); wav = null; thread.quitSafely() }
    }

    private fun post(way: Way?, work: () -> Unit) {
        on.post {
            // (what goes wrong is this screen's result, not a crash)
            runCatching(work).onFailure { halt(); if (way != null) results[way] = "failed: $it" }
        }
    }

    private fun begin(way: Way) {
        val song = wav ?: File(app.cacheDir, "output_test.wav").let { f -> writeTestWav(f.path); WavFile.open(f.path) }.also { wav = it }
        SystemEq.attach(app, session)
        val rate = song.info().sampleRate.toInt()
        val tapped = SystemClock.elapsedRealtime()
        val o = when (way) { Way.AAUDIO -> Aaudio(song); Way.AUDIO_TRACK -> Track(song, rate) }
        out = o
        gaps = Gaps(tapped)
        am.requestAudioFocus(focus)
        o.play()
        playing = way
        var shown = 0L
        on.post(object : Runnable {
            override fun run() {
                if (out !== o) return
                val now = SystemClock.elapsedRealtime()
                gaps?.at(o.played(), now, outputKind)
                if (now - shown >= 500) { shown = now; results[way] = line(o) }
                on.postDelayed(this, TICK_MS)
            }
        })
    }

    private fun halt() {
        val o = out ?: return
        playing?.let { results[it] = line(o) }
        out = null
        playing = null
        o.release()
        am.abandonAudioFocusRequest(focus)
    }

    private fun line(o: Out) = gaps?.line().orEmpty() + ", " + o.figures()

    /** One way of getting the core's sound out. */
    private interface Out {
        fun play()
        /** Frames that reached the output so far. */
        fun played(): Long
        fun setDevice(id: Int)
        fun figures(): String
        fun release()
    }

    private inner class Aaudio(song: WavFile) : Out {
        private val p = AaudioPlayer.open(song, session, device)
        override fun play() = p.play()
        override fun played() = p.played().toLong()
        override fun setDevice(id: Int) = p.setDevice(id)
        override fun figures() = p.stats().let { s ->
            figures(s.latencyMs, s.underruns, s.sampleRate, s.bufferFrames, s.sessionId, s.deviceId) +
                ", burst ${s.framesPerBurst}, reopened ${s.reopened}" + (s.lastError?.let { ", last error $it" } ?: "")
        }
        override fun release() { p.stop(); p.close() }
    }

    private inner class Track(private val song: WavFile, private val rate: Int) : Out {
        private val channels = song.info().channels.toInt()
        private val t: AudioTrack
        @Volatile private var gone = false
        @Volatile private var error: Int? = null
        @Volatile private var written = 0L

        init {
            val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
            val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(mask).build()
            // (a quarter of a second, what the AAudio way asks for)
            val bytes = maxOf(rate / 4 * channels * 2, AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT))
            t = AudioTrack.Builder().setAudioAttributes(MUSIC).setAudioFormat(format).setBufferSizeInBytes(bytes).setSessionId(session).build()
            setDevice(device)
        }

        private val feeder = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            while (!gone) {
                val pcm = song.read(written.toULong(), (rate / 50).toUInt())
                val n = t.write(pcm, 0, pcm.size)
                if (n < 0) { error = n; break }
                written += n / (channels * 2)
            }
        }, "siren-output-feed")

        override fun play() { t.play(); feeder.start() }
        // (the head is a 32-bit count without a sign)
        override fun played() = t.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        override fun setDevice(id: Int) { t.preferredDevice = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id } }
        override fun figures(): String {
            val at = AudioTimestamp()
            val latency = if (t.getTimestamp(at)) (written - at.framePosition) * 1000.0 / rate - (System.nanoTime() - at.nanoTime) / 1e6 else null
            return figures(latency, t.underrunCount, t.sampleRate, t.bufferSizeInFrames, t.audioSessionId, t.routedDevice?.id ?: 0) +
                (error?.let { ", last error $it" } ?: "")
        }
        override fun release() {
            gone = true
            // (a write waiting for room comes back at once)
            runCatching { t.pause(); t.flush() }
            feeder.join(500)
            t.release()
        }
    }

    /** When sound first came after the tap, and every time it stood still for [GAP_MS] or longer. */
    internal class Gaps(private val tapped: Long) {
        private var frames = 0L
        private var moved = tapped
        private var start = -1L
        private val list = ArrayList<String>()

        fun at(played: Long, now: Long, output: () -> String) {
            if (played <= frames) return
            if (start < 0) start = now - tapped
            else if (now - moved >= GAP_MS) list.add("${now - moved} ms (${output()})")
            frames = played
            moved = now
        }

        fun line(): String = (if (start < 0) "no sound yet" else "start $start ms") + ", gaps " + (if (list.isEmpty()) "none" else list.takeLast(8).joinToString("; "))
    }

    companion object {
        private const val TICK_MS = 10L
        /** The output's own steps are shorter (a mixer turn of 20 to 40 ms). */
        internal const val GAP_MS = 100L
        private val MUSIC: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

        /** Each way's last figures, for the screen and the self test, until the app ends. No device names, only kinds. */
        val results = mutableStateMapOf<Way, String>()

        fun report(): String = Way.entries.mapNotNull { w -> results[w]?.let { "${w.name}: $it" } }.joinToString("\n")

        private fun figures(latencyMs: Double?, underruns: Int, rate: Int, buffer: Int, session: Int, device: Int): String =
            "latency " + (latencyMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "?") + ", underruns $underruns, $rate Hz, buffer $buffer, session $session, device $device"
    }
}
