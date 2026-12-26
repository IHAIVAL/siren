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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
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
import com.oneuibook.siren.next.desktop.design.rememberClipMirror
import com.oneuibook.siren.next.desktop.design.rememberFilmOut
import com.oneuibook.siren.next.desktop.design.rememberSongClip
import com.oneuibook.siren.next.desktop.design.rememberStillness
import com.oneuibook.siren.next.desktop.design.shape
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
import kotlinx.coroutines.delay

internal const val TAG_WHOLE = "pc_whole"
internal const val TAG_WHOLE_CLOSE = "pc_whole_close"
internal const val TAG_CARD_PLAYER = "pc_play_card"

/** A place in the window, dp. */
internal class Spot(val left: Float, val top: Float, val w: Float, val h: Float) {
    val box get() = Place.ltwh(left, top, w, h)
}

/** Where the parts of the whole window's player stand, dp (docs/PC_FOUNDATION_PLAN.md 4.6); [full]: the window covers the screen. */
internal class WholeSpot(private val w: Float, private val h: Float, private val side: Boolean, private val full: Boolean = false) {
    private val room = h - Sizes.TOP
    /** The cover is always all there, whatever the window's shape. */
    val cover = minOf(w * 0.38f, room - Sizes.TOP - GAP - CARD).coerceAtLeast(120f)
    /** The card is as wide as the cover, but for its buttons' sake never under [CARD_MIN]. */
    val card = maxOf(cover, CARD_MIN)
    val left = if (side) (w * 0.06f).coerceAtLeast(56f) + (card - cover) / 2f else (w - cover) / 2f
    val cardLeft = left - (card - cover) / 2f
    val top = Sizes.TOP + (room - cover - GAP - CARD) / 2f - 6f
    /** What stands at the right of it: from here to the window's side. */
    val words = left + cover + maxOf((w * 0.06f), 48f, (card - cover) / 2f + 32f)
    val wordsW = w - words - 56f
    val square = Spot(left, top, cover, cover)

    /**
     * Where a clip of a tall [shape] (its width to its height) stands, as the user chose it (docs/PC_FEATURES_PLAN.md 6.1): from under the
     * upper row to the window's foot, over the cover's middle, the card on its foot. Never wider than the card nor longer than 9 to 16.
     */
    fun tall(shape: Float): Spot {
        val tw = minOf(room * maxOf(shape, TALL), card)
        return Spot(left + (cover - tw) / 2f, Sizes.TOP.toFloat(), tw, room)
    }

    /**
     * Where a song's own video of [shape] stands, never cut (docs/PC_FEATURES_PLAN.md 6.4): beside the lyrics or the queue as wide as the
     * card, on the cover's middle and no higher than it; with nothing beside it as large as the window has room for under the upper row,
     * of which there is none on the whole screen.
     */
    fun film(shape: Float): Spot {
        if (side) {
            val fw = minOf(card, cover * shape)
            return Spot(left + (cover - fw) / 2f, top + (cover - fw / shape) / 2f, fw, fw / shape)
        }
        val from = if (full) 0f else Sizes.TOP.toFloat()
        val fw = minOf(w, (h - from) * shape)
        return Spot((w - fw) / 2f, from + (h - from - fw / shape) / 2f, fw, fw / shape)
    }

    companion object {
        const val TALL = 9f / 16f
        const val GAP = 16f
        const val CARD = 170f
        const val CARD_MIN = 340f
    }
}

/**
 * The playing song over the whole window: at the left its cover, whole, with its mirror on four sides, and under it the one plateau as a
 * card with everything the play bar has; at the right the lyrics or the queue, from under the upper row to the window's foot. Nothing
 * lies along the foot (user 12-24: "전체화면 아래에 깔지말고 왼쪽으로 보내야"), and the way out comes where the mouse nears it ([AtHand]).
 * A song's own [film] stands in the cover's stead, and fills the window while nothing stands beside it: then the sung line lies on it,
 * and once nobody has touched anything for a while that line alone.
 */
