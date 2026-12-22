package com.oneuibook.siren.next.state

/**
 * b67 C1 (0.0.17 plan B, the lyrics' own clock): the lyrics' time runs by itself from frame to frame and eases toward
 * each report the player sends, a little faster or slower ([MAX_RATE] at most), never back: a report 0.15 s off is
 * gone in about 3 s and nothing jumps. It takes a report at once only where the user expects it to: a seek the user
 * asked for ([Playback.seekMark]), a song change, play ↔ pause, the clock [LAG_SNAP] behind or [BACK_SNAP] ahead (a
 * seek made elsewhere), or no frame for [MAX_GAP]. Paused, it stands where the player stands. The speed (local music)
 * is kept.
 *
 * One for the app (C2): the lyrics page, the preview, the translation's follow and a tap on a line read the same time.
 * The progress bar and the times keep [Playback.positionAt].
 */
class LyricClock {
    private var key: Any? = null
    private var mark = Int.MIN_VALUE
    private var playing = false
    private var mine = 0.0
    private var lastNow = Long.MIN_VALUE
    private var lastReport = Long.MIN_VALUE

    // C5, for the self-test: reports seen, the clock's distance from each when it came, snaps taken
    @Volatile var reports = 0
        private set
    @Volatile var errSumMs = 0L
        private set
    @Volatile var snaps = 0
        private set
    private var since = Long.MIN_VALUE
    @Volatile private var spanMs = 0L

    /** The lyrics' time (ms) for the song [key] playing as [p], at [nowMs] (monotonic). */
    fun at(p: Playback, key: Any?, nowMs: Long): Long {
        val target = p.heardAt(nowMs).toDouble()
        val dt = nowMs - lastNow
        val first = lastNow == Long.MIN_VALUE
        val snap = first || key != this.key || p.seekMark != mark || p.playing != playing || !p.playing ||
            dt < 0 || dt > MAX_GAP || target - mine > LAG_SNAP || mine - target > BACK_SNAP
        if (snap) {
            if (!first && p.playing) snaps++
            mine = target
        } else {
            // (the distance from the report once this frame's own time has run)
            val err = target - (mine + dt * p.speed)
            val rate = 1.0 + (err / TAU).coerceIn(-MAX_RATE, MAX_RATE)
            // (never back: at most where it was)
            mine = maxOf(mine, mine + dt * p.speed * rate)
        }
        if (p.reportedAtMs != lastReport) {
            if (!first && !snap && p.playing) { reports++; errSumMs += kotlin.math.abs(target - mine).toLong() }
            lastReport = p.reportedAtMs
        }
        if (since == Long.MIN_VALUE) since = nowMs
        spanMs = nowMs - since
        this.key = key; mark = p.seekMark; playing = p.playing; lastNow = nowMs
        val d = p.durationMs
        val out = mine.toLong()
        return if (d > 0) out.coerceIn(0, d) else out.coerceAtLeast(0)
    }

    /** C5: the self-test's line. */
    fun report(): String {
        val min = spanMs / 60_000.0
        val perMin = if (min > 0.05) reports / min else 0.0
        val err = if (reports > 0) errSumMs / reports else 0L
        return "lyricClock: reports/min=${"%.1f".format(perMin)} meanErr=${err}ms snaps=$snaps"
    }

    companion object {
        /** The most the clock runs faster or slower to meet a report (±5%). */
        const val MAX_RATE = 0.05
        /** How hard it leans in: an error of TAU ms asks for 100% (capped by [MAX_RATE]). */
        const val TAU = 500.0
        /** Behind by more: taken at once. */
        const val LAG_SNAP = 400.0
        /** Ahead by more (a seek back made elsewhere): taken at once. */
        const val BACK_SNAP = 1000.0
        /** No frame read the clock for this long: taken at once. */
        const val MAX_GAP = 1000L
    }
}
