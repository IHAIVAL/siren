package com.oneuibook.siren.next.desktop.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.MixArt
import com.oneuibook.siren.next.browse.SirenMix
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.browse.mixLine
import com.oneuibook.siren.next.browse.mixName
import com.oneuibook.siren.next.browse.songs
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.CardBones
import com.oneuibook.siren.next.desktop.design.Chip
import com.oneuibook.siren.next.desktop.design.CoverCard
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Length
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Shelf
import com.oneuibook.siren.next.desktop.design.ShelfHead
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.SmallRow
import com.oneuibook.siren.next.desktop.design.Tile
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.desktop.screens.library.playOf
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.TrackId

/** Songs under each other in one column of a row of them. */
private const val SONGS = 4
/** Where [Songs] stand two and three beside each other, dp of the page between its sides. */
private const val TWO = 560f
private const val THREE = 1000f

/** What a row of home needs to draw itself. [room]: dp of the page between its sides; [marks]: each cover says whose it is. */
@Immutable
internal class HomeUse(val app: PcApp, val a: BrowseActions, val room: Float, val marks: Boolean)

/** A row of covers; null: being read. Empty, there is no row. [all] opens the whole of it. */
@Composable
internal fun HomeUse.Cards(title: String, l: List<BrowseItem>?, all: (() -> Unit)? = null) {
    if (l?.isEmpty() == true) return
    if (l == null) { Waiting(title); return }
    val m = app.browse
    Shelf(title, l, room, all = all) { x, size -> ItemCard(x, size) { m.openItem(x, a) } }
}

/** One of them; ▶ where it can be played as it stands. */
@Composable
internal fun HomeUse.ItemCard(x: BrowseItem, size: Float, line: String = x.subtitle, play: (() -> Unit)? = playOf(app, a, x), open: () -> Unit) {
    val m = app.browse
    CoverCard(x.title, if (x.isArtist) "" else line, x.image, size, round = x.isArtist, marks = if (!marks || x.isArtist) emptyList() else listOfNotNull(UnifiedLibrary.markOf(x)), menu = { m.menu.open(x) }, play = play, onClick = open)
}

@Composable
internal fun HomeUse.Waiting(title: String) = Column {
    ShelfHead(title, Modifier.padding(horizontal = Sizes.EDGE.dp))
    CardBones(room, rows = 1)
}

/** 나를 위한 믹스 and 다시 듣기 믹스: the app's own ([own]; ▶ or a press plays them) in turn with the services' ([others]). */
@Composable
internal fun HomeUse.Mixes(title: String, own: List<SirenMix>?, others: List<List<BrowseItem>>) {
    val cards = remember(own, others) { UnifiedPicks.inTurn<Any>(listOf(own.orEmpty()) + others) { if (it is SirenMix) it.uri else (it as BrowseItem).uri } }
    if (own == null) { Waiting(title); return }
    if (cards.isEmpty()) return
    val m = app.browse
    Shelf(title, cards, room) { x, size ->
        if (x is SirenMix) {
            val name = mixName(x)
            val play = { a.playSongs(x.songs.mapNotNull { s -> UnifiedPlaylists.Entry.fromItem(s.item) }, 0, x.uri, name, false) }
            CoverCard(name, mixLine(x), null, size, play = play, cover = { Box(Modifier.size(size.dp)) { MixArt(x, size.dp) } }, onClick = play)
        } else (x as BrowseItem).let { ItemCard(it, size) { m.openItem(it, a) } }
    }
}

