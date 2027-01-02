package com.oneuibook.siren.next.desktop.screens.search

import com.oneuibook.siren.next.browse.sourceName
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.oneuibook.siren.next.desktop.design.soft
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.cardLine
import com.oneuibook.siren.next.browse.GenreCover
import com.oneuibook.siren.next.browse.GenreCovers
import com.oneuibook.siren.next.browse.Hit
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.SearchMerge
import com.oneuibook.siren.next.browse.SearchParts
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.browse.SearchShelf
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.SearchTaps
import com.oneuibook.siren.next.browse.SearchUi
import com.oneuibook.siren.next.browse.SourceBadge
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.browse.TAG_GENRES
import com.oneuibook.siren.next.browse.YtmTapNote
import com.oneuibook.siren.next.browse.scopeName
import com.oneuibook.siren.next.browse.songs
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.CardBones
import com.oneuibook.siren.next.desktop.design.Chevron
import com.oneuibook.siren.next.desktop.design.Chip
import com.oneuibook.siren.next.desktop.design.CoverCard
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PLAIN
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Shelf
import com.oneuibook.siren.next.desktop.design.ShelfHead
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.SmallRow
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.clock
import com.oneuibook.siren.next.desktop.design.grid
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.pick
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.desktop.screens.home.ColourTile
import com.oneuibook.siren.next.desktop.screens.home.RowBones
import com.oneuibook.siren.next.desktop.screens.home.isNow
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.menuAnchor
import com.oneuibook.siren.next.ytm.shelves
/** What the search page draws with. [room]: dp of the page between its sides. */
internal class SearchUse(val app: PcApp, val a: BrowseActions, val room: Float, val u: SearchUi, val t: SearchTaps) {
    val m get() = app.browse
    val cols get() = u.ask.cols
    /** A cover says whose it is, where the shelves hold two services'. */
    val marked get() = Source.SPOTIFY in u.ask.from && Source.YTM in u.ask.from
}

private val SIDES = Modifier.padding(horizontal = Sizes.EDGE.dp)

/** Where to look, which opens a menu, and the kinds. */
@Composable
internal fun SearchUse.Filters(s: SearchState) {
    val look = LocalLook.current
    val menus = LocalMenus.current ?: return
    val names = SearchScope.entries.associateWith { stringResource(if (it == SearchScope.LOCAL) R.string.pc_music else scopeName(it)) }
    Row(SIDES.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip(names.getValue(u.ask.scope), false, Modifier.testTag(TAG_SEARCH_SCOPE).menuAnchor("search_scope"),
            lead = if (u.ask.from.isEmpty()) null else ({ SourceMarks(SearchMerge.SHOWN.filter { it in u.ask.from }, 16.dp) }), end = { Chevron(look.text2) }) {
            menus.pop(SearchScope.entries.map { x -> MenuEntry(names.getValue(x), checked = x == u.ask.scope) { s.pick(x) } }, anchor = menus.anchor("search_scope"))
        }
        if (u.kinds.isNotEmpty()) Box(Modifier.size(1.dp, 18.dp).background(look.separator))
        for (k in u.kinds) Chip(stringResource(SearchParts.kindName(k)), u.kind == k, Modifier.testTag(TAG_SEARCH_KIND)) { s.kind = if (s.kind == k) null else k }
    }
}

// ---- nothing typed

