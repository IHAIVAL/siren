package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

/**
 * What turns a record's label, on the phone and the PC ([RecordLabel]): one angle, that goes on from song to song. While a song
 * plays it turns; paused, it runs out and stays as it stands. It asks for frames only while it moves, about 60 a second on any screen.
 */
@Stable
class Turntable {
    private val at = mutableFloatStateOf(0f)
    /** How far the record is turned, degrees clockwise. To be read where it is drawn, never in a composition or a [live]: it is another on each frame. */
    val angle: Float get() = at.floatValue
    /** … as it is at this moment. */
    fun still(): Float = Snapshot.withoutReadObservation { at.floatValue }
    /** 0: it stands; 1: it turns as fast as it does. */
    private var speed = 0f

    /** Turns it up to its speed and on while [plays], else down until it stands. */
    internal suspend fun run(plays: Boolean) {
        if (!plays && speed <= 0f) return
        var was = withFrameNanos { it }
        while (plays || speed > 0f) {
            delay(PACE_MS)
            withFrameNanos { now ->
                // (a frame that was long in coming: the record does not jump)
                val s = ((now - was) / 1e9f).coerceIn(0f, LONGEST_S); was = now
                speed = (if (plays) speed + s / UP_S else speed - s / DOWN_S).coerceIn(0f, 1f)
                at.floatValue = (still() + speed * s * 360f / TURN_S) % 360f
            }
        }
    }

    /** Nobody sees it any more: it stands where it is, and comes up to its speed again when it is seen. */
    internal fun stop() { speed = 0f }

    companion object {
        /** One turn, seconds. */
        const val TURN_S = 8f
        const val UP_S = 0.7f
        const val DOWN_S = 1.2f
        private const val LONGEST_S = 0.1f
        /** (every second picture of a 120 Hz screen, every one of a 60 Hz one) */
        private const val PACE_MS = 10L
    }
}

/** Runs this while [plays]; not [seen], at rest at once. */
@Composable
fun Turntable.Turns(plays: Boolean, seen: Boolean) {
    LaunchedEffect(this, plays, seen) { if (seen) run(plays) else stop() }
    DisposableEffect(this) { onDispose { stop() } }
}
