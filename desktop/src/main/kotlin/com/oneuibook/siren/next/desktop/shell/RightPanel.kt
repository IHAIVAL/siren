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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawWithContent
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
import com.oneuibook.siren.next.desktop.design.Zn
import com.oneuibook.siren.next.desktop.design.chrome
import com.oneuibook.siren.next.desktop.design.FilmOut
import com.oneuibook.siren.next.desktop.design.FilmPicture
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Length
import com.oneuibook.siren.next.desktop.design.MovingCover
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PlainSheet
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.ShapedCover
import com.oneuibook.siren.next.desktop.design.Segments
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.SmallRow
import com.oneuibook.siren.next.desktop.design.TAG_TALL
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.design.WordLink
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

/**
 * The panel at the right: what plays now, its lyrics, the queue; the song's info over them, for as long as it is asked for. What a tab
 * holds comes from the side its name lies on while the last one's goes; the info rises over them and goes down again.
 */
@Composable
internal fun RightPanel(p: Player, s: PlayerState, tab: PanelTab, art: com.oneuibook.siren.next.art.Art?, film: Film?, modifier: Modifier = Modifier) = ZnSheet(modifier.testTag(TAG_PANEL)) {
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
private fun Info(p: Player, s: PlayerState, art: com.oneuibook.siren.next.art.Art?) = Box(Modifier.fillMaxSize()) {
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

@Composable
private fun Tabbed(p: Player, s: PlayerState, tab: PanelTab, art: com.oneuibook.siren.next.art.Art?, film: Film?) {
    val shell = p.shell
    Column(Modifier.fillMaxSize()) {
        if (!(Zn.a && System.getenv("ZN_TABS") != "words")) Segments(listOf(PanelTab.NOW to stringResource(R.string.pc_now), PanelTab.LYRICS to stringResource(R.string.set_lyrics), PanelTab.QUEUE to stringResource(R.string.pc_queue)), tab,
            Modifier.padding(start = 12.dp, top = if (Zn.a) 6.dp else 12.dp, end = 12.dp)) { shell.open(it) }
        Changes(tab, Modifier.weight(1f).fillMaxWidth(), {
            val from = if (targetState > initialState) 1 else -1
            fadeIn(tween(Times.TAB_COMES, delayMillis = Times.TAB_WAITS)) + slideInHorizontally(tween(Times.TAB, easing = Curves.ARRIVE)) { from * it / RISE } togetherWith fadeOut(tween(Times.TAB_GOES))
        }) { t ->
            Column(Modifier.fillMaxSize()) {
                when (t) {
                    PanelTab.NOW -> if (Zn.a) ZnNow(p, s, art) else NowSide(p, s, art, film)
                    PanelTab.LYRICS -> {
                        s.track?.let { t -> SmallRow(t.title, t.artist, t.artUrl, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp), now = true) { Length(t.durationMs) } }
                        LyricsSide(p, s)
                    }
                    else -> QueueView(p, s)
                }
            }
        }
    }
}

/** The part of the panel's width, or height, by which what comes in it is off its place at first. */
private const val RISE = 16

/** The playing song's cover, whole, or its tall clip; its names, what it sounds like, and what comes next. */
@Composable
private fun NowSide(p: Player, s: PlayerState, art: com.oneuibook.siren.next.art.Art?, film: Film?) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = LocalLook.current
    val t = s.track
    if (t == null) { Note(stringResource(R.string.pc_nothing), Modifier.align(Alignment.Center)); return@BoxWithConstraints }
    val wide = maxWidth.value - 24f
    // (three songs under it have their place)
    val cover = minOf(wide, maxHeight.value - 278f).coerceAtLeast(120f)
    val scroll = rememberScrollState()
    // (under a tall clip its names have theirs, a title of two lines too, so that they stand alike for every song)
    val clip = maxHeight.value - TOP - NAMES * LocalDensity.current.fontScale
    Column(Modifier.fillMaxSize().wheel(scroll).verticalScroll(scroll).padding(horizontal = 12.dp)) {
        NowFace(p, s, t, art, film, wide, cover, clip)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(stringResource(R.string.pc_next_songs), ink(Sizes.BODY, look.text, STRONG), Modifier.weight(1f))
            WordLink(stringResource(R.string.pc_queue_open), size = 12f) { p.shell.open(PanelTab.QUEUE) }
        }
        if (s.upNext.isEmpty()) Note(stringResource(R.string.queue_empty), Modifier.padding(start = 4.dp, bottom = 8.dp))
        s.upNext.take(3).forEachIndexed { i, n ->
            SmallRow(n.title, n.artist, n.artUrl, play = { p.app.playFromQueue(i) }) { Length(n.durationMs) }
        }
    }
}

/**
 * The song [t]'s cover, [cover] dp large, with its names under it. A tall clip (docs/PC_FEATURES_PLAN.md 6.2) begins where the cover
 * does and has the names under it too: it is as [wide] as the panel and no higher than [most], so that they are seen without
 * scrolling; what is too much of it goes at its head and foot alike, down to [CUT], and from there on it grows narrower. The one
 * becomes the other, and the names and what comes next go down with it. The song's own [film] stands whole in the middle of the
 * cover's place, its mirror over and under it there, and nothing below it moves.
 */
