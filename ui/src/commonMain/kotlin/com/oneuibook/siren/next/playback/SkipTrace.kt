package com.oneuibook.siren.next.playback

import android.os.SystemClock
import com.oneuibook.siren.next.state.TrackId

/**
 * What each ⏭ / ⏮ did, for the self-test (0.0.15 b65 G11 "두 번째 ⏭에 다른 곡", cause unknown; 0.0.15 skip-latency K3
 * "가끔씩 곡 넘기기 반응이 느려"): when the button was pressed, when the song was asked for, when the first state with
 * another song came, when the screen showed it; whether its art (cover and mirror) was ready at the press; the song the
 * app expected next, the in-app player's own next songs at the press, and the song that came. The last [KEEP] presses.
 * Ids only, never a title, a token or an account.
 */
object SkipTrace {
    class Press(
        val dir: Int,
        val at: Long,
        val from: String?,
        val expected: String?,
        val sdkNext: List<String>,
        val artReady: String,
        slide: Boolean,
    ) {
        @Volatile var slide = slide
        @Volatile var askedMs = -1L
        @Volatile var arrived: String? = null
        @Volatile var arrivedMs = -1L
        @Volatile var shownMs = -1L

        fun line(): String {
            fun ms(v: Long) = if (v < 0) "-" else "${v - at} ms"
            val got = arrived ?: "-"
            val same = when { arrived == null || expected == null -> "?"; arrived == expected -> "as expected"; else -> "OTHER SONG" }
            return (if (dir > 0) "⏭" else "⏮") + (if (slide) " slide" else " at once") +
                " · asked ${ms(askedMs)} · state ${ms(arrivedMs)} · screen ${ms(shownMs)} · art $artReady" +
                " · expected ${expected ?: "-"} · player next ${sdkNext.take(3).joinToString(",").ifEmpty { "-" }} · came $got ($same)"
        }
    }

    const val KEEP = 10
    private val presses = ArrayDeque<Press>()
    /** The in-app player's next songs for the song now (from UpNext.fromPlayer). */
    @Volatile var playerNext: List<String> = emptyList()

    @Synchronized fun press(dir: Int, from: TrackId?, expected: TrackId?, artReady: String, slide: Boolean): Press {
        val p = Press(dir, SystemClock.elapsedRealtime(), from?.value, expected?.value, playerNext, artReady, slide)
        presses.addLast(p)
        while (presses.size > KEEP) presses.removeFirst()
        return p
    }

    /** The song was asked for (the slide's start or at once). */
    @Synchronized fun asked() { presses.lastOrNull()?.takeIf { it.askedMs < 0 }?.askedMs = SystemClock.elapsedRealtime() }

    /** A state with song [id] came. */
    @Synchronized fun state(id: TrackId?) {
        val p = presses.lastOrNull() ?: return
        if (p.arrivedMs >= 0 || id == null || id.value == p.from) return
        p.arrived = id.value; p.arrivedMs = SystemClock.elapsedRealtime()
    }

    /** The player shows song [id]. */
    @Synchronized fun shown(id: TrackId?) {
        val p = presses.lastOrNull() ?: return
        if (p.shownMs >= 0 || id == null || id.value != p.arrived) return
        p.shownMs = SystemClock.elapsedRealtime()
    }

    @Synchronized fun lines(): List<String> = presses.map { it.line() }

    /** Presses whose song was not the one expected. */
    @Synchronized fun others(): Int = presses.count { it.arrived != null && it.expected != null && it.arrived != it.expected }

    @Synchronized fun clear() { presses.clear() }
}
