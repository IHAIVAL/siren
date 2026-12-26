package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.keep.asides
import com.oneuibook.siren.next.keep.putAside
import com.oneuibook.siren.next.keep.readWhole
import com.oneuibook.siren.next.keep.swapIn
import com.oneuibook.siren.next.keep.writeSure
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
 *    when, a name to show, the song's length), `gone` (key → when it was taken off) and `coming` (key → what another of
 *    the user's devices gave it, its files not here yet). The last two and [MyCoverShare]: Siren 링크 keeps the covers the
 *    same on the user's devices (C7, user card 12-19 18:47 KST).
 *  - Keys ([Keys]): a song `t:<TrackId>`; the same song on another source `n:<title>|<first artist>` with its length
 *    within [NAME_MS]; an album `a:<first artist>|<album>`. One song's clip: its own, then its name's, then its album's
 *    (user card 12-19 19:21 KST "내 영상 먼저": before Canvas and Apple, which the player sees to).
 *  - [stage] reads a picked file into [dir] and judges it ([MyMotionGate]); [bindSong] / [bindAlbum] keep the staged file
 *    and write the bind; [cancel] drops it. Nothing is fetched from anywhere: only the picker's own stream is read.
 *
 * [ready]: the clips of the songs [follow] was given (the playing one and the next ones) and [keepBack]'s, as Canvas's.
 * [changes] counts every bind and unbind, so the player's art is made again ([TrackArtStore.remake]).
 *
 * 3.3.0 E2, cover editing (docs/COVER_EDIT_PLAN.md 5; user 12-20 "걍 커버 자체를 편집으로. 그리고 사진도 비율 좀 자유롭게"):
 * a bind's target is a clip or a photo crop. A photo is read once ([stagePhoto]) and kept as `<src>.src.jpg` in [dir]
 * (its long side at most [MyCoverGate.SRC_LONG], no EXIF; `<src>` = the picked file's SHA-1, 24 hex) so it can be
 * cropped again from where it was ([photoOf]); a crop ([putPhoto]) is [coverDir]/`my_<id>.jpg` and, when it is tall or
 * wide, its 대표 네모 `my_<id>_sq.jpg` (`<id>` = the SHA-1 of both, 24 hex). A tall crop is a still-only [Clip] on the
 * Canvas path ([clipFor]); a square or wide one is the player's cover ([coverKey]), a wide one's sheet made from its
 * whole picture ([wideFile]). [hides]: the followed songs a photo of the user's stands for, so no Canvas or Apple clip
 * plays over it. An album's bind keeps the album's own picture addresses ([albumCover]): lists show its crop there.
 */
class MyMotionStore(
    internal val dir: File,
    internal val coverDir: File,
    recordFile: File,
    private val io: Executor,
    internal val probe: (File) -> MyMotionGate.Probe? = ClipProbe::read,
    private val strip: (File, File) -> IntArray? = { a, b -> ClipStrip.videoOnly(a, b) },
    internal val firstPicture: (File, File, Int) -> Boolean = { a, b, px -> ClipStrip.firstPicture(a, b, px) },
    /** A tall clip's baked black bands, as Canvas's (null: none / could not read). */
    private val judge: (File) -> ClipBands.Verdict? = { f -> ClipBands.of(f) },
    private val clock: () -> Long = System::currentTimeMillis,
    /** 3.3.0 E2: a photo file read, its long side kept at [Int] px or more (thinned by powers of two), turned upright. */
    private val decodePhoto: (File, Int) -> android.graphics.Bitmap? = MyCoverIo::decode,
) {
    /** A file read and judged, waiting for "넣기" (or dropped). [clip] is null when it could not be made at all. */
    class Staged(val probe: MyMotionGate.Probe?, val verdict: MyMotionGate.Verdict?, val clip: Clip?, val id: String?, val refused: Refusal?) {
        val ok: Boolean get() = refused == null && verdict?.ok == true && clip != null && id != null
    }

    /** Why a file was refused before its lines could be judged. */
    enum class Refusal { READ, TOO_LARGE, NOT_VIDEO, NOT_PICTURE }

    /** 3.3.0 E2: a photo read and kept for the edit screen ([src] its id), or why not. */
    class PhotoStaged(val src: String?, val w: Int, val h: Int, val refused: Refusal?) {
        val ok: Boolean get() = refused == null && src != null && w > 0 && h > 0
    }

    /** 3.3.0 E2: what a bind of the user's stands for: a video ([clip] its id) or a photo crop. */
    enum class Kind { VIDEO, PHOTO }

    enum class Put { OK, FULL, NOT_STAGED }

    /**
     * What one bind is, for Settings' list: a video's [shape] and [clip], or a photo's [photo] shape and [cover] (its
     * square, a key [com.oneuibook.siren.next.local.LocalArt] reads).
     */
    class Entry(val key: String, val label: String, val album: Boolean, val shape: MyMotionGate.Shape?, val bytes: Long, val clip: Clip?,
                val photo: MyCoverGate.Shape? = null, val cover: String? = null) {
        val kind: Kind get() = if (photo != null) Kind.PHOTO else Kind.VIDEO
    }

    internal val record = MyMotionRecord(recordFile)

    /** A bind's key was given a cover or had it taken off, here or by a cover that came whole (the link: [MyCoverShare]). */
    @Volatile var told: (String) -> Unit = {}

    private val made = MutableStateFlow<Map<TrackId, Clip>>(emptyMap())
    val ready: StateFlow<Map<TrackId, Clip>> = made

    private val hidden = MutableStateFlow<Set<TrackId>>(emptySet())
    /** 3.3.0 E2: the followed songs a photo of the user's stands for (no Canvas or Apple clip over it). */
    val hides: StateFlow<Set<TrackId>> = hidden

    private val changed = MutableStateFlow(0)
    val changes: StateFlow<Int> = changed

    /** Why the last picked file was not taken (the self test's `my motion:` line), or null. */
    @Volatile var lastRefusal: String? = null
        internal set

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
        val h = HashSet<TrackId>()
        for (t in ts) {
            clipFor(t)?.let { m[t.id] = it }
            val b = bindOf(t) ?: continue
            if (record.pic(b.second.clip) != null) h += t.id
            // (an album's song played: its picture's address is the album's too, for the lists, [albumCover])
            if (Keys.isAlbum(b.first)) t.artUrl?.let { u -> ArtAddress.key(u)?.let { k -> if (record.art(k) != b.first) io.execute { record.putArt(k, b.first) } } }
        }
        if (m != made.value) made.value = m
        if (h != hidden.value) hidden.value = h
    }

    /**
     * [t]'s clip: its own, then the same song's by name and length, then its album's; null: none. Kept per song until the
     * next bind or unbind: the player and its art ask on every change of the state. A photo's: a tall crop's, still only.
     */
    fun clipFor(t: Track): Clip? {
        synchronized(memo) { if (t in memo) return memo[t] }
        val c = bindOf(t)?.second?.clip?.let { clipOf(it) ?: stillOf(it) }
        synchronized(memo) { if (memo.size >= MEMO) memo.clear(); memo[t] = c }
        return c
    }

    /** By the whole song (its name, album and length are part of the answer). */
    private val memo = HashMap<Track, Clip?>()

    /** [t]'s bind and its key: its own (by id, then by name and length), then its album's; only one whose target is kept. */
    private fun bindOf(t: Track): Pair<String, MyMotionRecord.Bind>? = songBind(t) ?: albumBind(t, t.artist, t.album, null)

    /**
     * 3.6.0 item 3: an on-device song's album ([com.oneuibook.siren.next.local.LocalSong.albumKey]); null: not one. The app
     * sets it. Its songs may each name another artist, so such an album is bound by this key ([Keys.local]).
     */
    @Volatile var localAlbum: (Track) -> String? = { null }

    /** 3.6.0 item 3: an on-device album's songs' (artist, album) pairs, for its 3.3.0 binds; the app sets it. */
    @Volatile var localNames: (String) -> List<Pair<String, String>> = { emptyList() }

    /**
     * The album's bind whose target is kept: an on-device album's by its key ([local], else [t]'s), then by artist and
     * name (3.3.0 binds of on-device albums were made so, and are read still).
     */
    private fun albumBind(t: Track?, artist: String, album: String, local: String?): Pair<String, MyMotionRecord.Bind>? {
        (local ?: t?.let { localAlbum(it) })?.let { Keys.local(it) }?.let { k -> record.bind(k)?.takeIf { kept(it.clip) }?.let { return k to it } }
        val k = Keys.album(artist, album) ?: return null
        return record.bind(k)?.takeIf { kept(it.clip) }?.let { k to it }
    }

    /**
     * 3.6.0 item 3: the cover the user gave the on-device album [albumKey] (a [coverKey]: a photo's 대표 네모 or a square
     * clip's first picture), for its songs' and tile's picture in every list; [names]: its songs' (artist, album) pairs, for
     * a 3.3.0 bind. Null: none.
     */
    fun localCover(albumKey: String, names: List<Pair<String, String>>): String? {
        record.bind(Keys.local(albumKey))?.takeIf { kept(it.clip) }?.let { b -> coverKeyOf(b.clip)?.let { return it } }
        for ((artist, album) in names) {
            val k = Keys.album(artist, album) ?: continue
            record.bind(k)?.takeIf { kept(it.clip) }?.let { b -> coverKeyOf(b.clip)?.let { return it } }
        }
        return null
    }

    private fun songBind(t: Track): Pair<String, MyMotionRecord.Bind>? {
        val own = Keys.track(t)
        record.bind(own)?.takeIf { kept(it.clip) }?.let { return own to it }
        val n = Keys.name(t) ?: return null
        val b = record.bind(n)?.takeIf { kept(it.clip) } ?: return null
        if (t.durationMs > 0L && b.ms > 0L && kotlin.math.abs(t.durationMs - b.ms) > NAME_MS) return null
        return n to b
    }

    /** Whether [id]'s files are here: a video's clip, or a photo's crop. */
    internal fun kept(id: String): Boolean = clipOf(id) != null || picFile(id) != null

    /** The clip bound to [t] itself (by its id, or the same song by name and length); null: none, or a photo. */
    fun songClip(t: Track): Clip? = songBind(t)?.second?.clip?.let { clipOf(it) ?: stillOf(it) }

    /** The clip bound to the album [album] of [artist] (the album page asks this too); null: none, or a photo. */
    fun albumClip(artist: String, album: String, local: String? = null): Clip? =
        albumBind(null, artist, album, local)?.second?.let { clipOf(it.clip) ?: stillOf(it.clip) }

    /** 3.3.0 E6, the self test: what [t] shows of the user's: (its own or its album's, video or photo, its shape); null: none. */
    fun what(t: Track): Triple<Boolean, Kind, String>? {
        val (k, b) = bindOf(t) ?: return null
        val own = !Keys.isAlbum(k)
        record.pic(b.clip)?.let { return Triple(own, Kind.PHOTO, it.shape.key) }
        return record.clip(b.clip)?.let { Triple(own, Kind.VIDEO, it.shape.key) }
    }

    /** 3.3.0 E3: what is bound to [t] itself ([album] false) or to its album: video or photo; null: nothing. */
    fun kindOf(t: Track?, artist: String, album: String, forAlbum: Boolean, local: String? = null): Kind? {
        val b = if (!forAlbum) t?.let { songBind(it) }?.second else albumBind(t, artist, album, local)?.second
        return b?.let { if (record.pic(it.clip) != null) Kind.PHOTO else Kind.VIDEO }
    }

    /** The square of what is bound to [t] itself ([forAlbum] false) or its album (a [LocalArt] key), for the sheet's look. */
    fun squareOf(t: Track?, artist: String, album: String, forAlbum: Boolean, local: String? = null): String? {
        val b = if (!forAlbum) t?.let { songBind(it) }?.second else albumBind(t, artist, album, local)?.second
        return b?.let { coverKeyOf(it.clip) }
    }

    /**
     * The player's cover for [t] (user card 12-19 20:27 KST "첫 장면으로 바꾸기"): a square clip's first picture as a key
     * [com.oneuibook.siren.next.local.LocalArt] reads ("file://…covers/mm_<id>.jpg?v=<id>"), so its cover, mirror,
     * background and the bottom bar's picture are of the clip; a photo's square (3.3.0 E4: a tall or wide crop's 대표 네모);
     * null: the song's own cover. Also what the notification, the lock screen and the widget show (3.3.0 E5).
     */
    fun coverKey(t: Track): String? = bindOf(t)?.second?.clip?.let { coverKeyOf(it) }

    private fun coverKeyOf(id: String): String? {
        val f = record.pic(id)?.let { p -> if (p.shape == MyCoverGate.Shape.SQUARE) picFile(id) else squareFile(id) }
            ?: clipOf(id)?.takeIf { it.onCover }?.let { coverFile(id) }
            ?: return null
        if (!f.isFile || f.length() <= 0L) return null
        return "file://" + f.path + "?v=" + id
    }

    /**
     * 3.3.0 E4: the whole picture of a wide photo crop whose square is [key] (a [coverKey]), for its mirror sheet with its
     * own sides beside the cover ([com.oneuibook.siren.next.look.MirrorCanvas.buildWide]); null: not one.
     */
    fun wideFile(key: String): File? {
        if (!key.startsWith("file://")) return null
        val name = File(key.substring(7).substringBefore('?')).name
        if (!name.startsWith(PHOTO_PREFIX) || !name.endsWith(SQUARE_END)) return null
        val id = name.removePrefix(PHOTO_PREFIX).removeSuffix(SQUARE_END)
        if (record.pic(id)?.shape != MyCoverGate.Shape.WIDE) return null
        return picFile(id)
    }

    /**
     * 3.3.0 E5 (user card 12-20 01:54 KST "재생 표시 전부 + 앨범 목록"): an album's own picture [url] (any size of it) as
     * the cover the user gave the album, a [LocalArt] key; null: not one of theirs. A song's own bind is not shown in
     * lists (its picture is its album's).
     */
    fun albumCover(url: String): String? {
        if (!record.hasArts()) return null
        val k = ArtAddress.key(url) ?: return null
        val bindKey = record.art(k) ?: return null
        return record.bind(bindKey)?.let { coverKeyOf(it.clip) }
    }

    private fun coverFile(id: String) = File(coverDir, COVER_PREFIX + id + ".jpg")
    internal fun photoFile(id: String) = File(coverDir, PHOTO_PREFIX + id + ".jpg")
    internal fun squareFile(id: String) = File(coverDir, PHOTO_PREFIX + id + SQUARE_END)
    internal fun narrowFile(id: String) = File(coverDir, PHOTO_PREFIX + id + NARROW_END)
    internal fun srcFile(src: String) = File(dir, src + SRC_END)
    private fun picFile(id: String): File? = if (record.pic(id) == null) null else photoFile(id).takeIf { it.isFile && it.length() > 0L }

    /** A tall photo crop as a clip of one still picture (3.3.0 E4: the Canvas path, no player opened). */
    private fun stillOf(id: String): Clip? {
        val p = record.pic(id)?.takeIf { it.shape == MyCoverGate.Shape.TALL } ?: return null
        val f = picFile(id) ?: return null
        if (narrow && p.alt != null && p.altW > 0 && p.altH > 0) narrowFile(id).takeIf { it.isFile && it.length() > 0L }?.let { return StillClip(it, p.altW, p.altH) }
        return StillClip(f, p.w, p.h)
    }

    /**
     * 3.6.1 (user 12-20 "폴드 메인에선 3:4가, 커버에선 9:16이 더 잘받는데 이거까지 모두 고려한 커팅"): the player stands on a
     * narrow screen (a phone, the 폴드 울트라's cover screen): a tall photo shows its narrow crop there
     * ([MyMotionRecord.PicRec.alt], 9:16 by default), its main crop (3:4 by default) everywhere else. The player sets it.
     */
    @Volatile var narrow: Boolean = false
        set(v) {
            if (field == v) return
            field = v
            synchronized(memo) { memo.clear() }
            publish()
        }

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

    /** The staged file is not wanted (a staged photo no crop uses goes too). */
    fun cancel() {
        clearStage()
        val src = synchronized(this) { stagedSrc.also { stagedSrc = null } } ?: return
        if (record.picIds().none { record.pic(it)?.src == src }) srcFile(src).delete()
    }

    private fun clearStage() { dir.listFiles { f -> f.name.startsWith(STAGE) }?.forEach { it.delete() } }

    /** Binds the staged clip to the song [t] (its id and its name with its length). */
    fun bindSong(t: Track, st: Staged): Put {
        val keys = listOfNotNull(Keys.track(t), Keys.name(t))
        return keep(st, keys, label(t.title, t.artist), t.durationMs)
    }

    /**
     * Binds the staged clip to the album [album] of [artist]; [url]: the album's own picture (the lists, 3.3.0 E5);
     * [local]: an on-device album's key (3.6.0 item 3: bound by it, its songs' artists may differ).
     */
    fun bindAlbum(artist: String, album: String, st: Staged, url: String? = null, local: String? = null): Put {
        val k = albumKey(artist, album, local) ?: return Put.NOT_STAGED
        val put = keep(st, listOf(k), label(album, Keys.firstArtist(artist)), 0L)
        if (put == Put.OK) learnArt(url, k)
        return put
    }

    /** The key an album is bound by: an on-device album's own ([Keys.local]), else by artist and name. */
    private fun albumKey(artist: String, album: String, local: String?): String? = local?.let { Keys.local(it) } ?: Keys.album(artist, album)

    private fun learnArt(url: String?, key: String) { url?.let { ArtAddress.key(it) }?.let { record.putArt(it, key) } }

    private fun label(a: String, b: String) = listOf(a, b).filter { it.isNotBlank() }.joinToString(" · ")

    /** (the video is looked through before the lock is taken: [follow] waits for it on the main thread at each change of the player's state) */
    private fun keep(st: Staged, keys: List<String>, label: String, ms: Long): Put {
        val id = st.id ?: return Put.NOT_STAGED
        val p = st.probe ?: return Put.NOT_STAGED
        val shape = st.verdict?.shape ?: return Put.NOT_STAGED
        if (!st.ok) return Put.NOT_STAGED
        val bare = File(dir, STAGE + ".mp4")
        val mp4 = File(dir, "$id.mp4")
        fun kept() = mp4.isFile && mp4.length() > 0L && record.clip(id) != null
        fun full() = bytes() + photoBytes() - freedBy(keys) + bare.length() > MyMotionGate.TOTAL_CAP
        val ready = if (kept()) null else {
            if (!bare.isFile) return Put.NOT_STAGED
            if (full()) return Put.FULL
            clipReady(id, bare, File(dir, STAGE + ".jpg"), p, shape)
        }
        synchronized(this) {
            if (!kept()) {
                if (ready == null) return Put.NOT_STAGED
                if (full()) { ready.cover?.delete(); return Put.FULL }
                if (!putClip(id, ready)) return Put.NOT_STAGED
            } else ready?.cover?.delete()
            clearStage()
            bindAll(keys, id, label, ms)
        }
        return Put.OK
    }

    /** The bytes that go once [keys] name something else: the files nothing but them names. */
    private fun freedBy(keys: List<String>): Long =
        keys.mapNotNull { k -> record.bind(k)?.clip }.distinct().filter { c -> record.users(c).all { it in keys } }.sumOf { c -> sizeOf(c) }

    /** A judged video [file] with what [putClip] needs beside it: its first picture, a square one's cover, its line. */
    internal class ClipReady(val file: File, val still: File, val cover: File?, val line: MyMotionRecord.ClipRec)

    /** Makes what is shown of the judged video [file] ([p], [shape]); its first picture is [still] already. */
    internal fun clipReady(id: String, file: File, still: File, p: MyMotionGate.Probe, shape: MyMotionGate.Shape): ClipReady {
        val cover = if (shape == MyMotionGate.Shape.SQUARE) {
            coverDir.mkdirs()
            val part = File(coverDir, COVER_PREFIX + id + ".jpg.part")
            if (runCatching { firstPicture(file, part, COVER_PX) }.getOrDefault(false) && part.length() > 0L) part else { part.delete(); null }
        } else null
        val bands = if (shape == MyMotionGate.Shape.TALL) runCatching { judge(file) }.getOrNull()?.takeIf { !it.unread }?.cut(p.h) else null
        return ClipReady(file, still, cover, MyMotionRecord.ClipRec(shape, p.w, p.h, p.ms, file.length(), clock(), bands?.top ?: 0, bands?.bottom ?: 0))
    }

    /** [r]'s files become the clip [id]'s; false: they could not be moved. */
    @Synchronized
    internal fun putClip(id: String, r: ClipReady): Boolean {
        val mp4 = File(dir, "$id.mp4")
        mp4.delete()
        if (!r.file.renameTo(mp4)) { r.cover?.delete(); return false }
        File(dir, "$id.jpg").delete()
        r.still.renameTo(File(dir, "$id.jpg"))
        r.cover?.renameTo(coverFile(id))
        record.putClip(id, r.line)
        return true
    }

    /** [keys] now name [id]; what they named before goes when nothing else names it. */
    private fun bindAll(keys: List<String>, id: String, label: String, ms: Long) {
        val now = later(keys)
        for (k in keys) bind(k, MyMotionRecord.Bind(id, now, label, ms))
        changedNow()
        keys.forEach { told(it) }
    }

    /** The time of a change made here: after the last one of [keys], also when that was made on a device whose clock is ahead. */
    private fun later(keys: List<String>): Long = maxOf(clock(), keys.maxOf { record.changedAt(it) } + 1)

    /** [key] names [b]'s clip from now on. */
    @Synchronized
    internal fun bind(key: String, b: MyMotionRecord.Bind) {
        val old = record.bind(key)
        record.putBind(key, b)
        if (old != null && old.clip != b.clip) tidyClip(old.clip)
    }

    /** [key] has no cover since [at]. */
    @Synchronized
    internal fun drop(key: String, at: Long) {
        val old = record.bind(key)
        record.drop(key, at)
        if (old != null) tidyClip(old.clip)
    }

    /** A song's cover is given under its id and its name at once: the other of the two keys, [key] being one ([bindSong]). */
    internal fun twins(key: String): List<String> {
        val b = record.bind(key) ?: return emptyList()
        val other = if (key.startsWith("n:")) "t:" else if (key.startsWith("t:")) "n:" else return emptyList()
        return record.binds().filter { (k, x) -> k.startsWith(other) && x.clip == b.clip && x.at == b.at }.map { it.first }
    }

    // ---- photos (3.3.0 E2) ----

    /**
     * Reads the picked photo from [open] (at most [MyCoverGate.MAX_READ]), turns it upright and keeps it as
     * `<src>.src.jpg` (long side at most [MyCoverGate.SRC_LONG], no EXIF) for the edit screen. Blocking: off the main
     * thread. Kept until [cancel] when no bind comes of it.
     */
    fun stagePhoto(open: () -> InputStream?): PhotoStaged {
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
                        if (total > MyCoverGate.MAX_READ) return@runCatching -1L
                        out.write(buf, 0, n)
                    }
                    total
                }
            }
        }.getOrNull()
        if (read == null || read == 0L) return refusePhoto(Refusal.READ, raw)
        if (read < 0L) return refusePhoto(Refusal.TOO_LARGE, raw)
        val src = runCatching { sha1(raw).take(24) }.getOrNull() ?: return refusePhoto(Refusal.READ, raw)
        val kept = srcFile(src)
        if (!(kept.isFile && kept.length() > 0L)) {
            val b = runCatching { decodePhoto(raw, MyCoverGate.SRC_LONG) }.getOrNull() ?: return refusePhoto(Refusal.NOT_PICTURE, raw)
            val (w, h) = MyCoverGate.fitLong(b.width, b.height, MyCoverGate.SRC_LONG).let { it[0] to it[1] }
            val fit = if (w == b.width && h == b.height) b else android.graphics.Bitmap.createScaledBitmap(b, w, h, true)
            if (!MyCoverIo.write(fit, kept, MyCoverIo.SRC_QUALITY)) return refusePhoto(Refusal.READ, raw)
        }
        raw.delete()
        val size = MyCoverIo.size(kept) ?: return refusePhoto(Refusal.NOT_PICTURE, kept)
        synchronized(this) { stagedSrc = src }
        lastRefusal = null
        return PhotoStaged(src, size[0], size[1], null)
    }

    /** The photo kept for the edit screen ([stagePhoto], [photoOf]); its long side at most [long]. Off the main thread. */
    fun srcPicture(src: String, long: Int = MyCoverGate.SRC_LONG): android.graphics.Bitmap? =
        srcFile(src).takeIf { it.isFile }?.let { runCatching { decodePhoto(it, long) }.getOrNull() }

    /** The photo [src]'s size as kept. */
    fun srcSize(src: String): IntArray? = srcFile(src).takeIf { it.isFile }?.let { MyCoverIo.size(it) }

    /** The photo staged and not bound yet (it goes with [cancel] unless a bind uses it). */
    private var stagedSrc: String? = null

    private fun refusePhoto(why: Refusal, vararg drop: File): PhotoStaged {
        drop.forEach { it.delete() }
        lastRefusal = "photo " + why.name.lowercase()
        return PhotoStaged(null, 0, 0, why)
    }

    /** What a photo bind was cropped from, to crop it again from where it was: its photo and its box. */
    class PhotoOf(val src: String, val box: CropBox, val alt: CropBox? = null)

    /** The photo crop bound to [t] itself ([forAlbum] false) or to its album; null: none (or a video). */
    fun photoOf(t: Track?, artist: String, album: String, forAlbum: Boolean, local: String? = null): PhotoOf? {
        val b = if (!forAlbum) t?.let { songBind(it) }?.second else albumBind(t, artist, album, local)?.second
        val p = b?.let { record.pic(it.clip) } ?: return null
        if (!srcFile(p.src).isFile) return null
        return PhotoOf(p.src, p.box, p.alt)
    }

    /** Crops [src] by [box] and binds it to the song [t]. Blocking. */
    fun putPhotoSong(t: Track, src: String, box: CropBox, alt: CropBox? = null): Put =
        putPhoto(src, box, listOfNotNull(Keys.track(t), Keys.name(t)), label(t.title, t.artist), t.durationMs, alt)

    /** Crops [src] by [box] and binds it to the album; [url]: the album's own picture (the lists). Blocking. */
    fun putPhotoAlbum(artist: String, album: String, url: String?, src: String, box: CropBox, local: String? = null, alt: CropBox? = null): Put {
        val k = albumKey(artist, album, local) ?: return Put.NOT_STAGED
        val put = putPhoto(src, box, listOf(k), label(album, Keys.firstArtist(artist)), 0L, alt)
        if (put == Put.OK) learnArt(url, k)
        return put
    }

    /** (cropped and made into files' bytes before the lock is taken, as [keep]) */
    private fun putPhoto(src: String, box: CropBox, keys: List<String>, label: String, ms: Long, alt: CropBox? = null): Put {
        val pic = srcPicture(src) ?: return Put.NOT_STAGED
        val r = box.px(pic.width, pic.height)
        if (MyCoverGate.check(r[2], r[3]).isNotEmpty()) return Put.NOT_STAGED
        val made = MyCoverIo.crop(pic, r, box.sq) ?: return Put.NOT_STAGED
        val bytes = MyCoverIo.jpeg(made.picture, MyCoverIo.QUALITY) ?: return Put.NOT_STAGED
        val sq = made.square?.let { MyCoverIo.jpeg(it, MyCoverIo.QUALITY) ?: return Put.NOT_STAGED }
        val shape = MyCoverGate.shapeOf(made.picture.width, made.picture.height)
        // (3.6.1: a tall crop's narrow screens' crop, itself tall and within the rules; else none)
        val ar = if (shape == MyCoverGate.Shape.TALL) alt?.px(pic.width, pic.height)?.takeIf {
            MyCoverGate.check(it[2], it[3]).isEmpty() && MyCoverGate.shapeOf(it[2], it[3]) == MyCoverGate.Shape.TALL } else null
        val narrowPic = ar?.let { MyCoverIo.crop(pic, it, 0.5f)?.picture }
        val nb = narrowPic?.let { MyCoverIo.jpeg(it, MyCoverIo.QUALITY) ?: return Put.NOT_STAGED }
        // (of every file: the same crop with its 대표 네모 or its narrow crop moved is another cover)
        val id = sha1(bytes + (sq ?: ByteArray(0)) + (nb ?: ByteArray(0))).take(24)
        synchronized(this) {
            if (record.pic(id) == null || picFile(id) == null) {
                val add = bytes.size + (sq?.size ?: 0) + (nb?.size ?: 0)
                if (bytes() + photoBytes() - freedBy(keys) + add > MyMotionGate.TOTAL_CAP) return Put.FULL
                coverDir.mkdirs()
                if (!MyCoverIo.put(bytes, photoFile(id))) return Put.NOT_STAGED
                if (sq != null && !MyCoverIo.put(sq, squareFile(id))) { photoFile(id).delete(); return Put.NOT_STAGED }
                if (nb != null && !MyCoverIo.put(nb, narrowFile(id))) { photoFile(id).delete(); squareFile(id).delete(); return Put.NOT_STAGED }
                record.putPic(id, MyMotionRecord.PicRec(shape, made.picture.width, made.picture.height, src, box, add.toLong(), clock(),
                    if (narrowPic != null) alt else null, narrowPic?.width ?: 0, narrowPic?.height ?: 0))
            }
            if (stagedSrc == src) stagedSrc = null
            bindAll(keys, id, label, ms)
        }
        return Put.OK
    }

    private fun sizeOf(id: String): Long = record.pic(id)?.bytes ?: File(dir, "$id.mp4").length()

    /** Bytes of the kept photo crops and their photos. */
    fun photoBytes(): Long = record.picIds().sumOf { id -> record.pic(id)?.bytes ?: 0L } +
        (dir.listFiles { f -> f.name.endsWith(SRC_END) }?.sumOf { it.length() } ?: 0L)

    /** Takes [t]'s own clip off (its id and its name); its album's stays. */
    fun unbindSong(t: Track) {
        val own = record.bind(Keys.track(t))?.clip
        // (its name's bind goes with it when it is the same clip, or when the song had only its name's: another
        // source's copy of the song bound by itself keeps its own)
        val name = Keys.name(t)?.takeIf { n -> record.bind(n)?.let { b -> own == null || b.clip == own } == true }
        unbind(listOfNotNull(Keys.track(t), name))
    }

    /**
     * Takes the album's clip off; an on-device album's ([local]) by its key and by artist and name for each of its songs'
     * artists ([localNames]: a 3.3.0 bind of it, which it would show again).
     */
    fun unbindAlbum(artist: String, album: String, local: String? = null) {
        val names = local?.let { localNames(it) }.orEmpty()
        val keys = (listOfNotNull(local?.let { Keys.local(it) }, Keys.album(artist, album)) + names.mapNotNull { (a, n) -> Keys.album(a, n) }).distinct()
        if (keys.isNotEmpty()) unbind(keys)
    }

    /** Takes one bind off by its key (Settings' list): a song's other key with it, by which the player would show it still. */
    fun remove(key: String) = unbind(listOf(key) + twins(key))

    @Synchronized
    private fun unbind(keys: List<String>) {
        val now = later(keys)
        val had = keys.filter { record.bind(it) != null || record.coming(it) != null }
        for (k in had) drop(k, now)
        changedNow()
        had.forEach { told(it) }
    }

    /** A clip no bind uses any more: its files and its line go. */
    private fun tidyClip(id: String) {
        if (record.users(id).isNotEmpty()) return
        record.pic(id)?.let { p ->
            photoFile(id).delete(); squareFile(id).delete(); narrowFile(id).delete()
            record.dropPic(id)
            // (its photo goes when no other crop is of it)
            if (record.picIds().none { record.pic(it)?.src == p.src }) srcFile(p.src).delete()
            return
        }
        File(dir, "$id.mp4").delete(); File(dir, "$id.jpg").delete(); coverFile(id).delete()
        record.dropClip(id)
    }

    /**
     * At start, off the main thread: a file in [dir] or a cover of ours in [coverDir] that no clip line names goes (a
     * stage left by a killed app, a clip whose line was never written). None goes when the record was damaged once: what it
     * does not name may be a cover the user put in.
     */
    fun tidy() = io.execute {
        synchronized(this) {
            if (record.damaged()) return@execute
            val ids = record.clipIds().filter { record.users(it).isNotEmpty() }.toSet()
            for (c in record.clipIds()) if (c !in ids) tidyClip(c)
            val pics = record.picIds().filter { record.users(it).isNotEmpty() }.toSet()
            for (c in record.picIds()) if (c !in pics) tidyClip(c)
            val srcs = pics.mapNotNull { record.pic(it)?.src }.toSet()
            // (what came of a cover not whole yet is asked for again)
            File(dir, MyCoverShare.DIR).deleteRecursively()
            dir.listFiles()?.forEach { f -> val n = f.name.substringBefore('.'); if (n !in ids && !(f.name.endsWith(SRC_END) && n in srcs)) f.delete() }
            coverDir.listFiles { f -> f.name.startsWith(COVER_PREFIX) }?.forEach { f ->
                if (f.name.removePrefix(COVER_PREFIX).substringBefore('.') !in ids) f.delete()
            }
            coverDir.listFiles { f -> f.name.startsWith(PHOTO_PREFIX) }?.forEach { f ->
                if (f.name.removePrefix(PHOTO_PREFIX).substringBefore('.').substringBefore('_') !in pics) f.delete()
            }
        }
    }

    internal fun changedNow() { synchronized(memo) { memo.clear() }; changed.update { it + 1 }; publish() }

    // ---- Settings and the self test ----

    /** The binds, a song's two keys once: by its name alone only one given on another device to a file of that one. */
    private fun shown(): List<Pair<String, MyMotionRecord.Bind>> = record.binds().let { all ->
        val byId = all.filter { it.first.startsWith("t:") }.map { it.second.clip to it.second.at }.toSet()
        all.filter { (k, b) -> !k.startsWith("n:") || b.clip to b.at !in byId }
    }

    /** Every bind, songs and albums, newest first. */
    fun list(): List<Entry> = shown()
        .sortedByDescending { it.second.at }
        .mapNotNull { (k, b) ->
            record.pic(b.clip)?.let { p ->
                if (picFile(b.clip) == null) return@mapNotNull null
                return@mapNotNull Entry(k, b.label, Keys.isAlbum(k), null, p.bytes, stillOf(b.clip), photo = p.shape, cover = coverKeyOf(b.clip))
            }
            val r = record.clip(b.clip) ?: return@mapNotNull null
            val c = clipOf(b.clip) ?: return@mapNotNull null
            Entry(k, b.label, Keys.isAlbum(k), r.shape, r.bytes, c, cover = coverKeyOf(b.clip))
        }

    /** Bytes of the kept clips (the stills and covers not counted). */
    fun bytes(): Long = dir.listFiles { f -> f.name.endsWith(".mp4") && !f.name.startsWith(STAGE) }?.sumOf { it.length() } ?: 0L

    /** (clips kept, songs bound, albums bound). */
    fun counts(): Triple<Int, Int, Int> {
        val (albums, songs) = shown().partition { Keys.isAlbum(it.first) }
        return Triple(record.clipIds().size, songs.size, albums.size)
    }

    /** 3.3.0 E6: photo crops kept, and photos kept to crop again from. */
    fun photoCounts(): Pair<Int, Int> = record.picIds().size to (dir.listFiles { f -> f.name.endsWith(SRC_END) }?.size ?: 0)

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

        /** 3.6.0 item 3: an on-device album by its key (`l:lalbum:<id>`, a merged album's `l:lalbumx:…`). */
        fun local(albumKey: String) = "l:$albumKey"

        /** Whether [key] is an album's (by artist and name, or an on-device album's). */
        fun isAlbum(key: String) = key.startsWith("a:") || key.startsWith("l:")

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
        /** 3.3.0 E2: a photo crop's files in [COVER_DIR] (`my_<id>.jpg`, its 대표 네모 `my_<id>_sq.jpg`), its photo in [DIR]. */
        const val PHOTO_PREFIX = "my_"
        const val SQUARE_END = "_sq.jpg"
        /** 3.6.1: a tall crop's narrow screens' crop ([MyMotionRecord.PicRec.alt]). */
        const val NARROW_END = "_n.jpg"
        const val SRC_END = ".src.jpg"
        /** The cover made from a square clip's first picture, px a side at most (the player reads covers up to 1280). */
        const val COVER_PX = 1080
        /** The same song on another source: its length within this of the one bound. */
        const val NAME_MS = 3_000L
        /** Songs whose answer [clipFor] keeps. */
        private const val MEMO = 64
        private const val STAGE = "in"

        internal fun sha1(b: ByteArray): String = MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

        internal fun sha1(f: File): String {
            val md = MessageDigest.getInstance("SHA-1")
            f.inputStream().use { ins -> val b = ByteArray(64 * 1024); while (true) { val n = ins.read(b); if (n < 0) break; md.update(b, 0, n) } }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/**
 * The record of the user's moving covers: clips, photo crops (3.3.0), binds, the binds taken off, and the album pictures'
 * addresses their album binds stand for. One JSON file; a 3.2.0 one (no photos, no addresses) reads as it was. A copy of it
 * as it was when last read whole is kept beside it, for when it is damaged; the damaged one is kept too, never written over.
 */
class MyMotionRecord(private val file: File) {
    data class ClipRec(val shape: MyMotionGate.Shape, val w: Int, val h: Int, val ms: Long, val bytes: Long, val at: Long, val bt: Int = 0, val bb: Int = 0)
    data class Bind(val clip: String, val at: Long, val label: String, val ms: Long = 0L)
    /** 3.3.0 E2: a photo crop: its shape and size, the photo it is of ([src]) and its box there, its files' bytes. */
    data class PicRec(val shape: MyCoverGate.Shape, val w: Int, val h: Int, val src: String, val box: CropBox, val bytes: Long, val at: Long,
                      /** 3.6.1: a tall crop's second crop for the narrow screens ([MyMotionStore.narrow]) and its size; null: none. */
                      val alt: CropBox? = null, val altW: Int = 0, val altH: Int = 0)

    /**
     * C7: what another of the user's devices gave a key, until its files are here: [bytes] of them, a photo's facts
     * ([pic], its sizes not known yet). [refused]: they came, and this device cannot show them.
     */
    data class Coming(val bind: Bind, val bytes: Long, val pic: PicRec?, val refused: Boolean = false)

    private var clips: HashMap<String, ClipRec>? = null
    private var pics: HashMap<String, PicRec>? = null
    private var binds: LinkedHashMap<String, Bind>? = null
    private var gone: HashMap<String, Long>? = null
    private var coming: LinkedHashMap<String, Coming>? = null
    private var arts: HashMap<String, String>? = null
    private val tmp = File(file.path + ".tmp")
    private val copy = File(file.path + ".bak")
    /** The file could be neither read nor put aside: nothing is written over it until it can. */
    private var held = false

    /** The record was damaged, now or in an earlier run: it may not name every cover the user put in. */
    @Synchronized fun damaged(): Boolean { load(); return held || file.asides().any { it.exists() } }

    /**
     * The record as it is written; when it is not there or damaged, the newer one that did not come to take its place, or the
     * copy. Null: there is none of them.
     */
    private fun written(): JSONObject? {
        file.readWhole { JSONObject(it) }?.let { o ->
            runCatching { if (!copy.isFile || !copy.readBytes().contentEquals(file.readBytes())) file.copyTo(copy, true) }
            return o
        }
        tmp.readWhole { JSONObject(it) }?.let { o -> runCatching { tmp.swapIn(file) }; return o }
        // (no record and no copy of one: the first start. One that is gone altogether is marked as a damaged one is)
        val gone = !file.isFile && copy.isFile
        held = !file.putAside()
        if (gone) runCatching { file.asides().first().createNewFile() }
        return copy.readWhole { JSONObject(it) }
    }

    @Synchronized fun clip(id: String): ClipRec? { load(); return clips!![id] }
    @Synchronized fun pic(id: String): PicRec? { load(); return pics!![id] }
    @Synchronized fun bind(key: String): Bind? { load(); return binds!![key] }
    @Synchronized fun binds(): List<Pair<String, Bind>> { load(); return binds!!.map { it.key to it.value } }
    @Synchronized fun clipIds(): List<String> { load(); return clips!!.keys.toList() }
    @Synchronized fun picIds(): List<String> { load(); return pics!!.keys.toList() }
    @Synchronized fun users(id: String): List<String> { load(); return binds!!.filterValues { it.clip == id }.keys.toList() }
    @Synchronized fun gone(key: String): Long? { load(); return gone!![key] }
    @Synchronized fun coming(key: String): Coming? { load(); return coming!![key] }
    @Synchronized fun coming(): List<Pair<String, Coming>> { load(); return coming!!.map { it.key to it.value } }
    /** Every key with a cover, or that had one. */
    @Synchronized fun keys(): Set<String> { load(); return binds!!.keys + coming!!.keys + gone!!.keys }
    /** When [key]'s cover was last given or taken off, on whichever device; 0: never. */
    @Synchronized fun changedAt(key: String): Long { load(); return maxOf(binds!![key]?.at ?: 0L, coming!![key]?.bind?.at ?: 0L, gone!![key] ?: 0L) }
    /** The picture addresses that stand for [key]. */
    @Synchronized fun artsOf(key: String): List<String> { load(); return arts!!.filterValues { it == key }.keys.toList() }
    /** The album bind key an album picture's address ([ArtAddress.key]) stands for. */
    @Synchronized fun art(address: String): String? { load(); return arts!![address] }
    @Synchronized fun hasArts(): Boolean { load(); return arts!!.isNotEmpty() }
    @Synchronized fun putClip(id: String, c: ClipRec) { load(); clips!![id] = c; save() }
    @Synchronized fun putPic(id: String, p: PicRec) { load(); pics!![id] = p; save() }
    @Synchronized fun putBind(key: String, b: Bind) { load(); binds!![key] = b; gone!!.remove(key); coming!!.remove(key); save() }
    @Synchronized fun putComing(key: String, c: Coming) { load(); coming!![key] = c; gone!!.remove(key); save() }
    /** [key]'s bind goes and is not told of (a key of this device's only). */
    @Synchronized fun forget(key: String) { load(); if (binds!!.remove(key) != null) save() }
    @Synchronized fun putArt(address: String, key: String) {
        load()
        if (arts!![address] == key) return
        // (at most [MAX_ARTS]: the oldest learned goes first)
        if (arts!!.size >= MAX_ARTS) arts!!.keys.firstOrNull()?.let { arts!!.remove(it) }
        arts!![address] = key; save()
    }
    @Synchronized fun drop(key: String, at: Long) { load(); binds!!.remove(key); coming!!.remove(key); gone!![key] = at; arts!!.values.removeAll { it == key }; save() }
    @Synchronized fun dropClip(id: String) { load(); clips!!.remove(id); save() }
    @Synchronized fun dropPic(id: String) { load(); pics!!.remove(id); save() }

    private fun load() {
        if (clips != null) return
        val cc = HashMap<String, ClipRec>(); val pp = HashMap<String, PicRec>(); val bb = LinkedHashMap<String, Bind>()
        val ww = LinkedHashMap<String, Coming>()
        val gg = HashMap<String, Long>(); val aa = LinkedHashMap<String, String>()
        written()?.let { o ->
            o.optJSONObject("clips")?.let { c -> for (k in c.keys()) c.optJSONObject(k)?.let { e ->
                val shape = MyMotionGate.Shape.of(e.optString("s")) ?: return@let
                cc[k] = ClipRec(shape, e.optInt("w"), e.optInt("h"), e.optLong("ms"), e.optLong("b"), e.optLong("t"), e.optInt("bt"), e.optInt("bb"))
            } }
            o.optJSONObject("pics")?.let { c -> for (k in c.keys()) c.optJSONObject(k)?.let { picOf(it) }?.let { pp[k] = it } }
            o.optJSONObject("binds")?.let { b -> for (k in b.keys()) b.optJSONObject(k)?.let { bindOf(it) }?.let { bb[k] = it } }
            o.optJSONObject("coming")?.let { b -> for (k in b.keys()) b.optJSONObject(k)?.let { e ->
                val pic = e.optJSONObject("pic")
                val c = Coming(bindOf(e) ?: return@let, e.optLong("b"), pic?.let { picOf(it) }, e.optBoolean("no"))
                if ((pic == null) == (c.pic == null)) ww[k] = c
            } }
            o.optJSONObject("gone")?.let { g -> for (k in g.keys()) gg[k] = g.optLong(k) }
            o.optJSONObject("arts")?.let { a -> for (k in a.keys()) a.optString(k).takeIf { it.isNotEmpty() }?.let { aa[k] = it } }
        }
        clips = cc; pics = pp; binds = bb; gone = gg; arts = aa; coming = ww
    }

    private fun bindOf(e: JSONObject): Bind? = e.optString("c").takeIf { it.isNotEmpty() }?.let { Bind(it, e.optLong("t"), e.optString("l"), e.optLong("ms")) }

    private fun json(v: Bind) = JSONObject().put("c", v.clip).put("t", v.at).put("l", v.label).also { e -> if (v.ms > 0L) e.put("ms", v.ms) }

    private fun picOf(e: JSONObject): PicRec? {
        val shape = MyCoverGate.Shape.of(e.optString("s")) ?: return null
        val box = CropBox(e.optDouble("l", 0.0).toFloat(), e.optDouble("tp", 0.0).toFloat(), e.optDouble("r", 1.0).toFloat(),
            e.optDouble("bm", 1.0).toFloat(), e.optDouble("sq", 0.5).toFloat())
        val alt = e.optJSONObject("n")?.let { n -> CropBox(n.optDouble("l", 0.0).toFloat(), n.optDouble("tp", 0.0).toFloat(),
            n.optDouble("r", 1.0).toFloat(), n.optDouble("bm", 1.0).toFloat(), 0.5f) to (n.optInt("w") to n.optInt("h")) }
        return PicRec(shape, e.optInt("w"), e.optInt("h"), e.optString("src"), box, e.optLong("b"), e.optLong("t"),
            alt?.first, alt?.second?.first ?: 0, alt?.second?.second ?: 0)
    }

    private fun json(v: PicRec) = JSONObject().put("s", v.shape.key).put("w", v.w).put("h", v.h).put("src", v.src)
        .put("l", v.box.l.toDouble()).put("tp", v.box.t.toDouble()).put("r", v.box.r.toDouble()).put("bm", v.box.b.toDouble()).put("sq", v.box.sq.toDouble())
        .put("b", v.bytes).put("t", v.at).also { e -> v.alt?.let { n -> e.put("n", JSONObject().put("l", n.l.toDouble()).put("tp", n.t.toDouble())
            .put("r", n.r.toDouble()).put("bm", n.b.toDouble()).put("w", v.altW).put("h", v.altH)) } }

    private fun save() {
        val c = JSONObject(); for ((k, v) in clips!!) c.put(k, JSONObject().put("s", v.shape.key).put("w", v.w).put("h", v.h).put("ms", v.ms).put("b", v.bytes).put("t", v.at)
            .also { e -> if (v.bt > 0 || v.bb > 0) e.put("bt", v.bt).put("bb", v.bb) })
        val p = JSONObject(); for ((k, v) in pics!!) p.put(k, json(v))
        val b = JSONObject(); for ((k, v) in binds!!) b.put(k, json(v))
        val w = JSONObject(); for ((k, v) in coming!!) w.put(k, json(v.bind).put("b", v.bytes).also { e -> v.pic?.let { e.put("pic", json(it)) }; if (v.refused) e.put("no", true) })
        val g = JSONObject(); for ((k, v) in gone!!) g.put(k, v)
        val a = JSONObject(); for ((k, v) in arts!!) a.put(k, v)
        runCatching {
            file.parentFile?.mkdirs()
            if (held) held = !file.putAside()
            if (held) return
            tmp.writeSure(JSONObject().put("v", 2).put("clips", c).put("pics", p).put("binds", b).put("gone", g).put("arts", a).put("coming", w).toString())
            // (renameTo does not replace a file on Windows: only the first change would be kept there)
            runCatching { tmp.swapIn(file) }.onFailure { tmp.delete() }
        }
    }

    companion object {
        /** Album picture addresses kept. */
        const val MAX_ARTS = 2000
    }
}

/**
 * 3.3.0 E5: one album picture as a key whatever size of it was asked: Spotify's are one picture at three sizes
 * (`i.scdn.co/image/ab67616d` + 8 hex for the size + the picture's own 24 hex), kept as `scdn:<own>`; any other https
 * address as it is. Null: not a picture address (an on-device one is the song's own).
 */
object ArtAddress {
    private val SPOTIFY = Regex("^https://i\\.scdn\\.co/image/ab67616d[0-9a-f]{8}([0-9a-f]{24})$")

    fun key(url: String): String? {
        if (!url.startsWith("https://")) return null
        SPOTIFY.find(url)?.let { return "scdn:" + it.groupValues[1] }
        return url
    }
}

/** 3.3.0 E2: reading, cropping and writing the user's cover photos (no new library: ImageDecoder, as CoverImage). */
object MyCoverIo {
    const val QUALITY = 92
    const val SRC_QUALITY = 92

    /** [f] read upright, its long side kept at [long] px or more (thinned by powers of two); null: not a picture here. */
    fun decode(f: File, long: Int): android.graphics.Bitmap? {
        runCatching {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(f)) { dec, info, _ ->
                dec.setTargetSampleSize(MyCoverGate.sample(info.size.width, info.size.height, long))
                dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()?.let { return it }
        // (a picture ImageDecoder could not read: as BitmapFactory has it, not turned)
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        return android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = MyCoverGate.sample(o.outWidth, o.outHeight, long) })
    }

    /** A picture file's size (w, h) without reading it whole. */
    fun size(f: File): IntArray? {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.path, o)
        return if (o.outWidth > 0 && o.outHeight > 0) intArrayOf(o.outWidth, o.outHeight) else null
    }

    /** A crop as kept: [picture], and its 대표 네모 when it is not square itself. */
    class Made(val picture: android.graphics.Bitmap, val square: android.graphics.Bitmap?)

    /**
     * [src]'s box [r] (x, y, w, h px): a square one at most [MyCoverGate.SQUARE_PX] a side, another at most
     * [MyCoverGate.OUT_LONG] on its long side with its 대표 네모 ([sq], [MyCoverGate.square]) at most [MyCoverGate.SQUARE_PX].
     */
    fun crop(src: android.graphics.Bitmap, r: IntArray, sq: Float): Made? = runCatching {
        val (x, y, w, h) = r.let { listOf(it[0], it[1], it[2], it[3]) }
        val shape = MyCoverGate.shapeOf(w, h)
        val long = if (shape == MyCoverGate.Shape.SQUARE) MyCoverGate.SQUARE_PX else MyCoverGate.OUT_LONG
        val out = MyCoverGate.fitLong(w, h, long)
        val pic = scaled(src, x, y, w, h, out[0], out[1])
        val square = if (shape == MyCoverGate.Shape.SQUARE) null else {
            val s = MyCoverGate.square(w, h, sq)
            val side = minOf(s[2], MyCoverGate.SQUARE_PX)
            scaled(src, x + s[0], y + s[1], s[2], s[2], side, side)
        }
        Made(pic, square)
    }.getOrNull()

    private fun scaled(src: android.graphics.Bitmap, x: Int, y: Int, w: Int, h: Int, ow: Int, oh: Int): android.graphics.Bitmap {
        val out = android.graphics.Bitmap.createBitmap(ow, oh, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).drawBitmap(src, android.graphics.Rect(x, y, x + w, y + h), android.graphics.Rect(0, 0, ow, oh),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return out
    }

    fun jpeg(b: android.graphics.Bitmap, q: Int): ByteArray? = runCatching {
        val o = java.io.ByteArrayOutputStream()
        if (!b.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, o)) return@runCatching null
        o.toByteArray()
    }.getOrNull()

    /** [b] as a JPEG at [f], written beside it first. */
    fun write(b: android.graphics.Bitmap, f: File, q: Int): Boolean = jpeg(b, q)?.let { put(it, f) } ?: false

    /** [bytes] at [f], written beside it first (no half file is ever read). */
    fun put(bytes: ByteArray, f: File): Boolean = runCatching {
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        runCatching { tmp.swapIn(f) }.onFailure { tmp.delete(); return@runCatching false }
        true
    }.getOrDefault(false)
}

/**
 * 3.3.0 E4: a tall photo crop shown where a Canvas is (user card 12-20 01:41 KST "B. 모양 그대로도"): one still picture,
 * [file] itself; no player is opened for it ([com.oneuibook.siren.next.ui.ClipShow]).
 */
class StillClip(file: File, w: Int, h: Int) : Clip(file, w, h) {
    override val still: File? get() = file.takeIf { it.isFile && it.length() > 0L }
    override val stillOnly: Boolean get() = true
}
