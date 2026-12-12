package com.oneuibook.siren.next.browse

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.look.frosted
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The window's size in dp (cards are sized for the window, not the page, so the split never resizes them: old 12-02). */
data class Win(val w: Float, val h: Float) {
    /** A Fold's short cover screen (old ScreenClass.shortCover). */
    val cover get() = w < 600f && h / max(1f, w) in 1f..1.75f
    val desktop get() = w >= 840f

    /** Home and explore square cards (old Widgets.squareDp). */
    val squareDp: Int get() {
        val ratio = if (cover) 0.36f else if (desktop) 0.22f else 0.38f
        val cap = if (desktop) 156f else 184f
        return min(h * 0.25f, min(cap, min(w, 760f) * ratio)).toInt()
    }

    /** Recent tiles: 0.4 of a home cover (user 12-01). */
    val recentTileDp: Float get() = squareDp * 0.4f
}

/** The app's window as the shell measured it (null outside the app: the platform's container size is used). */
val LocalWin = androidx.compose.runtime.staticCompositionLocalOf<Win?> { null }

/**
 * The pages making room for the player that opens beside them (the split): they keep the whole window until it is
 * there (b32 item 2), and on the way what would jump at that moment goes to its place with the player, [k] 0 … 1 (the
 * finger's own way when the bar is pulled up), toward the page [toW] dp wide (b42, user "최근재생이 움직이는 애니메이션이
 * 하단바 올라오고 나서 움직이는데 하단바 움직임에 맞춰서" / "계정 프로필 순간이동" / "배경색도 자연스러운 이동").
 */
class SplitMove(val k: () -> Float, val toW: Float) {
    /** A length that is [full] in a page [pageW] wide and [to] beside the player, now. Nothing moves in a page already that narrow. */
    fun at(pageW: Float, full: Float, to: Float): Float = if (pageW <= toW + 1f) full else full + (to - full) * k().coerceIn(0f, 1f)
}
val LocalSplitMove = androidx.compose.runtime.staticCompositionLocalOf<SplitMove?> { null }

/**
 * A page's head (cover, title, buttons) laid out for the width the page is going to have beside the player, on the
 * split's way open (0.0.7 feedback 9, "자연스러운 에셋 이동 애니메이션": an album's, a playlist's and an artist's page
 * kept the whole window's head until the player was there, then jumped to the half page's). From the page's left edge.
 */
fun Modifier.splitWidth(move: SplitMove?): Modifier = if (move == null) this else this.then(Modifier.layout { mm, c ->
    if (!c.hasBoundedWidth) { val p = mm.measure(c); return@layout layout(p.width, p.height) { p.place(0, 0) } }
    val full = c.maxWidth / density
    val px = (move.at(full, full, move.toW) * density).toInt().coerceIn(0, c.maxWidth)
    val p = mm.measure(c.copy(minWidth = px, maxWidth = px))
    layout(c.maxWidth, p.height) { p.place(0, 0) }
})

@Composable
fun rememberWin(): Win {
    LocalWin.current?.let { return it }
    val px = LocalWindowInfo.current.containerSize
    val d = LocalDensity.current.density
    return remember(px, d) { Win(px.width / d, px.height / d) }
}

