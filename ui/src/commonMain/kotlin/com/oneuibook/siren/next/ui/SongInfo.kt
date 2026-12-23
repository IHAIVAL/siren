package com.oneuibook.siren.next.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.rememberFollow
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

/**
 * The song info (old SongInfoPanel, U1 5; b27 user "곡 정보 패널은 통으로 없어지는거 어디감"): cards in a fixed order,
 * each shown once its data is there and left out when there is none: the artist (picture, genres, follow), the song's
 * other artists, the album, more by the artist, the details, the credits, your plays, your rankings (Siren's own and
 * Spotify's top lists), your most played by the artist, how much of the album you have heard. Spotify answers come
 * through the browse cache (its saved answers, rate limits). A tap on an artist or album leaves the player for its page
 * ([leave]). The look is the queue sheet's: white on the sheet's glass, in soft cards.
 */
@Composable
fun SongInfo(m: Modifier, app: SirenApp, track: Track?, scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
             /** On the phone's sheet: the room under the last card ([PanelPull.foot]), px. */
             foot: () -> Int = { 0 }, leave: () -> Unit) {
    val ctx = LocalContext.current
    var retry by remember { mutableIntStateOf(0) }
    var info by remember(track?.id, retry) { mutableStateOf<Info?>(null) }
    LaunchedEffect(track?.id, retry) {
        val t = track ?: return@LaunchedEffect
        info = withContext(Dispatchers.IO) { runCatching { load(app, ctx, t) }.getOrNull() }
    }
    val i = info
    Column(m.verticalScroll(scroll).footRoom(foot).padding(top = 4.dp, bottom = 16.dp)) {
        if (i == null || track == null) return@Column
        val nav = app.browse
        fun go(r: Route) { leave(); nav.open(r) }
        i.artist?.let { a ->
            Card(stringResource(R.string.np_info_artist)) {
                Row(Modifier.fillMaxWidth().tap { go(Route.Artist(BrowseItem("artist", a.optString("id"), a.optString("uri"), a.optString("name")))) },
                    verticalAlignment = Alignment.CenterVertically) {
                    com.oneuibook.siren.next.browse.Art(Items.image(a, 300), Modifier.size(56.dp), CircleShape, glyph = com.oneuibook.siren.next.browse.BIcon.ARTIST)
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                        Line(a.optString("name"), 18f, true)
                        val g = a.optJSONArray("genres")
                        if (g != null && g.length() > 0) Line((0 until minOf(3, g.length())).joinToString(" · ") { g.optString(it) }, 13f, false)
                    }
                    FollowPill(app, a.optString("id"))
                }
            }
        }
        if (i.featured.isNotEmpty()) Card(stringResource(R.string.np_info_featured)) {
            for (f in i.featured) Row(Modifier.fillMaxWidth().tap { go(Route.Artist(BrowseItem("artist", f.optString("id"), f.optString("uri"), f.optString("name")))) }
                .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Line(f.optString("name"), 16f, true) }
                FollowPill(app, f.optString("id"))
            }
        }
        i.album?.let { al ->
            Card(stringResource(R.string.np_info_album)) {
                Row(Modifier.fillMaxWidth().tap { go(Route.Detail(BrowseItem("album", al.optString("id"), al.optString("uri"), al.optString("name")))) },
                    verticalAlignment = Alignment.CenterVertically) {
                    com.oneuibook.siren.next.browse.Art(Items.image(al, 300), Modifier.size(64.dp), RoundedCornerShape(8.dp))
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                        Line(al.optString("name"), 17f, true)
                        val meta = buildList {
                            when (al.optString("album_type")) {
                                "single" -> add(ctx.getString(R.string.np_type_single))
                                "compilation" -> add(ctx.getString(R.string.np_type_compilation))
                                "album" -> add(ctx.getString(R.string.np_type_album))
                            }
                            al.optString("release_date").take(4).takeIf { it.length == 4 }?.let { add(it) }
                            al.optInt("total_tracks", 0).takeIf { it > 0 }?.let { add(ctx.getString(R.string.n_tracks, it)) }
                        }
                        if (meta.isNotEmpty()) Line(meta.joinToString(" · "), 13f, false)
                    }
                }
            }
        }
        if (i.more.isNotEmpty()) Card(stringResource(R.string.np_info_more_albums, track.artist.split(", ").first())) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (al in i.more) Column(Modifier.width(96.dp).tap {
                    go(Route.Detail(BrowseItem("album", al.optString("id"), al.optString("uri"), al.optString("name"))))
                }) {
                    com.oneuibook.siren.next.browse.Art(Items.image(al, 300), Modifier.size(96.dp), RoundedCornerShape(8.dp))
                    BasicText(al.optString("name"), Modifier.padding(top = 4.dp), style = TextStyle(color = DIM, fontSize = 13.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (i.details.isNotEmpty()) Card(stringResource(R.string.np_info_details)) { for ((l, v) in i.details) Pair(l, v) }
        if (i.label.isNotEmpty() || i.copyrights.isNotEmpty()) Card(stringResource(R.string.np_info_credits)) {
            if (i.label.isNotEmpty()) Pair(stringResource(R.string.np_detail_label), i.label)
            for (c in i.copyrights) BasicText(c, Modifier.padding(top = 4.dp, bottom = 2.dp), style = TextStyle(color = DIM, fontSize = 13.sp))
        }
        i.stats?.takeIf { it.plays > 0 }?.let { st ->
            Card(stringResource(R.string.np_info_mine)) {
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
        }
        if (i.ranks.isNotEmpty()) Card(stringResource(R.string.np_info_rank)) {
            for (r in i.ranks) BasicText(r, Modifier.padding(vertical = 4.dp), style = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
        }
        i.stats?.artistTop?.takeIf { it.size >= 2 }?.let { top ->
            Card(stringResource(R.string.np_info_artist_top, track.artist.split(", ").first())) {
                for ((n, e) in top.withIndex()) Row(Modifier.fillMaxWidth().tap { if (e.uri.startsWith("spotify:")) app.play.playUris(listOf(e.uri), 0) }
                    .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(24.dp)) { Line("${n + 1}", 15f, true) }
                    Box(Modifier.weight(1f)) { Line(e.name, 15f, e.id == track.id.local || e.uri == RecapStore.uriOf(track)) }
                    Line(stringResource(R.string.np_mine_plays, e.plays), 13f, false)
                }
            }
        }
        val st = i.stats
        if (st != null && i.albumSongs.size >= 2) {
            val heard = i.albumSongs.count { (st.albumPlays[it.lowercase(Locale.ROOT)] ?: 0) > 0 }
            if (heard > 0) Card(stringResource(R.string.np_info_album_progress)) {
                Line(stringResource(R.string.np_album_heard, heard, i.albumSongs.size), 15f, true)
                Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(6.dp)) {
                    val r = CornerRadius(size.height / 2f)
                    drawRoundRect(Color(0x29FFFFFF), cornerRadius = r)
                    drawRoundRect(Color(0xE6FFFFFF), size = Size(size.width * heard / i.albumSongs.size, size.height), cornerRadius = r)
                }
                val not = i.albumSongs.filter { (st.albumPlays[it.lowercase(Locale.ROOT)] ?: 0) == 0 }
                if (not.isNotEmpty()) {
                    BasicText(stringResource(R.string.np_album_not_yet), Modifier.padding(top = 12.dp, bottom = 4.dp), style = TextStyle(color = DIM, fontSize = 13.sp))
                    for (n in not.take(5)) BasicText(n, Modifier.padding(vertical = 3.dp), style = TextStyle(color = DIM, fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (i.empty) Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 12.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(stringResource(R.string.np_info_failed), Modifier.weight(1f), style = TextStyle(color = Color(0xCCFFFFFF), fontSize = 15.sp))
            Pill(stringResource(R.string.retry), false) { retry++ }
        }
    }
}

private val DIM = Color(0xB3FFFFFF)

/** Everything the cards show, loaded at once off the main thread. */
private class Info(
    val artist: JSONObject?, val featured: List<JSONObject>, val album: JSONObject?, val more: List<JSONObject>,
    val details: List<Pair<String, String>>, val label: String, val copyrights: List<String>,
    val stats: RecapStore.SongStats?, val ranks: List<String>, val albumSongs: List<String>,
) {
    val empty get() = artist == null && featured.isEmpty() && album == null && more.isEmpty() && details.isEmpty() &&
        label.isEmpty() && copyrights.isEmpty() && (stats?.plays ?: 0) <= 0 && ranks.isEmpty()
}

internal object SongInfoLoad {
    /** The song's entry in its album's track list, with the album's id, date and size put in (as /tracks gives them). */
    fun fromAlbum(album: JSONObject?, id: String): JSONObject? {
        val items = album?.optJSONObject("tracks")?.optJSONArray("items") ?: return null
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            if (o.optString("id") != id) continue
            return JSONObject(o.toString()).put("album", JSONObject().put("id", album.optString("id")).put("name", album.optString("name"))
                .put("release_date", album.optString("release_date")).put("total_tracks", album.optInt("total_tracks", 0)))
        }
        return null
    }
}

private suspend fun load(app: SirenApp, ctx: android.content.Context, t: Track): Info = coroutineScope {
    val s = app.browse.spotify
    fun get(p: String): JSONObject? = runCatching { s.get(p) }.getOrNull()
    val stats = async { runCatching { RecapStore.statsFor(ctx, t) }.getOrNull() }
    // (API diet A8: with the album and artist ids the player gave, the song's own entry is read from its album's list,
    // which the info shows anyway; /tracks is asked only when an id is missing or the album's first page lacks the song)
    val spot = t.id.source == Source.SPOTIFY
    val knownAlbum = if (spot) t.albumId.ifEmpty { null }?.let { get("/albums/$it") } else null
    val tr = if (!spot) null else SongInfoLoad.fromAlbum(knownAlbum, t.id.local)?.takeIf { t.artistId.isNotEmpty() } ?: get("/tracks/${t.id.local}")
    val artists = tr?.optJSONArray("artists")
    // (a YouTube Music song's artist id is YouTube's channel: never asked of Spotify)
    val artistId = t.artistId.takeIf { spot && it.isNotEmpty() } ?: artists?.optJSONObject(0)?.optString("id")?.ifEmpty { null }
    val albumId = tr?.optJSONObject("album")?.optString("id")?.ifEmpty { null }
    val artist = async { artistId?.let { get("/artists/$it") } }
    val more = async { artistId?.let { get("/artists/$it/albums?include_groups=album,single&limit=10") } }
    val album = async { knownAlbum ?: albumId?.let { get("/albums/$it") } }
    // (Spotify's top lists over 4 weeks, 6 months and all time: where this song and its artist are; old fetchSpotifyRanks)
    val ranges = listOf("short_term" to R.string.np_range_short, "medium_term" to R.string.np_range_medium, "long_term" to R.string.np_range_long)
    val spotifyRanks = async {
        if (tr == null) emptyList() else buildList {
            fun idx(o: JSONObject?, id: String?): Int {
                val items = o?.optJSONArray("items") ?: return 0
                for (k in 0 until items.length()) if (items.optJSONObject(k)?.optString("id") == id) return k + 1
                return 0
            }
            for ((r, l) in ranges) idx(get("/me/top/tracks?limit=50&time_range=$r"), t.id.local).takeIf { it > 0 }
                ?.let { add(ctx.getString(R.string.np_rank_spotify_song, it, ctx.getString(l))) }
            if (artistId != null) for ((r, l) in ranges) idx(get("/me/top/artists?limit=50&time_range=$r"), artistId).takeIf { it > 0 }
                ?.let { add(ctx.getString(R.string.np_rank_spotify_artist, t.artist.split(", ").first(), it, ctx.getString(l))) }
        }
    }
    val featured = if (artists != null && artists.length() >= 2) (1 until artists.length()).mapNotNull { artists.optJSONObject(it) } else emptyList()
    val details = buildList {
        if (tr == null) return@buildList
        val rel = tr.optJSONObject("album")?.optString("release_date").orEmpty()
        if (rel.isNotEmpty()) add(ctx.getString(R.string.np_detail_release) to releaseDate(rel))
        val tn = tr.optInt("track_number", 0)
        if (tn > 0) {
            val dn = tr.optInt("disc_number", 1)
            val total = tr.optJSONObject("album")?.optInt("total_tracks", 0) ?: 0
            add(ctx.getString(R.string.np_detail_track) to ((if (dn > 1) ctx.getString(R.string.np_detail_disc, dn) + " · " else "") +
                (if (total > 0) ctx.getString(R.string.np_detail_track_of, tn, total) else "$tn")))
        }
        val ms = tr.optLong("duration_ms", 0L)
        if (ms > 0) { val sec = ms / 1000; add(ctx.getString(R.string.np_file_length) to String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60)) }
        if (tr.optBoolean("explicit", false)) add(ctx.getString(R.string.np_detail_rating) to ctx.getString(R.string.np_detail_explicit))
    }
    val al = album.await()
    val copyrights = buildList {
        val cr = al?.optJSONArray("copyrights") ?: return@buildList
        for (k in 0 until cr.length()) {
            val x = cr.optJSONObject(k) ?: continue
            var text = x.optString("text").trim()
            if (text.isEmpty()) continue
            val sign = if (x.optString("type") == "P") "℗" else "©"
            if (!text.startsWith("©") && !text.startsWith("℗") && !text.startsWith("(C)") && !text.startsWith("(P)")) text = "$sign $text"
            add(text)
        }
    }
    val st = stats.await()
    val ranks = buildList {
        if (st != null) {
            val a = t.artist
            if (st.rankMonth > 0) add(ctx.getString(R.string.np_rank_song_month, st.rankMonth))
            if (st.rankYear > 0) add(ctx.getString(R.string.np_rank_song_year, st.rankYear))
            if (st.artistRankMonth > 0) add(ctx.getString(R.string.np_rank_artist_month, a, st.artistRankMonth))
            if (st.artistRankYear > 0) add(ctx.getString(R.string.np_rank_artist_year, a, st.artistRankYear))
        }
        addAll(spotifyRanks.await())
    }
    val moreList = more.await()?.optJSONArray("items")?.let { items ->
        (0 until items.length()).mapNotNull { items.optJSONObject(it) }.filter { it.optString("uri").isNotEmpty() && it.optString("id") != albumId }.take(10)
    }.orEmpty()
    val songs = al?.optJSONObject("tracks")?.optJSONArray("items")?.let { items -> (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("name") } }.orEmpty()
    Info(artist.await()?.takeIf { it.optString("name").isNotEmpty() }, featured, al?.takeIf { it.optString("name").isNotEmpty() }, moreList,
        details, al?.optString("label").orEmpty(), copyrights, st, ranks, songs)
}

private fun releaseDate(raw: String): String {
    if (raw.length < 10) return raw.take(4)
    return runCatching {
        val d = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(raw)!!
        java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, Locale.getDefault()).format(d)
    }.getOrDefault(raw)
}

/** Old card: white 10 % at 20dp corners, 16dp inside, 16dp from the sides, 12dp apart; its name 13sp semibold, white 60 %. */
@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    // (b42, user "곡정보 패널 좌우 여백 플래토랑 같게": the cards stand as far from the sides as the plateau over them, 8dp; were 16)
    Column(Modifier.fillMaxWidth().padding(start = PANEL_SIDE.dp, end = PANEL_SIDE.dp, bottom = 12.dp).background(Color(0x1AFFFFFF), RoundedCornerShape(20.dp))
        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp)) {
        BasicText(title, Modifier.padding(bottom = 8.dp), style = TextStyle(color = Color(0x99FFFFFF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        content()
    }
}

@Composable
private fun Line(s: String, sp: Float, strong: Boolean) = BasicText(s, style = TextStyle(color = if (strong) Color.White else DIM, fontSize = sp.sp,
    fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A label (112dp) and its value (old pairRow). */
@Composable
private fun Pair(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Box(Modifier.width(112.dp)) { Line(label, 14f, false) }
    BasicText(value, Modifier.weight(1f), style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
}

/** Old pill: 14sp semibold, white 16 % (on: white 90 % with dark ink), 14 × 7dp inside. */
@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.background(if (on) Color(0xE6FFFFFF) else Color(0x29FFFFFF), RoundedCornerShape(50))
    .tap(onClick).padding(horizontal = 14.dp, vertical = 7.dp)) {
    BasicText(text, style = TextStyle(color = if (on) Color(0xFF1C1C1E) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
}

@Composable
private fun FollowPill(app: SirenApp, id: String) {
    if (id.isEmpty()) return
    val f = rememberFollow(app.browse, id)
    Pill(stringResource(if (f.on) R.string.following else R.string.follow), f.on) { f.toggle() }
}

/** Twelve small bars, oldest month first; this month's is brighter (old MonthBars). */
@Composable
private fun MonthBars(months: IntArray) = Canvas(Modifier.fillMaxWidth().height(56.dp)) {
    val max = maxOf(1, months.maxOrNull() ?: 1)
    val gap = 6.dp.toPx()
    val bw = (size.width - gap * (months.size - 1)) / months.size
    val minH = 3.dp.toPx()
    for (k in months.indices) {
        val bh = if (months[k] == 0) minH else maxOf(minH, size.height * months[k] / max)
        drawRoundRect(if (k == months.size - 1) Color(0xF2FFFFFF) else if (months[k] == 0) Color(0x1FFFFFFF) else Color(0x80FFFFFF),
            Offset(k * (bw + gap), size.height - bh), Size(bw, bh), CornerRadius(3.dp.toPx()))
    }
}

/** How far the song info's cards and the queue's rows stand from the sheet's sides: the plateau's own float (b42). */
internal const val PANEL_SIDE = com.oneuibook.siren.next.layout.Layout.QUEUE_SIDE
