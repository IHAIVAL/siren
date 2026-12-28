package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Tab
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The user folds the library's column to its rail and out again ([folded], kept; user 12-28 12:58 KST "사이드 메뉴바 접기를 추가해서
 * 화면 효율적으로 쓰기 어때, 플레이어 올라오면 바로 접히고 치워지고", 13:17 "옆에 사이드바 접히는건?" of the tablet). Folded, it stays so
 * whatever room there is; not folded, a tablet's is a rail where the player leaves it no room for its names, as ever ([ColumnWay]).
 *
 * On an unfolded foldable on its side it [leaves] besides: as the player sets out for its place it is cleared away at once, by
 * a clock of its own ([gone]). The tabs come up at the foot for it, and beside the player it is all as it ever was, 5:5. The
 * player on its way down again, let go of or flung, brings it back as it was.
 *
 * Its two ways are read as things are laid out and drawn; what is composed for them turns once ([folded], [away]).
 */
internal class ColumnFold(private val motion: PlayerMotion, val leaves: Boolean, was: Boolean, private val keep: (Boolean) -> Unit) {
    /** The user has it folded to its rail. */
    var folded by mutableStateOf(was)
        private set
    fun turn() { folded = !folded; keep(folded) }

    /** The player is up, on its way there, or in the finger's hand anywhere over its bar: the column that [leaves] has no place now. */
    val away: Boolean get() = leaves && motion.open.targetValue > 0f

    private val slim = Animatable(if (was) 1f else 0f)
    private val left = Animatable(if (away) 1f else 0f)
    /** How far it is folded now, 0 .. 1. */
    fun slim(): Float = slim.value.coerceIn(0f, 1f)
    /** How far it has gone out at the window's left, and the tabs have come up, 0 .. 1. */
    fun gone(): Float = left.value.coerceIn(0f, 1f)
    /** There is something of the tabs, or about to be. */
    val tabs: Boolean get() = away || left.value > 0f

    /** The search field is the column's while that is there, and the tabs' else: whichever has it now. */
    class Hand(val writes: () -> Boolean, val write: () -> Unit)
    var side: Hand? = null
    var bar: Hand? = null

    @Composable
    fun Runs(m: BrowseModel) {
        LaunchedEffect(this) {
            launch { snapshotFlow { folded }.collectLatest { slim.animateTo(if (it) 1f else 0f, WAY) } }
            snapshotFlow { away }.collectLatest { left.animateTo(if (it) 1f else 0f, WAY) }
        }
        // (written in the one as they change places, it is written in the other)
        val now = away
        val was = remember(this) { booleanArrayOf(now) }
        val wrote = was[0] != now && (if (now) side else bar)?.writes?.invoke() == true
        LaunchedEffect(this, now) {
            was[0] = now
            if (wrote && m.tab == Tab.SEARCH) { withFrameNanos { }; (if (now) bar else side)?.write?.invoke() }
        }
    }

    companion object {
        /** A quarter of a second, from wherever it is and as fast as it goes there: turned round on its way, it turns. */
        private val WAY = spring(dampingRatio = 1f, stiffness = 700f, visibilityThreshold = 0.001f)
        const val PREF = "library_column_folded"
    }
}

/** How far the column has gone out for the player ([ColumnFold.gone]), for the row that plays under it: it goes with it, that the tabs do not come up through it. */
internal val LocalColumnGone = staticCompositionLocalOf<() -> Float> { { 0f } }
