package com.oneuibook.siren.next.lyrics

import android.content.Context
import com.oneuibook.siren.next.playback.MediaClips
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Pointer
import java.io.File

/**
 * What [VideoOcr] asks of the PC (the phone's answers: next/…/lyrics/VideoDevice.kt): Windows' own decoder for the picture and
 * the reading engine that is fetched before its first use ([ReadingEngine]).
 */
object VideoDevice {
    /** Where the clips' decoder is: on Windows. */
    val HERE: Boolean get() = MediaClips.engine != null
    /** Until the app says otherwise: neither network nor models in tests. */
    const val OFF = true
    /** The picture's file while it is read, in the cache (Windows knows a video by its name's end). */
    const val FILE = "ocr_video.mp4"

    /** Every Windows reads H.264; VP9 only with an add-on from its store. */
    fun plays(mime: String): Boolean = mime.startsWith("video/mp4") && mime.contains("avc1")

    /** On mains power, as a PC without a battery always is. */
    @Suppress("UNUSED_PARAMETER")
    fun charging(c: Context): Boolean = runCatching {
        val said = ByteArray(12)
        // (SYSTEM_POWER_STATUS: its first byte is 0 on battery, 1 on mains, 255 unknown)
        Function.getFunction("kernel32", "GetSystemPowerStatus").invokeInt(arrayOf(said)) == 0 || said[0].toInt() != 0
    }.getOrDefault(true)

    /** Makes the engine ready, fetching it the first time; what went wrong, or null. */
    fun engine(c: Context): String? = ReadingEngine.ready(File(c.filesDir, "models"))

    /** Nothing is watched on YouTube's page here, so where the window is does not matter. */
    fun inFront(): Boolean? = true

    /** The phone watches a video on YouTube's own page when its file is refused; the PC does not, and says so. */
    @Suppress("UNUSED_PARAMETER")
    fun watch(videoId: String, stepMs: Long, log: StringBuilder, maxFrames: Int, stopIf: (() -> String?)?, f: (Long, VideoOcr.Gray) -> Unit): Int {
        log.append("watching: not on the PC\n")
        return -1
    }

    /** Hands one frame of [file] per [stepMs] to [f] (false stops). */
    fun decode(file: File, stepMs: Long, f: (Long, VideoOcr.Gray) -> Boolean) {
        checkNotNull(MediaClips.engine) { "no decoder here" }.open(file).use { p ->
            // (a picture over 1280 wide is halved, as on the phone)
            val part = if (p.w > 1280) 2 else 1
            val w = p.w / part; val h = p.h / part
            Memory(w * h * 4L).use { m ->
                val px = ByteArray(w * h * 4)
                var next = 0L
                while (true) {
                    val t = p.next()
                    if (t < 0) break
                    if (t < next) continue
                    p.draw(Pointer.nativeValue(m), w * 4, w, h)
                    m.read(0, px, 0, px.size)
                    next = t + stepMs
                    if (!f(t, grey(px, w, h))) break
                }
            }
        }
    }

    /** Blue, green, red and a fourth to one brightness, weighed as a video's is. */
    internal fun grey(px: ByteArray, w: Int, h: Int) = VideoOcr.Gray(w, h, ByteArray(w * h) { i ->
        val o = i * 4
        (((px[o + 2].toInt() and 255) * 77 + (px[o + 1].toInt() and 255) * 150 + (px[o].toInt() and 255) * 29) shr 8).toByte()
    })
}
