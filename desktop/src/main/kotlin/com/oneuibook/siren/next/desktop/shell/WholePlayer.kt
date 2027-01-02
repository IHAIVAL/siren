package com.oneuibook.siren.next.desktop.shell

import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.desktop.design.ArtSwap
import com.oneuibook.siren.next.desktop.design.AtHand
import com.oneuibook.siren.next.desktop.design.CHANGE_MS
import com.oneuibook.siren.next.desktop.design.Chevron
import com.oneuibook.siren.next.desktop.design.ClipIn
import com.oneuibook.siren.next.desktop.design.ClipPicture
import com.oneuibook.siren.next.desktop.design.Clips
import com.oneuibook.siren.next.desktop.design.Film
import com.oneuibook.siren.next.desktop.design.FilmPicture
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.KeyName
import com.oneuibook.siren.next.desktop.design.MovingCover
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.ShapedCover
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.SongChange
import com.oneuibook.siren.next.desktop.design.TAG_TALL
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.behind
import com.oneuibook.siren.next.desktop.design.glass
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.rememberBehind
import com.oneuibook.siren.next.desktop.design.rememberClipIn
import com.oneuibook.siren.next.desktop.design.rememberFilmOut
import com.oneuibook.siren.next.desktop.design.rememberSongClip
import com.oneuibook.siren.next.desktop.design.rememberStillness
import com.oneuibook.siren.next.desktop.design.stirs
import com.oneuibook.siren.next.desktop.design.tall
import com.oneuibook.siren.next.desktop.design.unless
import com.oneuibook.siren.next.desktop.frame.kept
import com.oneuibook.siren.next.layout.Box as Place
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.layout.lerp
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.look.Glass
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.StageBack
import com.oneuibook.siren.next.ui.menuAnchor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal const val TAG_WHOLE = "pc_whole"
internal const val TAG_WHOLE_CLOSE = "pc_whole_close"
internal const val TAG_CARD_PLAYER = "pc_play_card"

/** A place in the window, dp. */
internal class Spot(val left: Float, val top: Float, val w: Float, val h: Float) {
    val box get() = Place.ltwh(left, top, w, h)
}

/** Where the parts of the whole window's player stand, dp (docs/PC_FOUNDATION_PLAN.md 4.6); [full]: the window covers the screen. */
internal class WholeSpot(val w: Float, val h: Float, private val side: Boolean, private val full: Boolean = false) {
    /** The part of the window the picture has beside the lyrics: from its left side and its top, never more than a square's worth wide. */
    val pane = minOf(w * PANE, h).coerceAtLeast(CARD_MIN + 2 * EDGE)
    /** The cover is always all there: as wide as the pane, or with nothing beside it as large as the window has room for. */
    val cover = if (side) pane else minOf(w, h)
    val left = if (side) 0f else (w - cover) / 2f
    val square = Spot(left, 0f, cover, cover)
    /** The pane's last stretch, over which its picture melts into the lyrics' ground; with nothing beside it, none. */
    val melt = if (side) pane * MELT else 0f
    /** The card fills the pane's foot but for an even edge, and what is on it grows with it ([scale]): not a wide card with small things. */
    val card = pane - 2 * EDGE
    val scale = (card / CARD_AT).coerceIn(1f, SCALE_MOST)
    val cardH = CARD * scale
    val cardLeft = left + (cover - card) / 2f
    val cardTop = h - EDGE - cardH
    /** What stands at the right of it: from here to the window's side. */
    val words = pane + maxOf(w * 0.04f, 44f)
    val wordsW = w - words - 56f

    /** Where a record or a framed print stands instead of the cover: things with an edge of their own, so all of them is seen between the upper row and the card. */
    val print = minOf(cover, cardTop - Sizes.TOP).coerceAtLeast(120f).let { Spot(left + (cover - it) / 2f, Sizes.TOP + (cardTop - Sizes.TOP - it) / 2f, it, it) }
    /** Where what stands for the cover does: as it is, or [shaped]. */
    fun still(shaped: Boolean) = if (shaped) print else square

    /** Where a tall clip stands: it fills the whole pane, the window's height, and what is too much of it is cut at head and foot alike. */
    val tall = Spot(left + (cover - pane) / 2f, 0f, pane, h)

