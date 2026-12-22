package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.TrackId

/**
 * Work for the songs AHEAD, held back for a moment after a song change (BitChord study 12-12, user "ㄱㄱ": its staged prep
 * at 0.6 / 1.25 / 1.9 s). The playing song gets everything at once (its cover, mirror and lyrics are made ahead anyway);
 * what the change brings into view further ahead waits, so the skip's slide and dissolve have the CPU:
 *  • [ART_AHEAD_MS]    the covers and mirror sheets of the songs after the next one;
 *  • [LYRICS_AHEAD_MS] the lyrics lookups of the songs ahead, and their artists' pages.
 * (No third stage: the queue is laid out only while it is open, and the queue's own data is not held, so 이어서 재생
 * never shows a stale next song.) The first song after the app starts waits for nothing.
 *
 * [later] runs a function after a delay on the thread that calls [follow]; [kick] is called as each stage comes due, so
 * the follower runs again with what is current then.
 */
class SongStages(private val clock: () -> Long, private val later: (Long, () -> Unit) -> Unit) {
    private var song: TrackId? = null
    private var seen = false
    private var changedAt = Long.MIN_VALUE / 2
    private var generation = 0

    /** On every player state ([id]: the playing song). A new song times the stages from now. */
    fun follow(id: TrackId?, kick: () -> Unit) {
        if (id == song) return
        song = id
        if (!seen || id == null) { seen = id != null; changedAt = Long.MIN_VALUE / 2; return }
        changedAt = clock()
        val g = ++generation
        for (ms in STAGES) later(ms) { if (g == generation) kick() }
    }

    /** Whether the stage [ms] after the last song change has come. */
    fun due(ms: Long): Boolean = clock() - changedAt >= ms

    companion object {
        const val ART_AHEAD_MS = 600L
        const val LYRICS_AHEAD_MS = 1250L
        val STAGES = longArrayOf(ART_AHEAD_MS, LYRICS_AHEAD_MS)
        /** Songs ahead whose art is made at once: the next one (⏭ brings it in). */
        const val ART_AT_ONCE = 1
    }
}
