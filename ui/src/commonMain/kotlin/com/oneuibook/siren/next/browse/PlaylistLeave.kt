package com.oneuibook.siren.next.browse

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.ui.MenuEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A playlist out of the user's library on Spotify (user's spec of 01-02, 11.4). Spotify knows no other deleting of a playlist:
 * one's own is gone from one's library with it and stays with whoever saved it, and can be brought back on Spotify's account
 * page; somebody else's is only not followed any more (developer.spotify.com, "Playlists", read 01-02). To the user these are
 * two things, so each has its own words, and both are asked first.
 */
internal object PlaylistLeave {
    /** Whose a playlist in the library is. */
    enum class Whose { MINE, THEIRS }

    /** Whose the playlist [id] in the user's library is; null: it is not in it. Off the main thread, or within [SpotifyBrowse.fromMemory]. */
    fun whose(s: SpotifyBrowse, id: String): Whose? {
        val o = SavedLists.playlist(s, id) ?: return null
        val me = s.get("/me").optString("id")
        // (not known is not said to be another's)
        val by = o.optJSONObject("owner")?.optString("id").orEmpty()
        return if (me.isEmpty() || by.isEmpty()) null else if (by == me) Whose.MINE else Whose.THEIRS
    }

    private fun isSpotifys(item: BrowseItem) = item.type == "playlist" && item.uri.startsWith("spotify:playlist:")

    /** The row of [item]'s menu that takes it out; null: it is no playlist of Spotify's in the library, or that is not known yet. */
    @Composable
    fun row(m: BrowseModel, item: BrowseItem): MenuEntry? {
        if (!isSpotifys(item) || !m.loggedIn()) return null
        val ctx = LocalContext.current
        var whose by remember(item.uri) { mutableStateOf(runCatching { m.spotify.fromMemory { whose(m.spotify, item.id) } }.getOrNull()) }
        LaunchedEffect(item.uri) { withContext(Dispatchers.IO) { runCatching { whose(m.spotify, item.id) } }.onSuccess { whose = it } }
        val w = whose ?: return null
        return MenuEntry(stringResource(if (w == Whose.MINE) R.string.spl_delete else R.string.spl_unfollow), BIcon.CLOSE) { ask(m, ctx, item, w) }
    }

    fun ask(m: BrowseModel, ctx: Context, item: BrowseItem, whose: Whose) {
        val mine = whose == Whose.MINE
        val notes = listOfNotNull(ctx.getString(if (mine) R.string.spl_delete_note else R.string.spl_unfollow_note, item.title),
            // (it was made of one of the app's, which has the songs all the same)
            ctx.getString(R.string.spl_delete_copy).takeIf { m.sync?.appPlaylistOf(item.id) != null })
        m.menu.ask(ItemMenu.Ask(ctx.getString(if (mine) R.string.spl_delete_ask else R.string.spl_unfollow_ask), notes.joinToString(" · "), item.image,
            ctx.getString(if (mine) R.string.spl_delete else R.string.spl_unfollow), ctx.getString(R.string.cancel), BIcon.CLOSE) { if (it) leave(m, item, mine) })
    }

    private fun leave(m: BrowseModel, item: BrowseItem, mine: Boolean) {
        m.ui.launch {
            withContext(Dispatchers.IO) { runCatching { m.spotify.change("DELETE", "/me/library?uris=" + SpotifyBrowse.enc(item.uri)) } }.onSuccess {
                m.spotifyEdits.drop(item.uri)
                m.made++
                // (somebody else's can still be looked at; one's own is gone)
                if (mine && (m.stack().lastOrNull() as? Route.Detail)?.item?.uri == item.uri) { m.endEdit(); m.back() }
                m.menu.say(if (mine) R.string.spl_deleted else R.string.spl_unfollowed)
            }.onFailure { e -> m.menu.say(if ((e as? ApiError)?.code in setOf(401, 403)) R.string.pl_relogin_scope else R.string.action_failed) }
        }
    }
}
