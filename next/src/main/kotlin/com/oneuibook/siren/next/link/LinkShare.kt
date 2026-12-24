package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.core.ffi.PlaylistEdit
import com.oneuibook.siren.next.core.ffi.Server
import com.oneuibook.siren.next.core.ffi.ShareHome
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.core.ffi.Thing
import com.oneuibook.siren.next.core.ffi.Timing
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Siren 링크 L3 + L3b (docs/SIREN_LINK_PLAN.md §7; user 12-14 "1": over the link itself, no Google, no setup): the shared
 * playlists, the app's likes, each song's lyric link and timing and the music servers are kept the same on the user's paired
 * Sirens whenever they see each other. The core does it (core/siren-link, share.rs) on a thread of its own; here is what it
 * asks of the app.
 */
class LinkShare(private val app: SirenApp) {
    data class Status(val lastAt: Long = 0L, val from: String = "")

    private val flow = MutableStateFlow(Status())
    /** When something last came from another device, and from which (Settings > 내 Siren 기기). */
    val status: StateFlow<Status> = flow

    fun install() {
        val link = app.link
        app.playlists.device = { link.myId }
        link.again = ::keepSame
        keepSame(link.core)
        app.playlists.changed = { link.core.changedHere(Thing.PLAYLIST, it.wire()) }
        app.lyricPins.changed = { link.core.changedHere(Thing.LYRICS_LINK, it.wire()) }
        app.lyricOffsets.changed = { link.core.changedHere(Thing.LYRICS_TIMING, it.value.wire()) }
        app.net.changed = { link.core.changedHere(Thing.SERVER, it) }
    }

    private fun keepSame(core: SirenLink) =
        core.keepSame(app.playlists.core(), app.sync.core(), app.lyricPins.dir.path.wire(), File(app.filesDir, LYRIC_STAMPS).path.wire(), Home())

    private inner class Home : ShareHome {
        override fun now() = System.currentTimeMillis()
        override fun pack(text: String) = LinkShare.pack(text)
        override fun unpack(packed: String) = LinkShare.unpack(packed)
        override fun came(device: String) { flow.value = Status(System.currentTimeMillis(), device) }

        override fun files(): List<PhoneSong> = app.library.state.value.let { l -> if (l.loaded && l.permitted) l.songs.map { it.core() } else emptyList() }
        override fun edit(change: PlaylistEdit) = app.playlists.take(change)

        override fun timing(song: String) = app.lyricOffsets.kept(TrackId(song)).let { (shift, start) -> Timing(shift, start) }
        override fun setTiming(song: String, t: Timing) = app.lyricOffsets.putKept(TrackId(song), t.shift, t.start) { app.main.post(it) }
        override fun timed() = app.lyricOffsets.keptIds().map { it.value.wire() }
        /** (its lyrics are read again when it is the one playing) */
        override fun relinked(song: String) {
            app.main.post { app.store.value.track?.takeIf { it.id.value == song }?.let { app.lyrics.again(it) } }
        }

        override fun servers() = app.net.shared.servers().map { it.core() }
        override fun serverStamps() = app.net.shared.stamps()
        override fun putServer(s: Server, at: Long) = app.net.shared.put(NetServer.of(s), at)
        override fun dropServer(id: String, at: Long) = app.net.shared.drop(id, at)
    }

    companion object {
        const val LYRIC_STAMPS = "link_sync_lyrics_v1.json"
        /** A bad or hostile document unpacks to no more than this. */
        private const val MOST = 16 * 1024 * 1024

        fun pack(s: String): String {
            val b = ByteArrayOutputStream()
            GZIPOutputStream(b).use { it.write(s.toByteArray()) }
            return Base64.getEncoder().encodeToString(b.toByteArray())
        }

        fun unpack(z: String): String? = runCatching {
            val out = ByteArrayOutputStream()
            GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(z))).use { gz ->
                val b = ByteArray(16 * 1024)
                while (true) {
                    val n = gz.read(b)
                    if (n < 0) break
                    out.write(b, 0, n)
                    if (out.size() > MOST) return null
                }
            }
            String(out.toByteArray())
        }.getOrNull()
    }
}
