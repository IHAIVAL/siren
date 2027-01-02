package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Constraints
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.Moving

/**
 * The pages under the player standing open over the whole window, as that is folded, turned or made another size (the frame record of
 * 2027-01-02: 21 folds and turns with the player open had the pages nobody saw composed 4 to 12 times each, laid out and drawn as a picture
 * anew, all in the frames the player itself was laid out in). They stay as they were in the window before, with all they go by ([held]), are
 * laid out no more and not drawn, until nothing has changed for a while ([Moving.rest]). Whatever may show them sooner, a finger on the
 * player, a way of its made ready, the player not all over the window any more, has them as they belong in the same frame ([on]).
 */
class PagesWait internal constructor(private val motion: PlayerMotion) {
    private var win: WindowSpec? = null
    private var split by mutableStateOf(false)
    /** The window has become another under the player, and has not stood still yet. */
    var asked by mutableStateOf(false)
        private set
    /** Nobody sees the pages, and nobody is about to. */
    private val covered by derivedStateOf { motion.open.value >= 1f && (!split || motion.expand.value >= 1f) && !motion.pictured }
    /** They are as they were in the window before. */
    val on: Boolean get() = asked && covered

    /** The window is [now], one with the player beside the pages ([split]) or not: told as it is composed, once the player stands where it belongs in it ([Passages]). */
    @Composable
    fun window(now: WindowSpec, split: Boolean) {
        val was = win
        if (was != now) {
            win = now
            if (this.split != split) this.split = split
            if (was != null) { Moving.changed(); if (!asked && Snapshot.withoutReadObservation { covered }) asked = true }
        }
        LaunchedEffect(now) {
            if (!asked) return@LaunchedEffect
            val from = System.nanoTime()
            do Moving.rest() while (!Moving.resting)
            com.oneuibook.siren.next.ci.FrameStats.moveLeft("window ", "the pages under the player ${if (on) "made" else "made before"} ${(System.nanoTime() - from) / 1_000_000L} ms after it began")
            asked = false
        }
    }

    /** What the pages are given: [now], or while they wait what they had. */
    @Composable
    fun <T : Any> held(now: T): T {
        val last = remember { arrayOfNulls<Any>(1) }
        if (!on || last[0] == null) last[0] = now
        @Suppress("UNCHECKED_CAST") return last[0] as T
    }

    private var room: Constraints? = null
    /** As [held], of the room they are laid out in: read there. */
    internal fun roomOf(now: Constraints): Constraints = room?.takeIf { on } ?: now.also { room = it }
}