@Composable
internal fun WholePlayer(p: Player, s: PlayerState, time: PlayTime, art: Art?, film: Film?, full: Boolean) {
    val dark = LocalLook.current.let { remember(it.accent) { Look(true, it.accent, second = Color.White.copy(alpha = 0.68f)) } }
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
            val over by remember(come) { derivedStateOf { large.value > 0f || come.much > 0f } }
            behind.on = over
            Box(Modifier.fillMaxSize().behind(behind)) {
                // (whose picture it is: the one before's, while the song's own is on its way)
                val whose = remember { arrayOfNulls<TrackId>(1) }
                if (its != null || shown == null) whose[0] = s.track?.id
                val id = whose[0]
                val moves = film != null || clip != null
                val middle = with(LocalDensity.current) { at.square.box.let { Offset(it.cx.dp.toPx(), it.cy.dp.toPx()) } }
                val across = with(LocalDensity.current) { at.cover.dp.toPx() }
                ArtSwap(Shows(shown, film, id, moves), shown, { was -> if (id == null || was.id == id || was.art == null || shown == null || was.moves || moves) SongChange.plain() else p.change.to(id) },
                    { middle }, { across }, Modifier.fillMaxSize(), better = { was -> was.id == id && was.film == film && was.moves == moves }) { x -> if (x.art != null) Ground(p, x.art, x.film, at, come, flat, side != null, now = x.id == id) }
                MovingCover(p.app.clips, clip?.takeIf { !it.tall }, s.playback.playing, Modifier.place(at.square), first = flat::there)
                Clips(tall, Modifier.fillMaxSize()) { c -> TallClip(p, c, at, s.playback.playing) { come.there(c) } }
            }
            Box(Modifier.place(if (film?.ready == true) at.film(film.clip.shape) else if (tall != null && come.stands) at.tall(tall.shape) else at.square)
                .hit({}, stringResource(R.string.pc_whole_leave_twice).takeIf { !still.gone }, Mark.NONE, twice = { p.shell.whole(false) }))
            /** White words over a moving picture are read on glass. */
            val glass = @Composable { shape: Shape -> Modifier.glass(behind, shape, { maxOf(large.value, come.much) }) { film?.target?.picture } }
            val cardTop = at.top + at.cover + WholeSpot.GAP
            val gone by animateFloatAsState(if (still.gone) 1f else 0f, tween(if (still.gone) PlayerMotion.CONTROLS_OUT_MS else Times.PANEL), label = "card")
            // (the window's own buttons lie on it too, white; on the whole screen the way out alone, for as long as the card is there)
            Box(Modifier.fillMaxWidth().height(SHADE.dp).graphicsLayer { alpha = large.value * if (full) 1f - gone else 1f }.background(SHADES))
            Box(Modifier.offset(at.cardLeft.dp, cardTop.dp).unless(still.gone).graphicsLayer { alpha = 1f - gone }) { PlayCard(p, s, time, at.card, glass(CARD_FORM)) }
            if (alone && film?.ready == true) SungLine(p.app, s, Modifier.layout { m, _ ->
                val l = m.measure(Constraints(maxWidth = at.card.dp.roundToPx()))
                val foot = lerp(cardTop - SUNG_GAP, cardTop + WholeSpot.CARD, gone).dp.roundToPx()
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
        if (shows == null) {
            if (!shaped || level) Box(Modifier.fillMaxSize().then(if (shaped) Modifier.graphicsLayer { alpha = flat.much } else Modifier)) { Mirrored(a.sheet, at.cover, { at.square.box }) }
            if (!shaped) Image(cover, null, Modifier.place(at.square), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        } else {
            val to = { shape: Float -> at.film(shape).box }
            val picture = { out.at(at.square.box, to).let { VideoPlace.picture(it.cover, it.shape) } }
            Box(Modifier.fillMaxSize().then(if (shaped) Modifier.graphicsLayer { alpha = out.much } else Modifier)) {
                // (the mirror of a video's picture is made round its middle square, a cover's round all of what stands there)
                Mirrored(a.sheet, at.cover, picture, side) { if (shows.still != null) out.at(at.square.box, to).cover else picture() }
                FilmPicture(shows, cover, to(shows.clip.shape), sizes = true, picture)
            }
        }
        if (shaped) ShapedCover(p.app, a, at.square.box, now, k = { if (out.film == null) 1f else 1f - out.much }) { 1f - flat.much }
    }
}

/** A tall clip as large as the window is high, with its mirror; both there from its first picture on, which [first] is told. */
@Composable
private fun TallClip(p: Player, c: Clip, at: WholeSpot, play: Boolean, first: () -> Unit) {
    var there by remember { mutableStateOf(false) }
    val k by animateFloatAsState(if (there) 1f else 0f, tween(CHANGE_MS), label = "tall")
    val spot = at.tall(c.shape)
    val mirror = rememberClipMirror(c, spot.w, spot.h)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k }) {
        Mirrored(mirror, at.cover, { spot.box })
        ClipPicture(p.app.clips, c, play, Modifier.place(spot).testTag(TAG_TALL)) { there = true; first() }
    }
}

