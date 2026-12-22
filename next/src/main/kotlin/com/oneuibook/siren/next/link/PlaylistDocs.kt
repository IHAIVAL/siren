package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.playlist.PlaylistMerge
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist
import org.json.JSONObject

/**
 * Siren 링크 L3: the shared playlists and the app's likes as documents (`pl_<id>`, [PlaylistMerge.Doc]) for the
 * user's other Sirens ([LinkSync]).
 *
 * As sent, a playlist is the same on every device: the liked songs' name is not sent (each device names them in its
 * language), nor a photo chosen as the cover (it stays on its phone; plan L5), and a song on a phone is its own
 * device's file ([Entry.dev] and that device's number). Here, another device's file becomes this phone's file of the
 * same song ([findHere]: title, artist and length) or a stand-in that plays nothing and is shown dimmed; it is looked for
 * again before every exchange, so a song copied onto this phone later turns up.
 *
 * [me]: this device's id; [spotifyOf] / [adoptSpotify]: the playlist's copy on Spotify (SpotifySync), so a second device
 * does not make another copy.
 */
class PlaylistDocs(
    private val pl: UnifiedPlaylists,
    private val me: () -> String,
    private val findHere: (Entry) -> Entry? = { null },
    /** Whether this device has the music server of a song (its id, "net.<server>.<key>"). */
    private val hasNet: (String) -> Boolean = { true },
    private val spotifyOf: (String) -> String = { "" },
    private val adoptSpotify: (String, String) -> Unit = { _, _ -> },
) : SyncDocs {
    companion object {
        const val PREFIX = "pl_"
        /** The liked songs' name as sent (Playlist needs one). */
        const val LIKED_NAME = "liked"
        private val SAFE = Regex("[A-Za-z0-9_\\-]{1,64}")
    }

    override val prefix = PREFIX
    override fun name(key: String) = PREFIX + key
    override fun keyOf(doc: JSONObject): String? = doc.optString("id").takeIf { SAFE.matches(it) }
    private val dirty = LinkedHashSet<String>()

    /** [id] was changed here ([UnifiedPlaylists.changed]): it goes to the others. */
    fun changed(id: String) = synchronized(dirty) { dirty += id }

    override fun candidates(all: Boolean): Collection<String> =
        (if (all) pl.syncIds() else synchronized(dirty) { dirty.toList() }).filter { SAFE.matches(it) }

    override fun done() = synchronized(dirty) { dirty.clear() }

    override fun local(key: String): JSONObject? {
        val (p, dropped) = pl.syncState(key)
        if (p == null && dropped == 0L) return null
        return PlaylistMerge.Doc(key, p?.let { sent(it) }, dropped, spotifyOf(key)).toJson()
    }

    override fun merge(a: JSONObject, b: JSONObject): JSONObject {
        val x = PlaylistMerge.Doc.fromJson(a); val y = PlaylistMerge.Doc.fromJson(b)
        if (x == null) return b
        if (y == null || x.id != y.id) return a
        return PlaylistMerge.merge(x, y).toJson()
    }

    override fun apply(key: String, doc: JSONObject) {
        val d0 = PlaylistMerge.Doc.fromJson(doc) ?: return
        var spotify = ""
        pl.applyRemote(key) { cur, dropped ->
            // (a change made here since this playlist was read is kept: put together once more)
            val d = if (cur == null && dropped == 0L) d0 else PlaylistMerge.merge(PlaylistMerge.Doc(key, cur?.let { sent(it) }, dropped, d0.spotify), d0)
            spotify = d.spotify.takeIf { d.playlist != null }.orEmpty()
            d.playlist?.let { here(it, cur) } to d.droppedAt
        }
        if (spotify.isNotEmpty()) adoptSpotify(key, spotify)
    }

    /** Another device's files looked for again (the library may have been read since). */
    override fun prepare() {
        for (id in pl.syncIds()) {
            val p = pl.syncState(id).first
            if (p == null || p.tracks.none { it.oid.isNotEmpty() || it.net && !hasNet(it.id) }) continue
            if (here(sent(p), p).tracks == p.tracks) continue
            pl.applyRemote(id) { cur, dropped -> cur?.let { here(sent(it), it) } to dropped }
        }
    }

    /** [p] as sent: the same on every device. */
    fun sent(p: Playlist): Playlist = p.copy(
        name = if (p.liked) LIKED_NAME else p.name,
        cover = if (UnifiedPlaylists.isPhotoCover(p.cover)) "" else p.cover,
        tracks = p.tracks.map { e ->
            when {
                e.oid.isNotEmpty() -> e.copy(id = e.oid, uri = e.ouri, oid = "", ouri = "")
                // (a song of a music server is the same one on every device)
                e.net -> e.copy(dev = "")
                e.local && e.dev.isEmpty() -> e.copy(dev = me())
                else -> e
            }
        },
    )

    /** [p] as sent made this phone's: other devices' files, and this phone's own chosen photo kept. */
    private fun here(p: Playlist, now: Playlist?): Playlist {
        val mine = me()
        val tracks = p.tracks.map { e ->
            if (e.net) {
                // (a server this device doesn't have: its own file of the song, else the row as it is, for when it has)
                val f = if (hasNet(e.id)) null else findHere(e)
                if (f != null) e.copy(id = f.id, uri = f.uri, oid = e.id, ouri = e.uri) else e.copy(dev = "")
            }
            else if (!e.local || e.dev.isEmpty() || e.dev == mine) e
            else {
                val f = findHere(e)
                if (f != null) e.copy(id = f.id, uri = f.uri, oid = e.id, ouri = e.uri)
                else e.copy(id = "x" + e.dev.take(8) + "_" + e.id, uri = "sirenlink://" + e.dev + "/" + e.id, oid = e.id, ouri = e.uri)
            }
        }
        val cover = now?.cover?.takeIf { p.cover.isEmpty() && UnifiedPlaylists.isPhotoCover(it) } ?: p.cover
        return p.copy(tracks = tracks, cover = cover)
    }
}
