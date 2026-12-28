package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.wire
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
import java.security.MessageDigest
import java.util.concurrent.ExecutorService

/**
 * Everything a track shows besides its words, made together: the cover, its colours and its mirror sheet (look/
 * MirrorCanvas: the cover with its four sides and corners, one per track). [sheet] is null where it could not be made,
 * and while it is still being made: [whole] is false then (the cover's picture comes first, b42).
 */
class Art(
    val cover: Bitmap, val palette: Palette, val sheet: com.oneuibook.siren.next.look.MirrorCanvas.Sheet? = null, val whole: Boolean = true,
    /** The picture [cover] is the middle square of, wider than high (a video's, the user's wide photo): drawn where it stands whole ([com.oneuibook.siren.next.layout.VideoPlace]). */
    val wide: Bitmap? = null,
) {
    /** [wide]'s width over its height; 1 with none. */
    val shape: Float get() = wide?.let { it.width / it.height.coerceAtLeast(1).toFloat() } ?: 1f
}
// (3.3.0 E5, user card 12-20 01:54 KST "재생 표시 전부 + 앨범 목록": the widget shows the user's cover too; the song's own
// cover kept apart for it (3.2.0's Art.plain) is gone)

/**
 * Makes [Art] for the playing track and the next two ahead (§3.2), so a song change swaps cover, mirror, background and
 * title at once instead of piece by piece. Covers come over https only (or from this device, [local]) and are kept on disk; at most a few sets stay in
 * memory.
 *
 * Every mirror sheet made is kept on disk too (old NowPlaying.MirrorDisk; b42, user "미러 기능 한번 만든건 전부 캐시하는거
 * 아니었어?": Next made each one again from the cover, the player black for seconds after a cold start on a slow
 * device): [MAX_SHEETS] of them, the ones longest unused deleted first.
 *
 * A cover is never published without a mirror (0.0.15 b65 G11, user "미러가 커버랑 같이 안 움직임", a repeat report): a
 * song whose sheet is not on disk gets a quick low-res sheet made with the cover ([MirrorCanvas.QUICK_CELL], a few ms)
 * and published with it, and the full sheet takes its place when it is made ([Art.whole] from then). The full sheets are
 * made one at a time in a queue of this store's own, so the song a ⏭ brings in ([want]) goes to its head and a song that
 * has fallen out of what is needed is dropped.
 */
