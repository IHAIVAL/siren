package com.oneuibook.siren.next.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.keyPress
import com.oneuibook.siren.next.layout.Box as LBox

/**
 * What is pressed by where it is drawn, for who presses without a finger on it (the user's spec of 2027-01-02, 33.1): its
 * name, what it is and the press. It draws nothing but the keyboard's focus and takes no touch from what lies under it.
 */
internal fun Modifier.part(name: String, kind: Role = Role.Button, on: Boolean? = null, mark: Mark = Mark.BUTTON, press: () -> Unit): Modifier = semantics {
    contentDescription = name
    role = kind
    if (on != null) selected = on
    onClick { press(); true }
}.keyPress(mark, press)

/** The bottom bar's parts ([BottomBar] is one drawing): the music bar, its ⏯, and the tabs or what the folded bar has in their place. */
internal object BarParts {
    const val PLAYER = -1
    const val PLAY = -2
    const val FOLDED = -3
    const val TAG = "bar_part"

    /** [labels]: the tabs' names as they stand, search among them at [search]; [song]: what the music bar says, null: it isn't there. */
    @Composable
    operator fun invoke(g: Dock.Geo, labels: List<String>, selected: Int, search: Int, song: String?, playing: Boolean, folded: Boolean, tabs: Boolean, press: State<(Int) -> Unit>) {
        @Composable fun one(b: LBox, i: Int, name: String, kind: Role = Role.Tab, on: Boolean? = null) =
            Box(Modifier.place(b).testTag(TAG).part(name, kind, on) { press.value(i) })
        val mini = g.mini
        if (mini != null && song != null) {
            val glyph = if (g.stand != null) LBox(mini.l, Dock.standArt(mini).b + Dock.STAND_GLYPH_GAP / 2f, mini.r, mini.b) else LBox(mini.r - 54f, mini.t, mini.r, mini.b)
            one(if (g.stand != null) LBox(mini.l, mini.t, mini.r, glyph.t) else LBox(mini.l, mini.t, glyph.l, mini.b), PLAYER, song + ", " + stringResource(R.string.a11y_open_player), Role.Button)
            one(glyph, PLAY, stringResource(if (playing) R.string.a11y_pause else R.string.a11y_play), Role.Button)
        }
        val fold = g.foldTab
        when {
            !tabs -> {}
            g.stand != null -> labels.forEachIndexed { i, n -> g.cellY(i.toFloat()).let { y -> one(LBox(g.pill.l, y - g.stand.cell / 2f, g.pill.r, y + g.stand.cell / 2f), i, n, on = i == selected) } }
            // (folded: the first tab alone, and the pill a button to search)
            folded && fold != null -> {
                one(fold, FOLDED, labels.first { it != labels.getOrNull(search) })
                one(g.pill, search, labels[search])
            }
            else -> ((g.pill.w - 10f) / labels.size).let { w -> labels.forEachIndexed { i, n -> (g.pill.l + 5f + w * i).let { x -> one(LBox(x, g.pill.t, x + w, g.pill.b), i, n, on = i == selected) } } }
        }
    }
}