@Composable
private fun NowFace(p: Player, s: PlayerState, t: Track, art: com.oneuibook.siren.next.art.Art?, film: Film?, wide: Float, cover: Float, most: Float) {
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
    val flat = rememberClipIn(clip?.takeIf { !it.tall })
    val out = rememberFilmOut(film, art?.sheet != null)
    val open = Modifier.hit({}, stringResource(R.string.pc_whole_twice), Mark.NONE, twice = { p.shell.whole(true) })
    Layout({
        Box(Modifier.size(cover.dp).graphicsLayer { alpha = come.cover }) {
            val shown = rememberComing(t)
            ArtSwap(shown to (clip != null || film != null), shown.artUrl, { (was, moved) -> if (moved || clip != null || film != null || was.artUrl == null || shown.artUrl == null) null else p.change.to(shown.id) },
                { Offset(it.width / 2f, it.height / 2f) }, { if (shaped) it.width / WIDE else it.width },
                // (a record's shadow and a frame's go past the cover's place)
                if (shaped) Modifier.requiredSize((cover * WIDE).dp) else Modifier.fillMaxSize().clip(form).then(open).named(stringResource(R.string.pc_whole))) { (x, _) ->
                if (shaped) PanelShape(p, x, cover, x.id == t.id, { 1f - out.much }) { 1f - flat.much } else Art(x.artUrl, Modifier.fillMaxSize(), form, px = 640, rim = true)
            }
            if (shaped) Box(Modifier.fillMaxSize().then(open).named(stringResource(R.string.pc_whole)))
            MovingCover(p.app.clips, clip?.takeIf { !it.tall }, play, Modifier.fillMaxSize(), Modifier.clip(form).border(0.7.dp, look.coverRim, form), first = flat::there)
            FilmFace(out, art, cover, fades = shaped, sizes = !p.shell.whole, Modifier.clip(form).border(0.7.dp, look.coverRim, form))
        }
        Clips(tall) { c ->
            Box(Modifier.size(size(c.shape)).graphicsLayer { alpha = come.much }.clip(form).border(0.7.dp, look.coverRim, form).then(if (come.stands) open else Modifier)) {
                ClipPicture(p.app.clips, c, play, Modifier.fillMaxSize().testTag(TAG_TALL)) { come.there(c) }
            }
        }
        NowNames(p, s, t)
    }, Modifier.fillMaxWidth().padding(top = TOP.dp)) { (still, moving, names), room ->
        val k = come.much
        val a = still.measure(Constraints())
        val b = moving.measure(Constraints())
        val n = names.measure(Constraints.fixedWidth(room.maxWidth))
        val foot = lerp(a.height, size(shape).height.roundToPx(), k)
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
                Words(t.title, ink(Sizes.SECTION, look.text, STRONG, -0.01f, 1.25f), lines = 2)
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

/** The height of a song's names with a title of two lines, dp. */
private const val NAMES = 112f
/** The widest a tall clip is cut to, and the lowest it grows, dp. */
private const val CUT = 3f / 4f
private const val LEAST = 120f
private const val TOP = 12
/** The cover's corners, dp. */
private const val ROUND = 12f
private const val WIDE = 1.32f

@Composable
private fun ZnSheet(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) =
    if (com.oneuibook.siren.next.desktop.design.Zn.on) Box(modifier.chrome(androidx.compose.ui.graphics.RectangleShape, 3), content = content) else PlainSheet(modifier, content = content)

/** MOCK: the cover from side to side with its mirror under it, the names on where it melts; further down, the song's info. */
@Composable
private fun ZnNow(p: Player, s: PlayerState, art: com.oneuibook.siren.next.art.Art?) = BoxWithConstraints(Modifier.fillMaxSize().padding(start = 2.dp, end = 10.dp, top = 6.dp)) {
    val t = s.track ?: return@BoxWithConstraints
    val w = maxWidth
    val h = maxHeight
    val scroll = rememberScrollState()
    val down = System.getenv("ZN_DOWN")?.toIntOrNull() ?: 0
    val density = LocalDensity.current.density
    androidx.compose.runtime.LaunchedEffect(down) { kotlinx.coroutines.delay(1200); scroll.scrollTo((down * density).toInt()) }
    Column(Modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape).wheel(scroll).verticalScroll(scroll)) {
        val glass = w * 0.46f
        Box(Modifier.fillMaxWidth().height(w + glass).clip(RoundedCornerShape(18.dp))) {
            Mirror(art?.sheet, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
                drawContext.canvas.save(); drawContext.canvas.clipRect(0f, w.toPx() - 1f, size.width, size.height)
                drawContent()
                drawContext.canvas.restore()
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, (w / (w + glass)) to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }) { Place.ltwh(-10f, -10f, w.value + 20f, w.value) }
            Art(t.artUrl, Modifier.size(w), androidx.compose.ui.graphics.RectangleShape, px = 640)
        }
        Box(Modifier.fillMaxWidth().offset(y = -(glass * 0.42f)).padding(horizontal = 12.dp)) { NowNames(p, s, t) }
        Box(Modifier.fillMaxWidth().offset(y = -(glass * 0.42f)).padding(top = 18.dp).height(h)) {
            Column {
                Words(stringResource(R.string.pc_song_info), ink(Sizes.BODY, LocalLook.current.text, STRONG), Modifier.padding(start = 16.dp, bottom = 6.dp))
                Box(Modifier.fillMaxSize().padding(horizontal = 8.dp).clip(RoundedCornerShape(14.dp))) {
                    StageBack(art, dark = true)
                    SongInfo(Modifier.fillMaxSize().padding(top = 6.dp), p.app, s.track) { p.shell.leave() }
                }
            }
        }
    }
}
