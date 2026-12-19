package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.Executor

/**
 * 3.2.0 C1, the user's own moving covers (docs/CUSTOM_MOTION_PLAN.md 4; user 12-19 "움직이는 커버-특정 규격 만족하면 셀프로
 * 코스텀 가능하게?"): videos the user picked, bound to a song or an album, kept on this device and shown as a third source
 * of [Clip] beside Canvas and Apple's moving covers (the player's one ClipShow / CanvasLayer path).
 *
 *  - Files: [dir]/`<id>.mp4` (sound taken off) and `<id>.jpg` (its first picture, the still a song change shows first);
 *    a square one's first picture also as the player's cover, [coverDir]/`mm_<id>.jpg`. `<id>` = the first 24 hex of the
 *    stripped file's SHA-1, so one video bound to many songs is kept once. Data, not cache: nothing goes by itself.
 *  - Record ([recordFile], files/keep/my_motion.json): `clips` (id → shape, size, length, bytes), `binds` (key → clip id,
 *    when, a name to show, the song's length) and `gone` (key → when it was taken off; for the link sync to come, C7).
 *  - Keys ([Keys]): a song `t:<TrackId>`; the same song on another source `n:<title>|<first artist>` with its length
 *    within [NAME_MS]; an album `a:<first artist>|<album>`. One song's clip: its own, then its name's, then its album's
 *    (user card 12-19 19:21 KST "내 영상 먼저": before Canvas and Apple, which the player sees to).
 *  - [stage] reads a picked file into [dir] and judges it ([MyMotionGate]); [bindSong] / [bindAlbum] keep the staged file
 *    and write the bind; [cancel] drops it. Nothing is fetched from anywhere: only the picker's own stream is read.
 *
 * [ready]: the clips of the songs [follow] was given (the playing one and the next ones) and [keepBack]'s, as Canvas's.
 * [changes] counts every bind and unbind, so the player's art is made again ([TrackArtStore.remake]).
 */
