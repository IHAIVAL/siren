package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.PageHead
import com.oneuibook.siren.next.browse.SplitMove
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec

/**
 * The way from the tabs at the foot (0) to the library's column and the row that plays (1), and back, as the window is made another size over
 * that border or the user turns the column on or off in the settings (user 2027-01-02 12:12 KST "일반모드와 태블릿 모드 자동전환 될수 있게 넘어갈수
 * 있게", "걍 모든 전환"; docs/DESIGN.md §9, "창이 바뀔 때"): a quarter of a second, in which the column comes in from the left, the page goes along, the row
 * rises from the foot and the tabs go down there. Folded, unfolded or turned, the system shows its own way, and this is at its end in the
 * first frame.
 *
 * The pages are laid out for it once, as wide as they are without the column, and once more for the column's side as they stand there.
 * All else is read as things are placed and drawn.
 */
internal class ShellWay {
    private var side: Boolean? = null
    private var display = 0f to 0f
    private var lies = false
    private var stood = false
    private var at by mutableStateOf(Animatable(0f))
    /** It is between the two. */
    var going by mutableStateOf(false)
        private set
    /** How many there have been. */
    var count by mutableIntStateOf(0)
        private set
    /** The column as the last window with one had it, for the way out. */
    private var was: WindowSpec? = null
    private var column: ColumnWay? = null

    /** How far it is now, 0 .. 1. */
    fun k(): Float = if (going) at.value.coerceIn(0f, 1f) else if (side == true) 1f else 0f

    /**
     * The window is now [win], and its display is held on its side or not ([lies]). [cut]: nothing is to be seen of a way now (asked only where one would begin, and not watched). True: it is the one it was, made another
     * size at most.
     */
    fun window(win: WindowSpec, lies: Boolean, cut: () -> Boolean): Boolean = Snapshot.withoutReadObservation {
        val now = com.oneuibook.siren.next.layout.LibraryColumn.on(WindowKind.of(win))
        val screen = win.displayLong to win.displayShort
        val same = side != null && screen == display && lies == this.lies
        // (the bar standing at a low window's right has another way out)
        val stands = Dock.stands(win); val still = stands || stood || now != side && cut()
        display = screen; this.lies = lies; stood = stands
        if (now != side) {
            val from = k()
            // (one that comes in has nothing of the one that went out a while ago)
            if (now && !going) column = null
            side = now
            if (same && !still) { at = Animatable(from); going = true; count++ } else going = false
        } else if (!same && going) going = false
        if (!same) { was = null; column = null }
        if (now) was = win
        same
    }

    /** The window the column is laid out for: [win], or on the way out of it one with the column it had. Null: there is none. */
    fun columnIn(win: WindowSpec): WindowSpec? = if (side == true) win else if (!going) null else was?.let { win.copy(decided = WindowKind.of(it), rail = it.rail, lineWide = it.lineWide) }

    /** [column] as it is composed for this window; what the last one's user had of it goes on in it. */
    fun last(): ColumnFold? = column?.fold
    fun keeps(column: ColumnWay?) { if (column != null) this.column = column }

    @Composable
    fun Runs() {
        LaunchedEffect(count) {
            if (!going) return@LaunchedEffect
            val to = if (side == true) 1f else 0f
            // (it sets out once the page is laid out for it: the first frame of a new size is a long one)
            repeat(2) { withFrameNanos { } }
            at.animateTo(to, ColumnFold.WAY)
            going = false
        }
    }
}

/**
 * What of the shell is on its way with [ShellWay]: the library's [column] that comes in ([arrives]) or goes, and the [head] and the [move] of the pages until it has,
 * laid out [area] dp wide without it. [panel]: what stands at the window's right meanwhile, dp.
 */
internal class ShellComes(val column: ColumnWay, val arrives: Boolean, area: Float, panel: Float, val k: () -> Float) {
    private val to = Snapshot.withoutReadObservation { column.stood() }
    val head: PageHead = object : PageHead(start = 0.dp, cards = if (arrives) com.oneuibook.siren.next.layout.LibraryColumn.CARD_MIN else 0, songs = arrives, startNow = { (column.stood() * k()).dp }) {
        override val end: Dp = panel.dp
        override val whole: Dp = panel.dp
    }
    val move = SplitMove(k, area - to, area = area, cards = false)
}

@Composable
internal fun rememberShellWay(): ShellWay = remember { ShellWay() }
