package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ui.MenuEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.oneuibook.siren.next.layout.SidePage
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyBrowse

/** The songs of an album, playlist, show or audiobook (old DetailPage loaders). */
object DetailLoad {
    fun isAlbum(it: BrowseItem) = it.type == "album" || it.uri.startsWith("spotify:album:")
    fun isShow(it: BrowseItem) = it.type == "show" || it.type == "audiobook"

    /** The picture over its page: its own, the largest there is, or the first of [songs] that has one. */
    fun cover(it: BrowseItem, songs: List<BrowseItem>): String? = it.bigImage ?: it.image
        ?: songs.firstOrNull { s -> s.image != null }?.let { s -> YtmPages.bigThumb(s.image!!).takeIf { _ -> ItemMenu.isYtmSong(s) } ?: s.bigImage ?: s.image }

    /** All of them, or throws. */
    fun tracks(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> = first(s, it).all().songs

    /** The first page of them. */
    fun first(s: SpotifyBrowse, it: BrowseItem): SongPart = when {
        isAlbum(it) -> albumFirst(s, it)
        isShow(it) -> (if (it.type == "audiobook") "/audiobooks/${it.id}/chapters" else "/shows/${it.id}/episodes").let { at -> SongPart.of(s.get("$at?limit=50"), at, s::get) }
        else -> playlist(s, it)
    }

    fun album(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> = albumFirst(s, it).all().songs

    /** An album's songs carry no pictures or album: they get the album's (so rows, the player and the ✓ have them). */
    private fun albumFirst(s: SpotifyBrowse, it: BrowseItem): SongPart {
        val o = s.get("/albums/${it.id}")
        val at = "/albums/${it.id}/tracks"
        val first = (o.optJSONObject("tracks") ?: o.optJSONObject("items"))?.takeIf { l -> Items.of(l.optJSONArray("items")).isNotEmpty() } ?: s.get("$at?limit=50")
        val img = Items.image(o, 300) ?: it.image
        // (b83 album page: the year and genre line under the names reads them from the songs)
        val genres = o.optJSONArray("genres")?.let { g -> (0 until g.length()).mapNotNull { g.optString(it).ifEmpty { null } } }.orEmpty()
        return SongPart.of(first, at, s::get, Items.byArtists(o)) { t -> t.copy(image = t.image ?: img, albumUri = t.albumUri.ifEmpty { it.uri }, albumName = t.albumName.ifEmpty { o.optString("name") },
            releaseDate = t.releaseDate.ifEmpty { o.optString("release_date") }, genres = t.genres.ifEmpty { genres }) }
    }

    /** Mine, or one I edit with others; unknown (no saved profile) counts as readable. */
    fun readable(s: SpotifyBrowse, o: org.json.JSONObject): Boolean {
        if (o.optBoolean("collaborative")) return true
        val owner = o.optJSONObject("owner")?.optString("id").orEmpty()
        val me = runCatching { s.fromSaved { s.get("/me") }.optString("id") }.getOrNull().orEmpty()
        return owner.isEmpty() || me.isEmpty() || owner == me
    }

    /** Surely mine, or one I edit with others: its songs can be put elsewhere and taken out. */
    private fun mine(s: SpotifyBrowse, o: org.json.JSONObject): Boolean =
        o.optBoolean("collaborative") || o.optJSONObject("owner")?.optString("id").orEmpty().let { owner -> owner.isNotEmpty() && owner == runCatching { s.fromSaved { s.get("/me") }.optString("id") }.getOrNull() }

    fun playlist(s: SpotifyBrowse, it: BrowseItem): SongPart {
        val o = runCatching { s.get("/playlists/${it.id}") }.getOrNull()
        return songs(s, it, o).apply { mine = o != null && mine(s, o) }
    }

    /** "items" since 2026 ("tracks" before); the playlist's own page of entries when the object [o] has none. */
    private fun songs(s: SpotifyBrowse, it: BrowseItem, o: org.json.JSONObject?): SongPart {
        val at = "/playlists/${it.id}/items"
        val list = o?.optJSONObject("items") ?: o?.optJSONObject("tracks")
        val a = list?.optJSONArray("items")
        // (the pages after the first are asked of whom the first one is, see A11 below)
        fun web(p: String) = s.web(p, true) ?: throw ApiError(0, "no answer")
        // (0.0.14 b63, "Your Top Songs 2026" "아직 아무것도 없어요": an empty first page of a playlist that says it has
        // songs, or of one that is not mine, is read again below, not shown as an empty playlist)
        val total = list?.optInt("total", -1) ?: -1
        if (a != null && (a.length() > 0 || (total == 0 && readable(s, o!!)))) return SongPart.of(list, at, if (readable(s, o!!)) s::get else { p -> s.web(p, true) ?: s.get(p) })
        // (API diet A11, Feb 2026 development mode: a playlist's songs are read only for playlists I made or edit with
        // others; someone else's is not asked of the developer API at all (old Spotify's 0-call filter). Spotify's web
        // player reads them (PORT_PLAN P6); when it cannot, the page says so.)
        if (o != null && !readable(s, o)) {
            val web = s.web("$at?limit=50", true)
            if ((web?.optJSONArray("items")?.length() ?: 0) > 0) return SongPart.of(web, at, ::web)
            throw ApiError(403, "someone else's playlist", "not_own_playlist")
        }
        // (Feb 2026: at most 50 per page on /playlists/{id}/items)
        val id = it.id
        // (b63 self test: Spotify's own mixes, "Your Top Songs 2026", are refused by the developer API and come back empty
        // from a web player not signed in: said so, with the web player's sign-in, never shown as an empty playlist)
        return runCatching { SongPart.of(s.get("$at?limit=50"), at, s::get) }.recoverCatching { SongPart.of(s.get("/playlists/$id/tracks?limit=50"), at, s::get) }
            .getOrElse { e ->
                if (o == null && e is ApiError && e.code in setOf(403, 404)) throw ApiError(403, "Spotify's own playlist", "not_own_playlist")
                throw e
            }
    }
}

/** Album / playlist / show page: cover, title, its line in the accent, play and shuffle, the songs, count and length. */
@Composable
fun DetailPage(m: BrowseModel, a: BrowseActions, opened: BrowseItem, padding: PaddingValues) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val liked by m.checks.collectAsState()
    var attempt by remember { mutableStateOf(0) }
    // (YTM mode, docs/YTM_MODE.md: a YouTube Music album or playlist is this same page, read from YouTube Music; its
    // header fills in what the card that opened it didn't have)
    val ytm = com.oneuibook.siren.next.ytm.Ytm.isYtm(opened)
    val ytmPage = if (ytm) rememberYtmPage(opened, attempt) else null
    // (Spotify's are read a page at a time: [list] has what came after the first one)
    val first = if (ytm) null else rememberLoaded(m.spotify, opened.uri to attempt) { DetailLoad.first(m.spotify, opened) }
    val list = remember(opened.uri) { SongList(m) }
    androidx.compose.runtime.SideEffect { list.first = (first as? Loaded.Ok)?.value }
    val part = (first as? Loaded.Ok)?.value?.let(list::from)
    val table = tabled()
    // (the user's own playlist on Spotify can be edited, [SpotifyEdit]; while it is, and until it was read anew, the page is as the user has it)
    val read = (first as? Loaded.Ok)?.value
    val mine = read?.mine == true
    val own = if (ytm) null else m.spotifyEdits.of(opened.uri, read?.readAt)
    val got = ytmPage?.map { it.songs } ?: own?.let { Loaded.Ok(it.items, true) } ?: first!!.map { list.from(it).songs }
    val whole = if (ytm) (ytmPage as? Loaded.Ok)?.value?.whole != false else own != null || part?.whole != false
    // (what stands under the songs that are here while there are more)
    val goesOn: (@Composable (@Composable () -> Unit) -> Unit)? = if (whole) null else if (part != null) ({ stand -> SongsGoOn(list, part, stand) })
        else ({ LoadFailed(Loaded.Failed(0, "")) { attempt++ } })
    fun all(use: (List<BrowseItem>) -> Unit) { if (own != null) use(own.items) else if (!ytm) list.all(use) else if (whole) use((ytmPage as? Loaded.Ok)?.value?.songs.orEmpty()) else { m.menu.say(R.string.load_failed); attempt++ } }
    val item = (ytmPage as? Loaded.Ok)?.value?.head ?: opened
    val ytmAbout = (ytmPage as? Loaded.Ok)?.value?.about.orEmpty()
    val tracks = (got as? Loaded.Ok)?.value.orEmpty()
    if (tracks.isNotEmpty() && !ytm) PageEffect(tracks) { m.liked.check(tracks.filter { it.isTrack }.map { it.id }) }
    val asked = remember(opened.uri) { intArrayOf(0) }
    // ([order]: a table's own order of them, or only what was found in it)
    fun play(i: Int, shuffle: Boolean = false, order: List<Int>? = null, of: List<BrowseItem> = tracks) {
        if (of.isEmpty()) return
        val mine = ++asked[0]
        // (a shuffle is of all the songs, those not read yet too; not once another play was asked for while they were read)
        if (shuffle && order == null && !whole) { all { if (asked[0] == mine) play(0, true, it.indices.toList(), it) }; return }
        @Suppress("NAME_SHADOWING") val tracks = order?.map { of[it] } ?: of
        if (ytm) {
            // (the page's songs from YouTube Music's stream, the rest of the page as the queue)
            val songs = tracks.map { com.oneuibook.siren.next.ytm.Ytm.ytmItem(it) }
            if (shuffle) a.playYtm(songs.shuffled(), 0, item.uri, item.title) else a.playYtm(songs, i, item.uri, item.title)
            return
        }
        val uris = tracks.map { it.uri }
        if (shuffle) a.playUris(SongPart.shuffled(tracks), 0) else if (order != null) a.playUris(uris, i) else a.playContext(item.uri, uris.getOrNull(i), uris, i)
    }
    var pageMenu by remember { mutableStateOf(false) }
    // (b83 item 7, user 12-12 "움직이는 커버 여기서도 보여야하는데": Apple Music's moving cover of the same album, matched by
    // the artist and the album's name both the same)
    val app = ctx.applicationContext as? com.oneuibook.siren.next.SirenApp
    val albumArtist = item.artistName.ifEmpty { tracks.firstOrNull()?.artistName.orEmpty() }
    // (that one is the first artist's name, which covers and notes are found by; shown are all of them)
    val by = remember(item, tracks, part?.by) { ByLine.album(item, tracks, part?.by.orEmpty()) }
    val isAlbum = DetailLoad.isAlbum(item) || item.type == com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM
    if (app != null && isAlbum && albumArtist.isNotEmpty()) PageEffect(item.uri, albumArtist) { app.followAlbumPage(item.uri, albumArtist, item.title, true) }
    val motionPages = app?.let { a0 -> if (isAlbum) a0.motion.pages.collectAsState().value else null }
    // (3.2.0 C4: the user's own square moving cover of this album before Apple's, user card 12-19 19:21 KST "내 영상 먼저")
    val myChanges = app?.myMotion?.changes?.collectAsState()?.value
    val myClip = remember(myChanges, item.uri, albumArtist) { if (isAlbum) app?.myMotion?.albumClip(albumArtist, item.title)?.takeIf { it.onCover } else null }
    val motionClip = myClip ?: motionPages?.get(com.oneuibook.siren.next.art.MotionStore.pageKey(item.uri))
    val notesPages = app?.let { a0 -> if (isAlbum) a0.notes.ready.collectAsState().value else null }
    // (Apple Music's words of the album; a YouTube Music album without them has its own page's, UNIFIED_GAPS_PLAN 2.4)
    val albumNotes = notesPages?.get(com.oneuibook.siren.next.art.MotionStore.pageKey(item.uri))
        ?: ytmAbout.takeIf { it.isNotEmpty() }?.let { t -> remember(t) { com.oneuibook.siren.next.art.AppleMotion.Notes("", t, "") } }
    var notesOpen by remember { mutableStateOf(false) }
    // (2.10.2, user 12-14 "플러스 눌렀을때 스포티에 좋아요 넣는건 어디가고": a Spotify album's ＋ likes it on Spotify too, as
    // the plateau's ＋ does for a song; null: not known yet)
    val spotifyAlbum = DetailLoad.isAlbum(item) && !ytm && item.uri.startsWith("spotify:album:")
    var albumLiked by remember(item.uri) { mutableStateOf<Boolean?>(null) }
    val likeScope = androidx.compose.runtime.rememberCoroutineScope()
    if (spotifyAlbum && pageMenu && albumLiked == null) PageEffect(item.uri) {
        albumLiked = withContext(Dispatchers.IO) { runCatching { SavedLists.albumSaved(m.spotify, item.id) }.getOrDefault(false) }
    }
    val sharable = m.playlists != null && tracks.any { it.isTrack || ItemMenu.isYtmSong(it) }
    // (docs/UNIFIED_MODE_PLAN.md §4.4: a service's playlist copied into one of the app's own, whatever plays its songs)
    val bringable = m.playlists != null && !isAlbum && !DetailLoad.isShow(item) && tracks.any { com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(it) != null }
    val ytmHere = (ytmPage as? Loaded.Ok)?.value?.takeIf { isAlbum }
    // (a YouTube Music page without songs says why)
    val empty: @Composable () -> Unit = { YtmNothingCard((ytmPage as? Loaded.Ok)?.value?.let { YtmNothing.ofList(it, ytmLost()) } ?: YtmNothing.EMPTY, m, a) { attempt++ } }
    fun like(was: Boolean) {
        albumLiked = !was
        likeScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { m.spotify.change(if (was) "DELETE" else "PUT", "/me/library?uris=" + com.oneuibook.siren.next.spotify.SpotifyBrowse.enc(item.uri)) }.isSuccess
            }
            if (!ok) { albumLiked = was; m.menu.say(R.string.action_failed) }
        }
    }
    // (an album's songs come without the album's picture and name)
    fun addAll() = all { l ->
        val album = DetailLoad.isAlbum(item)
        val songs = l.filter { it.isTrack || ItemMenu.isYtmSong(it) }.map { t ->
            t.copy(image = t.image ?: item.image, albumName = t.albumName.ifEmpty { if (album) item.title else "" },
                albumUri = t.albumUri.ifEmpty { if (album) item.uri else "" })
        }
        m.menu.sharing = SharePick(songs, item.title, item.image)
    }
    // (an album has a page or two more at most, and is told from others by all of its songs: read at once)
    if (isAlbum && part != null && !part.whole) SongsNear(list, part)
    if (table) {
        // (what the last answers of Spotify say of it, if they do: a page opened asks nothing more for its ♡)
        if (spotifyAlbum) PageEffect(item.uri) {
            withContext(Dispatchers.IO) { runCatching { m.spotify.fromSaved { SavedLists.albumSaved(m.spotify, item.id) } }.getOrNull() }?.let { if (albumLiked == null) albumLiked = it }
        }
        val save = ytmHere?.let { ytmAlbumSave(m, opened, it) }
        val plays = { order: List<Int>?, i: Int? -> play(i ?: 0, false, order) }
        val mixes = { order: List<Int>? -> play(0, true, order) }
        // (the user's own playlist: its rows are drawn to another place, Delete takes them out, as in the app's own)
        val ours = if (mine || own != null) own?.songs ?: remember(tracks) { PlaylistNow.songs(tracks) } else null
        DetailTable(m, a, item, padding, got, tracks, liked, isAlbum, albumArtist, by, motionClip, albumNotes, { notesOpen = true },
            if (ours != null) m.spotifyEdits.does(ctx, opened, read?.readAt, ours, whole, plays, mixes) else TableDoes(plays, mixes),
            buildList {
                if (spotifyAlbum) add(albumLiked.let { was -> HeadButton(if (was == true) BIcon.HEART_FILL else BIcon.HEART, stringResource(if (was == true) R.string.album_unlike else R.string.album_like), TAG_DESK_LIKE, was == true) { like(was == true) } })
                else if (save != null) add(HeadButton(if (save.first) BIcon.HEART_FILL else BIcon.HEART, stringResource(if (save.first) R.string.ytm_album_unsave else R.string.ytm_album_save), TAG_DESK_LIKE, save.first, save.second))
                if (sharable && !DetailLoad.isShow(item)) add(HeadButton(BIcon.PLUS, stringResource(R.string.upl_add_all), TAG_ALBUM_ADD) { addAll() })
                add(HeadButton(BIcon.MORE, stringResource(R.string.a11y_more), TAG_DESK_MORE) { pageMenu = true })
            }, goesOn, part?.total ?: -1, { if (part != null && list.failed == null) list.more() }, empty, ours, own?.takeIf { it.failed }?.let { e -> ({ e.ended() }) }) { attempt++ }
    } else if (isAlbum) AlbumBody(m, a, item, padding, got, tracks, liked, albumArtist, by, motionClip, albumNotes, { notesOpen = true },
        { i, sh -> play(i, sh) }, if (sharable || spotifyAlbum || ytm) ({ pageMenu = true }) else null, goesOn, empty, { attempt++ })
    else ListBody(m, item, padding, got, tracks, liked, { i, sh -> play(i, sh) },
        if (bringable || (sharable && !DetailLoad.isShow(item))) ({ pageMenu = true }) else null, { if (own == null && part != null && !part.whole) SongsNear(list, part) }, goesOn, empty, { attempt++ }, own, read?.takeIf { mine })
    if (notesOpen && albumNotes != null) AlbumNotesView.Whole(m, item.uri, item.title, item.image, albumNotes) { notesOpen = false }
    if (pageMenu) OverBars(m, "detail_menu") {
        val was = albumLiked
        MenuSheet(key = "detail_menu:" + item.uri, title = item.title, subtitle = item.subtitle, art = item.image, rows = buildList {
            if (spotifyAlbum && was != null) add(MenuEntry(stringResource(if (was) R.string.album_unlike else R.string.album_like), if (was) BIcon.HEART_FILL else BIcon.HEART) { like(was) })
            if (ytmHere != null) addAll(ytmAlbumRows(m, a, opened, ytmHere))
            if (sharable) add(MenuEntry(stringResource(R.string.upl_add_all), BIcon.LIST) { addAll() })
            if (bringable) add(MenuEntry(stringResource(R.string.upl_bring), BIcon.UNIFIED) { m.bring(item) })
            // (a table's page has no bar with buttons for these)
            if (table) {
                if (albumNotes != null) add(MenuEntry(stringResource(R.string.album_notes_source), BIcon.INFO) { notesOpen = true })
                if (item.uri.startsWith("spotify:")) add(MenuEntry(stringResource(R.string.open_in_spotify), BIcon.LINK) { ItemMenu.openInSpotify(ctx, item.uri) })
                if (ItemMenu.webUrl(item.uri) != null || YtmPages.webUrl(item) != null) add(MenuEntry(stringResource(R.string.share), BIcon.LINK) { if (!ItemMenu.share(ctx, item)) m.menu.say(R.string.action_failed) })
                if (app != null && spotifyAlbum && com.oneuibook.siren.next.art.MyMotionStore.Keys.album(albumArtist, item.title) != null)
                    add(MenuEntry(stringResource(R.string.my_motion_album_page), BIcon.ALBUM) { app.myMotionAsk = MyMotionAsk(null, albumArtist, item.title, item.image) })
                PlaylistLeave.row(m, item)?.let(::add)
            }
        }) { pageMenu = false }
    }
}

