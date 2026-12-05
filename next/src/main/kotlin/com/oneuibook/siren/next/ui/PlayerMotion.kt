package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.layout.LyricsIn
import com.oneuibook.siren.next.state.Progress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The player's movements (§2.2): four progress values, each moved by a finger or run to an end, time-based, never past
 * its end (no "또잉"). The layout reads [progress] every frame; nothing else animates positions.
 */
class PlayerMotion(private val scope: CoroutineScope, open: Boolean = false) {
    val open = Animatable(if (open) 1f else 0f)
    val expand = Animatable(0f)
    val lyrics = Animatable(0f)
    val sheet = Animatable(0f)

    val progress: Progress get() = Progress(open.value.coerceIn(0f, 1f), expand.value.coerceIn(0f, 1f), lyrics.value.coerceIn(0f, 1f), sheet.value.coerceIn(0f, 1f))

    /** Runs [a] to [to] at the motion's pace (a full run [FULL_MS], a shorter one in proportion). */
    fun run(a: Animatable<Float, *>, to: Float) = scope.launch { a.animateTo(to, tween(Settle.durationMs(a.value, to), easing = EASE)) }

    /** A finger moved [a] by [delta] (progress units). */
    fun drag(a: Animatable<Float, *>, delta: Float) = scope.launch { a.snapTo((a.value + delta).coerceIn(0f, 1f)) }

    /** The finger let go at [velocity] (progress units a second): to the end it was flung to, else the nearer one. */
    fun release(a: Animatable<Float, *>, velocity: Float) = run(a, Settle.target(a.value, velocity))

    fun toggleLyrics() = runLyrics(if (lyrics.targetValue > 0.5f) 0f else 1f)

    /** The lyrics' run time for a whole way (old: 520 ms on the wide full window, 380 elsewhere); the screen sets it. */
    var lyricsMs = LyricsIn.MS

    /** The lyrics to [to] at the old pace and ease (Ui.EMPHASIZED: slow start, so the cover never jumps). */
    fun runLyrics(to: Float) = scope.launch {
        lyrics.animateTo(to, tween(maxOf(Settle.MIN_MS, (lyricsMs * abs(to - lyrics.value)).toInt()), easing = EMPHASIZED))
    }
    /** What the sheet shows: the song info (true) or the queue (old NowPlaying.sheetInfo). */
    var info by mutableStateOf(false)

    /**
     * The strip's text (old queueText): up with the queue (a tap raises what plays now, user 12-01 "곡정보 터치로
     * 올라와지는거 하지 말랬는데"; on two columns the queue beside the cover too, old pickPane(2)); with the song info up,
     * over to the queue; with the queue up, down.
     */
    fun toggleSheet() {
        if (sheet.targetValue > 0.5f) { if (info) info = false else run(sheet, 0f); return }
        info = false
        run(sheet, 1f)
    }

    /** The strip beside its text (old toggleSheet): up with the queue; up already, with either, down. */
    fun sheetUpOrDown() {
        if (sheet.targetValue > 0.5f) { run(sheet, 0f); return }
        info = false
        run(sheet, 1f)
    }

    /** The song info, up (two columns: a swipe up, old showWideInfo). */
    fun openInfo() { info = true; run(sheet, 1f) }

    /** The queue, up (the lyrics' ☰). */
    fun openQueue() { info = false; run(sheet, 1f) }

    /** Back: the sheet, then the lyrics, then the full window, then the player. False when nothing was open. */
    fun back(split: Boolean): Boolean = when {
        sheet.targetValue > 0f -> { run(sheet, 0f); true }
        lyrics.targetValue > 0f -> { runLyrics(0f); true }
        split && expand.targetValue > 0f -> { run(expand, 0f); true }
        !split && open.targetValue > 0f -> { run(open, 0f); true }
        else -> false
    }

    companion object {
        /** One Ui-like ease: quick start, long soft end. */
        val EASE = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)
        /** Old Ui.EMPHASIZED (0.2, 0, 0, 1). */
        val EMPHASIZED = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    }
}

/** Where a let-go value goes and how long it takes (pure, tested). */
object Settle {
    const val FULL_MS = 420
    const val MIN_MS = 140
    /** A fling faster than this (progress a second) goes to the end it points at. */
    const val FLING = 1.2f

    fun target(value: Float, velocity: Float): Float = when {
        velocity > FLING -> 1f
        velocity < -FLING -> 0f
        else -> if (value >= 0.5f) 1f else 0f
    }

    fun durationMs(from: Float, to: Float): Int = maxOf(MIN_MS, (FULL_MS * abs(to - from)).toInt())
}
