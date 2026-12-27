package com.oneuibook.siren.next.desktop.design

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipOrder
import com.oneuibook.siren.next.browse.KeptPics
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.playback.ClipView
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.TrackId
import java.io.File
import kotlin.math.roundToInt

internal const val TAG_MOVING = "pc_moving_cover"
internal const val TAG_TALL = "pc_tall_clip"

/**
 * What moves for the song [id], by the phone's order ([ClipOrder]): the user's own clip, else its Canvas, else Apple's moving cover,
 * each while its switch is on, and none of the two over a photo of the user's ([hide]). Null too where the user chose the cover
 * ([covered]). A square one stands in the cover's place, a tall one ([tall]) has a place of its own (docs/PC_FEATURES_PLAN.md 6).
 */
internal fun songClip(id: TrackId, canvas: Map<TrackId, Clip>, apple: Map<TrackId, Clip>, mine: Map<TrackId, Clip>, hide: Set<TrackId>, covered: Set<TrackId> = emptySet()): Clip? {
    if (id in covered) return null
    val (c, a, m) = CanvasLook.lists(canvas, apple, mine)
    return ClipOrder.shown(c, a, m, Looks.motionFirst, phoneSide = false, hide = hide)[id]
}

/** [songClip] as it is now. */
internal fun PcApp.clipOf(id: TrackId): Clip? = songClip(id, canvas.ready.value, motion.ready.value, myMotion.ready.value, myMotion.hides.value, canvas.covers.value)

/** [songClip] of the playing song [id], as it comes and goes. */
@Composable
internal fun rememberSongClip(app: PcApp, id: TrackId?): Clip? {
    val canvas by app.canvas.ready.collectAsState()
    val apple by app.motion.ready.collectAsState()
    val mine by app.myMotion.ready.collectAsState()
    val hide by app.myMotion.hides.collectAsState()
    val covered by app.canvas.covers.collectAsState()
    return id?.let { songClip(it, canvas, apple, mine, hide, covered) }
}

/**
 * Whether the playing song [id]'s Canvas is seen, or null where there is none to switch: the song has none, or another picture goes
 * before it. While the switch is off nobody asks whether a new song has one, so then it is only null where that is known.
 */
@Composable
internal fun canvasOf(app: PcApp, id: TrackId): Boolean? {
    val canvas by app.canvas.ready.collectAsState()
    val apple by app.motion.ready.collectAsState()
    val mine by app.myMotion.ready.collectAsState()
    val hide by app.myMotion.hides.collectAsState()
    val covered by app.canvas.covers.collectAsState()
    val on = CanvasLook.clipsOn()
    if (id in mine || id in hide || Looks.motionFirst && Looks.appleMotion && id in apple) return null
    if (id !in canvas && (on || remember(id) { app.canvas.saidFor(id) } == false)) return null
    return on && id !in covered
}

/** The settings' switch for Canvas; [on] ends the ⋯ menu's "off for now" too. */
internal fun PcApp.turnCanvas(on: Boolean) {
    if (on) CanvasLook.offForNow = false
    Looks.setCanvas(prefs, if (on) CanvasStore.DEFAULT else CanvasStore.Mode.OFF)
    following.again()
}

/** It has a place of its own and not the cover's. */
internal val Clip.tall: Boolean get() = !onCover
/** Its picture's width to its height, without black bands in the file. */
internal val Clip.shape: Float get() = w.toFloat() / picH.coerceAtLeast(1)

/**
 * [clip] over the still cover that stands in the same place, without sound: there once its first picture is, moving while [play],
 * and one gives way to the next as the covers do. It takes no mouse. [form]: the cover's own shape and edge. [first] is told once it is there.
 */
