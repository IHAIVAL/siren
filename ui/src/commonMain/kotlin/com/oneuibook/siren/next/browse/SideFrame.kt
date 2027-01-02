package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.overscroll
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.layout.HeadSpots
import com.oneuibook.siren.next.layout.PageForm
import com.oneuibook.siren.next.layout.SidePage
import com.oneuibook.siren.next.layout.lerp
import com.oneuibook.siren.next.ui.ColumnFold
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How many dp of the pages' foot the bottom bar covers as it stands unfolded, 0 where it stands at the right: a head that
 * stays put beside its songs ends over it, and doesn't move as the bar folds or a keyboard comes up.
 */
internal val LocalBarRoom = staticCompositionLocalOf { 0f }

/**
 * What a page gives for a head that stands beside its songs ([SideForm]). [names] are laid out once for each end of the
 * way beside the player, from the middle or from the left; [line] are LOW's, a line each; [buttons] fill the width they
 * are given, in LOW as small as [SidePage.lowRow] has them, with play as wide as they are told ([SidePage.lowPlay]).
 */
internal class HeadParts(
    /** How far in the page's rows start, dp. */
    val pad: Float,
    /** A thin line between the head and the first row. */
    val lined: Boolean,
    /** A third button, ＋ or ⋮. */
    val more: Boolean,
    val tag: String?,
    /** The picture; false: the head is scrolled out of sight (nothing on it has to move). */
    val cover: @Composable BoxScope.(Boolean) -> Unit,
    val names: @Composable (TextAlign, Alignment.Horizontal, (Int) -> Unit) -> Unit,
    val line: @Composable () -> Unit,
    val buttons: @Composable (play: Float?, gap: () -> Float, slot: () -> Float) -> Unit,
    val notes: (@Composable () -> Unit)?,
) {
    /** The buttons' height, and their width where they stand in the middle of a narrow page [w] wide. */
    val row: Float get() = SidePage.ROW_H
    fun rowW(w: Float): Float = minOf(AlbumHead.BUTTONS_W, w)
}

/**
 * A page's way of standing in a window on its side: two columns ([PageForm.TALL], [PageForm.LOW]), and beside the player
 * whatever its half has room for ([to]). One for the page and its window; what goes with the player's way ([move]) is read
 * as things are laid out and drawn, so that nothing is composed for it but what each end alone has ([stage]).
 */
internal class SideForm(val w: Float, val h: Float, val top: Float, val bar: Float, val win: Win, val move: SplitMove?, val pad: Float,
                        /** Both ends are beside the player, its handle on the one line and on the next ([rememberSideForm]). */
                        beside: Boolean = false,
                        /** How far down the page's card starts beside the library's column ([coverLead]), dp: there the head over the songs is seen from its top. */
                        val lead: Float = 0f,
                        /** The form at the way's other end, where the page's width there doesn't say it: it may be as wide as here ([LetGo]). */
                        there: PageForm? = null) {
    enum class Stage { REST, WAY, BESIDE }

    val from = PageForm.of(w, h, win.w, win.h, true)
    /** The page's width and form beside the player; null: the player never stands beside it, or takes no room from it. */
    val toW: Float? = move?.toW?.takeIf { there != null || it < w - 1f }
    val to: PageForm? = there ?: toW?.let { PageForm.of(it, h, win.w, win.h, true) }
    val low get() = from == PageForm.LOW
    /** Beside the player the head goes over the songs and scrolls with them. */
    val overThere get() = to == PageForm.NARROW

    /** The songs' column is wide enough for an album's rows with the artists in a column of their own. */
    val wideRows = !beside && from == PageForm.TALL && w - SidePage.column(w) - SidePage.LIST_GAP >= ARTIST_WIDE_MIN

    /** 0 the whole window's page … 1 beside the player. */
    fun k(): Float = if (to == null) 0f else move!!.k().coerceIn(0f, 1f)
    val stage by computedStateOf { k().let { if (it <= 0.001f) Stage.REST else if (it >= 1f) Stage.BESIDE else Stage.WAY } }
    fun mix(a: Float, b: Float): Float = a + (b - a) * when (stage) { Stage.REST -> 0f; Stage.BESIDE -> 1f; Stage.WAY -> k() }

    val listX0 = SidePage.listX(from, w, h, top, bar, pad, wideRows)
    val listX1 = if (to == null) listX0 else SidePage.listX(to, toW!!, h, top, bar, pad, false)
    val listW0 = w - listX0
    val listW1 = if (to == null) listW0 else toW!! - listX1
    fun listX(): Float = mix(listX0, listX1)
    fun listW(): Float = mix(listW0, listW1)

    /** The head stands over its songs now. */
    val over: Boolean get() = overThere && stage == Stage.BESIDE
    /** From where the songs start under a head beside them. */
    val rest = SidePage.listTop(from, top)

    /** A chip row's lean: from the left beside the head, to the middle under it. */
    val lean = object : Alignment.Horizontal {
        override fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int = ((space - size) / 2f * if (overThere) mix(0f, 1f) else 0f).roundToInt()
    }
    /** What isn't a song's row, as wide as the column is now. */
    val item: Modifier = Modifier.layout { m, c ->
        val px = if (stage == Stage.WAY) listW().dp.roundToPx() else c.maxWidth
        val p = m.measure(c.copy(minWidth = px, maxWidth = px))
        layout(c.maxWidth, p.height) { p.place(0, 0) }
    }
    val rows = RowWay(this)
    /** 1 … 0, as [AlbumRowMorph] reads it. */
    val wideness: () -> Float = { mix(1f, 0f) }
}

