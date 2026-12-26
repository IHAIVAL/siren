package io.github.ihaival.siren.soloistprobe

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import kotlin.concurrent.thread

/**
 * Plays what comes through the pipe, from memory to the phone's output and nowhere else: no file, no copy, no dump
 * (docs/SOLOIST_PHONE_PLAN.md 10.2). The output's pace is the pace of everything before it.
 */
class Sound(private val pipe: File) : Closeable {
    private class Out(val track: AudioTrack, val rate: Int, val channels: Int, val float: Boolean) { var paused = false }

    // what the report says
    @Volatile var formats = listOf<String>(); private set
    @Volatile var gaps = 0; private set
    @Volatile var trackGaps = 0; private set
    @Volatile var trouble: String? = null; private set
    @Volatile private var microseconds = 0L
    val milliseconds get() = (microseconds + 500) / 1000
    /** One count for each quality Soloist names; the first seconds after a change belong to neither. */
    val grids = linkedMapOf<String, Grid>()
    private var quality = ""
    private var skipUntil = 0L

    /** Soloist's own gain is off (--volume-passthrough), so its slider moves the output here; 100 leaves the samples alone. */
    @Volatile var volume = 1f
        set(v) { field = v; outs.values.forEach { it.track.setVolume(v) } }

    fun quality(name: String) = synchronized(grids) {
        if (name != quality) {
            quality = name
            skipUntil = System.nanoTime() + 5_000_000_000L // (two seconds wait in the stand-in, some more in Soloist)
        }
    }

    private val outs = java.util.concurrent.ConcurrentHashMap<Int, Out>()
    @Volatile private var stopped = false
    // for reading and writing, so that opening does not wait for the other side and its going is no end of file
    private val fd = Os.open(pipe.path, OsConstants.O_RDWR or OsConstants.O_CLOEXEC, 0)
    private val worker = thread(name = "sound", priority = Thread.MAX_PRIORITY) {
        try {
            run()
        } catch (e: Exception) {
            if (!stopped) trouble = "${e.javaClass.simpleName}: ${e.message}"
        } finally {
            outs.values.forEach { it.track.release() }
            outs.clear()
        }
    }

    private fun run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
        val p = Pipe(FileInputStream(fd)) { stopped }
        val floats = FloatArray(Pipe.MOST / 4)
        while (true) {
            val kind = p.next() ?: return
            val o = outs[p.stream]
            when (kind) {
                Pipe.Kind.OPEN -> open(p.stream, p.a, p.b ushr 8, p.b and 255)
                Pipe.Kind.DATA -> if (o != null) {
                    if (o.float) {
                        val n = p.a / 4
                        p.sound.asFloatBuffer().get(floats, 0, n)
                        if (o.track.playState != AudioTrack.PLAYSTATE_PLAYING && !o.paused) o.track.play()
                        val k = o.track.write(floats, 0, n, AudioTrack.WRITE_BLOCKING)
                        if (k < 0) reopen(p.stream, o, k)
                        synchronized(grids) {
                            if (System.nanoTime() >= skipUntil) grids.getOrPut(quality) { Grid() }.add(floats, n, o.rate * o.channels)
                        }
                    } else {
                        if (o.track.playState != AudioTrack.PLAYSTATE_PLAYING && !o.paused) o.track.play()
                        o.track.write(p.sound.array(), 0, p.a, AudioTrack.WRITE_BLOCKING)
                    }
                    microseconds += p.a / (if (o.float) 4 else 2) / o.channels * 1_000_000L / o.rate
                    trackGaps = maxOf(trackGaps, o.track.underrunCount)
                }
                Pipe.Kind.PAUSE -> o?.apply { paused = p.a != 0; if (paused) track.pause() else track.play() }
                Pipe.Kind.FLUSH -> o?.apply { track.pause(); track.flush(); if (!paused) track.play() }
                Pipe.Kind.VOLUME -> {} // (Soloist leaves the gain to us and says it over its control port)
                Pipe.Kind.UNDERRUN -> gaps++
                Pipe.Kind.CLOSE -> o?.let {
                    outs.remove(p.stream)
                    quietly { it.track.stop() } // (what is in its buffer still plays)
                    Thread.sleep(BUFFER_MS + 100L)
                    it.track.release()
                }
            }
        }
    }

    private fun open(stream: Int, rate: Int, format: Int, channels: Int) {
        val float = format == 5
        if (!float && format != 3) {
            trouble = "모르는 소리 형식 $format"
            return
        }
        outs[stream] = Out(track(rate, channels, float), rate, channels, float)
        formats = formats + "${rate}Hz ${channels}채널 ${if (float) "32비트 부동소수점" else "16비트"}"
    }

    private fun track(rate: Int, channels: Int, float: Boolean): AudioTrack {
        val encoding = if (float) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
        val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val want = rate * BUFFER_MS / 1000 * channels * (if (float) 4 else 2)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask).setEncoding(encoding).build())
            .setBufferSizeInBytes(maxOf(want, AudioTrack.getMinBufferSize(rate, mask, encoding)))
            .setTransferMode(AudioTrack.MODE_STREAM).build().also { it.setVolume(volume) }
    }

    /** The output went away (a cable pulled, the sound service started anew): a new one of the same shape. */
    private fun reopen(stream: Int, o: Out, error: Int) {
        trouble = "출력을 다시 엶 (오류 $error)"
        quietly { o.track.release() }
        outs[stream] = Out(track(o.rate, o.channels, o.float), o.rate, o.channels, o.float).also { it.paused = o.paused }
    }

    /** What the phone has the output on, in a word (no product name). */
    fun route(): String? = outs.values.firstOrNull()?.track?.routedDevice?.let(Outputs::word)

    fun report(): List<String> = buildList {
        formats.distinct().forEach { add("소리 형식: $it") }
        if (formats.isEmpty()) add("소리 형식: 소리가 오지 않음")
        add("받은 소리: ${milliseconds / 1000}.${milliseconds / 100 % 10}초, 끊김 ${gaps}번, 출력 쪽 끊김 ${trackGaps}번")
        synchronized(grids) { grids.forEach { (q, g) -> add("${q.ifEmpty { "등급 모름" }}: $g") } }
        trouble?.let { add("소리 문제: $it") }
    }

    override fun close() {
        stopped = true
        // a read that waits gets something to read
        quietly { while (worker.isAlive) { Os.write(fd, ByteArray(512), 0, 512); worker.join(50) } }
        Os.close(fd)
    }

    companion object { const val BUFFER_MS = 200 }
}
