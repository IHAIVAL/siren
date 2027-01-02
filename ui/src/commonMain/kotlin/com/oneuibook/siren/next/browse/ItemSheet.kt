package com.oneuibook.siren.next.browse

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.look.glass
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.SirenField
import com.oneuibook.siren.next.ui.fingerDrag
import com.oneuibook.siren.next.ui.tap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.Executor

/** Opens a song's menu (provided by [BrowseHost]; song rows show ⋯ and cards open it on a long press). */
val LocalItemMenu = staticCompositionLocalOf<((BrowseItem) -> Unit)?> { null }

/**
 * A song's menu (old MainActivity.trackMenu in GlassMenu.bottomSheet): play, add to queue, add to playlist, go to album,
 * go to artist, song radio, open in Spotify, share. The cross-source playlist entry comes with the other sources (N11).
 * Holds what is open; [ItemSheet] draws it.
 */
class ItemMenu(private val spotify: SpotifyBrowse, private val io: Executor, private val me: () -> String?) {
    /** The song whose menu is open. */
    var item by mutableStateOf<BrowseItem?>(null)
    /** What the page it was opened on adds under it ([open]). */
    var more: List<MenuEntry> = emptyList()
        private set
    /** The song being added to a playlist (the playlist picker is open). */
    var picking by mutableStateOf<BrowseItem?>(null)
    /** Which of several artists to go to ([ArtistPick]): what they made, and a row for each. */
    class Choice(val title: String, val subtitle: String, val art: String?, val rows: List<MenuEntry>)
    var choosing by mutableStateOf<Choice?>(null)
    /**
     * Songs being added to a shared playlist (old addToUnifiedPlaylistDialog: the app's playlists, then my Spotify ones);
     * one song from its menu or the player's ＋, or a whole album or playlist page.
     */
    var sharing by mutableStateOf<SharePick?>(null)
    /** Songs of this device on their way to another of the user's ([GiveSheet]). */
    var giving by mutableStateOf<GivePick?>(null)
    /** The song whose other sources are shown ([ElsewhereSheet]). */
    var elsewhere by mutableStateOf<BrowseItem?>(null)
    /** The player's ＋ liked the song in the app: the shared picker's first row takes the like back (old addEntries). */
    var unlike by mutableStateOf<(() -> Unit)?>(null)
    /** The queue being saved as a playlist (old saveQueueDialog): the name it is offered under, and the songs. */
    var savingQueue by mutableStateOf<Pair<String, List<String>>?>(null)
    /**
     * Sheets a page opens (its own menus, the shared playlist form), drawn here with the others over the mini player and
     * the tabs ([OverBars]). b57 QA: drawn inside the page they sat under them, the form's fields and Create hidden.
     */
    val portal = androidx.compose.runtime.mutableStateMapOf<String, @Composable () -> Unit>()
    /**
     * A question before a song plays in another's place when only the name matched (roadmap P3, user "이름만 같은 곡은
     * 확인 후 재생"): [Ask.answer] once, false when the sheet is closed without a pick. [Ask.note]: what else a yes does, in a
     * line of its own over the two answers (the one under the title is cut where the sheet ends).
     */
    class Ask(val title: String, val subtitle: String, val art: String?, val yes: String, val no: String, val icon: BIcon = BIcon.PLAY_SMALL, val note: String = "", val answer: (Boolean) -> Unit)
    var asking by mutableStateOf<Ask?>(null)
        private set
    /** Opens [a]; one already open is answered no first (its song is no longer the one playing). */
    fun ask(a: Ask) { answer(false); asking = a }
    fun answer(yes: Boolean) { val a = asking ?: return; asking = null; a.answer(yes) }
    /** A short message at the bottom (old Player.toast); [noticeKey] changes for the same text twice. */
    var notice by mutableStateOf<Int?>(null)
        private set
    var noticeArg by mutableStateOf("")
        private set
    var noticeKey by mutableStateOf(0)
        private set

    /** A notice already worded (a count in it). */
    var noticeText by mutableStateOf<String?>(null)
        private set

    /** What the notice can be answered with (its word, and what it does); it stands longer then. */
    class Answer(@StringRes val word: Int, val run: () -> Unit)
    var answer by mutableStateOf<Answer?>(null)
        private set
    /** The notice is off the screen: nothing of it can be pressed. */
    fun noticeGone() { answer = null }

    fun say(@StringRes text: Int, arg: String = "") { answer = null; noticeText = null; notice = text; noticeArg = arg; noticeKey++ }
    fun say(text: String) { answer = null; noticeText = text; notice = R.string.action_failed; noticeArg = ""; noticeKey++ }
    fun say(@StringRes text: Int, @StringRes word: Int, run: () -> Unit) { say(text); answer = Answer(word, run) }

    fun open(it: BrowseItem, more: List<MenuEntry> = emptyList()) { this.more = more; item = it }
    fun close() { item = null; more = emptyList() }

    fun addToQueue(it: BrowseItem) = io.execute {
        runCatching { spotify.change("POST", "/me/player/queue?uri=" + SpotifyBrowse.enc(it.uri)) }
            .fold({ say(R.string.added_to_queue) }, { say(R.string.action_failed) })
    }

    /** [it] into what plays, right after the playing song or (not [next]) after those put there before, and what came of it said. */
    fun enqueue(a: BrowseActions, it: BrowseItem, next: Boolean) {
        val e = com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(it) ?: return say(R.string.queue_cant)
        when (a.enqueue(e, next)) {
            com.oneuibook.siren.next.core.ffi.Added.YES -> say(if (next) R.string.play_next_added else R.string.added_to_queue)
            com.oneuibook.siren.next.core.ffi.Added.NO -> say(R.string.queue_cant)
            // (Spotify plays its own list: its queue takes the song)
            com.oneuibook.siren.next.core.ffi.Added.BY_SPOTIFY -> addToQueue(it)
            // (another Siren plays and was asked: the link says what came of it)
            com.oneuibook.siren.next.core.ffi.Added.THERE -> Unit
        }
    }

