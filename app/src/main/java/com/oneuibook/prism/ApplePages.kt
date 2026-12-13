package com.oneuibook.prism

import android.view.View
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject

/**
 * Screens for the Apple Music source (AppleMusic): the sign-in card, the library, recently played, a playlist or
 * album's songs, and search. Built from the existing parts (Widgets.Group, trackRow, messageCard) in their own style.
 */
object ApplePages {

    /** A row's thing: a song (track set) or a collection to open (kind = "playlist" / "album" / "station"). */
    private class Entry(val item: Widgets.Item, val track: Player.Track?, val kind: String?, val listPath: String?)

    /** Apple resource → row. Songs play; playlists and albums open their songs; stations play at once. */
    private fun entry(o: JSONObject?): Entry? {
        if (o == null) return null
        val a = o.optJSONObject("attributes") ?: return null
        val id = o.optString("id")
        val type = o.optString("type")
        val it = Widgets.Item()
        it.id = id
        it.type = type
        it.title = a.optString("name")
        it.subtitle = a.optString("artistName", a.optString("curatorName", ""))
        it.image = AppleMusic.art(a, 160)
        it.uri = AppleMusic.URI_PREFIX + type + ":" + id
        it.raw = o
        val t = AppleMusic.track(o)
        if (t != null) return Entry(it, t, null, null)
        return when (type) {
            "library-playlists" -> Entry(it, null, "playlist", "/v1/me/library/playlists/$id/tracks?limit=100")
            "playlists" -> Entry(it, null, "playlist", "/v1/catalog/{{storefrontId}}/playlists/$id/tracks?limit=100")
            "library-albums" -> Entry(it, null, "album", "/v1/me/library/albums/$id/tracks?limit=100")
            "albums" -> Entry(it, null, "album", "/v1/catalog/{{storefrontId}}/albums/$id/tracks?limit=100")
            "stations" -> Entry(it, null, "station", null)
            else -> null
        }
    }

    private fun entries(arr: JSONArray?): List<Entry> {
        val l = ArrayList<Entry>()
        if (arr == null) return l
        for (i in 0 until arr.length()) entry(arr.optJSONObject(i))?.let { l.add(it) }
        return l
    }

    /** Fills [into] with a message when Apple can't show music yet; true if it did. */
    private fun blocked(p: Page, into: LinearLayout): Boolean {
        val m = p.main
        if (AppleMusic.web == null) AppleMusic.start(m, m.root)
        val pr = AppleMusic.problem
        if (pr != null && !AppleMusic.kitReady) {
            into.addView(Widgets.messageCard(m, Icons.SOURCE_APPLE, m.getString(R.string.apple_load_failed), m.getString(R.string.apple_signin)) {
                AppleMusic.signIn(m)
            })
            watch(p)
            return true
        }
        if (!AppleMusic.kitReady) {
            into.addView(Widgets.caption(m, m.getString(R.string.apple_loading)))
            into.addView(Widgets.spinner(m, 160))
            watch(p)
            return true
        }
        if (!AppleMusic.authorized && AppleMusic.restoring) {
            into.addView(Widgets.caption(m, m.getString(R.string.apple_restoring)))
            into.addView(Widgets.spinner(m, 160))
            watch(p)
            return true
        }
        if (!AppleMusic.authorized) {
            val card = Widgets.messageCard(m, Icons.SOURCE_APPLE, m.getString(R.string.apple_signin_prompt), m.getString(R.string.apple_signin)) {
                AppleMusic.signIn(m)
            }
            into.addView(card)
            into.addView(Widgets.caption(m, m.getString(R.string.apple_note)))
            watch(p)
            return true
        }
        return false
    }

    /** Rebuilds the page once when Apple's state changes (page loaded, signed in). */
    private fun watch(p: Page) {
        val r = object : Runnable {
            override fun run() {
                AppleMusic.listeners.remove(this)
                if (p.isAttachedToWindow) p.rebuild()
            }
        }
        AppleMusic.listeners.add(r)
    }

