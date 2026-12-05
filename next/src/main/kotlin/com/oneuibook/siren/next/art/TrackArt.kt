package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ExecutorService

/** Everything a track shows besides its words: the cover, the mirror sheet and the colours, made together. */
class Art(val cover: Bitmap, val sheet: Bitmap, val palette: Palette)

/**
 * Makes [Art] for the playing track and the next two ahead (§3.2), so a song change swaps cover, mirror, background and
 * title at once instead of piece by piece. Covers come over https only and are kept on disk; at most a few sets stay in
 * memory.
 */
class TrackArtStore(private val cacheDir: File, private val io: ExecutorService, private val fetch: (String) -> ByteArray? = ::download) {
    private val made = MutableStateFlow<Map<TrackId, Art>>(emptyMap())
    val ready: StateFlow<Map<TrackId, Art>> = made
    private val memory = object : LruCache<TrackId, Art>(6) {
        override fun entryRemoved(evicted: Boolean, key: TrackId, oldValue: Art, newValue: Art?) {
            if (evicted) made.update { it - key }
        }
    }
    private val pending = HashSet<TrackId>()

    /** Builds what [s] needs: the current track and the next two (never waits for one in progress). */
    fun follow(s: PlayerState) {
        for (t in s.prebuild) request(t)
    }

    @Synchronized
    private fun request(t: Track) {
        val url = t.artUrl ?: return
        if (memory.get(t.id) != null || !pending.add(t.id)) return
        io.execute {
            val art = runCatching { make(url) }.getOrNull()
            synchronized(this) {
                pending.remove(t.id)
                if (art != null) { memory.put(t.id, art); made.update { it + (t.id to art) } }
            }
        }
    }

    private fun make(url: String): Art? {
        val bytes = cached(url) ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= MAX_COVER_PX) sample *= 2
        val cover = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val small = Bitmap.createScaledBitmap(cover, MirrorSheet.COVER, MirrorSheet.COVER, true)
        val px = IntArray(MirrorSheet.COVER * MirrorSheet.COVER)
        small.getPixels(px, 0, MirrorSheet.COVER, 0, 0, MirrorSheet.COVER, MirrorSheet.COVER)
        val sheetPx = MirrorSheet.build(px)
        val sheet = Bitmap.createBitmap(sheetPx, MirrorSheet.SIZE, MirrorSheet.SIZE, Bitmap.Config.ARGB_8888)
        val palette = CoverPalette.pick(CoverPalette.corners(px, MirrorSheet.COVER, MirrorSheet.COVER))
        return Art(cover, sheet, palette)
    }

    private fun cached(url: String): ByteArray? {
        if (!url.startsWith("https://")) return null
        val dir = File(cacheDir, "covers").apply { mkdirs() }
        val f = File(dir, sha1(url))
        if (f.isFile && f.length() > 0) return f.readBytes()
        val b = fetch(url) ?: return null
        runCatching { val tmp = File(dir, f.name + ".tmp"); tmp.writeBytes(b); tmp.renameTo(f) }
        return b
    }

    companion object {
        const val MAX_COVER_PX = 1280

        private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

        fun download(url: String): ByteArray? = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 8000
            c.readTimeout = 15000
            try { if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null } finally { c.disconnect() }
        }.getOrNull()
    }
}

/**
 * Which track the player shows (§3.2, user 12-03): a new song appears only once its art is ready, cover, mirror,
 * background and title together; until then the previous one stays. A song whose art does not come within [WAIT_MS]
 * (or has none) appears without it.
 */
object ShownTrack {
    const val WAIT_MS = 1500L

    data class Shown(val track: Track?, val art: Art?)

    /** [since]: when [current] became the playing track. */
    fun pick(current: Track?, previous: Shown, ready: Map<TrackId, Art>, since: Long, now: Long): Shown {
        if (current == null) return Shown(null, null)
        val art = ready[current.id]
        if (art != null) return Shown(current, art)
        if (current.id == previous.track?.id) return previous.copy(track = current)
        if (current.artUrl == null || now - since >= WAIT_MS) return Shown(current, null)
        return previous
    }
}
