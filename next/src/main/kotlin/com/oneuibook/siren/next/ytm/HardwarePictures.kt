package com.oneuibook.siren.next.ytm

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.view.Surface
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmStopped
import java.io.IOException

/**
 * A video's pictures, read from [film] (in memory only, core/siren-sources ytm/picture.rs) and decoded by the platform into
 * [surface]. One thread uses it; [attach] and [stop] come from any. No sound: the file holds none.
 */
class HardwarePictures(private val film: YtmFilm) : Pictures {
    private val source = FilmSource(film)
    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    private var format: MediaFormat? = null
    private val info = MediaCodec.BufferInfo()
    private var ready = -1
    private var fed = false
    private var fedAll = false
    override var ended = false
        private set

    private val lock = Any()
    private var surface: Surface? = null

    var width = 0
        private set
    var height = 0
        private set

    /** Reads what the video is; waits for the network. */
    fun read() {
        extractor.setDataSource(source)
        val i = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            ?: throw IOException(source.broke ?: "no picture in it")
        extractor.selectTrack(i)
        val f = extractor.getTrackFormat(i)
        format = f
        width = f.getInteger(MediaFormat.KEY_WIDTH); height = f.getInteger(MediaFormat.KEY_HEIGHT)
    }

    /** The bytes round [ms] on their way, before the pictures there are wanted ([read] first). */
    fun near(ms: Long) = extractor.seekTo(ms * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

    /** The decoder starts, drawing into [to]. */
    fun start(to: Surface) {
        val f = format ?: throw IllegalStateException("not read")
        val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
        val best = if (mime == MediaFormat.MIMETYPE_VIDEO_VP9) PictureDecoders.vp9 else PictureDecoders.h264
        val c = best?.let { runCatching { MediaCodec.createByCodecName(it.name) }.getOrNull() } ?: MediaCodec.createDecoderByType(mime)
        codec = c
        synchronized(lock) { surface = to }
        c.configure(f, to, null, 0)
        c.start()
    }

    override fun next(): Long? {
        if (ready >= 0) return info.presentationTimeUs / 1000L
        val c = codec ?: return null
        while (!fedAll) {
            val i = c.dequeueInputBuffer(0L)
            if (i < 0) break
            val n = c.getInputBuffer(i)?.let { extractor.readSampleData(it, 0) } ?: -1
            fed = true
            if (n >= 0) { c.queueInputBuffer(i, 0, n, extractor.sampleTime, 0); extractor.advance(); continue }
            // (the extractor says "no more" for a broken line too)
            source.broke?.let { throw IOException(it) }
            c.queueInputBuffer(i, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            fedAll = true
        }
        val o = c.dequeueOutputBuffer(info, OUT_WAIT_US)
        if (o < 0) return null
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
            c.releaseOutputBuffer(o, false)
            ended = true
            return null
        }
        ready = o
        return info.presentationTimeUs / 1000L
    }

    override fun show() = letGo(true)
    override fun skip() = letGo(false)

    private fun letGo(draw: Boolean) {
        val o = ready
        if (o < 0) return
        ready = -1
        // (a surface going away waits for the picture on its way into it, and none comes after)
        synchronized(lock) { codec?.releaseOutputBuffer(o, draw && surface != null) }
    }

    override fun seek(ms: Long) {
        letGo(false)
        extractor.seekTo(ms.coerceAtLeast(0L) * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        if (fed) codec?.flush()
        fed = false; fedAll = false; ended = false
    }

    /** The view's surface went (null), or is there again: the decoder goes on into the new one. */
    fun attach(to: Surface?) {
        synchronized(lock) {
            surface = null
            if (to == null) return
            val c = codec ?: return
            c.setOutputSurface(to)
            surface = to
        }
    }

    /** Whatever waits for bytes ends now, and no more are fetched. */
    fun stop() { runCatching { film.stop() } }

    fun release() {
        stop()
        synchronized(lock) { surface = null }
        codec?.let { c -> runCatching { c.stop() }; runCatching { c.release() } }
        codec = null
        runCatching { extractor.release() }
        runCatching { film.destroy() }
    }

    private companion object {
        const val OUT_WAIT_US = 5_000L
    }
}

/** The core's bytes of a video's picture for the platform's extractor. */
private class FilmSource(private val film: YtmFilm) : MediaDataSource() {
    /** Why the bytes ended before the file did. */
    @Volatile var broke: String? = null
        private set
    private val length = film.size()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        val got = try {
            film.read(position, size.toUInt())
        } catch (e: YtmStopped) {
            throw fault((e as? YtmStopped.Failed)?.why ?: "stopped")
        } catch (e: IllegalStateException) {
            // (let go of on another thread)
            throw fault("closed")
        }
        if (got.isEmpty()) return -1
        got.copyInto(buffer, offset)
        return got.size
    }

    private fun fault(why: String): IOException { broke = why; return IOException(why) }

    override fun getSize(): Long = length
    override fun close() {}
}
