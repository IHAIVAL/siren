package com.oneuibook.siren.next.ui

/**
 * When the lyrics page's controls (the small plateau and the queue · 지금 시작 · Aa · Sing row) show (docs/LYRICS_CONTROLS_PLAN.md
 * B1, user 12-07 "영상처럼 띄웠다가 가사만"): shown when the lyrics open and at every touch; gone [hideMs] after the later
 * of the opening and the last finger lifting, unless something holds them (paused, a menu or sheet open, TalkBack, no
 * lyrics). A hold coming on shows them at once; going off, the time starts again from then. Plain: times are given.
 */
class ControlsClock(private val hideMs: Long = HIDE_MS) {
    private var from = 0L
    private var down = false
    private var held = false
    private var shown = true

    /** The lyrics opened (or the window changed under them): shown, the time from [t]. */
    fun opened(t: Long) { from = t; down = false; shown = true }

    /** A finger came down: shown, and kept while it is down. */
    fun touchDown(t: Long) { down = true; shown = true; from = t }

    /** The last finger lifted: the time from [t]. */
    fun touchUp(t: Long) { down = false; from = t }

    /**
     * Something that keeps them (paused, a menu, TalkBack, no lyrics) on or off at [t]. [show] false (2.5.0 round LB1: a
     * menu opened from the lyrics' own buttons while the controls were gone): kept as they are, not brought back.
     */
    fun hold(on: Boolean, t: Long, show: Boolean = true) {
        if (on == held) return
        held = on
        if (on) { if (show) shown = true } else from = t
    }

    /** Shown at [t]. */
    fun shown(t: Long): Boolean {
        if (shown && !down && !held && t >= from + hideMs) shown = false
        return shown
    }

    /** When they go if nothing happens (null: they stay, or are gone already). */
    fun hideAt(t: Long): Long? = if (shown(t) && !down && !held) from + hideMs else null

    companion object {
        /** 2.0.0 b68 item 3 (user 12-07 23:18 KST "미안 3초"): 2.7 s + the 0.3 s fade (PlayerMotion.CONTROLS_OUT_MS) = gone 3 s after letting go. */
        const val HIDE_MS = 2700L
    }
}
