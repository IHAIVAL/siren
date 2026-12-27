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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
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
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.look.androidCanvas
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
import com.oneuibook.siren.next.browse.collectWhileSeen
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.lerp
import com.oneuibook.siren.next.settings.AccentFit
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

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
    /** A finger went down on the music bar, where it opens the player (not on ▶). */
    onMiniDown: () -> Unit = {},
    /** That finger is gone again, whatever it did. */
    onMiniUp: () -> Unit = {},
    /** How far the tabs have gone down out of the window under the player coming over it, 0..1 (read as the bar is drawn). */
    sink: () -> Float = { 0f },
    /** Not so while the player stands open over all of it: it stays made, and nothing is done for it. */
    seen: () -> Boolean = { true },
    /** The bar stands at the window's right edge, clear of these insets ([Dock.stands]); null: it lies at the foot. */
    stand: com.oneuibook.siren.next.layout.Insets? = null,
    /** How far the keyboard is up over the foot, px: the standing bar's search field stands over it (a lying bar is moved whole). */
    raise: () -> Int = { 0 },
) {
    androidx.compose.runtime.SideEffect { com.oneuibook.siren.next.browse.Composed.bars++ }
    val s by app.store.state.collectWhileSeen(seen)
    val ready by app.art.ready.collectAsState()
    val places by m.nav.places.collectAsState()
    val searchLeft by m.nav.searchLeft.collectAsState()
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val ctx = LocalContext.current
    val dark = m.app.dark(isSystemInDarkTheme()).also { theme.length }
    val picked = m.app.accent(ctx, dark, accentKey, m.coverAccent)
    val accent by remember(m, picked, dark) { androidx.compose.runtime.computedStateOf { AccentFit.onGlass(picked, m.pageColour, dark, ink(dark)) } }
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
    val g = Dock.geometry(widthDp, heightDp, bottomInset, tablet, slots.size, miniShow, collapse, windowW, songPlace, stand)
    // (where the search field is: the pill turns into it; beside the standing bar, whose tabs stay, it has a pill of its own)
    val fieldAt = g.stand?.field ?: g.pill
    val selected = slots.indexOfFirst { k -> (if (k == "search") Tab.SEARCH else NavTabs.tabOf(k)) == m.tab }
    // (0.0.7 feedback 10, "하단바 터치시 강조 이동하는 애니메이션": the capsule slides from the tab it was on to the one
    // touched, on the old lens spring; in slots, so it stays on its tab while the pill moves or folds)
    val lens by animateFloatAsState(selected.coerceAtLeast(0).toFloat(),
        androidx.compose.animation.core.spring(Dock.LENS_DAMPING, Dock.LENS_STIFFNESS), label = "lens")
    // (0.0.7 feedback 11, "검색탭에 검색창이 없음": the old Dock's search mode, setSearchMode: on the search tab the tab
    // pill turns into the search field over 280 ms, the tabs fading out, a search glyph at its left and ✕ at its right
    // end; the field takes the keyboard. ✕ goes back to the tab search was opened from; 12-23, search field plan: with
    // something typed it only takes that away, and the field and its keyboard stay)
    val searchOn = m.tab == Tab.SEARCH
    // (3.8.1, user's phone 12-22, 38 of 120 frames dropped as the keyboard rose: read as the bar is drawn, never as it is
    // composed; the morph runs while the keyboard comes up and made the whole bar again on each of its frames)
    val searchNow = animateFloatAsState(if (searchOn) 1f else 0f, tween(Dock.SEARCH_MS, easing = EMPHASIZED), label = "search")
    val searchSeen by remember { androidx.compose.runtime.computedStateOf { searchNow.value > 0.01f } }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val keysNow = rememberUpdatedState(keys)
    // (search field plan 4.1: the focus and the letters are read as the bar is drawn, never as it is composed, R10)
    val typing = remember { FieldFocus() }
    typing.Watch()
    val motion = rememberFieldMotion(m.search, { typing.on }, { m.search.text.isNotEmpty() })
    val hz = androidx.compose.ui.platform.LocalView.current.display?.refreshRate?.takeIf { it >= 30f } ?: 60f
    val focusOf = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(searchOn, seen) { snapshotFlow(seen).collectLatest { on ->
        if (!on) { if (typing.on) focusOf.clearFocus(force = true) }
        else if (searchOn) {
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
    } }
    val first = places.firstOrNull() ?: NavTabs.HOME
    val labels = slots.map { k -> if (k == "search") ctx.getString(R.string.search) else ctx.getString(NavTabs.label(k, m.mode)) }
    val icons = slots.map { k -> if (k == "search") BIcon.SEARCH else NavTabs.icon(k, m.mode) }
    val t = opening?.let { BarSong(it.title, it.artist) } ?: s.track?.let { BarSong(it.title, it.artist) }
    val art = s.track?.let { ready[it.id]?.cover }
    val trackImg = remember(art) { art?.asImageBitmap() }
    val artImg = if (opening != null) rememberPicture(opening.thumb) else trackImg
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    // (under the player on its way the music bar is told once how far the song is, and again when it shows)
    val coveredNow = rememberUpdatedState(miniCovered)
    LaunchedEffect(s.playback.playing, seen) { if (s.playback.playing) snapshotFlow(seen).collectLatest { on ->
        var told = false
        while (on) {
            withFrameMillis { }
            if (!told || !coveredNow.value()) now = android.os.SystemClock.elapsedRealtime()
            told = true
            kotlinx.coroutines.delay(250)
        }
    } }
    val pos = if (opening != null) 0L else s.playback.positionAt(now)
    val dur = if (opening != null) opening.durationMs else s.playback.durationMs
    val going = opening != null || s.playback.playing
    val pauseK = playPause(going)
    val measurer = rememberTextMeasurer()

    // (b25, user "홈 스크롤이 안됨": the touches are taken only on the bar's band at the foot, never over the pages above it;
    // standing, on the bar alone)
    val area = if (g.stand != null) g.pill else LBox(0f, minOf(g.pill.t, g.mini?.t ?: g.pill.t, g.foldTab?.t ?: g.pill.t), widthDp, heightDp)
    val downAt = remember { arrayOf(Offset.Zero) }
    val geoNow = rememberUpdatedState(g)
    val areaNow = rememberUpdatedState(area)
    val showNow = rememberUpdatedState(miniShow)
    val downNow = rememberUpdatedState(onMiniDown)
    val upNow = rememberUpdatedState(onMiniUp)
    val dragNow = rememberUpdatedState(onOpenDrag)
    val releaseNow = rememberUpdatedState(onOpenRelease)
    val view = androidx.compose.ui.platform.LocalView.current
    val selectedNow = rememberUpdatedState(selected)
    // the finger on the search field's glyph, its ✕ ([x] dp from the window's left) or beside its letters
    fun tapField(x: Float) {
        val clear = x >= fieldAt.r - Dock.SEARCH_CLOSE_W
        if (clear && m.search.text.isEmpty()) m.closeSearch()
        else {
            if (clear) m.search.type("")
            typing.back(); runCatching { focus.requestFocus() }; keysNow.value?.show()
        }
    }
    fun tapTab(i: Int) {
        if (i != selectedNow.value) Haptics.play(view, Haptics.Kind.TAB)
        if (slots[i] == "search") m.select(Tab.SEARCH) else m.go(slots[i])
    }
    val touch = if (g.stand != null) Modifier.offset(area.l.dp, area.t.dp).requiredSize(area.w.dp, area.h.coerceAtLeast(0f).dp)
        else Modifier.offset(0.dp, area.t.dp).fillMaxWidth().height((heightDp - area.t).coerceAtLeast(0f).dp)
    val touchIn = touch
        .pointerInput(g, slots, playing, area) {
            detectTapGestures { o ->
                val x = o.x / density + area.l; val y = o.y / density + area.t
                val mini = g.mini
                val ft = g.foldTab
                when {
                    mini != null && miniShow > 0.5f && x in mini.l..mini.r && y in mini.t..mini.b ->
                        if (g.onGlyph(x, y)) { Haptics.play(view, Haptics.Kind.PLAY); app.play.toggle() } else onOpenPlayer()
                    g.stand != null -> kotlin.math.floor((y - g.pill.t - Dock.STAND_PAD) / g.stand.cell).toInt().let { i ->
                        if (i !in slots.indices) return@let
                        val again = slots[i] == "search" && searchNow.value > 0.5f
                        tapTab(i)
                        // (the search tab again: into the field, as a tap on the pill that turned into it)
                        if (again) { typing.back(); runCatching { focus.requestFocus() }; keysNow.value?.show() }
                    }
                    ft != null && collapse > 0.5f && x in ft.l..ft.r && y in ft.t..ft.b -> m.go(first)
                    x in g.pill.l..g.pill.r && y in g.pill.t..g.pill.b -> {
                        if (searchNow.value > 0.5f) tapField(x)
                        else if (collapse > 0.5f) m.select(Tab.SEARCH)
                        else tapTab(((x - g.pill.l - 5f) / ((g.pill.w - 10f) / slots.size)).toInt().coerceIn(0, slots.size - 1))
                    }
                }
            }
        }
        // where the finger went down (the drag below learns of it only once it has moved past the touch slop, by which
        // time a quick flick up from the bar has left the bar's band)
        .pointerInput(Unit) {
            awaitEachGesture {
                downAt[0] = awaitFirstDown(requireUnconsumed = false).position
                val x = downAt[0].x / density + areaNow.value.l; val y = downAt[0].y / density + areaNow.value.t
                if (showNow.value > 0.5f && geoNow.value.mini?.let { x >= it.l && x < it.r && y in it.t..it.b } == true && !geoNow.value.onGlyph(x, y)) {
                    downNow.value()
                    // (told after the tap and the drag have been)
                    try { while (awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final).changes.any { it.pressed }) { } } finally { upNow.value() }
                }
            }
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
                val sx = start.x / density + areaNow.value.l; val sy = start.y / density + areaNow.value.t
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
                    // (none on the standing bar: the window's edge is the system's back swipe)
                    abs(dx) > 60f && abs(dx) > abs(dy) -> if (geoNow.value.stand == null) { Haptics.play(view, Haptics.Kind.SKIP); if (dx < 0) app.play.next() else app.play.previous() }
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
        // (3.17.1, docs/PLAYER_STUTTER_PLAN.md T3: under the player on its way the bar is moved and hidden by layers alone. The
        // one canvas read the way as it drew, and measured every word and made every icon again on each step of it)
        g.mini?.let { mini ->
            if (g.stand == null && miniShow > 0.01f && t != null) WhileSeen({ !miniCovered() }, Modifier.offset(mini.l.dp, mini.t.dp).requiredSize(mini.w.coerceAtLeast(0f).dp, mini.h.coerceAtLeast(0f).dp)) { Box(Modifier.fillMaxSize()
                .frosted(backdrop, RoundedCornerShape(minOf(mini.h / 2f, Dock.CARD_R).dp), dark, alpha = { miniShow }, wash = glow, part = Without.BAR_GLASS)) }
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
        // (the way out of the window under the player coming over it, px: down from the foot, to the right from the right edge)
        val sunk = { if (g.stand != null) Offset(sink() * (widthDp - all.l) * k, 0f) else Offset(0f, sink() * (heightDp - all.t) * k) }
        val fieldDown = { if (g.stand != null) sink() * (heightDp - fieldAt.t) * k else sunk().y }
        val aside = Modifier.graphicsLayer { sunk().let { translationX = it.x; translationY = it.y }; alpha = if (sink() >= 1f) 0f else 1f }
        WhileSeen({ sink() < 1f }, Modifier.offset(all.l.dp, all.t.dp).requiredSize(all.w.coerceAtLeast(0f).dp, all.h.coerceAtLeast(0f).dp)) {
            Box(Modifier.fillMaxSize().then(aside).frosted(backdrop, barShape, dark, wash = glow, part = Without.BAR_GLASS))
        }
        val over = if (g.stand != null) Modifier.offset { IntOffset(0, -raise()) } else Modifier
        if (g.stand != null && (searchOn || searchSeen)) Box(over.place(fieldAt)
            .graphicsLayer { translationY = fieldDown(); alpha = if (sink() >= 1f) 0f else 1f }
            .frosted(backdrop, RoundedCornerShape(minOf(fieldAt.h / 2f, Dock.CARD_R).dp), dark, alpha = { searchNow.value }, wash = glow)
            .pointerInput(fieldAt) { detectTapGestures { tapField(fieldAt.l + it.x / density) } })
        // (search mode: the glyph at the field's left, ✕ at the pill's right end, old drawTabs' G style; while the
        // field is typed in the glyph takes the accent and the glass is a shade lighter, and the ✕ stands on a soft
        // ground of its own once there is something to take away)
        fun DrawScope.searching(pill: LBox) {
            val dp = density
            val searchK = searchNow.value
            val sa = ((searchK - 0.25f) / 0.75f).coerceIn(0f, 1f)
            if (sa <= 0.01f) return
            val on = motion.on
            val has = motion.has
            if (on > 0f) drawRoundRect(Color.White.copy(alpha = (if (dark) 0.05f else 0.30f) * on * sa), Offset(pill.l * dp, pill.t * dp), Size(pill.w * dp, pill.h * dp), CornerRadius(minOf(pill.h / 2f, Dock.CARD_R) * dp))
            val cx = pill.r - Dock.SEARCH_CLOSE_IN
            if (has > 0f) drawRoundRect(ink(dark).copy(alpha = clearGround(dark) * has * sa), Offset((cx - 16f) * dp, (pill.cy - 16f) * dp), Size(32f * dp, 32f * dp), CornerRadius(11f * dp))
            drawIntoCanvas {
                BIcons.draw(it.androidCanvas, BIcon.SEARCH, (pill.l + 25f) * dp, pill.cy * dp, 20f * dp,
                    androidx.compose.ui.graphics.lerp(ink2(dark), accent, on).copy(alpha = sa).toArgb())
                BIcons.draw(it.androidCanvas, BIcon.CLOSE, cx * dp, pill.cy * dp, (18f - 3f * has) * dp,
                    androidx.compose.ui.graphics.lerp(ink2(dark), ink(dark), has).copy(alpha = sa).toArgb())
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (miniCovered()) 0f else 1f }) {
            com.oneuibook.siren.next.browse.Composed.barsDrawn++
            Dock.drawn = g
            val dp = density
            fun cardR(b: LBox) = minOf(b.h / 2f, Dock.CARD_R) * dp
            fun cover(b: LBox, r: Float) {
                if (artImg != null) clipPath(Path().apply { addRoundRect(RoundRect(b.l * dp, b.t * dp, b.r * dp, b.b * dp, CornerRadius(r * dp))) }) {
                    drawImage(artImg, IntOffset.Zero, IntSize(artImg.width, artImg.height), IntOffset((b.l * dp).toInt(), (b.t * dp).toInt()),
                        IntSize((b.w * dp).toInt(), (b.w * dp).toInt()), alpha = miniShow)
                } else drawRoundRect(Color(0x33FFFFFF), Offset(b.l * dp, b.t * dp), Size(b.w * dp, b.w * dp), CornerRadius(r * dp), alpha = miniShow)
            }
            // the music bar (drawn under the pill, as the old drawDock)
            val mini = g.mini
            if (mini != null && miniShow > 0.01f && t != null) if (g.stand != null) {
                cover(Dock.standArt(mini), Dock.STAND_ART_R)
                drawPlayPause(pauseK.value, mini.cx * dp, Dock.standGlyphY(mini) * dp, (21f + pauseK.value) * dp, ink(dark).copy(alpha = miniShow))
            } else {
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
                    cover(ab, maxOf(6f, minOf(mini.h / 2f, Dock.CARD_R) - (mini.h - artS) / 2f))
                    val playCx = mini.r - 14f - 20f
                    drawPlayPause(pauseK.value, playCx * dp, mini.cy * dp, (21f + pauseK.value) * dp, fg.copy(alpha = miniShow))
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
        }
        Canvas(Modifier.fillMaxSize().then(aside)) {
            com.oneuibook.siren.next.browse.Composed.barsDrawn++
            val dp = density
            val searchK = searchNow.value
            // the tab pill (and, folded, the first tab's button); standing, the tabs one under the other
            val pill = g.pill
            val stood = g.stand
            val tabsA = if (stood != null) 1f else (1f - collapse * 2.2f).coerceIn(0f, 1f) * (1f - searchK * 2.4f).coerceIn(0f, 1f)
            val slotW = if (stood != null) pill.w - 10f else (pill.w - 10f) / slots.size
            val th = if (stood != null) stood.cell - 4f else pill.h - 10f
            fun cx(i: Float) = if (stood != null) pill.cx else pill.l + 5f + slotW * (i + 0.5f)
            fun cy(i: Float) = if (stood != null) g.cellY(i) else pill.cy
            val named = (stood == null || stood.named) && com.oneuibook.siren.next.settings.Looks.navNames
            val lensCx = cx(lens)
            val lensCy = cy(lens)
            Dock.drawnLens = if (selected >= 0 && tabsA > 0.01f) (if (stood != null) lensCy else lensCx) else Float.NaN
            if (selected >= 0 && tabsA > 0.01f) {
                val lr = minOf(th / 2f, Dock.CARD_R - 6f)
                drawRoundRect(accent.copy(alpha = (if (dark) 0.24f else 0.14f) * tabsA), Offset((lensCx - slotW / 2f) * dp, (lensCy - th / 2f) * dp),
                    Size(slotW * dp, th * dp), CornerRadius(lr * dp))
            }
            fun tabs(col: Color) = slots.indices.forEach { i ->
                val x = cx(i.toFloat())
                val y = cy(i.toFloat())
                drawIntoCanvas { BIcons.draw(it.androidCanvas, icons[i], x * dp, (if (named) y - 7.5f else y) * dp, 23f * dp, col.toArgb()) }
                if (named) text(measurer, labels[i], x, y + (if (g.tablet) 17f else 18.5f), if (stood != null) pill.w - 4f else slotW - 4f, 12f, col,
                    if (i == selected) FontWeight.Bold else FontWeight.Medium, center = true)
            }
            if (tabsA > 0.01f) {
                // (old drawTabs: the glyphs in ink, and their accent copy only under the capsule, so the colour moves with it)
                tabs(ink(dark).copy(alpha = tabsA))
                if (selected >= 0) clipRect((lensCx - slotW / 2f) * dp, (lensCy - th / 2f) * dp,
                    (lensCx + slotW / 2f) * dp, (lensCy + th / 2f) * dp) { tabs(accent.copy(alpha = tabsA)) }
            }
            if (stood == null) searching(pill)
            val fa = ((collapse - 0.35f) / 0.65f).coerceIn(0f, 1f)
            if (fa > 0.01f) {
                drawIntoCanvas { BIcons.draw(it.androidCanvas, BIcon.SEARCH, pill.cx * dp, pill.cy * dp, 24f * dp, ink(dark).copy(alpha = fa).toArgb()) }
                g.foldTab?.let { ft ->
                    val on = NavTabs.tabOf(first) == m.tab
                    drawIntoCanvas { BIcons.draw(it.androidCanvas, NavTabs.icon(first, m.mode), ft.cx * dp, ft.cy * dp, 24f * dp, (if (on) accent else ink(dark)).copy(alpha = fa).toArgb()) }
                }
            }
        }
        // (its own field is drawn apart from the standing bar: it leaves by the foot, the tabs by the right)
        if (g.stand != null && (searchOn || searchSeen)) Canvas(over.fillMaxSize().graphicsLayer { translationY = fieldDown(); alpha = if (sink() >= 1f) 0f else 1f }) { searching(fieldAt) }
        Box(touchIn)
        if (searchOn || searchSeen) {
            val p = fieldAt
            SearchField(m.search, scopeLabel(m.search.scope(m.mode)), motion, typing, dark, accent, { typing.away(); keysNow.value?.hide() }, over.offset((p.l + Dock.SEARCH_FIELD_IN).dp, (p.cy - 24f).dp)
                .requiredSize((p.w - Dock.SEARCH_FIELD_IN - Dock.SEARCH_CLOSE_W).coerceAtLeast(1f).dp, 48.dp)
                .graphicsLayer { translationY = fieldDown(); alpha = ((searchNow.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }
                .focusRequester(focus).testTag(Dock.TAG_SEARCH_FIELD))
        }
        if (com.oneuibook.siren.next.ci.Ci.on) {
            Box(Modifier.place(g.pill).ciMark("dock"))
            g.mini?.takeIf { miniShow > 0.5f }?.let { Box(Modifier.place(it).ciMark("mini")) }
            g.foldTab?.takeIf { collapse > 0.5f }?.let { Box(Modifier.place(it).ciMark("fold_tab")) }
        }
    }
}

/**
 * [content] while [seen] (read as it is placed); else it stays made, and is neither drawn nor told where it is: a glass at
 * alpha 0 still looked at what lies behind it on every step of the player's way (docs/PLAYER_STUTTER_PLAN.md T3).
 */
@Composable
internal fun WhileSeen(seen: () -> Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val now = rememberUpdatedState(seen)
    // (told only when it turns: the way itself is another value on every frame)
    val shown = remember { computedStateOf { now.value() } }
    // (a layer of its own: what is beside it is not drawn anew for it)
    androidx.compose.ui.layout.Layout(content, modifier.graphicsLayer { }) { all, room ->
        val made = all.map { it.measure(room) }
        layout(room.maxWidth, room.maxHeight) { if (shown.value) made.forEach { it.place(0, 0) } }
    }
}

/**
 * Whether the search field is being typed in ([on]): it has the focus, and its keyboard was not put away since (after a
 * search sent, or by the person; the focus stays then, so a turn or a fold of the phone finds the field as it was).
 */
internal class FieldFocus {
    var focused by mutableStateOf(false)
    private var putAway by mutableStateOf(false)
    val on: Boolean get() = focused && !putAway
    fun away() { putAway = true }
    fun back() { putAway = false }

    @Composable
    fun Watch() {
        val ime = WindowInsets.ime
        val dens = LocalDensity.current
        LaunchedEffect(ime, dens) {
            // (where no keyboard ever shows, a PC or one of keys, nothing is put away)
            snapshotFlow { ime.getBottom(dens) > 0 }.drop(1).collect { up -> putAway = !up }
        }
    }
}

/** What the search field says it is for: where it looks. */
internal fun scopeLabel(s: SearchScope): Int = when (s) {
    SearchScope.ALL -> R.string.search_in_all
    SearchScope.LOCAL -> R.string.search_in_local
    SearchScope.SPOTIFY -> R.string.search_in_spotify
    SearchScope.YTM -> R.string.search_in_ytm
}

/** The search field in the pill. The typed text is read here alone: a letter composes the field, not the bar (search speed plan R10). */
@Composable
internal fun SearchField(s: com.oneuibook.siren.next.browse.SearchState, label: Int, motion: FieldMotion, typing: FieldFocus, dark: Boolean, accent: Color,
                         sent: () -> Unit, modifier: Modifier) {
    val hint = stringResource(R.string.search_hint)
    val name = stringResource(label)
    val style = fieldStyle(ink(dark), 16.sp)
    val empty by remember(s) { computedStateOf { s.text.isEmpty() } }
    val caret by remember(typing, accent) { computedStateOf { SolidColor(if (typing.on) accent else Color.Transparent) } }
    LaunchedEffect(s) { snapshotFlow { s.text }.collect { s.typed() } }
    BasicTextField(s.field, modifier.onFocusChanged { typing.focused = it.isFocused; typing.back() }
        // (keys of a real keyboard after the one on the screen was put away)
        .onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown && it.key != Key.Back) typing.back(); false },
        lineLimits = TextFieldLineLimits.SingleLine, textStyle = style, cursorBrush = caret,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), onKeyboardAction = { s.submit(); sent() },
        decorator = { inner -> FieldLines(name, motion, style, ink2(dark), accent, hint, Color(if (dark) 0x66EBEBF5 else 0x4D3C3C43), { empty }, Modifier.fillMaxSize()) { inner() } })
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
