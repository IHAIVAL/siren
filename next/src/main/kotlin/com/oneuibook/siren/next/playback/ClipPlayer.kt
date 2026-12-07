package com.oneuibook.siren.next.playback

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import java.io.File

/**
 * A Canvas clip's player (docs/CANVAS_PLAN.md 4.2): looping, silent, the picture only. No new library: the platform's
 * MediaPlayer drawing into a TextureView, so the picture moves, scales and is clipped with the cover in every transition.
 * It asks for no audio focus, has no media session and holds no wake lock; the files it plays have no sound track
 * (art/CanvasStore S3), so it never opens a sound output.
 */
interface ClipPlayer {
    /** Plays [file] into [surface]; [firstFrame] runs on the main thread once its first picture is drawn (P1). */
    fun open(file: File, surface: Surface?, firstFrame: () -> Unit)
    /**
     * Plays an https stream (an HLS address) into [surface], never kept (the artist page's moving photo,
     * ARTIST_PAGE_PLAN A8); players that cannot do nothing.
     */
    fun openUrl(url: String, surface: Surface?, firstFrame: () -> Unit) {}
    /** P2: moves with the song's playback; paused, the last picture stays. */
    fun play(on: Boolean)
    /** One loop's length, ms (0 until known). */
    val durationMs: Long
    fun release()
}

/** How clips are played and read back; the tests put in one that needs no surface and gives a made-up frame. */
interface ClipPlayers {
    /** The player waits for the view's surface before it opens. */
    val needsSurface: Boolean
    fun make(): ClipPlayer
    /** The picture now, [w] × [h] (the ambient's and the preview ink's tiny frame), or null. Main thread. */
    fun frame(view: TextureView?, w: Int, h: Int): Bitmap?
}

object MediaClips : ClipPlayers {
    override val needsSurface = true
    override fun make(): ClipPlayer = MediaClipPlayer()
    override fun frame(view: TextureView?, w: Int, h: Int): Bitmap? =
        if (view == null || !view.isAvailable) null else runCatching { view.getBitmap(w, h) }.getOrNull()
}

private class MediaClipPlayer : ClipPlayer {
    private val main = Handler(Looper.getMainLooper())
    private var mp: MediaPlayer? = null
    private var prepared = false
    private var wantPlay = false
    private var seen = false

    override var durationMs = 0L
        private set

    override fun open(file: File, surface: Surface?, firstFrame: () -> Unit) = start(file.path, surface, firstFrame)

    override fun openUrl(url: String, surface: Surface?, firstFrame: () -> Unit) {
        if (url.startsWith("https://")) start(url, surface, firstFrame)
    }

    private fun start(source: String, surface: Surface?, firstFrame: () -> Unit) {
        release()
        val p = MediaPlayer()
        mp = p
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
            p.setOnErrorListener { _, _, _ -> true }
            p.prepareAsync()
        }.onFailure { release() }
    }

    override fun play(on: Boolean) {
        wantPlay = on
        val p = mp ?: return
        if (!prepared || !seen) return
        runCatching { if (on && !p.isPlaying) p.start() else if (!on && p.isPlaying) p.pause() }
    }

    override fun release() {
        val p = mp ?: return
        mp = null; prepared = false; seen = false
        runCatching { p.setOnInfoListener(null); p.setOnPreparedListener(null); p.reset(); p.release() }
    }
}
