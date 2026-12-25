package com.oneuibook.siren.next.ytm

import android.view.Surface
import kotlin.math.abs

/** Where the song is, as heard: [mark] counts the seeks. */
class SongPlace(val ms: Long, val playing: Boolean, val mark: Int)

/** The decoded pictures of a video, one at a time in their order. */
interface Pictures {
    /** The time (ms of the video) of the picture that waits to be shown or skipped; null: none is ready yet. May wait a little. */
    fun next(): Long?
    fun show()
    fun skip()
    /** On from the picture at [ms]; those before it that have to be decoded first still come. */
    fun seek(ms: Long)
    /** There are no more. */
    val ended: Boolean
}

/**
 * A video's [Pictures] as the device's own decoder gives them, from the core's bytes in memory, drawn into a view's surface. One
 * thread uses it; [attach] and [stop] come from any.
 */
interface FilmPictures : Pictures {
    val width: Int
    val height: Int
    /** Reads what the video is; waits for the network. */
    fun read()
    /** The bytes round [ms] on their way, before the pictures there are wanted ([read] first). */
    fun near(ms: Long)
    /** The decoder starts, drawing into [to]. */
    fun start(to: Surface)
    /** The view's surface went (null), or is there again: the decoder goes on into the new one. */
    fun attach(to: Surface?)
    /** Whatever waits for bytes ends now, and no more are fetched. */
    fun stop()
    fun release()
}

/**
 * Shows a video's pictures by the song's clock (docs/VIDEO_PLAN.md 2.3): early ones wait, ones more than [LATE] behind are
 * skipped, a pause leaves the last one, and after a jump of the song the last one stays until the new place's is there. The
 * sound is never asked to wait. Plain: times are given.
 */
class PicturePace {
    var shown = 0
        private set
    var skipped = 0
        private set
    /** How many times the pictures could not keep up (not the catching up after a jump). */
    var behind = 0
        private set
    /** The picture on the screen, ms; -1: none yet. */
    @Volatile var at = -1L
        private set

    private var was: SongPlace? = null
    private var wasAt = 0L
    /** The next picture shown is the first of its place: it does not wait while paused. */
    private var first = true
    /** On the way to the song's place after a jump: what is skipped is not falling behind, unless it takes longer than [AGAIN]. */
    private var catching = true
    private var went = 0L
    private var held = false
    private var lateRun = 0
    /** How late the pictures were when the last [RUN] of them began. */
    private var runFrom = 0L
    private var sought = Long.MIN_VALUE / 2
    private var last = -1L

    /** Other pictures of the same video take over (another size): on from the song's place. */
    fun over() { was = null; last = -1L }

    /** One step at [now]; [on]: the pictures move with the song (else the last one stays). Returns how long to wait, ms. */
    fun step(now: Long, place: SongPlace?, on: Boolean, p: Pictures): Long {
        if (place == null) return IDLE
        val w = was
        val jumped = w == null || place.mark != w.mark || abs(place.ms - (w.ms + if (w.playing) now - wasAt else 0L)) > JUMP
        was = place; wasAt = now
        if (!on) held = true
        else if (held) { held = false; if (!jumped) go(place, now, p) }
        if (jumped) go(place, now, p)
        if (held && !first) return IDLE
        if (catching && now - went > AGAIN) catching = false
        val t = p.next() ?: return if (p.ended) IDLE else 0L
        last = t
        val early = t - place.ms - if (place.playing) LEAD else 0L
        return when {
            early > 0 && (place.playing || !first) -> if (place.playing) minOf(early, WAIT) else IDLE
            early >= -LATE -> {
                p.show()
                at = t; shown++; lateRun = 0; first = false; catching = false
                0L
            }
            early < -FAR && now - sought > AGAIN -> { if (!catching) behind++; go(place, now, p); 0L }
            else -> {
                if (lateRun == 0) runFrom = early
                // (slower than the song itself, not on the way back to it after a stop: known soon, and one of them is shown, so
                // that the picture does not stand still for good)
                val slow = !catching && ++lateRun % RUN == 0 && early - runFrom < CATCH
                if (lateRun % RUN == 0) runFrom = early
                if (slow) { behind++; p.show(); at = t; shown++ } else { p.skip(); skipped++ }
                0L
            }
        }
    }

    private fun go(place: SongPlace, now: Long, p: Pictures) {
        first = true; catching = true; went = now; lateRun = 0
        // (a little further on: the pictures between are gone through, quicker than a new start)
        if (last >= 0 && place.ms >= last && place.ms - last < NEAR && !p.ended) return
        sought = now; last = -1L
        p.seek(place.ms)
    }

    companion object {
        /** A picture let go now is on the screen about this much later (the view draws it with its next frame). */
        const val LEAD = 25L
        const val LATE = 40L
        /** This far behind, the pictures between are not gone through any more; at most once in [AGAIN]. */
        const val FAR = 2500L
        const val AGAIN = 4000L
        const val NEAR = 2000L
        /** The song's place moved this much against its own clock: it jumped. */
        const val JUMP = 700L
        /** So many pictures late one after another, and no more than [CATCH] ms nearer to the song for it, are "behind". */
        const val RUN = 8
        const val CATCH = 80L
        const val WAIT = 15L
        const val IDLE = 40L
    }
}