    /**
     * Where a song's own video of [shape] stands, never cut (docs/PC_FEATURES_PLAN.md 6.4): beside the lyrics or the queue as wide as the
     * pane, in the middle of the room over the card; with nothing beside it as large as the window has room for under the upper row,
     * of which there is none on the whole screen.
     */
    fun film(shape: Float): Spot {
        if (side) {
            val fh = minOf(pane / shape, cardTop, cover)
            return Spot(left + (pane - fh * shape) / 2f, (cardTop - fh) / 2f, fh * shape, fh)
        }
        val from = if (full) 0f else Sizes.TOP.toFloat()
        val fw = minOf(w, (h - from) * shape)
        return Spot((w - fw) / 2f, from + (h - from - fw / shape) / 2f, fw, fw / shape)
    }

    companion object {
        const val PANE = 0.45f
        const val MELT = 0.26f
        /** Between the card and the pane's sides and foot. */
        const val EDGE = 16f
        /** The card's height, and how wide it is, where its things are as large as everywhere else. */
        const val CARD = 158f
        const val CARD_AT = 420f
        const val CARD_MIN = 340f
        const val SCALE_MOST = 1.6f
    }
}

/**
 * The playing song over the whole window: at the left its cover, whole and from side to side of its pane, its mirror under it, or its
 * tall clip over all of the pane, melting at the right into the ground; on the pane's foot the one plateau as a card of dark glass with everything the play bar has; at the right the lyrics or the queue, from under the upper row to the window's foot. Nothing
 * lies along the foot (user 12-24: "전체화면 아래에 깔지말고 왼쪽으로 보내야"), and the way out comes where the mouse nears it ([AtHand]).
 * A song's own [film] stands in the cover's stead, and fills the window while nothing stands beside it: then the sung line lies on it,
 * and once nobody has touched anything for a while that line alone.
 */
