package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import com.oneuibook.siren.next.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState
import com.oneuibook.siren.next.look.SoftEdges
import com.oneuibook.siren.next.look.glassSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.state.Source

/**
 * Room at a page's foot (the bottom bar's, and the keyboard's while it is up): [bottom] is read as the page is measured,
 * so a keyboard on its way up doesn't compose the page again (search speed plan R8). With [head]: room at the top and
 * the start too.
 */
internal class FootPadding(private val head: PaddingValues = PaddingValues(), private val bottom: () -> Dp) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: androidx.compose.ui.unit.LayoutDirection) = head.calculateLeftPadding(layoutDirection)
    override fun calculateTopPadding() = head.calculateTopPadding()
    override fun calculateRightPadding(layoutDirection: androidx.compose.ui.unit.LayoutDirection) = head.calculateRightPadding(layoutDirection)
    override fun calculateBottomPadding() = bottom()
}

/** The pill over the pages (the shell's); null: no bar over them, and nothing is laid under one. */
internal val LocalPillPlace = staticCompositionLocalOf<PillPlace?> { null }

/** How far over the pages' foot their card ends, dp ([PageCard]); null: they have all of the window. */
internal val LocalCardFoot = staticCompositionLocalOf<(() -> Float)?> { null }

/** How many times page frames and the bottom bar were composed (for the checks that typing and the keyboard don't). */
internal object Composed {
    @Volatile var pages = 0
    /** Of [pages], those of a page that was not there before: the others are composed again. */
    @Volatile var made = 0
    /** The whole player, that is all its own function has. */
    @Volatile var player = 0
    @Volatile var bars = 0
    /** Pictures of the bottom bar drawn: the music bar's and the tabs'. */
    @Volatile var barsDrawn = 0
    /** Steps of home's glow drawn. */
    @Volatile var breaths = 0
}

/**
 * A browse page: its list under a header bar (status bar + 60dp). Tab pages put their big title at the left of the
 * header's avatar row (user 12-01 "제목 글자들을 사용자 아이콘 열 좌측에 정렬"), scrolling with the list; pages opened from
 * them show "‹ Title" in the bar (old Page + Header). Scrolled, the bar washes the page under it (old header's wash).
 */
