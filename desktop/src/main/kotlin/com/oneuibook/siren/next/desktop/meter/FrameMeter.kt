package com.oneuibook.siren.next.desktop.meter

import com.oneuibook.siren.next.ci.FrameStats
import java.util.Locale

/**
 * Where frames come late on the user's PC, the phone's `ci/FrameStats` for the window: a tally of the frames drawn in each kind of
 * movement (a list turned, a page changed, the player coming up, the lyrics going along), and of those drawn while nothing moved
 * and nobody touched anything, which should be none. All times are System.nanoTime's. The shared screens tell their
 * movements through [FrameStats], the window its frames through [WindowThread].
 */
class FrameMeter(private val now: () -> Long = System::nanoTime) : FrameStats.Keeper {
    /** How long the screen shows one frame. */
    @Volatile var period = 1_000_000_000L / 60

    /** One kind of movement. The times are kept in half milliseconds, the last slot being 200 ms and more. */
    private class Tally {
        var goes = 0; var frames = 0; var longest = 0L; var late = 0
        val by = IntArray(3)
        val halves = IntArray(401)
        /** By how often the screen changed in a second: the window may have been on more than one. */
        val rates = java.util.TreeMap<Int, Rate>()

        fun share(part: Double): Double {
            var left = Math.ceil(frames * part).toInt()
            for (i in halves.indices) { left -= halves[i]; if (left <= 0) return (i + 1) / 2.0 }
            return halves.size / 2.0
        }
    }

    /** How often a movement was really drawn: [ns] from one frame to the next, of which nobody asked for the next one for [idle]. */
    private class Rate { var frames = 0; var ns = 0L; var idle = 0L; val second get() = frames * 1e9 / ns }

    private class Move(val id: Long, val name: String, val from: Long, var until: Long) { var counted = false }
    private class Late(val name: String, val held: Long, val made: Long, val drawn: Long) { val all get() = held + made + drawn }

    private val tallies = LinkedHashMap<String, Tally>()
    private val moves = ArrayList<Move>()
    private val worst = ArrayList<Late>()
    private var ids = 0L
    private var page: Move? = null

    /** ns looked at and frames drawn with nothing going on; the second of each: while a song plays. */
    private val stillFor = LongArray(2)
    private val stillFrames = IntArray(2)
    /** The last time anybody did anything, or a movement was over. */
    private var stirred = now()
    private var told = stirred
    /** When the last frame was on the screen. */
    private var last = Long.MIN_VALUE / 2

    /** A song plays: what goes along with it may move by itself. */
    @set:Synchronized var playing = false
        set(v) { if (field != v) { pass(now()); field = v } }
    /** The window is on the screen. */
    @set:Synchronized var seen = false
        set(v) { if (field != v) { pass(now()); field = v; stirred = told } }

    /**
     * A frame is on the screen since [ended]: before it the window's thread was [held] by something else, then [made] is what laying
     * out and recording it took, and [drawn] what the graphics card and the wait for the screen took.
     */
    @Synchronized fun frame(ended: Long, held: Long, made: Long, drawn: Long) {
        pass(ended)
        val all = held + made + drawn
        val from = ended - all
        val before = last
        val idle = maxOf(0L, from - before)
        last = ended
        moves.removeAll { it.until < from }
        if (moves.isEmpty()) { if (ended - stirred > REST) stillFrames[if (playing) 1 else 0]++; return }
        for (m in moves) {
            if (m.from > ended) continue
            val t = tallies.getOrPut(m.name) { if (tallies.size >= NAMES) return else Tally() }
            if (!m.counted) { m.counted = true; t.goes++ }
            t.frames++
            t.halves[(all / 500_000).toInt().coerceIn(0, t.halves.size - 1)]++
            t.longest = maxOf(t.longest, all)
            // (from frame to frame inside the movement; after a pause nothing was to be drawn, which says nothing of the rate)
            if (m.from <= before && idle < PAUSE) t.rates.getOrPut(Math.round(1e9 / period).toInt(), ::Rate).run { frames++; ns += ended - before; this.idle += idle }
            if (all > period * 2) { t.late++; t.by[if (held >= made && held >= drawn) 0 else if (made >= drawn) 1 else 2]++ }
        }
        if (all > period * 2) {
            worst += Late(moves.last().name, held, made, drawn)
            worst.sortByDescending { it.all }
            if (worst.size > WORST) worst.removeLast()
        }
    }