    /** Home and library tabs: library rows, then recently played songs. */
    @JvmStatic fun home(page: android.widget.FrameLayout) {
        val p = page as Page
        val m = p.main
        val c = p.content
        if (blocked(p, c)) return
        val g = Widgets.Group(m, null)
        g.row(Icons.QUEUE, Ui.ACCENT, m.getString(R.string.lib_playlists), null, true) {
            m.push(ListPage(m, m.getString(R.string.lib_playlists), "/v1/me/library/playlists?limit=100", null))
        }
        g.row(Icons.CLOCK, Ui.ACCENT, m.getString(R.string.apple_recent_added), null, true) {
            m.push(ListPage(m, m.getString(R.string.apple_recent_added), "/v1/me/library/recently-added?limit=10", null))
        }
        g.row(Icons.NOTE, Ui.ACCENT, m.getString(R.string.all_songs), null, true) {
            m.push(ListPage(m, m.getString(R.string.all_songs), "/v1/me/library/songs?limit=100", null))
        }
        g.row(Icons.ALBUM, Ui.ACCENT, m.getString(R.string.lib_albums), null, true) {
            m.push(ListPage(m, m.getString(R.string.lib_albums), "/v1/me/library/albums?limit=100", null))
        }
        g.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.apple_for_you), null, true) {
            m.push(ListPage(m, m.getString(R.string.apple_for_you), "/v1/me/recommendations?limit=10", null))
        }
        c.addView(g, Widgets.MW)
        c.addView(Widgets.section(m, m.getString(R.string.apple_recent_played)))
        fill(p, p.slot(), "/v1/me/recent/played/tracks?limit=30", null, null)
    }

    /** A bottom-bar tab's page for the Apple source ([NavTabs]): songs, playlists or albums of the library. */
    @JvmStatic fun libraryPage(m: MainActivity, kind: String): android.widget.FrameLayout? = when (kind) {
        NavTabs.SONGS -> ListPage(m, m.getString(R.string.all_songs), "/v1/me/library/songs?limit=100", null)
        NavTabs.PLAYLISTS -> ListPage(m, m.getString(R.string.lib_playlists), "/v1/me/library/playlists?limit=100", null)
        NavTabs.ALBUMS -> ListPage(m, m.getString(R.string.lib_albums), "/v1/me/library/albums?limit=100", null)
        else -> null
    }

    /**
     * Loads [path] into [into] as rows. Songs play from the tapped one (as the [collection] when given: the whole
     * playlist / album in Apple's order); collections open their own page.
     */
    private fun fill(p: Page, into: LinearLayout, path: String, collection: JSONObject?, title: String?) {
        val m = p.main
        into.addView(Widgets.spinner(m, 120))
        AppleMusic.whenKitReady {
            AppleMusic.api(path) { o, err ->
                into.removeAllViews()
                if (o == null) {
                    into.addView(Widgets.caption(m, m.getString(if (err == "timeout") R.string.load_failed else R.string.apple_load_failed)))
                    return@api
                }
                var arr = o.optJSONArray("data")
                // recommendations: each one holds its albums / playlists
                if (path.contains("/recommendations") && arr != null) {
                    val flat = JSONArray()
                    for (i in 0 until arr.length()) {
                        val inner = arr.optJSONObject(i)?.optJSONObject("relationships")?.optJSONObject("contents")?.optJSONArray("data") ?: continue
                        for (k in 0 until inner.length()) flat.put(inner.opt(k))
                    }
                    arr = flat
                }
                rows(p, into, entries(arr), collection, title)
            }
        }
    }

    private fun rows(p: Page, into: LinearLayout, l: List<Entry>, collection: JSONObject?, title: String?) {
        val m = p.main
        if (l.isEmpty()) { into.addView(Widgets.caption(m, m.getString(R.string.empty))); return }
        val songs = l.mapNotNull { it.track }
        for (e in l) {
            val click: View.OnClickListener = View.OnClickListener {
                when {
                    e.track != null -> AppleMusic.play(songs, songs.indexOf(e.track), collection, collection?.optString("uri"), title)
                    e.kind == "station" -> AppleMusic.play(emptyList(), 0, JSONObject().put("kind", "station").put("id", e.item.id), null, e.item.title)
                    e.listPath != null -> m.push(ListPage(m, e.item.title, e.listPath,
                        JSONObject().put("kind", e.kind).put("id", e.item.id).put("uri", e.item.uri)))
                }
            }
            into.addView(Widgets.trackRow(m, e.item, 0, click, null), Widgets.MW)
        }
    }

    /** One list from the Apple Music API: a playlist's or album's songs, the library's playlists, … */
    private class ListPage(m: MainActivity, title: String?, private val path: String, private val collection: JSONObject?) :
        Page(m, title ?: "", true) {
        init {
            back = true
            headerIcons = IntArray(0)
        }

        override fun build() {
            if (blocked(this, content)) return
            fill(this, slot(), path, collection, title)
        }
    }

    /** Search results for the Apple source: songs, then albums and playlists. */
    @JvmStatic fun search(page: android.widget.FrameLayout, into: LinearLayout, q: String, stillWanted: () -> Boolean) {
        val p = page as Page
        val m = p.main
        if (blocked(p, into)) return
        into.addView(Widgets.spinner(m, 160))
        val path = "/v1/catalog/{{storefrontId}}/search?types=songs,albums,playlists&limit=20&term=" + android.net.Uri.encode(q)
        AppleMusic.api(path) { o, _ ->
            if (!stillWanted()) return@api
            into.removeAllViews()
            val res = o?.optJSONObject("results")
            if (res == null) { into.addView(Widgets.caption(m, m.getString(R.string.no_results))); return@api }
            val songs = entries(res.optJSONObject("songs")?.optJSONArray("data"))
            val albums = entries(res.optJSONObject("albums")?.optJSONArray("data"))
            val lists = entries(res.optJSONObject("playlists")?.optJSONArray("data"))
            if (songs.isEmpty() && albums.isEmpty() && lists.isEmpty()) { into.addView(Widgets.caption(m, m.getString(R.string.no_results))); return@api }
            if (songs.isNotEmpty()) { into.addView(Widgets.section(m, m.getString(R.string.songs))); rows(p, into, songs, null, null) }
            if (albums.isNotEmpty()) { into.addView(Widgets.section(m, m.getString(R.string.lib_albums))); rows(p, into, albums, null, null) }
            if (lists.isNotEmpty()) { into.addView(Widgets.section(m, m.getString(R.string.lib_playlists))); rows(p, into, lists, null, null) }
        }
    }
}