/** Songs, [SONGS] under each other and as many columns as the page holds, the others behind ‹ ›. [play] takes the place of one among them. */
@Composable
internal fun HomeUse.Songs(title: String, l: List<BrowseItem>?, all: (() -> Unit)? = null, play: (Int) -> Unit) {
    if (l?.isEmpty() == true) return
    val rail = rememberLazyListState()
    val n = if (room >= THREE) 3 else if (room >= TWO) 2 else 1
    // (as far apart as the page's side is wide, so a column shows whole or not at all)
    val w = (room - Sizes.EDGE * (n - 1)) / n
    val m = app.browse
    Column {
        ShelfHead(title, Modifier.padding(horizontal = Sizes.EDGE.dp), rail, all)
        if (l == null) Row(Modifier.padding(horizontal = Sizes.EDGE.dp), horizontalArrangement = Arrangement.spacedBy(Sizes.EDGE.dp)) { repeat(n) { RowBones(SONGS, Modifier.width(w.dp)) } }
        else {
            val now by app.store.state.collectAsState()
            val at = now.track?.id
            LazyRow(Modifier.fillMaxWidth(), rail, PaddingValues(horizontal = Sizes.EDGE.dp), horizontalArrangement = Arrangement.spacedBy(Sizes.EDGE.dp)) {
                items((l.size + SONGS - 1) / SONGS) { c ->
                    Column(Modifier.width(w.dp)) {
                        for (i in c * SONGS until minOf(l.size, (c + 1) * SONGS)) {
                            val x = l[i]
                            SmallRow(x.title, x.subtitle, x.image, Modifier.testTag(TAG_HOME_SONG), now = at != null && isNow(x, at), menu = { m.menu.open(x) }, middle = { m.menu.enqueue(a, x, false) }, play = { play(i) }) { over ->
                                if (over) IconButton(BIcon.MORE, stringResource(R.string.pc_more), ink = LocalLook.current.text, size = 15, box = 28) { m.menu.open(x) }
                                else Length(x.durationMs)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** [x] is the song [at]. */
internal fun isNow(x: BrowseItem, at: TrackId): Boolean = x.uri.isNotEmpty() && (x.id == at.value || UnifiedLibrary.sourceOf(x) == at.source && x.id == at.local)

/** Places gone to lately, in flat tiles two rows high; the liked songs as their own red heart. */
@Composable
internal fun HomeUse.Tiles(l: List<BrowseItem>?) {
    if (l?.isEmpty() == true) return
    val m = app.browse
    val n = if (room >= FOUR) 4 else if (room >= 440f) 3 else 2
    val rows = (l ?: List(n * 2) { null }).take(n * 2).chunked(n)
    Column(Modifier.padding(horizontal = Sizes.EDGE.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in rows) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (x in r) {
                if (x == null) Box(Modifier.weight(1f).height(48.dp).background(LocalLook.current.under, RoundedCornerShape(8.dp)))
                else Tile(x.title, Modifier.weight(1f), { m.menu.open(x) }.takeIf { x.type != "liked" }, playOf(app, a, x), { TileArt(x) }) { m.openItem(x, a) }
            }
            repeat(n - r.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private const val FOUR = 760f

/** The liked songs' picture: a white heart on red. */
@Composable
internal fun LikedTile(modifier: Modifier, heart: Int) =
    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFFE92D44), Color(0xFFFF7A50)))), contentAlignment = Alignment.Center) { Icon(BIcon.HEART_FILL, Color.White, Modifier.size(heart.dp)) }

@Composable
private fun TileArt(x: BrowseItem) {
    if (x.type == "liked") LikedTile(Modifier.fillMaxSize(), 20)
    else Art(x.image, Modifier.fillMaxSize(), RectangleShape, px = 160, glyph = if (x.isArtist) BIcon.ARTIST else BIcon.NOTE)
}

/** Moods, or another row of words to press. */
@Composable
internal fun HomeUse.WordsRow(title: String?, l: List<Pair<String, () -> Unit>>, on: Int = -1) {
    if (l.isEmpty()) return
    val rail = rememberLazyListState()
    Column {
        if (title != null) ShelfHead(title, Modifier.padding(horizontal = Sizes.EDGE.dp), rail)
        LazyRow(Modifier.fillMaxWidth(), rail, PaddingValues(horizontal = Sizes.EDGE.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(l) { i, (name, go) -> Chip(name, i == on, onClick = go) }
        }
    }
}

/** A place without a picture of its own, on two colours: a chart. */
internal class Coloured(val name: String, val from: Color, val to: Color, val open: () -> Unit)

@Composable
internal fun HomeUse.Colours(title: String, l: List<Coloured>) = Shelf(title, l, room) { x, size -> ColourTile(x.name, x.from, x.to, Modifier.size(size.dp, (size * 0.6f).dp), onClick = x.open) }

/** A flat tile of two colours with its name at the foot; [end]: a cover in its corner. */
@Composable
internal fun ColourTile(name: String, from: Color, to: Color, modifier: Modifier, cover: @Composable BoxScope.() -> Unit = {}, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(modifier.hit(onClick, mark = Mark.BUTTON).clip(shape).background(Brush.linearGradient(listOf(from, to)))) {
        cover()
        Words(name.replace('\n', ' '), ink(Sizes.BODY + 1f, Color.White, STRONG, line = 1.25f), Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 10.dp), 2)
    }
}

/** Rows of songs that are being read, still. */
@Composable
internal fun RowBones(n: Int, modifier: Modifier = Modifier) {
    val c = LocalLook.current.under
    Column(modifier) {
        repeat(n) {
            Row(Modifier.fillMaxWidth().height(Sizes.ROW.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(Sizes.ROW_COVER.dp).background(c, RoundedCornerShape(5.dp)))
                Column(Modifier.padding(start = 10.dp)) {
                    Box(Modifier.size(150.dp, 10.dp).background(c, RoundedCornerShape(4.dp)))
                    Box(Modifier.padding(top = 6.dp).size(90.dp, 8.dp).background(c, RoundedCornerShape(4.dp)))
                }
            }
        }
    }
}

internal const val TAG_HOME_SONG = "pc_home_song"
