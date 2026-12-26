package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.ytm.Ytm

/** One of the artists of a song or an album. [uri]: Spotify's; a YouTube Music artist's channel; empty: not known. */
data class ByArtist(val name: String, val uri: String = "")

/** Who an album is by: [line] as it is written, [artists] with the pages they have. */
data class AlbumBy(val line: String, val artists: List<ByArtist>)

/**
 * Whose a song or an album is, as it is shown (user 12-26, "아티스트 둘인데 하나만 뜨넹"): all of its artists.
 * [BrowseItem.artistName] is the first of them alone, which albums are matched and kept by.
 */
object ByLine {
    fun of(l: List<ByArtist>): String = l.joinToString(", ") { it.name }

    /** Under a song's or an album's name. (A YouTube Music row's line can say more than who sings it.) */
    fun of(it: BrowseItem): String = if (Ytm.isYtm(it)) it.artistName.ifEmpty { it.subtitle } else it.subtitle.ifEmpty { it.artistName }

    /**
     * Who the album [item] is by: [own], what the album itself says once it is read; until then what the card that opened
     * it knows; where neither tells them apart, its first artist, or its first song's.
     */
    fun album(item: BrowseItem, songs: List<BrowseItem>, own: List<ByArtist>): AlbumBy {
        val known = own.ifEmpty { item.artists }
        val first = item.artistName.ifEmpty { songs.firstOrNull()?.artistName.orEmpty() }
        val l = known.ifEmpty { if (first.isEmpty()) emptyList() else listOf(ByArtist(first, item.artistUri.takeIf { item.artistName.isNotEmpty() }.orEmpty())) }
        val line = if (known.isEmpty()) first.ifEmpty { item.subtitle } else of(known)
        return AlbumBy(line, l.map { a -> if (a.uri.isNotEmpty()) a else a.copy(uri = songs.firstNotNullOfOrNull { s -> pageOf(s, a.name) }.orEmpty()) }
            .filter { it.uri.isNotEmpty() && it.uri != VARIOUS })
    }

    private fun pageOf(song: BrowseItem, name: String): String? =
        (song.artists.firstOrNull { it.name == name }?.uri ?: song.artistUri.takeIf { song.artistName == name })?.ifEmpty { null }

    /** Whether the song's line [song] names the same people as its album's [album], in whatever order: not said again under each song. */
    fun same(song: String, album: String): Boolean = song.isEmpty() || song == album || names(song) == names(album) || AppleMotion.norm(song).let { it.isNotEmpty() && it == AppleMotion.norm(album) }

    private fun names(line: String): Set<String> = line.split(',').mapNotNullTo(HashSet()) { n -> n.trim().ifEmpty { null }?.let { AppleMotion.norm(it).ifEmpty { it } } }

    /** Spotify's "Various Artists", who have no page. */
    private const val VARIOUS = "spotify:artist:0LyfQWJT6nXafLPZqxe9Of"
}

/** The page of [a], an artist of Spotify's or ([ytm]) of YouTube Music's. */
fun BrowseModel.openArtist(a: ByArtist, ytm: Boolean) =
    if (ytm) openYtm(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.ARTIST, a.uri.substringAfter("ytm:"), a.name))
    else open(Route.Artist(BrowseItem("artist", a.uri.substringAfterLast(':'), a.uri, a.name)))