/**
 * A song's row on the way of the player beside a page in two columns: laid out once, as wide as it will be there, its
 * end (✓, ⋮) then going from where the whole window's row has it ([tail]). So nothing is composed or wrapped again on
 * the way (b105 "곡 줄바꿈이 튐"), and the picture and the name stay the ones they are.
 */
internal class RowWay(private val f: SideForm) {
    /** As wide as it is laid out on the way: the narrower end's, that its words have room at both. */
    private val least = minOf(f.listW0, f.listW1)
    private fun Density.slack(): Float = if (f.stage == SideForm.Stage.WAY) (f.listW() - least) * density else 0f
    val width: Modifier = Modifier.layout { m, c ->
        val px = if (f.stage == SideForm.Stage.WAY) least.dp.roundToPx() else c.maxWidth
        val p = m.measure(c.copy(minWidth = px, maxWidth = px))
        layout(c.maxWidth, p.height) { p.place(0, 0) }
    }
    val tail: Modifier = Modifier.layout { m, c ->
        val p = m.measure(c)
        layout(p.width, p.height) { p.place(slack().roundToInt(), 0) }
    }
    /** What only one end of the way has ([there]: the row beside the player, [here]: the other): it takes no room at the other, and goes out on the way, or comes in, where it is. */
    private fun out(there: Boolean, here: Boolean = true): Modifier = Modifier.layout { m, c ->
        val p = m.measure(c.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val gone = here != there && f.stage != (if (here) SideForm.Stage.REST else SideForm.Stage.BESIDE)
        layout(if (gone) 0 else p.width, p.height) {
            if (!gone || f.stage == SideForm.Stage.WAY) p.placeWithLayer(if (gone) -p.width else 0, 0) { alpha = if (!gone) 1f else if (here) 1f - f.k() else f.k() }
        }
    }
    /** The song's length, which a row under a head doesn't have. */
    val length: Modifier = out(!f.overThere)

    // ---- the columns of a list's songs ([SongCols])
    private val timed = f.to == null || f.toW!! >= SongCols.LENGTH_FROM
    /** The album's name, in a list's row. */
    val album: Modifier = out(f.to == null || f.listW1 >= SongCols.ALBUM_FROM, f.to == null || f.listW0 >= SongCols.ALBUM_FROM)
    /** The length there, at its very end. */
    val time: Modifier = out(timed)
    /** The ✓ before it, which goes to the end as it goes out. */
    val mark: Modifier = if (timed) Modifier else Modifier.layout { m, c ->
        val p = m.measure(c)
        layout(p.width, p.height) { p.place(if (f.stage == SideForm.Stage.WAY) -(SongCols.LENGTH_W * (1f - f.k())).dp.roundToPx() else 0, 0) }
    }
    /** The line under it, as long as the row is now. */
    val line: Modifier = Modifier.graphicsLayer {
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = if (size.width > 0f) (size.width + slack()) / size.width else 1f
    }
}

internal val LocalRowWay = staticCompositionLocalOf<RowWay?> { null }

/** The end of a song's row ([RowWay.tail]). */
@Composable
internal fun RowTail(content: @Composable () -> Unit) {
    val way = LocalRowWay.current
    if (way == null) content() else Row(way.tail, verticalAlignment = Alignment.CenterVertically) { content() }
}

/**
 * The page's form in a window on its side, or null: it is laid out as it always was. While the player's handle is between
 * two lines, it is on the way from the one line's into the next one's, as far as the handle is: at 600dp it
 * would turn into one column in the middle of the drag, in one frame; where both its ends have two it stays one form, made
 * once, all along it.
 */
@Composable
internal fun rememberSideForm(pad: Float): SideForm? {
    val win = LocalWin.current?.takeIf { it.sides } ?: return null
    val head = LocalPageHead.current
    val w = win.w - head.whole.value
    val top = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + head.room).value
    val bar = LocalBarRoom.current
    val move = LocalSplitMove.current
    val lead = coverLead().value
    val go = rememberLetGo(head, win, w)
    remember(go, top, bar, pad, lead) { go?.form(win, top, bar, pad, lead) }?.let { return it }
    if (!PageForm.of(w, win.h, win.w, win.h, true).columns) return null
    val form = remember(win, w, top, bar, move, pad, lead) { SideForm(w, win.h, top, bar, win, move, pad, lead = lead) }
    val now = rememberUpdatedState(move?.now ?: { 0f })
    // (only as the handle leaves a line or comes to one: where it is between them is read as things are laid out)
    val between by remember(move?.lines, win) { computedStateOf { move?.lines?.zipWithNext()?.firstOrNull { (wide, narrow) ->
        now.value() <= wide - SplitMove.LINE_OFF && now.value() >= narrow + SplitMove.LINE_OFF && PageForm.of(wide, win.h, win.w, win.h, true).columns
    } } }
    val way = between
    if (way == null || form.stage != SideForm.Stage.BESIDE) return form
    return remember(win, way, top, bar, pad, lead) {
        val (wide, narrow) = way
        SideForm(wide, win.h, top, bar, win, SplitMove({ (wide - now.value()) / (wide - narrow) }, narrow), pad, beside = true, lead = lead)
    }
}

