package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import com.oneuibook.siren.next.look.frosted
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ci.ciMark
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BIcons
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.PillPlace
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.lerp
import kotlin.math.abs

/**
 * The bottom chrome, the old Dock (app/…/Dock.java) ported: its geometry ([Dock.geometry], layoutGeometry0) and its
 * drawing (drawBar, drawTabs, drawMini, ProgressLine) value for value (user 12-05: "옛 앱 그대로"):
 *  - phone: the tab pill (71dp, 10dp from the sides, ≤ 460dp) with the music bar (71dp) 8dp above it; scrolled down it
 *    folds over 340 ms (emphasized): the pill parts into the first tab's button at the left and search at the right
 *    (48dp each), the music bar comes down between them (48dp tall, as the buttons: pending fix 12-04);
 *  - a phone-bar window at least 700dp wide: one row, the tabs centred in the left half, the music bar in the right;
 *  - a tablet-sized window (wide, ≥ 840dp): the tablet row (66dp) of tabs with search at its end, in the pages' area.
 * The pill: the bar's frost (barTint), a 1dp rim, the chosen tab under a soft accent capsule with its glyph and label in
 * the accent. The music bar (2.5.1 design C): the pill's own frosted glass ([frosted]), the played part filling the bar
 * in a light accent wash, the cover, title 14sp, artist 12sp in the pill's ink, the time left on the artist's line, ⏯;
 * a tap or a drag up opens the player, a swipe sideways skips.
 */
object Dock {
    const val ROW_MIN_W = 700f
    const val SIDE = 10f
    const val MAX_W = 460f
    const val TABS_H = 71f
    const val MINI_H = 71f
    const val GAP = 8f
    /** Old "raise bottom floating controls" default: the bar's foot over the navigation area. */
    const val RAISE = 18f
    const val FOLD_BTN = 48f
    /** The folded music bar: as tall as the buttons beside it (pending fix 12-04 "pill height = button height"). */
    const val FOLD_MINI_H = 48f
    const val FOLD_GAP = 6f
    const val ROW_H = 66f
    const val ROW_M = 16f
    /** The tablet row's music bar: at most this wide (old MINI_MAX). */
    const val MINI_MAX = 560f
    const val CARD_R = 20f
    const val COLLAPSE_MS = 340
    /** Old Dock: the search morph's time, the field's start in the pill (after the glyph) and the ✕'s width at its end. */
    const val SEARCH_MS = 280
    const val SEARCH_FIELD_IN = 46f
    const val SEARCH_CLOSE_W = 44f
    const val TAG_SEARCH_FIELD = "search_field"

    data class Geo(val pill: LBox, val foldTab: LBox?, val mini: LBox?, val tablet: Boolean)

    /** Where the bar was drawn last (for the behaviour checks, which follow the tabs frame by frame). */
    @Volatile internal var drawn: Geo? = null
    /** The chosen tab's capsule's middle as drawn last (dp), or NaN. */
    @Volatile internal var drawnLens: Float = Float.NaN

    /** The chosen tab's capsule moves to a new tab on the old lens spring (Dock.lensX: stiffness 420, damping 0.72). */
    const val LENS_STIFFNESS = 420f
    const val LENS_DAMPING = 0.72f

