package com.oneuibook.siren.next.desktop.shell

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.oneuibook.siren.next.R
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.desktop.design.Chevron
import com.oneuibook.siren.next.desktop.design.melt
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.state.TrackId
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.rememberPicture
import com.oneuibook.siren.next.desktop.design.ArtSwap
import com.oneuibook.siren.next.desktop.design.Changes
import com.oneuibook.siren.next.desktop.design.ClipPicture
import com.oneuibook.siren.next.desktop.design.Clips
import com.oneuibook.siren.next.desktop.design.Curves
import com.oneuibook.siren.next.desktop.design.Film
import com.oneuibook.siren.next.desktop.design.FilmOut
import com.oneuibook.siren.next.desktop.design.FilmPicture
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Length
import com.oneuibook.siren.next.desktop.design.MovingCover
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.Bare
import com.oneuibook.siren.next.desktop.design.PlainSheet
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.ShapedCover
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.SmallRow
import com.oneuibook.siren.next.desktop.design.TAG_TALL
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.design.rememberClipIn
import com.oneuibook.siren.next.desktop.design.rememberFilmOut
import com.oneuibook.siren.next.desktop.design.rememberSongClip
import com.oneuibook.siren.next.desktop.design.shape
import com.oneuibook.siren.next.desktop.design.tall
import com.oneuibook.siren.next.desktop.design.wheel
import com.oneuibook.siren.next.layout.Box as Place
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.SongInfo
import com.oneuibook.siren.next.ui.StageBack
import com.oneuibook.siren.next.ui.menuAnchor

internal const val TAG_PANEL = "pc_panel"
/** The cover and its mirror, one piece; the line over what is known of the song. */
internal const val TAG_FACE = "pc_now_face"
internal const val TAG_ABOUT = "pc_now_about"

/**
 * The panel at the right: what plays now, its lyrics, the queue; the song's info over them, for as long as it is asked for. What a tab
 * holds comes from the side its button lies on while the last one's goes; the info rises over them and goes down again. [bare]: it stands
 * beside the page, on the window's ground; else it is a sheet over the page.
 */
@Composable
internal fun RightPanel(p: Player, s: PlayerState, tab: PanelTab, art: com.oneuibook.siren.next.art.Art?, film: Film?, bare: Boolean, modifier: Modifier = Modifier) = Stands(bare, modifier.testTag(TAG_PANEL)) {
    // (under the info stays the tab it was opened from, until it is there)
    val under = remember { arrayOf(PanelTab.NOW) }
    if (tab != PanelTab.INFO) under[0] = tab
    Changes(tab == PanelTab.INFO, Modifier.fillMaxSize(), {
        if (targetState) fadeIn(tween(Times.TAB_COMES)) + slideInVertically(tween(Times.TAB, easing = Curves.ARRIVE)) { it / RISE } togetherWith ExitTransition.KeepUntilTransitionsFinished
        // (the tabs stand there again at once, under it)
        else (EnterTransition.None togetherWith fadeOut(tween(Times.PAGE)) + slideOutVertically(tween(Times.PAGE, easing = Curves.LEAVE)) { it / RISE }).apply { targetContentZIndex = -1f }
    }) { info -> if (info) Info(p, s, art) else Tabbed(p, s, under[0], art, film) }
}

@Composable
private fun Stands(bare: Boolean, modifier: Modifier, content: @Composable BoxScope.() -> Unit) = if (bare) Bare(modifier, content) else PlainSheet(modifier, content = content)

@Composable
private fun Info(p: Player, s: PlayerState, art: com.oneuibook.siren.next.art.Art?) = Box(Modifier.fillMaxSize().clip(RoundedCornerShape(Sizes.SHEET.dp))) {
    // (the phone's page, white on the cover's own ground)
    StageBack(art, dark = true)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(stringResource(R.string.pc_song_info), ink(Sizes.BODY, Color.White, STRONG), Modifier.weight(1f))
            IconButton(BIcon.CLOSE, stringResource(R.string.close), ink = Color.White, size = 12) { p.shell.open(PanelTab.NOW) }
        }
        SongInfo(Modifier.fillMaxSize().padding(top = 6.dp), p.app, s.track) { p.shell.leave() }
    }
}

