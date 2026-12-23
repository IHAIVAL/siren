package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import java.util.Locale

/** Spotify's side of the recap: its most played songs and artists of a range, and its own recap playlists. */
object RecapSpotify {
    val RANGES = listOf("short_term", "medium_term", "long_term")

    /**
     * Spotify's own recap playlists in the user's library (owner "spotify"): Wrapped, Your Top Songs, On Repeat, Repeat
     * Rewind, Best of (old spotifyRecapPlaylists, names in English, Korean and Japanese).
     */
    fun official(pls: JSONArray?): List<BrowseItem> {
        val out = ArrayList<BrowseItem>()
        if (pls == null) return out
        for (i in 0 until pls.length()) {
            val o = pls.optJSONObject(i) ?: continue
            if (!"spotify".equals(o.optJSONObject("owner")?.optString("id", ""), ignoreCase = true)) continue
            val name = o.optString("name")
            val low = name.lowercase(Locale.US)
            val hit = listOf("top songs", "wrapped", "on repeat", "repeat rewind", "best of").any { it in low } ||
                listOf("인기곡", "리캡", "랩드", "반복 재생", "リピート", "トップソング").any { it in name }
            if (hit) Items.item(o)?.let { out += it.copy(subtitle = "Spotify") }
        }
        return out
    }
}

/** The local recap's time line: hours from one hour, else minutes (at least one). */
fun recapTime(ctx: android.content.Context, ms: Long): String =
    if (ms >= 3_600_000L) ctx.getString(R.string.recap_hours, ms / 3_600_000f)
    else ctx.getString(R.string.recap_mins, maxOf(1, (ms / 60_000L).toInt()))

/**
 * Recap (old RecapPage): Spotify / local switch, the period chips, a hero card, then the top artists (ranked), songs and
 * (local) albums or (Spotify) its own recap playlists. [Route.Recap.local]: open on the local side. While every source is one
 * (통합), or [Route.Recap.all], a page of the app's plays of all of them stands first.
 */
@Composable
fun RecapPage(m: BrowseModel, a: BrowseActions, r: Route.Recap, padding: PaddingValues, root: Boolean = false) {
    val ctx = LocalContext.current
    val all = m.unified || r.all
    var mode by rememberSaveable { mutableIntStateOf(if (all) ALL else if (r.local || !m.loggedIn()) 2 else 0) }
    var period by rememberSaveable { mutableIntStateOf(r.period) }
    // (2.0.0 item 10 T2: Spotify's own history, once brought in; read off the main thread)
    var history by remember { mutableStateOf<RecapStore.ImportInfo?>(null) }
    var years by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(m.refresh) {
        val got = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { RecapStore.importInfo(ctx) to RecapStore.historyYears(ctx) }
        history = got.first; years = got.second
    }
    PageFrame(stringResource(R.string.recap_title), padding, onBack = if (root) null else ({ m.back() }),
        avatar = if (root) ({ AccountButton(m) }) else null, titleExtra = if (mode == 0) ({ WrappedPill() }) else null) {
        item(key = "src") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp)) {
                if (all) {
                    SegPill(stringResource(R.string.recap_every), mode == ALL, Modifier.weight(1f)) { mode = ALL; period = minOf(period, 2) }
                    Spacer(Modifier.width(6.dp))
                }
                SegPill("Spotify", mode == 0, Modifier.weight(1f)) { mode = 0; period = minOf(period, 2) }
                Spacer(Modifier.width(6.dp))
                if (history != null) {
                    SegPill(stringResource(R.string.stats_history), mode == 1, Modifier.weight(1f)) { mode = 1 }
                    Spacer(Modifier.width(6.dp))
                }
                SegPill(stringResource(R.string.recap_local), mode == 2, Modifier.weight(1f)) { mode = 2; period = minOf(period, 2) }
            }
        }
        item(key = "period") {
            val labels = (if (mode == 0) listOf(R.string.chart_short, R.string.chart_medium, R.string.chart_long)
                else listOf(R.string.recap_month, R.string.recap_year, R.string.recap_all)).map { ctx.getString(it) }
            // (the history: this month, this year, all, then each earlier year: "연도별 순위")
            val more = if (mode == 1) years.filter { it != RecapStore.ym().take(4) } else emptyList()
            LazyRow(contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)) {
                (labels + more).forEachIndexed { i, label -> item { Chip(label, i == period) { period = i } } }
            }
        }
        when {
            mode == 2 || mode == ALL -> item(key = "local$mode$period") { LocalRecap(m, a, RecapStore.Period.entries[period], all = mode == ALL) }
            mode == 1 && history != null -> item(key = "history$period") {
                val prefix = when (period) {
                    0 -> RecapStore.ym(); 1 -> RecapStore.ym().take(4); 2 -> null
                    else -> years.filter { it != RecapStore.ym().take(4) }.getOrNull(period - 3)
                }
                HistoryRecap(m, a, prefix, history!!)
            }
            else -> item(key = "spotify$period") { SpotifyRecap(m, a, minOf(period, 2)) }
        }
    }
}