    /**
     * Where the bar's parts are in a [w] × [h] area (dp) over a [nav] navigation inset: [tablet] for a tablet-sized
     * window; [slots] the pill's slots (tabs + search); [mini] 0..1 the music bar shown; [collapse] 0..1 folded; [place]
     * 0..1 where a row's tabs stand, from the middle to the left half's middle (0.0.7 feedback 5, "하단바로 축소할때 메뉴
     * 위치 튐": with a song they keep the left place while the music bar fades in after the player went beside the pages).
     */
    fun geometry(w: Float, h: Float, nav: Float, tablet: Boolean, slots: Int, mini: Float, collapse: Float, winW: Float = w, place: Float = mini): Geo {
        val bottom = h - maxOf(nav + RAISE, 10f)
        if (tablet) {
            // (old keptTabW: the tabs as wide as in the whole window, narrower only where the pages' area is too small;
            // centred in the window's left half beside the player, as the old row split 5:5)
            val tw0 = ((winW - 2f * ROW_M) * 0.09f).coerceIn(76f, 112f)
            val tw = minOf(tw0, maxOf(52f, (w - 2f * ROW_M) / slots))
            val group = slots * tw
            // (old: the row split as the window is: tabs centred in the left half, the music bar (with a song, not while
            // the player is beside the pages) centred in the right half, at most 560dp)
            val half = winW / 2f
            val beside = winW > w + 1f
            val lc = if (beside) winW / 4f else lerp(w / 2f, half / 2f, place)
            val left = maxOf(ROW_M, minOf(lc - group / 2f, w - ROW_M - group))
            val mw = maxOf(0f, minOf(half - 2f * ROW_M, MINI_MAX)) * mini
            val mc = half + half / 2f
            val m = if (!beside && mw > 0.5f) LBox(mc - mw / 2f, bottom - ROW_H, mc + mw / 2f, bottom) else null
            return Geo(LBox(left, bottom - ROW_H, left + group, bottom), null, m, true)
        }
        val top = bottom - TABS_H
        if (winW >= ROW_MIN_W) {
            // (old phoneRow: laid out as the 50:50 split already, the halves the whole window's, so the player opening
            // beside the pages moves nothing: the tabs centred in the left half, the music bar in the right half, where
            // the player opens; without a song the tabs stay in the middle)
            val half = (winW - 4f) / 2f
            val bw = minOf(half - 2f * SIDE, MAX_W)
            val beside = winW > w + 1f
            val lc = if (beside) half / 2f else lerp(winW / 2f, half / 2f, place)
            val mc = winW - half / 2f
            return Geo(LBox(lc - bw / 2f, top, lc + bw / 2f, bottom), null,
                if (mini > 0f) LBox(mc - bw / 2f, top, mc + bw / 2f, bottom) else null, false)
        }
        val barW = minOf(w - 2f * SIDE, MAX_W)
        val left = (w - barW) / 2f
        val right = left + barW
        val expBottom = top - GAP
        if (collapse <= 0f) return Geo(LBox(left, top, right, bottom), null, if (mini > 0f) LBox(left, expBottom - MINI_H, right, expBottom) else null, false)
        val k = collapse
        val fmh = lerp(MINI_H, FOLD_MINI_H, k)
        val sq = FOLD_BTN
        val sb = bottom - (fmh - sq) / 2f
        val st = lerp(top, sb - sq, k)
        val sbk = lerp(bottom, sb, k)
        val pill = LBox(lerp(left, right - sq, k), st, right, sbk)
        val foldTab = LBox(left, st, lerp(right, left + sq, k), sbk)
        val mb = lerp(expBottom, bottom, k)
        val m = LBox(lerp(left, left + sq + FOLD_GAP, k), mb - fmh, lerp(right, right - sq - FOLD_GAP, k), mb)
        return Geo(pill, foldTab, m, false)
    }

    /** The cover's picture on the music bar [mini] (old Dock.miniRects). */
    fun art(mini: LBox, tablet: Boolean): LBox {
        val s = mini.h - (if (tablet) 16f else 20f)
        val x = mini.l + (if (tablet) 8f else 15f)
        return LBox(x, mini.cy - s / 2f, x + s, mini.cy + s / 2f)
    }

    /**
     * Where the player grows out of in the window [win] (old NowPlaying miniR / miniArt): the music bar over the pages'
     * whole width, [folded] between the two buttons.
     */
    fun spot(win: com.oneuibook.siren.next.layout.WindowSpec, folded: Boolean = false): com.oneuibook.siren.next.layout.BarSpot {
        val tablet = com.oneuibook.siren.next.layout.Classic.tabletDock(win.w, win.h)
        val g = geometry(win.w, win.h, win.insets.bottom, tablet, 4, 1f, if (folded && !tablet && win.w < ROW_MIN_W) 1f else 0f, win.w)
        val mini = g.mini ?: LBox(SIDE, g.pill.t - GAP - MINI_H, win.w - SIDE, g.pill.t - GAP)
        return com.oneuibook.siren.next.layout.BarSpot(mini, art(mini, tablet))
    }