    /** The user did something: what is drawn just after it is not drawn for nothing. */
    @Synchronized fun input() { val t = now(); pass(t); stirred = t }

    @Synchronized override fun began(name: String): Long { val t = now(); pass(t); return Move(++ids, name, t, Long.MAX_VALUE).also { moves += it }.id }

    @Synchronized override fun ended(id: Long) { val t = now(); pass(t); stirred = t; moves.firstOrNull { it.id == id }?.until = t }

    /** A movement nobody says the end of (the wheel, a page that opens): it is over [TOUCHED] after the last of these. */
    @Synchronized override fun touched(name: String) {
        val t = now(); pass(t); stirred = t
        val m = moves.lastOrNull { it.name == name && it.until >= t && it.until != Long.MAX_VALUE } ?: Move(++ids, name, t, t).also { moves += it }
        m.until = t + TOUCHED
    }

    @Synchronized override fun page(name: String?) {
        if (page?.name == name) return
        val t = now(); pass(t)
        page?.until = t
        page = name?.let { n -> Move(++ids, n, t, Long.MAX_VALUE).also { moves += it } }
    }

    /** Counts the time since the last call as still, as far as it was. */
    private fun pass(t: Long) {
        if (seen && moves.none { it.until >= told }) {
            val from = maxOf(told, stirred + REST)
            if (t > from) stillFor[if (playing) 1 else 0] += t - from
        }
        told = t
    }

    @Synchronized fun lines(): List<String> {
        pass(now())
        val out = arrayListOf("frames, one stays ${ms(period)} ms on the screen:")
        for ((name, t) in tallies) out += "  $name: ${t.frames} in ${t.goes} goes, middle ${one(t.share(0.5))}, 95 % ${one(t.share(0.95))}, longest ${ms(t.longest)} ms, ${t.late} over ${ms(period * 2)}" +
            if (t.late == 0) "" else " (thread held ${t.by[0]}, made ${t.by[1]}, drawn ${t.by[2]})"
        if (tallies.isEmpty()) out += "  nothing moved yet"
        // (what the eye gets of a movement: under the screen's own number something holds it up)
        for (hz in tallies.values.flatMapTo(java.util.TreeSet()) { it.rates.keys }) out += "  pictures a second on a screen of $hz Hz: " + tallies.entries.mapNotNull { (name, t) -> t.rates[hz]?.let { name to it } }.joinToString { (name, r) ->
            "$name ${one(r.second)} (${r.frames}" + (if (r.idle >= r.frames * 2_000_000L) ", ${ms(r.idle / r.frames)} ms between them not asked for)" else ")")
        }
        out += "  still for ${stillFor[0] / 1_000_000_000} s: ${stillFrames[0]} frames; while a song played, ${stillFor[1] / 1_000_000_000} s: ${stillFrames[1]}"
        if (worst.isNotEmpty()) out += "  the longest: " + worst.joinToString { "${ms(it.all)} ${it.name} (held ${ms(it.held)}, made ${ms(it.made)}, drawn ${ms(it.drawn)})" }
        return out
    }

    /** Frames drawn while nobody did anything and no song played. */
    val idle: Int @Synchronized get() = stillFrames[0]

    /** How many frames of [name] there were, how many of them late; for the app's check of itself. */
    @Synchronized fun of(name: String): Pair<Int, Int>? = tallies[name]?.let { it.frames to it.late }

    /** Pictures a second of [name] on a screen of [hz] Hz; null: none in a row there. */
    @Synchronized fun rate(name: String, hz: Int): Double? = tallies[name]?.rates?.get(hz)?.second

    private fun ms(ns: Long) = one(ns / 1e6)
    private fun one(ms: Double) = String.format(Locale.ROOT, "%.1f", ms)

    companion object {
        internal const val TOUCHED = 350_000_000L
        /** How long after the last movement a frame still belongs to it: a light going out, a bar fading. */
        internal const val REST = 1_000_000_000L
        /** Nobody asked for a frame this long: the next one begins a new row. */
        private const val PAUSE = 50_000_000L
        private const val NAMES = 32
        private const val WORST = 5
    }
}