/** The recent terms, each with its ✕, and the genres ([genres]; null where none is searched). */
internal fun SearchUse.begin(s: SearchState, genres: GenreCovers?, on: LazyListScope) = with(on) {
    s.run // (the list is cleared, or one is taken off it: read again)
    val past = s.history()
    if (past.isNotEmpty()) {
        item(key = "past") {
            Row(SIDES.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(stringResource(R.string.search_recent), ink(Sizes.SECTION, LocalLook.current.text, STRONG, -0.01f), Modifier.weight(1f))
                WordLink(stringResource(R.string.search_clear_all)) { s.clearHistory() }
            }
        }
        val rows = (past.size + cols - 1) / cols
        items(rows, key = { "recent:" + past[it] }) { i ->
            Row(SIDES, horizontalArrangement = Arrangement.spacedBy(Sizes.EDGE.dp)) {
                for (c in 0 until cols) Box(Modifier.weight(1f)) { past.getOrNull(c * rows + i)?.let { q -> Term(q, BIcon.CLOCK, { s.forget(q) }) { s.submit(q) } } }
            }
        }
    }
    if (genres == null) return@with
    item(key = "genresHead") { ShelfHead(stringResource(R.string.browse_genres), SIDES) }
    val n = maxOf(2, (room / GENRE_W).toInt())
    items((1 until SearchState.QUERIES.size).chunked(n), key = { "genres:" + it[0] }) { row ->
        val names = LocalContext.current.resources.getStringArray(R.array.genres)
        val covers by genres.shown.collectAsState()
        Row(SIDES.testTag(TAG_GENRES).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in row) {
                val (from, to) = SearchState.GENRE_COLORS[i % SearchState.GENRE_COLORS.size]
                ColourTile(names[i], Color(from), Color(to), Modifier.weight(1f).height(84.dp), { GenreCover(covers[i], Modifier.matchParentSize()) { 0f } }) { s.submit(SearchState.QUERIES[i]) }
            }
            repeat(n - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private const val GENRE_W = 190f

/** A term, 36 high: a suggested one, or a recent one with a ✕ that takes it off the list. */
@Composable
private fun Term(q: String, icon: BIcon = BIcon.SEARCH, forget: (() -> Unit)? = null, onClick: () -> Unit) {
    val look = LocalLook.current
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    Row(Modifier.fillMaxWidth().height(36.dp).testTag(TAG_SEARCH_TERM).hoverable(src).hit(onClick, mark = Mark.TABLE).padding(start = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, look.text2, Modifier.size(15.dp))
        Words(q, ink(Sizes.BODY, look.text), Modifier.weight(1f).padding(start = 12.dp, end = 8.dp))
        if (forget != null) IconButton(BIcon.CLOSE, stringResource(R.string.search_forget, q), Modifier.alpha(if (over) 1f else 0.45f), ink = look.text2, size = 10, box = 26, onClick = forget)
    }
}

// ---- while typing

/** The suggested terms, and beside them (under them on a narrow page) the first results. */
internal fun SearchUse.typed(s: SearchState, on: LazyListScope) = with(on) {
    @Composable fun found() {
        for (h in u.liked) HitRow(h)
        u.top?.let { TopRow(it) } ?: if (u.topBone) RowBones(1) else Unit
        for (h in u.songs + if (u.kind == null) u.rows else emptyList()) HitRow(h)
    }
    item(key = "typed") {
        if (cols == 1) Column(SIDES.padding(top = 10.dp)) { u.terms.forEach { q -> Term(q) { s.submit(q) } }; found() }
        else Row(SIDES.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(Sizes.EDGE.dp)) {
            Column(Modifier.weight(1f)) { Term(u.ask.q) { s.submit(u.ask.q) }; u.terms.filter { it != u.ask.q }.forEach { q -> Term(q) { s.submit(q) } } }
            Column(Modifier.weight(if (cols == 3) 2f else 1.4f)) { found() }
        }
    }
    if (u.kind != null) all(on)
    if (u.songBones > 0) item(key = "bones") { RowBones(u.songBones, SIDES) }
}

// ---- a search sent

internal fun SearchUse.results(s: SearchState, on: LazyListScope): Unit = with(on) {
    if (u.nothing) { item(key = "nothing") { Note(stringResource(R.string.no_results), SIDES.padding(top = 18.dp)); if (u.signIn) SignIn() }; return@with }
    if (u.kind != null) {
        item(key = "gap") { Spacer(Modifier.height(16.dp)) }
        all(on)
        if (u.songBones > 0) item(key = "bones") { if (u.kind == SearchKind.SONGS || u.kind == SearchKind.VIDEOS) RowBones(u.songBones, SIDES) else CardBones(room, u.kind == SearchKind.ARTISTS) }
        failed(on)
        return@with
    }
    if (u.liked.isNotEmpty()) {
        item(key = "likedHead") { ShelfHead(stringResource(R.string.lib_liked), SIDES) }
        rows("liked", u.liked, on)
    }
    val card = u.top != null || u.topBone
    item(key = "top") {
        if (cols == 1) Column(SIDES.padding(top = 16.dp)) {
            if (card) TopCard(u.top, Modifier.fillMaxWidth())
            SongsHead(s, Modifier.padding(top = 18.dp))
            u.songs.forEach { HitRow(it) }
            if (u.songBones > 0) RowBones(u.songBones)
        }
        else Row(SIDES.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(Sizes.EDGE.dp)) {
            if (card) Column(Modifier.weight(if (cols == 3) 0.8f else 1f).widthIn(max = 380.dp)) {
                Words(stringResource(R.string.search_top), ink(Sizes.SECTION, LocalLook.current.text, STRONG, -0.01f), Modifier.height(28.dp).padding(top = 2.dp))
                Spacer(Modifier.height(8.dp))
                TopCard(u.top, Modifier.fillMaxWidth())
            }
            Column(Modifier.weight(if (cols == 3) 2f else 1.4f)) {
                SongsHead(s, Modifier)
                Spacer(Modifier.height(8.dp))
                val by = if (cols == 3 || !card) 2 else 1
                val rows = if (by == 1) u.songs.size else minOf(u.songs.size, maxOf(SearchUi.CARD_SONGS, (u.songs.size + 1) / 2))
                Row(horizontalArrangement = Arrangement.spacedBy(Sizes.EDGE.dp)) {
                    for (c in 0 until by) Column(Modifier.weight(1f)) { u.songs.drop(c * rows).take(rows).forEach { HitRow(it) }; if (c == 0 && u.songBones > 0) RowBones(minOf(u.songBones, SearchUi.CARD_SONGS)) }
                }
            }
        }
    }
    failed(on, late = false)
    if (u.signIn) item(key = "signIn") { SignIn() }
    fun videos() {
        if (u.videos.isEmpty()) return
        item(key = "videosHead") { ShelfHead(stringResource(R.string.ytm_videos), SIDES) { s.kind = SearchKind.VIDEOS } }
        rows("video", u.videos, on)
    }
    val alone = u.ask.scope != SearchScope.ALL
    if (alone) videos()
    val (late, own) = u.shelves.partition { it.late }
    val (books, shelves) = own.partition { it.kind == null && !it.shows }
    shelves.forEach { shelf(it, s, on) }
    if (u.shelfBone) item(key = "shelfBone") { Column(Modifier.padding(top = 40.dp)) { CardBones(room, rows = 1) } }
    if (u.episodes.isNotEmpty()) {
        item(key = "episodesHead") { ShelfHead(stringResource(R.string.search_episodes), SIDES) }
        rows("episode", u.episodes, on)
    }
    books.forEach { shelf(it, s, on) }
    // (what only the source that follows has stands under all of the first one's, so nothing moves when it comes)
    late.forEach { shelf(it, s, on) }
    if (!alone) videos()
    failed(on, late = true)
    if (u.ask.scope == SearchScope.YTM && (u.songs.isNotEmpty() || u.videos.isNotEmpty())) item(key = "note") { Note(stringResource(R.string.ytm_search_note), SIDES.padding(top = 22.dp)) }
}

@Composable
private fun SearchUse.SongsHead(s: SearchState, modifier: Modifier) {
    if (u.songs.isEmpty() && u.songBones == 0) return
    Row(modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(stringResource(R.string.songs), ink(Sizes.SECTION, LocalLook.current.text, STRONG, -0.01f), Modifier.weight(1f))
        if (u.allSongs) WordLink(stringResource(R.string.show_all)) { s.kind = SearchKind.SONGS }
    }
}

/** All of the kind picked: songs and videos as rows, the rest as covers down the page. */
private fun SearchUse.all(on: LazyListScope) = with(on) {
    when (u.kind) {
        SearchKind.SONGS, SearchKind.VIDEOS -> rows("row", u.rows, on)
        else -> grid("found", u.rows, room, key = { it.key }) { h, size -> HitCard(h, size) }
    }
}

/** Rows down the page, two beside each other where there is room. */
private fun SearchUse.rows(name: String, l: List<Hit>, on: LazyListScope) {
    val n = minOf(cols, 2)
    on.items(l.chunked(n), key = { name + ":" + it[0].key }) { row ->
        Row(SIDES, horizontalArrangement = Arrangement.spacedBy(Sizes.EDGE.dp)) { for (i in 0 until n) Box(Modifier.weight(1f)) { row.getOrNull(i)?.let { HitRow(it) } } }
    }
}

private fun SearchUse.shelf(x: SearchShelf, s: SearchState, on: LazyListScope) = on.item(key = "shelf:${x.kind}:${x.shows}") {
    Shelf(stringResource(x.kind?.let(SearchParts::kindName) ?: if (x.shows) R.string.lib_shows else R.string.lib_audiobooks), x.hits, room, all = x.kind?.takeIf { it in u.kinds }?.let { k -> { s.kind = k } }) { h, size -> HitCard(h, size) }
}

@Composable
private fun SearchUse.HitCard(h: Hit, size: Float) {
    val x = h.item
    CoverCard(x.title, if (x.isArtist) "" else cardLine(x), x.image, size, if (u.isFaint(h)) Modifier.alpha(FAINT) else Modifier, round = x.isArtist, marks = if (marked) h.marks else emptyList(), menu = pages(h).let { l -> { m.menu.open(x, l) } },
        play = if (h.kind == null) null else ({ t.play(h, shuffle = false) })) { t.tap(h) }
}

/** An earlier term's rows, until the new one's are there. */
private const val FAINT = 0.45f

/** One result as a row: a song or a video plays, the rest opens. */
@Composable
internal fun SearchUse.HitRow(h: Hit) {
    val plays = h.plays
    val x = plays.item
    val song = h.queue != null
    val now by app.store.state.collectAsState()
    val on = song && now.track?.id?.let { isNow(x, it) } == true
    val faint = if (u.isFaint(h)) FAINT else 1f
    val line = SearchParts.line(h, word = u.kind == null && (!song || h.kind != SearchKind.SONGS))
    Column {
        if (song) SmallRow(h.item.title, line, h.item.image, Modifier.testTag(TAG_SEARCH_ROW), now = on, faint = faint, menu = { m.menu.open(x) }, middle = { m.menu.enqueue(a, x, false) }, play = { t.tap(h) }) { over ->
            if (over) IconButton(BIcon.MORE, stringResource(R.string.pc_more), ink = LocalLook.current.text, size = 15, box = 28) { m.menu.open(x) }
            val checks by m.checks.collectAsState()
            if (u.liked.any { it === h } && SearchParts.isLiked(h, checks)) Icon(BIcon.HEART_FILL, LocalLook.current.accent, Modifier.padding(horizontal = 6.dp).size(13.dp))
            if (u.ask.scope == SearchScope.ALL) SourceMarks(h.marks, 15.dp, Modifier.padding(horizontal = 6.dp))
            if (h.item.durationMs > 0) Words(clock(h.item.durationMs), ink(Sizes.SMALL, LocalLook.current.text2), Modifier.padding(end = 4.dp).widthIn(min = 32.dp))
        }
        else Opens(h, line, faint)
        if (plays.src == Source.YTM && song) YtmTapNote(t.ytm, x.id)
    }
}

/** The pages of an album or an artist that several sources have, for its menu. */
@Composable
private fun SearchUse.pages(h: Hit): List<MenuEntry> {
    val names = Source.entries.associateWith { stringResource(R.string.search_open_on, stringResource(sourceName(it))) }
    return SearchParts.pages(h, t, names::getValue)
}

/** An album, an artist or a playlist as a row; a press opens it. */
@Composable
private fun SearchUse.Opens(h: Hit, line: String, faint: Float, big: Boolean = false) {
    val look = LocalLook.current
    val x = h.item
    val side = if (big) 48 else Sizes.ROW_COVER
    Row(Modifier.fillMaxWidth().height(if (big) 60.dp else Sizes.ROW.dp).testTag(TAG_SEARCH_ROW).hit({ t.tap(h) }, mark = Mark.TABLE, menu = pages(h).let { l -> { m.menu.open(x, l) } }).padding(horizontal = 4.dp).alpha(faint), verticalAlignment = Alignment.CenterVertically) {
        Art(x.image, Modifier.size(side.dp), if (x.isArtist) CircleShape else RoundedCornerShape(if (big) 7.dp else 5.dp), px = 160, glyph = if (x.isArtist) BIcon.ARTIST else BIcon.NOTE)
        Column(Modifier.weight(1f).padding(start = if (big) 12.dp else 10.dp, end = 8.dp)) {
            Words(x.title, ink(if (big) 15f else 13.5f, look.text, if (big) STRONG else PLAIN, line = 1.25f))
            Words(line, ink(Sizes.SMALL, look.text2, line = 1.25f))
        }
        if (u.ask.scope == SearchScope.ALL) SourceMarks(h.marks, 15.dp, Modifier.padding(horizontal = 6.dp))
    }
}

/** The top result while typing: a row of its own above the songs. */
@Composable
private fun SearchUse.TopRow(h: Hit) = Opens(h, SearchParts.line(h, word = true), if (u.isFaint(h)) FAINT else 1f, big = true)

/** The top result, large, over its cover's colours. A press opens it (a song plays), ▶ plays it. */
@Composable
private fun SearchUse.TopCard(h: Hit?, modifier: Modifier) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(12.dp)
    if (h == null) { Box(modifier.height(TOP_H.dp).background(look.under, shape)); return }
    val x = h.item
    val two = SearchParts.tint(x.image)
    val song = h.queue != null
    BoxWithConstraints(modifier.height(TOP_H.dp).testTag(TAG_SEARCH_TOP).hit({ t.tap(h) }, mark = Mark.BUTTON, menu = { m.menu.open(h.plays.item) }).clip(shape).background(look.under)
        .then(two?.let { (p, q) -> Modifier.background(Brush.linearGradient(listOf(p.copy(alpha = 0.42f), q.copy(alpha = 0.18f)))) } ?: Modifier).padding(16.dp)) {
        val round = if (x.isArtist) CircleShape else RoundedCornerShape(9.dp)
        val glyph = if (x.isArtist) BIcon.ARTIST else BIcon.NOTE
        @Composable fun says(big: Boolean) {
            Words(x.title, ink(if (big) 22f else 17f, look.text, STRONG, -0.02f, 1.2f), lines = if (big) 2 else 1)
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(SearchParts.line(h, word = true), ink(12.5f, look.text2), Modifier.weight(1f, fill = false))
                if (u.ask.scope == SearchScope.ALL) SourceMarks(h.marks, 15.dp, Modifier.padding(start = 8.dp))
            }
        }
        @Composable fun plays() = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WordButton(stringResource(R.string.play), icon = BIcon.PLAY, main = true) { t.play(h, shuffle = false) }
            if (!song && h.kind != null) IconButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), size = 15, ground = look.text.copy(alpha = 0.07f)) { t.play(h, shuffle = true) }
        }
        // (in a narrow column the words and the buttons stand under the picture)
        if (maxWidth < 300.dp) Column(Modifier.fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Art(x.image, Modifier.size(72.dp), round, px = 320, glyph = glyph)
                Column(Modifier.padding(start = 12.dp)) { says(big = false) }
            }
            Spacer(Modifier.weight(1f))
            plays()
        }
        else Row(verticalAlignment = Alignment.CenterVertically) {
            Art(x.image, Modifier.size((TOP_H - 32).dp), round, px = 640, glyph = glyph)
            Column(Modifier.weight(1f).padding(start = 16.dp).fillMaxHeight()) {
                Spacer(Modifier.weight(1f))
                says(big = true)
                Spacer(Modifier.weight(1f))
                plays()
                if (h.plays.src == Source.YTM && song) YtmTapNote(t.ytm, h.plays.item.id)
            }
        }
    }
}

