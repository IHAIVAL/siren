package com.oneuibook.siren.next.ui

import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Short haptics named by what happened (BitChord study 12-12, user "ㄱㄱ"): one place decides how each touch feels, every
 * screen asks it by meaning. They are the system's own short clicks (well under 65 ms), through
 * [View.performHapticFeedback] without FLAG_IGNORE_GLOBAL_SETTING, so the phone's "touch feedback" setting turns them off.
 * Only for the user's own touches: never for a media key, a remote or the app itself changing the song.
 */
object Haptics {
    enum class Kind {
        /** Play or pause pressed. */
        PLAY,
        /** A skip to the next or previous song (button or swipe). */
        SKIP,
        /** A song liked (＋ turning into ✓). */
        LIKE,
        /** Another tab picked on the bottom bar. */
        TAB,
        /** The split handle let go and settling into its place (a line, the full window or back). */
        SNAP,
        /** The edge under the finger caught on a width ([com.oneuibook.siren.next.layout.PaneStops]): light, there can be several in a pull. */
        STOP,
    }

    /** The system's constant for [k] (min SDK 31: CONFIRM and GESTURE_END are there). */
    fun constant(k: Kind): Int = when (k) {
        Kind.PLAY -> HapticFeedbackConstants.VIRTUAL_KEY
        Kind.SKIP -> HapticFeedbackConstants.KEYBOARD_TAP
        Kind.LIKE -> HapticFeedbackConstants.CONFIRM
        Kind.TAB -> HapticFeedbackConstants.CLOCK_TICK
        Kind.SNAP -> HapticFeedbackConstants.GESTURE_END
        Kind.STOP -> HapticFeedbackConstants.CLOCK_TICK
    }

    /** Tests: every haptic asked for, in order. */
    @Volatile internal var trace: ((Kind) -> Unit)? = null

    /** [k] on [view] (the window the finger touched); nothing when the phone's touch feedback is off, or Siren's own. */
    fun play(view: View, k: Kind) {
        if (!com.oneuibook.siren.next.settings.Looks.haptics) return
        trace?.invoke(k)
        view.performHapticFeedback(constant(k))
    }
}