/**
 * The way of a page from the width it had ([from]) to the one it has ([to]) once the finger has let go of the panel beside it ([PageHead.rests]), in a quarter of a
 * second: under the finger the page is only cut or uncovered by the panel's edge, and its two parts, and the one form for the other at 600dp, were another size in the frame
 * it was let go (found 2027-01-02). It is the way beside the player ([SideForm]), the wider page's form at its one end.
 */
private class LetGo(val from: Float, val to: Float) {
    val way = Animatable(0f)
    var done by mutableStateOf(false)

    /** Null: nothing of it is another size (one column), or what there is has no way from the one to the other. */
    fun form(win: Win, top: Float, bar: Float, pad: Float, lead: Float): SideForm? {
        fun of(w: Float) = PageForm.of(w, win.h, win.w, win.h, true)
        fun side(w: Float, move: SplitMove?, there: PageForm? = null) = SideForm(w, win.h, top, bar, win, move, pad, lead = lead, there = there)
        val (a, b) = of(from) to of(to)
        return when {
            a == PageForm.TALL && b == PageForm.NARROW -> side(from, SplitMove({ way.value }, to))
            // (from its very end: the songs under the head are scrolled to where they are beside it as it leaves that, [SideScroll.settle])
            a == PageForm.NARROW && b == PageForm.TALL -> side(to, SplitMove({ 1f - way.value }, to), PageForm.NARROW)
            a != PageForm.TALL || b != PageForm.TALL || side(minOf(from, to), null).wideRows -> null
            to < from -> side(from, SplitMove({ way.value }, to))
            else -> side(to, SplitMove({ NEARLY * (1f - way.value) }, from))
        }
    }
    private companion object { /** On the way, not at its end: there the songs' column is as wide as the page has room for. */ const val NEARLY = 0.998f }
}

