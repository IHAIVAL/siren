package com.oneuibook.siren.next.browse

/** Spotify's downloaded history: read on the phone; the recap's own rules use these. */
object SpotifyHistory {
    const val MIN_PLAY_MS = 30_000L
    const val NAME_PREFIX = "spotifyname:"
    class Play(val id: String, val uri: String, val name: String, val artist: String, val album: String, val at: Long, val ms: Long)
}

/** Pictures to share are drawn on the phone: here a long press on a lyric line does nothing, and a song's 공유 sends its link. */
val SHARE_PICTURES = false
