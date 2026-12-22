package com.oneuibook.siren.next.keep

import android.content.Context
import com.oneuibook.siren.next.browse.ArtistLoad
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * "My" artists made ready ahead (ARTIST_PAGE_PLAN K4–K6): the artists followed and the first artist of each liked song,
 * newest first, become "mine" ([ArtistKeep.setMine]); their page answers are pinned (K5) and their records and pictures
 * made (K1, K2), one artist a second, after the liked songs' run of [com.oneuibook.siren.next.pregen.Pregen] (same job,
 * same conditions). Nothing extra is asked of Spotify: the lists are the ones already kept.
 */
object ArtistAhead {
    const val PREF = "artist_keep_ahead"
    /** Between two artists asked of Apple (its public pages are not asked in a burst). */
    const val GAP_MS = 1000L

    fun enabled(c: Context): Boolean = c.getSharedPreferences("siren", Context.MODE_PRIVATE).getBoolean(PREF, true)

    /** Set once the artists' answers kept before 0.0.17 b67's fix were dropped ([forgetOldReleases]). */
    const val RELEASES_RESET = "artist_releases_reset"

    /**
     * (0.0.17 b67 "앨범 또 왜 안뜨냐", A4) Once after the update: the artists' answers kept so far are asked again before
     * they are used. Their release lists were the newest 10 of any kind kept under one kind's address, a day in the cache
     * and for good in "my" artists' pinned copies. The kept files cannot be told apart by name (they are hashes), so every
     * artist answer goes ([SpotifyBrowse.forget] "/artists/"): each page asks once, and what was kept stays only to fall
     * back on while Spotify cannot answer.
     */
    fun forgetOldReleases(prefs: android.content.SharedPreferences, s: SpotifyBrowse): Boolean {
        if (prefs.getInt(RELEASES_RESET, 0) >= 1) return false
        s.forget("/artists/")
        prefs.edit().putInt(RELEASES_RESET, 1).apply()
        return true
    }

    /** "Mine" in the last run, and how many have a record. */
    @Volatile var total = 0
        private set
    @Volatile var ready = 0
        private set

    /** One of my artists: its id, name, Spotify photo (null: not known) and the titles of its songs and records known here. */
    data class Mine(val id: String, val name: String, val photo: String?, val titles: List<String>)

    /**
     * My artists (plan Q2 default: followed + liked songs' artists): followed first, in Spotify's order, then the first
     * artist of each liked song ([liked]: the tracks, newest first), each once, with the titles of their liked songs and
     * records. Pure.
     */
    fun mine(liked: List<JSONObject>, followed: JSONObject?): List<Mine> {
        val out = LinkedHashMap<String, Mine>()
        val titles = HashMap<String, MutableList<String>>()
        for (t in liked) {
            val a = t.optJSONArray("artists")?.optJSONObject(0) ?: continue
            val id = a.optString("id").takeIf { it.isNotEmpty() } ?: continue
            titles.getOrPut(id) { ArrayList() }.apply {
                t.optString("name").takeIf { it.isNotEmpty() }?.let { add(it) }
                t.optJSONObject("album")?.optString("name")?.takeIf { it.isNotEmpty() }?.let { add(it) }
            }
        }
        val items = followed?.optJSONObject("artists")?.optJSONArray("items") ?: followed?.optJSONArray("items") ?: JSONArray()
        for (it in Items.of(items).filter { it.isArtist }) out.getOrPut(it.id) { Mine(it.id, it.title, it.bigImage ?: it.image, emptyList()) }
        for (t in liked) {
            val a = t.optJSONArray("artists")?.optJSONObject(0) ?: continue
            val id = a.optString("id").takeIf { it.isNotEmpty() } ?: continue
            out.getOrPut(id) { Mine(id, a.optString("name"), null, emptyList()) }
        }
        return out.values.map { m -> m.copy(titles = (titles[m.id] ?: emptyList<String>()).distinct()) }
    }

    /** The titles kept for [id]'s page (its top songs and records), from what is kept only: nothing is asked. */
    fun keptTitles(s: SpotifyBrowse, id: String): List<String> = s.fromSaved {
        val out = ArrayList<String>()
        ArtistLoad.overviewPath(id)?.let { p -> Items.tracksOf(s.web(p, false)?.optJSONArray("tracks"), 10).forEach { out += it.title } }
        for (p in ArtistLoad.paths(id).drop(2)) runCatching {
            val o = s.get(p)
            Items.tracksOf(o.optJSONArray("tracks"), 10).forEach { out += it.title }
            Items.of(o.optJSONArray("items")).forEach { out += it.title }
        }
        out
    }

    /** The photo kept for [id] (its saved artist answer), else null. */
    fun keptPhoto(s: SpotifyBrowse, id: String): String? =
        runCatching { s.fromSaved { Items.item(s.get("/artists/$id")) } }.getOrNull()?.let { it.bigImage ?: it.image }

    /**
     * A run: my artists from the kept liked list ([likedFile], Pregen's) and followed list; the page answers of those
     * that stop being mine unpinned; then each artist's answers pinned and its record made when due, newest first,
     * until [cancelled] or the budget is full. [apple]: Apple's look is on.
     */
    fun run(keep: ArtistKeep, s: SpotifyBrowse, likedFile: File, apple: Boolean, cancelled: () -> Boolean,
            sleep: (Long) -> Unit = Thread::sleep, now: () -> Long = System::currentTimeMillis) {
        val liked = runCatching {
            val a = JSONObject(likedFile.readText()).getJSONArray("tracks")
            (0 until a.length()).map { a.getJSONObject(it) }
        }.getOrDefault(emptyList())
        val followed = runCatching { s.lastKept(FOLLOWED) }.getOrNull()
        if (liked.isEmpty() && followed == null) return
        val list = mine(liked, followed)
        val before = keep.mineIds().toSet()
        keep.setMine(list.map { it.id })
        val now2 = list.mapTo(HashSet()) { it.id }
        for (id in before) if (id !in now2) ArtistLoad.paths(id).forEach { s.unpin(it) }
        total = list.size
        val country = runCatching { s.fromSaved { s.get("/me") }.optString("country") }.getOrNull().orEmpty()
        fun count() { ready = list.count { keep.get(it.id) != null } }
        count()
        for (m in list) {
            if (cancelled()) break
            if (!keep.isMine(m.id)) continue
            if (keep.bytes() >= keep.budget) break
            ArtistLoad.paths(m.id).forEach { s.pin(it) }
            val r = keep.get(m.id)
            val photo = keptPhoto(s, m.id) ?: m.photo
            val lost = r?.found == true && keep.file(m.id, ArtistKeep.HERO) == null
            val need = r == null || (apple && keep.due(r, now())) || lost || (photo != null && r.spotUrl != photo)
            if (!need) continue
            val titles = (m.titles + keptTitles(s, m.id)).distinct()
            ArtistFetch.refresh(keep, m.id, m.name, titles, photo, country, apple, now())
            count()
            sleep(GAP_MS)
        }
        count()
    }

    const val FOLLOWED = "/me/following?type=artist&limit=50"
}
