package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The user folds the library's column to its rail and out again ([folded], kept; user 12-28 12:58 KST "사이드 메뉴바 접기를 추가해서
 * 화면 효율적으로 쓰기 어때, 플레이어 올라오면 바로 접히고 치워지고", 13:17 "옆에 사이드바 접히는건?" of the tablet). Folded, it stays so
 * whatever room there is; not folded, a tablet's is a rail where the player leaves it no room for its names, as ever ([ColumnWay]).
 *
 * On an unfolded foldable on its side it is its rail beside what plays there ([SidePane]) too, which it [leaves] the room (user 12-29 12:56 KST "폴드에서
 * 옆 메뉴 접으면 작은거 보여줘"; until then it was gone there): the rail's own button opens it over the page with its names ([over]) until
 * something in it is picked, or a finger comes down beside it. The panel gone, it is as it was.
 *
 * Its ways are read as things are laid out and drawn; what is composed for them turns once ([folded], [away], [over]).
 */
internal class ColumnFold(private val motion: PlayerMotion, val leaves: Boolean, was: Boolean, private val keep: (Boolean) -> Unit) {
    /** The user has it folded to its rail. */
    var folded by mutableStateOf(was)
        private set
    /** Its own button; beside the panel it opens it over the page and shuts it again, and it stays folded or not as it was. */
    fun turn() { if (over) shut() else if (away) over = true else { folded = !folded; keep(folded) } }

    /** What plays stands beside the page, or is on its way there ([SidePane]): the column that [leaves] has its rail's place now. */
    val away: Boolean get() = leaves && motion.aside.targetValue > 0f

    /** It is open over the page, the player beside that. */
    var over by mutableStateOf(false)
        private set
    fun shut() { over = false }
    /** Where it ends at its right, dp, open over the page. */
    val edge: Float get() = com.oneuibook.siren.next.layout.LibraryColumn.NAMED_W

    private val slim = Animatable(if (was || away) 1f else 0f)
    private val left = Animatable(if (away) 1f else 0f)
    private val drawn = Animatable(0f)
    /** How far it is folded now, 0 .. 1. */
    fun slim(): Float = slim.value.coerceIn(0f, 1f)
    /** How far the pages have all of its place but the rail's, 0 .. 1: whatever is open over them. */
    fun cleared(): Float = left.value.coerceIn(0f, 1f)
    /** How far what plays has come beside the page, 0 .. 1. */
    fun beside(): Float = motion.aside.value.coerceIn(0f, 1f)

    /** How much it is a card of its own over the page, 0 .. 1. */
    fun floats(): Float = cleared() * drawn.value.coerceIn(0f, 1f)

    @Composable
    fun Runs() {
        LaunchedEffect(this) {
            launch { snapshotFlow { away }.collectLatest { if (!it) shut(); left.animateTo(if (it) 1f else 0f, WAY) } }
            // (the player on its way down finds it open: it stays where it is, and the page goes from under it)
            launch { snapshotFlow { over to away }.collectLatest { (over, away) ->
                if (over || away) drawn.animateTo(if (over) 1f else 0f, WAY)
                else { snapshotFlow { left.value <= 0f }.first { it }; drawn.snapTo(0f) }
            } }
            // (over the page it has its names, folded or not)
            snapshotFlow { (folded || away) && !over }.collectLatest { slim.animateTo(if (it) 1f else 0f, WAY) }
        }
    }

    companion object {
        /** A quarter of a second, from wherever it is and as fast as it goes there: turned round on its way, it turns. */
        private val WAY = spring(dampingRatio = 1f, stiffness = 700f, visibilityThreshold = 0.001f)
        const val PREF = "library_column_folded"
    }
}