/** The top card's height: the heads and [SearchUi.CARD_SONGS] rows beside it are as high. */
private const val TOP_H = SearchUi.CARD_SONGS * Sizes.ROW

@Composable
private fun SearchUse.SignIn() = Column(SIDES.padding(top = 14.dp)) {
    Note(stringResource(R.string.ytm_library_signin))
    WordButton(stringResource(R.string.ytm_signin), Modifier.padding(top = 12.dp), main = true) { a.signIn(Source.YTM) }
}

/** A source that did not answer: the others' results stay, and a line under them says which and why. [late]: YouTube Music beside Spotify, under everything; null: both. */
internal fun SearchUse.failed(on: LazyListScope, late: Boolean? = null) {
    if (u.offline && late != true) on.item(key = "offline") { Lost(null, stringResource(R.string.search_offline), true) }
    u.failed.filter { (src, _) -> late == null || (src == Source.YTM && Source.SPOTIFY in u.ask.from) == late }.forEach { (src, f) ->
        on.item(key = "failed:" + src.prefix) { Lost(src, SearchParts.why(src, f), SearchParts.mayAsk(f)) }
    }
}

@Composable
private fun SearchUse.Lost(src: Source?, text: String, retry: Boolean) {
    val look = LocalLook.current
    Row(SIDES.padding(top = 14.dp).fillMaxWidth().background(look.under, RoundedCornerShape(10.dp)).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (src != null) SourceBadge(src, Modifier.size(18.dp))
        Words(text, ink(13f, look.text, line = 1.4f), Modifier.weight(1f).padding(start = if (src != null) 10.dp else 0.dp, end = 10.dp), 3)
        if (retry) WordButton(stringResource(R.string.retry), onClick = t::retry)
    }
}


