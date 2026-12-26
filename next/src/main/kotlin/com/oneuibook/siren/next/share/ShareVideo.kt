package com.oneuibook.siren.next.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.oneuibook.siren.next.art.Clip
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min

/**
 * An MP4 made of pictures (docs/SHARE_MOTION_PLAN.md §4.2) or of a song's clip with a picture over it
 * (docs/SHARE_CLIP_PLAN.md 5) or its lines being sung (docs/SHARE_SOUND_PLAN.md 7): the phone's own H.264 encoder, fed through its input
 * surface so that each frame's time is written by hand and does not depend on how fast it is made. It is silent (user 12-25)
 * but for a song file of the user's own, whose sound they asked for ([FilmSound], docs/SHARE_SOUND_PLAN.md; the phone's own
 * AAC encoder). Blocking, all on one worker thread.
 */
internal object ShareVideo {
    private const val TYPE = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val SOUND = MediaFormat.MIMETYPE_AUDIO_AAC
    /** Drawn pictures, and a clip's. */
    private const val BITS = 4_000_000
    private const val CLIP_BITS = 6_000_000
    /** Seconds from one whole picture to the next: a still scene does not breathe each second; a clip moves all the time. */
    private const val KEY_EVERY = 5
    private const val CLIP_KEY_EVERY = 2
    /** The widths tried, the picture's own first. */
    private val WIDTHS = intArrayOf(1080, 720)
    /** An encoder that says nothing for this long has hung. */
    private const val PATIENCE_NS = 5_000_000_000L
    /** Frames of sound in one piece of AAC, and those of nothing Android's own encoder begins with (seen on an emulator: the sound 43 ms late). */
    private const val PIECE = 1024
    private const val LEAD = 2048

    /** What came out: the encoder's name and the film's size. */
    class Made(val codec: String, val w: Int, val h: Int)

    /** [m] into [to], with [sound]. */
    fun write(to: File, m: ShareMotion, sound: FilmSound? = null, done: (Float) -> Unit): Made {
        val b = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val brush = m.Brush()
        var last: ShareMotion.Frame? = null
        return write(to, ShareCard.W, m.plan.h, m.frames, ShareMotion.FPS.toInt(), done, sound) { i ->
            val f = m.frame(i)
            if (i > 0 && last?.same(f) == true) null else { brush.draw(c, f); last = f; b }
        }
    }

    /**
     * [frames] pictures of [w] × [h], [fps] a second. [picture]: the i-th, null where it is the one before it (never for the
     * first; it starts over where the phone can't take the size). [done]: how far it is, 0..1; it may throw to stop.
     */
    fun write(to: File, w: Int, h: Int, frames: Int, fps: Int, done: (Float) -> Unit, sound: FilmSound? = null, picture: (Int) -> Bitmap?): Made =
        write(to, w, h, fps, SharePart.bits(BITS, frames * 1000L / fps), KEY_EVERY, sound) { gl, show ->
            for (i in 0 until frames) {
                picture(i)?.let(gl::load)
                gl.picture()
                show(i * 1_000_000_000L / fps)
                done((i + 1f) / frames)
            }
        }

    /**
     * [clip] playing in the open place of [over], as long as [ClipTimes] has it or [sound] lasts. [done] as above. Every picture and its time
     * are the clip's own.
     */
    fun write(to: File, clip: Clip, over: ShareCard.Over, sound: FilmSound? = null, done: (Float) -> Unit): Made {
        val times = times(clip.file, (sound?.ms ?: 0) * 1000)
        val b = over.picture
        val at = ShareClip.whole(clip, over.at)
        return write(to, b.width, b.height, times.fps, SharePart.bits(CLIP_BITS, times.endUs / 1000), CLIP_KEY_EVERY, sound) { gl, show ->
            gl.load(b)
            Reel(clip.file, times).use { reel ->
                while (reel.next()) {
                    gl.clip(reel.turn, at, b.width.toFloat())
                    gl.picture(over = true)
                    show(reel.atUs * 1000)
                    done((reel.atUs.toFloat() / times.endUs).coerceIn(0f, 1f))
                }
            }
        }
    }