@Composable
internal fun PageFrame(
    title: String,
    padding: PaddingValues,
    onBack: (() -> Unit)? = null,
    avatar: (@Composable () -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    /** The list starts at the very top, behind the bar (the artist page's photo). */
    fullBleed: Boolean = false,
    /** Pull down at the top to load again (old Page.onPullRefresh: home). */
    onRefresh: (() -> Unit)? = null,
    /** True while the last refresh is still loading: a pull then only springs back (no second round of requests). */
    refreshBusy: () -> Boolean = { false },
    /** In the big title's row, 12dp after the title (home's Wrapped pill); fades with the title. */
    titleExtra: (@Composable () -> Unit)? = null,
    /** The page's own background in place of the theme's flat one (the artist page's colour, ARTIST_PAGE_PLAN C2). */
    backdrop: Brush? = null,
    /** b83 album page (Apple Music's): the back button on a round tint of its own, as [RoundBarButton]s beside it. */
    roundBar: Boolean = false,
    /**
     * 3.7.0 S4 (the settings' player preview): a picture held still while the list scrolls, under the bar: [pinTop] dp
     * tall over the list's whole width, or [pinStart] dp wide at its left over the page's height (the list then at its
     * right). 0 for both: none.
     */
    pinTop: Dp = 0.dp,
    pinStart: Dp = 0.dp,
    pin: (@Composable () -> Unit)? = null,
    /** Where the big title starts (the search page: its letters over its section headings' letters). */
    titleStart: Dp = 24.dp,
    /** A page in two columns ([SidePageFrame]): its head stands beside the list, which has no big title and starts at the page's top. */
    columns: SideColumns? = null,
    /** Search, beside the account's button (home); null: no such button. */
    onSearch: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    androidx.compose.runtime.SideEffect { Composed.pages++ }
    androidx.compose.runtime.DisposableEffect(Unit) { Composed.made++; onDispose { } }
    val look = LocalLook.current
    val veil = LocalVeil.current
    val cuts = LocalGroundCuts.current
    val head = LocalPageHead.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + head.room
    val dens = LocalDensity.current
    val root = onBack == null
    // (beside the tablet's column a cover starts that much lower, and what its head goes by with it)
    val lead = if (fullBleed && columns == null) coverLead() else 0.dp
    // big title out of view: the bar's small title shows (tab pages only; sub pages always show it)
    val titleA by remember(columns, lead) { computedStateOf {
        if (columns != null) with(columns) { dens.title() }
        else if (!root && !fullBleed) 1f else if (state.firstVisibleItemIndex > 0) 1f
        else if (fullBleed) ((state.firstVisibleItemScrollOffset - with(dens) { (300.dp + lead).toPx() }) / with(dens) { 40.dp.toPx() }).coerceIn(0f, 1f)
        else ((state.firstVisibleItemScrollOffset - with(dens) { 22.dp.toPx() }) / with(dens) { 22.dp.toPx() }).coerceIn(0f, 1f)
    } }
    val washA by remember(columns, lead) { computedStateOf {
        if (columns != null) with(columns) { dens.wash() }
        else if (state.firstVisibleItemIndex > 0) 1f
        else ((state.firstVisibleItemScrollOffset - if (fullBleed) with(dens) { (280.dp + lead).toPx() } else 0f) / with(dens) { 20.dp.toPx() }).coerceIn(0f, 1f)
    } }
    val pull = remember { Pull() }
    val scope = rememberCoroutineScope()
    val busy by androidx.compose.runtime.rememberUpdatedState(refreshBusy)
    // (the wheel turned on at the list's top is no pull)
    val desk = LocalDesk.current
    val pullConn = remember(onRefresh) { onRefresh?.let { pull.connection(dens.density, scope, { busy() }, { desk?.mouse == true }, it) } }
    // (the split's opening: the background's glows and the account picture go to where the narrower page has them)
    val move = LocalSplitMove.current
    var barW by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // (2.5.1 A-2, design C: on home the page's background, its wash, is what the cards' frosted glass blurs, kept as a
    // source of its own under the list; elsewhere there is none and the cards stay as they were)
    // (over the playing cover there is nothing to blur: that is a blurred picture already)
    val cardBack = if (LocalCardGlass.current && !look.sheer) rememberHazeState() else null
    val pulls = columns?.rememberPulls()
    val keys = remember { KeysHead() }
    Box(Modifier.fillMaxSize().then(desk?.wheel(state) ?: Modifier)) {
        // (the head lies over all of the page, and is made first: a keyboard goes the way things are placed, and it is at the page's top)
        Row(Modifier.zIndex(1f).keysHead(keys).pageStart(head).fillMaxWidth().layout { m, c ->
            // (as wide as it is laid out on this very frame: the button at its end goes by it)
            val p = m.measure(c); barW = p.width
            layout(p.width, p.height) { p.place(0, 0) }
        }.padding(top = top + 14.dp).height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) Box(Modifier.padding(start = 16.dp).size(44.dp).pressable(Press.ICON, onBack, tip = stringResource(R.string.a11y_back))
                .then(if (roundBar) Modifier.background(roundTint(look), SquircleShape) else Modifier),
                contentAlignment = Alignment.Center) { Icon(BIcon.BACK, look.text, Modifier.size(24.dp)) }
            Box(Modifier.weight(1f).padding(start = if (onBack != null) 6.dp else 22.dp, end = 12.dp).graphicsLayer { alpha = titleA }) {
                BasicText(title, style = Type.barTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // (at the page's right end; on the split's way open it goes with the player to where the narrower page has it)
            if (avatar != null && head.avatar && columns?.f?.low != true) Box(Modifier.offset {
                // (where it is placed, not in a layer: that had the last frame's [barW] on the frame the page is laid out at another width, and it jumped there and back)
                val w = barW.toFloat()
                androidx.compose.ui.unit.IntOffset(move?.let { it.at(w / density, 0f, it.toW * density - w) }?.let { Math.round(it) } ?: 0, 0)
            }.testTag(TAG_AVATAR).padding(end = 16.dp)) {
                if (onSearch == null) avatar()
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    val say = stringResource(R.string.search)
                    Box(Modifier.padding(end = 4.dp).size(44.dp).testTag(TAG_HOME_SEARCH).pressable(Press.ICON, onSearch, tip = say), contentAlignment = Alignment.Center) {
                        Icon(BIcon.SEARCH, look.text, Modifier.size(22.dp))
                    }
                    avatar()
                }
            }
        }
        val breath = LocalWashBreath.current
        val washWidth: (Float) -> Float = { full -> move?.let { it.areaAt(full / dens.density) * dens.density } ?: full }
        // (2.5.2 R4: the glass cards blur a wash that holds still, at the breath's middle; the breathing wash is drawn over
        // it as a layer of its own, outside what the cards blur, so the breath no longer blurs every card again a dozen
        // times a second. Was: the one breathing wash was the cards' source)
        val apart = cardBack != null && breath != null
        Box(Modifier.matchParentSize().then(if (cardBack != null) Modifier.glassSource(cardBack) else Modifier)
            .then(if (backdrop != null) Modifier.background(backdrop) else Modifier.background(look.bg)).veiled(veil)
            .albumWash(LocalWash.current, look.dark, if (apart) WashBreath.STILL_FN else breath, washWidth))
        if (apart) Box(Modifier.matchParentSize()
            .then(if (backdrop != null) Modifier.background(backdrop) else Modifier.background(look.bg)).veiled(veil)
            .albumWash(LocalWash.current, look.dark, breath, washWidth))
        // (all that is on the page, over its ground)
        Box(Modifier.fillMaxSize().pageWords()) {
        CompositionLocalProvider(LocalCardBack provides cardBack) {
        val headTop = (if (fullBleed || columns != null) 0.dp else top + if (root) 14.dp else 64.dp) + (if (pin != null) pinTop else 0.dp)
        val headStart = if (pin != null) pinStart else 0.dp
        val room = remember(padding, headTop, headStart) { FootPadding(PaddingValues(top = headTop, start = headStart)) { padding.calculateBottomPadding() + 24.dp } }
        // (the head's side goes away under the bar's backing, and over the bottom bar's pill the foot has its own, both below)
        // (beside the library's column it ends with the page's card)
        val card = LocalCardFoot.current
        val foot = if (card != null || LocalPillPlace.current == null) SoftEdges.BOTTOM else 0.dp
        val rows: @Composable (Modifier) -> Unit = { mod -> KeysClear(state, { with(dens) { (top + 64.dp + if (pin != null) pinTop else 0.dp).toPx() } }, { with(dens) { padding.calculateBottomPadding().toPx() } }) { LazyColumn(mod.keysList(keys).fillMaxSize().softEdges(state, top = 0.dp, bottom = foot, covered = card).rowsTimed().then(if (pullConn != null) Modifier.nestedScroll(pullConn) else Modifier)
            .graphicsLayer { translationY = pull.shown.value * 0.65f }, state = state,
            contentPadding = room,
            overscrollEffect = if (pulls == null) rememberOverscrollEffect() else pulls.told,
            cacheWindow = PAGE_CACHE) {
            if (root) item(key = "bigTitle") {
                Row(Modifier.fillMaxWidth().height(46.dp).padding(start = titleStart, end = if (onSearch != null && head.avatar) 132.dp else 84.dp).graphicsLayer { alpha = 1f - titleA },
                    verticalAlignment = Alignment.CenterVertically) {
                    val word: @Composable () -> Unit = { BasicText(title, style = Type.bigTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    if (titleExtra == null) word() else TitleAnd(word, titleExtra)
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        } } }
        if (columns == null) rows(Modifier.pageStart(head))
        else columns.Body(Modifier.pageStart(head), pulls!!, { mod -> Box(mod.then(if (backdrop != null) Modifier.background(backdrop) else Modifier.pageGround(look)).veiled(veil)
            .albumWash(LocalWash.current, look.dark, breath, washWidth)) }) { rows(Modifier) }
        }
        // header bar: scrolled, the page's own background (its colour and its wash, the same glows in the same places) is
        // laid again over the list from the top to the bar's foot and fades out under it ([PageBar]), so the rows go
        // under the bar's title instead of through it (b106, user "플리 스크롤할때 위에 제목 겹쳐지네": the old wash was
        // the theme's flat colour fading to nothing by the bar's foot, about half clear behind the title, and not the
        // page's colour on a washed page)
        // Only as much of it as is seen is a layer off the screen, and none while there is nothing of it: each page kept under the player
        // held one as large as the window for a bar at nothing (docs/STUTTER_ROUND5_PLAN.md §11-5 F2). What is drawn in it is as tall as
        // the page, so its colours meet the page's own.
        val barSolid = top + (columns?.solid ?: PageBar.SOLID_DP).dp
        Box(Modifier.matchParentSize().testTag(TAG_BAR_BACK)
            .layout { m, c -> m.measure(c.copy(minWidth = 0, minHeight = 0)).let { layout(c.maxWidth, c.maxHeight) { it.place(0, 0) } } }
            .graphicsLayer {
                alpha = washA; clip = true
                if (washA > 0f || com.oneuibook.siren.next.look.Trial.BAR_BACK.now) {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    if (cuts?.invoke() == true) blendMode = androidx.compose.ui.graphics.BlendMode.DstOut
                }
            }
            .drawWithContent {
                // (beside a head that stays put only the list's own column is backed)
                if (columns == null) drawContent()
                else clipRect(left = ((head.startNow?.invoke() ?: 0.dp) + columns.f.listX().dp).toPx()) { this@drawWithContent.drawContent() }
                val solid = barSolid.toPx()
                drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = solid, endY = solid + PageBar.FADE_DP.dp.toPx()),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }
            .layout { m, c ->
                val h = if (com.oneuibook.siren.next.look.Trial.BAR_BACK.now) c.maxHeight else kotlin.math.ceil((barSolid + PageBar.FADE_DP.dp).toPx()).toInt().coerceIn(0, c.maxHeight)
                val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, c.maxHeight))
                layout(p.width, h) { p.place(0, 0) }
            }
            .then(if (backdrop != null) Modifier.background(backdrop) else Modifier.pageGround(look)).veiled(veil)
            .albumWash(LocalWash.current, look.dark, breath, washWidth))
        // the bottom bar's side of the same (user 12-22, the cards' names showing under and beside the floating pill; card
        // "가 · 바 밑만 정리"): the page's own background laid again over the list's foot, so the list ends behind the pill
        // and its lower half and the gap under it stand on the plain page. The bar itself is not touched. Only this strip
        // is a layer; what is drawn in it is as tall as the page, so its colours meet the page's own.
        LocalPillPlace.current?.let { pill ->
            Box(Modifier.align(Alignment.BottomStart).testTag(TAG_FOOT_BACK)
                .graphicsLayer { clip = true; alpha = pill.shows(); compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen; if (cuts?.invoke() == true) blendMode = androidx.compose.ui.graphics.BlendMode.DstOut }
                .drawWithContent {
                    drawContent()
                    val clear = size.height - PageFoot.clear(pill).dp.toPx()
                    val solid = size.height - PageFoot.solid(pill).dp.toPx()
                    drawRect(Brush.verticalGradient(*PageFoot.FADE, startY = clear, endY = solid), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                }
                .layout { m, c ->
                    val h = kotlin.math.ceil(PageFoot.clear(pill).dp.toPx()).toInt().coerceIn(0, c.maxHeight)
                    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, c.maxHeight))
                    layout(p.width, h) { p.place(0, h - p.height) }
                }
                .then(if (backdrop != null) Modifier.background(backdrop) else Modifier.pageGround(look)).veiled(veil)
                .albumWash(LocalWash.current, look.dark, breath, washWidth))
        }
        if (columns != null && columns.f.low) columns.Low(Modifier.pageStart(head), pulls!!)
        // (over the bar's wash, which reaches a little past the bar's foot, and over the rows going under it)
        if (pin != null && pinTop > 0.dp) Box(Modifier.pageStart(head).padding(top = top + 64.dp).fillMaxWidth().height(pinTop).then(if (cuts == null) Modifier.pageGround(look) else Modifier)) {
            if (cuts != null) Box(Modifier.matchParentSize().groundPart(cuts).pageGround(look))
            pin()
        }
        else if (pin != null && pinStart > 0.dp) Box(Modifier.pageStart(head).padding(remember(padding, top) { FootPadding(PaddingValues(top = top + 64.dp)) { padding.calculateBottomPadding() } }).width(pinStart).fillMaxHeight()) { pin() }
        // (a low page's buttons in a strip down from the back button)
        if (avatar != null && head.avatar && columns?.f?.low == true) Box(Modifier.zIndex(1f).pageStart(head).padding(start = 16.dp, top = top + 72.dp).testTag(TAG_AVATAR)) { avatar() }
        if (onRefresh != null) Box(Modifier.zIndex(1f).pageStart(head)) { PullBadge(pull, top) }
        // (from under the bar's title to where the list ends)
        val barTop = top + 64.dp
        if (desk != null) Box(Modifier.zIndex(1f).pageStart(head).padding(remember(padding, barTop) { FootPadding(PaddingValues(top = barTop)) { padding.calculateBottomPadding() + 8.dp } }).fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            DeskBar(state, Modifier.fillMaxHeight())
        }
        }
    }
}

const val TAG_HOME_SEARCH = "home_search"

/**
 * What a window keeps of its pages: a row over them ([room] its height), whether the account button is still the page's, and
 * what stands at their sides ([start] the tablet's library, [end] the bar standing at the right). A page's background goes on
 * under it all; what is on the page starts beside and below it.
 */
open class PageHead(val room: Dp = 0.dp, val avatar: Boolean = true,
               /** Beside the library's column these two go with the handle, and are to be read where things are laid out. */
               open val start: Dp = 0.dp,
               /** Less than none: the page is laid out wider than its area has room for, and goes on under the player ([com.oneuibook.siren.next.layout.LibraryColumn.PAGE_MIN]). */
               open val end: Dp = 0.dp,
               /** What of the window is not the page's while no player stands beside it (a panel beside it is: [com.oneuibook.siren.next.ui.SidePane]). */
               open val whole: Dp = start + end,
               /** A rail's cards are at least this wide, dp. */
               val cards: Int = 0,
               /** Its lists' songs say their album and their length ([SongCols]). */
               val songs: Boolean = false,
               /** Where the page stands now: at [start], or on its way there with what is beside it. Null: nothing is beside it. */
               val startNow: (() -> Dp)? = null) {
    /** [whole] is another one only as a finger lets go of what stands beside the page: until then the page keeps the form it has, and it goes into the next one from there ([rememberSideForm]). */
    open val rests: Boolean get() = false
}

/** What is on a page, beside what the window keeps ([PageHead]). It is laid out once, as wide as it will be; its way is read as it is placed. */
internal fun Modifier.pageStart(head: PageHead): Modifier {
    val now = head.startNow ?: return this
    return layout { m, c ->
        val aside = (head.start + head.end).roundToPx()
        val p = m.measure(c.copy(minWidth = (c.minWidth - aside).coerceAtLeast(0), maxWidth = (c.maxWidth - aside).coerceAtLeast(0)))
        layout((p.width + aside).coerceIn(c.minWidth, c.maxWidth), p.height) { p.place(now().roundToPx(), 0) }
    }
}

val LocalPageHead = staticCompositionLocalOf { PageHead() }

/** The page's rows made and laid out, for the frame record. */
private fun Modifier.rowsTimed(): Modifier = layout { m, c ->
    val t = com.oneuibook.siren.next.ci.FrameStats.begin("page.rows")
    val p = m.measure(c)
    com.oneuibook.siren.next.ci.FrameStats.end("page.rows", t)
    layout(p.width, p.height) { p.place(0, 0) }
}

internal const val TAG_AVATAR = "page_avatar"

/**
 * The page list's rows made ahead of the scroll and kept behind it (Compose 1.13; docs/COMPOSE_113_PLAN.md B, user card
 * 12-19 17:49 KST): a whole screen ahead and half a screen behind, at rest too, so a row is mostly built before it
 * comes into view on home and long playlists. Compose's own default made 10-50% ahead while scrolling only and dropped
 * rows that left. Rails inside the rows keep the default.
 */
internal val PAGE_CACHE = LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = 0.5f)
internal const val TAG_BAR_BACK = "page_bar_back"

