package com.oneuibook.siren.next.desktop.design

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.ui.SeekWave
import com.oneuibook.siren.next.ui.Turns
import com.oneuibook.siren.next.ui.Turntable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What moves by itself while a song plays, the seek bar's wave and the rainbow of its quality, moves by this one clock; a [record] has its own. */
internal class Beat {
    /** Read where it is drawn, so that only that is drawn anew. */
    var ms by mutableLongStateOf(SystemClock.elapsedRealtime())
        internal set
    /** How much of the wave there is: it goes down when the song stops, and when nobody sees the window. */
    internal var wave: State<Float>? = null

    /** The record the big covers stand as ([com.oneuibook.siren.next.look.CoverLook]): the one in the panel is the one over the window. */
    val record = Turntable()
    /** How many of them are shown. */
    internal var records by mutableIntStateOf(0)
    /** Whether somebody may see the window, asked while something here moves. */
    var seen by mutableStateOf(true)
        internal set

    fun wave(held: Boolean): Float = SeekWave.k(wave?.value ?: 0f, 1f, held, Looks.wave)
}

internal val LocalBeat = staticCompositionLocalOf { Beat() }

/** Goes while [playing], and rests with the clips: out of sight, and while Windows saves the battery (docs/DESIGN.md 13). */
@Composable
internal fun rememberBeat(app: PcApp, playing: Boolean): Beat {
    val beat = app.beat
    val seen = beat.seen
    val wave = Looks.wave
    val on = playing && (wave || Looks.rainbow)
    val moves = on || playing && Looks.coverLook == CoverLook.LP && Looks.coverSpin
    beat.wave = animateFloatAsState(if (playing && seen) 1f else 0f, tween(260), label = "wave")
    LaunchedEffect(moves) {
        while (moves) {
            beat.seen = app.visible && withContext(Dispatchers.IO) { runCatching(app.clipRest.unseen).getOrNull() == null }
            delay(if (beat.seen) 1_000 else 500)
        }
    }
    if (Looks.coverLook == CoverLook.LP && Looks.coverSpin) beat.record.Turns(playing, seen && beat.records > 0)
    LaunchedEffect(on, seen, wave) {
        // (the wave at about 30 pictures a second, the letters alone at the phone's 20)
        while (on && seen) { withFrameMillis { beat.ms = SystemClock.elapsedRealtime() }; delay(if (wave) 25L else 45L) }
    }
    return beat
}
