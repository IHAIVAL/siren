package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmFeeds
import com.oneuibook.siren.next.ytm.YtmLink

/*
 * The unified home's rows of recommendations, drawn (docs/UNIFIED_GAPS_PLAN.md §3.2; what they hold: [UnifiedPicks]).
 * Rows of covers fold at the right edge as Spotify home's do ([RailWidth]; user 12-24 "앨범 스크롤할때 늘어나는 그게 없음"); a row
 * with artists or songs in it, and the charts' tiles, stay as they are.
 */

/** A row of covers of several sources, each with its source's mark; null: being read. Empty, there is no row. */
@Composable
internal fun MarkedRail(m: BrowseModel, a: BrowseActions, title: Int, number: Int, all: List<BrowseItem>?, size: Dp) {
    val items = homeCards(m, all) { it }
    if (items?.isEmpty() == true) return
    Column {
        SectionTitle(stringResource(title), number)
        if (items == null) Rail(List(6) { it }, size, scaled = true) { _, _ -> CoverCard(null, size, null) }
        else Rail(items, size, key = { it.uri }, scaled = RailWidth.holdsCovers(items)) { _, it -> MarkedCard(it, size) { m.openItem(it, a) } }
    }
}

/** A cover of a row of several sources: its source's mark at the top corner (an artist's round picture and the app's own have none). */
@Composable
internal fun MarkedCard(it: BrowseItem, size: Dp, onClick: () -> Unit) {
    val from = if (it.isArtist) null else UnifiedLibrary.markOf(it)
    if (from == null) { CoverCard(it, size, onClick); return }
    val tile = rememberTile(it, COVER_CARD_ROUND)
    Box(Modifier.tile(tile)) {
        CoverCard(it, size, tile, null, onClick)
        Box(Modifier.size(size).clipRailCard(LocalRailCard.current, RoundedCornerShape(COVER_CARD_ROUND))) {
            Box(Modifier.atCorner(7.dp).testTag(TAG_CARD_MARK)) { SourceMarks(listOf(from), 20.dp) }
        }
    }
}

/**
 * At the card's top right corner, [gap] from its edges, and in with it as a folding rail narrows the card; on one too narrow
 * for that [gap] from its left edge, cut where the card ends as its words are ([keepRailText]). As large as ever.
 */
private fun Modifier.atCorner(gap: Dp): Modifier = layout { mm, c ->
    val g = gap.roundToPx()
    val p = mm.measure(Constraints())
    layout(c.maxWidth, p.height + g) { p.placeRelative(maxOf(g, c.maxWidth - g - p.width), g) }
}

internal const val TAG_CARD_MARK = "card_mark"

/**
 * 나를 위한 믹스 and 다시 듣기 믹스: the app's own ([own], without a mark; a tap plays them; null: being read) in turn with the
 * services' ([others]), which have their source's mark but on a home of one source ([marks] false).
 */
@Composable
internal fun MixesRow(m: BrowseModel, a: BrowseActions, title: Int, number: Int, own: List<SirenMix>?, others: List<List<BrowseItem>>, size: Dp, marks: Boolean = true) {
    val made = remember(own, others) { UnifiedPicks.inTurn<Any>(listOf(own.orEmpty()) + others) { if (it is SirenMix) it.uri else (it as BrowseItem).uri } }
    val cards = homeCards(m, made) { if (it is SirenMix) BrowseItem("mix", it.kind.id, it.uri, "") else it as BrowseItem }.orEmpty()
    if (cards.isEmpty() && own != null) return
    Column {
        SectionTitle(stringResource(title), number)
        if (own == null) Rail(List(6) { it }, size, scaled = true) { _, _ -> CoverCard(null, size, null) }
        else Rail(cards, size, key = { if (it is SirenMix) it.uri else (it as BrowseItem).uri }, scaled = cards.all { it is SirenMix || RailWidth.isCover(it as BrowseItem) }) { _, it ->
            if (it is SirenMix) {
                val name = mixName(it)
                MixCard(it, name, size) { a.playSongs(it.songs.mapNotNull { s -> UnifiedPlaylists.Entry.fromItem(s.item) }, 0, it.uri, name, false) }
            } else if (marks) MarkedCard(it as BrowseItem, size) { m.openItem(it, a) }
            else CoverCard(it as BrowseItem, size) { m.openItem(it, a) }
        }
    }
}

@Composable
internal fun mixName(x: SirenMix): String = when (x.kind) {
    MixKind.OFTEN -> stringResource(R.string.mix_often)
    MixKind.ARTIST -> stringResource(R.string.mix_artist, x.artist)
    MixKind.MISSED -> stringResource(R.string.mix_missed)
    MixKind.NIGHT -> stringResource(R.string.mix_night)
}

