package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ci.FrameStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A page opened from a tile with a picture (an album, a playlist, an artist) grows out of that tile to the whole pages'
 * pane and goes back into it (3.15.0, user 12-23 "앨범 여는 애니메이션", docs/PROGRESS.md; measured in Cider). The numbers.
 */
internal object Grow {
    /** The way there and back: no bounce. Cider's own came out between 330 and 470. */
    val WAY = spring(dampingRatio = 1f, stiffness = 400f, visibilityThreshold = 0.0005f)
    /** The share of the way by which the tile's picture has gone and only the page is seen (our pick, by eye after Cider's). */
    const val TILE_GONE = 0.35f
    /**
     * The share of the way below which nothing of the page is seen, only the tile's picture (docs/ALBUM_STUTTER_PLAN.md S5,
     * our pick): the way back spends its last quarter of a second there, and a strip of the page hung under the tile.
     */
    const val PAGE_FROM = 0.1f
    /** How much of the way back a finger swiping back takes the page at most before it lets go (our pick). */
    const val PEEK = 0.12f
    /** A page whose tile is gone goes aside by this share of the pane's width, as every other page does. */
    const val SLIDE = 0.25f

    /**
     * How far on its way what a spring without a bounce, [stiffness] stiff, moves is [s] seconds after its start: a page
     * ([WAY] from rest), or another that starts at [v] of its way a second.
     */
    fun share(s: Float, stiffness: Float = WAY.stiffness, v: Float = 0f): Float {
        val w = kotlin.math.sqrt(stiffness)
        return 1f - (1f + (w - v) * s) * kotlin.math.exp(-w * s)
    }

    /** The strength of the page, [q] of the way there, over the tile's picture, which is whole until it is covered. */
    fun page(q: Float) = ((q - PAGE_FROM) / (TILE_GONE - PAGE_FROM)).coerceIn(0f, 1f)

    /**
     * Where the page is, [q] (0 the tile, 1 the whole pane) of its way from [tile] (px in the pane, corners [round]) to
     * the pane [w] × [h]. The page is laid out once, as large as the pane, and drawn smaller: as wide as the box, or as
     * tall where that asks for more, so that it always fills it.
     */
    fun box(tile: Rect, round: Float, w: Float, h: Float, q: Float): GrowBox {
        val l = tile.left * (1f - q); val t = tile.top * (1f - q)
        val r = tile.right + (w - tile.right) * q; val b = tile.bottom + (h - tile.bottom) * q
        return GrowBox(Rect(l, t, r, b), round * (1f - q), maxOf((r - l) / w, (b - t) / h))
    }
}

/** The growing page's edges, its corner radius (px in the pane) and how large the page in it is drawn. */
internal data class GrowBox(val at: Rect, val round: Float, val scale: Float)

/** That box in the pane's own px. */
private data class PaneShape(val box: GrowBox) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(box.at, CornerRadius(box.round)))
}

/** The page's box in the page's own px, before it is drawn smaller. */
private data class BoxShape(val w: Float, val h: Float, val round: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, w, h, CornerRadius(round)))
}

/** The tile a page was opened from, as long as that page is open. */
internal class Spot(val uri: String, val route: Route, /** The pane's size then. */ val pane: IntSize, tile: TileNode?, at: Rect, round: Float) {
    /** Where the tile is, or was last, px in the pane, and its corners. */
    var at = at
        private set
    var round = round
        private set
    /** The tile on the screen now; null: none, or not looked for yet. */
    var tile = tile
    /** The page under it is laid out and has no such tile: this page goes aside instead. */
    var lost = false
    /** The way back a finger has taken it, 0..[Grow.PEEK]. */
    var peek by mutableFloatStateOf(0f)
    /** Whether its page goes into the tile and out of it now; false: aside, as every other page. */
    var on by mutableStateOf(true)
    /** Its page is on its way back, or was last. */
    var left by mutableStateOf(false)

    /** Where the page [me] of this tile stands while [at] is the page shown: 0 in the tile, 1 the whole pane. */
    fun standing(me: Shown, at: Shown): Float = when {
        at == me || !on -> 1f
        at.tab == me.tab && at.depth != me.depth -> if (at.depth < me.depth) 0f else 1f
        // (another page in its place, another tab: one on its way back goes on)
        else -> if (left) 0f else 1f
    }

