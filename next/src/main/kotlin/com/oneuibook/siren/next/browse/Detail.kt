package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyBrowse

/** The songs of an album, playlist, show or audiobook (old DetailPage loaders). */
object DetailLoad {
    fun isAlbum(it: BrowseItem) = it.type == "album" || it.uri.startsWith("spotify:album:")
    fun isShow(it: BrowseItem) = it.type == "show" || it.type == "audiobook"

    fun tracks(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> = when {
        isAlbum(it) -> album(s, it)
        isShow(it) -> Items.of(s.page(if (it.type == "audiobook") "/audiobooks/${it.id}/chapters?limit=50" else "/shows/${it.id}/episodes?limit=50"))
        else -> playlist(s, it)
    }

    /** An album's songs carry no pictures or album: they get the album's (so rows, the player and the ✓ have them). */
    fun album(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        val o = s.get("/albums/${it.id}")
        val first = Items.of((o.optJSONObject("tracks") ?: o.optJSONObject("items"))?.optJSONArray("items"))
        val all = if (first.isEmpty()) Items.of(s.page("/albums/${it.id}/tracks?limit=50")) else first
        val img = Items.image(o, 300) ?: it.image
        return all.map { t -> t.copy(image = t.image ?: img, albumUri = t.albumUri.ifEmpty { it.uri }, albumName = t.albumName.ifEmpty { o.optString("name") }) }
    }

    /** Mine, or one I edit with others; unknown (no saved profile) counts as readable. */
    fun readable(s: SpotifyBrowse, o: org.json.JSONObject): Boolean {
        if (o.optBoolean("collaborative")) return true
        val owner = o.optJSONObject("owner")?.optString("id").orEmpty()
        val me = runCatching { s.fromSaved { s.get("/me") }.optString("id") }.getOrNull().orEmpty()
        return owner.isEmpty() || me.isEmpty() || owner == me
    }

    /** "items" since 2026 ("tracks" before); the playlist's own page of entries when the object has none. */
    fun playlist(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        val o = runCatching { s.get("/playlists/${it.id}") }.getOrNull()
        val a = (o?.optJSONObject("items") ?: o?.optJSONObject("tracks"))?.optJSONArray("items")
        // (0.0.14 b63, "Your Top Songs 2026" "아직 아무것도 없어요": an empty first page of a playlist that says it has
        // songs, or of one that is not mine, is read again below, not shown as an empty playlist)
        val total = (o?.optJSONObject("items") ?: o?.optJSONObject("tracks"))?.optInt("total", -1) ?: -1
        if (a != null && (a.length() > 0 || (total == 0 && readable(s, o!!)))) return Items.of(a)
        // (API diet A11, Feb 2026 development mode: a playlist's songs are read only for playlists I made or edit with
        // others; someone else's is not asked of the developer API at all (old Spotify's 0-call filter). Spotify's web
        // player reads them (PORT_PLAN P6); when it cannot, the page says so.)
        if (o != null && !readable(s, o)) {
            val web = s.web("/playlists/${it.id}/items?limit=50", true)?.optJSONArray("items")
            if (web != null && web.length() > 0) return Items.of(web)
            throw ApiError(403, "someone else's playlist", "not_own_playlist")
        }
        // (Feb 2026: at most 50 per page on /playlists/{id}/items)
        val id = it.id
        // (b63 self test: Spotify's own mixes, "Your Top Songs 2026", are refused by the developer API and come back empty
        // from a web player not signed in: said so, with the web player's sign-in, never shown as an empty playlist)
        return runCatching { Items.of(s.page("/playlists/$id/items?limit=50")) }.recoverCatching { Items.of(s.page("/playlists/$id/tracks?limit=50")) }
            .getOrElse { e ->
                if (o == null && e is ApiError && e.code in setOf(403, 404)) throw ApiError(403, "Spotify's own playlist", "not_own_playlist")
                throw e
            }
    }
}

/** Album / playlist / show page: cover, title, its line in the accent, play and shuffle, the songs, count and length. */
@Composable
fun DetailPage(m: BrowseModel, a: BrowseActions, item: BrowseItem, padding: PaddingValues) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val liked by m.checks.collectAsState()
    var attempt by remember { mutableStateOf(0) }
    val got = rememberLoaded(m.spotify, item.uri to attempt) { DetailLoad.tracks(m.spotify, item) }
    val tracks = (got as? Loaded.Ok)?.value.orEmpty()
    if (tracks.isNotEmpty()) LaunchedEffect(tracks) { m.liked.check(tracks.filter { it.isTrack }.map { it.id }) }
    fun play(i: Int, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val uris = tracks.map { it.uri }
        if (shuffle) a.playUris(uris.shuffled(), 0) else a.playContext(item.uri, uris.getOrNull(i), uris, i)
    }
    var pageMenu by remember { mutableStateOf(false) }
    // (b83 item 7, user 12-12 "움직이는 커버 여기서도 보여야하는데": Apple Music's moving cover of the same album, matched by
    // the artist and the album's name both the same)
    val app = ctx.applicationContext as? com.oneuibook.siren.next.SirenApp
    val albumArtist = item.artistName.ifEmpty { tracks.firstOrNull()?.artistName.orEmpty() }
    if (app != null && DetailLoad.isAlbum(item) && albumArtist.isNotEmpty()) LaunchedEffect(item.uri, albumArtist) { app.followAlbumPage(item.uri, albumArtist, item.title, true) }
    val motionPages = app?.let { a0 -> if (DetailLoad.isAlbum(item)) a0.motion.pages.collectAsState().value else null }
    val motionClip = motionPages?.get(com.oneuibook.siren.next.art.MotionStore.pageKey(item.uri))
    val notesPages = app?.let { a0 -> if (DetailLoad.isAlbum(item)) a0.notes.ready.collectAsState().value else null }
    val albumNotes = notesPages?.get(com.oneuibook.siren.next.art.MotionStore.pageKey(item.uri))
    var notesOpen by remember { mutableStateOf(false) }
    PageFrame(item.title, padding, onBack = { m.back() }) {
        item(key = "head") {
            BoxWithConstraints(Modifier.fillMaxWidth().splitWidth(LocalSplitMove.current)) {
                val s = min(250.dp, maxWidth - 120.dp)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    // (b83 item 7, user 12-12 Mercury: an album opened from where no picture came along showed the grey
                    // note; its songs carry the album's picture once loaded)
                    Box(Modifier.padding(top = 8.dp).size(s)) {
                        Art(item.bigImage ?: item.image ?: tracks.firstNotNullOfOrNull { it.image }.takeIf { item.type == "album" }, Modifier.matchParentSize().shadow(10.dp, RoundedCornerShape(12.dp)),
                            RoundedCornerShape(12.dp), px = 640)
                        // (b83 item 7: the album's square moving cover in the cover's place, as on the player)
                        motionClip?.let { AlbumMotion.Layer(it, Modifier.matchParentSize().clip(RoundedCornerShape(12.dp))) }
                    }
                    BasicText(item.title, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp),
                        style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = look.text, textAlign = TextAlign.Center), maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    BasicText(item.subtitle, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp),
                        style = TextStyle(fontSize = 18.sp, color = look.accent, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)) {
                        PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) { play(0) }
                        Spacer(Modifier.width(12.dp))
                        PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) { play(0, true) }
                        // (old DetailPage menu's "공용 플레이리스트에 모두 추가", PORT_PLAN 3.2: the page's songs into a shared playlist)
                        if (m.playlists != null && tracks.any { it.isTrack } && !DetailLoad.isShow(item)) {
                            Spacer(Modifier.width(4.dp))
                            Icon(BIcon.MORE, look.text2, Modifier.size(48.dp).pressable(Press.ICON, { pageMenu = true }), size = 18f)
                        }
                    }
                    // (b83 item 8: Apple Music's editor's notes, two lines and "더 보기" for the whole, as in Apple's album page)
                    albumNotes?.let { n -> AlbumNotesView.Lines(n) { notesOpen = true } }
                }
            }
        }
        when (got) {
            Loaded.Loading -> item { Spinner(140) }
            is Loaded.Failed -> item {
                // (API diet A6: Spotify's wait says how long and asks again itself; anything else can be tried again)
                LoadFailed(got) { attempt++ }
            }
            is Loaded.Ok -> {
                if (tracks.isEmpty()) item { Caption(ctx.getString(R.string.empty)) }
                val numbered = DetailLoad.isAlbum(item) || item.type == "audiobook"
                itemsIndexed(tracks, key = { i, t -> "$i:${t.uri}" }) { i, t -> TrackRow(t, t.id in liked, { play(i) }, if (numbered) i + 1 else 0) }
                if (tracks.isNotEmpty()) item {
                    val mins = tracks.sumOf { it.durationMs } / 60000
                    Caption(ctx.getString(if (DetailLoad.isShow(item)) R.string.n_episodes else R.string.n_tracks, tracks.size) + " · " + ctx.getString(R.string.n_minutes, mins))
                }
            }
        }
    }
    if (notesOpen && albumNotes != null) AlbumNotesView.Whole(m, item.uri, item.title, item.image, albumNotes) { notesOpen = false }
    if (pageMenu) OverBars(m, "detail_menu") { Sheet(key = "detail_menu:" + item.uri, title = item.title, subtitle = item.subtitle, art = item.image, onClose = { pageMenu = false }) { dismiss ->
        SheetRow(stringResource(R.string.upl_add_all), BIcon.LIST) {
            dismiss()
            val album = DetailLoad.isAlbum(item)
            // (an album's songs come without the album's picture and name)
            val songs = tracks.filter { it.isTrack }.map { t ->
                t.copy(image = t.image ?: item.image, albumName = t.albumName.ifEmpty { if (album) item.title else "" },
                    albumUri = t.albumUri.ifEmpty { if (album) item.uri else "" })
            }
            m.menu.sharing = SharePick(songs, item.title, item.image)
        }
    } }
}