/** What plays, its lyrics or the queue. Which of them is picked by the buttons of the window's upper row, and nothing is said of it here (user 2027-01-02 "맨 위에 글자 뺴고"). */
@Composable
private fun Tabbed(p: Player, s: PlayerState, tab: PanelTab, art: com.oneuibook.siren.next.art.Art?, film: Film?) =
    Changes(tab, Modifier.fillMaxSize(), {
        val from = if (targetState > initialState) 1 else -1
        fadeIn(tween(Times.TAB_COMES, delayMillis = Times.TAB_WAITS)) + slideInHorizontally(tween(Times.TAB, easing = Curves.ARRIVE)) { from * it / RISE } togetherWith fadeOut(tween(Times.TAB_GOES))
    }) { t ->
        Column(Modifier.fillMaxSize()) {
            when (t) {
                PanelTab.NOW -> NowSide(p, s, art, film)
                PanelTab.LYRICS -> {
                    s.track?.let { t -> SmallRow(t.title, t.artist, t.artUrl, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), now = true) { Length(t.durationMs) } }
                    LyricsSide(p, s)
                }
                else -> QueueView(p, s, Modifier.padding(top = 4.dp))
            }
        }
    }

/** The part of the panel's width, or height, by which what comes in it is off its place at first. */
private const val RISE = 16

/**
 * The playing song's cover, whole, and its mirror under it, or its tall clip; its names on where the mirror ends (user 2027-01-02 "미러랑
 * 곡정보로 스크롤 되게"). Further down is what is known of the song. That is asked for once the user goes there, not with every song.
 */
@Composable
private fun NowSide(p: Player, s: PlayerState, art: com.oneuibook.siren.next.art.Art?, film: Film?) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = LocalLook.current
    val t = s.track
    if (t == null) { Note(stringResource(R.string.pc_nothing), Modifier.align(Alignment.Center)); return@BoxWithConstraints }
    val h = maxHeight.value
    val wide = maxWidth.value - 2 * SIDE
    // (its names have their place under it, a title of two lines too, so that they stand alike for every song)
    val names = NAMES * LocalDensity.current.fontScale
    val cover = minOf(wide, h - TOP - MIRROR_LEAST - names).coerceAtLeast(120f)
    val under = (h - TOP - cover - names).coerceIn(MIRROR_LEAST, cover * UNDER)
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val asked by remember(scroll) { derivedStateOf { scroll.value > 0 } }
    var down by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().wheel(scroll).softEdges(scroll, fits = true).verticalScroll(scroll).padding(horizontal = SIDE.dp)) {
        NowFace(p, s, t, art, film, wide, cover, under, h - TOP - names)
        Row(Modifier.padding(top = 16.dp, bottom = 6.dp).onPlaced { down = it.positionInParent().y.roundToInt() }.hit({ scope.launch { scroll.animateScrollTo(down, tween(Times.PANEL, easing = Curves.MOVE)) } }, mark = Mark.BUTTON).testTag(TAG_ABOUT)
            .padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(stringResource(R.string.pc_song_info), ink(Sizes.BODY, look.text, STRONG), Modifier.padding(end = 6.dp))
            Chevron(look.text2)
        }
        // (so that its first card comes up to the panel's top)
        Box(Modifier.fillMaxWidth().heightIn(min = (h - ABOUT_HEAD * LocalDensity.current.fontScale).coerceAtLeast(0f).dp)) { if (asked) About(p, t, art, h) }
    }
    DeskBar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 6.dp))
}

/** What is known of the song, white on the cover's own ground as on the phone; that is made once, [h] dp high, and not again with each card that comes. */
@Composable
private fun About(p: Player, t: Track, art: com.oneuibook.siren.next.art.Art?, h: Float) = Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))) {
    Box(Modifier.matchParentSize().layout { m, c ->
        val own = m.measure(Constraints.fixed(c.maxWidth, h.dp.roundToPx().coerceAtLeast(1)))
        layout(c.maxWidth, c.maxHeight) { own.placeWithLayer(0, 0) { transformOrigin = TransformOrigin(0f, 0f); scaleY = c.maxHeight.toFloat() / own.height } }
    }) { StageBack(art, dark = true) }
    SongInfo(Modifier.fillMaxWidth().padding(top = 6.dp), p.app, t, scrolls = false) { p.shell.leave() }
}

/** The song whose cover stands there, and the sheet its mirror is of. */
private class Face(val song: Track, val moves: Boolean, val sheet: MirrorCanvas.Sheet?)

/**
 * The song [t]'s cover, [cover] dp large, with its names [under] dp below it: between them, and a little behind them, its mirror, one piece
 * with it and fading out downwards. A tall clip (docs/PC_FEATURES_PLAN.md 6.2) begins where the cover
 * does and has the names right under it: it is as [wide] as the panel and no higher than [most], so that they are seen without
 * scrolling; what is too much of it goes at its head and foot alike, down to [CUT], and from there on it grows narrower. The one
 * becomes the other, and the names go down with it. The song's own [film] stands whole in the middle of the
 * cover's place, its mirror over and under it, and nothing below it moves. A record or a framed print has no mirror.
 */
