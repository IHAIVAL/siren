package com.oneuibook.siren.next

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import com.oneuibook.siren.next.browse.Keys

/**
 * A keyboard at the phone or tablet (the user's spec of 2027-01-02, 33.2): the first key that goes from button to button lets
 * its focus be seen ([Keys]), and Esc is Back as long as that closes something in Siren; it never leaves the app.
 */
internal object AppKeys {
    private val MOVES = setOf(KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)

    /** The key [e] of [act]'s window; [window]: who has the focus. */
    fun take(act: ComponentActivity, e: KeyEvent, window: (KeyEvent) -> Boolean): Boolean {
        // (before Compose, to which Esc is from a button within a row out to the row)
        if (e.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            val first = e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0
            if (first && Keys.clears?.invoke() == true) return true
            val back = act.onBackPressedDispatcher
            if (back.hasEnabledCallbacks()) { if (first) back.onBackPressed(); return true }
        }
        Keys.settle()
        if (e.action == KeyEvent.ACTION_DOWN && e.keyCode in MOVES) {
            // (at nothing, for what it was at is gone: it starts at what is on top, not at the window's first button)
            if (Keys.find()) return true
            Keys.here = true
        }
        if (window(e)) return true
        // (the pages go on under the bars and beside the library's column, so that to Compose they do not lie that way: an
        // arrow with nothing else to go to goes to them)
        if (e.keyCode in MOVES && e.keyCode != KeyEvent.KEYCODE_TAB) return e.action == KeyEvent.ACTION_DOWN && Keys.goHome()
        return false
    }
}
