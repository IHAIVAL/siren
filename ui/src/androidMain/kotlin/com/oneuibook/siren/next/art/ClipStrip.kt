package com.oneuibook.siren.next.art

import java.io.File

/** S3: a clip's picture alone, its sound track left out (platform MediaExtractor + MediaMuxer, no new library). */
object ClipStrip {
    /** The long side of a clip's still (b67 N2/N3), px. */
    const val STILL_MAX = 720

    /**
     * Writes [src]'s first picture to [dst] as a JPEG, its long side at most [maxPx] ([STILL_MAX]; a custom moving cover's
     * picture for the player's cover is larger, MyMotionStore); false when it could not.
     */
    fun firstPicture(src: File, dst: File, maxPx: Int = STILL_MAX): Boolean {
        val r = android.media.MediaMetadataRetriever()
        try {
            r.setDataSource(src.absolutePath)
            val w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return false
            val h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return false
            if (w <= 0 || h <= 0) return false
            val k = minOf(1f, maxPx / maxOf(w, h).toFloat())
            val bm = r.getScaledFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, (w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1))
                ?: return false
            try { dst.outputStream().use { o -> return bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, o) } } finally { bm.recycle() }
        } catch (_: Exception) {
            return false
        } finally {
            runCatching { r.release() }
        }
    }

    /** Copies [src]'s video track into [dst]; its picture's size as shown (rotation applied), or null. */
    fun videoOnly(src: File, dst: File): IntArray? {
        val ex = android.media.MediaExtractor()
        var mux: android.media.MediaMuxer? = null
        try {
            ex.setDataSource(src.path)
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return null
            val fmt = ex.getTrackFormat(track)
            val w = fmt.getInteger(android.media.MediaFormat.KEY_WIDTH)
            val h = fmt.getInteger(android.media.MediaFormat.KEY_HEIGHT)
            val rot = if (fmt.containsKey(android.media.MediaFormat.KEY_ROTATION)) fmt.getInteger(android.media.MediaFormat.KEY_ROTATION) else 0
            val m = android.media.MediaMuxer(dst.path, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            mux = m
            if (rot != 0) m.setOrientationHint(rot)
            val out = m.addTrack(fmt)
            m.start()
            ex.selectTrack(track)
            val cap = if (fmt.containsKey(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)) fmt.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE) else 0
            val buf = java.nio.ByteBuffer.allocate(maxOf(cap, 2 * 1024 * 1024))
            val info = android.media.MediaCodec.BufferInfo()
            var frames = 0
            while (true) {
                val n = ex.readSampleData(buf, 0)
                if (n < 0) break
                val key = (ex.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                info.set(0, n, ex.sampleTime, if (key) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                m.writeSampleData(out, buf, info)
                frames++
                ex.advance()
            }
            m.stop()
            if (frames == 0) return null
            return if (rot == 90 || rot == 270) intArrayOf(h, w) else intArrayOf(w, h)
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { mux?.release() }
            runCatching { ex.release() }
        }
    }
}
