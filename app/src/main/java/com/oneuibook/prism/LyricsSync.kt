package com.oneuibook.prism

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Locale

/**
 * L1-D: per-song lyrics sync (docs/LYRICS_DIRECTIVE_L1.md 4.4). Three tools on top of each other:
 *  - nudge (ms): the old per-song offset `lyr_off_<id>`, now ±60 s. Positive = lyrics show earlier.
 *  - rate: lyrics seconds per playback second (0.5–2.0), for versions played faster or slower.
 *  - anchors: "this lyrics time starts at this playback position" pairs (up to 16), for versions that skip or repeat.
 * Rate, anchors and "use as is" are stored in `lyr_sync_<id>` together with a fingerprint of the lyrics they were made
 * for; with other lyrics they are ignored (the nudge always applies).
 *
 * [lyricsPos] runs every frame: the song's state stays in memory and is read again only after a change, and in the
 * steady state it neither parses JSON nor allocates.
 */
object LyricsSync {
    const val MAX_NUDGE_MS = 60_000L
    const val MIN_RATE = 0.5
    const val MAX_RATE = 2.0
    const val MAX_ANCHORS = 16
    /** A new anchor replaces one whose playback position is this close. */
    const val ANCHOR_NEAR_MS = 1500L
    const val RATE_STEP = 0.005
    /** Both lengths must be longer than this to derive a rate from them, and the anchors this far apart. */
    const val MIN_SPAN_MS = 30_000L
    private const val OFF = "lyr_off_"
    private const val SYNC = "lyr_sync_"

    // ------------------------------------------------------------------------------------------- pure arithmetic

    /** D2: the lyrics time shown at playback position [p]. Anchors sorted by playback position. */
    @JvmStatic
    fun lyricsTime(p: Long, rate: Double, nudge: Long, ap: LongArray, al: LongArray, n: Int): Long {
        val v = if (n <= 0) Math.round(p * rate) + nudge else {
            var i = 0
            for (k in 0 until n) if (ap[k] <= p) i = k
            al[i] + Math.round((p - ap[i]) * rate) + nudge
        }
        return Math.max(0L, v)
    }

    /** D2: the playback position at which the line with lyrics time [lyricsMs] is shown (tap on a line). */
    @JvmStatic
    fun playbackTime(lyricsMs: Long, rate: Double, nudge: Long, ap: LongArray, al: LongArray, n: Int, durationMs: Long): Long {
        val t = lyricsMs - nudge
        var q: Long
        if (n <= 0) {
            q = Math.round(t / rate)
        } else {
            var found = -1
            q = 0
            for (i in 0 until n) {
                val c = ap[i] + Math.round((t - al[i]) / rate)
                val lo = if (i == 0) Long.MIN_VALUE else ap[i]
                val hi = if (i == n - 1) Long.MAX_VALUE else ap[i + 1]
                if (c >= lo && c < hi) { q = c; found = i; break }
            }
            if (found < 0) {
                var j = 0
                for (i in 0 until n) if (al[i] <= t) j = i
                q = ap[j] + Math.round((t - al[j]) / rate)
                val lo = if (j == 0) Long.MIN_VALUE else ap[j]
                val hi = if (j == n - 1) Long.MAX_VALUE else ap[j + 1] - 1
                q = Math.max(lo, Math.min(hi, q))
            }
        }
        q = Math.max(0L, q)
        if (durationMs > 0) q = Math.min(durationMs, q)
        return q
    }

    /** D4: rate from the two lengths, or null when they don't allow one (too short, out of range, under 1 % off). */
    @JvmStatic
    fun rateFromLength(srcDurationMs: Long, trackDurationMs: Long): Double? {
        if (srcDurationMs <= MIN_SPAN_MS || trackDurationMs <= MIN_SPAN_MS) return null
        val r = srcDurationMs.toDouble() / trackDurationMs
        if (r < MIN_RATE || r > MAX_RATE || Math.abs(r - 1.0) < 0.01) return null
        return r
    }

    /** D4: rate from the first and last anchor (at least 2, 30 s apart), or null. */
    @JvmStatic
    fun rateFromAnchors(ap: LongArray, al: LongArray, n: Int): Double? {
        if (n < 2) return null
        val dp = ap[n - 1] - ap[0]
        if (dp < MIN_SPAN_MS) return null
        val r = (al[n - 1] - al[0]).toDouble() / dp
        if (r < MIN_RATE || r > MAX_RATE) return null
        return r
    }

    /** D5 summary, e.g. "+1.2s · 104.5% · anchors 2" with the screen's own words for the units. */
    @JvmStatic
    fun summary(nudgeMs: Long, rate: Double, anchors: Int, secondsUnit: String, anchorsWord: String): String {
        val sec = if (nudgeMs == 0L) "0.0" else String.format(Locale.ROOT, "%+.1f", nudgeMs / 1000.0)
        val sb = StringBuilder(sec).append(secondsUnit).append(" · ")
            .append(String.format(Locale.ROOT, "%.1f%%", rate * 100.0))
        if (anchors > 0) sb.append(" · ").append(anchorsWord).append(' ').append(anchors)
        return sb.toString()
    }

