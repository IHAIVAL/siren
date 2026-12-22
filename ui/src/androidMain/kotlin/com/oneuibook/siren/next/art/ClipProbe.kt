package com.oneuibook.siren.next.art

import java.io.File

/** Reads what a video file is (its video track), for [MyMotionGate]; null: no video track could be read. */
object ClipProbe {
    fun read(f: File): MyMotionGate.Probe? {
        val ex = android.media.MediaExtractor()
        try {
            ex.setDataSource(f.path)
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return null
            val fmt = ex.getTrackFormat(track)
            val mime = fmt.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
            fun int(k: String) = if (fmt.containsKey(k)) runCatching { fmt.getInteger(k) }.getOrDefault(-1) else -1
            val w0 = int(android.media.MediaFormat.KEY_WIDTH); val h0 = int(android.media.MediaFormat.KEY_HEIGHT)
            val rot = int(android.media.MediaFormat.KEY_ROTATION).coerceAtLeast(0)
            val (w, h) = if (rot == 90 || rot == 270) h0 to w0 else w0 to h0
            ex.selectTrack(track)
            var frames = 0; var last = 0L; var first = -1L
            while (true) {
                val t = ex.sampleTime
                if (t < 0) break
                if (first < 0) first = t
                last = maxOf(last, t)
                frames++
                if (!ex.advance()) break
            }
            val durUs = if (fmt.containsKey(android.media.MediaFormat.KEY_DURATION)) fmt.getLong(android.media.MediaFormat.KEY_DURATION) else last - maxOf(first, 0L)
            var transfer = int(android.media.MediaFormat.KEY_COLOR_TRANSFER)
            if (transfer < 0 && android.os.Build.VERSION.SDK_INT >= 30) transfer = runCatching {
                val r = android.media.MediaMetadataRetriever()
                try { r.setDataSource(f.path); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull() ?: -1 } finally { r.release() }
            }.getOrDefault(-1)
            val hdr = MyMotionGate.hdr(mime, transfer, int(android.media.MediaFormat.KEY_PROFILE))
            return MyMotionGate.Probe(mime, w, h, durUs / 1000L, frames, hdr)
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { ex.release() }
        }
    }
}
