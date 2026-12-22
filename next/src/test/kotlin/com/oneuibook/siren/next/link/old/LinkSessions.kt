package com.oneuibook.siren.next.link.old

import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId

/**
 * [LinkSession]s made from what plays here, and what a remote shows of another device's (plan §5). Pure: no Android,
 * no player, tested in LinkSessionsTest.
 */
object LinkSessions {
    /** Songs kept before the playing one when a long queue is cut to [LinkWire.MAX_SONGS]. */
    const val BEFORE = 20

    fun song(t: Track): LinkSong = LinkSong(t.id.source.prefix, t.id.local, t.title, t.artist, t.album, t.durationMs, t.artUrl.orEmpty(),
        albumId = t.albumId, artistId = t.artistId)

    fun song(s: LocalSong): LinkSong = if (s.ytm != null) LinkSong("ytm", s.ytm, s.title, s.artist, s.albumGroup ?: s.album, s.durationMs, s.art,
        albumId = s.ytmAlbum, artistId = s.ytmArtist)
    else LinkSong("local", s.id.toString(), s.title, s.artist, s.albumGroup ?: s.album, s.durationMs, "", uri = s.uri)

    fun song(e: UnifiedPlaylists.Entry): LinkSong? {
        val src = when { e.local -> "local"; e.ytm -> "ytm"; else -> "spotify" }
        val id = e.id.ifEmpty { e.uri.substringAfterLast(':') }
        if (id.isEmpty()) return null
        return LinkSong(src, id, e.title, e.artist, e.album, e.durationMs, if (e.local) "" else e.art, e.isrc,
            albumId = e.albumUri.substringAfterLast(':', ""), artistId = e.artistUri.substringAfterLast(':', ""), uri = if (e.local) e.uri else "")
    }

    /** The part of a queue of [n] songs that goes with the [index]-th: at most [max], from a few before it. */
    fun window(n: Int, index: Int, max: Int = LinkWire.MAX_SONGS, before: Int = BEFORE): IntRange {
        if (n <= 0) return IntRange.EMPTY
        val i = index.coerceIn(0, n - 1)
        val from = (i - before).coerceAtLeast(0).let { f -> if (n - f < max) (n - max).coerceAtLeast(0).coerceAtMost(f) else f }
        return from until minOf(n, from + max)
    }

    private fun repeatName(r: RepeatMode) = when (r) { RepeatMode.ALL -> "all"; RepeatMode.ONE -> "one"; RepeatMode.OFF -> "off" }
    fun repeatOf(s: String) = when (s) { "all" -> RepeatMode.ALL; "one" -> RepeatMode.ONE; else -> RepeatMode.OFF }

    private fun base(st: PlayerState, owner: String, songs: List<LinkSong>, index: Int, nowWall: Long, nowClock: Long, device: String,
                     radio: Boolean = false, playlistId: String = "", ctx: PlayContext = st.context) = LinkSession(
        owner, ctx.kind.name, ctx.name, ctx.uri.orEmpty(), ctx.artUrl.orEmpty(), playlistId, songs, index,
        st.playback.positionAt(nowClock), st.playback.playing, st.shuffle, repeatName(st.repeat), nowWall, radio, device)

    /**
     * Spotify plays (in Siren's own player, or 폴백 모드's stand-in for its list): the playing song and those after it;
     * the place's uri lets the other device play the whole playlist or album from this song.
     */
    fun spotify(st: PlayerState, nowWall: Long, nowClock: Long, device: String, next: Int = LinkWire.MAX_SONGS - 1): LinkSession? {
        val t = st.track?.takeIf { it.id.source == Source.SPOTIFY } ?: return null
        val songs = listOf(song(t)) + st.upNext.filter { it.id.source == Source.SPOTIFY }.take(next).map(::song)
        return base(st, LinkSession.SPOTIFY, songs, 0, nowWall, nowClock, device)
    }

    /** This phone's player (song files, YouTube Music songs, a song's radio): its queue as it is. */
    fun device(queue: List<LocalSong>, index: Int, st: PlayerState, nowWall: Long, nowClock: Long, device: String, radio: Boolean,
               max: Int = LinkWire.MAX_SONGS, before: Int = BEFORE): LinkSession? {
        if (queue.isEmpty()) return null
        val w = window(queue.size, index, max, before)
        return base(st, LinkSession.DEVICE, queue.slice(w).map(::song), index.coerceIn(0, queue.size - 1) - w.first, nowWall, nowClock, device, radio)
    }

    /** A shared playlist plays: its queue in the order it plays, and which playlist it is. */
    fun mixed(queue: List<UnifiedPlaylists.Entry>, index: Int, playlistId: String, name: String, art: String?, st: PlayerState,
              nowWall: Long, nowClock: Long, device: String, max: Int = LinkWire.MAX_SONGS, before: Int = BEFORE): LinkSession? {
        if (queue.isEmpty()) return null
        val w = window(queue.size, index, max, before)
        val picked = w.mapNotNull { i -> song(queue[i])?.let { i to it } }
        val at = picked.indexOfFirst { it.first == index.coerceIn(0, queue.size - 1) }.coerceAtLeast(0)
        if (picked.isEmpty()) return null
        return base(st, LinkSession.MIXED, picked.map { it.second }, at, nowWall, nowClock, device, playlistId = playlistId,
            ctx = PlayContext(ContextKind.PLAYLIST, name, art, UnifiedPlaylists.URI_PREFIX + playlistId))
    }