    fun moved(at: Rect, round: Float) { this.at = at; this.round = round }
    fun copy(route: Route) = Spot(uri, route, pane, tile, at, round)
}

/** The tiles on the pages, the pages opened from them, and the one now on its way. One per [BrowseModel]. */
internal class TileGrow {
    /** [upper] coming out of its tile on [lower], or going back into it. */
    class Move(val lower: Shown, val upper: Shown, val spot: Spot)

    var move: Move? = null
        private set
    /** The pages' pane. */
    var pane: LayoutCoordinates? = null
    private val tiles = ArrayList<TileNode>()
    /** The pages laid out now. */
    private val laid = HashSet<Shown>()
    private val spots = HashMap<Pair<Tab, Int>, Spot>()
    private var tapped: TileNode? = null
    private var wanted: String? = null
    private var record = 0L

    // ---- the tiles

    fun join(n: TileNode) { tiles += n; n.keep(n.tile?.uri == wanted) }
    fun leave(n: TileNode) { tiles -= n; if (tapped === n) tapped = null }

    /** A tile's tap: a page [act] opens at once grows out of it. */
    fun tap(t: Tile, act: () -> Unit) {
        asks()
        tapped = tiles.firstOrNull { it.tile === t && it.at?.isAttached == true }
        try { act() } finally { tapped = null }
    }

    private fun want(uri: String?) {
        wanted = uri
        tiles.toList().forEach { it.keep(uri != null && it.tile?.uri == uri) }
    }

    private fun rectOf(n: TileNode): Rect? {
        val p = pane?.takeIf { it.isAttached } ?: return null
        return n.at?.takeIf { it.isAttached }?.let { p.localBoundingBoxOf(it, clipBounds = false) }?.takeIf { it.width > 0f && it.height > 0f }
    }
    private fun roundOf(n: TileNode, at: Rect): Float =
        if (n.tile?.circle == true) minOf(at.width, at.height) / 2f else n.roundPx() * at.width / (n.at?.size?.width?.toFloat() ?: at.width)

    // ---- the pages

    /** [r] was opened as the [depth]th page of [tab]: out of the tapped tile, or not. */
    fun opened(tab: Tab, depth: Int, r: Route) {
        // (the page still on its way back into its tile, opened again: it turns round where it is)
        if (tapped != null && move?.upper == Shown(tab, depth, r)) return
        val n = tapped
        val at = n?.let(::rectOf)
        val size = pane?.takeIf { it.isAttached }?.size
        if (n == null || at == null || size == null || !seen(at, size)) { spots.remove(tab to depth); return }
        spots[tab to depth] = Spot(n.tile?.uri.orEmpty(), r, size, n, at, roundOf(n, at))
    }

    /** The page on top is now that of the same album on another source: it still goes back where it came from. */
    fun swapped(tab: Tab, depth: Int, from: Route, to: Route) {
        spots[tab to depth]?.takeIf { it.route == from }?.let { spots[tab to depth] = it.copy(to) }
    }

    fun spotOf(s: Shown): Spot? = spots[s.tab to s.depth]?.takeIf { it.route == s.route }

    /**
     * The page on the screen, or the one on its way there: not yet the one asked for while that is only made ready
     * ([PageFlow]). What goes by the page shown (the bars over it) changes when this does; null: no pages were made yet.
     */
    var shown by mutableStateOf<Shown?>(null)

    /** The way between [a] and [b] is about to be made ready: the tile has its picture taken now, not on the way's first frame. */
    fun near(a: Shown, b: Shown) {
        if (move != null) return
        val (lower, upper) = if (a.depth < b.depth) a to b else b to a
        want(if (lower.tab == upper.tab && upper.depth == lower.depth + 1) spotOf(upper)?.uri else null)
    }
    /** It is not to be after all. */
    fun nearNoMore() { if (move == null) want(null) }

    /** Whether going between the pages [a] and [b] is a page growing out of its tile or back; otherwise as every other. */
    fun choose(a: Shown, b: Shown): Boolean {
        val (lower, upper) = if (a.depth < b.depth) a to b else b to a
        move?.let { if (it.lower == lower && it.upper == upper) { it.spot.left = b == lower; return true } }
        val s = if (lower.tab == upper.tab && upper.depth == lower.depth + 1) spotOf(upper) else null
        if (s == null || s.pane != pane?.takeIf { it.isAttached }?.size) { spotOf(upper)?.on = false; move = null; want(null); return false }
        s.on = true
        s.left = b == lower
        if (s.tile?.isAttached != true) s.tile = null
        s.lost = false
        move = Move(lower, upper, s)
        want(s.uri)
        return true
    }

