package com.oneuibook.siren.next.output

import android.media.AudioFormat
import android.os.Build
import android.os.SystemClock
import com.oneuibook.siren.next.local.SongOut
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

/**
 * The rate and the format Android really opened the on-device songs' output with (docs/WIRED_LOSSLESS_PLAN.md 13.2).
 * AudioTrack has no public way to say it; since Android 14 the NDK's AAudio does (`AAudioStream_getHardware…`), for a stream
 * that is opened as the track was, never started, and closed again: no sound comes of it. It is what Android hands to the
 * phone maker's part; what that does with it on the way to the DAC is not seen from here either.
 */
object HardwareOut {
    /** How the track was opened. [turn]: which track; [device]: the output Siren itself sends it to, 0 for none; [routed]: where it goes; [wired]: for [WiredLossless]; [encoding]: the songs' tracks are all floats, [ExactTest]'s are not. */
    data class Ask(val turn: Int, val hz: Int, val session: Int, val device: Int = 0, val saving: Boolean = false, val routed: Int = 0, val wired: Boolean = false,
                   val encoding: Int = AudioFormat.ENCODING_PCM_FLOAT)

    private class Seen(val ask: Ask, val opened: SignalFacts.Opened?, val at: Long)

    /** Tests: the phone's answer. */
    @Volatile internal var test: ((Ask) -> SignalFacts.Opened?)? = null

    /** For what is asked of Android about the output: neither the main thread nor the output's own waits for it. */
    internal val io: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "siren-measure").apply { isDaemon = true } }
    private var last: Seen? = null

    /** The output was opened, or goes elsewhere now: looked at on a thread of its own. */
    fun look() { io.execute { now() } }

    /**
     * What the song that sounds now goes out with; null when none does or the phone does not say. An answer for the same
     * track is good for [maxAgeMs]. Not on the main thread, nor the output's own.
     */
    @Synchronized fun now(maxAgeMs: Long = 0): SignalFacts.Opened? {
        val ask = SongOut.asking() ?: return null
        val at = SystemClock.elapsedRealtime()
        last?.let { if (it.ask == ask && at - it.at < maxAgeMs) return it.opened }
        return read(ask).also { last = Seen(ask, it, at); WiredLossless.measured(ask, it) }
    }

    internal fun read(ask: Ask): SignalFacts.Opened? {
        val seen = test.let { if (it != null) it(ask) else if (Build.VERSION.SDK_INT < SignalPath.ANDROID_14) null else runCatching { aaudio?.open(ask) }.getOrNull() }
        // (a stream that landed on another output says nothing of the track's)
        return seen?.takeIf { it.hz > 0 && (it.device == 0 || ask.routed == 0 || it.device == ask.routed) }
    }

    private val aaudio: AAudio? by lazy { runCatching { AAudio(NativeLibrary.getInstance("aaudio")) }.getOrNull() }

    /** `aaudio/AAudio.h` of the NDK the app is built with (28.2): only pointers and 32-bit numbers go in and come out. */
    private class AAudio(private val lib: NativeLibrary) {
        private val hardwareRate = f("AAudioStream_getHardwareSampleRate")
        private val hardwareFormat = f("AAudioStream_getHardwareFormat")
        private val hardwareChannels = f("AAudioStream_getHardwareChannelCount")
        private val deviceId = f("AAudioStream_getDeviceId")
        private val close = f("AAudioStream_close")
        private val openStream = f("AAudioStreamBuilder_openStream")
        private val delete = f("AAudioStreamBuilder_delete")
        private val create = f("AAudio_createStreamBuilder")

        private fun f(name: String): Function = lib.getFunction(name)
        private fun set(b: Pointer, what: String, v: Int) = f("AAudioStreamBuilder_set$what").invokeVoid(arrayOf(b, v))

        fun open(ask: Ask): SignalFacts.Opened? {
            val made = PointerByReference()
            if (create.invokeInt(arrayOf(made)) != OK) return null
            val b = made.value ?: return null
            try {
                set(b, "Direction", DIRECTION_OUTPUT)
                set(b, "SharingMode", SHARING_MODE_SHARED)
                set(b, "SampleRate", ask.hz)
                set(b, "ChannelCount", 2)
                set(b, "Format", FORMATS.entries.firstOrNull { it.value == ask.encoding }?.key ?: return null)
                // (as the track: the phone may keep an output of its own for either; low latency would be a third)
                set(b, "PerformanceMode", if (ask.saving) PERFORMANCE_MODE_POWER_SAVING else PERFORMANCE_MODE_NONE)
                set(b, "Usage", USAGE_MEDIA)
                set(b, "ContentType", CONTENT_TYPE_MUSIC)
                if (ask.session > 0) set(b, "SessionId", ask.session)
                if (ask.device > 0) set(b, "DeviceId", ask.device)
                val out = PointerByReference()
                if (openStream.invokeInt(arrayOf(b, out)) != OK) return null
                val s = out.value ?: return null
                try {
                    val one = arrayOf<Any>(s)
                    return SignalFacts.Opened(hardwareRate.invokeInt(one), encoding(hardwareFormat.invokeInt(one)), hardwareChannels.invokeInt(one).coerceAtLeast(0),
                        deviceId.invokeInt(one).coerceAtLeast(0))
                } finally { close.invokeInt(arrayOf(s)) }
            } finally { delete.invokeInt(arrayOf(b)) }
        }
    }

    /** AAudio's format as the rest of the app writes it; 0: one it has no name for. */
    internal fun encoding(aaudio: Int): Int = FORMATS[aaudio] ?: 0

    private const val OK = 0
    private const val DIRECTION_OUTPUT = 0
    private const val SHARING_MODE_SHARED = 1
    private const val FORMAT_PCM_I16 = 1
    private const val FORMAT_PCM_FLOAT = 2
    private const val FORMAT_PCM_I24_PACKED = 3
    private const val FORMAT_PCM_I32 = 4
    private val FORMATS = mapOf(FORMAT_PCM_I16 to AudioFormat.ENCODING_PCM_16BIT, FORMAT_PCM_FLOAT to AudioFormat.ENCODING_PCM_FLOAT,
        FORMAT_PCM_I24_PACKED to AudioFormat.ENCODING_PCM_24BIT_PACKED, FORMAT_PCM_I32 to AudioFormat.ENCODING_PCM_32BIT)
    private const val PERFORMANCE_MODE_NONE = 10
    private const val PERFORMANCE_MODE_POWER_SAVING = 11
    private const val USAGE_MEDIA = 1
    private const val CONTENT_TYPE_MUSIC = 2
}
