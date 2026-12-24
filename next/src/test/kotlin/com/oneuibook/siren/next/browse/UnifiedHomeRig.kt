package com.oneuibook.siren.next.browse

import android.content.Context
import android.database.MatrixCursor
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmKeep
import org.json.JSONObject
import java.io.File

/**
 * The unified home with all three sources: [Fixtures]' Spotify, a signed-in YouTube Music, three albums on the phone, two
 * playlists of the app's own. [account]: signed in to Spotify as long as [Fixtures.auth] is, as the app; else as [spotify] says.
 */
class UnifiedHomeRig(name: String, ytm: Boolean = true, device: Boolean = true, spotify: Boolean = true, account: Boolean = false) {
    val f = Fixtures(name).also { it.library() }
    /** The app's model on threads of its own: [Fixtures]' waits a minute on the screen's thread for the liked list to be whole. */
    private val io = java.util.concurrent.Executors.newCachedThreadPool { Thread(it, "rig").apply { isDaemon = true } }
    val m = if (account) BrowseModel(f.spotify, f.prefs, { f.auth.loggedIn }, io, f.auth) else BrowseModel(f.spotify, f.prefs, { spotify }, io)
    /** What YouTube Music was asked (browse ids). */
    val asked: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
    /** Its home: the account's quick picks, mixes, albums, four lists of its editors (real ones of 12-23) and three artists. */
    @Volatile var home = "feed_home_full.json"

    init {
        RecapStore.reset()
        File(f.ctx.filesDir, RecapStore.FILE).delete()
        YtmKeep.use(File(f.ctx.cacheDir, "rig"))
        YtmKeep.clear()
        YtmHome.askAgain()
        YtmLibraryPages.forget()
        Ytm.http = Http { _, _, _, body ->
            val id = JSONObject(body ?: "{}").optString("browseId")
            asked += id
            if (id == "FEmusic_home") HttpResponse(200, fixture(home))
            else if (id == "FEmusic_liked_playlists" || id == "FEmusic_liked_albums") HttpResponse(200, fixture("feed_home_signedin.json"))
            else if (id == "FEmusic_explore") HttpResponse(200, fixture("feed_new.json"))
            else if (id == "FEmusic_moods_and_genres") HttpResponse(200, fixture("feed_moods.json"))
            else if (id == "FEmusic_charts") HttpResponse(200, fixture("feed_charts.json"))
            else HttpResponse(404, """{"error":{"code":404}}""")
        }
        YtmAuth.init(f.ctx.getSharedPreferences("$name-ytm", Context.MODE_PRIVATE))
        if (ytm) check(YtmAuth.save("SAPISID=test/ONLY; HSID=x")) else YtmAuth.signOut()
        if (device) {
            // id, title, artist, album, album id, duration, added, track, album artist
            val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
                addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "strobo", 10L, 200_000L, 300L, 1, "Vaundy"))
                addRow(arrayOf<Any?>(2L, "밤양갱", "비비", "밤양갱", 11L, 201_000L, 200L, 1, "비비"))
                addRow(arrayOf<Any?>(3L, "Solo", "Other", "Aside", 12L, 90_000L, 400L, 1, "Other"))
            } }
            // id, genre, folder
            val shelves = { MatrixCursor(arrayOf("_id", "genre", "relative_path")).apply {
                addRow(arrayOf<Any?>(1L, "J-Pop", "Music/Vaundy/"))
                addRow(arrayOf<Any?>(2L, "R&B", "Music/"))
                addRow(arrayOf<Any?>(3L, "J-POP", "Music/"))
            } }
            m.local = PhoneLibrary(f.ctx, { it.run() }, f.prefs, rows = rows, permitted = { true }, shelfRows = shelves)
        }
        m.playlists = UnifiedPlaylists(File(f.ctx.filesDir, "$name-upl").apply { deleteRecursively(); mkdirs() }, { "Liked" }).also { p ->
            for (n in listOf("드라이브 믹스", "Empty one")) p.create(n, "")
            p.addEntries(p.list().first { it.name == "드라이브 믹스" }.id, listOf(Entry(id = "t1", uri = "spotify:track:t1", title = "Supernova Love", artist = "IVE", art = "https://i.scdn.co/image/al_t1")))
        }
        m.pickMode(BrowseMode.UNIFIED)
    }

    fun close() { io.shutdownNow(); YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmLibraryPages.forget(); YtmHome.askAgain(); RecapStore.reset() }

    private fun fixture(name: String) = javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }
}
