package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.layout.SplitShare

/**
 * The tablet's pane widened by a panel beside the player (docs/DESIGN.md §9; user 12-27, Tab S10+: "자동전개할때 너무 팍팍 바뀌는데",
 * "이상하게 닫혀서"): from where the panel is asked to open until it is gone again, the pane's share is nothing of its own but as far
 * on its way as the panel is on its. Whatever turns the panel round, or shuts it, has the pane with it from the same frame.
 */
internal class PaneWiden(private val motion: PlayerMotion) {
    /**
     * [home]: the share the player goes back to alone, where the way began or the line nearest to it. [by]: the panel alone the
     * pane goes with, from [at0] of its way, where another one is open too or a finger had it part of its way up; null: the one
     * further in of the two. [told]: it has been there ([stands]).
     */
    private class On(val way: SplitShare.Widened, val home: Float, val by: Animatable<Float, *>? = null, val at0: Float = 0f, val told: Boolean = false)
    private var on by mutableStateOf<On?>(null)

    val way: SplitShare.Widened? get() = on?.way
    val home: Float? get() = on?.home

    private fun panels() = maxOf(motion.lyrics.value, motion.sheet.value).coerceIn(0f, 1f)
    private fun k(o: On): Float = if (o.by != null) ((o.by.value - o.at0) / (1f - o.at0)).coerceIn(0f, 1f)
        // (over the whole window the pane shows nowhere: the pages under it are not laid out anew for it while a panel shuts there)
        else panels().let { if (motion.expand.value >= 1f && it > 0f) 1f else it }

    /** The share now; null: no panel has widened the pane. */
    fun share(): Float? = on?.let { it.way.share(k(it)) }

    /** A panel the pane goes with is open, or opening. */
    val opens: Boolean get() = on.let { o -> o != null && if (o.by != null) o.by.targetValue > 0.5f else maxOf(motion.lyrics.targetValue, motion.sheet.targetValue) > 0.5f }
    /** The pane is on its way with a panel. */
    val moves: Boolean get() = on.let { it != null && k(it).let { k -> if (opens) k < 1f else k > 0f } }
    /** Where the pane is on its way to. */
    fun next(): Float? = on?.let { if (opens) it.way.to else it.way.from }

    /** The pane is as wide as [a] is open: no other panel holds it. */
    fun goes(a: Animatable<Float, *>): Boolean {
        val o = on ?: return false
        return motion.expand.targetValue < 0.5f && (if (o.by != null) o.by === a else (if (a === motion.lyrics) motion.sheet else motion.lyrics).targetValue < 0.5f)
    }

    /** [a] is asked to open with the pane at [from] and widens it to [to]; the player's own place is [home]. */
    fun take(a: Animatable<Float, *>, from: Float, to: Float, home: Float) {
        val o = on
        // (turned round on its way back: it goes on from where it is)
        if (o != null && (o.by == null || o.by === a)) return
        val straight = panels() <= 0.001f
        on = On(SplitShare.Widened(from, to, straight), o?.home ?: home, if (straight) null else a, if (straight) 0f else a.value)
    }

    /** A panel stands open with the pane at [to]: shut, it takes the pane back to [home], straight. */
    fun stands(to: Float, home: Float) { on = On(SplitShare.Widened(home, to), home, told = true) }

    /** A finger has the handle, or the panel is gone. */
    fun drop() { on = null }

    /** The way in is over and [stands] is to be told. */
    val arrived: Boolean get() = on.let { it != null && !it.told && opens && k(it) >= 1f }
    /** The way out is over. */
    val left: Boolean get() = on.let { it != null && !opens && k(it) <= 0f }
}
