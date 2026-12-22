package com.oneuibook.siren.next.local

import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmStream

/** A YouTube Music row's song (search, pages, up-next), with its album and artist pages. */
fun LocalSong.Companion.ofYtm(it: YtmItem): LocalSong {
    // (b97: what YouTube Music says the row is, for the self test: a song's audio, a music video or an upload)
    YtmStream.noteType(it.id, it.videoType)
    return ofYtm(it.id, it.title, it.artist.ifEmpty { it.subtitle }, it.album, it.durationMs, it.thumb, it.albumId, it.artistId)
}
