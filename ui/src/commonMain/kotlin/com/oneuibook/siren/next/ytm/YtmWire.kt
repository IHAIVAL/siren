package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.YtmDetail as CoreDetail
import com.oneuibook.siren.next.core.ffi.YtmFacts as CoreFacts
import com.oneuibook.siren.next.core.ffi.YtmFeed as CoreFeed
import com.oneuibook.siren.next.core.ffi.YtmGroup as CoreGroup
import com.oneuibook.siren.next.core.ffi.YtmItem as CoreItem
import com.oneuibook.siren.next.core.ffi.YtmItems as CoreItems
import com.oneuibook.siren.next.core.ffi.YtmKind as CoreKind
import com.oneuibook.siren.next.core.ffi.YtmLink as CoreLink
import com.oneuibook.siren.next.core.ffi.YtmSearch as CoreSearch
import com.oneuibook.siren.next.core.ffi.YtmShelf as CoreShelf
import com.oneuibook.siren.next.core.ffi.YtmUpNext as CoreUpNext

/* YouTube Music's rows and pages between the app and the core (core/siren-ffi, ytm). */

internal fun YtmKind.wire(): CoreKind = CoreKind.valueOf(name)
private fun CoreKind.app(): YtmKind = YtmKind.valueOf(name)

internal fun YtmItem.wire() = CoreItem(kind.wire(), id.wire(), title.wire(), subtitle.wire(), artist.wire(), album.wire(), albumId.wire(), artistId.wire(),
    thumb.wire(), durationMs, videoType.wire())
private fun CoreItem.app() = YtmItem(kind.app(), id, title, subtitle, artist, album, albumId, artistId, thumb, durationMs, videoType)
internal fun List<CoreItem>.apps(): List<YtmItem> = map { it.app() }
internal fun List<CoreItems>.shelves(): Map<String, List<YtmItem>> = associate { it.title to it.items.apps() }

internal fun CoreSearch.app() = YtmSearch(top?.app(), songs.apps(), videos.apps(), artists.apps(), albums.apps(), playlists.apps())
internal fun CoreDetail.app() = YtmDetail(browseId, kind.app(), title, subtitle, meta, image, artistId, tracks.apps(), shelves.shelves(), artist, moreSongs, channelId, subscribed,
    about, subscribers, listeners, listId, saved, plays, cut, listed, rowsCame.toInt(), greyed.toInt())
internal fun CoreFacts.app() = YtmFacts(song?.app(), artists.map { it.name to it.id }, credits.map { it.role to it.names }, related.songs.apps(), related.playlists.apps(),
    related.artists.apps(), album?.app(), artist?.app())
internal fun CoreUpNext.app() = YtmRadio.Page(songs.apps(), continuation, playlistId)

private fun YtmLink.wire() = CoreLink(title.wire(), browseId.wire(), params.wire(), color)
private fun CoreLink.app() = YtmLink(title, browseId, params, color)

internal fun YtmFeed.wire() = CoreFeed(shelves.map { s -> CoreShelf(s.title.wire(), s.items.map { it.wire() }, s.rows, s.more?.wire()) },
    chips.map { it.wire() }, groups.map { (title, links) -> CoreGroup(title.wire(), links.map { it.wire() }) }, continuation.wire(), came.toUInt())
internal fun CoreFeed.app() = YtmFeed(shelves.map { s -> YtmShelf(s.title, s.items.apps(), s.rows, s.more?.app()) },
    chips.map { it.app() }, groups.map { g -> g.title to g.links.map { it.app() } }, continuation, came.toInt())
