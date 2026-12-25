package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Position of the focused item's top edge within the lyrics viewport. */
@Immutable
sealed interface LyricsAnchor {
    /** Distance from the top of the lyrics viewport, clamped to its height. */
    data class Fixed(val offset: Dp) : LyricsAnchor {
        init {
            require(offset.value.isFinite() && offset >= 0.dp)
        }
    }

    /**
     * (Siren) [Fixed] at a distance on its way, asked for as the lines are laid out: nothing is composed for it. Not with
     * [LyricsFade.ToAnchor], which is composed.
     */
    class Moving(val offset: () -> Dp) : LyricsAnchor

    /** Fraction of the lyrics viewport height; 0.5 places the anchor at its center. */
    data class Fraction(val fraction: Float) : LyricsAnchor {
        init {
            require(fraction.isFinite() && fraction in 0f..1f)
        }
    }
}