@Composable
private fun rememberLetGo(head: PageHead, win: Win, w: Float): LetGo? {
    val moves = rememberAnimationsOn()
    val was = remember(head, win) { floatArrayOf(w) }
    val go = remember(was, w) { was[0].let { from -> was[0] = w; if (moves && head.rests && abs(from - w) >= 1f) LetGo(from, w) else null } }
    LaunchedEffect(go) {
        if (go == null) return@LaunchedEffect
        go.way.animateTo(1f, ColumnFold.WAY)
        // (laid out once at its end, where the songs' place under the head is taken over)
        withFrameNanos { }
        go.done = true
    }
    return go?.takeIf { !it.done }
}

/**
 * Where the songs are scrolled to, in a list whose first item is the room their head takes: a few dp under the bar while
 * the head stands beside them, all of the head once it is over them ([head] px). [settle] takes the one for the other as
 * the page goes to its place beside the player, on the very frame it does, so that nothing on the screen moves by it.
 */
internal class SideScroll(val list: LazyListState) {
    var head by mutableFloatStateOf(0f)
    /** What of the head is out of sight once it is over the songs with these at their top ([SidePage.hid]), px; NaN: not asked yet. */
    var hid = Float.NaN
    private var over: Boolean? = null

    /** The share of a first item [span] px tall that is scrolled out, 1 where all of it is. */
    fun out(span: Float): Float = if (list.firstVisibleItemIndex > 0 || span <= 0f) 1f else (list.firstVisibleItemScrollOffset / span).coerceIn(0f, 1f)

    /** How far the head over the songs is scrolled, by the list beside it ([rest] px of room). */
    fun there(rest: Float): Float = hid.let { h -> if (h.isNaN()) 0f else h + out(rest) * (head - h) }

    fun settle(now: Boolean, rest: Float, rule: Float) {
        val was = over
        over = now
        if (hid.isNaN()) hid = rule
        if (list.firstVisibleItemIndex > 0) return
        // (turned from an upright page scrolled part of its head out: the songs from their top)
        if (was == null && !now && list.firstVisibleItemScrollOffset > rest) list.requestScrollToItem(0, rest.roundToInt())
        if (was == null || was == now || head <= 0f) return
        if (now) list.requestScrollToItem(0, there(rest).roundToInt())
        else {
            val at = list.firstVisibleItemScrollOffset.toFloat()
            hid = minOf(rule, at)
            list.requestScrollToItem(0, (rest * ((at - hid) / (head - hid).coerceAtLeast(1f))).roundToInt())
        }
    }
}

/** The songs' pull past their end: all of the page is drawn out while the head goes with them, else only their column. */
private class SideOverscroll(val f: SideForm, val all: OverscrollEffect, val list: OverscrollEffect) : OverscrollEffect {
    private fun now() = if (f.over) all else list
    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset = now().applyToScroll(delta, source, performScroll)
    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) = now().applyToFling(velocity, performFling)
    override val isInProgress: Boolean get() = all.isInProgress || list.isInProgress
}

/**
 * What [PageFrame] does otherwise for a page in two columns: where its list is and what goes over it ([Body]), how much
 * of the bar's title and backing shows, and from where on the backing covers the page.
 */
class SideColumns internal constructor(internal val f: SideForm, internal val parts: HeadParts, internal val scroll: SideScroll) {
    private companion object {
        /** How far in from its edge the sheet under the crossing head is fading, dp. */
        const val SOFT_DP = 16f
    }

    /** How much of the bar's title shows: none while the page's own stands beside the songs. */
    internal fun Density.title(): Float = f.mix(0f, if (!f.overThere) 0f else ((there() - (300f + f.lead).dp.toPx()) / 40.dp.toPx()).coerceIn(0f, 1f))

