package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal const val TAG_SONG_ALBUM = "song_album"
internal const val TAG_SONG_LENGTH = "song_length"

/**
 * What a song's row for a finger ([TrackRow]) says besides, in the liked songs and the playlists beside the tablet's library
 * column (user card 2026-12-27 10:32 KST "② 열 + 재생 막대 + 곡 표"): its [album]'s name, a part of the row ([albumW]), and how
 * long it is. A page that has them asks for them ([songCols]) and gives them to its rows. The PC's table ([TrackTable]) is another
 * thing: its rows are a mouse's.
 */
@Immutable
data class SongCols(val album: Boolean = false, val length: Boolean = false, private val row: () -> Float = ROW) {
    /** How wide the album's name is on this frame, dp: to be read as the row is laid out. */
    fun albumW(): Float = row() * ALBUM_PART

    companion object {
        private val ROW = { 0f }
        val NONE = SongCols()
        /** From rows this wide on, dp. (12-27: the album's from 550, was 560: beside the player's one place the Tab S10+'s page is 555, was 563 at a third) */
        const val LENGTH_FROM = 420f
        const val ALBUM_FROM = 550f
        /** The album's part of the row, and the length's room, dp. */
        const val ALBUM_PART = 0.27f
        const val LENGTH_W = 52f

        /** In rows [w] dp wide; [album]: the page has songs of several albums. */
        fun of(w: Float, album: Boolean): SongCols =
            if (w < LENGTH_FROM) NONE else SongCols(album && w >= ALBUM_FROM, true)
    }
}

/**
 * What the rows of a page have ([SongCols]). Where its cover is beside them ([form]) the page has the room for the length, as
 * an album's has there, and the songs' own column says whether the album's name has it; what only one end of
 * the way there has goes out or comes in on it ([RowWay]).
 */
@Composable
internal fun songCols(form: CoverHeadForm? = null, album: Boolean = true): SongCols {
    if (!LocalPageHead.current.songs) return SongCols.NONE
    val side = form?.side
    val w = if (side != null) minOf(side.listW0, side.listW1).takeIf { it >= SongCols.ALBUM_FROM } ?: maxOf(side.listW0, side.listW1) else 0f
    // (between two of the handle's lines the rows are laid out for the page's width, and composed as they gain or lose a column)
    val row = if (side != null) remember(w) { { w } } else LocalPageWNow.current ?: LocalPageW.current.let { remember(it) { { it } } }
    val cols = if (side != null) SongCols(SongCols.of(w, album).album, true) else byPageW { SongCols.of(it, album) }
    return remember(cols, row) { cols.copy(row = row) }
}

/** The ✓ of a song the user likes, or in a list with columns its room, that they stand under one another. */
@Composable
internal fun LikedMark(liked: Boolean, cols: SongCols, way: RowWay?, say: String? = null) {
    val at = if (cols.length && way != null) way.mark else Modifier
    if (liked) Icon(BIcon.CHECK, LocalLook.current.accent, at.size(24.dp).then(if (say != null) Modifier.semantics { contentDescription = say } else Modifier), size = 16f)
    else if (cols.length) Spacer(at.width(24.dp))
}

/** The album's name in its column. */
@Composable
internal fun AlbumCell(name: String, cols: SongCols, modifier: Modifier = Modifier) =
    BasicText(name, modifier.layout { m, c ->
        val w = cols.albumW().dp.roundToPx().coerceIn(c.minWidth, c.maxWidth)
        val p = m.measure(c.copy(minWidth = w, maxWidth = w))
        layout(p.width, p.height) { p.place(0, 0) }
    }.padding(end = 16.dp).testTag(TAG_SONG_ALBUM), style = Type.rowSub.copy(fontSize = Type.LENGTH, color = LocalLook.current.text2),
        maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The song's length, its end under the others'; nothing where it is not known. */
@Composable
internal fun LengthCell(ms: Long, modifier: Modifier = Modifier) =
    BasicText(if (ms > 0) AlbumHead.length(ms) else "", modifier.padding(start = 8.dp, end = 4.dp).widthIn(min = (SongCols.LENGTH_W - 12f).dp).testTag(TAG_SONG_LENGTH),
        style = Type.rowSub.copy(fontSize = Type.LENGTH, color = LocalLook.current.text2, textAlign = TextAlign.End), maxLines = 1)
