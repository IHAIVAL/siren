package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ytm.Ytm

const val TAG_EXPLICIT = "explicit"

/** What a card or a row says of an album or a song besides its name, and whom its menu can look for. */
object CardLine {
    /**
     * An album's kind, where its list says it. Spotify calls an EP a single, and no number of songs makes one out to be an
     * EP here; an album the artist only appears on is of no kind of theirs.
     */
    fun kind(it: BrowseItem): Int? = if (it.type != "album") null else when (it.albumType) {
        "album" -> R.string.np_type_album
        "single" -> R.string.np_type_single
        "compilation" -> R.string.np_type_compilation
        else -> null
    }

    /** The year an album came out, where its list says it. */
    fun year(it: BrowseItem): String = if (it.type != "album") "" else it.releaseDate.take(4).takeIf { y -> y.length == 4 && y.all(Char::isDigit) }.orEmpty()

    /** The artist first (a narrow card cuts the end off), then the kind and the year. What YouTube Music writes stays as it is. */
    fun of(it: BrowseItem, kind: String?): String = listOfNotNull(it.subtitle, kind, year(it)).filter { s -> s.isNotBlank() }.joinToString(" · ")

    /** Who made a song or an album, to be looked for by name: the first of several. Null: nobody is named, or it is another thing. */
    fun maker(it: BrowseItem): String? = when {
        it.isTrack || it.type == "album" || it.type == com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK || ItemMenu.isYtmSong(it) ->
            it.artists.firstOrNull()?.name.orEmpty().ifBlank { it.artistName }
        it.type == Ytm.TYPE_ALBUM -> it.artistName.ifBlank { YtmPages.cardArtist(it.subtitle) }
        else -> null
    }?.trim()?.ifEmpty { null }

    /** "이 아티스트 검색": the search page, looking for [maker] as if the name had been typed. */
    internal fun search(m: BrowseModel, it: BrowseItem, name: String): MenuEntry? = maker(it)?.let { who ->
        MenuEntry(name, BIcon.SEARCH, run = { m.search.submit(who); m.select(Tab.SEARCH) })
    }
}

/** [CardLine.of] in the app's language. */
@Composable
fun cardLine(it: BrowseItem): String = CardLine.of(it, CardLine.kind(it)?.let { k -> stringResource(k) })

/** The small E before the line of a song its list marks as explicit. */
@Composable
internal fun ExplicitMark(modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val say = stringResource(R.string.np_detail_explicit)
    Box(modifier.size(14.dp).testTag(TAG_EXPLICIT).semantics { contentDescription = say }.background(look.text2.copy(alpha = 0.22f), RoundedCornerShape(3.5.dp)), contentAlignment = Alignment.Center) {
        BasicText("E", style = TextStyle(fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, color = look.text2))
    }
}