    fun rises(lower: Shown, upper: Shown) = move?.let { it.lower == lower && it.upper == upper } == true

    /** The way begins, [out] of the tile or back into it: a line in the frame record. */
    fun began(out: Boolean) { FrameStats.moveEnded(record); record = FrameStats.moveBegan(if (out) "page out of its tile" else "page into its tile"); ways++ }

    /** The way has ended. */
    fun rest() { move = null; want(null); FrameStats.moveEnded(record); record = 0L }

    fun placed(s: Shown) { laid += s }
    fun gone(s: Shown) { laid -= s }

    /** The tile of [s] now, looked for again when its page has come back; a tile there still is where the page goes to. */
    private fun follow(s: Spot): TileNode? {
        val had = s.tile
        val n = had?.takeIf { it.isAttached } ?: tiles.filter { it.tile?.uri == s.uri && it.tile?.page == move?.lower }
            .mapNotNull { n -> rectOf(n)?.takeIf { seen(it, s.pane) }?.let { n to it } }
            .minByOrNull { (_, r) -> (r.center - s.at.center).getDistanceSquared() }?.first
        if (n == null) {
            if (had == null && move?.lower in laid) s.lost = true
            return null
        }
        s.tile = n
        rectOf(n)?.let { s.moved(it, roundOf(n, it)) }
        return n
    }

    /** Lays [s]'s page [q] of its way. */
    fun GraphicsLayerScope.lay(s: Spot, q: Float) {
        if (q >= 1f) return
        if (!s.lost) follow(s)
        if (s.lost) { translationX = (1f - q) * Grow.SLIDE * size.width; alpha = q.coerceIn(0f, 1f); return }
        val b = Grow.box(s.at, s.round, size.width, size.height, q)
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = b.scale; scaleY = b.scale
        translationX = b.at.left; translationY = b.at.top
        shape = BoxShape(b.at.width / b.scale, b.at.height / b.scale, b.round / b.scale)
        clip = true
        alpha = Grow.page(q)
    }

    /** Lays what is right under [s]'s page, as large as the pane, [q] of its way: of the page's shape and strength there, but where it is. */
    fun GraphicsLayerScope.layUnder(s: Spot, q: Float) {
        if (q >= 1f) return
        if (!s.lost) follow(s)
        if (s.lost) { alpha = q.coerceIn(0f, 1f); return }
        shape = PaneShape(Grow.box(s.at, s.round, size.width, size.height, q))
        clip = true
        alpha = Grow.page(q)
    }

    // ---- the frame record (docs/ALBUM_STUTTER_PLAN.md S0)

    /** When the page now on its way was asked for: the finger left the tile, or Back came (System.nanoTime). */
    private var asked = 0L
    /** The pages composed until then, and those new ([Composed]). */
    private var had = 0
    private var hadMade = 0
    /** The ways begun so far: a new one is looked at as it starts ([look]). */
    var ways by mutableIntStateOf(0)
        private set

    /** The user has just asked for another page. */
    fun asks() { FrameStats.moveAsked(); asked = clock(); had = Composed.pages; hadMade = Composed.made }

    /** When the page now asked for was: now, if [asks] was not told of it. */
    fun askedAt(): Long { if (clock() - asked !in 0L..ASKED_NS) asks(); return asked }

    /** The time of the frames ([withFrameNanos]). */
    var clock: () -> Long = System::nanoTime

    /** How long after the tap the way that just began starts, and how far on it is from then on. */
    suspend fun look() {
        val id = record
        if (id != 0L) withFrameNanos { FrameStats.moveStarted(id, it, (it - asked).coerceAtLeast(0L), had, hadMade, PageFlow.LIMIT_NS) { ns -> Grow.share(ns / 1e9f) } }
    }

    private companion object {
        /** A tap longer ago than this asked for something else. */
        const val ASKED_NS = 1_000_000_000L
    }

    /** Mostly within the pane, so that the page comes from (or goes to) something in sight. */
    private fun seen(r: Rect, size: IntSize) = r.center.x in 0f..size.width.toFloat() && r.center.y in 0f..size.height.toFloat()
}

