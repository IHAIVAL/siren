package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.Through
import com.oneuibook.siren.next.look.WindowGround
import com.oneuibook.siren.next.look.overCover
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/*
 * The playing cover behind the phone's pages (Settings > 바탕 > 커버 그림). It lies still behind the pane while the pages come,
 * go and grow over it:
 *  - at rest it is drawn once, behind the pane; the page on it draws none;
 *  - a page on its way is a picture without the ground ([PageFlow.picture]); the ground it hides the other page with is a layer
 *    of its own right under that picture, of the same shape and strength, whose cover stays where it is on the screen;
 *  - what stands over a page's rows and hides them (its bar's back, its foot under the bottom bar) shows the ground while the page
 *    stands, and in the picture cuts the rows out instead, so that the ground under the picture is seen there.
 * Nothing of it is composed or measured on a page's way or as one song's cover goes over into the next: it is only drawn.
 */

/** The ground of the pages' pane, one for all of them. */
@Stable
internal class PagesGround {
    // (the playing song's cover, the next three songs' and the one's before)
    val window = WindowGround(listOf(Through.NOTHING), keeps = 5)
}

/** How a page looks on it: no colour of its own, its cards let it through, its quieter letters and the accent stand out of it. */
internal fun Look.onCover(): Look = copy(page = Color.Transparent, sheer = true).overCover(0.4f)

/** Whether it has a ground in colours of its own (an album, a playlist, an artist, the recap, the song previews): the playing cover does not lie behind it. */
private fun Shown.own(): Boolean = when (route) {
    null -> tab == Tab.RECAP || tab == Tab.PREVIEW
    is Route.Detail, is Route.Artist, is Route.Recap, Route.Preview -> true
    is Route.Shared -> route.id != null
    else -> false
}

/** The ground of the page [s], where it lies on the playing cover; null: it has one of its own. */
internal fun BrowseModel.groundOf(s: Shown): PagesGround? = ground.takeIf { Ground.now == Ground.PICTURE && !s.own() }

/** [content], a page of the pane, on [g]; null: on its own ground, as [look] has it. */
@Composable
internal fun OnGround(g: PagesGround?, look: Look, flow: PageFlow, me: Shown, pane: () -> LayoutCoordinates?, content: @Composable () -> Unit) {
    val life = LocalPageLife.current
    val box = remember(life) { { life?.box } }
    val paint: (@Composable (Modifier) -> Modifier)? = remember(g, look.dark, pane, box) { if (g == null) null else ({ mod -> mod.ground(g, look.dark, pane, box) }) }
    val cuts = remember(g, flow, me) { if (g == null) null else ({ flow.picture(me) == CompositingStrategy.Offscreen }) }
    CompositionLocalProvider(LocalLook provides remember(g, look) { if (g == null) look else look.onCover() }, LocalPagesGround provides g,
        LocalSheetGround provides paint, LocalGroundCuts provides cuts, content = content)
}

/** [content], home drawn [scale] as large on a page (the settings' picture of it): on the ground as home has it at that size, which goes by no place on the screen. */
@Composable
internal fun OnSmallGround(scale: Float, content: @Composable () -> Unit) {
    val g = LocalPagesGround.current
    val dark = LocalLook.current.dark
    val paint: (@Composable (Modifier) -> Modifier)? = remember(g, dark, scale) { if (g == null) null else ({ mod -> mod.smallGround(g, dark, scale) }) }
    CompositionLocalProvider(LocalSheetGround provides paint, LocalGroundCuts provides null, content = content)
}

private fun Modifier.smallGround(g: PagesGround, dark: Boolean, scale: Float): Modifier = drawBehind { with(g.window) { fill(Offset.Zero, dark, Through.NOTHING, scale) } }

/** What the page lies on, where that is the playing cover. */
private val LocalPagesGround = staticCompositionLocalOf<PagesGround?> { null }

/** A page's parts that hide its rows cut them out now, instead of showing the ground over them. null: they never do. */
internal val LocalGroundCuts = staticCompositionLocalOf<(() -> Boolean)?> { null }

/** The layer of such a part, whose content is the ground ([pageGround]): cut out of what is under it while [cuts] says so. */
internal fun Modifier.groundPart(cuts: (() -> Boolean)?): Modifier =
    if (cuts == null) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; if (cuts()) blendMode = BlendMode.DstOut }

/** The ground where this is in the window; [page]: as if what holds this had not been moved, grown or made smaller on its way. */
internal fun Modifier.ground(g: PagesGround, dark: Boolean, pane: () -> LayoutCoordinates?, page: (() -> LayoutCoordinates?)? = null): Modifier =
    this then GroundElement(g, dark, pane, page)

private data class GroundElement(val g: PagesGround, val dark: Boolean, val pane: () -> LayoutCoordinates?, val page: (() -> LayoutCoordinates?)?) : ModifierNodeElement<GroundNode>() {
    override fun create() = GroundNode(g, dark, pane, page)
    override fun update(node: GroundNode) { node.g = g; node.dark = dark; node.pane = pane; node.page = page; node.invalidateDraw() }
    override fun InspectorInfo.inspectableProperties() { name = "ground" }
}

private class GroundNode(var g: PagesGround, var dark: Boolean, var pane: () -> LayoutCoordinates?, var page: (() -> LayoutCoordinates?)?) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var at = Offset.Zero

    // (drawn anew in the same frame, and only where it has moved)
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val p = pane()?.takeIf { it.isAttached } ?: return
        g.window.room = p.findRootCoordinates().size
        val within = page?.let { it()?.takeIf { c -> c.isAttached } ?: return } ?: p
        val now = p.positionInRoot() + within.localPositionOf(coordinates, Offset.Zero)
        if (now != at) { at = now; invalidateDraw() }
    }

    override fun ContentDrawScope.draw() {
        with(g.window) { if (going) FrameStats.mark("page.ground"); fill(at, dark, Through.NOTHING) }
        drawContent()
    }
}

/**
 * Keeps [g] at the playing song's cover, that of the player and of the bars, and has the next songs' ready. [unseen]: the player
 * covers all of the pages. It goes by the states themselves: nothing is composed for it, and it goes on while the pages rest under the player.
 */
@Composable
internal fun PagesGroundFollows(g: PagesGround, state: StateFlow<PlayerState>, art: StateFlow<Map<TrackId, Art>>, unseen: () -> Boolean) {
    LaunchedEffect(g, state, art, unseen) {
        launch { g.window.follow(unseen) }
        val songs = state.map { it.track to it.prebuild }.distinctUntilChanged()
        launch {
            songs.combine(art) { (t, _), ready -> t?.let { ready[it.id]?.cover } to (t?.artUrl != null) }.distinctUntilChanged()
                .collectLatest { (cover, coming) -> g.window.turnTo(cover, coming) }
        }
        songs.combine(art) { (t, soon), ready -> soon.filter { it.id != t?.id }.mapNotNull { ready[it.id]?.cover } }.distinctUntilChanged()
            .collectLatest { covers -> for (c in covers) { Moving.rest(); g.window.of(c, ahead = true) } }
    }
}
