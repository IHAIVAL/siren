package com.oneuibook.siren.next.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import com.oneuibook.siren.next.R

/** A key and what is held down with it. [shift] null: with it or without. [shown]: it is in the list of them ([PcKeys.all]). */
internal class Combo(val key: Key, val ctrl: Boolean = false, val alt: Boolean = false, val shift: Boolean? = false, val shown: Boolean = true) {
    fun fits(e: KeyEvent): Boolean = e.key == key && e.isCtrlPressed == ctrl && e.isAltPressed == alt && !e.isMetaPressed && (shift == null || e.isShiftPressed == shift)

    /** As it is written on the keyboard. */
    val words: List<String> get() = listOfNotNull("Ctrl".takeIf { ctrl }, "Alt".takeIf { alt }, "Shift".takeIf { shift == true }, NAMES.getValue(key))

    private companion object {
        val NAMES = mapOf(
            Key.Spacebar to "Space", Key.Escape to "Esc", Key.F11 to "F11", Key.Enter to "Enter", Key.Delete to "Delete", Key.MoveHome to "Home", Key.MoveEnd to "End",
            Key.DirectionLeft to "←", Key.DirectionRight to "→", Key.DirectionUp to "↑", Key.DirectionDown to "↓",
            Key.Comma to ",", Key.Equals to "=", Key.Minus to "−", Key.Zero to "0",
            Key.A to "A", Key.F to "F", Key.J to "J", Key.K to "K", Key.L to "L", Key.M to "M", Key.Q to "Q", Key.R to "R", Key.S to "S",
        )
    }
}

/**
 * What some keys do: [says] in the list of them. [again]: over and over while it is held. [typing], [over]: also while a text is
 * written, or a menu or a sheet stands over everything. [run] null: the song table on the page has it
 * ([com.oneuibook.siren.next.browse.TrackTable.key]), or 미리듣기 ([PcKeys.first]). [large]: it is about the large window alone, and
 * does nothing in the small one.
 */
internal class Shortcut(val group: Group, val says: Int, vararg val keys: Combo, val again: Boolean = false, val typing: Boolean = false, val over: Boolean = false, val large: Boolean = false, val run: (() -> Unit)?) {
    enum class Group(val title: Int) { PLAYING(R.string.set_playback), WINDOW(R.string.pc_set_window), PREVIEW(R.string.preview_title), LIST(R.string.pc_key_list) }

    fun fits(e: KeyEvent) = keys.any { it.fits(e) }
}
