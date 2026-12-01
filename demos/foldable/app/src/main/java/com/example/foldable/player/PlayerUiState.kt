package com.example.foldable.player

import androidx.compose.ui.graphics.ImageBitmap

data class Track(
    val id: Int,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    /** Two colours the demo artwork is painted from. */
    val colorA: Int,
    val colorB: Int,
)

enum class RepeatMode { OFF, ALL, ONE }

/**
 * Playback state. Owned by [PlayerViewModel]; layouts and transitions only read it.
 *
 * @param artworkLoads how many artwork bitmaps have been made since the app started. It goes up once per new track and
 *   never on a fold, unfold, rotation or layout change (shown in the status chip to check that).
 */
data class PlayerUiState(
    val tracks: List<Track>,
    val index: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.ALL,
    val artworkLoads: Int = 0,
) {
    val current: Track get() = tracks[index]
    val progress: Float get() = if (current.durationMs <= 0) 0f else (positionMs.toFloat() / current.durationMs).coerceIn(0f, 1f)
}

/**
 * One artwork, shared by the cover, its reflection and the blurred background, so all three always show the same
 * image. Made once per track and cached: transitions only change where and how big it is drawn.
 */
class ArtworkState(
    val trackId: Int,
    val image: ImageBitmap,
    /** Tiny copy of [image]; drawn stretched it looks blurred at almost no cost. */
    val blurred: ImageBitmap,
    /** Average colour, for the low-end background and the panels' tint. */
    val dominant: Int,
)

object DemoTracks {
    // Made-up titles and artists for the demo.
    val all = listOf(
        Track(1, "Hinge Light", "Paper Planets", "Open Angles", 222_000, 0xFF3D5AFE.toInt(), 0xFFFF4081.toInt()),
        Track(2, "Book Mode", "Midnight Index", "Open Angles", 245_000, 0xFF00BFA5.toInt(), 0xFF304FFE.toInt()),
        Track(3, "Tabletop Sunrise", "Low Orbit Choir", "Flat Earth Hours", 198_000, 0xFFFF6D00.toInt(), 0xFFFFD600.toInt()),
        Track(4, "Crease", "Neon Margins", "Seams", 177_000, 0xFFAA00FF.toInt(), 0xFF00E5FF.toInt()),
        Track(5, "Second Screen", "Paper Planets", "Open Angles", 213_000, 0xFFD50000.toInt(), 0xFF212121.toInt()),
    )
}
