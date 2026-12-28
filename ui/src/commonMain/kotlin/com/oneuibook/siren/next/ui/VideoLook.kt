package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.layout.CanvasFit
import com.oneuibook.siren.next.layout.PlayerLayout
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * How the player shows the song's own video on this frame (docs/VIDEO_PLAN.md 4): what the layout is told ([at]) and
 * the clip that stands there. A song has its own [on]: the picture of a song that comes in is there at once, whole; pressed
 * on or off, the picture grows out of the cover or goes back into it over the clip's one switch time.
 */
internal class VideoLook(
    val videos: SongVideos, val track: Track?,
    /** The picture is to show; false while it goes back into the cover, too. */
    val wanted: Boolean,
    /** The window gives the picture all of its room while it shows. */
    val big: Boolean,
    val playable: Boolean,
    private val onK: Animatable<Float, AnimationVector1D>, private val bigK: Animatable<Float, AnimationVector1D>, private val aspect: Animatable<Float, AnimationVector1D>,
    /** Whether a song's cover may stand whole here where it is a wide one ([rememberVideoLook]), and how much the shown one does. */
    private val covers: (Track) -> Boolean, private val wholeK: Animatable<Float, AnimationVector1D>, private val wideAs: Float,
    private val now: (suspend () -> Unit) -> Unit,
) {
    /** For the shown song's layout; null: the cover, as without videos. */
    val at: VideoPlace.At? get() = if (onK.value <= 0f && bigK.value <= 0f && wholeK.value <= 0f) null else VideoPlace.At(onK.value, bigK.value, aspect.value, wholeK.value, wideAs)

    /** The shown song's picture, while any of it shows. */
    val clip: VideoClip? get() = track?.takeIf { wanted || onK.value > 0f && videos.has(it) }?.let { videos.clip(it) }

    /** [t]'s picture is to show once it is the song. */
    fun wants(t: Track?): Boolean = playable && videos.wanted(t)

    /** For another song's layout, one sliding in beside this one's: there at once, as it will stand. */
    fun of(t: Track?, art: Art?): VideoPlace.At? {
        val wide = art != null && t != null && art.shape > 1f && covers(t)
        return if (wants(t)) VideoPlace.At(1f, bigK.value, videos.shape(t), if (wide) 1f else 0f, if (wide) art!!.shape else VideoPlace.WIDE)
            else if (wide) VideoPlace.At(0f, whole = 1f, wideAs = art!!.shape) else null
    }

    /** To where it is going, in this call: another clip stood there, or will, and the one fades into the other. */
    fun jump() { val to = if (wanted) 1f else 0f; now { onK.snapTo(to) } }

    companion object {
        /** Where the picture stands in [l]: its box, and the whole file round it while its place is still another shape. */
        fun placed(l: PlayerLayout, c: VideoClip): CanvasFit.Placed {
            val p = l.picture.offset(-l.content.l, -l.content.t)
            return CanvasFit.Placed(p, VideoPlace.file(p, c.shape), 0f, 0f)
        }
    }
}

/**
 * [playable]: the song plays here and the phone is not saving power; [wide]: the window has a 크게 button ([com.oneuibook.siren.next.layout.Layout.wideStage]).
 * [art]: [track]'s; [covers]: a cover that is the middle of a wider picture stands whole in this window (the picture's place is the
 * layout's, [com.oneuibook.siren.next.layout.Layout.wholeCovers]), unless a clip has that song's place.
 */
@Composable
internal fun rememberVideoLook(videos: SongVideos, track: Track?, kind: WindowKind, wide: Boolean, playable: Boolean, art: Art?, covers: ((Track) -> Boolean)?): VideoLook {
    val scope = rememberCoroutineScope()
    val want = playable && videos.wanted(track)
    val on = remember(track?.id) { Animatable(if (want) 1f else 0f) }
    LaunchedEffect(on, want) { on.animateTo(if (want) 1f else 0f, tween(ClipShow.SWITCH_MS, easing = PlayerMotion.EASE)) }
    val big = want && (kind == WindowKind.PHONE_SIDE || kind == WindowKind.SHORT_SIDE || wide && videos.big)
    val bigK = remember(kind, wide) { Animatable(if (big) 1f else 0f) }
    LaunchedEffect(bigK, big) { bigK.animateTo(if (big) 1f else 0f, tween(ClipShow.SWITCH_MS, easing = PlayerMotion.EASE)) }
    val shape = videos.shape(track)
    val aspect = remember(track?.id) { Animatable(shape) }
    LaunchedEffect(aspect, shape) { aspect.animateTo(shape, tween(ClipShow.SWITCH_MS, easing = PlayerMotion.EASE)) }
    // (there at once with the song, its art and the window; over the switch time where a clip takes the place, or leaves it)
    val whole = covers != null && track != null && art != null && art.shape > 1f && covers(track)
    val wholeK = remember(track?.id, art == null, covers == null) { Animatable(if (whole) 1f else 0f) }
    LaunchedEffect(wholeK, whole) { wholeK.animateTo(if (whole) 1f else 0f, tween(ClipShow.SWITCH_MS, easing = PlayerMotion.EASE)) }
    val seen = remember { floatArrayOf(VideoPlace.WIDE) }
    if (art != null && art.shape > 1f) seen[0] = art.shape
    return VideoLook(videos, track, want, big, playable, on, bigK, aspect, covers ?: { false }, wholeK, seen[0]) { scope.launch(start = CoroutineStart.UNDISPATCHED) { it() } }
}

/**
 * The 영상 button left of ⋮, and 크게 left of it where the window has room for the picture alone ([wide]): the lyrics page's own
 * buttons ([Chip]), on their row where they stand beside ⋮. [end]: the row's right end, [cy] its middle (dp, this box).
 * [light] 0..1: how light it is behind them (⋮'s ink).
 */
@Composable
internal fun VideoChips(app: com.oneuibook.siren.next.SirenApp, look: VideoLook, wide: Boolean, end: () -> Float, cy: () -> Float, k: () -> Float, light: Float) {
    val v = look.videos
    val there by animateFloatAsState(if (v.has(look.track)) 1f else 0f, tween(ClipShow.SWITCH_MS, easing = PlayerMotion.EASE), label = "videoChip")
    val a = { k() * there }
    val on by live { a() > 0.01f }
    if (!on) return
    val bigK by animateFloatAsState(if (wide && look.wanted) 1f else 0f, tween(ClipShow.SWITCH_MS, easing = PlayerMotion.EASE), label = "bigChip")
    Row(Modifier.goes { com.oneuibook.siren.next.layout.Box(end() - ROOM, cy() - ROOM_H / 2f, end(), cy() + ROOM_H / 2f) }.graphicsLayer { alpha = a() },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        if (bigK > 0.01f) Box(Modifier.graphicsLayer { alpha = bigK }) {
            Chip(stringResource(R.string.video_big), v.big, light = light, mark = "chip_big") { if (look.wanted) v.enlarge(!v.big) }
        }
        Chip(stringResource(R.string.video_chip), look.wanted, light = light, mark = "chip_video") { if (v.has(look.track)) v.press(look.track!!, look.wanted, look.playable) }
    }
}

/** The room the two buttons have, left of [end]; they stand at its right. */
private const val ROOM = 260f
private const val ROOM_H = 40f
