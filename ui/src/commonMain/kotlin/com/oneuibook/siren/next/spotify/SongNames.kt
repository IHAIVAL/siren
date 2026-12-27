package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.core.ffi.SongName
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * One song has one name, in the app's language (user 2026-12-27 "언어가...?": the album listed "어차피 저차피 (Acoustic)", the
 * player said "Anyway"). Spotify has a song's names in several languages, and who tells of a playing song (the Web API, its
 * players, another Siren) need not use the app's. The song's album, as the album page shows it, says what it is called; the
 * core puts that in the place of whatever is told ([PlayerStore.core]).
 */
class SongNames(
    private val store: PlayerStore,
    private val browse: SpotifyBrowse,
    private val prefs: SharedPreferences,
    private val io: (() -> Unit) -> Unit,
    /** An album nobody has opened may be asked for now: of the web player only, never the developer API. */
    private val asks: () -> Boolean,
) {
    companion object {
        /** The language names were last read in. */
        private const val PREF = "names_language"

        /** The app's language as the core asks in it: "ko-KR". */
        fun language(l: Locale = Locale.getDefault()): String = if (l.country.isEmpty()) l.language else l.language + "-" + l.country

        /**
         * Self test: what the Web API calls the song of the user's screenshots, asked in the app's language. Spotify writes
         * nowhere whether it heeds the language ("Anyway": it does not); [SongNames] works either way.
         */
        fun probe(api: SpotifyApi): String = language() + ": " + api.call("GET", "/tracks/6fbRfrceOHX4kba5yUNbZk").optString("name")
    }

    /** Albums whose songs' names the core has. */
    private val known: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** Songs whose album was looked for, and whether it was asked for too. */
    private val looked = ConcurrentHashMap<String, Boolean>()
    /** Counts the changes of the language, on either side of forgetting what is kept. */
    private val changes = AtomicInteger()

    init { browse.onAlbum = ::called }

    /** The playing song and the one after it, so that a song has its name before it starts. */
    fun follow(s: PlayerState) {
        s.track?.let(::look)
        s.upNext.firstOrNull()?.let(::look)
    }

    private fun look(t: Track) {
        val album = t.albumId
        if (t.id.source != Source.SPOTIFY || album.isEmpty() || album in known) return
        val ask = asks()
        val was = looked[t.id.value]
        if (was == true || was == false && !ask) return
        looked[t.id.value] = ask
        val path = "/albums/$album"
        // (what is read comes to [called] by itself)
        io {
            val then = changes.get()
            runCatching { browse.saved(path) ?: if (ask) browse.webOnly(path) else null }
            // (the language changed meanwhile: the answer may be in the last one, and does not count)
            if (changes.get() != then) { browse.forget(path); known.remove(album); looked.remove(t.id.value) }
        }
    }

    /** An album was read, by whomever. */
    private fun called(album: String, o: JSONObject) {
        val name = o.optString("name")
        val songs = Items.of((o.optJSONObject("tracks") ?: o.optJSONObject("items"))?.optJSONArray("items"))
            .filter { it.isTrack && it.title.isNotEmpty() && it.subtitle.isNotEmpty() }
        if (name.isEmpty() || songs.isEmpty()) return
        val full = store.core.call(songs.map { SongName((Source.SPOTIFY.prefix + ":" + it.id).wire(), it.title.wire(), it.subtitle.wire(), name.wire()) })
        if (full) { known.clear(); looked.clear() }
        known.add(album)
    }

    /** The app started, or speaks another language now: then what is kept in the last one is asked again. True: it is another. */
    fun speaks(tag: String = language()): Boolean {
        val was = prefs.getString(PREF, null)
        if (was == tag) return false
        prefs.edit().putString(PREF, tag).apply()
        // (kept before there was a note of its language: the app's, as far as anyone knows)
        if (was == null) return false
        // (the kept answers first: a song that plays on looks for its name as soon as it is no longer known)
        changes.incrementAndGet()
        browse.forget("/")
        changes.incrementAndGet()
        store.core.forgetNames()
        known.clear()
        looked.clear()
        return true
    }
}
