package com.oneuibook.siren.next.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException

/**
 * A silent MP4 made of pictures (docs/SHARE_MOTION_PLAN.md §4.2): the phone's own H.264 encoder, fed through its input
 * surface so that each frame's time is written by hand and does not depend on how fast it is made. There is no sound track
 * (user 12-25). Blocking, all on one worker thread.
 */
internal object ShareVideo {
    private const val TYPE = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val BITS = 4_000_000
    /** Seconds from one whole picture to the next: a still scene does not breathe each second. */
    private const val KEY_EVERY = 5
    /** The widths tried, the picture's own first. */
    private val WIDTHS = intArrayOf(1080, 720)
    /** An encoder that says nothing for this long has hung. */
    private const val PATIENCE_NS = 5_000_000_000L

    /** What came out: the encoder's name and the film's size. */
    class Made(val codec: String, val w: Int, val h: Int)

    /** [m] into [to]. */
    fun write(to: File, m: ShareMotion, done: (Float) -> Unit): Made {
        val b = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val brush = m.Brush()
        var last: ShareMotion.Frame? = null
        return write(to, ShareCard.W, m.plan.h, m.frames, ShareMotion.FPS.toInt(), done) { i ->
            val f = m.frame(i)
            if (i > 0 && last?.same(f) == true) null else { brush.draw(c, f); last = f; b }
        }
    }

    /**
     * [frames] pictures of [w] × [h], [fps] a second. [picture]: the i-th, null where it is the one before it (never for the
     * first; it starts over where the phone can't take the size). [done]: how far it is, 0..1; it may throw to stop.
     */
    fun write(to: File, w: Int, h: Int, frames: Int, fps: Int, done: (Float) -> Unit, picture: (Int) -> Bitmap?): Made {
        var why: Exception? = null
        for (width in WIDTHS) {
            try { return film(to, width, w, h, frames, fps, done, picture) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { why?.let(e::addSuppressed); why = e }
        }
        throw why!!
    }

    private fun film(to: File, width: Int, w: Int, h: Int, frames: Int, fps: Int, done: (Float) -> Unit, picture: (Int) -> Bitmap?): Made {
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
                setInteger(MediaFormat.KEY_BIT_RATE, can.bitrateRange.clamp(BITS))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, KEY_EVERY)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface().also { input = it }
            codec.start()
            val mux = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            val out = Out(codec, mux)
            val screen = Gl(surface).also { gl = it }
            screen.start(vw, vh, vh.toFloat() * w / (vw.toFloat() * h))
            for (i in 0 until frames) {
                picture(i)?.let(screen::load)
                screen.show(i * 1_000_000_000L / fps)
                out.take(end = false)
                done((i + 1f) / frames)
            }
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

    /** What the encoder gives back, into the file. */
    private class Out(private val codec: MediaCodec, private val mux: MediaMuxer) {
        private val info = MediaCodec.BufferInfo()
        private var track = -1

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
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(codec.outputFormat); mux.start() }
                if (i < 0) continue
                // (the encoder's own settings are in the track's format already)
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    check(track >= 0) { "${codec.name}: a picture before its format" }
                    mux.writeSampleData(track, codec.getOutputBuffer(i)!!, info)
                }
                codec.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }
    }

    /** The encoder's surface as a screen that shows one picture at a time. */
    private class Gl(surface: Surface) : AutoCloseable {
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var context = EGL14.EGL_NO_CONTEXT
        private var screen = EGL14.EGL_NO_SURFACE
        private var loaded = false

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
            val program = GLES20.glCreateProgram()
            for ((type, code) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to FRAGMENT)) {
                val s = GLES20.glCreateShader(type)
                GLES20.glShaderSource(s, code); GLES20.glCompileShader(s); GLES20.glAttachShader(program, s)
            }
            GLES20.glLinkProgram(program)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "GL " + GLES20.glGetProgramInfoLog(program) }
            GLES20.glUseProgram(program)
            GLES20.glViewport(0, 0, w, h)
            // (x, y on the screen, whose foot is -1; x, y on the picture, whose head is 0)
            val corners = floatArrayOf(-1f, -1f, 0f, tall, 1f, -1f, 1f, tall, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f)
            val b = ByteBuffer.allocateDirect(corners.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(corners)
            b.position(0)
            // (kept by GL: one of ours could be gone before the last frame)
            val t = IntArray(1)
            GLES20.glGenBuffers(1, t, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, t[0])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, corners.size * 4, b, GLES20.GL_STATIC_DRAW)
            for ((n, name) in listOf("at", "of").withIndex()) {
                val a = GLES20.glGetAttribLocation(program, name)
                GLES20.glEnableVertexAttribArray(a)
                GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 16, n * 8)
            }
            GLES20.glGenTextures(1, t, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0])
            for (f in listOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, f, GLES20.GL_LINEAR)
            for (d in listOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, d, GLES20.GL_CLAMP_TO_EDGE)
        }

        fun load(b: Bitmap) {
            if (loaded) GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, b) else GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
            loaded = true
        }

        /** The picture loaded last is the film's from [ns] on. */
        fun show(ns: Long) {
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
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
            const val VERTEX = "attribute vec4 at; attribute vec2 of; varying vec2 v; void main() { gl_Position = at; v = of; }"
            const val FRAGMENT = "precision highp float; varying vec2 v; uniform sampler2D s; void main() { gl_FragColor = vec4(texture2D(s, v).rgb, 1.0); }"
        }
    }
}
