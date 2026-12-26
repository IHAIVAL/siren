package com.oneuibook.siren.next.browse

/** A Spotify song's row was made: 폴백 모드 keeps its name (ytm/YtmFallback). */
internal fun sawSong(it: BrowseItem) =
    com.oneuibook.siren.next.ytm.YtmFallback.saw(it.uri, it.title, it.artistName.ifEmpty { it.subtitle }, it.durationMs, it.image, it.albumName,
        it.albumUri.substringAfter("spotify:album:", ""), it.playable)