    /** A list's [songs] put into what plays as [enqueue] puts one, in their order; said once. */
    fun enqueueAll(a: BrowseActions, songs: List<BrowseItem>, next: Boolean) {
        val e = songs.mapNotNull { com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(it) }
        when (a.enqueueAll(e, next)) {
            com.oneuibook.siren.next.core.ffi.Added.YES -> say(if (next) R.string.play_next_added else R.string.added_to_queue)
            com.oneuibook.siren.next.core.ffi.Added.THERE -> Unit
            else -> say(R.string.queue_cant)
        }
    }

    /**
     * The signed-in YouTube Music account's playlists: its own, and those of others it keeps, which YouTube Music does not
     * tell apart (it refuses a song for one of those). Its own lists of liked songs and episodes are none.
     */
    fun ytmPlaylists(): List<BrowseItem> = YtmLibraryPages.load(YtmLibraryPages.PLAYLISTS).filter(::takesSongs).map(com.oneuibook.siren.next.ytm.Ytm::item)

    /** The playlists a song can go in: the user's own and the collaborative ones (old addToPlaylistDialog). */
    fun ownPlaylists(): SavedLists.Rows<BrowseItem> {
        val all = SavedLists.playlists(spotify)
        val mine = me().orEmpty()
        return all.of { l ->
            l.mapNotNull { o -> Items.item(o)?.takeIf { p -> mine.isEmpty() || p.ownerId.isEmpty() || p.ownerId == mine || o.optBoolean("collaborative") } }
        }
    }

    fun addTo(playlist: BrowseItem, song: BrowseItem) = io.execute {
        runCatching {
            if (isYtmSong(song)) com.oneuibook.siren.next.ytm.Ytm.library.addToPlaylist(playlist.id, song.id)
            else spotify.change("POST", "/playlists/${playlist.id}/items", JSONObject().put("uris", org.json.JSONArray().put(song.uri)).toString())
        }
            .fold({ say(R.string.pl_added) }, { e -> say(if ((e as? ApiError)?.code in setOf(401, 403)) R.string.pl_relogin_scope else R.string.action_failed) })
    }

    /** A new private playlist [name] with [uris] in order (old saveQueueToSpotify; Spotify takes 100 a call). */
    fun saveQueue(name: String, uris: List<String>) = io.execute {
        val id = me()
        if (id.isNullOrEmpty() || uris.isEmpty()) { say(R.string.action_failed); return@execute }
        runCatching {
            val p = spotify.change("POST", "/me/playlists", JSONObject().put("name", name).put("public", false).toString())
            for (part in uris.chunked(100))
                spotify.change("POST", "/playlists/${p.optString("id")}/items", JSONObject().put("uris", org.json.JSONArray(part)).toString())
        }.fold({ say(R.string.pl_created) }, { e -> say(if ((e as? ApiError)?.code in setOf(401, 403)) R.string.pl_relogin_scope else R.string.action_failed) })
    }

    fun create(name: String, song: BrowseItem) = io.execute {
        if (isYtmSong(song)) {
            runCatching { com.oneuibook.siren.next.ytm.Ytm.library.createPlaylist(name, listOf(song.id)) }.fold({
                say(R.string.pl_created)
                // (the library and home show it)
                runCatching { YtmLibraryPages.load(YtmLibraryPages.PLAYLISTS) }
            }, { say(R.string.action_failed) })
            return@execute
        }
        val id = me()
        if (id.isNullOrEmpty()) { say(R.string.action_failed); return@execute }
        runCatching {
            val p = spotify.change("POST", "/me/playlists", JSONObject().put("name", name).put("public", false).toString())
            spotify.change("POST", "/playlists/${p.optString("id")}/items", JSONObject().put("uris", org.json.JSONArray().put(song.uri)).toString())
        }.fold({ say(R.string.pl_created) }, { e -> say(if ((e as? ApiError)?.code in setOf(401, 403)) R.string.pl_relogin_scope else R.string.action_failed) })
    }

    /**
     * Song radio (old SpotifyRadio): the playlist Spotify's web player makes for "Go to song radio" (asked inside its page,
     * PORT_PLAN P6); when it makes none, the artist's own "<artist> Radio" playlist by Spotify, found by a playlist search.
     * [done] gets the playlist (on the IO thread), or null.
     */
    fun radio(song: BrowseItem, done: (BrowseItem?) -> Unit) = io.execute {
        say(R.string.radio_making)
        val a = song.artistName.ifEmpty { song.subtitle.substringBefore(",") }.trim()
        val id = spotify.radio(song.uri)
            ?: if (a.isEmpty()) null else runCatching { pickArtistRadio(spotify.get("/search?type=playlist&limit=10&q=" + SpotifyBrowse.enc("$a radio")), a) }.getOrNull()
        if (id == null) say(R.string.radio_failed)
        done(id?.let { BrowseItem("playlist", it, "spotify:playlist:$it", a) })
    }