/** Section title, led by its number in the faint grey while the rows are being trimmed (old Widgets.section + numbered). */
@Composable
fun SectionTitle(text: String, number: Int = 0, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val t: AnnotatedString = buildAnnotatedString {
        if (number > 0) withStyle(SpanStyle(color = look.text3)) { append("$number  ") }
        append(text)
    }
    BasicText(t, modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 14.dp),
        style = Type.section.copy(color = look.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Grey caption under a section (old Widgets.caption). */
@Composable
fun Caption(text: String) {
    val look = LocalLook.current
    BasicText(text, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp), style = Type.caption.copy(color = look.text2))
}

/**
 * A list that could not load: what Spotify said ([failedText]: its wait in minutes, its day's budget, or "couldn't load")
 * and, unless it asked to wait (asked again by itself when the wait ends), a button to try again (0.0.12 feedback D+,
 * "불러오지 못했어요 … 다시 시도 없음"; one look for every page that loads a list).
 */
@Composable
fun LoadFailed(f: Loaded.Failed, retry: () -> Unit) {
    Caption(failedText(androidx.compose.ui.platform.LocalContext.current, f))
    if (f.code != 429 && f.reason != "not_own_playlist") Row(Modifier.fillMaxWidth().testTag(TAG_RETRY), horizontalArrangement = Arrangement.Center) {
        PillButton(BIcon.REPEAT, stringResource(R.string.retry), false, Modifier.height(44.dp)) { retry() }
    }
    // (0.0.14 b63, "Your Top Songs 2026": Spotify's own playlists are read by the web player only when it is signed in)
    if (f.reason == "not_own_playlist") {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var off by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            off = !kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.oneuibook.siren.next.spotify.SpotifyOpen.signedIn() }.getOrDefault(true)
            }
        }
        if (off) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            PillButton(BIcon.PROFILE, stringResource(R.string.open_signin), false, Modifier.height(44.dp)) {
                val act = ctx as? android.app.Activity ?: return@PillButton
                com.oneuibook.siren.next.spotify.SpotifyOpen.signIn(act) { off = false; retry() }
            }
        }
    }
}

internal const val TAG_RETRY = "load_retry"

/**
 * A horizontal row of cards: page margin 20dp at the start, the gap after each card (old Widgets.rail, gap = spacing + 4).
 * [scaled] (only the rails that ask for it: Spotify home's album and playlist rows, the device's albums; 2.8.x, user
 * 12-12 "Cider 스타일 앨범 가변 폭", in place of 2.5.1 A-4's drawn-smaller scale): the cards are laid out narrower the
 * further they sit from the rail's middle ([RailWidth], [RailGeometry]): [cardDp] wide in the middle, [RailWidth.MIN] of
 * it at the sides, cover and titles laid out at that width, following the finger and the fling frame by frame. The
 * list scrolls over even slots as wide as the narrowest card, so its scrolling and flinging are those of a plain row;
 * only each card's own measure and place are redone as it scrolls (no recomposition, the list itself is not re-laid
 * out). With the system's animations off the row stays flat, as before.
 */
@Composable
fun <T> Rail(items: List<T>, cardDp: Dp, gapDp: Int = 8, key: ((T) -> Any)? = null, scaled: Boolean = false, card: @Composable (Int, T) -> Unit) {
    val gap = (gapDp + 4).dp
    val endPad = max(4, PAGE_MARGIN - gapDp - 4).dp
    val state = rememberLazyListState()
    val moving = scaled && rememberAnimationsOn()
    // (the rail's width in px, set as the row is measured, before its cards are: read by each card's measure)
    val viewport = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val d = LocalDensity.current
    val spec = remember(d, cardDp, gapDp, moving, items.size) {
        val full = with(d) { cardDp.roundToPx() }
        RailSpec(items.size, RailWidth.slotPx(full), full, with(d) { gap.roundToPx() }, with(d) { PAGE_MARGIN.dp.roundToPx() }, with(d) { endPad.roundToPx() })
    }
    LazyRow(
        modifier = if (moving) Modifier.fillMaxWidth().layout { m, c ->
            if (c.hasBoundedWidth) viewport.intValue = c.maxWidth
            val p = m.measure(c)
            layout(p.width, p.height) { p.place(0, 0) }
        } else Modifier,
        state = state,
        contentPadding = PaddingValues(start = PAGE_MARGIN.dp, end = endPad),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        itemsIndexed(items, key = key?.let { k -> { _, it -> k(it) } }) { i, it ->
            Box(if (moving) Modifier.railWidth(state, i, spec, viewport) else Modifier.width(cardDp)) { card(i, it) }
        }
    }
}

/** A moving rail's sizes in px that do not change as it scrolls (see [RailGeometry]). */
internal class RailSpec(val count: Int, val slot: Int, val full: Int, val gap: Int, val start: Int, val end: Int) {
    fun at(viewport: Int) = RailGeometry(count, slot, full, gap, start, end, viewport)
}

