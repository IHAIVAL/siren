package com.oneuibook.siren.next.browse

/** Spotify's downloaded history: read on the phone; the recap's own rules use these. */
object SpotifyHistory {
    const val MIN_PLAY_MS = 30_000L
    const val NAME_PREFIX = "spotifyname:"
    class Play(val id: String, val uri: String, val name: String, val artist: String, val album: String, val at: Long, val ms: Long)
}

/** Pictures and films to share are drawn here too (desktop/…/share). */
val SHARE_PICTURES = true
