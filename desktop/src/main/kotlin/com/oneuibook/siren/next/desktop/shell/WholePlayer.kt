package com.oneuibook.siren.next.desktop.shell

import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.rememberTextMeasurer
import com.oneuibook.siren.next.desktop.design.shape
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
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.StageBack
import com.oneuibook.siren.next.ui.menuAnchor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal const val TAG_WHOLE = "pc_whole"
internal const val TAG_WHOLE_CLOSE = "pc_whole_close"
internal const val TAG_WHOLE_ROW = "pc_whole_row"

/** A place in the window, dp. */
internal class Spot(val left: Float, val top: Float, val w: Float, val h: Float) {
    val box get() = Place.ltwh(left, top, w, h)
}

/**
 * Where the parts of the whole window's player stand, dp (docs/DESIGN.md 10): the cover, all of it, over the row along the foot, and
 * [side], something beside it, at its right. [full]: the window covers the screen.
 */
internal class WholeSpot(val w: Float, val h: Float, private val side: Boolean, private val full: Boolean = false) {
    private val small = w < SMALL
    val margin = if (small) 32f else 56f
    /** The row takes the window's foot, and nothing comes nearer to it than [GAP]. */
    val rowTop = h - ROW
    val foot = rowTop - GAP
    /** The most of the window's width a picture has. */
    private val most = w * SHARE - margin
    /** The cover is as high as fits with its mirror under it, [mirror] high, which ends at [foot] at the lowest. */
    val cover = minOf((rowTop - HEAD) * 0.86f, most).coerceAtLeast(120f)
    val mirror = minOf(foot - HEAD - cover, cover * 0.3f).coerceAtLeast(0f)
    private fun left(wide: Float) = if (side) margin else (w - wide) / 2f
    val square = Spot(left(cover), HEAD + (foot - HEAD - cover - mirror) / 2f, cover, cover)
    /** The cover and its mirror, one piece. */
    val face = Spot(square.left, square.top, cover, cover + mirror)

    /** Where a tall clip of [shape] stands: all of it, as high as the room over the row. */
    fun tall(shape: Float): Spot {
        val high = minOf(foot - GAP, most / shape)
        return Spot(left(high * shape), GAP + (foot - GAP - high) / 2f, high * shape, high)
    }

    /** What stands at the right of a [picture]: from here on, [wordsW] wide whatever the picture is, so that no line of it breaks anew. */
    fun words(picture: Spot) = picture.left + picture.w + if (small) 32f else 56f
    val wordsW = w - words(square) - 24f

    /**
     * Where a song's own video of [shape] stands, never cut: beside the lyrics or the queue in the middle of the cover's place; with nothing beside
     * it as large as the window has room for under the upper row, of which there is none on the whole screen.
     */
    fun film(shape: Float): Spot {
        if (side) return minOf(shape, 1f).let { Spot(square.left + cover * (1f - it) / 2f, square.top + (cover - cover * it / shape) / 2f, cover * it, cover * it / shape) }
        val from = if (full) 0f else Sizes.TOP.toFloat()
        val fw = minOf(w, (h - from) * shape)
        return Spot((w - fw) / 2f, from + (h - from - fw / shape) / 2f, fw, fw / shape)
    }

    companion object {
        const val ROW = 124f
        const val GAP = 20f
        /** Over the cover, at the least. */
        const val HEAD = 40f
        const val SHARE = 0.46f
        /** Under this width of the window its margins are smaller. */
        const val SMALL = 1024f
    }
}

/**
 * The playing song over the whole window (user 2027-01-02 "대충 앨범 전체가 보이고 크고"): its cover, all of it and nothing over it, its
 * mirror under it, on the cover's own ground; at its right the lyrics or the queue, or nothing, and it stands in the middle. Everything
 * the play bar has is in one row along the foot, on that same ground ([WholeRow]). The way out comes where the mouse nears it ([AtHand]).
 * A song's own [film] stands in the cover's stead, and fills the window while nothing stands beside it: then the row and the sung line lie
 * on it, and once nobody has touched anything for a while that line alone.
 */
