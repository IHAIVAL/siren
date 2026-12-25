package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.core.ffi.MotionFile
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask

/**
 * 2.5.2 round, Apple Music's moving album covers (/mnt/project-files/next-009-feedback/bitchord-apple-motion-cover.md
 * M1–M6; user 12-12 "움직이는 커버 활성화햤어??" / "ㅇㅇ 다 추가해"): the square moving cover of a song's album, kept
 * as a silent clip like a Canvas one and shown in the cover's own place ([Clip.onCover]).
 *
 *  - Which songs: Spotify songs, YouTube Music songs and files with an album name, looked up whether they have a Canvas or not
 *    (2.9.5, user 12-14 "지금 캔버스 있으면 움직이는 커버를 아예 안가져와서 가로에서 움직이는 커버가 안뜨고": a phone on
 *    its side shows no Canvas but does show the moving cover). The player still shows a Canvas first where it shows one
 *    (M5, user's card 12-08 "Canvas 먼저, 없으면 애플"); that choice is made there, not here.
 *  - M2 the album: [albumOf] (an Apple song's own album; a Spotify one by its ISRC through the Apple page's own MusicKit
 *    when both are at hand, else the iTunes album search with the artist and the album name both the same).
 *  - M1 its square cover's master playlist: [squareOf] (b97, user "항상": Apple's catalog with the web player's anonymous
 *    token first, [AppleWeb]; then the public album page).
 *  - M3 the H.264 variant at most 1080 wide, when it is one file ([fileOf]), from Apple's video hosts only, no redirect,
 *    at most [MAX_BYTES]; its sound track taken off and its first picture kept, as a Canvas clip. Kept per Apple album
 *    (one file for all its songs) in [dir]; past [MAX_TOTAL] the ones longest unused go. A song or album with none is
 *    written down and not asked again for 7 days; a fault is asked again after [RETRY_MS].
 *  - Its own switch rules it, not the Canvas one (2.9.5, user "영상 끄면 그것도 꺼지는거야"); [asking] keeps it off a
 *    metered network unless Canvas is set to "항상".
 *
 * [Look]: what a step found — the value, or none ([Look.retry] false: written down), or a fault ([Look.retry] true).
 */
