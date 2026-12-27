package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.CanvasFile
import com.oneuibook.siren.next.core.ffi.CanvasLine
import com.oneuibook.siren.next.core.ffi.ClipFetched
import com.oneuibook.siren.next.core.ffi.canvasAllowed
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.net.URL
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask

/**
 * A song's Canvas clip on disk, its sound track taken off, [w] × [h] its picture's size (S7). (Its preview luminance,
 * V8, is gone: the preview is white with its shadow over everything, user 12-07, 0.0.15 b65 G3.)
 */
open class Clip(
    val file: File, val w: Int, val h: Int,
    /** 2.0.0 b68 item 1: black bands baked into the file above and below its picture (rows at [w] × [h]); null: none. */
    val cut: ClipBands.Cut? = null,
    /**
     * 2.5.2 M4: an Apple Music moving cover (MotionStore), shown in the cover's own place and shape: no glow round it,
     * the cover's mirror stays.
     */
    val onCover: Boolean = false,
) {
    /** The picture's own height without its baked bands. */
    val picH: Int get() = h - (cut?.let { it.top + it.bottom } ?: 0)

    /**
     * b67 N2/N3: the clip's first picture as a still beside it (`<key>.jpg`), shown the moment its song comes (a skip, a
     * pull), before its player has opened. Null: none made (yet).
     */
    open val still: File? get() = File(file.parentFile, file.nameWithoutExtension + ".jpg").takeIf { it.isFile && it.length() > 0L }

    /** 3.3.0 E4: a picture only ([StillClip], the user's tall cover photo): [still] is shown and no player opens. */
    open val stillOnly: Boolean get() = false

    /** Its first picture where that is no file ([still]): a song's own video's ([com.oneuibook.siren.next.playback.VideoClip]). A worker thread. */
    open fun picture(): android.graphics.Bitmap? = null

    /** What plays it; null: the app's own ([com.oneuibook.siren.next.playback.ClipPlayers]). */
    open val players: com.oneuibook.siren.next.playback.ClipPlayers? get() = null
}

/**
 * Spotify Canvas, the songs' looping clips (docs/CANVAS_PLAN.md 2.2, 10): asked and kept for the playing song and the next
 * two, as [TrackArtStore] makes their art, and published in [ready] once a clip is on disk. Spotify songs only.
 *
 *  - S1 a clip is taken from Spotify's clip host only ([allowed]), without following a redirect;
 *  - S2 one over [MAX_BYTES] is not kept;
 *  - S3 its sound track is taken off ([strip]) so its player never opens a sound output;
 *  - S4 kept in the cache as `<id>.mp4` and never fetched again; past [MAX_TOTAL] the ones longest unused go;
 *  - S5 a song without one is written down and not asked again for 7 days;
 *  - S6 [mode] "Wi-Fi only" asks nothing on a metered network (the clips kept still play);
 *  - O1 the liked songs' clips in [likedDir] (data, never trimmed by itself; read before the cache), made by [ahead]
 *    up to [LIKED_CAP] (O3), dropped when the like goes;
 *  - O4 one record ([recordFile]) of every song asked: clip or none, its size, when; a song
 *    change knows at once whether there is a clip and plays it from its file without asking.
 *
 * [ask] is Spotify's answer for a song uri (null: could not ask now), [fetch] writes a clip to a file.
 */
