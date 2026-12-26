package com.oneuibook.siren.next.lyrics

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File

/** What [VideoOcr] asks of the phone; the PC's answers are in ui/src/desktopMain under the same name. */
object VideoDevice {
    const val HERE = true
    /** (no network, no models in unit tests) */
    val OFF: Boolean = "robolectric" == android.os.Build.FINGERPRINT
    /** The picture's file while it is read, in the cache. */
    const val FILE = "ocr_video.part"

    fun plays(mime: String): Boolean = mime.contains("avc1") || mime.contains("vp9") || mime.contains("vp09")

    fun charging(c: Context): Boolean =
        try { c.getSystemService(android.os.BatteryManager::class.java)?.isCharging == true } catch (_: Exception) { false }

    /** The ONNX Runtime is in the app: nothing to fetch. */
    @Suppress("UNUSED_PARAMETER") fun engine(c: Context): String? = null

    /** Whether the app's window is in front; null: it has none. */
    fun inFront(): Boolean? = VideoWeb.host()?.hasWindowFocus()

    /** See [VideoWeb.play]. */
    fun watch(videoId: String, stepMs: Long, log: StringBuilder, maxFrames: Int, stopIf: (() -> String?)?, f: (Long, VideoOcr.Gray) -> Unit): Int =
        VideoWeb.play(videoId, stepMs, log, maxFrames, stopIf, f)

    /** Decodes [file]'s video track and hands one frame per [stepMs] to [f] (false stops). */
    fun decode(file: File, stepMs: Long, f: (Long, VideoOcr.Gray) -> Boolean) {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(file.path)
            var track = -1
            for (i in 0 until ex.trackCount) if ((ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) { track = i; break }
            if (track < 0) return
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            c.configure(fmt, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var next = 0L
            while (true) {
                if (!inDone) {
                    val ii = c.dequeueInputBuffer(10_000)
                    if (ii >= 0) {
                        val buf = c.getInputBuffer(ii)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) { c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { c.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 10_000)
                if (oi < 0) continue
                val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                val tMs = info.presentationTimeUs / 1000
                var go = true
                if (info.size > 0 && tMs >= next) {
                    val img = c.getOutputImage(oi)
                    if (img != null) {
                        val g = try { luma(img) } finally { img.close() }
                        next = tMs + stepMs
                        go = f(tMs, g)
                    }
                }
                c.releaseOutputBuffer(oi, false)
                if (eos || !go) break
            }
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            ex.release()
        }
    }

    private fun luma(img: android.media.Image): VideoOcr.Gray {
        val crop = img.cropRect
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        // (a picture over 720 lines wide is halved: the lines are big enough and the reading takes a quarter)
        val step = if (crop.width() > 1280) 2 else 1
        val w = crop.width() / step
        val h = crop.height() / step
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            val row = (crop.top + y * step) * rs
            for (x in 0 until w) out[y * w + x] = buf.get(row + (crop.left + x * step) * ps)
        }
        return VideoOcr.Gray(w, h, out)
    }
}
