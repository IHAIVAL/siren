package com.oneuibook.siren.next.playback

import android.graphics.SurfaceTexture
import android.view.Surface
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
    /** Where in its loop it is now, ms (picks the ambient's frame, 0.0.15 frame report B). */
    val positionMs: Long get() = 0L
    /**
     * The view's surface again after it went and came back (0.0.15 b65 G4, back from the recent apps): the player kept,
     * paused where it was, draws into [surface] without opening the file again; null: it draws nowhere meanwhile.
     */
    fun attach(surface: Surface?) {}
    fun release()
}

/** How clips are played and read; the tests put in one that needs no surface and gives made-up frames. */
interface ClipPlayers {
    /** The player waits for the view's surface before it opens. */
    val needsSurface: Boolean
    fun make(): ClipPlayer
    /** Runs [then] once the players made here have done all that was asked of them before, on whichever thread that is. */
    fun after(then: () -> Unit) = then()
    /**
     * Tiny frames of [file] every [everyMs] over one loop, [w] × [h] ARGB each, for the ambient glow (0.0.15 frame
     * report B: read once from the file off the main thread, never back from the screen while it plays); null: none.
     * A worker thread.
     */
    fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>?
}

/**
 * Lets a view's [surface] and its [texture] go once no player draws into them any more: a player let go, or taken off its surface, may
 * still be on its way out ([ClipPlayers.after]). The view then leaves its texture to this (onSurfaceTextureDestroyed says false).
 */
fun ClipPlayers.free(surface: Surface?, texture: SurfaceTexture? = null) {
    if (surface != null || texture != null) after { surface?.release(); texture?.release() }
}

/** What the clips' players did this run (the self-test's `canvas:` line, b65 G4). */
object ClipStats {
    @Volatile var opens = 0
    @Volatile var errors = 0
    @Volatile var retries = 0
    @Volatile var lastError = ""
    @Volatile var reattached = 0
    @Volatile var drops = 0
    /** What the platform's players were asked took, ns: on the clips' own thread, and on the screen's (docs/STUTTER_ROUND5_PLAN.md W2: none). */
    val ownNs = java.util.concurrent.atomic.AtomicLong(); val screenNs = java.util.concurrent.atomic.AtomicLong()
    fun line() = "opens $opens, errors $errors" + (if (lastError.isNotEmpty()) " (last $lastError)" else "") +
        ", reopened $retries, surface back $reattached"
}