/**
 * The mirror [sheet] of what stands at [at] (its cell at [cell], that place itself but for a video's), melting sideways into the ground
 * before the lyrics begin: as far from it as a cover of [cover] dp's. Not so where nothing stands beside it ([melts]).
 */
@Composable
private fun Mirrored(sheet: MirrorCanvas.Sheet?, cover: Float, at: () -> Place, melts: Boolean = true, cell: () -> Place = at) {
    Mirror(sheet, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        if (!melts) return@drawWithContent
        val r = at().r.dp.toPx()
        val c = cover.dp.toPx()
        val x = size.width
        drawRect(Brush.horizontalGradient(0f to Color.Black, (r + c * 0.01f) / x to Color.Black, ((r + c * 0.34f) / x).coerceAtMost(0.999f) to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }, cell)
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

/** The one plateau as a card. [modifier]: what it lies on under its own plate, too. */
@Composable
private fun PlayCard(p: Player, s: PlayerState, time: PlayTime, w: Float, modifier: Modifier) {
    val white = Color.White
    val soft = white.copy(alpha = 0.68f)
    val rail = white.copy(alpha = 0.24f)
    Column(Modifier.width(w.dp).height(WholeSpot.CARD.dp).testTag(TAG_CARD_PLAYER).then(modifier).background(PLATE, CARD_FORM).border(1.dp, white.copy(alpha = 0.12f), CARD_FORM)
        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(s.track?.title.orEmpty(), ink(Sizes.SECTION, white, STRONG, -0.01f, 1.25f))
                Words(listOfNotNull(s.track?.artist, s.track?.album?.ifEmpty { null }).joinToString(" · "), ink(13f, soft), Modifier.padding(top = 1.dp).hit(p::artist, mark = Mark.BUTTON))
            }
            VideoChip(p, s, Modifier.padding(start = 8.dp, end = 2.dp))
            Heart(p, s, white, white)
            IconButton(BIcon.MORE, stringResource(R.string.pc_more), Modifier.menuAnchor("more"), ink = white, onClick = p.menus::more)
        }
        SeekRow(p, s, time, white, rail, soft, 15f, Modifier.padding(top = 8.dp, end = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Controls(p, s, white, soft, white, white, Color.Black, 42, 25, box = 36)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val more = 240f * (lettersUp() - 1f)
            if (w >= 380f + more) QualityTag(p, s, soft)
            Spacer(Modifier.weight(1f))
            Tail(p, s, white, soft, white, rail, if (w >= 420f + more) 84 else 56, lit = white.copy(alpha = 0.18f))
        }
    }
}

private val GROUND = Color(0xFF0B0B0D)
private val CARD_FORM = RoundedCornerShape(20.dp)
/** The sung line stands this far over the card, dp. */
private const val SUNG_GAP = 10f
/** How far down a video that fills the window is darker under the upper row, dp: white is seen there over a white picture too. */
private const val SHADE = 68
private val SHADES = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.52f), 0.5f to Color.Black.copy(alpha = 0.36f), 1f to Color.Transparent)
/** What lies under white words over the cover: they are to be read over a white cover too. */
internal val PLATE = Color(0xFF0C0C10).copy(alpha = 0.46f)
