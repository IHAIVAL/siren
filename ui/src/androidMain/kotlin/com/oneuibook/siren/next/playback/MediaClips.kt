package com.oneuibook.siren.next.playback

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import java.io.File

/** The phone's [ClipPlayers]: the platform's MediaPlayer. */
object MediaClips : ClipPlayers {
    override val needsSurface = true
    override fun make(): ClipPlayer = MediaClipPlayer()
    /** The one thread the platform's players are asked on, whichever clip they are of; it waits when there is nothing to do. */
    internal val lane by lazy { Handler(HandlerThread("siren-clips").apply { start() }.looper) }
    /** [source] starts: one line for a clip, however often it is begun again. On [lane]. */
    internal fun started(source: String, plays: Boolean) {
        if (source == told) return
        told = source
        EventLogs.buds.add("clip started, muted" + if (plays) "" else ", for its first picture")
    }
    private var told: String? = null
    override fun after(then: () -> Unit) { lane.post(then) }
    override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = runCatching {
        val r = android.media.MediaMetadataRetriever()
        try {
            r.setDataSource(file.path)
            val dur = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val out = ArrayList<IntArray>()
            var t = 0L
            do {
                val b = r.getScaledFrameAtTime(t * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
                if (b != null) {
                    val sb = if (b.width == w && b.height == h) b else Bitmap.createScaledBitmap(b, w, h, true)
                    val px = IntArray(w * h)
                    sb.getPixels(px, 0, w, 0, 0, w, h)
                    out += px
                }
                t += everyMs
            } while (t < dur && out.size < MAX_FRAMES)
            out.takeIf { it.isNotEmpty() }
        } finally { runCatching { r.release() } }
    }.getOrNull()

    /** At most this many frames of one clip (a 16 s loop at 0.5 s). */
    const val MAX_FRAMES = 32
}

/**
 * A clip on the platform's MediaPlayer. Asked on the main thread and telling there; the platform player itself is made, given its file,
 * played and let go on the clips' one thread ([MediaClips.lane]), in the order asked (docs/STUTTER_ROUND5_PLAN.md W2: letting it go took the
 * screen's thread 15 to 56 ms in the last frames of the player's closing). One shut and another opened at once are never two.
 */
private class MediaClipPlayer : ClipPlayer {
    private val main = Handler(Looper.getMainLooper())
    private val lane get() = MediaClips.lane
    /** The opening that counts now. Main thread. */
    private var now: Opening? = null
    @Volatile private var wantPlay = false
    private var source: String? = null
    private var surface: Surface? = null
    private var firstFrame: () -> Unit = {}
    private var tries = 0

    override var durationMs = 0L
        private set

    override val positionMs: Long get() = now?.positionMs ?: 0L

    override fun attach(surface: Surface?) {
        this.surface = surface
        val o = now ?: return
        ask { o.attach(surface) }
    }

    override fun open(file: File, surface: Surface?, firstFrame: () -> Unit) = start(file.path, surface, firstFrame)

    override fun openUrl(url: String, surface: Surface?, firstFrame: () -> Unit) {
        if (url.startsWith("https://")) start(url, surface, firstFrame)
    }

    private fun start(source: String, surface: Surface?, firstFrame: () -> Unit) {
        release()
        this.source = source; this.surface = surface; this.firstFrame = firstFrame
        open()
    }

    private fun open() {
        val source = source ?: return
        val o = Opening()
        val into = surface
        now = o
        ask { o.open(source, into) }
    }

    override fun play(on: Boolean) {
        wantPlay = on
        val o = now ?: return
        ask { o.play() }
    }

    override fun release() {
        drop()
        source = null; tries = 0; surface = null
    }

    /** [what] the platform's player is asked, on the clips' thread; how long it took is counted (docs/STUTTER_ROUND5_PLAN.md W0-5). */
    private fun ask(what: () -> Unit) {
        lane.post {
            val t0 = System.nanoTime()
            try { what() } finally {
                (if (android.os.Looper.myLooper() === android.os.Looper.getMainLooper()) ClipStats.screenNs else ClipStats.ownNs).addAndGet(System.nanoTime() - t0)
            }
        }
    }

    /** Lets the platform player go (the file and the surface are kept for [open] again). */
    private fun drop() {
        val o = now ?: return
        now = null; o.gone = true
        ask { o.end() }
    }

    /** One opening of the clip: its platform player and how far it is. All on the clips' thread but [positionMs]. */
    private inner class Opening {
        @Volatile private var mp: MediaPlayer? = null
        @Volatile private var prepared = false
        private var seen = false
        /** Let go: what still comes of it counts no more. */
        @Volatile var gone = false

        val positionMs: Long get() = runCatching { if (prepared && !gone) mp?.currentPosition?.toLong() ?: 0L else 0L }.getOrDefault(0L)

        /** [then] on the main thread, if this opening still counts there. */
        private fun tell(then: () -> Unit) { main.post { if (now === this) then() } }

        fun open(source: String, into: Surface?) {
            if (gone) return
            ClipStats.opens++
            runCatching {
                val p = MediaPlayer()
                mp = p
                p.setSurface(into)
                p.setDataSource(source)
                p.isLooping = true
                p.setVolume(0f, 0f)
                p.setOnInfoListener { _, what, _ ->
                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && !seen && !gone) {
                        seen = true
                        // (paused: the first picture is shown and held)
                        if (!wantPlay) runCatching { p.pause() }
                        tell { firstFrame() }
                    }
                    false
                }
                p.setOnPreparedListener {
                    if (gone) return@setOnPreparedListener
                    prepared = true
                    val long = p.duration.toLong().coerceAtLeast(0L)
                    tell { durationMs = long }
                    // (started even when paused, so its first picture comes; it stops on that picture)
                    p.start()
                    MediaClips.started(source, wantPlay)
                }
                // (b65 G4: an error was swallowed and the clip stayed off for the rest of the song; it is opened again,
                // twice at most, and counted for the self-test)
                p.setOnErrorListener { _, what, extra ->
                    ClipStats.errors++
                    ClipStats.lastError = "$what/$extra"
                    tell { again() }
                    true
                }
                p.prepareAsync()
            }.onFailure { ClipStats.errors++; ClipStats.lastError = it.javaClass.simpleName; end() }
        }

        /** Opened anew a moment later, [MAX_TRIES] times at most. Main thread. */
        private fun again() {
            if (tries >= MAX_TRIES) return
            tries++; ClipStats.retries++
            main.postDelayed({ if (now === this) { drop(); this@MediaClipPlayer.open() } }, RETRY_MS)
        }

        fun play() {
            val p = mp ?: return
            if (!prepared || !seen || gone) return
            val on = wantPlay
            runCatching { if (on && !p.isPlaying) p.start() else if (!on && p.isPlaying) p.pause() }
        }

        fun attach(to: Surface?) {
            val p = mp ?: return
            runCatching {
                p.setSurface(to)
                // (paused, a picture is drawn again into the new surface: one seek to where it stands)
                if (to != null && prepared && !p.isPlaying) p.seekTo(p.currentPosition.toLong(), MediaPlayer.SEEK_CLOSEST)
            }
            if (to != null) ClipStats.reattached++
        }

        fun end() {
            val p = mp ?: return
            mp = null; prepared = false; seen = false
            ClipStats.drops++
            runCatching { p.setOnInfoListener(null); p.setOnPreparedListener(null); p.setOnErrorListener(null); p.reset(); p.release() }
        }
    }

    private companion object {
        const val MAX_TRIES = 2
        const val RETRY_MS = 400L
    }
}
