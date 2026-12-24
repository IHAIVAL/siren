package com.oneuibook.siren.next.car

import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Answer
import com.oneuibook.siren.next.browse.Found
import com.oneuibook.siren.next.browse.SearchAsk
import com.oneuibook.siren.next.browse.SearchAvail
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.SearchPeek
import com.oneuibook.siren.next.browse.SearchPlan
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.SearchUi
import com.oneuibook.siren.next.browse.ytmFor
import com.oneuibook.siren.next.browse.ytmRows
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/**
 * The car's search, for words said to it or typed on its screen (docs/ANDROID_AUTO_PLAN.md 7.1): the phone's whole search
 * as it is asked for a term that was sent, each source that can answer once and all at the same time, put together by the
 * search page's own rules ([SearchUi]). [find] blocks: off the main thread.
 */
class CarSearch(private val m: BrowseModel, private val io: Executor, private val ytmIn: () -> Boolean = { YtmAuth.signedIn }, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    /** [failed]: why a source gave nothing, when one failed. */
    class Result(val q: String, val ui: SearchUi, val failed: Throwable?) {
        /** Nowhere to look: no source is signed in to, and the phone's music may not be read. */
        val nowhere: Boolean get() = ui.view == SearchUi.View.NO_SOURCE
    }
    private class Asked(val q: String, val at: Long, val answer: FutureTask<Result>)
    private var last: Asked? = null

    /** (the car asks for the same words again to open what they found, and may play them at the same time: one search) */
    fun find(words: String): Result {
        val q = words.trim()
        val a = synchronized(this) { last?.takeIf { it.q == q && fresh(it) } ?: Asked(q, clock(), FutureTask { look(q) }).also { last = it } }
        a.answer.run() // (a second time it does nothing)
        return a.answer.get()
    }

    private fun fresh(a: Asked): Boolean = !a.answer.isDone || clock() - a.at < (if (runCatching { a.answer.get().failed }.getOrElse { it } == null) KEEP_MS else FAILED_MS)

    private fun look(q: String): Result {
        val from = SearchPlan.sections(SearchScope.ALL, SearchAvail(local = m.local?.state?.value?.permitted == true, spotify = m.loggedIn(), ytm = ytmIn()))
        val asked = from.map { s -> CompletableFuture.supplyAsync({ ask(s, q) }, io) }
        val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(WAIT_MS)
        var failed: Throwable? = null
        // (one that fails, or takes longer than anyone waits in a car, holds up none of the others)
        val got = from.zip(asked).associate { (s, f) ->
            s to (runCatching { f.get(maxOf(0L, end - System.nanoTime()), TimeUnit.NANOSECONDS) }
                .getOrElse { if (failed == null) failed = (it as? ExecutionException)?.cause ?: it; null })
        }
        val ui = SearchUi.of(SearchAsk(q, sent = true, SearchScope.ALL, from, cols = COLS), emptyList()) { s -> Answer(got[s], sent = true) }
        return Result(q, ui, failed)
    }

    private fun ask(s: Source, q: String): Found = when (s) {
        Source.LOCAL -> m.local!!.let { lib -> Found.ofLocal(q, runBlocking { lib.find(lib.songs, q) }) }
        Source.SPOTIFY -> {
            m.spotify.pageLoads.incrementAndGet()
            try { Found.ofSpotify(q, m.spotify.getSent(SearchState.PATH + SpotifyBrowse.enc(q))) } finally { m.spotify.pageLoads.decrementAndGet() }
        }
        Source.YTM -> {
            val catalog = ytmFor(true)
            val r = SearchPeek.ytm.get(q) ?: catalog.search(q).also { SearchPeek.ytm.put(q, it) }
            // (2.8.2: an answer without one song still has the albums, and their pages their songs)
            Found.ofYtm(q, r, ytmRows(r).ifEmpty { if (r.albums.isEmpty()) emptyList() else catalog.albumSongs(r, q) })
        }
    }

    companion object {
        private const val WAIT_MS = 8_000L
        private const val KEEP_MS = 5 * 60_000L
        /** With a source that failed: as long as the car takes to open the results, not as long as someone takes to ask again. */
        private const val FAILED_MS = WAIT_MS + 5_000L
        /** (as a wide page has it: eight songs under the top result) */
        private const val COLS = 3
    }
}

/** What was said to the car: the [words] to look for, and when the car understood it, the [kind] of thing [name] is; null: anything. */
class Said(val words: String, val kind: SearchKind? = null, val name: String = "") {
    companion object {
        /** The words the car heard, with what it made of them ([MediaStore]'s extras; not every one of them says its kind). */
        fun of(query: String, extras: Bundle?): Said {
            fun x(key: String) = extras?.getString(key)?.trim().orEmpty()
            val artist = x(MediaStore.EXTRA_MEDIA_ARTIST)
            val album = x(MediaStore.EXTRA_MEDIA_ALBUM)
            val title = x(MediaStore.EXTRA_MEDIA_TITLE)
            @Suppress("DEPRECATION") val playlist = x(MediaStore.EXTRA_MEDIA_PLAYLIST)
            fun by(name: String) = listOf(name, artist).filter { it.isNotEmpty() }.distinct().joinToString(" ")
            return when {
                playlist.isNotEmpty() -> Said(playlist, SearchKind.PLAYLISTS, playlist)
                title.isNotEmpty() -> Said(by(title), SearchKind.SONGS, title)
                album.isNotEmpty() -> Said(by(album), SearchKind.ALBUMS, album)
                artist.isNotEmpty() -> Said(artist, SearchKind.ARTISTS, artist)
                else -> Said(query.trim())
            }
        }
    }
}
