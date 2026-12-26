package com.mocharealm.accompanist.lyrics.ui.internal.scene

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLyrics
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.LyricsRenderResources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shared lifecycle for full lyrics and standalone lines; no preparation happens in composition.
 *
 * (Siren 2.7.0, user 12-12 "업데이트하고 전환시 가사 리프레시?": a new request for the same lyrics (another size or
 * width: the 폴드 split's lines take the cover screen's size and the full window's the main screen's) made the scene
 * null until the new geometry was prepared, so the page drew nothing and its lines came back one a frame as their
 * rasters were made, ~0.4 s after every split ↔ full move. Now the scene on screen stays until its replacement is
 * prepared and [warmUp] has made the rasters of the lines it will show, and they change in one frame. Other lyrics
 * (another song) still start empty, as published.)
 */
@Composable
internal fun rememberLyricsScene(
    request: LyricsLayoutRequest,
    color: Color,
    currentPosition: () -> Int,
    preparedLyrics: PreparedLyrics? = null,
    warmUp: (suspend (LyricsScene) -> Unit)? = null,
): LyricsScene? {
    val position by rememberUpdatedState(currentPosition)
    val warm by rememberUpdatedState(warmUp)
    // (Siren 2.7.0) the scene last shown and the lyrics it shows: held while the same lyrics are prepared again
    val held = remember { HeldScene() }
    val holding = held.scene?.takeIf { held.lyrics === request.lyrics || held.lyrics == request.lyrics }
    val layoutState = remember(request, preparedLyrics) { mutableStateOf<LyricsSession?>(null) }
    LaunchedEffect(layoutState) {
        while (isActive) {
            val session = withContext(Dispatchers.Default) {
                LyricsSession(request.lyrics, preparedLyrics ?: request.prepare())
            }
            layoutState.value = session
            // External geometry is caller-owned, including its font invalidation policy.
            if (preparedLyrics != null) return@LaunchedEffect
            snapshotFlow { session.lyrics.hasStaleFonts() }.first { it }
        }
    }
    val session = layoutState.value
    val sceneState = remember(session?.lyrics, session?.timeline) {
        mutableStateOf<LyricsScene?>(null)
    }
    if (session != null) {
        val prepared = session.lyrics
        val timeline = session.timeline
        val items = session.items
        val replacing = holding != null
        LaunchedEffect(sceneState, request.density, request.direction) {
            val resources = withContext(Dispatchers.Default) {
                LyricsRenderResources(prepared, color, request.density, request.direction)
            }
            timeline.update(position())
            val next = LyricsScene(prepared, timeline, resources, items)
            // (Siren 2.7.0) the lines that will show are made before the old scene gives way (a bound on the wait:
            // after it the scene changes anyway and the rest come in as they are made)
            try {
                if (replacing) warm?.let { w -> withTimeoutOrNull(WARM_UP_LIMIT_MS) { w(next) } }
                // (Siren, 12-25: lines that are drawn would be gone until their new pictures are made)
                if (replacing && held.scene?.resources?.pictured == true && !resources.pictured) LyricsHooks.blanked.incrementAndGet()
                sceneState.value = next
            } finally {
                // (Siren 3.15.0: given up before it was shown, it holds nothing)
                if (sceneState.value !== next) resources.close()
            }
        }
    }
    val scene = sceneState.value ?: holding ?: return null
    if (scene === sceneState.value) { held.scene = scene; held.lyrics = request.lyrics }
    LaunchedEffect(scene.timeline) {
        snapshotFlow { position() }.collect { scene.timeline.update(it) }
    }
    SideEffect { scene.resources.updateColor(color) }
    // (Siren 3.15.0: the pictures go with the scene, at once)
    DisposableEffect(scene.resources) {
        scene.resources.open()
        onDispose { scene.resources.close() }
    }
    return scene
}

/** (Siren 2.7.0) What [rememberLyricsScene] keeps of the scene last shown. */
private class HeldScene {
    var scene: LyricsScene? = null
    var lyrics: SyncedLyrics? = null
}

/** (Siren 2.7.0) The longest a replacement scene waits for its first lines' rasters. */
private const val WARM_UP_LIMIT_MS = 1500L
