package com.oneuibook.siren.next.desktop.app

import android.os.SystemClock
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.AlbumNotes
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.ContextQueue
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.lyrics.AppleTtml
import com.oneuibook.siren.next.lyrics.FileWords
import com.oneuibook.siren.next.lyrics.Fill
import com.oneuibook.siren.next.lyrics.Genius
import com.oneuibook.siren.next.lyrics.IsrcFind
import com.oneuibook.siren.next.lyrics.Loose
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsLink
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.lyrics.LyricsQuery
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.lyrics.LyricsTitle
import com.oneuibook.siren.next.lyrics.LyricsTrail
import com.oneuibook.siren.next.lyrics.MachineTranslate
import com.oneuibook.siren.next.lyrics.MadePron
import com.oneuibook.siren.next.lyrics.Misses
import com.oneuibook.siren.next.lyrics.Namuwiki
import com.oneuibook.siren.next.lyrics.SyncPick
import com.oneuibook.siren.next.lyrics.TransMemory
import com.oneuibook.siren.next.lyrics.YouTube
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
import java.util.concurrent.TimeUnit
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
    // (nothing plays a clip on the PC yet, so none is asked for)
    val none = MotionStore.Look(null)
    canvas = CanvasStore(File(cacheDir, CanvasStore.DIR), io, { null }, { CanvasStore.Mode.OFF }, { false })
    motion = MotionStore(File(cacheDir, MotionStore.DIR), io, { none }, { none }, asking = { false })
    motionArt = TrackArtStore(File(cacheDir, "motion_art"), io)
    motionArt.ownOnly = true
    notes = AlbumNotes(File(filesDir, AlbumNotes.FILE), io, { _, _ -> none }, { Triple(null, "", false) }, asking = { false })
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
    // (another version's lyrics where nothing has any)
    val loose = Loose(pick.providers, enabled = { prefs.getBoolean(Loose.PREF, true) })
    // (lyrics linked by hand are the user's, not the cache's)
    val pins = LyricsPins(File(filesDir, "lyrics_pin"))
    LyricsTitle.file = File(filesDir, LyricsTitle.FILE)
    LyricsTitle.lookup = LyricsTitle.Lookup(Genius(http), { "genius" in browse.lyrics.asked(sync = false) }, pick.providers.firstOrNull { it.id == "netease" }, pick.providers.firstOrNull { it.id == "qq" })
    TransMemory.file = File(filesDir, TransMemory.FILE)
    // (the .lrc beside a song comes before every provider)
    fun fileWords(q: LyricsQuery, wantKo: Boolean) = FileWords.of(folders.file(q.key)?.file?.let { OwnWords.beside(File(it)) }, getString(R.string.net_lyrics), q.durationMs, wantKo)
    fun wantKo() = korean && browse.lyrics.koTrans()
    fun syncIds() = browse.lyrics.asked(sync = true)
    // (the engine without a key is laid on the synced lyrics while the web is still asked, whose lines then take its place)
    val quickly = one("siren-lyrics-quick")
    fun quick(s: Lyrics, key: String) = if (!MachineTranslate.quickWanted(prefs, s)) null
        else quickly.submit { MachineTranslate.lay(this, prefs, s)?.let { if (!lyrics.stopped(key)) lyrics.earlyMore(key, it) } }
    // (what is laid on the synced lyrics found, or found without any)
    fun laid(q: LyricsQuery, key: String, synced: Lyrics?): Lyrics? {
        // (the synced lyrics show at once, the translation is laid on when it comes)
        synced?.let { lyrics.early(key, it) }
        if (lyrics.stopped(key)) return synced
        val soon = synced?.let { quick(it, key) }
        return fill.run(q, synced, wantKo(), key, browse.lyrics.asked(sync = false), loose = { lq -> loose.find(lq, wantKo(), syncIds()) }, stop = { lyrics.stopped(key) })
            ?.let { LyricsText.fitEnds(it, q.durationMs) }
            ?.let { r ->
                if (lyrics.stopped(key)) return@let r
                // (its lines are kept: waited for, so they are not asked for twice)
                soon?.let { f -> runCatching { f.get(MachineTranslate.GWEB_LIMIT_MS, TimeUnit.MILLISECONDS) } }
                MachineTranslate.lay(this, prefs, r) ?: r
            }
    }
    lyrics = LyricsStore(File(cacheDir, "lyrics"), one("siren-lyrics"), { q, key ->
        LyricsTrail.begin(key)
        laid(q, key, FileWords.first(fileWords(q, wantKo())) { pick.find(q, wantKo(), syncIds(), key) })
    }, pinned = { id -> pins.shown(id.value) }, forget = { fill.forget(it); ttmlMisses.forget(it) }, pinnedTrack = { t -> lyricsLink.shown(t) }, aheadIo = one("siren-lyrics-ahead"),
        // (a song kept with another's lyrics asks Apple alone again)
        first = pick.first(::syncIds, ::wantKo, own = { q -> fileWords(q, wantKo()) != null }, lay = ::laid))
    val madePron = MadePron(lyrics, one("siren-lyrics-sound"), TransMemory::open) { korean && browse.lyrics.online() }
    lyrics.onFound = madePron::add
    // (a song playing in place of one of Spotify's has that one's lyrics)
    lyrics.asks = { t ->
        YtmFallback.listSong(t.id.value)?.let { w ->
            Track(TrackId.of(Source.SPOTIFY, w.uri.removePrefix("spotify:track:")), w.title, w.artist, w.album, if (t.durationMs > 0) t.durationMs else w.durationMs, w.art ?: t.artUrl, albumId = w.albumId)
        } ?: t
    }
    lyricsLink = LyricsLink(pins, pick.providers, Namuwiki(http, null), Genius(http), http, io,
        auto = { q -> FileWords.first(fileWords(q, wantKo())) { pick.find(q, wantKo(), syncIds()) } },
        wantKo = ::wantKo,
        pastedLabel = { getString(R.string.lyrics_src_pasted) },
        changed = { t -> lyrics.again(t) },
        fillAuto = { q, base, key -> fill.run(q, base, wantKo(), key, browse.lyrics.asked(sync = false))?.let { r -> MachineTranslate.lay(this, prefs, r) ?: r } })
    val yt = YouTube(http, YtmStream::details)
    lyricsLink.captions = { _, video -> yt.fromVideo(YouTube.Video(video, video, "", 0L, false), null, wantKo()) }
    // (burnt-in lines are not read on the PC yet)
    lyricsLink.readVideo = null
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
