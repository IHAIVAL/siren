package com.oneuibook.prism

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/**
 * Cover fill "B" (user 2026-12-01, of the mockups: "기본은 C로 하고 인물 인식되면 B로"): when the cover shows a person, the
 * room above and below it in the player is filled by extending the picture (LaMa inpainting, Apache-2.0), instead of the
 * mirrors over the blurred cover ("C"), which turn a face or a body upside down.
 *
 * The model (fp32, about 200MB) is not in the APK (user: "별도로 빼"): it is downloaded once, on an unmetered network,
 * from a pinned revision and checked against a pinned SHA-256 before it is used. Until it is there, and for covers
 * without a person, nothing is returned and the player draws C. A fill is made once per cover and size and kept on
 * disk.
 *
 * Fills are in "model units": the cover is [SIZE] wide; a fill is [SIZE] wide and `top + SIZE + bottom` high, the cover
 * at rows `top until top + SIZE`.
 */
object CoverFill {
    const val SIZE = 512
    /** At most this much (model units) is filled above or below: the rest of the square is the cover, as context. */
    const val MAX_EXTRA = 384
    /** The most ever filled: the rows under the square cover that make it 3:4 (user 2026-12-03, a hard cap). */
    const val MAX_34 = (SIZE * 4 + 1) / 3 - SIZE   // 171 (683 high: 512 x 4/3 rounded)

    // (pinned: the revision and the file's SHA-256 as checked by CI's lama-probe job, 2026-12-01: 208,044,816 bytes,
    // inputs image [1,3,512,512] 0..1 and mask [1,1,512,512], output [1,3,512,512] 0..255, opset 17, 2.5 s on CI's CPU)
    const val MODEL_REV = "c3c0c9e468934d62e79c329e35d82dd09ff8c444"
    const val MODEL_SHA256 = "1faef5301d78db7dda502fe59966957ec4b79dd64e16f03ed96913c7a4eb68d6"
    private const val MODEL_HOST = "huggingface.co"
    @JvmStatic val modelUrl: String get() = "https://$MODEL_HOST/Carve/LaMa-ONNX/resolve/$MODEL_REV/lama_fp32.onnx"

    /** Unit tests: fills handed out as they are (no model, no face detection, synchronous). */
    fun interface Source { fun fill(cover: Bitmap, top: Int, bottom: Int): Bitmap? }
    private var testFill: Source? = null
    @JvmStatic fun setTestFill(s: Source?) { testFill = s }
    /** How many fills were made (tests). */
    @JvmStatic var builds = 0