class TrackArtStore(
    private val cacheDir: File, private val io: ExecutorService,
    /**
     * Where covers are read (the mirror sheets are made on [io]). Its own threads in the app: a song's cover never
     * waits for another song's mirror (0.0.7 check on a slow device: ⏭ soon after a start showed a dim square and then
     * a black cover for seconds, the next song's cover queued behind the first songs' mirrors).
     */
    private val quick: ExecutorService = io,
    private val build: (Bitmap, Int) -> com.oneuibook.siren.next.look.MirrorCanvas.Sheet = com.oneuibook.siren.next.look.MirrorCanvas::build,
    /**
     * The sheet of a video's picture (2.8.5, user 12-13 "미러 예외: 동영상 / 좌우를 그냥 원본 이미지 쓰자"): the picture's own
     * left and right beside the cover instead of the cover turned over.
     */
    private val buildWide: (Bitmap, Int) -> com.oneuibook.siren.next.look.MirrorCanvas.Sheet = com.oneuibook.siren.next.look.MirrorCanvas::buildWide,
    /** A test's answers in the network's place. */
    private val fetch: ((String) -> ByteArray?)? = null,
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

    /**
     * 3.2.0 C2 (docs/CUSTOM_MOTION_PLAN.md 5; user card 12-19 20:27 KST "첫 장면으로 바꾸기"): the picture the player
     * shows for a song in place of its cover (a square moving cover of the user's own: its first picture; 3.3.0 a cover
     * photo of theirs), so the cover, its mirror, the background, the bottom bar's picture and the widget's are of it;
     * null: the song's [Track.artUrl].
     */
    @Volatile var artOf: ((Track) -> String?)? = null

    /**
     * 3.3.0 E4 (docs/COVER_EDIT_PLAN.md 3): for a cover [artOf] gave, the whole picture it is the middle square of (the
     * user's wide cover photo), so its mirror sheet has the picture's own sides beside the cover, as a video's; null: none.
     */
    @Volatile var wideOf: ((String) -> Bitmap?)? = null

    /**
     * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 3): a store of [artOf]'s pictures only, no song's own cover (the art of Apple's
     * moving covers, made from their first pictures): a song [artOf] gives nothing for gets no art here.
     */
    @Volatile var ownOnly = false

    /** A wide cover's whole picture is kept with it ([Art.wide]); false where nothing shows it (the PC). */
    @Volatile var keepsWide = true

    /** The address of the picture [t] is shown with. */
    private fun urlOf(t: Track): String? = artOf?.let { f -> runCatching { f(t) }.getOrNull() } ?: t.artUrl.takeIf { !ownOnly }

    /** Builds what [s] needs: the current track and the next two (never waits for one in progress). */
    fun follow(s: PlayerState) {
        val ids = s.prebuild.map { it.id }
        synchronized(this) { needed.clear(); needed += ids; front = s.track?.id }
        for (t in s.prebuild) request(t)
    }

    /** One more song's art, before everything else (the one ⏭ or a swipe on the cover brings in, b65 G11). */
    fun want(t: Track) {
        synchronized(this) { needed += t.id; front = t.id }
        request(t, urgent = true)
    }

    /**
     * Only [playing]'s art stays in memory (the PC's window is out of sight): the others are read from the disk again when
     * [follow] next asks for them.
     */
    fun keepOnly(playing: TrackId?) {
        synchronized(this) {
            needed.retainAll { it == playing }
            for (id in memory.snapshot().keys) if (id != playing) { memory.remove(id); made.update { it - id } }
        }
    }

    /** A song's picture changed (the user's own cover for an on-device album): it is made again from [t]'s address now. */
    fun remake(t: Track) {
        // (3.3.0: a read or a sheet of its old picture still under way is dropped, so it never lands over the new one)
        synchronized(this) { memory.remove(t.id); pending.remove(t.id); asked.remove(t.id); resting.remove(t.id); jobs.removeAll { it.id == t.id } }
        request(t)
    }

    // 3.15.0 (number 1 of the ideas of 12-23): the art of a song that is only ahead waits while anything moves (look/Moving).
    /** The song shown, or on its way in: its art waits for nothing. */
    private var front: TrackId? = null
    /** What the songs ahead wait with: the next step of each one's art (its read, or its full sheet). */
    private val resting = HashMap<TrackId, () -> Unit>()

    /** [step] of [id]'s art: now for the song in [front], at the next rest for one ahead. */
    private fun step(id: TrackId, step: () -> Unit) {
        if (synchronized(this) { (id == front).also { if (!it) resting[id] = step } }) { step(); return }
        com.oneuibook.siren.next.look.Moving.atRest { if (synchronized(this) { (resting[id] === step).also { if (it) resting.remove(id) } }) step() }
    }

    /** [id] has come to the [front]: what it waited with goes on now. */
    private fun goOn(id: TrackId) { synchronized(this) { if (id == front) resting.remove(id) else null }?.invoke() }

    /** The address each song's art was last asked from: a read or a sheet made from an older one is not published. */
    private val asked = HashMap<TrackId, String>()

    private fun current(id: TrackId, url: String): Boolean = synchronized(this) { asked[id] == url }

    @Synchronized
    private fun request(t: Track, urgent: Boolean = false) {
        val url = urlOf(t) ?: return
        if (memory.get(t.id)?.whole == true) return
        if (!pending.add(t.id)) { if (urgent || t.id == front && t.id in resting) bump(t.id); goOn(t.id); return }
        asked[t.id] = url
        step(t.id) { quick.execute {
            val read = runCatching { first(url) }.getOrNull()
            if (read == null) { synchronized(this) { if (asked[t.id] == url) pending.remove(t.id) }; return@execute }
            if (!current(t.id, url)) return@execute
            val first = read.art
            if (first.whole) { publish(t.id, Art(first.cover, first.palette, first.sheet, wide = first.wide)); synchronized(this) { pending.remove(t.id) }; return@execute }
            // (G11: the cover goes out with a mirror of its own from the first moment)
            val fast = runCatching { sheetOf(first.cover, read.wide, com.oneuibook.siren.next.look.MirrorCanvas.QUICK_CELL) }.getOrNull()
            if (!current(t.id, url)) return@execute
            publish(t.id, Art(first.cover, first.palette, fast, whole = false, wide = first.wide))
            queueSheet(Job(t.id, url, first.cover, first.palette, read.wide), urgent)
        } }
    }

    /** A song's full sheet still to be made ([wide]: the video's picture its cover was cut from). */
    private class Job(val id: TrackId, val url: String, val cover: Bitmap, val palette: Palette, val wide: Bitmap?)

    /** The mirror sheet of [cover]; of a video's cover, with its picture [wide], the one with the picture's own sides. */
    private fun sheetOf(cover: Bitmap, wide: Bitmap?, cell: Int) = if (wide != null) buildWide(wide, cell) else build(cover, cell)

    /** The full sheets' queue (the head first) and the songs still worth one. */
    private val jobs = ArrayDeque<Job>()
    private val needed = LinkedHashSet<TrackId>()

    private fun queueSheet(job: Job, urgent: Boolean) {
        // (the song shown before the ones ahead, whose own turns may still wait for a rest)
        synchronized(this) { if (urgent || job.id == front) jobs.addFirst(job) else jobs.addLast(job) }
        step(job.id) { io.execute { makeSheet() } }
    }

    /** [id]'s sheet to the head of the queue (⏭ while it waits behind the songs ahead). */
    private fun bump(id: TrackId) {
        val j = jobs.firstOrNull { it.id == id } ?: return
        jobs.remove(j)
        jobs.addFirst(j)
    }

    private fun makeSheet() {
        val job = synchronized(this) { jobs.removeFirstOrNull() } ?: return
        // (a song no longer the playing one or ahead of it: its sheet is not made, so ⏭ after ⏭ never waits behind it)
        if (synchronized(this) { job.id !in needed }) { synchronized(this) { pending.remove(job.id) }; return }
        val sheet = runCatching { sheetOf(job.cover, job.wide, com.oneuibook.siren.next.look.MirrorCanvas.CELL) }.getOrNull()
        // (its picture changed meanwhile ([remake]): the new one's art is on its way, this sheet only goes to the disk)
        if (!current(job.id, job.url)) { sheet?.let { sh -> io.execute { runCatching { saveSheet(job.url, sh) } } }; return }
        if (sheet != null) publish(job.id, Art(job.cover, job.palette, sheet, wide = job.wide.takeIf { keepsWide }))
        synchronized(this) { pending.remove(job.id) }
        // (written after the songs waiting for their art, and while nothing moves: the file is for the next time)
        sheet?.let { sh -> com.oneuibook.siren.next.look.Moving.atRest { io.execute { runCatching { saveSheet(job.url, sh) } } } }
    }

    @Synchronized
    private fun publish(id: TrackId, art: Art) { memory.put(id, art); made.update { it + (id to art) } }

    /**
     * The art for one drawing (a picture to share): [t]'s as the player shows it, or that of the picture [url] (an album's,
     * a playlist's). What is ready is taken, else it is read and made on the calling thread and not kept. Null: no picture.
     */
    fun once(t: Track?, url: String?): Art? {
        t?.let { made.value[it.id] }?.takeIf { it.whole }?.let { return it }
        val from = t?.let { urlOf(it) } ?: url ?: return null
        val read = runCatching { first(from) }.getOrNull() ?: return null
        if (read.art.whole) return read.art
        val sheet = runCatching { sheetOf(read.art.cover, read.wide, com.oneuibook.siren.next.look.MirrorCanvas.CELL) }.getOrNull()
        return Art(read.art.cover, read.art.palette, sheet)
    }

    /** The cover and its colours, with the mirror sheet where the disk has it. */
    private fun first(url: String): Read? {
        val pic = pictureOf(url) ?: return null
        val palette = CoverPalette.pick(CoverPalette.corners(pic.cover))
        // (a sheet kept from before the cover's edge line was taken off has it still: made again)
        val sheet = runCatching { loadSheet(url) }.getOrNull()
            ?.takeUnless { pic.wide == null && EdgeLine.stale(it.bitmap, it.cell, it.margin, pic.cover, pic.lines) }
        return Read(Art(pic.cover, palette, sheet, whole = sheet != null, wide = pic.wide.takeIf { keepsWide }), pic.wide.takeIf { sheet == null })
    }

    private fun pictureOf(url: String): Picture? = read(url)?.let { p ->
        val lines = EdgeLine.sides(p.cover)
        if (lines.isEmpty()) p else Picture(EdgeLine.without(p.cover), p.wide?.let(EdgeLine::without), lines)
    }

    private fun read(url: String): Picture? =
        if (com.oneuibook.siren.next.local.LocalArt.isLocal(url)) local?.invoke(url)?.let { Picture(it, wideOfLocal(url)) } else decode(url)

    private fun wideOfLocal(url: String): Bitmap? = wideOf?.let { f -> runCatching { f(url) }.getOrNull() }?.takeIf { it.width > it.height }

    /** The whole picture of a video [t]'s cover is the middle square of; null: its cover is no video's. The calling thread. */
    fun wide(t: Track): Bitmap? = t.artUrl?.let { runCatching { pictureOf(it) }.getOrNull() }?.wide

    /** A cover as it was read; [wide]: the video's picture it is the middle square of (its 16:9 band), else null; [lines]: the sides a line was taken off ([EdgeLine]). */
    private class Picture(val cover: Bitmap, val wide: Bitmap?, val lines: List<EdgeLine.Side> = emptyList())
    private class Read(val art: Art, val wide: Bitmap?)

    /** For the tests: how many full sheets are waiting, and in what order. */
    internal fun waiting(): List<TrackId> = synchronized(this) { jobs.map { it.id } }

    private fun decode(url: String): Picture? {
        val bytes = cached(url) ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= MAX_COVER_PX) sample *= 2
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        // (a YouTube video's picture is 16:9, or 4:3 with black bars: the cover is its middle square, b106)
        if (com.oneuibook.siren.next.ytm.YtmArt.videoId(url) == null || (b.width == b.height)) return Picture(b, null)
        val (x, y, side) = com.oneuibook.siren.next.ytm.YtmArt.square(b.width, b.height)
        val cover = runCatching { Bitmap.createBitmap(b, x, y, side, side) }.getOrNull() ?: return Picture(b, null)
        // (the picture's band the cover is the middle of, for the mirror sheet's sides: without a 4:3 picture's black bars)
        val wide = if (b.width > side) runCatching { Bitmap.createBitmap(b, 0, y, b.width, side) }.getOrNull() else null
        return Picture(cover, wide)
    }

    /** The cover as large as its source has it (b106), from the disk copy when there is one. */
    private fun cached(url: String): ByteArray? = CoreNet.pictures(fetch).cover(url.wire(), File(cacheDir, "covers").path.wire())

    // ---- the mirror sheets on disk ----

    private fun sheetDir() = File(cacheDir, SHEET_DIR)
    /**
     * A sheet's name: of the cover as it is asked now ([cached]), so one made from a smaller YouTube picture is not taken
     * for it; a video's has a name of its own, so one made before 2.8.5 (the cover turned over on its sides) is not either.
     */
    private fun sheetKey(url: String) = sha1(com.oneuibook.siren.next.ytm.YtmArt.best(url).first() +
        if (com.oneuibook.siren.next.ytm.YtmArt.videoId(url) != null) WIDE_MARK else "")
    private fun sheetFile(url: String) = File(sheetDir(), sheetKey(url) + ".png")

    /**
     * Mirror sheets made ahead for the liked songs (pregen/Pregen, old MirrorDisk.likedDir): read like the ones in the
     * cache, kept apart from them (up to Pregen's budget, never trimmed to [MAX_SHEETS]). Null: none.
     */
    @Volatile var likedDir: File? = null

    private fun likedFile(url: String) = likedDir?.let { File(it, sheetKey(url) + ".png") }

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

    private fun writeSheet(f: File, sheet: com.oneuibook.siren.next.look.MirrorCanvas.Sheet, tmpEnd: String = ".tmp"): Boolean {
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + tmpEnd)
        val ok = GivingWay(tmp.outputStream()).use { sheet.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!ok || !tmp.renameTo(f)) { tmp.delete(); return false }
        return true
    }

    /** What a sheet made ahead is written through: packing it takes about as long as making it ([Moving.breath]). */
    private class GivingWay(out: java.io.OutputStream) : java.io.FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) { com.oneuibook.siren.next.look.Moving.breath(); out.write(b, off, len) }
    }

    private fun saveSheet(url: String, sheet: com.oneuibook.siren.next.look.MirrorCanvas.Sheet, tmpEnd: String = ".tmp") {
        val dir = sheetDir().apply { mkdirs() }
        if (!writeSheet(sheetFile(url), sheet, tmpEnd)) return
        val all = dir.listFiles { x -> x.name.endsWith(".png") } ?: return
        if (all.size > MAX_SHEETS) for (old in all.sortedBy { it.lastModified() }.take(all.size - MAX_SHEETS)) old.delete()
    }

    // ---- the songs further ahead in 이어서 재생: their sheets onto the disk ----

    /**
     * Where the sheets of the songs further ahead are made: a thread of this store's own at the lowest priority, so
     * neither a cover's download nor a sheet there ever stands before the playing songs' own; the tests set theirs.
     */
    @Volatile var farIo: ExecutorService? = null
    private val farThread: ExecutorService by lazy {
        farIo ?: java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "siren-art-far").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    }
    /** The rest between two of them (ms), so a row of them never takes a core for seconds on end. */
    @Volatile var farGapMs = FAR_GAP_MS
    private val farWanted = ArrayDeque<String>()
    private var farAsked: List<String> = emptyList()
    private var farBusy = false
    /** How many sheets were made for songs further ahead since the app started (the self test). */
    @Volatile var farMade = 0
        private set

    /**
     * 2.8.7 (user 12-13 "계속 재생중에 있는거정도는 좋아요 아니어도 미러 미리 처리해"): the songs of 이어서 재생 after the ones
     * [follow] makes ready ([tracks], at most [FAR_MAX]) get their cover read and their mirror sheet made onto the disk,
     * one at a time, nearest first, whether liked or not; nothing of them is kept in memory, so when one comes near,
     * [follow] finds its sheet on the disk and the cover comes with its whole mirror at once. A list that changed takes
     * the place of the one before (songs skipped past are not made).
     */
    fun followFar(tracks: List<Track>) {
        val urls = tracks.asSequence().mapNotNull { urlOf(it) }.distinct().take(FAR_MAX).toList()
        synchronized(this) {
            if (urls == farAsked) return
            farAsked = urls
            farWanted.clear(); farWanted += urls
            if (farBusy || urls.isEmpty()) return
            farBusy = true
        }
        farThread.execute { farRun() }
    }

    /** Whether [url]'s whole sheet is on the disk (the cache's or the liked songs'). */
    fun hasSheet(url: String): Boolean =
        sheetFile(url).let { it.isFile && it.length() > 0L } || likedFile(url)?.let { it.isFile && it.length() > 0L } == true

    private fun farRun() {
        while (true) {
            val url = synchronized(this) { farWanted.removeFirstOrNull().also { if (it == null) farBusy = false } } ?: return
            val made = runCatching { com.oneuibook.siren.next.look.Moving.givingWay {
                if (hasSheet(url)) return@givingWay false
                com.oneuibook.siren.next.look.Moving.awaitRest()
                val pic = pictureOf(url) ?: return@givingWay false
                val sheet = sheetOf(pic.cover, pic.wide, com.oneuibook.siren.next.look.MirrorCanvas.CELL)
                // (the song came near meanwhile and its own sheet was written: that one stays)
                if (hasSheet(url)) return@givingWay false
                saveSheet(url, sheet, ".far.tmp")
                true
            } }.getOrDefault(false)
            if (made) { farMade++; val gap = farGapMs; if (gap > 0) runCatching { Thread.sleep(gap) } }
        }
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
        val pic = pictureOf(url) ?: return false
        val sheet = runCatching { sheetOf(pic.cover, pic.wide, com.oneuibook.siren.next.look.MirrorCanvas.CELL) }.getOrNull() ?: return false
        return writeSheet(f, sheet)
    }

    /** Bytes of the sheets made ahead. */
    fun aheadBytes(): Long = likedDir?.listFiles()?.sumOf { it.length() } ?: 0L

    /** A song no longer liked: its sheet made ahead goes. */
    fun dropAhead(url: String) { likedFile(url)?.delete() }

    /** The mirror sheet made ahead for [url], when there is one (Settings' list of what was made ahead, item 31). */
    fun aheadFile(url: String): File? = likedFile(url)?.takeIf { it.isFile && it.length() > 0L }

    /** Settings: every sheet made ahead goes. */
    fun clearAhead() { likedDir?.listFiles()?.forEach { it.delete() } }

    companion object {
        const val MAX_COVER_PX = 1280
        /** The sheets made ahead for the liked songs (old likedDir), in files/. */
        const val LIKED_DIR = "mirrors_liked"
        /** The mirror sheets' folder (its name changes with the recipe) and how many are kept (old MirrorDisk: 240 files, two a song). */
        const val SHEET_DIR = "mirrors_n1"
        const val MAX_SHEETS = 120
        /** How many songs further ahead get their sheet made onto the disk ([followFar]), and the rest between two (ms). */
        const val FAR_MAX = 20
        const val FAR_GAP_MS = 250L
        /** Added to a video's address for its sheet's name ([sheetKey]). */
        private const val WIDE_MARK = "#sides"

        private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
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
        // (b65 G11: the cover and a mirror of its own are one unit — the quick sheet is enough to show the song, and the
        // full sheet takes its place in the same picture when it is made)
        if (art != null && (art.whole || art.sheet != null)) return Shown(current, art)
        // (the same song: what it has, never back from its whole art to the cover alone)
        if (current.id == previous.track?.id) return if (art == null || previous.art?.whole == true) previous.copy(track = current) else Shown(current, art)
        // (b42: with nothing shown yet, after a start, the cover's picture as soon as it is read, the mirror when it is
        // made; the player was black until both were. Over another song the new one still waits for all of it.)
        if (art != null && previous.track == null) return Shown(current, art)
        if (current.artUrl == null || now - since >= WAIT_MS) return Shown(current, art)
        return previous
    }
}
