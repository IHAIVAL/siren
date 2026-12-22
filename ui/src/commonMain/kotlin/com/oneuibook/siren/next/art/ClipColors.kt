package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The colours of the clips read so far, by file (user 12-12 "커버도 걍 평균값 벹어"): the Canvas layer averages a clip's
 * frames for its still glow and puts the colours of that still here; the player's palette takes them while that clip is
 * the song's Canvas ([forTrack]).
 */
object ClipColors {
    private const val KEEP = 64
    private val made = MutableStateFlow<Map<String, Palette>>(emptyMap())
    val ready: StateFlow<Map<String, Palette>> = made

    fun put(file: java.io.File, p: Palette) = made.update { m -> (m - file.path + (file.path to p)).let { if (it.size > KEEP) it.entries.drop(it.size - KEEP).associate { e -> e.key to e.value } else it } }

    /**
     * The palette the player shows for a song: its Canvas clip's colours when the clip is the song's own Canvas (not a
     * moving cover in the cover's place, whose colours are the cover's), clips are on and its colours are read; else
     * the cover's ([cover]).
     */
    fun forTrack(clip: Clip?, clipsOn: Boolean, read: Map<String, Palette>, cover: Palette?): Palette? =
        clip?.takeIf { clipsOn && !it.onCover }?.let { read[it.file.path] } ?: cover

    /**
     * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 3): whether the player shows a song's Apple moving cover [motion] (as
     * [ClipOrder.shown] picks, the Canvas first unless [motionFirst]): its own art's colours are the player's then.
     * [covered]: "커버 보기" chosen for the song.
     */
    fun motionShown(canvas: Clip?, motion: Clip?, canvasOn: Boolean, motionOn: Boolean, motionFirst: Boolean, covered: Boolean): Boolean =
        motion != null && motionOn && !covered && (canvas == null || !canvasOn || motionFirst)
}
