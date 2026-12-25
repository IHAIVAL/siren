package com.oneuibook.siren.next.desktop.design

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.layout.Box as Place
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.layout.lerp
import com.oneuibook.siren.next.playback.ClipView
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.state.PlayerState
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val TAG_FILM = "pc_film"

/**
 * A song's own video ([com.oneuibook.siren.next.playback.SongVideos]) with its one player: the panel and the whole window draw from the
 * same, so that it goes on from the one to the other and is fetched once. It plays for as long as somebody holds it.
 */
@Stable
internal class Film(val clip: VideoClip) {
    private val place = SurfaceTexture()
    private val player = clip.players.make()
    private var holds = 0
    private var sized = false
    private var opened = false
    internal val target get() = place.target

    /** The video's own still picture, whole: its cover is the middle square of it. */
    var still by mutableStateOf<ImageBitmap?>(null)
        internal set
    /** Its first moving picture has come. */
    var moves by mutableStateOf(false)
        private set
    /** There is something of it to show in the cover's stead. */
    val ready: Boolean get() = still != null || moves

    fun hold() { holds++; open() }

    /** It is to stand [w] × [h] px large; before that is known nothing is fetched, for it is fetched no finer than that. */
    fun size(w: Int, h: Int) { clip.boxW = w; clip.boxH = h; sized = true; open() }

    private fun open() {
        if (opened || !sized || holds <= 0) return
        opened = true
        player.open(clip.file, Surface(place)) { moves = true; clip.there() }
        // (what plays is the song: with it the pictures move and stand)
        player.play(true)
    }

    fun drop() {
        if (--holds > 0) return
        player.release()
        place.release()
    }
}

/** The playing song's video while it is to show and there is a place that does ([seen]); null: its cover. */
@Composable
internal fun rememberFilm(app: PcApp, s: PlayerState, seen: Boolean): Film? {
    val videos = app.videos
    val t = s.track
    val clip = if (seen && t != null && !s.output.remote && videos.wanted(t)) videos.clip(t) else null
    val film = remember(clip) { clip?.let(::Film) }
    DisposableEffect(film) { film?.hold(); onDispose { film?.drop() } }
    LaunchedEffect(film) { film?.still = withContext(Dispatchers.IO) { runCatching { film?.clip?.picture()?.asImageBitmap() }.getOrNull() } }
    // (as long as it is watched the window is asked whether anybody sees it, and the screen stays on)
    val watched = film != null && s.playback.playing
    SideEffect { MediaClips.film = watched }
    DisposableEffect(Unit) { onDispose { MediaClips.film = false } }
    return film
}

/**
 * [film] on its way out of the cover and back into it, as on the phone ([VideoPlace]): the cover is the middle square of its picture, so
 * it only shrinks, or grows, until the picture round it is whole. All of it is read where it is drawn.
 */
@Stable
internal class FilmOut(private val k: State<Float>, private val aspect: State<Float>) {
    /** The one that shows, also on its way back. */
    var film by mutableStateOf<Film?>(null)
        internal set
    /** 0: the cover; 1: the whole picture. */
    val much: Float get() = k.value

    /** Its middle square and its shape, [from] the cover's place [to] where one of a shape stands. */
    fun at(from: Place, to: (Float) -> Place): VideoPlace.Placed = between(from, to(aspect.value), much)

    companion object {
        fun between(from: Place, whole: Place, k: Float): VideoPlace.Placed {
            val side = lerp(from.h, whole.h, k)
            return VideoPlace.Placed(Place.square(lerp(from.cx, whole.cx, k) - side / 2f, lerp(from.cy, whole.cy, k) - side / 2f, side), lerp(from.w, whole.w, k) / side.coerceAtLeast(1f))
        }
    }
}

/** [film] coming and going; [on]: the place it is to stand in is ready too. */
@Composable
internal fun rememberFilmOut(film: Film?, on: Boolean = true): FilmOut {
    val k = animateFloatAsState(if (film != null && on && film.ready) 1f else 0f, tween(CHANGE_MS), label = "film")
    val last = remember { arrayOf(film) }
    if (film != null) last[0] = film
    val aspect = animateFloatAsState(last[0]?.clip?.shape ?: VideoPlace.WIDE, tween(CHANGE_MS), label = "film shape")
    val out = remember { FilmOut(k, aspect) }
    val back by remember { derivedStateOf { k.value > 0f } }
    // (its last picture stays until the cover is whole again)
    out.film = film ?: last[0].takeIf { back }
    if (out.film == null) last[0] = null
    return out
}

/**
 * [film]'s picture in the place [at] says (dp in what holds this), which may be of another shape on its way: its middle is what shows. The
 * [cover], or the video's own still picture, stands there until the first moving one. [sizes]: as large as here it is fetched and drawn,
 * [whole] being its place once it is out.
 */
@Composable
internal fun FilmPicture(film: Film, cover: ImageBitmap?, whole: Place, sizes: Boolean, at: () -> Place) {
    val d = LocalDensity.current.density
    DisposableEffect(film) { film.hold(); onDispose { film.drop() } }
    SideEffect { if (sizes) film.size((whole.w * d).roundToInt().coerceAtLeast(1), (whole.h * d).roundToInt().coerceAtLeast(1)) }
    val there by animateFloatAsState(if (film.moves) 1f else 0f, tween(APPEAR_MS), label = "film moves")
    Box(Modifier.layout { m, _ ->
        val b = at()
        val l = (b.l * d).roundToInt(); val t = (b.t * d).roundToInt()
        val p = m.measure(Constraints.fixed(((b.r * d).roundToInt() - l).coerceAtLeast(0), ((b.b * d).roundToInt() - t).coerceAtLeast(0)))
        layout(p.width, p.height) { p.place(l, t) }
    }.testTag(TAG_FILM).clipToBounds()) {
        (film.still ?: cover)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
        ClipView(film.target, Modifier.graphicsLayer { alpha = there }.layout { m, room ->
            val f = VideoPlace.file(Place.ltwh(0f, 0f, room.maxWidth.toFloat(), room.maxHeight.toFloat()), film.clip.shape)
            val p = m.measure(Constraints.fixed(f.w.roundToInt(), f.h.roundToInt()))
            layout(room.maxWidth, room.maxHeight) { p.place(f.l.roundToInt(), f.t.roundToInt()) }
        }, sizes)
    }
}
