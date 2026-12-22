package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable

/** Spotify's downloaded history: read on the phone; the recap's own rules use these. */
object SpotifyHistory {
    const val MIN_PLAY_MS = 30_000L
    const val NAME_PREFIX = "spotifyname:"
    class Play(val id: String, val uri: String, val name: String, val artist: String, val album: String, val at: Long, val ms: Long)
}

// The shared playlists' pages have not come over yet (their stage is the link's): nothing on the PC leads to them.

object SharedPages {
    /** The app's likes are one of the shared playlists: no unified mode without them. */
    const val HERE = false
    @Suppress("UNUSED_PARAMETER") fun sharedOf(it: BrowseItem, appOf: (String) -> String?, there: (String) -> Boolean): String? = null
}

@Suppress("UNUSED_PARAMETER") @Composable
fun SharedListPage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, root: Boolean = false) {}

@Suppress("UNUSED_PARAMETER") @Composable
fun SharedDetailPage(m: BrowseModel, a: BrowseActions, id: String, padding: PaddingValues) {}

@Suppress("UNUSED_PARAMETER") @Composable
fun SharedPicker(m: BrowseModel, pick: SharePick) {}
