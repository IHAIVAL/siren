package com.oneuibook.siren.next.output

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalVoice
import com.oneuibook.siren.next.local.SongOut
import com.oneuibook.siren.next.output.SignalFacts.Offer
import com.oneuibook.siren.next.output.SignalFacts.Opened
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The signal path page's bit-perfect test (docs/WIRED_LOSSLESS_PLAN.md 14): Android is asked for a BIT_PERFECT output of
 * the USB device though the phone does not list one, and a very quiet tone goes out through it, for the user to hear
 * whether the volume keys still change it. Only that: no song ever goes this way.
 *
 * In such an output nothing but the samples themselves says how loud it is, and the DAC may have no dial. So the tone is
 * [LEVEL] in the samples; it starts only on a press and only while nothing sounds; and whatever wants to sound
 * ([SongOut], [LocalVoice]) ends the test first and waits until Android has its ordinary output back ([end]). What is asked
 * for is whole numbers wherever the device takes them: Siren's own songs go out as floats, so none could fit it by accident.
 */
object ExactTest {
    /** -40 dB, and nothing the tone is made of is above it. */
    const val LEVEL = 0.01
    const val TONE_MS = 2000
    private const val EDGE_MS = 200
    private const val TONE_HZ = 1000
    /** Silence before the tone: the DAC changes its rate, and what Android opened is measured meanwhile. */
    private const val LEAD_MS = 700
    private const val TAIL_MS = 200
    /** How long an output is waited for that takes the sound and does not move. */
    private const val STILL_MS = 1500L
    private const val TICK_MS = 10L
    private const val AGAIN_MS = 200L
    /** The other formats are asked about for this long at most. */
    private const val REST_MS = 12_000L
    /** How long a song waits for the test to be over. */
    private const val END_MS = 1500L

    /** What the user says of the tone while the volume keys were pressed. */
    enum class Heard(val said: String) { SAME("no"), CHANGED("yes"), NOTHING("no tone was heard") }

    /** Why it was over before its time. */
    enum class Stop(val said: String) {
        PRESSED("by the user"),
        LEFT("the page was left"),
        SOUND("something else was to sound"),
        AWAY("the sound went elsewhere"),
        TROUBLE("the output failed"),
    }

    /** One format asked for. [ran]: the output took sound in it; [opened]: measured meanwhile, as for the songs ([HardwareOut]). */
    data class Seen(val want: Offer, val accepted: Boolean, val ran: Boolean = false, val opened: Opened? = null, val trouble: String = "") {
        /** Android opened exactly what was asked for. */
        val asAsked: Boolean get() = accepted && ran && opened != null && opened.hz == want.hz && opened.encoding == want.encoding
    }

    /** The tone as it was played. [volume]: the phone's volume steps it went through, [max] the loudest one. */
    data class Tone(val offer: Offer, val ms: Int, val volume: List<Int>, val max: Int, val stopped: Stop? = null)

    /** What came of it for the USB device [device]. [left]: formats not asked about; [back]: Android has its ordinary output again. */
    data class Result(val device: Int, val name: String, val seen: List<Seen> = emptyList(), val left: List<Offer> = emptyList(), val tone: Tone? = null,
                      val heard: Heard? = null, val back: Boolean = true) {
        /** What is said of the tone is of this one; without a tone, of the first that was taken. */
        val shown: Seen? get() = tone?.let { t -> seen.firstOrNull { it.want == t.offer } } ?: seen.firstOrNull { it.accepted } ?: seen.firstOrNull()
    }

    enum class Stage { IDLE, OPENING, TONE, REST }

    /** [results]: the last one of each device, in the order they were made. [refused]: the last press did nothing, because something sounds already. */
    data class State(val stage: Stage = Stage.IDLE, val results: List<Result> = emptyList(), val refused: Boolean = false)

    /** Android's side of it, small enough to be made up in the tests. Asked on the test's own thread. */
    internal interface Phone {
        /** Something sounds on this phone, or a call is on. */
        fun busy(): Boolean
        /** One of Siren's own songs does, or is to. */
        fun song(): Boolean
        fun focus(lost: () -> Unit): Boolean
        fun unfocus()
        /** The step the phone's volume is at, and the loudest one. */
        fun volume(): Pair<Int, Int>
        fun open(o: Offer, device: Int): Out?
    }