/** MOCK of 01-02, never merge: the term and its filters in one box, the kinds under a thin line, where it is looked for at the right end. */
@Composable
internal fun SearchUse.Boxed(s: SearchState, title: String) {
    val look = LocalLook.current
    val menus = LocalMenus.current ?: return
    val names = SearchScope.entries.associateWith { stringResource(if (it == SearchScope.LOCAL) R.string.pc_music else scopeName(it)) }
    val form = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    Column(SIDES.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp).background(look.text.copy(alpha = if (look.dark) 0.06f else 0.04f), form).androidx_border(look)) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(start = 18.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            com.oneuibook.siren.next.browse.Icon(com.oneuibook.siren.next.browse.BIcon.SEARCH, look.text2, Modifier.size(20.dp))
            Words(title, ink(22f, if (u.ask.q.isEmpty()) look.text2 else look.text, STRONG, -0.01f), Modifier.weight(1f).padding(start = 12.dp))
            if (u.ask.q.isNotEmpty()) com.oneuibook.siren.next.desktop.design.IconButton(com.oneuibook.siren.next.browse.BIcon.CLOSE, stringResource(R.string.search_clear), ink = look.text2, size = 12, box = 32) { s.type("") }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(look.separator))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (u.kinds.isNotEmpty()) Chip(stringResource(R.string.ytm_home_all), u.kind == null, Modifier) { s.kind = null }
            for (k in u.kinds) Chip(stringResource(SearchParts.kindName(k)), u.kind == k, Modifier.testTag(TAG_SEARCH_KIND)) { s.kind = if (s.kind == k) null else k }
            Spacer(Modifier.weight(1f))
            Chip(names.getValue(u.ask.scope), false, Modifier.testTag(TAG_SEARCH_SCOPE).menuAnchor("search_scope"),
                lead = if (u.ask.from.isEmpty()) null else ({ SourceMarks(SearchMerge.SHOWN.filter { it in u.ask.from }, 16.dp) }), end = { Chevron(look.text2) }) {
                menus.pop(SearchScope.entries.map { x -> MenuEntry(names.getValue(x), checked = x == u.ask.scope) { s.pick(x) } }, anchor = menus.anchor("search_scope"))
            }
        }
    }
}

private fun Modifier.androidx_border(look: com.oneuibook.siren.next.browse.Look) = this.then(androidx.compose.foundation.BorderStroke(1.dp, look.separator).let { androidx.compose.ui.Modifier.border(it, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)) })