/** The header bar's backing over a scrolled list: the page's background, solid down to the bar's foot, then a fade. */
internal object PageBar {
    /** dp under the status bar that the backing covers solid: the bar's title row (14 + 46dp). */
    const val SOLID_DP = 60f
    /** dp of fade under it. */
    const val FADE_DP = 18f
}

internal const val TAG_FOOT_BACK = "page_foot_back"

/** The backing under the bottom bar's pill: the page's background, solid up to the pill's foot, gone by the pill's top. */
internal object PageFoot {
    /** dp under the pill's top edge where the list is still whole. */
    const val CLEAR_IN = 6f
    /** dp over the pill's bottom edge where the list is gone. */
    const val SOLID_IN = 8f
    /** Smoothstep from the list to the background. */
    val FADE = arrayOf(0f to Color.Transparent, 0.25f to Color.Black.copy(alpha = 0.156f), 0.5f to Color.Black.copy(alpha = 0.5f),
        0.75f to Color.Black.copy(alpha = 0.844f), 1f to Color.Black)

    fun clear(p: PillPlace): Float = p.top() - CLEAR_IN
    fun solid(p: PillPlace): Float = p.foot() + SOLID_IN
}

/** The round tint under a bar button over a picture (b83 album page): dark on a dark page, light on a light one. */
internal fun roundTint(look: Look): Color = if (look.dark) Color.Black.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.5f)