    /** "line count|first line time|last line time|source" of the lyrics a rate / anchors were made for. */
    @JvmStatic
    fun fingerprint(r: Lyrics.Result?): String {
        if (r == null || r.lines.isEmpty()) return ""
        return r.lines.size.toString() + "|" + r.lines[0].time + "|" + r.lines[r.lines.size - 1].time + "|" + r.source
    }

    // ------------------------------------------------------------------------------------------- per-song state

    private class State(
        var nudge: Long = 0,
        var rate: Double = 1.0,
        var ap: LongArray = LongArray(MAX_ANCHORS),
        var al: LongArray = LongArray(MAX_ANCHORS),
        var n: Int = 0,
        var fp: String = "",
        var on: Boolean = false,
    ) {
        /** The lyrics [fpOk] was worked out for (by identity), so the fingerprint is built once per result. */
        var checked: Lyrics.Result? = null
        var fpOk = false

        fun copy(): State = State(nudge, rate, ap.copyOf(), al.copyOf(), n, fp, on)
    }

    private val states = HashMap<String, State>()
    private val undo = HashMap<String, ArrayDeque<State>>()

    private fun ctxOf(c: Context?): Context? = c ?: Img.appContext

    /** Drops the in-memory state of a song (its settings changed elsewhere, e.g. Lyrics.setSyncOffsetMs). */
    @JvmStatic
    fun invalidate(trackId: String?) {
        if (trackId == null) return
        synchronized(states) { states.remove(trackId) }
    }

    private fun load(c: Context?, id: String): State {
        states[id]?.let { return it }
        val s = State()
        val ctx = ctxOf(c)
        if (ctx != null) {
            val p = MainActivity.prefs(ctx)
            s.nudge = p.getLong(OFF + id, 0L)
            val raw = p.getString(SYNC + id, null)
            if (raw != null) try {
                val o = JSONObject(raw)
                s.rate = clampRate(o.optDouble("rate", 1.0))
                s.fp = o.optString("fp", "")
                s.on = o.optBoolean("on", false)
                val pa = o.optJSONArray("p"); val la = o.optJSONArray("l")
                if (pa != null && la != null) {
                    val n = Math.min(MAX_ANCHORS, Math.min(pa.length(), la.length()))
                    for (i in 0 until n) { s.ap[i] = pa.optLong(i); s.al[i] = la.optLong(i) }
                    s.n = n
                }
            } catch (e: Exception) { /* a broken entry counts as none */ }
        }
        states[id] = s
        return s
    }

    private fun clampRate(r: Double): Double = if (r.isNaN()) 1.0 else Math.max(MIN_RATE, Math.min(MAX_RATE, r))

    /** The state as it applies to lyrics [r]: rate / anchors / "as is" only when the fingerprint matches. */
    private fun fits(s: State, r: Lyrics.Result?): Boolean {
        if (s.checked !== r || r == null) {
            s.checked = r
            s.fpOk = s.fp.isNotEmpty() && s.fp == fingerprint(r)
        }
        return s.fpOk
    }

    private fun save(c: Context?, id: String, s: State) {
        val ctx = ctxOf(c) ?: return
        val e = MainActivity.prefs(ctx).edit()
        if (s.nudge == 0L) e.remove(OFF + id) else e.putLong(OFF + id, s.nudge)
        if (s.n == 0 && s.rate == 1.0 && !s.on) e.remove(SYNC + id) else {
            val pa = JSONArray(); val la = JSONArray()
            for (i in 0 until s.n) { pa.put(s.ap[i]); la.put(s.al[i]) }
            e.putString(SYNC + id, JSONObject().put("rate", s.rate).put("p", pa).put("l", la).put("fp", s.fp).put("on", s.on).toString())
        }
        e.apply()
        s.checked = null
    }

    /** Before a change: remember the state for undo, and start rate / anchors afresh when they belong to other lyrics. */
    private fun edit(c: Context?, id: String, r: Lyrics.Result?): State {
        val s = load(c, id)
        remember(id, s)
        val fp = fingerprint(r)
        if (s.fp != fp) {
            s.rate = 1.0; s.n = 0; s.on = false; s.fp = fp
        }
        return s
    }

    private fun remember(id: String, s: State) {
        val q = undo.getOrPut(id) { ArrayDeque() }
        q.push(s.copy())
        while (q.size > 50) q.removeLast()
    }

