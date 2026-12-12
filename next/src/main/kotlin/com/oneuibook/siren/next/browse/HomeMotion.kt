package com.oneuibook.siren.next.browse

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * 2.5.1 A-1: Home's background glows ([albumWash]) breathe: one slow breath of [PERIOD_MS], the glows' strength going
 * from full down by [DEPTH] and back on a cosine (no corner, so no blink at either end). Only the three glows breathe,
 * not the base colour cast under them, so the page's colours stay as they were. Pure, for the tests.
 */
object WashBreath {
    const val PERIOD_MS = 7000L
    const val DEPTH = 0.18f
    /**
     * The least change worth a new frame (about one 8-bit alpha step): the breath is slow, so the page is redrawn a few
     * times a second at its fastest, not every frame.
     */
    const val STEP = 1f / 256f
    /** Longest gap counted between two looks (ms): after a pause the breath goes on where it was, it does not jump. */
    const val MAX_GAP_MS = 100L
    const val TICK_MS = 40L
    /** 2.5.2 R4: the breath's middle, the still wash the glass cards blur under the breathing one. */
    const val STILL = 1f - DEPTH / 2f
    val STILL_FN: () -> Float = { STILL }

    /** The glows' strength [ms] into the breathing: 1 at 0, 1 − [DEPTH] halfway through a breath, 1 again at its end. */
    fun at(ms: Long): Float {
        val phase = (ms.mod(PERIOD_MS)).toFloat() / PERIOD_MS
        return 1f - DEPTH * (0.5f - 0.5f * cos(2.0 * PI * phase).toFloat())
    }

    /** Whether [next] differs enough from what is drawn ([drawn]) to draw it. */
    fun worthDrawing(drawn: Float, next: Float): Boolean = abs(next - drawn) >= STEP
}

/**
 * 2.5.1 A-4: the scale of a card in a scaling rail ([Rail] with scaled on), from where its middle is along the rail:
 * full size in the rail's middle, down to [MIN] at the rail's ends and past them (coming in or going out). Ported from
 * the old app's ShelfMotion.pose (its scale part only; its lean, bend and sinking are not brought over) with the value
 * of the 12-02 "Album Shelf Motion" directive, 0.88 at the ends; the old app set it to 1 on 12-03 together with the
 * rest of that motion. Pure, for the tests.
 */
object RailScale {
    const val MIN = 0.88f

    /** The types of item a scaling rail holds: Spotify albums and playlists, the device's albums. */
    private val COVERS = setOf("album", "playlist", com.oneuibook.siren.next.local.LocalLibrary.TYPE_ALBUM)

    /** [centre] and [viewportCentre] in px along the rail, [half] half the rail's visible width; [on]: false gives 1. */
    fun of(centre: Float, viewportCentre: Float, half: Float, on: Boolean): Float {
        if (!on) return 1f
        val n = (abs(centre - viewportCentre) / half.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return 1f + (MIN - 1f) * n
    }

    /** A rail of [items] may scale: every item an album or a playlist (no songs, artists or tiles among them). */
    fun holdsCovers(items: List<BrowseItem>): Boolean = items.isNotEmpty() && items.all { it.type in COVERS }
}