@Composable
internal fun WholePlayer(p: Player, s: PlayerState, time: PlayTime, art: Art?, film: Film?, full: Boolean) {
    val dark = LocalLook.current.let { remember(it.accent) { Look(true, lerp(it.accent, Color.White, 0.3f), second = Color.White.copy(alpha = 0.72f)) } }
    CompositionLocalProvider(LocalLook provides dark) {
        val menus = LocalMenus.current
        val alone = film != null && p.shell.wholeTab == null
        val still = rememberStillness(held = !alone || !s.playback.playing || menus?.open == true)
        DisposableEffect(still) { p.app.shortcuts.heard = still::key; onDispose { p.app.shortcuts.heard = {} } }
        // (what its pictures cost this PC, with the row and without, for the user's report)
        val drawn = if (film?.moves != true || !s.playback.playing) null else if (!alone) "video beside" else if (still.gone) "video by itself" else "video under the row"
        DisposableEffect(drawn) { val id = drawn?.let(FrameStats::moveBegan) ?: 0; onDispose { FrameStats.moveEnded(id) } }
        // (by the density: see the shell's own)
        val per = LocalDensity.current.density
        BoxWithConstraints(Modifier.fillMaxSize().stirs(still).background(GROUND).hit({}, mark = Mark.NONE).testTag(TAG_WHOLE)) {
            val w = constraints.maxWidth / per
            val h = constraints.maxHeight / per
            val side = p.shell.wholeTab
            if (FS) { FsPlayer(p, s, time, art, w, h); return@BoxWithConstraints }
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
            // (only the sung line lies over a picture, and needs its glass)
            behind.on = alone && film?.ready == true
            Box(Modifier.fillMaxSize().behind(behind)) {
                // (whose picture it is: the one before's, while the song's own is on its way)
                val whose = remember { arrayOfNulls<TrackId>(1) }
                if (its != null || shown == null) whose[0] = s.track?.id
                val id = whose[0]
                val moves = film != null || clip != null
                val shaped = Looks.coverLook != CoverLook.FULL
                val middle = with(LocalDensity.current) { at.square.box.let { Offset(it.cx.dp.toPx(), it.cy.dp.toPx()) } }
                val across = with(LocalDensity.current) { at.cover.dp.toPx() }
                ArtSwap(Shows(shown, film, id, moves), shown, { was -> if (id == null || was.id == id || was.art == null || shown == null || was.moves || moves) SongChange.plain() else p.change.to(id) },
                    { middle }, { across }, Modifier.fillMaxSize(), better = { was -> was.id == id && was.film == film && was.moves == moves }) { x -> if (x.art != null) Ground(p, x.art, x.film, at, come, flat, side != null, now = x.id == id) }
                MovingCover(p.app.clips, clip?.takeIf { !it.tall }, s.playback.playing, Modifier.place(at.square).clip(if (shaped) RoundedCornerShape(ROUND.dp) else TOP_ROUND), first = flat::there)
                Clips(tall, Modifier.fillMaxSize()) { c -> TallClip(p, c, at, s.playback.playing) { come.there(c) } }
            }
            Box(Modifier.place(if (film?.ready == true) at.film(film.clip.shape) else if (tall != null && come.stands) at.tall(tall.shape) else at.square)
                .hit({}, mark = Mark.NONE, twice = { p.shell.whole(false) }))
            val gone by animateFloatAsState(if (still.gone) 1f else 0f, tween(if (still.gone) PlayerMotion.CONTROLS_OUT_MS else Times.PANEL), label = "row")
            // (over a video that fills the window: the window's own buttons are white; on the whole screen the way out alone, for as long as the row is there)
            Box(Modifier.fillMaxWidth().height(SHADE.dp).graphicsLayer { alpha = large.value * if (full) 1f - gone else 1f }.background(SHADES))
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(FOOT_SHADE.dp).graphicsLayer { alpha = large.value * (1f - gone) }.background(FOOT_SHADES))
            Box(Modifier.offset(y = at.rowTop.dp).unless(still.gone).graphicsLayer { alpha = 1f - gone }) { WholeRow(p, s, time, at) }
            if (alone && film?.ready == true) SungLine(p.app, s, Modifier.layout { m, c ->
                val l = m.measure(Constraints(maxWidth = (w * 0.6f).dp.roundToPx()))
                val foot = lerp(at.rowTop, h - WholeSpot.GAP, gone).dp.roundToPx()
                layout(l.width, l.height) { l.place((c.maxWidth - l.width) / 2, foot - l.height) }
            }) { Modifier.glass(behind, SHAPE, { 1f }) { film.target.picture } }
            // (beside a clip, narrower than the cover, it moves up to it as it comes, as wide as it was)
            var shape by remember { mutableFloatStateOf(1f) }
            if (tall != null && come.stands) shape = tall.shape
            if (side != null) Box(Modifier.layout { m, _ ->
                val l = m.measure(Constraints.fixed(at.wordsW.coerceAtLeast(0f).dp.roundToPx(), (at.foot - Sizes.TOP).dp.roundToPx()))
                layout(l.width, l.height) { l.placeWithLayer(lerp(at.words(at.square), at.words(at.tall(shape)), if (shape < 1f) come.much else 0f).dp.roundToPx(), Sizes.TOP.dp.roundToPx()) }
            }) {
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
 * Cut to the cover and its mirror under it as one piece ([WholeSpot.face]), which fades out downwards; as much as it has [grown] to a
 * video that fills it, to all of the window. What fades alone is drawn in a layer of its own.
 */
private fun Modifier.face(at: WholeSpot, grown: () -> Float): Modifier = drawWithContent {
    val k = grown()
    val b = lerp(at.face.box, Place.ltwh(0f, 0f, at.w, at.h), k)
    val all = Rect(b.l.dp.toPx(), b.t.dp.toPx(), b.r.dp.toPx(), b.b.dp.toPx())
    val round = CornerRadius(ROUND.dp.toPx() * (1f - k))
    val from = (all.bottom - at.mirror.dp.toPx() * (1f - k)).roundToInt().toFloat()
    clipPath(Path().apply { addRoundRect(RoundRect(all, topLeft = round, topRight = round)) }) {
        clipRect(bottom = from) { this@drawWithContent.drawContent() }
        if (from < all.bottom) {
            val end = Rect(all.left, from, all.right, all.bottom)
            drawIntoCanvas { it.saveLayer(end, Paint()) }
            clipRect(top = from) { this@drawWithContent.drawContent() }
            drawRect(Brush.verticalGradient(*FADES, startY = from, endY = all.bottom), end.topLeft, end.size, blendMode = BlendMode.DstIn)
            drawIntoCanvas { it.restore() }
        }
    }
}

/** What the cover's mirror loses on its way down: no corner at either end, so it goes on from the cover without a line. */
private val FADES = Array(9) { i -> val t = i / 8f; t to Color.Black.copy(alpha = 1f - t * t * (3f - 2f * t)) }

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
 * The album's ground, a little darker, and over it the cover with its mirror, as much of the two as the tall clip that has [come] leaves; or
 * the song's own [film], grown out of the cover, whose mirror it takes along. [side]: something stands beside it. As a record or in a frame
 * ([CoverLook]) the cover stands without a mirror, until a moving one is there in its place ([flat]) or the film; [now]: its song plays.
 */
@Composable
private fun Ground(p: Player, a: Art, film: Film?, at: WholeSpot, come: ClipIn, flat: ClipIn, side: Boolean, now: Boolean) = Box(Modifier.fillMaxSize()) {
    StageBack(a, dark = true)
    Box(Modifier.fillMaxSize().background(DIM))
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height((WholeSpot.ROW + DARKER).dp).background(ROW_DIM))
    val seen by remember(come) { derivedStateOf { come.cover > 0f } }
    val out = rememberFilmOut(film)
    if (seen) Box(Modifier.fillMaxSize().graphicsLayer { alpha = come.cover }) {
        val cover = remember(a) { a.cover.asImageBitmap() }
        val shows = out.film
        val shaped = Looks.coverLook != CoverLook.FULL
        val level by remember(flat) { derivedStateOf { flat.much > 0f } }
        // (a record or a framed print, with an edge of its own, stands over this whole)
        if (shows == null) {
            if (!shaped || level) Box(Modifier.fillMaxSize().then(if (shaped) Modifier.graphicsLayer { alpha = flat.much } else Modifier).face(at) { 0f }) {
                Mirror(a.sheet, Modifier.fillMaxSize()) { at.square.box }
                if (!shaped) Image(cover, null, Modifier.place(at.square), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
            }
        } else {
            val to = { shape: Float -> at.film(shape).box }
            val picture = { out.at(at.square.box, to).let { VideoPlace.picture(it.cover, it.shape) } }
            Box(Modifier.fillMaxSize().then(if (shaped) Modifier.graphicsLayer { alpha = out.much } else Modifier).face(at) { if (side) 0f else out.much }) {
                // (the mirror of a video's picture is made round its middle square, a cover's round all of what stands there)
                Mirror(a.sheet, Modifier.fillMaxSize()) { if (shows.still != null) out.at(at.square.box, to).cover else picture() }
                FilmPicture(shows, cover, to(shows.clip.shape), sizes = true, picture)
            }
        }
        if (shaped) ShapedCover(p.app, a, at.square.box, now, radius = ROUND, k = { if (out.film == null) 1f else 1f - out.much }) { 1f - flat.much }
    }
}

/** A tall clip, all of it, there from its first picture on, which [first] is told. */
@Composable
private fun TallClip(p: Player, c: Clip, at: WholeSpot, play: Boolean, first: () -> Unit) {
    var there by remember { mutableStateOf(false) }
    val k by animateFloatAsState(if (there) 1f else 0f, tween(CHANGE_MS), label = "tall")
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k }) {
        ClipPicture(p.app.clips, c, play, Modifier.place(at.tall(c.shape)).clip(RoundedCornerShape(14.dp)).testTag(TAG_TALL)) { there = true; first() }
    }
}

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

/**
 * The one plateau along the window's foot, on the ground itself: the song at the left, its buttons over its time in the middle, the lyrics,
 * the queue, the device and how loud at the right. In a narrow window the names have the buttons beside ♡ under them, and the ends give way
 * before the middle does.
 */
@Composable
private fun WholeRow(p: Player, s: PlayerState, time: PlayTime, at: WholeSpot) = Box(Modifier.fillMaxWidth().height(WholeSpot.ROW.dp).testTag(TAG_WHOLE_ROW)) {
    val look = LocalLook.current
    val white = look.text
    val soft = look.text2
    val rail = white.copy(alpha = 0.24f)
    val small = at.w < WholeSpot.SMALL
    val box = if (small) 40 else 48
    val play = if (small) 54 else 60
    val gap = if (small) 6f else 14f
    val end = if (small) 20f else 32f
    val clear = if (small) 10f else 20f
    val mid = minOf(at.w * 0.36f, at.w - 2f * (END_LEAST + end + clear)).coerceAtLeast(4f * (box + gap) + play)
    val half = (at.w - mid) / 2f - clear
    val volume = (half - end - TAIL_BARE).coerceIn(40f, 120f)
    val said = rememberTextMeasurer().measure(p.app.output().name, ink(13f, white, STRONG), maxLines = 1).size.width
    val name = minOf(with(LocalDensity.current) { said.toDp().value } + 1f, NAME_MOST)
    val named = half - end - TAIL_BARE - volume >= name + NAME_SIDES
    val left = half - at.margin
    // (beside ♡ where the title keeps its room, else in the artist's line: the figures need all of theirs)
    val beside = left >= 350f
    val chips = @Composable {
        VideoChip(p, s, Modifier.padding(start = 8.dp))
        CanvasChip(p, s, Modifier.padding(start = 8.dp))
    }
    val up = lettersUp()
    Column(Modifier.align(Alignment.CenterStart).padding(start = at.margin.dp).width(left.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // (at Windows' largest letters it grows no more: all of its lines have their place in the row)
            Words(s.track?.title.orEmpty(), ink((if (small) 22f else 28f) / (up / 1.15f).coerceAtLeast(1f), white, STRONG, -0.01f, 1.2f), Modifier.weight(1f, fill = false).hit(p::album, mark = Mark.BUTTON))
            if (beside) chips()
            Heart(p, s, white, white, Modifier.padding(start = 6.dp))
            IconButton(BIcon.MORE, stringResource(R.string.pc_more), Modifier.menuAnchor("more"), ink = white, onClick = p.menus::more)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val line = ink(15f / (up / 1.3f).coerceAtLeast(1f), soft)
            Words(s.track?.artist.orEmpty(), line, Modifier.weight(1f, fill = false).hit(p::artist, mark = Mark.BUTTON))
            s.track?.album?.ifEmpty { null }?.let {
                Words(" · ", line)
                Words(it, line, Modifier.weight(1f, fill = false).hit(p::album, mark = Mark.BUTTON))
            }
            if (!beside) chips()
        }
        Row(Modifier.padding(top = 4.dp).heightIn(min = TAG_HIGH * up), verticalAlignment = Alignment.CenterVertically) {
            QualityTag(p, s, soft, Modifier.weight(1f, fill = false), all = true)
        }
    }
    Column(Modifier.align(Alignment.Center).width(mid.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap.dp)) { Controls(p, s, white, soft, look.accent, play, if (small) 30 else 34, box, 21) }
        SeekRow(p, s, time, white, rail, soft, 15f, Modifier.padding(top = 2.dp))
    }
    Row(Modifier.align(Alignment.CenterEnd).padding(end = end.dp), verticalAlignment = Alignment.CenterVertically) {
        Tail(p, s, white, soft, look.accent, rail, volume.toInt(), name = if (named) name else 0f)
    }
}