/** A bar button on its round tint (the album page's share and ⋮, beside the round back). */
@Composable
internal fun RoundBarButton(icon: BIcon, label: String, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(Modifier.size(44.dp).pressable(Press.ICON, onClick, label).background(roundTint(look), SquircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, look.text, Modifier.size(22.dp))
    }
}

/** True on the pages whose cards are frosted glass (2.5.1 design C: home's own page, whichever source it shows). */
val LocalCardGlass = staticCompositionLocalOf { false }

/** What a card on such a page frosts: the page's background ([PageFrame]); null: the card is drawn as it always was. */
val LocalCardBack = staticCompositionLocalOf<HazeState?> { null }

/**
 * Pull to refresh (old Page.Scroll): past 14dp of pull at the top the list follows at 0.55 of the finger (at most 104dp)
 * and a badge comes down; let go past 56dp and the page loads again while the list rests 36dp down for a moment.
 * (Fable 0.0.13 b62 analysis, fix 2: the recording showed two refreshes within two seconds while scrolling up fast) Only
 * a drag that began with the list already at the top pulls: one that scrolled the list up to the top and on does not.
 * While the last refresh is still loading ([busy]) a pull springs back without asking again.
 */
internal class Pull {
    var raw = 0f
    /** The list moved under this drag: it did not begin at the top, so it does not pull. */
    var moved = false
    val shown = Animatable(0f)
    var refreshing by mutableStateOf(false)

