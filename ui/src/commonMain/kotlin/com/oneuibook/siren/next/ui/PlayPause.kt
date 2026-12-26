package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

// Beside Glyphs.kt and not in it: the watch app takes that file by itself (wear/build.gradle.kts), without the player's motion.

/**
 * ⏯ on its way between the triangle (0) and the two bars (1): one shape that changes, turned round from where it is
 * (docs/SMALL_MOTION_PLAN.md 4, user 12-23 on the film). Read it while drawing only.
 */
@Composable
internal fun playPause(playing: Boolean): State<Float> =
    animateFloatAsState(if (playing) 1f else 0f, tween(PLAY_PAUSE_MS, easing = PlayerMotion.OUT), label = "playPause")

private const val PLAY_PAUSE_MS = 200

@Composable
internal fun PlayPauseIcon(playing: Boolean, color: Color, modifier: Modifier) = PlayPauseIcon(playing, { color }, modifier)

/** The same in a colour asked as it is drawn. */
@Composable
internal fun PlayPauseIcon(playing: Boolean, color: () -> Color, modifier: Modifier) {
    val k = playPause(playing)
    Canvas(modifier) { drawPlayPause(k.value, size.width / 2, size.height / 2, minOf(size.width, size.height), color()) }
}
