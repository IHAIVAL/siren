package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist
import org.json.JSONObject

/**
 * Siren 링크 L3 (docs/SIREN_LINK_PLAN.md §7, user 12-14 "내 사이렌끼리...멀티 디바이스 앱"): one shared playlist as two
 * devices hold it, put together into one. Pure; no Android.
 *
 *  - rows: both sides' rows (by their row id), less the rows taken out on either side;
 *  - order: the side that last put the songs in another order (then the device id, then the longer list) is the base;
 *    the other side's new rows go right after the row they follow there (at the top when none);
 *  - name and description, cover: the side that set them last;
 *  - the playlist deleted on one side stays deleted unless it was changed after that.
 * The liked songs hold each song once: the same song liked on two devices keeps the smaller row id.
 *
 * Put together in either order, or again with its own result, it gives the same playlist, so devices that change it at
 * the same time, or while offline, end with the same list (PlaylistMergeTest).
 */
object PlaylistMerge {
    const val FORMAT = 1

    /** A playlist as it is sent: [playlist] null once it is deleted ([droppedAt]); [spotify] its Spotify copy, if made. */
    data class Doc(val id: String, val playlist: Playlist?, val droppedAt: Long = 0, val spotify: String = "") {
        fun toJson(): JSONObject = JSONObject().put("v", FORMAT).put("id", id).also { o ->
            if (droppedAt != 0L) o.put("dropped", droppedAt)
            if (spotify.isNotEmpty()) o.put("spotify", spotify)
            playlist?.let { o.put("p", it.toJson()) }
        }

        companion object {
            fun fromJson(o: JSONObject?): Doc? {
                if (o == null || o.optInt("v") != FORMAT) return null
                val id = o.optString("id")
                if (id.isEmpty()) return null
                val p = o.optJSONObject("p")?.let { Playlist.fromJson(it) }?.takeIf { it.id == id }
                return Doc(id, p, o.optLong("dropped", 0L), o.optString("spotify", ""))
            }
        }
    }

    /** The newest change in [p]: its name, cover, order, rows put in or taken out. */
    fun lastChange(p: Playlist?): Long {
        if (p == null) return 0L
        var m = maxOf(p.nameAt, p.coverAt, p.orderAt)
        for (e in p.tracks) if (e.at > m) m = e.at
        for (v in p.gone.values) if (v > m) m = v
        return m
    }

    fun merge(a: Doc, b: Doc): Doc {
        require(a.id == b.id)
        val dropped = maxOf(a.droppedAt, b.droppedAt)
        val spotify = listOf(a.spotify, b.spotify).filter { it.isNotEmpty() }.minOrNull().orEmpty()
        val p = when {
            a.playlist == null -> b.playlist
            b.playlist == null -> a.playlist
            else -> merge(a.playlist, b.playlist)
        }
        // (deleted, and nothing changed since: it stays deleted, and only the mark travels)
        val alive = p != null && (dropped == 0L || lastChange(p) > dropped)
        return Doc(a.id, if (alive) p else null, dropped, spotify)
    }

    fun merge(a: Playlist, b: Playlist): Playlist {
        val gone = HashMap<String, Long>(a.gone)
        for ((k, v) in b.gone) gone[k] = maxOf(v, gone[k] ?: 0L)
        // (the same row on both sides is the same song; told apart only to stay the same whichever side comes first)
        val rows = HashMap<String, Entry>()
        for (e in a.tracks + b.tracks) {
            val o = rows[e.rid]
            rows[e.rid] = if (o == null || key(e) < key(o)) e else o
        }
        val (base, other) = if (orderFirst(a, b, gone)) a to b else b to a
        val order = ArrayList<String>()
        val inOrder = HashSet<String>()
        for (e in base.tracks) if (e.rid !in gone && inOrder.add(e.rid)) order += e.rid
        val ot = other.tracks.map { it.rid }
        for ((i, rid) in ot.withIndex()) {
            if (rid in gone || rid in inOrder) continue
            var at = 0
            for (j in i - 1 downTo 0) { val k = order.indexOf(ot[j]); if (k >= 0) { at = k + 1; break } }
            order.add(at, rid); inOrder += rid
        }
        var tracks = order.map { rows.getValue(it) }
        if (a.id == UnifiedPlaylists.LIKED_ID) {
            val keep = HashMap<String, Entry>()
            for (e in tracks) { val k = song(e); val o = keep[k]; if (o == null || e.rid < o.rid) keep[k] = e }
            val twice = tracks.filter { keep[song(it)] !== it }
            for (e in twice) { val w = keep.getValue(song(e)); gone[e.rid] = maxOf(gone[e.rid] ?: 0L, e.at, w.at) }
            tracks = tracks.filter { keep[song(it)] === it }
        }
        val (nameSide, _) = if (later(a.nameAt, a.name + "\n" + a.desc, b.nameAt, b.name + "\n" + b.desc)) a to b else b to a
        val (coverSide, _) = if (later(a.coverAt, a.cover, b.coverAt, b.cover)) a to b else b to a
        return Playlist(a.id, nameSide.name, nameSide.desc, tracks, coverSide.cover, nameSide.nameAt, coverSide.coverAt,
            base.orderAt, base.orderBy, gone)
    }

    /**
     * Whether [a]'s order is the base: put in order later, else by the device id, else the longer list, else by its
     * rows (the lists without the rows taken out on either side, so a result put together again keeps its own order).
     */
    private fun orderFirst(a: Playlist, b: Playlist, gone: Map<String, Long>): Boolean {
        if (a.orderAt != b.orderAt) return a.orderAt > b.orderAt
        if (a.orderBy != b.orderBy) return a.orderBy > b.orderBy
        val x = a.tracks.map { it.rid }.filter { it !in gone }.distinct()
        val y = b.tracks.map { it.rid }.filter { it !in gone }.distinct()
        if (x.size != y.size) return x.size > y.size
        return x.joinToString(",") >= y.joinToString(",")
    }

    private fun later(at1: Long, v1: String, at2: Long, v2: String): Boolean = if (at1 != at2) at1 > at2 else v1 >= v2

    private fun key(e: Entry): String = e.toJson().toString()

    /** One song in the liked songs: a song on a phone by its device and number, a music server's by its own id, others by the player's id. */
    private fun song(e: Entry): String = if (e.net) "local:" + e.id else if (e.local) "local:" + e.dev + ":" + e.id else e.trackId()?.value ?: e.uri
}
