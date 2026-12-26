package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.Added
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcOpens
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Music files opened with Siren in Explorer play at once, by themselves: their folders do not become the user's (the phone's DefaultApp). */
class Opened(private val app: PcApp) {
    /** The queue of last time is back, and there is an output: what is played before would lose its place to them. */
    internal val queueBack = CompletableDeferred<Unit>()
    internal val outputThere = CompletableDeferred<Unit>()

    /** What the last ones were, and when they came. */
    private var last: Set<String> = emptySet()
    private var at = 0L

    /** Takes what comes through [opens], for as long as the app runs. */
    suspend fun follow(opens: PcOpens) {
        withTimeoutOrNull(READY_MS) { queueBack.await(); outputThere.await() }
        while (true) {
            val files = withContext(Dispatchers.IO) { opens.taken() }
            if (files != null) play(files)
            // (soon again while more of them are coming)
            delay(if (files == null && withContext(Dispatchers.IO) { opens.waiting }) 100 else 500)
        }
    }

    /** The first of [files] plays, the others after it; those that came late (Windows starts a Siren for each) go behind the ones before them. */
    suspend fun play(files: List<File>, now: Long = System.nanoTime() / 1_000_000) {
        val songs = withContext(Dispatchers.IO) { files.mapNotNull(app.folders::open) }
        if (songs.isEmpty()) { app.say(app.getString(R.string.pc_open_none)); return }
        for (s in songs) app.broken.remove(s.trackId.value)
        val late = now - at < LATE_MS && app.store.value.track?.id?.value in last
        if (!(late && after(songs))) {
            // (the files are here, whatever Siren this one was the remote of)
            if (app.link.remote.on) app.link.remote.end(true)
            app.browse.opening = null
            app.startsHere()
            app.play.playLocal(songs, 0, SOURCE, songs.first().title)
            last = emptySet()
        }
        last = last + songs.map { it.trackId.value }
        at = now
    }

    private fun after(songs: List<LocalSong>): Boolean =
        app.play.enqueueAll(songs.mapNotNull { Entry.fromItem(LocalLibrary.item(it)) }, next = false) == Added.YES

    companion object {
        /** The place such songs play from, the phone's name for it. */
        const val SOURCE = "local:external"
        private const val READY_MS = 15_000L
        private const val LATE_MS = 5_000L
    }
}
