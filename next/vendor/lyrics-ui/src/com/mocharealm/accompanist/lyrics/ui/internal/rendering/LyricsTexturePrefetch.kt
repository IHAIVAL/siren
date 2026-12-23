package com.mocharealm.accompanist.lyrics.ui.internal.rendering

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.internal.diagnostics.traceLyrics
import com.mocharealm.accompanist.lyrics.ui.internal.playback.LyricsPlaybackState
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import kotlinx.coroutines.flow.collectLatest

/** A bounded GPU warm-up window, independent of text preparation and lazy item lifetimes. */
@Composable
internal fun LyricsTexturePrefetch(
    lines: List<PreparedLine?>,
    resources: LyricsRenderResources,
    playback: LyricsPlaybackState,
    state: LyricsLazyListState,
    showPhonetic: Boolean,
    focusedItem: () -> Int,
) {
    val focus by rememberUpdatedState(focusedItem)
    val phoneticShown by rememberUpdatedState(showPhonetic)
    LaunchedEffect(lines, resources, playback, state) {
        val requested = mutableSetOf<ImageBitmap>()
        snapshotFlow {
                val anchor = if (state.isManualScrolling) state.firstVisibleItemIndex
                    else maxOf(state.firstVisibleItemIndex, focus())
                val aligned = phoneticShown
                buildList {
                    fun addVisible(index: Int, line: PreparedLine) {
                        if (!playback.line(line).visible.value) return
                        line.before.forEach { addVisible(index, it) }
                        add(index to line.variant(aligned))
                        line.after.forEach { addVisible(index, it) }
                    }
                    for (index in maxOf(0, anchor - 1)..minOf(lines.lastIndex, anchor + 6)) {
                        lines[index]?.let { addVisible(index, it) }
                    }
                }
            }
            .collectLatest { visible ->
                // (Siren 2.0.3 R1: the window is kept whole in the cache before any of it is made)
                resources.warm(visible.map { it.second })
                val pages = linkedSetOf<ImageBitmap>()
                suspend fun upload() {
                    for (page in pages) if (page !in requested) {
                        // Schedule at most one page per frame. prepareToDraw is a platform hint,
                        // not a guarantee of residency; upload timing is checked in trace.
                        withFrameNanos {}
                        traceLyrics("Lyrics.prefetchTexture") { page.prepareToDraw() }
                        requested.add(page)
                    }
                }
                for ((index, line) in visible) {
                    // (Siren 3.15.0: the lines on screen and the next one are made at once, those further down when
                    // the app stands still; a finger scrolling the lyrics needs them all)
                    if (!state.isManualScrolling && state.beyond(index)) LyricsHooks.rest?.let { upload(); it() }
                    pages.addAll(resources.prepareRaster(line).pages)
                }
                requested.retainAll(pages)
                upload()
            }
    }
}