/** null: outside the pages, where nothing grows. */
internal val LocalTileGrow = staticCompositionLocalOf<TileGrow?> { null }

/** A tile a page can grow out of: what it opens, and its picture's corners. */
internal class Tile(val grow: TileGrow, val uri: String, val round: Dp, val circle: Boolean, /** The page it is on. */ val page: Shown?)

/** null where [item] opens no page (a song, a place not loaded yet). */
@Composable
internal fun rememberTile(item: BrowseItem?, round: Dp, circle: Boolean = false): Tile? {
    val grow = LocalTileGrow.current
    val page = LocalPageLife.current?.me
    return remember(grow, item?.uri, round, circle, page) { if (grow == null || item == null || item.isTrack || item.uri.isEmpty()) null else Tile(grow, item.uri, round, circle, page) }
}

/** The tile's tap: the page it opens grows out of it. */
internal fun Tile?.tap(onClick: (() -> Unit)?): (() -> Unit)? =
    if (this == null || onClick == null) onClick else ({ grow.tap(this, onClick) })

/** The part of the tile the page grows out of: its picture (the whole tile where the words are on it). */
internal fun Modifier.tile(t: Tile?): Modifier = if (t == null) this else this then TileElement(t)

private data class TileElement(val tile: Tile) : ModifierNodeElement<TileNode>() {
    override fun create() = TileNode(tile)
    override fun update(node: TileNode) { if (node.tile !== tile) node.change(tile) }
    override fun InspectorInfo.inspectableProperties() { name = "tile" }
}

/** One tile on the screen: where it is, and, only while a page grows out of it, its picture for over that page. */
internal class TileNode(tile: Tile) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    var tile: Tile? = tile
        private set
    /** null until it is placed (a rail's cards made ahead are not). */
    var at: LayoutCoordinates? = null
        private set
    var picture: GraphicsLayer? = null
        private set
    /** What its own page draws of it then: the picture, which can be hidden there without that page being drawn again. */
    private var here: GraphicsLayer? = null
    private var hidden = false
    private var keeping = false

    override fun onAttach() { tile?.let { it.grow.join(this) } }
    override fun onDetach() { tile?.grow?.leave(this); at = null; drop() }
    fun change(t: Tile) { tile?.grow?.leave(this); tile = t; t.grow.join(this) }
    override fun onPlaced(coordinates: LayoutCoordinates) { at = coordinates }

    fun roundPx() = with(requireDensity()) { (tile?.round ?: 0.dp).toPx() }

    fun keep(on: Boolean) {
        if (keeping == on) return
        keeping = on
        if (!on) drop()
        if (isAttached) invalidateDraw()
    }

    /** While its picture is out over the pages the tile itself is not on its page, or it would be seen twice. */
    fun hide(on: Boolean) { if (hidden != on) { hidden = on; here?.alpha = if (on) 0f else 1f } }

    private fun drop() {
        listOfNotNull(picture, here).forEach { requireGraphicsContext().releaseGraphicsLayer(it) }
        picture = null; here = null; hidden = false; keeping = false
    }

    override fun ContentDrawScope.draw() {
        if (!keeping) { drawContent(); return }
        val l = picture ?: requireGraphicsContext().createGraphicsLayer().also { picture = it }
        l.record { this@draw.drawContent() }
        val h = here ?: requireGraphicsContext().createGraphicsLayer().also { here = it; it.alpha = if (hidden) 0f else 1f }
        h.record { drawLayer(l) }
        drawLayer(h)
    }
}

/**
 * One page of the pane, [me], in [pages]: a page opened from a tile grows out of it and goes back into it; the page under
 * it stands still. While one is on its way only the page that stays takes touches, and none does while one is made ready
 * for a tap.
 */
