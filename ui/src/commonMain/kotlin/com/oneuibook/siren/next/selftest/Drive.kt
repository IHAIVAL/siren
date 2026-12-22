package com.oneuibook.siren.next.selftest

import com.oneuibook.siren.next.layout.Box

/**
 * 자가 진단의 조종판 (2.0.0 b68 item 6, plan S1; user 12-07 23:22 KST "자동 진단 원래 알아서 플레이어 열고 가사펴고 돌리고
 * 스샷따고… 그건 없네"): what the player screen hands the self test so that a run moves the player by itself, as the old
 * app's did (app/…/prism/SelfTest.kt, np.selfTestPanel / close / expand / collapse). Each way in calls what the button or
 * the gesture calls ([com.oneuibook.siren.next.ui.PlayerMotion]), so the run sees the same movement a finger makes. The
 * emulator script's reset ([com.oneuibook.siren.next.ci.Ci.reset]) is [reset] too: one set for both.
 *
 * Main thread only. Playback, the song and the queue are never touched here.
 */
interface Drive {
    /** Where the player stands now. */
    fun state(): DriveState

    /** The music bar's tap (true) / the player shut (false: Back's last step, the handle dragged away). */
    fun open(on: Boolean)
    /** The lyrics' button. */
    fun lyrics(on: Boolean)
    /** The strip's queue. */
    fun queue(on: Boolean)
    /** The swipe up to the song info. */
    fun info(on: Boolean)
    /** The handle to the full window (true) / back to the split (false). */
    fun expand(on: Boolean)

    /** Every panel shut, the full window back to the split, the player shut or open ([open]). */
    fun reset(open: Boolean)

    /** One line about the Canvas clip on the stage now, or null when there is none. */
    fun clip(): String?
}

/**
 * The player's progress values now (0..1), what the sheet shows ([info]), whether the window is a split, whether every
 * movement has come to rest ([settled]), the lyrics page's floating controls (1 shown, 0 gone) and the pane (dp).
 */
data class DriveState(
    val open: Float, val expand: Float, val lyrics: Float, val sheet: Float, val info: Boolean,
    val split: Boolean, val settled: Boolean, val controls: Float = 1f, val pane: Box? = null,
) {
    val isOpen: Boolean get() = open > 0.5f
    val isFull: Boolean get() = expand > 0.5f
    val lyricsOn: Boolean get() = lyrics > 0.5f
    val queueOn: Boolean get() = sheet > 0.5f && !info
    val infoOn: Boolean get() = sheet > 0.5f && info
}
