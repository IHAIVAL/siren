package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.ytmFactsSaved
import com.oneuibook.siren.next.core.wire
import java.io.File
import java.util.Locale

/**
 * What YouTube Music told of songs ([YtmFacts]), kept [KEEP_MS] in [dir]: a song looked at again asks nothing. Files and
 * requests: a worker thread.
 */
class YtmFactsKeep(private val dir: File, private val clock: () -> Long = System::currentTimeMillis) {
    // (its words are the language's it was asked in)
    private fun file(videoId: String) = File(dir, videoId + "." + Locale.getDefault().language + ".json")

    fun kept(videoId: String): YtmFacts? = file(videoId).takeIf { it.isFile && clock() - it.lastModified() < KEEP_MS }
        ?.let { f -> runCatching { ytmFactsSaved(f.readText().wire())?.app() }.getOrNull() }

    /** As it is kept, else asked of [cat]. Throws [YtmError]. */
    fun of(videoId: String, cat: YtmCatalog): YtmFacts = kept(videoId) ?: cat.facts(videoId) { json ->
        runCatching {
            dir.mkdirs()
            file(videoId).writeText(json)
            dir.listFiles()?.takeIf { it.size > MOST }?.sortedBy { it.lastModified() }?.take(MOST / 10)?.forEach { it.delete() }
        }
    }

    /** What says something of [words] is asked again (a channel the account subscribed to or left). */
    fun forget(words: String) { dir.listFiles()?.forEach { f -> if (runCatching { words in f.readText() }.getOrDefault(true)) f.delete() } }

    fun clear() { dir.listFiles()?.forEach { it.delete() } }

    companion object {
        const val KEEP_MS = 7L * 24 * 3600 * 1000
        const val MOST = 300

        /** The app's, once a song's info was opened. */
        @Volatile var app: YtmFactsKeep? = null
            private set

        fun of(cacheDir: File): YtmFactsKeep = app ?: YtmFactsKeep(File(cacheDir, "song_facts")).also { app = it }
    }
}
