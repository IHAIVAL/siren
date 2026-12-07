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

/**
 * Everything a track shows besides its words, made together: the cover, its colours and its mirror sheet (look/
 * MirrorCanvas: the cover with its four sides and corners, one per track). [sheet] is null where it could not be made,
 * and while it is still being made: [whole] is false then (the cover's picture comes first, b42).
 */
class Art(
    val cover: Bitmap, val palette: Palette, val sheet: com.oneuibook.siren.next.look.MirrorCanvas.Sheet? = null, val whole: Boolean = true,
    /** The cover's foot, where the lyrics preview sits, is light: the preview is drawn dark on it ([PreviewInk]). */
    val footLight: Boolean = PreviewInk.light(cover),
)

/**
 * The lyrics preview's ink (0.0.9 feedback 1, "흰 커버에서 미리보기 가사 안 보임"; the user's pick 12-07 09:14 KST: dark
 * text on a light cover, no dark band): white lines with a shadow, or, where white would stand under 4.5:1 on the cover's
 * foot (its lowest 30 %, which the preview sits over, or over its mirror), dark lines without a shadow. Worked out once
 * per cover, with it, so it changes with the cover.
 */
object PreviewInk {
    /** The foot's share of the cover's height. */
    const val FOOT = 0.3f
    /** White's contrast on the foot under this: dark lines. */
    const val MIN_CONTRAST = 4.5

    /** WCAG relative luminance of an sRGB colour. */
    fun luminance(c: Int): Double {
        fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(Pixels.r(c)) + 0.7152 * ch(Pixels.g(c)) + 0.0722 * ch(Pixels.b(c))
    }

    /** White's contrast on a colour of luminance [l]. */
    fun whiteOn(l: Double) = 1.05 / (l + 0.05)

    /** The foot's luminance: its 8×3 cells (scaled with filtering), averaged. */
    fun footLuminance(cover: Bitmap): Double = runCatching {
        val top = (cover.height * (1f - FOOT)).toInt().coerceIn(0, cover.height - 1)
        val band = Bitmap.createBitmap(cover, 0, top, cover.width, cover.height - top)
        val s = Bitmap.createScaledBitmap(band, 8, 3, true)
        var sum = 0.0
        for (y in 0 until 3) for (x in 0 until 8) sum += luminance(s.getPixel(x, y))
        sum / 24.0
    }.getOrDefault(0.0)

    fun light(cover: Bitmap): Boolean = whiteOn(footLuminance(cover)) < MIN_CONTRAST

    /**
     * Over a Canvas clip (docs/CANVAS_PLAN.md 4.4): the mean luminance of the part [u0],[v0]–[u1],[v1] (shares of the clip,
     * held to it) of one tiny frame [px] ([w] × [h]); null where the preview is not over the clip at all.
     */
    fun region(px: IntArray, w: Int, h: Int, u0: Float, v0: Float, u1: Float, v1: Float): Double? {
        val x0 = (u0.coerceIn(0f, 1f) * w).toInt(); val x1 = (u1.coerceIn(0f, 1f) * w).toInt().coerceAtMost(w)
        val y0 = (v0.coerceIn(0f, 1f) * h).toInt(); val y1 = (v1.coerceIn(0f, 1f) * h).toInt().coerceAtMost(h)
        if (x1 <= x0 || y1 <= y0) return null
        var sum = 0.0; var n = 0
        for (y in y0 until y1) for (x in x0 until x1) { sum += luminance(px[y * w + x]); n++ }
        return sum / n
    }

    /** One whole loop's frames read ([lums]): dark lines where white on their mean would stand under 4.5:1. */
    fun lightOver(lums: List<Double>): Boolean = lums.isNotEmpty() && whiteOn(lums.average()) < MIN_CONTRAST
}

/**
 * Makes [Art] for the playing track and the next two ahead (§3.2), so a song change swaps cover, mirror, background and
 * title at once instead of piece by piece. Covers come over https only (or from this device, [local]) and are kept on disk; at most a few sets stay in
 * memory.
 *
 * Every mirror sheet made is kept on disk too (old NowPlaying.MirrorDisk; b42, user "미러 기능 한번 만든건 전부 캐시하는거
 * 아니었어?": Next made each one again from the cover, the player black for seconds after a cold start on a slow
 * device): [MAX_SHEETS] of them, the ones longest unused deleted first. A song whose sheet is not on disk shows its
 * cover's picture as soon as that is read (an [Art] that is not [Art.whole]), the mirror when it is made.
 */