@Composable
internal fun GrownPage(grow: TileGrow, flow: PageFlow, me: Shown, pages: Transition<Shown>, /** The cover it lies on; null: it has a ground of its own. */ ground: PagesGround? = null, content: @Composable BoxScope.() -> Unit) {
    if (!flow.live(me)) return
    val spot = remember(me) { grow.spotOf(me) }
    val way = pages.animateFloat({ Grow.WAY }, "way") { spot?.standing(me, it) ?: 1f }
    // (beside the tablet's column a page goes and comes in its own place)
    val turn = if (flow.beside) PageTurn.of(pages, flow, me) else null
    fun q(s: Spot) = way.value * (1f - s.peek)
    fun GraphicsLayerScope.turned() {
        val k = turn?.ground?.value ?: return
        if (!flow.turns) return
        if (spot?.lost == true) { translationX = 0f; alpha = 1f }
        alpha *= k
    }
    val seen = me in flow.seen
    val life = remember(flow, me) { PageLife(flow, me) }
    life.turn = turn
    DisposableEffect(life) { flow.here[me] = life; life.look(); onDispose { grow.gone(me); flow.gone(me); spot?.tile?.hide(false) } }
    // (the tile's own picture, as wide as the page is now, which comes in over it: nothing under it shows through the two)
    if (spot != null) Spacer(Modifier.fillMaxSize().graphicsLayer {
        val q = q(spot)
        val out = !spot.lost && me in flow.seen && q < Grow.TILE_GONE
        if (out) { with(grow) { lay(spot, q) }; alpha = 1f }
        spot.tile?.hide(out && !spot.lost)
    }.drawBehind {
        val q = q(spot)
        if (spot.lost || me !in flow.seen || q >= Grow.TILE_GONE) return@drawBehind
        val pic = spot.tile?.picture ?: return@drawBehind
        val b = Grow.box(spot.at, spot.round, size.width, size.height, q)
        if (pic.size.width > 0) scale(b.at.width / pic.size.width / b.scale, pivot = Offset.Zero) { drawLayer(pic) }
    })
    // (what the page hides the one under it with on the way: the cover, still where it is while the page moves over it. It is
    // there until the other one is gone, a frame longer than the way)
    if (ground != null) Spacer(Modifier.fillMaxSize().graphicsLayer {
        if (flow.seen.size < 2 || me !in flow.seen || grow.move?.lower == me) alpha = 0f
        else { if (spot != null) with(grow) { layUnder(spot, q(spot)) }; turned() }
    }.ground(ground, LocalLook.current.dark, remember(grow) { { grow.pane } }))
    Living(life, Modifier.fillMaxSize().keysInto(flow, me).graphicsLayer {
            compositingStrategy = flow.picture(me)
            if (me !in flow.seen) alpha = flow.faint(me) else { if (spot != null) with(grow) { lay(spot, q(spot)) }; turned() }
        }
        .then(if (seen) Modifier else Modifier.clearAndSetSemantics { })
        .onPlaced { grow.placed(me); life.box = it }
        .pointerInput(me) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (flow.making != null && flow.peeked == null || (grow.move != null || flow.beside && flow.peeked == null && me in flow.seen) && pages.targetState != me) e.changes.forEach { it.consume() }
                }
            }
        }, content)
}

/** A finger swiping back on the page on top: a page grown out of a tile gives way a little before it is let go. */
internal class BackPeek(private val m: BrowseModel, private val flow: PageFlow, private val scope: CoroutineScope) {
    private var on: TileGrow.Move? = null
    private var from = 0f
    private var back: Job? = null

    fun start() {
        val top = flow.state.targetState
        val s = m.stack(top.tab)
        // (a Back that is not the page's: the account popup's, the player's beside it, the end of its songs' editing)
        if (m.accountOpen || m.backHeld?.invoke() == true || m.songEdit != null || top.route == null || s.lastOrNull() != top.route) return
        val under = Shown(top.tab, top.depth - 1, s.getOrNull(s.size - 2))
        if (!m.grow.choose(under, top)) return
        back?.cancel()
        on = m.grow.move
        from = on?.spot?.peek ?: 0f
        flow.peek(under)
    }

    fun move(progress: Float) { on?.spot?.let { it.peek = from + (Grow.PEEK - from) * progress.coerceIn(0f, 1f) } }

    /** The finger let go: the Back was taken by the page (it goes on from where it is) or by something else. */
    fun done() { val mv = on ?: return; if (m.stack(mv.upper.tab).size >= mv.upper.depth) cancel() else on = null }

    fun cancel() {
        val mv = on ?: return
        on = null
        back = scope.launch {
            animate(mv.spot.peek, 0f, animationSpec = Grow.WAY) { v, _ -> mv.spot.peek = v }
            flow.unpeek(mv.lower)
        }
    }
}
