package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import com.mocharealm.accompanist.lyrics.ui.internal.rendering.PreparedLineText

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.ui.internal.scene.rememberLyricsScene
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLyrics
import com.mocharealm.accompanist.lyrics.ui.profile.DefaultLyricsProfiles
import com.mocharealm.accompanist.lyrics.ui.profile.LyricsProfile
import com.mocharealm.accompanist.lyrics.ui.internal.scene.LyricsLayoutRequest

/**
 * Standalone entry point. In a lyrics list, pass a complete prepared line from the parent cache.
 *
 * @param currentTimeProvider Playback position in milliseconds, backed by observable Compose state.
 * @param onPictured (Siren) called once the line's picture is made: until then it takes its room and draws nothing.
 */
@Composable
fun KaraokeLineText(
    line: KaraokeLine,
    currentTimeProvider: () -> Int,
    modifier: Modifier = Modifier,
    normalLineTextStyle: TextStyle = TextStyle.Default,
    translationTextStyle: TextStyle = TextStyle.Default,
    accompanimentLineTextStyle: TextStyle = TextStyle.Default,
    phoneticTextStyle: TextStyle = TextStyle.Default,
    activeColor: Color = Color.White,
    blendMode: BlendMode = BlendMode.SrcOver,
    showDebugRectangles: Boolean = false,
    showTranslation: Boolean = true,
    showPhonetic: Boolean = true,
    preparedLine: PreparedLine? = null,
    textMeasurer: TextMeasurer = rememberTextMeasurer(),
    renderProfiles: List<LyricsProfile> = DefaultLyricsProfiles,
    onPictured: (() -> Unit)? = null,
) {
    val lyrics = remember(line) {
        com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics(listOf(line))
    }
    val external = remember(preparedLine) { preparedLine?.let { PreparedLyrics(listOf(it)) } }
    val profiles = remember(renderProfiles) {
        renderProfiles + DefaultLyricsProfiles.filter { it !in renderProfiles }
    }
    BoxWithConstraints(modifier.graphicsLayer { this.blendMode = blendMode }) {
        val density = LocalDensity.current
        val width =
            with(density) {
                    (maxWidth - if (line is KaraokeLine.AccompanimentKaraokeLine) 0.dp else 32.dp)
                        .toPx()
                }
                .coerceAtLeast(1f)
        // (Siren, user 12-25 "전환시 가사 깜빡임": a line laid out again (another width or size) gives way only once
        // the picture of what replaces it is made, as the page's lines do since 2.7.0; it was blank for a frame or two)
        val phoneticNow by rememberUpdatedState(showPhonetic)
        val scene = rememberLyricsScene(
            LyricsLayoutRequest(
                lyrics, profiles, textMeasurer, normalLineTextStyle, accompanimentLineTextStyle,
                phoneticTextStyle, width, density, LocalLayoutDirection.current,
                translationTextStyle,
            ),
            activeColor,
            currentTimeProvider,
            external,
            warmUp = { next -> warmShownLines(next, first = 0, viewPx = Float.MAX_VALUE, gapPx = 0f, phonetic = phoneticNow) },
        ) ?: return@BoxWithConstraints
        val prepared = scene.lyrics.lines.single()!!
        if (onPictured != null && scene.resources.rasterState(if (showPhonetic) prepared else prepared.compact ?: prepared).value != null)
            SideEffect(onPictured)
        PreparedLineText(
            prepared,
            scene.timeline.state,
            scene.resources,
            currentTimeProvider = currentTimeProvider,
            showTranslation = showTranslation,
            showPhonetic = showPhonetic,
            showDebugRectangles = showDebugRectangles,
        )
    }
}
