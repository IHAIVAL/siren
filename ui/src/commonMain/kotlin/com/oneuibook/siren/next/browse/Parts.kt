package com.oneuibook.siren.next.browse

import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.overscroll
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmFallback
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.look.frosted
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The window's size in dp (cards are sized for the window, not the page, so the split never resizes them: old 12-02). */
data class Win(val w: Float, val h: Float,
               /** An album's page stands in two columns in a window on its side ([com.oneuibook.siren.next.layout.WindowSpec.sideForms]). */
               val sides: Boolean = false,
               /** A tablet's window with the library's column: the player is never beside its pages ([com.oneuibook.siren.next.layout.WindowKind.TABLET_WIDE]; not a foldable's, which has a split as it is turned). */
               val tablet: Boolean = false) {
    /** A Fold's short cover screen (old ScreenClass.shortCover). */
    val cover get() = w < 600f && h / max(1f, w) in 1f..1.75f
    val desktop get() = w >= 840f

    /** Home and explore square cards (old Widgets.squareDp). */
    val squareDp: Int get() {
        val ratio = if (cover) 0.36f else if (desktop) 0.22f else 0.38f
        val cap = if (desktop) 156f else 184f
        return min(h * 0.25f, min(cap, min(w, 760f) * ratio)).toInt()
    }

    /**
     * A rail's square card in a page [pageW] dp wide: [squareDp]'s rule on the page's width where the page is narrower
     * than the window (the pages beside the player in a split), so the half page shows about as many cards as the cover
     * screen does (b105 item 7, user "스플릿뷰시 앨범 사이즈가 커버화면보다 커서 보이는 정보가 너무 적음": 184dp cards in
     * the 폴드 울트라's ~350dp half, two at a time, against the cover screen's 140dp). The whole window: [squareDp].
     */
    fun railDp(pageW: Float): Int {
        if (pageW <= 0f || pageW >= w - 1f) return squareDp
        val ratio = if (desktop) 0.22f else 0.38f
        val cap = if (desktop) 156f else 184f
        return minOf(squareDp, min(h * 0.25f, min(cap, min(pageW, 760f) * ratio)).toInt())
    }

    /** Recent tiles: 0.4 of a home cover (user 12-01). */
    val recentTileDp: Float get() = squareDp * 0.4f
}

/** The app's window as the shell measured it (null outside the app: the platform's container size is used). */
val LocalWin = androidx.compose.runtime.staticCompositionLocalOf<Win?> { null }

/**
 * The pages making room for the player that opens beside them (the split): they keep the whole window until it is
 * there (b32 item 2), and on the way what would jump at that moment goes to its place with the player, [k] 0 … 1 (the
 * finger's own way when the bar is pulled up), toward the page [toW] dp wide, a width it rests at ([rest]) (b42, user "최근재생이 움직이는 애니메이션이
 * 하단바 올라오고 나서 움직이는데 하단바 움직임에 맞춰서" / "계정 프로필 순간이동" / "배경색도 자연스러운 이동").
 */
class SplitMove(val k: () -> Float, val toW: Float,
                /** The page's widths with the handle between it and the player on a line, the widest first ([SplitShare.pageWidths]); empty: there are no lines. */
                val lines: List<Float> = emptyList(),
                /** The page's width beside the player on this frame, its handle between two lines too: to be read where things are laid out. */
                val now: () -> Float = { toW },
                /** The pages' area there, over which a page's background goes: the page and the library's column beside it ([com.oneuibook.siren.next.ui.ColumnWay]). */
                val area: Float = toW,
                /** The rails' cards are made for each size on the way ([rememberRailDp]); else they have the wide page's until it is over, and the page is not composed for it. */
                val cards: Boolean = true) {
    /** A length that is [full] in a page [pageW] wide and [to] beside the player, now. Nothing moves in a page already that narrow. */
    fun at(pageW: Float, full: Float, to: Float): Float = if (pageW <= toW + 1f) full else full + (to - full) * k().coerceIn(0f, 1f)
    /** How wide the background of a page is now whose area is [full]. */
    fun areaAt(full: Float): Float = if (full <= area + 1f) full else full + (area - full) * k().coerceIn(0f, 1f)

    companion object {
        /** The handle is off a line from this on, dp (0.5 until 12-27: the page turns on half the way now, twice as fast for the handle's). */
        const val LINE_OFF = 0.25f

        /**
         * The [toW] of a page [now] dp wide beside the player: its line's, and between two lines the widest one's, so that a page
         * on its way from line to line has nothing to go to, whichever way it goes. It turns once or twice on the way; the
         * width of each frame was another [SplitMove] for the whole page (docs/STUTTER_ROUND5_PLAN.md W4). [page]: how wide the
         * page is in an area so wide, where something stands beside it.
         */
        fun rest(now: Float, lines: List<Float>, page: (Float) -> Float = { it }): Float =
            if (now <= 0f || lines.isEmpty()) now else lines.firstOrNull { kotlin.math.abs(page(it) - page(now)) < LINE_OFF } ?: maxOf(now, lines.max())
    }
}
/** Not a static one, as [LocalPageW]: it turns on the way from line to line. */
val LocalSplitMove = androidx.compose.runtime.compositionLocalOf<SplitMove?> { null }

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

/** The browse pages' width in dp as the shell lays them out (narrower than the window beside the player); 0: unknown. Not a static one: beside
 * the player it is another on every frame as the lyrics take the handle along, and only what reads it is composed for it
 * (docs/STUTTER_ROUND5_PLAN.md W4). */
val LocalPageW = androidx.compose.runtime.compositionLocalOf { 0f }