    /** An open output that sounds as soon as something is in it. */
    internal interface Out {
        /** As much as there is room for; how many bytes that was. */
        fun write(b: ByteBuffer): Int
        /** Frames that went on to Android's output. */
        fun played(): Long
        /** The device it goes to, 0 while that is not told. */
        fun routed(): Int
        fun opened(): Opened?
        /** What it still holds is thrown away. */
        fun close()
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    @Volatile private var phone: Phone? = null
    @Volatile private var running = false
    @Volatile private var stop: Stop? = null
    @Volatile private var over = CountDownLatch(0)

    fun start(app: SirenApp) { if (Build.VERSION.SDK_INT >= SignalPath.ANDROID_14) phone = AndroidPhone(app) }
    internal fun start(p: Phone?, s: State = State()) { phone = p; _state.value = s }

    /**
     * What is asked for, the tone's first: the rates [w] takes in whole numbers, 44.1 kHz before the others, and of each rate
     * the widest format first. Floats only for a device that takes nothing else. Empty: there is nothing to try.
     */
    fun formats(w: SignalFacts.Wired): List<Offer> {
        if (!w.usb || w.offers == null) return emptyList()
        val told = w.profiles.flatMap { p -> p.rates.map { it to p.encoding } }.ifEmpty { w.rates.flatMap { hz -> w.encodings.map { hz to it } } }
        val all = (told + w.offers.filter { it.channels == 2 }.map { it.hz to it.encoding }).distinct().filter { (hz, e) -> hz >= SignalPath.CD_HZ && bytes(e) > 0 }
        return all.filter { it.second != AudioFormat.ENCODING_PCM_FLOAT }.ifEmpty { all }
            .sortedWith(compareBy({ it.first }, { -SignalPath.bits(it.second) })).map { (hz, e) -> Offer(hz, e, 2, true) }
    }

    /** The button. Main thread. */
    fun press(w: SignalFacts.Wired) {
        val p = phone ?: return
        val all = formats(w)
        synchronized(this) {
            if (running || all.isEmpty()) return
            stop = null
            over = CountDownLatch(1)
            running = true
        }
        _state.update { it.copy(stage = Stage.OPENING, refused = false) }
        Thread({ run(p, w, all) }, "siren-exact").apply { isDaemon = true; start() }
    }

    fun answer(name: String, h: Heard) = _state.update { s -> s.copy(results = s.results.map { if (it.name == name) it.copy(heard = h) else it }) }

    /** It is to be over; not waited for. */
    fun stop(why: Stop) { if (running) { if (stop == null) stop = why } }

    /** Something is about to sound: the tone is silent and the output Android's ordinary one before this comes back. Any thread but the test's. */
    fun end() {
        if (!running) return
        stop(Stop.SOUND)
        over.await(END_MS, TimeUnit.MILLISECONDS)
    }

    // ---- the test's own thread

    private fun now() = System.nanoTime() / 1_000_000

    private fun run(p: Phone, w: SignalFacts.Wired, all: List<Offer>) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
        var wired: WiredLossless.Phone? = null
        var asked = false
        try {
            // (asked with [running] set: a song that starts from here on waits for this thread)
            wired = if (p.busy()) null else WiredLossless.lend()
            if (wired == null || wired.usb() != w.id || !p.focus { stop(Stop.SOUND) }) { _state.update { it.copy(refused = true) }; return }
            asked = true
            Run(p, wired, w, all).go()
        } catch (e: Exception) {
            android.util.Log.w("SirenExact", "the test failed", e)
        } finally {
            if (wired != null && asked) {
                val back = giveBack(wired, w.id)
                _state.update { s -> s.copy(results = s.results.map { if (it.device == w.id) it.copy(back = back) else it }) }
            }
            p.unfocus()
            _state.update { it.copy(stage = Stage.IDLE) }
            running = false
            over.countDown()
        }
    }

    /** Nothing is asked for on [device] any more; false: Android still says so after three tries. */
    private fun giveBack(w: WiredLossless.Phone, device: Int): Boolean {
        repeat(3) { runCatching { if (w.chosen(device) == null) return true; w.clear(device) } }
        return runCatching { w.chosen(device) == null }.getOrDefault(false)
    }

    private class Run(val p: Phone, val w: WiredLossless.Phone, val to: SignalFacts.Wired, val all: List<Offer>) {
        /** What an earlier press found stays: this one is for the tone. */
        private var r = state.value.results.firstOrNull { it.device == to.id }?.copy(heard = null, back = true) ?: Result(to.id, to.name, left = all)

        private fun tell() = _state.update { s -> s.copy(results = s.results.filter { it.name != to.name } + r) }
        private fun saw(s: Seen) { r = r.copy(seen = if (r.seen.any { it.want == s.want }) r.seen.map { if (it.want == s.want) s else it } else r.seen + s, left = r.left - s.want); tell() }

