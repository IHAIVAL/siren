package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.playlist.CoverImage
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.spotify.SpotifySync

/**
 * The shared playlists' pages (old Pages.UnifiedPlaylistsPage / UnifiedPlaylistDetailPage and MainActivity's dialogs,
 * PORT_PLAN 3.2): the list with its create pill, one playlist with each song's source, its menus, the form that names
 * one, and the picker that adds songs to one (the app's playlists, then my Spotify playlists through [SpotifySync]).
 */
object SharedPages {
    const val TAG_LIST = "shared_list"
    const val TAG_DETAIL = "shared_detail"
    const val TAG_COVER_SONG = "shared_cover_song"
    const val TAG_ADD_SONGS = "shared_add_songs"
    /** Old UnifiedPlaylist.COLOR_SPOTIFY. */
    val SPOTIFY_GREEN = Color(0xFF1DB954)
    val YTM_RED = Color(0xFFFF0033)

    /** The badge an entry wears: where it plays from (a YouTube Music entry is not Spotify's, b97). */
    fun badgeOf(e: UnifiedPlaylists.Entry): Source = when {
        e.ytm -> Source.YTM
        e.local -> Source.LOCAL
        else -> Source.SPOTIFY
    }

    /** "Spotify 3 · YouTube Music 1 · 이 기기 4" (old detail line), or null when empty. */
    fun counts(p: UnifiedPlaylists.Playlist, localName: String): String? {
        val lo = p.tracks.count { it.local }
        val yt = p.tracks.count { it.ytm }
        val sp = p.tracks.size - lo - yt
        val l = buildList { if (sp > 0) add("Spotify $sp"); if (yt > 0) add("YouTube Music $yt"); if (lo > 0) add("$localName $lo") }
        return l.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /**
     * The shared playlist a page's item stands for: Spotify's copy of one holds its Spotify songs only, so opened it
     * left the others out (user 12-13 "spotify모드에서 spotify만 띄우지 말고 유튜브도 같이 띄우게": 괴, Spotify 3 + YouTube
     * Music 5, showed "3곡" under Spotify). The shared playlist's own page shows in its place, every song with its
     * source's badge, played in the list's order. Null: not a copy, or the shared playlist is gone.
     */
    fun sharedOf(it: BrowseItem, copyOf: (String) -> String?, exists: (String) -> Boolean): String? {
        if (it.type != "playlist" || !it.uri.startsWith("spotify:playlist:")) return null
        return copyOf(it.id)?.takeIf(exists)
    }

    /** Rows the picker lists from `/me/playlists`: mine or collaborative, not the copies made of the app's (old showAddToPlaylist). */
    fun spotifyTargets(raw: org.json.JSONArray?, me: String, linked: Set<String>): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        if (raw == null) return out
        for (i in 0 until raw.length()) {
            val o = raw.optJSONObject(i) ?: continue
            val id = o.optString("id", "")
            if (id.isEmpty() || id in linked) continue
            val owner = o.optJSONObject("owner")?.optString("id", "").orEmpty()
            if (me.isNotEmpty() && owner.isNotEmpty() && owner != me && !o.optBoolean("collaborative", false)) continue
            out += id to o.optString("name")
        }
        return out
    }
}

/** The shared playlists: a create pill, then each one (old UnifiedPlaylistsPage); an empty note when there are none. */
@Composable
fun SharedListPage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, root: Boolean = false) {
    val pls = m.playlists ?: return
    val v by pls.version.collectAsState()
    val list = remember(v) { pls.list() }
    var naming by remember { mutableStateOf(false) }
    PageFrame(stringResource(R.string.upl_title), padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
        item(key = "create") {
            Row(Modifier.fillMaxWidth().testTag(SharedPages.TAG_LIST).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
                PillButton(BIcon.QUEUE, stringResource(R.string.upl_create), true, Modifier.weight(1f).height(46.dp)) { naming = true }
            }
        }
        if (list.isEmpty()) item(key = "empty") { MessageCard(BIcon.LIST, stringResource(R.string.upl_empty), stringResource(R.string.upl_create)) { naming = true } }
        itemsIndexed(list, key = { _, p -> p.id }) { _, p ->
            EntityRow(BrowseItem("playlist", p.id, UnifiedPlaylists.URI_PREFIX + p.id, p.name, p.desc, p.coverArt().ifEmpty { null }, count = p.tracks.size)) {
                m.open(Route.Shared(p.id))
            }
        }
    }
    if (naming) OverBars(m, "upl_form_new") { PlaylistForm(m, null) { naming = false } }
}