/** Whether a YouTube Music album is in the account's library, and what puts it there or takes it out; null: no account, or not known. */
@Composable
private fun ytmAlbumSave(m: BrowseModel, item: BrowseItem, page: YtmPages.Page): Pair<Boolean, () -> Unit>? {
    val was = YtmPages.kept(item.uri)?.saved ?: page.saved
    if (was == null || page.listId.isEmpty() || !com.oneuibook.siren.next.ytm.Ytm.catalog.signedIn) return null
    return was to {
        m.ui.launch {
            val now = withContext(Dispatchers.IO) { runCatching { YtmPages.saveAlbum(item, page, !was) }.getOrNull() }
            m.menu.say(if (now != !was) R.string.action_failed else if (now) R.string.ytm_album_saved else R.string.ytm_album_unsaved)
        }
        Unit
    }
}

/**
 * What a YouTube Music album's ＋ and ⋮ hold besides the app's own playlists (UNIFIED_GAPS_PLAN 1, item 6): into the
 * account's library or out of it, into what plays, and its page in YouTube Music's app.
 */
@Composable
private fun ytmAlbumRows(m: BrowseModel, a: BrowseActions, item: BrowseItem, page: YtmPages.Page): List<MenuEntry> = buildList {
    val ctx = LocalContext.current
    ytmAlbumSave(m, item, page)?.let { (was, save) -> add(MenuEntry(stringResource(if (was) R.string.ytm_album_unsave else R.string.ytm_album_save), if (was) BIcon.HEART_FILL else BIcon.HEART, run = save)) }
    add(MenuEntry(stringResource(R.string.play_next), BIcon.PLAYLIST_GO) { m.menu.enqueueAll(a, page.songs, true) })
    add(MenuEntry(stringResource(R.string.add_to_queue), BIcon.LIST) { m.menu.enqueueAll(a, page.songs, false) })
    add(MenuEntry(stringResource(R.string.open_in_ytm), BIcon.LINK) { ItemMenu.openInYtm(ctx, item) })
}

