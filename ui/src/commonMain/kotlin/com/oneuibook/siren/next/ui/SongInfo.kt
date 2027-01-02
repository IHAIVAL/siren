package com.oneuibook.siren.next.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.DeskSide
import com.oneuibook.siren.next.browse.LocalBrowseActions
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.YtmPages
import com.oneuibook.siren.next.browse.mouseRail
import com.oneuibook.siren.next.browse.playFound
import com.oneuibook.siren.next.browse.rememberFollow
import com.oneuibook.siren.next.browse.rememberSubscribe
import com.oneuibook.siren.next.browse.sourceName
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ytm.Ytm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * The song info (old SongInfoPanel, U1 5; b27 user "곡 정보 패널은 통으로 없어지는거 어디감"): cards in a fixed order, the same
 * for a song of any source (3.16.0, docs/UNIFIED_GAPS_PLAN.md 2; user 12-23 "정보패널 적음"), each shown once its data is
 * there and left out when there is none: the artist (picture, follow, about), the song's other artists, its credits, the
 * album, more by the artist, the details, the file, where else the song is, the label, your plays, your rankings (Siren's
 * own and Spotify's top lists), your most played by the artist, songs and artists like it, your playlists with it, how
 * much of the album you have heard. What fills them is [SongInfoLoad]. A tap on an artist, album or playlist leaves the
 * player for its page ([leave]). The look is the queue sheet's: white on the sheet's glass, in soft cards. [scrolls] false: it is
 * as high as its cards are, in a page that scrolls itself.
 */
@Composable
fun SongInfo(m: Modifier, app: SirenApp, track: Track?, scrolls: Boolean = true, leave: () -> Unit) {
    val ctx = LocalContext.current
    val scroll = rememberScrollState()
    var retry by remember { mutableIntStateOf(0) }
    val load = remember(track?.id, retry) { track?.let { SongInfoLoad(app, ctx, it) } }
    // (nothing for a moment: what is kept comes in at once, the cards that have to be asked for come in after it)
    var started by remember(load) { mutableStateOf(false) }
    var settled by remember(load) { mutableStateOf(false) }
    if (load != null) {
        LaunchedEffect(load) { load.run() }
        LaunchedEffect(load) {
            withTimeoutOrNull(WAIT_MS) { load.parts.first { it.head && (it.done || it.ytm != null || track?.id?.source == Source.SPOTIFY) } }
            started = true
            androidx.compose.runtime.withFrameNanos { }
            settled = true
        }
    }
    Column((if (scrolls) m.softEdges(scroll).verticalScroll(scroll) else m).padding(top = 4.dp, bottom = 16.dp)) {
        if (load == null || track == null || !started) return@Column
        val p by load.parts.collectAsState()
        val cards = remember(p) { load.cards(p) }
        val go = Go(app, LocalBrowseActions.current, leave)
        key(load) {
            About(app, track, cards, go, settled)
            Mine(app, track, p.stats, cards, settled, places = { Places(app, load, p.places, settled) { retry++ } })
            Like(app, load, track, cards, p.lists, go, settled)
            Progress(p.stats, cards.songs, settled)
        }
        if (p.done && cards.none && p.lists.isEmpty() && (p.stats?.plays ?: 0) <= 0) Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 12.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(stringResource(R.string.np_info_failed), Modifier.weight(1f), style = TextStyle(color = LocalInk.current.copy(alpha = 0.8f), fontSize = 15.sp))
            Pill(stringResource(R.string.retry), false) { retry++ }
        }
    }
    if (scrolls) DeskSide(scroll, m)
}

/** How long the panel waits for its first cards before it shows what it has. */
private const val WAIT_MS = 700L

private val DIM: Color @Composable get() = LocalInk.current.copy(alpha = 0.7f)

/** Out of the player to a page; [a]: what plays from here, null where nothing can. */
private class Go(private val app: SirenApp, val a: BrowseActions?, private val leave: () -> Unit) {
    fun to(it: BrowseItem) { leave(); app.browse.openItem(it, a) }
}