/**
 * The card at [index] of the moving rail scrolled by [state]: its slot is [RailSpec.slot] wide (what the list lays out
 * and scrolls over); the card in it is measured [RailGeometry.width] wide and placed [RailGeometry.shift] from it,
 * standing in the middle of a height that is the full card's, so the row's height never changes. The scroll position
 * is read in the measure and in the place, so scrolling re-measures and re-places only the cards on screen.
 */
private fun Modifier.railWidth(state: LazyListState, index: Int, spec: RailSpec, viewport: androidx.compose.runtime.MutableIntState): Modifier =
    this then RailWidthElement(state, index, spec, viewport)

private class RailWidthElement(val state: LazyListState, val index: Int, val spec: RailSpec, val viewport: androidx.compose.runtime.MutableIntState) :
    androidx.compose.ui.node.ModifierNodeElement<RailWidthNode>() {
    override fun create() = RailWidthNode(state, index, spec, viewport)
    override fun update(node: RailWidthNode) {
        val changed = node.state !== state || node.index != index || node.spec !== spec || node.viewport !== viewport
        node.state = state; node.index = index; node.spec = spec; node.viewport = viewport
        if (changed) node.invalidateMeasurement()
    }
    override fun equals(other: Any?) = other is RailWidthElement && other.state === state && other.index == index && other.spec === spec && other.viewport === viewport
    override fun hashCode() = ((state.hashCode() * 31 + index) * 31 + spec.hashCode()) * 31 + viewport.hashCode()
}

private class RailWidthNode(var state: LazyListState, var index: Int, var spec: RailSpec, var viewport: androidx.compose.runtime.MutableIntState) :
    Modifier.Node(), androidx.compose.ui.node.LayoutModifierNode {
    /** The scroll and rail width this card was last measured at. */
    private var measuredScroll = Float.NaN
    private var measuredViewport = -1

    private fun scroll(pitch: Int) = (state.firstVisibleItemIndex.toLong() * pitch + state.firstVisibleItemScrollOffset).toFloat()

    override fun androidx.compose.ui.layout.MeasureScope.measure(measurable: androidx.compose.ui.layout.Measurable, constraints: androidx.compose.ui.unit.Constraints): androidx.compose.ui.layout.MeasureResult {
        val vp = viewport.intValue
        val g = spec.at(vp)
        val scroll = scroll(g.pitch)
        measuredScroll = scroll
        measuredViewport = vp
        val peak = g.peak(scroll)
        val slotLeft = g.slotLeft(index, scroll)
        val left = slotLeft + g.shiftAt(index, scroll, peak)
        // (both edges rounded from the exact ones, so neighbours keep the gap to the px)
        val w = ((left + g.widthAt(index, scroll, peak)).roundToInt() - left.roundToInt()).coerceIn(1, spec.full)
        val p = measurable.measure(androidx.compose.ui.unit.Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = constraints.maxHeight))
        // (the cards' covers are square: the card [full] wide is as much taller as it is wider)
        val h = p.height + (spec.full - w)
        return layout(spec.slot, h) {
            // (a card the list measured ahead, prefetched off screen, keeps that measure until it is measured again:
            // read the scroll as it is placed too, and have it measured again when the rail has moved since)
            if (viewport.intValue != measuredViewport || scroll(g.pitch) != measuredScroll) invalidateMeasurement()
            // The card's move from its slot is set on its layer, worked out as the layer is drawn, always from the
            // scroll of now: placed by layout from an older scroll, a card coming in overlapped its neighbour for a
            // frame (RailWidthDragTest). Hit tests and semantics follow the layer's move.
            p.placeWithLayer(0, (h - p.height) / 2) {
                val vpNow = viewport.intValue
                val gNow = if (vpNow == measuredViewport) g else spec.at(vpNow)
                val now = scroll(gNow.pitch)
                val slotNow = gNow.slotLeft(index, now)
                translationX = ((slotNow + gNow.shiftAt(index, now, gNow.peak(now))).roundToInt() - slotNow.roundToInt()).toFloat()
            }
        }
    }
}

