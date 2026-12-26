package com.oneuibook.siren.next.preview

import android.content.Context
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.FeedPicks
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.SpotifyHome
import com.oneuibook.siren.next.browse.UnifiedHome
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.preview.PreviewSong.Why
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmKind

/**
 * The songs of the preview feed (docs/PREVIEW_FEED_PLAN.md 1.2): from the lists the services make for the user and the
 * radios of the songs played most, those not heard, not liked and not shown lately. Spotify is asked through its web player
 * only, never its developer API: at most [LISTS] lists and [RADIOS] radios at a time, most of them kept from the pages that
 * show them. No drawing; off the main thread.
 */
class PreviewPicks(private val m: BrowseModel, private val ctx: Context, private val keep: PreviewKeep) {
    companion object {
        /** The songs brought at a time. */
        const val SONGS = 30
        /** The lists made for the user, and the radios, asked for at a time, of each service. */
        const val LISTS = 3
        const val RADIOS = 2
        private const val OFTEN_MONTHS = 3
        /** A radio starts from one of so many songs played most. */
        private const val SEEDS = 24
        /** One's own song not played for this long is one "오랜만에 듣는 곡". */
        private const val LONG_AGO_MS = 60L * 24 * 60 * 60_000
        /** Spotify's lists of songs new to the user (Discover Weekly, Release Radar): their ids begin so, whatever their name is in the user's language. */
        private const val NEW_SONGS = "37i9dQZEVX"
    }

    /** One list the songs come from. */
    private class Pool(val why: Why, val name: String, val songs: List<BrowseItem>)

    /** Whose songs these are: the mode and the accounts, not readable in the file. */
    fun place(): String = listOf(m.mode.name, if (m.loggedIn()) m.profile.value?.id.orEmpty() else "-", YtmHome.account()).joinToString("|").hashCode().toString(16)

    /** The next [SONGS] songs for [day], none of [but]; the [round]-th time today, from other lists each time. */
    fun read(day: Long = UnifiedPicks.day(), but: List<PreviewSong> = emptyList(), round: Int = 0): List<PreviewSong> {
        val salt = day * 31 + round
        val by = sources().map { if (it == Source.SPOTIFY) spotify(salt) else ytm(salt) }
        val not = Not(day, but)
        // (one of each list in turn, and of each service)
        val lists = by.map { pools -> UnifiedPicks.inTurn(pools.map { p -> p.songs.filter(not::takes).map { PreviewSong(it, p.why, p.name) } }) { it.key } }
        val got = distinct(UnifiedPicks.inTurn(lists) { it.key })
        if (got.isNotEmpty() || m.mode == BrowseMode.SPOTIFY || m.mode == BrowseMode.YTM) return got.take(SONGS)
        return distinct(mine(salt).filter { not.takesMine(it.item) }).take(SONGS)
    }

    private fun sources(): List<Source> = UnifiedLibrary.order(m).filter {
        when (it) {
            Source.SPOTIFY -> m.loggedIn() && (m.mode == BrowseMode.UNIFIED || m.mode == BrowseMode.SPOTIFY)
            Source.YTM -> YtmAuth.signedIn && (m.mode == BrowseMode.UNIFIED || m.mode == BrowseMode.YTM)
            Source.LOCAL -> false
        }
    }

    private fun distinct(l: List<PreviewSong>) = l.distinctBy { it.key }.distinctBy { PreviewSong.nameKey(it.item) }