    /** [clip] playing under [m]'s lines, over and over for as long as they are sung; as above. */
    fun write(to: File, clip: Clip, m: ShareMotion, sound: FilmSound? = null, done: (Float) -> Unit): Made {
        val times = times(clip.file, (m.length * 1e6).toLong())
        val b = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val brush = m.Brush()
        val at = ShareClip.whole(clip, checkNotNull(m.clipAt))
        return write(to, b.width, b.height, times.fps, SharePart.bits(CLIP_BITS, times.endUs / 1000), CLIP_KEY_EVERY, sound) { gl, show ->
            var last: ShareMotion.Frame? = null
            Reel(clip.file, times).use { reel ->
                while (reel.next()) {
                    // (the last one is whole, as the first is)
                    val f = m.at(if (reel.atUs + 1_500_000L / times.fps >= times.endUs) m.length else reel.atUs / 1e6f)
                    if (last?.same(f) != true) { b.eraseColor(0); brush.draw(c, f); gl.load(b); last = f }
                    gl.clip(reel.turn, at, b.width.toFloat())
                    gl.picture(over = true)
                    show(reel.atUs * 1000)
                    done((reel.atUs.toFloat() / times.endUs).coerceIn(0f, 1f))
                }
            }
        }
    }

    /** The video track of [f], chosen. */
    private fun open(f: File) = MediaExtractor().also { ex ->
        try {
            ex.setDataSource(f.path)
            ex.selectTrack((0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true })
        } catch (e: Exception) { ex.release(); throw e }
    }

    private fun times(f: File, forUs: Long): ClipTimes {
        val ex = open(f)
        try {
            var first = Long.MAX_VALUE; var last = 0L; var n = 0
            while (ex.sampleTime >= 0) { first = minOf(first, ex.sampleTime); last = maxOf(last, ex.sampleTime); n++; if (!ex.advance()) break }
            check(n > 0) { "an empty clip" }
            return ClipTimes(first, last, n, forUs)
        } finally { ex.release() }
    }

    private fun write(to: File, w: Int, h: Int, fps: Int, bits: Int, keys: Int, sound: FilmSound?, shoot: (Gl, (Long) -> Unit) -> Unit): Made {
        val aac = sound?.let(::Aac)
        var why: Exception? = null
        for (width in WIDTHS) {
            try { return film(to, width, w, h, fps, bits, keys, aac, shoot) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { why?.let(e::addSuppressed); why = e }
        }
        throw why!!
    }

    /** [shoot] draws the pictures one after another, each shown from the time (ns) it then gives. */
    private fun film(to: File, width: Int, w: Int, h: Int, fps: Int, bits: Int, keys: Int, aac: Aac?, shoot: (Gl, (Long) -> Unit) -> Unit): Made {
        val codec = MediaCodec.createEncoderByType(TYPE)
        var input: Surface? = null
        var gl: Gl? = null
        var muxer: MediaMuxer? = null
        try {
            val can = codec.codecInfo.getCapabilitiesForType(TYPE).videoCapabilities!!
            // (whole steps of what the encoder takes; what is over goes from the picture's foot, which is empty)
            val vw = width / can.widthAlignment * can.widthAlignment
            val vh = (h.toLong() * vw / w).toInt() / can.heightAlignment * can.heightAlignment
            check(can.isSizeSupported(vw, vh)) { "${codec.name}: no $vw x $vh" }
            codec.configure(MediaFormat.createVideoFormat(TYPE, vw, vh).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, can.bitrateRange.clamp(bits))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, keys)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface().also { input = it }
            codec.start()
            val mux = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            val out = Out(codec, mux, aac)
            val screen = Gl(surface).also { gl = it }
            screen.start(vw, vh, vh.toFloat() * w / (vw.toFloat() * h))
            shoot(screen) { ns -> screen.show(ns); out.take(end = false) }
            codec.signalEndOfInputStream()
            out.take(end = true)
            // (writes the file's index: without it there is no film)
            mux.stop()
            return Made(codec.name, vw, vh)
        } finally {
            gl?.close()
            runCatching { codec.stop() }
            codec.release()
            input?.release()
            runCatching { muxer?.release() }
        }
    }