/**
 * An album's page in Apple Music's arrangement (b83, user 12-12 "앨범창 디자인", [AlbumHead]): the page in the cover's
 * colour; narrow, the cover across the top with the round back, share and ⋮ over it; wide, the cover left and the names,
 * notes and buttons right. Then the songs with thin lines, then their count and length.
 */
@Composable
private fun AlbumBody(m: BrowseModel, a: BrowseActions, item: BrowseItem, padding: PaddingValues, got: Loaded<List<BrowseItem>>, tracks: List<BrowseItem>,
                      liked: Set<String>, albumArtist: String, by: AlbumBy, clip: com.oneuibook.siren.next.art.Clip?, notes: com.oneuibook.siren.next.art.AppleMotion.Notes?,
                      onNotes: () -> Unit, play: (Int, Boolean) -> Unit, onAdd: (() -> Unit)?, goesOn: (@Composable (@Composable () -> Unit) -> Unit)?, empty: @Composable () -> Unit, retry: () -> Unit) {
    val ctx = LocalContext.current
    val cover = DetailLoad.cover(item, tracks)
    // (a YouTube Music album's artist is its header's channel: that artist's YouTube Music page)
    val onArtist: (() -> Unit)? = if (by.artists.isEmpty()) null else ({ m.goArtist(by.artists, com.oneuibook.siren.next.ytm.Ytm.isYtm(item), item.title, by.line, cover) })
    val meta = AlbumHead.meta(tracks.firstOrNull()?.genres?.firstOrNull(), item.releaseDate.ifEmpty { tracks.firstOrNull()?.releaseDate.orEmpty() })
    val discs = remember(tracks) { Discs(tracks.map { it.discNumber }) }
    val words = AlbumHead.Words(item.title, by.line, meta, cover, { play(0, false) }, { play(0, true) }, onAdd, clip, notes, onNotes, onArtist)
    CoverPageFrame(m, words, padding, { DetailBar(item, onAdd) }, pad = SidePage.SONG_PAD) { form ->
        places(m, a, item.copy(subtitle = albumArtist.ifEmpty { item.subtitle }, artistName = albumArtist.ifEmpty { item.artistName }), tracks, got is Loaded.Loading || goesOn != null,
            lean = form.lean, modifier = form.item)
        when (got) {
            Loaded.Loading -> item { Box(form.item) { Skeleton.AlbumRows(DETAIL_STANDINS, form.wide) } }
            is Loaded.Failed -> item { Box(form.item) { LoadFailed(got) { retry() } } }
            is Loaded.Ok -> {
                if (tracks.isEmpty()) item { Box(form.item) { empty() } }
                itemsIndexed(tracks, key = { i, t -> "$i:${t.uri}" }) { i, t ->
                    Column {
                        if (discs.starts(i)) Box(form.item) { DiscHead(t.discNumber, i == 0, if (form.wide) SidePage.WIDE_PAD else SidePage.SONG_PAD) }
                        AlbumRow(form) { w, timed ->
                            AlbumHead.Song(t, t.trackNumber.takeIf { n -> n > 0 } ?: (i + 1), t.id in liked, by.line, w, timed) { play(i, false) }
                        }
                    }
                }
                if (goesOn != null) item { Column(form.item) { goesOn { Skeleton.AlbumRows(3, form.wide) } } }
                else if (tracks.isNotEmpty()) item {
                    val mins = tracks.sumOf { it.durationMs } / 60000
                    Box(form.item) { Caption(ctx.getString(R.string.n_tracks, tracks.size) + " · " + ctx.getString(R.string.n_minutes, mins)) }
                }
            }
        }
    }
}