@Composable
internal fun WholePlayer(p: Player, s: PlayerState, time: PlayTime, art: Art?, film: Film?, full: Boolean) {
    val dark = LocalLook.current.let { remember(it.accent) { Look(true, it.accent, second = Color.White.copy(alpha = 0.68f)) } }
    if (com.oneuibook.siren.next.desktop.design.Zn.a) { CompositionLocalProvider(LocalLook provides dark) { ZnWhole(p, s, time, art) }; return }
    CompositionLocalProvider(LocalLook provides dark) {
        val menus = LocalMenus.current
        val alone = film != null && p.shell.wholeTab == null
        val still = rememberStillness(held = !alone || !s.playback.playing || menus?.open == true)
        DisposableEffect(still) { p.app.shortcuts.heard = still::key; onDispose { p.app.shortcuts.heard = {} } }
        // (what its pictures cost this PC, with the glass and without, for the user's report)
        val drawn = if (film?.moves != true || !s.playback.playing) null else if (!alone) "video beside" else if (still.gone) "video by itself" else "video under the card"
        DisposableEffect(drawn) { val id = drawn?.let(FrameStats::moveBegan) ?: 0; onDispose { FrameStats.moveEnded(id) } }
        // (by the density: see the shell's own)
        val per = LocalDensity.current.density
        BoxWithConstraints(Modifier.fillMaxSize().stirs(still).background(GROUND).hit({}, mark = Mark.NONE).testTag(TAG_WHOLE)) {
            val w = constraints.maxWidth / per
            val h = constraints.maxHeight / per
            val side = p.shell.wholeTab
            val at = remember(w, h, side != null, full) { WholeSpot(w, h, side != null, full) }
            val clip = rememberSongClip(p.app, s.track?.id).takeIf { film == null }
            val tall = clip?.takeIf { it.tall }
            val come = rememberClipIn(tall)
            val flat = rememberClipIn(clip?.takeIf { !it.tall })
            val own by p.app.motionArt.ready.collectAsState()
            val moving by p.app.motion.ready.collectAsState()
            // (Apple's moving cover stands on its own first picture, its mirror and ground too, as on the phone)
            val its = s.track?.id?.let { id -> own[id]?.takeIf { clip != null && clip === moving[id] } } ?: art
            val shown = rememberHeld(its, wait = s.track?.artUrl != null && film == null)
            val behind = rememberBehind()
            val large = animateFloatAsState(if (alone && film?.ready == true) 1f else 0f, tween(CHANGE_MS), label = "film behind")
            // (the card always lies over a picture)
            behind.on = true
            Box(Modifier.fillMaxSize().behind(behind)) {
                // (whose picture it is: the one before's, while the song's own is on its way)
                val whose = remember { arrayOfNulls<TrackId>(1) }
                if (its != null || shown == null) whose[0] = s.track?.id
                val id = whose[0]
                val moves = film != null || clip != null
                val shaped = Looks.coverLook != CoverLook.FULL
                val middle = with(LocalDensity.current) { at.still(shaped).box.let { Offset(it.cx.dp.toPx(), it.cy.dp.toPx()) } }
                val across = with(LocalDensity.current) { at.still(shaped).w.dp.toPx() }
                ArtSwap(Shows(shown, film, id, moves), shown, { was -> if (id == null || was.id == id || was.art == null || shown == null || was.moves || moves) SongChange.plain() else p.change.to(id) },
                    { middle }, { across }, Modifier.fillMaxSize(), better = { was -> was.id == id && was.film == film && was.moves == moves }) { x -> if (x.art != null) Ground(p, x.art, x.film, at, come, flat, side != null, now = x.id == id) }
                Box(Modifier.fillMaxSize().melts(at)) { MovingCover(p.app.clips, clip?.takeIf { !it.tall }, s.playback.playing, Modifier.place(at.square), first = flat::there) }
                Clips(tall, Modifier.fillMaxSize()) { c -> TallClip(p, c, at, s.playback.playing) { come.there(c) } }
            }
            Box(Modifier.place(if (film?.ready == true) at.film(film.clip.shape) else if (tall != null && come.stands) at.tall else at.square)
                .hit({}, mark = Mark.NONE, twice = { p.shell.whole(false) }))
            /** White words over a picture are read on glass. */
            val glass = @Composable { shape: Shape -> Modifier.glass(behind, shape, { 1f }) { film?.target?.picture } }
            val gone by animateFloatAsState(if (still.gone) 1f else 0f, tween(if (still.gone) PlayerMotion.CONTROLS_OUT_MS else Times.PANEL), label = "card")
            // (the window's own buttons lie on it too, white; on the whole screen the way out alone, for as long as the card is there)
            Box(Modifier.fillMaxWidth().height(SHADE.dp).graphicsLayer { alpha = large.value * if (full) 1f - gone else 1f }.background(SHADES))
            // (a record or a framed print stands under it, on the ground)
            val bare = Looks.coverLook != CoverLook.FULL && !(tall != null && come.stands)
            (if (tall != null && come.stands) at.tall else at.square).let { on ->
                Box(Modifier.offset(on.left.dp).size(on.w.dp, SHADE.dp).graphicsLayer { alpha = SHADE_BESIDE * (1f - large.value) * if (bare) flat.much else 1f }.melts(at).background(SHADES))
            }
            // (words alone are read on the picture's own foot, darker there)
            if (CardFace.now == CardFace.TEXT) FootShade(at, over = { large.value }) { 1f - gone }
            Box(Modifier.offset(at.cardLeft.dp, at.cardTop.dp).unless(still.gone).graphicsLayer { alpha = 1f - gone }) { PlayCard(p, s, time, at, glass(CARD_FORM)) }
            if (alone && film?.ready == true) SungLine(p.app, s, Modifier.layout { m, _ ->
                val l = m.measure(Constraints(maxWidth = at.card.dp.roundToPx()))
                val foot = lerp(at.cardTop - SUNG_GAP, at.cardTop + at.cardH, gone).dp.roundToPx()
                layout(l.width, l.height) { l.place(at.cardLeft.dp.roundToPx(), foot - l.height) }
            }) { glass(SHAPE) }
            if (side != null) Box(Modifier.offset(at.words.dp, Sizes.TOP.dp).size(at.wordsW.dp, (h - Sizes.TOP).dp)) {
                if (side == PanelTab.QUEUE) QueueView(p, s, Modifier.padding(bottom = 12.dp), now = false)
                else LyricsSide(p, s, whole = true)
            }
            AtHand(Alignment.TopStart, PaddingValues(start = 12.dp, top = 6.dp, end = 64.dp, bottom = 64.dp), Modifier.kept(), still.gone) {
                Row(Modifier.height(Sizes.CONTROL.dp).testTag(TAG_WHOLE_CLOSE).hit({ p.shell.whole(false) }, mark = Mark.BUTTON).background(PLATE, SquircleShape).border(1.dp, Color.White.copy(alpha = 0.12f), SquircleShape)
                    .padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chevron(Color.White, box = 14)
                    Words(stringResource(R.string.close), ink(13.5f, Color.White, STRONG), Modifier.padding(start = 6.dp))
                    KeyName("Esc", Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.14f), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

private fun Modifier.place(at: Spot) = offset(at.left.dp, at.top.dp).size(at.w.dp, at.h.dp)

/**
 * This, with its left side on the window's, melting out over the pane's last stretch ([WholeSpot.melt]): the picture fills its pane and
 * still ends in no line beside the lyrics (user 12-28 "가운데 블러"), as the phone's stage does on two columns. Nothing of it is left at
 * the pane's edge, so none lies under the words. What is melted alone is drawn in a layer of its own, the rest as it was.
 */
private fun Modifier.melts(at: WholeSpot): Modifier = if (at.melt <= 0f) this else drawWithContent {
    val end = at.pane.dp.toPx().roundToInt() - 1f
    val from = (end - at.melt.dp.toPx()).roundToInt().toFloat()
    clipRect(right = from) { this@drawWithContent.drawContent() }
    clipRect(left = from, right = end + 1f) {
        drawIntoCanvas { it.saveLayer(Rect(from, 0f, end + 1f, size.height), Paint()) }
        this@drawWithContent.drawContent()
        drawRect(Brush.horizontalGradient(*MELTS, startX = from, endX = end), blendMode = BlendMode.DstIn)
        drawIntoCanvas { it.restore() }
    }
}

/** All there at 0, nothing at 1, with no corner at either end. */
private val MELTS = Array(9) { i -> val t = i / 8f; t to Color.Black.copy(alpha = 1f - t * t * (3f - 2f * t)) }

/** The song [id]'s ground, by its cover: its own video belongs to it. [moves]: it has one, or a clip. */
private class Shows(val art: Art?, val film: Film?, val id: TrackId?, val moves: Boolean)

/** [art], and for a moment the one before while a song's own is still on its way ([wait]): the one gives way to the other, not to nothing. */
@Composable
private fun rememberHeld(art: Art?, wait: Boolean): Art? {
    var last by remember { mutableStateOf(art) }
    if (art != null || !wait) last = art
    LaunchedEffect(art == null) { if (art == null) { delay(HOLD_MS); last = null } }
    return art ?: last
}

private const val HOLD_MS = 1_500L

/**
 * The album's ground, and over it the cover with its mirror, as much of the two as the tall clip that has [come] leaves; or the song's
 * own [film], grown out of the cover, whose mirror it takes along. [side]: something stands beside it. As a record or in a frame
 * ([CoverLook]) the cover stands without a mirror, until a moving one is there in its place ([flat]) or the film; [now]: its song plays.
 */
@Composable
private fun Ground(p: Player, a: Art, film: Film?, at: WholeSpot, come: ClipIn, flat: ClipIn, side: Boolean, now: Boolean) = Box(Modifier.fillMaxSize()) {
    StageBack(a, dark = true)
    val seen by remember(come) { derivedStateOf { come.cover > 0f } }
    val out = rememberFilmOut(film)
    if (seen) Box(Modifier.fillMaxSize().graphicsLayer { alpha = come.cover }) {
        val cover = remember(a) { a.cover.asImageBitmap() }
        val shows = out.film
        val shaped = Looks.coverLook != CoverLook.FULL
        val level by remember(flat) { derivedStateOf { flat.much > 0f } }
        // (a record or a framed print, with an edge of its own, stands over this whole)
        Box(Modifier.fillMaxSize().melts(at)) { if (shows == null) {
            if (!shaped || level) Box(Modifier.fillMaxSize().then(if (shaped) Modifier.graphicsLayer { alpha = flat.much } else Modifier)) { Mirrored(a.sheet, { at.square.box }, { at.square.box }) }
            if (!shaped) Image(cover, null, Modifier.place(at.square), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        } else {
            val to = { shape: Float -> at.film(shape).box }
            val picture = { out.at(at.square.box, to).let { VideoPlace.picture(it.cover, it.shape) } }
            Box(Modifier.fillMaxSize().then(if (shaped) Modifier.graphicsLayer { alpha = out.much } else Modifier)) {
                // (the mirror of a video's picture is made round its middle square, a cover's round all of what stands there)
                Mirrored(a.sheet, picture, { if (side) at.square.box else lerp(at.square.box, Place.ltwh(0f, 0f, at.w, at.h), out.much) }) { if (shows.still != null) out.at(at.square.box, to).cover else picture() }
                FilmPicture(shows, cover, to(shows.clip.shape), sizes = true, picture)
            }
        } }
        if (shaped) ShapedCover(p.app, a, at.print.box, now, k = { if (out.film == null) 1f else 1f - out.much }) { 1f - flat.much }
    }
}

/** A tall clip over the whole pane, there from its first picture on, which [first] is told. */
@Composable
private fun TallClip(p: Player, c: Clip, at: WholeSpot, play: Boolean, first: () -> Unit) {
    var there by remember { mutableStateOf(false) }
    val k by animateFloatAsState(if (there) 1f else 0f, tween(CHANGE_MS), label = "tall")
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k }.melts(at)) {
        ClipPicture(p.app.clips, c, play, Modifier.place(at.tall).testTag(TAG_TALL)) { there = true; first() }
    }
}

/** The mirror [sheet] of what stands at [at] (its cell at [cell], that place itself but for a video's), over it and under it: none beyond the sides of [within]. */
@Composable
private fun Mirrored(sheet: MirrorCanvas.Sheet?, at: () -> Place, within: () -> Place, cell: () -> Place = at) =
    Mirror(sheet, Modifier.fillMaxSize().drawWithContent {
        val a = within()
        clipRect(a.l.dp.toPx(), 0f, a.r.dp.toPx(), size.height) { this@drawWithContent.drawContent() }
    }, cell)

/** The mirror [sheet] with its cell at [cell]. */
@Composable
internal fun Mirror(sheet: MirrorCanvas.Sheet?, modifier: Modifier, cell: () -> Place) {
    val pen = remember { MirrorCanvas.Pen() }
    Canvas(modifier) {
        if (sheet == null) return@Canvas
        val c = cell()
        drawIntoCanvas { MirrorCanvas.draw(it.androidCanvas, sheet, RectF(c.l.dp.toPx(), c.t.dp.toPx(), c.r.dp.toPx(), c.b.dp.toPx()), 1f, pen) }
    }
}

/** The one plateau as a card, all of it as large as [WholeSpot.scale] says. [modifier]: what it lies on under its own plate, too. */
@Composable
private fun PlayCard(p: Player, s: PlayerState, time: PlayTime, at: WholeSpot, modifier: Modifier) {
    val d = LocalDensity.current
    Box(Modifier.size(at.card.dp, at.cardH.dp).testTag(TAG_CARD_PLAYER).then(when (CardFace.now) {
        CardFace.TEXT -> Modifier
        CardFace.GLASS -> modifier.background(CARD_PLATE, CARD_FORM).border(1.dp, CARD_RIM, CARD_FORM)
        CardFace.GLOW -> modifier.background(CARD_PLATE, CARD_FORM).coverGlow(remember(s.palette) { s.palette.lights() }).border(1.dp, CARD_RIM, CARD_FORM)
    })) {
        CompositionLocalProvider(LocalDensity provides remember(d, at.scale) { Density(d.density * at.scale, d.fontScale) }) { CardParts(p, s, time, at.card / at.scale) }
    }
}

/** The two clearest colours of a cover: a white one with something red on it glows red, not grey. */
private fun Palette.lights(): List<Int> {
    fun clear(c: Int) = listOf(c shr 16 and 255, c shr 8 and 255, c and 255).let { it.max() - it.min() }
    return (glow + corners).distinct().sortedByDescending(::clear).take(2)
}

/** [c] as a light in dark glass: its own colour, a yellow or a white one darker than the others. */
private fun glowOf(c: Int): Color {
    val light = lerp(Color(Glass.washColour(c)), Color.Black, 0.18f)
    val over = light.luminance() / GLOW_MOST
    if (over <= 1f) return light
    val k = over.pow(-1 / 2.2f)
    return Color(light.red * k, light.green * k, light.blue * k)
}

/** The cover's own two colours in the glass, from its lower left and its upper right corner. They stand still: a card at rest draws nothing. */
private fun Modifier.coverGlow(colours: List<Int>): Modifier = if (colours.isEmpty()) this else clip(CARD_FORM).drawBehind {
    val r = maxOf(size.width, size.height)
    fun light(c: Int, x: Float, y: Float, far: Float, much: Float) = glowOf(c).let { drawRect(Brush.radialGradient(listOf(it, it.copy(alpha = 0f)), Offset(size.width * x, size.height * y), r * far), alpha = much) }
    light(colours[0], 0.1f, 1f, 0.95f, 0.62f)
    light(colours.getOrElse(1) { colours[0] }, 0.92f, 0f, 0.8f, 0.5f)
}

/** The picture's foot, darker under white words, from a little over them on: over the window's width as [over] a video that fills it. */
@Composable
private fun FootShade(at: WholeSpot, over: () -> Float, much: () -> Float) = Box(Modifier.fillMaxSize().melts(at).drawBehind {
    val k = much()
    if (k <= 0f) return@drawBehind
    val top = (at.cardTop - FOOT_OVER).dp.toPx()
    val l = lerp(at.cardLeft - WholeSpot.EDGE, 0f, over()).dp.toPx()
    val r = lerp(at.cardLeft + at.card + WholeSpot.EDGE, at.w, over()).dp.toPx()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color.Black.copy(alpha = 0.50f), 1f to Color.Black.copy(alpha = 0.72f), startY = top, endY = size.height), Offset(l, top), Size(r - l, size.height - top), alpha = k)
})

@Composable
private fun CardParts(p: Player, s: PlayerState, time: PlayTime, w: Float) {
    val white = Color.White
    val soft = white.copy(alpha = 0.68f)
    val rail = white.copy(alpha = 0.24f)
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(s.track?.title.orEmpty(), ink(Sizes.SECTION, white, STRONG, -0.01f, 1.25f))
                // (the figures beside the artist: under them the buttons and a long device's name left room for the codec alone, user 12-28)
                Row(Modifier.height(TAG_HIGH * lettersUp()), verticalAlignment = Alignment.CenterVertically) {
                    Words(listOfNotNull(s.track?.artist, s.track?.album?.ifEmpty { null }).joinToString(" · "), ink(13f, soft), Modifier.weight(1f, fill = false).hit(p::artist, mark = Mark.BUTTON))
                    QualityTag(p, s, soft, Modifier.padding(start = 8.dp).widthIn(max = (w / 2f).dp), all = true)
                }
            }
            VideoChip(p, s, Modifier.padding(start = 8.dp, end = 2.dp))
            CanvasChip(p, s, Modifier.padding(start = 8.dp, end = 2.dp))
            Heart(p, s, white, white)
            IconButton(BIcon.MORE, stringResource(R.string.pc_more), Modifier.menuAnchor("more"), ink = white, onClick = p.menus::more)
        }
        SeekRow(p, s, time, white, rail, soft, 15f, Modifier.padding(top = 5.dp, end = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Controls(p, s, white, soft, white, white, Color.Black, 42, 25, box = 36)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val more = 240f * (lettersUp() - 1f)
            Spacer(Modifier.weight(1f))
            Tail(p, s, white, soft, white, rail, if (w >= LONG_VOLUME + more) 84 else 48, lit = white.copy(alpha = 0.18f))
        }
    }
}

