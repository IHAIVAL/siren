package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.spotify.soloist.SoloistNow.Status
import org.json.JSONObject
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * What Soloist was told to do and what it answered ("Result and error events"): a `command_result` names the command it
 * took; an `error` names none, so it is taken for the one that waits longest. What an error says is not kept. And what
 * changed there without having been asked for here: another device of the account pressed it. On the window's thread.
 */
class SoloistControls(private val clock: () -> Long) {
    enum class End(val word: String) { TAKEN("ok"), REFUSED("refused"), NO_ANSWER("no answer"), NOT_SENT("not sent") }

    class Told(val command: String, val at: Long) {
        /** null: it waits for its answer. */
        var end: End? = null; internal set
        internal var ms = 0L
    }

    /** A change of what it plays. */
    enum class Change(val word: String) { PAUSE("pause"), RESUME("resume"), SEEK("seek"), SONG("song") }

    private val last = ArrayDeque<Told>()
    /** When each was last asked for here. */
    private val wanted = HashMap<Change, Long>()
    private val others = ArrayDeque<String>()

    fun told(command: String): Told {
        // (a bar that is dragged: one of them stands for all, or nothing else would be left here)
        if (command == SpotifySoloist.VOLUME) last.firstOrNull { it.command == command && it.end == null }?.let { return it }
        when (command) {
            "pause" -> wants(Change.PAUSE)
            "play" -> wants(Change.RESUME)
            SpotifySoloist.SEEK -> wants(Change.SEEK)
            in SpotifySoloist.OPTIONS -> {}
            else -> started()
        }
        return Told(command, clock()).also { last += it; if (last.size > KEPT) last.removeFirst() }
    }

    /** Another song is started from here, by Spotify's server or by a skip: with it everything may change. */
    fun started() = wants(*Change.entries.toTypedArray())
    private fun wants(vararg c: Change) = clock().let { now -> c.forEach { wanted[it] = now } }

    /** [c] was heard. */
    fun changed(c: Change, at: LocalTime = LocalTime.now()) {
        if (wanted[c]?.let { clock() - it < OWN_MS } == true) return
        others += "${c.word} ${at.format(CLOCK)}"
        if (others.size > OTHERS) others.removeFirst()
        // (the song comes with its place)
        if (c == Change.SONG) wants(Change.RESUME, Change.SEEK)
    }

    fun taken(command: String) {
        val t = last.firstOrNull { it.command == command && it.end == null }
            // (later than was waited for)
            ?: last.lastOrNull { it.command == command && it.end == End.NO_ANSWER } ?: return
        t.over(End.TAKEN)
    }

    /** The command that was refused; null: none was waiting. */
    fun refused(): Told? = last.firstOrNull { it.end == null }?.also { it.over(End.REFUSED) }

    /** Another [command] waits for its answer. */
    fun waits(command: String) = last.any { it.command == command && it.end == null }

    fun notSent(t: Told) = t.over(End.NOT_SENT)

    /** Whether [t] still has no answer: it is not waited for any longer. */
    fun late(t: Told): Boolean = (t.end == null).also { if (it) t.over(End.NO_ANSWER) }

    /** The player that was told is gone, with its answers. */
    fun drop() = last.forEach(::late)

    /** For the report. */
    fun line(): String = last.joinToString { t -> "${t.command} ${t.end?.word ?: "waits"}" + if (t.end == End.TAKEN || t.end == End.REFUSED) " ${t.ms} ms" else "" }.ifEmpty { "none" } +
        "; others: " + others.joinToString().ifEmpty { "none" }

    private fun Told.over(how: End) { end = how; ms = clock() - at }

    companion object {
        private const val KEPT = 10
        private const val OTHERS = 5
        /** A change this soon after it was asked for is what came of that. */
        private const val OWN_MS = 3_000L
        /** This far from where the bar would be the song was moved, and this near its end it ends by itself. */
        private const val NEAR_MS = 2_500L
        private val CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")

        /** What changed from [was] to [n], when that is no way a song goes by itself. */
        fun change(was: SoloistNow, n: SoloistNow, now: Long): Change? {
            val song = was.song ?: return null
            if (!was.active || !n.active) return null
            val at = was.placeAt(now)
            val ends = song.durationMs in 1..at + NEAR_MS
            fun goes(s: Status) = s == Status.PLAYING || s == Status.BUFFERING
            return when {
                n.song?.trackUri != song.trackUri -> Change.SONG.takeUnless { ends }
                goes(was.status) && n.status == Status.PAUSED -> Change.PAUSE
                !goes(was.status) && goes(n.status) -> Change.RESUME
                abs(n.placeAt(now) - at) > NEAR_MS -> Change.SEEK.takeUnless { ends }
                else -> null
            }
        }

        /** What [text] says of a command: its name, or "" for a refusal; null: nothing. */
        fun answer(text: String): String? {
            val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
            return when (o.optString("type")) {
                "command_result" -> o.optString("command").ifEmpty { null }
                "error" -> ""
                else -> null
            }
        }
    }
}