private val GROUND = Color(0xFF0B0B0D)
/** The cover's ground is this much darker than in the window. */
private val DIM = Color.Black.copy(alpha = 0.18f)
/** And a little darker still under the row, which begins [DARKER] over it, dp: soft words are read there beside a white cover too. */
private const val DARKER = 76f
private val ROW_DIM = Brush.verticalGradient(0f to Color.Transparent, DARKER / (WholeSpot.ROW + DARKER) to Color.Black.copy(alpha = 0.18f), 1f to Color.Black.copy(alpha = 0.18f))
private val PLATE_INK = Color(0xFF0C0C10)
/** The cover's corners; those at its foot go on into its mirror. */
private const val ROUND = 10f
private val TOP_ROUND = RoundedCornerShape(topStart = ROUND.dp, topEnd = ROUND.dp)
/** The right end without the device's name and the line of the loudness; and the least it is, dp. */
private const val TAIL_BARE = 2f * Sizes.CONTROL + DEVICE_BARE + Sizes.CONTROL
private const val END_LEAST = TAIL_BARE + 40f
/** How far down a video that fills the window is darker under the upper row, dp: white is seen there over a white picture too. */
private const val SHADE = 68
private val SHADES = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.52f), 0.5f to Color.Black.copy(alpha = 0.36f), 1f to Color.Transparent)
/** The same under the row: soft words are to be read over a white video. */
private const val FOOT_SHADE = 210
private val FOOT_SHADES = Brush.verticalGradient(0f to Color.Transparent, 0.38f to Color.Black.copy(alpha = 0.68f), 1f to Color.Black.copy(alpha = 0.80f))
/** What lies under white words over the cover: they are to be read over a white cover too. */
internal val PLATE = PLATE_INK.copy(alpha = 0.46f)