    companion object {
        private val ID = Regex("^[A-Za-z0-9]{10,40}$")

        /** A YouTube Music song or video row (a search's, a page's): its menu is its own. */
        fun isYtmSong(it: BrowseItem): Boolean = it.type == YTM_ROW || com.oneuibook.siren.next.ytm.Ytm.isYtmSong(it)

        /** A playlist of YouTube Music's that is somebody's own making, not one of its automatic ones. */
        internal fun takesSongs(p: com.oneuibook.siren.next.ytm.YtmItem): Boolean = p.id.removePrefix("VL").startsWith("PL")

        /** Spotify's own "<artist> Radio" playlist among search results (exact name first, then a loose one). */
        fun pickArtistRadio(search: JSONObject?, artist: String): String? {
            val want = artist.trim().lowercase()
            if (want.isEmpty()) return null
            val items = search?.optJSONObject("playlists")?.optJSONArray("items") ?: return null
            var loose: String? = null
            for (i in 0 until items.length()) {
                val p = items.optJSONObject(i) ?: continue
                val id = p.optString("id").ifEmpty { p.optString("uri").substringAfterLast(':') }
                if (!ID.matches(id)) continue
                val owner = p.optJSONObject("owner")
                if (!(owner?.optString("id").equals("spotify", true) || owner?.optString("display_name").equals("Spotify", true))) continue
                val name = p.optString("name").trim().lowercase()
                if (name == "$want radio" || name == "$want 라디오" || name == "$want ラジオ") return id
                if (loose == null && name.contains(want) && (name.contains("radio") || name.contains("라디오") || name.contains("ラジオ"))) loose = id
            }
            return loose
        }

        /** "spotify:track:ID" → its open.spotify.com page; null for anything else. */
        fun webUrl(uri: String?): String? {
            val parts = uri?.takeIf { it.startsWith("spotify:") }?.split(":") ?: return null
            if (parts.size < 3) return null
            val type = parts[parts.size - 2]; val id = parts.last()
            if (type !in setOf("track", "album", "playlist", "artist", "show", "episode", "audiobook") || !ID.matches(id)) return null
            return "https://open.spotify.com/$type/$id"
        }

        /** [it]'s page in the YouTube Music app, else in the browser. */
        fun openInYtm(c: Context, it: BrowseItem) {
            val page = Uri.parse(YtmPages.webUrl(it) ?: return)
            fun view() = Intent(Intent.ACTION_VIEW, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                c.startActivity(view().setPackage("com.google.android.apps.youtube.music"))
            } catch (_: ActivityNotFoundException) {
                runCatching { c.startActivity(view()) }
            }
        }

        fun openInSpotify(c: Context, uri: String) {
            try {
                c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage("com.spotify.music")
                    .putExtra(Intent.EXTRA_REFERRER, Uri.parse("android-app://" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) {
                webUrl(uri)?.let { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
        }

        /**
         * What "공유" on [it] sends: [it] itself where it has a page on the web; for a file, the same song on Spotify or
         * YouTube Music when [there] knows it already (nobody is asked); null: there is nothing to share it by.
         */
        fun shareable(there: Elsewhere?, it: BrowseItem): BrowseItem? {
            if (it.type == YTM_ROW) return it.copy(type = com.oneuibook.siren.next.ytm.Ytm.TYPE_SONG)
            if (it.type != com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK) return it.takeIf { webUrl(it.uri) != null || YtmPages.webUrl(it) != null }
            there?.known(it, Source.SPOTIFY)?.substringAfter(':')?.let { id -> return it.copy(type = "track", id = id, uri = "spotify:track:$id") }
            return there?.known(it, Source.YTM)?.substringAfter(':')?.let { id ->
                it.copy(type = com.oneuibook.siren.next.ytm.Ytm.TYPE_SONG, id = id, uri = "ytm:$id")
            }
        }

        /**
         * "공유" on [it]: a song's, an album's or a playlist's pictures to pick from, its link in one tap beside them (user
         * 12-23 "곡 공유창도 비슷하게"; docs/LYRICS_SHARE_PLAN.md); where there are none (an artist), the link at once.
         * False: nothing to share it by.
         */
        fun share(c: Context, it: BrowseItem): Boolean {
            val link = linkOf(it) ?: return false
            val app = c.applicationContext as? com.oneuibook.siren.next.SirenApp
            if (!SHARE_PICTURES || app == null || !pictured(it)) return shareLink(c, link)
            val now = app.store.value.track?.takeIf { t -> t.id.local == it.id }
            val by = ByLine.of(it)
            app.sharing = ShareJob(it.title, by, it.bigImage ?: it.image, now, link = link, song = now ?: songOf(it, by))
            return true
        }

        /** [it]'s names and its page; null: it has none. */
        private fun linkOf(it: BrowseItem): String? {
            val url = webUrl(it.uri) ?: YtmPages.webUrl(it) ?: return null
            val text = listOf(it.title, it.subtitle).filter { s -> s.isNotBlank() }.joinToString(" · ")
            return if (text.isEmpty()) url else "$text\n$url"
        }

        /**
         * What "공유" on [it] does, false when it could not; null: there is nothing to share it by. A file of the user's own is
         * shared as itself, its pictures with its own cover and names (user 12-26 "내 로컬곡 공유하면 음원 나오게",
         * docs/SHARE_SOUND_PLAN.md 2), the link beside them where the same song's is known ([shareable]).
         */
        fun sharing(c: Context, there: Elsewhere?, it: BrowseItem): (() -> Boolean)? {
            val pair = shareable(there, it)
            val app = c.applicationContext as? com.oneuibook.siren.next.SirenApp
            val file = if (SHARE_PICTURES && it.type == com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK) app?.library?.song(it.id) else null
            if (app == null || file == null) return pair?.let { p -> { share(c, p) } }
            return {
                val t = app.store.value.track?.takeIf { t -> t.id == file.trackId } ?: file.track()
                app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, link = pair?.let(::linkOf).orEmpty(), song = t, file = file)
                true
            }
        }

        /** [it] as the player would have it, by [by]; null: not a song. */
        private fun songOf(it: BrowseItem, by: String): Track? {
            val source = if (it.isTrack) Source.SPOTIFY else if (isYtmSong(it)) Source.YTM else return null
            return Track(TrackId.of(source, it.id), it.title, by, it.albumName, it.durationMs, it.bigImage ?: it.image)
        }

        private fun pictured(it: BrowseItem) = it.isTrack || isYtmSong(it) || it.type in setOf("album", "playlist", com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM, com.oneuibook.siren.next.ytm.Ytm.TYPE_PLAYLIST)

        /** Sends [text], a link and what it is of, as it is. */
        fun shareLink(c: Context, text: String): Boolean {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            return runCatching { c.startActivity(Intent.createChooser(send, c.getString(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
    }
}

/** Songs for the shared-playlist picker, with the heading it shows (a song's name, or the album's). */
data class SharePick(val songs: List<BrowseItem>, val subtitle: String, val art: String?)

private fun Entry(title: String, icon: BIcon, run: () -> Unit) = MenuEntry(title, icon, run = run)

/**
 * What a file can do by the same song elsewhere: its radio, from the song on YouTube Music (looked for when it is tapped),
 * and "공유": the file itself, with the same song's link when that is known already.
 */
private fun MutableList<MenuEntry>.addByPair(m: BrowseModel, a: BrowseActions, ctx: Context, it: BrowseItem) {
    val there = m.elsewhere
    if (there != null && Source.YTM in there.sources(it)) add(Entry(ctx.getString(R.string.radio_song), BIcon.INFINITY) {
        val name = ctx.getString(sourceName(Source.YTM))
        m.ui.launch {
            if (!there.isFound(it, Source.YTM)) m.menu.say(ctx.getString(R.string.elsewhere_looking, name))
            val id = withContext(Dispatchers.IO) { runCatching { there.find(it, Source.YTM) }.getOrNull() }?.substringAfter(':')
            if (id == null) m.menu.say(ctx.getString(R.string.elsewhere_none, name)) else a.ytmRadio(com.oneuibook.siren.next.ytm.YtmItem(
                com.oneuibook.siren.next.ytm.YtmKind.SONG, id, it.title, artist = it.artistName.ifEmpty { it.subtitle }, album = it.albumName,
                durationMs = it.durationMs), ctx.getString(R.string.ytm_radio_name, it.title))
        }
    })
    ItemMenu.sharing(ctx, there, it)?.let { go -> add(Entry(ctx.getString(R.string.share), BIcon.LINK) { if (!go()) m.menu.say(R.string.action_failed) }) }
}

/** The song menu and the playlist picker over the browse pages, and the notice line (old GlassMenu sheet look; [notices]: not where the app has more sheets over these and draws [Notice] over them all). */
@Composable
fun ItemSheets(m: BrowseModel, a: BrowseActions, notices: Boolean = true) {
    val menu = m.menu
    val ctx = LocalContext.current
    for ((k, sheet) in menu.portal.toList()) androidx.compose.runtime.key(k) { sheet() }
    menu.item?.let { it ->
        val play = stringResource(R.string.play); val queue = stringResource(R.string.add_to_queue)
        val addPl = stringResource(R.string.pl_add_track); val goAl = stringResource(R.string.go_album)
        val goAr = stringResource(R.string.go_artist); val radio = stringResource(R.string.radio_song)
        val open = stringResource(R.string.open_in_spotify); val share = stringResource(R.string.share)
        val radioTitle = stringResource(R.string.radio_title, it.artistName.ifEmpty { it.title })
        val addShared = stringResource(R.string.upl_add_track)
        val next = stringResource(R.string.play_next)
        // (UNIFIED_MODE_PLAN §4.3: on every source's songs)
        fun MutableList<MenuEntry>.addQueue() {
            add(Entry(next, BIcon.PLAYLIST_GO) { menu.enqueue(a, it, true) })
            add(Entry(queue, BIcon.LIST) { menu.enqueue(a, it, false) })
        }
        val ytmRadio = stringResource(R.string.ytm_radio_name, it.title)
        val share1 = { menu.sharing = SharePick(listOf(it), it.title, it.image) }
        // (a song on this phone, old trackMenu's isLoc branch: play, into a shared playlist, its album, its artist)
        val e = if (it.type == com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK) buildList {
            add(Entry(play, BIcon.PLAY_SMALL) { a.playLocal(listOf(it.id), 0) })
            addQueue()
            if (m.playlists != null) add(Entry(addShared, BIcon.QUEUE) { share1() })
            // (a song of the user's own music server: to stay on the phone, or not any more)
            val net = (ctx.applicationContext as? com.oneuibook.siren.next.SirenApp)?.takeIf { x -> runCatching { x.net }.isSuccess }?.net
            val n = LocalSong.serverSong(it.id)
            if (net != null && n != null) {
                val on = net.keep.wanted(n)
                add(Entry(ctx.getString(if (on) R.string.net_unkeep else R.string.net_keep), if (on) BIcon.CLOSE else BIcon.DOWNLOAD) {
                    net.keepSongs(listOf(n), !on); menu.say(if (on) R.string.net_unkeep_said else R.string.net_keep_said)
                })
            }
            givable(ctx, listOf(it)).takeIf { l -> l.isNotEmpty() }?.let { l -> add(giveEntry(ctx, menu, l, it.title, it.image)) }
            if (it.albumUri.isNotEmpty()) add(Entry(goAl, BIcon.ALBUM) {
                m.open(Route.Detail(BrowseItem(com.oneuibook.siren.next.local.LocalLibrary.TYPE_ALBUM, it.albumUri, it.albumUri, it.albumName)))
            })
            if (it.artistUri.isNotEmpty()) add(Entry(goAr, BIcon.ARTIST) {
                m.open(Route.Detail(BrowseItem(com.oneuibook.siren.next.local.LocalLibrary.TYPE_ARTIST, it.artistUri, it.artistUri, it.artistName)))
            })
            addByPair(m, a, ctx, it)
        } else if (ItemMenu.isYtmSong(it)) buildList {
            // (b106, user 12-13 "유튭뮤 검색 결과에도 삼점메뉴 넣기": a YouTube Music song's own menu. Not in it: Spotify's
            // playlists, which take Spotify's songs only; the account's own on YouTube Music are, 3.16.0)
            val y = com.oneuibook.siren.next.ytm.Ytm.ytmItem(it)
            add(Entry(play, BIcon.PLAY_SMALL) { a.playYtm(listOf(y), 0) })
            addQueue()
            if (com.oneuibook.siren.next.ytm.Ytm.library.signedIn) add(Entry(ctx.getString(R.string.ytm_pl_add), BIcon.QUEUE) { menu.picking = it })
            if (m.playlists != null) add(Entry(addShared, BIcon.LIST) { share1() })
            if (it.albumUri.isNotEmpty()) add(Entry(goAl, BIcon.ALBUM) {
                m.openYtm(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.ALBUM, it.albumUri, it.albumName))
            })
            if (it.artistUri.isNotEmpty()) add(Entry(goAr, BIcon.ARTIST) {
                m.openYtm(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.ARTIST, it.artistUri, it.artistName))
            })
            add(Entry(radio, BIcon.INFINITY) { a.ytmRadio(y, ytmRadio) })
            val page = it.copy(type = com.oneuibook.siren.next.ytm.Ytm.TYPE_SONG)
            add(Entry(ctx.getString(R.string.open_in_ytm), BIcon.LINK) { ItemMenu.openInYtm(ctx, page) })
            add(Entry(share, BIcon.LINK) { if (!ItemMenu.share(ctx, page)) menu.say(R.string.action_failed) })
        } else buildList {
            add(Entry(play, BIcon.PLAY_SMALL) { a.playUris(listOf(it.uri), 0) })
            if (it.isTrack) addQueue() else add(Entry(queue, BIcon.LIST) { menu.addToQueue(it) })
            if (it.isTrack) add(Entry(addPl, BIcon.QUEUE) { menu.picking = it })
            if (it.isTrack && m.playlists != null) add(Entry(addShared, BIcon.LIST) { share1() })
            if (it.albumUri.isNotEmpty()) add(Entry(goAl, BIcon.ALBUM) {
                m.open(Route.Detail(BrowseItem("album", it.albumUri.substringAfterLast(':'), it.albumUri, it.albumName)))
            })
            if (it.artistUri.isNotEmpty()) add(Entry(goAr, BIcon.ARTIST) {
                m.goArtist(it.artists.filter { x -> x.uri.isNotEmpty() }.ifEmpty { listOf(ByArtist(it.artistName, it.artistUri)) }, false, it.title, it.subtitle, it.image)
            })
            if (it.isTrack) add(Entry(radio, BIcon.INFINITY) {
                menu.radio(it) { p ->
                    if (p != null) {
                        val named = p.copy(title = radioTitle)
                        a.playContext(named.uri, null, emptyList(), 0)
                        m.open(Route.Detail(named))
                    }
                }
            })
            add(Entry(open, BIcon.LINK) { ItemMenu.openInSpotify(ctx, it.uri) })
            if (ItemMenu.webUrl(it.uri) != null) add(Entry(share, BIcon.LINK) { if (!ItemMenu.share(ctx, it)) menu.say(R.string.action_failed) })
            // (3.2.0 C4, docs/CUSTOM_MOTION_PLAN.md 3.4: the user's own square moving cover for this album, its page and its
            // songs on the player)
            val app = ctx.applicationContext as? com.oneuibook.siren.next.SirenApp
            val albumArtist = it.artistName.ifEmpty { it.subtitle }
            if (app != null && it.type == "album" && com.oneuibook.siren.next.art.MyMotionStore.Keys.album(albumArtist, it.title) != null)
                add(Entry(ctx.getString(R.string.my_motion_album_page), BIcon.ALBUM) { app.myMotionAsk = MyMotionAsk(null, albumArtist, it.title, it.image) })
        }
        // (UNIFIED_MODE_PLAN §4.2: a song's row plays from its own source; from another only when asked here)
        val others = remember(it) { m.elsewhere?.sources(it).orEmpty() }
        val elsewhere = stringResource(R.string.play_elsewhere)
        val byMaker = CardLine.search(m, it, stringResource(R.string.search_this_artist))
        MenuSheet(key = it.uri, title = it.title, subtitle = it.subtitle, art = it.image,
            rows = (if (others.isEmpty()) e else e + Entry(elsewhere, BIcon.REPEAT) { menu.elsewhere = it }) + listOfNotNull(byMaker) + menu.more + listOfNotNull(PlaylistLeave.row(m, it))) { menu.close() }
    }
    menu.elsewhere?.let { x -> m.elsewhere?.let { ElsewhereSheet(m, a, x, it) } }
    menu.choosing?.let { c -> MenuSheet("by:" + c.hashCode(), c.title, c.subtitle, c.art, c.rows) { if (menu.choosing === c) menu.choosing = null } }
    menu.picking?.let { song -> PlaylistPicker(m, song) }
    menu.sharing?.let { pick -> SharedPicker(m, pick) }
    menu.giving?.let { pick -> (ctx.applicationContext as? com.oneuibook.siren.next.SirenApp)?.giving?.let { GiveSheet(menu, it, pick) } }
    menu.asking?.let { a -> StandInAsk(menu, a) }
    menu.savingQueue?.let { (name0, uris) -> QueueSaver(menu, name0, uris) }
    if (notices) Notice(menu)
}

/** "이름만 같은 곡이에요": play the stand-in, or not; closing it (scrim, drag, Back) is a no. */
@Composable
private fun StandInAsk(menu: ItemMenu, a: ItemMenu.Ask) {
    var yes by remember(a) { mutableStateOf(false) }
    Sheet(key = "ask:" + a.hashCode(), title = a.title, subtitle = a.subtitle, art = a.art, onClose = { if (menu.asking === a) menu.answer(yes) }, lines = 6) { dismiss ->
        if (a.note.isNotEmpty()) Said(a.note)
        SheetRow(a.yes, a.icon) { yes = true; dismiss() }
        SheetRow(a.no, BIcon.CLOSE) { dismiss() }
    }
}

/** The YouTube Music account's playlists: as they were read last at once, then read again. */
@Composable
private fun rememberYtmPlaylists(menu: ItemMenu): Loaded<List<BrowseItem>> {
    var v by remember {
        mutableStateOf(YtmLibraryPages.kept(YtmLibraryPages.PLAYLISTS)?.filter(ItemMenu::takesSongs)?.map(com.oneuibook.siren.next.ytm.Ytm::item)
            ?.let { Loaded.Ok(it, false) } ?: Loaded.Loading)
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { menu.ytmPlaylists() } }
            .onSuccess { v = Loaded.Ok(it, true) }.onFailure { e -> if (v !is Loaded.Ok) v = Loaded.Failed(0, e.message.orEmpty()) }
    }
    return v
}

/** Under the playlists of a picker when Spotify did not give all of them. */
@Composable
internal fun RestFailed(got: Loaded.Ok<out List<*>>) {
    if (got.fresh && (got.value as? SavedLists.Rows<*>)?.whole == false) SheetRow(stringResource(R.string.load_failed), BIcon.INFO) {}
}

/** Where a song goes: the user's playlists on Spotify, a YouTube Music song's on YouTube Music. */
@Composable
private fun PlaylistPicker(m: BrowseModel, song: BrowseItem) {
    val menu = m.menu
    val ytm = ItemMenu.isYtmSong(song)
    val got = if (ytm) rememberYtmPlaylists(menu) else rememberLoaded(m.spotify, "pick" to song.uri) { menu.ownPlaylists() }
    var naming by remember { mutableStateOf(false) }
    val name = remember { TextFieldState() }
    Sheet(key = "pick:" + song.uri, title = stringResource(if (ytm) R.string.ytm_pl_add else R.string.pl_add_track), subtitle = song.title, art = song.image, onClose = { menu.picking = null }) { dismiss ->
        if (!naming) SheetRow("+ " + stringResource(R.string.pl_create), BIcon.PLUS) { naming = true }
        else NameRow(name) { if (name.text.isNotBlank()) { dismiss(); menu.create(name.text.trim().toString(), song) } }
        when (got) {
            is Loaded.Ok -> {
                got.value.forEach { p -> SheetRow(p.title, BIcon.PLAYLIST_GO, art = p.image) { dismiss(); menu.addTo(p, song) } }
                RestFailed(got)
            }
            is Loaded.Failed -> SheetRow(stringResource(R.string.load_failed), BIcon.INFO) {}
            Loaded.Loading -> Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) { Spinner() }
        }
    }
}

/** "대기열을 재생목록으로 저장" (old saveQueueDialog): the name, offered as what plays (or "Queue <date>"), then save. */
@Composable
private fun QueueSaver(menu: ItemMenu, name0: String, uris: List<String>) {
    val name = remember(name0) { TextFieldState(name0) }
    Sheet(key = "queue:" + uris.hashCode(), title = stringResource(R.string.queue_save), subtitle = uris.size.toString(), art = null,
        onClose = { menu.savingQueue = null }) { dismiss ->
        NameRow(name) { if (name.text.isNotBlank()) { dismiss(); menu.saveQueue(name.text.trim().toString(), uris) } }
    }
}

@Composable
internal fun NameRow(name: TextFieldState, done: () -> Unit) {
    val look = LocalLook.current
    val blank by remember(name) { computedStateOf { name.text.isBlank() } }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SirenField(name, stringResource(R.string.pl_name_hint), Modifier.weight(1f))
        BasicText(stringResource(R.string.create), Modifier.padding(start = 8.dp).pressable(Press.BUTTON, done).padding(10.dp),
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (blank) look.text3 else look.accent))
    }
}

private const val SCRIM = 0.32f
private const val ROW_DP = 56
private const val RADIUS_DP = 28
private const val MAX_W_DP = 640
private const val TOP_GAP_DP = 72
internal const val TAG_NOTICE_ANSWER = "notice_answer"
private const val ANSWER_MS = 5_000L
internal const val TAG_SHEET_HEAD = "sheet_head"

/** What letting go of a sheet's head does (pure, tested): dp, dp a second, down positive. */
internal object SheetPull {
    /** So far down it closes, or a third of a small sheet; not when it is flicked back up. */
    const val FAR = 96f
    const val UP = 300f
    /** A flick down: it closes however short the way was. */
    const val FLICK = 800f
    /**
     * Where the spring that closes it is going, in heights: a little under the screen's edge, so that the sheet leaves it
     * 213 ms on, as the old one did, and does not crawl over its last dps for as long again with touches held.
     */
    const val AWAY = -0.02f
    /** Back to its place: the panel's spring, over half a pixel. */
    val BACK = spring(dampingRatio = 1f, stiffness = PlayerMotion.PANEL_SPRING.stiffness, visibilityThreshold = 0.5f)

    fun closes(pulled: Float, height: Float, speed: Float): Boolean =
        speed >= FLICK || (pulled > minOf(FAR, height / 3f) && speed >= -UP)
}

/**
 * A menu: the phone's [Sheet] with its [rows]; at a PC the popover beside
 * what was pressed ([MenuHost.pop]), without the heading, which is where the menu came from.
 */
@Composable
internal fun MenuSheet(key: String, title: String, subtitle: String, art: String?, rows: List<MenuEntry>, onClose: () -> Unit) {
    val menus = LocalMenus.current
    if (menus == null || LocalDesk.current == null) {
        Sheet(key, title, subtitle, art, onClose) { dismiss -> rows.forEach { x -> SheetRow(x.title, x.icon ?: BIcon.NOTE) { dismiss(); x.run() } } }
        return
    }
    val now by rememberUpdatedState(rows)
    val closed by rememberUpdatedState(onClose)
    LaunchedEffect(key) {
        menus.point(rows)
        val mine = menus.key
        // (a row may come, or say something else, once it is known: the album's ♡)
        val follows = launch { snapshotFlow { now }.collect { l -> if (menus.key == mine && l.map { it.title } != rows.map { it.title }) menus.update(l) } }
        snapshotFlow { menus.key == mine && menus.shown != null && !menus.closing }.first { !it }
        follows.cancel()
        closed()
    }
}

/**
 * A sheet from the bottom of the browse pane: scrim, rounded top, handle, the item's art / title / subtitle, a divider,
 * then the rows; dragging the header down, tapping the scrim or Back closes it (old GlassMenu.bottomSheet). It comes and goes
 * on the queue panel's spring, at the finger's speed where one lets it go, and a flick down closes it however short
 * (docs/SMALL_MOTION_PLAN.md 3, user 12-23 on the film). [wide]: there is much to read or write in it, for a PC's window.
 * [rolls]: the rows are scrolled as a whole; where not, they have all of the room and what scrolls is in them. [titled]: the
 * head says what it is, its [subtitle] in [lines] at most; a low window has the handle alone. [onLeave]: it starts to go, whichever way; [onClose]: it is gone
 * (docs/SHARE_POPUP_PLAN.md 2).
 */
@Composable
internal fun Sheet(key: String, title: String, subtitle: String, art: String?, onClose: () -> Unit, wide: Boolean = false, rolls: Boolean = true, titled: Boolean = true, onLeave: () -> Unit = {}, lines: Int = 1,
                   rows: @Composable ((dismiss: () -> Unit) -> Unit)) {
    // (a PC's window asks in its middle)
    LocalDesk.current?.let { it.Ask(key, title, subtitle, art, onClose, wide, lines, rows); return }
    val look = LocalLook.current
    val k = remember(key) { Animatable(0f).apply { updateBounds(0f, 1f) } }
    val drag = remember(key) { Animatable(0f).apply { updateBounds(lowerBound = 0f) } }
    var h by remember { mutableStateOf(0) }
    var closing by remember(key) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val closed by rememberUpdatedState(onClose)
    LaunchedEffect(key) {
        val m = FrameStats.besideBegan("sheet open")
        try { k.animateTo(1f, PlayerMotion.PANEL_SPRING) } finally { FrameStats.moveEnded(m) }
    }
    // ([speed]: the finger's as it let the sheet go, px a second down; none: it goes on from its own)
    fun leave(speed: Float?) {
        if (closing) return
        closing = true
        onLeave()
        scope.launch {
            val m = FrameStats.besideBegan("sheet close")
            // (it stops at 0, its lower bound, still moving)
            try { k.animateTo(SheetPull.AWAY, PlayerMotion.PANEL_SPRING, initialVelocity = if (speed == null) k.velocity else -maxOf(0f, speed) / maxOf(1f, h.toFloat())) }
            finally { FrameStats.moveEnded(m) }
            closed()
        }
    }
    val dismiss: () -> Unit = { leave(null) }
    // (Back is the sheet's while it is here, on its way out too: nothing under it takes a step for it)
    BackHandler { dismiss() }
    val menus = LocalMenus.current
    DisposableEffect(menus) { menus?.let { it.sheets++ }; onDispose { menus?.let { it.sheets-- } } }
    // (old GlassMenu bottom sheet: the pop tint as given over the app blurred 6dp, the cover's wash, 17dp sampled around
    // it; where nothing is recorded under it (a sheet inside the pages) it is drawn solid so the page does not show through)
    val panel = if (look.dark) Color(0xFF161618) else Color(0xFFFAFAFC)
    val glass = com.oneuibook.siren.next.look.LocalGlassBack.current
    val text = if (look.dark) Color.White else Color(0xFF0A0A0C)
    val text2 = if (look.dark) Color(0x99FFFFFF) else Color(0x99000000)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fade = (k.value - drag.value / maxOf(1f, h.toFloat())).coerceIn(0f, 1f)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade }.background(Color.Black.copy(alpha = SCRIM))
            .tap(Mark.NONE, stringResource(R.string.close), dismiss))
        val shape = RoundedCornerShape(topStart = RADIUS_DP.dp, topEnd = RADIUS_DP.dp)
        Box(Modifier.align(Alignment.BottomCenter).widthIn(max = MAX_W_DP.dp).fillMaxWidth()
            .heightIn(max = maxHeight - TOP_GAP_DP.dp)
            .onSizeChanged { h = it.height }
            .graphicsLayer { translationY = (1f - k.value) * h + drag.value }
            .then(if (glass == null) Modifier.background(panel, shape) else Modifier)) {
            // (it is placed again as the sheet slides, so the blur knows where the sheet is over the app)
            if (glass != null) Box(Modifier.matchParentSize().offset { k.value; drag.value; androidx.compose.ui.unit.IntOffset.Zero }
                .glass(glass.back, shape, if (look.dark) Color(0xE6161618) else Color(0xEBFAFAFC), look.dark, blurDp = 6f,
                    wash = glass.wash, shadow = 0.22f, rawTint = true))
          // (b56 QA: the keyboard covered the new playlist's name and Create; the sheet stands on the keyboard while it is up)
          Column(Modifier.keysHome(comes = true).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
            Column(Modifier.fillMaxWidth().testTag(TAG_SHEET_HEAD).pointerInput(key) {
                var pulled = 0f
                fingerDrag(Orientation.Vertical, grab = { pulled = drag.value }, move = { dy ->
                    pulled = maxOf(0f, pulled + dy)
                    val to = pulled
                    scope.launch { drag.snapTo(to) }
                }, letGo = { v ->
                    if (v != null && SheetPull.closes(pulled / density, h / density, v / density)) leave(v)
                    else scope.launch { drag.animateTo(0f, SheetPull.BACK, initialVelocity = v ?: 0f) }
                })
            }) {
                Box(Modifier.padding(top = 16.dp, bottom = 12.dp).size(32.dp, 4.dp).align(Alignment.CenterHorizontally).background(text2, RoundedCornerShape(2.dp)))
                if (titled) Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (art != null) Art(art, Modifier.padding(end = 16.dp).size(52.dp), RoundedCornerShape(6.dp), px = 160)
                    Column(Modifier.weight(1f)) {
                        BasicText(title, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotEmpty()) BasicText(subtitle, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 14.sp, color = text2),
                            maxLines = lines, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (titled) Box(Modifier.fillMaxWidth().height(1.dp).background(if (look.dark) Color(0x26FFFFFF) else Color(0x1F000000)))
            }
            val scroll = rememberScrollState()
            if (rolls) Column(Modifier.softEdges(scroll).verticalScroll(scroll).padding(vertical = 8.dp)) { rows(dismiss) }
            // (what is tapped beside the things on it is not the scrim under it)
            else Box(Modifier.weight(1f, fill = false).pointerInput(Unit) { detectTapGestures {} }) { rows(dismiss) }
          }
        }
    }
}

