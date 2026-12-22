package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.core.ffi.PlaylistDoc
import com.oneuibook.siren.next.core.ffi.playlistDocJson
import com.oneuibook.siren.next.core.ffi.playlistDocOf
import com.oneuibook.siren.next.core.ffi.playlistDocsMerge
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist
import org.json.JSONObject

/**
 * Siren 링크 L3 (docs/SIREN_LINK_PLAN.md §7, user 12-14 "내 사이렌끼리...멀티 디바이스 앱"): one shared playlist as two
 * devices hold it, put together into one (core/siren-sync, merge.rs, which says how).
 */
object PlaylistMerge {
    /** A playlist as it is sent: [playlist] null once it is deleted ([droppedAt]); [spotify] its Spotify copy, if made. */
    data class Doc(val id: String, val playlist: Playlist?, val droppedAt: Long = 0, val spotify: String = "") {
        fun toJson(): JSONObject = JSONObject(playlistDocJson(wire()))

        internal fun wire() = PlaylistDoc(id.wire(), playlist?.wire(), droppedAt, spotify.wire())

        companion object {
            fun fromJson(o: JSONObject?): Doc? = o?.let { playlistDocOf(it.toString().wire()) }?.let { of(it) }

            internal fun of(d: PlaylistDoc) = Doc(d.id, d.playlist?.let { Playlist.of(it) }, d.droppedAt, d.spotify)
        }
    }

    /** Two devices' copies of the same playlist. */
    fun merge(a: Doc, b: Doc): Doc {
        require(a.id == b.id)
        return Doc.of(playlistDocsMerge(a.wire(), b.wire()))
    }
}