    /**
     * Where the pill stands over the pages' foot in a pages' area [h] dp tall (the pages end their list behind it,
     * [com.oneuibook.siren.next.browse.PageFoot]): the bar's own [geometry] at its [fold] now, [raise] dp up over the
     * keyboard. Only the pill's height over the foot is asked, which neither the area's width nor its tabs change.
     */
    internal fun pillPlace(h: Float, nav: Float, tablet: Boolean, winW: Float, fold: () -> Float, raise: () -> Float): PillPlace {
        fun pill() = geometry(winW, h, nav, tablet, 1, 0f, fold()).pill
        return PillPlace(top = { h - pill().t + raise() }, foot = { h - pill().b + raise() })
    }

    /** The height the bar covers above the area's foot (the pages pad by this). */
    fun chrome(g: Geo, h: Float): Float = h - minOf(g.pill.t, g.mini?.t ?: g.pill.t)
}

/** The most frames the keyboard's way up is watched for (a second at 240 Hz and some). */
private const val RISE_FRAMES = 300
/** How long after them the parts of the last frames have been told ([com.oneuibook.siren.next.ci.FrameStats.between]). */
private const val RISE_TOLD_MS = 200L

private val EMPHASIZED = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private fun ink(dark: Boolean) = Color(if (dark) 0xFFFCFCFF else 0xFF010102)
private fun ink2(dark: Boolean) = Color(if (dark) 0xFF99999E else 0xFF77777A)

/** The bar's fold (0 open .. 1 folded) on its way to [folded]: the one value the bar and the pages' foot under it go by. */
@Composable
fun rememberBarFold(folded: Boolean): State<Float> =
    animateFloatAsState(if (folded) 1f else 0f, tween(Dock.COLLAPSE_MS, easing = EMPHASIZED), label = "fold")

