package com.oneuibook.siren.next.look

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * What only the lyrics' way's own diagnosis switches (docs/STUTTER_ROUND5_PLAN.md W5, ci/WayTrial on the phone), beside [Without]: the
 * layers as they were in 3.22.0, so that one record tells what each of them cost. Nothing else sets one, no setting shows
 * them, and all are back as the diagnosis ends. Compose state: what is on screen follows at once.
 */
enum class Trial {
    /** The stage's fading mirror in a layer of its own round the mirror's ([Stage]). */
    STAGE_LAYER,
    /** The lyrics page's strength on a layer of its own round the lines' ([com.oneuibook.siren.next.ui.LyricsPage]). */
    PAGE_LAYER;

    /** Switched on now. */
    val now: Boolean get() = bits shr ordinal and 1 == 1

    companion object {
        private var bits by mutableIntStateOf(0)
        fun set(what: Set<Trial>) { bits = what.fold(0) { b, t -> b or (1 shl t.ordinal) } }
    }
}