private val GROUND = Color(0xFF0B0B0D)
private val PLATE_INK = Color(0xFF0C0C10)
private val CARD_FORM = RoundedCornerShape(26.dp)
/** Over a white picture the glass is no lighter than a dark grey: the card's soft words are to be read there too. */
private val CARD_PLATE = PLATE_INK.copy(alpha = 0.56f)
/** No light of a cover in the glass is brighter than this (relative luminance), for the same words. */
private const val GLOW_MOST = 0.08f
private val CARD_RIM = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.30f), 0.5f to Color.White.copy(alpha = 0.08f), 1f to Color.White.copy(alpha = 0.14f))
/** How far over the words the picture begins to be darker, dp. */
private const val FOOT_OVER = 72f
/** From this width of the card on its volume line is the long one, dp. */
private const val LONG_VOLUME = 448f
/** The sung line stands this far over the card, dp. */
private const val SUNG_GAP = 10f
/** How far down a video that fills the window is darker under the upper row, dp: white is seen there over a white picture too. */
private const val SHADE = 68
/** As much of that lies on a cover or a tall clip: the way out is white over a white one. */
private const val SHADE_BESIDE = 0.7f
private val SHADES = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.52f), 0.5f to Color.Black.copy(alpha = 0.36f), 1f to Color.Transparent)
/** What lies under white words over the cover: they are to be read over a white cover too. */
internal val PLATE = PLATE_INK.copy(alpha = 0.46f)