/**
 * One shared playlist (old UnifiedPlaylistDetailPage): its cover, name and how many songs from each source, play and
 * shuffle, then the songs, each with its source's badge and a menu (play, up, down, album, artist, take out). The ⋯ by
 * the name opens the page's menu (play, shuffle, edit, delete).
 */
@Composable
fun SharedDetailPage(m: BrowseModel, a: BrowseActions, id: String, padding: PaddingValues) {
    val pls = m.playlists ?: return
    val look = LocalLook.current
    val ctx = LocalContext.current
    val v by pls.version.collectAsState()
    val checks by m.checks.collectAsState()
    val p = remember(v, id) { pls.get(id) }
    var menuOpen by remember { mutableStateOf(false) }
    var rowMenu by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf(false) }
    var covering by remember { mutableStateOf(false) }
    // (b83 item 9: the system's photo picker, no permission; here and not in the sheet, which is gone when the photo comes)
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val cr = ctx.applicationContext.contentResolver
            CoverImage.io.execute {
                val ok = CoverImage.make(cr, uri, pls.coverFile(id)) && pls.coverFromFile(id)
                main.post { m.menu.say(if (ok) R.string.upl_cover_done else R.string.action_failed) }
            }
        }
    }
    if (p == null) {
        PageFrame(stringResource(R.string.upl_title), padding, onBack = { m.back() }) { item { Caption(stringResource(R.string.empty)) } }
        return
    }
    val localName = stringResource(R.string.source_local)
    // (roadmap P3, user 12-11 "흐리게 표시": files gone from the phone, or all of them without the music permission)
    val lib = m.local?.state?.collectAsState()?.value
    val gone = remember(p, lib) {
        if (lib == null) emptySet() else UnifiedPlaylists.unplayable(p.tracks, lib.permitted, lib.loaded,
            lib.songs.mapTo(HashSet()) { it.id.toString() }, lib.songs.mapTo(HashSet()) { it.uri })
    }
    fun play(i: Int, shuffle: Boolean = false) {
        if (p.tracks.isEmpty()) m.menu.say(R.string.empty) else a.playShared(p.id, i, shuffle)
    }
    PageFrame(p.name, padding, onBack = { m.back() }) {
        item(key = "head") {
            // (b97, user 12-13 "공용플리에 이 개좆같은 애니메이션 남아있네": laid out for the width the page has on the split's
            // way, as the other pages' heads; it kept the whole window's width and jumped to the half's when the player was there)
            BoxWithConstraints(Modifier.fillMaxWidth().splitWidth(LocalSplitMove.current).testTag(SharedPages.TAG_DETAIL)) {
                val s = min(228.dp, maxWidth - 120.dp)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Art(p.coverArt().ifEmpty { null }, Modifier.padding(top = 8.dp).size(s).shadow(10.dp, RoundedCornerShape(14.dp)),
                        RoundedCornerShape(14.dp), px = 640, glyph = BIcon.QUEUE)
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(40.dp))
                        BasicText(p.name, Modifier.weight(1f), style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = look.text,
                            textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Icon(BIcon.MORE, look.text2, Modifier.size(40.dp).pressable(Press.ICON, { menuOpen = true }), size = 18f)
                    }
                    BasicText(SharedPages.counts(p, localName) ?: p.desc.ifEmpty { stringResource(R.string.upl_subtitle) },
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp),
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.accent, textAlign = TextAlign.Center), maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)) {
                        PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) { play(0) }
                        Spacer(Modifier.width(12.dp))
                        PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) {
                            play((Math.random() * p.tracks.size).toInt(), true)
                        }
                    }
                }
            }
        }
        // (user 12-13 "공용플리 직접 곡추가 기능 => 바로 검색메뉴 호출해서 체크후 추가하기": search opens with check boxes)
        item(key = "add_songs") { AddSongsRow { m.pickSongsFor(p) } }
        if (p.tracks.isEmpty()) item(key = "empty") { Caption(stringResource(R.string.upl_empty)) }
        else {
            itemsIndexed(p.tracks, key = { i, e -> "$i:${e.uri}" }) { i, e ->
                val it = e.toItem()
                SharedRow(it, SharedPages.badgeOf(e), it.id in checks, i in gone, { play(i) }) { rowMenu = i }
            }
            item(key = "count") { Caption(ctx.getString(R.string.n_tracks, p.tracks.size)) }
        }
    }
    if (menuOpen) OverBars(m, "upl_menu:" + p.id) { Sheet(key = "upl_menu:" + p.id, title = p.name, subtitle = ctx.getString(R.string.n_tracks, p.tracks.size), art = p.coverArt().ifEmpty { null },
        onClose = { menuOpen = false }) { dismiss ->
        if (p.tracks.isNotEmpty()) {
            SheetRow(stringResource(R.string.play), BIcon.PLAY_SMALL) { dismiss(); play(0) }
            SheetRow(stringResource(R.string.shuffle), BIcon.SHUFFLE) { dismiss(); play((Math.random() * p.tracks.size).toInt(), true) }
        }
        SheetRow(stringResource(R.string.upl_pick_open), BIcon.PLUS) { dismiss(); m.pickSongsFor(p) }
        SheetRow(stringResource(R.string.pl_edit), BIcon.APPEARANCE) { dismiss(); editing = true }
        SheetRow(stringResource(R.string.cover_set), BIcon.ALBUM) { dismiss(); covering = true }
        SheetRow(stringResource(R.string.upl_delete), BIcon.CLOSE) { dismiss(); pls.delete(p.id); m.back() }
    } }
    rowMenu?.let { i ->
        val e = p.tracks.getOrNull(i) ?: run { rowMenu = null; return@let }
        OverBars(m, "upl_row") { Sheet(key = "upl_row:$i:" + e.uri, title = e.title, subtitle = e.artist, art = e.art.ifEmpty { null }, onClose = { rowMenu = null }) { dismiss ->
            SheetRow(stringResource(R.string.play), BIcon.PLAY_SMALL) { dismiss(); play(i) }
            if (i > 0) SheetRow(stringResource(R.string.pl_move_up), BIcon.CHEVRON_UP) { dismiss(); pls.moveTrack(p.id, i, i - 1) }
            if (i < p.tracks.size - 1) SheetRow(stringResource(R.string.pl_move_down), BIcon.CHEVRON) { dismiss(); pls.moveTrack(p.id, i, i + 1) }
            if (e.albumUri.isNotEmpty()) SheetRow(stringResource(R.string.go_album), BIcon.ALBUM) {
                dismiss()
                m.open(Route.Detail(if (e.local) BrowseItem(com.oneuibook.siren.next.local.LocalLibrary.TYPE_ALBUM, e.albumUri, e.albumUri, e.album)
                    else BrowseItem("album", e.albumUri.substringAfterLast(':'), e.albumUri, e.album)))
            }
            if (e.artistUri.isNotEmpty()) SheetRow(stringResource(R.string.go_artist), BIcon.ARTIST) {
                dismiss()
                if (e.local) m.open(Route.Detail(BrowseItem(com.oneuibook.siren.next.local.LocalLibrary.TYPE_ARTIST, e.artistUri, e.artistUri, e.artist)))
                else m.open(Route.Artist(BrowseItem("artist", e.artistUri.substringAfterLast(':'), e.artistUri, e.artist)))
            }
            SheetRow(stringResource(R.string.pl_remove_track), BIcon.CLOSE) { dismiss(); pls.removeTrack(p.id, i); m.menu.say(R.string.pl_removed) }
        } }
    }
    if (editing) OverBars(m, "upl_form:" + p.id) { PlaylistForm(m, p) { editing = false } }
    if (covering) OverBars(m, "upl_cover:" + p.id) {
        CoverSheet(m, p, { runCatching { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }; Unit }) { covering = false }
    }
}