/** The round buttons at the top right of an album's or a playlist's page: share, and ⋮ with its menu ([onAdd]: the ＋'s). */
@Composable
private fun DetailBar(item: BrowseItem, onAdd: (() -> Unit)?, menu: ((BrowseItem) -> Unit)? = LocalItemMenu.current) {
    val ctx = LocalContext.current
    val ytm = com.oneuibook.siren.next.ytm.Ytm.isYtm(item)
    RoundBarButton(BIcon.LINK, ctx.getString(R.string.share)) { ItemMenu.share(ctx, item) }
    // (the item menu is Spotify's: save, open in Spotify; a YouTube Music page has its own, the ＋'s)
    if (menu != null && !ytm) RoundBarButton(BIcon.MORE_V, stringResource(R.string.a11y_more)) { menu(item) }
    else if (ytm && onAdd != null) RoundBarButton(BIcon.MORE_V, stringResource(R.string.a11y_more)) { onAdd() }
}

/**
 * A service's playlist, a show, an audiobook: the album page's look ([CoverPageFrame]), as the app's own playlists have
 * it (user 12-25 "통합에서 앨범 풀스크린 안되는거 꽤 있네": they had the older head, a small cover in the middle). Its songs
 * keep their own pictures; without a picture of its own it has its first song's. [near] asks for the next page of songs,
 * [SONGS_AHEAD] rows before the end of what is here; [goesOn] stands under them while there are more. [mine], the user's
 * own playlist on Spotify as it was read: its songs can be edited, as [own] has them then.
 */