    /**
     * The film's sound as the file has it: all of it made before the first picture, as the file can begin only once both its
     * tracks are known. An encoder puts a little of nothing before the sound, and the file has no word for that: it is left
     * out, or everything would be heard so much after it is seen.
     */
    private class Aac(s: FilmSound) {
        class Piece(val atUs: Long, val b: ByteArray, val flags: Int)
        lateinit var format: MediaFormat
            private set
        val pieces: List<Piece>

        init {
            val codec = MediaCodec.createEncoderByType(SOUND)
            try {
                codec.configure(MediaFormat.createAudioFormat(SOUND, s.rate, 2).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, SharePart.SOUND_BITS)
                }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec.start()
                val info = MediaCodec.BufferInfo()
                val made = ArrayList<Pair<ByteArray, Int>>()
                // (as much of nothing after the sound: its end is still in the encoder)
                val all = s.pcm.size + LEAD * 4
                val nothing = ByteArray(LEAD * 4)
                var fed = 0
                var ended = false
                var since = System.nanoTime()
                while (true) {
                    val room = if (ended) -1 else codec.dequeueInputBuffer(0)
                    if (room >= 0) {
                        val b = codec.getInputBuffer(room)!!
                        // (whole frames: two samples of two bytes)
                        val n = min(b.remaining() / 4 * 4, (if (fed < s.pcm.size) s.pcm.size else all) - fed)
                        if (fed < s.pcm.size) b.put(s.pcm, fed, n) else b.put(nothing, fed - s.pcm.size, n)
                        ended = fed + n >= all
                        codec.queueInputBuffer(room, 0, n, fed / 4 * 1_000_000L / s.rate, if (ended) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        fed += n
                    }
                    val i = codec.dequeueOutputBuffer(info, if (room >= 0) 0 else 10_000)
                    if (room >= 0 || i != MediaCodec.INFO_TRY_AGAIN_LATER) since = System.nanoTime()
                    check(System.nanoTime() - since < PATIENCE_NS) { "${codec.name}: no sound" }
                    if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.outputFormat
                    if (i < 0) continue
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        val piece = ByteArray(info.size)
                        codec.getOutputBuffer(i)!!.run { position(info.offset); get(piece) }
                        made += piece to (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv())
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                val lead = if (::format.isInitialized) format.getInteger(MediaFormat.KEY_ENCODER_DELAY, LEAD).takeIf { it in 0..2 * LEAD } ?: LEAD else 0
                pieces = made.drop((lead + PIECE / 2) / PIECE).mapIndexed { i, (b, flags) -> Piece(i * PIECE * 1_000_000L / s.rate, b, flags) }.filter { it.atUs < s.ms * 1000 }
                check(pieces.isNotEmpty()) { "${codec.name}: no sound came" }
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        }
    }

    /** What the encoder gives back, into the file, and [aac] beside it. */
    private class Out(private val codec: MediaCodec, private val mux: MediaMuxer, private val aac: Aac?) {
        private val info = MediaCodec.BufferInfo()
        private var track = -1
        private var ear = -1
        private var heard = 0

        /** The sound up to [us] into the film. */
        private fun sound(us: Long) {
            while (aac != null && heard < aac.pieces.size && aac.pieces[heard].atUs <= us) aac.pieces[heard++].let { p ->
                mux.writeSampleData(ear, ByteBuffer.wrap(p.b), MediaCodec.BufferInfo().apply { set(0, p.b.size, p.atUs, p.flags) })
            }
        }

        /** All there is now; [end]: all there will be. */
        fun take(end: Boolean) {
            var since = System.nanoTime()
            while (true) {
                val i = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                if (i == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!end) return
                    check(System.nanoTime() - since < PATIENCE_NS) { "${codec.name}: no end" }
                    continue
                }
                since = System.nanoTime()
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = mux.addTrack(codec.outputFormat)
                    if (aac != null) ear = mux.addTrack(aac.format)
                    mux.start()
                }
                if (i < 0) continue
                // (the encoder's own settings are in the track's format already)
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    check(track >= 0) { "${codec.name}: a picture before its format" }
                    mux.writeSampleData(track, codec.getOutputBuffer(i)!!, info)
                    sound(info.presentationTimeUs)
                }
                codec.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { if (track >= 0) sound(Long.MAX_VALUE); return }
            }
        }
    }

    /**
     * A clip's pictures one after another, round after round, in the texture GL has bound for a video. On GL's own thread.
     * The rounds are one stream to the decoder, each starting with a whole picture as the first does.
     */
    private class Reel(file: File, private val times: ClipTimes) : AutoCloseable {
        private val ex = open(file)
        private val waker = HandlerThread("share-clip").apply { start() }
        private val here = Semaphore(0)
        private var texture: SurfaceTexture? = null
        private var surface: Surface? = null
        private var codec: MediaCodec? = null
        private val info = MediaCodec.BufferInfo()
        private var firstUs = 0L
        private var round = 0
        private var fed = false
        private var seen = 0
        /** The picture's time in the film, and how it lies in its texture. */
        var atUs = 0L
            private set
        val turn = FloatArray(16)

        init {
            try {
                val format = ex.getTrackFormat(ex.sampleTrackIndex)
                firstUs = ex.sampleTime
                val t = IntArray(1)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glGenTextures(1, t, 0)
                texture = SurfaceTexture(t[0]).apply { setOnFrameAvailableListener({ here.release() }, Handler(waker.looper)) }
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                surface = Surface(texture)
                codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply { configure(format, surface, null, 0); start() }
            } catch (e: Exception) { close(); throw e }
        }

        /** On to the next picture; false: that was the last. */
        fun next(): Boolean {
            val codec = codec!!
            var since = System.nanoTime()
            while (true) {
                if (!fed) feed(codec)
                val i = codec.dequeueOutputBuffer(info, 10_000)
                if (i < 0) { check(System.nanoTime() - since < PATIENCE_NS) { "${codec.name}: no picture" }; continue }
                since = System.nanoTime()
                val over = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || info.presentationTimeUs >= times.endUs
                val wanted = !over && seen++ % times.step == 0
                codec.releaseOutputBuffer(i, wanted)
                if (over) return false
                if (!wanted) continue
                check(here.tryAcquire(PATIENCE_NS, TimeUnit.NANOSECONDS)) { "${codec.name}: a picture that never came" }
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                texture!!.updateTexImage()
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                texture!!.getTransformMatrix(turn)
                atUs = info.presentationTimeUs
                return true
            }
        }

        private fun feed(codec: MediaCodec) {
            val i = codec.dequeueInputBuffer(0)
            if (i < 0) return
            var n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
            if (n < 0 && ++round < times.rounds) {
                ex.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
            }
            if (n < 0) { fed = true; codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); return }
            codec.queueInputBuffer(i, 0, n, ex.sampleTime - firstUs + round * times.roundUs, 0)
            ex.advance()
        }

        override fun close() {
            codec?.let { runCatching { it.stop() }; it.release() }
            surface?.release()
            texture?.release()
            ex.release()
            waker.quit()
        }
    }

    /** The encoder's surface as a screen: a picture on it, or a clip's with a picture over it. */
    private class Gl(surface: Surface) : AutoCloseable {
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var context = EGL14.EGL_NO_CONTEXT
        private var screen = EGL14.EGL_NO_SURFACE
        private var loaded = false
        /** For a picture, and for a video's own kind of texture (made when there is one). */
        private var flat = 0
        private var video = 0
        /** The picture's height in its own width, what is over the screen's foot left out. */
        private var high = 1f

        init {
            try {
                val v = IntArray(2)
                check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL" }
                val found = arrayOfNulls<EGLConfig>(1)
                val n = IntArray(1)
                // (transparency too, though there is none: without it the buffers are of three bytes a pixel, which an encoder may read as black)
                check(EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE), 0, found, 0, 1, n, 0) && n[0] > 0) { "EGL config" }
                context = EGL14.eglCreateContext(display, found[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
                screen = EGL14.eglCreateWindowSurface(display, found[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
                check(EGL14.eglMakeCurrent(display, screen, screen, context)) { "EGL surface ${EGL14.eglGetError()}" }
            } catch (e: Exception) { close(); throw e }
        }

        /** The picture fills the screen [w] × [h] from its top down to the share [tall] of its height. */
        fun start(w: Int, h: Int, tall: Float) {
            high = tall
            flat = program(FRAGMENT)
            GLES20.glViewport(0, 0, w, h)
            val t = IntArray(1)
            // (kept by GL: one of ours could be gone before the last frame)
            GLES20.glGenBuffers(1, t, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, t[0])
            GLES20.glGenTextures(1, t, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0])
            for (f in listOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, f, GLES20.GL_LINEAR)
            for (d in listOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, d, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            // (what is drawn over another comes with its colours already as thin as it is)
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        }

        private fun program(fragment: String): Int {
            val program = GLES20.glCreateProgram()
            for ((type, code) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to fragment)) {
                val s = GLES20.glCreateShader(type)
                GLES20.glShaderSource(s, code); GLES20.glCompileShader(s); GLES20.glAttachShader(program, s)
            }
            for ((n, name) in listOf("at", "of").withIndex()) GLES20.glBindAttribLocation(program, n, name)
            GLES20.glLinkProgram(program)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "GL " + GLES20.glGetProgramInfoLog(program) }
            return program
        }

        /** The texture in [unit] by [program] on the place [l] [t] [r] [b] of the picture (its width 1, its head 0), turned by [turn]; its head is at [head] in it, its foot at [foot]. */
        private fun lay(program: Int, unit: Int, l: Float, t: Float, r: Float, b: Float, head: Float, foot: Float, turn: FloatArray) {
            GLES20.glUseProgram(program)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "s"), unit)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "turn"), 1, false, turn, 0)
            // (x, y on the screen, whose foot is -1; x, y in the texture)
            val x0 = l * 2 - 1; val x1 = r * 2 - 1
            val y0 = 1 - t * 2; val y1 = 1 - b * 2
            val corners = floatArrayOf(x0, y1, 0f, foot, x1, y1, 1f, foot, x0, y0, 0f, head, x1, y0, 1f, head)
            val at = ByteBuffer.allocateDirect(corners.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(corners)
            at.position(0)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, corners.size * 4, at, GLES20.GL_STREAM_DRAW)
            for (n in 0..1) {
                GLES20.glEnableVertexAttribArray(n)
                GLES20.glVertexAttribPointer(n, 2, GLES20.GL_FLOAT, false, 16, n * 8)
            }
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun load(b: Bitmap) {
            if (loaded) GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, b) else GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
            loaded = true
        }

        /** The picture loaded last, whole; [over]: what is on the screen shows through where it is open. */
        fun picture(over: Boolean = false) {
            if (over) GLES20.glEnable(GLES20.GL_BLEND) else GLES20.glDisable(GLES20.GL_BLEND)
            lay(flat, 0, 0f, 0f, 1f, 1f, 0f, high, STRAIGHT)
        }

        /** The clip's picture that is in its texture, all of it on [at] of a picture [w] wide, a row out on every side: the round corners over it have no edge of its own to show. */
        fun clip(turn: FloatArray, at: RectF, w: Float) {
            if (video == 0) video = program(VIDEO)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            val size = IntArray(4)
            GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, size, 0)
            val k = size[2] / w / size[3]
            // (a video's texture has its foot at 0)
            lay(video, 1, (at.left - 1) / w, (at.top - 1) * k, (at.right + 1) / w, (at.bottom + 1) * k, 1f, 0f, turn)
        }

        /** What is drawn is the film's from [ns] on. */
        fun show(ns: Long) {
            val e = GLES20.glGetError()
            check(e == GLES20.GL_NO_ERROR) { "GL $e" }
            EGLExt.eglPresentationTimeANDROID(display, screen, ns)
            check(EGL14.eglSwapBuffers(display, screen)) { "EGL swap ${EGL14.eglGetError()}" }
        }

        /** (Not the display: the app's own screens are drawn on it too.) */
        override fun close() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (screen != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, screen)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
        }

        private companion object {
            const val VERTEX = "attribute vec4 at; attribute vec2 of; uniform mat4 turn; varying vec2 v; void main() { gl_Position = at; v = (turn * vec4(of, 0.0, 1.0)).xy; }"
            const val FRAGMENT = "precision highp float; varying vec2 v; uniform sampler2D s; void main() { gl_FragColor = texture2D(s, v); }"
            const val VIDEO = "#extension GL_OES_EGL_image_external : require\nprecision highp float; varying vec2 v; uniform samplerExternalOES s; void main() { gl_FragColor = vec4(texture2D(s, v).rgb, 1.0); }"
            val STRAIGHT = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
        }
    }
}