class MotionStore(
    private val dir: File,
    private val io: Executor,
    private val albumOf: (Track) -> Look,
    private val squareOf: (String) -> Look,
    private val fileOf: (String) -> Pair<AppleMotion.OneFile?, String> = AppleMotion::oneFile,
    /** Whether anything is asked now: the setting on, and not on a metered network unless Canvas is set to "항상". */
    private val asking: () -> Boolean,
    /** Whether a kept cover is shown at all (the setting on). */
    private val shows: () -> Boolean = asking,
    private val fetch: (String, File, Long) -> CanvasStore.Fetched = CanvasStore::download,
    private val strip: (File, File) -> IntArray? = { a, b -> ClipStrip.videoOnly(a, b) },
    private val firstPicture: (File, File) -> Boolean = { a, b -> ClipStrip.firstPicture(a, b) },
    private val clock: () -> Long = System::currentTimeMillis,
    /** The record (filesDir/keep/apple_motion.json); null: [dir]/record.json. */
    recordFile: File? = null,
) {
    class Look(val value: String?, val why: String = "", val retry: Boolean = false)

    /** Which Apple album a song's is ("" none), and which albums have a moving cover (the core's). */
    private val record by lazy { MotionFile.open((recordFile ?: File(dir, "record.json")).path.wire()) }

    private val made = MutableStateFlow<Map<TrackId, Clip>>(emptyMap())
    val ready: StateFlow<Map<TrackId, Clip>> = made

    /** Why the last song got no moving cover (the self test), or null. */
    @Volatile var lastSkip: String? = null

    private val pending = HashSet<TrackId>()
    private val later = HashMap<TrackId, Long>()

    /**
     * Spotify songs, and (b97, user 12-12 "유튜브 뮤직모드에서 … 움직이는 머시깽이도 안뜨고") YouTube Music songs with an album
     * name; 3.16.0 (UNIFIED_GAPS_PLAN 1, item 7), files with an artist and one too.
     */
    private fun takes(t: Track) = t.id.source == Source.SPOTIFY || (t.album.isNotBlank() && (t.id.source == Source.YTM || t.artist.isNotBlank()))

    /** The files met this run → what their Apple album is written down under ([localAlbum]'s page). */
    private val files = java.util.concurrent.ConcurrentHashMap<TrackId, String>()

    /** What [t]'s Apple album is written down under: its id; a file's album, as the phone numbers its files anew. */
    private fun keyOf(t: Track): String = if (t.id.source != Source.LOCAL) t.id.value
        else pageKey(localAlbum(t.artist, t.album)).also { files[t.id] = it }

    /** The current song and the next two: kept ones shown at once, the rest looked up off this thread. */
    fun follow(s: PlayerState) {
        if (!shows()) return
        val want = s.prebuild.take(3).filter { takes(it) }
        for (t in want) if (t.id !in made.value) known(keyOf(t))?.let { publish(t.id, it) }
        if (!asking()) return
        val todo = synchronized(this) {
            want.filter { t ->
                t.id !in made.value && t.id !in pending && clock() >= (later[t.id] ?: 0L)
            }.onEach { pending += it.id }
        }
        if (todo.isEmpty()) { trimMemory(want.map { it.id }); return }
        io.execute {
            for (t in todo) {
                runCatching { take(t) }.onFailure { retry(t.id); lastSkip = "error: ${it.javaClass.simpleName}" }
                synchronized(this) { pending -= t.id }
            }
            trimMemory(want.map { it.id })
        }
    }

    /**
     * [t]'s moving cover for a song that is not followed (docs/SHARE_CLIP_PLAN.md 2, sharing it), by the same rules: from its
     * file, else asked for once; null: none, or not now. What the player shows and when it asks again stay as they are. Blocking.
     */
    fun once(t: Track): Clip? {
        if (!shows() || !takes(t)) return null
        (made.value[t.id] ?: known(keyOf(t)))?.let { return it }
        if (!asking()) return null
        // (on the thread the player's are fetched on: one cover is never fetched twice at a time)
        val job = FutureTask<Clip?> { var c: Clip? = null; take(keyOf(t), { albumOf(t) }, {}) { c = it }; c }
        io.execute(job)
        return runCatching { job.get() }.getOrNull()
    }

    private val pageMade = MutableStateFlow<Map<String, Clip>>(emptyMap())
    /** b83 item 7: the album pages' moving covers, by [pageKey]. */
    val pages: StateFlow<Map<String, Clip>> = pageMade
    private val pagePending = HashSet<String>()
    private val pageLater = HashMap<String, Long>()

    /**
     * b83 item 7 (user 12-12 "움직이는 커버 여기서도 보여야하는데"): an album page's square moving cover, the same file a
     * song of that album shows on the player (kept per Apple album). [find] gives the Apple album: an Apple album page's
     * own id, a Spotify one's by the iTunes album search with the artist and the album name both the same. The same
     * settings rule it ([shows], [asking]); Canvas has no say here (an album has no Canvas).
     */
    fun followPage(key: String, find: () -> Look) {
        if (!shows() || key in pageMade.value) return
        record.albumOf(key.wire(), clock())?.takeIf { it.isNotEmpty() }?.let { a -> clipOf(a)?.let { c -> publishPage(key, c); return } }
        if (!asking()) return
        val go = synchronized(this) {
            (key !in pagePending && clock() >= (pageLater[key] ?: 0L)).also { if (it) pagePending += key }
        }
        if (!go) return
        io.execute {
            runCatching { take(key, find, { synchronized(this) { pageLater[key] = clock() + RETRY_MS } }) { publishPage(key, it) } }
                .onFailure { synchronized(this) { pageLater[key] = clock() + RETRY_MS }; lastSkip = "error: ${it.javaClass.simpleName}" }
            synchronized(this) { pagePending -= key }
        }
    }

    private fun publishPage(key: String, c: Clip) = pageMade.update { m -> (if (m.size >= MEMORY) m.entries.drop(1).associate { it.key to it.value } else m) + (key to c) }

    /** The song before the playing one: its kept cover only, never asked for (as CanvasStore.keepBack). */
    fun keepBack(id: TrackId?) {
        if (id == null || !shows() || id in made.value) return
        known(files[id] ?: id.value)?.let { publish(id, it) }
    }

    private fun known(key: String): Clip? {
        val album = record.albumOf(key.wire(), clock())?.takeIf { it.isNotEmpty() } ?: return null
        return clipOf(album)
    }

    private fun clipOf(album: String): Clip? {
        val r = record.size(album)?.takeIf { it.w > 0 && it.h > 0 } ?: return null
        val f = File(dir, "$album.mp4").takeIf { it.isFile && it.length() > 0L } ?: return null
        return Clip(f, r.w, r.h, onCover = true)
    }

    private fun take(t: Track) = take(keyOf(t), { albumOf(t) }, { retry(t.id) }) { publish(t.id, it) }

    /**
     * The Apple album written down for [key] (a song's id, or [pageKey]'s album page), else looked up with [find] and
     * written down ("" for none; a fault not). Blocking: off the main thread. Shared by the album page's editor's notes.
     */
    fun appleAlbum(key: String, find: () -> Look): Look { synchronized(albumLock) {
        record.albumOf(key.wire(), clock())?.let { return Look(it.ifEmpty { null }, "written down as none") }
        com.oneuibook.siren.next.look.Moving.awaitPage()
        val a = find()
        if (!a.value.isNullOrEmpty() || !a.retry) record.putAlbumOf(key.wire(), a.value.wire(), clock())
        return a
    } }

    /** One album look at a time: the album page's cover and notes ask for the same album at the same moment. */
    private val albumLock = Any()

    /** One look: [key]'s album, its kept cover, else its square cover asked for, fetched and kept; [out] gets the clip. */
    private fun take(key: String, find: () -> Look, again: () -> Unit, out: (Clip) -> Unit) {
        val a = appleAlbum(key, find)
        val album = a.value
        if (album.isNullOrEmpty()) { lastSkip = "album: " + a.why; if (a.retry) again(); return }
        clipOf(album)?.let { c -> c.file.setLastModified(clock()); out(c); return }
        if (record.hasNone(album.wire(), clock())) return
        com.oneuibook.siren.next.look.Moving.awaitPage()
        val master = squareOf(album)
        val url = master.value
        if (url.isNullOrEmpty()) {
            lastSkip = "album $album: " + master.why
            if (master.retry) again() else none(album, master.why)
            return
        }
        val (one, why) = fileOf(url)
        if (one == null) { lastSkip = "album $album: $why"; if (why.contains("not read")) again() else none(album, why); return }
        if (!AppleMotion.videoAllowed(one.url)) { lastSkip = "album $album: host"; none(album, "host"); return }
        dir.mkdirs()
        val raw = File(dir, "$album.part")
        when (fetch(one.url, raw, MAX_BYTES)) {
            CanvasStore.Fetched.TOO_BIG -> { raw.delete(); lastSkip = "album $album: too big"; none(album, "too big"); return }
            CanvasStore.Fetched.FAILED -> { raw.delete(); lastSkip = "album $album: download failed"; again(); return }
            CanvasStore.Fetched.OK -> {}
        }
        val bare = File(dir, "$album.strip")
        val size = runCatching { strip(raw, bare) }.getOrNull()
        raw.delete()
        if (size == null || size.size < 2 || size[0] <= 0 || size[1] <= 0 || !bare.isFile) {
            bare.delete(); lastSkip = "album $album: strip failed"; none(album, "strip failed"); return
        }
        val f = File(dir, "$album.mp4")
        f.delete()
        if (!bare.renameTo(f)) { bare.delete(); again(); return }
        f.setLastModified(clock())
        val still = File(dir, "$album.jpg.part")
        if (runCatching { firstPicture(f, still) }.getOrDefault(false) && still.length() > 0L) still.renameTo(File(dir, "$album.jpg")) else still.delete()
        record.putCover(album.wire(), size[0], size[1], clock())
        lastSkip = null
        trimDisk()
        out(Clip(f, size[0], size[1], onCover = true))
    }

    private fun none(album: String, why: String) = record.putNone(album.wire(), why.wire(), clock())

    private fun retry(id: TrackId) = synchronized(this) { later[id] = clock() + RETRY_MS }

    private fun publish(id: TrackId, c: Clip) = made.update { it + (id to c) }

    private fun trimMemory(want: List<TrackId>) = made.update { m -> if (m.size <= MEMORY) m else m.filterKeys { it in want } }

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

    /** Albums kept with a moving cover / written down as none (the self test). */
    fun counts(): Pair<Int, Int> = record.counts().let { it.with to it.without }

    /** Bytes kept (Settings' "보관한 영상" counts them with Canvas's). */
    fun bytes(): Long = dir.listFiles { x -> x.name.endsWith(".mp4") }?.sumOf { it.length() } ?: 0L

    /** Settings > "지우기": every kept cover and what was written down go. */
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        record.clear()
        synchronized(this) { later.clear(); pageLater.clear() }
        made.value = emptyMap()
        pageMade.value = emptyMap()
    }

    companion object {
        /** The 12-08 self test's 1080 × 1080 file was 10 MB for 22.7 s. */
        const val MAX_BYTES = 24L * 1024 * 1024
        const val MAX_TOTAL = 200L * 1024 * 1024
        const val RETRY_MS = 10L * 60 * 1000
        const val MEMORY = 8
        const val DIR = "apple_motion"
        const val RECORD = "keep/apple_motion.json"

        /** An album page's key in the record: "page:" + the album's uri ("spotify:album:…", "ytm:MPRE…", [localAlbum]). */
        fun pageKey(albumUri: String) = "page:$albumUri"

        /** An album of the phone's as its page and its songs ask for it. */
        fun localAlbum(artist: String, name: String) = "lalbum:$artist|$name"

        /** The albums [com.oneuibook.siren.next.SirenApp.followAlbumPage] looks for by their names: every source's. */
        fun byName(albumUri: String) = listOf("spotify:album:", "ytm:MPRE", "lalbum:").any(albumUri::startsWith)
    }
}