/**
 * [LocalPageW] as [byPageW] watches it, from the shell itself: known before the pages are measured, so the rows of a list too are
 * composed for it on the frame it is so. Null where only that one is given; whoever gives pages within the pages another width
 * takes it away.
 */
val LocalPageWNow = androidx.compose.runtime.staticCompositionLocalOf<(() -> Float)?> { null }

/** What [of] makes of the pages' width (0: unknown). Whoever asks is composed again only as that is another, not with every width on a way. */
@Composable
fun <T> byPageW(of: (Float) -> T): T {
    val now = LocalPageWNow.current ?: return of(LocalPageW.current)
    return remember(now, of) { androidx.compose.runtime.computedStateOf { of(now()) } }.value
}

/**
 * The square card of the rails ([Win.railDp]) for the pages' width now. On the split's way it goes from the whole
 * window's size to the half page's with the player, as the recent tiles do ([SplitMove]), so no card steps when the
 * page narrows or widens; it is read again only when it changes by a whole dp.
 */
@Composable
fun rememberRailDp(): Dp {
    val win = rememberWin()
    val move = LocalSplitMove.current
    val least = LocalPageHead.current.cards
    return byPageW { pageW ->
        val full = win.railDp(pageW).coerceAtLeast(least)
        val to = move?.takeIf { it.cards }?.let { win.railDp(minOf(pageW.takeIf { p -> p > 0f } ?: win.w, it.toW)).coerceAtLeast(least) } ?: full
        if (move == null || to == full) full else move.at(if (pageW > 0f) pageW else win.w, full.toFloat(), to.toFloat()).roundToInt()
    }.dp
}

@Composable
fun rememberWin(): Win {
    LocalWin.current?.let { return it }
    val px = LocalWindowInfo.current.containerSize
    val d = LocalDensity.current.density
    return remember(px, d) { Win(px.width / d, px.height / d) }
}

/** Section title, led by its number in the faint grey while the rows are being trimmed (old Widgets.section + numbered). */
@Composable
fun SectionTitle(text: String, number: Int = 0, modifier: Modifier = Modifier, /** The one source the row is from (the unified home). */ mark: Source? = null) {
    val look = LocalLook.current
    val t: AnnotatedString = buildAnnotatedString {
        if (number > 0) withStyle(SpanStyle(color = look.text3)) { append("$number  ") }
        append(text)
    }
    val at = modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 14.dp)
    val style = Type.section.copy(color = look.text)
    if (mark == null) { BasicText(t, at, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis); return }
    Row(at, verticalAlignment = Alignment.CenterVertically) {
        BasicText(t, Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.padding(start = 8.dp)) { SourceMarks(listOf(mark), 17.dp) }
    }
}

/** Where a page's cover and columns begin and end when its songs stand in a table ([TablePage]): what lies between them stands there too. */
internal val LocalPageEdge = compositionLocalOf<Dp?> { null }

/** Grey caption under a section (old Widgets.caption). */
@Composable
fun Caption(text: String) {
    val look = LocalLook.current
    val edge = LocalPageEdge.current ?: 24.dp
    BasicText(text, Modifier.fillMaxWidth().padding(start = edge, end = edge, top = 8.dp, bottom = 12.dp), style = Type.caption.copy(color = look.text2))
}

/**
 * A list that could not load: what Spotify said ([failedText]: its wait in minutes, its day's budget, or "couldn't load")
 * and, unless it asked to wait (asked again by itself when the wait ends), a button to try again (0.0.12 feedback D+,
 * "불러오지 못했어요 … 다시 시도 없음"; one look for every page that loads a list). A column of its own: in an album's page,
 * whose rows stand in a box, the button lay on the words (12-27).
 */
