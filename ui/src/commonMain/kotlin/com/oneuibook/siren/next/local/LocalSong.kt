package com.oneuibook.siren.next.local

import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId

/**
 * A song file on the device, as MediaStore lists it (old Player.Track of LocalMusic). [id] is MediaStore's number;
 * [albumKey] groups it ("lalbum:<album id>", or one key for every disc of a merged album); [art] the picture key of
 * its album (local/LocalArt).
 */
data class LocalSong(
    val id: Long, val uri: String, val title: String, val artist: String, val album: String, val albumId: Long,
    val durationMs: Long, val added: Long, val disc: Int, val trackNo: Int,
    val albumKey: String, val albumGroup: String? = null, val art: String = "",
    /**
     * A YouTube Music song played by this phone's player from YouTube's stream (user 12-12 "직접받기"): its video id.
     * Null for a song file. Its [id] is 0, its [uri] "ytm:" + the id (no file, no tags).
     */
    val ytm: String? = null,
    /** A YouTube Music song's album (browse id) and first artist (channel id), "" unknown: the player's album and artist taps. */
    val ytmAlbum: String = "",
    val ytmArtist: String = "",
    /**
     * A song file on one of the user's music servers (docs/NETWORK_SOURCES_PLAN.md): "<server id>.<key>"
     * (`folders` in core/siren-sources). Null for a file on the phone. Its [id] is 0, its [uri] "net:" + this.
     * A song in a PC's own folders has one too, of the place [HERE], and one played from another of the user's devices
     * ("link.<device>.<its id there>"): ask [server] whether it is a server's, [lender] whose it is, [far] whether it is either's.
     */
    val net: String? = null,
    /**
     * A music server's song that is on the phone too (same title, artist and length, plan Q7): the lists of every song
     * show the phone's only; its own album stays whole.
     */
    val twin: Boolean = false,
) {
    val trackId: TrackId get() = when {
        ytm != null -> TrackId("ytm:$ytm")
        net != null -> TrackId("local:net.$net")
        else -> TrackId("local:$id")
    }
    val artistKey: String get() = ARTIST_PREFIX + artist

    /** [net] of a song on one of the user's music servers; null for a file of this device's own, on the phone or in a PC's folders. */
    val server: String? get() = net?.takeIf(::ofServer)

    /** [net] of a song whose file is not on this device: a music server's, or another of the user's devices'. */
    val far: String? get() = net?.takeIf(::isFar)

    /** A file of this device's own: no server's, no other device's and no YouTube Music song. */
    val own: Boolean get() = ytm == null && far == null

    /** The id of the user's other device whose file this is, played from there ([com.oneuibook.siren.next.link.LentSongs]). */
    val lender: String? get() = net?.let(::lenderOf)

    /** The player's track for it. */
    fun track(): Track = Track(trackId, title, artist, albumGroup ?: album, durationMs, art.ifEmpty { null }, albumId = ytmAlbum, artistId = ytmArtist)

    internal fun core() = PhoneSong(id, uri, title, artist, album, albumId, durationMs, added, disc, trackNo, albumKey, albumGroup, art, ytm, ytmAlbum, ytmArtist, net)

    companion object {
        internal fun of(s: PhoneSong) = LocalSong(s.id, s.uri, s.title, s.artist, s.album, s.albumId, s.durationMs, s.added, s.disc, s.trackNo, s.albumKey,
            s.albumGroup, s.art, s.ytm, s.ytmAlbum, s.ytmArtist, s.net)

        const val ARTIST_PREFIX = "lartist:"

        /** Where a PC's own folders stand among the servers' ids (desktop/native/src/music.rs): this device, no server. */
        const val HERE = "00000000"

        /** The music server's song ([server]) that a track's or a playlist song's [id] names ("local:net.…", "net.…"); null: it is none. */
        fun serverSong(id: String): String? = netOf(id)?.takeIf(::ofServer)

        /** The same for a song whose file is not on this device ([far]). */
        fun farSong(id: String): String? = netOf(id)?.takeIf(::isFar)

        /** The device that lends the song a track's or a playlist song's [id] names ("local:net.link.<device>.…"); null: none does. */
        fun lender(id: String): String? = netOf(id)?.let(::lenderOf)

        /** Before the device's id in a song's [net] (core: `of_link`). */
        private const val LINK = "link."

        private fun netOf(id: String) = id.removePrefix("local:").takeIf { it.startsWith("net.") }?.substring(4)
        private fun isFar(net: String) = !net.startsWith("$HERE.")
        private fun ofServer(net: String) = isFar(net) && !net.startsWith(LINK)
        private fun lenderOf(net: String) = net.takeIf { it.startsWith(LINK) }?.removePrefix(LINK)?.substringBefore('.')

        /** The song a playlist row names on another of the user's devices; null: it is none of those ([lender]). */
        fun lent(id: String, title: String, artist: String, album: String, durationMs: Long, art: String): LocalSong? =
            netOf(id)?.takeIf { lenderOf(it) != null }?.let { LocalSong(0, "net:$it", title, artist, album, 0, durationMs, 0, 0, 0, "", null, art, net = it) }

        /** A YouTube Music song to play from its stream ([ytm]). */
        fun ofYtm(videoId: String, title: String, artist: String, album: String, durationMs: Long, art: String,
                  albumId: String = "", artistId: String = ""): LocalSong =
            LocalSong(0, "ytm:$videoId", title, artist, album, 0, durationMs, 0, 0, 0, "", null, art, videoId, albumId, artistId)
    }
}