/** What is said of one under its name. */
@Composable
internal fun mixLine(x: SirenMix): String = stringResource(R.string.mix_line, when (x.kind) {
    MixKind.OFTEN -> stringResource(R.string.mix_often_line)
    MixKind.ARTIST -> stringResource(R.string.n_tracks, x.songs.size)
    MixKind.MISSED -> stringResource(R.string.mix_missed_line)
    MixKind.NIGHT -> stringResource(R.string.mix_night_line)
})

/** One of the app's own mixes: three of its covers as a stack on a ground of its own. */
@Composable
private fun MixCard(x: SirenMix, name: String, size: Dp, onClick: () -> Unit) =
    CoverCard(BrowseItem("mix", x.kind.id, x.uri, name, mixLine(x)), size, null, art = { MixArt(x, size) }, onClick)

@Composable
internal fun MixArt(x: SirenMix, size: Dp) {
    val (top, foot) = when (x.kind) {
        MixKind.OFTEN -> Color(0xFF483496) to Color(0xFF181236)
        MixKind.ARTIST -> Color(0xFF60646C) to Color(0xFF1A1C22)
        MixKind.MISSED -> Color(0xFF966034) to Color(0xFF341A16)
        MixKind.NIGHT -> Color(0xFF1E3C82) to Color(0xFF080C28)
    }
    // (whole on a card a folding rail narrows too, which shows the middle of it, as of a cover)
    Box(Modifier.requiredSize(size).background(Brush.verticalGradient(listOf(top, foot)), RoundedCornerShape(16.dp))) {
        // (the front one last; turned about their middles, as they lie in the drawing the user picked)
        for ((i, p) in STACK.withIndex().reversed()) {
            val cover = x.covers.getOrNull(i) ?: continue
            val side = size * p.side
            Art(cover, Modifier.absoluteOffset(size * p.x, size * p.y).size(side).graphicsLayer { rotationZ = p.turn }.shadow(5.dp, RoundedCornerShape(size * 0.05f)), RoundedCornerShape(size * 0.05f), px = 240)
        }
    }
}

private class Lying(val x: Float, val y: Float, val side: Float, val turn: Float)
/** The front cover, then the two behind it; parts of the card's side. */
private val STACK = listOf(Lying(0.22f, 0.07f, 0.56f, 0f), Lying(0.49f, 0.17f, 0.44f, 11f), Lying(0.07f, 0.19f, 0.44f, -13f))

/** 기분에 맞춰: YouTube Music's moods; a tap opens what it has for one. */
@Composable
internal fun MoodsRow(m: BrowseModel, title: Int, number: Int, moods: List<YtmLink>) {
    if (moods.isEmpty()) return
    Column {
        SectionTitle(stringResource(title), number, mark = Source.YTM)
        val rail = rememberLazyListState()
        LazyRow(Modifier.testTag(TAG_MOODS).padding(top = 2.dp, bottom = 2.dp).mouseRail(rail), rail, contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(moods, key = { it.browseId + it.params }) { l -> Chip(l.title, false) { m.open(Route.Listing(l.title, YtmHome.kind(l))) } }
        }
    }
}

internal const val TAG_MOODS = "home_moods"

/** 차트: what the user played most ([mine]: the history has something), and the countries' charts, asked for when opened. */
@Composable
internal fun RankingsRow(m: BrowseModel, title: Int, number: Int, mine: Boolean, size: Dp) {
    class Tile(val name: Int, val from: Color, val to: Color, val open: Route?, val country: String = "")
    val tiles = remember(mine) {
        val month = Tile(R.string.chart_mine_month, Color(0xFF7B5CFF), Color(0xFF3A2A8F), Route.Recap(local = true, all = true, period = 0))
        val year = Tile(R.string.chart_mine_year, Color(0xFFFF9F0A), Color(0xFF9A4B12), Route.Recap(local = true, all = true, period = 1))
        listOf(Tile(R.string.chart_korea, Color(0xFFFF375F), Color(0xFFFF8A65), null, "KR"), Tile(R.string.chart_japan, Color(0xFF32ADE6), Color(0xFF1D4E89), null, "JP"),
            Tile(R.string.chart_world, Color(0xFF32D74B), Color(0xFF12703A), null, YtmFeeds.WORLD)).let { if (mine) listOf(month) + it + year else it }
    }
    Column {
        SectionTitle(stringResource(title), number)
        Rail(tiles, size) { _, t ->
            val name = stringResource(t.name)
            GradientTile(name, t.from, t.to, size) { name.replace('\n', ' ').let { n -> m.open(t.open ?: Route.Listing(n, YtmHome.kind(YtmLink(n, YtmFeeds.CHARTS, t.country)))) } }
        }
    }
}
