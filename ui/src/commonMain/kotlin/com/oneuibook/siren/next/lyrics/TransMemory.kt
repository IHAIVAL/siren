package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.Translation
import com.oneuibook.siren.next.core.ffi.TranslationFile
import com.oneuibook.siren.next.core.wire
import java.io.File

/**
 * Machine translations already made, kept so they are not asked for again (old LyricsTransMemory, user 2026-12-01: "전부
 * 캐시해서 다음에는 잘되게"). Keyed by engine, target language and the line's text, so a settings change that empties the
 * lyrics cache brings the lines back from here instead of from the engine. Only the "clear lyrics cache" button empties it.
 *
 * In the app's files folder (`files/lyrics_trans_mem.json`, the settings backup takes it along), not the cache, so the
 * system does not drop it. Holds at most [MAX] lines; the oldest go first. Read once, written after each song's
 * translation (the lookup's thread).
 */
object TransMemory {
    const val MAX = 6000
    const val FILE = "lyrics_trans_mem.json"
    private val lock = Any()
    /** The lines and their file (core/siren-lyrics, memory.rs); null: not read yet. */
    private var kept: TranslationFile? = null
    /** Set by the app (files/[FILE]); null: nothing is kept (tests that don't set it). */
    @Volatile var file: File? = null
        set(f) = synchronized(lock) { field = f; kept = null }

    internal fun open(): TranslationFile = synchronized(lock) { kept ?: TranslationFile.open(file?.path?.wire(), MAX.toUInt()).also { kept = it } }

    /** The translation kept for [text], or null. */
    fun get(engine: String, target: String, text: String): String? = open().get(engine.wire(), target.wire(), text.wire())

    /** Keeps [pairs] (text → translation) and writes the file once. */
    fun putAll(engine: String, target: String, pairs: Map<String, String>) =
        open().put(engine.wire(), target.wire(), pairs.map { (t, tr) -> Translation(t.wire(), tr.wire()) })

    fun clear() = open().clear()

    /** Forget what was read, so the next call reads the file again (a settings backup put in, tests). */
    fun reload() = synchronized(lock) { kept = null }

    fun size(): Int = open().size().toInt()
}