    /**
     * [s] with the quality of what [st] plays, for this device's remotes. Not while the two name different songs (a
     * shared playlist on its way to its next song): the last song's figures never go out with the next one.
     */
    fun withQuality(s: LinkSession, st: PlayerState): LinkSession {
        val t = st.track ?: return s.copy(quality = null)
        val x = s.current
        val same = t.id.value == x.src + ":" + x.id || (x.src == "local" && t.id.source == Source.LOCAL && t.title == x.title && t.artist == x.artist)
        return s.copy(quality = if (same) Quality.of(st) else null)
    }

    /** A Spotify list asked for here while this device is another's remote: its songs, from [index], to play over there. */
    fun spotifyList(contextUri: String?, uris: List<String>, index: Int, nowWall: Long, device: String): LinkSession? {
        val ids = uris.map { it.substringAfterLast(':') }
        if (ids.isEmpty()) return null
        val w = window(ids.size, index)
        val kind = when { contextUri?.contains(":album:") == true -> ContextKind.ALBUM; contextUri?.contains(":playlist:") == true -> ContextKind.PLAYLIST; else -> ContextKind.NONE }
        return LinkSession(LinkSession.SPOTIFY, kind.name, "", contextUri.orEmpty(), "", "", w.map { LinkSong("spotify", ids[it], "", "") },
            index.coerceIn(0, ids.size - 1) - w.first, 0, true, false, "off", nowWall, false, device)
    }

    /** On-device songs asked for here while this device is a remote. */
    fun deviceList(list: List<LocalSong>, index: Int, contextKey: String?, title: String?, nowWall: Long, device: String, radio: Boolean = false): LinkSession? {
        if (list.isEmpty()) return null
        val w = window(list.size, index)
        return LinkSession(LinkSession.DEVICE, if (radio) ContextKind.PLAYLIST.name else "", title.orEmpty(), contextKey.orEmpty(), "", "",
            list.slice(w).map(::song), index.coerceIn(0, list.size - 1) - w.first, 0, true, false, "off", nowWall, radio, device)
    }

    /** A shared playlist started here while this device is a remote. */
    fun mixedList(pl: UnifiedPlaylists.Playlist, index: Int, shuffle: Boolean, nowWall: Long, device: String): LinkSession? {
        val s = mixed(pl.tracks, index, pl.id, pl.name, pl.coverArt().ifEmpty { null }, PlayerState(), nowWall, 0, device) ?: return null
        return s.copy(positionMs = 0, playing = true, shuffle = shuffle)
    }

    /**
     * How a song of [peer]'s shows on a remote: a song file of that device is not this one's, so it gets an id of its own
     * (no lyrics, likes or picture of this device's file of the same number are taken for it) unless [mine] says which
     * file of this device it is.
     */
    fun track(s: LinkSong, peer: String, mine: (LinkSong) -> TrackId? = { null }): Track? {
        val id = runCatching {
            when (s.src) {
                "local" -> mine(s) ?: TrackId.of(Source.LOCAL, "link.$peer.${s.id}")
                "ytm" -> TrackId.of(Source.YTM, s.id)
                else -> TrackId.of(Source.SPOTIFY, s.id)
            }
        }.getOrNull() ?: return null
        return Track(id, s.title, s.artist, s.album, s.durationMs, s.art.takeIf { it.isNotEmpty() && s.src != "local" }, albumId = s.albumId, artistId = s.artistId)
    }

    /** [st] as the remote of [peer] shows it: its song, list, place, time, shuffle and repeat; the output is that device. */
    fun view(st: PlayerState, s: LinkSession, peer: Peer, nowWall: Long, nowClock: Long, mine: (LinkSong) -> TrackId? = { null }): PlayerState {
        val tracks = s.songs.map { track(it, peer.id, mine) }
        val t = tracks.getOrNull(s.index)
        val ctx = PlayContext(runCatching { ContextKind.valueOf(s.contextKind) }.getOrDefault(ContextKind.NONE), s.contextName,
            s.contextArt.ifEmpty { null }, s.contextUri.ifEmpty { null })
        val next = tracks.drop(s.index + 1).filterNotNull().take(LinkWire.STATE_NEXT)
        val moved = t != null && t.id != st.track?.id
        val keep = st.track?.takeIf { t != null && it.id == t.id }
        val base = if (moved) st.withTrack(t!!, st.palette, next) else st.copy(track = keep ?: t, upNext = next)
        val seek = if (!moved && kotlin.math.abs(base.playback.positionAt(nowClock) - s.positionAt(nowWall)) > 2500) base.playback.seekMark + 1 else base.playback.seekMark
        return base.copy(
            context = ctx,
            playback = Playback(playing = s.playing, positionMs = s.positionAt(nowWall), reportedAtMs = nowClock, durationMs = t?.durationMs ?: 0, seekMark = seek),
            shuffle = s.shuffle,
            repeat = repeatOf(s.repeat),
            output = OutputDevice(peer.id, peer.name, OutputDevice.Kind.SIREN, peer.form),
            // (as that device last said it: gone with its song, there again once it says the new one's)
            fileQuality = s.quality,
        )
    }
}