@Composable
private fun ListBody(m: BrowseModel, item: BrowseItem, padding: PaddingValues, got: Loaded<List<BrowseItem>>, tracks: List<BrowseItem>, liked: Set<String>,
                     play: (Int, Boolean) -> Unit, onAdd: (() -> Unit)?, near: @Composable () -> Unit, goesOn: (@Composable (@Composable () -> Unit) -> Unit)?, empty: @Composable () -> Unit, retry: () -> Unit,
                     own: SpotifyEdit?, mine: SongPart?) {
    val ctx = LocalContext.current
    val shows = DetailLoad.isShow(item)
    // (who makes a show stands where an album's artist does; whose a playlist is, or its year, in the small line)
    val words = AlbumHead.Words(item.title, if (shows) item.subtitle else "", if (shows) "" else item.subtitle, DetailLoad.cover(item, tracks),
        { play(0, false) }, { play(0, true) }, onAdd)
    val numbered = item.type == "audiobook"
    // (a row is known by its song, edited or not, and a song that is there twice by which of them it is)
    val songs = own?.songs ?: remember(tracks) { PlaylistNow.songs(tracks) }
    val edit = m.songEdit?.takeIf { own != null && it.of == item.uri }
    val idle = remember { TrackTable() }
    val t = edit?.t ?: idle
    t.Takes(songs)
    val does = own?.does() ?: remember { TableDoes({ _, _ -> }) }
    val close = { m.endEdit() }
    val pick = stringResource(R.string.upl_edit)
    val remove = stringResource(R.string.spl_remove)
    // (a song of the user's own playlist has these in its menu too)
    fun more(i: Int, t: BrowseItem): (() -> Unit)? = if (mine == null || !t.isTrack) null else ({
        m.menu.open(t, listOf(MenuEntry(pick, BIcon.CHECK) { m.spotifyEdits.edit(item, mine.readAt, i, t.uri) },
            MenuEntry(remove, BIcon.CLOSE) { m.spotifyEdits.takeOut(ctx, item, mine.readAt, i, t.uri) }))
    })
    CoverPageFrame(m, words, padding, {
        if (edit != null) RoundBarButton(BIcon.CHECK, stringResource(R.string.cover_edit_done), close)
        else if (mine == null || tracks.isEmpty()) DetailBar(item, onAdd)
        else DetailBar(item, onAdd) { m.menu.open(it, listOf(MenuEntry(pick, BIcon.CHECK) { m.spotifyEdits.edit(item, mine.readAt) })) }
    }, edit = if (mine == null && own == null) null else SongEditing(t, edit, does, close) { s ->
        TrackRow(s.item, s.item.id in liked, {}, cols = songCols(), edit = RowEdit(edit != null && s.key in edit.t.picked, Modifier, Modifier))
    }) { form ->
        if (mine != null || own != null) item(key = "edit") {
            Column(form.item) {
                PickAllRoom(edit)
                if (own?.failed == true && edit == null) LeadRow(BIcon.REPEAT, stringResource(R.string.spl_again), SpotifyEdit.TAG_AGAIN) { own.ended() }
            }
        }
        when (got) {
            Loaded.Loading -> item { Box(form.item) { Skeleton.TrackRows(DETAIL_STANDINS, numbered = numbered) } }
            // (API diet A6: Spotify's wait says how long and asks again itself; anything else can be tried again)
            is Loaded.Failed -> item { Box(form.item) { LoadFailed(got) { retry() } } }
            is Loaded.Ok -> {
                if (tracks.isEmpty()) item { Box(form.item) { empty() } }
                itemsIndexed(songs, key = { _, s -> TrackTable.rowKey(s.key) }) { i, s ->
                    if (i == songs.size - SONGS_AHEAD) near()
                    TrackRow(s.item, s.item.id in liked, { if (edit == null) play(i, false) else edit.toggle(s.key) }, if (numbered) i + 1 else 0, more(i, s.item),
                        cols = if (shows || numbered) SongCols.NONE else songCols(form), edit = rowEdit(edit, s, i, i == songs.lastIndex, does))
                }
                if (goesOn != null) item { Column(form.item) { goesOn { Skeleton.TrackRows(3, numbered = numbered) } } }
                else if (tracks.isNotEmpty()) item {
                    val mins = tracks.sumOf { it.durationMs } / 60000
                    Box(form.item) { Caption(ctx.getString(if (shows) R.string.n_episodes else R.string.n_tracks, tracks.size) + " · " + ctx.getString(R.string.n_minutes, mins)) }
                }
            }
        }
    }
}

