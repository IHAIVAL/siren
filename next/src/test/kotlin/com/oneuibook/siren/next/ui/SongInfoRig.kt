package com.oneuibook.siren.next.ui

import android.database.MatrixCursor
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Elsewhere
import com.oneuibook.siren.next.browse.UnifiedHomeRig
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmFactsKeep
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment

/**
 * The app with [UnifiedHomeRig]'s sources and a song on YouTube Music whose answers are real ones of 12-23 (the artist page
 * among them is another artist's), for the song info.
 */
internal class SongInfoRig(name: String) {
    private val home = UnifiedHomeRig(name)
    val f = home.f
    val m = home.m
    /** What YouTube Music and Spotify's developer API were asked. */
    val ytmAsked: MutableList<String> get() = home.asked
    val spotifyAsked: MutableList<String> get() = f.sent
    /** The songs taken for each other (a player's id, a source → the player's id there), and where was looked. */
    val same = HashMap<Pair<String, Source>, String>()
    val looked: MutableList<Source> = java.util.Collections.synchronizedList(ArrayList())
    var usable = listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL)
    val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }

    init {
        app.browse = m
        app.playlists = m.playlists!!
        app.library = library()
        YtmFactsKeep.of(app.cacheDir).clear()
        answer()
        Looks.set(m.prefs, Looks.INFO_YTM, true)
        m.elsewhere = object : Elsewhere {
            private fun id(it: BrowseItem) = Entry.fromItem(it)!!.trackId()!!.value
            override fun sources(it: BrowseItem) = usable.filter { s -> s != Entry.fromItem(it)!!.trackId()!!.source }
            override fun onPhone(it: BrowseItem) = find(it, Source.LOCAL) != null
            override fun find(it: BrowseItem, on: Source): String? { looked += on; return same[id(it) to on] }
            override fun isFound(it: BrowseItem, on: Source) = same[id(it) to on] != null
            override fun reject(it: BrowseItem, on: Source) { same -= id(it) to on }
        }
    }

    fun close() { YtmFactsKeep.of(app.cacheDir).clear(); home.close() }

    private fun library(): PhoneLibrary {
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "strobo", 10L, 200_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(4L, "怪獣の花唄", "Vaundy", "strobo", 10L, 225_000L, 1_766_000_000L, 9, "Vaundy"))
        } }
        val file = { _: Long -> MatrixCursor(arrayOf("mime", "rate", "size", "path", "added", "year", "genre", "composer")).apply {
            addRow(arrayOf<Any?>("audio/flac", 1_812_000, 52_600_000L, "Music/Vaundy/strobo/", 1_766_000_000L, 2020, "J-Pop", "作曲者"))
        } }
        return PhoneLibrary(f.ctx, { it.run() }, f.prefs, rows = rows, permitted = { true }, fileRow = file).also { it.load() }
    }

    private fun answer() {
        Ytm.http = Http { _, _, _, body ->
            val o = JSONObject(body ?: "{}")
            val id = o.optString("browseId").ifEmpty { o.optString("videoId") }
            ytmAsked += id
            val file = when (id) {
                SONG -> "song_next"; "MPTC$SONG" -> "song_credits"; "MPTRt_J5zKmRO4m3x-1" -> "song_related"
                "MPREb_J5zKmRO4m3x" -> "song_album"; "UC8_Ag6BVp43Vmrx6eillK9g" -> "artist_about"
                else -> null
            }
            if (file == null) HttpResponse(404, """{"error":{"code":404}}""")
            else HttpResponse(200, javaClass.classLoader!!.getResourceAsStream("ytm/$file.json")!!.use { it.readBytes().toString(Charsets.UTF_8) })
        }
    }

    companion object {
        const val SONG = "ENQANfv2ANQ"
        /** The song on YouTube Music, as a file on the phone, and another one of Spotify's. */
        val YTM = Track(TrackId("ytm:$SONG"), "怪獣の花唄", "Vaundy", "strobo", 225_000)
        val FILE = Track(TrackId("local:4"), "怪獣の花唄", "Vaundy", "strobo", 225_000)
        val SPOTIFY = Track(TrackId("spotify:t1"), "Supernova Love", "IVE", "Album Supernova Love", 201_000, albumId = "al_t1", artistId = "a1")
    }
}