    fun connection(density: Float, scope: CoroutineScope, busy: () -> Boolean, wheel: () -> Boolean = { false }, onRefresh: () -> Unit) = object : NestedScrollConnection {
        fun dist() = minOf(104f * density, maxOf(0f, (raw - 14f * density) * 0.55f))
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (raw <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
            val used = maxOf(available.y, -raw)
            raw += used
            scope.launch { shown.snapTo(dist()) }
            return Offset(0f, used)
        }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            if (consumed.y != 0f && raw <= 0f) moved = true
            if (available.y <= 0f || refreshing || moved || wheel()) return Offset.Zero
            raw += available.y
            scope.launch { shown.snapTo(dist()) }
            return Offset(0f, available.y)
        }
        override suspend fun onPreFling(available: Velocity): Velocity {
            moved = false
            if (raw <= 0f) return Velocity.Zero
            val go = dist() >= 56f * density && !busy()
            raw = 0f
            if (go) {
                refreshing = true
                onRefresh()
                shown.animateTo(36f * density, tween(180))
                kotlinx.coroutines.delay(550)
                refreshing = false
            }
            shown.animateTo(0f, tween(240))
            return available
        }
    }
}

@Composable
private fun PullBadge(p: Pull, top: Dp) {
    val look = LocalLook.current
    val dens = LocalDensity.current.density
    val frac = (p.shown.value / (56f * dens)).coerceIn(0f, 1f)
    if (frac <= 0.05f && !p.refreshing) return
    val text = stringResource(when { p.refreshing -> R.string.ptr_refreshing; frac >= 1f -> R.string.ptr_release; else -> R.string.ptr_pull })
    Box(Modifier.fillMaxWidth().padding(top = top + 56.dp), contentAlignment = Alignment.TopCenter) {
        BasicText(text, Modifier.graphicsLayer { alpha = if (p.refreshing) 1f else frac; translationY = p.shown.value * 0.45f - 12f * dens * (1f - frac) }
            .background(look.card, CircleShape).border(0.8.dp, look.accent.copy(alpha = 0.35f), CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
    }
}

/**
 * The account button: the chosen place's profile picture ([face], clipped to the circle) with that place's small badge
 * at its bottom right (user 12-05), no border (user 12-03). [modifier]: what else the picture answers to (its swipe).
 */
@Composable
fun Avatar(mode: BrowseMode, modifier: Modifier = Modifier, size: Dp = 46.dp, onClick: () -> Unit, face: @Composable () -> Unit) {
    Box(Modifier.size(size).then(modifier).pressable(Press.ICON, onClick, tip = stringResource(R.string.set_account))) {
        Box(Modifier.fillMaxSize().clip(CircleShape)) { face() }
        ModeBadge(mode, Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(size * 0.38f))
    }
}

/** A profile picture filling its box ([Avatar] clips it). No picture: the profile glyph. */
@Composable
fun AvatarFace(profile: Profile?) {
    val look = LocalLook.current
    if (profile?.image != null) Art(profile.image, Modifier.fillMaxSize(), RectangleShape, px = 160, glyph = BIcon.PROFILE)
    else Box(Modifier.fillMaxSize().background(look.chip), contentAlignment = Alignment.Center) { Icon(BIcon.PROFILE, look.text, Modifier.fillMaxSize(0.56f)) }
}

/** A service's round mark: its colour, its glyph and the glyph's ink ([SourceBadge], the plateau's quality line). */
internal data class SourceMark(val bg: Color, val icon: BIcon, val ink: Color) {
    companion object {
        fun of(source: Source): SourceMark = when (source) {
            Source.SPOTIFY -> SourceMark(Color(0xFF1ED760), BIcon.SPOTIFY, Color.Black)
            Source.YTM -> SourceMark(Color(0xFFFF0033), BIcon.PLAY_SMALL, Color.White)
            Source.LOCAL -> SourceMark(Color(0xFF8E8E93), BIcon.PRISM, Color.White)
        }
        /** The glyph's share of the mark's width. */
        const val GLYPH = 0.72f
    }
}

/** The small round service mark (Spotify / YouTube Music / this device's music). */
@Composable
fun SourceBadge(source: Source, modifier: Modifier) = Badge(SourceMark.of(source), modifier)

/** [SourceBadge] of an account popup's place; every source as one has its own, in the accent. */
@Composable
fun ModeBadge(mode: BrowseMode, modifier: Modifier) =
    Badge(mode.source?.let { SourceMark.of(it) } ?: SourceMark(LocalLook.current.accent, BIcon.UNIFIED, Color.White), modifier)

@Composable
private fun Badge(mark: SourceMark, modifier: Modifier) {
    val look = LocalLook.current
    Box(modifier.background(look.solid().bg, CircleShape).padding(1.5.dp).background(mark.bg, CircleShape), contentAlignment = Alignment.Center) {
        Icon(mark.icon, mark.ink, Modifier.fillMaxSize(SourceMark.GLYPH))
    }
}

/**
 * A page's large title and what stands after it. Where the two do not fit, that gives way down to [EXTRA_LEAST] and then the title does: in a page beside a panel a home
 * of one letter was "…" beside its pill.
 */
@Composable
private fun TitleAnd(title: @Composable () -> Unit, extra: @Composable () -> Unit) = androidx.compose.ui.layout.Layout({ Box { title() }; Box { extra() } }) { m, c ->
    val gap = 12.dp.roundToPx(); val loose = c.copy(minWidth = 0, minHeight = 0)
    val own = m[0].maxIntrinsicWidth(c.maxHeight); val full = m[1].maxIntrinsicWidth(c.maxHeight)
    val e = m[1].measure(loose.copy(maxWidth = minOf(full, maxOf(c.maxWidth - gap - own, EXTRA_LEAST.dp.roundToPx())).coerceIn(0, c.maxWidth)))
    val t = m[0].measure(loose.copy(maxWidth = (c.maxWidth - gap - e.width).coerceAtLeast(0)))
    val h = maxOf(t.height, e.height)
    layout(t.width + gap + e.width, h) { t.place(0, (h - t.height) / 2); e.place(t.width + gap, (h - e.height) / 2) }
}
private const val EXTRA_LEAST = 96
