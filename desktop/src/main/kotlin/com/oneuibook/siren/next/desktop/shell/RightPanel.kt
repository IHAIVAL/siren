package com.oneuibook.siren.next.desktop.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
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
import com.oneuibook.siren.next.desktop.design.ClipPicture
import com.oneuibook.siren.next.desktop.design.Clips
import com.oneuibook.siren.next.desktop.design.Film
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

/** The panel at the right: what plays now, its lyrics, the queue; the song's info over them, for as long as it is asked for. */
@Composable
internal fun RightPanel(p: Player, s: PlayerState, tab: PanelTab, art: com.oneuibook.siren.next.art.Art?, film: Film?, modifier: Modifier = Modifier) = PlainSheet(modifier.testTag(TAG_PANEL)) {
    val shell = p.shell
    val look = LocalLook.current
    if (tab == PanelTab.INFO) {
        // (the phone's page, white on the cover's own ground)
        StageBack(art, dark = true)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(stringResource(R.string.pc_song_info), ink(Sizes.BODY, Color.White, STRONG), Modifier.weight(1f))
                IconButton(BIcon.CLOSE, stringResource(R.string.close), ink = Color.White, size = 12) { shell.open(PanelTab.NOW) }
            }
            SongInfo(Modifier.fillMaxSize().padding(top = 6.dp), p.app, s.track) { shell.leave() }
        }
        return@PlainSheet
    }
    Column(Modifier.fillMaxSize()) {
        Segments(listOf(PanelTab.NOW to stringResource(R.string.pc_now), PanelTab.LYRICS to stringResource(R.string.set_lyrics), PanelTab.QUEUE to stringResource(R.string.pc_queue)), tab,
            Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp)) { shell.open(it) }
        when (tab) {
            PanelTab.NOW -> NowSide(p, s, art, film)
            PanelTab.LYRICS -> {
                s.track?.let { t -> SmallRow(t.title, t.artist, t.artUrl, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp), now = true) { Length(t.durationMs) } }
                LyricsSide(p, s)
            }
            else -> QueueView(p, s)
        }
    }
}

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
    val shows = constraints.maxHeight
    Column(Modifier.fillMaxSize().wheel(scroll).verticalScroll(scroll).padding(horizontal = 12.dp)) {
        NowFace(p, s, t, art, film, wide, cover) { scroll.value + shows }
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
 * The song [t]'s cover, [cover] dp large, with its names under it. A tall clip (docs/PC_FEATURES_PLAN.md 6.2) is as [wide] as the panel,
 * whole, begins where the cover does and has the names on its foot, in a low window on the foot of what is seen of it ([seen]: how far
 * down the panel shows it, px); the one becomes the other, and what comes next goes down with it. The song's own [film] stands whole
 * in the middle of the cover's place, its mirror over and under it there, and nothing below it moves.
 */
@Composable
private fun NowFace(p: Player, s: PlayerState, t: Track, art: com.oneuibook.siren.next.art.Art?, film: Film?, wide: Float, cover: Float, seen: () -> Int) {
    val look = LocalLook.current
    val clip = rememberSongClip(p.app, t.id).takeIf { film == null }
    val tall = clip?.takeIf { it.tall }
    val come = rememberClipIn(tall)
    // (the going one keeps its height until it is gone)
    var high by remember { mutableFloatStateOf(0f) }
    if (tall != null && come.stands) high = wide / tall.shape
    // (under what plays over the whole window it stands still, and while the window is the small one)
    val play = s.playback.playing && !p.shell.whole && !p.shell.mini
    val form = RoundedCornerShape(ROUND.dp)
    val shaped = Looks.coverLook != CoverLook.FULL
    val flat = rememberClipIn(clip?.takeIf { !it.tall })
    val out = rememberFilmOut(film, art?.sheet != null)
    /** How much of the clip's foot is below what is seen. */
    fun Density.under() = ((TOP + high).dp.roundToPx() - seen()).coerceIn(0, (high * 0.6f).dp.roundToPx())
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
            Box(Modifier.size(wide.dp, (wide / c.shape).dp).graphicsLayer { alpha = come.much }.clip(form).border(0.7.dp, look.coverRim, form).then(if (come.stands) open else Modifier)) {
                ClipPicture(p.app.clips, c, play, Modifier.fillMaxSize().testTag(TAG_TALL)) { come.there(c) }
                Box(Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -under()) }.fillMaxWidth().height(FOOT.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))))
            }
        }
        NowNames(p, s, t, come.much)
    }, Modifier.fillMaxWidth().padding(top = TOP.dp)) { (still, moving, names), room ->
        val k = come.much
        val a = still.measure(Constraints())
        val b = moving.measure(Constraints())
        val n = names.measure(Constraints.fixedWidth(room.maxWidth))
        val foot = high.dp.roundToPx()
        layout(room.maxWidth, lerp(a.height + n.height, foot, k)) {
            a.place((room.maxWidth - a.width) / 2, 0)
            b.place((room.maxWidth - b.width) / 2, 0)
            n.place(0, lerp(a.height, foot - under() - n.height - 8.dp.roundToPx(), k))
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

/** What the song [t] is called and sounds like; [on]: how much of it lies on a clip, 0 to 1, where it is white. */
@Composable
private fun NowNames(p: Player, s: PlayerState, t: Track, on: Float) {
    val look = LocalLook.current
    val text = lerp(look.text, Color.White, on)
    val soft = lerp(look.text2, Color.White.copy(alpha = 0.78f), on)
    Column(Modifier.padding(start = (4 + 8 * on).dp, end = (6 * on).dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(t.title, ink(Sizes.SECTION, text, STRONG, -0.01f, 1.25f), lines = 2)
                Row(Modifier.padding(top = 1.dp)) {
                    Words(t.artist, ink(13f, soft), Modifier.weight(1f, fill = false).hit(p::artist, mark = Mark.BUTTON))
                    if (t.album.isNotEmpty()) {
                        Words(" · ", ink(13f, soft))
                        Words(t.album, ink(13f, soft), Modifier.weight(1f, fill = false).hit(p::album, mark = Mark.BUTTON))
                    }
                }
            }
            VideoChip(p, s, Modifier.padding(start = 8.dp, end = 2.dp))
            Heart(p, s, text, lerp(look.accent, Color.White, on))
            IconButton(BIcon.MORE, stringResource(R.string.pc_more), Modifier.menuAnchor("more"), ink = text, onClick = p.menus::more)
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            QualityTag(p, s, soft, Modifier.padding(end = 6.dp))
            val from = when (Quality.source(s)) { Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm; Source.LOCAL -> R.string.pc_music; else -> null }
            if (from != null) Words(stringResource(from), ink(11.5f, soft))
        }
    }
}

/** How far up from its foot a clip grows dark for the names on it. */
private const val FOOT = 220
private const val TOP = 12
/** The cover's corners, dp. */
private const val ROUND = 12f
private const val WIDE = 1.32f