@Composable
private fun SegPill(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(modifier.height(38.dp).pressable(Press.BUTTON, onClick).background(if (on) look.accent else look.chip, SquircleShape)
        .then(if (on) Modifier else Modifier.border(0.8.dp, if (look.dark) Color(0x29FFFFFF) else Color(0x1A000000), SquircleShape)),
        contentAlignment = Alignment.Center) {
        BasicText(label, style = TextStyle(fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            color = if (on) Color.White else look.text, textAlign = TextAlign.Center), maxLines = 1)
    }
}

@Composable
private fun SpotifyRecap(m: BrowseModel, a: BrowseActions, period: Int) {
    val ctx = LocalContext.current
    val liked by m.checks.collectAsState()
    if (!m.loggedIn()) { MessageCard(BIcon.PROFILE, ctx.getString(R.string.connect_message), ctx.getString(R.string.connect_spotify), a::login); return }
    val range = RecapSpotify.RANGES[period]
    // (the library's playlist list is the same saved answer the library uses: no extra request when it is fresh)
    var attempt by remember { mutableIntStateOf(0) }
    val got = rememberLoaded(m.spotify, listOf("recap", range, m.refresh, attempt)) {
        Triple(Items.tracksOf(m.spotify.page("/me/top/tracks?limit=20&time_range=$range"), 20),
            Items.of(m.spotify.page("/me/top/artists?limit=15&time_range=$range")),
            runCatching { RecapSpotify.official(m.spotify.page("/me/playlists?limit=50")) }.getOrDefault(emptyList()))
    }
    when (got) {
        Loaded.Loading -> Skeleton.TrackRows(8)
        is Loaded.Failed -> LoadFailed(got) { attempt++ }
        is Loaded.Ok -> Column {
            val (tracks, artists, pls) = got.value
            LaunchedEffect(tracks) { m.liked.check(tracks.map { it.id }) }
            if (tracks.isEmpty() && artists.isEmpty() && pls.isEmpty()) { MessageCard(BIcon.RECAP, stringResource(R.string.recap_empty)); return@Column }
            val label = stringResource(listOf(R.string.chart_short, R.string.chart_medium, R.string.chart_long)[period])
            HeroCard(stringResource(R.string.recap_spotify), label, ctx.getString(R.string.n_tracks, tracks.size), artists.firstOrNull()?.title.orEmpty())
            // (2.0.0 item 10 T1: Spotify's own weekly stats, in its app only)
            Group(null) { GroupRow(stringResource(R.string.stats_open), BIcon.RECAP, stringResource(R.string.stats_open_path), { SpotifyStats.open(ctx) }) }
            if (pls.isNotEmpty()) {
                SectionTitle(stringResource(R.string.recap_official_playlists))
                val sq = rememberRailDp()
                Rail(pls, sq, 10, key = { it.uri }) { _, p -> CoverCard(p, sq) { m.openItem(p, a) } }
            }
            if (artists.isNotEmpty()) {
                SectionTitle(stringResource(R.string.recap_top_artists))
                RankedCard { artists.forEachIndexed { i, x -> RankedArtistRow(x, i + 1) { m.openItem(x, a) } } }
            }
            if (tracks.isNotEmpty()) {
                SectionTitle(stringResource(R.string.recap_top_tracks))
                TrackCard(tracks, liked, numbered = true) { i -> a.playUris(tracks.map { it.uri }, i) }
            }
        }
    }
}