@Composable
private fun NowFace(p: Player, s: PlayerState, t: Track, art: com.oneuibook.siren.next.art.Art?, film: Film?, wide: Float, cover: Float, under: Float, most: Float) {
    val look = LocalLook.current
    val clip = rememberSongClip(p.app, t.id).takeIf { film == null }
    val tall = clip?.takeIf { it.tall }
    val come = rememberClipIn(tall)
    val size = { shape: Float -> val h = minOf(wide / shape, most.coerceAtLeast(LEAST)); DpSize(minOf(wide, h * maxOf(shape, CUT)).dp, h.dp) }
    // (the going one keeps its height until it is gone)
    var shape by remember { mutableFloatStateOf(1f) }
    if (tall != null && come.stands) shape = tall.shape
    // (under what plays over the whole window it stands still, and while the window is the small one)
    val play = s.playback.playing && !p.shell.whole && !p.shell.mini
    val form = RoundedCornerShape(ROUND.dp)
    val shaped = Looks.coverLook != CoverLook.FULL
    val moving = clip?.takeIf { !it.tall }
    val flat = rememberClipIn(moving)
    val out = rememberFilmOut(film, art?.sheet != null)
    val open = Modifier.hit({}, stringResource(R.string.pc_whole_twice), Mark.NONE, twice = { p.shell.whole(true) }).named(stringResource(R.string.pc_whole))
    // (Apple's moving cover has the mirror of its own first picture)
    val own by p.app.motionArt.ready.collectAsState()
    val clips by p.app.motion.ready.collectAsState()
    val its = own[t.id]?.takeIf { moving != null && moving === clips[t.id] }
    val mirror = if (shaped) 0f else under / NAMES_AT
    val whole = cover + mirror
    Layout({
        Box(Modifier.size(cover.dp, whole.dp).graphicsLayer { alpha = come.cover }.then(if (shaped) Modifier else Modifier.clip(RoundedCornerShape(topStart = ROUND.dp, topEnd = ROUND.dp)).melt(mirror, soft = true).testTag(TAG_FACE))) {
            val shown = rememberComing(t)
            val sheets = remember { arrayOfNulls<Pair<TrackId, MirrorCanvas.Sheet?>>(1) }
            if (shown.id == t.id && art != null) sheets[0] = t.id to art.sheet
            val moves = clip != null || film != null
            ArtSwap(Face(shown, moves, sheets[0]?.takeIf { it.first == shown.id }?.second), shown.artUrl, { was -> if (was.moves || moves || was.song.artUrl == null || shown.artUrl == null) null else p.change.to(shown.id) },
                { Offset(it.width / 2f, it.width / 2f) }, { if (shaped) it.width / WIDE else it.width },
                // (a record's shadow and a frame's go past the cover's place)
                if (shaped) Modifier.requiredSize((cover * WIDE).dp) else Modifier.fillMaxSize()) { x ->
                if (shaped) PanelShape(p, x.song, cover, x.song.id == t.id, { 1f - out.much }) { 1f - flat.much }
                else {
                    Mirror(x.sheet, Modifier.fillMaxSize()) { Place.square(0f, 0f, cover) }
                    Art(x.song.artUrl, Modifier.size(cover.dp), RectangleShape, px = 640)
                }
            }
            Box(Modifier.size(cover.dp).then(open))
            if (!shaped && its != null) Mirror(its.sheet, Modifier.fillMaxSize().graphicsLayer { alpha = flat.much }) { Place.square(0f, 0f, cover) }
            MovingCover(p.app.clips, moving, play, Modifier.size(cover.dp), if (shaped) Modifier.clip(form).border(0.7.dp, look.coverRim, form) else Modifier, first = flat::there)
            FilmFace(out, art, cover, fades = shaped, sizes = !p.shell.whole, if (shaped) Modifier.clip(form).border(0.7.dp, look.coverRim, form) else Modifier)
        }
        Clips(tall) { c ->
            Box(Modifier.size(size(c.shape)).graphicsLayer { alpha = come.much }.clip(form).border(0.7.dp, look.coverRim, form).then(if (come.stands) open else Modifier)) {
                ClipPicture(p.app.clips, c, play, Modifier.fillMaxSize().testTag(TAG_TALL)) { come.there(c) }
            }
        }
        NowNames(p, s, t)
    }, Modifier.fillMaxWidth().padding(top = TOP.dp)) { (still, clipOf, names), room ->
        val k = come.much
        val a = still.measure(Constraints())
        val b = clipOf.measure(Constraints())
        val n = names.measure(Constraints.fixedWidth(room.maxWidth))
        val foot = lerp((cover + if (shaped) 0f else under).dp.roundToPx(), size(shape).height.roundToPx(), k)
        layout(room.maxWidth, foot + n.height) {
            a.place((room.maxWidth - a.width) / 2, 0)
            b.place((room.maxWidth - b.width) / 2, 0)
            n.place(0, foot)
        }
    }
}

