package com.oneuibook.siren.next.look

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.mocharealm.accompanist.lyrics.ui.stateForAll

/**
 * What only the lyrics' way's own diagnosis switches (docs/STUTTER_ROUND5_PLAN.md W5, ci/WayTrial on the phone), beside [Without] and
 * the library's own ([com.mocharealm.accompanist.lyrics.ui.LyricsHooks]). Nothing else sets one, no setting shows them, and all are back as
 * the diagnosis ends. Compose state: what is on screen follows at once.
 */
enum class Trial {
    // What was drawn off the screen in 3.22.0 for nothing that is seen, back again: one record tells what each of them cost.
    /** The stage's fading mirror in a layer of its own round the mirror's ([Stage]). */
    STAGE_LAYER,
    /** The lyrics page's strength on a layer of its own round the lines' ([com.oneuibook.siren.next.ui.LyricsPage]). */
    PAGE_LAYER,
    /** The strip under the player drawn anew, and its shadow blurred anew, whenever it is at another place ([com.oneuibook.siren.next.ui.Strip]). */
    STRIP_AGAIN,
    // The same of 26.1227.1.
    /** The stage's mirror and its melts drawn over one another in a layer as large as the window ([MeltedSheet]). */
    MIRROR_LAYER,
    /** The backing of a page's header bar in a layer as large as the page, there or not ([com.oneuibook.siren.next.browse.PageFrame]). */
    BAR_BACK,
    // What is seen, left out or changed for as long as it is measured without.
    /** The stage's mirrors gone, or there, from one frame to the next: no layer for them on the way. */
    STAGE_AT_ONCE,
    /** The lyrics page there from one frame to the next. */
    PAGE_AT_ONCE,
    /** The Canvas and its glow not drawn; its film goes on. */
    NO_CANVAS;

    /** Switched on now. */
    val now: Boolean get() = bits shr ordinal and 1 == 1

    companion object {
        /** [STAGE_LAYER], [PAGE_LAYER] and [STRIP_AGAIN]: as 3.22.0 drew. */
        val AS_IT_WAS = setOf(STAGE_LAYER, PAGE_LAYER, STRIP_AGAIN)
        /** [MIRROR_LAYER] and [BAR_BACK]: as 26.1227.1 drew. */
        val AS_LATELY = setOf(MIRROR_LAYER, BAR_BACK)
        private var bits by stateForAll { mutableIntStateOf(0) }
        fun set(what: Set<Trial>) { bits = what.fold(0) { b, t -> b or (1 shl t.ordinal) } }
    }
}