    /** D2 for a song: the lyrics time to show at playback position [p]. Every frame; no allocation once loaded. */
    @JvmStatic
    fun lyricsPos(c: Context?, trackId: String?, r: Lyrics.Result?, p: Long): Long {
        if (trackId == null) return Math.max(0L, p)
        synchronized(states) {
            val s = load(c, trackId)
            return if (fits(s, r)) lyricsTime(p, s.rate, s.nudge, s.ap, s.al, s.n) else lyricsTime(p, 1.0, s.nudge, s.ap, s.al, 0)
        }
    }

    /** D2 for a song: where to seek so the line with lyrics time [lyricsMs] plays (P1). */
    @JvmStatic
    fun seekPos(c: Context?, trackId: String?, r: Lyrics.Result?, lyricsMs: Long, durationMs: Long): Long {
        if (trackId == null) return playbackTime(lyricsMs, 1.0, 0, LongArray(0), LongArray(0), 0, durationMs)
        synchronized(states) {
            val s = load(c, trackId)
            return if (fits(s, r)) playbackTime(lyricsMs, s.rate, s.nudge, s.ap, s.al, s.n, durationMs)
            else playbackTime(lyricsMs, 1.0, s.nudge, s.ap, s.al, 0, durationMs)
        }
    }

    @JvmStatic
    fun nudge(c: Context?, trackId: String?): Long {
        if (trackId == null) return 0
        synchronized(states) { return load(c, trackId).nudge }
    }

    @JvmStatic
    fun rate(c: Context?, trackId: String?, r: Lyrics.Result?): Double {
        if (trackId == null) return 1.0
        synchronized(states) { val s = load(c, trackId); return if (fits(s, r)) s.rate else 1.0 }
    }

    @JvmStatic
    fun anchorCount(c: Context?, trackId: String?, r: Lyrics.Result?): Int {
        if (trackId == null) return 0
        synchronized(states) { val s = load(c, trackId); return if (fits(s, r)) s.n else 0 }
    }

    /** The anchors that apply to [r], as (playback, lyrics) pairs; for tests and the screen. */
    @JvmStatic
    fun anchors(c: Context?, trackId: String?, r: Lyrics.Result?): List<LongArray> {
        if (trackId == null) return emptyList()
        synchronized(states) {
            val s = load(c, trackId)
            if (!fits(s, r)) return emptyList()
            return (0 until s.n).map { longArrayOf(s.ap[it], s.al[it]) }
        }
    }

    /** Moves the nudge by [deltaMs] (clamped to ±60 s). Rate and anchors stay as they are. */
    @JvmStatic
    fun addNudge(c: Context?, trackId: String, deltaMs: Long) {
        synchronized(states) {
            val s = load(c, trackId)
            remember(trackId, s)
            s.nudge = Math.max(-MAX_NUDGE_MS, Math.min(MAX_NUDGE_MS, s.nudge + deltaMs))
            save(c, trackId, s)
        }
    }

    /**
     * D3: "the line with lyrics time [lyricsMs] is sung now, at playback position [p]". Stored as l = lyricsMs − nudge,
     * replacing anchors within 1.5 s of [p] or with the same l. False (nothing changed) when 16 anchors are set.
     */
    @JvmStatic
    fun anchorHere(c: Context?, trackId: String, r: Lyrics.Result?, lyricsMs: Long, p: Long): Boolean {
        synchronized(states) {
            val cur = load(c, trackId)
            val l = lyricsMs - cur.nudge
            val fp = fingerprint(r)
            // would it fit? (same rules as below, on a copy, so a full list changes nothing, not even the undo history)
            var keep = 0
            if (cur.fp == fp) for (i in 0 until cur.n) if (!(Math.abs(cur.ap[i] - p) <= ANCHOR_NEAR_MS || cur.al[i] == l)) keep++
            if (keep >= MAX_ANCHORS) return false
            val s = edit(c, trackId, r)
            val np = LongArray(MAX_ANCHORS); val nl = LongArray(MAX_ANCHORS)
            var n = 0
            var placed = false
            for (i in 0 until s.n) {
                if (Math.abs(s.ap[i] - p) <= ANCHOR_NEAR_MS || s.al[i] == l) continue
                if (!placed && s.ap[i] > p) { np[n] = p; nl[n] = l; n++; placed = true }
                np[n] = s.ap[i]; nl[n] = s.al[i]; n++
            }
            if (!placed) { np[n] = p; nl[n] = l; n++ }
            s.ap = np; s.al = nl; s.n = n
            save(c, trackId, s)
            return true
        }
    }

    /** D4: rate ±0.5 %. */
    @JvmStatic
    fun stepRate(c: Context?, trackId: String, r: Lyrics.Result?, faster: Boolean) {
        synchronized(states) {
            val s = edit(c, trackId, r)
            s.rate = clampRate(Math.round((s.rate + if (faster) RATE_STEP else -RATE_STEP) * 10000.0) / 10000.0)
            save(c, trackId, s)
        }
    }