/** Whether the system's animations are on (animator duration scale above 0, as PlayerScreen reads it), read once. */
@Composable
internal fun rememberAnimationsOn(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
}

/** Cover with its title and second line on it over a dark fade (user 12-01 "앨범안에 글자넣어"); artists: [ArtistCard]. */
@Composable
fun CoverCard(it: BrowseItem?, sizeDp: Dp, onClick: (() -> Unit)?) {
    val look = LocalLook.current
    if (it != null && it.isArtist) { ArtistCard(it, sizeDp, onClick); return }
    val shape = RoundedCornerShape(16.dp)
    if (it == null) { Box(Modifier.width(sizeDp).aspectRatio(1f).background(look.chip, shape)); return }
    val small = sizeDp < 130.dp
    val shadow = Shadow(Color(0x66000000), Offset(0f, 1.5f), 9f)
    val menu = LocalItemMenu.current
    Box(Modifier.width(sizeDp).aspectRatio(1f).pressable(Press.BUTTON, onClick, onLong = if (it.isTrack && menu != null) ({ menu(it) }) else null).semantics { contentDescription = it.title + if (it.subtitle.isEmpty()) "" else ", " + it.subtitle }) {
        Art(it.image, Modifier.matchParentSize(), shape)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x00000000), 0.333f to Color(0x00000000),
            0.667f to Color(0x59000000), 1f to Color(0xD9000000)), shape).border(0.7.dp, look.coverRim, shape))
        val pad = if (small) 8.dp else 11.dp
        Column(Modifier.align(Alignment.BottomStart).padding(start = pad, end = pad, bottom = pad - 1.dp)) {
            BasicText(it.title, style = TextStyle(fontSize = if (small) 12.sp else 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White,
                letterSpacing = (-0.01).em, shadow = shadow), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (it.subtitle.isNotEmpty()) BasicText(it.subtitle, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 12.sp,
                fontWeight = FontWeight.Medium, color = Color(0xCCFFFFFF), shadow = shadow), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Round artist photo with the name centred under it (old Widgets.squareCard for artists). */
@Composable
fun ArtistCard(it: BrowseItem, sizeDp: Dp, onClick: (() -> Unit)?) {
    val look = LocalLook.current
    Column(Modifier.width(sizeDp).pressable(Press.ROW, onClick)) {
        Art(it.image, Modifier.size(sizeDp), CircleShape, glyph = BIcon.ARTIST)
        BasicText(it.title, Modifier.fillMaxWidth().padding(top = 8.dp), style = Type.cardTitle.copy(color = look.text, textAlign = TextAlign.Center),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (it.subtitle.isNotEmpty()) BasicText(it.subtitle, Modifier.fillMaxWidth().padding(top = 2.dp),
            style = Type.cardSub.copy(color = look.text2, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Square with a two-colour diagonal fade, a faint wave mark and a heavy label (old Widgets.gradientTile: charts). */
@Composable
fun GradientTile(label: String, c1: Color, c2: Color, sizeDp: Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.size(sizeDp).pressable(Press.BUTTON, onClick).background(Brush.linearGradient(listOf(c1, c2)), shape)
        .border(0.8.dp, Color(0x2EFFFFFF), shape)) {
        Icon(BIcon.WAVE, Color(0x24FFFFFF), Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(52.dp), size = 44f)
        BasicText(label, Modifier.align(Alignment.BottomStart).padding(12.dp), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
            color = Color.White, letterSpacing = (-0.015).em), maxLines = 2)
    }
}

/** Song row: picture (or its number), title, artists, the liked ✓, and a trailing ⋯ (old Widgets.trackRow). */
@Composable
fun TrackRow(
    it: BrowseItem, liked: Boolean, onClick: () -> Unit, number: Int = 0, onMore: (() -> Unit)? = null,
    /** A number before the picture (an on-device album in track order, old LocalListPage: 26dp wide, the row 8dp in). */
    lead: String? = null,
) {
    val look = LocalLook.current
    val menu = LocalItemMenu.current
    val more = onMore ?: if ((it.isTrack || it.type == com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK) && menu != null) ({ menu(it) }) else null
    // (12-12 item 2, upstream Prism A1B8: the player's song wears four bars in place of its number, or over its picture,
    // moving while it plays, still while paused; its title in the accent)
    val now = LocalNowPlaying.current
    val active = now?.matches(it) == true
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick, onLong = more).padding(start = if (lead != null) 8.dp else 20.dp, end = if (more != null) 10.dp else 20.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) Box(Modifier.size(26.dp, 44.dp), contentAlignment = Alignment.Center) {
            if (active) PlayingBars(now!!.playing, look.accent, Modifier.size(26.dp, 44.dp))
            else BasicText(lead, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text2))
        }
        if (number > 0) Box(Modifier.size(28.dp, 46.dp), contentAlignment = Alignment.Center) {
            if (active) PlayingBars(now!!.playing, look.accent, Modifier.size(28.dp, 46.dp))
            else BasicText("$number", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
        } else Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Art(it.image, Modifier.size(46.dp), RoundedCornerShape(13.dp), px = 160)
            if (active && lead == null) {
                Box(Modifier.size(46.dp).background(Color(0x73000000), RoundedCornerShape(13.dp)))
                PlayingBars(now!!.playing, Color.White, Modifier.size(46.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
            BasicText(it.title, style = Type.rowTitle.copy(color = if (active) look.accent else look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(it.subtitle, Modifier.padding(top = 3.5.dp), style = Type.rowSub.copy(color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // (user 12-03 "좋아요 한 노래는 탐색창에서도 보이게": the plateau's ✓ in every song list)
        if (liked) Icon(BIcon.CHECK, look.accent, Modifier.size(24.dp).semantics { contentDescription = "liked" }, size = 16f)
        if (more != null) Icon(BIcon.MORE, look.text2, Modifier.size(40.dp).pressable(Press.ICON, more), size = 18f)
    }
}

/** Separator between rows of a card, from the text's start (old: 74dp in, 14dp from the end). */
@Composable
fun RowSeparator(start: Dp = 74.dp, end: Dp = 14.dp) {
    Box(Modifier.fillMaxWidth().padding(start = start, end = end).height(0.5.dp).background(LocalLook.current.separator))
}

/**
 * Songs in card-framed columns of three, a page at a time, with page dots under the title (user 12-01: "페이지 표시",
 * "최대 FIT", "추천곡 스크롤바 … 목록 위로"); as many columns as fit at about the folded page's width (old trackColumns).
 */
@Composable
fun TrackColumns(items: List<BrowseItem>, liked: (BrowseItem) -> Boolean, play: (Int) -> Unit) {
    val look = LocalLook.current
    val back = LocalCardBack.current
    val cols = items.chunked(3)
    val win = rememberWin()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val avail = max(120f, maxWidth.value - PAGE_MARGIN * 2)
        val (per, colW, gap) = TrackGrid.grid(avail, win.w)
        // (b42, user "어차피 위에 스크롤 창 있으니 다음/지난 창 안보이게": a page is what fits, and the pages stand a page
        // margin apart, so at rest the next and the last one are just off the screen; they stood 10dp apart and showed
        // 10dp of themselves at both edges)
        val sheets = cols.chunked(per)
        val pages = max(1, sheets.size)
        val state = rememberLazyListState()
        val pos by remember { derivedStateOf {
            val first = state.layoutInfo.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf 0f
            first.index + (-first.offset).toFloat() / max(1, first.size)
        } }
        Column {
            if (pages > 1) PageDots(pages, pos, look)
            LazyRow(state = state, contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(PAGE_MARGIN.dp),
                flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start), modifier = Modifier.testTag(TAG_TRACK_PAGES)) {
                itemsIndexed(sheets) { si, sheet ->
                    Row(Modifier.width(avail.dp), horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                        sheet.forEachIndexed { k, col ->
                            val ci = si * per + k
                            val shape = RoundedCornerShape(22.dp)
                            // (2.5.1 A-2, design C: on home the card is the bottom bar's frosted glass, its rim the glass's;
                            // same corners and size; elsewhere as it was)
                            val face = if (back != null) Modifier.frosted(back, shape, look.dark, shadow = 0f)
                                else Modifier.background(look.card, shape).border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape)
                            Column(Modifier.width(colW.dp).testTag(TAG_TRACK_COL).then(face)
                                .padding(vertical = 4.dp)) {
                                col.forEachIndexed { r, it ->
                                    if (r > 0) RowSeparator()
                                    TrackRow(it, liked(it), { play(ci * 3 + r) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal const val TAG_TRACK_PAGES = "track_pages"
internal const val TAG_TRACK_COL = "track_col"

/** [TrackColumns]' columns: how many to a page, their width and the gap between them (dp). */
object TrackGrid {
    const val GAP = 10f
    /** A column at about the folded page's width (old trackColumns). */
    const val BASE = 369f - PAGE_MARGIN * 2
    /** Half a wide window's page wider than this (a tablet's) keeps the plain rule. */
    const val HALF_MAX = 480f

    data class Grid(val per: Int, val colW: Float, val gap: Float)

    private fun plain(avail: Float): Grid {
        val per = max(1, ((avail + GAP) / (BASE + GAP)).toInt())
        return Grid(per, (avail - (per - 1) * GAP) / per, GAP)
    }

    /**
     * The columns in a page [avail] wide (between its margins) in a window [winW] wide. On a wide window the columns are
     * as wide as in the half page beside the player (a foldable's 5:5 split), as many as fit, the room left between
     * them, so opening or expanding the player only moves the cards (0.0.9 feedback 4, "최근 들은 곡 카드 크기 바뀜":
     * 477 ↔ 501 px on the 폴드 울트라; the recent tiles' rule, [RecentTiles.grid]).
     */
    fun grid(avail: Float, winW: Float): Grid {
        if (winW < com.oneuibook.siren.next.layout.WindowKind.WIDE_MIN_W) return plain(avail)
        val half = (winW - com.oneuibook.siren.next.layout.SplitShare.BAND) / 2f - PAGE_MARGIN * 2
        val col = plain(half).colW
        if (col > HALF_MAX || col > avail) return plain(avail)
        val per = max(1, ((avail + GAP) / (col + GAP)).toInt())
        return Grid(per, col, if (per > 1) (avail - per * col) / (per - 1) else GAP)
    }
}

@Composable
private fun PageDots(count: Int, pos: Float, look: Look) {
    Canvas(Modifier.fillMaxWidth().height(18.dp).padding(bottom = 0.dp)) {
        val d = 6.dp.toPx(); val gap = 6.dp.toPx(); val longW = 16.dp.toPx()
        var x = PAGE_MARGIN.dp.toPx()
        val cy = size.height / 2f
        for (i in 0 until count) {
            val k = max(0f, 1f - abs(pos - i))
            val w = d + (longW - d) * k
            drawRoundRect(if (k > 0.5f) look.accent else if (look.dark) Color(0x40FFFFFF) else Color(0x33000000),
                Offset(x, cy - d / 2f), Size(w, d), CornerRadius(d / 2f))
            x += w + gap
        }
    }
    Spacer(Modifier.height(4.dp))
}

/** Centred card with an icon in an accent circle, a message and an optional button (sign-in prompts, errors). */
@Composable
fun MessageCard(icon: BIcon, message: String, button: String? = null, onClick: (() -> Unit)? = null) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.TopCenter) {
        val shape = RoundedCornerShape(26.dp)
        Column(Modifier.widthIn(max = 300.dp).padding(horizontal = 32.dp).background(look.card, shape).border(0.75.dp, look.cardRim, shape)
            .padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(52.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, look.accent, Modifier.size(28.dp), size = 26f)
            }
            BasicText(message, Modifier.padding(top = 14.dp), style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = look.text,
                textAlign = TextAlign.Center, lineHeight = 21.sp))
            if (button != null && onClick != null) Box(Modifier.padding(top = 16.dp).height(42.dp).pressable(Press.BUTTON, onClick)
                .background(look.accent, SquircleShape).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                BasicText(button, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
            }
        }
    }
}

/** A turning arc while a list loads (old Spinner), [heightDp] tall. */
@Composable
fun Spinner(heightDp: Int = 120) {
    val look = LocalLook.current
    val t = rememberInfiniteTransition(label = "spin")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "spin")
    Box(Modifier.fillMaxWidth().height(heightDp.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(26.dp)) {
            drawArc(look.text3, a, 270f, false, style = Stroke(2.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/** A grouped card (One UI list group): rows inside, 26dp corners (old Ui.cardRadius). */
@Composable
fun CardGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(26.dp)
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp).background(look.card, shape).padding(vertical = 6.dp)) { content() }
}

/** A One UI group: optional grey header, then a card of rows (old Widgets.Group). */
@Composable
fun Group(header: String?, content: @Composable () -> Unit) {
    val look = LocalLook.current
    if (header != null) BasicText(header, Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 26.dp, bottom = 10.dp),
        style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
    else Spacer(Modifier.height(20.dp))
    val shape = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).background(look.card, shape)
        .border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape).padding(vertical = 4.dp)) { content() }
}

/**
 * A group row: a coloured circle with a white icon (One UI settings, user 12-01 "항목별 색 원 + 흰 아이콘"), the title,
 * a value under it in the accent (clickable rows) or at the right, and [trailing] (a switch, a check).
 */
@Composable
fun GroupRow(title: String, icon: BIcon? = null, value: String? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(start = 20.dp, end = 18.dp, top = 6.dp, bottom = 6.dp).heightIn60(),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Box(Modifier.padding(end = 12.dp).size(34.dp).background(settingsColor(icon, look.accent), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, Color.White, Modifier.size(20.dp), size = 18f)
        }
        val titleStyle = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text)
        if (value != null && onClick != null && trailing == null) Column(Modifier.weight(1f)) {
            BasicText(title, style = titleStyle)
            BasicText(value, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 14.sp, color = look.accent))
        } else {
            BasicText(title, Modifier.weight(1f), style = titleStyle)
            if (value != null) BasicText(value, Modifier.padding(start = 8.dp).widthIn(max = 180.dp), style = TextStyle(fontSize = 15.sp, color = look.text2),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

private fun Modifier.heightIn60() = this.then(Modifier.defaultMinSize(minHeight = 48.dp))

/** Hairline between rows without icons (22dp in on both sides). */
@Composable
fun GroupSeparator() { RowSeparator(22.dp, 22.dp) }

/** Play / shuffle buttons under a header: accent-filled and chip-coloured (old DetailPage.pillButton). */
@Composable
fun PillButton(icon: BIcon, label: String, accent: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    val fg = if (accent) Color.White else look.accent
    Row(modifier.pressable(Press.BUTTON, onClick).background(if (accent) look.accent else look.chip, SquircleShape),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, fg, Modifier.size(20.dp), size = 17f)
        BasicText(label, Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = fg))
    }
}

/** A chip: accent-filled when picked (old Widgets.chipBg + discography chips). */
@Composable
fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    BasicText(label, Modifier.pressable(Press.BUTTON, onClick).background(if (on) look.accent else look.chip, SquircleShape)
        .then(if (on) Modifier else Modifier.border(0.8.dp, if (look.dark) Color(0x29FFFFFF) else Color(0x1A000000), SquircleShape))
        .padding(horizontal = 14.dp, vertical = 8.dp), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = if (on) Color.White else look.text))
}

/** The accent "Show all  N" line under a list. */
@Composable
fun ShowAll(text: String, onClick: () -> Unit) {
    val look = LocalLook.current
    BasicText(text, Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(horizontal = 22.dp, vertical = 12.dp),
        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
}