/** How many of each list a recap shows. */
private const val SHOWN = 15
/** [RecapPage]'s page of every source's plays. */
private const val ALL = 3
/** The place the recap's songs of several sources play from. */
private const val RECAP_URI = "siren:recap"

@Composable
private fun LocalRecap(m: BrowseModel, a: BrowseActions, period: RecapStore.Period, all: Boolean) {
    val ctx = LocalContext.current
    val s = remember(period, all, m.refresh) { RecapStore.summary(ctx, period, localOnly = !all, most = SHOWN) }
    if (s.totalPlays == 0) { MessageCard(BIcon.RECAP, stringResource(R.string.recap_empty)); return }
    SummaryRecap(m, a, s, stringResource(if (all) R.string.recap_every_title else R.string.recap_local))
}

/**
 * Spotify's own history brought in (2.0.0 item 10 T2) with Siren's Spotify plays, the months of [ymPrefix] (null: all):
 * the same cards as the local recap, and how far the history goes.
 */
@Composable
private fun HistoryRecap(m: BrowseModel, a: BrowseActions, ymPrefix: String?, info: RecapStore.ImportInfo) {
    val ctx = LocalContext.current
    var s by remember { mutableStateOf<RecapStore.Summary?>(null) }
    LaunchedEffect(ymPrefix, m.refresh) { s = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { RecapStore.history(ctx, ymPrefix, SHOWN) } }
    val got = s ?: run { Skeleton.TrackRows(8); return }
    Column {
        if (got.totalPlays == 0) MessageCard(BIcon.RECAP, stringResource(R.string.recap_empty))
        else SummaryRecap(m, a, got, stringResource(R.string.stats_history))
        Caption(ctx.getString(R.string.stats_history_span, SpotifyStats.span(info.from, info.until)))
    }
}

/** A recap from the app's counts: the hero card, the top artists (ranked), songs and albums. */
@Composable
private fun SummaryRecap(m: BrowseModel, a: BrowseActions, s: RecapStore.Summary, kicker: String) {
    val ctx = LocalContext.current
    // (no local artist / album pages yet: a search for the name, as the old page did when the device had none)
    fun find(q: String) { m.search.submit(q); m.select(Tab.SEARCH) }
    Column {
        HeroCard(kicker, recapTime(ctx, s.totalMs), ctx.getString(R.string.recap_plays, s.totalPlays),
            s.topArtists.firstOrNull()?.name.orEmpty())
        if (s.topArtists.isNotEmpty()) {
            SectionTitle(stringResource(R.string.recap_top_artists))
            RankedCard {
                s.topArtists.take(SHOWN).forEachIndexed { i, e ->
                    RankedArtistRow(BrowseItem("lartist", e.artist, "lartist:" + e.artist, e.name, ctx.getString(R.string.recap_plays, e.plays), e.art.ifEmpty { null }), i + 1) { find(e.name) }
                }
            }
        }
        if (s.topTracks.isNotEmpty()) {
            SectionTitle(stringResource(R.string.recap_top_tracks))
            val l = s.topTracks.take(SHOWN).map { e ->
                BrowseItem("ltrack", e.id, e.uri, e.name, e.artist + " · " + ctx.getString(R.string.recap_plays, e.plays), e.art.ifEmpty { null }, durationMs = e.durationMs, albumName = e.album)
            }
            // (a song the history only knows by name: searched for; songs of several sources: each played where it is)
            val songs = s.topTracks.take(SHOWN).map { e -> runCatching { UnifiedPlaylists.Entry.fromTrack(Track(TrackId(e.id), e.name, e.artist, e.album, e.durationMs, e.art.ifEmpty { null }), e.uri) }.getOrNull() }
            TrackCard(l, emptySet(), numbered = true) { i -> if (l[i].uri.isEmpty()) find(l[i].title + " " + s.topTracks[i].artist)
                else if (songs[i] != null && songs.filterNotNull().map { it.trackId()?.source }.distinct().size > 1) a.playSongs(songs.filterNotNull(), songs.take(i).count { it != null }, RECAP_URI, kicker, false)
                else a.playUris(l.map { it.uri }.filter { it.isNotEmpty() }, l.take(i).count { it.uri.isNotEmpty() }) }
        }
        if (s.topAlbums.isNotEmpty()) {
            SectionTitle(stringResource(R.string.recap_top_albums))
            val sq = rememberRailDp()
            val albums = s.topAlbums.take(10).map { e -> BrowseItem("album", e.album, "", e.name, e.artist + " · " + ctx.getString(R.string.recap_plays, e.plays), e.art.ifEmpty { null }) }
            Rail(albums, sq, 10, key = { it.title }) { _, x -> CoverCard(x, sq) { find(x.title) } }
        }
    }
}

