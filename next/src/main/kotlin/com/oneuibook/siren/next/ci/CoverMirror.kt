package com.oneuibook.siren.next.ci

import java.util.Locale

/**
 * docs/LIVE_MIRROR_PLAN.md 4: what a moving cover's mirror costs while its clip runs on the open player, told apart by whether
 * the mirror follows the clip ([com.oneuibook.siren.next.ui.clipMirror]) or stands still (Settings > Debug, Without.LIVE_MIRROR),
 * so one record compares the two. Each picture of the clip tells that it was shown; a frame counts where such pictures came
 * before and after it. Nothing of the song is in it.
 */
internal object CoverMirror {
    private class Part {
        var ns = 0L; var pictures = 0
        var frames = 0; var late = 0
        /** Of these, the frames in a movement ([FrameStats.moveBegan]). */
        var onWay = 0; var onWayLate = 0
        val gpu = FrameStats.Spread()
    }

    private val live = Part()
    private val still = Part()
    /** The stretch that runs, or ran last: whose it is, from its first picture to its newest (System.nanoTime). */
    private var now: Part? = null
    private var from = 0L
    private var last = 0L
    /** With no picture for this long the clip has rested meanwhile. */
    private const val REST_NS = 250_000_000L

    /** A picture of the clip came at [at], its mirror following it or not. */
    @Synchronized fun picture(follows: Boolean, at: Long = System.nanoTime()) {
        val p = if (follows) live else still
        if (now === p && at - last <= REST_NS) p.ns += at - last else { now = p; from = at }
        p.pictures++
        last = at
    }

    /** A frame of vsync [at] is told (a few frames after it was shown), [late] or not, in a movement ([onWay]) or not. */
    @Synchronized fun frame(at: Long, gpu: Long, late: Boolean, onWay: Boolean) {
        val p = now ?: return
        if (at < from || at - last > REST_NS) return
        p.frames++; if (late) p.late++
        if (onWay) { p.onWay++; if (late) p.onWayLate++ }
        p.gpu.add(gpu)
    }

    /** "moving cover's mirror: live 41 s, 1203 pictures (29.3/s), frames 4920, late 12 (0.2 %), gpu 2.1 / 4.8 ms (median / p95), on a way: frames 310, late 4; still not shown". */
    @Synchronized fun line(): String = if (live.pictures + still.pictures == 0) "moving cover's mirror: not shown\n" else "moving cover's mirror: live ${told(live)}; still ${told(still)}\n"

    private fun told(p: Part): String {
        if (p.pictures == 0) return "not shown"
        val s = p.ns / 1e9
        return String.format(Locale.US, "%.0f s, %d pictures (%.1f/s), frames %d, late %d (%.1f %%), gpu %s, on a way: frames %d, late %d", s, p.pictures, if (s > 0.0) p.pictures / s else 0.0,
            p.frames, p.late, if (p.frames > 0) 100.0 * p.late / p.frames else 0.0,
            if (p.gpu.n == 0) "not told" else String.format(Locale.US, "%.1f / %.1f ms (median / p95)", p.gpu.at(0.5), p.gpu.at(0.95)), p.onWay, p.onWayLate)
    }

    @Synchronized fun reset() {
        for (p in arrayOf(live, still)) { p.ns = 0L; p.pictures = 0; p.frames = 0; p.late = 0; p.onWay = 0; p.onWayLate = 0; p.gpu.clear() }
        now = null; from = 0L; last = 0L
    }
}