@Composable
internal fun MovingCover(players: ClipPlayers, clip: Clip?, play: Boolean, modifier: Modifier = Modifier, form: Modifier = Modifier, first: (Clip) -> Unit = {}) = Clips(clip, modifier) { c ->
    var there by remember { mutableStateOf(false) }
    val k by animateFloatAsState(if (there) 1f else 0f, tween(APPEAR_MS), label = "clip")
    ClipPicture(players, c, play, Modifier.fillMaxSize().testTag(TAG_MOVING).graphicsLayer { alpha = k }.then(form)) { there = true; first(c) }
}

/** [one] for each clip there is, the going one fading out as the coming one fades in. */
@Composable
internal fun Clips(clip: Clip?, modifier: Modifier = Modifier, one: @Composable (Clip) -> Unit) =
    updateTransition(clip, label = "clips").Crossfade(modifier, tween(CHANGE_MS), contentKey = { it?.file }) { c -> if (c != null) one(c) }

/**
 * How far the tall [clip] has come in the cover's stead, from the moment its first picture is there ([ClipIn.there]): the two fade
 * into each other (docs/PC_FEATURES_PLAN.md 6.1).
 */
@Composable
internal fun rememberClipIn(clip: Clip?): ClipIn {
    val at = remember { ClipIn() }
    at.stands = clip != null && at.seen == clip.file
    at.k = animateFloatAsState(if (at.stands) 1f else 0f, tween(CHANGE_MS), label = "clip in")
    // (the same one come back begins anew)
    SideEffect { if (clip == null) at.seen = null }
    return at
}

internal class ClipIn {
    internal var seen by mutableStateOf<File?>(null)
    internal lateinit var k: State<Float>
    /** It is there, or on its way in. */
    var stands = false
        internal set

    /** 0: the cover; 1: the clip. To be read where it is drawn or laid out. */
    val much: Float get() = k.value
    /** How much is seen of the cover: whole until the clip over it is half there, so that nothing shines through the two. */
    val cover: Float get() = (2f * (1f - much)).coerceAtMost(1f)

    fun there(c: Clip) { seen = c.file }
}

/** One clip and its player: its picture fills the place, what is too much cut off at both ends alike; [first] is told once it is there. */
@Composable
internal fun ClipPicture(players: ClipPlayers, clip: Clip, play: Boolean, modifier: Modifier, first: () -> Unit) {
    val told by rememberUpdatedState(first)
    if (clip.stillOnly) {
        // (the user's tall photo)
        val p by produceState<ImageBitmap?>(null, clip.file) { KeptPics.load(clip.file, STILL_PX) { value = it; if (it != null) told() } }
        Box(modifier) { p?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        return
    }
    val place = remember { SurfaceTexture() }
    val player = remember { players.make() }
    DisposableEffect(Unit) {
        player.open(clip.file, Surface(place)) { told() }
        onDispose { player.release(); place.release() }
    }
    LaunchedEffect(play) { player.play(play) }
    Box(modifier.clipToBounds()) { ClipView(place.target, Modifier.filling(clip)) }
}

/** The file's own box where [clip]'s picture fills one of [w] times [h]: black bands in it, and what is too much, lie outside. */
internal class ClipFit(clip: Clip, w: Float, h: Float) {
    private val k = maxOf(w / clip.w.coerceAtLeast(1), h / clip.picH.coerceAtLeast(1))
    val w = clip.w * k
    val h = clip.h * k
    val left = (w - this.w) / 2f
    val top = (h - clip.picH * k) / 2f - (clip.cut?.top ?: 0) * k
}

private fun Modifier.filling(clip: Clip) = layout { it, room ->
    val f = ClipFit(clip, room.maxWidth.toFloat(), room.maxHeight.toFloat())
    val p = it.measure(Constraints.fixed(f.w.roundToInt(), f.h.roundToInt()))
    layout(room.maxWidth, room.maxHeight) { p.place(f.left.roundToInt(), f.top.roundToInt()) }
}

internal const val APPEAR_MS = 160
/** As long as one cover takes to become the next. */
internal const val CHANGE_MS = 260
private const val STILL_PX = 1280