    /** What is not brought: heard, liked, shown lately, or not wanted; a song is known by its name too, whichever service has it. */
    private inner class Not(private val day: Long, but: List<PreviewSong>) {
        private val heard = RecapStore.summary(ctx, RecapStore.Period.ALL, localOnly = false).topTracks
        private val ids = heard.mapTo(HashSet()) { it.id }
        private val names = heard.mapTo(HashSet()) { PreviewSong.nameKey(it.name, it.artist) }
        private val now = but.mapTo(HashSet()) { it.key } + but.map { PreviewSong.nameKey(it.item) }
        private val liked = m.checks.value

        fun takesMine(it: BrowseItem) = it.title.isNotEmpty() && it.uri !in now && !keep.isHidden(it) && !keep.wasSeen(it.uri, day)
        fun takes(it: BrowseItem): Boolean {
            if (!takesMine(it) || it.image == null) return false
            val key = PreviewSong.nameKey(it)
            val id = if (UnifiedLibrary.sourceOf(it) == Source.YTM) "ytm:" + it.id else "spotify:" + it.id
            return key !in now && key !in names && id !in ids && UnifiedHome.checkOf(it) !in liked
        }
    }

    private fun often(source: Source): List<RecapStore.Entry> =
        RecapStore.often(ctx, RecapStore.months(OFTEN_MONTHS), SEEDS * 10).filter { it.id.startsWith(source.prefix + ":") }.take(SEEDS)

    // ---- Spotify, by its web player

    private fun spotify(salt: Long): List<Pool> {
        val made = m.unifiedHome.picks.spotifyHome(SpotifyHome.MADE).made.filter { it.type == "playlist" }
        val (new, more) = made.partition { it.id.startsWith(NEW_SONGS) }
        val lists = (new + UnifiedPicks.handful(more, salt, LISTS) { it.uri }).take(LISTS)
        val seeds = UnifiedPicks.handful(often(Source.SPOTIFY), salt, RADIOS) { it.id }
        return lists.mapNotNull { l -> songsOf(l.id).ifEmpty { null }?.let { Pool(Why.LIST, l.title, it) } } +
            seeds.mapNotNull { e ->
                val id = runCatching { m.spotify.radio("spotify:track:" + e.id.substringAfter(':')) }.getOrNull() ?: return@mapNotNull null
                songsOf(id).ifEmpty { null }?.let { Pool(Why.RADIO, e.name, it) }
            }
    }

    /** The songs of the playlist [id] that play for this account. */
    private fun songsOf(id: String): List<BrowseItem> =
        runCatching { m.spotify.webOnly("/playlists/$id/items?limit=50") }.getOrNull()?.optJSONArray("items").let { Items.tracksOf(it, 50) }.filter { it.playable != false }

    // ---- YouTube Music

    private fun ytm(salt: Long): List<Pool> {
        YtmKeep.use(ctx.cacheDir)
        val mixes = UnifiedPicks.handful(FeedPicks.of(YtmHome.homeFeedNow()).mixes, salt, LISTS) { it.id }
        val seeds = UnifiedPicks.handful(often(Source.YTM), salt, RADIOS) { it.id }
        fun songs(l: List<com.oneuibook.siren.next.ytm.YtmItem>) = l.filter { it.playable }.map(Ytm::item)
        return mixes.mapNotNull { x -> runCatching { songs(Ytm.catalog.detail(x.id, YtmKind.PLAYLIST).tracks) }.getOrNull()?.ifEmpty { null }?.let { Pool(Why.LIST, x.title, it) } } +
            seeds.mapNotNull { e -> runCatching { songs(Ytm.catalog.radio(e.id.substringAfter(':')).songs) }.getOrNull()?.ifEmpty { null }?.let { Pool(Why.RADIO, e.name, it) } }
    }

    // ---- the user's own files, when no service has anything to bring

    private fun mine(salt: Long): List<PreviewSong> {
        val since = RecapStore.now() - LONG_AGO_MS
        val lately = RecapStore.summary(ctx, RecapStore.Period.ALL, localOnly = true).topTracks.filter { it.lastPlayedAt >= since }.mapTo(HashSet()) { it.id }
        val files = m.local?.songs.orEmpty().filter { it.server == null && !it.twin && it.trackId.value !in lately }
        return UnifiedPicks.handful(files, salt, SONGS * 2) { it.trackId.value }.map { PreviewSong(LocalLibrary.item(it), Why.MINE) }
    }
}