/**
 * The cover of [p] (b83 item 9): a photo ([pickPhoto]: the system picker, its centre square kept), one of its songs'
 * pictures (the chosen one ringed), or back to the first song's when one was chosen.
 */
@Composable
internal fun CoverSheet(m: BrowseModel, p: UnifiedPlaylists.Playlist, pickPhoto: () -> Unit, close: () -> Unit) {
    val pls = m.playlists ?: return
    val look = LocalLook.current
    val covers = remember(p) { p.songCovers() }
    Sheet(key = "upl_cover:" + p.id, title = stringResource(R.string.cover_set), subtitle = p.name, art = p.coverArt().ifEmpty { null }, onClose = close) { dismiss ->
        SheetRow(stringResource(R.string.upl_cover_photo), BIcon.PLUS) { dismiss(); pickPhoto() }
        if (covers.isNotEmpty()) {
            BasicText(stringResource(R.string.upl_cover_songs), Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp),
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text2))
            LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(covers, key = { it }) { url ->
                    val on = url == p.cover
                    val shape = RoundedCornerShape(13.dp)
                    Box(Modifier.size(76.dp).testTag(SharedPages.TAG_COVER_SONG)
                        .then(if (on) Modifier.border(2.dp, look.accent, shape) else Modifier).padding(if (on) 4.dp else 0.dp)
                        .pressable(Press.BUTTON, {
                            dismiss()
                            if (pls.setCover(p.id, url)) m.menu.say(R.string.upl_cover_done) else m.menu.say(R.string.action_failed)
                        })) {
                        Art(url, Modifier.matchParentSize(), RoundedCornerShape(if (on) 10.dp else 13.dp), px = 160)
                    }
                }
            }
        }
        if (p.cover.isNotEmpty()) SheetRow(stringResource(R.string.upl_cover_auto), BIcon.BACK) {
            dismiss()
            if (pls.setCover(p.id, "")) m.menu.say(R.string.upl_cover_done)
        }
    }
}

