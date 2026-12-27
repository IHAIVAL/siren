package com.oneuibook.siren.next.browse

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.local.LocalSong
import kotlin.math.cos
import kotlin.math.sin

/**
 * The song the player has (its track id, "spotify:…", "local:…", "ytm:…") and whether it is playing, for the song rows'
 * playing mark (upstream Prism 9.5 A1B8 "playing row indicator", MIT; user 12-12 item 2). The shell provides it; null
 * outside it (tests, sheets): no row is marked.
 */
data class NowPlaying(val key: String, val playing: Boolean,
                      /**
                       * 폴백 모드's stand-in playing: the list song (its Spotify uri) the player's YouTube Music song plays
                       * for. b106, user 12-13 "풀백 재생중에 현재 재생중 표기 안해줌": the list's row is that Spotify song's and
                       * the player's id is YouTube Music's, so no row wore the mark.
                       */
                      val standsFor: String? = null,
                      /** The picture of a song played from another of the user's devices: its row here has none of its own. */
                      val lentArt: String? = null) {
    /** The device whose file plays here and the song's id there; null: the file is this device's, or it is no file. */
    private val lent: Pair<String, String>? = LocalSong.lender(key)?.let { it to key.substringAfter("$it.") }

    /**
     * [it] is the player's song: a Spotify row by its uri, an on-device or YouTube Music row by its id or uri, a shared
     * playlist's row of a file on another device by whose it is (core/siren-link, share/playlists.rs).
     */
    fun matches(it: BrowseItem): Boolean {
        if (key.isEmpty()) return false
        if (it.id == key || it.uri == key) return true
        if (standsFor != null && it.uri == standsFor) return true
        // (a PC's file has an id no other device's has; a phone's number means another file here)
        if (lent != null) return it.uri == "sirenlink://${lent.first}/${lent.second}" || lent.second.startsWith("net.") && it.id == "local:" + lent.second
        return key.startsWith(SPOTIFY) && it.uri == "spotify:track:" + key.removePrefix(SPOTIFY)
    }

    private companion object { const val SPOTIFY = "spotify:" }
}

/** The rows' mark: a tapped song still being opened ([BrowseModel.opening]), else the player's [track]. */
fun nowPlaying(opening: com.oneuibook.siren.next.ytm.YtmItem?, track: String?, playing: Boolean, standsFor: String? = null, art: String? = null): NowPlaying? =
    opening?.let { NowPlaying("ytm:" + it.id, true) } ?: track?.let { NowPlaying(it, playing, standsFor, art.takeIf { _ -> LocalSong.lender(it) != null }) }

val LocalNowPlaying = compositionLocalOf<NowPlaying?> { null }

/** Whether [it] is the player's song (and so wears the playing mark). */
@Composable
fun isNowPlaying(it: BrowseItem): Boolean = LocalNowPlaying.current?.matches(it) == true

internal const val TAG_PLAYING_BARS = "playing_bars"

/**
 * Four bars that bounce while the song plays and stand still at their resting heights while it is paused (upstream
 * Widgets.RowWaveView: 2.2dp bars 2dp apart, at most 14dp high, the same frequencies and phases). Frames are asked only
 * while playing, on a page that stands ([rememberPageClock]); [step]: ms between two of them (0: each one the screen has).
 */
@Composable
fun PlayingBars(playing: Boolean, color: Color, modifier: Modifier = Modifier, step: Long = 0) {
    val clock = rememberPageClock(playing, step)
    Canvas(modifier.testTag(TAG_PLAYING_BARS)) {
        val bw = 2.2.dp.toPx(); val gap = 2.dp.toPx()
        val total = BARS * bw + (BARS - 1) * gap
        val x0 = (size.width - total) / 2f
        val maxH = minOf(size.height * 0.85f, 14.dp.toPx()); val minH = 3.2.dp.toPx()
        val cy = size.height / 2f
        val t = clock.longValue / 1000.0
        for (i in 0 until BARS) {
            val k = height(i, t, playing)
            val bh = minH + (maxH - minH) * k
            drawRoundRect(color, Offset(x0 + i * (bw + gap), cy - bh / 2f), Size(bw, bh), CornerRadius(bw / 2f))
        }
    }
}

private const val BARS = 4
private val FREQS = floatArrayOf(5.4f, 7.1f, 6.2f, 4.9f)
private val PHASES = floatArrayOf(0f, 1.4f, 2.7f, 0.8f)
/** The resting heights (paused). */
internal val IDLE = floatArrayOf(0.35f, 0.62f, 0.44f, 0.30f)

/** Bar [i]'s height, 0..1, at [t] seconds: moving while [playing], else its resting height. */
internal fun height(i: Int, t: Double, playing: Boolean): Float =
    if (!playing) IDLE[i] else (0.5f + 0.5f * sin(t * FREQS[i] + PHASES[i]).toFloat() * (0.78f + 0.22f * cos(t * 2.3 + i).toFloat())).coerceIn(0f, 1f)