/** The card the ranked lists sit in (the top songs' card: 26dp corners, 16dp in). */
@Composable
private fun RankedCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(LocalLook.current.card, RoundedCornerShape(26.dp))) { content() }
}

/** A ranked artist row (old Widgets.rankedArtistRow): rank (1–3 in the accent), round photo, name and its line, chevron. */
@Composable
fun RankedArtistRow(it: BrowseItem, rank: Int, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp, 46.dp), contentAlignment = Alignment.Center) {
            BasicText("$rank", style = TextStyle(fontSize = 14.sp, fontWeight = if (rank <= 3) FontWeight.Bold else FontWeight.SemiBold,
                color = if (rank <= 3) look.accent else look.text2))
        }
        Art(it.image, Modifier.padding(start = 6.dp).size(46.dp), CircleShape, px = 160, glyph = BIcon.ARTIST)
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
            BasicText(it.title, style = Type.rowTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(it.subtitle.ifEmpty { stringResource(R.string.artist) }, Modifier.padding(top = 3.5.dp),
                style = Type.rowSub.copy(color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(BIcon.CHEVRON, look.text3, Modifier.size(24.dp), size = 16f)
    }
}

/** The hero card: card colour, a soft accent wash, a hairline; the kicker, a big figure and its line (with the #1 artist). */
@Composable
private fun HeroCard(kicker: String, big: String, sub: String, topArtist: String) {
    val look = LocalLook.current
    val wash = listOf(look.accent.copy(alpha = if (look.dark) .24f else .12f), look.accent.copy(alpha = if (look.dark) .06f else .02f))
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp).drawBehind {
        val r = 24.dp.toPx()
        drawRoundRect(look.card, cornerRadius = CornerRadius(r))
        drawRoundRect(Brush.linearGradient(wash, start = Offset.Zero, end = Offset(size.width * .85f, size.height)), cornerRadius = CornerRadius(r))
        val sw = maxOf(1f, .95.dp.toPx())
        drawRoundRect(if (look.dark) Color(0x2EFFFFFF) else Color(0x1A000000), topLeft = Offset(sw / 2, sw / 2),
            size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw), cornerRadius = CornerRadius(maxOf(0f, r - sw / 2)), style = Stroke(sw))
    }.padding(horizontal = 20.dp, vertical = 18.dp)) {
        BasicText(kicker, style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
        BasicText(big, Modifier.padding(top = 4.dp), style = TextStyle(fontSize = 25.sp, fontWeight = FontWeight.Black, color = look.text))
        BasicText(if (topArtist.isNotEmpty()) "$sub · #1 $topArtist" else sub, Modifier.padding(top = 6.dp),
            style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = look.text2), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Home's recap pill in the big title's row when it is not Wrapped's season (old addRecapPill): accent tint, icon, name. */
@Composable
fun RecapPill(name: Int, onClick: () -> Unit) {
    val look = LocalLook.current
    val label = stringResource(name)
    Row(Modifier.height(32.dp).pressable(Press.BUTTON, onClick).semantics { contentDescription = label }
        .background(look.accent.copy(alpha = if (look.dark) .22f else .12f), CircleShape).padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(BIcon.RECAP, look.accent, Modifier.size(17.dp), size = 15f)
        BasicText(label, Modifier.padding(start = 5.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = look.accent,
            letterSpacing = 0.em), maxLines = 1)
    }
}

/** What home shows after its title: Wrapped's pill in the season (Spotify), else the recap pill when that row is on. */
@Composable
fun HomeTitlePill(m: BrowseModel) {
    if (m.source == Source.SPOTIFY && Wrapped.inSeason()) { WrappedPill(); return }
    if (!m.homePrefs.on("recap")) return
    val local = m.source != Source.SPOTIFY
    RecapPill(if (m.unified) R.string.recap_title else if (local) R.string.recap_local else R.string.recap_spotify) { m.open(Route.Recap(local)) }
}