/** The row before a shared playlist's songs that opens search to pick songs for it: a ＋ squircle where a picture is, in the accent. */
@Composable
private fun AddSongsRow(onClick: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().testTag(SharedPages.TAG_ADD_SONGS).pressable(Press.ROW, onClick)
        .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).background(look.chip, SquircleShape), contentAlignment = Alignment.Center) {
            Icon(BIcon.PLUS, look.accent, Modifier.size(22.dp), size = 18f)
        }
        BasicText(stringResource(R.string.upl_pick_open), Modifier.padding(start = 15.dp), style = Type.rowTitle.copy(color = look.accent))
    }
}

/** A song of a shared playlist: picture, title and artist, the ✓, its source's badge, ⋯ (old trackRow + sourceBadgeView). */
@Composable
private fun SharedRow(it: BrowseItem, badge: Source, liked: Boolean, gone: Boolean, onClick: () -> Unit, onMore: () -> Unit) {
    val look = LocalLook.current
    // (2.10.5, user 12-14 "공용 플리에 재생중 표기 없음": the player's song wears the other lists' mark, four bars over its
    // picture, moving while it plays, and its title in the accent ([TrackRow]))
    val now = LocalNowPlaying.current
    val active = now?.matches(it) == true
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick, onLong = onMore).padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Art(it.image, Modifier.size(46.dp), RoundedCornerShape(13.dp), px = 160)
            if (active) {
                Box(Modifier.size(46.dp).background(Color(0x73000000), RoundedCornerShape(13.dp)))
                PlayingBars(now!!.playing, Color.White, Modifier.size(46.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
            // (a file that can't be played now: both lines in the faint colour, the row otherwise as it is)
            BasicText(it.title, style = Type.rowTitle.copy(color = when { gone -> look.text3; active -> look.accent; else -> look.text }), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(it.subtitle, Modifier.padding(top = 3.5.dp), style = Type.rowSub.copy(color = if (gone) look.text3 else look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (liked) Icon(BIcon.CHECK, look.accent, Modifier.size(24.dp), size = 16f)
        // (old sourceBadgeView: the source's colour at 22 % (14 % light) inside, 36 % on the rim, its icon at 12.5dp)
        // (b97, user 12-12 "위에건 유튜브 뮤직인데 스포티 로고로 뜸": each entry's own source; YouTube Music's red play mark)
        val col = when (badge) { Source.LOCAL -> look.accent; Source.YTM -> SharedPages.YTM_RED; else -> SharedPages.SPOTIFY_GREEN }
        Box(Modifier.padding(start = 4.dp, end = 2.dp).size(24.dp).background(col.copy(alpha = if (look.dark) 0.22f else 0.14f), CircleShape)
            .border(0.75.dp, col.copy(alpha = 0.36f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(when (badge) { Source.LOCAL -> BIcon.NOTE; Source.YTM -> BIcon.PLAY_SMALL; else -> BIcon.SPOTIFY }, col, Modifier.size(15.dp), size = 12.5f)
        }
        Icon(BIcon.MORE, look.text2, Modifier.size(40.dp).pressable(Press.ICON, onMore), size = 18f)
    }
}

/** Name and description of a new shared playlist ([p] null) or of [p] (old createUnifiedPlaylistDialog / editUnifiedPlaylistDialog). */
@Composable
fun PlaylistForm(m: BrowseModel, p: UnifiedPlaylists.Playlist?, created: (UnifiedPlaylists.Playlist) -> Unit = {}, close: () -> Unit) {
    val pls = m.playlists ?: return
    val look = LocalLook.current
    var name by remember(p?.id) { mutableStateOf(p?.name.orEmpty()) }
    var desc by remember(p?.id) { mutableStateOf(p?.desc.orEmpty()) }
    Sheet(key = "upl_form:" + (p?.id ?: "new"), title = stringResource(if (p == null) R.string.upl_create else R.string.pl_edit), subtitle = "", art = null,
        onClose = close) { dismiss ->
        @Composable fun field(v: String, hint: String, change: (String) -> Unit) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).background(look.chip, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (v.isEmpty()) BasicText(hint, style = TextStyle(fontSize = 16.sp, color = look.text3))
                BasicTextField(v, change, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = look.text),
                    cursorBrush = SolidColor(look.accent))
            }
        }
        field(name, stringResource(R.string.pl_name_hint)) { name = it }
        field(desc, stringResource(R.string.pl_desc_hint)) { desc = it }
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            BasicText(stringResource(R.string.cancel), Modifier.pressable(Press.BUTTON, { dismiss() }).padding(12.dp),
                style = TextStyle(fontSize = 16.sp, color = look.text2))
            BasicText(stringResource(if (p == null) R.string.create else R.string.save), Modifier.pressable(Press.BUTTON, {
                if (name.isNotBlank()) {
                    if (p == null) pls.create(name, desc)?.let { m.menu.say(R.string.pl_created); created(it) }
                    else if (pls.rename(p.id, name, desc)) m.menu.say(R.string.pl_updated)
                    dismiss()
                }
            }).padding(12.dp), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (name.isBlank()) look.text3 else look.accent))
        }
    }
}

/**
 * Adds [pick]'s songs to a shared playlist (old addToUnifiedPlaylistDialog / showAddToPlaylist; user 12-02 "이미 있는
 * 플리에 추가할수 있어야해"): the like taken back (the player's ＋), a new one, the app's playlists with their counts, then
 * my Spotify playlists (sent with the next batch; files on the phone stay in the app). One sheet where 0.20.0 had a
 * sheet and then a dialog.
 */
@Composable
fun SharedPicker(m: BrowseModel, pick: SharePick) {
    val pls = m.playlists ?: return
    val menu = m.menu
    val ctx = LocalContext.current
    val v by pls.version.collectAsState()
    val apps = remember(v) { pls.list() }
    val es = remember(pick) { pick.songs.mapNotNull { UnifiedPlaylists.Entry.fromItem(it) } }
    val sync = m.sync
    val spotify = if (m.loggedIn() && sync != null) rememberLoaded(m.spotify, "upl_pick" to pick.hashCode()) {
        SharedPages.spotifyTargets(m.spotify.page("/me/playlists?limit=50"), m.profile.value?.id.orEmpty(), sync.linkedSpotifyIds())
    } else null
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    fun into(id: String) { if (pls.addEntries(id, es) > 0) menu.say(R.string.upl_added) else menu.say(R.string.action_failed) }
    // (roadmap P2: a song liked in the app; whether its like has gone to Spotify yet, after the song's name)
    val likeLine = if (es.size != 1 || !pls.isLiked(es[0].trackId())) null else when (sync?.likeState(es[0].uri)) {
        com.oneuibook.siren.next.spotify.SpotifySync.LikeSync.WAITING -> stringResource(R.string.like_state_waiting)
        com.oneuibook.siren.next.spotify.SpotifySync.LikeSync.SENT -> stringResource(R.string.like_state_sent)
        else -> stringResource(R.string.like_state_app)
    }
    Sheet(key = "upl_pick:" + pick.hashCode(), title = stringResource(R.string.upl_add_track),
        subtitle = if (likeLine != null) pick.subtitle + " · " + likeLine else pick.subtitle, art = pick.art,
        onClose = { menu.sharing = null; menu.unlike = null }) { dismiss ->
        menu.unlike?.let { un -> SheetRow(stringResource(R.string.unlike), BIcon.HEART) { dismiss(); un() } }
        if (!naming) SheetRow("+ " + stringResource(R.string.upl_create), BIcon.PLUS) { naming = true }
        else NameRow(name, { name = it }) { if (name.isNotBlank()) { dismiss(); pls.create(name.trim(), "")?.let { into(it.id) } } }
        apps.forEach { p -> SheetRow(p.name + "  (" + p.tracks.size + ")", BIcon.LIST, art = p.coverArt().ifEmpty { null }) { dismiss(); into(p.id) } }
        when (spotify) {
            null -> {}
            is Loaded.Ok -> spotify.value.forEach { (id, n) ->
                SheetRow(ctx.getString(R.string.sync_spotify_playlist, n), BIcon.PLAYLIST_GO) {
                    dismiss()
                    val sent = sync!!.addToSpotifyPlaylist(id, es.map { it.uri })
                    val skipped = es.size - sent
                    if (sent == 0) menu.say(R.string.sync_local_only)
                    else menu.say(ctx.getString(R.string.sync_queued, sent) + if (skipped > 0) " " + ctx.getString(R.string.sync_skipped_files, skipped) else "")
                }
            }
            is Loaded.Failed -> {}
            Loaded.Loading -> Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) { Spinner() }
        }
    }
}
