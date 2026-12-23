package com.oneuibook.siren.next.playlist

import android.content.SharedPreferences
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.spotify.LikeQueue
import com.oneuibook.siren.next.spotify.SpotifySync
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmLikes

/**
 * The shared playlists, the app's likes, the batches to Spotify and the ♡'s wait (PORT_PLAN 3.1–3.3), wired once and the
 * same way on the phone and the PC: made after [SirenApp.browse], which is given them. Nothing is sent before [start].
 * [waitMs]: how long Spotify asks to wait; [spotify] and [ytm]: signed in there, and allowed to be written to.
 */
class SharedLikes(app: SirenApp, prefs: SharedPreferences, waitMs: () -> Long, spotify: () -> Boolean, ytm: () -> Boolean,
                  say: (String) -> Unit) {
    private val browse = app.browse
    val playlists = UnifiedPlaylists(app.filesDir, { app.getString(R.string.local_liked) })
    val sync = SpotifySync(app.filesDir, prefs, playlists, { m, p, b -> browse.spotify.change(m, p, b) },
        canSend = { spotify() && waitMs() <= 0 }, limited = { waitMs() > 0 },
        userId = { browse.profile.value?.id }, io = { app.io.execute(it) }, main = { app.main.post(it) })
    val ytmLikes = YtmLikes({ Ytm.catalog }, prefs, { app.io.execute(it) }, signedIn = ytm)
    // the ♡'s likes kept while Spotify asks to wait (old Player.queueLike), sent once it lifts
    private val likes = LikeQueue(prefs, { id, on -> browse.liked.send(id, on) }, waitMs,
        io = { app.io.execute(it) }, later = { ms, f -> app.main.postDelayed(f, ms) },
        tell = { h -> say(if (h != null) app.getString(R.string.like_queued_hours, h.toInt()) else app.getString(R.string.like_queued)) })

    init {
        // (a YouTube Music song's like goes to YouTube Music when signed in; everything else to Spotify's batches as before)
        playlists.sync = object : UnifiedPlaylists.Sync {
            override fun liked(uri: String, on: Boolean) {
                if (uri.startsWith(UnifiedPlaylists.YTM_URI)) ytmLikes.liked(uri.removePrefix(UnifiedPlaylists.YTM_URI), on)
                else sync.liked(uri, on)
            }
            override fun added(playlistId: String, uris: List<String>) {
                val yt = UnifiedPlaylists.YTM_URI
                if (playlistId == UnifiedPlaylists.LIKED_ID) uris.filter { it.startsWith(yt) }.forEach { ytmLikes.liked(it.removePrefix(yt), true) }
                sync.added(playlistId, uris)
            }
            override fun deleted(playlistId: String) = sync.deleted(playlistId)
        }
        browse.playlists = playlists
        browse.sync = sync
        browse.liked.waiting = likes
        browse.liked.held = { id -> sync.pendingLike("spotify:track:$id") }
        // (user 12-11 "♡ 좋아요, ＋ 플리 추가": the songs liked on Spotify become the app's likes, from the liked list the ✓
        // reads anyway: no request of its own; since U4 those liked there later too, and YouTube Music's in the unified mode)
        val likesIn = LikesIn(app.filesDir, prefs, playlists,
            ytm = { Ytm.library.takeIf { it.signedIn }?.liked() },
            takenBack = {
                val yt = UnifiedPlaylists.YTM_URI
                val toYtm = ytmLikes.pending()
                val toSpotify = likes.all()
                fun(uri: String): Boolean = if (uri.startsWith(yt)) toYtm[uri.removePrefix(yt)] == false
                    else sync.pendingLike(uri) == false || toSpotify[uri.substringAfterLast(':')] == false
            },
            sends = sync::enabled)
        browse.likesIn = likesIn
        browse.liked.onWhole = { likesIn.spotify(it) }
        YtmAuth.onSignOut = { app.io.execute { likesIn.ytmOut() } }
    }

    /** The app is awake: what waited goes now, and YouTube Music's likes come in (the unified mode's). */
    fun start() {
        ytmLikes.flush()
        browse.takeYtmLikes()
        likes.schedule()
    }

    /** Online again (roadmap P2): what stopped for no network or a server error goes now, not at the next start. */
    fun onNetworkBack() { likes.onNetworkBack(); sync.onNetworkBack() }
}
