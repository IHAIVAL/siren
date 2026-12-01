package com.example.foldable.transition

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.example.foldable.player.ArtworkState
import com.example.foldable.ui.ArtworkView
import com.example.foldable.ui.BlurredBackdrop
import com.example.foldable.ui.MirrorView

/**
 * The shared artwork: cover, reflection and blurred background, all drawn from one [ArtworkState] and one animated
 * rectangle.
 *
 * This is a single composable that stays in the composition for the whole session; a fold only changes the [rect]
 * it is placed at. That gives what a shared-element transition gives (the cover glides and scales from its old place
 * to its new one) with stronger guarantees than SharedTransitionLayout, which matches two different composables in
 * two layouts: here there is no second composable, so the bitmap is never decoded, copied or re-loaded, and the
 * crop (centre crop) is identical in every frame. The reflection and the background read the same rect in the same
 * frame, so the three never drift apart.
 *
 * A track change (not a fold) crossfades between two cached artworks.
 *
 * @param rect cover bounds in the window, read during drawing/placement only.
 * @param mirror reflection height as a fraction of the cover height.
 * @param window window size, to turn the cover centre into the background's focus point.
 * @param lowEnd skip the reflection and draw a flat background (low-RAM devices).
 */
@Composable
fun SharedArtworkTransition(
    artwork: ArtworkState,
    rect: () -> Rect,
    mirror: () -> Float,
    window: () -> Size,
    lowEnd: Boolean,
    fadeMs: Int,
) {
    Crossfade(targetState = artwork, animationSpec = tween(fadeMs), label = "ArtworkTrackChange") { art ->
        Box(Modifier.fillMaxSize()) {
            BlurredBackdrop(
                art.blurred, art.dominant, lowEnd,
                focus = {
                    val r = rect()
                    val w = window()
                    if (w.width <= 0f || w.height <= 0f) Offset(0.5f, 0.5f) else Offset(r.center.x / w.width, r.center.y / w.height)
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (!lowEnd) {
                MirrorView(
                    art.image,
                    artworkHeight = { rect().height },
                    modifier = Modifier.placeAt {
                        val r = rect()
                        val gap = r.height * 0.02f
                        Rect(r.left, r.bottom + gap, r.right, r.bottom + gap + r.height * mirror())
                    },
                )
            }
            ArtworkView(art.image, RoundedCornerShape(14.dp), Modifier.placeAt(rect))
        }
    }
}