    /** How much of the bar's backing shows. */
    internal fun Density.wash(): Float {
        val beside = if (scroll.list.firstVisibleItemIndex > 0) 1f else (scroll.list.firstVisibleItemScrollOffset / 20.dp.toPx()).coerceIn(0f, 1f)
        if (!f.overThere) return beside
        return f.mix(beside, ((there() - (280f + f.lead).dp.toPx()) / 20.dp.toPx()).coerceIn(0f, 1f))
    }

    /** How far the head over the songs is scrolled, or would be. */
    private fun Density.there(): Float = when {
        scroll.list.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
        f.over -> scroll.list.firstVisibleItemScrollOffset.toFloat()
        else -> scroll.there(rest())
    }

    private fun Density.rest(): Float = roomPx().toFloat()

    /** The list's first item while the head is beside it, px. */
    private fun Density.roomPx(): Int = (f.rest + if (parts.lined) SidePage.LINE_ROOM else 0f).dp.roundToPx()

    /** Down to where the backing is solid, dp under the status bar. */
    internal val solid: Float get() = if (f.low) SidePage.LOW_TOP + SidePage.LOW_LIST_TOP else PageBar.SOLID_DP

    /** The pulls past the list's end: what the list tells, what draws all of the page out, what draws the list out. */
    internal class Pulls(val told: OverscrollEffect?, val all: OverscrollEffect?, val list: OverscrollEffect?)

    @Composable
    internal fun rememberPulls(): Pulls {
        val all = rememberOverscrollEffect()
        val list = rememberOverscrollEffect()
        return remember(f, all, list) { Pulls(if (all != null && list != null) SideOverscroll(f, all, list) else null, all, list) }
    }

    /** The head's own drag, which scrolls the songs. */
    private fun Modifier.scrolls(pulls: Pulls): Modifier =
        scrollable(scroll.list, Orientation.Vertical, overscrollEffect = pulls.told, reverseDirection = true)

    /** The room the head takes in the list, with the line over the first song at its foot. */
    @Composable
    internal fun Room() {
        val ink = LocalLook.current.text.copy(alpha = 0.16f)
        Box(Modifier.layout { m, c ->
            val h = if (f.over) scroll.head.roundToInt() else roomPx()
            val p = m.measure(Constraints.fixed(c.maxWidth, h))
            layout(p.width, p.height) { p.place(0, 0) }
        }.then(if (!parts.lined) Modifier else Modifier.drawBehind {
            val th = (0.7f * density).roundToInt().coerceAtLeast(1).toFloat()
            val pad = (if (f.low) SidePage.LOW_END else 20f) * density
            val w = if (f.stage == SideForm.Stage.WAY) f.listW() * density else size.width
            drawRect(ink, Offset(pad, size.height - 6f * density - th), Size((w - 2 * pad).coerceAtLeast(0f), th))
        }))
    }

    /** The songs ([list]) and, but for LOW's, the head; [sheet] is the page's own background, laid under the head while it crosses the songs. */
    @Composable
    internal fun Body(modifier: Modifier, pulls: Pulls, sheet: @Composable (Modifier) -> Unit, list: @Composable () -> Unit) {
        val crossing by remember(f) { computedStateOf { f.overThere && f.stage == SideForm.Stage.WAY } }
        // (the sheet's right and lower edge, px)
        val edge = remember(f) { FloatArray(2) }
        Layout({
            Box(Modifier.layoutId("list").overscroll(pulls.list)) { list() }
            if (crossing) sheet(Modifier.layoutId("sheet").under(edge))
            if (!f.low) Head(Modifier.layoutId("head").scrolls(pulls), edge)
        }, modifier.overscroll(pulls.all)) { ms, c ->
            // (the head first: the list's first item is as tall as it, where it stands over the songs)
            val head = ms.id("head")?.measure(Constraints(maxWidth = c.maxWidth))
            // (beside the tablet's column all of its cover is seen, whatever of the songs is under it)
            scroll.settle(f.over, rest(), if (f.lead > 0f) 0f else SidePage.hid(scroll.head / density, rest() / density, f.h, f.bar) * density)
            if (f.stage == SideForm.Stage.REST) scroll.hid = Float.NaN
            val listW = if (f.stage == SideForm.Stage.BESIDE) c.maxWidth - f.listX1.dp.roundToPx()
                // (the whole of a row that is longer there is seen all the way)
                else (if (f.stage == SideForm.Stage.WAY && !f.wideRows) maxOf(f.listW0, f.listW1) else f.listW0).dp.roundToPx()
            val rows = ms.id("list")!!.measure(Constraints.fixed(listW.coerceAtLeast(0), c.maxHeight))
            val under = ms.id("sheet")?.measure(Constraints.fixed(c.maxWidth, c.maxHeight))
            layout(c.maxWidth, c.maxHeight) {
                val way = f.overThere && f.stage == SideForm.Stage.WAY
                val out = if (f.over || way) scroll.out(if (f.over) scroll.head else rest()) else 0f
                val there = if (f.over) out * scroll.head else if (way) scroll.there(rest()) else 0f
                val k = f.mix(0f, 1f)
                rows.placeWithLayer((f.listX() * density).roundToInt(), if (way) (k * (1f - out) * (scroll.head - scroll.hid - rest())).roundToInt() else 0)
                under?.place(0, 0)
                // (gone over the page's top with the songs: not drawn)
                if (!f.over || out < 1f) head?.placeWithLayer(0, -(k * there).roundToInt())
            }
        }
    }

