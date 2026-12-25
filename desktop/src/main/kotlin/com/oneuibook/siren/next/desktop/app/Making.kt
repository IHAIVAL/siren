package com.oneuibook.siren.next.desktop.app

import android.os.SystemClock
import com.oneuibook.siren.next.art.AlbumNotes
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.AppleWeb
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.ContextQueue
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.core.ffi.TranslationFile
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.lyrics.AppleTtml
import com.oneuibook.siren.next.lyrics.Fill
import com.oneuibook.siren.next.lyrics.IsrcFind
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsQuery
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.lyrics.LyricsTitle
import com.oneuibook.siren.next.lyrics.LyricsTrail
import com.oneuibook.siren.next.lyrics.MadePron
import com.oneuibook.siren.next.lyrics.Misses
import com.oneuibook.siren.next.lyrics.SyncPick
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.spotify.UpNext
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmStream
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import org.json.JSONObject

internal fun PcApp.makeArt() {
    art = TrackArtStore(cacheDir, one("siren-art"), Executors.newFixedThreadPool(2, quiet("siren-cover")))
    art.local = { folders.picture(it, TrackArtStore.MAX_COVER_PX) }
    Images.dir = File(cacheDir, "browse_img")
    Images.local = { key, px -> folders.picture(key, px) }
    myMotion = MyMotionStore(File(filesDir, MyMotionStore.DIR), File(filesDir, MyMotionStore.COVER_DIR), File(filesDir, MyMotionStore.RECORD), one("siren-my-covers"))
    myMotion.tidy()
    myMotion.localAlbum = { t -> library.albumKeyOf(t.id) }
    myMotion.localNames = { k -> library.tracksFor(k).map { it.artist to (it.albumGroup ?: it.album) }.distinct() }
    art.artOf = { t -> myMotion.coverKey(t) }
    art.wideOf = { key -> myMotion.wideFile(key)?.let { folders.picture("file://" + it.path, TrackArtStore.MAX_COVER_PX) } }
    Images.swap = { u -> myMotion.albumCover(u) }
    makeCanvas()
    makeApple()
}

/** Spotify's Canvas clips, as the phone's SirenApp has them; their addresses come from Spotify's own web page ([SpotifyOpen]). */
private fun PcApp.makeCanvas() {
    canvas = CanvasStore(File(cacheDir, CanvasStore.DIR), one("siren-canvas"),
        ask = { uri -> SpotifyOpen.canvas(uri)?.let { CanvasStore.Answer(it.url, it.url == null && it.raw.isNotEmpty() && !it.type.startsWith("IMAGE", true)) } },
        // (none is asked for where nothing could show it)
        mode = { if (MediaClips.engine == null) CanvasStore.Mode.OFF else CanvasStore.Mode.of(prefs.getString(CanvasStore.PREF, null)) },
        metered = { false },
        likedDir = File(filesDir, CanvasStore.LIKED_DIR),
        recordFile = File(filesDir, CanvasStore.RECORD),
        // (a YouTube Music song's is the same song's on Spotify)
        spotifyOf = { t -> sameSong.spotifyOf(t) })
}

/** Apple Music's moving covers and its words of the albums, found without a sign-in: the phone's SirenApp, line for line. */
private fun PcApp.makeApple() {
    // (the Spotify account's store, else the one of the PC's own country)
    val country = { runCatching { browse.spotify.saved("/me")?.optString("country") }.getOrNull()?.takeIf { it.length == 2 } ?: Locale.getDefault().country }
    val language = { Locale.getDefault().language }
    val findAlbum = { artist: String, name: String ->
        val (id, why, retry) = AppleMotion.albumAnywhere(artist, name, country()) { a, n, c -> AppleWeb.searchAlbum(a, n, c) }
        MotionStore.Look(id.ifEmpty { null }, why, retry)
    }
    // (none is asked for where nothing could show it)
    val shows = { MediaClips.engine != null && prefs.getBoolean(Looks.APPLE_MOTION, true) }
    motion = MotionStore(File(cacheDir, MotionStore.DIR), one("siren-moving"), albumOf = { t -> findAlbum(t.artist, t.album) },
        squareOf = { album ->
            val (url, why, retry) = AppleMotion.squareAnywhere(album, country()) { id, c -> AppleWeb.albumSquare(id, c, language()) }
            MotionStore.Look(url, why, retry)
        },
        asking = shows, recordFile = File(filesDir, MotionStore.RECORD))
    motionArt = TrackArtStore(File(cacheDir, "motion_art"), one("siren-moving-art"), one("siren-moving-cover"))
    motionArt.ownOnly = true
    motionArt.local = { folders.picture(it, TrackArtStore.MAX_COVER_PX) }
    motionArt.artOf = { t -> motion.ready.value[t.id]?.still?.let { "file://" + it.path + "?v=" + it.lastModified() } }
    notes = AlbumNotes(File(filesDir, AlbumNotes.FILE), one("siren-notes"), albumOf = { key, find -> motion.appleAlbum(key, find) },
        read = { id -> AppleWeb.album(id, country(), language()).first?.notes?.let { Triple(it, "", false) } ?: AppleMotion.pageNotes(id, country(), language()) })
    followAlbumPage = { uri, artist, name, cover ->
        val appleId = uri.removePrefix("apple:album:").takeIf { uri.startsWith("apple:album:") && it.isNotEmpty() && it.all(Char::isDigit) }
        val find = { if (appleId != null) MotionStore.Look(appleId) else findAlbum(artist, name) }
        if (appleId != null || MotionStore.byName(uri)) {
            val key = MotionStore.pageKey(uri)
            if (cover) motion.followPage(key, find)
            notes.follow(key, find)
        }
    }
}

