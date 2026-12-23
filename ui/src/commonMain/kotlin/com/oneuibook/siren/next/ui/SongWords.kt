package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.state.Track
import kotlin.math.abs

/**
 * The plateau's title and artist's name through a change of song (docs/SMALL_MOTION_PLAN.md 5, user 12-23 on the film):
 * the old two go up and fade, the new two come up from below, both lines on the one clock.
 */
internal class SongWords(title: String, artist: String) {
    var title by mutableStateOf(title)
        private set
    var artist by mutableStateOf(artist)
        private set
    /** 0 in place; toward 1 on its way up and out, from −1 on its way in from below. Read it while drawing only. */
    private val k = Animatable(0f)

    /** How much of the lines is seen, and how far (dp, + = down) they stand from their place. */
    val seen get() = 1f - abs(k.value)
    val off get() = -RISE_DP * k.value

    /** The first song's name stands there at once: nothing leaves before it. */
    fun first(title: String, artist: String) {
        if (this.title.isEmpty() && this.artist.isEmpty()) { this.title = title; this.artist = artist }
    }

    suspend fun to(title: String, artist: String) {
        if (this.title != title || this.artist != artist) {
            // (another song while the last one's name is still coming in: it goes back the way it came, never through its place)
            k.animateTo(if (k.value < 0f) -1f else 1f, tween((OUT_MS * seen).toInt(), easing = PlayerMotion.IN))
            this.title = title; this.artist = artist
            k.snapTo(-1f)
        }
        if (k.value != 0f) k.animateTo(0f, tween(IN_MS, easing = PlayerMotion.OUT))
    }

    companion object {
        const val OUT_MS = 120
        const val IN_MS = 180
        const val RISE_DP = 4f
    }
}

/** [track]'s words: a change of them runs from the frame it is told of. */
@Composable
internal fun songWords(track: Track?): SongWords {
    val title = track?.title.orEmpty()
    val artist = track?.artist.orEmpty()
    val words = remember { SongWords(title, artist) }
    words.first(title, artist)
    LaunchedEffect(title, artist) { words.to(title, artist) }
    return words
}