@Composable
fun BottomBar(
    app: SirenApp, m: BrowseModel, widthDp: Float, heightDp: Float,
    /** How far the bar is folded now, 0..1 ([rememberBarFold]; the pages' foot goes by the same value). */
    fold: State<Float>,
    bottomInset: Float, tablet: Boolean,
    onOpenPlayer: () -> Unit, modifier: Modifier = Modifier, showMusic: Boolean = true, windowW: Float = widthDp,
    /** A drag up from the music bar moves the player with the finger (dp, up negative), then lets go (dp a second). */
    onOpenDrag: ((Float) -> Unit)? = null, onOpenRelease: ((Float) -> Unit)? = null,
    /** The pages behind, for the bars' frost (old Dock's Glass backdrop). */
    backdrop: dev.chrisbanes.haze.HazeState? = null,
    /** The player has grown over the music bar: the bar is not drawn (it keeps its place; read as it is drawn). */
    miniCovered: () -> Boolean = { false },
) {
    androidx.compose.runtime.SideEffect { com.oneuibook.siren.next.browse.Composed.bars++ }
    val s by app.store.state.collectAsState()
    val ready by app.art.ready.collectAsState()
    val places by m.nav.places.collectAsState()
    val searchLeft by m.nav.searchLeft.collectAsState()
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val ctx = LocalContext.current
    val dark = m.app.dark(isSystemInDarkTheme()).also { theme.length }
    val accent = m.app.accent(ctx, dark, accentKey, m.coverAccent)
    // (search speed plan R5: a tapped YouTube Music song still being opened shows at once, over the one that plays on)
    val opening = m.opening
    val hasSong = s.track != null || opening != null
    val playing = hasSong && showMusic
    val collapse by fold
    val miniShow by animateFloatAsState(if (playing) 1f else 0f, tween(280), label = "mini")
    // (0.0.7 feedback 5: the tabs' place follows whether there is a song, not the music bar's fade: the bar is hidden while
    // the player stands beside the pages and fades in when it folds away, and the tabs jumped to the middle and back)
    val songPlace by animateFloatAsState(if (hasSong) 1f else 0f, tween(280), label = "tabsPlace")
    val slots = if (searchLeft) listOf("search") + places else places + "search"
    val g = Dock.geometry(widthDp, heightDp, bottomInset, tablet, slots.size, miniShow, collapse, windowW, songPlace)
    val selected = slots.indexOfFirst { k -> (if (k == "search") Tab.SEARCH else NavTabs.tabOf(k)) == m.tab }
    // (0.0.7 feedback 10, "하단바 터치시 강조 이동하는 애니메이션": the capsule slides from the tab it was on to the one
    // touched, on the old lens spring; in slots, so it stays on its tab while the pill moves or folds)
    val lens by animateFloatAsState(selected.coerceAtLeast(0).toFloat(),
        androidx.compose.animation.core.spring(Dock.LENS_DAMPING, Dock.LENS_STIFFNESS), label = "lens")
    // (0.0.7 feedback 11, "검색탭에 검색창이 없음": the old Dock's search mode, setSearchMode: on the search tab the tab
    // pill turns into the search field over 280 ms, the tabs fading out, a search glyph at its left and ✕ at its right
    // end; the field takes the keyboard. ✕ empties it and goes back to the tab search was opened from.)
    val searchOn = m.tab == Tab.SEARCH
    // (3.8.1, user's phone 12-22, 38 of 120 frames dropped as the keyboard rose: read as the bar is drawn, never as it is
    // composed; the morph runs while the keyboard comes up and made the whole bar again on each of its frames)
    val searchNow = animateFloatAsState(if (searchOn) 1f else 0f, tween(Dock.SEARCH_MS, easing = EMPHASIZED), label = "search")
    val searchSeen by remember { androidx.compose.runtime.computedStateOf { searchNow.value > 0.01f } }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val keysNow = rememberUpdatedState(keys)
    val hz = androidx.compose.ui.platform.LocalView.current.display?.refreshRate?.takeIf { it >= 30f } ?: 60f
    LaunchedEffect(searchOn) {
        if (searchOn) {
            val where = com.oneuibook.siren.next.browse.SearchTrace.Where(com.oneuibook.siren.next.browse.SearchTrace.opens(),
                results = m.search.committed != null, playing = app.store.value.playback.playing)
            withFrameMillis { }; runCatching { focus.requestFocus() }; keys?.show()
            // (search speed plan S0: the frames dropped while the keyboard comes up)
            val frames = com.oneuibook.siren.next.browse.SearchTrace.Frames((1e9 / hz).toLong())
            var left = RISE_FRAMES
            while (frames.ms < com.oneuibook.siren.next.browse.SearchTrace.RISE_MS && left-- > 0) androidx.compose.runtime.withFrameNanos { frames.frame(it) }
            // (what those frames' time went into is told a moment after they are shown)
            kotlinx.coroutines.delay(RISE_TOLD_MS)
            val cost = com.oneuibook.siren.next.browse.SearchTrace.Cost.of(com.oneuibook.siren.next.ci.FrameStats.between(frames.from, frames.to), (1e9 / hz).toLong())
            com.oneuibook.siren.next.browse.SearchTrace.rose(frames.result(cost, where))
        } else keys?.hide()
    }
    val first = places.firstOrNull() ?: NavTabs.HOME
    val labels = slots.map { k -> if (k == "search") ctx.getString(R.string.search) else ctx.getString(NavTabs.label(k, m.source)) }
    val icons = slots.map { k -> if (k == "search") BIcon.SEARCH else NavTabs.icon(k, m.source) }
    val t = opening?.let { BarSong(it.title, it.artist) } ?: s.track?.let { BarSong(it.title, it.artist) }
    val art = s.track?.let { ready[it.id]?.cover }
    val trackImg = remember(art) { art?.asImageBitmap() }
    val artImg = if (opening != null) rememberPicture(opening.thumb) else trackImg
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(s.playback.playing) { while (s.playback.playing) { withFrameMillis { }; now = android.os.SystemClock.elapsedRealtime(); kotlinx.coroutines.delay(250) } }
    val pos = if (opening != null) 0L else s.playback.positionAt(now)
    val dur = if (opening != null) opening.durationMs else s.playback.durationMs
    val going = opening != null || s.playback.playing
    val measurer = rememberTextMeasurer()

    // (b25, user "홈 스크롤이 안됨": the touches are taken only on the bar's band at the foot, never over the pages above it)
    val band = minOf(g.pill.t, g.mini?.t ?: g.pill.t, g.foldTab?.t ?: g.pill.t)
    val downAt = remember { arrayOf(Offset.Zero) }
    val geoNow = rememberUpdatedState(g)
    val bandNow = rememberUpdatedState(band)
    val dragNow = rememberUpdatedState(onOpenDrag)
    val releaseNow = rememberUpdatedState(onOpenRelease)
    val view = androidx.compose.ui.platform.LocalView.current
    val selectedNow = rememberUpdatedState(selected)
    val touch = Modifier.offset(0.dp, band.dp).fillMaxWidth().height((heightDp - band).coerceAtLeast(0f).dp)
    val touchIn = touch
        .pointerInput(g, slots, playing, band) {
            detectTapGestures { o ->
                val x = o.x / density; val y = o.y / density + band
                val mini = g.mini
                val ft = g.foldTab
                when {
                    mini != null && miniShow > 0.5f && x in mini.l..mini.r && y in mini.t..mini.b ->
                        if (x >= mini.r - 14f - 40f) { Haptics.play(view, Haptics.Kind.PLAY); app.play.toggle() } else onOpenPlayer()
                    ft != null && collapse > 0.5f && x in ft.l..ft.r && y in ft.t..ft.b -> m.go(first)
                    x in g.pill.l..g.pill.r && y in g.pill.t..g.pill.b -> {
                        if (searchNow.value > 0.5f) {
                            if (x >= g.pill.r - Dock.SEARCH_CLOSE_W) m.closeSearch()
                            else { runCatching { focus.requestFocus() }; keysNow.value?.show() }
                        }
                        else if (collapse > 0.5f) m.select(Tab.SEARCH)
                        else {
                            val i = ((x - g.pill.l - 5f) / ((g.pill.w - 10f) / slots.size)).toInt().coerceIn(0, slots.size - 1)
                            if (i != selectedNow.value) Haptics.play(view, Haptics.Kind.TAB)
                            if (slots[i] == "search") m.select(Tab.SEARCH) else m.go(slots[i])
                        }
                    }
                }
            }
        }
        // where the finger went down (the drag below learns of it only once it has moved past the touch slop, by which
        // time a quick flick up from the bar has left the bar's band)
        .pointerInput(Unit) {
            awaitEachGesture { downAt[0] = awaitFirstDown(requireUnconsumed = false).position }
        }
        .pointerInput(Unit) {
            // (keyed on nothing: while the player rises the pages under it shrink and the bar's geometry changes; a new
            // key would restart this and cancel the finger's drag halfway, so the current values are read instead)
            var start = Offset.Zero
            var total = Offset.Zero
            // (b27, user "위로 올라오면서 열려야지": a drag up carries the player with the finger, as the old music bar's
            // onMiniDrag / endOpenDrag; sideways still skips)
            var lifting = false
            val vt = androidx.compose.ui.input.pointer.util.VelocityTracker()
            fun onMini(): Boolean {
                val mini = geoNow.value.mini ?: return false
                val sx = start.x / density; val sy = start.y / density + bandNow.value
                return sx in mini.l..mini.r && sy in mini.t..mini.b
            }
            detectDragGestures(onDragStart = { start = downAt[0]; total = it - downAt[0]; lifting = false; vt.resetTracking() }, onDragCancel = {
                if (lifting) releaseNow.value?.invoke(0f)
                lifting = false
            }, onDragEnd = {
                if (lifting) {
                    lifting = false
                    releaseNow.value?.invoke(vt.calculateVelocity().y / density)
                    return@detectDragGestures
                }
                if (!onMini()) return@detectDragGestures
                val dx = total.x / density; val dy = total.y / density
                when {
                    abs(dx) > 60f && abs(dx) > abs(dy) -> { Haptics.play(view, Haptics.Kind.SKIP); if (dx < 0) app.play.next() else app.play.previous() }
                    dy < -24f -> onOpenPlayer()
                }
            }) { ch, d ->
                total += d
                vt.addPosition(ch.uptimeMillis, total)
                if (!lifting && dragNow.value != null && onMini() && total.y < -8f * density && abs(total.y) > abs(total.x)) {
                    lifting = true
                    dragNow.value?.invoke(total.y / density)
                } else if (lifting) dragNow.value?.invoke(d.y / density)
            }
        }
    Box(modifier.fillMaxSize()) {
        // the glass of the music bar and of the tab pill, under what the canvas draws on them
        // (old drawMini, user 12-03 "하단 재생바 ... 블러 적용"; 2.5.1 design C: both are the one shared glass, [frosted])
        val glow = if (s.track != null) s.palette.glow.take(2) else null
        g.mini?.let { mini ->
            if (miniShow > 0.01f && t != null) Box(Modifier.offset(mini.l.dp, mini.t.dp).requiredSize(mini.w.coerceAtLeast(0f).dp, mini.h.coerceAtLeast(0f).dp)
                .graphicsLayer { alpha = if (miniCovered()) 0f else 1f }
                .frosted(backdrop, RoundedCornerShape(minOf(mini.h / 2f, Dock.CARD_R).dp), dark, alpha = { miniShow }, wash = glow))
        }
        // (old drawBar: the pill and the folded first tab are one glass surface, frosted over the pages)
        val faces = listOfNotNull(g.pill, g.foldTab)
        val all = LBox(faces.minOf { it.l }, faces.minOf { it.t }, faces.maxOf { it.r }, faces.maxOf { it.b })
        val k = androidx.compose.ui.platform.LocalDensity.current.density
        val barShape = remember(faces, all, k) {
            GenericShape { _, _ ->
                for (b in faces) addRoundRect(RoundRect((b.l - all.l) * k, (b.t - all.t) * k, (b.r - all.l) * k, (b.b - all.t) * k,
                    CornerRadius(minOf(b.h / 2f, Dock.CARD_R) * k)))
            }
        }
        Box(Modifier.offset(all.l.dp, all.t.dp).requiredSize(all.w.coerceAtLeast(0f).dp, all.h.coerceAtLeast(0f).dp)
            .frosted(backdrop, barShape, dark, wash = glow))
        Canvas(Modifier.fillMaxSize()) {
            Dock.drawn = g
            val dp = density
            fun cardR(b: LBox) = minOf(b.h / 2f, Dock.CARD_R) * dp
            // the music bar (drawn under the pill, as the old drawDock)
            val mini = g.mini
            if (mini != null && miniShow > 0.01f && t != null && !miniCovered()) {
                val o = Offset(mini.l * dp, mini.t * dp)
                val sz = Size(mini.w * dp, mini.h * dp)
                val mr = cardR(mini)
                val miniPath = Path().apply { addRoundRect(RoundRect(o.x, o.y, o.x + sz.width, o.y + sz.height, CornerRadius(mr))) }
                clipPath(miniPath) {
                    // (2.5.1 A-3, design C: the music bar is the pill's frosted glass with nothing laid over it, so the
                    // cover's blurred band and its dark film are gone, and its ink is the pill's, in the theme's colours)
                    // the played part fills the bar from its left end (old ProgressLine)
                    if (dur > 0) {
                        val frac = (pos.toFloat() / dur).coerceIn(0f, 1f)
                        drawRect(accent.copy(alpha = miniShow * (if (dark) 0.22f else 0.18f)), o, Size(sz.width * frac, sz.height))
                    }
                    val fg = ink(dark)
                    val fg2 = ink2(dark)
                    val tab = g.tablet
                    val ab = Dock.art(mini, tab)
                    val artS = ab.w
                    val ax = ab.l
                    val ay = ab.t
                    val artR = maxOf(6f, minOf(mini.h / 2f, Dock.CARD_R) - (mini.h - artS) / 2f)
                    if (artImg != null) clipPath(Path().apply { addRoundRect(RoundRect(ax * dp, ay * dp, (ax + artS) * dp, (ay + artS) * dp, CornerRadius(artR * dp))) }) {
                        drawImage(artImg, IntOffset.Zero, IntSize(artImg.width, artImg.height), IntOffset((ax * dp).toInt(), (ay * dp).toInt()),
                            IntSize((artS * dp).toInt(), (artS * dp).toInt()), alpha = miniShow)
                    } else drawRoundRect(Color(0x33FFFFFF), Offset(ax * dp, ay * dp), Size(artS * dp, artS * dp), CornerRadius(artR * dp), alpha = miniShow)
                    val playCx = mini.r - 14f - 20f
                    drawGlyph(if (going) Glyph.PAUSE else Glyph.PLAY, playCx * dp, mini.cy * dp, (if (going) 22f else 21f) * dp, fg.copy(alpha = miniShow))
                    val tx = ax + artS + 10f
                    val avail = playCx - 20f - tx - 4f
                    val timed = dur > 0 && avail > 120f
                    val timeW = if (timed) 58f else 0f
                    if (avail > 20f) {
                        text(measurer, t.title, tx, mini.cy - (if (tab) 3f else 2.5f), avail, (if (tab) 14.5f else 14f), fg.copy(alpha = miniShow), FontWeight.SemiBold)
                        text(measurer, t.artist, tx, mini.cy + 13.5f, avail - timeW, (if (tab) 12.5f else 12f), fg2.copy(alpha = miniShow))
                        if (timed) text(measurer, com.oneuibook.siren.next.settings.Looks.endTime(dur, pos, ::clock), playCx - 20f - 6f, mini.cy + 13.5f, timeW, if (tab) 13f else 12.5f, fg2.copy(alpha = miniShow), end = true)
                    }
                }
                // (no rim of its own: its edge is the glass's, as the pill's; design C keeps the bottom bar's border)
            }
            // the tab pill (and, folded, the first tab's button)
            val pill = g.pill
            val searchK = searchNow.value
            val tabsA = (1f - collapse * 2.2f).coerceIn(0f, 1f) * (1f - searchK * 2.4f).coerceIn(0f, 1f)
            val slotW = (pill.w - 10f) / slots.size
            val lensCx = pill.l + 5f + slotW * (lens + 0.5f)
            val th = pill.h - 10f
            Dock.drawnLens = if (selected >= 0 && tabsA > 0.01f) lensCx else Float.NaN
            if (selected >= 0 && tabsA > 0.01f) {
                val lr = minOf(th / 2f, Dock.CARD_R - 6f)
                drawRoundRect(accent.copy(alpha = (if (dark) 0.24f else 0.14f) * tabsA), Offset((lensCx - slotW / 2f) * dp, (pill.cy - th / 2f) * dp),
                    Size(slotW * dp, th * dp), CornerRadius(lr * dp))
            }
            fun tabs(col: Color) = slots.indices.forEach { i ->
                val cx = pill.l + 5f + slotW * (i + 0.5f)
                drawIntoCanvas { BIcons.draw(it.nativeCanvas, icons[i], cx * dp, (pill.cy - 7.5f) * dp, 23f * dp, col.toArgb()) }
                text(measurer, labels[i], cx, pill.cy + (if (g.tablet) 17f else 18.5f), slotW - 4f, 12f, col,
                    if (i == selected) FontWeight.Bold else FontWeight.Medium, center = true)
            }
            if (tabsA > 0.01f) {
                // (old drawTabs: the glyphs in ink, and their accent copy only under the capsule, so the colour moves with it)
                tabs(ink(dark).copy(alpha = tabsA))
                if (selected >= 0) clipRect((lensCx - slotW / 2f) * dp, (pill.cy - th / 2f) * dp,
                    (lensCx + slotW / 2f) * dp, (pill.cy + th / 2f) * dp) { tabs(accent.copy(alpha = tabsA)) }
            }
            // (search mode: the glyph at the field's left, ✕ at the pill's right end, old drawTabs' G style)
            val sa = ((searchK - 0.25f) / 0.75f).coerceIn(0f, 1f)
            if (sa > 0.01f) drawIntoCanvas {
                BIcons.draw(it.nativeCanvas, BIcon.SEARCH, (pill.l + 25f) * dp, pill.cy * dp, 20f * dp, ink2(dark).copy(alpha = sa).toArgb())
                BIcons.draw(it.nativeCanvas, BIcon.CLOSE, (pill.r - 24f) * dp, pill.cy * dp, 18f * dp, ink2(dark).copy(alpha = sa).toArgb())
            }
            val fa = ((collapse - 0.35f) / 0.65f).coerceIn(0f, 1f)
            if (fa > 0.01f) {
                drawIntoCanvas { BIcons.draw(it.nativeCanvas, BIcon.SEARCH, pill.cx * dp, pill.cy * dp, 24f * dp, ink(dark).copy(alpha = fa).toArgb()) }
                g.foldTab?.let { ft ->
                    val on = NavTabs.tabOf(first) == m.tab
                    drawIntoCanvas { BIcons.draw(it.nativeCanvas, NavTabs.icon(first, m.source), ft.cx * dp, ft.cy * dp, 24f * dp, (if (on) accent else ink(dark)).copy(alpha = fa).toArgb()) }
                }
            }
        }
        Box(touchIn)
        if (searchOn || searchSeen) {
            val p = g.pill
            SearchField(m.search, dark, accent, { keysNow.value?.hide() }, Modifier.offset((p.l + Dock.SEARCH_FIELD_IN).dp, (p.cy - 24f).dp)
                .requiredSize((p.w - Dock.SEARCH_FIELD_IN - Dock.SEARCH_CLOSE_W).coerceAtLeast(1f).dp, 48.dp)
                .graphicsLayer { alpha = ((searchNow.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }
                .focusRequester(focus).testTag(Dock.TAG_SEARCH_FIELD))
        }
        if (com.oneuibook.siren.next.ci.Ci.on) {
            Box(Modifier.place(g.pill).ciMark("dock"))
            g.mini?.takeIf { miniShow > 0.5f }?.let { Box(Modifier.place(it).ciMark("mini")) }
            g.foldTab?.takeIf { collapse > 0.5f }?.let { Box(Modifier.place(it).ciMark("fold_tab")) }
        }
    }
}

/** The search field in the pill. The typed text is read here alone: a letter composes the field, not the bar (search speed plan R10). */
@Composable
private fun SearchField(s: com.oneuibook.siren.next.browse.SearchState, dark: Boolean, accent: Color, sent: () -> Unit, modifier: Modifier) {
    val hint = androidx.compose.ui.res.stringResource(R.string.search_hint)
    val style = TextStyle(color = ink(dark), fontSize = 16.sp)
    androidx.compose.foundation.text.BasicTextField(s.text, { s.type(it) }, modifier,
        singleLine = true, textStyle = style, cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { s.submit(); sent() }),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.CenterStart) {
                if (s.text.isEmpty()) androidx.compose.foundation.text.BasicText(hint, style = style.copy(color = ink2(dark)), maxLines = 1)
                inner()
            }
        })
}

