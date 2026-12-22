package com.oneuibook.siren.next.playback

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.Surface
import java.io.File

/** The phone's [ClipPlayers]: the platform's MediaPlayer. */
object MediaClips : ClipPlayers {
    override val needsSurface = true
    override fun make(): ClipPlayer = MediaClipPlayer()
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

private class MediaClipPlayer : ClipPlayer {
    private val main = Handler(Looper.getMainLooper())
    private var mp: MediaPlayer? = null
    private var prepared = false
    private var wantPlay = false
    private var seen = false
    private var source: String? = null
    private var surface: Surface? = null
    private var firstFrame: () -> Unit = {}
    private var tries = 0

    override var durationMs = 0L
        private set

    override val positionMs: Long get() = runCatching { if (prepared) mp?.currentPosition?.toLong() ?: 0L else 0L }.getOrDefault(0L)

    override fun attach(surface: Surface?) {
        this.surface = surface
        val p = mp ?: return
        runCatching {
            p.setSurface(surface)
            // (paused, a picture is drawn again into the new surface: one seek to where it stands)
            if (surface != null && prepared && !p.isPlaying) p.seekTo(p.currentPosition.toLong(), MediaPlayer.SEEK_CLOSEST)
        }
        if (surface != null) ClipStats.reattached++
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
        val firstFrame = firstFrame
        val p = MediaPlayer()
        mp = p
        ClipStats.opens++
        runCatching {
            p.setSurface(surface)
            p.setDataSource(source)
            p.isLooping = true
            p.setVolume(0f, 0f)
            p.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && !seen && mp === p) {
                    seen = true
                    // (paused: the first picture is shown and held)
                    if (!wantPlay) runCatching { p.pause() }
                    main.post(firstFrame)
                }
                false
            }
            p.setOnPreparedListener {
                if (mp !== p) return@setOnPreparedListener
                prepared = true
                durationMs = p.duration.toLong().coerceAtLeast(0L)
                // (started even when paused, so its first picture comes; it stops on that picture)
                p.start()
            }
            // (b65 G4: an error was swallowed and the clip stayed off for the rest of the song; it is opened again,
            // twice at most, and counted for the self-test)
            p.setOnErrorListener { _, what, extra ->
                ClipStats.errors++
                ClipStats.lastError = "$what/$extra"
                if (mp === p && tries < MAX_TRIES) {
                    tries++; ClipStats.retries++
                    main.postDelayed({ if (mp === p) { drop(); open() } }, RETRY_MS)
                }
                true
            }
            p.prepareAsync()
        }.onFailure { ClipStats.errors++; ClipStats.lastError = it.javaClass.simpleName; drop() }
    }

    override fun play(on: Boolean) {
        wantPlay = on
        val p = mp ?: return
        if (!prepared || !seen) return
        runCatching { if (on && !p.isPlaying) p.start() else if (!on && p.isPlaying) p.pause() }
    }

    override fun release() {
        drop()
        source = null; tries = 0; surface = null
    }

    /** Lets the platform player go (the file and the surface are kept for [open] again). */
    private fun drop() {
        val p = mp ?: return
        mp = null; prepared = false; seen = false
        runCatching { p.setOnInfoListener(null); p.setOnPreparedListener(null); p.setOnErrorListener(null); p.reset(); p.release() }
    }

    private companion object {
        const val MAX_TRIES = 2
        const val RETRY_MS = 400L
    }
}