@Composable
fun LoadFailed(f: Loaded.Failed, retry: () -> Unit) = Column(Modifier.fillMaxWidth()) {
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
 * [scaled] (only the rails that ask for it: Spotify home's album and playlist rows, the device's albums and, user 12-24
 * "앨범 스크롤할때 늘어나는 그게 없음", the unified home's rows of covers; since 12-25 those of YouTube Music's home and an
 * artist's releases too), with the system's animations on: the cards fold in at the rail's right edge as Cider's
 * shelves do (user 12-13, measured from the user's Cider recording, [RailGeometry]): every card [cardDp] wide, except
 * near the right edge, where a card is laid out narrower the closer its left edge comes to it, at its full height (the
 * cover cropped, not squeezed), and the cards after it close up behind it with the same gap. See [FoldingRail].
 * Let go, every rail comes to rest with a card on the page margin, or at its end ([RailSnap]).
 */
@Composable
fun <T> Rail(items: List<T>, cardDp: Dp, gapDp: Int = 8, key: ((T) -> Any)? = null, scaled: Boolean = false, card: @Composable (Int, T) -> Unit) {
    val gap = (gapDp + 4).dp
    val endPad = max(4, PAGE_MARGIN - gapDp - 4).dp
    if (scaled && rememberAnimationsOn()) { FoldingRail(items, cardDp, gap, endPad, key, card); return }
    val state = rememberLazyListState()
    val pitch = with(LocalDensity.current) { cardDp.roundToPx() + gap.roundToPx() }
    val place = remember(state, pitch) {
        object : RailPlace {
            override val pitch = pitch
            override val scroll get() = (state.firstVisibleItemIndex * pitch + state.firstVisibleItemScrollOffset).toFloat()
            override val max get() = state.layoutInfo.let { i ->
                (i.beforeContentPadding + i.totalItemsCount * pitch - i.mainAxisItemSpacing + i.afterContentPadding - i.viewportSize.width).coerceAtLeast(0).toFloat()
            }
        }
    }
    val fling = rememberRailFling(place)
    val keys = if (Keys.here) remember(place) { RailKeys(place, state) } else null
    keys?.holds(items.size) { state.layoutInfo.let { i -> (i.viewportSize.width - i.beforeContentPadding + i.mainAxisItemSpacing) / pitch } }
    LazyRow(
        (keys?.rail() ?: Modifier).mouseRail(state, fling), state, flingBehavior = fling,
        contentPadding = PaddingValues(start = PAGE_MARGIN.dp, end = endPad),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        itemsIndexed(items, key = key?.let { k -> { _, it -> k(it) } }) { i, it ->
            Box((keys?.card(i) ?: Modifier).width(cardDp)) { card(i, it) }
        }
    }
}

/** Where a rail stands: its scroll (px, 0 with the first card on the page margin), how far it goes, and from card to card. */
internal interface RailPlace {
    val scroll: Float
    val max: Float
    val pitch: Int
}

/**
 * A rail's fling ([RailSnap]): the platform's own, aimed a card short of where it would run out, then a spring to the next
 * stop. (Not the list's own snapping: at the rail's end that goes back to the nearest card, the last one cut off. What is
 * left of the speed there goes on to the overscroll, as it did.)
 */
@Composable
private fun rememberRailFling(place: RailPlace): androidx.compose.foundation.gestures.TargetedFlingBehavior {
    val decay = androidx.compose.animation.rememberSplineBasedDecay<Float>()
    val fling = with(LocalDensity.current) { RailSnap.FLING_DP.dp.toPx() }
    return remember(place, decay, fling) {
        var left = 0f
        val stops = object : androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider {
            override fun calculateApproachOffset(velocity: Float, decayOffset: Float) = RailSnap.approach(decayOffset, place.pitch)
            override fun calculateSnapOffset(velocity: Float): Float {
                val at = place.scroll
                left = if (velocity > 0f && at >= place.max || velocity < 0f && at <= 0f) velocity else 0f
                return RailSnap.target(at, velocity, place.pitch, place.max, fling) - at
            }
        }
        val snap = androidx.compose.foundation.gestures.snapping.snapFlingBehavior(stops, decay,
            androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = RailSnap.STIFFNESS, visibilityThreshold = 0.5f))
        object : androidx.compose.foundation.gestures.TargetedFlingBehavior {
            override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(initialVelocity: Float, onRemainingDistanceUpdated: (Float) -> Unit): Float {
                left = 0f
                val rest = with(snap) { performFling(initialVelocity, onRemainingDistanceUpdated) }
                return if (left != 0f) left else rest
            }
        }
    }
}

/**
 * A folding rail's place. How far it goes and its pitch are set as it is measured (its width is known only then); its scroll
 * is kept in cards ([at]), so a card on the margin stays there when the cards get another size (a fold, the split).
 */
private class RailRange(val at: androidx.compose.runtime.MutableFloatState) : RailPlace {
    override var max = 0f
    override var pitch = 1
    override val scroll get() = (at.floatValue * pitch).coerceIn(0f, max)
}

/**
 * The folding rail: one layout that reads the scroll position once per frame and from it works out every card's left
 * edge and width together ([RailGeometry.layout]), then measures each card at that width and places it there. Width and
 * place always come from the same scroll value in the same pass, so no card can be measured for one frame and placed
 * for another (2.8.x's first try measured in the cards' own nodes from the list's state and let cards overlap by a
 * frame's scrolling in a fast fling on the device, user 12-13 recording). Only the cards on screen are composed. The
 * scrolling (drag, overscroll) is the platform's: Modifier.scrollable, as LazyRow's; its fling is every rail's ([RailSnap]).
 */
@Composable
private fun <T> FoldingRail(items: List<T>, cardDp: Dp, gap: Dp, endPad: Dp, key: ((T) -> Any)?, card: @Composable (Int, T) -> Unit) {
    val at = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val range = remember(at) { RailRange(at) }
    val scrollState = androidx.compose.foundation.gestures.rememberScrollableState { delta ->
        val was = range.scroll
        val now = (was + delta).coerceIn(0f, range.max)
        at.floatValue = now / range.pitch
        now - was
    }
    val fling = rememberRailFling(range)
    val overscroll = androidx.compose.foundation.rememberOverscrollEffect()
    val slots = remember { androidx.compose.ui.layout.SubcomposeLayoutState(androidx.compose.ui.layout.SubcomposeSlotReusePolicy(4)) }
    val keys = if (Keys.here) remember(range) { RailKeys(range, scrollState) } else null
    val latest = androidx.compose.runtime.rememberUpdatedState(items)
    val latestCard = androidx.compose.runtime.rememberUpdatedState(card)
    androidx.compose.ui.layout.SubcomposeLayout(slots,
        Modifier.fillMaxWidth()
            .semantics { horizontalScrollAxisRange = androidx.compose.ui.semantics.ScrollAxisRange({ range.scroll }, { range.max }) }
            .clipToBounds()
            .overscroll(overscroll)
            .then(keys?.rail() ?: Modifier).mouseRail(scrollState, fling)
            // (as horizontalScroll does left to right: a finger moving left scrolls on)
            .scrollable(scrollState, Orientation.Horizontal, overscrollEffect = overscroll, reverseDirection = true, flingBehavior = fling)
    ) { c ->
        val list = latest.value
        val full = cardDp.roundToPx()
        val g = RailGeometry(list.size, full, gap.roundToPx(), PAGE_MARGIN.dp.roundToPx(), endPad.roundToPx(),
            if (c.hasBoundedWidth) c.maxWidth else full)
        range.max = g.maxScroll.toFloat()
        range.pitch = g.pitch
        ((g.viewport - PAGE_MARGIN.dp.roundToPx() + gap.roundToPx()) / g.pitch).let { fit -> keys?.holds(list.size) { fit } }
        val s = range.scroll
        val cards = g.layout(s)
        val placed = ArrayList<Pair<Int, androidx.compose.ui.layout.Placeable>>(cards.size)
        var h = 0
        for (k in cards.indices) {
            val (i, left, w) = cards[k]
            val item = list[i]
            val id: Any = key?.invoke(item) ?: i
            // (b105 item 6, user "글자를 실시간으로 줄여서 어색해짐": a folding card's words keep the full card's layout and
            // are cut at its narrowed edge, [keepRailText]; only the cover crops)
            val m = subcompose(id) {
                androidx.compose.runtime.CompositionLocalProvider(LocalRailCard provides cardDp) {
                    Box(keys?.card(i) ?: Modifier, propagateMinConstraints = true) { latestCard.value(i, item) }
                }
            }
            for (one in m) {
                val p = one.measure(androidx.compose.ui.unit.Constraints.fixedWidth(w).copy(maxHeight = c.maxHeight))
                h = maxOf(h, p.height)
                placed += left to p
            }
        }
        layout(g.viewport, h) { for ((left, p) in placed) p.place(left, 0) }
    }
}

/** In a folding rail: the card's full width (its words are laid out for it while the card narrows); null elsewhere. */
internal val LocalRailCard = androidx.compose.runtime.staticCompositionLocalOf<Dp?> { null }

/**
 * Words on a rail card laid out for the card's full width [full] (less [inset], its padding) whatever width the folding
 * rail gives the card now, from the card's left edge, so they never wrap again or move their "…" as it narrows: the card
 * clips them at its edge ([clipRailCard]). Unchanged outside a folding rail (b105 item 6).
 */
internal fun Modifier.keepRailText(full: Dp?, inset: Dp = 0.dp): Modifier = if (full == null) this else this.then(Modifier.layout { mm, c ->
    val want = (full - inset).roundToPx().coerceAtLeast(0)
    if (!c.hasBoundedWidth || want <= c.maxWidth) { val p = mm.measure(c); return@layout layout(p.width, p.height) { p.placeRelative(0, 0) } }
    val p = mm.measure(c.copy(minWidth = 0, maxWidth = want))
    layout(minOf(p.width, c.maxWidth), p.height) { p.placeRelative(0, 0) }
})

/** A rail card cut to its own [shape] while a folding rail narrows it (its words run on past the edge, [keepRailText]). */
internal fun Modifier.clipRailCard(full: Dp?, shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (full == null) this else this.clip(shape)

/** Whether the system's animations are on (animator duration scale above 0, as PlayerScreen reads it): read once on the phone, followed on the PC. */
@Composable
internal fun rememberAnimationsOn(): Boolean {
    val ctx = LocalContext.current
    val on by remember(ctx) { computedStateOf { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f } }
    return on
}

/** [CoverCard]'s corners. */
internal val COVER_CARD_ROUND = 16.dp

/** Cover with its title and second line on it over a dark fade (user 12-01 "앨범안에 글자넣어"); artists: [ArtistCard]. */
@Composable
fun CoverCard(it: BrowseItem?, sizeDp: Dp, onClick: (() -> Unit)?) = CoverCard(it, sizeDp, null, null, onClick)

/** [whole]: the tile this card is part of, with what stands on it (a source's mark); null: the card is a tile of its own. [art]: in place of its picture. */
@Composable
internal fun CoverCard(it: BrowseItem?, sizeDp: Dp, whole: Tile?, art: (@Composable () -> Unit)?, onClick: (() -> Unit)?) {
    val look = LocalLook.current
    if (it != null && it.isArtist) { ArtistCard(it, sizeDp, onClick); return }
    val shape = RoundedCornerShape(COVER_CARD_ROUND)
    if (it == null) { Box(Modifier.size(sizeDp).background(look.chip, shape)); return }
    val small = sizeDp < 130.dp
    val shadow = Shadow(Color(0x66000000), Offset(0f, 1.5f), 9f)
    val fold = LocalRailCard.current
    val own = if (whole == null) rememberTile(it, COVER_CARD_ROUND) else null
    val line = cardLine(it)
    Box(Modifier.size(sizeDp).pressable(Press.BUTTON, (whole ?: own).tap(onClick), onLong = cardMenu(it)).tile(own).clipRailCard(fold, shape).semantics { contentDescription = it.title + if (line.isEmpty()) "" else ", " + line }) {
        if (art != null) art() else Art(it.image, Modifier.matchParentSize(), shape)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x00000000), 0.333f to Color(0x00000000),
            0.667f to Color(0x59000000), 1f to Color(0xD9000000)), shape).border(0.7.dp, look.coverRim, shape))
        val pad = if (small) 8.dp else 11.dp
        Column(Modifier.align(Alignment.BottomStart).padding(start = pad, end = pad, bottom = pad - 1.dp).keepRailText(fold, pad * 2)) {
            BasicText(it.title, style = TextStyle(fontSize = if (small) 12.sp else 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White,
                letterSpacing = (-0.01).em, shadow = shadow), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) BasicText(line, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 12.sp,
                fontWeight = FontWeight.Medium, color = Color(0xCCFFFFFF), shadow = shadow), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Round artist photo with the name centred under it (old Widgets.squareCard for artists). */
@Composable
fun ArtistCard(it: BrowseItem, sizeDp: Dp, onClick: (() -> Unit)?) {
    val look = LocalLook.current
    val tile = rememberTile(it, 0.dp, circle = true)
    Column(Modifier.width(sizeDp).pressable(Press.ROW, tile.tap(onClick), onLong = cardMenu(it))) {
        Art(it.image, Modifier.size(sizeDp).tile(tile), CircleShape, glyph = BIcon.ARTIST)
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

const val TAG_AHEAD_YTM = "ahead_ytm"
const val TAG_AHEAD_CANT = "ahead_cant"

/**
 * What a Spotify song's row says before it is played (2.8.2, user 12-13 "그럼 재생 안되는 곡좀 미리 표기해주라니까",
 * "풀백 작동도 미리 표기"): read again whenever a lookup ends; a song Spotify can't play is looked up once it is shown.
 */
@Composable
fun aheadOf(uri: String): YtmFallback.Ahead {
    if (!uri.startsWith("spotify:track:")) return YtmFallback.Ahead.PLAYS
    val v = YtmFallback.changes.collectAsState().value
    val ctx = LocalContext.current
    val a = remember(uri, v) { YtmFallback.ahead(uri, YtmFallback.on(ctx.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)), android.os.SystemClock.elapsedRealtime()) }
    if (a == YtmFallback.Ahead.LOOKING) PageEffect(uri) { YtmFallback.wanted(uri)?.let { w -> YtmFallback.finder?.invoke(w) } }
    return a
}

/** How faint a row is drawn for [a]: a song nothing will play, or not known yet to play from YouTube Music. */
fun aheadAlpha(a: YtmFallback.Ahead): Float = if (a == YtmFallback.Ahead.CANT || a == YtmFallback.Ahead.LOOKING) 0.38f else 1f

/** Whether a song that is not on this device (its [id], "local:net.…") can't be played now: its server or the user's other device isn't there and it isn't kept here. */
@Composable
fun isAway(id: String): Boolean {
    val song = LocalSong.farSong(id) ?: return false
    val net = com.oneuibook.siren.next.settings.netMusic() ?: return false
    val down by net.reach.down.collectAsState()
    val kept by net.cache.changes.collectAsState()
    val lenders by net.lenders.collectAsState()
    // (a song of a queue handed over here may be of a server that is added only later)
    val servers = net.status.collectAsState()
    val known by remember(song) { computedStateOf { song.substringBefore('.') in servers.value } }
    return remember(id, down, kept, lenders, known) { !net.playable(song) }
}

const val TAG_NET = "net_song"
const val TAG_NET_KEPT = "net_song_kept"
const val TAG_LENT = "lent_song"

/**
 * The mark of a song that is not on this device ([id], "local:net.…"; plan 10): of a music server's a disk, or an arrow down
 * once it stays on the phone; of the user's other device, a device.
 */
@Composable
fun NetMark(id: String) {
    if (LocalSong.lender(id) != null) {
        val there = stringResource(R.string.lent_song)
        Icon(BIcon.DEVICE, LocalLook.current.text3, Modifier.size(20.dp).testTag(TAG_LENT).semantics { contentDescription = there }, size = 14f)
        return
    }
    val song = LocalSong.serverSong(id) ?: return
    val net = com.oneuibook.siren.next.settings.netMusic() ?: return
    val st by net.keep.state.collectAsState()
    val kept = remember(id, st) { net.keep.has(song) }
    val say = stringResource(if (kept) R.string.net_kept else R.string.net_title)
    Icon(if (kept) BIcon.DOWNLOAD else BIcon.STORAGE, LocalLook.current.text3,
        Modifier.size(20.dp).testTag(if (kept) TAG_NET_KEPT else TAG_NET).semantics { contentDescription = say }, size = 14f)
}

/** The row's mark for [a]: YouTube Music's logo for a song 폴백 모드 will play, "재생 불가" for one nothing will. */
@Composable
fun AheadMark(a: YtmFallback.Ahead, color: Color) {
    when (a) {
        YtmFallback.Ahead.STAND_IN -> {
            val say = stringResource(R.string.ahead_plays_ytm)
            SourceBadge(Source.YTM, Modifier.padding(end = 6.dp).size(20.dp).testTag(TAG_AHEAD_YTM).semantics { contentDescription = say })
        }
        YtmFallback.Ahead.CANT -> BasicText(stringResource(R.string.ahead_cant_play), Modifier.padding(end = 6.dp).testTag(TAG_AHEAD_CANT),
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color), maxLines = 1)
        else -> {}
    }
}

/** Song row: picture (or its number), title, artists, the liked ✓, and a trailing ⋯ (old Widgets.trackRow). */
@Composable
fun TrackRow(
    it: BrowseItem, liked: Boolean, onClick: () -> Unit, number: Int = 0, onMore: (() -> Unit)? = null,
    /** A number before the picture (an on-device album in track order, old LocalListPage: 26dp wide, the row 8dp in). */
    lead: String? = null,
    /** The search page: whose the song is ([RowLine]), its line in other words, and the top result's larger row. */
    marks: List<Source> = emptyList(), line: String = it.subtitle, big: Boolean = false,
    /** The same song where a tap plays it, when that is another source's than the one the row came from (the search page, S3). */
    plays: BrowseItem = it,
    /** What it says of the song besides, where its page is wide enough ([songCols]). */
    cols: SongCols = SongCols.NONE,
    /** The page's songs are edited: its box and handle ([SongEdit]). */
    edit: RowEdit? = null,
) {
    val look = LocalLook.current
    val menu = LocalItemMenu.current
    // (user 12-13 "공용플리 직접 곡추가": songs picked for a shared playlist; a song row, of any source, checks instead of playing)
    val pick = LocalSongPick.current
    val entry = if (pick != null) remember(it) { com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(it) } else null
    if (pick != null && entry != null) { PickRow(it, liked, pick, entry, number, lead, marks, line); return }
    // (b106: a YouTube Music song's row has its menu too, wherever it is listed)
    val more = onMore ?: if ((plays.isTrack || plays.type == com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK || ItemMenu.isYtmSong(plays)) && menu != null) ({ menu(plays) }) else null
    // (12-12 item 2, upstream Prism A1B8: the player's song wears four bars in place of its number, or over its picture,
    // moving while it plays, still while paused; its title in the accent)
    val now = LocalNowPlaying.current
    val active = now?.matches(it) == true || (plays !== it && now?.matches(plays) == true)
    val ahead = if (plays.isTrack) aheadOf(plays.uri) else YtmFallback.Ahead.PLAYS
    // (plan 4: a server's song dims while its server isn't there)
    val faint = if (!active && isAway(plays.id)) aheadAlpha(YtmFallback.Ahead.CANT) else aheadAlpha(ahead)
    val way = LocalRowWay.current
    Row(Modifier.fillMaxWidth().then(way?.width ?: Modifier).then(edit?.row ?: Modifier).pressable(Press.ROW, onClick, onLong = more.takeIf { edit == null })
        .padding(start = if (lead != null) 8.dp else 20.dp, end = if (more != null || edit != null) 10.dp else 20.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) Box(Modifier.size(26.dp, 44.dp), contentAlignment = Alignment.Center) {
            if (active) PlayingBars(now!!.playing, look.accent, Modifier.size(26.dp, 44.dp))
            else BasicText(lead, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text2))
        }
        if (number > 0) Box(Modifier.size(28.dp, 46.dp), contentAlignment = Alignment.Center) {
            if (active) PlayingBars(now!!.playing, look.accent, Modifier.size(28.dp, 46.dp))
            else BasicText("$number", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
        } else {
            val art = if (big) RowArt.BIG else RowArt.SIZE
            Box(Modifier.size(art).alpha(faint), contentAlignment = Alignment.Center) {
                Art(it.image, Modifier.size(art), RowArt.shape(big), px = 160)
                if (active && lead == null) {
                    Box(Modifier.size(art).background(Color(0x73000000), RowArt.shape(big)))
                    PlayingBars(now!!.playing, Color.White, Modifier.size(art))
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp).alpha(faint)) {
            BasicText(it.title, style = RowArt.title(big).copy(color = if (active) look.accent else look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            RowLine(line, marks, it.explicit || plays.explicit)
        }
        // (user 12-03 "좋아요 한 노래는 탐색창에서도 보이게": the plateau's ✓ in every song list)
        RowTail {
            AheadMark(ahead, look.text2)
            NetMark(it.id)
            if (cols.album) AlbumCell(it.albumName, cols, (way?.album ?: Modifier).alpha(faint))
            LikedMark(liked, cols, way, say = stringResource(R.string.a11y_liked))
            if (cols.length) LengthCell(it.durationMs, way?.time ?: Modifier)
            EditTail(edit) { if (more != null) Icon(BIcon.MORE, look.text2, Modifier.size(40.dp).pressable(Press.ICON, more, tip = stringResource(R.string.a11y_more)), size = 18f) }
        }
    }
}

/** A row's picture and title: a list's, and the search page's top result's larger one. */
internal object RowArt {
    val SIZE = 46.dp
    val BIG = 58.dp
    fun shape(big: Boolean) = RoundedCornerShape(if (big) 15.dp else 13.dp)
    fun title(big: Boolean) = if (big) Type.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold) else Type.rowTitle
}

/** A row's second line, led by the marks of the services it is found on (the search page, where rows of several stand together). */
@Composable
internal fun RowLine(text: String, marks: List<Source> = emptyList(), explicit: Boolean = false) {
    val style = Type.rowSub.copy(color = LocalLook.current.text2)
    if (marks.isEmpty() && !explicit) { BasicText(text, Modifier.padding(top = 3.5.dp), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis); return }
    Row(Modifier.padding(top = 3.5.dp), verticalAlignment = Alignment.CenterVertically) {
        // (a mark that joins as another source answers slides the line aside, no jump)
        if (marks.isNotEmpty()) SourceMarks(marks, modifier = Modifier.animateContentSize(tween(180)))
        if (explicit) ExplicitMark(Modifier.padding(start = if (marks.isEmpty()) 0.dp else 6.dp))
        BasicText(text, Modifier.padding(start = if (explicit) 5.dp else 6.dp), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * [TrackRow] while songs are picked ([SongPick]): the same picture (or number), title and line, the liked ✓, then the
 * check box where the ⋯ was; a tap checks or unchecks, a song the playlist already has says so.
 */
@Composable
private fun PickRow(it: BrowseItem, liked: Boolean, pick: SongPick, e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, number: Int, lead: String?,
                    marks: List<Source>, line: String) {
    val look = LocalLook.current
    val already = pick.inPlaylist(e.uri)
    val on = pick.has(e.uri)
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, {
        if (!pick.toggle(e)) pick.say(R.string.upl_pick_already)
    }).padding(start = if (lead != null) 8.dp else 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) Box(Modifier.size(26.dp, 44.dp), contentAlignment = Alignment.Center) {
            BasicText(lead, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text2))
        }
        if (number > 0) Box(Modifier.size(28.dp, 46.dp), contentAlignment = Alignment.Center) {
            BasicText("$number", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
        } else Art(it.image, Modifier.size(46.dp), RoundedCornerShape(13.dp), px = 160)
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
            BasicText(it.title, style = Type.rowTitle.copy(color = if (on) look.accent else look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            RowLine(line, marks, it.explicit)
        }
        val said = stringResource(R.string.a11y_liked)
        if (liked) Icon(BIcon.CHECK, look.accent, Modifier.size(24.dp).semantics { contentDescription = said }, size = 16f)
        PickBox(on, already)
    }
}

private val LocalRowsWidth = androidx.compose.runtime.staticCompositionLocalOf<Any?> { null }

/**
 * For a list in a box measured before it is composed (BoxWithConstraints), whose rows are as wide as [width] says: they are
 * composed again on the very frame [width] changes, by a local value nobody reads. A list tells its rows of anything new by a
 * notice, and one given while the frame is being measured is heard on the next: the rows ran a frame behind the page.
 */
@Composable
internal fun RowsFollow(width: Any?, list: @Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(LocalRowsWidth provides width, list)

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
        val pos by remember { computedStateOf {
            val first = state.layoutInfo.visibleItemsInfo.firstOrNull() ?: return@computedStateOf 0f
            first.index + (-first.offset).toFloat() / max(1, first.size)
        } }
        val snap = rememberSnapFlingBehavior(state, SnapPosition.Start)
        Column {
            if (pages > 1) PageDots(pages, pos, look)
            RowsFollow(avail) { LazyRow(state = state, contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(PAGE_MARGIN.dp),
                flingBehavior = snap, modifier = Modifier.testTag(TAG_TRACK_PAGES).keysRail().mouseRail(state, snap)) {
                itemsIndexed(sheets) { si, sheet ->
                    Row(Modifier.width(avail.dp), horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                        sheet.forEachIndexed { k, col ->
                            val ci = si * per + k
                            val shape = RoundedCornerShape(22.dp)
                            // (2.5.1 A-2, design C: on home the card is the bottom bar's frosted glass, its rim the glass's;
                            // same corners and size; elsewhere as it was)
                            val face = if (back != null) Modifier.frosted(back, shape, look.dark, shadow = 0f, part = com.oneuibook.siren.next.look.Without.CARD_GLASS)
                                else Modifier.background(look.block, shape).border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape)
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
            } }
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

    /** More of a page than this left empty is much, and one more column stands there, all a little narrower; never narrower than [LEAST], where a title has little room beside its ✓ and ⋯. */
    const val EMPTY = 0.25f
    const val LEAST = 270f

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
        // (user 12-29 10:35 KST "조금 줄이고 두개가 보여도 될거같은데", "빈공간이 믾을때만": beside a foldable's sidebar one stood there with a
        // third or a half of the page empty)
        val less = (avail - per * GAP) / (per + 1)
        if (avail - per * col - (per - 1) * GAP > avail * EMPTY && less >= LEAST) return Grid(per + 1, less, GAP)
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

/** Centred card with an icon in an accent circle, a message and an optional button (sign-in prompts, errors). Its lines break between words. */
@Composable
fun MessageCard(icon: BIcon, message: String, button: String? = null, onClick: (() -> Unit)? = null) = MessageCard(icon, message, button, "", null, onClick)

/** The same; [more] says more under the message, and [other] is a second, plain way on under the button. */
@Composable
fun MessageCard(icon: BIcon, message: String, button: String?, more: String, other: Pair<String, () -> Unit>?, onClick: (() -> Unit)?) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.TopCenter) {
        val shape = RoundedCornerShape(26.dp)
        Column(Modifier.widthIn(max = 300.dp).padding(horizontal = 32.dp).background(look.block, shape).border(0.75.dp, look.cardRim, shape)
            .padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(52.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, look.accent, Modifier.size(28.dp), size = 26f)
            }
            BasicText(message, Modifier.padding(top = 14.dp), style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = look.text,
                textAlign = TextAlign.Center, lineHeight = 21.sp, lineBreak = LineBreak.Heading))
            if (more.isNotEmpty()) BasicText(more, Modifier.padding(top = 6.dp), style = Type.caption.copy(color = look.text2, textAlign = TextAlign.Center, lineHeight = 18.sp, lineBreak = LineBreak.Heading))
            if (button != null && onClick != null) Box(Modifier.padding(top = 16.dp).height(42.dp).pressable(Press.BUTTON, onClick)
                .background(look.accent, SquircleShape).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                BasicText(button, style = TextStyle(fontSize = Type.BUTTON, fontWeight = FontWeight.SemiBold, color = look.onAccent()))
            }
            if (other != null) Box(Modifier.padding(top = 8.dp).height(42.dp).pressable(Press.BUTTON, other.second)
                .background(look.chip, SquircleShape).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                BasicText(other.first, style = TextStyle(fontSize = Type.BUTTON, fontWeight = FontWeight.SemiBold, color = look.accent))
            }
        }
    }
}

/** The way to sign in to Spotify where a page has nothing without it: [first] for who never did, or why it is asked again. */
@Composable
fun SpotifyCard(m: BrowseModel, a: BrowseActions, first: Int) =
    MessageCard(BIcon.PROFILE, stringResource(if (m.auth?.lapsed == true) R.string.connect_again else first), stringResource(R.string.connect_spotify), a::login)

/** A turning arc while a list loads (old Spinner), [heightDp] tall. */
@Composable
fun Spinner(heightDp: Int = 120) {
    val look = LocalLook.current
    val clock = rememberPageClock()
    val turn = remember { Turn(clock, 900) }
    Box(Modifier.fillMaxWidth().height(heightDp.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(26.dp)) {
            drawArc(look.text3, turn.value * 360f, 270f, false, style = Stroke(2.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/** A grouped card (One UI list group): rows inside, 26dp corners (old Ui.cardRadius). */
@Composable
fun CardGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(26.dp)
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp).background(look.block, shape).padding(vertical = 6.dp)) { content() }
}

/** A One UI group: optional grey header, then a card of rows (old Widgets.Group). */
@Composable
fun Group(header: String?, content: @Composable () -> Unit) {
    val look = LocalLook.current
    if (header != null) BasicText(header, Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 26.dp, bottom = 10.dp),
        style = TextStyle(fontSize = Type.PART, fontWeight = FontWeight.SemiBold, color = look.text2))
    else Spacer(Modifier.height(20.dp))
    val shape = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).background(look.block, shape)
        .border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape).padding(vertical = 4.dp)) { content() }
}

/**
 * A group row: a coloured circle with a white icon (One UI settings, user 12-01 "항목별 색 원 + 흰 아이콘"), the title,
 * a value under it in the accent (clickable rows) or at the right, and [trailing] (a switch, a check). Beside a [trailing]
 * the value is under the title too, in grey (3.11.0, user 12-23 "칸 늘리고 줄바꿈으로 배치": a cover's name had three narrow lines).
 */
@Composable
fun GroupRow(title: String, icon: BIcon? = null, value: String? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(start = 20.dp, end = 18.dp, top = 6.dp, bottom = 6.dp).heightIn60(),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Box(Modifier.padding(end = 12.dp).size(34.dp).background(settingsColor(icon, look.accent), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, Color.White, Modifier.size(20.dp), size = 18f)
        }
        val titleStyle = TextStyle(fontSize = Type.LINE, fontWeight = FontWeight.Medium, color = look.text)
        if (value != null && (onClick != null || trailing != null)) Column(Modifier.weight(1f)) {
            BasicText(title, style = titleStyle)
            BasicText(value, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = Type.NOTE, color = if (onClick != null) look.accent else look.text2))
        } else {
            BasicText(title, Modifier.weight(1f), style = titleStyle)
            if (value != null) BasicText(value, Modifier.padding(start = 8.dp).widthIn(max = 180.dp), style = TextStyle(fontSize = 15.sp, color = look.text2),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // (a switch there is called what its row is)
        if (trailing != null) androidx.compose.runtime.CompositionLocalProvider(LocalRowName provides title, content = trailing)
    }
}

/** What the row says that a control stands at the end of ([GroupRow]): a switch has no words of its own. */
val LocalRowName = androidx.compose.runtime.staticCompositionLocalOf<String?> { null }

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
        // (the room at the ends, as the button of an empty page has; in a button whose width is given it goes before the letters break)
        val end = Modifier.weight(1f, fill = false).width(22.dp)
        Spacer(end)
        Icon(icon, fg, Modifier.size(20.dp), size = 17f)
        BasicText(label, Modifier.padding(start = 6.dp), style = TextStyle(fontSize = Type.BUTTON, fontWeight = FontWeight.SemiBold, color = fg))
        Spacer(end)
    }
}

/** Letters on the accent: a page in its cover's colour may have white for it (12-27: a card's button there was white on white). */
private fun Look.onAccent() = if (page != null && accent.luminance() > 0.6f) Color.Black else Color.White

/** A chip: accent-filled when picked (old Widgets.chipBg + discography chips). */
@Composable
fun Chip(label: String, on: Boolean, onClick: () -> Unit) = Chip(label, on, 14.dp, onClick)

/** [sides]: the room at the two ends of its word. */
@Composable
fun Chip(label: String, on: Boolean, sides: Dp, onClick: () -> Unit) {
    val look = LocalLook.current
    val onAccent = look.onAccent()
    // (one height whatever the script: a Korean label's line is taller than a Latin one's, and "Spotify" stands by "내 기기")
    Box(Modifier.pressable(Press.BUTTON, onClick).background(if (on) look.accent else look.chip, SquircleShape)
        .then(if (on) Modifier else Modifier.border(0.8.dp, if (look.dark) Color(0x29FFFFFF) else Color(0x1A000000), SquircleShape))
        .height(33.dp).padding(horizontal = sides), contentAlignment = Alignment.Center) {
        BasicText(label, style = TextStyle(fontSize = Type.CHIP, fontWeight = FontWeight.Medium, color = if (on) onAccent else look.text))
    }
}

/** The accent "Show all  N" line under a list. */
@Composable
fun ShowAll(text: String, onClick: () -> Unit) {
    val look = LocalLook.current
    BasicText(text, Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(horizontal = 22.dp, vertical = 12.dp),
        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
}

/** One source did not answer, among others that did: which one, why, and another try where one helps ([retry]). */
@Composable
internal fun FailedLine(from: Source?, text: String, tag: String, retry: (() -> Unit)?) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.testTag(tag).padding(horizontal = PAGE_MARGIN.dp, vertical = 10.dp).fillMaxWidth().background(look.block, shape).border(0.7.dp, look.cardRim, shape)
        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (from != null) SourceBadge(from, Modifier.size(20.dp))
        BasicText(text, Modifier.weight(1f).padding(start = if (from != null) 10.dp else 0.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), style = TextStyle(fontSize = 14.sp, color = look.text), maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (retry != null) BasicText(stringResource(R.string.retry), Modifier.pressable(Press.BUTTON, retry).padding(horizontal = 12.dp, vertical = 10.dp),
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
    }
}