/** MOCK of 01-02, never merge: the whole window as the shell's own ground, the cover whole with its mirror, the bar where it always is. */
@Composable
private fun ZnWhole(p: Player, s: PlayerState, time: PlayTime, art: Art?) = BoxWithConstraints(Modifier.fillMaxSize().background(GROUND).hit({}, mark = Mark.NONE).testTag(TAG_WHOLE)) {
    val white = Color.White
    val soft = white.copy(alpha = 0.68f)
    val rail = white.copy(alpha = 0.24f)
    val w = maxWidth.value
    val h = maxHeight.value
    val bar = 124f
    val side = p.shell.wholeTab
    val share = System.getenv("ZN_C")?.toFloatOrNull() ?: 0.46f
    val top = 40f
    val room = h - bar - top
    val c = minOf(room * 0.86f, w * share - 56f)
    val gap = 20f
    val glass = minOf(room - c - gap, c * 0.3f)
    val left = if (side == null) (w - c) / 2f else 56f
    val y = top + (room - gap - c - glass) / 2f
    com.oneuibook.siren.next.ui.StageBack(art, dark = true)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
    val tall = remember { System.getenv("ZN_TALL")?.let { org.jetbrains.skia.Image.makeFromEncoded(java.io.File(it).readBytes()).let { i -> androidx.compose.ui.graphics.ImageBitmap(i.width, i.height).also { b -> androidx.compose.ui.graphics.Canvas(b).nativeCanvas.drawImage(i, 0f, 0f) } } } }
    val th = h - bar - 20f - gap
    val tw = th * 9f / 16f
    val edge = if (tall != null) (if (side == null) (w - tw) / 2f else 56f) + tw else left + c
    if (tall != null) androidx.compose.foundation.Image(tall, null, Modifier.offset((edge - tw).dp, 20.dp).size(tw.dp, th.dp).clip(RoundedCornerShape(14.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop) else
    Box(Modifier.offset(left.dp, y.dp).size(c.dp, (c + glass).dp)) {
        Mirror(art?.sheet, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
            drawContext.canvas.save(); drawContext.canvas.clipRect(0f, c.dp.toPx() - 1f, size.width, size.height)
            drawContent()
            drawContext.canvas.restore()
            drawRect(Brush.verticalGradient(0f to Color.Black, (c / (c + glass)) to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }) { Place.ltwh(-10f, -10f, c + 20f, c) }
        com.oneuibook.siren.next.browse.Art(s.track?.artUrl, Modifier.size(c.dp).clip(RoundedCornerShape(10.dp)), androidx.compose.ui.graphics.RectangleShape, px = 1024)
    }
    if (side != null) {
        val x = edge + 56f
        Box(Modifier.offset(x.dp, Sizes.TOP.dp).size((w - x - 24f).dp, (h - bar - gap - Sizes.TOP).dp)) {
            if (side == PanelTab.QUEUE) QueueView(p, s, Modifier.padding(bottom = 12.dp), now = false) else LyricsSide(p, s, whole = true)
        }
    }
    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(bar.dp).padding(start = 56.dp, end = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Words(s.track?.title.orEmpty(), ink(28f, white, STRONG, -0.01f, 1.2f), Modifier.weight(1f, fill = false))
                Heart(p, s, white, white, Modifier.padding(start = 6.dp))
            }
            Words(listOfNotNull(s.track?.artist, s.track?.album?.ifEmpty { null }).joinToString(" · "), ink(15f, soft))
            QualityTag(p, s, soft, Modifier.padding(top = 4.dp), all = true)
        }
        Column(Modifier.size((w * 0.40f).dp, bar.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Controls(p, s, white, soft, white, white, Color.Black, 60, 34, box = 48) }
            SeekRow(p, s, time, white, rail, soft, 15f, Modifier.padding(top = 2.dp))
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Tail(p, s, white, soft, LocalLook.current.accent, rail, 120)
        }
    }
}