/** A song's ISRC from an answer of Spotify's already kept, or null. */
internal fun PcApp.isrcOf(key: String): String? = runCatching {
    val id = TrackId(key)
    if (id.source != Source.SPOTIFY) null else browse.spotify.saved("/tracks/${id.local}")?.optJSONObject("external_ids")?.optString("isrc")
}.getOrNull()?.trim()?.ifEmpty { null }

internal fun PcApp.makeLyrics() {
    val korean = Locale.getDefault().language == "ko"
    val http = LyricsHttp.URL
    val ttmlMisses = Misses(File(cacheDir, "lyrics_ttml_miss.json"), AppleTtml.MISS_TTL_MS)
    val isrcFind = IsrcFind(http, File(filesDir, IsrcFind.FILE))
    val pick = SyncPick.default(http, ::isrcOf, ttmlMisses, isrcFind,
        ytmLyrics = { v -> Ytm.catalog.lyrics(v) })
    val fill = Fill.default(http, File(cacheDir, "lyrics_miss.json"), YtmStream::details)
    LyricsTitle.file = File(filesDir, LyricsTitle.FILE)
    fun wantKo() = korean && browse.lyrics.koTrans()
    fun syncIds() = browse.lyrics.asked(sync = true)
    // (what is laid on the synced lyrics found, or found without any)
    fun laid(q: LyricsQuery, key: String, synced: Lyrics?): Lyrics? {
        // (the synced lyrics show at once, the translation is laid on when it comes)
        synced?.let { lyrics.early(key, it) }
        if (lyrics.stopped(key)) return synced
        return fill.run(q, synced, wantKo(), key, browse.lyrics.asked(sync = false), stop = { lyrics.stopped(key) })
            ?.let { LyricsText.fitEnds(it, q.durationMs) }
    }
    lyrics = LyricsStore(File(cacheDir, "lyrics"), one("siren-lyrics"), { q, key ->
        LyricsTrail.begin(key)
        laid(q, key, pick.find(q, wantKo(), syncIds(), key))
    }, forget = { fill.forget(it); ttmlMisses.forget(it) }, aheadIo = one("siren-lyrics-ahead"),
        // (a song kept with another's lyrics asks Apple alone again)
        first = pick.first(::syncIds, ::wantKo, lay = ::laid))
    // (what comes of it is kept with each song's lyrics; its answers themselves only while the app runs)
    val said = TranslationFile.open(null, SOUNDS_KEPT)
    val madePron = MadePron(lyrics, one("siren-lyrics-sound"), { said }) { korean && browse.lyrics.online() }
    lyrics.onFound = madePron::add
    // (a song playing in place of one of Spotify's has that one's lyrics)
    lyrics.asks = { t ->
        YtmFallback.listSong(t.id.value)?.let { w ->
            Track(TrackId.of(Source.SPOTIFY, w.uri.removePrefix("spotify:track:")), w.title, w.artist, w.album, if (t.durationMs > 0) t.durationMs else w.durationMs, w.art ?: t.artUrl, albumId = w.albumId)
        } ?: t
    }
}

internal fun PcApp.makeUpNext() {
    upNext = UpNext(store, { api.call("GET", "/me/player/queue") },
        fallback = { uri, id, title ->
            ContextQueue.after(browse.spotify, uri, id, title)?.map {
                Track(TrackId.of(Source.SPOTIFY, it.id), it.title, it.subtitle, it.albumName, it.durationMs, it.image, albumId = it.albumUri.substringAfter("spotify:album:", ""))
            }
        },
        nameOf = { uri ->
            val p = uri.split(":")
            fun named(o: JSONObject, songs: Int) = o.optString("name").ifEmpty { null }?.let { it to maxOf(0, songs) }
            when {
                p.size == 3 && p[1] == "playlist" -> browse.spotify.get("/playlists/${p[2]}").let { named(it, Items.total(it)) }
                p.size == 3 && p[1] == "album" -> browse.spotify.get("/albums/${p[2]}").let { named(it, it.optInt("total_tracks", 0)) }
                else -> null
            }
        },
        io = { io.execute(it) }, later = { ms, f -> main.postDelayed(f, ms) }, clock = SystemClock::elapsedRealtime)
    browse.spotify.onQueueAdd = { main.post { upNext.changed() } }
}


private const val SOUNDS_KEPT = 2000u