/** The song named on the music bar. */
private class BarSong(val title: String, val artist: String)

/** A list picture for the music bar: the one the tapped row showed, at once. */
@Composable
private fun rememberPicture(url: String): ImageBitmap? {
    var img by remember(url) { androidx.compose.runtime.mutableStateOf(url.ifEmpty { null }?.let { com.oneuibook.siren.next.browse.Images.cached(it, 160) }) }
    LaunchedEffect(url) { if (img == null && url.isNotEmpty()) com.oneuibook.siren.next.browse.Images.load(url, 160) { img = it } }
    return img
}

/** One line of text, [x] its start (or end / middle), [baseline] its baseline, cut with an ellipsis at [maxW] (dp). */
internal fun DrawScope.text(
    measurer: TextMeasurer, s: String, x: Float, baseline: Float, maxW: Float, sp: Float, color: Color,
    weight: FontWeight = FontWeight.Normal, end: Boolean = false, center: Boolean = false,
) {
    if (maxW <= 1f || s.isEmpty()) return
    val l = measurer.measure(s, TextStyle(color = color, fontSize = sp.sp, fontWeight = weight), overflow = TextOverflow.Ellipsis, maxLines = 1,
        constraints = Constraints(maxWidth = (maxW * density).toInt()))
    val left = when { end -> x * density - l.size.width; center -> x * density - l.size.width / 2f; else -> x * density }
    drawText(l, topLeft = Offset(left, baseline * density - l.firstBaseline))
}

/** The song's cover, tiny and blurred (old Dock.washOf: 32px, box blur w/6): the folded player card's face. */
internal fun washOf(b: Bitmap): ImageBitmap? = try {
    val small = Bitmap.createScaledBitmap(b, 32, maxOf(1, 32 * b.height / maxOf(1, b.width)), true)
    val w = small.width
    val h = small.height
    val px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    com.oneuibook.siren.next.look.Blur.box3(px, w, h, maxOf(2, w / 6))
    Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
} catch (_: Throwable) { null }

private fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}