/** A sheet row: icon (or a small picture; [glyph]: a device's own) in front of a large label. */
@Composable
internal fun SheetRow(title: String, icon: BIcon, art: String? = null, color: Color? = null, glyph: Glyph? = null, onClick: () -> Unit) {
    LocalDesk.current?.let { it.AskRow(title, icon, art, color, glyph, onClick); return }
    val look = LocalLook.current
    val fg = color ?: if (look.dark) Color.White else Color(0xFF0A0A0C)
    Row(Modifier.fillMaxWidth().heightIn(min = ROW_DP.dp).pressable(Press.ROW, onClick).padding(start = 16.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (art != null) Art(art, Modifier.padding(end = 20.dp).size(24.dp), RoundedCornerShape(5.dp), px = 160, glyph = BIcon.LIST)
        else if (glyph != null) GlyphIcon(glyph, fg, Modifier.padding(end = 20.dp).size(24.dp))
        else Icon(icon, fg, Modifier.padding(end = 20.dp).size(24.dp), size = 22f)
        BasicText(title, Modifier.weight(1f), style = TextStyle(fontSize = Type.LINE, color = fg), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** The notice line at the bottom of the pane, [foot] dp over its edge, for two seconds; one that can be answered for [ANSWER_MS]. */
@Composable
fun Notice(menu: ItemMenu, foot: Float = 96f) {
    val look = LocalLook.current
    val id = menu.notice ?: return
    val a = remember { Animatable(0f) }
    LaunchedEffect(menu.noticeKey) {
        a.animateTo(1f, tween(180)); delay(if (menu.answer != null) ANSWER_MS else 2000); a.animateTo(0f, tween(220))
        menu.noticeGone()
    }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = foot.dp), contentAlignment = Alignment.BottomCenter) {
        val text = menu.noticeText ?: if (menu.noticeArg.isEmpty()) stringResource(id) else stringResource(id, menu.noticeArg)
        val answer = menu.answer
        if (answer != null) Row(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 12f }.widthIn(max = 360.dp)
            .then(if (LocalDesk.current != null) Modifier.noteGround(look.dark) else Modifier.background(if (look.dark) Color(0xF02C2C2E) else Color(0xF0FFFFFF), RoundedCornerShape(20.dp)))
            .padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(text, Modifier.weight(1f, fill = false), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text))
            BasicText(stringResource(answer.word), Modifier.testTag(TAG_NOTICE_ANSWER).pressable(Press.BUTTON, { menu.answer?.let { x -> menu.noticeGone(); menu.say(R.string.home_back_said); x.run() } })
                .padding(horizontal = 14.dp, vertical = 14.dp), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
        }
        else BasicText(text,
            Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 12f }.widthIn(max = 360.dp)
                .then(if (LocalDesk.current != null) Modifier.noteGround(look.dark) else Modifier.background(if (look.dark) Color(0xF02C2C2E) else Color(0xF0FFFFFF), RoundedCornerShape(20.dp)))
                .padding(horizontal = 18.dp, vertical = 11.dp),
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text))
    }
}


/** [content] (a page's sheet) drawn over the bars with the app's other sheets, while this stays in the page. */
@Composable
internal fun OverBars(m: BrowseModel, key: String, content: @Composable () -> Unit) {
    val latest = androidx.compose.runtime.rememberUpdatedState(content)
    androidx.compose.runtime.DisposableEffect(key) {
        m.menu.portal[key] = { latest.value() }
        onDispose { m.menu.portal.remove(key) }
    }
}