        fun go() {
            val before = r.tone
            r = r.copy(tone = null)
            tell()
            if (before != null) one(before.offer) { true }
            // (the first that Android opens just as it was asked, looked for at one rate; else the first it takes at all)
            else for (o in all) {
                if (stop != null || r.tone != null || (o.hz != all[0].hz && r.seen.any { it.accepted && it.ran })) break
                one(o) { it.asAsked }
            }
            if (stop == null && r.tone == null) r.seen.firstOrNull { it.accepted && it.ran }?.let { one(it.want) { true } }
            val until = now() + REST_MS
            _state.update { it.copy(stage = Stage.REST) }
            for (o in r.left) { if (stop != null || now() > until) break; one(o) { false } }
        }

        /** Asks for [o] and lets silence through it; where [sounds] says so of what came of that, the tone after it. */
        private fun one(o: Offer, sounds: (Seen) -> Boolean) {
            var s = Seen(o, accepted = false)
            var out: Out? = null
            try {
                // (an ordinary output under the tone would say nothing: only what Android says it holds counts)
                if (w.force(to.id, o) && w.chosen(to.id) == o) {
                    s = s.copy(accepted = true)
                    out = p.open(o, to.id)
                    if (out != null) s = through(out, o, s, sounds)
                }
            } catch (e: Exception) {
                s = s.copy(trouble = e.javaClass.simpleName)
            } finally {
                out?.close()
                w.clear(to.id)
            }
            if (stop == null || s.ran || s.trouble.isNotEmpty()) saw(s)
        }

        private fun through(out: Out, o: Offer, was: Seen, sounds: (Seen) -> Boolean): Seen {
            val frame = bytes(o.encoding) * 2
            fun silence(ms: Int) = ByteBuffer.allocateDirect(o.hz / 100 * ms / 10 * frame)
            val lead = silence(LEAD_MS)
            if (!feed(out, lead) || !wait(out) { out.played() > 0 }) return was
            var s = was.copy(ran = true, opened = out.opened())
            // (the output is made anew as the sound starts: seen once at another rate, it may have been the one before)
            if (!s.asAsked && !pause(out, AGAIN_MS)) return s
            if (!s.asAsked) s = s.copy(opened = out.opened() ?: s.opened)
            if (stop == null && sounds(s)) {
                saw(s)
                sound(out, o, lead.capacity() / frame, silence(TAIL_MS), frame)
            }
            return s
        }

        private fun sound(out: Out, o: Offer, lead: Int, tail: ByteBuffer, frame: Int) {
            val pcm = tone(o.hz, o.encoding)
            val frames = pcm.capacity() / frame
            val steps = ArrayList<Int>()
            var max = 0
            fun look() { val (now, top) = p.volume(); max = top; if (steps.lastOrNull() != now) steps += now }
            look()
            _state.update { it.copy(stage = Stage.TONE) }
            var whole = false
            try {
                // (Android still holds some of what it counts as played: half the silence behind it goes too)
                val all = lead + frames + tail.capacity() / frame / 2
                whole = feed(out, pcm, ::look) && feed(out, tail, ::look) && wait(out, ::look) { out.played() >= all }
            } finally {
                val ms = ((out.played() - lead).coerceIn(0, frames.toLong()) * 1000 / o.hz).toInt()
                // (an output made anew under the track may count less than it was given: all that is missing then is at the end of the count)
                if (stop == null && ms >= TONE_MS * 3 / 4) whole = true
                r = r.copy(tone = Tone(o, ms, steps, max, if (whole) null else stop ?: Stop.TROUBLE))
                tell()
            }
        }

        /** All of [b] is in the output; false: it is to stop. */
        private fun feed(out: Out, b: ByteBuffer, look: () -> Unit = {}): Boolean {
            var moved = now()
            while (b.hasRemaining()) {
                if (over(out)) return false
                val n = out.write(b)
                if (n < 0) throw IllegalStateException("write: $n")
                if (n > 0) moved = now() else if (now() - moved > STILL_MS) return false
                look()
                if (b.hasRemaining()) Thread.sleep(TICK_MS)
            }
            return !over(out)
        }

        /** Until [done]; false: it is to stop, or the output stands still. */
        private fun wait(out: Out, look: () -> Unit = {}, done: () -> Boolean): Boolean {
            var at = out.played()
            var moved = now()
            while (!done()) {
                if (over(out)) return false
                val played = out.played()
                if (played != at) { at = played; moved = now() } else if (now() - moved > STILL_MS) return false
                look()
                Thread.sleep(TICK_MS)
            }
            return true
        }

