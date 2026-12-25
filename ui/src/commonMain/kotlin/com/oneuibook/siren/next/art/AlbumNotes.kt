package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.art.AppleMotion.app
import com.oneuibook.siren.next.core.ffi.NotesFile
import com.oneuibook.siren.next.core.wire
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.concurrent.Executor

/**
 * b83 item 8 (user 12-12 "앨범 설명은 애플뮤직 전용?" → "ㅇㅇ", Apple Music's album page in the recording): Apple Music's
 * editor's notes on an album page, Spotify albums too. The Apple album is the one the moving covers use ([albumOf]:
 * kept in their record; a Spotify album only when the artist and the album name are both the same), the notes come
 * from Apple's catalog with the web player's anonymous token first, then its public page ([read]; b97, user "항상").
 *
 * Kept per Apple album in one JSON file ([file]): the notes for [KEEP_MS], "none" for 7 days; a fault is asked
 * again after [RETRY_MS]. The text is never logged or sent with the self test.
 */
class AlbumNotes(
    private val file: File,
    private val io: Executor,
    /** The Apple album of an album page's key, and how to find it when not written down (MotionStore.appleAlbum). */
    private val albumOf: (key: String, find: () -> MotionStore.Look) -> MotionStore.Look,
    /** Apple album id → its notes, or null with why and whether to ask again. */
    private val read: (String) -> Triple<AppleMotion.Notes?, String, Boolean>,
    /** Whether anything is asked now (online, not in a test run). */
    private val asking: () -> Boolean = { true },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val shown = MutableStateFlow<Map<String, AppleMotion.Notes>>(emptyMap())
    /** The notes by album page key ([MotionStore.pageKey]). */
    val ready: StateFlow<Map<String, AppleMotion.Notes>> = shown

    /** Why the last page got no notes (the self test), or null. */
    @Volatile var lastSkip: String? = null

    private val pending = HashSet<String>()
    private val later = HashMap<String, Long>()

    /** The albums' notes, or that an album has none (the core's). */
    private val kept by lazy { NotesFile.open(file.path.wire()) }

    /** An album page opened: its notes shown when kept, else looked up off this thread. */
    fun follow(key: String, find: () -> MotionStore.Look) {
        if (key in shown.value || !asking()) return
        val go = synchronized(this) { (key !in pending && clock() >= (later[key] ?: 0L)).also { if (it) pending += key } }
        if (!go) return
        io.execute {
            runCatching { take(key, find) }.onFailure { again(key); lastSkip = "error: ${it.javaClass.simpleName}" }
            synchronized(this) { pending -= key }
        }
    }

    private fun again(key: String) = synchronized(this) { later[key] = clock() + RETRY_MS }

    private fun take(key: String, find: () -> MotionStore.Look) {
        val a = albumOf(key, find)
        val album = a.value
        if (album.isNullOrEmpty()) { lastSkip = "album: " + a.why; if (a.retry) again(key); return }
        kept.of(album.wire(), clock())?.let { k ->
            k.notes?.let { n -> publish(key, n.app()) } ?: run { lastSkip = "album $album: none" }
            return
        }
        com.oneuibook.siren.next.look.Moving.awaitPage()
        val (n, why, retry) = read(album)
        if (n == null) {
            lastSkip = "album $album: $why"
            if (retry) again(key) else kept.put(album.wire(), null, clock())
            return
        }
        kept.put(album.wire(), n.wire(), clock())
        lastSkip = null
        publish(key, n)
    }

    private fun publish(key: String, n: AppleMotion.Notes) =
        shown.update { m -> (if (m.size >= MEMORY) m.entries.drop(1).associate { it.key to it.value } else m) + (key to n) }

    /** Albums kept with notes / written down as none (the self test). */
    fun counts(): Pair<Int, Int> = kept.counts().let { it.with to it.without }

    companion object {
        const val FILE = "keep/apple_notes.json"
        /** How long an album's notes hold (the core's). */
        const val KEEP_MS = 30L * 24 * 3600 * 1000
        const val RETRY_MS = 10L * 60 * 1000
        const val MEMORY = 16
    }
}