class CanvasStore(
    private val dir: File,
    private val io: Executor,
    private val ask: (String) -> Answer?,
    private val mode: () -> Mode,
    private val metered: () -> Boolean,
    private val fetch: (String, File, Long) -> Fetched = ::download,
    private val strip: (File, File) -> IntArray? = { a, b -> ClipStrip.videoOnly(a, b) },
    /** 2.0.0 b68 B1: judges a clip's baked black bands (strict, [ClipBands]); null: could not read it. */
    private val judge: (File) -> ClipBands.Verdict? = { f -> ClipBands.of(f) },
    /** b67 N2/N3: writes the clip's first picture as a JPEG still; false when it could not. */
    private val firstPicture: (File, File) -> Boolean = { a, b -> ClipStrip.firstPicture(a, b) },
    private val clock: () -> Long = System::currentTimeMillis,
    /** O1: the liked songs' clips (filesDir/canvas_liked); null: none kept apart. */
    val likedDir: File? = null,
    /** O4: the record (filesDir/keep/canvas.json); null: [dir]/record.json. */
    recordFile: File? = null,
    /**
     * b97 (user 12-12 "유튜브 뮤직모드에서 canvas 왜 안떠?"): a YouTube Music song's Spotify track id, by title, artist and
     * length through Spotify's search (blocking, off the main thread): the id, "" when Spotify has no such song, null
     * when it could not be asked now. Null: YouTube Music songs get no Canvas.
     */
    private val spotifyOf: ((Track) -> String?)? = null,
) {
    enum class Mode(val key: String) {
        OFF("off"), WIFI("wifi"), ALWAYS("always");
        companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } ?: DEFAULT }
    }

    /** What Spotify said for a song: its clip's address, or null for none. */
    class Answer(val url: String?, /** The answer named something, but no video this app takes (not "none"). */ val other: Boolean = false)

    /** Why the last clip was not taken (self test's `canvas:` line), or null. */
    @Volatile var lastSkip: String? = null

    enum class Fetched { OK, TOO_BIG, FAILED }

    /** O4: one song's line in the record. */
    data class Rec(
        val has: Boolean, val w: Int = 0, val h: Int = 0, val at: Long = 0L,
        /** b68 B1: the band rows cut at the file's size (-1: not judged yet; 0 / 0: none), and the verdict's words. */
        val bt: Int = -1, val bb: Int = -1, val note: String? = null,
        /** 2.0.3 C2: the [ClipBands.RULES] it was judged under (1: before the version was written down). */
        val rules: Int = ClipBands.RULES,
        /** 2.5.0 D2: times its frames could not be read (no verdict); judged again on a later run up to [READ_TRIES]. */
        val tries: Int = 0,
    ) {
        /** Judged under the rules in force: an older verdict is judged once again. */
        val judged: Boolean get() = bt >= 0 && bb >= 0 && rules >= ClipBands.RULES
        val cut: ClipBands.Cut? get() = if (bt > 0 && bb > 0) ClipBands.Cut(bt, bb) else null
    }

    private val record = CanvasRecord(recordFile ?: File(dir, "record.json"))

    private val made = MutableStateFlow<Map<TrackId, Clip>>(emptyMap())
    val ready: StateFlow<Map<TrackId, Clip>> = made

    /**
     * Songs the user turned to their cover (a tap, or ⋮ "커버 보기"): this run only, each song by itself; the next song
     * starts with its clip again (Q1, the plan's default).
     */
    private val coverPicked = MutableStateFlow<Set<TrackId>>(emptySet())
    val covers: StateFlow<Set<TrackId>> = coverPicked

    fun showCover(id: TrackId, cover: Boolean) = coverPicked.update { if (cover) it + id else it - id }

    private val pending = HashSet<TrackId>()
    /** Clips whose still is being made (or could not be). */
    private val stilling = HashSet<File>()
    /** Clips whose bands are being judged (or could not be). */
    private val judging = HashSet<String>()

    /** The still for the clip [f] beside it; nothing on failure. */
    private fun makeStill(f: File) {
        val out = File(f.parentFile, f.nameWithoutExtension + ".jpg")
        val part = File(f.parentFile, f.nameWithoutExtension + ".jpg.part")
        if (runCatching { firstPicture(f, part) }.getOrDefault(false) && part.length() > 0L) part.renameTo(out) else part.delete()
    }
    /** Songs that could not be asked now (no answer, a network fault): not asked again before this. */
    private val later = HashMap<TrackId, Long>()

    /**
     * 2.5.2 M5: Canvas's word on the Spotify song [key]: true a clip, false none (written down lately), null not known
     * yet. Apple's moving cover is looked up only after a false.
     */
    fun said(key: String): Boolean? = record.said(key, clock())

    /** b97: YouTube Music songs, and (3.16.0) files → their Spotify track id ("" none), found this run. */
    private val matched = java.util.concurrent.ConcurrentHashMap<TrackId, String>()

    /** The Spotify track id whose Canvas [id] shows: a Spotify song's own, another's match; null unknown. */
    fun keyOf(id: TrackId): String? = when (id.source) {
        Source.SPOTIFY -> id.local.takeIf { ID.matches(it) }
        else -> matched[id]?.takeIf { it.isNotEmpty() }
    }

    /** [said] for any song: one with no Spotify match has none; one not matched yet is not known. */
    fun saidFor(id: TrackId): Boolean? = when (id.source) {
        Source.SPOTIFY -> said(id.local)
        else -> matched[id]?.let { k -> if (k.isEmpty()) false else said(k) }
    }

    private fun takes(t: Track) = (t.id.source == Source.SPOTIFY && ID.matches(t.id.local)) || (t.id.source != Source.SPOTIFY && spotifyOf != null)

    /** 2.5.2 M5: called after a round of asking, off the main thread (the moving covers follow what Canvas said). */
    @Volatile var onAsked: (() -> Unit)? = null

    /** The current song and the next two, the Spotify ones (G3: asked in one go, so the page is woken once a change). */
    fun follow(s: PlayerState) {
        if (mode() == Mode.OFF) return
        // (this song and the next two: clips are downloads, the art's fourth song is not asked for)
        val tracks = s.prebuild.take(3).filter { takes(it) }
        val want = tracks.map { it.id }
        // (O4: a clip the record knows is shown from its file at once, on this thread)
        for (id in want) if (id !in made.value) keyOf(id)?.let { k -> known(k)?.let { publish(id, it) } }
        // (b67 N2/N3: a clip kept from before stills were made gets its still, once, off this thread)
        val noStill = synchronized(this) { want.mapNotNull { made.value[it] }.filter { it.still == null && stilling.add(it.file) } }
        if (noStill.isNotEmpty()) io.execute { for (c in noStill) runCatching { makeStill(c.file) } }
        // (b68 B1: a clip kept from before bands were judged is judged once, off this thread, and shown again with them)
        val unjudged = synchronized(this) {
            want.filter { id -> made.value[id] != null && keyOf(id)?.let { k -> record.get(k)?.let { !it.judged && it.tries < READ_TRIES } == true && judging.add(k) } == true }
        }
        if (unjudged.isNotEmpty()) io.execute {
            for (id in unjudged) runCatching {
                val c = made.value[id] ?: return@runCatching
                val k = keyOf(id) ?: return@runCatching
                val r = record.get(k) ?: return@runCatching
                val j = bandsOf(c.file, c.h)
                // (2.5.0 D2: no frame read is no verdict: written down as not judged, tried again next run)
                record.put(k, if (j.third) r.copy(bt = j.first?.top ?: 0, bb = j.first?.bottom ?: 0, note = j.second, rules = ClipBands.RULES, tries = 0)
                    else r.copy(bt = -1, bb = -1, note = j.second, tries = r.tries + 1))
                if (j.first != c.cut) publish(id, Clip(c.file, c.w, c.h, j.first))
            }
        }
        val todo = synchronized(this) {
            tracks.filter { t -> t.id !in made.value && t.id !in pending && clock() >= (later[t.id] ?: 0L) && matched[t.id] != "" }.onEach { pending += it.id }
        }
        if (todo.isEmpty()) { trimMemory(want); return }
        io.execute {
            for (t in todo) {
                runCatching { take(t) }
                synchronized(this) { pending -= t.id }
            }
            trimMemory(want)
            onAsked?.let { runCatching { it() } }
        }
    }

    /** The clip the record and the disk have for [key] (the liked songs' folder first), or null. */
    private fun known(key: String): Clip? {
        val r = record.get(key) ?: return null
        if (!r.has || r.w <= 0 || r.h <= 0) return null
        val f = fileOf(key) ?: return null
        return Clip(f, r.w, r.h, r.cut)
    }

    /**
     * b68 B1: [f]'s bands at its [fileH] rows, the verdict's words, and whether it is a verdict at all (2.5.0 D2: not when
     * the file or no frame of it could be read; never cut then).
     */
    private fun bandsOf(f: File, fileH: Int): Triple<ClipBands.Cut?, String, Boolean> {
        val v = runCatching { judge(f) }.getOrNull() ?: return Triple(null, "could not read" + (ClipBands.lastRead?.let { " [$it]" } ?: ""), false)
        if (v.unread) return Triple(null, v.line(), false)
        return Triple(v.cut(fileH), v.line(), true)
    }

    private fun fileOf(key: String): File? =
        likedDir?.let { File(it, "$key.mp4") }?.takeIf { it.isFile && it.length() > 0L }
            ?: File(dir, "$key.mp4").takeIf { it.isFile && it.length() > 0L }

    /**
     * [t]'s clip for a song that is not followed (docs/SHARE_CLIP_PLAN.md 2, sharing it), by the same rules: from its file, else
     * asked for once; null: none, or not now. What the player shows and when it asks again stay as they are. Blocking.
     */
    fun once(t: Track): Clip? {
        if (mode() == Mode.OFF || !takes(t)) return null
        (made.value[t.id] ?: keyOf(t.id)?.let(::known))?.let { return it }
        // (on the thread the player's are fetched on: one clip is never fetched twice at a time)
        val job = FutureTask<Clip?> { var c: Clip? = null; take(t, {}) { c = it }; c }
        io.execute(job)
        return runCatching { job.get() }.getOrNull()
    }

    /** Looks for [t]'s clip: [out] gets it; [again]: it could not be asked now. */
    private fun take(t: Track, again: () -> Unit = { retry(t.id) }, out: (Clip) -> Unit = { publish(t.id, it) }) {
        val id = t.id
        val key = keyOf(id) ?: run {
            // (b97: a YouTube Music song's Spotify match, asked once a run; a fault, or a file whose match is not known
            // yet, asked again after a while)
            val k = runCatching { spotifyOf?.invoke(t) }.getOrNull() ?: run { lastSkip = "no Spotify match asked"; again(); return }
            matched[id] = k.takeIf { ID.matches(it) }.orEmpty()
            keyOf(id) ?: run { lastSkip = "no Spotify song for this song"; return }
        }
        known(key)?.let { c -> if (c.file.parentFile == dir) c.file.setLastModified(clock()); out(c); return }
        if (said(key) == false) return
        if (mode() == Mode.OFF || (mode() == Mode.WIFI && metered())) { again(); return }
        val c = fetchInto(key, dir) ?: run { again(); return }
        trimDisk()
        out(c)
    }

    /**
     * Asks for [key]'s clip and puts it in [into] as `<key>.mp4`: the clip, or null (none is written down; a fault leaves
     * nothing written, to be asked again).
     */
    private fun fetchInto(key: String, into: File): Clip? {
        into.mkdirs(); dir.mkdirs()
        val a = ask("spotify:track:$key") ?: return null
        // (0.0.14 b63 "캔버스는 전혀 안뜸": only a plain "this song has none" is written down for 7 days; a host or a
        // kind of address this app does not take, a failed download or strip, is asked again later)
        val url = a.url ?: run { if (a.other) lastSkip = "not a video" else none(key); return null }
        if (!allowed(url)) { lastSkip = "host " + (runCatching { URL(url).host }.getOrNull() ?: "?"); return null }
        val raw = File(dir, "$key.part")
        when (fetch(url, raw, MAX_BYTES)) {
            Fetched.TOO_BIG -> { raw.delete(); none(key); return null }
            Fetched.FAILED -> { raw.delete(); lastSkip = "download failed"; return null }
            Fetched.OK -> {}
        }
        val out = File(into, "$key.strip")
        val size = runCatching { strip(raw, out) }.getOrNull()
        raw.delete()
        if (size == null || size.size < 2 || size[0] <= 0 || size[1] <= 0 || !out.isFile) { out.delete(); lastSkip = "strip failed"; return null }
        val f = File(into, "$key.mp4")
        f.delete()
        if (!out.renameTo(f)) { out.delete(); return null }
        f.setLastModified(clock())
        makeStill(f)
        val (cut, note, judged) = bandsOf(f, size[1])
        record.put(key, if (judged) Rec(true, size[0], size[1], clock(), cut?.top ?: 0, cut?.bottom ?: 0, note)
            else Rec(true, size[0], size[1], clock(), -1, -1, note, tries = 1).also { synchronized(this) { judging.add(key) } })
        return Clip(f, size[0], size[1], cut)
    }

    private fun retry(id: TrackId) = synchronized(this) { later[id] = clock() + RETRY_MS }

    private fun none(key: String) = record.none(key, clock())

    /** Every "none" written down goes (asked again), and nobody waits to be asked again; the clips stay. */
    fun forgetNone() { synchronized(this) { later.clear() }; record.forgetNone() }

    /** Songs in the record with a clip / written down as none. */
    fun counts(): Pair<Int, Int> = record.all().values.partition { it.has }.let { (with, without) -> with.size to without.size }

    /** The songs in the record with a clip, the last written down first, at most [most] (self test). */
    fun withClip(most: Int): List<String> = record.all().entries.filter { it.value.has }.sortedByDescending { it.value.at }.take(most).map { it.key }

    /** b68 B1 (self test): the judged clips, song id → (banded, the verdict's words). */
    fun bands(): Map<String, Pair<Boolean, String>> =
        record.all().filter { it.value.has && it.value.judged }.mapValues { (_, r) -> (r.cut != null) to (r.note ?: "") }

    /** 2.5.0 D3 (self test): clips whose frames could not be read for their bands, song id → (tries, the words). */
    fun unread(): Map<String, Pair<Int, String>> =
        record.all().filter { it.value.has && !it.value.judged && it.value.tries > 0 }.mapValues { (_, r) -> r.tries to (r.note ?: "") }

    private fun publish(id: TrackId, c: Clip) = made.update { it + (id to c) }

    /** Only the songs still followed stay published once there are more than a few (the files stay on disk). */
    private fun trimMemory(want: List<TrackId>) {
        val b = back
        made.update { m -> if (m.size <= MEMORY) m else m.filterKeys { it in want || it == b } }
    }

    /** b68 J4: the song before the playing one, kept with the next ones (its clip from the record, never asked for). */
    @Volatile private var back: TrackId? = null

    fun keepBack(id: TrackId?) {
        back = id
        if (id == null || mode() == Mode.OFF || id in made.value) return
        keyOf(id)?.let { k -> known(k)?.let { publish(id, it) } }
    }

    /** S4: past [MAX_TOTAL] the cache's clips longest unused go (never the liked songs' folder). */
    private fun trimDisk() {
        val all = dir.listFiles { x -> x.name.endsWith(".mp4") }?.sortedBy { it.lastModified() } ?: return
        var total = all.sumOf { it.length() }
        for (f in all) {
            if (total <= MAX_TOTAL) break
            total -= f.length()
            f.delete()
            File(dir, f.nameWithoutExtension + ".jpg").delete()
        }
    }

    // ---- O1–O3: the liked songs' clips, kept as data (pregen/Pregen's Canvas step) ----

    /**
     * The liked song [key]'s clip in [likedDir] (the calling thread): one the cache has is moved there, else it is asked
     * and fetched. False when it has none, could not be asked, or the folder is at [LIKED_CAP] (O3: no more fetched).
     * A song written down as none in the last 7 days is not asked again.
     */
    fun ahead(key: String): Boolean {
        val ld = likedDir ?: return false
        if (mode() == Mode.OFF || !ID.matches(key)) return false
        val r = record.get(key)
        val mine = File(ld, "$key.mp4")
        if (mine.isFile && mine.length() > 0L && r?.has == true) return true
        if (said(key) == false) return false
        val cached = File(dir, "$key.mp4")
        if (r?.has == true && cached.isFile && cached.length() > 0L) {
            ld.mkdirs()
            if (cached.renameTo(mine) || runCatching { cached.copyTo(mine, true); cached.delete() }.isSuccess) {
                val still = File(dir, "$key.jpg")
                if (still.isFile && !still.renameTo(File(ld, "$key.jpg"))) still.delete()
                return true
            }
        }
        if (aheadBytes() >= LIKED_CAP) return false
        return fetchInto(key, ld) != null
    }

    /** [key] needs nothing asked now: its clip is in the data folder, or it was written down as none lately. */
    fun aheadKnown(key: String): Boolean {
        if (said(key) != true) return said(key) == false
        return likedDir?.let { File(it, "$key.mp4") }?.let { it.isFile && it.length() > 0L } == true
    }

    /** Bytes of the liked songs' clips. */
    fun aheadBytes(): Long = likedDir?.listFiles { x -> x.name.endsWith(".mp4") }?.sumOf { it.length() } ?: 0L

    /** The folder is full (O3): the Canvas step stops. */
    fun aheadFull(): Boolean = aheadBytes() >= LIKED_CAP

    /** The liked song [key]'s clip kept ahead, when there is one (Settings' list of what was made ahead, item 31). */
    fun aheadFile(key: String): File? = likedDir?.let { File(it, "$key.mp4") }?.takeIf { it.isFile && it.length() > 0L }

    /** A song no longer liked: its clip leaves the data folder (the record keeps its size: it may be fetched again). */
    fun dropAhead(key: String) {
        if (!ID.matches(key)) return
        likedDir?.let { File(it, "$key.mp4").delete(); File(it, "$key.jpg").delete() }
    }

    /** Settings: the liked songs' clips go. */
    fun clearAhead() { likedDir?.listFiles()?.forEach { it.delete() } }

    /** Bytes of the clips in the cache (Settings). */
    fun bytes(): Long = dir.listFiles { x -> x.name.endsWith(".mp4") }?.sumOf { it.length() } ?: 0L

    /** Settings > "지우기": every clip in the cache and what was written down goes; what is shown stays until its song changes. */
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        // (the liked songs' clips stay, and their lines with them)
        record.keepOnly(likedDir?.list().orEmpty().filter { it.endsWith(".mp4") }.map { it.removeSuffix(".mp4") })
        synchronized(this) { later.clear() }
        made.value = emptyMap()
    }

    companion object {
        const val MAX_BYTES = 12L * 1024 * 1024
        const val MAX_TOTAL = 200L * 1024 * 1024
        /** O3 (Q4, the plan's default). */
        const val LIKED_CAP = 1024L * 1024 * 1024
        /** How long "this song has none" holds (the core's). */
        const val NONE_MS = 7L * 24 * 3600 * 1000
        const val RETRY_MS = 10L * 60 * 1000
        /** 2.5.0 D2: how many runs may try to read a clip's frames for its bands before it is left unjudged. */
        const val READ_TRIES = 3
        const val MEMORY = 8
        val DEFAULT = Mode.WIFI
        const val PREF = "canvas_mode"
        const val DIR = "canvas"
        const val LIKED_DIR = "canvas_liked"
        const val RECORD = "keep/canvas.json"
        private val ID = Regex("[A-Za-z0-9]{1,64}")

        /** An address a clip may be taken from: Spotify's clip host only (S1). */
        fun allowed(url: String): Boolean = canvasAllowed(url.wire())

        /** The clip at [url] into [to], never more than [limit] bytes, no redirect followed: from Spotify's clip host or Apple's video hosts only. */
        fun download(url: String, to: File, limit: Long): Fetched = when (CoreNet.sources.clip(url.wire(), to.path.wire(), limit)) {
            ClipFetched.OK -> Fetched.OK
            ClipFetched.TOO_BIG -> Fetched.TOO_BIG
            ClipFetched.FAILED -> Fetched.FAILED
        }
    }
}

/** O4: the Canvas record (song id → [CanvasStore.Rec]), one JSON file: the core's (core/siren-sources/src/clips.rs). */
class CanvasRecord(private val file: File) {
    private val core by lazy { CanvasFile.open(file.path.wire(), ClipBands.RULES) }

    fun get(key: String): CanvasStore.Rec? = core.get(key.wire())?.app()
    fun put(key: String, r: CanvasStore.Rec) = core.put(key.wire(), CanvasLine(r.has, r.w, r.h, r.at, r.bt, r.bb, r.note?.wire(), r.rules, r.tries))
    fun none(key: String, now: Long) = core.putNone(key.wire(), now)
    /** True a clip, false none (written down lately), null not known. */
    fun said(key: String, now: Long): Boolean? = core.said(key.wire(), now)
    fun forgetNone() = core.forgetNone()
    fun keepOnly(keys: List<String>) = core.keepOnly(keys.wire())
    fun all(): Map<String, CanvasStore.Rec> = core.all().mapValues { it.value.app() }

    private fun CanvasLine.app() = CanvasStore.Rec(has, w, h, at, above, below, note, rules, tries)
}