/** The cover of [t], [side] dp large, as a record or in its frame, in the middle of a box [WIDE] times that; the square one until a picture of it is there, and as much as [look] leaves of the other; [k]: how much there is of it at all. */
@Composable
private fun PanelShape(p: Player, t: Track, side: Float, now: Boolean, k: () -> Float, look: () -> Float) {
    val picture = rememberPicture(t.artUrl, 640)
    val room = side * (WIDE - 1f) / 2f
    if (picture == null) { Box(Modifier.fillMaxSize().padding(room.dp)) { Art(null, Modifier.fillMaxSize(), RoundedCornerShape(ROUND.dp), rim = true) }; return }
    val art = remember(picture) { com.oneuibook.siren.next.art.Art(picture.asAndroidBitmap(), Palette.DEFAULT) }
    ShapedCover(p.app, art, Place.square(room, room, side), now, radius = ROUND, k = k, look = look)
}

/** The song whose cover shows: [t], once its picture is there or is known not to come. */
@Composable
private fun rememberComing(t: Track): Track {
    var shown by remember { mutableStateOf(t) }
    val url = t.artUrl
    if (shown.artUrl == url || url == null || Images.cached(url, 640) != null) shown = t
    else DisposableEffect(url) {
        val ask = Images.load(url, 640) { shown = t }
        onDispose { ask?.let(Images::cancel) }
    }
    return shown
}

/** A song's own film as it is [out] in the place of its cover, [side] dp large: the whole of it, and its mirror in what it leaves of that. [fades]: no cover stands there that it could grow out of. */
@Composable
private fun FilmFace(out: FilmOut, art: com.oneuibook.siren.next.art.Art?, side: Float, fades: Boolean, sizes: Boolean, form: Modifier) {
    val sheet = art?.sheet
    val shows = out.film ?: return
    val square = Place.square(0f, 0f, side)
    val to = { shape: Float -> val w = side * minOf(shape, 1f); Place.ltwh((side - w) / 2f, (side - w / shape) / 2f, w, w / shape) }
    val picture = { out.at(square, to).let { VideoPlace.picture(it.cover, it.shape) } }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (fades) out.much else if (out.much > 0f) 1f else 0f }.then(form)) {
        Mirror(sheet, Modifier.fillMaxSize()) { if (shows.still != null) out.at(square, to).cover else picture() }
        FilmPicture(shows, remember(art) { art?.cover?.asImageBitmap() }, to(shows.clip.shape), sizes, picture)
    }
}

/** What the song [t] is called and sounds like. */
@Composable
private fun NowNames(p: Player, s: PlayerState, t: Track) {
    val look = LocalLook.current
    Column(Modifier.padding(start = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(t.title, ink(Sizes.SECTION, look.text, STRONG, -0.01f, 1.25f), Modifier.hit(p::album, mark = Mark.BUTTON), lines = 2)
                Row(Modifier.padding(top = 1.dp)) {
                    Words(t.artist, ink(13f, look.text2), Modifier.weight(1f, fill = false).hit(p::artist, mark = Mark.BUTTON))
                    if (t.album.isNotEmpty()) {
                        Words(" · ", ink(13f, look.text2))
                        Words(t.album, ink(13f, look.text2), Modifier.weight(1f, fill = false).hit(p::album, mark = Mark.BUTTON))
                    }
                }
            }
            VideoChip(p, s, Modifier.padding(start = 8.dp, end = 2.dp))
            CanvasChip(p, s, Modifier.padding(start = 8.dp, end = 2.dp))
            Heart(p, s, look.text, look.accent)
            IconButton(BIcon.MORE, stringResource(R.string.pc_more), Modifier.menuAnchor("more"), ink = look.text, onClick = p.menus::more)
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            QualityTag(p, s, look.text2, Modifier.weight(1f, fill = false).padding(end = 6.dp), all = true)
            val from = when (Quality.source(s)) { Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm; Source.LOCAL -> R.string.pc_music; else -> null }
            if (from != null) Words(stringResource(from), ink(11.5f, look.text2))
        }
    }
}

/** The height of a song's names with a title of two lines, dp; and of the line over what is known of it. */
private const val NAMES = 112f
private const val ABOUT_HEAD = 50f
/** The names begin this far under the cover, in covers, where there is the height; in a low panel the mirror gives way first, to no less than this, dp; and how much of the mirror is over them. */
private const val UNDER = 0.27f
private const val MIRROR_LEAST = 16f
private const val NAMES_AT = 0.64f
/** What is left at the panel's sides, dp. */
private const val SIDE = 8f
/** The widest a tall clip is cut to, and the lowest it grows, dp. */
private const val CUT = 3f / 4f
private const val LEAST = 120f
private const val TOP = 0
/** The cover's corners, dp. */
private const val ROUND = 18f
private const val WIDE = 1.32f