/** An album's song in the page's form now ([row]: in columns or not, with its length or without), one into the other on the split's way. */
@Composable
private fun AlbumRow(form: CoverHeadForm, row: @Composable (wide: Boolean, timed: Boolean) -> Unit) {
    val side = form.side
    when {
        // (b105 user "곡 줄바꿈이 튐": on the split's way the rows go from one form into the other with the head)
        side == null -> songCols(album = false).length.let { timed -> AlbumRowMorph(if (form.morph) form.wideness else null, form.move?.toW, form.wide) { w -> row(w, timed) } }
        // (beside the cover: one row all the way, [RowWay])
        !side.wideRows -> row(false, true)
        else -> androidx.compose.runtime.CompositionLocalProvider(LocalRowWay provides null) {
            AlbumRowMorph(side.wideness.takeIf { side.to != null }, side.listW1, true, SidePage.WIDE_PAD - SidePage.SONG_PAD) { w -> row(w, !w && !side.overThere) }
        }
    }
}

/**
 * The album page's head form on the split's way ([CoverPageFrame]): [wide] the form the page settles in; [morph] the
 * page runs from the wide form in the whole window into the narrow one beside the player; [wideSide] and [wideness]
 * as [AlbumHead.Head] reads them; [narrowW] the narrow form's width while it morphs. [side]: the head stands beside the
 * songs instead ([SidePageFrame]).
 */