    private val main = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor { r ->
        Thread(r, "siren-coverfill").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }
    /** Reading fills already on disk: its own thread, never queued behind a fill being made (user 2026-12-02, "바로
     * 로딩이 안됨": a song of an album already extended waited for other covers' fills on the model's thread). */
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-coverfill-io").apply { isDaemon = true } }
    private val mem = object : LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>?) = size > 4
    }
    private val pending = HashSet<String>()
    /** Covers (by [coverId]) whose fill is being read from disk now (a quick read: the song change waits for it). */
    private val reading = HashSet<Int>()

    /**
     * [cover]'s fill is on its way from disk (user 12-03, "확장 커버 로딩이 한박자씩 느리고": the new song's cover changed
     * first and its extension came a beat later; the player's cross-fade waits for this, as for its mirrors).
     */
    @JvmStatic fun reading(cover: Bitmap?): Boolean = cover != null && !cover.isRecycled && coverId(cover) in reading

    /**
     * [cover]'s fill is being made by the model now (user 12-03, "곡 넘길때 미러 전체가 아니라 순차로 바뀜": the new song
     * changed with the plain mirror under its cover and the extension came seconds later; the player's song change waits
     * a little longer for it, see NowPlaying.FILL_WAIT_MS).
     */
    @JvmStatic fun making(cover: Bitmap?): Boolean {
        if (cover == null || cover.isRecycled) return false
        val pre = "${coverId(cover)}-"
        return pending.any { it.startsWith(pre) }
    }
    /** Keys that gave nothing (no model yet, a metered network): not tried again before this time. */
    private val retryAt = HashMap<String, Long>()
    /** Covers looked at and found without a person (by key): not looked at again. */
    private val noPerson = HashSet<Int>()
    @Volatile private var downloading = false

    /**
     * The fill for [cover] with [top] and [bottom] model units of room (clamped to [MAX_EXTRA]), or null while it is made
     * (then [onReady] runs on the UI thread once it is there) or when there is none (no person, no model yet).
     */
    @JvmStatic
    fun get(ctx: Context, cover: Bitmap?, top: Int, bottom: Int, onReady: Runnable): Bitmap? = get(ctx, cover, top, bottom, null, onReady)

    /** The same, naming the cover ([label], e.g. "album · artist") for the list in Settings. */
    @JvmStatic
    fun get(ctx: Context, cover: Bitmap?, top: Int, bottom: Int, label: String?, onReady: Runnable): Bitmap? {
        if (cover == null || cover.isRecycled) return null
        // (user 2026-12-03, "3바이4로 강하게 제한. 미러": never more than the square made 3:4 downward; above the cover
        // and past 3:4 it is always the mirror, whatever size a layout or an older noted shape asks for)
        val t = 0
        val b = bottom.coerceIn(0, MAX_34)
        if (t + b < 8) return null
        testFill?.let { val f = it.fill(cover, t, b); if (f != null) tops[f] = t; return f }
        val id = coverId(cover)
        // (the sizes this player asks for, so liked songs' fills can be made ahead in them, see Pregen)
        if (id != lastNoted || t != lastT || b != lastB) { lastNoted = id; lastT = t; lastB = b; Pregen.noteFill(t, b, id) }
        if (id in noPerson || id in flat) return null
        // (user 2026-12-02: a cover turned back to the mirrors in Settings stays so)
        if (id in off || File(dir(ctx), "$id$OFF").isFile) { off.add(id); return null }
        val key = "$id-$t-$b"
        mem[key]?.let { return it }
        // (user 2026-12-03, "전체화면 세로가로에선 안나와": every layout asked for a fill of its own size, so a new layout
        // (the full window, on its side) waited for the model again, seconds or more on the phone; a fill this cover
        // already has with at least that much room above and below serves as it is (its extra rows are cut away), and
        // until the right one is made, the nearest one it has stands in)
        var interim: Bitmap? = null
        var interimRoom = -1
        for ((k, v) in mem) {
            val tb = unitsOf(k, id) ?: continue
            if (tb[0] >= t && tb[1] >= b) return v
            val room = Math.min(tb[0], t) + Math.min(tb[1], b)
            if (room > interimRoom) { interim = v; interimRoom = room }
        }
        val now = android.os.SystemClock.uptimeMillis()
        val app = ctx.applicationContext
        var onDisk = File(dir(app), "$key.png")
        var diskKey = key
        if (!onDisk.isFile) {
            val pre = "$id-"
            dir(app).listFiles()?.forEach { f ->
                val n = f.name
                if (!n.startsWith(pre) || !n.endsWith(".png")) return@forEach
                val tb = unitsOf(n.removeSuffix(".png"), id) ?: return@forEach
                if (tb[0] >= t && tb[1] >= b && !onDisk.isFile) { onDisk = f; diskKey = n.removeSuffix(".png") }
            }
        }
        if ((retryAt[key] ?: 0L) > now) return interim
        if (!pending.add(diskKey)) return interim
        if (onDisk.isFile) {
            val dk = diskKey
            val df = onDisk
            reading.add(id)
            io.execute {
                val out = try { android.graphics.BitmapFactory.decodeFile(df.absolutePath) } catch (e: Throwable) { null }
                main.post {
                    pending.remove(dk)
                    reading.remove(id)
                    if (out != null && isFlat(out, t)) { flat.add(id); onReady.run() }
                    else if (out != null) { put(dk, out); onReady.run() }
                }
            }
            return interim
        }
        work.execute {
            val out = try { make(app, cover, id, t, b, label) } catch (e: Throwable) { null }
            main.post {
                pending.remove(key)
                if (out != null && isFlat(out, t)) { flat.add(id); retryAt.remove(key); onReady.run() }
                else if (out != null) { put(key, out); retryAt.remove(key); onReady.run() }
                else retryAt[key] = android.os.SystemClock.uptimeMillis() + 60_000L
            }
        }
        return interim
    }

    /** Model units of room above the cover in [fill] (a fill handed out by [get]), or -1 when it is not one. */
    @JvmStatic fun topOf(fill: Bitmap?): Int = if (fill == null) -1 else tops[fill] ?: -1
    private val tops = java.util.WeakHashMap<Bitmap, Int>()

    private fun put(key: String, b: Bitmap) {
        mem[key] = b
        val dash = key.lastIndexOf('-')
        val dash0 = key.lastIndexOf('-', dash - 1)
        key.substring(dash0 + 1, dash).toIntOrNull()?.let { tops[b] = it }
    }

    /** {top, bottom} of a fill's key "<id>-<top>-<bottom>" when it is [id]'s. */
    private fun unitsOf(key: String, id: Int): IntArray? {
        if (!key.startsWith("$id-")) return null
        val rest = key.substring("$id-".length).split('-')
        if (rest.size != 2) return null
        val t = rest[0].toIntOrNull() ?: return null
        val b = rest[1].toIntOrNull() ?: return null
        return intArrayOf(t, b)
    }

    private var lastNoted = 0
    private var lastT = -1
    private var lastB = -1

    /**
     * Covers whose fill came out flat (by id): shown with the mirrors instead. User 2026-12-03 ("앨범 확장 못생기게
     * 먹는데", a concert photo whose dark crowd the model turned into a smooth muddy band): a fill with far less detail
     * than the cover just above it is not used.
     */
    private val flat = HashSet<Int>()
    /** A fill whose detail is under this share of the cover's last rows' detail is flat. */
    const val FLAT_SHARE = 0.35f
    /** Rows of the cover just above the fill that its detail is measured against (model units). */
    private const val FLAT_BAND = 96

    /** Whether the rows under the cover in [fill] (its cover's top at [top]) have far less detail than the cover's last rows. */
    @JvmStatic
    fun isFlat(fill: Bitmap, top: Int): Boolean {
        val w = fill.width
        val coverEnd = top + SIZE
        val rows = fill.height - coverEnd
        if (w < 8 || rows < 8 || coverEnd > fill.height) return false
        val band = Math.min(FLAT_BAND, rows)
        val cover = detail(fill, coverEnd - band, coverEnd)
        if (cover < 1f) return false
        return detail(fill, coverEnd, fill.height) < cover * FLAT_SHARE
    }

    /** Mean step in grey level between neighbours across rows [y0, y1) of [b]. */
    private fun detail(b: Bitmap, y0: Int, y1: Int): Float {
        val w = b.width
        val px = IntArray(w)
        var sum = 0L
        var n = 0L
        for (y in y0 until y1) {
            b.getPixels(px, 0, w, 0, y, w, 1)
            var prev = grey(px[0])
            for (x in 1 until w) {
                val g = grey(px[x])
                sum += Math.abs(g - prev)
                prev = g
                n++
            }
        }
        return if (n == 0L) 0f else sum.toFloat() / n
    }

    private fun grey(c: Int) = (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000

    /** What [prepare] came to. */
    const val MADE = 0
    const val NO_PERSON = 1
    const val TURNED_OFF = 2
    const val NO_MODEL = 3

    /**
     * Worker thread (Pregen, user 2026-12-02 "좋아요 표기한 노래들은 미리 생성"): makes [cover]'s fills in each of [sizes]
     * ({top, bottom} in model units) now, on the fill thread (one model in memory at a time), and keeps them on disk for
     * when the cover is shown. Returns [MADE] (made now or before), [NO_PERSON], [TURNED_OFF] or [NO_MODEL] (not there and
     * not downloadable now). [made] counts the fills made by this call.
     */
    @JvmStatic
    fun prepare(ctx: Context, cover: Bitmap, sizes: List<IntArray>, label: String?, made: IntArray?): Int {
        val app = ctx.applicationContext
        val id = coverId(cover)
        if (id in off || File(dir(app), "$id$OFF").isFile) return TURNED_OFF
        if (sizes.isEmpty()) return MADE
        val task = java.util.concurrent.Callable<Int> {
            var out = MADE
            for (sz in sizes) {
                val t = sz[0].coerceIn(0, MAX_EXTRA)
                val b = sz[1].coerceIn(0, MAX_EXTRA)
                if (t + b < 8) continue
                if (File(dir(app), "$id-$t-$b.png").isFile) continue
                if (id in noPerson) { out = NO_PERSON; break }
                if (!suits(app, cover)) { main.post { noPerson.add(id) }; out = NO_PERSON; break }
                if (!hasModel(app) && model(app) == null) { out = NO_MODEL; break }
                val f = try { make(app, cover, id, t, b, label) } catch (e: Throwable) { null }
                if (f == null) { out = NO_MODEL; break }
                if (made != null) made[0]++
            }
            out
        }
        return try { work.submit(task).get() } catch (e: Throwable) { NO_MODEL }
    }

    private fun make(ctx: Context, cover: Bitmap, id: Int, t: Int, b: Int, label: String?): Bitmap? {
        val dir = dir(ctx)
        val f = File(dir, "$id-$t-$b.png")
        if (f.isFile) android.graphics.BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
        if (!suits(ctx, cover)) { main.post { noPerson.add(id) }; return null }
        val model = model(ctx) ?: return null
        val out = Lama(model).use { it.outpaint(scaled(cover), t, b) } ?: return null
        builds++
        try { FileOutputStream(f).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Throwable) { }
        if (!label.isNullOrBlank()) try { File(dir, "$id$LABEL").writeText(label) } catch (_: Throwable) { }
        return out
    }

    // ---- the fills made so far, for Settings (user 2026-12-02, "생성된 확장 인물커버 관리 넣고 재생성도 되게") ----

    private const val LABEL = ".label"
    private const val OFF = ".off"
    /** Covers turned back to the mirrors (by id). */
    private val off = HashSet<Int>()

    @JvmStatic fun dir(ctx: Context) = File(ctx.cacheDir, "coverfill").apply { mkdirs() }

    /** One cover's fills: its name if known, its fills (largest first), their bytes, and whether it is turned off. */
    class Entry(@JvmField val id: Int, @JvmField val label: String?, @JvmField val files: List<File>,
                @JvmField val bytes: Long, @JvmField val off: Boolean)

    /** Every cover with a fill or turned off, newest first. */
    @JvmStatic fun entries(ctx: Context): List<Entry> {
        val fs = dir(ctx).listFiles() ?: return emptyList()
        val ids = LinkedHashSet<Int>()
        for (f in fs) idOf(f.name)?.let { ids.add(it) }
        val out = ArrayList<Entry>()
        for (id in ids) {
            val mine = fs.filter { idOf(it.name) == id }
            if (mine.isEmpty()) continue
            val pngs = mine.filter { it.name.endsWith(".png") }.sortedByDescending { it.length() }
            val label = mine.firstOrNull { it.name.endsWith(LABEL) }?.let { try { it.readText() } catch (_: Throwable) { null } }
            val isOff = mine.any { it.name.endsWith(OFF) }
            if (pngs.isEmpty() && !isOff) continue
            out.add(Entry(id, label, pngs, pngs.sumOf { it.length() }, isOff))
        }
        return out.sortedByDescending { e -> e.files.maxOfOrNull { it.lastModified() } ?: 0L }
    }

    /** The id at the start of a fill's file name ("<id>-<top>-<bottom>.png", "<id>.label", "<id>.off"); ids may be negative. */
    @JvmStatic fun idOf(name: String): Int? {
        val neg = name.startsWith("-")
        val rest = if (neg) name.substring(1) else name
        val n = rest.takeWhile { it.isDigit() }.toIntOrNull() ?: return null
        return if (neg) -n else n
    }

    /**
     * Forgets [id]'s fills (every cover's when null) so they are made again the next time the cover is shown (at once
     * for the one playing); with [turnOff] the cover goes back to the mirrors and stays so until it is made again here.
     */
    @JvmStatic fun forget(ctx: Context, id: Int?, turnOff: Boolean) {
        val fs = dir(ctx).listFiles() ?: emptyArray()
        for (f in fs) {
            val fid = idOf(f.name) ?: continue
            if (id != null && fid != id) continue
            // (one cover keeps its name, for the list and for when it is made again)
            if (id != null && f.name.endsWith(LABEL)) continue
            f.delete()
        }
        if (id == null) { off.clear(); noPerson.clear(); flat.clear() } else { off.remove(id); noPerson.remove(id); flat.remove(id) }
        if (turnOff && id != null) { try { File(dir(ctx), "$id$OFF").createNewFile() } catch (_: Throwable) { }; off.add(id) }
        val pre = if (id == null) null else "$id-"
        mem.keys.removeAll { pre == null || it.startsWith(pre) }
        retryAt.keys.removeAll { pre == null || it.startsWith(pre) }
    }

    /** Covers being made again now (by id), for the list in Settings. */
    private val redoing = HashSet<Int>()
    @JvmStatic fun isRedoing(id: Int) = synchronized(redoing) { id in redoing }

    /**
     * Makes [id]'s fills again now (every cover's when null), in the background (user 2026-12-02, "재생성 로직이 왜 다음에
     * 보일때야, 그러면 걍 삭제잖아"): the cover is taken back out of its old fill (it sits at rows `top until top + SIZE`),
     * the old fill stays until the new one replaces it. [done] runs on the UI thread with how many fills were made
     * (0 when the model is not there and cannot be downloaded now).
     */
    @JvmStatic fun redo(ctx: Context, id: Int?, done: Runnable?) {
        val app = ctx.applicationContext
        val jobs = ArrayList<Pair<Int, File>>()
        for (f in dir(app).listFiles() ?: emptyArray()) {
            if (!f.name.endsWith(".png")) continue
            val fid = idOf(f.name) ?: continue
            if (id == null || fid == id) jobs.add(fid to f)
        }
        val ids = jobs.map { it.first }.toSet()
        synchronized(redoing) { redoing.addAll(ids) }
        for (i in ids) { off.remove(i); noPerson.remove(i); flat.remove(i); File(dir(app), "$i$OFF").delete() }
        work.execute {
            var n = 0
            for ((fid, f) in jobs) {
                val tb = f.name.removeSuffix(".png").substring(fid.toString().length + 1).split("-")
                val t = tb.getOrNull(0)?.toIntOrNull() ?: continue
                val b = tb.getOrNull(1)?.toIntOrNull() ?: continue
                val old = try { android.graphics.BitmapFactory.decodeFile(f.absolutePath) } catch (_: Throwable) { null } ?: continue
                if (old.width < SIZE || old.height < t + SIZE) continue
                val cover = Bitmap.createBitmap(old, 0, t, SIZE, SIZE)
                val out = try {
                    testFill?.fill(cover, t, b) ?: model(app)?.let { m -> Lama(m).use { it.outpaint(cover, t, b) } }
                } catch (_: Throwable) { null } ?: continue
                builds++
                val tmp = File(f.parentFile, f.name + ".part")
                try {
                    FileOutputStream(tmp).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
                } catch (_: Throwable) { tmp.delete(); continue }
                n++
                val key = "$fid-$t-$b"
                main.post { put(key, out); retryAt.remove(key) }
            }
            val made = n
            main.post {
                synchronized(redoing) { redoing.removeAll(ids) }
                done?.let { if (it is Made) it.made = made; it.run() }
            }
        }
    }

    /** A [redo] callback that learns how many fills were made. */
    abstract class Made : Runnable { @JvmField var made = 0 }

    /** The cover at [SIZE] across (its middle square). */
    private fun scaled(cover: Bitmap): Bitmap {
        val s = minOf(cover.width, cover.height)
        val src = Rect((cover.width - s) / 2, (cover.height - s) / 2, (cover.width + s) / 2, (cover.height + s) / 2)
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(cover, src, Rect(0, 0, SIZE, SIZE), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** A cheap identity of the picture: its size and a 16x16 sample. */
    @JvmStatic
    fun coverId(cover: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(cover, 16, 16, true)
        val px = IntArray(256)
        small.getPixels(px, 0, 16, 0, 0, 16, 16)
        if (small !== cover) small.recycle()
        return 31 * (31 * cover.width + cover.height) + px.contentHashCode()
    }

    /**
     * Whether a cover is extended (user 2026-12-02, "3:4로 확장하는거 인물만이 아니면 어떨까?" → "ㄱㄱ"): a cover with a
     * person, as before, and now any picture (a landscape, a painting) too; one taken up by big lettering (a title in
     * large type) keeps the blurred backdrop, its letters would come out smeared.
     */
    @JvmStatic
    fun suits(cover: Bitmap): Boolean = hasPerson(cover) || !mostlyLettering(cover)

    /** Experimental setting (user 2026-12-02, "3:4 확장기능에 실험적으로 모든 앨범 적용하는 기능 넣자"): off by default. */
    const val PREF_ALL = "cover_fill_all"

    @JvmStatic fun allCovers(ctx: Context): Boolean = MainActivity.prefs(ctx).getBoolean(PREF_ALL, false)

    /** [suits], or every cover (big lettering too) when the experimental setting is on. */
    @JvmStatic fun suits(ctx: Context, cover: Bitmap): Boolean = allCovers(ctx) || suits(cover)

    /** The setting changed: covers skipped before are judged again. */
    @JvmStatic fun rejudge() { main.post { noPerson.clear() } }

    /**
     * Big lettering, roughly: many hard steps between light and dark in a small grey copy, as solid type gives and a
     * photo or a painting does not (their edges are softer and fewer at that size).
     */
    @JvmStatic
    fun mostlyLettering(cover: Bitmap): Boolean {
        return try {
            val n = 96
            val sm = Bitmap.createScaledBitmap(cover, n, n, true)
            val g = IntArray(n * n)
            for (y in 0 until n) for (x in 0 until n) {
                val c = sm.getPixel(x, y)
                g[y * n + x] = (299 * ((c shr 16) and 255) + 587 * ((c shr 8) and 255) + 114 * (c and 255)) / 1000
            }
            if (sm != cover) sm.recycle()
            var hard = 0
            for (y in 0 until n - 1) for (x in 0 until n - 1) {
                val v = g[y * n + x]
                if (Math.abs(v - g[y * n + x + 1]) > LETTER_STEP || Math.abs(v - g[(y + 1) * n + x]) > LETTER_STEP) hard++
            }
            hard.toFloat() / ((n - 1) * (n - 1)) > LETTER_SHARE
        } catch (e: Throwable) {
            false
        }
    }

    /** A step between neighbours (grey levels) that counts as a hard edge, and the share of them that means lettering. */
    const val LETTER_STEP = 90
    const val LETTER_SHARE = 0.10f

    /** Android's own face finder (no library): a face anywhere in the cover. */
    @JvmStatic
    fun hasPerson(cover: Bitmap): Boolean {
        return try {
            val w = 256
            val src = Bitmap.createScaledBitmap(cover, w, w * cover.height / maxOf(1, cover.width) and 1.inv(), true)
            val rgb = src.copy(Bitmap.Config.RGB_565, false)
            val faces = arrayOfNulls<android.media.FaceDetector.Face>(3)
            val n = android.media.FaceDetector(rgb.width, rgb.height, faces.size).findFaces(rgb, faces)
            n > 0
        } catch (e: Throwable) {
            false
        }
    }

    // ---- the model: downloaded once, checked, kept in the app's files ----

    @JvmStatic fun modelFile(ctx: Context) = File(File(ctx.filesDir, "models"), "lama_fp32.onnx")

    private fun model(ctx: Context): File? {
        val f = modelFile(ctx)
        if (f.isFile && f.length() > 0) return f
        if (MODEL_SHA256.isEmpty() || downloading) return null
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
        if (cm.activeNetwork == null || cm.isActiveNetworkMetered) return null
        downloading = true
        try {
            return download(f)
        } finally {
            downloading = false
        }
    }

    // (user 2026-12-02, "그거 어디서 받는데": Settings > Storage shows the model's state, and downloads or deletes it)

    /** How far the download is (0..1), or -1 when the size is not known. Meaningful while [isDownloading]. */
    @Volatile @JvmStatic var progress = -1f
        private set
    /** The last download asked for from Settings failed (not checked, cut off, no network). */
    @Volatile @JvmStatic var lastFailed = false
        private set

    @JvmStatic fun isDownloading() = downloading
    @JvmStatic fun hasModel(ctx: Context) = modelFile(ctx).let { it.isFile && it.length() > 0 }

    /** Downloads the model now, on any network (the person asked for it); [done] runs on the UI thread after. */
    @JvmStatic fun downloadNow(ctx: Context, done: Runnable) {
        val app = ctx.applicationContext
        if (hasModel(app) || MODEL_SHA256.isEmpty()) { main.post(done); return }
        synchronized(this) { if (downloading) return; downloading = true }
        lastFailed = false
        progress = 0f
        Thread({
            val ok = try { download(modelFile(app)) != null } catch (e: Throwable) { false } finally { downloading = false }
            main.post {
                lastFailed = !ok
                // (covers waiting for the model try again at once)
                if (ok) retryAt.clear()
                done.run()
            }
        }, "siren-model-download").apply { isDaemon = true }.start()
    }

    /** Deletes the model (and any part of one); the player draws the mirrors until it is downloaded again. */
    @JvmStatic fun deleteModel(ctx: Context) {
        if (downloading) return
        val f = modelFile(ctx)
        f.delete()
        File(f.parentFile, f.name + ".part").delete()
        main.post { mem.clear() }
    }

    private fun download(dest: File): File? {
        val url = URL(modelUrl)
        if (url.protocol != "https" || url.host != MODEL_HOST) return null
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")
        val c = url.openConnection() as HttpsURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.instanceFollowRedirects = true    // (to the file host; HTTPS only: Java does not follow to another protocol)
        try {
            if (c.responseCode != 200) return null
            if (c.url.protocol != "https") return null
            val total = c.contentLengthLong
            var got = 0L
            progress = if (total > 0) 0f else -1f
            val md = MessageDigest.getInstance("SHA-256")
            c.inputStream.use { ins ->
                FileOutputStream(part).use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n)
                        out.write(buf, 0, n)
                        got += n
                        if (total > 0) progress = got.toFloat() / total
                    }
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (!hex.equals(MODEL_SHA256, ignoreCase = true)) { part.delete(); return null }
            return if (part.renameTo(dest)) dest else null
        } catch (e: Throwable) {
            part.delete()
            return null
        } finally {
            c.disconnect()
        }
    }

    // ---- the outpainting itself ----

    /** Where each pass looks (model units, rows of the fill): a [SIZE] square at the top and one at the bottom. */
    @JvmStatic
    fun passes(top: Int, bottom: Int): List<IntArray> {
        val h = top + SIZE + bottom
        val out = ArrayList<IntArray>()
        // {square's first row, first row to fill, row after the last to fill}
        if (top > 0) out.add(intArrayOf(0, 0, top))
        if (bottom > 0) out.add(intArrayOf(h - SIZE, top + SIZE, h))
        return out
    }

    private class Lama(file: File) : AutoCloseable {
        private val env = ai.onnxruntime.OrtEnvironment.getEnvironment()
        private val session = env.createSession(file.absolutePath, ai.onnxruntime.OrtSession.SessionOptions())

        fun outpaint(cover: Bitmap, top: Int, bottom: Int): Bitmap? {
            val h = top + SIZE + bottom
            val canvas = IntArray(SIZE * h)
            cover.getPixels(canvas, top * SIZE, SIZE, 0, 0, SIZE, SIZE)
            val names = session.inputNames.toList()
            for (p in passes(top, bottom)) {
                val y0 = p[0]
                val img = FloatArray(3 * SIZE * SIZE)
                val mask = FloatArray(SIZE * SIZE)
                for (y in 0 until SIZE) {
                    val cy = y0 + y
                    val hole = cy >= p[1] && cy < p[2]
                    for (x in 0 until SIZE) {
                        val i = y * SIZE + x
                        if (hole) { mask[i] = 1f; continue }
                        val c = canvas[cy * SIZE + x]
                        img[i] = ((c shr 16) and 255) / 255f
                        img[SIZE * SIZE + i] = ((c shr 8) and 255) / 255f
                        img[2 * SIZE * SIZE + i] = (c and 255) / 255f
                    }
                }
                val ti = ai.onnxruntime.OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(img), longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong()))
                val tm = ai.onnxruntime.OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(mask), longArrayOf(1, 1, SIZE.toLong(), SIZE.toLong()))
                val res = session.run(mapOf(names[0] to ti, names[1] to tm))
                val o = (res[0] as ai.onnxruntime.OnnxTensor).floatBuffer
                val out = FloatArray(3 * SIZE * SIZE)
                o.get(out)
                res.close(); ti.close(); tm.close()
                var mx = 0f
                for (v in out) if (v > mx) mx = v
                val k = if (mx > 2f) 1f else 255f       // (0..255 or 0..1, whichever the export gives)
                for (y in 0 until SIZE) {
                    val cy = y0 + y
                    if (cy < p[1] || cy >= p[2]) continue
                    for (x in 0 until SIZE) {
                        val i = y * SIZE + x
                        val r = (out[i] * k).toInt().coerceIn(0, 255)
                        val g = (out[SIZE * SIZE + i] * k).toInt().coerceIn(0, 255)
                        val b = (out[2 * SIZE * SIZE + i] * k).toInt().coerceIn(0, 255)
                        canvas[cy * SIZE + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
            }
            val bmp = Bitmap.createBitmap(SIZE, h, Bitmap.Config.ARGB_8888)
            bmp.setPixels(canvas, 0, SIZE, 0, 0, SIZE, h)
            return bmp
        }

        override fun close() {
            try { session.close() } catch (_: Throwable) { }
        }
    }
}
