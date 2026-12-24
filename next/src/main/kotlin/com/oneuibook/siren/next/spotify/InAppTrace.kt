package com.oneuibook.siren.next.spotify

import android.os.SystemClock
import com.oneuibook.siren.next.playback.RingLog
import java.util.Locale

/**
 * 2.0.1 b69 item 3 P1 ("버벅이면 3초쯤에서 돌아": the song went back to the same spot and play / pause took turns every
 * ~2.2 s): what the in-app player's page and the app said to each other lately, for the self test's "in-app player"
 * line, so one report after it happens says who put the old state back.
 *  - the page's heartbeat: while a song plays and for 30 s after, it ticks every 250 ms and says every 10 s how long it
 *    stood still at most ([beat]);
 *  - the page's last [STATES] states (position, paused, song) and every command the app sent it, with the sender;
 *  - Spotify's `/me/player` answers and whether the player's state took them;
 *  - how long ▶ took until the page said that the song plays, and whether the page had rested before ([starts], [rests]);
 *  - each entry notes the hidden web pages alive then ([com.oneuibook.siren.next.ci.WebPages]).
 * Song ids are cut to 4 letters; no names.
 */
object InAppTrace {
    const val STATES = 40
    val states = RingLog(STATES)
    val commands = RingLog(STATES)
    val answers = RingLog(20)
    /** The page's last heartbeats: the longest stand-still in each 10 s, ms. */
    val beats = RingLog(12)
    /** From ▶ to the page's "playing", with what the page was doing before ([SpotifyWebDevice.setRest]). */
    val starts = RingLog(20)
    /** When the page went to rest and when it was woken. */
    val rests = RingLog(20)
    private var askedAt = -1L
    private var askedHow = ""

    /** ▶, with nothing playing on the page, which was [how]; the first of several counts. */
    @Synchronized fun asked(how: String) {
        val now = SystemClock.elapsedRealtime()
        if (askedAt >= 0 && now - askedAt < START_MS) return
        askedAt = now; askedHow = how
    }

    /** The page says that a song plays. */
    @Synchronized fun sounds() {
        if (askedAt < 0) return
        val ms = SystemClock.elapsedRealtime() - askedAt
        askedAt = -1L
        if (ms < START_MS) starts.add("$ms ms (page $askedHow)")
    }
    /** A play that has made no sound by then was another matter. */
    private const val START_MS = 20_000L

    @Volatile var worstBeatMs = 0
        private set
    @Volatile var stalls = 0
        private set
    @Volatile var lastBeatAt = Long.MIN_VALUE / 2
        private set

    /** The page stood still at most [maxGapMs] in the last 10 s (a stall: over [STALL_MS]). */
    fun beat(maxGapMs: Int) {
        lastBeatAt = SystemClock.elapsedRealtime()
        if (maxGapMs > worstBeatMs) worstBeatMs = maxGapMs
        if (maxGapMs > STALL_MS) stalls++
        beats.add("max gap ${maxGapMs}ms" + web())
    }
    const val STALL_MS = 1000

    fun state(paused: Boolean, positionMs: Long, trackId: String) {
        states.add(String.format(Locale.US, "%s %.1fs %s", if (paused) "paused" else "playing", positionMs / 1000.0, trackId.take(4)) + web())
    }

    /** A command sent to the page ([script]), by whoever called the device (read off the call stack). */
    fun command(script: String) {
        commands.add(short(script) + " by " + caller() + web())
    }

    /** A `/me/player` answer ([device], [playing], [positionMs]) and what the player did with it ([outcome]). */
    fun answer(device: String, playing: Boolean?, positionMs: Long?, outcome: String) {
        answers.add("$device playing=$playing" + (positionMs?.let { String.format(Locale.US, " %.1fs", it / 1000.0) } ?: "") + " -> " + outcome)
    }

    private fun web(): String = com.oneuibook.siren.next.ci.WebPages.names().let { if (it.isEmpty()) "" else " [web: $it]" }

    /** "window.sirenPlayer && window.sirenPlayer.seek(11000)" -> "seek(11000)". */
    internal fun short(script: String): String {
        val s = script.substringAfterLast("&& ").removePrefix("window.").removePrefix("sirenPlayer.")
        return s.take(60)
    }

    /** The first caller outside the device and this trace: "SpotifyPlayback.toggle:519". */
    internal fun caller(): String {
        for (e in Throwable().stackTrace) {
            val c = e.className.substringAfterLast('.')
            val base = c.substringBefore('$')
            if (base == "InAppTrace" || base == "SpotifyWebDevice") continue
            return c.substringBefore('$') + "." + e.methodName.substringBefore('$') + ":" + e.lineNumber
        }
        return "?"
    }

    /** The self test's text: heartbeat, states, commands and answers, newest last. */
    fun text(now: Long = SystemClock.elapsedRealtime()): String {
        val sb = StringBuilder()
        sb.append("page heartbeat: ").append(if (lastBeatAt < 0) "none heard" else "last ${(now - lastBeatAt) / 1000}s ago (only while a song plays)")
            .append(", worst stand-still ").append(worstBeatMs).append("ms, stalls over ").append(STALL_MS).append("ms: ").append(stalls).append('\n')
        sb.append("heartbeats: ").append(beats.lines(now).ifEmpty { listOf("none") }.joinToString(" | ")).append('\n')
        sb.append("▶ to playing (last 20): ").append(starts.lines(now).ifEmpty { listOf("none") }.joinToString(" | ")).append('\n')
        sb.append("page at rest (last 20): ").append(rests.lines(now).ifEmpty { listOf("never") }.joinToString(" | ")).append('\n')
        sb.append("states (last $STATES): ").append(states.lines(now).ifEmpty { listOf("none") }.joinToString(" | ")).append('\n')
        sb.append("commands (last $STATES): ").append(commands.lines(now).ifEmpty { listOf("none") }.joinToString(" | ")).append('\n')
        sb.append("Spotify answers (last 20): ").append(answers.lines(now).ifEmpty { listOf("none") }.joinToString(" | "))
        return sb.toString()
    }
}
