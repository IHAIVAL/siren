package com.oneuibook.siren.next.desktop.design

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipOrder
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.playback.ClipView
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.TrackId

internal const val TAG_MOVING = "pc_moving_cover"

/**
 * What moves in the cover's own place, by the phone's order ([ClipOrder]): the user's own square clip, else Apple's while its switch
 * is [on], and neither over a photo of the user's ([hide]).
 */
internal fun coverClip(id: TrackId, apple: Map<TrackId, Clip>, mine: Map<TrackId, Clip>, hide: Set<TrackId>, on: Boolean = Looks.appleMotion): Clip? {
    val (_, a, m) = CanvasLook.lists(emptyMap(), apple, mine, on)
    return ClipOrder.shown(emptyMap(), a, m, appleFirst = false, phoneSide = true, hide = hide)[id]?.takeIf { !it.stillOnly }
}

/** [coverClip] of the playing song [id], as it comes and goes. */
@Composable
internal fun rememberCoverClip(app: PcApp, id: TrackId?): Clip? {
    val apple by app.motion.ready.collectAsState()
    val mine by app.myMotion.ready.collectAsState()
    val hide by app.myMotion.hides.collectAsState()
    return id?.let { coverClip(it, apple, mine, hide) }
}

/**
 * [clip] over the still cover that stands in the same place, without sound: there once its first picture is, moving while [play],
 * and one gives way to the next as the covers do. It takes no mouse. [form]: the cover's own shape and edge.
 */
@Composable
internal fun MovingCover(players: ClipPlayers, clip: Clip?, play: Boolean, modifier: Modifier = Modifier, form: Modifier = Modifier) {
    Crossfade(clip?.file, modifier, tween(CHANGE_MS), label = "moving cover") { file ->
        if (file == null) return@Crossfade
        val place = remember { SurfaceTexture() }
        val player = remember { players.make() }
        var there by remember { mutableStateOf(false) }
        val k by animateFloatAsState(if (there) 1f else 0f, tween(APPEAR_MS), label = "clip")
        DisposableEffect(Unit) {
            player.open(file, Surface(place)) { there = true }
            onDispose { player.release(); place.release() }
        }
        LaunchedEffect(play) { player.play(play) }
        Box(Modifier.fillMaxSize().testTag(TAG_MOVING).graphicsLayer { alpha = k }.then(form)) { ClipView(place.target, Modifier.fillMaxSize()) }
    }
}

private const val APPEAR_MS = 160
private const val CHANGE_MS = 260
