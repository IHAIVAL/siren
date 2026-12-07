package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.apple.AppleMusic
import com.oneuibook.siren.next.apple.ApplePlayback
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Apple Music's pages (0.20.0 ApplePages, PORT_PLAN P6): the sign-in card, home (the library's rows, then recently
 * played), a list from the Apple Music API (a playlist's or album's songs, the library's playlists…), and search.
 * Built from Next's parts in their own style. Shown in place of Spotify's pages while the source is
 * [Source.APPLE]; the page ([AppleMusic]) starts when one of them is shown.
 */
object ApplePages {
    /** [Route.Listing] kinds of Apple's lists: "apple:" + collection kind + ":" + its id + "|" + the API path. */
    const val KIND = "apple:"

    private const val SONGS = "/v1/me/library/songs?limit=100"
    private const val PLAYLISTS = "/v1/me/library/playlists?limit=100"
    private const val ALBUMS = "/v1/me/library/albums?limit=100"

    /** A row's thing: a song ([track] set) or a collection to open (kind "playlist" / "album" / "station"). */
    class Entry(val item: BrowseItem, val track: Track?, val kind: String?, val listPath: String?)

    /** Apple resource → row (old entry). Songs play; playlists and albums open their songs; stations play at once. */
    fun entry(o: JSONObject?): Entry? {
        if (o == null) return null
        val a = o.optJSONObject("attributes") ?: return null
        val id = o.optString("id")
        val type = o.optString("type")
        val it = BrowseItem(type, id, "apple:$type:$id", a.optString("name"), a.optString("artistName", a.optString("curatorName", "")),
            ApplePlayback.art(a, 160), ApplePlayback.art(a, 600), durationMs = a.optLong("durationInMillis", 0), albumName = a.optString("albumName"))
        val t = ApplePlayback.track(o)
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

    fun entries(arr: JSONArray?): List<Entry> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { entry(arr.optJSONObject(it)) }
    }

    /** The rows of an API answer; recommendations hold their albums / playlists one level down (old fill). */
    fun rowsOf(path: String, o: JSONObject): List<Entry> {
        var arr = o.optJSONArray("data")
        if (path.contains("/recommendations") && arr != null) {
            val flat = JSONArray()
            for (i in 0 until arr.length()) {
                val inner = arr.optJSONObject(i)?.optJSONObject("relationships")?.optJSONObject("contents")?.optJSONArray("data") ?: continue
                for (k in 0 until inner.length()) flat.put(inner.opt(k))
            }
            arr = flat
        }
        return entries(arr)
    }

    /** A list's route kind: what to play as a whole ([coll] kind and id, "-" for none) and the path to read. */
    fun kind(path: String, coll: ApplePlayback.Collection? = null): String = KIND + (coll?.kind ?: "-") + ":" + (coll?.id ?: "-") + "|" + path

    /** [kind]'s path and collection. */
    fun parse(kind: String): Pair<String, ApplePlayback.Collection?> {
        val body = kind.removePrefix(KIND)
        val head = body.substringBefore('|')
        val path = body.substringAfter('|')
        val k = head.substringBefore(':')
        val id = head.substringAfter(':')
        return path to (if (k == "-" || id == "-") null else ApplePlayback.Collection(k, id))
    }

    /** The first page a tab has in this source; null: the tab is the same for every source. */
    fun root(tab: Tab): String? = when (tab) {
        Tab.HOME, Tab.LIBRARY -> "home"
        Tab.SONGS -> SONGS
        Tab.PLAYLISTS -> PLAYLISTS
        Tab.ALBUMS -> ALBUMS
        else -> null
    }

    @Composable
    fun Root(m: BrowseModel, a: BrowseActions, tab: Tab, padding: PaddingValues) {
        when (val r = root(tab)) {
            null -> {}
            "home" -> Home(m, a, padding, if (tab == Tab.LIBRARY) R.string.tab_library else R.string.tab_home)
            else -> Listing(m, a, Route.Listing(stringResource(when (r) { PLAYLISTS -> R.string.lib_playlists; ALBUMS -> R.string.lib_albums; else -> R.string.all_songs }),
                kind(r)), padding, root = true)
        }
    }

    /** Home and the library tab (old home): the library's rows, then recently played songs. */
    @Composable
    private fun Home(m: BrowseModel, a: BrowseActions, padding: PaddingValues, title: Int) {
        val st by AppleMusic.status.collectAsState()
        LaunchedEffect(Unit) { a.startApple() }
        val ctx = LocalContext.current
        fun open(t: Int, path: String) = m.open(Route.Listing(ctx.getString(t), kind(path)))
        val recent = rememberApi("/v1/me/recent/played/tracks?limit=30", st.ready)
        PageFrame(stringResource(title), padding, avatar = { AccountButton(m) }) {
            if (blocked(st, a)) return@PageFrame
            item(key = "rows") {
                Group(null) {
                    GroupRow(stringResource(R.string.lib_playlists), BIcon.QUEUE, onClick = { open(R.string.lib_playlists, PLAYLISTS) })
                    GroupRow(stringResource(R.string.apple_recent_added), BIcon.CLOCK, onClick = { open(R.string.apple_recent_added, "/v1/me/library/recently-added?limit=10") })
                    GroupRow(stringResource(R.string.all_songs), BIcon.NOTE, onClick = { open(R.string.all_songs, SONGS) })
                    GroupRow(stringResource(R.string.lib_albums), BIcon.ALBUM, onClick = { open(R.string.lib_albums, ALBUMS) })
                    GroupRow(stringResource(R.string.apple_for_you), BIcon.WAVE, onClick = { open(R.string.apple_for_you, "/v1/me/recommendations?limit=10") })
                }
            }
            item(key = "recentHead") { SectionTitle(stringResource(R.string.apple_recent_played)) }
            rows(m, a, "recent", "/v1/me/recent/played/tracks", recent, null, null)
        }
    }

    /** One list from the Apple Music API (old ListPage): a playlist's or album's songs, the library's playlists, … */
    @Composable
    fun Listing(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues, root: Boolean) {
        val st by AppleMusic.status.collectAsState()
        LaunchedEffect(Unit) { a.startApple() }
        val (path, coll) = parse(r.kind)
        val got = rememberApi(path, st.ready)
        PageFrame(r.title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
            if (blocked(st, a)) return@PageFrame
            rows(m, a, "list", path, got, coll, r.title)
        }
    }

    /** Search results for the Apple source (old search): songs, then albums and playlists. */
    @Composable
    fun SearchResults(m: BrowseModel, a: BrowseActions, q: String) {
        val st by AppleMusic.status.collectAsState()
        LaunchedEffect(Unit) { a.startApple() }
        val got = rememberApi("/v1/catalog/{{storefrontId}}/search?types=songs,albums,playlists&limit=20&term=" + java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20"), st.ready)
        Column {
            when {
                blockedText(st) != null -> Caption(stringResource(blockedText(st)!!))
                got == null -> Spinner(160)
                else -> {
                    val res = got.value?.optJSONObject("results")
                    val songs = entries(res?.optJSONObject("songs")?.optJSONArray("data"))
                    val albums = entries(res?.optJSONObject("albums")?.optJSONArray("data"))
                    val lists = entries(res?.optJSONObject("playlists")?.optJSONArray("data"))
                    if (songs.isEmpty() && albums.isEmpty() && lists.isEmpty()) Caption(stringResource(R.string.no_results))
                    if (songs.isNotEmpty()) { SectionTitle(stringResource(R.string.songs)); songs.forEach { Row(m, a, it, songs, null, null) } }
                    if (albums.isNotEmpty()) { SectionTitle(stringResource(R.string.lib_albums)); albums.forEach { Row(m, a, it, albums, null, null) } }
                    if (lists.isNotEmpty()) { SectionTitle(stringResource(R.string.lib_playlists)); lists.forEach { Row(m, a, it, lists, null, null) } }
                }
            }
        }
    }

    /** An answer of the API: [value] null with [err] when it failed. */
    class Answer(val value: JSONObject?, val err: String?)

    /** [path] read once the page is [ready] (signed in); null while loading. */
    @Composable
    private fun rememberApi(path: String, ready: Boolean): Answer? {
        val s by produceState<Answer?>(null, path, ready) {
            if (!ready) return@produceState
            value = suspendCancellableCoroutine { c -> AppleMusic.api(path) { o, err -> if (c.isActive) c.resume(Answer(o, err)) } }
        }
        return s
    }

    private fun LazyListScope.rows(m: BrowseModel, a: BrowseActions, key: String, path: String, got: Answer?, coll: ApplePlayback.Collection?, title: String?) {
        if (got == null) { item(key = "$key:wait") { Spinner(120) }; return }
        val o = got.value
        if (o == null) {
            item(key = "$key:failed") { Caption(stringResource(if (got.err == "timeout") R.string.load_failed else R.string.apple_load_failed)) }
            return
        }
        val l = rowsOf(path, o)
        if (l.isEmpty()) { item(key = "$key:empty") { Caption(stringResource(R.string.empty)) }; return }
        itemsIndexed(l, key = { i, it -> "$key:$i:${it.item.uri}" }) { _, e -> Row(m, a, e, l, coll, title) }
    }

    /** A row: a song plays from itself in the list (as the [coll] when given: the whole playlist / album in Apple's order). */
    @Composable
    private fun Row(m: BrowseModel, a: BrowseActions, e: Entry, l: List<Entry>, coll: ApplePlayback.Collection?, title: String?) {
        val songs = l.mapNotNull { it.track }
        when {
            e.track != null -> TrackRow(e.item, false, {
                a.playApple(songs, songs.indexOf(e.track), coll, contextOf(coll, title, songs))
            })
            else -> EntityRow(e.item, round = false) {
                when {
                    e.kind == "station" -> a.playApple(emptyList(), 0, ApplePlayback.Collection("station", e.item.id), PlayContext(ContextKind.NONE, e.item.title))
                    e.listPath != null -> m.open(Route.Listing(e.item.title, kind(e.listPath, ApplePlayback.Collection(e.kind!!, e.item.id))))
                }
            }
        }
    }

    /** What the player says the songs play from: the album or playlist, or a plain list. */
    fun contextOf(coll: ApplePlayback.Collection?, title: String?, songs: List<Track>): PlayContext = when (coll?.kind) {
        "album" -> PlayContext(ContextKind.ALBUM, title ?: "", songs.firstOrNull()?.artUrl, "apple:album:${coll.id}", songs.size)
        "playlist" -> PlayContext(ContextKind.PLAYLIST, title ?: "", null, "apple:playlist:${coll.id}", songs.size)
        else -> PlayContext(ContextKind.NONE, title ?: "", count = songs.size)
    }

    /** What a page says instead of music while Apple can't show any yet; null: it can. */
    fun blockedText(st: AppleMusic.Status): Int? = when {
        st.problem != null && !st.kit -> R.string.apple_load_failed
        !st.kit -> R.string.apple_loading
        !st.auth && st.restoring -> R.string.apple_restoring
        !st.auth -> R.string.apple_signin_prompt
        else -> null
    }

    /** Fills the page with a message when Apple can't show music yet (old blocked); true if it did. */
    private fun LazyListScope.blocked(st: AppleMusic.Status, a: BrowseActions): Boolean {
        when {
            st.problem != null && !st.kit -> item(key = "apple_failed") {
                MessageCard(BIcon.SOURCE_APPLE, stringResource(R.string.apple_load_failed), stringResource(R.string.apple_signin)) { a.signIn(Source.APPLE) }
            }
            !st.kit -> item(key = "apple_wait") { Column { Caption(stringResource(R.string.apple_loading)); Spinner(160) } }
            !st.auth && st.restoring -> item(key = "apple_restore") { Column { Caption(stringResource(R.string.apple_restoring)); Spinner(160) } }
            !st.auth -> item(key = "apple_signin") {
                Column {
                    MessageCard(BIcon.SOURCE_APPLE, stringResource(R.string.apple_signin_prompt), stringResource(R.string.apple_signin)) { a.signIn(Source.APPLE) }
                    Caption(stringResource(R.string.apple_note))
                }
            }
            else -> return false
        }
        return true
    }
}