// MOCK ONLY, never merge: the whole window "more like a full screen" (user 2027-01-02), for pictures.
internal val FS = System.getenv("FS") == "1"
internal val FS_REST = System.getenv("FS_REST") == "1"
internal val FS_TOUCH = System.getenv("FS_TOUCH") == "1"
private val FS_TALL: String? = System.getenv("ZN_TALL")
internal val FS_CTRL get() = if (FS_TOUCH) 268f else 236f

@Suppress("DEPRECATION")
@Composable
private fun FsPlayer(p: Player, s: PlayerState, time: PlayTime, art: Art?, w: Float, h: Float) = Box(Modifier.fillMaxSize()) {
    val look = LocalLook.current
    val white = look.text
    val soft = look.text2
    val rail = white.copy(alpha = 0.24f)
    val side = p.shell.wholeTab
    StageBack(art, dark = true)
    Box(Modifier.fillMaxSize().background(DIM))
    val tall = remember { FS_TALL?.let { java.io.File(it).inputStream().use { i -> androidx.compose.ui.res.loadImageBitmap(i) } } }
    val img = tall ?: art?.let { a -> remember(a) { a.cover.asImageBitmap() } }
    val shape = img?.let { it.width.toFloat() / it.height } ?: 1f
    val ch = if (shape < 1f) h else minOf(h, w * 0.64f)
    val cw = ch * shape
    val top = (h - ch) / 2f
    if (img != null) for (layer in 0..3) Canvas(when (layer) { 0 -> Modifier.fillMaxSize().blur(44.dp); 1 -> Modifier.fillMaxSize().blur(12.dp); else -> Modifier.fillMaxSize() }) {
        val mirrors = layer < 3
        val l = 0f; val t = top.dp.toPx(); val r = cw.dp.toPx(); val b = t + ch.dp.toPx()
        val dst = androidx.compose.ui.unit.IntSize((r - l).roundToInt(), (b - t).roundToInt())
        val at = androidx.compose.ui.unit.IntOffset(0, t.roundToInt())
        fun picture() = drawImage(img, dstOffset = at, dstSize = dst, filterQuality = FilterQuality.High)
        if (!mirrors) return@Canvas
        if (layer != 0 && false) return@Canvas
        // (its mirror at the right, which melts into the ground)
        val mw = (r - l) * 0.62f
        val end = Rect(r, t, r + mw, b)
        drawIntoCanvas { it.saveLayer(end, Paint()) }
        clipRect(r, t, r + mw, b) { scale(-1f, 1f, Offset(r, (t + b) / 2f)) { picture() } }
        val fade = when (layer) {
            0 -> arrayOf(0f to Color.Black, 0.18f to Color.Black.copy(alpha = 0.5f), 0.5f to Color.Black.copy(alpha = 0.14f), 1f to Color.Transparent)
            1 -> arrayOf(0f to Color.Black, 0.07f to Color.Black.copy(alpha = 0.7f), 0.2f to Color.Transparent, 1f to Color.Transparent)
            else -> arrayOf(0f to Color.Black, 0.02f to Color.Black.copy(alpha = 0.6f), 0.055f to Color.Transparent, 1f to Color.Transparent)
        }
        drawRect(Brush.horizontalGradient(*fade, startX = r, endX = r + mw), end.topLeft, end.size, blendMode = BlendMode.DstIn)
        drawIntoCanvas { it.restore() }
        // (and over and under it where the window is higher than the cover, as on the tablet)
        if (t > 1f && layer == 1) for (up in listOf(true, false)) {
            val e = if (up) Rect(l, 0f, r, t) else Rect(l, b, r, size.height)
            drawIntoCanvas { it.saveLayer(e, Paint()) }
            clipRect(e.left, e.top, e.right, e.bottom) { scale(1f, -1f, Offset((l + r) / 2f, if (up) t else b)) { picture() } }
            drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = if (up) 0f else 0.6f), 1f to Color.Black.copy(alpha = if (up) 0.6f else 0f), startY = e.top, endY = e.bottom), e.topLeft, e.size, blendMode = BlendMode.DstIn)
            drawIntoCanvas { it.restore() }
        }
        if (layer == 2) picture()
    }
    val gap = if (w < WholeSpot.SMALL) 32f else 48f
    val end = if (FS_TOUCH) 48f else 32f
    val rw = w - cw - gap - end
    val shown = !FS_REST
    if (side != null) Box(Modifier.offset((cw + gap).dp, 0.dp).size(rw.dp, h.dp).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val from = if (shown) (h - FS_CTRL - 70f) / h else (h - 110f) / h
        val to = if (shown) (h - FS_CTRL - 6f) / h else 1f
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.07f to Color.Transparent, 0.17f to Color.Black, from to Color.Black, to to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }) {
        if (side == PanelTab.QUEUE) QueueView(p, s, Modifier.padding(bottom = 12.dp), now = false) else LyricsSide(p, s, whole = true)
    }
    val box = if (FS_TOUCH) 52 else 42
    val play = if (FS_TOUCH) 68 else 56
    Column(Modifier.align(if (side != null) Alignment.BottomStart else Alignment.CenterStart).offset(x = (cw + gap).dp).width(rw.dp).padding(bottom = if (side != null) (if (FS_TOUCH) 36 else 22).dp else 0.dp)) {
        val big = side == null
        if (shown || big) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(s.track?.title.orEmpty(), ink(if (big) 34f else 24f, white, STRONG, -0.01f, 1.2f))
                Row {
                    val line = ink(if (big) 19f else 15f, soft)
                    Words(s.track?.artist.orEmpty(), line, Modifier.weight(1f, fill = false))
                    s.track?.album?.ifEmpty { null }?.let { Words(" · ", line); Words(it, line, Modifier.weight(1f, fill = false)) }
                }
            }
        }
        if (shown || big) Column(Modifier.graphicsLayer { alpha = if (shown) 1f else 0f }) {
            Row(Modifier.padding(top = if (big) 14.dp else 6.dp).height(22.dp), verticalAlignment = Alignment.CenterVertically) { QualityTag(p, s, soft, Modifier.weight(1f, fill = false), all = true) }
            SeekRow(p, s, time, white, rail, soft, 15f, Modifier.padding(top = if (FS_TOUCH) 14.dp else 8.dp))
            Row(Modifier.fillMaxWidth().padding(top = if (FS_TOUCH) 10.dp else 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((if (FS_TOUCH) 22 else 12).dp, Alignment.CenterHorizontally)) { Controls(p, s, white, soft, look.accent, play, if (FS_TOUCH) 38 else 32, box, 21) }
            Row(Modifier.fillMaxWidth().padding(top = if (FS_TOUCH) 10.dp else 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) { Heart(p, s, white, white); IconButton(BIcon.MORE, stringResource(R.string.pc_more), ink = white, onClick = p.menus::more); if (side == PanelTab.LYRICS) Small("Aa", false, Modifier.padding(start = 4.dp)) {}; Spacer(Modifier.weight(1f)); Tail(p, s, white, soft, look.accent, rail, if (rw > 420f) 140 else 96, name = 0f) }
        }
    }
    if (shown) Row(Modifier.offset((cw + gap - 8f).dp, (if (FS_TOUCH) 20 else 8).dp).height(Sizes.CONTROL.dp).padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Chevron(white, box = 14)
        Words(stringResource(R.string.close), ink(13.5f, white, STRONG), Modifier.padding(start = 6.dp))
        if (!FS_TOUCH) KeyName("Esc", white.copy(alpha = 0.7f), white.copy(alpha = 0.14f), Modifier.padding(start = 8.dp))
    }
}
