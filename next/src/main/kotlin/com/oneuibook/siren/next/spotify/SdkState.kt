package com.oneuibook.siren.next.spotify

import org.json.JSONObject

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
    fun image(px: Int): String? = images.sortedBy { it.second }.let { l -> (l.firstOrNull { it.second >= px } ?: l.lastOrNull())?.first }

    companion object {
        fun parse(json: String): SdkState? = runCatching { of(JSONObject(json)) }.getOrNull()

        private fun of(o: JSONObject): SdkState {
            val nx = o.optJSONArray("next")
            val ars = o.optJSONArray("artists")
            val imgs = o.optJSONArray("images")
            return SdkState(
                paused = o.optBoolean("paused", true),
                positionMs = o.optLong("position"),
                durationMs = o.optLong("duration"),
                shuffle = o.optBoolean("shuffle"),
                repeatMode = o.optInt("repeat_mode"),
                contextUri = o.optString("context_uri"),
                trackId = o.optString("id"),
                trackUri = o.optString("uri"),
                name = o.optString("name"),
                album = o.optString("album_name"),
                albumUri = o.optString("album_uri"),
                artists = (0 until (ars?.length() ?: 0)).mapNotNull { ars!!.optJSONObject(it)?.optString("name") },
                artistUris = (0 until (ars?.length() ?: 0)).mapNotNull { ars!!.optJSONObject(it)?.optString("uri")?.ifEmpty { null } },
                images = (0 until (imgs?.length() ?: 0)).mapNotNull { i ->
                    imgs!!.optJSONObject(i)?.let { it.optString("url").ifEmpty { null }?.to(it.optInt("width")) }
                }.sortedByDescending { it.second },
                next = (0 until (nx?.length() ?: 0)).mapNotNull { i -> nx!!.optJSONObject(i)?.let { of(it) }?.takeIf { it.trackId.isNotEmpty() } },
            )
        }
    }
}
