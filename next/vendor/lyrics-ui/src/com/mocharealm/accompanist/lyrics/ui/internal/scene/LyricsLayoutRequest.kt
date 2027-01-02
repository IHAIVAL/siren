package com.mocharealm.accompanist.lyrics.ui.internal.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.preparation.prepareLyrics
import com.mocharealm.accompanist.lyrics.ui.profile.LyricsProfile

/** Layout invalidation inputs. Paint color and playback never invalidate text geometry. */
internal data class LyricsLayoutRequest(
    val lyrics: SyncedLyrics,
    val profiles: List<LyricsProfile>,
    val measurer: TextMeasurer,
    val normalStyle: TextStyle,
    val accompanimentStyle: TextStyle,
    val phoneticStyle: TextStyle,
    val width: Float,
    val density: Density,
    val direction: LayoutDirection,
    val translationStyle: TextStyle,
) {
    /** Captions are always measured: hiding them selects a second geometry, never a re-prepare. */
    fun prepare() = prepareLyrics(
        lyrics, profiles, measurer, normalStyle, accompanimentStyle, phoneticStyle,
        width, density.density, true, fontScale = density.fontScale,
        translationStyle = translationStyle,
    )}

/**
 * (Siren, 2027-01-02: the phone folded and turned had all of a song's lines laid out and the pictures of those round the sung one
 * made again for each window it went through, with the lyrics shut.) [now], or while the page is kept but not shown ([standing]) the one
 * before it, for the same lyrics, until there is a rest ([LyricsHooks.rest]). Shown, it has [now] at once.
 */
@Composable
internal fun settledRequest(now: LyricsLayoutRequest, standing: Boolean): LyricsLayoutRequest {
    val held = remember { arrayOfNulls<LyricsLayoutRequest>(1) }
    var rested by remember { mutableStateOf<LyricsLayoutRequest?>(null) }
    val was = held[0]
    val waits = was != null && was != now && standing && rested != now && was.lyrics == now.lyrics && LyricsHooks.rest != null
    if (!waits) held[0] = now
    LaunchedEffect(now, waits) { if (waits) { LyricsHooks.rest?.invoke(); rested = now } }
    return if (waits) was!! else now
}