    /** D4: rate from the lyrics' own length ([Lyrics.Result.srcDurationMs]) and the song's; false when not possible. */
    @JvmStatic
    fun applyRateFromLength(c: Context?, trackId: String, r: Lyrics.Result?, trackDurationMs: Long): Boolean {
        val rate = rateFromLength(r?.srcDurationMs ?: 0, trackDurationMs) ?: return false
        synchronized(states) {
            val s = edit(c, trackId, r)
            s.rate = rate
            save(c, trackId, s)
        }
        return true
    }

    /** D4: rate from the first and last anchor; afterwards only the first anchor stays. False when not possible. */
    @JvmStatic
    fun applyRateFromAnchors(c: Context?, trackId: String, r: Lyrics.Result?): Boolean {
        synchronized(states) {
            val cur = load(c, trackId)
            if (!fits(cur, r)) return false
            val rate = rateFromAnchors(cur.ap, cur.al, cur.n) ?: return false
            val s = edit(c, trackId, r)
            s.rate = rate
            s.n = 1
            save(c, trackId, s)
            return true
        }
    }

    @JvmStatic
    fun resetRate(c: Context?, trackId: String, r: Lyrics.Result?) {
        synchronized(states) {
            val s = edit(c, trackId, r)
            s.rate = 1.0
            save(c, trackId, s)
        }
    }

    /** "Use as is": lyrics of another version are shown as synced lyrics with their own times. */
    @JvmStatic
    fun useAsIs(c: Context?, trackId: String, r: Lyrics.Result?) {
        synchronized(states) {
            val s = edit(c, trackId, r)
            s.on = true
            save(c, trackId, s)
        }
    }

    /** One step back (kept in memory only). False when there is nothing to undo. */
    @JvmStatic
    fun undo(c: Context?, trackId: String): Boolean {
        synchronized(states) {
            val prev = undo[trackId]?.pollFirst() ?: return false
            states[trackId] = prev
            save(c, trackId, prev)
            return true
        }
    }

    /** D5: this song's sync settings removed (both keys). */
    @JvmStatic
    fun reset(c: Context?, trackId: String) {
        synchronized(states) {
            remember(trackId, load(c, trackId))
            states[trackId] = State()
            val ctx = ctxOf(c) ?: return
            MainActivity.prefs(ctx).edit().remove(OFF + trackId).remove(SYNC + trackId).apply()
        }
    }

    /** D5: nudge set, or (for these lyrics) "as is", anchors or a rate other than 100 %. */
    @JvmStatic
    fun isAdjusted(c: Context?, trackId: String?, r: Lyrics.Result?): Boolean {
        if (trackId == null) return false
        synchronized(states) {
            val s = load(c, trackId)
            return s.nudge != 0L || (fits(s, r) && (s.on || s.n > 0 || s.rate != 1.0))
        }
    }

    /** "As is", anchors or a rate other than 100 % set for these lyrics (the nudge not counted). */
    @JvmStatic
    fun hasCurve(c: Context?, trackId: String?, r: Lyrics.Result?): Boolean {
        if (trackId == null) return false
        synchronized(states) {
            val s = load(c, trackId)
            return fits(s, r) && (s.on || s.n > 0 || s.rate != 1.0)
        }
    }

    @JvmStatic
    fun summary(c: Context?, trackId: String?, r: Lyrics.Result?, secondsUnit: String, anchorsWord: String): String {
        if (trackId == null) return summary(0, 1.0, 0, secondsUnit, anchorsWord)
        synchronized(states) {
            val s = load(c, trackId)
            val ok = fits(s, r)
            return summary(s.nudge, if (ok) s.rate else 1.0, if (ok) s.n else 0, secondsUnit, anchorsWord)
        }
    }

    /** Songs with any sync setting (nudge or rate / anchors). */
    @JvmStatic
    fun adjustedCount(c: Context?): Int {
        val ctx = ctxOf(c) ?: return 0
        val ids = HashSet<String>()
        for ((k, v) in MainActivity.prefs(ctx).all) {
            if (k.startsWith(OFF) && v is Long && v != 0L) ids.add(k.substring(OFF.length))
            else if (k.startsWith(SYNC)) ids.add(k.substring(SYNC.length))
        }
        return ids.size
    }

    /** Removes every song's sync settings; returns how many songs had some. */
    @JvmStatic
    fun resetAll(c: Context?): Int {
        val ctx = ctxOf(c) ?: return 0
        val n = adjustedCount(ctx)
        val p = MainActivity.prefs(ctx)
        val e = p.edit()
        for (k in p.all.keys) if (k.startsWith(OFF) || k.startsWith(SYNC)) e.remove(k)
        e.apply()
        synchronized(states) { states.clear(); undo.clear() }
        return n
    }
}