/** A card that came in after the others opens in its place; the first ones are simply there. */
@Composable
private fun Shown(there: Boolean, settled: Boolean, content: @Composable () -> Unit) {
    if (!there) return
    val s = remember { MutableTransitionState(!settled) }.apply { targetState = true }
    AnimatedVisibility(s, enter = fadeIn(tween(220)) + expandVertically(tween(260))) { content() }
}

// ---- the song itself

@Composable
private fun About(app: SirenApp, track: Track, c: SongCards, go: Go, settled: Boolean) {
    val name = c.artist?.item?.title ?: track.artist.split(", ").first()
    Shown(c.artist != null, settled) { c.artist?.let { ArtistCard(app, it, go) } }
    Shown(c.featured.isNotEmpty(), settled) {
        Card(stringResource(R.string.np_info_featured)) {
            for (f in c.featured) Row(Modifier.fillMaxWidth().tap { go.to(f) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Line(f.title, 16f, true) }
                if (f.type == "artist") FollowPill(app, f.id)
            }
        }
    }
    Shown(c.credits.isNotEmpty(), settled) {
        Card(stringResource(R.string.np_info_song_credits)) {
            for ((role, names) in c.credits) Pair(role, names)
            if (c.creditsFrom != 0) From(c.creditsFrom)
        }
    }
    Shown(c.album != null, settled) { c.album?.let { AlbumCard(app, it, name, go) } }
    Shown(c.more.isNotEmpty(), settled) {
        Card(stringResource(R.string.np_info_more_albums, name)) {
            Row(rail(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (al in c.more) Column(Modifier.width(96.dp).tap { go.to(al) }) {
                    Art(al.image, Modifier.size(96.dp), RoundedCornerShape(8.dp))
                    BasicText(al.title, Modifier.padding(top = 4.dp), style = TextStyle(color = DIM, fontSize = 13.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    Shown(c.details.isNotEmpty(), settled) { Card(stringResource(R.string.np_info_details)) { for ((l, v) in c.details) Pair(l, v) } }
    Shown(c.file.isNotEmpty(), settled) { Card(stringResource(R.string.np_info_file)) { for ((l, v) in c.file) Pair(l, v) } }
}

@Composable
private fun ArtistCard(app: SirenApp, w: Who, go: Go) = Card(stringResource(R.string.np_info_artist)) {
    Row(Modifier.fillMaxWidth().tap { go.to(w.item) }, verticalAlignment = Alignment.CenterVertically) {
        Art(w.item.image, Modifier.size(56.dp), CircleShape, glyph = BIcon.ARTIST)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Line(w.item.title, 18f, true)
            if (w.line.isNotEmpty()) Line(w.line, 13f, false)
        }
        FollowPill(app, w.spotifyId, w.page)
    }
    Long(w.about)
}

@Composable
private fun AlbumCard(app: SirenApp, r: Record, artist: String, go: Go) = Card(stringResource(R.string.np_info_album)) {
    Row(Modifier.fillMaxWidth().tap { go.to(r.item) }, verticalAlignment = Alignment.CenterVertically) {
        Art(r.item.image, Modifier.size(64.dp), RoundedCornerShape(8.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Line(r.item.title, 17f, true)
            if (r.line.isNotEmpty()) Line(r.line, 13f, false)
        }
    }
    // (the words the album's own page has: Apple Music's, else the ones that came with the song)
    val notes by app.notes.ready.collectAsState()
    val by = r.item.artistName.ifEmpty { if (r.item.type == LocalLibrary.TYPE_ALBUM) r.item.subtitle else "" }.ifEmpty { artist }
    val page = LocalPages.pageUri(r.item, by)
    LaunchedEffect(page) { app.followAlbumPage(page, by, r.item.title, false) }
    Long(notes[MotionStore.pageKey(page)]?.full?.ifEmpty { null } ?: r.about)
}

/** A text of any length: three lines of it, the rest for a tap. */
@Composable
private fun Long(text: String) {
    if (text.isEmpty()) return
    var open by remember(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    BasicText(text, Modifier.fillMaxWidth().padding(top = 12.dp).tap { open = !open }, style = TextStyle(color = DIM, fontSize = 13.sp, lineHeight = 19.sp),
        maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!open) cut = it.hasVisualOverflow })
    if (cut || open) BasicText(stringResource(if (open) R.string.np_less else R.string.np_more), Modifier.tap { open = !open }.padding(top = 6.dp),
        style = TextStyle(color = LocalInk.current, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
}

/** Whose words a card has. */
@Composable
private fun From(name: Int) = BasicText(stringResource(name), Modifier.padding(top = 6.dp), style = TextStyle(color = LocalInk.current.copy(alpha = 0.5f), fontSize = 12.sp))

// ---- where it is

/** "이 곡이 있는 곳": the sources that can play it; what a source has is looked for only on a tap, and a wrong song let go of there. */
@Composable
private fun Places(app: SirenApp, load: SongInfoLoad, places: List<Place>, settled: Boolean, again: () -> Unit) {
    Shown(places.size >= 2, settled) {
        val scope = rememberCoroutineScope()
        Card(stringResource(R.string.np_info_places)) { for (p in places) PlaceRow(app, load, p, scope) }
        // (the sheet of the song's other sources was closed: a song said not to be this one takes what it told with it)
        val sheet = app.browse.menu.elsewhere
        var was by remember { mutableStateOf<Set<Source>?>(null) }
        LaunchedEffect(sheet) {
            val x = load.item ?: return@LaunchedEffect
            val found = places.filter { it.there == There.FOUND && app.browse.elsewhere?.isFound(x, it.source) == true }.mapTo(HashSet()) { it.source }
            if (sheet != null) was = found else if (was?.let { it != found } == true) again()
        }
    }
}

@Composable
private fun PlaceRow(app: SirenApp, load: SongInfoLoad, p: Place, scope: CoroutineScope) {
    val a = LocalBrowseActions.current
    val item = load.item
    var looking by remember(p) { mutableStateOf(false) }
    val off = p.there == There.ABSENT
    val note = when (p.there) {
        There.HERE -> null
        There.FOUND -> stringResource(R.string.np_place_same)
        There.ABSENT -> stringResource(if (p.source == Source.LOCAL) R.string.np_place_no_file else R.string.np_place_none)
        There.UNKNOWN -> if (looking) stringResource(R.string.np_place_looking) else null
    }
    Row(Modifier.fillMaxWidth().then(if (p.there == There.FOUND && item != null) Modifier.tap { app.browse.menu.elsewhere = item } else Modifier).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        SourceMarks(listOf(p.source), 20.dp, Modifier.alpha(if (off) .35f else 1f))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            BasicText(stringResource(sourceName(p.source)), style = TextStyle(color = if (off) LocalInk.current.copy(alpha = 0.4f) else LocalInk.current, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
            if (note != null) BasicText(note, style = TextStyle(color = if (off) LocalInk.current.copy(alpha = 0.4f) else DIM, fontSize = 12.5.sp), maxLines = 1)
        }
        when (p.there) {
            There.HERE -> Line(stringResource(R.string.np_place_playing), 13f, false)
            There.FOUND -> if (a != null && item != null && p.id != null) Pill(stringResource(R.string.np_place_play), false) { a.playFound(item, p.id) }
            There.UNKNOWN -> if (!looking) Pill(stringResource(R.string.np_place_find), false) { looking = true; scope.launch { load.look(p.source); looking = false } }
            There.ABSENT -> {}
        }
    }
}

// ---- yours

@Composable
private fun Mine(app: SirenApp, track: Track, st: RecapStore.SongStats?, c: SongCards, settled: Boolean, places: @Composable () -> Unit) {
    places()
    Shown(c.label.isNotEmpty() || c.copyrights.isNotEmpty(), settled) {
        Card(stringResource(R.string.np_info_credits)) {
            if (c.label.isNotEmpty()) Pair(stringResource(R.string.np_detail_label), c.label)
            for (r in c.copyrights) BasicText(r, Modifier.padding(top = 4.dp, bottom = 2.dp), style = TextStyle(color = DIM, fontSize = 13.sp))
        }
    }
    Shown((st?.plays ?: 0) > 0, settled) { st?.let { Plays(it) } }
    Shown(c.ranks.isNotEmpty(), settled) {
        Card(stringResource(R.string.np_info_rank)) {
            for (r in c.ranks) BasicText(r, Modifier.padding(vertical = 4.dp), style = TextStyle(color = LocalInk.current, fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
        }
    }
    val top = st?.artistTop.orEmpty()
    Shown(top.size >= 2, settled) {
        val a = LocalBrowseActions.current
        val name = stringResource(R.string.np_info_artist_top, track.artist.split(", ").first())
        Card(name) {
            for ((n, e) in top.withIndex()) Row(Modifier.fillMaxWidth().tap { if (e.uri.startsWith("spotify:")) app.play.playUris(listOf(e.uri), 0) else a?.playTop(app, e) }
                .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(24.dp)) { Line("${n + 1}", 15f, true) }
                Box(Modifier.weight(1f)) { Line(e.name, 15f, e.id == track.id.local || e.uri == RecapStore.uriOf(track)) }
                Line(stringResource(R.string.np_mine_plays, e.plays), 13f, false)
            }
        }
    }
}

/** A song of the play history that is not Spotify's ([RecapStore.Entry.uri]: the player's id). */
private fun BrowseActions.playTop(app: SirenApp, e: RecapStore.Entry) {
    val it = when (Source.ofPrefix(e.uri.substringBefore(':'))) {
        Source.YTM -> BrowseItem(Ytm.TYPE_SONG, e.uri.substringAfter(':'), e.uri, e.name, e.artist, e.art.ifEmpty { null }, albumName = e.album, artistName = e.artist)
        Source.LOCAL -> app.library.byId()[e.uri]?.let { com.oneuibook.siren.next.local.LocalLibrary.item(it) }
        else -> null
    } ?: return
    app.browse.openItem(it, this)
}

@Composable
private fun Plays(st: RecapStore.SongStats) = Card(stringResource(R.string.np_info_mine)) {
    Pair(stringResource(R.string.np_mine_plays_label), stringResource(R.string.np_mine_plays, st.plays))
    val mins = (st.listenedMs / 60_000L).toInt()
    Pair(stringResource(R.string.np_mine_time_label),
        if (mins >= 60) stringResource(R.string.np_mine_hm, mins / 60, mins % 60) else stringResource(R.string.np_mine_m, maxOf(1, mins)))
    st.firstYm?.let { ym ->
        val d = runCatching { java.text.SimpleDateFormat("yyyy-MM", Locale.US).parse(ym) }.getOrNull()
        Pair(stringResource(R.string.np_mine_first_label), if (d != null) android.text.format.DateFormat.format(
            android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMM"), d).toString() else ym)
    }
    if (st.lastPlayedAt > 0) Pair(stringResource(R.string.np_mine_last_label), android.text.format.DateUtils.getRelativeTimeSpanString(
        st.lastPlayedAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString())
    BasicText(stringResource(R.string.np_mine_months), Modifier.padding(top = 10.dp, bottom = 6.dp), style = TextStyle(color = DIM, fontSize = 13.sp))
    MonthBars(st.months)
}

@Composable
private fun Progress(st: RecapStore.SongStats?, songs: List<String>, settled: Boolean) {
    val plays = st?.albumPlays.orEmpty()
    fun heard(n: String) = (plays[n.lowercase(Locale.ROOT)] ?: 0) > 0
    val heard = songs.count(::heard)
    Shown(songs.size >= 2 && heard > 0, settled) {
        Card(stringResource(R.string.np_info_album_progress)) {
            Line(stringResource(R.string.np_album_heard, heard, songs.size), 15f, true)
            val ink = LocalInk.current
            Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(6.dp)) {
                val r = CornerRadius(size.height / 2f)
                drawRoundRect(ink.copy(alpha = 0.16f), cornerRadius = r)
                drawRoundRect(ink.copy(alpha = 0.9f), size = Size(size.width * heard / songs.size, size.height), cornerRadius = r)
            }
            val not = songs.filter { !heard(it) }
            if (not.isNotEmpty()) {
                BasicText(stringResource(R.string.np_album_not_yet), Modifier.padding(top = 12.dp, bottom = 4.dp), style = TextStyle(color = DIM, fontSize = 13.sp))
                for (n in not.take(5)) BasicText(n, Modifier.padding(vertical = 3.dp), style = TextStyle(color = DIM, fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---- like it

@Composable
private fun Like(app: SirenApp, load: SongInfoLoad, track: Track, c: SongCards, lists: List<BrowseItem>, go: Go, settled: Boolean) {
    Shown(c.similar.isNotEmpty() && go.a != null, settled) { go.a?.let { Similar(app, load, track, c.similar, it) } }
    Shown(c.alike.isNotEmpty(), settled) {
        Card(stringResource(R.string.np_info_alike)) {
            Row(rail(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (x in c.alike) Column(Modifier.width(76.dp).tap { go.to(x) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Art(x.image, Modifier.size(76.dp), CircleShape, glyph = BIcon.ARTIST)
                    BasicText(x.title, Modifier.padding(top = 6.dp), style = TextStyle(color = LocalInk.current, fontSize = 12.5.sp, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    Shown(lists.isNotEmpty(), settled) { Card(stringResource(R.string.np_info_lists)) { for (x in lists.take(6)) ListRow(x, go) } }
    Shown(c.picks.isNotEmpty(), settled) { Card(stringResource(R.string.np_info_picks)) { for (x in c.picks) ListRow(x, go) } }
}

@Composable
private fun ListRow(x: BrowseItem, go: Go) = Row(Modifier.fillMaxWidth().tap { go.to(x) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
    Art(x.image, Modifier.size(44.dp), RoundedCornerShape(7.dp), glyph = BIcon.PLAYLIST_GO)
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Line(x.title, 15f, true)
        if (x.subtitle.isNotEmpty()) Line(x.subtitle, 12.5f, false)
    }
}

/** A row that goes aside under a finger, and under the PC's mouse. */
@Composable
private fun rail(): Modifier { val s = rememberScrollState(); return Modifier.mouseRail(s).horizontalScroll(s) }

/** Songs like this one, each from where it plays; a tap plays them all from there. */
@Composable
private fun Similar(app: SirenApp, load: SongInfoLoad, track: Track, songs: List<BrowseItem>, a: BrowseActions) {
    val name = stringResource(R.string.np_similar_to, track.title)
    Card(stringResource(R.string.np_info_similar)) {
        Row(rail(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            songs.forEachIndexed { i, s ->
                Column(Modifier.width(96.dp).testTag(TAG_SIMILAR).tap { a.playSongs(songs.mapNotNull { UnifiedPlaylists.Entry.fromItem(it) }, i, "siren:similar", name, false) }) {
                    Box {
                        Art(s.image, Modifier.size(96.dp), RoundedCornerShape(8.dp))
                        Box(Modifier.align(Alignment.TopEnd).padding(5.dp)) { UnifiedLibrary.sourceOf(s)?.let { SourceMarks(listOf(it), 16.dp) } }
                    }
                    BasicText(s.title, Modifier.padding(top = 4.dp), style = TextStyle(color = LocalInk.current, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(s.subtitle, style = TextStyle(color = DIM, fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        val radio = load.radio(a, stringResource(R.string.ytm_radio_name, track.title))
        if (radio != null) Pill(stringResource(R.string.np_radio), false, Modifier.padding(top = 12.dp), radio)
    }
}

internal const val TAG_SIMILAR = "info_similar"

/** Old card: white 10 % at 20dp corners, 16dp inside, 16dp from the sides, 12dp apart; its name 13sp semibold, white 60 %. */
@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    // (b42, user "곡정보 패널 좌우 여백 플래토랑 같게": the cards stand as far from the sides as the plateau over them, 8dp; were 16)
    Column(Modifier.fillMaxWidth().padding(start = PANEL_SIDE.dp, end = PANEL_SIDE.dp, bottom = 12.dp).background(LocalInk.current.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp)) {
        BasicText(title, Modifier.padding(bottom = 8.dp), style = TextStyle(color = LocalInk.current.copy(alpha = 0.6f), fontSize = Type.PART, fontWeight = FontWeight.SemiBold),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        content()
    }
}

@Composable
private fun Line(s: String, sp: Float, strong: Boolean) = BasicText(s, style = TextStyle(color = if (strong) LocalInk.current else DIM, fontSize = sp.sp,
    fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A label (112dp) and its value (old pairRow). */
@Composable
private fun Pair(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    BasicText(label, Modifier.width(112.dp).padding(end = 8.dp), style = TextStyle(color = DIM, fontSize = 14.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    BasicText(value, Modifier.weight(1f), style = TextStyle(color = LocalInk.current, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
}

/** Old pill: 14sp semibold, white 16 % (on: white 90 % with dark ink), 14 × 7dp inside. */
@Composable
private fun Pill(text: String, on: Boolean, m: Modifier = Modifier, onClick: () -> Unit) = Box(m.background(if (on) LocalInk.current.copy(alpha = 0.9f) else LocalInk.current.copy(alpha = 0.16f), RoundedCornerShape(50))
    .tap(onClick).padding(horizontal = 14.dp, vertical = 7.dp)) {
    BasicText(text, style = TextStyle(color = if (on) LocalInk.current.on else LocalInk.current, fontSize = Type.CHIP, fontWeight = FontWeight.SemiBold))
}

/** Follows [spotifyId] on Spotify, or subscribes to [page]'s channel on YouTube Music (signed in there); nothing for others. */
@Composable
private fun FollowPill(app: SirenApp, spotifyId: String, page: YtmPages.Page? = null) {
    val f = if (spotifyId.isNotEmpty()) rememberFollow(app.browse, spotifyId) else rememberSubscribe(app.browse, "info:" + page?.channelId, page)
    if (f != null) Pill(stringResource(if (f.on) f.labelOn else f.label), f.on) { f.toggle() }
}

/** Twelve small bars, oldest month first; this month's is brighter (old MonthBars). */
@Composable
private fun MonthBars(months: IntArray, ink: Color = LocalInk.current) = Canvas(Modifier.fillMaxWidth().height(56.dp)) {
    val max = maxOf(1, months.maxOrNull() ?: 1)
    val gap = 6.dp.toPx()
    val bw = (size.width - gap * (months.size - 1)) / months.size
    val minH = 3.dp.toPx()
    for (k in months.indices) {
        val bh = if (months[k] == 0) minH else maxOf(minH, size.height * months[k] / max)
        drawRoundRect(if (k == months.size - 1) ink.copy(alpha = 0.95f) else if (months[k] == 0) ink.copy(alpha = 0.12f) else ink.copy(alpha = 0.5f),
            Offset(k * (bw + gap), size.height - bh), Size(bw, bh), CornerRadius(3.dp.toPx()))
    }
}

/** How far the song info's cards and the queue's rows stand from the sheet's sides: the plateau's own float (b42). */
internal const val PANEL_SIDE = com.oneuibook.siren.next.layout.Layout.QUEUE_SIDE