internal class CoverHeadForm(val move: SplitMove?, val wide: Boolean, val morph: Boolean, val wideSide: () -> Float, val wideness: () -> Float, val side: SideForm? = null) {
    val narrowW: Dp? get() = if (morph) move!!.toW.dp else null
    /** Where a short row of chips stands. */
    val lean: Alignment.Horizontal get() = side?.lean ?: if (wide) Alignment.Start else Alignment.CenterHorizontally
    /** What isn't a song's row, on the split's way. */
    val item: Modifier get() = side?.item ?: Modifier
}

/**
 * The frame of a page with [AlbumHead]'s look (b83 album page; 2.10.5, user 12-14 "공용 플리 … 커버 보여주는 UI가 구버전":
 * the shared playlist's page too): the page in [cover]'s colour with [bar]'s round buttons by the round back, and the
 * head's form on the split's way ([CoverHeadForm]) for [content], what comes under the head of [words] ([tag]: its test
 * tag). In a window on its side the head stands beside it ([SidePageFrame]); [pad]: how far in its rows start then.
 * [edit]: its songs can be edited.
 */
@Composable
internal fun CoverPageFrame(m: BrowseModel, words: AlbumHead.Words, padding: PaddingValues, bar: @Composable () -> Unit, tag: String? = null,
                            pad: Float = TRACK_PAD, edit: SongEditing? = null, content: androidx.compose.foundation.lazy.LazyListScope.(CoverHeadForm) -> Unit) {
    val base = LocalLook.current
    val bg = AlbumHead.coverColour(words.cover)
    // (the rows' quieter letters in the head's own way: the theme's grey is hardly read on a cover's colour)
    val look = if (bg != null) ArtistLook.of(base, bg, 0, 0).let { it.copy(second = AlbumHead.soft(it)) } else base.solid()
    val backdrop = if (bg != null) ArtistLook.backdrop(look.bg) else null
    PageColour(m, if (bg != null) look.bg else null)
    val veil = rememberVeil(bg != null, base.solid().bg)
    val move = LocalSplitMove.current
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val side = rememberSideForm(pad)
    // (its songs can be edited: room for the bar over them, and what is drawn over the list)
    val room = if (edit == null) null else rememberEditRoom(edit.now != null)
    val foot = if (room == null) padding else rememberEditPadding(padding, room)
    val framed: @Composable (@Composable () -> Unit) -> Unit = { page -> if (edit == null || room == null) page() else EditFrame(edit, list, padding, room, side, page) }
    if (side != null) {
        val form = remember(side) { CoverHeadForm(move, side.wideRows, false, { 0f }, side.wideness, side) }
        androidx.compose.runtime.CompositionLocalProvider(LocalLook provides look, LocalWash provides null, LocalVeil provides veil) {
            framed { SidePageFrame(words.title, foot, side, AlbumHead.parts(words, pad, tag), list, { m.back() }, backdrop, bar) { content(form) } }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // (the width the page settles at: the songs' rows are laid out once for the end; the head goes from the one form
        // into the other with the split's move when the page is wide in the whole window and narrow beside the player,
        // b92 "앨범 펼쳐지는 애니메이션 고장났다", else it keeps the form of both ends, its cover's size from the end's width)
        val head = LocalPageHead.current
        val fullW = (maxWidth - head.start - head.end).value
        // (under the finger that moves what is beside it, the form it has standing still)
        val restW = LocalWin.current?.takeIf { head.rests }?.let { it.w - head.whole.value } ?: fullW
        val settleW = artistPageW(restW, move)
        val wide = settleW >= ARTIST_WIDE_MIN
        val wideFull = restW >= ARTIST_WIDE_MIN
        val wideTo = move?.let { it.toW >= ARTIST_WIDE_MIN } ?: wideFull
        val morph = move != null && wideFull && !wideTo
        // (the wide form's cover side: the window's while it runs into the narrow form; with both ends wide (the tablet), from
        // the window's to the page's beside the player with the move, so the cover's size never steps)
        val wideSide: () -> Float = remember(move, morph, fullW) {
            val atFull = AlbumHead.wideSide(fullW)
            if (move == null || morph) ({ atFull }) else {
                val atTo = AlbumHead.wideSide(minOf(fullW, move.toW))
                ({ atFull + (atTo - atFull) * move.k().coerceIn(0f, 1f) })
            }
        }
        val wideness: () -> Float = remember(move, morph, wideFull) {
            if (morph) ({ 1f - move!!.k().coerceIn(0f, 1f) }) else if (wideFull) ({ 1f }) else ({ 0f })
        }
        val form = CoverHeadForm(move, wide, morph, wideSide, wideness)
        androidx.compose.runtime.CompositionLocalProvider(LocalLook provides look, LocalWash provides null, LocalVeil provides veil) {
            framed { PageFrame(words.title, foot, onBack = { m.back() }, state = list, fullBleed = true, roundBar = true, backdrop = backdrop,
                avatar = { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { bar() } }) {
                item(key = "head") {
                    // (b97, user 12-13 "공용플리에 이 개좆같은 애니메이션 남아있네": laid out for the width the page has on the
                    // split's way, as the other pages' heads)
                    Box(Modifier.fillMaxWidth().splitWidth(move).then(if (tag != null) Modifier.testTag(tag) else Modifier)) {
                        AlbumHead.Head(words, form.wideSide, form.narrowW, if (morph) fullW.dp else null, form.wideness)
                    }
                }
                content(form)
            } }
        }
    }
}

/** How far in [TrackRow] and a shared playlist's row start, dp. */
internal const val TRACK_PAD = 20f

/** The next page of songs is asked for so many rows before the end of what is here. */
private const val SONGS_AHEAD = 8

/** How many song rows stand in while a list or an album loads: about a screen of them. */
internal const val DETAIL_STANDINS = 10

/**
 * An album's song row on the split's way between the wide page (name, artists and length in columns, one line) and the
 * half page beside the player (the artists under the name), [wideness] 1 … 0 as the head's (null: no such way here, the
 * row is [wide]'s form). b105, user "곡 줄바꿈이 튐" (recording 13:17 KST 12-13): the rows kept the half page's form, laid
 * out again for the page's whole width on every frame of the way (the names' "…" moving), then stepped into the wide
 * form in one frame at the end. Now each form is laid out once for its own end's width (the half page's [toW], the whole
 * page's), never re-wrapped; on the way the two cross-fade and the row's height goes from the one's to the other's.
 * At rest only the one form is composed. [apart]: how much further in the wide form's song starts, dp, where the two are
 * to lie on each other all the way, so that a song's name doesn't show twice.
 */
@Composable
internal fun AlbumRowMorph(wideness: (() -> Float)?, toW: Float?, wide: Boolean, apart: Float = 0f, row: @Composable (Boolean) -> Unit) {
    if (wideness == null || toW == null) { row(wide); return }
    val moving by remember(wideness) { androidx.compose.runtime.computedStateOf { RowMorph.moving(wideness()) } }
    val wideAtRest by remember(wideness) { androidx.compose.runtime.computedStateOf { wideness() >= 0.5f } }
    if (!moving) {
        if (wideAtRest) row(true)
        else Box(Modifier.layout { m, c -> RowMorph.narrow(this, m, c, toW) }) { row(false) }
        return
    }
    androidx.compose.ui.layout.Layout({
        Box(Modifier.graphicsLayer { alpha = 1f - wideness().coerceIn(0f, 1f) }) { row(false) }
        Box(Modifier.graphicsLayer { alpha = wideness().coerceIn(0f, 1f) }) { row(true) }
    }) { ms, c ->
        val nw = (toW.dp.roundToPx()).coerceAtMost(if (c.hasBoundedWidth) c.maxWidth else Int.MAX_VALUE)
        val n = ms[0].measure(c.copy(minWidth = nw, maxWidth = nw, minHeight = 0))
        val w = ms[1].measure(c.copy(minHeight = 0))
        val t = wideness().coerceIn(0f, 1f)
        val h = RowMorph.height(n.height, w.height, t)
        layout(if (c.hasBoundedWidth) c.maxWidth else maxOf(n.width, w.width), h) {
            n.place((apart * t).dp.roundToPx(), 0)
            w.place((apart * (t - 1f)).dp.roundToPx(), 0)
        }
    }
}

/** [AlbumRowMorph]'s numbers. */
internal object RowMorph {
    /** On the way (not at either end). */
    fun moving(wideness: Float): Boolean = wideness > 0.001f && wideness < 0.999f

    /** The row's height at [t] (0 the half page's form [narrow] tall, 1 the wide one's [wide] tall). */
    fun height(narrow: Int, wide: Int, t: Float): Int = (narrow + (wide - narrow) * t.coerceIn(0f, 1f)).toInt()

    /** The half page's form laid out at [toW] dp from the page's left, in a page that may still be wider. */
    fun narrow(scope: androidx.compose.ui.layout.MeasureScope, m: androidx.compose.ui.layout.Measurable, c: androidx.compose.ui.unit.Constraints, toW: Float): androidx.compose.ui.layout.MeasureResult = with(scope) {
        val px = toW.dp.roundToPx().coerceAtMost(if (c.hasBoundedWidth) c.maxWidth else Int.MAX_VALUE)
        val p = m.measure(c.copy(minWidth = px, maxWidth = px))
        layout(if (c.hasBoundedWidth) c.maxWidth else p.width, p.height) { p.place(0, 0) }
    }
}