class TrackArtStore(
    private val cacheDir: File, private val io: ExecutorService,
    /**
     * Where covers are read (the mirror sheets are made on [io]). Its own threads in the app: a song's cover never
     * waits for another song's mirror (0.0.7 check on a slow device: ⏭ soon after a start showed a dim square and then
     * a black cover for seconds, the next song's cover queued behind the first songs' mirrors).
     */
    private val quick: ExecutorService = io,
    private val build: (Bitmap) -> com.oneuibook.siren.next.look.MirrorCanvas.Sheet = com.oneuibook.siren.next.look.MirrorCanvas::build,
    private val fetch: (String) -> ByteArray? = ::download,
) {
    private val made = MutableStateFlow<Map<TrackId, Art>>(emptyMap())
    val ready: StateFlow<Map<TrackId, Art>> = made
    private val memory = object : LruCache<TrackId, Art>(6) {
        override fun entryRemoved(evicted: Boolean, key: TrackId, oldValue: Art, newValue: Art?) {
            if (evicted) made.update { it - key }
        }
    }
    private val pending = HashSet<TrackId>()
    /**
     * Pictures of the songs on this device (local/LocalArt: keys "content://…" and "file://…"), read where the covers
     * are; null: this store reads https only.
     */
    @Volatile var local: ((String) -> Bitmap?)? = null

    /** Builds what [s] needs: the current track and the next two (never waits for one in progress). */
    fun follow(s: PlayerState) {
        for (t in s.prebuild) request(t)
    }

    /** One more song's art (the one a swipe on the cover brings in). */
    fun want(t: Track) = request(t)

    /** A song's picture changed (the user's own cover for an on-device album): it is made again from [t]'s address now. */
    fun remake(t: Track) {
        synchronized(this) { memory.remove(t.id) }
        request(t)
    }

    @Synchronized
    private fun request(t: Track) {
        val url = t.artUrl ?: return
        if (memory.get(t.id)?.whole == true || !pending.add(t.id)) return
        quick.execute {
            val first = runCatching { first(url) }.getOrNull()
            if (first != null) publish(t.id, first)
            if (first == null || first.whole) { synchronized(this) { pending.remove(t.id) }; return@execute }
            io.execute {
                val sheet = runCatching { build(first.cover) }.getOrNull()
                publish(t.id, Art(first.cover, first.palette, sheet, footLight = first.footLight))
                synchronized(this) { pending.remove(t.id) }
                // (written after the songs waiting for their art: the file is for the next time)
                sheet?.let { sh -> io.execute { runCatching { saveSheet(url, sh) } } }
            }
        }
    }

    @Synchronized
    private fun publish(id: TrackId, art: Art) { memory.put(id, art); made.update { it + (id to art) } }

    /** The cover and its colours, with the mirror sheet where the disk has it. */
    private fun first(url: String): Art? {
        val cover = if (com.oneuibook.siren.next.local.LocalArt.isLocal(url)) local?.invoke(url) ?: return null else decode(url) ?: return null
        val palette = CoverPalette.pick(CoverPalette.corners(cover))
        val sheet = runCatching { loadSheet(url) }.getOrNull()
        return Art(cover, palette, sheet, whole = sheet != null)
    }

    private fun decode(url: String): Bitmap? {
        val bytes = cached(url) ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= MAX_COVER_PX) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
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

    // ---- the mirror sheets on disk ----

    private fun sheetDir() = File(cacheDir, SHEET_DIR)
    private fun sheetFile(url: String) = File(sheetDir(), sha1(url) + ".png")

    /**
     * Mirror sheets made ahead for the liked songs (pregen/Pregen, old MirrorDisk.likedDir): read like the ones in the
     * cache, kept apart from them (up to Pregen's budget, never trimmed to [MAX_SHEETS]). Null: none.
     */
    @Volatile var likedDir: File? = null

    private fun likedFile(url: String) = likedDir?.let { File(it, sha1(url) + ".png") }

    private fun loadSheet(url: String): com.oneuibook.siren.next.look.MirrorCanvas.Sheet? {
        val f = sheetFile(url).takeIf { it.isFile && it.length() > 0L } ?: likedFile(url) ?: return null
        if (!f.isFile || f.length() == 0L) return null
        val cell = com.oneuibook.siren.next.look.MirrorCanvas.CELL
        val margin = com.oneuibook.siren.next.look.MirrorCanvas.margin()
        val bmp = BitmapFactory.decodeFile(f.path)
        // (a file cut short, or one made by another recipe: made again)
        if (bmp == null || bmp.width != cell + 2 * margin || bmp.height != bmp.width) { f.delete(); return null }
        f.setLastModified(System.currentTimeMillis())
        return com.oneuibook.siren.next.look.MirrorCanvas.Sheet(bmp, cell, margin)
    }

    private fun writeSheet(f: File, sheet: com.oneuibook.siren.next.look.MirrorCanvas.Sheet): Boolean {
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        val ok = tmp.outputStream().use { sheet.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!ok || !tmp.renameTo(f)) { tmp.delete(); return false }
        return true
    }

    private fun saveSheet(url: String, sheet: com.oneuibook.siren.next.look.MirrorCanvas.Sheet) {
        val dir = sheetDir().apply { mkdirs() }
        if (!writeSheet(sheetFile(url), sheet)) return
        val all = dir.listFiles { x -> x.name.endsWith(".png") } ?: return
        if (all.size > MAX_SHEETS) for (old in all.sortedBy { it.lastModified() }.take(all.size - MAX_SHEETS)) old.delete()
    }

    // ---- made ahead (pregen/Pregen) ----

    /**
     * The liked song's cover [url] with its mirror sheet kept in [likedDir] (the calling thread; old
     * NowPlaying.pregenMirror): one the cache has already is copied there, else it is made from the cover. True when the
     * song has one there now.
     */
    fun ahead(url: String): Boolean {
        val f = likedFile(url) ?: return false
        if (f.isFile && f.length() > 0L) return true
        val c = sheetFile(url)
        if (c.isFile && c.length() > 0L && runCatching { f.parentFile?.mkdirs(); c.copyTo(f, overwrite = true) }.isSuccess) return true
        if (!url.startsWith("https://")) return false
        val cover = decode(url) ?: return false
        val sheet = runCatching { build(cover) }.getOrNull() ?: return false
        return writeSheet(f, sheet)
    }

    /** Bytes of the sheets made ahead. */
    fun aheadBytes(): Long = likedDir?.listFiles()?.sumOf { it.length() } ?: 0L

    /** A song no longer liked: its sheet made ahead goes. */
    fun dropAhead(url: String) { likedFile(url)?.delete() }

    /** Settings: every sheet made ahead goes. */
    fun clearAhead() { likedDir?.listFiles()?.forEach { it.delete() } }

    companion object {
        const val MAX_COVER_PX = 1280
        /** The sheets made ahead for the liked songs (old likedDir), in files/. */
        const val LIKED_DIR = "mirrors_liked"
        /** The mirror sheets' folder (its name changes with the recipe) and how many are kept (old MirrorDisk: 240 files, two a song). */
        const val SHEET_DIR = "mirrors_n1"
        const val MAX_SHEETS = 120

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
 * (or has none) appears with what there is of it.
 */
object ShownTrack {
    const val WAIT_MS = 1500L

    data class Shown(val track: Track?, val art: Art?)

    /** [since]: when [current] became the playing track. */
    fun pick(current: Track?, previous: Shown, ready: Map<TrackId, Art>, since: Long, now: Long): Shown {
        if (current == null) return Shown(null, null)
        val art = ready[current.id]
        if (art != null && art.whole) return Shown(current, art)
        // (the same song: what it has, never back from its whole art to the cover alone)
        if (current.id == previous.track?.id) return if (art == null || previous.art?.whole == true) previous.copy(track = current) else Shown(current, art)
        // (b42: with nothing shown yet, after a start, the cover's picture as soon as it is read, the mirror when it is
        // made; the player was black until both were. Over another song the new one still waits for all of it.)
        if (art != null && previous.track == null) return Shown(current, art)
        if (current.artUrl == null || now - since >= WAIT_MS) return Shown(current, art)
        return previous
    }
}
