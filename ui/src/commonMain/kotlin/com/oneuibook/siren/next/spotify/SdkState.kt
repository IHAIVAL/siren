package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.core.ffi.CoverImage
import com.oneuibook.siren.next.core.ffi.PlayerState
import com.oneuibook.siren.next.core.ffi.coverOfWidth
import com.oneuibook.siren.next.core.ffi.spotifyPlayerState
import com.oneuibook.siren.next.core.wire

/** One `player_state_changed` from the Web Playback SDK, as the page sends it. Pure, so it is tested without a WebView. */
data class SdkState(
    val paused: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val shuffle: Boolean,
    /** 0 off, 1 context, 2 track. */
    val repeatMode: Int,
    val contextUri: String,
    val trackId: String,
    val trackUri: String,
    val name: String,
    val album: String,
    val albumUri: String,
    val artists: List<String>,
    val artistUris: List<String>,
    /** Cover images, widest first. */
    val images: List<Pair<String, Int>>,
    /**
     * The songs the in-app player plays next (the SDK's `track_window.next_tracks`: up to two, queued songs, the place's
     * next ones and autoplay's), each as a state of its own (paused, no position). 0.0.12 feedback C.
     */
    val next: List<SdkState> = emptyList(),
) {
    /** The image closest to [px] wide, not narrower where one is. */
    fun image(px: Int): String? = coverOfWidth(images.core(), px)

    internal fun core(): PlayerState = PlayerState(paused, positionMs, durationMs, shuffle, repeatMode, contextUri.wire(), trackId.wire(),
        trackUri.wire(), name.wire(), album.wire(), albumUri.wire(), artists.wire(), artistUris.wire(), images.core(), next.map { it.core() })

    companion object {
        fun parse(json: String): SdkState? = spotifyPlayerState(json.wire())?.app()

        private fun List<Pair<String, Int>>.core() = map { CoverImage(it.first.wire(), it.second) }

        private fun PlayerState.app(): SdkState = SdkState(paused, positionMs, durationMs, shuffle, repeatMode, contextUri, trackId, trackUri,
            name, album, albumUri, artists, artistUris, images.map { it.url to it.width }, next.map { it.app() })
    }
}
