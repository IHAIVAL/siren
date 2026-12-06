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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

    /** "items" since 2026 ("tracks" before); the playlist's own page of entries when the object has none. */
    fun playlist(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        val o = runCatching { s.get("/playlists/${it.id}") }.getOrNull()
        val a = (o?.optJSONObject("items") ?: o?.optJSONObject("tracks"))?.optJSONArray("items")
        if (a != null) return Items.of(a)
        // (Feb 2026: at most 50 per page on /playlists/{id}/items)
        val id = it.id
        return runCatching { Items.of(s.page("/playlists/$id/items?limit=50")) }.getOrElse { Items.of(s.page("/playlists/$id/tracks?limit=50")) }
    }
}

/** Album / playlist / show page: cover, title, its line in the accent, play and shuffle, the songs, count and length. */
@Composable
fun DetailPage(m: BrowseModel, a: BrowseActions, item: BrowseItem, padding: PaddingValues) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val liked by m.liked.ids.collectAsState()
    val got = rememberLoaded(m.spotify, item.uri) { DetailLoad.tracks(m.spotify, item) }
    val tracks = (got as? Loaded.Ok)?.value.orEmpty()
    if (tracks.isNotEmpty()) LaunchedEffect(tracks) { m.liked.check(tracks.filter { it.isTrack }.map { it.id }) }
    fun play(i: Int, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val uris = tracks.map { it.uri }
        if (shuffle) a.playUris(uris.shuffled(), 0) else a.playContext(item.uri, uris.getOrNull(i), uris, i)
    }
    PageFrame(item.title, padding, onBack = { m.back() }) {
        item(key = "head") {
            BoxWithConstraints(Modifier.fillMaxWidth().splitWidth(LocalSplitMove.current)) {
                val s = min(250.dp, maxWidth - 120.dp)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Art(item.bigImage ?: item.image, Modifier.padding(top = 8.dp).size(s).shadow(10.dp, RoundedCornerShape(12.dp)),
                        RoundedCornerShape(12.dp), px = 640)
                    BasicText(item.title, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp),
                        style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = look.text, textAlign = TextAlign.Center), maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    BasicText(item.subtitle, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp),
                        style = TextStyle(fontSize = 18.sp, color = look.accent, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)) {
                        PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) { play(0) }
                        Spacer(Modifier.width(12.dp))
                        PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) { play(0, true) }
                    }
                }
            }
        }
        when (got) {
            Loaded.Loading -> item { Spinner(140) }
            is Loaded.Failed -> item { Caption(ctx.getString(R.string.load_failed)) }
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
}