class MyMotionStore(
    private val dir: File,
    private val coverDir: File,
    recordFile: File,
    private val io: Executor,
    private val probe: (File) -> MyMotionGate.Probe? = ClipProbe::read,
    private val strip: (File, File) -> IntArray? = { a, b -> ClipStrip.videoOnly(a, b) },
    private val firstPicture: (File, File, Int) -> Boolean = { a, b, px -> ClipStrip.firstPicture(a, b, px) },
    /** A tall clip's baked black bands, as Canvas's (null: none / could not read). */
    private val judge: (File) -> ClipBands.Verdict? = { f -> ClipBands.of(f) },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** A file read and judged, waiting for "넣기" (or dropped). [clip] is null when it could not be made at all. */
    class Staged(val probe: MyMotionGate.Probe?, val verdict: MyMotionGate.Verdict?, val clip: Clip?, val id: String?, val refused: Refusal?) {
        val ok: Boolean get() = refused == null && verdict?.ok == true && clip != null && id != null
    }

    /** Why a file was refused before its lines could be judged. */
    enum class Refusal { READ, TOO_LARGE, NOT_VIDEO }

    enum class Put { OK, FULL, NOT_STAGED }

    /** What one bind is, for Settings' list. */
    class Entry(val key: String, val label: String, val album: Boolean, val shape: MyMotionGate.Shape, val bytes: Long, val clip: Clip)

    private val record = MyMotionRecord(recordFile)

    private val made = MutableStateFlow<Map<TrackId, Clip>>(emptyMap())
    val ready: StateFlow<Map<TrackId, Clip>> = made

    private val changed = MutableStateFlow(0)
    val changes: StateFlow<Int> = changed

    /** Why the last picked file was not taken (the self test's `my motion:` line), or null. */
    @Volatile var lastRefusal: String? = null
        private set

    private var followed: List<Track> = emptyList()
    private var back: Track? = null

    /** The playing song and the next ones: each one's clip, if it has one. Reads the record only (no file is opened). */
    fun follow(s: PlayerState) {
        synchronized(this) { followed = s.prebuild }
        publish()
    }

    /** The song before the playing one (as CanvasStore.keepBack). */
    fun keepBack(t: Track?) {
        synchronized(this) { back = t }
        publish()
    }

    private fun publish() {
        val ts = synchronized(this) { followed + listOfNotNull(back) }
        val m = LinkedHashMap<TrackId, Clip>()
        for (t in ts) clipFor(t)?.let { m[t.id] = it }
        if (m != made.value) made.value = m
    }

    /**
     * [t]'s clip: its own, then the same song's by name and length, then its album's; null: none. Kept per song until the
     * next bind or unbind: the player and its art ask on every change of the state.
     */
    fun clipFor(t: Track): Clip? {
        synchronized(memo) { if (t in memo) return memo[t] }
        val c = songClip(t) ?: albumClip(t.artist, t.album)
        synchronized(memo) { if (memo.size >= MEMO) memo.clear(); memo[t] = c }
        return c
    }

    /** By the whole song (its name, album and length are part of the answer). */
    private val memo = HashMap<Track, Clip?>()

    /** The clip bound to [t] itself (by its id, or the same song by name and length). */
    fun songClip(t: Track): Clip? {
        record.bind(Keys.track(t))?.let { b -> clipOf(b.clip)?.let { return it } }
        val n = Keys.name(t) ?: return null
        val b = record.bind(n) ?: return null
        if (t.durationMs > 0L && b.ms > 0L && kotlin.math.abs(t.durationMs - b.ms) > NAME_MS) return null
        return clipOf(b.clip)
    }

    /** The clip bound to the album [album] of [artist] (the album page asks this too). */
    fun albumClip(artist: String, album: String): Clip? {
        val k = Keys.album(artist, album) ?: return null
        return record.bind(k)?.let { clipOf(it.clip) }
    }

    /**
     * The player's cover for [t] (user card 12-19 20:27 KST "첫 장면으로 바꾸기"): a square clip's first picture as a key
     * [com.oneuibook.siren.next.local.LocalArt] reads ("file://…covers/mm_<id>.jpg?v=<id>"), so its cover, mirror,
     * background and the bottom bar's picture are of the clip; null: the song's own cover.
     */
    fun coverKey(t: Track): String? {
        val c = clipFor(t) ?: return null
        if (!c.onCover) return null
        val id = c.file.nameWithoutExtension
        val f = coverFile(id).takeIf { it.isFile && it.length() > 0L } ?: return null
        return "file://" + f.path + "?v=" + id
    }

    private fun coverFile(id: String) = File(coverDir, COVER_PREFIX + id + ".jpg")

    private fun clipOf(id: String): Clip? {
        val r = record.clip(id) ?: return null
        val f = File(dir, "$id.mp4").takeIf { it.isFile && it.length() > 0L } ?: return null
        val cut = if (r.bt > 0 && r.bb > 0) ClipBands.Cut(r.bt, r.bb) else null
        return Clip(f, r.w, r.h, cut, onCover = r.shape == MyMotionGate.Shape.SQUARE)
    }

    // ---- taking a file in ----

    /**
     * Reads the picked file from [open] into [dir], at most [MyMotionGate.MAX_READ]; reads what it is, takes its sound off,
     * makes its first picture and judges it. Blocking: off the main thread. A file refused leaves nothing behind; one
     * judged stays staged until [bindSong] / [bindAlbum] or [cancel].
     */
    fun stage(open: () -> InputStream?): Staged {
        dir.mkdirs()
        clearStage()
        val raw = File(dir, STAGE + ".part")
        val read = runCatching {
            open()?.use { ins ->
                raw.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MyMotionGate.MAX_READ) return@runCatching -1L
                        out.write(buf, 0, n)
                    }
                    total
                }
            }
        }.getOrNull()
        if (read == null || read == 0L) return refuse(Refusal.READ, raw)
        if (read < 0L) return refuse(Refusal.TOO_LARGE, raw)
        val p0 = runCatching { probe(raw) }.getOrNull() ?: return refuse(Refusal.NOT_VIDEO, raw)
        val bare = File(dir, STAGE + ".mp4")
        val size = runCatching { strip(raw, bare) }.getOrNull()
        raw.delete()
        val bytes = if (size != null && size.size >= 2 && bare.isFile) bare.length() else -1L
        val still = File(dir, STAGE + ".jpg")
        val plays = bytes > 0L && runCatching { firstPicture(bare, still, ClipStrip.STILL_MAX) }.getOrDefault(false) && still.length() > 0L
        val p = p0.copy(bytes = bytes, plays = plays)
        val v = MyMotionGate.check(p)
        val id = if (bytes > 0L) runCatching { sha1(bare).take(24) }.getOrNull() else null
        val clip = if (bytes > 0L && v.shape != null) Clip(bare, p.w, p.h, onCover = v.shape == MyMotionGate.Shape.SQUARE) else null
        lastRefusal = if (v.ok) null else "lines: " + v.failed.joinToString(",") { it.name.lowercase() }
        return Staged(p, v, clip, id, null)
    }

    private fun refuse(why: Refusal, vararg drop: File): Staged {
        drop.forEach { it.delete() }
        lastRefusal = why.name.lowercase()
        return Staged(null, null, null, null, why)
    }

    /** The staged file is not wanted. */
    fun cancel() = clearStage()

    private fun clearStage() { dir.listFiles { f -> f.name.startsWith(STAGE) }?.forEach { it.delete() } }

    /** Binds the staged clip to the song [t] (its id and its name with its length). */
    fun bindSong(t: Track, st: Staged): Put {
        val keys = listOfNotNull(Keys.track(t), Keys.name(t))
        return keep(st, keys, label(t.title, t.artist), t.durationMs)
    }

    /** Binds the staged clip to the album [album] of [artist]. */
    fun bindAlbum(artist: String, album: String, st: Staged): Put {
        val k = Keys.album(artist, album) ?: return Put.NOT_STAGED
        return keep(st, listOf(k), label(album, Keys.firstArtist(artist)), 0L)
    }

    private fun label(a: String, b: String) = listOf(a, b).filter { it.isNotBlank() }.joinToString(" · ")

    @Synchronized
    private fun keep(st: Staged, keys: List<String>, label: String, ms: Long): Put {
        val id = st.id ?: return Put.NOT_STAGED
        val p = st.probe ?: return Put.NOT_STAGED
        val shape = st.verdict?.shape ?: return Put.NOT_STAGED
        if (!st.ok) return Put.NOT_STAGED
        val bare = File(dir, STAGE + ".mp4")
        val mp4 = File(dir, "$id.mp4")
        val fresh = !(mp4.isFile && mp4.length() > 0L && record.clip(id) != null)
        if (fresh) {
            if (!bare.isFile) return Put.NOT_STAGED
            // (the old binds' files that this one takes the place of do not count: they go when it is in)
            val freed = keys.mapNotNull { k -> record.bind(k)?.clip }.distinct().filter { c -> record.users(c).all { it in keys } }
                .sumOf { c -> File(dir, "$c.mp4").length() }
            if (bytes() - freed + bare.length() > MyMotionGate.TOTAL_CAP) return Put.FULL
            mp4.delete()
            if (!bare.renameTo(mp4)) return Put.NOT_STAGED
            val still = File(dir, STAGE + ".jpg")
            File(dir, "$id.jpg").delete()
            still.renameTo(File(dir, "$id.jpg"))
            if (shape == MyMotionGate.Shape.SQUARE) {
                coverDir.mkdirs()
                val part = File(coverDir, COVER_PREFIX + id + ".jpg.part")
                if (runCatching { firstPicture(mp4, part, COVER_PX) }.getOrDefault(false) && part.length() > 0L) part.renameTo(coverFile(id)) else part.delete()
            }
            val bands = if (shape == MyMotionGate.Shape.TALL) runCatching { judge(mp4) }.getOrNull()?.takeIf { !it.unread }?.cut(p.h) else null
            record.putClip(id, MyMotionRecord.ClipRec(shape, p.w, p.h, p.ms, mp4.length(), clock(), bands?.top ?: 0, bands?.bottom ?: 0))
        }
        clearStage()
        val now = clock()
        val before = keys.mapNotNull { record.bind(it)?.clip }
        for (k in keys) record.putBind(k, MyMotionRecord.Bind(id, now, label, ms))
        before.filter { it != id }.distinct().forEach { tidyClip(it) }
        changedNow()
        return Put.OK
    }

    /** Takes [t]'s own clip off (its id and its name); its album's stays. */
    fun unbindSong(t: Track) {
        val own = record.bind(Keys.track(t))?.clip
        // (its name's bind goes with it when it is the same clip, or when the song had only its name's: another
        // source's copy of the song bound by itself keeps its own)
        val name = Keys.name(t)?.takeIf { n -> record.bind(n)?.let { b -> own == null || b.clip == own } == true }
        unbind(listOfNotNull(Keys.track(t), name))
    }

    /** Takes the album's clip off. */
    fun unbindAlbum(artist: String, album: String) = Keys.album(artist, album)?.let { unbind(listOf(it)) }

    /** Takes one bind off by its key (Settings' list). */
    fun remove(key: String) = unbind(listOf(key))

    @Synchronized
    private fun unbind(keys: List<String>) {
        val clips = keys.mapNotNull { record.bind(it)?.clip }.distinct()
        val now = clock()
        for (k in keys) if (record.bind(k) != null) record.drop(k, now)
        clips.forEach { tidyClip(it) }
        changedNow()
    }

    /** A clip no bind uses any more: its files and its line go. */
    private fun tidyClip(id: String) {
        if (record.users(id).isNotEmpty()) return
        File(dir, "$id.mp4").delete(); File(dir, "$id.jpg").delete(); coverFile(id).delete()
        record.dropClip(id)
    }

    /**
     * At start, off the main thread: a file in [dir] or a cover of ours in [coverDir] that no clip line names goes (a
     * stage left by a killed app, a clip whose line was never written).
     */
    fun tidy() = io.execute {
        synchronized(this) {
            val ids = record.clipIds().filter { record.users(it).isNotEmpty() }.toSet()
            for (c in record.clipIds()) if (c !in ids) tidyClip(c)
            dir.listFiles()?.forEach { f -> if (f.nameWithoutExtension.substringBefore('.') !in ids) f.delete() }
            coverDir.listFiles { f -> f.name.startsWith(COVER_PREFIX) }?.forEach { f ->
                if (f.name.removePrefix(COVER_PREFIX).substringBefore('.') !in ids) f.delete()
            }
        }
    }

    private fun changedNow() { synchronized(memo) { memo.clear() }; changed.update { it + 1 }; publish() }

    // ---- Settings and the self test ----

    /** Every bind, songs and albums, newest first. */
    fun list(): List<Entry> = record.binds().filter { (k, _) -> !k.startsWith("n:") }
        .sortedByDescending { it.second.at }
        .mapNotNull { (k, b) ->
            val r = record.clip(b.clip) ?: return@mapNotNull null
            val c = clipOf(b.clip) ?: return@mapNotNull null
            Entry(k, b.label, k.startsWith("a:"), r.shape, r.bytes, c)
        }

    /** Bytes of the kept clips (the stills and covers not counted). */
    fun bytes(): Long = dir.listFiles { f -> f.name.endsWith(".mp4") && !f.name.startsWith(STAGE) }?.sumOf { it.length() } ?: 0L

    /** (clips kept, songs bound, albums bound). */
    fun counts(): Triple<Int, Int, Int> {
        val b = record.binds().map { it.first }
        return Triple(record.clipIds().size, b.count { it.startsWith("t:") }, b.count { it.startsWith("a:") })
    }

    /** The keys of one song / album, normalized as the record writes them. */
    object Keys {
        fun track(t: Track) = "t:" + t.id.value
        fun firstArtist(a: String) = a.substringBefore(", ").trim()

        /** `n:<title>|<first artist>` ([ArtistArt.title], [ArtistArt.norm]: Hangul, kana and kanji stay); null: a part is empty. */
        fun name(t: Track): String? {
            val n = ArtistArt.title(t.title).ifEmpty { ArtistArt.norm(t.title) }
            val a = ArtistArt.norm(firstArtist(t.artist))
            return if (n.isEmpty() || a.isEmpty()) null else "n:$n|$a"
        }

        /** `a:<first artist>|<album>`; null: either is empty. */
        fun album(artist: String, album: String): String? {
            val n = ArtistArt.title(album).ifEmpty { ArtistArt.norm(album) }
            val a = ArtistArt.norm(firstArtist(artist))
            return if (n.isEmpty() || a.isEmpty()) null else "a:$a|$n"
        }
    }

    companion object {
        const val DIR = "my_motion"
        const val RECORD = "keep/my_motion.json"
        /** The player's covers' folder (LocalArt reads "file://" keys from there only). */
        const val COVER_DIR = "covers"
        const val COVER_PREFIX = "mm_"
        /** The cover made from a square clip's first picture, px a side at most (the player reads covers up to 1280). */
        const val COVER_PX = 1080
        /** The same song on another source: its length within this of the one bound. */
        const val NAME_MS = 3_000L
        /** Songs whose answer [clipFor] keeps. */
        private const val MEMO = 64
        private const val STAGE = "in"

        private fun sha1(f: File): String {
            val md = MessageDigest.getInstance("SHA-1")
            f.inputStream().use { ins -> val b = ByteArray(64 * 1024); while (true) { val n = ins.read(b); if (n < 0) break; md.update(b, 0, n) } }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/** The record of the user's moving covers: clips, binds and the binds taken off. One JSON file. */
class MyMotionRecord(private val file: File) {
    data class ClipRec(val shape: MyMotionGate.Shape, val w: Int, val h: Int, val ms: Long, val bytes: Long, val at: Long, val bt: Int = 0, val bb: Int = 0)
    data class Bind(val clip: String, val at: Long, val label: String, val ms: Long = 0L)

    private var clips: HashMap<String, ClipRec>? = null
    private var binds: LinkedHashMap<String, Bind>? = null
    private var gone: HashMap<String, Long>? = null

    @Synchronized fun clip(id: String): ClipRec? { load(); return clips!![id] }
    @Synchronized fun bind(key: String): Bind? { load(); return binds!![key] }
    @Synchronized fun binds(): List<Pair<String, Bind>> { load(); return binds!!.map { it.key to it.value } }
    @Synchronized fun clipIds(): List<String> { load(); return clips!!.keys.toList() }
    @Synchronized fun users(id: String): List<String> { load(); return binds!!.filterValues { it.clip == id }.keys.toList() }
    @Synchronized fun gone(key: String): Long? { load(); return gone!![key] }
    @Synchronized fun putClip(id: String, c: ClipRec) { load(); clips!![id] = c; save() }
    @Synchronized fun putBind(key: String, b: Bind) { load(); binds!![key] = b; gone!!.remove(key); save() }
    @Synchronized fun drop(key: String, at: Long) { load(); binds!!.remove(key); gone!![key] = at; save() }
    @Synchronized fun dropClip(id: String) { load(); clips!!.remove(id); save() }

    private fun load() {
        if (clips != null) return
        val cc = HashMap<String, ClipRec>(); val bb = LinkedHashMap<String, Bind>(); val gg = HashMap<String, Long>()
        runCatching {
            val o = JSONObject(file.readText())
            o.optJSONObject("clips")?.let { c -> for (k in c.keys()) c.optJSONObject(k)?.let { e ->
                val shape = MyMotionGate.Shape.of(e.optString("s")) ?: return@let
                cc[k] = ClipRec(shape, e.optInt("w"), e.optInt("h"), e.optLong("ms"), e.optLong("b"), e.optLong("t"), e.optInt("bt"), e.optInt("bb"))
            } }
            o.optJSONObject("binds")?.let { b -> for (k in b.keys()) b.optJSONObject(k)?.let { e ->
                val c = e.optString("c"); if (c.isNotEmpty()) bb[k] = Bind(c, e.optLong("t"), e.optString("l"), e.optLong("ms"))
            } }
            o.optJSONObject("gone")?.let { g -> for (k in g.keys()) gg[k] = g.optLong(k) }
        }
        clips = cc; binds = bb; gone = gg
    }

    private fun save() {
        val c = JSONObject(); for ((k, v) in clips!!) c.put(k, JSONObject().put("s", v.shape.key).put("w", v.w).put("h", v.h).put("ms", v.ms).put("b", v.bytes).put("t", v.at)
            .also { e -> if (v.bt > 0 || v.bb > 0) e.put("bt", v.bt).put("bb", v.bb) })
        val b = JSONObject(); for ((k, v) in binds!!) b.put(k, JSONObject().put("c", v.clip).put("t", v.at).put("l", v.label).also { e -> if (v.ms > 0L) e.put("ms", v.ms) })
        val g = JSONObject(); for ((k, v) in gone!!) g.put(k, v)
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(JSONObject().put("v", 1).put("clips", c).put("binds", b).put("gone", g).toString())
            if (!tmp.renameTo(file)) tmp.delete()
        }
    }
}

/** Reads what a video file is (its video track), for [MyMotionGate]; null: no video track could be read. */
object ClipProbe {
    fun read(f: File): MyMotionGate.Probe? {
        val ex = android.media.MediaExtractor()
        try {
            ex.setDataSource(f.path)
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return null
            val fmt = ex.getTrackFormat(track)
            val mime = fmt.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
            fun int(k: String) = if (fmt.containsKey(k)) runCatching { fmt.getInteger(k) }.getOrDefault(-1) else -1
            val w0 = int(android.media.MediaFormat.KEY_WIDTH); val h0 = int(android.media.MediaFormat.KEY_HEIGHT)
            val rot = int(android.media.MediaFormat.KEY_ROTATION).coerceAtLeast(0)
            val (w, h) = if (rot == 90 || rot == 270) h0 to w0 else w0 to h0
            ex.selectTrack(track)
            var frames = 0; var last = 0L; var first = -1L
            while (true) {
                val t = ex.sampleTime
                if (t < 0) break
                if (first < 0) first = t
                last = maxOf(last, t)
                frames++
                if (!ex.advance()) break
            }
            val durUs = if (fmt.containsKey(android.media.MediaFormat.KEY_DURATION)) fmt.getLong(android.media.MediaFormat.KEY_DURATION) else last - maxOf(first, 0L)
            var transfer = int(android.media.MediaFormat.KEY_COLOR_TRANSFER)
            if (transfer < 0 && android.os.Build.VERSION.SDK_INT >= 30) transfer = runCatching {
                val r = android.media.MediaMetadataRetriever()
                try { r.setDataSource(f.path); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull() ?: -1 } finally { r.release() }
            }.getOrDefault(-1)
            val hdr = MyMotionGate.hdr(mime, transfer, int(android.media.MediaFormat.KEY_PROFILE))
            return MyMotionGate.Probe(mime, w, h, durUs / 1000L, frames, hdr)
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { ex.release() }
        }
    }
}