    private fun List<Measurable>.id(id: String): Measurable? = firstOrNull { it.layoutId == id }

    /** Only as far as the head reaches, ending softly: the songs go out from under it. */
    private fun Modifier.under(edge: FloatArray): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        // (the edge is told as the head is laid out, on every step of the way)
        f.k()
        val (r, b) = edge
        val soft = SOFT_DP * density
        clipRect(0f, 0f, r, b) { this@drawWithContent.drawContent() }
        drawRect(Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = r - soft, endX = r), blendMode = BlendMode.DstIn)
        drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = b - soft, endY = b), blendMode = BlendMode.DstIn)
    }

    /** The head's parts from [SideForm.from] to [SideForm.to] with the player's way: the cover, the names, the buttons, the notes. */
    @Composable
    private fun Head(modifier: Modifier, edge: FloatArray) {
        val lines = remember(f) { object : Alignment.Horizontal {
            override fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int = ((space - size) / 2f * if (f.overThere) f.mix(0f, 1f) else 0f).roundToInt()
        } }
        val stage = f.stage
        val away by remember(f, scroll) { computedStateOf { f.over && scroll.list.firstVisibleItemIndex > 0 } }
        var titleLines by remember { mutableIntStateOf(1) }
        val gap = remember(f) { { f.mix(SidePage.GAP, if (f.overThere) SidePage.OVER_GAP else SidePage.GAP) } }
        val slot = remember(f) { { f.mix(0f, if (f.overThere) 1f else 0f) } }
        Layout({
            Cover(Modifier.layoutId("cover"), !away)
            // (the names wrap as each end has them: where the two are the same lines, only the one is seen all the way)
            if (stage != SideForm.Stage.BESIDE) Box(Modifier.layoutId("names")) { parts.names(TextAlign.Start, lines) { titleLines = it } }
            if (stage != SideForm.Stage.REST) Box(Modifier.layoutId("names there")) { parts.names(if (f.overThere) TextAlign.Center else TextAlign.Start, lines) {} }
            Box(Modifier.layoutId("buttons"), propagateMinConstraints = true) { parts.buttons(null, gap, slot) }
            parts.notes?.let { notes ->
                if (stage != SideForm.Stage.BESIDE) Box(Modifier.layoutId("notes")) { notes() }
                if (stage != SideForm.Stage.REST) Box(Modifier.layoutId("notes there")) { notes() }
            }
        }, modifier.then(if (parts.tag != null) Modifier.testTag(parts.tag) else Modifier)) { ms, _ ->
            fun px(v: Float) = (v * density).roundToInt()
            val here = ms.id("names")?.measure(Constraints(maxWidth = px(SidePage.wish(f.w))))
            val there = ms.id("names there")?.measure(Constraints(maxWidth = px(if (f.overThere) f.toW!! - 48f else SidePage.wish(f.toW!!))))
            val notes = ms.id("notes")?.measure(Constraints.fixedWidth(px(SidePage.wish(f.w) + 2 * SidePage.NOTES_PAD)))
            val notesThere = ms.id("notes there")?.measure(Constraints.fixedWidth(px(if (f.overThere) f.toW!! else SidePage.wish(f.toW!!) + 2 * SidePage.NOTES_PAD)))
            val a = here?.let { SidePage.tall(f.w, f.h, f.top, f.bar, it.height / density, (notes?.height ?: 0) / density, parts.row) }
            val b = there?.let {
                val nh = (notesThere?.height ?: 0) / density
                if (!f.overThere) SidePage.tall(f.toW!!, f.h, f.top, f.bar, it.height / density, nh, parts.row)
                else SidePage.over(f.toW!!, it.width / density, it.height / density, parts.rowW(f.toW), nh, (0.7f * density).roundToInt().coerceAtLeast(1) / density, f.h - f.bar, f.top)
            }
            val k = if (a == null) 1f else if (b == null) 0f else f.k()
            val s: HeadSpots = if (a == null) b!! else if (b == null) a else lerp(a, b, k)
            if (f.overThere && b != null) { scroll.head = b.foot * density; small = b.round / SidePage.ROUND }
            val side = px(s.cover.w).coerceAtLeast(1)
            val cover = ms.id("cover")!!.measure(Constraints.fixed(side, side))
            // (in the column they end before the cover does; over the songs they are as the narrow page has them, in the middle)
            val buttons = ms.id("buttons")!!.measure(Constraints.fixedWidth(px(s.buttons.w - 2 * AlbumHead.BUTTONS_IN * if (f.overThere) 1f - k else 1f).coerceAtLeast(1)))
            // (as wide as the column and as tall as the page, or as the head over its songs: only there a finger is its own)
            val w = f.mix(SidePage.column(f.w) + SidePage.LIST_GAP, if (f.overThere) f.toW!! else f.toW?.let { SidePage.column(it) + SidePage.LIST_GAP } ?: 0f)
            val h = f.mix(f.h, if (f.overThere) b?.foot ?: f.h else f.h)
            edge[0] = w * density
            edge[1] = s.foot * density - if (f.overThere) k * scroll.there(rest()) else 0f
            layout(px(w), px(h)) {
                cover.place(px(s.cover.l), px(s.cover.t))
                val same = here != null && there != null && titleLines <= 1 && here.width == there.width && here.height == there.height
                fun x(at: Float) = px(at)
                if (here != null && !same) here.placeWithLayer(x(namesX(a!!, b, here.width / density, k)), px(s.namesY)) { alpha = if (b == null) 1f else 1f - fade(k) }
                if (there != null) there.placeWithLayer(x(namesX(a, b!!, there.width / density, k)), px(s.namesY)) { alpha = if (a == null || same) 1f else fade(k) }
                buttons.place(px(s.buttons.l), px(s.buttons.t))
                a?.notes?.let { n -> notes?.placeWithLayer(px(n.l), px(s.namesY + n.t - a.namesY)) { alpha = if (b == null) 1f else (1f - 2f * k).coerceIn(0f, 1f) } }
                b?.notes?.let { n -> notesThere?.placeWithLayer(px(n.l), px(s.buttons.b + n.t - b.buttons.b)) { alpha = if (a == null) 1f else (2f * k - 1f).coerceIn(0f, 1f) } }
            }
        }
    }

    /** Where names [w] dp wide start at [k]: from the column's left edge to the middle of the page beside the player. */
    private fun namesX(a: HeadSpots?, b: HeadSpots?, w: Float, k: Float): Float {
        val there = if (b == null) 0f else if (f.overThere) (f.toW!! - w) / 2f else b.namesX
        return if (a == null) there else a.namesX + (there - a.namesX) * if (b == null) 0f else k
    }

    /** What the cover over the songs has of the one in a low window ([SidePage.OverCover.small]). */
    private var small by mutableFloatStateOf(0f)

    /** One line of names out and the other in, over the middle of the way. */
    private fun fade(k: Float): Float = ((k - 0.2f) / 0.6f).coerceIn(0f, 1f)

    /** The head of a low page: the cover, and one row with the names and the buttons over the songs. It is drawn over the bar's backing. */
    @Composable
    internal fun Low(modifier: Modifier, pulls: Pulls) {
        val play = remember(f, parts.more) { SidePage.lowPlay(f.w, f.h, f.top, f.bar, parts.more) }
        val rowW = SidePage.lowRow(parts.more, play)
        Layout({
            Cover(Modifier.layoutId("cover").scrolls(pulls), true)
            // (the songs go under the row: a finger on it is not theirs)
            Box(Modifier.layoutId("row").scrolls(pulls))
            Box(Modifier.layoutId("names")) { parts.line() }
            Box(Modifier.layoutId("buttons")) { parts.buttons(play, { SidePage.GAP }, { 0f }) }
        }, modifier.fillMaxSize().then(if (parts.tag != null) Modifier.testTag(parts.tag) else Modifier)) { ms, c ->
            fun px(v: Float) = (v * density).roundToInt()
            val at = SidePage.low(f.w, f.h, f.top, f.bar, 0f, rowW)
            val names = ms.id("names")!!.measure(Constraints(maxWidth = px(at.buttons.l - SidePage.LOW_NAMES_END - at.namesX).coerceAtLeast(0)))
            val s = SidePage.low(f.w, f.h, f.top, f.bar, names.height / density, rowW)
            val side = px(s.cover.w)
            val cover = ms.id("cover")!!.measure(Constraints.fixed(side, side))
            val buttons = ms.id("buttons")!!.measure(Constraints.fixedWidth(px(s.buttons.w)))
            val row = ms.id("row")!!.measure(Constraints.fixed((c.maxWidth - px(s.namesX)).coerceAtLeast(0), px(s.buttons.b)))
            layout(c.maxWidth, c.maxHeight) {
                cover.place(px(s.cover.l), px(s.cover.t))
                row.place(px(s.namesX), 0)
                names.place(px(s.namesX), px(s.namesY))
                buttons.place(px(s.buttons.l), px(s.buttons.t + (SidePage.ROW_H - buttons.height / density) / 2f))
            }
        }
    }

    @Composable
    private fun Cover(modifier: Modifier, seen: Boolean) {
        val look = LocalLook.current
        Box(modifier.testTag(TAG_ALBUM_HERO).graphicsLayer {
            shape = RoundedCornerShape((SidePage.ROUND * f.mix(1f, if (f.overThere) small else 1f)).dp)
            clip = true
            shadowElevation = (SidePage.LIFT * f.mix(1f, if (f.overThere) small else 1f)).dp.toPx()
        }) {
            parts.cover(this, seen)
            // (over its songs: the cover's lowest quarter into the page's colour, as [AlbumHead.Head]'s)
            if (f.overThere) Box(Modifier.matchParentSize().graphicsLayer { alpha = f.mix(0f, 1f - small) }.melts(look, LocalVeil.current))
        }
    }
}

/**
 * The page in two columns: [PageFrame] with the head of [parts] beside the songs ([content]), and the round buttons of
 * [bar] at the page's top right, or under the back button in a low one. [list] is the page's own whatever its form, so
 * that a turned device shows the songs it showed.
 */
@Composable
internal fun SidePageFrame(title: String, padding: PaddingValues, f: SideForm, parts: HeadParts, list: LazyListState, onBack: () -> Unit, backdrop: Brush? = null,
                           bar: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val scroll = remember(list) { SideScroll(list) }
    val columns = remember(f, parts, scroll) { SideColumns(f, parts, scroll) }
    CompositionLocalProvider(LocalRowWay provides f.rows) {
        PageFrame(title, padding, onBack = onBack, state = list, fullBleed = true, roundBar = true, backdrop = backdrop,
            avatar = bar?.let { b -> {
                if (f.low) Column(verticalArrangement = Arrangement.spacedBy(13.dp)) { b() }
                else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { b() }
            } }, columns = columns) {
            item(key = "head") { columns.Room() }
            content()
        }
    }
}
