package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Siren 링크 L3 + L3b glue (docs/SIREN_LINK_PLAN.md §7; user 12-14 "1": over the link itself, no Google, no setup): the
 * shared playlists, the app's likes and each song's lyric link and timing are kept the same on the user's paired Sirens
 * whenever they see each other ([Link] tells [found] / [received]). A change here goes out [SOON_MS] later.
 *
 * [LinkSync] runs on a thread of its own; what it sends is posted to the main thread, where the link's hub lives.
 */
class LinkShare(private val app: SirenApp) {
    data class Status(val lastAt: Long = 0L, val from: String = "")

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-link-sync").apply { isDaemon = true } }
    private val flow = MutableStateFlow(Status())
    /** When something last came from another device, and from which (Settings > 내 Siren 기기). */
    val status: StateFlow<Status> = flow

    private lateinit var playlists: PlaylistDocs
    private lateinit var lyrics: LyricDocs
    private lateinit var servers: NetDocs
    private lateinit var sync: LinkSync
    var installed = false
        private set

    fun install() {
        installed = true
        val pl = app.playlists
        pl.device = { app.link.myId }
        playlists = PlaylistDocs(pl, { app.link.myId }, findHere = { e -> findHere(e) },
            hasNet = { id -> app.net.sources.get(id.removePrefix("net.").substringBefore('.')) != null },
            spotifyOf = { id -> app.sync.spotifyCopyOf(id) }, adoptSpotify = { id, s -> app.sync.adoptCopy(id, s) })
        lyrics = LyricDocs(app.lyricPins, app.lyricOffsets, File(app.filesDir, LYRIC_STAMPS), { app.main.post(it) }, shown = { id ->
            app.main.post { app.store.value.track?.takeIf { it.id == id }?.let { app.lyrics.again(it) } }
        })
        // (first: a server is known before the playlists with its songs)
        servers = NetDocs(app.net.shared)
        app.net.changed = { id -> servers.changed(id); soon() }
        sync = LinkSync(listOf(servers, playlists, lyrics)) { to, kind, body -> app.main.post { app.link.sendSync(to, kind, body) } }
        pl.changed = { id -> playlists.changed(id); soon() }
        app.lyricPins.changed = { k -> exec.execute { lyrics.pinChanged(k) }; soon() }
        app.lyricOffsets.changed = { id -> exec.execute { lyrics.offsetChanged(id) }; soon() }
        app.link.peers.value.forEach { found(it.id) }
    }

    /** Another device's song file: this phone's file of the same song (title, first artist, length within 3 s). */
    private fun findHere(e: UnifiedPlaylists.Entry): UnifiedPlaylists.Entry? {
        val l = app.library.state.value
        if (!l.loaded || !l.permitted) return null
        val s = UnifiedPlaylists.sameSongs(e.title, e.artist, l.songs, { it.title }, { it.artist }).firstOrNull { it.ytm == null &&
            (e.durationMs <= 0 || it.durationMs <= 0 || Math.abs(e.durationMs - it.durationMs) <= 3_000L) } ?: return null
        return e.copy(id = s.trackId.local, uri = s.uri)
    }

    /** A paired device came into reach (main thread). */
    fun found(peer: String) {
        if (!installed) return
        exec.execute { runCatching { sync.hello(peer) } }
    }

    /** A sync message from [peer] (main thread). */
    fun received(peer: String, name: String, kind: String, body: JSONObject) {
        if (!installed) return
        exec.execute {
            runCatching {
                when (kind) {
                    LinkWire.DIG -> sync.digest(peer, body.optJSONObject("d"))
                    LinkWire.DOC -> {
                        val before = sync.got
                        sync.doc(peer, body)
                        if (sync.got != before) flow.value = Status(System.currentTimeMillis(), name)
                    }
                }
            }
        }
    }

    private val flush = Runnable {
        val peers = app.link.peers.value.map { it.id }
        exec.execute { runCatching { sync.push(peers) } }
    }

    /** A change here: out in a moment (changes one after another go together). */
    fun soon() {
        app.main.removeCallbacks(flush)
        app.main.postDelayed(flush, SOON_MS)
    }

    companion object {
        const val LYRIC_STAMPS = "link_sync_lyrics_v1.json"
        const val SOON_MS = 2_000L
    }
}