        private fun pause(out: Out, ms: Long): Boolean {
            val until = now() + ms
            while (now() < until) { if (over(out)) return false; Thread.sleep(TICK_MS) }
            return true
        }

        private fun over(out: Out): Boolean {
            if (stop == null && p.song()) stop(Stop.SOUND)
            if (stop == null && out.routed().let { it != 0 && it != to.id }) stop(Stop.AWAY)
            return stop != null
        }
    }

    // ---- the tone

    /** The bytes of one sample; 0: not a format for this. */
    internal fun bytes(encoding: Int): Int = when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> 2
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
        AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
        else -> 0
    }

    /** [TONE_MS] of a sine on both channels, rising from nothing and falling back to it. */
    internal fun tone(hz: Int, encoding: Int): ByteBuffer {
        val frames = hz / 100 * TONE_MS / 10
        val edge = hz / 100 * EDGE_MS / 10
        val b = ByteBuffer.allocateDirect(frames * bytes(encoding) * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val rise = (minOf(i, frames - 1 - i).toDouble() / edge).coerceAtMost(1.0)
            val v = LEVEL * (1 - cos(PI * rise)) / 2 * sin(2 * PI * TONE_HZ * i / hz)
            repeat(2) {
                // (towards nothing, never up)
                when (encoding) {
                    AudioFormat.ENCODING_PCM_16BIT -> b.putShort((v * Short.MAX_VALUE).toInt().toShort())
                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> (v * 0x7FFFFF).toInt().let { s -> b.put(s.toByte()).put((s shr 8).toByte()).put((s shr 16).toByte()) }
                    AudioFormat.ENCODING_PCM_32BIT -> b.putInt((v * Int.MAX_VALUE).toInt())
                    else -> b.putFloat(v.toFloat())
                }
            }
        }
        b.flip()
        return b
    }

    // ---- the phone

    private class AndroidPhone(private val app: SirenApp) : Phone {
        private val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        private var lost: () -> Unit = {}
        /** (nothing of other apps' sounds meanwhile, a notification's neither) */
        private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE).setAudioAttributes(SongOut.MUSIC)
            .setOnAudioFocusChangeListener { if (it < 0) lost() }.build()

        override fun busy() = am.isMusicActive || am.mode != AudioManager.MODE_NORMAL || song()
        override fun song() = app.store.value.let { it.playback.playing && !it.output.remote } || SongOut.rateNow() > 0 || LocalVoice.sounds()
        override fun focus(lost: () -> Unit): Boolean { this.lost = lost; return am.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }
        override fun unfocus() { runCatching { am.abandonAudioFocusRequest(focus) } }
        override fun volume() = am.getStreamVolume(AudioManager.STREAM_MUSIC) to am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

        override fun open(o: Offer, device: Int): Out? {
            val d = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == device } ?: return null
            return Track(o, d)
        }
    }

    /** Bit-perfect only takes a track of its own rate and format, in a session no equalizer was told of. */
    private class Track(private val o: Offer, private val to: AudioDeviceInfo) : Out {
        private val t: AudioTrack
        private var last = 0
        private var all = 0L

        init {
            val format = AudioFormat.Builder().setEncoding(o.encoding).setSampleRate(o.hz).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val least = AudioTrack.getMinBufferSize(o.hz, AudioFormat.CHANNEL_OUT_STEREO, o.encoding)
            val second = o.hz * bytes(o.encoding) * 2
            t = AudioTrack.Builder().setAudioAttributes(SongOut.MUSIC).setAudioFormat(format).setBufferSizeInBytes(maxOf(least, second)).build()
            try {
                check(t.state == AudioTrack.STATE_INITIALIZED) { "no AudioTrack" }
                check(t.setPreferredDevice(to)) { "not to this device" }
                t.startThresholdInFrames = o.hz / 25
                t.play()
            } catch (e: Exception) { t.release(); throw e }
        }

        override fun write(b: ByteBuffer) = t.write(b, b.remaining(), AudioTrack.WRITE_NON_BLOCKING)
        override fun played(): Long { val h = t.playbackHeadPosition; all += (h - last).toUInt().toLong(); last = h; return all }
        override fun routed() = t.routedDevice?.id ?: 0
        override fun opened() = HardwareOut.read(HardwareOut.Ask(0, o.hz, t.audioSessionId, to.id, t.performanceMode == AudioTrack.PERFORMANCE_MODE_POWER_SAVING, routed(), encoding = o.encoding))
        override fun close() { runCatching { t.pause(); t.flush() }; t.release() }
    }
}
